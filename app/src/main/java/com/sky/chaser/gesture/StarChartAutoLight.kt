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

object StarChartAutoLight {

    private const val TAG = "StarChart"
    private const val MAX_PAGES = 12

    // 3 列 × 5 行，列优先
    private val GRID_COL_X_RATIOS = floatArrayOf(0.27f, 0.49f, 0.70f)
    private val GRID_ROW_Y_RATIOS = floatArrayOf(0.302f, 0.414f, 0.527f, 0.641f, 0.755f)

    // 右侧翻页按钮
    private const val PAGE_NEXT_X_RATIO = 0.975f
    private const val PAGE_NEXT_Y_RATIO = 0.50f

    // 手势节奏
    private const val TAP_DURATION_MS = 360L
    private const val OPEN_FRIEND_WAIT_MS = 7000L
    private const val FIRE_TAP_WAIT_MS = 2000L
    private const val EXIT_WAIT_MS = 1000L
    private const val PAGE_CLICK_DELAY_MS = 500L
    private const val PAGE_TURN_WAIT_MS = 900L
    private const val NO_CHILD_RETRY_MS = 1500L
    private const val CHILD_FRESH_MS = 5000L

    // 点火标志始终在人物框上方：
    // x 取人物框水平中心，y 从人物框顶部再往上偏移人物高度的 10%
    private const val FIRE_Y_OFFSET_RATIO = 0.10f

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var running = false

    private var page = 0
    private var col = 0
    private var row = 0
    private var screenW = 0
    private var screenH = 0
    private var onFinished: (() -> Unit)? = null

    @Volatile
    private var latestChild: DetectedObject? = null
    @Volatile
    private var latestChildAt = 0L

    fun isRunning(): Boolean = running

    fun start(context: Context, onFinished: () -> Unit = {}): Boolean {
        if (running) return false
        if (!SkyAccessibilityService.isReady()) return false

        val (w, h) = screenSize(context.applicationContext)
        screenW = w
        screenH = h
        this.onFinished = onFinished
        running = true
        page = 0
        col = 0
        row = 0
        latestChild = null
        latestChildAt = 0L

        AppLogger.i(TAG, "开始自动送火 screen=${w}x${h}")
        nextFriend()
        return true
    }

    fun stop() {
        if (!running) return
        running = false
        handler.removeCallbacksAndMessages(null)
        latestChild = null
        latestChildAt = 0L
        val cb = onFinished
        onFinished = null
        AppLogger.i(TAG, "停止自动送火")
        if (Looper.myLooper() == Looper.getMainLooper()) {
            cb?.invoke()
        } else {
            handler.post { cb?.invoke() }
        }
    }

    /** 由 SkyChaserService 在检测结果回调时调用 */
    fun onDetection(objects: List<DetectedObject>) {
        if (!running) return
        var best: DetectedObject? = null
        var bestScore = 0f
        for (i in objects.indices) {
            val o = objects[i]
            val cls = o.classId
            // 兼容 7 类模型的 sky_child/dark_child，以及 person 单类模型
            if (!ClassConfig.isChildClass(cls) && !ClassConfig.isPersonClass(cls)) continue
            val w = o.bbox.width()
            val h = o.bbox.height()
            val score = o.confidence * (w * h + 0.0001f)
            if (score > bestScore) {
                bestScore = score
                best = o
            }
        }
        if (best != null) {
            latestChild = best
            latestChildAt = SystemClock.elapsedRealtime()
        }
    }

    private fun nextFriend() {
        if (!running) return
        if (page >= MAX_PAGES) {
            AppLogger.i(TAG, "达到最大页数 $MAX_PAGES，停止")
            stop()
            return
        }

        // 列优先：一列 5 个，从上到下，再下一列
        if (col >= GRID_COL_X_RATIOS.size) {
            turnPage()
            return
        }
        if (row >= GRID_ROW_Y_RATIOS.size) {
            row = 0
            col++
            nextFriend()
            return
        }

        val x = screenW * GRID_COL_X_RATIOS[col]
        val y = screenH * GRID_ROW_Y_RATIOS[row]
        row++
        openFriend(x, y)
    }

    private fun openFriend(x: Float, y: Float) {
        if (!running) return
        latestChild = null
        latestChildAt = 0L
        SkyAccessibilityService.tap(x, y, TAP_DURATION_MS)
        handler.postDelayed({ onFriendOpened() }, OPEN_FRIEND_WAIT_MS)
    }

    private fun freshChild(): DetectedObject? {
        val child = latestChild ?: return null
        if (SystemClock.elapsedRealtime() - latestChildAt > CHILD_FRESH_MS) return null
        return child
    }

    private fun onFriendOpened() {
        if (!running) return

        val child = freshChild()
        if (child == null) {
            handler.postDelayed({
                if (!running) return@postDelayed
                val retry = freshChild()
                if (retry == null) {
                    AppLogger.i(TAG, "未检测到光之子，判断好友列表已到末尾，停止")
                    stop()
                } else {
                    sendFire(retry)
                }
            }, NO_CHILD_RETRY_MS)
            return
        }

        sendFire(child)
    }

    private fun sendFire(child: DetectedObject) {
        if (!running) return

        // 按钮在人物正上方：x = 人物框中心，y = 人物框顶部再往上人物高度的 10%
        val height = child.bbox.height()
        val fx = child.centerX.coerceIn(0.02f, 0.98f) * screenW
        val fy = (child.bbox.top - height * FIRE_Y_OFFSET_RATIO)
            .coerceIn(0.02f, 0.98f) * screenH

        AppLogger.i(
            TAG,
            "点击点火标志 (${fx.toInt()}, ${fy.toInt()}) " +
                "child=[${child.bbox.left},${child.bbox.top},${child.bbox.right},${child.bbox.bottom}]"
        )

        SkyAccessibilityService.tap(fx, fy, TAP_DURATION_MS)

        handler.postDelayed({
            if (!running) return@postDelayed
            SkyAccessibilityService.back()
            handler.postDelayed({
                if (running) nextFriend()
            }, EXIT_WAIT_MS)
        }, FIRE_TAP_WAIT_MS)
    }

    private fun turnPage() {
        if (!running) return
        handler.postDelayed({
            if (!running) return@postDelayed

            SkyAccessibilityService.tap(
                screenW * PAGE_NEXT_X_RATIO,
                screenH * PAGE_NEXT_Y_RATIO,
                TAP_DURATION_MS
            )
            page++
            col = 0
            row = 0
            handler.postDelayed({
                if (running) nextFriend()
            }, PAGE_TURN_WAIT_MS)
        }, PAGE_CLICK_DELAY_MS)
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
}
