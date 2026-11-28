package com.cohelper.reminders

import android.content.Context
import android.os.PowerManager
import android.util.Log
import com.cohelper.AppGraph
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.ReminderAckSlots
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.EventLog
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Role
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Medicine reminders (CH-22): alarms that speak, a full-screen "Le liya" card, and escalation (a repeat
 * after 10 minutes, then reminder_missed with risk high after 20; 30 s and 60 s with demo timings).
 *
 * - [rescheduleAll]: setup calls it after editing reminders. It also runs at every app start, and
 *   BootReceiver runs it after a reboot or an app update.
 * - [ackExecutor]: the REMINDER_ACK executor ("dawai le li"); the conversation's router (CH-15) picks it up.
 * - The alarm, the escalation worker, the card and the notification action come in through [onAlarm],
 *   [onEscalation] and [markTaken].
 * - Debug actions: a test reminder in 1 minute with demo timings, the reminder status, and "dawai le li".
 */
class RemindersModule(private val graph: AppGraph) {

    private val context: Context = graph.context.applicationContext

    /** Which occurrences fired and which were taken. */
    val store: ReminderStateStore by lazy { ReminderStateStore(context) }

    /** One AlarmManager.setAlarmClock alarm per enabled reminder. */
    val scheduler: ReminderScheduler by lazy { ReminderScheduler(context) }

    val notifications: ReminderNotifications by lazy { ReminderNotifications(context) }

    /** Reminder events go to the app's event log; the last few are also kept for the debug screen. */
    private val eventLog = RecentReminderEvents { graph.log.eventLog }

    val coordinator: ReminderCoordinator by lazy {
        ReminderCoordinator(
            store = store,
            log = eventLog,
            events = graph.events,
            phrases = graph.phrases,
            settings = graph.settings,
            clock = graph.clock,
            speech = graph.voiceOutput.speechOutput,
            effects = AndroidReminderEffects(context, scheduler, notifications, EscalationQueue(context), ::speakInProcess),
            onError = { step, e -> Log.w(TAG, "reminder step failed: $step", e) },
        )
    }

    /**
     * Marks a reminder taken and stops its repeat, family alert, card and voice: "dawai le li" through
     * [ackExecutor], and "Le liya" on the card or the notification through [markTaken].
     */
    val acknowledger: ReminderAckExecutor by lazy {
        ReminderAckExecutor(store, eventLog, graph.events, graph.phrases, onTaken = { coordinator.afterTaken(it) })
    }

    /** The REMINDER_ACK executor for the conversation's router. Typed as CH-02 declared it; never null now. */
    val ackExecutor: TaskExecutor? get() = acknowledger

    @Volatile
    private var settingsLoaded = false

    /** Registers the next alarm of every enabled reminder and cancels the others. Setup calls it after editing reminders. */
    fun rescheduleAll() {
        if (settingsLoaded) {
            scheduleFromSettings()
        } else {
            // Read before the settings load, the reminder list is empty and every alarm would be cancelled.
            graph.appScope.launch { safely("reschedule") { rescheduleAllWhenLoaded() } }
        }
    }

    /** [rescheduleAll] once the stored settings have loaded (after a reboot or an update). */
    suspend fun rescheduleAllWhenLoaded() {
        graph.awaitSettingsLoaded()
        scheduleFromSettings()
    }

    /** ReminderReceiver: an alarm rang. */
    suspend fun onAlarm(alarm: ReminderAlarm): Occurrence? {
        graph.awaitSettingsLoaded()
        return coordinator.onAlarm(alarm)
    }

    /** EscalationWorker: a repeat or missed step came due. */
    suspend fun onEscalation(step: EscalationStep, occurrence: Occurrence) {
        graph.awaitSettingsLoaded()
        coordinator.onEscalation(step, occurrence)
    }

    /** "Le liya" on the card, or the notification's action. False when it was already taken. */
    suspend fun markTaken(occurrence: Occurrence): Boolean {
        graph.awaitSettingsLoaded()
        return acknowledger.acknowledge(occurrence, graph.settings.settings.value.homeLanguage)
    }

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Fire test reminder in 1 min (demo timings)") { fireTestReminder() },
        DebugAction("Show reminder status") { status() },
        DebugAction("Mark the latest reminder taken (like saying dawai le li)") { acknowledgeLatest() },
    )

    private fun scheduleFromSettings() =
        scheduler.scheduleAll(graph.settings.settings.value.reminders, ReminderMath.atZone(graph.clock.nowMillis()))

    private fun speakInProcess(text: String, lang: Lang) {
        graph.appScope.launch {
            safely("speak") {
                withTimeoutOrNull(ReminderCoordinator.SPEAK_TIMEOUT_MS) { graph.voiceOutput.speechOutput.speak(text, lang) }
            }
        }
    }

    private suspend fun fireTestReminder(): String {
        graph.awaitSettingsLoaded()
        val at = graph.clock.nowMillis() + TEST_DELAY_MS
        notifications.ensureChannels()
        scheduler.scheduleTest(TEST_LABEL, at)
        val taken = graph.phrases.get(PhraseKey.REMINDER_TAKEN_LABEL, graph.settings.settings.value.homeLanguage)
        return buildString {
            appendLine("Test reminder \"$TEST_LABEL\" rings at ${clockTime(at)} India time, in 1 minute.")
            appendLine("Unless \"$taken\" is tapped, it repeats at +30 s and logs reminder_missed (risk high) at +60 s.")
            appendLine("Turn the screen off now to see the full-screen card.")
            append(phoneChecks())
        }
    }

    private suspend fun status(): String {
        graph.awaitSettingsLoaded()
        val settings = graph.settings.settings.value
        val now = ReminderMath.atZone(graph.clock.nowMillis())
        return buildString {
            appendLine(
                "Demo timings: " +
                    if (settings.demoTimings) "on (repeat +30 s, family alert +60 s)" else "off (repeat +10 min, family alert +20 min)",
            )
            if (settings.reminders.isEmpty()) appendLine("No reminders saved yet (setup, Reminders).")
            for (r in settings.reminders) {
                val next = if (r.enabled) ReminderMath.nextTrigger(r.times, now) else null
                val whenText = when {
                    !r.enabled -> "switched off"
                    next == null -> "no valid time"
                    else -> "next ${dayAndTime(next, now)}"
                }
                appendLine("${r.label} at ${r.times.joinToString()}: $whenText, alarm set: ${yesNo(scheduler.isScheduled(r.id))}")
            }
            appendLine("Test reminder alarm set: ${yesNo(scheduler.isScheduled(ReminderScheduler.TEST_ID))}")
            val last = store.latestFired()?.let { store.occurrence(it) }
            appendLine(last?.let { "Last fired: ${it.label} at ${clockTime(it.firedAtMillis)}, taken: ${yesNo(it.taken)}" } ?: "Nothing fired yet.")
            val recent = eventLog.snapshot()
            if (recent.isNotEmpty()) {
                appendLine("Reminder events since the app started:")
                recent.forEach { e ->
                    appendLine("${e.client_ts.substringAfter('T').take(8)} ${e.kind.code} (risk ${e.risk.code}): ${e.summary_en}")
                }
            }
            append(phoneChecks())
        }
    }

    private suspend fun acknowledgeLatest(): String {
        graph.awaitSettingsLoaded()
        val settings = graph.settings.settings.value
        val task = TaskContext(
            taskId = "debug-reminder-ack",
            intent = Intent.REMINDER_ACK,
            slots = encodeSlots(ReminderAckSlots(taken = true)),
            lang = settings.homeLanguage,
            rehearsal = settings.rehearsalMode,
            spendingCapInr = settings.spendingCapInr,
        )
        return when (val outcome = acknowledger.run(task)) {
            is TaskOutcome.Done -> "Done: ${outcome.summaryEn}"
            is TaskOutcome.Failed -> "Failed (${outcome.reason}): ${outcome.sayParent}"
            else -> outcome.toString()
        }
    }

    /** What on this phone can stop a reminder from ringing, showing or arriving on time. */
    private fun phoneChecks(): String = buildString {
        appendLine(
            "Exact alarms: " +
                if (scheduler.canScheduleExact()) "allowed" else "NOT allowed, reminders may ring late (Settings, Apps, Co-helper, Alarms and reminders)",
        )
        appendLine("Notifications: " + if (notifications.notificationsAllowed()) "on" else "OFF, so no card and no heads-up")
        appendLine("Full-screen card: " + if (notifications.fullScreenAllowed()) "allowed" else "not allowed, heads-up only")
        append(
            "Battery: " +
                if (batteryUnrestricted()) "unrestricted" else "optimized, the phone may delay or block reminders",
        )
    }

    private fun batteryUnrestricted(): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    private inline fun safely(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "reminders: $what failed", e)
        }
    }

    private companion object {
        const val TAG = "CoHelperReminders"
        const val TEST_LABEL = "Test dawai"
        const val TEST_DELAY_MS = 60_000L
        val HH_MM_SS: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
        val HH_MM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun clockTime(millis: Long): String = ReminderMath.atZone(millis).format(HH_MM_SS)

        fun yesNo(value: Boolean): String = if (value) "yes" else "no"

        fun dayAndTime(at: ZonedDateTime, now: ZonedDateTime): String {
            val day = when (at.toLocalDate()) {
                now.toLocalDate() -> "today"
                now.toLocalDate().plusDays(1) -> "tomorrow"
                else -> at.toLocalDate().toString()
            }
            return "$day ${at.format(HH_MM)}"
        }
    }

    init {
        // At every app start: the reminder channels (so they can be set up before the first reminder) and
        // the alarms, which also brings them back when the boot broadcast was blocked (MIUI autostart off).
        graph.appScope.launch {
            safely("start") {
                graph.awaitSettingsLoaded()
                settingsLoaded = true
                if (graph.settings.settings.value.role != Role.FAMILY) notifications.ensureChannels()
                scheduleFromSettings()
            }
        }
    }
}

/**
 * Hands every event to the app's event log and keeps the last [CAPACITY] in memory, so the debug screen
 * shows the reminder events even before the parent log screen (CH-24) is in. Never blocks, never throws.
 */
private class RecentReminderEvents(private val target: () -> EventLog) : EventLog {

    private val recent = ArrayDeque<LogEvent>()

    override fun append(event: LogEvent) {
        synchronized(recent) {
            recent.addLast(event)
            while (recent.size > CAPACITY) recent.removeFirst()
        }
        Log.i(TAG, "${event.kind.code} (risk ${event.risk.code}): ${event.summary_en}")
        target().append(event)
    }

    fun snapshot(): List<LogEvent> = synchronized(recent) { recent.toList() }

    private companion object {
        const val TAG = "CoHelperReminders"
        const val CAPACITY = 20
    }
}
