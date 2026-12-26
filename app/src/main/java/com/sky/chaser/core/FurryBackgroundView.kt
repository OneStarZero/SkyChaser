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

/**
 * 随机绘制的蓝白/深灰 Furry 漫画角色背景。
 * 每次创建随机生成角色位置、表情、围巾颜色、护目镜位置，并叠加追踪框/星点装饰。
 * 无发光、无渐变文字、低对比不干扰前景。
 */
class FurryBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val seed = Random(System.nanoTime() xor hashCode().toLong())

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

    private val paws = List(6) {
        Paw(
            x = seed.nextFloat(),
            y = seed.nextFloat(),
            scale = 0.5f + seed.nextFloat() * 0.7f,
            rotation = seed.nextFloat() * 360f,
            alpha = 10 + seed.nextInt(14)
        )
    }

    private val mascot = Mascot(
        x = 0.48f + seed.nextFloat() * 0.22f,
        y = 0.52f + seed.nextFloat() * 0.20f,
        scale = 0.24f + seed.nextFloat() * 0.08f,
        flip = seed.nextBoolean(),
        scarfColor = if (seed.nextBoolean()) Color.parseColor("#B91C1C") else Color.parseColor("#1E3A5F"),
        gogglesOn = seed.nextBoolean(),
        earTilt = seed.nextFloat() * 0.25f - 0.125f,
        tintAlpha = 26 + seed.nextInt(14)
    )

    private data class Star(val x: Float, val y: Float, val radius: Float, val alpha: Int)
    private data class Connection(val start: Int, val end: Int, val alpha: Int)
    private data class Paw(val x: Float, val y: Float, val scale: Float, val rotation: Float, val alpha: Int)
    private data class Mascot(
        val x: Float,
        val y: Float,
        val scale: Float,
        val flip: Boolean,
        val scarfColor: Int,
        val gogglesOn: Boolean,
        val earTilt: Float,
        val tintAlpha: Int
    )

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

        // 追踪框装饰（软件特色）
        val boxSize = minSide * 0.16f
        val bx = w * mascot.x
        val by = h * mascot.y - minSide * 0.04f
        strokePaint.color = Color.argb(mascot.tintAlpha + 10, 56, 189, 248)
        strokePaint.strokeWidth = density * 1.2f
        val corner = boxSize * 0.28f
        // 四个角
        canvas.drawLine(bx - boxSize, by - boxSize, bx - boxSize + corner, by - boxSize, strokePaint)
        canvas.drawLine(bx - boxSize, by - boxSize, bx - boxSize, by - boxSize + corner, strokePaint)
        canvas.drawLine(bx + boxSize, by - boxSize, bx + boxSize - corner, by - boxSize, strokePaint)
        canvas.drawLine(bx + boxSize, by - boxSize, bx + boxSize, by - boxSize + corner, strokePaint)
        canvas.drawLine(bx - boxSize, by + boxSize, bx - boxSize + corner, by + boxSize, strokePaint)
        canvas.drawLine(bx - boxSize, by + boxSize, bx - boxSize, by + boxSize - corner, strokePaint)
        canvas.drawLine(bx + boxSize, by + boxSize, bx + boxSize - corner, by + boxSize, strokePaint)
        canvas.drawLine(bx + boxSize, by + boxSize, bx + boxSize, by + boxSize - corner, strokePaint)

        // 随机 Furry 角色
        drawMascot(canvas, w, h, minSide, density)
    }

    private fun drawMascot(canvas: Canvas, w: Float, h: Float, minSide: Float, density: Float) {
        val cx = w * mascot.x
        val cy = h * mascot.y
        val s = minSide * mascot.scale
        val dir = if (mascot.flip) -1f else 1f
        val a = mascot.tintAlpha

        val white = Color.argb(a + 30, 226, 232, 240)
        val blue = Color.argb(a + 16, 56, 189, 248)
        val dark = Color.argb(a + 34, 30, 41, 59)
        val line = Color.argb(a + 44, 56, 189, 248)

        // 身体
        fillPaint.color = dark
        canvas.drawRoundRect(
            RectF(cx - s * 0.52f, cy + s * 0.28f, cx + s * 0.52f, cy + s * 1.05f),
            s * 0.24f, s * 0.24f, fillPaint
        )

        // 手臂
        fillPaint.color = dark
        canvas.drawRoundRect(
            RectF(cx - s * 1.00f, cy + s * 0.38f, cx - s * 0.52f, cy + s * 0.82f),
            s * 0.16f, s * 0.16f, fillPaint
        )
        canvas.drawRoundRect(
            RectF(cx + s * 0.52f, cy + s * 0.38f, cx + s * 1.00f, cy + s * 0.82f),
            s * 0.16f, s * 0.16f, fillPaint
        )

        // 爪子
        fillPaint.color = Color.argb(a + 30, 148, 120, 100)
        canvas.drawCircle(cx - s * 1.02f, cy + s * 0.86f, s * 0.16f, fillPaint)
        canvas.drawCircle(cx + s * 1.02f, cy + s * 0.86f, s * 0.16f, fillPaint)

        // 尾巴
        strokePaint.color = blue
        strokePaint.strokeWidth = s * 0.18f
        val tail = Path()
        tail.moveTo(cx + s * 0.46f, cy + s * 0.86f)
        tail.quadTo(cx + s * 1.24f * dir, cy + s * 0.72f, cx + s * 0.94f * dir, cy + s * 0.10f)
        canvas.drawPath(tail, strokePaint)

        // 双耳
        fillPaint.color = dark
        val earL = Path()
        earL.moveTo(cx - s * 0.62f, cy - s * 0.62f)
        earL.lineTo(cx - s * (0.90f + mascot.earTilt), cy - s * 1.32f)
        earL.lineTo(cx - s * 0.16f, cy - s * 0.86f)
        earL.close()
        canvas.drawPath(earL, fillPaint)

        val earR = Path()
        earR.moveTo(cx + s * 0.62f, cy - s * 0.62f)
        earR.lineTo(cx + s * (0.90f - mascot.earTilt), cy - s * 1.32f)
        earR.lineTo(cx + s * 0.16f, cy - s * 0.86f)
        earR.close()
        canvas.drawPath(earR, fillPaint)

        // 内耳蓝
        fillPaint.color = blue
        val earLi = Path()
        earLi.moveTo(cx - s * 0.56f, cy - s * 0.70f)
        earLi.lineTo(cx - s * 0.74f, cy - s * 1.14f)
        earLi.lineTo(cx - s * 0.34f, cy - s * 0.86f)
        earLi.close()
        canvas.drawPath(earLi, fillPaint)

        val earRi = Path()
        earRi.moveTo(cx + s * 0.56f, cy - s * 0.70f)
        earRi.lineTo(cx + s * 0.74f, cy - s * 1.14f)
        earRi.lineTo(cx + s * 0.34f, cy - s * 0.86f)
        earRi.close()
        canvas.drawPath(earRi, fillPaint)

        // 头部（浅色脸）
        fillPaint.color = white
        val head = Path()
        head.moveTo(cx - s * 0.78f, cy - s * 0.48f)
        head.quadTo(cx - s * 0.88f, cy + s * 0.30f, cx, cy + s * 0.46f)
        head.quadTo(cx + s * 0.88f, cy + s * 0.30f, cx + s * 0.78f, cy - s * 0.48f)
        head.quadTo(cx, cy - s * 0.92f, cx - s * 0.78f, cy - s * 0.48f)
        head.close()
        canvas.drawPath(head, fillPaint)
        strokePaint.color = line
        strokePaint.strokeWidth = density * 1.2f
        canvas.drawPath(head, strokePaint)

        // 头顶蓝色毛发
        fillPaint.color = blue
        val topFur = Path()
        topFur.moveTo(cx - s * 0.66f, cy - s * 0.52f)
        topFur.quadTo(cx - s * 0.30f, cy - s * 0.92f, cx, cy - s * 0.88f)
        topFur.quadTo(cx + s * 0.30f, cy - s * 0.92f, cx + s * 0.66f, cy - s * 0.52f)
        topFur.quadTo(cx + s * 0.30f, cy - s * 0.62f, cx, cy - s * 0.60f)
        topFur.quadTo(cx - s * 0.30f, cy - s * 0.62f, cx - s * 0.66f, cy - s * 0.52f)
        topFur.close()
        canvas.drawPath(topFur, fillPaint)

        // 护目镜
        if (mascot.gogglesOn) {
            fillPaint.color = Color.argb(a + 40, 11, 18, 32)
            canvas.drawRoundRect(
                RectF(cx - s * 0.72f, cy - s * 0.42f, cx - s * 0.06f, cy - s * 0.18f),
                s * 0.14f, s * 0.14f, fillPaint
            )
            canvas.drawRoundRect(
                RectF(cx + s * 0.06f, cy - s * 0.42f, cx + s * 0.72f, cy - s * 0.18f),
                s * 0.14f, s * 0.14f, fillPaint
            )
            strokePaint.color = line
            strokePaint.strokeWidth = density * 1.0f
            canvas.drawRoundRect(
                RectF(cx - s * 0.72f, cy - s * 0.42f, cx - s * 0.06f, cy - s * 0.18f),
                s * 0.14f, s * 0.14f, strokePaint
            )
            canvas.drawRoundRect(
                RectF(cx + s * 0.06f, cy - s * 0.42f, cx + s * 0.72f, cy - s * 0.18f),
                s * 0.14f, s * 0.14f, strokePaint
            )
            canvas.drawLine(cx - s * 0.06f, cy - s * 0.30f, cx + s * 0.06f, cy - s * 0.30f, strokePaint)
        }

        // 眼睛
        fillPaint.color = Color.argb(a + 50, 125, 211, 252)
        canvas.drawCircle(cx - s * 0.30f, cy - s * 0.02f, s * 0.12f, fillPaint)
        canvas.drawCircle(cx + s * 0.30f, cy - s * 0.02f, s * 0.12f, fillPaint)
        fillPaint.color = Color.argb(a + 60, 7, 16, 31)
        canvas.drawCircle(cx - s * 0.30f, cy, s * 0.06f, fillPaint)
        canvas.drawCircle(cx + s * 0.30f, cy, s * 0.06f, fillPaint)

        // 鼻子
        fillPaint.color = blue
        val nose = Path()
        nose.moveTo(cx - s * 0.07f, cy + s * 0.16f)
        nose.lineTo(cx + s * 0.07f, cy + s * 0.16f)
        nose.lineTo(cx, cy + s * 0.24f)
        nose.close()
        canvas.drawPath(nose, fillPaint)

        // 围巾
        fillPaint.color = Color.argb(a + 28, Color.red(mascot.scarfColor), Color.green(mascot.scarfColor), Color.blue(mascot.scarfColor))
        canvas.drawRoundRect(
            RectF(cx - s * 0.60f, cy + s * 0.40f, cx + s * 0.60f, cy + s * 0.58f),
            s * 0.10f, s * 0.10f, fillPaint
        )
        // 围巾飘带
        val scarfTail = Path()
        scarfTail.moveTo(cx - s * 0.58f, cy + s * 0.46f)
        scarfTail.quadTo(cx - s * 0.95f, cy + s * 0.52f, cx - s * 0.86f, cy + s * 0.92f)
        scarfTail.lineTo(cx - s * 0.70f, cy + s * 0.88f)
        scarfTail.quadTo(cx - s * 0.76f, cy + s * 0.60f, cx - s * 0.50f, cy + s * 0.54f)
        scarfTail.close()
        canvas.drawPath(scarfTail, fillPaint)
    }
}