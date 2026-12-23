package com.bgstudio.app.domain

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ImageProcessor {

    /**
     * Build an Android ColorMatrix for brightness, contrast, saturation, and color temperature.
     * Matches Compose ColorFilter.colorMatrix(ComposeColorMatrix(values)).
     */
    fun buildColorMatrixValues(adjustments: AdjustmentParams): FloatArray {
        val satMatrix = ColorMatrix().apply {
            setSaturation(adjustments.saturation)
        }

        val t = adjustments.temperature.coerceIn(-0.5f, 0.5f)
        val rGain = (1f + t * 0.28f).coerceAtLeast(0.5f)
        val gGain = (1f + t * 0.04f).coerceAtLeast(0.5f)
        val bGain = (1f - t * 0.30f).coerceAtLeast(0.5f)
        val tempMatrix = ColorMatrix(
            floatArrayOf(
                rGain, 0f, 0f, 0f, 0f,
                0f, gGain, 0f, 0f, 0f,
                0f, 0f, bGain, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )

        val c = adjustments.contrast
        val translate = (-0.5f * c + 0.5f) * 255f + adjustments.brightness * 255f
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )

        val combined = ColorMatrix()
        combined.postConcat(satMatrix)
        combined.postConcat(tempMatrix)
        combined.postConcat(bcMatrix)
        return combined.array
    }

    data class EdgeColorPalette(
        val top: Int = Color.BLACK,
        val bottom: Int = Color.BLACK,
        val left: Int = Color.BLACK,
        val right: Int = Color.BLACK
    ) {
        /**
         * Resolve the vertical (top, bottom) edge colors after clockwise [rotationDegrees].
         * Screen-space horizontal flip swaps left/right only and leaves top/bottom unchanged.
         */
        fun verticalFor(rotationDegrees: Int): Pair<Int, Int> {
            return when (((rotationDegrees % 360) + 360) % 360) {
                90 -> left to right
                180 -> bottom to top
                270 -> right to left
                else -> top to bottom
            }
        }
    }

    /**
     * Extract average top, bottom, left, and right edge colors so rotated previews match export 1:1.
     */
    fun extractEdgeColorPalette(bitmap: Bitmap): EdgeColorPalette {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return EdgeColorPalette()

        val bandH = max(1, (h * 0.08f).roundToInt())
        val bandW = max(1, (w * 0.08f).roundToInt())

        fun avgRegion(xStart: Int, xEnd: Int, yStart: Int, yEnd: Int): Int {
            var r = 0L
            var g = 0L
            var b = 0L
            var count = 0L
            val stepX = max(1, (xEnd - xStart) / 24)
            val stepY = max(1, (yEnd - yStart) / 6)
            var y = yStart
            while (y < yEnd) {
                var x = xStart
                while (x < xEnd) {
                    val px = bitmap[x, y]
                    r += Color.red(px)
                    g += Color.green(px)
                    b += Color.blue(px)
                    count++
                    x += stepX
                }
                y += stepY
            }
            if (count == 0L) return Color.BLACK
            return Color.rgb(
                (r / count).toInt().coerceIn(0, 255),
                (g / count).toInt().coerceIn(0, 255),
                (b / count).toInt().coerceIn(0, 255)
            )
        }

        return EdgeColorPalette(
            top = avgRegion(0, w, 0, bandH),
            bottom = avgRegion(0, w, max(0, h - bandH), h),
            left = avgRegion(0, bandW, 0, h),
            right = avgRegion(max(0, w - bandW), w, 0, h)
        )
    }

    /**
     * Extract average top and bottom colors for smart gradient canvas extension.
     */
    fun extractEdgeColors(bitmap: Bitmap): Pair<Int, Int> {
        val palette = extractEdgeColorPalette(bitmap)
        return palette.top to palette.bottom
    }

    /**
     * Create a hardware-canvas-safe preview proxy bitmap (longest side <= [maxSide] and <= 64MB)
     * so Compose RecordingCanvas never hits Android's 100MB single-bitmap drawing limit.
     * Returns [source] directly when it is already small enough.
     */
    fun createPreviewProxy(source: Bitmap, maxSide: Int = 2560): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return source
        val longest = max(w, h)
        val bytes = w.toLong() * h.toLong() * 4L
        val maxBytes = 64L * 1024L * 1024L
        if (longest <= maxSide && bytes <= maxBytes) return source

        var scale = if (longest > maxSide) maxSide.toFloat() / longest.toFloat() else 1f
        val scaledBytes = (w * scale).toLong() * (h * scale).toLong() * 4L
        if (scaledBytes > maxBytes) {
            scale *= kotlin.math.sqrt(maxBytes.toDouble() / scaledBytes.toDouble()).toFloat()
        }
        val targetW = (w * scale).roundToInt().coerceAtLeast(1)
        val targetH = (h * scale).roundToInt().coerceAtLeast(1)
        return source.scale(targetW, targetH, filter = true)
    }

    /**
     * Estimate human-readable remaining ETA for tiled upscaling.
     */
    fun formatUpscaleEta(progress: Float, elapsedMs: Long): String? {
        if (progress < 0.05f || progress >= 0.995f || elapsedMs < 400L) return null
        val remainingMs = ((elapsedMs / progress) * (1f - progress)).toLong().coerceAtLeast(0L)
        val totalSec = ((remainingMs + 500L) / 1000L).toInt()
        return when {
            totalSec <= 0 -> "即将完成"
            totalSec < 60 -> "约剩 ${totalSec}s"
            else -> {
                val mins = totalSec / 60
                val secs = totalSec % 60
                if (secs == 0) "约剩 ${mins}分" else "约剩 ${mins}分${secs}秒"
            }
        }
    }

    /**
     * Compute the target aspect ratio (width / height) for a crop mode.
     */
    fun targetAspectRatio(
        mode: CropAspectMode,
        deviceWidth: Int,
        deviceHeight: Int,
        sourceWidth: Int,
        sourceHeight: Int
    ): Float {
        val deviceRatio = if (deviceHeight > 0) deviceWidth.toFloat() / deviceHeight.toFloat() else 9f / 20f
        return when (mode) {
            CropAspectMode.DEVICE_SCREEN -> deviceRatio
            CropAspectMode.SCROLLABLE_WIDE -> (deviceRatio * 2f).coerceAtMost(1.8f)
            CropAspectMode.RATIO_9_16 -> 9f / 16f
            CropAspectMode.RATIO_3_4 -> 3f / 4f
            CropAspectMode.RATIO_4_3 -> 4f / 3f
            CropAspectMode.RATIO_16_9 -> 16f / 9f
            CropAspectMode.RATIO_1_1 -> 1f
            CropAspectMode.FREE -> {
                if (sourceHeight > 0) sourceWidth.toFloat() / sourceHeight.toFloat() else deviceRatio
            }
        }
    }

    /**
     * Apply rotation first, then screen-space horizontal flip so "水平镜像" always flips left-to-right
     * on screen even after a 90°/270° rotation.
     */
    fun transformOrientation(source: Bitmap, rotationDegrees: Int, flipHorizontal: Boolean): Bitmap {
        if (rotationDegrees % 360 == 0 && !flipHorizontal) return source
        val matrix = Matrix()
        if (rotationDegrees % 360 != 0) {
            matrix.postRotate(rotationDegrees.toFloat())
        }
        if (flipHorizontal) {
            matrix.postScale(-1f, 1f)
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /**
     * Compute output canvas dimensions preserving [targetRatio] while keeping the longest side <= [maxSide].
     */
    fun computeOutputDimensions(
        targetRatio: Float,
        deviceHeight: Int,
        sourceHeight: Int,
        maxSide: Int = 4096,
        minSide: Int = 720
    ): Pair<Int, Int> {
        val safeRatio = targetRatio.coerceIn(0.1f, 10f)
        val baseHeight = max(deviceHeight, min(sourceHeight, maxSide)).coerceAtLeast(1280)
        var w = baseHeight * safeRatio
        var h = baseHeight.toFloat()

        val longest = max(w, h)
        if (longest > maxSide) {
            val scale = maxSide / longest
            w *= scale
            h *= scale
        }

        val shortest = min(w, h)
        if (shortest < minSide && shortest > 0f) {
            val upScale = min(minSide / shortest, maxSide / max(w, h))
            w *= upScale
            h *= upScale
        }

        return w.roundToInt().coerceIn(1, maxSide) to h.roundToInt().coerceIn(1, maxSide)
    }

    /**
     * Pure geometric clamping for pan & zoom so CROP_FILL never reveals black edges.
     */
    fun clampCropGesture(
        crop: CropParams,
        imageWidth: Int,
        imageHeight: Int,
        scaleDelta: Float,
        panXNorm: Float,
        panYNorm: Float,
        canvasAspectRatio: Float
    ): CropParams {
        val orientedW = if (crop.rotationDegrees % 180 == 0) imageWidth.toFloat() else imageHeight.toFloat()
        val orientedH = if (crop.rotationDegrees % 180 == 0) imageHeight.toFloat() else imageWidth.toFloat()
        val safeCanvasRatio = if (canvasAspectRatio > 0f) canvasAspectRatio else 9f / 20f
        val imgAspect = if (orientedH > 0f) orientedW / orientedH else safeCanvasRatio

        val minScale = if (crop.fillMode == CanvasFillMode.CROP_FILL) 1f else 0.5f
        val newScale = (crop.scale * scaleDelta).coerceIn(minScale, 5f)

        val (maxOffX, maxOffY) = if (crop.fillMode == CanvasFillMode.CROP_FILL) {
            val renderedWNorm = if (imgAspect >= safeCanvasRatio) {
                (imgAspect / safeCanvasRatio) * newScale
            } else {
                newScale
            }
            val renderedHNorm = if (imgAspect >= safeCanvasRatio) {
                newScale
            } else {
                (safeCanvasRatio / imgAspect) * newScale
            }
            max(0f, (renderedWNorm - 1f) / 2f) to max(0f, (renderedHNorm - 1f) / 2f)
        } else {
            val limit = max(0.45f, (newScale - 1f) * 0.6f + 0.45f)
            limit to limit
        }

        val newX = (crop.offsetX + panXNorm).coerceIn(-maxOffX, maxOffX)
        val newY = (crop.offsetY + panYNorm).coerceIn(-maxOffY, maxOffY)
        return crop.copy(scale = newScale, offsetX = newX, offsetY = newY)
    }

    /**
     * Render final full-resolution wallpaper matching preview parameters.
     */
    suspend fun renderFinalWallpaper(
        source: Bitmap,
        adjustments: AdjustmentParams,
        crop: CropParams,
        deviceWidth: Int,
        deviceHeight: Int
    ): Bitmap = withContext(Dispatchers.Default) {
        val oriented = transformOrientation(source, crop.rotationDegrees, crop.flipHorizontal)
        try {
            val targetRatio = targetAspectRatio(
                crop.aspectMode,
                deviceWidth,
                deviceHeight,
                oriented.width,
                oriented.height
            )
            // Preserve upscaled resolution up to 8K instead of downscaling back to 4096px
            val exportMaxSide = max(4096, min(max(oriented.width, oriented.height), 8192))
            val (outWidth, outHeight) = computeOutputDimensions(
                targetRatio = targetRatio,
                deviceHeight = deviceHeight,
                sourceHeight = oriented.height,
                maxSide = exportMaxSide
            )
            val output = createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
            drawWallpaperContent(
                output = output,
                oriented = oriented,
                targetRatio = targetRatio,
                adjustments = adjustments,
                crop = crop,
                isThumbnail = false
            )
            output
        } finally {
            if (oriented !== source) {
                oriented.recycle()
            }
        }
    }

    /**
     * Fast styled thumbnail renderer for Recent History cards (300x380 portrait).
     * Shares the exact same background extension & feathering pipeline as final export.
     */
    suspend fun renderStyledThumbnail(
        source: Bitmap,
        adjustments: AdjustmentParams,
        crop: CropParams
    ): Bitmap = withContext(Dispatchers.Default) {
        val oriented = transformOrientation(source, crop.rotationDegrees, crop.flipHorizontal)
        try {
            val outW = 300
            val outH = 380
            val output = createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            drawWallpaperContent(
                output = output,
                oriented = oriented,
                targetRatio = outW.toFloat() / outH.toFloat(),
                adjustments = adjustments,
                crop = crop,
                isThumbnail = true
            )
            output
        } finally {
            if (oriented !== source) oriented.recycle()
        }
    }

    private fun drawWallpaperContent(
        output: Bitmap,
        oriented: Bitmap,
        targetRatio: Float,
        adjustments: AdjustmentParams,
        crop: CropParams,
        isThumbnail: Boolean
    ) {
        val outWidth = output.width
        val outHeight = output.height
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val colorFilter = ColorMatrixColorFilter(buildColorMatrixValues(adjustments))

        val baseScale = when (crop.fillMode) {
            CanvasFillMode.CROP_FILL -> max(
                outWidth.toFloat() / oriented.width,
                outHeight.toFloat() / oriented.height
            )
            CanvasFillMode.BLUR_BACKGROUND, CanvasFillMode.GRADIENT_COLOR -> min(
                outWidth.toFloat() / oriented.width,
                outHeight.toFloat() / oriented.height
            )
        }
        val finalScale = baseScale * crop.scale
        val imgMatrix = Matrix().apply {
            postTranslate(-oriented.width / 2f, -oriented.height / 2f)
            postScale(finalScale, finalScale)
            postTranslate(
                outWidth / 2f + crop.offsetX * outWidth,
                outHeight / 2f + crop.offsetY * outHeight
            )
        }
        val fgRect = RectF(0f, 0f, oriented.width.toFloat(), oriented.height.toFloat())
        imgMatrix.mapRect(fgRect)

        // 1. Background extension layer (seamless mirror blur or true-edge atmosphere gradient)
        when (crop.fillMode) {
            CanvasFillMode.CROP_FILL -> {
                canvas.drawColor(Color.BLACK)
            }
            CanvasFillMode.GRADIENT_COLOR -> {
                val (topColor, bottomColor) = extractEdgeColors(oriented)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, fgRect.top.coerceAtLeast(0f),
                        0f, fgRect.bottom.coerceAtMost(outHeight.toFloat()),
                        topColor, bottomColor, Shader.TileMode.CLAMP
                    )
                    this.colorFilter = colorFilter
                }
                canvas.drawRect(0f, 0f, outWidth.toFloat(), outHeight.toFloat(), bgPaint)
            }
            CanvasFillMode.BLUR_BACKGROUND -> {
                val baseDim = if (isThumbnail) 120 else 240
                val (smallW, smallH) = if (targetRatio >= 1f) {
                    (baseDim * targetRatio).roundToInt().coerceIn(baseDim, 480) to baseDim
                } else {
                    baseDim to (baseDim / targetRatio).roundToInt().coerceIn(baseDim, 640)
                }
                val scaleToSmallX = smallW.toFloat() / outWidth.toFloat()
                val scaleToSmallY = smallH.toFloat() / outHeight.toFloat()
                val smallBg = createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
                try {
                    val bgCanvas = Canvas(smallBg)
                    val mirrorMatrix = Matrix(imgMatrix).apply {
                        postScale(scaleToSmallX, scaleToSmallY)
                    }
                    val mirrorPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        shader = BitmapShader(oriented, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
                            setLocalMatrix(mirrorMatrix)
                        }
                        this.colorFilter = colorFilter
                    }
                    bgCanvas.drawRect(0f, 0f, smallW.toFloat(), smallH.toFloat(), mirrorPaint)
                    stackBlurInPlace(smallBg, if (isThumbnail) 10 else 16)
                    val dstRect = android.graphics.Rect(0, 0, outWidth, outHeight)
                    canvas.drawBitmap(smallBg, null, dstRect, paint)
                } finally {
                    smallBg.recycle()
                }
            }
        }

        // 2. Draw main image with wide feathered edge blending when extending canvas
        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.colorFilter = colorFilter
        }
        if (crop.fillMode == CanvasFillMode.CROP_FILL) {
            canvas.drawBitmap(oriented, imgMatrix, fgPaint)
        } else {
            val saveCount = canvas.saveLayer(0f, 0f, outWidth.toFloat(), outHeight.toFloat(), null)
            canvas.drawBitmap(oriented, imgMatrix, fgPaint)

            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            val minFeather = if (isThumbnail) 10f else 24f
            val needTopFeather = fgRect.top > 2f
            val needBottomFeather = fgRect.bottom < outHeight - 2f
            if ((needTopFeather || needBottomFeather) && fgRect.height() > 4f) {
                val feather = (fgRect.height() * 0.15f).coerceAtLeast(minFeather)
                val topStop = if (needTopFeather) (feather / fgRect.height()).coerceIn(0.02f, 0.35f) else 0f
                val botStop = if (needBottomFeather) (1f - feather / fgRect.height()).coerceIn(0.65f, 0.98f) else 1f
                maskPaint.shader = LinearGradient(
                    0f, fgRect.top, 0f, fgRect.bottom,
                    intArrayOf(
                        if (needTopFeather) Color.TRANSPARENT else Color.BLACK,
                        Color.BLACK,
                        Color.BLACK,
                        if (needBottomFeather) Color.TRANSPARENT else Color.BLACK
                    ),
                    floatArrayOf(0f, topStop, botStop, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(fgRect, maskPaint)
            }
            val needLeftFeather = fgRect.left > 2f
            val needRightFeather = fgRect.right < outWidth - 2f
            if ((needLeftFeather || needRightFeather) && fgRect.width() > 4f) {
                val feather = (fgRect.width() * 0.15f).coerceAtLeast(minFeather)
                val leftStop = if (needLeftFeather) (feather / fgRect.width()).coerceIn(0.02f, 0.35f) else 0f
                val rightStop = if (needRightFeather) (1f - feather / fgRect.width()).coerceIn(0.65f, 0.98f) else 1f
                maskPaint.shader = LinearGradient(
                    fgRect.left, 0f, fgRect.right, 0f,
                    intArrayOf(
                        if (needLeftFeather) Color.TRANSPARENT else Color.BLACK,
                        Color.BLACK,
                        Color.BLACK,
                        if (needRightFeather) Color.TRANSPARENT else Color.BLACK
                    ),
                    floatArrayOf(0f, leftStop, rightStop, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(fgRect, maskPaint)
            }
            canvas.restoreToCount(saveCount)
        }

        // 3. Apply fast Gaussian/Stack blur if requested
        if (adjustments.blurRadius >= 0.5f) {
            val scaledRadius = (adjustments.blurRadius * (outHeight / 800f))
                .roundToInt()
                .coerceIn(1, if (isThumbnail) 18 else 60)
            if (!isThumbnail && max(outWidth, outHeight) > 1440 && scaledRadius >= 2) {
                val halfW = (outWidth / 2).coerceAtLeast(64)
                val halfH = (outHeight / 2).coerceAtLeast(64)
                val half = output.scale(halfW, halfH, filter = true)
                try {
                    stackBlurInPlace(half, (scaledRadius / 2).coerceAtLeast(1))
                    canvas.drawBitmap(
                        half,
                        null,
                        android.graphics.Rect(0, 0, outWidth, outHeight),
                        paint
                    )
                } finally {
                    half.recycle()
                }
            } else {
                stackBlurInPlace(output, scaledRadius)
            }
        }

        // 4. Global dim overlay
        if (adjustments.dimAlpha > 0.005f) {
            val alpha = (adjustments.dimAlpha.coerceIn(0f, 0.95f) * 255).roundToInt()
            canvas.drawColor(Color.argb(alpha, 0, 0, 0))
        }

        // 4.5 Vignette (radial edge darkening)
        if (adjustments.vignetteAlpha > 0.005f) {
            val vAlpha = (adjustments.vignetteAlpha.coerceIn(0f, 0.95f) * 255).roundToInt()
            val radius = max(outWidth, outHeight) * 0.72f
            val vigPaint = Paint().apply {
                shader = RadialGradient(
                    outWidth / 2f,
                    outHeight / 2f,
                    radius,
                    intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(vAlpha, 0, 0, 0)),
                    floatArrayOf(0f, 0.42f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, outWidth.toFloat(), outHeight.toFloat(), vigPaint)
        }

        // 5. Top gradient dim
        if (adjustments.topGradientAlpha > 0.005f) {
            val topAlpha = (adjustments.topGradientAlpha.coerceIn(0f, 1f) * 255).roundToInt()
            val gradH = outHeight * adjustments.topGradientHeight.coerceIn(0.05f, 0.8f)
            val topPaint = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, gradH,
                    Color.argb(topAlpha, 0, 0, 0),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, outWidth.toFloat(), gradH, topPaint)
        }

        // 6. Bottom gradient dim
        if (adjustments.bottomGradientAlpha > 0.005f) {
            val botAlpha = (adjustments.bottomGradientAlpha.coerceIn(0f, 1f) * 255).roundToInt()
            val gradH = outHeight * adjustments.bottomGradientHeight.coerceIn(0.05f, 0.8f)
            val yStart = outHeight - gradH
            val botPaint = Paint().apply {
                shader = LinearGradient(
                    0f, yStart, 0f, outHeight.toFloat(),
                    Color.TRANSPARENT,
                    Color.argb(botAlpha, 0, 0, 0),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, yStart, outWidth.toFloat(), outHeight.toFloat(), botPaint)
        }
    }

    /**
     * Fast in-place StackBlur (O(W*H) independent of radius).
     * Works consistently across all Android API levels without RenderScript.
     */
    fun stackBlurInPlace(bitmap: Bitmap, radius: Int) {
        if (radius < 1) return
        val w = bitmap.width
        val h = bitmap.height
        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)

        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1

        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vmin = IntArray(max(w, h))

        var divsum = (div + 1) shr 1
        divsum *= divsum

        val stack = Array(div) { IntArray(3) }
        val r1 = radius + 1
        var yw = 0
        var yi = 0

        for (y in 0 until h) {
            var rinsum = 0
            var ginsum = 0
            var binsum = 0
            var routsum = 0
            var goutsum = 0
            var boutsum = 0
            var rsum = 0
            var gsum = 0
            var bsum = 0

            for (i in -radius..radius) {
                val p = pix[yi + min(wm, max(i, 0))]
                val sir = stack[i + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                val rbs = r1 - abs(i)
                rsum += sir[0] * rbs
                gsum += sir[1] * rbs
                bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
            }
            var stackpointer = radius

            for (x in 0 until w) {
                r[yi] = rsum / divsum
                g[yi] = gsum / divsum
                b[yi] = bsum / divsum

                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum

                val stackstart = stackpointer - radius + div
                var sir = stack[stackstart % div]

                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]

                if (y == 0) {
                    vmin[x] = min(x + radius + 1, wm)
                }
                val p = pix[yw + vmin[x]]

                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff

                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]

                rsum += rinsum
                gsum += ginsum
                bsum += binsum

                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer % div]

                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]

                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]

                yi++
            }
            yw += w
        }

        for (x in 0 until w) {
            var rinsum = 0
            var ginsum = 0
            var binsum = 0
            var routsum = 0
            var goutsum = 0
            var boutsum = 0
            var rsum = 0
            var gsum = 0
            var bsum = 0
            var yp = -radius * w

            for (i in -radius..radius) {
                yi = max(0, yp) + x
                val sir = stack[i + radius]
                sir[0] = r[yi]
                sir[1] = g[yi]
                sir[2] = b[yi]
                val rbs = r1 - abs(i)
                rsum += r[yi] * rbs
                gsum += g[yi] * rbs
                bsum += b[yi] * rbs
                if (i > 0) {
                    rinsum += sir[0]
                    ginsum += sir[1]
                    binsum += sir[2]
                } else {
                    routsum += sir[0]
                    goutsum += sir[1]
                    boutsum += sir[2]
                }
                if (i < hm) {
                    yp += w
                }
            }
            yi = x
            var stackpointer = radius
            for (y in 0 until h) {
                pix[yi] = (0xff000000.toInt() and pix[yi]) or
                    ((rsum / divsum) shl 16) or
                    ((gsum / divsum) shl 8) or
                    (bsum / divsum)

                rsum -= routsum
                gsum -= goutsum
                bsum -= boutsum

                val stackstart = stackpointer - radius + div
                var sir = stack[stackstart % div]

                routsum -= sir[0]
                goutsum -= sir[1]
                boutsum -= sir[2]

                if (x == 0) {
                    vmin[y] = min(y + r1, hm) * w
                }
                val p = x + vmin[y]

                sir[0] = r[p]
                sir[1] = g[p]
                sir[2] = b[p]

                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]

                rsum += rinsum
                gsum += ginsum
                bsum += binsum

                stackpointer = (stackpointer + 1) % div
                sir = stack[stackpointer]

                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]

                rinsum -= sir[0]
                ginsum -= sir[1]
                binsum -= sir[2]

                yi += w
            }
        }

        bitmap.setPixels(pix, 0, w, 0, 0, w, h)
    }

    data class UpscalePlan(
        val inputWidth: Int,
        val inputHeight: Int,
        val outputWidth: Int,
        val outputHeight: Int,
        val isCapped: Boolean
    )

    /**
     * Compute exact pre-scaled input dimensions and final output dimensions for AI upscaling,
     * shared by both AnimeUpscaler and the Upscale UI panel so predicted resolution matches 1:1.
     */
    fun computeUpscalePlan(
        sourceWidth: Int,
        sourceHeight: Int,
        scaleFactor: Int,
        maxOutputSide: Int?
    ): UpscalePlan {
        if (sourceWidth <= 0 || sourceHeight <= 0 || scaleFactor <= 0) {
            return UpscalePlan(0, 0, 0, 0, false)
        }
        val rawW = sourceWidth * scaleFactor
        val rawH = sourceHeight * scaleFactor
        val rawLongest = max(rawW, rawH)
        return if (maxOutputSide != null && (rawW > maxOutputSide || rawH > maxOutputSide)) {
            val f = maxOutputSide.toFloat() / rawLongest
            val targetInW = (sourceWidth * f).toInt().coerceAtLeast(64)
            val targetInH = (sourceHeight * f).toInt().coerceAtLeast(64)
            UpscalePlan(
                inputWidth = targetInW,
                inputHeight = targetInH,
                outputWidth = targetInW * scaleFactor,
                outputHeight = targetInH * scaleFactor,
                isCapped = true
            )
        } else {
            UpscalePlan(
                inputWidth = sourceWidth,
                inputHeight = sourceHeight,
                outputWidth = rawW,
                outputHeight = rawH,
                isCapped = false
            )
        }
    }
}
