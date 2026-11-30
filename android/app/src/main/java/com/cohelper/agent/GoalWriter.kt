package com.cohelper.agent

import com.cohelper.core.model.Intent
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.ports.TaskContext
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * The task as one English sentence, the `goal` of every /agent-step request. The model reads only the
 * goal to learn what to do (CH-33's prompt: "It is the only source of what to do"), so every slot it
 * needs is written out here:
 *
 * - Ride: "Book a ride with ride type auto to Hanuman Mandir (28.6315, 77.2167) in Uber, Ola or Rapido,
 *   paying by cash." A saved place adds its coordinates; it is found as CH-18 finds it: `place_label`
 *   equal to a saved label, ignoring case, or else the first saved label inside `destination_query`.
 * - Grocery: "Order 1 kg capsicum in Blinkit or Zepto with Cash on Delivery."
 * - Route: "Show public transport directions from New Delhi Railway Station to Rajiv Chowk in Google Maps."
 * - Form: open the Google Form at the supplied URL or use the form already on screen, then ask,
 *   fill in and read back the answers before submitting.
 * - Any other intent never reaches the agent (the router sends only these four), so its goal tells the
 *   model to end the task.
 *
 * A slot that is missing, blank, the wrong JSON type, or "any" is left out. Numbers are written with
 * ASCII digits whatever the phone's locale, and the sentence always ends with [CASH_RULE].
 */
object GoalWriter {

    /** The money rule, at the end of every goal (plan > Global Constraints > Money). */
    const val CASH_RULE = " Use cash only. Never pay online."

    fun goal(task: TaskContext, savedPlaces: List<SavedPlace>): String {
        val slots = task.slots
        val sentence = when (task.intent) {
            Intent.RIDE -> ride(slots, savedPlaces)
            Intent.GROCERY -> grocery(slots)
            Intent.ROUTE -> route(slots)
            Intent.FORM -> form(slots)
            Intent.SCAM_CHECK, Intent.REMINDER_ACK, Intent.STOP, Intent.SMALLTALK, Intent.REFUSE_PAYMENT, Intent.UNKNOWN ->
                "There is no phone task to do, so return done with success false."
        }
        return sentence + CASH_RULE
    }

    private fun ride(slots: JsonObject, savedPlaces: List<SavedPlace>): String {
        val label = slots.text("place_label")
        val query = slots.text("destination_query")
        val place = savedPlace(label, query, savedPlaces)
        val rideType = slots.text("ride_type")?.lowercase()?.takeUnless { it == "any" }
        val destination = place?.let { placeWithCoordinates(it) } ?: query ?: label
        return buildString {
            append("Book a ride")
            rideType?.let { append(" with ride type ").append(it) }
            destination?.let { append(" to ").append(it) }
            append(" in Uber, Ola or Rapido, paying by cash.")
        }
    }

    private fun grocery(slots: JsonObject): String {
        val items = (slots["items"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::item) }
        val app = when (slots.text("app")?.lowercase()) {
            "blinkit" -> "Blinkit"
            "zepto" -> "Zepto"
            else -> "Blinkit or Zepto"
        }
        val what = if (items.isEmpty()) "groceries" else spokenList(items)
        return "Order $what in $app with Cash on Delivery."
    }

    private fun route(slots: JsonObject): String {
        val mode = when (slots.text("mode")?.lowercase()) {
            "transit" -> "public transport "
            "driving" -> "driving "
            "walking" -> "walking "
            else -> ""
        }
        return buildString {
            append("Show ").append(mode).append("directions")
            slots.text("from_query")?.let { append(" from ").append(it) }
            slots.text("to_query")?.let { append(" to ").append(it) }
            append(" in Google Maps.")
        }
    }

    private fun form(slots: JsonObject): String {
        val start = slots.text("url")?.let { "Open the Google Form at $it." }
            ?: "Fill in the Google Form that is open on the screen."
        return "$start Ask the user each question, type their answers, read all answers back, then submit."
    }

    /** CH-18's match: the saved label equal to [label], ignoring case, else the first saved label inside [query]. */
    private fun savedPlace(label: String?, query: String?, savedPlaces: List<SavedPlace>): SavedPlace? {
        val named = savedPlaces.filter { it.label.isNotBlank() }
        if (label != null) named.firstOrNull { it.label.trim().equals(label, ignoreCase = true) }?.let { return it }
        if (query != null) return named.firstOrNull { query.contains(it.label.trim(), ignoreCase = true) }
        return null
    }

    /** "Hanuman Mandir (28.6315, 77.2167)"; just the label when a coordinate is not a finite number. */
    private fun placeWithCoordinates(place: SavedPlace): String {
        val name = oneLine(place.label)
        if (!place.lat.isFinite() || !place.lng.isFinite()) return name
        return "$name (${decimal(place.lat, COORDINATE_DECIMALS)}, ${decimal(place.lng, COORDINATE_DECIMALS)})"
    }

    /** "1 kg capsicum", "2 bread": the quantity (when positive), the unit, then the name. */
    private fun item(item: JsonObject): String? {
        val name = item.text("name") ?: return null
        val qty = (item["qty"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() && it > 0 }
        return listOfNotNull(qty?.let { decimal(it, QUANTITY_DECIMALS) }, item.text("unit"), name).joinToString(" ")
    }

    /** "a", "a and b", "a, b and c". */
    private fun spokenList(parts: List<String>): String =
        if (parts.size == 1) parts.single() else parts.dropLast(1).joinToString(", ") + " and " + parts.last()

    /** At most [decimals] places, trailing zeros dropped, ASCII digits and a dot in every locale. */
    private fun decimal(value: Double, decimals: Int): String =
        BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    /** A string slot on one line, or null when it is missing, blank or not a JSON string. */
    private fun JsonObject.text(key: String): String? {
        val value = this[key] as? JsonPrimitive ?: return null
        if (!value.isString) return null
        return value.contentOrNull?.let(::oneLine)?.takeIf { it.isNotEmpty() }
    }

    private fun oneLine(text: String): String = text.trim().replace(WHITESPACE, " ")

    private val WHITESPACE = Regex("\\s+")
    private const val COORDINATE_DECIMALS = 6
    private const val QUANTITY_DECIMALS = 3
}
