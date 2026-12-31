package com.sky.chaser.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import com.sky.chaser.core.IconView
import com.sky.chaser.core.ModelPicker
import com.sky.chaser.core.ModelRegistry
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.core.Theme
import com.sky.chaser.core.UiKit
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
    private var modelBtn: TextView? = null
    private var lp: WindowManager.LayoutParams? = null

    private var baseX = 16
    private var baseY = 96

    private var stopBtn: TextView? = null
    private var autoFireMode = false
    var onStopAutoFire: (() -> Unit)? = null

    fun attach() {
        if (root != null) return
        AppLogger.init(context)
        OverlaySettings.init(context)
        ModelRegistry.load(context, force = true)
        ClassConfig.load(context)
        AppLogger.i("FloatMenuView", "attach 悬浮窗")

        val dm = context.resources.displayMetrics
        baseX = UiKit.dp(context, 14f)
        baseY = UiKit.dp(context, 86f)

        val panelWidth = min((dm.widthPixels * 0.60f).toInt(), UiKit.dp(context, 220f))
        val settingsWidth = min((dm.widthPixels * 0.78f).toInt(), UiKit.dp(context, 286f))
        val maxScrollHeight = min((dm.heightPixels * 0.56f).toInt(), UiKit.dp(context, 360f))

        val container = FrameLayout(context).apply {
            setBackgroundColor(0x00000000)
        }

        val ballSize = UiKit.dp(context, 48f)
        val ballView = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x00000000)
                setStroke(UiKit.dp(context, 2f), Theme.ACCENT_ICE)
            }
            layoutParams = FrameLayout.LayoutParams(ballSize, ballSize)
            clipToOutline = true
            addView(
                IconView(context, IconView.Kind.FURRY_BITMAP, Theme.ACCENT_ICE),
                FrameLayout.LayoutParams(
                    ballSize - UiKit.dp(context, 4f),
                    ballSize - UiKit.dp(context, 4f),
                    Gravity.CENTER
                )
            )
        }
        ball = ballView

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 10f), UiKit.dp(context, 7f), UiKit.dp(context, 10f), UiKit.dp(context, 9f))
            background = UiKit.roundedBg(
                Theme.BG_SURFACE,
                UiKit.dp(context, Theme.R12).toFloat(),
                Theme.SECONDARY_DEEP,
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeMain = TextView(context).apply {
            text = "×"
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 26f), UiKit.dp(context, 26f))
            setOnClickListener {
                UiKit.animateOutAndHide(panel, context, 150L) {
                    settingsPanel?.visibility = View.GONE
                    ballView.visibility = View.VISIBLE
                    UiKit.animateIn(ballView, context, 180L)
                }
            }
        }
        mainHeader.addView(mainTitle)
        mainHeader.addView(closeMain)
        panel.addView(mainHeader)

        status = TextView(context).apply {
            text = if (OverlaySettings.drawMaster) "采集: 待启动" else "采集: 已关闭"
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setPadding(0, UiKit.dp(context, 2f), 0, 0)
        }
        panel.addView(status)

        modelBtn = TextView(context).apply {
            text = currentModelText()
            setTextColor(Theme.ACCENT_ICE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            background = UiKit.roundedBg(
                Theme.BG_ELEVATED,
                UiKit.dp(context, Theme.R8).toFloat(),
                Theme.SECONDARY_DEEP,
                UiKit.dp(context, 1f)
            )
            setPadding(0, UiKit.dp(context, 5f), 0, UiKit.dp(context, 5f))
            setOnClickListener {
                ModelPicker.show(context, isOverlay = true) { spec ->
                    text = currentModelText()
                    AppLogger.i("FloatMenuView", "选择模型 -> ${spec.id}")
                }
            }
        }
        panel.addView(modelBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 28f)
        ).apply {
            topMargin = UiKit.dp(context, 6f)
        })

        captureBtn = UiKit.primaryButton(context, if (OverlaySettings.drawMaster) "关闭采集" else "开启采集").apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setOnClickListener {
                val next = !OverlaySettings.drawMaster
                if (next && OverlaySettings.activeModelId.isBlank()) {
                    ModelPicker.show(context, isOverlay = true) { spec ->
                        modelBtn?.text = currentModelText()
                        OverlaySettings.drawMaster = true
                        SkyChaserService.enableCapture(context)
                        OverlaySettings.notifyChanged()
                        OverlaySettings.saveAsync(context)
                        updateCaptureState(true, null)
                    }
                    return@setOnClickListener
                }
                OverlaySettings.drawMaster = next
                if (next) SkyChaserService.enableCapture(context) else SkyChaserService.disableCapture(context)
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
                AppLogger.i("FloatMenuView", "采集按钮 -> $next")
                updateCaptureState(next, null)
            }
        }
        panel.addView(captureBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 32f)
        ).apply {
            topMargin = UiKit.dp(context, 6f)
        })

        val openSettingsBtn = TextView(context).apply {
            text = "悬浮窗设置  ›"
            setTextColor(Theme.ACCENT_ICE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            background = UiKit.roundedBg(
                Theme.BG_ELEVATED,
                UiKit.dp(context, Theme.R8).toFloat(),
                Theme.SECONDARY_DEEP,
                UiKit.dp(context, 1f)
            )
            setPadding(0, UiKit.dp(context, 6f), 0, UiKit.dp(context, 6f))
            setOnClickListener { showSettings(true) }
        }
        panel.addView(openSettingsBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 30f)
        ).apply {
            topMargin = UiKit.dp(context, 6f)
        })
        mainPanel = panel

        val settingsRoot = FrameLayout(context).apply {
            background = UiKit.roundedBg(
                Theme.BG_SURFACE,
                UiKit.dp(context, Theme.R12).toFloat(),
                Theme.SECONDARY_DEEP,
                UiKit.dp(context, 1f)
            )
            layoutParams = FrameLayout.LayoutParams(settingsWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
            visibility = View.GONE
        }

        val settingsCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 10f), UiKit.dp(context, 7f), UiKit.dp(context, 10f), UiKit.dp(context, 8f))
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
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, UiKit.dp(context, 4f), UiKit.dp(context, 6f), UiKit.dp(context, 4f))
            setOnClickListener { showSettings(false) }
        }
        val sTitle = TextView(context).apply {
            text = "设置"
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeSettings = TextView(context).apply {
            text = "×"
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 26f), UiKit.dp(context, 26f))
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
            setPadding(UiKit.dp(context, 2f), UiKit.dp(context, 2f), UiKit.dp(context, 2f), UiKit.dp(context, 4f))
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

        container.addView(ballView)
        container.addView(panel)
        container.addView(settingsRoot)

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
        }
        lp = params
        root = container
        runCatching { wm.addView(container, params) }

        attachHeaderDrag(ballView, params)
        attachHeaderDrag(mainHeader, params)
        attachHeaderDrag(settingsHeader, params)

        ballView.setOnClickListener {
            UiKit.animateOutAndHide(ballView, context, 120L) {
                panel.visibility = View.VISIBLE
                settingsRoot.visibility = View.GONE
                UiKit.animateIn(panel, context, 180L)
                constrainWindow(panel)
            }
        }

        updateCaptureState(OverlaySettings.drawMaster, null)
    }

    private fun currentModelText(): String {
        val spec = ModelRegistry.findById(OverlaySettings.activeModelId)
        return if (spec != null) {
            "模型: ${spec.task} · ${spec.format} · ${spec.variant}"
        } else {
            "模型: 未选择（点击选择）"
        }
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
                        if (abs(dx) > UiKit.dp(context, 4f) || abs(dy) > UiKit.dp(context, 4f)) {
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
        val maxH = min((dm.heightPixels * 0.56f).toInt(), UiKit.dp(context, 360f))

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

    private fun buildSettingsContent(inner: LinearLayout) {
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

        inner.addView(UiKit.buildSliderRow(
            context = context,
            title = "采集帧率",
            min = 1f,
            max = 30f,
            current = OverlaySettings.captureFps.toFloat(),
            compact = true,
            detail = "每秒从屏幕采集并送入模型检测的帧数。绘制不受此限，采集到一帧就立即刷新一次。数值越高追踪越跟手，CPU 与耗电也会上升。",
            format = { "${it.roundToInt()} fps" },
            onChange = {
                OverlaySettings.captureFps = it.roundToInt().coerceIn(1, 30)
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(context)
            }
        ))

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

        // ===== 自动手势开关（新增，不需要可整段删除）=====
        inner.addView(TextView(context).apply {
            text = "自动手势"
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, UiKit.dp(context, 6f), 0, UiKit.dp(context, 2f))
        })
        fun autoToggle(title: String, get: () -> Boolean, set: (Boolean) -> Unit) {
            inner.addView(UiKit.buildToggleRow(
                context = context,
                title = title,
                compact = true,
                getter = get,
                onChanged = {
                    set(it)
                    OverlaySettings.notifyChanged()
                    OverlaySettings.saveAsync(context)
                }
            ))
        }
        autoToggle("启用自动手势", { OverlaySettings.autoGestureEnabled }) { OverlaySettings.autoGestureEnabled = it }
        autoToggle("自动拾取染料", { OverlaySettings.autoGestureDye }) { OverlaySettings.autoGestureDye = it }
        autoToggle("自动拾取大花", { OverlaySettings.autoGestureFlower }) { OverlaySettings.autoGestureFlower = it }
        autoToggle("自动点火", { OverlaySettings.autoGestureCandle }) { OverlaySettings.autoGestureCandle = it }
        autoToggle("自动拾取金人", { OverlaySettings.autoGestureWing }) { OverlaySettings.autoGestureWing = it }
        autoToggle("无翼账号", { OverlaySettings.winglessAccount }) { OverlaySettings.winglessAccount = it }
        // ===== 自动手势开关结束 =====

        inner.addView(TextView(context).apply {
            text = "类别显示"
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, UiKit.dp(context, 6f), 0, UiKit.dp(context, 2f))
        })

        val classNames = ClassConfig.getDisplayNames()
        classNames.forEachIndexed { idx, name ->
            inner.addView(UiKit.buildToggleRow(
                context = context,
                title = name,
                compact = true,
                getter = { OverlaySettings.isClassEnabled(idx) },
                onChanged = { checked ->
                    OverlaySettings.setClassEnabled(context, idx, checked)
                }
            ))
        }
    }

    fun showSettings(show: Boolean) {
        val p = mainPanel ?: return
        val s = settingsPanel ?: return
        if (show) {
            rebuildSettingsContent()
            UiKit.animateOutAndHide(p, context, 140L) {
                s.visibility = View.VISIBLE
                UiKit.animateIn(s, context, 180L)
                measureSettingsScroll()
                constrainWindow(s)
            }
        } else {
            UiKit.animateOutAndHide(s, context, 140L) {
                p.visibility = View.VISIBLE
                UiKit.animateIn(p, context, 180L)
                constrainWindow(p)
            }
        }
    }

    private fun rebuildSettingsContent() {
        val inner = settingsInner ?: return
        inner.removeAllViews()
        buildSettingsContent(inner)
    }

    fun updateCaptureState(active: Boolean, text: String? = null) {
        status?.text = text ?: if (active) "采集: 运行中" else "采集: 已关闭"
        status?.setTextColor(if (active) Theme.SUCCESS else Theme.TEXT_SECONDARY)
        captureBtn?.text = if (active) "关闭采集" else "开启采集"
        modelBtn?.text = currentModelText()
    }

    /** 自动送火：隐藏悬浮球和面板，只保留停止按钮 */
    fun enterAutoFireMode() {
        val r = root ?: return
        autoFireMode = true
        ball?.visibility = View.GONE
        mainPanel?.visibility = View.GONE
        settingsPanel?.visibility = View.GONE

        if (stopBtn == null) {
            val btn = TextView(context).apply {
                text = "停止"
                setTextColor(Theme.TEXT_PRIMARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                gravity = Gravity.CENTER
                background = UiKit.roundedBg(
                    Theme.BG_SURFACE,
                    UiKit.dp(context, Theme.R12).toFloat(),
                    Theme.SECONDARY_DEEP,
                    UiKit.dp(context, 1f)
                )
                setPadding(
                    UiKit.dp(context, 14f), UiKit.dp(context, 6f),
                    UiKit.dp(context, 14f), UiKit.dp(context, 6f)
                )
                setOnClickListener { onStopAutoFire?.invoke() }
            }
            r.addView(btn, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ))
            lp?.let { attachHeaderDrag(btn, it) }
            stopBtn = btn
        }
        stopBtn?.visibility = View.VISIBLE
        r.post { constrainWindow(stopBtn) }
    }

    fun exitAutoFireMode() {
        autoFireMode = false
        stopBtn?.visibility = View.GONE
        ball?.visibility = View.VISIBLE
        root?.post { constrainWindow(ball) }
    }

    fun detach() {
        AppLogger.i("FloatMenuView", "detach 悬浮窗")
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        ball = null
        mainPanel = null
        settingsPanel = null
        settingsScroll = null
        settingsInner = null
        captureBtn = null
        modelBtn = null
        stopBtn = null
    }
}