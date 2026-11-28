package com.cohelper.reminders

import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * The full-screen reminder card with the large "Le liya" button (manifest: showWhenLocked, turnScreenOn).
 * A stub until CH-22: it closes at once.
 */
class ReminderActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }
}
