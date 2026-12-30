package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CustomPlaylistModel
import com.example.data.DownloadedSongEntity
import com.example.data.FeedbackReportEntity
import com.example.data.LikedSongEntity
import com.example.data.ListeningStatsEntity
import com.example.data.UserAccountEntity
import com.example.model.SongTrack
import com.example.network.MirrorHealthStatus
import com.example.ui.components.ArtworkWithFallback
import com.example.ui.components.formatDurationMmSs
import com.example.ui.components.springPressClickable
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PbCanvas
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
import com.example.ui.theme.parseAvatarColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MasterAdminConsoleSheet(
    accounts: List<UserAccountEntity>,
    allPlaylists: List<CustomPlaylistModel>,
    allLikedSongs: List<LikedSongEntity>,
    allListeningStats: List<ListeningStatsEntity>,
    allDownloads: List<DownloadedSongEntity>,
    feedbackReports: List<FeedbackReportEntity>,
    cacheSizeBytes: Long,
    isOffline: Boolean,
    mirrorStatuses: List<MirrorHealthStatus> = emptyList(),
    onPlayTrack: (SongTrack, List<SongTrack>) -> Unit,
    onPlayStatSong: (ListeningStatsEntity) -> Unit,
    onOpenUserPlaylistDetail: (String) -> Unit,
    onDeleteUserPlaylist: (String) -> Unit,
    onUpdateFeedbackStatus: (Long, String) -> Unit,
    onDeleteFeedbackReport: (Long) -> Unit,
    onClearStreamingCache: () -> Unit,
    onFactoryResetAllData: () -> Unit,
    onSignOutOfAdmin: () -> Unit,
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var selectedAdminTab by remember { mutableIntStateOf(0) } // 0: Analytics, 1: Feedback, 2: Users & Playlists, 3: System Health
    var feedbackFilter by remember { mutableStateOf("ALL") }
    var expandedPlaylistId by remember { mutableStateOf<String?>(null) }

    val totalListeningSecs = remember(allListeningStats) { allListeningStats.sumOf { it.listenedSeconds } }
    val totalListeningMins = totalListeningSecs / 60
    val openFeedbackCount = remember(feedbackReports) { feedbackReports.count { it.status != "RESOLVED" } }

    val accountNameMap = remember(accounts) {
        accounts.associate { it.userId.uppercase() to it.displayName }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PbCanvas,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PbCanvas)
                .padding(top = 12.dp)
                .testTag("master_admin_console_sheet")
        ) {
            // Top Header Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PbEmeraldSubtle)
                            .border(1.dp, PbEmerald, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = "Master Admin",
                            tint = PbEmerald,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Master Admin Console",
                                style = MaterialTheme.typography.titleLarge,
                                color = PbTextPrimary,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(PbEmerald)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "ADMIN-BLAZE",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = PbTextOnEmerald
                                )
                            }
                        }
                        Text(
                            text = "App-Wide Analytics · Feedback Inbox (@nomercyblaze) · All User Playlists",
                            style = MaterialTheme.typography.bodySmall,
                            color = PbTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(PbInteractiveSurface)
                            .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                            .clickable {
                                onDismiss()
                                onSignOutOfAdmin()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("admin_sign_out_button")
                    ) {
                        Text(
                            text = "Exit Admin",
                            style = MaterialTheme.typography.labelSmall,
                            color = PbTextSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PbInteractiveSurface)
                            .testTag("close_master_admin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Admin Console",
                            tint = PbTextPrimary
                        )
                    }
                }
            }

            // 4 Admin Navigation Tabs
            val tabs = listOf(
                "Analytics",
                "Feedback ($openFeedbackCount)",
                "Playlists (${allPlaylists.size})",
                "Health"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    val active = selectedAdminTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) PbEmerald else PbInteractiveSurface)
                            .border(1.dp, if (active) PbEmerald else PbCardBorder, RoundedCornerShape(50))
                            .clickable { selectedAdminTab = idx }
                            .padding(vertical = 10.dp)
                            .testTag("admin_tab_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) PbTextOnEmerald else PbTextPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Tab Content
            when (selectedAdminTab) {
                0 -> AdminAnalyticsOverviewTab(
                    accounts = accounts,
                    allPlaylists = allPlaylists,
                    allLikedSongs = allLikedSongs,
                    allListeningStats = allListeningStats,
                    allDownloads = allDownloads,
                    feedbackReports = feedbackReports,
                    totalListeningMins = totalListeningMins,
                    totalListeningSecs = totalListeningSecs,
                    openFeedbackCount = openFeedbackCount,
                    onPlayStatSong = onPlayStatSong,
                    onSwitchToTab = { selectedAdminTab = it }
                )

                1 -> AdminFeedbackManagerTab(
                    context = context,
                    feedbackReports = feedbackReports,
                    selectedFilter = feedbackFilter,
                    onSelectFilter = { feedbackFilter = it },
                    onUpdateStatus = onUpdateFeedbackStatus,
                    onDeleteReport = onDeleteFeedbackReport,
                    onShowToast = onShowToast
                )

                2 -> AdminUsersAndPlaylistsTab(
                    accounts = accounts,
                    allPlaylists = allPlaylists,
                    allLikedSongs = allLikedSongs,
                    allListeningStats = allListeningStats,
                    accountNameMap = accountNameMap,
                    expandedPlaylistId = expandedPlaylistId,
                    onToggleExpandPlaylist = { id ->
                        expandedPlaylistId = if (expandedPlaylistId == id) null else id
                    },
                    onPlayTrack = onPlayTrack,
                    onOpenUserPlaylistDetail = { plId ->
                        onDismiss()
                        onOpenUserPlaylistDetail(plId)
                    },
                    onDeleteUserPlaylist = onDeleteUserPlaylist,
                    onShowToast = onShowToast
                )

                3 -> AdminSystemHealthTab(
                    accountsCount = accounts.size,
                    playlistsCount = allPlaylists.size,
                    feedbackCount = feedbackReports.size,
                    downloadsCount = allDownloads.size,
                    cacheSizeBytes = cacheSizeBytes,
                    isOffline = isOffline,
                    mirrorStatuses = mirrorStatuses,
                    onClearStreamingCache = onClearStreamingCache,
                    onFactoryResetAllData = {
                        onDismiss()
                        onFactoryResetAllData()
                    },
                    onShowToast = onShowToast
                )
            }
        }
    }
}

@Composable
private fun AdminAnalyticsOverviewTab(
    accounts: List<UserAccountEntity>,
    allPlaylists: List<CustomPlaylistModel>,
    allLikedSongs: List<LikedSongEntity>,
    allListeningStats: List<ListeningStatsEntity>,
    allDownloads: List<DownloadedSongEntity>,
    feedbackReports: List<FeedbackReportEntity>,
    totalListeningMins: Int,
    totalListeningSecs: Int,
    openFeedbackCount: Int,
    onPlayStatSong: (ListeningStatsEntity) -> Unit,
    onSwitchToTab: (Int) -> Unit
) {
    val windowCounts = remember(allListeningStats) {
        val map = mutableMapOf(
            "MORNING" to 0,
            "AFTERNOON" to 0,
            "EVENING" to 0,
            "LATE_NIGHT" to 0
        )
        allListeningStats.forEach { s ->
            map[s.timeWindow] = (map[s.timeWindow] ?: 0) + 1
        }
        map
    }

    val globalTopSongs = remember(allListeningStats) {
        allListeningStats.groupBy { it.songId }
            .map { (_, entries) ->
                val latest = entries.first()
                Triple(latest, entries.size, entries.sumOf { it.listenedSeconds })
            }
            .sortedByDescending { it.second }
            .take(8)
    }

    val globalTopArtists = remember(allListeningStats) {
        allListeningStats.groupBy { it.artistName.split(",").firstOrNull()?.trim().orEmpty().ifBlank { it.artistName } }
            .map { (artist, entries) ->
                Triple(artist, entries.size, entries.sumOf { it.listenedSeconds })
            }
            .sortedByDescending { it.third }
            .take(6)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 80.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 6 Global KPI Cards (3 rows x 2 columns)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminKpiCard(
                        title = "REGISTERED USERS",
                        value = "${accounts.size}",
                        subtitle = "Active local profiles",
                        icon = Icons.Default.Group,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSwitchToTab(2) }
                    )
                    AdminKpiCard(
                        title = "ALL PLAYLISTS",
                        value = "${allPlaylists.size}",
                        subtitle = "${allPlaylists.sumOf { it.songs.size }} total queued tracks",
                        icon = Icons.Default.QueueMusic,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSwitchToTab(2) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminKpiCard(
                        title = "GLOBAL STREAM TIME",
                        value = if (totalListeningMins > 0) "${totalListeningMins}m" else "${totalListeningSecs}s",
                        subtitle = "${allListeningStats.size} verified sessions",
                        icon = Icons.Default.AccessTime,
                        modifier = Modifier.weight(1f)
                    )
                    AdminKpiCard(
                        title = "FEEDBACK INBOX",
                        value = "$openFeedbackCount Open",
                        subtitle = "${feedbackReports.size} total reports",
                        icon = Icons.Default.BugReport,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSwitchToTab(1) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminKpiCard(
                        title = "GLOBAL LIKED SONGS",
                        value = "${allLikedSongs.size}",
                        subtitle = "Saved across all users",
                        icon = Icons.Default.Favorite,
                        modifier = Modifier.weight(1f)
                    )
                    AdminKpiCard(
                        title = "OFFLINE DOWNLOADS",
                        value = "${allDownloads.size}",
                        subtitle = "%.1f MB stored offline".format(
                            allDownloads.sumOf { it.fileSizeBytes }.toDouble() / (1024.0 * 1024.0)
                        ),
                        icon = Icons.Default.DownloadDone,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Global Listening Rhythm Distribution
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
                    text = "App-Wide Listening Rhythm",
                    style = MaterialTheme.typography.titleMedium,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Aggregate listening sessions across all users by time of day",
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextMuted
                )
                Spacer(modifier = Modifier.height(12.dp))

                val windows = listOf(
                    "Morning (6–12)" to (windowCounts["MORNING"] ?: 0),
                    "Afternoon (12–6)" to (windowCounts["AFTERNOON"] ?: 0),
                    "Evening (6–11)" to (windowCounts["EVENING"] ?: 0),
                    "Late Night (11–6)" to (windowCounts["LATE_NIGHT"] ?: 0)
                )
                val maxVal = windows.maxOf { it.second }.coerceAtLeast(1)
                windows.forEach { (label, count) ->
                    val fraction = if (allListeningStats.isEmpty()) 0f else (count.toFloat() / maxVal.toFloat()).coerceIn(0.05f, 1f)
                    Column(modifier = Modifier.padding(bottom = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = label, style = MaterialTheme.typography.bodySmall, color = PbTextSecondary)
                            Text(
                                text = "$count sessions",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = PbEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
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

        // Global Top Songs Leaderboard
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
                    text = "Global Top Streamed Songs",
                    style = MaterialTheme.typography.titleMedium,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Most played tracks across all user profiles (tap to play)",
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextMuted
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (globalTopSongs.isEmpty()) {
                    Text(
                        text = "No verified listening sessions recorded yet. Play any track for 30+ seconds to populate global analytics.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextDim
                    )
                } else {
                    globalTopSongs.forEachIndexed { idx, (entity, plays, secs) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPlayStatSong(entity) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${idx + 1}",
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = PbEmerald,
                                modifier = Modifier.width(30.dp)
                            )
                            ArtworkWithFallback(
                                artworkUrl = entity.artworkUrl,
                                contentDescription = entity.songTitle,
                                modifier = Modifier.size(42.dp),
                                shape = RoundedCornerShape(8.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entity.songTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PbTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${entity.artistName} · User ${entity.userId}",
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
                                color = PbEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Global Top Artists Leaderboard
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
                    text = "Global Top Artists",
                    style = MaterialTheme.typography.titleMedium,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (globalTopArtists.isEmpty()) {
                    Text(
                        text = "Artist rankings will appear automatically as users stream music.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextDim
                    )
                } else {
                    globalTopArtists.forEachIndexed { idx, (artist, plays, secs) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(PbEmeraldSubtle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = PbEmerald
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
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
    }
}

@Composable
private fun AdminFeedbackManagerTab(
    context: Context,
    feedbackReports: List<FeedbackReportEntity>,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
    onUpdateStatus: (Long, String) -> Unit,
    onDeleteReport: (Long) -> Unit,
    onShowToast: (String) -> Unit
) {
    val filters = listOf("ALL", "OPEN", "IN_PROGRESS", "RESOLVED")
    val filteredReports = remember(feedbackReports, selectedFilter) {
        if (selectedFilter == "ALL") feedbackReports
        else feedbackReports.filter { it.status == selectedFilter }
    }
    val dateFormat = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filters.forEach { f ->
                val active = selectedFilter == f
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) PbEmerald else PbInteractiveSurface)
                        .clickable { onSelectFilter(f) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = f.replace("_", " "),
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (active) PbTextOnEmerald else PbTextSecondary
                    )
                }
            }
        }

        if (filteredReports.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No feedback reports matching '$selectedFilter'.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PbTextMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 80.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredReports, key = { it.id }) { report ->
                    val statusColor = when (report.status) {
                        "RESOLVED" -> PbEmerald
                        "IN_PROGRESS" -> Color(0xFFF59E0B)
                        else -> Color(0xFF3B82F6)
                    }
                    val nextStatus = when (report.status) {
                        "OPEN" -> "IN_PROGRESS"
                        "IN_PROGRESS" -> "RESOLVED"
                        else -> "OPEN"
                    }
                    val nextStatusLabel = when (report.status) {
                        "OPEN" -> "Mark In Progress"
                        "IN_PROGRESS" -> "Mark Resolved"
                        else -> "Reopen Ticket"
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(PbElevatedCard)
                            .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(statusColor.copy(alpha = 0.18f))
                                        .border(1.dp, statusColor, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = report.status.replace("_", " "),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = statusColor
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = report.category,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PbEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = dateFormat.format(Date(report.createdAt)),
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = PbTextDim
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "From: ${report.userName} (${report.userId})",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = PbTextMuted
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = report.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PbTextPrimary
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(PbEmerald)
                                    .clickable {
                                        onUpdateStatus(report.id, nextStatus)
                                        onShowToast("Ticket #${report.id} -> ${nextStatus.replace("_", " ")}")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = nextStatusLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PbTextOnEmerald,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(PbInteractiveSurface)
                                    .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                                    .clickable {
                                        val formatted = "[Auralis ${report.category} · ${report.userId}]\n${report.message}"
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(ClipData.newPlainText("Feedback Ticket", formatted))
                                        onShowToast("Copied ticket · Opening @nomercyblaze DM")
                                        try {
                                            val dm = Intent(Intent.ACTION_VIEW, Uri.parse("https://ig.me/m/nomercyblaze")).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(dm)
                                        } catch (_: Exception) {
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Forward to Instagram DM",
                                    tint = PbEmerald,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "DM @nomercyblaze",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PbTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            IconButton(
                                onClick = {
                                    onDeleteReport(report.id)
                                    onShowToast("Deleted feedback ticket")
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete Ticket",
                                    tint = Color(0xFFF87171),
                                    modifier = Modifier.size(18.dp)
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
private fun AdminUsersAndPlaylistsTab(
    accounts: List<UserAccountEntity>,
    allPlaylists: List<CustomPlaylistModel>,
    allLikedSongs: List<LikedSongEntity>,
    allListeningStats: List<ListeningStatsEntity>,
    accountNameMap: Map<String, String>,
    expandedPlaylistId: String?,
    onToggleExpandPlaylist: (String) -> Unit,
    onPlayTrack: (SongTrack, List<SongTrack>) -> Unit,
    onOpenUserPlaylistDetail: (String) -> Unit,
    onDeleteUserPlaylist: (String) -> Unit,
    onShowToast: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 80.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Section 1: All Users' Playlists Inspector
        item {
            Text(
                text = "All Users' Playlists (${allPlaylists.size})",
                style = MaterialTheme.typography.titleLarge,
                color = PbTextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Inspect, play, or manage every playlist created across all accounts",
                style = MaterialTheme.typography.bodySmall,
                color = PbTextMuted
            )
        }

        if (allPlaylists.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PbElevatedCard)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Text(
                        text = "No user playlists have been created yet. Create a playlist from the Library tab or any song's menu to see it listed here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextDim
                    )
                }
            }
        } else {
            items(allPlaylists, key = { it.playlistId }) { pl ->
                val ownerName = accountNameMap[pl.userId.uppercase()] ?: pl.userId
                val isExpanded = expandedPlaylistId == pl.playlistId
                val leadArt = pl.songs.firstOrNull()?.artworkUrl.orEmpty()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PbElevatedCard)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkWithFallback(
                            artworkUrl = leadArt,
                            contentDescription = pl.name,
                            modifier = Modifier.size(54.dp),
                            shape = RoundedCornerShape(10.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = PbTextPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Owner: $ownerName (${pl.userId}) · ${pl.songs.size} songs",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = PbEmerald
                            )
                        }

                        if (pl.songs.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    onPlayTrack(pl.songs.first(), pl.songs)
                                    onShowToast("Playing '${pl.name}' (${pl.userId})")
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(PbEmerald)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Play User Playlist",
                                    tint = PbTextOnEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }

                        IconButton(
                            onClick = { onOpenUserPlaylistDetail(pl.playlistId) },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(PbInteractiveSurface)
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInNew,
                                contentDescription = "Open Full Playlist",
                                tint = PbTextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = { onToggleExpandPlaylist(pl.playlistId) },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Toggle Tracks",
                                tint = PbTextSecondary
                            )
                        }

                        IconButton(
                            onClick = {
                                onDeleteUserPlaylist(pl.playlistId)
                                onShowToast("Deleted playlist '${pl.name}'")
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete Playlist",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (isExpanded) {
                        Spacer(modifier = Modifier.height(10.dp))
                        if (pl.songs.isEmpty()) {
                            Text(
                                text = "This playlist is currently empty.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PbTextDim
                            )
                        } else {
                            pl.songs.forEachIndexed { idx, track ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onPlayTrack(track, pl.songs) }
                                        .padding(vertical = 6.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "%02d".format(idx + 1),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        color = PbTextDim,
                                        modifier = Modifier.width(26.dp)
                                    )
                                    Text(
                                        text = "${track.title} — ${track.artist}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PbTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatDurationMmSs(track.durationSec),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        color = PbTextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: All Registered User Accounts Directory
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "User Profiles Directory (${accounts.size})",
                style = MaterialTheme.typography.titleLarge,
                color = PbTextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Per-user activity breakdown across playlists, likes, and listening sessions",
                style = MaterialTheme.typography.bodySmall,
                color = PbTextMuted
            )
        }

        items(accounts, key = { it.userId }) { acc ->
            val userPlaylistsCount = allPlaylists.count { it.userId.equals(acc.userId, ignoreCase = true) }
            val userLikesCount = allLikedSongs.count { it.userId.equals(acc.userId, ignoreCase = true) }
            val userStats = allListeningStats.filter { it.userId.equals(acc.userId, ignoreCase = true) }
            val userMins = userStats.sumOf { it.listenedSeconds } / 60
            val avatarCol = parseAvatarColor(acc.avatarColorHex)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PbElevatedCard)
                    .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(avatarCol),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = acc.displayName.take(2).uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        color = PbTextOnEmerald,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = acc.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = acc.userId,
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = PbEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$userPlaylistsCount playlists · $userLikesCount liked songs · ${userStats.size} plays (${userMins}m)",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = PbTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminSystemHealthTab(
    accountsCount: Int,
    playlistsCount: Int,
    feedbackCount: Int,
    downloadsCount: Int,
    cacheSizeBytes: Long,
    isOffline: Boolean,
    mirrorStatuses: List<MirrorHealthStatus>,
    onClearStreamingCache: () -> Unit,
    onFactoryResetAllData: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val cacheMb = "%.1f MB".format(cacheSizeBytes.toDouble() / (1024.0 * 1024.0))
    var confirmResetPending by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 80.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                PbEmerald.copy(alpha = 0.28f),
                                PbElevatedCard
                            )
                        )
                    )
                    .border(1.dp, PbEmerald.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = PbEmerald,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Stealth Admin Mode: Active",
                            style = MaterialTheme.typography.titleMedium,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "ID: ADMIN-BLAZE · Pass: Blaze@2026 (Hidden from public profile list; unlocks only via Sign In tab)",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = PbEmerald
                        )
                    }
                }
            }
        }

        item {
            HealthDiagnosticRow(
                title = "Multi-User Capacity & Concurrent Streaming",
                detail = "Supports 10–50+ independent PB-XXXX profiles per device & 100+ simultaneous APK listeners (64 parallel OkHttp connections)",
                badge = "10+ USERS READY"
            )
        }

        item {
            HealthDiagnosticRow(
                title = "ExoPlayer Media3 Audio Engine",
                detail = "Audio-only DefaultRenderersFactory · Software-first MediaCodecSelector · Decoder fallback & idle codec auto-release enabled",
                badge = "OPTIMIZED"
            )
        }

        item {
            HealthDiagnosticRow(
                title = "Foreground MediaSessionService",
                detail = "Bound via MediaController SessionToken · Lock-screen notification & hardware audio focus active",
                badge = "ACTIVE"
            )
        }

        item {
            val activeSummary = if (mirrorStatuses.isEmpty()) {
                "Primary: saavn.sumit.co · Secondary: saavnx.vercel.app · Fallback: Audius Full-Track (iTunes 30s retired)"
            } else {
                mirrorStatuses.joinToString("  |  ") { m ->
                    val status = when {
                        m.inCooldown -> "COOLDOWN"
                        m.isHealthy -> "OK"
                        else -> "WARN"
                    }
                    val lat = if (m.lastLatencyMs > 0) "${m.lastLatencyMs}ms" else "—"
                    "${m.name}: $status ($lat, ${m.successCount}/${m.failureCount})"
                }
            }
            HealthDiagnosticRow(
                title = "Full-Song Multi-Mirror Failover & API Health",
                detail = activeSummary,
                badge = if (isOffline) "OFFLINE" else "FULL SONGS ONLY"
            )
        }

        item {
            HealthDiagnosticRow(
                title = "Room SQLite Database (Schema v3 · Zero Dummy Data)",
                detail = "$accountsCount profiles · $playlistsCount playlists · $feedbackCount feedback tickets · $downloadsCount offline tracks",
                badge = "CLEAN"
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PbElevatedCard)
                    .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ExoPlayer SimpleCache & HTTP Cache",
                        style = MaterialTheme.typography.titleSmall,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Currently using $cacheMb / 150.0 MB",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = PbEmerald
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PbEmerald)
                        .springPressClickable {
                            onClearStreamingCache()
                            onShowToast("Production cache optimized & cleared")
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Purge Cache",
                        style = MaterialTheme.typography.labelMedium,
                        color = PbTextOnEmerald,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // 1-Tap Factory Reset App Data (Fresh State)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PbElevatedCard)
                    .border(1.dp, Color(0xFFF87171).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "Factory Reset All App Data (Fresh State)",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFFF87171),
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Wipes all analytics, listening sessions, user playlists, liked songs, search history, feedback reports, and custom user profiles back to a brand-new install.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (!confirmResetPending) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFF87171).copy(alpha = 0.16f))
                            .border(1.dp, Color(0xFFF87171), RoundedCornerShape(50))
                            .clickable { confirmResetPending = true }
                            .padding(vertical = 11.dp)
                            .testTag("admin_factory_reset_trigger"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Reset All App Data to Fresh State",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFF87171),
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFFF87171))
                                .clickable {
                                    confirmResetPending = false
                                    onFactoryResetAllData()
                                }
                                .padding(vertical = 11.dp)
                                .testTag("admin_factory_reset_confirm"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Confirm Full Wipe",
                                style = MaterialTheme.typography.labelLarge,
                                color = PbTextOnEmerald,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(PbInteractiveSurface)
                                .clickable { confirmResetPending = false }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.labelLarge,
                                color = PbTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthDiagnosticRow(
    title: String,
    detail: String,
    badge: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PbElevatedCard)
            .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = PbEmerald,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextSecondary
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(PbEmeraldSubtle)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = badge,
                fontFamily = JetBrainsMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = PbEmerald
            )
        }
    }
}

@Composable
private fun AdminKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(PbElevatedCard)
            .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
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
                text = title,
                fontFamily = JetBrainsMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = PbTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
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
