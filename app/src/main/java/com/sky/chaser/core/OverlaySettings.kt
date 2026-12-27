package com.sky.chaser.core

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper

object OverlaySettings {

    private const val PREFS = "sky_overlay_settings"
    private const val KEY_SETTINGS_VERSION = "settings_version"
    private const val CURRENT_SETTINGS_VERSION = 5

    private val mainHandler = Handler(Looper.getMainLooper())
    private var saveRunnable: Runnable? = null

    @Volatile var drawMaster: Boolean = true
    @Volatile var drawBox: Boolean = true
    @Volatile var drawRay: Boolean = true
    @Volatile var drawName: Boolean = true
    @Volatile var drawStatus: Boolean = true
    @Volatile var drawId: Boolean = false

    @Volatile var captureFps: Int = 60
    @Volatile var captureScale: Float = 0.4f
    @Volatile var confidence: Float = 0.18f
    @Volatile var iou: Float = 0.45f
    @Volatile var anchorYRatio: Float = 0.0f
    @Volatile var maxObjects: Int = 15
    @Volatile var panelAlpha: Float = 0.92f

    @Volatile var engine: Engine = Engine.TFLITE
    @Volatile var engineChosen: Boolean = true

    @Volatile var tfliteModel: String = ""
    @Volatile var ncnnModel: String = ""

    // 自动手势
    @Volatile var autoGestureEnabled: Boolean = false
    @Volatile var autoGestureCandle: Boolean = true
    @Volatile var autoGestureWing: Boolean = true
    @Volatile var autoGestureFlower: Boolean = true
    @Volatile var autoGestureDye: Boolean = true

    // 无翼账号安全标记：true = 无翼，禁止一切金人拾取
    @Volatile var winglessAccount: Boolean = false

    val classEnabled = BooleanArray(32) { true }

    private val listenerLock = Any()
    private val listeners = mutableListOf<() -> Unit>()

    private fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun init(c: Context) {
        val p = prefs(c)
        val version = p.getInt(KEY_SETTINGS_VERSION, 1)

        if (version < 4) {
            drawMaster = true
            drawBox = true
            drawRay = true
            drawName = true
            drawStatus = true
            drawId = false
            captureFps = 60
            captureScale = 0.4f
            confidence = 0.18f
            iou = 0.45f
            anchorYRatio = 0.0f
            maxObjects = 15
            panelAlpha = 0.92f
            engine = Engine.TFLITE
            engineChosen = true
            tfliteModel = ""
            ncnnModel = ""
            autoGestureEnabled = false
            autoGestureCandle = true
            autoGestureWing = true
            autoGestureFlower = true
            autoGestureDye = true
            winglessAccount = false
            for (i in classEnabled.indices) classEnabled[i] = true
            saveNow(c)
            return
        }

        drawMaster = p.getBoolean("draw_master", true)
        drawBox = p.getBoolean("draw_box", true)
        drawRay = p.getBoolean("draw_ray", true)
        drawName = p.getBoolean("draw_name", true)
        drawStatus = p.getBoolean("draw_status", true)
        drawId = p.getBoolean("draw_id", false)

        captureFps = p.getInt("capture_fps", 60).coerceIn(1, 60)
        captureScale = p.getFloat("capture_scale", 0.4f).coerceIn(0.2f, 1.0f)
        confidence = p.getFloat("confidence", 0.18f).coerceIn(0.05f, 0.90f)
        iou = p.getFloat("iou", 0.45f).coerceIn(0.10f, 0.90f)
        anchorYRatio = p.getFloat("anchor_y_ratio", 0.0f).coerceIn(0f, 0.5f)
        maxObjects = p.getInt("max_objects", 15).coerceIn(1, 30)
        panelAlpha = p.getFloat("panel_alpha", 0.92f).coerceIn(0.75f, 1.0f)

        engine = Engine.fromKey(p.getString("engine", Engine.TFLITE.key))
        engineChosen = p.getBoolean("engine_chosen", true)

        tfliteModel = p.getString("tflite_model", "") ?: ""
        ncnnModel = p.getString("ncnn_model", "") ?: ""

        autoGestureEnabled = p.getBoolean("auto_gesture_enabled", false)
        autoGestureCandle = p.getBoolean("auto_gesture_candle", true)
        autoGestureWing = p.getBoolean("auto_gesture_wing", true)
        autoGestureFlower = p.getBoolean("auto_gesture_flower", true)
        autoGestureDye = p.getBoolean("auto_gesture_dye", true)
        winglessAccount = p.getBoolean("wingless_account", false)

        for (i in classEnabled.indices) {
            classEnabled[i] = p.getBoolean("cls_$i", true)
        }

        if (version < CURRENT_SETTINGS_VERSION) {
            captureFps = 60
            saveNow(c)
        }
    }

    fun saveNow(c: Context) {
        val editor = prefs(c).edit()
            .putInt(KEY_SETTINGS_VERSION, CURRENT_SETTINGS_VERSION)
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
            .putFloat("panel_alpha", panelAlpha)
            .putString("engine", engine.key)
            .putBoolean("engine_chosen", engineChosen)
            .putString("tflite_model", tfliteModel)
            .putString("ncnn_model", ncnnModel)
            .putBoolean("auto_gesture_enabled", autoGestureEnabled)
            .putBoolean("auto_gesture_candle", autoGestureCandle)
            .putBoolean("auto_gesture_wing", autoGestureWing)
            .putBoolean("auto_gesture_flower", autoGestureFlower)
            .putBoolean("auto_gesture_dye", autoGestureDye)
            .putBoolean("wingless_account", winglessAccount)

        for (i in classEnabled.indices) {
            editor.putBoolean("cls_$i", classEnabled[i])
        }
        editor.apply()
    }

    fun saveAsync(c: Context) {
        saveRunnable?.let { mainHandler.removeCallbacks(it) }
        val app = c.applicationContext
        val r = Runnable { saveNow(app) }
        saveRunnable = r
        mainHandler.postDelayed(r, 220L)
    }

    fun addListener(l: () -> Unit) {
        synchronized(listenerLock) {
            listeners.add(l)
        }
    }

    fun removeListener(l: () -> Unit) {
        synchronized(listenerLock) {
            listeners.remove(l)
        }
    }

    fun notifyChanged() {
        val copy = synchronized(listenerLock) { listeners.toList() }
        mainHandler.post {
            copy.forEach { it() }
        }
    }
}
