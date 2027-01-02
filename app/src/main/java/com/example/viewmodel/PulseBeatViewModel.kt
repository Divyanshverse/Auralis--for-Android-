package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CachedHomeMixSnapshot
import com.example.data.CustomPlaylistModel
import com.example.data.DownloadedSongEntity
import com.example.data.FeedbackReportEntity
import com.example.data.LikedSongEntity
import com.example.data.ListeningStatsEntity
import com.example.data.PulseBeatRepository
import com.example.data.UserAccountEntity
import com.example.data.UserAudioPreferences
import com.example.model.AlbumSummary
import com.example.model.ArtistRadioData
import com.example.model.ArtistSummary
import com.example.model.AudioQualityOption
import com.example.model.BrowseVibeSpec
import com.example.model.BrowseVibeSpecs
import com.example.model.DailyMixCardData
import com.example.model.DiscoverWeeklyData
import com.example.model.DiscoveryLanguage
import com.example.model.DiscoveryMood
import com.example.model.LyricsResult
import com.example.model.PlaylistSummary
import com.example.model.SleepTimerOption
import com.example.model.SongTrack
import com.example.model.SoundPreset
import com.example.model.TimeOfDayMixData
import com.example.model.TimeOfDaySlot
import com.example.network.MirrorHealthStatus
import com.example.network.MusicApiClient
import com.example.network.SearchAllResults
import com.example.player.AudioCacheSingleton
import com.example.player.PlayerPlaybackState
import com.example.player.PulseBeatPlayerManager
import com.example.recommendation.AuralisRecommendationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

data class BatchDownloadState(
    val isActive: Boolean = false,
    val collectionId: String = "",
    val collectionTitle: String = "",
    val total: Int = 0,
    val completed: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val currentTrackTitle: String = ""
) {
    val finishedCount: Int get() = completed + failed
    val progress: Float
        get() = if (total <= 0) 0f else (finishedCount.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

enum class BottomNavTab {
    HOME, SEARCH, LIBRARY, WRAPPED, LOCAL
}

enum class LibrarySubTab {
    LIKED, PLAYLISTS, DOWNLOADS
}

enum class SearchFilterCategory(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists")
}

sealed class DetailDestination {
    data class CustomPlaylist(val playlistId: String) : DetailDestination()
    data class RemoteAlbum(val albumId: String, val initialTitle: String, val initialArtwork: String = "") : DetailDestination()
    data class RemoteArtist(val artistId: String, val initialName: String, val initialArtwork: String = "") : DetailDestination()
    data class RemotePlaylist(val playlistId: String, val initialTitle: String, val initialArtwork: String = "") : DetailDestination()
}

data class DiscoveryCarousel(
    val id: String,
    val title: String,
    val subtitle: String,
    val query: String,
    val songs: List<SongTrack> = emptyList(),
    val isLoading: Boolean = true
)

data class DuplicateTrackPrompt(
    val playlistId: String,
    val playlistName: String,
    val track: SongTrack
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class PulseBeatViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    val repository = PulseBeatRepository(appContext)
    val apiClient = MusicApiClient(appContext)

    // Navigation & Overlay States
    private val _selectedTab = MutableStateFlow(BottomNavTab.HOME)
    val selectedTab: StateFlow<BottomNavTab> = _selectedTab.asStateFlow()

    private val _librarySubTab = MutableStateFlow(LibrarySubTab.LIKED)
    val librarySubTab: StateFlow<LibrarySubTab> = _librarySubTab.asStateFlow()

    private val _detailStack = MutableStateFlow<List<DetailDestination>>(emptyList())
    val detailStack: StateFlow<List<DetailDestination>> = _detailStack.asStateFlow()

    private val _isNowPlayingExpanded = MutableStateFlow(false)
    val isNowPlayingExpanded: StateFlow<Boolean> = _isNowPlayingExpanded.asStateFlow()

    private val _showLyricsInPlayer = MutableStateFlow(false)
    val showLyricsInPlayer: StateFlow<Boolean> = _showLyricsInPlayer.asStateFlow()

    private val _showQueueDrawer = MutableStateFlow(false)
    val showQueueDrawer: StateFlow<Boolean> = _showQueueDrawer.asStateFlow()

    private val _showSoundSheet = MutableStateFlow(false)
    val showSoundSheet: StateFlow<Boolean> = _showSoundSheet.asStateFlow()

    private val _showSettingsSheet = MutableStateFlow(false)
    val showSettingsSheet: StateFlow<Boolean> = _showSettingsSheet.asStateFlow()

    private val _showAccountSheet = MutableStateFlow(false)
    val showAccountSheet: StateFlow<Boolean> = _showAccountSheet.asStateFlow()

    private val _showFeedbackDialog = MutableStateFlow(false)
    val showFeedbackDialog: StateFlow<Boolean> = _showFeedbackDialog.asStateFlow()

    private val _showMasterAdminConsole = MutableStateFlow(false)
    val showMasterAdminConsole: StateFlow<Boolean> = _showMasterAdminConsole.asStateFlow()

    private val _showTastePickerSheet = MutableStateFlow(false)
    val showTastePickerSheet: StateFlow<Boolean> = _showTastePickerSheet.asStateFlow()

    private val _shareSheetTrack = MutableStateFlow<SongTrack?>(null)
    val shareSheetTrack: StateFlow<SongTrack?> = _shareSheetTrack.asStateFlow()

    private val _contextMenuTrack = MutableStateFlow<SongTrack?>(null)
    val contextMenuTrack: StateFlow<SongTrack?> = _contextMenuTrack.asStateFlow()

    private val _addToPlaylistTrack = MutableStateFlow<SongTrack?>(null)
    val addToPlaylistTrack: StateFlow<SongTrack?> = _addToPlaylistTrack.asStateFlow()

    private val _newPlaylistWithTrackPrompt = MutableStateFlow<SongTrack?>(null)
    val newPlaylistWithTrackPrompt: StateFlow<SongTrack?> = _newPlaylistWithTrackPrompt.asStateFlow()

    private val _duplicateTrackPrompt = MutableStateFlow<DuplicateTrackPrompt?>(null)
    val duplicateTrackPrompt: StateFlow<DuplicateTrackPrompt?> = _duplicateTrackPrompt.asStateFlow()

    // Toast notification pill
    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()
    private var toastJob: Job? = null

    // Connectivity / Offline Banner
    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    // Player Playback State
    val playerState: StateFlow<PlayerPlaybackState> = PulseBeatPlayerManager.state

    // User & Scoped Data Flows
    val activeUserId: StateFlow<String> = repository.activeUserIdFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "GUEST")

    val accounts: StateFlow<List<UserAccountEntity>> = repository.observeAccounts()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val userPreferences: StateFlow<UserAudioPreferences> = activeUserId
        .flatMapLatest { repository.observeUserPreferences(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserAudioPreferences())

    val likedSongs: StateFlow<List<SongTrack>> = activeUserId
        .flatMapLatest { repository.observeLikedSongs(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentSongs: StateFlow<List<SongTrack>> = activeUserId
        .flatMapLatest { repository.observeRecentSongs(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val customPlaylists: StateFlow<List<CustomPlaylistModel>> = activeUserId
        .flatMapLatest { repository.observePlaylists(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchHistory: StateFlow<List<String>> = activeUserId
        .flatMapLatest { repository.observeSearchHistory(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val listeningStats: StateFlow<List<ListeningStatsEntity>> = activeUserId
        .flatMapLatest { repository.observeListeningStats(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val downloadedEntities: StateFlow<List<DownloadedSongEntity>> = activeUserId
        .flatMapLatest { repository.observeDownloadedSongs(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Global Master Admin Data Flows (All Users) — lazy so startup doesn't eagerly query global tables
    val allUsersPlaylists: StateFlow<List<CustomPlaylistModel>> = repository.observeAllUsersPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLikedSongEntities: StateFlow<List<LikedSongEntity>> = repository.observeAllLikedSongEntities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allListeningStats: StateFlow<List<ListeningStatsEntity>> = repository.observeAllListeningStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDownloadedEntities: StateFlow<List<DownloadedSongEntity>> = repository.observeAllDownloadedSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allFeedbackReports: StateFlow<List<FeedbackReportEntity>> = repository.observeAllFeedbackReports()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Downloading IDs in progress + batch collection download state
    private val _downloadingSongIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingSongIds: StateFlow<Set<String>> = _downloadingSongIds.asStateFlow()

    private val _batchDownloadState = MutableStateFlow(BatchDownloadState())
    val batchDownloadState: StateFlow<BatchDownloadState> = _batchDownloadState.asStateFlow()
    private var batchDownloadJob: Job? = null

    // Home Discovery, Blends, Time-of-Day, Discover Weekly, Playlists & Artist Radios
    private val _discoveryCarousels = MutableStateFlow<List<DiscoveryCarousel>>(emptyList())
    val discoveryCarousels: StateFlow<List<DiscoveryCarousel>> = _discoveryCarousels.asStateFlow()

    private val _dailyMixes = MutableStateFlow<List<DailyMixCardData>>(emptyList())
    val dailyMixes: StateFlow<List<DailyMixCardData>> = _dailyMixes.asStateFlow()

    private val _isLoadingDailyMix = MutableStateFlow(false)
    val isLoadingDailyMix: StateFlow<Boolean> = _isLoadingDailyMix.asStateFlow()

    private val _timeOfDayMixes = MutableStateFlow<List<TimeOfDayMixData>>(emptyList())
    val timeOfDayMixes: StateFlow<List<TimeOfDayMixData>> = _timeOfDayMixes.asStateFlow()

    private val _discoverWeekly = MutableStateFlow<DiscoverWeeklyData?>(null)
    val discoverWeekly: StateFlow<DiscoverWeeklyData?> = _discoverWeekly.asStateFlow()

    private val _isLoadingDiscoverWeekly = MutableStateFlow(false)
    val isLoadingDiscoverWeekly: StateFlow<Boolean> = _isLoadingDiscoverWeekly.asStateFlow()

    private val _curatedPlaylists = MutableStateFlow<List<PlaylistSummary>>(emptyList())
    val curatedPlaylists: StateFlow<List<PlaylistSummary>> = _curatedPlaylists.asStateFlow()

    private val _artistRadios = MutableStateFlow<List<ArtistRadioData>>(emptyList())
    val artistRadios: StateFlow<List<ArtistRadioData>> = _artistRadios.asStateFlow()

    private val earlySkippedIds = MutableStateFlow<Set<String>>(emptySet())
    private var discoveryJob: Job? = null
    private var lastLoadedUserId: String? = null

    // Search State & Per-Tab Pagination
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow(SearchFilterCategory.ALL)
    val searchFilter: StateFlow<SearchFilterCategory> = _searchFilter.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _isLoadingMoreSearch = MutableStateFlow(false)
    val isLoadingMoreSearch: StateFlow<Boolean> = _isLoadingMoreSearch.asStateFlow()

    private val _searchResults = MutableStateFlow(SearchAllResults())
    val searchResults: StateFlow<SearchAllResults> = _searchResults.asStateFlow()

    private var searchLoadMoreJob: Job? = null

    // Remote Detail Screen States & Pagination
    private val _remoteAlbumDetail = MutableStateFlow<AlbumSummary?>(null)
    val remoteAlbumDetail: StateFlow<AlbumSummary?> = _remoteAlbumDetail.asStateFlow()

    private val _remoteArtistDetail = MutableStateFlow<ArtistSummary?>(null)
    val remoteArtistDetail: StateFlow<ArtistSummary?> = _remoteArtistDetail.asStateFlow()

    private val _remotePlaylistDetail = MutableStateFlow<PlaylistSummary?>(null)
    val remotePlaylistDetail: StateFlow<PlaylistSummary?> = _remotePlaylistDetail.asStateFlow()

    private val _isDetailLoading = MutableStateFlow(false)
    val isDetailLoading: StateFlow<Boolean> = _isDetailLoading.asStateFlow()

    private val _detailSongsPage = MutableStateFlow(0)
    private val _detailSongsHasMore = MutableStateFlow(false)
    val detailSongsHasMore: StateFlow<Boolean> = _detailSongsHasMore.asStateFlow()

    private val _detailAlbumsPage = MutableStateFlow(0)
    private val _detailAlbumsHasMore = MutableStateFlow(false)
    val detailAlbumsHasMore: StateFlow<Boolean> = _detailAlbumsHasMore.asStateFlow()

    private val _isLoadingMoreDetail = MutableStateFlow(false)
    val isLoadingMoreDetail: StateFlow<Boolean> = _isLoadingMoreDetail.asStateFlow()
    private var detailLoadMoreJob: Job? = null

    // Synced Lyrics State
    private val _currentLyrics = MutableStateFlow<LyricsResult?>(null)
    val currentLyrics: StateFlow<LyricsResult?> = _currentLyrics.asStateFlow()

    private val _isLoadingLyrics = MutableStateFlow(false)
    val isLoadingLyrics: StateFlow<Boolean> = _isLoadingLyrics.asStateFlow()

    // Local MediaStore Audio State
    private val _localDeviceTracks = MutableStateFlow<List<SongTrack>>(emptyList())
    val localDeviceTracks: StateFlow<List<SongTrack>> = _localDeviceTracks.asStateFlow()

    private val _isScanningLocal = MutableStateFlow(false)
    val isScanningLocal: StateFlow<Boolean> = _isScanningLocal.asStateFlow()

    // Sleep Timer State
    private val _sleepTimerOption = MutableStateFlow(SleepTimerOption.OFF)
    val sleepTimerOption: StateFlow<SleepTimerOption> = _sleepTimerOption.asStateFlow()

    private val _sleepRemainingSeconds = MutableStateFlow(0)
    val sleepRemainingSeconds: StateFlow<Int> = _sleepRemainingSeconds.asStateFlow()
    private var sleepTimerJob: Job? = null

    // Cache size bytes for Settings sheet
    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    init {
        setupPlayerCallbacks()
        observeNetworkConnectivity()
        observePreferencesSyncToPlayer()
        observeDebouncedSearch()
        observeCurrentTrackForLyrics()
        // Start fast parallel Home loading immediately on launch (no blocking housekeeping ahead of it)
        loadInitialDiscoveryAndMixes()
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureGuestAccountInitialized()
            // Defer non-critical disk/network housekeeping so first Home shelf gets full bandwidth
            delay(2500L)
            refreshCacheSize()
            upgradeSavedLegacyPreviewTracks(activeUserId.value)
        }
    }

    private fun upgradeSavedLegacyPreviewTracks(userId: String) {
        viewModelScope.launch {
            val upgraded = repository.upgradeSavedPreviewTracksForUser(userId, apiClient)
            if (upgraded > 0) {
                showToast("Upgraded $upgraded saved 30s track${if (upgraded == 1) "" else "s"} to full songs")
            }
        }
    }

    fun getMirrorHealthStatuses(): List<MirrorHealthStatus> = apiClient.getMirrorHealthStatuses()

    private fun setupPlayerCallbacks() {
        PulseBeatPlayerManager.resolveOfflineFileCallback = { songId ->
            val file = File(File(appContext.filesDir, "offline_audio"), "$songId.mp4")
            if (file.exists() && file.length() > 1024L) file else null
        }

        PulseBeatPlayerManager.onGenuineListeningMilestone = { track, seconds ->
            viewModelScope.launch {
                repository.recordListeningSession(activeUserId.value, track, seconds)
            }
        }

        PulseBeatPlayerManager.onTrackPlayedOver60Percent = { track ->
            viewModelScope.launch {
                repository.recordTasteSignal(
                    userId = activeUserId.value,
                    artistName = track.artist,
                    language = track.language,
                    trackId = track.id,
                    delta = 3
                )
            }
        }

        PulseBeatPlayerManager.onTrackSkippedEarly = { skippedTrack ->
            earlySkippedIds.value = (earlySkippedIds.value + skippedTrack.id).toList().takeLast(100).toSet()
            viewModelScope.launch {
                repository.recordTasteSignal(
                    userId = activeUserId.value,
                    artistName = skippedTrack.artist,
                    language = skippedTrack.language,
                    trackId = skippedTrack.id,
                    delta = -3,
                    addSkipCooldown = true
                )
            }
        }

        PulseBeatPlayerManager.onResolveStreamFallback = { failedTrack, isPreviewUpgrade, forceSearchReplacement ->
            val resolved = apiClient.refreshFullStreamTrack(failedTrack, forceSearchReplacement = forceSearchReplacement)
            if (resolved != null && !resolved.isPreviewClip() && isPreviewUpgrade) {
                repository.replaceTrackEverywhereForUser(activeUserId.value, failedTrack.id, resolved)
            }
            resolved
        }

        PulseBeatPlayerManager.onStreamRecoveryMessage = { message ->
            showToast(message)
        }

        PulseBeatPlayerManager.onQueueNearEnd = { currentTrack ->
            if (userPreferences.value.autoPlaySimilar && !currentTrack.isLocal) {
                viewModelScope.launch {
                    val uid = activeUserId.value
                    val currentQueue = playerState.value.queue
                    val existingIds = currentQueue.map { it.id }.toSet()
                    val cooldownRecent = withContext(Dispatchers.IO) {
                        repository.getRecentCooldownSongs(uid, 60)
                    }
                    val tasteWeights = withContext(Dispatchers.IO) {
                        repository.getTasteWeightsNow(uid)
                    }
                    val cooldownIds = AuralisRecommendationEngine.buildCooldownIds(
                        recentEntities = cooldownRecent,
                        earlySkippedIds = earlySkippedIds.value,
                        persistedSkipCooldowns = tasteWeights.skipCooldownUntilMs
                    )

                    // Seed radio from 3-4 recent non-skipped tracks + a fresh chart/trending slice
                    val seedTracks = buildList {
                        add(currentTrack)
                        currentQueue.asReversed()
                            .filter { it.id != currentTrack.id && !it.isLocal && it.id !in earlySkippedIds.value }
                            .distinctBy { AuralisRecommendationEngine.normalizeArtist(it.artist).lowercase() }
                            .take(3)
                            .forEach { add(it) }
                    }.take(4)

                    val (tasteCandidates, trendingCandidates) = coroutineScope {
                        val sugDefs = seedTracks.map { seed ->
                            async { apiClient.getSongSuggestions(seed.id, seed.artist) }
                        }
                        val trendingDef = async { apiClient.fetchTrendingSongs() }
                        val allSuggestions = mutableListOf<SongTrack>()
                        sugDefs.forEach { allSuggestions.addAll(it.await()) }
                        allSuggestions to trendingDef.await()
                    }

                    val prefs = userPreferences.value
                    val seed = AuralisRecommendationEngine.dailySeed(prefs.discoveryRotationSalt) + currentQueue.size
                    val smartBatch = AuralisRecommendationEngine.blendTasteAndTrending(
                        tasteCandidates = tasteCandidates,
                        trendingCandidates = trendingCandidates,
                        cooldownIds = cooldownIds,
                        earlySkippedIds = earlySkippedIds.value,
                        tasteWeights = tasteWeights,
                        preferredLanguages = prefs.selectedLanguages,
                        seed = seed,
                        maxResults = 16,
                        excludeIds = existingIds
                    )
                    if (smartBatch.isNotEmpty()) {
                        PulseBeatPlayerManager.appendToQueue(smartBatch)
                    }
                }
            }
        }

        PulseBeatPlayerManager.onTrackEndedForSleepTimer = {
            if (_sleepTimerOption.value == SleepTimerOption.END_OF_TRACK) {
                _sleepTimerOption.value = SleepTimerOption.OFF
                _sleepRemainingSeconds.value = 0
                showToast("Sleep Timer paused playback")
                true
            } else {
                false
            }
        }
    }

    private fun observeNetworkConnectivity() {
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val checkNow = {
                val activeNet = cm.activeNetwork
                val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
                val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                _isOffline.value = !connected
            }
            checkNow()

            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _isOffline.value = false
                }

                override fun onLost(network: Network) {
                    checkNow()
                }
            })
        } catch (_: Exception) {
        }
    }

    fun retryConnectionAndReload() {
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            _isOffline.value = !connected
            if (connected) {
                showToast("Back online · Refreshing music")
                loadInitialDiscoveryAndMixes(forceRefresh = true)
            } else {
                showToast("Still offline · Playing saved & local music")
            }
        } catch (_: Exception) {
        }
    }

    private fun observePreferencesSyncToPlayer() {
        viewModelScope.launch {
            userPreferences.collectLatest { prefs ->
                PulseBeatPlayerManager.applySoundPreset(prefs.soundPreset)
                PulseBeatPlayerManager.applyVolumeNormalization(prefs.volumeNormalization)
                PulseBeatPlayerManager.applyCrossfadeSeconds(prefs.crossfadeSeconds)
                PulseBeatPlayerManager.applyPlaybackSpeed(prefs.playbackSpeed)
                PulseBeatPlayerManager.applyAudioQualityAndReloadIfPlaying(prefs.audioQuality.kbps)
            }
        }
        viewModelScope.launch {
            activeUserId.collectLatest { uid ->
                if (lastLoadedUserId != null && lastLoadedUserId != uid) {
                    earlySkippedIds.value = emptySet()
                    upgradeSavedLegacyPreviewTracks(uid)
                    loadInitialDiscoveryAndMixes(forceRefresh = false)
                }
                lastLoadedUserId = uid
            }
        }
    }

    private fun observeDebouncedSearch() {
        viewModelScope.launch {
            _searchQuery
                .debounce(300L)
                .distinctUntilChanged()
                .collectLatest { query ->
                    searchLoadMoreJob?.cancel()
                    _isLoadingMoreSearch.value = false
                    val trimmed = query.trim()
                    if (trimmed.isEmpty()) {
                        _searchResults.value = SearchAllResults()
                        _isSearching.value = false
                        return@collectLatest
                    }
                    _isSearching.value = true
                    val results = coroutineScope {
                        val songsDef = async { apiClient.searchSongsPaginated(trimmed, page = 0, limit = 25) }
                        val albumsDef = async { apiClient.searchAlbumsPaginated(trimmed, page = 0, limit = 40) }
                        val artistsDef = async { apiClient.searchArtistsPaginated(trimmed, page = 0, limit = 40) }
                        val playlistsDef = async { apiClient.searchPlaylistsPaginated(trimmed, page = 0, limit = 10) }

                        val songsPage0 = songsDef.await()
                        val albumsPage0 = albumsDef.await()
                        val artistsPage0 = artistsDef.await()
                        val playlistsPage0 = playlistsDef.await()

                        val rankedSongs = com.example.network.SearchRanker.rankSongs(
                            query = trimmed,
                            songs = songsPage0.items.distinctBy { it.id }
                        )

                        SearchAllResults(
                            songs = rankedSongs,
                            songsTotal = songsPage0.total,
                            songsPage = 0,
                            songsHasMore = songsPage0.hasMore,
                            albums = albumsPage0.items.distinctBy { it.id },
                            albumsTotal = albumsPage0.total,
                            albumsPage = 0,
                            albumsHasMore = albumsPage0.hasMore,
                            artists = artistsPage0.items.distinctBy { it.id },
                            artistsTotal = artistsPage0.total,
                            artistsPage = 0,
                            artistsHasMore = artistsPage0.hasMore,
                            playlists = playlistsPage0.items.distinctBy { it.id },
                            playlistsTotal = playlistsPage0.total,
                            playlistsPage = 0,
                            playlistsHasMore = playlistsPage0.hasMore
                        )
                    }
                    _searchResults.value = results
                    _isSearching.value = false
                    if (trimmed.length >= 3 && results.songs.isNotEmpty()) {
                        repository.addSearchQuery(activeUserId.value, trimmed)
                    }
                }
        }
    }

    /**
     * Infinite-scroll pagination loader for the active search tab (or Songs on the "All" tab).
     * Deduplicates all items by `id` (`distinctBy { it.id }`) before updating state.
     */
    fun loadMoreSearchResults() {
        val query = _searchQuery.value.trim()
        if (query.isEmpty() || _isSearching.value || _isLoadingMoreSearch.value) return
        val current = _searchResults.value
        val activeFilter = _searchFilter.value

        val canLoadMore = when (activeFilter) {
            SearchFilterCategory.ALL, SearchFilterCategory.SONGS -> current.songsHasMore
            SearchFilterCategory.ALBUMS -> current.albumsHasMore
            SearchFilterCategory.ARTISTS -> current.artistsHasMore
            SearchFilterCategory.PLAYLISTS -> current.playlistsHasMore
        }
        if (!canLoadMore) return

        searchLoadMoreJob?.cancel()
        searchLoadMoreJob = viewModelScope.launch {
            _isLoadingMoreSearch.value = true
            try {
                when (activeFilter) {
                    SearchFilterCategory.ALL, SearchFilterCategory.SONGS -> {
                        val nextPage = current.songsPage + 1
                        val pageRes = apiClient.searchSongsPaginated(query, page = nextPage, limit = 40)
                        val merged = (current.songs + pageRes.items).distinctBy { it.id }
                        val addedNew = merged.size > current.songs.size
                        _searchResults.value = _searchResults.value.copy(
                            songs = merged,
                            songsPage = nextPage,
                            songsTotal = maxOf(current.songsTotal, pageRes.total, merged.size),
                            songsHasMore = addedNew && pageRes.hasMore
                        )
                    }
                    SearchFilterCategory.ALBUMS -> {
                        val nextPage = current.albumsPage + 1
                        val pageRes = apiClient.searchAlbumsPaginated(query, page = nextPage, limit = 40)
                        val merged = (current.albums + pageRes.items).distinctBy { it.id }
                        val addedNew = merged.size > current.albums.size
                        _searchResults.value = _searchResults.value.copy(
                            albums = merged,
                            albumsPage = nextPage,
                            albumsTotal = maxOf(current.albumsTotal, pageRes.total, merged.size),
                            albumsHasMore = addedNew && pageRes.hasMore
                        )
                    }
                    SearchFilterCategory.ARTISTS -> {
                        val nextPage = current.artistsPage + 1
                        val pageRes = apiClient.searchArtistsPaginated(query, page = nextPage, limit = 40)
                        val merged = (current.artists + pageRes.items).distinctBy { it.id }
                        val addedNew = merged.size > current.artists.size
                        _searchResults.value = _searchResults.value.copy(
                            artists = merged,
                            artistsPage = nextPage,
                            artistsTotal = maxOf(current.artistsTotal, pageRes.total, merged.size),
                            artistsHasMore = addedNew && pageRes.hasMore
                        )
                    }
                    SearchFilterCategory.PLAYLISTS -> {
                        val nextPage = current.playlistsPage + 1
                        val pageRes = apiClient.searchPlaylistsPaginated(query, page = nextPage, limit = 40)
                        val merged = (current.playlists + pageRes.items).distinctBy { it.id }
                        val addedNew = merged.size > current.playlists.size
                        _searchResults.value = _searchResults.value.copy(
                            playlists = merged,
                            playlistsPage = nextPage,
                            playlistsTotal = maxOf(current.playlistsTotal, pageRes.total, merged.size),
                            playlistsHasMore = addedNew && pageRes.hasMore
                        )
                    }
                }
            } finally {
                _isLoadingMoreSearch.value = false
            }
        }
    }

    private fun observeCurrentTrackForLyrics() {
        var lastFetchedId: String? = null
        viewModelScope.launch {
            playerState.collectLatest { st ->
                val track = st.currentTrack ?: return@collectLatest
                if (track.id == lastFetchedId) return@collectLatest
                lastFetchedId = track.id
                repository.recordRecentSong(activeUserId.value, track)
                _isLoadingLyrics.value = true
                _currentLyrics.value = apiClient.fetchLyrics(track)
                _isLoadingLyrics.value = false
            }
        }
    }

    /**
     * Full fast parallel Home loader:
     * - Shows existing skeleton placeholders immediately on frame 0 (no blocking DB waits).
     * - Hydrates cached Home snapshot in parallel for instant warm-start content without blocking HTTP.
     * - Launches all 6 earlier Home discovery sections concurrently against the racing
     *   `saavnx.vercel.app` ↔ `saavn.sumit.co` mirror client (with Audius backup):
     *   1) 5 Mood & Activity shelves
     *   2) 4 Time-of-Day dynamic mixes
     *   3) Curated remote playlists
     *   4) Artist radios with live artwork lookup
     *   5) Discover Weekly hidden gems
     *   6) Daily Mixes & multi-artist blends
     */
    fun loadInitialDiscoveryAndMixes(forceRefresh: Boolean = false, expandShelves: Boolean = true) {
        discoveryJob?.cancel()
        discoveryJob = viewModelScope.launch {
            if (forceRefresh) {
                apiClient.clearMemoryAndHttpCache()
            }
            val uid = activeUserId.value
            val prefs = userPreferences.value
            val stats = listeningStats.value
            val liked = likedSongs.value
            val recent = recentSongs.value
            val seed = AuralisRecommendationEngine.dailySeed(prefs.discoveryRotationSalt)

            val shelfSpecs = AuralisRecommendationEngine.planMoodActivityShelves(
                selectedLanguages = prefs.selectedLanguages,
                selectedMoods = prefs.selectedMoods,
                seed = seed
            )

            // 0. Show skeletons IMMEDIATELY before any disk or network I/O
            if (_discoveryCarousels.value.isEmpty() || forceRefresh) {
                _discoveryCarousels.value = shelfSpecs.map { spec ->
                    DiscoveryCarousel(spec.id, spec.title, spec.subtitle, spec.query, isLoading = true)
                }
            }
            if (_discoverWeekly.value == null || forceRefresh) {
                _isLoadingDiscoverWeekly.value = true
            }
            if (_dailyMixes.value.isEmpty() || forceRefresh) {
                _isLoadingDailyMix.value = true
            }
            if (forceRefresh) {
                _timeOfDayMixes.value = emptyList()
            }

            // Prepare taste & cooldown state in parallel so network calls start with zero delay
            val cooldownAndTasteDeferred = async(Dispatchers.IO) {
                val cooldownRecent = repository.getRecentCooldownSongs(uid, 60)
                val tasteWeights = repository.getTasteWeightsNow(uid)
                val cooldownIds = AuralisRecommendationEngine.buildCooldownIds(
                    recentEntities = cooldownRecent,
                    earlySkippedIds = earlySkippedIds.value,
                    persistedSkipCooldowns = tasteWeights.skipCooldownUntilMs
                )
                cooldownIds to tasteWeights
            }

            // Track whether we received any live songs so we only drop cached fallback when live succeeds
            var savedLiveSongsForSnapshot = false
            var latestLiveSongsForSnapshot: List<SongTrack> = emptyList()

            // 1. Instant cached snapshot hydration in parallel (does NOT block network calls)
            if (!forceRefresh) {
                launch {
                    val cached = withContext(Dispatchers.IO) { repository.getCachedHomeSnapshot(uid) }
                    if (cached != null) {
                        val hasAnyLiveShelfSongs = _discoveryCarousels.value.any {
                            it.id != "editorial_trending" && it.songs.isNotEmpty()
                        }
                        if (!hasAnyLiveShelfSongs && cached.trendingSongs.isNotEmpty()) {
                            val quickCached = cached.trendingSongs.filter { !it.isPreviewClip() }.take(24)
                            if (quickCached.isNotEmpty() && _discoveryCarousels.value.none { it.id == "editorial_trending" }) {
                                val cachedShelf = DiscoveryCarousel(
                                    id = "editorial_trending",
                                    title = "Trending Now",
                                    subtitle = "Cached full tracks · updating live",
                                    query = "",
                                    songs = quickCached,
                                    isLoading = false
                                )
                                _discoveryCarousels.value = listOf(cachedShelf) + _discoveryCarousels.value
                            }
                        }
                        if (_curatedPlaylists.value.isEmpty() && cached.trendingPlaylists.isNotEmpty()) {
                            _curatedPlaylists.value = cached.trendingPlaylists
                        }
                    }
                }
            }

            // 2. Mood & Activity shelves (Phase A: first 2 immediately, Phase B: remaining 3 after 250ms)
            val shelfJobs = shelfSpecs.mapIndexed { index, spec ->
                launch {
                    if (index >= 2) {
                        delay(250L)
                    }
                    val pageRes = apiClient.searchSongsPaginated(
                        spec.query,
                        page = spec.pageIndex,
                        limit = 25,
                        allowAudiusGapFill = false
                    )
                    val raw = pageRes.items.ifEmpty {
                        if (spec.pageIndex > 0) {
                            apiClient.searchSongsPaginated(
                                spec.query,
                                page = 0,
                                limit = 25,
                                allowAudiusGapFill = false
                            ).items
                        } else {
                            emptyList()
                        }
                    }
                    val (cooldownIds, tasteWeights) = cooldownAndTasteDeferred.await()
                    val skippedIdsSnapshot = earlySkippedIds.value
                    val ranked = withContext(Dispatchers.Default) {
                        if (index == 0) {
                            AuralisRecommendationEngine.blendTasteAndTrending(
                                tasteCandidates = liked + recent,
                                trendingCandidates = raw,
                                cooldownIds = cooldownIds,
                                earlySkippedIds = skippedIdsSnapshot,
                                tasteWeights = tasteWeights,
                                preferredLanguages = prefs.selectedLanguages,
                                seed = seed + index * 17,
                                maxResults = 24
                            ).ifEmpty { raw }
                        } else {
                            AuralisRecommendationEngine.interleaveAndDedupe(
                                tracks = raw,
                                cooldownIds = cooldownIds,
                                earlySkippedIds = skippedIdsSnapshot,
                                seed = seed + index * 17,
                                maxResults = 24
                            )
                        }
                    }

                    val currentList = _discoveryCarousels.value.toMutableList()
                    val pos = currentList.indexOfFirst { it.id == spec.id }
                    if (pos >= 0) {
                        currentList[pos] = currentList[pos].copy(songs = ranked, isLoading = false)
                    } else {
                        currentList.add(
                            DiscoveryCarousel(spec.id, spec.title, spec.subtitle, spec.query, songs = ranked, isLoading = false)
                        )
                    }
                    // Drop temporary cached banner once a live shelf has real songs
                    if (ranked.isNotEmpty()) {
                        currentList.removeAll { it.id == "editorial_trending" }
                    }
                    _discoveryCarousels.value = currentList

                    if (ranked.isNotEmpty() && !savedLiveSongsForSnapshot) {
                        savedLiveSongsForSnapshot = true
                        latestLiveSongsForSnapshot = ranked
                        withContext(Dispatchers.IO) {
                            repository.saveCachedHomeSnapshot(
                                uid,
                                CachedHomeMixSnapshot(
                                    trendingSongs = ranked,
                                    trendingPlaylists = _curatedPlaylists.value,
                                    savedAtMs = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }

            // Ensure no skeleton spins forever if all shelves return empty offline
            launch {
                shelfJobs.forEach { it.join() }
                if (_discoveryCarousels.value.any { it.isLoading }) {
                    _discoveryCarousels.value = _discoveryCarousels.value.map { carousel ->
                        if (carousel.isLoading && carousel.songs.isEmpty()) {
                            carousel.copy(isLoading = false)
                        } else carousel
                    }
                }
            }

            // 3. Time-of-Day Dynamic Mixes (Phase A: current slot immediately, Phase B: others after 250ms)
            launch {
                val todPlan = AuralisRecommendationEngine.planTimeOfDayMixQueries(prefs.selectedLanguages, seed)
                val slotOrder = todPlan.map { it.first }
                val readyMap = mutableMapOf<TimeOfDaySlot, TimeOfDayMixData>()
                val todJobs = todPlan.mapIndexed { idx, (slot, query, subtitle) ->
                    launch {
                        if (idx > 0) {
                            delay(250L)
                        }
                        val raw = apiClient.searchSongsPaginated(
                            query,
                            page = 0,
                            limit = 22,
                            allowAudiusGapFill = false
                        ).items
                        if (raw.isNotEmpty()) {
                            val (cooldownIds, _) = cooldownAndTasteDeferred.await()
                            val skippedIdsSnapshot = earlySkippedIds.value
                            val ranked = withContext(Dispatchers.Default) {
                                AuralisRecommendationEngine.interleaveAndDedupe(
                                    tracks = raw,
                                    cooldownIds = cooldownIds,
                                    earlySkippedIds = skippedIdsSnapshot,
                                    seed = seed + idx * 31,
                                    maxResults = 18
                                ).ifEmpty { raw.take(18) }
                            }
                            readyMap[slot] = TimeOfDayMixData(
                                slot = slot,
                                isCurrentNow = idx == 0,
                                subtitle = subtitle,
                                tracks = ranked
                            )
                            _timeOfDayMixes.value = slotOrder.mapNotNull { readyMap[it] }
                        }
                    }
                }
                todJobs.forEach { it.join() }
            }

            // 4. Curated Remote Playlists (Phase A: immediate)
            launch {
                val playlistQueries = AuralisRecommendationEngine.planCuratedPlaylistQueries(
                    selectedLanguages = prefs.selectedLanguages,
                    selectedMoods = prefs.selectedMoods,
                    seed = seed
                )
                val playlists = coroutineScope {
                    playlistQueries.map { q ->
                        async { apiClient.searchPlaylists(q, limit = 10) }
                    }.flatMap { it.await() }
                        .distinctBy { it.id }
                        .take(18)
                }
                if (playlists.isNotEmpty()) {
                    _curatedPlaylists.value = playlists
                    withContext(Dispatchers.IO) {
                        val existingSongs = latestLiveSongsForSnapshot.ifEmpty {
                            _discoveryCarousels.value.firstOrNull { it.songs.isNotEmpty() }?.songs.orEmpty()
                        }
                        repository.saveCachedHomeSnapshot(
                            uid,
                            CachedHomeMixSnapshot(
                                trendingSongs = existingSongs,
                                trendingPlaylists = playlists,
                                savedAtMs = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }

            // 5. Artist Radios (Phase B: staggered by 250ms so Phase A gets full CPU/network)
            launch {
                delay(250L)
                val radioSpecs = AuralisRecommendationEngine.planArtistRadioSpecs(
                    stats = stats,
                    liked = liked,
                    recent = recent,
                    selectedLanguages = prefs.selectedLanguages,
                    seed = seed
                )
                val baseRadios = radioSpecs.map { spec ->
                    val existingArt = _artistRadios.value.firstOrNull {
                        it.artistName.equals(spec.artistName, ignoreCase = true) && it.artworkUrl.isNotBlank()
                    }?.artworkUrl
                    val trackArt = (liked + recent).firstOrNull {
                        AuralisRecommendationEngine.normalizeArtist(it.artist).equals(spec.artistName, ignoreCase = true)
                    }?.artworkUrl.orEmpty()
                    ArtistRadioData(
                        artistId = spec.artistId,
                        artistName = spec.artistName,
                        artworkUrl = existingArt ?: trackArt,
                        subtitle = spec.subtitle
                    )
                }
                if (baseRadios.isNotEmpty() && (_artistRadios.value.isEmpty() || forceRefresh)) {
                    _artistRadios.value = baseRadios
                }
                val enriched = coroutineScope {
                    baseRadios.map { radio ->
                        async {
                            if (radio.artworkUrl.isNotBlank() && radio.artistId.isNotBlank()) {
                                radio
                            } else {
                                val found = apiClient.searchArtists(radio.artistName, limit = 1).firstOrNull()
                                if (found != null) {
                                    radio.copy(
                                        artistId = found.id.ifBlank { radio.artistId },
                                        artworkUrl = found.artworkUrl.ifBlank { radio.artworkUrl }
                                    )
                                } else {
                                    radio
                                }
                            }
                        }
                    }.map { it.await() }
                }
                if (enriched.isNotEmpty()) {
                    _artistRadios.value = enriched
                }
            }

            // 6. Discover Weekly Hidden Gems (Phase B: staggered by 250ms)
            launch {
                delay(250L)
                val (cooldownIds, _) = cooldownAndTasteDeferred.await()
                loadDiscoverWeeklyInternal(
                    stats,
                    liked,
                    recent,
                    prefs.selectedLanguages,
                    prefs.selectedMoods,
                    prefs.discoveryRotationSalt,
                    cooldownIds,
                    seed
                )
            }

            // 7. Multi-Artist Blends & Daily Mixes (Phase B: staggered by 250ms)
            if (expandShelves) {
                launch {
                    delay(250L)
                    refreshDailyMixes(userInitiated = false)
                }
            } else {
                _isLoadingDailyMix.value = false
            }
        }
    }

    private suspend fun loadDiscoverWeeklyInternal(
        stats: List<ListeningStatsEntity>,
        liked: List<SongTrack>,
        recent: List<SongTrack>,
        selectedLanguages: Set<String>,
        selectedMoods: Set<String>,
        rotationSalt: Int,
        cooldownIds: Set<String>,
        seed: Int
    ) {
        _isLoadingDiscoverWeekly.value = true
        val plan = AuralisRecommendationEngine.planDiscoverWeekly(
            stats = stats,
            liked = liked,
            recent = recent,
            selectedLanguages = selectedLanguages,
            selectedMoods = selectedMoods,
            seed = seed
        )
        val likedIds = liked.map { it.id }.toSet()
        val combined = coroutineScope {
            val deepDefs = plan.queries.map { (q, pageIdx) ->
                async {
                    val pageRes = apiClient.searchSongsPaginated(
                        q,
                        page = pageIdx,
                        limit = 25,
                        allowAudiusGapFill = false
                    )
                    pageRes.items.ifEmpty {
                        if (pageIdx > 0) {
                            apiClient.searchSongsPaginated(q, page = 0, limit = 25, allowAudiusGapFill = false).items
                        } else {
                            emptyList()
                        }
                    }
                }
            }
            val suggestionSeed = liked.firstOrNull { !it.isLocal } ?: recent.firstOrNull { !it.isLocal }
            val sugDef = suggestionSeed?.let { async { apiClient.getSongSuggestions(it.id, it.artist) } }

            val all = mutableListOf<SongTrack>()
            deepDefs.forEach { all.addAll(it.await()) }
            sugDef?.await()?.let { all.addAll(it) }
            all
        }

        val skippedIdsSnapshot = earlySkippedIds.value
        val freshGems = withContext(Dispatchers.Default) {
            AuralisRecommendationEngine.interleaveAndDedupe(
                tracks = combined,
                cooldownIds = cooldownIds,
                earlySkippedIds = skippedIdsSnapshot,
                seed = seed + 777,
                maxResults = 25,
                excludeIds = likedIds
            )
        }
        if (freshGems.isNotEmpty()) {
            _discoverWeekly.value = DiscoverWeeklyData(
                title = "Discover Weekly",
                subtitle = "${freshGems.size} deep cuts & fresh finds picked to skip your repeats",
                seedSummary = plan.seedSummary,
                rotationLabel = AuralisRecommendationEngine.rotationLabel(rotationSalt),
                tracks = freshGems
            )
        }
        _isLoadingDiscoverWeekly.value = false
    }

    fun refreshDailyMixes(userInitiated: Boolean = false) {
        viewModelScope.launch {
            _isLoadingDailyMix.value = true
            val uid = activeUserId.value
            val prefs = userPreferences.value
            val nextSalt = if (userInitiated) {
                repository.incrementDiscoveryRotationSalt(uid)
            } else {
                prefs.discoveryRotationSalt
            }
            val stats = listeningStats.value
            val liked = likedSongs.value
            val recent = recentSongs.value
            val cooldownRecent = withContext(Dispatchers.IO) { repository.getRecentCooldownSongs(uid, 60) }
            val cooldownIds = AuralisRecommendationEngine.buildCooldownIds(cooldownRecent, earlySkippedIds.value)
            val seed = AuralisRecommendationEngine.dailySeed(nextSalt)

            val specs = AuralisRecommendationEngine.planDailyMixSpecs(
                stats = stats,
                liked = liked,
                recent = recent,
                selectedLanguages = prefs.selectedLanguages,
                selectedMoods = prefs.selectedMoods,
                seed = seed
            )

            val skippedIdsSnapshot = earlySkippedIds.value
            val mixes = coroutineScope {
                specs.mapIndexed { idx, spec ->
                    async {
                        val primaryDef = async {
                            apiClient.searchSongsPaginated(
                                spec.primaryQuery,
                                page = spec.pageIndex,
                                limit = 20,
                                allowAudiusGapFill = false
                            ).items.ifEmpty {
                                if (spec.pageIndex > 0) {
                                    apiClient.searchSongsPaginated(
                                        spec.primaryQuery,
                                        page = 0,
                                        limit = 20,
                                        allowAudiusGapFill = false
                                    ).items
                                } else {
                                    emptyList()
                                }
                            }
                        }
                        val secondaryDef = spec.secondaryQuery?.let { sq ->
                            async {
                                apiClient.searchSongsPaginated(
                                    sq,
                                    page = spec.pageIndex,
                                    limit = 20,
                                    allowAudiusGapFill = false
                                ).items.ifEmpty {
                                    if (spec.pageIndex > 0) {
                                        apiClient.searchSongsPaginated(
                                            sq,
                                            page = 0,
                                            limit = 20,
                                            allowAudiusGapFill = false
                                        ).items
                                    } else {
                                        emptyList()
                                    }
                                }
                            }
                        }
                        val primaryTracks = primaryDef.await()
                        val secondaryTracks = secondaryDef?.await().orEmpty()
                        val merged = primaryTracks + secondaryTracks
                        val ranked = withContext(Dispatchers.Default) {
                            AuralisRecommendationEngine.interleaveAndDedupe(
                                tracks = merged,
                                cooldownIds = cooldownIds,
                                earlySkippedIds = skippedIdsSnapshot,
                                seed = seed + idx * 13,
                                maxResults = 24
                            )
                        }
                        val secondaryArt = if (spec.isBlend) {
                            secondaryTracks.firstOrNull { it.artworkUrl != primaryTracks.firstOrNull()?.artworkUrl }?.artworkUrl
                                ?: ranked.getOrNull(1)?.artworkUrl.orEmpty()
                        } else ""

                        DailyMixCardData(
                            index = idx + 1,
                            badge = spec.badge,
                            title = spec.title,
                            subtitle = spec.subtitle,
                            seedArtist = spec.seedArtist,
                            tracks = ranked,
                            secondaryArtworkUrl = secondaryArt,
                            isBlend = spec.isBlend,
                            blendArtists = spec.blendArtists
                        )
                    }
                }.map { it.await() }.filter { it.tracks.isNotEmpty() }
            }

            if (mixes.isNotEmpty()) {
                _dailyMixes.value = mixes
            }
            _isLoadingDailyMix.value = false
            if (userInitiated) {
                showToast("Spun fresh mixes & hidden gems")
            }
        }
    }

    fun spinFreshRecommendations() {
        viewModelScope.launch {
            repository.incrementDiscoveryRotationSalt(activeUserId.value)
            loadInitialDiscoveryAndMixes(forceRefresh = false, expandShelves = true)
            showToast("Rotated fresh tracks across all shelves")
        }
    }

    fun toggleTasteLanguage(language: DiscoveryLanguage) {
        viewModelScope.launch {
            repository.toggleTasteLanguage(activeUserId.value, language.key)
            loadInitialDiscoveryAndMixes(forceRefresh = false, expandShelves = true)
        }
    }

    fun toggleTasteMood(mood: DiscoveryMood) {
        viewModelScope.launch {
            repository.toggleTasteMood(activeUserId.value, mood.key)
            loadInitialDiscoveryAndMixes(forceRefresh = false, expandShelves = true)
        }
    }

    fun applyTasteProfile(languages: Set<String>, moods: Set<String>) {
        viewModelScope.launch {
            repository.setTasteProfile(activeUserId.value, languages, moods)
            _showTastePickerSheet.value = false
            loadInitialDiscoveryAndMixes(forceRefresh = false, expandShelves = true)
            showToast("Personalized feed updated")
        }
    }

    fun clearTasteProfile() {
        viewModelScope.launch {
            repository.setTasteProfile(activeUserId.value, emptySet(), emptySet())
            loadInitialDiscoveryAndMixes(forceRefresh = false, expandShelves = true)
            showToast("Reset taste chips to balanced discovery")
        }
    }

    /**
     * Opens a lazy-loaded Browse & Vibes card inside the existing RemotePlaylist detail viewer
     * WITHOUT overwriting the search input box.
     */
    fun openBrowseVibe(vibe: BrowseVibeSpec) {
        pushDetail(
            DetailDestination.RemotePlaylist(
                playlistId = "vibe:${vibe.id}",
                initialTitle = vibe.title,
                initialArtwork = ""
            )
        )
    }

    fun setShowTastePickerSheet(show: Boolean) {
        _showTastePickerSheet.value = show
    }

    fun playArtistRadio(radio: ArtistRadioData) {
        viewModelScope.launch {
            showToast("Starting ${radio.artistName} Radio…")
            val uid = activeUserId.value
            val prefs = userPreferences.value
            val cooldownRecent = withContext(Dispatchers.IO) { repository.getRecentCooldownSongs(uid, 60) }
            val cooldownIds = AuralisRecommendationEngine.buildCooldownIds(cooldownRecent, earlySkippedIds.value)
            val seed = AuralisRecommendationEngine.dailySeed(prefs.discoveryRotationSalt)

            val artistSongs = if (radio.artistId.isNotBlank()) {
                apiClient.getArtistSongsPaginated(radio.artistId, radio.artistName, page = 0).items
            } else {
                apiClient.searchSongs(radio.artistName, limit = 25)
            }
            val leadSong = artistSongs.firstOrNull()
            val similarSongs = if (leadSong != null) {
                apiClient.getSongSuggestions(leadSong.id, radio.artistName)
            } else {
                emptyList()
            }
            val radioQueue = AuralisRecommendationEngine.interleaveAndDedupe(
                tracks = artistSongs + similarSongs,
                cooldownIds = cooldownIds,
                earlySkippedIds = earlySkippedIds.value,
                seed = seed + radio.artistName.hashCode(),
                maxResults = 30
            )
            if (radioQueue.isNotEmpty()) {
                playTrack(radioQueue.first(), radioQueue)
                showToast("Playing ${radio.artistName} Radio (${radioQueue.size} tracks)")
            } else {
                showToast("Could not load ${radio.artistName} Radio right now")
            }
        }
    }

    // Navigation Helpers
    fun selectTab(tab: BottomNavTab) {
        _selectedTab.value = tab
        _detailStack.value = emptyList()
    }

    fun selectLibrarySubTab(subTab: LibrarySubTab) {
        _librarySubTab.value = subTab
    }

    fun pushDetail(destination: DetailDestination) {
        detailLoadMoreJob?.cancel()
        _isLoadingMoreDetail.value = false
        _detailSongsPage.value = 0
        _detailSongsHasMore.value = false
        _detailAlbumsPage.value = 0
        _detailAlbumsHasMore.value = false
        _detailStack.value = _detailStack.value + destination
        when (destination) {
            is DetailDestination.RemoteAlbum -> loadRemoteAlbum(destination.albumId, destination.initialTitle, destination.initialArtwork)
            is DetailDestination.RemoteArtist -> loadRemoteArtist(destination.artistId, destination.initialName, destination.initialArtwork)
            is DetailDestination.RemotePlaylist -> loadRemotePlaylist(destination.playlistId, destination.initialTitle, destination.initialArtwork)
            is DetailDestination.CustomPlaylist -> {}
        }
    }

    fun popDetail(): Boolean {
        val stack = _detailStack.value
        if (stack.isNotEmpty()) {
            detailLoadMoreJob?.cancel()
            _isLoadingMoreDetail.value = false
            _detailStack.value = stack.dropLast(1)
            return true
        }
        return false
    }

    private fun loadRemoteAlbum(albumId: String, initialTitle: String, initialArt: String) {
        viewModelScope.launch {
            _isDetailLoading.value = true
            _remoteAlbumDetail.value = AlbumSummary(id = albumId, title = initialTitle, artist = "", artworkUrl = initialArt)
            val full = apiClient.getAlbumDetails(albumId)
            if (full != null && full.songs.isNotEmpty()) {
                _remoteAlbumDetail.value = full.copy(songs = full.songs.distinctBy { it.id })
                _detailSongsHasMore.value = false
            } else {
                val fallbackSongs = apiClient.searchSongs(initialTitle, limit = 40).distinctBy { it.id }
                _remoteAlbumDetail.value = (full ?: AlbumSummary(albumId, initialTitle, "Album", initialArt)).copy(
                    songs = fallbackSongs,
                    songCount = fallbackSongs.size
                )
                _detailSongsHasMore.value = false
            }
            _isDetailLoading.value = false
        }
    }

    private fun loadRemoteArtist(artistId: String, initialName: String, initialArt: String) {
        viewModelScope.launch {
            _isDetailLoading.value = true
            _remoteArtistDetail.value = ArtistSummary(id = artistId, name = initialName, artworkUrl = initialArt)

            coroutineScope {
                val profileDef = async { if (artistId.isNotBlank()) apiClient.getArtistDetails(artistId) else null }
                val songsPageDef = async { apiClient.getArtistSongsPaginated(artistId, initialName, page = 0) }
                val albumsPageDef = async { apiClient.getArtistAlbumsPaginated(artistId, initialName, page = 0) }

                val profile = profileDef.await()
                val songsPage = songsPageDef.await()
                val albumsPage = albumsPageDef.await()

                val mergedSongs = (profile?.topSongs.orEmpty() + songsPage.items).distinctBy { it.id }
                val mergedAlbums = (profile?.albums.orEmpty() + albumsPage.items).distinctBy { it.id }

                _remoteArtistDetail.value = ArtistSummary(
                    id = artistId.ifBlank { initialName },
                    name = profile?.name?.takeIf { it.isNotBlank() } ?: initialName,
                    artworkUrl = profile?.artworkUrl?.takeIf { it.isNotBlank() }
                        ?: initialArt.ifBlank { mergedSongs.firstOrNull()?.artworkUrl.orEmpty() },
                    subtitle = profile?.subtitle ?: "Artist",
                    topSongs = mergedSongs,
                    albums = mergedAlbums
                )
                _detailSongsPage.value = 0
                _detailSongsHasMore.value = songsPage.hasMore || mergedSongs.size >= 10
                _detailAlbumsPage.value = 0
                _detailAlbumsHasMore.value = albumsPage.hasMore || mergedAlbums.size >= 10
            }
            _isDetailLoading.value = false
        }
    }

    private fun loadRemotePlaylist(playlistId: String, initialTitle: String, initialArt: String) {
        viewModelScope.launch {
            _isDetailLoading.value = true
            _remotePlaylistDetail.value = PlaylistSummary(id = playlistId, title = initialTitle, artworkUrl = initialArt)

            // Lazy-loaded Browse & Vibes card route (cached 30m/45m via SWR LRU cache)
            if (playlistId.startsWith("vibe:")) {
                val vibeId = playlistId.removePrefix("vibe:")
                val spec = BrowseVibeSpecs.firstOrNull { it.id == vibeId }
                if (spec != null) {
                    val tracks = apiClient.fetchVibeTracks(spec)
                    _remotePlaylistDetail.value = PlaylistSummary(
                        id = playlistId,
                        title = spec.title,
                        subtitle = "${spec.group.title} · ${spec.subtitle}",
                        artworkUrl = tracks.firstOrNull()?.artworkUrl.orEmpty(),
                        songCount = tracks.size,
                        songs = tracks
                    )
                    _detailSongsPage.value = 0
                    _detailSongsHasMore.value = false
                    _isDetailLoading.value = false
                    return@launch
                }
            }

            val full = apiClient.getPlaylistDetailsPaginated(playlistId, page = 0, limit = 100)
            if (full != null && full.songs.isNotEmpty()) {
                val distinctSongs = full.songs.distinctBy { it.id }
                _remotePlaylistDetail.value = full.copy(songs = distinctSongs)
                _detailSongsPage.value = 0
                _detailSongsHasMore.value = full.songCount > distinctSongs.size && distinctSongs.size >= 20
            } else {
                val pageRes = apiClient.searchSongsPaginated(initialTitle, page = 0, limit = 40)
                val distinctSongs = pageRes.items.distinctBy { it.id }
                _remotePlaylistDetail.value = (full ?: PlaylistSummary(playlistId, initialTitle, "Featured Playlist", initialArt)).copy(
                    songs = distinctSongs,
                    songCount = maxOf(pageRes.total, distinctSongs.size)
                )
                _detailSongsPage.value = 0
                _detailSongsHasMore.value = pageRes.hasMore
            }
            _isDetailLoading.value = false
        }
    }

    /**
     * Loads the next page of songs for an Artist or Playlist detail screen when scrolling near the bottom.
     */
    fun loadMoreDetailSongs() {
        val active = _detailStack.value.lastOrNull() ?: return
        if (_isDetailLoading.value || _isLoadingMoreDetail.value || !_detailSongsHasMore.value) return

        detailLoadMoreJob?.cancel()
        detailLoadMoreJob = viewModelScope.launch {
            _isLoadingMoreDetail.value = true
            try {
                when (active) {
                    is DetailDestination.RemoteArtist -> {
                        val currentArtist = _remoteArtistDetail.value ?: return@launch
                        val nextPage = _detailSongsPage.value + 1
                        val pageRes = apiClient.getArtistSongsPaginated(
                            artistId = active.artistId,
                            artistName = currentArtist.name,
                            page = nextPage
                        )
                        val merged = (currentArtist.topSongs + pageRes.items).distinctBy { it.id }
                        val addedNew = merged.size > currentArtist.topSongs.size
                        _remoteArtistDetail.value = currentArtist.copy(topSongs = merged)
                        _detailSongsPage.value = nextPage
                        _detailSongsHasMore.value = addedNew && pageRes.hasMore
                    }
                    is DetailDestination.RemotePlaylist -> {
                        val currentPlaylist = _remotePlaylistDetail.value ?: return@launch
                        val nextPage = _detailSongsPage.value + 1
                        val nextPl = apiClient.getPlaylistDetailsPaginated(active.playlistId, page = nextPage, limit = 100)
                        val nextItems = if (nextPl != null && nextPl.songs.isNotEmpty()) {
                            nextPl.songs
                        } else {
                            apiClient.searchSongsPaginated(currentPlaylist.title, page = nextPage, limit = 40).items
                        }
                        val merged = (currentPlaylist.songs + nextItems).distinctBy { it.id }
                        val addedNew = merged.size > currentPlaylist.songs.size
                        _remotePlaylistDetail.value = currentPlaylist.copy(
                            songs = merged,
                            songCount = maxOf(currentPlaylist.songCount, merged.size)
                        )
                        _detailSongsPage.value = nextPage
                        _detailSongsHasMore.value = addedNew && nextItems.size >= 10
                    }
                    else -> {
                        _detailSongsHasMore.value = false
                    }
                }
            } finally {
                _isLoadingMoreDetail.value = false
            }
        }
    }

    fun loadMoreArtistAlbums() {
        val active = _detailStack.value.lastOrNull() as? DetailDestination.RemoteArtist ?: return
        val currentArtist = _remoteArtistDetail.value ?: return
        if (_isDetailLoading.value || !_detailAlbumsHasMore.value) return

        viewModelScope.launch {
            val nextPage = _detailAlbumsPage.value + 1
            val pageRes = apiClient.getArtistAlbumsPaginated(
                artistId = active.artistId,
                artistName = currentArtist.name,
                page = nextPage
            )
            val merged = (currentArtist.albums + pageRes.items).distinctBy { it.id }
            val addedNew = merged.size > currentArtist.albums.size
            _remoteArtistDetail.value = currentArtist.copy(albums = merged)
            _detailAlbumsPage.value = nextPage
            _detailAlbumsHasMore.value = addedNew && pageRes.hasMore
        }
    }

    fun navigateToArtistForTrack(track: SongTrack) {
        val primaryArtist = track.artist.split(",").firstOrNull()?.trim().orEmpty().ifBlank { track.artist }
        pushDetail(DetailDestination.RemoteArtist(track.artistId, primaryArtist, track.artworkUrl))
        _isNowPlayingExpanded.value = false
    }

    fun navigateToAlbumForTrack(track: SongTrack) {
        val albumTitle = track.album.ifBlank { track.title }
        if (track.albumId.isNotBlank()) {
            pushDetail(DetailDestination.RemoteAlbum(track.albumId, albumTitle, track.artworkUrl))
        } else {
            pushDetail(DetailDestination.RemoteAlbum(albumTitle, albumTitle, track.artworkUrl))
        }
        _isNowPlayingExpanded.value = false
    }

    // Playback Controls
    fun playTrack(track: SongTrack, queueContext: List<SongTrack> = listOf(track)) {
        PulseBeatPlayerManager.playTrackWithQueue(appContext, track, queueContext)
    }

    // Search click awards +2 local taste weight for the clicked artist & language
    fun playSearchTrack(track: SongTrack, queueContext: List<SongTrack> = listOf(track)) {
        viewModelScope.launch {
            repository.recordTasteSignal(
                userId = activeUserId.value,
                artistName = track.artist,
                language = track.language,
                trackId = track.id,
                delta = 2
            )
        }
        PulseBeatPlayerManager.playTrackWithQueue(appContext, track, queueContext)
    }

    fun playShuffleList(tracks: List<SongTrack>) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        PulseBeatPlayerManager.playTrackWithQueue(appContext, shuffled.first(), shuffled)
        showToast("Shuffling ${tracks.size} songs")
    }

    fun togglePlayPause() {
        PulseBeatPlayerManager.togglePlayPause(appContext)
    }

    fun seekTo(positionMs: Long) {
        PulseBeatPlayerManager.seekTo(positionMs)
    }

    fun skipToNext() {
        PulseBeatPlayerManager.skipToNext()
    }

    fun skipToPrevious() {
        PulseBeatPlayerManager.skipToPrevious()
    }

    fun toggleShuffle() {
        PulseBeatPlayerManager.toggleShuffle()
    }

    fun cycleRepeatMode() {
        PulseBeatPlayerManager.cycleRepeatMode()
    }

    fun playNextInQueue(track: SongTrack) {
        if (playerState.value.currentTrack == null) {
            playTrack(track)
        } else {
            PulseBeatPlayerManager.insertPlayNext(track)
            showToast("Playing next: ${track.title}")
        }
    }

    fun addToQueue(track: SongTrack) {
        if (playerState.value.currentTrack == null) {
            playTrack(track)
        } else {
            PulseBeatPlayerManager.appendSingleToQueue(track)
            showToast("Added to Queue")
        }
    }

    fun removeQueueItem(index: Int) {
        PulseBeatPlayerManager.removeQueueItemAt(index)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        PulseBeatPlayerManager.moveQueueItem(fromIndex, toIndex)
    }

    fun shuffleUpcomingQueue() {
        val st = playerState.value
        val upcomingCount = st.queue.size - (st.currentIndex + 1)
        if (upcomingCount < 2) {
            showToast("Need at least 2 upcoming songs to shuffle")
            return
        }
        PulseBeatPlayerManager.shuffleUpcomingQueue()
        showToast("Shuffled $upcomingCount upcoming songs")
    }

    fun clearUpcomingQueue() {
        val st = playerState.value
        val upcomingCount = st.queue.size - (st.currentIndex + 1)
        if (upcomingCount <= 0) return
        PulseBeatPlayerManager.clearUpcomingQueue()
        showToast("Cleared $upcomingCount upcoming songs")
    }

    fun saveQueueAsPlaylist(name: String) {
        val st = playerState.value
        val tracksToSave = if (st.currentIndex >= 0 && st.currentIndex < st.queue.size) {
            st.queue.drop(st.currentIndex).distinctBy { it.id }
        } else {
            st.queue.distinctBy { it.id }
        }
        if (tracksToSave.isEmpty()) {
            showToast("Queue is empty")
            return
        }
        viewModelScope.launch {
            val created = repository.createPlaylistWithSongs(activeUserId.value, name, tracksToSave)
            showToast("Saved '${created.name}' (${created.songs.size} songs)")
        }
    }

    // Likes (+3 local taste weight when liked)
    fun toggleLike(track: SongTrack) {
        viewModelScope.launch {
            val liked = repository.toggleLikeSong(activeUserId.value, track)
            if (liked) {
                repository.recordTasteSignal(
                    userId = activeUserId.value,
                    artistName = track.artist,
                    language = track.language,
                    trackId = track.id,
                    delta = 3
                )
            }
            showToast(if (liked) "Saved to Liked Songs" else "Removed from Liked Songs")
        }
    }

    fun isTrackLiked(songId: String): Boolean {
        return likedSongs.value.any { it.id == songId }
    }

    // Offline Downloads
    fun isTrackDownloaded(songId: String): Boolean {
        return downloadedEntities.value.any { it.songId == songId }
    }

    private suspend fun downloadTrackToFileAtomic(track: SongTrack, qualityKbps: Int): File? {
        val dir = File(appContext.filesDir, "offline_audio")
        if (!dir.exists()) dir.mkdirs()
        val tempFile = File(dir, "${track.id}.mp4.part")
        val targetFile = File(dir, "${track.id}.mp4")
        val url = track.resolveUrlForQuality(qualityKbps)
        if (url.isBlank()) return null

        val call = apiClient.okHttpClient.newCall(Request.Builder().url(url).build())
        return withContext(Dispatchers.IO) {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val body = resp.body ?: return@withContext null
                    FileOutputStream(tempFile).use { out ->
                        val buffer = ByteArray(8 * 1024)
                        val input = body.byteStream()
                        while (true) {
                            if (!isActive) {
                                call.cancel()
                                throw CancellationException("Batch download cancelled")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                        }
                        out.flush()
                    }
                }
                if (tempFile.exists() && tempFile.length() > 1024L) {
                    if (targetFile.exists()) targetFile.delete()
                    if (tempFile.renameTo(targetFile)) targetFile else {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                        targetFile
                    }
                } else {
                    tempFile.delete()
                    null
                }
            } catch (ce: CancellationException) {
                call.cancel()
                tempFile.delete()
                throw ce
            } catch (_: Exception) {
                tempFile.delete()
                null
            }
        }
    }

    fun downloadTrackForOffline(track: SongTrack) {
        if (track.isLocal) {
            showToast("Already stored on your device")
            return
        }
        if (isTrackDownloaded(track.id)) {
            showToast("Already downloaded for offline playback")
            return
        }
        if (_downloadingSongIds.value.contains(track.id)) {
            return
        }

        viewModelScope.launch {
            _downloadingSongIds.value = _downloadingSongIds.value + track.id
            showToast("Downloading ${track.title}…")
            val resultFile = try {
                downloadTrackToFileAtomic(track, userPreferences.value.audioQuality.kbps)
            } catch (_: CancellationException) {
                null
            }
            _downloadingSongIds.value = _downloadingSongIds.value - track.id
            if (resultFile != null) {
                repository.saveDownloadedSongRecord(activeUserId.value, track, resultFile)
                showToast("Downloaded for Offline")
            } else {
                showToast("Could not download track right now")
            }
        }
    }

    /**
     * One-click background batch downloader for Liked Songs, Custom Playlists, Remote/Vibe
     * Playlists, and Albums. Runs up to 2 tracks concurrently with live progress and safe cancel.
     */
    fun downloadCollectionForOffline(
        collectionId: String,
        collectionTitle: String,
        tracks: List<SongTrack>
    ) {
        val distinctTracks = tracks.distinctBy { it.id }
        val nonLocal = distinctTracks.filter { !it.isLocal }
        if (nonLocal.isEmpty()) {
            showToast("All songs are already stored on your device")
            return
        }
        val alreadyDownloadedIds = downloadedEntities.value.map { it.songId }.toSet()
        val eligible = nonLocal.filter { it.id !in alreadyDownloadedIds }
        val skippedCount = nonLocal.size - eligible.size

        if (eligible.isEmpty()) {
            showToast("All ${nonLocal.size} songs already downloaded")
            return
        }

        batchDownloadJob?.cancel()
        val uid = activeUserId.value
        val qualityKbps = userPreferences.value.audioQuality.kbps
        val mutex = Mutex()
        val semaphore = Semaphore(permits = 2)

        _batchDownloadState.value = BatchDownloadState(
            isActive = true,
            collectionId = collectionId,
            collectionTitle = collectionTitle,
            total = eligible.size,
            completed = 0,
            failed = 0,
            skipped = skippedCount,
            currentTrackTitle = eligible.first().title
        )
        showToast("Downloading ${eligible.size} songs from $collectionTitle…")

        batchDownloadJob = viewModelScope.launch {
            var completed = 0
            var failed = 0
            val activeBatchIds = mutableSetOf<String>()
            try {
                coroutineScope {
                    eligible.map { track ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                if (!isActive) throw CancellationException()
                                mutex.withLock {
                                    activeBatchIds.add(track.id)
                                    _downloadingSongIds.value = _downloadingSongIds.value + track.id
                                    _batchDownloadState.value = _batchDownloadState.value.copy(
                                        currentTrackTitle = track.title
                                    )
                                }
                                val savedFile = try {
                                    downloadTrackToFileAtomic(track, qualityKbps)
                                } catch (ce: CancellationException) {
                                    mutex.withLock {
                                        activeBatchIds.remove(track.id)
                                        _downloadingSongIds.value = _downloadingSongIds.value - track.id
                                    }
                                    throw ce
                                }
                                if (savedFile != null) {
                                    repository.saveDownloadedSongRecord(uid, track, savedFile)
                                    mutex.withLock {
                                        completed++
                                        activeBatchIds.remove(track.id)
                                        _downloadingSongIds.value = _downloadingSongIds.value - track.id
                                        _batchDownloadState.value = _batchDownloadState.value.copy(
                                            completed = completed
                                        )
                                    }
                                } else {
                                    mutex.withLock {
                                        failed++
                                        activeBatchIds.remove(track.id)
                                        _downloadingSongIds.value = _downloadingSongIds.value - track.id
                                        _batchDownloadState.value = _batchDownloadState.value.copy(
                                            failed = failed
                                        )
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
                _batchDownloadState.value = BatchDownloadState()
                val summary = if (failed > 0) {
                    "Downloaded $completed from $collectionTitle · $failed failed"
                } else {
                    "Downloaded $completed songs from $collectionTitle"
                }
                showToast(summary)
            } catch (_: CancellationException) {
                mutex.withLock {
                    _downloadingSongIds.value = _downloadingSongIds.value - activeBatchIds
                    activeBatchIds.clear()
                }
                _batchDownloadState.value = BatchDownloadState()
                showToast("Cancelled download · kept $completed saved song${if (completed == 1) "" else "s"}")
            }
        }
    }

    fun cancelBatchDownload() {
        if (!_batchDownloadState.value.isActive) return
        batchDownloadJob?.cancel()
        batchDownloadJob = null
    }

    fun removeOfflineDownload(songId: String) {
        viewModelScope.launch {
            repository.removeDownloadedSong(activeUserId.value, songId)
            showToast("Removed offline download")
        }
    }

    // Search Actions
    fun updateSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun selectSearchFilter(category: SearchFilterCategory) {
        _searchFilter.value = category
    }

    fun removeRecentSearchChip(query: String) {
        viewModelScope.launch {
            repository.removeSearchQuery(activeUserId.value, query)
        }
    }

    fun clearAllRecentSearches() {
        viewModelScope.launch {
            repository.clearSearchHistory(activeUserId.value)
            showToast("Cleared search history")
        }
    }

    // Custom Playlists
    fun createNewPlaylist(name: String, initialSong: SongTrack? = null) {
        viewModelScope.launch {
            val created = repository.createPlaylist(activeUserId.value, name, initialSong)
            if (initialSong != null) {
                showToast("Created '${created.name}' with ${initialSong.title}")
            } else {
                showToast("Created playlist '${created.name}'")
            }
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        viewModelScope.launch {
            repository.renamePlaylist(activeUserId.value, playlistId, newName)
            showToast("Renamed playlist")
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deletePlaylist(activeUserId.value, playlistId)
            popDetail()
            showToast("Deleted playlist")
        }
    }

    fun requestAddTrackToPlaylist(playlist: CustomPlaylistModel, track: SongTrack) {
        viewModelScope.launch {
            val isDup = repository.checkDuplicateInPlaylist(activeUserId.value, playlist.playlistId, track)
            if (isDup) {
                _duplicateTrackPrompt.value = DuplicateTrackPrompt(
                    playlistId = playlist.playlistId,
                    playlistName = playlist.name,
                    track = track
                )
            } else {
                repository.addSongToPlaylist(activeUserId.value, playlist.playlistId, track)
                showToast("Added to ${playlist.name}")
            }
        }
    }

    fun confirmAddDuplicateTrack() {
        val prompt = _duplicateTrackPrompt.value ?: return
        _duplicateTrackPrompt.value = null
        viewModelScope.launch {
            repository.addSongToPlaylist(activeUserId.value, prompt.playlistId, prompt.track)
            showToast("Added to ${prompt.playlistName}")
        }
    }

    fun dismissDuplicateTrackPrompt() {
        _duplicateTrackPrompt.value = null
    }

    fun removeTrackFromPlaylist(playlistId: String, index: Int) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(activeUserId.value, playlistId, index)
            showToast("Removed from playlist")
        }
    }

    fun moveTrackInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            repository.moveSongInPlaylist(activeUserId.value, playlistId, fromIndex, toIndex)
        }
    }

    // Sound & Settings Actions
    fun selectSoundPreset(preset: SoundPreset) {
        viewModelScope.launch {
            repository.updateSoundPreset(activeUserId.value, preset)
            showToast("Sound Preset: ${preset.label}")
        }
    }

    fun setVolumeNormalization(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateVolumeNormalization(activeUserId.value, enabled)
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.updateCrossfadeSeconds(activeUserId.value, seconds)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        viewModelScope.launch {
            repository.updatePlaybackSpeed(activeUserId.value, speed)
        }
    }

    fun setAudioQuality(option: AudioQualityOption) {
        viewModelScope.launch {
            repository.updateAudioQuality(activeUserId.value, option)
            showToast("Audio Quality: ${option.label}")
        }
    }

    fun setAutoPlaySimilar(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAutoPlaySimilar(activeUserId.value, enabled)
        }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        _sleepTimerOption.value = option
        if (option == SleepTimerOption.OFF) {
            _sleepRemainingSeconds.value = 0
            showToast("Sleep Timer Off")
            return
        }
        if (option == SleepTimerOption.END_OF_TRACK) {
            _sleepRemainingSeconds.value = 0
            showToast("Sleep Timer set to End of Track")
            return
        }
        val totalSecs = option.minutes * 60
        _sleepRemainingSeconds.value = totalSecs
        showToast("Sleep Timer set for ${option.label}")
        sleepTimerJob = viewModelScope.launch {
            while (isActive && _sleepRemainingSeconds.value > 0) {
                delay(1000L)
                val next = _sleepRemainingSeconds.value - 1
                _sleepRemainingSeconds.value = next
                if (next <= 0) {
                    PulseBeatPlayerManager.pause()
                    _sleepTimerOption.value = SleepTimerOption.OFF
                    showToast("Sleep Timer paused playback")
                    break
                }
            }
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            _cacheSizeBytes.value = AudioCacheSingleton.getCacheSizeBytes(appContext)
        }
    }

    fun clearStreamingCache() {
        viewModelScope.launch(Dispatchers.IO) {
            AudioCacheSingleton.clearStreamingCache(appContext)
            apiClient.clearMemoryAndHttpCache()
            _cacheSizeBytes.value = AudioCacheSingleton.getCacheSizeBytes(appContext)
            withContext(Dispatchers.Main) {
                showToast("Cleared audio & network cache")
            }
        }
    }

    // Local MediaStore Audio
    fun scanLocalAudio() {
        viewModelScope.launch {
            _isScanningLocal.value = true
            _localDeviceTracks.value = repository.scanLocalDeviceAudio()
            _isScanningLocal.value = false
        }
    }

    // Sheets & Modals Toggles
    fun setNowPlayingExpanded(expanded: Boolean) {
        _isNowPlayingExpanded.value = expanded
        if (!expanded) {
            _showQueueDrawer.value = false
        }
    }

    fun toggleLyricsInPlayer() {
        _showLyricsInPlayer.value = !_showLyricsInPlayer.value
        if (_showLyricsInPlayer.value) {
            _showQueueDrawer.value = false
        }
    }

    fun toggleQueueDrawer() {
        _showQueueDrawer.value = !_showQueueDrawer.value
        if (_showQueueDrawer.value) {
            _showLyricsInPlayer.value = false
        }
    }

    fun setShowSoundSheet(show: Boolean) {
        _showSoundSheet.value = show
    }

    fun setShowSettingsSheet(show: Boolean) {
        if (show) refreshCacheSize()
        _showSettingsSheet.value = show
    }

    fun setShowAccountSheet(show: Boolean) {
        _showAccountSheet.value = show
    }

    fun setShowFeedbackDialog(show: Boolean) {
        _showFeedbackDialog.value = show
    }

    fun setShowMasterAdminConsole(show: Boolean) {
        if (show) refreshCacheSize()
        _showMasterAdminConsole.value = show
    }

    fun submitFeedbackReport(category: String, message: String) {
        viewModelScope.launch {
            val uid = activeUserId.value
            val uname = accounts.value.firstOrNull { it.userId.equals(uid, ignoreCase = true) }?.displayName ?: uid
            repository.submitFeedbackReport(
                userId = uid,
                userName = uname,
                category = category,
                message = message
            )
        }
    }

    fun updateFeedbackReportStatus(reportId: Long, newStatus: String) {
        viewModelScope.launch {
            repository.updateFeedbackReportStatus(reportId, newStatus)
        }
    }

    fun deleteFeedbackReport(reportId: Long) {
        viewModelScope.launch {
            repository.deleteFeedbackReport(reportId)
        }
    }

    fun signOutMasterAdmin() {
        viewModelScope.launch {
            _showMasterAdminConsole.value = false
            repository.setActiveUser("GUEST")
            showToast("Exited Admin Mode · Switched to Guest Listener")
        }
    }

    fun resetAllAppDataToFresh() {
        viewModelScope.launch {
            _showMasterAdminConsole.value = false
            _detailStack.value = emptyList()
            _searchQuery.value = ""
            _searchResults.value = SearchAllResults()
            earlySkippedIds.value = emptySet()
            _timeOfDayMixes.value = emptyList()
            _discoverWeekly.value = null
            _curatedPlaylists.value = emptyList()
            _artistRadios.value = emptyList()
            _dailyMixes.value = emptyList()
            repository.resetAllAppDataToFresh()
            withContext(Dispatchers.IO) {
                AudioCacheSingleton.clearStreamingCache(appContext)
                apiClient.clearMemoryAndHttpCache()
                _cacheSizeBytes.value = AudioCacheSingleton.getCacheSizeBytes(appContext)
            }
            loadInitialDiscoveryAndMixes(forceRefresh = true)
            showToast("All app data, analytics & profiles reset to fresh state")
        }
    }

    fun openShareCardSheet(track: SongTrack) {
        _shareSheetTrack.value = track
        viewModelScope.launch {
            if (_currentLyrics.value?.trackId != track.id && !track.isLocal) {
                _currentLyrics.value = apiClient.fetchLyrics(track)
            }
        }
    }

    fun closeShareCardSheet() {
        _shareSheetTrack.value = null
    }

    fun openTrackContextMenu(track: SongTrack) {
        _contextMenuTrack.value = track
    }

    fun closeTrackContextMenu() {
        _contextMenuTrack.value = null
    }

    fun openAddToPlaylistDialog(track: SongTrack) {
        _addToPlaylistTrack.value = track
    }

    fun closeAddToPlaylistDialog() {
        _addToPlaylistTrack.value = null
    }

    fun openNewPlaylistWithTrackDialog(track: SongTrack) {
        _newPlaylistWithTrackPrompt.value = track
    }

    fun closeNewPlaylistWithTrackDialog() {
        _newPlaylistWithTrackPrompt.value = null
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _toastMessage.value = message
        toastJob = viewModelScope.launch {
            delay(3000L)
            _toastMessage.value = null
        }
    }
}
