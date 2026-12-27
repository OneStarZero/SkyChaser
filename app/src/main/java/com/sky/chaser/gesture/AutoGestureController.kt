package com.sky.chaser.gesture

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import com.sky.chaser.capture.DetectedObject
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.OverlaySettings

object AutoGestureController {

    private const val TAG = "AutoGesture"
    private const val TAP_COOLDOWN_MS = 1000L
    private const val SAME_TARGET_RADIUS = 120f
    private const val SAME_TARGET_COOLDOWN_MS = 2500L

    private const val LOST_TIMEOUT_MS = 15000L
    private const val LOST_RETURN_COOLDOWN_MS = 30000L

    private val mainHandler = Handler(Looper.getMainLooper())

    private var lastTapMs = 0L
    private var lastTapX = -1f
    private var lastTapY = -1f

    private var lastTargetSeenMs = -1L
    private var lastLostReturnMs = 0L
    private var returningHome = false

    fun reset() {
        lastTapMs = 0L
        lastTapX = -1f
        lastTapY = -1f
        lastTargetSeenMs = -1L
        lastLostReturnMs = 0L
        returningHome = false
    }

    fun handle(context: Context, objects: List<DetectedObject>) {
        if (!OverlaySettings.autoGestureEnabled) return
        if (!SkyAccessibilityService.isReady()) return
        if (StarChartAutoLight.isRunning()) return

        val now = SystemClock.elapsedRealtime()
        val (screenW, screenH) = screenSize(context)
        val margin = dp(context, 16f)
        val safeLeft = margin.toFloat()
        val safeRight = (screenW - margin).coerceAtLeast(margin).toFloat()
        val statusBar = statusBarHeight(context)
        val navBar = navBarHeight(context)
        val safeTop = (statusBar + margin).toFloat()
        val safeBottom = (screenH - navBar - margin).coerceAtLeast(statusBar + margin).toFloat()

        val target = pickTarget(
            objects,
            screenW.toFloat(),
            screenH.toFloat(),
            safeLeft,
            safeRight,
            safeTop,
            safeBottom
        )

        if (target == null) {
            if (lastTargetSeenMs < 0L) lastTargetSeenMs = now
            if (now - lastTargetSeenMs >= LOST_TIMEOUT_MS &&
                now - lastLostReturnMs >= LOST_RETURN_COOLDOWN_MS
            ) {
                lastLostReturnMs = now
                AppLogger.i(TAG, "连续 ${LOST_TIMEOUT_MS / 1000}s 无目标，尝试右上角双击回遇境")
                tapTopRightTwice(context, screenW, screenH, statusBar)
            }
            return
        }

        lastTargetSeenMs = now

        if (returningHome) return
        if (now - lastTapMs < TAP_COOLDOWN_MS) return

        val x = (target.centerX * screenW).coerceIn(safeLeft, safeRight)
        val y = (target.centerY * screenH).coerceIn(safeTop, safeBottom)

        val dx = x - lastTapX
        val dy = y - lastTapY
        if (lastTapX >= 0f &&
            dx * dx + dy * dy < SAME_TARGET_RADIUS * SAME_TARGET_RADIUS &&
            now - lastTapMs < SAME_TARGET_COOLDOWN_MS
        ) {
            return
        }

        if (SkyAccessibilityService.tap(x, y)) {
            lastTapMs = now
            lastTapX = x
            lastTapY = y
            AppLogger.i(
                TAG,
                "${actionName(target)} ${target.name} conf=${"%.2f".format(target.confidence)} (${x.toInt()}, ${y.toInt()})"
            )
        }
    }

    private fun pickTarget(
        objects: List<DetectedObject>,
        screenW: Float,
        screenH: Float,
        safeLeft: Float,
        safeRight: Float,
        safeTop: Float,
        safeBottom: Float
    ): DetectedObject? {
        var best: DetectedObject? = null
        var bestPriority = -1

        for (o in objects) {
            if (!isActionable(o)) continue

            val cx = o.centerX * screenW
            val cy = o.centerY * screenH
            if (cx < safeLeft || cx > safeRight || cy < safeTop || cy > safeBottom) continue

            val p = priorityOf(o)
            if (p > bestPriority || (p == bestPriority && best != null && o.confidence > best.confidence)) {
                best = o
                bestPriority = p
            }
        }
        return best
    }

    private fun isActionable(o: DetectedObject): Boolean {
        return when (o.classId) {
            1 -> OverlaySettings.autoGestureDye
            2 -> OverlaySettings.autoGestureFlower
            3, 5 -> OverlaySettings.autoGestureCandle &&
                o.status != "已点燃" &&
                o.status != "已收集"
            6 -> OverlaySettings.autoGestureWing && !OverlaySettings.winglessAccount
            else -> false
        }
    }

    private fun priorityOf(o: DetectedObject): Int {
        return when (o.classId) {
            6 -> 100
            3, 5 -> 80
            1 -> 60
            2 -> 50
            else -> 0
        }
    }

    private fun actionName(o: DetectedObject): String {
        return when (o.classId) {
            3, 5 -> "自动点火"
            6 -> "自动拾取金人"
            1 -> "自动拾取染料蝴蝶"
            2 -> "自动拾取大花"
            else -> "自动点击"
        }
    }

    private fun tapTopRightTwice(context: Context, screenW: Int, screenH: Int, statusBar: Int) {
        if (returningHome) return
        returningHome = true

        val x = (screenW - dp(context, 40f)).toFloat()
        val y = (statusBar + dp(context, 40f)).toFloat()

        SkyAccessibilityService.tap(x, y)
        mainHandler.postDelayed({
            SkyAccessibilityService.tap(x, y)
            mainHandler.postDelayed({ returningHome = false }, 1500L)
        }, 450L)
    }

    private fun screenSize(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun statusBarHeight(context: Context): Int = dimen(context, "status_bar_height")

    private fun navBarHeight(context: Context): Int = maxOf(
        dimen(context, "navigation_bar_height"),
        dimen(context, "navigation_bar_height_landscape")
    )

    private fun dimen(context: Context, name: String): Int {
        val id = context.resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else 0
    }

    private fun dp(context: Context, v: Float): Int =
        (v * context.resources.displayMetrics.density + 0.5f).toInt()
}
