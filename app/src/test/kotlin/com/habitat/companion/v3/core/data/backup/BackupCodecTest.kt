package com.habitat.companion.v3.core.data.backup

import com.habitat.companion.v3.core.domain.finance.FinanceDeduplicator
import com.habitat.companion.v3.core.domain.finance.FinanceSource
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.finance.TransactionDirection
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.BossDamageRecord
import com.habitat.companion.v3.core.domain.rpg.BossDamageSource
import com.habitat.companion.v3.core.domain.rpg.BossEngine
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicRarity
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntry
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonGraphGenerator
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonMoveRecord
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonNodeType
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatHistoryRecord
import com.habitat.companion.v3.core.domain.rpg.combat.CombatStatus
import com.habitat.companion.v3.core.domain.rpg.combat.DownedRecoveryStatus
import com.habitat.companion.v3.core.domain.rpg.combat.EnemyKind
import com.habitat.companion.v3.core.domain.rpg.combat.PermadeathSnapshot
import com.habitat.companion.v3.core.domain.rpg.dungeon.PendingNodeTrigger
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingConfig
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingDailyCounters
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingMode
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingOutcome
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingRoundRecord
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStakeCurrency
import com.habitat.companion.v3.core.domain.rpg.shop.OwnedRelic
import com.habitat.companion.v3.core.domain.rpg.shop.ShopAndRelicConfig
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeConfig
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedEngine
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedInputBundle
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private fun sampleBackup(): HabitatBackupDto {
        val ts = 1_767_004_200_000L
        val tx = ParsedTransaction(
            amountMinorUnits = 25050L,
            currency = "EGP",
            direction = TransactionDirection.DEBIT,
            source = FinanceSource.TELDA,
            merchantOrCounterparty = "Test Cafe",
            timestampEpochMs = ts,
            dedupHash = FinanceDeduplicator.computeDedupHash(
                FinanceSource.TELDA,
                TransactionDirection.DEBIT,
                25050L,
                "EGP",
                "Test Cafe",
                ts
            )
        )
        return HabitatBackupDto(
            schemaVersion = 1,
            themeMode = ThemeMode.WARM_PAPER.name,
            tasks = listOf(
                HabitatTaskBackupDto.fromDomain(
                    HabitatTask(
                        id = "t1",
                        title = "Finish Chapter 3",
                        tag = "DIG206",
                        isFrog = true,
                        isPr = false,
                        completed = true,
                        completedAtEpochMs = ts,
                        createdAtEpochMs = ts - 1000L
                    )
                )
            ),
            bossStates = listOf(
                BossStateBackupDto.fromDomain(
                    BossState("b1", "Weekly Sentinel", weekStartEpochDay = 20445L, maxHp = 100, currentHp = 80, defeated = false, resetCount = 1)
                )
            ),
            relicRewards = listOf(
                RelicRewardBackupDto.fromDomain(
                    RelicReward("r1", "Amber Citadel Seal", RelicRarity.GOLDEN, seed = 42L, unlockedAtEpochMs = ts)
                )
            ),
            parsedTransactions = listOf(ParsedTransactionBackupDto.fromDomain(tx))
        )
    }

    @Test
    fun exportThenImport_roundTripsCleanly() {
        val original = sampleBackup()
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(original, restored.getOrThrow())
        assertEquals("DIG206", restored.getOrThrow().tasks.single().tag)
    }

    @Test
    fun import_rejectsPoisonSecretKeys() {
        val clean = BackupCodec.exportToJson(sampleBackup())
        val poisonKeys = listOf(
            "apiKey",
            "API_KEY",
            "token",
            "refreshToken",
            "accessToken",
            "Bearer",
            "JWT",
            "PassPhrase",
            "secret",
            "password"
        )

        for (key in poisonKeys) {
            val poisoned = clean.replaceFirst("{", "{\"$key\":\"SHOULD_NEVER_IMPORT\",")
            val result = BackupCodec.importFromJson(poisoned)
            assertTrue("Expected rejection for key '$key'", result.isFailure)
            val err = (result.exceptionOrNull() as BackupException).error
            assertTrue(
                "Expected PoisonKeyDetected for '$key' but got $err",
                err is BackupError.PoisonKeyDetected && err.key == key
            )
        }
    }

    @Test
    fun import_rejectsMixedCaseNestedPoisonKeyBeforeStrictDecode() {
        val nested = """
            {
              "schemaVersion": 1,
              "themeMode": "AMOLED_DARK",
              "tasks": [
                {
                  "id": "t1",
                  "title": "Nested check",
                  "tag": "",
                  "isFrog": false,
                  "isPr": false,
                  "completed": false,
                  "completedAtEpochMs": null,
                  "createdAtEpochMs": 1000,
                  "meta": {
                    "ReFrEsHtOkEn": "leak"
                  }
                }
              ],
              "bossStates": [],
              "relicRewards": [],
              "parsedTransactions": []
            }
        """.trimIndent()
        val result = BackupCodec.importFromJson(nested)
        assertTrue(result.isFailure)
        val err = (result.exceptionOrNull() as BackupException).error
        assertEquals(BackupError.PoisonKeyDetected("ReFrEsHtOkEn"), err)
    }

    @Test
    fun import_rejectsUnsupportedFutureSchemaVersion() {
        val clean = BackupCodec.exportToJson(sampleBackup())
        val futureJson = clean.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99")
        val result = BackupCodec.importFromJson(futureJson)
        assertTrue(result.isFailure)
        val err = (result.exceptionOrNull() as BackupException).error
        assertEquals(BackupError.UnsupportedSchemaVersion(99), err)
    }

    @Test
    fun import_rejectsMalformedJsonWithoutSilentFallback() {
        val result = BackupCodec.importFromJson("{not valid json")
        assertTrue(result.isFailure)
        val err = (result.exceptionOrNull() as BackupException).error
        assertTrue(err is BackupError.MalformedJson)
    }

    @Test
    fun import_legacySchemaV1WithoutSlice5cFields_decodesDefaults() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "themeMode": "AMOLED_DARK",
              "tasks": [],
              "bossStates": [],
              "relicRewards": [],
              "parsedTransactions": []
            }
        """.trimIndent()
        val result = BackupCodec.importFromJson(legacyJson)
        assertTrue(result.isSuccess)
        val dto = result.getOrThrow()
        assertTrue(dto.dungeonRuns.isEmpty())
        assertTrue(dto.skillUnlocks.isEmpty())
        assertTrue(dto.storyUnlocks.isEmpty())
        assertTrue(dto.ownedBoons.isEmpty())
        assertTrue(dto.timeBankEntries.isEmpty())
        assertTrue(dto.freeWeekdayPasses.isEmpty())
        assertTrue(dto.frictionQuotes.isEmpty())
        assertTrue(dto.ruleBreaks.isEmpty())
        assertEquals(null, dto.timeBankConfig)
        assertEquals(null, dto.warningDisplayConfig)
        assertEquals(null, dto.onboardingState)
        assertEquals(null, dto.rpgCoreState)
        assertEquals(null, dto.rpgBossState)
        assertEquals(null, dto.rpgDungeonState)
        assertEquals(null, dto.rpgCombatState)
        assertEquals(null, dto.rpgSkillTreeState)
        assertEquals(null, dto.rpgShopState)
        assertEquals(null, dto.rpgGamblingState)
        assertEquals(null, dto.rpgWrappedState)
    }

    @Test
    fun exportThenImport_wave1bFieldsRoundTripCleanlyWithoutPoisonKeys() {
        val ts = 1_767_004_200_000L
        val original = sampleBackup().copy(
            timeBankEntries = listOf(
                TimeBankEntryBackupDto(
                    id = "tb1",
                    epochMs = ts,
                    localDateIso = "2026-12-25",
                    type = "FOCUS_EARN",
                    category = "FOCUS",
                    deltaMinutes = 10,
                    note = "focus_min=50"
                )
            ),
            freeWeekdayPasses = listOf(
                FreeWeekdayPassBackupDto(
                    id = "fwp1",
                    localDateIso = "2026-12-24",
                    grantedAtEpochMs = ts,
                    source = "WEEKLY_TASKS"
                )
            ),
            frictionQuotes = listOf(
                FrictionQuoteBackupDto(
                    id = "q1",
                    pool = "TYPED_VERIFIER",
                    text = "Am I choosing to be a bum?",
                    emoji = "🪞",
                    enabled = true,
                    sortOrder = 0,
                    isBuiltIn = true
                )
            ),
            ruleBreaks = listOf(
                RuleBreakBackupDto(
                    id = "rb1",
                    ruleId = "RAISE_CATEGORY_CAP",
                    severity = "SEVERE",
                    epochMs = ts,
                    quoteShown = "Hold the line.",
                    typedQuoteUsed = "Am I choosing to be a bum?",
                    cooldownUntilEpochMs = ts + 86_400_000L,
                    debtMinutesApplied = 15,
                    note = "Test record"
                )
            ),
            timeBankConfig = TimeBankConfigBackupDto(
                categoryDailyCaps = mapOf("LABS" to 30, "LECTURES" to 20, "TASKS_MISC" to 40, "ANKI" to 25),
                weekendDays = listOf("FRIDAY", "SATURDAY")
            ),
            warningDisplayConfig = WarningDisplayConfigBackupDto(
                placement = "CENTER",
                style = "FULL_MODAL",
                showBreathingAnimation = true,
                countdownSeconds = 20
            )
        )
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(original, restored.getOrThrow())
    }

    @Test
    fun exportThenImport_wave1cOnboardingStateRoundTripsCleanlyWithoutPoisonKeys() {
        val original = sampleBackup().copy(
            onboardingState = OnboardingBackupDto(
                enabledModules = listOf("CURBOX", "GEMINI_AI", "ANKI_DROID"),
                introSeenModules = listOf("CURBOX", "ANKI_DROID"),
                celebrationShownIds = listOf("integration:ANKI_DROID"),
                unlockedSynergyIds = listOf("SYNERGY_DISCOVERY_AND_INFOGRAPHIC"),
                celebrationStyle = "ABSTRACT_M3E_BURST",
                curboxMainThemePromptDismissed = true
            )
        )
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(original, restored.getOrThrow())
    }

    @Test
    fun exportThenImport_wave10aRpgCoreStateRoundTripsAndStripsSynthetic() {
        val ts = 1_767_004_200_000L
        val realEntry = RpgLedgerEntry(
            id = "rpg1",
            epochMs = ts,
            localDateIso = "2026-12-25",
            type = RpgLedgerEntryType.TASK_COMPLETE_REWARD,
            xpDelta = 20,
            goldDelta = 10,
            referenceId = "task:1",
            note = "Real task"
        )
        val syntheticEntry = realEntry.copy(id = "rpg_dev", referenceId = "devlab:1", isSyntheticDev = true)
        val dto = RpgCoreBackupDto.fromState(
            rewardConfig = RpgRewardConfig(xpMultiplier = 1.25),
            ledgerEntries = listOf(realEntry, syntheticEntry),
            seenReferenceIds = setOf("task:1"),
            lastResetEpochMs = ts - 10_000L
        )
        val original = sampleBackup().copy(rpgCoreState = dto)
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        val restoredRpg = restored.getOrThrow().rpgCoreState!!
        assertEquals(1, restoredRpg.ledgerEntries.size)
        assertEquals("rpg1", restoredRpg.ledgerEntries.single().id)
        assertEquals(1.25, restoredRpg.rewardConfig.xpMultiplier, 1e-9)
        assertEquals(listOf("task:1"), restoredRpg.seenReferenceIds)
    }

    @Test
    fun exportThenImport_wave10bRpgBossStateRoundTripsCleanly() {
        val ts = 1_767_004_200_000L
        val active = BossEngine.initializeRoster(nowEpochMs = ts)!!
        val dto = RpgBossBackupDto(
            config = BossConfig(megaBossHpMultiplier = 1.6, habitMissHpPenalty = 6),
            customStoryPack = null,
            activeBossState = active,
            defeatedBossIds = listOf("prev_boss_1"),
            prestigeCycle = 1,
            lastRetaliationDateIso = "2026-12-25",
            recentDamageLog = listOf(
                BossDamageRecord("task:1", BossDamageSource.TASK_COMPLETE, 20, ts, "Completed task")
            ),
            seenDamageRefs = listOf("task:1")
        )
        val original = sampleBackup().copy(rpgBossState = dto)
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(dto, restored.getOrThrow().rpgBossState)
    }

    @Test
    fun exportThenImport_wave10cRpgDungeonStateRoundTripsCleanly() {
        val ts = 1_767_004_200_000L
        val graph = DungeonGraphGenerator.generate(actIndex = 1, prestigeCycle = 0, seed = 2026L)
        val firstNext = graph.nodeById(graph.startNodeId)!!.nextNodeIds.first()
        val dto = RpgDungeonBackupDto(
            config = DungeonConfig(floorTiers = 7, maxStoredMovePoints = 12),
            activeGraph = graph,
            currentNodeId = firstNext,
            movePointsBalance = 5,
            pendingTrigger = PendingNodeTrigger(firstNext, DungeonNodeType.COMBAT, 99L, 1, 0, ts, resolved = false),
            moveHistory = listOf(DungeonMoveRecord("move:1", graph.startNodeId, firstNext, 1, ts)),
            seenStaminaRefs = listOf("dungeon_mp:task:1"),
            completedFloorKeys = listOf("act0_c0")
        )
        val original = sampleBackup().copy(rpgDungeonState = dto)
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(dto, restored.getOrThrow().rpgDungeonState)
    }

    @Test
    fun exportThenImport_wave10dRpgCombatStateRoundTripsCleanly() {
        val ts = 1_767_004_200_000L
        val dto = RpgCombatBackupDto(
            config = CombatConfig(heroBaseAttack = 16, permadeathGoldFeeMax = 100),
            activeSession = null,
            permadeathSnapshot = PermadeathSnapshot(
                status = DownedRecoveryStatus.HEALTHY,
                totalRevivesCount = 1
            ),
            pendingRelicShardsBanked = 4,
            recentHistory = listOf(
                CombatHistoryRecord("cmb_1", "n1", "Dust Hound", EnemyKind.STANDARD_MONSTER, CombatStatus.VICTORY, 2, 24, 12, 1, ts)
            ),
            seenCombatRefs = listOf("combat:g1:n1"),
            seenRecoveryRefs = listOf("recovery:task:1")
        )
        val original = sampleBackup().copy(rpgCombatState = dto)
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(dto, restored.getOrThrow().rpgCombatState)
    }

    @Test
    fun exportThenImport_wave10eRpgSkillTreeStateRoundTripsCleanly() {
        val ts = 1_767_004_200_000L
        val dto = RpgSkillTreeBackupDto(
            config = SkillTreeConfig(respecGoldCost = 50, bonusSkillPoints = 1),
            unlockedNodeIds = listOf("focus_t1_anchor", "dun_t1_keen_blade"),
            respecCount = 2,
            lastUpdatedEpochMs = ts
        )
        val original = sampleBackup().copy(rpgSkillTreeState = dto)
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(dto, restored.getOrThrow().rpgSkillTreeState)
    }

    @Test
    fun exportThenImport_wave10fRpgShopStateRoundTripsCleanly() {
        val ts = 1_767_004_200_000L
        val dto = RpgShopBackupDto(
            config = ShopAndRelicConfig(maxEquippedRelics = 3),
            relicShardsBalance = 14,
            lastSeenCombatShardBank = 8,
            inventoryByItemId = mapOf("item_hp_potion" to 2),
            ownedRelics = mapOf("rel_amber_vial" to OwnedRelic("rel_amber_vial", 2, ts, ts)),
            equippedRelicIds = listOf("rel_amber_vial"),
            scoutChargesActive = true,
            combatTonicCharges = 1,
            claimedChestRefs = listOf("chest:g1:n4"),
            totalPurchasesCount = 3,
            totalForgesCount = 2,
            totalSalvagesCount = 1,
            lastUpdatedEpochMs = ts
        )
        val original = sampleBackup().copy(rpgShopState = dto)
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(dto, restored.getOrThrow().rpgShopState)
    }

    @Test
    fun exportThenImport_wave10gRpgGamblingStateRoundTripsCleanly() {
        val ts = 1_767_004_200_000L
        val dto = RpgGamblingBackupDto(
            config = GamblingConfig(gamblingEnabled = false, maxDailyRounds = 10),
            pausedUntilEpochMs = ts + 86_400_000L,
            dailyCounters = GamblingDailyCounters("2026-12-25", roundsPlayed = 2, netGoldDelta = -10, lastRoundEpochMs = ts),
            recentHistory = listOf(
                GamblingRoundRecord(
                    requestId = "r1",
                    epochMs = ts,
                    localDateIso = "2026-12-25",
                    mode = GamblingMode.COIN_FLIP,
                    currency = GamblingStakeCurrency.RPG_GOLD,
                    wagerAmount = 10,
                    grossPayoutAmount = 0,
                    netDeltaAmount = -10,
                    outcome = GamblingOutcome.LOSS,
                    summaryText = "Coin landed TAILS"
                )
            ),
            seenRequestIds = listOf("r1"),
            lifetimeRounds = 2,
            lifetimeWins = 1,
            lifetimeLosses = 1,
            lifetimeNetGoldDelta = -10,
            roundsByMode = mapOf(GamblingMode.COIN_FLIP to 2),
            lastUpdatedEpochMs = ts
        )
        val original = sampleBackup().copy(rpgGamblingState = dto)
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(dto, restored.getOrThrow().rpgGamblingState)
        assertEquals(ts + 86_400_000L, restored.getOrThrow().rpgGamblingState?.pausedUntilEpochMs)
    }

    @Test
    fun exportThenImport_wave10hRpgWrappedStateRoundTripsCleanly() {
        val ts = 1_767_004_200_000L
        val bundle = WrappedInputBundle(
            generatedAtEpochMs = ts,
            localDateIso = "2026-12-25"
        )
        val weekly = WrappedEngine.buildWeeklyReport(bundle, LocalDate.of(2026, 12, 25))
        val yearly = WrappedEngine.buildYearlyReport(bundle, 2026, ZoneId.of("UTC"))
        val dto = RpgWrappedBackupDto(
            latestWeekly = weekly,
            latestYearly = yearly,
            archivedWeekReports = mapOf(weekly.weekEndIso to weekly),
            lastDiffKey = WrappedEngine.computeContentDiffKey(weekly, yearly),
            lastGeneratedEpochMs = ts
        )
        val original = sampleBackup().copy(rpgWrappedState = dto)
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        assertEquals(dto, restored.getOrThrow().rpgWrappedState)
    }

    @Test
    fun exportThenImport_wave11SynergyStateRoundTripsAndStripsSynthetic() {
        val ts = 1_767_004_200_000L
        val realActivation = com.habitat.companion.v3.core.domain.synergy.SynergyActivationRecord(
            refKey = "synergy:ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN:2026-12-25:s3_sh1",
            synergyId = com.habitat.companion.v3.core.domain.synergy.SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN,
            epochMs = ts,
            localDateIso = "2026-12-25",
            summarySanitized = "Recall chain active.",
            xpDeltaAwarded = 12,
            goldDeltaAwarded = 5,
            isSyntheticDev = false
        )
        val synthActivation = realActivation.copy(refKey = "synergy:DEV:1", isSyntheticDev = true)
        val dto = SynergyBackupDto.fromState(
            discoveredEntries = mapOf(
                com.habitat.companion.v3.core.domain.synergy.SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN to
                    com.habitat.companion.v3.core.domain.synergy.SynergyDiscoveryEntry(
                        synergyId = com.habitat.companion.v3.core.domain.synergy.SynergyId.ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN,
                        discoveredAtEpochMs = ts,
                        activationCount = 1,
                        lastActivatedEpochMs = ts
                    )
            ),
            recentActivations = listOf(realActivation, synthActivation),
            seenSynergyRefs = setOf(realActivation.refKey),
            stagedVoiceCandidates = listOf(
                com.habitat.companion.v3.core.domain.synergy.VoiceProofDraftCandidate(
                    candidateId = "vdraft_abc",
                    sanitizedTitle = "Review chapter 4",
                    capturedAtEpochMs = ts,
                    autoApproved = false
                )
            ),
            lastDiffKey = "deadbeef",
            lastEvaluatedEpochMs = ts
        )
        val original = sampleBackup().copy(synergyState = dto)
        val encoded = BackupCodec.exportToJson(original)
        val restored = BackupCodec.importFromJson(encoded)
        assertTrue(restored.isSuccess)
        val restoredSyn = restored.getOrThrow().synergyState!!
        assertEquals(1, restoredSyn.recentActivations.size)
        assertEquals(realActivation.refKey, restoredSyn.recentActivations.single().refKey)
        assertEquals(false, restoredSyn.stagedVoiceCandidates.single().autoApproved)

        // Legacy v1 JSON without synergyState decodes cleanly with null default
        val legacy = BackupCodec.importFromJson(BackupCodec.exportToJson(sampleBackup()))
        assertTrue(legacy.isSuccess)
        assertEquals(null, legacy.getOrThrow().synergyState)
    }
}
