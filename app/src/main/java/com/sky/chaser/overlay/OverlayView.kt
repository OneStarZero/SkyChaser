package com.sky.chaser.overlay
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.sky.chaser.capture.DetectedObject
import com.sky.chaser.core.SafeArea
import com.sky.chaser.core.UiKit
class OverlayView(context: Context) : View(context) {
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = UiKit.dp(context, 1.5f).toFloat(); color = Color.parseColor("#38BDF8") }
    private val mainBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = UiKit.dp(context, 2f).toFloat(); color = Color.parseColor("#7DD3FC") }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = UiKit.dp(context, 12f).toFloat(); color = Color.WHITE; typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD) }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = UiKit.dp(context, 10f).toFloat(); color = Color.parseColor("#94A3B8") }
    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = UiKit.dp(context, 1.5f).toFloat(); color = Color.parseColor("#38BDF8") }
    private val rayPath = Path()
    @Volatile private var objects: List<DetectedObject> = emptyList(); @Volatile private var main: DetectedObject? = null
    fun submit(list: List<DetectedObject>, mainObj: DetectedObject?) { objects = list; main = mainObj; postInvalidateOnAnimation() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas); val list = objects; if (list.isEmpty()) return
        val vw = width.toFloat(); val vh = height.toFloat(); if (vw <= 0f || vh <= 0f) return
        main?.let { drawRay(canvas, it, vw, vh) }
        val mainId = main?.id
        list.forEach { obj ->
            val rect = RectF(obj.bbox.left * vw, obj.bbox.top * vh, obj.bbox.right * vw, obj.bbox.bottom * vh)
            canvas.drawRect(rect, if (obj.id == mainId) mainBoxPaint else boxPaint)
            val label = "${obj.name}  ${obj.status}  ${String.format("%.2f", obj.confidence)}"
            canvas.drawText(label, rect.left, (rect.top - UiKit.dp(context, 4f)).coerceAtLeast(UiKit.dp(context, 12f).toFloat()), textPaint)
            canvas.drawText("#${obj.id}", rect.left, rect.bottom + UiKit.dp(context, 14f), subTextPaint)
        }
    }
    private fun drawRay(canvas: Canvas, target: DetectedObject, vw: Float, vh: Float) {
        val anchorX = vw / 2f; val anchorY = SafeArea.top(context).toFloat()
        val tx = target.centerX * vw; val ty = target.centerY * vh
        rayPath.reset(); rayPath.moveTo(anchorX, anchorY); rayPath.lineTo(tx, ty); canvas.drawPath(rayPath, rayPaint)
        canvas.drawCircle(anchorX, anchorY, UiKit.dp(context, 4f).toFloat(), rayPaint); canvas.drawCircle(tx, ty, UiKit.dp(context, 5f).toFloat(), rayPaint)
    }
}
