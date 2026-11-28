package com.cohelper

import android.content.Context
import android.os.Build
import com.cohelper.a11y.A11yModule
import com.cohelper.agent.AgentModule
import com.cohelper.conversation.ConversationModule
import com.cohelper.core.allowlist.installedAllowlistedApps
import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.ports.Clock
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.IdSource
import com.cohelper.core.ports.IstClock
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.Role
import com.cohelper.core.ports.SettingsStore
import com.cohelper.core.ports.UuidIdSource
import com.cohelper.core.settings.DataStoreSettingsStore
import com.cohelper.family.FamilyModule
import com.cohelper.flows.FlowsModule
import com.cohelper.log.LogModule
import com.cohelper.net.NetModule
import com.cohelper.reminders.RemindersModule
import com.cohelper.rules.RulesModule
import com.cohelper.setup.SetupModule
import com.cohelper.voice.VoiceCaptureModule
import com.cohelper.voice.VoiceOutputModule
import com.cohelper.voice.overlayStopSignals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * The app's object graph, built once in [CoHelperApp.onCreate] (plan > Android ports > Module pattern).
 *
 * Each lane owns one module file and edits only that file; this class only constructs the modules
 * (CH-50 wired the real parts through these constructor calls). Modules are constructed eagerly, in
 * dependency order, so their init blocks run at app start; their contents are lazy. A module that needs one
 * built after it reads it at first use, never in its constructor: RulesModule's consent asks through
 * ConversationModule's confirmation UI, and voice capture's stop signals come from the overlay.
 *
 * Background work started from a module's init block should use [appScope] (main thread, so it starts
 * only after the whole graph is built) and switch dispatchers inside, with `withContext(Dispatchers.IO)`.
 */
class AppGraph(val context: Context) {

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val clock: Clock = IstClock
    val ids: IdSource = UuidIdSource
    private val settingsStore = DataStoreSettingsStore(context.applicationContext, appScope)
    val settings: SettingsStore = settingsStore
    val phrases: Phrases = DefaultPhrases
    /** Builds every LogEvent: fresh UUIDs and +05:30 timestamps. */
    val events: EventFactory = EventFactory(clock, ids)
    /** Allowlisted apps installed on this phone, checked on each call (the conversation and grocery flow use it). */
    val installedApps: () -> List<String> = { installedAllowlistedApps(context) }

    /** Suspends until the stored settings have loaded, so the start route can follow the saved role. */
    suspend fun awaitSettingsLoaded() = settingsStore.awaitLoaded()

    val net = NetModule(this)
    val log = LogModule(this)
    val a11y = A11yModule(this)
    /** A press on the overlay's mic or stop button ends a recording early (read when a listen starts). */
    val voiceCapture = VoiceCaptureModule(this, stopSignals = overlayStopSignals { a11y.overlay.events })
    val voiceOutput = VoiceOutputModule(this)
    val rules = RulesModule(this)
    val agent = AgentModule(this)
    val flows = FlowsModule(this)
    val reminders = RemindersModule(this)
    val setup = SetupModule(this)
    val family = FamilyModule(this)
    val conversation = ConversationModule(this)

    /** Every debug action, paired with the name of the module that owns it, for the debug screen. */
    fun allDebugActions(): List<Pair<String, DebugAction>> = listOf(
        "core" to coreDebugActions,
        "net" to net.debugActions,
        "log" to log.debugActions,
        "a11y" to a11y.debugActions,
        "voice capture" to voiceCapture.debugActions,
        "voice output" to voiceOutput.debugActions,
        "rules" to rules.debugActions,
        "agent" to agent.debugActions,
        "flows" to flows.debugActions,
        "uber" to flows.uber.debugActions,
        "grocery" to flows.grocery.debugActions,
        "transit" to flows.transit.debugActions,
        "scam" to flows.scam.debugActions,
        "reminders" to reminders.debugActions,
        "setup" to setup.debugActions,
        "family" to family.debugActions,
        "conversation" to conversation.debugActions,
    ).flatMap { (module, actions) -> actions.map { module to it } }

    private val coreDebugActions: List<DebugAction> = listOf(
        DebugAction("Show settings") {
            val s = settings.settings.value
            buildString {
                appendLine("role: ${s.role}")
                appendLine("home language: ${s.homeLanguage.code}")
                appendLine("parent name set: ${s.parentName.isNotBlank()}")
                appendLine("paired (device token): ${s.deviceToken != null}")
                appendLine("joined as family (member token): ${s.memberToken != null}")
                appendLine("saved places: ${s.savedPlaces.size}, reminders: ${s.reminders.size}")
                appendLine("rehearsal: ${s.rehearsalMode}, cap: Rs ${s.spendingCapInr}")
                appendLine("demo timings: ${s.demoTimings}, agent for rides: ${s.useAgentForRides}")
            }.trim()
        },
        DebugAction("Show build info") {
            buildString {
                appendLine("version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), ${BuildConfig.BUILD_TYPE}")
                appendLine("backend configured: ${BuildConfig.BACKEND_BASE_URL.isNotBlank()}")
                appendLine("app key set: ${BuildConfig.APP_KEY.isNotBlank()}")
                appendLine("phone: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}")
            }.trim()
        },
        DebugAction("Show installed allowlisted apps") {
            installedApps().ifEmpty { listOf("none") }.joinToString("\n")
        },
        DebugAction("Reset role (setup opens next launch)") {
            settings.update { it.copy(role = Role.UNSET) }
            "Role reset to UNSET. Close the app and open it again to see setup."
        },
    )
}
