package com.sky.chaser.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.WindowManager
import com.sky.chaser.capture.DetectionResult
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.gesture.AutoRunMap
import com.sky.chaser.gesture.StarChartAutoLight
import com.sky.chaser.permission.PermissionChecker

class OverlayController(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: OverlayView? = null
    private var menu: FloatMenuView? = null

    private val settingsListener: () -> Unit = {
        overlayView?.refresh()
    }

    fun attach() {
        if (!PermissionChecker.canDrawOverlays(context)) {
            AppLogger.w("OverlayController", "attach 被跳过：无悬浮窗权限")
            return
        }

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
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT
            )
            val added = runCatching { wm.addView(ov, lp) }.isSuccess
            if (added) {
                overlayView = ov
            } else {
                AppLogger.e("OverlayController", "addView 识别层失败")
            }
        }

        if (menu == null) {
            val m = FloatMenuView(context)
            m.onStopAutoFire = { StarChartAutoLight.stop() }
            m.onStopAutoRun = { AutoRunMap.stop() }
            runCatching { m.attach() }.onFailure {
                AppLogger.e("OverlayController", "attach 悬浮菜单失败: ${it.message}")
            }
            menu = m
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
        overlayView?.submit(result.objects, result.mainObject)
    }

    fun clearObjects() {
        overlayView?.submit(emptyList(), null)
    }

    fun updateCaptureState(active: Boolean, text: String? = null) {
        menu?.updateCaptureState(active, text)
    }

    fun updateAutoRun(running: Boolean, progress: Int, status: String) {
        menu?.updateAutoRun(running, progress, status)
    }

    fun setUiHidden(hidden: Boolean) {
        if (hidden) {
            menu?.enterAutoFireMode()
        } else {
            menu?.exitAutoFireMode()
        }
    }
}