package com.cohelper.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cohelper.core.ports.PhraseKey
import com.cohelper.ui.LocalAppGraph
import com.cohelper.ui.LocalNavController
import com.cohelper.ui.theme.BigOutlinedButton
import com.cohelper.ui.theme.ElderDimens

/** The parent's "what happened today" log, route "log". A placeholder until CH-24. */
@Composable
fun LogRoute() {
    val graph = LocalAppGraph.current
    val nav = LocalNavController.current
    val settings by graph.settings.settings.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize().padding(ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
    ) {
        Text(
            text = graph.phrases.get(PhraseKey.TODAY_LOG_LABEL, settings.homeLanguage),
            style = MaterialTheme.typography.headlineLarge,
        )
        Text(text = "Log screen placeholder (CH-24).", style = MaterialTheme.typography.bodyLarge)
        BigOutlinedButton(text = "Back", onClick = { nav.popBackStack() })
    }
}
