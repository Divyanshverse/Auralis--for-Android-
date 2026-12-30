package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LyricsResult
import com.example.model.RepeatModeState
import com.example.model.SleepTimerOption
import com.example.model.SongTrack
import com.example.player.PlayerPlaybackState
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ArtworkWithFallback
import com.example.ui.components.PulsingSkeletonBox
import com.example.ui.components.formatDurationMmSs
import com.example.ui.components.formatMillisMmSs
import com.example.ui.components.springPressClickable
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PbCardBorder
import com.example.ui.theme.PbDeepChrome
import com.example.ui.theme.PbElevatedCard
import com.example.ui.theme.PbEmerald
import com.example.ui.theme.PbEmeraldSubtle
import com.example.ui.theme.PbInteractiveSurface
import com.example.ui.theme.PbTextDim
import com.example.ui.theme.PbTextMuted
import com.example.ui.theme.PbTextOnEmerald
import com.example.ui.theme.PbTextPrimary
import com.example.ui.theme.PbTextSecondary
import com.example.ui.theme.computeAmbientPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DockedMiniPlayer(
    playerState: PlayerPlaybackState,
    isLiked: Boolean,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleLike: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit
) {
    val track = playerState.currentTrack ?: return
    val haptic = LocalHapticFeedback.current
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    val progressFraction = if (playerState.durationMs > 0L) {
        (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PbDeepChrome)
            .border(width = 0.5.dp, color = PbCardBorder)
            .pointerInput(track.id) {
                detectDragGestures(
                    onDragStart = {
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragEnd = {
                        if (dragY < -70f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onExpand()
                        } else if (dragX < -100f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipNext()
                        } else if (dragX > 100f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipPrevious()
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragX += dragAmount.x
                        dragY += dragAmount.y
                    }
                )
            }
            .clickable { onExpand() }
            .testTag("docked_mini_player")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkWithFallback(
                artworkUrl = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.size(46.dp),
                shape = RoundedCornerShape(10.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee()
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleLike()
                },
                modifier = Modifier
                    .size(42.dp)
                    .testTag("mini_player_like_button")
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (isLiked) PbEmerald else PbTextMuted
                )
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(PbEmerald)
                    .springPressClickable { onTogglePlayPause() }
                    .testTag("mini_player_play_pause_button"),
                contentAlignment = Alignment.Center
            ) {
                if (playerState.isBuffering) {
                    CircularProgressIndicator(
                        color = PbTextOnEmerald,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                        tint = PbTextOnEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Thin #1DB954 progress bar along bottom edge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(PbInteractiveSurface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progressFraction)
                    .fillMaxHeight()
                    .background(PbEmerald)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FullScreenNowPlayingSheet(
    visible: Boolean,
    playerState: PlayerPlaybackState,
    isLiked: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    showLyrics: Boolean,
    showQueue: Boolean,
    lyricsResult: LyricsResult?,
    isLoadingLyrics: Boolean,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSeconds: Int,
    autoPlaySimilar: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onDownloadOffline: () -> Unit,
    onOpenShareCard: () -> Unit,
    onOpenSoundSheet: () -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onToggleAutoPlaySimilar: (Boolean) -> Unit,
    onNavigateToArtist: () -> Unit,
    onNavigateToAlbum: () -> Unit,
    onOpenContextMenu: () -> Unit
) {
    val track = playerState.currentTrack
    AnimatedVisibility(
        visible = visible && track != null,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
    ) {
        if (track != null) {
            BackHandler {
                when {
                    showQueue -> onToggleQueue()
                    showLyrics -> onToggleLyrics()
                    else -> onDismiss()
                }
            }

            val palette = computeAmbientPalette(track.id, track.title)
            val radialPrimary by animateColorAsState(
                targetValue = palette.primaryColor,
                animationSpec = tween(700),
                label = "np_radial_primary"
            )
            val radialSecondary by animateColorAsState(
                targetValue = palette.secondaryColor,
                animationSpec = tween(700),
                label = "np_radial_secondary"
            )

            val backgroundBrush = Brush.radialGradient(
                colors = listOf(radialPrimary, radialSecondary, PbDeepChrome),
                radius = 1200f
            )

            val artworkScale by animateFloatAsState(
                targetValue = if (playerState.isPlaying) 1.0f else 0.92f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 340f),
                label = "artwork_playing_scale"
            )

            var showSleepMenu by remember { mutableStateOf(false) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PbDeepChrome)
                    .background(backgroundBrush)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .testTag("full_screen_now_playing")
            ) {
                // Top Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("now_playing_collapse_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Collapse Player",
                            tint = PbTextPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = when {
                                showLyrics -> "SYNCED LYRICS"
                                showQueue -> "PLAYBACK QUEUE"
                                else -> "NOW PLAYING"
                            },
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PbEmerald
                        )
                        if (track.album.isNotBlank()) {
                            Text(
                                text = track.album,
                                style = MaterialTheme.typography.bodySmall,
                                color = PbTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clickable { onNavigateToAlbum() }
                                    .padding(horizontal = 8.dp)
                            )
                        }
                    }

                    IconButton(onClick = onOpenContextMenu) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More Options",
                            tint = PbTextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Center Content: Artwork OR Synced Lyrics OR Queue Drawer
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        showLyrics -> {
                            SyncedLyricsPanel(
                                lyricsResult = lyricsResult,
                                isLoading = isLoadingLyrics,
                                positionMs = playerState.positionMs,
                                isLocalTrack = track.isLocal,
                                onSeekTo = onSeekTo
                            )
                        }
                        showQueue -> {
                            QueueDrawerPanel(
                                queue = playerState.queue,
                                currentIndex = playerState.currentIndex,
                                isPlaying = playerState.isPlaying,
                                autoPlaySimilar = autoPlaySimilar,
                                onToggleAutoPlaySimilar = onToggleAutoPlaySimilar,
                                onPlayIndex = onPlayQueueIndex,
                                onRemoveIndex = onRemoveQueueIndex,
                                onMoveItem = onMoveQueueItem
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.88f)
                                        .aspectRatio(1f)
                                        .scale(artworkScale),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ArtworkWithFallback(
                                        artworkUrl = track.artworkUrl,
                                        contentDescription = track.title,
                                        modifier = Modifier.fillMaxSize(),
                                        shape = RoundedCornerShape(26.dp)
                                    )
                                }

                                // Floating Synced Lyrics Overlay with automatic scrolling & highlight animations
                                FloatingSyncedLyricsOverlay(
                                    visible = !track.isLocal && lyricsResult?.lines?.isNotEmpty() == true,
                                    lyricsResult = lyricsResult,
                                    positionMs = playerState.positionMs,
                                    isPlaying = playerState.isPlaying,
                                    onExpand = onToggleLyrics,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth(0.94f)
                                        .padding(bottom = 10.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Track Title, Clickable Artist, Like, Download, Share Card Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee()
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.titleMedium,
                            color = PbTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { onNavigateToArtist() }
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // 1-Tap Download for Offline button
                    IconButton(
                        onClick = onDownloadOffline,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(PbElevatedCard)
                            .testTag("now_playing_download_button")
                    ) {
                        if (isDownloading) {
                            CircularProgressIndicator(
                                color = PbEmerald,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (isDownloaded || track.isLocal) Icons.Default.DownloadDone else Icons.Default.Download,
                                contentDescription = "Download for Offline",
                                tint = if (isDownloaded || track.isLocal) PbEmerald else PbTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Share Card button
                    IconButton(
                        onClick = onOpenShareCard,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(PbElevatedCard)
                            .testTag("now_playing_share_card_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share Card",
                            tint = PbEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Like button
                    IconButton(
                        onClick = onToggleLike,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(PbElevatedCard)
                            .testTag("now_playing_like_button")
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (isLiked) PbEmerald else PbTextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Dual-layer Seekbar (Buffered Progress + #1DB954 Elapsed Bar) + JetBrains Mono timestamps
                DualLayerSeekBar(
                    positionMs = playerState.positionMs,
                    bufferedPositionMs = playerState.bufferedPositionMs,
                    durationMs = playerState.durationMs,
                    onSeekTo = onSeekTo
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Transport Row: Shuffle, Previous, Play/Pause, Next, Repeat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (playerState.shuffleEnabled) PbEmerald else PbTextMuted,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(
                        onClick = onSkipPrevious,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("now_playing_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = PbTextPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(PbEmerald)
                            .springPressClickable { onTogglePlayPause() }
                            .testTag("now_playing_play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (playerState.isBuffering) {
                            CircularProgressIndicator(
                                color = PbTextOnEmerald,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                tint = PbTextOnEmerald,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("now_playing_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = PbTextPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier.size(48.dp)
                    ) {
                        val icon = when (playerState.repeatMode) {
                            RepeatModeState.ONE -> Icons.Default.RepeatOne
                            else -> Icons.Default.Repeat
                        }
                        val tint = if (playerState.repeatMode != RepeatModeState.OFF) PbEmerald else PbTextMuted
                        Icon(
                            imageVector = icon,
                            contentDescription = "Repeat Mode",
                            tint = tint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Bottom Action Bar: Sound, Sleep Timer, Lyrics, Queue
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PbElevatedCard)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(18.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BottomPlayerActionPill(
                        icon = Icons.Default.Tune,
                        label = "Sound",
                        isActive = false,
                        onClick = onOpenSoundSheet
                    )

                    Box {
                        val sleepLabel = when {
                            sleepRemainingSeconds > 0 -> formatDurationMmSs(sleepRemainingSeconds)
                            sleepTimerOption == SleepTimerOption.END_OF_TRACK -> "Track End"
                            else -> "Sleep"
                        }
                        BottomPlayerActionPill(
                            icon = Icons.Default.Bedtime,
                            label = sleepLabel,
                            isActive = sleepTimerOption != SleepTimerOption.OFF,
                            onClick = { showSleepMenu = true }
                        )
                        DropdownMenu(
                            expanded = showSleepMenu,
                            onDismissRequest = { showSleepMenu = false },
                            modifier = Modifier.background(PbElevatedCard)
                        ) {
                            SleepTimerOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Sleep Timer: ${opt.label}",
                                            color = if (sleepTimerOption == opt) PbEmerald else PbTextPrimary,
                                            fontWeight = if (sleepTimerOption == opt) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        onSelectSleepTimer(opt)
                                        showSleepMenu = false
                                    }
                                )
                            }
                        }
                    }

                    BottomPlayerActionPill(
                        icon = Icons.Default.Lyrics,
                        label = "Lyrics",
                        isActive = showLyrics,
                        onClick = onToggleLyrics
                    )

                    BottomPlayerActionPill(
                        icon = Icons.Default.QueueMusic,
                        label = "Queue (${playerState.queue.size})",
                        isActive = showQueue,
                        onClick = onToggleQueue
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomPlayerActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) PbEmeraldSubtle else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isActive) PbEmerald else PbTextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isActive) PbEmerald else PbTextSecondary,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun DualLayerSeekBar(
    positionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val elapsedFraction = if (isDragging) {
        dragFraction
    } else {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }
    val bufferedFraction = (bufferedPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            // Underlying buffered progress track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(PbInteractiveSurface)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(bufferedFraction)
                        .fillMaxHeight()
                        .background(PbTextDim.copy(alpha = 0.45f))
                )
            }

            Slider(
                value = elapsedFraction,
                onValueChange = {
                    isDragging = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    val targetMs = (dragFraction * safeDuration).toLong()
                    isDragging = false
                    onSeekTo(targetMs)
                },
                colors = SliderDefaults.colors(
                    thumbColor = PbEmerald,
                    activeTrackColor = PbEmerald,
                    inactiveTrackColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val displayPos = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs
            Text(
                text = formatMillisMmSs(displayPos),
                fontFamily = JetBrainsMono,
                fontSize = 11.sp,
                color = PbTextSecondary
            )
            Text(
                text = formatMillisMmSs(durationMs),
                fontFamily = JetBrainsMono,
                fontSize = 11.sp,
                color = PbTextMuted
            )
        }
    }
}

@Composable
private fun FloatingSyncedLyricsOverlay(
    visible: Boolean,
    lyricsResult: LyricsResult?,
    positionMs: Long,
    isPlaying: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = lyricsResult?.lines.orEmpty()
    val lookaheadMs = positionMs + 150L
    val activeIndex = remember(lines, lookaheadMs) {
        if (lines.isEmpty()) -1
        else lines.indexOfLast { it.timestampMs <= lookaheadMs }.coerceAtLeast(0)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "floating_lyrics_pulse")
    val dotPulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floating_lyrics_dot_alpha"
    )

    AnimatedVisibility(
        visible = visible && activeIndex >= 0,
        enter = fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 2 },
        exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 2 },
        modifier = modifier
    ) {
        val currentLineText = lines.getOrNull(activeIndex)?.text.orEmpty()
        val nextLineText = lines.getOrNull(activeIndex + 1)?.text.orEmpty()
        val activeColor by animateColorAsState(
            targetValue = if (isPlaying) PbEmerald else PbTextPrimary,
            animationSpec = tween(260),
            label = "floating_line_color"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            PbDeepChrome.copy(alpha = 0.78f),
                            PbElevatedCard.copy(alpha = 0.88f)
                        )
                    )
                )
                .border(1.dp, PbEmerald.copy(alpha = if (isPlaying) 0.38f else 0.18f), RoundedCornerShape(18.dp))
                .clickable { onExpand() }
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("floating_synced_lyrics_overlay"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Subtle pulsing live indicator bar
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        PbEmerald.copy(alpha = if (isPlaying) dotPulseAlpha else 0.45f)
                    )
            )
            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = activeIndex to currentLineText,
                    transitionSpec = {
                        (slideInVertically(tween(300)) { height -> height / 2 } + fadeIn(tween(260))) togetherWith
                            (slideOutVertically(tween(260)) { height -> -height / 2 } + fadeOut(tween(180)))
                    },
                    label = "floating_lyric_active_scroll"
                ) { (_, text) ->
                    Text(
                        text = text,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = activeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (nextLineText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    AnimatedContent(
                        targetState = (activeIndex + 1) to nextLineText,
                        transitionSpec = {
                            fadeIn(tween(280)) togetherWith fadeOut(tween(180))
                        },
                        label = "floating_lyric_next_preview"
                    ) { (_, nextText) ->
                        Text(
                            text = nextText,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = PbTextSecondary.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.Lyrics,
                contentDescription = "Expand Synced Lyrics",
                tint = PbEmerald.copy(alpha = 0.9f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SyncedLyricsPanel(
    lyricsResult: LyricsResult?,
    isLoading: Boolean,
    positionMs: Long,
    isLocalTrack: Boolean,
    onSeekTo: (Long) -> Unit
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    // Apply +0.15s (+150ms) vocal lookahead
    val lookaheadMs = positionMs + 150L
    val lines = lyricsResult?.lines.orEmpty()

    val activeIndex = remember(lines, lookaheadMs) {
        if (lines.isEmpty()) -1
        else lines.indexOfLast { it.timestampMs <= lookaheadMs }.coerceAtLeast(0)
    }

    var userDragging by remember { mutableStateOf(false) }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            userDragging = true
        } else if (userDragging) {
            delay(3500L)
            userDragging = false
        }
    }

    LaunchedEffect(activeIndex, lyricsResult?.trackId, userDragging) {
        if (!userDragging && activeIndex >= 0 && lines.isNotEmpty()) {
            val scrollTarget = (activeIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(scrollTarget)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(PbElevatedCard.copy(alpha = 0.88f))
            .border(1.dp, PbCardBorder, RoundedCornerShape(22.dp))
            .padding(16.dp)
            .testTag("synced_lyrics_panel")
    ) {
        when {
            isLocalTrack -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Local Device Audio",
                        style = MaterialTheme.typography.titleMedium,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Online LRCLIB lyrics lookup is bypassed for privacy on local files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
            isLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
                ) {
                    repeat(6) { idx ->
                        PulsingSkeletonBox(
                            modifier = Modifier
                                .fillMaxWidth(if (idx % 2 == 0) 0.85f else 0.65f)
                                .height(22.dp)
                        )
                    }
                }
            }
            lines.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Lyrics Not Found on LRCLIB",
                        style = MaterialTheme.typography.titleMedium,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Enjoy the instrumental or tap Share Card to write a custom quote.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 56.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        itemsIndexed(lines, key = { idx, line -> "${idx}_${line.timestampMs}" }) { idx, line ->
                            val isActive = idx == activeIndex
                            val isPast = idx < activeIndex
                            val textColor by animateColorAsState(
                                targetValue = when {
                                    isActive -> PbEmerald
                                    isPast -> PbTextDim
                                    else -> PbTextSecondary
                                },
                                animationSpec = tween(260),
                                label = "lyric_line_color_$idx"
                            )
                            val lineAlpha by animateFloatAsState(
                                targetValue = when {
                                    isActive -> 1.0f
                                    isPast -> 0.52f
                                    else -> 0.82f
                                },
                                animationSpec = tween(260),
                                label = "lyric_line_alpha_$idx"
                            )
                            val lineScale by animateFloatAsState(
                                targetValue = if (isActive) 1.03f else 0.98f,
                                animationSpec = spring(dampingRatio = 0.75f, stiffness = 360f),
                                label = "lyric_line_scale_$idx"
                            )
                            val barAlpha by animateFloatAsState(
                                targetValue = if (isActive) 1.0f else 0f,
                                animationSpec = tween(240),
                                label = "lyric_bar_alpha_$idx"
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isActive) PbEmeraldSubtle.copy(alpha = 0.55f) else Color.Transparent
                                    )
                                    .clickable {
                                        userDragging = false
                                        onSeekTo(line.timestampMs)
                                    }
                                    .padding(vertical = 6.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(if (isActive) 22.dp else 14.dp)
                                        .alpha(barAlpha)
                                        .clip(RoundedCornerShape(50))
                                        .background(PbEmerald)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = line.text,
                                    fontSize = if (isActive) 21.sp else 17.sp,
                                    lineHeight = if (isActive) 28.sp else 24.sp,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = textColor,
                                    modifier = Modifier
                                        .weight(1f)
                                        .graphicsLayer {
                                            scaleX = lineScale
                                            scaleY = lineScale
                                            alpha = lineAlpha
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        }
                                )
                            }
                        }
                    }

                    // Floating "Sync to Live" button when user scrolls away manually
                    AnimatedVisibility(
                        visible = userDragging && activeIndex >= 0,
                        enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 2 },
                        exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 2 },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PbDeepChrome.copy(alpha = 0.92f))
                                .border(1.dp, PbEmerald.copy(alpha = 0.6f), RoundedCornerShape(50))
                                .clickable {
                                    userDragging = false
                                    coroutineScope.launch {
                                        listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .testTag("lyrics_resync_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lyrics,
                                contentDescription = "Sync to Live Lyrics",
                                tint = PbEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Sync to Live",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = PbEmerald
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueDrawerPanel(
    queue: List<SongTrack>,
    currentIndex: Int,
    isPlaying: Boolean,
    autoPlaySimilar: Boolean,
    onToggleAutoPlaySimilar: (Boolean) -> Unit,
    onPlayIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(PbElevatedCard.copy(alpha = 0.92f))
            .border(1.dp, PbCardBorder, RoundedCornerShape(22.dp))
            .padding(14.dp)
            .testTag("queue_drawer_panel")
    ) {
        // Auto-Play Similar Songs Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(PbInteractiveSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto-Play Similar Songs",
                    style = MaterialTheme.typography.titleSmall,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Keep music playing when the queue ends",
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextMuted
                )
            }
            Switch(
                checked = autoPlaySimilar,
                onCheckedChange = onToggleAutoPlaySimilar,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PbTextOnEmerald,
                    checkedTrackColor = PbEmerald
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(queue, key = { idx, s -> "q_${idx}_${s.id}" }) { idx, song ->
                val isCurrent = idx == currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isCurrent) PbEmeraldSubtle else Color.Transparent)
                        .clickable { onPlayIndex(idx) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isCurrent) {
                        AnimatedEqualizerBars(isPlaying = isPlaying)
                    } else {
                        Text(
                            text = "%02d".format(idx + 1),
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = PbTextDim,
                            modifier = Modifier.width(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isCurrent) PbEmerald else PbTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = PbTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { onMoveItem(idx, idx - 1) },
                        enabled = idx > 0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Move Up",
                            tint = if (idx > 0) PbTextSecondary else PbTextDim.copy(alpha = 0.25f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { onMoveItem(idx, idx + 1) },
                        enabled = idx < queue.lastIndex,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = "Move Down",
                            tint = if (idx < queue.lastIndex) PbTextSecondary else PbTextDim.copy(alpha = 0.25f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (!isCurrent) {
                        IconButton(
                            onClick = { onRemoveIndex(idx) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove from Queue",
                                tint = PbTextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
