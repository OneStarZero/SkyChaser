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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max

class TfliteDetector(private val context: Context) {

    companion object {
        private const val TAG = "SkyTflite"
        private const val INV_255 = 1f / 255f
    }

    private var modelBuffer: ByteBuffer?
    private val interpreter: Interpreter
    @Volatile private var closed = false

    private val inH: Int
    private val inW: Int
    private val isNchw: Boolean
    private val isFloatInput: Boolean

    private val channels: Int
    private val outputClassCount: Int
    private val channelFirst: Boolean
    private val numBoxes: Int

    private val inputBuffer: ByteBuffer
    private val inputFloatBuffer: FloatBuffer?
    private val inputFloats: FloatArray?
    private val inputBytes: ByteArray?

    private val outputBuffer: ByteBuffer
    private val outputFloats: FloatBuffer

    private val scaledBitmap: Bitmap
    private val scaledCanvas: Canvas
    private val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val srcRect = Rect()
    private val dstRect: Rect
    private val scaledPixels: IntArray

    private val classCount: Int
    private val classNames: Array<String>
    private val debugLogFile: File?

    private var loggedShape = false
    private var coordsNormalized = false

    private val maxCandidates = 64
    private val candBoxes = FloatArray(maxCandidates * 4)
    private val candScores = FloatArray(maxCandidates)
    private val candClass = IntArray(maxCandidates)
    private val candOrder = IntArray(maxCandidates)
    private val candRemoved = BooleanArray(maxCandidates)

    init {
        ClassConfig.load(context)
        classCount = ClassConfig.size()
        classNames = ClassConfig.getDisplayNames()
        debugLogFile = runCatching {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            File(dir, "detect.log")
        }.getOrNull()

        val found = ModelAssets.findTflite(context, OverlaySettings.tfliteModel)
            ?: throw IllegalStateException("assets 中未找到 OneStar_YOLOv8n_SkyFurryChase_*.tflite")
        val loaded = loadModel(found.assetName)
        modelBuffer = loaded

        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val options = Interpreter.Options().apply {
            setNumThreads(threads)
            setUseXNNPACK(true)
        }
        interpreter = Interpreter(loaded, options)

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
        val expectedChannels = classCount + 4

        if (outShape.size == 3) {
            val d1 = outShape[1]
            val d2 = outShape[2]
            when {
                d1 == expectedChannels -> {
                    channelFirst = true
                    channels = d1
                    numBoxes = d2
                }
                d2 == expectedChannels -> {
                    channelFirst = false
                    channels = d2
                    numBoxes = d1
                }
                d1 < d2 -> {
                    channelFirst = true
                    channels = d1
                    numBoxes = d2
                }
                else -> {
                    channelFirst = false
                    channels = d2
                    numBoxes = d1
                }
            }
        } else {
            channelFirst = false
            channels = expectedChannels
            numBoxes = outShape.getOrElse(1) { 0 }
        }

        outputClassCount = (channels - 4).coerceAtLeast(0).coerceAtMost(classCount)

        val bpc = if (isFloatInput) 4 else 1
        val inputElements = inW * inH * 3
        inputBuffer = ByteBuffer.allocateDirect(inputElements * bpc)
            .order(ByteOrder.nativeOrder())
        inputFloatBuffer = if (isFloatInput) inputBuffer.asFloatBuffer() else null
        inputFloats = if (isFloatInput) FloatArray(inputElements) else null
        inputBytes = if (!isFloatInput) ByteArray(inputElements) else null

        outputBuffer = ByteBuffer.allocateDirect(outTensor.numBytes())
            .order(ByteOrder.nativeOrder())
        outputFloats = outputBuffer.asFloatBuffer()

        scaledBitmap = Bitmap.createBitmap(inW, inH, Bitmap.Config.ARGB_8888)
        scaledCanvas = Canvas(scaledBitmap)
        dstRect = Rect(0, 0, inW, inH)
        scaledPixels = IntArray(inW * inH)

        Log.d(
            TAG,
            "model=${found.assetName} category=${found.category} " +
                "classes=${ClassConfig.getRawNames().contentToString()} " +
                "input=${inShape.contentToString()} nchw=$isNchw out=${outShape.contentToString()} " +
                "channelFirst=$channelFirst channels=$channels boxes=$numBoxes outClasses=$outputClassCount threads=$threads"
        )
    }

    private fun loadModel(assetName: String): ByteBuffer {
        val bytes = context.assets.open(assetName).use { it.readBytes() }
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.rewind()
        return buffer
    }

    private fun writeDebug(msg: String) {
        val f = debugLogFile ?: return
        runCatching { f.appendText("$msg\n") }
    }

    @Synchronized
    fun detect(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        if (closed) return emptyList()
        return try {
            if (bitmap.width == inW && bitmap.height == inH) {
                bitmap.getPixels(scaledPixels, 0, inW, 0, 0, inW, inH)
            } else {
                srcRect.set(0, 0, bitmap.width, bitmap.height)
                scaledCanvas.drawBitmap(bitmap, srcRect, dstRect, scalePaint)
                scaledBitmap.getPixels(scaledPixels, 0, inW, 0, 0, inW, inH)
            }

            fillInputBuffer()

            outputBuffer.rewind()
            interpreter.run(inputBuffer, outputBuffer)

            decodeAndNms(bitmap)
        } catch (t: Throwable) {
            Log.e(TAG, "detect error", t)
            writeDebug("detect error: ${t.javaClass.simpleName}: ${t.message}")
            emptyList()
        }
    }

    private fun fillInputBuffer() {
        val pixels = scaledPixels
        val n = pixels.size

        if (isFloatInput) {
            val arr = inputFloats!!
            if (isNchw) {
                var p = 0
                for (i in 0 until n) {
                    arr[p++] = ((pixels[i] shr 16) and 0xFF) * INV_255
                }
                for (i in 0 until n) {
                    arr[p++] = ((pixels[i] shr 8) and 0xFF) * INV_255
                }
                for (i in 0 until n) {
                    arr[p++] = (pixels[i] and 0xFF) * INV_255
                }
            } else {
                var p = 0
                for (i in 0 until n) {
                    val px = pixels[i]
                    arr[p++] = ((px shr 16) and 0xFF) * INV_255
                    arr[p++] = ((px shr 8) and 0xFF) * INV_255
                    arr[p++] = (px and 0xFF) * INV_255
                }
            }
            val fb = inputFloatBuffer!!
            fb.clear()
            fb.put(arr, 0, arr.size)
            inputBuffer.rewind()
        } else {
            val bytes = inputBytes!!
            if (isNchw) {
                var p = 0
                for (i in 0 until n) {
                    bytes[p++] = ((pixels[i] shr 16) and 0xFF).toByte()
                }
                for (i in 0 until n) {
                    bytes[p++] = ((pixels[i] shr 8) and 0xFF).toByte()
                }
                for (i in 0 until n) {
                    bytes[p++] = (pixels[i] and 0xFF).toByte()
                }
            } else {
                var p = 0
                for (i in 0 until n) {
                    val px = pixels[i]
                    bytes[p++] = ((px shr 16) and 0xFF).toByte()
                    bytes[p++] = ((px shr 8) and 0xFF).toByte()
                    bytes[p++] = (px and 0xFF).toByte()
                }
            }
            inputBuffer.rewind()
            inputBuffer.put(bytes)
            inputBuffer.rewind()
        }
    }

    private fun decodeAndNms(bitmap: Bitmap): List<DetectedObject> {
        val output = outputFloats
        output.rewind()

        val boxes = numBoxes
        val ch = channels
        val clsCnt = outputClassCount

        if (!loggedShape) {
            var maxCoord = 0f
            val testCount = minOf(boxes, 100)
            if (channelFirst) {
                for (i in 0 until testCount) {
                    for (c in 0 until 4) {
                        val v = output.get(c * boxes + i)
                        if (v > maxCoord) maxCoord = v
                    }
                }
            } else {
                for (i in 0 until testCount) {
                    val base = i * ch
                    for (c in 0 until 4) {
                        val v = output.get(base + c)
                        if (v > maxCoord) maxCoord = v
                    }
                }
            }
            coordsNormalized = maxCoord <= 2.0f
            loggedShape = true
            Log.d(TAG, "coordsNormalized=$coordsNormalized maxCoord=$maxCoord")
        }

        val confThreshold = OverlaySettings.confidence
        val iouThreshold = OverlaySettings.iou
        val classEnabled = OverlaySettings.classEnabled
        val enabledSize = classEnabled.size
        val maxObjects = OverlaySettings.maxObjects

        var count = 0
        var id = 1
        var worstIdx = 0
        var worstScore = Float.MAX_VALUE

        val objs = ArrayList<DetectedObject>(maxObjects)

        for (i in 0 until boxes) {
            var bestScore = 0f
            var bestCls = -1

            var cx: Float
            var cy: Float
            var w: Float
            var h: Float

            if (channelFirst) {
                var off = 4 * boxes + i
                for (c in 0 until clsCnt) {
                    val s = output.get(off)
                    if (s > bestScore) {
                        bestScore = s
                        bestCls = c
                    }
                    off += boxes
                }
                cx = output.get(i)
                cy = output.get(boxes + i)
                w = output.get(2 * boxes + i)
                h = output.get(3 * boxes + i)
            } else {
                val base = i * ch
                var off = base + 4
                for (c in 0 until clsCnt) {
                    val s = output.get(off + c)
                    if (s > bestScore) {
                        bestScore = s
                        bestCls = c
                    }
                }
                cx = output.get(base)
                cy = output.get(base + 1)
                w = output.get(base + 2)
                h = output.get(base + 3)
            }

            if (bestScore < confThreshold || bestCls < 0) continue
            if (bestCls >= enabledSize || !classEnabled[bestCls]) continue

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
                val k = count
                candBoxes[k * 4] = x1
                candBoxes[k * 4 + 1] = y1
                candBoxes[k * 4 + 2] = x2
                candBoxes[k * 4 + 3] = y2
                candScores[k] = bestScore
                candClass[k] = bestCls
                if (bestScore < worstScore) {
                    worstScore = bestScore
                    worstIdx = k
                }
                count++
            } else if (bestScore > worstScore) {
                val k = worstIdx
                candBoxes[k * 4] = x1
                candBoxes[k * 4 + 1] = y1
                candBoxes[k * 4 + 2] = x2
                candBoxes[k * 4 + 3] = y2
                candScores[k] = bestScore
                candClass[k] = bestCls

                worstIdx = 0
                worstScore = candScores[0]
                for (k2 in 1 until maxCandidates) {
                    val sc = candScores[k2]
                    if (sc < worstScore) {
                        worstScore = sc
                        worstIdx = k2
                    }
                }
            }
        }

        if (count == 0) return emptyList()

        for (i in 0 until count) candOrder[i] = i
        for (i in 1 until count) {
            val v = candOrder[i]
            val sv = candScores[v]
            var j = i - 1
            while (j >= 0 && candScores[candOrder[j]] < sv) {
                candOrder[j + 1] = candOrder[j]
                j--
            }
            candOrder[j + 1] = v
        }
        for (i in 0 until count) candRemoved[i] = false

        for (i in 0 until count) {
            val idx = candOrder[i]
            if (candRemoved[idx]) continue
            if (objs.size >= maxObjects) break

            val x1 = candBoxes[idx * 4]
            val y1 = candBoxes[idx * 4 + 1]
            val x2 = candBoxes[idx * 4 + 2]
            val y2 = candBoxes[idx * 4 + 3]
            val cls = candClass[idx]
            val score = candScores[idx]
            val rect = RectF(x1, y1, x2, y2)

            val displayName = classNames.getOrElse(cls) { "未知" }

            objs.add(
                DetectedObject(
                    id = id++,
                    classId = cls,
                    name = displayName,
                    status = computeStatus(cls, rect, bitmap),
                    confidence = score,
                    bbox = rect,
                    centerX = rect.centerX(),
                    centerY = rect.centerY()
                )
            )

            for (j in i + 1 until count) {
                val jdx = candOrder[j]
                if (candRemoved[jdx] || candClass[jdx] != cls) continue
                if (iou(
                        x1, y1, x2, y2,
                        candBoxes[jdx * 4], candBoxes[jdx * 4 + 1],
                        candBoxes[jdx * 4 + 2], candBoxes[jdx * 4 + 3]
                    ) > iouThreshold
                ) {
                    candRemoved[jdx] = true
                }
            }
        }

        return objs
    }

    private fun iou(
        ax1: Float, ay1: Float, ax2: Float, ay2: Float,
        bx1: Float, by1: Float, bx2: Float, by2: Float
    ): Float {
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
        return when {
            ClassConfig.isCandleClass(cls) -> candleStatus(rect, bitmap)
            ClassConfig.isWingClass(cls) -> "可收集"
            ClassConfig.isDyeClass(cls) -> ""
            ClassConfig.isChildClass(cls) -> ""
            ClassConfig.isFlowerClass(cls) -> ""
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

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        runCatching { interpreter.close() }
        runCatching { scaledBitmap.recycle() }
        modelBuffer = null
    }
}
