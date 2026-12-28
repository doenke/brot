package de.kanonenwiese.brot

import de.kanonenwiese.brot.starter.Starter
import de.kanonenwiese.brot.ui.dueText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class StarterTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun at(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, zone)
    private fun ms(d: Int, h: Int, m: Int = 0) = at(d, h, m).toInstant().toEpochMilli()
    private val day = LocalDate.of(2026, 12, 28).toEpochDay()

    @Test fun firstReminderOnStartDay() {
        val s = Starter.create("Roggensauer", day, 7, 18 * 60, ms(28, 10))
        assertEquals(at(28, 18), s.due(zone))
        // Created after 18:00 on the start day: next round.
        assertEquals(at(28, 18).plusDays(7), Starter.create("R", day, 7, 18 * 60, ms(28, 19)).due(zone))
    }

    @Test fun overdueRingsDailyUntilFed() {
        val s = Starter.create("R", day, 7, 18 * 60, ms(28, 10))
        assertTrue(s.isDue(ms(29, 9), zone))
        assertEquals(ms(29, 18), s.nextAlarm(ms(29, 9), zone))
        assertEquals("fällig seit gestern", dueText(s, ms(29, 9), zone))
    }

    @Test fun fedRestartsRhythmFromToday() {
        val s = Starter.create("R", day, 7, 18 * 60, ms(28, 10)).fed(ms(29, 9), zone)
        assertFalse(s.isDue(ms(29, 20), zone))
        assertEquals(at(29, 18).plusDays(7), s.due(zone))
        // Fed early in the morning of the due day: still the next reminder only in a week.
        val early = Starter.create("R", day, 7, 18 * 60, ms(28, 10)).fed(ms(28, 8), zone)
        assertEquals(at(28, 18).plusDays(7), early.due(zone))
    }

    @Test fun laterAndLongRhythms() {
        val s = Starter.create("R", day, 3, 8 * 60, ms(28, 7)).snooze(ms(28, 8), 60)
        assertEquals(at(28, 9), s.due(zone))
        // Years later the next slot is still found on the rhythm.
        val old = Starter("x", "R", day - 3 * 400, 3, 8 * 60, handledUntil = ms(28, 7))
        assertEquals(at(28, 8), old.due(zone))
    }

    @Test fun dueTexts() {
        val s = Starter.create("R", day + 5, 7, 18 * 60, ms(28, 10))
        assertEquals("Sa 02.01. 18:00 (in 5 Tagen)", dueText(s, ms(28, 10), zone))
        assertEquals("morgen 18:00", dueText(Starter.create("R", day + 1, 7, 18 * 60, ms(28, 10)), ms(28, 10), zone))
    }

    @Test fun fridgeRemindersAfterRefreshing() {
        val fed = Starter.create("R", day, 7, 18 * 60, ms(28, 10)).fed(ms(28, 18), zone)
        assertEquals(ms(28, 18), fed.ripeningSince)
        // 8 h and again at 12 h after refreshing.
        assertEquals(ms(29, 2), fed.nextFridgeAlarm(ms(28, 19)))
        assertEquals(ms(29, 6), fed.nextFridgeAlarm(ms(29, 2)))
        assertEquals(null, fed.nextFridgeAlarm(ms(29, 6)))
        assertEquals(false, fed.fridgeDue(ms(29, 1)))
        assertEquals(true, fed.fridgeDue(ms(29, 3)))
        // "In 1 h" at 2:00 rings at 3:00, then still at 6:00.
        val later = fed.snoozeFridge(ms(29, 2), 60)
        assertEquals(ms(29, 3), later.nextFridgeAlarm(ms(29, 2)))
        assertEquals(ms(29, 6), later.nextFridgeAlarm(ms(29, 3)))
        // In the fridge: no more reminders; the refresh rhythm is unchanged.
        val cold = later.inFridge()
        assertEquals(null, cold.nextFridgeAlarm(ms(29, 3)))
        assertEquals(fed.due(zone), cold.due(zone))
    }

    @Test fun fridgeCanBeSwitchedOff() {
        val s = Starter.create("R", day, 7, 18 * 60, ms(28, 10)).withFridge(false, 480, 720).fed(ms(28, 18), zone)
        assertEquals(null, s.ripeningSince)
        assertEquals(null, s.nextFridgeAlarm(ms(28, 19)))
        val same = Starter.create("R", day, 7, 18 * 60, ms(28, 10)).withFridge(true, 600, 300).fed(ms(28, 18), zone)
        assertEquals(ms(29, 4), same.nextFridgeAlarm(ms(28, 19)))
        assertEquals(null, same.nextFridgeAlarm(ms(29, 4)))
    }
}
