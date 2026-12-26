package com.sky.chaser.core

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

object UiKit {
    fun dp(context: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()

    fun roundedBg(color: Int, radiusPx: Float, strokeColor: Int = 0, strokePx: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = radiusPx
            if (strokePx > 0 && strokeColor != 0) setStroke(strokePx, strokeColor)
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
}