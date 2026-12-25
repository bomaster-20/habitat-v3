package com.habitat.companion.v3.integration.calendar

import com.habitat.companion.v3.core.domain.model.IntegrationStatus

/**
 * Dormant read-only schedule & heatmap calendar port contract (ADR-0002, ADR-0007).
 */
interface CalendarPort {
    fun status(): IntegrationStatus = IntegrationStatus.DORMANT
}
