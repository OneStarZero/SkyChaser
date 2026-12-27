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
    private const val PAGE_TAP_DELAY_MS = 260L
    private const val PAGE_SWIPE_DELAY_MS = 700L
    private const val MAX_PAGES = 12

    // 列表模式点击位置：每行点击 X 比例；如果实际点火按钮在右侧，可改成 0.82f
    private const val LIST_TAP_X_RATIO = 0.50f

    // 每页列表行纵向分布（从上到下）
    private val LIST_ROW_Y_RATIOS = floatArrayOf(
        0.22f, 0.31f, 0.40f, 0.49f, 0.58f, 0.67f, 0.76f
    )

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
        AppLogger.i(TAG, "开始列表模式星盘点火，最大页数=$MAX_PAGES")
        runPage(context.applicationContext)
        return true
    }

    fun stop() {
        if (!running) return
        running = false
        handler.removeCallbacksAndMessages(null)
        val cb = onFinished
        onFinished = null
        AppLogger.i(TAG, "停止列表模式星盘点火")
        cb?.invoke()
    }

    private fun runPage(context: Context) {
        if (!running) return
        if (page >= MAX_PAGES) {
            AppLogger.i(TAG, "已达到最大页数 $MAX_PAGES，停止")
            stop()
            return
        }

        val (w, h) = screenSize(context)
        val tapX = w * LIST_TAP_X_RATIO
        var rowIndex = 0

        fun nextTap() {
            if (!running) return
            if (rowIndex >= LIST_ROW_Y_RATIOS.size) {
                handler.postDelayed({
                    if (!running) return@postDelayed
                    // 列表模式向上滑动翻到下一页
                    SkyAccessibilityService.swipe(
                        w * 0.50f, h * 0.78f,
                        w * 0.50f, h * 0.22f,
                        300L
                    )
                    page++
                    handler.postDelayed({ runPage(context) }, PAGE_SWIPE_DELAY_MS)
                }, 260L)
                return
            }

            val y = h * LIST_ROW_Y_RATIOS[rowIndex]
            rowIndex++
            SkyAccessibilityService.tap(tapX, y)
            handler.postDelayed({ nextTap() }, PAGE_TAP_DELAY_MS)
        }

        nextTap()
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
