package com.sky.chaser.nativebridge;

import android.graphics.Bitmap;

public final class NcnnBridge {

    static {
        System.loadLibrary("sky_ncnn");
    }

    private NcnnBridge() {
    }

    /**
     * @return native handle，失败返回 0
     */
    public static native long nativeInit(String paramPath, String binPath, int numClasses, int inputSize);

    /**
     * @return 扁平 float 数组，每 6 个一组：[cls, score, x1, y1, x2, y2]，坐标是原图像素
     */
    public static native float[] nativeDetect(long handle, Bitmap bitmap, float confThreshold, float iouThreshold);

    public static native void nativeRelease(long handle);
}
