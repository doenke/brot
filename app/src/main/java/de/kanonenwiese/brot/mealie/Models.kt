package de.kanonenwiese.brot.mealie

import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.PLAN_EXTRAS_KEY
import de.kanonenwiese.brot.plan.SourceStep
import de.kanonenwiese.brot.plan.planFromMealie
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class Label(val name: String = "", val slug: String = "")

@Serializable
data class RecipeSummary(
    val id: String,
    val slug: String,
    val name: String,
    val description: String? = null,
    /** Image key; null = the recipe has no picture. */
    val image: String? = null,
    val totalTime: String? = null,
    val tags: List<Label> = emptyList(),
    val recipeCategory: List<Label> = emptyList(),
)

/** A tag or category. */
@Serializable
data class Organizer(val id: String, val name: String = "", val slug: String = "")

@Serializable
data class OrganizerPage(val items: List<Organizer> = emptyList())

@Serializable
data class RecipePage(
    val items: List<RecipeSummary> = emptyList(),
    val page: Int = 1,
    @SerialName("total_pages") val totalPages: Int = 1,
)

@Serializable
data class Instruction(
    val title: String? = null,
    val text: String = "",
    /** Time Mealie has for this step (newer Mealie versions). */
    val durationSeconds: Int? = null,
    /** Ingredients linked to this step in Mealie. */
    val ingredientReferences: List<IngredientReference> = emptyList(),
) {
    val minutes: Int? get() = durationSeconds?.takeIf { it > 0 }?.let { (it + 59) / 60 }
}

@Serializable
data class IngredientReference(val referenceId: String? = null)

@Serializable
data class Ingredient(val display: String? = null, val note: String? = null, val referenceId: String? = null) {
    val line get() = (display ?: note ?: "").trim()
}

@Serializable
data class Recipe(
    val id: String,
    val slug: String,
    val name: String,
    val description: String? = null,
    val image: String? = null,
    val totalTime: String? = null,
    val recipeYield: String? = null,
    val recipeIngredient: List<Ingredient> = emptyList(),
    val recipeInstructions: List<Instruction> = emptyList(),
    /** Free key/value pairs; Mealie stores the values as text. */
    val extras: JsonObject? = null,
) {
    fun extra(key: String): String? = when (val v = extras?.get(key)) {
        null, JsonNull -> null
        is JsonPrimitive -> v.contentOrNull
        else -> v.toString()
    }

    val plan: BakePlan? get() = BakePlan.fromJson(extra(PLAN_EXTRAS_KEY))

    /** Plan derived from the step times in Mealie (null if the steps have none). */
    val mealiePlan: BakePlan? get() = planFromMealie(sourceSteps)

    val sourceSteps: List<SourceStep> get() {
        val byRef = recipeIngredient.filter { it.referenceId != null && it.line.isNotEmpty() }.associateBy { it.referenceId }
        return recipeInstructions.map { ins ->
            SourceStep(ins.title, ins.text, ins.minutes, ins.ingredientReferences.mapNotNull { byRef[it.referenceId]?.line }.distinct())
        }
    }

    /** All ingredient lines, for picking the ones of a step. */
    val ingredientLines: List<String> get() = recipeIngredient.map { it.line }.filter { it.isNotEmpty() }.distinct()

    /** The saved plan, else the one from Mealie's step times. */
    val usablePlan: BakePlan? get() = plan ?: mealiePlan?.takeIf { it.problems().isEmpty() }

    /** True if there is text under the key that is not a readable plan (shown as a warning, never overwritten silently). */
    val planUnreadable: Boolean get() = extra(PLAN_EXTRAS_KEY)?.isNotBlank() == true && plan == null
}

/** All extras of the recipe as text, with the plan set (or removed with null). */
fun Recipe.extrasWithPlan(plan: BakePlan?): Map<String, String> {
    val others = extras.orEmpty().filterKeys { it != PLAN_EXTRAS_KEY }.mapValues { (_, v) ->
        when (v) {
            is JsonPrimitive -> v.contentOrNull ?: ""
            else -> v.toString()
        }
    }
    return if (plan == null) others else others + (PLAN_EXTRAS_KEY to plan.toJson())
}

private fun JsonObject?.orEmpty(): Map<String, JsonElement> = this ?: emptyMap()
