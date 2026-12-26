package com.sky.chaser.capture
import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import com.sky.chaser.nativebridge.NativeVision
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
class TfliteDetector(private val context: Context) {
    companion object {
        // 严格对应 sky_data.yaml:
        // 0 dark_child, 1 dye_flower, 2 normal_flower, 3 red_candle, 4 sky_child, 5 white_candle, 6 wing_light
        val CLASS_NAMES = arrayOf("小黑", "染料花", "普通花", "红蜡烛", "光之子", "白蜡烛", "金人")
        private const val MODEL = "sky_yolov8n.tflite"
        private const val CONF = 0.28f
        private const val IOU = 0.45f
    }
    private val interpreter: Interpreter = Interpreter(loadModel(), Interpreter.Options().setNumThreads(4))
    private fun loadModel(): MappedByteBuffer {
        val fd = context.assets.openFd(MODEL)
        FileInputStream(fd.fileDescriptor).use { fis ->
            return fis.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        }
    }
    fun detect(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        val inTensor = interpreter.getInputTensor(0)
        val shape = inTensor.shape()
        val inH = shape[1]
        val inW = shape[2]
        val resized = Bitmap.createScaledBitmap(bitmap, inW, inH, true)
        val outTensor = interpreter.getOutputTensor(0)
        val outShape = outTensor.shape()
        val outBuf = ByteBuffer.allocateDirect(outTensor.numBytes()).order(ByteOrder.nativeOrder())
        val inBuf = toBuffer(resized, inW, inH, inTensor.dataType())
        interpreter.run(inBuf, outBuf)
        outBuf.rewind()
        val channels = CLASS_NAMES.size + 4
        val numBoxes = if (outShape.size == 3 && outShape[1] == channels) outShape[2] else outShape[1]
        val data = FloatArray(numBoxes * channels)
        if (outShape.size == 3 && outShape[1] == channels) {
            for (c in 0 until channels) for (i in 0 until numBoxes) data[i * channels + c] = outBuf.float
        } else {
            for (i in 0 until numBoxes * channels) data[i] = outBuf.float
        }
        val bmpW = bitmap.width
        val bmpH = bitmap.height
        val pixels = IntArray(bmpW * bmpH)
        bitmap.getPixels(pixels, 0, bmpW, 0, 0, bmpW, bmpH)
        val candidates = mutableListOf<DetectedObject>()
        val boxes = FloatArray(numBoxes * 4)
        val scores = FloatArray(numBoxes)
        var count = 0
        var id = 1
        for (i in 0 until numBoxes) {
            val base = i * channels
            val cx = data[base]; val cy = data[base + 1]; val w = data[base + 2]; val h = data[base + 3]
            var best = 0f; var cls = -1
            for (c in 0 until CLASS_NAMES.size) {
                val s = data[base + 4 + c]
                if (s > best) { best = s; cls = c }
            }
            if (best < CONF || cls < 0) continue
            val x1 = ((cx - w / 2f) / inW).coerceIn(0f, 1f)
            val y1 = ((cy - h / 2f) / inH).coerceIn(0f, 1f)
            val x2 = ((cx + w / 2f) / inW).coerceIn(0f, 1f)
            val y2 = ((cy + h / 2f) / inH).coerceIn(0f, 1f)
            if (x2 <= x1 || y2 <= y1) continue
            val rect = RectF(x1, y1, x2, y2)
            boxes[count * 4] = x1; boxes[count * 4 + 1] = y1
            boxes[count * 4 + 2] = x2; boxes[count * 4 + 3] = y2
            scores[count] = best
            candidates.add(
                DetectedObject(
                    id++, cls, CLASS_NAMES[cls],
                    computeStatus(cls, rect, bitmap, pixels),
                    best, rect, rect.centerX(), rect.centerY()
                )
            )
            count++
        }
        if (count == 0) return emptyList()
        val keep = NativeVision.nmsIndices(boxes.copyOf(count * 4), scores.copyOf(count), count, IOU)
        return keep.map { candidates[it] }.sortedByDescending { it.confidence }.take(15)
    }
    private fun toBuffer(bitmap: Bitmap, w: Int, h: Int, type: DataType): ByteBuffer {
        val isFloat = type == DataType.FLOAT32
        val bpc = if (isFloat) 4 else 1
        val buf = ByteBuffer.allocateDirect(w * h * 3 * bpc).order(ByteOrder.nativeOrder())
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            if (isFloat) {
                buf.putFloat(r / 255f); buf.putFloat(g / 255f); buf.putFloat(b / 255f)
            } else {
                buf.put(r.toByte()); buf.put(g.toByte()); buf.put(b.toByte())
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
