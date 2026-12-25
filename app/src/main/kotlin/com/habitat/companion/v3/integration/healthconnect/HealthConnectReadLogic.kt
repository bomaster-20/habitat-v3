package com.habitat.companion.v3.integration.healthconnect

/**
 * Pure Kotlin pagination & aggregation helpers for Health Connect 1.1.0 reads.
 * Separated from Android SDK calls so multi-page pageToken loops and Long step sums
 * can be verified directly in pure JVM unit tests.
 */
object HealthConnectReadLogic {

    data class PageResult<T>(
        val records: List<T>,
        val nextPageToken: String?
    )

    suspend fun <T> collectAllPages(
        maxPages: Int = 25,
        fetchPage: suspend (pageToken: String?) -> PageResult<T>
    ): List<T> {
        val all = mutableListOf<T>()
        var token: String? = null
        var pagesRead = 0
        do {
            val page = fetchPage(token)
            all.addAll(page.records)
            token = page.nextPageToken?.takeIf { it.isNotBlank() }
            pagesRead++
        } while (token != null && pagesRead < maxPages)
        return all
    }

    fun sumStepsLong(counts: List<Long>): Long =
        counts.fold(0L) { acc, v -> acc + v.coerceAtLeast(0L) }

    fun avgHeartRateOrNull(samplesBpm: List<Long>): Long? {
        val valid = samplesBpm.filter { it > 0L }
        if (valid.isEmpty()) return null
        return valid.sum() / valid.size.toLong()
    }
}
