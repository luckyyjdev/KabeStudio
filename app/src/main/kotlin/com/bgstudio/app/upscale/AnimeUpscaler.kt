package com.bgstudio.app.upscale

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import com.bgstudio.app.domain.UpscaleModel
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
        model: UpscaleModel,
        preferVulkan: Boolean = true,
        tileSizeOverride: Int? = null,
        maxOutputSide: Int? = 6144,
        cancelFlag: AtomicBoolean,
        onProgress: (Float) -> Unit
    ): Result<UpscaleResult> = withContext(Dispatchers.Default) {
        runCatching {
            if (!nativeLoaded.get()) {
                error("本地超分引擎未能加载（当前设备架构不支持）")
            }

            val startMs = System.currentTimeMillis()

            val safeInput = if (
                maxOutputSide != null &&
                (source.width * model.scale > maxOutputSide || source.height * model.scale > maxOutputSide)
            ) {
                val factor = maxOutputSide.toFloat() / maxOf(source.width * model.scale, source.height * model.scale)
                val targetW = (source.width * factor).toInt().coerceAtLeast(64)
                val targetH = (source.height * factor).toInt().coerceAtLeast(64)
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            } else {
                if (source.config != Bitmap.Config.ARGB_8888) {
                    source.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    source
                }
            }

            try {
                val outW = safeInput.width * model.scale
                val outH = safeInput.height * model.scale
                val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)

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

                val listener = object : UpscaleProgressListener {
                    override fun onProgress(progress: Float) {
                        onProgress(progress.coerceIn(0f, 1f))
                    }

                    override fun isCancelled(): Boolean = cancelFlag.get()
                }

                val effectiveTileSize = (tileSizeOverride ?: model.tileSize).coerceIn(96, 400)

                val code = nativeUpscaleBitmap(
                    assetManager = context.assets,
                    paramPath = model.paramAsset,
                    binPath = model.binAsset,
                    inputBitmap = safeInput,
                    outputBitmap = output,
                    scale = model.scale,
                    tileSize = effectiveTileSize,
                    tilePad = model.tilePad,
                    useVulkan = useVulkan,
                    listener = listener
                )

                if (code == -99) {
                    output.recycle()
                    throw CancellationException("已取消超分")
                }
                if (code != 0) {
                    output.recycle()
                    error("AI 超分推理失败 (错误码: $code)")
                }

                onProgress(1f)
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                UpscaleResult(
                    bitmap = output,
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
