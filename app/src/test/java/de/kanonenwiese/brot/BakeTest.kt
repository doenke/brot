package de.kanonenwiese.brot

import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.plan.Anchor
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.idealWaits
import de.kanonenwiese.brot.plan.schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class BakeTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun ms(h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, 11, h, m, 0, 0, zone).toInstant().toEpochMilli()

    private val plan = BakePlan(
        steps = listOf(
            PlanStep("Kneten", 15, Wait("Stockgare", 120, 180, 240)),
            PlanStep("Formen", 10, Wait("Stückgare", 60, 60, 60)),
            PlanStep("Backen", 45),
        ),
    )
    private val bake = Bake.start(
        "b", "Brot", plan, idealWaits(plan),
        schedule(plan, idealWaits(plan), ZonedDateTime.of(2026, 12, 11, 9, 0, 0, 0, zone), Anchor.START, QuietHours()),
    )

    @Test fun startsFromSchedule() {
        assertEquals(listOf(ms(9), ms(12, 15), ms(13, 25)), bake.starts)
        assertEquals(ms(14, 10), bake.end)
        assertEquals(0, bake.current)
    }

    @Test fun doneReplansFromNow() {
        // Kneading took longer: done at 9:30 → Formen at 12:30.
        val b = bake.markDone(0, ms(9, 30))
        assertEquals(1, b.current)
        assertEquals(listOf(ms(9), ms(12, 30), ms(13, 40)), b.starts)
    }

    @Test fun snoozeMovesThisAndLater() {
        val b = bake.markDone(0, ms(9, 15)).snooze(1, 15, ms(12, 15))
        assertEquals(listOf(ms(9), ms(12, 30), ms(13, 40)), b.starts)
        // Snoozing late (alarm ignored for 10 minutes) counts from now.
        val late = bake.snooze(0, 15, ms(9, 10) + 30_000)
        assertEquals(ms(9, 25), late.starts[0])
    }

    @Test fun alarmsOnlyInFuture() {
        assertEquals(listOf(1 to ms(12, 15), 2 to ms(13, 25), 3 to ms(14, 10)), bake.alarms(ms(10)))
        val b = bake.reached(2)
        assertEquals(2, b.done)
        assertEquals(listOf(3 to ms(14, 10)), b.alarms(ms(13, 30)))
    }

    @Test fun lastDoneFinishes() {
        val b = bake.markDone(0, ms(9, 15)).markDone(1, ms(12, 25)).markDone(2, ms(14))
        assertTrue(b.finished)
        assertEquals(null, b.current)
        assertEquals(ms(14), b.end)
        assertEquals(emptyList<Pair<Int, Long>>(), b.alarms(ms(10)))
    }

    @Test fun earlierStepsIgnored() {
        val b = bake.markDone(0, ms(9, 15))
        assertEquals(b, b.markDone(0, ms(10)))
        assertEquals(b, b.snooze(0, 15, ms(10)))
    }
}
