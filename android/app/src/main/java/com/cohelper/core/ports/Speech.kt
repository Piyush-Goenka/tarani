package com.cohelper.core.ports

import com.cohelper.core.model.Category
import com.cohelper.core.model.Lang

/**
 * What the parent said. [language] is null when the speech was in none of the eleven reply languages;
 * [rawLanguage] keeps the provider's code then, so the app can announce the fallback.
 */
data class Heard(val text: String, val language: Lang?, val confidence: Float, val rawLanguage: String? = null)

interface SpeechInput {
    /** Null when nothing was said. Throws [BackendError] when speech-to-text fails. */
    suspend fun listen(maxMs: Long = 30_000): Heard?
}

interface SpeechOutput {
    /** Suspends until the text has been spoken (or [stop] is called). */
    suspend fun speak(text: String, lang: Lang)
    fun stop()
}

/** Asks one yes/no question, spoken and shown, and returns the parsed answer. */
interface ConfirmationUi {
    suspend fun askYesNo(prompt: String, lang: Lang): YesNo
}

/**
 * The double confirmation before a consequential step (plan > Android ports > Consent pattern).
 * True only after two "yes" answers; the caller then adds [category] to the task's confirmations.
 */
interface Consent {
    suspend fun obtain(task: TaskContext, category: Category, summary: String, amountInr: Int?): Boolean
}
