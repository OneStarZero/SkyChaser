package com.sky.chaser.capture

import android.content.Context

object ClassConfig {

    data class ClassDef(
        val id: Int,
        val rawName: String,
        val displayName: String
    )

    private var loaded = false
    private var classes: List<ClassDef> = emptyList()

    fun load(context: Context) {
        if (loaded && classes.isNotEmpty()) return
        loaded = true
        if (classes.isEmpty()) {
            val fallback = arrayOf("小黑", "染料花", "普通花", "红蜡烛", "光之子", "白蜡烛", "金人")
            classes = fallback.mapIndexed { idx, name -> ClassDef(idx, name, name) }
        }
    }

    fun loadForModel(names: Array<String>) {
        loaded = true
        classes = names.mapIndexed { idx, name ->
            ClassDef(idx, name, name)
        }
    }

    fun getClasses(): List<ClassDef> = classes

    fun getDisplayNames(): Array<String> = classes.map { it.displayName }.toTypedArray()

    fun getRawNames(): Array<String> = classes.map { it.rawName }.toTypedArray()

    fun size(): Int = classes.size

    fun isCandleClass(classId: Int): Boolean {
        val raw = classes.getOrNull(classId)?.rawName ?: return false
        return raw.contains("蜡烛") || raw.contains("candle", ignoreCase = true)
    }

    fun isWingClass(classId: Int): Boolean {
        val raw = classes.getOrNull(classId)?.rawName ?: return false
        return raw.contains("金人") || raw.contains("光之翼") ||
                raw.contains("wing", ignoreCase = true)
    }

    fun isDyeClass(classId: Int): Boolean {
        val raw = classes.getOrNull(classId)?.rawName ?: return false
        return raw.contains("染料") || raw.contains("dye", ignoreCase = true)
    }
}