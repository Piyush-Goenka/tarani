package com.cohelper.flows.transit

import kotlin.test.Test
import kotlin.test.assertEquals

class MapsLinksTest {

    // ------------------------------------------------------------------ the card's tests

    @Test
    fun transitLinkWithOrigin() = assertEquals(
        "https://www.google.com/maps/dir/?api=1&origin=New%20Delhi%20Railway%20Station&destination=Rajiv%20Chowk&travelmode=transit",
        MapsLinks.directions("New Delhi Railway Station", "Rajiv Chowk"),
    )

    @Test
    fun linkWithoutOrigin() = assertEquals(
        "https://www.google.com/maps/dir/?api=1&destination=Rajiv%20Chowk&travelmode=transit",
        MapsLinks.directions(null, "Rajiv Chowk"),
    )

    // ------------------------------------------------------------------ encoding

    /** A place name can never end its parameter or add another one, and a literal "+" stays a plus, not a space. */
    @Test
    fun reservedCharactersStayInsideTheirParameter() = assertEquals(
        "https://www.google.com/maps/dir/?api=1&origin=Gate%20%233%2C%20Hauz%20Khas" +
            "&destination=Lajpat%20Nagar%20%26%20C%2B%20Block&travelmode=transit",
        MapsLinks.directions("Gate #3, Hauz Khas", "Lajpat Nagar & C+ Block"),
    )
}
