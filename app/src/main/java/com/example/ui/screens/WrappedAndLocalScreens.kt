package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.ListeningStatsEntity
import com.example.model.SongTrack
import com.example.ui.components.ArtworkWithFallback
import com.example.ui.components.DivyanshverseMinimalBadge
import com.example.ui.components.FallbackIconType
import com.example.ui.components.SongRowItem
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

@Composable
fun WrappedScreen(
    activeUserCode: String,
    activeUserName: String,
    stats: List<ListeningStatsEntity>,
    isMasterAdmin: Boolean = false,
    onOpenMasterAdminConsole: () -> Unit = {},
    onPlayStatSong: (ListeningStatsEntity) -> Unit
) {
    val totalSeconds = remember(stats) { stats.sumOf { it.listenedSeconds } }
    val totalMinutes = totalSeconds / 60
    val totalSessions = stats.size

    val windowCounts = remember(stats) {
        val map = mutableMapOf(
            "MORNING" to 0,
            "AFTERNOON" to 0,
            "EVENING" to 0,
            "LATE_NIGHT" to 0
        )
        stats.forEach { s ->
            map[s.timeWindow] = (map[s.timeWindow] ?: 0) + 1
        }
        map
    }

    val mostActiveWindowLabel = remember(windowCounts, totalSessions) {
        if (totalSessions == 0) "Start Listening"
        else {
            when (windowCounts.maxByOrNull { it.value }?.key) {
                "MORNING" -> "Morning (6–12)"
                "AFTERNOON" -> "Afternoon (12–6)"
                "EVENING" -> "Evening (6–11)"
                else -> "Late Night (11–6)"
            }
        }
    }

    val topArtists = remember(stats) {
        stats.groupBy { it.artistName.split(",").firstOrNull()?.trim().orEmpty().ifBlank { it.artistName } }
            .map { (artist, entries) ->
                Triple(artist, entries.size, entries.sumOf { it.listenedSeconds })
            }
            .sortedByDescending { it.third }
            .take(5)
    }

    val topSongs = remember(stats) {
        stats.groupBy { it.songId }
            .map { (_, entries) ->
                val latest = entries.first()
                Triple(latest, entries.size, entries.sumOf { it.listenedSeconds })
            }
            .sortedByDescending { it.second }
            .take(5)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wrapped_screen_list"),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 150.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (isMasterAdmin) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PbEmerald)
                        .springPressClickable { onOpenMasterAdminConsole() }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("wrapped_open_master_admin_banner"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = "Master Admin Console",
                            tint = PbTextOnEmerald,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Open Master Admin Console",
                                style = MaterialTheme.typography.titleMedium,
                                color = PbTextOnEmerald,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "View all users' playlists, global analytics & feedback inbox",
                                style = MaterialTheme.typography.bodySmall,
                                color = PbTextOnEmerald.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Text(
                        text = "OPEN",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = PbTextOnEmerald
                    )
                }
            }
        }

        // Header Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF1DB954).copy(alpha = 0.34f),
                                Color(0xFF10582E).copy(alpha = 0.14f),
                                PbElevatedCard
                            )
                        )
                    )
                    .border(1.dp, PbEmerald.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PbEmerald)
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "AURALIS WRAPPED · $activeUserCode",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = PbTextOnEmerald
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "$activeUserName's Personal Audio Stats",
                        style = MaterialTheme.typography.headlineMedium,
                        color = PbTextPrimary
                    )
                    Text(
                        text = "Tracks genuine continuous listening (≥30s per track, ignoring forward seeks)",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextSecondary
                    )
                }
            }
        }

        // 3 Clean KPI Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WrappedKpiCard(
                        label = "LISTENING TIME",
                        primaryValue = if (totalMinutes > 0) "${totalMinutes}m" else "${totalSeconds}s",
                        subtitle = "$totalSessions verified sessions",
                        icon = Icons.Default.AccessTime,
                        modifier = Modifier.weight(1f)
                    )
                    WrappedKpiCard(
                        label = "PEAK RHYTHM",
                        primaryValue = mostActiveWindowLabel,
                        subtitle = "Most active time of day",
                        icon = Icons.Default.AutoGraph,
                        modifier = Modifier.weight(1f)
                    )
                }
                WrappedKpiCard(
                    label = "#1 TOP ARTIST",
                    primaryValue = topArtists.firstOrNull()?.first ?: "No plays recorded yet",
                    subtitle = topArtists.firstOrNull()?.let { "${it.second} plays · ${it.third / 60}m listened" }
                        ?: "Listen to any song for 30s to unlock your #1 artist",
                    icon = Icons.Default.Star,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Listening Rhythm 4-window progress breakdown
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(PbElevatedCard)
                    .border(1.dp, PbCardBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "Listening Rhythm",
                    style = MaterialTheme.typography.titleMedium,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "4-window daily distribution",
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextMuted
                )
                Spacer(modifier = Modifier.height(14.dp))

                val windows = listOf(
                    "Morning 6–12" to (windowCounts["MORNING"] ?: 0),
                    "Afternoon 12–6" to (windowCounts["AFTERNOON"] ?: 0),
                    "Evening 6–11" to (windowCounts["EVENING"] ?: 0),
                    "Late Night 11–6" to (windowCounts["LATE_NIGHT"] ?: 0)
                )
                val maxVal = windows.maxOf { it.second }.coerceAtLeast(1)
                windows.forEach { (label, count) ->
                    val fraction = if (totalSessions == 0) 0f else (count.toFloat() / maxVal.toFloat()).coerceIn(0.04f, 1f)
                    Column(modifier = Modifier.padding(bottom = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = label, style = MaterialTheme.typography.bodySmall, color = PbTextSecondary)
                            Text(
                                text = "$count plays",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = PbEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(PbInteractiveSurface)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(50))
                                    .background(PbEmerald)
                            )
                        }
                    }
                }
            }
        }

        // Top 5 Songs (Tap to play)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(PbElevatedCard)
                    .border(1.dp, PbCardBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "Top 5 Songs",
                    style = MaterialTheme.typography.titleMedium,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Tap any song to play immediately",
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextMuted
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (topSongs.isEmpty()) {
                    Text(
                        text = "Your Top 5 Songs will appear here once you listen to tracks for at least 30 seconds.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextDim,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    topSongs.forEachIndexed { idx, (entity, plays, secs) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPlayStatSong(entity) }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                fontFamily = JetBrainsMono,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = PbEmerald,
                                modifier = Modifier.width(30.dp)
                            )
                            ArtworkWithFallback(
                                artworkUrl = entity.artworkUrl,
                                contentDescription = entity.songTitle,
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(8.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entity.songTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PbTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entity.artistName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PbTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "$plays plays · ${secs / 60}m",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = PbTextMuted
                            )
                        }
                    }
                }
            }
        }

        // Top 5 Artists
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(PbElevatedCard)
                    .border(1.dp, PbCardBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "Top 5 Artists",
                    style = MaterialTheme.typography.titleMedium,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (topArtists.isEmpty()) {
                    Text(
                        text = "Your most-played artists will rank here automatically as you listen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextDim,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    topArtists.forEachIndexed { idx, (artist, plays, secs) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(PbEmeraldSubtle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = PbEmerald
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = artist,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PbTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "$plays sessions · ${secs / 60}m",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = PbTextSecondary
                            )
                        }
                    }
                }
            }
        }

        item {
            DivyanshverseMinimalBadge()
        }
    }
}

@Composable
private fun WrappedKpiCard(
    label: String,
    primaryValue: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(PbElevatedCard)
            .border(1.dp, PbCardBorder, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PbEmerald,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontFamily = JetBrainsMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = PbTextMuted
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = primaryValue,
            style = MaterialTheme.typography.titleLarge,
            color = PbTextPrimary,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = PbTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LocalAudioScreen(
    localTracks: List<SongTrack>,
    isScanning: Boolean,
    currentTrack: SongTrack?,
    isPlaying: Boolean,
    likedSongIds: Set<String>,
    onRequestScan: () -> Unit,
    onPlayTrack: (SongTrack, List<SongTrack>) -> Unit,
    onToggleLike: (SongTrack) -> Unit,
    onOpenTrackMenu: (SongTrack) -> Unit
) {
    val context = LocalContext.current
    val requiredPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, requiredPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            onRequestScan()
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            onRequestScan()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("local_audio_screen")
    ) {
        // Header banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(PbElevatedCard)
                .border(1.dp, PbCardBorder, RoundedCornerShape(20.dp))
                .padding(18.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PbEmeraldSubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                tint = PbEmerald
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "On-Device Audio",
                                style = MaterialTheme.typography.titleLarge,
                                color = PbTextPrimary,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "MP3 · M4A · FLAC · WAV · OGG · AAC",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = PbTextMuted
                            )
                        }
                    }

                    if (hasPermission) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PbInteractiveSurface)
                                .clickable { onRequestScan() }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("rescan_local_audio_button")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Refresh, contentDescription = "Rescan", tint = PbEmerald, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Rescan", style = MaterialTheme.typography.labelMedium, color = PbTextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (hasPermission && localTracks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(PbEmerald)
                            .springPressClickable { onPlayTrack(localTracks.first(), localTracks) }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = PbTextOnEmerald)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Play All ${localTracks.size} Local Tracks",
                            style = MaterialTheme.typography.labelLarge,
                            color = PbTextOnEmerald,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        if (!hasPermission) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Play Your Device Music Offline",
                    style = MaterialTheme.typography.titleLarge,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Grant audio permission so Auralis can scan MP3, FLAC, M4A, and WAV files stored on your phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PbTextSecondary
                )
                Spacer(modifier = Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PbEmerald)
                        .springPressClickable { permissionLauncher.launch(requiredPermission) }
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                        .testTag("grant_audio_permission_button")
                ) {
                    Text(
                        text = "Scan Device Audio",
                        style = MaterialTheme.typography.labelLarge,
                        color = PbTextOnEmerald,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        } else if (isScanning) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = PbEmerald)
            }
        } else if (localTracks.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "No Audio Files Found on Device",
                    style = MaterialTheme.typography.titleMedium,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Add MP3, M4A, FLAC, WAV, OGG, or AAC files to your device's Music folder and tap Rescan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 150.dp)
            ) {
                itemsIndexed(localTracks, key = { _, s -> s.id }) { idx, song ->
                    SongRowItem(
                        track = song,
                        isCurrentTrack = currentTrack?.id == song.id,
                        isPlaying = isPlaying,
                        isLiked = likedSongIds.contains(song.id),
                        isDownloaded = true,
                        indexNumber = idx + 1,
                        onTrackClick = { onPlayTrack(song, localTracks) },
                        onLikeClick = { onToggleLike(song) },
                        onMoreClick = { onOpenTrackMenu(song) }
                    )
                }
            }
        }
    }
}
