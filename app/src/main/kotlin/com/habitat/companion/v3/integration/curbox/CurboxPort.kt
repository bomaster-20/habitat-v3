package com.habitat.companion.v3.integration.curbox

import com.habitat.companion.v3.core.domain.model.IntegrationStatus

/**
 * Dormant Curbox goal-lock port contract (ADR-0003).
 *
 * Immutable lock boundary: intentionally exposes ZERO unlock, bypass,
 * pause, skip, or "Turn Off Locks" methods.
 */
interface CurboxPort {
    fun status(): IntegrationStatus = IntegrationStatus.DORMANT
    fun isLocked(): Boolean = false
}
