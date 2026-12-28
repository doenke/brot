package de.kanonenwiese.brot.plan

/** A Mealie instruction as the plan needs it: title, text and the step's time from Mealie (minutes, if set). */
data class SourceStep(val title: String?, val text: String, val minutes: Int?, val ingredients: List<String> = emptyList())

/** Short steps up to this length count as hands-on time; longer ones mostly as waiting. */
private const val HANDS_ON_MAX = 20

/** Hands-on time assumed for a long step (the rest of its time is the wait). */
private const val HANDS_ON_DEFAULT = 10

/**
 * Plan from the times Mealie has per step, or null if no step has a time. A short step is hands-on time;
 * a long one is [HANDS_ON_DEFAULT] minutes of work and the rest waiting. The last step keeps its whole time
 * as hands-on time (usually baking), so the plan ends when the bread is done. A range in the text
 * ("2–3 Stunden") that fits the time becomes the wait's min/max.
 */
fun planFromMealie(steps: List<SourceStep>): BakePlan? {
    if (steps.none { it.minutes != null }) return null
    return BakePlan(steps = steps.mapIndexed { i, s -> stepFromMealie(s, last = i == steps.lastIndex) })
}

internal fun stepFromMealie(s: SourceStep, last: Boolean): PlanStep = stepTimesFromMealie(s, last).copy(ingredients = s.ingredients)

private fun stepTimesFromMealie(s: SourceStep, last: Boolean): PlanStep {
    val name = s.title?.takeIf { it.isNotBlank() } ?: PlanDraft.shortName(s.text)
    val m = s.minutes
    if (m == null) return PlanStep(name, HANDS_ON_DEFAULT)
    if (last || m <= HANDS_ON_MAX) return PlanStep(name, m)
    val wait = m - HANDS_ON_DEFAULT
    val range = rangeInText(s.text)?.takeIf { (lo, hi) -> wait in lo - HANDS_ON_DEFAULT..hi }
    val (min, max) = range?.let { (lo, hi) -> minOf(lo, wait) to maxOf(hi, wait) } ?: (wait to wait)
    val step = if (max - min >= 6 * 60) 30 else 15
    val folds = foldsInText(s.text)?.takeIf { f -> Wait("", min, min, min, folds = f).foldOffsets(min).size == f.count }
    return PlanStep(name, HANDS_ON_DEFAULT, Wait(waitName(s.text), min, wait, max, step, folds))
}

private val COUNT_WORDS = mapOf("ein" to 1, "zwei" to 2, "drei" to 3, "vier" to 4, "fünf" to 5, "sechs" to 6)

/**
 * "dabei 2x dehnen und falten", "dreimal falten", "4 × Stretch & Fold … alle 30 Minuten" → [Folds]; null if the
 * text mentions no repeated folding.
 */
internal fun foldsInText(text: String): Folds? {
    val t = text.lowercase()
    val count = Regex("""(\d+)\s*(?:x\b|×|mal\b)|\b(ein|zwei|drei|vier|fünf|sechs)mal\b""").findAll(t)
        .firstOrNull { m -> Regex("""falt|dehn|stretch|fold""").containsMatchIn(t.substring(m.range.first, minOf(t.length, m.range.last + 40))) }
        ?.let { m -> m.groupValues[1].toIntOrNull() ?: COUNT_WORDS[m.groupValues[2]] }
        ?.takeIf { it in 1..12 } ?: return null
    val every = Regex("""(?:alle|je|im abstand von)\s*(\d+)\s*(?:minuten|min)""").find(t)?.groupValues?.get(1)?.toInt() ?: 0
    val name = when {
        "dehn" in t && "falt" in t -> "Dehnen und Falten"
        "falt" in t -> "Falten"
        "dehn" in t -> "Dehnen"
        else -> "Stretch & Fold"
    }
    return Folds(count, name, every)
}

/** "2–3 Stunden", "2 bis 3 Std.", "45-60 Minuten" → minutes (lo, hi). */
internal fun rangeInText(text: String): Pair<Int, Int>? {
    val m = Regex("""(\d+(?:[.,]\d+)?)\s*(?:-|–|bis)\s*(\d+(?:[.,]\d+)?)\s*(stunden|stunde|std\.?|h\b|minuten|min\.?)""", RegexOption.IGNORE_CASE)
        .find(text) ?: return null
    val factor = if (m.groupValues[3].lowercase().startsWith("m")) 1.0 else 60.0
    fun n(s: String) = (s.replace(',', '.').toDouble() * factor).let { Math.round(it).toInt() }
    val lo = n(m.groupValues[1])
    val hi = n(m.groupValues[2])
    return if (lo < hi) lo to hi else null
}

private val WAIT_NAMES = listOf(
    "kühlschrank" to "Kühlschrankgare",
    "stockgare" to "Stockgare",
    "stückgare" to "Stückgare",
    "gärkorb" to "Stückgare",
    "backen" to "Backzeit",
    "ofen" to "Backzeit",
    "reifen" to "Reifezeit",
    "quellen" to "Quellzeit",
    "autolyse" to "Autolyse",
    "ruhen" to "Teigruhe",
    "gehen" to "Gare",
    "gare" to "Gare",
)

/** A fitting name for the wait from keywords in the text, else "Wartezeit". */
internal fun waitName(text: String): String {
    val t = text.lowercase()
    return WAIT_NAMES.firstOrNull { (k, _) -> k in t }?.second ?: "Wartezeit"
}
