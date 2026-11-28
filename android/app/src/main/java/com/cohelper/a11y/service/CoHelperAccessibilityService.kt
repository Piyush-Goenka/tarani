package com.cohelper.a11y.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Co-helper's accessibility service, declared in the manifest with res/xml/accessibility_service_config.xml.
 * A stub until CH-11, which publishes the connected service through ServiceBridge.
 * Never set isAccessibilityTool, and never describe the app as a disability tool.
 */
class CoHelperAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
