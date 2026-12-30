package de.kanonenwiese.brot

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.kanonenwiese.brot.mealie.Ingredient
import de.kanonenwiese.brot.mealie.Instruction
import de.kanonenwiese.brot.mealie.Recipe
import de.kanonenwiese.brot.mealie.RecipeSummary
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.PlanDraft
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.Wait
import de.kanonenwiese.brot.data.DeviceCalendar
import de.kanonenwiese.brot.data.QuietHours
import de.kanonenwiese.brot.plan.CalendarEvent
import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.plan.Anchor
import de.kanonenwiese.brot.plan.idealWaits
import de.kanonenwiese.brot.plan.schedule
import de.kanonenwiese.brot.ui.BakeContent
import de.kanonenwiese.brot.ui.BakeTile
import de.kanonenwiese.brot.bake.BakeShare
import de.kanonenwiese.brot.ui.ImportContent
import de.kanonenwiese.brot.ui.BrotCard
import de.kanonenwiese.brot.ui.CalendarChoice
import de.kanonenwiese.brot.ui.PlanningContent
import de.kanonenwiese.brot.ui.PlanningState
import java.time.ZoneId
import java.time.ZonedDateTime
import de.kanonenwiese.brot.ui.BrotTopBar
import de.kanonenwiese.brot.ui.InstructionsCard
import de.kanonenwiese.brot.ui.PlanSummary
import de.kanonenwiese.brot.ui.RecipeTile
import de.kanonenwiese.brot.ui.StepList
import de.kanonenwiese.brot.ui.theme.BrotTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders screens on the JVM and writes PNGs to app/build/screenshots – a look at the UI without an
 * emulator. Not a pixel comparison: the test only fails if rendering crashes.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val plan = BakePlan(
        steps = listOf(
            PlanStep("Vorteig ansetzen", 10, Wait("Vorteig reift", 720, 900, 960, 30)),
            PlanStep(
                "Hauptteig kneten", 15, Wait("Stockgare", 120, 180, 240, folds = de.kanonenwiese.brot.plan.Folds(2)),
                ingredients = listOf("200 g Weizenmehl 1050", "12 g Salz"),
                before = listOf(
                    de.kanonenwiese.brot.plan.SideTask(
                        "Kochstück kochen", 10, Wait("Kochstück kühlt ab", 120, 240, 720, 30), listOf("50 g Roggenschrot", "150 g Wasser"),
                    ),
                ),
            ),
            PlanStep("Formen", 10, Wait("Stückgare", 60, 60, 60)),
            PlanStep("Backen", 45, before = listOf(de.kanonenwiese.brot.plan.SideTask("Ofen vorheizen", 2, Wait("Ofen heizt vor", 45, 50, 60, 5)))),
        ),
    )
    private val recipe = Recipe(
        id = "r1",
        slug = "roggenmischbrot",
        name = "Roggenmischbrot",
        recipeIngredient = listOf(Ingredient("300 g Roggenmehl 1150"), Ingredient("200 g Weizenmehl 1050"), Ingredient("12 g Salz")),
        recipeInstructions = listOf(
            Instruction(text = "Roggenmehl, Wasser und Anstellgut verrühren. 15 Stunden bei Raumtemperatur reifen lassen."),
            Instruction(title = "Hauptteig", text = "Alle Zutaten 8 Minuten kneten, dann 2–3 Stunden gehen lassen."),
            Instruction(text = "Rund formen und im Gärkorb eine Stunde gehen lassen. Bei 250 °C 45 Minuten backen."),
        ),
    )

    private fun shoot(name: String, content: @Composable () -> Unit) {
        compose.setContent { BrotTheme { Box(Modifier.background(MaterialTheme.colorScheme.background)) { content() } } }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun recipeList() = shoot("rezepte") {
        Scaffold(topBar = { BrotTopBar("Brot-Timer") }) { p ->
            Column(Modifier.padding(p).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("Roggenmischbrot" to "Kräftig, mit Sauerteig", "Baguette" to null, "Dinkelvollkornbrot mit Saaten" to "Über Nacht im Kühlschrank")
                    .forEach { (n, d) -> RecipeTile(RecipeSummary(id = n, slug = n, name = n, description = d)) {} }
            }
        }
    }

    @Test
    fun planSummary() = shoot("plan") {
        Scaffold(topBar = { BrotTopBar("Roggenmischbrot", onBack = {}) }) { p ->
            Column(Modifier.padding(p).padding(16.dp)) { BrotCard(title = "Backplan") { PlanSummary(plan) } }
        }
    }

    @Test
    fun editorPhone() = shoot("editor-handy") {
        val drafts = mutableStateListOf(*PlanDraft.from(plan).toTypedArray()).also { it[0] = it[0].copy(name = "Vorteig aus Anstellgut, Roggenmehl und Wasser ansetzen") }
        Scaffold(topBar = { BrotTopBar("Backplan: Roggenmischbrot", onBack = {}) }) { p ->
            Box(Modifier.padding(p)) { StepList(drafts, recipe, emptyList(), null, showInstructions = true, onDelete = {}) }
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun editorTablet() = shoot("editor-tablet") {
        val drafts = mutableStateListOf(*PlanDraft.from(plan).toTypedArray())
        Scaffold(topBar = { BrotTopBar("Backplan: Roggenmischbrot", onBack = {}) }) { p ->
            Row(Modifier.padding(p).fillMaxSize()) {
                Box(Modifier.weight(1.2f)) { StepList(drafts, recipe, emptyList(), null, showInstructions = false, onDelete = {}) }
                Column(Modifier.weight(1f).padding(16.dp)) { InstructionsCard(recipe) }
            }
        }
    }

    private val zone = ZoneId.of("Europe/Berlin")
    private fun at(day: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone)
    private val events = listOf(
        CalendarEvent("Zahnarzt", at(11, 9).toInstant(), at(11, 10).toInstant(), color = 0xFF3F7CAC.toInt()),
        CalendarEvent("Elternabend", at(11, 19).toInstant(), at(11, 21).toInstant(), color = 0xFF7A9E4E.toInt()),
    )

    private fun planning(name: String, start: ZonedDateTime) = shoot(name) {
        val state = PlanningState(plan, start)
        Scaffold(topBar = { BrotTopBar("Planen: Roggenmischbrot", onBack = {}) }) { p ->
            PlanningContent(Modifier.padding(p), state, state.schedule(QuietHours()), QuietHours(), events)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun planningPhone() = planning("planen-handy", at(11, 6, 45))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun planningTablet() = planning("planen-tablet", at(10, 20))

    @Test
    fun calendars() = shoot("kalender") {
        Column(Modifier.padding(16.dp)) {
            BrotCard(title = "Kalender") {
                CalendarChoice(
                    listOf(
                        DeviceCalendar(1, "Familie", "nextcloud", 0xFF3F7CAC.toInt()),
                        DeviceCalendar(2, "Arbeit", "firma@example.org", 0xFF7A9E4E.toInt()),
                        DeviceCalendar(3, "Feiertage", "Feiertage", 0xFFB8612A.toInt()),
                    ),
                    setOf(1L),
                ) {}
            }
        }
    }

    private val bake = Bake.start(
        "roggenmischbrot", "Roggenmischbrot", plan, idealWaits(plan),
        schedule(plan, idealWaits(plan), at(10, 20), Anchor.START, QuietHours()),
    ).markDone(0, at(10, 20, 10).toInstant().toEpochMilli())

    @Test
    @Config(qualifiers = "w411dp-h1200dp-xxhdpi")
    fun bakePhone() = shoot("backen-handy") {
        Scaffold(topBar = { BrotTopBar("Roggenmischbrot", onBack = {}) }) { p ->
            BakeContent(Modifier.padding(p), bake, QuietHours(), at(11, 9, 30).toInstant().toEpochMilli(), {}, {}, {}, recipeUrl = "https://mealie.example/g/home/r/roggenmischbrot")
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1000dp-xxhdpi")
    fun bakeDue() = shoot("backen-faellig") {
        Scaffold(topBar = { BrotTopBar("Roggenmischbrot", onBack = {}) }) { p ->
            BakeContent(Modifier.padding(p), bake, QuietHours(), bake.starts[1] + 7 * 60_000L, {}, {}, {})
        }
    }

    @Test
    fun bakeTiles() = shoot("laufend") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BakeTile(bake, at(11, 9, 30).toInstant().toEpochMilli()) {}
            BakeTile(bake.copy(done = 4, finished = true), 0L) {}
            val now = at(11, 9, 30).toInstant().toEpochMilli()
            val today = at(11, 9, 30).toLocalDate().toEpochDay()
            de.kanonenwiese.brot.ui.StarterTile(de.kanonenwiese.brot.starter.Starter("a", "Roggensauer", today - 1, 7, 18 * 60), now, {}, {})
            de.kanonenwiese.brot.ui.StarterTile(de.kanonenwiese.brot.starter.Starter("b", "Lievito madre", today + 3, 4, 8 * 60, ripeningSince = now - 9 * 3_600_000L), now, {}, {})
        }
    }

    @Test
    fun importShared() = shoot("geteilt") {
        Scaffold(topBar = { BrotTopBar("Geteilter Backvorgang", onBack = {}) }) { p ->
            ImportContent(Modifier.padding(p), BakeShare.decode(BakeShare.link(bake))!!, null) {}
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h860dp-xxhdpi")
    fun alarmFullScreen() = shoot("wecker") {
        de.kanonenwiese.brot.alarm.AlarmScreen(
            de.kanonenwiese.brot.alarm.AlarmContent(
                "Hauptteig kneten",
                "Roggenmischbrot · 15 min. Danach Stockgare 40 min.",
                listOf("200 g Weizenmehl 1050", "12 g Salz"),
                listOf("Erledigt" to null, "+15 min" to null).map { it.first to android.app.PendingIntent.getBroadcast(
                    androidx.test.core.app.ApplicationProvider.getApplicationContext(), 0, android.content.Intent("x"),
                    android.app.PendingIntent.FLAG_IMMUTABLE,
                ) },
            ),
        ) {}
    }

    @Test
    @Config(qualifiers = "w411dp-h900dp-xxhdpi")
    fun alarmCheck() = shoot("wecker-check") {
        Column(Modifier.padding(16.dp)) {
            de.kanonenwiese.brot.ui.AlarmCheckCard(
                listOf(
                    de.kanonenwiese.brot.alarm.AlarmCheckItem(true, "Benachrichtigungen", "Erlaubt."),
                    de.kanonenwiese.brot.alarm.AlarmCheckItem(true, "Vollbild-Wecker", "Auf dem Sperrbildschirm erscheint der Wecker groß."),
                    de.kanonenwiese.brot.alarm.AlarmCheckItem(
                        false, "Akku-Optimierung", "Android darf die App schlafen legen – dann können Wecker verspätet kommen.",
                        "Ausnehmen", android.content.Intent(),
                    ),
                    de.kanonenwiese.brot.alarm.AlarmCheckItem(true, "Wecker-Lautstärke", "73 %."),
                    de.kanonenwiese.brot.alarm.AlarmCheckItem(
                        false, "Samsung: Nie schlafende Apps", "Unter Akku → Hintergrund-Nutzungslimits → „Nie schlafende Apps“ Brot-Timer hinzufügen.",
                        "Akku-Einstellungen", android.content.Intent(), hint = true,
                    ),
                ),
                onFix = {}, onTest = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h860dp-xxhdpi")
    fun review() = shoot("wie-wars") {
        Column(Modifier.padding(16.dp)) {
            de.kanonenwiese.brot.ui.ReviewCard(
                listOf(
                    de.kanonenwiese.brot.bake.ActualWait(0, "Vorteig reift", 900, 905),
                    de.kanonenwiese.brot.bake.ActualWait(1, "Stockgare", 180, 225),
                    de.kanonenwiese.brot.bake.ActualWait(2, "Stückgare", 60, 60),
                ),
                take = setOf(1), note = "Kruste schön kräftig, Krume etwas fest", stars = 4,
                busy = false, error = null, reviewed = false,
                onTake = { _, _ -> }, onNote = {}, onStars = {}, onSave = {},
            )
        }
    }

    /** The home screen widget, rendered from its RemoteViews (sizes as on a phone, 4 × 2 cells). */
    @Test
    @Config(qualifiers = "w411dp-h900dp-xxhdpi")
    fun widget() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val now = System.currentTimeMillis()
        val rows = listOf(
            de.kanonenwiese.brot.widget.WidgetRow("Stockgare · Roggenmischbrot", "Danach: Dehnen und Falten um 11:25", now + 52 * 60_000L, bakeId = "a"),
            de.kanonenwiese.brot.widget.WidgetRow("Roggensauer", "Fällig seit 18:00", starterId = "b"),
            de.kanonenwiese.brot.widget.WidgetRow("Lievito madre", "In der Gärbox, in den Kühlschrank 02:00–06:00", starterId = "c"),
        )
        val parent = android.widget.FrameLayout(context)
        val view = de.kanonenwiese.brot.widget.BrotWidget.views(context, rows, now).apply(context, parent)
        val d = context.resources.displayMetrics.density
        val w = (360 * d).toInt()
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bitmap = Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(120, 140, 160))
        view.draw(android.graphics.Canvas(bitmap))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "widget.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
