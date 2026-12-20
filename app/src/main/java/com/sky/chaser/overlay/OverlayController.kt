package com.sky.chaser.overlay

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import com.sky.chaser.R
import com.sky.chaser.capture.DetectionResult
import com.sky.chaser.permission.PermissionChecker
import com.sky.chaser.service.SkyChaserService
import com.sky.chaser.ui.SettingsActivity
import kotlin.math.abs

class OverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var overlayView: OverlayView? = null

    private var ballView: View? = null
    private var panelView: View? = null
    private var captureStatusView: TextView? = null
    private var statsView: TextView? = null
    private var permissionView: TextView? = null
    private var toggleCaptureButton: Button? = null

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
        runCatching { windowManager.addView(view, lp) }

        attachOverlayView()
        bindViews(view)
        refreshPermissionState()
        updateCaptureState(false, "采集: 已关闭")
    }

    private fun attachOverlayView() {
        if (overlayView != null) return
        val ov = OverlayView(context)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        overlayView = ov
        runCatching { windowManager.addView(ov, lp) }
    }

    fun detach() {
        rootView?.let { runCatching { windowManager.removeView(it) } }
        overlayView?.let { runCatching { windowManager.removeView(it) } }
        rootView = null
        params = null
        overlayView = null
        ballView = null
        panelView = null
        captureStatusView = null
        statsView = null
        permissionView = null
        toggleCaptureButton = null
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
        val captureToggle = view.findViewById<Button>(R.id.overlay_capture_toggle)

        ballView = ball
        panelView = panel
        captureStatusView = view.findViewById(R.id.overlay_capture_status)
        statsView = view.findViewById(R.id.overlay_frame_stats)
        permissionView = view.findViewById(R.id.overlay_permission_status)
        toggleCaptureButton = captureToggle

        // 球与面板整体支持拖动；轻点球展开面板并隐藏球
        val dragListener = createDragListener(ball, panel)
        ball.setOnTouchListener(dragListener)
        panel.setOnTouchListener(dragListener)
        view.setOnTouchListener(dragListener)

        close.setOnClickListener {
            panel.visibility = View.GONE
            ball.visibility = View.VISIBLE
        }

        settings.setOnClickListener {
            val intent = Intent(context, SettingsActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }

        captureToggle.setOnClickListener {
            SkyChaserService.toggleCapture(context)
        }
    }

    private fun createDragListener(ball: View, panel: View): View.OnTouchListener {
        return object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false
            private var downTime = 0L

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                val lp = params ?: return false
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x
                        startY = lp.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        downTime = System.currentTimeMillis()
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - touchX
                        val dy = event.rawY - touchY
                        if (abs(dx) > 8f || abs(dy) > 8f) moved = true
                        lp.x = startX + dx.toInt()
                        lp.y = startY + dy.toInt()
                        rootView?.let { windowManager.updateViewLayout(it, lp) }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        val duration = System.currentTimeMillis() - downTime
                        if (!moved && duration < 250 && v == ball) {
                            ball.visibility = View.GONE
                            panel.visibility = View.VISIBLE
                        }
                        return true
                    }
                }
                return false
            }
        }
    }

    fun refreshPermissionState() {
        val snapshot = PermissionChecker.snapshot(context)
        val missing = snapshot.toItems().filter { it.required && !it.granted }
        permissionView?.text = if (missing.isEmpty()) {
            "权限就绪"
        } else {
            "缺少: " + missing.joinToString("、") { it.title }
        }
    }

    fun updateCaptureState(active: Boolean, text: String? = null) {
        captureStatusView?.text = text ?: if (active) "采集: 运行中" else "采集: 已关闭"
        captureStatusView?.setTextColor(
            context.getColor(if (active) R.color.status_success else R.color.text_secondary)
        )
        toggleCaptureButton?.text = if (active) "关闭采集" else "开启采集"
    }

    fun updateFrameStats(frameIndex: Long, width: Int, height: Int) {
        statsView?.text = "帧 #$frameIndex  ${width}x${height}"
    }

    fun submitResult(result: DetectionResult) {
        overlayView?.submit(result.objects, result.mainObject)
    }

    fun clearObjects() {
        overlayView?.submit(emptyList(), null)
    }
}