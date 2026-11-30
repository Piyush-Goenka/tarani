package com.cohelper.flows.scam

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.cohelper.appGraph
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Phrases
import com.cohelper.core.ports.YesNo
import com.cohelper.ui.theme.BigButton
import com.cohelper.ui.theme.BigOutlinedButton
import com.cohelper.ui.theme.CoHelperTheme
import com.cohelper.ui.theme.ElderDimens
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The share target for "Is this message real?" (manifest: ACTION_SEND with text/plain, shown in the share
 * sheet as "Check with Co-helper"). It starts the check through the graph (ScamModule.checkShared, which
 * calls ScamShareHandler.handle) and shows it in large text: the THINKING phrase while it waits, then each
 * sentence as it is spoken, and the 1930 offer with big Yes and No buttons. It closes when the check is
 * over.
 *
 * The check runs on the app scope, so a rotation keeps following it, and a parent who leaves the screen
 * still hears the verdict while the family still gets the alert. Leaving answers the offer with no.
 */
class ShareReceiverActivity : ComponentActivity() {

    /** The check this screen shows; 0 when there is none. */
    private var checkId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = appGraph
        val scam = graph.flows.scam
        checkId = when {
            savedInstanceState != null -> savedInstanceState.getInt(KEY_CHECK_ID)
            intent?.action == Intent.ACTION_SEND -> scam.checkShared(
                sharedTextOf(intent.getCharSequenceExtra(Intent.EXTRA_TEXT), intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)),
            )
            else -> 0
        }
        if (checkId == 0) {
            finish()
            return
        }

        // Closes when this check ends, or when a newer share replaced it.
        lifecycleScope.launch {
            scam.shareScreen.state.first { it.checkId != checkId }
            finish()
        }

        enableEdgeToEdge()
        setContent {
            CoHelperTheme {
                val state by scam.shareScreen.state.collectAsStateWithLifecycle()
                val settings by graph.settings.settings.collectAsStateWithLifecycle()
                ShareCheckScreen(
                    state = state,
                    phrases = graph.phrases,
                    home = settings.homeLanguage,
                    onAnswer = scam.shareScreen::tap,
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_CHECK_ID, checkId)
    }

    override fun onStop() {
        super.onStop()
        // Home, back or a covering app counts as leaving; a rotation does not.
        if (!isChangingConfigurations) appGraph.flows.scam.shareScreen.dismiss(checkId)
    }

    private companion object {
        const val KEY_CHECK_ID = "com.cohelper.flows.scam.CHECK_ID"
    }
}

/**
 * Text at least 28sp and buttons at least 64dp, each with its label (plan > Elder UI). The question's
 * buttons are labelled in the question's language; the THINKING line is in the home language, the
 * language the check replies in.
 */
@Composable
private fun ShareCheckScreen(state: ShareScreen.State, phrases: Phrases, home: Lang, onAnswer: (YesNo) -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(ElderDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
        ) {
            if (state.said.isEmpty()) {
                Text(text = phrases.get(PhraseKey.THINKING, home), style = MaterialTheme.typography.headlineMedium)
                CircularProgressIndicator(modifier = Modifier.size(64.dp))
            }
            state.said.forEach { line ->
                Text(text = line, style = MaterialTheme.typography.headlineSmall)
            }
            val question = state.question
            if (question != null) {
                Text(
                    text = question.prompt,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                BigButton(text = phrases.get(PhraseKey.YES_LABEL, question.lang), onClick = { onAnswer(YesNo.YES) })
                BigOutlinedButton(text = phrases.get(PhraseKey.NO_LABEL, question.lang), onClick = { onAnswer(YesNo.NO) })
            }
        }
    }
}
