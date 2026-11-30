package com.cohelper.a11y.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Co-helper's accessibility service, declared in the manifest with res/xml/accessibility_service_config.xml.
 * It only publishes itself through [ServiceBridge] while connected: the screen reader, the executor and
 * the overlay (CH-12) use it from there. Events are ignored; the app reads the screen when it needs to.
 * Never set isAccessibilityTool, and never describe the app as a disability tool.
 */
class CoHelperAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        ServiceBridge.connected(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        ServiceBridge.disconnected(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ServiceBridge.disconnected(this)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
