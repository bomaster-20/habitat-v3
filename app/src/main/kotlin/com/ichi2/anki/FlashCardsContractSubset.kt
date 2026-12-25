//noinspection MissingCopyrightHeader - explicitly not GPL

/*
 * Copying and distribution of this file, with or without modification, are permitted in any
 * medium without royalty. This file is offered as-is, without any warranty.
 */
package com.ichi2.anki

import android.net.Uri

/**
 * Minimal read-only subset vendored from docs/reference/shared/ankidroid/FlashCardsContract.kt.
 * Zero write APIs or LGPL AddContentApi code bundled (ADR-0003).
 */
object HabitatFlashCardsContract {
    const val ANKI_PACKAGE_NAME: String = "com.ichi2.anki"
    const val AUTHORITY: String = "$ANKI_PACKAGE_NAME.flashcards"
    const val READ_WRITE_PERMISSION: String = "$ANKI_PACKAGE_NAME.permission.READ_WRITE_DATABASE"

    @JvmField
    val AUTHORITY_URI: Uri = Uri.parse("content://$AUTHORITY")

    object Deck {
        const val CONTENT_ALL_URI_SEGMENT: String = "decks"

        @JvmField
        val CONTENT_ALL_URI: Uri = Uri.withAppendedPath(AUTHORITY_URI, CONTENT_ALL_URI_SEGMENT)

        const val DECK_ID: String = "deck_id"
        const val DECK_NAME: String = "deck_name"
        const val DECK_COUNTS: String = "deck_count"
    }

    object Card {
        const val CONTENT_URI_SEGMENT: String = "cards"

        @JvmField
        val CONTENT_URI: Uri = Uri.withAppendedPath(AUTHORITY_URI, CONTENT_URI_SEGMENT)

        const val REPS: String = "reps"
    }
}
