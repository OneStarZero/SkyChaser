package com.sky.chaser.permission

/**
 * 单个权限的检测结果。
 */
data class PermissionItem(
    val key: String,
    val title: String,
    val description: String,
    val granted: Boolean,
    val required: Boolean
)

/**
 * 全部权限状态快照，供悬浮窗与设置页同步展示。
 */
data class PermissionSnapshot(
    val overlay: Boolean = false,
    val mediaProjection: Boolean = false,
    val notification: Boolean = false,
    val storage: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val accessibility: Boolean = false
) {
    fun toItems(): List<PermissionItem> = listOf(
        PermissionItem(
            key = KEY_OVERLAY,
            title = "悬浮窗权限",
            description = "用于显示识别框、射线与主控面板",
            granted = overlay,
            required = true
        ),
        PermissionItem(
            key = KEY_MEDIA_PROJECTION,
            title = "屏幕捕获",
            description = "用于实时读取屏幕内容进行识别",
            granted = mediaProjection,
            required = true
        ),
        PermissionItem(
            key = KEY_NOTIFICATION,
            title = "通知权限",
            description = "前台服务运行所需的常驻通知",
            granted = notification,
            required = true
        ),
        PermissionItem(
            key = KEY_STORAGE,
            title = "存储权限",
            description = "用于导出日志与调试文件",
            granted = storage,
            required = false
        ),
        PermissionItem(
            key = KEY_BATTERY,
            title = "电池优化白名单",
            description = "避免后台被系统限制导致识别中断",
            granted = batteryOptimizationIgnored,
            required = false
        ),
        PermissionItem(
            key = KEY_ACCESSIBILITY,
            title = "无障碍服务",
            description = "手势注入开关启用时所需",
            granted = accessibility,
            required = false
        )
    )

    companion object {
        const val KEY_OVERLAY = "overlay"
        const val KEY_MEDIA_PROJECTION = "media_projection"
        const val KEY_NOTIFICATION = "notification"
        const val KEY_STORAGE = "storage"
        const val KEY_BATTERY = "battery"
        const val KEY_ACCESSIBILITY = "accessibility"
    }
}