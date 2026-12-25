package com.habitat.companion.v3.integration.anki

import android.net.Uri
import com.ichi2.anki.HabitatFlashCardsContract

/**
 * Verified read-only AnkiDroid contract constants aligned verbatim with
 * `app/src/main/kotlin/com/ichi2/anki/FlashCardsContractSubset.kt`.
 *
 * Uses lazy `Uri` properties so pure-JVM unit tests never trigger `android.net.Uri` stubs.
 * STRICTLY READ-ONLY: only `contentResolver.query(...)` is permitted against these URIs.
 *
 * Note on `reviewedToday`:
 * AnkiDroid's public `FlashCardsContract` exposes cumulative per-card `Card.REPS` and
 * `Deck.DECK_COUNTS` (`[learn, review, new]`), with no `revlog` or `reviewed_today` column.
 * Habitat therefore derives real per-deck `reviewedToday` strictly from increases over the
 * day's first persisted `Card.REPS` baseline stored in `habitat_anki` DataStore — zero
 * fabricated review counts.
 */
object AnkiContractConstants {
    const val PACKAGE_ANKI: String = HabitatFlashCardsContract.ANKI_PACKAGE_NAME
    const val AUTHORITY: String = HabitatFlashCardsContract.AUTHORITY
    const val PERMISSION_READ_WRITE_DATABASE: String = HabitatFlashCardsContract.READ_WRITE_PERMISSION

    val AUTHORITY_URI: Uri by lazy { Uri.parse("content://$AUTHORITY") }
    val DECKS_ALL_URI: Uri by lazy {
        Uri.withAppendedPath(AUTHORITY_URI, HabitatFlashCardsContract.Deck.CONTENT_ALL_URI_SEGMENT)
    }
    val CARDS_URI: Uri by lazy {
        Uri.withAppendedPath(AUTHORITY_URI, HabitatFlashCardsContract.Card.CONTENT_URI_SEGMENT)
    }

    const val DECK_COL_ID: String = HabitatFlashCardsContract.Deck.DECK_ID
    const val DECK_COL_NAME: String = HabitatFlashCardsContract.Deck.DECK_NAME
    const val DECK_COL_COUNTS: String = HabitatFlashCardsContract.Deck.DECK_COUNTS

    const val CARD_COL_DECK_ID: String = "deck_id"
    const val CARD_COL_REPS: String = HabitatFlashCardsContract.Card.REPS
}
