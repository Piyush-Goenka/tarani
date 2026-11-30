package com.cohelper.flows.transit

import java.net.URLEncoder

/**
 * Google Maps URLs. They need no API key, and on Android they open the Maps app when it is installed
 * (spec > "Deep links shorten rides and routes"). Every one starts with https://www.google.com/maps/,
 * an allowlisted prefix.
 */
object MapsLinks {

    private const val DIRECTIONS = "https://www.google.com/maps/dir/?api=1"

    /**
     * Directions to [to], from [from] or, when [from] is null, from wherever the phone is. [mode] is
     * RouteSlots.mode: "transit", "driving" or "walking". Each value is percent-encoded (a space becomes
     * %20), so a place name can never end its parameter or add another one.
     */
    fun directions(from: String?, to: String, mode: String = "transit"): String = buildString {
        append(DIRECTIONS)
        if (from != null) append("&origin=").append(encode(from))
        append("&destination=").append(encode(to))
        append("&travelmode=").append(encode(mode))
    }

    /**
     * URLEncoder writes form encoding, where a space is "+". A literal "+" has already become %2B by then,
     * so every "+" left is a space. The String charset overload runs on every API level (minSdk 29); the
     * Charset one needs API 33.
     */
    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
