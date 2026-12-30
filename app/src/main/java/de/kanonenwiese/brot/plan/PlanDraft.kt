package de.kanonenwiese.brot.plan

/** Editable form of a side task ("Quellstück ansetzen", 8–16 h before the step it belongs to). */
data class SideDraft(
    val key: Long,
    val name: String = "",
    val active: String = "",
    /** What happens until the step starts, e.g. "Quellstück zieht". */
    val waitName: String = "",
    val waitMin: String = "",
    val waitIdeal: String = "",
    val waitMax: String = "",
    val waitStep: String = "15",
    val ingredients: List<String> = emptyList(),
)

/** Editable form of a step: everything as typed text, converted to a [PlanStep] on save. */
data class StepDraft(
    val key: Long,
    val name: String = "",
    val active: String = "",
    val hasWait: Boolean = false,
    val waitName: String = "",
    val waitMin: String = "",
    val waitIdeal: String = "",
    val waitMax: String = "",
    val waitStep: String = "15",
    val hasFolds: Boolean = false,
    val foldCount: String = "2",
    val foldName: String = "Dehnen und Falten",
    /** Empty = spread evenly. */
    val foldEvery: String = "",
    val foldActive: String = "2",
    val ingredients: List<String> = emptyList(),
    val before: List<SideDraft> = emptyList(),
)

object PlanDraft {
    private var nextKey = 1L
    fun newKey() = nextKey++

    fun from(plan: BakePlan?): List<StepDraft> = plan?.steps.orEmpty().map { s ->
        StepDraft(
            key = newKey(),
            name = s.name,
            active = editDuration(s.active),
            hasWait = s.wait != null,
            waitName = s.wait?.name.orEmpty(),
            waitMin = s.wait?.let { editDuration(it.min) }.orEmpty(),
            waitIdeal = s.wait?.let { editDuration(it.ideal) }.orEmpty(),
            waitMax = s.wait?.let { editDuration(it.max) }.orEmpty(),
            waitStep = s.wait?.step?.toString() ?: "15",
            hasFolds = s.wait?.folds != null,
            foldCount = s.wait?.folds?.count?.toString() ?: "2",
            foldName = s.wait?.folds?.name ?: "Dehnen und Falten",
            foldEvery = s.wait?.folds?.every?.takeIf { it > 0 }?.let(::editDuration).orEmpty(),
            foldActive = s.wait?.folds?.active?.let(::editDuration) ?: "2",
            ingredients = s.ingredients,
            before = s.before.map { t ->
                SideDraft(
                    key = newKey(),
                    name = t.name,
                    active = editDuration(t.active),
                    waitName = t.wait.name,
                    waitMin = editDuration(t.wait.min),
                    waitIdeal = editDuration(t.wait.ideal),
                    waitMax = editDuration(t.wait.max),
                    waitStep = t.wait.step.toString(),
                    ingredients = t.ingredients,
                )
            },
        )
    }

    /**
     * One step per Mealie instruction as a starting point: name from the title or the first words of the text,
     * times from Mealie's step times where set (see [planFromMealie]).
     */
    fun fromInstructions(instructions: List<SourceStep>): List<StepDraft> =
        from(BakePlan(steps = instructions.mapIndexed { i, s -> stepFromMealie(s, last = i == instructions.lastIndex) }))

    /** The first sentence of an instruction as the step's name, in full (no length limit). */
    internal fun shortName(text: String): String =
        text.trim().split(Regex("""(?<=[.!?])\s|\n""")).firstOrNull().orEmpty().trim().trimEnd('.')

    /** The plan, or the German problems that prevent saving. */
    fun toPlan(drafts: List<StepDraft>): Pair<BakePlan?, List<String>> {
        val problems = mutableListOf<String>()
        val steps = drafts.mapIndexed { i, d ->
            val n = "Schritt ${i + 1}"
            val active = parseDuration(d.active)
            if (active == null) problems += "$n: Dauer „${d.active}“ verstehe ich nicht (z. B. 15, 1:30 oder 2h)."
            val wait = if (!d.hasWait) {
                null
            } else {
                val ideal = parseDuration(d.waitIdeal)
                if (ideal == null) problems += "$n: Die ideale Wartezeit fehlt oder ist unverständlich."
                // Empty min/max = fixed at the ideal time.
                val min = if (d.waitMin.isBlank()) ideal else parseDuration(d.waitMin).also {
                    if (it == null) problems += "$n: Minimum „${d.waitMin}“ verstehe ich nicht."
                }
                val max = if (d.waitMax.isBlank()) ideal else parseDuration(d.waitMax).also {
                    if (it == null) problems += "$n: Maximum „${d.waitMax}“ verstehe ich nicht."
                }
                val step = d.waitStep.trim().ifEmpty { "15" }.let(::parseDuration)
                if (step == null) problems += "$n: Schrittweite „${d.waitStep}“ verstehe ich nicht."
                val folds = if (!d.hasFolds) null else {
                    val count = d.foldCount.trim().toIntOrNull()
                    if (count == null) problems += "$n: Wie oft „${d.foldName.trim()}“? „${d.foldCount}“ ist keine Zahl."
                    val every = if (d.foldEvery.isBlank()) 0 else parseDuration(d.foldEvery).also {
                        if (it == null) problems += "$n: Abstand „${d.foldEvery}“ verstehe ich nicht."
                    }
                    val active = d.foldActive.trim().ifEmpty { "2" }.let(::parseDuration)
                    if (active == null) problems += "$n: Dauer „${d.foldActive}“ der Zwischengriffe verstehe ich nicht."
                    Folds(count ?: 1, d.foldName.trim(), every ?: 0, active ?: 2)
                }
                Wait(d.waitName.trim(), min ?: 0, ideal ?: 0, max ?: 0, step ?: 15, folds)
            }
            val before = d.before.mapIndexed { k, t ->
                val m = "$n, vorher ${k + 1}"
                val a = parseDuration(t.active)
                if (a == null) problems += "$m: Dauer „${t.active}“ verstehe ich nicht (z. B. 15, 1:30 oder 2h)."
                val ideal = parseDuration(t.waitIdeal)
                if (ideal == null) problems += "$m: Der ideale Abstand fehlt oder ist unverständlich."
                val min = if (t.waitMin.isBlank()) ideal else parseDuration(t.waitMin).also {
                    if (it == null) problems += "$m: Minimum „${t.waitMin}“ verstehe ich nicht."
                }
                val max = if (t.waitMax.isBlank()) ideal else parseDuration(t.waitMax).also {
                    if (it == null) problems += "$m: Maximum „${t.waitMax}“ verstehe ich nicht."
                }
                val step = t.waitStep.trim().ifEmpty { "15" }.let(::parseDuration)
                if (step == null) problems += "$m: Schrittweite „${t.waitStep}“ verstehe ich nicht."
                SideTask(t.name.trim(), a ?: 0, Wait(t.waitName.trim(), min ?: 0, ideal ?: 0, max ?: 0, step ?: 15), t.ingredients)
            }
            PlanStep(d.name.trim(), active ?: 0, wait, d.ingredients, before)
        }
        // The last step has nothing to wait for.
        val plan = BakePlan(steps = steps.mapIndexed { i, s -> if (i == steps.lastIndex) s.copy(wait = null) else s })
        problems += plan.problems()
        return (if (problems.isEmpty()) plan else null) to problems.distinct()
    }
}
