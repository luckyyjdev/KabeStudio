#include <jni.h>
#include <android/asset_manager_jni.h>
#include <android/bitmap.h>
#include <android/log.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

#include "cpu.h"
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

class BitmapPixelLock {
public:
    BitmapPixelLock(JNIEnv* env, jobject bitmap) : env_(env), bitmap_(bitmap) {}
    ~BitmapPixelLock() {
        if (locked_) {
            AndroidBitmap_unlockPixels(env_, bitmap_);
        }
    }
    BitmapPixelLock(const BitmapPixelLock&) = delete;
    BitmapPixelLock& operator=(const BitmapPixelLock&) = delete;

    bool lock(void** pixels) {
        if (AndroidBitmap_lockPixels(env_, bitmap_, pixels) == ANDROID_BITMAP_RESULT_SUCCESS) {
            locked_ = true;
            return true;
        }
        return false;
    }

private:
    JNIEnv* env_;
    jobject bitmap_;
    bool locked_ = false;
};

struct CachedNet {
    std::string paramPath;
    std::string binPath;
    bool enableVulkan = false;
    std::shared_ptr<ncnn::Net> net;
};

// Heap-allocated singletons avoid static destruction order fiasco against ncnn's Vulkan globals on process exit.
std::mutex& netCacheMutex() {
    static auto* mtx = new std::mutex();
    return *mtx;
}

CachedNet& netCache() {
    static auto* cache = new CachedNet();
    return *cache;
}

std::shared_ptr<ncnn::Net> getOrLoadNet(
    AAssetManager* mgr,
    const std::string& paramPath,
    const std::string& binPath,
    bool enableVulkan,
    int* outError
) {
    {
        std::lock_guard<std::mutex> lock(netCacheMutex());
        CachedNet& cached = netCache();
        if (cached.net &&
            cached.paramPath == paramPath &&
            cached.binPath == binPath &&
            cached.enableVulkan == enableVulkan) {
            return cached.net;
        }
    }

    auto net = std::make_shared<ncnn::Net>();
    net->opt.use_vulkan_compute = enableVulkan;
    net->opt.use_fp16_packed = true;
    net->opt.use_fp16_storage = true;
    net->opt.use_fp16_arithmetic = false;
    net->opt.use_int8_storage = false;
    const int bigCores = ncnn::get_big_cpu_count();
    net->opt.num_threads = std::max(1, bigCores > 0 ? bigCores : 4);

    if (net->load_param(mgr, paramPath.c_str()) != 0) {
        LOGE("Failed to load param: %s", paramPath.c_str());
        *outError = -7;
        return nullptr;
    }
    if (net->load_model(mgr, binPath.c_str()) != 0) {
        LOGE("Failed to load model: %s", binPath.c_str());
        *outError = -8;
        return nullptr;
    }

    {
        std::lock_guard<std::mutex> lock(netCacheMutex());
        CachedNet& cached = netCache();
        cached.paramPath = paramPath;
        cached.binPath = binPath;
        cached.enableVulkan = enableVulkan;
        cached.net = net;
    }
    LOGI("Loaded and cached model %s (vulkan=%d, threads=%d)",
         paramPath.c_str(), enableVulkan ? 1 : 0, net->opt.num_threads);
    return net;
}

std::once_flag g_gpuInitOnce;
bool g_gpuInitSuccess = false;

} // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_bgstudio_app_upscale_AnimeUpscaler_nativeReleaseCache(JNIEnv* /*env*/, jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(netCacheMutex());
    CachedNet& cached = netCache();
    if (cached.net) {
        cached.net.reset();
        cached.paramPath.clear();
        cached.binPath.clear();
        cached.enableVulkan = false;
        LOGI("Released cached ncnn::Net");
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_bgstudio_app_upscale_AnimeUpscaler_nativeInitGpu(JNIEnv* /*env*/, jobject /*thiz*/) {
    std::call_once(g_gpuInitOnce, []() {
        int ret = ncnn::create_gpu_instance();
        if (ret != 0) {
            LOGE("ncnn::create_gpu_instance failed: %d", ret);
            g_gpuInitSuccess = false;
            return;
        }
        int gpu_count = ncnn::get_gpu_count();
        LOGI("ncnn Vulkan initialized, gpu_count=%d", gpu_count);
        g_gpuInitSuccess = gpu_count > 0;
    });
    return g_gpuInitSuccess ? JNI_TRUE : JNI_FALSE;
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

    if (inW <= 0 || inH <= 0 || outW <= 0 || outH <= 0 || scale <= 0 || scale > 8) {
        LOGE("Invalid upscale dimensions/scale: in=%dx%d out=%dx%d scale=%d", inW, inH, outW, outH, scale);
        return -4;
    }

    const int64_t expectedOutW = static_cast<int64_t>(inW) * static_cast<int64_t>(scale);
    const int64_t expectedOutH = static_cast<int64_t>(inH) * static_cast<int64_t>(scale);
    if (expectedOutW != outW || expectedOutH != outH) {
        LOGE("Output dimensions (%dx%d) do not match input (%dx%d) * %d", outW, outH, inW, inH, scale);
        return -4;
    }

    void* inPixelsRaw = nullptr;
    void* outPixelsRaw = nullptr;
    BitmapPixelLock inLock(env, inputBitmap);
    if (!inLock.lock(&inPixelsRaw)) {
        LOGE("Failed to lock input bitmap pixels");
        return -5;
    }
    BitmapPixelLock outLock(env, outputBitmap);
    if (!outLock.lock(&outPixelsRaw)) {
        LOGE("Failed to lock output bitmap pixels");
        return -6;
    }

    auto* inPixels = static_cast<const uint8_t*>(inPixelsRaw);
    auto* outPixels = static_cast<uint8_t*>(outPixelsRaw);

    const bool enableVulkan = (useVulkan == JNI_TRUE) && (ncnn::get_gpu_count() > 0);
    int loadErr = 0;
    std::shared_ptr<ncnn::Net> net = getOrLoadNet(mgr, paramPath, binPath, enableVulkan, &loadErr);
    if (!net) {
        return loadErr;
    }

    const auto& inputIndexes = net->input_indexes();
    const auto& outputIndexes = net->output_indexes();
    if (inputIndexes.empty() || outputIndexes.empty()) {
        LOGE("Model has no input/output blobs");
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
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                onProgressMethod = nullptr;
                isCancelledMethod = nullptr;
            }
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
                jboolean cancelled = env->CallBooleanMethod(listener, isCancelledMethod);
                if (env->ExceptionCheck()) {
                    LOGE("Exception thrown in isCancelled callback");
                    env->ExceptionClear();
                    return -98;
                }
                if (cancelled == JNI_TRUE) {
                    LOGI("Upscale cancelled at tile (%d,%d)", tx, ty);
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

            ncnn::Extractor ex = net->create_extractor();
            ex.input(inputIdx, inMat);

            ncnn::Mat outMat;
            int exRet = ex.extract(outputIdx, outMat);
            if (exRet != 0 || outMat.empty()) {
                LOGE("Extractor failed on tile (%d,%d): %d", tx, ty, exRet);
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
                if (env->ExceptionCheck()) {
                    LOGE("Exception thrown in onProgress callback");
                    env->ExceptionClear();
                    return -98;
                }
            }
        }
    }

    LOGI("Upscale completed (%dx%d -> %dx%d, vulkan=%d)", inW, inH, outW, outH, enableVulkan ? 1 : 0);
    return 0;
}
