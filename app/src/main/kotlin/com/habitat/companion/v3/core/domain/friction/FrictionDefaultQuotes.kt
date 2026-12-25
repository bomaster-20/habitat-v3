package com.habitat.companion.v3.core.domain.friction

/**
 * Built-in editable quote pools for Anti-Bum Friction Gates and Curbox tamper callouts.
 * Users may edit, disable, reorder, or add custom quotes — fallback safety nets ensure
 * active pools can never be emptied to bypass friction.
 */
object FrictionDefaultQuotes {

    val DEFAULT_REALITY_CHECK_FALLBACK = FrictionQuoteItem(
        id = "rc_01",
        pool = QuotePoolType.GATE_REALITY_CHECK,
        text = "Your exams do not care that you felt tired for twenty minutes.",
        emoji = "🎯",
        enabled = true,
        sortOrder = 0,
        isBuiltIn = true
    )

    val DEFAULT_VERIFIER_FALLBACK = FrictionQuoteItem(
        id = "tv_01",
        pool = QuotePoolType.TYPED_VERIFIER,
        text = "Am I choosing to be a bum?",
        emoji = "🪞",
        enabled = true,
        sortOrder = 0,
        isBuiltIn = true
    )

    val DEFAULT_TAMPER_FALLBACK = FrictionQuoteItem(
        id = "ct_01",
        pool = QuotePoolType.CURBOX_TAMPER_CALLOUT,
        text = "What the fuck are you doing? Why are you being a bum?",
        emoji = "🚨",
        enabled = true,
        sortOrder = 0,
        isBuiltIn = true
    )

    /** 15 distinct punchy reality-check quotes. */
    val gateRealityCheckQuotes: List<FrictionQuoteItem> = listOf(
        DEFAULT_REALITY_CHECK_FALLBACK,
        FrictionQuoteItem(
            id = "rc_02",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "Cheap dopamine borrows energy from the version of you taking finals.",
            emoji = "⏳",
            enabled = true,
            sortOrder = 1,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_03",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "You set this rule with a clear head. Do not let a bored impulse repeal it.",
            emoji = "🧱",
            enabled = true,
            sortOrder = 2,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_04",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "One real focus block beats an hour of guilt-soaked scrolling.",
            emoji = "⚡",
            enabled = true,
            sortOrder = 3,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_05",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "Nobody remembers the feed they scrolled yesterday. You will remember finishing.",
            emoji = "🧠",
            enabled = true,
            sortOrder = 4,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_06",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "Stand up, drink water, breathe for 20 seconds, then decide if this is worth it.",
            emoji = "💧",
            enabled = true,
            sortOrder = 5,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_07",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "Comfort right now is expensive later. Pay the small price first.",
            emoji = "⚖️",
            enabled = true,
            sortOrder = 6,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_08",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "You did not build a discipline system just to negotiate against yourself.",
            emoji = "🛡️",
            enabled = true,
            sortOrder = 7,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_09",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "If you genuinely need rest, take honest rest — not stealth avoidance.",
            emoji = "🌿",
            enabled = true,
            sortOrder = 8,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_10",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "Future you is watching how you handle the next ten minutes.",
            emoji = "👀",
            enabled = true,
            sortOrder = 9,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_11",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "Hard things shrink the moment you start. Avoidance makes them monstrous.",
            emoji = "🔥",
            enabled = true,
            sortOrder = 10,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_12",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "Raise the bar on your output, not the cap on your distractions.",
            emoji = "📈",
            enabled = true,
            sortOrder = 11,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_13",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "A five-minute excuse easily turns into a wasted evening.",
            emoji = "🕳️",
            enabled = true,
            sortOrder = 12,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_14",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "Earn the break so you can actually enjoy it without a guilty chest.",
            emoji = "🏆",
            enabled = true,
            sortOrder = 13,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "rc_15",
            pool = QuotePoolType.GATE_REALITY_CHECK,
            text = "Close the loophole. Open the notebook. Get one concrete win right now.",
            emoji = "📓",
            enabled = true,
            sortOrder = 14,
            isBuiltIn = true
        )
    )

    /** 5 rotating typed verifier confessions led by `"Am I choosing to be a bum?"`. */
    val typedVerifierQuotes: List<FrictionQuoteItem> = listOf(
        DEFAULT_VERIFIER_FALLBACK,
        FrictionQuoteItem(
            id = "tv_02",
            pool = QuotePoolType.TYPED_VERIFIER,
            text = "I am trading my focus for cheap comfort.",
            emoji = "⚠️",
            enabled = true,
            sortOrder = 1,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "tv_03",
            pool = QuotePoolType.TYPED_VERIFIER,
            text = "I accept the debt and cooldown for loosening this rule.",
            emoji = "📝",
            enabled = true,
            sortOrder = 2,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "tv_04",
            pool = QuotePoolType.TYPED_VERIFIER,
            text = "My future self is paying for this shortcut.",
            emoji = "⏳",
            enabled = true,
            sortOrder = 3,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "tv_05",
            pool = QuotePoolType.TYPED_VERIFIER,
            text = "I choose distraction over the work I promised.",
            emoji = "🪞",
            enabled = true,
            sortOrder = 4,
            isBuiltIn = true
        )
    )

    /** 5 blunt Curbox tamper callouts (all user-editable/toggleable). */
    val curboxTamperCallouts: List<FrictionQuoteItem> = listOf(
        DEFAULT_TAMPER_FALLBACK,
        FrictionQuoteItem(
            id = "ct_02",
            pool = QuotePoolType.CURBOX_TAMPER_CALLOUT,
            text = "Caught red-handed tweaking your focus shield. Put it back.",
            emoji = "🛑",
            enabled = true,
            sortOrder = 1,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "ct_03",
            pool = QuotePoolType.CURBOX_TAMPER_CALLOUT,
            text = "You tried to sabotage your own lock list. Is the scroll really worth it?",
            emoji = "🔒",
            enabled = true,
            sortOrder = 2,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "ct_04",
            pool = QuotePoolType.CURBOX_TAMPER_CALLOUT,
            text = "Stop poking holes in the dam and go finish the session.",
            emoji = "🚧",
            enabled = true,
            sortOrder = 3,
            isBuiltIn = true
        ),
        FrictionQuoteItem(
            id = "ct_05",
            pool = QuotePoolType.CURBOX_TAMPER_CALLOUT,
            text = "Editing the blocklist mid-battle is pure weakness. Lock back in.",
            emoji = "⚔️",
            enabled = true,
            sortOrder = 4,
            isBuiltIn = true
        )
    )

    fun allBuiltIns(): List<FrictionQuoteItem> =
        gateRealityCheckQuotes + typedVerifierQuotes + curboxTamperCallouts

    fun fallbackFor(pool: QuotePoolType): FrictionQuoteItem = when (pool) {
        QuotePoolType.GATE_REALITY_CHECK -> DEFAULT_REALITY_CHECK_FALLBACK
        QuotePoolType.TYPED_VERIFIER -> DEFAULT_VERIFIER_FALLBACK
        QuotePoolType.CURBOX_TAMPER_CALLOUT -> DEFAULT_TAMPER_FALLBACK
    }
}
