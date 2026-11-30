package com.cohelper.setup

import com.cohelper.core.model.Lang
import com.cohelper.core.model.PairRequest
import com.cohelper.core.model.PairResponse
import com.cohelper.core.ports.BackendClient
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.Role
import com.cohelper.core.ports.SettingsStore
import kotlin.coroutines.cancellation.CancellationException

/**
 * Pairs the parent's phone with the family backend (POST /pair). On success the phone becomes the
 * parent's: settings keep the device token (sent as x-device-token from then on), the family join
 * link and the dashboard link. On any failure the settings are left exactly as they were.
 */
class PairingService(private val backend: BackendClient, private val settings: SettingsStore) {

    suspend fun pair(parentName: String, home: Lang, deviceName: String): Result<PairResponse> {
        val name = parentName.trim()
        if (name.isEmpty()) return Result.failure(BackendError(BAD_REQUEST, "the parent's name is empty"))
        val request = PairRequest(
            parent_name = name,
            home_language = home,
            device_name = deviceName.trim().ifEmpty { DEFAULT_DEVICE_NAME },
        )
        val response = backend.pair(request).getOrElse { return Result.failure(it) }
        return try {
            settings.update {
                it.copy(
                    role = Role.PARENT,
                    parentName = name,
                    homeLanguage = home,
                    deviceToken = response.device_token,
                    familyJoinLink = response.join_link,
                    dashboardUrl = response.dashboard_url,
                )
            }
            Result.success(response)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        /** Sent when the phone reports no maker or model (the contract needs a non-empty name). */
        const val DEFAULT_DEVICE_NAME = "Android phone"

        private const val BAD_REQUEST = "bad_request"

        private val JOIN_LINK = Regex("""^cohelper://join\?code=([A-Z0-9]{6})$""", RegexOption.IGNORE_CASE)

        /** The 6-character pair code inside a join link (`cohelper://join?code=K7M4QX`), or null. */
        fun codeFromLink(link: String?): String? =
            link?.trim()?.let { JOIN_LINK.matchEntire(it) }?.groupValues?.get(1)?.uppercase()

        /** What "Share with family" sends. */
        fun shareText(code: String): String = "Install Tarani, choose Family member’s phone and enter code $code."

        /** A plain-English reason for the child, shown under the Pair button. */
        fun failureText(error: Throwable): String = when (val code = (error as? BackendError)?.code) {
            BackendError.NETWORK ->
                "No internet connection, or the server did not answer. Check the internet and try again."
            BackendError.NOT_CONFIGURED ->
                "This app was built without the backend address. Put BACKEND_BASE_URL and APP_KEY in android/secrets.properties and build again."
            BackendError.UNAUTHORIZED ->
                "The server refused the app key. Check APP_KEY in android/secrets.properties."
            BAD_REQUEST ->
                "The server refused the details (bad_request). Check the parent's name and try again."
            null ->
                "Could not save the pairing on this phone (${error.message ?: error::class.simpleName}). Try again."
            else ->
                "The server could not pair this phone ($code). Try again in a minute."
        }
    }
}
