package com.cohelper.flows.uber

/**
 * Every pattern the Uber flow reads Uber's screens with, kept in one object so that a pass over the team's
 * real dumps (CH-04, contracts/fixtures/screens/real/) edits only this file. The values start from the
 * synthetic screens (contracts/fixtures/screens/synthetic/uber-*.xml) and stay guesses until a real dump
 * confirms them; record every change in the CH-18 card's Log. UberSelectorsTest checks each one against
 * `Fixtures.preferReal`, so it runs on the real dumps as soon as they exist.
 *
 * The node patterns match a node's text or desc anywhere (core/screen `findText`), so the exact labels are
 * anchored with ^ and $. FARE and ETA find a value inside a text.
 */
object UberSelectors {
    /** The stage where the rider is still choosing a pickup spot, before a ride is selected. */
    val PICKUP_STAGE = Regex("(?i)^choose (your |a )?pickup (spot|location)$")

    /** The pickup-spot button the deep link lands on. Not a final button (CH-16), so it needs no consent. */
    val PICKUP_CONFIRM = Regex("(?i)^confirm pickup$")

    /** The title of the ride list. */
    val RIDE_LIST_MARKER = Regex("(?i)choose a (ride|trip)")

    /** The name inside the auto row. */
    val RIDE_AUTO = Regex("(?i)^(uber )?auto$")

    /** The name inside a car row; the first one on screen is taken. */
    val RIDE_CAR = Regex("(?i)^(uber ?go|go sedan|premier)$")

    /** The payment method shown on the ride list; its label names the method in use. */
    val PAYMENT_ROW = Regex("(?i)^(cash|upi|paytm|card|payment)\\b")

    /** Cash: on the payment row once chosen, and as an option in Uber's payment picker. */
    val CASH_OPTION = Regex("(?i)^cash$")

    /** The final button, which requests the ride. */
    val REQUEST_BUTTON = Regex("(?i)^(confirm (uber ?go|(uber )?auto|go sedan|premier)|request|book)\\b")

    /** Shown once the request has gone out. */
    val SEARCHING_MARKER = Regex("(?i)finding your ride|looking for|connecting you")

    /** The button that closes a promotion or tip sheet. */
    val POPUP_DISMISS = Regex("(?i)^(not now|skip|close|dismiss|later)$")

    /** A fare inside a ride row: "₹120", "₹ 1,240". */
    val FARE = Regex("₹\\s?[0-9][0-9,]*(?:\\.[0-9]{1,2})?")

    /** An arrival time inside a ride row: "3 min" out of "3 min away". */
    val ETA = Regex("(\\d+)\\s*min")
}
