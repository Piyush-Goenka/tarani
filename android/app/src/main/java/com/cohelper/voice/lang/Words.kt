package com.cohelper.voice.lang

import java.text.Normalizer

/**
 * Splits transcribed or typed text into lower-case words, the same way for the text and for every
 * word list, so matching is by whole words only ("na" never matches inside "naam").
 *
 * The text is put in NFC, so a letter typed as one code point or as a base letter plus nukta
 * compares equal, and lower-cased. Letters, digits and combining marks (the vowel signs, virama and
 * nukta of Indic scripts) make up words. Format characters such as the zero-width joiner are
 * dropped, and every other character (spaces, punctuation such as the danda "।", symbols) separates
 * words.
 */
internal object Words {

    fun of(text: String): List<String> {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase()
        val words = mutableListOf<String>()
        val word = StringBuilder()
        var i = 0
        while (i < normalized.length) {
            val cp = normalized.codePointAt(i)
            i += Character.charCount(cp)
            when {
                Character.getType(cp) == FORMAT -> Unit
                Character.isLetterOrDigit(cp) || isMark(cp) -> word.appendCodePoint(cp)
                word.isNotEmpty() -> {
                    words += word.toString()
                    word.setLength(0)
                }
            }
        }
        if (word.isNotEmpty()) words += word.toString()
        return words
    }

    /** A combining mark: an Indic vowel sign, virama, nukta, anusvara or chandrabindu, for example. */
    fun isMark(cp: Int): Boolean = Character.getType(cp) in MARK_TYPES

    private val FORMAT = Character.FORMAT.toInt()
    private val MARK_TYPES = setOf(
        Character.NON_SPACING_MARK.toInt(),
        Character.COMBINING_SPACING_MARK.toInt(),
        Character.ENCLOSING_MARK.toInt(),
    )
}
