package com.sky.chaser.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import com.sky.chaser.core.AppLogger
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.nativebridge.NcnnBridge
import java.io.File

class NcnnDetector(private val context: Context) {

    private companion object {
        const val TAG = "NcnnDetector"
        const val INPUT_SIZE = 640
    }

    private var classNames: Array<String> = emptyArray()
    private var classCount: Int = 0
    private var handle: Long = 0L
    private var initialized = false

    init {
        try {
            ClassConfig.load(context)
            classNames = ClassConfig.getDisplayNames()
            classCount = ClassConfig.size()
        } catch (t: Throwable) {
            AppLogger.e(TAG, "ClassConfig load failed: ${t.message}")
        }
        initialized = initNative()
    }

    private fun initNative(): Boolean {
        return try {
            val found = ModelAssets.findNcnn(context, OverlaySettings.ncnnModel)
            if (found == null) {
                AppLogger.e(TAG, "assets 中未找到 OneStar_YOLOv8n_SkyFurryChase_*.param/.bin")
                return false
            }
            AppLogger.i(
                TAG,
                "NCNN model category=${found.category} param=${found.paramAsset} bin=${found.binAsset}"
            )

            val param = syncAsset(found.paramAsset)
            val bin = syncAsset(found.binAsset)
            if (param == null || bin == null) {
                AppLogger.e(TAG, "模型文件拷贝失败")
                return false
            }

            val h = NcnnBridge.nativeInit(
                param.absolutePath,
                bin.absolutePath,
                classCount,
                INPUT_SIZE
            )
            if (h == 0L) {
                AppLogger.e(TAG, "NcnnBridge.nativeInit failed")
                false
            } else {
                handle = h
                AppLogger.i(TAG, "NCNN ready, classes=$classCount")
                true
            }
        } catch (t: Throwable) {
            AppLogger.e(TAG, "init error: ${t.message}")
            false
        }
    }

    /**
     * 资产可能是压缩的，input.available() 不可靠；统一流式复制到临时文件后比较长度。
     */
    private fun syncAsset(name: String): File? {
        return try {
            val dest = File(context.filesDir, name)
            val tmp = File(context.filesDir, "$name.tmp")
            context.assets.open(name).use { input ->
                tmp.outputStream().use { out ->
                    input.copyTo(out, 64 * 1024)
                }
            }
            if (dest.exists() && dest.length() == tmp.length()) {
                tmp.delete()
            } else {
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
            }
            dest
        } catch (t: Throwable) {
            AppLogger.e(TAG, "copy asset $name failed: ${t.message}")
            null
        }
    }

    @Synchronized
    fun detect(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        if (!initialized || handle == 0L) return emptyList()

        val copied = bitmap.config != Bitmap.Config.ARGB_8888
        val src = if (!copied) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return emptyList()
        }

        try {
            val raw: FloatArray? = try {
                NcnnBridge.nativeDetect(
                    handle,
                    src,
                    OverlaySettings.confidence,
                    OverlaySettings.iou
                )
            } catch (t: Throwable) {
                AppLogger.e(TAG, "detect error: ${t.message}")
                null
            }
            if (raw == null || raw.size < 6) return emptyList()

            val w = src.width.toFloat()
            val h = src.height.toFloat()
            val maxObjects = OverlaySettings.maxObjects
            val out = ArrayList<DetectedObject>(maxObjects)
            var id = 1
            var i = 0

            while (i + 5 < raw.size && out.size < maxObjects) {
                val cls = raw[i].toInt()
                val score = raw[i + 1]
                val x1 = (raw[i + 2] / w).coerceIn(0f, 1f)
                val y1 = (raw[i + 3] / h).coerceIn(0f, 1f)
                val x2 = (raw[i + 4] / w).coerceIn(0f, 1f)
                val y2 = (raw[i + 5] / h).coerceIn(0f, 1f)
                i += 6

                if (cls < 0 || cls >= classCount) continue
                if (x2 <= x1 || y2 <= y1) continue

                val rect = RectF(x1, y1, x2, y2)
                val displayName = classNames.getOrElse(cls) { "未知" }

                out.add(
                    DetectedObject(
                        id = id++,
                        classId = cls,
                        name = displayName,
                        status = computeStatus(cls, rect, src),
                        confidence = score,
                        bbox = rect,
                        centerX = rect.centerX(),
                        centerY = rect.centerY()
                    )
                )
            }

            return out
        } finally {
            if (copied) {
                runCatching { src.recycle() }
            }
        }
    }

    private fun computeStatus(cls: Int, rect: RectF, bitmap: Bitmap): String {
        return when {
            ClassConfig.isCandleClass(cls) -> candleStatus(rect, bitmap)
            ClassConfig.isWingClass(cls) -> "可收集"
            else -> ""
        }
    }

    private fun candleStatus(rect: RectF, bitmap: Bitmap): String {
        val w = bitmap.width
        val h = bitmap.height
        val left = (rect.left * w).toInt().coerceIn(0, w - 1)
        val top = (rect.top * h).toInt().coerceIn(0, h - 1)
        val right = (rect.right * w).toInt().coerceIn(left + 1, w)
        val bottom = (rect.bottom * h).toInt().coerceIn(top + 1, h)

        val cx = (left + (right - left) * 0.5f).toInt().coerceIn(left, right - 1)
        val midY = (top + (bottom - top) * 0.55f).toInt().coerceIn(top, bottom - 1)

        var flame = false
        val sampleY = maxOf(1, (bottom - top) / 6)
        var y = top
        while (y < midY) {
            val c = bitmap.getPixel(cx, y)
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val luma = (r * 299 + g * 587 + b * 114) / 1000
            if (luma >= 170 && r >= 150) flame = true
            y += sampleY
        }

        var sumR = 0
        var sumG = 0
        var sumB = 0
        var n = 0
        val stepX = maxOf(1, (right - left) / 6)
        val stepY = maxOf(1, (bottom - top) / 6)
        y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                val c = bitmap.getPixel(x, y)
                sumR += (c shr 16) and 0xFF
                sumG += (c shr 8) and 0xFF
                sumB += c and 0xFF
                n++
                x += stepX
            }
            y += stepY
        }
        if (n == 0) return "未点燃"

        val lumaMid = ((sumR / n) * 299 + (sumG / n) * 587 + (sumB / n) * 114) / 1000
        return when {
            lumaMid < 70 -> "已收集"
            flame -> "已点燃"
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
