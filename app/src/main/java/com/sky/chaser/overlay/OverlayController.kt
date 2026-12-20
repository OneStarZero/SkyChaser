package com.sky.chaser.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import com.sky.chaser.R
import com.sky.chaser.permission.PermissionChecker
import com.sky.chaser.permission.PermissionSnapshot

/**
 * 悬浮窗主控：悬浮球 + 折叠面板。
 * 本阶段只做骨架与权限状态同步，识别/射线绘制后续接入。
 */
class OverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null
    private var params: WindowManager.LayoutParams? = null

    fun attach() {
        if (!PermissionChecker.canDrawOverlays(context)) return
        if (rootView != null) return

        val view = LayoutInflater.from(context).inflate(R.layout.overlay_root, null)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 120
        }

        rootView = view
        params = lp
        windowManager.addView(view, lp)

        bindViews(view)
        refreshPermissionState()
    }

    fun detach() {
        rootView?.let {
            runCatching { windowManager.removeView(it) }
        }
        rootView = null
        params = null
    }

    private fun overlayType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun bindViews(view: View) {
        val ball = view.findViewById<View>(R.id.overlay_ball)
        val panel = view.findViewById<View>(R.id.overlay_panel)
        val close = view.findViewById<View>(R.id.overlay_close)
        val settings = view.findViewById<View>(R.id.overlay_settings)

        ball.setOnClickListener {
            panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        // 悬浮球拖动
        ball.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                val lp = params ?: return false
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x
                        startY = lp.y
                        touchX = event.rawX
                        touchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        lp.x = startX + (event.rawX - touchX).toInt()
                        lp.y = startY + (event.rawY - touchY).toInt()
                        rootView?.let { windowManager.updateViewLayout(it, lp) }
                        return true
                    }
                }
                return false
            }
        })

        close.setOnClickListener {
            detach()
        }

        settings.setOnClickListener {
            val intent = android.content.Intent(
                context,
                com.sky.chaser.ui.SettingsActivity::class.java
            ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
        }
    }

    fun refreshPermissionState() {
        val view = rootView ?: return
        val snapshot: PermissionSnapshot = PermissionChecker.snapshot(context)
        val statusView = view.findViewById<android.widget.TextView>(R.id.overlay_permission_status)
        val items = snapshot.toItems()
        val missing = items.filter { it.required && !it.granted }
        statusView.text = if (missing.isEmpty()) {
            "权限就绪"
        } else {
            "缺少: " + missing.joinToString("、") { it.title }
        }
    }
}