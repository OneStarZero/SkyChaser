package com.sky.chaser.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import com.sky.chaser.core.OverlaySettings
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max

/**
 * 零分配优化的 YOLOv8 TFLite 检测器：
 * - 复用 scaledBitmap / Canvas / IntArray / 输入输出 ByteBuffer
 * - 直接按 [1, 4+nc, 8400] 读取 FloatBuffer，不复制大数组
 * - 直接计算 NMS，避免 Java 装箱
 * - 实时读取 OverlaySettings 阈值与类别开关
 */
class TfliteDetector(private val context: Context) {

    companion object {
        // 严格对应 sky_data.yaml 顺序：
        // 0 dark_child, 1 dye_flower, 2 normal_flower, 3 red_candle, 4 sky_child, 5 white_candle, 6 wing_light
        val CLASS_NAMES = arrayOf("小黑", "染料花", "普通花", "红蜡烛", "光之子", "白蜡烛", "金人")
        private const val MODEL = "sky_yolov8n.tflite"
        private const val TAG = "SkyTflite"
        private const val INV_255 = 1f / 255f
    }

    private val interpreter: Interpreter

    private val inH: Int
    private val inW: Int
    private val isNchw: Boolean
    private val isFloatInput: Boolean

    private val channels: Int
    private val channelFirst: Boolean
    private val numBoxes: Int

    private val inputBuffer: ByteBuffer
    private val outputBuffer: ByteBuffer
    private val outputFloats: java.nio.FloatBuffer

    private val scaledBitmap: Bitmap
    private val scaledCanvas: Canvas
    private val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val srcRect = Rect()
    private val dstRect: Rect
    private val scaledPixels: IntArray

    private var loggedShape = false
    private var coordsNormalized = false

    // 候选上限（足够 NMS 前保留）
    private val maxCandidates = 64
    private val candBoxes = FloatArray(maxCandidates * 4)
    private val candScores = FloatArray(maxCandidates)
    private val candClass = IntArray(maxCandidates)

    init {
        val model = loadModel()
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val options = Interpreter.Options().apply {
            setNumThreads(threads)
            setUseXNNPACK(true)
        }
        interpreter = Interpreter(model, options)

        val inTensor = interpreter.getInputTensor(0)
        val inShape = inTensor.shape()
        isFloatInput = inTensor.dataType() == DataType.FLOAT32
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
        channels = CLASS_NAMES.size + 4
        channelFirst = outShape.size == 3 && outShape[1] == channels
        numBoxes = if (channelFirst) outShape[2] else outShape[1]

        val bpc = if (isFloatInput) 4 else 1
        inputBuffer = ByteBuffer.allocateDirect(inW * inH * 3 * bpc)
            .order(ByteOrder.nativeOrder())
        outputBuffer = ByteBuffer.allocateDirect(outTensor.numBytes())
            .order(ByteOrder.nativeOrder())
        outputFloats = outputBuffer.asFloatBuffer()

        scaledBitmap = Bitmap.createBitmap(inW, inH, Bitmap.Config.ARGB_8888)
        scaledCanvas = Canvas(scaledBitmap)
        dstRect = Rect(0, 0, inW, inH)
        scaledPixels = IntArray(inW * inH)

        Log.d(
            TAG,
            "input=${inShape.contentToString()} nchw=$isNchw out=${outShape.contentToString()} " +
                "channelFirst=$channelFirst numBoxes=$numBoxes threads=$threads"
        )
    }

    private fun loadModel(): MappedByteBuffer {
        val fd = context.assets.openFd(MODEL)
        FileInputStream(fd.fileDescriptor).use { fis ->
            return fis.channel.map(
                FileChannel.MapMode.READ_ONLY,
                fd.startOffset,
                fd.declaredLength
            )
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
            srcRect.set(0, 0, bitmap.width, bitmap.height)
            scaledCanvas.drawBitmap(bitmap, srcRect, dstRect, scalePaint)
            scaledBitmap.getPixels(scaledPixels, 0, inW, 0, 0, inW, inH)

            fillInputBuffer()

            outputBuffer.rewind()
            interpreter.run(inputBuffer, outputBuffer)

            decodeAndNms(bitmap, frameIndex)
        } catch (t: Throwable) {
            Log.e(TAG, "detect error", t)
            writeDebug("detect error: ${t.javaClass.simpleName}: ${t.message}")
            emptyList()
        }
    }

    private fun fillInputBuffer() {
        inputBuffer.rewind()
        val n = inW * inH
        if (isFloatInput) {
            if (isNchw) {
                for (i in 0 until n) {
                    inputBuffer.putFloat(((scaledPixels[i] shr 16) and 0xFF) * INV_255)
                }
                for (i in 0 until n) {
                    inputBuffer.putFloat(((scaledPixels[i] shr 8) and 0xFF) * INV_255)
                }
                for (i in 0 until n) {
                    inputBuffer.putFloat((scaledPixels[i] and 0xFF) * INV_255)
                }
            } else {
                for (i in 0 until n) {
                    val p = scaledPixels[i]
                    inputBuffer.putFloat(((p shr 16) and 0xFF) * INV_255)
                    inputBuffer.putFloat(((p shr 8) and 0xFF) * INV_255)
                    inputBuffer.putFloat((p and 0xFF) * INV_255)
                }
            }
        } else {
            if (isNchw) {
                for (i in 0 until n) {
                    inputBuffer.put(((scaledPixels[i] shr 16) and 0xFF).toByte())
                }
                for (i in 0 until n) {
                    inputBuffer.put(((scaledPixels[i] shr 8) and 0xFF).toByte())
                }
                for (i in 0 until n) {
                    inputBuffer.put((scaledPixels[i] and 0xFF).toByte())
                }
            } else {
                for (i in 0 until n) {
                    val p = scaledPixels[i]
                    inputBuffer.put(((p shr 16) and 0xFF).toByte())
                    inputBuffer.put(((p shr 8) and 0xFF).toByte())
                    inputBuffer.put((p and 0xFF).toByte())
                }
            }
        }
        inputBuffer.rewind()
    }

    private fun decodeAndNms(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        outputFloats.rewind()

        if (!loggedShape) {
            var maxCoord = 0f
            val testCount = minOf(numBoxes, 100)
            for (i in 0 until testCount) {
                for (c in 0 until 4) {
                    val v = readValue(c, i)
                    if (v > maxCoord) maxCoord = v
                }
            }
            coordsNormalized = maxCoord <= 2.0f
            loggedShape = true
            writeDebug("coordsNormalized=$coordsNormalized maxCoord=$maxCoord")
        }

        val confThreshold = OverlaySettings.confidence
        val iouThreshold = OverlaySettings.iou
        val classEnabled = OverlaySettings.classEnabled
        val maxObjects = OverlaySettings.maxObjects

        var count = 0
        var maxScore = 0f
        var id = 1

        val objs = ArrayList<DetectedObject>(maxObjects)

        for (i in 0 until numBoxes) {
            var bestScore = 0f
            var bestCls = -1
            for (c in 0 until CLASS_NAMES.size) {
                val s = readValue(4 + c, i)
                if (s > bestScore) {
                    bestScore = s
                    bestCls = c
                }
            }
            if (bestScore > maxScore) maxScore = bestScore
            if (bestScore < confThreshold || bestCls < 0) continue
            if (bestCls >= classEnabled.size || !classEnabled[bestCls]) continue

            var cx = readValue(0, i)
            var cy = readValue(1, i)
            var w = readValue(2, i)
            var h = readValue(3, i)

            if (!coordsNormalized) {
                cx /= inW
                cy /= inH
                w /= inW
                h /= inH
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
            } else {
                // 替换当前最低分候选
                var minIdx = 0
                var minScore = candScores[0]
                for (k in 1 until maxCandidates) {
                    if (candScores[k] < minScore) {
                        minScore = candScores[k]
                        minIdx = k
                    }
                }
                if (bestScore > minScore) {
                    candBoxes[minIdx * 4] = x1
                    candBoxes[minIdx * 4 + 1] = y1
                    candBoxes[minIdx * 4 + 2] = x2
                    candBoxes[minIdx * 4 + 3] = y2
                    candScores[minIdx] = bestScore
                    candClass[minIdx] = bestCls
                }
            }
        }

        if (count == 0) {
            if (frameIndex % 30 == 0L) {
                writeDebug("frame=$frameIndex maxScore=%.3f count=0".format(maxScore))
            }
            return emptyList()
        }

        // 原始数组 NMS，无装箱
        val order = Array(count) { it }
        order.sortByDescending { candScores[it] }
        val removed = BooleanArray(count)

        for (i in 0 until count) {
            val idx = order[i]
            if (removed[idx]) continue
            if (objs.size >= maxObjects) break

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
                    name = CLASS_NAMES[cls],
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

        if (frameIndex % 30 == 0L) {
            writeDebug("frame=$frameIndex maxScore=%.3f kept=%d".format(maxScore, objs.size))
        }

        return objs
    }

    private fun readValue(channel: Int, index: Int): Float {
        return if (channelFirst) {
            outputFloats.get(channel * numBoxes + index)
        } else {
            outputFloats.get(index * channels + channel)
        }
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
        return when (cls) {
            0 -> "未点亮"
            1 -> if (rect.width() < 0.08f) "染料花" else "染料蝴蝶"
            2 -> "普通花"
            3, 5 -> {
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

                when {
                    flame -> "已点燃"
                    lumaMid < 70 -> "已收集/燃尽"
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