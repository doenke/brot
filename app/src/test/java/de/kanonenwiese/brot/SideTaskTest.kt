package de.kanonenwiese.brot

import de.kanonenwiese.brot.alarm.liveState
import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.bake.BakeShare
import de.kanonenwiese.brot.bake.SIDE
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.plan.Anchor
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.Folds
import de.kanonenwiese.brot.plan.PlanDraft
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.SideTask
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.findQuietPlan
import de.kanonenwiese.brot.plan.idealWaits
import de.kanonenwiese.brot.plan.schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SideTaskTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun t(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, zone)
    private fun ms(d: Int, h: Int, m: Int = 0) = t(d, h, m).toInstant().toEpochMilli()

    /** Sourdough 12 h, soaker 8–16 h before mixing, preheating 45–60 min before baking. */
    private val plan = BakePlan(
        steps = listOf(
            PlanStep("Sauerteig ansetzen", 5, Wait("Sauerteig reift", 720, 720, 720)),
            PlanStep(
                "Hauptteig kneten", 15, Wait("Stockgare", 120, 120, 120, folds = Folds(2)),
                before = listOf(SideTask("Quellstück ansetzen", 5, Wait("Quellstück zieht", 480, 600, 960, 30))),
            ),
            PlanStep("Formen", 10, Wait("Stückgare", 60, 60, 60)),
            PlanStep("Backen", 50, before = listOf(SideTask("Ofen vorheizen", 2, Wait("Ofen heizt vor", 45, 50, 60, 5)))),
        ),
    )

    @Test fun sidesArePlacedBeforeTheirStep() {
        // Sauerteig 20:00 → kneten 08:05, Formen 10:20, Backen 11:30.
        val s = schedule(plan, idealWaits(plan), t(29, 20), Anchor.START, QuietHours(0, 0))
        assertEquals(t(29, 20), s.start)
        val soak = s.sidesOf(1).single()
        assertEquals(t(29, 22, 0), soak.start) // 10 h + 5 min before 08:05
        val oven = s.sidesOf(3).single()
        assertEquals(t(30, 10, 38), oven.start)
        assertEquals(t(30, 11, 30), oven.end)
        assertTrue(plan.problems().isEmpty())
    }

    @Test fun sideAvoidsTheNightAndCanStartTheBake() {
        val quiet = QuietHours(22 * 60, 7 * 60)
        val s = schedule(plan, idealWaits(plan), t(29, 20), Anchor.START, quiet)
        // The soaker would be at 22:00: it moves within 8–16 h to before the night.
        val soak = s.sidesOf(1).single()
        assertFalse(soak.night)
        assertTrue(soak.start.isBefore(t(29, 22)))
        // A side task needed earlier than the first step starts the whole bake.
        val early = plan.copy(steps = plan.steps.mapIndexed { i, st -> if (i == 0) st.copy(before = listOf(SideTask("Mehl abwiegen", 5, Wait("", 60, 60, 60)))) else st })
        val e = schedule(early, idealWaits(early), t(29, 20), Anchor.START, QuietHours(0, 0))
        assertEquals(t(29, 20), e.start)
        assertEquals(t(29, 21, 5), e.mainStart)
        assertNotNull(findQuietPlan(plan, idealWaits(plan), t(29, 20), quiet))
    }

    @Test fun runningBakeRingsForSidesAndMovesThem() {
        val waits = idealWaits(plan)
        val s = schedule(plan, waits, t(29, 20), Anchor.START, QuietHours(0, 0))
        val bake = Bake.start("r", "Roggen", plan, waits, s).markDone(0, ms(29, 20, 5))
        // Folds are written out: the oven belongs to "Backen", now further back in the list.
        val backen = bake.plan.steps.indexOfFirst { it.name == "Backen" }
        assertEquals(listOf(1, backen), bake.sides.map { it.before })
        assertEquals(ms(29, 22), bake.sideStart(0))
        assertTrue(bake.alarms(ms(29, 20, 5)).any { it.first == SIDE && it.second == ms(29, 22) })
        // Countdown shows the soaker first, then it is due.
        assertTrue(liveState(bake, ms(29, 21))!!.text.startsWith("Danach: Quellstück ansetzen um "))
        assertEquals("Jetzt: Quellstück ansetzen", liveState(bake, ms(29, 22, 1))!!.title)
        // Snoozed: only the side task moves; done: it is gone from the open ones.
        val later = bake.snooze(SIDE, 15, ms(29, 22, 1))
        assertEquals(ms(29, 22, 16), later.sideStart(0))
        assertEquals(bake.starts, later.starts)
        val done = later.markDone(SIDE, ms(29, 22, 20))
        assertEquals(listOf(1), done.openSides().map { it.first })
        // The oven moves with its step when the bake runs late.
        val late = done.snooze(1, 30, ms(29, 23))
        assertEquals(done.sideStart(1) + 30 * 60_000L, late.sideStart(1))
        // Travels in the share link.
        val shared = BakeShare.decode(BakeShare.link(done))!!
        assertEquals(done.sides, BakeShare.toBake(shared, null).sides)
    }

    @Test fun editorRoundTrip() {
        val (back, problems) = PlanDraft.toPlan(PlanDraft.from(plan))
        assertTrue(problems.toString(), problems.isEmpty())
        assertEquals(plan, back)
        // The soaker fits into the sourdough's 12 h: nothing reaches back before the first step.
        assertEquals(0, plan.leadIn())
    }
}
