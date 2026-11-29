package com.cohelper.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.cohelper.conversation.ConvState
import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.model.Lang
import com.cohelper.ui.theme.BigButton
import com.cohelper.ui.theme.BigOutlinedButton
import com.cohelper.ui.theme.CoHelperTheme
import com.cohelper.ui.theme.ElderDimens
import com.cohelper.ui.theme.Paper
import com.cohelper.ui.theme.SafeGreen

/** The big mic is a circle at least 200 dp across (card CH-15); 220 dp leaves room for a two-line label. */
private val MicSize = 220.dp

/**
 * The parent's home screen (plan > Global Constraints > Elder UI): one big mic labelled by state, a stop
 * button while a conversation runs, what Co-helper said last (every prompt is shown as well as spoken), a
 * plain text box for typing or Wispr Flow dictation with a send button, today's log, and the Elderline
 * helpline. Text is 24 sp or more, every button is at least 64 dp tall and carries a text label.
 *
 * Stateless: [HomeRoute] supplies the state and the actions; the previews below render it without a phone.
 */
@Composable
fun HomeScreen(
    ui: HomeUiState,
    draft: String,
    onDraftChange: (String) -> Unit,
    onMic: () -> Unit,
    onStop: () -> Unit,
    onSend: () -> Unit,
    onOpenLog: () -> Unit,
    onCallHelp: () -> Unit,
    onOpenSetup: () -> Unit,
    modifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "Co-helper", style = MaterialTheme.typography.headlineLarge, modifier = titleModifier)
        MicButton(label = ui.micLabel, look = ui.micLook, onClick = onMic)
        // The stop button's place is kept while hidden, so nothing below jumps when it appears.
        Box(modifier = Modifier.fillMaxWidth().heightIn(min = ElderDimens.MinButtonHeight)) {
            if (ui.busy) {
                BigButton(
                    text = ui.stopLabel,
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                )
            }
        }
        if (ui.lastSaid.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = ui.lastSaid, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyLarge,
            placeholder = { Text(text = ui.typeHint, style = MaterialTheme.typography.bodyLarge) },
            minLines = 2,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
        )
        BigButton(text = ui.sendLabel, onClick = onSend)
        BigOutlinedButton(text = ui.logLabel, onClick = onOpenLog)
        BigOutlinedButton(text = ui.helpLabel, onClick = onCallHelp)
        BigOutlinedButton(text = ui.setupLabel, onClick = onOpenSetup, enabled = !ui.busy)
    }
}

/** A round mic with its state written on it: navy when ready, green while listening, grey while thinking. */
@Composable
private fun MicButton(label: String, look: MicLook, onClick: () -> Unit) {
    val container = when (look) {
        MicLook.READY -> MaterialTheme.colorScheme.primary
        MicLook.LISTENING -> SafeGreen
        MicLook.THINKING -> MaterialTheme.colorScheme.secondary
    }
    Button(
        onClick = onClick,
        modifier = Modifier.size(MicSize),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = Paper),
        contentPadding = PaddingValues(24.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

// Previews ("Home preview" in Android Studio): the Hindi home screen when idle and during a read-back.

@Preview(name = "Home preview: idle", showBackground = true, widthDp = 400, heightDp = 1000)
@Composable
private fun HomeIdlePreview() = HomePreview(ConvState.Idle, lastSaid = "")

@Preview(name = "Home preview: read-back", showBackground = true, widthDp = 400, heightDp = 1000)
@Composable
private fun HomeReadBackPreview() {
    val readBack = "हनुमान मंदिर के लिए ऑटो बुलाऊँ?"
    HomePreview(ConvState.ReadBack(readBack), lastSaid = readBack)
}

@Composable
private fun HomePreview(state: ConvState, lastSaid: String) {
    CoHelperTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeScreen(
                ui = homeUiState(state, lastSaid, Lang.HI, DefaultPhrases),
                draft = "",
                onDraftChange = {},
                onMic = {},
                onStop = {},
                onSend = {},
                onOpenLog = {},
                onCallHelp = {},
                onOpenSetup = {},
            )
        }
    }
}
