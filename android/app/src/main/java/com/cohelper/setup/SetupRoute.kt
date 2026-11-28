package com.cohelper.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.cohelper.core.ports.Role
import com.cohelper.ui.LocalAppGraph
import com.cohelper.ui.LocalNavController
import com.cohelper.ui.Routes
import com.cohelper.ui.theme.BigButton
import com.cohelper.ui.theme.ElderDimens
import kotlinx.coroutines.launch

/**
 * One-time setup, route "setup", shown while the role is UNSET. A placeholder until CH-23: it only asks
 * the first question, who uses this phone, saves the role and opens that mode's start route.
 */
@Composable
fun SetupRoute() {
    val graph = LocalAppGraph.current
    val nav = LocalNavController.current
    val scope = rememberCoroutineScope()

    fun choose(role: Role, route: String) {
        scope.launch {
            graph.settings.update { it.copy(role = role) }
            nav.navigate(route) { popUpTo(Routes.SETUP) { inclusive = true } }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
    ) {
        Text(text = "Co-helper setup", style = MaterialTheme.typography.headlineLarge)
        Text(text = "Setup placeholder (CH-23). Who uses this phone?", style = MaterialTheme.typography.bodyLarge)
        BigButton(text = "This phone is for my parent", onClick = { choose(Role.PARENT, Routes.HOME) })
        BigButton(text = "I am family", onClick = { choose(Role.FAMILY, Routes.FAMILY) })
    }
}
