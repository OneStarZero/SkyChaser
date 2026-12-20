package com.sky.chaser.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

class TfliteDetector(private val context: Context) {

    companion object {
        val CLASS_NAMES = arrayOf(
            "染料",
            "普通花",
            "玩家",
            "红蜡烛",
            "季节蜡烛",
            "白蜡烛",
            "金人"
        )
        private const val MODEL_FILE = "sky_yolov8n.tflite"
        private const val CONF_THRESHOLD = 0.25f
        private const val IOU_THRESHOLD = 0.45f
    }

    private val interpreter: Interpreter

    init {
        val model = loadModelFile()
        interpreter = Interpreter(model, Interpreter.Options().apply { setNumThreads(4) })
    }

    private fun loadModelFile(): MappedByteBuffer {
        val fd = context.assets.openFd(MODEL_FILE)
        FileInputStream(fd.fileDescriptor).use { input ->
            return input.channel.map(
                FileChannel.MapMode.READ_ONLY,
                fd.startOffset,
                fd.declaredLength
            )
        }
    }

    fun detect(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        val inputTensor = interpreter.getInputTensor(0)
        val shape = inputTensor.shape()
        val inH = shape[1]
        val inW = shape[2]

        val resized = Bitmap.createScaledBitmap(bitmap, inW, inH, true)
        val inputBuffer = convertBitmapToByteBuffer(resized, inW, inH, inputTensor.dataType())

        val outputTensor = interpreter.getOutputTensor(0)
        val outputBuffer = ByteBuffer.allocateDirect(outputTensor.numBytes())
            .order(ByteOrder.nativeOrder())

        interpreter.run(inputBuffer, outputBuffer)
        outputBuffer.rewind()

        return decodeOutput(outputBuffer, outputTensor.shape(), inW, inH)
    }

    private fun convertBitmapToByteBuffer(
        bitmap: Bitmap,
        width: Int,
        height: Int,
        dataType: DataType
    ): ByteBuffer {
        val isFloat = dataType == DataType.FLOAT32
        val bytesPerChannel = if (isFloat) 4 else 1
        val buffer = ByteBuffer.allocateDirect(width * height * 3 * bytesPerChannel)
            .order(ByteOrder.nativeOrder())

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            if (isFloat) {
                buffer.putFloat(r / 255f)
                buffer.putFloat(g / 255f)
                buffer.putFloat(b / 255f)
            } else {
                buffer.put(r.toByte())
                buffer.put(g.toByte())
                buffer.put(b.toByte())
            }
        }
        buffer.rewind()
        return buffer
    }

    private fun decodeOutput(
        buffer: ByteBuffer,
        shape: IntArray,
        inW: Int,
        inH: Int
    ): List<DetectedObject> {
        val nc = CLASS_NAMES.size
        val channels = nc + 4
        val isChannelFirst = shape.size == 3 && shape[1] == channels
        val numBoxes = if (isChannelFirst) shape[2] else shape[1]

        val data = FloatArray(numBoxes * channels)
        if (isChannelFirst) {
            for (c in 0 until channels) {
                for (i in 0 until numBoxes) {
                    data[i * channels + c] = buffer.float
                }
            }
        } else {
            for (i in 0 until numBoxes * channels) {
                data[i] = buffer.float
            }
        }

        val raw = mutableListOf<DetectedObject>()
        var id = 1

        for (i in 0 until numBoxes) {
            val base = i * channels
            val cx = data[base]
            val cy = data[base + 1]
            val w = data[base + 2]
            val h = data[base + 3]

            var bestScore = 0f
            var bestClass = -1
            for (c in 0 until nc) {
                val s = data[base + 4 + c]
                if (s > bestScore) {
                    bestScore = s
                    bestClass = c
                }
            }
            if (bestScore < CONF_THRESHOLD || bestClass < 0) continue

            val x1 = ((cx - w / 2f) / inW).coerceIn(0f, 1f)
            val y1 = ((cy - h / 2f) / inH).coerceIn(0f, 1f)
            val x2 = ((cx + w / 2f) / inW).coerceIn(0f, 1f)
            val y2 = ((cy + h / 2f) / inH).coerceIn(0f, 1f)
            if (x2 <= x1 || y2 <= y1) continue

            val rect = RectF(x1, y1, x2, y2)
            raw.add(
                DetectedObject(
                    id = id++,
                    classId = bestClass,
                    name = CLASS_NAMES[bestClass],
                    status = statusFor(bestClass, rect),
                    confidence = bestScore,
                    bbox = rect,
                    centerX = rect.centerX(),
                    centerY = rect.centerY()
                )
            )
        }

        return nms(raw)
    }

    private fun statusFor(cls: Int, rect: RectF): String {
        return when (cls) {
            2 -> when {
                rect.centerX() < 0.35f -> "左侧"
                rect.centerX() > 0.65f -> "右侧"
                else -> "正前方"
            }
            3 -> "红蜡烛"
            4 -> "季节蜡烛"
            5 -> "白蜡烛"
            6 -> "可收集"
            0 -> "染料"
            1 -> "普通花"
            else -> "未知"
        }
    }

    private fun nms(list: List<DetectedObject>): List<DetectedObject> {
        val sorted = list.sortedByDescending { it.confidence }.toMutableList()
        val kept = mutableListOf<DetectedObject>()
        while (sorted.isNotEmpty()) {
            val best = sorted.removeAt(0)
            kept.add(best)
            sorted.removeAll { it.classId == best.classId && iou(best.bbox, it.bbox) > IOU_THRESHOLD }
        }
        return kept.take(15)
    }

    private fun iou(a: RectF, b: RectF): Float {
        val left = max(a.left, b.left)
        val top = max(a.top, b.top)
        val right = min(a.right, b.right)
        val bottom = min(a.bottom, b.bottom)
        val inter = max(0f, right - left) * max(0f, bottom - top)
        if (inter <= 0f) return 0f
        val union = a.width() * a.height() + b.width() * b.height() - inter
        return if (union <= 0f) 0f else inter / union
    }
}