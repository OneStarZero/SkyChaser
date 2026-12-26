package com.sky.chaser.capture
import android.graphics.Bitmap
data class CaptureFrame(val bitmap: Bitmap, val timestampMs: Long, val frameIndex: Long, val width: Int, val height: Int)
