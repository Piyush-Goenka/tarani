package com.cohelper.core.screen

import com.cohelper.core.model.ScreenSnapshot
import com.cohelper.core.ports.ScreenReader
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Polls the screen every [pollMs] until [predicate] holds, and returns that snapshot, or null after
 * [timeoutMs]. A null snapshot (service off, no window) counts as "not yet". The first check is immediate.
 */
suspend fun ScreenReader.waitFor(
    timeoutMs: Long,
    pollMs: Long = 400,
    predicate: (ScreenSnapshot) -> Boolean,
): ScreenSnapshot? = withTimeoutOrNull(timeoutMs) {
    var match: ScreenSnapshot? = null
    while (match == null) {
        val snapshot = snapshot()
        if (snapshot != null && predicate(snapshot)) match = snapshot else delay(pollMs)
    }
    match
}
