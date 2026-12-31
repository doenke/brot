package de.kanonenwiese.brot

import de.kanonenwiese.brot.alarm.liveState
import de.kanonenwiese.brot.bake.ActualWait
import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.bake.learnFrom
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.plan.Anchor
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.Folds
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.idealWaits
import de.kanonenwiese.brot.plan.schedule
import de.kanonenwiese.brot.ui.reviewMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** Learning from a finished bake, and the text of the ongoing notification. */
class LearnTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun ms(h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, 11, h, m, 0, 0, zone).toInstant().toEpochMilli()

    private val plan = BakePlan(
        steps = listOf(
            PlanStep("Kneten", 15, Wait("Stockgare", 90, 120, 180, folds = Folds(2)), ingredients = listOf("500 g Mehl")),
            PlanStep("Formen", 10, Wait("Stückgare", 60, 60, 60)),
            PlanStep("Backen", 45),
        ),
    )

    private fun start() = Bake.start(
        "b", "Brot", plan, idealWaits(plan),
        schedule(plan, idealWaits(plan), ZonedDateTime.of(2026, 12, 11, 9, 0, 0, 0, zone), Anchor.START, QuietHours()),
    )

    @Test fun foldsMapBackToTheirStep() {
        val b = start()
        // Kneten, 2 folds, Formen, Backen.
        assertEquals(listOf(0, 0, 0, 1, 2), b.source)
        assertEquals(listOf("500 g Mehl"), b.plan.steps[0].ingredients)
        assertEquals(emptyList<String>(), b.plan.steps[1].ingredients)
    }

    @Test fun actualWaitsFromDoneTimes() {
        var b = start()
        b = b.markDone(0, ms(9, 15)) // kneaded
        b = b.markDone(1, ms(9, 57)) // fold 1
        b = b.markDone(2, ms(10, 37)) // fold 2
        b = b.markDone(3, ms(12, 10)) // shaped at 12:00–12:10: Stockgare 9:15–12:00 = 2 h 45
        b = b.markDone(4, ms(13, 10)) // into the oven 13:10 (baking 45 min): Stückgare 12:10–13:10 = 1 h
        assertTrue(b.inOven)
        b = b.markDone(5, ms(13, 55)) // out
        assertTrue(b.finished)
        val learned = b.actualWaits()
        assertEquals(listOf(ActualWait(0, "Stockgare", 120, 165), ActualWait(1, "Stückgare", 60, 60)), learned)
        assertTrue(learned[0].differs)
        assertTrue(!learned[1].differs)

        val better = plan.learnFrom(learned.filter { it.differs })
        assertEquals(Wait("Stockgare", 90, 165, 180, folds = Folds(2)), better.steps[0].wait)
        assertEquals(plan.steps[1], better.steps[1])
        // Beyond the maximum: the limit grows.
        assertEquals(240, plan.learnFrom(listOf(ActualWait(0, "Stockgare", 120, 233))).steps[0].wait!!.max)

        assertEquals(
            "★★★★☆\nKruste super\n\nZeiten: Stockgare 2 h 45 (geplant 2 h), Stückgare 1 h (wie geplant)",
            reviewMessage(learned, " Kruste super ", 4),
        )
    }

    @Test fun nothingLearnedWithoutDoneTimes() {
        val b = start().reached(5)
        assertEquals(emptyList<ActualWait>(), b.actualWaits())
    }

    @Test fun liveNotificationText() {
        val b = start().markDone(0, ms(9, 15))
        val waiting = liveState(b, ms(9, 30))!!
        assertEquals("Stockgare · Brot", waiting.title)
        assertTrue(waiting.text.startsWith("Danach: Dehnen und Falten um "))
        assertTrue(waiting.countDown)
        assertEquals(b.starts[1], waiting.`when`)
        val due = liveState(b, b.starts[1] + 60_000)!!
        assertEquals("Jetzt: Dehnen und Falten", due.title)
        assertTrue(!due.countDown)
        assertNull(liveState(b.reached(5).copy(finished = true), ms(15)))
    }
}
