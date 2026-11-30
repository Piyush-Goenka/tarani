package com.cohelper.agent

import com.cohelper.core.model.FormSlots
import com.cohelper.core.model.GroceryItem
import com.cohelper.core.model.GrocerySlots
import com.cohelper.core.model.Intent
import com.cohelper.core.model.Lang
import com.cohelper.core.model.RideSlots
import com.cohelper.core.model.RouteSlots
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.model.encodeSlots
import com.cohelper.core.ports.TaskContext
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GoalWriterTest {

    // ------------------------------------------------------------------ the card's four examples, verbatim

    @Test
    fun rideToASavedPlace() = assertEquals(
        "Book a ride with ride type auto to Hanuman Mandir (28.6315, 77.2167) in Uber, Ola or Rapido, paying by cash." + CASH_RULE,
        goal(Intent.RIDE, encodeSlots(RideSlots("Hanuman Mandir", "Hanuman Mandir", "auto")), listOf(MANDIR)),
    )

    @Test
    fun grocery() = assertEquals(
        "Order 1 kg capsicum in Blinkit or Zepto with Cash on Delivery." + CASH_RULE,
        goal(Intent.GROCERY, encodeSlots(GrocerySlots(listOf(GroceryItem("capsicum", 1.0, "kg")), "any"))),
    )

    @Test
    fun route() = assertEquals(
        "Show public transport directions from New Delhi Railway Station to Rajiv Chowk in Google Maps." + CASH_RULE,
        goal(Intent.ROUTE, encodeSlots(RouteSlots("New Delhi Railway Station", "Rajiv Chowk", "transit"))),
    )

    @Test
    fun form() = assertEquals(
        "Open the Google Form at $FORM_URL. Ask the user each question, type their answers, read all answers back, then submit." + CASH_RULE,
        goal(Intent.FORM, encodeSlots(FormSlots(FORM_URL))),
    )

    @Test
    fun formGoalWithoutUrl() = assertEquals(
        "Fill in the Google Form that is open on the screen. Ask the user each question, type their answers, read all answers back, then submit." +
            CASH_RULE,
        goal(Intent.FORM, encodeSlots(FormSlots(null))),
    )

    // ------------------------------------------------------------------ unknown slots are left out

    @Test
    fun unknownSlotsAreLeftOut() {
        assertEquals(
            "Show public transport directions to Rajiv Chowk in Google Maps." + CASH_RULE,
            goal(Intent.ROUTE, encodeSlots(RouteSlots(null, "Rajiv Chowk", "transit"))),
        )
        assertEquals(
            "Book a ride to AIIMS Delhi in Uber, Ola or Rapido, paying by cash." + CASH_RULE,
            goal(Intent.RIDE, encodeSlots(RideSlots(null, "AIIMS Delhi", "any"))),
            "ride type any is no preference",
        )
        assertEquals(
            "Order groceries in Blinkit or Zepto with Cash on Delivery." + CASH_RULE,
            goal(Intent.GROCERY, encodeSlots(GrocerySlots(emptyList(), "any"))),
        )
        assertEquals("Book a ride in Uber, Ola or Rapido, paying by cash." + CASH_RULE, goal(Intent.RIDE, JsonObject(emptyMap())))
        assertEquals("Show directions in Google Maps." + CASH_RULE, goal(Intent.ROUTE, JsonObject(emptyMap())))
    }

    @Test
    fun malformedSlotsNeverThrow() {
        val wrongTypes = buildJsonObject {
            put("items", "capsicum")
            put("app", 5)
            putJsonObject("destination_query") { put("text", "AIIMS") }
            put("place_label", true)
            put("ride_type", "")
        }
        for (intent in Intent.entries) {
            assertTrue(goal(intent, wrongTypes).endsWith(CASH_RULE), "$intent")
        }
        assertEquals("Order groceries in Blinkit or Zepto with Cash on Delivery." + CASH_RULE, goal(Intent.GROCERY, wrongTypes))
    }

    // ------------------------------------------------------------------ rides

    @Test
    fun rideWithoutASavedPlaceUsesTheSpokenDestination() = assertEquals(
        "Book a ride with ride type car to AIIMS Delhi in Uber, Ola or Rapido, paying by cash." + CASH_RULE,
        goal(Intent.RIDE, encodeSlots(RideSlots(null, "AIIMS Delhi", "car")), listOf(MANDIR)),
    )

    @Test
    fun savedPlaceMatchesLikeTheUberFlow() {
        // CH-18's rule: place_label equals a saved label, ignoring case; failing that, the first saved
        // label that appears in destination_query.
        val expected = "Book a ride with ride type auto to Hanuman Mandir (28.6315, 77.2167) in Uber, Ola or Rapido, paying by cash." + CASH_RULE
        assertEquals(expected, goal(Intent.RIDE, encodeSlots(RideSlots("hanuman mandir", "mandir", "auto")), listOf(MANDIR)))
        assertEquals(expected, goal(Intent.RIDE, encodeSlots(RideSlots(null, "hanuman mandir near CP", "auto")), listOf(HOME, MANDIR)))
    }

    @Test
    fun unsavedPlaceKeepsItsNameWithoutCoordinates() = assertEquals(
        "Book a ride with ride type auto to Dadi ka ghar in Uber, Ola or Rapido, paying by cash." + CASH_RULE,
        goal(Intent.RIDE, encodeSlots(RideSlots("Dadi ka ghar", "", "auto")), listOf(MANDIR)),
    )

    @Test
    fun aSavedPlaceWithABlankLabelMatchesNothing() = assertEquals(
        "Book a ride to AIIMS Delhi in Uber, Ola or Rapido, paying by cash." + CASH_RULE,
        goal(Intent.RIDE, encodeSlots(RideSlots(null, "AIIMS Delhi", "any")), listOf(SavedPlace(" ", "Somewhere", 1.0, 2.0))),
    )

    @Test
    fun coordinatesKeepAtMostSixDecimals() = assertEquals(
        "Book a ride to Home (28.6, 77.123457) in Uber, Ola or Rapido, paying by cash." + CASH_RULE,
        goal(Intent.RIDE, encodeSlots(RideSlots("Home", "Home", "any")), listOf(SavedPlace("Home", "Placeholder Colony", 28.6, 77.1234567))),
    )

    @Test
    fun numbersStayAsciiInAnyPhoneLocale() {
        // A Marathi phone formats numbers with Devanagari digits by default; the goal must not.
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("mr-IN-u-nu-deva"))
            rideToASavedPlace()
            assertEquals(
                "Order 0.5 kg tomato in Zepto with Cash on Delivery." + CASH_RULE,
                goal(Intent.GROCERY, encodeSlots(GrocerySlots(listOf(GroceryItem("tomato", 0.5, "kg")), "zepto"))),
            )
        } finally {
            Locale.setDefault(saved)
        }
    }

    // ------------------------------------------------------------------ groceries and routes

    @Test
    fun groceryListsEveryItemInTheChosenApp() = assertEquals(
        "Order 1 kg capsicum, 500 g paneer and 2 bread in Blinkit with Cash on Delivery." + CASH_RULE,
        goal(
            Intent.GROCERY,
            encodeSlots(
                GrocerySlots(listOf(GroceryItem("capsicum", 1.0, "kg"), GroceryItem("paneer", 500.0, "g"), GroceryItem("bread", 2.0, null)), "blinkit"),
            ),
        ),
    )

    @Test
    fun routeModesNameTheDirections() {
        assertEquals(
            "Show driving directions to Rajiv Chowk in Google Maps." + CASH_RULE,
            goal(Intent.ROUTE, encodeSlots(RouteSlots(null, "Rajiv Chowk", "driving"))),
        )
        assertEquals(
            "Show walking directions from India Gate to Rajiv Chowk in Google Maps." + CASH_RULE,
            goal(Intent.ROUTE, encodeSlots(RouteSlots("India Gate", "Rajiv Chowk", "walking"))),
        )
    }

    // ------------------------------------------------------------------ every goal

    @Test
    fun anyOtherIntentAsksTheAgentToStop() {
        // The router sends only ride, grocery, route and form to the agent; anything else gets a goal
        // that ends the task at once instead of letting the model guess.
        for (intent in listOf(Intent.SCAM_CHECK, Intent.REMINDER_ACK, Intent.STOP, Intent.SMALLTALK, Intent.REFUSE_PAYMENT, Intent.UNKNOWN)) {
            assertEquals(
                "There is no phone task to do, so return done with success false." + CASH_RULE,
                goal(intent, JsonObject(emptyMap())),
                "$intent",
            )
        }
    }

    @Test
    fun everyGoalIsOneLineEndingWithTheCashRule() {
        val messy = encodeSlots(RideSlots(null, "  AIIMS\n  Delhi  ", "auto"))
        assertEquals("Book a ride with ride type auto to AIIMS Delhi in Uber, Ola or Rapido, paying by cash." + CASH_RULE, goal(Intent.RIDE, messy))
        for (intent in Intent.entries) {
            val text = goal(intent, JsonObject(emptyMap()))
            assertTrue(text.endsWith(CASH_RULE) && '\n' !in text, "$intent: $text")
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun goal(intent: Intent, slots: JsonObject, savedPlaces: List<SavedPlace> = emptyList()): String =
        GoalWriter.goal(TaskContext("task-1", intent, slots, Lang.HI, rehearsal = true, spendingCapInr = 1500), savedPlaces)

    private companion object {
        /** The card: the text always ends with this. Written out here, not read from GoalWriter. */
        const val CASH_RULE = " Use cash only. Never pay online."
        const val FORM_URL = "https://forms.gle/example"
        val MANDIR = SavedPlace("Hanuman Mandir", "Hanuman Mandir, CP", 28.6315, 77.2167)
        val HOME = SavedPlace("Home", "Placeholder Colony", 28.5, 77.1)
    }
}
