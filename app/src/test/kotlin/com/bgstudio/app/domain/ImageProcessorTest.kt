package com.bgstudio.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageProcessorTest {

    @Test
    fun targetAspectRatio_modesComputeExpectedRatios() {
        assertEquals(
            1080f / 2400f,
            ImageProcessor.targetAspectRatio(CropAspectMode.DEVICE_SCREEN, 1080, 2400, 1920, 1080),
            1e-4f
        )
        assertEquals(
            0.9f,
            ImageProcessor.targetAspectRatio(CropAspectMode.SCROLLABLE_WIDE, 1080, 2400, 1920, 1080),
            1e-4f
        )
        // Wide tablet screen doubled should be capped at 1.8
        assertEquals(
            1.8f,
            ImageProcessor.targetAspectRatio(CropAspectMode.SCROLLABLE_WIDE, 2000, 1500, 1920, 1080),
            1e-4f
        )
        assertEquals(
            9f / 16f,
            ImageProcessor.targetAspectRatio(CropAspectMode.RATIO_9_16, 1080, 2400, 1920, 1080),
            1e-4f
        )
        assertEquals(
            3f / 4f,
            ImageProcessor.targetAspectRatio(CropAspectMode.RATIO_3_4, 1080, 2400, 1920, 1080),
            1e-4f
        )
        assertEquals(
            4f / 3f,
            ImageProcessor.targetAspectRatio(CropAspectMode.RATIO_4_3, 1080, 2400, 1920, 1080),
            1e-4f
        )
        assertEquals(
            16f / 9f,
            ImageProcessor.targetAspectRatio(CropAspectMode.RATIO_16_9, 1080, 2400, 1920, 1080),
            1e-4f
        )
        assertEquals(
            1f,
            ImageProcessor.targetAspectRatio(CropAspectMode.RATIO_1_1, 1080, 2400, 1920, 1080),
            1e-4f
        )
        assertEquals(
            16f / 9f,
            ImageProcessor.targetAspectRatio(CropAspectMode.FREE, 1080, 2400, 1920, 1080),
            1e-4f
        )
    }

    @Test
    fun computeOutputDimensions_preservesAspectRatioForWideCanvas() {
        val targetRatio = 1.8f
        val (w, h) = ImageProcessor.computeOutputDimensions(
            targetRatio = targetRatio,
            deviceHeight = 2400,
            sourceHeight = 3200
        )
        assertTrue("Width must be <= 4096, was $w", w <= 4096)
        assertTrue("Height must be <= 4096, was $h", h <= 4096)
        assertEquals(targetRatio, w.toFloat() / h.toFloat(), 0.01f)
    }

    @Test
    fun computeOutputDimensions_preservesAspectRatioForPortraitDevice() {
        val targetRatio = 1080f / 2400f
        val (w, h) = ImageProcessor.computeOutputDimensions(
            targetRatio = targetRatio,
            deviceHeight = 2400,
            sourceHeight = 2000
        )
        assertEquals(1080, w)
        assertEquals(2400, h)
    }

    @Test
    fun computeOutputDimensions_preservesAspectRatioFor720pDevice() {
        val targetRatio = 720f / 1280f
        val (w, h) = ImageProcessor.computeOutputDimensions(
            targetRatio = targetRatio,
            deviceHeight = 1280,
            sourceHeight = 1280
        )
        assertEquals(720, w)
        assertEquals(1280, h)
    }

    @Test
    fun clampCropGesture_cropFillClampsScaleAndPanStrictly() {
        // Square image (1000x1000) in portrait 0.5 canvas:
        // renderedWNorm = (1.0 / 0.5) * 1.0 = 2.0 => maxOffX = 0.5, maxOffY = 0.0
        val initial = CropParams(fillMode = CanvasFillMode.CROP_FILL, scale = 1f, offsetX = 0f, offsetY = 0f)
        val clamped = ImageProcessor.clampCropGesture(
            crop = initial,
            imageWidth = 1000,
            imageHeight = 1000,
            scaleDelta = 0.5f, // should clamp to min 1f
            panXNorm = 2.0f,   // should clamp to 0.5f
            panYNorm = 0.5f,   // should clamp to 0f
            canvasAspectRatio = 0.5f
        )
        assertEquals(1f, clamped.scale, 1e-4f)
        assertEquals(0.5f, clamped.offsetX, 1e-4f)
        assertEquals(0f, clamped.offsetY, 1e-4f)
    }

    @Test
    fun clampCropGesture_cropFillRespectsRotation90() {
        // 2000x1000 rotated 90 deg becomes 1000x2000 (aspect 0.5), matching 0.5 canvas -> maxOffX=0, maxOffY=0
        val rotated = CropParams(
            fillMode = CanvasFillMode.CROP_FILL,
            rotationDegrees = 90,
            scale = 1f
        )
        val clamped = ImageProcessor.clampCropGesture(
            crop = rotated,
            imageWidth = 2000,
            imageHeight = 1000,
            scaleDelta = 1f,
            panXNorm = 0.3f,
            panYNorm = -0.3f,
            canvasAspectRatio = 0.5f
        )
        assertEquals(0f, clamped.offsetX, 1e-4f)
        assertEquals(0f, clamped.offsetY, 1e-4f)
    }

    @Test
    fun clampCropGesture_blurModeAllowsZoomOutToHalf() {
        val initial = CropParams(fillMode = CanvasFillMode.BLUR_BACKGROUND, scale = 1f)
        val clamped = ImageProcessor.clampCropGesture(
            crop = initial,
            imageWidth = 1000,
            imageHeight = 1000,
            scaleDelta = 0.3f,
            panXNorm = 1.0f,
            panYNorm = -1.0f,
            canvasAspectRatio = 0.5f
        )
        assertEquals(0.5f, clamped.scale, 1e-4f)
        assertEquals(0.45f, clamped.offsetX, 1e-4f)
        assertEquals(-0.45f, clamped.offsetY, 1e-4f)
    }

    @Test
    fun formatUpscaleEta_formatsSecondsAndMinutesAccurately() {
        assertNull(ImageProcessor.formatUpscaleEta(0.02f, 500L))
        assertNull(ImageProcessor.formatUpscaleEta(0.5f, 200L))
        assertNull(ImageProcessor.formatUpscaleEta(1.0f, 5000L))

        assertEquals("约剩 10s", ImageProcessor.formatUpscaleEta(0.5f, 10_000L))
        assertEquals("约剩 1分30秒", ImageProcessor.formatUpscaleEta(0.25f, 30_000L))
        assertEquals("约剩 2分", ImageProcessor.formatUpscaleEta(0.5f, 120_000L))
    }

    @Test
    fun computeUpscalePlan_handlesUncappedCappedAndExtremeAspectRatio() {
        val uncapped = ImageProcessor.computeUpscalePlan(1000, 1500, scaleFactor = 2, maxOutputSide = 6144)
        assertEquals(ImageProcessor.UpscalePlan(1000, 1500, 2000, 3000, isCapped = false), uncapped)

        val capped = ImageProcessor.computeUpscalePlan(2000, 3000, scaleFactor = 4, maxOutputSide = 6144)
        assertTrue(capped.isCapped)
        assertEquals(1024, capped.inputWidth)
        assertEquals(1536, capped.inputHeight)
        assertEquals(4096, capped.outputWidth)
        assertEquals(6144, capped.outputHeight)

        // Extreme aspect ratio: short side must clamp to >= 64 before scaling
        val extreme = ImageProcessor.computeUpscalePlan(100, 10000, scaleFactor = 4, maxOutputSide = 4096)
        assertTrue(extreme.isCapped)
        assertEquals(64, extreme.inputWidth)
        assertEquals(256, extreme.outputWidth)
        assertEquals(4096, extreme.outputHeight)
    }

    @Test
    fun edgeColorPalette_verticalForMatchesClockwiseRotation() {
        val palette = ImageProcessor.EdgeColorPalette(
            top = 0x110000,
            bottom = 0x220000,
            left = 0x330000,
            right = 0x440000
        )
        assertEquals(0x110000 to 0x220000, palette.verticalFor(0))
        assertEquals(0x330000 to 0x440000, palette.verticalFor(90))
        assertEquals(0x220000 to 0x110000, palette.verticalFor(180))
        assertEquals(0x440000 to 0x330000, palette.verticalFor(270))
        assertEquals(0x440000 to 0x330000, palette.verticalFor(-90))
    }

    @Test
    fun computeOutputDimensions_preservesUpscaledResolutionAbove4KWhenAllowed() {
        val targetRatio = 9f / 16f
        val (w, h) = ImageProcessor.computeOutputDimensions(
            targetRatio = targetRatio,
            deviceHeight = 2400,
            sourceHeight = 6144,
            maxSide = 6144
        )
        assertEquals(3456, w)
        assertEquals(6144, h)
    }
}
