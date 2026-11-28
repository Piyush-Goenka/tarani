package com.cohelper.flows.uber

import com.cohelper.core.model.SavedPlace
import java.math.BigDecimal

/**
 * Uber's documented ride deep link (spec: "Deep links shorten rides and routes"). Uber opens with the pickup
 * at the phone's location and the drop at a saved place; on Android the drop shows once the pickup spot is
 * confirmed.
 */
object UberDeepLink {

    /**
     * `uber://?action=setPickup&pickup=my_location&dropoff[latitude]=<lat>&dropoff[longitude]=<lng>`
     * `&dropoff[nickname]=<label>&dropoff[formatted_address]=<address>`. The label and address are
     * percent-encoded (RFC 3986: a space is %20, a comma %2C), and the brackets stay literal.
     */
    fun build(place: SavedPlace): String =
        "uber://?action=setPickup&pickup=my_location" +
            "&dropoff[latitude]=${decimal(place.lat)}" +
            "&dropoff[longitude]=${decimal(place.lng)}" +
            "&dropoff[nickname]=${percentEncode(place.label)}" +
            "&dropoff[formatted_address]=${percentEncode(place.address)}"

    /** A coordinate as a plain decimal: never an exponent (Double.toString writes 1.0E-4), no trailing zeros. */
    private fun decimal(value: Double): String = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

    /** RFC 3986 percent-encoding of the UTF-8 bytes: only A-Z, a-z, 0-9 and "-._~" stay as they are. */
    private fun percentEncode(text: String): String = buildString {
        for (byte in text.encodeToByteArray()) {
            val b = byte.toInt() and 0xFF
            val c = b.toChar()
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c in UNRESERVED_MARKS) {
                append(c)
            } else {
                append('%').append(HEX[b shr 4]).append(HEX[b and 0x0F])
            }
        }
    }

    private const val UNRESERVED_MARKS = "-._~"
    private const val HEX = "0123456789ABCDEF"
}
