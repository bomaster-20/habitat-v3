package com.habitat.companion.v3.integration.financealerts

import com.habitat.companion.v3.core.domain.model.IntegrationStatus

/**
 * Dormant on-device Egypt finance alerts port contract (ADR-0005).
 * No SMS listeners, notification listeners, or network calls in Slice 0.
 */
interface FinanceAlertsPort {
    fun status(): IntegrationStatus = IntegrationStatus.DORMANT
}
