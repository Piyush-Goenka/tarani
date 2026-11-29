package com.cohelper.ui

import com.cohelper.core.ports.Role
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StartRouteTest {

    @Test
    fun reopensAnInterruptedParentSetup() {
        assertEquals(Routes.SETUP, startRouteFor(Role.PARENT, LaunchRequest.NONE, parentSetupInProgress = true))
        assertEquals(Routes.HOME, startRouteFor(Role.PARENT, LaunchRequest.NONE, parentSetupInProgress = false))
    }

    @Test
    fun roleDecidesTheStartRoute() {
        assertEquals(Routes.SETUP, startRouteFor(Role.UNSET, LaunchRequest.NONE))
        assertEquals(Routes.HOME, startRouteFor(Role.PARENT, LaunchRequest.NONE))
        assertEquals(Routes.FAMILY, startRouteFor(Role.FAMILY, LaunchRequest.NONE))
    }

    @Test
    fun joinLinkOpensFamilyMode() {
        val launch = LaunchRequest.parse(routeExtra = null, data = "cohelper://join?code=K7M4QX")
        assertEquals("cohelper://join?code=K7M4QX", launch.joinLink)
        assertEquals(Routes.FAMILY, startRouteFor(Role.UNSET, launch))
    }

    @Test
    fun notificationRouteWins() =
        assertEquals(Routes.FAMILY, startRouteFor(Role.UNSET, LaunchRequest.parse(routeExtra = Routes.FAMILY, data = null)))

    @Test
    fun debugCannotBeOpenedFromOutside() {
        val launch = LaunchRequest.parse(routeExtra = Routes.DEBUG, data = null)
        assertNull(launch.route)
        assertEquals(Routes.HOME, startRouteFor(Role.PARENT, launch))
    }

    @Test
    fun otherLinksAreNotJoinLinks() {
        assertNull(LaunchRequest.parse(null, "https://example.com/join?code=K7M4QX").joinLink)
        assertNull(LaunchRequest.parse(null, "cohelper://joinx?code=K7M4QX").joinLink)
        assertNull(LaunchRequest.parse(null, "not a link").joinLink)
    }
}
