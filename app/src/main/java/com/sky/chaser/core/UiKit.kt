package com.sky.chaser.core

import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

object UiKit {

    fun dp(context: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()

    fun sp(context: Context, v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, context.resources.displayMetrics)

    fun roundedBg(
        color: Int,
        radiusPx: Float,
        strokeColor: Int = 0,
        strokePx: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = radiusPx
        if (strokePx > 0 && strokeColor != 0) setStroke(strokePx, strokeColor)
    }

    fun areAnimationsEnabled(context: Context): Boolean {
        return try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) != 0f
        } catch (_: Throwable) {
            true
        }
    }

    fun animateIn(view: View, context: Context, durationMs: Long = 180L) {
        if (!areAnimationsEnabled(context)) {
            view.alpha = 1f
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        view.alpha = 0f
        view.scaleX = 0.96f
        view.scaleY = 0.96f
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(durationMs.coerceIn(80L, 240L))
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    fun animateOutAndHide(view: View, context: Context, durationMs: Long = 160L, onEnd: () -> Unit) {
        if (!areAnimationsEnabled(context)) {
            view.visibility = View.GONE
            view.alpha = 1f
            view.scaleX = 1f
            view.scaleY = 1f
            onEnd()
            return
        }
        view.animate()
            .alpha(0f)
            .scaleX(0.94f)
            .scaleY(0.94f)
            .setDuration(durationMs.coerceIn(60L, 220L))
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                view.visibility = View.GONE
                view.alpha = 1f
                view.scaleX = 1f
                view.scaleY = 1f
                onEnd()
            }
            .start()
    }

    fun pressScale(view: View) {
        if (!areAnimationsEnabled(view.context)) return
        view.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(70L).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                }
            }
            false
        }
    }

    fun title(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(Theme.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    fun body(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(Theme.TEXT_SECONDARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    }

    fun primaryButton(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        gravity = Gravity.CENTER
        setTextColor(Theme.BG_DEEP)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        background = roundedBg(Theme.ACCENT_ICE, dp(context, 16f).toFloat())
        setPadding(dp(context, 14f), dp(context, 11f), dp(context, 14f), dp(context, 11f))
        isClickable = true
        isFocusable = true
        pressScale(this)
    }

    fun secondaryButton(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        gravity = Gravity.CENTER
        setTextColor(Theme.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        background = roundedBg(
            Theme.BG_ELEVATED,
            dp(context, 16f).toFloat(),
            Theme.SECONDARY_DEEP,
            dp(context, 1f)
        )
        setPadding(dp(context, 14f), dp(context, 11f), dp(context, 14f), dp(context, 11f))
        isClickable = true
        isFocusable = true
        pressScale(this)
    }

    fun card(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(context, 14f), dp(context, 12f), dp(context, 14f), dp(context, 12f))
        background = roundedBg(
            Theme.BG_SURFACE,
            dp(context, 16f).toFloat(),
            Theme.SECONDARY_DEEP,
            dp(context, 1f)
        )
    }

    fun section(context: Context, title: String): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(context, 18f), 0, dp(context, 8f))
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(View(context).apply {
            setBackgroundColor(Theme.ACCENT_ICE)
            layoutParams = LinearLayout.LayoutParams(dp(context, 3f), dp(context, 14f))
        })
        row.addView(TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(context, 8f), 0, 0, 0)
        })
        addView(row)
    }

    private fun dialogCard(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(context, 18f), dp(context, 16f), dp(context, 18f), dp(context, 14f))
        background = roundedBg(
            Theme.BG_SURFACE,
            dp(context, 18f).toFloat(),
            Theme.SECONDARY_DEEP,
            dp(context, 1f)
        )
    }

    private fun createDialog(context: Context, card: LinearLayout): Dialog {
        val dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar)
        val root = FrameLayout(context).apply {
            setPadding(dp(context, 20f), dp(context, 20f), dp(context, 20f), dp(context, 20f))
            addView(card, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            if (context !is android.app.Activity) {
                setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            }
        }
        dialog.setOnShowListener {
            val w = (context.resources.displayMetrics.widthPixels * 0.86f).toInt()
            dialog.window?.setLayout(w, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        return dialog
    }

    fun showMessageDialog(context: Context, title: String, message: String) {
        val card = dialogCard(context)
        card.addView(TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        card.addView(TextView(context).apply {
            text = message
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(dp(context, 3f).toFloat(), 1f)
            setPadding(0, dp(context, 8f), 0, dp(context, 4f))
        })
        val dialog = createDialog(context, card)
        val btn = primaryButton(context, "知道了").apply {
            setOnClickListener { dialog.dismiss() }
        }
        card.addView(btn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 44f)
        ).apply {
            topMargin = dp(context, 12f)
        })
        dialog.show()
    }

    fun showDetailDialog(context: Context, title: String, desc: String) {
        showMessageDialog(context, title, desc)
    }

    fun showConfirmDialog(
        context: Context,
        title: String,
        message: String,
        confirmText: String,
        onConfirm: () -> Unit
    ) {
        val card = dialogCard(context)
        card.addView(TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        card.addView(TextView(context).apply {
            text = message
            setTextColor(Theme.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(dp(context, 3f).toFloat(), 1f)
            setPadding(0, dp(context, 8f), 0, dp(context, 8f))
        })

        val dialog = createDialog(context, card)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val cancel = secondaryButton(context, "取消").apply {
            setOnClickListener { dialog.dismiss() }
        }
        row.addView(cancel, LinearLayout.LayoutParams(dp(context, 88f), dp(context, 42f)).apply {
            marginEnd = dp(context, 10f)
        })
        val ok = primaryButton(context, confirmText).apply {
            setOnClickListener {
                dialog.dismiss()
                onConfirm()
            }
        }
        row.addView(ok, LinearLayout.LayoutParams(dp(context, 104f), dp(context, 42f)))
        card.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(context, 6f)
        })
        dialog.show()
    }

    fun showOptionDialog(
        context: Context,
        title: String,
        items: List<String>,
        onSelect: (Int) -> Unit
    ) {
        val card = dialogCard(context)
        card.addView(TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(0, 0, 0, dp(context, 8f))
        })
        val dialog = createDialog(context, card)

        items.forEachIndexed { index, item ->
            val row = TextView(context).apply {
                text = item
                setTextColor(Theme.TEXT_PRIMARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(dp(context, 2f).toFloat(), 1f)
                setPadding(dp(context, 12f), dp(context, 10f), dp(context, 12f), dp(context, 10f))
                background = roundedBg(
                    Theme.BG_ELEVATED,
                    dp(context, 12f).toFloat(),
                    Theme.SECONDARY_DEEP,
                    dp(context, 1f)
                )
                isClickable = true
                setOnClickListener {
                    dialog.dismiss()
                    onSelect(index)
                }
                pressScale(this)
            }
            card.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(context, 6f)
            })
        }
        dialog.show()
    }

    fun buildToggleRow(
        context: Context,
        title: String,
        compact: Boolean = false,
        detail: String? = null,
        getter: () -> Boolean,
        onChanged: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, if (compact) 7f else 10f), 0, dp(context, if (compact) 7f else 10f))
        }

        val label = TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 12.5f else 14f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(label)

        if (!detail.isNullOrBlank()) {
            val infoBtn = TextView(context).apply {
                text = "i"
                gravity = Gravity.CENTER
                setTextColor(Theme.ACCENT_ICE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.create("monospace", Typeface.BOLD)
                background = roundedBg(
                    Theme.BG_ELEVATED,
                    dp(context, 11f).toFloat(),
                    Theme.ACCENT_ICE,
                    dp(context, 1f)
                )
                layoutParams = LinearLayout.LayoutParams(dp(context, 22f), dp(context, 22f)).apply {
                    marginEnd = dp(context, 8f)
                }
                isClickable = true
                setOnClickListener { showDetailDialog(context, title, detail) }
                pressScale(this)
            }
            row.addView(infoBtn)
        }

        val trackW = dp(context, if (compact) 36f else 42f)
        val trackH = dp(context, if (compact) 19f else 23f)
        val knobD = dp(context, if (compact) 15f else 19f)
        val margin = dp(context, 2f)

        val track = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(trackW, trackH)
        }

        val knob = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(knobD, knobD)
        }
        track.addView(knob)

        fun render(state: Boolean) {
            track.background = roundedBg(
                if (state) Theme.ACCENT_ICE else Theme.SECONDARY_DEEP,
                trackH.toFloat()
            )
            val lpKnob = knob.layoutParams as LinearLayout.LayoutParams
            lpKnob.width = knobD
            lpKnob.height = knobD
            lpKnob.leftMargin = if (state) trackW - knobD - margin else margin
            knob.layoutParams = lpKnob
            knob.background = roundedBg(
                if (state) Theme.BG_DEEP else Theme.TEXT_SECONDARY,
                knobD.toFloat() / 2f
            )
            knob.requestLayout()
        }

        render(getter())
        row.addView(track)

        row.setOnClickListener {
            val next = !getter()
            onChanged(next)
            render(next)
            if (areAnimationsEnabled(context)) {
                track.animate().scaleX(0.92f).setDuration(70L).withEndAction {
                    track.animate().scaleX(1f).setDuration(110L).start()
                }.start()
            }
        }
        return row
    }

    fun buildSliderRow(
        context: Context,
        title: String,
        min: Float,
        max: Float,
        current: Float,
        compact: Boolean = false,
        detail: String? = null,
        format: (Float) -> String,
        onChange: (Float) -> Unit
    ): LinearLayout {
        val wrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, if (compact) 5f else 8f), 0, dp(context, if (compact) 5f else 8f))
        }

        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val label = TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 12.5f else 14f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleRow.addView(label)

        if (!detail.isNullOrBlank()) {
            val infoBtn = TextView(context).apply {
                text = "i"
                gravity = Gravity.CENTER
                setTextColor(Theme.ACCENT_ICE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.create("monospace", Typeface.BOLD)
                background = roundedBg(
                    Theme.BG_ELEVATED,
                    dp(context, 11f).toFloat(),
                    Theme.ACCENT_ICE,
                    dp(context, 1f)
                )
                layoutParams = LinearLayout.LayoutParams(dp(context, 22f), dp(context, 22f)).apply {
                    marginEnd = dp(context, 8f)
                }
                isClickable = true
                setOnClickListener { showDetailDialog(context, title, detail) }
                pressScale(this)
            }
            titleRow.addView(infoBtn)
        }

        val valueText = TextView(context).apply {
            text = format(current)
            setTextColor(Theme.ACCENT_ICE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 11f else 12f)
            typeface = Typeface.create("monospace", Typeface.BOLD)
        }
        titleRow.addView(valueText)
        wrapper.addView(titleRow)

        val slider = SkySlider(context, min, max, current) { value ->
            valueText.text = format(value)
            onChange(value)
        }
        wrapper.addView(slider, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, if (compact) 28f else 34f)
        ))
        return wrapper
    }
}

private class SkySlider(
    context: Context,
    private val minValue: Float,
    private val maxValue: Float,
    initial: Float,
    private val onChanged: (Float) -> Unit
) : View(context) {

    private val density = resources.displayMetrics.density
    private val trackH = 4f * density
    private val thumbR = 8f * density
    private val trackBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Theme.SECONDARY_DEEP
        style = Paint.Style.FILL
    }
    private val trackFg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Theme.ACCENT_ICE
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Theme.ACCENT_ICE
        style = Paint.Style.FILL
    }
    private val thumbInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Theme.BG_DEEP
        style = Paint.Style.FILL
    }

    private var value = initial

    init {
        isClickable = true
        minimumHeight = (32f * density).toInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (32f * density).toInt()
        setMeasuredDimension(w, resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val cy = height / 2f
        val left = paddingLeft + thumbR
        val right = width - paddingRight - thumbR
        if (right <= left) return

        val midY = trackH / 2f
        canvas.drawRoundRect(left, cy - midY, right, cy + midY, midY, midY, trackBg)

        val range = (maxValue - minValue).coerceAtLeast(0.0001f)
        val ratio = ((value - minValue) / range).coerceIn(0f, 1f)
        val x = left + (right - left) * ratio
        canvas.drawRoundRect(left, cy - midY, x, cy + midY, midY, midY, trackFg)
        canvas.drawCircle(x, cy, thumbR, thumbPaint)
        canvas.drawCircle(x, cy, thumbR * 0.48f, thumbInner)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                updateFromX(event.x)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                updateFromX(event.x)
                parent?.requestDisallowInterceptTouchEvent(false)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateFromX(x: Float) {
        val left = paddingLeft + thumbR
        val right = width - paddingRight - thumbR
        if (right <= left) return
        val ratio = ((x - left) / (right - left)).coerceIn(0f, 1f)
        val newValue = minValue + (maxValue - minValue) * ratio
        if (newValue != value) {
            value = newValue
            onChanged(value)
            invalidate()
        }
    }
}
