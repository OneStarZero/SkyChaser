package com.sky.chaser.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.sky.chaser.BuildConfig
import com.sky.chaser.capture.ModelAssets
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
import java.io.File

class SettingsActivity : Activity() {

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
            isVerticalScrollBarEnabled = false
            overScrollMode = ScrollView.OVER_SCROLL_NEVER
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

        // 权限
        container.addView(UiKit.section(this, "权限管理"))
        val snap = PermissionChecker.snapshot(this)
        snap.toItems().forEach { item ->
            val card = UiKit.card(this).apply {
                setOnClickListener {
                    when (item.key) {
                        PermissionChecker.KEY_OVERLAY -> PermissionChecker.openOverlaySettings(this@SettingsActivity)
                        PermissionChecker.KEY_MEDIA_PROJECTION -> requestProjection()
                        PermissionChecker.KEY_NOTIFICATION -> PermissionChecker.openNotificationSettings(this@SettingsActivity)
                        PermissionChecker.KEY_ACCESSIBILITY -> PermissionChecker.openAccessibilitySettings(this@SettingsActivity)
                    }
                }
            }
            card.addView(TextView(this).apply {
                text = item.title
                setTextColor(Theme.TEXT_PRIMARY)
                textSize = 14f
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
            })
            card.addView(TextView(this).apply {
                text = item.desc
                setTextColor(Theme.TEXT_SECONDARY)
                textSize = 12f
                setPadding(0, UiKit.dp(this@SettingsActivity, 3f), 0, 0)
            })
            card.addView(TextView(this).apply {
                text = if (item.granted) "已授权" else "未授权"
                setTextColor(if (item.granted) Theme.SUCCESS else Theme.WARNING)
                textSize = 12f
                setPadding(0, UiKit.dp(this@SettingsActivity, 4f), 0, 0)
            })
            container.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiKit.dp(this@SettingsActivity, 8f)
            })
        }

        // 模型
        container.addView(UiKit.section(this, "可用模型"))
        val models = ModelAssets.listModels(this)
        if (models.isEmpty()) {
            val card = UiKit.card(this)
            card.addView(TextView(this).apply {
                text = "assets 中未找到 OneStar_YOLOv8n_SkyFurryChase_* 模型文件"
                setTextColor(Theme.WARNING)
                textSize = 13f
            })
            container.addView(card)
        } else {
            val hint = UiKit.card(this)
            hint.addView(TextView(this).apply {
                text = "TFLite 当前：${effectiveTflite(models)}\nNCNN 当前：${effectiveNcnn(models)}\n切换后重新开启悬浮窗生效"
                setTextColor(Theme.TEXT_SECONDARY)
                textSize = 12f
                setLineSpacing(UiKit.dp(this@SettingsActivity, 2f).toFloat(), 1f)
            })
            container.addView(hint, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiKit.dp(this@SettingsActivity, 6f)
            })

            models.forEach { m ->
                val card = UiKit.card(this)
                card.addView(TextView(this).apply {
                    text = "OneStar YOLOv8n · ${m.category}"
                    setTextColor(Theme.ACCENT_ICE)
                    textSize = 14f
                    typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
                })
                card.addView(TextView(this).apply {
                    text = ModelAssets.categoryDescription(m.category)
                    setTextColor(Theme.TEXT_SECONDARY)
                    textSize = 12f
                    setPadding(0, UiKit.dp(this@SettingsActivity, 4f), 0, 0)
                })

                if (m.tfliteAsset != null) {
                    card.addView(TextView(this).apply {
                        text = "TFLite：${m.tfliteAsset}（${ModelAssets.formatSize(m.tfliteBytes)}）"
                        setTextColor(Theme.TEXT_PRIMARY)
                        textSize = 12f
                        setPadding(0, UiKit.dp(this@SettingsActivity, 6f), 0, 0)
                    })
                }
                if (m.ncnnParamAsset != null && m.ncnnBinAsset != null) {
                    card.addView(TextView(this).apply {
                        text = "NCNN：${m.ncnnParamAsset} + ${m.ncnnBinAsset}（${ModelAssets.formatSize(m.ncnnBytes)}）"
                        setTextColor(Theme.TEXT_PRIMARY)
                        textSize = 12f
                        setPadding(0, UiKit.dp(this@SettingsActivity, 4f), 0, 0)
                    })
                }

                val btnRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                if (m.tfliteAsset != null) {
                    val selected = m.category.equals(effectiveTflite(models), ignoreCase = true)
                    val btn = if (selected) {
                        UiKit.primaryButton(this, "TFLite 已选")
                    } else {
                        UiKit.secondaryButton(this, "使用 TFLite").apply {
                            setOnClickListener {
                                OverlaySettings.tfliteModel = m.category
                                OverlaySettings.notifyChanged()
                                OverlaySettings.saveAsync(this@SettingsActivity)
                                render()
                            }
                        }
                    }
                    btnRow.addView(btn, LinearLayout.LayoutParams(0, UiKit.dp(this@SettingsActivity, 38f), 1f).apply {
                        marginEnd = if (m.ncnnParamAsset != null) UiKit.dp(this@SettingsActivity, 8f) else 0
                    })
                }

                if (m.ncnnParamAsset != null && m.ncnnBinAsset != null) {
                    val selected = m.category.equals(effectiveNcnn(models), ignoreCase = true)
                    val btn = if (selected) {
                        UiKit.primaryButton(this, "NCNN 已选")
                    } else {
                        UiKit.secondaryButton(this, "使用 NCNN").apply {
                            setOnClickListener {
                                OverlaySettings.ncnnModel = m.category
                                OverlaySettings.notifyChanged()
                                OverlaySettings.saveAsync(this@SettingsActivity)
                                render()
                            }
                        }
                    }
                    btnRow.addView(btn, LinearLayout.LayoutParams(0, UiKit.dp(this@SettingsActivity, 38f), 1f))
                }

                if (btnRow.childCount > 0) {
                    card.addView(btnRow, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = UiKit.dp(this@SettingsActivity, 10f)
                    })
                }
                container.addView(card, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = UiKit.dp(this@SettingsActivity, 10f)
                })
            }
        }

        // 维护
        container.addView(UiKit.section(this, "维护"))
        val clearCard = UiKit.card(this).apply { setOnClickListener { clearCaches() } }
        clearCard.addView(TextView(this).apply {
            text = "清除缓存"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 14f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        })
        clearCard.addView(TextView(this).apply {
            text = "清理检测日志、临时文件，不影响设置和内置模型"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 12f
            setPadding(0, UiKit.dp(this@SettingsActivity, 3f), 0, 0)
        })
        container.addView(clearCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = UiKit.dp(this@SettingsActivity, 8f)
        })

        // 应用信息
        container.addView(UiKit.section(this, "应用信息"))
        val updateCard = UiKit.card(this).apply { setOnClickListener { checkUpdate() } }
        updateCard.addView(TextView(this).apply {
            text = "检查更新"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 14f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        })
        updateStatus = TextView(this).apply {
            text = "点击检测"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 12f
            setPadding(0, UiKit.dp(this@SettingsActivity, 3f), 0, 0)
        }
        updateCard.addView(updateStatus)
        container.addView(updateCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = UiKit.dp(this@SettingsActivity, 8f)
        })

        val githubCard = UiKit.card(this).apply {
            setOnClickListener { openExternal("https://github.com/OneStarZero/SkyChaser") }
        }
        githubCard.addView(TextView(this).apply {
            text = "项目地址"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 14f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        })
        githubCard.addView(TextView(this).apply {
            text = "OneStarZero/SkyChaser"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 12f
            setPadding(0, UiKit.dp(this@SettingsActivity, 3f), 0, 0)
        })
        container.addView(githubCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = UiKit.dp(this@SettingsActivity, 8f)
        })
    }

    private fun effectiveTflite(models: List<ModelAssets.ModelDetail>): String {
        val pref = OverlaySettings.tfliteModel
        if (pref.isNotBlank() && models.any { it.tfliteAsset != null && it.category.equals(pref, true) }) {
            return pref.uppercase()
        }
        return models.firstOrNull { it.tfliteAsset != null }?.category ?: "无"
    }

    private fun effectiveNcnn(models: List<ModelAssets.ModelDetail>): String {
        val pref = OverlaySettings.ncnnModel
        if (pref.isNotBlank() && models.any { it.ncnnParamAsset != null && it.category.equals(pref, true) }) {
            return pref.uppercase()
        }
        return models.firstOrNull { it.ncnnParamAsset != null && it.ncnnBinAsset != null }?.category ?: "无"
    }

    private fun clearCaches() {
        try {
            val base = getExternalFilesDir(null) ?: filesDir
            val logDir = File(base, "SkyFurryChaser")
            if (logDir.exists()) logDir.listFiles()?.forEach { it.delete() }
            cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            AppLogger.i("SettingsActivity", "已清除缓存")
            AppLogger.init(applicationContext)
        } catch (t: Throwable) {
            AppLogger.e("SettingsActivity", "清除缓存失败: ${t.message}")
        }
    }

    private fun checkUpdate() {
        updateStatus.text = "检测中..."
        updateStatus.setTextColor(Theme.TEXT_SECONDARY)
        Thread {
            val res = UpdateChecker.check(BuildConfig.VERSION_NAME)
            runOnUiThread {
                when (res) {
                    is UpdateResult.Success -> {
                        val info = res.info
                        if (info.hasUpdate) {
                            updateStatus.text = "发现新版本：${info.latestTag}"
                            updateStatus.setTextColor(Theme.WARNING)
                            UiKit.showConfirmDialog(
                                this@SettingsActivity,
                                "发现新版本 ${info.latestTag}",
                                "当前版本：v${info.currentVersion}\n\n${info.releaseNotes.ifBlank { "无更新说明" }}",
                                "前往下载"
                            ) {
                                openExternal(info.releaseUrl)
                            }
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
        }.start()
    }

    private fun openExternal(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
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
            if (resultCode == RESULT_OK && data != null) {
                PermissionChecker.markMediaProjectionGranted(this, true)
                SkyChaserService.start(this)
                SkyChaserService.sendResult(this, resultCode, data)
            } else {
                PermissionChecker.markMediaProjectionGranted(this, false)
            }
        }
    }
}
