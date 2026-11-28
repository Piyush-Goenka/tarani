package com.cohelper.family

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Receives family alerts through Firebase Cloud Messaging (manifest: not exported, MESSAGING_EVENT).
 * A stub until CH-26, which sends rotated tokens to /family-token and fills the alert inbox.
 *
 * Token callbacks in firebase-messaging 26: the SDK still calls `onNewToken` (now deprecated) for a new
 * token, and calls the new `onRegistered` after registration. Handle both the same way; the upload is
 * idempotent.
 */
class FamilyMessagingService : FirebaseMessagingService() {
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) = Unit

    override fun onRegistered(token: String) = Unit

    override fun onMessageReceived(message: RemoteMessage) = Unit
}
