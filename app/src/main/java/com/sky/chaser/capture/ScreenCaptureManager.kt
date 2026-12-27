package com.sky.chaser.capture

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import com.sky.chaser.core.OverlaySettings
import java.util.ArrayDeque
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class ScreenCaptureManager(
    private val context: Context,
    private val onFrame: (CaptureFrame) -> Unit,
    private val onInterrupted: (String) -> Unit = {}
) {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private val thread = HandlerThread("SkyCapture").apply { start() }
    private val handler = Handler(thread.looper)

    private val paused = AtomicBoolean(false)
    private val stopped = AtomicBoolean(false)
    private val frameIndex = AtomicLong(0)

    @Volatile private var captureWidth = 0
    @Volatile private var captureHeight = 0
    private var densityDpi = 0
    private var currentScale = OverlaySettings.captureScale

    private var paddedBitmap: Bitmap? = null
    private val bitmapPoolLock = Any()
    private val bitmapPool = ArrayDeque<Bitmap>(4)
    private val cropRect = Rect()
    private var scaleUpdateRunnable: Runnable? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.w(TAG, "MediaProjection onStop")
            if (stopped.get()) return
            runCatching {
                stop()
                onInterrupted("屏幕捕获被系统中断，请重新开启采集")
            }
        }
    }

    fun start(resultCode: Int, data: Intent): Boolean {
        if (stopped.get()) return false
        if (isRunning) return true
        return try {
            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val mp = mgr.getMediaProjection(resultCode, data) ?: return false
            projection = mp
            runCatching { mp.registerCallback(projectionCallback, handler) }

            currentScale = OverlaySettings.captureScale.coerceIn(0.2f, 1.0f)
            if (!createDisplay(mp)) {
                stop()
                return false
            }
            isRunning = true
            true
        } catch (t: Throwable) {
            Log.e(TAG, "start failed", t)
            stop()
            false
        }
    }

    private fun createDisplay(mp: MediaProjection): Boolean {
        val (sw, sh, dpi) = metrics()
        val scale = currentScale
        captureWidth = (sw * scale).toInt().coerceAtLeast(64)
        captureHeight = (sh * scale).toInt().coerceAtLeast(64)
        densityDpi = dpi

        val reader = ImageReader.newInstance(
            captureWidth,
            captureHeight,
            PixelFormat.RGBA_8888,
            2
        )
        imageReader = reader

        reader.setOnImageAvailableListener({ r ->
            if (paused.get() || stopped.get()) return@setOnImageAvailableListener
            val img = try {
                r.acquireLatestImage()
            } catch (t: Throwable) {
                null
            }
            if (img != null) {
                try {
                    handleImage(img)
                } catch (t: Throwable) {
                    Log.e(TAG, "handleImage error", t)
                } finally {
                    try { img.close() } catch (_: Throwable) {}
                }
            }
        }, handler)

        val vd = mp.createVirtualDisplay(
            "SkyChaser",
            captureWidth,
            captureHeight,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )
        if (vd == null) {
            runCatching { reader.close() }
            imageReader = null
            return false
        }
        virtualDisplay = vd
        return true
    }

    fun requestScaleUpdate(scale: Float) {
        if (stopped.get()) return
        val target = scale.coerceIn(0.2f, 1.0f)
        scaleUpdateRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            if (stopped.get()) return@Runnable
            if (isRunning && kotlin.math.abs(target - currentScale) >= 0.015f) {
                rebuildForScale(target)
            } else {
                currentScale = target
            }
        }
        scaleUpdateRunnable = r
        handler.postDelayed(r, 80L)
    }

    private fun rebuildForScale(newScale: Float) {
        if (!isRunning || stopped.get()) {
            currentScale = newScale
            return
        }
        val mp = projection ?: return
        currentScale = newScale

        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        virtualDisplay = null
        imageReader = null

        synchronized(bitmapPoolLock) {
            while (bitmapPool.isNotEmpty()) {
                runCatching { bitmapPool.removeFirst().recycle() }
            }
        }
        runCatching { paddedBitmap?.recycle() }
        paddedBitmap = null

        if (!createDisplay(mp)) {
            isRunning = false
            onInterrupted("重建采集画面失败，请重新开启采集")
        }
    }

    private fun handleImage(image: Image) {
        if (paused.get() || stopped.get()) return

        val now = System.currentTimeMillis()
        val bmp = imageToBitmap(image) ?: return
        onFrame(CaptureFrame(bmp, now, frameIndex.incrementAndGet(), bmp.width, bmp.height))
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val ps = plane.pixelStride
        val rs = plane.rowStride
        if (ps <= 0 || rs <= 0) return null

        val rowPadding = rs - ps * image.width
        val paddedWidth = image.width + rowPadding / ps
        if (paddedWidth <= 0 || image.height <= 0) return null

        val out = acquireBitmap(image.width, image.height)

        if (paddedWidth == image.width) {
            buffer.rewind()
            out.copyPixelsFromBuffer(buffer)
        } else {
            var padded = paddedBitmap
            if (padded == null || padded.width != paddedWidth || padded.height != image.height) {
                runCatching { padded?.recycle() }
                padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                paddedBitmap = padded
            }
            buffer.rewind()
            padded!!.copyPixelsFromBuffer(buffer)
            cropRect.set(0, 0, image.width, image.height)
            val canvas = Canvas(out)
            canvas.drawBitmap(padded, cropRect, cropRect, null)
        }
        return out
    }

    private fun acquireBitmap(w: Int, h: Int): Bitmap {
        synchronized(bitmapPoolLock) {
            while (bitmapPool.isNotEmpty()) {
                val b = bitmapPool.removeFirst()
                if (!b.isRecycled && b.width == w && b.height == h) {
                    return b
                } else {
                    runCatching { b.recycle() }
                }
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    }

    fun releaseFrameBitmap(bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        if (stopped.get()) {
            runCatching { bitmap.recycle() }
            return
        }
        synchronized(bitmapPoolLock) {
            if (bitmapPool.size < 4 && bitmap.width == captureWidth && bitmap.height == captureHeight) {
                bitmapPool.addLast(bitmap)
            } else {
                runCatching { bitmap.recycle() }
            }
        }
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

    fun pause() {
        paused.set(true)
    }

    fun resume() {
        paused.set(false)
    }

    fun stop() {
        if (!stopped.compareAndSet(false, true)) return
        isRunning = false
        paused.set(true)

        if (Looper.myLooper() == thread.looper) {
            stopInternal()
        } else {
            val latch = CountDownLatch(1)
            val posted = handler.post {
                try {
                    stopInternal()
                } finally {
                    latch.countDown()
                }
            }
            if (!posted) {
                stopInternal()
            } else {
                try {
                    latch.await(1500L, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                }
            }
        }
    }

    private fun stopInternal() {
        scaleUpdateRunnable?.let { handler.removeCallbacks(it) }
        scaleUpdateRunnable = null
        handler.removeCallbacksAndMessages(null)

        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { projection?.unregisterCallback(projectionCallback) }
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { projection?.stop() }

        virtualDisplay = null
        imageReader = null
        projection = null

        synchronized(bitmapPoolLock) {
            while (bitmapPool.isNotEmpty()) {
                runCatching { bitmapPool.removeFirst().recycle() }
            }
        }
        runCatching { paddedBitmap?.recycle() }
        paddedBitmap = null

        runCatching { thread.quitSafely() }
    }

    companion object {
        private const val TAG = "SkyCapture"
    }
}
