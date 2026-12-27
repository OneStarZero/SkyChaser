package com.sky.chaser.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.sky.chaser.capture.ClassConfig
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.Engine
import com.sky.chaser.core.IconView
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.core.Theme
import com.sky.chaser.core.UiKit
import com.sky.chaser.gesture.SkyAccessibilityService
import com.sky.chaser.gesture.StarChartAutoLight
import com.sky.chaser.service.SkyChaserService
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

class FloatMenuView(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: FrameLayout? = null
    private var ball: View? = null
    private var mainPanel: LinearLayout? = null
    private var settingsPanel: FrameLayout? = null
    private var settingsScroll: ScrollView? = null
    private var settingsInner: LinearLayout? = null
    private var status: TextView? = null
    private var captureBtn: TextView? = null
    private var starBtn: TextView? = null
    private var stopAutoBtn: TextView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var keepScreenOn = false

    private var classNames: Array<String> = emptyArray()
    private var baseX = 16
    private var baseY = 96

    private val dragThreshold = UiKit.dp(context, 4f)

    fun attach() {
        if (root != null) return
        AppLogger.init(context)
        OverlaySettings.init(context)
        ClassConfig.load(context)
        classNames = ClassConfig.getDisplayNames()
        AppLogger.i("FloatMenuView", "attach 悬浮窗, classes=${classNames.contentToString()}")

        val dm = context.resources.displayMetrics
        baseX = UiKit.dp(context, 14f)
        baseY = UiKit.dp(context, 86f)

        val panelWidth = min((dm.widthPixels * 0.62f).toInt(), UiKit.dp(context, 228f))
        val settingsWidth = min((dm.widthPixels * 0.80f).toInt(), UiKit.dp(context, 300f))
        val maxScrollHeight = min((dm.heightPixels * 0.56f).toInt(), UiKit.dp(context, 380f))

        val container = FrameLayout(context).apply {
            setBackgroundColor(0x00000000)
        }

        val ballSize = UiKit.dp(context, 52f)
        val ballView = IconView(context, IconView.Kind.FURRY_BITMAP, Theme.ACCENT_ICE).apply {
            layoutParams = FrameLayout.LayoutParams(ballSize, ballSize)
        }
        ball = ballView

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 12f), UiKit.dp(context, 9f), UiKit.dp(context, 12f), UiKit.dp(context, 11f))
            background = UiKit.gradientBg(
                Theme.BG_ELEVATED,
                Theme.BG_SURFACE,
                UiKit.dp(context, Theme.R16).toFloat(),
                UiKit.withAlpha(Theme.ACCENT_ICE, 0.22f),
                UiKit.dp(context, 1f)
            )
            layoutParams = FrameLayout.LayoutParams(panelWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
            visibility = View.GONE
        }

        val mainHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mainTitle = TextView(context).apply {
            text = "SkyChaser"
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeMain = TextView(context).apply {
            text = "×"
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 28f), UiKit.dp(context, 28f))
            setOnClickListener {
                UiKit.animateOutAndHide(panel, context, 150L) {
                    settingsPanel?.visibility = View.GONE
                    ballView.visibility = View.VISIBLE
                    UiKit.animateIn(ballView, context, 180L)
                }
            }
        }
        mainHeader.addView(mainTitle)
        mainHeader.addView(UiKit.pill(context, "60FPS", Theme.SUCCESS), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            marginEnd = UiKit.dp(context, 4f)
        })
        mainHeader.addView(closeMain)
        panel.addView(mainHeader)

        status = TextView(context).apply {
            text = if (OverlaySettings.drawMaster) "采集: 待启动" else "采集: 已关闭"
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(UiKit.dp(context, 8f), UiKit.dp(context, 4f), UiKit.dp(context, 8f), UiKit.dp(context, 4f))
            background = UiKit.roundedBg(
                UiKit.withAlpha(Theme.TEXT_MUTED, 0.14f),
                UiKit.dp(context, Theme.R999).toFloat(),
                UiKit.withAlpha(Theme.TEXT_MUTED, 0.28f),
                UiKit.dp(context, 1f)
            )
        }
        panel.addView(status, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = UiKit.dp(context, 4f)
        })

        panel.addView(UiKit.buildToggleRow(
            context = context,
            title = "手势注入",
            compact = true,
            getter = { OverlaySettings.autoGestureEnabled },
            onChanged = { enabled ->
                if (enabled) {
                    OverlaySettings.autoGestureEnabled = true
                    OverlaySettings.notifyChanged()
                    OverlaySettings.saveAsync(context)
                    askWingless()
                } else {
                    OverlaySettings.autoGestureEnabled = false
                    OverlaySettings.notifyChanged()
                    OverlaySettings.saveAsync(context)
                }
                AppLogger.i("FloatMenuView", "手势注入 -> $enabled")
            }
        ))

        captureBtn = UiKit.primaryButton(context, if (OverlaySettings.drawMaster) "关闭采集" else "开启采集").apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setOnClickListener {
                val next = !OverlaySettings.drawMaster
                OverlaySettings.drawMaster = next
                if (next) SkyChaserService.enableCapture(context) else SkyChaserService.disableCapture(context)
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
                AppLogger.i("FloatMenuView", "采集按钮 -> $next")
                updateCaptureState(next, null)
            }
        }
        panel.addView(captureBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 35f)
        ).apply {
            topMargin = UiKit.dp(context, 7f)
        })

        starBtn = UiKit.secondaryButton(context, "自动送火").apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setOnClickListener { toggleStarChart() }
        }
        panel.addView(starBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 34f)
        ).apply {
            topMargin = UiKit.dp(context, 6f)
        })

        val openSettingsBtn = TextView(context).apply {
            text = "悬浮窗设置  ›"
            setTextColor(Theme.ACCENT_ICE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = UiKit.gradientBg(
                Theme.BG_ELEVATED,
                Theme.BG_SURFACE,
                UiKit.dp(context, Theme.R12).toFloat(),
                UiKit.withAlpha(Theme.ACCENT_ICE, 0.28f),
                UiKit.dp(context, 1f)
            )
            setPadding(0, UiKit.dp(context, 6f), 0, UiKit.dp(context, 6f))
            setOnClickListener { showSettings(true) }
            UiKit.pressScale(this)
        }
        panel.addView(openSettingsBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 32f)
        ).apply {
            topMargin = UiKit.dp(context, 6f)
        })
        mainPanel = panel

        val settingsRoot = FrameLayout(context).apply {
            background = UiKit.gradientBg(
                Theme.BG_ELEVATED,
                Theme.BG_SURFACE,
                UiKit.dp(context, Theme.R16).toFloat(),
                UiKit.withAlpha(Theme.ACCENT_ICE, 0.22f),
                UiKit.dp(context, 1f)
            )
            layoutParams = FrameLayout.LayoutParams(settingsWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
            visibility = View.GONE
        }

        val settingsCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 12f), UiKit.dp(context, 9f), UiKit.dp(context, 12f), UiKit.dp(context, 9f))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val settingsHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val backBtn = TextView(context).apply {
            text = "‹ 主面板"
            setTextColor(Theme.ACCENT_ICE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, UiKit.dp(context, 4f), UiKit.dp(context, 6f), UiKit.dp(context, 4f))
            setOnClickListener { showSettings(false) }
            UiKit.pressScale(this)
        }
        val sTitle = TextView(context).apply {
            text = "设置"
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeSettings = TextView(context).apply {
            text = "×"
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 28f), UiKit.dp(context, 28f))
            setOnClickListener {
                UiKit.animateOutAndHide(settingsRoot, context, 150L) {
                    panel.visibility = View.GONE
                    ballView.visibility = View.VISIBLE
                    UiKit.animateIn(ballView, context, 180L)
                }
            }
        }
        settingsHeader.addView(backBtn)
        settingsHeader.addView(sTitle)
        settingsHeader.addView(closeSettings)
        settingsCol.addView(settingsHeader)

        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 2f), UiKit.dp(context, 4f), UiKit.dp(context, 2f), UiKit.dp(context, 4f))
        }
        buildSettingsContent(inner)
        settingsInner = inner

        val scroll = ScrollView(context).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = true
            scrollBarStyle = View.SCROLLBARS_INSIDE_INSET
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(inner)
        }
        settingsScroll = scroll
        settingsCol.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            maxScrollHeight
        ))

        settingsRoot.addView(settingsCol)
        settingsPanel = settingsRoot

        val stopAuto = TextView(context).apply {
            text = "停止自动送火"
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            background = UiKit.gradientBg(
                Theme.ERROR,
                Theme.ERROR,
                UiKit.dp(context, Theme.R999).toFloat(),
                UiKit.withAlpha(Theme.ERROR, 0.9f),
                UiKit.dp(context, 1f)
            )
            setPadding(
                UiKit.dp(context, 16f), UiKit.dp(context, 10f),
                UiKit.dp(context, 16f), UiKit.dp(context, 10f)
            )
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            visibility = View.GONE
            setOnClickListener { StarChartAutoLight.stop() }
            UiKit.pressScale(this)
        }
        stopAutoBtn = stopAuto

        container.addView(ballView)
        container.addView(panel)
        container.addView(settingsRoot)
        container.addView(stopAuto)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = baseX
            y = baseY
            alpha = OverlaySettings.panelAlpha.coerceIn(0.75f, 1.0f)
            if (keepScreenOn) flags = flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        }
        lp = params
        root = container
        runCatching { wm.addView(container, params) }

        attachHeaderDrag(ballView, params)
        attachHeaderDrag(mainHeader, params)
        attachHeaderDrag(settingsHeader, params)
        attachHeaderDrag(stopAuto, params)

        ballView.setOnClickListener {
            UiKit.animateOutAndHide(ballView, context, 120L) {
                panel.visibility = View.VISIBLE
                settingsRoot.visibility = View.GONE
                UiKit.animateIn(panel, context, 180L)
                constrainWindow(panel)
            }
        }

        updateCaptureState(OverlaySettings.drawMaster, null)
        updateStarButton()
    }

    fun setKeepScreenOn(on: Boolean) {
        if (keepScreenOn == on) return
        keepScreenOn = on
        val p = lp ?: return
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        p.flags = if (on) p.flags or flag else p.flags and flag.inv()
        root?.let { runCatching { wm.updateViewLayout(it, p) } }
    }

    fun enterAutoFireMode() {
        if (stopAutoBtn?.visibility == View.VISIBLE) return
        ball?.visibility = View.GONE
        mainPanel?.visibility = View.GONE
        settingsPanel?.visibility = View.GONE
        stopAutoBtn?.let {
            it.visibility = View.VISIBLE
            UiKit.animateIn(it, context, 180L)
        }
        val p = lp
        if (p != null) {
            p.x = baseX
            p.y = baseY
            root?.let { runCatching { wm.updateViewLayout(it, p) } }
        }
        root?.visibility = View.VISIBLE
    }

    fun exitAutoFireMode() {
        if (stopAutoBtn?.visibility != View.VISIBLE) {
            root?.visibility = View.VISIBLE
            return
        }
        stopAutoBtn?.visibility = View.GONE
        root?.visibility = View.VISIBLE
        ball?.visibility = View.VISIBLE
        mainPanel?.visibility = View.GONE
        settingsPanel?.visibility = View.GONE
        ball?.let { UiKit.animateIn(it, context, 180L) }
        rebuildSettingsContent()
        updateStarButton()
    }

    private fun toggleStarChart() {
        if (StarChartAutoLight.isRunning()) {
            StarChartAutoLight.stop()
            updateStarButton()
            return
        }
        if (!SkyAccessibilityService.isReady()) {
            UiKit.showMessageDialog(context, "无法执行", "请先到系统设置中开启 SkyChaser 无障碍服务。")
            return
        }
        if (!SkyChaserService.isCaptureActive()) {
            UiKit.showMessageDialog(context, "无法开始", "请先开启采集，自动送火需要识别光之子位置。")
            return
        }

        UiKit.showConfirmDialog(
            context,
            "自动送火",
            "请先打开好友列表并切到第一页。\n" +
                "程序会按 3 列 × 5 行自动点开好友，等待 7 秒后根据光之子位置点击点火标志，再等 2 秒退出并处理下一个。\n" +
                "运行期间会自动隐藏悬浮窗，只留下停止按钮。",
            "开始"
        ) {
            val ok = StarChartAutoLight.start(context) {
                onStarChartFinished()
            }
            if (!ok) {
                UiKit.showMessageDialog(context, "无法开始", "无障碍服务未开启或正在运行。")
            } else {
                enterAutoFireMode()
                SkyChaserService.setAutoFireUiHidden(context, true)
                updateStarButton()
                AppLogger.i("FloatMenuView", "自动送火已开启，悬浮窗已隐藏")
            }
        }
    }

    private fun onStarChartFinished() {
        exitAutoFireMode()
        SkyChaserService.setAutoFireUiHidden(context, false)
    }

    private fun updateStarButton() {
        starBtn?.text = if (StarChartAutoLight.isRunning()) "停止自动送火" else "自动送火"
    }

    private fun askWingless() {
        UiKit.showOptionDialog(
            context,
            "高危提示：请确认账号类型",
            listOf(
                "当前账号是无翼账号\n关闭全部金人拾取功能",
                "当前账号不是无翼账号\n允许拾取金人"
            )
        ) { which ->
            if (which == 0) {
                OverlaySettings.winglessAccount = true
                OverlaySettings.autoGestureWing = false
            } else {
                OverlaySettings.winglessAccount = false
            }
            OverlaySettings.notifyChanged()
            OverlaySettings.saveAsync(context)
            AppLogger.i("FloatMenuView", "无翼账号确认 -> ${OverlaySettings.winglessAccount}")
            rebuildSettingsContent()
        }
    }

    private fun rebuildSettingsContent() {
        val inner = settingsInner ?: return
        inner.removeAllViews()
        buildSettingsContent(inner)
        measureSettingsScroll()
    }

    private fun attachHeaderDrag(view: View, params: WindowManager.LayoutParams) {
        view.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var downX = 0f
            private var downY = 0f
            private var moved = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        downX = e.rawX
                        downY = e.rawY
                        moved = false
                        return true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (abs(dx) > dragThreshold || abs(dy) > dragThreshold) {
                            moved = true
                        }
                        if (moved) {
                            val dm = context.resources.displayMetrics
                            val winW = root?.width?.takeIf { it > 0 } ?: UiKit.dp(context, 200f)
                            val winH = root?.height?.takeIf { it > 0 } ?: UiKit.dp(context, 100f)
                            params.x = (startX + dx.toInt()).coerceIn(0, (dm.widthPixels - winW).coerceAtLeast(0))
                            params.y = (startY + dy.toInt()).coerceIn(0, (dm.heightPixels - winH).coerceAtLeast(0))
                            root?.let { wm.updateViewLayout(it, params) }
                        }
                        return true
                    }

                    MotionEvent.ACTION_UP -> {
                        if (!moved) v.performClick()
                        return true
                    }
                }
                return false
            }
        })
    }

    private fun constrainWindow(panelToShow: View?) {
        val p = lp ?: return
        val dm = context.resources.displayMetrics
        val w = panelToShow?.width?.takeIf { it > 0 } ?: root?.width ?: UiKit.dp(context, 200f)
        val h = panelToShow?.height?.takeIf { it > 0 } ?: root?.height ?: UiKit.dp(context, 120f)
        val maxX = (dm.widthPixels - w).coerceAtLeast(0)
        val maxY = (dm.heightPixels - h).coerceAtLeast(0)
        p.x = p.x.coerceIn(0, maxX)
        p.y = p.y.coerceIn(0, maxY)
        root?.let { wm.updateViewLayout(it, p) }
    }

    private fun measureSettingsScroll() {
        val scroll = settingsScroll ?: return
        val inner = settingsInner ?: return
        val dm = context.resources.displayMetrics
        val maxH = min((dm.heightPixels * 0.56f).toInt(), UiKit.dp(context, 380f))

        inner.post {
            val measured = inner.measuredHeight
            if (measured <= 0) return@post
            val target = measured.coerceIn(UiKit.dp(context, 36f), maxH)
            val slp = scroll.layoutParams
            if (slp != null && slp.height != target) {
                slp.height = target
                scroll.layoutParams = slp
                scroll.requestLayout()
            }
            settingsPanel?.post {
                constrainWindow(settingsPanel)
            }
        }
    }

    private fun sectionLabel(inner: LinearLayout, text: String) {
        inner.addView(TextView(context).apply {
            this.text = text
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, UiKit.dp(context, 9f), 0, UiKit.dp(context, 2f))
        })
    }

    private fun buildEngineRow(): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiKit.dp(context, 4f), 0, UiKit.dp(context, 6f))
        }
        val title = TextView(context).apply {
            text = "识别引擎：${OverlaySettings.engine.label}"
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btn = TextView(context).apply {
            text = "切换"
            setTextColor(Theme.ACCENT_ICE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(
                UiKit.dp(context, 12f), UiKit.dp(context, 6f),
                UiKit.dp(context, 12f), UiKit.dp(context, 6f)
            )
            background = UiKit.gradientBg(
                Theme.BG_ELEVATED,
                Theme.BG_SURFACE,
                UiKit.dp(context, Theme.R10).toFloat(),
                UiKit.withAlpha(Theme.ACCENT_ICE, 0.35f),
                UiKit.dp(context, 1f)
            )
            setOnClickListener { showEnginePicker(title) }
            UiKit.pressScale(this)
        }
        row.addView(title)
        row.addView(btn)
        return row
    }

    private fun showEnginePicker(titleView: TextView) {
        val engines = Engine.values()
        val labels = engines.map { "${it.label}\n${it.desc}" }
        UiKit.showOptionDialog(context, "选择识别引擎", labels) { which ->
            val engine = engines[which]
            OverlaySettings.engine = engine
            OverlaySettings.engineChosen = true
            OverlaySettings.notifyChanged()
            OverlaySettings.saveAsync(context)
            titleView.text = "识别引擎：${engine.label}"
            AppLogger.i("FloatMenuView", "切换引擎 -> ${engine.label}（重新开启采集后生效）")
        }
    }

    private fun buildSettingsContent(inner: LinearLayout) {
        inner.addView(buildEngineRow())

        sectionLabel(inner, "自动动作（主面板开启手势注入后生效）")

        inner.addView(UiKit.buildToggleRow(
            context = context,
            title = "自动点火：蜡烛",
            compact = true,
            getter = { OverlaySettings.autoGestureCandle },
            onChanged = { checked ->
                OverlaySettings.autoGestureCandle = checked
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        if (!OverlaySettings.winglessAccount) {
            inner.addView(UiKit.buildToggleRow(
                context = context,
                title = "自动拾取：金人（自动光翼）",
                compact = true,
                getter = { OverlaySettings.autoGestureWing },
                onChanged = { checked ->
                    if (checked) {
                        OverlaySettings.autoGestureWing = true
                        OverlaySettings.notifyChanged()
                        OverlaySettings.saveAsync(context)
                        askWingless()
                    } else {
                        OverlaySettings.autoGestureWing = false
                        OverlaySettings.notifyChanged()
                        OverlaySettings.saveAsync(context)
                    }
                }
            ))
        } else {
            inner.addView(TextView(context).apply {
                text = "无翼账号：金人拾取已禁用"
                setTextColor(Theme.WARNING)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, UiKit.dp(context, 7f), 0, UiKit.dp(context, 7f))
            })
        }

        inner.addView(UiKit.buildToggleRow(
            context = context,
            title = "自动拾取：大花",
            compact = true,
            getter = { OverlaySettings.autoGestureFlower },
            onChanged = { checked ->
                OverlaySettings.autoGestureFlower = checked
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        inner.addView(UiKit.buildToggleRow(
            context = context,
            title = "自动拾取：染料蝴蝶",
            compact = true,
            getter = { OverlaySettings.autoGestureDye },
            onChanged = { checked ->
                OverlaySettings.autoGestureDye = checked
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        inner.addView(TextView(context).apply {
            text = "切换了账号？关闭金人拾取并重新确认"
            setTextColor(Theme.WARNING)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, UiKit.dp(context, 8f), 0, UiKit.dp(context, 8f))
            setOnClickListener {
                OverlaySettings.autoGestureWing = false
                OverlaySettings.winglessAccount = false
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
                rebuildSettingsContent()
                askWingless()
            }
        })

        sectionLabel(inner, "显示")

        inner.addView(UiKit.buildToggleRow(
            context = context,
            title = "绘制边界框",
            compact = true,
            getter = { OverlaySettings.drawBox },
            onChanged = {
                OverlaySettings.drawBox = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        inner.addView(UiKit.buildToggleRow(
            context = context,
            title = "绘制射线",
            compact = true,
            getter = { OverlaySettings.drawRay },
            onChanged = {
                OverlaySettings.drawRay = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        inner.addView(UiKit.buildToggleRow(
            context = context,
            title = "显示名称",
            compact = true,
            getter = { OverlaySettings.drawName },
            onChanged = {
                OverlaySettings.drawName = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        inner.addView(UiKit.buildToggleRow(
            context = context,
            title = "显示状态",
            compact = true,
            getter = { OverlaySettings.drawStatus },
            onChanged = {
                OverlaySettings.drawStatus = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        sectionLabel(inner, "采集与识别")

        inner.addView(UiKit.buildSliderRow(
            context = context,
            title = "采集缩放",
            min = 0.2f,
            max = 1.0f,
            current = OverlaySettings.captureScale,
            compact = true,
            detail = "把原屏幕缩小到指定比例后再采集和推理。数值越小越省性能、越省电，但小目标细节会变少；推荐 0.3~0.5。",
            format = { String.format("%.2f", it) },
            onChange = {
                OverlaySettings.captureScale = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        inner.addView(UiKit.buildSliderRow(
            context = context,
            title = "置信度阈值",
            min = 0.05f,
            max = 0.90f,
            current = OverlaySettings.confidence,
            compact = true,
            detail = "模型判定一个框是目标的最低置信度。调高会减少误检但可能漏检；调低会检出更多但误检增加。默认 0.18 适合当前模型。",
            format = { String.format("%.2f", it) },
            onChange = {
                OverlaySettings.confidence = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        inner.addView(UiKit.buildSliderRow(
            context = context,
            title = "IOU 阈值",
            min = 0.10f,
            max = 0.90f,
            current = OverlaySettings.iou,
            compact = true,
            detail = "非极大值抑制的重叠阈值。两个同类框重叠面积超过该比例时只保留置信度更高的那个。调低会抑制更多重复框，调高则保留更多相邻框。",
            format = { String.format("%.2f", it) },
            onChange = {
                OverlaySettings.iou = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        inner.addView(UiKit.buildSliderRow(
            context = context,
            title = "射线锚点高度",
            min = 0.0f,
            max = 0.5f,
            current = OverlaySettings.anchorYRatio,
            compact = true,
            format = { String.format("%.2f", it) },
            onChange = {
                OverlaySettings.anchorYRatio = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        inner.addView(UiKit.buildSliderRow(
            context = context,
            title = "最大目标数",
            min = 1f,
            max = 30f,
            current = OverlaySettings.maxObjects.toFloat(),
            compact = true,
            format = { it.roundToInt().toString() },
            onChange = {
                OverlaySettings.maxObjects = it.roundToInt().coerceIn(1, 30)
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        inner.addView(UiKit.buildSliderRow(
            context = context,
            title = "面板不透明度",
            min = 0.75f,
            max = 1.0f,
            current = OverlaySettings.panelAlpha,
            compact = true,
            format = { "${(it * 100).roundToInt()}%" },
            onChange = {
                OverlaySettings.panelAlpha = it.coerceIn(0.75f, 1.0f)
                lp?.alpha = OverlaySettings.panelAlpha
                root?.let { r -> lp?.let { p -> wm.updateViewLayout(r, p) } }
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

        sectionLabel(inner, "类别显示")

        classNames.forEachIndexed { idx, name ->
            inner.addView(UiKit.buildToggleRow(
                context = context,
                title = name,
                compact = true,
                getter = {
                    if (idx in OverlaySettings.classEnabled.indices) OverlaySettings.classEnabled[idx] else true
                },
                onChanged = { checked ->
                    if (idx in OverlaySettings.classEnabled.indices) {
                        OverlaySettings.classEnabled[idx] = checked
                        OverlaySettings.notifyChanged()
                        OverlaySettings.saveAsync(context)
                    }
                }
            ))
        }
    }

    fun showSettings(show: Boolean) {
        val p = mainPanel ?: return
        val s = settingsPanel ?: return
        if (show) {
            UiKit.animateOutAndHide(p, context, 140L) {
                s.visibility = View.VISIBLE
                UiKit.animateIn(s, context, 190L)
                measureSettingsScroll()
                constrainWindow(s)
            }
        } else {
            UiKit.animateOutAndHide(s, context, 140L) {
                p.visibility = View.VISIBLE
                UiKit.animateIn(p, context, 190L)
                constrainWindow(p)
            }
        }
    }

    fun updateCaptureState(active: Boolean, text: String? = null) {
        val msg = text ?: if (active) "采集: 运行中" else "采集: 已关闭"
        status?.text = msg
        val color = if (active) Theme.SUCCESS else Theme.TEXT_MUTED
        status?.setTextColor(if (active) Theme.SUCCESS else Theme.TEXT_SECONDARY)
        status?.background = UiKit.roundedBg(
            UiKit.withAlpha(color, 0.14f),
            UiKit.dp(context, Theme.R999).toFloat(),
            UiKit.withAlpha(color, 0.34f),
            UiKit.dp(context, 1f)
        )
        captureBtn?.text = if (active) "关闭采集" else "开启采集"
        setKeepScreenOn(active)
    }

    fun detach() {
        AppLogger.i("FloatMenuView", "detach 悬浮窗")
        StarChartAutoLight.stop()
        root?.animate()?.cancel()
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        ball = null
        mainPanel = null
        settingsPanel = null
        settingsScroll = null
        settingsInner = null
        captureBtn = null
        starBtn = null
        stopAutoBtn = null
        status = null
        lp = null
    }
}
