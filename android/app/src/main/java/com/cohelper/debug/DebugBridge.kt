package com.cohelper.debug

import com.cohelper.a11y.screen.NodeView
import com.cohelper.a11y.screen.ScreenSerializer
import com.cohelper.core.json.ContractJson
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.DebugAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.io.File

/** What one adb broadcast asks the bridge to do. */
internal sealed interface BridgeCommand {
    /** Write the active window to `<name>.xml` (uiautomator format) and `<name>.json` (the ScreenSnapshot). */
    data class Dump(val name: String) : BridgeCommand

    /** Run the debug action with this label, as the debug screen shows it ("a11y: Overlay demo"). */
    data class Run(val label: String) : BridgeCommand

    /** Write every debug action's label to actions.txt. */
    data object ListActions : BridgeCommand

    /** A broadcast the bridge cannot act on; [reason] is logged and returned to adb. */
    data class Invalid(val reason: String) : BridgeCommand
}

/** One read of the active window: its tree, package, display size and rotation, and when it was read. */
internal class ScreenCapture(
    val root: NodeView,
    val pkg: String,
    val width: Int,
    val height: Int,
    val rotation: Int,
    val capturedAt: String,
)

/**
 * The adb debug bridge (CH-28) minus Android: [DebugBridgeReceiver] parses the broadcast with [parse] and
 * hands the command to [execute], which does the work, logs one line through [log], and returns that line.
 *
 * - Every file goes to [dir] (the app's external `files/dumps`, which adb can pull).
 * - [capture] is blocking and is called on [io], where the tree is also walked: each node query is a call
 *   into the app on screen.
 * - A RUN calls the action in the caller's context (the receiver uses the app scope, on the main thread,
 *   as the debug screen does). It never throws: a failing action is reported as "failed: ...".
 */
internal class DebugBridge(
    private val dir: File,
    private val actions: () -> List<Pair<String, DebugAction>>,
    private val serviceOn: () -> Boolean,
    private val capture: () -> ScreenCapture?,
    private val log: (String) -> Unit,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {

    suspend fun execute(command: BridgeCommand): String = report(
        when (command) {
            is BridgeCommand.Dump -> dump(command.name)
            is BridgeCommand.Run -> run(command.label)
            BridgeCommand.ListActions -> list()
            is BridgeCommand.Invalid -> command.reason
        },
    )

    private fun report(line: String): String {
        log(line)
        return line
    }

    private suspend fun dump(name: String): String = withContext(io) {
        if (!serviceOn()) {
            return@withContext "DUMP $name: service off, nothing written (switch on Co-helper in Settings > Accessibility)"
        }
        try {
            val screen = capture() ?: return@withContext "DUMP $name: no active window, nothing written"
            // Both files come from the same reading of the tree; nothing is written until both are ready.
            val snapshot = ScreenSerializer.serialize(screen.root, screen.pkg, screen.width, screen.height, screen.capturedAt)
            val xml = UiautomatorXml.write(screen.root, screen.rotation)
            val json = PrettyJson.encodeToString(ScreenSnapshot.serializer(), snapshot)
            dir.mkdirs()
            val xmlFile = File(dir, "$name.xml").apply { writeText(xml) }
            val jsonFile = File(dir, "$name.json").apply { writeText(json) }
            "DUMP $name: ${snapshot.pkg}, ${snapshot.nodes.size} nodes, wrote ${xmlFile.path} and ${jsonFile.path}"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "DUMP $name: failed: ${describe(e)}"
        }
    }

    private suspend fun run(label: String): String {
        val line = when (val match = findAction(actions(), label)) {
            is ActionMatch.Found -> {
                saveLastRun("RUN ${match.label}: running")
                "RUN ${match.label}: ${runCatchingText(match.action)}"
            }
            ActionMatch.NotFound -> "RUN $label: no such action (labels match exactly; LIST writes them all to actions.txt)"
            is ActionMatch.Ambiguous -> "RUN $label: matches ${match.labels.joinToString(", ")}; send the full label"
        }
        saveLastRun(line)
        return line
    }

    private suspend fun runCatchingText(action: DebugAction): String = try {
        action.run()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        "failed: ${describe(e)}"
    }

    private suspend fun saveLastRun(line: String) = writeFile(LAST_RUN_FILE, "$line\n")

    private suspend fun list(): String {
        val labels = actions().map { (module, action) -> debugLabel(module, action) }
        val file = writeFile(ACTIONS_FILE, labels.joinToString("") { "$it\n" })
        return "LIST: ${labels.size} actions, wrote ${file.path}"
    }

    private suspend fun writeFile(name: String, text: String): File = withContext(io) {
        dir.mkdirs()
        File(dir, name).apply { writeText(text) }
    }

    companion object {
        const val TAG = "CoHelperDebug"
        const val ACTION_DUMP = "com.cohelper.debug.DUMP"
        const val ACTION_RUN = "com.cohelper.debug.RUN"
        const val ACTION_LIST = "com.cohelper.debug.LIST"
        const val EXTRA_NAME = "name"
        const val EXTRA_LABEL = "label"

        /** The folder under the app's external files dir: /sdcard/Android/data/com.cohelper.app/files/dumps. */
        const val DUMPS_DIR = "dumps"
        const val LAST_RUN_FILE = "last-run.txt"
        const val ACTIONS_FILE = "actions.txt"

        /** A DUMP without a name writes screen.xml and screen.json. */
        const val DEFAULT_DUMP_NAME = "screen"

        /**
         * How long a broadcast waits for its work before it returns to adb. The system declares an ANR when a
         * receiver holds a broadcast past 10 s (foreground queue) or 60 s (background), so this stays under both.
         */
        const val DEADLINE_MS = 8_000L

        /** A file name only: no path separators, no leading dot, at most 80 characters. */
        private val DUMP_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,79}")

        private val PrettyJson = Json(ContractJson) { prettyPrint = true }

        /** The command for a broadcast's action and its `name` and `label` extras. */
        fun parse(action: String?, name: String?, label: String?): BridgeCommand = when (action) {
            ACTION_DUMP -> {
                val dumpName = name?.trim().takeUnless { it.isNullOrEmpty() } ?: DEFAULT_DUMP_NAME
                if (DUMP_NAME.matches(dumpName)) {
                    BridgeCommand.Dump(dumpName)
                } else {
                    BridgeCommand.Invalid(
                        "DUMP: name \"$dumpName\" is not allowed; use up to 80 letters, digits, '.', '_' or '-', not starting with '.'",
                    )
                }
            }
            ACTION_RUN ->
                if (label.isNullOrEmpty()) BridgeCommand.Invalid("RUN: missing label (--es label '<module>: <label>')") else BridgeCommand.Run(label)
            ACTION_LIST -> BridgeCommand.ListActions
            else -> BridgeCommand.Invalid("unknown action \"$action\"; send $ACTION_DUMP, $ACTION_RUN or $ACTION_LIST")
        }
    }
}

/** The label the debug screen shows for an action, such as "a11y: Overlay demo". */
internal fun debugLabel(module: String, action: DebugAction): String = "$module: ${action.label}"

internal sealed interface ActionMatch {
    data class Found(val label: String, val action: DebugAction) : ActionMatch
    data object NotFound : ActionMatch
    data class Ambiguous(val labels: List<String>) : ActionMatch
}

/**
 * The action whose full label ("a11y: Overlay demo") equals [label] exactly. Failing that, the one action
 * whose bare label ("Overlay demo") does, when only one has it.
 */
internal fun findAction(actions: List<Pair<String, DebugAction>>, label: String): ActionMatch {
    val labelled = actions.map { (module, action) -> debugLabel(module, action) to action }
    labelled.firstOrNull { it.first == label }?.let { return ActionMatch.Found(it.first, it.second) }
    val bare = labelled.filter { it.second.label == label }
    return when (bare.size) {
        0 -> ActionMatch.NotFound
        1 -> ActionMatch.Found(bare[0].first, bare[0].second)
        else -> ActionMatch.Ambiguous(bare.map { it.first })
    }
}

/**
 * Starts [work] in this scope and calls [finish] exactly once: with the work's text when it ends within
 * [deadlineMs], else with [late] at the deadline. The deadline does not cancel the work, which runs on
 * (and logs its own result). Work that throws finishes with "failed: ...".
 */
internal fun CoroutineScope.launchWithDeadline(
    deadlineMs: Long,
    late: String,
    work: suspend () -> String,
    finish: (String) -> Unit,
): Job {
    val result = async {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "failed: ${describe(e)}"
        }
    }
    return launch {
        var text = late
        try {
            text = withTimeoutOrNull(deadlineMs) { result.await() } ?: late
        } finally {
            finish(text)
        }
    }
}

/** What adb hears back when [command] outlives [deadlineMs]. */
internal fun stillRunning(command: BridgeCommand, deadlineMs: Long): String {
    val head = when (command) {
        is BridgeCommand.Dump -> "DUMP ${command.name}"
        is BridgeCommand.Run -> "RUN ${command.label}"
        BridgeCommand.ListActions -> "LIST"
        is BridgeCommand.Invalid -> "broadcast"
    }
    val where = if (command is BridgeCommand.Run) "logcat (tag ${DebugBridge.TAG}) and ${DebugBridge.LAST_RUN_FILE}" else "logcat (tag ${DebugBridge.TAG})"
    return "$head: still running after ${deadlineMs / 1000} s; the result goes to $where"
}

/** The broadcast's result data is a Binder payload that `am broadcast` prints, so it stays short. */
internal const val MAX_RESULT_DATA = 2_000
private const val CLIPPED = "... (clipped; the full text is in logcat)"

internal fun clipForResult(text: String): String =
    if (text.length <= MAX_RESULT_DATA) text else text.take(MAX_RESULT_DATA - CLIPPED.length) + CLIPPED

private fun describe(e: Exception): String = "${e::class.simpleName}: ${e.message}"
