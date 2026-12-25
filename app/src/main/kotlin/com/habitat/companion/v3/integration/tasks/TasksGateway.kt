package com.habitat.companion.v3.integration.tasks

import com.habitat.companion.v3.core.domain.integration.ExternalTaskItem

sealed interface TasksSyncResult {
    data class Success(val items: List<ExternalTaskItem>) : TasksSyncResult {
        val openCount: Int get() = items.count { !it.completed }
        val completedCount: Long get() = items.count { it.completed }.toLong()
    }

    data object NotInstalled : TasksSyncResult
    data object PermissionDenied : TasksSyncResult
    data object ProviderUnavailable : TasksSyncResult
    data class Error(val message: String) : TasksSyncResult
}

/**
 * Foreground-only read-only Tasks.org / OpenTasks gateway (ADR-0002, ADR-0003).
 */
interface TasksGateway {
    suspend fun pullReadOnlyTasks(): TasksSyncResult
}
