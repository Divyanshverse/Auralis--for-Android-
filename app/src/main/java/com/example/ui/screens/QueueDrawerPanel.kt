package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.model.SongTrack
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ArtworkWithFallback
import com.example.ui.components.FallbackIconType
import com.example.ui.components.formatDurationMmSs
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PbCardBorder
import com.example.ui.theme.PbDestructiveRed
import com.example.ui.theme.PbElevatedCard
import com.example.ui.theme.PbEmerald
import com.example.ui.theme.PbEmeraldSubtle
import com.example.ui.theme.PbInteractiveSurface
import com.example.ui.theme.PbTextDim
import com.example.ui.theme.PbTextMuted
import com.example.ui.theme.PbTextOnEmerald
import com.example.ui.theme.PbTextPrimary
import com.example.ui.theme.PbTextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class QueueRowEntry(
    val uniqueKey: String,
    val absoluteIndex: Int,
    val track: SongTrack
)

/**
 * Redesigned premium Upcoming Queue panel featuring:
 * - Header actions: Shuffle Up Next, Save Queue as Playlist, Clear Up Next (2-step confirm)
 * - Pinned Now Playing hero card with artwork, live equalizer bars, and duration
 * - Up Next section with total remaining duration, artwork thumbnails, swipe-to-remove,
 *   and drag-to-reorder grip handles clamped strictly inside Up Next
 * - Collapsible History section for previously played queue tracks
 * - Preserved Auto-Play Similar Songs switch
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueDrawerPanel(
    queue: List<SongTrack>,
    currentIndex: Int,
    isPlaying: Boolean,
    downloadedSongIds: Set<String>,
    autoPlaySimilar: Boolean,
    onToggleAutoPlaySimilar: (Boolean) -> Unit,
    onPlayIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onShuffleUpcoming: () -> Unit,
    onClearUpcoming: () -> Unit,
    onSaveQueueAsPlaylist: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var showHistory by remember { mutableStateOf(false) }
    var confirmClearStep by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var draggedKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val safeCurrentIdx = currentIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
    val currentTrack = queue.getOrNull(safeCurrentIdx)

    // Assign stable per-occurrence keys so duplicate songs never crash LazyColumn or break drag gestures
    val queueEntries = remember(queue) {
        val seenCounts = HashMap<String, Int>()
        queue.mapIndexed { idx, track ->
            val occurrence = seenCounts.getOrDefault(track.id, 0)
            seenCounts[track.id] = occurrence + 1
            QueueRowEntry(
                uniqueKey = "${track.id}#$occurrence",
                absoluteIndex = idx,
                track = track
            )
        }
    }

    val historyEntries = remember(queueEntries, safeCurrentIdx) {
        if (safeCurrentIdx > 0) queueEntries.subList(0, safeCurrentIdx) else emptyList()
    }
    val upNextEntries = remember(queueEntries, safeCurrentIdx) {
        if (safeCurrentIdx + 1 < queueEntries.size) queueEntries.subList(safeCurrentIdx + 1, queueEntries.size) else emptyList()
    }

    val remainingDurationLabel by remember(upNextEntries) {
        derivedStateOf {
            val totalSec = upNextEntries.sumOf { it.track.durationSec.coerceAtLeast(0) }
            val mins = totalSec / 60
            when {
                totalSec <= 0 -> ""
                mins >= 60 -> "${mins / 60}h ${mins % 60}m"
                else -> "${mins}m"
            }
        }
    }

    // Auto-reset two-step Clear confirm after 4 seconds
    LaunchedEffect(confirmClearStep) {
        if (confirmClearStep) {
            delay(4000L)
            confirmClearStep = false
        }
    }

    val currentQueueSizeState = rememberUpdatedState(queue.size)
    val currentIndexState = rememberUpdatedState(safeCurrentIdx)
    val moveItemCallback = rememberUpdatedState(onMoveItem)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .background(PbElevatedCard.copy(alpha = 0.94f))
            .border(1.dp, PbCardBorder, RoundedCornerShape(22.dp))
            .padding(14.dp)
            .testTag("queue_drawer_panel")
    ) {
        // 1. Top Action Bar: Shuffle, Save as Playlist, Clear
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QueueActionPill(
                label = "Shuffle",
                icon = Icons.Default.Shuffle,
                enabled = upNextEntries.size >= 2,
                tint = PbEmerald,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onShuffleUpcoming()
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("queue_shuffle_button")
            )
            QueueActionPill(
                label = "Save",
                icon = Icons.Default.PlaylistAdd,
                enabled = queue.isNotEmpty(),
                tint = PbTextPrimary,
                onClick = { showSaveDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("queue_save_playlist_button")
            )
            QueueActionPill(
                label = if (confirmClearStep) "Confirm?" else "Clear",
                icon = Icons.Default.DeleteOutline,
                enabled = upNextEntries.isNotEmpty(),
                tint = if (confirmClearStep) PbTextOnEmerald else PbDestructiveRed,
                backgroundColor = if (confirmClearStep) PbDestructiveRed else PbInteractiveSurface,
                onClick = {
                    if (confirmClearStep) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClearUpcoming()
                        confirmClearStep = false
                    } else {
                        confirmClearStep = true
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("queue_clear_button")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Scrollable Queue Sections
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Section: NOW PLAYING
            if (currentTrack != null) {
                item(key = "section_now_playing_header") {
                    Text(
                        text = "NOW PLAYING",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = PbEmerald,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                item(key = "section_now_playing_card") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(PbEmeraldSubtle)
                            .border(1.dp, PbEmerald.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .padding(10.dp)
                            .testTag("queue_now_playing_card"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkWithFallback(
                            artworkUrl = currentTrack.artworkUrl,
                            contentDescription = currentTrack.title,
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            fallbackType = FallbackIconType.DISC
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentTrack.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = PbEmerald,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (downloadedSongIds.contains(currentTrack.id)) {
                                    Icon(
                                        imageVector = Icons.Default.DownloadDone,
                                        contentDescription = "Downloaded offline",
                                        tint = PbEmerald,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = currentTrack.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PbTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (currentTrack.durationSec > 0) {
                            Text(
                                text = formatDurationMmSs(currentTrack.durationSec),
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = PbTextSecondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        AnimatedEqualizerBars(isPlaying = isPlaying)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            // Section: UP NEXT header
            item(key = "section_up_next_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val countLabel = if (upNextEntries.size == 1) "1 song" else "${upNextEntries.size} songs"
                    val fullHeader = if (remainingDurationLabel.isNotBlank() && upNextEntries.isNotEmpty()) {
                        "UP NEXT · $countLabel · $remainingDurationLabel"
                    } else {
                        "UP NEXT · $countLabel"
                    }
                    Text(
                        text = fullHeader,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = PbTextMuted,
                        letterSpacing = 0.8.sp
                    )
                    if (upNextEntries.size > 1) {
                        Text(
                            text = "Swipe or drag",
                            fontSize = 10.sp,
                            color = PbTextDim
                        )
                    }
                }
            }

            // Up Next rows with Swipe-to-Remove + Drag-to-Reorder grip handle
            if (upNextEntries.isEmpty()) {
                item(key = "section_up_next_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(PbInteractiveSurface.copy(alpha = 0.55f))
                            .border(1.dp, PbCardBorder, RoundedCornerShape(16.dp))
                            .padding(vertical = 22.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.QueueMusic,
                            contentDescription = null,
                            tint = PbTextDim,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Queue is clear",
                            style = MaterialTheme.typography.titleSmall,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Add songs from Home or Search, or turn on Auto-Play below",
                            style = MaterialTheme.typography.bodySmall,
                            color = PbTextMuted
                        )
                    }
                }
            } else {
                itemsIndexed(upNextEntries, key = { _, entry -> "up_${entry.uniqueKey}" }) { _, entry ->
                    val isDraggingThis = draggedKey == entry.uniqueKey
                    val latestAbsIndex by rememberUpdatedState(entry.absoluteIndex)
                    val dragElevation by animateDpAsState(if (isDraggingThis) 10.dp else 0.dp, label = "drag_elev")
                    val dragScale by animateFloatAsState(if (isDraggingThis) 1.03f else 1f, label = "drag_scale")
                    var rowHeightPx by remember { mutableIntStateOf(168) }

                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRemoveIndex(latestAbsIndex)
                                true
                            } else {
                                false
                            }
                        }
                    )

                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = draggedKey == null,
                        modifier = Modifier
                            .zIndex(if (isDraggingThis) 10f else 0f)
                            .graphicsLayer {
                                translationY = if (isDraggingThis) dragOffsetY else 0f
                            }
                            .scale(dragScale)
                            .onSizeChanged { if (it.height > 0) rowHeightPx = it.height },
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(PbDestructiveRed.copy(alpha = 0.22f))
                                    .border(1.dp, PbDestructiveRed.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 18.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Remove",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PbDestructiveRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Remove from queue",
                                        tint = PbDestructiveRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        content = {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(dragElevation, RoundedCornerShape(14.dp))
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isDraggingThis) PbInteractiveSurface else PbElevatedCard.copy(alpha = 0.96f)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isDraggingThis) PbEmerald.copy(alpha = 0.65f) else PbCardBorder,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onPlayIndex(latestAbsIndex) }
                                    .padding(start = 10.dp, top = 7.dp, bottom = 7.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkWithFallback(
                                    artworkUrl = entry.track.artworkUrl,
                                    contentDescription = entry.track.title,
                                    modifier = Modifier.size(44.dp),
                                    shape = RoundedCornerShape(9.dp),
                                    fallbackType = FallbackIconType.DISC
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PbTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (downloadedSongIds.contains(entry.track.id)) {
                                            Icon(
                                                imageVector = Icons.Default.DownloadDone,
                                                contentDescription = "Offline ready",
                                                tint = PbEmerald,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        Text(
                                            text = entry.track.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PbTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (entry.track.durationSec > 0) {
                                    Text(
                                        text = formatDurationMmSs(entry.track.durationSec),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        color = PbTextDim,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                }
                                // 48.dp drag-to-reorder grip handle
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .pointerInput(entry.uniqueKey) {
                                            var localIdx = latestAbsIndex
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    localIdx = latestAbsIndex
                                                    draggedKey = entry.uniqueKey
                                                    dragOffsetY = 0f
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDragEnd = {
                                                    draggedKey = null
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggedKey = null
                                                    dragOffsetY = 0f
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount
                                                    val threshold = (rowHeightPx * 0.72f).coerceAtLeast(48f)
                                                    val minIdx = currentIndexState.value + 1
                                                    val maxIdx = currentQueueSizeState.value - 1
                                                    if (dragOffsetY > threshold && localIdx < maxIdx) {
                                                        val targetIdx = localIdx + 1
                                                        moveItemCallback.value(localIdx, targetIdx)
                                                        localIdx = targetIdx
                                                        dragOffsetY -= rowHeightPx.toFloat()
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    } else if (dragOffsetY < -threshold && localIdx > minIdx) {
                                                        val targetIdx = localIdx - 1
                                                        moveItemCallback.value(localIdx, targetIdx)
                                                        localIdx = targetIdx
                                                        dragOffsetY += rowHeightPx.toFloat()
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                }
                                            )
                                        }
                                        .testTag("queue_drag_handle_${entry.absoluteIndex}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DragHandle,
                                        contentDescription = "Drag to reorder ${entry.track.title}",
                                        tint = if (isDraggingThis) PbEmerald else PbTextMuted,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    )
                }
            }

            // Section: Collapsible HISTORY
            if (historyEntries.isNotEmpty()) {
                item(key = "section_history_header") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PbInteractiveSurface.copy(alpha = 0.7f))
                            .clickable { showHistory = !showHistory }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("queue_history_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = PbTextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "HISTORY · ${historyEntries.size} played",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = PbTextSecondary,
                                letterSpacing = 0.8.sp
                            )
                        }
                        Icon(
                            imageVector = if (showHistory) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (showHistory) "Collapse history" else "Expand history",
                            tint = PbTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                item(key = "section_history_list") {
                    AnimatedVisibility(
                        visible = showHistory,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            historyEntries.asReversed().forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PbElevatedCard.copy(alpha = 0.55f))
                                        .clickable { onPlayIndex(entry.absoluteIndex) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ArtworkWithFallback(
                                        artworkUrl = entry.track.artworkUrl,
                                        contentDescription = entry.track.title,
                                        modifier = Modifier.size(38.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        fallbackType = FallbackIconType.DISC
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.track.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = PbTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = entry.track.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PbTextDim,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (entry.track.durationSec > 0) {
                                        Text(
                                            text = formatDurationMmSs(entry.track.durationSec),
                                            fontFamily = JetBrainsMono,
                                            fontSize = 11.sp,
                                            color = PbTextDim
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section: Auto-Play Similar Songs Toggle
            item(key = "section_autoplay_toggle") {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PbInteractiveSurface)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(14.dp))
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
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showSaveDialog) {
        val defaultName = remember {
            val fmt = SimpleDateFormat("MMM d", Locale.US).format(Date())
            "Queue Mix · $fmt"
        }
        var playlistName by remember { mutableStateOf(defaultName) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = PbElevatedCard,
            titleContentColor = PbTextPrimary,
            title = {
                Text(
                    text = "Save Queue as Playlist",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column {
                    val saveCount = (if (currentTrack != null) 1 else 0) + upNextEntries.size
                    Text(
                        text = "Saves $saveCount current & upcoming songs to your Library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = playlistName,
                        onValueChange = { playlistName = it },
                        singleLine = true,
                        label = { Text("Playlist name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PbEmerald,
                            unfocusedBorderColor = PbCardBorder,
                            focusedTextColor = PbTextPrimary,
                            unfocusedTextColor = PbTextPrimary,
                            focusedLabelColor = PbEmerald,
                            unfocusedLabelColor = PbTextMuted,
                            cursorColor = PbEmerald
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_queue_playlist_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = playlistName.trim().ifBlank { defaultName }
                        onSaveQueueAsPlaylist(cleaned)
                        showSaveDialog = false
                    },
                    modifier = Modifier.testTag("save_queue_playlist_confirm")
                ) {
                    Text("Save", color = PbEmerald, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel", color = PbTextMuted)
                }
            }
        )
    }
}

@Composable
private fun QueueActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    tint: Color,
    backgroundColor: Color = PbInteractiveSurface,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(backgroundColor.copy(alpha = if (enabled) 1f else 0.55f))
            .border(1.dp, PbCardBorder, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint.copy(alpha = contentAlpha),
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = (if (tint == PbTextOnEmerald) PbTextOnEmerald else PbTextPrimary).copy(alpha = contentAlpha),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
