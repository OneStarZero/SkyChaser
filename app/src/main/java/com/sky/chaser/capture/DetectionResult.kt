package com.sky.chaser.capture

import android.graphics.RectF

/**
 * 单目标识别结果。
 */
data class DetectedObject(
    val id: Int,
    val classId: Int,
    val name: String,
    val status: String,
    val confidence: Float,
    val bbox: RectF,
    val centerX: Float,
    val centerY: Float
)

/**
 * 单帧识别结果集合。
 */
data class DetectionResult(
    val frameIndex: Long,
    val timestampMs: Long,
    val objects: List<DetectedObject>,
    val mainObject: DetectedObject? = null
)