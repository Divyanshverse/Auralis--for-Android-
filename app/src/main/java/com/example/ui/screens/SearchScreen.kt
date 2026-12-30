package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.remember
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
import com.example.model.AlbumSummary
import com.example.model.ArtistSummary
import com.example.model.PlaylistSummary
import com.example.model.SongTrack
import com.example.network.SearchAllResults
import com.example.ui.components.ArtworkWithFallback
import com.example.model.BrowseVibeSpec
import com.example.model.BrowseVibeSpecs
import com.example.model.VibeGroup
import com.example.ui.components.FallbackIconType
import com.example.ui.components.PulsingSkeletonBox
import com.example.ui.components.SongRowItem
import com.example.ui.components.springPressClickable
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PbCardBorder
import com.example.ui.theme.PbElevatedCard
import com.example.ui.theme.PbEmerald
import com.example.ui.theme.PbInteractiveSurface
import com.example.ui.theme.PbTextDim
import com.example.ui.theme.PbTextMuted
import com.example.ui.theme.PbTextOnEmerald
import com.example.ui.theme.PbTextPrimary
import com.example.ui.theme.PbTextSecondary
import com.example.viewmodel.SearchFilterCategory

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    selectedFilter: SearchFilterCategory,
    isSearching: Boolean,
    isLoadingMore: Boolean,
    results: SearchAllResults,
    recentSearches: List<String>,
    currentTrack: SongTrack?,
    isPlaying: Boolean,
    likedSongIds: Set<String>,
    downloadedSongIds: Set<String>,
    downloadingSongIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (SearchFilterCategory) -> Unit,
    onLoadMoreResults: () -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onClearAllRecentSearches: () -> Unit,
    onPlayTrack: (SongTrack, List<SongTrack>) -> Unit,
    onToggleLike: (SongTrack) -> Unit,
    onOpenTrackMenu: (SongTrack) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onOpenVibe: (BrowseVibeSpec) -> Unit
) {
    val resultsListState = rememberLazyListState()

    val hasMoreForCurrentTab = when (selectedFilter) {
        SearchFilterCategory.ALL, SearchFilterCategory.SONGS -> results.songsHasMore
        SearchFilterCategory.ALBUMS -> results.albumsHasMore
        SearchFilterCategory.ARTISTS -> results.artistsHasMore
        SearchFilterCategory.PLAYLISTS -> results.playlistsHasMore
    }

    // Infinite scroll detector: triggers when user scrolls within 5 items of the bottom
    val shouldTriggerLoadMore by remember {
        derivedStateOf {
            val layoutInfo = resultsListState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 6 && lastVisibleIndex >= totalItems - 5
        }
    }

    LaunchedEffect(shouldTriggerLoadMore, hasMoreForCurrentTab, isLoadingMore, isSearching, selectedFilter) {
        if (shouldTriggerLoadMore && hasMoreForCurrentTab && !isLoadingMore && !isSearching && query.trim().isNotEmpty()) {
            onLoadMoreResults()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 300ms debounced Search Input Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = "Search songs, artists, albums, or moods…",
                        color = PbTextDim
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = PbEmerald
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear Search",
                                tint = PbTextMuted
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = PbElevatedCard,
                    unfocusedContainerColor = PbElevatedCard,
                    focusedBorderColor = PbEmerald,
                    unfocusedBorderColor = PbCardBorder,
                    focusedTextColor = PbTextPrimary,
                    unfocusedTextColor = PbTextPrimary,
                    cursorColor = PbEmerald
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input_field")
            )
        }

        if (query.trim().isEmpty()) {
            // EMPTY STATE: Recent Search Chips + 6 Curated Vibe Cards
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                if (recentSearches.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recent Searches",
                                style = MaterialTheme.typography.titleMedium,
                                color = PbTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Clear all",
                                style = MaterialTheme.typography.labelMedium,
                                color = PbEmerald,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { onClearAllRecentSearches() }
                                    .padding(vertical = 4.dp, horizontal = 6.dp)
                                    .testTag("clear_recent_searches_button")
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recentSearches.take(12).forEach { chipText ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(PbElevatedCard)
                                        .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                                        .clickable { onQueryChange(chipText) }
                                        .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = PbTextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = chipText,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PbTextSecondary
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .clickable { onRemoveRecentSearch(chipText) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove $chipText",
                                            tint = PbTextDim,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }

                item {
                    Text(
                        text = "Browse Vibes & Moods",
                        style = MaterialTheme.typography.titleLarge,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "22 curated modes loaded only when you tap",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextMuted
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }

                VibeGroup.entries.forEach { group ->
                    val groupCards = BrowseVibeSpecs.filter { it.group == group }
                    item(key = "vibe_group_header_${group.name}") {
                        Text(
                            text = group.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = group.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = PbTextMuted
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    val rows = groupCards.chunked(2)
                    items(rows, key = { pair -> "vibe_row_${pair.first().id}" }) { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { card ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(104.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(PbElevatedCard)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(card.startColorHex), Color(card.endColorHex))
                                            )
                                        )
                                        .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
                                        .springPressClickable { onOpenVibe(card) }
                                        .padding(14.dp)
                                        .testTag("vibe_card_${card.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = card.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = PbTextPrimary,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = card.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PbTextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    item(key = "vibe_group_space_${group.name}") {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                item { Spacer(modifier = Modifier.height(140.dp)) }
            }
        } else {
            // ACTIVE RESULTS: Filter Chips with Live Loaded Counts
            val totalLoadedCount = results.songs.size + results.albums.size + results.artists.size + results.playlists.size
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchFilterCategory.entries) { cat ->
                    val countLabel = when (cat) {
                        SearchFilterCategory.ALL -> if (results.songsHasMore) "${totalLoadedCount}+" else "$totalLoadedCount"
                        SearchFilterCategory.SONGS -> if (results.songsHasMore) "${results.songs.size}+" else "${results.songs.size}"
                        SearchFilterCategory.ALBUMS -> if (results.albumsHasMore) "${results.albums.size}+" else "${results.albums.size}"
                        SearchFilterCategory.ARTISTS -> if (results.artistsHasMore) "${results.artists.size}+" else "${results.artists.size}"
                        SearchFilterCategory.PLAYLISTS -> if (results.playlistsHasMore) "${results.playlists.size}+" else "${results.playlists.size}"
                    }
                    val selected = selectedFilter == cat
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) PbEmerald else PbElevatedCard)
                            .border(1.dp, if (selected) PbEmerald else PbCardBorder, RoundedCornerShape(50))
                            .clickable { onSelectFilter(cat) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                            .testTag("search_filter_${cat.name}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) PbTextOnEmerald else PbTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = countLabel,
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = if (selected) PbTextOnEmerald else PbTextMuted,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (isSearching) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(8) {
                        PulsingSkeletonBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(62.dp),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = resultsListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 150.dp)
                ) {
                    // 1. Richer "ALL" Tab: Top Artists Carousel, Top Playlists Carousel, Top Albums Carousel + Full Infinite-Scroll Songs
                    if (selectedFilter == SearchFilterCategory.ALL) {
                        if (results.artists.isNotEmpty()) {
                            item(key = "all_artists_header") {
                                SearchCategoryHeaderWithSeeAll(
                                    title = "Artists (${results.artists.size}${if (results.artistsHasMore) "+" else ""})",
                                    onSeeAllClick = { onSelectFilter(SearchFilterCategory.ARTISTS) }
                                )
                            }
                            item(key = "all_artists_carousel") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(results.artists.take(15), key = { "all_artist_${it.id}" }) { artist ->
                                        Column(
                                            modifier = Modifier
                                                .width(120.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(PbElevatedCard)
                                                .border(1.dp, PbCardBorder, RoundedCornerShape(14.dp))
                                                .springPressClickable { onOpenArtist(artist) }
                                                .padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            ArtworkWithFallback(
                                                artworkUrl = artist.artworkUrl,
                                                contentDescription = artist.name,
                                                modifier = Modifier.size(76.dp),
                                                shape = CircleShape,
                                                fallbackType = FallbackIconType.USER
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = artist.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = PbTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = artist.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PbTextMuted,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (results.playlists.isNotEmpty()) {
                            item(key = "all_playlists_header") {
                                SearchCategoryHeaderWithSeeAll(
                                    title = "Playlists (${results.playlists.size}${if (results.playlistsHasMore) "+" else ""})",
                                    onSeeAllClick = { onSelectFilter(SearchFilterCategory.PLAYLISTS) }
                                )
                            }
                            item(key = "all_playlists_carousel") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(results.playlists.take(15), key = { "all_pl_${it.id}" }) { pl ->
                                        Column(
                                            modifier = Modifier
                                                .width(148.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(PbElevatedCard)
                                                .border(1.dp, PbCardBorder, RoundedCornerShape(14.dp))
                                                .springPressClickable { onOpenPlaylist(pl) }
                                                .padding(10.dp)
                                        ) {
                                            ArtworkWithFallback(
                                                artworkUrl = pl.artworkUrl,
                                                contentDescription = pl.title,
                                                modifier = Modifier.size(128.dp),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = pl.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = PbTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = pl.subtitle.ifBlank { "Featured Playlist" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PbTextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (results.albums.isNotEmpty()) {
                            item(key = "all_albums_header") {
                                SearchCategoryHeaderWithSeeAll(
                                    title = "Albums (${results.albums.size}${if (results.albumsHasMore) "+" else ""})",
                                    onSeeAllClick = { onSelectFilter(SearchFilterCategory.ALBUMS) }
                                )
                            }
                            item(key = "all_albums_carousel") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(results.albums.take(15), key = { "all_alb_${it.id}" }) { album ->
                                        Column(
                                            modifier = Modifier
                                                .width(148.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(PbElevatedCard)
                                                .border(1.dp, PbCardBorder, RoundedCornerShape(14.dp))
                                                .springPressClickable { onOpenAlbum(album) }
                                                .padding(10.dp)
                                        ) {
                                            ArtworkWithFallback(
                                                artworkUrl = album.artworkUrl,
                                                contentDescription = album.title,
                                                modifier = Modifier.size(128.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                fallbackType = FallbackIconType.DISC
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = album.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = PbTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = album.artist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = PbTextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (results.songs.isNotEmpty()) {
                            item(key = "all_songs_header") {
                                SearchCategoryHeaderWithSeeAll(
                                    title = "Songs (${results.songs.size}${if (results.songsHasMore) "+" else ""})",
                                    onSeeAllClick = { onSelectFilter(SearchFilterCategory.SONGS) }
                                )
                            }
                            itemsIndexed(results.songs, key = { _, s -> "all_song_${s.id}" }) { idx, song ->
                                SongRowItem(
                                    track = song,
                                    isCurrentTrack = currentTrack?.id == song.id,
                                    isPlaying = isPlaying,
                                    isLiked = likedSongIds.contains(song.id),
                                    isDownloaded = downloadedSongIds.contains(song.id),
                                    isDownloading = downloadingSongIds.contains(song.id),
                                    indexNumber = idx + 1,
                                    onTrackClick = { onPlayTrack(song, results.songs) },
                                    onLikeClick = { onToggleLike(song) },
                                    onMoreClick = { onOpenTrackMenu(song) }
                                )
                            }
                        }
                    }

                    // 2. Dedicated Songs Tab (Paginated with Infinite Scroll)
                    if (selectedFilter == SearchFilterCategory.SONGS && results.songs.isNotEmpty()) {
                        item(key = "songs_tab_header") {
                            SearchCategoryTitle("Songs (${results.songs.size}${if (results.songsHasMore) "+" else ""})")
                        }
                        itemsIndexed(results.songs, key = { _, s -> "tab_song_${s.id}" }) { idx, song ->
                            SongRowItem(
                                track = song,
                                isCurrentTrack = currentTrack?.id == song.id,
                                isPlaying = isPlaying,
                                isLiked = likedSongIds.contains(song.id),
                                isDownloaded = downloadedSongIds.contains(song.id),
                                isDownloading = downloadingSongIds.contains(song.id),
                                indexNumber = idx + 1,
                                onTrackClick = { onPlayTrack(song, results.songs) },
                                onLikeClick = { onToggleLike(song) },
                                onMoreClick = { onOpenTrackMenu(song) }
                            )
                        }
                    }

                    // 3. Dedicated Artists Tab (Paginated with Infinite Scroll)
                    if (selectedFilter == SearchFilterCategory.ARTISTS && results.artists.isNotEmpty()) {
                        item(key = "artists_tab_header") {
                            SearchCategoryTitle("Artists (${results.artists.size}${if (results.artistsHasMore) "+" else ""})")
                        }
                        items(results.artists, key = { "artist_row_${it.id}" }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenArtist(artist) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkWithFallback(
                                    artworkUrl = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    modifier = Modifier.size(56.dp),
                                    shape = CircleShape,
                                    fallbackType = FallbackIconType.USER
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PbTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = artist.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PbTextMuted
                                    )
                                }
                            }
                        }
                    }

                    // 4. Dedicated Albums Tab (Paginated with Infinite Scroll)
                    if (selectedFilter == SearchFilterCategory.ALBUMS && results.albums.isNotEmpty()) {
                        item(key = "albums_tab_header") {
                            SearchCategoryTitle("Albums (${results.albums.size}${if (results.albumsHasMore) "+" else ""})")
                        }
                        items(results.albums, key = { "search_album_${it.id}" }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenAlbum(album) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkWithFallback(
                                    artworkUrl = album.artworkUrl,
                                    contentDescription = album.title,
                                    modifier = Modifier.size(56.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    fallbackType = FallbackIconType.DISC
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = album.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PbTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(album.artist)
                                            if (album.year.isNotBlank()) append(" · ${album.year}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PbTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 5. Dedicated Playlists Tab (Paginated with Infinite Scroll)
                    if (selectedFilter == SearchFilterCategory.PLAYLISTS && results.playlists.isNotEmpty()) {
                        item(key = "playlists_tab_header") {
                            SearchCategoryTitle("Playlists (${results.playlists.size}${if (results.playlistsHasMore) "+" else ""})")
                        }
                        items(results.playlists, key = { "search_pl_${it.id}" }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPlaylist(pl) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkWithFallback(
                                    artworkUrl = pl.artworkUrl,
                                    contentDescription = pl.title,
                                    modifier = Modifier.size(56.dp),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PbTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = pl.subtitle.ifBlank { "Featured Playlist" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PbTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Pagination Footer Spinner / Load More Fallback Pill
                    if (isLoadingMore) {
                        item(key = "pagination_loading_spinner") {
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
                                        text = "Loading more results…",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PbTextSecondary
                                    )
                                }
                            }
                        }
                    } else if (hasMoreForCurrentTab) {
                        item(key = "pagination_load_more_button") {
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
                                        .springPressClickable { onLoadMoreResults() }
                                        .padding(horizontal = 22.dp, vertical = 10.dp)
                                        .testTag("search_load_more_button")
                                ) {
                                    Text(
                                        text = "Load More Results",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PbEmerald,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }

                    if (totalLoadedCount == 0 && !isSearching) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 64.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = PbTextDim,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No matches found for \"$query\"",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PbTextSecondary
                                )
                                Text(
                                    text = "Try searching another song title, artist, or mood",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PbTextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchCategoryTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = PbTextPrimary,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun SearchCategoryHeaderWithSeeAll(
    title: String,
    onSeeAllClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = PbTextPrimary,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "See all",
            style = MaterialTheme.typography.labelLarge,
            color = PbEmerald,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { onSeeAllClick() }
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
