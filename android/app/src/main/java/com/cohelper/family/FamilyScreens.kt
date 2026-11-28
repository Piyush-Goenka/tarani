package com.cohelper.family

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cohelper.core.ports.BackendError
import com.cohelper.ui.theme.AlertRed
import com.cohelper.ui.theme.AlertRedContainer
import com.cohelper.ui.theme.BigButton
import com.cohelper.ui.theme.BigOutlinedButton
import com.cohelper.ui.theme.ElderDimens
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

// The family screens. They are for adult family members, so they use plain English at the app's
// normal sizes; every button still carries a text label.

/** Join: shown while this phone holds no member token. [joinError] is the last attempt's message. */
@Composable
internal fun JoinScreen(
    initialCode: String?,
    firebaseReady: Boolean,
    joining: Boolean,
    joinError: String?,
    titleModifier: Modifier,
    onJoin: (code: String, name: String) -> Unit,
    onNotFamily: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable(initialCode) { mutableStateOf(initialCode.orEmpty()) }
    val focus = LocalFocusManager.current
    val ready = !joining && name.isNotBlank() && code.length == JoinCode.LENGTH
    val join = {
        focus.clearFocus()
        onJoin(code, name)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
    ) {
        Text("Join your family", style = MaterialTheme.typography.headlineLarge, modifier = titleModifier)
        Text(
            "Enter the 6-character code shown on your parent's phone. You will get an alert here whenever something needs you.",
            style = MaterialTheme.typography.bodyLarge,
        )
        if (!firebaseReady) Banner(NOTIFICATIONS_NOT_SET_UP)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(60) },
            label = { Text("Your name, as your parent's family sees it") },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Code", style = MaterialTheme.typography.titleSmall)
        CodeBoxes(code = code, onCodeChange = { code = it }, onDone = { if (ready) join() })
        Text(
            "Codes use capital letters and digits, without I, L, O, 0 or 1.",
            style = MaterialTheme.typography.bodySmall,
        )
        joinError?.let { Banner(it) }
        BigButton(text = if (joining) "Joining..." else "Join", onClick = join, enabled = ready)
        BigOutlinedButton(text = "This is my parent's phone", onClick = onNotFamily, enabled = !joining)
    }
}

/**
 * Six large boxes over one hidden text field. Typing or pasting keeps only code characters, and pasting a
 * whole `cohelper://join?code=` link fills in its code.
 */
@Composable
private fun CodeBoxes(code: String, onCodeChange: (String) -> Unit, onDone: () -> Unit) {
    BasicTextField(
        value = code,
        onValueChange = { typed -> onCodeChange(JoinCode.fromLink(typed) ?: JoinCode.filterTyped(typed)) },
        singleLine = true,
        textStyle = TextStyle(color = Color.Transparent),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Join code, 6 characters" },
        decorationBox = { innerTextField ->
            Box {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    repeat(JoinCode.LENGTH) { i ->
                        val active = i == code.length
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(72.dp)
                                .border(
                                    width = if (active) 3.dp else 2.dp,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(12.dp),
                                ),
                        ) {
                            Text(
                                text = code.getOrNull(i)?.toString().orEmpty(),
                                style = MaterialTheme.typography.headlineMedium,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
                Box(Modifier.alpha(0f)) { innerTextField() }
            }
        },
    )
}

/** The family home: the parent's name, the full log button, banners and the alerts this phone received. */
@Composable
internal fun FamilyHomeScreen(
    parentName: String,
    welcome: Boolean,
    firebaseReady: Boolean,
    notificationsBlocked: Boolean,
    alerts: List<InboxItem>,
    titleModifier: Modifier,
    onFixNotifications: () -> Unit,
    onOpenLog: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "$parentName's Co-helper",
                style = MaterialTheme.typography.headlineLarge,
                modifier = titleModifier.padding(top = ElderDimens.ScreenPadding),
            )
        }
        if (welcome) item { Text("You will get alerts for $parentName here.", style = MaterialTheme.typography.bodyLarge) }
        if (!firebaseReady) {
            item { Banner(NOTIFICATIONS_NOT_SET_UP) }
        } else if (notificationsBlocked) {
            item {
                Banner("Notifications are off, so alerts about $parentName cannot reach you.") {
                    BigButton(text = "Turn on notifications", onClick = onFixNotifications)
                }
            }
        }
        item { BigButton(text = "Full log", onClick = onOpenLog) }
        item { Text("Recent alerts", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
        if (alerts.isEmpty()) {
            item {
                Text(
                    "No alerts yet. When something on $parentName's phone needs you, such as a missed medicine, it shows here and as a notification.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        items(alerts) { alert -> InboxRow(alert, onClick = onOpenLog) }
        item { Box(Modifier.height(ElderDimens.ScreenPadding)) }
    }
}

/** One received push. High-risk ones are red and always carry the words "High risk". */
@Composable
private fun InboxRow(item: InboxItem, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (item.isHighRisk) AlertRedContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                item.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (item.isHighRisk) AlertRed else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(item.title, style = MaterialTheme.typography.titleSmall)
            if (item.body.isNotBlank()) Text(item.body, style = MaterialTheme.typography.bodyLarge)
            Text(FamilyTime.format(item.receivedAtMillis), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Shown instead of the join screen when the parent's own phone opens a join link. */
@Composable
internal fun ParentPhoneNotice(titleModifier: Modifier, onBackHome: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(ElderDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
    ) {
        Text("This is your parent's phone", style = MaterialTheme.typography.headlineLarge, modifier = titleModifier)
        Text(
            "This phone is set up as your parent's Co-helper, so it cannot join as family. Open the join link or type the code on your own phone.",
            style = MaterialTheme.typography.bodyLarge,
        )
        BigButton(text = "Back to Co-helper", onClick = onBackHome)
    }
}

/** A notice with an optional action under it. */
@Composable
internal fun Banner(text: String, color: Color = AlertRedContainer, action: (@Composable () -> Unit)? = null) {
    Surface(color = color, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            action?.invoke()
        }
    }
}

internal const val NOTIFICATIONS_NOT_SET_UP =
    "Notifications are not set up: this copy of the app was built without Firebase, so alerts cannot arrive. The full log still works."

/** What to say when joining fails, by BackendError code. */
internal fun joinErrorText(error: Throwable): String = when (val code = (error as? BackendError)?.code) {
    BackendError.NOT_FOUND -> "Code not found. Check the code on your parent's phone."
    BackendError.NETWORK -> "No internet connection. Check the connection and try again."
    BackendError.NOT_CONFIGURED -> "The backend is not set up yet, so this phone cannot join. Ask whoever installed Co-helper to add the backend address."
    "bad_request" -> "Check your name and the 6-character code, then try again."
    BackendError.UNAUTHORIZED -> "The backend did not accept this copy of the app. Ask whoever installed Co-helper to check the app key."
    "rate_limited" -> "Too many tries. Wait a minute, then try again."
    else -> "Joining did not work (${code ?: error.javaClass.simpleName}). Try again."
}

/** Times on the family screens, in this phone's time zone. */
internal object FamilyTime {
    private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val DAY_AND_TIME = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)

    /** "Today 10:16 AM", or "27 Nov, 9:05 PM" on another day. */
    fun format(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val time = Instant.ofEpochMilli(epochMillis).atZone(zone)
        return if (time.toLocalDate() == LocalDate.now(zone)) "Today ${time.format(TIME)}" else time.format(DAY_AND_TIME)
    }

    /** An ISO 8601 timestamp from the log; the text as it is when it does not parse. */
    fun format(iso: String, zone: ZoneId = ZoneId.systemDefault()): String = try {
        format(OffsetDateTime.parse(iso).toInstant().toEpochMilli(), zone)
    } catch (e: DateTimeParseException) {
        iso
    }
}
