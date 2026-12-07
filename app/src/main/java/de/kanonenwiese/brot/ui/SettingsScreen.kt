package de.kanonenwiese.brot.ui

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import de.kanonenwiese.brot.BuildConfig
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.data.SettingsRepository
import de.kanonenwiese.brot.mealie.MealieClient
import de.kanonenwiese.brot.mealie.MealieException
import de.kanonenwiese.brot.ui.theme.BrotColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { SettingsRepository(context.applicationContext) }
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
