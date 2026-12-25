package com.habitat.companion.v3.integration.curbox

import com.habitat.companion.v3.core.domain.curbox.CurboxLockContract
import com.habitat.companion.v3.core.domain.curbox.CurboxStandaloneGroupKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurboxJsonParserTest {

    @Test
    fun parseQueryEndpoints_handlesStringTypedPayloadsFromCurboxApi() {
        val focusRaw = """
            {"active":"true","focus_group":"Study","focus_remaining":"24","focus_group_id":"focus-id","focus_ends_at":"1767225600000","focus_phase":"FOCUS","pomodoro_focus_minutes":"25","pomodoro_break_minutes":"5","pomodoro_rounds":"4","pomodoro_completed":"1"}
        """.trimIndent()
        val focus = CurboxJsonParser.parseFocusActive(focusRaw)
        assertNotNull(focus)
        assertTrue(focus!!.active)
        assertEquals("Study", focus.groupName)
        assertEquals("focus-id", focus.groupId)
        assertEquals(24, focus.remainingMinutes)
        assertEquals(1767225600000L, focus.endsAtEpochMs)
        assertEquals("FOCUS", focus.phase)

        assertEquals(73, CurboxJsonParser.parseScreenTimeToday("""{"screentime":"73"}"""))
        assertEquals(42, CurboxJsonParser.parseReelsToday("""{"reels":"42"}"""))
    }

    @Test
    fun parseFocusGroupDetails_extractsSortedListsAndFallsBackToCountsOnly() {
        val detailsRaw = """
            [
              {
                "id": "focus-1",
                "name": "Deep Work",
                "apps": 2,
                "websites": ["youtube.com", "reddit.com"],
                "packages": ["com.video.app", "com.social.app"],
                "blockMode": "BLOCK_SELECTED",
                "exitable": false,
                "autoTurnOnDnd": true
              }
            ]
        """.trimIndent()
        val details = CurboxJsonParser.parseFocusGroupDetails(detailsRaw, fallbackGroupsRaw = null)
        assertEquals(1, details.size)
        val group = details.first()
        assertTrue(group.detailsAvailable)
        assertEquals(listOf("com.social.app", "com.video.app"), group.packages)
        assertEquals(listOf("reddit.com", "youtube.com"), group.websites)
        assertEquals(2, group.packagesCount)
        assertEquals(2, group.websitesCount)
        assertEquals("BLOCK_SELECTED", group.blockMode)
        assertFalse(group.exitable)
        assertTrue(group.autoTurnOnDnd)
        assertTrue(group.configHash.length == 64)

        val fallbackRaw = """
            [{"id":"focus-old","name":"Legacy","apps":4,"websites":3,"blockMode":"BLOCK_ALL_EXCEPT_SELECTED","exitable":true}]
        """.trimIndent()
        val fallback = CurboxJsonParser.parseFocusGroupDetails(detailsRaw = null, fallbackGroupsRaw = fallbackRaw)
        assertEquals(1, fallback.size)
        assertFalse(fallback.first().detailsAvailable)
        assertEquals(4, fallback.first().packagesCount)
        assertEquals(3, fallback.first().websitesCount)
        assertTrue(fallback.first().packages.isEmpty())
        assertTrue(fallback.first().websites.isEmpty())
    }

    @Test
    fun parseStandaloneGroupsAndStatus_handleAllVerifiedShapes() {
        val apps = CurboxJsonParser.parseAppBlockerGroups(
            """[{"id":"a1","name":"Social","isActive":true,"apps":6}]"""
        )
        assertEquals(1, apps.size)
        assertEquals(CurboxStandaloneGroupKind.APP_BLOCKER, apps.first().kind)
        assertEquals(6, apps.first().itemCount)
        assertTrue(apps.first().isActive)

        val keywords = CurboxJsonParser.parseKeywordGroups(
            """[{"id":"k1","name":"Block Terms","isActive":false,"keywords":12}]"""
        )
        assertEquals(CurboxStandaloneGroupKind.KEYWORD, keywords.first().kind)
        assertEquals(12, keywords.first().itemCount)
        assertFalse(keywords.first().isActive)

        val grayscale = CurboxJsonParser.parseGrayscaleGroups(
            """[{"id":"g1","name":"Dim","isActive":true,"apps":3,"excludeSelectedApps":true}]"""
        )
        assertEquals(CurboxStandaloneGroupKind.GRAYSCALE, grayscale.first().kind)
        assertEquals(3, grayscale.first().itemCount)
        assertTrue(grayscale.first().excludeSelectedApps)

        val status = CurboxJsonParser.parseStatus(
            """
            {"focusActive":true,"focusGroup":"Study","focusRemainingMinutes":19,"focusGroupId":"focus-1","focusEndsAt":1767225600000,"focusPhase":"FOCUS","keywordBlocker":true,"reelBlocker":true,"reelCounter":false,"uiHider":true}
            """.trimIndent()
        )
        assertNotNull(status)
        assertTrue(status!!.focusActive)
        assertTrue(status.keywordBlocker)
        assertTrue(status.reelBlocker)
        assertFalse(status.reelCounter)
        assertTrue(status.uiHider)
    }

    @Test
    fun malformedOrNullPayloads_returnEmptyOrNullWithoutCrashing() {
        assertNull(CurboxJsonParser.parseFocusActive(null))
        assertNull(CurboxJsonParser.parseFocusActive("{not json"))
        assertNull(CurboxJsonParser.parseScreenTimeToday(""))
        assertNull(CurboxJsonParser.parseReelsToday("[]"))
        assertNull(CurboxJsonParser.parseStatus("[]"))
        assertTrue(CurboxJsonParser.parseFocusGroups("not-an-array").isEmpty())
        assertTrue(CurboxJsonParser.parseFocusGroupDetails("{bad", "{also-bad").isEmpty())
        assertTrue(CurboxJsonParser.parseAppBlockerGroups(null).isEmpty())
        assertTrue(CurboxJsonParser.parseKeywordGroups("").isEmpty())
        assertTrue(CurboxJsonParser.parseGrayscaleGroups("null").isEmpty())
    }

    @Test
    fun commandAllowlist_permitsStartFocusAndRejectsAllMutatingCommands() {
        assertTrue(CurboxContract.isPermittedCommand(CurboxContract.CMD_START_FOCUS))
        assertEquals(CurboxContract.CMD_START_FOCUS, CurboxContract.requirePermittedCommand(CurboxContract.CMD_START_FOCUS))

        for (forbidden in CurboxLockContract.FORBIDDEN_COMMAND_NAMES) {
            assertFalse("Command '$forbidden' must be forbidden", CurboxContract.isPermittedCommand(forbidden))
            val threw = try {
                CurboxContract.requirePermittedCommand(forbidden)
                false
            } catch (_: SecurityException) {
                true
            }
            assertTrue("Expected SecurityException for '$forbidden'", threw)
        }
    }
}
