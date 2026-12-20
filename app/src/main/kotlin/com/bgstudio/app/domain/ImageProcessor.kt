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

    /**
     * Extract average top and bottom colors for smart gradient canvas extension.
     */
    fun extractEdgeColors(bitmap: Bitmap): Pair<Int, Int> {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return Color.BLACK to Color.BLACK

        val sampleCols = min(24, w)
        val stepX = max(1, w / sampleCols)
        val topBand = max(1, (h * 0.08f).roundToInt())
        val bottomStart = max(0, h - topBand)

        fun avgColor(yStart: Int, yEnd: Int): Int {
            var r = 0L
            var g = 0L
            var b = 0L
            var count = 0L
            val stepY = max(1, (yEnd - yStart) / 6)
            var y = yStart
            while (y < yEnd) {
                var x = 0
                while (x < w) {
                    val px = bitmap.getPixel(x, y)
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

        return avgColor(0, topBand) to avgColor(bottomStart, h)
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
            CropAspectMode.FREE -> {
                if (sourceHeight > 0) sourceWidth.toFloat() / sourceHeight.toFloat() else deviceRatio
            }
        }
    }

    /**
     * Apply rotation & horizontal flip to produce the oriented source bitmap.
     */
    fun transformOrientation(source: Bitmap, rotationDegrees: Int, flipHorizontal: Boolean): Bitmap {
        if (rotationDegrees % 360 == 0 && !flipHorizontal) return source
        val matrix = Matrix()
        if (flipHorizontal) {
            matrix.postScale(-1f, 1f)
        }
        if (rotationDegrees % 360 != 0) {
            matrix.postRotate(rotationDegrees.toFloat())
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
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

            // Determine high-res output dimensions preserving source sharpness & device resolution
            val baseHeight = max(deviceHeight, min(oriented.height, 4096)).coerceAtLeast(1280)
            val outHeight = baseHeight.coerceAtMost(4096)
            val outWidth = (outHeight * targetRatio).roundToInt().coerceIn(720, 4096)

            val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val colorFilter = ColorMatrixColorFilter(buildColorMatrixValues(adjustments))

            // Compute main image placement matrix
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
                    // Build mirror-reflected continuation aligned with foreground rect, then blur smoothly
                    val smallW = 240
                    val smallH = max(240, (smallW / targetRatio).roundToInt())
                    val scaleToSmall = smallW.toFloat() / outWidth.toFloat()
                    val smallBg = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
                    val bgCanvas = Canvas(smallBg)
                    val mirrorMatrix = Matrix(imgMatrix).apply {
                        postScale(scaleToSmall, scaleToSmall)
                    }
                    val mirrorPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        shader = BitmapShader(oriented, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
                            setLocalMatrix(mirrorMatrix)
                        }
                        this.colorFilter = colorFilter
                    }
                    bgCanvas.drawRect(0f, 0f, smallW.toFloat(), smallH.toFloat(), mirrorPaint)
                    stackBlurInPlace(smallBg, 16)
                    val dstRect = android.graphics.Rect(0, 0, outWidth, outHeight)
                    canvas.drawBitmap(smallBg, null, dstRect, paint)
                    smallBg.recycle()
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
                // Feather top/bottom edges if foreground doesn't reach canvas top/bottom
                val needTopFeather = fgRect.top > 2f
                val needBottomFeather = fgRect.bottom < outHeight - 2f
                if (needTopFeather || needBottomFeather) {
                    val feather = (fgRect.height() * 0.15f).coerceAtLeast(24f)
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
                // Feather left/right edges if foreground doesn't reach canvas left/right
                val needLeftFeather = fgRect.left > 2f
                val needRightFeather = fgRect.right < outWidth - 2f
                if (needLeftFeather || needRightFeather) {
                    val feather = (fgRect.width() * 0.15f).coerceAtLeast(24f)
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

            // 3. Apply fast Gaussian/Stack blur if requested (2x downscale blur for 4x faster high-res export)
            if (adjustments.blurRadius >= 0.5f) {
                val scaledRadius = (adjustments.blurRadius * (outHeight / 800f)).roundToInt().coerceIn(1, 60)
                if (max(outWidth, outHeight) > 1440 && scaledRadius >= 2) {
                    val halfW = (outWidth / 2).coerceAtLeast(64)
                    val halfH = (outHeight / 2).coerceAtLeast(64)
                    val half = Bitmap.createScaledBitmap(output, halfW, halfH, true)
                    stackBlurInPlace(half, (scaledRadius / 2).coerceAtLeast(1))
                    canvas.drawBitmap(
                        half,
                        null,
                        android.graphics.Rect(0, 0, outWidth, outHeight),
                        paint
                    )
                    half.recycle()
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

            output
        } finally {
            if (oriented !== source) {
                oriented.recycle()
            }
        }
    }

    /**
     * Fast styled thumbnail renderer for Recent History cards (approx 360px portrait).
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
            val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            canvas.drawColor(Color.BLACK)

            val baseScale = when (crop.fillMode) {
                CanvasFillMode.CROP_FILL -> max(
                    outW.toFloat() / oriented.width,
                    outH.toFloat() / oriented.height
                )
                CanvasFillMode.BLUR_BACKGROUND, CanvasFillMode.GRADIENT_COLOR -> min(
                    outW.toFloat() / oriented.width,
                    outH.toFloat() / oriented.height
                )
            }
            val finalScale = baseScale * crop.scale
            val imgMatrix = Matrix().apply {
                postTranslate(-oriented.width / 2f, -oriented.height / 2f)
                postScale(finalScale, finalScale)
                postTranslate(
                    outW / 2f + crop.offsetX * outW,
                    outH / 2f + crop.offsetY * outH
                )
            }
            val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(buildColorMatrixValues(adjustments))
            }
            canvas.drawBitmap(oriented, imgMatrix, fgPaint)

            if (adjustments.blurRadius >= 0.5f) {
                val scaledRadius = (adjustments.blurRadius * 0.45f).roundToInt().coerceIn(1, 18)
                stackBlurInPlace(output, scaledRadius)
            }
            if (adjustments.dimAlpha > 0.005f) {
                canvas.drawColor(Color.argb((adjustments.dimAlpha * 255).roundToInt(), 0, 0, 0))
            }
            if (adjustments.vignetteAlpha > 0.005f) {
                val vAlpha = (adjustments.vignetteAlpha * 255).roundToInt()
                val vigPaint = Paint().apply {
                    shader = RadialGradient(
                        outW / 2f, outH / 2f, max(outW, outH) * 0.72f,
                        intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(vAlpha, 0, 0, 0)),
                        floatArrayOf(0f, 0.42f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), vigPaint)
            }
            if (adjustments.topGradientAlpha > 0.005f) {
                val gradH = outH * adjustments.topGradientHeight.coerceIn(0.05f, 0.8f)
                val topPaint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, gradH,
                        Color.argb((adjustments.topGradientAlpha * 255).roundToInt(), 0, 0, 0),
                        Color.TRANSPARENT, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, outW.toFloat(), gradH, topPaint)
            }
            if (adjustments.bottomGradientAlpha > 0.005f) {
                val gradH = outH * adjustments.bottomGradientHeight.coerceIn(0.05f, 0.8f)
                val yStart = outH - gradH
                val botPaint = Paint().apply {
                    shader = LinearGradient(
                        0f, yStart, 0f, outH.toFloat(),
                        Color.TRANSPARENT,
                        Color.argb((adjustments.bottomGradientAlpha * 255).roundToInt(), 0, 0, 0),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, yStart, outW.toFloat(), outH.toFloat(), botPaint)
            }
            output
        } finally {
            if (oriented !== source) oriented.recycle()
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
        val dv = IntArray(256 * divsum)
        for (i in dv.indices) {
            dv[i] = i / divsum
        }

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
                r[yi] = dv[rsum]
                g[yi] = dv[gsum]
                b[yi] = dv[bsum]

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
                    (dv[rsum] shl 16) or
                    (dv[gsum] shl 8) or
                    dv[bsum]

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
}
