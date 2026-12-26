package com.sky.chaser.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

class IconView(
    context: Context,
    private val kind: Kind,
    private val tintColor: Int = Theme.ACCENT_ICE
) : View(context) {

    enum class Kind {
        PAW, FURRY_HEAD, EARS, TAIL, GEAR, PLAY, PAUSE, CLOSE, RAY, BOX, REFRESH, STAR, CHECK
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

    init {
        UiKit.pressScale(this)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.30f

        when (kind) {
            Kind.FURRY_HEAD -> drawFurryHead(canvas, cx, cy, r)
            Kind.PAW -> drawPaw(canvas, cx, cy, r)
            Kind.EARS -> drawEars(canvas, cx, cy, r)
            Kind.TAIL -> {
                val p = Path()
                p.moveTo(cx - r * 0.85f, cy + r * 0.55f)
                p.cubicTo(cx - r * 0.35f, cy - r * 0.75f, cx + r * 0.45f, cy + r * 0.90f, cx + r * 0.90f, cy - r * 0.35f)
                canvas.drawPath(p, stroke)
                canvas.drawCircle(cx + r * 0.90f, cy - r * 0.35f, r * 0.24f, fill)
            }
            Kind.GEAR -> {
                canvas.drawCircle(cx, cy, r * 0.45f, stroke)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val cos = kotlin.math.cos(a).toFloat()
                    val sin = kotlin.math.sin(a).toFloat()
                    canvas.drawLine(cx + r * 0.65f * cos, cy + r * 0.65f * sin,
                        cx + r * 1.12f * cos, cy + r * 1.12f * sin, stroke)
                }
            }
            Kind.PLAY -> {
                val p = Path()
                p.moveTo(cx - r * 0.45f, cy - r * 0.75f)
                p.lineTo(cx + r * 0.80f, cy)
                p.lineTo(cx - r * 0.45f, cy + r * 0.75f)
                p.close()
                canvas.drawPath(p, fill)
            }
            Kind.PAUSE -> {
                canvas.drawRoundRect(RectF(cx - r * 0.55f, cy - r * 0.75f, cx - r * 0.15f, cy + r * 0.75f), r * 0.1f, r * 0.1f, fill)
                canvas.drawRoundRect(RectF(cx + r * 0.15f, cy - r * 0.75f, cx + r * 0.55f, cy + r * 0.75f), r * 0.1f, r * 0.1f, fill)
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
                canvas.drawRoundRect(RectF(cx - r * 0.85f, cy - r * 0.65f, cx + r * 0.85f, cy + r * 0.65f), r * 0.18f, r * 0.18f, stroke)
                canvas.drawLine(cx - r * 0.45f, cy - r * 0.65f, cx - r * 0.45f, cy - r * 1.0f, stroke)
                canvas.drawLine(cx + r * 0.45f, cy - r * 0.65f, cx + r * 0.45f, cy - r * 1.0f, stroke)
            }
            Kind.REFRESH -> {
                val rect = RectF(cx - r * 0.75f, cy - r * 0.75f, cx + r * 0.75f, cy + r * 0.75f)
                canvas.drawArc(rect, -40f, 250f, false, stroke)
                val tip = Path()
                tip.moveTo(cx + r * 0.60f, cy - r * 0.80f)
                tip.lineTo(cx + r * 0.95f, cy - r * 0.40f)
                tip.lineTo(cx + r * 0.42f, cy - r * 0.32f)
                tip.close()
                canvas.drawPath(tip, fill)
            }
            Kind.STAR -> {
                val p = Path()
                for (i in 0 until 8) {
                    val angle = Math.toRadians(-90.0 + i * 45.0)
                    val rr = if (i % 2 == 0) r * 0.95f else r * 0.38f
                    val x = cx + (kotlin.math.cos(angle) * rr).toFloat()
                    val y = cy + (kotlin.math.sin(angle) * rr).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                canvas.drawPath(p, fill)
            }
            Kind.CHECK -> {
                val p = Path()
                p.moveTo(cx - r * 0.65f, cy + r * 0.05f)
                p.lineTo(cx - r * 0.15f, cy + r * 0.55f)
                p.lineTo(cx + r * 0.75f, cy - r * 0.55f)
                canvas.drawPath(p, stroke)
            }
        }
    }

    private fun drawPaw(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        canvas.drawOval(RectF(cx - r * 0.78f, cy - r * 0.15f, cx + r * 0.78f, cy + r * 0.88f), fill)
        canvas.drawCircle(cx - r * 0.82f, cy - r * 0.52f, r * 0.30f, fill)
        canvas.drawCircle(cx - r * 0.30f, cy - r * 0.88f, r * 0.30f, fill)
        canvas.drawCircle(cx + r * 0.30f, cy - r * 0.88f, r * 0.30f, fill)
        canvas.drawCircle(cx + r * 0.82f, cy - r * 0.52f, r * 0.30f, fill)
    }

    private fun drawEars(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val p = Path()
        p.moveTo(cx - r * 0.95f, cy - r * 0.10f)
        p.lineTo(cx - r * 0.60f, cy - r * 1.05f)
        p.lineTo(cx - r * 0.08f, cy - r * 0.45f)
        p.lineTo(cx + r * 0.08f, cy - r * 0.45f)
        p.lineTo(cx + r * 0.60f, cy - r * 1.05f)
        p.lineTo(cx + r * 0.95f, cy - r * 0.10f)
        p.quadTo(cx, cy + r * 0.95f, cx - r * 0.95f, cy - r * 0.10f)
        p.close()
        canvas.drawPath(p, stroke)

        val inner = Path()
        inner.moveTo(cx - r * 0.60f, cy - r * 0.22f)
        inner.lineTo(cx - r * 0.45f, cy - r * 0.72f)
        inner.lineTo(cx - r * 0.18f, cy - r * 0.38f)
        inner.close()
        canvas.drawPath(inner, fill)

        val inner2 = Path()
        inner2.moveTo(cx + r * 0.60f, cy - r * 0.22f)
        inner2.lineTo(cx + r * 0.45f, cy - r * 0.72f)
        inner2.lineTo(cx + r * 0.18f, cy - r * 0.38f)
        inner2.close()
        canvas.drawPath(inner2, fill)
    }

    /**
     * 参考蓝白/深灰福瑞漫画头像：双耳、头顶蓝毛、护目镜、眼睛、鼻子、围巾。
     */
    private fun drawFurryHead(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        // 双耳（深灰外耳 + 冰蓝内耳）
        val leftEar = Path()
        leftEar.moveTo(cx - r * 1.00f, cy - r * 0.15f)
        leftEar.lineTo(cx - r * 1.15f, cy - r * 1.30f)
        leftEar.lineTo(cx - r * 0.35f, cy - r * 0.62f)
        leftEar.close()
        canvas.drawPath(leftEar, dark)
        canvas.drawPath(leftEar, stroke)

        val leftEarIn = Path()
        leftEarIn.moveTo(cx - r * 0.90f, cy - r * 0.35f)
        leftEarIn.lineTo(cx - r * 1.00f, cy - r * 1.05f)
        leftEarIn.lineTo(cx - r * 0.55f, cy - r * 0.68f)
        leftEarIn.close()
        canvas.drawPath(leftEarIn, fill)

        val rightEar = Path()
        rightEar.moveTo(cx + r * 1.00f, cy - r * 0.15f)
        rightEar.lineTo(cx + r * 1.15f, cy - r * 1.30f)
        rightEar.lineTo(cx + r * 0.35f, cy - r * 0.62f)
        rightEar.close()
        canvas.drawPath(rightEar, dark)
        canvas.drawPath(rightEar, stroke)

        val rightEarIn = Path()
        rightEarIn.moveTo(cx + r * 0.90f, cy - r * 0.35f)
        rightEarIn.lineTo(cx + r * 1.00f, cy - r * 1.05f)
        rightEarIn.lineTo(cx + r * 0.55f, cy - r * 0.68f)
        rightEarIn.close()
        canvas.drawPath(rightEarIn, fill)

        // 头部轮廓（浅色脸）
        val head = Path()
        head.moveTo(cx - r * 0.95f, cy - r * 0.10f)
        head.quadTo(cx - r * 1.05f, cy + r * 0.80f, cx, cy + r * 1.05f)
        head.quadTo(cx + r * 1.05f, cy + r * 0.80f, cx + r * 0.95f, cy - r * 0.10f)
        head.quadTo(cx, cy - r * 0.78f, cx - r * 0.95f, cy - r * 0.10f)
        head.close()
        canvas.drawPath(head, white)
        canvas.drawPath(head, stroke)

        // 头顶蓝色毛发
        val topFur = Path()
        topFur.moveTo(cx - r * 0.80f, cy - r * 0.20f)
        topFur.quadTo(cx - r * 0.40f, cy - r * 0.78f, cx, cy - r * 0.72f)
        topFur.quadTo(cx + r * 0.40f, cy - r * 0.78f, cx + r * 0.80f, cy - r * 0.20f)
        topFur.quadTo(cx + r * 0.40f, cy - r * 0.40f, cx, cy - r * 0.38f)
        topFur.quadTo(cx - r * 0.40f, cy - r * 0.40f, cx - r * 0.80f, cy - r * 0.20f)
        topFur.close()
        canvas.drawPath(topFur, fill)

        // 护目镜（两个圆角镜片 + 中间桥）
        val goggle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Theme.BG_DEEP
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(cx - r * 0.86f, cy - r * 0.30f, cx - r * 0.10f, cy - r * 0.02f),
            r * 0.16f, r * 0.16f, goggle
        )
        canvas.drawRoundRect(
            RectF(cx + r * 0.10f, cy - r * 0.30f, cx + r * 0.86f, cy - r * 0.02f),
            r * 0.16f, r * 0.16f, goggle
        )
        // 镜片反光
        val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            style = Paint.Style.STROKE
            strokeWidth = r * 0.08f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx - r * 0.70f, cy - r * 0.22f, cx - r * 0.58f, cy - r * 0.12f, glint)
        canvas.drawLine(cx + r * 0.26f, cy - r * 0.22f, cx + r * 0.38f, cy - r * 0.12f, glint)
        canvas.drawLine(cx - r * 0.10f, cy - r * 0.16f, cx + r * 0.10f, cy - r * 0.16f, stroke)

        // 眼睛（蓝色）
        val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tintColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx - r * 0.38f, cy + r * 0.28f, r * 0.16f, eye)
        canvas.drawCircle(cx + r * 0.38f, cy + r * 0.28f, r * 0.16f, eye)
        // 瞳孔
        canvas.drawCircle(cx - r * 0.38f, cy + r * 0.30f, r * 0.08f, dark)
        canvas.drawCircle(cx + r * 0.38f, cy + r * 0.30f, r * 0.08f, dark)

        // 鼻子
        val nose = Path()
        nose.moveTo(cx - r * 0.10f, cy + r * 0.48f)
        nose.lineTo(cx + r * 0.10f, cy + r * 0.48f)
        nose.lineTo(cx, cy + r * 0.60f)
        nose.close()
        canvas.drawPath(nose, fill)

        // 围巾
        val scarf = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Theme.SECONDARY_DEEP
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(cx - r * 0.85f, cy + r * 0.76f, cx + r * 0.85f, cy + r * 1.02f),
            r * 0.12f, r * 0.12f, scarf
        )
    }
}