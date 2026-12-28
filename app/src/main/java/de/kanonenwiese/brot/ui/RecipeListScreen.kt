package de.kanonenwiese.brot.ui

import de.kanonenwiese.brot.ui.theme.BrotColors
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
import de.kanonenwiese.brot.alarm.AlarmCheck
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.TextButton
import de.kanonenwiese.brot.alarm.StarterAlarms
import de.kanonenwiese.brot.starter.Starter
import java.time.ZoneId
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.kanonenwiese.brot.mealie.MealieException
import de.kanonenwiese.brot.mealie.RecipeSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeListScreen(
    onSettings: () -> Unit,
    onRecipe: (String) -> Unit,
    onBake: (String) -> Unit,
    onStarter: (String?) -> Unit = {},
) {
    val app = app()
    val bakes by app.bakes.bakes.collectAsState()
    val starters by app.starters.starters.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val now = rememberNow()
    val settings by app.settings.settings.collectAsState(initial = null)
    var recipes by remember { mutableStateOf(app.mealie.lastList) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }

    val configured = settings?.mealieConfigured
    LaunchedEffect(configured, settings?.breadTag, reload) {
        if (configured != true) return@LaunchedEffect
        loading = true
        try {
            recipes = app.mealie.breadRecipes()
            error = null
        } catch (e: MealieException) {
            error = e.message
        } finally {
            loading = false
        }
    }

    val context = LocalContext.current
    var alarmProblem by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        alarmProblem = AlarmCheck.hasProblem(context)
        onPauseOrDispose { }
    }
    Scaffold(
        topBar = {
            BrotTopBar("Brot-Timer", actions = {
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Einstellungen") }
            })
        },
    ) { padding ->
        if (configured == false) {
            Column(
                Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Was backen wir?", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Verbinde zuerst dein Mealie, dann erscheinen hier deine Brotrezepte.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onSettings) { Text("Mealie verbinden") }
                if (alarmProblem && starters.isNotEmpty()) AlarmWarning(onSettings)
                // The starter reminder works without Mealie.
                Column(Modifier.widthIn(max = 720.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StarterSection(starters, now, onStarter, { id -> scope.launch { StarterAlarms.fed(app, id) } }) { id ->
                    scope.launch { StarterAlarms.inFridge(app, id) }
                }
                }
            }
            return@Scaffold
        }
        PullToRefreshBox(isRefreshing = loading, onRefresh = { reload++ }, modifier = Modifier.padding(padding)) {
            val shown = recipes.orEmpty().filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
            ContentColumn(maxWidth = 1200) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 320.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (alarmProblem) AlarmWarning(onSettings)
                            if (bakes.isNotEmpty()) {
                                Text("Im Ofen und in der Gare", style = MaterialTheme.typography.headlineSmall)
                                bakes.sortedBy { it.current?.let(it.starts::get) ?: Long.MAX_VALUE }
                                    .forEach { b -> BakeTile(b, now) { onBake(b.id) } }
                            }
                            StarterSection(starters, now, onStarter, { id -> scope.launch { StarterAlarms.fed(app, id) } }) { id ->
                    scope.launch { StarterAlarms.inFridge(app, id) }
                }
                            Text("Was backen wir?", style = MaterialTheme.typography.headlineLarge)
                            if ((recipes?.size ?: 0) > 6) {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                    placeholder = { Text("Rezept suchen") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            if (recipes?.isEmpty() == true) {
                                Text(
                                    "Keine Rezepte mit dem Tag oder der Kategorie „${settings?.breadTag}“ gefunden. " +
                                        "Vergib ihn in Mealie oder stell in den Einstellungen einen anderen ein.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    items(shown, key = { it.slug }) { RecipeTile(it) { onRecipe(it.slug) } }
                }
            }
        }
    }
}

@Composable
internal fun RecipeTile(recipe: RecipeSummary, onClick: () -> Unit) {
    BrotCard(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RecipeImage(recipe.id, recipe.image != null, Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.weight(1f)) {
                Text(recipe.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                recipe.description?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** "Sauerteig" heading, the starter cards and the button for a new one. */
@Composable
private fun StarterSection(
    starters: List<Starter>,
    now: Long,
    onStarter: (String?) -> Unit,
    onFed: (String) -> Unit,
    onFridge: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Sauerteig", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        TextButton(onClick = { onStarter(null) }) { Text(if (starters.isEmpty()) "Erinnerung anlegen" else "+ Sauerteig") }
    }
    if (starters.isEmpty()) {
        Text(
            "Erinnert dich alle paar Tage daran, den Sauerteig aufzufrischen. Mehrere Sauerteige gehen auch.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    starters.sortedBy { it.nextAlarm(0, ZoneId.systemDefault()) }.forEach { s ->
        StarterTile(s, now, onClick = { onStarter(s.id) }, onFed = { onFed(s.id) }, onFridge = { onFridge(s.id) })
    }
}

/** Something keeps alarms from ringing reliably: points to the check in the settings. */
@Composable
private fun AlarmWarning(onSettings: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFFBE9DC),
        border = BorderStroke(1.dp, BrotColors.Crust),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onSettings),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Wecker könnten ausfallen", fontWeight = FontWeight.SemiBold, color = BrotColors.CrustDark)
            Text("In den Einstellungen unter „Klingelt der Wecker?“ nachsehen und beheben.", fontSize = 13.sp)
        }
    }
}
