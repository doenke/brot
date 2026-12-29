package de.kanonenwiese.brot.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import de.kanonenwiese.brot.BrotApp
import de.kanonenwiese.brot.MainActivity
import de.kanonenwiese.brot.R
import de.kanonenwiese.brot.starter.Starter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** "8 h", "8½ h", "45 min". */
internal fun formatHours(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    minutes % 60 == 30 -> "${minutes / 60}½ h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

private fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).let { "%02d:%02d".format(it.hour, it.minute) }

/** Reminders to refresh the sourdough starters. */
object StarterAlarms {
    const val ACTION_FIRE = "de.kanonenwiese.brot.STARTER_FIRE"
    const val ACTION_FED = "de.kanonenwiese.brot.STARTER_FED"
    const val ACTION_LATER = "de.kanonenwiese.brot.STARTER_LATER"
    const val ACTION_FRIDGE = "de.kanonenwiese.brot.STARTER_FRIDGE"
    const val ACTION_FRIDGE_DONE = "de.kanonenwiese.brot.STARTER_FRIDGE_DONE"
    const val ACTION_FRIDGE_LATER = "de.kanonenwiese.brot.STARTER_FRIDGE_LATER"
    const val EXTRA_STARTER = "starter"
    const val LATER_MINUTES = 60

    private const val CHANNEL = "sauerteig"

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Sauerteig", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Erinnerung, den Sauerteig aufzufrischen"
            },
        )
    }

    private val zone get() = ZoneId.systemDefault()

    suspend fun add(app: BrotApp, starter: Starter) {
        app.starters.add(starter)
        schedule(app, starter)
    }

    suspend fun change(app: BrotApp, id: String, change: (Starter) -> Starter): Starter? =
        app.starters.update(id, undoable = true, change)?.also {
            RingService.stop(app)
            schedule(app, it)
            NotificationManagerCompat.from(app).cancel(notificationId(id))
            NotificationManagerCompat.from(app).cancel(fridgeNotificationId(id))
        }

    suspend fun fed(app: BrotApp, id: String, now: Long = System.currentTimeMillis()) = change(app, id) { it.fed(now, zone) }

    suspend fun later(app: BrotApp, id: String, now: Long = System.currentTimeMillis()) =
        change(app, id) { it.snooze(now, LATER_MINUTES) }

    suspend fun inFridge(app: BrotApp, id: String) = change(app, id) { it.inFridge() }

    suspend fun fridgeLater(app: BrotApp, id: String, now: Long = System.currentTimeMillis()) =
        change(app, id) { it.snoozeFridge(now, LATER_MINUTES) }

    suspend fun undo(app: BrotApp, id: String) = app.starters.undo(id)?.also { schedule(app, it) }

    suspend fun remove(app: BrotApp, id: String) {
        app.getSystemService(AlarmManager::class.java).cancel(broadcast(app, ACTION_FIRE, id))
        app.getSystemService(AlarmManager::class.java).cancel(broadcast(app, ACTION_FRIDGE, id))
        app.starters.update(id) { null }
        RingService.stop(app)
        NotificationManagerCompat.from(app).cancel(notificationId(id))
        NotificationManagerCompat.from(app).cancel(fridgeNotificationId(id))
        de.kanonenwiese.brot.widget.BrotWidget.update(app)
        NotificationGroup.update(app)
    }

    fun rescheduleAll(app: BrotApp) = app.starters.starters.value.forEach { schedule(app, it) }

    fun schedule(context: Context, starter: Starter) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = broadcast(context, ACTION_FIRE, starter.id)
        am.cancel(pi)
        val now = System.currentTimeMillis()
        exact(am, starter.nextAlarm(now, zone), pi)
        val fridge = broadcast(context, ACTION_FRIDGE, starter.id)
        am.cancel(fridge)
        starter.nextFridgeAlarm(now)?.let { exact(am, it, fridge) }
        de.kanonenwiese.brot.widget.BrotWidget.update(context)
        NotificationGroup.update(context)
    }

    private fun exact(am: AlarmManager, time: Long, pi: PendingIntent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        }
    }

    private fun broadcast(context: Context, action: String, id: String): PendingIntent {
        val intent = Intent(context, StarterReceiver::class.java)
            .setAction(action)
            .setData("brot://starter/$id/$action".toUri())
            .putExtra(EXTRA_STARTER, id)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun openIntent(context: Context, id: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setData("brot://starter/$id".toUri())
            .putExtra(EXTRA_STARTER, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun notificationId(id: String) = ("starter:$id").hashCode()
    private fun fridgeNotificationId(id: String) = ("fridge:$id").hashCode()

    private fun allowed(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Rings like the bake alarms (2 minutes), with the full-screen alarm when the phone is locked. */
    private fun show(context: Context, id: Int, b: NotificationCompat.Builder, content: AlarmContent) =
        RingService.alarm(context, id, b, content, RingService.SHORT_MS)

    /** "Roggensauer in den Kühlschrank" – after the time in the proofing box. */
    fun remindFridge(context: Context, starter: Starter, now: Long = System.currentTimeMillis()) {
        if (!allowed(context)) return
        val by = starter.fridgeBy() ?: return
        val late = now >= by - 60_000
        val text = if (late) {
            "Er ist jetzt ${formatHours(starter.fridgeMax)} in der Gärbox – ab in den Kühlschrank."
        } else {
            "Er ist ${formatHours(starter.fridgeMin)} in der Gärbox. Spätestens um ${clock(by)} in den Kühlschrank."
        }
        val b = NotificationGroup.join(NotificationCompat.Builder(context, CHANNEL), now)
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentTitle("${starter.name} in den Kühlschrank")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openIntent(context, starter.id))
            .addAction(0, "Im Kühlschrank", broadcast(context, ACTION_FRIDGE_DONE, starter.id))
            .addAction(0, "In 1 h", broadcast(context, ACTION_FRIDGE_LATER, starter.id))
            .setAutoCancel(true)
        show(
            context, fridgeNotificationId(starter.id), b,
            AlarmContent(
                "${starter.name} in den Kühlschrank", text,
                actions = listOf(
                    "Im Kühlschrank" to broadcast(context, ACTION_FRIDGE_DONE, starter.id),
                    "In 1 h" to broadcast(context, ACTION_FRIDGE_LATER, starter.id),
                ),
            ),
        )
    }

    fun remind(context: Context, starter: Starter) {
        if (!allowed(context)) return
        val b = NotificationGroup.join(NotificationCompat.Builder(context, CHANNEL), starter.due(zone).toInstant().toEpochMilli())
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentTitle("${starter.name} auffrischen")
            .setContentText("Alle ${starter.every} Tage – heute ist es wieder so weit.")
            .setContentIntent(openIntent(context, starter.id))
            .addAction(0, "Aufgefrischt", broadcast(context, ACTION_FED, starter.id))
            .addAction(0, "In 1 h", broadcast(context, ACTION_LATER, starter.id))
            .setAutoCancel(true)
        show(
            context, notificationId(starter.id), b,
            AlarmContent(
                "${starter.name} auffrischen", "Alle ${starter.every} Tage – heute ist es wieder so weit.",
                actions = listOf(
                    "Aufgefrischt" to broadcast(context, ACTION_FED, starter.id),
                    "In 1 h" to broadcast(context, ACTION_LATER, starter.id),
                ),
            ),
        )
    }
}

/** Starter reminder went off, or "Aufgefrischt" / "In 1 h" was pressed. */
class StarterReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as BrotApp
        val id = intent.getStringExtra(StarterAlarms.EXTRA_STARTER) ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    StarterAlarms.ACTION_FIRE -> app.starters.get(id)?.let {
                        StarterAlarms.remind(app, it)
                        // Once a day again until it is refreshed.
                        StarterAlarms.schedule(app, it)
                    }
                    StarterAlarms.ACTION_FED -> StarterAlarms.fed(app, id)
                    StarterAlarms.ACTION_LATER -> StarterAlarms.later(app, id)
                    StarterAlarms.ACTION_FRIDGE -> app.starters.get(id)?.let {
                        StarterAlarms.remindFridge(app, it)
                        // The second reminder at the latest time.
                        StarterAlarms.schedule(app, it)
                    }
                    StarterAlarms.ACTION_FRIDGE_DONE -> StarterAlarms.inFridge(app, id)
                    StarterAlarms.ACTION_FRIDGE_LATER -> StarterAlarms.fridgeLater(app, id)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
