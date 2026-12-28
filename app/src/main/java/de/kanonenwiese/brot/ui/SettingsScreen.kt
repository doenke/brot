package de.kanonenwiese.brot.ui

import android.Manifest
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import de.kanonenwiese.brot.alarm.AlarmCheck
import de.kanonenwiese.brot.alarm.AlarmCheckItem
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.LocalContext
import de.kanonenwiese.brot.alarm.Alarms
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import de.kanonenwiese.brot.data.DeviceCalendar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import de.kanonenwiese.brot.BuildConfig
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.mealie.MealieClient
import de.kanonenwiese.brot.mealie.MealieException
import de.kanonenwiese.brot.ui.theme.BrotColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val app = app()
    val repo = app.settings
    val settings by repo.settings.collectAsState(initial = null)
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BrotColors.Dark,
                    titleContentColor = BrotColors.Ground,
                    navigationIconContentColor = BrotColors.Ground,
                ),
            )
        },
    ) { padding ->
        val s = settings ?: return@Scaffold
        ContentColumn(Modifier.padding(padding)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                MealieCard(
                    url = s.mealieUrl,
                    hasToken = s.mealieToken.isNotEmpty(),
                    breadTag = s.breadTag,
                    onSave = { url, token, tag ->
                        repo.setMealie(url, token, tag)
                        MealieClient(url, token ?: s.mealieToken).self().displayName
                    },
                )
                QuietCard(s.quiet) { scope.launch { repo.setQuietHours(it) } }
                AlarmCard(s.preAlarm) { minutes ->
                    scope.launch {
                        repo.setPreAlarm(minutes)
                        Alarms.rescheduleAll(app)
                    }
                }
                AlarmCheckSection()
                CalendarCard(s.calendars) { scope.launch { repo.setCalendars(it) } }
                ClaudeCard(hasKey = s.anthropicKey.isNotEmpty()) { scope.launch { repo.setAnthropicKey(it) } }
                Text(
                    "Brot-Timer ${BuildConfig.VERSION_NAME}",
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

private sealed interface TestState {
    data object Idle : TestState
    data object Running : TestState
    data class Ok(val name: String) : TestState
    data class Failed(val message: String) : TestState
}

@Composable
private fun MealieCard(url: String, hasToken: Boolean, breadTag: String, onSave: suspend (String, String?, String) -> String) {
    var urlInput by remember(url) { mutableStateOf(url) }
    var tokenInput by remember { mutableStateOf("") }
    var tagInput by remember(breadTag) { mutableStateOf(breadTag) }
    var state by remember { mutableStateOf<TestState>(TestState.Idle) }
    var trigger by remember { mutableStateOf(0) }

    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        state = TestState.Running
        state = try {
            TestState.Ok(onSave(urlInput, tokenInput.ifBlank { null }, tagInput)).also { tokenInput = "" }
        } catch (e: MealieException) {
            TestState.Failed(e.message ?: "Fehler")
        }
    }

    SettingsCard("Mealie") {
        Text(
            "Rezepte und Backpläne kommen aus Mealie. Das API-Token erzeugst du in Mealie unter Profil → API-Tokens; " +
                "es bleibt verschlüsselt auf diesem Gerät.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            label = { Text("Adresse") },
            placeholder = { Text("https://mealie.example.org") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = tokenInput,
            onValueChange = { tokenInput = it },
            label = { Text("API-Token") },
            placeholder = { Text(if (hasToken) "gespeichert – zum Ändern neu eingeben" else "") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = tagInput,
            onValueChange = { tagInput = it },
            label = { Text("Tag oder Kategorie für Brote") },
            supportingText = { Text("Rezepte mit diesem Tag oder dieser Kategorie erscheinen in der App.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { trigger++ },
                enabled = state != TestState.Running && urlInput.isNotBlank() && (hasToken || tokenInput.isNotBlank()),
            ) { Text("Speichern und testen") }
            if (state == TestState.Running) CircularProgressIndicator(Modifier.padding(4.dp))
        }
        when (val st = state) {
            is TestState.Ok -> Text("Verbunden als ${st.name}.", color = MaterialTheme.colorScheme.primary)
            is TestState.Failed -> Text(st.message, color = MaterialTheme.colorScheme.error)
            else -> {}
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuietCard(quiet: QuietHours, onChange: (QuietHours) -> Unit) {
    var editing by remember { mutableStateOf<String?>(null) }
    SettingsCard("Nachtruhe") {
        Text(
            "Handgriffe in dieser Zeit werden rot markiert.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { editing = "start" }) { Text(clock(quiet.start)) }
            Text("bis")
            OutlinedButton(onClick = { editing = "end" }) { Text(clock(quiet.end)) }
            Text("Uhr")
        }
    }
    editing?.let { which ->
        val initial = if (which == "start") quiet.start else quiet.end
        val picker = rememberTimePickerState(initialHour = initial / 60, initialMinute = initial % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (which == "start") "Nachtruhe beginnt" else "Nachtruhe endet") },
            text = { TimePicker(state = picker) },
            confirmButton = {
                TextButton(onClick = {
                    val m = picker.hour * 60 + picker.minute
                    onChange(if (which == "start") quiet.copy(start = m) else quiet.copy(end = m))
                    editing = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Abbrechen") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmCard(preAlarm: Int, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    SettingsCard("Wecker") {
        Text(
            "Vorwarnung vor jedem Handgriff – ein leiser Hinweis, damit du Hände und Arbeitsfläche frei hast, wenn der Wecker klingelt.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 5, 10, 15, 30).forEach { m ->
                FilterChip(
                    selected = preAlarm == m,
                    onClick = { onChange(m) },
                    label = { Text(if (m == 0) "Aus" else "$m min vorher") },
                )
            }
        }
        OutlinedButton(onClick = { context.startActivity(Alarms.channelSettings(context)) }) { Text("Ton und Vibration") }
    }
}

/** The alarm check, refreshed whenever the user comes back from a system setting. */
@Composable
private fun AlarmCheckSection() {
    val context = LocalContext.current
    var items by remember { mutableStateOf(AlarmCheck.items(context)) }
    LifecycleResumeEffect(Unit) {
        items = AlarmCheck.items(context)
        onPauseOrDispose { }
    }
    AlarmCheckCard(
        items,
        onFix = { intent ->
            runCatching { context.startActivity(intent) }.onFailure {
                Toast.makeText(context, "Diese Einstellung lässt sich hier nicht öffnen.", Toast.LENGTH_LONG).show()
            }
        },
        onTest = {
            AlarmCheck.scheduleTest(context)
            Toast.makeText(context, "Probealarm in 10 Sekunden", Toast.LENGTH_SHORT).show()
        },
    )
}

/** "Klingelt der Wecker?": what could keep alarms from ringing, with a fix for each, and a test alarm. */
@Composable
internal fun AlarmCheckCard(items: List<AlarmCheckItem>, onFix: (Intent) -> Unit, onTest: () -> Unit) {
    SettingsCard("Klingelt der Wecker?") {
        items.forEach { item ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                Text(
                    when { item.ok -> "✓"; item.hint -> "i"; else -> "!" },
                    color = if (item.ok) Color(0xFF3F7D3A) else BrotColors.Crust,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.width(18.dp),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.title, fontWeight = FontWeight.SemiBold)
                    Text(item.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!item.ok && item.fix != null && item.fixLabel != null) {
                        TextButton(onClick = { onFix(item.fix) }, contentPadding = PaddingValues(0.dp)) { Text(item.fixLabel) }
                    }
                }
            }
        }
        Button(onClick = onTest) { Text("Probealarm in 10 Sekunden") }
        Text(
            "Danach den Bildschirm sperren: dann erscheint der Wecker groß, so wie beim Backen.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ClaudeCard(hasKey: Boolean, onChange: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    SettingsCard("Claude (freiwillig)") {
        Text(
            "Mit einem eigenen Anthropic-API-Schlüssel schlägt Claude beim Anlegen eines Backplans die Schritte vor – " +
                "mit Wartezeiten, Spannen und Zwischengriffen aus dem Rezepttext. Dafür gehen Name, Zutaten und Anleitung " +
                "des Rezepts an Anthropic; sonst nichts. Kosten trägt dein Anthropic-Konto, meist wenige Cent je Plan.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Schlüssel bekommst du unter platform.claude.com → API Keys. Er liegt verschlüsselt auf diesem Gerät.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text(if (hasKey) "Neuer Schlüssel (hinterlegt)" else "API-Schlüssel") },
            placeholder = { Text("sk-ant-…") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { onChange(input); input = "" }, enabled = input.isNotBlank()) { Text("Speichern") }
            if (hasKey) OutlinedButton(onClick = { onChange("") }) { Text("Entfernen") }
        }
    }
}

@Composable
private fun CalendarCard(selected: Set<Long>, onChange: (Set<Long>) -> Unit) {
    val calendars = app().calendars
    var granted by remember { mutableStateOf(calendars.hasPermission()) }
    val list by produceState<List<DeviceCalendar>?>(null, granted) { value = if (granted) calendars.calendars() else null }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    SettingsCard("Kalender") {
        Text(
            "Termine aus diesen Kalendern erscheinen beim Planen neben den Handgriffen. Brot-Timer liest sie nur.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            !granted -> OutlinedButton(onClick = { ask.launch(Manifest.permission.READ_CALENDAR) }) { Text("Kalender freigeben") }
            list == null -> CircularProgressIndicator()
            list!!.isEmpty() -> Text("Auf diesem Gerät gibt es keine Kalender.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> CalendarChoice(list!!, selected, onChange)
        }
    }
}

@Composable
internal fun CalendarChoice(list: List<DeviceCalendar>, selected: Set<Long>, onChange: (Set<Long>) -> Unit) {
    Column {
        list.forEach { cal ->
            val on = cal.id in selected
            Row(
                Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { onChange(if (it) selected + cal.id else selected - cal.id) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(checked = on, onCheckedChange = null)
                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(cal.color)))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(cal.name)
                    if (cal.account.isNotBlank() && cal.account != cal.name) {
                        Text(cal.account, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
