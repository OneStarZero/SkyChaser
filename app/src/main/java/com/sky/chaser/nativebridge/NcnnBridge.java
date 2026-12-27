package com.sky.chaser.nativebridge;

import android.graphics.Bitmap;

public final class NcnnBridge {

    static {
        System.loadLibrary("sky_ncnn");
    }

    private NcnnBridge() {
    }

    public static native long nativeInit(String paramPath, String binPath, int numClasses, int inputSize);

    public static native float[] nativeDetect(long handle, Bitmap bitmap, float confThreshold, float iouThreshold);

    public static native String nativeLastError(long handle);

    public static native void nativeRelease(long handle);
}
