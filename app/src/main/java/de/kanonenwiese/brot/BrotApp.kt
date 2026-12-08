package de.kanonenwiese.brot

import android.app.Application
import de.kanonenwiese.brot.data.CalendarRepository
import de.kanonenwiese.brot.data.MealieRepository
import de.kanonenwiese.brot.data.SettingsRepository

/** Holds the app-wide singletons (no DI framework needed at this size). */
class BrotApp : Application() {
    val settings by lazy { SettingsRepository(this) }
    val mealie by lazy { MealieRepository(settings) }
    val calendars by lazy { CalendarRepository(this) }
}
