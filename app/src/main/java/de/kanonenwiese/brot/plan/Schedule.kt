package de.kanonenwiese.brot.plan

import de.kanonenwiese.brot.data.QuietHours
import java.time.Instant
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Which end of the bake is fixed: changing a wait moves the other end. */
enum class Anchor { START, END }

/** One step placed in time: hands-on from [start] to [activeEnd], then waiting until [waitEnd]. */
data class Slot(
    val index: Int,
    val step: PlanStep,
    val start: ZonedDateTime,
    val activeEnd: ZonedDateTime,
    val waitEnd: ZonedDateTime,
    /** Chosen wait in minutes (0 without wait). */
    val wait: Int,
    /** Some minute of the hands-on time (or of a fold during the wait) falls into the quiet hours. */
    val night: Boolean,
    /** Folds during the wait ("Dehnen und Falten"), with whether each falls into the quiet hours. */
    val folds: List<Pair<ZonedDateTime, Boolean>> = emptyList(),
    /** The step's own hands-on time (without the folds) touches the quiet hours. */
    val activeNight: Boolean = night,
)

/**
 * Side task [index] of step [step] placed in time: hands-on from [start] to [activeEnd], then [wait] minutes
 * until the step starts at [end].
 */
data class SideSlot(
    val step: Int,
    val index: Int,
    val task: SideTask,
    val start: ZonedDateTime,
    val activeEnd: ZonedDateTime,
    val end: ZonedDateTime,
    val wait: Int,
    val night: Boolean,
)

/** A plan placed in time. Needs at least one step. */
data class Schedule(val slots: List<Slot>, val sides: List<SideSlot> = emptyList()) {
    /** Start of the main line (the first step). */
    val mainStart: ZonedDateTime get() = slots.first().start

    /** Start of the whole bake: the first step or a side task before it. */
    val start: ZonedDateTime get() = sides.minOfOrNull { it.start }?.takeIf { it.isBefore(mainStart) } ?: mainStart
    val end: ZonedDateTime get() = slots.last().waitEnd
    val conflicts get() = slots.count { it.night } + sides.count { it.night }

    /** Side tasks of step [i], in time order. */
    fun sidesOf(i: Int) = sides.filter { it.step == i }.sortedBy { it.start }
}

/** A calendar entry shown next to the plan (read-only). */
data class CalendarEvent(
    val title: String,
    val begin: Instant,
    val end: Instant,
    val allDay: Boolean = false,
    /** ARGB colour of the calendar. */
    val color: Int = 0xFF6E6255.toInt(),
)

/** Waits to start with: the ideal ones (0 where a step has no wait). */
fun idealWaits(plan: BakePlan): List<Int> = plan.steps.map { it.wait?.ideal ?: 0 }

fun totalMinutes(plan: BakePlan, waits: List<Int>): Int =
    plan.steps.indices.sumOf { plan.steps[it].active + (if (plan.steps[it].wait == null) 0 else waits[it]) }

/**
 * Places [plan] so that it starts (or ends, see [anchor]) at [at]. The start is that of the whole bake, side tasks
 * before the first step included.
 */
fun schedule(plan: BakePlan, waits: List<Int>, at: ZonedDateTime, anchor: Anchor, quiet: QuietHours): Schedule {
    if (anchor == Anchor.END) return place(plan, waits, at.minusMinutes(totalMinutes(plan, waits).toLong()), quiet)
    var s = place(plan, waits, at, quiet)
    // Side tasks reach back before the first step: move the main line so that the earliest one starts at [at].
    repeat(3) {
        val late = java.time.Duration.between(s.start, at).toMinutes()
        if (late == 0L) return s
        s = place(plan, waits, s.mainStart.plusMinutes(late), quiet)
    }
    return s
}

/** Side tasks of [slots]: each with the wait closest to its ideal that keeps its hands-on time out of the night. */
private fun placeSides(slots: List<Slot>, quiet: QuietHours): List<SideSlot> = slots.flatMap { slot ->
    slot.step.before.mapIndexed { k, task ->
        val wait = waitChoices(task.wait, task.wait.ideal).firstOrNull { c ->
            !touchesQuiet(slot.start.minusMinutes(task.lead(c).toLong()), task.active, quiet)
        }
        val w = wait ?: task.wait.ideal
        val start = slot.start.minusMinutes(task.lead(w).toLong())
        SideSlot(slot.index, k, task, start, start.plusMinutes(task.active.toLong()), slot.start, w, wait == null)
    }
}

/** The main line starting at [mainStart], with its side tasks. */
private fun place(plan: BakePlan, waits: List<Int>, mainStart: ZonedDateTime, quiet: QuietHours): Schedule {
    var t = mainStart
    val slots = plan.steps.mapIndexed { i, s ->
        val activeEnd = t.plusMinutes(s.active.toLong())
        val w = if (s.wait == null) 0 else waits[i]
        val waitEnd = activeEnd.plusMinutes(w.toLong())
        val folds = foldsAt(s.wait, w, activeEnd, quiet)
        val own = touchesQuiet(t, s.active, quiet)
        Slot(i, s, t, activeEnd, waitEnd, w, own || folds.any { it.second }, folds, own).also { t = waitEnd }
    }
    return Schedule(slots, placeSides(slots, quiet))
}

/** The folds of a wait of [minutes] that starts at [from], each with whether it touches the quiet hours. */
fun foldsAt(wait: Wait?, minutes: Int, from: ZonedDateTime, quiet: QuietHours): List<Pair<ZonedDateTime, Boolean>> {
    val f = wait?.folds ?: return emptyList()
    return wait.foldOffsets(minutes).map { o -> from.plusMinutes(o.toLong()).let { it to touchesQuiet(it, f.active, quiet) } }
}

/**
 * The plan with the folds written out as steps of their own (for a running bake: each gets its alarm).
 * The wait is cut at the folds; only the part after the last fold keeps the room to stretch.
 */
fun expandFolds(plan: BakePlan, waits: List<Int>): Pair<BakePlan, List<Int>> {
    val steps = mutableListOf<PlanStep>()
    val out = mutableListOf<Int>()
    plan.steps.forEachIndexed { i, s ->
        val w = s.wait
        val offsets = w?.foldOffsets(waits[i]).orEmpty()
        if (w == null || offsets.isEmpty()) {
            steps += s
            out += waits[i]
            return@forEachIndexed
        }
        val f = w.folds!!
        fun fixed(m: Int) = Wait(w.name, m, m, m, w.step)
        steps += s.copy(wait = fixed(offsets[0]))
        out += offsets[0]
        offsets.forEachIndexed { k, o ->
            val next = offsets.getOrNull(k + 1)
            if (next != null) {
                val m = next - o - f.active
                steps += PlanStep(f.name, f.active, fixed(m))
                out += m
            } else {
                val rest = waits[i] - o - f.active
                val min = minOf(rest, maxOf(0, w.min - o - f.active))
                val max = maxOf(rest, w.max - o - f.active)
                steps += PlanStep(f.name, f.active, Wait(w.name, min, rest.coerceIn(min, max), max, w.step))
                out += rest
            }
        }
    }
    return BakePlan(plan.version, steps) to out
}

/** True if any minute of a hands-on time of [minutes] starting at [start] lies in the quiet hours. */
fun touchesQuiet(start: ZonedDateTime, minutes: Int, quiet: QuietHours): Boolean {
    if (quiet.start == quiet.end) return false
    var t = start
    repeat(maxOf(1, minutes)) {
        if (quiet.contains(t.hour * 60 + t.minute)) return true
        t = t.plusMinutes(1)
    }
    return false
}

/** One −/+ press on a wait, kept within min and max. */
fun nudgeWait(wait: Wait, current: Int, longer: Boolean): Int {
    val step = wait.step.coerceAtLeast(1)
    return (if (longer) current + step else current - step).coerceIn(wait.min, wait.max)
}

/** Next full quarter hour at or after [now] (seconds dropped). */
fun roundUpToQuarter(now: ZonedDateTime): ZonedDateTime {
    val t = now.truncatedTo(ChronoUnit.MINUTES).let { if (it.isBefore(now)) it.plusMinutes(1) else it }
    val rest = t.minute % 15
    return if (rest == 0) t else t.plusMinutes((15 - rest).toLong())
}

/** Suggested start: the first quarter hour from [now] (within a day) without hands-on time at night. */
fun suggestStart(plan: BakePlan, waits: List<Int>, now: ZonedDateTime, quiet: QuietHours): ZonedDateTime {
    val first = roundUpToQuarter(now)
    return (0..24 * 60 step 15).asSequence()
        .map { first.plusMinutes(it.toLong()) }
        .firstOrNull { schedule(plan, waits, it, Anchor.START, quiet).conflicts == 0 } ?: first
}

/** Result of [findQuietPlan]: a start and the waits to use. */
data class QuietFix(val start: ZonedDateTime, val waits: List<Int>)

/**
 * Searches the start closest to [start] (in [grid]-minute steps, at most [range] minutes away) at which no
 * hands-on step falls into the quiet hours, stretching or shortening waits within their limits where that helps.
 * Null if there is none.
 */
fun findQuietPlan(
    plan: BakePlan,
    waits: List<Int>,
    start: ZonedDateTime,
    quiet: QuietHours,
    range: Int = 12 * 60,
    grid: Int = 15,
): QuietFix? {
    // Nearest first; on a tie, later before earlier (starting later is usually easier than earlier).
    val offsets = (-range..range step grid).sortedWith(compareBy<Int>({ abs(it) }, { -it }))
    for (o in offsets) {
        val s = start.plusMinutes(o.toLong())
        if (schedule(plan, waits, s, Anchor.START, quiet).conflicts == 0) return QuietFix(s, waits)
        fitWaits(plan, waits, s, quiet)?.let { return QuietFix(s, it) }
    }
    return null
}

/** Greedy: walk the steps and give each wait the value closest to the current one that keeps the next step out of the night. */
private fun fitWaits(plan: BakePlan, waits: List<Int>, start: ZonedDateTime, quiet: QuietHours): List<Int>? {
    val out = waits.toMutableList()
    var t = schedule(plan, waits, start, Anchor.START, quiet).mainStart
    // Side tasks must fit as well (they keep their own waits within their limits).
    fun checked() = out.takeIf { schedule(plan, it, start, Anchor.START, quiet).conflicts == 0 }
    plan.steps.forEachIndexed { i, s ->
        if (touchesQuiet(t, s.active, quiet)) return null
        val activeEnd = t.plusMinutes(s.active.toLong())
        val next = plan.steps.getOrNull(i + 1) ?: return checked()
        val candidates = s.wait?.let { waitChoices(it, waits[i]) } ?: listOf(0)
        val pick = candidates.firstOrNull { c ->
            !touchesQuiet(activeEnd.plusMinutes(c.toLong()), next.active, quiet) &&
                foldsAt(s.wait, c, activeEnd, quiet).none { it.second }
        } ?: return null
        out[i] = pick
        t = activeEnd.plusMinutes(pick.toLong())
    }
    return checked()
}

/** All values a wait can take with −/+ from [current] (plus min and max), nearest first. */
internal fun waitChoices(wait: Wait, current: Int): List<Int> {
    val step = wait.step.coerceAtLeast(1)
    val values = sortedSetOf(wait.min, wait.max, current.coerceIn(wait.min, wait.max))
    var v = current - step
    while (v > wait.min) { values += v; v -= step }
    v = current + step
    while (v < wait.max) { values += v; v += step }
    return values.sortedWith(compareBy<Int>({ abs(it - current) }, { it }))
}

/** Time window of the overview bar: one hour of air around the bake, on full hours. */
fun overviewWindow(schedule: Schedule): Pair<ZonedDateTime, ZonedDateTime> {
    val from = schedule.start.minusHours(1).truncatedTo(ChronoUnit.HOURS)
    val end = schedule.end.plusHours(1)
    val to = end.truncatedTo(ChronoUnit.HOURS).let { if (it.isBefore(end)) it.plusHours(1) else it }
    return from to to
}

/** Quiet-hour intervals overlapping [from]..[to], clipped to it. */
fun quietIntervals(from: ZonedDateTime, to: ZonedDateTime, quiet: QuietHours): List<Pair<ZonedDateTime, ZonedDateTime>> {
    if (quiet.start == quiet.end) return emptyList()
    val zone = from.zone
    val result = mutableListOf<Pair<ZonedDateTime, ZonedDateTime>>()
    var day = from.toLocalDate().minusDays(1)
    while (!day.isAfter(to.toLocalDate())) {
        val s = day.atStartOfDay(zone).plusMinutes(quiet.start.toLong())
        val endDay = if (quiet.start > quiet.end) day.plusDays(1) else day
        val e = endDay.atStartOfDay(zone).plusMinutes(quiet.end.toLong())
        val a = if (s.isBefore(from)) from else s
        val b = if (e.isAfter(to)) to else e
        if (a.isBefore(b)) result += a to b
        day = day.plusDays(1)
    }
    return result
}

/** Timed calendar entries that overlap the hands-on time of [slot]. */
fun Slot.clashes(events: List<CalendarEvent>): List<CalendarEvent> {
    val a = start.toInstant()
    val b = (if (activeEnd.isAfter(start)) activeEnd else start.plusMinutes(1)).toInstant()
    return events.filter { !it.allDay && it.begin.isBefore(b) && it.end.isAfter(a) }
}

private val DAYS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

/** "Mo" … "So". */
fun dayShort(t: ZonedDateTime): String = DAYS[t.dayOfWeek.value - 1]

/** "07:00". */
fun clockOf(t: ZonedDateTime): String = "%02d:%02d".format(t.hour, t.minute)
