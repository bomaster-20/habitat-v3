package com.habitat.companion.v3.integration.healthconnect

import com.habitat.companion.v3.core.domain.model.IntegrationStatus

/**
 * Dormant Health Connect port contract (ADR-0002).
 *
 * Foreground-only contract: zero background Health Connect permissions
 * (READ_HEALTH_DATA_IN_BACKGROUND is permanently forbidden).
 */
interface HealthConnectPort {
    fun status(): IntegrationStatus = IntegrationStatus.DORMANT
}
