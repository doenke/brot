package de.kanonenwiese.brot.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.kanonenwiese.brot.BrotApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Alarm went off, or "Erledigt" / "+15 min" was pressed in the notification. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as BrotApp
        if (intent.action == AlarmCheck.ACTION_TEST) {
            AlarmCheck.ringTest(app)
            return
        }
        val id = intent.getStringExtra(Alarms.EXTRA_BAKE) ?: return
        val step = intent.getIntExtra(Alarms.EXTRA_STEP, -1).takeIf { it >= 0 } ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (intent.action == Alarms.ACTION_DONE || intent.action == Alarms.ACTION_SNOOZE) RingService.stop(app)
                when (intent.action) {
                    Alarms.ACTION_FIRE -> {
                        val bake = app.bakes.update(id) { b ->
                            if (step >= b.size) b.copy(done = b.size, finished = true) else b.reached(step)
                        }
                        if (bake != null) Alarms.ring(app, bake, step)
                    }
                    Alarms.ACTION_PRE -> app.bakes.get(id)?.let { Alarms.preWarn(app, it, step) }
                    Alarms.ACTION_DONE -> Alarms.done(app, id, step)?.let { Alarms.confirm(app, it, "Erledigt. " + Alarms.nextText(it)) }
                    Alarms.ACTION_SNOOZE -> Alarms.snooze(app, id, step)?.let {
                        Alarms.confirm(app, it, "${it.plan.steps[step].name} um ${Alarms.clock(it.starts[step])}")
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/** After a restart or a change of time or time zone, all alarms are set again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED, "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    try {
                        Alarms.rescheduleAll(context.applicationContext as BrotApp)
                        StarterAlarms.rescheduleAll(context.applicationContext as BrotApp)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
