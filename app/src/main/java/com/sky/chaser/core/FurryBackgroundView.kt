package com.sky.chaser.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.sky.chaser.R
import kotlin.math.max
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

    private val colorDeep = Theme.BG_DEEP
    private val colorSurface = Theme.BG_SURFACE
    private val colorElevated = Theme.BG_ELEVATED
    private val colorStar = Color.rgb(148, 224, 255)
    private val colorGlowTop = Color.argb(58, 92, 200, 255)
    private val colorGlowBottom = Color.argb(42, 167, 139, 250)
    private val colorTransparent = Color.TRANSPARENT

    private val mascotBitmap: Bitmap? = loadRandomMascot()

    private val mascotFlip = rng.nextBoolean()
    private val mascotOffsetX = (rng.nextFloat() - 0.5f) * 0.08f
    private val mascotOffsetY = (rng.nextFloat() - 0.5f) * 0.06f
    private val mascotAlpha = 68 + rng.nextInt(30)

    private val stars = List(64) {
        Star(
            x = rng.nextFloat(),
            y = rng.nextFloat(),
            radius = 0.7f + rng.nextFloat() * 1.7f,
            alpha = 18 + rng.nextInt(36)
        )
    }

    private val paws = List(6) {
        Paw(
            x = rng.nextFloat(),
            y = rng.nextFloat(),
            scale = 0.5f + rng.nextFloat() * 0.7f,
            rotation = rng.nextFloat() * 360f,
            alpha = 10 + rng.nextInt(14)
        )
    }

    private data class Star(val x: Float, val y: Float, val radius: Float, val alpha: Int)
    private data class Paw(val x: Float, val y: Float, val scale: Float, val rotation: Float, val alpha: Int)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dstRect = Rect()

    private var bgShader: Shader? = null
    private var glowTopShader: Shader? = null
    private var glowBottomShader: Shader? = null
    private var glowRadius = 0f
    private var glowTopX = 0f
    private var glowTopY = 0f
    private var glowBottomX = 0f
    private var glowBottomY = 0f

    private fun loadRandomMascot(): Bitmap? {
        return try {
            val id = mascotIds[rng.nextInt(mascotIds.size)]
            BitmapFactory.decodeResource(resources, id)
        } catch (_: Throwable) {
            null
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val wf = w.toFloat()
        val hf = h.toFloat()

        bgShader = LinearGradient(
            0f, 0f, 0f, hf,
            intArrayOf(colorDeep, colorSurface, colorDeep),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        glowRadius = max(wf, hf) * 0.62f
        glowTopX = wf * 0.84f
        glowTopY = hf * 0.12f
        glowBottomX = wf * 0.12f
        glowBottomY = hf * 0.90f
        glowTopShader = RadialGradient(
            glowTopX, glowTopY, glowRadius,
            colorGlowTop, colorTransparent,
            Shader.TileMode.CLAMP
        )
        glowBottomShader = RadialGradient(
            glowBottomX, glowBottomY, glowRadius,
            colorGlowBottom, colorTransparent,
            Shader.TileMode.CLAMP
        )

        val bmp = mascotBitmap ?: return
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        val cx = wf * (0.5f + mascotOffsetX)
        val cy = hf * (0.5f + mascotOffsetY)
        val scale = max(wf / bw, hf / bh) * 1.05f
        val dstW = (bw * scale).toInt()
        val dstH = (bh * scale).toInt()
        dstRect.set(
            (cx - dstW / 2f).toInt(),
            (cy - dstH / 2f).toInt(),
            (cx + dstW / 2f).toInt(),
            (cy + dstH / 2f).toInt()
        )
    }

    override fun onDraw(canvas: Canvas) {
        try {
            drawInternal(canvas)
        } catch (_: Throwable) {
            canvas.drawColor(colorDeep)
        }
    }

    private fun drawInternal(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val full = max(w, h)

        bgPaint.shader = bgShader
        if (bgShader != null) {
            canvas.drawRect(0f, 0f, w, h, bgPaint)
        } else {
            bgPaint.shader = null
            bgPaint.color = colorDeep
            canvas.drawRect(0f, 0f, w, h, bgPaint)
        }

        glowTopShader?.let { shader ->
            glowPaint.shader = shader
            canvas.drawCircle(glowTopX, glowTopY, glowRadius, glowPaint)
        }
        glowBottomShader?.let { shader ->
            glowPaint.shader = shader
            canvas.drawCircle(glowBottomX, glowBottomY, glowRadius, glowPaint)
        }
        glowPaint.shader = null

        for (i in stars.indices) {
            val s = stars[i]
            fillPaint.color = Color.argb(s.alpha, Color.red(colorStar), Color.green(colorStar), Color.blue(colorStar))
            canvas.drawCircle(w * s.x, h * s.y, s.radius, fillPaint)
        }

        for (i in paws.indices) {
            val paw = paws[i]
            val cx = w * paw.x
            val cy = h * paw.y
            val s = full * 0.036f * paw.scale
            if (s <= 0f) continue
            canvas.save()
            canvas.rotate(paw.rotation, cx, cy)
            fillPaint.color = Color.argb(
                paw.alpha,
                Color.red(colorStar),
                Color.green(colorStar),
                Color.blue(colorStar)
            )
            canvas.drawOval(cx - s * 1.15f, cy - s * 0.15f, cx + s * 1.15f, cy + s * 1.25f, fillPaint)
            canvas.drawCircle(cx - s * 1.18f, cy - s * 0.55f, s * 0.44f, fillPaint)
            canvas.drawCircle(cx - s * 0.42f, cy - s * 1.12f, s * 0.44f, fillPaint)
            canvas.drawCircle(cx + s * 0.42f, cy - s * 1.12f, s * 0.44f, fillPaint)
            canvas.drawCircle(cx + s * 1.18f, cy - s * 0.55f, s * 0.44f, fillPaint)
            canvas.restore()
        }

        val bmp = mascotBitmap ?: return
        if (dstRect.isEmpty) return

        bmpPaint.alpha = mascotAlpha
        if (mascotFlip) {
            val cx = w * (0.5f + mascotOffsetX)
            val cy = h * (0.5f + mascotOffsetY)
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
