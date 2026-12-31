package com.sky.chaser.core

import android.app.AlertDialog
import android.content.Context
import android.view.ContextThemeWrapper
import android.view.WindowManager
import com.sky.chaser.capture.ClassConfig

object ModelPicker {

    fun show(context: Context, isOverlay: Boolean, onPicked: (ModelSpec) -> Unit) {
        ModelRegistry.load(context, force = true)
        val tasks = ModelRegistry.tasks()
        if (tasks.isEmpty()) {
            UiKit.showDetailDialog(
                context,
                "未找到模型",
                "请将模型放入 assets/models/ 后重试。\n\n" +
                    "命名示例：YOLOv8_FP32_通用.tflite / YOLOv8_NCNN_蜡烛.param"
            )
            return
        }
        val themed = ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        val current = ModelRegistry.findById(OverlaySettings.activeModelId)

        val taskLabels = tasks.map { task ->
            val mark = if (current?.task == task) "  ✓" else ""
            val count = ModelRegistry.all().count { it.task == task }
            "$task（$count 个模型）$mark"
        }.toTypedArray()

        val taskDialog = AlertDialog.Builder(themed)
            .setTitle("选择模型 · 任务")
            .setItems(taskLabels) { _, which ->
                showFormats(themed, context, isOverlay, tasks[which], onPicked)
            }
            .setNegativeButton("取消", null)
            .create()
        showDialog(taskDialog, isOverlay)
    }

    private fun showFormats(
        themed: Context,
        rawContext: Context,
        isOverlay: Boolean,
        task: String,
        onPicked: (ModelSpec) -> Unit
    ) {
        val formats = ModelRegistry.formats(task)
        if (formats.isEmpty()) return
        val labels = formats.map { f ->
            val count = ModelRegistry.variants(task, f).size
            val desc = when (f) {
                "tflite" -> "TensorFlow Lite · 兼容性最好"
                "ncnn" -> "NCNN · CPU 性能优先"
                "onnx" -> "ONNX Runtime · 跨框架"
                else -> f
            }
            "$desc（$count 个）"
        }.toTypedArray()

        val dialog = AlertDialog.Builder(themed)
            .setTitle("选择模型 · 格式 / $task")
            .setItems(labels) { _, which ->
                showVariants(themed, rawContext, isOverlay, task, formats[which], onPicked)
            }
            .setNegativeButton("返回", null)
            .create()
        showDialog(dialog, isOverlay)
    }

    private fun showVariants(
        themed: Context,
        rawContext: Context,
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
            "${spec.variant} · ${spec.id}$mark"
        }.toTypedArray()

        val dialog = AlertDialog.Builder(themed)
            .setTitle("选择模型 · 变体 / $task / $format")
            .setItems(labels) { _, which ->
                val spec = variants[which]
                OverlaySettings.setActiveModel(rawContext.applicationContext, spec)
                ClassConfig.loadForModel(spec.classNames)
                onPicked(spec)
            }
            .setNegativeButton("返回", null)
            .create()
        showDialog(dialog, isOverlay)
    }

    private fun showDialog(dialog: AlertDialog, isOverlay: Boolean) {
        if (isOverlay) {
            runCatching {
                dialog.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            }
        }
        dialog.show()
    }
}