package com.cohelper.fakes

import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.SpeechInput
import kotlinx.coroutines.delay

/**
 * Scripted speech input: each `listen()` returns the next queued result, and null (silence) once the
 * queue is empty. `queue(Heard(...))`, `queue(null)` for silence, `queueError()` for a failed /stt.
 */
class FakeSpeechInput : SpeechInput {
    private val script = ArrayDeque<() -> Heard?>()

    /** The maxMs of every listen call, in order; its size is the number of calls. */
    val listenCalls = mutableListOf<Long>()

    /** Virtual-time delay before each result, as if the parent were speaking. */
    var listenDelayMs = 0L

    fun queue(vararg heard: Heard?) = heard.forEach { h -> script.addLast { h } }

    fun queueError(error: BackendError = BackendError(BackendError.NETWORK, "stt down")) {
        script.addLast { throw error }
    }

    override suspend fun listen(maxMs: Long): Heard? {
        listenCalls += maxMs
        if (listenDelayMs > 0) delay(listenDelayMs)
        return script.removeFirstOrNull()?.invoke()
    }
}
