package de.kanonenwiese.brot.ui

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
            onSnooze = { i -> act({ b -> "${b.plan.steps[i].name} um ${Alarms.clock(b.starts[i])}" }) { Alarms.snooze(a, id, i) } },
            onWait = { i, minutes ->
                act({ b -> "${b.plan.steps[i].wait?.name ?: "Wartezeit"} ${formatDuration(b.waitAfter(i))}, weiter um ${Alarms.clock(b.starts[i + 1])}" }) {
                    Alarms.setWait(a, id, i, minutes)
                }
            },
            onNow = { i -> act({ b -> "${b.plan.steps[i].name} jetzt – der Rest rückt nach" }) { Alarms.bringForward(a, id, i) } },
            onRemove = { if (bake.finished) scope.launch { Alarms.remove(a, id); onBack() } else confirmCancel = true },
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
            CurrentStep(bake, now, onDone, onSnooze, onRemove, onWait, onNow)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Alle Schritte", style = MaterialTheme.typography.titleMedium)
                bake.plan.steps.forEachIndexed { i, s ->
                    val isDone = i < bake.done
                    val t = at(bake.starts[i])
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
                        Button(onClick = { onDone(i) }, modifier = Modifier.height(48.dp)) { Text("Erledigt") }
                        OutlinedButton(onClick = { onSnooze(i) }, modifier = Modifier.height(48.dp)) { Text("+${Alarms.SNOOZE_MINUTES} min") }
                    }
                    Hint("„Erledigt“ plant den Rest ab jetzt neu. „+${Alarms.SNOOZE_MINUTES} min“ schiebt diesen und alle folgenden Schritte.")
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
                if (i == null) "Fertig – guten Appetit!"
                else "${bake.plan.steps[i].name} · ${Alarms.clock(bake.starts[i])} (${untilText(bake.starts[i], now)})",
                color = Color(0xFFF2B583),
                fontSize = 14.sp,
            )
        }
    }
}
