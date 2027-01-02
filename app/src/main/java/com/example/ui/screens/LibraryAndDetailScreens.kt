package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CustomPlaylistModel
import com.example.data.DownloadedSongEntity
import com.example.model.AlbumSummary
import com.example.model.PlaylistSortOrder
import com.example.model.SongTrack
import com.example.ui.components.ArtworkWithFallback
import com.example.ui.components.FallbackIconType
import com.example.ui.components.PulsingSkeletonBox
import com.example.ui.components.SongRowItem
import com.example.ui.components.springPressClickable
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PbCardBorder
import com.example.ui.theme.PbDestructiveRed
import com.example.ui.theme.PbElevatedCard
import com.example.ui.theme.PbEmerald
import com.example.ui.theme.PbInteractiveSurface
import com.example.ui.theme.PbTextDim
import com.example.ui.theme.PbTextMuted
import com.example.ui.theme.PbTextOnEmerald
import com.example.ui.components.CollectionDownloadControl
import com.example.ui.theme.PbTextPrimary
import com.example.ui.theme.PbTextSecondary
import com.example.viewmodel.BatchDownloadState
import com.example.viewmodel.LibrarySubTab

@Composable
fun LibraryScreen(
    subTab: LibrarySubTab,
    likedSongs: List<SongTrack>,
    playlists: List<CustomPlaylistModel>,
    downloadedEntities: List<DownloadedSongEntity>,
    currentTrack: SongTrack?,
    isPlaying: Boolean,
    likedSongIds: Set<String>,
    downloadedSongIds: Set<String>,
    downloadingSongIds: Set<String>,
    batchDownloadState: BatchDownloadState = BatchDownloadState(),
    onSelectSubTab: (LibrarySubTab) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenCustomPlaylist: (CustomPlaylistModel) -> Unit,
    onPlayTrack: (SongTrack, List<SongTrack>) -> Unit,
    onShuffleTracks: (List<SongTrack>) -> Unit,
    onToggleLike: (SongTrack) -> Unit,
    onOpenTrackMenu: (SongTrack) -> Unit,
    onDownloadAllLiked: () -> Unit = {},
    onCancelBatchDownload: () -> Unit = {},
    onRemoveDownload: (String) -> Unit,
    downloadedToTrackMapper: (DownloadedSongEntity) -> SongTrack
) {
    var showInlineCreate by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Segmented Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf(
                Triple(LibrarySubTab.LIKED, "Liked Songs", likedSongs.size),
                Triple(LibrarySubTab.PLAYLISTS, "Playlists", playlists.size),
                Triple(LibrarySubTab.DOWNLOADS, "Downloads", downloadedEntities.size)
            )
            tabs.forEach { (tab, title, count) ->
                val active = subTab == tab
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(if (active) PbEmerald else PbElevatedCard)
                        .border(1.dp, if (active) PbEmerald else PbCardBorder, RoundedCornerShape(50))
                        .clickable { onSelectSubTab(tab) }
                        .padding(vertical = 10.dp, horizontal = 8.dp)
                        .testTag("library_pill_${tab.name}"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) PbTextOnEmerald else PbTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = count.toString(),
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = if (active) PbTextOnEmerald else PbTextMuted,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        when (subTab) {
            LibrarySubTab.LIKED -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 150.dp)
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF1DB954).copy(alpha = 0.34f),
                                            Color(0xFF10582E).copy(alpha = 0.16f),
                                            PbElevatedCard
                                        )
                                    )
                                )
                                .border(1.dp, PbEmerald.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
                                .padding(18.dp)
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(PbEmerald),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Favorite,
                                            contentDescription = null,
                                            tint = PbTextOnEmerald,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = "Liked Songs",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = PbTextPrimary
                                        )
                                        Text(
                                            text = "${likedSongs.size} saved tracks in your personal vault",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PbTextSecondary
                                        )
                                    }
                                }
                                if (likedSongs.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    PlayAndShuffleRow(
                                        onPlay = { onPlayTrack(likedSongs.first(), likedSongs) },
                                        onShuffle = { onShuffleTracks(likedSongs) }
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    CollectionDownloadControl(
                                        collectionId = "liked_songs",
                                        collectionTitle = "Liked Songs",
                                        songs = likedSongs,
                                        downloadedSongIds = downloadedSongIds,
                                        batchDownloadState = batchDownloadState,
                                        onDownloadAll = onDownloadAllLiked,
                                        onCancelDownload = onCancelBatchDownload
                                    )
                                }
                            }
                        }
                    }

                    if (likedSongs.isEmpty()) {
                        item {
                            EmptyLibraryNotice(
                                title = "No Liked Songs Yet",
                                subtitle = "Tap the heart icon on any song to build your collection"
                            )
                        }
                    } else {
                        itemsIndexed(likedSongs, key = { _, s -> "liked_${s.id}" }) { index, song ->
                            SongRowItem(
                                track = song,
                                isCurrentTrack = currentTrack?.id == song.id,
                                isPlaying = isPlaying,
                                isLiked = true,
                                isDownloaded = downloadedSongIds.contains(song.id),
                                isDownloading = downloadingSongIds.contains(song.id),
                                indexNumber = index + 1,
                                onTrackClick = { onPlayTrack(song, likedSongs) },
                                onLikeClick = { onToggleLike(song) },
                                onMoreClick = { onOpenTrackMenu(song) }
                            )
                        }
                    }
                }
            }

            LibrarySubTab.PLAYLISTS -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    item {
                        if (!showInlineCreate) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(PbElevatedCard)
                                    .border(1.dp, PbEmerald.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                    .springPressClickable { showInlineCreate = true }
                                    .padding(16.dp)
                                    .testTag("new_playlist_inline_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PbEmerald),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "New Playlist",
                                        tint = PbTextOnEmerald
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = "+ New Playlist",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PbTextPrimary,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Create a custom mix for your current account",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PbTextMuted
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(PbElevatedCard)
                                    .border(1.dp, PbEmerald, RoundedCornerShape(16.dp))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "Create New Playlist",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PbEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = newPlaylistName,
                                    onValueChange = { newPlaylistName = it },
                                    placeholder = { Text("Playlist name (e.g. Midnight Drive)", color = PbTextDim) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = PbEmerald,
                                        unfocusedBorderColor = PbCardBorder,
                                        focusedTextColor = PbTextPrimary,
                                        unfocusedTextColor = PbTextPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("new_playlist_name_input")
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(PbInteractiveSurface)
                                            .clickable {
                                                showInlineCreate = false
                                                newPlaylistName = ""
                                            }
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text("Cancel", style = MaterialTheme.typography.labelLarge, color = PbTextSecondary)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(PbEmerald)
                                            .clickable {
                                                if (newPlaylistName.isNotBlank()) {
                                                    onCreatePlaylist(newPlaylistName)
                                                    newPlaylistName = ""
                                                    showInlineCreate = false
                                                }
                                            }
                                            .padding(horizontal = 18.dp, vertical = 8.dp)
                                            .testTag("confirm_create_playlist_button")
                                    ) {
                                        Text(
                                            text = "Create",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = PbTextOnEmerald,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    if (playlists.isEmpty()) {
                        item {
                            EmptyLibraryNotice(
                                title = "No Custom Playlists Yet",
                                subtitle = "Create your first playlist above or from any song's 3-dot menu"
                            )
                        }
                    } else {
                        items(playlists, key = { it.playlistId }) { pl ->
                            val leadArt = pl.songs.firstOrNull()?.artworkUrl.orEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(PbElevatedCard)
                                    .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
                                    .springPressClickable { onOpenCustomPlaylist(pl) }
                                    .padding(12.dp)
                                    .testTag("custom_playlist_item_${pl.playlistId}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkWithFallback(
                                    artworkUrl = leadArt,
                                    contentDescription = pl.name,
                                    modifier = Modifier.size(58.dp),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PbTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${pl.songs.size} songs",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        color = PbTextMuted
                                    )
                                }
                                if (pl.songs.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(PbEmerald)
                                            .clickable { onPlayTrack(pl.songs.first(), pl.songs) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Play Playlist",
                                            tint = PbTextOnEmerald
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(140.dp)) }
                }
            }

            LibrarySubTab.DOWNLOADS -> {
                val downloadedTracks = remember(downloadedEntities) {
                    downloadedEntities.map(downloadedToTrackMapper)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 150.dp)
                ) {
                    if (downloadedTracks.isNotEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(PbElevatedCard)
                                    .border(1.dp, PbCardBorder, RoundedCornerShape(18.dp))
                                    .padding(16.dp)
                            ) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.DownloadDone,
                                            contentDescription = null,
                                            tint = PbEmerald,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "Offline Downloads",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = PbTextPrimary,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text(
                                                text = "${downloadedTracks.size} tracks saved permanently on device",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PbTextSecondary
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    PlayAndShuffleRow(
                                        onPlay = { onPlayTrack(downloadedTracks.first(), downloadedTracks) },
                                        onShuffle = { onShuffleTracks(downloadedTracks) }
                                    )
                                }
                            }
                        }
                        itemsIndexed(downloadedTracks, key = { _, s -> "dl_${s.id}" }) { idx, song ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.weight(1f)) {
                                    SongRowItem(
                                        track = song,
                                        isCurrentTrack = currentTrack?.id == song.id,
                                        isPlaying = isPlaying,
                                        isLiked = likedSongIds.contains(song.id),
                                        isDownloaded = true,
                                        indexNumber = idx + 1,
                                        onTrackClick = { onPlayTrack(song, downloadedTracks) },
                                        onLikeClick = { onToggleLike(song) },
                                        onMoreClick = { onOpenTrackMenu(song) }
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveDownload(song.id) },
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete Download",
                                        tint = PbDestructiveRed
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            EmptyLibraryNotice(
                                title = "No Offline Downloads Yet",
                                subtitle = "Tap 'Download for Offline' on Now Playing or any track's 3-dot menu"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomPlaylistDetailScreen(
    playlist: CustomPlaylistModel,
    currentTrack: SongTrack?,
    isPlaying: Boolean,
    likedSongIds: Set<String>,
    downloadedSongIds: Set<String>,
    downloadingSongIds: Set<String> = emptySet(),
    batchDownloadState: BatchDownloadState = BatchDownloadState(),
    onRenamePlaylist: (String) -> Unit,
    onDeletePlaylist: () -> Unit,
    onPlayTrack: (SongTrack, List<SongTrack>) -> Unit,
    onShuffleTracks: (List<SongTrack>) -> Unit,
    onToggleLike: (SongTrack) -> Unit,
    onOpenTrackMenu: (SongTrack) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemoveTrackAt: (Int) -> Unit,
    onDownloadAll: () -> Unit = {},
    onCancelBatchDownload: () -> Unit = {}
) {
    var isRenaming by remember { mutableStateOf(false) }
    var renameText by remember(playlist.name) { mutableStateOf(playlist.name) }
    var confirmDeleteStep by remember { mutableStateOf(false) }
    var innerSearchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(PlaylistSortOrder.DATE_ADDED) }

    val displayedSongs = remember(playlist.songs, innerSearchQuery, sortOrder) {
        val filtered = if (innerSearchQuery.isBlank()) {
            playlist.songs.mapIndexed { index, songTrack -> index to songTrack }
        } else {
            val q = innerSearchQuery.trim().lowercase()
            playlist.songs.mapIndexedNotNull { index, s ->
                if (s.title.lowercase().contains(q) || s.artist.lowercase().contains(q)) index to s else null
            }
        }
        when (sortOrder) {
            PlaylistSortOrder.DATE_ADDED -> filtered
            PlaylistSortOrder.TITLE -> filtered.sortedBy { it.second.title.lowercase() }
            PlaylistSortOrder.ARTIST -> filtered.sortedBy { it.second.artist.lowercase() }
        }
    }

    val canReorder = sortOrder == PlaylistSortOrder.DATE_ADDED && innerSearchQuery.isBlank()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 150.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(PbElevatedCard)
                    .border(1.dp, PbCardBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkWithFallback(
                        artworkUrl = playlist.songs.firstOrNull()?.artworkUrl.orEmpty(),
                        contentDescription = playlist.name,
                        modifier = Modifier.size(76.dp),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        if (!isRenaming) {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = PbTextPrimary
                            )
                            Text(
                                text = "${playlist.songs.size} tracks · Custom Playlist",
                                style = MaterialTheme.typography.bodySmall,
                                color = PbTextMuted
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = renameText,
                                    onValueChange = { renameText = it },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = PbEmerald,
                                        unfocusedBorderColor = PbCardBorder,
                                        focusedTextColor = PbTextPrimary,
                                        unfocusedTextColor = PbTextPrimary
                                    )
                                )
                                IconButton(onClick = {
                                    onRenamePlaylist(renameText)
                                    isRenaming = false
                                }) {
                                    Icon(Icons.Default.Check, contentDescription = "Save Name", tint = PbEmerald)
                                }
                                IconButton(onClick = { isRenaming = false }) {
                                    Icon(Icons.Default.Close, contentDescription = "Cancel", tint = PbTextMuted)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isRenaming) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PbInteractiveSurface)
                                .clickable {
                                    renameText = playlist.name
                                    isRenaming = true
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename", tint = PbTextSecondary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Rename", style = MaterialTheme.typography.labelMedium, color = PbTextPrimary)
                        }
                    }

                    if (!confirmDeleteStep) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PbInteractiveSurface)
                                .clickable { confirmDeleteStep = true }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("delete_playlist_step1_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = PbDestructiveRed, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete", style = MaterialTheme.typography.labelMedium, color = PbDestructiveRed)
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PbDestructiveRed)
                                .clickable { onDeletePlaylist() }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("confirm_delete_playlist_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Confirm Delete", style = MaterialTheme.typography.labelMedium, color = PbTextOnEmerald, fontWeight = FontWeight.ExtraBold)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PbInteractiveSurface)
                                .clickable { confirmDeleteStep = false }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Cancel", style = MaterialTheme.typography.labelMedium, color = PbTextSecondary)
                        }
                    }
                }

                if (playlist.songs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    PlayAndShuffleRow(
                        onPlay = { onPlayTrack(displayedSongs.firstOrNull()?.second ?: playlist.songs.first(), displayedSongs.map { it.second }) },
                        onShuffle = { onShuffleTracks(playlist.songs) }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    CollectionDownloadControl(
                        collectionId = "custom_${playlist.playlistId}",
                        collectionTitle = playlist.name,
                        songs = playlist.songs,
                        downloadedSongIds = downloadedSongIds,
                        batchDownloadState = batchDownloadState,
                        onDownloadAll = onDownloadAll,
                        onCancelDownload = onCancelBatchDownload
                    )
                }
            }
        }

        if (playlist.songs.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    OutlinedTextField(
                        value = innerSearchQuery,
                        onValueChange = { innerSearchQuery = it },
                        placeholder = { Text("Search inside playlist…", color = PbTextDim) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = PbTextMuted) },
                        trailingIcon = {
                            if (innerSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { innerSearchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = PbTextMuted)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = PbElevatedCard,
                            unfocusedContainerColor = PbElevatedCard,
                            focusedBorderColor = PbEmerald,
                            unfocusedBorderColor = PbCardBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Sort:",
                            style = MaterialTheme.typography.labelMedium,
                            color = PbTextMuted
                        )
                        PlaylistSortOrder.entries.forEach { order ->
                            val selected = sortOrder == order
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) PbEmerald else PbElevatedCard)
                                    .border(1.dp, if (selected) PbEmerald else PbCardBorder, RoundedCornerShape(50))
                                    .clickable { sortOrder = order }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = order.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) PbTextOnEmerald else PbTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }

        itemsIndexed(displayedSongs, key = { idx, pair -> "pl_song_${pair.first}_${pair.second.id}_$idx" }) { displayIdx, (originalIndex, song) ->
            SongRowItem(
                track = song,
                isCurrentTrack = currentTrack?.id == song.id,
                isPlaying = isPlaying,
                isLiked = likedSongIds.contains(song.id),
                isDownloaded = downloadedSongIds.contains(song.id),
                isDownloading = downloadingSongIds.contains(song.id),
                indexNumber = displayIdx + 1,
                showReorderControls = canReorder,
                canMoveUp = canReorder && originalIndex > 0,
                canMoveDown = canReorder && originalIndex < playlist.songs.lastIndex,
                onMoveUp = { onMoveTrack(originalIndex, originalIndex - 1) },
                onMoveDown = { onMoveTrack(originalIndex, originalIndex + 1) },
                onTrackClick = { onPlayTrack(song, displayedSongs.map { it.second }) },
                onLikeClick = { onToggleLike(song) },
                onMoreClick = { onOpenTrackMenu(song) }
            )
        }
    }
}

@Composable
fun RemoteCollectionDetailScreen(
    title: String,
    subtitle: String,
    artworkUrl: String,
    songs: List<SongTrack>,
    albums: List<AlbumSummary> = emptyList(),
    isLoading: Boolean,
    isLoadingMore: Boolean = false,
    hasMoreSongs: Boolean = false,
    hasMoreAlbums: Boolean = false,
    isArtistScreen: Boolean = false,
    currentTrack: SongTrack?,
    isPlaying: Boolean,
    likedSongIds: Set<String>,
    downloadedSongIds: Set<String>,
    downloadingSongIds: Set<String> = emptySet(),
    collectionId: String = "",
    batchDownloadState: BatchDownloadState = BatchDownloadState(),
    onPlayTrack: (SongTrack, List<SongTrack>) -> Unit,
    onShuffleTracks: (List<SongTrack>) -> Unit,
    onToggleLike: (SongTrack) -> Unit,
    onOpenTrackMenu: (SongTrack) -> Unit,
    onDownloadAll: (() -> Unit)? = null,
    onCancelBatchDownload: () -> Unit = {},
    onLoadMoreSongs: (() -> Unit)? = null,
    onLoadMoreAlbums: (() -> Unit)? = null,
    onOpenAlbum: ((AlbumSummary) -> Unit)? = null
) {
    val listState = rememberLazyListState()

    val shouldLoadMoreSongs by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 6 && lastVisible >= totalItems - 5
        }
    }

    LaunchedEffect(shouldLoadMoreSongs, hasMoreSongs, isLoadingMore, isLoading) {
        if (shouldLoadMoreSongs && hasMoreSongs && !isLoadingMore && !isLoading) {
            onLoadMoreSongs?.invoke()
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 150.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(PbElevatedCard)
                    .border(1.dp, PbCardBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ArtworkWithFallback(
                    artworkUrl = artworkUrl,
                    contentDescription = title,
                    modifier = Modifier.size(136.dp),
                    shape = if (isArtistScreen) CircleShape else RoundedCornerShape(18.dp),
                    fallbackType = if (isArtistScreen) FallbackIconType.USER else FallbackIconType.DISC
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = PbTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PbTextSecondary
                )
                if (songs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    PlayAndShuffleRow(
                        onPlay = { onPlayTrack(songs.first(), songs) },
                        onShuffle = { onShuffleTracks(songs) }
                    )
                    if (!isArtistScreen && onDownloadAll != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        CollectionDownloadControl(
                            collectionId = collectionId.ifBlank { "remote_$title" },
                            collectionTitle = title,
                            songs = songs,
                            downloadedSongIds = downloadedSongIds,
                            batchDownloadState = batchDownloadState,
                            onDownloadAll = onDownloadAll,
                            onCancelDownload = onCancelBatchDownload
                        )
                    }
                }
            }
        }

        if (isLoading && songs.isEmpty()) {
            items(8) {
                PulsingSkeletonBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .height(58.dp),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        } else {
            // If Artist Screen, display Albums carousel at the top so user can browse both albums and infinite-scroll songs
            if (isArtistScreen && albums.isNotEmpty() && onOpenAlbum != null) {
                item(key = "artist_albums_section") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Albums & Singles (${albums.size}${if (hasMoreAlbums) "+" else ""})",
                            style = MaterialTheme.typography.titleLarge,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (hasMoreAlbums && onLoadMoreAlbums != null) {
                            Text(
                                text = "Load More Albums",
                                style = MaterialTheme.typography.labelLarge,
                                color = PbEmerald,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onLoadMoreAlbums() }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(albums, key = { "artist_alb_${it.id}" }) { alb ->
                            Column(
                                modifier = Modifier
                                    .width(146.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(PbElevatedCard)
                                    .border(1.dp, PbCardBorder, RoundedCornerShape(14.dp))
                                    .springPressClickable { onOpenAlbum(alb) }
                                    .padding(10.dp)
                            ) {
                                ArtworkWithFallback(
                                    artworkUrl = alb.artworkUrl,
                                    contentDescription = alb.title,
                                    modifier = Modifier.size(126.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    fallbackType = FallbackIconType.DISC
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = alb.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PbTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = alb.year.ifBlank { "Album" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PbTextMuted
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            if (songs.isNotEmpty()) {
                item(key = "detail_songs_header") {
                    Text(
                        text = if (isArtistScreen) "Popular Songs (${songs.size}${if (hasMoreSongs) "+" else ""})"
                        else "Tracks (${songs.size}${if (hasMoreSongs) "+" else ""})",
                        style = MaterialTheme.typography.titleLarge,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            itemsIndexed(songs, key = { _, s -> "detail_song_${s.id}" }) { idx, song ->
                SongRowItem(
                    track = song,
                    isCurrentTrack = currentTrack?.id == song.id,
                    isPlaying = isPlaying,
                    isLiked = likedSongIds.contains(song.id),
                    isDownloaded = downloadedSongIds.contains(song.id),
                    isDownloading = downloadingSongIds.contains(song.id),
                    indexNumber = idx + 1,
                    onTrackClick = { onPlayTrack(song, songs) },
                    onLikeClick = { onToggleLike(song) },
                    onMoreClick = { onOpenTrackMenu(song) }
                )
            }

            if (isLoadingMore) {
                item(key = "detail_loading_more_spinner") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                color = PbEmerald,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Loading more tracks…",
                                style = MaterialTheme.typography.labelLarge,
                                color = PbTextSecondary
                            )
                        }
                    }
                }
            } else if (hasMoreSongs && onLoadMoreSongs != null) {
                item(key = "detail_load_more_button") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PbInteractiveSurface)
                                .border(1.dp, PbEmerald.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .springPressClickable { onLoadMoreSongs() }
                                .padding(horizontal = 22.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Load More Songs",
                                style = MaterialTheme.typography.labelLarge,
                                color = PbEmerald,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayAndShuffleRow(
    onPlay: () -> Unit,
    onShuffle: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(50))
                .background(PbEmerald)
                .springPressClickable { onPlay() }
                .padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = PbTextOnEmerald, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Play", style = MaterialTheme.typography.labelLarge, color = PbTextOnEmerald, fontWeight = FontWeight.ExtraBold)
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(50))
                .background(PbInteractiveSurface)
                .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                .springPressClickable { onShuffle() }
                .padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Shuffle, contentDescription = null, tint = PbEmerald, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Shuffle", style = MaterialTheme.typography.labelLarge, color = PbTextPrimary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun EmptyLibraryNotice(
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 56.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.QueueMusic,
            contentDescription = null,
            tint = PbTextDim,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = PbTextPrimary,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = PbTextMuted
        )
    }
}
