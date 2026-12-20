package com.bgstudio.app.upscale

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import com.bgstudio.app.domain.UpscaleModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

interface UpscaleProgressListener {
    fun onProgress(progress: Float)
}

object AnimeUpscaler {
    private val nativeLoaded = AtomicBoolean(false)
    private val gpuInstanceCreated = AtomicBoolean(false)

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
        onProgress: (Float) -> Unit
    ): Result<Bitmap> = withContext(Dispatchers.Default) {
        runCatching {
            if (!nativeLoaded.get()) {
                error("本地超分引擎未能加载（当前设备架构不支持）")
            }

            // Guard against extreme output sizes (> 4608px) that would OOM Android Bitmap allocation
            val maxOutSide = 4608
            val safeInput = if (source.width * model.scale > maxOutSide || source.height * model.scale > maxOutSide) {
                val factor = maxOutSide.toFloat() / maxOf(source.width * model.scale, source.height * model.scale)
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

                val useVulkan = if (!gpuInstanceCreated.get()) {
                    val ok = nativeInitGpu()
                    gpuInstanceCreated.set(ok)
                    ok
                } else {
                    true
                }

                val listener = object : UpscaleProgressListener {
                    override fun onProgress(progress: Float) {
                        onProgress(progress.coerceIn(0f, 1f))
                    }
                }

                val code = nativeUpscaleBitmap(
                    assetManager = context.assets,
                    paramPath = model.paramAsset,
                    binPath = model.binAsset,
                    inputBitmap = safeInput,
                    outputBitmap = output,
                    scale = model.scale,
                    tileSize = model.tileSize,
                    tilePad = model.tilePad,
                    useVulkan = useVulkan,
                    listener = listener
                )

                if (code != 0) {
                    output.recycle()
                    error("AI 超分推理失败 (错误码: $code)")
                }

                onProgress(1f)
                output
            } finally {
                if (safeInput !== source) {
                    safeInput.recycle()
                }
            }
        }
    }
}
