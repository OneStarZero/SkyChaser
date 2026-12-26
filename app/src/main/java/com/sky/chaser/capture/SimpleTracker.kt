package com.sky.chaser.capture

import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

/**
 * 带速度预测的轻量跟踪器，支持在检测帧之间按 30Hz 预测平滑输出。
 */
class SimpleTracker(
    private val iouThreshold: Float = 0.30f,
    private val maxMissed: Int = 5
) {

    private data class Track(
        val id: Int,
        var classId: Int,
        var bbox: RectF,
        var name: String,
        var status: String,
        var confidence: Float,
        var missed: Int = 0,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var lastTimestamp: Long = 0L
    )

    private val lock = Any()
    private val tracks = mutableListOf<Track>()
    private var nextId = 1

    fun update(detections: List<DetectedObject>, timestampMs: Long = System.currentTimeMillis()): List<DetectedObject> {
        synchronized(lock) {
            if (detections.isEmpty()) {
                tracks.forEach { it.missed++ }
                tracks.removeAll { it.missed > maxMissed }
                return emptyList()
            }

            val unmatched = detections.toMutableList()
            val result = mutableListOf<DetectedObject>()

            tracks.forEach { track ->
                var bestMatch: DetectedObject? = null
                var bestScore = 0f
                for (det in unmatched) {
                    if (det.classId != track.classId) continue
                    val score = iou(track.bbox, det.bbox)
                    if (score > bestScore) {
                        bestScore = score
                        bestMatch = det
                    }
                }

                if (bestMatch != null && bestScore >= iouThreshold) {
                    val dt = (timestampMs - track.lastTimestamp).coerceIn(1L, 200L).toFloat()
                    val oldCx = track.bbox.centerX()
                    val oldCy = track.bbox.centerY()
                    val newCx = bestMatch.centerX
                    val newCy = bestMatch.centerY

                    track.vx = ((newCx - oldCx) / dt).coerceIn(-0.004f, 0.004f)
                    track.vy = ((newCy - oldCy) / dt).coerceIn(-0.004f, 0.004f)
                    track.bbox = RectF(bestMatch.bbox)
                    track.classId = bestMatch.classId
                    track.name = bestMatch.name
                    track.status = bestMatch.status
                    track.confidence = bestMatch.confidence
                    track.missed = 0
                    track.lastTimestamp = timestampMs
                    unmatched.remove(bestMatch)

                    result.add(
                        DetectedObject(
                            id = track.id,
                            classId = track.classId,
                            name = track.name,
                            status = track.status,
                            confidence = track.confidence,
                            bbox = RectF(track.bbox),
                            centerX = track.bbox.centerX(),
                            centerY = track.bbox.centerY()
                        )
                    )
                } else {
                    track.missed++
                }
            }

            tracks.removeAll { it.missed > maxMissed }

            unmatched.forEach { det ->
                val id = nextId++
                tracks.add(
                    Track(
                        id = id,
                        classId = det.classId,
                        bbox = RectF(det.bbox),
                        name = det.name,
                        status = det.status,
                        confidence = det.confidence,
                        missed = 0,
                        lastTimestamp = timestampMs
                    )
                )
                result.add(det.copy(id = id))
            }

            return result
        }
    }

    /**
     * 在两次检测之间以固定时间戳预测位置，用于维持 30FPS 平滑追踪。
     */
    fun predict(timestampMs: Long = System.currentTimeMillis()): List<DetectedObject> {
        synchronized(lock) {
            if (tracks.isEmpty()) return emptyList()
            val out = ArrayList<DetectedObject>(tracks.size)
            for (track in tracks) {
                if (track.missed > maxMissed) continue
                val dt = (timestampMs - track.lastTimestamp).coerceIn(0L, 120L).toFloat()
                val dx = track.vx * dt
                val dy = track.vy * dt
                val rect = RectF(track.bbox)
                rect.offset(dx, dy)
                out.add(
                    DetectedObject(
                        id = track.id,
                        classId = track.classId,
                        name = track.name,
                        status = track.status,
                        confidence = track.confidence,
                        bbox = rect,
                        centerX = rect.centerX(),
                        centerY = rect.centerY()
                    )
                )
            }
            return out
        }
    }

    fun clear() {
        synchronized(lock) {
            tracks.clear()
        }
    }

    private fun iou(a: RectF, b: RectF): Float {
        val l = max(a.left, b.left)
        val t = max(a.top, b.top)
        val r = min(a.right, b.right)
        val bt = min(a.bottom, b.bottom)
        val inter = max(0f, r - l) * max(0f, bt - t)
        if (inter <= 0f) return 0f
        val union = a.width() * a.height() + b.width() * b.height() - inter
        return if (union <= 0f) 0f else inter / union
    }
}