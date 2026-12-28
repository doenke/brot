package de.kanonenwiese.brot

import de.kanonenwiese.brot.mealie.Instruction
import de.kanonenwiese.brot.mealie.MealieClient
import de.kanonenwiese.brot.mealie.Recipe
import de.kanonenwiese.brot.plan.PlanDraft
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.SourceStep
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.planFromMealie
import de.kanonenwiese.brot.plan.rangeInText
import de.kanonenwiese.brot.plan.waitName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MealieStepsTest {
    @Test fun noTimesNoPlan() {
        assertNull(planFromMealie(listOf(SourceStep(null, "Kneten", null))))
    }

    @Test fun timesBecomeHandsOnAndWaits() {
        val plan = planFromMealie(
            listOf(
                SourceStep(null, "Roggenmehl, Wasser und Anstellgut verrühren und 12–16 Stunden reifen lassen.", 15 * 60),
                SourceStep("Hauptteig", "Alle Zutaten 8 Minuten kneten.", 8),
                SourceStep(null, "Im Gärkorb 2 bis 3 Std. gehen lassen.", 150),
                SourceStep(null, "Ofen vorheizen.", null),
                SourceStep(null, "Bei 250 °C backen.", 45),
            ),
        )!!
        assertEquals(
            PlanStep("Roggenmehl, Wasser und Anstellgut verrühren und 12–16 Stunden reifen lassen", 10, Wait("Reifezeit", 720, 890, 960)),
            plan.steps[0],
        )
        assertEquals(PlanStep("Hauptteig", 8), plan.steps[1])
        assertEquals(PlanStep("Im Gärkorb 2 bis 3 Std", 10, Wait("Stückgare", 120, 140, 180)), plan.steps[2])
        assertEquals(PlanStep("Ofen vorheizen", 10), plan.steps[3])
        // Last step: whole time is hands-on, the plan ends with the bread.
        assertEquals(PlanStep("Bei 250 °C backen", 45), plan.steps[4])
        assertEquals(emptyList<String>(), plan.problems())
    }

    @Test fun ranges() {
        assertEquals(720 to 960, rangeInText("12–16 Stunden reifen"))
        assertEquals(45 to 60, rangeInText("45-60 Minuten"))
        assertEquals(90 to 150, rangeInText("1,5 bis 2,5 h"))
        assertNull(rangeInText("2 Stunden"))
    }

    @Test fun names() {
        assertEquals("Kühlschrankgare", waitName("Über Nacht im Kühlschrank gehen lassen"))
        assertEquals("Wartezeit", waitName("Abkühlen"))
    }

    @Test fun durationFromMealieJson() {
        val r = MealieClient.json.decodeFromString(
            Recipe.serializer(),
            """{"id":"1","slug":"b","name":"B","recipeInstructions":[{"text":"a","durationSeconds":5400},{"text":"b"}]}""",
        )
        assertEquals(listOf(90, null), r.recipeInstructions.map(Instruction::minutes))
        assertEquals(2, PlanDraft.fromInstructions(r.sourceSteps).size)
        assertEquals(PlanStep("a", 10, Wait("Wartezeit", 80, 80, 80)), r.mealiePlan!!.steps[0])
    }

    @Test fun ingredientsFollowMealieReferences() {
        val r = de.kanonenwiese.brot.mealie.Recipe(
            id = "1", slug = "x", name = "X",
            recipeIngredient = listOf(
                de.kanonenwiese.brot.mealie.Ingredient(display = "300 g Roggenmehl", referenceId = "a"),
                de.kanonenwiese.brot.mealie.Ingredient(display = "10 g Salz", referenceId = "b"),
            ),
            recipeInstructions = listOf(
                de.kanonenwiese.brot.mealie.Instruction(
                    text = "Alles kneten.", durationSeconds = 600,
                    ingredientReferences = listOf(de.kanonenwiese.brot.mealie.IngredientReference("b"), de.kanonenwiese.brot.mealie.IngredientReference("a")),
                ),
                de.kanonenwiese.brot.mealie.Instruction(text = "Backen.", durationSeconds = 2700),
            ),
        )
        assertEquals(listOf("10 g Salz", "300 g Roggenmehl"), r.mealiePlan!!.steps[0].ingredients)
        assertEquals(emptyList<String>(), r.mealiePlan!!.steps[1].ingredients)
        // Survives the editor round trip.
        val drafts = de.kanonenwiese.brot.plan.PlanDraft.from(r.mealiePlan)
        assertEquals(listOf("10 g Salz", "300 g Roggenmehl"), de.kanonenwiese.brot.plan.PlanDraft.toPlan(drafts).first!!.steps[0].ingredients)
    }
}
