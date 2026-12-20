package com.sky.chaser.capture

import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

class SimpleTracker(
    private val iouThreshold: Float = 0.3f,
    private val maxMissed: Int = 5
) {
    private data class Track(
        val id: Int,
        var bbox: RectF,
        var missed: Int = 0
    )

    private val tracks = mutableListOf<Track>()
    private var nextId = 1

    fun update(detections: List<DetectedObject>): List<DetectedObject> {
        val unmatched = detections.toMutableList()
        val result = mutableListOf<DetectedObject>()

        tracks.forEach { track ->
            val match = unmatched.maxByOrNull { iou(track.bbox, it.bbox) }
            val score = match?.let { iou(track.bbox, it.bbox) } ?: 0f
            if (match != null && score >= iouThreshold) {
                track.bbox = RectF(match.bbox)
                track.missed = 0
                unmatched.remove(match)
                result.add(match.copy(id = track.id))
            } else {
                track.missed++
            }
        }

        tracks.removeAll { it.missed > maxMissed }

        unmatched.forEach { det ->
            val id = nextId++
            tracks.add(Track(id, RectF(det.bbox)))
            result.add(det.copy(id = id))
        }

        return result
    }

    private fun iou(a: RectF, b: RectF): Float {
        val left = max(a.left, b.left)
        val top = max(a.top, b.top)
        val right = min(a.right, b.right)
        val bottom = min(a.bottom, b.bottom)
        val inter = max(0f, right - left) * max(0f, bottom - top)
        if (inter <= 0f) return 0f
        val union = a.width() * a.height() + b.width() * b.height() - inter
        return if (union <= 0f) 0f else inter / union
    }
}