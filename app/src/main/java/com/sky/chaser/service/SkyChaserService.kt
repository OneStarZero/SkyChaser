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
import androidx.core.app.NotificationCompat
import com.sky.chaser.capture.CaptureFrame
import com.sky.chaser.capture.DetectionResult
import com.sky.chaser.capture.ScreenCaptureManager
import com.sky.chaser.capture.SimpleTracker
import com.sky.chaser.capture.TfliteDetector
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.overlay.OverlayController

class SkyChaserService : Service() {

    private var overlay: OverlayController? = null
    private var capture: ScreenCaptureManager? = null
    private val tracker = SimpleTracker()
    private val main = Handler(Looper.getMainLooper())
    private val detector by lazy { TfliteDetector(this) }

    private var active = false
    private var resultCode = 0
    private var resultData: Intent? = null

    override fun onCreate() {
        super.onCreate()
        OverlaySettings.init(this)
        createChannel()
        startForeground(NOTI_ID, buildNoti())
        overlay = OverlayController(this).also { it.attach() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            when (intent?.action) {
                ACTION_ENABLE -> enableCapture()
                ACTION_DISABLE -> disableCapture()
                ACTION_RESULT -> {
                    resultCode = intent.getIntExtra(EXTRA_CODE, 0)
                    resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(EXTRA_DATA)
                    }
                }
                ACTION_STOP -> {
                    stopCapture()
                    overlay?.detach()
                    overlay = null
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        } catch (_: Throwable) {
        }
        return START_STICKY
    }

    fun enableCapture() {
        if (active) return
        val c = resultCode
        val d = resultData
        if (c == 0 || d == null) {
            overlay?.updateCaptureState(false, "需先授权屏幕捕获")
            return
        }
        startCapture(c, d)
    }

    fun disableCapture() {
        stopCapture()
    }

    private fun startCapture(code: Int, data: Intent) {
        stopCaptureInternal()
        try {
            val mgr = ScreenCaptureManager(this) { f -> onFrame(f) }
            if (!mgr.start(code, data)) {
                overlay?.updateCaptureState(false, "启动采集失败")
                return
            }
            capture = mgr
            active = true
            overlay?.updateCaptureState(true, "采集: 运行中")
        } catch (_: Throwable) {
            overlay?.updateCaptureState(false, "启动采集异常")
        }
    }

    private fun stopCapture() {
        stopCaptureInternal()
        overlay?.updateCaptureState(false, "采集: 已关闭")
        overlay?.clearObjects()
    }

    private fun stopCaptureInternal() {
        runCatching { capture?.stop() }
        capture = null
        active = false
    }

    private fun onFrame(frame: CaptureFrame) {
        if (!OverlaySettings.drawMaster) return
        try {
            val raw = detector.detect(frame.bitmap, frame.frameIndex)
            val tracked = tracker.update(raw)
            val mainObj = tracked.maxByOrNull { it.confidence }
            val status = "F${frame.frameIndex} 检测=${raw.size} 追踪=${tracked.size}"
            main.post {
                overlay?.submitResult(DetectionResult(frame.frameIndex, frame.timestampMs, tracked, mainObj))
                overlay?.updateCaptureState(true, "运行中 | $status")
            }
        } catch (t: Throwable) {
            main.post { overlay?.updateCaptureState(true, "识别异常: ${t.javaClass.simpleName}") }
        }
    }

    override fun onDestroy() {
        stopCaptureInternal()
        overlay?.detach()
        overlay = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL, "SkyChaser 运行状态", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
    }

    private fun buildNoti(): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("SkyChaser 运行中")
            .setContentText("实时视觉识别")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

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
            c.startService(Intent(c, SkyChaserService::class.java).apply { action = ACTION_ENABLE })
        }

        fun disableCapture(c: Context) {
            c.startService(Intent(c, SkyChaserService::class.java).apply { action = ACTION_DISABLE })
        }

        fun stopService(c: Context) {
            c.startService(Intent(c, SkyChaserService::class.java).apply { action = ACTION_STOP })
        }
    }
}