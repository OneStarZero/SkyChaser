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
    val accessibility: Boolean = false
) {
    fun toItems(): List<PermissionItem> = listOf(
        PermissionItem(
            PermissionChecker.KEY_OVERLAY,
            "悬浮窗",
            "显示识别框与主控",
            overlay,
            true
        ),
        PermissionItem(
            PermissionChecker.KEY_MEDIA_PROJECTION,
            "屏幕捕获",
            "读取屏幕画面",
            mediaProjection,
            true
        ),
        PermissionItem(
            PermissionChecker.KEY_NOTIFICATION,
            "通知",
            "前台服务常驻通知",
            notification,
            true
        ),
        PermissionItem(
            PermissionChecker.KEY_ACCESSIBILITY,
            "无障碍",
            "手势注入所需，默认关闭",
            accessibility,
            false
        )
    )
}