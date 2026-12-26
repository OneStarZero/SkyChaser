package com.sky.chaser

import android.app.Application
import com.sky.chaser.core.AppLogger

class SkyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLogger.init(applicationContext)
        AppLogger.i("SkyApp", "Application onCreate")
    }
}
