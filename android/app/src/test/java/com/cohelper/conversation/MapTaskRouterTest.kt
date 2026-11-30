package com.cohelper.conversation

import com.cohelper.core.model.Intent
import com.cohelper.core.ports.TaskOutcome
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class MapTaskRouterTest {

    private val uberFlow = RecordingExecutor(TaskOutcome.Done("", ""))
    private val agentLoop = RecordingExecutor(TaskOutcome.Done("", ""))

    @Test
    fun registeredIntentGetsItsExecutor() {
        val router = MapTaskRouter(mapOf(Intent.RIDE to uberFlow), agentLoop)
        assertSame(uberFlow, router.executorFor(Intent.RIDE))
    }

    @Test
    fun appTaskWithoutFlowGetsTheFallback() {
        val router = MapTaskRouter(emptyMap(), agentLoop)
        for (intent in listOf(Intent.RIDE, Intent.GROCERY, Intent.ROUTE, Intent.FORM)) {
            assertSame(agentLoop, router.executorFor(intent), "$intent")
        }
    }

    @Test
    fun smalltalkNeverGetsTheFallback() {
        val router = MapTaskRouter(emptyMap(), agentLoop)
        val never = listOf(Intent.SMALLTALK, Intent.SCAM_CHECK, Intent.REMINDER_ACK, Intent.STOP, Intent.UNKNOWN, Intent.REFUSE_PAYMENT)
        for (intent in never) {
            assertNull(router.executorFor(intent), "$intent")
        }
    }

    @Test
    fun noFlowAndNoFallbackMeansNoExecutor() {
        assertNull(MapTaskRouter(emptyMap(), null).executorFor(Intent.RIDE))
    }
}
