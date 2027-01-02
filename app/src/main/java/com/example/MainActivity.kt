package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.PulseBeatRepository
import com.example.ui.components.FloatingBatchDownloadPill
import com.example.ui.components.FloatingToastPill
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.PulseBeatTopBar
import com.example.ui.screens.AccountSwitcherSheet
import com.example.ui.screens.AddToPlaylistDialog
import com.example.ui.screens.CustomPlaylistDetailScreen
import com.example.ui.screens.DockedMiniPlayer
import com.example.ui.screens.DuplicateTrackWarningDialog
import com.example.ui.screens.FeedbackInstagramDialog
import com.example.ui.screens.FullScreenNowPlayingSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LocalAudioScreen
import com.example.ui.screens.MasterAdminConsoleSheet
import com.example.ui.screens.NewPlaylistWithTrackDialog
import com.example.ui.screens.RemoteCollectionDetailScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsBottomSheet
import com.example.ui.screens.ShareTrackSheet
import com.example.ui.screens.SoundAndPlaybackSheet
import com.example.ui.screens.TastePickerSheet
import com.example.ui.screens.TrackContextMenuSheet
import com.example.ui.screens.WrappedScreen
import com.example.ui.theme.PbCanvas
import com.example.ui.theme.PbCardBorder
import com.example.ui.theme.PbDeepChrome
import com.example.ui.theme.PbEmerald
import com.example.ui.theme.PbEmeraldSubtle
import com.example.ui.theme.PbTextMuted
import com.example.ui.theme.PulseBeatTheme
import com.example.viewmodel.BottomNavTab
import com.example.viewmodel.DetailDestination
import com.example.viewmodel.PulseBeatViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PulseBeatTheme {
                PulseBeatAppRoot()
            }
        }
    }
}

@Composable
fun PulseBeatAppRoot(
    viewModel: PulseBeatViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // SAF Launchers for Library Backup Export & Import
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val jsonStr = viewModel.repository.exportBackupJson(viewModel.activeUserId.value)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonStr.toByteArray(Charsets.UTF_8))
                    }
                    viewModel.showToast("Exported library backup")
                } catch (_: Exception) {
                    viewModel.showToast("Failed to export backup")
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    if (!raw.isNullOrBlank()) {
                        val res = viewModel.repository.importBackupJson(viewModel.activeUserId.value, raw)
                        res.onSuccess { count ->
                            viewModel.showToast("Restored $count items from backup")
                        }.onFailure {
                            viewModel.showToast("Invalid backup JSON file")
                        }
                    }
                } catch (_: Exception) {
                    viewModel.showToast("Could not read backup file")
                }
            }
        }
    }

    // Collect ViewModel States
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val librarySubTab by viewModel.librarySubTab.collectAsStateWithLifecycle()
    val detailStack by viewModel.detailStack.collectAsStateWithLifecycle()
    val isNowPlayingExpanded by viewModel.isNowPlayingExpanded.collectAsStateWithLifecycle()
    val showLyricsInPlayer by viewModel.showLyricsInPlayer.collectAsStateWithLifecycle()
    val showQueueDrawer by viewModel.showQueueDrawer.collectAsStateWithLifecycle()
    val showSoundSheet by viewModel.showSoundSheet.collectAsStateWithLifecycle()
    val showSettingsSheet by viewModel.showSettingsSheet.collectAsStateWithLifecycle()
    val showAccountSheet by viewModel.showAccountSheet.collectAsStateWithLifecycle()
    val showFeedbackDialog by viewModel.showFeedbackDialog.collectAsStateWithLifecycle()
    val showMasterAdminConsole by viewModel.showMasterAdminConsole.collectAsStateWithLifecycle()
    val shareSheetTrack by viewModel.shareSheetTrack.collectAsStateWithLifecycle()
    val contextMenuTrack by viewModel.contextMenuTrack.collectAsStateWithLifecycle()
    val addToPlaylistTrack by viewModel.addToPlaylistTrack.collectAsStateWithLifecycle()
    val newPlaylistWithTrackPrompt by viewModel.newPlaylistWithTrackPrompt.collectAsStateWithLifecycle()
    val duplicateTrackPrompt by viewModel.duplicateTrackPrompt.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val isOffline by viewModel.isOffline.collectAsStateWithLifecycle()

    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val activeUserId by viewModel.activeUserId.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val recentSongs by viewModel.recentSongs.collectAsStateWithLifecycle()
    val customPlaylists by viewModel.customPlaylists.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
    val downloadedEntities by viewModel.downloadedEntities.collectAsStateWithLifecycle()
    val downloadingSongIds by viewModel.downloadingSongIds.collectAsStateWithLifecycle()

    val allUsersPlaylists by viewModel.allUsersPlaylists.collectAsStateWithLifecycle()
    val allLikedSongEntities by viewModel.allLikedSongEntities.collectAsStateWithLifecycle()
    val allListeningStats by viewModel.allListeningStats.collectAsStateWithLifecycle()
    val allDownloadedEntities by viewModel.allDownloadedEntities.collectAsStateWithLifecycle()
    val allFeedbackReports by viewModel.allFeedbackReports.collectAsStateWithLifecycle()

    val discoveryCarousels by viewModel.discoveryCarousels.collectAsStateWithLifecycle()
    val dailyMixes by viewModel.dailyMixes.collectAsStateWithLifecycle()
    val isLoadingDailyMix by viewModel.isLoadingDailyMix.collectAsStateWithLifecycle()
    val timeOfDayMixes by viewModel.timeOfDayMixes.collectAsStateWithLifecycle()
    val discoverWeekly by viewModel.discoverWeekly.collectAsStateWithLifecycle()
    val isLoadingDiscoverWeekly by viewModel.isLoadingDiscoverWeekly.collectAsStateWithLifecycle()
    val curatedPlaylists by viewModel.curatedPlaylists.collectAsStateWithLifecycle()
    val artistRadios by viewModel.artistRadios.collectAsStateWithLifecycle()
    val showTastePickerSheet by viewModel.showTastePickerSheet.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val isLoadingMoreSearch by viewModel.isLoadingMoreSearch.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    val remoteAlbumDetail by viewModel.remoteAlbumDetail.collectAsStateWithLifecycle()
    val remoteArtistDetail by viewModel.remoteArtistDetail.collectAsStateWithLifecycle()
    val remotePlaylistDetail by viewModel.remotePlaylistDetail.collectAsStateWithLifecycle()
    val isDetailLoading by viewModel.isDetailLoading.collectAsStateWithLifecycle()
    val isLoadingMoreDetail by viewModel.isLoadingMoreDetail.collectAsStateWithLifecycle()
    val detailSongsHasMore by viewModel.detailSongsHasMore.collectAsStateWithLifecycle()
    val detailAlbumsHasMore by viewModel.detailAlbumsHasMore.collectAsStateWithLifecycle()

    val currentLyrics by viewModel.currentLyrics.collectAsStateWithLifecycle()
    val isLoadingLyrics by viewModel.isLoadingLyrics.collectAsStateWithLifecycle()
    val localDeviceTracks by viewModel.localDeviceTracks.collectAsStateWithLifecycle()
    val isScanningLocal by viewModel.isScanningLocal.collectAsStateWithLifecycle()
    val sleepTimerOption by viewModel.sleepTimerOption.collectAsStateWithLifecycle()
    val sleepRemainingSeconds by viewModel.sleepRemainingSeconds.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val batchDownloadState by viewModel.batchDownloadState.collectAsStateWithLifecycle()

    val isMasterAdminActive = PulseBeatRepository.isMasterAdmin(activeUserId)
    val activeAccount = if (isMasterAdminActive) {
        com.example.data.UserAccountEntity(
            userId = PulseBeatRepository.MASTER_ADMIN_ID,
            displayName = "Admin (@nomercyblaze)",
            avatarColorHex = "#1DB954"
        )
    } else {
        accounts.firstOrNull { it.userId.equals(activeUserId, ignoreCase = true) }
    }
    val likedSongIds = remember(likedSongs) { likedSongs.map { it.id }.toSet() }
    val downloadedSongIds = remember(downloadedEntities) { downloadedEntities.map { it.songId }.toSet() }
    val activeDetail = detailStack.lastOrNull()

    BackHandler(enabled = activeDetail != null || selectedTab != BottomNavTab.HOME) {
        if (activeDetail != null) {
            viewModel.popDetail()
        } else {
            viewModel.selectTab(BottomNavTab.HOME)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PbCanvas)
    ) {
        Scaffold(
            containerColor = PbCanvas,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Column {
                    PulseBeatTopBar(
                        hasDetailBack = activeDetail != null,
                        activeAccount = activeAccount,
                        sleepRemainingSeconds = sleepRemainingSeconds,
                        isMasterAdmin = isMasterAdminActive,
                        onBackClick = { viewModel.popDetail() },
                        onOpenMasterAdminConsole = { viewModel.setShowMasterAdminConsole(true) },
                        onOpenFeedbackDialog = { viewModel.setShowFeedbackDialog(true) },
                        onOpenSoundSheet = { viewModel.setShowSoundSheet(true) },
                        onOpenSettingsSheet = { viewModel.setShowSettingsSheet(true) },
                        onOpenAccountSheet = { viewModel.setShowAccountSheet(true) }
                    )
                    OfflineStatusBanner(
                        isOffline = isOffline,
                        onRetryClick = { viewModel.retryConnectionAndReload() }
                    )
                }
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val currentTrack = playerState.currentTrack
                    if (currentTrack != null) {
                        DockedMiniPlayer(
                            playerState = playerState,
                            isLiked = likedSongIds.contains(currentTrack.id),
                            onExpand = { viewModel.setNowPlayingExpanded(true) },
                            onTogglePlayPause = { viewModel.togglePlayPause() },
                            onToggleLike = { viewModel.toggleLike(currentTrack) },
                            onSkipNext = { viewModel.skipToNext() },
                            onSkipPrevious = { viewModel.skipToPrevious() }
                        )
                    }

                    PulseBeatBottomNavigationBar(
                        selectedTab = selectedTab,
                        onSelectTab = { viewModel.selectTab(it) }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (val detail = activeDetail) {
                    is DetailDestination.CustomPlaylist -> {
                        val playlist = customPlaylists.firstOrNull { it.playlistId == detail.playlistId }
                            ?: allUsersPlaylists.firstOrNull { it.playlistId == detail.playlistId }
                        if (playlist != null) {
                            CustomPlaylistDetailScreen(
                                playlist = playlist,
                                currentTrack = playerState.currentTrack,
                                isPlaying = playerState.isPlaying,
                                likedSongIds = likedSongIds,
                                downloadedSongIds = downloadedSongIds,
                                downloadingSongIds = downloadingSongIds,
                                batchDownloadState = batchDownloadState,
                                onRenamePlaylist = { viewModel.renamePlaylist(playlist.playlistId, it) },
                                onDeletePlaylist = { viewModel.deletePlaylist(playlist.playlistId) },
                                onPlayTrack = { song, q -> viewModel.playTrack(song, q) },
                                onShuffleTracks = { viewModel.playShuffleList(it) },
                                onToggleLike = { viewModel.toggleLike(it) },
                                onOpenTrackMenu = { viewModel.openTrackContextMenu(it) },
                                onMoveTrack = { from, to -> viewModel.moveTrackInPlaylist(playlist.playlistId, from, to) },
                                onRemoveTrackAt = { idx -> viewModel.removeTrackFromPlaylist(playlist.playlistId, idx) },
                                onDownloadAll = {
                                    viewModel.downloadCollectionForOffline(
                                        collectionId = "custom_${playlist.playlistId}",
                                        collectionTitle = playlist.name,
                                        tracks = playlist.songs
                                    )
                                },
                                onCancelBatchDownload = { viewModel.cancelBatchDownload() }
                            )
                        } else {
                            LaunchedEffect(detail.playlistId) {
                                viewModel.popDetail()
                            }
                        }
                    }

                    is DetailDestination.RemoteAlbum -> {
                        val alb = remoteAlbumDetail
                        RemoteCollectionDetailScreen(
                            title = alb?.title ?: detail.initialTitle,
                            subtitle = listOfNotNull(
                                alb?.artist?.takeIf { it.isNotBlank() },
                                alb?.year?.takeIf { it.isNotBlank() }
                            ).joinToString(" · ").ifBlank { "Album" },
                            artworkUrl = alb?.artworkUrl?.ifBlank { detail.initialArtwork } ?: detail.initialArtwork,
                            songs = alb?.songs.orEmpty(),
                            isLoading = isDetailLoading,
                            isArtistScreen = false,
                            currentTrack = playerState.currentTrack,
                            isPlaying = playerState.isPlaying,
                            likedSongIds = likedSongIds,
                            downloadedSongIds = downloadedSongIds,
                            downloadingSongIds = downloadingSongIds,
                            collectionId = "album_${alb?.id ?: detail.albumId}",
                            batchDownloadState = batchDownloadState,
                            onPlayTrack = { song, q -> viewModel.playTrack(song, q) },
                            onShuffleTracks = { viewModel.playShuffleList(it) },
                            onToggleLike = { viewModel.toggleLike(it) },
                            onOpenTrackMenu = { viewModel.openTrackContextMenu(it) },
                            onDownloadAll = {
                                val albumTitle = alb?.title ?: detail.initialTitle
                                viewModel.downloadCollectionForOffline(
                                    collectionId = "album_${alb?.id ?: detail.albumId}",
                                    collectionTitle = albumTitle,
                                    tracks = alb?.songs.orEmpty()
                                )
                            },
                            onCancelBatchDownload = { viewModel.cancelBatchDownload() }
                        )
                    }

                    is DetailDestination.RemoteArtist -> {
                        val art = remoteArtistDetail
                        RemoteCollectionDetailScreen(
                            title = art?.name ?: detail.initialName,
                            subtitle = "${art?.topSongs?.size ?: 0}${if (detailSongsHasMore) "+" else ""} Popular Tracks · Artist",
                            artworkUrl = art?.artworkUrl?.ifBlank { detail.initialArtwork } ?: detail.initialArtwork,
                            songs = art?.topSongs.orEmpty(),
                            albums = art?.albums.orEmpty(),
                            isLoading = isDetailLoading,
                            isLoadingMore = isLoadingMoreDetail,
                            hasMoreSongs = detailSongsHasMore,
                            hasMoreAlbums = detailAlbumsHasMore,
                            isArtistScreen = true,
                            currentTrack = playerState.currentTrack,
                            isPlaying = playerState.isPlaying,
                            likedSongIds = likedSongIds,
                            downloadedSongIds = downloadedSongIds,
                            onPlayTrack = { song, q -> viewModel.playTrack(song, q) },
                            onShuffleTracks = { viewModel.playShuffleList(it) },
                            onToggleLike = { viewModel.toggleLike(it) },
                            onOpenTrackMenu = { viewModel.openTrackContextMenu(it) },
                            onLoadMoreSongs = { viewModel.loadMoreDetailSongs() },
                            onLoadMoreAlbums = { viewModel.loadMoreArtistAlbums() },
                            onOpenAlbum = { albumSummary ->
                                viewModel.pushDetail(
                                    DetailDestination.RemoteAlbum(
                                        albumSummary.id,
                                        albumSummary.title,
                                        albumSummary.artworkUrl
                                    )
                                )
                            }
                        )
                    }

                    is DetailDestination.RemotePlaylist -> {
                        val pl = remotePlaylistDetail
                        RemoteCollectionDetailScreen(
                            title = pl?.title ?: detail.initialTitle,
                            subtitle = pl?.subtitle?.ifBlank { "Featured Playlist" } ?: "Featured Playlist",
                            artworkUrl = pl?.artworkUrl?.ifBlank { detail.initialArtwork } ?: detail.initialArtwork,
                            songs = pl?.songs.orEmpty(),
                            isLoading = isDetailLoading,
                            isLoadingMore = isLoadingMoreDetail,
                            hasMoreSongs = detailSongsHasMore,
                            isArtistScreen = false,
                            currentTrack = playerState.currentTrack,
                            isPlaying = playerState.isPlaying,
                            likedSongIds = likedSongIds,
                            downloadedSongIds = downloadedSongIds,
                            downloadingSongIds = downloadingSongIds,
                            collectionId = "playlist_${pl?.id ?: detail.playlistId}",
                            batchDownloadState = batchDownloadState,
                            onPlayTrack = { song, q -> viewModel.playTrack(song, q) },
                            onShuffleTracks = { viewModel.playShuffleList(it) },
                            onToggleLike = { viewModel.toggleLike(it) },
                            onOpenTrackMenu = { viewModel.openTrackContextMenu(it) },
                            onDownloadAll = {
                                val plTitle = pl?.title ?: detail.initialTitle
                                viewModel.downloadCollectionForOffline(
                                    collectionId = "playlist_${pl?.id ?: detail.playlistId}",
                                    collectionTitle = plTitle,
                                    tracks = pl?.songs.orEmpty()
                                )
                            },
                            onCancelBatchDownload = { viewModel.cancelBatchDownload() },
                            onLoadMoreSongs = { viewModel.loadMoreDetailSongs() }
                        )
                    }

                    null -> {
                        when (selectedTab) {
                            BottomNavTab.HOME -> {
                                HomeScreen(
                                    currentTrack = playerState.currentTrack,
                                    isPlaying = playerState.isPlaying,
                                    likedSongIds = likedSongIds,
                                    selectedLanguages = userPreferences.selectedLanguages,
                                    selectedMoods = userPreferences.selectedMoods,
                                    dailyMixes = dailyMixes,
                                    isLoadingDailyMix = isLoadingDailyMix,
                                    timeOfDayMixes = timeOfDayMixes,
                                    discoverWeekly = discoverWeekly,
                                    isLoadingDiscoverWeekly = isLoadingDiscoverWeekly,
                                    curatedPlaylists = curatedPlaylists,
                                    artistRadios = artistRadios,
                                    recentSongs = recentSongs,
                                    carousels = discoveryCarousels,
                                    onToggleLanguageChip = { viewModel.toggleTasteLanguage(it) },
                                    onToggleMoodChip = { viewModel.toggleTasteMood(it) },
                                    onOpenTastePicker = { viewModel.setShowTastePickerSheet(true) },
                                    onPlayTrack = { song, q -> viewModel.playTrack(song, q) },
                                    onTogglePlayPause = { viewModel.togglePlayPause() },
                                    onToggleLike = { viewModel.toggleLike(it) },
                                    onOpenShareCard = { viewModel.openShareCardSheet(it) },
                                    onOpenWrappedTab = { viewModel.selectTab(BottomNavTab.WRAPPED) },
                                    onRefreshDailyMixes = { viewModel.refreshDailyMixes(userInitiated = true) },
                                    onSpinFreshAll = { viewModel.spinFreshRecommendations() },
                                    onOpenRemotePlaylist = { pl ->
                                        viewModel.pushDetail(DetailDestination.RemotePlaylist(pl.id, pl.title, pl.artworkUrl))
                                    },
                                    onPlayArtistRadio = { radio -> viewModel.playArtistRadio(radio) },
                                    onOpenTrackMenu = { viewModel.openTrackContextMenu(it) }
                                )
                            }

                            BottomNavTab.SEARCH -> {
                                SearchScreen(
                                    query = searchQuery,
                                    selectedFilter = searchFilter,
                                    isSearching = isSearching,
                                    isLoadingMore = isLoadingMoreSearch,
                                    results = searchResults,
                                    recentSearches = searchHistory,
                                    currentTrack = playerState.currentTrack,
                                    isPlaying = playerState.isPlaying,
                                    likedSongIds = likedSongIds,
                                    downloadedSongIds = downloadedSongIds,
                                    downloadingSongIds = downloadingSongIds,
                                    onQueryChange = { viewModel.updateSearchQuery(it) },
                                    onSelectFilter = { viewModel.selectSearchFilter(it) },
                                    onLoadMoreResults = { viewModel.loadMoreSearchResults() },
                                    onRemoveRecentSearch = { viewModel.removeRecentSearchChip(it) },
                                    onClearAllRecentSearches = { viewModel.clearAllRecentSearches() },
                                    onPlayTrack = { song, q -> viewModel.playSearchTrack(song, q) },
                                    onToggleLike = { viewModel.toggleLike(it) },
                                    onOpenTrackMenu = { viewModel.openTrackContextMenu(it) },
                                    onOpenAlbum = {
                                        viewModel.pushDetail(DetailDestination.RemoteAlbum(it.id, it.title, it.artworkUrl))
                                    },
                                    onOpenArtist = {
                                        viewModel.pushDetail(DetailDestination.RemoteArtist(it.id, it.name, it.artworkUrl))
                                    },
                                    onOpenPlaylist = {
                                        viewModel.pushDetail(DetailDestination.RemotePlaylist(it.id, it.title, it.artworkUrl))
                                    },
                                    onOpenVibe = { viewModel.openBrowseVibe(it) }
                                )
                            }

                            BottomNavTab.LIBRARY -> {
                                LibraryScreen(
                                    subTab = librarySubTab,
                                    likedSongs = likedSongs,
                                    playlists = customPlaylists,
                                    downloadedEntities = downloadedEntities,
                                    currentTrack = playerState.currentTrack,
                                    isPlaying = playerState.isPlaying,
                                    likedSongIds = likedSongIds,
                                    downloadedSongIds = downloadedSongIds,
                                    downloadingSongIds = downloadingSongIds,
                                    batchDownloadState = batchDownloadState,
                                    onSelectSubTab = { viewModel.selectLibrarySubTab(it) },
                                    onCreatePlaylist = { viewModel.createNewPlaylist(it) },
                                    onOpenCustomPlaylist = {
                                        viewModel.pushDetail(DetailDestination.CustomPlaylist(it.playlistId))
                                    },
                                    onPlayTrack = { song, q -> viewModel.playTrack(song, q) },
                                    onShuffleTracks = { viewModel.playShuffleList(it) },
                                    onToggleLike = { viewModel.toggleLike(it) },
                                    onOpenTrackMenu = { viewModel.openTrackContextMenu(it) },
                                    onDownloadAllLiked = {
                                        viewModel.downloadCollectionForOffline(
                                            collectionId = "liked_songs",
                                            collectionTitle = "Liked Songs",
                                            tracks = likedSongs
                                        )
                                    },
                                    onCancelBatchDownload = { viewModel.cancelBatchDownload() },
                                    onRemoveDownload = { viewModel.removeOfflineDownload(it) },
                                    downloadedToTrackMapper = { viewModel.repository.downloadedEntityToSongTrack(it) }
                                )
                            }

                            BottomNavTab.WRAPPED -> {
                                WrappedScreen(
                                    activeUserCode = activeAccount?.userId ?: "GUEST",
                                    activeUserName = activeAccount?.displayName ?: "Guest Listener",
                                    stats = listeningStats,
                                    isMasterAdmin = isMasterAdminActive,
                                    onOpenMasterAdminConsole = { viewModel.setShowMasterAdminConsole(true) },
                                    onPlayStatSong = { stat ->
                                        val song = viewModel.repository.statEntityToSongTrack(stat)
                                        viewModel.playTrack(song, listOf(song))
                                    }
                                )
                            }

                            BottomNavTab.LOCAL -> {
                                LocalAudioScreen(
                                    localTracks = localDeviceTracks,
                                    isScanning = isScanningLocal,
                                    currentTrack = playerState.currentTrack,
                                    isPlaying = playerState.isPlaying,
                                    likedSongIds = likedSongIds,
                                    onRequestScan = { viewModel.scanLocalAudio() },
                                    onPlayTrack = { song, q -> viewModel.playTrack(song, q) },
                                    onToggleLike = { viewModel.toggleLike(it) },
                                    onOpenTrackMenu = { viewModel.openTrackContextMenu(it) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full-Screen Now Playing Sheet Overlay
        val curTrack = playerState.currentTrack
        FullScreenNowPlayingSheet(
            visible = isNowPlayingExpanded,
            playerState = playerState,
            isLiked = curTrack != null && likedSongIds.contains(curTrack.id),
            isDownloaded = curTrack != null && downloadedSongIds.contains(curTrack.id),
            isDownloading = curTrack != null && downloadingSongIds.contains(curTrack.id),
            showLyrics = showLyricsInPlayer,
            showQueue = showQueueDrawer,
            lyricsResult = currentLyrics,
            isLoadingLyrics = isLoadingLyrics,
            sleepTimerOption = sleepTimerOption,
            sleepRemainingSeconds = sleepRemainingSeconds,
            autoPlaySimilar = userPreferences.autoPlaySimilar,
            onDismiss = { viewModel.setNowPlayingExpanded(false) },
            onTogglePlayPause = { viewModel.togglePlayPause() },
            onSeekTo = { viewModel.seekTo(it) },
            onSkipNext = { viewModel.skipToNext() },
            onSkipPrevious = { viewModel.skipToPrevious() },
            onToggleShuffle = { viewModel.toggleShuffle() },
            onCycleRepeat = { viewModel.cycleRepeatMode() },
            onToggleLike = { curTrack?.let { viewModel.toggleLike(it) } },
            onDownloadOffline = { curTrack?.let { viewModel.downloadTrackForOffline(it) } },
            onOpenShareCard = { curTrack?.let { viewModel.openShareCardSheet(it) } },
            onOpenSoundSheet = { viewModel.setShowSoundSheet(true) },
            onSelectSleepTimer = { viewModel.setSleepTimer(it) },
            onToggleLyrics = { viewModel.toggleLyricsInPlayer() },
            onToggleQueue = { viewModel.toggleQueueDrawer() },
            onPlayQueueIndex = { PulseBeatPlayerManagerProxy.playIndex(it) },
            onRemoveQueueIndex = { viewModel.removeQueueItem(it) },
            onMoveQueueItem = { from, to -> viewModel.moveQueueItem(from, to) },
            onToggleAutoPlaySimilar = { viewModel.setAutoPlaySimilar(it) },
            onNavigateToArtist = { curTrack?.let { viewModel.navigateToArtistForTrack(it) } },
            onNavigateToAlbum = { curTrack?.let { viewModel.navigateToAlbumForTrack(it) } },
            onOpenContextMenu = { curTrack?.let { viewModel.openTrackContextMenu(it) } },
            downloadedSongIds = downloadedSongIds,
            onShuffleUpcoming = { viewModel.shuffleUpcomingQueue() },
            onClearUpcoming = { viewModel.clearUpcomingQueue() },
            onSaveQueueAsPlaylist = { viewModel.saveQueueAsPlaylist(it) }
        )

        // Bottom Sheets & Dialogs
        if (showSoundSheet) {
            SoundAndPlaybackSheet(
                preferences = userPreferences,
                onSelectPreset = { viewModel.selectSoundPreset(it) },
                onToggleNormalization = { viewModel.setVolumeNormalization(it) },
                onChangeCrossfade = { viewModel.setCrossfadeSeconds(it) },
                onSelectSpeed = { viewModel.setPlaybackSpeed(it) },
                onDismiss = { viewModel.setShowSoundSheet(false) }
            )
        }

        if (showSettingsSheet) {
            SettingsBottomSheet(
                preferences = userPreferences,
                cacheSizeBytes = cacheSizeBytes,
                onSelectQuality = { viewModel.setAudioQuality(it) },
                onToggleAutoPlaySimilar = { viewModel.setAutoPlaySimilar(it) },
                onClearCache = { viewModel.clearStreamingCache() },
                onExportBackupClick = {
                    val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    exportBackupLauncher.launch("auralis-backup-$dateStr.json")
                },
                onImportBackupClick = {
                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onOpenFeedbackClick = { viewModel.setShowFeedbackDialog(true) },
                onDismiss = { viewModel.setShowSettingsSheet(false) }
            )
        }

        if (showFeedbackDialog) {
            FeedbackInstagramDialog(
                activeUserCode = activeAccount?.userId ?: "GUEST",
                onSubmitToInbox = { category, message ->
                    viewModel.submitFeedbackReport(category, message)
                },
                onShowToast = { viewModel.showToast(it) },
                onDismiss = { viewModel.setShowFeedbackDialog(false) }
            )
        }

        if (showTastePickerSheet) {
            TastePickerSheet(
                initialLanguages = userPreferences.selectedLanguages,
                initialMoods = userPreferences.selectedMoods,
                onApply = { langs, moods -> viewModel.applyTasteProfile(langs, moods) },
                onClear = { viewModel.clearTasteProfile() },
                onDismiss = { viewModel.setShowTastePickerSheet(false) }
            )
        }

        if (showMasterAdminConsole) {
            MasterAdminConsoleSheet(
                accounts = accounts,
                allPlaylists = allUsersPlaylists,
                allLikedSongs = allLikedSongEntities,
                allListeningStats = allListeningStats,
                allDownloads = allDownloadedEntities,
                feedbackReports = allFeedbackReports,
                cacheSizeBytes = cacheSizeBytes,
                isOffline = isOffline,
                mirrorStatuses = viewModel.getMirrorHealthStatuses(),
                onPlayTrack = { song, q -> viewModel.playTrack(song, q) },
                onPlayStatSong = { stat ->
                    val song = viewModel.repository.statEntityToSongTrack(stat)
                    viewModel.playTrack(song, listOf(song))
                },
                onOpenUserPlaylistDetail = { playlistId ->
                    viewModel.pushDetail(DetailDestination.CustomPlaylist(playlistId))
                },
                onDeleteUserPlaylist = { playlistId ->
                    viewModel.deletePlaylist(playlistId)
                },
                onUpdateFeedbackStatus = { reportId, status ->
                    viewModel.updateFeedbackReportStatus(reportId, status)
                },
                onDeleteFeedbackReport = { reportId ->
                    viewModel.deleteFeedbackReport(reportId)
                },
                onClearStreamingCache = { viewModel.clearStreamingCache() },
                onFactoryResetAllData = { viewModel.resetAllAppDataToFresh() },
                onSignOutOfAdmin = { viewModel.signOutMasterAdmin() },
                onShowToast = { viewModel.showToast(it) },
                onDismiss = { viewModel.setShowMasterAdminConsole(false) }
            )
        }

        if (showAccountSheet) {
            AccountSwitcherSheet(
                activeUserId = activeUserId,
                accounts = accounts,
                onSwitchToGuest = {
                    scope.launch { viewModel.repository.setActiveUser("GUEST") }
                },
                onSignInWithCode = { code, pass ->
                    viewModel.repository.signInWithCode(code, pass)
                },
                onCreateAccount = { name, pass, color, customCode ->
                    viewModel.repository.createAccount(name, pass, color, customCode)
                },
                onChangePassword = { curPass, newPass ->
                    viewModel.repository.changePassword(activeUserId, curPass, newPass)
                },
                onOpenMasterAdminConsole = { viewModel.setShowMasterAdminConsole(true) },
                onShowToast = { viewModel.showToast(it) },
                onDismiss = { viewModel.setShowAccountSheet(false) }
            )
        }

        shareSheetTrack?.let { track ->
            ShareTrackSheet(
                track = track,
                lyricsResult = if (currentLyrics?.trackId == track.id) currentLyrics else null,
                onShowToast = { viewModel.showToast(it) },
                onDismiss = { viewModel.closeShareCardSheet() }
            )
        }

        contextMenuTrack?.let { track ->
            TrackContextMenuSheet(
                track = track,
                onPlayNext = { viewModel.playNextInQueue(track) },
                onAddToQueue = { viewModel.addToQueue(track) },
                onShareTrackCard = { viewModel.openShareCardSheet(track) },
                onDownloadOffline = { viewModel.downloadTrackForOffline(track) },
                onAddToPlaylist = { viewModel.openAddToPlaylistDialog(track) },
                onNewPlaylistWithSong = { viewModel.openNewPlaylistWithTrackDialog(track) },
                onGoToArtist = { viewModel.navigateToArtistForTrack(track) },
                onGoToAlbum = { viewModel.navigateToAlbumForTrack(track) },
                onDismiss = { viewModel.closeTrackContextMenu() }
            )
        }

        addToPlaylistTrack?.let { track ->
            AddToPlaylistDialog(
                track = track,
                playlists = customPlaylists,
                onSelectPlaylist = { pl -> viewModel.requestAddTrackToPlaylist(pl, track) },
                onCreateNewWithSong = { viewModel.openNewPlaylistWithTrackDialog(track) },
                onDismiss = { viewModel.closeAddToPlaylistDialog() }
            )
        }

        newPlaylistWithTrackPrompt?.let { track ->
            NewPlaylistWithTrackDialog(
                track = track,
                onCreate = { name, s -> viewModel.createNewPlaylist(name, s) },
                onDismiss = { viewModel.closeNewPlaylistWithTrackDialog() }
            )
        }

        duplicateTrackPrompt?.let { prompt ->
            DuplicateTrackWarningDialog(
                prompt = prompt,
                onSkipDuplicate = {
                    viewModel.dismissDuplicateTrackPrompt()
                    viewModel.showToast("Skipped duplicate track")
                },
                onAddAnyway = { viewModel.confirmAddDuplicateTrack() }
            )
        }

        // Floating Batch Download Progress Pill (visible across all tabs above Mini Player)
        FloatingBatchDownloadPill(
            state = batchDownloadState,
            onCancel = { viewModel.cancelBatchDownload() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (playerState.currentTrack != null) 140.dp else 82.dp)
        )

        // Floating Auto-Dismissing Toast Pill
        FloatingToastPill(
            message = toastMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = when {
                        batchDownloadState.isActive && playerState.currentTrack != null -> 208.dp
                        batchDownloadState.isActive -> 150.dp
                        playerState.currentTrack != null -> 148.dp
                        else -> 88.dp
                    }
                )
        )
    }
}

private object PulseBeatPlayerManagerProxy {
    fun playIndex(index: Int) {
        com.example.player.PulseBeatPlayerManager.playQueueIndex(index)
    }
}

private data class NavTabSpec(
    val tab: BottomNavTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun PulseBeatBottomNavigationBar(
    selectedTab: BottomNavTab,
    onSelectTab: (BottomNavTab) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val items = listOf(
        NavTabSpec(BottomNavTab.HOME, R.string.tab_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_tab_home"),
        NavTabSpec(BottomNavTab.SEARCH, R.string.tab_search, Icons.Filled.Search, Icons.Outlined.Search, "nav_tab_search"),
        NavTabSpec(BottomNavTab.LIBRARY, R.string.tab_library, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_tab_library"),
        NavTabSpec(BottomNavTab.WRAPPED, R.string.tab_wrapped, Icons.Filled.AutoGraph, Icons.Outlined.AutoGraph, "nav_tab_wrapped"),
        NavTabSpec(BottomNavTab.LOCAL, R.string.tab_local, Icons.Filled.Folder, Icons.Outlined.Folder, "nav_tab_local")
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(PbDeepChrome)
            .border(width = 0.5.dp, color = PbCardBorder)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { spec ->
            val selected = selectedTab == spec.tab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTab(spec.tab)
                    }
                    .padding(vertical = 6.dp)
                    .testTag(spec.testTag),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) PbEmeraldSubtle else androidx.compose.ui.graphics.Color.Transparent)
                        .padding(horizontal = 14.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (selected) spec.selectedIcon else spec.unselectedIcon,
                        contentDescription = stringResource(spec.labelRes),
                        tint = if (selected) PbEmerald else PbTextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = stringResource(spec.labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 11.sp,
                    color = if (selected) PbEmerald else PbTextMuted,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                )
            }
        }
    }
}
