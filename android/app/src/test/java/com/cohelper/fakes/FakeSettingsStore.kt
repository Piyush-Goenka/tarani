package com.cohelper.fakes

import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-memory settings. `FakeSettingsStore(AppSettings(homeLanguage = Lang.TA, rehearsalMode = false))`. */
class FakeSettingsStore(initial: AppSettings = AppSettings()) : SettingsStore {
    private val state = MutableStateFlow(initial)
    override val settings: StateFlow<AppSettings> = state.asStateFlow()

    /** Number of [update] calls. */
    var updates = 0
        private set

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        state.value = transform(state.value)
        updates++
    }

    /** Replaces the settings directly, without counting an update (test setup). */
    fun set(settings: AppSettings) {
        state.value = settings
    }
}
