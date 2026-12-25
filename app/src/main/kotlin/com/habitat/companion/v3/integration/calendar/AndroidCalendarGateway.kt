package com.habitat.companion.v3.integration.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.calendar.CalendarDescriptor
import com.habitat.companion.v3.core.domain.calendar.CalendarDomainEngine
import com.habitat.companion.v3.core.domain.calendar.CalendarKeywordConfig
import com.habitat.companion.v3.core.domain.calendar.CalendarSyncPermissionState
import com.habitat.companion.v3.core.domain.calendar.CalendarSyncSnapshot
import com.habitat.companion.v3.core.domain.calendar.CalendarWriteRequest
import com.habitat.companion.v3.core.domain.calendar.CalendarWriteResult
import com.habitat.companion.v3.core.domain.calendar.ExamFileParseResult
import com.habitat.companion.v3.core.domain.calendar.ExamScheduleFileParser
import com.habitat.companion.v3.core.domain.calendar.ExternalCalendarEvent
import com.habitat.companion.v3.core.domain.integration.CalendarAgendaItem
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.tasks.NormalizedHabitatTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground-only `CalendarContract` adapter supporting recurring `Instances` reads,
 * exam-module file imports, `-1h/+1h` Movie/Booking Auto-Pass detection, and strictly opt-in writes.
 *
 * Security invariants:
 * - `writeEnabled` in [CalendarPreferencesStore] defaults strictly to `false` — even if Android
 *   grants `WRITE_CALENDAR`, zero inserts occur unless explicitly enabled.
 * - ZERO Gmail OAuth, ZERO `GET_ACCOUNTS`, ZERO `QUERY_ALL_PACKAGES`, ZERO network calls.
 * - When write mode is disabled or denied, task blocks fall back safely into `localScheduledBlocks`.
 */
class AndroidCalendarGateway(
    private val context: Context,
    private val preferencesStore: CalendarPreferencesStore? = null,
    private val eventBus: HabitatEventBus? = null
) : CalendarGateway {

    private val activationEmitted = AtomicBoolean(false)

    override suspend fun resolvePermissionState(): CalendarSyncPermissionState {
        val readGranted = isPermissionGranted(CalendarContractConstants.PERMISSION_READ_CALENDAR)
        if (!readGranted) return CalendarSyncPermissionState.READ_MISSING
        val writeGranted = isPermissionGranted(CalendarContractConstants.PERMISSION_WRITE_CALENDAR)
        if (!writeGranted) return CalendarSyncPermissionState.READ_ONLY
        val writeOptIn = preferencesStore?.writeEnabled?.first() ?: false
        return if (writeOptIn) {
            CalendarSyncPermissionState.READ_WRITE_READY
        } else {
            CalendarSyncPermissionState.READ_WRITE_DISABLED_BY_USER
        }
    }

    override suspend fun fetchTodayAgenda(
        startOfDayEpochMs: Long,
        endOfDayEpochMs: Long
    ): CalendarSyncResult = withContext(Dispatchers.IO) {
        if (!isPermissionGranted(CalendarContractConstants.PERMISSION_READ_CALENDAR)) {
            return@withContext CalendarSyncResult.PermissionDenied
        }
        try {
            val selectedIds = preferencesStore?.selectedCalendarIds?.first().orEmpty()
            val events = queryInstances(startOfDayEpochMs, endOfDayEpochMs, selectedIds)
            emitActivatedOnce(startOfDayEpochMs)
            val deduped = CalendarDomainEngine.deduplicateEvents(
                events = events,
                targetCalendarId = preferencesStore?.targetCalendarId?.first()
            )
            CalendarSyncResult.Success(
                deduped.filterNot { it.isCancelledOrDeclined }.map { ev ->
                    CalendarAgendaItem(
                        id = ev.instanceKey,
                        title = ev.title.ifBlank { "Untitled Event" },
                        startEpochMs = ev.startEpochMs,
                        endEpochMs = ev.endEpochMs,
                        isAllDay = ev.isAllDay,
                        location = ev.location.orEmpty()
                    )
                }
            )
        } catch (_: SecurityException) {
            CalendarSyncResult.PermissionDenied
        } catch (ex: Exception) {
            CalendarSyncResult.Error(ex.message ?: "Unable to read calendar")
        }
    }

    override suspend fun listCalendars(): List<CalendarDescriptor> = withContext(Dispatchers.IO) {
        if (!isPermissionGranted(CalendarContractConstants.PERMISSION_READ_CALENDAR)) {
            return@withContext emptyList()
        }
        try {
            val cursor = context.contentResolver.query(
                CalendarContractConstants.CALENDARS_URI,
                null,
                null,
                null,
                "${CalendarContractConstants.CAL_DISPLAY_NAME} ASC"
            ) ?: return@withContext emptyList()

            val result = mutableListOf<CalendarDescriptor>()
            cursor.use { cur ->
                while (cur.moveToNext()) {
                    val id = cur.longOrNull(CalendarContractConstants.CAL_ID) ?: continue
                    val visible = (cur.intOrNull(CalendarContractConstants.CAL_VISIBLE) ?: 1) != 0
                    if (!visible) continue
                    val access = cur.intOrNull(CalendarContractConstants.CAL_ACCESS_LEVEL) ?: 0
                    result += CalendarDescriptor(
                        calendarId = id,
                        displayName = cur.stringOrNull(CalendarContractConstants.CAL_DISPLAY_NAME)
                            .orEmpty()
                            .ifBlank { "Calendar $id" },
                        accountName = cur.stringOrNull(CalendarContractConstants.CAL_ACCOUNT_NAME),
                        isVisible = true,
                        isWritable = access >= CalendarContractConstants.ACCESS_CONTRIBUTOR_MIN,
                        isPrimary = (cur.intOrNull(CalendarContractConstants.CAL_IS_PRIMARY) ?: 0) != 0,
                        colorArgb = cur.intOrNull(CalendarContractConstants.CAL_COLOR)
                    )
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun syncSnapshot(
        nowEpochMs: Long,
        zoneId: ZoneId
    ): CalendarSyncSnapshot = withContext(Dispatchers.IO) {
        val permissionState = resolvePermissionState()
        val selectedIds = preferencesStore?.selectedCalendarIds?.first().orEmpty()
        val targetCalId = preferencesStore?.targetCalendarId?.first()
        val keywordConfig = preferencesStore?.keywordConfig?.first() ?: CalendarKeywordConfig()
        val importedExams = preferencesStore?.importedExamModules?.first().orEmpty()
        val syntheticEvents = preferencesStore?.syntheticEvents?.first().orEmpty()
        val syntheticExams = preferencesStore?.syntheticExams?.first().orEmpty()

        val calendars = if (permissionState != CalendarSyncPermissionState.READ_MISSING) {
            listCalendars()
        } else {
            emptyList()
        }

        val lookbackMs = CalendarContractConstants.SYNC_LOOKBACK_DAYS * 86_400_000L
        val lookaheadMs = CalendarContractConstants.SYNC_LOOKAHEAD_DAYS * 86_400_000L
        val osEvents = if (permissionState != CalendarSyncPermissionState.READ_MISSING) {
            runCatching {
                queryInstances(nowEpochMs - lookbackMs, nowEpochMs + lookaheadMs, selectedIds)
            }.getOrDefault(emptyList()).also {
                emitActivatedOnce(nowEpochMs)
            }
        } else {
            emptyList()
        }

        CalendarDomainEngine.buildSyncSnapshot(
            rawEvents = osEvents + syntheticEvents,
            importedExams = importedExams + syntheticExams,
            calendars = calendars,
            permissionState = permissionState,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId,
            targetCalendarId = targetCalId,
            keywordConfig = keywordConfig
        )
    }

    override suspend fun createEvent(
        request: CalendarWriteRequest,
        nowEpochMs: Long
    ): CalendarWriteResult = withContext(Dispatchers.IO) {
        val blockKey = request.habitatTaskKey ?: "cal_${request.startEpochMs}"
        val writeOptIn = preferencesStore?.writeEnabled?.first() ?: false
        if (!writeOptIn) {
            preferencesStore?.saveLocalScheduledBlock(request)
            return@withContext CalendarWriteResult.SkippedWriteDisabled
        }
        if (!isPermissionGranted(CalendarContractConstants.PERMISSION_WRITE_CALENDAR)) {
            preferencesStore?.saveLocalScheduledBlock(request)
            return@withContext CalendarWriteResult.DeniedPermission
        }

        val calendars = listCalendars()
        val resolvedCalId = request.calendarId
            ?.takeIf { id -> calendars.any { it.calendarId == id && it.isWritable } }
            ?: preferencesStore?.targetCalendarId?.first()
                ?.takeIf { id -> calendars.any { it.calendarId == id && it.isWritable } }
            ?: calendars.firstOrNull { it.isWritable && it.isPrimary }?.calendarId
            ?: calendars.firstOrNull { it.isWritable }?.calendarId
            ?: return@withContext CalendarWriteResult.NoWritableCalendar

        // Deduplicate against existing window events before inserting
        val existingWindow = runCatching {
            queryInstances(
                startMs = request.startEpochMs - CalendarDomainEngine.DEDUP_TOLERANCE_MS,
                endMs = request.endEpochMs + CalendarDomainEngine.DEDUP_TOLERANCE_MS,
                selectedCalendarIds = setOf(resolvedCalId)
            )
        }.getOrDefault(emptyList())
        CalendarDomainEngine.isWriteRequestDuplicate(request, existingWindow)?.let { dup ->
            return@withContext CalendarWriteResult.DuplicateSkipped(dup.eventId)
        }

        try {
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, resolvedCalId)
                put(CalendarContract.Events.TITLE, request.title.trim())
                request.description?.takeIf { it.isNotBlank() }?.let {
                    put(CalendarContract.Events.DESCRIPTION, it)
                }
                request.location?.takeIf { it.isNotBlank() }?.let {
                    put(CalendarContract.Events.EVENT_LOCATION, it)
                }
                put(CalendarContract.Events.DTSTART, request.startEpochMs)
                put(CalendarContract.Events.DTEND, request.endEpochMs)
                put(CalendarContract.Events.ALL_DAY, if (request.isAllDay) 1 else 0)
                put(
                    CalendarContract.Events.EVENT_TIMEZONE,
                    request.timeZoneId ?: ZoneId.systemDefault().id
                )
            }
            val insertedUri = context.contentResolver.insert(CalendarContractConstants.EVENTS_URI, values)
                ?: return@withContext CalendarWriteResult.Failed("Calendar provider declined insert.")
            val eventId = insertedUri.lastPathSegment?.toLongOrNull()
                ?: return@withContext CalendarWriteResult.Failed("Calendar provider returned invalid event ID.")
            request.habitatTaskKey?.let { preferencesStore?.removeLocalScheduledBlock(it) }
            emitActivatedOnce(nowEpochMs)
            CalendarWriteResult.Created(eventId = eventId, localBlockKey = blockKey)
        } catch (_: SecurityException) {
            preferencesStore?.saveLocalScheduledBlock(request)
            CalendarWriteResult.DeniedPermission
        } catch (ex: Exception) {
            CalendarWriteResult.Failed(ex.message ?: "Failed to create calendar event.")
        }
    }

    override suspend fun scheduleTaskBlock(
        task: NormalizedHabitatTask,
        zoneId: ZoneId,
        nowEpochMs: Long
    ): CalendarWriteResult {
        val fallbackDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val request = CalendarDomainEngine.planEventFromTask(
            task = task,
            zoneId = zoneId,
            fallbackDate = fallbackDate,
            targetCalendarId = preferencesStore?.targetCalendarId?.first()
        )
        return createEvent(request, nowEpochMs)
    }

    override suspend fun importExamScheduleText(
        rawContent: String,
        fileName: String?,
        zoneId: ZoneId
    ): ExamFileParseResult = withContext(Dispatchers.IO) {
        val result = ExamScheduleFileParser.parse(rawContent, fileName, zoneId)
        if (result.modules.isNotEmpty()) {
            preferencesStore?.setImportedExamModules(result.modules)
        }
        result
    }

    private fun queryInstances(
        startMs: Long,
        endMs: Long,
        selectedCalendarIds: Set<Long>
    ): List<ExternalCalendarEvent> {
        val uriBuilder = CalendarContractConstants.INSTANCES_URI.buildUpon()
        ContentUris.appendId(uriBuilder, startMs)
        ContentUris.appendId(uriBuilder, endMs)

        val cursor = context.contentResolver.query(
            uriBuilder.build(),
            null,
            null,
            null,
            "${CalendarContractConstants.INST_BEGIN} ASC"
        ) ?: return emptyList()

        val events = mutableListOf<ExternalCalendarEvent>()
        cursor.use { cur ->
            while (cur.moveToNext()) {
                val eventId = cur.longOrNull(CalendarContractConstants.INST_EVENT_ID) ?: continue
                val calendarId = cur.longOrNull(CalendarContractConstants.INST_CALENDAR_ID) ?: -1L
                if (selectedCalendarIds.isNotEmpty() && calendarId !in selectedCalendarIds) continue
                val title = cur.stringOrNull(CalendarContractConstants.INST_TITLE).orEmpty()
                if (title.isBlank()) continue
                val begin = cur.longOrNull(CalendarContractConstants.INST_BEGIN) ?: startMs
                val end = cur.longOrNull(CalendarContractConstants.INST_END) ?: begin
                val allDay = (cur.intOrNull(CalendarContractConstants.INST_ALL_DAY) ?: 0) == 1
                val description = cur.stringOrNull(CalendarContractConstants.INST_DESCRIPTION)
                val location = cur.stringOrNull(CalendarContractConstants.INST_LOCATION)
                val status = cur.intOrNull(CalendarContractConstants.INST_STATUS) ?: 0
                val selfStatus = cur.intOrNull(CalendarContractConstants.INST_SELF_ATTENDEE_STATUS) ?: 0
                val cancelled = status == CalendarContractConstants.EVENT_STATUS_CANCELED ||
                    selfStatus == CalendarContractConstants.ATTENDEE_STATUS_DECLINED

                events += ExternalCalendarEvent(
                    instanceKey = "${eventId}_$begin",
                    eventId = eventId,
                    calendarId = calendarId,
                    title = title,
                    description = description,
                    location = location,
                    startEpochMs = begin,
                    endEpochMs = end,
                    isAllDay = allDay,
                    isCancelledOrDeclined = cancelled,
                    sourceUid = cur.stringOrNull(CalendarContractConstants.INST_SYNC_ID),
                    habitatTaskKey = CalendarDomainEngine.extractHabitatTaskKey(description)
                )
            }
        }
        return events
    }

    private fun isPermissionGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun emitActivatedOnce(nowEpochMs: Long) {
        val bus = eventBus ?: return
        if (activationEmitted.compareAndSet(false, true)) {
            bus.tryEmit(
                HabitatEvent.IntegrationActivated(
                    integrationId = HabitatModuleId.CALENDAR.name,
                    timestampEpochMs = nowEpochMs
                )
            )
        }
    }

    private fun Cursor.stringOrNull(column: String): String? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getString(idx) else null
    }

    private fun Cursor.longOrNull(column: String): Long? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else null
    }

    private fun Cursor.intOrNull(column: String): Int? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else null
    }
}
