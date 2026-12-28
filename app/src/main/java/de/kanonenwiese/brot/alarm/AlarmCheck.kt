package de.kanonenwiese.brot.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import de.kanonenwiese.brot.R

/** One point of the alarm check: [ok], or what is wrong and where to fix it. */
data class AlarmCheckItem(
    val ok: Boolean,
    val title: String,
    val text: String,
    val fixLabel: String? = null,
    val fix: Intent? = null,
    /** Only a hint (cannot be checked), not counted as a problem. */
    val hint: Boolean = false,
)

/** Everything that can keep an alarm from ringing on time, as far as the app can see it. */
object AlarmCheck {
    fun items(context: Context): List<AlarmCheckItem> {
        val pkg = context.packageName
        val nm = context.getSystemService(NotificationManager::class.java)
        val items = mutableListOf<AlarmCheckItem>()

        val notifications = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (nm.getNotificationChannel("handgriffe")?.importance ?: NotificationManager.IMPORTANCE_HIGH) >= NotificationManager.IMPORTANCE_DEFAULT
        items += AlarmCheckItem(
            notifications, "Benachrichtigungen",
            if (notifications) "Erlaubt." else "Ohne Benachrichtigungen erscheint kein Wecker.",
            "Erlauben", appNotificationSettings(context),
        )

        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.S until Build.VERSION_CODES.TIRAMISU) {
            val exact = context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
            items += AlarmCheckItem(
                exact, "Wecker und Erinnerungen",
                if (exact) "Erlaubt." else "Ohne diese Erlaubnis klingeln Wecker bis zu einigen Minuten zu spät.",
                "Erlauben", Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:$pkg".toUri()),
            )
        }

        if (Build.VERSION.SDK_INT >= 34) {
            val full = nm.canUseFullScreenIntent()
            items += AlarmCheckItem(
                full, "Vollbild-Wecker",
                if (full) "Auf dem Sperrbildschirm erscheint der Wecker groß mit „Erledigt“ und „+15 min“."
                else "Gesperrt erscheint nur eine kleine Benachrichtigung statt des großen Weckers.",
                "Erlauben", Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", "package:$pkg".toUri()),
            )
        }

        val battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(pkg)
        items += AlarmCheckItem(
            battery, "Akku-Optimierung",
            if (battery) "Brot-Timer ist davon ausgenommen." else "Android darf die App schlafen legen – dann können Wecker verspätet kommen.",
            "Ausnehmen",
            @Suppress("BatteryLife") Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:$pkg".toUri()),
        )

        val audio = context.getSystemService(AudioManager::class.java)
        val volume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        items += AlarmCheckItem(
            volume > 0, "Wecker-Lautstärke",
            if (volume > 0) "${volume * 100 / audio.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)} %."
            else "Steht auf null – der Wecker bliebe stumm.",
            "Ton-Einstellungen", Intent(Settings.ACTION_SOUND_SETTINGS),
        )

        if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            items += AlarmCheckItem(
                false, "Samsung: Nie schlafende Apps",
                "Samsung legt Apps zusätzlich schlafen. Unter Akku → Hintergrund-Nutzungslimits → „Nie schlafende Apps“ " +
                    "Brot-Timer hinzufügen. Das kann die App nicht selbst prüfen.",
                "Akku-Einstellungen", samsungBattery(context), hint = true,
            )
        }
        return items
    }

    /** True if something is not right (hints do not count). */
    fun hasProblem(context: Context) = items(context).any { !it.ok && !it.hint }

    private fun appNotificationSettings(context: Context) = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    private fun samsungBattery(context: Context): Intent {
        val samsung = Intent().setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"))
        return if (samsung.resolveActivity(context.packageManager) != null) samsung
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
    }

    // ---- test alarm ----

    const val ACTION_TEST = "de.kanonenwiese.brot.TEST"
    private const val TEST_ID = 4711

    /** A test alarm in [seconds], exactly like a real one (alarm clock, sound, full screen). */
    fun scheduleTest(context: Context, seconds: Int = 10) {
        val am = context.getSystemService(AlarmManager::class.java)
        val time = System.currentTimeMillis() + seconds * 1000L
        val pi = testIntent(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            val show = PendingIntent.getActivity(
                context, 0, context.packageManager.getLaunchIntentForPackage(context.packageName),
                PendingIntent.FLAG_IMMUTABLE,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(time, show), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        }
    }

    private fun testIntent(context: Context) = PendingIntent.getBroadcast(
        context, TEST_ID, Intent(context, AlarmReceiver::class.java).setAction(ACTION_TEST),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun ringTest(context: Context) {
        val text = "So klingt ein Handgriff. Lauter oder leiser über die Wecker-Lautstärke des Handys."
        val b = NotificationCompat.Builder(context, "handgriffe")
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentTitle("Probealarm")
            .setContentText(text)
            .setAutoCancel(true)
            .setTimeoutAfter(5 * 60_000L)
            .addAction(0, "Aus", RingService.stopIntent(context))
        RingService.alarm(context, TEST_ID, b, AlarmContent("Probealarm", text), forMs = 60_000L)
    }
}
