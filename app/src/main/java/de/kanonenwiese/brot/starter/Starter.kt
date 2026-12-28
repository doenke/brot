package de.kanonenwiese.brot.starter

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

/**
 * A sourdough starter in the fridge that wants to be refreshed every [every] days, from [startDay] on,
 * at [time] (minute of the day). Only on this device.
 */
@Serializable
data class Starter(
    val id: String,
    val name: String,
    /** First (or next) day of the rhythm, as epoch day. */
    val startDay: Long,
    val every: Int,
    val time: Int = 18 * 60,
    /** When it was last refreshed ("Aufgefrischt"), epoch ms. */
    val lastFed: Long? = null,
    /** Reminder moved to this time with "Später", epoch ms; cleared when fed. */
    val snoozedTo: Long? = null,
    /** Reminders before this time (epoch ms) are done: creation, last refresh or change of the rhythm. */
    val handledUntil: Long = 0,
    /** After refreshing: remind to put it from the proofing box into the fridge. */
    val fridge: Boolean = true,
    /** Earliest and latest time in the proofing box, minutes. */
    val fridgeMin: Int = 8 * 60,
    val fridgeMax: Int = 12 * 60,
    /** Refreshed at this time and not yet in the fridge, epoch ms; null when it is in the fridge. */
    val ripeningSince: Long? = null,
    /** Fridge reminder moved to this time with "In 1 h", epoch ms. */
    val fridgeSnoozedTo: Long? = null,
) {
    /** From when it may go into the fridge (epoch ms), or null when it is not ripening. */
    fun fridgeFrom(): Long? = ripeningSince?.let { it + fridgeMin * 60_000L }

    /** By when it should be in the fridge (epoch ms). */
    fun fridgeBy(): Long? = ripeningSince?.let { it + maxOf(fridgeMin, fridgeMax) * 60_000L }

    /** Next fridge reminder: at the earliest time, again at the latest, or the snoozed time; null when none is left. */
    fun nextFridgeAlarm(now: Long): Long? {
        val from = fridgeFrom() ?: return null
        fridgeSnoozedTo?.let { if (it > now) return it }
        val after = maxOf(now, fridgeSnoozedTo ?: 0)
        return listOf(from, fridgeBy()!!).distinct().firstOrNull { it > after }
    }

    fun fridgeDue(now: Long): Boolean = fridgeFrom()?.let { it <= now } ?: false

    /** Put into the fridge. */
    fun inFridge() = copy(ripeningSince = null, fridgeSnoozedTo = null)

    fun snoozeFridge(now: Long, minutes: Int) = copy(fridgeSnoozedTo = now + minutes * 60_000L)

    /** The reminder due next: the first slot of the rhythm after [handledUntil] (or the snoozed time). */
    fun due(zone: ZoneId): ZonedDateTime {
        snoozedTo?.let { return Instant.ofEpochMilli(it).atZone(zone) }
        val every = every.coerceAtLeast(1)
        var day = LocalDate.ofEpochDay(startDay)
        val handled = Instant.ofEpochMilli(handledUntil)
        // Jump close to the handled time first, then step (rhythms can run for years).
        val handledDay = handled.atZone(zone).toLocalDate().toEpochDay()
        if (handledDay > startDay) day = day.plusDays((handledDay - startDay) / every * every)
        while (!at(day, zone).toInstant().isAfter(handled)) day = day.plusDays(every.toLong())
        return at(day, zone)
    }

    private fun at(day: LocalDate, zone: ZoneId) = day.atStartOfDay(zone).plusMinutes(time.toLong())

    /** Next time the reminder should ring: the due time, or once a day again while it is overdue. */
    fun nextAlarm(now: Long, zone: ZoneId): Long {
        var t = due(zone)
        while (t.toInstant().toEpochMilli() <= now) t = t.plusDays(1)
        return t.toInstant().toEpochMilli()
    }

    fun isDue(now: Long, zone: ZoneId) = due(zone).toInstant().toEpochMilli() <= now

    /** Refreshed now: the rhythm starts again from today, the next reminder is in [every] days. */
    fun fed(now: Long, zone: ZoneId): Starter {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return copy(
            lastFed = now, snoozedTo = null, startDay = today.plusDays(every.toLong()).toEpochDay(), handledUntil = now,
            ripeningSince = if (fridge) now else null, fridgeSnoozedTo = null,
        )
    }

    /** Remind again in [minutes]. */
    fun snooze(now: Long, minutes: Int) = copy(snoozedTo = now + minutes * 60_000L)

    /** New rhythm from the editor; reminders before now do not ring any more. */
    fun withRhythm(name: String, startDay: Long, every: Int, time: Int, now: Long) =
        copy(name = name, startDay = startDay, every = every.coerceAtLeast(1), time = time, snoozedTo = null, handledUntil = now)

    /** Fridge settings from the editor (hours or minutes as in the model). */
    fun withFridge(on: Boolean, min: Int, max: Int) = copy(
        fridge = on, fridgeMin = min.coerceAtLeast(0), fridgeMax = max.coerceAtLeast(min.coerceAtLeast(0)),
        ripeningSince = if (on) ripeningSince else null,
    )

    companion object {
        fun create(name: String, startDay: Long, every: Int, time: Int, now: Long) =
            Starter(UUID.randomUUID().toString(), name, startDay, every.coerceAtLeast(1), time, handledUntil = now)
    }
}

/** "heute", "morgen", "übermorgen", "in 5 Tagen", "seit gestern" … relative to [today]. */
fun dayText(day: LocalDate, today: LocalDate): String = when (val d = day.toEpochDay() - today.toEpochDay()) {
    0L -> "heute"
    1L -> "morgen"
    2L -> "übermorgen"
    -1L -> "gestern"
    else -> if (d > 0) "in $d Tagen" else "vor ${-d} Tagen"
}
