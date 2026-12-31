#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <ncnn/net.h>
#include <vector>
#include <algorithm>
#include <cmath>
#include <mutex>

#define TAG "SkyNcnn"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, TAG, __VA_ARGS__)

struct Object { int cls; float score; float x1, y1, x2, y2; };

static ncnn::Net g_net;
static bool g_loaded = false;
static int g_num_classes = 0;
static std::mutex g_mutex;

static float iou(float ax1, float ay1, float ax2, float ay2,
                 float bx1, float by1, float bx2, float by2) {
    float ix1 = std::max(ax1, bx1), iy1 = std::max(ay1, by1);
    float ix2 = std::min(ax2, bx2), iy2 = std::min(ay2, by2);
    float iw = std::max(0.f, ix2 - ix1), ih = std::max(0.f, iy2 - iy1);
    float inter = iw * ih;
    float ua = (ax2 - ax1) * (ay2 - ay1) + (bx2 - bx1) * (by2 - by1) - inter;
    return ua > 0 ? inter / ua : 0.f;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_sky_chaser_nativebridge_NcnnBridge_init(JNIEnv* env, jclass, jstring paramPath, jstring binPath, jint classes) {
    std::lock_guard<std::mutex> lock(g_mutex);
    const char* p = env->GetStringUTFChars(paramPath, nullptr);
    const char* b = env->GetStringUTFChars(binPath, nullptr);
    g_net.clear();
    g_net.opt.num_threads = 4;
    g_net.opt.use_vulkan_compute = false;
    g_num_classes = classes;
    bool ok = g_net.load_param(p) == 0 && g_net.load_model(b) == 0;
    env->ReleaseStringUTFChars(paramPath, p);
    env->ReleaseStringUTFChars(binPath, b);
    g_loaded = ok;
    return ok;
}

extern "C" JNIEXPORT void JNICALL
Java_com_sky_chaser_nativebridge_NcnnBridge_release(JNIEnv*, jclass) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_net.clear();
    g_loaded = false;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_sky_chaser_nativebridge_NcnnBridge_detect(JNIEnv* env, jclass, jobject bitmap, jfloat confThreshold, jfloat iouThreshold) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_loaded) return env->NewFloatArray(0);

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) < 0) return env->NewFloatArray(0);
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        LOGD("unsupported bitmap format %d", (int)info.format);
        return env->NewFloatArray(0);
    }

    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) < 0) return env->NewFloatArray(0);

    const int inputSize = 640;
    ncnn::Mat in = ncnn::Mat::from_pixels_resize(
        (const unsigned char*)pixels,
        ncnn::Mat::PIXEL_RGBA2RGB,
        (int)info.width, (int)info.height, (int)info.stride,
        inputSize, inputSize
    );
    AndroidBitmap_unlockPixels(env, bitmap);

    const float mean_vals[3] = {0.f, 0.f, 0.f};
    const float norm_vals[3] = {1 / 255.f, 1 / 255.f, 1 / 255.f};
    in.substract_mean_normalize(mean_vals, norm_vals);

    const auto& input_names = g_net.input_names();
    const auto& output_names = g_net.output_names();
    if (input_names.empty() || output_names.empty()) return env->NewFloatArray(0);

    ncnn::Extractor ex = g_net.create_extractor();
    ex.input(input_names[0], in);
    ncnn::Mat out;
    ex.extract(output_names[0], out);

    if (out.empty()) return env->NewFloatArray(0);

    int channels = g_num_classes + 4;
    bool channelFirst = (out.h == channels);
    int numBoxes = channelFirst ? out.w : out.h;

    std::vector<Object> objs;
    for (int i = 0; i < numBoxes; ++i) {
        float best = 0; int cls = -1;
        for (int c = 0; c < g_num_classes; ++c) {
            float s = channelFirst ? out.row(4 + c)[i] : out.row(i)[4 + c];
            if (s > best) { best = s; cls = c; }
        }
        if (best < confThreshold || cls < 0) continue;
        float cx = channelFirst ? out.row(0)[i] : out.row(i)[0];
        float cy = channelFirst ? out.row(1)[i] : out.row(i)[1];
        float w = channelFirst ? out.row(2)[i] : out.row(i)[2];
        float h = channelFirst ? out.row(3)[i] : out.row(i)[3];
        objs.push_back({cls, best,
            (cx - w / 2) / inputSize, (cy - h / 2) / inputSize,
            (cx + w / 2) / inputSize, (cy + h / 2) / inputSize});
    }

    std::sort(objs.begin(), objs.end(), [](const Object& a, const Object& b) { return a.score > b.score; });
    std::vector<Object> kept;
    for (auto& o : objs) {
        bool drop = false;
        for (auto& k : kept) {
            if (o.cls == k.cls && iou(o.x1, o.y1, o.x2, o.y2, k.x1, k.y1, k.x2, k.y2) > iouThreshold) {
                drop = true;
                break;
            }
        }
        if (!drop) kept.push_back(o);
        if (kept.size() >= 30) break;
    }

    std::vector<float> flat;
    flat.reserve(kept.size() * 6);
    for (auto& o : kept) {
        flat.push_back((float)o.cls);
        flat.push_back(o.score);
        flat.push_back(o.x1); flat.push_back(o.y1);
        flat.push_back(o.x2); flat.push_back(o.y2);
    }

    jfloatArray arr = env->NewFloatArray((jsize)flat.size());
    env->SetFloatArrayRegion(arr, 0, (jsize)flat.size(), flat.data());
    return arr;
}