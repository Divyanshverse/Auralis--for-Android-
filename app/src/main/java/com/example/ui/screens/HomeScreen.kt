package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.model.DailyMixCardData
import com.example.model.SongTrack
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ArtworkWithFallback
import com.example.ui.components.PulsingSkeletonBox
import com.example.ui.components.formatDurationMmSs
import com.example.ui.components.springPressClickable
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PbCardBorder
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
import com.example.viewmodel.DiscoveryCarousel

@Composable
fun HomeScreen(
    currentTrack: SongTrack?,
    isPlaying: Boolean,
    likedSongIds: Set<String>,
    dailyMixes: List<DailyMixCardData>,
    isLoadingDailyMix: Boolean,
    recentSongs: List<SongTrack>,
    carousels: List<DiscoveryCarousel>,
    onPlayTrack: (SongTrack, List<SongTrack>) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleLike: (SongTrack) -> Unit,
    onOpenShareCard: (SongTrack) -> Unit,
    onOpenWrappedTab: () -> Unit,
    onRefreshDailyMixes: () -> Unit,
    onOpenTrackMenu: (SongTrack) -> Unit
) {
    val spotlightTrack = currentTrack
        ?: recentSongs.firstOrNull()
        ?: carousels.firstOrNull { it.songs.isNotEmpty() }?.songs?.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(bottom = 140.dp)
    ) {
        // 1. Dynamic Ambient Spotlight Hero Card
        item {
            SpotlightHeroCard(
                track = spotlightTrack,
                isCurrentPlayingTrack = currentTrack != null && spotlightTrack?.id == currentTrack.id,
                isPlaying = isPlaying,
                isLiked = spotlightTrack != null && likedSongIds.contains(spotlightTrack.id),
                onPlayOrToggle = {
                    if (spotlightTrack != null) {
                        if (currentTrack?.id == spotlightTrack.id) {
                            onTogglePlayPause()
                        } else {
                            val queue = carousels.firstOrNull()?.songs?.ifEmpty { listOf(spotlightTrack) }
                                ?: listOf(spotlightTrack)
                            onPlayTrack(spotlightTrack, queue)
                        }
                    }
                },
                onLike = { spotlightTrack?.let(onToggleLike) },
                onShareCard = { spotlightTrack?.let(onOpenShareCard) },
                onOpenWrapped = onOpenWrappedTab
            )
        }

        // 2. "Made For You" Daily Mix (MIX #1-#6)
        item {
            SectionHeaderWithAction(
                title = "Made For You · Daily Mix",
                subtitle = "Personalized mixes from your top artists & favorites",
                actionLabel = "Refresh Mix",
                onActionClick = onRefreshDailyMixes
            )
            if (isLoadingDailyMix && dailyMixes.isEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(4) {
                        PulsingSkeletonBox(
                            modifier = Modifier
                                .width(220.dp)
                                .height(168.dp),
                            shape = RoundedCornerShape(18.dp)
                        )
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(dailyMixes, key = { it.badge }) { mix ->
                        DailyMixCard(
                            mix = mix,
                            onPlayMix = {
                                if (mix.tracks.isNotEmpty()) {
                                    onPlayTrack(mix.tracks.first(), mix.tracks)
                                }
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        // 3. Recently Played horizontal row
        if (recentSongs.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recently Played",
                    subtitle = "Jump right back into your rotation"
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(recentSongs.take(15), key = { "recent_${it.id}" }) { song ->
                        CompactTrackCard(
                            track = song,
                            isCurrentTrack = currentTrack?.id == song.id,
                            isPlaying = isPlaying,
                            onClick = { onPlayTrack(song, recentSongs) },
                            onLongOrMoreClick = { onOpenTrackMenu(song) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
            }
        }

        // 4. 4 Curated Discovery Carousels
        items(carousels, key = { it.id }) { carousel ->
            SectionHeader(
                title = carousel.title,
                subtitle = carousel.subtitle
            )
            if (carousel.isLoading && carousel.songs.isEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(5) {
                        PulsingSkeletonBox(
                            modifier = Modifier
                                .width(152.dp)
                                .height(200.dp),
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(carousel.songs, key = { "${carousel.id}_${it.id}" }) { song ->
                        CompactTrackCard(
                            track = song,
                            isCurrentTrack = currentTrack?.id == song.id,
                            isPlaying = isPlaying,
                            onClick = { onPlayTrack(song, carousel.songs) },
                            onLongOrMoreClick = { onOpenTrackMenu(song) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
private fun SpotlightHeroCard(
    track: SongTrack?,
    isCurrentPlayingTrack: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    onPlayOrToggle: () -> Unit,
    onLike: () -> Unit,
    onShareCard: () -> Unit,
    onOpenWrapped: () -> Unit
) {
    val palette = computeAmbientPalette(
        trackId = track?.id ?: "pulsebeat",
        trackTitle = track?.title ?: "Spotlight"
    )
    val startColor by animateColorAsState(
        targetValue = palette.primaryColor,
        animationSpec = tween(700),
        label = "hero_ambient_start"
    )
    val midColor by animateColorAsState(
        targetValue = palette.secondaryColor,
        animationSpec = tween(700),
        label = "hero_ambient_mid"
    )

    val heroBrush = Brush.linearGradient(
        colors = listOf(startColor, midColor, PbElevatedCard)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(PbElevatedCard)
            .background(heroBrush)
            .border(1.dp, PbCardBorder, RoundedCornerShape(22.dp))
            .padding(18.dp)
            .testTag("home_spotlight_hero_card")
    ) {
        if (track == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulsingSkeletonBox(modifier = Modifier.size(96.dp), shape = RoundedCornerShape(16.dp))
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    PulsingSkeletonBox(modifier = Modifier.fillMaxWidth(0.7f).height(20.dp))
                    Spacer(modifier = Modifier.height(10.dp))
                    PulsingSkeletonBox(modifier = Modifier.fillMaxWidth(0.5f).height(16.dp))
                }
            }
        } else {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(PbEmeraldSubtle)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(PbEmerald)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCurrentPlayingTrack) "NOW PLAYING SPOTLIGHT" else "FEATURED SPOTLIGHT",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = PbEmerald
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(PbInteractiveSurface)
                            .springPressClickable { onOpenWrapped() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("hero_wrapped_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoGraph,
                            contentDescription = "Wrapped Stats",
                            tint = PbEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Wrapped",
                            style = MaterialTheme.typography.labelMedium,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArtworkWithFallback(
                        artworkUrl = track.artworkUrl,
                        contentDescription = track.title,
                        modifier = Modifier.size(94.dp),
                        shape = RoundedCornerShape(16.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = PbTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PbTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (track.album.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = track.album,
                                style = MaterialTheme.typography.bodySmall,
                                color = PbTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Primary Emerald Play/Pause Pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(PbEmerald)
                            .springPressClickable { onPlayOrToggle() }
                            .padding(horizontal = 20.dp, vertical = 11.dp)
                            .testTag("hero_play_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isCurrentPlayingTrack && isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play or Pause",
                            tint = PbTextOnEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCurrentPlayingTrack && isPlaying) "Pause" else "Play Now",
                            style = MaterialTheme.typography.labelLarge,
                            color = PbTextOnEmerald,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    // Like Button
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(PbInteractiveSurface)
                            .border(1.dp, PbCardBorder, CircleShape)
                            .springPressClickable { onLike() }
                            .testTag("hero_like_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Like Song",
                            tint = if (isLiked) PbEmerald else PbTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Share Card Button
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(PbInteractiveSurface)
                            .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                            .springPressClickable { onShareCard() }
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                            .testTag("hero_share_card_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share Card",
                            tint = PbEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Share Card",
                            style = MaterialTheme.typography.labelMedium,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyMixCard(
    mix: DailyMixCardData,
    onPlayMix: () -> Unit
) {
    val leadTrack = mix.tracks.firstOrNull()
    val cardBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF1DB954).copy(alpha = 0.22f),
            Color(0xFF0A361C).copy(alpha = 0.18f),
            PbElevatedCard
        )
    )
    Column(
        modifier = Modifier
            .width(232.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(PbElevatedCard)
            .background(cardBrush)
            .border(1.dp, PbEmerald.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
            .springPressClickable { onPlayMix() }
            .padding(14.dp)
            .testTag("daily_mix_card_${mix.index}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(PbEmerald)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = mix.badge,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = PbTextOnEmerald
                )
            }

            Text(
                text = "${mix.tracks.size} tracks",
                fontFamily = JetBrainsMono,
                fontSize = 11.sp,
                color = PbTextMuted
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtworkWithFallback(
                artworkUrl = leadTrack?.artworkUrl.orEmpty(),
                contentDescription = mix.title,
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mix.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = mix.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = mix.tracks.take(2).joinToString(" · ") { it.title },
                style = MaterialTheme.typography.bodySmall,
                color = PbTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(PbEmerald),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play Mix",
                    tint = PbTextOnEmerald,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactTrackCard(
    track: SongTrack,
    isCurrentTrack: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongOrMoreClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(PbElevatedCard)
            .border(
                width = 1.dp,
                color = if (isCurrentTrack) PbEmerald.copy(alpha = 0.6f) else PbCardBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .springPressClickable { onClick() }
            .padding(10.dp)
    ) {
        Box {
            ArtworkWithFallback(
                artworkUrl = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.size(132.dp),
                shape = RoundedCornerShape(10.dp)
            )
            if (isCurrentTrack) {
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.75f))
                        .align(Alignment.BottomEnd),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerBars(isPlaying = isPlaying)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (isCurrentTrack) PbEmerald else PbTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = PbTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (track.durationSec > 0) {
                Text(
                    text = formatDurationMmSs(track.durationSec),
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = PbTextDim
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = PbTextPrimary,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = PbTextMuted
        )
    }
}

@Composable
private fun SectionHeaderWithAction(
    title: String,
    subtitle: String,
    actionLabel: String,
    onActionClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = PbTextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = PbTextMuted
            )
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(PbInteractiveSurface)
                .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                .clickable { onActionClick() }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("refresh_daily_mix_button"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = actionLabel,
                tint = PbEmerald,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = PbTextPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
