package com.cohelper.setup

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.cohelper.AppGraph
import com.cohelper.R
import com.cohelper.core.model.Lang
import com.cohelper.core.model.SavedPlace
import com.cohelper.core.ports.AppSettings
import com.cohelper.core.ports.PhraseKey
import com.cohelper.core.ports.Reminder
import com.cohelper.ui.LocalNavController
import com.cohelper.ui.longPressOpensDebug
import com.cohelper.ui.theme.BigButton
import com.cohelper.ui.theme.BigOutlinedButton
import com.cohelper.ui.theme.BrandMark
import com.cohelper.ui.theme.Butter
import com.cohelper.ui.theme.ButterInk
import com.cohelper.ui.theme.ButterTint
import com.cohelper.ui.theme.ElderDimens
import com.cohelper.ui.theme.SafeGreen
import com.cohelper.ui.theme.SafeGreenTint
import com.cohelper.ui.theme.Slate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.ui.semantics.Role as SemanticsRole

// The setup wizard's screens (CH-23), in the card's order. SetupRoute decides which one shows.
// The adult child does setup, so the steps are in plain English; parent-facing lines use the phrase
// table in the home language. Elder UI throughout: text at least 24sp (20sp only for secondary
// details), every button at least 64dp tall with a text label (BigButton), and a Back button on
// every screen.

// ---- Shared pieces -----------------------------------------------------------------------------------

/** The role question and the welcome are both step 1, as in the card's list of seven screens. */
private fun stepNumber(step: SetupStep): Int = maxOf(1, step.ordinal)

private val STEP_COUNT = SetupStep.entries.size - 1

/**
 * One wizard page: the step counter, a title (a long press on it opens the debug screen, as on Home),
 * the scrolling content, and Back and Next buttons pinned at the bottom.
 */
@Composable
private fun SetupPage(
    step: SetupStep,
    title: String,
    onBack: (() -> Unit)?,
    nextLabel: String = "Continue",
    onNext: (() -> Unit)? = null,
    nextEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val nav = LocalNavController.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            modifier = Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(ElderDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BrandMark(Modifier.size(24.dp))
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleSmall)
            }
            if (step != SetupStep.ROLE) {
                val position = stepNumber(step)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().semantics {
                            progressBarRangeInfo = ProgressBarRangeInfo(position.toFloat(), 0f..STEP_COUNT.toFloat())
                        },
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        repeat(STEP_COUNT) { index ->
                            Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(
                                when {
                                    index + 1 == position -> Butter
                                    index + 1 < position -> colors.primary
                                    else -> colors.outlineVariant
                                },
                            ))
                        }
                    }
                    Text("Step $position of $STEP_COUNT", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.longPressOpensDebug(nav).semantics { heading() },
            )
            content()
        }
        if (onBack != null || onNext != null) {
            Surface(color = colors.background, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (onBack != null) BigOutlinedButton("Back", onBack, Modifier.weight(if (onNext == null) 1f else 0.44f))
                        if (onNext != null) BigButton(nextLabel, onNext, Modifier.weight(1f), enabled = nextEnabled)
                    }
                }
            }
        }
    }
}

@Composable
private fun Body(text: String) = Text(text = text, style = MaterialTheme.typography.bodyLarge)

@Composable
private fun Detail(text: String) =
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Heading(text: String) = Text(text = text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun ErrorText(text: String) =
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    isError: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        textStyle = MaterialTheme.typography.bodyLarge,
        singleLine = singleLine,
        isError = isError,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = keyboard,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** A whole-row switch: at least 64dp tall, with its name, what it does and On or Off in words. */
@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ElderDimens.MinButtonHeight)
            .toggleable(value = checked, role = SemanticsRole.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ElderDimens.Gap),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Heading(title)
            Detail(detail)
            Text(
                text = if (checked) "On" else "Off",
                style = MaterialTheme.typography.titleSmall,
                color = if (checked) SafeGreen else Slate,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun QrImage(text: String, description: String) {
    val image = remember(text) {
        try {
            QrCode.bitmap(text, 720).asImageBitmap()
        } catch (e: Exception) {
            null // ZXing refuses empty or oversized text
        }
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = description,
                filterQuality = FilterQuality.None,
                modifier = Modifier.size(260.dp),
            )
        } else {
            Detail("Could not draw the QR code. The link is: $text")
        }
    }
}

private fun coordinates(lat: Double, lng: Double): String = String.format(Locale.ROOT, "%.5f, %.5f", lat, lng)

/** The checklist rows' names, also used in the Done summary. */
internal fun checklistTitle(key: ChecklistKey): String = when (key) {
    ChecklistKey.MIC -> "Microphone"
    ChecklistKey.NOTIFICATIONS -> "Notifications"
    ChecklistKey.ACCESSIBILITY -> "Screen access (Accessibility)"
    ChecklistKey.EXACT_ALARM -> "Alarms on time"
    ChecklistKey.BATTERY -> "Battery: no restrictions"
    ChecklistKey.PAIRED -> "Paired with the family"
}

private fun checklistReason(key: ChecklistKey): String = when (key) {
    ChecklistKey.MIC -> "So your parent can talk to Tarani."
    ChecklistKey.NOTIFICATIONS -> "For medicine reminders, and while Tarani is listening."
    ChecklistKey.ACCESSIBILITY ->
        "Lets Tarani read the screen and tap inside the apps your family allowed. Switch on Tarani in Accessibility settings."
    ChecklistKey.EXACT_ALARM -> "So medicine reminders ring at the exact minute."
    ChecklistKey.BATTERY -> "So the phone does not stop Tarani in the background."
    ChecklistKey.PAIRED -> "So your family sees every step Tarani takes."
}

// ---- 1. Who uses this phone, then welcome ---------------------------------------------------------------

@Composable
internal fun RoleScreen(onParent: () -> Unit, onFamily: () -> Unit, onBack: (() -> Unit)?) {
    SetupPage(step = SetupStep.ROLE, title = "Who uses this phone?", onBack = onBack) {
        Detail("Help your parent use their apps by speaking, or follow their activity from your own phone.")
        RoleCard("Parent’s phone", "Set up speaking, saved places and reminders.", Icons.Filled.Home, true, onParent)
        RoleCard("Family member’s phone", "Join with a family code to see activity and alerts.", Icons.Filled.Person, false, onFamily)
    }
}

@Composable
private fun RoleCard(title: String, detail: String, icon: ImageVector, primary: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (primary) ButterTint else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (primary) Butter else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(44.dp).background(if (primary) Butter else MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) }
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
            Detail(detail)
        }
    }
}

@Composable
internal fun WelcomeScreen(settings: AppSettings, onBack: () -> Unit, onNext: (name: String, home: Lang) -> Unit) {
    var name by rememberSaveable { mutableStateOf(settings.parentName) }
    var home by rememberSaveable { mutableStateOf(settings.homeLanguage) }
    val languageColumns = if (LocalDensity.current.fontScale > 1.35f) 1 else 2
    SetupPage(
        step = SetupStep.WELCOME,
        title = "Welcome",
        onBack = onBack,
        onNext = { onNext(name.trim(), home) },
        nextEnabled = name.isNotBlank(),
    ) {
        Heading("Your parent's name")
        Field(
            value = name,
            onValueChange = { name = it.take(60) },
            label = "Name",
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        Heading("Home language")
        Detail("Tarani uses this language when it can’t tell which language is being spoken.")
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (languages in Lang.entries.chunked(languageColumns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (lang in languages) LanguageOption(lang, lang == home, { home = lang }, Modifier.weight(1f))
                    if (languages.size < languageColumns) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LanguageOption(lang: Lang, selected: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val shape = MaterialTheme.shapes.medium
    Surface(
        modifier = modifier.clip(shape).selectable(selected, role = SemanticsRole.RadioButton, onClick = onSelect),
        shape = shape,
        color = if (selected) ButterTint else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Butter else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.heightIn(min = 68.dp).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(LanguageNames.native(lang), style = MaterialTheme.typography.titleSmall)
                if (lang != Lang.EN) {
                    Text(LanguageNames.english(lang), style = MaterialTheme.typography.labelSmall, color = Slate)
                }
            }
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp), tint = ButterInk)
        }
    }
}

// ---- 2. Pair ----------------------------------------------------------------------------------------------

@Composable
internal fun PairScreen(graph: AppGraph, settings: AppSettings, onBack: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmAgain by remember { mutableStateOf(false) }
    // Paired once a device token is stored; the code is read back out of the join link.
    val joinLink = settings.familyJoinLink.takeIf { settings.deviceToken != null }
    val code = PairingService.codeFromLink(joinLink)

    fun pairNow() {
        busy = true
        error = null
        confirmAgain = false
        scope.launch {
            graph.setup.pairing.pair(settings.parentName, settings.homeLanguage, SetupSystem.deviceName())
                .onFailure { error = PairingService.failureText(it) }
            busy = false
        }
    }

    SetupPage(
        step = SetupStep.PAIR,
        title = "Connect your family",
        onBack = onBack,
        nextLabel = if (code != null) "Continue" else "Skip for now",
        onNext = onNext,
        nextEnabled = !busy,
    ) {
        if (code == null || joinLink == null) {
            Detail("Create a join code so family members can see activity and receive alerts. You can do this later from Settings.")
            BigButton(
                text = if (busy) "Connecting…" else "Create family code",
                onClick = { pairNow() },
                enabled = !busy && settings.parentName.isNotBlank(),
            )
            if (settings.parentName.isBlank()) Detail("Go back and type your parent's name first.")
        } else {
            Heading("Family code")
            // 52sp keeps all six characters on one line even at a 1.5x system font scale.
            Text(
                text = code,
                style = TextStyle(
                    fontSize = 52.sp,
                    lineHeight = 64.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 4.sp,
                ),
                modifier = Modifier.semantics { contentDescription = "Family code " + code.toList().joinToString(" ") },
            )
            Body("On a family phone, choose Family member’s phone in Tarani and enter this code. You can also scan this QR code.")
            QrImage(joinLink, "QR code to join the family")
            BigButton(text = "Share with family", onClick = { SetupSystem.share(context, PairingService.shareText(code)) })
            settings.dashboardUrl?.let { url ->
                Heading("Family dashboard")
                Body("For anyone without the app: scan this to open the live log in a browser.")
                QrImage(url, "QR code of the family dashboard link")
            }
            if (confirmAgain) {
                Body("Pairing again makes a new family code. Every family phone must join again with it.")
                BigButton(text = "Yes, pair again", onClick = { pairNow() }, enabled = !busy)
                BigOutlinedButton(text = "Cancel", onClick = { confirmAgain = false })
            } else {
                BigOutlinedButton(text = "Pair again", onClick = { confirmAgain = true }, enabled = !busy)
            }
        }
        if (busy) CircularProgressIndicator()
        error?.let { ErrorText(it) }
    }
}

// ---- 3. Permissions ---------------------------------------------------------------------------------------

@Composable
internal fun PermissionsScreen(graph: AppGraph, onPair: () -> Unit, onBack: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(graph.setup.liveStatus()) }
    var switchedOnInSettings by remember { mutableStateOf(SetupSystem.accessibilityEnabledInSettings(context)) }

    fun refresh() {
        status = graph.setup.liveStatus()
        switchedOnInSettings = SetupSystem.accessibilityEnabledInSettings(context)
    }

    // Every fix happens in another screen, so read the status again whenever this one is in front,
    // and every 1.5 s while it is (the accessibility service takes a moment to connect).
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                refresh()
                delay(1_500)
            }
        }
    }

    var asked by remember { mutableStateOf<String?>(null) }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val permission = asked
        asked = null
        val activity = context.findActivity()
        if (!granted && permission != null && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        ) {
            // Denied for good (or Android no longer shows the question): App info is the only way left.
            SetupSystem.openAppDetails(context)
        }
        refresh()
    }

    fun fix(item: ChecklistItem) {
        if (item.fixAction == PermissionChecklist.PAIR_ACTION) {
            onPair()
            return
        }
        val permission = PermissionChecklist.runtimePermission(item.fixAction)
        if (permission == null) {
            SetupSystem.openSettingsFix(context, item.fixAction)
            return
        }
        when {
            // Below API 33 there is no notification permission to ask for; and once it is granted,
            // whatever is still off is a switch in the app's notification settings.
            item.key == ChecklistKey.NOTIFICATIONS &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || SetupSystem.hasPermission(context, permission)) ->
                SetupSystem.openNotificationSettings(context)
            SetupSystem.hasPermission(context, permission) -> SetupSystem.openAppDetails(context)
            else -> {
                asked = permission
                requestPermission.launch(permission)
            }
        }
    }

    val items = PermissionChecklist.evaluate(status)
    SetupPage(step = SetupStep.PERMISSIONS, title = "Give Tarani access", onBack = onBack, onNext = onNext) {
        Detail("Choose what to turn on. The list updates when you return from Android Settings.")
        for (item in items) {
            ChecklistRow(item = item, onFix = { fix(item) }) {
                when (item.key) {
                    ChecklistKey.ACCESSIBILITY -> {
                        if (!item.ok) AccessibilityHelp(switchedOnInSettings)
                    }
                    ChecklistKey.BATTERY -> BatteryHelp()
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(item: ChecklistItem, onFix: () -> Unit, extra: @Composable ColumnScope.() -> Unit) {
    var showHelp by rememberSaveable(item.key.name) { mutableStateOf(false) }
    Panel {
        Heading(checklistTitle(item.key))
        Surface(color = if (item.ok) SafeGreenTint else ButterTint, shape = CircleShape) {
            Text(
                text = if (item.ok) "On" else "Off",
                style = MaterialTheme.typography.labelSmall,
                color = if (item.ok) SafeGreen else ButterInk,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        Detail(checklistReason(item.key))
        if (!item.ok) BigOutlinedButton(
            text = when (item.key) {
                ChecklistKey.MIC -> "Allow microphone"
                ChecklistKey.ACCESSIBILITY -> "Open Accessibility"
                ChecklistKey.PAIRED -> "Connect family"
                else -> "Open settings"
            },
            onClick = onFix,
        )
        if ((!item.ok && item.key == ChecklistKey.ACCESSIBILITY) || item.key == ChecklistKey.BATTERY) {
            TextButton(onClick = { showHelp = !showHelp }, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(if (showHelp) "Hide device help" else "Device help", style = MaterialTheme.typography.labelSmall)
            }
            if (showHelp) extra()
        }
    }
}

/** Review Focus 4: the service is off. Explains why, and on Android 13+ how to allow restricted settings. */
@Composable
private fun AccessibilityHelp(switchedOnInSettings: Boolean) {
    val context = LocalContext.current
    if (switchedOnInSettings) {
        Detail("Tarani is switched on in Settings but is not running. Switch it off and on again. If it keeps stopping, do the steps in the Battery row.")
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Heading("Restricted settings help")
        Detail(
            "If the Tarani switch is greyed out, try to switch it on once. Then go to Settings > Apps > Tarani > " +
                "three-dot menu > Allow restricted settings, and switch it on again. Android asks this of apps " +
                "installed outside the Play Store.",
        )
        BigOutlinedButton(text = "Open App info", onClick = { SetupSystem.openAppDetails(context) })
        BigOutlinedButton(text = "Open Accessibility settings", onClick = { SetupSystem.openAccessibilitySettings(context) })
    } else {
        Detail("In Accessibility settings, find Tarani (it may be under Downloaded apps or Installed services) and switch it on.")
        if (SetupSystem.oem() == OemAutostart.Oem.XIAOMI) {
            Detail("On MIUI, also do the Autostart and Battery saver steps in the Battery row, or MIUI may switch Tarani off again.")
        }
    }
}

/** OEM battery savers stop apps in ways Android cannot report, so these steps show even when the row is green. */
@Composable
private fun BatteryHelp() {
    val context = LocalContext.current
    val oem = remember { SetupSystem.oem() }
    when (oem) {
        OemAutostart.Oem.XIAOMI -> {
            Heading("Xiaomi, Redmi and POCO (MIUI)")
            Detail(
                "MIUI stops apps on its own. Also do these, which this screen cannot check:\n" +
                    "1. Autostart: switch on Tarani.\n" +
                    "2. App info > Battery saver > No restrictions.\n" +
                    "3. App info > Other permissions: allow Show on Lock screen, and Display pop-up windows " +
                    "while running in the background (for reminders).",
            )
        }
        OemAutostart.Oem.OPPO ->
            Detail("On Oppo and realme phones, also allow Tarani to auto-launch and to run in the background. This screen cannot check it.")
        OemAutostart.Oem.VIVO ->
            Detail("On Vivo phones, also allow Tarani to start in the background (Autostart). This screen cannot check it.")
        OemAutostart.Oem.OTHER ->
            Detail("If the phone still closes Tarani, open App info > Battery and choose Unrestricted.")
    }
    if (oem != OemAutostart.Oem.OTHER) {
        BigOutlinedButton(text = "Open Autostart settings", onClick = { SetupSystem.openAutostart(context) })
    }
    BigOutlinedButton(text = "Open App info", onClick = { SetupSystem.openAppDetails(context) })
}

// ---- 4. Saved places --------------------------------------------------------------------------------------

@Composable
internal fun PlacesScreen(graph: AppGraph, settings: AppSettings, onBack: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var label by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<SetupSystem.Found?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun edited() {
        found = null
        note = null
    }

    // A pasted link or "lat, lng" is exact, so it wins; otherwise the address goes to the Geocoder.
    fun findLocation() {
        edited()
        if (link.isNotBlank()) {
            val point = PlaceParser.parseLatLng(link)
            if (point != null) {
                found = SetupSystem.Found(point.first, point.second, null)
            } else {
                note = "That has no location in it. A short maps.app.goo.gl link does not work here: open it, copy the long link " +
                    "from the address bar, or type the latitude and longitude, like 28.6315, 77.2167."
            }
            return
        }
        PlaceParser.parseLatLng(address)?.let { (lat, lng) ->
            found = SetupSystem.Found(lat, lng, null)
            return
        }
        if (!SetupSystem.geocoderAvailable()) {
            note = "This phone cannot look up addresses. Paste a Google Maps link, or the latitude and longitude, in the box below the address."
            return
        }
        busy = true
        scope.launch {
            val hit = SetupSystem.geocode(context, address.trim())
            busy = false
            if (hit != null) {
                found = hit
            } else {
                note = "Could not find that address. Add the area and city, or paste a Google Maps link or the latitude and longitude in the box below it."
            }
        }
    }

    fun save(point: SetupSystem.Found) {
        val place = SavedPlace(
            label = label.trim(),
            address = address.trim().ifEmpty { point.addressLine ?: coordinates(point.lat, point.lng) },
            lat = point.lat,
            lng = point.lng,
        )
        scope.launch {
            graph.settings.update { s ->
                s.copy(savedPlaces = s.savedPlaces.filterNot { it.label.equals(place.label, ignoreCase = true) } + place)
            }
            label = ""
            address = ""
            link = ""
            found = null
            note = "Saved ${place.label}."
        }
    }

    SetupPage(step = SetupStep.PLACES, title = "Saved places", onBack = onBack, onNext = onNext) {
        Body("Places your parent goes to often. Then they can say \"take me to the temple\" instead of an address.")
        Field(
            value = label,
            onValueChange = { label = it.take(40) },
            label = "Name your parent will say, like Temple",
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        Field(value = address, onValueChange = { address = it.take(200); edited() }, label = "Address", singleLine = false)
        Field(
            value = link,
            onValueChange = { link = it.take(500); edited() },
            label = "Or a Google Maps link, or latitude, longitude",
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        BigButton(
            text = if (busy) "Looking up..." else "Find location",
            onClick = { findLocation() },
            enabled = !busy && (address.isNotBlank() || link.isNotBlank()),
        )
        if (busy) CircularProgressIndicator()
        found?.let { point ->
            Panel {
                Heading("Found")
                point.addressLine?.let { Detail(it) }
                Body(coordinates(point.lat, point.lng))
                Detail("Check it on the map before you save it.")
                BigOutlinedButton(text = "Check on map", onClick = { SetupSystem.openMap(context, point.lat, point.lng) })
                BigButton(text = "Save place", onClick = { save(point) }, enabled = label.isNotBlank())
                if (label.isBlank()) Detail("Type a name for the place first.")
            }
        }
        note?.let { Body(it) }
        if (settings.savedPlaces.isNotEmpty()) {
            Heading("Saved on this phone")
            for (place in settings.savedPlaces) {
                Panel {
                    Body(place.label)
                    Detail(place.address)
                    Text(text = coordinates(place.lat, place.lng), style = MaterialTheme.typography.bodySmall)
                    BigOutlinedButton(
                        text = "Remove ${place.label}",
                        onClick = { scope.launch { graph.settings.update { s -> s.copy(savedPlaces = s.savedPlaces - place) } } },
                    )
                }
            }
        }
    }
}

// ---- 5. Reminders -----------------------------------------------------------------------------------------

@Composable
internal fun RemindersScreen(graph: AppGraph, settings: AppSettings, onBack: () -> Unit, onNext: () -> Unit) {
    val scope = rememberCoroutineScope()
    var label by rememberSaveable { mutableStateOf("") }
    var timesText by rememberSaveable { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    val parsed = ReminderTimes.parse(timesText)

    // Registers the alarms again after every change (RemindersModule, CH-22). Null when that worked.
    suspend fun reschedule(): String? = try {
        graph.reminders.rescheduleAll()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        "Saved, but the alarm could not be set (${e.message ?: e::class.simpleName}). Check Alarms on time in the permissions step."
    }

    fun save() {
        val times = parsed.getOrNull() ?: return
        val reminder = Reminder(id = graph.ids.next(), label = label.trim(), times = times)
        scope.launch {
            graph.settings.update { it.copy(reminders = it.reminders + reminder) }
            note = reschedule() ?: "Saved: ${reminder.label} at ${times.joinToString(", ")}."
            label = ""
            timesText = ""
        }
    }

    fun remove(reminder: Reminder) {
        scope.launch {
            graph.settings.update { s -> s.copy(reminders = s.reminders.filterNot { it.id == reminder.id }) }
            note = reschedule() ?: "Removed ${reminder.label}."
        }
    }

    val repeatAfter = if (settings.demoTimings) "30 seconds" else "10 minutes"
    val tellAfter = if (settings.demoTimings) "60 seconds" else "20 minutes"
    SetupPage(step = SetupStep.REMINDERS, title = "Medicine reminders", onBack = onBack, onNext = onNext) {
        Body("Tarani says each reminder aloud. If it is not taken, it repeats after $repeatAfter and tells the family after $tellAfter.")
        Field(
            value = label,
            onValueChange = { label = it.take(60); note = null },
            label = "Medicine, as Tarani should say it",
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Field(
            value = timesText,
            onValueChange = { timesText = it.take(40); note = null },
            label = "Times, 24-hour, up to ${ReminderTimes.MAX}: 08:00, 20:00",
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            isError = timesText.isNotBlank() && parsed.isFailure,
        )
        if (timesText.isNotBlank()) {
            Detail(parsed.fold({ "Rings at ${it.joinToString(", ")}" }, { it.message ?: "Not a time" }))
        }
        BigButton(text = "Save reminder", onClick = { save() }, enabled = label.isNotBlank() && parsed.isSuccess)
        note?.let { Body(it) }
        if (settings.reminders.isNotEmpty()) {
            Heading("Reminders on this phone")
            for (reminder in settings.reminders) {
                Panel {
                    Body(reminder.label)
                    Detail(reminder.times.joinToString(", "))
                    BigOutlinedButton(text = "Remove ${reminder.label}", onClick = { remove(reminder) })
                }
            }
        }
    }
}

// ---- 6. Safety --------------------------------------------------------------------------------------------

@Composable
internal fun SafetyScreen(graph: AppGraph, settings: AppSettings, onBack: () -> Unit, onNext: () -> Unit) {
    val scope = rememberCoroutineScope()
    var capText by rememberSaveable { mutableStateOf(settings.spendingCapInr.toString()) }
    val cap = SpendingCap.parse(capText)

    fun change(transform: (AppSettings) -> AppSettings) {
        scope.launch { graph.settings.update(transform) }
    }

    SetupPage(
        step = SetupStep.SAFETY,
        title = "Safety",
        onBack = onBack,
        nextLabel = "Save and continue",
        onNext = {
            if (cap != null) {
                scope.launch {
                    graph.settings.update { it.copy(spendingCapInr = cap) }
                    onNext()
                }
            }
        },
        nextEnabled = cap != null,
    ) {
        SwitchRow(
            title = "Rehearsal mode",
            detail = "Stops one tap before booking or ordering anything. Keep it on for practice and for the demo.",
            checked = settings.rehearsalMode,
            onChange = { on -> change { it.copy(rehearsalMode = on) } },
        )
        Heading("Spending cap")
        Detail("Tarani refuses a ride or an order that costs more than this.")
        OutlinedTextField(
            value = capText,
            onValueChange = { typed -> capText = typed.filter { it in '0'..'9' }.take(6) },
            label = { Text("Rupees") },
            prefix = { Text(text = "₹", style = MaterialTheme.typography.bodyLarge) },
            textStyle = MaterialTheme.typography.bodyLarge,
            singleLine = true,
            isError = cap == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Detail(
            if (cap == null) "Type a whole amount from ₹1 to ${SpendingCap.format(SpendingCap.MAX_INR)}."
            else "Cap: ${SpendingCap.format(cap)}",
        )
        SwitchRow(
            title = "Demo timings",
            detail = "Reminders repeat after 30 seconds and tell the family after 60 seconds, instead of 10 and 20 minutes. Only for showing the app.",
            checked = settings.demoTimings,
            onChange = { on -> change { it.copy(demoTimings = on) } },
        )
        SwitchRow(
            title = "Use AI agent for rides",
            detail = "Books rides with the general AI agent instead of the fixed Uber steps. Keep it off unless you are testing it.",
            checked = settings.useAgentForRides,
            onChange = { on -> change { it.copy(useAgentForRides = on) } },
        )
    }
}

// ---- 7. Done ----------------------------------------------------------------------------------------------

@Composable
internal fun DoneScreen(graph: AppGraph, settings: AppSettings, onBack: () -> Unit, onOpenHome: () -> Unit) {
    val lang = settings.homeLanguage
    val done = graph.phrases.get(PhraseKey.DONE_GENERIC, lang)
    val items = remember { graph.setup.checklist() }

    // Shown and spoken, in the home language, so the parent hears Tarani's voice once (silent until CH-14).
    LaunchedEffect(done, lang) {
        try {
            graph.voiceOutput.speechOutput.speak(done, lang)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No voice yet (offline, or the backend is not configured): the summary still shows.
        }
    }

    val off = items.filterNot { it.ok }
    val safety = buildString {
        append("Rehearsal mode ").append(if (settings.rehearsalMode) "on" else "off")
        append(", spending cap ").append(SpendingCap.format(settings.spendingCapInr))
        if (settings.demoTimings) append(", demo timings on")
        if (settings.useAgentForRides) append(", AI agent for rides")
    }
    SetupPage(
        step = SetupStep.DONE,
        title = "Ready to get started",
        onBack = onBack,
        nextLabel = "Open Tarani",
        onNext = onOpenHome,
    ) {
        Text(text = done, style = MaterialTheme.typography.displaySmall)
        Panel {
            Heading("Parent")
            Detail("${settings.parentName.ifBlank { "No name" }}, ${LanguageNames.label(lang)}")
            Heading("Family code")
            Detail(PairingService.codeFromLink(settings.familyJoinLink) ?: "Not paired yet, so the family will not see the log.")
            Heading("Permissions")
            Detail(
                if (off.isEmpty()) "All ${items.size} on."
                else "${items.size - off.size} of ${items.size} on. Still off: ${off.joinToString { checklistTitle(it.key) }}.",
            )
            Heading("Saved places")
            Detail(settings.savedPlaces.joinToString { it.label }.ifEmpty { "None" })
            Heading("Reminders")
            Detail(settings.reminders.joinToString { "${it.label} (${it.times.joinToString()})" }.ifEmpty { "None" })
            Heading("Safety")
            Detail(safety)
        }
        Detail("On the home screen, use the yellow microphone to try a request.")
    }
}
