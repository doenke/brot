package de.kanonenwiese.brot.bake

import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.plan.Schedule
import de.kanonenwiese.brot.plan.Slot
import de.kanonenwiese.brot.plan.touchesQuiet
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.Serializable
import java.util.UUID

private const val MINUTE = 60_000L

/**
 * A running bake: a copy of the plan (later edits in Mealie don't change it), the chosen waits and the
 * planned start of every step. Steps before [done] are finished.
 */
@Serializable
data class Bake(
    val id: String,
    val recipeSlug: String,
    val recipeName: String,
    val plan: BakePlan,
    val waits: List<Int>,
    /** Planned start of each step, epoch milliseconds. */
    val starts: List<Long>,
    /** Number of finished steps. */
    val done: Int = 0,
    /** The bread is out of the oven (the last step is finished). */
    val finished: Boolean = false,
    /** Id of the bake this one was shared from (the same bake on several phones shares it). */
    val origin: String? = null,
) {
    /** Id that stays the same on every phone the bake was shared to. */
    val shareId: String get() = origin ?: id

    val size get() = plan.steps.size

    /** Index of the step that is due or comes next; null when all are done. */
    val current: Int? get() = done.takeIf { it < size && !finished }

    fun activeEnd(i: Int) = starts[i] + plan.steps[i].active * MINUTE
    fun waitAfter(i: Int) = if (plan.steps[i].wait == null) 0 else waits[i]

    /** When the bread is done. */
    val end: Long get() = activeEnd(size - 1)

    /** Step [i] is finished at [now]: the wait after it starts now, later steps move accordingly. */
    fun markDone(i: Int, now: Long): Bake {
        if (i < done || i >= size) return this
        if (i == size - 1) return copy(done = size, finished = true, starts = retime(starts, i, now - plan.steps[i].active * MINUTE))
        return copy(done = i + 1, starts = retime(starts, i + 1, now + waitAfter(i) * MINUTE))
    }

    /** Step [i] [minutes] later (from now if it is already due), later steps with it. */
    fun snooze(i: Int, minutes: Int, now: Long): Bake {
        if (i < done || i >= size) return this
        val from = maxOf(starts[i], now - now % MINUTE)
        return copy(starts = retime(starts, i, from + minutes * MINUTE))
    }

    /** The alarm of step [i] went off: everything before it counts as done. */
    fun reached(i: Int): Bake = if (i > done && i <= size) copy(done = minOf(i, size)) else this

    /** Starts from [i] on: step i at [at], the following ones after their hands-on time and wait. */
    private fun retime(old: List<Long>, i: Int, at: Long): List<Long> {
        val out = old.toMutableList()
        out[i] = at
        for (j in i + 1 until size) out[j] = out[j - 1] + (plan.steps[j - 1].active + waitAfter(j - 1)) * MINUTE
        return out
    }

    /** Alarms still to come: (index, time); index == size is "Brot fertig". */
    fun alarms(now: Long): List<Pair<Int, Long>> {
        if (finished) return emptyList()
        val steps = (done until size).map { it to starts[it] }
        return (steps + (size to end)).filter { it.second > now }
    }

    companion object {
        fun start(recipeSlug: String, recipeName: String, plan: BakePlan, waits: List<Int>, schedule: Schedule) = Bake(
            id = UUID.randomUUID().toString(),
            recipeSlug = recipeSlug,
            recipeName = recipeName,
            plan = plan,
            waits = waits,
            starts = schedule.slots.map { it.start.toInstant().toEpochMilli() },
        )
    }
}

/** The bake as a [Schedule] (for the overview bar), with the hands-on steps checked against the quiet hours. */
fun Bake.toSchedule(zone: ZoneId, quiet: QuietHours): Schedule = Schedule(
    plan.steps.mapIndexed { i, s ->
        val start = Instant.ofEpochMilli(starts[i]).atZone(zone)
        val activeEnd = start.plusMinutes(s.active.toLong())
        val wait = if (i == size - 1) 0 else waitAfter(i)
        Slot(i, s, start, activeEnd, activeEnd.plusMinutes(wait.toLong()), wait, touchesQuiet(start, s.active, quiet))
    },
)
