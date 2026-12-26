package com.sky.chaser

import android.app.Application
import com.sky.chaser.core.AppLogger

class SkyApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(applicationContext)
        AppLogger.i("SkyApp", "Application onCreate")

        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            AppLogger.e("Crash", "未捕获异常 thread=${t.name}", e)
            runCatching { prev?.uncaughtException(t, e) }
        }
    }
}