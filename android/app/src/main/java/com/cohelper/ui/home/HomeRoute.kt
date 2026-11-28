package com.cohelper.ui.home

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
import com.cohelper.ui.Routes
import com.cohelper.ui.longPressOpensDebug
import com.cohelper.ui.theme.BigButton
import com.cohelper.ui.theme.ElderDimens

/**
 * The parent's home screen, route "home". A placeholder until CH-15 builds HomeScreen and
 * HomeViewModel. Keep the long press on the title: it is the only way into the debug screen.
 */
@Composable
fun HomeRoute() {
    val graph = LocalAppGraph.current
    val nav = LocalNavController.current
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val lang = settings.homeLanguage

    Column(
        modifier = Modifier.fillMaxSize().padding(ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
    ) {
        Text(
            text = "Co-helper",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.longPressOpensDebug(nav),
        )
        Text(text = graph.phrases.get(PhraseKey.TAP_TO_SPEAK, lang), style = MaterialTheme.typography.bodyLarge)
        Text(text = "Home screen placeholder (CH-15).", style = MaterialTheme.typography.bodyLarge)
        BigButton(text = graph.phrases.get(PhraseKey.TODAY_LOG_LABEL, lang), onClick = { nav.navigate(Routes.LOG) })
    }
}
