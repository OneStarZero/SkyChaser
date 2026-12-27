package com.sky.chaser.capture

import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

/**
 * 带速度预测的轻量跟踪器，支持在检测帧之间按 60Hz 预测平滑输出。
 */
class SimpleTracker(
    private val iouThreshold: Float = 0.30f,
    private val maxMissed: Int = 5
) {

    private class Track(
        val id: Int,
        var classId: Int,
        val bbox: RectF,
        var name: String,
        var status: String,
        var confidence: Float,
        var missed: Int = 0,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var lastTimestamp: Long = 0L
    )

    private val lock = Any()
    private val tracks = ArrayList<Track>(16)
    private var nextId = 1

    // 复用匹配标记，避免每次 update 创建 MutableList
    private var matchedFlags = BooleanArray(64)

    fun update(detections: List<DetectedObject>, timestampMs: Long = System.currentTimeMillis()): List<DetectedObject> {
        synchronized(lock) {
            val n = detections.size
            if (n == 0) {
                for (i in tracks.indices) {
                    tracks[i].missed++
                }
                removeDeadTracks()
                return emptyList()
            }

            if (matchedFlags.size < n) {
                matchedFlags = BooleanArray(n.coerceAtLeast(matchedFlags.size * 2))
            }
            val flags = matchedFlags
            for (i in 0 until n) flags[i] = false

            val result = ArrayList<DetectedObject>(maxOf(tracks.size, n) + 1)

            for (ti in tracks.indices) {
                val track = tracks[ti]
                var bestIdx = -1
                var bestScore = 0f

                for (j in 0 until n) {
                    if (flags[j]) continue
                    val det = detections[j]
                    if (det.classId != track.classId) continue
                    val score = iou(track.bbox, det.bbox)
                    if (score > bestScore) {
                        bestScore = score
                        bestIdx = j
                    }
                }

                if (bestIdx >= 0 && bestScore >= iouThreshold) {
                    val bestMatch = detections[bestIdx]
                    flags[bestIdx] = true

                    val dt = (timestampMs - track.lastTimestamp).coerceIn(1L, 200L).toFloat()
                    val oldCx = track.bbox.centerX()
                    val oldCy = track.bbox.centerY()
                    val newCx = bestMatch.centerX
                    val newCy = bestMatch.centerY

                    track.vx = ((newCx - oldCx) / dt).coerceIn(-0.004f, 0.004f)
                    track.vy = ((newCy - oldCy) / dt).coerceIn(-0.004f, 0.004f)
                    track.bbox.set(bestMatch.bbox)
                    track.classId = bestMatch.classId
                    track.name = bestMatch.name
                    track.status = bestMatch.status
                    track.confidence = bestMatch.confidence
                    track.missed = 0
                    track.lastTimestamp = timestampMs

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

            removeDeadTracks()

            for (j in 0 until n) {
                if (flags[j]) continue
                val det = detections[j]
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
                result.add(
                    DetectedObject(
                        id = id,
                        classId = det.classId,
                        name = det.name,
                        status = det.status,
                        confidence = det.confidence,
                        bbox = RectF(det.bbox),
                        centerX = det.centerX,
                        centerY = det.centerY
                    )
                )
            }

            return result
        }
    }

    /**
     * 在两次检测之间按 Choreographer 节拍预测位置，用于 60FPS 平滑追踪。
     */
    fun predict(timestampMs: Long = System.currentTimeMillis()): List<DetectedObject> {
        synchronized(lock) {
            if (tracks.isEmpty()) return emptyList()
            val out = ArrayList<DetectedObject>(tracks.size)
            for (i in tracks.indices) {
                val track = tracks[i]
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
            nextId = 1
        }
    }

    private fun removeDeadTracks() {
        var write = 0
        for (read in tracks.indices) {
            val t = tracks[read]
            if (t.missed <= maxMissed) {
                if (write != read) tracks[write] = t
                write++
            }
        }
        while (tracks.size > write) {
            tracks.removeAt(tracks.size - 1)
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
