package de.kanonenwiese.brot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import de.kanonenwiese.brot.mealie.MealieException
import de.kanonenwiese.brot.mealie.Recipe
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.formatDuration

@Composable
fun RecipeScreen(slug: String, onBack: () -> Unit, onEditPlan: () -> Unit, onPlan: () -> Unit) {
    val repo = app().mealie
    var recipe by remember { mutableStateOf(repo.cachedRecipe(slug)) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }

    // Reload when coming back from the editor.
    LifecycleResumeEffect(slug) {
        reload++
        onPauseOrDispose {}
    }
    LaunchedEffect(slug, reload) {
        if (reload == 0) return@LaunchedEffect
        try {
            recipe = repo.recipe(slug)
            error = null
        } catch (e: MealieException) {
            error = e.message
        }
    }

    Scaffold(topBar = { BrotTopBar(recipe?.name ?: "Rezept", onBack = onBack) }) { padding ->
        val r = recipe
        if (r == null) {
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error) else CircularProgressIndicator()
            }
            return@Scaffold
        }
        ContentColumn(Modifier.padding(padding)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (r.image != null) {
                    RecipeImage(r.id, true, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)))
                }
                Text(r.name, style = MaterialTheme.typography.headlineMedium)
                r.description?.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                PlanCard(r, onEditPlan, onPlan)
            }
        }
    }
}

@Composable
private fun PlanCard(recipe: Recipe, onEditPlan: () -> Unit, onPlan: () -> Unit) {
    val plan = recipe.plan
    BrotCard(title = "Backplan") {
        when {
            recipe.planUnreadable -> {
                Text(
                    "Im Rezept steht ein Backplan, den diese Version nicht lesen kann. Beim Bearbeiten wird er ersetzt.",
                    color = MaterialTheme.colorScheme.error,
                )
                OutlinedButton(onClick = onEditPlan) { Text("Neu anlegen") }
            }
            plan == null && recipe.usablePlan != null -> {
                Text(
                    "Noch kein eigener Backplan – dieser kommt aus den Zeiten der Schritte in Mealie. Lange Schritte " +
                        "zählen als 10 Minuten Arbeit plus Wartezeit. Zum Feinschliff (Spannen, Namen) als Backplan anlegen.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PlanSummary(recipe.usablePlan!!)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onPlan) { Text("Backen planen") }
                    OutlinedButton(onClick = onEditPlan) { Text("Backplan anlegen") }
                }
            }
            plan == null -> {
                Text(
                    "Für dieses Rezept gibt es noch keinen Backplan. Leg ihn einmal an – er wird im Rezept in Mealie " +
                        "gespeichert und gilt dann für alle.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onEditPlan) { Text("Backplan anlegen") }
            }
            else -> {
                PlanSummary(plan)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onPlan) { Text("Backen planen") }
                    OutlinedButton(onClick = onEditPlan) { Text("Plan bearbeiten") }
                }
            }
        }
    }
}

@Composable
fun PlanSummary(plan: BakePlan) {
    // Side tasks before the first step count to the total.
    val min = plan.total { it.min } + plan.leadIn { it.min }
    val max = plan.total { it.max } + plan.leadIn { it.max }
    Text(
        buildString {
            append("Gesamt ${formatDuration(plan.total() + plan.leadIn())}")
            if (min != max) append(" (${formatDuration(min)} bis ${formatDuration(max)})")
            append(" · Handgriffe ${formatDuration(plan.handsOn)}")
        },
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        plan.steps.forEachIndexed { i, step ->
            step.before.forEach { t ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("↳", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text("Nebenbei: ${t.name}")
                        Text(
                            "${waitRange(t.wait)} vor „${step.name}“",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(formatDuration(t.active), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${i + 1}.", fontWeight = FontWeight.SemiBold)
                Text(step.name, Modifier.weight(1f))
                Text(formatDuration(step.active), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            step.wait?.let { w ->
                Text(
                    "${w.name}: ${waitRange(w)}" + w.folds?.let { f -> ", dabei ${foldText(f)}" }.orEmpty(),
                    Modifier.padding(start = 24.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (i < plan.steps.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/** "2× Dehnen und Falten" / "3× Dehnen und Falten alle 30 min". */
fun foldText(f: de.kanonenwiese.brot.plan.Folds): String =
    "${f.count}× ${f.name}" + (if (f.every > 0) " alle ${formatDuration(f.every)}" else "")

fun waitRange(w: Wait): String =
    if (w.fixed) formatDuration(w.ideal)
    else "${formatDuration(w.min)} bis ${formatDuration(w.max)}, ideal ${formatDuration(w.ideal)}"
