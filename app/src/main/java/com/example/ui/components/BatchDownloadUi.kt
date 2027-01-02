package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SongTrack
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PbCardBorder
import com.example.ui.theme.PbDestructiveRed
import com.example.ui.theme.PbElevatedCard
import com.example.ui.theme.PbEmerald
import com.example.ui.theme.PbEmeraldSubtle
import com.example.ui.theme.PbInteractiveSurface
import com.example.ui.theme.PbOfflineAmber
import com.example.ui.theme.PbTextMuted
import com.example.ui.theme.PbTextPrimary
import com.example.ui.theme.PbTextSecondary
import com.example.viewmodel.BatchDownloadState

/**
 * Reusable one-click "Download All" button + live progress/cancel card for
 * Liked Songs, Custom Playlists, Remote/Vibe Playlists, and Albums.
 */
@Composable
fun CollectionDownloadControl(
    collectionId: String,
    collectionTitle: String,
    songs: List<SongTrack>,
    downloadedSongIds: Set<String>,
    batchDownloadState: BatchDownloadState,
    onDownloadAll: () -> Unit,
    onCancelDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nonLocalSongs = songs.distinctBy { it.id }.filter { !it.isLocal }
    if (nonLocalSongs.isEmpty()) return

    val remainingCount = nonLocalSongs.count { it.id !in downloadedSongIds }
    val isDownloadingThis = batchDownloadState.isActive && batchDownloadState.collectionId == collectionId
    val allDownloaded = remainingCount == 0

    AnimatedContent(
        targetState = when {
            isDownloadingThis -> 1
            allDownloaded -> 2
            else -> 0
        },
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        modifier = modifier.fillMaxWidth(),
        label = "collection_download_state"
    ) { mode ->
        when (mode) {
            1 -> {
                val animProgress by animateFloatAsState(
                    targetValue = batchDownloadState.progress,
                    animationSpec = tween(220),
                    label = "collection_download_progress"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PbInteractiveSurface)
                        .border(1.dp, PbEmerald.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)
                        .testTag("collection_download_progress_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(PbEmeraldSubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = PbEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Saving $collectionTitle · ${batchDownloadState.finishedCount} / ${batchDownloadState.total}",
                                style = MaterialTheme.typography.labelLarge,
                                color = PbTextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (batchDownloadState.failed > 0) {
                                    "${batchDownloadState.currentTrackTitle} · ${batchDownloadState.failed} failed"
                                } else {
                                    batchDownloadState.currentTrackTitle.ifBlank { "Downloading offline tracks…" }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (batchDownloadState.failed > 0) PbOfflineAmber else PbTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onCancelDownload,
                            modifier = Modifier.testTag("cancel_collection_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel playlist download",
                                tint = PbDestructiveRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { animProgress },
                        color = PbEmerald,
                        trackColor = PbElevatedCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }
            }

            2 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(PbEmeraldSubtle)
                        .border(1.dp, PbEmerald.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("collection_all_downloaded_badge"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.DownloadDone,
                        contentDescription = null,
                        tint = PbEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "All ${nonLocalSongs.size} songs downloaded offline",
                        style = MaterialTheme.typography.labelLarge,
                        color = PbEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            else -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(PbInteractiveSurface)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                        .springPressClickable { onDownloadAll() }
                        .padding(horizontal = 16.dp, vertical = 11.dp)
                        .testTag("download_all_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        tint = PbEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (remainingCount < nonLocalSongs.size) {
                            "Download Remaining ($remainingCount)"
                        } else {
                            "Download All ($remainingCount)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Compact floating progress pill shown across all tabs above the Mini Player
 * while a playlist/album batch download is actively running.
 */
@Composable
fun FloatingBatchDownloadPill(
    state: BatchDownloadState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = state.isActive,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
        modifier = modifier
    ) {
        val animProgress by animateFloatAsState(
            targetValue = state.progress,
            animationSpec = tween(220),
            label = "floating_batch_progress"
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(PbElevatedCard.copy(alpha = 0.96f))
                .border(1.dp, PbEmerald.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 8.dp)
                .testTag("floating_batch_download_pill")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = PbEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Saving \"${state.collectionTitle}\"",
                            style = MaterialTheme.typography.labelMedium,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${state.finishedCount}/${state.total}",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = PbEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = state.currentTrackTitle.ifBlank { "Preparing next track…" },
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("floating_cancel_download_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel batch download",
                        tint = PbDestructiveRed,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { animProgress },
                color = PbEmerald,
                trackColor = PbInteractiveSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
            )
        }
    }
}
