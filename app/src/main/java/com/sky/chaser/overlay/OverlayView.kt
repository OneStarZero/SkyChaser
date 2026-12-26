package com.sky.chaser.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.sky.chaser.capture.DetectedObject
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.core.SafeArea
import com.sky.chaser.core.Theme
import com.sky.chaser.core.UiKit

class OverlayView(context: Context) : View(context) {

    private val tagColors = intArrayOf(
        Color.parseColor("#64748B"), // 小黑
        Color.parseColor("#2DD4BF"), // 染料花/蝴蝶
        Color.parseColor("#A3E635"), // 普通花
        Color.parseColor("#F87171"), // 红蜡烛
        Color.parseColor("#38BDF8"), // 光之子
        Color.parseColor("#FBBF24"), // 白蜡烛
        Color.parseColor("#E2E8F0")  // 金人
    )

    private val boxPaints = tagColors.map { c ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = UiKit.dp(context, 2f).toFloat()
            color = c
        }
    }

    private val mainBoxPaints = tagColors.map { c ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = UiKit.dp(context, 2.7f).toFloat()
            color = c
        }
    }

    private val tagBgPaints = tagColors.map { c ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = c
            alpha = 235
        }
    }

    private val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = UiKit.dp(context, 11f).toFloat()
        color = Color.parseColor("#07101F")
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
    }

    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = UiKit.dp(context, 10f).toFloat()
        color = Color.parseColor("#94A3B8")
    }

    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 2f).toFloat()
        color = Theme.ACCENT_ICE
    }

    private val rayPath = Path()

    @Volatile private var objects: List<DetectedObject> = emptyList()
    @Volatile private var main: DetectedObject? = null

    fun submit(list: List<DetectedObject>, mainObj: DetectedObject?) {
        objects = list
        main = mainObj
        postInvalidateOnAnimation()
    }

    fun refresh() {
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!OverlaySettings.drawMaster) return
        val list = objects
        if (list.isEmpty()) return

        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 0f || vh <= 0f) return

        if (OverlaySettings.drawRay) {
            main?.let { drawRay(canvas, it, vw, vh) }
        }

        val mainId = main?.id
        val pad = UiKit.dp(context, 3f).toFloat()
        val tagHeight = UiKit.dp(context, 18f).toFloat()
        val safeTop = SafeArea.top(context).toFloat()

        list.forEach { obj ->
            if (obj.classId < 0 || obj.classId >= OverlaySettings.classEnabled.size) return@forEach
            if (!OverlaySettings.classEnabled[obj.classId]) return@forEach

            val colorIdx = obj.classId.coerceIn(0, tagColors.size - 1)
            val rect = RectF(
                obj.bbox.left * vw,
                obj.bbox.top * vh,
                obj.bbox.right * vw,
                obj.bbox.bottom * vh
            )

            if (OverlaySettings.drawBox) {
                canvas.drawRect(rect, if (obj.id == mainId) mainBoxPaints[colorIdx] else boxPaints[colorIdx])
            }

            if (OverlaySettings.drawName || OverlaySettings.drawStatus) {
                val label = buildString {
                    if (OverlaySettings.drawName) append(obj.name)
                    if (OverlaySettings.drawStatus) {
                        if (isNotEmpty()) append("  ")
                        append(obj.status)
                    }
                    append("  ")
                    append(String.format("%.2f", obj.confidence))
                }
                val textWidth = tagTextPaint.measureText(label)
                val tagWidth = textWidth + pad * 2
                var tagLeft = rect.left
                if (tagLeft + tagWidth > vw) tagLeft = (vw - tagWidth).coerceAtLeast(0f)
                var tagTop = rect.top - tagHeight - pad
                if (tagTop < safeTop) tagTop = rect.top + pad

                val tagRect = RectF(tagLeft, tagTop, tagLeft + tagWidth, tagTop + tagHeight)
                canvas.drawRoundRect(
                    tagRect,
                    UiKit.dp(context, Theme.R3).toFloat(),
                    UiKit.dp(context, Theme.R3).toFloat(),
                    tagBgPaints[colorIdx]
                )
                val baseline = tagRect.top - tagTextPaint.ascent() - UiKit.dp(context, 1f)
                canvas.drawText(label, tagRect.left + pad, baseline, tagTextPaint)
            }

            if (OverlaySettings.drawId) {
                canvas.drawText(
                    "#${obj.id}",
                    rect.left,
                    rect.bottom + UiKit.dp(context, 12f),
                    subTextPaint
                )
            }
        }
    }

    private fun drawRay(canvas: Canvas, target: DetectedObject, vw: Float, vh: Float) {
        val anchorX = vw / 2f
        val anchorY = SafeArea.top(context).toFloat() + vh * OverlaySettings.anchorYRatio
        val tx = target.centerX * vw
        val ty = target.centerY * vh

        rayPath.reset()
        rayPath.moveTo(anchorX, anchorY)
        rayPath.lineTo(tx, ty)
        canvas.drawPath(rayPath, rayPaint)
        canvas.drawCircle(anchorX, anchorY, UiKit.dp(context, 4f).toFloat(), rayPaint)
        canvas.drawCircle(tx, ty, UiKit.dp(context, 5f).toFloat(), rayPaint)
    }
}