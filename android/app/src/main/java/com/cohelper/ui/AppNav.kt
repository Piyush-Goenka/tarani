package com.cohelper.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import com.cohelper.AppGraph
import com.cohelper.core.ports.Role
import java.net.URI
import java.net.URISyntaxException

/**
 * The five routes MainActivity hosts (plan > Android ports > Navigation). Each route composable takes no
 * parameters and reads what it needs from the composition locals below:
 *
 * ```
 * val graph = LocalAppGraph.current          // modules, settings, phrases
 * val nav = LocalNavController.current       // nav.navigate(Routes.LOG)
 * val launch = LocalLaunchRequest.current    // launch.joinLink for the family join screen
 * ```
 *
 * MainActivity already applies the system-bar and keyboard insets around every route.
 */
object Routes {
    const val HOME = "home"
    const val LOG = "log"
    const val SETUP = "setup"
    const val FAMILY = "family"
    const val DEBUG = "debug"

    val ALL: Set<String> = setOf(HOME, LOG, SETUP, FAMILY, DEBUG)

    /** Routes a notification or another component may open through MainActivity.EXTRA_ROUTE. Never debug. */
    val EXTERNAL: Set<String> = setOf(HOME, LOG, FAMILY)
}

/**
 * Why MainActivity was opened. [route] comes from MainActivity.EXTRA_ROUTE (a notification tap);
 * [joinLink] is a `cohelper://join?code=...` link, passed on whole so the family screen (CH-26) can read
 * the code with its own parser. [seq] tells repeated identical requests apart.
 */
data class LaunchRequest(val route: String? = null, val joinLink: String? = null, val seq: Int = 0) {
    companion object {
        val NONE = LaunchRequest()

        /** [routeExtra] outside [Routes.EXTERNAL] is ignored, and [data] counts only as a join link. */
        fun parse(routeExtra: String?, data: String?, seq: Int = 0): LaunchRequest =
            LaunchRequest(
                route = routeExtra?.takeIf { it in Routes.EXTERNAL },
                joinLink = data?.takeIf(::isJoinLink),
                seq = seq,
            )

        /** True for `cohelper://join?...` (any case of scheme and host). */
        fun isJoinLink(uri: String): Boolean = try {
            val u = URI(uri)
            u.scheme.equals("cohelper", ignoreCase = true) && u.host.equals("join", ignoreCase = true)
        } catch (e: URISyntaxException) {
            false
        }
    }
}

/**
 * The first route: an explicit route wins, then a join link opens family mode, then the saved role
 * (UNSET opens setup, whose first question picks the role).
 */
fun startRouteFor(role: Role, launch: LaunchRequest, parentSetupInProgress: Boolean = false): String = when {
    launch.route != null -> launch.route
    launch.joinLink != null -> Routes.FAMILY
    role == Role.PARENT -> if (parentSetupInProgress) Routes.SETUP else Routes.HOME
    role == Role.FAMILY -> Routes.FAMILY
    else -> Routes.SETUP
}

val LocalAppGraph = staticCompositionLocalOf<AppGraph> { error("LocalAppGraph is provided by MainActivity") }
val LocalNavController = staticCompositionLocalOf<NavHostController> { error("LocalNavController is provided by MainActivity") }
val LocalLaunchRequest = compositionLocalOf { LaunchRequest.NONE }

/**
 * The hidden way into the debug screen: a long press on a screen's title. Parents never find it, and it
 * is not exposed to screen readers. Home uses it; family mode should too, so family phones can reach
 * their debug actions.
 */
fun Modifier.longPressOpensDebug(nav: NavController): Modifier =
    pointerInput(nav) { detectTapGestures(onLongPress = { nav.navigate(Routes.DEBUG) }) }
