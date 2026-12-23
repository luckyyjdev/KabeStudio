package com.bgstudio.app.ui.about

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.net.toUri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bgstudio.app.BuildConfig
import com.bgstudio.app.R
import com.bgstudio.app.data.UpdateCheckResult
import com.bgstudio.app.data.UpdateChecker
import com.bgstudio.app.ui.theme.StudioObsidian
import com.bgstudio.app.ui.theme.StudioOutline
import com.bgstudio.app.ui.theme.StudioPrimary
import com.bgstudio.app.ui.theme.StudioSecondary
import com.bgstudio.app.ui.theme.StudioSurface
import com.bgstudio.app.ui.theme.StudioSurfaceElevated
import com.bgstudio.app.ui.theme.StudioTertiary
import com.bgstudio.app.ui.theme.StudioTextPrimary
import com.bgstudio.app.ui.theme.StudioTextSecondary
import com.bgstudio.app.ui.util.getRealScreenSizePx
import com.bgstudio.app.upscale.AnimeUpscaler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private const val AUTHOR_NAME = "鳄鱼软趴趴"
private const val AUTHOR_EMAIL = "yyj0519@outlook.com"
private const val AUTHOR_BILIBILI_URL = "https://space.bilibili.com/10667975"
private const val AUTHOR_GITHUB_URL = "https://github.com/luckyyjdev"
private const val AUTHOR_BLOG_URL = "https://www.luckyyj.eu.org/"
private const val REPO_URL = "https://github.com/luckyyjdev/KabeStudio"
private const val ISSUES_URL = "https://github.com/luckyyjdev/KabeStudio/issues"

@Composable
fun AboutScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val windowInfo = LocalWindowInfo.current
    val (screenW, screenH) = remember(context, windowInfo.containerSize) {
        getRealScreenSizePx(context)
    }

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<UpdateCheckResult.UpdateAvailable?>(null) }

    var vulkanSupported by remember { mutableStateOf<Boolean?>(null) }
    var projectsSizeBytes by remember { mutableLongStateOf(0L) }
    var cacheSizeBytes by remember { mutableLongStateOf(0L) }
    var isClearingCache by remember { mutableStateOf(false) }

    fun refreshStorageStats() {
        scope.launch {
            val (proj, cache) = withContext(Dispatchers.IO) {
                dirSize(File(context.filesDir, "history")) to dirSize(context.cacheDir)
            }
            projectsSizeBytes = proj
            cacheSizeBytes = cache
        }
    }

    LaunchedEffect(Unit) {
        vulkanSupported = AnimeUpscaler.checkVulkanSupported()
        refreshStorageStats()
    }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("无法打开链接：$url") }
        }
    }

    fun copyToClipboard(label: String, text: String, toast: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        // Android 13+ already displays a native clipboard confirmation overlay
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            scope.launch { snackbarHostState.showSnackbar(toast) }
        }
    }

    val versionText = "v${BuildConfig.VERSION_NAME}"
    val abiText = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
    val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}"
    val androidVer = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(StudioObsidian)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = StudioTextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "关于与信息",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = StudioTextPrimary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. App Brand & Version + Check Update Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF261F54), Color(0xFF171A29))
                            )
                        )
                        .border(
                            1.dp,
                            StudioPrimary.copy(alpha = 0.45f),
                            RoundedCornerShape(24.dp)
                        )
                        .padding(20.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    Brush.linearGradient(listOf(StudioPrimary, StudioSecondary))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Wallpaper,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "KabeStudio",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = StudioTextPrimary
                            )
                            Text(
                                text = versionText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFD5CEFF),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(StudioPrimary.copy(alpha = 0.28f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "动漫壁纸精修 · 本地离线 Vulkan AI 超分",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                if (isCheckingUpdate) return@Button
                                scope.launch {
                                    isCheckingUpdate = true
                                    when (val res = UpdateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)) {
                                        is UpdateCheckResult.UpToDate -> {
                                            snackbarHostState.showSnackbar("当前已是最新版本 ($versionText)")
                                        }
                                        is UpdateCheckResult.UpdateAvailable -> {
                                            availableUpdate = res
                                        }
                                        is UpdateCheckResult.Error -> {
                                            snackbarHostState.showSnackbar("检查更新失败：${res.message}")
                                        }
                                    }
                                    isCheckingUpdate = false
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StudioPrimary)
                        ) {
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("正在检查 GitHub Releases...", fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(Icons.Rounded.SystemUpdate, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("检查更新", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // 2. Author Card
                SectionCard(title = "作者与联系方式") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.author_avatar),
                            contentDescription = AUTHOR_NAME,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .border(2.dp, StudioPrimary.copy(alpha = 0.7f), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = AUTHOR_NAME,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = StudioTextPrimary
                            )
                            Text(
                                text = "@luckyyjdev · KabeStudio 作者",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary
                            )
                        }
                    }

                    HorizontalDivider(color = StudioOutline.copy(alpha = 0.3f))

                    LinkRow(
                        icon = Icons.Rounded.Email,
                        accent = StudioPrimary,
                        title = "电子邮箱",
                        subtitle = AUTHOR_EMAIL,
                        trailingIcon = Icons.Rounded.ContentCopy,
                        onClick = {
                            copyToClipboard("email", AUTHOR_EMAIL, "已复制邮箱：$AUTHOR_EMAIL")
                        }
                    )
                    LinkRow(
                        icon = Icons.Rounded.PlayCircleOutline,
                        accent = StudioTertiary,
                        title = "哔哩哔哩 (B站)",
                        subtitle = "space.bilibili.com/10667975",
                        onClick = { openUrl(AUTHOR_BILIBILI_URL) }
                    )
                    LinkRow(
                        icon = Icons.Rounded.Language,
                        accent = StudioSecondary,
                        title = "个人博客 · 鳄鱼的小站",
                        subtitle = "www.luckyyj.eu.org",
                        onClick = { openUrl(AUTHOR_BLOG_URL) }
                    )
                    LinkRow(
                        icon = Icons.Rounded.Code,
                        accent = Color(0xFF34D399),
                        title = "GitHub 主页",
                        subtitle = "github.com/luckyyjdev",
                        onClick = { openUrl(AUTHOR_GITHUB_URL) }
                    )
                }

                // 3. Open Source Repo & Feedback
                SectionCard(title = "开源仓库与反馈") {
                    LinkRow(
                        icon = Icons.Rounded.Code,
                        accent = StudioPrimary,
                        title = "GitHub 仓库 (KabeStudio)",
                        subtitle = "欢迎 Star、Fork 或参与贡献",
                        onClick = { openUrl(REPO_URL) }
                    )
                    LinkRow(
                        icon = Icons.Rounded.BugReport,
                        accent = Color(0xFFFBBF24),
                        title = "问题反馈 / 功能建议",
                        subtitle = "前往 GitHub Issues 提交反馈",
                        onClick = { openUrl(ISSUES_URL) }
                    )
                }

                // 4. Device & Upscale Engine Diagnostics
                SectionCard(
                    title = "设备与超分引擎状态",
                    headerActionLabel = "复制信息",
                    onHeaderAction = {
                        val vulkanLabel = when (vulkanSupported) {
                            true -> "已启用 (Vulkan GPU)"
                            false -> "不支持 (CPU 回退)"
                            null -> "检测中"
                        }
                        val info = """
                            App: KabeStudio $versionText
                            Device: $deviceModel
                            System: $androidVer
                            Screen: ${screenW}x${screenH}
                            ABI: $abiText
                            Vulkan: $vulkanLabel
                        """.trimIndent()
                        copyToClipboard("device_info", info, "已复制设备与引擎信息")
                    }
                ) {
                    InfoKvRow(
                        icon = Icons.Rounded.Memory,
                        label = "Vulkan GPU 加速",
                        value = when (vulkanSupported) {
                            true -> "已支持 ✓"
                            false -> "CPU 多核模式"
                            null -> "检测中..."
                        },
                        valueColor = when (vulkanSupported) {
                            true -> Color(0xFF34D399)
                            false -> Color(0xFFFBBF24)
                            null -> StudioTextSecondary
                        }
                    )
                    InfoKvRow(label = "设备型号", value = deviceModel)
                    InfoKvRow(label = "系统版本", value = androidVer)
                    InfoKvRow(label = "屏幕分辨率", value = "${screenW} × ${screenH}")
                    InfoKvRow(label = "CPU 架构", value = abiText)
                }

                // 5. Storage & Cache Management
                SectionCard(
                    title = "存储与缓存管理",
                    headerActionLabel = if (isClearingCache) "清理中..." else "清理缓存",
                    onHeaderAction = {
                        if (isClearingCache) return@SectionCard
                        scope.launch {
                            isClearingCache = true
                            val freed = withContext(Dispatchers.IO) {
                                val before = dirSize(context.cacheDir)
                                clearSafeCache(context.cacheDir)
                                val after = dirSize(context.cacheDir)
                                (before - after).coerceAtLeast(0L)
                            }
                            refreshStorageStats()
                            isClearingCache = false
                            snackbarHostState.showSnackbar("已清理临时缓存 ${formatBytes(freed)}（壁纸项目已完整保留）")
                        }
                    }
                ) {
                    InfoKvRow(
                        icon = Icons.Rounded.Storage,
                        label = "壁纸项目库占用",
                        value = formatBytes(projectsSizeBytes)
                    )
                    InfoKvRow(
                        icon = Icons.Rounded.CleaningServices,
                        label = "临时导出缓存",
                        value = formatBytes(cacheSizeBytes),
                        valueColor = if (cacheSizeBytes > 10 * 1024 * 1024) Color(0xFFFBBF24) else StudioTextPrimary
                    )
                }

                // 6. Open Source License & Acknowledgments
                SectionCard(title = "开源协议与致谢") {
                    InfoKvRow(
                        icon = Icons.Rounded.VerifiedUser,
                        label = "开源协议",
                        value = "MIT License",
                        valueColor = StudioPrimary
                    )
                    HorizontalDivider(
                        color = StudioOutline.copy(alpha = 0.25f),
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                    LinkRow(
                        icon = Icons.Rounded.Code,
                        accent = StudioSecondary,
                        title = "Tencent / ncnn",
                        subtitle = "移动端高性能神经网络推理框架",
                        onClick = { openUrl("https://github.com/Tencent/ncnn") }
                    )
                    LinkRow(
                        icon = Icons.Rounded.Code,
                        accent = StudioPrimary,
                        title = "Real-ESRGAN & Real-CUGAN",
                        subtitle = "二次元动漫图像超分与降噪模型",
                        onClick = { openUrl("https://github.com/xinntao/Real-ESRGAN") }
                    )
                    LinkRow(
                        icon = Icons.Rounded.Code,
                        accent = Color(0xFF34D399),
                        title = "Jetpack Compose & Material 3",
                        subtitle = "Android 现代声明式 UI 工具包",
                        onClick = { openUrl("https://developer.android.com/jetpack/compose") }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    val update = availableUpdate
    if (update != null) {
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            title = { Text("发现新版本 ${update.latestVersion}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = update.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = StudioPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = update.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary,
                        lineHeight = 18.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val url = update.apkDownloadUrl ?: update.releaseUrl
                        availableUpdate = null
                        openUrl(url)
                    }
                ) {
                    Text("下载新版 APK")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val url = update.releaseUrl
                        availableUpdate = null
                        openUrl(url)
                    }
                ) {
                    Text("查看 Release")
                }
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    headerActionLabel: String? = null,
    onHeaderAction: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(StudioSurface)
            .border(1.dp, StudioOutline.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = StudioTextPrimary
            )
            if (headerActionLabel != null && onHeaderAction != null) {
                Text(
                    text = headerActionLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StudioPrimary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(StudioSurfaceElevated)
                        .border(1.dp, StudioOutline.copy(alpha = 0.5f), CircleShape)
                        .clickable(onClick = onHeaderAction)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        content()
    }
}

@Composable
private fun LinkRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    trailingIcon: ImageVector = Icons.AutoMirrored.Rounded.OpenInNew,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = StudioTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = trailingIcon,
            contentDescription = null,
            tint = StudioTextSecondary,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun InfoKvRow(
    icon: ImageVector? = null,
    label: String,
    value: String,
    valueColor: Color = StudioTextPrimary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = StudioTextSecondary, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun clearSafeCache(cacheDir: File) {
    val now = System.currentTimeMillis()
    val recentThresholdMs = 10 * 60 * 1000L
    cacheDir.listFiles()?.forEach { entry ->
        when {
            entry.name == "shared_wallpapers" && entry.isDirectory -> {
                // Keep recently shared wallpaper files in case system wallpaper picker is still reading them
                entry.listFiles()?.forEach { file ->
                    if (now - file.lastModified() > recentThresholdMs) {
                        file.delete()
                    }
                }
            }
            entry.name.startsWith("picked_source_") && (now - entry.lastModified() <= recentThresholdMs) -> {
                // Skip active import temp files
            }
            else -> {
                entry.deleteRecursively()
            }
        }
    }
}

private fun dirSize(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    var sum = 0L
    dir.listFiles()?.forEach { child ->
        sum += dirSize(child)
    }
    return sum
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "${bytes} B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
