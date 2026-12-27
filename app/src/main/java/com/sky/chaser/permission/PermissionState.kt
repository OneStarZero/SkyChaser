package com.sky.chaser.permission

data class PermissionItem(
    val key: String,
    val title: String,
    val desc: String,
    val granted: Boolean,
    val required: Boolean
)

data class PermissionSnapshot(
    val overlay: Boolean = false,
    val mediaProjection: Boolean = false,
    val notification: Boolean = false,
    val accessibility: Boolean = false,
    val batteryOptimization: Boolean = false
) {
    fun toItems(): List<PermissionItem> = listOf(
        PermissionItem(
            PermissionChecker.KEY_OVERLAY,
            "悬浮窗权限",
            "显示识别框、射线与主控面板",
            overlay,
            true
        ),
        PermissionItem(
            PermissionChecker.KEY_MEDIA_PROJECTION,
            "屏幕捕获",
            "实时读取画面进行识别",
            mediaProjection,
            true
        ),
        PermissionItem(
            PermissionChecker.KEY_NOTIFICATION,
            "通知权限",
            "前台服务常驻通知",
            notification,
            true
        ),
        PermissionItem(
            PermissionChecker.KEY_ACCESSIBILITY,
            "无障碍服务",
            "手势注入开关启用所需",
            accessibility,
            false
        ),
        PermissionItem(
            PermissionChecker.KEY_BATTERY,
            "后台保活",
            "关闭电池优化，避免 ColorOS 后台冻结",
            batteryOptimization,
            false
        )
    )
}
