package com.cohelper.core.ports

import com.cohelper.core.model.Lang
import com.cohelper.core.model.SavedPlace
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** A medicine reminder. [times] are "HH:mm" in India time. */
@Serializable
data class Reminder(val id: String, val label: String, val times: List<String>, val enabled: Boolean = true)

/** Chosen on first launch: the same APK serves the parent's phone and family phones. */
@Serializable
enum class Role { UNSET, PARENT, FAMILY }

/**
 * Everything the app remembers between launches, stored as one JSON document by
 * core/settings/DataStoreSettingsStore. New fields need a default so older stored settings still load.
 */
@Serializable
data class AppSettings(
    val role: Role = Role.UNSET,
    val parentName: String = "",
    val homeLanguage: Lang = Lang.HI,
    /** From /pair; sent as x-device-token. */
    val deviceToken: String? = null,
    val dashboardUrl: String? = null,
    /** cohelper://join?code=<pair_code>, shown as a QR code for family phones. */
    val familyJoinLink: String? = null,
    /** Family mode only: from /family-join, sent as x-member-token. */
    val memberToken: String? = null,
    /** Family mode only. */
    val familyParentName: String? = null,
    val savedPlaces: List<SavedPlace> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val rehearsalMode: Boolean = true,
    val spendingCapInr: Int = 1500,
    /** Reminder escalation at +30 s and +60 s instead of +10 and +20 minutes. */
    val demoTimings: Boolean = false,
    /** Level 0 agent loop for rides instead of the scripted Uber flow (CH-54). */
    val useAgentForRides: Boolean = false,
    /** Reopen the parent setup wizard if the phone is restarted before its final step. */
    val parentSetupInProgress: Boolean = false,
    /** The last opened page of an unfinished parent setup. */
    val parentSetupStep: String? = null,
)

interface SettingsStore {
    /** Starts at the defaults and holds the stored settings once they load (a few milliseconds). */
    val settings: StateFlow<AppSettings>
    /** Applies [transform] to the stored settings atomically and persists the result. */
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
