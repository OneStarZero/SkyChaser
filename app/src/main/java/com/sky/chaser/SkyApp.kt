package com.sky.chaser

import android.app.Application
import android.os.Build
import android.os.Process
import com.sky.chaser.core.AppLogger

class SkyApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(applicationContext)
        AppLogger.i("SkyApp", "Application onCreate")
        AppLogger.i(
            "SkyApp",
            "device=${Build.MANUFACTURER} ${Build.MODEL} android=${Build.VERSION.RELEASE} sdk=${Build.VERSION.SDK_INT} abis=${Build.SUPPORTED_ABIS.contentToString()}"
        )

        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                AppLogger.e("Crash", "未捕获异常 thread=${t.name}", e)
            }
            if (prev != null) {
                runCatching { prev.uncaughtException(t, e) }
            } else {
                runCatching { Process.killProcess(Process.myPid()) }
                runCatching { System.exit(10) }
            }
        }
    }
}
