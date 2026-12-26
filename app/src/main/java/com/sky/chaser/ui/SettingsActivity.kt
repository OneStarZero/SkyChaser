package com.sky.chaser.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.sky.chaser.BuildConfig
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.FurryBackgroundView
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.core.SafeArea
import com.sky.chaser.core.Theme
import com.sky.chaser.core.UiKit
import com.sky.chaser.permission.PermissionChecker
import com.sky.chaser.service.SkyChaserService
import com.sky.chaser.update.UpdateChecker
import com.sky.chaser.update.UpdateResult
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class SettingsActivity : AppCompatActivity() {

    private lateinit var container: LinearLayout
    private lateinit var updateStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.init(applicationContext)
        AppLogger.i("SettingsActivity", "onCreate")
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

        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiKit.dp(this@SettingsActivity, 20f),
                SafeArea.top(this@SettingsActivity) + UiKit.dp(this@SettingsActivity, 20f),
                UiKit.dp(this@SettingsActivity, 20f),
                SafeArea.bottom(this@SettingsActivity) + UiKit.dp(this@SettingsActivity, 28f)
            )
        }

        container.addView(UiKit.title(this, "设置"))
        container.addView(UiKit.body(this, "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"))

        scroll.addView(container)
        rootFrame.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        setContentView(rootFrame)

        UiKit.animateIn(container, this, 180L)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        while (container.childCount > 2) container.removeViewAt(2)

        val liveCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiKit.dp(this@SettingsActivity, 14f), UiKit.dp(this@SettingsActivity, 10f),
                UiKit.dp(this@SettingsActivity, 14f), UiKit.dp(this@SettingsActivity, 10f)
            )
            background = UiKit.roundedBg(
                Theme.BG_SURFACE,
                UiKit.dp(this@SettingsActivity, Theme.R12).toFloat(),
                Theme.SECONDARY_DEEP,
                UiKit.dp(this@SettingsActivity, 1f)
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiKit.dp(this@SettingsActivity, 18f)
            }
        }
        liveCard.addView(TextView(this).apply {
            text = "实时识别设置"
            setTextColor(Theme.ACCENT_ICE)
            textSize = 14f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        })

        liveCard.addView(UiKit.buildToggleRow(
            context = this,
            title = "是否开启采集",
            compact = false,
            getter = { OverlaySettings.drawMaster },
            onChanged = { checked ->
                OverlaySettings.drawMaster = checked
                if (checked) SkyChaserService.enableCapture(this) else SkyChaserService.disableCapture(this)
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(this)
                AppLogger.i("SettingsActivity", "采集开关 -> $checked")
            }
        ))

        liveCard.addView(UiKit.buildSliderRow(
            context = this,
            title = "采集帧率",
            min = 1f,
            max = 30f,
            current = OverlaySettings.captureFps.toFloat(),
            compact = false,
            format = { "${it.roundToInt()} fps" },
            onChange = {
                OverlaySettings.captureFps = it.roundToInt().coerceIn(1, 30)
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(this)
            }
        ))

        liveCard.addView(UiKit.buildSliderRow(
            context = this,
            title = "采集缩放",
            min = 0.2f,
            max = 1.0f,
            current = OverlaySettings.captureScale,
            compact = false,
            format = { String.format("%.2f", it) },
            onChange = {
                OverlaySettings.captureScale = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(this)
            }
        ))

        liveCard.addView(UiKit.buildSliderRow(
            context = this,
            title = "置信度阈值",
            min = 0.05f,
            max = 0.90f,
            current = OverlaySettings.confidence,
            compact = false,
            format = { String.format("%.2f", it) },
            onChange = {
                OverlaySettings.confidence = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(this)
            }
        ))

        liveCard.addView(UiKit.buildSliderRow(
            context = this,
            title = "IOU 阈值",
            min = 0.10f,
            max = 0.90f,
            current = OverlaySettings.iou,
            compact = false,
            format = { String.format("%.2f", it) },
            onChange = {
                OverlaySettings.iou = it
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(this)
            }
        ))

        liveCard.addView(UiKit.buildSliderRow(
            context = this,
            title = "面板不透明度",
            min = 0.60f,
            max = 1.0f,
            current = OverlaySettings.panelAlpha,
            compact = false,
            format = { "${(it * 100).roundToInt()}%" },
            onChange = {
                OverlaySettings.panelAlpha = it.coerceIn(0.60f, 1.0f)
                OverlaySettings.notifyChanged()
                OverlaySettings.saveAsync(this)
            }
        ))
        container.addView(liveCard)

        container.addView(UiKit.section(this, "权限管理"))
        val snap = PermissionChecker.snapshot(this)
        snap.toItems().forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, UiKit.dp(this@SettingsActivity, 10f), 0, UiKit.dp(this@SettingsActivity, 10f))
                setOnClickListener {
                    when (item.key) {
                        PermissionChecker.KEY_OVERLAY -> PermissionChecker.openOverlaySettings(this@SettingsActivity)
                        PermissionChecker.KEY_MEDIA_PROJECTION -> requestProjection()
                        PermissionChecker.KEY_NOTIFICATION -> PermissionChecker.openNotificationSettings(this@SettingsActivity)
                        PermissionChecker.KEY_BATTERY -> PermissionChecker.openBatteryOptimizationSettings(this@SettingsActivity)
                        PermissionChecker.KEY_ACCESSIBILITY -> PermissionChecker.openAccessibilitySettings(this@SettingsActivity)
                        PermissionChecker.KEY_STORAGE -> PermissionChecker.requestStoragePermission(this@SettingsActivity, 1002)
                    }
                }
            }
            row.addView(TextView(this).apply {
                text = item.title
                setTextColor(Theme.TEXT_PRIMARY)
                textSize = 14f
            })
            row.addView(TextView(this).apply {
                text = item.desc
                setTextColor(Theme.TEXT_SECONDARY)
                textSize = 12f
            })
            row.addView(TextView(this).apply {
                text = if (item.granted) "已授权" else "未授权"
                setTextColor(if (item.granted) Theme.SUCCESS else Theme.WARNING)
                textSize = 12f
            })
            container.addView(row)
        }

        val infoSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiKit.dp(this@SettingsActivity, 16f), 0, 0)
        }
        infoSection.addView(TextView(this).apply {
            text = "应用信息"
            setTextColor(Theme.ACCENT_ICE)
            textSize = 14f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        })

        val updateRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiKit.dp(this@SettingsActivity, 12f), 0, UiKit.dp(this@SettingsActivity, 12f))
            setOnClickListener { checkUpdate() }
        }
        updateRow.addView(TextView(this).apply {
            text = "检查更新"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 15f
        })
        updateStatus = TextView(this).apply {
            text = "点击检测"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 12f
        }
        updateRow.addView(updateStatus)
        infoSection.addView(updateRow)

        val githubRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiKit.dp(this@SettingsActivity, 12f), 0, UiKit.dp(this@SettingsActivity, 12f))
            setOnClickListener { openExternal("https://github.com/OneStarZero/SkyChaser") }
        }
        githubRow.addView(TextView(this).apply {
            text = "项目地址"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 15f
        })
        githubRow.addView(TextView(this).apply {
            text = "OneStarZero/SkyChaser"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 12f
        })
        infoSection.addView(githubRow)

        container.addView(infoSection)
    }

    private fun checkUpdate() {
        updateStatus.text = "检测中..."
        updateStatus.setTextColor(Theme.TEXT_SECONDARY)

        lifecycleScope.launch {
            when (val res = UpdateChecker.check(BuildConfig.VERSION_NAME)) {
                is UpdateResult.Success -> {
                    val info = res.info
                    if (info.hasUpdate) {
                        updateStatus.text = "发现新版本：${info.latestTag}"
                        updateStatus.setTextColor(Theme.WARNING)
                        showUpdateDialog(info)
                    } else {
                        updateStatus.text = "当前已是最新版本 (v${info.currentVersion})"
                        updateStatus.setTextColor(Theme.SUCCESS)
                    }
                }

                is UpdateResult.Error -> {
                    updateStatus.text = res.message
                    updateStatus.setTextColor(Theme.ERROR)
                }
            }
        }
    }

    private fun showUpdateDialog(info: com.sky.chaser.update.UpdateInfo) {
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("发现新版本 ${info.latestTag}")
            .setMessage(
                "当前版本：v${info.currentVersion}\n\n" +
                    (info.releaseNotes.ifBlank { "无更新说明" })
            )
            .setPositiveButton("前往下载") { _, _ ->
                openExternal(info.releaseUrl)
            }
            .setNegativeButton("稍后", null)
            .create()
        dialog.show()
    }

    private fun openExternal(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    private fun requestProjection() {
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mgr.createScreenCaptureIntent(), MainActivity.REQ_PROJECTION)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == MainActivity.REQ_PROJECTION) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                PermissionChecker.markMediaProjectionGranted(this, true)
                SkyChaserService.start(this)
                SkyChaserService.sendResult(this, resultCode, data)
            } else {
                PermissionChecker.markMediaProjectionGranted(this, false)
            }
        }
    }
}