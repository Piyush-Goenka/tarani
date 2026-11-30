package com.cohelper.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cohelper.ui.LocalAppGraph
import com.cohelper.ui.LocalNavController
import com.cohelper.ui.Routes
import com.cohelper.ui.longPressOpensDebug

/**
 * The parent's home screen, route "home" (CH-15). The conversation itself lives in ConversationModule, so it
 * carries on while the parent is in another app. A long press on the title opens the debug screen: keep it,
 * it is the only way in.
 */
@Composable
fun HomeRoute() {
    val graph = LocalAppGraph.current
    val nav = LocalNavController.current
    val context = LocalContext.current
    val home = viewModel {
        HomeViewModel(graph.conversation.controller, graph.settings, graph.phrases, graph.conversation.onHomeVisible)
    }
    val firstFrame = remember(home) { home.currentUi() }
    val ui by home.ui.collectAsStateWithLifecycle(initialValue = firstFrame)
    LifecycleStartEffect(home) {
        home.onVisible()
        onStopOrDispose { }
    }
    HomeScreen(
        ui = ui,
        draft = home.draft,
        onDraftChange = home::onDraftChange,
        onMic = home::onMicTap,
        onStop = home::onStopTap,
        onSend = home::onSend,
        onOpenLog = { nav.navigate(Routes.LOG) },
        onCallHelp = { dialElderline(context) },
        onOpenSetup = { nav.navigate(Routes.SETUP) },
        titleModifier = Modifier.longPressOpensDebug(nav),
    )
}

/** Elderline, the national helpline for older people (tel:14567 is in contracts/allowlist.json too). */
private const val ELDERLINE_NUMBER = "14567"

/** Opens the dialer with Elderline filled in. ACTION_DIAL, so the parent presses call themselves. */
private fun dialElderline(context: Context) {
    val dial = Intent(Intent.ACTION_DIAL, "tel:$ELDERLINE_NUMBER".toUri())
    try {
        context.startActivity(dial)
    } catch (e: ActivityNotFoundException) {
        // No dialer on this device; the number is written on the button.
    }
}
