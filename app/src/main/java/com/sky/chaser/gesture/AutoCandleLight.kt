package com.sky.chaser.gesture

import android.os.Handler
import android.os.Looper
import com.sky.chaser.core.AppLogger
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 自动点火：点蜡烛、烧大花、烧染料。
 * 与 StarChartAutoLight（星盘送心火）无关。
 */
object AutoCandleLight {

    private val running = AtomicBoolean(false)
    private val handler = Handler(Looper.getMainLooper())
    private var lastClickMs = 0L

    fun trigger(x: Float, y: Float, minIntervalMs: Long = 500L) {
        val now = System.currentTimeMillis()
        if (now - lastClickMs < minIntervalMs) return
        lastClickMs = now

        if (!SkyAccessibilityService.isReady()) {
            AppLogger.w("AutoCandleLight", "无障碍未开启，跳过自动点火")
            return
        }
        SkyAccessibilityService.tap(x, y, 72L)
    }

    fun stop() {
        if (running.compareAndSet(true, false)) {
            handler.removeCallbacksAndMessages(null)
        }
    }

    fun isRunning(): Boolean = running.get()
}