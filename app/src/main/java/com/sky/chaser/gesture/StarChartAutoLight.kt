package com.sky.chaser.gesture

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import com.sky.chaser.core.AppLogger

object StarChartAutoLight {

    private const val TAG = "StarChart"
    private const val MAX_PAGES = 12

    // 全部星盘节奏放慢 10 倍
    private const val SLOW_FACTOR = 10L

    // 3 列 × 5 行矩阵
    private val GRID_ROW_Y_RATIOS = floatArrayOf(0.27f, 0.49f, 0.70f)
    private val GRID_COL_X_RATIOS = floatArrayOf(0.302f, 0.414f, 0.527f, 0.641f, 0.755f)

    // 右侧翻页箭头按钮
    private const val PAGE_NEXT_X_RATIO = 0.975f
    private const val PAGE_NEXT_Y_RATIO = 0.50f

    // 点击节奏：先收心火，再点火
    private const val TAP_DURATION_MS = 60L * SLOW_FACTOR
    private const val DOUBLE_TAP_INTERVAL_MS = 600L * SLOW_FACTOR
    private const val CELL_SETTLE_DELAY_MS = 450L * SLOW_FACTOR
    private const val PAGE_TURN_CLICK_DELAY_MS = 450L * SLOW_FACTOR
    private const val PAGE_TURN_DELAY_MS = 900L * SLOW_FACTOR

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var running = false
    private var page = 0
    private var onFinished: (() -> Unit)? = null

    fun isRunning(): Boolean = running

    fun start(context: Context, onFinished: () -> Unit = {}): Boolean {
        if (running) return false
        if (!SkyAccessibilityService.isReady()) return false

        this.onFinished = onFinished
        running = true
        page = 0
        val (w, h) = screenSize(context.applicationContext)
        AppLogger.i(
            TAG,
            "开始星盘点火 网格=${GRID_COL_X_RATIOS.size}x${GRID_ROW_Y_RATIOS.size} " +
                "screen=${w}x${h} maxPages=$MAX_PAGES slow=${SLOW_FACTOR}x"
        )
        runPage(w, h)
        return true
    }

    fun stop() {
        if (!running) return
        running = false
        handler.removeCallbacksAndMessages(null)
        val cb = onFinished
        onFinished = null
        AppLogger.i(TAG, "停止星盘点火")
        cb?.invoke()
    }

    private fun runPage(w: Int, h: Int) {
        if (!running) return
        if (page >= MAX_PAGES) {
            AppLogger.i(TAG, "已达到最大页数 $MAX_PAGES，停止")
            stop()
            return
        }

        AppLogger.i(TAG, "开始第 ${page + 1} 页")
        var row = 0
        var col = 0

        fun nextCell() {
            if (!running) return
            if (row >= GRID_ROW_Y_RATIOS.size) {
                turnPage(w, h)
                return
            }

            val x = w * GRID_COL_X_RATIOS[col]
            val y = h * GRID_ROW_Y_RATIOS[row]

            // 第一次点击：可能收心火或触发状态
            SkyAccessibilityService.tap(x, y, TAP_DURATION_MS)

            // 第二次点击：真正点火
            handler.postDelayed({
                if (!running) return@postDelayed
                SkyAccessibilityService.tap(x, y, TAP_DURATION_MS)
                handler.postDelayed({
                    if (!running) return@postDelayed
                    col++
                    if (col >= GRID_COL_X_RATIOS.size) {
                        col = 0
                        row++
                    }
                    nextCell()
                }, CELL_SETTLE_DELAY_MS)
            }, DOUBLE_TAP_INTERVAL_MS)
        }

        nextCell()
    }

    private fun turnPage(w: Int, h: Int) {
        if (!running) return
        handler.postDelayed({
            if (!running) return@postDelayed

            val x = w * PAGE_NEXT_X_RATIO
            val y = h * PAGE_NEXT_Y_RATIO
            SkyAccessibilityService.tap(x, y, TAP_DURATION_MS)

            page++
            handler.postDelayed({
                if (running) runPage(w, h)
            }, PAGE_TURN_DELAY_MS)
        }, PAGE_TURN_CLICK_DELAY_MS)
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
