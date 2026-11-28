package com.cohelper.family

import com.cohelper.core.model.FamilyJoinRequest
import com.cohelper.core.model.FamilyJoinResponse
import com.cohelper.core.model.FamilyTokenRequest
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.Role
import com.cohelper.core.ports.SettingsStore
import kotlinx.coroutines.CancellationException

/**
 * Joins this phone to a family with the parent's pair code (POST /family-join), and keeps the family's
 * copy of this phone's Firebase token current (POST /family-token).
 *
 * [fcmToken] gives this phone's Firebase token, or null when Firebase is not set up. A provider that
 * throws counts as null, so a missing token never stops a join; alerts then start once [onNewToken]
 * sends one.
 */
class FamilyJoinService(
    private val backend: BackendClient,
    private val settings: SettingsStore,
    private val fcmToken: suspend () -> String?,
) {
    /**
     * Joins with [code] as typed and [displayName]. On success it saves role FAMILY, the member token, the
     * parent's name and the dashboard link, whose view key opens the full log. A failure leaves the
     * settings untouched. A malformed code or a blank name fails with "bad_request" before any call.
     */
    suspend fun join(code: String, displayName: String): Result<FamilyJoinResponse> {
        val pairCode = JoinCode.normalize(code)
            ?: return Result.failure(BackendError(BAD_REQUEST, "the code must be 6 letters and digits"))
        val name = displayName.trim()
        if (name.isEmpty()) return Result.failure(BackendError(BAD_REQUEST, "the name must not be blank"))
        val request = FamilyJoinRequest(pair_code = pairCode, display_name = name, fcm_token = tokenOrNull())
        return backend.familyJoin(request).onSuccess { joined ->
            settings.update {
                it.copy(
                    role = Role.FAMILY,
                    memberToken = joined.member_token,
                    familyParentName = joined.family.parent_name,
                    dashboardUrl = joined.dashboard_url,
                )
            }
        }
    }

    /**
     * Sends a new or rotated Firebase token to the family, but only once this phone has joined (role
     * FAMILY with a member token). True when the server took it.
     */
    suspend fun onNewToken(token: String): Boolean {
        val current = settings.settings.value
        if (current.role != Role.FAMILY || current.memberToken == null || token.isBlank()) return false
        return backend.familyToken(FamilyTokenRequest(token)).isSuccess
    }

    private suspend fun tokenOrNull(): String? = try {
        fcmToken()?.takeIf { it.isNotBlank() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val BAD_REQUEST = "bad_request"
    }
}
