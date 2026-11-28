package com.cohelper.a11y.exec

import com.cohelper.a11y.screen.walk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeyboardKeysTest {

    @Test
    fun findsEachSubmitLabelInAnyCase() {
        for (label in listOf("Search", "GO", "done", "Enter", "Return", " Search ")) {
            val key = KeyboardKeys.submitKey(keyboard(label to "[880,2250][1080,2400]").walk())
            assertEquals(label, key?.desc, label)
        }
    }

    @Test
    fun nextAndSendAreNotSubmitKeys() {
        // Next only moves to another field, and Send would send a message.
        assertNull(KeyboardKeys.submitKey(keyboard("Next" to "[880,2250][1080,2400]", "Send" to "[660,2250][860,2400]").walk()))
    }

    @Test
    fun prefersTheBottomMostThenRightMostKey() {
        // A suggestion strip can show the word "Search" above the keys; the action key sits in the bottom row.
        val keys = keyboard(
            "Search" to "[400,1500][680,1600]",
            "Done" to "[0,2250][200,2400]",
            "Search" to "[880,2250][1080,2400]",
        ).walk()
        assertEquals(listOf(880, 2250, 1080, 2400), KeyboardKeys.submitKey(keys)?.bounds)
    }

    @Test
    fun noKeyboardNoKey() {
        assertNull(KeyboardKeys.submitKey(emptyList()))
        assertNull(KeyboardKeys.submitKey(keyboard().walk()), "a keyboard root with no keys")
    }
}
