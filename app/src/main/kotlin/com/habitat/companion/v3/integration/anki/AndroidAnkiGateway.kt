package com.habitat.companion.v3.integration.anki

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import androidx.core.content.ContextCompat
import com.habitat.companion.v3.core.domain.anki.AnkiPermissionState
import com.habitat.companion.v3.core.domain.anki.AnkiRawDeckRow
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.integration.AnkiDeckSummary
import com.habitat.companion.v3.core.domain.integration.AnkiSnapshot
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Strictly read-only AnkiDroid `ContentResolver.query()` adapter (ADR-0003).
 *
 * Security & durability invariants:
 * - Performs ONLY read queries against `AnkiContractConstants` URIs — never mutates AnkiDroid.
 * - Uses `kotlinx.serialization.json` for `deck_count` parsing (no `org.json` stub risk).
 * - Derives real per-deck `reviewedToday` solely from increases over the day's first
 *   persisted `Card.REPS` baseline in `habitat_anki` DataStore (zero fabricated counts).
 */
class AndroidAnkiGateway(
    private val context: Context,
    private val preferencesStore: AnkiPreferencesStore? = null,
    private val eventBus: HabitatEventBus? = null
) : AnkiGateway {

    private val json = Json { ignoreUnknownKeys = true }
    private val activationEmitted = AtomicBoolean(false)

    override suspend fun resolvePermissionState(): AnkiPermissionState {
        if (!isAnkiInstalled()) return AnkiPermissionState.NOT_INSTALLED
        if (!isPermissionGranted()) return AnkiPermissionState.PERMISSION_DENIED
        return AnkiPermissionState.READY
    }

    override suspend fun pullReadOnlySnapshot(): AnkiSyncResult = withContext(Dispatchers.IO) {
        if (!isAnkiInstalled()) return@withContext AnkiSyncResult.NotInstalled
        if (!isPermissionGranted()) return@withContext AnkiSyncResult.PermissionDenied

        try {
            val deckSummaries = queryDeckSummaries()
                ?: return@withContext AnkiSyncResult.ApiDisabledOrUninitialized
            val repsResult = queryRepsByDeck()
            emitActivatedOnce(System.currentTimeMillis())
            AnkiSyncResult.Success(
                AnkiSnapshot(
                    decks = deckSummaries,
                    totalCumulativeReps = repsResult.totalReps
                )
            )
        } catch (_: SecurityException) {
            AnkiSyncResult.PermissionDenied
        } catch (_: IllegalStateException) {
            AnkiSyncResult.ApiDisabledOrUninitialized
        } catch (_: IllegalArgumentException) {
            AnkiSyncResult.ApiDisabledOrUninitialized
        } catch (ex: Exception) {
            AnkiSyncResult.Error(ex.message ?: "Unable to read AnkiDroid data")
        }
    }

    override suspend fun readDeckRows(
        localDateIso: String,
        nowEpochMs: Long
    ): AnkiDeckReadResult = withContext(Dispatchers.IO) {
        val state = resolvePermissionState()
        if (state != AnkiPermissionState.READY) {
            return@withContext AnkiDeckReadResult(permissionState = state)
        }

        try {
            val deckSummaries = queryDeckSummaries()
                ?: return@withContext AnkiDeckReadResult(permissionState = AnkiPermissionState.PROVIDER_UNAVAILABLE)
            val repsSnapshot = queryRepsByDeck()
            emitActivatedOnce(nowEpochMs)

            val store = preferencesStore
            val baselineReps: Map<Long, Long> = if (store != null) {
                val savedDate = store.dailyBaselineDateIso.first()
                if (savedDate != localDateIso) {
                    store.recordDailyBaseline(localDateIso, repsSnapshot.repsByDeckId)
                    repsSnapshot.repsByDeckId
                } else {
                    store.dailyBaselineRepsByDeckId.first()
                }
            } else {
                repsSnapshot.repsByDeckId
            }

            val rows = deckSummaries.map { summary ->
                val currentReps = repsSnapshot.repsByDeckId[summary.deckId] ?: 0L
                val startReps = baselineReps[summary.deckId] ?: currentReps
                val deltaToday = (currentReps - startReps).coerceAtLeast(0L).toInt()
                AnkiRawDeckRow(
                    deckId = summary.deckId,
                    fullName = summary.deckName,
                    dueNew = summary.newCount,
                    dueLearn = summary.learnCount,
                    dueReview = summary.reviewCount,
                    reviewedToday = deltaToday,
                    totalCards = repsSnapshot.cardCountByDeckId[summary.deckId]
                )
            }
            AnkiDeckReadResult(
                permissionState = AnkiPermissionState.READY,
                rows = rows,
                totalCumulativeReps = repsSnapshot.totalReps
            )
        } catch (_: SecurityException) {
            AnkiDeckReadResult(permissionState = AnkiPermissionState.PERMISSION_DENIED)
        } catch (_: IllegalStateException) {
            AnkiDeckReadResult(permissionState = AnkiPermissionState.PROVIDER_UNAVAILABLE)
        } catch (_: IllegalArgumentException) {
            AnkiDeckReadResult(permissionState = AnkiPermissionState.PROVIDER_UNAVAILABLE)
        } catch (_: Exception) {
            AnkiDeckReadResult(permissionState = AnkiPermissionState.PROVIDER_UNAVAILABLE)
        }
    }

    private fun queryDeckSummaries(): List<AnkiDeckSummary>? {
        val deckCursor = context.contentResolver.query(
            AnkiContractConstants.DECKS_ALL_URI,
            arrayOf(
                AnkiContractConstants.DECK_COL_ID,
                AnkiContractConstants.DECK_COL_NAME,
                AnkiContractConstants.DECK_COL_COUNTS
            ),
            null,
            null,
            null
        ) ?: return null

        val decks = mutableListOf<AnkiDeckSummary>()
        deckCursor.use { cur ->
            while (cur.moveToNext()) {
                val deckId = cur.longOrNull(AnkiContractConstants.DECK_COL_ID) ?: 0L
                val deckName = cur.stringOrNull(AnkiContractConstants.DECK_COL_NAME).orEmpty()
                if (deckName.isBlank()) continue
                val counts = parseDeckCounts(cur.stringOrNull(AnkiContractConstants.DECK_COL_COUNTS).orEmpty())
                decks += AnkiDeckSummary(
                    deckId = deckId,
                    deckName = deckName,
                    learnCount = counts.first,
                    reviewCount = counts.second,
                    newCount = counts.third
                )
            }
        }
        return decks
    }

    private data class RepsQuerySnapshot(
        val totalReps: Long,
        val repsByDeckId: Map<Long, Long>,
        val cardCountByDeckId: Map<Long, Int>
    )

    private fun queryRepsByDeck(): RepsQuerySnapshot {
        val cursor = context.contentResolver.query(
            AnkiContractConstants.CARDS_URI,
            arrayOf(
                AnkiContractConstants.CARD_COL_DECK_ID,
                AnkiContractConstants.CARD_COL_REPS
            ),
            null,
            null,
            null
        ) ?: return RepsQuerySnapshot(0L, emptyMap(), emptyMap())

        var totalReps = 0L
        val repsByDeck = mutableMapOf<Long, Long>()
        val cardsByDeck = mutableMapOf<Long, Int>()
        cursor.use { cur ->
            val deckIdx = cur.getColumnIndex(AnkiContractConstants.CARD_COL_DECK_ID)
            val repsIdx = cur.getColumnIndex(AnkiContractConstants.CARD_COL_REPS)
            while (cur.moveToNext()) {
                val deckId = if (deckIdx >= 0 && !cur.isNull(deckIdx)) cur.getLong(deckIdx) else -1L
                val reps = if (repsIdx >= 0 && !cur.isNull(repsIdx)) cur.getLong(repsIdx).coerceAtLeast(0L) else 0L
                totalReps += reps
                if (deckId >= 0L) {
                    repsByDeck[deckId] = (repsByDeck[deckId] ?: 0L) + reps
                    cardsByDeck[deckId] = (cardsByDeck[deckId] ?: 0) + 1
                }
            }
        }
        return RepsQuerySnapshot(totalReps, repsByDeck, cardsByDeck)
    }

    private fun parseDeckCounts(raw: String): Triple<Int, Int, Int> = runCatching {
        val arr = json.parseToJsonElement(raw) as? JsonArray ?: return Triple(0, 0, 0)
        val learn = arr.getOrNull(0)?.jsonPrimitive?.intOrNull?.coerceAtLeast(0) ?: 0
        val review = arr.getOrNull(1)?.jsonPrimitive?.intOrNull?.coerceAtLeast(0) ?: 0
        val newCards = arr.getOrNull(2)?.jsonPrimitive?.intOrNull?.coerceAtLeast(0) ?: 0
        Triple(learn, review, newCards)
    }.getOrDefault(Triple(0, 0, 0))

    private fun isAnkiInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(AnkiContractConstants.PACKAGE_ANKI, 0)
    }.isSuccess

    private fun isPermissionGranted(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            AnkiContractConstants.PERMISSION_READ_WRITE_DATABASE
        ) == PackageManager.PERMISSION_GRANTED

    private fun emitActivatedOnce(nowEpochMs: Long) {
        val bus = eventBus ?: return
        if (activationEmitted.compareAndSet(false, true)) {
            bus.tryEmit(
                HabitatEvent.IntegrationActivated(
                    integrationId = HabitatModuleId.ANKI_DROID.name,
                    timestampEpochMs = nowEpochMs
                )
            )
        }
    }

    private fun Cursor.stringOrNull(column: String): String? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getString(idx) else null
    }

    private fun Cursor.longOrNull(column: String): Long? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else null
    }
}
