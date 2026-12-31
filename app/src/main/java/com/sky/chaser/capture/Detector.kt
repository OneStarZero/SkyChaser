package com.sky.chaser.capture

import android.graphics.Bitmap

interface Detector {
    fun detect(bitmap: Bitmap, frameIndex: Long): List<DetectedObject>
    fun release()
}