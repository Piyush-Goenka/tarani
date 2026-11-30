package com.cohelper.testing

import org.junit.Rule
import org.junit.rules.TemporaryFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FixturesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun preferRealFallsBackToSynthetic() {
        val screens = tmp.newFolder("screens")
        assertEquals("synthetic/uber-ride-select", Fixtures.preferredPath("uber-ride-select", screens), "no real/ folder")
        val real = screens.resolve("real").apply { mkdirs() }
        assertEquals("synthetic/uber-ride-select", Fixtures.preferredPath("uber-ride-select", screens), "empty real/ folder")
        real.resolve("uber-ride-select.xml").writeText("<hierarchy/>")
        assertEquals("real/uber-ride-select", Fixtures.preferredPath("uber-ride-select", screens))
        assertEquals("synthetic/upi-pin", Fixtures.preferredPath("upi-pin", screens), "only the captured screen is real")
    }

    @Test
    fun preferRealLoadsSyntheticScreensTheTeamHasNotCaptured() {
        val real = Fixtures.names("real").toSet()
        for (name in Fixtures.names("synthetic")) {
            val expected = if (name in real) Fixtures.snapshot("real/$name") else Fixtures.snapshot("synthetic/$name")
            assertEquals(expected, Fixtures.preferReal(name), name)
        }
    }

    @Test
    fun snapshotReadsPackageAndScreenSizeFromTheDump() {
        val pin = Fixtures.snapshot("synthetic/upi-pin.xml")
        assertEquals("com.phonepe.app", pin.pkg)
        assertEquals(1080, pin.width)
        assertEquals(2400, pin.height)
        assertEquals(Fixtures.CAPTURED_AT, pin.captured_at)
        assertEquals(Fixtures.xml("synthetic/upi-pin"), Fixtures.xml("synthetic/upi-pin.xml"))
    }

    @Test
    fun missingFixtureNamesThePath() {
        val e = assertFailsWith<IllegalArgumentException> { Fixtures.xml("synthetic/no-such-screen") }
        assertTrue(e.message!!.contains("no-such-screen"), e.message)
    }
}
