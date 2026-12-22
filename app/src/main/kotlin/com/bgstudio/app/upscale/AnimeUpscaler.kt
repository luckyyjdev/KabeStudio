package com.bgstudio.app.upscale

import android.app.ActivityManager
import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import com.bgstudio.app.domain.ImageProcessor
import com.bgstudio.app.domain.UpscaleModelFamily
import com.bgstudio.app.domain.UpscaleScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

interface UpscaleProgressListener {
    fun onProgress(progress: Float)
    fun isCancelled(): Boolean
}

data class UpscaleResult(
    val bitmap: Bitmap,
    val usedVulkan: Boolean,
    val elapsedMs: Long
)

object AnimeUpscaler {
    private val nativeLoaded = AtomicBoolean(false)
    private val gpuInitMutex = Mutex()
    private val upscaleMutex = Mutex()
    @Volatile
    private var gpuInitialized = false
    @Volatile
    private var gpuAvailable = false

    init {
        try {
            System.loadLibrary("ncnn")
            System.loadLibrary("bgstudio_upscaler")
            nativeLoaded.set(true)
        } catch (_: UnsatisfiedLinkError) {
            nativeLoaded.set(false)
        }
    }

    val isNativeAvailable: Boolean
        get() = nativeLoaded.get()

    suspend fun checkVulkanSupported(): Boolean = withContext(Dispatchers.Default) {
        if (!nativeLoaded.get()) return@withContext false
        if (!gpuInitialized) {
            gpuInitMutex.withLock {
                if (!gpuInitialized) {
                    gpuAvailable = runCatching { nativeInitGpu() }.getOrDefault(false)
                    gpuInitialized = true
                }
            }
        }
        gpuAvailable
    }

    fun releaseModelCache() {
        if (nativeLoaded.get()) {
            runCatching { nativeReleaseCache() }
        }
    }

    private external fun nativeReleaseCache()
    private external fun nativeInitGpu(): Boolean
    private external fun nativeUpscaleBitmap(
        assetManager: AssetManager,
        paramPath: String,
        binPath: String,
        inputBitmap: Bitmap,
        outputBitmap: Bitmap,
        scale: Int,
        tileSize: Int,
        tilePad: Int,
        useVulkan: Boolean,
        listener: UpscaleProgressListener?
    ): Int

    fun chooseAutoTileSize(context: Context, useVulkan: Boolean): Int {
        val totalRamGb = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            memInfo.totalMem / (1024L * 1024L * 1024L)
        }.getOrDefault(6L)

        return if (useVulkan) {
            when {
                totalRamGb >= 8L -> 256
                totalRamGb >= 6L -> 200
                else -> 160
            }
        } else {
            if (totalRamGb <= 4L) 128 else 160
        }
    }

    suspend fun upscale(
        context: Context,
        source: Bitmap,
        family: UpscaleModelFamily,
        scale: UpscaleScale,
        preferVulkan: Boolean = true,
        tileSizeOverride: Int? = null,
        maxOutputSide: Int? = 6144,
        cancelFlag: AtomicBoolean,
        onProgress: (Float) -> Unit
    ): Result<UpscaleResult> = withContext(Dispatchers.Default) {
        upscaleMutex.withLock {
            runCatching {
                if (cancelFlag.get()) {
                    throw CancellationException("已取消超分")
                }
                if (!nativeLoaded.get()) {
                    error("本地超分引擎未能加载（当前设备架构不支持）")
                }

            val startMs = System.currentTimeMillis()
            val factor = scale.factor

            val plan = ImageProcessor.computeUpscalePlan(
                sourceWidth = source.width,
                sourceHeight = source.height,
                scaleFactor = factor,
                maxOutputSide = maxOutputSide
            )
            val scaledOrSource = if (plan.isCapped) {
                Bitmap.createScaledBitmap(source, plan.inputWidth, plan.inputHeight, true)
            } else {
                source
            }
            val safeInput = if (scaledOrSource.config != Bitmap.Config.ARGB_8888) {
                val converted = scaledOrSource.copy(Bitmap.Config.ARGB_8888, false)
                if (scaledOrSource !== source) {
                    scaledOrSource.recycle()
                }
                converted ?: error("无法转换图片为 ARGB_8888 格式")
            } else {
                scaledOrSource
            }

            var activeUseVulkan = if (preferVulkan) checkVulkanSupported() else false

            fun runPass(
                input: Bitmap,
                paramPath: String,
                binPath: String,
                passScale: Int,
                progressStart: Float,
                progressSpan: Float
            ): Bitmap {
                val outW = input.width * passScale
                val outH = input.height * passScale
                val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                val listener = object : UpscaleProgressListener {
                    override fun onProgress(progress: Float) {
                        onProgress((progressStart + progress.coerceIn(0f, 1f) * progressSpan).coerceIn(0f, 1f))
                    }

                    override fun isCancelled(): Boolean = cancelFlag.get()
                }
                val initialTileSize = (tileSizeOverride ?: chooseAutoTileSize(context, activeUseVulkan)).coerceIn(96, 400)
                val code = try {
                    var resultCode = nativeUpscaleBitmap(
                        assetManager = context.assets,
                        paramPath = paramPath,
                        binPath = binPath,
                        inputBitmap = input,
                        outputBitmap = out,
                        scale = passScale,
                        tileSize = initialTileSize,
                        tilePad = family.tilePad,
                        useVulkan = activeUseVulkan,
                        listener = listener
                    )
                    // Auto step-down retry on low-memory extractor failure
                    if (resultCode == -10 && initialTileSize > 128 && !cancelFlag.get()) {
                        resultCode = nativeUpscaleBitmap(
                            assetManager = context.assets,
                            paramPath = paramPath,
                            binPath = binPath,
                            inputBitmap = input,
                            outputBitmap = out,
                            scale = passScale,
                            tileSize = 128,
                            tilePad = family.tilePad,
                            useVulkan = activeUseVulkan,
                            listener = listener
                        )
                    }
                    // Automatic CPU fallback if Vulkan extractor still fails (driver bug / VRAM exhaustion)
                    if (resultCode == -10 && activeUseVulkan && !cancelFlag.get()) {
                        activeUseVulkan = false
                        val cpuTileSize = (tileSizeOverride ?: chooseAutoTileSize(context, false)).coerceIn(96, 400)
                        resultCode = nativeUpscaleBitmap(
                            assetManager = context.assets,
                            paramPath = paramPath,
                            binPath = binPath,
                            inputBitmap = input,
                            outputBitmap = out,
                            scale = passScale,
                            tileSize = cpuTileSize,
                            tilePad = family.tilePad,
                            useVulkan = false,
                            listener = listener
                        )
                    }
                    resultCode
                } catch (t: Throwable) {
                    out.recycle()
                    throw t
                }
                if (code == -99) {
                    out.recycle()
                    throw CancellationException("已取消超分")
                }
                if (code != 0) {
                    out.recycle()
                    error("AI 超分推理失败 (错误码: $code)")
                }
                return out
            }

            try {
                val finalOutput = if (scale == UpscaleScale.X4 && family.param4x != null && family.bin4x != null) {
                    // Single-pass native 4x (Real-ESRGAN 4x)
                    runPass(safeInput, family.param4x, family.bin4x, 4, 0f, 1f)
                } else if (scale == UpscaleScale.X4) {
                    // Seamless 2-pass 2x -> 2x (Real-CUGAN 4x)
                    val mid = runPass(safeInput, family.param2x, family.bin2x, 2, 0f, 0.25f)
                    try {
                        runPass(mid, family.param2x, family.bin2x, 2, 0.25f, 0.75f)
                    } finally {
                        mid.recycle()
                    }
                } else {
                    // Single-pass 2x
                    runPass(safeInput, family.param2x, family.bin2x, 2, 0f, 1f)
                }

                if (cancelFlag.get()) {
                    finalOutput.recycle()
                    throw CancellationException("已取消超分")
                }

                onProgress(1f)
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                UpscaleResult(
                    bitmap = finalOutput,
                    usedVulkan = activeUseVulkan,
                    elapsedMs = elapsed
                )
                } finally {
                    if (safeInput !== source) {
                        safeInput.recycle()
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }
        }
    }
}
