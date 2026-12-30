package de.kanonenwiese.brot.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.runtime.rememberCoroutineScope
import de.kanonenwiese.brot.alarm.Alarms
import de.kanonenwiese.brot.bake.Bake
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.mealie.MealieException
import de.kanonenwiese.brot.plan.Anchor
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.CalendarEvent
import de.kanonenwiese.brot.plan.QuietFix
import de.kanonenwiese.brot.plan.Schedule
import de.kanonenwiese.brot.plan.Slot
import de.kanonenwiese.brot.plan.SideSlot
import androidx.compose.foundation.border
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.plan.clashes
import de.kanonenwiese.brot.plan.clockOf
import de.kanonenwiese.brot.plan.dayShort
import de.kanonenwiese.brot.plan.findQuietPlan
import de.kanonenwiese.brot.plan.formatDuration
import de.kanonenwiese.brot.plan.idealWaits
import de.kanonenwiese.brot.plan.nudgeWait
import de.kanonenwiese.brot.plan.overviewWindow
import de.kanonenwiese.brot.plan.quietIntervals
import de.kanonenwiese.brot.plan.schedule
import de.kanonenwiese.brot.plan.suggestStart
import de.kanonenwiese.brot.ui.theme.Bricolage
import de.kanonenwiese.brot.ui.theme.BrotColors
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

private const val SHIFT = 12 * 60

// Colours of the draft's dark header card.
private object Header {
    val Label = Color(0xFFCDBBA8)
    val Finish = Color(0xFFF2B583)
    val Good = Color(0xFFB9E4C4)
    val Bad = Color(0xFFFFB4A3)
    val Bar = Color(0xFF3A2D22)
    val NightBand = Color(0xFF1A2238)
    val WaitSeg = Color(0xFF6B5240)
    val ActiveNight = Color(0xFFFF6B4A)
}
private val NightRed = Color(0xFFB33A22)
private val Track = Color(0xFFEADFCF)
private val Fill = Color(0xFFD9A77D)
private val ButtonBg = Color(0xFFF4ECE0)
private val ButtonLine = Color(0xFFDCCDB8)
private val TimelineLine = Color(0xFFE3D6C3)

/** Moon from the draft (stroke icon). */
internal val Moon: ImageVector = ImageVector.Builder("Mond", 24.dp, 24.dp, 24f, 24f).addPath(
    pathData = PathParser().parsePathString("M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z").toNodes(),
    stroke = SolidColor(Color.Black),
    strokeLineWidth = 2f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
).build()

/** What the user is planning right now. Not stored yet (bakes come with the alarms). */
class PlanningState(val plan: BakePlan, suggestion: ZonedDateTime) {
    var waits by mutableStateOf(idealWaits(plan))
    var anchor by mutableStateOf(Anchor.START)
    /** Time picked by the user (or suggested); the slider moves ±12 h around it. */
    var base by mutableStateOf(suggestion)
    var suggested by mutableStateOf(true)
    var offset by mutableIntStateOf(0)

    val at: ZonedDateTime get() = base.plusMinutes(offset.toLong())

    fun schedule(quiet: QuietHours): Schedule = schedule(plan, waits, at, anchor, quiet)

    fun pick(anchor: Anchor, time: ZonedDateTime) {
        this.anchor = anchor
        base = time
        offset = 0
        suggested = false
    }

    fun nudge(index: Int, longer: Boolean) {
        val w = plan.steps[index].wait ?: return
        waits = waits.toMutableList().also { it[index] = nudgeWait(w, it[index], longer) }
    }

    fun apply(fix: QuietFix, quiet: QuietHours) {
        waits = fix.waits
        val s = schedule(plan, fix.waits, fix.start, Anchor.START, quiet)
        val target = if (anchor == Anchor.START) s.start else s.end
        val diff = Duration.between(base, target).toMinutes().toInt()
        if (abs(diff) <= SHIFT && diff % 15 == 0) offset = diff else { base = target; offset = 0; suggested = false }
    }
}

@Composable
fun PlanningScreen(slug: String, onBack: () -> Unit, onStarted: (String) -> Unit) {
    val a = app()
    val scope = rememberCoroutineScope()
    var recipe by remember { mutableStateOf(a.mealie.cachedRecipe(slug)) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(slug) {
        if (recipe == null) {
            try { recipe = a.mealie.recipe(slug) } catch (e: MealieException) { error = e.message }
        }
    }
    val settings by a.settings.settings.collectAsState(initial = null)

    Scaffold(topBar = { BrotTopBar(recipe?.name?.let { "Planen: $it" } ?: "Planen", onBack = onBack) }) { padding ->
        val plan = recipe?.usablePlan
        val s = settings
        if (plan == null || plan.steps.isEmpty() || s == null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.TopCenter) {
                when {
                    error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                    recipe != null && s != null -> Text("Für dieses Rezept gibt es noch keinen Backplan.")
                    else -> CircularProgressIndicator()
                }
            }
            return@Scaffold
        }
        val state = remember(plan, s.quiet) {
            PlanningState(plan, suggestStart(plan, idealWaits(plan), ZonedDateTime.now(ZoneId.systemDefault()), s.quiet))
        }
        val sched = state.schedule(s.quiet)
        val (from, to) = overviewWindow(sched)
        val events by produceState(emptyList<CalendarEvent>(), s.calendars, from, to) {
            value = a.calendars.events(s.calendars, from.toInstant(), to.toInstant())
        }
        val r = recipe!!
        val startBake = {
            scope.launch {
                val bake = Bake.start(r.slug, r.name, plan, state.waits, state.schedule(s.quiet))
                Alarms.start(a, bake)
                onStarted(bake.id)
            }
        }
        val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { startBake() }
        PlanningContent(Modifier.padding(padding), state, sched, s.quiet, events, onStart = {
            if (Build.VERSION.SDK_INT >= 33 &&
                a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                startBake()
            }
        })
    }
}

/** The whole planning view; stateless apart from [state], so the screenshot test can show it. */
@Composable
internal fun PlanningContent(
    modifier: Modifier,
    state: PlanningState,
    schedule: Schedule,
    quiet: QuietHours,
    events: List<CalendarEvent>,
    onStart: () -> Unit = {},
) = BoxWithConstraints(modifier) {
    val wide = maxWidth >= 840.dp
    var picking by remember { mutableStateOf<Anchor?>(null) }
    var notFound by remember(schedule) { mutableStateOf(false) }

    val controls: @Composable () -> Unit = {
        PlanHeader(schedule, state.anchor, quiet, events, onPick = { picking = it })
        ShiftSlider(state)
        if (schedule.conflicts > 0) {
            FilledTonalButton(colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ), onClick = {
                val fix = findQuietPlan(state.plan, state.waits, schedule.start, quiet)
                if (fix == null) notFound = true else state.apply(fix, quiet)
            }) {
                Icon(Moon, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Ohne Nachtgriff planen")
            }
            if (notFound) {
                Text(
                    "Innerhalb von ±12 Stunden passt der Plan nicht ganz außerhalb der Nachtruhe.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        } else if (state.waits != idealWaits(state.plan)) {
            TextButton(onClick = { state.waits = idealWaits(state.plan) }) { Text("Wartezeiten auf ideal zurücksetzen") }
        }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) {
            Icon(Icons.Filled.Notifications, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Backen starten und Wecker stellen", fontSize = 16.sp)
        }
    }

    if (wide) {
        ContentColumn(maxWidth = 1200) {
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column(
                    Modifier.width(420.dp).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) { controls() }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
                    Timeline(schedule, events, state::nudge)
                }
            }
        }
    } else {
        ContentColumn {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                controls()
                Timeline(schedule, events, state::nudge)
            }
        }
    }

    picking?.let { which ->
        TimeChoiceDialog(
            title = if (which == Anchor.START) "Wann fängst du an?" else "Wann soll das Brot fertig sein?",
            initial = if (which == Anchor.START) schedule.start else schedule.end,
            onDismiss = { picking = null },
            onDone = { state.pick(which, it); picking = null },
        )
    }
}

@Composable
private fun PlanHeader(schedule: Schedule, anchor: Anchor, quiet: QuietHours, events: List<CalendarEvent>, onPick: (Anchor) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(BrotColors.Dark).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HeaderTime("Start", schedule.start, BrotColors.Ground, anchor == Anchor.START, Modifier.weight(1f)) { onPick(Anchor.START) }
            HeaderTime("Brot fertig", schedule.end, Header.Finish, anchor == Anchor.END, Modifier.weight(1f)) { onPick(Anchor.END) }
        }
        val n = schedule.conflicts
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (n == 0) {
                Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = Header.Good)
                Text("Alle Handgriffe außerhalb der Nachtruhe", color = Header.Good, fontSize = 13.sp)
            } else {
                Icon(Moon, null, Modifier.size(16.dp), tint = Header.Bad)
                Text(
                    if (n == 1) "1 Handgriff fällt in die Nachtruhe" else "$n Handgriffe fallen in die Nachtruhe",
                    color = Header.Bad,
                    fontSize = 13.sp,
                )
            }
        }
        OverviewBar(schedule, quiet, events)
    }
}

@Composable
private fun HeaderTime(label: String, time: ZonedDateTime, color: Color, fixed: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (fixed) "$label · fest" else label, color = Header.Label, fontSize = 12.sp)
            Icon(Icons.Filled.Edit, "$label ändern", Modifier.size(12.dp), tint = Header.Label)
        }
        Text(
            "${dayShort(time)} ${clockOf(time)}",
            color = color,
            fontFamily = Bricolage,
            fontWeight = FontWeight.SemiBold,
            fontSize = 24.sp,
        )
    }
}

/** Night bands, hands-on steps (red at night), waits, calendar entries and 6-hour ticks. */
@Composable
internal fun OverviewBar(schedule: Schedule, quiet: QuietHours, events: List<CalendarEvent>) {
    val (from, to) = overviewWindow(schedule)
    val span = Duration.between(from, to).toMinutes().toFloat()
    fun frac(t: ZonedDateTime) = (Duration.between(from, t).toMinutes() / span).coerceIn(0f, 1f)
    fun frac(t: java.time.Instant) = frac(t.atZone(from.zone))
    val nights = quietIntervals(from, to, quiet)
    val timed = events.filter { !it.allDay }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp)).background(Header.Bar)) {
            val w = size.width
            val dp = density
            nights.forEach { (a, b) ->
                drawRect(Header.NightBand, Offset(frac(a) * w, 0f), Size((frac(b) - frac(a)) * w, size.height))
            }
            timed.forEach { e ->
                val x0 = frac(e.begin) * w
                val x1 = frac(e.end) * w
                if (x1 > x0) drawRect(Color(e.color).copy(alpha = 0.9f), Offset(x0, size.height - 4 * dp), Size(maxOf(x1 - x0, 2 * dp), 4 * dp))
            }
            schedule.slots.forEach { s ->
                val wa = frac(s.activeEnd) * w
                val wb = frac(s.waitEnd) * w
                if (wb > wa) {
                    drawRoundRect(Header.WaitSeg, Offset(wa, 14 * dp), Size(wb - wa, 24 * dp), CornerRadius(4 * dp))
                }
                val a0 = frac(s.start) * w
                val aw = maxOf(frac(s.activeEnd) * w - a0, 5 * dp)
                drawRoundRect(
                    if (s.activeNight) Header.ActiveNight else Header.Finish,
                    Offset(a0, 8 * dp), Size(aw, 36 * dp), CornerRadius(4 * dp),
                )
                s.folds.forEach { (t, night) ->
                    drawRoundRect(
                        if (night) Header.ActiveNight else Header.Finish,
                        Offset(frac(t) * w - 1.5f * dp, 14 * dp), Size(3 * dp, 24 * dp), CornerRadius(1.5f * dp),
                    )
                }
            }
            // Side tasks: a second, thin track below the main line.
            schedule.sides.forEach { s ->
                val a0 = frac(s.start) * w
                val a1 = frac(s.activeEnd) * w
                val e = frac(s.end) * w
                if (e > a1) drawRect(Header.WaitSeg, Offset(a1, 47 * dp), Size(e - a1, 2 * dp))
                drawRoundRect(
                    if (s.night) Header.ActiveNight else Header.Finish,
                    Offset(a0, 45.5f * dp), Size(maxOf(a1 - a0, 4 * dp), 5 * dp), CornerRadius(2 * dp),
                )
            }
        }
        val ticks = buildList {
            var t = from.truncatedTo(ChronoUnit.HOURS)
            while (t.hour % 6 != 0 || t.isBefore(from)) t = t.plusHours(1)
            while (!t.isAfter(to)) {
                val p = frac(t)
                if (p in 0.04f..0.96f) add(Triple(p, if (t.hour == 0) dayShort(t) else "%02d".format(t.hour), t.hour == 0))
                t = t.plusHours(6)
            }
        }
        Layout(
            content = {
                ticks.forEach { (_, label, midnight) ->
                    Text(label, color = Header.Label, fontSize = 10.sp, fontWeight = if (midnight) FontWeight.SemiBold else FontWeight.Normal)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { measurables, constraints ->
            val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
            val height = placeables.maxOfOrNull { it.height } ?: 0
            layout(constraints.maxWidth, height) {
                placeables.forEachIndexed { i, p ->
                    p.place((ticks[i].first * constraints.maxWidth - p.width / 2f).roundToInt(), 0)
                }
            }
        }
    }
}

@Composable
private fun ShiftSlider(state: PlanningState) {
    val off = state.offset
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(if (state.anchor == Anchor.START) "Start verschieben" else "Fertig verschieben", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            val center = if (state.suggested) "Vorschlag" else "wie gewählt"
            Text(
                if (off == 0) center else (if (off > 0) "+" else "−") + formatDuration(abs(off)),
                color = BrotColors.CrustDark,
                fontWeight = FontWeight.Medium,
            )
        }
        Slider(
            value = off.toFloat(),
            onValueChange = { state.offset = (it / 15f).roundToInt() * 15 },
            valueRange = -SHIFT.toFloat()..SHIFT.toFloat(),
            steps = SHIFT * 2 / 15 - 1,
            colors = SliderDefaults.colors(
                thumbColor = BrotColors.Crust,
                activeTrackColor = BrotColors.Crust,
                inactiveTrackColor = Track,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
        Row(Modifier.fillMaxWidth()) {
            val style = MaterialTheme.typography.labelSmall
            Text("−12 h", style = style, color = BrotColors.Muted)
            Text(if (state.suggested) "Vorschlag" else "gewählt", Modifier.weight(1f), style = style, color = BrotColors.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("+12 h", style = style, color = BrotColors.Muted)
        }
    }
}

@Composable
private fun Timeline(schedule: Schedule, events: List<CalendarEvent>, onNudge: (Int, Boolean) -> Unit) {
    val timed = events.filter { !it.allDay }
    Column {
        schedule.slots.forEachIndexed { i, slot ->
            // Entries during this step and its wait; the first step also takes those that began before.
            val from = if (i == 0) null else slot.start.toInstant()
            val until = slot.waitEnd.toInstant()
            val during = timed.filter { (from == null || !it.begin.isBefore(from)) && it.begin.isBefore(until) && it.end.isAfter(schedule.start.toInstant()) }
            schedule.sidesOf(i).forEach { SideItem(it, slot) }
            TimelineItem(slot, slot.clashes(timed), during, onNudge)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeColumn(schedule.end, BrotColors.Crust, top = 4.dp)
            Box(Modifier.width(14.dp).padding(top = 8.dp)) { Box(Modifier.size(14.dp).clip(CircleShape).background(BrotColors.Dark)) }
            Text("Brot fertig", Modifier.padding(top = 5.dp), fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        }
    }
}

@Composable
private fun TimeColumn(t: ZonedDateTime, color: Color, top: androidx.compose.ui.unit.Dp) {
    Column(Modifier.width(58.dp).padding(top = top), horizontalAlignment = Alignment.End) {
        Text(dayShort(t), fontSize = 11.sp, color = BrotColors.Muted)
        Text(clockOf(t), fontFamily = Bricolage, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = color)
    }
}

@Composable
private fun TimelineItem(slot: Slot, clashes: List<CalendarEvent>, during: List<CalendarEvent>, onNudge: (Int, Boolean) -> Unit) {
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TimeColumn(slot.start, if (slot.activeNight) NightRed else BrotColors.Dark, top = 14.dp)
        Column(Modifier.width(14.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(2.dp).height(18.dp).background(TimelineLine))
            Box(Modifier.size(14.dp).clip(CircleShape).background(if (slot.activeNight) Color(0xFFC2412D) else BrotColors.Crust))
            Box(Modifier.width(2.dp).weight(1f).background(TimelineLine))
        }
        Column(Modifier.weight(1f).padding(top = 10.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                border = BorderStroke(1.dp, Color(0xFFEDE3D5)),
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(slot.step.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text("${formatDuration(slot.step.active)} aktiv", fontSize = 12.sp, color = BrotColors.Muted)
                    }
                    if (slot.activeNight) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Moon, null, Modifier.size(14.dp), tint = NightRed)
                            Text("Fällt in die Nachtruhe", color = NightRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    clashes.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.DateRange, null, Modifier.size(14.dp), tint = BrotColors.CrustDark)
                            Text("Gleichzeitig: ${e.title}", color = BrotColors.CrustDark, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            slot.step.wait?.let { WaitRow(it, slot.wait) { longer -> onNudge(slot.index, longer) } }
            slot.step.wait?.folds?.let { f ->
                slot.folds.forEach { (t, night) ->
                    Row(
                        Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (night) NightRed else BrotColors.Crust))
                        Text(
                            "${clockOf(t)} ${f.name}",
                            Modifier.weight(1f),
                            fontSize = 13.sp,
                            color = if (night) NightRed else BrotColors.Dark,
                            fontWeight = FontWeight.Medium,
                        )
                        if (night) Icon(Moon, "in der Nachtruhe", Modifier.size(14.dp), tint = NightRed)
                    }
                }
            }
            during.forEach { EventRow(it, slot.start.zone) }
        }
    }
}

/** A side task in the timeline, shown just before the step it belongs to. */
@Composable
private fun SideItem(side: SideSlot, slot: Slot) {
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TimeColumn(side.start, if (side.night) NightRed else BrotColors.Muted, top = 10.dp)
        Column(Modifier.width(14.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(2.dp).height(16.dp).background(TimelineLine))
            Box(
                Modifier.size(10.dp).clip(CircleShape)
                    .border(2.dp, if (side.night) Color(0xFFC2412D) else BrotColors.Crust, CircleShape),
            )
            Box(Modifier.width(2.dp).weight(1f).background(TimelineLine))
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFF6EFE6),
            modifier = Modifier.weight(1f).padding(top = 6.dp, bottom = 8.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Nebenbei: ${side.task.name}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("${formatDuration(side.task.active)} aktiv", fontSize = 12.sp, color = BrotColors.Muted)
                }
                Text(
                    "${side.task.wait.name.ifBlank { "danach" }} ${formatDuration(side.wait)} bis ${slot.step.name}" +
                        if (side.task.wait.fixed) "" else " (${formatDuration(side.task.wait.min)}–${formatDuration(side.task.wait.max)})",
                    fontSize = 12.sp,
                    color = BrotColors.Muted,
                )
                if (side.night) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Moon, null, Modifier.size(14.dp), tint = NightRed)
                        Text("Fällt in die Nachtruhe", color = NightRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun WaitRow(wait: Wait, value: Int, onNudge: (Boolean) -> Unit) {
    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!wait.fixed) RoundButton("−", "Wartezeit verkürzen", value > wait.min) { onNudge(false) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row {
                Text(wait.name, Modifier.weight(1f), fontSize = 13.sp, color = BrotColors.Muted)
                Text(formatDuration(value), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            if (wait.fixed) {
                Text("feste Dauer", fontSize = 11.sp, color = BrotColors.Muted)
            } else {
                val p = (value - wait.min).toFloat() / (wait.max - wait.min)
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Track)) {
                    Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Fill))
                }
                Row {
                    Text(formatDuration(wait.min), Modifier.weight(1f), fontSize = 11.sp, color = BrotColors.Muted)
                    Text(formatDuration(wait.max), fontSize = 11.sp, color = BrotColors.Muted)
                }
            }
        }
        if (!wait.fixed) RoundButton("+", "Wartezeit verlängern", value < wait.max) { onNudge(true) }
    }
}

@Composable
private fun RoundButton(label: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = ButtonBg,
        border = BorderStroke(1.dp, ButtonLine),
        modifier = Modifier.size(44.dp).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                fontSize = 20.sp,
                color = BrotColors.Dark.copy(alpha = if (enabled) 1f else 0.35f),
            )
        }
    }
}

@Composable
private fun EventRow(e: CalendarEvent, zone: ZoneId) {
    val a = e.begin.atZone(zone)
    val b = e.end.atZone(zone)
    Row(Modifier.padding(horizontal = 4.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color(e.color)))
        Column {
            Text("${dayShort(a)} ${clockOf(a)}–${clockOf(b)}", fontSize = 11.sp, color = BrotColors.Muted)
            Text(e.title, fontSize = 13.sp)
        }
    }
}

/** Day chips (today and the next six days) plus a 24-hour clock. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeChoiceDialog(title: String, initial: ZonedDateTime, onDismiss: () -> Unit, onDone: (ZonedDateTime) -> Unit) {
    val today = LocalDate.now(initial.zone)
    val days = (0L..6L).map { today.plusDays(it) }
    var day by remember { mutableStateOf(initial.toLocalDate().takeIf { it in days } ?: today) }
    val clock = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(days) { d ->
                        val label = when (d) {
                            today -> "Heute"
                            today.plusDays(1) -> "Morgen"
                            else -> "${dayShort(d.atStartOfDay(initial.zone))} ${d.dayOfMonth}."
                        }
                        FilterChip(selected = d == day, onClick = { day = d }, label = { Text(label) })
                    }
                }
                TimePicker(state = clock)
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(ZonedDateTime.of(day, LocalTime.of(clock.hour, clock.minute), initial.zone)) }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
