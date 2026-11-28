package com.cohelper.family

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cohelper.AppGraph
import com.cohelper.BuildConfig
import com.cohelper.R
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.Role
import com.cohelper.ui.MainActivity
import com.cohelper.ui.Routes
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Family mode (CH-26): the same APK on the adult child's phone joins the family, receives high-risk
 * events as push notifications, and reads the full log from /family-feed.
 *
 * The init block runs at app start whatever the role (AppGraph builds every module): it creates the
 * notification channels, because FCM can show a push before the family screen has ever opened; restores
 * the saved inbox; and, on a joined family phone with Firebase set up, sends the current FCM token again
 * in case an earlier upload failed.
 */
class FamilyModule(private val graph: AppGraph) {

    /** Every family push this phone received, newest first, saved across restarts. */
    val inbox = AlertInbox()

    val joinService: FamilyJoinService by lazy { FamilyJoinService(graph.net.backend, graph.settings) { fcmToken() } }

    /** False while BuildConfig.BACKEND_BASE_URL is blank (android/secrets.properties): no join and no log. */
    val backendConfigured: Boolean get() = BuildConfig.BACKEND_BASE_URL.isNotBlank()

    /** False in a build without android/app/google-services.json: no FCM token, so no pushes. */
    fun firebaseConfigured(): Boolean = FirebaseApp.getApps(graph.context).isNotEmpty()

    // Its own client until CH-25's shared OkHttpClient is on main; FamilyFeedClient takes any client.
    private val feedClient: FamilyFeedClient by lazy { FamilyFeedClient(BuildConfig.BACKEND_BASE_URL) }
    private var currentLog: Pair<String, FamilyLog>? = null

    /** The full log for [viewKey]. It lives as long as the process, so reopening the screen shows what was loaded. */
    @Synchronized
    fun familyLog(viewKey: String): FamilyLog =
        currentLog?.takeIf { it.first == viewKey }?.second
            ?: FamilyLog { afterSeq -> feedClient.fetch(viewKey, afterSeq) }.also { currentLog = viewKey to it }

    private val inboxStore = InboxStore(graph.context)
    private val inboxLoaded = CompletableDeferred<Unit>()
    private val inboxWrites = Mutex()
    private val recentMessages = ArrayDeque<String>()
    private val notificationIds = AtomicInteger((System.currentTimeMillis() % 100_000).toInt())

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Show FCM token") { showToken() },
        DebugAction("Post a test notification") { postTestNotification() },
        DebugAction("Check the demo log chain") { DemoFeed.report() },
        DebugAction("Leave the family on this phone") { leaveFamily() },
    )

    init {
        PushChannels.create(graph.context)
        graph.appScope.launch {
            try {
                inbox.restore(withContext(Dispatchers.IO) { inboxStore.load() })
            } finally {
                inboxLoaded.complete(Unit)
            }
        }
        graph.appScope.launch { resendTokenAtStart() }
    }

    /**
     * Adds a received push to the inbox and saves it, once per FCM message: FamilyMessagingService sees a
     * message in handleIntent and, when the app is in the foreground, again in onMessageReceived. Returns
     * false for a repeat. [messageKey] is the FCM message id.
     */
    suspend fun receive(item: InboxItem, messageKey: String?): Boolean {
        val key = messageKey ?: "${item.kind}\n${item.title}\n${item.body}"
        synchronized(recentMessages) {
            if (key in recentMessages) return false
            recentMessages.addLast(key)
            while (recentMessages.size > RECENT_MESSAGES) recentMessages.removeFirst()
        }
        inboxLoaded.await()
        inbox.add(item)
        inboxWrites.withLock { inboxStore.save(inbox.items.value) }
        return true
    }

    /** For FamilyMessagingService's worker thread: records [message] and waits (up to 5 s) until it is saved. */
    fun recordBlocking(message: RemoteMessage): InboxItem? {
        val notification = message.notification
        val item = PushPayload.toInboxItem(message.data, notification?.title, notification?.body, graph.clock.nowMillis())
            ?: return null
        runBlocking { withTimeoutOrNull(5_000) { receive(item, message.messageId) } }
        return item
    }

    /** For FamilyMessagingService's worker thread: sends a new or rotated token once settings have loaded. */
    fun uploadTokenBlocking(token: String) {
        runBlocking {
            withTimeoutOrNull(15_000) {
                graph.awaitSettingsLoaded()
                joinService.onNewToken(token)
            }
        }
    }

    /**
     * Shows [item] on [channel]; tapping it opens MainActivity on the family route. FamilyMessagingService
     * calls this only for a message FCM did not show itself. False when notifications are off.
     */
    fun postNotification(item: InboxItem, channel: String = PushChannels.forKind(item.kind)): Boolean {
        val context = graph.context
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        val open = PendingIntent.getActivity(
            context,
            0,
            MainActivity.intentFor(context, Routes.FAMILY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(item.title)
            .setContentText(item.body)
            .setStyle(Notification.BigTextStyle().bigText(item.body))
            .setWhen(item.receivedAtMillis)
            .setShowWhen(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(notificationIds.incrementAndGet(), notification)
        return true
    }

    /**
     * This phone's FCM token, or null when Firebase is not set up or does not answer within 10 s.
     * firebase-messaging 26 deprecates getToken() in favour of register(), which hands the token only to
     * FamilyMessagingService.onRegistered; joining needs the value itself, so this keeps getToken().
     */
    @Suppress("DEPRECATION")
    suspend fun fcmToken(): String? {
        if (!firebaseConfigured()) return null
        return try {
            withTimeout(10_000) { FirebaseMessaging.getInstance().token.await() }?.takeIf { it.isNotBlank() }
        } catch (e: TimeoutCancellationException) {
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "no FCM token: ${e.javaClass.simpleName}")
            null
        }
    }

    private suspend fun resendTokenAtStart() {
        try {
            graph.awaitSettingsLoaded()
            val settings = graph.settings.settings.value
            if (settings.role != Role.FAMILY || settings.memberToken == null || !firebaseConfigured()) return
            val token = fcmToken() ?: return
            if (!joinService.onNewToken(token)) Log.w(TAG, "the FCM token was not accepted at start; it is sent again next start")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "could not send the FCM token at start: ${e.javaClass.simpleName}")
        }
    }

    private suspend fun showToken(): String {
        if (!firebaseConfigured()) return NOT_SET_UP
        val token = fcmToken() ?: return "Firebase gave no token. Check the internet connection and Google Play services, then try again."
        // For the Firebase console's "Send test message": `adb logcat -s CoHelperFamily` on the laptop.
        Log.i(TAG, "FCM token: $token")
        graph.context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("FCM token", token))
        val sent = joinService.onNewToken(token)
        return buildString {
            appendLine("FCM token (copied to the clipboard, and in logcat under the tag $TAG):")
            appendLine(token)
            append(if (sent) "The family backend has this token." else "Not sent: this phone has not joined a family, or the backend did not answer.")
        }
    }

    private suspend fun postTestNotification(): String {
        val now = graph.clock.nowMillis()
        val settings = graph.settings.settings.value
        val parent = settings.familyParentName ?: "your parent"
        val item = InboxItem(
            title = "Co-helper: test alert",
            body = "This is a test. A real alert about $parent looks like this.",
            kind = PushPayload.KIND_TEST,
            receivedAtMillis = now,
            url = settings.dashboardUrl,
        )
        receive(item, "test-$now")
        return if (postNotification(item, PushChannels.ALERTS)) {
            "Posted a test notification on the alerts channel and added it to the inbox."
        } else {
            "Added a test alert to the inbox, but notifications are off for Co-helper. Turn them on, then try again."
        }
    }

    private suspend fun leaveFamily(): String {
        if (graph.settings.settings.value.memberToken == null) return "This phone has not joined a family."
        graph.settings.update { it.copy(memberToken = null, familyParentName = null, dashboardUrl = null) }
        synchronized(this) { currentLog = null }
        return "This phone no longer holds the family's member token (the server still lists the member). The join screen opens next time."
    }

    private companion object {
        const val TAG = "CoHelperFamily"
        const val RECENT_MESSAGES = 32
        const val NOT_SET_UP = "Notifications are not set up: this build has no android/app/google-services.json (CH-26 step 4)."
    }
}

private val Context.familyInbox: DataStore<Preferences> by preferencesDataStore(name = "cohelper_family_inbox")

/** The inbox in its own Preferences DataStore, as one JSON list. Read and write failures keep the app going. */
private class InboxStore(context: Context) {
    private val store = context.applicationContext.familyInbox

    suspend fun load(): List<InboxItem> = try {
        InboxCodec.decode(store.data.first()[KEY])
    } catch (e: IOException) {
        emptyList()
    }

    suspend fun save(items: List<InboxItem>) {
        try {
            store.edit { it[KEY] = InboxCodec.encode(items) }
        } catch (e: IOException) {
            Log.w("CoHelperFamily", "could not save the inbox: ${e.javaClass.simpleName}")
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("inbox_json")
    }
}
