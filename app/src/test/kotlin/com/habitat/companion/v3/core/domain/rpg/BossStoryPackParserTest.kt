package com.habitat.companion.v3.core.domain.rpg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BossStoryPackParserTest {

    @Test
    fun parseValidPack_sanitizesTextAndClampsStatsWithWarnings() {
        val json = """
            {
              "packId": "spring pack!",
              "packTitle": "<b>Spring\u202E Trials</b>",
              "packAuthor": "Study Crew",
              "version": 2,
              "bosses": [
                {
                  "bossId": "b-1",
                  "weekIndex": 1,
                  "actIndex": 1,
                  "name": "Iron\u0007 Scribe",
                  "title": "Keeper of Notes",
                  "lore": "Defeat through <i>daily</i> focus.",
                  "baseTier": "WEEKLY_BOSS",
                  "baseMaxHp": 999999,
                  "baseXpReward": 5,
                  "baseGoldReward": 5000,
                  "baseTimeBankRewardMinutes": 999
                }
              ]
            }
        """.trimIndent()

        val result = BossStoryPackParser.parse(json)
        assertTrue(result is StoryPackImportResult.Valid)
        result as StoryPackImportResult.Valid

        assertEquals("spring_pack", result.pack.packId)
        assertFalse(result.pack.packTitle.contains('<'))
        assertFalse(result.pack.packTitle.contains('\u202E'))
        assertEquals(1, result.pack.bosses.size)

        val boss = result.pack.bosses.single()
        assertEquals("Iron Scribe", boss.name)
        assertFalse(boss.lore.contains('<'))
        assertEquals(50_000, boss.baseMaxHp)
        assertEquals(10, boss.baseXpReward)
        assertEquals(1_000, boss.baseGoldReward)
        assertEquals(90, boss.baseTimeBankRewardMinutes)
        assertEquals(4, result.warnings.size)
    }

    @Test
    fun parseRejectsMalformedOversizedEmptyOver52DuplicateAndOutOfRange() {
        assertTrue(BossStoryPackParser.parse("") is StoryPackImportResult.Invalid)
        assertTrue(BossStoryPackParser.parse("{bad json") is StoryPackImportResult.Invalid)

        val oversized = "x".repeat(BossStoryPackParser.MAX_PACK_BYTES + 10)
        assertTrue(BossStoryPackParser.parse(oversized) is StoryPackImportResult.Invalid)

        val emptyBosses = """{"packId":"p","packTitle":"T","bosses":[]}"""
        assertTrue(BossStoryPackParser.parse(emptyBosses) is StoryPackImportResult.Invalid)

        val fiftyThree = (1..53).joinToString(",") {
            """{"bossId":"b$it","weekIndex":${((it - 1) % 52) + 1},"actIndex":1,"name":"Boss $it"}"""
        }
        assertTrue(BossStoryPackParser.parse("""{"packId":"p","packTitle":"T","bosses":[$fiftyThree]}""") is StoryPackImportResult.Invalid)

        val dupId = """
            {"packId":"p","packTitle":"T","bosses":[
              {"bossId":"same","weekIndex":1,"actIndex":1,"name":"A"},
              {"bossId":"same","weekIndex":2,"actIndex":1,"name":"B"}
            ]}
        """.trimIndent()
        assertTrue(BossStoryPackParser.parse(dupId) is StoryPackImportResult.Invalid)

        val badWeek = """{"packId":"p","packTitle":"T","bosses":[{"bossId":"a","weekIndex":53,"actIndex":1,"name":"A"}]}"""
        assertTrue(BossStoryPackParser.parse(badWeek) is StoryPackImportResult.Invalid)

        val badAct = """{"packId":"p","packTitle":"T","bosses":[{"bossId":"a","weekIndex":1,"actIndex":5,"name":"A"}]}"""
        assertTrue(BossStoryPackParser.parse(badAct) is StoryPackImportResult.Invalid)
    }

    @Test
    fun parseRejectsUrlsAndScriptPayloads() {
        val urlPack = """
            {"packId":"p","packTitle":"T","bosses":[
              {"bossId":"a","weekIndex":1,"actIndex":1,"name":"A","lore":"Visit https://evil.example"}
            ]}
        """.trimIndent()
        assertTrue(BossStoryPackParser.parse(urlPack) is StoryPackImportResult.Invalid)

        val scriptPack = """
            {"packId":"p","packTitle":"T","bosses":[
              {"bossId":"a","weekIndex":1,"actIndex":1,"name":"<script>alert(1)</script>"}
            ]}
        """.trimIndent()
        assertTrue(BossStoryPackParser.parse(scriptPack) is StoryPackImportResult.Invalid)

        val jsUriPack = """
            {"packId":"p","packTitle":"javascript:alert(1)","bosses":[
              {"bossId":"a","weekIndex":1,"actIndex":1,"name":"A"}
            ]}
        """.trimIndent()
        assertTrue(BossStoryPackParser.parse(jsUriPack) is StoryPackImportResult.Invalid)
    }
}
