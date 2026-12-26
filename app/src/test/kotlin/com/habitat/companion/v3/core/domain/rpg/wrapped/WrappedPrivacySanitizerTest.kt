package com.habitat.companion.v3.core.domain.rpg.wrapped

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WrappedPrivacySanitizerTest {

    @Test
    fun sanitizeShareText_preservesNormalMetrics() {
        assertEquals("420 min", WrappedPrivacySanitizer.sanitizeShareText("420 min"))
        assertEquals("1,250.50 EGP", WrappedPrivacySanitizer.sanitizeShareText("1,250.50 EGP"))
        assertEquals("Your 2026 Overview", WrappedPrivacySanitizer.sanitizeShareText("Your 2026 Overview"))
    }

    @Test
    fun sanitizeShareText_redactsSecretsPiiPathsUrlsBidiAndHtml() {
        val inputs = listOf(
            "Key AIzaSyDummySecretKey123456789",
            "OpenAI sk-proj1234567890abcdef",
            "Auth Bearer eyJhbGciOiJIUzI1NiJ9.abcdef",
            "Mail user.name@example.com now",
            "Link https://private.example.com/path?t=1",
            "Uri content://media/external/images/12",
            "Android /storage/emulated/0/Download/file.json",
            "Win D:\\Secrets\\bank.csv",
            "Iban EG380019000500000000263180002",
            "Card 4532 1234 5678 9010 paid",
            "Tail ending in 4242 approved",
            "Phone +20 100 123 4567 call",
            "Acct 987654321098"
        )
        for (raw in inputs) {
            val clean = WrappedPrivacySanitizer.sanitizeShareText(raw, maxLen = 120)
            assertTrue("Expected redaction for: $raw -> $clean", clean.contains("[redacted]"))
        }

        val withBidiHtml = "<b>Hello\u202EWorld\u0007</b>"
        val cleaned = WrappedPrivacySanitizer.sanitizeShareText(withBidiHtml, maxLen = 120)
        assertFalse(cleaned.contains("<"))
        assertFalse(cleaned.contains(">"))
        assertFalse(cleaned.contains("\u202E"))
        assertEquals("Hello World", cleaned)
    }

    @Test
    fun formatMinorUnitsCompact_usesExactIntegerMath() {
        assertEquals("0.00 EGP", WrappedPrivacySanitizer.formatMinorUnitsCompact(0L, "egp"))
        assertEquals("1,250.50 EGP", WrappedPrivacySanitizer.formatMinorUnitsCompact(125_050L, "EGP"))
        assertEquals("-42.05 USD", WrappedPrivacySanitizer.formatMinorUnitsCompact(-4_205L, "usd"))
        assertEquals("1,000,000.99 EGP", WrappedPrivacySanitizer.formatMinorUnitsCompact(100_000_099L, ""))
    }

    @Test
    fun sanitizeCard_marksCardSafeAndBoundsLengths() {
        val dirty = WrappedShareCardPayload(
            cardId = "c1",
            headline = "Hello user@example.com " + "x".repeat(120),
            metricLine = "420 min sk-1234567890abcdef",
            subline = "<script>alert(1)</script>2026 recap",
            badgeLabel = "Page 1/14 https://secret.local",
            isSafeToShare = false
        )
        val safe = WrappedPrivacySanitizer.sanitizeCard(dirty)
        assertTrue(safe.isSafeToShare)
        assertTrue(safe.headline.length <= 72)
        assertFalse(safe.headline.contains("user@example.com"))
        assertFalse(safe.metricLine.contains("sk-"))
        assertFalse(safe.subline.contains("<script>"))
        assertFalse(safe.badgeLabel!!.contains("https://"))
    }
}
