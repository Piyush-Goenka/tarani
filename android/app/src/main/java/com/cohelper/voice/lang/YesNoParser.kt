package com.cohelper.voice.lang

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.YesNo

/**
 * Reads a spoken or typed answer to a yes/no question: YES, NO, STOP, MISHEARD, or null when unclear.
 *
 * - The text and every listed word go through [Words] (lower case, punctuation such as "।" dropped),
 *   and only whole words or whole phrases match, never part of a word: "na" does not match "naam".
 * - STOP is checked first, then MISHEARD, then yes and no: "nahi nahi ruko" stops, and
 *   "haan, galat suna" is misheard.
 * - When yes and no words both appear ("haan nahi"), the answer is unclear and the result is null.
 *   A longer listed phrase claims its words before a shorter one, so the negations listed under NO
 *   ("mat karo", "ji nahi", "not ok") read as no, not as both.
 * - A wrong yes is the costly mistake (it moves a ride or an order forward), so YES stays narrow while
 *   STOP and NO are generous: "band kar do" stops instead of matching the yes phrase "kar do".
 *
 * The lists cover every reply language in its own script, plus common Latin forms. The words from the
 * CH-14 card come first in each list and must stay; the words after them were added in CH-14 and
 * may be added to. [lang] matters for one word only: "हो" is yes in Marathi but a form of "to be" in
 * Hindi ("क्या हो रहा है", what is happening), so it counts as yes only when [lang] is Marathi.
 */
object YesNoParser {

    fun parse(text: String, lang: Lang): YesNo? {
        val words = Words.of(text)
        if (words.isEmpty()) return null
        if (STOP.any { it.occursIn(words) }) return YesNo.STOP
        if (MISHEARD.any { it.occursIn(words) }) return YesNo.MISHEARD

        val claimed = BooleanArray(words.size)
        var yes = false
        var no = false
        for (phrase in YES_AND_NO) {
            if (phrase.onlyIn != null && phrase.onlyIn != lang) continue
            var start = 0
            while (start + phrase.size <= words.size) {
                val end = start + phrase.size
                if (phrase.matchesAt(words, start) && (start until end).none { claimed[it] }) {
                    for (k in start until end) claimed[k] = true
                    if (phrase.answer == YesNo.YES) yes = true else no = true
                    start = end
                } else {
                    start++
                }
            }
        }
        return when {
            yes && no -> null
            yes -> YesNo.YES
            no -> YesNo.NO
            else -> null
        }
    }

    /** A listed word or phrase, split by [Words]. [onlyIn] limits it to one reply language. */
    private class Phrase(text: String, val answer: YesNo, val onlyIn: Lang? = null) {
        val words: List<String> = Words.of(text)
        val size: Int get() = words.size

        init {
            require(words.isNotEmpty()) { "\"$text\" has no letters" }
        }

        fun matchesAt(text: List<String>, start: Int): Boolean = words.indices.all { text[start + it] == words[it] }

        fun occursIn(text: List<String>): Boolean = (0..text.size - size).any { matchesAt(text, it) }
    }

    private fun phrases(answer: YesNo, vararg texts: String): List<Phrase> = texts.map { Phrase(it, answer) }

    private val STOP = phrases(
        YesNo.STOP,
        // From the card.
        "ruko", "rukiye", "roko", "stop", "band karo", "bas karo", "रुको", "रुकिए", "நிறுத்து", "থামো", "ఆపు",
        "थांबा", "થોભો", "ನಿಲ್ಲಿಸು", "നിർത്തൂ", "ਰੁਕੋ", "ରୁହ",
        // The Devanagari forms the server's /understand precheck also stops on (CH-32).
        "रोको", "बंद करो", "बस करो",
        // Added: forms that hold the yes phrase "kar do", then more ways to say stop or wait.
        "band kar do", "bas kar do", "बंद कर दो", "बस कर दो", "rok do", "रोक दो", "ruk", "रुक", "रुकिये", "wait",
        "स्टॉप", "நிறுத்துங்கள்", "থামুন", "ఆపండి", "ನಿಲ್ಲಿಸಿ", "ରୁହନ୍ତୁ",
    )

    private val MISHEARD = phrases(
        YesNo.MISHEARD,
        // From the card.
        "galat", "galat suna", "wrong", "गलत",
        // Added: the nukta spelling, and "wrong" in the other reply languages.
        "ग़लत", "misheard", "தப்பு", "தவறு", "தவறாகக் கேட்டது", "ভুল", "తప్పు", "తప్పుగా విన్నది", "चूक", "चुकीचे ऐकले",
        "ખોટું", "ತಪ್ಪು", "ತಪ್ಪಾಗಿ ಕೇಳಿದೆ", "തെറ്റ്", "തെറ്റായി കേട്ടു", "ਗਲਤ", "ਗ਼ਲਤ", "ଭୁଲ",
    )

    private val NO = phrases(
        YesNo.NO,
        // From the card.
        "nahi", "nahin", "na", "mat", "no", "nope", "नहीं", "ना", "இல்லை", "வேண்டாம்", "না", "లేదు", "వద్దు",
        "नाही", "नको", "ના", "ಇಲ್ಲ", "ಬೇಡ", "ഇല്ല", "വേണ്ട", "ਨਹੀਂ", "ନା",
        // Added: common spellings, "cancel", "later", and spoken forms of no in the other languages.
        "nhi", "नही", "मत", "cancel", "कैंसल", "कैंसिल", "don't", "dont", "do not", "not now", "later", "baad mein",
        "बाद में", "rehne do", "रहने दो", "இல்ல", "வேணாம்", "కాదు", "ಅಲ್ಲ", "അല്ല", "નહીં", "ਨਾ", "ନାହିଁ",
        // Added: negations that hold a yes word. Being longer, they claim that word first.
        "mat karo", "mat kar do", "na karo", "nahi karo", "ji nahi", "ji nahin", "nahi ji", "nahin ji", "जी नहीं",
        "नहीं जी", "bilkul nahi", "bilkul nahin", "sahi nahi", "sahi nahin", "not ok", "not okay", "cancel karo",
        "cancel kar do",
    )

    private val YES = phrases(
        YesNo.YES,
        // From the card ("हो" is added below, for Marathi only).
        "haan", "han", "ha", "haa", "ji", "theek hai", "thik hai", "kar do", "karo", "ok", "okay", "yes", "sahi",
        "bilkul", "हाँ", "हां", "जी", "ठीक है", "ஆமா", "ஆம்", "சரி", "হ্যাঁ", "ঠিক আছে", "అవును", "సరే", "होय",
        "હા", "ಹೌದು", "ಸರಿ", "അതെ", "ശരി", "ਹਾਂ", "ਜੀ", "ହଁ", "ହଉ",
        // Added: few on purpose, since a wrong yes is the costly mistake.
        "yeah", "yep", "ओके", "ஆமாம்", "ठीक आहे", "ਠੀਕ ਹੈ",
    ) + Phrase("हो", YesNo.YES, onlyIn = Lang.MR)

    /** Longest first, so a phrase claims its words before a shorter word inside it; NO before YES on a tie. */
    private val YES_AND_NO = (NO + YES).sortedByDescending { it.size }

    init {
        val listedTwice = (STOP + MISHEARD + NO + YES).groupBy { it.words }.filterValues { it.size > 1 }.keys
        check(listedTwice.isEmpty()) { "listed more than once: $listedTwice" }
    }
}
