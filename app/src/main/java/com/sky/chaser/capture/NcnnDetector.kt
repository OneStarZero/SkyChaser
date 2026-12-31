package com.sky.chaser.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import com.sky.chaser.core.ModelSpec
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.nativebridge.NcnnBridge
import java.io.File
import java.io.FileOutputStream

class NcnnDetector(
    private val context: Context,
    private val model: ModelSpec
) : Detector {

    private val classNames = model.classNames
    private val initialized: Boolean

    init {
        val param = copyAsset(model.mainFile, model.id + ".param")
        val bin = model.binFile?.let { copyAsset(it, model.id + ".bin") }
        initialized = param != null && bin != null &&
            NcnnBridge.init(param.absolutePath, bin.absolutePath, classNames.size)
    }

    private fun copyAsset(assetPath: String, name: String): File? {
        return try {
            val out = File(context.filesDir, name)
            if (!out.exists()) {
                context.assets.open(assetPath).use { input ->
                    FileOutputStream(out).use { output -> input.copyTo(output) }
                }
            }
            out
        } catch (_: Throwable) {
            null
        }
    }

    override fun detect(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        if (!initialized) return emptyList()
        val raw = try {
            NcnnBridge.detect(bitmap, OverlaySettings.confidence, OverlaySettings.iou)
        } catch (_: Throwable) {
            return emptyList()
        }
        val out = mutableListOf<DetectedObject>()
        var id = 1
        var i = 0
        while (i + 5 < raw.size) {
            val cls = raw[i].toInt()
            val score = raw[i + 1]
            val rect = RectF(raw[i + 2], raw[i + 3], raw[i + 4], raw[i + 5])
            i += 6
            if (cls !in classNames.indices) continue
            if (!OverlaySettings.isClassEnabled(cls)) continue
            out.add(
                DetectedObject(
                    id = id++,
                    classId = cls,
                    name = classNames[cls],
                    status = "",
                    confidence = score,
                    bbox = rect,
                    centerX = rect.centerX(),
                    centerY = rect.centerY()
                )
            )
        }
        return out.take(OverlaySettings.maxObjects)
    }

    override fun release() {
        runCatching { NcnnBridge.release() }
    }
}