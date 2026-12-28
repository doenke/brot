package de.kanonenwiese.brot.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import de.kanonenwiese.brot.BrotApp
import de.kanonenwiese.brot.R
import de.kanonenwiese.brot.alarm.Alarms
import de.kanonenwiese.brot.alarm.StarterAlarms
import de.kanonenwiese.brot.alarm.liveState
import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.starter.Starter
import de.kanonenwiese.brot.ui.dueText
import de.kanonenwiese.brot.ui.fridgeText
import java.time.ZoneId

/** One line of the widget; [timer] counts down to (or up from) this time when set. */
internal data class WidgetRow(
    val title: String,
    val text: String,
    val timer: Long? = null,
    val countDown: Boolean = true,
    val bakeId: String? = null,
    val starterId: String? = null,
)

/**
 * What the widget shows: each running bake (next hands-on step with countdown), then sourdough starters
 * that are due, in the proofing box or due within a day. At most [max] rows, the most urgent first.
 */
internal fun widgetRows(bakes: List<Bake>, starters: List<Starter>, now: Long, zone: ZoneId, max: Int = 4): List<WidgetRow> {
    val bakeRows = bakes.mapNotNull { b -> liveState(b, now)?.let { b to it } }
        .sortedBy { (_, s) -> s.`when` }
        .map { (b, s) -> WidgetRow(s.title, s.text, s.`when`, s.countDown, bakeId = b.id) }
    val day = 24 * 3_600_000L
    val starterRows = starters.mapNotNull { s ->
        val fridge = fridgeText(s, now)
        val due = s.isDue(now, zone)
        val next = s.nextAlarm(now, zone)
        when {
            fridge != null -> WidgetRow(s.name, fridge, starterId = s.id) to (s.fridgeFrom() ?: now)
            due -> WidgetRow(s.name, dueText(s, now, zone).replaceFirstChar { it.uppercase() }, starterId = s.id) to now
            next - now <= day -> WidgetRow(s.name, "Auffrischen ${dueText(s, now, zone)}", starterId = s.id) to next
            else -> null
        }
    }.sortedBy { it.second }.map { it.first }
    return (bakeRows + starterRows).take(max)
}

/** Home screen widget: next hands-on steps with a live countdown and the starters that need attention. */
class BrotWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = update(context)

    companion object {
        internal fun views(context: Context, rows: List<WidgetRow>, now: Long): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.removeAllViews(R.id.widget_rows)
            views.setViewVisibility(R.id.widget_empty, if (rows.isEmpty()) View.VISIBLE else View.GONE)
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                views.setOnClickPendingIntent(
                    R.id.widget_root,
                    android.app.PendingIntent.getActivity(context, 0, launch, android.app.PendingIntent.FLAG_IMMUTABLE),
                )
            }
            rows.forEach { r ->
                val row = RemoteViews(context.packageName, R.layout.widget_row)
                row.setTextViewText(R.id.row_title, r.title)
                row.setTextViewText(R.id.row_text, r.text)
                if (r.timer != null) {
                    row.setViewVisibility(R.id.row_timer, View.VISIBLE)
                    row.setChronometer(R.id.row_timer, SystemClock.elapsedRealtime() + (r.timer - now), null, true)
                    row.setChronometerCountDown(R.id.row_timer, r.countDown)
                } else {
                    row.setViewVisibility(R.id.row_timer, View.GONE)
                }
                when {
                    r.bakeId != null -> row.setOnClickPendingIntent(R.id.row, Alarms.openIntent(context, r.bakeId))
                    r.starterId != null -> row.setOnClickPendingIntent(R.id.row, StarterAlarms.openIntent(context, r.starterId))
                }
                views.addView(R.id.widget_rows, row)
            }
            return views
        }

        /** Redraws all widgets; called whenever bakes or starters change and when an alarm goes off. */
        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, BrotWidget::class.java)) }.getOrNull()
            if (ids == null || ids.isEmpty()) return
            val app = context.applicationContext as BrotApp
            val now = System.currentTimeMillis()
            val rows = widgetRows(app.bakes.bakes.value, app.starters.starters.value, now, ZoneId.systemDefault())
            val views = views(context, rows, now)
            manager.updateAppWidget(ids, views)
        }
    }
}
