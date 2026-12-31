package de.kanonenwiese.brot.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import de.kanonenwiese.brot.R
import de.kanonenwiese.brot.bake.Bake

/** What the ongoing notification of a running bake says at [now]; null when there is nothing left. */
internal data class LiveState(val title: String, val text: String, val `when`: Long, val countDown: Boolean)

internal fun liveState(bake: Bake, now: Long): LiveState? {
    if (bake.inOven) {
        return LiveState("Im Ofen · ${bake.recipeName}", "Raus um ${Alarms.clock(bake.end)}", bake.end, countDown = true)
    }
    val i = bake.current ?: return null
    val start = bake.starts[i]
    val step = bake.plan.steps[i]
    // The next side task, if it comes before the next step (or is due while the main line waits).
    val side = bake.openSides().firstOrNull()?.takeIf { (_, t) -> now < start && t < start }
    if (side != null) {
        val (k, t) = side
        val s = bake.sides[k]
        val step2 = bake.plan.steps[s.before]
        return if (now < t) {
            val waiting = if (i == 0) "Start" else bake.plan.steps[i - 1].wait?.name ?: "Pause"
            LiveState("$waiting · ${bake.recipeName}", "Danach: ${s.name} um ${Alarms.clock(t)}", t, countDown = true)
        } else {
            LiveState("Jetzt: ${s.name}", "${bake.recipeName}. ${step2.name} um ${Alarms.clock(bake.starts[s.before])}.", t, countDown = false)
        }
    }
    return if (now < start) {
        val waiting = if (i == 0) "Start" else bake.plan.steps[i - 1].wait?.name ?: "Pause"
        LiveState("$waiting · ${bake.recipeName}", "Danach: ${step.name} um ${Alarms.clock(start)}", start, countDown = true)
    } else {
        val next = if (i + 1 < bake.size) " Weiter um ${Alarms.clock(bake.starts[i + 1])}." else ""
        LiveState("Jetzt: ${step.name}", "${bake.recipeName}.$next", start, countDown = false)
    }
}

/**
 * Ongoing notification per running bake with a live countdown to the next hands-on step
 * ("Stockgare · noch 1:12 · danach Formen um 14:30"), so the app need not be opened.
 */
object LiveNotification {
    const val CHANNEL = "laufend"

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Laufender Backvorgang", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Countdown bis zum nächsten Handgriff, solange gebacken wird"
                setShowBadge(false)
            },
        )
    }

    private fun id(bakeId: String) = Alarms.notificationId(bakeId)

    fun update(context: Context, bake: Bake, now: Long = System.currentTimeMillis()) {
        de.kanonenwiese.brot.widget.BrotWidget.update(context)
        NotificationGroup.update(context)
        val state = liveState(bake, now)
        if (state == null) {
            cancel(context, bake.id)
            return
        }
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(state.title)
            .setContentText(state.text)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(state.`when`)
            .setUsesChronometer(true)
            .setChronometerCountDown(state.countDown)
            .setContentIntent(Alarms.openIntent(context, bake.id))
            .setGroup(NotificationGroup.GROUP)
            .setSortKey(sortKey(state.`when`))
            // Shown as a "live update" in the status bar where the system supports it (Android 16+).
            .setRequestPromotedOngoing(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id(bake.id), n)
    }

    fun cancel(context: Context, bakeId: String) {
        NotificationManagerCompat.from(context).cancel(id(bakeId))
        de.kanonenwiese.brot.widget.BrotWidget.update(context)
        NotificationGroup.update(context)
    }
}
