package com.cohelper.family

import com.cohelper.core.model.PairResponse
import com.cohelper.fakes.fixture
import com.cohelper.fakes.readContract
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JoinCodeTest {

    @Test
    fun normalizesCodes() {
        assertEquals("ABC234", JoinCode.normalize(" abc-234 "))
        assertNull(JoinCode.normalize("ABC23"))
        // The letter I is not in the alphabet (nor are L, O, 0 and 1).
        assertNull(JoinCode.normalize("ABCI23"))
    }

    @Test
    fun normalizeDropsSpacesAndDashesAnywhereAndRejectsOtherLengths() {
        assertEquals("K7M4QX", JoinCode.normalize("k7m 4qx"))
        assertEquals("K7M4QX", JoinCode.normalize("K7-M4-QX"))
        assertNull(JoinCode.normalize("K7M4QXA"))
        assertNull(JoinCode.normalize(""))
        assertNull(JoinCode.normalize("ABC0OL"))
    }

    @Test
    fun readsCodeFromLink() = assertEquals("ABC234", JoinCode.fromLink("cohelper://join?code=ABC234"))

    @Test
    fun fromLinkNormalizesAndRejectsOtherLinks() {
        assertEquals("ABC234", JoinCode.fromLink("COHELPER://JOIN?code=abc-234"))
        assertEquals("ABC234", JoinCode.fromLink("cohelper://join?from=qr&code=ABC%20234"))
        assertNull(JoinCode.fromLink("cohelper://join"))
        assertNull(JoinCode.fromLink("cohelper://join?code=ABCI23"))
        assertNull(JoinCode.fromLink("https://example.com/join?code=ABC234"))
        assertNull(JoinCode.fromLink("not a link"))
    }

    @Test
    fun readsThePairFixturesJoinLink() {
        val pair = fixture<PairResponse>("pair.response.default")
        assertEquals(pair.pair_code, JoinCode.fromLink(pair.join_link))
    }

    @Test
    fun alphabetMatchesTheContract() {
        val contract = Regex("PAIR_CODE_ALPHABET = \"([^\"]+)\"").find(readContract("ts/types.ts"))?.groupValues?.get(1)
        assertEquals(contract, JoinCode.ALPHABET)
    }

    @Test
    fun typedInputKeepsOnlyCodeCharacters() {
        assertEquals("ABC234", JoinCode.filterTyped("abc-234"))
        assertEquals("K7M4QX", JoinCode.filterTyped("k7m4qx99"))
        assertEquals("AB", JoinCode.filterTyped("a I l O 0 1 b"))
    }
}
