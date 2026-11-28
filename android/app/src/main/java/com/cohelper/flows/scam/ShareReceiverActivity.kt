package com.cohelper.flows.scam

import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * The share target for "Is this message real?" (manifest: ACTION_SEND, text/plain). A stub until CH-21:
 * it closes at once.
 */
class ShareReceiverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }
}
