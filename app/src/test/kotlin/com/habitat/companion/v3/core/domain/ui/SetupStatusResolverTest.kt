package com.habitat.companion.v3.core.domain.ui

import com.habitat.companion.v3.core.domain.model.IntegrationId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupStatusResolverTest {

    @Test
    fun freshInstall_hasZeroFakeCheckmarksAndAllSpokesOff() {
        val snapshot = SetupStatusResolver.resolve(
            taskCount = 0,
            dungeonRunCount = 0,
            uiCustomized = false,
            hasExportedBackup = false,
            spokeProbes = emptyList()
        )

        assertEquals(0, snapshot.coreCompletedCount)
        assertEquals(4, snapshot.coreTotalCount)
        assertFalse(snapshot.allCoreCompleted)
        assertEquals(0, snapshot.readySpokeCount)
        assertEquals(0, snapshot.activeSpokeCount)
        assertEquals(7, snapshot.totalSpokeCount)
        assertTrue(snapshot.spokeSummaries.all { it.status == SpokeLiveStatus.OFF })
    }

    @Test
    fun resolveSpokeStatus_coversAllFourStates() {
        assertEquals(
            SpokeLiveStatus.OFF,
            SetupStatusResolver.resolveSpokeStatus(
                SpokeProbeInput(IntegrationId.ANKI, enabled = false, appInstalled = true, permissionGranted = true)
            )
        )
        assertEquals(
            SpokeLiveStatus.APP_MISSING,
            SetupStatusResolver.resolveSpokeStatus(
                SpokeProbeInput(IntegrationId.CURBOX, enabled = true, appInstalled = false, permissionGranted = false)
            )
        )
        assertEquals(
            SpokeLiveStatus.NEEDS_PERMISSION,
            SetupStatusResolver.resolveSpokeStatus(
                SpokeProbeInput(IntegrationId.TASKS, enabled = true, appInstalled = true, permissionGranted = false)
            )
        )
        assertEquals(
            SpokeLiveStatus.READY,
            SetupStatusResolver.resolveSpokeStatus(
                SpokeProbeInput(IntegrationId.HEALTH_CONNECT, enabled = true, appInstalled = true, permissionGranted = true)
            )
        )
    }

    @Test
    fun partialAndFullReadiness_computeAccurateCounts() {
        val probes = listOf(
            SpokeProbeInput(IntegrationId.ANKI, enabled = true, appInstalled = true, permissionGranted = true),
            SpokeProbeInput(IntegrationId.CURBOX, enabled = true, appInstalled = false, permissionGranted = false),
            SpokeProbeInput(IntegrationId.FINANCE_ALERTS, enabled = true, appInstalled = true, permissionGranted = false)
        )
        val partial = SetupStatusResolver.resolve(
            taskCount = 3,
            dungeonRunCount = 0,
            uiCustomized = true,
            hasExportedBackup = false,
            spokeProbes = probes
        )

        assertEquals(2, partial.coreCompletedCount)
        assertFalse(partial.allCoreCompleted)
        assertEquals(1, partial.readySpokeCount)
        assertEquals(3, partial.activeSpokeCount)
        assertEquals(
            SpokeLiveStatus.READY,
            partial.spokeSummaries.first { it.id == IntegrationId.ANKI }.status
        )
        assertEquals(
            SpokeLiveStatus.APP_MISSING,
            partial.spokeSummaries.first { it.id == IntegrationId.CURBOX }.status
        )
        assertEquals(
            SpokeLiveStatus.NEEDS_PERMISSION,
            partial.spokeSummaries.first { it.id == IntegrationId.FINANCE_ALERTS }.status
        )

        val full = SetupStatusResolver.resolve(
            taskCount = 5,
            dungeonRunCount = 2,
            uiCustomized = true,
            hasExportedBackup = true,
            spokeProbes = IntegrationId.entries.map {
                SpokeProbeInput(it, enabled = true, appInstalled = true, permissionGranted = true)
            }
        )
        assertTrue(full.allCoreCompleted)
        assertEquals(4, full.coreCompletedCount)
        assertEquals(7, full.readySpokeCount)
    }

    @Test
    fun isUiCustomized_detectsDefaultVsModifiedConfig() {
        val defaults = HabitatUiConfig()
        assertFalse(SetupStatusResolver.isUiCustomized(defaults))
        assertTrue(SetupStatusResolver.isUiCustomized(defaults.copy(simpleMode = true)))
        assertTrue(SetupStatusResolver.isUiCustomized(defaults.copy(paletteMode = ThemePaletteMode.AMOLED_DARK)))
        assertTrue(SetupStatusResolver.isUiCustomized(defaults.copy(accentHex = 0xFFFF3366L)))
    }
}
