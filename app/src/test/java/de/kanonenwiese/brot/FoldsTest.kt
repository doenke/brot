package de.kanonenwiese.brot

import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.plan.Anchor
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.Folds
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.SourceStep
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.expandFolds
import de.kanonenwiese.brot.plan.findQuietPlan
import de.kanonenwiese.brot.plan.foldsInText
import de.kanonenwiese.brot.plan.idealWaits
import de.kanonenwiese.brot.plan.schedule
import de.kanonenwiese.brot.plan.stepFromMealie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class FoldsTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun at(h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, 11, h, m, 0, 0, zone)

    private val bulk = Wait("Stockgare", 90, 120, 180, 15, Folds(2))
    private val plan = BakePlan(
        steps = listOf(
            PlanStep("Kneten", 15, bulk),
            PlanStep("Formen", 10, Wait("Stückgare", 60, 60, 60)),
            PlanStep("Backen", 45),
        ),
    )

    @Test fun offsetsEvenlyOrFixed() {
        assertEquals(listOf(40, 80), bulk.foldOffsets(120))
        assertEquals(listOf(60, 120), bulk.foldOffsets(180))
        assertEquals(listOf(30, 60, 90), Wait("S", 120, 120, 120, folds = Folds(3, every = 30)).foldOffsets(120))
        // Folds that do not fit are dropped.
        assertEquals(listOf(30, 60), Wait("S", 60, 60, 60, folds = Folds(3, every = 30)).foldOffsets(70))
    }

    @Test fun problemWhenFoldsDoNotFit() {
        val bad = BakePlan(steps = listOf(PlanStep("Kneten", 15, Wait("S", 60, 60, 60, folds = Folds(3, every = 30))), PlanStep("B", 40)))
        assertTrue(bad.problems().any { "passen nicht" in it })
        assertTrue(plan.problems().isEmpty())
    }

    @Test fun scheduleHasFoldTimesAndTotalIsUnchanged() {
        val s = schedule(plan, idealWaits(plan), at(9), Anchor.START, QuietHours())
        assertEquals(listOf(at(9, 55), at(10, 35)), s.slots[0].folds.map { it.first })
        assertEquals(at(11, 15), s.slots[1].start)
    }

    @Test fun foldAtNightCounts() {
        // Kneading 21:30, folds at 22:25 and 23:05 → the second fold is in the quiet hours from 23:00.
        val s = schedule(plan, idealWaits(plan), at(21, 30), Anchor.START, QuietHours())
        assertTrue(s.slots[0].night)
        assertTrue(!s.slots[0].activeNight)
        assertEquals(listOf(false, true), s.slots[0].folds.map { it.second })
        // The quiet fix must also keep the folds out of the night.
        val fix = findQuietPlan(plan, idealWaits(plan), at(21, 30), QuietHours())
        assertNotNull(fix)
        assertEquals(0, schedule(plan, fix!!.waits, fix.start, Anchor.START, QuietHours()).conflicts)
    }

    @Test fun expandWritesFoldsAsSteps() {
        val (p, w) = expandFolds(plan, idealWaits(plan))
        assertEquals(listOf("Kneten", "Dehnen und Falten", "Dehnen und Falten", "Formen", "Backen"), p.steps.map { it.name })
        assertEquals(listOf(40, 38, 38, 60, 0), w)
        // Only the last part keeps the room to stretch: 90..180 minus the 82 minutes before it.
        val last = p.steps[2].wait!!
        assertEquals(listOf(8, 38, 98), listOf(last.min, last.ideal, last.max))
        assertEquals(plan.total(), p.total())
    }

    @Test fun bakeStartsWithFoldAlarms() {
        val b = Bake.start("b", "Brot", plan, idealWaits(plan), schedule(plan, idealWaits(plan), at(9), Anchor.START, QuietHours()))
        assertEquals(5, b.size)
        val ms = { t: ZonedDateTime -> t.toInstant().toEpochMilli() }
        assertEquals(listOf(ms(at(9)), ms(at(9, 55)), ms(at(10, 35)), ms(at(11, 15)), ms(at(12, 25))), b.starts)
        assertEquals(ms(at(13, 10)), b.end)
    }

    @Test fun foldsFromMealieText() {
        assertEquals(Folds(2, "Dehnen und Falten"), foldsInText("120 Minuten Stockgare, dabei 2x dehnen und falten"))
        assertEquals(Folds(3, "Falten", 30), foldsInText("Dreimal falten, alle 30 Minuten."))
        assertEquals(Folds(4, "Dehnen und Falten"), foldsInText("4× Dehnen & Falten während der Gare"))
        assertNull(foldsInText("2 Stunden gehen lassen"))
        val step = stepFromMealie(SourceStep(null, "Teig 2 Stunden reifen lassen, dabei 2x dehnen und falten.", 130), last = false)
        assertEquals(Folds(2, "Dehnen und Falten"), step.wait?.folds)
    }
}
