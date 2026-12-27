package com.sky.chaser.capture

import android.content.Context
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object ModelAssets {

    private const val PREFIX = "OneStar_YOLOv8n_SkyFurryChase_"
    private const val TFLITE_EXT = ".tflite"
    private const val PARAM_EXT = ".param"
    private const val BIN_EXT = ".bin"

    data class TfliteModel(
        val assetName: String,
        val category: String
    )

    data class NcnnModel(
        val paramAsset: String,
        val binAsset: String,
        val category: String
    )

    data class ModelDetail(
        val category: String,
        val tfliteAsset: String?,
        val tfliteBytes: Long,
        val ncnnParamAsset: String?,
        val ncnnBinAsset: String?,
        val ncnnBytes: Long
    )

    private class Entry(val category: String) {
        var tfliteAsset: String? = null
        var tfliteBytes: Long = 0L
        var paramAsset: String? = null
        var binAsset: String? = null
        var ncnnBytes: Long = 0L
    }

    private val sizeCache = ConcurrentHashMap<String, Long>()

    @Volatile
    private var modelsCache: List<ModelDetail>? = null

    private val cacheLock = Any()

    private fun listRootAssets(context: Context): List<String> {
        return runCatching {
            context.assets.list("")?.toList() ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun listModels(context: Context): List<ModelDetail> {
        modelsCache?.let { return it }
        synchronized(cacheLock) {
            modelsCache?.let { return it }

            val names = listRootAssets(context)
            val map = LinkedHashMap<String, Entry>()

            fun entryOf(category: String): Entry {
                val key = category.uppercase(Locale.US)
                return map.getOrPut(key) { Entry(key) }
            }

            for (name in names) {
                if (!name.startsWith(PREFIX, ignoreCase = true)) continue
                when {
                    name.endsWith(TFLITE_EXT, ignoreCase = true) -> {
                        val cat = categoryOf(name, TFLITE_EXT)
                        val e = entryOf(cat)
                        e.tfliteAsset = name
                        e.tfliteBytes = assetSize(context, name)
                    }
                    name.endsWith(PARAM_EXT, ignoreCase = true) -> {
                        val cat = categoryOf(name, PARAM_EXT)
                        val e = entryOf(cat)
                        e.paramAsset = name
                        e.ncnnBytes += assetSize(context, name)
                    }
                    name.endsWith(BIN_EXT, ignoreCase = true) -> {
                        val cat = categoryOf(name, BIN_EXT)
                        val e = entryOf(cat)
                        e.binAsset = name
                        e.ncnnBytes += assetSize(context, name)
                    }
                }
            }

            val result = map.values
                .filter { it.tfliteAsset != null || (it.paramAsset != null && it.binAsset != null) }
                .map {
                    ModelDetail(
                        category = it.category,
                        tfliteAsset = it.tfliteAsset,
                        tfliteBytes = it.tfliteBytes,
                        ncnnParamAsset = it.paramAsset,
                        ncnnBinAsset = it.binAsset,
                        ncnnBytes = it.ncnnBytes
                    )
                }
                .sortedBy { it.category }

            modelsCache = result
            return result
        }
    }

    fun findTflite(context: Context, preferredCategory: String?): TfliteModel? {
        val models = listModels(context)
        val chosen = if (!preferredCategory.isNullOrBlank()) {
            models.firstOrNull {
                it.tfliteAsset != null && it.category.equals(preferredCategory, ignoreCase = true)
            }
        } else null
        val model = chosen
            ?: models.firstOrNull { it.tfliteAsset != null }
            ?: return null
        return TfliteModel(model.tfliteAsset!!, model.category)
    }

    fun findNcnn(context: Context, preferredCategory: String?): NcnnModel? {
        val models = listModels(context)
        val chosen = if (!preferredCategory.isNullOrBlank()) {
            models.firstOrNull {
                it.ncnnParamAsset != null && it.ncnnBinAsset != null &&
                    it.category.equals(preferredCategory, ignoreCase = true)
            }
        } else null
        val model = chosen
            ?: models.firstOrNull { it.ncnnParamAsset != null && it.ncnnBinAsset != null }
            ?: return null
        return NcnnModel(model.ncnnParamAsset!!, model.ncnnBinAsset!!, model.category)
    }

    fun categoryDescription(category: String): String {
        return when (category.uppercase(Locale.US)) {
            "FP32" -> "FP32 高精度：检测精度最高，模型体积最大，推理较慢。"
            "FP16" -> "FP16 均衡：精度接近 FP32，体积更小，推理更快。"
            "INT8" -> "INT8 极速：体积最小，推理最快，精度略有下降。"
            else -> "$category 模型：按文件名自动识别。"
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "未知大小"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    private fun categoryOf(fileName: String, ext: String): String {
        val withoutPrefix = if (fileName.startsWith(PREFIX, ignoreCase = true)) {
            fileName.substring(PREFIX.length)
        } else fileName
        val body = if (withoutPrefix.endsWith(ext, ignoreCase = true)) {
            withoutPrefix.substring(0, withoutPrefix.length - ext.length)
        } else withoutPrefix
        return body.ifBlank { "UNKNOWN" }.uppercase(Locale.US)
    }

    private fun assetSize(context: Context, name: String): Long {
        sizeCache[name]?.let { return it }

        val fdSize = runCatching {
            context.assets.openFd(name).use { fd -> fd.length }
        }.getOrNull() ?: 0L

        val size = if (fdSize > 0L) {
            fdSize
        } else {
            // 压缩 asset 时 openFd 会抛异常，回退为流式统计
            runCatching {
                context.assets.open(name).use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                    }
                    total
                }
            }.getOrDefault(0L)
        }

        sizeCache[name] = size
        return size
    }
}
