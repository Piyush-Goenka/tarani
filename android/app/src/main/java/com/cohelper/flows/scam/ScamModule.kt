package com.cohelper.flows.scam

import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import com.cohelper.AppGraph
import com.cohelper.core.allowlist.Allowlist
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.ConfirmationUi
import com.cohelper.core.ports.DebugAction
import com.cohelper.core.ports.TaskExecutor
import com.cohelper.core.ports.YesNo

/**
 * The scam check (CH-21), on two paths that both log scam_flagged through the queued event log:
 * - [executor]: the parent reads a message aloud. FlowsModule registers it for the SCAM_CHECK intent, and
 *   the conversation runs it after speaking `say`.
 * - [checkShared]: a message shared to Co-helper. ShareReceiverActivity calls it and shows [shareScreen],
 *   which asks the 1930 offer with big Yes and No buttons and listens for a spoken answer as well.
 *
 * The dialer opens only for a number on the allowlist (tel:1930), and only with ACTION_DIAL, so the parent
 * presses call.
 */
class ScamModule(private val graph: AppGraph) {

    /**
     * The 1930 offer on the conversation path. CH-55 points it at `graph.conversation.confirmationUi`
     * (CH-15's VoiceConfirmationUi), read inside the lazy [executor], because ConversationModule is built
     * after FlowsModule. Until then the offer is not asked on this path, so nothing is dialled; the verdict
     * the parent heard already names 1930.
     */
    // A getter, not a stored value: FlowsModule is built before ConversationModule (CH-50).
    private val conversationConfirm: ConfirmationUi get() = graph.conversation.confirmationUi

    /** The executor for the SCAM_CHECK intent (the parent read the message aloud). */
    val executor: TaskExecutor? by lazy {
        ScamCheckFlow(graph.log.eventLog, graph.events, graph.phrases, conversationConfirm, ::dial)
    }

    /** What ShareReceiverActivity shows; also the share path's yes/no UI. */
    val shareScreen: ShareScreen by lazy {
        ShareScreen(
            scope = graph.appScope,
            speech = graph.voiceOutput.speechOutput,
            listen = ::hearYesNo,
            warn = { Log.w(TAG, it) },
        )
    }

    /** Checks a shared message: the verdict is spoken and shown on [shareScreen]. */
    val shareHandler: ScamShareHandler by lazy {
        ScamShareHandler(
            backend = graph.net.backend,
            speech = shareScreen.speechOutput,
            decideLanguage = graph.voiceOutput.languageDecider,
            settings = graph.settings,
            flow = ScamCheckFlow(graph.log.eventLog, graph.events, graph.phrases, shareScreen, ::dial),
            clock = graph.clock,
            ids = graph.ids,
            phrases = graph.phrases,
        )
    }

    /**
     * Starts checking [text] on the app scope and returns the check's id for ShareReceiverActivity.
     * A share still being checked is replaced.
     */
    fun checkShared(text: String): Int = shareScreen.start { shareHandler.handle(text) }

    val debugActions: List<DebugAction> = listOf(
        DebugAction("Share a sample scam text (alerts the family)") { openShareScreen(SAMPLE_SCAM) },
        DebugAction("Share a harmless sample text") { openShareScreen(SAMPLE_HARMLESS) },
    )

    /** Opens the dialer with [url] for the parent to press call. Never throws. */
    private fun dial(url: String) {
        if (!Allowlist.urlAllowed(url)) {
            Log.w(TAG, "refused to open the dialer for a number outside the allowlist")
            return
        }
        val intent = Intent(Intent.ACTION_DIAL, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            graph.context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "no dialer app on this phone", e)
        } catch (e: SecurityException) {
            Log.w(TAG, "the dialer could not be opened", e)
        }
    }

    /** One short listen for "haan" or "nahi" on the share screen, parsed in [lang]. */
    private suspend fun hearYesNo(lang: Lang): YesNo? {
        val heard = graph.voiceCapture.speechInput.listen(ANSWER_LISTEN_MS) ?: return null
        return graph.voiceOutput.yesNoParser(heard.text, lang)
    }

    /** The same path as a real share, from the debug screen. */
    private fun openShareScreen(text: String): String {
        val intent = Intent(graph.context, ShareReceiverActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        graph.context.startActivity(intent)
        return "Opened the share screen with: $text"
    }

    private companion object {
        const val TAG = "CoHelperScam"

        /** A yes/no answer is a short listen (CloudSpeechInput's short-answer profile, as CH-15 uses). */
        const val ANSWER_LISTEN_MS = 7_000L

        // Staged texts: example.com is reserved for examples, and no real bank or person is named.
        const val SAMPLE_SCAM = "Dear customer, your bank account will be blocked today. " +
            "Update your KYC now at http://kyc-update.example.com and share the OTP you receive."
        const val SAMPLE_HARMLESS = "Dinner at 8 tonight? I will bring the sweets."
    }
}
