package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CustomPlaylistModel
import com.example.data.UserAccountEntity
import com.example.data.UserAudioPreferences
import com.example.model.AudioQualityOption
import com.example.model.LyricsResult
import com.example.model.ShareCardTheme
import com.example.model.SongTrack
import com.example.model.SoundPreset
import com.example.share.ShareCardRenderer
import com.example.ui.components.ArtworkWithFallback
import com.example.ui.components.DivyanshverseMinimalBadge
import com.example.ui.components.springPressClickable
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PbAvatarColors
import com.example.ui.theme.PbCardBorder
import com.example.ui.theme.PbElevatedCard
import com.example.ui.theme.PbEmerald
import com.example.ui.theme.PbEmeraldSubtle
import com.example.ui.theme.PbInteractiveSurface
import com.example.ui.theme.PbTextMuted
import com.example.ui.theme.PbTextOnEmerald
import com.example.ui.theme.PbTextPrimary
import com.example.ui.theme.PbTextSecondary
import com.example.ui.theme.parseAvatarColor
import com.example.viewmodel.DuplicateTrackPrompt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SoundAndPlaybackSheet(
    preferences: UserAudioPreferences,
    onSelectPreset: (SoundPreset) -> Unit,
    onToggleNormalization: (Boolean) -> Unit,
    onChangeCrossfade: (Int) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PbElevatedCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("sound_playback_sheet")
        ) {
            Text(
                text = "Sound & Playback",
                style = MaterialTheme.typography.headlineMedium,
                color = PbTextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "One-tap acoustic tuning & smooth transitions",
                style = MaterialTheme.typography.bodySmall,
                color = PbTextMuted
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 1. Sound Presets (One-Tap Pills)
            Text(
                text = "Sound Presets",
                style = MaterialTheme.typography.titleMedium,
                color = PbTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SoundPreset.entries.forEach { preset ->
                    val selected = preferences.soundPreset == preset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) PbEmerald else PbInteractiveSurface)
                            .border(1.dp, if (selected) PbEmerald else PbCardBorder, RoundedCornerShape(50))
                            .springPressClickable { onSelectPreset(preset) }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("sound_preset_${preset.name}")
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) PbTextOnEmerald else PbTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 2. Volume Normalization
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PbInteractiveSurface)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Volume Normalization",
                        style = MaterialTheme.typography.titleSmall,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Keep all songs at an even volume",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextSecondary
                    )
                }
                Switch(
                    checked = preferences.volumeNormalization,
                    onCheckedChange = onToggleNormalization,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = PbTextOnEmerald,
                        checkedTrackColor = PbEmerald
                    )
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 3. Smooth Crossfade (0s to 12s, default 2s)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Smooth Crossfade",
                    style = MaterialTheme.typography.titleMedium,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (preferences.crossfadeSeconds == 0) "Off" else "${preferences.crossfadeSeconds}s",
                    fontFamily = JetBrainsMono,
                    fontSize = 13.sp,
                    color = PbEmerald,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = preferences.crossfadeSeconds.toFloat(),
                onValueChange = { onChangeCrossfade(it.toInt()) },
                valueRange = 0f..12f,
                steps = 11,
                colors = SliderDefaults.colors(
                    thumbColor = PbEmerald,
                    activeTrackColor = PbEmerald,
                    inactiveTrackColor = PbInteractiveSurface
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 4. Playback Speed (0.75x, 1x, 1.25x, 1.5x)
            Text(
                text = "Playback Speed",
                style = MaterialTheme.typography.titleMedium,
                color = PbTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            val speeds = listOf(0.75f to "0.75x", 1.0f to "1x", 1.25f to "1.25x", 1.5f to "1.5x")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                speeds.forEach { (spd, label) ->
                    val active = kotlin.math.abs(preferences.playbackSpeed - spd) < 0.05f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) PbEmerald else PbInteractiveSurface)
                            .clickable { onSelectSpeed(spd) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = JetBrainsMono,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) PbTextOnEmerald else PbTextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    preferences: UserAudioPreferences,
    cacheSizeBytes: Long,
    onSelectQuality: (AudioQualityOption) -> Unit,
    onToggleAutoPlaySimilar: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit,
    onOpenFeedbackClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cacheMb = "%.1f MB".format(cacheSizeBytes.toDouble() / (1024.0 * 1024.0))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PbElevatedCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("settings_sheet")
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = PbTextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Streaming quality, cache, backups & feedback",
                style = MaterialTheme.typography.bodySmall,
                color = PbTextMuted
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 1. Audio Quality Selector
            Text(
                text = "Audio Quality",
                style = MaterialTheme.typography.titleMedium,
                color = PbTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Switching quality mid-song reloads seamlessly at the current timestamp",
                style = MaterialTheme.typography.bodySmall,
                color = PbTextMuted
            )
            Spacer(modifier = Modifier.height(10.dp))

            AudioQualityOption.entries.forEach { option ->
                val selected = preferences.audioQuality == option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) PbEmeraldSubtle else PbInteractiveSurface)
                        .border(1.dp, if (selected) PbEmerald else PbCardBorder, RoundedCornerShape(14.dp))
                        .clickable { onSelectQuality(option) }
                        .padding(14.dp)
                        .testTag("audio_quality_${option.name}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) PbEmerald else PbTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = option.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = PbTextSecondary
                        )
                    }
                    if (selected) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = PbEmerald)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Auto-Play Similar Songs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PbInteractiveSurface)
                    .padding(14.dp),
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
                        text = "Automatically queue radio recommendations when queue finishes",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextSecondary
                    )
                }
                Switch(
                    checked = preferences.autoPlaySimilar,
                    onCheckedChange = onToggleAutoPlaySimilar,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = PbTextOnEmerald,
                        checkedTrackColor = PbEmerald
                    )
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 3. Storage & Cache
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PbInteractiveSurface)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Storage & Streaming Cache",
                        style = MaterialTheme.typography.titleSmall,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Used: $cacheMb / 150 MB",
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        color = PbEmerald
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PbElevatedCard)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                        .clickable { onClearCache() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("clear_cache_button")
                ) {
                    Text(
                        text = "Clear Cache",
                        style = MaterialTheme.typography.labelLarge,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 4. Library Backup (Export / Import via SAF)
            Text(
                text = "Library Backup",
                style = MaterialTheme.typography.titleMedium,
                color = PbTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Export or restore liked songs, playlists & listening stats as JSON",
                style = MaterialTheme.typography.bodySmall,
                color = PbTextMuted
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PbEmerald)
                        .springPressClickable { onExportBackupClick() }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null, tint = PbTextOnEmerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export Backup", style = MaterialTheme.typography.labelLarge, color = PbTextOnEmerald, fontWeight = FontWeight.ExtraBold)
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PbInteractiveSurface)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(14.dp))
                        .springPressClickable { onImportBackupClick() }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, tint = PbEmerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Backup", style = MaterialTheme.typography.labelLarge, color = PbTextPrimary, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 5. Report Bugs & Suggestions -> Instagram DM @nomercyblaze
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PbEmeraldSubtle)
                    .border(1.dp, PbEmerald.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .springPressClickable {
                        onDismiss()
                        onOpenFeedbackClick()
                    }
                    .padding(14.dp)
                    .testTag("settings_feedback_button"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = null,
                        tint = PbEmerald,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Report Bug / Send Suggestion",
                            style = MaterialTheme.typography.titleSmall,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Send feedback directly to Instagram DM @nomercyblaze",
                            style = MaterialTheme.typography.bodySmall,
                            color = PbTextSecondary
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Open Feedback",
                    tint = PbEmerald,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            DivyanshverseMinimalBadge()

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackInstagramDialog(
    activeUserCode: String,
    onSubmitToInbox: (String, String) -> Unit = { _, _ -> },
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val categories = listOf("Bug Report", "Suggestion", "Song / Audio Issue", "General Feedback")
    var selectedCategory by remember { mutableStateOf(categories.first()) }
    var feedbackText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PbElevatedCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(PbEmeraldSubtle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = null,
                        tint = PbEmerald
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Feedback & Bug Report",
                        style = MaterialTheme.typography.titleLarge,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Instagram DM · @nomercyblaze",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = PbEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feedback_instagram_dialog")
            ) {
                Text(
                    text = "Found a bug or have a feature idea for Auralis? Pick a topic below and send it straight to @nomercyblaze on Instagram DM.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextSecondary
                )

                Spacer(modifier = Modifier.height(12.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        val active = selectedCategory == cat
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) PbEmerald else PbInteractiveSurface)
                                .border(1.dp, if (active) PbEmerald else PbCardBorder, RoundedCornerShape(50))
                                .clickable { selectedCategory = cat }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) PbTextOnEmerald else PbTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = feedbackText,
                    onValueChange = { feedbackText = it },
                    label = { Text("Describe bug, suggestion, or song issue…") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PbEmerald,
                        unfocusedBorderColor = PbCardBorder,
                        focusedTextColor = PbTextPrimary,
                        unfocusedTextColor = PbTextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("feedback_message_input")
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Primary Action: Save to Master Admin Inbox AND open @nomercyblaze Instagram DM
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(PbEmerald)
                        .springPressClickable {
                            onSubmitToInbox(selectedCategory, feedbackText)
                            openInstagramDmForNomercyblaze(
                                context = context,
                                category = selectedCategory,
                                message = feedbackText,
                                userCode = activeUserCode,
                                onShowToast = onShowToast
                            )
                            onDismiss()
                        }
                        .padding(vertical = 12.dp)
                        .testTag("send_feedback_instagram_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        tint = PbTextOnEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Send via Instagram DM (@nomercyblaze)",
                        style = MaterialTheme.typography.labelLarge,
                        color = PbTextOnEmerald,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Secondary Action: Save directly to In-App Master Admin Inbox
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(PbInteractiveSurface)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                        .springPressClickable {
                            onSubmitToInbox(selectedCategory, feedbackText)
                            onShowToast("Feedback saved to Master Admin Inbox!")
                            onDismiss()
                        }
                        .padding(vertical = 11.dp)
                        .testTag("save_feedback_inbox_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Submit to In-App Admin Inbox",
                        style = MaterialTheme.typography.labelLarge,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = PbTextSecondary)
            }
        }
    )
}

private fun openInstagramDmForNomercyblaze(
    context: Context,
    category: String,
    message: String,
    userCode: String,
    onShowToast: (String) -> Unit
) {
    val handle = "nomercyblaze"
    val formattedMessage = buildString {
        append("[Auralis $category · $userCode]\n")
        if (message.isNotBlank()) {
            append(message.trim())
        } else {
            append("Hey @nomercyblaze! I have feedback for Auralis:")
        }
    }

    // Copy to clipboard so the user can paste their message in 1 tap inside the Instagram DM chat
    try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Auralis Feedback", formattedMessage))
    } catch (_: Exception) {
    }

    onShowToast("Feedback copied! Opening @nomercyblaze DM…")

    // 1. Try Instagram Direct Message deep link (`https://ig.me/m/nomercyblaze`) in Instagram app
    try {
        val dmIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://ig.me/m/$handle")).apply {
            setPackage("com.instagram.android")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(dmIntent)
        return
    } catch (_: Exception) {
    }

    // 2. Fallback to Instagram profile deep link in Instagram app
    try {
        val profileAppIntent = Intent(Intent.ACTION_VIEW, Uri.parse("http://instagram.com/_u/$handle")).apply {
            setPackage("com.instagram.android")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(profileAppIntent)
        return
    } catch (_: Exception) {
    }

    // 3. Fallback to browser DM / Profile URL if Instagram app is not installed
    try {
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://ig.me/m/$handle")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(webIntent)
    } catch (_: Exception) {
        try {
            val fallbackWeb = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/$handle/")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallbackWeb)
        } catch (_: Exception) {
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSwitcherSheet(
    activeUserId: String,
    accounts: List<UserAccountEntity>,
    onSwitchToGuest: () -> Unit,
    onSignInWithCode: suspend (String, String) -> Result<UserAccountEntity>,
    onCreateAccount: suspend (String, String, String, String?) -> Result<UserAccountEntity>,
    onChangePassword: suspend (String, String) -> Result<Unit>,
    onOpenMasterAdminConsole: () -> Unit = {},
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Profiles, 1: Sign In, 2: Create Account, 3: Password
    var statusError by remember { mutableStateOf<String?>(null) }

    var signInCode by remember { mutableStateOf("") }
    var signInPassword by remember { mutableStateOf("") }

    var createName by remember { mutableStateOf("") }
    var createPass by remember { mutableStateOf("") }
    var createCustomCode by remember { mutableStateOf("") }
    var selectedColorHex by remember { mutableStateOf(PbAvatarColors.first().first) }

    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PbElevatedCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("account_switcher_sheet")
        ) {
            Text(
                text = "Privacy-First Accounts",
                style = MaterialTheme.typography.headlineMedium,
                color = PbTextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Code + Password only · Zero email or phone required · PBKDF2-SHA256 encrypted",
                style = MaterialTheme.typography.bodySmall,
                color = PbTextMuted
            )

            if (com.example.data.PulseBeatRepository.isMasterAdmin(activeUserId)) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PbEmerald)
                        .springPressClickable {
                            onDismiss()
                            onOpenMasterAdminConsole()
                        }
                        .padding(vertical = 12.dp)
                        .testTag("account_sheet_open_admin_console"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Open Master Admin Console (ADMIN-BLAZE)",
                        style = MaterialTheme.typography.labelLarge,
                        color = PbTextOnEmerald,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val tabTitles = listOf("Profiles", "Sign In", "Create Account", "Password")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabTitles.forEachIndexed { idx, title ->
                    val active = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) PbEmerald else PbInteractiveSurface)
                            .clickable {
                                selectedTab = idx
                                statusError = null
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) PbTextOnEmerald else PbTextPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            if (statusError != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = statusError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFF87171),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (selectedTab) {
                0 -> {
                    accounts.forEach { acc ->
                        val isCurrent = acc.userId.equals(activeUserId, ignoreCase = true)
                        val avatarCol = parseAvatarColor(acc.avatarColorHex)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isCurrent) PbEmeraldSubtle else PbInteractiveSurface)
                                .border(1.dp, if (isCurrent) PbEmerald else PbCardBorder, RoundedCornerShape(16.dp))
                                .clickable {
                                    if (acc.userId == "GUEST") {
                                        onSwitchToGuest()
                                        onShowToast("Switched to Guest Listener")
                                        onDismiss()
                                    } else if (!isCurrent) {
                                        signInCode = acc.userId
                                        selectedTab = 1
                                    }
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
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
                                Column {
                                    Text(
                                        text = acc.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PbTextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = acc.userId,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        color = PbEmerald
                                    )
                                }
                            }
                            if (isCurrent) {
                                Text(
                                    text = "ACTIVE",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = PbEmerald
                                )
                            } else {
                                Text(
                                    text = if (acc.userId == "GUEST") "Switch" else "Unlock",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PbTextSecondary
                                )
                            }
                        }
                    }
                }

                1 -> {
                    OutlinedTextField(
                        value = signInCode,
                        onValueChange = { signInCode = it.uppercase() },
                        label = { Text("User Code (e.g. PB-4821)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PbEmerald,
                            unfocusedBorderColor = PbCardBorder
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = signInPassword,
                        onValueChange = { signInPassword = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PbEmerald,
                            unfocusedBorderColor = PbCardBorder
                        )
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(PbEmerald)
                            .springPressClickable {
                                scope.launch {
                                    val res = onSignInWithCode(signInCode, signInPassword)
                                    res.onSuccess { acc ->
                                        onShowToast("Welcome back, ${acc.displayName} (${acc.userId})")
                                        onDismiss()
                                        if (com.example.data.PulseBeatRepository.isMasterAdmin(acc.userId)) {
                                            onOpenMasterAdminConsole()
                                        }
                                    }.onFailure { err ->
                                        statusError = err.message ?: "Sign in failed"
                                    }
                                }
                            }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Sign In to Profile",
                            style = MaterialTheme.typography.labelLarge,
                            color = PbTextOnEmerald,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                2 -> {
                    OutlinedTextField(
                        value = createName,
                        onValueChange = { createName = it },
                        label = { Text("Display Name (≥ 2 chars)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_account_name_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PbEmerald,
                            unfocusedBorderColor = PbCardBorder
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = createPass,
                        onValueChange = { createPass = it },
                        label = { Text("Password (≥ 4 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_account_password_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PbEmerald,
                            unfocusedBorderColor = PbCardBorder
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = createCustomCode,
                        onValueChange = { createCustomCode = it.uppercase() },
                        label = { Text("Custom User Code (optional, auto-generates PB-XXXX)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PbEmerald,
                            unfocusedBorderColor = PbCardBorder
                        )
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Pick Avatar Color",
                        style = MaterialTheme.typography.labelLarge,
                        color = PbTextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PbAvatarColors.forEach { (hex, col) ->
                            val isChosen = selectedColorHex == hex
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .border(
                                        width = if (isChosen) 3.dp else 0.dp,
                                        color = if (isChosen) Color.White else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColorHex = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isChosen) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = PbTextOnEmerald, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(PbEmerald)
                            .springPressClickable {
                                scope.launch {
                                    val res = onCreateAccount(
                                        createName,
                                        createPass,
                                        selectedColorHex,
                                        createCustomCode.takeIf { it.isNotBlank() }
                                    )
                                    res.onSuccess { created ->
                                        onShowToast("Account created! Your code is ${created.userId}")
                                        onDismiss()
                                    }.onFailure { err ->
                                        statusError = err.message ?: "Could not create account"
                                    }
                                }
                            }
                            .padding(vertical = 13.dp)
                            .testTag("create_account_submit_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Create Privacy-First Account",
                            style = MaterialTheme.typography.labelLarge,
                            color = PbTextOnEmerald,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                3 -> {
                    if (activeUserId == "GUEST") {
                        Text(
                            text = "You are currently in Guest Mode (GUEST). Switch to or create a personal PB-XXXX account to set or change a password.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PbTextSecondary
                        )
                    } else {
                        Text(
                            text = "Update password for $activeUserId",
                            style = MaterialTheme.typography.titleSmall,
                            color = PbEmerald
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = currentPass,
                            onValueChange = { currentPass = it },
                            label = { Text("Current Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newPass,
                            onValueChange = { newPass = it },
                            label = { Text("New Password (≥ 4 chars)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(50))
                            .background(PbEmerald)
                            .springPressClickable {
                                scope.launch {
                                    val res = onChangePassword(currentPass, newPass)
                                    res.onSuccess {
                                        onShowToast("Password updated for $activeUserId")
                                        onDismiss()
                                    }.onFailure { err ->
                                        statusError = err.message ?: "Password update failed"
                                    }
                                }
                            }
                            .padding(vertical = 13.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Update Password",
                                style = MaterialTheme.typography.labelLarge,
                                color = PbTextOnEmerald,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareTrackSheet(
    track: SongTrack,
    lyricsResult: LyricsResult?,
    onShowToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTheme by remember { mutableStateOf(ShareCardTheme.SPOTIFY_EMERALD) }
    var quoteText by remember { mutableStateOf("") }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(true) }

    val lyricSuggestions = remember(lyricsResult) {
        lyricsResult?.lines?.map { it.text }?.filter { it.length in 8..90 }?.take(12).orEmpty()
    }

    LaunchedEffect(track.id, selectedTheme, quoteText) {
        isRendering = true
        previewBitmap = ShareCardRenderer.renderTrackCardBitmap(
            context = context,
            track = track,
            theme = selectedTheme,
            lyricQuote = quoteText
        )
        isRendering = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PbElevatedCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("share_track_sheet")
        ) {
            Text(
                text = "Shareable Track & Lyric Card",
                style = MaterialTheme.typography.headlineMedium,
                color = PbTextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "High-res 1080×1350 portrait card ready for Instagram & WhatsApp",
                style = MaterialTheme.typography.bodySmall,
                color = PbTextMuted
            )

            Spacer(modifier = Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(4f / 5f)
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(18.dp))
                    .background(PbInteractiveSurface)
                    .border(1.dp, PbCardBorder, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Share Card Preview",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (isRendering) {
                    CircularProgressIndicator(color = PbEmerald)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Card Theme",
                style = MaterialTheme.typography.titleSmall,
                color = PbTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ShareCardTheme.entries) { theme ->
                    val active = selectedTheme == theme
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) PbEmerald else PbInteractiveSurface)
                            .border(1.dp, if (active) PbEmerald else PbCardBorder, RoundedCornerShape(50))
                            .clickable { selectedTheme = theme }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(theme.topColorHex))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = theme.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) PbTextOnEmerald else PbTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (lyricSuggestions.isNotEmpty()) {
                Text(
                    text = "Tap a Lyric Line to Feature",
                    style = MaterialTheme.typography.titleSmall,
                    color = PbTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lyricSuggestions) { line ->
                        val active = quoteText == line
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) PbEmeraldSubtle else PbInteractiveSurface)
                                .border(1.dp, if (active) PbEmerald else PbCardBorder, RoundedCornerShape(12.dp))
                                .clickable { quoteText = if (active) "" else line }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "“$line”",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (active) PbEmerald else PbTextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            OutlinedTextField(
                value = quoteText,
                onValueChange = { quoteText = it.take(120) },
                label = { Text("Lyric Quote or Custom Vibe Note (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PbEmerald,
                    unfocusedBorderColor = PbCardBorder
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1.2f)
                        .clip(RoundedCornerShape(50))
                        .background(PbEmerald)
                        .springPressClickable {
                            val bmp = previewBitmap ?: return@springPressClickable
                            scope.launch {
                                ShareCardRenderer.shareTrackCardViaIntent(context, bmp, track, quoteText)
                            }
                        }
                        .padding(vertical = 12.dp)
                        .testTag("share_card_intent_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = PbTextOnEmerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", style = MaterialTheme.typography.labelLarge, color = PbTextOnEmerald, fontWeight = FontWeight.ExtraBold)
                }

                Row(
                    modifier = Modifier
                        .weight(1.3f)
                        .clip(RoundedCornerShape(50))
                        .background(PbInteractiveSurface)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                        .springPressClickable {
                            val bmp = previewBitmap ?: return@springPressClickable
                            scope.launch {
                                val res = ShareCardRenderer.saveCardToGallery(context, bmp, track)
                                res.onSuccess {
                                    onShowToast("Saved to Gallery (Pictures/Auralis)")
                                }.onFailure {
                                    onShowToast("Could not save image to Gallery")
                                }
                            }
                        }
                        .padding(vertical = 12.dp)
                        .testTag("save_card_gallery_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = PbEmerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Gallery", style = MaterialTheme.typography.labelLarge, color = PbTextPrimary, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier
                        .weight(1.2f)
                        .clip(RoundedCornerShape(50))
                        .background(PbInteractiveSurface)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                        .springPressClickable {
                            ShareCardRenderer.copyCaptionToClipboard(context, track, quoteText)
                            onShowToast("Copied caption to clipboard")
                        }
                        .padding(vertical = 12.dp)
                        .testTag("copy_caption_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = PbTextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Caption", style = MaterialTheme.typography.labelLarge, color = PbTextPrimary, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackContextMenuSheet(
    track: SongTrack,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onShareTrackCard: () -> Unit,
    onDownloadOffline: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onNewPlaylistWithSong: () -> Unit,
    onGoToArtist: () -> Unit,
    onGoToAlbum: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PbElevatedCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .testTag("track_context_menu_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtworkWithFallback(
                    artworkUrl = track.artworkUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(10.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            ContextMenuRow(
                icon = Icons.Default.QueueMusic,
                label = "Play Next",
                onClick = {
                    onPlayNext()
                    onDismiss()
                }
            )
            ContextMenuRow(
                icon = Icons.Default.Add,
                label = "Add to Queue",
                onClick = {
                    onAddToQueue()
                    onDismiss()
                }
            )
            ContextMenuRow(
                icon = Icons.Default.Share,
                label = "Share Track Card",
                highlightEmerald = true,
                onClick = {
                    onDismiss()
                    onShareTrackCard()
                }
            )
            if (!track.isLocal) {
                ContextMenuRow(
                    icon = Icons.Default.Download,
                    label = "Download for Offline",
                    onClick = {
                        onDownloadOffline()
                        onDismiss()
                    }
                )
            }
            ContextMenuRow(
                icon = Icons.Default.PlaylistAdd,
                label = "Add to Playlist",
                onClick = {
                    onDismiss()
                    onAddToPlaylist()
                }
            )
            ContextMenuRow(
                icon = Icons.Default.Add,
                label = "New Playlist with Song",
                onClick = {
                    onDismiss()
                    onNewPlaylistWithSong()
                }
            )
            if (!track.isLocal) {
                ContextMenuRow(
                    icon = Icons.Default.Person,
                    label = "Go to Artist",
                    onClick = {
                        onDismiss()
                        onGoToArtist()
                    }
                )
                ContextMenuRow(
                    icon = Icons.Default.Album,
                    label = "Go to Album",
                    onClick = {
                        onDismiss()
                        onGoToAlbum()
                    }
                )
            }

            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
private fun ContextMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlightEmerald: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlightEmerald) PbEmeraldSubtle else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlightEmerald) PbEmerald else PbTextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (highlightEmerald) PbEmerald else PbTextPrimary,
            fontWeight = if (highlightEmerald) FontWeight.ExtraBold else FontWeight.SemiBold
        )
    }
}

@Composable
fun AddToPlaylistDialog(
    track: SongTrack,
    playlists: List<CustomPlaylistModel>,
    onSelectPlaylist: (CustomPlaylistModel) -> Unit,
    onCreateNewWithSong: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PbElevatedCard,
        title = {
            Text(
                text = "Add to Playlist",
                style = MaterialTheme.typography.titleLarge,
                color = PbTextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PbEmeraldSubtle)
                        .clickable {
                            onDismiss()
                            onCreateNewWithSong()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = PbEmerald)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "+ New Playlist with ${track.title}",
                        style = MaterialTheme.typography.titleSmall,
                        color = PbEmerald,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (playlists.isEmpty()) {
                    Text(
                        text = "No custom playlists yet. Tap above to create one!",
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextMuted
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(playlists, key = { it.playlistId }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PbInteractiveSurface)
                                    .clickable {
                                        onSelectPlaylist(pl)
                                        onDismiss()
                                    }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PbTextPrimary
                                )
                                Text(
                                    text = "${pl.songs.size} tracks",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = PbTextMuted
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = PbTextSecondary)
            }
        }
    )
}

@Composable
fun NewPlaylistWithTrackDialog(
    track: SongTrack,
    onCreate: (String, SongTrack) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("${track.artist.split(",").first()} Mix") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PbElevatedCard,
        title = {
            Text(
                text = "New Playlist with Song",
                style = MaterialTheme.typography.titleLarge,
                color = PbTextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column {
                Text(
                    text = "Starting with \"${track.title}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PbEmerald,
                        unfocusedBorderColor = PbCardBorder
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onCreate(name, track)
                    onDismiss()
                }
            ) {
                Text("Create", color = PbEmerald, fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = PbTextSecondary)
            }
        }
    )
}

@Composable
fun DuplicateTrackWarningDialog(
    prompt: DuplicateTrackPrompt,
    onSkipDuplicate: () -> Unit,
    onAddAnyway: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onSkipDuplicate,
        containerColor = PbElevatedCard,
        title = {
            Text(
                text = "Duplicate Track Detected",
                style = MaterialTheme.typography.titleLarge,
                color = PbTextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Text(
                text = "\"${prompt.track.title}\" by ${prompt.track.artist} is already in \"${prompt.playlistName}\". Would you like to skip it or add it anyway?",
                style = MaterialTheme.typography.bodyMedium,
                color = PbTextSecondary
            )
        },
        confirmButton = {
            TextButton(
                onClick = onAddAnyway,
                modifier = Modifier.testTag("duplicate_add_anyway_button")
            ) {
                Text("Add Anyway", color = PbEmerald, fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onSkipDuplicate,
                modifier = Modifier.testTag("duplicate_skip_button")
            ) {
                Text("Skip Duplicate", color = PbTextPrimary, fontWeight = FontWeight.Bold)
            }
        }
    )
}
