package de.kanonenwiese.brot.alarm

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import de.kanonenwiese.brot.BrotApp
import de.kanonenwiese.brot.R
import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.starter.Starter
import de.kanonenwiese.brot.ui.dueText
import de.kanonenwiese.brot.ui.fridgeText
import java.time.ZoneId

/** One open notification of the app, with the time at which something has to happen next. */
internal data class GroupEntry(
    val title: String,
    val text: String,
    val at: Long,
    val countDown: Boolean,
    val bakeId: String? = null,
    val starterId: String? = null,
)

/**
 * The app's open notifications, most urgent first: running bakes (their next hands-on step) and the starters
 * whose reminder is showing (due to be refreshed or to go into the fridge). Something already due comes before
 * something still to come.
 */
internal fun groupEntries(bakes: List<Bake>, starters: List<Starter>, now: Long, zone: ZoneId): List<GroupEntry> {
    val fromBakes = bakes.mapNotNull { b ->
        liveState(b, now)?.let { GroupEntry(it.title, it.text, it.`when`, it.countDown, bakeId = b.id) }
    }
    val fromStarters = starters.mapNotNull { s ->
        when {
            s.fridgeDue(now) -> GroupEntry("${s.name} in den Kühlschrank", fridgeText(s, now).orEmpty(), s.fridgeFrom()!!, false, starterId = s.id)
            s.isDue(now, zone) -> GroupEntry(
                "${s.name} auffrischen", dueText(s, now, zone).replaceFirstChar { it.uppercase() },
                s.due(zone).toInstant().toEpochMilli(), false, starterId = s.id,
            )
            else -> null
        }
    }
    return (fromBakes + fromStarters).sortedBy { it.at }
}

/** Sort key inside the group: earlier first (Android sorts the keys as text). */
internal fun sortKey(at: Long): String = "%015d".format(at.coerceAtLeast(0))

/**
 * When Android bundles the app's notifications, the bundle shows the one where something has to happen next:
 * all of them share one group, are ordered by [sortKey], and a summary repeats the most urgent one.
 */
object NotificationGroup {
    const val GROUP = "de.kanonenwiese.brot.OFFEN"
    private const val SUMMARY_ID = 1

    /** Puts [b] into the group, sorted by [at] (the time of its next event). */
    fun join(b: NotificationCompat.Builder, at: Long): NotificationCompat.Builder =
        b.setGroup(GROUP).setSortKey(sortKey(at))

    /** Writes or removes the summary; called after every change of bakes, starters or their notifications. */
    fun update(context: Context, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext as? BrotApp ?: return
        val entries = groupEntries(app.bakes.bakes.value, app.starters.starters.value, now, ZoneId.systemDefault())
        val nm = NotificationManagerCompat.from(context)
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        // A single notification needs no bundle.
        if (entries.size < 2 || !allowed) {
            nm.cancel(SUMMARY_ID)
            return
        }
        val first = entries.first()
        val open = first.bakeId?.let { Alarms.openIntent(context, it) }
            ?: first.starterId?.let { StarterAlarms.openIntent(context, it) }
        val inbox = NotificationCompat.InboxStyle().setSummaryText("${entries.size} offen")
        entries.forEach { inbox.addLine("${it.title} – ${it.text}") }
        val n = NotificationCompat.Builder(context, LiveNotification.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(first.title)
            .setContentText(first.text)
            .setStyle(inbox)
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setSortKey(sortKey(first.at))
            // Only the notifications themselves ring; the summary stays quiet.
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(first.at)
            .setUsesChronometer(first.countDown)
            .setChronometerCountDown(first.countDown)
            .setContentIntent(open)
            .build()
        @Suppress("MissingPermission")
        nm.notify(SUMMARY_ID, n)
    }
}
