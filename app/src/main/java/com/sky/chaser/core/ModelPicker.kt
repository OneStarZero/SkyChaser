package com.sky.chaser.core

import android.content.Context
import android.view.ContextThemeWrapper
import com.sky.chaser.capture.ClassConfig

object ModelPicker {

    fun show(context: Context, isOverlay: Boolean, onPicked: (ModelSpec) -> Unit) {
        ModelRegistry.load(context, force = true)
        val tasks = ModelRegistry.tasks()
        if (tasks.isEmpty()) {
            SkyDialog.show(
                context,
                "未找到模型",
                message = "请将模型放入 assets/models/ 后重试。\n\n命名示例：\nYOLOv8_FP32_通用.tflite\nYOLOv8_NCNN_蜡烛.param\nYOLOv8_ONNX_动作.onnx",
                positive = "知道了",
                isOverlay = isOverlay
            )
            return
        }
        val current = ModelRegistry.findById(OverlaySettings.activeModelId)

        val taskLabels = tasks.map { task ->
            val mark = if (current?.task == task) "  ✓" else ""
            val count = ModelRegistry.all().count { it.task == task }
            "$task（$count 个）$mark"
        }.toTypedArray()

        SkyDialog.show(
            context = context,
            title = "选择模型 · 任务",
            items = taskLabels,
            onItem = { which ->
                showFormats(context, isOverlay, tasks[which], onPicked)
            },
            negative = "取消",
            isOverlay = isOverlay
        )
    }

    private fun showFormats(
        context: Context,
        isOverlay: Boolean,
        task: String,
        onPicked: (ModelSpec) -> Unit
    ) {
        val formats = ModelRegistry.formats(task)
        if (formats.isEmpty()) return
        val labels = formats.map { f ->
            val count = ModelRegistry.variants(task, f).size
            val desc = when (f) {
                "tflite" -> "TFLite"
                "ncnn" -> "NCNN"
                "onnx" -> "ONNX"
                else -> f
            }
            "$desc（$count 个）"
        }.toTypedArray()

        SkyDialog.show(
            context = context,
            title = "选择模型 · 格式 / $task",
            items = labels,
            onItem = { which ->
                showVariants(context, isOverlay, task, formats[which], onPicked)
            },
            negative = "返回",
            isOverlay = isOverlay
        )
    }

    private fun showVariants(
        context: Context,
        isOverlay: Boolean,
        task: String,
        format: String,
        onPicked: (ModelSpec) -> Unit
    ) {
        val variants = ModelRegistry.variants(task, format)
        if (variants.isEmpty()) return
        val currentId = OverlaySettings.activeModelId
        val labels = variants.map { spec ->
            val mark = if (spec.id == currentId) "  ✓" else ""
            "${spec.variant}  ${spec.id}$mark"
        }.toTypedArray()

        SkyDialog.show(
            context = context,
            title = "选择模型 · 变体 / $task / $format",
            items = labels,
            onItem = { which ->
                val spec = variants[which]
                OverlaySettings.setActiveModel(context.applicationContext, spec)
                ClassConfig.loadForModel(spec.classNames)
                onPicked(spec)
            },
            negative = "返回",
            isOverlay = isOverlay
        )
    }
}