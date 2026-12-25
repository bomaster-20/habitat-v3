package com.habitat.companion.v3.integration.fitness

import com.habitat.companion.v3.core.domain.model.IntegrationStatus

/**
 * Dormant openGym SAF JSON backup importer port contract (ADR-0002, ADR-0003).
 */
interface FitnessPort {
    fun status(): IntegrationStatus = IntegrationStatus.DORMANT
}
