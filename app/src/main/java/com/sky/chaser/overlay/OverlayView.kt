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
        Color.parseColor("#64748B"),
        Color.parseColor("#2DD4BF"),
        Color.parseColor("#A3E635"),
        Color.parseColor("#F87171"),
        Color.parseColor("#38BDF8"),
        Color.parseColor("#FBBF24"),
        Color.parseColor("#E2E8F0")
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
            strokeWidth = UiKit.dp(context, 3f).toFloat()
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

    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 3f).toFloat()
        color = Theme.ACCENT_ICE
        strokeCap = Paint.Cap.ROUND
    }

    private val rayPath = Path()

    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 2f).toFloat()
        color = Theme.ACCENT_LIGHT
        strokeCap = Paint.Cap.ROUND
    }

    private val centerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Theme.ACCENT_LIGHT
    }

    @Volatile private var objects: List<DetectedObject> = emptyList()
    @Volatile private var main: DetectedObject? = null

    // FPS 浮层
    private var fps = 0f
    private var lastFrameMs = 0L
    private val fpsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = UiKit.dp(context, 12f).toFloat()
        color = Theme.TEXT_PRIMARY
        typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
    }
    private val fpsBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xCC0B1220.toInt()
    }

    fun submit(list: List<DetectedObject>, mainObj: DetectedObject?) {
        val now = System.currentTimeMillis()
        if (lastFrameMs > 0L) {
            val dt = (now - lastFrameMs).coerceAtLeast(1L)
            val inst = 1000f / dt
            fps = if (fps <= 0f) inst else fps * 0.8f + inst * 0.2f
        }
        lastFrameMs = now
        objects = list
        main = mainObj
        postInvalidateOnAnimation()
    }

    fun refresh() {
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawFps(canvas)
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
                drawCenterMarker(canvas, rect.centerX(), rect.centerY())
            }

            if (OverlaySettings.drawName || OverlaySettings.drawStatus) {
                val label = buildString {
                    if (OverlaySettings.drawName) append(obj.name)
                    if (OverlaySettings.drawStatus && obj.status.isNotBlank()) {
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
        }
    }

    private fun drawCenterMarker(canvas: Canvas, cx: Float, cy: Float) {
        val r = UiKit.dp(context, 4f).toFloat()
        val arm = UiKit.dp(context, 8f).toFloat()
        canvas.drawCircle(cx, cy, r * 0.45f, centerFill)
        canvas.drawLine(cx - arm, cy, cx - r * 0.6f, cy, centerPaint)
        canvas.drawLine(cx + r * 0.6f, cy, cx + arm, cy, centerPaint)
        canvas.drawLine(cx, cy - arm, cx, cy - r * 0.6f, centerPaint)
        canvas.drawLine(cx, cy + r * 0.6f, cx, cy + arm, centerPaint)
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
        canvas.drawCircle(anchorX, anchorY, UiKit.dp(context, 5f).toFloat(), rayPaint)
        canvas.drawCircle(tx, ty, UiKit.dp(context, 6f).toFloat(), rayPaint)
    }

    private fun drawFps(canvas: Canvas) {
        val text = String.format("FPS %.1f", fps)
        val pad = UiKit.dp(context, 6f).toFloat()
        val tw = fpsPaint.measureText(text)
        val th = fpsPaint.textSize
        val safeTop = SafeArea.top(context).toFloat()
        val left = width - tw - pad * 2 - UiKit.dp(context, 8f)
        val top = safeTop + UiKit.dp(context, 6f)
        val rect = RectF(left, top, left + tw + pad * 2, top + th + pad)
        canvas.drawRoundRect(rect, UiKit.dp(context, Theme.R8).toFloat(), UiKit.dp(context, Theme.R8).toFloat(), fpsBgPaint)
        canvas.drawText(text, rect.left + pad, rect.top + pad + th * 0.85f, fpsPaint)
    }
}