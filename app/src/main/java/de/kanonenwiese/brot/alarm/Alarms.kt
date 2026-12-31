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
import de.kanonenwiese.brot.bake.SIDE
import de.kanonenwiese.brot.bake.SharedBake
import de.kanonenwiese.brot.plan.formatDuration
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId

/** Alarms for the hands-on steps of running bakes, and their notifications. */
object Alarms {
    const val ACTION_FIRE = "de.kanonenwiese.brot.FIRE"
    const val ACTION_DONE = "de.kanonenwiese.brot.DONE"
    const val ACTION_SNOOZE = "de.kanonenwiese.brot.SNOOZE"
    const val ACTION_PRE = "de.kanonenwiese.brot.PRE"
    const val EXTRA_BAKE = "bake"
    const val EXTRA_STEP = "step"
    const val SNOOZE_MINUTES = 15

    private const val CHANNEL_ALARM = "handgriffe"
    private const val CHANNEL_PRE = "vorwarnung"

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
        // Confirmations now update the bake's one notification instead.
        nm.deleteNotificationChannel("stand")
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PRE, "Vorwarnung", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Kurzer Hinweis einige Minuten vor dem Handgriff (einstellbar)"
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
        change(app, id) { it.markDone(step, now) }

    suspend fun snooze(app: BrotApp, id: String, step: Int, now: Long = System.currentTimeMillis()): Bake? =
        change(app, id) { it.snooze(step, SNOOZE_MINUTES, now) }

    /** Running wait after [step] set to [minutes]. */
    suspend fun setWait(app: BrotApp, id: String, step: Int, minutes: Int, now: Long = System.currentTimeMillis()): Bake? =
        change(app, id) { it.setWait(step, minutes, now) }

    /** Step [step] is due now ("Schon so weit"). */
    suspend fun bringForward(app: BrotApp, id: String, step: Int, now: Long = System.currentTimeMillis()): Bake? =
        change(app, id) { it.bringForward(step, now) }

    suspend fun undo(app: BrotApp, id: String): Bake? = app.bakes.undo(id)?.also {
        RingService.stop(app)
        schedule(app, it)
    }

    private suspend fun change(app: BrotApp, id: String, change: (Bake) -> Bake): Bake? =
        app.bakes.update(id, undoable = true, change)?.also { schedule(app, it) }

    suspend fun remove(app: BrotApp, id: String) {
        app.bakes.get(id)?.let { cancel(app, it) }
        app.bakes.update(id) { null }
        NotificationManagerCompat.from(app).cancel(notificationId(id))
        de.kanonenwiese.brot.widget.BrotWidget.update(app)
        NotificationGroup.update(app)
    }

    /** Sets the alarms of all running bakes again (after a restart, a time change or new settings). */
    suspend fun rescheduleAll(app: BrotApp) = app.bakes.bakes.value.forEach {
        // Up to 1.4: the countdown was a second notification of its own.
        NotificationManagerCompat.from(app).cancel("live:${it.id}".hashCode())
        schedule(app, it)
    }

    // ---- AlarmManager ----

    suspend fun schedule(app: BrotApp, bake: Bake) {
        cancel(app, bake)
        val am = app.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        val now = System.currentTimeMillis()
        bake.alarms(now).forEach { (step, time) ->
            val pi = alarmIntent(app, bake.id, step)
            if (exact) {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(time, openIntent(app, bake.id)), pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
            }
        }
        // Pre-warnings need not be to the second: allowed while idle, but not shown as an alarm clock.
        val lead = app.settings.settings.first().preAlarm
        bake.preAlarms(now, lead).forEach { (step, time) ->
            val pi = broadcast(app, ACTION_PRE, bake.id, step)
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
            }
        }
        LiveNotification.update(app, bake, now)
    }

    fun cancel(context: Context, bake: Bake) {
        val am = context.getSystemService(AlarmManager::class.java)
        for (step in (0..bake.size) + bake.sides.indices.map { SIDE + it }) {
            am.cancel(alarmIntent(context, bake.id, step))
            am.cancel(broadcast(context, ACTION_PRE, bake.id, step))
        }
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

    /** The one notification of a bake: countdown, pre-warning and alarm all replace each other under this id. */
    fun notificationId(id: String) = id.hashCode()

    private fun canNotify(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Rings: step [step] is due now (or the bread is done when step == size). */
    fun ring(context: Context, bake: Bake, step: Int) {
        if (!canNotify(context)) return
        // Ringing: sorted to the very front of the bundle.
        val b = NotificationGroup.join(NotificationCompat.Builder(context, CHANNEL_ALARM), 0)
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent(context, bake.id))
            .setAutoCancel(true)
        val side = bake.sides.getOrNull(step - SIDE)
        if (side != null) {
            val text = "${bake.recipeName} · nebenbei, ${formatDuration(side.active)}. " +
                "${bake.plan.steps[side.before].name} um ${clock(bake.starts[side.before])}."
            b.setContentTitle(side.name)
                .setContentText(text)
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        text + if (side.ingredients.isEmpty()) "" else "\n" + side.ingredients.joinToString("\n") { "· $it" },
                    ),
                )
                .addAction(0, "Erledigt", broadcast(context, ACTION_DONE, bake.id, step))
                .addAction(0, "+$SNOOZE_MINUTES min", broadcast(context, ACTION_SNOOZE, bake.id, step))
        } else if (step >= bake.size) {
            b.setContentTitle("${bake.recipeName} ist fertig")
                .setContentText("Raus aus dem Ofen und gut auskühlen lassen.")
        } else {
            val s = bake.plan.steps[step]
            val next = s.wait?.let { " Danach ${it.name} ${formatDuration(bake.waitAfter(step))}." }.orEmpty()
            b.setContentTitle(s.name)
                .setContentText("${bake.recipeName} · jetzt, ${formatDuration(s.active)}.$next")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "${bake.recipeName} · jetzt, ${formatDuration(s.active)}.$next" +
                            if (s.ingredients.isEmpty()) "" else "\n" + s.ingredients.joinToString("\n") { "· $it" },
                    ),
                )
                .addAction(0, doneLabel(bake, step), broadcast(context, ACTION_DONE, bake.id, step))
                .addAction(0, "+$SNOOZE_MINUTES min", broadcast(context, ACTION_SNOOZE, bake.id, step))
        }
        val content = if (side != null) {
            AlarmContent(
                side.name,
                "${bake.recipeName} · nebenbei, ${formatDuration(side.active)}. " +
                    "${bake.plan.steps[side.before].name} um ${clock(bake.starts[side.before])}.",
                side.ingredients,
                listOf(
                    "Erledigt" to broadcast(context, ACTION_DONE, bake.id, step),
                    "+$SNOOZE_MINUTES min" to broadcast(context, ACTION_SNOOZE, bake.id, step),
                ),
            )
        } else if (step >= bake.size) {
            AlarmContent("${bake.recipeName} ist fertig", "Raus aus dem Ofen und gut auskühlen lassen.")
        } else {
            val s = bake.plan.steps[step]
            val next = s.wait?.let { "Danach ${it.name} ${formatDuration(bake.waitAfter(step))}." }.orEmpty()
            AlarmContent(
                s.name,
                "${bake.recipeName} · ${formatDuration(s.active)}. $next".trim(),
                s.ingredients,
                listOf(
                    doneLabel(bake, step) to broadcast(context, ACTION_DONE, bake.id, step),
                    "+$SNOOZE_MINUTES min" to broadcast(context, ACTION_SNOOZE, bake.id, step),
                ),
            )
        }
        // Replaces the bake's one notification (the countdown) until a button is pressed.
        RingService.alarm(context, notificationId(bake.id), b, content)
        de.kanonenwiese.brot.widget.BrotWidget.update(context)
        NotificationGroup.update(context)
    }

    /** "In 10 min: Dehnen und Falten" – shortly before a hands-on step; the alarm replaces it. */
    fun preWarn(context: Context, bake: Bake, step: Int, now: Long = System.currentTimeMillis()) {
        if (!canNotify(context)) return
        val side = bake.sides.getOrNull(step - SIDE)
        if (side == null && (step >= bake.size || bake.done > step)) return
        if (side != null && side.done) return
        val at = if (side != null) bake.sideStart(step - SIDE) else bake.starts[step]
        val name = side?.name ?: bake.plan.steps[step].name
        // Not while the bake's notification rings for something else.
        if (RingService.ringing.value) return
        val minutes = ((at - now + 30_000) / 60_000).coerceAtLeast(1)
        val n = NotificationGroup.join(NotificationCompat.Builder(context, CHANNEL_PRE), at)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("In $minutes min: $name")
            .setContentText("${bake.recipeName} · um ${clock(at)}")
            .setContentIntent(openIntent(context, bake.id))
            .addAction(0, "+$SNOOZE_MINUTES min", broadcast(context, ACTION_SNOOZE, bake.id, step))
            .setAutoCancel(true)
            // Counts down like the ongoing notification it replaces; the alarm replaces it in turn.
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setWhen(at)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(notificationId(bake.id), n)
    }

    /** "Im Ofen" for the last step (its alarm rings again when the bread must come out), else "Erledigt". */
    fun doneLabel(bake: Bake, step: Int) = if (step == bake.size - 1) "Im Ofen" else "Erledigt"

    /** Opens the system settings of the notification channels (sound, vibration). */
    fun channelSettings(context: Context): Intent =
        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)

    /** "Weiter um 14:30: Formen" / "Fertig um 16:20". */
    fun nextText(bake: Bake): String {
        if (bake.inOven) return "Im Ofen bis ${clock(bake.end)}"
        val i = bake.current ?: return "Fertig."
        return "Weiter um ${clock(bake.starts[i])}: ${bake.plan.steps[i].name}"
    }

    fun clock(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).let { "%02d:%02d".format(it.hour, it.minute) }
}
