package com.sky.chaser.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.sky.chaser.capture.DetectedObject

class OverlayView(context: Context) : View(context) {

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#38BDF8")
    }
    private val mainBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.parseColor("#7DD3FC")
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 28f
        color = Color.WHITE
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 20f
        color = Color.parseColor("#94A3B8")
    }
    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#38BDF8")
    }
    private val rayPath = Path()

    @Volatile
    private var objects: List<DetectedObject> = emptyList()

    @Volatile
    private var mainObject: DetectedObject? = null

    var showBox = true
    var showRay = true
    var showName = true
    var showStatus = true

    fun submit(objects: List<DetectedObject>, main: DetectedObject?) {
        this.objects = objects
        this.mainObject = main
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val list = objects
        if (list.isEmpty()) return

        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 0f || vh <= 0f) return

        if (showRay) {
            mainObject?.let { drawRay(canvas, it, vw, vh) }
        }
        if (showBox) {
            val mainId = mainObject?.id
            list.forEach { obj ->
                val isMain = obj.id == mainId
                val rect = RectF(
                    obj.bbox.left * vw,
                    obj.bbox.top * vh,
                    obj.bbox.right * vw,
                    obj.bbox.bottom * vh
                )
                canvas.drawRect(rect, if (isMain) mainBoxPaint else boxPaint)

                val label = buildString {
                    if (showName) append(obj.name)
                    if (showStatus) {
                        if (isNotEmpty()) append("  ")
                        append(obj.status)
                    }
                    append("  ")
                    append(String.format("%.2f", obj.confidence))
                }
                canvas.drawText(label, rect.left, rect.top - 8f, textPaint)
                canvas.drawText("#${obj.id}", rect.left, rect.bottom + 22f, subTextPaint)
            }
        }
    }

    private fun drawRay(canvas: Canvas, target: DetectedObject, vw: Float, vh: Float) {
        val anchorX = vw / 2f
        val anchorY = 0f
        val tx = target.centerX * vw
        val ty = target.centerY * vh
        rayPath.reset()
        rayPath.moveTo(anchorX, anchorY)
        rayPath.lineTo(tx, ty)
        canvas.drawPath(rayPath, rayPaint)
        canvas.drawCircle(anchorX, anchorY, 8f, rayPaint)
        canvas.drawCircle(tx, ty, 10f, rayPaint)
    }
}