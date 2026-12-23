package com.bgstudio.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bgstudio.app.domain.PreviewOverlayMode
import com.bgstudio.app.ui.theme.StudioOutline
import com.bgstudio.app.ui.theme.StudioPrimary
import com.bgstudio.app.ui.theme.StudioSecondary
import com.bgstudio.app.ui.theme.StudioSurface
import com.bgstudio.app.ui.theme.StudioSurfaceElevated
import com.bgstudio.app.ui.theme.StudioTextPrimary
import com.bgstudio.app.ui.theme.StudioTextSecondary
import com.bgstudio.app.ui.util.StudioHaptics

@Composable
internal fun EditorTopBar(
    previewOverlay: PreviewOverlayMode,
    isHoldingOriginal: Boolean,
    canApply: Boolean,
    onBack: () -> Unit,
    onCyclePreviewOverlay: () -> Unit,
    onHoldOriginalChange: (Boolean) -> Unit,
    onApplyClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                tint = StudioTextPrimary,
                modifier = Modifier.size(21.dp)
            )
        }

        // Simulated Preview Mode Toggle Pill
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioOutline.copy(alpha = 0.6f), CircleShape)
                    .clickable(onClick = onCyclePreviewOverlay)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Smartphone,
                    contentDescription = null,
                    tint = StudioSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = previewOverlay.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioTextPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Dedicated Hold-to-Compare Original button
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (isHoldingOriginal) StudioPrimary.copy(alpha = 0.25f)
                        else StudioSurfaceElevated.copy(alpha = 0.7f)
                    )
                    .border(
                        1.dp,
                        if (isHoldingOriginal) StudioPrimary.copy(alpha = 0.65f)
                        else StudioOutline.copy(alpha = 0.45f),
                        CircleShape
                    )
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                onHoldOriginalChange(true)
                                tryAwaitRelease()
                                onHoldOriginalChange(false)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Compare,
                    contentDescription = "按住对比原图",
                    tint = if (isHoldingOriginal) StudioPrimary else StudioTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(StudioPrimary)
                    .clickable(enabled = canApply, onClick = onApplyClick)
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "应用",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun EditorBottomConsole(
    selectedTab: EditorTab,
    canUndo: Boolean,
    canRedo: Boolean,
    hasAnyEdits: Boolean,
    canReuseLast: Boolean,
    isMatchingLastUsed: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onResetAll: () -> Unit,
    onReuseLast: () -> Unit,
    onSelectTab: (EditorTab) -> Unit
) {
    val view = LocalView.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioSurface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.06f))
        )
        // Minimalist Unified Quick-Action Bar: Undo, Redo, Reset All, Reuse Last Adjustments
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canUndo) {
                            StudioHaptics.confirmAction(view)
                            onUndo()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "上一步",
                        tint = if (canUndo) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.30f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canRedo) {
                            StudioHaptics.confirmAction(view)
                            onRedo()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "下一步",
                        tint = if (canRedo) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.30f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(CircleShape)
                        .clickable(enabled = hasAnyEdits) {
                            StudioHaptics.confirmAction(view)
                            onResetAll()
                        }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = "恢复全部调整项",
                        tint = if (hasAnyEdits) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.30f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "恢复全部",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasAnyEdits) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(
                        if (canReuseLast) StudioPrimary.copy(alpha = 0.16f)
                        else Color.White.copy(alpha = 0.04f)
                    )
                    .clickable(enabled = canReuseLast) {
                        StudioHaptics.confirmAction(view)
                        onReuseLast()
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Restore,
                    contentDescription = null,
                    tint = if (canReuseLast) StudioPrimary else StudioTextSecondary.copy(alpha = 0.38f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (isMatchingLastUsed) "已用上次调色" else "复用上次调色",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (canReuseLast) StudioPrimary else StudioTextSecondary.copy(alpha = 0.42f),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StudioTabItem(
                tab = EditorTab.PRESETS,
                icon = Icons.Rounded.Palette,
                selected = selectedTab == EditorTab.PRESETS,
                onClick = { onSelectTab(EditorTab.PRESETS) }
            )
            StudioTabItem(
                tab = EditorTab.ADJUST,
                icon = Icons.Rounded.Tune,
                selected = selectedTab == EditorTab.ADJUST,
                onClick = { onSelectTab(EditorTab.ADJUST) }
            )
            StudioTabItem(
                tab = EditorTab.CROP,
                icon = Icons.Rounded.Crop,
                selected = selectedTab == EditorTab.CROP,
                onClick = { onSelectTab(EditorTab.CROP) }
            )
            StudioTabItem(
                tab = EditorTab.UPSCALE,
                icon = Icons.Rounded.AutoAwesome,
                selected = selectedTab == EditorTab.UPSCALE,
                onClick = { onSelectTab(EditorTab.UPSCALE) }
            )
        }
    }
}

@Composable
private fun StudioTabItem(
    tab: EditorTab,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tint = if (selected) StudioPrimary else StudioTextSecondary
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) StudioPrimary.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = tab.label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = tint
        )
    }
}
