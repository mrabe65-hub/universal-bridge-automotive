package com.universalbridge.automotive.live

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.universalbridge.automotive.core.model.CalendarAgendaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Queries real upcoming calendar events from Android's [CalendarContract]
 * (Google Calendar, Outlook, local calendars) when `READ_CALENDAR` is granted.
 */
class LiveCalendarRepository(private val context: Context) {
    fun hasCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED

    suspend fun loadUpcomingEvents(limit: Int = 5): List<CalendarAgendaItem>? =
        withContext(Dispatchers.IO) {
            if (!hasCalendarPermission()) return@withContext null

            val nowMs = System.currentTimeMillis()
            val endMs = nowMs + 48L * 60L * 60L * 1000L

            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, nowMs)
            ContentUris.appendId(builder, endMs)

            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.EVENT_LOCATION,
            )

            val formatter = DateTimeFormatter.ofPattern("EEE h:mm a", Locale.US)
            val todayFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
            val zone = ZoneId.systemDefault()
            val todayDate = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()

            runCatching {
                val results = mutableListOf<CalendarAgendaItem>()
                context.contentResolver.query(
                    builder.build(),
                    projection,
                    null,
                    null,
                    "${CalendarContract.Instances.BEGIN} ASC",
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                    val titleCol = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                    val beginCol = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                    val locCol = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)

                    while (cursor.moveToNext() && results.size < limit) {
                        val eventId = if (idCol >= 0) cursor.getLong(idCol).toString() else "${results.size}"
                        val title = (if (titleCol >= 0) cursor.getString(titleCol) else null)
                            ?.takeIf { it.isNotBlank() }
                            ?: "Calendar Event"
                        val beginMs = if (beginCol >= 0) cursor.getLong(beginCol) else nowMs
                        val loc = (if (locCol >= 0) cursor.getString(locCol) else null)
                            ?.trim()
                            .orEmpty()

                        val zoned = Instant.ofEpochMilli(beginMs).atZone(zone)
                        val timeLabel = if (zoned.toLocalDate() == todayDate) {
                            zoned.format(todayFormatter)
                        } else {
                            zoned.format(formatter)
                        }

                        results += CalendarAgendaItem(
                            id = "cal-$eventId-$beginMs",
                            timeLabel = timeLabel,
                            title = title,
                            location = loc.ifBlank { "No location set" },
                            routeId = null,
                        )
                    }
                }
                results
            }.getOrNull()
        }
}
