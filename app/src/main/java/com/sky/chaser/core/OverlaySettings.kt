package com.sky.chaser.core

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.sky.chaser.capture.ClassConfig

object OverlaySettings {

    private const val PREFS = "sky_overlay_settings"
    private const val KEY_SETTINGS_VERSION = "settings_version"
    private const val CURRENT_SETTINGS_VERSION = 4

    private val mainHandler = Handler(Looper.getMainLooper())
    private var saveRunnable: Runnable? = null

    @Volatile var drawMaster: Boolean = true
    @Volatile var drawBox: Boolean = true
    @Volatile var drawRay: Boolean = true
    @Volatile var drawName: Boolean = true
    @Volatile var drawStatus: Boolean = true

    @Volatile var captureFps: Int = 30
    @Volatile var captureScale: Float = 0.4f
    @Volatile var confidence: Float = 0.18f
    @Volatile var iou: Float = 0.45f
    @Volatile var anchorYRatio: Float = 0.0f
    @Volatile var maxObjects: Int = 15
    @Volatile var panelAlpha: Float = 0.92f

    // 自动手势
    @Volatile var autoGestureEnabled: Boolean = false
    @Volatile var autoGestureDye: Boolean = true
    @Volatile var autoGestureFlower: Boolean = true
    @Volatile var autoGestureCandle: Boolean = true
    @Volatile var autoGestureWing: Boolean = true
    @Volatile var winglessAccount: Boolean = false

    @Volatile var activeModelId: String = ""
    @Volatile var classEnabled: BooleanArray = BooleanArray(64) { true }

    private val listeners = mutableListOf<() -> Unit>()

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun init(c: Context) {
        val p = prefs(c)
        val version = p.getInt(KEY_SETTINGS_VERSION, 1)
        if (version < CURRENT_SETTINGS_VERSION) {
            resetDefaults()
            saveNow(c)
            return
        }

        drawMaster = p.getBoolean("draw_master", true)
        drawBox = p.getBoolean("draw_box", true)
        drawRay = p.getBoolean("draw_ray", true)
        drawName = p.getBoolean("draw_name", true)
        drawStatus = p.getBoolean("draw_status", true)

        captureFps = p.getInt("capture_fps", 30).coerceIn(1, 30)
        captureScale = p.getFloat("capture_scale", 0.4f).coerceIn(0.2f, 1.0f)
        confidence = p.getFloat("confidence", 0.18f).coerceIn(0.05f, 0.90f)
        iou = p.getFloat("iou", 0.45f).coerceIn(0.10f, 0.90f)
        anchorYRatio = p.getFloat("anchor_y_ratio", 0.0f).coerceIn(0f, 0.5f)
        maxObjects = p.getInt("max_objects", 15).coerceIn(1, 30)
        panelAlpha = p.getFloat("panel_alpha", 0.92f).coerceIn(0.75f, 1.0f)

        autoGestureEnabled = p.getBoolean("auto_gesture_enabled", false)
        autoGestureDye = p.getBoolean("auto_gesture_dye", true)
        autoGestureFlower = p.getBoolean("auto_gesture_flower", true)
        autoGestureCandle = p.getBoolean("auto_gesture_candle", true)
        autoGestureWing = p.getBoolean("auto_gesture_wing", true)
        winglessAccount = p.getBoolean("wingless_account", false)

        activeModelId = p.getString("active_model_id", "") ?: ""
        for (i in 0 until 32) {
            val v = p.getBoolean("cls_$i", true)
            if (i < classEnabled.size) classEnabled[i] = v
        }
    }

    private fun resetDefaults() {
        drawMaster = true
        drawBox = true
        drawRay = true
        drawName = true
        drawStatus = true
        captureFps = 30
        captureScale = 0.4f
        confidence = 0.18f
        iou = 0.45f
        anchorYRatio = 0.0f
        maxObjects = 15
        panelAlpha = 0.92f
        autoGestureEnabled = false
        autoGestureDye = true
        autoGestureFlower = true
        autoGestureCandle = true
        autoGestureWing = true
        winglessAccount = false
        activeModelId = ""
        classEnabled = BooleanArray(64) { true }
    }

    fun saveNow(c: Context) {
        val ed = prefs(c).edit()
        ed.putInt(KEY_SETTINGS_VERSION, CURRENT_SETTINGS_VERSION)
        ed.putBoolean("draw_master", drawMaster)
        ed.putBoolean("draw_box", drawBox)
        ed.putBoolean("draw_ray", drawRay)
        ed.putBoolean("draw_name", drawName)
        ed.putBoolean("draw_status", drawStatus)
        ed.putInt("capture_fps", captureFps)
        ed.putFloat("capture_scale", captureScale)
        ed.putFloat("confidence", confidence)
        ed.putFloat("iou", iou)
        ed.putFloat("anchor_y_ratio", anchorYRatio)
        ed.putInt("max_objects", maxObjects)
        ed.putFloat("panel_alpha", panelAlpha)
        ed.putBoolean("auto_gesture_enabled", autoGestureEnabled)
        ed.putBoolean("auto_gesture_dye", autoGestureDye)
        ed.putBoolean("auto_gesture_flower", autoGestureFlower)
        ed.putBoolean("auto_gesture_candle", autoGestureCandle)
        ed.putBoolean("auto_gesture_wing", autoGestureWing)
        ed.putBoolean("wingless_account", winglessAccount)
        ed.putString("active_model_id", activeModelId)
        for (i in 0 until minOf(32, classEnabled.size)) {
            ed.putBoolean("cls_$i", classEnabled[i])
        }
        ed.apply()
    }

    fun saveAsync(c: Context) {
        saveRunnable?.let { mainHandler.removeCallbacks(it) }
        val app = c.applicationContext
        val r = Runnable { saveNow(app) }
        saveRunnable = r
        mainHandler.postDelayed(r, 220L)
    }

    fun addListener(l: () -> Unit) {
        listeners.add(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    fun notifyChanged() {
        val copy = listeners.toList()
        mainHandler.post { copy.forEach { it() } }
    }

    fun setActiveModel(c: Context, spec: ModelSpec) {
        activeModelId = spec.id
        ClassConfig.loadForModel(spec.classNames)
        val needed = maxOf(64, spec.classNames.size)
        if (classEnabled.size != needed) {
            val old = classEnabled
            classEnabled = BooleanArray(needed) { i ->
                if (i < old.size) old[i] else true
            }
        }
        saveAsync(c)
        notifyChanged()
    }

    fun isClassEnabled(idx: Int): Boolean {
        return if (idx in classEnabled.indices) classEnabled[idx] else true
    }

    fun setClassEnabled(c: Context, idx: Int, enabled: Boolean) {
        if (idx !in classEnabled.indices) return
        classEnabled[idx] = enabled
        saveAsync(c)
        notifyChanged()
    }
}