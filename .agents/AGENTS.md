# AGENTS.md — Habitat Companion V3 (`habitat-v3`)

## Project Identity
- **App / Package:** Habitat Companion V3 (`com.habitat.companion.v3`) — side-by-side install; NEVER touch `habitat-companion-V2` or share runtime storage with V2.
- **License:** `AGPL-3.0-or-later`. Preserve upstream notices in `NOTICE.md`. Reject proprietary/GPL-incompatible snippets.
- **Targets:** `minSdk = 26`, `targetSdk = 36`, JDK 21. Primary devices: **Samsung Galaxy S21 FE (`SM-G990E/DS`)** (phone) & **Honor Pad 10 PaperMatte** (tablet).
- **Schedule:** Code freeze Dec 26–30, 2026 (DIG206 break). Slice 0 executes Dec 31, 2026.

## Agent Routing
- **Google AI Studio (Primary Architect):** Module boundaries, ADRs, pure-Kotlin domain math, M3E + `StippleCanvas` / `ParticleEmitter` UI specs, crypto handshakes, PR review, and fetching direct `raw.githubusercontent.com` vendor URLs (URL Context does not crawl nested links).
- **Hermes + NVIDIA NIM (`kimi-k3.1-pro`, `Qwen4-35B-A3B`):** Mechanical scaffolding, boilerplate Gradle/Room/parser tests, and terminal loops (`./gradlew`, lint, R8, `adb`). Respect ~40 req/min free-tier pacing—batch edits cleanly.
- **OpenRouter (`:free`):** Overflow fallback only when AI Studio or NIM stalls/caps.

## Architecture Map (Strict Dependency Direction)
- `:app` — thin composition root, DI wiring, navigation, adaptive shell.
- `:core:domain` — **pure Kotlin ONLY** (zero Android imports). Ports, domain models, Milestone Boss math, loot-table RNG, finance normalization/dedup contracts.
- `:core:data` — Room DB, DataStore, encrypted Drive `appDataFolder` allow-list exporter, LAN QR pairing crypto/transport.
- `:core:design` — 80% Material 3 Expressive (`material3:1.5.0`) + 20% Curbox aesthetic (AMOLED `#000000` / warm Paper light, `1px` hairlines, tabular numerals), multi-layer `StippleCanvas`, `ParticleEmitter`, haptic helpers. **All `@OptIn` experimental M3E APIs (`MaterialShapes`, `LoadingIndicator`, `AppBarWithSearch`) stay isolated here.**
- `:int:*` (dormant by default; depend on `:core:domain` only, never on each other or `:feature:*`):
  - `:int:curbox` (goal-locks, caller verification, **NO bypass button**)
  - `:int:tasks` (`org.tasks.opentasks` ContentProvider)
  - `:int:calendar` (read-only schedule / kizitonwose heatmap feed)
  - `:int:anki` (vendored `FlashCardsContract.kt`, **strictly READ-ONLY**)
  - `:int:fitness` (openGym SAF JSON backup importer/validator)
  - `:int:health-connect` (`connect-client:1.1.0`, **foreground-only reads**)
  - `:int:finance-alerts` (PennyWise `parser-core` subset + Egypt/InstaPay/Telda/myCIB/NBE + dedup)
- `:feature:*` — thin UI screens (`:feature:rpg`, `:feature:budget`, plus home/today, focus, fitness, settings as slices land).

## Hard Non-Negotiables (Fail Review Immediately If Violated)
1. **No backend / no auth / no Play Billing / no remote LLM model downloads.** Local-first, foreground-only sync.
2. **No "Turn Off Locks" / bypass / emergency-unlock UI or domain method** in `:int:curbox` or `:feature:*` (test fakes belong in `src/test` only).
3. **No API keys in backups.** Drive `appDataFolder` exports ONLY through the allow-list `HabitatBackupDto` serializer—never dump raw DataStore/SharedPreferences.
4. **No `org.jetbrains.kotlin.android` plugin.** AGP 9.x has built-in Kotlin; do not use legacy `applicationVariants` DSL.
5. **No background-read Health Connect permission** (`READ_HEALTH_DATA_IN_BACKGROUND` forbidden).
6. **Single-DEX gate runs on R8 `release` ONLY**, never debug. Zero missing R8 rules.
7. **AnkiDroid is read-only** (`ContentResolver.query` only).
8. **No unredacted SMS, balances, API keys, or secrets committed** anywhere in git.
9. **Tier-2 GitHub Extensions Hub is declarative only** (JSON/manifest + pinned SHA/hash check)—zero dynamic DEX / arbitrary code execution.
10. **Exam-week reset kindness:** `:feature:rpg` weekly Milestone Boss resets must never punish, apply negative HP/XP debt, or break motivation during exam weeks.
11. **Reduced-motion & battery safety:** `StippleCanvas` and `ParticleEmitter` must cache offscreen, cap particle counts, stop off-screen, and honor `animator_duration_scale == 0`.

## Definition of Done (Every PR / Slice)
- `./gradlew testDebugUnitTest lintDebug --stacktrace --no-daemon` passes.
- `:app:assembleRelease` succeeds under R8 full-mode with zero missing rules and **exactly 1 `classes*.dex`** file.
- New parsers include **negative tests** (OTPs, declines, negations, unconfirmed refunds, SMS+push duplicates).
- New backup fields include a **poison-key test** proving API keys cannot serialize.