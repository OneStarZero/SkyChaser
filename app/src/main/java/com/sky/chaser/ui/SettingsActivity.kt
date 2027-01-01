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
import com.sky.chaser.BuildConfig
import com.sky.chaser.R
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.FurryBackgroundView
import com.sky.chaser.core.ModelPicker
import com.sky.chaser.core.ModelRegistry
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.core.SafeArea
import com.sky.chaser.core.SkyDialog
import com.sky.chaser.core.Theme
import com.sky.chaser.core.UiKit
import com.sky.chaser.permission.PermissionChecker
import com.sky.chaser.service.SkyChaserService
import com.sky.chaser.update.UpdateChecker
import com.sky.chaser.update.UpdateInstaller
import com.sky.chaser.update.UpdateResult
import java.io.File

class SettingsActivity : Activity() {

    private lateinit var container: LinearLayout
    private lateinit var updateStatus: TextView
    private var checking = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.init(applicationContext)
        AppLogger.i("SettingsActivity", "onCreate")
        window.decorView.setBackgroundColor(Theme.BG_DEEP)
        OverlaySettings.init(applicationContext)
        ModelRegistry.load(applicationContext, force = true)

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

        // 模型管理
        container.addView(UiKit.section(this, "模型管理"))
        val spec = ModelRegistry.findById(OverlaySettings.activeModelId)
        val modelCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiKit.dp(this@SettingsActivity, 10f), 0, UiKit.dp(this@SettingsActivity, 10f))
            isClickable = true
            setOnClickListener {
                ModelPicker.show(this@SettingsActivity, isOverlay = false) {
                    render()
                }
            }
        }
        modelCard.addView(TextView(this).apply {
            text = if (spec != null) "当前模型：${spec.displayName}" else "当前模型：未选择"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 14f
        })
        modelCard.addView(TextView(this).apply {
            text = if (spec != null) "点击切换" else "点击选择"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 12f
        })
        container.addView(modelCard)

        // 权限管理
        container.addView(UiKit.section(this, "权限管理"))
        val snap = PermissionChecker.snapshot(this)
        snap.toItems().forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, UiKit.dp(this@SettingsActivity, 10f), 0, UiKit.dp(this@SettingsActivity, 10f))
                isClickable = true
                setOnClickListener {
                    when (item.key) {
                        PermissionChecker.KEY_OVERLAY -> PermissionChecker.openOverlaySettings(this@SettingsActivity)
                        PermissionChecker.KEY_MEDIA_PROJECTION -> requestProjection()
                        PermissionChecker.KEY_NOTIFICATION -> PermissionChecker.openNotificationSettings(this@SettingsActivity)
                        PermissionChecker.KEY_ACCESSIBILITY -> PermissionChecker.openAccessibilitySettings(this@SettingsActivity)
                    }
                }
            }
            row.addView(TextView(this).apply {
                text = item.title
                setTextColor(Theme.TEXT_PRIMARY)
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = if (item.granted) "已授权" else "去开启"
                setTextColor(if (item.granted) Theme.SUCCESS else Theme.WARNING)
                textSize = 12f
            })
            container.addView(row)
        }

        // 维护
        container.addView(UiKit.section(this, "维护"))
        val clearRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiKit.dp(this@SettingsActivity, 10f), 0, UiKit.dp(this@SettingsActivity, 10f))
            isClickable = true
            setOnClickListener { clearCaches() }
        }
        clearRow.addView(TextView(this).apply {
            text = "清除缓存"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        container.addView(clearRow)

        // 应用信息
        container.addView(UiKit.section(this, "应用信息"))
        val updateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiKit.dp(this@SettingsActivity, 10f), 0, UiKit.dp(this@SettingsActivity, 10f))
            isClickable = true
            setOnClickListener { checkUpdateAndShow() }
        }
        updateRow.addView(TextView(this).apply {
            text = "检查更新"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        updateStatus = TextView(this).apply {
            text = "点击检测"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 12f
        }
        updateRow.addView(updateStatus)
        container.addView(updateRow)

        val githubRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, UiKit.dp(this@SettingsActivity, 10f), 0, UiKit.dp(this@SettingsActivity, 10f))
            isClickable = true
            setOnClickListener { openExternal("https://github.com/OneStarZero/SkyChaser") }
        }
        githubRow.addView(TextView(this).apply {
            text = "项目地址"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        githubRow.addView(TextView(this).apply {
            text = "GitHub"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 12f
        })
        container.addView(githubRow)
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
            AppLogger.e("SettingsActivity", "清除缓存失败", t)
        }
    }

    private fun checkUpdateAndShow() {
        if (checking) return
        checking = true
        updateStatus.text = "检测中..."
        updateStatus.setTextColor(Theme.TEXT_SECONDARY)
        Thread {
            val res = UpdateChecker.checkList(BuildConfig.VERSION_NAME)
            runOnUiThread {
                checking = false
                updateStatus.text = "点击检测"
                updateStatus.setTextColor(Theme.TEXT_SECONDARY)
                when (res) {
                    is UpdateResult.Success -> {
                        val info = res.info
                        if (info.hasUpdate) {
                            showUpdateDialog(info)
                        } else {
                            SkyDialog.show(
                                this,
                                "已是最新版本",
                                message = "当前版本 v${info.currentVersion}",
                                positive = "知道了"
                            )
                        }
                    }
                    is UpdateResult.Error -> {
                        SkyDialog.show(
                            this,
                            "更新检测失败",
                            message = res.message,
                            positive = "知道了"
                        )
                    }
                }
            }
        }.start()
    }

    private fun showUpdateDialog(info: com.sky.chaser.update.UpdateInfo) {
        val dialog = android.app.Dialog(this)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiKit.dp(this@SettingsActivity, 16f), UiKit.dp(this@SettingsActivity, 14f),
                UiKit.dp(this@SettingsActivity, 16f), UiKit.dp(this@SettingsActivity, 12f)
            )
            background = UiKit.roundedBg(
                Theme.BG_SURFACE,
                UiKit.dp(this@SettingsActivity, Theme.R14).toFloat(),
                Theme.SECONDARY_DEEP,
                UiKit.dp(this@SettingsActivity, 1f)
            )
        }

        root.addView(TextView(this).apply {
            text = "发现新版本 ${info.latestTag}"
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 16f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        })

        root.addView(TextView(this).apply {
            text = "当前版本 v${info.currentVersion}"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 12f
            setPadding(0, UiKit.dp(this@SettingsActivity, 4f), 0, 0)
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiKit.dp(this@SettingsActivity, 160f)
            )
            isVerticalScrollBarEnabled = true
            scrollBarStyle = ScrollView.SCROLLBARS_INSIDE_INSET
            setPadding(0, UiKit.dp(this@SettingsActivity, 8f), 0, UiKit.dp(this@SettingsActivity, 8f))
        }
        scroll.addView(TextView(this).apply {
            text = info.releaseNotes.ifBlank { "无更新说明" }
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 13f
            setLineSpacing(UiKit.dp(this@SettingsActivity, 2f).toFloat(), 1f)
        })
        root.addView(scroll)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, UiKit.dp(this@SettingsActivity, 10f), 0, 0)
        }

        btnRow.addView(TextView(this).apply {
            text = "取消"
            setTextColor(Theme.TEXT_SECONDARY)
            textSize = 13f
            setPadding(UiKit.dp(this@SettingsActivity, 10f), UiKit.dp(this@SettingsActivity, 8f), UiKit.dp(this@SettingsActivity, 10f), UiKit.dp(this@SettingsActivity, 8f))
            isClickable = true
            setOnClickListener { dialog.dismiss() }
        })

        btnRow.addView(TextView(this).apply {
            text = "从镜像更新"
            setTextColor(Theme.ACCENT_ICE)
            textSize = 13f
            setPadding(UiKit.dp(this@SettingsActivity, 10f), UiKit.dp(this@SettingsActivity, 8f), UiKit.dp(this@SettingsActivity, 10f), UiKit.dp(this@SettingsActivity, 8f))
            isClickable = true
            setOnClickListener {
                dialog.dismiss()
                startDownload(info, useMirror = true)
            }
        })

        btnRow.addView(TextView(this).apply {
            text = "更新"
            setTextColor(Theme.BG_DEEP)
            textSize = 13f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
            setPadding(UiKit.dp(this@SettingsActivity, 14f), UiKit.dp(this@SettingsActivity, 8f), UiKit.dp(this@SettingsActivity, 14f), UiKit.dp(this@SettingsActivity, 8f))
            background = UiKit.roundedBg(Theme.ACCENT_ICE, UiKit.dp(this@SettingsActivity, Theme.R8).toFloat())
            isClickable = true
            setOnClickListener {
                dialog.dismiss()
                startDownload(info, useMirror = false)
            }
        })

        root.addView(btnRow)

        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.let { w ->
            w.setBackgroundDrawableResource(android.R.color.transparent)
            val dm = resources.displayMetrics
            w.setLayout(
                (dm.widthPixels * 0.86f).toInt().coerceAtMost(UiKit.dp(this@SettingsActivity, 340f)),
                android.view.WindowManager.LayoutParams.WRAP_CONTENT
            )
            w.setGravity(android.view.Gravity.CENTER)
        }
        dialog.show()
    }

    private fun startDownload(info: com.sky.chaser.update.UpdateInfo, useMirror: Boolean) {
        val asset = info.assets.firstOrNull { it.name.endsWith(".apk", true) }
        if (asset == null) {
            openExternal(if (useMirror) info.releaseUrl else info.releaseUrl)
            return
        }
        if (!UpdateInstaller.canInstallPackages(this)) {
            SkyDialog.show(
                this,
                "需要安装权限",
                message = "请允许从本应用安装未知来源应用，然后重新点击更新。",
                positive = "去授权",
                onPositive = { UpdateInstaller.openInstallPermissionSettings(this) },
                negative = "取消"
            )
            return
        }

        val target = File(cacheDir, "update.apk")
        if (target.exists()) target.delete()

        val dialog = android.app.Dialog(this)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiKit.dp(this@SettingsActivity, 16f), UiKit.dp(this@SettingsActivity, 14f),
                UiKit.dp(this@SettingsActivity, 16f), UiKit.dp(this@SettingsActivity, 14f)
            )
            background = UiKit.roundedBg(
                Theme.BG_SURFACE,
                UiKit.dp(this@SettingsActivity, Theme.R14).toFloat(),
                Theme.SECONDARY_DEEP,
                UiKit.dp(this@SettingsActivity, 1f)
            )
        }
        val status = TextView(this).apply {
            text = "正在下载..."
            setTextColor(Theme.TEXT_PRIMARY)
            textSize = 14f
        }
        root.addView(status)
        dialog.setContentView(root)
        dialog.setCancelable(false)
        dialog.show()

        val downloadUrl = if (useMirror) {
            asset.downloadUrl.replace("github.com", "ghproxy.net/https://github.com")
        } else {
            asset.downloadUrl
        }

        Thread {
            val ok = UpdateInstaller.downloadToFile(downloadUrl, target) { done, total ->
                runOnUiThread {
                    if (total > 0) {
                        val pct = (done * 100 / total).toInt()
                        status.text = "正在下载... $pct%"
                    } else {
                        status.text = "正在下载... ${done / 1024}KB"
                    }
                }
            }
            runOnUiThread {
                dialog.dismiss()
                if (ok && target.exists() && target.length() > 0) {
                    UpdateInstaller.installApk(this, target)
                } else {
                    SkyDialog.show(
                        this,
                        "下载失败",
                        message = "可尝试从镜像更新，或用浏览器打开 Release 页面。",
                        positive = "打开网页",
                        onPositive = { openExternal(info.releaseUrl) },
                        negative = "取消"
                    )
                }
            }
        }.start()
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
            if (resultCode == RESULT_OK && data != null) {
                PermissionChecker.markMediaProjectionGranted(this, true)
                // 只记录授权，不自动启动悬浮窗和采集
                SkyChaserService.sendResult(this, resultCode, data)
            } else {
                PermissionChecker.markMediaProjectionGranted(this, false)
            }
        }
    }
}