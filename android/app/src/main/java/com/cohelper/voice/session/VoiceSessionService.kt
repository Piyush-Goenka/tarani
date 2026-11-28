package com.cohelper.voice.session

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The microphone foreground service (manifest: foregroundServiceType="microphone"), so the overlay mic
 * records while other apps are on screen (plan > Decisions 6). A stub until CH-13.
 */
class VoiceSessionService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private val runningState = MutableStateFlow(false)
        val running: StateFlow<Boolean> = runningState.asStateFlow()

        /** No-op until CH-13: starting a foreground service that never calls startForeground crashes the app. */
        fun start(context: Context) = Unit

        fun stop(context: Context) = Unit
    }
}
