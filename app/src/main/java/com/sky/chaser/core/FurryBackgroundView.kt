package com.sky.chaser.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.min
import kotlin.random.Random

class FurryBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val seed = Random(System.nanoTime() xor hashCode().toLong())

    private val earSlots = List(2) {
        EarSlot(
            x = 0.12f + seed.nextFloat() * 0.76f,
            y = 0.10f + seed.nextFloat() * 0.26f,
            w = 0.26f + seed.nextFloat() * 0.18f,
            h = 0.32f + seed.nextFloat() * 0.20f,
            side = if (it == 0) -1f else 1f
        )
    }

    private val tailAnchors = List(3) {
        TailAnchor(
            x = seed.nextFloat(),
            y = 0.55f + seed.nextFloat() * 0.35f,
            curve = seed.nextFloat() * 1.4f - 0.7f,
            width = 0.045f + seed.nextFloat() * 0.03f
        )
    }

    private val paws = List(7) {
        Paw(
            x = seed.nextFloat(),
            y = seed.nextFloat(),
            scale = 0.55f + seed.nextFloat() * 0.85f,
            rotation = seed.nextFloat() * 360f,
            alpha = 10 + seed.nextInt(16)
        )
    }

    private val stars = List(90) {
        Star(
            x = seed.nextFloat(),
            y = seed.nextFloat(),
            radius = 0.8f + seed.nextFloat() * 2.0f,
            alpha = 18 + seed.nextInt(40)
        )
    }

    private val connections = List(14) {
        Connection(
            start = seed.nextInt(stars.size),
            end = seed.nextInt(stars.size),
            alpha = 10 + seed.nextInt(18)
        )
    }

    // 随机 Furry 角色位置与姿态
    private val mascot = Mascot(
        x = 0.55f + seed.nextFloat() * 0.30f,
        y = 0.55f + seed.nextFloat() * 0.25f,
        scale = 0.20f + seed.nextFloat() * 0.10f,
        flip = seed.nextBoolean(),
        tintAlpha = 28 + seed.nextInt(18)
    )

    private data class EarSlot(val x: Float, val y: Float, val w: Float, val h: Float, val side: Float)
    private data class TailAnchor(val x: Float, val y: Float, val curve: Float, val width: Float)
    private data class Paw(val x: Float, val y: Float, val scale: Float, val rotation: Float, val alpha: Int)
    private data class Star(val x: Float, val y: Float, val radius: Float, val alpha: Int)
    private data class Connection(val start: Int, val end: Int, val alpha: Int)
    private data class Mascot(val x: Float, val y: Float, val scale: Float, val flip: Boolean, val tintAlpha: Int)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        try {
            drawInternal(canvas)
        } catch (_: Throwable) {
            canvas.drawColor(Color.parseColor("#07101F"))
        }
    }

    private fun drawInternal(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || w.isNaN() || h.isNaN()) return
        val minSide = min(w, h)
        if (minSide <= 0f) return
        val density = context.resources.displayMetrics.density

        canvas.drawColor(Color.parseColor("#07101F"))

        fillPaint.color = Color.parseColor("#0B1220")
        canvas.drawRect(0f, 0f, w, h * 0.42f, fillPaint)
        fillPaint.color = Color.parseColor("#091020")
        canvas.drawRect(0f, h * 0.58f, w, h, fillPaint)

        // 随机兽耳剪影
        for (ear in earSlots) {
            val baseX = w * ear.x
            val baseY = h * ear.y
            val earW = minSide * ear.w
            val earH = minSide * ear.h

            val outer = Path()
            outer.moveTo(baseX, baseY)
            outer.quadTo(
                baseX + ear.side * earW * 0.45f,
                baseY - earH * 0.85f,
                baseX + ear.side * earW,
                baseY - earH * 0.25f
            )
            outer.quadTo(
                baseX + ear.side * earW * 0.48f,
                baseY + earH * 0.28f,
                baseX,
                baseY
            )
            outer.close()

            fillPaint.color = Color.argb(24, 30, 58, 95)
            canvas.drawPath(outer, fillPaint)
            strokePaint.color = Color.argb(20, 56, 189, 248)
            strokePaint.strokeWidth = density * 1.4f
            canvas.drawPath(outer, strokePaint)
        }

        // 随机尾巴
        for (t in tailAnchors) {
            val startX = w * t.x
            val startY = h * t.y
            val p = Path()
            p.moveTo(startX, startY)
            p.cubicTo(
                startX + w * 0.22f * t.curve,
                startY - h * 0.16f,
                startX - w * 0.18f * t.curve,
                startY + h * 0.14f,
                startX + w * 0.30f * t.curve,
                startY - h * 0.10f
            )
            strokePaint.color = Color.argb(18, 30, 58, 95)
            strokePaint.strokeWidth = minSide * t.width
            canvas.drawPath(p, strokePaint)
            strokePaint.color = Color.argb(24, 56, 189, 248)
            strokePaint.strokeWidth = density * 1.1f
            canvas.drawPath(p, strokePaint)
        }

        // 随机爪印
        for (paw in paws) {
            val cx = w * paw.x
            val cy = h * paw.y
            val s = minSide * 0.036f * paw.scale
            if (s <= 0f) continue

            canvas.save()
            canvas.rotate(paw.rotation, cx, cy)
            fillPaint.color = Color.argb(paw.alpha, 125, 211, 252)
            canvas.drawOval(RectF(cx - s * 1.15f, cy - s * 0.15f, cx + s * 1.15f, cy + s * 1.25f), fillPaint)
            canvas.drawCircle(cx - s * 1.18f, cy - s * 0.55f, s * 0.44f, fillPaint)
            canvas.drawCircle(cx - s * 0.42f, cy - s * 1.12f, s * 0.44f, fillPaint)
            canvas.drawCircle(cx + s * 0.42f, cy - s * 1.12f, s * 0.44f, fillPaint)
            canvas.drawCircle(cx + s * 1.18f, cy - s * 0.55f, s * 0.44f, fillPaint)
            canvas.restore()
        }

        // 星点与连线
        for (conn in connections) {
            val a = stars[conn.start]
            val b = stars[conn.end]
            strokePaint.color = Color.argb(conn.alpha, 56, 189, 248)
            strokePaint.strokeWidth = density * 0.8f
            canvas.drawLine(w * a.x, h * a.y, w * b.x, h * b.y, strokePaint)
        }
        for (s in stars) {
            fillPaint.color = Color.argb(s.alpha, 125, 211, 252)
            canvas.drawCircle(w * s.x, h * s.y, s.radius, fillPaint)
        }

        // 随机 Furry 角色形象
        drawMascot(canvas, w, h, minSide, density)
    }

    private fun drawMascot(canvas: Canvas, w: Float, h: Float, minSide: Float, density: Float) {
        val cx = w * mascot.x
        val cy = h * mascot.y
        val s = minSide * mascot.scale
        val dir = if (mascot.flip) -1f else 1f
        val alpha = mascot.tintAlpha

        // 身体
        fillPaint.color = Color.argb(alpha, 56, 189, 248)
        canvas.drawOval(RectF(cx - s * 0.75f, cy - s * 0.10f, cx + s * 0.75f, cy + s * 1.10f), fillPaint)

        // 头部
        fillPaint.color = Color.argb(alpha + 10, 125, 211, 252)
        canvas.drawOval(RectF(cx - s * 0.70f, cy - s * 1.00f, cx + s * 0.70f, cy + s * 0.10f), fillPaint)

        // 耳朵
        val earL = Path()
        earL.moveTo(cx - s * 0.55f, cy - s * 0.72f)
        earL.lineTo(cx - s * 0.82f * dir, cy - s * 1.42f)
        earL.lineTo(cx - s * 0.18f, cy - s * 0.92f)
        earL.close()
        canvas.drawPath(earL, fillPaint)

        val earR = Path()
        earR.moveTo(cx + s * 0.55f, cy - s * 0.72f)
        earR.lineTo(cx + s * 0.82f * dir, cy - s * 1.42f)
        earR.lineTo(cx + s * 0.18f, cy - s * 0.92f)
        earR.close()
        canvas.drawPath(earR, fillPaint)

        // 尾巴
        strokePaint.color = Color.argb(alpha + 8, 56, 189, 248)
        strokePaint.strokeWidth = s * 0.20f
        val tail = Path()
        tail.moveTo(cx + s * 0.60f, cy + s * 0.60f)
        tail.quadTo(
            cx + s * 1.35f * dir, cy + s * 0.20f,
            cx + s * 1.00f * dir, cy - s * 0.55f
        )
        canvas.drawPath(tail, strokePaint)

        // 眼睛
        val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alpha + 40, 7, 16, 31)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx - s * 0.28f, cy - s * 0.42f, s * 0.10f, eye)
        canvas.drawCircle(cx + s * 0.28f, cy - s * 0.42f, s * 0.10f, eye)

        // 高光
        fillPaint.color = Color.argb(alpha + 60, 226, 232, 240)
        canvas.drawCircle(cx - s * 0.32f, cy - s * 0.46f, s * 0.035f, fillPaint)
        canvas.drawCircle(cx + s * 0.24f, cy - s * 0.46f, s * 0.035f, fillPaint)

        // 轮廓描边
        strokePaint.color = Color.argb(alpha + 30, 56, 189, 248)
        strokePaint.strokeWidth = density * 1.4f
        canvas.drawOval(RectF(cx - s * 0.70f, cy - s * 1.00f, cx + s * 0.70f, cy + s * 0.10f), strokePaint)
        canvas.drawOval(RectF(cx - s * 0.75f, cy - s * 0.10f, cx + s * 0.75f, cy + s * 1.10f), strokePaint)
    }
}