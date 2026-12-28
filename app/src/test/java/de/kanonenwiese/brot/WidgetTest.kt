package de.kanonenwiese.brot

import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.plan.Anchor
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.idealWaits
import de.kanonenwiese.brot.plan.schedule
import de.kanonenwiese.brot.starter.Starter
import de.kanonenwiese.brot.widget.widgetRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class WidgetTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun ms(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, zone).toInstant().toEpochMilli()

    private val plan = BakePlan(steps = listOf(PlanStep("Kneten", 15, Wait("Stockgare", 120, 120, 120)), PlanStep("Backen", 45)))
    private fun bake(h: Int, name: String) = Bake.start(
        "b", name, plan, idealWaits(plan),
        schedule(plan, idealWaits(plan), ZonedDateTime.of(2026, 12, 28, h, 0, 0, 0, zone), Anchor.START, QuietHours()),
    )

    @Test fun mostUrgentFirstAndOnlyRelevantStarters() {
        val early = bake(9, "Roggen").markDone(0, ms(28, 9, 15)) // Backen at 11:15
        val late = bake(10, "Dinkel") // Kneten at 10:00
        val day = LocalDate.of(2026, 12, 28).toEpochDay()
        val due = Starter("a", "Roggensauer", day, 7, 8 * 60, handledUntil = ms(27, 0))
        val soon = Starter("b", "Lievito", day + 1, 3, 8 * 60, handledUntil = ms(28, 0))
        val far = Starter("c", "Weizensauer", day + 5, 7, 8 * 60, handledUntil = ms(28, 0))
        val ripening = Starter("d", "Madre", day + 3, 4, 8 * 60, handledUntil = ms(28, 0), ripeningSince = ms(28, 6))
        val rows = widgetRows(listOf(early, late), listOf(far, soon, due, ripening), ms(28, 9, 30), zone, max = 10)
        assertEquals(listOf("Dinkel", "Roggen", "Roggensauer", "Madre", "Lievito"), rows.map { r ->
            r.bakeId?.let { id -> listOf(early, late).first { it.id == id }.recipeName } ?: r.title
        })
        assertTrue(rows[0].countDown)
        assertEquals(late.starts[0], rows[0].timer)
        assertTrue(rows[2].text.startsWith("Fällig seit"))
        assertTrue(rows[4].text.startsWith("Auffrischen morgen"))
        assertEquals(3, widgetRows(listOf(early, late), listOf(far, soon, due, ripening), ms(28, 9, 30), zone, max = 3).size)
    }
}
