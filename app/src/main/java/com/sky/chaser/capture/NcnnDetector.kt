package com.sky.chaser.capture

import android.content.Context
import android.graphics.Bitmap
import com.sky.chaser.core.AppLogger
import com.sky.chaser.nativebridge.NcnnBridge
import java.io.File

class NcnnDetector(private val context: Context) {

    private companion object {
        const val TAG = "NcnnDetector"
        const val PARAM_ASSET = "sky_yolov8n.param"
        const val BIN_ASSET = "sky_yolov8n.bin"
        const val INPUT_SIZE = 640

        // 对应 sky_data.yaml 固定 7 类顺序
        const val CLS_RED_CANDLE = 3
        const val CLS_WHITE_CANDLE = 5
        const val CLS_WING_LIGHT = 6
    }

    private var handle: Long = 0L
    private var initialized = false

    @Synchronized
    private fun ensureInit(): Boolean {
        if (initialized && handle != 0L) return true
        return try {
            val param = syncAsset(PARAM_ASSET)
            val bin = syncAsset(BIN_ASSET)
            val h = NcnnBridge.nativeInit(
                param.absolutePath,
                bin.absolutePath,
                ClassConfig.size(),
                INPUT_SIZE
            )
            if (h == 0L) {
                AppLogger.e(TAG, "nativeInit failed")
                false
            } else {
                handle = h
                initialized = true
                AppLogger.i(TAG, "NCNN ready, classes=${ClassConfig.size()}")
                true
            }
        } catch (t: Throwable) {
            AppLogger.e(TAG, "init error: ${t.message}")
            false
        }
    }

    private fun syncAsset(name: String): File {
        val dest = File(context.filesDir, name)
        context.assets.open(name).use { input ->
            val srcLen = input.available().toLong()
            if (!dest.exists() || dest.length() != srcLen) {
                val tmp = File(context.filesDir, "$name.tmp")
                tmp.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
            }
        }
        return dest
    }

    /**
     * 输入 Bitmap → 检测结果（坐标归一化 0..1）
     * 若 service 里调用的是 detect(frame: CaptureFrame, ...)，加一个同名重载转发到 detect(frame.bitmap, ...) 即可。
     */
    fun detect(bitmap: Bitmap, confThreshold: Float, iouThreshold: Float): List<DetectedObject> {
        if (!ensureInit()) return emptyList()

        val src = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return emptyList()
        }

        val raw: FloatArray? = try {
            NcnnBridge.nativeDetect(handle, src, confThreshold, iouThreshold)
        } catch (t: Throwable) {
            AppLogger.e(TAG, "detect error: ${t.message}")
            null
        }
        if (raw == null || raw.size < 6) return emptyList()

        val w = src.width.toFloat()
        val h = src.height.toFloat()
        val result = ArrayList<DetectedObject>(raw.size / 6)

        var i = 0
        while (i + 5 < raw.size) {
            val cls = raw[i].toInt()
            val score = raw[i + 1]
            val x1 = (raw[i + 2] / w).coerceIn(0f, 1f)
            val y1 = (raw[i + 3] / h).coerceIn(0f, 1f)
            val x2 = (raw[i + 4] / w).coerceIn(0f, 1f)
            val y2 = (raw[i + 5] / h).coerceIn(0f, 1f)
            i += 6

            if (cls < 0 || cls >= ClassConfig.size()) continue

            val status = when (cls) {
                CLS_RED_CANDLE, CLS_WHITE_CANDLE ->
                    candleStatus(src, x1, y1, x2, y2)
                CLS_WING_LIGHT -> "可收集"
                else -> null
            }

            result.add(buildObject(cls, score, x1, y1, x2, y2, status))
        }
        return result
    }

    // ⚠️ 唯一需要对齐 DetectedObject 定义的地方
    private fun buildObject(
        cls: Int,
        score: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        status: String?
    ): DetectedObject = DetectedObject(
        cls = cls,
        score = score,
        x1 = x1,
        y1 = y1,
        x2 = x2,
        y2 = y2,
        status = status
    )

    private fun candleStatus(bmp: Bitmap, x1: Float, y1: Float, x2: Float, y2: Float): String {
        val w = bmp.width
        val h = bmp.height
        val l = (x1 * w).toInt().coerceIn(0, w - 1)
        val t = (y1 * h).toInt().coerceIn(0, h - 1)
        val r = (x2 * w).toInt().coerceIn(l + 1, w)
        val b = (y2 * h).toInt().coerceIn(t + 1, h)

        val stepX = maxOf(1, (r - l) / 8)
        val stepY = maxOf(1, (b - t) / 8)
        var count = 0
        var bright = 0
        var warm = 0
        var dark = 0

        var y = t
        while (y < b) {
            var x = l
            while (x < r) {
                val c = bmp.getPixel(x, y)
                val r8 = (c shr 16) and 0xFF
                val g8 = (c shr 8) and 0xFF
                val b8 = c and 0xFF
                val lum = (r8 * 30 + g8 * 59 + b8 * 11) / 100
                if (lum >= 150) bright++
                if (lum <= 45) dark++
                if (r8 >= 160 && r8 - g8 >= 20 && g8 >= b8) warm++
                count++
                x += stepX
            }
            y += stepY
        }

        if (count == 0) return "未点燃"

        val brightRatio = bright.toFloat() / count
        val warmRatio = warm.toFloat() / count
        val darkRatio = dark.toFloat() / count

        return when {
            brightRatio >= 0.30f && (warmRatio >= 0.15f || brightRatio >= 0.50f) -> "已点燃"
            darkRatio >= 0.60f -> "已收集"
            else -> "未点燃"
        }
    }

    @Synchronized
    fun close() {
        if (handle != 0L) {
            try {
                NcnnBridge.nativeRelease(handle)
            } catch (t: Throwable) {
                AppLogger.e(TAG, "release error: ${t.message}")
            }
            handle = 0L
        }
        initialized = false
    }
}
