package com.habitat.companion.v3.integration.anki

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.habitat.companion.v3.core.domain.integration.AnkiDeckSummary
import com.habitat.companion.v3.core.domain.integration.AnkiSnapshot
import com.ichi2.anki.HabitatFlashCardsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Strictly read-only AnkiDroid ContentResolver.query() adapter (ADR-0003).
 * Uses ONLY query() against HabitatFlashCardsContract URIs.
 */
class AndroidAnkiGateway(
    private val context: Context
) : AnkiGateway {

    override suspend fun pullReadOnlySnapshot(): AnkiSyncResult = withContext(Dispatchers.IO) {
        val installed = runCatching {
            context.packageManager.getPackageInfo(HabitatFlashCardsContract.ANKI_PACKAGE_NAME, 0)
        }.isSuccess
        if (!installed) {
            return@withContext AnkiSyncResult.NotInstalled
        }

        val granted = ContextCompat.checkSelfPermission(
            context,
            HabitatFlashCardsContract.READ_WRITE_PERMISSION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return@withContext AnkiSyncResult.PermissionDenied
        }

        try {
            val decks = mutableListOf<AnkiDeckSummary>()
            val deckCursor = context.contentResolver.query(
                HabitatFlashCardsContract.Deck.CONTENT_ALL_URI,
                arrayOf(
                    HabitatFlashCardsContract.Deck.DECK_ID,
                    HabitatFlashCardsContract.Deck.DECK_NAME,
                    HabitatFlashCardsContract.Deck.DECK_COUNTS
                ),
                null,
                null,
                null
            ) ?: return@withContext AnkiSyncResult.ApiDisabledOrUninitialized

            deckCursor.use { cur ->
                val idIdx = cur.getColumnIndex(HabitatFlashCardsContract.Deck.DECK_ID)
                val nameIdx = cur.getColumnIndex(HabitatFlashCardsContract.Deck.DECK_NAME)
                val countsIdx = cur.getColumnIndex(HabitatFlashCardsContract.Deck.DECK_COUNTS)
                while (cur.moveToNext()) {
                    val deckId = if (idIdx >= 0) cur.getLong(idIdx) else 0L
                    val deckName = if (nameIdx >= 0) cur.getString(nameIdx).orEmpty() else "Deck"
                    val rawCounts = if (countsIdx >= 0) cur.getString(countsIdx).orEmpty() else "[]"
                    val counts = parseDeckCounts(rawCounts)
                    decks.add(
                        AnkiDeckSummary(
                            deckId = deckId,
                            deckName = deckName,
                            learnCount = counts.first,
                            reviewCount = counts.second,
                            newCount = counts.third
                        )
                    )
                }
            }

            var totalReps = 0L
            val cardsCursor = context.contentResolver.query(
                HabitatFlashCardsContract.Card.CONTENT_URI,
                arrayOf(HabitatFlashCardsContract.Card.REPS),
                null,
                null,
                null
            )
            cardsCursor?.use { cur ->
                val repsIdx = cur.getColumnIndex(HabitatFlashCardsContract.Card.REPS)
                if (repsIdx >= 0) {
                    while (cur.moveToNext()) {
                        val reps = cur.getLong(repsIdx)
                        if (reps > 0L) totalReps += reps
                    }
                }
            }

            AnkiSyncResult.Success(AnkiSnapshot(decks = decks, totalCumulativeReps = totalReps))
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

    private fun parseDeckCounts(raw: String): Triple<Int, Int, Int> {
        return runCatching {
            val arr = JSONArray(raw)
            val learn = arr.optInt(0, 0).coerceAtLeast(0)
            val review = arr.optInt(1, 0).coerceAtLeast(0)
            val newCards = arr.optInt(2, 0).coerceAtLeast(0)
            Triple(learn, review, newCards)
        }.getOrDefault(Triple(0, 0, 0))
    }
}
