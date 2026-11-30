package com.cohelper.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cohelper.ui.theme.BigButton
import com.cohelper.ui.theme.BigOutlinedButton
import com.cohelper.ui.theme.ElderDimens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Every module's debug actions (AppGraph.allDebugActions). Tapping one runs it and shows the text it
 * returns. Reached only by a long press on a screen title, so parents never see it.
 */
@Composable
fun DebugScreen() {
    val graph = LocalAppGraph.current
    val nav = LocalNavController.current
    val actions = remember(graph) { graph.allDebugActions() }
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf("Tap an action to run it.") }

    Column(
        modifier = Modifier.fillMaxSize().padding(ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Debug", style = MaterialTheme.typography.headlineMedium)
        BigOutlinedButton(text = "Back", onClick = { nav.popBackStack() })
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = running?.let { "Running: $it" } ?: result,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()).padding(12.dp),
            )
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(actions) { (module, action) ->
                val label = "$module: ${action.label}"
                BigButton(text = label, enabled = running == null, onClick = {
                    scope.launch {
                        running = label
                        result = try {
                            action.run()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            "$label failed: ${e::class.simpleName}: ${e.message}"
                        } finally {
                            running = null
                        }
                    }
                })
            }
        }
    }
}
