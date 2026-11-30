package com.cohelper.family

import android.content.Intent
import android.os.Bundle
import com.cohelper.appGraph
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Family alerts through Firebase Cloud Messaging (manifest: not exported, MESSAGING_EVENT). Every
 * callback runs on the SDK's worker thread, so blocking briefly here is fine.
 *
 * CH-35 sends `notification` messages. While the app is in the background the SDK shows those itself,
 * on the message's channel, inside [handleIntent], and never calls [onMessageReceived]. So [handleIntent]
 * records every incoming message in the inbox first; the family home then lists it even when the app was
 * closed. [onMessageReceived] runs only for a message the SDK did not show (the app is in the
 * foreground, or the message has no notification part): it records the message (a repeat of the
 * handleIntent record is skipped by message id) and posts the notification itself.
 *
 * Token callbacks in firebase-messaging 26: the SDK still calls `onNewToken` (now deprecated) for a new
 * token, and calls the new `onRegistered` after registration. Both send the token to /family-token once
 * this phone has joined; the upload is idempotent.
 */
class FamilyMessagingService : FirebaseMessagingService() {

    private val family: FamilyModule get() = appGraph.family

    override fun handleIntent(intent: Intent) {
        if (intent.action == ACTION_RECEIVE) {
            intent.extras?.let { family.recordBlocking(RemoteMessage(Bundle(it))) }
        }
        super.handleIntent(intent)
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) = family.uploadTokenBlocking(token)

    override fun onRegistered(token: String) = family.uploadTokenBlocking(token)

    override fun onMessageReceived(message: RemoteMessage) {
        val item = family.recordBlocking(message) ?: return
        family.postNotification(item, message.notification?.channelId ?: PushChannels.forKind(item.kind))
    }

    private companion object {
        /** The SDK's action for an incoming message. */
        const val ACTION_RECEIVE = "com.google.android.c2dm.intent.RECEIVE"
    }
}
