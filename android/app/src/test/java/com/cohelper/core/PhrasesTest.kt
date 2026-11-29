package com.cohelper.core

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.i18n.PhraseTable
import com.cohelper.core.i18n.TablePhrases
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.YesNo
import com.cohelper.voice.lang.YesNoParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhrasesTest {

    @Test
    fun everyLanguageCoversEveryKey() {
        val placeholder = Regex("\\{\\d+\\}")
        assertEquals(Lang.entries.toSet(), PhraseTable.ALL.keys)
        for (lang in Lang.entries) {
            val table = PhraseTable.ALL.getValue(lang)
            assertEquals(PhraseKey.entries.toSet(), table.keys, "$lang table")
            table.forEach { (key, text) ->
                assertTrue(text.isNotBlank(), "$lang $key is blank")
                assertFalse(text.contains(Char(0x2014)), "$lang $key has an em dash")
                val expected = placeholder.findAll(PhraseTable.EN.getValue(key)).map { it.value }.sorted().toList()
                val actual = placeholder.findAll(text).map { it.value }.sorted().toList()
                assertEquals(expected, actual, "$lang $key placeholders")
            }
        }
    }

    @Test
    fun missingLanguageFallsBackToEnglish() {
        val p = TablePhrases(mapOf(Lang.EN to mapOf(PhraseKey.CONFIRM_GENERIC to "Shall I press '{0}'?")))
        assertEquals("Shall I press 'Book'?", p.get(PhraseKey.CONFIRM_GENERIC, Lang.TA, "Book"))
    }

    @Test
    fun placeholdersAreFilledInOrder() {
        val p = TablePhrases(mapOf(Lang.EN to mapOf(PhraseKey.RIDE_SUMMARY to "{0} for {1}, {2} away")))
        assertEquals("Auto for ₹120, 3 min away", p.get(PhraseKey.RIDE_SUMMARY, Lang.EN, "Auto", "₹120", "3 min"))
    }

    @Test
    fun confirmationLabelsAreRecognizedWhenReadOut() {
        val labels = mapOf(
            PhraseKey.YES_LABEL to YesNo.YES,
            PhraseKey.NO_LABEL to YesNo.NO,
            PhraseKey.STOP_LABEL to YesNo.STOP,
            PhraseKey.MISHEARD_LABEL to YesNo.MISHEARD,
        )
        for (lang in Lang.entries) {
            labels.forEach { (key, answer) ->
                val label = DefaultPhrases.get(key, lang)
                assertEquals(answer, YesNoParser.parse(label, lang), "$lang $key")
            }
        }
    }

    @Test
    fun pendingLogCountFillsThePlaceholder() {
        for (lang in Lang.entries) {
            val text = DefaultPhrases.get(PhraseKey.LOG_PENDING, lang, "3")
            assertTrue("3" in text && "{0}" !in text, "$lang: $text")
        }
    }
}
