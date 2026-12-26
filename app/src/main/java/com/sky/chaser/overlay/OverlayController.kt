package com.sky.chaser.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.WindowManager
import com.sky.chaser.capture.DetectionResult
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.permission.PermissionChecker

class OverlayController(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: OverlayView? = null
    private var menu: FloatMenuView? = null

    private val settingsListener: () -> Unit = {
        overlayView?.refresh()
    }

    fun attach() {
        if (!PermissionChecker.canDrawOverlays(context)) return

        if (overlayView == null) {
            val ov = OverlayView(context)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            overlayView = ov
            runCatching { wm.addView(ov, lp) }
        }

        if (menu == null) {
            menu = FloatMenuView(context).also { it.attach() }
        }

        OverlaySettings.removeListener(settingsListener)
        OverlaySettings.addListener(settingsListener)
    }

    fun detach() {
        OverlaySettings.removeListener(settingsListener)
        menu?.detach()
        menu = null
        overlayView?.let { runCatching { wm.removeView(it) } }
        overlayView = null
    }

    fun submitResult(result: DetectionResult) {
        if (!OverlaySettings.drawMaster) return
        val filtered = result.objects.filter {
            it.classId in OverlaySettings.classEnabled.indices && OverlaySettings.classEnabled[it.classId]
        }
        val mainFiltered = result.mainObject?.takeIf {
            it.classId in OverlaySettings.classEnabled.indices && OverlaySettings.classEnabled[it.classId]
        }
        overlayView?.submit(filtered, mainFiltered)
    }

    fun clearObjects() {
        overlayView?.submit(emptyList(), null)
    }

    fun updateCaptureState(active: Boolean, text: String? = null) {
        menu?.updateCaptureState(active, text)
    }
}