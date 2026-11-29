package com.cohelper.setup

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cohelper.core.ports.Role
import com.cohelper.ui.LocalAppGraph
import com.cohelper.ui.LocalNavController
import com.cohelper.ui.Routes
import kotlinx.coroutines.launch

/**
 * One-time setup, route "setup" (CH-23). It opens on a fresh install (role UNSET) at the role question.
 * "This phone is for my parent" saves role PARENT and walks through the wizard: welcome, pair,
 * permissions, saved places, reminders, safety, done. "I am family" saves role FAMILY and opens the
 * family route (CH-26). Opened again on a parent's phone, it starts at the welcome step with the saved
 * values filled in. Each step saves as it goes, so leaving half way keeps what was done.
 */
@Composable
fun SetupRoute() {
    val graph = LocalAppGraph.current
    val nav = LocalNavController.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    var step by rememberSaveable {
        mutableStateOf(if (graph.settings.settings.value.role == Role.PARENT) SetupStep.WELCOME else SetupStep.ROLE)
    }

    // System back walks back through the steps; on the first step it leaves as usual.
    BackHandler(enabled = step.previous() != null) { step.previous()?.let { step = it } }

    val back: () -> Unit = { step.previous()?.let { step = it } }
    val next: () -> Unit = { step.next()?.let { step = it } }
    val leaveSetup: () -> Unit = { nav.popBackStack() }

    fun finishAt(route: String) = nav.navigate(route) {
        val previousWasHome = nav.previousBackStackEntry?.destination?.route == Routes.HOME
        val popTo = if (route == Routes.FAMILY && previousWasHome) Routes.HOME else Routes.SETUP
        popUpTo(popTo) { inclusive = true }
        launchSingleTop = true
    }

    when (step) {
        SetupStep.ROLE -> RoleScreen(
            onParent = {
                scope.launch {
                    graph.settings.update { it.copy(role = Role.PARENT, parentSetupInProgress = true) }
                    step = SetupStep.WELCOME
                }
            },
            onFamily = {
                scope.launch {
                    graph.settings.update { it.copy(role = Role.FAMILY, parentSetupInProgress = false) }
                    finishAt(Routes.FAMILY)
                }
            },
            // On a fresh install setup is the first screen, so there is nothing to go back to.
            onBack = if (nav.previousBackStackEntry != null) leaveSetup else null,
        )
        SetupStep.WELCOME -> WelcomeScreen(
            settings = settings,
            onBack = back,
            onNext = { name, home ->
                scope.launch {
                    graph.settings.update { it.copy(parentName = name, homeLanguage = home) }
                    step = SetupStep.PAIR
                }
            },
        )
        SetupStep.PAIR -> PairScreen(graph = graph, settings = settings, onBack = back, onNext = next)
        SetupStep.PERMISSIONS -> PermissionsScreen(
            graph = graph,
            onPair = { step = SetupStep.PAIR },
            onBack = back,
            onNext = next,
        )
        SetupStep.PLACES -> PlacesScreen(graph = graph, settings = settings, onBack = back, onNext = next)
        SetupStep.REMINDERS -> RemindersScreen(graph = graph, settings = settings, onBack = back, onNext = next)
        SetupStep.SAFETY -> SafetyScreen(graph = graph, settings = settings, onBack = back, onNext = next)
        SetupStep.DONE -> DoneScreen(
            graph = graph,
            settings = settings,
            onBack = back,
            onTestVoice = {
                scope.launch {
                    graph.settings.update { it.copy(role = Role.PARENT, parentSetupInProgress = false) }
                    finishAt(Routes.HOME)
                }
            },
        )
    }
}
