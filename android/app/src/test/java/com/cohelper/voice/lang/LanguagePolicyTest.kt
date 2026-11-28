package com.cohelper.voice.lang

import com.cohelper.core.model.Lang
import kotlin.test.Test
import kotlin.test.assertEquals

/** plan > Global Constraints > Language, and Review Focus 1: a short reply never flips the locked language. */
class LanguagePolicyTest {

    @Test fun lockedLanguageWinsOverConfidentDetection() = assertEquals(Lang.HI, LanguagePolicy.decide(Lang.EN, 0.97f, "ok", locked = Lang.HI, home = Lang.HI))

    @Test fun confidentDetectionUsedWhenUnlocked() = assertEquals(Lang.TA, LanguagePolicy.decide(Lang.TA, 0.9f, "எனக்கு ஆட்டோ வேண்டும்", null, Lang.HI))

    @Test fun lowConfidenceFallsBackToScript() = assertEquals(Lang.TA, LanguagePolicy.decide(Lang.EN, 0.4f, "மருந்து வேண்டும்", null, Lang.HI))

    @Test fun sameScriptTieGoesToHome() {
        assertEquals(Lang.HI, LanguagePolicy.decide(Lang.MR, 0.7f, "मला औषध हवे", null, Lang.HI))
        assertEquals(Lang.MR, LanguagePolicy.decide(Lang.MR, 0.9f, "मला औषध हवे", null, Lang.HI))
    }

    @Test fun latinHinglishGoesHindi() = assertEquals(Lang.HI, LanguagePolicy.decide(null, 0f, "mujhe auto chahiye", null, Lang.TA))

    @Test fun latinEnglishGoesEnglish() = assertEquals(Lang.EN, LanguagePolicy.decide(null, 0f, "book a cab to the temple", null, Lang.HI))

    @Test fun noLettersFallBackHome() = assertEquals(Lang.BN, LanguagePolicy.decide(null, 0f, "12345", null, Lang.BN))

    // Beyond the card.

    @Test
    fun lockedLanguageHoldsForEveryShortReply() {
        val replies = listOf("ok" to Lang.EN, "haan" to Lang.HI, "হ্যাঁ" to Lang.BN, "yes" to null, "ஆமா" to Lang.TA)
        for ((text, detected) in replies) {
            assertEquals(Lang.TA, LanguagePolicy.decide(detected, 0.99f, text, locked = Lang.TA, home = Lang.HI), text)
            assertEquals(Lang.MR, LanguagePolicy.decide(detected, 0.99f, text, locked = Lang.MR, home = Lang.HI), text)
        }
    }

    @Test
    fun confidenceThresholdsAreInclusive() {
        assertEquals(Lang.TA, LanguagePolicy.decide(Lang.TA, LanguagePolicy.MIN_CONFIDENCE, "ok", null, Lang.HI))
        // Just below the threshold the script decides: "ok" is Latin and not Hinglish.
        assertEquals(Lang.EN, LanguagePolicy.decide(Lang.TA, 0.59f, "ok", null, Lang.HI))
        assertEquals(Lang.MR, LanguagePolicy.decide(Lang.MR, LanguagePolicy.SAME_SCRIPT_OVERRIDE, "मला औषध हवे", null, Lang.HI))
    }

    @Test
    fun marathiHomeKeepsMarathiAgainstUnsureHindiDetection() {
        assertEquals(Lang.MR, LanguagePolicy.decide(Lang.HI, 0.7f, "मुझे दवाई चाहिए", null, Lang.MR))
        assertEquals(Lang.HI, LanguagePolicy.decide(Lang.HI, 0.95f, "मुझे दवाई चाहिए", null, Lang.MR))
    }

    @Test
    fun sameScriptRuleOnlyAppliesToHindiAndMarathi() {
        // A Tamil home does not pull a fairly sure Marathi detection back home.
        assertEquals(Lang.MR, LanguagePolicy.decide(Lang.MR, 0.7f, "मला औषध हवे", null, Lang.TA))
        assertEquals(Lang.BN, LanguagePolicy.decide(Lang.BN, 0.7f, "আমার ওষুধ লাগবে", null, Lang.HI))
    }

    @Test
    fun devanagariWithoutConfidentDetectionFollowsHome() {
        assertEquals(Lang.MR, LanguagePolicy.decide(null, 0f, "मला औषध हवे", null, Lang.MR))
        assertEquals(Lang.HI, LanguagePolicy.decide(null, 0f, "मुझे दवाई चाहिए", null, Lang.HI))
        assertEquals(Lang.HI, LanguagePolicy.decide(null, 0f, "मुझे दवाई चाहिए", null, Lang.TA))
    }

    @Test
    fun eachIndicScriptMapsToItsLanguage() {
        val samples = mapOf(
            "আমার ওষুধ লাগবে" to Lang.BN,
            "ਮੈਨੂੰ ਦਵਾਈ ਚਾਹੀਦੀ ਹੈ" to Lang.PA,
            "મને દવા જોઈએ છે" to Lang.GU,
            "ମୋତେ ଔଷଧ ଦରକାର" to Lang.OR,
            "எனக்கு மருந்து வேண்டும்" to Lang.TA,
            "నాకు మందు కావాలి" to Lang.TE,
            "ನನಗೆ ಔಷಧಿ ಬೇಕು" to Lang.KN,
            "എനിക്ക് മരുന്ന് വേണം" to Lang.ML,
        )
        for ((text, lang) in samples) {
            assertEquals(lang, LanguagePolicy.decide(null, 0f, text, null, Lang.HI), text)
        }
    }

    @Test
    fun hinglishNeedsOneStrongOrTwoDifferentWeakWords() {
        assertEquals(Lang.HI, LanguagePolicy.decide(null, 0f, "ghar se mandir ka rasta", null, Lang.EN))
        assertEquals(Lang.HI, LanguagePolicy.decide(null, 0f, "Dawai kab leni hai?", null, Lang.EN))
        // "do" twice is still one weak word, so plain English stays English.
        assertEquals(Lang.EN, LanguagePolicy.decide(null, 0f, "What do I do now?", null, Lang.HI))
    }

    @Test
    fun hinglishWordsMatchWholeWordsOnly() {
        // "ki" hides in "kids", "khaki" and "kite"; "hai" in "chair"; "ko" in "kolkata".
        assertEquals(Lang.EN, LanguagePolicy.decide(null, 0f, "Kids left a khaki kite on the chair in Kolkata", null, Lang.HI))
    }

    @Test
    fun unsupportedScriptFallsBackHome() {
        assertEquals(Lang.GU, LanguagePolicy.decide(null, 0f, "مجھے دوا چاہیے", null, Lang.GU))
    }
}
