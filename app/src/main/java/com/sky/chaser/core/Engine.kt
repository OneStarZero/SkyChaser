package com.sky.chaser.core

enum class Engine(val key: String, val label: String, val desc: String) {
    TFLITE(
        "tflite",
        "TFLite（默认）",
        "TensorFlow Lite FP32 模型。兼容性最好，依赖小，APK 体积较小；推理走 Java API，适合大多数设备。"
    ),
    NCNN(
        "ncnn",
        "NCNN（性能）",
        "腾讯 NCNN 原生推理，C++/NDK。CPU 推理可能更快，但 APK 体积更大，且需要额外 .so 与模型文件。"
    );

    companion object {
        fun fromKey(key: String?): Engine {
            return values().firstOrNull { it.key == key } ?: TFLITE
        }
    }
}