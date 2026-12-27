package com.sky.chaser.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.roundToInt

class FpsOverlayView(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: FpsView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var hidden = false

    fun attach() {
        if (view != null) return

        val v = FpsView(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(8f)
            y = SafeArea.top(context) + dp(8f)
        }

        runCatching { wm.addView(v, params) }
        view = v
        lp = params
        v.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    /** 兼容旧调用：只更新检测帧率。 */
    fun update(fps: Float) {
        view?.setFps(Float.NaN, fps)
    }

    /** 同时显示采集帧率和检测帧率。 */
    fun update(captureFps: Float, detectFps: Float) {
        view?.setFps(captureFps, detectFps)
    }

    /** 自动送火期间隐藏 / 恢复 FPS 浮层。 */
    fun setHidden(hidden: Boolean) {
        this.hidden = hidden
        view?.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    fun detach() {
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        lp = null
    }

    private fun dp(v: Float): Int =
        (v * context.resources.displayMetrics.density + 0.5f).toInt()

    private class FpsView(context: Context) : View(context) {

        private val density = resources.displayMetrics.density

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCC07101F.toInt()
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x5538BDF8
            style = Paint.Style.STROKE
            strokeWidth = 1f * density
        }
        private val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7DD3FC")
            textSize = 10f * density
            typeface = Typeface.create("monospace", Typeface.BOLD)
        }
        private val detPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2DD4BF")
            textSize = 10f * density
            typeface = Typeface.create("monospace", Typeface.BOLD)
        }

        private val widthPx = (86f * density).toInt()
        private val heightPx = (40f * density).toInt()
        private val padding = 8f * density
        private val radius = 11f * density

        private var lastCap = Float.NaN
        private var lastDet = Float.NaN
        private var capText = "采集 --"
        private var detText = "检测 --"

        fun setFps(captureFps: Float, detectFps: Float) {
            val capChanged = captureFps.isNaN().not() &&
                (lastCap.isNaN() || abs(captureFps - lastCap) >= 0.05f)
            val detChanged = detectFps.isNaN().not() &&
                (lastDet.isNaN() || abs(detectFps - lastDet) >= 0.05f)
            if (!capChanged && !detChanged) return

            if (capChanged) {
                lastCap = captureFps
                capText = "采集 ${oneDecimal(captureFps)}"
            }
            if (detChanged) {
                lastDet = detectFps
                detText = "检测 ${oneDecimal(detectFps)}"
            }
            invalidate()
        }

        private fun oneDecimal(v: Float): String {
            val n = (v * 10f).roundToInt().coerceAtLeast(0)
            return "${n / 10}.${n % 10}"
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(widthPx, heightPx)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val r = radius
            canvas.drawRoundRect(0f, 0f, w, h, r, r, bgPaint)
            canvas.drawRoundRect(
                0.5f * density, 0.5f * density,
                w - 0.5f * density, h - 0.5f * density,
                r, r, borderPaint
            )

            val x = padding
            val firstBaseline = 11f * density + capPaint.textSize * 0.85f
            val secondBaseline = firstBaseline + 14f * density
            canvas.drawText(capText, x, firstBaseline, capPaint)
            canvas.drawText(detText, x, secondBaseline, detPaint)
        }
    }
}
