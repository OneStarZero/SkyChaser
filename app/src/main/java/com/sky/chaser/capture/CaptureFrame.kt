package com.sky.chaser.capture

import android.graphics.Bitmap

/**
 * 单帧采集结果。供识别管线消费。
 */
data class CaptureFrame(
    val bitmap: Bitmap,
    val timestampMs: Long,
    val frameIndex: Long,
    val width: Int,
    val height: Int
)