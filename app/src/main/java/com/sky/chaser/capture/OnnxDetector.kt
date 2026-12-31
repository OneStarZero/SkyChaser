package com.sky.chaser.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.sky.chaser.core.ModelSpec
import com.sky.chaser.core.OverlaySettings
import java.nio.FloatBuffer
import kotlin.math.max

class OnnxDetector(
    private val context: Context,
    private val model: ModelSpec
) : Detector {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val inputName: String
    private val inputH: Int
    private val inputW: Int
    private val isNchw: Boolean
    private val classNames = model.classNames

    private val scaledBitmap: Bitmap
    private val scaledCanvas: Canvas
    private val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val srcRect = Rect()
    private val dstRect: Rect
    private val pixels: IntArray

    init {
        val bytes = context.assets.open(model.mainFile).use { it.readBytes() }
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
        }
        session = env.createSession(bytes, options)
        inputName = session.inputNames.first()
        val info = session.inputInfo[inputName]?.info as? ai.onnxruntime.TensorInfo
        val shape = info?.shape ?: longArrayOf(1, 3, 640, 640)
        isNchw = shape.size == 4 && shape[1].toInt() == 3
        if (isNchw) {
            inputH = shape[2].toInt()
            inputW = shape[3].toInt()
        } else {
            inputH = shape[1].toInt()
            inputW = shape[2].toInt()
        }

        scaledBitmap = Bitmap.createBitmap(inputW, inputH, Bitmap.Config.ARGB_8888)
        scaledCanvas = Canvas(scaledBitmap)
        dstRect = Rect(0, 0, inputW, inputH)
        pixels = IntArray(inputW * inputH)
    }

    override fun detect(bitmap: Bitmap, frameIndex: Long): List<DetectedObject> {
        return try {
            srcRect.set(0, 0, bitmap.width, bitmap.height)
            scaledCanvas.drawBitmap(bitmap, srcRect, dstRect, scalePaint)
            scaledBitmap.getPixels(pixels, 0, inputW, 0, 0, inputW, inputH)

            val buffer = buildInputBuffer()
            val tensor = OnnxTensor.createTensor(env, buffer, longArrayOf(1, 3, inputH.toLong(), inputW.toLong()))
            val results = session.run(mapOf(inputName to tensor))
            val outTensor = results[0] as OnnxTensor
            val outShape = outTensor.info.shape
            val fb = outTensor.floatBuffer
            val out = decode(fb, outShape, bitmap)
            results.close()
            tensor.close()
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun buildInputBuffer(): FloatBuffer {
        val buf = FloatBuffer.allocate(3 * inputW * inputH)
        val n = inputW * inputH
        if (isNchw) {
            for (i in 0 until n) buf.put(((pixels[i] shr 16) and 0xFF) / 255f)
            for (i in 0 until n) buf.put(((pixels[i] shr 8) and 0xFF) / 255f)
            for (i in 0 until n) buf.put((pixels[i] and 0xFF) / 255f)
        } else {
            for (i in 0 until n) {
                val p = pixels[i]
                buf.put(((p shr 16) and 0xFF) / 255f)
                buf.put(((p shr 8) and 0xFF) / 255f)
                buf.put((p and 0xFF) / 255f)
            }
        }
        buf.rewind()
        return buf
    }

    private fun decode(fb: FloatBuffer, shape: LongArray, bitmap: Bitmap): List<DetectedObject> {
        val channels = classNames.size + 4
        val channelFirst = shape.size == 3 && shape[1].toInt() == channels
        val numBoxes = if (channelFirst) shape[2].toInt() else shape[1].toInt()
        val total = numBoxes * channels
        val data = FloatArray(total)
        fb.rewind()
        fb.get(data)

        val confThreshold = OverlaySettings.confidence
        val iouThreshold = OverlaySettings.iou
        val objs = mutableListOf<DetectedObject>()
        var id = 1

        val cand = mutableListOf<DetectedObject>()
        for (i in 0 until numBoxes) {
            var best = 0f
            var cls = -1
            for (c in 0 until classNames.size) {
                val s = if (channelFirst) data[(4 + c) * numBoxes + i] else data[i * channels + 4 + c]
                if (s > best) { best = s; cls = c }
            }
            if (best < confThreshold || cls < 0) continue
            if (!OverlaySettings.isClassEnabled(cls)) continue
            val cx = if (channelFirst) data[i] else data[i * channels]
            val cy = if (channelFirst) data[numBoxes + i] else data[i * channels + 1]
            val w = if (channelFirst) data[2 * numBoxes + i] else data[i * channels + 2]
            val h = if (channelFirst) data[3 * numBoxes + i] else data[i * channels + 3]
            val x1 = (cx - w / 2f) / inputW
            val y1 = (cy - h / 2f) / inputH
            val x2 = (cx + w / 2f) / inputW
            val y2 = (cy + h / 2f) / inputH
            if (x2 <= x1 || y2 <= y1) continue
            val rect = RectF(x1, y1, x2, y2)
            cand.add(
                DetectedObject(
                    id = id++,
                    classId = cls,
                    name = classNames[cls],
                    status = "",
                    confidence = best,
                    bbox = rect,
                    centerX = rect.centerX(),
                    centerY = rect.centerY()
                )
            )
        }

        cand.sortByDescending { it.confidence }
        val kept = mutableListOf<DetectedObject>()
        for (o in cand) {
            var drop = false
            for (k in kept) {
                if (k.classId == o.classId && iou(k.bbox, o.bbox) > iouThreshold) { drop = true; break }
            }
            if (!drop) kept.add(o)
            if (kept.size >= OverlaySettings.maxObjects) break
        }
        return kept
    }

    private fun iou(a: RectF, b: RectF): Float {
        val left = max(a.left, b.left)
        val top = max(a.top, b.top)
        val right = minOf(a.right, b.right)
        val bottom = minOf(a.bottom, b.bottom)
        val iw = right - left
        val ih = bottom - top
        if (iw <= 0f || ih <= 0f) return 0f
        val inter = iw * ih
        val union = a.width() * a.height() + b.width() * b.height() - inter
        return if (union <= 0f) 0f else inter / union
    }

    override fun release() {
        runCatching { session.close() }
    }
}