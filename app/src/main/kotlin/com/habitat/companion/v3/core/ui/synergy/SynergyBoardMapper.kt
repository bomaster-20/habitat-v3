package com.habitat.companion.v3.core.ui.synergy

import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedPrivacySanitizer
import com.habitat.companion.v3.core.domain.synergy.SynergyCatalog
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import com.habitat.companion.v3.core.domain.synergy.SynergyRuntimeStatus
import com.habitat.companion.v3.core.domain.synergy.SynergySnapshot

data class SynergyCardDisplay(
    val synergyId: SynergyId,
    val title: String,
    val status: SynergyRuntimeStatus,
    val statusLabel: String,
    val metricLine: String,
    val explanationLine: String,
    val discoveryHint: String,
    val isDiscovered: Boolean,
    val activationCount: Int
)

data class SynergyAdvisoryDisplay(
    val id: String,
    val title: String,
    val body: String,
    val badgeLabel: String
)

data class SynergyBoardState(
    val discoveredCount: Int,
    val totalCount: Int,
    val progressLabel: String,
    val cards: List<SynergyCardDisplay>,
    val advisories: List<SynergyAdvisoryDisplay>,
    val unwiredBuffNotice: String
)

/**
 * Pure-Kotlin Wave 12C mapper for the read-only 7-card Synergy Discovery board.
 * Enforces sanitized copy, honest advisory-only/manual-proof labeling, and explicit notice
 * for parked optional live-buff coordinator hooks.
 * ZERO `android.*` imports.
 */
object SynergyBoardMapper {

    const val UNWIRED_HOOK_NOTICE =
        "Note: Live Synergy XP, Gold, and Combat deltas are computed read-only here. Upstream RPG coordinator multiplier hooks remain unwired."

    const val LIVE_HOOK_NOTICE =
        "Live — active in RPG coordinators (XP, Gold, Boss, Dungeon, and Combat read-only hooks with 1.0x fallback when disabled). Gambling stays isolated; studyProofMasteryTag & revealFullMapForScout remain pending consumers."

    fun buildBoardState(
        snapshot: SynergySnapshot,
        liveHooksWired: Boolean = false
    ): SynergyBoardState {
        val cardById = snapshot.infographicCards.associateBy { it.synergyId }
        val total = SynergyId.entries.size

        val cards = SynergyId.entries.map { id ->
            val spec = SynergyCatalog.ruleFor(id)
            val card = cardById[id]
            val discovery = snapshot.discoveredEntries[id]
            val status = snapshot.statusesById[id] ?: card?.status ?: SynergyRuntimeStatus.MODULE_DISABLED
            SynergyCardDisplay(
                synergyId = id,
                title = WrappedPrivacySanitizer.sanitizeShareText(card?.title ?: spec.title, maxLen = 64),
                status = status,
                statusLabel = statusLabel(status),
                metricLine = WrappedPrivacySanitizer.sanitizeShareText(
                    card?.metricLine ?: if (discovery != null) "${discovery.activationCount} triggers" else "Not triggered yet",
                    maxLen = 64
                ),
                explanationLine = WrappedPrivacySanitizer.sanitizeShareText(
                    card?.explanationLine ?: spec.description,
                    maxLen = 140
                ),
                discoveryHint = WrappedPrivacySanitizer.sanitizeShareText(spec.discoveryHint, maxLen = 120),
                isDiscovered = discovery != null,
                activationCount = discovery?.activationCount ?: 0
            )
        }

        val buffs = snapshot.activeBuffs
        val advisories = buildList {
            if (buffs.examLockdownRecommended) {
                val window = buffs.examWindowLabel?.let {
                    WrappedPrivacySanitizer.sanitizeShareText(it, maxLen = 40)
                } ?: "Exam window"
                val daysText = buffs.examDaysRemaining?.let { " • $it day${if (it == 1) "" else "s"} left" } ?: ""
                add(
                    SynergyAdvisoryDisplay(
                        id = "exam_lockdown",
                        title = "Exam Week Advisory",
                        body = "$window$daysText — tightening/advisory only. Existing Curbox & Friction rules stay enforced.",
                        badgeLabel = "Advisory only"
                    )
                )
            }
            if (buffs.cinemaPassTokenEligible) {
                add(
                    SynergyAdvisoryDisplay(
                        id = "cinema_pass",
                        title = "Cinema Auto-Pass Eligible",
                        body = "Advisory indicator only — never overrides or disables active Curbox hard locks.",
                        badgeLabel = "Advisory only"
                    )
                )
            }
            if (buffs.stagedVoiceProofDraftsCount > 0) {
                val count = buffs.stagedVoiceProofDraftsCount
                add(
                    SynergyAdvisoryDisplay(
                        id = "voice_drafts",
                        title = "$count Voice Proof Draft${if (count == 1) "" else "s"} Staged",
                        body = "Draft — needs manual proof check. No Study Proof is ever auto-approved.",
                        badgeLabel = "Manual review"
                    )
                )
            }
            if (buffs.warRoomSplitActive) {
                add(
                    SynergyAdvisoryDisplay(
                        id = "war_room",
                        title = "War Room Split Active",
                        body = "Phone + tablet LAN sync pair detected. Focus lock boundaries remain unchanged.",
                        badgeLabel = "Read-only"
                    )
                )
            }
        }

        val safeDiscovered = snapshot.discoveredCount.coerceIn(0, total)
        return SynergyBoardState(
            discoveredCount = safeDiscovered,
            totalCount = total,
            progressLabel = "$safeDiscovered / $total discovered",
            cards = cards,
            advisories = advisories,
            unwiredBuffNotice = if (liveHooksWired) LIVE_HOOK_NOTICE else UNWIRED_HOOK_NOTICE
        )
    }

    fun statusLabel(status: SynergyRuntimeStatus): String = when (status) {
        SynergyRuntimeStatus.ACTIVE -> "Active"
        SynergyRuntimeStatus.STANDBY -> "Standby"
        SynergyRuntimeStatus.MODULE_DISABLED -> "Module Off"
        SynergyRuntimeStatus.COOLDOWN -> "Cooldown"
    }
}
