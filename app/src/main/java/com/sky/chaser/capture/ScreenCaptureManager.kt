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
import com.sky.chaser.config.CaptureConfig
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class ScreenCaptureManager(
    private val context: Context,
    private val config: CaptureConfig = CaptureConfig(),
    private val onFrame: (CaptureFrame) -> Unit
) {
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private val handlerThread = HandlerThread("SkyChaserCapture").apply { start() }
    private val handler = Handler(handlerThread.looper)

    private val paused = AtomicBoolean(false)
    private val busy = AtomicBoolean(false)
    private val frameIndex = AtomicLong(0)
    private val lastEmitMs = AtomicLong(0)

    private var captureWidth = 0
    private var captureHeight = 0
    private var densityDpi = 0

    @Volatile
    var isRunning: Boolean = false
        private set

    fun start(resultCode: Int, data: Intent): Boolean {
        if (isRunning) return true
        return try {
            val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                    as MediaProjectionManager
            val projection = manager.getMediaProjection(resultCode, data) ?: return false
            mediaProjection = projection

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                projection.registerCallback(object : MediaProjection.Callback() {
                    override fun onStop() {
                        stop()
                    }
                }, handler)
            }

            val metrics = resolveMetrics()
            captureWidth = (metrics.first * config.scale).toInt().coerceAtLeast(64)
            captureHeight = (metrics.second * config.scale).toInt().coerceAtLeast(64)
            densityDpi = metrics.third

            val reader = ImageReader.newInstance(
                captureWidth,
                captureHeight,
                PixelFormat.RGBA_8888,
                2
            )
            imageReader = reader

            reader.setOnImageAvailableListener({ r ->
                val image: Image? = try {
                    r.acquireLatestImage()
                } catch (t: Throwable) {
                    Log.e(TAG, "acquireLatestImage failed", t)
                    null
                }
                if (image != null) {
                    try {
                        handleImage(image)
                    } catch (t: Throwable) {
                        Log.e(TAG, "handleImage failed", t)
                    } finally {
                        try { image.close() } catch (_: Throwable) {}
                    }
                }
            }, handler)

            virtualDisplay = projection.createVirtualDisplay(
                "SkyChaserDisplay",
                captureWidth,
                captureHeight,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
            isRunning = true
            true
        } catch (t: Throwable) {
            Log.e(TAG, "start capture failed", t)
            stop()
            false
        }
    }

    private fun handleImage(image: Image) {
        if (paused.get()) return
        val now = System.currentTimeMillis()
        val interval = 10000L / config.targetFps.coerceAtLeast(1)
        if (now - lastEmitMs.get() < interval) return

        if (config.dropFramesWhenBusy && !busy.compareAndSet(false, true)) return
        try {
            val bitmap = imageToBitmap(image) ?: return
            lastEmitMs.set(now)
            val cropped = if (config.roi != null) cropBitmap(bitmap, config.roi) else bitmap
            val rotated = if (config.rotation != 0) rotateBitmap(cropped, config.rotation) else cropped
            onFrame(
                CaptureFrame(
                    bitmap = rotated,
                    timestampMs = now,
                    frameIndex = frameIndex.incrementAndGet(),
                    width = rotated.width,
                    height = rotated.height
                )
            )
        } catch (t: Throwable) {
            Log.e(TAG, "handleImage failed", t)
        } finally {
            if (config.dropFramesWhenBusy) busy.set(false)
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride <= 0 || rowStride <= 0) return null

        val rowPadding = rowStride - pixelStride * image.width
        val paddedWidth = image.width + rowPadding / pixelStride
        if (paddedWidth <= 0 || image.height <= 0) return null

        val bitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        bitmap.copyPixelsFromBuffer(buffer)
        return if (paddedWidth != image.width) {
            Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height)
        } else bitmap
    }

    private fun cropBitmap(bitmap: Bitmap, roi: android.graphics.Rect): Bitmap {
        val left = roi.left.coerceIn(0, bitmap.width - 1)
        val top = roi.top.coerceIn(0, bitmap.height - 1)
        val right = roi.right.coerceIn(left + 1, bitmap.width)
        val bottom = roi.bottom.coerceIn(top + 1, bitmap.height)
        return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
    }

    private fun rotateBitmap(bitmap: Bitmap, degrees: Int): Bitmap {
        val matrix = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun resolveMetrics(): Triple<Int, Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            dm.widthPixels = bounds.width()
            dm.heightPixels = bounds.height()
        } else {
            @Suppress("DEPRECATION")
            val point = Point()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(point)
            dm.widthPixels = point.x
            dm.heightPixels = point.y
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
        runCatching { mediaProjection?.stop() }
        virtualDisplay = null
        imageReader = null
        mediaProjection = null
        runCatching { handlerThread.quitSafely() }
    }

    companion object {
        private const val TAG = "SkyCapture"
    }
}