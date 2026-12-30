package de.kanonenwiese.brot.ui

import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.size
import de.kanonenwiese.brot.ai.ClaudeException
import de.kanonenwiese.brot.ai.ClaudePlanner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.kanonenwiese.brot.mealie.MealieException
import de.kanonenwiese.brot.mealie.Recipe
import de.kanonenwiese.brot.plan.PlanDraft
import de.kanonenwiese.brot.plan.formatDuration
import de.kanonenwiese.brot.plan.StepDraft
import de.kanonenwiese.brot.plan.SideDraft
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch

@Composable
fun PlanEditorScreen(slug: String, onDone: () -> Unit) {
    val repo = app().mealie
    val scope = rememberCoroutineScope()
    var recipe by remember { mutableStateOf<Recipe?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    val drafts = remember { mutableStateListOf<StepDraft>() }
    var original by remember { mutableStateOf<List<StepDraft>>(emptyList()) }
    var problems by remember { mutableStateOf<List<String>>(emptyList()) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val settings by app().settings.settings.collectAsState(initial = null)
    val claudeKey = settings?.anthropicKey.orEmpty()
    var askClaude by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }
    var claudeBusy by remember { mutableStateOf(false) }
    var claudeError by remember { mutableStateOf<String?>(null) }

    fun runClaude() {
        val r = recipe ?: return
        claudeBusy = true
        claudeError = null
        scope.launch {
            try {
                val plan = ClaudePlanner.plan(claudeKey, r)
                drafts.clear()
                drafts.addAll(PlanDraft.from(plan))
                problems = plan.problems()
            } catch (e: ClaudeException) {
                claudeError = e.message
            } finally {
                claudeBusy = false
            }
        }
    }

    // New plan and a key stored: offer Claude once.
    LaunchedEffect(recipe, claudeKey) {
        val r = recipe ?: return@LaunchedEffect
        if (!asked && r.plan == null && claudeKey.isNotEmpty()) {
            asked = true
            askClaude = true
        }
    }

    // Always edit the current state from Mealie, not a cached copy.
    LaunchedEffect(slug) {
        try {
            val r = repo.recipe(slug)
            recipe = r
            drafts.clear()
            drafts.addAll(PlanDraft.from(r.plan))
            original = drafts.toList()
            // No own plan yet, but Mealie has step times: start from those (unsaved until "Speichern").
            if (r.plan == null && r.mealiePlan != null) drafts.addAll(PlanDraft.fromInstructions(r.sourceSteps))
        } catch (e: MealieException) {
            loadError = e.message
        }
    }

    val dirty = recipe != null && drafts.toList() != original
    BackHandler(enabled = dirty) { confirmLeave = true }

    fun save() {
        val (plan, found) = PlanDraft.toPlan(drafts)
        problems = found
        if (plan == null) return
        saving = true
        scope.launch {
            try {
                repo.savePlan(slug, plan)
                onDone()
            } catch (e: MealieException) {
                saveError = e.message
            } finally {
                saving = false
            }
        }
    }

    Scaffold(
        topBar = {
            BrotTopBar(
                "Backplan: ${recipe?.name ?: ""}",
                onBack = { if (dirty) confirmLeave = true else onDone() },
                actions = {
                    if (saving) {
                        CircularProgressIndicator(Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        TextButton(onClick = ::save, enabled = recipe != null) {
                            Text("Speichern", color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                },
            )
        },
    ) { padding ->
        val r = recipe
        if (r == null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                if (loadError != null) Text(loadError!!, color = MaterialTheme.colorScheme.error) else CircularProgressIndicator()
            }
            return@Scaffold
        }
        BoxWithConstraints(Modifier.padding(padding)) {
            // Tablet in landscape: editor left, Mealie's instructions right as a template.
            if (maxWidth >= 840.dp) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1.2f)) {
                        StepList(drafts, r, problems, saveError, showInstructions = false, onDelete = { confirmDelete = true }, claude = if (claudeKey.isEmpty()) null else ClaudeState(claudeBusy, claudeError, ::runClaude))
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),
                    ) { InstructionsCard(r) }
                }
            } else {
                StepList(drafts, r, problems, saveError, showInstructions = true, onDelete = { confirmDelete = true }, claude = if (claudeKey.isEmpty()) null else ClaudeState(claudeBusy, claudeError, ::runClaude))
            }
        }
    }

    if (askClaude) {
        AlertDialog(
            onDismissRequest = { askClaude = false },
            title = { Text("Backplan mit Claude erstellen?") },
            text = {
                Text(
                    "Claude liest Zutaten und Anleitung von „${recipe?.name}“ und schlägt einen Plan vor – mit Wartezeiten, " +
                        "Spannen und Zwischengriffen. Du prüfst ihn hier, bevor du speicherst. Dafür geht der Rezepttext an Anthropic.",
                )
            },
            confirmButton = { TextButton(onClick = { askClaude = false; runClaude() }) { Text("Mit Claude erstellen") } },
            dismissButton = { TextButton(onClick = { askClaude = false }) { Text("Selbst anlegen") } },
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Änderungen verwerfen?") },
            text = { Text("Der Plan ist noch nicht gespeichert.") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; onDone() }) { Text("Verwerfen") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Weiter bearbeiten") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Backplan löschen?") },
            text = { Text("Der Plan wird aus dem Rezept in Mealie entfernt – für alle.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    saving = true
                    scope.launch {
                        try {
                            repo.savePlan(slug, null)
                            onDone()
                        } catch (e: MealieException) {
                            saveError = e.message
                        } finally {
                            saving = false
                        }
                    }
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

/** Claude suggestion state for the editor (null in [StepList] = no key stored). */
internal data class ClaudeState(val busy: Boolean, val error: String?, val onRun: () -> Unit)

@Composable
internal fun StepList(
    drafts: MutableList<StepDraft>,
    recipe: Recipe,
    problems: List<String>,
    saveError: String?,
    showInstructions: Boolean,
    onDelete: () -> Unit,
    claude: ClaudeState? = null,
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showInstructions) item { InstructionsCard(recipe, collapsible = true) }
        claude?.let { c ->
            item {
                BrotCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (c.busy) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Claude liest das Rezept …", Modifier.weight(1f))
                        } else {
                            Text(
                                if (drafts.isEmpty()) "Plan von Claude vorschlagen lassen" else "Neuer Vorschlag ersetzt die Schritte unten",
                                Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = c.onRun) { Text("Mit Claude") }
                        }
                    }
                    c.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        if (problems.isNotEmpty() || saveError != null) {
            item {
                BrotCard {
                    (listOfNotNull(saveError) + problems).forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        if (drafts.isEmpty()) {
            item {
                BrotCard(title = "Neuer Backplan") {
                    Text(
                        "Leg die Handgriffe der Reihe nach an: was du tust, wie lange, und wie lange danach gewartet wird.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (recipe.recipeInstructions.isNotEmpty()) {
                        OutlinedButton(onClick = {
                            drafts.addAll(PlanDraft.fromInstructions(recipe.sourceSteps))
                        }) { Text("Aus den ${recipe.recipeInstructions.size} Mealie-Schritten vorbelegen") }
                    }
                }
            }
        }
        itemsIndexed(drafts, key = { _, d -> d.key }) { i, d ->
            StepEditor(
                index = i,
                draft = d,
                isLast = i == drafts.lastIndex,
                recipeIngredients = recipe.ingredientLines,
                onChange = { drafts[i] = it },
                onUp = { if (i > 0) drafts.add(i - 1, drafts.removeAt(i)) },
                onDown = { if (i < drafts.lastIndex) drafts.add(i + 1, drafts.removeAt(i)) },
                onRemove = { drafts.removeAt(i) },
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { drafts.add(StepDraft(key = PlanDraft.newKey())) }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Schritt hinzufügen", Modifier.padding(start = 8.dp))
                }
                if (recipe.plan != null || recipe.planUnreadable) {
                    TextButton(onClick = onDelete) { Text("Plan löschen", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun StepEditor(
    index: Int,
    draft: StepDraft,
    isLast: Boolean,
    recipeIngredients: List<String>,
    onChange: (StepDraft) -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRemove: () -> Unit,
) {
    BrotCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Schritt ${index + 1}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = onUp, enabled = index > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Nach oben") }
            IconButton(onClick = onDown, enabled = !isLast) { Icon(Icons.Filled.KeyboardArrowDown, "Nach unten") }
            IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, "Schritt löschen") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { onChange(draft.copy(name = it)) },
                label = { Text("Handgriff") },
                placeholder = { Text("z. B. Dehnen und falten") },
                // Wraps instead of scrolling sideways: suggested names can be longer than the field.
                minLines = 1,
                maxLines = 4,
                modifier = Modifier.weight(2f),
            )
            DurationField("Dauer", draft.active, Modifier.weight(1f)) { onChange(draft.copy(active = it)) }
        }
        IngredientPicker(recipeIngredients, draft.ingredients) { onChange(draft.copy(ingredients = it)) }
        SideEditors(draft, recipeIngredients, onChange)
        if (!isLast) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Danach warten", Modifier.weight(1f))
                Switch(checked = draft.hasWait, onCheckedChange = { onChange(draft.copy(hasWait = it)) })
            }
            if (draft.hasWait) {
                OutlinedTextField(
                    value = draft.waitName,
                    onValueChange = { onChange(draft.copy(waitName = it)) },
                    label = { Text("Wartezeit") },
                    placeholder = { Text("z. B. Stockgare") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DurationField("Min", draft.waitMin, Modifier.weight(1f)) { onChange(draft.copy(waitMin = it)) }
                    DurationField("Ideal", draft.waitIdeal, Modifier.weight(1f)) { onChange(draft.copy(waitIdeal = it)) }
                    DurationField("Max", draft.waitMax, Modifier.weight(1f)) { onChange(draft.copy(waitMax = it)) }
                    DurationField("−/+ um", draft.waitStep, Modifier.weight(1f)) { onChange(draft.copy(waitStep = it)) }
                }
                Text(
                    "Zeiten als 45, 1:30 oder 2h. Min und Max leer lassen = feste Wartezeit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Dabei Zwischengriffe", Modifier.weight(1f))
                    Switch(checked = draft.hasFolds, onCheckedChange = { onChange(draft.copy(hasFolds = it)) })
                }
                if (draft.hasFolds) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draft.foldCount,
                            onValueChange = { onChange(draft.copy(foldCount = it)) },
                            label = { Text("Wie oft") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = draft.foldName,
                            onValueChange = { onChange(draft.copy(foldName = it)) },
                            label = { Text("Handgriff") },
                            maxLines = 3,
                            modifier = Modifier.weight(3f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DurationField("Alle", draft.foldEvery, Modifier.weight(1f)) { onChange(draft.copy(foldEvery = it)) }
                        DurationField("Dauer", draft.foldActive, Modifier.weight(1f)) { onChange(draft.copy(foldActive = it)) }
                    }
                    Text(
                        "„Alle“ leer = gleichmäßig über die Wartezeit verteilt. Jeder Zwischengriff bekommt einen eigenen Wecker.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** "Vorher erledigen": side tasks of a step, each done some time before the step starts. */
@Composable
private fun SideEditors(draft: StepDraft, recipeIngredients: List<String>, onChange: (StepDraft) -> Unit) {
    fun update(k: Int, t: SideDraft) = onChange(draft.copy(before = draft.before.toMutableList().also { it[k] = t }))
    draft.before.forEachIndexed { k, t ->
        Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFF6EFE6)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Vorher nebenbei", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onChange(draft.copy(before = draft.before.filterIndexed { j, _ -> j != k })) }) {
                        Icon(Icons.Filled.Delete, "Nebenaufgabe löschen")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = t.name,
                        onValueChange = { update(k, t.copy(name = it)) },
                        label = { Text("Handgriff") },
                        placeholder = { Text("z. B. Quellstück ansetzen") },
                        minLines = 1,
                        maxLines = 4,
                        modifier = Modifier.weight(2f),
                    )
                    DurationField("Dauer", t.active, Modifier.weight(1f)) { update(k, t.copy(active = it)) }
                }
                OutlinedTextField(
                    value = t.waitName,
                    onValueChange = { update(k, t.copy(waitName = it)) },
                    label = { Text("Danach bis zu diesem Schritt") },
                    placeholder = { Text("z. B. Quellstück zieht, Ofen heizt vor") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DurationField("Min", t.waitMin, Modifier.weight(1f)) { update(k, t.copy(waitMin = it)) }
                    DurationField("Ideal", t.waitIdeal, Modifier.weight(1f)) { update(k, t.copy(waitIdeal = it)) }
                    DurationField("Max", t.waitMax, Modifier.weight(1f)) { update(k, t.copy(waitMax = it)) }
                    DurationField("−/+ um", t.waitStep, Modifier.weight(1f)) { update(k, t.copy(waitStep = it)) }
                }
                IngredientPicker(recipeIngredients, t.ingredients) { update(k, t.copy(ingredients = it)) }
            }
        }
    }
    TextButton(onClick = { onChange(draft.copy(before = draft.before + SideDraft(key = PlanDraft.newKey()))) }) {
        Text("+ Vorher erledigen (nebenbei)")
    }
}

@Composable
private fun DurationField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        modifier = modifier,
    )
}

@Composable
internal fun InstructionsCard(recipe: Recipe, collapsible: Boolean = false) {
    var open by remember { mutableStateOf(!collapsible) }
    BrotCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Aus Mealie", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (collapsible) {
                TextButton(onClick = { open = !open }) { Text(if (open) "Ausblenden" else "Anzeigen") }
            }
        }
        if (open) {
            if (recipe.recipeIngredient.isNotEmpty()) {
                Text("Zutaten", fontWeight = FontWeight.SemiBold)
                recipe.recipeIngredient.map { it.line }.filter { it.isNotBlank() }.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text("Anweisungen", fontWeight = FontWeight.SemiBold)
            if (recipe.recipeInstructions.isEmpty()) {
                Text("Keine Anweisungen im Rezept.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            recipe.recipeInstructions.forEachIndexed { i, ins ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val title = ins.title?.takeIf { it.isNotBlank() }
                    if (title != null) {
                        Text("${i + 1}. $title${ins.minutes?.let { " · " + formatDuration(it) }.orEmpty()}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(ins.text, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${i + 1}.", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text(ins.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            ins.minutes?.let { Text(formatDuration(it), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
            }
        }
    }
}

/** "Zutaten in diesem Schritt": chips of the recipe's ingredients, the chosen ones in recipe order. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IngredientPicker(all: List<String>, chosen: List<String>, onChange: (List<String>) -> Unit) {
    // Lines from an older recipe version (or from Claude) stay pickable until they are removed.
    val options = all + chosen.filter { it !in all }
    if (options.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { open = !open }, contentPadding = PaddingValues(0.dp)) {
            Text(
                when {
                    chosen.isEmpty() -> "Zutaten zuordnen"
                    chosen.size == 1 -> "Zutat: ${chosen[0]}"
                    else -> "${chosen.size} Zutaten"
                } + if (open) "  ▴" else "  ▾",
            )
        }
        if (open) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { line ->
                    val on = line in chosen
                    FilterChip(
                        selected = on,
                        onClick = { onChange(if (on) chosen - line else options.filter { it in chosen || it == line }) },
                        label = { Text(line) },
                    )
                }
            }
        } else if (chosen.size > 1) {
            Text(chosen.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
