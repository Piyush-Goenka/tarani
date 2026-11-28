package com.cohelper.setup

import java.net.URLDecoder

/**
 * Reads a latitude and longitude the child pasted instead of an address: "28.6315, 77.2167", or a
 * Google Maps link. Setup uses it when Geocoder is missing or cannot find the address. Pure Kotlin.
 */
object PlaceParser {

    /** A decimal degree. Whole numbers are refused, so "House 12, Sector 4" never becomes a place. */
    private const val NUM = """[+-]?\d{1,3}\.\d+"""

    private val PLAIN = Regex("""^\s*($NUM)\s*(?:,\s*|\s+)($NUM)\s*$""")

    // Link forms, most precise first: a place link puts the pin in "!3d<lat>!4d<lng>" and only the map's
    // centre after "@"; share and search links use q=, query= or ll=; Android uses geo:<lat>,<lng>.
    private val LINK_FORMS = listOf(
        Regex("""!3d($NUM)!4d($NUM)"""),
        Regex("""[?&](?:q|query|ll|destination|daddr|center)=(?:loc:)?($NUM)\s*,\s*($NUM)"""),
        Regex("""(?i)\bgeo:($NUM)\s*,\s*($NUM)"""),
        Regex("""@($NUM),($NUM)"""),
    )

    /** (latitude, longitude), or null when [text] holds no usable coordinates (a short goo.gl link has none). */
    fun parseLatLng(text: String): Pair<Double, Double>? {
        PLAIN.matchEntire(text)?.let { return inRange(it) }
        val decoded = urlDecoded(text)
        for (form in LINK_FORMS) {
            form.find(decoded)?.let { m -> inRange(m)?.let { return it } }
        }
        return null
    }

    private fun inRange(m: MatchResult): Pair<Double, Double>? {
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lng = m.groupValues[2].toDoubleOrNull() ?: return null
        return if (lat in -90.0..90.0 && lng in -180.0..180.0) lat to lng else null
    }

    /** "query=28.6315%2C77.2167" becomes "query=28.6315,77.2167"; text that is not valid escaping stays as it is. */
    private fun urlDecoded(text: String): String =
        if ('%' !in text) text else try {
            URLDecoder.decode(text, "UTF-8")
        } catch (e: IllegalArgumentException) {
            text
        }
}
