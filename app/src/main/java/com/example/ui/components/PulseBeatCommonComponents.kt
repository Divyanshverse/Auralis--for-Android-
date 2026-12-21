package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.UserAccountEntity
import com.example.model.SongTrack
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PbCardBorder
import com.example.ui.theme.PbDeepChrome
import com.example.ui.theme.PbElevatedCard
import com.example.ui.theme.PbEmerald
import com.example.ui.theme.PbFallbackEnd
import com.example.ui.theme.PbFallbackStart
import com.example.ui.theme.PbOfflineAmber
import com.example.ui.theme.PbSkeleton
import com.example.ui.theme.PbTextDim
import com.example.ui.theme.PbTextMuted
import com.example.ui.theme.PbTextOnEmerald
import com.example.ui.theme.PbTextPrimary
import com.example.ui.theme.PbTextSecondary
import com.example.ui.theme.parseAvatarColor

enum class FallbackIconType {
    MUSIC, USER, DISC
}

fun formatDurationMmSs(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%d:%02d".format(mins, secs)
}

fun formatMillisMmSs(millis: Long): String {
    val totalSec = (millis.coerceAtLeast(0L) / 1000L).toInt()
    return formatDurationMmSs(totalSec)
}

fun Modifier.springPressClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "press_scale"
    )
    this
        .scale(scale)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

@Composable
fun PulseBeatBrandIcon(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    Image(
        painter = painterResource(id = R.drawable.img_auralis_logo),
        contentDescription = stringResource(R.string.cd_pulsebeat_logo),
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
    )
}

@Composable
fun DivyanshverseMinimalBadge(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("divyanshverse_minimal_badge"),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_divyanshverse_logo),
            contentDescription = "© 2026 Divyanshverse · Open-Source & Free to Use",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .height(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(0.5.dp, PbCardBorder, RoundedCornerShape(12.dp))
        )
    }
}

@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barColor: Color = PbEmerald
) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val bar1 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.40f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(490, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_3"
    )

    Canvas(modifier = modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val barWidth = w * 0.22f
        val gap = (w - barWidth * 3f) / 2f
        val heights = if (isPlaying) {
            listOf(bar1 * h, bar2 * h, bar3 * h)
        } else {
            listOf(h * 0.35f, h * 0.55f, h * 0.30f)
        }
        heights.forEachIndexed { idx, bh ->
            val x = idx * (barWidth + gap)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, h - bh),
                size = androidx.compose.ui.geometry.Size(barWidth, bh),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun ArtworkWithFallback(
    artworkUrl: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    fallbackType: FallbackIconType = FallbackIconType.MUSIC
) {
    val fallbackBrush = Brush.linearGradient(listOf(PbFallbackStart, PbFallbackEnd))
    val iconVector = when (fallbackType) {
        FallbackIconType.MUSIC -> Icons.Default.MusicNote
        FallbackIconType.USER -> Icons.Default.Person
        FallbackIconType.DISC -> Icons.Default.Album
    }

    if (artworkUrl.isBlank()) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(fallbackBrush),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = iconVector,
                contentDescription = contentDescription,
                tint = PbTextDim,
                modifier = Modifier.fillMaxSize(0.45f)
            )
        }
    } else {
        SubcomposeAsyncImage(
            model = artworkUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
            loading = {
                PulsingSkeletonBox(modifier = Modifier.fillMaxSize(), shape = shape)
            },
            error = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(fallbackBrush),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = contentDescription,
                        tint = PbTextDim,
                        modifier = Modifier.fillMaxSize(0.45f)
                    )
                }
            }
        )
    }
}

@Composable
fun PulsingSkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    val infinite = rememberInfiniteTransition(label = "skeleton_pulse")
    val alpha by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(PbSkeleton.copy(alpha = alpha))
    )
}

@Composable
fun PulseBeatTopBar(
    hasDetailBack: Boolean,
    activeAccount: UserAccountEntity?,
    sleepRemainingSeconds: Int,
    isMasterAdmin: Boolean = false,
    onBackClick: () -> Unit,
    onOpenMasterAdminConsole: () -> Unit = {},
    onOpenFeedbackDialog: () -> Unit,
    onOpenSoundSheet: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onOpenAccountSheet: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        color = PbDeepChrome,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasDetailBack) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBackClick()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("top_bar_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = PbTextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                } else {
                    PulseBeatBrandIcon(size = 36.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                }

                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = stringResource(R.string.brand_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = PbTextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (sleepRemainingSeconds > 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(PbEmerald.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = formatDurationMmSs(sleepRemainingSeconds),
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = PbEmerald,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (isMasterAdmin) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenMasterAdminConsole()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("top_bar_master_admin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = "Master Admin Console",
                            tint = PbEmerald
                        )
                    }
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenFeedbackDialog()
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("top_bar_feedback_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RateReview,
                        contentDescription = stringResource(R.string.cd_feedback),
                        tint = PbEmerald
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSoundSheet()
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("top_bar_sound_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = stringResource(R.string.cd_sound_playback),
                        tint = PbTextSecondary
                    )
                }

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSettingsSheet()
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("top_bar_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.cd_settings),
                        tint = PbTextSecondary
                    )
                }

                // Profile Avatar Pill
                val avatarColor = parseAvatarColor(activeAccount?.avatarColorHex ?: "#1DB954")
                val initials = (activeAccount?.displayName ?: "Guest")
                    .trim()
                    .split(" ")
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercase() }
                    .ifBlank { "G" }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PbElevatedCard)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                        .springPressClickable { onOpenAccountSheet() }
                        .padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp)
                        .testTag("profile_avatar_pill"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(avatarColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.labelMedium,
                            color = PbTextOnEmerald,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = activeAccount?.userId ?: "GUEST",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = PbTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun OfflineStatusBanner(
    isOffline: Boolean,
    onRetryClick: () -> Unit
) {
    AnimatedVisibility(
        visible = isOffline,
        enter = slideInVertically() + fadeIn(),
        exit = slideOutVertically() + fadeOut()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PbOfflineAmber)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.offline_banner_message),
                style = MaterialTheme.typography.labelLarge,
                color = PbTextOnEmerald,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.15f))
                    .clickable { onRetryClick() }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
                    .testTag("offline_retry_button")
            ) {
                Text(
                    text = stringResource(R.string.action_retry),
                    style = MaterialTheme.typography.labelMedium,
                    color = PbTextOnEmerald,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
fun FloatingToastPill(
    message: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(PbElevatedCard)
                .border(1.dp, PbEmerald.copy(alpha = 0.4f), RoundedCornerShape(50))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(PbEmerald)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = PbTextPrimary
            )
        }
    }
}

@Composable
fun SongRowItem(
    track: SongTrack,
    isCurrentTrack: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean = false,
    indexNumber: Int? = null,
    showReorderControls: Boolean = false,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    onTrackClick: () -> Unit,
    onLikeClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isCurrentTrack) PbEmerald.copy(alpha = 0.10f) else Color.Transparent)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onTrackClick()
            }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("song_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (indexNumber != null) {
            Box(
                modifier = Modifier.width(28.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (isCurrentTrack) {
                    AnimatedEqualizerBars(isPlaying = isPlaying)
                } else {
                    Text(
                        text = "%02d".format(indexNumber),
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        color = PbTextDim
                    )
                }
            }
        }

        Box(contentAlignment = Alignment.Center) {
            ArtworkWithFallback(
                artworkUrl = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.size(50.dp),
                shape = RoundedCornerShape(10.dp)
            )
            if (isCurrentTrack && indexNumber == null) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedEqualizerBars(isPlaying = isPlaying)
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isCurrentTrack) PbEmerald else PbTextPrimary,
                    fontWeight = if (isCurrentTrack) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isDownloaded || track.isLocal) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.DownloadDone,
                        contentDescription = "Available Offline",
                        tint = PbEmerald,
                        modifier = Modifier.size(15.dp)
                    )
                } else if (isDownloading) {
                    Spacer(modifier = Modifier.width(6.dp))
                    CircularProgressIndicator(
                        color = PbEmerald,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = PbTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (track.durationSec > 0) {
                    Text(
                        text = " · ${formatDurationMmSs(track.durationSec)}",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = PbTextDim
                    )
                }
            }
        }

        if (showReorderControls) {
            IconButton(
                onClick = { onMoveUp?.invoke() },
                enabled = canMoveUp,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = "Move Up",
                    tint = if (canMoveUp) PbTextSecondary else PbTextDim.copy(alpha = 0.3f),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = { onMoveDown?.invoke() },
                enabled = canMoveDown,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowDownward,
                    contentDescription = "Move Down",
                    tint = if (canMoveDown) PbTextSecondary else PbTextDim.copy(alpha = 0.3f),
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onLikeClick()
                },
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = stringResource(R.string.action_like),
                    tint = if (isLiked) PbEmerald else PbTextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onMoreClick()
            },
            modifier = Modifier
                .size(42.dp)
                .testTag("song_more_${track.id}")
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "Track Options",
                tint = PbTextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
