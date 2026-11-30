package com.cohelper.fakes

import com.cohelper.core.model.Category
import com.cohelper.core.ports.Consent
import com.cohelper.core.ports.TaskContext

/**
 * Grants or refuses consent from the queued [answers], and refuses once they run out (the safe default).
 * Every request is recorded in [calls].
 */
class FakeConsent(val answers: ArrayDeque<Boolean> = ArrayDeque()) : Consent {
    data class Call(val task: TaskContext, val category: Category, val summary: String, val amountInr: Int?)

    val calls = mutableListOf<Call>()

    override suspend fun obtain(task: TaskContext, category: Category, summary: String, amountInr: Int?): Boolean {
        calls += Call(task, category, summary, amountInr)
        return answers.removeFirstOrNull() ?: false
    }

    /** The summary of the latest request; fails when consent was never asked. */
    fun lastSummary(): String = calls.last().summary
}
