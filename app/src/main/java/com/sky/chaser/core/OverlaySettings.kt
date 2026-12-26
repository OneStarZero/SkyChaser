package com.sky.chaser.core

import android.content.Context
import android.content.SharedPreferences

/**
 * 全局悬浮窗与采集设置，所有组件共享，滑杆修改即时生效。
 */
object OverlaySettings {

    private const val PREFS = "sky_overlay_settings"

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // 显示开关
    var drawBox = true
    var drawRay = true
    var drawName = true
    var drawStatus = true
    var drawId = true
    var drawMaster = true

    // 采集参数
    var captureFps = 12
    var captureScale = 0.5f
    var confidence = 0.15f
    var iou = 0.45f
    var anchorYRatio = 0.0f
    var maxObjects = 15

    // 类别开关
    val classEnabled = BooleanArray(7) { true }

    private val listeners = mutableListOf<() -> Unit>()

    fun init(c: Context) {
        val p = prefs(c)
        drawMaster = p.getBoolean("draw_master", true)
        drawBox = p.getBoolean("draw_box", true)
        drawRay = p.getBoolean("draw_ray", true)
        drawName = p.getBoolean("draw_name", true)
        drawStatus = p.getBoolean("draw_status", true)
        drawId = p.getBoolean("draw_id", true)

        captureFps = p.getInt("capture_fps", 12)
        captureScale = p.getFloat("capture_scale", 0.5f)
        confidence = p.getFloat("confidence", 0.15f)
        iou = p.getFloat("iou", 0.45f)
        anchorYRatio = p.getFloat("anchor_y_ratio", 0.0f)
        maxObjects = p.getInt("max_objects", 15)

        for (i in classEnabled.indices) {
            classEnabled[i] = p.getBoolean("cls_$i", true)
        }
    }

    fun save(c: Context) {
        prefs(c).edit()
            .putBoolean("draw_master", drawMaster)
            .putBoolean("draw_box", drawBox)
            .putBoolean("draw_ray", drawRay)
            .putBoolean("draw_name", drawName)
            .putBoolean("draw_status", drawStatus)
            .putBoolean("draw_id", drawId)
            .putInt("capture_fps", captureFps)
            .putFloat("capture_scale", captureScale)
            .putFloat("confidence", confidence)
            .putFloat("iou", iou)
            .putFloat("anchor_y_ratio", anchorYRatio)
            .putInt("max_objects", maxObjects)
            .apply()

        for (i in classEnabled.indices) {
            prefs(c).edit().putBoolean("cls_$i", classEnabled[i]).apply()
        }
        notifyChanged()
    }

    fun addListener(l: () -> Unit) {
        listeners.add(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    fun notifyChanged() {
        listeners.toList().forEach { it() }
    }
}