package com.habitat.companion.v3.integration.tasks

import com.habitat.companion.v3.core.domain.model.IntegrationStatus

/**
 * Dormant Tasks.org / OpenTasks ContentProvider port contract (ADR-0002, ADR-0003).
 */
interface TasksPort {
    fun status(): IntegrationStatus = IntegrationStatus.DORMANT
}
