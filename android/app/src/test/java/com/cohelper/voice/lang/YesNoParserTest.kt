package com.cohelper.voice.lang

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.YesNo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YesNoParserTest {

    @Test fun parsesAcrossLanguages() {
        assertEquals(YesNo.YES, YesNoParser.parse("haan ji", Lang.HI)); assertEquals(YesNo.NO, YesNoParser.parse("नहीं", Lang.HI))
        assertEquals(YesNo.STOP, YesNoParser.parse("ruko", Lang.HI)); assertEquals(YesNo.YES, YesNoParser.parse("ஆமா", Lang.TA))
        assertEquals(YesNo.NO, YesNoParser.parse("না", Lang.BN)); assertEquals(YesNo.MISHEARD, YesNoParser.parse("galat suna", Lang.HI))
        assertEquals(YesNo.STOP, YesNoParser.parse("nahi nahi ruko", Lang.HI))
    }

    @Test fun unclearIsNull() {
        assertNull(YesNoParser.parse("hmm", Lang.HI)); assertNull(YesNoParser.parse("haan nahi", Lang.HI))
        assertNull(YesNoParser.parse("mera naam Asha hai", Lang.HI))   // "na" inside "naam" must not match
    }

    // Beyond the card.

    /** Every word the card lists is understood on its own. "हो" is Marathi's yes, so it is checked in Marathi. */
    @Test
    fun everyWordOnTheCardIsUnderstood() {
        val stop = listOf(
            "ruko", "rukiye", "roko", "stop", "band karo", "bas karo", "रुको", "रुकिए", "நிறுத்து", "থামো", "ఆపు",
            "थांबा", "થોભો", "ನಿಲ್ಲಿಸು", "നിർത്തൂ", "ਰੁਕੋ", "ରୁହ",
        )
        val misheard = listOf("galat", "galat suna", "wrong", "गलत")
        val no = listOf(
            "nahi", "nahin", "na", "mat", "no", "nope", "नहीं", "ना", "இல்லை", "வேண்டாம்", "না", "లేదు", "వద్దు",
            "नाही", "नको", "ના", "ಇಲ್ಲ", "ಬೇಡ", "ഇല്ല", "വേണ്ട", "ਨਹੀਂ", "ନା",
        )
        val yes = listOf(
            "haan", "han", "ha", "haa", "ji", "theek hai", "thik hai", "kar do", "karo", "ok", "okay", "yes", "sahi", "bilkul",
            "हाँ", "हां", "जी", "ठीक है", "ஆமா", "ஆம்", "சரி", "হ্যাঁ", "ঠিক আছে", "అవును", "సరే", "होय", "હા", "ಹೌದು",
            "ಸರಿ", "അതെ", "ശരി", "ਹਾਂ", "ਜੀ", "ହଁ", "ହଉ",
        )
        for (word in stop) assertEquals(YesNo.STOP, YesNoParser.parse(word, Lang.HI), word)
        for (word in misheard) assertEquals(YesNo.MISHEARD, YesNoParser.parse(word, Lang.HI), word)
        for (word in no) assertEquals(YesNo.NO, YesNoParser.parse(word, Lang.HI), word)
        for (word in yes) assertEquals(YesNo.YES, YesNoParser.parse(word, Lang.HI), word)
        assertEquals(YesNo.YES, YesNoParser.parse("हो", Lang.MR))
    }

    /** CH-32: the server stops on these too, because speech-to-text writes Hindi in Devanagari. */
    @Test
    fun devanagariStopWordsMatchTheServer() {
        for (word in listOf("रोको", "बंद करो", "बस करो")) assertEquals(YesNo.STOP, YesNoParser.parse(word, Lang.HI), word)
    }

    @Test
    fun caseSpacesAndPunctuationDoNotMatter() {
        assertEquals(YesNo.YES, YesNoParser.parse("Haan!", Lang.HI))
        assertEquals(YesNo.YES, YesNoParser.parse("  OK.  ", Lang.EN))
        assertEquals(YesNo.NO, YesNoParser.parse("नहीं।", Lang.HI))
        assertEquals(YesNo.STOP, YesNoParser.parse("Bas   karo, ruko!!", Lang.HI))
        assertEquals(YesNo.YES, YesNoParser.parse("Theek-hai", Lang.HI))
    }

    @Test
    fun wordsHiddenInsideOtherWordsDoNotCount() {
        for (text in listOf("hanuman mandir", "Nashik", "stopwatch", "okra", "Yesterday", "nahiin", "jitna")) {
            assertNull(YesNoParser.parse(text, Lang.HI), text)
        }
    }

    @Test
    fun stopComesFirstEvenInsideAYesPhrase() {
        // "kar do" alone is yes, but "band kar do" and "bas kar do" mean stop.
        for (text in listOf("band kar do", "bas kar do", "बंद कर दो", "बस कर दो", "haan haan ruko", "रोक दो")) {
            assertEquals(YesNo.STOP, YesNoParser.parse(text, Lang.HI), text)
        }
    }

    @Test
    fun misheardComesBeforeYesAndNo() {
        assertEquals(YesNo.MISHEARD, YesNoParser.parse("haan, galat suna", Lang.HI))
        assertEquals(YesNo.MISHEARD, YesNoParser.parse("nahi nahi, गलत", Lang.HI))
    }

    @Test
    fun negatedYesWordsReadAsNo() {
        for (text in listOf("mat karo", "bilkul nahi", "ji nahi", "नहीं जी", "not ok", "cancel kar do", "abhi mat karo")) {
            assertEquals(YesNo.NO, YesNoParser.parse(text, Lang.HI), text)
        }
    }

    @Test
    fun hoIsYesOnlyInMarathi() {
        assertEquals(YesNo.YES, YesNoParser.parse("हो, ठीक आहे", Lang.MR))
        // In Hindi "हो" is a form of "to be": "what is happening?" is not a yes.
        assertNull(YesNoParser.parse("क्या हो रहा है", Lang.HI))
        assertEquals(YesNo.NO, YesNoParser.parse("नहीं हो पाएगा", Lang.HI))
    }

    @Test
    fun blankIsNull() {
        assertNull(YesNoParser.parse("", Lang.HI))
        assertNull(YesNoParser.parse(" ... ।", Lang.HI))
    }
}
