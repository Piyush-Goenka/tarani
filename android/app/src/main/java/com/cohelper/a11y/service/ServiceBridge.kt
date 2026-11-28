package com.cohelper.a11y.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The connected [CoHelperAccessibilityService], or null while the parent has not switched it on, or an OEM
 * battery killer or an app update has stopped it. The system creates the service, so this is how the rest
 * of the app reaches it: read [service] at the moment of use and never keep the instance.
 */
object ServiceBridge {

    private val current = MutableStateFlow<CoHelperAccessibilityService?>(null)

    val service: StateFlow<CoHelperAccessibilityService?> = current.asStateFlow()

    fun isConnected(): Boolean = current.value != null

    internal fun connected(service: CoHelperAccessibilityService) {
        current.value = service
    }

    /** Clears the bridge only if it still holds [service], so a newer instance that connected meanwhile stays. */
    internal fun disconnected(service: CoHelperAccessibilityService) {
        current.compareAndSet(service, null)
    }
}
