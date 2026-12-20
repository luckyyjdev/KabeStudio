#include <jni.h>
#include <android/asset_manager_jni.h>
#include <android/bitmap.h>
#include <android/log.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <string>
#include <vector>

#include "gpu.h"
#include "mat.h"
#include "net.h"

#define LOG_TAG "BGStudioUpscaler"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

std::string jstring_to_std(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    std::string out(chars ? chars : "");
    if (chars) env->ReleaseStringUTFChars(jstr, chars);
    return out;
}

} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_bgstudio_app_upscale_AnimeUpscaler_nativeInitGpu(JNIEnv* /*env*/, jobject /*thiz*/) {
    int ret = ncnn::create_gpu_instance();
    if (ret != 0) {
        LOGE("ncnn::create_gpu_instance failed: %d", ret);
        return JNI_FALSE;
    }
    int gpu_count = ncnn::get_gpu_count();
    LOGI("ncnn Vulkan initialized, gpu_count=%d", gpu_count);
    return gpu_count > 0 ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_bgstudio_app_upscale_AnimeUpscaler_nativeUpscaleBitmap(
    JNIEnv* env,
    jobject /*thiz*/,
    jobject assetManagerObj,
    jstring paramPathJ,
    jstring binPathJ,
    jobject inputBitmap,
    jobject outputBitmap,
    jint scale,
    jint tileSize,
    jint tilePad,
    jboolean useVulkan,
    jobject listener
) {
    AAssetManager* mgr = AAssetManager_fromJava(env, assetManagerObj);
    if (!mgr) {
        LOGE("AssetManager is null");
        return -1;
    }

    const std::string paramPath = jstring_to_std(env, paramPathJ);
    const std::string binPath = jstring_to_std(env, binPathJ);

    AndroidBitmapInfo inInfo{};
    AndroidBitmapInfo outInfo{};
    if (AndroidBitmap_getInfo(env, inputBitmap, &inInfo) != ANDROID_BITMAP_RESULT_SUCCESS ||
        AndroidBitmap_getInfo(env, outputBitmap, &outInfo) != ANDROID_BITMAP_RESULT_SUCCESS) {
        LOGE("AndroidBitmap_getInfo failed");
        return -2;
    }

    if (inInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        outInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        LOGE("Unsupported bitmap format (expected RGBA_8888)");
        return -3;
    }

    const int inW = static_cast<int>(inInfo.width);
    const int inH = static_cast<int>(inInfo.height);
    const int outW = static_cast<int>(outInfo.width);
    const int outH = static_cast<int>(outInfo.height);

    if (outW != inW * scale || outH != inH * scale) {
        LOGE("Output dimensions (%dx%d) do not match input (%dx%d) * %d", outW, outH, inW, inH, scale);
        return -4;
    }

    void* inPixelsRaw = nullptr;
    void* outPixelsRaw = nullptr;
    if (AndroidBitmap_lockPixels(env, inputBitmap, &inPixelsRaw) != ANDROID_BITMAP_RESULT_SUCCESS) {
        LOGE("Failed to lock input bitmap pixels");
        return -5;
    }
    if (AndroidBitmap_lockPixels(env, outputBitmap, &outPixelsRaw) != ANDROID_BITMAP_RESULT_SUCCESS) {
        AndroidBitmap_unlockPixels(env, inputBitmap);
        LOGE("Failed to lock output bitmap pixels");
        return -6;
    }

    auto* inPixels = static_cast<const uint8_t*>(inPixelsRaw);
    auto* outPixels = static_cast<uint8_t*>(outPixelsRaw);

    ncnn::Net net;
    const bool enableVulkan = (useVulkan == JNI_TRUE) && (ncnn::get_gpu_count() > 0);
    net.opt.use_vulkan_compute = enableVulkan;
    net.opt.use_fp16_packed = true;
    net.opt.use_fp16_storage = true;
    net.opt.use_fp16_arithmetic = false;
    net.opt.use_int8_storage = false;
    net.opt.num_threads = 4;

    if (net.load_param(mgr, paramPath.c_str()) != 0) {
        LOGE("Failed to load param: %s", paramPath.c_str());
        AndroidBitmap_unlockPixels(env, outputBitmap);
        AndroidBitmap_unlockPixels(env, inputBitmap);
        return -7;
    }
    if (net.load_model(mgr, binPath.c_str()) != 0) {
        LOGE("Failed to load model: %s", binPath.c_str());
        AndroidBitmap_unlockPixels(env, outputBitmap);
        AndroidBitmap_unlockPixels(env, inputBitmap);
        return -8;
    }

    const auto& inputIndexes = net.input_indexes();
    const auto& outputIndexes = net.output_indexes();
    if (inputIndexes.empty() || outputIndexes.empty()) {
        LOGE("Model has no input/output blobs");
        AndroidBitmap_unlockPixels(env, outputBitmap);
        AndroidBitmap_unlockPixels(env, inputBitmap);
        return -9;
    }
    const int inputIdx = inputIndexes[0];
    const int outputIdx = outputIndexes[0];

    jmethodID onProgressMethod = nullptr;
    jmethodID isCancelledMethod = nullptr;
    if (listener != nullptr) {
        jclass listenerCls = env->GetObjectClass(listener);
        if (listenerCls != nullptr) {
            onProgressMethod = env->GetMethodID(listenerCls, "onProgress", "(F)V");
            isCancelledMethod = env->GetMethodID(listenerCls, "isCancelled", "()Z");
            env->DeleteLocalRef(listenerCls);
        }
    }

    const int safeTileSize = std::max(64, static_cast<int>(tileSize));
    const int safePad = std::max(0, static_cast<int>(tilePad));

    const int tilesX = (inW + safeTileSize - 1) / safeTileSize;
    const int tilesY = (inH + safeTileSize - 1) / safeTileSize;
    const int totalTiles = std::max(1, tilesX * tilesY);
    int completedTiles = 0;

    const float normVals[3] = {1.0f / 255.0f, 1.0f / 255.0f, 1.0f / 255.0f};
    const float denormVals[3] = {255.0f, 255.0f, 255.0f};

    std::vector<uint8_t> tileRgba;
    std::vector<uint8_t> outTileRgb;

    for (int ty = 0; ty < tilesY; ++ty) {
        const int y0 = ty * safeTileSize;
        const int y1 = std::min(y0 + safeTileSize, inH);
        const int tileH = y1 - y0;
        const int extraBottom = (4 - (tileH % 4)) % 4;

        for (int tx = 0; tx < tilesX; ++tx) {
            if (listener != nullptr && isCancelledMethod != nullptr) {
                if (env->CallBooleanMethod(listener, isCancelledMethod) == JNI_TRUE) {
                    LOGI("Upscale cancelled at tile (%d,%d)", tx, ty);
                    AndroidBitmap_unlockPixels(env, outputBitmap);
                    AndroidBitmap_unlockPixels(env, inputBitmap);
                    return -99;
                }
            }

            const int x0 = tx * safeTileSize;
            const int x1 = std::min(x0 + safeTileSize, inW);
            const int tileW = x1 - x0;
            const int extraRight = (4 - (tileW % 4)) % 4;

            const int inTileW = tileW + safePad * 2 + extraRight;
            const int inTileH = tileH + safePad * 2 + extraBottom;

            tileRgba.resize(static_cast<size_t>(inTileW) * inTileH * 4);
            for (int r = 0; r < inTileH; ++r) {
                const int srcY = std::clamp(y0 - safePad + r, 0, inH - 1);
                const uint8_t* srcRow = inPixels + static_cast<size_t>(srcY) * inInfo.stride;
                uint8_t* dstRow = tileRgba.data() + static_cast<size_t>(r) * inTileW * 4;
                for (int c = 0; c < inTileW; ++c) {
                    const int srcX = std::clamp(x0 - safePad + c, 0, inW - 1);
                    const uint8_t* px = srcRow + srcX * 4;
                    dstRow[c * 4 + 0] = px[0];
                    dstRow[c * 4 + 1] = px[1];
                    dstRow[c * 4 + 2] = px[2];
                    dstRow[c * 4 + 3] = 255;
                }
            }

            ncnn::Mat inMat = ncnn::Mat::from_pixels(tileRgba.data(), ncnn::Mat::PIXEL_RGBA2RGB, inTileW, inTileH);
            inMat.substract_mean_normalize(nullptr, normVals);

            ncnn::Extractor ex = net.create_extractor();
            ex.input(inputIdx, inMat);

            ncnn::Mat outMat;
            int exRet = ex.extract(outputIdx, outMat);
            if (exRet != 0 || outMat.empty()) {
                LOGE("Extractor failed on tile (%d,%d): %d", tx, ty, exRet);
                AndroidBitmap_unlockPixels(env, outputBitmap);
                AndroidBitmap_unlockPixels(env, inputBitmap);
                return -10;
            }

            outMat.substract_mean_normalize(nullptr, denormVals);

            const int outTileW = outMat.w;
            const int outTileH = outMat.h;
            outTileRgb.resize(static_cast<size_t>(outTileW) * outTileH * 3);
            outMat.to_pixels(outTileRgb.data(), ncnn::Mat::PIXEL_RGB);

            // Handle both Real-ESRGAN (preserves padded size) and Real-CUGAN (internally crops prepadding)
            const int internalCropX = std::max(0, (inTileW * scale - outTileW) / 2);
            const int internalCropY = std::max(0, (inTileH * scale - outTileH) / 2);
            const int srcOffX = std::max(0, safePad * scale - internalCropX);
            const int srcOffY = std::max(0, safePad * scale - internalCropY);

            const int validW = tileW * scale;
            const int validH = tileH * scale;
            const int dstOffX = x0 * scale;
            const int dstOffY = y0 * scale;

            for (int r = 0; r < validH; ++r) {
                const int sy = std::clamp(srcOffY + r, 0, outTileH - 1);
                const uint8_t* srcPtr = outTileRgb.data() + static_cast<size_t>(sy) * outTileW * 3;
                uint8_t* dstPtr = outPixels + static_cast<size_t>(dstOffY + r) * outInfo.stride + dstOffX * 4;
                for (int c = 0; c < validW; ++c) {
                    const int sx = std::clamp(srcOffX + c, 0, outTileW - 1);
                    dstPtr[c * 4 + 0] = srcPtr[sx * 3 + 0];
                    dstPtr[c * 4 + 1] = srcPtr[sx * 3 + 1];
                    dstPtr[c * 4 + 2] = srcPtr[sx * 3 + 2];
                    dstPtr[c * 4 + 3] = 255;
                }
            }

            completedTiles++;
            if (listener != nullptr && onProgressMethod != nullptr) {
                float progress = static_cast<float>(completedTiles) / static_cast<float>(totalTiles);
                env->CallVoidMethod(listener, onProgressMethod, progress);
            }
        }
    }

    AndroidBitmap_unlockPixels(env, outputBitmap);
    AndroidBitmap_unlockPixels(env, inputBitmap);
    LOGI("Upscale completed (%dx%d -> %dx%d, vulkan=%d)", inW, inH, outW, outH, enableVulkan ? 1 : 0);
    return 0;
}
