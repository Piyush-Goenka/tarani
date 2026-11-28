package com.cohelper.log

import com.cohelper.core.model.LogEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The events this phone has logged, oldest first, kept in memory for the parent's log screen. Holds at
 * most [capacity] events: one more drops the oldest. An event_id it already holds is not added again.
 * Safe to call from any thread.
 */
class LocalHistory(private val capacity: Int = 200) {

    init {
        require(capacity > 0) { "capacity must be positive, was $capacity" }
    }

    private val state = MutableStateFlow<List<LogEvent>>(emptyList())

    val events: StateFlow<List<LogEvent>> = state.asStateFlow()

    fun add(e: LogEvent) {
        state.update { held ->
            if (held.any { it.event_id == e.event_id }) held else (held + e).takeLast(capacity)
        }
    }

    /**
     * Puts [older] events, such as the queue saved before the app restarted, in front of the ones held
     * now. Events it already holds are skipped.
     */
    fun restore(older: List<LogEvent>) {
        state.update { held ->
            val seen = held.mapTo(HashSet()) { it.event_id }
            (older.filter { seen.add(it.event_id) } + held).takeLast(capacity)
        }
    }
}
