package de.kanonenwiese.brot.alarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Rings like an alarm clock: plays the alarm sound in a loop on the alarm stream (so it is heard even when
 * notifications are muted) and vibrates, until a button is pressed, the app is opened or the given time has passed.
 * The notification itself is posted silently by this service; it stays when the ringing stops.
 */
class RingService : Service() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            halt()
            return START_NOT_STICKY
        }
        val id = intent?.getIntExtra(EXTRA_ID, 0) ?: 0
        @Suppress("DEPRECATION")
        val notification = intent?.getParcelableExtra<Notification>(EXTRA_NOTIFICATION)
        if (notification == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(this, id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        running = this
        ringingState.value = true
        startSound()
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ halt() }, intent.getLongExtra(EXTRA_FOR, LONG_MS))
        return START_NOT_STICKY
    }

    private fun startSound() {
        player?.release()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                setDataSource(this@RingService, uri)
                isLooping = true
                prepare()
                start()
            }
        }.getOrNull()
        vibrator()?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 1200), 0))
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }

    /** Stops sound and vibration right away and leaves the notification in place. */
    @Synchronized
    private fun halt() {
        handler.removeCallbacksAndMessages(null)
        player?.run { runCatching { stop() }; release() }
        player = null
        vibrator()?.cancel()
        if (running === this) running = null
        ringingState.value = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onDestroy() {
        halt()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_NOTIFICATION = "notification"
        private const val EXTRA_FOR = "for"
        private const val ACTION_STOP = "de.kanonenwiese.brot.RING_STOP"

        /** Hands-on steps ring up to 10 minutes, the starter reminders 2 minutes. */
        const val LONG_MS = 10 * 60_000L
        const val SHORT_MS = 2 * 60_000L

        @Volatile private var running: RingService? = null

        private val ringingState = kotlinx.coroutines.flow.MutableStateFlow(false)

        /** True while an alarm rings (the full-screen alarm closes when it turns false). */
        val ringing: kotlinx.coroutines.flow.StateFlow<Boolean> get() = ringingState

        /**
         * Rings for [b] (built with its actions): full-screen alarm with [content] when the phone is locked,
         * a silent notification and the sound from this service. If the service may not start, [b] is posted
         * as a normal notification that repeats the channel's sound.
         */
        fun alarm(context: Context, id: Int, b: androidx.core.app.NotificationCompat.Builder, content: AlarmContent, forMs: Long = LONG_MS) {
            AlarmActivity.attach(context, b, id, content)
            val loud = b.build().apply { flags = flags or Notification.FLAG_INSISTENT }
            b.setDeleteIntent(stopIntent(context))
            if (!start(context, id, b.setSilent(true).build(), forMs)) {
                @Suppress("MissingPermission")
                androidx.core.app.NotificationManagerCompat.from(context).notify(id, loud)
            }
        }

        /**
         * Shows [notification] (built silent) under [id] and rings for at most [forMs].
         * False when the system did not allow it; then the caller posts a normal notification instead.
         */
        fun start(context: Context, id: Int, notification: Notification, forMs: Long = LONG_MS): Boolean {
            val intent = Intent(context, RingService::class.java)
                .putExtra(EXTRA_ID, id).putExtra(EXTRA_NOTIFICATION, notification).putExtra(EXTRA_FOR, forMs)
            return runCatching { ContextCompat.startForegroundService(context, intent) }.isSuccess
        }

        /** Stops ringing at once (before the caller replaces or removes the notification). */
        fun stop(context: Context) {
            running?.halt() ?: context.stopService(Intent(context, RingService::class.java))
        }

        /** For a "Stopp" button and for swiping the notification away. */
        fun stopIntent(context: Context): PendingIntent = PendingIntent.getService(
            context, 0, Intent(context, RingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
