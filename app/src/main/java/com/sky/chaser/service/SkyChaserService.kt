package com.sky.chaser.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.sky.chaser.R
import com.sky.chaser.permission.PermissionChecker
import com.sky.chaser.overlay.OverlayController

/**
 * 前台服务：承载 MediaProjection 会话与悬浮窗生命周期。
 * 识别管线、采集管线后续挂载到此服务。
 */
class SkyChaserService : Service() {

    private var overlayController: OverlayController? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        overlayController = OverlayController(this).also { it.attach() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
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
            .setContentText("视觉识别与辅助追踪已启动")
            .setSmallIcon(R.drawable.ic_settings)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "sky_chaser_service"
        const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, SkyChaserService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SkyChaserService::class.java))
        }
    }
}