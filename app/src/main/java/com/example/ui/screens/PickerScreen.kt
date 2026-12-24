package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DataUiState
import com.example.data.Member
import com.example.data.PickMode
import com.example.data.PickerStageState
import com.example.data.SelectionResult
import com.example.data.ValidationBounds
import com.example.ui.components.DutyCountBadge
import com.example.ui.components.ErrorCard
import com.example.ui.components.MemberAvatar
import com.example.ui.theme.ChalkForest
import com.example.ui.theme.ChalkForestDeep
import com.example.ui.theme.ChalkMarigold
import com.example.ui.theme.ChalkMint
import com.example.ui.theme.ChalkTerracotta
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val AI_PROMPT_PRESETS = listOf(
    "Ưu tiên bạn lâu chưa trực",
    "Lời dẫn MC hài hước",
    "Hôm nay trời mưa, chọn bạn nhanh nhẹn",
    "Xét kỹ ghi chú từng bạn"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PickerScreen(
    membersState: DataUiState<List<Member>>,
    pickMode: PickMode,
    pickCount: Int,
    fairnessBoost: Boolean,
    aiPrompt: String,
    selectedGroup: String?,
    pickerStage: PickerStageState,
    isMutating: Boolean,
    onSelectMode: (PickMode) -> Unit,
    onChangePickCount: (Int) -> Unit,
    onToggleFairnessBoost: (Boolean) -> Unit,
    onChangeAiPrompt: (String) -> Unit,
    onSelectGroup: (String?) -> Unit,
    onStartPick: (skipCurrent: Boolean) -> Unit,
    onConfirmSelection: () -> Unit,
    onNavigateToRoster: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val allMembers = (membersState as? DataUiState.Success)?.data.orEmpty()
    val groups = allMembers.mapNotNull { it.groupTag.takeIf { g -> g.isNotBlank() } }.distinct().sorted()
    val eligibleMembers = allMembers.filter { it.present && (selectedGroup == null || it.groupTag == selectedGroup) }
    val zeroDutyCount = eligibleMembers.count { it.dutyCount == 0L }
    val isBusy = pickerStage is PickerStageState.Spinning || pickerStage is PickerStageState.ThinkingAi

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (membersState is DataUiState.Error) {
                ErrorCard(message = membersState.message)
            }

            // Quick status counters strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatPillCard(
                    label = "Có mặt",
                    value = "${eligibleMembers.size}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatPillCard(
                    label = "Tổng lớp",
                    value = "${allMembers.size}",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                StatPillCard(
                    label = "Chưa trực",
                    value = "$zeroDutyCount",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }

            // Mode segmented switch (Ngẫu nhiên vs AI chọn)
            ModeSelectorBar(
                selectedMode = pickMode,
                onSelectMode = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectMode(it)
                }
            )

            // Interactive Chalkboard Reveal Stage
            ChalkboardStageCard(
                stage = pickerStage,
                pickMode = pickMode,
                eligibleCount = eligibleMembers.size,
                allCount = allMembers.size,
                isMutating = isMutating,
                onConfirm = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirmSelection()
                },
                onReroll = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onStartPick(false)
                },
                onSkip = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onStartPick(true)
                },
                onNavigateToRoster = onNavigateToRoster
            )

            // Primary Draw CTA Button
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onStartPick(false)
                },
                enabled = !isBusy && eligibleMembers.isNotEmpty(),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (pickMode == PickMode.AI) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    contentColor = if (pickMode == PickMode.AI) {
                        MaterialTheme.colorScheme.onSecondary
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("pick_action_button")
            ) {
                when (pickerStage) {
                    is PickerStageState.Spinning -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Đang quay chọn...",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    is PickerStageState.ThinkingAi -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onSecondary,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "AI đang suy nghĩ...",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    else -> {
                        Icon(
                            imageVector = if (pickMode == PickMode.AI) Icons.Rounded.AutoAwesome else Icons.Rounded.Casino,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (pickMode == PickMode.AI) {
                                stringResource(R.string.btn_ai_pick)
                            } else {
                                stringResource(R.string.btn_spin)
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            // Pick configuration card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Number of people stepper
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Số người trực bảng",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Chọn từ 1 đến ${ValidationBounds.MAX_PICK_COUNT} bạn",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { onChangePickCount(pickCount - 1) },
                                enabled = pickCount > 1 && !isBusy,
                                modifier = Modifier.testTag("decrease_pick_count")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = stringResource(R.string.cd_decrease_count)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "$pickCount",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                            IconButton(
                                onClick = { onChangePickCount(pickCount + 1) },
                                enabled = pickCount < ValidationBounds.MAX_PICK_COUNT && !isBusy,
                                modifier = Modifier.testTag("increase_pick_count")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.cd_increase_count)
                                )
                            }
                        }
                    }

                    // Group filter chips (shown when groups exist)
                    if (groups.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Groups,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Lọc theo tổ / nhóm",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedGroup == null,
                                    onClick = { onSelectGroup(null) },
                                    label = { Text("Cả lớp") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                                groups.forEach { group ->
                                    FilterChip(
                                        selected = selectedGroup == group,
                                        onClick = { onSelectGroup(if (selectedGroup == group) null else group) },
                                        label = { Text(group) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Mode-specific settings
                    AnimatedContent(
                        targetState = pickMode,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                        label = "mode_options"
                    ) { mode ->
                        if (mode == PickMode.RANDOM) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Balance,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Ưu tiên bạn ít trực",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Tăng xác suất cho người có số lượt thấp hơn",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = fairnessBoost,
                                    onCheckedChange = onToggleFairnessBoost,
                                    modifier = Modifier.testTag("fairness_boost_switch")
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = aiPrompt,
                                    onValueChange = onChangeAiPrompt,
                                    label = { Text("Yêu cầu thêm cho AI (không bắt buộc)") },
                                    placeholder = { Text("VD: Chọn 2 bạn nhanh nhẹn, kể chuyện vui...") },
                                    minLines = 2,
                                    maxLines = 3,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                                        focusedLabelColor = MaterialTheme.colorScheme.secondary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_prompt_input")
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    AI_PROMPT_PRESETS.forEach { preset ->
                                        SuggestionChip(
                                            onClick = { onChangeAiPrompt(preset) },
                                            label = {
                                                Text(
                                                    text = preset,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatPillCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ModeSelectorBar(
    selectedMode: PickMode,
    onSelectMode: (PickMode) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PickMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                val bgColor = when {
                    isSelected && mode == PickMode.AI -> MaterialTheme.colorScheme.secondaryContainer
                    isSelected -> MaterialTheme.colorScheme.surface
                    else -> Color.Transparent
                }
                val contentColor = when {
                    isSelected && mode == PickMode.AI -> MaterialTheme.colorScheme.onSecondaryContainer
                    isSelected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectMode(mode) }
                        .testTag(if (mode == PickMode.AI) "mode_ai_tab" else "mode_random_tab"),
                    shape = RoundedCornerShape(12.dp),
                    color = bgColor,
                    shadowElevation = if (isSelected) 2.dp else 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (mode == PickMode.AI) Icons.Rounded.AutoAwesome else Icons.Rounded.Casino,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = mode.labelVi,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = contentColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChalkboardStageCard(
    stage: PickerStageState,
    pickMode: PickMode,
    eligibleCount: Int,
    allCount: Int,
    isMutating: Boolean,
    onConfirm: () -> Unit,
    onReroll: () -> Unit,
    onSkip: () -> Unit,
    onNavigateToRoster: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "chalk_sparkle")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(ChalkForest, ChalkForestDeep)
                )
            )
    ) {
        // Decorative dashed chalk frame & atmospheric sparkles
        Canvas(modifier = Modifier.matchParentSize()) {
            val inset = 12.dp.toPx()
            drawRoundRect(
                color = Color.White.copy(alpha = 0.22f),
                topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                )
            )

            // Ambient chalk dust sparkles
            if (stage is PickerStageState.ThinkingAi || stage is PickerStageState.Revealed) {
                val sparkColors = listOf(ChalkMarigold, ChalkMint, ChalkTerracotta, Color.White)
                val count = if (stage is PickerStageState.Revealed) 14 else 10
                for (i in 0 until count) {
                    val angle = (i.toFloat() / count) * 2f * PI.toFloat() + pulse * 0.6f
                    val rx = size.width * 0.42f
                    val ry = size.height * 0.36f
                    val x = size.width / 2f + cos(angle) * rx
                    val y = size.height / 2f + sin(angle) * ry
                    drawCircle(
                        color = sparkColors[i % sparkColors.size].copy(
                            alpha = if (stage is PickerStageState.ThinkingAi) 0.35f + pulse * 0.55f else 0.55f
                        ),
                        radius = (3f + (i % 3) * 2f),
                        center = Offset(x, y)
                    )
                }
            }
        }

        // Foreground stage content
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            when (stage) {
                is PickerStageState.Idle -> {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Icon(
                            imageVector = if (pickMode == PickMode.AI) Icons.Rounded.AutoAwesome else Icons.Rounded.Casino,
                            contentDescription = null,
                            tint = if (pickMode == PickMode.AI) ChalkMarigold else ChalkMint,
                            modifier = Modifier
                                .padding(16.dp)
                                .size(34.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = when {
                            allCount == 0 -> "Lớp chưa có danh sách"
                            eligibleCount == 0 -> "Không có bạn nào có mặt"
                            pickMode == PickMode.AI -> "Sẵn sàng để AI đề xuất!"
                            else -> "Sẵn sàng quay chọn!"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            allCount == 0 -> "Thêm tên các bạn trong tab Danh sách để bắt đầu chọn người trực bảng."
                            eligibleCount == 0 -> "Hãy bật trạng thái Có mặt cho ít nhất 1 bạn."
                            pickMode == PickMode.AI -> "AI sẽ cân nhắc số lượt đã trực, lịch sử và yêu cầu riêng của bạn."
                            else -> "$eligibleCount bạn đang sẵn sàng trên bảng quay."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                    if (allCount == 0) {
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = onNavigateToRoster,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ChalkMarigold,
                                contentColor = ChalkForestDeep
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("empty_go_roster_button")
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Thêm danh sách lớp", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                is PickerStageState.Spinning -> {
                    Text(
                        text = "Vòng quay đang chọn...",
                        style = MaterialTheme.typography.labelLarge,
                        color = ChalkMint
                    )
                    Spacer(Modifier.height(16.dp))
                    AnimatedContent(
                        targetState = stage.previewName,
                        transitionSpec = {
                            fadeIn(tween(50)) togetherWith fadeOut(tween(50))
                        },
                        label = "spin_name"
                    ) { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Đang xáo trộn danh sách...",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }

                is PickerStageState.ThinkingAi -> {
                    Surface(
                        shape = CircleShape,
                        color = ChalkMarigold.copy(alpha = 0.18f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(34.dp),
                                color = ChalkMarigold,
                                strokeWidth = 3.dp
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "MC AI đang cân nhắc...",
                        style = MaterialTheme.typography.headlineSmall,
                        color = ChalkMarigold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Đang xem số lượt đã trực, ghi chú và yêu cầu của bạn.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.82f),
                        textAlign = TextAlign.Center
                    )
                }

                is PickerStageState.Error -> {
                    Text(
                        text = "Chưa chọn được",
                        style = MaterialTheme.typography.titleLarge,
                        color = ChalkTerracotta,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stage.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f),
                        textAlign = TextAlign.Center
                    )
                }

                is PickerStageState.Revealed -> {
                    RevealedResultContent(
                        result = stage.result,
                        isMutating = isMutating,
                        onConfirm = onConfirm,
                        onReroll = onReroll,
                        onSkip = onSkip
                    )
                }
            }
        }
    }
}

@Composable
private fun RevealedResultContent(
    result: SelectionResult,
    isMutating: Boolean,
    onConfirm: () -> Unit,
    onReroll: () -> Unit,
    onSkip: () -> Unit
) {
    AnimatedVisibility(
        visible = true,
        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (result.pickMode == PickMode.AI) {
                    ChalkMarigold.copy(alpha = 0.22f)
                } else {
                    ChalkMint.copy(alpha = 0.22f)
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (result.pickMode == PickMode.AI) Icons.Rounded.AutoAwesome else Icons.Rounded.Casino,
                        contentDescription = null,
                        tint = if (result.pickMode == PickMode.AI) ChalkMarigold else ChalkMint,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = result.headline.ifEmpty { "Kết quả chọn hôm nay" },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (result.pickMode == PickMode.AI) ChalkMarigold else ChalkMint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                result.members.forEach { member ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MemberAvatar(name = member.name, size = 42.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = member.name,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (member.groupTag.isNotBlank() || member.note.isNotBlank()) {
                                    Text(
                                        text = listOf(member.groupTag, member.note)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            DutyCountBadge(count = member.dutyCount)
                        }
                    }
                }
            }

            if (result.reason.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = "“${result.reason}”",
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        color = Color.White.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            if (result.confirmed) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ChalkMint.copy(alpha = 0.22f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = ChalkMint,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Đã ghi nhận vào lịch sử trực bảng",
                            style = MaterialTheme.typography.labelLarge,
                            color = ChalkMint
                        )
                    }
                }
            } else {
                Button(
                    onClick = onConfirm,
                    enabled = !isMutating,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChalkMint,
                        contentColor = ChalkForestDeep
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("confirm_selection_button")
                ) {
                    if (isMutating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = ChalkForestDeep,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.btn_confirm),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    TextButton(
                        onClick = onReroll,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                        modifier = Modifier.testTag("reroll_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_reroll))
                    }
                    OutlinedButton(
                        onClick = onSkip,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ChalkMarigold),
                        modifier = Modifier.testTag("skip_button")
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Bỏ qua hôm nay")
                    }
                }
            }
        }
    }
}
