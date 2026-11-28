package com.cohelper.voice.lang

/** The scripts of the reply languages (LATIN covers English and Hinglish). OTHER is everything else. */
enum class Script { DEVANAGARI, BENGALI, GURMUKHI, GUJARATI, ORIYA, TAMIL, TELUGU, KANNADA, MALAYALAM, LATIN, OTHER }

/**
 * The script most of a text is written in, found by counting letters per Unicode block.
 *
 * - A letter of an Indic block counts together with its vowel signs and other combining marks, so
 *   code-mixed Hindi such as "मुझे Uber से auto चाहिए" stays Devanagari.
 * - A Latin letter counts as LATIN, and a letter of any other script (Urdu, for example) as OTHER.
 * - Digits, punctuation (the danda "।" too), symbols and spaces never count.
 *
 * OTHER means no letters at all, or more letters of another script than of any script above.
 * A tie goes to the script listed first, so an Indic script wins a tie with Latin.
 */
object ScriptDetector {

    fun dominant(text: String): Script {
        val counts = IntArray(SCRIPTS.size)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            val counted = when (val block = blockOf(cp)) {
                null -> if (Character.isLetter(cp)) Script.OTHER else null
                Script.LATIN -> if (Character.isLetter(cp)) Script.LATIN else null
                else -> if (Character.isLetter(cp) || Words.isMark(cp)) block else null
            }
            if (counted != null) counts[counted.ordinal]++
        }
        val best = counts.indices.maxBy { counts[it] }
        return if (counts[best] == 0) Script.OTHER else SCRIPTS[best]
    }

    private val SCRIPTS = Script.entries

    private fun blockOf(cp: Int): Script? = when (cp) {
        in 0x0900..0x097F, in 0xA8E0..0xA8FF -> Script.DEVANAGARI // with Devanagari Extended
        in 0x0980..0x09FF -> Script.BENGALI
        in 0x0A00..0x0A7F -> Script.GURMUKHI
        in 0x0A80..0x0AFF -> Script.GUJARATI
        in 0x0B00..0x0B7F -> Script.ORIYA
        in 0x0B80..0x0BFF -> Script.TAMIL
        in 0x0C00..0x0C7F -> Script.TELUGU
        in 0x0C80..0x0CFF -> Script.KANNADA
        in 0x0D00..0x0D7F -> Script.MALAYALAM
        // Basic Latin to Latin Extended-B, and Latin Extended Additional; only letters count.
        in 0x0041..0x024F, in 0x1E00..0x1EFF -> Script.LATIN
        else -> null
    }
}
