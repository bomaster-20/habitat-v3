package com.habitat.companion.v3.integration.tasks

import android.net.Uri
import com.habitat.companion.v3.core.domain.tasks.TaskRecurrenceKind
import com.habitat.companion.v3.core.domain.tasks.TasksDomainEngine
import java.time.DayOfWeek

/**
 * Verified OpenTasks / Tasks.org provider contract constants matching the repo baseline
 * (`AndroidTasksGateway.kt`, `AndroidManifest.xml`).
 *
 * Optional columns beyond `_id`, `title`, `status`, `due` are always read defensively via
 * `cursor.getColumnIndex(col) >= 0` so schema differences across Tasks.org versions never crash.
 */
object TasksContract {
    const val PACKAGE_TASKS = "org.tasks"
    const val AUTHORITY = "org.tasks.opentasks"

    val TASKS_URI: Uri by lazy { Uri.parse("content://$AUTHORITY/tasks") }
    val LISTS_URI: Uri by lazy { Uri.parse("content://$AUTHORITY/tasklists") }

    const val PERMISSION_READ_TASKS = "org.tasks.permission.READ_TASKS"
    const val PERMISSION_WRITE_TASKS = "org.tasks.permission.WRITE_TASKS"

    // Verified core columns present in existing repo gateway
    const val COL_ID = "_id"
    const val COL_TITLE = "title"
    const val COL_STATUS = "status"
    const val COL_DUE = "due"
    const val STATUS_NEEDS_ACTION = 0
    const val STATUS_COMPLETED = 2

    // Optional OpenTasks columns (guarded via getColumnIndex >= 0 on reads; omitted if unsupported)
    const val COL_UID = "_uid"
    const val COL_LIST_ID = "list_id"
    const val COL_DESCRIPTION = "description"
    const val COL_PRIORITY = "priority"
    const val COL_RRULE = "rrule"
    const val COL_COMPLETED = "completed"
    const val COL_DELETED = "deleted"
    const val COL_LAST_MODIFIED = "last_modified"

    fun rruleFor(
        kind: TaskRecurrenceKind,
        weekendDays: Set<DayOfWeek> = TasksDomainEngine.DEFAULT_WEEKEND_DAYS
    ): String? = TasksDomainEngine.recurrenceToRrule(kind, weekendDays)

    fun recurrenceFrom(
        rrule: String?,
        weekendDays: Set<DayOfWeek> = TasksDomainEngine.DEFAULT_WEEKEND_DAYS
    ): TaskRecurrenceKind = TasksDomainEngine.parseRecurrence(rrule, weekendDays)
}
