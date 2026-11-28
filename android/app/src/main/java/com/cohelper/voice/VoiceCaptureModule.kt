package com.cohelper.voice

import com.cohelper.AppGraph
import com.cohelper.core.noop.NoopSpeechInput
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.SpeechInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Voice capture (CH-13). [stopSignals] ends a recording early; CH-50 passes the overlay's mic and stop
 * presses from AppGraph. Until CH-13 lands, [speechInput] hears nothing.
 */
class VoiceCaptureModule(
    private val graph: AppGraph,
    private val stopSignals: Flow<Unit> = emptyFlow(),
) {
    val speechInput: SpeechInput by lazy { NoopSpeechInput }

    val debugActions: List<DebugAction> = emptyList()
}
