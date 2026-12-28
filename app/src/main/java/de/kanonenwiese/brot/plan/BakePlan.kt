package de.kanonenwiese.brot.plan

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Key in the Mealie recipe's `extras` that holds the plan (as a JSON string). */
const val PLAN_EXTRAS_KEY = "brot_timer"

/**
 * A waiting time after a hands-on step, in minutes. min == max means fixed.
 * `step` is the increment of the −/+ buttons in the planning view.
 */
@Serializable
data class Wait(
    val name: String,
    val min: Int,
    val ideal: Int,
    val max: Int,
    val step: Int = 15,
    /** Hands-on steps during the wait ("dabei 2× Dehnen und Falten"); null = none. */
    val folds: Folds? = null,
) {
    val fixed get() = min == max

    /**
     * Minutes after the wait's start at which the [folds] are due, for a wait of [minutes]. Evenly spread
     * unless [Folds.every] is set; folds that no longer fit are dropped.
     */
    fun foldOffsets(minutes: Int): List<Int> {
        val f = folds ?: return emptyList()
        if (f.count <= 0) return emptyList()
        val gap = if (f.every > 0) f.every else maxOf(5, (minutes / (f.count + 1) + 2) / 5 * 5)
        return (1..f.count).map { it * gap }.filter { it + f.active <= minutes }
    }
}

/**
 * Short hands-on steps during a wait, e.g. stretch and fold twice during the bulk fermentation.
 * [every] = minutes between them (and before the first); 0 = spread evenly over the wait.
 */
@Serializable
data class Folds(
    val count: Int,
    val name: String = "Dehnen und Falten",
    val every: Int = 0,
    /** Hands-on minutes of each; they count as part of the wait. */
    val active: Int = 2,
)

/** One hands-on step ("Teig kneten", 15 min) and the wait that follows it (none after the last step). */
@Serializable
data class PlanStep(
    val name: String,
    /** Hands-on time in minutes. */
    val active: Int,
    val wait: Wait? = null,
    /** Ingredients for this step, as Mealie shows them ("500 g Roggenmehl 1150"). */
    val ingredients: List<String> = emptyList(),
)

/** The bake plan of a recipe, stored in Mealie so it is the same for everyone. */
@Serializable
data class BakePlan(
    @SerialName("v") val version: Int = 1,
    val steps: List<PlanStep> = emptyList(),
) {
    /** Total time from the first step to the end of the last one, with min/ideal/max waits. */
    fun total(pick: (Wait) -> Int = Wait::ideal): Int = steps.sumOf { it.active + (it.wait?.let(pick) ?: 0) }

    val handsOn get() = steps.sumOf { it.active }

    /** German problems for the editor; empty = can be saved. */
    fun problems(): List<String> = buildList {
        if (steps.isEmpty()) add("Der Plan braucht mindestens einen Schritt.")
        steps.forEachIndexed { i, s ->
            val n = "Schritt ${i + 1}"
            if (s.name.isBlank()) add("$n: Name fehlt.")
            if (s.active < 0) add("$n: Die Dauer darf nicht negativ sein.")
            s.wait?.let { w ->
                if (w.name.isBlank()) add("$n: Name der Wartezeit fehlt.")
                if (w.min < 0) add("$n: Die Wartezeit darf nicht negativ sein.")
                if (w.min > w.ideal || w.ideal > w.max) add("$n: Die Wartezeit braucht min ≤ ideal ≤ max.")
                if (!w.fixed && w.step <= 0) add("$n: Die Schrittweite muss größer als 0 sein.")
                w.folds?.let { f ->
                    if (f.count < 1) add("$n: Mindestens einmal – oder die Zwischengriffe ausschalten.")
                    if (f.name.isBlank()) add("$n: Name der Zwischengriffe fehlt.")
                    if (f.count >= 1 && w.foldOffsets(w.min).size < f.count) {
                        add("$n: ${f.count}× ${f.name} passen nicht in die kürzeste Wartezeit.")
                    }
                }
            }
        }
    }

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        /** Null if there is no plan or it cannot be read. */
        fun fromJson(text: String?): BakePlan? =
            text?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() }
    }
}
