package com.cohelper.flows.grocery

import com.cohelper.AppGraph
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.GroceryItem
import com.cohelper.core.model.GrocerySlots
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Risk
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskContext
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.TaskOutcome

/**
 * The grocery flow with Cash on Delivery (CH-19): [executor] runs the GROCERY intent, and FlowsModule
 * registers it. It reads the screen and acts through the accessibility lane (CH-11), every action passing
 * the rules and the consent gate (CH-16), and picks the app from AppGraph.installedApps. Its notes about
 * steps that went differently than asked reach the family log as task_step events.
 */
class GroceryModule(private val graph: AppGraph) {

    private val flow: GroceryFlow by lazy {
        GroceryFlow(
            reader = graph.a11y.screenReader,
            guarded = graph.rules.guardedExecutor(graph.a11y.executor),
            consent = graph.rules.consent,
            phrases = graph.phrases,
            overlay = graph.a11y.overlay,
            installedApps = graph.installedApps,
            logStep = { task, note ->
                graph.log.eventLog.append(graph.events.event(task.taskId, EventKind.TASK_STEP, Risk.NONE, note, null, task.lang))
            },
        )
    }

    val executor: TaskExecutor? get() = flow

    val debugActions: List<DebugAction> = listOf(
        // Always a rehearsal, whatever the setting says: this button never places a real order.
        DebugAction("Grocery rehearsal: 1 kg capsicum") {
            describeOutcome(flow.run(groceryRehearsalTask(graph.settings.settings.value, graph.ids.next())))
        },
    )
}

/** The debug action's task: 1 kg capsicum in whichever grocery app is installed, in rehearsal whatever the settings say. */
internal fun groceryRehearsalTask(settings: AppSettings, taskId: String): TaskContext = TaskContext(
    taskId = taskId,
    intent = Intent.GROCERY,
    slots = encodeSlots(GrocerySlots(listOf(GroceryItem("capsicum", 1.0, "kg")), "any")),
    lang = settings.homeLanguage,
    rehearsal = true,
    spendingCapInr = settings.spendingCapInr,
)

/** One line for the debug screen. */
internal fun describeOutcome(outcome: TaskOutcome): String = when (outcome) {
    is TaskOutcome.RehearsalComplete -> "Rehearsal complete: ${outcome.sayParent}"
    is TaskOutcome.Done -> "Done: ${outcome.summaryEn}"
    is TaskOutcome.Failed -> "Failed (${outcome.reason}): ${outcome.sayParent}"
    TaskOutcome.Stopped -> "Stopped"
}
