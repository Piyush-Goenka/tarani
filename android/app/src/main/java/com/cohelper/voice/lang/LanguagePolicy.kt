package com.cohelper.voice.lang

import com.cohelper.core.model.Lang

/**
 * Which language to reply in (plan > Global Constraints > Language). The rules, in order:
 *
 * 1. A [locked] language always wins. The conversation locks the language after the first full
 *    request, so a short reply such as "ok" or "haan" can never flip it (Review Focus 1).
 * 2. A [detected] language with a confidence of at least [MIN_CONFIDENCE] is used, except that Hindi
 *    and Marathi share a script: when one is detected, the other is [home], and the confidence is
 *    below [SAME_SCRIPT_OVERRIDE], [home] wins the tie.
 * 3. Otherwise the script decides: Devanagari is [home] when that is Hindi or Marathi, and Hindi
 *    otherwise; every other Indic script has exactly one reply language.
 * 4. Latin text is Hindi when it holds one strong Hinglish word or two different weak ones, and
 *    English otherwise. Words match whole, never inside other words.
 * 5. Anything else (no letters, or an unsupported script) gets [home].
 */
object LanguagePolicy {
    const val MIN_CONFIDENCE = 0.6f
    const val SAME_SCRIPT_OVERRIDE = 0.85f

    fun decide(detected: Lang?, confidence: Float, text: String, locked: Lang?, home: Lang): Lang {
        if (locked != null) return locked
        if (detected != null && confidence >= MIN_CONFIDENCE) {
            val sameScriptTie = detected != home && detected in DEVANAGARI_LANGS && home in DEVANAGARI_LANGS
            return if (sameScriptTie && confidence < SAME_SCRIPT_OVERRIDE) home else detected
        }
        return when (ScriptDetector.dominant(text)) {
            Script.DEVANAGARI -> if (home in DEVANAGARI_LANGS) home else Lang.HI
            Script.BENGALI -> Lang.BN
            Script.GURMUKHI -> Lang.PA
            Script.GUJARATI -> Lang.GU
            Script.ORIYA -> Lang.OR
            Script.TAMIL -> Lang.TA
            Script.TELUGU -> Lang.TE
            Script.KANNADA -> Lang.KN
            Script.MALAYALAM -> Lang.ML
            Script.LATIN -> if (isHinglish(text)) Lang.HI else Lang.EN
            Script.OTHER -> home
        }
    }

    /** Hindi written in Latin letters: one strong word, or two different weak ones ("do do" is one). */
    private fun isHinglish(text: String): Boolean {
        val words = Words.of(text).toSet()
        return words.any { it in STRONG_HINGLISH } || words.count { it in WEAK_HINGLISH } >= 2
    }

    /** The reply languages written in Devanagari. */
    private val DEVANAGARI_LANGS = setOf(Lang.HI, Lang.MR)

    private val STRONG_HINGLISH = setOf(
        "hai", "hain", "kya", "karo", "mujhe", "chahiye", "nahi", "nahin", "kijiye", "bula", "bulao", "mangwa",
        "dikhao", "dawai",
    )

    private val WEAK_HINGLISH = setOf("ka", "ki", "ke", "se", "ko", "do", "aur", "ji")
}
