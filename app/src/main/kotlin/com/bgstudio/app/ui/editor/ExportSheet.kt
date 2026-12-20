package com.bgstudio.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bgstudio.app.data.ExportFormat
import com.bgstudio.app.data.WallpaperTarget
import com.bgstudio.app.ui.theme.StudioOutline
import com.bgstudio.app.ui.theme.StudioPrimary
import com.bgstudio.app.ui.theme.StudioSecondary
import com.bgstudio.app.ui.theme.StudioSurface
import com.bgstudio.app.ui.theme.StudioSurfaceElevated
import com.bgstudio.app.ui.theme.StudioTextPrimary
import com.bgstudio.app.ui.theme.StudioTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportBottomSheet(
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onOpenSystemWallpaper: () -> Unit,
    onApplyWallpaper: (WallpaperTarget) -> Unit,
    onSaveGallery: (ExportFormat) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { if (!isExporting) onDismiss() },
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = StudioTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = "应用与导出壁纸",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = StudioTextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "按当前比例、调色与超分结果渲染高清成图",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary
            )

            Spacer(modifier = Modifier.height(18.dp))

            if (isExporting) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = StudioPrimary,
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("正在高清渲染，请稍候...", color = StudioTextPrimary)
                }
            } else {
                // Primary recommended action: Native System Wallpaper Preview & Set screen
                Button(
                    onClick = onOpenSystemWallpaper,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wallpaper,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "系统壁纸预览并设置（推荐）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "快捷直接设置（跳过系统预览）",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioTextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExportActionCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Home,
                        accent = StudioPrimary,
                        title = "设为桌面",
                        onClick = { onApplyWallpaper(WallpaperTarget.HOME) }
                    )
                    ExportActionCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Lock,
                        accent = StudioSecondary,
                        title = "设为锁屏",
                        onClick = { onApplyWallpaper(WallpaperTarget.LOCK) }
                    )
                    ExportActionCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Smartphone,
                        accent = Color(0xFF34D399),
                        title = "同时设置",
                        onClick = { onApplyWallpaper(WallpaperTarget.BOTH) }
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "保存到手机相册 (Pictures/KabeStudio)",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioTextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExportActionCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.SaveAlt,
                        accent = StudioSecondary,
                        title = "极速高清 JPEG",
                        onClick = { onSaveGallery(ExportFormat.JPEG) }
                    )
                    ExportActionCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.SaveAlt,
                        accent = StudioPrimary,
                        title = "无损 PNG (较慢)",
                        onClick = { onSaveGallery(ExportFormat.PNG) }
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))
            }
        }
    }
}

@Composable
private fun ExportActionCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    accent: Color,
    title: String,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioOutline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = StudioTextPrimary
        )
    }
}
