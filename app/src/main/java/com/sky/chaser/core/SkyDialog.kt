package com.sky.chaser.core

import android.app.Dialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

object SkyDialog {

    fun show(
        context: Context,
        title: String,
        message: String? = null,
        items: Array<String>? = null,
        onItem: ((Int) -> Unit)? = null,
        positive: String? = null,
        onPositive: (() -> Unit)? = null,
        negative: String? = null,
        onNegative: (() -> Unit)? = null,
        isOverlay: Boolean = false
    ) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(buildContent(context, title, message, items, dialog, onItem, positive, onPositive, negative, onNegative))
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)

        dialog.window?.let { w ->
            w.setBackgroundDrawableResource(android.R.color.transparent)
            if (isOverlay) {
                runCatching {
                    w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
                }
            }
            val dm = context.resources.displayMetrics
            val width = (dm.widthPixels * 0.84f).toInt().coerceAtMost(UiKit.dp(context, 340f))
            w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.CENTER)
        }
        dialog.show()
    }

    private fun buildContent(
        context: Context,
        title: String,
        message: String?,
        items: Array<String>?,
        dialog: Dialog,
        onItem: ((Int) -> Unit)?,
        positive: String?,
        onPositive: (() -> Unit)?,
        negative: String?,
        onNegative: (() -> Unit)?
    ): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 18f), UiKit.dp(context, 16f), UiKit.dp(context, 18f), UiKit.dp(context, 14f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Theme.BG_SURFACE)
                cornerRadius = UiKit.dp(context, Theme.R14).toFloat()
                setStroke(UiKit.dp(context, 1f), Theme.SECONDARY_DEEP)
            }
        }

        root.addView(TextView(context).apply {
            text = title
            setTextColor(Theme.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })

        if (!message.isNullOrBlank()) {
            root.addView(TextView(context).apply {
                text = message
                setTextColor(Theme.TEXT_SECONDARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, UiKit.dp(context, 8f), 0, 0)
                setLineSpacing(UiKit.dp(context, 2f).toFloat(), 1f)
            })
        }

        if (items != null) {
            val list = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, UiKit.dp(context, 10f), 0, 0)
            }
            items.forEachIndexed { idx, label ->
                val row = TextView(context).apply {
                    text = label
                    setTextColor(Theme.TEXT_PRIMARY)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(0, UiKit.dp(context, 10f), 0, UiKit.dp(context, 10f))
                    isClickable = true
                    setOnClickListener {
                        dialog.dismiss()
                        onItem?.invoke(idx)
                    }
                }
                list.addView(row)
                if (idx < items.lastIndex) {
                    list.addView(View(context).apply {
                        setBackgroundColor(Theme.SECONDARY_DEEP)
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
                    })
                }
            }
            root.addView(ScrollView(context).apply {
                addView(list)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
        }

        if (positive != null || negative != null) {
            val btnRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, UiKit.dp(context, 12f), 0, 0)
            }
            if (negative != null) {
                btnRow.addView(TextView(context).apply {
                    text = negative
                    setTextColor(Theme.TEXT_SECONDARY)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(UiKit.dp(context, 12f), UiKit.dp(context, 8f), UiKit.dp(context, 12f), UiKit.dp(context, 8f))
                    isClickable = true
                    setOnClickListener {
                        dialog.dismiss()
                        onNegative?.invoke()
                    }
                })
            }
            if (positive != null) {
                btnRow.addView(TextView(context).apply {
                    text = positive
                    setTextColor(Theme.BG_DEEP)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setPadding(UiKit.dp(context, 16f), UiKit.dp(context, 8f), UiKit.dp(context, 16f), UiKit.dp(context, 8f))
                    background = UiKit.roundedBg(Theme.ACCENT_ICE, UiKit.dp(context, Theme.R8).toFloat())
                    isClickable = true
                    setOnClickListener {
                        dialog.dismiss()
                        onPositive?.invoke()
                    }
                })
            }
            root.addView(btnRow)
        }

        return root
    }
}