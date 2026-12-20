package com.bgstudio.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bgstudio.app.domain.AdjustmentParams
import com.bgstudio.app.domain.CanvasFillMode
import com.bgstudio.app.domain.CropAspectMode
import com.bgstudio.app.domain.CropParams
import com.bgstudio.app.domain.UpscaleModel
import com.bgstudio.app.domain.WallpaperPreset
import com.bgstudio.app.ui.theme.StudioOutline
import com.bgstudio.app.ui.theme.StudioPrimary
import com.bgstudio.app.ui.theme.StudioPrimaryContainer
import com.bgstudio.app.ui.theme.StudioSecondary
import com.bgstudio.app.ui.theme.StudioSurfaceElevated
import com.bgstudio.app.ui.theme.StudioSurfaceHigh
import com.bgstudio.app.ui.theme.StudioTextPrimary
import com.bgstudio.app.ui.theme.StudioTextSecondary
import kotlin.math.roundToInt

@Composable
fun PresetsPanel(
    presets: List<WallpaperPreset>,
    activePresetId: String?,
    onApplyPreset: (WallpaperPreset) -> Unit,
    onSavePreset: (String) -> Unit,
    onDeletePreset: (WallpaperPreset) -> Unit
) {
    var showSaveDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "壁纸风格预设",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = StudioTextPrimary
            )
            TextButton(
                onClick = { showSaveDialog = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = StudioPrimary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("存为预设", color = StudioPrimary, fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 6.dp)
        ) {
            items(presets, key = { it.id }) { preset ->
                val selected = preset.id == activePresetId
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) StudioPrimaryContainer else StudioSurfaceElevated)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) StudioPrimary else StudioOutline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onApplyPreset(preset) }
                        .padding(10.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = StudioTextPrimary,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            if (!preset.isBuiltIn) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "删除预设",
                                    tint = StudioTextSecondary,
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable { onDeletePreset(preset) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preset.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary,
                            maxLines = 2,
                            lineHeight = 13.sp
                        )
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("保存当前调色参数") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("例如：我的暗黑桌面") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSavePreset(name)
                        showSaveDialog = false
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
fun AdjustPanel(
    adjustments: AdjustmentParams,
    onUpdate: ((AdjustmentParams) -> AdjustmentParams) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        StudioSliderRow(
            label = "暗色遮罩 (最稳压暗)",
            value = adjustments.dimAlpha,
            valueRange = 0f..0.85f,
            displayValue = "${(adjustments.dimAlpha * 100).roundToInt()}%",
            onValueChange = { v -> onUpdate { it.copy(dimAlpha = v) } },
            onReset = { onUpdate { it.copy(dimAlpha = 0f) } }
        )
        StudioSliderRow(
            label = "四周暗角 (突出中心人物)",
            value = adjustments.vignetteAlpha,
            valueRange = 0f..0.90f,
            displayValue = "${(adjustments.vignetteAlpha * 100).roundToInt()}%",
            onValueChange = { v -> onUpdate { it.copy(vignetteAlpha = v) } },
            onReset = { onUpdate { it.copy(vignetteAlpha = 0f) } }
        )
        StudioSliderRow(
            label = "亮度",
            value = adjustments.brightness,
            valueRange = -0.55f..0.35f,
            displayValue = "${(adjustments.brightness * 100).roundToInt()}",
            onValueChange = { v -> onUpdate { it.copy(brightness = v) } },
            onReset = { onUpdate { it.copy(brightness = 0f) } }
        )
        StudioSliderRow(
            label = "对比度 (拉低更灰柔)",
            value = adjustments.contrast,
            valueRange = 0.45f..1.5f,
            displayValue = "${(adjustments.contrast * 100).roundToInt()}%",
            onValueChange = { v -> onUpdate { it.copy(contrast = v) } },
            onReset = { onUpdate { it.copy(contrast = 1f) } }
        )
        StudioSliderRow(
            label = "饱和度 (拉低防刺眼)",
            value = adjustments.saturation,
            valueRange = 0f..1.5f,
            displayValue = "${(adjustments.saturation * 100).roundToInt()}%",
            onValueChange = { v -> onUpdate { it.copy(saturation = v) } },
            onReset = { onUpdate { it.copy(saturation = 1f) } }
        )
        StudioSliderRow(
            label = "色温 (冷 ← → 暖)",
            value = adjustments.temperature,
            valueRange = -0.5f..0.5f,
            displayValue = when {
                adjustments.temperature > 0.02f -> "暖 +${(adjustments.temperature * 100).roundToInt()}"
                adjustments.temperature < -0.02f -> "冷 ${(adjustments.temperature * 100).roundToInt()}"
                else -> "标准"
            },
            onValueChange = { v -> onUpdate { it.copy(temperature = v) } },
            onReset = { onUpdate { it.copy(temperature = 0f) } }
        )
        StudioSliderRow(
            label = "顶部渐变压暗 (时间/状态栏)",
            value = adjustments.topGradientAlpha,
            valueRange = 0f..0.95f,
            displayValue = "${(adjustments.topGradientAlpha * 100).roundToInt()}%",
            onValueChange = { v -> onUpdate { it.copy(topGradientAlpha = v) } },
            onReset = { onUpdate { it.copy(topGradientAlpha = 0f) } }
        )
        if (adjustments.topGradientAlpha > 0.02f) {
            StudioSliderRow(
                label = "  ↳ 顶部渐变范围",
                value = adjustments.topGradientHeight,
                valueRange = 0.1f..0.6f,
                displayValue = "${(adjustments.topGradientHeight * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(topGradientHeight = v) } },
                onReset = { onUpdate { it.copy(topGradientHeight = 0.28f) } }
            )
        }
        StudioSliderRow(
            label = "底部渐变压暗 (Dock 栏)",
            value = adjustments.bottomGradientAlpha,
            valueRange = 0f..0.95f,
            displayValue = "${(adjustments.bottomGradientAlpha * 100).roundToInt()}%",
            onValueChange = { v -> onUpdate { it.copy(bottomGradientAlpha = v) } },
            onReset = { onUpdate { it.copy(bottomGradientAlpha = 0f) } }
        )
        if (adjustments.bottomGradientAlpha > 0.02f) {
            StudioSliderRow(
                label = "  ↳ 底部渐变范围",
                value = adjustments.bottomGradientHeight,
                valueRange = 0.1f..0.6f,
                displayValue = "${(adjustments.bottomGradientHeight * 100).roundToInt()}%",
                onValueChange = { v -> onUpdate { it.copy(bottomGradientHeight = v) } },
                onReset = { onUpdate { it.copy(bottomGradientHeight = 0.25f) } }
            )
        }
        StudioSliderRow(
            label = "轻微高斯模糊",
            value = adjustments.blurRadius,
            valueRange = 0f..22f,
            displayValue = "${adjustments.blurRadius.roundToInt()}px",
            onValueChange = { v -> onUpdate { it.copy(blurRadius = v) } },
            onReset = { onUpdate { it.copy(blurRadius = 0f) } }
        )
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextSecondary
            )
            Text(
                text = displayValue,
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextPrimary,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable(onClick = onReset)
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp),
            colors = SliderDefaults.colors(
                thumbColor = StudioPrimary,
                activeTrackColor = StudioPrimary,
                inactiveTrackColor = StudioSurfaceHigh
            )
        )
    }
}

@Composable
fun CropPanel(
    crop: CropParams,
    deviceRatioText: String,
    onAspectModeChange: (CropAspectMode) -> Unit,
    onFillModeChange: (CanvasFillMode) -> Unit,
    onRotate90: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onResetCrop: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Aspect Ratio Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "屏幕比例 ($deviceRatioText)",
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextSecondary
            )
            Text(
                text = "可在画布双指缩放与拖动",
                style = MaterialTheme.typography.labelSmall,
                color = StudioSecondary
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(CropAspectMode.entries) { mode ->
                val selected = crop.aspectMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onAspectModeChange(mode) },
                    label = { Text(mode.label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioPrimaryContainer,
                        selectedLabelColor = StudioTextPrimary,
                        containerColor = StudioSurfaceElevated,
                        labelColor = StudioTextSecondary
                    )
                )
            }
        }

        // Row 2: Canvas Extension Mode (clean dedicated row, zero overlap)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "延展模式",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CanvasFillMode.entries.forEach { fill ->
                    val selected = crop.fillMode == fill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) StudioPrimaryContainer else StudioSurfaceElevated)
                            .border(
                                1.dp,
                                if (selected) StudioPrimary else StudioOutline.copy(alpha = 0.45f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onFillModeChange(fill) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = fill.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) StudioTextPrimary else StudioTextSecondary
                        )
                    }
                }
            }
        }

        // Row 3: Transform Controls (evenly spaced, crisp icon + label pills)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioOutline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onRotate90)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Rounded.RotateRight, null, tint = StudioTextPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("旋转 90°", fontSize = 12.sp, color = StudioTextPrimary)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (crop.flipHorizontal) StudioPrimaryContainer else StudioSurfaceElevated)
                    .border(
                        1.dp,
                        if (crop.flipHorizontal) StudioPrimary else StudioOutline.copy(alpha = 0.4f),
                        RoundedCornerShape(12.dp)
                    )
                    .clickable(onClick = onFlipHorizontal)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Flip, null, tint = StudioTextPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("水平镜像", fontSize = 12.sp, color = StudioTextPrimary)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioOutline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onResetCrop)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Refresh, null, tint = StudioTextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("重置构图", fontSize = 12.sp, color = StudioTextSecondary)
            }
        }
    }
}

@Composable
fun UpscalePanel(
    selectedModel: UpscaleModel,
    activeModel: UpscaleModel?,
    sourceResolution: String,
    predictedResolution: String,
    isCappedByLimit: Boolean,
    upscaledResolution: String?,
    telemetry: String?,
    useVulkanGpu: Boolean,
    tilePreset: UpscaleTilePreset,
    maxOutputCap: UpscaleMaxCap,
    isUpscaling: Boolean,
    progress: Float,
    showCompare: Boolean,
    onSelectModel: (UpscaleModel) -> Unit,
    onSetUseVulkan: (Boolean) -> Unit,
    onSetTilePreset: (UpscaleTilePreset) -> Unit,
    onSetMaxOutputCap: (UpscaleMaxCap) -> Unit,
    onRunUpscale: () -> Unit,
    onCancelUpscale: () -> Unit,
    onToggleCompare: () -> Unit,
    onSaveUpscaledRaw: () -> Unit,
    onClearUpscaled: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(262.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Prominent Resolution & Status Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(StudioSurfaceElevated)
                .border(
                    width = 1.dp,
                    color = if (upscaledResolution != null) Color(0xFF34D399).copy(alpha = 0.5f)
                    else StudioOutline.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = when {
                        upscaledResolution != null -> "超分后实际分辨率"
                        isCappedByLimit -> "预计输出 (受 ${maxOutputCap.label} 上限约束)"
                        else -> "预计输出分辨率 (完整 ${selectedModel.scale}x)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCappedByLimit && upscaledResolution == null) Color(0xFFFBBF24) else StudioTextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = sourceResolution,
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextSecondary
                    )
                    Text(
                        text = "  →  ",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextSecondary
                    )
                    Text(
                        text = upscaledResolution ?: predictedResolution,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (upscaledResolution != null) Color(0xFF34D399) else StudioPrimary
                    )
                }
            }
            if (telemetry != null) {
                Text(
                    text = telemetry,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = StudioSecondary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(StudioSecondary.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            } else {
                Text(
                    text = "${selectedModel.scale}x 放大",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = StudioPrimary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(StudioPrimary.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // Model selector cards
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(UpscaleModel.entries) { model ->
                val selected = model == selectedModel
                val isApplied = model == activeModel
                Column(
                    modifier = Modifier
                        .width(156.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) StudioPrimaryContainer else StudioSurfaceElevated)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) StudioPrimary else StudioOutline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable(enabled = !isUpscaling) { onSelectModel(model) }
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = model.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = StudioTextPrimary,
                            maxLines = 1
                        )
                        if (isApplied) {
                            Text(
                                text = "已生效",
                                fontSize = 10.sp,
                                color = Color(0xFF34D399),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = model.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Compute Backend & Tile Size Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Backend toggle: Vulkan GPU vs CPU
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniOptionChip(
                    label = "Vulkan GPU",
                    selected = useVulkanGpu,
                    enabled = !isUpscaling,
                    onClick = { onSetUseVulkan(true) }
                )
                MiniOptionChip(
                    label = "CPU 多核",
                    selected = !useVulkanGpu,
                    enabled = !isUpscaling,
                    onClick = { onSetUseVulkan(false) }
                )
            }

            // Tile mode toggle: Low Mem / Balanced / Fast
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                UpscaleTilePreset.entries.forEach { preset ->
                    MiniOptionChip(
                        label = preset.label,
                        selected = tilePreset == preset,
                        enabled = !isUpscaling,
                        onClick = { onSetTilePreset(preset) }
                    )
                }
            }
        }

        // Max Output Resolution Cap Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "输出上限",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UpscaleMaxCap.entries.forEach { cap ->
                    MiniOptionChip(
                        label = cap.label,
                        selected = maxOutputCap == cap,
                        enabled = !isUpscaling,
                        onClick = { onSetMaxOutputCap(cap) }
                    )
                }
            }
        }

        if (isUpscaling) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "正在使用 ${selectedModel.displayName} 离线推理...",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioPrimary
                        )
                        Text(
                            text = "${(progress * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextPrimary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0.02f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = StudioPrimary,
                        trackColor = StudioSurfaceHigh
                    )
                }
                OutlinedButton(
                    onClick = onCancelUpscale,
                    modifier = Modifier.height(36.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Text("取消", fontSize = 12.sp, color = StudioTextPrimary)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRunUpscale,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioPrimary)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (upscaledResolution != null) "重新超分 (${selectedModel.scale}x)" else "开始变清晰 (${selectedModel.scale}x)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
                if (upscaledResolution != null) {
                    OutlinedButton(
                        onClick = onToggleCompare,
                        modifier = Modifier.height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Compare,
                            null,
                            tint = if (showCompare) StudioSecondary else StudioTextPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (showCompare) "关对比" else "对比",
                            fontSize = 12.sp,
                            color = if (showCompare) StudioSecondary else StudioTextPrimary
                        )
                    }
                    IconButton(
                        onClick = onSaveUpscaledRaw,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(StudioSurfaceElevated)
                    ) {
                        Icon(Icons.Rounded.SaveAlt, "保存超分原画", tint = Color(0xFF34D399))
                    }
                    IconButton(
                        onClick = onClearUpscaled,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(StudioSurfaceElevated)
                    ) {
                        Icon(Icons.Rounded.Restore, "还原原图", tint = StudioTextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) StudioPrimaryContainer else StudioSurfaceElevated)
            .border(
                width = 1.dp,
                color = if (selected) StudioPrimary else StudioOutline.copy(alpha = 0.45f),
                shape = RoundedCornerShape(9.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) StudioTextPrimary else StudioTextSecondary
        )
    }
}
