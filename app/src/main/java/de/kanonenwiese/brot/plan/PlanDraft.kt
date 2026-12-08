package de.kanonenwiese.brot.plan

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
        )
    }

    /**
     * One step per Mealie instruction as a starting point: name from the title or the first words of the text,
     * times from Mealie's step times where set (see [planFromMealie]).
     */
    fun fromInstructions(instructions: List<SourceStep>): List<StepDraft> =
        from(BakePlan(steps = instructions.mapIndexed { i, s -> stepFromMealie(s, last = i == instructions.lastIndex) }))

    internal fun shortName(text: String): String {
        val first = text.trim().split(Regex("""(?<=[.!?])\s|\n""")).firstOrNull().orEmpty().trim().trimEnd('.')
        return if (first.length <= 40) first else first.take(40).substringBeforeLast(' ') + " …"
    }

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
                Wait(d.waitName.trim(), min ?: 0, ideal ?: 0, max ?: 0, step ?: 15)
            }
            PlanStep(d.name.trim(), active ?: 0, wait)
        }
        // The last step has nothing to wait for.
        val plan = BakePlan(steps = steps.mapIndexed { i, s -> if (i == steps.lastIndex) s.copy(wait = null) else s })
        problems += plan.problems()
        return (if (problems.isEmpty()) plan else null) to problems.distinct()
    }
}
