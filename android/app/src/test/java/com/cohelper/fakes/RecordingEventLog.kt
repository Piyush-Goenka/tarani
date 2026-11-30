package com.cohelper.fakes

import com.cohelper.core.model.EventKind
import com.cohelper.core.model.LogEvent
import com.cohelper.core.model.Risk
import com.cohelper.core.ports.EventLog

/** Keeps every appended event in order. */
class RecordingEventLog : EventLog {
    val events = mutableListOf<LogEvent>()

    override fun append(event: LogEvent) {
        events += event
    }

    /** The wire names of the kinds, in order: `listOf("task_started", "task_done")`. */
    fun kinds(): List<String> = events.map { it.kind.code }

    fun risks(): List<Risk> = events.map { it.risk }

    fun ofKind(kind: EventKind): List<LogEvent> = events.filter { it.kind == kind }
}
