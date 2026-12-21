package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DiscoveryLanguage
import com.example.model.DiscoveryMood
import com.example.ui.components.springPressClickable
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PbCardBorder
import com.example.ui.theme.PbElevatedCard
import com.example.ui.theme.PbEmerald
import com.example.ui.theme.PbEmeraldSubtle
import com.example.ui.theme.PbInteractiveSurface
import com.example.ui.theme.PbTextMuted
import com.example.ui.theme.PbTextOnEmerald
import com.example.ui.theme.PbTextPrimary
import com.example.ui.theme.PbTextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TastePickerSheet(
    initialLanguages: Set<String>,
    initialMoods: Set<String>,
    onApply: (Set<String>, Set<String>) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedLangs by remember(initialLanguages) { mutableStateOf(initialLanguages) }
    var selectedMoods by remember(initialMoods) { mutableStateOf(initialMoods) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PbElevatedCard,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag("taste_picker_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PbEmeraldSubtle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Customize Taste",
                            tint = PbEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Tune Your Taste",
                            style = MaterialTheme.typography.titleLarge,
                            color = PbTextPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Steer your daily mixes, radios & Discover Weekly",
                            style = MaterialTheme.typography.bodySmall,
                            color = PbTextMuted
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("taste_picker_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = PbTextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LANGUAGES & SCENES",
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PbEmerald
                )
                Text(
                    text = if (selectedLangs.isEmpty()) "Balanced mix" else "${selectedLangs.size} selected",
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = PbTextMuted
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DiscoveryLanguage.entries.forEach { lang ->
                    val isSelected = lang.key in selectedLangs
                    TasteModalChip(
                        label = lang.label,
                        isSelected = isSelected,
                        onClick = {
                            selectedLangs = if (isSelected) selectedLangs - lang.key else selectedLangs + lang.key
                        },
                        testTag = "taste_modal_lang_${lang.key}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MOODS & ACTIVITIES",
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PbEmerald
                )
                Text(
                    text = if (selectedMoods.isEmpty()) "All moods" else "${selectedMoods.size} selected",
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = PbTextMuted
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DiscoveryMood.entries.forEach { mood ->
                    val isSelected = mood.key in selectedMoods
                    TasteModalChip(
                        label = mood.label,
                        isSelected = isSelected,
                        onClick = {
                            selectedMoods = if (isSelected) selectedMoods - mood.key else selectedMoods + mood.key
                        },
                        testTag = "taste_modal_mood_${mood.key}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(PbInteractiveSurface)
                        .border(1.dp, PbCardBorder, RoundedCornerShape(50))
                        .springPressClickable {
                            selectedLangs = emptySet()
                            selectedMoods = emptySet()
                            onClear()
                        }
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .testTag("taste_picker_reset_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLarge,
                        color = PbTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(PbEmerald)
                        .springPressClickable { onApply(selectedLangs, selectedMoods) }
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .testTag("taste_picker_apply_button"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = PbTextOnEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Update My Feed",
                        style = MaterialTheme.typography.labelLarge,
                        color = PbTextOnEmerald,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun TasteModalChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) PbEmerald else PbInteractiveSurface,
        animationSpec = tween(220),
        label = "taste_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) PbEmerald else PbCardBorder,
        animationSpec = tween(220),
        label = "taste_chip_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) PbTextOnEmerald else PbTextPrimary,
        animationSpec = tween(220),
        label = "taste_chip_text"
    )

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .springPressClickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = PbTextOnEmerald,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
        )
    }
}
