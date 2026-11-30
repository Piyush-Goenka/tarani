package com.cohelper.fakes

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.SpeechOutput
import kotlinx.coroutines.delay

/** Records everything spoken: [spoken] keeps the language, [spokenTexts] is the text alone. */
class FakeSpeechOutput : SpeechOutput {
    data class Spoken(val text: String, val lang: Lang)

    val spoken = mutableListOf<Spoken>()
    val spokenTexts: List<String> get() = spoken.map { it.text }
    var stopCalls = 0

    /** Virtual-time duration of each sentence, to test stopping mid-speech. */
    var speakDelayMs = 0L

    override suspend fun speak(text: String, lang: Lang) {
        spoken += Spoken(text, lang)
        if (speakDelayMs > 0) delay(speakDelayMs)
    }

    override fun stop() {
        stopCalls++
    }
}
