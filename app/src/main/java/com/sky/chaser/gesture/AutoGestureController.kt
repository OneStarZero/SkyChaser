package com.sky.chaser.gesture

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import com.sky.chaser.capture.ClassConfig
import com.sky.chaser.capture.DetectedObject
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.OverlaySettings

object AutoGestureController {

    private const val TAG = "AutoGesture"

    // 全部手势节奏放慢 10 倍；要恢复/微调只改这里
    private const val SLOW_FACTOR = 10L

    private const val TAP_COOLDOWN_MS = 1000L * SLOW_FACTOR
    private const val SAME_TARGET_RADIUS = 120f
    private const val SAME_TARGET_COOLDOWN_MS = 2500L * SLOW_FACTOR

    private const val LOST_TIMEOUT_MS = 15000L * SLOW_FACTOR
    private const val LOST_RETURN_COOLDOWN_MS = 30000L * SLOW_FACTOR

    private val mainHandler = Handler(Looper.getMainLooper())

    private var lastTapMs = 0L
    private var lastTapX = -1f
    private var lastTapY = -1f

    private var lastTargetSeenMs = -1L
    private var lastLostReturnMs = 0L
    private var returningHome = false

    private var cachedOrientation = -1
    private var cachedScreenW = 0
    private var cachedScreenH = 0
    private var cachedStatusBar = 0
    private var cachedNavBar = 0

    fun reset() {
        mainHandler.removeCallbacksAndMessages(null)
        lastTapMs = 0L
        lastTapX = -1f
        lastTapY = -1f
        lastTargetSeenMs = -1L
        lastLostReturnMs = 0L
        returningHome = false
        cachedOrientation = -1
    }

    fun handle(context: Context, objects: List<DetectedObject>) {
        if (!OverlaySettings.autoGestureEnabled) return
        if (!SkyAccessibilityService.isReady()) return
        if (StarChartAutoLight.isRunning()) return

        ensureMetrics(context)
        val now = SystemClock.elapsedRealtime()
        val screenW = cachedScreenW
        val screenH = cachedScreenH
        val margin = dp(context, 16f)
        val safeLeft = margin.toFloat()
        val safeRight = (screenW - margin).coerceAtLeast(margin).toFloat()
        val statusBar = cachedStatusBar
        val navBar = cachedNavBar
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
        val cls = o.classId
        return when {
            ClassConfig.isDyeClass(cls) -> OverlaySettings.autoGestureDye
            ClassConfig.isFlowerClass(cls) -> OverlaySettings.autoGestureFlower
            ClassConfig.isCandleClass(cls) -> OverlaySettings.autoGestureCandle &&
                o.status != "已点燃" &&
                o.status != "已收集"
            ClassConfig.isWingClass(cls) -> OverlaySettings.autoGestureWing && !OverlaySettings.winglessAccount
            else -> false
        }
    }

    private fun priorityOf(o: DetectedObject): Int {
        val cls = o.classId
        return when {
            ClassConfig.isWingClass(cls) -> 100
            ClassConfig.isCandleClass(cls) -> 80
            ClassConfig.isDyeClass(cls) -> 60
            ClassConfig.isFlowerClass(cls) -> 50
            else -> 0
        }
    }

    private fun actionName(o: DetectedObject): String {
        val cls = o.classId
        return when {
            ClassConfig.isCandleClass(cls) -> "自动点火"
            ClassConfig.isWingClass(cls) -> "自动拾取金人"
            ClassConfig.isDyeClass(cls) -> "自动拾取染料蝴蝶"
            ClassConfig.isFlowerClass(cls) -> "自动拾取大花"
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
            mainHandler.postDelayed({ returningHome = false }, 1500L * SLOW_FACTOR)
        }, 450L * SLOW_FACTOR)
    }

    private fun ensureMetrics(context: Context) {
        val orientation = context.resources.configuration.orientation
        if (orientation == cachedOrientation && cachedScreenW > 0 && cachedScreenH > 0) return

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            cachedScreenW = b.width()
            cachedScreenH = b.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            cachedScreenW = dm.widthPixels
            cachedScreenH = dm.heightPixels
        }
        cachedStatusBar = statusBarHeight(context)
        cachedNavBar = navBarHeight(context)
        cachedOrientation = orientation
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
