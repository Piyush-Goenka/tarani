package com.cohelper.reminders

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.cohelper.appGraph
import com.cohelper.core.model.Lang
import com.cohelper.core.ports.PhraseKey
import com.cohelper.ui.theme.CoHelperTheme
import com.cohelper.ui.theme.ElderDimens
import com.cohelper.ui.theme.Paper
import com.cohelper.ui.theme.SafeGreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The full-screen reminder card (manifest: showWhenLocked, turnScreenOn): the medicine in large type, the
 * prompt that is being spoken, and one large "Le liya" button (REMINDER_TAKEN_LABEL, at least 96 dp tall).
 *
 * Tapping it marks the occurrence taken, shows and says DONE_GENERIC, and closes the card. The card also
 * closes by itself once the occurrence is taken another way ("dawai le li", the notification's action).
 */
class ReminderActivity : ComponentActivity() {

    private data class CardState(
        val occurrence: Occurrence,
        val prompt: String,
        val takenLabel: String,
        val doneText: String,
        val lang: Lang,
        val done: Boolean = false,
    )

    private val card = MutableStateFlow<CardState?>(null)
    private var watchTaken: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CoHelperTheme {
                val state by card.collectAsStateWithLifecycle()
                state?.let { s ->
                    ReminderCard(
                        label = s.occurrence.label,
                        prompt = s.prompt,
                        takenLabel = s.takenLabel,
                        doneText = s.doneText,
                        done = s.done,
                        onTaken = ::onTakenTapped,
                    )
                }
            }
        }
        show(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        show(intent)
    }

    /** Shows the occurrence in [intent], or else the latest one that fired. Closes when it is missing or already taken. */
    private fun show(intent: Intent) {
        val graph = appGraph
        lifecycleScope.launch {
            graph.awaitSettingsLoaded()
            val store = graph.reminders.store
            val occurrence = intent.readOccurrence() ?: store.latestFired()?.let { store.occurrence(it) }
            if (occurrence == null || store.isTaken(occurrence.id)) {
                finish()
                return@launch
            }
            val lang = graph.settings.settings.value.homeLanguage
            val phrases = graph.phrases
            card.value = CardState(
                occurrence = occurrence,
                prompt = intent.getStringExtra(EXTRA_PROMPT) ?: phrases.get(PhraseKey.REMINDER_PROMPT, lang, occurrence.label),
                takenLabel = phrases.get(PhraseKey.REMINDER_TAKEN_LABEL, lang),
                doneText = phrases.get(PhraseKey.DONE_GENERIC, lang),
                lang = lang,
            )
            watchTaken?.cancel()
            watchTaken = launch {
                store.takenFlow(occurrence.id).first { it }
                card.update { it?.copy(done = true) }
                delay(CLOSE_AFTER_MS)
                finish()
            }
        }
    }

    private fun onTakenTapped() {
        val state = card.value ?: return
        if (state.done) return
        card.value = state.copy(done = true)
        val graph = appGraph
        // The app scope, so the work finishes even after the card closes.
        graph.appScope.launch {
            try {
                graph.reminders.markTaken(state.occurrence)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not mark the reminder taken", e)
                // Let the parent tap again.
                card.update { current ->
                    if (current != null && current.occurrence.id == state.occurrence.id) current.copy(done = false) else current
                }
                return@launch
            }
            // markTaken stopped the reminder's voice first, so this is heard in full.
            try {
                withTimeoutOrNull(ReminderCoordinator.SPEAK_TIMEOUT_MS) { graph.voiceOutput.speechOutput.speak(state.doneText, state.lang) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "could not say done", e)
            }
        }
    }

    companion object {
        private const val TAG = "CoHelperReminders"
        private const val EXTRA_PROMPT = "com.cohelper.reminders.extra.PROMPT"
        private const val CLOSE_AFTER_MS = 2_000L

        /** Opens the card for [occurrence] showing [prompt]. One PendingIntent per occurrence; an open card is reused. */
        fun intentFor(context: Context, occurrence: Occurrence, prompt: String): Intent =
            Intent(context, ReminderActivity::class.java)
                .setData(ReminderReceiver.occurrenceUri(occurrence.id))
                .putOccurrence(occurrence)
                .putExtra(EXTRA_PROMPT, prompt)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

/** The card asks for at least 96 dp; a larger target is easier to hit. */
private val TakenButtonMinHeight = 120.dp

@Composable
private fun ReminderCard(
    label: String,
    prompt: String,
    takenLabel: String,
    doneText: String,
    done: Boolean,
    onTaken: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(ElderDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
        ) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
            ) {
                Text(label, style = MaterialTheme.typography.displayMedium)
                Text(prompt, style = MaterialTheme.typography.headlineSmall)
            }
            if (done) {
                Text(
                    text = doneText,
                    style = MaterialTheme.typography.displaySmall,
                    color = SafeGreen,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().heightIn(min = TakenButtonMinHeight),
                )
            } else {
                Button(
                    onClick = onTaken,
                    modifier = Modifier.fillMaxWidth().heightIn(min = TakenButtonMinHeight),
                    colors = ButtonDefaults.buttonColors(containerColor = SafeGreen, contentColor = Paper),
                ) {
                    Text(takenLabel, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
