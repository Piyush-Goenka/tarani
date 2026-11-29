package com.cohelper.conversation

import com.cohelper.core.model.Intent
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.TaskOutcome
import com.cohelper.fakes.FakeSettingsStore
import kotlin.test.Test
import kotlin.test.assertSame

class SwitchingTaskRouterTest {
    private val flow = RecordingExecutor(TaskOutcome.Done("", ""))
    private val agent = RecordingExecutor(TaskOutcome.Done("", ""))
    private val settings = FakeSettingsStore()
    private val defaultRouter = MapTaskRouter(mapOf(Intent.RIDE to flow, Intent.GROCERY to flow), agent)
    private val router = SwitchingTaskRouter(settings, defaultRouter, agent)

    @Test
    fun rideGoesToAgentWhenSettingOn() {
        assertSame(flow, router.executorFor(Intent.RIDE))
        settings.set(AppSettings(useAgentForRides = true))
        assertSame(agent, router.executorFor(Intent.RIDE))
    }

    @Test
    fun rideGoesToFlowWhenSettingOff() {
        settings.set(AppSettings(useAgentForRides = true))
        assertSame(agent, router.executorFor(Intent.RIDE))
        settings.set(AppSettings(useAgentForRides = false))
        assertSame(flow, router.executorFor(Intent.RIDE))
    }

    @Test
    fun otherIntentsUnaffected() {
        settings.set(AppSettings(useAgentForRides = true))
        for (intent in Intent.entries.filter { it != Intent.RIDE }) {
            assertSame(defaultRouter.executorFor(intent), router.executorFor(intent), intent.code)
        }
    }

    @Test
    fun missingAgentLeavesRideFlowAvailable() {
        settings.set(AppSettings(useAgentForRides = true))
        val router = SwitchingTaskRouter(settings, MapTaskRouter(mapOf(Intent.RIDE to flow), null), null)
        assertSame(flow, router.executorFor(Intent.RIDE))
    }
}
