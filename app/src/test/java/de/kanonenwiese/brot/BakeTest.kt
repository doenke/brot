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

    @Test fun snoozeStretchesWaitBefore() {
        val b = bake.markDone(0, ms(9, 15)).snooze(1, 15, ms(12, 15))
        assertEquals(195, b.waits[0])
        assertEquals(60, b.waits[1])
    }

    @Test fun setWaitWithinLimits() {
        val b = bake.markDone(0, ms(9, 15))
        assertEquals(ms(9, 15), b.waitStart(0))
        val shorter = b.setWait(0, 150, ms(10))
        assertEquals(listOf(ms(9), ms(11, 45), ms(12, 55)), shorter.starts)
        assertEquals(150, shorter.waits[0])
        // Clamped to the maximum of 4 hours.
        assertEquals(ms(13, 15), b.setWait(0, 300, ms(10)).starts[1])
        // Never into the past: then the next step is due now.
        val past = b.setWait(0, 120, ms(11, 30))
        assertEquals(ms(11, 30), past.starts[1])
        assertEquals(135, past.waits[0])
    }

    @Test fun bringForwardMakesStepDueNow() {
        val b = bake.markDone(0, ms(9, 15)).bringForward(1, ms(11) + 20_000)
        assertEquals(listOf(ms(9), ms(11), ms(12, 10)), b.starts)
        assertEquals(105, b.waits[0])
        // Starting the first step early moves the whole plan.
        assertEquals(listOf(ms(8, 30), ms(11, 45), ms(12, 55)), bake.bringForward(0, ms(8, 30)).starts)
        // Nothing to do for a step that is already due.
        assertEquals(b, b.bringForward(1, ms(11, 5)))
    }

    @Test fun preAlarmsBeforeOpenSteps() {
        assertEquals(listOf(0 to ms(8, 50), 1 to ms(12, 5), 2 to ms(13, 15)), bake.preAlarms(ms(8), 10))
        assertEquals(listOf(1 to ms(12, 5), 2 to ms(13, 15)), bake.preAlarms(ms(9), 10))
        assertEquals(emptyList<Pair<Int, Long>>(), bake.preAlarms(ms(8), 0))
    }

    @Test fun countdownText() {
        assertEquals("1:02:03", de.kanonenwiese.brot.ui.countdown(3_723_000))
        assertEquals("1:06", de.kanonenwiese.brot.ui.countdown(65_500))
        assertEquals("0:00", de.kanonenwiese.brot.ui.countdown(-5))
    }

    @Test fun alarmsOnlyInFuture() {
        assertEquals(listOf(1 to ms(12, 15), 2 to ms(13, 25), 3 to ms(14, 10)), bake.alarms(ms(10)))
        val b = bake.reached(2)
        assertEquals(2, b.done)
        assertEquals(listOf(3 to ms(14, 10)), b.alarms(ms(13, 30)))
    }

    @Test fun lastDoneMeansInTheOvenUntilTheEndAlarm() {
        val inOven = bake.markDone(0, ms(9, 15)).markDone(1, ms(12, 25)).markDone(2, ms(14))
        // Baking runs from 14:00; the alarm to take the bread out is still to come.
        assertTrue(inOven.inOven)
        assertTrue(!inOven.finished)
        assertEquals(null, inOven.current)
        val end = ms(14) + inOven.plan.steps[2].active * 60_000L
        assertEquals(end, inOven.end)
        assertEquals(listOf(3 to end), inOven.alarms(ms(14)))
        // "Ist raus" ends it.
        val b = inOven.markDone(3, end)
        assertTrue(b.finished)
        assertEquals(emptyList<Pair<Int, Long>>(), b.alarms(ms(10)))
    }

    @Test fun earlierStepsIgnored() {
        val b = bake.markDone(0, ms(9, 15))
        assertEquals(b, b.markDone(0, ms(10)))
        assertEquals(b, b.snooze(0, 15, ms(10)))
    }
}
