package de.kanonenwiese.brot.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import de.kanonenwiese.brot.BrotApp
import de.kanonenwiese.brot.MainActivity
import de.kanonenwiese.brot.R
import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.bake.BakeShare
import de.kanonenwiese.brot.bake.SharedBake
import de.kanonenwiese.brot.plan.formatDuration
import java.time.Instant
import java.time.ZoneId

/** Alarms for the hands-on steps of running bakes, and their notifications. */
object Alarms {
    const val ACTION_FIRE = "de.kanonenwiese.brot.FIRE"
    const val ACTION_DONE = "de.kanonenwiese.brot.DONE"
    const val ACTION_SNOOZE = "de.kanonenwiese.brot.SNOOZE"
    const val EXTRA_BAKE = "bake"
    const val EXTRA_STEP = "step"
    const val SNOOZE_MINUTES = 15

    private const val CHANNEL_ALARM = "handgriffe"
    private const val CHANNEL_STATUS = "stand"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARM, "Handgriffe", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Wecker, wenn ein Handgriff fällig ist"
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                enableVibration(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, "Stand", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Bestätigung nach „Erledigt“ oder „+15 min“"
            },
        )
    }

    // ---- actions shared by the app and the notification buttons ----

    suspend fun start(app: BrotApp, bake: Bake) {
        app.bakes.add(bake)
        schedule(app, bake)
    }

    /** Takes over a shared bake (or updates the copy already here) and sets its alarms. */
    suspend fun import(app: BrotApp, shared: SharedBake): Bake {
        val existing = app.bakes.bakes.value.firstOrNull { it.shareId == shared.id }
        val bake = BakeShare.toBake(shared, existing)
        if (existing == null) app.bakes.add(bake) else app.bakes.update(existing.id) { bake }
        schedule(app, bake)
        return bake
    }

    suspend fun done(app: BrotApp, id: String, step: Int, now: Long = System.currentTimeMillis()): Bake? =
        app.bakes.update(id) { it.markDone(step, now) }?.also { schedule(app, it) }

    suspend fun snooze(app: BrotApp, id: String, step: Int, now: Long = System.currentTimeMillis()): Bake? =
        app.bakes.update(id) { it.snooze(step, SNOOZE_MINUTES, now) }?.also { schedule(app, it) }

    suspend fun remove(app: BrotApp, id: String) {
        app.bakes.get(id)?.let { cancel(app, it) }
        app.bakes.update(id) { null }
        NotificationManagerCompat.from(app).cancel(notificationId(id))
    }

    /** Sets the alarms of all running bakes again (after a restart or a time change). */
    fun rescheduleAll(app: BrotApp) = app.bakes.bakes.value.forEach { schedule(app, it) }

    // ---- AlarmManager ----

    fun schedule(context: Context, bake: Bake) {
        cancel(context, bake)
        val am = context.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        bake.alarms(System.currentTimeMillis()).forEach { (step, time) ->
            val pi = alarmIntent(context, bake.id, step)
            if (exact) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(time, openIntent(context, bake.id)), pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
            }
        }
    }

    fun cancel(context: Context, bake: Bake) {
        val am = context.getSystemService(AlarmManager::class.java)
        for (step in 0..bake.size) am.cancel(alarmIntent(context, bake.id, step))
    }

    private fun alarmIntent(context: Context, id: String, step: Int): PendingIntent =
        broadcast(context, ACTION_FIRE, id, step)

    private fun broadcast(context: Context, action: String, id: String, step: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(action)
            // The data makes every bake/step/action its own PendingIntent.
            .setData("brot://bake/$id/$step/$action".toUri())
            .putExtra(EXTRA_BAKE, id)
            .putExtra(EXTRA_STEP, step)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun openIntent(context: Context, id: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setData("brot://open/$id".toUri())
            .putExtra(EXTRA_BAKE, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    // ---- notifications ----

    fun notificationId(id: String) = id.hashCode()

    private fun canNotify(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Rings: step [step] is due now (or the bread is done when step == size). */
    fun ring(context: Context, bake: Bake, step: Int) {
        if (!canNotify(context)) return
        val b = NotificationCompat.Builder(context, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent(context, bake.id))
            .setAutoCancel(true)
        if (step >= bake.size) {
            b.setContentTitle("${bake.recipeName} ist fertig")
                .setContentText("Raus aus dem Ofen und gut auskühlen lassen.")
        } else {
            val s = bake.plan.steps[step]
            val next = s.wait?.let { " Danach ${it.name} ${formatDuration(bake.waitAfter(step))}." }.orEmpty()
            b.setContentTitle(s.name)
                .setContentText("${bake.recipeName} · jetzt, ${formatDuration(s.active)}.$next")
                .setStyle(NotificationCompat.BigTextStyle().bigText("${bake.recipeName} · jetzt, ${formatDuration(s.active)}.$next"))
                .addAction(0, "Erledigt", broadcast(context, ACTION_DONE, bake.id, step))
                .addAction(0, "+$SNOOZE_MINUTES min", broadcast(context, ACTION_SNOOZE, bake.id, step))
        }
        val n = b.build().apply { flags = flags or android.app.Notification.FLAG_INSISTENT }
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(notificationId(bake.id), n)
    }

    /** Quiet confirmation after a button, replacing the ringing notification. */
    fun confirm(context: Context, bake: Bake, text: String) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(bake.recipeName)
            .setContentText(text)
            .setContentIntent(openIntent(context, bake.id))
            .setAutoCancel(true)
            .setSilent(true)
            .setTimeoutAfter(30 * 60_000L)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(notificationId(bake.id), n)
    }

    /** "Weiter um 14:30: Formen" / "Fertig um 16:20". */
    fun nextText(bake: Bake): String {
        val i = bake.current ?: return "Fertig."
        return "Weiter um ${clock(bake.starts[i])}: ${bake.plan.steps[i].name}"
    }

    fun clock(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).let { "%02d:%02d".format(it.hour, it.minute) }
}
