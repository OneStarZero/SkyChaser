package com.sky.chaser.core
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View

class IconView(context: Context, private val kind: Kind) : View(context) {
    enum class Kind { PAW, GEAR, PLAY, PAUSE, CLOSE, RAY, BOX }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Theme.ACCENT_ICE; style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 2f).toFloat(); strokeCap = Paint.Cap.ROUND
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.28f
        when (kind) {
            Kind.PAW -> {
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Theme.ACCENT_ICE; style = Paint.Style.FILL }
                canvas.drawOval(cx - r * 0.75f, cy - r * 0.2f, cx + r * 0.75f, cy + r * 0.85f, fill)
                canvas.drawCircle(cx - r * 0.75f, cy - r * 0.65f, r * 0.32f, fill)
                canvas.drawCircle(cx - r * 0.25f, cy - r * 0.95f, r * 0.32f, fill)
                canvas.drawCircle(cx + r * 0.25f, cy - r * 0.95f, r * 0.32f, fill)
                canvas.drawCircle(cx + r * 0.75f, cy - r * 0.65f, r * 0.32f, fill)
            }
            Kind.GEAR -> {
                canvas.drawCircle(cx, cy, r * 0.5f, paint)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    canvas.drawLine(cx + (r * 0.7f * Math.cos(a)).toFloat(), cy + (r * 0.7f * Math.sin(a)).toFloat(),
                        cx + (r * 1.15f * Math.cos(a)).toFloat(), cy + (r * 1.15f * Math.sin(a)).toFloat(), paint)
                }
            }
            Kind.PAUSE -> {
                canvas.drawLine(cx - r * 0.4f, cy - r * 0.7f, cx - r * 0.4f, cy + r * 0.7f, paint)
                canvas.drawLine(cx + r * 0.4f, cy - r * 0.7f, cx + r * 0.4f, cy + r * 0.7f, paint)
            }
            Kind.PLAY -> {
                val p = Path(); p.moveTo(cx - r * 0.5f, cy - r * 0.8f); p.lineTo(cx + r * 0.8f, cy)
                p.lineTo(cx - r * 0.5f, cy + r * 0.8f); p.close(); canvas.drawPath(p, paint)
            }
            Kind.CLOSE -> {
                canvas.drawLine(cx - r * 0.6f, cy - r * 0.6f, cx + r * 0.6f, cy + r * 0.6f, paint)
                canvas.drawLine(cx + r * 0.6f, cy - r * 0.6f, cx - r * 0.6f, cy + r * 0.6f, paint)
            }
            Kind.RAY -> {
                canvas.drawLine(cx, cy - r, cx, cy + r, paint); canvas.drawCircle(cx, cy + r, r * 0.18f, paint)
            }
            Kind.BOX -> canvas.drawRect(cx - r, cy - r * 0.7f, cx + r, cy + r * 0.7f, paint)
        }
    }
}
