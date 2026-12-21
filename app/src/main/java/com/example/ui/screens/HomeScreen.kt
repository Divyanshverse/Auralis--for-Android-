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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ArtistRadioData
import com.example.model.DailyMixCardData
import com.example.model.DiscoverWeeklyData
import com.example.model.DiscoveryLanguage
import com.example.model.DiscoveryMood
import com.example.model.PlaylistSummary
import com.example.model.SongTrack
import com.example.model.TimeOfDayMixData
import com.example.model.TimeOfDaySlot
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ArtworkWithFallback
import com.example.ui.components.DivyanshverseMinimalBadge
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
    selectedLanguages: Set<String>,
    selectedMoods: Set<String>,
    dailyMixes: List<DailyMixCardData>,
    isLoadingDailyMix: Boolean,
    timeOfDayMixes: List<TimeOfDayMixData>,
    discoverWeekly: DiscoverWeeklyData?,
    isLoadingDiscoverWeekly: Boolean,
    curatedPlaylists: List<PlaylistSummary>,
    artistRadios: List<ArtistRadioData>,
    recentSongs: List<SongTrack>,
    carousels: List<DiscoveryCarousel>,
    onToggleLanguageChip: (DiscoveryLanguage) -> Unit,
    onToggleMoodChip: (DiscoveryMood) -> Unit,
    onOpenTastePicker: () -> Unit,
    onPlayTrack: (SongTrack, List<SongTrack>) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleLike: (SongTrack) -> Unit,
    onOpenShareCard: (SongTrack) -> Unit,
    onOpenWrappedTab: () -> Unit,
    onRefreshDailyMixes: () -> Unit,
    onSpinFreshAll: () -> Unit,
    onOpenRemotePlaylist: (PlaylistSummary) -> Unit,
    onPlayArtistRadio: (ArtistRadioData) -> Unit,
    onOpenTrackMenu: (SongTrack) -> Unit
) {
    val spotlightTrack = currentTrack
        ?: recentSongs.firstOrNull()
        ?: discoverWeekly?.tracks?.firstOrNull()
        ?: carousels.firstOrNull { it.songs.isNotEmpty() }?.songs?.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(bottom = 140.dp)
    ) {
        // 1. Dynamic Ambient Spotlight Hero Card
        item(key = "hero") {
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
                            val queue = carousels.firstOrNull { it.songs.isNotEmpty() }?.songs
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

        // 2. Quick Taste Steering Strip (Languages + Moods + Customize)
        item(key = "taste_strip") {
            QuickTasteChipsStrip(
                selectedLanguages = selectedLanguages,
                selectedMoods = selectedMoods,
                onToggleLanguage = onToggleLanguageChip,
                onToggleMood = onToggleMoodChip,
                onOpenCustomize = onOpenTastePicker
            )
            Spacer(modifier = Modifier.height(14.dp))
        }

        // 3. Time-of-Day Dynamic Mixes
        item(key = "time_of_day") {
            SectionHeaderWithAction(
                title = "Right Now For Your Day",
                subtitle = "Mixes shifting with your clock & language taste",
                actionLabel = "Spin Fresh",
                onActionClick = onSpinFreshAll,
                actionTestTag = "spin_fresh_all_button"
            )
            if (timeOfDayMixes.isEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(3) {
                        PulsingSkeletonBox(
                            modifier = Modifier
                                .width(204.dp)
                                .height(136.dp),
                            shape = RoundedCornerShape(18.dp)
                        )
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(timeOfDayMixes, key = { "tod_${it.slot.key}" }) { mix ->
                        TimeOfDayMixCard(
                            mix = mix,
                            onPlay = {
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

        // 4. Discover Weekly · Hidden Gems Spotlight Card
        item(key = "discover_weekly") {
            DiscoverWeeklySpotlightCard(
                deck = discoverWeekly,
                isLoading = isLoadingDiscoverWeekly && discoverWeekly == null,
                onPlayCuts = {
                    discoverWeekly?.tracks?.takeIf { it.isNotEmpty() }?.let { tracks ->
                        onPlayTrack(tracks.first(), tracks)
                    }
                },
                onSpinFresh = onSpinFreshAll
            )
            Spacer(modifier = Modifier.height(22.dp))
        }

        // 5. Made For You · Multi-Artist Blends & Daily Mixes
        item(key = "daily_mixes") {
            SectionHeaderWithAction(
                title = "Made For You · Blends & Mixes",
                subtitle = "Multi-artist blends that rotate daily & skip recent plays",
                actionLabel = "Refresh Mix",
                onActionClick = onRefreshDailyMixes,
                actionTestTag = "refresh_daily_mix_button"
            )
            if (isLoadingDailyMix && dailyMixes.isEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(4) {
                        PulsingSkeletonBox(
                            modifier = Modifier
                                .width(236.dp)
                                .height(172.dp),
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

        // 6. Recently Played horizontal row
        if (recentSongs.isNotEmpty()) {
            item(key = "recently_played") {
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

        // 7. Curated Remote Playlists For Your Taste
        if (curatedPlaylists.isNotEmpty()) {
            item(key = "curated_playlists") {
                SectionHeader(
                    title = "Curated Playlists For You",
                    subtitle = "Live community & editorial decks · Tap to explore 100+ tracks"
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(curatedPlaylists, key = { "pl_${it.id}" }) { pl ->
                        CuratedPlaylistCard(
                            playlist = pl,
                            onClick = { onOpenRemotePlaylist(pl) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
            }
        }

        // 8. Artist Radios (Instant Blended Radio Stations)
        if (artistRadios.isNotEmpty()) {
            item(key = "artist_radios") {
                SectionHeader(
                    title = "Artist Radios",
                    subtitle = "Endless blended stations inspired by artists you vibe with"
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(artistRadios, key = { "radio_${it.artistName}" }) { radio ->
                        ArtistRadioTile(
                            radio = radio,
                            onClick = { onPlayArtistRadio(radio) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
            }
        }

        // 9. Daily-Rotated Mood & Activity Discovery Shelves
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

        // 10. Minimal Divyanshverse Creator Signature Badge
        item(key = "creator_badge") {
            DivyanshverseMinimalBadge(
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun QuickTasteChipsStrip(
    selectedLanguages: Set<String>,
    selectedMoods: Set<String>,
    onToggleLanguage: (DiscoveryLanguage) -> Unit,
    onToggleMood: (DiscoveryMood) -> Unit,
    onOpenCustomize: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "customize_taste_chip") {
                val activeCount = selectedLanguages.size + selectedMoods.size
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(if (activeCount > 0) PbEmeraldSubtle else PbInteractiveSurface)
                        .border(
                            1.dp,
                            if (activeCount > 0) PbEmerald.copy(alpha = 0.6f) else PbCardBorder,
                            RoundedCornerShape(50)
                        )
                        .springPressClickable { onOpenCustomize() }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                        .testTag("home_customize_taste_chip"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Customize Taste",
                        tint = PbEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (activeCount > 0) "Taste ($activeCount)" else "Taste",
                        style = MaterialTheme.typography.labelMedium,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            items(DiscoveryLanguage.entries, key = { "lang_${it.key}" }) { lang ->
                QuickTastePill(
                    label = lang.label,
                    selected = lang.key in selectedLanguages,
                    onClick = { onToggleLanguage(lang) },
                    testTag = "quick_lang_chip_${lang.key}"
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(DiscoveryMood.entries, key = { "mood_${it.key}" }) { mood ->
                QuickTastePill(
                    label = mood.label,
                    selected = mood.key in selectedMoods,
                    onClick = { onToggleMood(mood) },
                    testTag = "quick_mood_chip_${mood.key}"
                )
            }
        }
    }
}

@Composable
private fun QuickTastePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bg by animateColorAsState(
        targetValue = if (selected) PbEmerald else PbElevatedCard,
        animationSpec = tween(220),
        label = "quick_pill_bg"
    )
    val border by animateColorAsState(
        targetValue = if (selected) PbEmerald else PbCardBorder,
        animationSpec = tween(220),
        label = "quick_pill_border"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) PbTextOnEmerald else PbTextSecondary,
        animationSpec = tween(220),
        label = "quick_pill_fg"
    )
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .springPressClickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
        )
    }
}

@Composable
private fun TimeOfDayMixCard(
    mix: TimeOfDayMixData,
    onPlay: () -> Unit
) {
    val leadTrack = mix.tracks.firstOrNull()
    val (accent, icon) = when (mix.slot) {
        TimeOfDaySlot.MORNING -> Color(0xFFF59E0B) to Icons.Default.WbSunny
        TimeOfDaySlot.AFTERNOON -> Color(0xFF10B981) to Icons.Default.WbSunny
        TimeOfDaySlot.EVENING -> Color(0xFFF97316) to Icons.Default.WbTwilight
        TimeOfDaySlot.LATE_NIGHT -> Color(0xFF8B5CF6) to Icons.Default.NightsStay
    }

    val brush = Brush.linearGradient(
        colors = listOf(
            accent.copy(alpha = if (mix.isCurrentNow) 0.30f else 0.16f),
            PbElevatedCard
        )
    )

    Column(
        modifier = Modifier
            .width(214.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(PbElevatedCard)
            .background(brush)
            .border(
                width = if (mix.isCurrentNow) 1.5.dp else 1.dp,
                color = if (mix.isCurrentNow) accent.copy(alpha = 0.7f) else PbCardBorder,
                shape = RoundedCornerShape(18.dp)
            )
            .springPressClickable { onPlay() }
            .padding(14.dp)
            .testTag("tod_mix_card_${mix.slot.key}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.22f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (mix.isCurrentNow) "RIGHT NOW" else mix.slot.badge,
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
            }
            Text(
                text = "${mix.tracks.size}",
                fontFamily = JetBrainsMono,
                fontSize = 11.sp,
                color = PbTextMuted
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtworkWithFallback(
                artworkUrl = leadTrack?.artworkUrl.orEmpty(),
                contentDescription = mix.slot.title,
                modifier = Modifier.size(50.dp),
                shape = RoundedCornerShape(11.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mix.slot.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = mix.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DiscoverWeeklySpotlightCard(
    deck: DiscoverWeeklyData?,
    isLoading: Boolean,
    onPlayCuts: () -> Unit,
    onSpinFresh: () -> Unit
) {
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF4C1D95).copy(alpha = 0.55f),
            Color(0xFF065F46).copy(alpha = 0.45f),
            PbElevatedCard
        )
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(PbElevatedCard)
            .background(brush)
            .border(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.35f), RoundedCornerShape(22.dp))
            .padding(18.dp)
            .testTag("discover_weekly_card")
    ) {
        if (isLoading || deck == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulsingSkeletonBox(modifier = Modifier.size(72.dp), shape = RoundedCornerShape(14.dp))
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    PulsingSkeletonBox(modifier = Modifier.fillMaxWidth(0.65f).height(18.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    PulsingSkeletonBox(modifier = Modifier.fillMaxWidth(0.9f).height(14.dp))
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
                            .background(Color(0xFF8B5CF6).copy(alpha = 0.25f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFFC4B5FD),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "HIDDEN GEMS · ${deck.rotationLabel.uppercase()}",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE9D5FF)
                        )
                    }
                    Text(
                        text = "${deck.tracks.size} fresh",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = PbEmerald
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Stacked dual cover art preview
                    Box(modifier = Modifier.width(86.dp).height(68.dp)) {
                        val secondArt = deck.tracks.getOrNull(1)?.artworkUrl.orEmpty()
                        if (secondArt.isNotBlank()) {
                            ArtworkWithFallback(
                                artworkUrl = secondArt,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(56.dp)
                                    .align(Alignment.BottomEnd)
                                    .border(1.dp, Color.Black.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        ArtworkWithFallback(
                            artworkUrl = deck.tracks.firstOrNull()?.artworkUrl.orEmpty(),
                            contentDescription = deck.title,
                            modifier = Modifier
                                .size(62.dp)
                                .align(Alignment.TopStart)
                                .border(1.5.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = deck.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = deck.seedSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = PbTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(PbEmerald)
                            .springPressClickable { onPlayCuts() }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("discover_weekly_play_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play Discover Weekly",
                            tint = PbTextOnEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Play Fresh Cuts",
                            style = MaterialTheme.typography.labelLarge,
                            color = PbTextOnEmerald,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(PbInteractiveSurface)
                            .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                            .springPressClickable { onSpinFresh() }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("discover_weekly_spin_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Spin Fresh",
                            tint = Color(0xFFC4B5FD),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Spin New",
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
private fun CuratedPlaylistCard(
    playlist: PlaylistSummary,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(PbElevatedCard)
            .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
            .springPressClickable { onClick() }
            .padding(10.dp)
            .testTag("curated_playlist_card_${playlist.id}")
    ) {
        Box {
            ArtworkWithFallback(
                artworkUrl = playlist.artworkUrl,
                contentDescription = playlist.title,
                modifier = Modifier.size(136.dp),
                shape = RoundedCornerShape(12.dp)
            )
            Box(
                modifier = Modifier
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .align(Alignment.TopStart)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.QueueMusic,
                        contentDescription = null,
                        tint = PbEmerald,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (playlist.songCount > 0) "${playlist.songCount}" else "LIST",
                        fontFamily = JetBrainsMono,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = PbTextPrimary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = playlist.title,
            style = MaterialTheme.typography.titleSmall,
            color = PbTextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = playlist.subtitle.ifBlank { "Curated playlist" },
            style = MaterialTheme.typography.bodySmall,
            color = PbTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ArtistRadioTile(
    radio: ArtistRadioData,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(120.dp)
            .springPressClickable { onClick() }
            .testTag("artist_radio_tile_${radio.artistName.lowercase().replace(" ", "_")}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(108.dp)) {
            ArtworkWithFallback(
                artworkUrl = radio.artworkUrl,
                contentDescription = "${radio.artistName} Radio",
                modifier = Modifier
                    .fillMaxSize()
                    .border(2.dp, PbEmerald.copy(alpha = 0.45f), CircleShape),
                shape = CircleShape
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(PbEmerald)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Radio,
                        contentDescription = null,
                        tint = PbTextOnEmerald,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "RADIO",
                        fontFamily = JetBrainsMono,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = PbTextOnEmerald
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = radio.artistName,
            style = MaterialTheme.typography.titleSmall,
            color = PbTextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = radio.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = PbTextMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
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
                            .minimumInteractiveComponentSize()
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
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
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

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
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

                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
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
    val accentColor = if (mix.isBlend) Color(0xFF06B6D4) else PbEmerald
    val cardBrush = Brush.linearGradient(
        colors = listOf(
            accentColor.copy(alpha = 0.22f),
            Color(0xFF0A361C).copy(alpha = 0.16f),
            PbElevatedCard
        )
    )
    Column(
        modifier = Modifier
            .width(240.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(PbElevatedCard)
            .background(cardBrush)
            .border(1.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(18.dp))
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
                    .background(accentColor)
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
            if (mix.isBlend && mix.secondaryArtworkUrl.isNotBlank()) {
                Box(modifier = Modifier.width(70.dp).height(56.dp)) {
                    ArtworkWithFallback(
                        artworkUrl = mix.secondaryArtworkUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(44.dp)
                            .align(Alignment.BottomEnd)
                            .border(1.dp, Color.Black.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                        shape = RoundedCornerShape(10.dp)
                    )
                    ArtworkWithFallback(
                        artworkUrl = leadTrack?.artworkUrl.orEmpty(),
                        contentDescription = mix.title,
                        modifier = Modifier
                            .size(50.dp)
                            .align(Alignment.TopStart)
                            .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            } else {
                ArtworkWithFallback(
                    artworkUrl = leadTrack?.artworkUrl.orEmpty(),
                    contentDescription = mix.title,
                    modifier = Modifier.size(56.dp),
                    shape = RoundedCornerShape(12.dp)
                )
            }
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
                    .background(accentColor),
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
    onActionClick: () -> Unit,
    actionTestTag: String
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
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .background(PbInteractiveSurface)
                .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                .clickable { onActionClick() }
                .padding(horizontal = 12.dp, vertical = 7.dp)
                .testTag(actionTestTag),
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
