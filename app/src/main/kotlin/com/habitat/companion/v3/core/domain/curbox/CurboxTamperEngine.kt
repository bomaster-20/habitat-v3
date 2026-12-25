package com.habitat.companion.v3.core.domain.curbox

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Pure Kotlin deterministic tamper detection engine for Curbox AIDL v7 snapshots.
 *
 * Truthfulness rules (Wave 2):
 * - Focus groups with v7 `FOCUS_GROUP_DETAILS` emit exact package/website diffs (`exactDiffAvailable = true`).
 * - Standalone groups (`APP_BLOCKER_GROUPS`, `KEYWORD_GROUPS`, `GRAYSCALE_GROUPS`) expose counts and
 *   active flags only, so tamper events set `exactDiffAvailable = false` and never fabricate item names.
 * - Initial baseline (`baseline == null`) and package switches (`baseline.packageName != current.packageName`)
 *   silently establish/reset the baseline without raising false tamper alerts.
 * - Additions do NOT trigger alerts unless `alertOnAdditions = true`.
 *
 * ZERO `android.*` imports. ZERO `System.currentTimeMillis()`.
 */
object CurboxTamperEngine {

    const val DEFAULT_FOCUS_GRACE_WINDOW_MS: Long = 60_000L

    /**
     * Deterministic, order-invariant SHA-256 hash over normalized package and website lists
     * plus optional lock posture metadata (`blockMode` and `exitable`).
     */
    fun computeGroupHash(
        packages: List<String>,
        websites: List<String>,
        blockMode: String = "",
        exitable: Boolean = true
    ): String {
        val sortedPackages = normalizeList(packages)
        val sortedWebsites = normalizeList(websites)
        val digest = MessageDigest.getInstance("SHA-256")
        fun feed(tag: String, value: String) {
            val bytes = "$tag:${value.length}:$value\n".toByteArray(StandardCharsets.UTF_8)
            digest.update(bytes)
        }
        feed("mode", blockMode.trim())
        feed("exitable", exitable.toString())
        feed("pkgCount", sortedPackages.size.toString())
        sortedPackages.forEach { feed("pkg", it) }
        feed("webCount", sortedWebsites.size.toString())
        sortedWebsites.forEach { feed("web", it) }
        return digest.digest().joinToString(separator = "") { "%02x".format(it) }
    }

    fun buildBaseline(snapshot: CurboxSnapshot): CurboxBaseline {
        val normalizedFocus = snapshot.focusGroups.map { group ->
            val sortedPackages = normalizeList(group.packages)
            val sortedWebsites = normalizeList(group.websites)
            group.copy(
                packages = sortedPackages,
                websites = sortedWebsites,
                packagesCount = if (group.detailsAvailable) maxOf(group.packagesCount, sortedPackages.size) else group.packagesCount,
                websitesCount = if (group.detailsAvailable) maxOf(group.websitesCount, sortedWebsites.size) else group.websitesCount,
                configHash = computeGroupHash(
                    packages = sortedPackages,
                    websites = sortedWebsites,
                    blockMode = group.blockMode,
                    exitable = group.exitable
                )
            )
        }.sortedBy { it.id }

        val normalizedStandalone = snapshot.standaloneGroups
            .sortedWith(compareBy({ it.kind.name }, { it.id }))

        return CurboxBaseline(
            packageName = snapshot.packageName,
            capturedAtEpochMs = snapshot.capturedAtEpochMs,
            focusGroups = normalizedFocus,
            standaloneGroups = normalizedStandalone,
            activeFocusGroupId = if (snapshot.focusGroupActive) snapshot.activeFocusGroupId else "",
            activeFocusEndsAtEpochMs = if (snapshot.focusGroupActive) snapshot.focusEndsAtEpochMs else 0L,
            activeFocusWasActive = snapshot.focusGroupActive
        )
    }

    fun diffAgainstBaseline(
        baseline: CurboxBaseline?,
        current: CurboxSnapshot,
        focusLockExpectedActive: Boolean = false,
        alertOnAdditions: Boolean = false,
        graceWindowMs: Long = DEFAULT_FOCUS_GRACE_WINDOW_MS
    ): List<CurboxTamperEvent> {
        if (baseline == null) return emptyList()
        if (baseline.packageName != current.packageName) return emptyList()

        val events = mutableListOf<CurboxTamperEvent>()
        val nowMs = current.capturedAtEpochMs

        diffFocusGroups(
            packageName = current.packageName,
            previousGroups = baseline.focusGroups,
            currentGroups = current.focusGroups,
            alertOnAdditions = alertOnAdditions,
            nowEpochMs = nowMs,
            out = events
        )

        diffStandaloneGroups(
            packageName = current.packageName,
            previousGroups = baseline.standaloneGroups,
            currentGroups = current.standaloneGroups,
            nowEpochMs = nowMs,
            out = events
        )

        val expectedActive = focusLockExpectedActive || baseline.activeFocusWasActive
        if (expectedActive &&
            !current.focusGroupActive &&
            baseline.activeFocusEndsAtEpochMs > 0L &&
            nowMs < (baseline.activeFocusEndsAtEpochMs - graceWindowMs.coerceAtLeast(0L))
        ) {
            val minutesEarly = ((baseline.activeFocusEndsAtEpochMs - nowMs) / 60_000L).coerceAtLeast(1L)
            val groupId = baseline.activeFocusGroupId.ifBlank { "active_focus" }
            events += CurboxTamperEvent(
                id = eventId(current.packageName, groupId, CurboxTamperChangeKind.ACTIVE_FOCUS_ENDED_EARLY_SUSPECT, nowMs),
                groupId = groupId,
                groupName = baseline.focusGroups.firstOrNull { it.id == groupId }?.name ?: groupId,
                changeKind = CurboxTamperChangeKind.ACTIVE_FOCUS_ENDED_EARLY_SUSPECT,
                exactDiffAvailable = true,
                detailSummary = "Active focus lock ended ~${minutesEarly}m before scheduled end.",
                detectedAtEpochMs = nowMs
            )
        }

        return events
    }

    private fun diffFocusGroups(
        packageName: String,
        previousGroups: List<CurboxFocusGroupSnapshot>,
        currentGroups: List<CurboxFocusGroupSnapshot>,
        alertOnAdditions: Boolean,
        nowEpochMs: Long,
        out: MutableList<CurboxTamperEvent>
    ) {
        val currentById = currentGroups.associateBy { it.id }

        for (prev in previousGroups) {
            val curr = currentById[prev.id]
            if (curr == null) {
                out += CurboxTamperEvent(
                    id = eventId(packageName, prev.id, CurboxTamperChangeKind.FOCUS_GROUP_DELETED, nowEpochMs),
                    groupId = prev.id,
                    groupName = prev.name,
                    changeKind = CurboxTamperChangeKind.FOCUS_GROUP_DELETED,
                    exactDiffAvailable = prev.detailsAvailable,
                    detailSummary = "Focus group '${prev.name}' was deleted from Curbox.",
                    previousCount = prev.packagesCount + prev.websitesCount,
                    currentCount = 0,
                    detectedAtEpochMs = nowEpochMs
                )
                continue
            }

            if (prev.detailsAvailable && curr.detailsAvailable) {
                val prevPkgs = normalizeList(prev.packages).toSet()
                val currPkgs = normalizeList(curr.packages).toSet()
                val removedPkgs = (prevPkgs - currPkgs).sorted()
                val addedPkgs = (currPkgs - prevPkgs).sorted()

                if (removedPkgs.isNotEmpty()) {
                    out += CurboxTamperEvent(
                        id = eventId(packageName, prev.id, CurboxTamperChangeKind.FOCUS_PACKAGE_REMOVED, nowEpochMs),
                        groupId = prev.id,
                        groupName = curr.name,
                        changeKind = CurboxTamperChangeKind.FOCUS_PACKAGE_REMOVED,
                        exactDiffAvailable = true,
                        detailSummary = "Removed ${removedPkgs.size} app(s) from '${curr.name}': ${removedPkgs.joinToString(", ")}",
                        removedItems = removedPkgs,
                        previousCount = prevPkgs.size,
                        currentCount = currPkgs.size,
                        detectedAtEpochMs = nowEpochMs
                    )
                }
                if (alertOnAdditions && addedPkgs.isNotEmpty()) {
                    out += CurboxTamperEvent(
                        id = eventId(packageName, prev.id, CurboxTamperChangeKind.FOCUS_PACKAGE_ADDED, nowEpochMs),
                        groupId = prev.id,
                        groupName = curr.name,
                        changeKind = CurboxTamperChangeKind.FOCUS_PACKAGE_ADDED,
                        exactDiffAvailable = true,
                        detailSummary = "Added ${addedPkgs.size} app(s) to '${curr.name}': ${addedPkgs.joinToString(", ")}",
                        addedItems = addedPkgs,
                        previousCount = prevPkgs.size,
                        currentCount = currPkgs.size,
                        detectedAtEpochMs = nowEpochMs
                    )
                }

                val prevWebs = normalizeList(prev.websites).toSet()
                val currWebs = normalizeList(curr.websites).toSet()
                val removedWebs = (prevWebs - currWebs).sorted()
                val addedWebs = (currWebs - prevWebs).sorted()

                if (removedWebs.isNotEmpty()) {
                    out += CurboxTamperEvent(
                        id = eventId(packageName, prev.id, CurboxTamperChangeKind.FOCUS_WEBSITE_REMOVED, nowEpochMs),
                        groupId = prev.id,
                        groupName = curr.name,
                        changeKind = CurboxTamperChangeKind.FOCUS_WEBSITE_REMOVED,
                        exactDiffAvailable = true,
                        detailSummary = "Removed ${removedWebs.size} website keyword(s) from '${curr.name}': ${removedWebs.joinToString(", ")}",
                        removedItems = removedWebs,
                        previousCount = prevWebs.size,
                        currentCount = currWebs.size,
                        detectedAtEpochMs = nowEpochMs
                    )
                }
                if (alertOnAdditions && addedWebs.isNotEmpty()) {
                    out += CurboxTamperEvent(
                        id = eventId(packageName, prev.id, CurboxTamperChangeKind.FOCUS_WEBSITE_ADDED, nowEpochMs),
                        groupId = prev.id,
                        groupName = curr.name,
                        changeKind = CurboxTamperChangeKind.FOCUS_WEBSITE_ADDED,
                        exactDiffAvailable = true,
                        detailSummary = "Added ${addedWebs.size} website keyword(s) to '${curr.name}': ${addedWebs.joinToString(", ")}",
                        addedItems = addedWebs,
                        previousCount = prevWebs.size,
                        currentCount = currWebs.size,
                        detectedAtEpochMs = nowEpochMs
                    )
                }
            } else {
                // Honest fallback when FOCUS_GROUP_DETAILS is unavailable (older Curbox < v7).
                if (curr.packagesCount < prev.packagesCount) {
                    out += CurboxTamperEvent(
                        id = eventId(packageName, prev.id, CurboxTamperChangeKind.FOCUS_PACKAGE_REMOVED, nowEpochMs),
                        groupId = prev.id,
                        groupName = curr.name,
                        changeKind = CurboxTamperChangeKind.FOCUS_PACKAGE_REMOVED,
                        exactDiffAvailable = false,
                        detailSummary = "App count in '${curr.name}' dropped from ${prev.packagesCount} to ${curr.packagesCount} (exact names unavailable).",
                        previousCount = prev.packagesCount,
                        currentCount = curr.packagesCount,
                        detectedAtEpochMs = nowEpochMs
                    )
                }
                if (curr.websitesCount < prev.websitesCount) {
                    out += CurboxTamperEvent(
                        id = eventId(packageName, prev.id, CurboxTamperChangeKind.FOCUS_WEBSITE_REMOVED, nowEpochMs),
                        groupId = prev.id,
                        groupName = curr.name,
                        changeKind = CurboxTamperChangeKind.FOCUS_WEBSITE_REMOVED,
                        exactDiffAvailable = false,
                        detailSummary = "Website count in '${curr.name}' dropped from ${prev.websitesCount} to ${curr.websitesCount} (exact keywords unavailable).",
                        previousCount = prev.websitesCount,
                        currentCount = curr.websitesCount,
                        detectedAtEpochMs = nowEpochMs
                    )
                }
            }

            if (prev.blockMode != curr.blockMode) {
                out += CurboxTamperEvent(
                    id = eventId(packageName, prev.id, CurboxTamperChangeKind.FOCUS_BLOCK_MODE_CHANGED, nowEpochMs),
                    groupId = prev.id,
                    groupName = curr.name,
                    changeKind = CurboxTamperChangeKind.FOCUS_BLOCK_MODE_CHANGED,
                    exactDiffAvailable = true,
                    detailSummary = "Block mode for '${curr.name}' changed from ${prev.blockMode} to ${curr.blockMode}.",
                    detectedAtEpochMs = nowEpochMs
                )
            }

            if (!prev.exitable && curr.exitable || (alertOnAdditions && prev.exitable != curr.exitable)) {
                out += CurboxTamperEvent(
                    id = eventId(packageName, prev.id, CurboxTamperChangeKind.FOCUS_EXITABLE_CHANGED, nowEpochMs),
                    groupId = prev.id,
                    groupName = curr.name,
                    changeKind = CurboxTamperChangeKind.FOCUS_EXITABLE_CHANGED,
                    exactDiffAvailable = true,
                    detailSummary = "Exit rule for '${curr.name}' changed from exitable=${prev.exitable} to exitable=${curr.exitable}.",
                    detectedAtEpochMs = nowEpochMs
                )
            }
        }
    }

    private fun diffStandaloneGroups(
        packageName: String,
        previousGroups: List<CurboxStandaloneGroupSnapshot>,
        currentGroups: List<CurboxStandaloneGroupSnapshot>,
        nowEpochMs: Long,
        out: MutableList<CurboxTamperEvent>
    ) {
        val currentByKey = currentGroups.associateBy { it.kind to it.id }

        for (prev in previousGroups) {
            val key = prev.kind to prev.id
            val compositeId = "${prev.kind.name}:${prev.id}"
            val curr = currentByKey[key]
            if (curr == null) {
                out += CurboxTamperEvent(
                    id = eventId(packageName, compositeId, CurboxTamperChangeKind.STANDALONE_GROUP_DELETED, nowEpochMs),
                    groupId = compositeId,
                    groupName = prev.name,
                    changeKind = CurboxTamperChangeKind.STANDALONE_GROUP_DELETED,
                    exactDiffAvailable = false,
                    detailSummary = "${prev.kind.name} group '${prev.name}' was deleted (standalone groups report counts only).",
                    previousCount = prev.itemCount,
                    currentCount = 0,
                    detectedAtEpochMs = nowEpochMs
                )
                continue
            }

            if (prev.isActive && !curr.isActive) {
                out += CurboxTamperEvent(
                    id = eventId(packageName, compositeId, CurboxTamperChangeKind.STANDALONE_GROUP_DEACTIVATED, nowEpochMs),
                    groupId = compositeId,
                    groupName = curr.name,
                    changeKind = CurboxTamperChangeKind.STANDALONE_GROUP_DEACTIVATED,
                    exactDiffAvailable = false,
                    detailSummary = "${prev.kind.name} group '${curr.name}' was turned off (standalone groups report counts/status only).",
                    previousCount = prev.itemCount,
                    currentCount = curr.itemCount,
                    detectedAtEpochMs = nowEpochMs
                )
            }

            if (curr.itemCount < prev.itemCount) {
                out += CurboxTamperEvent(
                    id = eventId(packageName, compositeId, CurboxTamperChangeKind.STANDALONE_COUNT_DROPPED, nowEpochMs),
                    groupId = compositeId,
                    groupName = curr.name,
                    changeKind = CurboxTamperChangeKind.STANDALONE_COUNT_DROPPED,
                    exactDiffAvailable = false,
                    detailSummary = "${prev.kind.name} group '${curr.name}' count dropped from ${prev.itemCount} to ${curr.itemCount} (Curbox exposes counts only).",
                    previousCount = prev.itemCount,
                    currentCount = curr.itemCount,
                    detectedAtEpochMs = nowEpochMs
                )
            }
        }
    }

    private fun normalizeList(values: List<String>): List<String> =
        values.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
            .toList()

    private fun eventId(
        packageName: String,
        groupId: String,
        kind: CurboxTamperChangeKind,
        epochMs: Long
    ): String = "tamper:$packageName:$groupId:${kind.name}:$epochMs"
}
