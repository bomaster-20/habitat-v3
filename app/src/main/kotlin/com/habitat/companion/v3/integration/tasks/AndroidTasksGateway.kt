package com.habitat.companion.v3.integration.tasks

import android.content.Context
import android.net.Uri
import com.habitat.companion.v3.core.domain.integration.ExternalTaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Read-only foreground adapter for Tasks.org / OpenTasks (org.tasks.opentasks).
 *
 * Note: attached docs/reference/tasks-org/README.md does not bundle the OpenTasks URI/permission spec,
 * so no unverified custom manifest permission is declared in Slice 3; SecurityException and missing-provider
 * responses are handled gracefully.
 */
class AndroidTasksGateway(
    private val context: Context
) : TasksGateway {

    private companion object {
        const val TASKS_PACKAGE = "org.tasks"
        const val AUTHORITY = "org.tasks.opentasks"
        val TASKS_URI: Uri = Uri.parse("content://$AUTHORITY/tasks")
        const val COL_ID = "_id"
        const val COL_TITLE = "title"
        const val COL_STATUS = "status"
        const val COL_DUE = "due"
        const val STATUS_COMPLETED = 2
    }

    override suspend fun pullReadOnlyTasks(): TasksSyncResult = withContext(Dispatchers.IO) {
        val installed = runCatching {
            context.packageManager.getPackageInfo(TASKS_PACKAGE, 0)
        }.isSuccess
        if (!installed) {
            return@withContext TasksSyncResult.NotInstalled
        }

        try {
            val cursor = context.contentResolver.query(
                TASKS_URI,
                arrayOf(COL_ID, COL_TITLE, COL_STATUS, COL_DUE),
                null,
                null,
                null
            ) ?: return@withContext TasksSyncResult.ProviderUnavailable

            val items = mutableListOf<ExternalTaskItem>()
            cursor.use { cur ->
                val idIdx = cur.getColumnIndex(COL_ID)
                val titleIdx = cur.getColumnIndex(COL_TITLE)
                val statusIdx = cur.getColumnIndex(COL_STATUS)
                val dueIdx = cur.getColumnIndex(COL_DUE)
                while (cur.moveToNext()) {
                    val id = if (idIdx >= 0) cur.getLong(idIdx).toString() else continue
                    val title = if (titleIdx >= 0) cur.getString(titleIdx).orEmpty() else ""
                    if (title.isBlank()) continue
                    val status = if (statusIdx >= 0 && !cur.isNull(statusIdx)) cur.getInt(statusIdx) else 0
                    val due = if (dueIdx >= 0 && !cur.isNull(dueIdx)) cur.getLong(dueIdx) else null
                    items.add(
                        ExternalTaskItem(
                            id = id,
                            title = title,
                            completed = status == STATUS_COMPLETED,
                            dueEpochMs = due
                        )
                    )
                }
            }
            TasksSyncResult.Success(items)
        } catch (_: SecurityException) {
            TasksSyncResult.PermissionDenied
        } catch (_: IllegalArgumentException) {
            TasksSyncResult.ProviderUnavailable
        } catch (ex: Exception) {
            TasksSyncResult.Error(ex.message ?: "Unable to read Tasks.org provider")
        }
    }
}
