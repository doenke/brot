package de.kanonenwiese.brot.bake

import de.kanonenwiese.brot.plan.Anchor
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.expandFolds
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

    /** Step [i] [minutes] later (from now if it is already due), later steps with it. The wait before it grows. */
    fun snooze(i: Int, minutes: Int, now: Long): Bake {
        if (i < done || i >= size) return this
        val at = maxOf(starts[i], floorMinute(now)) + minutes * MINUTE
        return moveTo(i, at)
    }

    /** When the wait after step [i] started (or will start): the next step's start minus the wait. */
    fun waitStart(i: Int): Long = starts[i + 1] - waitAfter(i) * MINUTE

    /**
     * Wait after step [i] set to [minutes] (within its limits), the following steps move with it.
     * The next step never moves into the past: then it is due now.
     */
    fun setWait(i: Int, minutes: Int, now: Long): Bake {
        val w = plan.steps.getOrNull(i)?.wait ?: return this
        if (i + 1 >= size || i + 1 < done) return this
        val at = maxOf(waitStart(i) + minutes.coerceIn(w.min, w.max) * MINUTE, floorMinute(now))
        return moveTo(i + 1, at)
    }

    /** The dough is ready early (or you want to start now): step [i] is due now, the rest follows. */
    fun bringForward(i: Int, now: Long): Bake {
        if (i < done || i >= size || starts[i] <= now) return this
        return moveTo(i, floorMinute(now))
    }

    /** Step [i] starts at [at]; the wait before it absorbs the change, later steps keep their waits. */
    private fun moveTo(i: Int, at: Long): Bake {
        val newWaits = if (i > 0 && plan.steps[i - 1].wait != null) {
            waits.toMutableList().also { it[i - 1] = maxOf(0, ((at - waitStart(i - 1)) / MINUTE).toInt()) }
        } else {
            waits
        }
        return copy(waits = newWaits, starts = retime(starts, i, at))
    }

    /** Pre-warnings [lead] minutes before each hands-on step still to come: (index, time). */
    fun preAlarms(now: Long, lead: Int): List<Pair<Int, Long>> {
        if (finished || lead <= 0) return emptyList()
        return (done until size).map { it to starts[it] - lead * MINUTE }.filter { it.second > now }
    }

    /** The alarm of step [i] went off: everything before it counts as done. */
    fun reached(i: Int): Bake = if (i > done && i <= size) copy(done = minOf(i, size)) else this

    private fun floorMinute(t: Long) = t - t % MINUTE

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
        /** A new bake from the planning view; folds during waits become steps of their own. */
        fun start(recipeSlug: String, recipeName: String, plan: BakePlan, waits: List<Int>, schedule: Schedule): Bake {
            val (steps, stepWaits) = expandFolds(plan, waits)
            val placed = de.kanonenwiese.brot.plan.schedule(steps, stepWaits, schedule.start, Anchor.START, QuietHours(0, 0))
            return Bake(
                id = UUID.randomUUID().toString(),
                recipeSlug = recipeSlug,
                recipeName = recipeName,
                plan = steps,
                waits = stepWaits,
                starts = placed.slots.map { it.start.toInstant().toEpochMilli() },
            )
        }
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
