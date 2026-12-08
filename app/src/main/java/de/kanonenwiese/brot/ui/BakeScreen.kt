package de.kanonenwiese.brot.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.IconButton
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

/** Current time, refreshed every 20 seconds. */
@Composable
internal fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(20_000)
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

@Composable
fun BakeScreen(id: String, onBack: () -> Unit) {
    val a = app()
    val bakes by a.bakes.bakes.collectAsState()
    val settings by a.settings.settings.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var confirmCancel by remember { mutableStateOf(false) }
    val bake = bakes.firstOrNull { it.id == id }

    val context = LocalContext.current
    Scaffold(topBar = {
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
            rememberNow(),
            onDone = { scope.launch { Alarms.done(a, id, it) } },
            onSnooze = { scope.launch { Alarms.snooze(a, id, it) } },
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
            CurrentStep(bake, now, onDone, onSnooze, onRemove)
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
private fun CurrentStep(bake: Bake, now: Long, onDone: (Int) -> Unit, onSnooze: (Int) -> Unit, onRemove: () -> Unit) {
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
            Text(
                if (due) "Jetzt dran" else "Als Nächstes um ${Alarms.clock(bake.starts[i])} (${untilText(bake.starts[i], now)})",
                color = if (due) BrotColors.Crust else BrotColors.Muted,
                fontWeight = FontWeight.SemiBold,
            )
            Text(s.name, fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
            Text(
                buildString {
                    append("${formatDuration(s.active)} aktiv")
                    s.wait?.takeIf { i < bake.size - 1 }?.let { append(", danach ${it.name} ${formatDuration(bake.waitAfter(i))}") }
                },
                color = BrotColors.Muted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { onDone(i) }, modifier = Modifier.height(48.dp)) { Text("Erledigt") }
                OutlinedButton(onClick = { onSnooze(i) }, modifier = Modifier.height(48.dp)) { Text("+${Alarms.SNOOZE_MINUTES} min") }
            }
            Text(
                "„Erledigt“ plant den Rest ab jetzt neu. „+${Alarms.SNOOZE_MINUTES} min“ schiebt diesen und alle folgenden Schritte.",
                style = MaterialTheme.typography.bodySmall,
                color = BrotColors.Muted,
            )
        }
    }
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
