package com.cohelper.setup

import android.os.Build
import com.cohelper.AppGraph
import com.cohelper.core.ports.DebugAction

/**
 * The setup wizard and pairing (CH-23): [pairing] for the Pair screen, and the permission checklist
 * built from the phone's live status, which the Permissions screen and the debug screen show.
 */
class SetupModule(private val graph: AppGraph) {

    /** POST /pair through NetModule's backend client; stores the device token and links in settings. */
    val pairing: PairingService by lazy { PairingService(graph.net.backend, graph.settings) }

    /** The six flags now. Accessibility is A11yModule.serviceReady (false until CH-11 wires it). */
    fun liveStatus(): PermissionStatus =
        SetupSystem.liveStatus(graph.context, { graph.a11y.serviceReady() }, graph.settings.settings.value)

    /** Always six rows, in ChecklistKey order, from the live status. */
    fun checklist(): List<ChecklistItem> = PermissionChecklist.evaluate(liveStatus())

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Show checklist") { describeChecklist() },
    )

    private fun describeChecklist(): String = buildString {
        appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${SetupSystem.deviceName()}")
        for (item in checklist()) {
            append(item.key.name).append(": ")
            if (item.ok) {
                appendLine("on")
            } else {
                append("OFF, fix ").append(item.fixAction)
                if (item.key == ChecklistKey.ACCESSIBILITY) {
                    append(" (switched on in Settings: ")
                    append(if (SetupSystem.accessibilityEnabledInSettings(graph.context)) "yes" else "no").append(')')
                }
                appendLine()
            }
        }
        val autostart = SetupSystem.autostartComponents()
        append("OEM autostart screen: ")
        append(if (autostart.isEmpty()) "none (App info)" else autostart.joinToString { (pkg, cls) -> "$pkg/$cls" })
    }.trim()
}
