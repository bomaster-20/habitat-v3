package com.habitat.companion.v3.core.domain.curbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurboxTamperEngineTest {

    private fun focusGroup(
        id: String = "g_study",
        name: String = "Study",
        blockMode: String = "BLOCK_SELECTED",
        exitable: Boolean = false,
        packages: List<String> = listOf("com.video.app", "com.social.app"),
        websites: List<String> = listOf("reddit.com", "youtube.com"),
        detailsAvailable: Boolean = true,
        packagesCount: Int = packages.size,
        websitesCount: Int = websites.size
    ) = CurboxFocusGroupSnapshot(
        id = id,
        name = name,
        blockMode = blockMode,
        exitable = exitable,
        packagesCount = packagesCount,
        websitesCount = websitesCount,
        packages = packages,
        websites = websites,
        detailsAvailable = detailsAvailable
    )

    private fun snapshot(
        packageName: String = "neth.iecal.curbox",
        capturedAtEpochMs: Long = 1_000_000L,
        focusGroupActive: Boolean = false,
        activeFocusGroupId: String = "",
        focusEndsAtEpochMs: Long = 0L,
        focusGroups: List<CurboxFocusGroupSnapshot> = listOf(focusGroup()),
        standaloneGroups: List<CurboxStandaloneGroupSnapshot> = emptyList()
    ) = CurboxSnapshot(
        packageName = packageName,
        apiVersion = 7,
        isGranted = true,
        capturedAtEpochMs = capturedAtEpochMs,
        focusGroupActive = focusGroupActive,
        activeFocusGroupId = activeFocusGroupId,
        focusEndsAtEpochMs = focusEndsAtEpochMs,
        focusGroups = focusGroups,
        standaloneGroups = standaloneGroups
    )

    @Test
    fun computeGroupHash_isDeterministicAndOrderInvariant() {
        val hashA = CurboxTamperEngine.computeGroupHash(
            packages = listOf("com.b", "com.a", "com.a"),
            websites = listOf("z.com", "a.com"),
            blockMode = "BLOCK_SELECTED",
            exitable = false
        )
        val hashB = CurboxTamperEngine.computeGroupHash(
            packages = listOf("com.a", "com.b"),
            websites = listOf("a.com", "z.com", " "),
            blockMode = "BLOCK_SELECTED",
            exitable = false
        )
        val hashC = CurboxTamperEngine.computeGroupHash(
            packages = listOf("com.a"),
            websites = listOf("a.com", "z.com"),
            blockMode = "BLOCK_SELECTED",
            exitable = false
        )
        assertEquals(hashA, hashB)
        assertTrue(hashA.length == 64)
        assertFalse(hashA == hashC)
    }

    @Test
    fun nullBaselineAndPackageSwitch_emitNoFalseTamperAlerts() {
        val curr = snapshot(packageName = "neth.iecal.curbox")
        assertTrue(CurboxTamperEngine.diffAgainstBaseline(null, curr).isEmpty())

        val baselineOtherPkg = CurboxTamperEngine.buildBaseline(
            snapshot(packageName = "neth.iecal.curbox.debug")
        )
        assertTrue(CurboxTamperEngine.diffAgainstBaseline(baselineOtherPkg, curr).isEmpty())
    }

    @Test
    fun focusExactRemovalAdditionAndDeletion_respectAlertOnAdditionsFlag() {
        val baseline = CurboxTamperEngine.buildBaseline(snapshot())

        // Removal + addition with alertOnAdditions = false
        val weakened = snapshot(
            capturedAtEpochMs = 1_100_000L,
            focusGroups = listOf(
                focusGroup(
                    packages = listOf("com.social.app", "com.new.app"),
                    websites = listOf("reddit.com", "example.com"),
                    blockMode = "BLOCK_ALL_EXCEPT_SELECTED",
                    exitable = true
                )
            )
        )
        val defaultEvents = CurboxTamperEngine.diffAgainstBaseline(baseline, weakened, alertOnAdditions = false)
        assertEquals(
            setOf(
                CurboxTamperChangeKind.FOCUS_PACKAGE_REMOVED,
                CurboxTamperChangeKind.FOCUS_WEBSITE_REMOVED,
                CurboxTamperChangeKind.FOCUS_BLOCK_MODE_CHANGED,
                CurboxTamperChangeKind.FOCUS_EXITABLE_CHANGED
            ),
            defaultEvents.map { it.changeKind }.toSet()
        )
        assertTrue(defaultEvents.all { it.exactDiffAvailable })
        assertEquals(listOf("com.video.app"), defaultEvents.first { it.changeKind == CurboxTamperChangeKind.FOCUS_PACKAGE_REMOVED }.removedItems)
        assertEquals(listOf("youtube.com"), defaultEvents.first { it.changeKind == CurboxTamperChangeKind.FOCUS_WEBSITE_REMOVED }.removedItems)

        // Same diff with alertOnAdditions = true includes added packages/websites
        val verboseEvents = CurboxTamperEngine.diffAgainstBaseline(baseline, weakened, alertOnAdditions = true)
        assertTrue(verboseEvents.any { it.changeKind == CurboxTamperChangeKind.FOCUS_PACKAGE_ADDED && it.addedItems == listOf("com.new.app") })
        assertTrue(verboseEvents.any { it.changeKind == CurboxTamperChangeKind.FOCUS_WEBSITE_ADDED && it.addedItems == listOf("example.com") })

        // Deletion
        val deleted = snapshot(capturedAtEpochMs = 1_200_000L, focusGroups = emptyList())
        val deleteEvents = CurboxTamperEngine.diffAgainstBaseline(baseline, deleted)
        assertEquals(1, deleteEvents.size)
        assertEquals(CurboxTamperChangeKind.FOCUS_GROUP_DELETED, deleteEvents.first().changeKind)
        assertTrue(deleteEvents.first().exactDiffAvailable)
    }

    @Test
    fun focusFallbackWithoutDetails_reportsCountsOnlyHonestFlag() {
        val baseline = CurboxTamperEngine.buildBaseline(
            snapshot(
                focusGroups = listOf(
                    focusGroup(packages = emptyList(), websites = emptyList(), detailsAvailable = false, packagesCount = 5, websitesCount = 3)
                )
            )
        )
        val curr = snapshot(
            capturedAtEpochMs = 1_050_000L,
            focusGroups = listOf(
                focusGroup(packages = emptyList(), websites = emptyList(), detailsAvailable = false, packagesCount = 3, websitesCount = 2)
            )
        )
        val events = CurboxTamperEngine.diffAgainstBaseline(baseline, curr)
        assertEquals(2, events.size)
        assertTrue(events.all { !it.exactDiffAvailable })
        assertTrue(events.all { it.removedItems.isEmpty() })
    }

    @Test
    fun standaloneGroups_reportExactDiffUnavailableForDropDeactivateDelete() {
        val baseline = CurboxTamperEngine.buildBaseline(
            snapshot(
                standaloneGroups = listOf(
                    CurboxStandaloneGroupSnapshot(CurboxStandaloneGroupKind.APP_BLOCKER, "a1", "Social", isActive = true, itemCount = 5),
                    CurboxStandaloneGroupSnapshot(CurboxStandaloneGroupKind.KEYWORD, "k1", "Shorts", isActive = true, itemCount = 10),
                    CurboxStandaloneGroupSnapshot(CurboxStandaloneGroupKind.GRAYSCALE, "g1", "Night", isActive = true, itemCount = 3)
                )
            )
        )
        val curr = snapshot(
            capturedAtEpochMs = 1_200_000L,
            standaloneGroups = listOf(
                CurboxStandaloneGroupSnapshot(CurboxStandaloneGroupKind.APP_BLOCKER, "a1", "Social", isActive = true, itemCount = 3),
                CurboxStandaloneGroupSnapshot(CurboxStandaloneGroupKind.KEYWORD, "k1", "Shorts", isActive = false, itemCount = 10)
            )
        )
        val events = CurboxTamperEngine.diffAgainstBaseline(baseline, curr)
        assertEquals(
            setOf(
                CurboxTamperChangeKind.STANDALONE_COUNT_DROPPED,
                CurboxTamperChangeKind.STANDALONE_GROUP_DEACTIVATED,
                CurboxTamperChangeKind.STANDALONE_GROUP_DELETED
            ),
            events.map { it.changeKind }.toSet()
        )
        assertTrue(events.all { !it.exactDiffAvailable })
    }

    @Test
    fun activeFocusEndedEarly_triggersSuspectAlertButNaturalEndDoesNot() {
        val startMs = 10_000_000L
        val endsAtMs = startMs + 25 * 60_000L
        val baseline = CurboxTamperEngine.buildBaseline(
            snapshot(
                capturedAtEpochMs = startMs,
                focusGroupActive = true,
                activeFocusGroupId = "g_study",
                focusEndsAtEpochMs = endsAtMs
            )
        )

        val endedEarly = snapshot(
            capturedAtEpochMs = startMs + 10 * 60_000L,
            focusGroupActive = false
        )
        val earlyEvents = CurboxTamperEngine.diffAgainstBaseline(baseline, endedEarly, focusLockExpectedActive = true)
        assertEquals(1, earlyEvents.size)
        assertEquals(CurboxTamperChangeKind.ACTIVE_FOCUS_ENDED_EARLY_SUSPECT, earlyEvents.first().changeKind)

        val endedNaturally = snapshot(
            capturedAtEpochMs = endsAtMs - 10_000L,
            focusGroupActive = false
        )
        val naturalEvents = CurboxTamperEngine.diffAgainstBaseline(baseline, endedNaturally, focusLockExpectedActive = true)
        assertTrue(naturalEvents.isEmpty())
    }
}
