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
class MainActivity : AppCompatActivity() {
    private lateinit var permStatus: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); window.decorView.setBackgroundColor(Theme.BG_DEEP)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(this@MainActivity, 20f), SafeArea.top(this@MainActivity) + UiKit.dp(this@MainActivity, 20f), UiKit.dp(this@MainActivity, 20f), SafeArea.bottom(this@MainActivity) + UiKit.dp(this@MainActivity, 20f))
        }
        root.addView(UiKit.title(this, "SkyChaser")); root.addView(UiKit.body(this, "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"))
        permStatus = UiKit.body(this, "权限检测中"); root.addView(permStatus, LinearLayout.LayoutParams(-1, -2).apply { topMargin = UiKit.dp(this@MainActivity, 16f) })
        val start = UiKit.primaryButton(this, "启动悬浮窗").apply { setOnClickListener { if (!PermissionChecker.canDrawOverlays(this@MainActivity)) { PermissionChecker.openOverlaySettings(this@MainActivity); return@setOnClickListener }; requestProjection() } }
        root.addView(start, LinearLayout.LayoutParams(-1, UiKit.dp(this@MainActivity, 48f)).apply { topMargin = UiKit.dp(this@MainActivity, 24f) })
        val settings = UiKit.secondaryButton(this, "设置").apply { setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) } }
        root.addView(settings, LinearLayout.LayoutParams(-1, UiKit.dp(this@MainActivity, 48f)).apply { topMargin = UiKit.dp(this@MainActivity, 12f) })
        setContentView(ScrollView(this).apply { setBackgroundColor(Theme.BG_DEEP); addView(root) })
    }
    private fun requestProjection() { val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager; @Suppress("DEPRECATION") startActivityForResult(mgr.createScreenCaptureIntent(), REQ_PROJECTION) }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PROJECTION) { if (resultCode == Activity.RESULT_OK && data != null) { PermissionChecker.markMediaProjectionGranted(this, true); SkyChaserService.start(this); SkyChaserService.sendResult(this, resultCode, data) } else { PermissionChecker.markMediaProjectionGranted(this, false); refresh() } }
    }
    override fun onResume() { super.onResume(); refresh() }
    private fun refresh() { val snap = PermissionChecker.snapshot(this); val missing = snap.toItems().filter { it.required && !it.granted }; permStatus.text = if (missing.isEmpty()) "权限就绪，可以启动" else "缺少必要权限: " + missing.joinToString("、") { it.title } }
    companion object { const val REQ_PROJECTION = 1001 }
}
