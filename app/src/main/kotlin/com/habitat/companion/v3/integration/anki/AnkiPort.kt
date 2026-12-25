package com.habitat.companion.v3.integration.anki

import com.habitat.companion.v3.core.domain.model.IntegrationStatus

/**
 * Dormant AnkiDroid FlashCardsContract port (ADR-0003).
 *
 * Strictly READ-ONLY contract: zero write, insert, update, or delete methods
 * are permitted (ContentResolver.query only when implemented in a later slice).
 */
interface AnkiPort {
    fun status(): IntegrationStatus = IntegrationStatus.DORMANT
}
