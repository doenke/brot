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
import java.time.ZoneId

/** Reminders to refresh the sourdough starters. */
object StarterAlarms {
    const val ACTION_FIRE = "de.kanonenwiese.brot.STARTER_FIRE"
    const val ACTION_FED = "de.kanonenwiese.brot.STARTER_FED"
    const val ACTION_LATER = "de.kanonenwiese.brot.STARTER_LATER"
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
            schedule(app, it)
            NotificationManagerCompat.from(app).cancel(notificationId(id))
        }

    suspend fun fed(app: BrotApp, id: String, now: Long = System.currentTimeMillis()) = change(app, id) { it.fed(now, zone) }

    suspend fun later(app: BrotApp, id: String, now: Long = System.currentTimeMillis()) =
        change(app, id) { it.snooze(now, LATER_MINUTES) }

    suspend fun undo(app: BrotApp, id: String) = app.starters.undo(id)?.also { schedule(app, it) }

    suspend fun remove(app: BrotApp, id: String) {
        app.getSystemService(AlarmManager::class.java).cancel(broadcast(app, ACTION_FIRE, id))
        app.starters.update(id) { null }
        NotificationManagerCompat.from(app).cancel(notificationId(id))
    }

    fun rescheduleAll(app: BrotApp) = app.starters.starters.value.forEach { schedule(app, it) }

    fun schedule(context: Context, starter: Starter) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = broadcast(context, ACTION_FIRE, starter.id)
        am.cancel(pi)
        val time = starter.nextAlarm(System.currentTimeMillis(), zone)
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

    private fun openIntent(context: Context, id: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setData("brot://starter/$id".toUri())
            .putExtra(EXTRA_STARTER, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun notificationId(id: String) = ("starter:$id").hashCode()

    fun remind(context: Context, starter: Starter) {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentTitle("${starter.name} auffrischen")
            .setContentText("Alle ${starter.every} Tage – heute ist es wieder so weit.")
            .setContentIntent(openIntent(context, starter.id))
            .addAction(0, "Aufgefrischt", broadcast(context, ACTION_FED, starter.id))
            .addAction(0, "In 1 h", broadcast(context, ACTION_LATER, starter.id))
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(notificationId(starter.id), n)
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
                }
            } finally {
                pending.finish()
            }
        }
    }
}
