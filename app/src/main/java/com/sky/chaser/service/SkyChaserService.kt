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
import android.os.SystemClock
import android.view.Choreographer
import com.sky.chaser.capture.CaptureFrame
import com.sky.chaser.capture.DetectionResult
import com.sky.chaser.capture.NcnnDetector
import com.sky.chaser.capture.ScreenCaptureManager
import com.sky.chaser.capture.SimpleTracker
import com.sky.chaser.capture.TfliteDetector
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.Engine
import com.sky.chaser.core.FpsOverlayView
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.gesture.AutoGestureController
import com.sky.chaser.gesture.StarChartAutoLight
import com.sky.chaser.overlay.OverlayController
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class SkyChaserService : Service() {

    private var overlay: OverlayController? = null
    private var fpsOverlay: FpsOverlayView? = null
    @Volatile private var capture: ScreenCaptureManager? = null
    private val tracker = SimpleTracker()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val detectExecutor = Executors.newSingleThreadExecutor()
    private val choreographer = Choreographer.getInstance()

    @Volatile private var tfliteCreated = false
    private val tfliteDetector by lazy {
        val d = TfliteDetector(this)
        tfliteCreated = true
        d
    }

    @Volatile private var ncnnCreated = false
    private val ncnnDetector: NcnnDetector by lazy {
        val d = NcnnDetector(this)
        ncnnCreated = true
        d
    }

    private val pendingFrame = AtomicReference<CaptureFrame?>(null)
    private val detecting = AtomicBoolean(false)
    private val processedFrames = AtomicLong(0L)

    @Volatile private var active = false
    private var resultCode = 0
    private var resultData: Intent? = null
    private var lastScaleApplied = 0.4f
    private var tickerRunning = false
    private var detectErrorCount = 0

    private var lastFpsTime = 0L
    private var lastCapCount = 0L
    private var lastDetCount = 0L

    private val settingsListener: () -> Unit = {
        val newScale = OverlaySettings.captureScale
        if (kotlin.math.abs(newScale - lastScaleApplied) >= 0.015f) {
            lastScaleApplied = newScale
            capture?.requestScaleUpdate(newScale)
        }
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!tickerRunning) return

            val now = SystemClock.elapsedRealtime()
            if (now - lastFpsTime >= 500L) {
                val cap = capture?.capturedFrameCount ?: 0L
                val det = processedFrames.get()
                if (lastFpsTime != 0L) {
                    val dt = (now - lastFpsTime).toFloat().coerceAtLeast(1f)
                    val capFps = if (active) (cap - lastCapCount) * 1000f / dt else 0f
                    val detFps = if (active) (det - lastDetCount) * 1000f / dt else 0f
                    fpsOverlay?.update(capFps, detFps)
                }
                lastFpsTime = now
                lastCapCount = cap
                lastDetCount = det
            }

            if (active && OverlaySettings.drawMaster && !StarChartAutoLight.isRunning()) {
                val nowMs = System.currentTimeMillis()
                val predicted = tracker.predict(nowMs)
                if (predicted.isNotEmpty()) {
                    val main = predicted.maxByOrNull { it.confidence }
                    overlay?.submitResult(
                        DetectionResult(
                            frameIndex = 0L,
                            timestampMs = nowMs,
                            objects = predicted,
                            mainObject = main
                        )
                    )
                }
            }
            choreographer.postFrameCallback(this)
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppLogger.init(applicationContext)
        AppLogger.i("SkyChaserService", "onCreate")
        OverlaySettings.init(this)
        lastScaleApplied = OverlaySettings.captureScale
        OverlaySettings.addListener(settingsListener)

        createChannel()
        startForeground(NOTI_ID, buildNoti())
        overlay = OverlayController(this).also { it.attach() }
        fpsOverlay = FpsOverlayView(this).also { it.attach() }

        tickerRunning = true
        choreographer.postFrameCallback(frameCallback)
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
                    stopSelfInternal()
                    return START_NOT_STICKY
                }
            }
        } catch (t: Throwable) {
            AppLogger.e("SkyChaserService", "onStartCommand 异常", t)
        }
        return START_STICKY
    }

    private fun stopSelfInternal() {
        if (StarChartAutoLight.isRunning()) StarChartAutoLight.stop()
        disableCaptureInternal()
        OverlaySettings.removeListener(settingsListener)
        overlay?.detach()
        overlay = null
        stopSelf()
    }

    private fun enableCaptureInternal() {
        if (active) {
            overlay?.updateCaptureState(true, "采集: 运行中 · ${OverlaySettings.engine.label}")
            return
        }
        val c = resultCode
        val d = resultData
        if (c == 0 || d == null) {
            overlay?.updateCaptureState(false, "需先在主界面授权屏幕捕获")
            return
        }
        try {
            lastScaleApplied = OverlaySettings.captureScale
            detectErrorCount = 0
            pendingFrame.getAndSet(null)?.let { frame ->
                runCatching { frame.bitmap.recycle() }
            }

            val mgr = ScreenCaptureManager(
                context = this,
                onFrame = { frame -> onFrame(frame) },
                onInterrupted = { msg ->
                    AppLogger.w("SkyChaserService", msg)
                    active = false
                    mainHandler.post {
                        if (StarChartAutoLight.isRunning()) StarChartAutoLight.stop()
                        val mgrRef = capture
                        pendingFrame.getAndSet(null)?.let { mgrRef?.releaseFrameBitmap(it.bitmap) }
                        capture = null
                        runCatching { mgrRef?.stop() }
                        tracker.clear()
                        overlay?.clearObjects()
                        overlay?.updateCaptureState(false, msg)
                        lastFpsTime = 0L
                        fpsOverlay?.update(0f, 0f)
                    }
                }
            )
            mgr.demandDriven = true
            if (!mgr.start(c, d)) {
                overlay?.updateCaptureState(false, "启动采集失败")
                return
            }
            capture = mgr
            active = true
            resetFpsCounters()
            AutoGestureController.reset()
            mgr.requestFrame()
            overlay?.updateCaptureState(true, "采集: 运行中 · ${OverlaySettings.engine.label}")
            AppLogger.i("SkyChaserService", "采集已启动，引擎=${OverlaySettings.engine.label}")
        } catch (t: Throwable) {
            overlay?.updateCaptureState(false, "启动采集异常")
            AppLogger.e("SkyChaserService", "启动采集异常", t)
        }
    }

    private fun resetFpsCounters() {
        val now = SystemClock.elapsedRealtime()
        lastFpsTime = now
        lastCapCount = capture?.capturedFrameCount ?: 0L
        lastDetCount = processedFrames.get()
    }

    private fun disableCaptureInternal() {
        if (StarChartAutoLight.isRunning()) StarChartAutoLight.stop()
        active = false
        val mgr = capture
        pendingFrame.getAndSet(null)?.let { mgr?.releaseFrameBitmap(it.bitmap) }
        capture = null
        runCatching { mgr?.stop() }
        tracker.clear()
        overlay?.updateCaptureState(false, "采集: 已关闭")
        overlay?.clearObjects()
        lastFpsTime = 0L
        lastCapCount = 0L
        lastDetCount = processedFrames.get()
        fpsOverlay?.update(0f, 0f)
        AppLogger.i("SkyChaserService", "采集已关闭")
    }

    private fun onFrame(frame: CaptureFrame) {
        if (!OverlaySettings.drawMaster || !active) {
            val mgr = capture
            if (mgr != null) mgr.releaseFrameBitmap(frame.bitmap) else runCatching { frame.bitmap.recycle() }
            return
        }

        val old = pendingFrame.getAndSet(frame)
        if (old != null) {
            val mgr = capture
            if (mgr != null) mgr.releaseFrameBitmap(old.bitmap) else runCatching { old.bitmap.recycle() }
        }

        if (detecting.compareAndSet(false, true)) {
            detectExecutor.execute { drainFrames() }
        }
    }

    private fun drainFrames() {
        try {
            while (true) {
                val frame = pendingFrame.getAndSet(null) ?: break
                val mgr = capture
                if (!active || !OverlaySettings.drawMaster) {
                    if (mgr != null) mgr.releaseFrameBitmap(frame.bitmap) else runCatching { frame.bitmap.recycle() }
                    break
                }

                mgr?.requestFrame()

                try {
                    val raw = when (OverlaySettings.engine) {
                        Engine.TFLITE -> tfliteDetector.detect(frame.bitmap, frame.frameIndex)
                        Engine.NCNN -> ncnnDetector.detect(frame.bitmap, frame.frameIndex)
                    }
                    detectErrorCount = 0
                    processedFrames.incrementAndGet()
                    val tracked = tracker.update(raw, frame.timestampMs)
                    val mainObj = tracked.maxByOrNull { it.confidence }
                    mainHandler.post {
                        if (active && OverlaySettings.drawMaster) {
                            if (StarChartAutoLight.isRunning()) {
                                StarChartAutoLight.onDetection(raw)
                            } else {
                                overlay?.submitResult(
                                    DetectionResult(
                                        frameIndex = frame.frameIndex,
                                        timestampMs = frame.timestampMs,
                                        objects = tracked,
                                        mainObject = mainObj
                                    )
                                )
                                AutoGestureController.handle(this@SkyChaserService, raw)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    detectErrorCount++
                    if (detectErrorCount <= 3) {
                        AppLogger.e("SkyChaserService", "drainFrames 检测异常", t)
                    }
                    if (detectErrorCount == 3) {
                        mainHandler.post {
                            if (active) {
                                disableCaptureInternal()
                                overlay?.updateCaptureState(false, "检测初始化失败，请查看日志")
                            }
                        }
                    }
                } finally {
                    if (mgr != null) mgr.releaseFrameBitmap(frame.bitmap) else runCatching { frame.bitmap.recycle() }
                }
            }
        } finally {
            detecting.set(false)
            if (active && OverlaySettings.drawMaster) {
                if (pendingFrame.get() != null) {
                    if (detecting.compareAndSet(false, true)) {
                        detectExecutor.execute { drainFrames() }
                    }
                } else {
                    capture?.requestFrame()
                }
            }
        }
    }

    override fun onDestroy() {
        AppLogger.i("SkyChaserService", "onDestroy")
        if (instance === this) instance = null
        if (StarChartAutoLight.isRunning()) StarChartAutoLight.stop()
        tickerRunning = false
        choreographer.removeFrameCallback(frameCallback)
        mainHandler.removeCallbacksAndMessages(null)
        OverlaySettings.removeListener(settingsListener)
        disableCaptureInternal()
        overlay?.detach()
        overlay = null
        fpsOverlay?.detach()
        fpsOverlay = null

        detecting.set(false)
        detectExecutor.shutdownNow()
        try {
            detectExecutor.awaitTermination(2, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
        }
        if (tfliteCreated) runCatching { tfliteDetector.close() }
        if (ncnnCreated) runCatching { ncnnDetector.close() }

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

        @Volatile
        private var instance: SkyChaserService? = null

        private fun startService(c: Context, i: Intent) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    c.startForegroundService(i)
                } else {
                    c.startService(i)
                }
            }.onFailure {
                AppLogger.e("SkyChaserService", "startService 失败: ${it.message}")
            }
        }

        fun start(c: Context) {
            startService(c, Intent(c, SkyChaserService::class.java))
        }

        fun sendResult(c: Context, code: Int, data: Intent) {
            val i = Intent(c, SkyChaserService::class.java).apply {
                action = ACTION_RESULT
                putExtra(EXTRA_CODE, code)
                putExtra(EXTRA_DATA, data)
            }
            startService(c, i)
        }

        fun enableCapture(c: Context) {
            val svc = instance
            if (svc != null) {
                svc.mainHandler.post {
                    if (instance === svc) svc.enableCaptureInternal()
                }
                return
            }
            startService(c, Intent(c, SkyChaserService::class.java).apply { action = ACTION_ENABLE })
        }

        fun disableCapture(c: Context) {
            val svc = instance
            if (svc != null) {
                svc.mainHandler.post {
                    if (instance === svc) svc.disableCaptureInternal()
                }
                return
            }
            runCatching {
                c.startService(Intent(c, SkyChaserService::class.java).apply { action = ACTION_DISABLE })
            }
        }

        fun stopService(c: Context) {
            val svc = instance
            if (svc != null) {
                svc.mainHandler.post {
                    if (instance === svc) svc.stopSelfInternal()
                }
                return
            }
            runCatching {
                c.startService(Intent(c, SkyChaserService::class.java).apply { action = ACTION_STOP })
            }
        }

        fun isCaptureActive(): Boolean = instance?.active == true

        fun setAutoFireUiHidden(c: Context, hidden: Boolean) {
            val svc = instance ?: return
            svc.mainHandler.post {
                svc.overlay?.setUiHidden(hidden)
                svc.fpsOverlay?.setHidden(hidden)
            }
        }
    }
}
