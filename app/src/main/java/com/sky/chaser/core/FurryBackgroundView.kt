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

    private val seed = Random(System.nanoTime())
    private val earSlots = listOf(
        seed.nextFloat() to seed.nextFloat(),
        seed.nextFloat() to seed.nextFloat()
    )
    private val tailAnchors = List(3) {
        Triple(
            seed.nextFloat(),
            seed.nextFloat(),
            seed.nextFloat() * 1.4f - 0.7f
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

    private data class Paw(val x: Float, val y: Float, val scale: Float, val rotation: Float, val alpha: Int)
    private data class Star(val x: Float, val y: Float, val radius: Float, val alpha: Int)
    private data class Connection(val start: Int, val end: Int, val alpha: Int)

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

        canvas.drawColor(Color.parseColor("#07101F"))

        fillPaint.color = Color.parseColor("#0B1220")
        canvas.drawRect(0f, 0f, w, h * 0.42f, fillPaint)
        fillPaint.color = Color.parseColor("#091020")
        canvas.drawRect(0f, h * 0.58f, w, h, fillPaint)

        for ((idx, slot) in earSlots.withIndex()) {
            val side = if (idx == 0) -1f else 1f
            val baseX = w * (0.16f + slot.first * 0.68f)
            val baseY = h * (0.14f + slot.second * 0.22f)
            val earW = minSide * (0.28f + slot.first * 0.18f)
            val earH = minSide * (0.34f + slot.second * 0.20f)

            val outer = Path()
            outer.moveTo(baseX, baseY)
            outer.quadTo(baseX + side * earW * 0.45f, baseY - earH * 0.85f, baseX + side * earW, baseY - earH * 0.25f)
            outer.quadTo(baseX + side * earW * 0.48f, baseY + earH * 0.28f, baseX, baseY)
            outer.close()

            fillPaint.color = Color.argb(26, 30, 58, 95)
            canvas.drawPath(outer, fillPaint)

            strokePaint.color = Color.argb(22, 56, 189, 248)
            strokePaint.strokeWidth = context.resources.displayMetrics.density * 1.5f
            canvas.drawPath(outer, strokePaint)
        }

        for (t in tailAnchors) {
            val startX = w * t.first
            val startY = h * (0.55f + t.second * 0.35f)
            val cx1 = startX + w * 0.22f * t.third
            val cy1 = startY - h * 0.16f
            val cx2 = startX - w * 0.18f * t.third
            val cy2 = startY + h * 0.14f
            val endX = startX + w * 0.30f * t.third
            val endY = startY - h * 0.10f

            val p = Path()
            p.moveTo(startX, startY)
            p.cubicTo(cx1, cy1, cx2, cy2, endX, endY)

            strokePaint.color = Color.argb(20, 30, 58, 95)
            strokePaint.strokeWidth = minSide * 0.065f
            canvas.drawPath(p, strokePaint)

            strokePaint.color = Color.argb(26, 56, 189, 248)
            strokePaint.strokeWidth = context.resources.displayMetrics.density * 1.2f
            canvas.drawPath(p, strokePaint)
        }

        for (paw in paws) {
            val cx = w * paw.x
            val cy = h * paw.y
            val s = minSide * 0.038f * paw.scale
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

        for (conn in connections) {
            val a = stars[conn.start]
            val b = stars[conn.end]
            strokePaint.color = Color.argb(conn.alpha, 56, 189, 248)
            strokePaint.strokeWidth = context.resources.displayMetrics.density * 0.8f
            canvas.drawLine(w * a.x, h * a.y, w * b.x, h * b.y, strokePaint)
        }

        for (s in stars) {
            fillPaint.color = Color.argb(s.alpha, 125, 211, 252)
            canvas.drawCircle(w * s.x, h * s.y, s.radius, fillPaint)
        }

        val centerX = w * 0.86f
        val centerY = h * 0.78f
        val radius = minSide * 0.30f
        strokePaint.color = Color.argb(22, 56, 189, 248)
        strokePaint.strokeWidth = context.resources.displayMetrics.density * 1.2f
        canvas.drawArc(
            RectF(centerX - radius, centerY - radius, centerX + radius, centerY + radius),
            195f, 80f, false, strokePaint
        )
        canvas.drawArc(
            RectF(centerX - radius * 0.72f, centerY - radius * 0.72f, centerX + radius * 0.72f, centerY + radius * 0.72f),
            215f, 55f, false, strokePaint
        )

        fillPaint.color = Color.argb(36, 56, 189, 248)
        canvas.drawCircle(centerX, centerY, context.resources.displayMetrics.density * 2.5f, fillPaint)

        strokePaint.color = Color.argb(10, 148, 163, 184)
        strokePaint.strokeWidth = 1f
        canvas.drawLine(w * 0.5f, 0f, w * 0.5f, h, strokePaint)
        canvas.drawLine(0f, h * 0.5f, w, h * 0.5f, strokePaint)
    }
}