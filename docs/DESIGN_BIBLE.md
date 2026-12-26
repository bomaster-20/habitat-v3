# Habitat Companion V3 — Design Bible (Living Specification)

> **Status:** Wave 0 baseline (`1.0.0-rc1`, `versionCode = 10`, Room v5).  
> **AI Agents Warning:** Do **NOT** auto-start or chain into future waves. Execute **only** the single wave explicitly requested by the user, keep documentation in sync, and stop.

This document is the authoritative, living design and architecture specification for **Habitat Companion V3 (`com.habitat.companion.v3`)**. Every implementation wave (`Wave 1` through `Wave 12E`) updates this file with verified progress, decisions, and audit deltas.

---

## 1. Identity, Primary Devices & Engine-First Architecture

- **App / Package:** Habitat Companion V3 (`com.habitat.companion.v3`) — installs cleanly side-by-side with companion apps and never shares runtime storage with legacy V2.
- **License:** `GNU AGPL-3.0-or-later`. Upstream attributions remain preserved in `NOTICE.md`.
- **Toolchain Baseline:** AGP `9.1.1`, Gradle `9.3.1`, Kotlin `2.2.21`, KSP `2.3.4`, JDK `21`, Room `2.7.1` (schema v5), `material3:1.5.0`, `kizitonwose/Calendar:2.10.1`, `health-connect:1.1.0`, `zxing:core:3.5.3`, `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`. No `org.jetbrains.kotlin.android` plugin.
- **Primary Devices:**
  - **Phone:** Samsung Galaxy S21 FE (`SM-G990E/DS`) — compact vertical cockpit, One UI battery considerations.
  - **Tablet:** Honor Pad 10 PaperMatte — wide adaptive rail/list-detail layouts, MagicOS background guidance, Wi-Fi-only safe (`android.hardware.telephony` `required="false"`).
- **Local-First & Zero-Backend Privacy:** Zero cloud backend, zero auth server, zero ads, zero Play Billing, zero analytics/Crashlytics, zero dynamic DEX loading. Foreground-only sync across companion spokes.
- **Strict Dependency Boundaries (single `:app` module):**
  - `core/domain/` — **pure Kotlin ONLY** (zero `android.*` imports). Models, engines, parsers, deduplicators, RNG, validation, and contracts.
  - `core/data/` — Room DB, DataStore preferences, encrypted backups (`HBTENC1` + allow-list JSON with poison-key guards), LAN QR sync crypto/merge/transport, `AndroidKeyStore` vault, opt-in Gemini REST client.
  - `core/design/` — Material 3 Expressive (`80%`) + restrained Curbox geometry (`20%`: AMOLED `#000000` / warm Paper light, `1px` hairlines, tabular numerals), cached `StippleCanvas`, reduced-motion-safe motion tokens.
  - `integration.*` (never `.int.*`) — dormant-by-default spoke adapters depending only on `core/domain/` contracts (`curbox`, `tasks`, `calendar`, `anki`, `healthconnect`, `fitness`, `financealerts`).
  - `feature/*` & `ui/*` — thin Compose screens bound to immutable state flows.
- **Engine-First, UI-Last Rule:**
  - **Waves 1–11:** Domain math, Room migrations, IPC/provider gateways, parsers, security, negative tests, and minimal wiring only.
  - **Waves 12A–12E:** Visual redesign, navigation/IA cleanup, animated expressive chrome, custom quote studio, and accessibility/RTL polish.
- **Repo Hygiene:**
  - Zero copyrighted story text anywhere in the repo (original dark-fantasy default pack + local JSON story pack importer).
  - Zero real bank SMS, balances, API keys, credentials, or `.keystore`/`.jks` files committed.
  - Zero broad storage permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_*`), zero `CAMERA`, zero `RECEIVE_SMS`, zero `READ_HEALTH_DATA_IN_BACKGROUND`.

---

## 2. Per-Integration Onboarding & Celebrations

Every spoke is **opt-in and defaulted OFF** so new users start with a calm, uncluttered app and unlock capabilities progressively.

1. **Progressive Discovery:**
   - Each integration card presents a clear plain-language purpose, exact permission scope (read-only vs opt-in write), and accurate install status.
   - Android 14+ system APEX detection must be respected (e.g., Health Connect must query `HealthConnectClient.getSdkStatus(context)` rather than assuming Play Store package `com.google.android.apps.healthdata` exists).
   - openGym links and package detection must reflect current official distribution rather than stale hardcoded guesses.
2. **Guided Setup States:**
   - Canonical state machine per spoke: `DISABLED` → `APP_MISSING` / `UPDATE_REQUIRED` → `PERMISSION_MISSING` → `READY` → `SYNC_ERROR`.
   - Sideloaded Android 13–16 guidance surfaces One UI / MagicOS battery and "Allow restricted settings" steps right when needed for `READ_SMS` or Notification Access.
3. **Grounded Celebrations:**
   - First successful spoke connection, first earned Time Bank block, first weekly boss clear, and major PR milestones emit subtle haptic + cached-canvas celebratory feedback.
   - Celebrations strictly honor `animator_duration_scale == 0` / reduced-motion preferences and never block user actions or rely on noisy popups.
   - **No dead-end affordances:** Unwired or unsupported features must be hidden or clearly marked unavailable until implemented.

---

## 3. Anti-Bum-Time Friction Gate, Quotes/Warnings, Curbox Tamper Watch & Emergency Override

Habitat protects deep focus without degrading into punitive dark patterns or fake security theater.

1. **Anti-Bum-Time Friction Gate (Wave 1 / Wave 2):**
   - Leisure/distraction spending draws from earned **Time Bank** balance (`Long` integer minutes/seconds — never floating-point drift).
   - Attempting to spend beyond available earned budget triggers an intentional, calm friction gate (brief pause/reflection prompt, configurable quote/warning, and clear opportunity-cost display) rather than guilt-tripping language.
2. **Customizable Quotes & Warnings:**
   - Users author, curate, toggle, and categorize personal grounding quotes and friction warnings locally (stored in Room/DataStore, included cleanly in allow-list backups, zero copyrighted bundles).
   - Default pack ships strictly original, concise stoic/dark-fantasy reflections.
3. **Curbox Tamper Watch — Verified API v7 Capabilities & Limits:**
   - Habitat binds to Curbox over `ICurboxApi.aidl` (API v7) and never exposes stop, pause, disable, or bypass controls in Curbox integration UI or domain logic.
   - **Exact detection (Focus Groups):** `list("FOCUS_GROUP_DETAILS")` returns sorted `packages` and sorted `websites` lists alongside `blockMode` and `exitable`. Combined with `ICurboxListener.onChanged("FOCUS_GROUPS")` (plus slow fallback polling), Habitat can compute a deterministic SHA-256 baseline hash and detect exact additions, removals, swaps, or rule changes.
   - **Count/State detection only (Standalone Groups):** `APP_BLOCKER_GROUPS`, `KEYWORD_GROUPS`, and `GRAYSCALE_GROUPS` expose only `id`, `name`, `isActive`, and integer `apps`/`keywords` counts (no package/keyword arrays). Habitat can detect active-state flips, renames, deletions, and count changes — **not** 1-for-1 swaps inside those standalone groups.
   - **Honest UI requirement:** Tamper-watch status surfaces must transparently distinguish exact Focus Group hashing from count-only monitoring on standalone groups.
   - **Mutation guardrail:** Although AIDL v7 exposes `SAVE_FOCUS_GROUP` and `DELETE_FOCUS_GROUP`, Habitat must never invoke weakening mutations.
4. **Emergency Override Policy:**
   - **Curbox Goal-Locks:** Strictly immutable from Habitat — zero "Turn Off Locks", pause, or bypass API/UI in `integration/curbox/` or `feature/*`.
   - **Habitat Soft Friction Gates (Time Bank / non-lock habits):** Must explicitly distinguish *soft self-regulation friction* (e.g., exam-week kindness reset, deliberate cooldown-logged manual override with transparent ledger entry and zero HP/XP debt) from Curbox hard locks.

---

## 4. Core Economy & All 8 Dedicated Integrations (Waves 1–9)

### Wave 1 — Core Time Bank Engine
- **Not yet implemented** in `1.0.0-rc1` (`grep` for `TimeBank` / `TIME_BANK` = 0 hits).
- Pure-Kotlin ledger under `core/domain/` with immutable append-only earn/spend entries (`Long` minor time units), deterministic balance fold, daily/weekly rollover caps, soft friction-gate evaluator, and exam-week reset kindness (zero negative debt).
- Backed by Room schema migration (advancing cleanly beyond v5 with exported schema JSON and migration tests).

### Wave 2 — Curbox Deepening (`integration/curbox/`)
- Upgrade `CurboxContract.kt` and `AndroidCurboxGateway.kt` beyond one-shot `FOCUS_ACTIVE` / `FOCUS_GROUPS` queries.
- Add `FOCUS_GROUP_DETAILS` SHA-256 baseline hashing, `APP_BLOCKER_GROUPS` / `KEYWORD_GROUPS` / `GRAYSCALE_GROUPS` metadata/count snapshots, lifecycle-aware `ICurboxListener` registration for `onChanged("FOCUS_GROUPS")`, and reconnect backoff while keeping **zero** lock-weakening calls.

### Wave 3 — Optional BYOK Gemini Vault & AI (`core/data/security/`, `core/data/ai/`)
- Harden `LocalSecretVault` (`AndroidKeyStore` AES-256-GCM) and `GeminiRewardEvaluator` (default **OFF**, HTTPS-only to `generativelanguage.googleapis.com`, strict timeout & offline fallback, poison-key guarantee ensuring API keys never enter backups or logs).
- Audit prompt/response schemas for deterministic integer bounds so AI evaluation can never corrupt core ledger or boss HP math.

### Wave 4 — Tasks.org Integration (`integration/tasks/`)
- Harden foreground-only `org.tasks.opentasks` `ContentProvider` sync (`READ_TASKS` only), recurrence/priority mapping, incremental delta sync, and clean separation of `TASKS` destination routing (fixing the current `MainActivity.kt:1280` route alias to `TodayScreen`).

### Wave 5 — Device Calendar Integration (`integration/calendar/`)
- Harden read-only `CalendarContract.Instances` queries (`READ_CALENDAR` only), multi-calendar filtering, all-day/DST timezone correctness, and eliminate duplicate Calendar display on `TodayScreen` (`TodaySpokeCards` vs `TodayTimelineStrip`).

### Wave 6 — AnkiDroid Integration (`integration/anki/`)
- Keep vendored `FlashCardsContractSubset.kt` strictly **read-only** (`ContentResolver.query` only; zero writes even though AnkiDroid's platform permission string is named `READ_WRITE_DATABASE`).
- Add graceful "Enable AnkiDroid API" state detection, deck-level review delta extraction, and Time Bank / RPG synergy event emission.

### Wave 7 — Health Connect Integration (`integration/healthconnect/`)
- Keep `HealthConnectClient.getSdkStatus(context)` as the single source of truth for availability on Android 14+ APEX devices (fixing `ExternalAppLauncher.isInstalled(HEALTH_CONNECT)` false negative).
- Strictly foreground-only reads (`READ_STEPS`, `READ_SLEEP`, `READ_EXERCISE`, `READ_HEART_RATE`, `READ_NUTRITION`, `READ_TOTAL_CALORIES_BURNED`; zero background read permission).

### Wave 8 — openGym Integration (`integration/fitness/`)
- Verify and update official install link and actual Android package IDs in `ExternalAppLinks.kt` and `ExternalAppLauncher.kt` (replacing stale GitHub-only URL and guessed `com.opengym` / `io.opengym` IDs).
- Harden zero-permission SAF `OpenDocument` JSON backup importer (`OpenGymImporter.kt`) with PR delta extraction and malformed-file negative tests.

### Wave 9 — Egypt Finance Alerts (`core/domain/finance/`, `integration/financealerts/`)
- Fix `AndroidFinanceSmsScanner.kt` hard limits (`LOOKBACK_MS = 14 days`, `MAX_MESSAGES = 200`) with configurable lookback windows, cursor pagination, and clear scan-window status reporting.
- Fix `EgyptFinanceAlertParser.kt` BiDi/Unicode isolate stripping (`\u200E`, `\u200F`, `\u202A`–`\u202E`, `\u2066`–`\u2069`), greedy Arabic merchant regex truncation (`16 يوم`, `Cai`, `PAYMOB-` leaks), and transaction-amount vs fee/balance disambiguation.
- Verify `FinanceAlertNotificationListenerService` `android:exported` attribute against Android 12+ system binding rules (`exported="false"` currently declared in `AndroidManifest.xml:97`).
- Add comprehensive negative test suites (OTPs, declines, negations, unconfirmed refunds, BiDi mixed-direction strings, SMS+push deduplication). Raw alert text is never persisted.

---

## 5. Bolted-On RPG Module & Synergy Bus (Waves 10–11)

The RPG module bolts cleanly onto core productivity & Time Bank events via pure-Kotlin domain contracts so disabling RPG never breaks Today, Tasks, Calendar, Finance, or Curbox.

### Wave 10 — Content Depth, Story Pack Importer, Pixel Dungeon, Skill Tree & Economy
- **52 Weekly Bosses:** Annual rotation of 52 distinct bosses with deterministic scaling, themes, and exam-week reset kindness (zero HP/XP debt).
- **Local Story Pack Importer:** Zero copyrighted text bundled in-app or in Git. Ships an original dark-fantasy default pack + validated JSON importer (schema check, size cap, poison/script-field rejection) for user-authored or community local packs.
- **Pixel / Hairline 2D Dungeon:** Evolves `DungeonMapCanvas` with optional crisp stepped/pixel geometry, minimal glowing player dot (no cartoon hero sprite), branching procedural paths, scattered loot caches, shrines, camps, and boss finale.
- **5-Branch Skill Tree:** Expand from the current Slice 5C 3-branch catalog (`FOCUS`, `DISCIPLINE`, `RESILIENCE`, 12 nodes) to a full **5-branch** Skill Tree with dual Visual Graph + List views.
- **Shop & Relic Forging:** Deterministic crafting/forging sinks converting duplicate relics and earned shards into non-pay-to-win cosmetics, boss themes, and balanced boon upgrades.
- **5 Gambling / Risk-Reward Modes:** Five transparent, purely virtual, deterministic RNG mini-modes (zero real money, zero ads, strict loss caps protecting exam-week morale and core productivity stats).

### Wave 11 — Synergy Bus, Wrapped & Setup Builder
- **7 Cross-Integration Synergies:** Event-driven pure-Kotlin synergy bus linking verified habits across spokes (e.g., Focus + Anki review, Sleep + Morning Frog, openGym PR + Boss Crit, Calendar Block + Focus Streak, Finance No-Spend + Time Bank Bonus, Tasks Clear + Loot Cache, Multi-Spoke Daily Combo).
- **Period Wrapped (Local Recap):** On-device weekly/monthly/annual recap generated purely from persisted Room records (exportable as redacted local summary image/text, zero cloud upload).
- **Setup Builder:** Declarative wizard/preset builder letting users compose which spokes, RPG depth, synergy rules, and Time Bank policies are active for a given season (e.g., *Exam Mode*, *Deep Build*, *Minimalist*).

---

## 6. Phase D — Flagship UI Waves (Waves 12A–12E)

Executed **only after** Waves 1–11 engines and tests are verified:

- **Wave 12A — Navigation, IA & Bug Cleanup:**
  - Give `Tasks` its own dedicated screen instead of aliasing `TodayScreen` (`MainActivity.kt:1280`).
  - Deduplicate `Today Agenda` (`TodaySpokeCards.kt`) vs `Today Timeline` (`TodayTaskComponents.kt`) on `TodayScreen`.
  - Fix `JourneyScreen` third sub-tab clipping (`Story & Relics` → `Story &`) on compact phone widths (`Modifier.weight(1f)` + `maxLines = 1` without ellipsis/shorter label).
  - Audit `HubScreen` `AnimatedContent` transitions for any overlapping frame flicker across `HubCategoryId` rows.
  - Ensure pure AMOLED `#000000` stays truly un-tinted when `BackgroundStyle.SOLID` is active and clarify/retune `TINTED` radial glow strength so PaperMatte/AMOLED presets never produce muddy olive/gold tints accidentally.
- **Wave 12B — Adaptive Canvas & Pixel/Stipple Visual Craft:** Refine `StippleCanvas` offscreen caching, `DungeonMapCanvas` clarity across phone/tablet, and tabular numeral density.
- **Wave 12C — Animated Expressive Tab Icons & Chrome:** Spring-driven animated Material 3 Expressive tab icons for `HabitatFloatingPillNavBar` (phone) and `HabitatWideNavigationRail` (tablet), respecting `animator_duration_scale == 0`.
- **Wave 12D — Custom Quote & Friction Warning Studio:** Full local editor, pack manager, preview card, and category tagging for anti-bum-time quotes and warnings.
- **Wave 12E — Flagship Polish, RTL, Accessibility & Release Gate:** Arabic/BiDi RTL layout verification, `48.dp` minimum touch targets, `contentDescription` / `testTag` completeness, frame-budget audit, full R8 single-DEX release verification.

---

## 7. 29-Wave Progression Status Table (Locked Core-First Plan)

| Wave | Phase | Scope | Status |
| --- | --- | --- | --- |
| **0** | Baseline | Design Bible, Re-Import Guard & Read-Only Audit (`HabitatDatabase` v5; Curbox `FOCUS_GROUP_DETAILS` vs count-only standalone groups; `SkillTreeModels.kt` 3 branches / 12 nodes, no `Urge-Parry`/`Deep Current`) | `[x]` |
| **1A** | Phase 1 — Cores | 29-Wave Doc Sync, De-Spaghetti Refactor & Typed `HabitatEventBus` Spine | `[x]` |
| **1B** | Phase 1 — Cores | Time Bank & Customizable Anti-Bum Friction Core (rotating quotes, emojis, `"Am I choosing to be a bum?"`, consequences, Dev Lab hooks) | `[x]` |
| **1C** | Phase 1 — Cores | Integration Intro, Selectable Celebrations (**puppy/mascot vs. M3E burst**) & `SynergyRegistry` Core | `[x]` |
| **2** | Phase 2 — Integrations | Curbox (`FOCUS_GROUP_DETAILS` hash watch + `onChanged("FOCUS_GROUPS")`, standalone counts/state only) | `[ ]` |
| **3** | Phase 2 — Integrations | BYOK Gemini AI (`LocalSecretVault`, offline fallback, strict bounds) | `[ ]` |
| **4** | Phase 2 — Integrations | Tasks.org (Read+Write) | `[ ]` |
| **5** | Phase 2 — Integrations | Calendar (Read+Write + Movie `-1h/+1h` Auto-Pass) | `[x]` |
| **6** | Phase 2 — Integrations | AnkiDroid (Read-only + nested tree model) | `[x]` |
| **7** | Phase 2 — Integrations | Health Connect `1.1.0` (`getSdkStatus` fix, foreground-only reads) | `[x]` |
| **8** | Phase 2 — Integrations | openGym (Play Store/GitHub parity + SAF folder + HC bridge) | `[x]` |
| **9** | Phase 2 — Integrations | Egypt Finance Engine (EN/AR minor-unit parser, BiDi fix, `exported="true"` listener, `±5m` dedup & Cinema hook) | `[x]` |
| **10A** | Phase 3 — RPG Engines | Shared RPG Core & Economy Spine (zero UI yet) | `[x]` |
| **10B** | Phase 3 — RPG Engines | 52-Boss / Acts / Mega Boss / JSON Story Pack Importer | `[x]` |
| **10C** | Phase 3 — RPG Engines | Procedural Dungeon Graph & Movement (synced tasks, zoom-out path log) | `[x]` |
| **10D** | Phase 3 — RPG Engines | Dungeon Combat, Critters & 2-Day Permadeath | `[x]` |
| **10E** | Phase 3 — RPG Engines | 5-Branch Skill Tree DAG | `[x]` |
| **10F** | Phase 3 — RPG Engines | Shop, Relic Shards & Forging | `[x]` |
| **10G** | Phase 3 — RPG Engines | Isolated Virtual Gambling (all 5 modes; Bum Time when RPG OFF, Gold + Bum Time when RPG ON) | `[x]` |
| **10H** | Phase 3 — RPG Engines | Weekly 7-stat + Yearly 14-page Wrapped Engine | `[x]` |
| **11** | Phase 4 — Glue | All 7 Cross-Integration Synergies + Live `ON_RESUME` Setup Builder State (only Curbox + AI Proof default ON) + `habitatv3://pair` QR sync extension | `[ ]` |
| **12A** | Phase 5 — UI & Craft | Design System, Pure AMOLED / Warm Paper, V2 Theme Editor, Chrome, Flexible 3–8+ Tab Bar & Double-Tap Search Bubble | `[ ]` |
| **12B** | Phase 5 — UI & Craft | Morphing Animated Tab Icons, Selectable Celebration Overlay, Wiggly Downloading Bar, 20s Friction Gate, Quote Studio & `?` Hints | `[ ]` |
| **12C** | Phase 5 — UI & Craft | Core Screens, Setup Builder, Finance Overhaul, Nested Anki Browser, Profile+Heatmap, Settings Overhaul & Dev Lab UI | `[ ]` |
| **12D** | Phase 5 — UI & Craft | Stipple Bosses & 5-Branch Skill Tree Canvas | `[ ]` |
| **12E** | Phase 5 — UI & Craft | Shop, Forging, Gambling Animations & Wrapped UI | `[ ]` |
| **12F** | Phase 5 — UI & Craft | **Pokémon R/S/E Pixel Art Asset & Sprite Pipeline** | `[ ]` |
| **12G** | Phase 5 — UI & Craft | **Pixel Dungeon Canvas, Stone-Brick Frame, Wipe & Zoom-Out Map** | `[ ]` |
| **12H** | Phase 5 — UI & Craft | True Tablet Multi-Pane Scaling & Final S21 FE / Honor Pad 10 QA | `[ ]` |

---

## Appendix A — Wave 0 Read-Only Audit Baseline (Verified Paths)

All findings below were verified directly against files on disk during Wave 0 (`1.0.0-rc1`, `versionCode = 10`, Room v5). Zero source files were modified in Wave 0.

1. **Curbox AIDL v7 (`app/src/main/aidl/neth/iecal/curbox/api/ICurboxApi.aidl:5-13`, `ICurboxListener.aidl:3-5`, `integration/curbox/AndroidCurboxGateway.kt:54-108`):**
   - Current gateway performs one-shot binds only (`apiVersion`, `isGranted`, `query(FOCUS_ACTIVE)`, `list(FOCUS_GROUPS)`, `execute(CMD_START_FOCUS)`) and unbinds immediately; `ICurboxListener` is unused.
   - `docs/reference/curbox/CURBOX_API.md` confirms `FOCUS_GROUP_DETAILS` (line 568) exposes sorted `packages` + `websites`, and `onChanged("FOCUS_GROUPS")` (lines 334–335) fires on group edits. Standalone `APP_BLOCKER_GROUPS`, `KEYWORD_GROUPS`, and `GRAYSCALE_GROUPS` (lines 569–579) expose counts/state only — not selected contents.
2. **Manifest Permissions (`app/src/main/AndroidManifest.xml:8-25, 46-47, 57-68, 95-103`):**
   - Exact 12 `<uses-permission>` entries (`INTERNET`, `ACCESS_NETWORK_STATE`, `READ_CALENDAR`, `org.tasks.permission.READ_TASKS`, `com.ichi2.anki.permission.READ_WRITE_DATABASE`, `READ_SMS`, and 6 read-only Health Connect permissions), plus `android.hardware.telephony` `required="false"`.
   - `FinanceAlertNotificationListenerService` currently sets `android:exported="false"` (line 97) — flagged for Wave 9 verification on Android 12+.
3. **Screenshot Bugs Traced to Code:**
   - `MainActivity.kt:1280` aliases `UiDestinationId.TASKS.name` directly to `TodayScreen(...)` — **fixed in Wave 1A** (`feature/tasks/TasksScreen.kt`).
   - `TodayScreen.kt:305, 322` renders both `CalendarSpokeCard` (`Today Agenda`, `TodaySpokeCards.kt:340`) and `TodayTimelineStrip` (`Today Timeline`, `TodayTaskComponents.kt:142`) — **fixed in Wave 1A** (`TodayTimelineStrip` deleted).
   - `JourneyScreen.kt:96, 298-318` places `"Story & Relics"` inside `Modifier.weight(1f)` with `maxLines = 1` and no ellipsis/short label — **fixed in Wave 1A** (shortened to `"Relics"` with `TextOverflow.Ellipsis`).
   - `HubScreen.kt:681-718` iterates `HubCategoryId.entries` once; duplicate rows and repeated `No Weekly Boss yet` / `DAILY RECAP` cards on `JourneyScreen` (`lines 458-596`) are stitching artifacts or brief `AnimatedContent` transition overlaps — Wave 1A added explicit `contentKey` on `HubScreen`'s `AnimatedContent`.
   - `HabitatLiquidBackground.kt:66-119` overlays gold/positive radial gradients over `#000000` when `BackgroundStyle.TINTED` or `ANIMATED_LIQUID_GRADIENT` is selected (`Solid` draws nothing) — deferred to Wave 12A.
4. **SMS Scanner & BiDi Parser (`integration/financealerts/AndroidFinanceSmsScanner.kt:32-33, 56-65`, `core/domain/finance/EgyptFinanceAlertParser.kt:74-79, 223-227`):**
   - Hardcoded 14-day lookback (`LOOKBACK_MS = 14L * 86_400_000L`) and `MAX_MESSAGES = 200` cap with no pagination.
   - Greedy mixed Arabic/Latin merchant regex (up to 36 chars) and narrow stop-word strip leak fragments (`16 يوم`, `Cai`, `PAYMOB-`); BiDi isolates are not stripped, and amount regexes pick the first match unconditionally.
5. **openGym & Health Connect Detection (`core/domain/integration/ExternalAppLinks.kt:48, 82-84, 224`, `integration/ExternalAppLauncher.kt:24-35, 63`, `integration/healthconnect/AndroidHealthConnectGateway.kt:51-56`, `core/domain/ui/SetupStatusResolver.kt:156`):**
   - openGym uses GitHub Releases URL with `packageName = null` and guessed `com.opengym`/`io.opengym` IDs.
   - `ExternalAppLauncher.isInstalled(HEALTH_CONNECT)` checks Play Store package `com.google.android.apps.healthdata`, causing false "App Missing" status on Android 14+ where Health Connect is a system APEX module despite `AndroidHealthConnectGateway` calling `HealthConnectClient.getSdkStatus(context)`.
6. **Skill Tree Baseline (`core/domain/rpg/SkillTreeModels.kt`):**
   - Current Slice 5C catalog contains 3 branches (`FOCUS`, `DISCIPLINE`, `RESILIENCE`, 12 nodes). Legacy draft names (`Urge-Parry`, `Deep Current`) do not exist in the codebase.

---

## Appendix B — Wave 1A Spaghetti Inventory & Event Bus Baseline

- **Typed Pure-Kotlin Event Bus (`core/domain/bus/`):**
  - `HabitatEvent.kt` (`EventSource` enum + sealed interface `HabitatEvent` with 33 primitive/value-typed events; zero `android.*` imports).
  - `HabitatEventBus.kt` (`HabitatEventBus`, `ofType<T>()`, `DefaultHabitatEventBus` with `replay = 0`, `extraBufferCapacity = 64`, `BufferOverflow.DROP_OLDEST`).
  - Unit tests: `app/src/test/kotlin/com/habitat/companion/v3/core/domain/bus/HabitatEventBusTest.kt` (`113/113` total unit tests passing).
- **Extracted App Spine (`app/`):**
  - `HabitatAppContainer.kt` (process-scoped singletons + single `HabitatEventBus` instance).
  - `HabitatSpokeCoordinator.kt` (foreground `ON_RESUME` spoke sync, Curbox start, openGym SAF import, SMS scan + event emissions).
  - `HabitatBackupCoordinator.kt` (SAF JSON/`.hbtenc` backup, UI preset, Tier-2 extension manifest I/O).
  - `HabitatNavigationHost.kt` (route host, adaptive `Scaffold` chrome, task/boss/dungeon/sync event emissions).
- **Top 10 Largest `.kt` Files (Before → After Wave 1A):**
  - `MainActivity.kt`: `1,713` → `311` lines (de-god-filed into `app/`).
  - `HubCategoryDetailScreen.kt`: `1,116` lines (split target in Phase 5 / Wave 12C).
  - `HabitatNavigationHost.kt`: `1,092` lines (new extracted host; candidate for route-group splitting in Waves 11–12C).
  - `JourneyScreen.kt`: `962` → `965` lines.
  - `TodayTaskComponents.kt`: `888` → `689` lines (redundant `TodayTimelineStrip` removed).
  - `HubScreen.kt`: `815` → `816` lines.
  - `RoomHabitatRepository.kt`: `730` lines.
  - `LanSyncAndBackupSection.kt`: `716` lines.
  - `SettingsSearchCatalog.kt`: `708` lines.
  - `DungeonMapCanvas.kt`: `548` lines / `SkillTreeScreen.kt`: `546` lines.
- **Exported Room Schemas (`app/schemas/com.habitat.companion.v3.core.data.db.HabitatDatabase/`):** `2.json`, `4.json`, `5.json` (`HabitatDatabase` untouched at `version = 5`).
- **`habitatv3://pair` LAN QR Sync Files (preserved untouched):** `MainActivity.kt`, `app/HabitatNavigationHost.kt` (wiring), `core/domain/sync/LanPairingModels.kt`, `core/data/sync/LanSyncCrypto.kt`, `core/data/sync/LanSyncMerger.kt`, `core/data/sync/LanSyncTransport.kt`, `core/data/sync/QrCodeRenderer.kt`, `feature/hub/LanSyncAndBackupSection.kt`, `feature/budget/HubScreen.kt`, `feature/hub/HubCategoryDetailScreen.kt`.
- **Deferred Unreferenced `*Port.kt` Files (kept untouched for Waves 2–9):** `AnkiPort.kt`, `CalendarPort.kt`, `CurboxPort.kt`, `FinanceAlertsPort.kt`, `FitnessPort.kt`, `HealthConnectPort.kt`, `TasksPort.kt`.

---

## Appendix C — Wave 1B Finalized Economy & Friction Defaults

- **Time Bank Economy (`core/domain/timebank/`):**
  - Focus reward math: `<15m -> 0`, `25m -> +5m`, `50m -> +10m`, `90m -> +18m` (generic `1m per 5m` rounded down for `15..180m`).
  - Rewards: AI Proof `+5m`, Anki S1 `+15m`, Anki S2 `+10m`, Boss Defeat `+45m`, Gold Exchange `30 Gold -> +10m`.
  - Daily Category Caps (`00:00` local reset): `LABS = 30m`, `LECTURES = 20m`, `TASKS_MISC = 40m`, `ANKI = 25m` (`FOCUS`, `BOSS`, `GOLD_EXCHANGE` uncapped by category caps).
  - Weekend default: `FRIDAY` & `SATURDAY` (Egypt Fri–Sat; configurable for users abroad). Hard cap: `1` auto free weekend + max `1` earned extra/week.
  - Free Weekday Pass: max `2/month` (blocked during exam week, incomplete weekly required tasks, active rule-break cooldown, weekend/already active, or active override debt).
  - Early Re-Lock Refund: whole unused minutes returned (`10m` started, re-locked at `60s` → `+9m`; `10m+` → `0m`; backwards clock skew clamped; no double refund).
- **Anti-Bum Friction Core (`core/domain/friction/`):**
  - Minimum countdown floor: hard `20s` breathing countdown (lowering below 20s is clamped and classified `SEVERE`).
  - Consequences: `24h` default cap-raise / rule-loosening cooldown, `15m` default `OVERRIDE_DEBT`, `25` suggested RPG Gold penalty emitted via event bus for Wave 10A, permanent `rule_break_records` audit ledger.
  - Built-in editable quote pools (with fallback safety nets so pools can never be emptied):
    - `GATE_REALITY_CHECK`: **15** distinct quotes with emojis.
    - `TYPED_VERIFIER`: **5** rotating confessions led by **`"Am I choosing to be a bum?"`**.
    - `CURBOX_TAMPER_CALLOUT`: **5** distinct blunt callouts led by `"What the fuck are you doing? Why are you being a bum?"`.
- **Persistence (`HabitatDatabase` v5 → v6, `MIGRATION_5_6`, `6.json`):**
  - Added `time_bank_entries`, `active_bum_sessions`, `free_weekday_passes`, `friction_quotes`, `rule_break_records`, and `friction_cooldowns` (zero `fallbackToDestructiveMigration()`).
  - Additive optional fields added to `HabitatBackupDto` preserving `schemaVersion = 1` backward compatibility and poison-key guard.
- **Headless Dev Lab (`app/HabitatDevLabController.kt`):** Guarded by `devLabEnabled` (defaults `false`); synthetic rows marked `isSyntheticDev = true` and cleared selectively.

---

## Appendix D — Wave 1C Finalized Onboarding, Celebrations & SynergyRegistry Contracts

- **`HabitatModuleId` (11 modules — `core/domain/onboarding/OnboardingModels.kt`):**
  - Default **ON** (`defaultEnabledInSetup = true`): **`CURBOX`**, **`GEMINI_AI`**.
  - Default **OFF** (`defaultEnabledInSetup = false`): `TASKS_ORG`, `CALENDAR`, `ANKI_DROID`, `HEALTH_CONNECT`, `OPEN_GYM`, `FINANCE_ALERTS`, `LAN_SYNC`, `RPG_ENGINE`, `GAMBLING_STAKES`.
  - Bridges 1:1 with Tier-1 `IntegrationId` via `toIntegrationIdOrNull()`, `fromIntegrationId()`, and `fromEventId(raw)` (zero duplicate Tier-1 spoke enums).
- **`IntegrationIntroCatalog`:** 11 complete, honest `IntegrationIntroSpec` entries grounded strictly in verified capabilities (Anki read-only, Calendar zero Gmail OAuth, openGym Play Store + GitHub parity, Curbox `FOCUS_GROUP_DETAILS` exact hash vs standalone counts-only).
- **`CelebrationStyle` (toggleable):** `EXPRESSIVE_MASCOT` (default — cute animated puppy/badge) and `ABSTRACT_M3E_BURST` (icon/relic/confetti burst).
- **`CelebrationEventKind`:** `INTEGRATION_ACTIVATED`, `SYNERGY_UNLOCKED`, `BOSS_DEFEATED`, `RELIC_CHEST_OPENED`, `RELIC_FORGED`, `GAMBLING_JACKPOT`, `WRAPPED_MILESTONE`.
- **`ActivationSimulationPlan`:** 4 honest local steps (~`1,600ms` total, cancellable, zero fake MB/DEX downloads); collapses to 1 instant step when `reducedMotionEnabled == true`.
- **`SynergyId` (7 synergies — `core/domain/synergy/`):**
  1. `ANKI_REVIEW_SHIELD_AND_RECALL_CHAIN` (`ANKI_DROID`, `CALENDAR`, `RPG_ENGINE`)
  2. `FITNESS_RECOVERY_COMBAT_LOOP` (`OPEN_GYM`, `HEALTH_CONNECT`, `RPG_ENGINE`)
  3. `FINANCE_BUDGET_DIVIDEND_AND_CINEMA` (`FINANCE_ALERTS`, `CALENDAR`; enhanced by `RPG_ENGINE`)
  4. `EXAM_WEEK_AUTO_LOCKDOWN` (`CALENDAR`, `CURBOX`; enhanced by `RPG_ENGINE`)
  5. `VOICE_TO_PROOF_PIPELINE` (`GEMINI_AI`, `TASKS_ORG`, `CALENDAR`, `CURBOX`)
  6. `SENSOR_AND_WAR_ROOM_SPLIT` (`LAN_SYNC`; enhanced by `HEALTH_CONNECT`, `FINANCE_ALERTS`, `RPG_ENGINE`)
  7. `SYNERGY_DISCOVERY_AND_INFOGRAPHIC` (`CURBOX`, `GEMINI_AI` — active on default setup)
- **Persistence & Coordination:** Isolated `habitat_onboarding` DataStore (`DataStoreOnboardingRepository`, keeping Room untouched at **`version = 6`**), process-scoped `HabitatOnboardingCoordinator` (loop-free `IntegrationActivated` → `SynergyUnlocked`), additive optional `onboardingState: OnboardingBackupDto? = null` (`schemaVersion = 1` preserved), and Dev Lab hooks (`simulateIntegrationIntro`, `simulateIntegrationCelebration`, `simulateSynergyCelebration`, `simulateRpgCelebration`).

---

## Appendix E — Wave 2 Finalized Curbox AIDL v7 & Tamper Watcher Contract

- **Verified AIDL v7 Surface (`CurboxContract.kt`, `AndroidCurboxGateway.kt`):**
  - Permitted queries (all string-typed JSON): `FOCUS_ACTIVE`, `SCREENTIME_TODAY`, `REELS_TODAY`.
  - Permitted lists (typed JSON): `FOCUS_GROUPS`, `FOCUS_GROUP_DETAILS` (v7+ with sorted `packages` and `websites` arrays), `APP_BLOCKER_GROUPS`, `KEYWORD_GROUPS`, `GRAYSCALE_GROUPS`, and `STATUS`.
  - Permitted listener events (`ICurboxListener.onChanged`, v6+/v7+): `"FOCUS"` and `"FOCUS_GROUPS"`, debounced by `500ms` with safe `ServiceConnection` and `RemoteException`/`DeadObjectException` handling.
  - Permitted command: **`START_FOCUS` only** (optional `ends_at` v4+). `CurboxContract.requirePermittedCommand()` throws `SecurityException` for every forbidden command (`SAVE_FOCUS_GROUP`, `DELETE_FOCUS_GROUP`, `STOP_FOCUS`, blocker toggles, DND, unlock condition commands, `HOST_COMPANION`).
  - Dormant `integration/curbox/CurboxPort.kt` deleted.
- **Honest Tamper Detection (`core/domain/curbox/CurboxTamperEngine.kt`):**
  - Deterministic, order-invariant SHA-256 `computeGroupHash()`.
  - Focus groups with v7 `FOCUS_GROUP_DETAILS` report exact removed/added packages and websites (`exactDiffAvailable = true`).
  - Older Curbox builds (`< v7`) and standalone groups (`APP_BLOCKER`, `KEYWORD`, `GRAYSCALE`) report counts/active-state changes only (`exactDiffAvailable = false`) — zero fabricated item names.
  - Initial baseline (`null`) and package switches (`neth.iecal.curbox` ↔ `neth.iecal.curbox.debug`) silently reset baseline without false alerts.
  - `alertOnAdditions = false` by default; early focus lock exit past a `60s` grace window emits `ACTIVE_FOCUS_ENDED_EARLY_SUSPECT`.
  - Baseline reset requires passing the Anti-Bum Friction Gate for `MODIFY_CURBOX_ALLOWLIST_SETTINGS`.
  - Disabling the Curbox check routes through `HabitatSpokeCoordinator.requestDisableCurboxCheck()` (`DISABLE_SPOKE` friction gate).
- **Persistence, Notifications & Permissions:**
  - Dedicated **`habitat_curbox`** DataStore (`DataStoreCurboxPreferencesStore`) keeps `HabitatDatabase` frozen at **`version = 6`** (`6.json` untouched).
  - Manifest adds **`android.permission.POST_NOTIFICATIONS`** only (`12 -> 13`), guarded at runtime on Android 13+ with graceful in-app alert queue fallback if denied. Zero `QUERY_ALL_PACKAGES`.
  - Background limitation: Android restricts persistent background service binds for non-FGS companion apps, so `ICurboxListener` binds during active/foreground lifecycle and `checkNow()` reconciles on foreground Curbox syncs.
  - Pure-JVM `CurboxJsonParser` uses `kotlinx.serialization.json` (`148/148` unit tests green).

---

## Appendix F — Wave 3 Finalized BYOK Gemini AI & Voice Task Contract

- **Configurable Model Presets (`core/domain/ai/AiConfigModels.kt`, zero `gemini-2.5-*` defaults):**
  - Default: **`gemini-3.5-flash-lite`** (fast structured multimodal verification).
  - Presets: **`gemini-3.8-flash`** (harder reasoning / exam gap filling) and **`gemini-4-hydrogen`** (thinking-enabled Gemini 4; `maxOutputTokens >= 2048` accounts for thinking tokens).
  - Custom model IDs supported with path-injection sanitization; HTTP `404` surfaces `MODEL_DEPRECATED_OR_404` explicitly without silently swapping the user's selected model.
- **Vault & Transport Security:**
  - API key lives strictly inside `LocalSecretVault` (`AndroidKeyStore` AES-256-GCM, `noBackupFilesDir`, atomic temp-file write, excluded from backups & LAN sync).
  - Outbound calls hit `https://generativelanguage.googleapis.com/v1beta/models/{modelId}:generateContent` strictly via **`x-goog-api-key`** header (`instanceFollowRedirects = false`, zero `?key=` query params).
  - Every HTTP/network error string is scrubbed via `AiKeyRedactor.sanitizeErrorMessage()`.
- **Strict Study Proof & 10-Min Offline Grace Queue:**
  - Anti-duplicate SHA-256 check rejects reused images over a 24h / 50-proof rolling window before any network call.
  - Zero silent auto-pass: `FAIL`, `DEFERRED_GRACE_WINDOW`, offline/timeout, HTTP `401/403/404/429/5xx`, missing key, `MAX_TOKENS`, `SAFETY_BLOCKED`, or missing `reason` **always pay `0m`**.
  - Queued photo metadata lives in **`habitat_ai`** DataStore (`DataStoreAiPreferencesStore`, keeping Room frozen at **`version = 6`**) while compressed image bytes live in `cacheDir/habitat_proof_drafts/` (auto-deleted on `PASS`, `FAIL`, or 10-minute expiry).
- **Non-Study, Voice & Exam Gap Contracts (Wave 4/5 Ready):**
  - `NonStudyEstimator`: 8 presets first, hard AI clamps (`5..240m` duration, `0..15m` reward), offline fallback.
  - `VoiceTaskParserModels` / `VoiceTaskValidator`: max `12` tasks/batch, preserves `proofContextTag` for Study Proof, ISO hint check, offline basic delimiter splitter.
  - `SpeechRecognizerIntentHelper`: delegates capture via `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` (**zero `RECORD_AUDIO`**; manifest remains **`13`** permissions).
  - `ExamGapFillerValidator`: validates ISO dates, caps at `20` items, marks offline placeholders `needsManualConfirmation = true`.
  - Disabling AI Proof routes through `HabitatSpokeCoordinator.requestDisableAiProofCheck()` (`FrictionRuleId.DISABLE_AI_PROOF`, `SEVERE` gate).
  - Test baseline: **`158/158`** unit tests passing.

---

## Appendix G — Wave 4 Finalized Tasks.org Opt-In Read+Write Contract

- **Verified Provider Surface (`integration/tasks/TasksContract.kt`, `AndroidTasksGateway.kt`):**
  - Authority & Package: `org.tasks` / `content://org.tasks.opentasks/tasks` (`list` URI: `tasklists`).
  - Core baseline columns: `_id`, `title`, `status` (`STATUS_NEEDS_ACTION = 0`, `STATUS_COMPLETED = 2`), `due`.
  - Optional OpenTasks columns (`_uid`, `list_id`, `description`, `priority`, `rrule`, `completed`, `deleted`, `last_modified`) read defensively via `projection = null` and `getColumnIndex(col) >= 0` so schema drift across Tasks.org builds never crashes.
  - Lazy `Uri` initialization keeps `TasksContract` constants and RRULE helpers pure-JVM testable.
  - Dormant `integration/tasks/TasksPort.kt` deleted; `pullReadOnlyTasks()` preserved for existing callers (`Slice3SpokesTest`, `TodaySpokeCards`).
- **Opt-In Write Safety & Permissions:**
  - Manifest adds **`org.tasks.permission.WRITE_TASKS`** only (`13 -> 14`).
  - **`writeEnabled` in `habitat_tasks` DataStore defaults strictly to `false`**: even when Android grants `WRITE_TASKS`, zero inserts/updates occur unless the user explicitly enables write mode (`READ_WRITE_DISABLED_BY_USER` vs. `READ_WRITE_READY`).
  - When STT tasks arrive while write mode is OFF, denied, or Tasks.org is absent, they persist safely in `pendingLocalSttTasks` and merge cleanly into `GroupedTasksSnapshot` without duplicating once synced (matched via SHA-256 `idempotencyKey`).
- **Pure-Kotlin Domain (`core/domain/tasks/`):**
  - Separates `DAILY_HABIT`, `RECURRING_TASK`, `GOAL_HIGH_LEVERAGE`, and `ONE_OFF_TASK` (explicit `taskKindOverride` always wins).
  - Defaults to Egypt **Fri–Sat** weekend (`WEEKDAYS` → `MO,TU,WE,TH,SU`, `WEEKENDS` → `FR,SA`); accepts custom `weekendDays`.
  - Midnight daily-reset rollover (`evaluateDailyResets`) flips `isCompletedToday` → `false` for `DAILY_HABIT` items while preserving historical `completedEpochMs` and leaving non-habits completed.
  - Bridges directly into Wave 3 (`buildStudyProofRequest`, preserving exact title and `proofContextTag` with `listName` fallback) and carries `calendarStartIsoHint` / `calendarDurationMinutes` forward for Wave 5 (Calendar).
  - Disabling Tasks routes through `HabitatSpokeCoordinator.requestDisableTasksSpokeCheck()` (`DISABLE_SPOKE` friction gate).
- **Persistence & Verification:**
  - Isolated **`habitat_tasks`** DataStore (`DataStoreTasksPreferencesStore`) keeps `HabitatDatabase` frozen at **`version = 6`** (`6.json` untouched).
  - Test baseline: **`167/167`** unit tests passing.

---

## Appendix H — Wave 5 Finalized Calendar Opt-In Read+Write, Exam Detector & Auto-Pass Contract

- **Verified Provider Surface (`integration/calendar/CalendarContractConstants.kt`, `AndroidCalendarGateway.kt`):**
  - Uses `CalendarContract.Instances` (`[now - 7d, now + 60d]`) for reads so **recurring lectures/exams expand accurately**, `CalendarContract.Calendars` for visibility/writable discovery (`CALENDAR_ACCESS_LEVEL >= 500`), and `CalendarContract.Events` strictly for opt-in writes.
  - Lazy `Uri` initialization keeps constants pure-JVM testable; defensive `getColumnIndex >= 0` guards all cursor reads.
  - Dormant `integration/calendar/CalendarPort.kt` deleted; `fetchTodayAgenda()` preserved for existing callers (`Slice3SpokesTest`).
- **Privacy, Zero Gmail OAuth & Opt-In Write Safety:**
  - Manifest adds **`android.permission.WRITE_CALENDAR`** only (`14 -> 15`). Zero Gmail OAuth, zero `GET_ACCOUNTS`, zero `QUERY_ALL_PACKAGES`, zero network calls.
  - **`writeEnabled` in `habitat_calendar` DataStore defaults strictly to `false`**: even if Android grants `WRITE_CALENDAR`, writes return `SkippedWriteDisabled` and fall back into `localScheduledBlocks`.
  - Write dedup checks `[habitat:task=<taskKey>]` tags and matching normalized title + start ±5m before inserting.
- **Pure-Kotlin Domain & File Parser (`core/domain/calendar/`):**
  - `CalendarDomainEngine`: cross-calendar dedup (±5m / `sourceUid` / `habitatTaskKey`), editable exam/auto-pass/negation keywords, exam-week detection (`[today, today+7d]`, module codes like `NEU205`/`PAT210`) mapped to Wave 3's `KnownExamModule`, and `planEventFromTask` consuming Wave 4 hints (clamped `15..240m`, default `45m`).
  - **`-1h / +1h` Movie / Booking Auto-Pass:** Expands `[eventStart - 60m, eventEnd + 60m]` with strict safety filters — skips `isAllDay`, `isCancelledOrDeclined`, negated titles (`cancelled`/`refunded`/`watch later`), and overly long events (`> 6h` movie/booking, `> 16h` transit).
  - `ExamScheduleFileParser`: pure-JVM `.ics` (RFC-5545 folded lines, UTC `Z`, `VALUE=DATE`, skips `STATUS:CANCELLED`), `.csv` (quoted commas), and `.json` array parser, capped at `100` entries and never throwing on malformed input.
- **Coordination & Persistence:**
  - Isolated **`habitat_calendar`** DataStore keeps `HabitatDatabase` frozen at **`version = 6`** (`6.json` untouched).
  - Thin `CalendarSyncCoordinator` dedups `ExamWindowChanged` & `MovieWindowDetected` emissions (bounded `100`-key rolling set) and isolates Dev Lab simulations so `HabitatSpokeCoordinator` & `HabitatDevLabController` stay concise.
  - Disabling Calendar routes through `HabitatSpokeCoordinator.requestDisableCalendarSpokeCheck()` (`DISABLE_SPOKE`).
  - Test baseline: **`180/180`** unit tests passing.

---

## Appendix I — Wave 6 Finalized Strictly Read-Only AnkiDroid Contract

- **Verified Read-Only Contract (`integration/anki/AnkiContractConstants.kt`, `AndroidAnkiGateway.kt`):**
  - Aligned verbatim with vendored `com.ichi2.anki.HabitatFlashCardsContract` (`FlashCardsContractSubset.kt`).
  - Uses lazy `Uri` initialization for pure-JVM testability:
    - `DECKS_ALL_URI` = `content://com.ichi2.anki.flashcards/decks` (`deck_id`, `deck_name`, `deck_count` JSONArray `[learn, review, new]`).
    - `CARDS_URI` = `content://com.ichi2.anki.flashcards/cards` (`deck_id`, `reps`).
  - AnkiDroid exposes only one permission string: `com.ichi2.anki.permission.READ_WRITE_DATABASE` (**zero new manifest permissions**; total stays **`15`**).
  - **Strictly Read-Only Guardrail:** Only `contentResolver.query(...)` is called anywhere in `integration/anki/`; zero `insert`, `update`, `delete`, or `bulkInsert` calls exist. Dormant `integration/anki/AnkiPort.kt` deleted.
- **Zero-Fabrication `reviewedToday` Baseline Delta:**
  - Because `FlashCardsContract` provides cumulative lifetime `Card.REPS` and no `revlog` / `reviewed_today` column, `AndroidAnkiGateway.readDeckRows()` derives `reviewedToday` strictly from increases over the day's first persisted `Card.REPS` baseline stored in `habitat_anki` DataStore (`dailyBaselineDateIso` + `dailyBaselineRepsByDeckId`).
- **Nested `::` Deck Tree & Tracking Defaults (`core/domain/anki/AnkiDeckTreeBuilder.kt`):**
  - Arbitrary `::` nesting with canonical path normalization and implicit parent nodes (`deckId = null`).
  - **All decks unchecked by default** (`AnkiTrackingConfig`). Group tracking uses boundary-safe `prefix::` matching (`isPathInGroup`), exact non-double-counted rollups, and top-most root target summation.
  - Exam-module matching uses token boundaries `(?<![A-Z0-9])CODE(?![A-Z0-9])` against Calendar's `lastExamModuleCodes`, exposing `reviewShieldReady` for Wave 11 synergy glue.
- **Two-Stage Payout & Crash-Safe Idempotency (`core/domain/anki/AnkiStagePayoutEngine.kt`, `AnkiSyncCoordinator.kt`):**
  - Target presets: `25` / `50` (default) / `100` / `150`.
  - Stage 1 (`+15m`, `anki:<date>:s1`) and Stage 2 (`+10m`, `anki:<date>:s2`), daily cap `25m`.
  - Anti-cheat zero-review guard blocks payout when `reviewedToday == 0`. Small-backlog fairness handles `totalWorkload in 1 until configuredTarget`.
  - Double-checked idempotency checks BOTH `habitat_anki` DataStore stage markers AND `timeBankRepository.observeEntries()` `referenceId` so repeat syncs or crashes never double-credit or re-emit `AnkiStageCleared`.
- **Persistence & Test Baseline:**
  - Isolated **`habitat_anki`** DataStore keeps `HabitatDatabase` frozen at **`version = 6`** (`6.json` untouched).
  - Thin `AnkiSyncCoordinator` isolates bus dedup, payouts, and Dev Lab simulations from `HabitatSpokeCoordinator` (`550`) and `HabitatDevLabController` (`598`).
  - Test baseline: **`190/190`** unit tests passing.

---

## Appendix J — Wave 7 Finalized Strictly Read-Only Health Connect Contract

- **SDK & Availability Fix (`integration/ExternalAppLauncher.kt`, `core/domain/health/HealthAvailabilityResolver.kt`):**
  - Uses installed **`androidx.health.connect:connect-client:1.1.0`** (`gradle/libs.versions.toml`, unchanged).
  - Replaced hardcoded `com.google.android.apps.healthdata` `isInstalled()` / launch checks with `HealthConnectClient.getSdkStatus(context)` mapped via `HealthAvailabilityResolver`:
    - Android 14+ (`sdkInt >= 34`) `AVAILABLE` / `UPDATE_REQUIRED` → `OPEN_HEALTH_CONNECT_SETTINGS` (never false "App Missing").
    - Android < 14 (`sdkInt < 34`) `UPDATE_REQUIRED` → `OPEN_PLAY_STORE_UPDATE` (only place `LEGACY_PLAY_STORE_PACKAGE` is used).
    - `UNAVAILABLE` → `SHOW_UNAVAILABLE`.
- **Strictly Read-Only Aggregate Strategy & Permissions (`AndroidManifest.xml`, `AndroidHealthConnectGateway.kt`):**
  - Added **`android.permission.health.READ_ACTIVE_CALORIES_BURNED`** only (**`15 -> 16`** total `<uses-permission>`). Existing `HealthConnectRationaleActivity` (`ACTION_SHOW_PERMISSIONS_RATIONALE`) and `ViewPermissionUsageActivity` alias (`VIEW_PERMISSION_USAGE`) kept intact.
  - Zero `WRITE_*` Health permissions, zero `READ_HEALTH_DATA_IN_BACKGROUND`, zero `READ_HEALTH_DATA_HISTORY`, zero `QUERY_ALL_PACKAGES`, and **zero** `insertRecords()`/`updateRecords()`/`deleteRecords()` calls anywhere in `integration/healthconnect/`. Dormant `HealthConnectPort.kt` deleted.
  - Uses `HealthConnectClient.aggregate(...)` for `StepsRecord.COUNT_TOTAL`, `ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL`, `TotalCaloriesBurnedRecord.ENERGY_TOTAL`, `SleepSessionRecord.SLEEP_DURATION_TOTAL`, and `HeartRateRecord.BPM_AVG` to prevent Watch + phone double-counting.
  - Uses `readRecords(...)` for `NutritionRecord` (recording `metadata.dataOrigin.packageName` for Cronometer detection) and `ExerciseSessionRecord`, tolerating partial permissions cleanly (`PARTIAL_PERMISSIONS` vs `ALL_GRANTED`).
- **Recovery Score, Cronometer Targets & Wave 8 Bridge (`core/domain/health/`):**
  - `HealthTargetsConfig` user-editable defaults (not medical prescriptions): `8,000` steps, `420m` sleep, `2,600` kcal (`0` disables), `140g` protein (`0` disables), `cronometerRequireBothCaloriesAndProtein = true`, `calorieToleranceRatio = 0.90`.
  - `HealthRecoveryEngine.evaluateProgress()` re-normalizes weighted `recoveryScore` (`0..100`: sleep `35`, nutrition `30`, steps `25`, workout/active `10`) across available active signals only; returns `NO_DATA` on zero-signal/ungranted days.
  - Emits `HealthSnapshotSynced` (SHA-256 diff-key deduped) and `CronometerTargetReached` strictly once per local day; **zero automatic Time Bank inflation in Wave 7** (reserved for Waves 10A/11).
  - **Wave 8 `openGym` Bridge:** `HealthExerciseSession` records (rolling 14-day store via `HealthConnectSyncCoordinator.getRecentExerciseSessions()`) plus `HealthRecoveryEngine.deduplicateExerciseSessions()` (`±5m` overlap merge preserving richest title/calories and `mergedSourcePackages`).
- **Persistence & Test Baseline:**
  - Isolated **`habitat_health`** DataStore keeps `HabitatDatabase` frozen at **`version = 6`** (`6.json` untouched), storing targets, rolling 90-day history, 14-day exercises, and dedup markers.
  - Thin `HealthConnectSyncCoordinator` isolates bus dedup and Dev Lab hooks from `HabitatSpokeCoordinator` (`561`) and `HabitatDevLabController` (`625`).
  - Test baseline: **`201/201`** unit tests passing.

---

## Appendix K — Wave 8 Finalized Zero-Permission openGym Contract

- **Verified Export Formats & Reference (`docs/reference/opengym/docs/MOBILE.md`, `INTEGRATIONS.md`):**
  - Auto-backup JSON (`Documents/openGym/opengym-backup-YYYY-MM-DD.json` or custom SAF folder) supporting wrapper containers (`workouts`, `history`, `data.workouts`, `state.workouts`, `workout`), top-level arrays `[...]`, and single workout objects with `kg`/`lb` conversion.
  - Spreadsheet CSV export (quoted-comma safe, grouped by `(localDateIso, title)`, skips malformed numeric rows into `skippedMalformedRows`).
  - Binary/SQLite `.db` magic bytes and payloads `> 5 MB` return `UNSUPPORTED` safely without crashing; capped at `500` sessions per import.
- **Distribution Parity (`integration/fitness/FitnessContractConstants.kt`, `ExternalAppLauncher.kt`):**
  - Upstream docs record bundle ID `ch.opengym.app` (GitHub APK `https://github.com/DuarteSantos8/openGym/releases/latest`, web `https://opengym.ch`, and Play Store build sharing the same signing key).
  - Discovery checks `listOf("ch.opengym.app", "com.opengym", "io.opengym")` via `resolveInstalledOpenGymPackage()` with zero `QUERY_ALL_PACKAGES`.
  - Dormant `integration/fitness/FitnessPort.kt` deleted.
- **Epley e1RM, PR Baseline & Cross-Source Merge (`core/domain/fitness/FitnessDomainEngine.kt`):**
  - Warmup sets are excluded from working set counts, total volume (`kg`), and PR detection.
  - Epley e1RM formula: `weightKg` when `reps == 1`, `0.0` when `weightKg <= 0 || reps <= 0`, else `weightKg * (1.0 + min(reps, 30) / 30.0)`.
  - **PR baseline rule:** First logged working set for an unseen exercise silently seeds `ExerciseBestRecord` (no false PR spam on historical imports); strict improvements over a positive baseline emit `PersonalRecordHit` (`MAX_WEIGHT_KG`, `ESTIMATED_1RM_KG`, `MAX_SINGLE_SET_VOLUME_KG`).
  - **Wave 7 Health Connect Merge:** Maps `OpenGymWorkoutSession` → `HealthExerciseSession`, delegates overlap detection (`±5m`) directly to `HealthRecoveryEngine.deduplicateExerciseSessions()`, and re-attaches rich `openGym` sets/volume/title while keeping all `mergedSourcePackages`.
- **Persistence, Permissions & Test Baseline:**
  - **ZERO new manifest permissions** (`OPEN_DOCUMENT` / `OPEN_DOCUMENT_TREE` SAF only; total stays **`16`**; zero `READ_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` / `QUERY_ALL_PACKAGES`).
  - Isolated **`habitat_fitness`** DataStore persists SAF URI, channel/package, bounded `100`-hash SHA-256 ring, `365`-workout history, PR bests, and bounded `300`-key emitted PR ring; Room stays frozen at **`version = 6`** (`6.json` untouched).
  - Thin `FitnessSyncCoordinator` preserves Wave 1A active-boss targeting compatibility via `WorkoutBossDamageSummary` + `HabitatSpokeCoordinator.importOpenGymFromUri()` with zero automatic Time Bank inflation.
  - Test baseline: **`211/211`** unit tests passing.

---

## Appendix L — Wave 9 Finalized On-Device Egypt Finance Alerts Contract

- **Manifest & Opt-In Privacy Contract (`AndroidManifest.xml`, `integration/financealerts/`):**
  - `FinanceAlertNotificationListenerService` updated from `android:exported="false"` → **`android:exported="true"`** while strictly preserving **`android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"`** for Android 12+ OS-only binding.
  - **ZERO new `<uses-permission>` entries** (total remains **`16`**; existing `READ_SMS` remains optional and **zero `RECEIVE_SMS`**, **zero `QUERY_ALL_PACKAGES`**).
  - Notification-listener-first: `FinanceBudgetConfig.smsScanEnabled` strictly defaults to **`false`**; `AndroidFinanceSmsScanner` only queries `Telephony.Sms.Inbox` when opted in **and** `READ_SMS` is granted.
  - **Zero raw text retention or logging:** Notification extras and SMS cursor strings are parsed strictly in memory and discarded immediately; zero IBANs, phone numbers, card tails, OTP codes, or raw bodies enter DataStore, Room, backups, `HabitatEventBus`, or Logcat.
  - **Zero network / cloud calls** in `integration/financealerts/`.
  - Deleted dormant `integration/financealerts/FinanceAlertsPort.kt` (**7/7** `*Port.kt` interfaces now removed across `integration/*`).
- **Pure-Kotlin EN/AR Minor-Unit Parser (`core/domain/finance/FinanceAlertParser.kt`):**
  - Strips BiDi/Unicode isolate controls (`\u200E`, `\u200F`, `\u202A`–`\u202E`, `\u2066`–`\u2069`, `\uFEFF`) and normalizes Arabic-Indic digits (`٠-٩`, `۰-۹`, `٫`, `٬`).
  - Hard-skips OTP / verification / `كود` / `رمز` / `تحقق` / 3DS, declined/failed, insufficient-balance, and promotional noise **before** amount extraction; skips balance-only notices only when no transaction verb is present (so purchase alerts with trailing available balance still parse).
  - Parses `EGP`, `USD`, `SAR`, `EUR`, and `AED` strictly into `Long` minor units via `BigDecimal` (zero `Double`/`Float` money math; `1 EGP = 100L`; max sanity cap `100_000_000_00L`).
  - Sanitizes `sanitizedMerchantLabel` (strips `PAYMOB-`, IBANs, card tails, ref numbers, phones, 4+ digit runs; max 48 chars) and builds opaque `SHA-256` `fingerprintSha256` over 5-minute bucket + currency + exact `amountMinor` + direction + normalized merchant token.
- **Cross-Source Dedup, Budget Engine & Cinema Cross-Check (`FinanceBudgetAndDedupEngine.kt`):**
  - Merges overlapping Notification + SMS alerts matching exact `amountMinor`, `currencyCode`, and `direction` within **`±5m`** (`mergedSources = {NOTIFICATION, SMS}`), keeping distinct transactions >5m apart separate.
  - Isolates non-primary currencies in `foreignCurrencySpendMinor`, excludes `TRANSFER_INTERNAL` from spend/income, subtracts `REFUND_REVERSAL` from gross spend (`netSpend >= 0L`), and computes `dividendEligible` strictly when a cap `> 0L` is configured and net spend stays `<= cap` (hook for Wave 11 Synergy #3).
  - Links `EXPENSE` transactions within `±2h` of Wave 5 `AutoPassWindow`s (`linkedAutoPassWindowKey`, upgrading `UNCATEGORIZED` → `CINEMA_ENTERTAINMENT`).
- **Persistence & Test Baseline:**
  - Isolated **`habitat_finance`** DataStore keeps `HabitatDatabase` frozen at **`version = 6`** (`6.json` untouched), storing config, bounded `500`-tx sanitized ledger, bounded `500`-key fingerprint ring, and cursors while preserving Wave 1A `FinanceSmsScanResult` and Room ledger compatibility.
  - Thin `FinanceAlertsSyncCoordinator` isolates ingestion, dedup, `AutoPassWindow` linking, and Dev Lab simulations from `HabitatSpokeCoordinator` (`601`) and `HabitatDevLabController` (`675`).
  - Test baseline: **`222/222`** unit tests passing (Phase 2 Integrations **Waves 2–9** complete).

---

## Appendix M — Wave 10A Finalized Shared RPG Core & Economy Contract

- **Engine-First & Untouched UI Boundary:** Zero edits to `feature/rpg/*` Compose screens (`JourneyScreen.kt`, `DungeonMapCanvas.kt`, `SkillTreeScreen.kt`), zero new UI chrome/animations/themes, and zero edits to any Phase 2 spoke or protected files.
- **Opt-In Gate & Fair-Play Guarantees (`HabitatModuleId.RPG_ENGINE`):**
  - Defaults to **`false`** (Wave 1C). While disabled, `RpgCoreCoordinator` strictly no-ops on incoming `HabitatEvent`s and Gold exchanges (zero silent XP/Gold accumulation, zero Time Bank side effects, zero emitted RPG events).
  - Virtual-only earned stats (XP, Gold, HP, Mana): zero IAP, zero ads, zero real-money conversions, zero automatic Time Bank inflation.
  - **ZERO new manifest permissions** (stays at **`16`**); zero Firebase, telemetry, or analytics.
- **Pure-Kotlin Domain (`core/domain/rpg/RpgCoreModels.kt`, `RpgCoreEngine.kt`):**
  - Strictly monotonic quadratic leveling curve: `xpForNextLevel(level) = 100 + (level - 1) * 50 + (level - 1)^2 * 10` (`1→2: 100`, `2→3: 160`, `3→4: 240`, `4→5: 340`).
  - Scaling max pools: `maxHpForLevel(level) = 100 + (level - 1) * 10`, `maxManaForLevel(level) = 50 + (level - 1) * 5`. Level-ups expand and heal by the exact gained pool delta before applying any HP/Mana delta on the same entry.
  - `RpgRewardConfig` defaults: Task `20 XP / 10 G`, Daily Habit `15 XP / 8 G`, High-Leverage Goal `35 XP / 18 G`, Focus `15 XP / 8 G`, Study Proof PASS `30 XP / 15 G`, Anki S1 `35 XP / 15 G`, Anki S2 `25 XP / 12 G`, Workout Sync `40 XP / 20 G`, Gym PR `25 XP / 15 G`, Cronometer Target `20 XP / 10 G`, Finance Dividend `30 XP / 15 G`, Friction HP penalty `10 HP`, Emergency Override HP penalty `15 HP`, `goldExchangeCost = 30`, `goldExchangeRewardMinutes = 10`, `allowNegativeGold = false`, multipliers `xpMultiplier = goldMultiplier = penaltyMultiplier = 1.0`.
  - Append-only fold (`computeSnapshot` / `computeFoldState`) with `RpgSnapshotAnchor` compaction (`compactEntriesIfNeeded`, `maxEntries = 1_000`) preserving exact totals, lifetime Gold earned/spent invariant (`lifetimeGoldEarned - lifetimeGoldSpent == goldBalance` when `!allowNegativeGold`), today counters, and streak continuity across anchor gaps.
- **Isolated Persistence & Process-Scoped Coordinator (`core/data/rpg/`):**
  - **`habitat_rpg`** DataStore (`DataStoreRpgPreferencesStore`, pure-Kotlin `kotlinx.serialization.json`, bounded `1_000`-entry ledger + FIFO `1_000`-key `seenReferenceIds` ring) keeps `HabitatDatabase` frozen at **`version = 6`** (`6.json` untouched).
  - `resetRpgProgress()` wipes ONLY RPG ledger & seen keys inside `habitat_rpg` (never touches Time Bank or any spoke).
  - `RpgCoreCoordinator` subscribes directly to `HabitatEventBus` (zero extra `HabitatSpokeCoordinator` plumbing): handles `TaskCompleted` (`task:<id>`), `StudyProofEvaluated` (only `approved == true`, using `RpgRewardConfig` rather than placeholder `payoutMinutes`), `AnkiStageCleared` (`anki:<date>:s1|s2`), `WorkoutSynced` (`workout:<sessionId>`), `GymPrLogged` (`gym_pr:<sessionId>`), `CronometerTargetReached` (`cronometer:<date>:<targetKey>`), `FrictionGateBypassed`, and `EmergencyOverrideUsed` (using `FrictionConsequencePolicy.rpgGoldPenaltySuggested`, default `25`).
  - Emits minimal additive `HabitatEvent.RpgStatsChanged` and `HabitatEvent.RpgLeveledUp` (loop-free; never re-emits source events).
- **Atomic Gold → Bum Time Exchange:**
  - Serialized by `Mutex`, validates `RPG_ENGINE` enabled + `requestId` idempotency (`rpg:gold_exchange:<requestId>`) + `TimeBankEngine.exchangeGoldForBumMinutes` (`30 Gold -> +10m`), credits `TimeBankRepository.earn(GOLD_EXCHANGE_EARN, GOLD_EXCHANGE, ...)` FIRST, and commits the `-30 Gold` debit ONLY after Time Bank credits non-zero value (supports debt paydown / piggy routing safely; never debits Gold on rejection).
- **Backup Compatibility, Dev Lab & Test Baseline:**
  - Added optional defaulted `rpgCoreState: RpgCoreBackupDto? = null` to `HabitatBackupDto` (`schemaVersion = 1` preserved, poison-key guard intact, `isSyntheticDev` stripped on export).
  - Added 3 thin 1-line Dev Lab delegations in `HabitatDevLabController` (`706` lines): `simulateRpgXpBurst`, `simulateRpgGoldExchange`, `simulateRpgFrictionPenalty` (isolated strictly in memory) + synthetic RPG cleanup in `resetSyntheticDevData()`.
  - Wave 10B+ hooks ready: `awardCustom(...)` (`BOSS_DEFEAT_REWARD`, `CHEST_REWARD`, `FINANCE_DIVIDEND_REWARD`), `isDowned`, and `xpMultiplier`/`goldMultiplier`/`penaltyMultiplier`.
  - Test baseline: **`234/234`** unit tests passing (`+12` new Wave 10A tests).

## Appendix N — Wave 10B Finalized 52-Boss, Acts, Mega-Boss & Story Pack Contract

- **Engine-First & Untouched UI/Core Boundaries:** Zero edits to `feature/rpg/*` Compose screens, `RpgCoreCoordinator.kt` (`592` lines), `HabitatSpokeCoordinator.kt` (`601` lines), any Phase 2 spoke, or protected files (`MainActivity.kt`, `RoomHabitatRepository.kt`, `HabitatNavigationHost.kt`, `TimeBankEngine.kt`, `FrictionGateEngine.kt`). `HabitatDatabase` remains frozen at **`version = 6`** (`6.json` untouched).
- **Opt-In Gate & Fair-Play Guarantees (`HabitatModuleId.RPG_ENGINE`):**
  - Strictly gated by `HabitatModuleId.RPG_ENGINE` (`false` by default). While disabled, `RpgBossCoordinator` no-ops on incoming `HabitatEvent`s, Mega-Boss promotion, and missed-habit retaliation (zero silent boss damage, zero Time Bank bounty credits, zero retaliation HP loss).
  - **ZERO new manifest permissions** (stays at **`16`**); zero Firebase, telemetry, ads, or Play Billing; zero copyrighted boss names.
- **Original 52-Boss Roster & Acts (`DefaultBossCatalog.kt`):**
  - *"Chronicles of Quiet Iron"*: **52 unique bosses** organized across **4 Acts × 13 weeks** (`default_act{1..4}_w{01..52}`): *Foundations of Focus*, *Trials of Endurance*, *Crucible of Mastery*, and *Citadel of Discipline*.
  - Weeks `13`, `26`, `39`, and `52` are `ACT_FINALE_BOSS` encounters with a **`45m`** Time Bank bounty matching Wave 1B `TimeBankConfig.bossDefeatRewardMinutes` verbatim. Weekly bosses grant **`20–35m`** Time Bank bounties escalating per Act.
  - Sequential advancement through `weekIndex` order; completing all bosses flips `allBossesCompleted = true` and unlocks `startNextPrestigeCycle()` (`+15%` HP scaling per cycle, capped at `10` scaling cycles, `:c<cycle>` bounty ref suffix for `cycle > 0`).
- **Idempotent Dual Bounties & Mega-Boss Promotion (`BossEngine.kt`, `RpgBossCoordinator.kt`):**
  - Damage is strictly idempotent by `referenceId` (`seenDamageRefs` bounded FIFO `500`), floors HP at `0`, and flips `defeatedNow = true` strictly once.
  - Defeating a boss credits **`RpgLedgerEntryType.BOSS_DEFEAT_REWARD`** (`ref = "boss:<bossId>"` / `":c<cycle>"`) via `RpgCoreCoordinator.awardCustom(...)` AND **`TimeBankEntryType.BOSS_DEFEAT_EARN`** (`TimeBankCategory.BOSS`, `ref = "boss_timebank:<bossId>"` / `":c<cycle>"`) via `TimeBankRepository.earn(...)` **strictly once** per boss ID / cycle.
  - `ExamWindowChanged(active = true, label)` promotes the active boss to `BossTier.MEGA_BOSS` (`1.5×` max HP and rewards, proportional HP % preserved, Time Bank bounty hard-capped at **`90m`**) strictly once without stacking.
- **Missed-Habit Retaliation & Friction-Gated Boss Deletion:**
  - `evaluateMissedHabitRetaliation(...)` runs strictly once per local day (`lastRetaliationDateIso`), dealing **`5 HP` per miss** capped at **`25 HP/day`** via `RpgCoreCoordinator.awardCustom(HP_DAMAGE, ...)` with **zero Time Bank penalty**.
  - Zero silent skip/delete exists: deleting/skipping the active boss routes exclusively through Wave 1B **`FrictionRuleId.DELETE_BOSS`** (`FrictionSeverity.SEVERE`, non-blank `typedQuoteUsed` verifier required).
- **Validated JSON Story Pack Importer (`BossStoryPackParser.kt`):**
  - Pure-JVM `kotlinx.serialization.json` (zero `android.*`, zero `org.json`, zero code execution).
  - Hard rejects empty/malformed JSON, payloads `> 512 KB`, `< 1` or `> 52` bosses, duplicate `bossId`s, out-of-range `weekIndex` (`1..52`) / `actIndex` (`1..4`), and URLs/HTML-script/JS-URI payloads.
  - Strips BiDi/control chars and angle brackets, caps string lengths, and clamps stats with explicit warnings (`baseMaxHp 50..50_000`, `baseXpReward 10..2_000`, `baseGoldReward 5..1_000`, `baseTimeBankRewardMinutes 0..90`).
- **Isolated Persistence, Backup, Dev Lab & Test Baseline:**
  - **`habitat_rpg_boss`** DataStore (`DataStoreBossPreferencesStore`, bounded `100`-entry `recentDamageLog` + `500`-key `seenDamageRefs` ring) + additive optional `rpgBossState: RpgBossBackupDto? = null` (`schemaVersion = 1` preserved, zero poison keys, synthetic state excluded).
  - Thin 1-line Dev Lab delegations in `HabitatDevLabController` (`745` lines): `simulateBossDamage`, `simulateMegaBossPromotion`, `simulateStoryPackImport`, `simulateMissedHabitRetaliation` + synthetic cleanup in `resetSyntheticDevData()`.
  - Test baseline: **`248/248`** unit tests passing (`+14` new Wave 10B tests).

## Appendix O — Wave 10C Finalized Procedural Dungeon Graph, Fog-of-War & Movement Contract

- **Package & Untouched Boundaries:** Pure-Kotlin dungeon models/generator/movement reside under **`core/domain/rpg/dungeon/`** (avoiding collision with legacy Slice 5C `DungeonMapModels.kt`). Zero edits to `feature/rpg/*` Compose screens, `RpgCoreCoordinator.kt` (`592`), `RpgBossCoordinator.kt` (`711`), `HabitatSpokeCoordinator.kt` (`601`), any Phase 2 spoke, or protected files (`MainActivity.kt`, `RoomHabitatRepository.kt`, `HabitatNavigationHost.kt`, `TimeBankEngine.kt`, `FrictionGateEngine.kt`). `HabitatDatabase` remains frozen at **`version = 6`** (`6.json` untouched).
- **8 Node Types & Fog-of-War States (`DungeonModels.kt`):**
  - `DungeonNodeType`: `START`, `COMBAT`, `CRITTER`, `TREASURE_CHEST`, `SHRINE_REST`, `SHOP`, `TRAP_HAZARD`, `ACT_BOSS_GATE`.
  - `DungeonFogState`: `HIDDEN`, `REVEALED`, `CURRENT`, `CLEARED`, `SKIPPED` (with `revealFullMapForScout` hook ready for Wave 10E Skill Tree).
- **Deterministic Layered Forward-DAG Invariants (`DungeonGraphGenerator.kt`):**
  - Uses explicit seeded `kotlin.random.Random(seed)` with `deriveFloorSeed(actIndex, prestigeCycle, salt)` (zero `Math.random`, zero unseeded `Random`, zero `android.*`, zero `org.json`).
  - Default `floorTiers = 7` (configurable `5..12`), `2..4` nodes per branch tier, normalized `[0.0, 1.0]` coordinates ready for Wave 12C `DungeonMapCanvas`.
  - Crossing-free monotone bipartite cover + planar diagonal branches (`out-degree <= 2`), guaranteeing strict tier monotonicity (acyclic DAG), 100% forward & reverse reachability, zero orphans/dead ends, safe tier-1 opener (`COMBAT`/`CRITTER`), pre-boss `SHRINE_REST`/`SHOP`, max 1 `TREASURE_CHEST` per tier, zero consecutive `TRAP_HAZARD` edges, and guaranteed floor diversity (`TREASURE_CHEST`, `SHRINE_REST`, `SHOP`, `CRITTER`). Verified across **50 seeds** in `DungeonGraphGeneratorTest`.
- **Earned-Action Move Points & Opt-In Gate (`DungeonMovementEngine.kt`, `RpgDungeonCoordinator.kt`):**
  - Strictly gated by `HabitatModuleId.RPG_ENGINE` (`false` by default). Zero Time Bank side effects and zero pay-to-win.
  - `starterMovePointsPerAct = 2`, `maxStoredMovePoints = 12`, `moveCostPerStep = 1`.
  - Idempotent stamina grants (`dungeon_mp:*`): `TaskCompleted +1`, `StudyProofEvaluated(approved=true) +2` (failed `0`), `AnkiStageCleared S1 +2 / S2 +1`, `WorkoutSynced +2`, `GymPrLogged +1`, `CronometerTargetReached +1`.
  - Mid-Act `BossDefeated` preserves exact floor & player position; a fresh floor generates only when `(currentActIndex, prestigeCycle)` advances.
- **Room Hooks & `PendingNodeTrigger` Handoff (Waves 10D / 10F):**
  - Stepping onto `COMBAT`, `CRITTER`, `TREASURE_CHEST`, `SHOP`, `TRAP_HAZARD`, or `ACT_BOSS_GATE` records `PendingNodeTrigger(nodeId, nodeType, rewardSeed, actIndex, prestigeCycle, triggeredAtEpochMs, resolved)` and emits additive `HabitatEvent.DungeonMoved` + `DungeonNodeTriggered`.
  - Blocking encounter gate prevents walking past unresolved `COMBAT`/`CRITTER`/`ACT_BOSS_GATE` nodes until `resolvePendingRoomHook()` (or Wave 10D combat resolution) runs.
  - Lightweight Wave 10C handlers: `resolveShrineRest()` (`+25%` `maxHp` via `HP_HEAL`, ref `"shrine:<graphId>:<nodeId>"`) and `resolveTrapHazard()` (non-lethal `-10%` `maxHp` sting leaving `>= 1 HP`, ref `"trap:<graphId>:<nodeId>"`).
- **Isolated Persistence, Backup, Dev Lab & Test Baseline:**
  - **`habitat_rpg_dungeon`** DataStore (`DataStoreDungeonPreferencesStore`, bounded `50`-move history, `500`-key seen stamina ring, `100`-key completed floor keys) + additive optional `rpgDungeonState: RpgDungeonBackupDto? = null` (`schemaVersion = 1` preserved, zero poison keys).
  - Thin 1-line Dev Lab delegations in `HabitatDevLabController` (`778` lines): `simulateDungeonGenerate`, `simulateDungeonGrantMovePoints`, `simulateDungeonStep`, `simulateDungeonResolvePendingRoom` + synthetic cleanup in `resetSyntheticDevData()`.
  - Manifest `<uses-permission>` count remains **`16`** (0 added); test baseline: **`260/260`** unit tests passing (`+12` new Wave 10C tests).

## Appendix P — Wave 10D Finalized Dungeon Combat, Critters, Shard Hints & 48h Permadeath Contract

- **Package & Untouched Boundaries:** Pure-Kotlin combat, critter, and permadeath modules reside under **`core/domain/rpg/combat/`** (`CombatModels.kt`, `EnemyAndCritterCatalog.kt`, `CombatEngine.kt`, `PermadeathEngine.kt`), avoiding collision with legacy Slice 5C types in `core/domain/rpg/`. Zero edits to `feature/rpg/*` Compose screens, `RpgCoreCoordinator.kt` (`592`), `RpgBossCoordinator.kt` (`711`), `RpgDungeonCoordinator.kt` (`598`), `HabitatSpokeCoordinator.kt` (`601`), any Phase 2 spoke, or protected files (`MainActivity.kt` `311`, `RoomHabitatRepository.kt` `730`, `HabitatNavigationHost.kt` `1092`, `TimeBankEngine.kt` `635`, `FrictionGateEngine.kt` `313`). `HabitatDatabase` remains frozen at **`version = 6`** (`6.json` untouched).
- **Enemy Roster & Deterministic Turn Actions (`EnemyAndCritterCatalog.kt`, `CombatEngine.kt`):**
  - `EnemyKind`: `STANDARD_MONSTER` (`12` Act 1–4 templates), `ELITE_MONSTER` (`4`), `CRITTER` (`4`), `ACT_BOSS_GUARDIAN` (`4`), with `+15%` prestige cycle scaling capped at `10` cycles.
  - `CombatAction`: `ATTACK`, `SKILL_POWER_STRIKE` (`10` Mana, `1.9×`), `SKILL_GUARD_PULSE` (`8` Mana, `0.65×` + `18` shield), `SKILL_MENDING_SPARK` (`12` Mana, `25%` max HP heal), `DEFEND` (`+8` Mana, `0.45×` incoming dmg), `FLEE` (guaranteed at `<= 20%` HP or `turn >= 3`, otherwise `70%`).
  - Seeded RNG keyed by `rewardSeed + turnNumber * 7919L` (zero `android.*`, zero `Math.random`, zero unseeded `Random`, zero `org.json`, zero wall-clock calls).
  - Single-owner Time Bank guardrail: `ACT_BOSS_GUARDIAN` encounters award combat XP/Gold and resolve the gate node **only** — `RpgBossCoordinator` remains the sole owner of `TimeBankRepository.earn(BOSS_DEFEAT_EARN)`.
- **Critter Escape Countdown & Relic-Shard Hint Hook (Ready for Wave 10F):**
  - `CRITTER` encounters start with `escapeTurnsRemaining = 3`. If un-defeated after the countdown expires, status transitions to `CombatStatus.CRITTER_ESCAPED`, awarding `25%` consolation XP, `0` Gold, and `0` relic shards.
  - Victories bank `relicShardHint` into `pendingRelicShardsBanked: Int` inside `habitat_rpg_combat` strictly as a handoff counter for **Wave 10F** (no shop inventory, forging recipes, shard spending, or relic equip bonuses yet).
- **Fair 2-Day (48h) Non-Destructive Permadeath (`PermadeathEngine.kt`):**
  - Reaching `0 HP` arms `DownedRecoveryStatus.DOWNED_RECOVERY_WINDOW` with a one-time `48h` deadline (`DEFAULT_DOWNED_GRACE_WINDOW_MS = 48h`, never reset on repeated downed events).
  - Completing **`3`** idempotent real-world recovery actions (`TaskCompleted`, approved `StudyProofEvaluated`, `AnkiStageCleared`, `WorkoutSynced`, `CronometerTargetReached`) revives the hero to **`50%` maxHp** with **zero** floor reset or Gold fee.
  - If the deadline expires, `evaluatePermadeathDeadline` resets **only the dungeon floor** (`rpgDungeonCoordinator.resetDungeonProgress()`) and applies a capped Gold fee (`25%`, max **`100 Gold`**, clamped `0..goldBalance`, routed through `RpgCoreCoordinator.awardCustom` with `applyMultipliers = false`). Never deletes lifetime XP/Level, defeated bosses, study/task/health/fitness/finance history, or real Time Bank minutes.
- **Isolated Persistence, Backup, Dev Lab & Test Baseline:**
  - **`habitat_rpg_combat`** DataStore (`DataStoreCombatPreferencesStore`, bounded `50`-record history, `500`-key seen combat/recovery rings + in-memory synthetic isolation) + additive optional `rpgCombatState: RpgCombatBackupDto? = null` (`schemaVersion = 1` preserved, zero poison keys).
  - Thin 1-line Dev Lab delegations in `HabitatDevLabController` (`816` lines): `simulateCombatStart`, `simulateCombatTurn`, `simulateDownedRecoveryWindow`, `simulatePermadeathDeadlineCheck` + synthetic cleanup in `resetSyntheticDevData()`.
  - Manifest `<uses-permission>` count remains **`16`** (0 added); test baseline: **`271/271`** unit tests passing (`+11` new Wave 10D tests).

## Appendix Q — Wave 10E Finalized 5-Branch Skill Tree DAG, Anti-Compound Composer & Respec Contract

- **Package & Untouched Boundaries:** Pure-Kotlin Skill Tree models, 25-node DAG catalog, Kahn cycle validator, and modifier composer reside under **`core/domain/rpg/skills/`** (`SkillTreeModels.kt`, `DefaultSkillTreeCatalog.kt`, `SkillTreeEngine.kt`), avoiding collisions with legacy Slice 5C types in `core/domain/rpg/`. Zero edits to `feature/rpg/*` Compose screens, `RpgCoreCoordinator.kt` (`592`), `RpgBossCoordinator.kt` (`711`), `RpgDungeonCoordinator.kt` (`598`), `RpgCombatCoordinator.kt` (`581`), `HabitatSpokeCoordinator.kt` (`601`), any Phase 2 spoke, or protected files (`MainActivity.kt` `311`, `RoomHabitatRepository.kt` `730`, `HabitatNavigationHost.kt` `1092`, `TimeBankEngine.kt` `635`, `FrictionGateEngine.kt` `313`). `HabitatDatabase` remains frozen at **`version = 6`** (`6.json` untouched).
- **25-Node 5-Branch DAG Topology (`DefaultSkillTreeCatalog.kt`):**
  - 5 branches (`FOCUS_STUDY`, `ANKI_RECALL`, `FITNESS_RECOVERY`, `DISCIPLINE_FINANCE`, `DUNGEON_TACTICS`) × 5 nodes each = **`25` nodes** (`6 SP`/branch, `30 SP` total across Levels `2..31`).
  - Each branch uses a branching diamond shape: Tier 1 root (`1 SP`) → Tier 2 Left & Right forks (`1 SP` each, `ALL`) → Tier 3 bridge (`1 SP`, **`ANY`**) → Tier 4 Diamond Capstone (`2 SP`, **`ALL`** of both Tier 2 forks + Tier 3).
  - `validateSkillTreeInvariants()` checks exact branch/node counts, unique IDs, valid `[0.0, 1.0]` layout coords, positive costs, **Kahn topological acyclicity**, Tier-1 reachability, and cap sanity.
- **Skill Point Economy, Anti-Compound Composition & Hard Safety Clamps (`SkillTreeModels.kt`, `SkillTreeEngine.kt`):**
  - `1 SP` per hero level above `1` (`level 1 -> 0 SP`, `level 5 -> 4 SP`, reserved `bonusSkillPoints = 0` hook for Wave 10F/prestige).
  - **CRITICAL anti-compound rule:** `RpgSkillModifierSnapshot.applyTo*Config(base)` functions are pure and idempotent — NEVER write multiplied outputs back into another coordinator's persisted base config.
  - Hard safety clamps: `xpMultiplier <= 1.60`, `goldMultiplier <= 1.60`, `penaltyMultiplier >= 0.50` (virtual RPG penalties only — zero Friction Gate/Curbox/Time Bank bypass!), `bossDamageMultiplier <= 1.80`, `attackMultiplier <= 1.75`, `defenseMultiplier <= 1.75`, `critChance <= 0.45`, `critMultiplier <= 2.50`, `fleeSuccessChance <= 0.95`, `shrineHealPercent <= 50`, `trapDamagePercent >= 3`, `permadeathGoldFeeRatio >= 0.05`.
  - Flags exposed for Wave 10C / Wave 11: `revealFullMapForScout` (flipped by `dun_t3_pathfinder` / `dun_t4_war_cartographer`), `ankiMasteryTag`, `studyProofMasteryTag`, and `financeDividendTag`.
- **Atomic Respec, Opt-In Gate, Persistence & Backup (`habitat_rpg_skills`, `RpgSkillTreeCoordinator.kt`):**
  - Strictly gated by `HabitatModuleId.RPG_ENGINE` (`false` by default). When OFF, rejects unlocks/respecs and emits strictly neutral modifiers (`1.0x`, `revealFullMapForScout = false`).
  - `respec` costs **`50 Gold`** (debited first via `RpgCoreCoordinator.awardCustom(type = RpgLedgerEntryType.SKILL_RESPEC, baseGold = -50, applyMultipliers = false)` — clears unlocked nodes and increments `respecCount` only after Gold debit succeeds).
  - **`habitat_rpg_skills`** DataStore (`DataStoreSkillTreePreferencesStore`, in-memory synthetic isolation) + additive optional `rpgSkillTreeState: RpgSkillTreeBackupDto? = null` (`schemaVersion = 1` preserved, zero poison keys).
  - Thin 1-line Dev Lab delegations in `HabitatDevLabController` (`840` lines): `simulateSkillUnlock`, `simulateSkillRespec`, `simulateSkillModifierPreview` + synthetic cleanup in `resetSyntheticDevData()`.
  - Manifest `<uses-permission>` count remains **`16`** (0 added); test baseline: **`281/281`** unit tests passing (`+10` new Wave 10E tests).

## Appendix R — Wave 10F Finalized Shop, Relic Shards, Chests & Forging Contract

- **Package & Untouched Boundaries:** Pure-Kotlin shop economy, consumable effects, deterministic treasure chests, 9-relic catalog, forging/salvage, and combined anti-compound modifier composition reside under **`core/domain/rpg/shop/`** (`ShopAndRelicModels.kt`, `DefaultShopAndRelicCatalog.kt`, `ShopAndRelicEngine.kt`), avoiding collisions with legacy Slice 5C types in `core/domain/rpg/`. Zero edits to `feature/rpg/*` Compose screens (`4` files untouched), prior coordinators (`HabitatSpokeCoordinator.kt` `601`, `RpgCoreCoordinator.kt` `592`, `RpgBossCoordinator.kt` `711`, `RpgDungeonCoordinator.kt` `598`, `RpgCombatCoordinator.kt` `581`, `RpgSkillTreeCoordinator.kt` `343`), any Phase 2 spoke, or protected files (`MainActivity.kt` `311`, `RoomHabitatRepository.kt` `730`, `HabitatNavigationHost.kt` `1092`, `TimeBankEngine.kt` `635`, `FrictionGateEngine.kt` `313`). `HabitatDatabase` remains frozen at **`version = 6`** (`6.json` untouched).
- **Shop Catalog & Consumables (`DefaultShopAndRelicCatalog.kt`, `ShopAndRelicEngine.kt`):**
  - `6` original virtual-Gold shop items (`item_hp_potion`, `item_mana_draught`, `item_full_elixir`, `item_scout_torch`, `item_combat_tonic`, `item_shard_pouch`) — **zero** Bum Time purchases, **zero** Play Billing, **zero** real-money monetization.
  - `purchaseItem` debits Gold atomically via `RpgCoreCoordinator.awardCustom(type = RpgLedgerEntryType.SHOP_PURCHASE, baseGold = -cost, applyMultipliers = false)` **before** granting inventory/shards.
  - `computeConsumableEffect` prevents wasting potions/elixirs when HP/Mana are already full, and caps active combat tonic charges at `5`.
- **Relic Catalog, 3-Slot Equip Cap, Directed & Mystery Forging:**
  - `9` original forgeable relics: `3` `COMMON` (`4` shards: `rel_amber_vial`, `rel_steady_compass`, `rel_ironbound_signet`), `3` `RARE` (`7` shards: `rel_chalk_dust_compass`, `rel_echoing_metronome`, `rel_threshold_lantern`), `3` `EPIC` (`10` shards: `rel_sunlit_hourglass`, `rel_onyx_bookmark`, `rel_gilded_ledger`).
  - Maximum **`3` equipped relic slots** simultaneously; tiers **`1..3`** (`upgradeCostMultiplierPerTier = 1.5`); directed forge returns `AlreadyMaxTier` without wasting shards.
  - Mystery forge costs a flat **`6` shards**: auto-unlocks new relic, auto-upgrades Tier `1`/`2`, or auto-salvages maxed Tier `3` for **`50%`** of `baseShardCost`.
- **Deterministic Chests & Monotonic Combat Shard Watermark Sync:**
  - `rollChestLoot` uses seeded `Random(trigger.rewardSeed + 104_729L)` and idempotency ref `"chest:$graphId:${trigger.nodeId}"`, guarded by a bounded FIFO ring (`MAX_CLAIMED_CHEST_REFS = 500`); calls `RpgDungeonCoordinator.resolvePendingRoomHook()` after claim.
  - `RpgShopCoordinator` observes `CombatPreferencesStore.state` read-only and applies `syncCombatShardWatermark`: adds delta on increase, never double-claims, and preserves earned shards if combat counter resets lower.
- **Combined Anti-Compound Modifier Stacking & Hard Safety Ceilings:**
  - `composeCombinedModifiers(skillModifiers, relicModifiers)` combines Wave 10E skills and **equipped-only** Wave 10F relics purely without mutating any coordinator's persisted base config.
  - Hard combined ceilings: `xpMultiplier <= 1.80`, `goldMultiplier <= 1.80`, `penaltyMultiplier >= 0.45` (virtual RPG penalties only — zero Friction/Curbox/Time Bank bypass), `bossDamageMultiplier <= 2.00`, `attackMultiplier <= 1.95`, `defenseMultiplier <= 1.95`, `critChance <= 0.50`, `critMultiplier <= 2.75`, `fleeSuccessChance <= 0.95`, `shrineHealPercent <= 60`, `trapDamagePercent >= 2`, `permadeathGoldFeeRatio >= 0.05`.
  - Pure `applyToRewardConfig`, `applyToBossConfig`, `applyToDungeonConfig`, and `applyToCombatConfig` helpers + carried Wave 10E mastery tags ready for Wave 11 live synergy glue.
- **Opt-In Gate, Persistence, Events & Backup (`habitat_rpg_shop`, `RpgShopCoordinator.kt`):**
  - Strictly gated by `HabitatModuleId.RPG_ENGINE` (`false` by default). When OFF, rejects purchases/uses/forges/claims/equips and emits strictly neutral relic modifiers.
  - **`habitat_rpg_shop`** DataStore (`DataStoreShopPreferencesStore`, in-memory synthetic isolation) + optional `rpgShopState: RpgShopBackupDto? = null` (`schemaVersion = 1` preserved, zero poison keys).
  - Reuses existing `RelicShardEarned` and `RelicForged` events verbatim; adds `ShopItemPurchased` and `ChestClaimed` to `HabitatEvent.kt`, and `RpgLedgerEntryType.SHOP_PURCHASE` to `RpgCoreModels.kt`.
  - Thin delegations in `HabitatDevLabController` (`874` lines): `simulateShopBuyItem`, `simulateChestClaim`, `simulateRelicForge`, `simulateRelicEquipToggle` + `shopCleared` cleanup in `resetSyntheticDevData()`.
  - Manifest `<uses-permission>` count remains **`16`** (0 added); test baseline: **`291/291`** unit tests passing (`+10` new Wave 10F tests).

## Appendix S — Wave 10G Finalized Isolated Virtual Gambling Contract (5 Modes)

- **Package & Untouched Boundaries:** Pure-Kotlin 5-mode fair gambling engine, transparent RTP catalog, safety caps, and round models reside under **`core/domain/rpg/gambling/`** (`GamblingModels.kt`, `GamblingModeCatalog.kt`, `GamblingEngine.kt`). Zero edits to `feature/rpg/*` Compose screens (`4` files untouched), prior coordinators (`HabitatSpokeCoordinator.kt` `601`, `RpgCoreCoordinator.kt` `592`, `RpgBossCoordinator.kt` `711`, `RpgDungeonCoordinator.kt` `598`, `RpgCombatCoordinator.kt` `581`, `RpgSkillTreeCoordinator.kt` `343`, `RpgShopCoordinator.kt` `623`), any Phase 2 spoke, or protected files (`MainActivity.kt` `311`, `RoomHabitatRepository.kt` `730`, `HabitatNavigationHost.kt` `1092`, `TimeBankEngine.kt` `635`, `FrictionGateEngine.kt` `313`). `HabitatDatabase` remains frozen at **`version = 6`** (`6.json` untouched).
- **5 Fair, Deterministic Modes & Published RTP (`GamblingModeCatalog.kt`, `GamblingEngine.kt`):**
  - `COIN_FLIP`: 50/50 fair flip, `1.95x` integer-floor payout, theoretical RTP **`0.975`** (`minStake = 2`).
  - `DICE_OVER_UNDER`: fair `1..100` roll, target `5..95`, payout `floor(wager * 100 * (1 - edge) / winCount)`, theoretical RTP **`0.970`**.
  - `HIGH_LOW_CARD`: fair 52-card draw, exact tie (or impossible directional draw) = **`PUSH`** refund, payout `floor(wager * 48 * (1 - edge) / winCount)`, theoretical RTP **`0.972`**.
  - `LOOT_WHEEL`: 100-weight deterministic wheel (`22% 0x`, `24% 0.5x`, `24% 1x`, `16% 1.5x`, `10% 2x`, `4% 4x`), exact EV **`0.960`**.
  - `BLACKJACK`: single-hand classic 52-card deck persisted in `BlackjackHandState`, soft Ace `11->1`, dealer hits `< 17` and stands on all `17`s, natural `21` pays `3:2`, push refunds wager, theoretical RTP **`0.985`**.
  - Zero near-miss biasing, zero hidden rigging, zero loss-chasing nudges.
- **Opt-In Default OFF, Responsible Play Caps & Self-Exclusion:**
  - `gamblingEnabled = false` strictly default even when `RPG_ENGINE == true`.
  - Default caps: `maxSingleWagerGold = 50`, `maxDailyNetLossGold = 150`, `maxSingleWagerMinutes = 15`, `maxDailyNetLossMinutes = 30`, `maxDailyRounds = 10`, `cooldownBetweenRoundsMs = 3_000L`, `houseEdgeRatio = 0.03` (clamped `0.00..0.05`).
  - Daily net loss check blocks wagers where `(currentNetLoss + wager) > maxDailyNetLoss*` (prevents overshooting).
  - `pauseGamblingUntil(epochMs)` cannot shorten an existing active pause, and `resetGamblingStats()` preserves active self-exclusion pauses.
- **Strict Dual-Currency Isolation & Anti-Exploit Multiplier Exclusion:**
  - `RPG_ENGINE == true` -> **`RPG_GOLD` ONLY** (never touches `TimeBankRepository`); debits/credits strictly via `RpgCoreCoordinator.awardCustom(..., applyMultipliers = false)` using `RpgLedgerEntryType.GAMBLING_WAGER` and `GAMBLING_PAYOUT`.
  - `RPG_ENGINE == false` -> **`BUM_TIME_MINUTES` ONLY** (never touches `RpgCoreCoordinator`); debits/credits via existing `TimeBankRepository.appendEntry(...)` using `TimeBankEntryType.STAKE_LOCK` (`-wager`), `STAKE_WIN` (`+grossPayout`), and `STAKE_LOSS` (`0`-delta audit marker) under `TimeBankCategory.BONUS`.
  - Debit-before-settle atomicity on every round and Blackjack deal; zero coupling to `RpgShopCoordinator`, Relic Shards, Friction Gate, Curbox, or real money / Play Billing / Ads.
- **Persistence, Events, Backup & Dev Lab (`habitat_rpg_gambling`, `RpgGamblingCoordinator.kt`):**
  - **`habitat_rpg_gambling`** DataStore (`DataStoreGamblingPreferencesStore`, bounded `50`-entry history, `500`-key seen-request ring, in-memory synthetic isolation).
  - Reuses existing `HabitatEvent.GambleResolved` verbatim (zero `HabitatEvent.kt` edits needed).
  - Optional `rpgGamblingState: RpgGamblingBackupDto? = null` (`schemaVersion = 1` preserved, merges stricter `pausedUntilEpochMs` on restore).
  - Thin delegations in `HabitatDevLabController` (`906` lines): `simulateGamblingRound`, `simulateBlackjackHand`, `simulateGamblingSafetyCapCheck` + `gamblingCleared` cleanup.
  - Exposes `GamblingStatsSnapshot` ready for **Wave 10H Wrapped** analytics.
  - Manifest `<uses-permission>` count remains **`16`** (0 added); test baseline: **`304/304`** unit tests passing (`+13` new Wave 10G tests).

---

### Appendix T — Wave 10H Finalized Weekly 7-Stat & Yearly 14-Page Wrapped Contract (Final Phase 3 Wave)

- **Pure-Kotlin Domain (`core/domain/rpg/wrapped/`):**
  - `WrappedModels.kt`: `WrappedDataStatus` (`HAS_DATA`, `NO_DATA`, `MODULE_DISABLED`, `OPTED_OUT`), `WrappedWeeklyStatId` (**7 stats**: `FOCUS_MINUTES`, `TASKS_AND_PROOFS`, `ANKI_REVIEWS`, `FITNESS_AND_RECOVERY`, `BUM_TIME_DISCIPLINE`, `FINANCE_ADHERENCE`, `RPG_MOMENTUM`), `WrappedYearlyPageId` (**14 pages**: `P01_COVER_YEAR_OVERVIEW` .. `P14_YEAR_ARCHETYPE_AND_CLOSING`), `WrappedShareCardPayload`, `WeeklyWrappedReport`, `YearlyWrappedReport`, `WrappedInputBundle`, `WrappedSnapshot`.
  - `WrappedPrivacySanitizer.kt`: strips BiDi/control chars and HTML tags, redacts `Bearer`, `AIza...`, `sk-...`, emails, URLs (`http/https/content/file`), `/storage/`, `D:\`, IBANs, card groups/tails, grouped phone numbers, and 5+ digit runs while preserving normal metrics (`"420 min"`, `"1,250.50 EGP"`, `"2026"`). Exact integer-only `formatMinorUnitsCompact(Long, String)`.
  - `WrappedEngine.kt`: deterministic `buildWeeklyReport(bundle, weekEndDate)`, `buildYearlyReport(bundle, year, zoneId)`, and SHA-256 `computeContentDiffKey(weekly, yearly)`.
  - Zero `android.*`, zero wall-clock calls, zero unseeded `Random`, zero `org.json`, and zero `Double`/`Float` arithmetic in `core/domain/rpg/wrapped/`.
- **Strict Integrity, Zero Fabrication & Privacy Rules:**
  - Disabled modules report `MODULE_DISABLED` (`"Module turned off"`); empty windows report `NO_DATA` (`"No data yet"`); inactive gambling (`!gamblingEnabled && lifetimeRounds == 0`) reports `OPTED_OUT` with zero nudges.
  - Excludes `TimeBankEntryType.STAKE_LOCK`, `STAKE_WIN`, and `STAKE_LOSS` from all focus and Time Bank discipline totals.
  - Finance Wrapped pages aggregate strictly `Long` minor units + generic `FinanceCategory` enum labels ONLY (never merchant strings or raw SMS).
  - Archetypes resolve deterministically (`Quiet Scholar`, `Iron Builder`, `Steady Strategist`, `Balanced Chronicler`), falling back to **`"Fresh Chapter"`** when sparse.
- **Persistence, Coordinator, Events, Backup & Dev Lab (`habitat_rpg_wrapped`, `RpgWrappedCoordinator.kt`):**
  - `WrappedPreferencesStore.kt` & `DataStoreWrappedPreferencesStore.kt`: isolated `habitat_rpg_wrapped` DataStore (`kotlinx.serialization.json`), FIFO cap of **`12`** archived weekly reports, strictly in-memory synthetic isolation.
  - `RpgWrappedCoordinator.kt`: **strictly read-only** across all upstream repositories, stores, and prior RPG coordinators; `Mutex`-serialized; SHA-256 `lastDiffKey` deduplication skips redundant writes and event emissions even when timestamps advance.
  - `HabitatEvent.WrappedGenerated` (`periodKind`, `periodKey`, `dataCoverageCount`, `hasAnyRealData`).
  - Optional additive `rpgWrappedState: RpgWrappedBackupDto? = null` (`schemaVersion = 1` preserved, legacy v1 JSON defaults `null`).
  - Thin delegations in `HabitatDevLabController`: `simulateWeeklyWrapped(sparse)`, `simulateYearlyWrapped(year, sparse)`, and `wrappedCleared` cleanup in `resetSyntheticDevData()`.
  - Manifest `<uses-permission>` count remains **`16`** (0 added); Room frozen at **v6 (`6.json`)**; `feature/rpg/*` Compose UI untouched (`4` files); test baseline: **`317/317`** unit tests passing (`+13` new Wave 10H tests).










