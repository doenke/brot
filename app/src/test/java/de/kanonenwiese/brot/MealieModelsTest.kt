package de.kanonenwiese.brot

import de.kanonenwiese.brot.mealie.MealieClient
import de.kanonenwiese.brot.mealie.Recipe
import de.kanonenwiese.brot.mealie.RecipePage
import de.kanonenwiese.brot.mealie.extrasWithPlan
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.PlanStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.serialization.builtins.serializer
import org.junit.Test

class MealieModelsTest {
    private val json = MealieClient.json

    @Test
    fun readsRecipePage() {
        val page = json.decodeFromString<RecipePage>(
            """{"page":1,"per_page":100,"total":1,"total_pages":1,"items":[
              {"id":"a1","slug":"roggenmischbrot","name":"Roggenmischbrot","image":"x1","totalTime":null,
               "tags":[{"id":"t","name":"Brot","slug":"brot"}],"recipeCategory":[],"rating":5}]}""",
        )
        assertEquals("Roggenmischbrot", page.items.single().name)
        assertEquals("brot", page.items.single().tags.single().slug)
    }

    @Test
    fun readsPlanFromExtras() {
        val planJson = BakePlan(steps = listOf(PlanStep("Kneten", 15))).toJson()
        val recipe = json.decodeFromString<Recipe>(
            """{"id":"a1","slug":"brot","name":"Brot",
              "recipeInstructions":[{"id":"i1","title":"","text":"Alles mischen."}],
              "recipeIngredient":[{"display":"500 g Mehl","note":""}],
              "extras":{"brot_timer":${json.encodeToString(String.serializer(), planJson)},"andere":"bleibt"}}""",
        )
        assertEquals("Kneten", recipe.plan?.steps?.single()?.name)
        assertFalse(recipe.planUnreadable)
        assertEquals("500 g Mehl", recipe.recipeIngredient.single().line)

        val removed = recipe.extrasWithPlan(null)
        assertEquals(mapOf("andere" to "bleibt"), removed)
        val replaced = recipe.extrasWithPlan(BakePlan(steps = listOf(PlanStep("Backen", 45))))
        assertEquals("bleibt", replaced["andere"])
        assertEquals("Backen", BakePlan.fromJson(replaced["brot_timer"])?.steps?.single()?.name)
    }

    @Test
    fun noOrBrokenPlan() {
        val none = json.decodeFromString<Recipe>("""{"id":"a","slug":"a","name":"A","extras":null}""")
        assertNull(none.plan)
        assertFalse(none.planUnreadable)
        val broken = json.decodeFromString<Recipe>("""{"id":"a","slug":"a","name":"A","extras":{"brot_timer":"kaputt"}}""")
        assertNull(broken.plan)
        assertTrue(broken.planUnreadable)
    }
}
