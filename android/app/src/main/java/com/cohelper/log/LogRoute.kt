package com.cohelper.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cohelper.core.model.EventKind
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.ui.LocalAppGraph
import com.cohelper.ui.LocalNavController
import com.cohelper.ui.theme.BigButton
import com.cohelper.ui.theme.ElderDimens

/**
 * The parent's "what happened today" log, route "log" (Review Focus 3: the parent sees the same log
 * as the family). Today's events from this phone, newest first and live: each in the parent's own
 * words (summary_parent, falling back to summary_en), with the time in India time and an icon per
 * kind. High-risk rows are red and also carry a text label. While events wait for the network, a line
 * says how many. Text is at least 24sp and the back button is 64dp tall (plan > Elder UI).
 */
@Composable
fun LogRoute() {
    val graph = LocalAppGraph.current
    val nav = LocalNavController.current
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val events by graph.log.history.events.collectAsStateWithLifecycle()
    val pending by graph.log.queue.pending.collectAsStateWithLifecycle()
    val lang = settings.homeLanguage
    val rows = remember(events) { todayRows(events, graph.clock.nowMillis()) }

    LogScreen(
        title = graph.phrases.get(PhraseKey.TODAY_LOG_LABEL, lang),
        rows = rows,
        pending = pending,
        lang = lang,
        phrases = graph.phrases,
        onBack = { nav.popBackStack() },
    )
}

@Composable
private fun LogScreen(title: String, rows: List<LogRow>, pending: Int, lang: Lang, phrases: Phrases, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.semantics { heading() },
        )
        if (pending > 0) {
            Text(
                text = phrases.get(PhraseKey.LOG_PENDING, lang, pending.toString()),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (rows.isEmpty()) {
                item { Text(text = phrases.get(PhraseKey.LOG_EMPTY, lang), style = MaterialTheme.typography.bodyLarge) }
            }
            items(rows, key = { it.eventId }) { row -> LogRowCard(row, phrases.get(PhraseKey.IMPORTANT_LABEL, lang)) }
        }
        BigButton(text = phrases.get(PhraseKey.BACK_LABEL, lang), onClick = onBack)
    }
}

@Composable
private fun LogRowCard(row: LogRow, importantLabel: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (row.highRisk) colors.errorContainer else colors.surfaceVariant,
        contentColor = colors.onSurface,
        shape = MaterialTheme.shapes.medium,
        // One item for screen readers: time, label and text are read together.
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(
                imageVector = iconFor(row.kind),
                contentDescription = null, // decorative: the row's text says what happened
                tint = if (row.highRisk) colors.error else colors.primary,
                modifier = Modifier.size(36.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (row.time.isNotEmpty()) {
                        Text(text = row.time, style = MaterialTheme.typography.titleMedium)
                    }
                    if (row.highRisk) {
                        Text(
                            text = importantLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.error,
                        )
                    }
                }
                Text(text = row.text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** One icon per kind. The `when` is exhaustive, so a new EventKind cannot ship without one. */
private fun iconFor(kind: EventKind): ImageVector = when (kind) {
    EventKind.TASK_STARTED -> Icons.Filled.PlayArrow
    EventKind.TASK_STEP -> Icons.AutoMirrored.Filled.ArrowForward
    EventKind.CONFIRMATION_ASKED -> Icons.Filled.Info
    EventKind.CONFIRMATION_GIVEN -> Icons.Filled.ThumbUp
    EventKind.CONFIRMATION_DENIED -> Icons.Filled.Clear
    EventKind.ACTION_BLOCKED -> Icons.Filled.Lock
    EventKind.TASK_DONE -> Icons.Filled.CheckCircle
    EventKind.TASK_FAILED -> Icons.Filled.Warning
    EventKind.TASK_STOPPED -> Icons.Filled.Close
    EventKind.REMINDER_FIRED -> Icons.Filled.Notifications
    EventKind.REMINDER_TAKEN -> Icons.Filled.Done
    EventKind.REMINDER_MISSED -> Icons.Filled.Warning
    EventKind.SCAM_FLAGGED -> Icons.Filled.Search
    EventKind.SETUP_CHANGED -> Icons.Filled.Settings
}
