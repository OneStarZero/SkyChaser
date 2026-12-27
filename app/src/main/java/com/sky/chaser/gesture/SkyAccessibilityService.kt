package com.sky.chaser.gesture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import com.sky.chaser.core.AppLogger

class SkyAccessibilityService : AccessibilityService() {

    private val pathLock = Any()
    private val scratchPath = Path()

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

    private fun dispatchLine(
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        durationMs: Long
    ): Boolean {
        val duration = durationMs.coerceIn(1L, 60000L)
        return synchronized(pathLock) {
            val path = scratchPath
            path.reset()
            path.moveTo(x1, y1)
            path.lineTo(x2, y2)
            dispatchPath(path, duration)
        }
    }

    private fun dispatchPath(path: Path, durationMs: Long): Boolean {
        return runCatching {
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs))
                .build()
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

        // 原来 36ms，放慢 10 倍
        fun tap(x: Float, y: Float, durationMs: Long = 72L): Boolean {
            val svc = instance ?: return false
            return svc.dispatchLine(x, y, x + 0.1f, y, durationMs)
        }

        // 原来 650ms，放慢 10 倍
        fun longPress(x: Float, y: Float, durationMs: Long = 1300L): Boolean {
            val svc = instance ?: return false
            return svc.dispatchLine(x, y, x + 0.1f, y, durationMs)
        }

        // 原来 260ms，放慢 10 倍
        fun swipe(
            x1: Float, y1: Float,
            x2: Float, y2: Float,
            durationMs: Long = 520L
        ): Boolean {
            val svc = instance ?: return false
            return svc.dispatchLine(x1, y1, x2, y2, durationMs)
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
