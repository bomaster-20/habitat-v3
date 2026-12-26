package com.habitat.companion.v3.core.ui.shell

import com.habitat.companion.v3.core.design.components.StoppingCueKind
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedPrivacySanitizer

enum class HomeActionKind {
    RESUME_FOCUS_SESSION,
    REVIEW_STAGED_VOICE_DRAFT,
    CLEAR_ANKI_REVIEW_SHIELD,
    COMPLETE_TOP_TASK,
    START_FOCUS_BLOCK
}

data class HomeNextAction(
    val kind: HomeActionKind,
    val title: String,
    val subtitle: String,
    val ctaLabel: String
)

/**
 * Pure-Kotlin Wave 12B Paved-Path next-action resolver, stopping-cue selector,
 * and privacy-safe Finance display formatter.
 *
 * Guarantees:
 * - Zero Gambling nudges or promotions even when idle.
 * - Zero auto-approval for `VOICE_TO_PROOF_PIPELINE` draft candidates.
 * - Integer-only (`Long`) minor-unit currency formatting with zero merchant/SMS leaks.
 * - ZERO `android.*` imports.
 */
object HabitatHomeNextActionResolver {

    fun resolveNextAction(
        curboxFocusActive: Boolean,
        stagedVoiceDraftCount: Int,
        reviewShieldActive: Boolean,
        topOpenTaskTitle: String?,
        ankiEnabled: Boolean = false
    ): HomeNextAction = when {
        curboxFocusActive -> HomeNextAction(
            kind = HomeActionKind.RESUME_FOCUS_SESSION,
            title = "Focus session active",
            subtitle = "Stay with your current block — lock boundaries stay enforced.",
            ctaLabel = "View Active Block"
        )
        stagedVoiceDraftCount > 0 -> {
            val noun = if (stagedVoiceDraftCount == 1) "draft" else "drafts"
            HomeNextAction(
                kind = HomeActionKind.REVIEW_STAGED_VOICE_DRAFT,
                title = "$stagedVoiceDraftCount proof $noun waiting",
                subtitle = "Draft — needs manual proof check before any credit applies.",
                ctaLabel = "Review Proof Drafts"
            )
        }
        reviewShieldActive && ankiEnabled -> HomeNextAction(
            kind = HomeActionKind.CLEAR_ANKI_REVIEW_SHIELD,
            title = "Anki review shield ready",
            subtitle = "Complete today's review stage to protect your study chain.",
            ctaLabel = "Open Anki Check"
        )
        !topOpenTaskTitle.isNullOrBlank() -> HomeNextAction(
            kind = HomeActionKind.COMPLETE_TOP_TASK,
            title = topOpenTaskTitle.trim(),
            subtitle = "Highest-priority open task right now.",
            ctaLabel = "Add Next Task"
        )
        else -> HomeNextAction(
            kind = HomeActionKind.START_FOCUS_BLOCK,
            title = "Ready for a calm block",
            subtitle = "Add a real task or start a timed focus session.",
            ctaLabel = "Add Real Task"
        )
    }

    fun resolveStoppingCue(
        focusBlockCompletedNow: Boolean,
        timeBankDailyCapReached: Boolean,
        gamblingDailyCapReached: Boolean = false
    ): StoppingCueKind? = when {
        gamblingDailyCapReached -> StoppingCueKind.GAMBLING_DAILY_CAP_REACHED
        timeBankDailyCapReached -> StoppingCueKind.TIME_BANK_CAP_REACHED
        focusBlockCompletedNow -> StoppingCueKind.FOCUS_BLOCK_COMPLETE
        else -> null
    }

    /**
     * Integer-only (`Long`) minor-unit currency summary formatter via [WrappedPrivacySanitizer].
     * Never exposes raw SMS text or merchant names.
     */
    fun formatSignedMinorUnits(
        amountMinorUnits: Long,
        currencyCode: String,
        isCredit: Boolean
    ): String {
        val signed = if (isCredit) kotlin.math.abs(amountMinorUnits) else -kotlin.math.abs(amountMinorUnits)
        val formatted = WrappedPrivacySanitizer.formatMinorUnitsCompact(signed, currencyCode)
        return if (isCredit && !formatted.startsWith("+")) "+$formatted" else formatted
    }

    /**
     * Privacy-safe generic Finance ledger label free of merchant/IBAN/phone strings.
     */
    fun formatSafeCounterpartyCategory(
        sourceLabel: String,
        isCredit: Boolean
    ): String {
        val safeSource = WrappedPrivacySanitizer.sanitizeShareText(sourceLabel, maxLen = 28)
            .ifBlank { "Wallet / Bank" }
        val directionLabel = if (isCredit) "Inflow" else "Outflow"
        return "$safeSource • $directionLabel"
    }
}
