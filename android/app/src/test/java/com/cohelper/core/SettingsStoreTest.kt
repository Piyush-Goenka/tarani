package com.cohelper.core

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cohelper.core.model.Lang
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.Reminder
import com.cohelper.core.ports.Role
import com.cohelper.core.settings.DataStoreSettingsStore
import com.cohelper.core.settings.SettingsCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun storeOn(file: File, scope: CoroutineScope) =
        DataStoreSettingsStore(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }), scope)

    @Test
    fun updatesPersistAcrossRestarts() = runBlocking {
        val file = File(tmp.root, "settings.preferences_pb")
        val place = SavedPlace("Hanuman Mandir", "Hanuman Mandir, CP", 28.6315, 77.2167)

        val firstScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val first = storeOn(file, firstScope)
        first.awaitLoaded()
        assertEquals(AppSettings(), first.settings.value)
        first.update { it.copy(role = Role.PARENT, homeLanguage = Lang.TA, savedPlaces = listOf(place)) }
        assertEquals(Role.PARENT, first.settings.value.role) // visible as soon as update returns
        firstScope.coroutineContext[Job]!!.cancelAndJoin() // one DataStore per file at a time

        val secondScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val second = storeOn(file, secondScope)
        second.awaitLoaded()
        assertEquals(AppSettings(role = Role.PARENT, homeLanguage = Lang.TA, savedPlaces = listOf(place)), second.settings.value)
        secondScope.coroutineContext[Job]!!.cancelAndJoin()
    }

    @Test
    fun codecRoundTripsAndFallsBackToDefaults() {
        val s = AppSettings(
            role = Role.FAMILY, memberToken = "example-member-token", familyParentName = "Asha",
            reminders = listOf(Reminder("rem-1", "BP ki dawai", listOf("08:00", "20:00"))), spendingCapInr = 900,
        )
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        assertEquals(AppSettings(), SettingsCodec.decode(null))
        assertEquals(AppSettings(), SettingsCodec.decode("not json"))
        // A field this version does not know is ignored, and a missing one takes its default.
        assertEquals(AppSettings(role = Role.PARENT), SettingsCodec.decode("""{"role":"PARENT","futureField":1}"""))
    }
}
