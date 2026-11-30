package com.cohelper.voice

import com.cohelper.AppGraph
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.SpeechOutput
import com.cohelper.core.ports.YesNo
import com.cohelper.voice.lang.LanguagePolicy
import com.cohelper.voice.lang.YesNoParser
import com.cohelper.voice.output.AndroidTtsOutput
import com.cohelper.voice.output.CloudSpeechOutput
import com.cohelper.voice.output.MediaPlayerAudioPlayer

/**
 * Speech output, the language policy and the yes/no parser (CH-14).
 *
 * - [speechOutput] speaks with the cloud voice (/tts at speed 0.85) through [graph]'s backend, and with
 *   the phone's own voice when the backend fails or is not configured yet.
 * - [languageDecider] picks the reply language with [LanguagePolicy].
 * - [yesNoParser] reads an answer with [YesNoParser].
 */
class VoiceOutputModule(private val graph: AppGraph) {

    /** The phone's own voice, the offline fallback. Its engine starts when the cloud voice is first built. */
    private val androidTts: AndroidTtsOutput by lazy { AndroidTtsOutput(graph.context) }

    private val cloudSpeech: CloudSpeechOutput by lazy {
        CloudSpeechOutput(graph.net.backend, MediaPlayerAudioPlayer(graph.context), androidTts)
    }

    val speechOutput: SpeechOutput by lazy { cloudSpeech }

    /** (heard, locked, home) to the reply language, through LanguagePolicy.decide. */
    val languageDecider: (Heard, Lang?, Lang) -> Lang = { heard, locked, home ->
        LanguagePolicy.decide(heard.language, heard.confidence, heard.text, locked, home)
    }

    val yesNoParser: (String, Lang) -> YesNo? = YesNoParser::parse

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Speak samples") { speakSamples() },
        DebugAction("Show offline voices") { androidTts.voiceReport() },
    )

    /** One sentence each in Hindi, Tamil and Bengali, first with the cloud voice, then with the phone's voice. */
    private suspend fun speakSamples(): String = buildString {
        appendLine("Cloud voice (/tts at speed ${CloudSpeechOutput.DEFAULT_SPEED}):")
        for ((lang, sentence) in SAMPLES) {
            cloudSpeech.speak(sentence, lang)
            val how = cloudSpeech.lastFallbackReason?.let { "the phone's voice spoke instead ($it)" } ?: "cloud voice"
            appendLine("${lang.code}: $how")
        }
        appendLine()
        appendLine("Phone's voice (Android text-to-speech at rate ${AndroidTtsOutput.DEFAULT_RATE}):")
        for ((lang, sentence) in SAMPLES) {
            androidTts.speak(sentence, lang)
            appendLine("${lang.code}: ${androidTts.lastVoice ?: "silent, the engine did not start"}")
        }
    }.trim()

    private companion object {
        /** "Hello! Your auto will come in ten minutes." */
        val SAMPLES: List<Pair<Lang, String>> = listOf(
            Lang.HI to "नमस्ते! आपका ऑटो दस मिनट में आएगा।",
            Lang.TA to "வணக்கம்! உங்கள் ஆட்டோ பத்து நிமிடத்தில் வரும்.",
            Lang.BN to "নমস্কার! আপনার অটো দশ মিনিটে আসবে।",
        )
    }
}
