package de.kanonenwiese.brot

import de.kanonenwiese.brot.alarm.groupEntries
import de.kanonenwiese.brot.alarm.sortKey
import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.plan.Anchor
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.idealWaits
import de.kanonenwiese.brot.plan.schedule
import de.kanonenwiese.brot.starter.Starter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class NotificationGroupTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun ms(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val plan = BakePlan(steps = listOf(PlanStep("Kneten", 15, Wait("Stockgare", 120, 120, 120)), PlanStep("Backen", 45)))
    private fun bake(h: Int, name: String) = Bake.start(
        "b", name, plan, idealWaits(plan),
        schedule(plan, idealWaits(plan), ZonedDateTime.of(2026, 12, 29, h, 0, 0, 0, zone), Anchor.START, QuietHours()),
    )

    @Test fun nextThingFirst() {
        val roggen = bake(9, "Roggen").markDone(0, ms(29, 9, 15)) // Backen 11:15
        val dinkel = bake(10, "Dinkel") // Kneten 10:00
        val day = LocalDate.of(2026, 12, 29).toEpochDay()
        val due = Starter("a", "Roggensauer", day, 7, 8 * 60, handledUntil = ms(28, 0)) // due since 8:00
        val notDue = Starter("b", "Lievito", day + 2, 3, 8 * 60, handledUntil = ms(29, 0))
        val e = groupEntries(listOf(roggen, dinkel), listOf(notDue, due), ms(29, 9, 30), zone)
        assertEquals(listOf("Roggensauer auffrischen", "Dinkel", "Roggen"), e.map { x ->
            x.bakeId?.let { id -> listOf(roggen, dinkel).first { it.id == id }.recipeName } ?: x.title
        })
        // Text sort keys keep the time order.
        assertTrue(sortKey(e[0].at) < sortKey(e[1].at) && sortKey(e[1].at) < sortKey(e[2].at))
        assertTrue(sortKey(0) < sortKey(e[0].at))
    }
}
