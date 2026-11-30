package com.cohelper.fakes

import com.cohelper.core.model.Lang
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.YesNo

/**
 * Answers each question with the next queued [answers] entry, and TIMEOUT once they run out.
 * Every question is recorded in [prompts] with its language; [promptTexts] is the text alone.
 */
class FakeConfirmationUi(val answers: ArrayDeque<YesNo> = ArrayDeque()) : ConfirmationUi {
    data class Prompt(val text: String, val lang: Lang)

    val prompts = mutableListOf<Prompt>()
    val promptTexts: List<String> get() = prompts.map { it.text }

    override suspend fun askYesNo(prompt: String, lang: Lang): YesNo {
        prompts += Prompt(prompt, lang)
        return answers.removeFirstOrNull() ?: YesNo.TIMEOUT
    }
}
