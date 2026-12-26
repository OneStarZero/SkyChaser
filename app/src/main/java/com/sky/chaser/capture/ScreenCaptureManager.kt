package com.sky.chaser.capture

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import com.sky.chaser.core.OverlaySettings
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class ScreenCaptureManager(
    private val context: Context,
    private val onFrame: (CaptureFrame) -> Unit
) {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private val thread = HandlerThread("SkyCapture").apply { start() }
    private val handler = Handler(thread.looper)
    private val paused = AtomicBoolean(false)
    private val busy = AtomicBoolean(false)
    private val frameIndex = AtomicLong(0)
    private val lastEmit = AtomicLong(0)

    @Volatile var isRunning = false
        private set

    fun start(resultCode: Int, data: Intent): Boolean {
        if (isRunning) return true
        return try {
            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val mp = mgr.getMediaProjection(resultCode, data) ?: return false
            projection = mp

            val (sw, sh, dpi) = metrics()
            val scale = OverlaySettings.captureScale.coerceIn(0.2f, 1.0f)
            val w = (sw * scale).toInt().coerceAtLeast(64)
            val h = (sh * scale).toInt().coerceAtLeast(64)

            val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            reader.setOnImageAvailableListener({ r ->
                val img = try { r.acquireLatestImage() } catch (t: Throwable) { null }
                if (img != null) {
                    try { handle(img) } catch (t: Throwable) { Log.e("SkyCapture", "frame", t) }
                    finally { try { img.close() } catch (_: Throwable) {} }
                }
            }, handler)

            virtualDisplay = mp.createVirtualDisplay(
                "SkyChaser", w, h, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface, null, handler
            )
            isRunning = true
            true
        } catch (t: Throwable) {
            Log.e("SkyCapture", "start", t)
            stop()
            false
        }
    }

    private fun handle(image: Image) {
        if (paused.get()) return
        val now = System.currentTimeMillis()
        val fps = OverlaySettings.captureFps.coerceIn(1, 30)
        val interval = 1000L / fps
        if (now - lastEmit.get() < interval) return
        if (!busy.compareAndSet(false, true)) return
        try {
            val bmp = imageToBitmap(image) ?: return
            lastEmit.set(now)
            onFrame(CaptureFrame(bmp, now, frameIndex.incrementAndGet(), bmp.width, bmp.height))
        } finally {
            busy.set(false)
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val ps = plane.pixelStride
        val rs = plane.rowStride
        if (ps <= 0 || rs <= 0) return null
        val pad = rs - ps * image.width
        val paddedW = image.width + pad / ps
        if (paddedW <= 0) return null
        val bmp = Bitmap.createBitmap(paddedW, image.height, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        bmp.copyPixelsFromBuffer(buffer)
        return if (paddedW != image.width) Bitmap.createBitmap(bmp, 0, 0, image.width, image.height) else bmp
    }

    private fun metrics(): Triple<Int, Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            dm.widthPixels = b.width()
            dm.heightPixels = b.height()
        } else {
            val p = Point()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(p)
            dm.widthPixels = p.x
            dm.heightPixels = p.y
        }
        dm.densityDpi = context.resources.displayMetrics.densityDpi
        return Triple(dm.widthPixels, dm.heightPixels, dm.densityDpi)
    }

    fun pause() { paused.set(true) }
    fun resume() { paused.set(false) }

    fun stop() {
        isRunning = false
        paused.set(true)
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { projection?.stop() }
        virtualDisplay = null
        imageReader = null
        projection = null
        runCatching { thread.quitSafely() }
    }
}