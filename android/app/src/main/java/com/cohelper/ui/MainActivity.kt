package com.cohelper.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cohelper.AppGraph
import com.cohelper.appGraph
import com.cohelper.family.FamilyRoute
import com.cohelper.log.LogRoute
import com.cohelper.setup.SetupRoute
import com.cohelper.ui.home.HomeRoute
import com.cohelper.ui.theme.CoHelperTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The single activity. It hosts the five routes; the first one follows the saved role (see
 * [startRouteFor]). Notifications open a route with [intentFor]; a `cohelper://join?code=` link opens
 * family mode.
 */
class MainActivity : ComponentActivity() {

    private val launchRequests = MutableStateFlow(LaunchRequest.NONE)
    private var launchSeq = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemBars = SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK)
        enableEdgeToEdge(statusBarStyle = systemBars, navigationBarStyle = systemBars)
        launchRequests.value = launchRequestOf(intent)
        val graph = appGraph
        setContent {
            CoHelperTheme {
                AppRoot(graph, launchRequests)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchRequests.value = launchRequestOf(intent)
    }

    private fun launchRequestOf(intent: Intent?): LaunchRequest = LaunchRequest.parse(
        routeExtra = intent?.getStringExtra(EXTRA_ROUTE),
        data = intent?.dataString,
        seq = ++launchSeq,
    )

    companion object {
        /** A route from [Routes.EXTERNAL] to open, such as [Routes.FAMILY] from a family alert. */
        const val EXTRA_ROUTE = "com.cohelper.extra.ROUTE"

        /** An intent for a notification's content intent: `MainActivity.intentFor(context, Routes.FAMILY)`. */
        fun intentFor(context: Context, route: String): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_ROUTE, route)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

@Composable
private fun AppRoot(graph: AppGraph, launchRequests: StateFlow<LaunchRequest>) {
    val launch by launchRequests.collectAsStateWithLifecycle()
    // Blank for the few milliseconds it takes to read the saved role, so a parent's phone never
    // flashes the setup screen.
    val startRoute by produceState<String?>(initialValue = null, graph) {
        graph.awaitSettingsLoaded()
        val settings = graph.settings.settings.value
        value = startRouteFor(settings.role, launchRequests.value, settings.parentSetupInProgress)
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val start = startRoute
        if (start != null) {
            val nav = rememberNavController()
            CompositionLocalProvider(
                LocalAppGraph provides graph,
                LocalNavController provides nav,
                LocalLaunchRequest provides launch,
            ) {
                NavHost(navController = nav, startDestination = start, modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                    composable(Routes.HOME) { HomeRoute() }
                    composable(Routes.LOG) { LogRoute() }
                    composable(Routes.SETUP) { SetupRoute() }
                    composable(Routes.FAMILY) { FamilyRoute() }
                    composable(Routes.DEBUG) { DebugScreen() }
                }
            }
            // A new intent while the app is open (a notification tap, a join link) moves to its route.
            // The first request (seq 1) already chose the start route.
            LaunchedEffect(launch) {
                val route = launch.route ?: launch.joinLink?.let { Routes.FAMILY }
                if (launch.seq > 1 && route != null && nav.currentDestination?.route != route) {
                    nav.navigate(route) { launchSingleTop = true }
                }
            }
        }
    }
}
