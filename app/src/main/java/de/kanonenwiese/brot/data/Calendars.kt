package de.kanonenwiese.brot.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import de.kanonenwiese.brot.plan.CalendarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

/** A calendar on the device (from any account: Google, DAVx⁵, local …). */
data class DeviceCalendar(val id: Long, val name: String, val account: String, val color: Int)

/** Reads the device calendars through CalendarContract. Read-only; without permission everything is empty. */
class CalendarRepository(private val context: Context) {
    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun calendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
        )
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI, projection, "${CalendarContract.Calendars.VISIBLE} = 1", null,
                "${CalendarContract.Calendars.ACCOUNT_NAME}, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME}",
            )?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(DeviceCalendar(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getInt(3)))
                    }
                }
            }
        }.getOrNull() ?: emptyList()
    }

    /** Entries of the given calendars between [from] and [to], recurring ones expanded. */
    suspend fun events(ids: Set<Long>, from: Instant, to: Instant): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (ids.isEmpty() || !hasPermission()) return@withContext emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from.toEpochMilli())
            ContentUris.appendId(it, to.toEpochMilli())
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.CALENDAR_ID,
        )
        runCatching {
            context.contentResolver.query(uri, projection, null, null, CalendarContract.Instances.BEGIN)?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        if (c.getLong(5) !in ids) continue
                        add(
                            CalendarEvent(
                                title = c.getString(0)?.takeIf { it.isNotBlank() } ?: "(ohne Titel)",
                                begin = Instant.ofEpochMilli(c.getLong(1)),
                                end = Instant.ofEpochMilli(c.getLong(2)),
                                allDay = c.getInt(3) == 1,
                                color = c.getInt(4),
                            ),
                        )
                    }
                }
            }
        }.getOrNull() ?: emptyList()
    }
}
