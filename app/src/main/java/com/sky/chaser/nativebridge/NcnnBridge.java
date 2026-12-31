package com.sky.chaser.nativebridge;

import android.graphics.Bitmap;

public final class NcnnBridge {
    static {
        System.loadLibrary("sky_ncnn");
    }

    private NcnnBridge() {}

    public static native boolean init(String paramPath, String binPath, int numClasses);
    public static native float[] detect(Bitmap bitmap, float confThreshold, float iouThreshold);
    public static native void release();
}