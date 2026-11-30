package com.cohelper.reminders

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.reminderState: DataStore<Preferences> by preferencesDataStore(
    name = "cohelper_reminders",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** One firing of a reminder. [id] is ReminderMath.occurrenceId(reminderId, firedAtMillis). */
data class Occurrence(
    val id: String,
    val reminderId: String,
    val label: String,
    val firedAtMillis: Long,
    val taken: Boolean = false,
) {
    companion object {
        /** From an occurrence id and its label. An id without "@<millis>" keeps the whole id as the reminder id. */
        fun of(occurrenceId: String, label: String, taken: Boolean = false): Occurrence {
            val parsed = ReminderMath.parseOccurrenceId(occurrenceId)
            return Occurrence(occurrenceId, parsed?.first ?: occurrenceId, label, parsed?.second ?: 0L, taken)
        }
    }
}

/**
 * Which reminder occurrences fired and which were taken, kept across restarts in DataStore, so the
 * escalation worker, the "Le liya" card, the notification action and "dawai le li" all agree.
 * Only the last [MAX_KEPT] occurrences are kept.
 */
class ReminderStateStore(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.reminderState)

    /** Records that [occurrenceId] fired, with the label that was spoken. Firing it again changes nothing. */
    suspend fun markFired(occurrenceId: String, label: String = "") {
        dataStore.edit { prefs ->
            val list = decode(prefs)
            if (list.none { it.id == occurrenceId }) prefs[KEY] = encode(list + Stored(occurrenceId, label))
        }
    }

    /**
     * Marks [occurrenceId] taken. True when this call changed it, false when it was already taken, so a
     * second tap or a second "dawai le li" is not logged twice. An occurrence the store does not know is
     * added as taken, with [label].
     */
    suspend fun markTaken(occurrenceId: String, label: String = ""): Boolean {
        var changed = false
        dataStore.edit { prefs ->
            val list = decode(prefs)
            val existing = list.firstOrNull { it.id == occurrenceId }
            if (existing?.taken == true) return@edit
            changed = true
            prefs[KEY] = encode(
                if (existing == null) {
                    list + Stored(occurrenceId, label, taken = true)
                } else {
                    list.map { if (it.id == occurrenceId) it.copy(taken = true) else it }
                },
            )
        }
        return changed
    }

    suspend fun isTaken(occurrenceId: String): Boolean = occurrence(occurrenceId)?.taken == true

    /** The occurrence that fired last (by firing time, then by order), taken or not; null when none fired. */
    suspend fun latestFired(): String? =
        recent().withIndex()
            .maxWithOrNull(compareBy<IndexedValue<Occurrence>>({ it.value.firedAtMillis }, { it.index }))
            ?.value?.id

    suspend fun occurrence(occurrenceId: String): Occurrence? = recent().firstOrNull { it.id == occurrenceId }

    /** The kept occurrences, in the order they fired. */
    suspend fun recent(): List<Occurrence> =
        decode(dataStore.data.first()).map { Occurrence.of(it.id, it.label, it.taken) }

    /** Whether [occurrenceId] is taken, now and after every change, so the card closes after "dawai le li". */
    fun takenFlow(occurrenceId: String): Flow<Boolean> =
        dataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .map { prefs -> decode(prefs).any { it.id == occurrenceId && it.taken } }
            .distinctUntilChanged()

    @Serializable
    private data class Stored(val id: String, val label: String = "", val taken: Boolean = false)

    companion object {
        const val MAX_KEPT = 50

        private val KEY = stringPreferencesKey("occurrences_json")
        private val json = Json { ignoreUnknownKeys = true }
        private val LIST = ListSerializer(Stored.serializer())

        /** Unreadable text counts as no history rather than a crash. */
        private fun decode(prefs: Preferences): List<Stored> {
            val text = prefs[KEY] ?: return emptyList()
            return try {
                json.decodeFromString(LIST, text)
            } catch (e: SerializationException) {
                emptyList()
            } catch (e: IllegalArgumentException) {
                emptyList()
            }
        }

        private fun encode(list: List<Stored>): String = json.encodeToString(LIST, list.takeLast(MAX_KEPT))
    }
}
