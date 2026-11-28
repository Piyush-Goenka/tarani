package com.cohelper.setup

/** The six things setup must turn on, in the order the checklist shows them. */
enum class ChecklistKey { MIC, NOTIFICATIONS, ACCESSIBILITY, EXACT_ALARM, BATTERY, PAIRED }

/**
 * What the phone reports right now (SetupSystem.liveStatus reads it). [accessibility] is true only while
 * the accessibility service is connected (A11yModule.serviceReady), not merely switched on in Settings.
 */
data class PermissionStatus(
    val mic: Boolean,
    val notifications: Boolean,
    val accessibility: Boolean,
    val exactAlarm: Boolean,
    val batteryUnrestricted: Boolean,
    val paired: Boolean,
)

/**
 * One checklist row. [fixAction] is what its "Fix" button does: a Settings intent action, a runtime
 * permission as "runtime:<permission>", or [PermissionChecklist.PAIR_ACTION] to go back to pairing.
 */
data class ChecklistItem(val key: ChecklistKey, val ok: Boolean, val fixAction: String)

/** Pure: turns a [PermissionStatus] into the checklist rows. Android specifics live in SetupSystem. */
object PermissionChecklist {

    const val RUNTIME_PREFIX = "runtime:"
    const val PAIR_ACTION = "setup:pair"

    // The values of Manifest.permission and Settings.ACTION_* constants, spelled out so this object
    // stays free of Android classes (and testable on the JVM). Two of them only exist on newer
    // Android versions; SetupSystem guards them with Build.VERSION.SDK_INT.
    const val FIX_MIC = RUNTIME_PREFIX + "android.permission.RECORD_AUDIO"
    const val FIX_NOTIFICATIONS = RUNTIME_PREFIX + "android.permission.POST_NOTIFICATIONS" // a runtime request on API 33+
    const val FIX_ACCESSIBILITY = "android.settings.ACCESSIBILITY_SETTINGS"
    const val FIX_EXACT_ALARM = "android.settings.REQUEST_SCHEDULE_EXACT_ALARM" // API 31+
    const val FIX_BATTERY = "android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"

    /** Always all six rows, in [ChecklistKey] order. */
    fun evaluate(s: PermissionStatus): List<ChecklistItem> = ChecklistKey.entries.map { key ->
        when (key) {
            ChecklistKey.MIC -> ChecklistItem(key, s.mic, FIX_MIC)
            ChecklistKey.NOTIFICATIONS -> ChecklistItem(key, s.notifications, FIX_NOTIFICATIONS)
            ChecklistKey.ACCESSIBILITY -> ChecklistItem(key, s.accessibility, FIX_ACCESSIBILITY)
            ChecklistKey.EXACT_ALARM -> ChecklistItem(key, s.exactAlarm, FIX_EXACT_ALARM)
            ChecklistKey.BATTERY -> ChecklistItem(key, s.batteryUnrestricted, FIX_BATTERY)
            ChecklistKey.PAIRED -> ChecklistItem(key, s.paired, PAIR_ACTION)
        }
    }

    /** The permission named by a "runtime:<permission>" fix action, or null for any other action. */
    fun runtimePermission(fixAction: String): String? =
        fixAction.takeIf { it.startsWith(RUNTIME_PREFIX) }?.removePrefix(RUNTIME_PREFIX)
}
