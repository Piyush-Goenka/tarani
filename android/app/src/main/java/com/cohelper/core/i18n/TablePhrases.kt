package com.cohelper.core.i18n

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases

/**
 * [Phrases] backed by a table. A phrase missing in [lang] falls back to English; a phrase missing in
 * English too returns the key's name, so the gap is visible instead of silent.
 * Placeholders {0}, {1}, ... are filled in one pass, so an argument that itself contains "{1}" is kept as is.
 */
class TablePhrases(private val table: Map<Lang, Map<PhraseKey, String>>) : Phrases {

    override fun get(key: PhraseKey, lang: Lang, vararg args: String): String {
        val template = table[lang]?.get(key) ?: table[Lang.EN]?.get(key) ?: key.name
        if (args.isEmpty()) return template
        return PLACEHOLDER.replace(template) { m -> args.getOrNull(m.groupValues[1].toInt()) ?: m.value }
    }

    private companion object {
        val PLACEHOLDER = Regex("\\{(\\d+)\\}")
    }
}

/** The app's phrases: [PhraseTable.ALL]. */
object DefaultPhrases : Phrases by TablePhrases(PhraseTable.ALL)
