package com.sky.chaser.core

import android.content.Context
import android.content.res.AssetManager
import com.sky.chaser.capture.ClassConfig

data class ModelSpec(
    val id: String,
    val version: String,
    val format: String,
    val task: String,
    val variant: String,
    val mainFile: String,
    val binFile: String? = null,
    val inputSize: Int = 640,
    val classNames: Array<String>
) {
    val displayName: String
        get() = "$version · $task · $format · $variant"
}

object ModelRegistry {

    private var models: List<ModelSpec> = emptyList()
    private var loaded = false

    fun load(context: Context, force: Boolean = false) {
        if (loaded && !force) return
        loaded = true

        val am = context.assets
        val files = mutableListOf<String>()
        collectAssets(am, "models", files)
        if (files.isEmpty()) collectAssets(am, "", files, onlyTop = true)

        val byBase = mutableMapOf<String, MutableList<String>>()
        for (f in files) {
            val low = f.lowercase()
            if (!(low.endsWith(".tflite") || low.endsWith(".onnx") ||
                        low.endsWith(".param") || low.endsWith(".bin"))
            ) continue
            val base = f.substringBeforeLast('.')
            byBase.getOrPut(base) { mutableListOf() }.add(f)
        }

        val list = mutableListOf<ModelSpec>()
        for ((base, paths) in byBase) {
            val parsed = parseBaseName(base) ?: continue
            val format = parsed[0]
            val version = parsed[1]
            val task = parsed[2]
            val variant = parsed[3]

            val main: String?
            val bin: String?
            when (format) {
                "tflite" -> {
                    main = paths.firstOrNull { it.lowercase().endsWith(".tflite") }
                    bin = null
                }
                "onnx" -> {
                    main = paths.firstOrNull { it.lowercase().endsWith(".onnx") }
                    bin = null
                }
                "ncnn" -> {
                    main = paths.firstOrNull { it.lowercase().endsWith(".param") }
                    bin = paths.firstOrNull { it.lowercase().endsWith(".bin") }
                }
                else -> continue
            }
            if (main == null) continue
            if (format == "ncnn" && bin == null) continue

            val classes = loadClassNames(context, task, base)
            list.add(
                ModelSpec(
                    id = base,
                    version = version,
                    format = format,
                    task = task,
                    variant = variant,
                    mainFile = main,
                    binFile = bin,
                    inputSize = 640,
                    classNames = classes
                )
            )
        }

        models = list.sortedWith(
            compareBy<ModelSpec> { taskOrder(it.task) }
                .thenBy { formatOrder(it.format) }
                .thenBy { variantOrder(it.variant) }
        )
    }

    private fun collectAssets(
        am: AssetManager,
        prefix: String,
        out: MutableList<String>,
        onlyTop: Boolean = false
    ) {
        val children = runCatching { am.list(prefix) }.getOrNull() ?: return
        for (name in children) {
            val path = if (prefix.isBlank()) name else "$prefix/$name"
            val sub = runCatching { am.list(path) }.getOrNull()
            if (sub != null && sub.isNotEmpty()) {
                if (!onlyTop) collectAssets(am, path, out)
            } else {
                out.add(path)
            }
        }
    }

    /**
     * 解析规则：YOLOv8_第二部分_任务[.后缀去掉]
     * 第二部分可能是 FP32 / FP16 / INT8 / NCNN / ONNX / TFLITE
     */
    private fun parseBaseName(base: String): List<String>? {
        val parts = base.split("_")
        if (parts.size < 3) return null
        val version = parts[0]
        val p1 = parts[1].uppercase()
        val p2 = parts[2]

        val format: String
        var variant = "默认"
        when {
            p1.contains("NCNN") -> format = "ncnn"
            p1.contains("ONNX") -> format = "onnx"
            p1.contains("TFLITE") -> format = "tflite"
            p1.contains("FP32") || p1.contains("FP16") || p1.contains("INT8") ||
                    p1.contains("UINT8") || p1.contains("BF16") -> {
                format = "tflite"
                variant = p1
            }
            else -> return null
        }
        val task = normalizeTask(p2)
        return listOf(format, version, task, variant)
    }

    private fun normalizeTask(raw: String): String {
        val low = raw.lowercase()
        return when {
            raw.contains("动作") || low.contains("action") -> "动作"
            raw.contains("蜡烛") || low.contains("candle") -> "蜡烛"
            raw.contains("通用") || low.contains("general") || low.contains("common") -> "通用"
            else -> raw
        }
    }

    private fun loadClassNames(context: Context, task: String, base: String): Array<String> {
        val candidates = listOf(
            "models/classes_${task}.txt",
            "models/${task}_classes.txt",
            "models/classes_${base}.txt"
        )
        for (path in candidates) {
            val text = runCatching {
                context.assets.open(path).bufferedReader().use { it.readText() }
            }.getOrNull()
            if (!text.isNullOrBlank()) {
                val names = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
                if (names.isNotEmpty()) return names.toTypedArray()
            }
        }
        return defaultClassNames(task)
    }

    private fun defaultClassNames(task: String): Array<String> {
        return when (task) {
            "通用" -> arrayOf("小黑", "染料花", "普通花", "红蜡烛", "光之子", "白蜡烛", "金人")
            "蜡烛" -> arrayOf("红蜡烛", "白蜡烛", "季节蜡烛")
            "动作" -> arrayOf("动作")
            else -> arrayOf("目标")
        }
    }

    fun all(): List<ModelSpec> = models

    fun tasks(): List<String> = models.map { it.task }.distinct()

    fun formats(task: String): List<String> =
        models.filter { it.task == task }.map { it.format }.distinct()

    fun variants(task: String, format: String): List<ModelSpec> =
        models.filter { it.task == task && it.format == format }

    fun findById(id: String): ModelSpec? = models.firstOrNull { it.id == id }

    fun default(): ModelSpec? = models.firstOrNull()

    private fun taskOrder(t: String) = when (t) {
        "动作" -> 0
        "蜡烛" -> 1
        "通用" -> 2
        else -> 9
    }

    private fun formatOrder(f: String) = when (f) {
        "tflite" -> 0
        "ncnn" -> 1
        "onnx" -> 2
        else -> 9
    }

    private fun variantOrder(v: String) = when {
        v.startsWith("FP32") -> 0
        v.startsWith("INT8") -> 1
        else -> 2
    }
}