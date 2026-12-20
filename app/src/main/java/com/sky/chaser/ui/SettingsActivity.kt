package com.sky.chaser.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.sky.chaser.BuildConfig
import com.sky.chaser.R
import com.sky.chaser.permission.PermissionChecker
import com.sky.chaser.permission.PermissionItem
import com.sky.chaser.service.SkyChaserService

class SettingsActivity : AppCompatActivity() {

    private lateinit var permissionContainer: LinearLayout
    private lateinit var versionView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        permissionContainer = findViewById(R.id.settings_permission_container)
        versionView = findViewById(R.id.settings_version)

        versionView.text =
            "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

        renderPermissionItems()
    }

    private fun renderPermissionItems() {
        permissionContainer.removeAllViews()
        val snapshot = PermissionChecker.snapshot(this)

        snapshot.toItems().forEach { item ->
            permissionContainer.addView(buildPermissionRow(item))
        }
    }

    private fun buildPermissionRow(item: PermissionItem): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 16, 0, 16)
        }

        val title = TextView(this).apply {
            text = item.title
            setTextColor(getColor(R.color.text_primary))
            textSize = 15f
        }
        val desc = TextView(this).apply {
            text = item.description
            setTextColor(getColor(R.color.text_secondary))
            textSize = 12f
        }
        val status = TextView(this).apply {
            text = if (item.granted) "已授权" else "未授权"
            setTextColor(
                getColor(if (item.granted) R.color.status_success else R.color.status_warning)
            )
            textSize = 12f
        }

        row.addView(title)
        row.addView(desc)
        row.addView(status)

        row.setOnClickListener {
            when (item.key) {
                PermissionChecker.KEY_OVERLAY -> PermissionChecker.openOverlaySettings(this)
                PermissionChecker.KEY_MEDIA_PROJECTION -> requestMediaProjection()
                PermissionChecker.KEY_NOTIFICATION -> PermissionChecker.openNotificationSettings(this)
                PermissionChecker.KEY_BATTERY -> PermissionChecker.openBatteryOptimizationSettings(this)
                PermissionChecker.KEY_ACCESSIBILITY -> PermissionChecker.openAccessibilitySettings(this)
                PermissionChecker.KEY_STORAGE -> PermissionChecker.requestStoragePermission(this, 1002)
            }
        }
        return row
    }

    private fun requestMediaProjection() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(manager.createScreenCaptureIntent(), MainActivity.REQ_MEDIA_PROJECTION)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == MainActivity.REQ_MEDIA_PROJECTION) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                PermissionChecker.markMediaProjectionGranted(this, true)
                SkyChaserService.start(this)
                SkyChaserService.sendCaptureResult(this, resultCode, data)
            } else {
                PermissionChecker.markMediaProjectionGranted(this, false)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        renderPermissionItems()
    }
}