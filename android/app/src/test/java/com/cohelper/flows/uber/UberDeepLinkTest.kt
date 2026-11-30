package com.cohelper.flows.uber

import com.cohelper.core.allowlist.Allowlist
import com.cohelper.core.model.SavedPlace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UberDeepLinkTest {

    private val mandir = SavedPlace("Hanuman Mandir", "Hanuman Mandir, CP", 28.6315, 77.2167)

    // ------------------------------------------------------------------ the card's test

    @Test
    fun encodesPlace() = assertEquals(
        "uber://?action=setPickup&pickup=my_location&dropoff[latitude]=28.6315&dropoff[longitude]=77.2167" +
            "&dropoff[nickname]=Hanuman%20Mandir&dropoff[formatted_address]=Hanuman%20Mandir%2C%20CP",
        UberDeepLink.build(mandir),
    )

    // ------------------------------------------------------------------ encoding

    @Test
    fun labelInAnIndianScriptIsPercentEncodedAsUtf8() {
        // मंदिर: each UTF-8 byte becomes %XX with uppercase hex digits.
        val link = UberDeepLink.build(mandir.copy(label = "मंदिर"))
        assertTrue(link.contains("&dropoff[nickname]=%E0%A4%AE%E0%A4%82%E0%A4%A6%E0%A4%BF%E0%A4%B0&"), link)
    }

    @Test
    fun reservedCharactersCannotBreakTheQuery() {
        val link = UberDeepLink.build(mandir.copy(address = "A&B=C?D#E/F+G[1]'%"))
        assertTrue(link.endsWith("&dropoff[formatted_address]=A%26B%3DC%3FD%23E%2FF%2BG%5B1%5D%27%25"), link)
    }

    @Test
    fun unreservedCharactersStayAsTheyAre() {
        val link = UberDeepLink.build(mandir.copy(label = "Gate-2_old.road~A9"))
        assertTrue(link.contains("&dropoff[nickname]=Gate-2_old.road~A9&"), link)
    }

    @Test
    fun coordinatesArePlainDecimals() {
        val link = UberDeepLink.build(mandir.copy(lat = -33.8688, lng = 151.0))
        assertTrue(link.contains("&dropoff[latitude]=-33.8688&dropoff[longitude]=151&"), link)
        // Double.toString would write 1.0E-4; a link needs the plain form.
        assertTrue(UberDeepLink.build(mandir.copy(lat = 0.0001)).contains("dropoff[latitude]=0.0001&"))
    }

    @Test
    fun linkIsOnTheAllowlist() = assertTrue(Allowlist.urlAllowed(UberDeepLink.build(mandir)))
}
