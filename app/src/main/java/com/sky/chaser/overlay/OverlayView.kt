package com.sky.chaser.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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

    private val padPx = UiKit.dp(context, 3f).toFloat()
    private val tagHeightPx = UiKit.dp(context, 18f).toFloat()
    private val tagCornerPx = UiKit.dp(context, Theme.R3).toFloat()
    private val textBaselineOffset = UiKit.dp(context, 1f).toFloat()
    private val anchorRadius = UiKit.dp(context, 4f).toFloat()
    private val targetRadiusMain = UiKit.dp(context, 5f).toFloat()
    private val targetRadiusOther = UiKit.dp(context, 3f).toFloat()
    private val strokeWidth = UiKit.dp(context, 2f).toFloat()
    private val mainStrokeWidth = UiKit.dp(context, 2.7f).toFloat()

    private val boxPaints = tagColors.map { c ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = this@OverlayView.strokeWidth
            color = c
        }
    }

    private val mainBoxPaints = tagColors.map { c ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = mainStrokeWidth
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

    private val rayMainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidth
        color = Theme.ACCENT_ICE
    }

    private val rayOtherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidth * 0.75f
        color = Theme.ACCENT_ICE
        alpha = 120
    }

    private val rayDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Theme.ACCENT_ICE
        alpha = 180
    }

    private val anchorDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Theme.ACCENT_ICE
    }

    private val labelBuilder = StringBuilder(48)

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

        val safeTop = SafeArea.top(context).toFloat()
        val drawRay = OverlaySettings.drawRay
        val drawBox = OverlaySettings.drawBox
        val drawName = OverlaySettings.drawName
        val drawStatus = OverlaySettings.drawStatus
        val classEnabled = OverlaySettings.classEnabled
        val enabledSize = classEnabled.size

        val anchorX = vw * 0.5f
        val anchorY = safeTop + vh * OverlaySettings.anchorYRatio
        val mainId = main?.id
        var anchorDrawn = false

        for (obj in list) {
            val cls = obj.classId
            if (cls < 0 || cls >= enabledSize || !classEnabled[cls]) continue

            val colorIdx = cls.coerceIn(0, tagColors.size - 1)
            val l = obj.bbox.left * vw
            val t = obj.bbox.top * vh
            val r = obj.bbox.right * vw
            val b = obj.bbox.bottom * vh
            val isMain = obj.id == mainId

            // 所有目标都画追踪线，主目标高亮，其余半透明
            if (drawRay) {
                val tx = obj.centerX * vw
                val ty = obj.centerY * vh
                canvas.drawLine(
                    anchorX, anchorY, tx, ty,
                    if (isMain) rayMainPaint else rayOtherPaint
                )
                canvas.drawCircle(
                    tx, ty,
                    if (isMain) targetRadiusMain else targetRadiusOther,
                    if (isMain) anchorDotPaint else rayDotPaint
                )
                if (!anchorDrawn) {
                    canvas.drawCircle(anchorX, anchorY, anchorRadius, anchorDotPaint)
                    anchorDrawn = true
                }
            }

            if (drawBox) {
                canvas.drawRect(
                    l, t, r, b,
                    if (isMain) mainBoxPaints[colorIdx] else boxPaints[colorIdx]
                )
            }

            if (drawName || drawStatus) {
                labelBuilder.setLength(0)
                if (drawName) labelBuilder.append(obj.name)
                if (drawStatus && obj.status.isNotBlank()) {
                    if (labelBuilder.isNotEmpty()) labelBuilder.append("  ")
                    labelBuilder.append(obj.status)
                }
                if (labelBuilder.isNotEmpty()) labelBuilder.append("  ")
                appendConfidence(labelBuilder, obj.confidence)

                val textWidth = tagTextPaint.measureText(labelBuilder, 0, labelBuilder.length)
                val tagWidth = textWidth + padPx * 2f
                var tagLeft = l
                if (tagLeft + tagWidth > vw) tagLeft = (vw - tagWidth).coerceAtLeast(0f)
                var tagTop = t - tagHeightPx - padPx
                if (tagTop < safeTop) tagTop = t + padPx

                val tagRight = tagLeft + tagWidth
                val tagBottom = tagTop + tagHeightPx

                canvas.drawRoundRect(
                    tagLeft, tagTop, tagRight, tagBottom,
                    tagCornerPx, tagCornerPx,
                    tagBgPaints[colorIdx]
                )
                val baseline = tagTop - tagTextPaint.ascent() - textBaselineOffset
                canvas.drawText(
                    labelBuilder, 0, labelBuilder.length,
                    tagLeft + padPx, baseline, tagTextPaint
                )
            }
        }
    }

    private fun appendConfidence(sb: StringBuilder, value: Float) {
        val n = (value * 100f + 0.5f).toInt().coerceIn(0, 100)
        sb.append(n / 100).append('.')
        val frac = n % 100
        sb.append(frac / 10).append(frac % 10)
    }
}
