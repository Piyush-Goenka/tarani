package com.cohelper.log

import com.cohelper.core.model.Lang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LogTextTest {

    @Test
    fun everyLabelExistsInEveryLanguage() {
        for (lang in Lang.entries) {
            for (key in LogText.Key.entries) {
                assertTrue(LogText.get(key, lang, "3").isNotBlank(), "$key in ${lang.code}")
            }
        }
    }

    @Test
    fun aLanguageWithoutLabelsFallsBackToEnglish() {
        assertEquals(LogText.get(LogText.Key.BACK, Lang.EN), LogText.get(LogText.Key.BACK, Lang.TA))
        assertNotEquals(LogText.get(LogText.Key.BACK, Lang.EN), LogText.get(LogText.Key.BACK, Lang.HI))
    }

    @Test
    fun theCountFillsThePlaceholder() {
        for (lang in listOf(Lang.EN, Lang.HI)) {
            val text = LogText.get(LogText.Key.WAITING_TO_SEND, lang, "3")
            assertTrue("3" in text && "{0}" !in text, text)
        }
    }
}
