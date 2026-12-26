package com.sky.chaser.capture
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min
class SimpleTracker(private val iouThreshold: Float = 0.3f, private val maxMissed: Int = 5) {
    private data class Track(val id: Int, var bbox: RectF, var missed: Int = 0)
    private val tracks = mutableListOf<Track>()
    private var nextId = 1
    fun update(detections: List<DetectedObject>): List<DetectedObject> {
        val unmatched = detections.toMutableList(); val result = mutableListOf<DetectedObject>()
        tracks.forEach { tr ->
            val m = unmatched.maxByOrNull { iou(tr.bbox, it.bbox) }
            val s = m?.let { iou(tr.bbox, it.bbox) } ?: 0f
            if (m != null && s >= iouThreshold) { tr.bbox = RectF(m.bbox); tr.missed = 0; unmatched.remove(m); result.add(m.copy(id = tr.id)) } else tr.missed++
        }
        tracks.removeAll { it.missed > maxMissed }
        unmatched.forEach { d -> val id = nextId++; tracks.add(Track(id, RectF(d.bbox))); result.add(d.copy(id = id)) }
        return result
    }
    private fun iou(a: RectF, b: RectF): Float {
        val l = max(a.left, b.left); val t = max(a.top, b.top); val r = min(a.right, b.right); val bt = min(a.bottom, b.bottom)
        val inter = max(0f, r - l) * max(0f, bt - t); if (inter <= 0f) return 0f
        val u = a.width() * a.height() + b.width() * b.height() - inter
        return if (u <= 0f) 0f else inter / u
    }
}
