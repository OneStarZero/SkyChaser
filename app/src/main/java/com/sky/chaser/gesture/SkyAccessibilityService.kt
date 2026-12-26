package com.sky.chaser.gesture
import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
class SkyAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
}
