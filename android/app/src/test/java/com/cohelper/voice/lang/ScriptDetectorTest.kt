package com.cohelper.voice.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class ScriptDetectorTest {

    @Test
    fun oneSentencePerScript() {
        val samples = linkedMapOf(
            "मुझे दवाई चाहिए" to Script.DEVANAGARI,
            "আমার ওষুধ লাগবে" to Script.BENGALI,
            "ਮੈਨੂੰ ਦਵਾਈ ਚਾਹੀਦੀ ਹੈ" to Script.GURMUKHI,
            "મને દવા જોઈએ છે" to Script.GUJARATI,
            "ମୋତେ ଔଷଧ ଦରକାର" to Script.ORIYA,
            "எனக்கு மருந்து வேண்டும்" to Script.TAMIL,
            "నాకు మందు కావాలి" to Script.TELUGU,
            "ನನಗೆ ಔಷಧಿ ಬೇಕು" to Script.KANNADA,
            "എനിക്ക് മരുന്ന് വേണം" to Script.MALAYALAM,
            "Please book an auto to the temple" to Script.LATIN,
        )
        for ((text, script) in samples) {
            assertEquals(script, ScriptDetector.dominant(text), text)
        }
        assertEquals(Script.entries.toSet() - Script.OTHER, samples.values.toSet())
        assertEquals(Script.OTHER, ScriptDetector.dominant("123 !!"))
    }

    @Test
    fun noLettersIsOther() {
        assertEquals(Script.OTHER, ScriptDetector.dominant(""))
        assertEquals(Script.OTHER, ScriptDetector.dominant("   "))
        // A danda, Devanagari digits and a rupee sign are not letters.
        assertEquals(Script.OTHER, ScriptDetector.dominant("।। १२३ ₹500"))
    }

    @Test
    fun mixedTextGoesToTheScriptWithMostLetters() {
        // Vowel signs count with their letters, so code-mixed Hindi stays Devanagari.
        assertEquals(Script.DEVANAGARI, ScriptDetector.dominant("मुझे Uber से auto चाहिए"))
        assertEquals(Script.LATIN, ScriptDetector.dominant("Please book an Uber to मंदिर"))
    }

    @Test
    fun lettersOfAnUnsupportedScriptCountAsOther() {
        assertEquals(Script.OTHER, ScriptDetector.dominant("مجھے دوا چاہیے Uber"))
    }
}
