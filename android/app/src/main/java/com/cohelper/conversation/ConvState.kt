package com.cohelper.conversation

import com.cohelper.core.model.Intent

/**
 * Where the current conversation is ([ConversationController.state]). The home screen labels its mic
 * from this, and shows the stop button whenever it is not [Idle].
 */
sealed interface ConvState {
    /** Waiting for a mic press or typed text. */
    data object Idle : ConvState

    /** Recording the parent's request. */
    data object Listening : ConvState

    /** Waiting for /understand. */
    data object Understanding : ConvState

    /** [question] was asked (spoken and shown); listening for the answer. */
    data class Clarifying(val question: String) : ConvState

    /** [say] is being read back for a yes or no. */
    data class ReadBack(val say: String) : ConvState

    /** An executor is carrying out [intent]. */
    data class Executing(val intent: Intent) : ConvState
}
