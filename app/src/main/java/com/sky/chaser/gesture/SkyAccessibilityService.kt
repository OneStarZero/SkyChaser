package com.sky.chaser.gesture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import com.sky.chaser.core.AppLogger

class SkyAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AppLogger.i(TAG, "无障碍服务已连接")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 仅用于手势派发，不读取界面节点
    }

    override fun onInterrupt() {
        AppLogger.w(TAG, "无障碍服务中断")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        AppLogger.i(TAG, "无障碍服务已断开")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun dispatchPath(path: Path, durationMs: Long): Boolean {
        val duration = durationMs.coerceIn(1L, 15000L)
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, duration))
            .build()
        return runCatching {
            dispatchGesture(gesture, null, null)
        }.onFailure {
            AppLogger.e(TAG, "dispatchGesture failed: ${it.message}")
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "SkyAccessibility"

        @Volatile
        private var instance: SkyAccessibilityService? = null

        fun isReady(): Boolean = instance != null

        fun tap(x: Float, y: Float, durationMs: Long = 36L): Boolean {
            val svc = instance ?: return false
            val path = Path().apply {
                moveTo(x, y)
                lineTo(x + 0.1f, y)
            }
            return svc.dispatchPath(path, durationMs)
        }

        fun longPress(x: Float, y: Float, durationMs: Long = 650L): Boolean {
            val svc = instance ?: return false
            val path = Path().apply {
                moveTo(x, y)
                lineTo(x + 0.1f, y)
            }
            return svc.dispatchPath(path, durationMs)
        }

        fun swipe(
            x1: Float, y1: Float,
            x2: Float, y2: Float,
            durationMs: Long = 260L
        ): Boolean {
            val svc = instance ?: return false
            val path = Path().apply {
                moveTo(x1, y1)
                lineTo(x2, y2)
            }
            return svc.dispatchPath(path, durationMs)
        }

        fun back(): Boolean {
            val svc = instance ?: return false
            return runCatching { svc.performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)
        }

        fun home(): Boolean {
            val svc = instance ?: return false
            return runCatching { svc.performGlobalAction(GLOBAL_ACTION_HOME) }.getOrDefault(false)
        }
    }
}
