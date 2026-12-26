package com.sky.chaser.ui
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.sky.chaser.BuildConfig
import com.sky.chaser.core.SafeArea
import com.sky.chaser.core.Theme
import com.sky.chaser.core.UiKit
import com.sky.chaser.permission.PermissionChecker
import com.sky.chaser.service.SkyChaserService
class SettingsActivity : AppCompatActivity() {
    private lateinit var container: LinearLayout
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); window.decorView.setBackgroundColor(Theme.BG_DEEP)
        container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(UiKit.dp(this@SettingsActivity, 20f), SafeArea.top(this@SettingsActivity) + UiKit.dp(this@SettingsActivity, 20f), UiKit.dp(this@SettingsActivity, 20f), SafeArea.bottom(this@SettingsActivity) + UiKit.dp(this@SettingsActivity, 20f)) }
        container.addView(UiKit.title(this, "设置")); container.addView(UiKit.body(this, "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")); container.addView(UiKit.section(this, "权限管理"))
        setContentView(ScrollView(this).apply { setBackgroundColor(Theme.BG_DEEP); addView(container) })
    }
    override fun onResume() { super.onResume(); render() }
    private fun render() {
        while (container.childCount > 3) container.removeViewAt(3)
        val snap = PermissionChecker.snapshot(this)
        snap.toItems().forEach { item ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, UiKit.dp(this@SettingsActivity, 12f), 0, UiKit.dp(this@SettingsActivity, 12f))
                setOnClickListener { when (item.key) {
                    PermissionChecker.KEY_OVERLAY -> PermissionChecker.openOverlaySettings(this@SettingsActivity)
                    PermissionChecker.KEY_MEDIA_PROJECTION -> requestProjection()
                    PermissionChecker.KEY_NOTIFICATION -> PermissionChecker.openNotificationSettings(this@SettingsActivity)
                    PermissionChecker.KEY_BATTERY -> PermissionChecker.openBatteryOptimizationSettings(this@SettingsActivity)
                    PermissionChecker.KEY_ACCESSIBILITY -> PermissionChecker.openAccessibilitySettings(this@SettingsActivity)
                    PermissionChecker.KEY_STORAGE -> PermissionChecker.requestStoragePermission(this@SettingsActivity, 1002)
                } } }
            row.addView(TextView(this).apply { text = item.title; setTextColor(Theme.TEXT_PRIMARY); textSize = 15f })
            row.addView(TextView(this).apply { text = item.desc; setTextColor(Theme.TEXT_SECONDARY); textSize = 12f })
            row.addView(TextView(this).apply { text = if (item.granted) "已授权" else "未授权"; setTextColor(if (item.granted) Theme.SUCCESS else Theme.WARNING); textSize = 12f })
            container.addView(row)
        }
    }
    private fun requestProjection() { val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager; @Suppress("DEPRECATION") startActivityForResult(mgr.createScreenCaptureIntent(), MainActivity.REQ_PROJECTION) }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == MainActivity.REQ_PROJECTION) { if (resultCode == Activity.RESULT_OK && data != null) { PermissionChecker.markMediaProjectionGranted(this, true); SkyChaserService.start(this); SkyChaserService.sendResult(this, resultCode, data) } else PermissionChecker.markMediaProjectionGranted(this, false) }
    }
}
