package com.bgstudio.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bgstudio.app.domain.PreviewOverlayMode

private data class MockAppIcon(
    val name: String,
    val icon: ImageVector,
    val bgColor: Color
)

private val TopRowApps = listOf(
    MockAppIcon("相册", Icons.Rounded.PhotoLibrary, Color(0xFF3B82F6)),
    MockAppIcon("音乐", Icons.Rounded.MusicNote, Color(0xFFEC4899)),
    MockAppIcon("日历", Icons.Rounded.CalendarMonth, Color(0xFF10B981)),
    MockAppIcon("设置", Icons.Rounded.Settings, Color(0xFF64748B))
)

private val SecondRowApps = listOf(
    MockAppIcon("地图", Icons.Rounded.Map, Color(0xFFF59E0B)),
    MockAppIcon("文件", Icons.Rounded.Folder, Color(0xFF8B5CF6)),
    MockAppIcon("浏览器", Icons.Rounded.Public, Color(0xFF06B6D4)),
    MockAppIcon("相机", Icons.Rounded.CameraAlt, Color(0xFF334155))
)

private val DockApps = listOf(
    MockAppIcon("电话", Icons.Rounded.Call, Color(0xFF22C55E)),
    MockAppIcon("信息", Icons.Rounded.ChatBubble, Color(0xFF3B82F6)),
    MockAppIcon("浏览器", Icons.Rounded.Public, Color(0xFF0EA5E9)),
    MockAppIcon("相机", Icons.Rounded.CameraAlt, Color(0xFF475569))
)

@Composable
fun SimulatedWallpaperOverlay(
    mode: PreviewOverlayMode,
    modifier: Modifier = Modifier
) {
    when (mode) {
        PreviewOverlayMode.NONE -> Unit
        PreviewOverlayMode.HOME_LIGHT_TEXT -> HomeScreenOverlay(
            lightText = true,
            modifier = modifier
        )
        PreviewOverlayMode.HOME_DARK_TEXT -> HomeScreenOverlay(
            lightText = false,
            modifier = modifier
        )
        PreviewOverlayMode.LOCK_SCREEN -> LockScreenOverlay(modifier = modifier)
    }
}

@Composable
private fun FakeStatusBar(
    contentColor: Color,
    scale: Float,
    modifier: Modifier = Modifier
) {
    val iconSz = (11f * scale).coerceIn(8f, 13f).dp
    val fontSz = (10f * scale).coerceIn(7.5f, 11.5f).sp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = (12f * scale).dp, vertical = (6f * scale).dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "12:30",
            color = contentColor,
            fontSize = fontSz,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.SignalCellularAlt, null, tint = contentColor, modifier = Modifier.size(iconSz))
            Icon(Icons.Rounded.Wifi, null, tint = contentColor, modifier = Modifier.size(iconSz))
            Icon(Icons.Rounded.BatteryFull, null, tint = contentColor, modifier = Modifier.size(iconSz + 1.dp))
        }
    }
}

@Composable
private fun HomeScreenOverlay(
    lightText: Boolean,
    modifier: Modifier = Modifier
) {
    val labelColor = if (lightText) Color.White else Color(0xFF14161D)
    val shadowColor = if (lightText) Color.Black.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.5f)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Scale UI elements proportionally to the preview canvas width (reference width ~ 220dp)
        val scale = (maxWidth.value / 220f).coerceIn(0.65f, 1.35f)
        val iconBoxSize = (34f * scale).coerceIn(22f, 44f).dp
        val iconGlyphSize = (18f * scale).coerceIn(12f, 24f).dp
        val cornerRadius = (10f * scale).coerceIn(6f, 14f).dp
        val labelFontSize = (9f * scale).coerceIn(7f, 11f).sp
        val hPad = (8f * scale).dp

        val labelStyle = TextStyle(
            color = labelColor,
            fontSize = labelFontSize,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            shadow = Shadow(color = shadowColor, offset = Offset(0f, 1f), blurRadius = 3f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = hPad, vertical = (4f * scale).dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                FakeStatusBar(contentColor = labelColor, scale = scale)
                Spacer(modifier = Modifier.height((8f * scale).dp))

                // Simulated Search Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = (6f * scale).dp)
                        .height((26f * scale).coerceIn(20f, 34f).dp)
                        .clip(CircleShape)
                        .background(
                            if (lightText) Color.White.copy(alpha = 0.22f)
                            else Color.Black.copy(alpha = 0.14f)
                        )
                        .padding(horizontal = (10f * scale).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = labelColor.copy(alpha = 0.9f),
                        modifier = Modifier.size((13f * scale).dp)
                    )
                    Spacer(modifier = Modifier.width((6f * scale).dp))
                    Text(
                        text = "搜索应用...",
                        color = labelColor.copy(alpha = 0.85f),
                        fontSize = (9.5f * scale).coerceIn(7.5f, 11f).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height((14f * scale).dp))

                // Symmetric 4-column App Icon Rows using equal weight(1f)
                IconRow(
                    apps = TopRowApps,
                    iconBoxSize = iconBoxSize,
                    iconGlyphSize = iconGlyphSize,
                    cornerRadius = cornerRadius,
                    labelStyle = labelStyle
                )
                Spacer(modifier = Modifier.height((10f * scale).dp))
                IconRow(
                    apps = SecondRowApps,
                    iconBoxSize = iconBoxSize,
                    iconGlyphSize = iconGlyphSize,
                    cornerRadius = cornerRadius,
                    labelStyle = labelStyle
                )
            }

            // Bottom Dock
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape((18f * scale).dp))
                        .background(
                            if (lightText) Color.Black.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.30f)
                        )
                        .padding(horizontal = (4f * scale).dp, vertical = (8f * scale).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockApps.forEach { app ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(iconBoxSize)
                                    .clip(RoundedCornerShape(cornerRadius))
                                    .background(app.bgColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = app.icon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(iconGlyphSize)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height((6f * scale).dp))
                Box(
                    modifier = Modifier
                        .width((60f * scale).dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(labelColor.copy(alpha = 0.7f))
                )
                Spacer(modifier = Modifier.height(3.dp))
            }
        }
    }
}

@Composable
private fun IconRow(
    apps: List<MockAppIcon>,
    iconBoxSize: Dp,
    iconGlyphSize: Dp,
    cornerRadius: Dp,
    labelStyle: TextStyle
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        apps.forEach { app ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(iconBoxSize)
                        .clip(RoundedCornerShape(cornerRadius))
                        .background(app.bgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = app.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(iconGlyphSize)
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = app.name,
                    style = labelStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun LockScreenOverlay(modifier: Modifier = Modifier) {
    val clockShadow = Shadow(color = Color.Black.copy(alpha = 0.45f), offset = Offset(0f, 2f), blurRadius = 8f)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val scale = (maxWidth.value / 220f).coerceIn(0.65f, 1.35f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = (10f * scale).dp, vertical = (6f * scale).dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FakeStatusBar(contentColor = Color.White, scale = scale)
                Spacer(modifier = Modifier.height((12f * scale).dp))
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size((14f * scale).dp)
                )
                Spacer(modifier = Modifier.height((4f * scale).dp))
                Text(
                    text = "12:30",
                    style = TextStyle(
                        color = Color.White,
                        fontSize = (46f * scale).coerceIn(32f, 58f).sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1).sp,
                        shadow = clockShadow
                    )
                )
                Text(
                    text = "12月20日 星期日",
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = (11.5f * scale).coerceIn(9f, 14f).sp,
                        fontWeight = FontWeight.Medium,
                        shadow = clockShadow
                    )
                )
                Spacer(modifier = Modifier.height((14f * scale).dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .clip(RoundedCornerShape((14f * scale).dp))
                        .background(Color.Black.copy(alpha = 0.34f))
                        .padding(horizontal = (10f * scale).dp, vertical = (8f * scale).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size((20f * scale).dp)
                            .clip(CircleShape)
                            .background(Color(0xFF8B7BFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubble,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size((11f * scale).dp)
                        )
                    }
                    Spacer(modifier = Modifier.width((8f * scale).dp))
                    Column {
                        Text(
                            text = "KabeStudio 预览通知",
                            color = Color.White,
                            fontSize = (10f * scale).coerceIn(8f, 12f).sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = "检验锁屏时间与通知对比度",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = (8.5f * scale).coerceIn(7f, 10.5f).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = (12f * scale).dp, vertical = (6f * scale).dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val btnSz = (32f * scale).coerceIn(24f, 40f).dp
                    Box(
                        modifier = Modifier
                            .size(btnSz)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.36f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.FlashlightOn, null, tint = Color.White, modifier = Modifier.size((15f * scale).dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(btnSz)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.36f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.CameraAlt, null, tint = Color.White, modifier = Modifier.size((15f * scale).dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .width((60f * scale).dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.75f))
                )
                Spacer(modifier = Modifier.height(3.dp))
            }
        }
    }
}
