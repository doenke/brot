package de.kanonenwiese.brot.ai

import de.kanonenwiese.brot.mealie.Recipe
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.Folds
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.SideTask
import de.kanonenwiese.brot.plan.Wait
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Prompt, output schema and parsing for [ClaudePlanner]; plain Kotlin so it can be tested without network. */
object PlanPrompt {
    val SYSTEM = """
        You turn a bread recipe into a bake plan for the app "Brot-Timer", which sets an alarm for every hands-on step.

        A plan is a list of hands-on steps in order. Each step has:
        - name: short German imperative-free label of what the baker does, e.g. "Vorteig ansetzen", "Hauptteig kneten", "Formen", "Backen".
        - active: hands-on minutes (time the baker is busy). Baking in the oven counts as active for the last step.
        - the wait after it (dough rests, ferments, proofs, cools): waitName (German, e.g. "Stockgare", "Stückgare",
          "Kühlschrankgare", "Vorteig reift", "Autolyse"), waitMin, waitIdeal, waitMax in minutes, and waitStep, the
          increment in minutes for adjusting it (15, or 30 for waits over 6 hours). If the recipe gives a range
          ("2–3 Stunden"), use it as min/max and pick a sensible ideal; if it gives one value, use a reasonable range
          around it only where bread baking allows it (long cold fermentation is flexible, an oven time is not), else
          min = ideal = max. No wait: all wait fields 0 and waitName "".
        - folds during that wait, when the recipe says to stretch and fold, coil fold or fold several times while
          the dough rests: foldCount (how often), foldName (German, e.g. "Dehnen und Falten"), foldEvery (minutes
          between folds, 0 to spread them evenly), foldActive (minutes each, usually 2). Otherwise foldCount 0,
          foldName "", foldEvery 0, foldActive 0. Do not write such folds as separate steps.
        - ingredients: the ingredient lines from the recipe's list that go into the dough in this step, copied
          exactly as written there (so the app can match them); empty when the step adds none.

        Merge recipe instructions that the baker does in one go into one step, and split an instruction that contains
        a long wait. The last step has no wait. Only describe what the recipe says; do not invent extra steps such as
        feeding the starter days before unless the recipe asks for it. The one exception is preheating, below.

        Side tasks: things the baker does in parallel to the main line, some time before a main step, go into
        sideTasks instead of steps, e.g. a soaker ("Quellstück ansetzen", 8–16 h before mixing the main dough), a
        scald ("Kochstück kochen", it must cool before mixing), a preferment that is made independently of the other
        steps, or preheating. Each side task has: name, active (hands-on minutes), beforeStep (0-based index in
        steps of the main step it is needed for), waitName (German, what happens until then, e.g. "Quellstück
        zieht", "Kochstück kühlt ab", "Ofen heizt vor"), waitMin, waitIdeal, waitMax (minutes from the end of the
        side task to the start of that step), waitStep, and ingredients (as for steps). Keep the main line to what
        happens to the dough itself, one after the other; a side task does not shorten any wait of the main line.
        When the first main step needs several things prepared (e.g. sourdough and soaker the evening before), the
        one on the critical path is the first main step and the others are side tasks before the next step.

        Preheating: the oven (often with a baking stone or Dutch oven) needs 45 to 60 minutes to heat up, so the
        plan must contain the side task "Ofen vorheizen" (active 2) before the baking step: waitName "Ofen heizt
        vor", waitMin 45, waitIdeal 50, waitMax 60, waitStep 5. If the recipe mentions preheating, use that and fix
        its time to these limits; if it does not, add the side task yourself. Do not write preheating as a step.

        Steam: when the bread is baked with steam (the recipe says "schwaden", "mit Dampf", water into the oven,
        ice cubes, a lid on the Dutch oven or similar), the steam has to be let out after 10 minutes. Then split
        baking into two consecutive steps without a wait between them: "Einschießen und mit Dampf backen" (active
        10) and "Dampf ablassen und fertig backen" (active = the rest of the baking time; mention lowering the
        temperature or removing the lid in the name if the recipe says so), so the baker gets an alarm for it.
        "Ofen vorheizen" then belongs to the first of the two.
    """.trimIndent()

    private val int = mapOf("type" to "integer")
    private val str = mapOf("type" to "string")
    private val fields = listOf(
        "name" to str, "active" to int,
        "waitName" to str, "waitMin" to int, "waitIdeal" to int, "waitMax" to int, "waitStep" to int,
        "foldCount" to int, "foldName" to str, "foldEvery" to int, "foldActive" to int,
        "ingredients" to mapOf("type" to "array", "items" to str),
    )

    private val sideFields = listOf(
        "name" to str, "active" to int, "beforeStep" to int,
        "waitName" to str, "waitMin" to int, "waitIdeal" to int, "waitMax" to int, "waitStep" to int,
        "ingredients" to mapOf("type" to "array", "items" to str),
    )

    private fun arrayOf(fields: List<Pair<String, Any>>) = mapOf(
        "type" to "array",
        "items" to mapOf(
            "type" to "object",
            "additionalProperties" to false,
            "required" to fields.map { it.first },
            "properties" to fields.toMap(),
        ),
    )

    /** JSON schema of the answer (flat fields keep it simple for structured outputs). */
    val schema: Map<String, Any> = mapOf(
        "type" to "object",
        "additionalProperties" to false,
        "required" to listOf("steps", "sideTasks"),
        "properties" to mapOf("steps" to arrayOf(fields), "sideTasks" to arrayOf(sideFields)),
    )

    fun recipeText(recipe: Recipe): String = buildString {
        appendLine("Rezept: ${recipe.name}")
        recipe.description?.takeIf { it.isNotBlank() }?.let { appendLine(it.trim()) }
        val ingredients = recipe.recipeIngredient.map { it.line }.filter { it.isNotEmpty() }
        if (ingredients.isNotEmpty()) {
            appendLine()
            appendLine("Zutaten:")
            ingredients.forEach { appendLine("- $it") }
        }
        appendLine()
        appendLine("Anleitung:")
        recipe.recipeInstructions.forEachIndexed { i, s ->
            val title = s.title?.takeIf { it.isNotBlank() }?.let { "$it: " }.orEmpty()
            val time = s.minutes?.let { " (in Mealie: $it min)" }.orEmpty()
            appendLine("${i + 1}. $title${s.text.trim()}$time")
        }
    }

    @Serializable
    private data class Answer(val steps: List<Step>, val sideTasks: List<Side> = emptyList())

    @Serializable
    private data class Side(
        val name: String,
        val active: Int,
        val beforeStep: Int,
        val waitName: String = "",
        val waitMin: Int = 0,
        val waitIdeal: Int = 0,
        val waitMax: Int = 0,
        val waitStep: Int = 15,
        val ingredients: List<String> = emptyList(),
    )

    @Serializable
    private data class Step(
        val name: String,
        val active: Int,
        val waitName: String = "",
        val waitMin: Int = 0,
        val waitIdeal: Int = 0,
        val waitMax: Int = 0,
        val waitStep: Int = 15,
        val foldCount: Int = 0,
        val foldName: String = "",
        val foldEvery: Int = 0,
        val foldActive: Int = 2,
        val ingredients: List<String> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true }

    /** The plan from Claude's JSON answer, null if it cannot be read or has no steps. */
    fun parse(text: String, recipeIngredients: List<String> = emptyList()): BakePlan? {
        val answer = runCatching { json.decodeFromString(Answer.serializer(), text) }.getOrNull() ?: return null
        if (answer.steps.isEmpty()) return null
        // Keep the recipe's own wording where Claude's line matches one (ignoring case and spaces).
        fun norm(x: String) = x.lowercase().replace(Regex("\\s+"), " ").trim()
        fun lines(raw: List<String>) = raw.map { it.trim() }.filter { it.isNotEmpty() }
            .map { line -> recipeIngredients.firstOrNull { norm(it) == norm(line) } ?: line }.distinct()
        val sides = answer.sideTasks.filter { it.name.isNotBlank() }.map { t ->
            val ideal = t.waitIdeal.coerceAtLeast(0)
            t.beforeStep.coerceIn(0, answer.steps.lastIndex) to SideTask(
                t.name.trim(), t.active.coerceAtLeast(0),
                Wait(t.waitName.trim(), t.waitMin.coerceIn(0, ideal), ideal, t.waitMax.coerceAtLeast(ideal), t.waitStep.takeIf { it > 0 } ?: 15),
                lines(t.ingredients),
            )
        }
        val steps = answer.steps.mapIndexed { i, s ->
            val last = i == answer.steps.lastIndex
            val ideal = s.waitIdeal.coerceAtLeast(0)
            val wait = if (last || ideal <= 0) null else {
                val min = s.waitMin.coerceIn(0, ideal)
                val max = s.waitMax.coerceAtLeast(ideal)
                val folds = if (s.foldCount > 0) {
                    Folds(s.foldCount, s.foldName.ifBlank { "Dehnen und Falten" }, s.foldEvery.coerceAtLeast(0), s.foldActive.coerceIn(1, 15))
                } else null
                Wait(s.waitName.ifBlank { "Wartezeit" }, min, ideal, max, s.waitStep.takeIf { it > 0 } ?: 15, folds)
                    // Folds Claude placed too tightly are dropped rather than making the plan invalid.
                    .let { w -> if (w.folds != null && w.foldOffsets(w.min).size < w.folds.count) w.copy(folds = null) else w }
            }
            PlanStep(
                s.name.trim().ifEmpty { "Schritt ${i + 1}" }, s.active.coerceAtLeast(0), wait, lines(s.ingredients),
                sides.filter { it.first == i }.map { it.second },
            )
        }
        return BakePlan(steps = steps)
    }
}
