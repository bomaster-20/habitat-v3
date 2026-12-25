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
| **1B** | Phase 1 — Cores | Time Bank & Customizable Anti-Bum Friction Core (rotating quotes, emojis, `"Am I choosing to be a bum?"`, consequences, Dev Lab hooks) | `[ ]` |
| **1C** | Phase 1 — Cores | Integration Intro, Selectable Celebrations (**puppy/mascot vs. M3E burst**) & `SynergyRegistry` Core | `[ ]` |
| **2** | Phase 2 — Integrations | Curbox (`FOCUS_GROUP_DETAILS` hash watch + `onChanged("FOCUS_GROUPS")`, standalone counts/state only) | `[ ]` |
| **3** | Phase 2 — Integrations | BYOK Gemini AI (`LocalSecretVault`, offline fallback, strict bounds) | `[ ]` |
| **4** | Phase 2 — Integrations | Tasks.org (Read+Write) | `[ ]` |
| **5** | Phase 2 — Integrations | Calendar (Read+Write + Movie `-1h/+1h` Auto-Pass) | `[ ]` |
| **6** | Phase 2 — Integrations | AnkiDroid (Read-only + nested tree model) | `[ ]` |
| **7** | Phase 2 — Integrations | Health Connect `1.1.0` (`getSdkStatus` fix, foreground-only reads) | `[ ]` |
| **8** | Phase 2 — Integrations | openGym (Play Store/GitHub parity + SAF folder + HC bridge) | `[ ]` |
| **9** | Phase 2 — Integrations | Egypt Finance Engine (paginated full inbox scan + BiDi fix) | `[ ]` |
| **10A** | Phase 3 — RPG Engines | Shared RPG Core & Economy Spine (zero UI yet) | `[ ]` |
| **10B** | Phase 3 — RPG Engines | 52-Boss / Acts / Mega Boss / JSON Story Pack Importer | `[ ]` |
| **10C** | Phase 3 — RPG Engines | Procedural Dungeon Graph & Movement (synced tasks, zoom-out path log) | `[ ]` |
| **10D** | Phase 3 — RPG Engines | Dungeon Combat, Critters & 2-Day Permadeath | `[ ]` |
| **10E** | Phase 3 — RPG Engines | 5-Branch Skill Tree DAG | `[ ]` |
| **10F** | Phase 3 — RPG Engines | Shop, Relic Shards & Forging | `[ ]` |
| **10G** | Phase 3 — RPG Engines | Isolated Virtual Gambling (all 5 modes; Bum Time when RPG OFF, Gold + Bum Time when RPG ON) | `[ ]` |
| **10H** | Phase 3 — RPG Engines | Weekly 7-stat + Yearly 14-page Wrapped Engine | `[ ]` |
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

