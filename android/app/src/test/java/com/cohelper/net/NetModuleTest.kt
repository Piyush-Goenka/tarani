package com.cohelper.net

import com.cohelper.core.model.UnderstandRequest
import com.cohelper.core.ports.BackendError
import com.cohelper.fakes.FakeBackendClient
import com.cohelper.fakes.fixture
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What NetModule builds from BACKEND_BASE_URL, and its "Ping understand" debug action. */
class NetModuleTest {

    @Test
    fun blankOrBrokenBaseUrlKeepsTheNoopClient() {
        assertEquals("backend not configured", backendNoteFor(""))
        assertEquals("backend not configured", backendNoteFor("   "))
        assertTrue(backendNoteFor("not a url")!!.startsWith("backend not configured"))
        assertNull(backendNoteFor("https://abc.supabase.co/functions/v1"))
    }

    @Test
    fun theNoteAgreesWithWhatTheClientAccepts() {
        for (url in listOf("", " ", "nope", "ftp://x.example/functions/v1", "https://x.example/functions/v1", " http://10.0.2.2:54321/functions/v1/ ")) {
            val accepted = runCatching { HttpBackendClient(url.trim(), "k", { null }) }.isSuccess
            assertEquals(accepted, backendNoteFor(url) == null, url)
        }
    }

    @Test
    fun pingSendsTheRideFixture() {
        assertEquals(fixture<UnderstandRequest>("understand.request.ride-hi"), PING_UNDERSTAND_REQUEST)
    }

    @Test
    fun pingShowsTheIntent() = runTest {
        val backend = FakeBackendClient()
        backend.understandReplies += Result.success(fixture("understand.response.ride-hi"))
        val text = pingUnderstand(backend)
        assertTrue(text.startsWith("intent: ride"), text)
        assertEquals(listOf(PING_UNDERSTAND_REQUEST), backend.understandRequests)
    }

    @Test
    fun pingShowsWhyItFailed() = runTest {
        val backend = FakeBackendClient()
        backend.understandReplies += Result.failure(BackendError("unauthorized", "not paired"))
        val text = pingUnderstand(backend)
        assertTrue(text.startsWith("failed: unauthorized: not paired"), text)
    }
}
