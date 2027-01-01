package com.sky.chaser.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.sky.chaser.capture.CaptureFrame
import com.sky.chaser.capture.ClassConfig
import com.sky.chaser.capture.Detector
import com.sky.chaser.capture.DetectionResult
import com.sky.chaser.capture.NcnnDetector
import com.sky.chaser.capture.OnnxDetector
import com.sky.chaser.capture.ScreenCaptureManager
import com.sky.chaser.capture.SimpleTracker
import com.sky.chaser.capture.TfliteDetector
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.ModelRegistry
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.gesture.AutoCandleLight
import com.sky.chaser.gesture.AutoRunMap
import com.sky.chaser.overlay.OverlayController
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class SkyChaserService : Service() {

    private var overlay: OverlayController? = null
    private var capture: ScreenCaptureManager? = null
    private val tracker = SimpleTracker()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val detectExecutor = Executors.newSingleThreadExecutor()

    private var activeDetector: Detector? = null
    private var currentModelId: String = ""

    private val pendingFrame = AtomicReference<CaptureFrame?>(null)
    private val detecting = AtomicBoolean(false)

    private var active = false
    private var resultCode = 0
    private var resultData: Intent? = null
    private var lastScaleApplied = 0.4f
    private var tickerRunning = false

    private val settingsListener: () -> Unit = {
        val newScale = OverlaySettings.captureScale
        if (kotlin.math.abs(newScale - lastScaleApplied) >= 0.015f) {
            lastScaleApplied = newScale
            capture?.requestScaleUpdate(newScale)
        }
        if (OverlaySettings.activeModelId != currentModelId) {
            val wasActive = active
            if (wasActive) disableCaptureInternal()
            buildDetectorForCurrentModel()
            if (wasActive && OverlaySettings.drawMaster) {
                enableCaptureInternal()
            }
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (!tickerRunning) return
            if (active && OverlaySettings.drawMaster) {
                val predicted = tracker.predict(System.currentTimeMillis())
                if (predicted.isNotEmpty()) {
                    val main = predicted.maxByOrNull { it.confidence }
                    overlay?.submitResult(
                        DetectionResult(
                            frameIndex = 0L,
                            timestampMs = System.currentTimeMillis(),
                            objects = predicted,
                            mainObject = main
                        )
                    )
                }
            }
            mainHandler.postDelayed(this, 33L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(applicationContext)
        AppLogger.i("SkyChaserService", "onCreate")
        OverlaySettings.init(this)
        ModelRegistry.load(this, force = true)
        lastScaleApplied = OverlaySettings.captureScale
        OverlaySettings.addListener(settingsListener)

        createChannel()
        startForeground(NOTI_ID, buildNoti())
        overlay = OverlayController(this).also { it.attach() }

        tickerRunning = true
        mainHandler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            when (intent?.action) {
                ACTION_ENABLE -> enableCaptureInternal()
                ACTION_DISABLE -> disableCaptureInternal()
                ACTION_RESULT -> {
                    resultCode = intent.getIntExtra(EXTRA_CODE, 0)
                    resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(EXTRA_DATA)
                    }
                    AppLogger.i("SkyChaserService", "收到屏幕捕获授权结果: code=$resultCode")
                    if (OverlaySettings.drawMaster && resultCode != 0 && resultData != null) {
                        enableCaptureInternal()
                    }
                }
                ACTION_STOP -> {
                    disableCaptureInternal()
                    OverlaySettings.removeListener(settingsListener)
                    overlay?.detach()
                    overlay = null
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        } catch (t: Throwable) {
            AppLogger.e("SkyChaserService", "onStartCommand 异常", t)
        }
        return START_STICKY
    }

    private fun buildDetectorForCurrentModel() {
        ModelRegistry.load(this, force = true)
        val spec = ModelRegistry.findById(OverlaySettings.activeModelId) ?: ModelRegistry.default()
        if (spec == null) {
            activeDetector?.release()
            activeDetector = null
            currentModelId = ""
            AppLogger.w("SkyChaserService", "没有可用模型")
            return
        }
        if (spec.id == currentModelId && activeDetector != null) return
        activeDetector?.release()
        ClassConfig.loadForModel(spec.classNames)
        activeDetector = when (spec.format) {
            "tflite" -> TfliteDetector(this, spec)
            "ncnn" -> NcnnDetector(this, spec)
            "onnx" -> OnnxDetector(this, spec)
            else -> null
        }
        currentModelId = spec.id
        AppLogger.i("SkyChaserService", "当前模型 -> ${spec.id} (${spec.format})")
    }

    private fun enableCaptureInternal() {
        if (active) {
            overlay?.updateCaptureState(true, "采集: 运行中")
            return
        }
        if (OverlaySettings.activeModelId.isBlank() || activeDetector == null) {
            buildDetectorForCurrentModel()
            if (activeDetector == null) {
                overlay?.updateCaptureState(false, "请先选择模型")
                return
            }
        }
        val c = resultCode
        val d = resultData
        if (c == 0 || d == null) {
            overlay?.updateCaptureState(false, "需先在主界面授权屏幕捕获")
            AppLogger.w("SkyChaserService", "enableCapture 缺少授权数据")
            return
        }
        try {
            lastScaleApplied = OverlaySettings.captureScale
            val mgr = ScreenCaptureManager(
                context = this,
                onFrame = { frame -> onFrame(frame) },
                onInterrupted = { msg ->
                    AppLogger.w("SkyChaserService", msg)
                    active = false
                    pendingFrame.getAndSet(null)?.let { capture?.releaseFrameBitmap(it.bitmap) }
                    runCatching { capture?.stop() }
                    capture = null
                    tracker.clear()
                    overlay?.clearObjects()
                    overlay?.updateCaptureState(false, msg)
                }
            )
            if (!mgr.start(c, d)) {
                overlay?.updateCaptureState(false, "启动采集失败")
                AppLogger.e("SkyChaserService", "启动采集失败")
                return
            }
            capture = mgr
            active = true
            overlay?.updateCaptureState(true, "采集: 运行中")
            AppLogger.i("SkyChaserService", "采集已启动")
        } catch (t: Throwable) {
            overlay?.updateCaptureState(false, "启动采集异常")
            AppLogger.e("SkyChaserService", "启动采集异常", t)
        }
    }

    private fun disableCaptureInternal() {
        active = false
        pendingFrame.getAndSet(null)?.let { capture?.releaseFrameBitmap(it.bitmap) }
        runCatching { capture?.stop() }
        capture = null
        tracker.clear()
        overlay?.updateCaptureState(false, "采集: 已关闭")
        overlay?.clearObjects()
        AppLogger.i("SkyChaserService", "采集已关闭")
    }

    private fun onFrame(frame: CaptureFrame) {
        if (!OverlaySettings.drawMaster || !active) {
            capture?.releaseFrameBitmap(frame.bitmap)
            return
        }
        val old = pendingFrame.getAndSet(frame)
        if (old != null) capture?.releaseFrameBitmap(old.bitmap)
        if (detecting.compareAndSet(false, true)) {
            detectExecutor.execute { drainFrames() }
        }
    }

    private fun drainFrames() {
        try {
            while (true) {
                val frame = pendingFrame.getAndSet(null) ?: break
                if (!active || !OverlaySettings.drawMaster) {
                    capture?.releaseFrameBitmap(frame.bitmap)
                    break
                }
                try {
                    val det = activeDetector
                    val raw = det?.detect(frame.bitmap, frame.frameIndex) ?: emptyList()
                    val tracked = tracker.update(raw, frame.timestampMs)
                    val mainObj = tracked.maxByOrNull { it.confidence }

                    if (OverlaySettings.autoLight) {
                        val target = tracked.firstOrNull {
                            ClassConfig.isCandleClass(it.classId) && it.status == "未点燃"
                        } ?: tracked.firstOrNull {
                            ClassConfig.isDyeClass(it.classId)
                        } ?: tracked.firstOrNull {
                            ClassConfig.isFlowerClass(it.classId)
                        }
                        if (target != null) {
                            val dm = resources.displayMetrics
                            val x = (target.centerX * dm.widthPixels).toFloat()
                            val y = (target.centerY * dm.heightPixels).toFloat()
                            AutoCandleLight.trigger(x.coerceAtLeast(0f), y.coerceAtLeast(0f))
                        }
                    }

                    if (AutoRunMap.isRunning()) {
                        val actionable = tracked.any { obj ->
                            ClassConfig.isCandleClass(obj.classId) && obj.status == "未点燃" ||
                                ClassConfig.isDyeClass(obj.classId) ||
                                ClassConfig.isFlowerClass(obj.classId) ||
                                ClassConfig.isWingClass(obj.classId)
                        }
                        AutoRunMap.onFrame(this, actionable)
                    }

                    mainHandler.post {
                        if (active && OverlaySettings.drawMaster) {
                            overlay?.submitResult(
                                DetectionResult(
                                    frameIndex = frame.frameIndex,
                                    timestampMs = frame.timestampMs,
                                    objects = tracked,
                                    mainObject = mainObj
                                )
                            )
                        }
                    }
                } catch (t: Throwable) {
                    AppLogger.e("SkyChaserService", "drainFrames 检测异常", t)
                } finally {
                    capture?.releaseFrameBitmap(frame.bitmap)
                }
            }
        } finally {
            detecting.set(false)
            if (pendingFrame.get() != null && detecting.compareAndSet(false, true)) {
                detectExecutor.execute { drainFrames() }
            }
        }
    }

    override fun onDestroy() {
        AppLogger.i("SkyChaserService", "onDestroy")
        tickerRunning = false
        mainHandler.removeCallbacks(ticker)
        OverlaySettings.removeListener(settingsListener)
        disableCaptureInternal()
        activeDetector?.release()
        activeDetector = null
        overlay?.detach()
        overlay = null
        detectExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL, "SkyChaser 运行状态", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
    }

    private fun buildNoti(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("SkyChaser 运行中")
            .setContentText("实时视觉识别")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val CHANNEL = "sky_chaser_service"
        const val NOTI_ID = 1001
        const val ACTION_ENABLE = "com.sky.chaser.action.ENABLE"
        const val ACTION_DISABLE = "com.sky.chaser.action.DISABLE"
        const val ACTION_RESULT = "com.sky.chaser.action.RESULT"
        const val ACTION_STOP = "com.sky.chaser.action.STOP"
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"

        fun start(c: Context) {
            val i = Intent(c, SkyChaserService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) c.startForegroundService(i) else c.startService(i)
        }

        fun sendResult(c: Context, code: Int, data: Intent) {
            val i = Intent(c, SkyChaserService::class.java).apply {
                action = ACTION_RESULT
                putExtra(EXTRA_CODE, code)
                putExtra(EXTRA_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) c.startForegroundService(i) else c.startService(i)
        }

        fun enableCapture(c: Context) {
            val i = Intent(c, SkyChaserService::class.java).apply { action = ACTION_ENABLE }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) c.startForegroundService(i) else c.startService(i)
        }

        fun disableCapture(c: Context) {
            c.startService(Intent(c, SkyChaserService::class.java).apply { action = ACTION_DISABLE })
        }

        fun stopService(c: Context) {
            c.startService(Intent(c, SkyChaserService::class.java).apply { action = ACTION_STOP })
        }
    }
}