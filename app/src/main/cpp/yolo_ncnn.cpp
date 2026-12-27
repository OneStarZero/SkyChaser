#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>

#include <ncnn/net.h>
#include <ncnn/mat.h>

#include <algorithm>
#include <cmath>
#include <cstring>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#define SKY_TAG "SkyNcnn"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, SKY_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, SKY_TAG, __VA_ARGS__)

namespace {

struct SkyNet {
    ncnn::Net net;
    int numClasses = 0;
    int inputSize = 640;
    bool ok = false;
    std::string inputName = "images";
    std::string outputName = "output0";
    std::string lastError;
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

void setError(SkyNet* h, const std::string& msg) {
    if (h) h->lastError = msg;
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
    h->net.opt.use_fp16_packed = true;
    h->net.opt.use_fp16_storage = true;
    h->net.opt.use_fp16_arithmetic = true;
    h->net.opt.use_vulkan_compute = false;

    const int rp = h->net.load_param(paramPath);
    const int rm = h->net.load_model(binPath);

    env->ReleaseStringUTFChars(jParamPath, paramPath);
    env->ReleaseStringUTFChars(jBinPath, binPath);

    if (rp != 0 || rm != 0) {
        LOGE("load ncnn model failed: param=%d bin=%d", rp, rm);
        h->lastError = "load_model_failed param=" + std::to_string(rp) + " bin=" + std::to_string(rm);
        delete h;
        return 0;
    }

    const char* in0 = h->net.input_names()[0];
    const char* out0 = h->net.output_names()[0];
    if (in0 != nullptr && in0[0] != '\0') h->inputName = in0;
    if (out0 != nullptr && out0[0] != '\0') h->outputName = out0;

    h->ok = true;
    LOGI("ncnn init ok: classes=%d input=%d threads=%d in='%s' out='%s'",
         numClasses, inputSize, h->net.opt.num_threads,
         h->inputName.c_str(), h->outputName.c_str());
    return reinterpret_cast<jlong>(h);
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_sky_chaser_nativebridge_NcnnBridge_nativeDetect(
        JNIEnv* env, jclass, jlong handle, jobject bitmap,
        jfloat confThreshold, jfloat iouThreshold) {
    SkyNet* h = reinterpret_cast<SkyNet*>(handle);
    if (h == nullptr || !h->ok || bitmap == nullptr) return nullptr;

    h->lastError.clear();

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) {
        setError(h, "bitmap_getInfo_failed");
        return nullptr;
    }
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        setError(h, "bitmap_format_not_RGBA_8888 format=" + std::to_string((int) info.format));
        LOGE("bitmap format not RGBA_8888: %d", (int) info.format);
        return nullptr;
    }
    if (info.width == 0 || info.height == 0) {
        setError(h, "bitmap_size_zero");
        return nullptr;
    }

    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        setError(h, "bitmap_lockPixels_failed");
        return nullptr;
    }

    const int srcW = (int) info.width;
    const int srcH = (int) info.height;
    const int stride = (int) info.stride;
    const unsigned char* base = static_cast<const unsigned char*>(pixels);

    static thread_local std::vector<unsigned char> packed;
    packed.clear();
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
    if (resized.empty()) {
        setError(h, "resize_empty");
        return nullptr;
    }

    static const float normVals[3] = {1.f / 255.f, 1.f / 255.f, 1.f / 255.f};
    resized.substract_mean_normalize(nullptr, normVals);

    ncnn::Mat input;
    if (padX == 0 && padY == 0 && padRight == 0 && padBottom == 0) {
        input = resized;
    } else {
        ncnn::copy_make_border(resized, input, padY, padBottom, padX, padRight,
                               ncnn::BORDER_CONSTANT, 114.f / 255.f);
    }
    if (input.empty()) {
        setError(h, "input_empty");
        return nullptr;
    }

    static thread_local std::vector<Box> cands;
    static thread_local std::vector<const float*> clsRows;
    static thread_local std::vector<Box> keep;
    static thread_local std::vector<unsigned char> removed;
    static thread_local std::vector<jfloat> flat;

    cands.clear();
    if (cands.capacity() < 256) cands.reserve(256);

    {
        std::lock_guard<std::mutex> guard(h->mtx);

        ncnn::Extractor ex = h->net.create_extractor();
        ex.set_light_mode(true);

        int ret = ex.input(h->inputName.c_str(), input);
        if (ret != 0) {
            setError(h, "input_blob_failed name=" + h->inputName + " ret=" + std::to_string(ret));
            LOGE("input blob '%s' not found, ret=%d", h->inputName.c_str(), ret);
            return nullptr;
        }

        ncnn::Mat out;
        ret = ex.extract(h->outputName.c_str(), out);
        if (ret != 0 || out.empty()) {
            ret = ex.extract("output0", out);
        }
        if (ret != 0 || out.empty()) {
            ret = ex.extract("output", out);
        }
        if (ret != 0 || out.empty()) {
            setError(h, "extract_failed name=" + h->outputName + " ret=" + std::to_string(ret));
            LOGE("extract output failed, ret=%d", ret);
            return nullptr;
        }

        const int numAttrs = 4 + h->numClasses;

        int rows = 0, cols = 0;
        if (out.dims == 3 || out.dims == 2) {
            rows = out.h;
            cols = out.w;
        } else if (out.dims == 1) {
            rows = 1;
            cols = out.w;
        } else {
            setError(h, "output_dims_unexpected dims=" + std::to_string(out.dims)
                    + " c=" + std::to_string(out.c)
                    + " h=" + std::to_string(out.h)
                    + " w=" + std::to_string(out.w));
            return nullptr;
        }

        if (rows != numAttrs && cols != numAttrs) {
            setError(h, "output_shape_unexpected rows=" + std::to_string(rows)
                    + " cols=" + std::to_string(cols)
                    + " attrs=" + std::to_string(numAttrs)
                    + " dims=" + std::to_string(out.dims));
            return nullptr;
        }

        const bool attrInRows = (rows == numAttrs);
        const int anchors = attrInRows ? cols : rows;
        ncnn::Mat ch = (out.dims == 3) ? out.channel(0) : out;

        auto addCandidate = [&](float cx, float cy, float bw, float bh, float score, int cls) {
            if (bw <= 0.f || bh <= 0.f) return;

            float x1 = (cx - bw * 0.5f - padX) / scale;
            float y1 = (cy - bh * 0.5f - padY) / scale;
            float x2 = (cx + bw * 0.5f - padX) / scale;
            float y2 = (cy + bh * 0.5f - padY) / scale;

            x1 = std::max(0.f, std::min(x1, static_cast<float>(srcW)));
            y1 = std::max(0.f, std::min(y1, static_cast<float>(srcH)));
            x2 = std::max(0.f, std::min(x2, static_cast<float>(srcW)));
            y2 = std::max(0.f, std::min(y2, static_cast<float>(srcH)));
            if (x2 <= x1 || y2 <= y1) return;

            cands.push_back({x1, y1, x2, y2, score, cls});
        };

        if (attrInRows) {
            // 布局 [attrs, anchors]，每个属性一行，指针只取一次
            const float* rowCx = ch.row(0);
            const float* rowCy = ch.row(1);
            const float* rowW = ch.row(2);
            const float* rowH = ch.row(3);

            clsRows.clear();
            clsRows.reserve(h->numClasses);
            for (int c = 0; c < h->numClasses; ++c) {
                const float* r = ch.row(4 + c);
                clsRows.push_back(r);
            }

            for (int a = 0; a < anchors; ++a) {
                int bestCls = -1;
                float bestScore = confThreshold;
                for (int c = 0; c < h->numClasses; ++c) {
                    const float s = clsRows[c][a];
                    if (s > bestScore) {
                        bestScore = s;
                        bestCls = c;
                    }
                }
                if (bestCls < 0) continue;
                addCandidate(rowCx[a], rowCy[a], rowW[a], rowH[a], bestScore, bestCls);
            }
        } else {
            // 布局 [anchors, attrs]，每个 anchor 一行
            for (int a = 0; a < anchors; ++a) {
                const float* r = ch.row(a);
                int bestCls = -1;
                float bestScore = confThreshold;
                for (int c = 0; c < h->numClasses; ++c) {
                    const float s = r[4 + c];
                    if (s > bestScore) {
                        bestScore = s;
                        bestCls = c;
                    }
                }
                if (bestCls < 0) continue;
                addCandidate(r[0], r[1], r[2], r[3], bestScore, bestCls);
            }
        }
    }

    if (cands.empty()) {
        return env->NewFloatArray(0);
    }

    std::sort(cands.begin(), cands.end(),
              [](const Box& a, const Box& b) { return a.score > b.score; });

    keep.clear();
    if (keep.capacity() < 64) keep.reserve(64);
    removed.assign(cands.size(), 0);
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

    flat.clear();
    flat.reserve(outLen);
    for (const Box& b : keep) {
        flat.push_back(static_cast<jfloat>(b.cls));
        flat.push_back(static_cast<jfloat>(b.score));
        flat.push_back(static_cast<jfloat>(b.x1));
        flat.push_back(static_cast<jfloat>(b.y1));
        flat.push_back(static_cast<jfloat>(b.x2));
        flat.push_back(static_cast<jfloat>(b.y2));
    }
    if (!flat.empty()) {
        env->SetFloatArrayRegion(arr, 0, outLen, flat.data());
    }
    return arr;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_sky_chaser_nativebridge_NcnnBridge_nativeLastError(
        JNIEnv* env, jclass, jlong handle) {
    SkyNet* h = reinterpret_cast<SkyNet*>(handle);
    if (h == nullptr) return env->NewStringUTF("handle=0");
    return env->NewStringUTF(h->lastError.c_str());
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
