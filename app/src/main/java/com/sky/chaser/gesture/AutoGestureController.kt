package com.sky.chaser.gesture

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import com.sky.chaser.capture.DetectedObject
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.OverlaySettings

object AutoGestureController {

    private const val TAG = "AutoGesture"
    private const val COOLDOWN_MS = 750L

    private var lastTapMs = 0L

    fun reset() {
        lastTapMs = 0L
    }

    fun handle(context: Context, objects: List<DetectedObject>) {
        if (!OverlaySettings.autoGestureEnabled) return
        if (objects.isEmpty()) return
        if (!SkyAccessibilityService.isReady()) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastTapMs < COOLDOWN_MS) return

        val target = pickTarget(objects) ?: return
        val (w, h) = screenSize(context)
        val x = (target.centerX * w).coerceIn(0f, w - 1f)
        val y = (target.centerY * h).coerceIn(0f, h - 1f)

        if (SkyAccessibilityService.tap(x, y)) {
            lastTapMs = now
            AppLogger.i(TAG, "自动手势 ${target.name} (${x.toInt()}, ${y.toInt()})")
        }
    }

    private fun pickTarget(objects: List<DetectedObject>): DetectedObject? {
        var best: DetectedObject? = null
        for (o in objects) {
            if (!isSelected(o.classId)) continue
            if (best == null || o.confidence > best.confidence) {
                best = o
            }
        }
        return best
    }

    private fun isSelected(classId: Int): Boolean = when (classId) {
        1 -> OverlaySettings.autoGestureDye      // 染料蝴蝶
        2 -> OverlaySettings.autoGestureFlower   // 大花 / 普通花
        3 -> OverlaySettings.autoGestureCandle // 红蜡烛
        6 -> OverlaySettings.autoGestureWing     // 金人
        else -> false
    }

    private fun screenSize(context: Context): Pair<Float, Float> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width().toFloat() to b.height().toFloat()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels.toFloat() to dm.heightPixels.toFloat()
        }
    }
}
