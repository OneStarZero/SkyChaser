package com.sky.chaser.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import com.sky.chaser.R
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class FurryBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val rng = Random(System.nanoTime() xor hashCode().toLong())

    private val mascotIds = intArrayOf(
        R.drawable.furry_bg_01,
        R.drawable.furry_bg_02,
        R.drawable.furry_bg_03
    )

    private val mascotBitmap: Bitmap? = loadRandomMascot()

    private val mascotFlip = rng.nextBoolean()
    private val mascotOffsetX = (rng.nextFloat() - 0.5f) * 0.08f
    private val mascotOffsetY = (rng.nextFloat() - 0.5f) * 0.06f
    private val mascotAlpha = 68 + rng.nextInt(30)

    private val stars = List(90) {
        Star(
            x = rng.nextFloat(),
            y = rng.nextFloat(),
            radius = 0.7f + rng.nextFloat() * 1.8f,
            alpha = 18 + rng.nextInt(36)
        )
    }

    private val paws = List(7) {
        Paw(
            x = rng.nextFloat(),
            y = rng.nextFloat(),
            scale = 0.5f + rng.nextFloat() * 0.8f,
            rotation = rng.nextFloat() * 360f,
            alpha = 10 + rng.nextInt(14)
        )
    }

    private data class Star(val x: Float, val y: Float, val radius: Float, val alpha: Int)
    private data class Paw(val x: Float, val y: Float, val scale: Float, val rotation: Float, val alpha: Int)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dstRect = Rect()

    private fun loadRandomMascot(): Bitmap? {
        return try {
            val id = mascotIds[rng.nextInt(mascotIds.size)]
            BitmapFactory.decodeResource(resources, id)
        } catch (_: Throwable) {
            null
        }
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
        if (w <= 0f || h <= 0f) return
        val full = max(w, h)
        val density = context.resources.displayMetrics.density

        canvas.drawColor(Color.parseColor("#07101F"))
        fillPaint.color = Color.parseColor("#0B1220")
        canvas.drawRect(0f, 0f, w, h * 0.42f, fillPaint)
        fillPaint.color = Color.parseColor("#091020")
        canvas.drawRect(0f, h * 0.58f, w, h, fillPaint)

        for (s in stars) {
            fillPaint.color = Color.argb(s.alpha, 125, 211, 252)
            canvas.drawCircle(w * s.x, h * s.y, s.radius, fillPaint)
        }

        for (paw in paws) {
            val cx = w * paw.x
            val cy = h * paw.y
            val s = full * 0.036f * paw.scale
            if (s <= 0f) continue
            canvas.save()
            canvas.rotate(paw.rotation, cx, cy)
            fillPaint.color = Color.argb(paw.alpha, 125, 211, 252)
            canvas.drawOval(cx - s * 1.15f, cy - s * 0.15f, cx + s * 1.15f, cy + s * 1.25f, fillPaint)
            canvas.drawCircle(cx - s * 1.18f, cy - s * 0.55f, s * 0.44f, fillPaint)
            canvas.drawCircle(cx - s * 0.42f, cy - s * 1.12f, s * 0.44f, fillPaint)
            canvas.drawCircle(cx + s * 0.42f, cy - s * 1.12f, s * 0.44f, fillPaint)
            canvas.drawCircle(cx + s * 1.18f, cy - s * 0.55f, s * 0.44f, fillPaint)
            canvas.restore()
        }

        val bmp = mascotBitmap ?: return
        val cx = w * (0.5f + mascotOffsetX)
        val cy = h * (0.5f + mascotOffsetY)

        // 自适应撑满：按屏幕高度或宽度取最大覆盖，保持比例，不透明部分覆盖全屏
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val scale = max(w / bw, h / bh) * 1.05f
        val dstW = (bw * scale).toInt()
        val dstH = (bh * scale).toInt()

        dstRect.set(
            (cx - dstW / 2f).toInt(),
            (cy - dstH / 2f).toInt(),
            (cx + dstW / 2f).toInt(),
            (cy + dstH / 2f).toInt()
        )

        bmpPaint.alpha = mascotAlpha
        if (mascotFlip) {
            canvas.save()
            canvas.scale(-1f, 1f, cx, cy)
            canvas.drawBitmap(bmp, null, dstRect, bmpPaint)
            canvas.restore()
        } else {
            canvas.drawBitmap(bmp, null, dstRect, bmpPaint)
        }
        bmpPaint.alpha = 255
    }
}