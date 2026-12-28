package de.kanonenwiese.brot

import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.editDuration
import de.kanonenwiese.brot.plan.formatDuration
import de.kanonenwiese.brot.plan.parseDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTest {
    private val plan = BakePlan(
        steps = listOf(
            PlanStep("Vorteig ansetzen", 10, Wait("Vorteig reift", 720, 900, 960, 30)),
            PlanStep("Hauptteig kneten", 15, Wait("Stockgare", 120, 120, 120)),
            PlanStep("Backen", 45),
        ),
    )

    @Test
    fun totals() {
        assertEquals(10 + 900 + 15 + 120 + 45, plan.total())
        assertEquals(10 + 720 + 15 + 120 + 45, plan.total { it.min })
        assertEquals(70, plan.handsOn)
    }

    @Test
    fun jsonRoundTrip() {
        val json = plan.toJson()
        assertTrue(json.startsWith("{\"v\":1,"))
        assertEquals(plan, BakePlan.fromJson(json))
        assertNull(BakePlan.fromJson("kein json"))
        assertNull(BakePlan.fromJson(null))
        // Unknown fields from newer versions are ignored.
        assertEquals(1, BakePlan.fromJson("""{"v":1,"steps":[{"name":"A","active":5,"note":"x"}]}""")?.steps?.size)
    }

    @Test
    fun validation() {
        assertEquals(emptyList<String>(), plan.problems())
        val bad = BakePlan(steps = listOf(PlanStep("", 5, Wait("Gare", 60, 30, 90))))
        assertEquals(2, bad.problems().size)
        assertEquals(1, BakePlan().problems().size)
    }

    @Test
    fun durations() {
        assertEquals(45, parseDuration("45"))
        assertEquals(90, parseDuration("1:30"))
        assertEquals(90, parseDuration("1h30"))
        assertEquals(90, parseDuration("1 h 30 min"))
        assertEquals(120, parseDuration("2h"))
        assertEquals(90, parseDuration("1,5 h"))
        assertEquals(20, parseDuration("20 min"))
        assertNull(parseDuration("bald"))
        assertNull(parseDuration(""))
        assertEquals("45 min", formatDuration(45))
        assertEquals("1 h 05", formatDuration(65))
        assertEquals("15 h", formatDuration(900))
        assertEquals("1:30", editDuration(90))
        assertEquals("45", editDuration(45))
    }
}

class PlanDraftTest {
    @Test
    fun roundTrip() {
        val plan = BakePlan(
            steps = listOf(
                PlanStep("Kneten", 15, Wait("Stockgare", 120, 180, 240, 15)),
                PlanStep("Backen", 45),
            ),
        )
        val drafts = de.kanonenwiese.brot.plan.PlanDraft.from(plan)
        assertEquals("2:00", drafts[0].waitMin)
        val (back, problems) = de.kanonenwiese.brot.plan.PlanDraft.toPlan(drafts)
        assertEquals(emptyList<String>(), problems)
        assertEquals(plan, back)
    }

    @Test
    fun fixedWaitFromIdealOnly() {
        val d = de.kanonenwiese.brot.plan.StepDraft(1, "Formen", "10", true, "Stückgare", "", "1:00", "")
        val last = de.kanonenwiese.brot.plan.StepDraft(2, "Backen", "45")
        val (plan, problems) = de.kanonenwiese.brot.plan.PlanDraft.toPlan(listOf(d, last))
        assertEquals(emptyList<String>(), problems)
        assertEquals(Wait("Stückgare", 60, 60, 60, 15), plan!!.steps[0].wait)
    }

    @Test
    fun reportsProblems() {
        val d = de.kanonenwiese.brot.plan.StepDraft(1, "", "bald")
        val (plan, problems) = de.kanonenwiese.brot.plan.PlanDraft.toPlan(listOf(d))
        assertNull(plan)
        assertEquals(2, problems.size)
    }

    @Test
    fun namesFromInstructions() {
        val drafts = de.kanonenwiese.brot.plan.PlanDraft.fromInstructions(
            listOf(
                de.kanonenwiese.brot.plan.SourceStep(null, "Mehl, Wasser und Anstellgut verrühren. Abgedeckt reifen lassen.", null),
                de.kanonenwiese.brot.plan.SourceStep("Kneten", "Alles 10 Minuten kneten.", null),
            ),
        )
        assertEquals("Mehl, Wasser und Anstellgut verrühren", drafts[0].name)
        assertEquals("Kneten", drafts[1].name)
        assertEquals(
            "Alle Zutaten in eine große Schüssel geben und gut mischen",
            de.kanonenwiese.brot.plan.PlanDraft.shortName("Alle Zutaten in eine große Schüssel geben und gut mischen. Dann ruhen lassen."),
        )
    }
}
