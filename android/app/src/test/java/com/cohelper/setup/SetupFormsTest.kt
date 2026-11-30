package com.cohelper.setup

import com.cohelper.core.model.Lang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SetupFormsTest {

    @Test
    fun stepsFollowTheCardsOrder() {
        assertEquals(
            listOf("ROLE", "WELCOME", "PAIR", "PERMISSIONS", "PLACES", "REMINDERS", "SAFETY", "DONE"),
            SetupStep.entries.map { it.name },
        )
        assertNull(SetupStep.ROLE.previous())
        assertNull(SetupStep.DONE.next())
        assertEquals(SetupStep.PERMISSIONS, SetupStep.PAIR.next())
        assertEquals(SetupStep.WELCOME, SetupStep.PAIR.previous())
    }

    @Test
    fun setupResumesFromSavedStepAndSupportsOlderSettings() {
        assertEquals(SetupStep.PERMISSIONS, SetupStep.resume("PERMISSIONS"))
        assertEquals(SetupStep.ROLE, SetupStep.resume("ROLE"))
        assertEquals(SetupStep.WELCOME, SetupStep.resume(null))
        assertEquals(SetupStep.WELCOME, SetupStep.resume("UNKNOWN"))
    }

    @Test
    fun everyLanguageHasItsOwnScriptAndAnEnglishName() {
        assertEquals(11, Lang.entries.size)
        for (lang in Lang.entries) {
            assertTrue(LanguageNames.native(lang).isNotBlank(), "$lang")
            assertTrue(LanguageNames.english(lang).isNotBlank(), "$lang")
        }
        assertEquals(Lang.entries.size, Lang.entries.map { LanguageNames.native(it) }.toSet().size)
        assertEquals("हिन्दी", LanguageNames.native(Lang.HI))
        assertEquals("தமிழ்", LanguageNames.native(Lang.TA))
        assertEquals("English", LanguageNames.native(Lang.EN))
        assertEquals("Odia", LanguageNames.english(Lang.OR))
    }

    @Test
    fun reminderTimesNormalizeSortAndDropRepeats() {
        assertEquals(listOf("08:00", "20:30"), ReminderTimes.parse("8:00, 20.30").getOrThrow())
        assertEquals(listOf("08:00", "20:30"), ReminderTimes.parse("20:30 08:00 8:00").getOrThrow())
        assertEquals(listOf("00:05", "23:59"), ReminderTimes.parse("23:59;0:05").getOrThrow())
    }

    @Test
    fun reminderTimesRejectBadInput() {
        for (bad in listOf("", "   ", "8", "25:00", "08:60", "8 am", "08:00, later")) {
            assertTrue(ReminderTimes.parse(bad).isFailure, "'$bad' should fail")
        }
        val tooMany = ReminderTimes.parse("06:00, 09:00, 12:00, 15:00, 18:00")
        assertTrue(tooMany.isFailure)
        assertTrue(tooMany.exceptionOrNull()!!.message!!.contains("4"))
    }

    @Test
    fun spendingCapParsesRupeeInput() {
        assertEquals(1500, SpendingCap.parse("1500"))
        assertEquals(2000, SpendingCap.parse(" ₹ 2,000 "))
        assertEquals(100_000, SpendingCap.parse("1,00,000"))
        assertNull(SpendingCap.parse("0"))
        assertNull(SpendingCap.parse("-500"))
        assertNull(SpendingCap.parse("100001"))
        assertNull(SpendingCap.parse("fifteen hundred"))
        assertNull(SpendingCap.parse(""))
    }

    @Test
    fun rupeesUseIndianGrouping() {
        assertEquals("₹999", SpendingCap.format(999))
        assertEquals("₹1,500", SpendingCap.format(1500))
        assertEquals("₹1,24,000", SpendingCap.format(124_000))
        assertEquals("₹1,00,000", SpendingCap.format(100_000))
    }
}
