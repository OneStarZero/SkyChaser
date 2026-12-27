#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>

#include <ncnn/net.h>
#include <ncnn/mat.h>

#include <algorithm>
#include <cmath>
#include <cstring>
#include <mutex>
#include <thread>
#include <vector>

#define SKY_TAG "SkyNcnn"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, SKY_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, SKY_TAG, __VA_ARGS__)

namespace {

constexpr const char* kInputName = "images";
constexpr const char* kOutputName = "output0";
constexpr const char* kOutputFallback = "output";

struct SkyNet {
    ncnn::Net net;
    int numClasses = 0;
    int inputSize = 640;
    bool ok = false;
    std::mutex mtx;
};

struct Box {
    float x1, y1, x2, y2;
    float score;
    int cls;
};

float boxIou(const Box& a, const Box& b) {
    const float xx1 = std::max(a.x1, b.x1);
    const float yy1 = std::max(a.y1, b.y1);
    const float xx2 = std::min(a.x2, b.x2);
    const float yy2 = std::min(a.y2, b.y2);
    const float w = std::max(0.f, xx2 - xx1);
    const float h = std::max(0.f, yy2 - yy1);
    const float inter = w * h;
    const float areaA = std::max(0.f, a.x2 - a.x1) * std::max(0.f, a.y2 - a.y1);
    const float areaB = std::max(0.f, b.x2 - b.x1) * std::max(0.f, b.y2 - b.y1);
    const float denom = areaA + areaB - inter;
    return denom > 1e-6f ? inter / denom : 0.f;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_sky_chaser_nativebridge_NcnnBridge_nativeInit(
        JNIEnv* env, jclass, jstring jParamPath, jstring jBinPath,
        jint numClasses, jint inputSize) {
    if (jParamPath == nullptr || jBinPath == nullptr) return 0;
    if (numClasses <= 0 || inputSize <= 0) return 0;

    const char* paramPath = env->GetStringUTFChars(jParamPath, nullptr);
    const char* binPath = env->GetStringUTFChars(jBinPath, nullptr);
    if (paramPath == nullptr || binPath == nullptr) {
        if (paramPath) env->ReleaseStringUTFChars(jParamPath, paramPath);
        if (binPath) env->ReleaseStringUTFChars(jBinPath, binPath);
        return 0;
    }

    SkyNet* h = new SkyNet();
    h->numClasses = numClasses;
    h->inputSize = inputSize;

    unsigned int hw = std::thread::hardware_concurrency();
    h->net.opt.num_threads = (int) std::max(1u, std::min(4u, hw ? hw : 4u));
    h->net.opt.use_packing_layout = true;
    h->net.opt.use_vulkan_compute = false;

    const int rp = h->net.load_param(paramPath);
    const int rm = h->net.load_model(binPath);

    env->ReleaseStringUTFChars(jParamPath, paramPath);
    env->ReleaseStringUTFChars(jBinPath, binPath);

    if (rp != 0 || rm != 0) {
        LOGE("load ncnn model failed: param=%d bin=%d", rp, rm);
        delete h;
        return 0;
    }

    h->ok = true;
    LOGI("ncnn init ok: classes=%d input=%d threads=%d",
         numClasses, inputSize, h->net.opt.num_threads);
    return reinterpret_cast<jlong>(h);
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_sky_chaser_nativebridge_NcnnBridge_nativeDetect(
        JNIEnv* env, jclass, jlong handle, jobject bitmap,
        jfloat confThreshold, jfloat iouThreshold) {
    SkyNet* h = reinterpret_cast<SkyNet*>(handle);
    if (h == nullptr || !h->ok || bitmap == nullptr) return nullptr;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return nullptr;
    }
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        LOGE("bitmap format not RGBA_8888: %d", (int) info.format);
        return nullptr;
    }
    if (info.width == 0 || info.height == 0) return nullptr;

    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return nullptr;
    }

    const int srcW = (int) info.width;
    const int srcH = (int) info.height;
    const int stride = (int) info.stride;
    const unsigned char* base = static_cast<const unsigned char*>(pixels);

    // Bitmap 行跨度可能带对齐填充，ncnn from_pixels_resize 需要紧凑数据
    std::vector<unsigned char> packed;
    const unsigned char* data = base;
    if (stride != srcW * 4) {
        packed.resize(static_cast<size_t>(srcW) * srcH * 4);
        for (int y = 0; y < srcH; ++y) {
            std::memcpy(packed.data() + static_cast<size_t>(y) * srcW * 4,
                        base + static_cast<size_t>(y) * stride,
                        static_cast<size_t>(srcW) * 4);
        }
        data = packed.data();
    }

    const int inSize = h->inputSize;
    const float scale = std::min(static_cast<float>(inSize) / srcW,
                                 static_cast<float>(inSize) / srcH);
    const int newW = std::max(1, static_cast<int>(std::lround(srcW * scale)));
    const int newH = std::max(1, static_cast<int>(std::lround(srcH * scale)));
    const int padX = (inSize - newW) / 2;
    const int padY = (inSize - newH) / 2;
    const int padRight = inSize - newW - padX;
    const int padBottom = inSize - newH - padY;

    ncnn::Mat resized = ncnn::Mat::from_pixels_resize(
            data, ncnn::Mat::PIXEL_RGBA2RGB, srcW, srcH, newW, newH);
    AndroidBitmap_unlockPixels(env, bitmap);
    if (resized.empty()) return nullptr;

    static const float normVals[3] = {1.f / 255.f, 1.f / 255.f, 1.f / 255.f};
    resized.substract_mean_normalize(nullptr, normVals);

    ncnn::Mat input;
    if (padX == 0 && padY == 0 && padRight == 0 && padBottom == 0) {
        input = resized;
    } else {
        ncnn::copy_make_border(resized, input, padY, padBottom, padX, padRight,
                               ncnn::BORDER_CONSTANT, 114.f / 255.f);
    }
    if (input.empty()) return nullptr;

    std::vector<Box> cands;

    {
        std::lock_guard<std::mutex> guard(h->mtx);

        ncnn::Extractor ex = h->net.create_extractor();
        ex.set_light_mode(true);

        int ret = ex.input(kInputName, input);
        if (ret != 0) {
            LOGE("input blob '%s' not found, ret=%d", kInputName, ret);
            return nullptr;
        }

        ncnn::Mat out;
        ret = ex.extract(kOutputName, out);
        if (ret != 0 || out.empty()) {
            ret = ex.extract(kOutputFallback, out);
        }
        if (ret != 0 || out.empty()) {
            LOGE("extract output failed, ret=%d", ret);
            return nullptr;
        }

        const int numAttrs = 4 + h->numClasses; // cx, cy, w, h + N 类分数

        int rows = 0, cols = 0;
        if (out.dims == 3 || out.dims == 2) {
            rows = out.h;
            cols = out.w;
        } else if (out.dims == 1) {
            rows = 1;
            cols = out.w;
        } else {
            LOGE("unexpected output dims=%d c=%d h=%d w=%d d=%d",
                 out.dims, out.c, out.h, out.w, out.d);
            return nullptr;
        }

        if (rows != numAttrs && cols != numAttrs) {
            LOGE("unexpected output shape rows=%d cols=%d numAttrs=%d",
                 rows, cols, numAttrs);
            return nullptr;
        }

        // 兼容 [1, 4+cls, 8400] 与 [1, 8400, 4+cls] 两种转置布局
        const bool attrInRows = (rows == numAttrs);
        const int anchors = attrInRows ? cols : rows;
        ncnn::Mat ch = (out.dims == 3) ? out.channel(0) : out;

        auto at = [&](int attr, int anchor) -> float {
            if (attrInRows) {
                const float* r = ch.row(attr);
                return r[anchor];
            } else {
                const float* r = ch.row(anchor);
                return r[attr];
            }
        };

        cands.reserve(256);
        for (int a = 0; a < anchors; ++a) {
            int bestCls = -1;
            float bestScore = confThreshold;
            for (int c = 0; c < h->numClasses; ++c) {
                const float s = at(4 + c, a);
                if (s > bestScore) {
                    bestScore = s;
                    bestCls = c;
                }
            }
            if (bestCls < 0) continue;

            const float cx = at(0, a);
            const float cy = at(1, a);
            const float bw = at(2, a);
            const float bh = at(3, a);

            float x1 = (cx - bw * 0.5f - padX) / scale;
            float y1 = (cy - bh * 0.5f - padY) / scale;
            float x2 = (cx + bw * 0.5f - padX) / scale;
            float y2 = (cy + bh * 0.5f - padY) / scale;

            x1 = std::max(0.f, std::min(x1, static_cast<float>(srcW)));
            y1 = std::max(0.f, std::min(y1, static_cast<float>(srcH)));
            x2 = std::max(0.f, std::min(x2, static_cast<float>(srcW)));
            y2 = std::max(0.f, std::min(y2, static_cast<float>(srcH)));
            if (x2 <= x1 || y2 <= y1) continue;

            cands.push_back({x1, y1, x2, y2, bestScore, bestCls});
        }
    }

    if (cands.empty()) {
        return env->NewFloatArray(0);
    }

    std::sort(cands.begin(), cands.end(),
              [](const Box& a, const Box& b) { return a.score > b.score; });

    std::vector<Box> keep;
    keep.reserve(std::min<size_t>(cands.size(), 64));
    std::vector<unsigned char> removed(cands.size(), 0);
    const size_t maxDet = 100;

    for (size_t i = 0; i < cands.size() && keep.size() < maxDet; ++i) {
        if (removed[i]) continue;
        keep.push_back(cands[i]);
        for (size_t j = i + 1; j < cands.size(); ++j) {
            if (removed[j]) continue;
            if (cands[j].cls != cands[i].cls) continue;
            if (boxIou(cands[i], cands[j]) > iouThreshold) removed[j] = 1;
        }
    }

    const jsize outLen = static_cast<jsize>(keep.size() * 6);
    jfloatArray arr = env->NewFloatArray(outLen);
    if (arr == nullptr) return nullptr;

    std::vector<jfloat> buf;
    buf.reserve(outLen);
    for (const Box& b : keep) {
        buf.push_back(static_cast<jfloat>(b.cls));
        buf.push_back(static_cast<jfloat>(b.score));
        buf.push_back(static_cast<jfloat>(b.x1));
        buf.push_back(static_cast<jfloat>(b.y1));
        buf.push_back(static_cast<jfloat>(b.x2));
        buf.push_back(static_cast<jfloat>(b.y2));
    }
    if (!buf.empty()) {
        env->SetFloatArrayRegion(arr, 0, outLen, buf.data());
    }
    return arr;
}

extern "C" JNIEXPORT void JNICALL
Java_com_sky_chaser_nativebridge_NcnnBridge_nativeRelease(
        JNIEnv*, jclass, jlong handle) {
    SkyNet* h = reinterpret_cast<SkyNet*>(handle);
    if (h != nullptr) {
        h->ok = false;
        delete h;
    }
}
