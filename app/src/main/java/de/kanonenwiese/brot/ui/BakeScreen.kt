package de.kanonenwiese.brot.ui

import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalUriHandler
import de.kanonenwiese.brot.bake.learnFrom
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Checkbox
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import de.kanonenwiese.brot.bake.BakeShare
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kanonenwiese.brot.alarm.Alarms
import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.bake.SIDE
import de.kanonenwiese.brot.bake.toSchedule
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.plan.clockOf
import de.kanonenwiese.brot.plan.dayShort
import de.kanonenwiese.brot.plan.formatDuration
import de.kanonenwiese.brot.ui.theme.Bricolage
import de.kanonenwiese.brot.ui.theme.BrotColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

private fun at(millis: Long): ZonedDateTime = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())

/** Current time, refreshed every [every] milliseconds. */
@Composable
internal fun rememberNow(every: Long = 20_000): Long {
    val now by produceState(System.currentTimeMillis(), every) {
        while (true) {
            delay(every - System.currentTimeMillis() % every)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/** "jetzt", "in 25 min", "in 2 h 10". */
internal fun untilText(millis: Long, now: Long): String {
    val minutes = ((millis - now) / 60_000L).toInt()
    return if (minutes <= 0) "jetzt" else "in ${formatDuration(minutes)}"
}

/** Countdown "1:23:45" / "12:05" (rounded up to the second). */
internal fun countdown(millis: Long): String {
    val total = ((millis.coerceAtLeast(0) + 999) / 1000).toInt()
    val h = total / 3600
    val m = total % 3600 / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@Composable
fun BakeScreen(id: String, onBack: () -> Unit) {
    val a = app()
    val bakes by a.bakes.bakes.collectAsState()
    val settings by a.settings.settings.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var confirmCancel by remember { mutableStateOf(false) }
    val bake = bakes.firstOrNull { it.id == id }

    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    // Every change from here can be taken back for a moment.
    fun act(message: (Bake) -> String, action: suspend () -> Bake?) {
        scope.launch {
            val changed = action() ?: return@launch
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message(changed), actionLabel = "Rückgängig", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) Alarms.undo(a, id)
        }
    }

    // The kitchen tablet should not go dark while the dough waits.
    val view = LocalView.current
    val keepOn = bake != null && !bake.finished
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    val slug = bake?.recipeSlug
    val recipeUrl by produceState<String?>(null, slug) { value = slug?.let { a.mealie.recipePage(it) } }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        BrotTopBar(bake?.recipeName ?: "Backvorgang", onBack = onBack, actions = {
            if (bake != null && !bake.finished) {
                IconButton(onClick = { context.startActivity(shareIntent(bake)) }) {
                    Icon(Icons.Filled.Share, contentDescription = "Backvorgang teilen")
                }
            }
        })
    }) { padding ->
        if (bake == null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp)) { Text("Diesen Backvorgang gibt es nicht mehr.") }
            return@Scaffold
        }
        BakeContent(
            Modifier.padding(padding),
            bake,
            settings?.quiet ?: QuietHours(),
            rememberNow(1000),
            onDone = { act({ b -> "Erledigt. " + Alarms.nextText(b) }) { Alarms.done(a, id, it) } },
            onSnooze = { i ->
                act({ b ->
                    if (i >= SIDE) "${b.sides[i - SIDE].name} um ${Alarms.clock(b.sideStart(i - SIDE))}"
                    else "${b.plan.steps[i].name} um ${Alarms.clock(b.starts[i])}"
                }) { Alarms.snooze(a, id, i) }
            },
            onWait = { i, minutes ->
                act({ b -> "${b.plan.steps[i].wait?.name ?: "Wartezeit"} ${formatDuration(b.waitAfter(i))}, weiter um ${Alarms.clock(b.starts[i + 1])}" }) {
                    Alarms.setWait(a, id, i, minutes)
                }
            },
            onNow = { i -> act({ b -> "${b.plan.steps[i].name} jetzt – der Rest rückt nach" }) { Alarms.bringForward(a, id, i) } },
            onRemove = { if (bake.finished) scope.launch { Alarms.remove(a, id); onBack() } else confirmCancel = true },
            review = { ReviewSection(bake) },
            recipeUrl = recipeUrl,
        )
    }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Backvorgang abbrechen?") },
            text = { Text("Die Wecker für dieses Brot werden gelöscht.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    scope.launch { Alarms.remove(a, id); onBack() }
                }) { Text("Abbrechen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Weiterbacken") } },
        )
    }
}

/** Android share sheet with the link and a short German text. */
internal fun shareIntent(bake: Bake): Intent {
    val end = at(bake.end)
    val text = "Wir backen ${bake.recipeName} – fertig ${dayShort(end)} ${clockOf(end)} Uhr. " +
        "Plan und Wecker in Brot-Timer: ${BakeShare.link(bake)}"
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "Backvorgang: ${bake.recipeName}")
        .putExtra(Intent.EXTRA_TEXT, text)
    return Intent.createChooser(send, "Backvorgang teilen")
}

/** Stateless view of a running bake (also used by the screenshot test). */
@Composable
internal fun BakeContent(
    modifier: Modifier,
    bake: Bake,
    quiet: QuietHours,
    now: Long,
    onDone: (Int) -> Unit,
    onSnooze: (Int) -> Unit,
    onRemove: () -> Unit,
    onWait: (step: Int, minutes: Int) -> Unit = { _, _ -> },
    onNow: (Int) -> Unit = {},
    review: @Composable () -> Unit = {},
    recipeUrl: String? = null,
) {
    ContentColumn(modifier) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(BrotColors.Dark).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                recipeUrl?.let { url ->
                    val uri = LocalUriHandler.current
                    Text(
                        "Rezept in Mealie öffnen ↗",
                        color = Color(0xFFF2B583),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { runCatching { uri.openUri(url) } }.padding(vertical = 4.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (bake.finished) "Brot fertig seit" else "Brot fertig", color = Color(0xFFCDBBA8), fontSize = 12.sp)
                    val end = at(bake.end)
                    Text(
                        "${dayShort(end)} ${clockOf(end)}",
                        color = Color(0xFFF2B583),
                        fontFamily = Bricolage,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 24.sp,
                    )
                }
                OverviewBar(bake.toSchedule(ZoneId.systemDefault(), quiet), quiet, emptyList())
            }
            SideTasks(bake, now, onDone, onSnooze)
            CurrentStep(bake, now, onDone, onSnooze, onRemove, onWait, onNow)
            if (bake.finished) review()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Alle Schritte", style = MaterialTheme.typography.titleMedium)
                bake.plan.steps.forEachIndexed { i, s ->
                    val isDone = i < bake.done
                    val t = at(bake.starts[i])
                    bake.sides.indices.filter { bake.sides[it].before == i }.sortedBy { bake.sideStart(it) }.forEach { k ->
                        val sd = bake.sides[k]
                        val st = at(bake.sideStart(k))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                                Box(
                                    Modifier.size(14.dp).clip(CircleShape)
                                        .background(if (sd.done || isDone) BrotColors.Crust else Color(0xFFEADFCF)),
                                )
                            }
                            Text(
                                "${dayShort(st)} ${clockOf(st)}",
                                Modifier.width(76.dp),
                                color = BrotColors.Muted,
                                fontSize = 14.sp,
                            )
                            Column(Modifier.weight(1f)) {
                                Text("↳ ${sd.name}", color = if (sd.done || isDone) BrotColors.Muted else BrotColors.Dark, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("nebenbei, bis ${s.name}", fontSize = 12.sp, color = BrotColors.Muted)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier.size(22.dp).clip(CircleShape)
                                .background(if (isDone) BrotColors.Crust else Color(0xFFEADFCF)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isDone) Icon(Icons.Filled.Check, "erledigt", Modifier.size(14.dp), tint = Color.White)
                        }
                        Text(
                            "${dayShort(t)} ${clockOf(t)}",
                            Modifier.width(76.dp),
                            color = if (isDone) BrotColors.Muted else BrotColors.Dark,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = if (isDone) BrotColors.Muted else BrotColors.Dark, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            s.wait?.takeIf { i < bake.size - 1 }?.let {
                                Text("danach ${it.name} ${formatDuration(bake.waitAfter(i))}", fontSize = 12.sp, color = BrotColors.Muted)
                            }
                        }
                    }
                }
            }
            if (!bake.finished) {
                TextButton(onClick = onRemove) { Text("Backvorgang abbrechen", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun CurrentStep(
    bake: Bake,
    now: Long,
    onDone: (Int) -> Unit,
    onSnooze: (Int) -> Unit,
    onRemove: () -> Unit,
    onWait: (Int, Int) -> Unit,
    onNow: (Int) -> Unit,
) {
    Surface(shape = RoundedCornerShape(20.dp), color = Color.White, border = BorderStroke(1.dp, Color(0xFFEDE3D5))) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val i = bake.current
            if (bake.inOven) {
                Text("Im Ofen · raus um ${Alarms.clock(bake.end)}", color = BrotColors.Crust, fontWeight = FontWeight.SemiBold)
                BigCountdown(bake.end - now)
                Text(bake.plan.steps[bake.size - 1].name, fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                Button(onClick = { onDone(bake.size) }, modifier = Modifier.height(48.dp)) { Text("Ist raus") }
                Hint("Wenn die Zeit um ist, klingelt der Wecker: Brot aus dem Ofen.")
                return@Column
            }
            if (i == null) {
                Text("Fertig – guten Appetit!", fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                Text("Gut auskühlen lassen, bevor du anschneidest.", color = BrotColors.Muted)
                Button(onClick = onRemove) { Text("Backvorgang entfernen") }
                return@Column
            }
            val s = bake.plan.steps[i]
            val due = bake.starts[i] <= now
            val waiting = !due && i > 0 && bake.plan.steps[i - 1].wait != null
            when {
                due -> {
                    val late = ((now - bake.starts[i]) / 60_000).toInt()
                    Text(
                        if (late >= 1) "Jetzt dran · seit ${formatDuration(late)}" else "Jetzt dran",
                        color = BrotColors.Crust,
                        fontWeight = FontWeight.SemiBold,
                    )
                    StepTitle(bake, i)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { onDone(i) }, modifier = Modifier.height(48.dp)) { Text(Alarms.doneLabel(bake, i)) }
                        OutlinedButton(onClick = { onSnooze(i) }, modifier = Modifier.height(48.dp)) { Text("+${Alarms.SNOOZE_MINUTES} min") }
                    }
                    if (i == bake.size - 1) Hint("„Im Ofen“ startet die Backzeit ab jetzt – am Ende klingelt der Wecker zum Rausholen.")
                    else Hint("„Erledigt“ plant den Rest ab jetzt neu. „+${Alarms.SNOOZE_MINUTES} min“ schiebt diesen und alle folgenden Schritte.")
                }
                waiting -> RunningWait(bake, i - 1, now, onWait, onNow, onSnooze)
                else -> {
                    Text(
                        "Los geht’s um ${Alarms.clock(bake.starts[i])}",
                        color = BrotColors.Muted,
                        fontWeight = FontWeight.SemiBold,
                    )
                    BigCountdown(bake.starts[i] - now)
                    StepTitle(bake, i)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { onNow(i) }, modifier = Modifier.height(48.dp)) { Text("Jetzt anfangen") }
                        OutlinedButton(onClick = { onSnooze(i) }, modifier = Modifier.height(48.dp)) { Text("+${Alarms.SNOOZE_MINUTES} min") }
                    }
                    Hint("„Jetzt anfangen“ zieht den ganzen Plan nach vorn.")
                }
            }
        }
    }
}

/** Side tasks that are due or come up before the next step: each with its own buttons. */
@Composable
private fun SideTasks(bake: Bake, now: Long, onDone: (Int) -> Unit, onSnooze: (Int) -> Unit) {
    val next = bake.current?.let { bake.starts[it] } ?: return
    // Due ones, and the ones coming before the next step (or within the next hour).
    val shown = bake.openSides().filter { (_, t) -> t <= maxOf(next, now + 3_600_000L) }
    shown.forEach { (k, t) ->
        val sd = bake.sides[k]
        val step = bake.plan.steps[sd.before]
        val due = t <= now
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (due) Color(0xFFFFF4E8) else Color.White,
            border = BorderStroke(1.dp, if (due) BrotColors.Crust else Color(0xFFEDE3D5)),
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (due) "Nebenbei jetzt dran" else "Nebenbei um ${Alarms.clock(t)} · ${untilText(t, now)}",
                    color = if (due) BrotColors.Crust else BrotColors.Muted,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(sd.name, fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Text(
                    "${formatDuration(sd.active)} aktiv, danach ${sd.waitName.ifBlank { "warten" }} bis ${step.name} um ${Alarms.clock(bake.starts[sd.before])}",
                    color = BrotColors.Muted,
                )
                Ingredients(sd.ingredients)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onDone(SIDE + k) }, modifier = Modifier.height(48.dp)) { Text("Erledigt") }
                    if (due) {
                        OutlinedButton(onClick = { onSnooze(SIDE + k) }, modifier = Modifier.height(48.dp)) { Text("+${Alarms.SNOOZE_MINUTES} min") }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepTitle(bake: Bake, i: Int) {
    val s = bake.plan.steps[i]
    Text(s.name, fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
    Text(
        buildString {
            append("${formatDuration(s.active)} aktiv")
            s.wait?.takeIf { i < bake.size - 1 }?.let { append(", danach ${it.name} ${formatDuration(bake.waitAfter(i))}") }
        },
        color = BrotColors.Muted,
    )
    Ingredients(s.ingredients)
}

/** The ingredients of a step as a short list ("Was hinein kommt"). */
@Composable
internal fun Ingredients(lines: List<String>, label: String = "Zutaten") {
    if (lines.isEmpty()) return
    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF6EFE6)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 12.sp, color = BrotColors.Muted, fontWeight = FontWeight.SemiBold)
            lines.forEach { Text("· $it", fontSize = 15.sp) }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = BrotColors.Muted)

@Composable
private fun BigCountdown(millis: Long) = Text(
    countdown(millis),
    fontFamily = Bricolage,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 44.sp,
    color = BrotColors.Dark,
)

/** The wait after step [w] is running: countdown, progress, stretch or shorten it, or go on early. */
@Composable
private fun RunningWait(
    bake: Bake,
    w: Int,
    now: Long,
    onWait: (Int, Int) -> Unit,
    onNow: (Int) -> Unit,
    onSnooze: (Int) -> Unit,
) {
    val wait = bake.plan.steps[w].wait ?: return
    val next = w + 1
    val from = bake.waitStart(w)
    val to = bake.starts[next]
    val minutes = bake.waitAfter(w)
    val step = wait.step.coerceAtLeast(5)
    Text("Läuft: ${wait.name}", color = BrotColors.Crust, fontWeight = FontWeight.SemiBold)
    BigCountdown(to - now)
    LinearProgressIndicator(
        progress = { if (to > from) ((now - from).toFloat() / (to - from)).coerceIn(0f, 1f) else 1f },
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        color = BrotColors.Crust,
        trackColor = Color(0xFFEADFCF),
        drawStopIndicator = {},
    )
    if (wait.min != wait.max) {
        Text(
            "frühestens ${Alarms.clock(from + wait.min * 60_000L)} · spätestens ${Alarms.clock(from + wait.max * 60_000L)}",
            fontSize = 13.sp,
            color = BrotColors.Muted,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onWait(w, maxOf(wait.min, minutes - step)) },
                enabled = minutes > wait.min && to - step * 60_000L > now,
                modifier = Modifier.height(44.dp),
            ) { Text("−$step") }
            Text(
                formatDuration(minutes),
                Modifier.weight(1f),
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            OutlinedButton(
                onClick = { onWait(w, minOf(wait.max, minutes + step)) },
                enabled = minutes < wait.max,
                modifier = Modifier.height(44.dp),
            ) { Text("+$step") }
        }
    }
    Text(
        "Danach: ${bake.plan.steps[next].name} um ${Alarms.clock(to)}",
        fontFamily = Bricolage,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
    )
    Ingredients(bake.plan.steps[next].ingredients, "Schon bereitlegen")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = { onNow(next) }, modifier = Modifier.height(48.dp)) { Text("Schon so weit") }
        OutlinedButton(onClick = { onSnooze(next) }, modifier = Modifier.height(48.dp)) { Text("+${Alarms.SNOOZE_MINUTES} min") }
    }
    Hint("Der Teig ist früher so weit? „Schon so weit“ macht den nächsten Handgriff jetzt fällig, der Rest rückt nach.")
}

/** Card for the start page: recipe, next step and when. */
@Composable
internal fun BakeTile(bake: Bake, now: Long, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = BrotColors.Dark,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(bake.recipeName, color = BrotColors.Ground, fontWeight = FontWeight.SemiBold)
            val i = bake.current
            Text(
                if (bake.inOven) "Im Ofen · raus um ${Alarms.clock(bake.end)} (${untilText(bake.end, now)})"
                else if (i == null) "Fertig – guten Appetit!"
                else "${bake.plan.steps[i].name} · ${Alarms.clock(bake.starts[i])} (${untilText(bake.starts[i], now)})",
                color = Color(0xFFF2B583),
                fontSize = 14.sp,
            )
        }
    }
}

/** "Wie war's?" after baking: real wait times into the plan, and an entry with a note in Mealie. */
@Composable
private fun ReviewSection(bake: Bake) {
    val a = app()
    val scope = rememberCoroutineScope()
    val learned = remember(bake.id) { bake.actualWaits() }
    var take by remember(bake.id) { mutableStateOf(learned.filter { it.differs }.map { it.step }.toSet()) }
    var note by remember(bake.id) { mutableStateOf("") }
    var stars by remember(bake.id) { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    ReviewCard(
        learned, take, note, stars, busy, error, bake.reviewed,
        onTake = { step, on -> take = if (on) take + step else take - step },
        onNote = { note = it },
        onStars = { stars = it },
        onSave = {
            scope.launch {
                busy = true
                error = null
                try {
                    val recipe = a.mealie.recipe(bake.recipeSlug)
                    val chosen = learned.filter { it.step in take }
                    if (chosen.isNotEmpty()) {
                        val plan = recipe.usablePlan ?: bake.sourcePlan
                        if (plan != null) a.mealie.savePlan(recipe.slug, plan.learnFrom(chosen))
                    }
                    val at = java.time.Instant.ofEpochMilli(bake.end).toString()
                    a.mealie.markMade(recipe, "Gebacken mit Brot-Timer", reviewMessage(learned, note, stars), at)
                    a.bakes.update(bake.id) { it.copy(reviewed = true) }
                } catch (e: Exception) {
                    error = e.message ?: "Mealie hat nicht geantwortet."
                } finally {
                    busy = false
                }
            }
        },
    )
}

/** Text of the timeline entry: rating, note and how long the waits really took. */
internal fun reviewMessage(learned: List<de.kanonenwiese.brot.bake.ActualWait>, note: String, stars: Int): String = buildString {
    if (stars > 0) appendLine("★".repeat(stars) + "☆".repeat(5 - stars))
    note.trim().takeIf { it.isNotEmpty() }?.let { appendLine(it) }
    if (learned.isNotEmpty()) {
        if (isNotEmpty()) appendLine()
        append("Zeiten: ")
        append(
            learned.joinToString(", ") {
                if (it.actual == it.planned) "${it.name} ${formatDuration(it.actual)} (wie geplant)"
                else "${it.name} ${formatDuration(it.actual)} (geplant ${formatDuration(it.planned)})"
            },
        )
    }
}.trim()

@Composable
internal fun ReviewCard(
    learned: List<de.kanonenwiese.brot.bake.ActualWait>,
    take: Set<Int>,
    note: String,
    stars: Int,
    busy: Boolean,
    error: String?,
    reviewed: Boolean,
    onTake: (Int, Boolean) -> Unit,
    onNote: (String) -> Unit,
    onStars: (Int) -> Unit,
    onSave: () -> Unit,
) {
    Surface(shape = RoundedCornerShape(20.dp), color = Color.White, border = BorderStroke(1.dp, Color(0xFFEDE3D5))) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Wie war’s?", fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            if (reviewed) {
                Text("In Mealie eingetragen. Danke!", color = BrotColors.Muted)
                return@Column
            }
            if (learned.isNotEmpty()) {
                Text("So lange hat es wirklich gedauert:", color = BrotColors.Muted, fontSize = 14.sp)
                learned.forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(l.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (l.actual == l.planned) "${formatDuration(l.actual)}, wie geplant"
                                else "${formatDuration(l.actual)} statt ${formatDuration(l.planned)}",
                                fontSize = 13.sp,
                                color = if (l.differs) BrotColors.Crust else BrotColors.Muted,
                            )
                        }
                        if (l.actual != l.planned) {
                            Text("In den Plan", fontSize = 13.sp, color = BrotColors.Muted)
                            Checkbox(checked = l.step in take, onCheckedChange = { onTake(l.step, it) })
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..5).forEach { n ->
                    Text(
                        if (n <= stars) "★" else "☆",
                        fontSize = 30.sp,
                        color = BrotColors.Crust,
                        modifier = Modifier.clickable { onStars(if (stars == n) 0 else n) }.padding(2.dp),
                    )
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = onNote,
                label = { Text("Notiz") },
                placeholder = { Text("z. B. Kruste zu dunkel, nächstes Mal 10 min kürzer") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            Button(onClick = onSave, enabled = !busy) {
                Text(if (busy) "Wird eingetragen …" else if (take.isEmpty()) "In Mealie eintragen" else "Plan anpassen und eintragen")
            }
            Text(
                "Trägt den Backvorgang mit Notiz in Mealies Verlauf des Rezepts ein (wie „Gemacht“ in Mealie)" +
                    if (take.isEmpty()) "." else " und übernimmt die angehakten Zeiten als neue Idealzeit in den Backplan.",
                style = MaterialTheme.typography.bodySmall,
                color = BrotColors.Muted,
            )
        }
    }
}
