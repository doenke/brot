package de.kanonenwiese.brot.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.kanonenwiese.brot.alarm.Alarms
import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.bake.BakeShare
import de.kanonenwiese.brot.bake.SharedBake
import de.kanonenwiese.brot.plan.clockOf
import de.kanonenwiese.brot.plan.dayShort
import de.kanonenwiese.brot.ui.theme.BrotColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** A share link was opened: show the bake and take it over (or update the copy already here). */
@Composable
fun ImportScreen(link: String, onBack: () -> Unit, onImported: (String) -> Unit) {
    val a = app()
    val shared = remember(link) { BakeShare.decode(link) }
    val bakes by a.bakes.bakes.collectAsState()
    val scope = rememberCoroutineScope()
    val existing = shared?.let { s -> bakes.firstOrNull { it.shareId == s.id } }
    val take = { scope.launch { onImported(Alarms.import(a, shared!!).id) } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { take() }

    Scaffold(topBar = { BrotTopBar("Geteilter Backvorgang", onBack = onBack) }) { padding ->
        if (shared == null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text("Dieser Link enthält keinen Backvorgang, den Brot-Timer lesen kann.", color = MaterialTheme.colorScheme.error)
            }
            return@Scaffold
        }
        ImportContent(Modifier.padding(padding), shared, existing) {
            if (Build.VERSION.SDK_INT >= 33 &&
                a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                take()
            }
        }
    }
}

@Composable
internal fun ImportContent(modifier: Modifier, shared: SharedBake, existing: Bake?, onTake: () -> Unit) {
    val zone = ZoneId.systemDefault()
    fun at(minutes: Long) = Instant.ofEpochSecond(minutes * 60).atZone(zone)
    ContentColumn(modifier) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(shared.name, style = MaterialTheme.typography.headlineMedium)
            val end = at(shared.starts.last()).plusMinutes(shared.plan.steps.last().active.toLong())
            Text(
                if (existing != null) "Diesen Backvorgang hast du schon. Übernehmen bringt deine Zeiten auf den Stand aus dem Link."
                else "Jemand hat diesen Backvorgang mit dir geteilt. Übernimmst du ihn, klingeln die Wecker auch bei dir.",
                color = BrotColors.Muted,
            )
            BrotCard(title = "Fertig ${dayShort(end)} ${clockOf(end)}") {
                shared.plan.steps.forEachIndexed { i, s ->
                    val t = at(shared.starts[i])
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("${dayShort(t)} ${clockOf(t)}", Modifier.width(76.dp), fontWeight = FontWeight.SemiBold,
                            color = if (i < shared.done) BrotColors.Muted else BrotColors.Dark)
                        Text(if (i < shared.done) "${s.name} (erledigt)" else s.name, Modifier.weight(1f),
                            color = if (i < shared.done) BrotColors.Muted else BrotColors.Dark)
                    }
                }
            }
            Button(onClick = onTake, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) {
                Text(if (existing != null) "Zeiten übernehmen" else "Übernehmen und Wecker stellen")
            }
        }
    }
}
