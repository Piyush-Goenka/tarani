package com.cohelper.setup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PermissionChecklistTest {

    private fun allOn() = PermissionStatus(
        mic = true, notifications = true, accessibility = true,
        exactAlarm = true, batteryUnrestricted = true, paired = true,
    )

    private fun allOff() = PermissionStatus(
        mic = false, notifications = false, accessibility = false,
        exactAlarm = false, batteryUnrestricted = false, paired = false,
    )

    // Review Focus 4: the accessibility service is off, and setup shows the fix.
    @Test
    fun checklistReportsAccessibilityOff() {
        val item = PermissionChecklist.evaluate(allOn().copy(accessibility = false)).first { it.key == ChecklistKey.ACCESSIBILITY }
        assertFalse(item.ok)
        assertEquals("android.settings.ACCESSIBILITY_SETTINGS", item.fixAction)
    }

    @Test
    fun allGreenWhenEverythingOn() = assertTrue(PermissionChecklist.evaluate(allOn()).all { it.ok })

    @Test
    fun alwaysSixItemsInOrder() =
        assertEquals(ChecklistKey.entries.toList(), PermissionChecklist.evaluate(allOn()).map { it.key })

    @Test
    fun everyRowCarriesTheCardsFixAction() {
        val items = PermissionChecklist.evaluate(allOff())
        assertTrue(items.none { it.ok })
        assertEquals(
            mapOf(
                ChecklistKey.MIC to "runtime:android.permission.RECORD_AUDIO",
                ChecklistKey.NOTIFICATIONS to "runtime:android.permission.POST_NOTIFICATIONS",
                ChecklistKey.ACCESSIBILITY to "android.settings.ACCESSIBILITY_SETTINGS",
                ChecklistKey.EXACT_ALARM to "android.settings.REQUEST_SCHEDULE_EXACT_ALARM",
                ChecklistKey.BATTERY to "android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
                ChecklistKey.PAIRED to "setup:pair",
            ),
            items.associate { it.key to it.fixAction },
        )
    }

    @Test
    fun eachFlagMovesOnlyItsOwnRow() {
        val oneOff = mapOf(
            ChecklistKey.MIC to allOn().copy(mic = false),
            ChecklistKey.NOTIFICATIONS to allOn().copy(notifications = false),
            ChecklistKey.ACCESSIBILITY to allOn().copy(accessibility = false),
            ChecklistKey.EXACT_ALARM to allOn().copy(exactAlarm = false),
            ChecklistKey.BATTERY to allOn().copy(batteryUnrestricted = false),
            ChecklistKey.PAIRED to allOn().copy(paired = false),
        )
        for ((key, status) in oneOff) {
            assertEquals(listOf(key), PermissionChecklist.evaluate(status).filterNot { it.ok }.map { it.key }, "only $key is off")
        }
    }
}
