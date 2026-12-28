package de.kanonenwiese.brot.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kanonenwiese.brot.alarm.StarterAlarms
import de.kanonenwiese.brot.alarm.formatHours
import androidx.compose.material3.Switch
import de.kanonenwiese.brot.plan.clockOf
import de.kanonenwiese.brot.plan.dayShort
import de.kanonenwiese.brot.starter.Starter
import de.kanonenwiese.brot.starter.dayText
import de.kanonenwiese.brot.ui.theme.Bricolage
import de.kanonenwiese.brot.ui.theme.BrotColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

private fun dateText(day: LocalDate) = "%s %02d.%02d.".format(dayShort(day.atStartOfDay(ZoneId.systemDefault())), day.dayOfMonth, day.monthValue)

/** "heute 18:00", "morgen 18:00", "Fr 02.01. 18:00 (in 5 Tagen)". */
internal fun dueText(starter: Starter, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val due = starter.due(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val rel = dayText(due.toLocalDate(), today)
    return when {
        due.toInstant().toEpochMilli() <= now -> when (val days = today.toEpochDay() - due.toLocalDate().toEpochDay()) {
            0L -> "fällig seit ${clockOf(due)}"
            1L -> "fällig seit gestern"
            else -> "fällig seit $days Tagen"
        }
        rel.startsWith("in ") -> "${dateText(due.toLocalDate())} ${clockOf(due)} ($rel)"
        else -> "$rel ${clockOf(due)}"
    }
}

/** "In den Kühlschrank ab 02:30, spätestens 06:30" while it ripens in the proofing box; null otherwise. */
internal fun fridgeText(starter: Starter, now: Long): String? {
    val from = starter.fridgeFrom() ?: return null
    val by = starter.fridgeBy()!!
    val zone = ZoneId.systemDefault()
    fun c(ms: Long) = clockOf(Instant.ofEpochMilli(ms).atZone(zone))
    return when {
        now >= by -> "Seit ${c(by)} überfällig: ab in den Kühlschrank"
        now >= from -> "Jetzt in den Kühlschrank, spätestens ${c(by)}"
        from == by -> "In der Gärbox, in den Kühlschrank um ${c(from)}"
        else -> "In der Gärbox, in den Kühlschrank ${c(from)}–${c(by)}"
    }
}

/** Card for the start page: name, rhythm and when it wants to be refreshed next (or into the fridge). */
@Composable
internal fun StarterTile(starter: Starter, now: Long, onClick: () -> Unit, onFed: () -> Unit, onFridge: () -> Unit = {}) {
    val due = starter.isDue(now, ZoneId.systemDefault())
    val fridge = fridgeText(starter, now)
    val fridgeDue = starter.fridgeDue(now)
    val alert = due || fridgeDue
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, if (alert) BrotColors.Crust else Color(0xFFEDE3D5)),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(starter.name, fontWeight = FontWeight.SemiBold)
                if (fridge != null) {
                    Text(
                        fridge,
                        fontSize = 13.sp,
                        color = if (fridgeDue) BrotColors.Crust else BrotColors.Dark,
                        fontWeight = if (fridgeDue) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
                Text(
                    if (due) dueText(starter, now).replaceFirstChar { it.uppercase() } else "Auffrischen ${dueText(starter, now)}",
                    fontSize = 13.sp,
                    color = if (due) BrotColors.Crust else if (fridge != null) BrotColors.Muted else BrotColors.Dark,
                    fontWeight = if (due) FontWeight.SemiBold else FontWeight.Normal,
                )
                Text(if (starter.every == 1) "jeden Tag" else "alle ${starter.every} Tage", fontSize = 12.sp, color = BrotColors.Muted)
            }
            when {
                due -> Button(onClick = onFed) { Text("Aufgefrischt") }
                fridgeDue -> Button(onClick = onFridge) { Text("Im Kühlschrank") }
                fridge != null -> OutlinedButton(onClick = onFridge) { Text("Im Kühlschrank") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarterScreen(id: String?, onBack: () -> Unit) {
    val a = app()
    val starters by a.starters.starters.collectAsState()
    val existing = id?.let { i -> starters.firstOrNull { it.id == i } }
    val zone = ZoneId.systemDefault()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val now = rememberNow()

    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "Roggensauer") }
    var startDay by remember(existing?.id) { mutableLongStateOf(existing?.startDay ?: LocalDate.now(zone).toEpochDay()) }
    var every by remember(existing?.id) { mutableIntStateOf(existing?.every ?: 7) }
    var time by remember(existing?.id) { mutableIntStateOf(existing?.time ?: (18 * 60)) }
    var fridge by remember(existing?.id) { mutableStateOf(existing?.fridge ?: true) }
    var fridgeMin by remember(existing?.id) { mutableIntStateOf(existing?.fridgeMin ?: (8 * 60)) }
    var fridgeMax by remember(existing?.id) { mutableIntStateOf(existing?.fridgeMax ?: (12 * 60)) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { BrotTopBar(if (existing == null) "Neuer Sauerteig" else existing.name, onBack = onBack) },
    ) { padding ->
        if (id != null && existing == null) {
            Text("Diesen Sauerteig gibt es nicht mehr.", Modifier.padding(padding).padding(24.dp))
            return@Scaffold
        }
        ContentColumn(Modifier.padding(padding)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                existing?.let { s ->
                    Surface(shape = RoundedCornerShape(20.dp), color = BrotColors.Dark) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Nächstes Auffrischen", color = Color(0xFFCDBBA8), fontSize = 12.sp)
                            Text(
                                dueText(s, now),
                                color = Color(0xFFF2B583),
                                fontFamily = Bricolage,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 24.sp,
                            )
                            s.lastFed?.let {
                                val d = Instant.ofEpochMilli(it).atZone(zone)
                                Text("Zuletzt aufgefrischt ${dateText(d.toLocalDate())} ${clockOf(d)}", color = Color(0xFFCDBBA8), fontSize = 13.sp)
                            }
                            fridgeText(s, now)?.let {
                                Text(it, color = if (s.fridgeDue(now)) Color(0xFFF2B583) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (s.ripeningSince != null) {
                                    Button(onClick = {
                                        scope.launch {
                                            StarterAlarms.inFridge(a, s.id) ?: return@launch
                                            val r = snackbar.showSnackbar("Im Kühlschrank", actionLabel = "Rückgängig")
                                            if (r == SnackbarResult.ActionPerformed) StarterAlarms.undo(a, s.id)
                                        }
                                    }) { Text("Im Kühlschrank") }
                                }
                                Button(onClick = {
                                    scope.launch {
                                        val b = StarterAlarms.fed(a, s.id) ?: return@launch
                                        val r = snackbar.showSnackbar(
                                            "Aufgefrischt. Nächstes Mal ${dueText(b, System.currentTimeMillis())}",
                                            actionLabel = "Rückgängig",
                                            duration = SnackbarDuration.Long,
                                        )
                                        if (r == SnackbarResult.ActionPerformed) StarterAlarms.undo(a, s.id)
                                    }
                                }) { Text("Jetzt aufgefrischt") }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("z. B. Roggensauer, Lievito madre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Auffrischen alle", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { every = (every - 1).coerceAtLeast(1) }, enabled = every > 1) { Text("−") }
                        Text(if (every == 1) "jeden Tag" else "$every Tage", fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                        OutlinedButton(onClick = { every = (every + 1).coerceAtMost(60) }) { Text("+") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (existing == null) "Erstes Mal" else "Ab", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = { pickDate = true }) { Text(dateText(LocalDate.ofEpochDay(startDay))) }
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Um", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = { pickTime = true }) { Text("%02d:%02d".format(time / 60, time % 60)) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Danach in den Kühlschrank", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(checked = fridge, onCheckedChange = { fridge = it })
                }
                if (fridge) {
                    HourStepper("Frühestens nach", fridgeMin) {
                        fridgeMin = it
                        if (fridgeMax < it) fridgeMax = it
                    }
                    HourStepper("Spätestens nach", fridgeMax) { fridgeMax = it.coerceAtLeast(fridgeMin) }
                }
                Text(
                    "Zur Uhrzeit erinnert dich ein Wecker mit „Aufgefrischt“ und „In 1 h“. Bleibt er liegen, " +
                        "erinnert die App am nächsten Tag noch einmal. Nach dem Auffrischen beginnt der Rhythmus neu" +
                        (if (fridge) ", und nach ${formatHours(fridgeMin)} in der Gärbox klingelt es zum Kühlschrank" +
                            (if (fridgeMax > fridgeMin) " (noch einmal nach ${formatHours(fridgeMax)})." else ".") else "."),
                    style = MaterialTheme.typography.bodySmall,
                    color = BrotColors.Muted,
                )
                Button(
                    onClick = {
                        scope.launch {
                            val t = System.currentTimeMillis()
                            val n = name.trim().ifEmpty { "Sauerteig" }
                            if (existing == null) {
                                StarterAlarms.add(a, Starter.create(n, startDay, every, time, t).withFridge(fridge, fridgeMin, fridgeMax))
                            } else {
                                StarterAlarms.change(a, existing.id) {
                                    it.withRhythm(n, startDay, every, time, t).withFridge(fridge, fridgeMin, fridgeMax)
                                }
                            }
                            onBack()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (existing == null) "Erinnerung anlegen" else "Speichern") }
                if (existing != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Sauerteig entfernen", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(startDay).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { startDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Abbrechen") } },
        ) { DatePicker(state) }
    }
    if (pickTime) {
        val state = rememberTimePickerState(initialHour = time / 60, initialMinute = time % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Uhrzeit") },
            text = { TimePicker(state) },
            confirmButton = { TextButton(onClick = { time = state.hour * 60 + state.minute; pickTime = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Abbrechen") } },
        )
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("${existing.name} entfernen?") },
            text = { Text("Die Erinnerung wird gelöscht.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { StarterAlarms.remove(a, existing.id); onBack() }
                }) { Text("Entfernen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Behalten") } },
        )
    }
}

/** "Frühestens nach  − 8 h +" in half-hour steps. */
@Composable
private fun HourStepper(label: String, minutes: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f))
        OutlinedButton(onClick = { onChange((minutes - 30).coerceAtLeast(30)) }, enabled = minutes > 30) { Text("−") }
        Text(formatHours(minutes), fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        OutlinedButton(onClick = { onChange((minutes + 30).coerceAtMost(48 * 60)) }) { Text("+") }
    }
}
