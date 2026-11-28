package com.cohelper.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.SettingsStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private val Context.coHelperSettings: DataStore<Preferences> by preferencesDataStore(name = "cohelper_settings")

/**
 * [SettingsStore] on Preferences DataStore. [AppSettings] is stored as one JSON document, so adding a
 * field (with a default) needs no migration. Updates are serialized, and [settings] reflects each
 * update as soon as [update] returns.
 */
class DataStoreSettingsStore(
    private val dataStore: DataStore<Preferences>,
    scope: CoroutineScope,
) : SettingsStore {

    constructor(context: Context, scope: CoroutineScope) : this(context.applicationContext.coHelperSettings, scope)

    private val state = MutableStateFlow(AppSettings())
    override val settings: StateFlow<AppSettings> = state.asStateFlow()

    private val mutex = Mutex()
    private val loaded = CompletableDeferred<Unit>()

    init {
        scope.launch {
            mutex.withLock {
                if (!loaded.isCompleted) {
                    state.value = SettingsCodec.decode(dataStore.data.first()[KEY])
                    loaded.complete(Unit)
                }
            }
        }
    }

    /** Suspends until the stored settings have been read once. */
    suspend fun awaitLoaded() = loaded.await()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        mutex.withLock {
            val stored = dataStore.edit { prefs ->
                prefs[KEY] = SettingsCodec.encode(transform(SettingsCodec.decode(prefs[KEY])))
            }
            state.value = SettingsCodec.decode(stored[KEY])
            loaded.complete(Unit)
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("app_settings_json")
    }
}

/** JSON for [AppSettings]: unknown keys are ignored and missing ones take their defaults. */
object SettingsCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encode(settings: AppSettings): String = json.encodeToString(AppSettings.serializer(), settings)

    /** Null or unreadable text gives the defaults rather than a crash. */
    fun decode(text: String?): AppSettings {
        if (text.isNullOrBlank()) return AppSettings()
        return try {
            json.decodeFromString(AppSettings.serializer(), text)
        } catch (e: SerializationException) {
            AppSettings()
        } catch (e: IllegalArgumentException) {
            AppSettings()
        }
    }
}
