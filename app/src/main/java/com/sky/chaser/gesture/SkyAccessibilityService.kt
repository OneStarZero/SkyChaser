package com.sky.chaser.gesture

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * 无障碍服务占位：手势注入模块启用时挂载。
 * 本阶段只声明服务，不派发任何手势事件。
 */
class SkyAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}