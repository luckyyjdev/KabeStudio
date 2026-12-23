package com.bgstudio.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.bgstudio.app.domain.CanvasFillMode
import com.bgstudio.app.domain.CropParams
import com.bgstudio.app.domain.ImageProcessor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * True-edge atmosphere gradient aligned with the foreground image vertical bounds,
 * matching ImageProcessor.renderFinalWallpaper 1:1 even after 90°/180°/270° rotation.
 */
@Composable
internal fun AtmosphereGradientBackgroundLayer(
    edgeColorPalette: ImageProcessor.EdgeColorPalette,
    imageWidth: Int,
    imageHeight: Int,
    crop: CropParams,
    androidColorFilter: android.graphics.ColorFilter?,
    modifier: Modifier = Modifier
) {
    val androidPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val (topColor, bottomColor) = edgeColorPalette.verticalFor(crop.rotationDegrees)

    Canvas(modifier = modifier) {
        val cw = size.width
        val ch = size.height
        val iw = imageWidth.toFloat()
        val ih = imageHeight.toFloat()
        if (cw <= 0f || ch <= 0f || iw <= 0f || ih <= 0f) return@Canvas

        val isRotated90 = crop.rotationDegrees % 180 != 0
        val orientedW = if (isRotated90) ih else iw
        val orientedH = if (isRotated90) iw else ih
        val finalScale = min(cw / orientedW, ch / orientedH) * crop.scale
        val drawnH = orientedH * finalScale
        val centerY = ch / 2f + crop.offsetY * ch
        val rawTop = (centerY - drawnH / 2f).coerceAtLeast(0f)
        val rawBottom = (centerY + drawnH / 2f).coerceAtMost(ch)
        val gradTop = if (rawBottom > rawTop + 1f) rawTop else 0f
        val gradBottom = if (rawBottom > rawTop + 1f) rawBottom else ch

        androidPaint.shader = android.graphics.LinearGradient(
            0f, gradTop,
            0f, gradBottom,
            topColor,
            bottomColor,
            android.graphics.Shader.TileMode.CLAMP
        )
        androidPaint.colorFilter = androidColorFilter

        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, cw, ch, androidPaint)
        }
    }
}

/**
 * Seamless mirror-reflected background aligned 1:1 with the foreground image rect.
 */
@Composable
internal fun MirrorBlurredBackgroundLayer(
    bitmap: android.graphics.Bitmap,
    crop: CropParams,
    androidColorFilter: android.graphics.ColorFilter?,
    modifier: Modifier = Modifier
) {
    val androidPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
    }
    val androidMatrix = remember { android.graphics.Matrix() }
    val shader = remember(bitmap) {
        android.graphics.BitmapShader(
            bitmap,
            android.graphics.Shader.TileMode.MIRROR,
            android.graphics.Shader.TileMode.MIRROR
        )
    }

    Canvas(modifier = modifier) {
        val cw = size.width
        val ch = size.height
        val iw = bitmap.width.toFloat()
        val ih = bitmap.height.toFloat()
        if (cw <= 0f || ch <= 0f || iw <= 0f || ih <= 0f) return@Canvas

        val isRotated90 = crop.rotationDegrees % 180 != 0
        val orientedW = if (isRotated90) ih else iw
        val orientedH = if (isRotated90) iw else ih
        val finalScale = min(cw / orientedW, ch / orientedH) * crop.scale

        // Match ImageProcessor.transformOrientation: rotate first, then screen-space horizontal flip
        androidMatrix.reset()
        androidMatrix.postTranslate(-iw / 2f, -ih / 2f)
        if (crop.rotationDegrees % 360 != 0) androidMatrix.postRotate(crop.rotationDegrees.toFloat())
        if (crop.flipHorizontal) androidMatrix.postScale(-1f, 1f)
        androidMatrix.postScale(finalScale, finalScale)
        androidMatrix.postTranslate(cw / 2f + crop.offsetX * cw, ch / 2f + crop.offsetY * ch)

        shader.setLocalMatrix(androidMatrix)
        androidPaint.shader = shader
        androidPaint.colorFilter = androidColorFilter

        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, cw, ch, androidPaint)
        }
    }
}

/**
 * Renders the full unclipped source bitmap with exact scale, pan, rotation, and screen-space flip.
 * When extending canvas (Mirror Blur / Atmosphere Fade), applies wide 15% edge feathering (DstIn)
 * so there are zero harsh rectangular seams.
 */
@Composable
internal fun WallpaperCanvasLayer(
    imageBitmap: ImageBitmap,
    crop: CropParams,
    colorFilter: ColorFilter?,
    modifier: Modifier = Modifier
) {
    val needsFeather = crop.fillMode != CanvasFillMode.CROP_FILL
    val layerModifier = if (needsFeather) {
        modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    } else {
        modifier
    }

    Canvas(modifier = layerModifier) {
        val cw = size.width
        val ch = size.height
        val iw = imageBitmap.width.toFloat()
        val ih = imageBitmap.height.toFloat()
        if (cw <= 0f || ch <= 0f || iw <= 0f || ih <= 0f) return@Canvas

        val isRotated90 = crop.rotationDegrees % 180 != 0
        val orientedW = if (isRotated90) ih else iw
        val orientedH = if (isRotated90) iw else ih

        val baseScale = when (crop.fillMode) {
            CanvasFillMode.CROP_FILL -> max(cw / orientedW, ch / orientedH)
            CanvasFillMode.BLUR_BACKGROUND, CanvasFillMode.GRADIENT_COLOR -> min(cw / orientedW, ch / orientedH)
        }
        val finalScale = baseScale * crop.scale

        val drawW = (iw * finalScale).roundToInt().coerceAtLeast(1)
        val drawH = (ih * finalScale).roundToInt().coerceAtLeast(1)
        val centerX = cw / 2f + crop.offsetX * cw
        val centerY = ch / 2f + crop.offsetY * ch

        // Compose DrawTransform pre-concatenates: translate -> scale(-1,1) -> rotate(deg)
        // yields T * S(-1, 1) * R(deg) * p, matching ImageProcessor.transformOrientation 1:1.
        withTransform({
            translate(left = centerX, top = centerY)
            if (crop.flipHorizontal) {
                scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
            }
            if (crop.rotationDegrees % 360 != 0) {
                rotate(degrees = crop.rotationDegrees.toFloat(), pivot = Offset.Zero)
            }
        }) {
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(-drawW / 2, -drawH / 2),
                dstSize = IntSize(drawW, drawH),
                colorFilter = colorFilter,
                filterQuality = FilterQuality.Medium
            )
        }

        // Apply wide feathered alpha fade along any exposed edges of the foreground image
        if (needsFeather) {
            val fgW = orientedW * finalScale
            val fgH = orientedH * finalScale
            val fgLeft = centerX - fgW / 2f
            val fgTop = centerY - fgH / 2f
            val fgRight = centerX + fgW / 2f
            val fgBottom = centerY + fgH / 2f

            val needTop = fgTop > 2f
            val needBottom = fgBottom < ch - 2f
            if ((needTop || needBottom) && fgH > 4f) {
                val feather = (fgH * 0.15f).coerceAtLeast(16f)
                val topStop = if (needTop) (feather / fgH).coerceIn(0.02f, 0.35f) else 0f
                val botStop = if (needBottom) (1f - feather / fgH).coerceIn(0.65f, 0.98f) else 1f
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to if (needTop) Color.Transparent else Color.Black,
                        topStop to Color.Black,
                        botStop to Color.Black,
                        1f to if (needBottom) Color.Transparent else Color.Black,
                        startY = fgTop,
                        endY = fgBottom
                    ),
                    topLeft = Offset(fgLeft - 2f, fgTop - 2f),
                    size = Size(fgW + 4f, fgH + 4f),
                    blendMode = BlendMode.DstIn
                )
            }

            val needLeft = fgLeft > 2f
            val needRight = fgRight < cw - 2f
            if ((needLeft || needRight) && fgW > 4f) {
                val feather = (fgW * 0.15f).coerceAtLeast(16f)
                val leftStop = if (needLeft) (feather / fgW).coerceIn(0.02f, 0.35f) else 0f
                val rightStop = if (needRight) (1f - feather / fgW).coerceIn(0.65f, 0.98f) else 1f
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to if (needLeft) Color.Transparent else Color.Black,
                        leftStop to Color.Black,
                        rightStop to Color.Black,
                        1f to if (needRight) Color.Transparent else Color.Black,
                        startX = fgLeft,
                        endX = fgRight
                    ),
                    topLeft = Offset(fgLeft - 2f, fgTop - 2f),
                    size = Size(fgW + 4f, fgH + 4f),
                    blendMode = BlendMode.DstIn
                )
            }
        }
    }
}
