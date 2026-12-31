package com.sky.chaser.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import com.sky.chaser.core.ModelSpec
import com.sky.chaser.core.OverlaySettings
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.roundToInt

class TfliteDetector(
    private val context: Context,
    private val model: ModelSpec
) : Detector {

    companion object {
        private const val TAG = "SkyTflite"
        private const val INV_255 = 1f / 255f
    }

    private val interpreter: Interpreter
    private val inH: Int
    private val inW: Int
    private val isNchw: Boolean
    private val inDataType: DataType
    private val outDataType: DataType

    private val classNames = model.classNames
    private val channels: Int
    private val channelFirst: Boolean
    private val numBoxes: Int

    private val inputBuffer: ByteBuffer
    private val outputBuffer: ByteBuffer

    private val scaledBitmap: Bitmap
    private val scaledCanvas: Canvas
    private val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val srcRect = Rect()
    private val dstRect: Rect
    private val scaledPixels: IntArray

    private var loggedShape = false
    private var coordsNormalized = false

    private val maxCandidates = 64
    private val candBoxes = FloatArray(maxCandidates * 4)
    private val candScores = FloatArray(maxCandidates)
    private val candClass = IntArray(maxCandidates)

    init {
        val modelBuf = loadModel()
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val options = Interpreter.Options().apply {
            setNumThreads(threads)
            setUseXNNPACK(true)
        }
        interpreter = Interpreter(modelBuf, options)

        val inTensor = interpreter.getInputTensor(0)
        val inShape = inTensor.shape()
        inDataType = inTensor.dataType()
        isNchw = inShape.size == 4 && inShape[1] == 3
        if (isNchw) {
            inH = inShape[2]
            inW = inShape[3]
        } else {
            inH = inShape[1]
            inW = inShape[2]
        }

        val outTensor = interpreter.getOutputTensor(0)
        val outShape = outTensor.shape()
        outDataType = outTensor.dataType()
        channels = classNames.size + 4
        channelFirst = outShape.size == 3 && outShape[1] == channels
        numBoxes = if (channelFirst) outShape[2] else outShape[1]

        val inBytesPerChannel = if (inDataType == DataType.FLOAT32) 4 else 1
        inputBuffer = ByteBuffer.allocateDirect(inW * inH * 3 * inBytesPerChannel)
            .order(ByteOrder.nativeOrder())
        outputBuffer = ByteBuffer.allocateDirect(outTensor.numBytes())
            .order(ByteOrder.nativeOrder())

        scaledBitmap = Bitmap.createBitmap(inW, inH, Bitmap.Config.ARGB_8888)
        scaledCanvas = Canvas(scaledBitmap)
        dstRect = Rect(0, 0, inW, inH)
        scaledPixels = IntArray(inW * inH)
    }

    private fun loadModel(): MappedByteBuffer {
        val fd = context.assets.openFd(model.mainFile)
        FileInputStream(fd.fileDescriptor).use { fis ->
            return fis.channel.map(
                FileChannel.MapMode.READ_ONLY,
                fd.startOffset,
                fd.declaredLength
            )
        }
    }

    override fun detect(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        return try {
            srcRect.set(0, 0, bitmap.width, bitmap.height)
            scaledCanvas.drawBitmap(bitmap, srcRect, dstRect, scalePaint)
            scaledBitmap.getPixels(scaledPixels, 0, inW, 0, 0, inW, inH)

            fillInputBuffer()
            outputBuffer.rewind()
            interpreter.run(inputBuffer, outputBuffer)

            decodeAndNms(bitmap, frameIndex)
        } catch (t: Throwable) {
            Log.e(TAG, "detect error", t)
            emptyList()
        }
    }

    private fun fillInputBuffer() {
        inputBuffer.rewind()
        val inTensor = interpreter.getInputTensor(0)
        val q = inTensor.quantizationParams()
        val scale = q.scale
        val zp = q.zeroPoint
        val n = inW * inH

        fun putFloat(v: Float) {
            if (inDataType == DataType.FLOAT32) {
                inputBuffer.putFloat(v)
            } else {
                val s = if (scale > 0f) scale else 1f
                val qv = (v / s).roundToInt() + zp
                if (inDataType == DataType.INT8) {
                    inputBuffer.put(qv.coerceIn(-128, 127).toByte())
                } else {
                    inputBuffer.put(qv.coerceIn(0, 255).toByte())
                }
            }
        }

        if (isNchw) {
            for (i in 0 until n) putFloat(((scaledPixels[i] shr 16) and 0xFF) * INV_255)
            for (i in 0 until n) putFloat(((scaledPixels[i] shr 8) and 0xFF) * INV_255)
            for (i in 0 until n) putFloat((scaledPixels[i] and 0xFF) * INV_255)
        } else {
            for (i in 0 until n) {
                val p = scaledPixels[i]
                putFloat(((p shr 16) and 0xFF) * INV_255)
                putFloat(((p shr 8) and 0xFF) * INV_255)
                putFloat((p and 0xFF) * INV_255)
            }
        }
        inputBuffer.rewind()
    }

    private fun decodeAndNms(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        val outTensor = interpreter.getOutputTensor(0)
        val q = outTensor.quantizationParams()
        val outScale = if (q.scale > 0f) q.scale else 1f
        val outZero = q.zeroPoint
        val total = numBoxes * channels
        val data = FloatArray(total)

        if (outDataType == DataType.FLOAT32) {
            outputBuffer.rewind()
            val fb = outputBuffer.asFloatBuffer()
            fb.get(data)
        } else {
            outputBuffer.rewind()
            for (i in 0 until total) {
                val b = outputBuffer.get().toInt()
                val raw = if (outDataType == DataType.INT8) b else (b and 0xFF)
                data[i] = (raw - outZero) * outScale
            }
        }

        if (!loggedShape) {
            var maxCoord = 0f
            val testCount = minOf(numBoxes, 100)
            for (i in 0 until testCount) {
                for (c in 0 until 4) {
                    val v = readValue(data, c, i)
                    if (v > maxCoord) maxCoord = v
                }
            }
            coordsNormalized = maxCoord <= 2.0f
            loggedShape = true
        }

        val confThreshold = OverlaySettings.confidence
        val iouThreshold = OverlaySettings.iou
        var count = 0
        var maxScore = 0f
        var id = 1
        val objs = ArrayList<DetectedObject>(OverlaySettings.maxObjects)

        for (i in 0 until numBoxes) {
            var bestScore = 0f
            var bestCls = -1
            for (c in 0 until classNames.size) {
                val s = readValue(data, 4 + c, i)
                if (s > bestScore) {
                    bestScore = s
                    bestCls = c
                }
            }
            if (bestScore > maxScore) maxScore = bestScore
            if (bestScore < confThreshold || bestCls < 0) continue
            if (!OverlaySettings.isClassEnabled(bestCls)) continue

            var cx = readValue(data, 0, i)
            var cy = readValue(data, 1, i)
            var w = readValue(data, 2, i)
            var h = readValue(data, 3, i)
            if (!coordsNormalized) {
                cx /= inW; cy /= inH; w /= inW; h /= inH
            }

            val x1 = (cx - w * 0.5f).coerceIn(0f, 1f)
            val y1 = (cy - h * 0.5f).coerceIn(0f, 1f)
            val x2 = (cx + w * 0.5f).coerceIn(0f, 1f)
            val y2 = (cy + h * 0.5f).coerceIn(0f, 1f)
            if (x2 <= x1 || y2 <= y1) continue

            if (count < maxCandidates) {
                candBoxes[count * 4] = x1
                candBoxes[count * 4 + 1] = y1
                candBoxes[count * 4 + 2] = x2
                candBoxes[count * 4 + 3] = y2
                candScores[count] = bestScore
                candClass[count] = bestCls
                count++
            }
        }

        if (count == 0) return emptyList()

        val order = Array(count) { it }
        order.sortByDescending { candScores[it] }
        val removed = BooleanArray(count)

        for (i in 0 until count) {
            val idx = order[i]
            if (removed[idx]) continue
            if (objs.size >= OverlaySettings.maxObjects) break

            val x1 = candBoxes[idx * 4]
            val y1 = candBoxes[idx * 4 + 1]
            val x2 = candBoxes[idx * 4 + 2]
            val y2 = candBoxes[idx * 4 + 3]
            val cls = candClass[idx]
            val score = candScores[idx]
            val rect = RectF(x1, y1, x2, y2)

            objs.add(
                DetectedObject(
                    id = id++,
                    classId = cls,
                    name = classNames.getOrElse(cls) { "未知" },
                    status = computeStatus(cls, rect, bitmap),
                    confidence = score,
                    bbox = rect,
                    centerX = rect.centerX(),
                    centerY = rect.centerY()
                )
            )

            for (j in i + 1 until count) {
                val jdx = order[j]
                if (removed[jdx] || candClass[jdx] != cls) continue
                if (iou(
                        x1, y1, x2, y2,
                        candBoxes[jdx * 4], candBoxes[jdx * 4 + 1],
                        candBoxes[jdx * 4 + 2], candBoxes[jdx * 4 + 3]
                    ) > iouThreshold
                ) {
                    removed[jdx] = true
                }
            }
        }
        return objs
    }

    private fun readValue(data: FloatArray, channel: Int, index: Int): Float {
        return if (channelFirst) data[channel * numBoxes + index] else data[index * channels + channel]
    }

    private fun iou(ax1: Float, ay1: Float, ax2: Float, ay2: Float, bx1: Float, by1: Float, bx2: Float, by2: Float): Float {
        val ix1 = max(ax1, bx1)
        val iy1 = max(ay1, by1)
        val ix2 = minOf(ax2, bx2)
        val iy2 = minOf(ay2, by2)
        val iw = ix2 - ix1
        val ih = iy2 - iy1
        if (iw <= 0f || ih <= 0f) return 0f
        val inter = iw * ih
        val union = (ax2 - ax1) * (ay2 - ay1) + (bx2 - bx1) * (by2 - by1) - inter
        return if (union <= 0f) 0f else inter / union
    }

    private fun computeStatus(cls: Int, rect: RectF, bitmap: Bitmap): String {
        val name = classNames.getOrElse(cls) { "" }
        return when {
            name.contains("蜡烛") -> candleStatus(rect, bitmap)
            name.contains("金人") || name.contains("光之翼") || name.contains("wing", true) -> "可收集"
            else -> ""
        }
    }

    private fun candleStatus(rect: RectF, bitmap: Bitmap): String {
        val w = bitmap.width
        val h = bitmap.height
        val cx = ((rect.left + rect.width() * 0.5f) * w).toInt().coerceIn(0, w - 1)
        val topY = ((rect.top + rect.height() * 0.18f) * h).toInt().coerceIn(0, h - 1)
        val midY = ((rect.top + rect.height() * 0.45f) * h).toInt().coerceIn(0, h - 1)
        val cTop = bitmap.getPixel(cx, topY)
        val rTop = (cTop shr 16) and 0xFF
        val gTop = (cTop shr 8) and 0xFF
        val bTop = cTop and 0xFF
        val cMid = bitmap.getPixel(cx, midY)
        val rMid = (cMid shr 16) and 0xFF
        val gMid = (cMid shr 8) and 0xFF
        val bMid = cMid and 0xFF
        val flame = rTop > 200 && gTop > 100 && bTop < 130
        val lumaMid = (rMid * 299 + gMid * 587 + bMid * 114) / 1000
        return when {
            lumaMid < 70 -> "已收集"
            flame -> "已点燃"
            else -> "未点燃"
        }
    }

    override fun release() {
        runCatching { interpreter.close() }
    }
}