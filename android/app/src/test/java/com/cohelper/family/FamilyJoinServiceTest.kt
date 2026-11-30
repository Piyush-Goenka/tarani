package com.cohelper.family

import com.cohelper.core.model.FamilyJoinRequest
import com.cohelper.core.model.FamilyJoinResponse
import com.cohelper.core.model.FamilyTokenRequest
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.Role
import com.cohelper.fakes.FakeBackendClient
import com.cohelper.fakes.FakeSettingsStore
import com.cohelper.fakes.fixture
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FamilyJoinServiceTest {

    private val backend = FakeBackendClient()
    private val settings = FakeSettingsStore()
    private val joinReply = fixture<FamilyJoinResponse>("family-join.response.default")

    private fun service(token: String? = "tok") = FamilyJoinService(backend, settings) { token }

    @Test
    fun joinStoresFamilyState() = runTest {
        backend.familyJoinReplies += Result.success(joinReply)

        val result = service().join("k7m-4qx", "Family member")

        assertEquals(joinReply, result.getOrThrow())
        val saved = settings.settings.value
        assertEquals(Role.FAMILY, saved.role)
        assertEquals(joinReply.member_token, saved.memberToken)
        assertEquals(joinReply.family.parent_name, saved.familyParentName)
        assertEquals(joinReply.dashboard_url, saved.dashboardUrl)
    }

    @Test
    fun joinSendsTheFcmToken() = runTest {
        backend.familyJoinReplies += Result.success(joinReply)
        service(token = "tok").join("K7M4QX", "  Family member ")
        assertEquals(FamilyJoinRequest("K7M4QX", "Family member", "tok"), backend.familyJoinRequests.single())

        backend.familyJoinReplies += Result.success(joinReply)
        service(token = null).join("K7M4QX", "Family member")
        assertNull(backend.familyJoinRequests.last().fcm_token)
    }

    @Test
    fun aFailingOrBlankTokenJoinsWithoutAToken() = runTest {
        backend.familyJoinReplies += Result.success(joinReply)
        FamilyJoinService(backend, settings) { error("Firebase is not set up") }.join("K7M4QX", "Family member").getOrThrow()
        backend.familyJoinReplies += Result.success(joinReply)
        service(token = " ").join("K7M4QX", "Family member").getOrThrow()
        assertEquals(listOf<String?>(null, null), backend.familyJoinRequests.map { it.fcm_token })
    }

    @Test
    fun wrongCodeLeavesSettingsUntouched() = runTest {
        backend.familyJoinReplies += Result.failure(BackendError(BackendError.NOT_FOUND, "no family has this pair code"))
        val before = settings.settings.value

        val result = service().join("K7M4QX", "Family member")

        assertEquals(BackendError.NOT_FOUND, (result.exceptionOrNull() as BackendError).code)
        assertEquals(before, settings.settings.value)
        assertEquals(Role.UNSET, settings.settings.value.role)
        assertEquals(0, settings.updates)
    }

    @Test
    fun malformedCodeOrBlankNameFailsWithoutACall() = runTest {
        assertEquals("bad_request", (service().join("ABC23", "Family member").exceptionOrNull() as BackendError).code)
        assertEquals("bad_request", (service().join("K7M4QX", "   ").exceptionOrNull() as BackendError).code)
        assertTrue(backend.requests.isEmpty())
    }

    @Test
    fun newTokenIsSentOnlyWhenJoined() = runTest {
        assertFalse(service().onNewToken("t1"))
        settings.set(AppSettings(role = Role.PARENT, memberToken = "m1"))
        assertFalse(service().onNewToken("t1"))
        assertTrue(backend.familyTokenRequests.isEmpty())

        settings.set(AppSettings(role = Role.FAMILY, memberToken = "m1"))
        assertTrue(service().onNewToken("t2"))
        assertEquals(listOf(FamilyTokenRequest("t2")), backend.familyTokenRequests)
    }

    @Test
    fun aRejectedTokenUploadReportsFalse() = runTest {
        settings.set(AppSettings(role = Role.FAMILY, memberToken = "m1"))
        backend.familyTokenReplies += Result.failure(BackendError(BackendError.NETWORK, "down"))
        assertFalse(service().onNewToken("t3"))
        assertFalse(service().onNewToken(" "))
        assertEquals(listOf(FamilyTokenRequest("t3")), backend.familyTokenRequests)
    }
}
