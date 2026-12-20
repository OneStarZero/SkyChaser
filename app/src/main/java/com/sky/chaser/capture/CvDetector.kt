package com.sky.chaser.capture

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

class CvDetector {

    companion object {
        const val CLASS_CANDLE = 0
        const val CLASS_WING_LIGHT = 1
        const val CLASS_FLOWER = 2
        const val CLASS_DYE_BUTTERFLY = 3
        const val CLASS_PLAYER = 4

        val CLASS_NAMES = arrayOf(
    "玩家", "红蜡烛", "白蜡烛", "季节蜡烛", "金人", "普通花", "染料"
)

    private val cell = 6

    fun detect(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        val w = bitmap.width
        val h = bitmap.height
        if (w < cell * 2 || h < cell * 2) return emptyList()

        val gridW = w / cell
        val gridH = h / cell
        val grid = IntArray(gridW * gridH)
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        // 采样中心像素
        for (gy in 0 until gridH) {
            for (gx in 0 until gridW) {
                val cx = gx * cell + cell / 2
                val cy = gy * cell + cell / 2
                grid[gy * gridW + gx] = classifyPixel(pixels[cy * w + cx])
            }
        }

        val visited = BooleanArray(gridW * gridH)
        val queue = IntArray(gridW * gridH)
        val raw = mutableListOf<DetectedObject>()
        var nextId = 1
        val totalArea = w.toFloat() * h.toFloat()

        for (gy in 0 until gridH) {
            for (gx in 0 until gridW) {
                val start = gy * gridW + gx
                if (visited[start]) continue
                val cls = grid[start]
                if (cls == 0) {
                    visited[start] = true
                    continue
                }

                var head = 0
                var tail = 0
                queue[tail++] = start
                visited[start] = true

                var minX = gx; var maxX = gx
                var minY = gy; var maxY = gy
                var cells = 0

                while (head < tail) {
                    val cur = queue[head++]
                    val cx = cur % gridW
                    val cy = cur / gridW
                    cells++
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    if (cx > 0) {
                        val n = cur - 1
                        if (!visited[n] && grid[n] == cls) { visited[n] = true; queue[tail++] = n }
                    }
                    if (cx < gridW - 1) {
                        val n = cur + 1
                        if (!visited[n] && grid[n] == cls) { visited[n] = true; queue[tail++] = n }
                    }
                    if (cy > 0) {
                        val n = cur - gridW
                        if (!visited[n] && grid[n] == cls) { visited[n] = true; queue[tail++] = n }
                    }
                    if (cy < gridH - 1) {
                        val n = cur + gridW
                        if (!visited[n] && grid[n] == cls) { visited[n] = true; queue[tail++] = n }
                    }
                }

                val area = cells.toFloat() * cell * cell
                val bw = ((maxX - minX + 1) * cell).toFloat()
                val bh = ((maxY - minY + 1) * cell).toFloat()
                val fill = area / (bw * bh).coerceAtLeast(1f)
                val aspect = bw / bh.coerceAtLeast(1f)
                val rectNorm = RectF(
                    (minX * cell) / w.toFloat(),
                    (minY * cell) / h.toFloat(),
                    ((maxX + 1) * cell) / w.toFloat(),
                    ((maxY + 1) * cell) / h.toFloat()
                )

                if (!isValid(cls, area, totalArea, aspect, fill, rectNorm)) continue

                val conf = computeConfidence(cls, aspect, fill)
                raw.add(
                    DetectedObject(
                        id = nextId++,
                        classId = cls,
                        name = CLASS_NAMES[cls],
                        status = computeStatus(cls, rectNorm),
                        confidence = conf,
                        bbox = rectNorm,
                        centerX = rectNorm.centerX(),
                        centerY = rectNorm.centerY()
                    )
                )
            }
        }

        return mergeAndNms(raw).take(8)
    }

    private fun classifyPixel(color: Int): Int {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val lum = (r * 299 + g * 587 + b * 114) / 1000
        val sat = if (maxC == 0) 0f else delta.toFloat() / maxC

        if (delta < 20) return 0

        // 蜡烛：暖黄/橙红高亮（三根蜡烛）
        if (r > 210 && g in 90..220 && b < 100 && sat > 0.55f) return CLASS_CANDLE

        // 玩家：红/橙斗篷（排除暗红背景）
        if (r > 150 && r > g * 1.55f && r > b * 1.55f && lum in 60..210 && sat > 0.5f) {
            return CLASS_PLAYER
        }

        // 染料蝴蝶：高饱和青/紫/粉，亮度不能太暗（排除蓝墙）
        if (sat > 0.65f && lum > 110 && (b > 170 || g > 170) && r < 160) {
            return CLASS_DYE_BUTTERFLY
        }

        // 花：暗绿/黄绿低亮度且偏小
        if (lum in 35..100 && g > r * 1.1f && g > b * 1.35f && sat > 0.4f) {
            return CLASS_FLOWER
        }

        // 光之翼：极亮暖白小点（面积会严格限制）
        if (lum > 235 && sat < 0.15f && r >= g && g >= b) {
            return CLASS_WING_LIGHT
        }

        return 0
    }

    private fun isValid(
        cls: Int,
        area: Float,
        totalArea: Float,
        aspect: Float,
        fill: Float,
        rect: RectF
    ): Boolean {
        val areaRatio = area / totalArea
        val cx = rect.centerX()
        val cy = rect.centerY()

        return when (cls) {
            CLASS_PLAYER -> {
                areaRatio in 0.002f..0.06f &&
                    aspect in 0.22f..0.65f &&
                    fill > 0.32f &&
                    cy > 0.35f
            }
            CLASS_CANDLE -> {
                areaRatio in 0.0002f..0.015f &&
                    aspect in 0.15f..1.2f &&
                    fill > 0.25f
            }
            CLASS_WING_LIGHT -> {
                areaRatio in 0.00008f..0.004f &&
                    aspect in 0.4f..1.8f &&
                    fill > 0.25f
            }
            CLASS_DYE_BUTTERFLY -> {
                areaRatio in 0.00015f..0.006f &&
                    aspect in 0.4f..1.8f &&
                    fill > 0.25f
            }
            CLASS_FLOWER -> {
                areaRatio in 0.00015f..0.008f &&
                    aspect in 0.35f..1.8f &&
                    fill > 0.28f &&
                    cy > 0.3f
            }
            else -> false
        }
    }

    private fun computeConfidence(cls: Int, aspect: Float, fill: Float): Float {
        val base = when (cls) {
            CLASS_CANDLE -> 0.8f
            CLASS_WING_LIGHT -> 0.76f
            CLASS_FLOWER -> 0.65f
            CLASS_DYE_BUTTERFLY -> 0.74f
            CLASS_PLAYER -> 0.78f
            else -> 0.5f
        }
        val shapeBonus = when (cls) {
            CLASS_PLAYER -> if (aspect in 0.3f..0.55f) 0.1f else 0.03f
            CLASS_CANDLE -> if (aspect in 0.25f..0.8f) 0.08f else 0.02f
            else -> if (aspect in 0.6f..1.5f) 0.06f else 0f
        }
        val fillBonus = (fill.coerceIn(0.25f, 0.8f) - 0.25f) * 0.08f
        return (base + shapeBonus + fillBonus).coerceIn(0.45f, 0.95f)
    }

    private fun computeStatus(cls: Int, rect: RectF): String {
        val cx = rect.centerX()
        return when (cls) {
            CLASS_CANDLE -> if (rect.width() > 0.06f) "大蜡烛" else "蜡烛"
            CLASS_WING_LIGHT -> "可收集"
            CLASS_FLOWER -> "待点燃"
            CLASS_DYE_BUTTERFLY -> "飞行中"
            CLASS_PLAYER -> when {
                cx < 0.35f -> "左侧"
                cx > 0.65f -> "右侧"
                else -> "正前方"
            }
            else -> "未知"
        }
    }

    private fun mergeAndNms(list: List<DetectedObject>): List<DetectedObject> {
        if (list.isEmpty()) return emptyList()
        val sorted = list.sortedByDescending { it.confidence }.toMutableList()
        val kept = mutableListOf<DetectedObject>()
        while (sorted.isNotEmpty()) {
            val best = sorted.removeAt(0)
            kept.add(best)
            sorted.removeAll {
                it.classId == best.classId && iou(best.bbox, it.bbox) > 0.35f
            }
        }
        return kept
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