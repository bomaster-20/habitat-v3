package com.habitat.companion.v3.core.domain.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchEngineTest {

    @Test
    fun emptyAndWhitespaceQueries_returnEmptyList() {
        assertTrue(SettingsSearchEngine.search("").isEmpty())
        assertTrue(SettingsSearchEngine.search("   \t  ").isEmpty())
    }

    @Test
    fun zeroResultQuery_returnsEmptyList() {
        assertTrue(SettingsSearchEngine.search("zzzznonexistentxyz123").isEmpty())
    }

    @Test
    fun catalogEntries_allHaveValidCategoriesUniqueIdsAndNonBlankKeys() {
        val entries = SettingsSearchCatalog.allEntries
        assertTrue(entries.isNotEmpty())
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
        entries.forEach { entry ->
            assertTrue("Blank title on ${entry.id}", entry.title.isNotBlank())
            assertTrue("Blank highlight key on ${entry.id}", entry.targetHighlightKey.isNotBlank())
            assertEquals(entry.category.name, entry.targetRoute)
        }
        assertEquals(7, HubCategoryId.entries.size)
    }

    @Test
    fun motionQueries_matchMotionAndPhysicsCategory() {
        for (q in listOf("bounce", "spring", "kinematic")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected hits for '$q'", results.isNotEmpty())
            assertTrue(
                "Expected Motion hit for '$q'",
                results.any { it.entry.category == HubCategoryId.MOTION }
            )
        }
    }

    @Test
    fun appearanceQueries_matchThemeAndHexSettings() {
        for (q in listOf("hex", "color", "amoled", "reroll")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected hits for '$q'", results.isNotEmpty())
            assertTrue(
                "Expected Appearance hit for '$q'",
                results.any { it.entry.category == HubCategoryId.APPEARANCE }
            )
        }
    }

    @Test
    fun ankiQueries_matchAnkiSetupAndFaq() {
        for (q in listOf("anki", "deck", "read only")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected hits for '$q'", results.isNotEmpty())
            assertTrue(
                "Expected Anki entry for '$q'",
                results.any { it.entry.id == "spoke_anki" || it.entry.id == "faq_anki_api" }
            )
        }
    }

    @Test
    fun financeQueries_matchEgyptFinanceAndRestrictedFaq() {
        for (q in listOf("cib", "instapay", "telda", "sms", "restricted")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected hits for '$q'", results.isNotEmpty())
            assertTrue(
                "Expected Finance/Restricted hit for '$q'",
                results.any {
                    it.entry.id == "spoke_finance_alerts" ||
                        it.entry.id == "faq_restricted_settings" ||
                        it.entry.id == "finance_dry_run_parser"
                }
            )
        }
    }

    @Test
    fun aiVaultQueries_matchByokGemini() {
        for (q in listOf("gemini", "api", "key", "vault")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected hits for '$q'", results.isNotEmpty())
            assertTrue(
                "Expected BYOK Gemini hit for '$q'",
                results.any { it.entry.id == "ai_byok_gemini" }
            )
        }
    }

    @Test
    fun navigationQueries_matchNavigationCategory() {
        for (q in listOf("tab", "pill", "rail", "nav")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected hits for '$q'", results.isNotEmpty())
            assertTrue(
                "Expected Navigation hit for '$q'",
                results.any { it.entry.category == HubCategoryId.NAVIGATION }
            )
        }
    }

    @Test
    fun rpgQueries_matchRpgAndLayoutSettings() {
        for (q in listOf("pixel", "boss", "skill", "dungeon")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected hits for '$q'", results.isNotEmpty())
            assertTrue(
                "Expected RPG or Layout hit for '$q'",
                results.any { it.entry.category == HubCategoryId.RPG || it.entry.id == "rpg_pixel_shapes" }
            )
        }
    }

    @Test
    fun setupQueries_matchSetupChecklistAndWizards() {
        for (q in listOf("setup", "install", "wizard")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected hits for '$q'", results.isNotEmpty())
            assertTrue(
                "Expected Integrations hit for '$q'",
                results.any { it.entry.category == HubCategoryId.INTEGRATIONS }
            )
        }
    }

    @Test
    fun multiTokenAndRanking_isCaseInsensitiveAndDeterministic() {
        val upper = SettingsSearchEngine.search("SIMPLE MODE")
        val lower = SettingsSearchEngine.search("simple mode")
        assertEquals(upper, lower)
        assertEquals("simple_mode", lower.first().entry.id)

        // Direct exact title match beats synonym-only match
        assertEquals("simple_mode", SettingsSearchEngine.search("Simple Mode").first().entry.id)
        // Multi-token AND filters out unrelated entries
        val combined = SettingsSearchEngine.search("anki faq")
        assertTrue(combined.isNotEmpty())
        assertTrue(combined.any { it.entry.id == "faq_anki_api" })
        assertTrue(combined.none { it.entry.id == "simple_mode" })
    }

    @Test
    fun slice6SyncAndBackupQueries_matchLanDriveAndHbtencEntries() {
        for (q in listOf("qr", "lan", "pair", "tablet", "honor", "sync", "revoke")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected LAN QR hit for '$q'", results.any { it.entry.id == "lan_qr_sync" })
        }
        for (q in listOf("drive", "appdata")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected Drive hit for '$q'", results.any { it.entry.id == "google_drive_appdata" })
        }
        for (q in listOf("encrypt", "hbtenc")) {
            val results = SettingsSearchEngine.search(q)
            assertTrue("Expected encrypted backup hit for '$q'", results.any { it.entry.id == "encrypted_hbtenc_backup" })
        }
    }
}
