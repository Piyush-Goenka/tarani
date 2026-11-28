package com.cohelper.rules

import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.log.EventFactory
import com.cohelper.core.model.Category.RIDE_REQUEST
import com.cohelper.core.model.Lang
import com.cohelper.core.model.Risk
import com.cohelper.core.ports.BackendError
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.PhraseKey.SECOND_CONFIRM
import com.cohelper.core.ports.YesNo
import com.cohelper.core.ports.YesNo.MISHEARD
import com.cohelper.core.ports.YesNo.NO
import com.cohelper.core.ports.YesNo.STOP
import com.cohelper.core.ports.YesNo.TIMEOUT
import com.cohelper.core.ports.YesNo.YES
import com.cohelper.fakes.FakeClock
import com.cohelper.fakes.FakeConfirmationUi
import com.cohelper.fakes.FakeIdSource
import com.cohelper.fakes.RecordingEventLog
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConsentGateTest {

    private val log = RecordingEventLog()
    private val summary = "Uber Go ₹240, 3 मिनट में। बुक कर दूँ?"

    private fun gate(ui: ConfirmationUi) = ConsentGate(ui, log, EventFactory(FakeClock(), FakeIdSource()), DefaultPhrases)

    private fun answers(vararg answers: YesNo) = FakeConfirmationUi(ArrayDeque(answers.toList()))

    @Test
    fun twoYesesGrant() = runTest {
        val ui = answers(YES, YES)
        assertTrue(gate(ui).obtain(task(), RIDE_REQUEST, summary, 240))
        assertEquals(listOf("confirmation_asked", "confirmation_given"), log.kinds())
        val asked = log.events.first()
        assertEquals(
            buildJsonObject {
                put("category", "ride_request")
                put("summary", summary)
                put("amount_inr", 240)
            },
            asked.payload,
        )
        assertEquals(listOf(Risk.NONE, Risk.NONE), log.risks())
        assertEquals("task-1", asked.task_id)
        assertEquals(listOf(Lang.HI, Lang.HI), ui.prompts.map { it.lang })
    }

    @Test
    fun secondNoDenies() = runTest {
        assertFalse(gate(answers(YES, NO)).obtain(task(), RIDE_REQUEST, summary, 240))
        assertEquals(listOf("confirmation_asked", "confirmation_denied"), log.kinds())
        assertEquals("no", log.events.last().payload["answer"]?.jsonPrimitive?.content)
    }

    @Test
    fun secondPromptIsSecondConfirmPhrase() = runTest {
        val ui = answers(YES, YES)
        gate(ui).obtain(task(lang = Lang.HI), RIDE_REQUEST, summary, 240)
        assertEquals(summary, ui.promptTexts[0])
        assertEquals(DefaultPhrases.get(SECOND_CONFIRM, Lang.HI), ui.promptTexts[1])
    }

    @Test
    fun anythingButYesDeniesWithoutASecondQuestion() = runTest {
        for (first in listOf(NO, MISHEARD, STOP, TIMEOUT)) {
            log.events.clear()
            val ui = answers(first, YES)
            assertFalse(gate(ui).obtain(task(), RIDE_REQUEST, summary, 240), "$first")
            assertEquals(1, ui.prompts.size, "$first")
            assertEquals(listOf("confirmation_asked", "confirmation_denied"), log.kinds(), "$first")
            assertEquals(first.name.lowercase(), log.events.last().payload["answer"]?.jsonPrimitive?.content)
        }
    }

    @Test
    fun aFailedQuestionIsLoggedAsDeniedAndRethrown() = runTest {
        val broken = object : ConfirmationUi {
            override suspend fun askYesNo(prompt: String, lang: Lang): YesNo = throw BackendError(BackendError.NETWORK, "down")
        }
        assertFailsWith<BackendError> { gate(broken).obtain(task(), RIDE_REQUEST, summary, null) }
        assertEquals(listOf("confirmation_asked", "confirmation_denied"), log.kinds())
        assertEquals("error", log.events.last().payload["answer"]?.jsonPrimitive?.content)
    }
}
