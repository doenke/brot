package de.kanonenwiese.brot

import de.kanonenwiese.brot.data.QuietHours
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursTest {
    @Test
    fun spansMidnight() {
        val q = QuietHours(23 * 60, 7 * 60)
        assertTrue(q.contains(23 * 60))
        assertTrue(q.contains(3 * 60))
        assertFalse(q.contains(7 * 60))
        assertFalse(q.contains(12 * 60))
    }

    @Test
    fun withinOneDay() {
        val q = QuietHours(13 * 60, 15 * 60)
        assertTrue(q.contains(14 * 60))
        assertFalse(q.contains(15 * 60))
    }
}
