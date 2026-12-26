package com.sky.chaser.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Log
import com.sky.chaser.core.OverlaySettings
import com.sky.chaser.nativebridge.NativeVision
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max

class TfliteDetector(private val context: Context) {

    companion object {
        val CLASS_NAMES = arrayOf("小黑", "染料花", "普通花", "红蜡烛", "光之子", "白蜡烛", "金人")
        private const val MODEL = "sky_yolov8n.tflite"
        private const val TAG = "SkyTflite"
    }

    private val interpreter: Interpreter =
        Interpreter(loadModel(), Interpreter.Options().setNumThreads(4))

    private var loggedShape = false
    private var isNchw = false
    private var coordsNormalized = false

    private fun loadModel(): MappedByteBuffer {
        val fd = context.assets.openFd(MODEL)
        FileInputStream(fd.fileDescriptor).use { fis ->
            return fis.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        }
    }

    private fun writeDebug(msg: String) {
        runCatching {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            File(dir, "detect.log").appendText("$msg\n")
        }
    }

    fun detect(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        return try {
            val inTensor = interpreter.getInputTensor(0)
            val inShape = inTensor.shape()
            val isFloat = inTensor.dataType() == DataType.FLOAT32
            if (inShape.size == 4 && inShape[1] == 3) isNchw = true

            val inH: Int
            val inW: Int
            if (isNchw) {
                inH = inShape[2]
                inW = inShape[3]
            } else {
                inH = inShape[1]
                inW = inShape[2]
            }

            val resized = Bitmap.createScaledBitmap(bitmap, inW, inH, true)

            val outTensor = interpreter.getOutputTensor(0)
            val outShape = outTensor.shape()
            val outBuf = ByteBuffer.allocateDirect(outTensor.numBytes()).order(ByteOrder.nativeOrder())
            val inBuf = toBuffer(resized, inW, inH, isFloat, isNchw)
            interpreter.run(inBuf, outBuf)
            outBuf.rewind()

            val channels = CLASS_NAMES.size + 4
            val channelFirst = outShape.size == 3 && outShape[1] == channels
            val numBoxes = if (channelFirst) outShape[2] else outShape[1]

            val raw = FloatArray(numBoxes * channels)
            for (i in raw.indices) raw[i] = outBuf.float

            val boxes = FloatArray(numBoxes * channels)
            if (channelFirst) {
                for (c in 0 until channels) {
                    val srcBase = c * numBoxes
                    for (i in 0 until numBoxes) {
                        boxes[i * channels + c] = raw[srcBase + i]
                    }
                }
            } else {
                System.arraycopy(raw, 0, boxes, 0, raw.size)
            }

            if (!loggedShape) {
                var maxCoord = 0f
                for (i in 0 until minOf(numBoxes, 100)) {
                    val b = i * channels
                    maxCoord = max(maxCoord, boxes[b])
                    maxCoord = max(maxCoord, boxes[b + 1])
                    maxCoord = max(maxCoord, boxes[b + 2])
                    maxCoord = max(maxCoord, boxes[b + 3])
                }
                coordsNormalized = maxCoord <= 2.0f
                val msg = "input=${inShape.contentToString()} nchw=$isNchw out=${outShape.contentToString()} " +
                    "channelFirst=$channelFirst numBoxes=$numBoxes coordsNormalized=$coordsNormalized maxCoord=$maxCoord " +
                    "frame=${bitmap.width}x${bitmap.height}"
                Log.d(TAG, msg)
                writeDebug(msg)
                loggedShape = true
            }

            val bmpW = bitmap.width
            val bmpH = bitmap.height
            val pixels = IntArray(bmpW * bmpH)
            bitmap.getPixels(pixels, 0, bmpW, 0, 0, bmpW, bmpH)

            val candidates = mutableListOf<DetectedObject>()
            val nmsBoxes = FloatArray(numBoxes * 4)
            val nmsScores = FloatArray(numBoxes)
            var count = 0
            var id = 1
            var maxScore = 0f
            val confThreshold = OverlaySettings.confidence

            for (i in 0 until numBoxes) {
                val base = i * channels
                var cx = boxes[base]
                var cy = boxes[base + 1]
                var w = boxes[base + 2]
                var h = boxes[base + 3]

                var best = 0f
                var cls = -1
                for (c in 0 until CLASS_NAMES.size) {
                    val s = boxes[base + 4 + c]
                    if (s > best) {
                        best = s
                        cls = c
                    }
                }
                if (best > maxScore) maxScore = best
                if (best < confThreshold || cls < 0) continue
                if (!OverlaySettings.classEnabled.getOrElse(cls) { true }) continue

                if (!coordsNormalized) {
                    cx /= inW
                    cy /= inH
                    w /= inW
                    h /= inH
                }

                val x1 = (cx - w / 2f).coerceIn(0f, 1f)
                val y1 = (cy - h / 2f).coerceIn(0f, 1f)
                val x2 = (cx + w / 2f).coerceIn(0f, 1f)
                val y2 = (cy + h / 2f).coerceIn(0f, 1f)
                if (x2 <= x1 || y2 <= y1) continue

                val rect = RectF(x1, y1, x2, y2)
                nmsBoxes[count * 4] = x1
                nmsBoxes[count * 4 + 1] = y1
                nmsBoxes[count * 4 + 2] = x2
                nmsBoxes[count * 4 + 3] = y2
                nmsScores[count] = best

                candidates.add(
                    DetectedObject(
                        id++, cls, CLASS_NAMES[cls],
                        computeStatus(cls, rect, bitmap, pixels),
                        best, rect, rect.centerX(), rect.centerY()
                    )
                )
                count++
            }

            if (frameIndex % 15 == 0L) {
                val msg = "frame=$frameIndex maxScore=%.3f candidates=%d".format(maxScore, count)
                Log.d(TAG, msg)
                writeDebug(msg)
            }

            if (count == 0) emptyList()
            else {
                val keep = NativeVision.nmsIndices(
                    nmsBoxes.copyOf(count * 4),
                    nmsScores.copyOf(count),
                    count,
                    OverlaySettings.iou
                )
                keep.map { candidates[it] }
                    .sortedByDescending { it.confidence }
                    .take(OverlaySettings.maxObjects)
            }
        } catch (t: Throwable) {
            val msg = "detect error: ${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, msg, t)
            writeDebug(msg)
            emptyList()
        }
    }

    private fun toBuffer(bitmap: Bitmap, w: Int, h: Int, isFloat: Boolean, nchw: Boolean): ByteBuffer {
        val bpc = if (isFloat) 4 else 1
        val buf = ByteBuffer.allocateDirect(w * h * 3 * bpc).order(ByteOrder.nativeOrder())
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        if (nchw) {
            if (isFloat) {
                for (p in pixels) buf.putFloat(((p shr 16) and 0xFF) / 255f)
                for (p in pixels) buf.putFloat(((p shr 8) and 0xFF) / 255f)
                for (p in pixels) buf.putFloat((p and 0xFF) / 255f)
            } else {
                for (p in pixels) buf.put(((p shr 16) and 0xFF).toByte())
                for (p in pixels) buf.put(((p shr 8) and 0xFF).toByte())
                for (p in pixels) buf.put((p and 0xFF).toByte())
            }
        } else {
            for (p in pixels) {
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (isFloat) {
                    buf.putFloat(r / 255f)
                    buf.putFloat(g / 255f)
                    buf.putFloat(b / 255f)
                } else {
                    buf.put(r.toByte())
                    buf.put(g.toByte())
                    buf.put(b.toByte())
                }
            }
        }
        buf.rewind()
        return buf
    }

    private fun computeStatus(cls: Int, rect: RectF, bitmap: Bitmap, pixels: IntArray): String {
        return when (cls) {
            0 -> "未点亮"
            1 -> if (rect.width() < 0.08f) "染料花" else "染料蝴蝶"
            2 -> "普通花"
            3, 5 -> {
                val w = bitmap.width
                val h = bitmap.height
                val l = (rect.left * w).toInt()
                val t = (rect.top * h).toInt()
                val r = (rect.right * w).toInt()
                val b = (rect.bottom * h).toInt()
                val topRegionBottom = (t + (b - t) / 3).coerceAtLeast(t + 1)
                val luma = NativeVision.computeRegionLuma(pixels, w, h, l, t, r, topRegionBottom)
                val cx = ((l + r) / 2).coerceIn(0, w - 1)
                val cy = (t + (b - t) * 0.25f).toInt().coerceIn(0, h - 1)
                val c = pixels[cy * w + cx]
                val rr = (c shr 16) and 0xFF
                val gg = (c shr 8) and 0xFF
                val bb = c and 0xFF
                when {
                    rr > 200 && gg > 100 && bb < 120 -> "已点燃"
                    luma < 70 -> "已收集/燃尽"
                    else -> "未点燃"
                }
            }
            4 -> when {
                rect.centerX() < 0.35f -> "左侧"
                rect.centerX() > 0.65f -> "右侧"
                else -> "正前方"
            }
            6 -> "可收集"
            else -> "未知"
        }
    }
}