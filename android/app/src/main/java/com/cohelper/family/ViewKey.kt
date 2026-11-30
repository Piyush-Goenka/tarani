package com.cohelper.family

import java.net.URLDecoder

/**
 * The family's view key, read from the dashboard link that /family-join returned
 * (`<base>/?key=<url-encoded view key>`). It is all /family-feed asks for, so the family app reads the
 * full log with it instead of opening the web dashboard (plan > Decisions 8).
 */
object ViewKey {
    private val KEY_PARAM = Regex("[?&]key=([^&#]*)")

    /**
     * "https://x.example/?key=abc" -> "abc"; null when the url or its key is missing. The backend sends a
     * relative "/?key=abc" when DASHBOARD_BASE_URL is not set, and that works too.
     */
    fun fromDashboardUrl(url: String?): String? {
        val raw = url?.let { KEY_PARAM.find(it) }?.groupValues?.get(1) ?: return null
        val key = try {
            URLDecoder.decode(raw, "UTF-8")
        } catch (e: IllegalArgumentException) {
            return null
        }
        return key.trim().ifEmpty { null }
    }
}
