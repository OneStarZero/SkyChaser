package com.sky.chaser.capture

import android.graphics.Rect

data class CaptureConfig(
    val targetFps: Int = 12,
    val scale: Float = 0.5f,
    val roi: Rect? = null,
    val rotation: Int = 0,
    val dropFramesWhenBusy: Boolean = true
)