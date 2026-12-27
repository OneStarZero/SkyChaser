package com.sky.chaser.capture

import android.content.Context
import java.util.Locale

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

    private fun listRootAssets(context: Context): List<String> {
        return runCatching {
            context.assets.list("")?.toList() ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun listModels(context: Context): List<ModelDetail> {
        val names = listRootAssets(context)
        val map = LinkedHashMap<String, Entry>()

        fun entryOf(category: String): Entry {
            return map.getOrPut(category.uppercase(Locale.US)) {
                Entry(category.uppercase(Locale.US))
            }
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

        return map.values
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
    }

    fun findTflite(context: Context, preferredCategory: String?): TfliteModel? {
        val models = listModels(context).filter { it.tfliteAsset != null }
        if (models.isEmpty()) return null

        val chosen = if (!preferredCategory.isNullOrBlank()) {
            models.firstOrNull { it.category.equals(preferredCategory, ignoreCase = true) }
        } else null

        val model = chosen ?: models.first()
        return TfliteModel(model.tfliteAsset!!, model.category)
    }

    fun findNcnn(context: Context, preferredCategory: String?): NcnnModel? {
        val models = listModels(context).filter {
            it.ncnnParamAsset != null && it.ncnnBinAsset != null
        }
        if (models.isEmpty()) return null

        val chosen = if (!preferredCategory.isNullOrBlank()) {
            models.firstOrNull { it.category.equals(preferredCategory, ignoreCase = true) }
        } else null

        val model = chosen ?: models.first()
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
        return runCatching {
            context.assets.openFd(name).use { fd -> fd.length }
        }.getOrDefault(0L)
    }
}
