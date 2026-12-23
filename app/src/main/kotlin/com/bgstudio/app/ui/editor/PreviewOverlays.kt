package com.bgstudio.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bgstudio.app.domain.PreviewOverlayMode
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private data class LiveClockSnapshot(
    val timeText: String,
    val dateShort: String,
    val weekdayShort: String,
    val dayOfMonth: String
)

private fun currentClockSnapshot(): LiveClockSnapshot {
    val now = LocalDateTime.now()
    val weekday = when (now.dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }
    return LiveClockSnapshot(
        timeText = now.format(DateTimeFormatter.ofPattern("HH:mm")),
        dateShort = "${now.monthValue}月${now.dayOfMonth}日$weekday",
        weekdayShort = weekday,
        dayOfMonth = now.dayOfMonth.toString()
    )
}

private enum class SpecialIconKind {
    CALENDAR,
    PHOTOS,
    CAMERA,
    SETTINGS
}

private data class PreviewAppSpec(
    val label: String,
    val icon: ImageVector? = null,
    val colors: List<Color> = emptyList(),
    val iconTint: Color = Color.White,
    val special: SpecialIconKind? = null
)

private val UniversalRow1 = listOf(
    PreviewAppSpec("日历", special = SpecialIconKind.CALENDAR),
    PreviewAppSpec("相册", special = SpecialIconKind.PHOTOS),
    PreviewAppSpec("音乐", Icons.Rounded.MusicNote, listOf(Color(0xFFFF6B8B), Color(0xFFE11D48))),
    PreviewAppSpec("相机", special = SpecialIconKind.CAMERA)
)

private val UniversalRow2 = listOf(
    PreviewAppSpec("笔记", Icons.Rounded.EditNote, listOf(Color(0xFFFFD54F), Color(0xFFFFA726))),
    PreviewAppSpec("视频", Icons.Rounded.PlayArrow, listOf(Color(0xFFFB7185), Color(0xFFEC4899))),
    PreviewAppSpec("商店", Icons.Rounded.ShoppingBag, listOf(Color(0xFFFF8F3F), Color(0xFFFF5E2B))),
    PreviewAppSpec("设置", special = SpecialIconKind.SETTINGS)
)

private val DenseRow3 = listOf(
    PreviewAppSpec("天气", Icons.Rounded.Cloud, listOf(Color(0xFF60A5FA), Color(0xFF2563EB))),
    PreviewAppSpec("时钟", Icons.Rounded.Alarm, listOf(Color(0xFF334155), Color(0xFF0F172A))),
    PreviewAppSpec("地图", Icons.Rounded.Map, listOf(Color(0xFF34D399), Color(0xFF059669))),
    PreviewAppSpec("邮件", Icons.Rounded.Email, listOf(Color(0xFF38BDF8), Color(0xFF0284C7)))
)

private val DenseRow4 = listOf(
    PreviewAppSpec("文件", Icons.Rounded.Folder, listOf(Color(0xFFA78BFA), Color(0xFF7C3AED))),
    PreviewAppSpec("计算器", Icons.Rounded.Calculate, listOf(Color(0xFF475569), Color(0xFF1E293B))),
    PreviewAppSpec("浏览器", Icons.Rounded.Explore, listOf(Color(0xFF2DD4BF), Color(0xFF0D9488))),
    PreviewAppSpec("社交", Icons.Rounded.ChatBubble, listOf(Color(0xFF4ADE80), Color(0xFF16A34A)))
)

private val DenseRow5 = listOf(
    PreviewAppSpec("阅读", Icons.Rounded.Book, listOf(Color(0xFF38BDF8), Color(0xFF3B82F6))),
    PreviewAppSpec("播客", Icons.Rounded.Headphones, listOf(Color(0xFFC084FC), Color(0xFF9333EA))),
    PreviewAppSpec("健康", Icons.Rounded.Favorite, listOf(Color(0xFFFB7185), Color(0xFFE11D48))),
    PreviewAppSpec("钱包", Icons.Rounded.AccountBalanceWallet, listOf(Color(0xFF22D3EE), Color(0xFF0284C7)))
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
            denseGrid = false,
            modifier = modifier
        )
        PreviewOverlayMode.HOME_DENSE_GRID -> HomeScreenOverlay(
            lightText = true,
            denseGrid = true,
            modifier = modifier
        )
        PreviewOverlayMode.HOME_DARK_TEXT -> HomeScreenOverlay(
            lightText = false,
            denseGrid = false,
            modifier = modifier
        )
        PreviewOverlayMode.LOCK_SCREEN -> LockScreenOverlay(modifier = modifier)
    }
}

@Composable
private fun ModernStatusBar(
    contentColor: Color,
    timeText: String,
    scale: Float,
    modifier: Modifier = Modifier
) {
    val iconSz = (10.5f * scale).coerceIn(4f, 13f).dp
    val fontSz = (9.5f * scale).coerceIn(4f, 11.5f).sp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = (12f * scale).dp, vertical = (5f * scale).dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = timeText,
            color = contentColor,
            fontSize = fontSz,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(
                shadow = Shadow(
                    color = if (contentColor == Color.White) Color.Black.copy(alpha = 0.35f) else Color.Transparent,
                    offset = Offset(0f, 1f),
                    blurRadius = 2f
                )
            )
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy((3.5f * scale).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "5G",
                color = contentColor,
                fontSize = (7.2f * scale).coerceIn(3.2f, 9f).sp,
                fontWeight = FontWeight.Bold
            )
            Icon(Icons.Rounded.SignalCellularAlt, null, tint = contentColor, modifier = Modifier.size(iconSz))
            Icon(Icons.Rounded.Wifi, null, tint = contentColor, modifier = Modifier.size(iconSz))
            Box(
                modifier = Modifier
                    .height((9.5f * scale).coerceIn(4f, 12f).dp)
                    .clip(RoundedCornerShape((3f * scale).dp))
                    .background(Color(0xFF34C759))
                    .padding(horizontal = (3.5f * scale).dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "88",
                    color = Color.White,
                    fontSize = (6.8f * scale).coerceIn(3f, 8.5f).sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = (7f * scale).coerceIn(3.5f, 9f).sp
                )
            }
        }
    }
}

@Composable
private fun HomeScreenOverlay(
    lightText: Boolean,
    denseGrid: Boolean,
    modifier: Modifier = Modifier
) {
    val clock = remember { currentClockSnapshot() }
    val textColor = if (lightText) Color.White else Color(0xFF151821)
    val shadowColor = if (lightText) Color.Black.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.45f)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val scale = kotlin.math.min(maxWidth.value / 220f, maxHeight.value / 460f).coerceIn(0.32f, 1.35f)
        val iconSize = ((if (denseGrid) 32f else 34f) * scale).coerceIn(10f, 44f).dp
        val dockIconSize = (34f * scale).coerceIn(10f, 43f).dp
        val cornerRadius = (10.5f * scale).coerceIn(3.5f, 14f).dp
        val labelFontSize = (8.5f * scale).coerceIn(3.5f, 10.5f).sp
        val hPad = (10f * scale).dp

        val labelStyle = TextStyle(
            color = textColor,
            fontSize = labelFontSize,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            shadow = Shadow(color = shadowColor, offset = Offset(0f, 1f), blurRadius = 4f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = hPad, vertical = (3f * scale).dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (denseGrid) {
                // Full-screen dense desktop mode: Status Bar + 5 full rows of modern app icons
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy((9f * scale).dp)
                ) {
                    ModernStatusBar(contentColor = textColor, timeText = clock.timeText, scale = scale)
                    ModernIconRow(UniversalRow1, clock, iconSize, cornerRadius, scale, labelStyle)
                    ModernIconRow(UniversalRow2, clock, iconSize, cornerRadius, scale, labelStyle)
                    ModernIconRow(DenseRow3, clock, iconSize, cornerRadius, scale, labelStyle)
                    ModernIconRow(DenseRow4, clock, iconSize, cornerRadius, scale, labelStyle)
                    ModernIconRow(DenseRow5, clock, iconSize, cornerRadius, scale, labelStyle)
                }
            } else {
                // Universal clean modern desktop: Airy clock header + open hero area + 3 balanced rows
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ModernStatusBar(contentColor = textColor, timeText = clock.timeText, scale = scale)
                    Spacer(modifier = Modifier.height((6f * scale).dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((4f * scale).dp)
                    ) {
                        Text(
                            text = "${clock.dateShort} ·",
                            style = TextStyle(
                                color = textColor.copy(alpha = 0.94f),
                                fontSize = (10.5f * scale).coerceIn(4.5f, 13f).sp,
                                fontWeight = FontWeight.Medium,
                                shadow = Shadow(color = shadowColor, offset = Offset(0f, 1f), blurRadius = 5f)
                            )
                        )
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = Color(0xFFFFD666),
                            modifier = Modifier.size((11f * scale).coerceIn(4.5f, 14f).dp)
                        )
                        Text(
                            text = "18°",
                            style = TextStyle(
                                color = textColor.copy(alpha = 0.94f),
                                fontSize = (10.5f * scale).coerceIn(4.5f, 13f).sp,
                                fontWeight = FontWeight.Medium,
                                shadow = Shadow(color = shadowColor, offset = Offset(0f, 1f), blurRadius = 5f)
                            )
                        )
                    }
                    Text(
                        text = clock.timeText,
                        style = TextStyle(
                            color = textColor,
                            fontSize = (44f * scale).coerceIn(16f, 56f).sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = (-1.5f * scale).sp,
                            shadow = Shadow(color = shadowColor, offset = Offset(0f, 2f), blurRadius = 10f)
                        )
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy((10f * scale).dp)
                ) {
                    ModernIconRow(UniversalRow1, clock, iconSize, cornerRadius, scale, labelStyle)
                    ModernIconRow(UniversalRow2, clock, iconSize, cornerRadius, scale, labelStyle)
                    ModernIconRow(DenseRow3, clock, iconSize, cornerRadius, scale, labelStyle)
                }
            }

            Spacer(modifier = Modifier.height((8f * scale).dp))

            // Page indicator dots + Universal 4-Icon Floating Dock
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy((4.5f * scale).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(3) { idx ->
                        val active = idx == 0
                        Box(
                            modifier = Modifier
                                .size(if (active) (4.5f * scale).dp else (3.5f * scale).dp)
                                .clip(CircleShape)
                                .background(textColor.copy(alpha = if (active) 0.92f else 0.35f))
                        )
                    }
                }
                Spacer(modifier = Modifier.height((8f * scale).dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = (4f * scale).dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockSlot(modifier = Modifier.weight(1f)) {
                        GradientSquircleIcon(
                            icon = Icons.Rounded.Call,
                            colors = listOf(Color(0xFF4ADE80), Color(0xFF22C55E)),
                            size = dockIconSize,
                            cornerRadius = cornerRadius
                        )
                    }
                    DockSlot(modifier = Modifier.weight(1f), badgeCount = 3, scale = scale) {
                        GradientSquircleIcon(
                            icon = Icons.Rounded.ChatBubble,
                            colors = listOf(Color(0xFF34D399), Color(0xFF10B981)),
                            size = dockIconSize,
                            cornerRadius = cornerRadius
                        )
                    }
                    DockSlot(modifier = Modifier.weight(1f)) {
                        GradientSquircleIcon(
                            icon = Icons.Rounded.Explore,
                            colors = listOf(Color(0xFF38BDF8), Color(0xFF2563EB)),
                            size = dockIconSize,
                            cornerRadius = cornerRadius
                        )
                    }
                    DockSlot(modifier = Modifier.weight(1f)) {
                        CameraSquircleIcon(
                            size = dockIconSize,
                            cornerRadius = cornerRadius
                        )
                    }
                }
                Spacer(modifier = Modifier.height((7f * scale).dp))
                Box(
                    modifier = Modifier
                        .width((62f * scale).dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(textColor.copy(alpha = 0.72f))
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}

@Composable
private fun ModernIconRow(
    apps: List<PreviewAppSpec>,
    clock: LiveClockSnapshot,
    iconSize: Dp,
    cornerRadius: Dp,
    scale: Float,
    labelStyle: TextStyle
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        apps.forEach { app ->
            LabeledAppSlot(label = app.label, labelStyle = labelStyle, modifier = Modifier.weight(1f)) {
                when (app.special) {
                    SpecialIconKind.CALENDAR -> CalendarSquircleIcon(
                        weekday = clock.weekdayShort,
                        day = clock.dayOfMonth,
                        size = iconSize,
                        cornerRadius = cornerRadius,
                        scale = scale
                    )
                    SpecialIconKind.PHOTOS -> PhotosSquircleIcon(size = iconSize, cornerRadius = cornerRadius)
                    SpecialIconKind.CAMERA -> CameraSquircleIcon(size = iconSize, cornerRadius = cornerRadius)
                    SpecialIconKind.SETTINGS -> SettingsSquircleIcon(size = iconSize, cornerRadius = cornerRadius)
                    null -> GradientSquircleIcon(
                        icon = app.icon ?: Icons.Rounded.Explore,
                        colors = app.colors,
                        size = iconSize,
                        cornerRadius = cornerRadius,
                        iconTint = app.iconTint
                    )
                }
            }
        }
    }
}

@Composable
private fun LabeledAppSlot(
    label: String,
    labelStyle: TextStyle,
    modifier: Modifier = Modifier,
    iconContent: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 1.dp)
    ) {
        iconContent()
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = labelStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun DockSlot(
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    scale: Float = 1f,
    iconContent: @Composable () -> Unit
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Box {
            iconContent()
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (3f * scale).dp, y = (-3f * scale).dp)
                        .size((12f * scale).coerceIn(9.5f, 15f).dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF3B30)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeCount.toString(),
                        color = Color.White,
                        fontSize = (7f * scale).coerceIn(5.5f, 9f).sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = (7f * scale).sp
                    )
                }
            }
        }
    }
}

@Composable
private fun GradientSquircleIcon(
    icon: ImageVector,
    colors: List<Color>,
    size: Dp,
    cornerRadius: Dp,
    iconTint: Color = Color.White
) {
    Box(
        modifier = Modifier
            .size(size)
            .shadow(elevation = 3.dp, shape = RoundedCornerShape(cornerRadius), clip = false)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.linearGradient(colors))
            .border(0.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(size * 0.54f)
        )
    }
}

@Composable
private fun CalendarSquircleIcon(
    weekday: String,
    day: String,
    size: Dp,
    cornerRadius: Dp,
    scale: Float
) {
    Column(
        modifier = Modifier
            .size(size)
            .shadow(elevation = 3.dp, shape = RoundedCornerShape(cornerRadius), clip = false)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color(0xFFFAFAFC))
            .border(0.5.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(cornerRadius)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = weekday,
            color = Color(0xFFEF4444),
            fontSize = (6.8f * scale).coerceIn(3f, 8.5f).sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = (7.5f * scale).coerceIn(3.5f, 9f).sp
        )
        Text(
            text = day,
            color = Color(0xFF111827),
            fontSize = (15f * scale).coerceIn(6f, 19f).sp,
            fontWeight = FontWeight.Bold,
            lineHeight = (16f * scale).coerceIn(7f, 20f).sp
        )
    }
}

@Composable
private fun PhotosSquircleIcon(
    size: Dp,
    cornerRadius: Dp
) {
    val petalColors = listOf(
        Color(0xFFFF6B6B),
        Color(0xFFFFA94D),
        Color(0xFFFFD43B),
        Color(0xFF69DB7C),
        Color(0xFF4DABF7),
        Color(0xFF9775FA),
        Color(0xFFF783AC)
    )
    Box(
        modifier = Modifier
            .size(size)
            .shadow(elevation = 3.dp, shape = RoundedCornerShape(cornerRadius), clip = false)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color(0xFFFAFAFC))
            .border(0.5.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.72f)) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val petalW = this.size.width * 0.28f
            val petalH = this.size.height * 0.44f
            petalColors.forEachIndexed { i, color ->
                rotate(degrees = i * (360f / petalColors.size), pivot = Offset(cx, cy)) {
                    drawRoundRect(
                        color = color.copy(alpha = 0.88f),
                        topLeft = Offset(cx - petalW / 2f, cy - petalH * 0.95f),
                        size = Size(petalW, petalH),
                        cornerRadius = CornerRadius(petalW / 2f, petalW / 2f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraSquircleIcon(
    size: Dp,
    cornerRadius: Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .shadow(elevation = 3.dp, shape = RoundedCornerShape(cornerRadius), clip = false)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.verticalGradient(listOf(Color(0xFFF3F4F6), Color(0xFFD1D5DB))))
            .border(0.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.68f)) {
            val w = this.size.width
            val h = this.size.height
            drawRoundRect(
                color = Color(0xFF262A34),
                topLeft = Offset(0f, h * 0.18f),
                size = Size(w, h * 0.72f),
                cornerRadius = CornerRadius(w * 0.2f, w * 0.2f)
            )
            drawCircle(
                color = Color(0xFF64748B),
                radius = w * 0.27f,
                center = Offset(w / 2f, h * 0.54f),
                style = Stroke(width = w * 0.06f)
            )
            drawCircle(
                color = Color(0xFF1E3A5F),
                radius = w * 0.18f,
                center = Offset(w / 2f, h * 0.54f)
            )
            drawCircle(
                color = Color(0xFF93C5FD).copy(alpha = 0.75f),
                radius = w * 0.055f,
                center = Offset(w * 0.44f, h * 0.48f)
            )
        }
    }
}

@Composable
private fun SettingsSquircleIcon(
    size: Dp,
    cornerRadius: Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .shadow(elevation = 3.dp, shape = RoundedCornerShape(cornerRadius), clip = false)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.verticalGradient(listOf(Color(0xFFE5E7EB), Color(0xFF9CA3AF))))
            .border(0.5.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = null,
            tint = Color(0xFF1F2937),
            modifier = Modifier.size(size * 0.62f)
        )
    }
}

@Composable
private fun LockScreenOverlay(modifier: Modifier = Modifier) {
    val clock = remember { currentClockSnapshot() }
    val clockShadow = Shadow(color = Color.Black.copy(alpha = 0.42f), offset = Offset(0f, 2f), blurRadius = 10f)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val scale = kotlin.math.min(maxWidth.value / 220f, maxHeight.value / 460f).coerceIn(0.32f, 1.35f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = (10f * scale).dp, vertical = (5f * scale).dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ModernStatusBar(contentColor = Color.White, timeText = clock.timeText, scale = scale)
                Spacer(modifier = Modifier.height((10f * scale).dp))
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size((13f * scale).dp)
                )
                Spacer(modifier = Modifier.height((4f * scale).dp))
                Text(
                    text = "${clock.dateShort} · 晴 18°",
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = (11f * scale).coerceIn(4.5f, 13.5f).sp,
                        fontWeight = FontWeight.Medium,
                        shadow = clockShadow
                    )
                )
                Text(
                    text = clock.timeText,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = (50f * scale).coerceIn(18f, 64f).sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1.5f * scale).sp,
                        shadow = clockShadow
                    )
                )
                Spacer(modifier = Modifier.height((14f * scale).dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .clip(RoundedCornerShape((16f * scale).dp))
                        .background(Color.White.copy(alpha = 0.20f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape((16f * scale).dp))
                        .padding(horizontal = (10f * scale).dp, vertical = (8f * scale).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size((22f * scale).dp)
                            .clip(RoundedCornerShape((7f * scale).dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF8B7BFF), Color(0xFF6366F1)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubble,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size((12f * scale).dp)
                        )
                    }
                    Spacer(modifier = Modifier.width((8f * scale).dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "KabeStudio",
                                color = Color.White,
                                fontSize = (9.5f * scale).coerceIn(4f, 11.5f).sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = "刚刚",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = (8f * scale).coerceIn(3.5f, 9.5f).sp
                            )
                        }
                        Text(
                            text = "检验锁屏时间与毛玻璃通知的清晰度",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = (8.5f * scale).coerceIn(3.5f, 10.5f).sp,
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
                        .padding(horizontal = (14f * scale).dp, vertical = (8f * scale).dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val btnSz = (32f * scale).coerceIn(11f, 40f).dp
                    Box(
                        modifier = Modifier
                            .size(btnSz)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.28f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.FlashlightOn, null, tint = Color.White, modifier = Modifier.size((15f * scale).dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(btnSz)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.28f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.CameraAlt, null, tint = Color.White, modifier = Modifier.size((15f * scale).dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .width((62f * scale).dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.78f))
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}
