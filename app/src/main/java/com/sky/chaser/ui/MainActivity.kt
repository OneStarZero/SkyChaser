package com.sky.chaser.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.sky.chaser.BuildConfig
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.FurryBackgroundView
import com.sky.chaser.core.IconView
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.core.SafeArea
import com.sky.chaser.core.Theme
import com.sky.chaser.core.UiKit
import com.sky.chaser.permission.PermissionChecker
import com.sky.chaser.service.SkyChaserService

class MainActivity : AppCompatActivity() {

    private lateinit var permStatus: TextView
    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.init(applicationContext)
        AppLogger.i("MainActivity", "onCreate")
        window.decorView.setBackgroundColor(Theme.BG_DEEP)
        OverlaySettings.init(applicationContext)

        val rootFrame = FrameLayout(this)
        rootFrame.addView(
            FurryBackgroundView(this),
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            scrollBarStyle = ScrollView.SCROLLBARS_INSIDE_INSET
            setBackgroundColor(0x00000000)
        }

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiKit.dp(this@MainActivity, 20f),
                SafeArea.top(this@MainActivity) + UiKit.dp(this@MainActivity, 20f),
                UiKit.dp(this@MainActivity, 20f),
                SafeArea.bottom(this@MainActivity) + UiKit.dp(this@MainActivity, 24f)
            )
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val badge = FrameLayout(this).apply {
            background = UiKit.roundedBg(
                Theme.BG_ELEVATED,
                UiKit.dp(this@MainActivity, Theme.R14).toFloat(),
                Theme.SECONDARY_DEEP,
                UiKit.dp(this@MainActivity, 1f)
            )
            layoutParams = LinearLayout.LayoutParams(
                UiKit.dp(this@MainActivity, 48f), UiKit.dp(this@MainActivity, 48f)
            )
            addView(
                IconView(this@MainActivity, IconView.Kind.EARS, Theme.ACCENT_ICE),
                FrameLayout.LayoutParams(
                    UiKit.dp(this@MainActivity, 28f), UiKit.dp(this@MainActivity, 28f), Gravity.CENTER
                )
            )
        }
        headerRow.addView(badge)

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = UiKit.dp(this@MainActivity, 12f)
            }
        }
        titleCol.addView(UiKit.title(this, "SkyChaser"))
        titleCol.addView(UiKit.body(this, "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"))
        headerRow.addView(titleCol)
        content.addView(headerRow)

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiKit.dp(this@MainActivity, 14f), UiKit.dp(this@MainActivity, 12f),
                UiKit.dp(this@MainActivity, 14f), UiKit.dp(this@MainActivity, 12f)
            )
            background = UiKit.roundedBg(
                Theme.BG_SURFACE,
                UiKit.dp(this@MainActivity, Theme.R12).toFloat(),
                Theme.SECONDARY_DEEP,
                UiKit.dp(this@MainActivity, 1f)
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiKit.dp(this@MainActivity, 22f)
            }
        }
        val cardTitle = TextView(this).apply {
            text = "识别引擎"
            setTextColor(Theme.ACCENT_ICE)
            textSize = 13f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        }
        statusCard.addView(cardTitle)
        permStatus = TextView(this).apply {
            text = "权限检测中"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 13f
            setPadding(0, UiKit.dp(this@MainActivity, 6f), 0, 0)
        }
        statusCard.addView(permStatus)
        content.addView(statusCard)

        val start = UiKit.primaryButton(this, "启动悬浮窗与识别").apply {
            setOnClickListener {
                AppLogger.i("MainActivity", "点击启动悬浮窗与识别")
                if (!PermissionChecker.canDrawOverlays(this@MainActivity)) {
                    PermissionChecker.openOverlaySettings(this@MainActivity)
                    return@setOnClickListener
                }
                requestProjection()
            }
        }
        content.addView(start, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(this@MainActivity, 48f)
        ).apply {
            topMargin = UiKit.dp(this@MainActivity, 20f)
        })

        val settings = UiKit.secondaryButton(this, "设置与权限管理").apply {
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }
        content.addView(settings, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(this@MainActivity, 46f)
        ).apply {
            topMargin = UiKit.dp(this@MainActivity, 10f)
        })

        scroll.addView(content)
        rootFrame.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        setContentView(rootFrame)

        UiKit.animateIn(content, this, 200L)
    }

    private fun requestProjection() {
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mgr.createScreenCaptureIntent(), REQ_PROJECTION)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PROJECTION) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                AppLogger.i("MainActivity", "屏幕捕获授权成功")
                PermissionChecker.markMediaProjectionGranted(this, true)
                SkyChaserService.start(this)
                SkyChaserService.sendResult(this, resultCode, data)
                refresh()
            } else {
                AppLogger.w("MainActivity", "屏幕捕获授权被取消")
                PermissionChecker.markMediaProjectionGranted(this, false)
                refresh()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val snap = PermissionChecker.snapshot(this)
        val missing = snap.toItems().filter { it.required && !it.granted }
        permStatus.text = if (missing.isEmpty()) {
            "权限就绪 · 采集由悬浮窗开关控制（默认 30 FPS）"
        } else {
            "缺少必要权限: " + missing.joinToString("、") { it.title }
        }
        permStatus.setTextColor(if (missing.isEmpty()) Theme.SUCCESS else Theme.WARNING)
    }

    companion object {
        const val REQ_PROJECTION = 1001
    }
}