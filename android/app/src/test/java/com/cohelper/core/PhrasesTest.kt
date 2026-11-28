package com.cohelper.core

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.i18n.PhraseTable
import com.cohelper.core.i18n.TablePhrases
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.PhraseKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhrasesTest {

    @Test
    fun hindiAndEnglishCoverEveryKey() = PhraseKey.entries.forEach {
        assertTrue(DefaultPhrases.get(it, Lang.HI).isNotBlank()); assertTrue(DefaultPhrases.get(it, Lang.EN).isNotBlank())
    }

    @Test
    fun hindiAndEnglishTablesHaveEveryKeyThemselves() {
        // get() falls back to English, so check the tables directly: Hindi must not silently borrow English.
        for (lang in listOf(Lang.HI, Lang.EN)) {
            val table = PhraseTable.ALL.getValue(lang)
            assertEquals(PhraseKey.entries.toSet(), table.keys, "$lang table")
            table.forEach { (key, text) -> assertTrue(text.isNotBlank(), "$lang $key is blank") }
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
    fun hindiPlaceholdersMatchEnglish() {
        val placeholder = Regex("\\{\\d+\\}")
        PhraseKey.entries.forEach { key ->
            val en = placeholder.findAll(PhraseTable.ALL.getValue(Lang.EN).getValue(key)).map { it.value }.toSet()
            val hi = placeholder.findAll(PhraseTable.ALL.getValue(Lang.HI).getValue(key)).map { it.value }.toSet()
            assertEquals(en, hi, "placeholders of $key")
        }
    }

    @Test
    fun noEmDashInAnyPhrase() = PhraseTable.ALL.values.flatMap { it.values }.forEach { assertFalse(it.contains(Char(0x2014))) }
}
