package com.sky.chaser.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object PermissionChecker {

    const val KEY_OVERLAY = "overlay"
    const val KEY_MEDIA_PROJECTION = "media_projection"
    const val KEY_NOTIFICATION = "notification"
    const val KEY_ACCESSIBILITY = "accessibility"

    const val PREFS_NAME = "sky_chaser_prefs"
    const val KEY_MEDIA_PROJECTION_GRANTED = "media_projection_granted"

    fun snapshot(context: Context): PermissionSnapshot {
        return PermissionSnapshot(
            overlay = canDrawOverlays(context),
            mediaProjection = hasMediaProjectionConsent(context),
            notification = hasNotificationPermission(context),
            accessibility = isAccessibilityServiceEnabled(context)
        )
    }

    fun canDrawOverlays(c: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(c) else true

    fun hasMediaProjectionConsent(c: Context): Boolean =
        c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_MEDIA_PROJECTION_GRANTED, false)

    fun markMediaProjectionGranted(c: Context, granted: Boolean) {
        c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_MEDIA_PROJECTION_GRANTED, granted)
            .apply()
    }

    fun hasNotificationPermission(c: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                c,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(c).areNotificationsEnabled()
        }

    fun isAccessibilityServiceEnabled(c: Context): Boolean {
        val expected = "${c.packageName}/com.sky.chaser.gesture.SkyAccessibilityService"
        val enabled = Settings.Secure.getString(
            c.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun openOverlaySettings(c: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${c.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(intent)
    }

    fun openNotificationSettings(c: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        c.startActivity(intent)
    }

    fun openAccessibilitySettings(c: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(intent)
    }
}