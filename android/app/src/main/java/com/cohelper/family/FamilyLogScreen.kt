package com.cohelper.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.cohelper.core.model.ActionRow
import com.cohelper.core.model.Risk
import com.cohelper.ui.LocalAppGraph
import com.cohelper.ui.theme.AlertRed
import com.cohelper.ui.theme.BigOutlinedButton
import com.cohelper.ui.theme.ElderDimens
import com.cohelper.ui.theme.SafeGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The full log inside the app (human decision 2026-11-28, plan > Decisions 8): every event from
 * /family-feed, newest first, with the hash chain checked on this phone. It reads the view key from the
 * dashboard link saved at join, refreshes every 5 s while open and on a pull, and keeps the loaded
 * events on screen when the network drops.
 */
@Composable
fun FamilyLogScreen(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val family = graph.family
    val viewKey = ViewKey.fromDashboardUrl(settings.dashboardUrl)

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = ElderDimens.ScreenPadding)) {
        Text("Full log", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = ElderDimens.ScreenPadding))
        BigOutlinedButton(text = "Back", onClick = onBack, modifier = Modifier.padding(vertical = 12.dp))
        when {
            !family.backendConfigured -> Text("The backend is not set up yet.", style = MaterialTheme.typography.bodyLarge)
            viewKey == null -> Text("Join your family first.", style = MaterialTheme.typography.bodyLarge)
            else -> LogContent(family.familyLog(viewKey), settings.familyParentName)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogContent(log: FamilyLog, savedParentName: String?) {
    val state by log.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var pulling by remember { mutableStateOf(false) }

    // Every 5 s while the screen is in front; it stops in the background and when the screen closes.
    LaunchedEffect(log, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                log.refresh()
                delay(REFRESH_MS)
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = pulling,
        onRefresh = {
            scope.launch {
                pulling = true
                try {
                    log.refresh()
                } finally {
                    pulling = false
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val parent = state.parentName ?: savedParentName
            if (parent != null) item { Text("$parent's phone", style = MaterialTheme.typography.titleMedium) }
            item {
                Text(
                    state.lastSeen?.let { "Phone last seen ${FamilyTime.format(it)}" } ?: "The phone has not checked in yet.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (state.events.isNotEmpty()) {
                item {
                    val broken = state.brokenAtSeq
                    Text(
                        FamilyLogText.chainLine(broken),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (broken == null) SafeGreen else AlertRed,
                    )
                }
            }
            state.error?.let { code -> item { Banner(FamilyLogText.errorLine(code)) } }
            item {
                BigOutlinedButton(
                    text = if (state.loading) "Loading..." else "Refresh",
                    onClick = { scope.launch { log.refresh() } },
                    enabled = !state.loading,
                )
            }
            if (state.events.isEmpty() && state.error == null) {
                item {
                    Text(
                        if (state.loading) "Loading the log..." else "No events yet.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            items(state.events, key = { it.seq }) { row -> EventRow(row) }
        }
    }
}

/** One event: when it happened on the parent's phone, what happened, and the risk in words. */
@Composable
private fun EventRow(row: ActionRow) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(FamilyTime.format(row.client_ts), style = MaterialTheme.typography.bodySmall)
            FamilyLogText.riskLabel(row.risk)?.let { label ->
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (row.risk == Risk.HIGH) AlertRed else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(row.summary_en, style = MaterialTheme.typography.bodyLarge)
        HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
    }
}

private const val REFRESH_MS = 5_000L
