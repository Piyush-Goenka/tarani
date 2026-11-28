package com.cohelper.voice

import com.cohelper.AppGraph
import com.cohelper.core.model.Lang
import com.cohelper.core.noop.NoopSpeechOutput
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.Heard
import com.cohelper.core.ports.SpeechOutput
import com.cohelper.core.ports.YesNo

/**
 * Speech output, the language policy and the yes/no parser (CH-14). Until then nothing is spoken,
 * the language is the locked one, else the detected one, else home, and no answer is understood.
 */
class VoiceOutputModule(private val graph: AppGraph) {
    val speechOutput: SpeechOutput by lazy { NoopSpeechOutput }

    /** (heard, locked, home) to the reply language; CH-14 adapts LanguagePolicy.decide. */
    val languageDecider: (Heard, Lang?, Lang) -> Lang = { heard, locked, home -> locked ?: heard.language ?: home }

    val yesNoParser: (String, Lang) -> YesNo? = { _, _ -> null }

    val debugActions: List<DebugAction> = emptyList()
}
