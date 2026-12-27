package com.sky.chaser.capture

import android.content.Context
import java.io.BufferedReader

object ClassConfig {

    data class ClassDef(
        val id: Int,
        val rawName: String,
        val displayName: String
    )

    private var loaded = false
    private var classes: List<ClassDef> = emptyList()

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val list = mutableListOf<ClassDef>()
        try {
            context.assets.open("sky_data.yaml").bufferedReader().use { reader: BufferedReader ->
                val lines = reader.readLines()
                var inNames = false
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.startsWith("names:")) {
                        inNames = true
                        continue
                    }
                    if (inNames) {
                        if (trimmed.isEmpty() || trimmed.startsWith("path:") || trimmed.startsWith("train:") ||
                            trimmed.startsWith("val:") || trimmed.startsWith("test:") || trimmed.startsWith("nc:")
                        ) {
                            break
                        }
                        val idx = trimmed.indexOf(':')
                        if (idx > 0) {
                            val idStr = trimmed.substring(0, idx).trim()
                            val raw = trimmed.substring(idx + 1).trim().trim('\'', '"')
                            val id = idStr.toIntOrNull() ?: continue
                            list.add(ClassDef(id, raw, displayOf(raw)))
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }

        if (list.isEmpty()) {
            val fallback = arrayOf(
                "dark_child", "dye_flower", "normal_flower",
                "red_candle", "sky_child", "white_candle", "wing_light"
            )
            fallback.forEachIndexed { idx, name ->
                list.add(ClassDef(idx, name, displayOf(name)))
            }
        }

        classes = list.sortedBy { it.id }
    }

    fun getClasses(): List<ClassDef> = classes

    fun getDisplayNames(): Array<String> = classes.map { it.displayName }.toTypedArray()

    fun getRawNames(): Array<String> = classes.map { it.rawName }.toTypedArray()

    fun size(): Int = classes.size

    fun isCandleClass(classId: Int): Boolean {
        val raw = classes.getOrNull(classId)?.rawName ?: return false
        return raw == "red_candle" || raw == "white_candle" || raw == "seasonal_candle"
    }

    fun isDyeClass(classId: Int): Boolean {
        val raw = classes.getOrNull(classId)?.rawName ?: return false
        return raw == "dye_flower" || raw == "dye_butterfly"
    }

    fun isWingClass(classId: Int): Boolean {
        val raw = classes.getOrNull(classId)?.rawName ?: return false
        return raw == "wing_light"
    }

    fun isChildClass(classId: Int): Boolean {
        val raw = classes.getOrNull(classId)?.rawName ?: return false
        return raw == "sky_child" || raw == "dark_child"
    }

    fun isFlowerClass(classId: Int): Boolean {
        val raw = classes.getOrNull(classId)?.rawName ?: return false
        return raw == "normal_flower"
    }

    fun isPersonClass(classId: Int): Boolean {
        val raw = classes.getOrNull(classId)?.rawName ?: return false
        return raw == "person" || raw == "player"
    }

    private fun displayOf(raw: String): String {
        return when (raw) {
            "dark_child" -> "小黑"
            "dye_flower" -> "染料花"
            "dye_butterfly" -> "染料蝴蝶"
            "normal_flower" -> "普通花"
            "red_candle" -> "红蜡烛"
            "white_candle" -> "白蜡烛"
            "seasonal_candle" -> "季节蜡烛"
            "sky_child" -> "光之子"
            "wing_light" -> "金人"
            "player" -> "玩家"
            "person" -> "玩家"
            "candle" -> "蜡烛"
            "dye" -> "染料"
            else -> raw
        }
    }
}
