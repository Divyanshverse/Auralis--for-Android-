package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.model.RepeatModeState
import com.example.model.SongTrack
import com.example.model.SoundPreset
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlayerPlaybackState(
    val currentTrack: SongTrack? = null,
    val queue: List<SongTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val playbackSpeed: Float = 1.0f,
    val crossfadeSeconds: Int = 2,
    val preferredKbps: Int = 320
)

@OptIn(UnstableApi::class)
object PulseBeatPlayerManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var exoPlayer: ExoPlayer? = null
    private val audioEffects = AudioEffectsEngine()

    private val _state = MutableStateFlow(PlayerPlaybackState())
    val state: StateFlow<PlayerPlaybackState> = _state.asStateFlow()

    private var progressJob: Job? = null
    private var idleCodecReleaseJob: Job? = null
    private var codecRecoveryJob: Job? = null
    private var streamRecoveryJob: Job? = null
    private var codecRecoveryAttempts = 0
    private var streamRecoveryAttempts = 0
    private var crossfadeTriggerLock = false

    // Callbacks back to ViewModel for Wrapped stats, auto-queue, early skips, taste weights, stream failover, and sleep timer
    var onGenuineListeningMilestone: ((SongTrack, Int) -> Unit)? = null
    var onTrackPlayedOver60Percent: ((SongTrack) -> Unit)? = null
    var onQueueNearEnd: ((SongTrack) -> Unit)? = null
    var onTrackSkippedEarly: ((SongTrack) -> Unit)? = null
    var onResolveStreamFallback: (suspend (SongTrack, Boolean, Boolean) -> SongTrack?)? = null
    var onStreamRecoveryMessage: ((String) -> Unit)? = null
    var onTrackEndedForSleepTimer: (() -> Boolean)? = null
    var resolveOfflineFileCallback: ((String) -> File?)? = null

    // Prevent infinite silent duration-guard loops on genuinely short tracks
    private val durationGuardAttemptedIds = LinkedHashSet<String>()

    // Genuine continuous listening tracker (ignores forward seeks)
    private var trackedSongId: String? = null
    private var accumulatedRealListeningMs: Long = 0L
    private var lastTickPositionMs: Long = 0L
    private var milestoneRecordedForCurrentLoad: Boolean = false
    private var over60RecordedForCurrentLoad: Boolean = false

    fun getOrCreatePlayer(context: Context): ExoPlayer {
        val existing = exoPlayer
        if (existing != null) return existing
        return synchronized(this) {
            exoPlayer ?: buildExoPlayer(context.applicationContext).also {
                exoPlayer = it
                startProgressLoop()
            }
        }
    }

    private fun buildExoPlayer(appContext: Context): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_000
            )
            .build()

        // Prefer software audio decoders (c2.android.* / OMX.google.*) to avoid hardware MediaCodec
        // resource manager contention, with full fallback enabled.
        val softwareFirstAudioCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val defaultDecoders = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
            if (defaultDecoders.size <= 1) {
                defaultDecoders
            } else {
                val (softwareDecoders, hardwareDecoders) = defaultDecoders.partition { info: MediaCodecInfo ->
                    info.softwareOnly ||
                        !info.hardwareAccelerated ||
                        info.name.startsWith("c2.android.", ignoreCase = true) ||
                        info.name.startsWith("OMX.google.", ignoreCase = true)
                }
                softwareDecoders + hardwareDecoders
            }
        }

        // Audio-only RenderersFactory: never instantiate video or image MediaCodec renderers
        // even when streaming AAC inside .mp4 containers.
        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: Handler,
                eventListener: VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>
            ) {
                // Intentionally empty: audio-only player
            }

            override fun buildImageRenderers(out: ArrayList<Renderer>) {
                // Intentionally empty: audio-only player
            }
        }.apply {
            setEnableDecoderFallback(true)
            setMediaCodecSelector(softwareFirstAudioCodecSelector)
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(appContext)
            .setDataSourceFactory(AudioCacheSingleton.createSmartDataSourceFactory(appContext))

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(appContext, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttrs, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                audioEffects.bindToAudioSession(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
                if (isPlaying) {
                    idleCodecReleaseJob?.cancel()
                } else {
                    scheduleIdleCodecRelease()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val isBuffering = playbackState == Player.STATE_BUFFERING
                val duration = player.duration.coerceAtLeast(0L)
                _state.value = _state.value.copy(
                    isBuffering = isBuffering,
                    durationMs = if (duration > 0L) duration else (_state.value.currentTrack?.durationSec?.times(1000L) ?: 0L)
                )
                if (playbackState == Player.STATE_READY) {
                    codecRecoveryAttempts = 0
                    streamRecoveryAttempts = 0
                    if (player.audioSessionId > 0) {
                        audioEffects.bindToAudioSession(player.audioSessionId)
                    }
                    // Runtime Media3 duration guard: if CDN returned a truncated <=35s stream while
                    // expected duration is >60s (or unknown), silently swap to a full-length stream.
                    val activeTrack = _state.value.currentTrack
                    if (activeTrack != null && !activeTrack.isLocal) {
                        val expectedMs = activeTrack.durationSec * 1000L
                        val isTruncatedStream = duration in 1L..35_000L && (expectedMs > 60_000L || expectedMs == 0L)
                        if (isTruncatedStream && durationGuardAttemptedIds.add(activeTrack.id)) {
                            if (durationGuardAttemptedIds.size > 150) {
                                val first = durationGuardAttemptedIds.firstOrNull()
                                if (first != null) durationGuardAttemptedIds.remove(first)
                            }
                            attemptStreamFailoverRecovery(
                                failedTrack = activeTrack,
                                savedPos = 0L,
                                isPreviewUpgrade = true,
                                silentSwap = true,
                                forceSearchReplacement = true
                            )
                            return
                        }
                    }
                }
                if (playbackState == Player.STATE_ENDED) {
                    handlePlaybackEnded()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val idx = player.currentMediaItemIndex
                val q = _state.value.queue
                if (idx in q.indices) {
                    val newTrack = q[idx]
                    if (newTrack.id != _state.value.currentTrack?.id) {
                        codecRecoveryAttempts = 0
                        streamRecoveryAttempts = 0
                        resetListeningTracker(newTrack.id)
                        _state.value = _state.value.copy(
                            currentTrack = newTrack,
                            currentIndex = idx,
                            positionMs = 0L,
                            durationMs = newTrack.durationSec * 1000L
                        )
                        if (newTrack.isPreviewClip() && durationGuardAttemptedIds.add(newTrack.id)) {
                            attemptStreamFailoverRecovery(
                                failedTrack = newTrack,
                                savedPos = 0L,
                                isPreviewUpgrade = true,
                                silentSwap = true,
                                forceSearchReplacement = true
                            )
                        }
                    }
                    if (idx >= q.size - 2) {
                        onQueueNearEnd?.invoke(newTrack)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val isCodecReclaimedOrFailed =
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED ||
                        error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED

                val savedPos = player.currentPosition.coerceAtLeast(_state.value.positionMs).coerceAtLeast(0L)
                val wasWantingToPlay = player.playWhenReady && _state.value.isPlaying

                if (isCodecReclaimedOrFailed) {
                    if (!wasWantingToPlay) {
                        // Codec was reclaimed while paused/backgrounded; stay paused at savedPos
                        // and re-prepare on next Play tap.
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            isBuffering = false,
                            positionMs = savedPos
                        )
                        return
                    }

                    if (codecRecoveryAttempts < 3) {
                        codecRecoveryAttempts++
                        codecRecoveryJob?.cancel()
                        codecRecoveryJob = scope.launch {
                            delay(250L * codecRecoveryAttempts)
                            val p = exoPlayer ?: return@launch
                            val targetIdx = _state.value.currentIndex.coerceAtLeast(0)
                            if (p.mediaItemCount == 0 && _state.value.queue.isNotEmpty()) {
                                val items = _state.value.queue.map { buildMediaItem(it) }
                                p.setMediaItems(items, targetIdx, savedPos)
                            } else if (targetIdx < p.mediaItemCount) {
                                p.seekTo(targetIdx, savedPos)
                            }
                            p.prepare()
                            p.play()
                        }
                        return
                    }
                }

                // Automatic multi-mirror stream failover for network / HTTP / dead-link errors
                val failingTrack = _state.value.currentTrack
                if (failingTrack != null && !failingTrack.isLocal && streamRecoveryAttempts < 2 && onResolveStreamFallback != null) {
                    attemptStreamFailoverRecovery(
                        failedTrack = failingTrack,
                        savedPos = savedPos,
                        isPreviewUpgrade = failingTrack.isPreviewClip()
                    )
                    return
                }

                // Gracefully advance to next song if all mirrors & retries fail
                codecRecoveryAttempts = 0
                streamRecoveryAttempts = 0
                val q = _state.value.queue
                val idx = _state.value.currentIndex
                if (idx + 1 < q.size) {
                    onStreamRecoveryMessage?.invoke("Skipped unavailable track after mirror retries")
                    skipToNext()
                } else {
                    _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
                    onStreamRecoveryMessage?.invoke("Could not stream song right now")
                }
            }
        })

        return player
    }

    /**
     * Attempts to resolve a fresh full-length stream URL across healthy mirrors (and Audius fallback),
     * hot-swapping the active queue item seamlessly without abandoning the user's selected song.
     */
    private fun attemptStreamFailoverRecovery(
        failedTrack: SongTrack,
        savedPos: Long,
        isPreviewUpgrade: Boolean,
        silentSwap: Boolean = isPreviewUpgrade,
        forceSearchReplacement: Boolean = false
    ) {
        val resolver = onResolveStreamFallback ?: return
        streamRecoveryAttempts++
        streamRecoveryJob?.cancel()
        streamRecoveryJob = scope.launch {
            if (!silentSwap) {
                _state.value = _state.value.copy(isBuffering = true)
            }
            val replacement = try {
                resolver.invoke(failedTrack, isPreviewUpgrade, forceSearchReplacement)
            } catch (_: Exception) {
                null
            }
            val current = _state.value.currentTrack
            if (current == null || current.id != failedTrack.id) return@launch

            if (replacement != null && replacement.streamUrl.isNotBlank() && !replacement.isPreviewClip()) {
                val p = exoPlayer ?: return@launch
                val st = _state.value
                val targetIdx = st.queue.indexOfFirst { it.id == failedTrack.id }
                val updatedQueue = if (targetIdx >= 0) {
                    st.queue.toMutableList().also { it[targetIdx] = replacement }
                } else {
                    st.queue
                }
                val resumePos = if (isPreviewUpgrade) 0L else savedPos.coerceAtLeast(0L)
                durationGuardAttemptedIds.add(replacement.id)
                _state.value = st.copy(
                    currentTrack = replacement,
                    queue = updatedQueue,
                    currentIndex = if (targetIdx >= 0) targetIdx else st.currentIndex,
                    positionMs = resumePos,
                    durationMs = replacement.durationSec * 1000L,
                    isBuffering = true
                )
                val playIdx = if (targetIdx >= 0) targetIdx else st.currentIndex.coerceAtLeast(0)
                val items = updatedQueue.map { buildMediaItem(it) }
                p.setMediaItems(items, playIdx, resumePos)
                p.prepare()
                p.play()
                // Per user preference: silent swap with NO toast for preview/duration upgrades
                if (!silentSwap) {
                    onStreamRecoveryMessage?.invoke("Switched mirror · Resuming playback")
                }
            } else if (!isPreviewUpgrade) {
                // Recovery failed for a broken stream: advance gracefully
                streamRecoveryAttempts = 0
                val q = _state.value.queue
                val idx = _state.value.currentIndex
                if (idx + 1 < q.size) {
                    onStreamRecoveryMessage?.invoke("Mirror unavailable · Playing next song")
                    skipToNext()
                } else {
                    _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
                    onStreamRecoveryMessage?.invoke("Could not stream song right now")
                }
            }
        }
    }

    /**
     * Proactively releases the active MediaCodec when playback remains paused for >10 seconds
     * so Android's ResourceManagerService never forcefully kills an idle codec in the background.
     * The exact playback position is preserved in [_state] and restored seamlessly on resume.
     */
    private fun scheduleIdleCodecRelease() {
        idleCodecReleaseJob?.cancel()
        idleCodecReleaseJob = scope.launch {
            delay(10_000L)
            val p = exoPlayer ?: return@launch
            if (!p.isPlaying && !p.playWhenReady && p.playbackState == Player.STATE_READY) {
                val currentPos = p.currentPosition.coerceAtLeast(_state.value.positionMs).coerceAtLeast(0L)
                _state.value = _state.value.copy(
                    positionMs = currentPos,
                    isPlaying = false,
                    isBuffering = false
                )
                audioEffects.release()
                p.stop()
            }
        }
    }

    private fun resetListeningTracker(songId: String) {
        trackedSongId = songId
        accumulatedRealListeningMs = 0L
        lastTickPositionMs = 0L
        milestoneRecordedForCurrentLoad = false
        over60RecordedForCurrentLoad = false
        crossfadeTriggerLock = false
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val p = exoPlayer
                if (p != null) {
                    val pos = if (p.playbackState == Player.STATE_IDLE) {
                        _state.value.positionMs.coerceAtLeast(0L)
                    } else {
                        p.currentPosition.coerceAtLeast(0L)
                    }
                    val buf = p.bufferedPosition.coerceAtLeast(pos)
                    val dur = p.duration.takeIf { it > 0L }
                        ?: (_state.value.currentTrack?.durationSec?.times(1000L) ?: 0L)

                    _state.value = _state.value.copy(
                        positionMs = pos,
                        bufferedPositionMs = buf,
                        durationMs = dur,
                        isPlaying = p.isPlaying
                    )

                    // Genuine continuous listening calculation
                    val track = _state.value.currentTrack
                    if (p.isPlaying && track != null) {
                        if (trackedSongId != track.id) {
                            resetListeningTracker(track.id)
                        }
                        val delta = pos - lastTickPositionMs
                        // Only count continuous forward playback ticks (between 50ms and 1500ms)
                        if (delta in 50L..1500L) {
                            accumulatedRealListeningMs += delta
                        }
                        lastTickPositionMs = pos

                        val thresholdMs = if (dur in 1L..25_000L) 10_000L else 30_000L
                        if (!milestoneRecordedForCurrentLoad && accumulatedRealListeningMs >= thresholdMs) {
                            milestoneRecordedForCurrentLoad = true
                            onGenuineListeningMilestone?.invoke(
                                track,
                                (accumulatedRealListeningMs / 1000L).toInt().coerceAtLeast(10)
                            )
                        }

                        // Taste weight +3 milestone: genuine playback >60% of track length
                        if (!over60RecordedForCurrentLoad && dur > 35_000L && accumulatedRealListeningMs >= (dur * 0.60).toLong()) {
                            over60RecordedForCurrentLoad = true
                            onTrackPlayedOver60Percent?.invoke(track)
                        }

                        // Smooth Crossfade near end of track
                        val cfSec = _state.value.crossfadeSeconds
                        if (cfSec > 0 && dur > 15_000L) {
                            val remainingMs = dur - pos
                            val cfWindowMs = cfSec * 1000L
                            if (remainingMs in 150L..cfWindowMs) {
                                val fraction = (remainingMs.toFloat() / cfWindowMs.toFloat()).coerceIn(0.15f, 1.0f)
                                p.volume = fraction
                                if (remainingMs <= 350L && !crossfadeTriggerLock && hasNextTrack()) {
                                    crossfadeTriggerLock = true
                                    skipToNextWithFadeIn()
                                }
                            } else if (!crossfadeTriggerLock && p.volume < 1.0f) {
                                p.volume = 1.0f
                            }
                        } else if (p.volume < 1.0f) {
                            p.volume = 1.0f
                        }
                    } else {
                        lastTickPositionMs = pos
                    }
                }
                delay(250L)
            }
        }
    }

    private fun handlePlaybackEnded() {
        val shouldStopForSleep = onTrackEndedForSleepTimer?.invoke() == true
        if (shouldStopForSleep) {
            exoPlayer?.pause()
            _state.value = _state.value.copy(isPlaying = false)
            return
        }
        val st = _state.value
        when (st.repeatMode) {
            RepeatModeState.ONE -> {
                exoPlayer?.seekTo(0L)
                exoPlayer?.play()
            }
            RepeatModeState.ALL -> {
                if (st.queue.isNotEmpty()) {
                    val nextIdx = (st.currentIndex + 1) % st.queue.size
                    playQueueIndex(nextIdx)
                }
            }
            RepeatModeState.OFF -> {
                if (st.currentIndex + 1 < st.queue.size) {
                    playQueueIndex(st.currentIndex + 1)
                } else {
                    _state.value = st.copy(isPlaying = false, positionMs = 0L)
                }
            }
        }
    }

    @Volatile
    private var controllerFuture: ListenableFuture<MediaController>? = null

    fun ensureForegroundServiceStarted(context: Context) {
        try {
            val appContext = context.applicationContext
            if (controllerFuture == null) {
                synchronized(this) {
                    if (controllerFuture == null) {
                        val sessionToken = SessionToken(
                            appContext,
                            ComponentName(appContext, PulseBeatPlaybackService::class.java)
                        )
                        controllerFuture = MediaController.Builder(appContext, sessionToken)
                            .buildAsync()
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    fun playTrackWithQueue(
        context: Context,
        track: SongTrack,
        queue: List<SongTrack> = listOf(track)
    ) {
        idleCodecReleaseJob?.cancel()
        codecRecoveryJob?.cancel()
        streamRecoveryJob?.cancel()
        codecRecoveryAttempts = 0
        streamRecoveryAttempts = 0

        val player = getOrCreatePlayer(context)
        ensureForegroundServiceStarted(context)

        val finalQueue = if (queue.none { it.id == track.id }) listOf(track) + queue else queue
        val targetIdx = finalQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        resetListeningTracker(track.id)
        _state.value = _state.value.copy(
            currentTrack = track,
            queue = finalQueue,
            currentIndex = targetIdx,
            positionMs = 0L,
            durationMs = track.durationSec * 1000L,
            isBuffering = true
        )

        val mediaItems = finalQueue.map { song -> buildMediaItem(song) }
        player.volume = 1.0f
        player.setMediaItems(mediaItems, targetIdx, 0L)
        player.prepare()
        player.play()

        if (track.isPreviewClip() && durationGuardAttemptedIds.add(track.id)) {
            attemptStreamFailoverRecovery(
                failedTrack = track,
                savedPos = 0L,
                isPreviewUpgrade = true,
                silentSwap = true,
                forceSearchReplacement = true
            )
        }

        if (targetIdx >= finalQueue.size - 2) {
            onQueueNearEnd?.invoke(track)
        }
    }

    private fun buildMediaItem(song: SongTrack): MediaItem {
        val offlineFile = resolveOfflineFileCallback?.invoke(song.id)
        val uriString = when {
            offlineFile != null && offlineFile.exists() -> Uri.fromFile(offlineFile).toString()
            song.isLocal && song.localUri.isNotBlank() -> song.localUri
            else -> song.resolveUrlForQuality(_state.value.preferredKbps)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setArtworkUri(if (song.artworkUrl.isNotBlank()) Uri.parse(song.artworkUrl) else null)
            .build()

        return MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(uriString)
            .setMediaMetadata(metadata)
            .build()
    }

    fun togglePlayPause(context: Context) {
        val player = getOrCreatePlayer(context)
        ensureForegroundServiceStarted(context)
        if (player.isPlaying) {
            player.pause()
        } else {
            idleCodecReleaseJob?.cancel()
            val st = _state.value
            if (player.playbackState == Player.STATE_IDLE && st.currentTrack != null) {
                val resumeIdx = st.currentIndex.coerceIn(0, (st.queue.size - 1).coerceAtLeast(0))
                val resumePos = st.positionMs.coerceAtLeast(0L)
                if (player.mediaItemCount == 0 && st.queue.isNotEmpty()) {
                    val items = st.queue.map { buildMediaItem(it) }
                    player.setMediaItems(items, resumeIdx, resumePos)
                } else if (resumeIdx < player.mediaItemCount) {
                    player.seekTo(resumeIdx, resumePos)
                }
                player.prepare()
                player.play()
            } else if (player.playbackState == Player.STATE_ENDED && st.currentTrack != null) {
                player.seekTo(st.currentIndex.coerceAtLeast(0), 0L)
                player.play()
            } else {
                player.play()
            }
        }
    }

    fun pause() {
        exoPlayer?.pause()
    }

    fun seekTo(positionMs: Long) {
        val p = exoPlayer ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        lastTickPositionMs = clamped
        _state.value = _state.value.copy(positionMs = clamped)
        if (p.playbackState != Player.STATE_IDLE) {
            p.seekTo(clamped)
        }
    }

    fun skipToPrevious() {
        val p = exoPlayer ?: return
        // Restarts song if > 3.5s elapsed, else goes to previous track
        val currentPos = if (p.playbackState == Player.STATE_IDLE) _state.value.positionMs else p.currentPosition
        if (currentPos > 3_500L) {
            seekTo(0L)
            if (p.playbackState == Player.STATE_IDLE && _state.value.currentTrack != null) {
                playQueueIndex(_state.value.currentIndex.coerceAtLeast(0))
            }
            return
        }
        val st = _state.value
        if (st.queue.isEmpty()) return
        val prevIdx = if (st.currentIndex > 0) {
            st.currentIndex - 1
        } else if (st.repeatMode == RepeatModeState.ALL) {
            st.queue.lastIndex
        } else {
            0
        }
        playQueueIndex(prevIdx)
    }

    fun skipToNext() {
        val shouldStopForSleep = onTrackEndedForSleepTimer?.invoke() == true
        if (shouldStopForSleep) {
            exoPlayer?.pause()
            _state.value = _state.value.copy(isPlaying = false)
            return
        }
        val st = _state.value
        if (st.queue.isEmpty()) return
        val departingTrack = st.currentTrack
        // Early skip threshold (<20s) records negative taste weight (-3) with cooldown
        if (departingTrack != null && accumulatedRealListeningMs in 500L..19_999L) {
            onTrackSkippedEarly?.invoke(departingTrack)
        }
        val nextIdx = when {
            st.shuffleEnabled && st.queue.size > 1 -> {
                val candidates = st.queue.indices.filter { it != st.currentIndex }
                candidates.random()
            }
            st.currentIndex + 1 < st.queue.size -> st.currentIndex + 1
            st.repeatMode == RepeatModeState.ALL -> 0
            else -> return
        }
        playQueueIndex(nextIdx)
    }

    private fun hasNextTrack(): Boolean {
        val st = _state.value
        return st.currentIndex + 1 < st.queue.size || st.repeatMode == RepeatModeState.ALL
    }

    private fun skipToNextWithFadeIn() {
        skipToNext()
        scope.launch {
            val p = exoPlayer ?: return@launch
            p.volume = 0.2f
            for (step in 1..8) {
                delay(120L)
                p.volume = (0.2f + step * 0.1f).coerceAtMost(1.0f)
            }
            crossfadeTriggerLock = false
        }
    }

    fun playQueueIndex(index: Int) {
        idleCodecReleaseJob?.cancel()
        codecRecoveryJob?.cancel()
        codecRecoveryAttempts = 0

        val p = exoPlayer ?: return
        val q = _state.value.queue
        if (index !in q.indices) return
        val track = q[index]
        resetListeningTracker(track.id)
        _state.value = _state.value.copy(
            currentTrack = track,
            currentIndex = index,
            positionMs = 0L,
            durationMs = track.durationSec * 1000L
        )
        p.volume = 1.0f
        if (index < p.mediaItemCount) {
            p.seekTo(index, 0L)
            if (p.playbackState == Player.STATE_IDLE) {
                p.prepare()
            }
            p.play()
        } else {
            val items = q.map { buildMediaItem(it) }
            p.setMediaItems(items, index, 0L)
            p.prepare()
            p.play()
        }
        if (index >= q.size - 2) {
            onQueueNearEnd?.invoke(track)
        }
    }

    fun toggleShuffle() {
        val newShuffle = !_state.value.shuffleEnabled
        _state.value = _state.value.copy(shuffleEnabled = newShuffle)
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatModeState.OFF -> RepeatModeState.ALL
            RepeatModeState.ALL -> RepeatModeState.ONE
            RepeatModeState.ONE -> RepeatModeState.OFF
        }
        _state.value = _state.value.copy(repeatMode = next)
    }

    fun insertPlayNext(song: SongTrack) {
        val p = exoPlayer
        val st = _state.value
        if (st.queue.isEmpty() || st.currentTrack == null) {
            return
        }
        val mutableQueue = st.queue.toMutableList()
        val insertPos = (st.currentIndex + 1).coerceAtMost(mutableQueue.size)
        mutableQueue.add(insertPos, song)
        p?.addMediaItem(insertPos, buildMediaItem(song))
        _state.value = st.copy(queue = mutableQueue)
    }

    fun appendToQueue(songs: List<SongTrack>) {
        if (songs.isEmpty()) return
        val p = exoPlayer
        val st = _state.value
        val existingIds = st.queue.map { it.id }.toSet()
        val fresh = songs.filter { it.id !in existingIds }
        if (fresh.isEmpty()) return
        val updated = st.queue + fresh
        fresh.forEach { p?.addMediaItem(buildMediaItem(it)) }
        _state.value = st.copy(queue = updated)
    }

    fun appendSingleToQueue(song: SongTrack) {
        val p = exoPlayer
        val st = _state.value
        val updated = st.queue + song
        p?.addMediaItem(buildMediaItem(song))
        _state.value = st.copy(queue = updated)
    }

    fun removeQueueItemAt(index: Int) {
        val p = exoPlayer
        val st = _state.value
        if (index !in st.queue.indices || index == st.currentIndex) return
        val mutable = st.queue.toMutableList()
        mutable.removeAt(index)
        p?.removeMediaItem(index)
        val newCurrentIdx = if (index < st.currentIndex) st.currentIndex - 1 else st.currentIndex
        _state.value = st.copy(queue = mutable, currentIndex = newCurrentIdx)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val p = exoPlayer
        val st = _state.value
        if (fromIndex !in st.queue.indices || toIndex !in st.queue.indices || fromIndex == toIndex) return
        val mutable = st.queue.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        p?.moveMediaItem(fromIndex, toIndex)
        val curId = st.currentTrack?.id
        val newCurrentIdx = mutable.indexOfFirst { it.id == curId }.coerceAtLeast(0)
        _state.value = st.copy(queue = mutable, currentIndex = newCurrentIdx)
    }

    /**
     * Shuffles only tracks after `currentIndex` so playback never cuts off or duplicates Now Playing.
     */
    fun shuffleUpcomingQueue() {
        val p = exoPlayer
        val st = _state.value
        val curIdx = st.currentIndex
        if (curIdx < 0 || st.queue.size - (curIdx + 1) < 2) return
        val prefix = st.queue.take(curIdx + 1)
        val upcomingShuffled = st.queue.drop(curIdx + 1).shuffled()
        val newQueue = prefix + upcomingShuffled
        if (p != null) {
            val tailStart = curIdx + 1
            if (p.mediaItemCount > tailStart) {
                p.removeMediaItems(tailStart, p.mediaItemCount)
            }
            val newTailItems = upcomingShuffled.map { buildMediaItem(it) }
            p.addMediaItems(tailStart, newTailItems)
        }
        _state.value = st.copy(queue = newQueue)
    }

    /**
     * Removes only upcoming tracks after `currentIndex`, preserving Now Playing and History.
     */
    fun clearUpcomingQueue() {
        val p = exoPlayer
        val st = _state.value
        val curIdx = st.currentIndex
        if (curIdx < 0 || curIdx >= st.queue.lastIndex) return
        val kept = st.queue.take(curIdx + 1)
        if (p != null) {
            val tailStart = curIdx + 1
            if (p.mediaItemCount > tailStart) {
                p.removeMediaItems(tailStart, p.mediaItemCount)
            }
        }
        _state.value = st.copy(queue = kept)
    }

    fun applySoundPreset(preset: SoundPreset) {
        audioEffects.setPreset(preset)
    }

    fun applyVolumeNormalization(enabled: Boolean) {
        audioEffects.setVolumeNormalization(enabled)
    }

    fun applyCrossfadeSeconds(seconds: Int) {
        _state.value = _state.value.copy(crossfadeSeconds = seconds.coerceIn(0, 12))
    }

    fun applyPlaybackSpeed(speed: Float) {
        _state.value = _state.value.copy(playbackSpeed = speed)
        exoPlayer?.playbackParameters = PlaybackParameters(speed)
    }

    fun applyAudioQualityAndReloadIfPlaying(kbps: Int) {
        val oldKbps = _state.value.preferredKbps
        _state.value = _state.value.copy(preferredKbps = kbps)
        if (oldKbps == kbps) return
        val p = exoPlayer ?: return
        val curTrack = _state.value.currentTrack ?: return
        if (curTrack.isLocal) return
        val savedPosition = p.currentPosition.coerceAtLeast(_state.value.positionMs).coerceAtLeast(0L)
        val wasPlaying = p.isPlaying
        val items = _state.value.queue.map { buildMediaItem(it) }
        val curIndex = _state.value.currentIndex.coerceAtLeast(0)
        p.setMediaItems(items, curIndex, savedPosition)
        p.prepare()
        if (wasPlaying) {
            p.play()
        }
    }
}
