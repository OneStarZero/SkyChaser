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
import android.util.Log
import androidx.core.app.NotificationCompat
import com.sky.chaser.R
import com.sky.chaser.capture.CaptureFrame
import com.sky.chaser.capture.CvDetector
import com.sky.chaser.capture.DetectionResult
import com.sky.chaser.capture.ScreenCaptureManager
import com.sky.chaser.capture.SimpleTracker
import com.sky.chaser.config.CaptureConfig
import com.sky.chaser.overlay.OverlayController

class SkyChaserService : Service() {

    private var overlayController: OverlayController? = null
    private var captureManager: ScreenCaptureManager? = null
private val detector by lazy { TfliteDetector(this) }
    private val tracker = SimpleTracker()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var captureActive = false
    private var pendingResultCode = 0
    private var pendingResultData: Intent? = null
    private var lastFrameIndex = -1L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        if (overlayController == null) {
            overlayController = OverlayController(this).also { it.attach() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            when (intent?.action) {
                ACTION_TOGGLE_CAPTURE -> toggleCapture()
                ACTION_SET_CAPTURE_RESULT -> {
                    pendingResultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                    pendingResultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(EXTRA_RESULT_DATA)
                    }
                }
                ACTION_STOP_SERVICE -> {
                    stopCapture()
                    overlayController?.detach()
                    overlayController = null
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "onStartCommand failed", t)
        }
        return START_STICKY
    }

    private fun toggleCapture() {
        if (captureActive) {
            stopCapture()
        } else {
            val code = pendingResultCode
            val data = pendingResultData
            if (code == 0 || data == null) {
                overlayController?.updateCaptureState(false, "需先授权屏幕捕获")
                return
            }
            startCapture(code, data)
        }
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        stopCaptureInternal()
        try {
            val manager = ScreenCaptureManager(
                context = this,
                config = CaptureConfig(
                    targetFps = 10,
                    scale = 0.4f,
                    dropFramesWhenBusy = true
                ),
                onFrame = { frame -> handleFrame(frame) }
            )
            val ok = manager.start(resultCode, data)
            if (!ok) {
                overlayController?.updateCaptureState(false, "启动采集失败")
                return
            }
            captureManager = manager
            captureActive = true
            overlayController?.updateCaptureState(true, "采集: 运行中")
        } catch (t: Throwable) {
            Log.e(TAG, "startCapture failed", t)
            overlayController?.updateCaptureState(false, "启动采集异常")
        }
    }

    private fun stopCapture() {
        stopCaptureInternal()
        overlayController?.updateCaptureState(false, "采集: 已关闭")
        overlayController?.clearObjects()
    }

    private fun stopCaptureInternal() {
        runCatching { captureManager?.stop() }
        captureManager = null
        captureActive = false
        lastFrameIndex = -1L
    }

    private fun handleFrame(frame: CaptureFrame) {
        try {
            if (frame.frameIndex == lastFrameIndex) return
            lastFrameIndex = frame.frameIndex

            val raw = detector.detect(frame.bitmap, frame.frameIndex)
            val tracked = tracker.update(raw)
            val main = tracked.maxByOrNull { it.confidence }
            val result = DetectionResult(
                frameIndex = frame.frameIndex,
                timestampMs = frame.timestampMs,
                objects = tracked,
                mainObject = main
            )
            // 主线程刷新绘制层，保证每帧都触发 invalidate
            mainHandler.post {
                overlayController?.submitResult(result)
                overlayController?.updateFrameStats(frame.frameIndex, frame.width, frame.height)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "handleFrame failed", t)
        }
    }

    override fun onDestroy() {
        stopCaptureInternal()
        overlayController?.detach()
        overlayController = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SkyChaser 运行状态",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "识别服务运行时的常驻通知"
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SkyChaser 运行中")
            .setContentText("实时视觉识别")
            .setSmallIcon(R.drawable.ic_settings)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val TAG = "SkyChaserService"
        const val CHANNEL_ID = "sky_chaser_service"
        const val NOTIFICATION_ID = 1001

        const val ACTION_TOGGLE_CAPTURE = "com.sky.chaser.action.TOGGLE_CAPTURE"
        const val ACTION_SET_CAPTURE_RESULT = "com.sky.chaser.action.SET_CAPTURE_RESULT"
        const val ACTION_STOP_SERVICE = "com.sky.chaser.action.STOP_SERVICE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        fun start(context: Context) {
            val intent = Intent(context, SkyChaserService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun sendCaptureResult(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, SkyChaserService::class.java).apply {
                action = ACTION_SET_CAPTURE_RESULT
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun toggleCapture(context: Context) {
            val intent = Intent(context, SkyChaserService::class.java).apply {
                action = ACTION_TOGGLE_CAPTURE
            }
            context.startService(intent)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, SkyChaserService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            context.startService(intent)
        }
    }
}