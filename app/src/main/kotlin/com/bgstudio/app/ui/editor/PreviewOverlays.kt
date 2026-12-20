package com.bgstudio.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.style.TextOverflow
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
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "12:30",
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.SignalCellularAlt, null, tint = contentColor, modifier = Modifier.size(12.dp))
            Icon(Icons.Rounded.Wifi, null, tint = contentColor, modifier = Modifier.size(12.dp))
            Icon(Icons.Rounded.BatteryFull, null, tint = contentColor, modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
private fun HomeScreenOverlay(
    lightText: Boolean,
    modifier: Modifier = Modifier
) {
    val labelColor = if (lightText) Color.White else Color(0xFF14161D)
    val shadowColor = if (lightText) Color.Black.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.45f)
    val labelStyle = TextStyle(
        color = labelColor,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Medium,
        shadow = Shadow(color = shadowColor, offset = Offset(0f, 1f), blurRadius = 3f)
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            FakeStatusBar(contentColor = labelColor)
            Spacer(modifier = Modifier.height(10.dp))

            // Simulated Search Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(
                        if (lightText) Color.White.copy(alpha = 0.22f)
                        else Color.Black.copy(alpha = 0.14f)
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = labelColor.copy(alpha = 0.9f),
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "搜索应用或网页...",
                    color = labelColor.copy(alpha = 0.85f),
                    fontSize = 10.sp
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // App Icon Rows
            IconRow(apps = TopRowApps, labelStyle = labelStyle)
            Spacer(modifier = Modifier.height(12.dp))
            IconRow(apps = SecondRowApps, labelStyle = labelStyle)
        }

        // Bottom Dock
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        if (lightText) Color.Black.copy(alpha = 0.22f)
                        else Color.White.copy(alpha = 0.30f)
                    )
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                DockApps.forEach { app ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(app.bgColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = app.icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            // Gesture indicator pill
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(3.5.dp)
                    .clip(CircleShape)
                    .background(labelColor.copy(alpha = 0.7f))
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun IconRow(
    apps: List<MockAppIcon>,
    labelStyle: TextStyle
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        apps.forEach { app ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(52.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(app.bgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = app.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = app.name,
                    style = labelStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LockScreenOverlay(modifier: Modifier = Modifier) {
    val clockShadow = Shadow(color = Color.Black.copy(alpha = 0.45f), offset = Offset(0f, 2f), blurRadius = 8f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FakeStatusBar(contentColor = Color.White)
            Spacer(modifier = Modifier.height(14.dp))
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "12:30",
                style = TextStyle(
                    color = Color.White,
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-1).sp,
                    shadow = clockShadow
                )
            )
            Text(
                text = "12月20日 星期日",
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    shadow = clockShadow
                )
            )
            Spacer(modifier = Modifier.height(18.dp))
            // Mock Notification Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.34f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF8B7BFF)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubble,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "BGStudio 预览通知",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "检验锁屏时间与通知卡片的对比清晰度",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Bottom Lockscreen Shortcuts
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.36f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FlashlightOn,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.36f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(3.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.75f))
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
