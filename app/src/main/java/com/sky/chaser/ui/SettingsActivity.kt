package com.sky.chaser.ui

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.sky.chaser.BuildConfig
import com.sky.chaser.R
import com.sky.chaser.permission.PermissionChecker
import com.sky.chaser.permission.PermissionItem

/**
 * 设置页骨架：权限引导列表 + 版本信息。
 * 识别/追踪/显示样式等可调项后续按模块填充。
 */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<TextView>(R.id.settings_version).text =
            "版本 ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

        renderPermissionItems()
    }

    private fun renderPermissionItems() {
        val container = findViewById<LinearLayout>(R.id.settings_permission_container)
        container.removeAllViews()
        val snapshot = PermissionChecker.snapshot(this)

        snapshot.toItems().forEach { item ->
            container.addView(buildPermissionRow(item))
        }
    }

    private fun buildPermissionRow(item: PermissionItem): android.view.View {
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
                PermissionChecker.KEY_NOTIFICATION -> PermissionChecker.openNotificationSettings(this)
                PermissionChecker.KEY_BATTERY -> PermissionChecker.openBatteryOptimizationSettings(this)
                PermissionChecker.KEY_ACCESSIBILITY -> PermissionChecker.openAccessibilitySettings(this)
                PermissionChecker.KEY_STORAGE -> PermissionChecker.requestStoragePermission(this, 1002)
            }
        }
        return row
    }

    override fun onResume() {
        super.onResume()
        renderPermissionItems()
    }
}