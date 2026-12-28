package de.kanonenwiese.brot

import android.app.Application
import de.kanonenwiese.brot.alarm.Alarms
import de.kanonenwiese.brot.bake.BakeStore
import de.kanonenwiese.brot.data.CalendarRepository
import de.kanonenwiese.brot.data.MealieRepository
import de.kanonenwiese.brot.data.SettingsRepository

/** Holds the app-wide singletons (no DI framework needed at this size). */
class BrotApp : Application() {
    val settings by lazy { SettingsRepository(this) }
    val mealie by lazy { MealieRepository(settings) }
    val calendars by lazy { CalendarRepository(this) }
    val bakes by lazy { BakeStore(this) }
    val starters by lazy { de.kanonenwiese.brot.starter.StarterStore(this) }

    override fun onCreate() {
        super.onCreate()
        Alarms.createChannels(this)
        de.kanonenwiese.brot.alarm.StarterAlarms.createChannel(this)
        de.kanonenwiese.brot.alarm.LiveNotification.createChannel(this)
    }
}
