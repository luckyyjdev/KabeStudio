package com.bgstudio.app.domain

import kotlinx.serialization.Serializable

@Serializable
data class AdjustmentParams(
    val brightness: Float = 0f,           // -0.6f .. +0.4f
    val contrast: Float = 1f,             // 0.4f .. 1.6f
    val saturation: Float = 1f,           // 0.0f .. 1.6f
    val temperature: Float = 0f,          // -0.5f (cool) .. +0.5f (warm)
    val dimAlpha: Float = 0f,             // 0.0f .. 0.85f
    val vignetteAlpha: Float = 0f,        // 0.0f .. 0.90f
    val topGradientAlpha: Float = 0f,     // 0.0f .. 0.95f
    val topGradientHeight: Float = 0.28f, // 0.1f .. 0.6f
    val bottomGradientAlpha: Float = 0f,  // 0.0f .. 0.95f
    val bottomGradientHeight: Float = 0.25f, // 0.1f .. 0.6f
    val blurRadius: Float = 0f            // 0f .. 25f
) {
    val isDefault: Boolean
        get() = brightness == 0f &&
            contrast == 1f &&
            saturation == 1f &&
            temperature == 0f &&
            dimAlpha == 0f &&
            vignetteAlpha == 0f &&
            topGradientAlpha == 0f &&
            bottomGradientAlpha == 0f &&
            blurRadius == 0f
}

@Serializable
enum class CropAspectMode(val label: String) {
    DEVICE_SCREEN("本机屏幕"),
    FREE("原图"),
    RATIO_9_16("9:16"),
    RATIO_3_4("3:4"),
    RATIO_4_3("4:3"),
    RATIO_16_9("16:9"),
    RATIO_1_1("1:1"),
    SCROLLABLE_WIDE("宽屏滚动")
}

@Serializable
enum class CanvasFillMode(val label: String) {
    CROP_FILL("裁切填满"),
    BLUR_BACKGROUND("镜像柔化"),
    GRADIENT_COLOR("氛围溶解")
}

@Serializable
data class CropParams(
    val aspectMode: CropAspectMode = CropAspectMode.DEVICE_SCREEN,
    val fillMode: CanvasFillMode = CanvasFillMode.CROP_FILL,
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
    val flipHorizontal: Boolean = false,
    val scale: Float = 1f,
    val offsetX: Float = 0f, // normalized to canvas width
    val offsetY: Float = 0f  // normalized to canvas height
) {
    val isDefault: Boolean
        get() = aspectMode == CropAspectMode.DEVICE_SCREEN &&
            fillMode == CanvasFillMode.CROP_FILL &&
            rotationDegrees == 0 &&
            !flipHorizontal &&
            scale == 1f &&
            offsetX == 0f &&
            offsetY == 0f
}

enum class PreviewOverlayMode(val label: String) {
    NONE("纯净预览"),
    HOME_LIGHT_TEXT("桌面·简约"),
    HOME_DENSE_GRID("桌面·满屏"),
    HOME_DARK_TEXT("桌面·黑字"),
    LOCK_SCREEN("锁屏预览")
}

enum class UpscaleModelFamily(
    val id: String,
    val shortName: String,
    val subtitle: String,
    val param2x: String,
    val bin2x: String,
    val param4x: String?,
    val bin4x: String?,
    val tilePad: Int
) {
    REAL_ESRGAN(
        id = "realesrgan",
        shortName = "ESRGAN",
        subtitle = "锐利去噪",
        param2x = "models/realesr-animevideov3-x2.param",
        bin2x = "models/realesr-animevideov3-x2.bin",
        param4x = "models/realesr-animevideov3-x4.param",
        bin4x = "models/realesr-animevideov3-x4.bin",
        tilePad = 10
    ),
    REAL_CUGAN_CONSERVATIVE(
        id = "cugan_cons",
        shortName = "CUGAN 保守",
        subtitle = "保留笔触",
        param2x = "models/up2x-conservative.param",
        bin2x = "models/up2x-conservative.bin",
        param4x = null, // 2-pass 2x -> 2x
        bin4x = null,
        tilePad = 18
    ),
    REAL_CUGAN_DENOISE(
        id = "cugan_denoise",
        shortName = "CUGAN 降噪",
        subtitle = "净线去噪",
        param2x = "models/up2x-denoise2x.param",
        bin2x = "models/up2x-denoise2x.bin",
        param4x = null, // 2-pass 2x -> 2x
        bin4x = null,
        tilePad = 18
    )
}

enum class UpscaleScale(val factor: Int, val label: String) {
    X2(2, "2x"),
    X4(4, "4x")
}

enum class UpscaleMaxCap(val label: String, val maxSide: Int?) {
    CAP_4K("4K", 4096),
    CAP_6K("6K", 6144),
    UNLIMITED("不限制", null)
}

@Serializable
data class WallpaperPreset(
    val id: String,
    val name: String,
    val description: String,
    val isBuiltIn: Boolean = false,
    val adjustments: AdjustmentParams
)

object BuiltInPresets {
    val all: List<WallpaperPreset> = listOf(
        WallpaperPreset(
            id = "builtin_original",
            name = "原图",
            description = "恢复默认参数",
            isBuiltIn = true,
            adjustments = AdjustmentParams()
        ),
        WallpaperPreset(
            id = "builtin_soft_eye",
            name = "柔和护眼",
            description = "微灰低对比，图标文字极清晰",
            isBuiltIn = true,
            adjustments = AdjustmentParams(
                brightness = -0.06f,
                contrast = 0.84f,
                saturation = 0.82f,
                dimAlpha = 0.18f,
                topGradientAlpha = 0.25f,
                topGradientHeight = 0.25f,
                bottomGradientAlpha = 0.22f,
                bottomGradientHeight = 0.22f
            )
        ),
        WallpaperPreset(
            id = "builtin_dark_studio",
            name = "暗黑深邃",
            description = "OLED 暗色桌面绝配",
            isBuiltIn = true,
            adjustments = AdjustmentParams(
                brightness = -0.10f,
                contrast = 0.92f,
                saturation = 0.90f,
                dimAlpha = 0.42f,
                topGradientAlpha = 0.35f,
                topGradientHeight = 0.30f,
                bottomGradientAlpha = 0.35f,
                bottomGradientHeight = 0.25f
            )
        ),
        WallpaperPreset(
            id = "builtin_top_dim",
            name = "上下压暗",
            description = "保留中间人物通透，压暗时间与底栏",
            isBuiltIn = true,
            adjustments = AdjustmentParams(
                dimAlpha = 0.08f,
                topGradientAlpha = 0.62f,
                topGradientHeight = 0.32f,
                bottomGradientAlpha = 0.55f,
                bottomGradientHeight = 0.26f
            )
        ),
        WallpaperPreset(
            id = "builtin_soft_blur",
            name = "柔焦背景",
            description = "微虚化防花屏，适合复杂插画",
            isBuiltIn = true,
            adjustments = AdjustmentParams(
                contrast = 0.88f,
                saturation = 0.85f,
                dimAlpha = 0.24f,
                blurRadius = 6f
            )
        ),
        WallpaperPreset(
            id = "builtin_muted_film",
            name = "低饱和高级",
            description = "日系雾面质感，高级不抢眼",
            isBuiltIn = true,
            adjustments = AdjustmentParams(
                brightness = -0.04f,
                contrast = 0.80f,
                saturation = 0.65f,
                dimAlpha = 0.14f,
                topGradientAlpha = 0.20f,
                topGradientHeight = 0.24f
            )
        ),
        WallpaperPreset(
            id = "builtin_lockscreen",
            name = "通透锁屏",
            description = "突出锁屏大时钟与画作层次",
            isBuiltIn = true,
            adjustments = AdjustmentParams(
                contrast = 1.04f,
                saturation = 0.95f,
                topGradientAlpha = 0.52f,
                topGradientHeight = 0.36f,
                bottomGradientAlpha = 0.30f,
                bottomGradientHeight = 0.18f
            )
        )
    )
}
