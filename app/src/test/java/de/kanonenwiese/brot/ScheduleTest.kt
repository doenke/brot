package de.kanonenwiese.brot

import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.plan.Anchor
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.CalendarEvent
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.clashes
import de.kanonenwiese.brot.plan.clockOf
import de.kanonenwiese.brot.plan.dayShort
import de.kanonenwiese.brot.plan.findQuietPlan
import de.kanonenwiese.brot.plan.idealWaits
import de.kanonenwiese.brot.plan.nudgeWait
import de.kanonenwiese.brot.plan.overviewWindow
import de.kanonenwiese.brot.plan.quietIntervals
import de.kanonenwiese.brot.plan.roundUpToQuarter
import de.kanonenwiese.brot.plan.schedule
import de.kanonenwiese.brot.plan.suggestStart
import de.kanonenwiese.brot.plan.waitChoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun at(day: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone)
    private val quiet = QuietHours()

    private val plan = BakePlan(
        steps = listOf(
            PlanStep("Sauerteig ansetzen", 10, Wait("Reifezeit", 600, 720, 960, 30)),
            PlanStep("Hauptteig kneten", 25, Wait("Stockgare", 120, 180, 270)),
            PlanStep("Formen", 15, Wait("Kühlschrankgare", 480, 720, 1080, 30)),
            PlanStep("Backen", 50),
        ),
    )

    @Test fun placesStepsFromStart() {
        val s = schedule(plan, idealWaits(plan), at(11, 7), Anchor.START, quiet)
        assertEquals(at(11, 7), s.start)
        assertEquals(at(11, 19, 10), s.slots[1].start)
        assertEquals(at(11, 22, 35), s.slots[2].start)
        assertEquals(at(12, 10, 50), s.slots[3].start)
        assertEquals(at(12, 11, 40), s.end)
        assertEquals(0, s.conflicts)
    }

    @Test fun anchorEndCountsBack() {
        val s = schedule(plan, idealWaits(plan), at(12, 11, 40), Anchor.END, quiet)
        assertEquals(at(11, 7), s.start)
    }

    @Test fun handsOnReachingIntoNightIsMarked() {
        // Forming from 22:50 to 23:05 touches the quiet hours.
        val s = schedule(plan, idealWaits(plan), at(11, 7, 15), Anchor.START, quiet)
        assertTrue(s.slots[2].night)
        assertEquals(1, s.conflicts)
        assertFalse(s.slots[0].night)
    }

    @Test fun nudgeStaysWithinLimits() {
        val w = Wait("Stockgare", 120, 180, 270)
        assertEquals(195, nudgeWait(w, 180, true))
        assertEquals(270, nudgeWait(w, 265, true))
        assertEquals(120, nudgeWait(w, 120, false))
    }

    @Test fun waitChoicesNearestFirst() {
        assertEquals(listOf(180, 165, 195, 150, 210, 135, 225, 120, 240, 255, 270), waitChoices(Wait("x", 120, 180, 270), 180))
    }

    @Test fun roundsToQuarter() {
        assertEquals(at(11, 7, 15), roundUpToQuarter(at(11, 7, 1)))
        assertEquals(at(11, 7, 0), roundUpToQuarter(at(11, 7, 0)))
        assertEquals(at(11, 7, 15), roundUpToQuarter(at(11, 7, 0).plusSeconds(5)))
    }

    @Test fun suggestionAvoidsNight() {
        // From 20:00 the sourdough would be started in the evening and the dough kneaded at night.
        val s = suggestStart(plan, idealWaits(plan), at(10, 20), quiet)
        assertEquals(0, schedule(plan, idealWaits(plan), s, Anchor.START, quiet).conflicts)
        assertTrue(!s.isBefore(at(10, 20)))
    }

    @Test fun quietPlanStretchesWaitsBeforeMovingStart() {
        val fix = findQuietPlan(plan, idealWaits(plan), at(11, 7, 15), quiet)
        assertNotNull(fix!!)
        assertEquals(0, schedule(plan, fix.waits, fix.start, Anchor.START, quiet).conflicts)
        // Same start, the Stockgare is shortened instead.
        assertEquals(at(11, 7, 15), fix.start)
        assertTrue(fix.waits[1] < 180)
    }

    @Test fun quietPlanImpossible() {
        val always = QuietHours(0, 23 * 60 + 59)
        assertNull(findQuietPlan(plan, idealWaits(plan), at(11, 7), always))
    }

    @Test fun overviewAndNights() {
        val s = schedule(plan, idealWaits(plan), at(11, 7), Anchor.START, quiet)
        val (from, to) = overviewWindow(s)
        assertEquals(at(11, 6), from)
        assertEquals(at(12, 13), to)
        val nights = quietIntervals(from, to, quiet)
        assertEquals(listOf(at(11, 6) to at(11, 7), at(11, 23) to at(12, 7)), nights)
    }

    @Test fun clashesOnlyWithTimedEventsDuringHandsOn() {
        val s = schedule(plan, idealWaits(plan), at(11, 7), Anchor.START, quiet)
        val dentist = CalendarEvent("Zahnarzt", at(11, 19).toInstant(), at(11, 20).toInstant())
        val holiday = CalendarEvent("Feiertag", at(11, 0).toInstant(), at(12, 0).toInstant(), allDay = true)
        assertEquals(listOf(dentist), s.slots[1].clashes(listOf(dentist, holiday)))
        assertEquals(emptyList<CalendarEvent>(), s.slots[0].clashes(listOf(dentist, holiday)))
    }

    @Test fun labels() {
        assertEquals("Fr", dayShort(at(11, 7)))
        assertEquals("07:05", clockOf(at(11, 7, 5)))
    }
}
