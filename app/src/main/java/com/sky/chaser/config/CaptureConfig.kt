package com.sky.chaser.config

import android.graphics.Rect

/**
 * 屏幕采集配置。
 * 所有可调项集中于此，后续设置页直接读写该配置。
 */
data class CaptureConfig(
    val targetFps: Int = 15,
    val scale: Float = 0.5f,
    val roi: Rect? = null,
    val rotation: Int = 0,
    val dropFramesWhenBusy: Boolean = true,
    val jpegQuality: Int = 80
)