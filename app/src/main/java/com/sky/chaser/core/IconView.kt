package com.sky.chaser.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import com.sky.chaser.R

class IconView(
    context: Context,
    private val kind: Kind,
    private val tintColor: Int = Theme.ACCENT_ICE
) : View(context) {

    enum class Kind {
        PAW, FURRY_HEAD, FURRY_BITMAP, EARS, TAIL, GEAR, PLAY, PAUSE, CLOSE, RAY, BOX, REFRESH, STAR, CHECK
    }

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tintColor
        style = Paint.Style.STROKE
        strokeWidth = UiKit.dp(context, 1.8f).toFloat()
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tintColor
        style = Paint.Style.FILL
    }
    private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Theme.BG_DEEP
        style = Paint.Style.FILL
    }
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Theme.TEXT_PRIMARY
        style = Paint.Style.FILL
    }

    private val path1 = Path()
    private val path2 = Path()
    private val path3 = Path()
    private val rect = RectF()

    private var furryDrawable: Drawable? = null

    init {
        if (kind == Kind.FURRY_BITMAP) {
            furryDrawable = runCatching {
                context.getDrawable(R.drawable.ic_floating_ball)
            }.getOrNull()
        } else {
            UiKit.pressScale(this)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        furryDrawable?.setBounds(0, 0, w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.30f

        if (kind == Kind.FURRY_BITMAP) {
            val d = furryDrawable
            if (d != null) {
                if (d.bounds.width() != width || d.bounds.height() != height) {
                    d.setBounds(0, 0, width, height)
                }
                d.draw(canvas)
            } else {
                drawFurryHead(canvas, cx, cy, r)
            }
            return
        }

        when (kind) {
            Kind.FURRY_HEAD -> drawFurryHead(canvas, cx, cy, r)
            Kind.PAW -> drawPaw(canvas, cx, cy, r)
            Kind.EARS -> drawEars(canvas, cx, cy, r)
            Kind.TAIL -> {
                val p = path1
                p.reset()
                p.moveTo(cx - r * 0.85f, cy + r * 0.55f)
                p.cubicTo(cx - r * 0.35f, cy - r * 0.75f, cx + r * 0.45f, cy + r * 0.90f, cx + r * 0.90f, cy - r * 0.35f)
                canvas.drawPath(p, stroke)
                canvas.drawCircle(cx + r * 0.90f, cy - r * 0.35f, r * 0.24f, fill)
            }
            Kind.GEAR -> {
                canvas.drawCircle(cx, cy, r * 0.45f, stroke)
                for (i in 0 until 8) {
                    val cos = GEAR_COS[i]
                    val sin = GEAR_SIN[i]
                    canvas.drawLine(
                        cx + r * 0.65f * cos, cy + r * 0.65f * sin,
                        cx + r * 1.12f * cos, cy + r * 1.12f * sin,
                        stroke
                    )
                }
            }
            Kind.PLAY -> {
                val p = path1
                p.reset()
                p.moveTo(cx - r * 0.45f, cy - r * 0.75f)
                p.lineTo(cx + r * 0.80f, cy)
                p.lineTo(cx - r * 0.45f, cy + r * 0.75f)
                p.close()
                canvas.drawPath(p, fill)
            }
            Kind.PAUSE -> {
                val rr = r * 0.10f
                canvas.drawRoundRect(cx - r * 0.55f, cy - r * 0.75f, cx - r * 0.15f, cy + r * 0.75f, rr, rr, fill)
                canvas.drawRoundRect(cx + r * 0.15f, cy - r * 0.75f, cx + r * 0.55f, cy + r * 0.75f, rr, rr, fill)
            }
            Kind.CLOSE -> {
                canvas.drawLine(cx - r * 0.55f, cy - r * 0.55f, cx + r * 0.55f, cy + r * 0.55f, stroke)
                canvas.drawLine(cx + r * 0.55f, cy - r * 0.55f, cx - r * 0.55f, cy + r * 0.55f, stroke)
            }
            Kind.RAY -> {
                canvas.drawLine(cx, cy - r * 1.05f, cx, cy + r * 0.65f, stroke)
                canvas.drawCircle(cx, cy + r * 0.78f, r * 0.20f, fill)
                canvas.drawLine(cx - r * 0.45f, cy - r * 0.35f, cx, cy - r * 0.72f, stroke)
                canvas.drawLine(cx + r * 0.45f, cy - r * 0.35f, cx, cy - r * 0.72f, stroke)
            }
            Kind.BOX -> {
                val rr = r * 0.18f
                canvas.drawRoundRect(cx - r * 0.85f, cy - r * 0.65f, cx + r * 0.85f, cy + r * 0.65f, rr, rr, stroke)
                canvas.drawLine(cx - r * 0.45f, cy - r * 0.65f, cx - r * 0.45f, cy - r * 1.0f, stroke)
                canvas.drawLine(cx + r * 0.45f, cy - r * 0.65f, cx + r * 0.45f, cy - r * 1.0f, stroke)
            }
            Kind.REFRESH -> {
                rect.set(cx - r * 0.75f, cy - r * 0.75f, cx + r * 0.75f, cy + r * 0.75f)
                canvas.drawArc(rect, -40f, 250f, false, stroke)
                val tip = path1
                tip.reset()
                tip.moveTo(cx + r * 0.60f, cy - r * 0.80f)
                tip.lineTo(cx + r * 0.95f, cy - r * 0.40f)
                tip.lineTo(cx + r * 0.42f, cy - r * 0.32f)
                tip.close()
                canvas.drawPath(tip, fill)
            }
            Kind.STAR -> {
                val p = path1
                p.reset()
                for (i in 0 until 8) {
                    val rr = if (i % 2 == 0) r * 0.95f else r * 0.38f
                    val x = cx + STAR_COS[i] * rr
                    val y = cy + STAR_SIN[i] * rr
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                canvas.drawPath(p, fill)
            }
            Kind.CHECK -> {
                val p = path1
                p.reset()
                p.moveTo(cx - r * 0.65f, cy + r * 0.05f)
                p.lineTo(cx - r * 0.15f, cy + r * 0.55f)
                p.lineTo(cx + r * 0.75f, cy - r * 0.55f)
                canvas.drawPath(p, stroke)
            }
            else -> {}
        }
    }

    private fun drawPaw(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        canvas.drawOval(cx - r * 0.78f, cy - r * 0.15f, cx + r * 0.78f, cy + r * 0.88f, fill)
        canvas.drawCircle(cx - r * 0.82f, cy - r * 0.52f, r * 0.30f, fill)
        canvas.drawCircle(cx - r * 0.30f, cy - r * 0.88f, r * 0.30f, fill)
        canvas.drawCircle(cx + r * 0.30f, cy - r * 0.88f, r * 0.30f, fill)
        canvas.drawCircle(cx + r * 0.82f, cy - r * 0.52f, r * 0.30f, fill)
    }

    private fun drawEars(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val p = path1
        p.reset()
        p.moveTo(cx - r * 0.95f, cy - r * 0.10f)
        p.lineTo(cx - r * 0.60f, cy - r * 1.05f)
        p.lineTo(cx - r * 0.08f, cy - r * 0.45f)
        p.lineTo(cx + r * 0.08f, cy - r * 0.45f)
        p.lineTo(cx + r * 0.60f, cy - r * 1.05f)
        p.lineTo(cx + r * 0.95f, cy - r * 0.10f)
        p.quadTo(cx, cy + r * 0.95f, cx - r * 0.95f, cy - r * 0.10f)
        p.close()
        canvas.drawPath(p, stroke)

        val inner = path2
        inner.reset()
        inner.moveTo(cx - r * 0.60f, cy - r * 0.22f)
        inner.lineTo(cx - r * 0.45f, cy - r * 0.72f)
        inner.lineTo(cx - r * 0.18f, cy - r * 0.38f)
        inner.close()
        canvas.drawPath(inner, fill)

        val inner2 = path3
        inner2.reset()
        inner2.moveTo(cx + r * 0.60f, cy - r * 0.22f)
        inner2.lineTo(cx + r * 0.45f, cy - r * 0.72f)
        inner2.lineTo(cx + r * 0.18f, cy - r * 0.38f)
        inner2.close()
        canvas.drawPath(inner2, fill)
    }

    private fun drawFurryHead(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val leftEar = path1
        leftEar.reset()
        leftEar.moveTo(cx - r * 1.00f, cy - r * 0.15f)
        leftEar.lineTo(cx - r * 1.15f, cy - r * 1.30f)
        leftEar.lineTo(cx - r * 0.35f, cy - r * 0.62f)
        leftEar.close()
        canvas.drawPath(leftEar, dark)
        canvas.drawPath(leftEar, stroke)

        val rightEar = path2
        rightEar.reset()
        rightEar.moveTo(cx + r * 1.00f, cy - r * 0.15f)
        rightEar.lineTo(cx + r * 1.15f, cy - r * 1.30f)
        rightEar.lineTo(cx + r * 0.35f, cy - r * 0.62f)
        rightEar.close()
        canvas.drawPath(rightEar, dark)
        canvas.drawPath(rightEar, stroke)

        val head = path3
        head.reset()
        head.moveTo(cx - r * 0.95f, cy - r * 0.10f)
        head.quadTo(cx - r * 1.05f, cy + r * 0.80f, cx, cy + r * 1.05f)
        head.quadTo(cx + r * 1.05f, cy + r * 0.80f, cx + r * 0.95f, cy - r * 0.10f)
        head.quadTo(cx, cy - r * 0.78f, cx - r * 0.95f, cy - r * 0.10f)
        head.close()
        canvas.drawPath(head, white)
        canvas.drawPath(head, stroke)

        canvas.drawCircle(cx - r * 0.38f, cy + r * 0.28f, r * 0.14f, fill)
        canvas.drawCircle(cx + r * 0.38f, cy + r * 0.28f, r * 0.14f, fill)
    }

    companion object {
        private val GEAR_COS = FloatArray(8) { i ->
            kotlin.math.cos(Math.toRadians(i * 45.0)).toFloat()
        }
        private val GEAR_SIN = FloatArray(8) { i ->
            kotlin.math.sin(Math.toRadians(i * 45.0)).toFloat()
        }
        private val STAR_COS = FloatArray(8) { i ->
            kotlin.math.cos(Math.toRadians(-90.0 + i * 45.0)).toFloat()
        }
        private val STAR_SIN = FloatArray(8) { i ->
            kotlin.math.sin(Math.toRadians(-90.0 + i * 45.0)).toFloat()
        }
    }
}
