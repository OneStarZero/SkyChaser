package com.sky.chaser.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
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
                SafeArea.top(this@SettingsActivity) + UiKit.dp(this@SettingsActivity, 16f),
                UiKit.dp(this@SettingsActivity, 20f),
                SafeArea.bottom(this@SettingsActivity) + UiKit.dp(this@SettingsActivity, 28f)
            )
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = TextView(this).apply {
            text = "‹ 返回"
            setTextColor(Theme.ACCENT_ICE)
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(
                0,
                UiKit.dp(this@SettingsActivity, 4f),
                UiKit.dp(this@SettingsActivity, 14f),
                UiKit.dp(this@SettingsActivity, 4f)
            )
            isClickable = true
            setOnClickListener { finish() }
            UiKit.pressScale(this)
        }
        topRow.addView(back)
        topRow.addView(UiKit.title(this, "设置"), LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ))
        container.addView(topRow)
        container.addView(UiKit.body(this, "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"))

        scroll.addView(container)
        rootFrame.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        setContentView(rootFrame)

        UiKit.animateIn(container, this, 200L)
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
                        PermissionChecker.KEY_BATTERY -> PermissionChecker.openBatteryOptimizationSettings(this@SettingsActivity)
                    }
                }
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this).apply {
                text = item.title
                setTextColor(Theme.TEXT_PRIMARY)
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            })
            textCol.addView(TextView(this).apply {
                text = item.desc
                setTextColor(Theme.TEXT_SECONDARY)
                textSize = 12f
                setPadding(0, UiKit.dp(this@SettingsActivity, 3f), 0, 0)
            })
            row.addView(textCol)

            val pill = UiKit.pill(
                this,
                if (item.granted) "已授权" else "未授权",
                if (item.granted) Theme.SUCCESS else Theme.WARNING
            )
            row.addView(pill, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = UiKit.dp(this@SettingsActivity, 8f)
            })
            card.addView(row)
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
            container.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiKit.dp(this@SettingsActivity, 8f)
            })
        } else {
            val hint = UiKit.card(this)
            val hintRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            hintRow.addView(TextView(this).apply {
                text = "当前模型"
                setTextColor(Theme.TEXT_SECONDARY)
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            hintRow.addView(
                UiKit.pill(this, "TFLite ${effectiveTflite(models)}", Theme.ACCENT_ICE),
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = UiKit.dp(this@SettingsActivity, 6f)
                }
            )
            hintRow.addView(UiKit.pill(this, "NCNN ${effectiveNcnn(models)}", Theme.SUCCESS))
            hint.addView(hintRow)
            hint.addView(TextView(this).apply {
                text = "切换后重新开启悬浮窗生效"
                setTextColor(Theme.TEXT_SECONDARY)
                textSize = 12f
                setPadding(0, UiKit.dp(this@SettingsActivity, 7f), 0, 0)
            })
            container.addView(hint, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiKit.dp(this@SettingsActivity, 6f)
            })

            models.forEach { m ->
                val card = UiKit.card(this)
                val titleRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                titleRow.addView(TextView(this).apply {
                    text = "OneStar YOLOv8n · ${m.category}"
                    setTextColor(Theme.ACCENT_ICE)
                    textSize = 14f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                val tfliteSelected = m.tfliteAsset != null &&
                    m.category.equals(effectiveTflite(models), ignoreCase = true)
                val ncnnSelected = m.ncnnParamAsset != null && m.ncnnBinAsset != null &&
                    m.category.equals(effectiveNcnn(models), ignoreCase = true)
                if (tfliteSelected || ncnnSelected) {
                    titleRow.addView(UiKit.pill(
                        this,
                        when {
                            tfliteSelected && ncnnSelected -> "双引擎当前"
                            tfliteSelected -> "TFLite 当前"
                            else -> "NCNN 当前"
                        },
                        Theme.SUCCESS
                    ))
                }
                card.addView(titleRow)

                card.addView(TextView(this).apply {
                    text = ModelAssets.categoryDescription(m.category)
                    setTextColor(Theme.TEXT_SECONDARY)
                    textSize = 12f
                    setPadding(0, UiKit.dp(this@SettingsActivity, 5f), 0, 0)
                })

                if (m.tfliteAsset != null) {
                    card.addView(TextView(this).apply {
                        text = "TFLite：${m.tfliteAsset}（${ModelAssets.formatSize(m.tfliteBytes)}）"
                        setTextColor(Theme.TEXT_PRIMARY)
                        textSize = 12f
                        setPadding(0, UiKit.dp(this@SettingsActivity, 7f), 0, 0)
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
                    val btn = if (tfliteSelected) {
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
                    val btn = if (ncnnSelected) {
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
        val clearCard = UiKit.card(this).apply {
            setOnClickListener { clearCaches() }
        }
        clearCard.addView(TextView(this).apply {
            text = "清除缓存"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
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
        val updateCard = UiKit.card(this).apply {
            setOnClickListener { checkUpdate() }
        }
        updateCard.addView(TextView(this).apply {
            text = "检查更新"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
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
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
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
            UiKit.showMessageDialog(this, "已清理", "缓存与检测日志已清除。")
        } catch (t: Throwable) {
            AppLogger.e("SettingsActivity", "清除缓存失败: ${t.message}")
            UiKit.showMessageDialog(this, "清理失败", t.message ?: "未知错误")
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
