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
) {
    val fixed get() = min == max
}

/** One hands-on step ("Teig kneten", 15 min) and the wait that follows it (none after the last step). */
@Serializable
data class PlanStep(
    val name: String,
    /** Hands-on time in minutes. */
    val active: Int,
    val wait: Wait? = null,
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
