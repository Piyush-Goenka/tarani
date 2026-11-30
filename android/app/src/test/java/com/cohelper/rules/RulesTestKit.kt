package com.cohelper.rules

import com.cohelper.core.model.Category
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.ScreenNode
import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.TaskContext
import kotlinx.serialization.json.JsonObject

// Shared builders for the rules tests. The fixture screens come from com.cohelper.testing.Fixtures (CH-10);
// the action builders (tapText, typeInto, ...) live in DefaultRulesEngineTest, because com.cohelper.testing
// has FixturePhone predicates with the same names and different meanings.

/** A running task with the app defaults: Hindi, a ₹1,500 cap and rehearsal on. */
internal fun task(
    stopRequested: Boolean = false,
    stepCount: Int = 0,
    granted: Set<Category> = emptySet(),
    rehearsal: Boolean = true,
    capInr: Int = 1500,
    lang: Lang = Lang.HI,
) = TaskContext(
    taskId = "task-1", intent = Intent.RIDE, slots = JsonObject(emptyMap()), lang = lang,
    confirmationsGranted = granted, stepCount = stepCount, rehearsal = rehearsal,
    spendingCapInr = capInr, stopRequested = stopRequested,
)

/** One node as CH-10's ScreenSerializer emits it. res_id stays blank: no rule reads it. */
internal fun node(
    id: Int = 0,
    parent: Int? = null,
    text: String = "",
    desc: String = "",
    cls: String = "android.widget.TextView",
    bounds: List<Int> = listOf(0, 0, 100, 100),
    clickable: Boolean = false,
    editable: Boolean = false,
    scrollable: Boolean = false,
    checked: Boolean? = null,
    selected: Boolean = false,
    sensitive: Boolean = false,
) = ScreenNode(
    id = id, parent = parent, text = text, desc = desc, res_id = "", cls = cls, bounds = bounds,
    clickable = clickable, editable = editable, scrollable = scrollable, checked = checked,
    selected = selected, enabled = true, sensitive = sensitive,
)

internal fun snapshotOf(pkg: String, vararg nodes: ScreenNode) = ScreenSnapshot(
    pkg = pkg, captured_at = "2026-11-28T10:00:00+05:30", width = 1080, height = 2400,
    nodes = nodes.toList(), screenshot_b64 = null,
)

/** A copy in which every node whose text is [from] reads [to] instead. */
internal fun ScreenSnapshot.withText(from: String, to: String): ScreenSnapshot =
    copy(nodes = nodes.map { if (it.text == from) it.copy(text = to) else it })

/** The one node whose text is exactly [text]; fails when there is none or more than one. */
internal fun ScreenSnapshot.byText(text: String): ScreenNode = nodes.single { it.text == text }
