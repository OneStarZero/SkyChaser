package com.sky.chaser.overlay
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.sky.chaser.core.IconView
import com.sky.chaser.core.Theme
import com.sky.chaser.core.UiKit
import com.sky.chaser.service.SkyChaserService
import kotlin.math.abs
class FloatMenuView(private val context: Context) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: LinearLayout? = null; private var ball: View? = null; private var panel: LinearLayout? = null
    private var status: TextView? = null; private var toggleBtn: TextView? = null; private var lp: WindowManager.LayoutParams? = null
    private var alphaFloat = 0.85f
    fun attach() {
        if (root != null) return
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val ballView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Theme.BG_ELEVATED); setStroke(UiKit.dp(context, 1f), Theme.ACCENT_ICE) }
            val size = UiKit.dp(context, 48f); layoutParams = LinearLayout.LayoutParams(size, size)
            addView(IconView(context, IconView.Kind.PAW), LinearLayout.LayoutParams(UiKit.dp(context, 26f), UiKit.dp(context, 26f)))
        }
        ball = ballView
        val p = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 12f), UiKit.dp(context, 12f), UiKit.dp(context, 12f), UiKit.dp(context, 12f))
            background = UiKit.roundedBg(Theme.BG_SURFACE, UiKit.dp(context, Theme.R12).toFloat(), Theme.SECONDARY_DEEP, UiKit.dp(context, 1f))
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 220f), LinearLayout.LayoutParams.WRAP_CONTENT); visibility = View.GONE
        }
        p.addView(TextView(context).apply { text = "SkyChaser"; setTextColor(Theme.TEXT_PRIMARY); setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f); typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD) })
        status = TextView(context).apply { text = "采集: 已关闭"; setTextColor(Theme.TEXT_SECONDARY); setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(0, UiKit.dp(context, 4f), 0, 0) }
        p.addView(status)
        toggleBtn = UiKit.primaryButton(context, "开启采集").apply { setOnClickListener { SkyChaserService.toggleCapture(context) } }
        p.addView(toggleBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 38f)).apply { topMargin = UiKit.dp(context, 8f) })
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = UiKit.dp(context, 8f) } }
        val settings = UiKit.secondaryButton(context, "设置").apply {
            setOnClickListener { context.startActivity(android.content.Intent(context, com.sky.chaser.ui.SettingsActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(context, 36f), 1f)
        }
        val close = UiKit.secondaryButton(context, "收起").apply {
            setOnClickListener { p.visibility = View.GONE; ballView.visibility = View.VISIBLE }
            layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(context, 36f), 1f).apply { marginStart = UiKit.dp(context, 8f) }
        }
        row.addView(settings); row.addView(close); p.addView(row); panel = p
        container.addView(ballView); container.addView(p)
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START; x = UiKit.dp(context, 16f); y = UiKit.dp(context, 96f); alpha = alphaFloat
        }
        lp = params; root = container; runCatching { wm.addView(container, params) }
        val drag = object : View.OnTouchListener {
            var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val p0 = lp ?: return false
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = p0.x; sy = p0.y; tx = e.rawX; ty = e.rawY; moved = false; return true }
                    MotionEvent.ACTION_MOVE -> { val dx = e.rawX - tx; val dy = e.rawY - ty; if (abs(dx) > UiKit.dp(context, 3f) || abs(dy) > UiKit.dp(context, 3f)) moved = true; p0.x = sx + dx.toInt(); p0.y = sy + dy.toInt(); root?.let { wm.updateViewLayout(it, p0) }; return true }
                    MotionEvent.ACTION_UP -> { if (!moved && v == ballView) { ballView.visibility = View.GONE; p.visibility = View.VISIBLE }; return true }
                }
                return false
            }
        }
        ballView.setOnTouchListener(drag); p.setOnTouchListener(drag)
    }
    fun updateCaptureState(active: Boolean, text: String? = null) {
        status?.text = text ?: if (active) "采集: 运行中" else "采集: 已关闭"
        status?.setTextColor(if (active) Theme.SUCCESS else Theme.TEXT_SECONDARY)
        toggleBtn?.text = if (active) "关闭采集" else "开启采集"
    }
    fun detach() { root?.let { runCatching { wm.removeView(it) } }; root = null; ball = null; panel = null }
}
