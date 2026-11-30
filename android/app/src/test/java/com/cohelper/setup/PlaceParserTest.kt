package com.cohelper.setup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceParserTest {

    @Test
    fun parsesPlainLatLng() = assertEquals(28.6315 to 77.2167, PlaceParser.parseLatLng("28.6315, 77.2167"))

    @Test
    fun parsesMapsUrl() =
        assertEquals(28.6315 to 77.2167, PlaceParser.parseLatLng("https://www.google.com/maps/@28.6315,77.2167,17z"))

    @Test
    fun rejectsGarbage() = assertNull(PlaceParser.parseLatLng("near the temple"))

    @Test
    fun plainFormsWithSpacesAndSigns() {
        assertEquals(28.6315 to 77.2167, PlaceParser.parseLatLng("  28.6315 77.2167 "))
        assertEquals(-33.8688 to 151.2093, PlaceParser.parseLatLng("-33.8688,151.2093"))
        assertEquals(28.6315 to 77.2167, PlaceParser.parseLatLng("+28.6315, +77.2167"))
    }

    @Test
    fun parsesQueryAndGeoLinks() {
        assertEquals(28.6315 to 77.2167, PlaceParser.parseLatLng("https://maps.google.com/?q=28.6315,77.2167"))
        assertEquals(28.6315 to 77.2167, PlaceParser.parseLatLng("https://www.google.com/maps/search/?api=1&query=28.6315%2C77.2167"))
        assertEquals(28.6315 to 77.2167, PlaceParser.parseLatLng("geo:28.6315,77.2167?z=17"))
    }

    // A place link carries the map's centre after "@" and the pin itself in "!3d<lat>!4d<lng>".
    @Test
    fun placePinWinsOverTheMapCentre() = assertEquals(
        28.6315 to 77.2167,
        PlaceParser.parseLatLng(
            "https://www.google.com/maps/place/Hanuman+Mandir/@28.6301,77.2101,17z/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d28.6315!4d77.2167",
        ),
    )

    @Test
    fun rejectsOutOfRangeWholeNumbersAndShortLinks() {
        assertNull(PlaceParser.parseLatLng("128.6315, 77.2167"))
        assertNull(PlaceParser.parseLatLng("28.6315, 277.2167"))
        assertNull(PlaceParser.parseLatLng("12, 4"))                       // a house and sector number, not a place
        assertNull(PlaceParser.parseLatLng("House 12.5, Sector 4.2"))
        assertNull(PlaceParser.parseLatLng("https://maps.app.goo.gl/AbCdEf123"))
        assertNull(PlaceParser.parseLatLng(""))
    }
}
