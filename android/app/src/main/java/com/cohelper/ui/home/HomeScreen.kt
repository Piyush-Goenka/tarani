package com.cohelper.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.cohelper.R
import com.cohelper.conversation.ConvState
import com.cohelper.core.i18n.DefaultPhrases
import com.cohelper.core.model.Lang
import com.cohelper.ui.theme.BigButton
import com.cohelper.ui.theme.BigOutlinedButton
import com.cohelper.ui.theme.BrandMark
import com.cohelper.ui.theme.Butter
import com.cohelper.ui.theme.ButterInk
import com.cohelper.ui.theme.ButterTint
import com.cohelper.ui.theme.CoHelperTheme
import com.cohelper.ui.theme.ElderDimens

/** The big mic is a circle at least 200 dp across (card CH-15). */
private val MicSize = 204.dp

/**
 * The parent's home screen (plan > Global Constraints > Elder UI): one big mic labelled by state, a stop
 * button while a conversation runs, what Tarani said last (every prompt is shown as well as spoken), a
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
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxSize()
            .wrapContentWidth()
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = titleModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BrandMark(Modifier.size(30.dp))
            Text(text = stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        }
        MicButton(label = ui.micLabel, look = ui.micLook, onClick = onMic)
        if (ui.busy) {
            BigButton(
                text = ui.stopLabel,
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
            )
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
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
        )
        BigButton(text = ui.sendLabel, onClick = onSend, enabled = draft.isNotBlank() && !ui.busy)
        BigOutlinedButton(text = ui.logLabel, onClick = onOpenLog)
        BigOutlinedButton(text = ui.helpLabel, onClick = onCallHelp)
        BigOutlinedButton(text = ui.setupLabel, onClick = onOpenSetup, enabled = !ui.busy)
    }
}

/** The yellow parent control carries a written label for each voice state. */
@Composable
private fun MicButton(label: String, look: MicLook, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (container, ink) = when (look) {
        MicLook.READY -> Butter to ButterInk
        MicLook.LISTENING -> ButterTint to ButterInk
        MicLook.THINKING -> colors.primaryContainer to colors.onPrimaryContainer
    }
    Surface(
        color = ButterTint,
        shape = CircleShape,
        border = BorderStroke(1.dp, Butter),
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        Box(Modifier.padding(10.dp)) {
            Button(
                onClick = onClick,
                modifier = Modifier.size(MicSize),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = ink),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MicGlyph(ink)
                    Text(text = label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun MicGlyph(ink: Color) {
    Canvas(Modifier.size(34.dp)) {
        val unit = size.width / 24f
        drawRoundRect(ink, Offset(9 * unit, 2 * unit), Size(6 * unit, 12 * unit), CornerRadius(3 * unit))
        drawArc(ink, 0f, 180f, false, Offset(5 * unit, 4 * unit), Size(14 * unit, 14 * unit), style = Stroke(1.8f * unit))
        drawLine(ink, Offset(12 * unit, 18 * unit), Offset(12 * unit, 22 * unit), 1.8f * unit, StrokeCap.Round)
        drawLine(ink, Offset(8 * unit, 22 * unit), Offset(16 * unit, 22 * unit), 1.8f * unit, StrokeCap.Round)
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
