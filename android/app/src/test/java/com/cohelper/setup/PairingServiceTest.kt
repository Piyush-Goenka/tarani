package com.cohelper.setup

import com.cohelper.core.model.Lang
import com.cohelper.core.model.PairRequest
import com.cohelper.core.model.PairResponse
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.Role
import com.cohelper.fakes.FakeBackendClient
import com.cohelper.fakes.FakeSettingsStore
import com.cohelper.fakes.fixture
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PairingServiceTest {

    private val response = fixture<PairResponse>("pair.response.default")
    private val request = fixture<PairRequest>("pair.request.default")

    @Test
    fun pairingStoresTokenAndLinks() = runTest {
        val backend = FakeBackendClient().apply { pairReplies += Result.success(response) }
        val settings = FakeSettingsStore()

        val result = PairingService(backend, settings).pair(request.parent_name, request.home_language, request.device_name)

        assertEquals(response, result.getOrThrow())
        assertEquals(listOf(request), backend.pairRequests)
        val s = settings.settings.value
        assertEquals(response.device_token, s.deviceToken)
        assertEquals(response.join_link, s.familyJoinLink)
        assertEquals(response.dashboard_url, s.dashboardUrl)
        assertEquals(Role.PARENT, s.role)
        assertEquals(request.parent_name, s.parentName)
        assertEquals(request.home_language, s.homeLanguage)
    }

    @Test
    fun pairingFailureLeavesSettingsUntouched() = runTest {
        val backend = FakeBackendClient().apply { pairReplies += Result.failure(BackendError(BackendError.NETWORK, "down")) }
        val before = AppSettings(parentName = "Asha", homeLanguage = Lang.TA)
        val settings = FakeSettingsStore(before)

        val result = PairingService(backend, settings).pair("Asha", Lang.TA, "Pixel 7")

        assertTrue(result.isFailure)
        assertEquals(BackendError.NETWORK, (result.exceptionOrNull() as BackendError).code)
        assertEquals(before, settings.settings.value)
        assertEquals(0, settings.updates)
    }

    @Test
    fun blankNameIsRefusedBeforeTheBackend() = runTest {
        val backend = FakeBackendClient()
        val settings = FakeSettingsStore()

        val result = PairingService(backend, settings).pair("   ", Lang.HI, "Pixel 7")

        assertEquals("bad_request", (result.exceptionOrNull() as BackendError).code)
        assertTrue(backend.requests.isEmpty())
        assertEquals(0, settings.updates)
    }

    @Test
    fun namesAreTrimmedAndABlankDeviceNameGetsADefault() = runTest {
        val backend = FakeBackendClient().apply { pairReplies += Result.success(response) }

        PairingService(backend, FakeSettingsStore()).pair("  Asha ", Lang.HI, " ")

        assertEquals(listOf(PairRequest("Asha", Lang.HI, PairingService.DEFAULT_DEVICE_NAME)), backend.pairRequests)
    }

    @Test
    fun pairCodeComesFromTheJoinLink() {
        assertEquals(response.pair_code, PairingService.codeFromLink(response.join_link))
        assertEquals("K7M4QX", PairingService.codeFromLink("cohelper://join?code=k7m4qx"))
        assertNull(PairingService.codeFromLink("https://example.com/join?code=K7M4QX"))
        assertNull(PairingService.codeFromLink("cohelper://join?code=K7M4"))
        assertNull(PairingService.codeFromLink(null))
    }

    @Test
    fun shareTextNamesTheCode() = assertEquals(
        "Install Tarani, choose Family member’s phone and enter code K7M4QX.",
        PairingService.shareText("K7M4QX"),
    )

    @Test
    fun failureTextNamesTheLikelyCause() {
        assertTrue("internet" in PairingService.failureText(BackendError(BackendError.NETWORK, "timeout")))
        assertTrue("secrets.properties" in PairingService.failureText(BackendError(BackendError.NOT_CONFIGURED, "no url")))
        assertTrue("app key" in PairingService.failureText(BackendError(BackendError.UNAUTHORIZED, "bad key")))
        assertTrue("internal" in PairingService.failureText(BackendError("internal", "boom")))
        assertTrue(PairingService.failureText(IllegalStateException("disk full")).isNotBlank())
    }
}
