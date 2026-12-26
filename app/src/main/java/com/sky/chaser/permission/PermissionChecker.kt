package com.sky.chaser.permission
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
object PermissionChecker {
    const val KEY_OVERLAY = "overlay"; const val KEY_MEDIA_PROJECTION = "media_projection"
    const val KEY_NOTIFICATION = "notification"; const val KEY_STORAGE = "storage"
    const val KEY_BATTERY = "battery"; const val KEY_ACCESSIBILITY = "accessibility"
    const val PREFS_NAME = "sky_chaser_prefs"; const val KEY_MEDIA_PROJECTION_GRANTED = "media_projection_granted"
    fun snapshot(context: Context) = PermissionSnapshot(
        overlay = canDrawOverlays(context), mediaProjection = hasMediaProjectionConsent(context),
        notification = hasNotificationPermission(context), storage = hasStoragePermission(context),
        batteryIgnored = isIgnoringBatteryOptimizations(context), accessibility = isAccessibilityServiceEnabled(context)
    )
    fun canDrawOverlays(c: Context) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(c) else true
    fun hasMediaProjectionConsent(c: Context) = c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_MEDIA_PROJECTION_GRANTED, false)
    fun markMediaProjectionGranted(c: Context, g: Boolean) { c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_MEDIA_PROJECTION_GRANTED, g).apply() }
    fun hasNotificationPermission(c: Context): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED else NotificationManagerCompat.from(c).areNotificationsEnabled()
    fun hasStoragePermission(c: Context): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) true else ContextCompat.checkSelfPermission(c, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    fun isIgnoringBatteryOptimizations(c: Context): Boolean = (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)
    fun isAccessibilityServiceEnabled(c: Context): Boolean { val expected = "${c.packageName}/com.sky.chaser.gesture.SkyAccessibilityService"; val enabled = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false; return enabled.split(':').any { it.equals(expected, ignoreCase = true) } }
    fun openOverlaySettings(c: Context) = c.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    fun openNotificationSettings(c: Context) = c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    fun openBatteryOptimizationSettings(c: Context) = c.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    fun openAccessibilitySettings(c: Context) = c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    fun requestStoragePermission(a: Activity, code: Int) { if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) a.requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), code) }
}
