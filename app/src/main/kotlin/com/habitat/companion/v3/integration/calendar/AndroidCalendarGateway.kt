package com.habitat.companion.v3.integration.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.habitat.companion.v3.core.domain.integration.CalendarAgendaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Read-only foreground query against CalendarContract.Instances (READ_CALENDAR only).
 */
class AndroidCalendarGateway(
    private val context: Context
) : CalendarGateway {

    override suspend fun fetchTodayAgenda(
        startOfDayEpochMs: Long,
        endOfDayEpochMs: Long
    ): CalendarSyncResult = withContext(Dispatchers.IO) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return@withContext CalendarSyncResult.PermissionDenied
        }

        try {
            val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(uriBuilder, startOfDayEpochMs)
            ContentUris.appendId(uriBuilder, endOfDayEpochMs)

            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION
            )

            val items = mutableListOf<CalendarAgendaItem>()
            val cursor = context.contentResolver.query(
                uriBuilder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            ) ?: return@withContext CalendarSyncResult.Success(emptyList())

            cursor.use { cur ->
                val idIdx = cur.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val titleIdx = cur.getColumnIndex(CalendarContract.Instances.TITLE)
                val beginIdx = cur.getColumnIndex(CalendarContract.Instances.BEGIN)
                val endIdx = cur.getColumnIndex(CalendarContract.Instances.END)
                val allDayIdx = cur.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                val locIdx = cur.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                while (cur.moveToNext()) {
                    val eventId = if (idIdx >= 0) cur.getLong(idIdx).toString() else continue
                    val title = if (titleIdx >= 0) cur.getString(titleIdx).orEmpty().ifBlank { "Untitled Event" } else "Event"
                    val begin = if (beginIdx >= 0) cur.getLong(beginIdx) else startOfDayEpochMs
                    val end = if (endIdx >= 0) cur.getLong(endIdx) else begin
                    val allDay = if (allDayIdx >= 0) cur.getInt(allDayIdx) == 1 else false
                    val location = if (locIdx >= 0) cur.getString(locIdx).orEmpty() else ""
                    items.add(
                        CalendarAgendaItem(
                            id = "${eventId}_$begin",
                            title = title,
                            startEpochMs = begin,
                            endEpochMs = end,
                            isAllDay = allDay,
                            location = location
                        )
                    )
                }
            }
            CalendarSyncResult.Success(items)
        } catch (_: SecurityException) {
            CalendarSyncResult.PermissionDenied
        } catch (ex: Exception) {
            CalendarSyncResult.Error(ex.message ?: "Unable to read calendar")
        }
    }
}
