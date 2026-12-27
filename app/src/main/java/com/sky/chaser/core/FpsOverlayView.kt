package com.sky.chaser.core

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class FpsOverlayView(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: TextView? = null
    private var lp: WindowManager.LayoutParams? = null

    fun attach() {
        if (view != null) return

        val tv = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 11f
            typeface = Typeface.create("monospace", Typeface.BOLD)
            setShadowLayer(2f, 0f, 1f, Color.BLACK)
            setBackgroundColor(0x66000000)
            setPadding(dp(6f), dp(2f), dp(6f), dp(2f))
            text = "FPS --"
        }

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

        runCatching { wm.addView(tv, params) }
        view = tv
        lp = params
    }

    fun update(fps: Float) {
        val tv = view ?: return
        tv.text = String.format("FPS %.1f", fps)
    }

    fun detach() {
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        lp = null
    }

    private fun dp(v: Float): Int =
        (v * context.resources.displayMetrics.density + 0.5f).toInt()
}
