package com.cohelper.family

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cohelper.core.ports.Role
import com.cohelper.ui.LocalAppGraph
import com.cohelper.ui.LocalLaunchRequest
import com.cohelper.ui.LocalNavController
import com.cohelper.ui.Routes
import com.cohelper.ui.longPressOpensDebug
import kotlinx.coroutines.launch

/**
 * Family mode, route "family" (CH-26):
 * - Join, while this phone holds no member token. A `cohelper://join?code=` link
 *   (LocalLaunchRequest.joinLink) fills in the code.
 * - The family home once joined: the parent's name, the full log button and the alerts received.
 * - The full log (FamilyLogScreen), opened from the home inside this route; Back returns to the home.
 *
 * The long press on each title opens the debug screen: family phones never see the parent's home.
 */
@Composable
fun FamilyRoute() {
    val graph = LocalAppGraph.current
    val nav = LocalNavController.current
    val launch = LocalLaunchRequest.current
    val context = LocalContext.current
    val family = graph.family
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val inbox by family.inbox.items.collectAsStateWithLifecycle()
    // Joining runs in this route's scope, so it is not cancelled when the join screen gives way to the home.
    val scope = rememberCoroutineScope()

    var showLog by rememberSaveable { mutableStateOf(false) }
    var welcomeFor by rememberSaveable { mutableStateOf<String?>(null) }
    var joining by remember { mutableStateOf(false) }
    var joinError by remember { mutableStateOf<String?>(null) }
    var askedForPermission by rememberSaveable { mutableStateOf(false) }
    var notificationsBlocked by remember { mutableStateOf(PushChannels.alertsBlocked(context)) }
    val firebaseReady = remember { family.firebaseConfigured() }

    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsBlocked = PushChannels.alertsBlocked(context)
    }
    LifecycleResumeEffect(Unit) {
        notificationsBlocked = PushChannels.alertsBlocked(context)
        onPauseOrDispose { }
    }

    fun requestPermission() {
        askedForPermission = true
        permissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    BackHandler(enabled = showLog) { showLog = false }
    // A notification tapped while the app is open (seq above 1) shows the home's recent alerts.
    LaunchedEffect(launch.seq) {
        if (launch.seq > 1 && launch.route == Routes.FAMILY) showLog = false
    }
    val title = Modifier.longPressOpensDebug(nav)

    when {
        settings.memberToken == null && settings.role == Role.PARENT -> ParentPhoneNotice(title) {
            nav.navigate(Routes.HOME) { popUpTo(Routes.FAMILY) { inclusive = true } }
        }
        settings.memberToken == null -> JoinScreen(
            initialCode = launch.joinLink?.let(JoinCode::fromLink),
            firebaseReady = firebaseReady,
            joining = joining,
            joinError = joinError,
            titleModifier = title,
            onJoin = { code, name ->
                scope.launch {
                    joining = true
                    joinError = null
                    family.joinService.join(code, name)
                        .onSuccess { joined ->
                            welcomeFor = joined.family.parent_name
                            // Android 13 and later ask for the notification permission once, right after joining.
                            if (needsPermission(context)) requestPermission()
                        }
                        .onFailure { joinError = joinErrorText(it) }
                    joining = false
                }
            },
            onNotFamily = {
                scope.launch {
                    graph.settings.update { it.copy(role = Role.UNSET) }
                    nav.navigate(Routes.SETUP) { popUpTo(Routes.FAMILY) { inclusive = true } }
                }
            },
        )
        showLog -> FamilyLogScreen(onBack = { showLog = false })
        else -> FamilyHomeScreen(
            parentName = settings.familyParentName ?: "Your parent",
            welcome = welcomeFor != null,
            firebaseReady = firebaseReady,
            notificationsBlocked = notificationsBlocked,
            alerts = inbox,
            titleModifier = title,
            onFixNotifications = {
                // The system dialog first (once); after that, or when it cannot show, the settings screen.
                if (needsPermission(context) && !askedForPermission) requestPermission() else openNotificationSettings(context)
            },
            onOpenLog = { showLog = true },
        )
    }
}

/** True on Android 13 and later while POST_NOTIFICATIONS is not granted. */
private fun needsPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

private fun openNotificationSettings(context: Context) {
    try {
        context.startActivity(PushChannels.settingsIntent(context))
    } catch (e: ActivityNotFoundException) {
        context.startActivity(PushChannels.appDetailsIntent(context))
    }
}
