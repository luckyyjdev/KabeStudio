package com.bgstudio.app.upscale

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import com.bgstudio.app.domain.UpscaleModelFamily
import com.bgstudio.app.domain.UpscaleScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
    private val gpuInitialized = AtomicBoolean(false)
    private val gpuAvailable = AtomicBoolean(false)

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
        if (!gpuInitialized.get()) {
            val ok = runCatching { nativeInitGpu() }.getOrDefault(false)
            gpuAvailable.set(ok)
            gpuInitialized.set(true)
        }
        gpuAvailable.get()
    }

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

    suspend fun upscale(
        context: Context,
        source: Bitmap,
        family: UpscaleModelFamily,
        scale: UpscaleScale,
        preferVulkan: Boolean = true,
        tileSizeOverride: Int = 200,
        maxOutputSide: Int? = 6144,
        cancelFlag: AtomicBoolean,
        onProgress: (Float) -> Unit
    ): Result<UpscaleResult> = withContext(Dispatchers.Default) {
        runCatching {
            if (!nativeLoaded.get()) {
                error("本地超分引擎未能加载（当前设备架构不支持）")
            }

            val startMs = System.currentTimeMillis()
            val factor = scale.factor

            val safeInput = if (
                maxOutputSide != null &&
                (source.width * factor > maxOutputSide || source.height * factor > maxOutputSide)
            ) {
                val f = maxOutputSide.toFloat() / maxOf(source.width * factor, source.height * factor)
                val targetW = (source.width * f).toInt().coerceAtLeast(64)
                val targetH = (source.height * f).toInt().coerceAtLeast(64)
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            } else {
                if (source.config != Bitmap.Config.ARGB_8888) {
                    source.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    source
                }
            }

            val useVulkan = if (preferVulkan) {
                if (!gpuInitialized.get()) {
                    val ok = nativeInitGpu()
                    gpuAvailable.set(ok)
                    gpuInitialized.set(true)
                }
                gpuAvailable.get()
            } else {
                false
            }

            val effectiveTileSize = tileSizeOverride.coerceIn(96, 400)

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
                val code = nativeUpscaleBitmap(
                    assetManager = context.assets,
                    paramPath = paramPath,
                    binPath = binPath,
                    inputBitmap = input,
                    outputBitmap = out,
                    scale = passScale,
                    tileSize = effectiveTileSize,
                    tilePad = family.tilePad,
                    useVulkan = useVulkan,
                    listener = listener
                )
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

                onProgress(1f)
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                UpscaleResult(
                    bitmap = finalOutput,
                    usedVulkan = useVulkan,
                    elapsedMs = elapsed
                )
            } finally {
                if (safeInput !== source) {
                    safeInput.recycle()
                }
            }
        }
    }
}
