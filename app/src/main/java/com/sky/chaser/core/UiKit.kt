package com.sky.chaser.core

import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.roundToInt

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
                android.view.MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(70L).start()
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                }
            }
            false
        }
    }

    fun title(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(Theme.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    fun body(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(Theme.TEXT_SECONDARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    }

    fun primaryButton(context: Context, text: String): Button = Button(context).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Theme.BG_DEEP)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        background = roundedBg(Theme.ACCENT_ICE, dp(context, Theme.R8).toFloat())
        minHeight = dp(context, 44f)
        pressScale(this)
    }

    fun secondaryButton(context: Context, text: String): Button = Button(context).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Theme.TEXT_PRIMARY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        background = roundedBg(
            Theme.BG_ELEVATED,
            dp(context, Theme.R8).toFloat(),
            Theme.SECONDARY_DEEP,
            dp(context, 1f)
        )
        minHeight = dp(context, 44f)
        pressScale(this)
    }

    fun section(context: Context, title: String): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(context, 16f), 0, dp(context, 8f))
        addView(TextView(context).apply {
            text = title
            setTextColor(Theme.ACCENT_ICE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
    }

    fun showDetailDialog(context: Context, title: String, desc: String) {
        runCatching {
            val dialog = AlertDialog.Builder(
                context,
                android.R.style.Theme_DeviceDefault_Dialog_Alert
            )
                .setTitle(title)
                .setMessage(desc)
                .setPositiveButton("知道了", null)
                .create()

            // 悬浮窗 / Service 的 Context 没有 Activity 的窗口 token，
            // 必须显式设置成悬浮窗类型，否则 show() 会抛 BadTokenException。
            if (context !is android.app.Activity) {
                dialog.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            }
            dialog.show()
        }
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
            setPadding(0, dp(context, if (compact) 5f else 8f), 0, dp(context, if (compact) 5f else 8f))
        }

        val label = TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 12f else 14f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(label)

        if (!detail.isNullOrBlank()) {
            val infoBtn = Button(context).apply {
                text = "ⓘ"
                isAllCaps = false
                setTextColor(Theme.ACCENT_ICE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 12f else 13f)
                setPadding(0, 0, 0, 0)
                minWidth = 0
                minHeight = 0
                background = roundedBg(
                    Theme.BG_ELEVATED,
                    dp(context, 12f).toFloat(),
                    Theme.ACCENT_ICE,
                    dp(context, 1f)
                )
                layoutParams = LinearLayout.LayoutParams(dp(context, 24f), dp(context, 24f)).apply {
                    marginEnd = dp(context, 6f)
                }
                setOnClickListener {
                    showDetailDialog(context, title, detail)
                }
            }
            pressScale(infoBtn)
            row.addView(infoBtn)
        }

        val trackW = dp(context, if (compact) 34f else 40f)
        val trackH = dp(context, if (compact) 18f else 22f)
        val knobD = dp(context, if (compact) 14f else 18f)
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
            setPadding(0, dp(context, if (compact) 3f else 6f), 0, dp(context, if (compact) 3f else 6f))
        }

        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val label = TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 12f else 14f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleRow.addView(label)

        if (!detail.isNullOrBlank()) {
            val infoBtn = Button(context).apply {
                text = "ⓘ"
                isAllCaps = false
                setTextColor(Theme.ACCENT_ICE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 12f else 13f)
                setPadding(0, 0, 0, 0)
                minWidth = 0
                minHeight = 0
                background = roundedBg(
                    Theme.BG_ELEVATED,
                    dp(context, 12f).toFloat(),
                    Theme.ACCENT_ICE,
                    dp(context, 1f)
                )
                layoutParams = LinearLayout.LayoutParams(dp(context, 24f), dp(context, 24f)).apply {
                    marginEnd = dp(context, 6f)
                }
                setOnClickListener {
                    showDetailDialog(context, title, detail)
                }
            }
            pressScale(infoBtn)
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

        val steps = 100
        val range = (max - min).coerceAtLeast(0.0001f)
        val initialProgress = (((current - min) / range) * steps).roundToInt().coerceIn(0, steps)

        val seek = SeekBar(context)
        seek.max = steps
        seek.progress = initialProgress
        seek.setPadding(0, 0, 0, 0)

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, prog: Int, fromUser: Boolean) {
                val value = min + range * (prog.toFloat() / steps.toFloat())
                valueText.text = format(value)
                if (fromUser) onChange(value)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        wrapper.addView(seek, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, if (compact) 26f else 32f)
        ))
        return wrapper
    }
}
