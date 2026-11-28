package com.cohelper.family

import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder

/**
 * The 6-character pair code from the parent's setup screen. A family phone types it, or gets it from a
 * `cohelper://join?code=` link, to join the family (plan > Contracts v1 > /family-join).
 */
object JoinCode {
    /** contracts/ts/types.ts PAIR_CODE_ALPHABET: no I, L, O, 0 or 1, so a code reads aloud cleanly. */
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 6

    /**
     * The code as the server stores it: trimmed, uppercased, without spaces and dashes. Null unless that
     * leaves exactly [LENGTH] characters, all from [ALPHABET].
     */
    fun normalize(input: String): String? {
        val code = input.uppercase().filterNot { it.isWhitespace() || it == '-' }
        return code.takeIf { it.length == LENGTH && it.all { c -> c in ALPHABET } }
    }

    /** "cohelper://join?code=ABC234" -> "ABC234". Null for any other link, or when its code is malformed. */
    fun fromLink(uri: String): String? {
        val parsed = try {
            URI(uri.trim())
        } catch (e: URISyntaxException) {
            return null
        }
        if (!parsed.scheme.equals("cohelper", ignoreCase = true) || !parsed.host.equals("join", ignoreCase = true)) return null
        val value = parsed.rawQuery
            ?.split('&')
            ?.firstOrNull { it.substringBefore('=') == "code" }
            ?.substringAfter('=', missingDelimiterValue = "")
            ?: return null
        val decoded = try {
            URLDecoder.decode(value, "UTF-8")
        } catch (e: IllegalArgumentException) {
            return null
        }
        return normalize(decoded)
    }

    /** What the code boxes keep from typed or pasted text: code characters only, uppercased, at most six. */
    fun filterTyped(input: String): String = input.uppercase().filter { it in ALPHABET }.take(LENGTH)
}
