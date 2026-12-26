package com.sky.chaser.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.sky.chaser.core.IconView
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.core.Theme
import com.sky.chaser.core.UiKit
import com.sky.chaser.service.SkyChaserService
import kotlin.math.abs
import kotlin.math.roundToInt

class FloatMenuView(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: LinearLayout? = null
    private var ball: View? = null
    private var mainPanel: LinearLayout? = null
    private var settingsPanel: LinearLayout? = null
    private var status: TextView? = null
    private var lp: WindowManager.LayoutParams? = null

    private val classNames = arrayOf("小黑", "染料花", "普通花", "红蜡烛", "光之子", "白蜡烛", "金人")

    fun attach() {
        if (root != null) return
        OverlaySettings.init(context)
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        val ballView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Theme.BG_ELEVATED)
                setStroke(UiKit.dp(context, 1f), Theme.ACCENT_ICE)
            }
            val size = UiKit.dp(context, 48f)
            layoutParams = LinearLayout.LayoutParams(size, size)
            addView(IconView(context, IconView.Kind.PAW), LinearLayout.LayoutParams(UiKit.dp(context, 26f), UiKit.dp(context, 26f)))
        }
        ball = ballView

        // 主面板：仅状态 + 设置 + 收起
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 12f), UiKit.dp(context, 12f), UiKit.dp(context, 12f), UiKit.dp(context, 12f))
            background = UiKit.roundedBg(Theme.BG_SURFACE, UiKit.dp(context, Theme.R12).toFloat(), Theme.SECONDARY_DEEP, UiKit.dp(context, 1f))
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 220f), LinearLayout.LayoutParams.WRAP_CONTENT)
            visibility = View.GONE
        }
        panel.addView(TextView(context).apply {
            text = "SkyChaser"
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        })
        status = TextView(context).apply {
            text = "已停止"
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, UiKit.dp(context, 4f), 0, 0)
        }
        panel.addView(status)

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiKit.dp(context, 8f)
            }
        }
        val settingsBtn = UiKit.secondaryButton(context, "设置").apply {
            setOnClickListener { showSettings(true) }
            layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(context, 36f), 1f)
        }
        val close = UiKit.secondaryButton(context, "收起").apply {
            setOnClickListener {
                panel.visibility = View.GONE
                ballView.visibility = View.VISIBLE
                showSettings(false)
            }
            layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(context, 36f), 1f).apply {
                marginStart = UiKit.dp(context, 8f)
            }
        }
        row.addView(settingsBtn)
        row.addView(close)
        panel.addView(row)
        mainPanel = panel

        // 设置面板：加 ScrollView，限制最大高度
        val dm = context.resources.displayMetrics
        val maxHeight = (dm.heightPixels * 0.65f).toInt()

        val settingsRoot = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 12f), UiKit.dp(context, 12f), UiKit.dp(context, 12f), UiKit.dp(context, 12f))
            background = UiKit.roundedBg(Theme.BG_SURFACE, UiKit.dp(context, Theme.R12).toFloat(), Theme.SECONDARY_DEEP, UiKit.dp(context, 1f))
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 270f), LinearLayout.LayoutParams.WRAP_CONTENT)
            visibility = View.GONE
        }

        val inner = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        buildSettingsContent(inner)

        val scroll = ScrollView(context).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(inner)
        }
        settingsRoot.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            height = maxHeight
        })

        // 底部返回按钮独立于滚动区
        val back = UiKit.primaryButton(context, "返回").apply {
            setOnClickListener { showSettings(false) }
        }
        settingsRoot.addView(back, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 36f)
        ).apply {
            topMargin = UiKit.dp(context, 8f)
        })
        settingsPanel = settingsRoot

        container.addView(ballView)
        container.addView(panel)
        container.addView(settingsRoot)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = UiKit.dp(context, 16f)
            y = UiKit.dp(context, 96f)
            alpha = 0.85f
        }
        lp = params
        root = container
        runCatching { wm.addView(container, params) }

        val drag = object : View.OnTouchListener {
            var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val p0 = lp ?: return false
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = p0.x; sy = p0.y; tx = e.rawX; ty = e.rawY; moved = false; return true }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - tx; val dy = e.rawY - ty
                        if (abs(dx) > UiKit.dp(context, 3f) || abs(dy) > UiKit.dp(context, 3f)) moved = true
                        p0.x = sx + dx.toInt(); p0.y = sy + dy.toInt()
                        root?.let { wm.updateViewLayout(it, p0) }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved && v == ballView) {
                            ballView.visibility = View.GONE
                            panel.visibility = View.VISIBLE
                            settingsRoot.visibility = View.GONE
                        }
                        return true
                    }
                }
                return false
            }
        }
        ballView.setOnTouchListener(drag)
        panel.setOnTouchListener(drag)
    }

    private fun buildSettingsContent(settings: LinearLayout) {
        settings.addView(TextView(context).apply {
            text = "悬浮窗设置"
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        })

        settings.addView(makeToggle("总开关（采集+绘制）", { OverlaySettings.drawMaster }, { v ->
            OverlaySettings.drawMaster = v
            if (!v) SkyChaserService.stopService(context)
        }))
        settings.addView(makeToggle("绘制边界框", { OverlaySettings.drawBox }, { OverlaySettings.drawBox = it }))
        settings.addView(makeToggle("绘制射线", { OverlaySettings.drawRay }, { OverlaySettings.drawRay = it }))
        settings.addView(makeToggle("显示名称", { OverlaySettings.drawName }, { OverlaySettings.drawName = it }))
        settings.addView(makeToggle("显示状态", { OverlaySettings.drawStatus }, { OverlaySettings.drawStatus = it }))
        settings.addView(makeToggle("显示ID", { OverlaySettings.drawId }, { OverlaySettings.drawId = it }))

        settings.addView(makeSeekBar(
            "采集帧率", 1f, 30f, OverlaySettings.captureFps.toFloat(),
            { OverlaySettings.captureFps = it.roundToInt() },
            { v -> "${v.roundToInt()} fps" }
        ))
        settings.addView(makeSeekBar(
            "采集缩放", 0.2f, 1.0f, OverlaySettings.captureScale,
            { OverlaySettings.captureScale = it },
            { v -> String.format("%.2f", v) }
        ))
        settings.addView(makeSeekBar(
            "置信度阈值", 0.05f, 0.9f, OverlaySettings.confidence,
            { OverlaySettings.confidence = it },
            { v -> String.format("%.2f", v) }
        ))
        settings.addView(makeSeekBar(
            "IOU 阈值", 0.1f, 0.9f, OverlaySettings.iou,
            { OverlaySettings.iou = it },
            { v -> String.format("%.2f", v) }
        ))
        settings.addView(makeSeekBar(
            "射线锚点高度", 0f, 0.5f, OverlaySettings.anchorYRatio,
            { OverlaySettings.anchorYRatio = it },
            { v -> String.format("%.2f", v) }
        ))
        settings.addView(makeSeekBar(
            "最大目标数", 1f, 30f, OverlaySettings.maxObjects.toFloat(),
            { OverlaySettings.maxObjects = it.roundToInt() },
            { v -> v.roundToInt().toString() }
        ))

        settings.addView(TextView(context).apply {
            text = "类别显示"
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, UiKit.dp(context, 8f), 0, UiKit.dp(context, 4f))
        })
        classNames.forEachIndexed { idx, name ->
            settings.addView(makeToggle(name, { OverlaySettings.classEnabled[idx] }, { OverlaySettings.classEnabled[idx] = it }))
        }
    }

    private fun makeToggle(title: String, getter: () -> Boolean, setter: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiKit.dp(context, 6f), 0, UiKit.dp(context, 6f))
        }
        val label = TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val state = TextView(context).apply {
            text = if (getter()) "开" else "关"
            setTextColor(if (getter()) Theme.SUCCESS else Theme.WARNING)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        row.addView(label)
        row.addView(state)
        row.setOnClickListener {
            val nv = !getter()
            setter(nv)
            OverlaySettings.save(context)
            state.text = if (nv) "开" else "关"
            state.setTextColor(if (nv) Theme.SUCCESS else Theme.WARNING)
        }
        return row
    }

    private fun makeSeekBar(
        title: String,
        min: Float,
        max: Float,
        current: Float,
        onChange: (Float) -> Unit,
        format: (Float) -> String
    ): LinearLayout {
        val wrapper = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val titleRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val label = TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueText = TextView(context).apply {
            text = format(current)
            setTextColor(Theme.ACCENT_ICE)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
        }
        titleRow.addView(label)
        titleRow.addView(valueText)
        wrapper.addView(titleRow)

        val steps = 100
        val range = (max - min).coerceAtLeast(0.0001f)
        val initialProgress: Int = (((current - min) / range) * steps).roundToInt().coerceIn(0, steps)

        val seek = SeekBar(context)
        seek.max = steps
        seek.progress = initialProgress
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, prog: Int, fromUser: Boolean) {
                val value: Float = min + range * (prog.toFloat() / steps.toFloat())
                valueText.text = format(value)
                onChange(value)
                OverlaySettings.save(context)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        wrapper.addView(seek)
        return wrapper
    }

    fun showSettings(show: Boolean) {
        if (show) {
            mainPanel?.visibility = View.GONE
            settingsPanel?.visibility = View.VISIBLE
        } else {
            settingsPanel?.visibility = View.GONE
            mainPanel?.visibility = View.VISIBLE
        }
    }

    fun updateCaptureState(active: Boolean, text: String? = null) {
        status?.text = text ?: if (active) "运行中" else "已停止"
        status?.setTextColor(if (active) Theme.SUCCESS else Theme.TEXT_SECONDARY)
    }

    fun detach() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        ball = null
        mainPanel = null
        settingsPanel = null
    }
}