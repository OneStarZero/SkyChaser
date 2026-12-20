package com.sky.chaser.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.sky.chaser.BuildConfig
import com.sky.chaser.R
import com.sky.chaser.permission.PermissionChecker
import com.sky.chaser.service.SkyChaserService

class MainActivity : AppCompatActivity() {

    private lateinit var permissionStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        permissionStatus = findViewById(R.id.main_permission_status)

        findViewById<Button>(R.id.main_btn_start).setOnClickListener {
            if (!PermissionChecker.canDrawOverlays(this)) {
                PermissionChecker.openOverlaySettings(this)
                return@setOnClickListener
            }
            requestMediaProjectionAndStart()
        }

        findViewById<Button>(R.id.main_btn_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        findViewById<TextView>(R.id.main_version).text =
            "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    }

    private fun requestMediaProjectionAndStart() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(manager.createScreenCaptureIntent(), REQ_MEDIA_PROJECTION)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_MEDIA_PROJECTION) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                PermissionChecker.markMediaProjectionGranted(this, true)
                // 只把授权结果交给服务保存，不自动开启采集
                SkyChaserService.start(this)
                SkyChaserService.sendCaptureResult(this, resultCode, data)
            } else {
                PermissionChecker.markMediaProjectionGranted(this, false)
                refreshPermissions()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun refreshPermissions() {
        val snapshot = PermissionChecker.snapshot(this)
        val missing = snapshot.toItems().filter { it.required && !it.granted }
        permissionStatus.text = if (missing.isEmpty()) {
            "权限就绪，可以启动"
        } else {
            "缺少必要权限: " + missing.joinToString("、") { it.title }
        }
    }

    companion object {
        const val REQ_MEDIA_PROJECTION = 1001
    }
}