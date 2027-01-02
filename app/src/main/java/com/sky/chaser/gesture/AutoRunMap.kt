package com.sky.chaser.gesture

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.OverlaySettings
import java.util.concurrent.atomic.AtomicBoolean

object AutoRunMap {

    private const val TAG = "AutoRunMap"
    private const val LOST_TIMEOUT_MS = 15_000L
    private const val HOME_DOUBLE_TAP_DELAY_MS = 450L
    private const val HOME_COOLDOWN_MS = 30_000L

    private val running = AtomicBoolean(false)
    private val handler = Handler(Looper.getMainLooper())
    private var lastTargetSeenMs = 0L
    private var lastHomeTapMs = 0L
    private var returningHome = false

    fun start(context: Context) {
        if (!running.compareAndSet(false, true)) return
        if (!SkyAccessibilityService.isReady()) {
            running.set(false)
            AppLogger.w(TAG, "无障碍未开启，无法自动跑图")
            return
        }
        AppLogger.i(TAG, "start")

        OverlaySettings.autoLight = true
        OverlaySettings.notifyChanged()
        OverlaySettings.saveAsync(context)

        lastTargetSeenMs = System.currentTimeMillis()
        lastHomeTapMs = 0L
        returningHome = false

        val steps = listOf(
            "进入地图" to 10,
            "自动点火收集" to 40,
            "处理染料/花" to 65,
            "前往下一区域" to 85,
            "完成" to 100
        )
        var index = 0

        val task = object : Runnable {
            override fun run() {
                if (!running.get()) return
                if (index >= steps.size) {
                    running.set(false)
                    OverlaySettings.setAutoRun(context, false, 100, "已完成")
                    return
                }
                val (label, progress) = steps[index]
                OverlaySettings.setAutoRun(context, true, progress, label)
                index++
                handler.postDelayed(this, 1500L)
            }
        }
        handler.post(task)
    }

    fun stop() {
        if (running.compareAndSet(true, false)) {
            handler.removeCallbacksAndMessages(null)
            returningHome = false
            AppLogger.i(TAG, "stop")
        }
    }

    fun isRunning(): Boolean = running.get()

    fun notifyTargetSeen() {
        lastTargetSeenMs = System.currentTimeMillis()
    }

    fun onFrame(context: Context, hasActionableTarget: Boolean) {
        if (!running.get()) return
        if (hasActionableTarget) {
            lastTargetSeenMs = System.currentTimeMillis()
            return
        }
        if (!SkyAccessibilityService.isReady()) return
        val now = System.currentTimeMillis()
        if (now - lastTargetSeenMs < LOST_TIMEOUT_MS) return
        if (now - lastHomeTapMs < HOME_COOLDOWN_MS) return
        if (returningHome) return

        returningHome = true
        lastHomeTapMs = now
        AppLogger.i(TAG, "长时间无目标，双击右上角回遇境")

        val dm = context.resources.displayMetrics
        val x = dm.widthPixels - 40f * dm.density
        val y = 40f * dm.density + statusBarHeight(context)

        SkyAccessibilityService.tap(x, y, 72L)
        handler.postDelayed({
            SkyAccessibilityService.tap(x, y, 72L)
            handler.postDelayed({
                returningHome = false
                lastTargetSeenMs = System.currentTimeMillis()
            }, 1500L)
        }, HOME_DOUBLE_TAP_DELAY_MS)
    }

    private fun statusBarHeight(context: Context): Float {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id).toFloat() else 0f
    }
}