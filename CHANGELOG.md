# Changelog

All notable changes to **Habitat Companion V3** (`com.habitat.companion.v3`) are documented here.

## [0.7.0-slice5b] — 2026-12-25

Slice 5B: Cohesive Tasks/Subtasks + Calendar timeline strip, tailored 4-step Spoke Setup Wizards, official Install App redirect links, cross-module Synergy Overview, and optional opt-in BYOK Gemini Reward Evaluator (`AndroidKeyStore` AES-256-GCM vault + strict HTTPS-only `HttpURLConnection`). Adds **one** manifest permission (`android.permission.INTERNET`, `android:usesCleartextTraffic="false"`). Upgrades Room schema `3 -> 4`.

### Added
- **Pure-Kotlin Domain (`core/domain/`):**
  - `TaskSubtask` and optional `evaluatedDamageOverride` / `evaluatedXp` / `evaluationReason` on `HabitatTask` (`TaskModels.kt`), plus override clamping (`5..45` dmg, `5..80` XP, max `120` char reason) and `toggleSubtaskIdempotent` in `BossDamageEngine.kt`.
  - `ExternalAppLinks.kt` (`core/domain/integration/`): verified official HTTPS install URLs (Curbox, AnkiDroid, Tasks.org, Health Connect, openGym), `SpokeSetupWizardRegistry` (4 tailored steps per spoke), and `SpokeSynergyGraph` (all 7 nodes + peer recommendations).
  - `TaskRewardModels.kt` (`core/domain/ai/`): `RewardEvaluationSource`, `TaskRewardRequest`, `TaskRewardEvaluation`, and `TaskRewardEngine` (`DEFAULT_MODEL = "gemini-2.5-flash"`, strict `parseGeminiResponse` stripping markdown fences and clamping bounds, deterministic `evaluateOffline`).
- **Room Schema v4 (`core/data/db/`):** `TaskSubtaskEntity` (`task_subtasks` with `FOREIGN KEY(taskId) REFERENCES tasks(id) ON DELETE CASCADE` and index on `taskId`), nullable evaluation columns on `tasks`, `TaskSubtaskDao`, `@Update` on `HabitatTaskDao` (preventing REPLACE-triggered cascade deletes), lossless `MIGRATION_3_4`, and exported `app/schemas/.../4.json`.
- **Encrypted Key Vault & BYOK Evaluator:**
  - `core/data/security/LocalSecretVault.kt`: `AndroidKeyStore` AES-256-GCM (`AES/GCM/NoPadding`, randomized IV) storing only ciphertext in `context.noBackupFilesDir/habitat_secret_vault.bin`, with masked last-4 preview and zero logging.
  - `core/data/ai/GeminiRewardEvaluator.kt`: zero-dependency `HttpURLConnection` strictly over `https://generativelanguage.googleapis.com/`, `instanceFollowRedirects = false`, key passed solely in `x-goog-api-key` header, seamless offline fallback.
- **External Launcher & Slice 5B UI:**
  - `integration/ExternalAppLauncher.kt`: zero-permission `ACTION_VIEW` links with `ActivityNotFoundException` handling and package installation detection.
  - `ui/TodayTaskComponents.kt`: collapsible `TodayTimelineStrip`, spring-animated `ExpandableTaskCard` (inline subtask CRUD, `X / Y` progress, wavy bar, AI reward badge), and `QuickAddTaskSheet`.
  - `feature/hub/SpokeSetupWizardSheet.kt`, `feature/hub/SynergyOverviewScreen.kt`, and `feature/hub/OptionalAiRewardsCard.kt`.
- **Unit Tests:** `SubtasksAndRewardOverrideTest`, `TaskRewardEngineTest`, `SecretIsolationTest`, and `ExternalLinksAndSynergyTest`.

### Changed
- `HabitatInfo.kt` & `app/build.gradle.kts`: bumped to `0.7.0-slice5b`, `versionCode = 7`.
- `app/src/main/AndroidManifest.xml`: added `android.permission.INTERNET` (strictly for opt-in user-initiated HTTPS BYOK Gemini) and `android:usesCleartextTraffic="false"`.
- `HabitatBackupDto.kt`: defaulted `subtasks` and nullable evaluation fields on `HabitatTaskBackupDto` keeping `schemaVersion = 1` backward-compatible.
- `AppPreferencesRepository.kt` & `DataStoreAppPreferencesRepository.kt`: added `geminiRewardsEnabled` (default `false`) and `geminiModelId` (default `gemini-2.5-flash`); API key never enters DataStore.
- `TodayScreen.kt`, `TodaySpokeCards.kt`, `HubScreen.kt`, `HubSlice4Sections.kt`, `MainActivity.kt`, `res/values/strings.xml`, `HabitatInfoTest.kt`, `README.md`, `docs/adr/0002-module-topology-and-local-first-sync.md`, and `docs/adr/0005-privacy-finance-parsing-and-drive-backup.md`.

## [0.6.0-slice5a] — 2026-12-25

Slice 5A: Customization Studio (M3E Cranked to 11 + non-destructive Simple Mode), kinematic Material 3 Expressive design controls, Theme Reroll with WCAG contrast clamping, and dynamic module-filtered navigation (`Today`, `Pulse`, `Hub`). Zero new manifest permissions; Room remains at v3.

### Added
- **Pure-Kotlin UI Config & Navigation (`core/domain/ui/`):** `HabitatUiConfig` (`schemaVersion = 1`), `NavigationFilterResolver` (`HUB` locked ON, inactive spoke filtering, `startDestination` fallback, reorder helpers), `ThemeRerollEngine` (seeded analogous/split-complementary/triadic HSL harmony + WCAG 2.1 >= 4.5:1 foreground clamping), and `HabitatBuiltInPresets` (4 presets + 2 locked Boss Theme slots reserved for Slice 5C).
- **Allow-List Config Codec (`core/data/ui/HabitatUiConfigCodec.kt`):** Strict `ignoreUnknownKeys = false`, reuses `BackupCodec.findPoisonKey`, validates ARGB bounds and `schemaVersion = 1`, supports single-preset SAF Export/Import.
- **Kinematic M3E Design System (`core/design/`):** Upgraded `HabitatStyleTokens`, `HabitatMotion` (`expressiveSpring` / `morphSpring` driven by `motionScale`, `buttonExpressiveness`, `simpleMode`, and reduced motion), `habitatTypographyFor` (`SYSTEM`, `GEOMETRIC`, `MONO_ACCENT`), `HabitatTheme` (dynamic wallpaper API 31+, custom DIY palettes, RPG chamfered shapes), `HabitatSegmentedCard`, `HabitatExpressiveDropdown`, `HabitatExpressiveControls`, and `HabitatLiquidBackground`.
- **Dynamic Navigation Chrome & Views:** `HabitatFloatingPillNavBar` (sliding spring indicator pill + `WindowInsets.navigationBars`), `NavLabelMode` (`ALWAYS`, `SELECTED_ONLY`, `ICON_ONLY`), unified `PulseScreen` (`feature/pulse/`), optional standalone spoke views (`ui/StandaloneSpokeScreens.kt`), and 5-section `CustomizationStudioScreen` (`feature/studio/`) with Live Physics Playground.
- **Unit Tests:** `HabitatUiConfigCodecTest`, `ThemeRerollEngineTest`, `NavigationFilterResolverTest`, and `SimpleModeOverrideTest`.

### Changed
- `HabitatInfo.kt`, `app/build.gradle.kts`, `res/values/strings.xml`, `AppPreferencesRepository.kt`, `DataStoreAppPreferencesRepository.kt`, `HabitatNavChrome.kt`, `MainActivity.kt`, `TodayScreen.kt` (added Weekly Boss peek card), `TodaySpokeCards.kt`, `HubScreen.kt` (added Customization Studio hero card), `HabitatInfoTest.kt`, `README.md`, `NOTICE.md`, and `docs/adr/0007-design-system-stipple-canvas-and-rpg.md`.

## [0.5.0-slice4] — 2026-12-25

Slice 4: Carry-over fixes (`READ_TASKS`, sliding-window finance dedup, Room `2 -> 3`), remaining 3 Tier-1 spokes (openGym SAF JSON importer, Health Connect `1.1.0` foreground reads, Egypt Finance Alerts with 3 privacy-preserving ingestion paths), and offline Tier-2 Declarative Extensions validator.

### Added
- **openGym Importer (`core/domain/fitness/OpenGymImporter.kt` + `integration/fitness/`):** Version-resilient DTO parser (`ignoreUnknownKeys = true` strictly isolated from `HabitatBackupDto`), zero-permission SAF `OpenDocument` import, idempotent `workout_sessions` persistence, and PR Crit (`25` HP) boss damage mapping.
- **Health Connect `1.1.0` (`integration/healthconnect/`):** Foreground-only read adapter checking `getSdkStatus()`, summing `StepsRecord.count` as `Long`, paginating via `pageToken`, plus `HealthConnectRationaleActivity` and Android 14+ `ViewPermissionUsageActivity` `<activity-alias>`.
- **Egypt Finance Alerts (`integration/financealerts/`):** `FinanceAlertIngestion` (in-memory only), `FinanceAlertNotificationListenerService` (opt-in, early-returns when OFF, zero raw text saved), optional foreground-only `AndroidFinanceSmsScanner` (`READ_SMS` only, zero `RECEIVE_SMS`), and `FinanceFormatting` (exact integer EGP formatter & inflow/outflow summary).
- **Tier-2 Declarative Extensions Hub (`core/domain/hub/` + `core/data/hub/`):** Strict allow-list `ExtensionManifestDto` (`ignoreUnknownKeys = false`), `ExtensionManifestValidator` reusing `BackupCodec.findPoisonKey`, executable-field rejection, and SHA-256 verification against canonical payload JSON.
- **Hub Slice 4 UI (`feature/budget/HubSlice4Sections.kt`):** Tokenized Budget / Finance Ledger card (RTL-safe Arabic merchants, EGP `tnum`, delete/clear, Dry-Run paste sheet, Notification Access deep link, optional SMS toggle) and Declarative Extensions offline validator card.
- **Room Schema v3:** Added `parsed_transactions.normalizedMerchant` + `idx_tx_sliding_window` index, `workout_sessions` table, explicit lossless `MIGRATION_2_3`, and exported `app/schemas/.../3.json`.
- **Unit Tests:** `Slice4Tests.kt` covering cross-bucket sliding-window dedup, openGym parsing & `#191` tolerance, Health Connect pagination & `Long` steps, Tier-2 extension manifest validation, and Tasks `READ_TASKS` activation metadata.

### Changed
- `HabitatInfo.kt`, `app/build.gradle.kts`, `gradle/libs.versions.toml`: bumped to `SLICE = 4`, `0.5.0-slice4`, `versionCode = 5`, added `androidx.health.connect:connect-client:1.1.0`.
- `AndroidManifest.xml`: added `org.tasks.permission.READ_TASKS`, optional `READ_SMS`, read-only Health Connect permissions, `com.google.android.apps.healthdata` query, rationale activity/alias, and opt-in `FinanceAlertNotificationListenerService`.
- `FinanceDeduplicator.kt` + `RoomHabitatRepository.kt`: added 10-minute sliding-window duplicate matching alongside unique `dedupHash`.
- `IntegrationRegistry.kt`, `MainActivity.kt`, `HubScreen.kt`, `TodayScreen.kt`, `TodaySpokeCards.kt`, `SpokeDashboardState.kt`, `res/values/strings.xml`.

## [0.4.0-slice3] — 2026-12-25

Slice 3: Dynamic boss cycles, Room `1 -> 2` migration, `HabitatStyleTokens` seam, toggleable 7-spoke registry with simulated activation UX, and 4 foreground-only Tier-1 spokes (Curbox AIDL v7, AnkiDroid read-only, Tasks.org read-only, Device Calendar read-only).

### Added
- **Style Seam:** `core/design/theme/HabitatStyleTokens.kt` (`LocalHabitatStyleTokens` provided in `HabitatTheme`).
- **Sheet Wrapper:** `core/design/components/HabitatSheet.kt` (isolating `ModalBottomSheet` `@OptIn` inside `core/design/`).
- **Spoke Registry & Delta Engines (`core/domain/`):**
  - `model/IntegrationRegistry.kt` (`IntegrationId`, `IntegrationTier`, `IntegrationDescriptor`, all 7 spokes).
  - `integration/SpokeModels.kt` (`SpokeSyncState`, `ActivityEvent`, `CurboxFocusGroup`, `CurboxFocusSnapshot`, `AnkiSnapshot`, `ExternalTaskItem`, `CalendarAgendaItem`, `AnkiReviewDeltaCalculator`, `TasksDeltaCalculator`).
- **Room Schema v2:** `SpokeSyncStateEntity`, `ActivityEventEntity`, `SpokeSyncStateDao`, `ActivityEventDao`, explicit `MIGRATION_1_2`, and exported `app/schemas/.../2.json`.
- **Curbox AIDL v7 (`app/src/main/aidl/neth/iecal/curbox/api/` + `integration/curbox/`):**
  - Verbatim `ICurboxApi.aidl` and `ICurboxListener.aidl` from `docs/reference/curbox/CURBOX_API.md`.
  - `CurboxContract.kt`, `CurboxGateway.kt` (immutable lock boundary: zero stop/pause/bypass/disable methods), `AndroidCurboxGateway.kt` (multi-install discovery & Binder lifecycle).
- **AnkiDroid Read-Only (`com.ichi2.anki` + `integration/anki/`):**
  - Minimal `FlashCardsContractSubset.kt` preserving verbatim all-permissive header notice.
  - `AnkiGateway.kt`, `AndroidAnkiGateway.kt` (`ContentResolver.query` only).
- **Tasks.org & Calendar Read-Only:**
  - `integration/tasks/` (`TasksGateway`, `AndroidTasksGateway` with graceful `SecurityException`/missing-provider handling).
  - `integration/calendar/` (`CalendarGateway`, `AndroidCalendarGateway` querying `CalendarContract.Instances` with `READ_CALENDAR` only).
- **UI:** `ui/SpokeDashboardState.kt`, `ui/TodaySpokeCards.kt`, and simulated Activation Explainer Sheet inside `feature/budget/HubScreen.kt`.
- **Unit Tests:** `app/src/test/kotlin/com/habitat/companion/v3/core/domain/integration/Slice3SpokesTest.kt` (7 tests).

### Changed
- `core/domain/HabitatInfo.kt` & `app/build.gradle.kts`: bumped to `SLICE = 3`, `VERSION_LABEL = "0.4.0-slice3"`, `versionCode = 4`, enabled `buildFeatures.aidl = true`.
- `app/src/main/AndroidManifest.xml`: added `READ_CALENDAR`, AnkiDroid `READ_WRITE_DATABASE`, and minimal `<queries>` entries for Curbox, AnkiDroid, and Tasks.org.
- `core/domain/rpg/TaskModels.kt`, `BossDamageEngine.kt`, `HabitatBackupDto.kt`: added dynamic `startDateEpochMs` + cycle math helpers (zero Jan 1 hardcoding).
- `core/data/preferences/`: persisted `enabledSpokes` (default empty) and `selectedCurboxPackage` in DataStore.
- `MainActivity.kt`, `TodayScreen.kt`, `BossesScreen.kt`, `HubScreen.kt`: wired foreground-only `ON_RESUME` spoke sync, activation-time permission launchers, unified Activity Heatmap, and dynamic boss cycle day display.
- `HabitatInfoTest.kt` & `HabitatRepositoryLogicTest.kt`: updated for Slice 3.

## [0.3.0-slice2] — 2026-12-25

Slice 2: Slice 1 audit fixes, Material 3 Expressive (`1.5.0` stable) design system, adaptive phone/tablet chrome, `StippleCanvas`, `ParticleEmitter`, 12-week Activity Heatmap, interactive 3-tab UI wired to Room + DataStore, and SAF JSON backup/restore.

### Added
- **Design System & Visual Components (`core/design/components/`):**
  - `StippleCanvas.kt` (offscreen `ImageBitmap`-cached stipple emblem/header Canvas).
  - `ParticleEmitter.kt` (capped 32-particle burst overlay honoring reduced motion, auto-stopping).
  - `HabitatProgress.kt` (`HabitatBossProgressBar` wrapping `LinearWavyProgressIndicator`, `HabitatExpressiveLoader`).
  - `ActivityHeatmap.kt` (12-week GitHub-style heatmap via `com.kizitonwose.calendar:compose:2.10.1`, MIT, driven solely by persisted Room completion timestamps).
  - `HabitatNavChrome.kt` (`HabitatShortNavigationBar` for compact phones ↔ `HabitatWideNavigationRail` for expanded tablets).
- **Interactive Screens:**
  - `ui/TodayScreen.kt` (quick-add task dialog with optional tag, Frog/PR chips, spring completion, boss damage + `ParticleEmitter` burst, Relic Chest reveal dialog, live 12-week Activity Heatmap, tabular KPI strip, clean empty state).
  - `feature/rpg/BossesScreen.kt` (active boss card with `StippleCanvas` & wavy HP bar, damage legend, create-boss dialog, zero-punishment Exam-Week Reset with confirmation, Relic Collection grid, boss switcher).
  - `feature/budget/HubScreen.kt` (3-way `SYSTEM` / `AMOLED_DARK` / `WARM_PAPER` theme selector, read-only reduced-motion indicator, SAF JSON Export/Import with overwrite confirmation & typed error banners, read-only finance count, 7 dormant Tier-1 integration ports).
- **Room Schema Export:** `app/schemas/com.habitat.companion.v3.core.data.db.HabitatDatabase/1.json`.
- **Unit Tests:** `app/src/test/kotlin/com/habitat/companion/v3/core/data/db/HabitatRepositoryLogicTest.kt` + expanded `BackupCodecTest.kt` (mixed-case nested poison keys & `refreshToken`/`accessToken`/`bearer`/`jwt`/`passphrase` + `tag` round-trip).

### Changed
- `core/domain/HabitatInfo.kt` & `app/build.gradle.kts`: bumped to `SLICE = 2`, `VERSION_LABEL = "0.3.0-slice2"`, `versionCode = 3`; set `compileSdk = 37` as required by `androidx.compose.material3:material3:1.5.0` stable (keeping `targetSdk = 36`, `minSdk = 26`, AGP `9.1.1`, KSP `2.3.4`, Room `2.7.1`).
- `core/domain/model/ThemeMode.kt`: added `SYSTEM` alongside `AMOLED_DARK` and `WARM_PAPER`.
- `core/domain/rpg/TaskModels.kt`, `HabitatEntities.kt`, `HabitatBackupDto.kt`: added optional `tag: String = ""` on `HabitatTask`.
- `core/data/backup/BackupCodec.kt`: expanded forbidden poison-key terms (`refreshToken`, `accessToken`, `bearer`, `jwt`, `passphrase`) with `Locale.ROOT` case-insensitive scan prior to strict DTO decoding.
- `core/data/db/HabitatDatabase.kt`: enabled `exportSchema = true` with KSP `room.schemaLocation = "$projectDir/schemas"`; zero `fallbackToDestructiveMigration()`.
- `core/data/db/HabitatDaos.kt`, `HabitatRepository.kt`, `RoomHabitatRepository.kt`: added `deleteTask`, `upsertBoss`, `exportCurrentBackup()`, `getAllOnce()`, and atomic boss-defeat Relic unlock returning `TaskCompletionOutcome`.
- `core/design/theme/HabitatTheme.kt` & `HabitatMotion.kt`: wrapped theme in `MaterialExpressiveTheme` + `MotionScheme.expressive()`; added `Modifier.expressivePressScale`. All `@OptIn(ExperimentalMaterial3ExpressiveApi::class)` isolated strictly inside `core/design/`.
- `MainActivity.kt`: wired `HabitatDatabase`, `RoomHabitatRepository`, `DataStoreAppPreferencesRepository`, adaptive `ShortNavigationBar` ↔ `WideNavigationRail`, dynamic `SystemBarStyle` respecting `ThemeMode.SYSTEM`, and SAF `CreateDocument` / `OpenDocument` backup launchers.
- Removed superseded Slice 0/1 placeholder screens (`TodayPlaceholderScreen.kt`, `BossesPlaceholderScreen.kt`, `HubPlaceholderScreen.kt`, `HabitatNavBar.kt`).

## [0.2.0-slice1] — 2026-12-25

Slice 1: Pure-Kotlin domain logic, Room persistence, Egypt finance parser with 10-minute SHA-256 deduplication, and versioned allow-list JSON backup with poison-key guard.

### Added
- **Pure-Kotlin RPG Domain (`core/domain/rpg/`):**
  - `TaskModels.kt` (`HabitatTask`, `BossState`, `RelicRarity`, `RelicReward`).
  - `BossDamageEngine.kt` (base `10` HP, Frog crit `20` HP, PR crit `25` HP, Frog+PR crit `30` HP, clamped defeat, zero-punishment exam-week reset).
  - `RelicRng.kt` (deterministic seeded RNG using `kotlin.random.Random(seed)`).
- **Pure-Kotlin Egypt Finance Parser (`core/domain/finance/`):**
  - `FinanceModels.kt` (`FinanceSource`, `TransactionDirection`, `ParsedTransaction` using `Long` minor units).
  - `EgyptFinanceAlertParser.kt` (Arabic-Indic digit normalization, exact integer minor-unit parser, negative filters for OTP/declined/failed/insufficient-funds/promo/balance-only, positive support for `CIB_ARABIC`, `INSTAPAY`, `TELDA`, `MY_CIB`, `NBE_PHONE_CASH`).
  - `FinanceDeduplicator.kt` (SHA-256 hash over `source|direction|amountMinorUnits|currency|normalizedMerchant|10MinBucket`).
- **Room Persistence (`core/data/db/`):**
  - `HabitatEntities.kt` (`tasks`, `boss_states`, `relic_rewards`, `parsed_transactions` with unique index on `dedupHash`).
  - `HabitatDaos.kt` (`HabitatTaskDao`, `BossStateDao`, `RelicRewardDao`, `ParsedTransactionDao`).
  - `HabitatDatabase.kt` (Room singleton, empty initial tables).
  - `HabitatRepository.kt` & `RoomHabitatRepository.kt` (reactive `Flow` reads, atomic `completeTaskAndDamageBoss`, `resetBossZeroPunishment`, `saveTransactionIfUnique`, `replaceAllFromBackup`).
- **Versioned Allow-List Backup (`core/data/backup/`):**
  - `HabitatBackupDto.kt` (`schemaVersion = 1`, strictly allow-listed fields; zero secret/API-key fields).
  - `BackupCodec.kt` (`exportToJson`, `importFromJson` with recursive poison-key rejection, unsupported `schemaVersion` guard, typed `BackupError`).
- **Unit Tests (`app/src/test/kotlin/com/habitat/companion/v3/`):**
  - `core/domain/rpg/BossDamageEngineTest.kt`
  - `core/domain/rpg/RelicRngTest.kt`
  - `core/domain/finance/EgyptFinanceAlertParserTest.kt`
  - `core/data/backup/BackupCodecTest.kt`

### Changed
- `core/domain/HabitatInfo.kt`: bumped `SLICE` to `1` and `VERSION_LABEL` to `"0.2.0-slice1"`.
- `app/build.gradle.kts`: enabled KSP, `kotlinx.serialization`, and Room (`room-runtime`, `room-ktx`, `room-compiler`), bumped `versionCode = 2` and `versionName = "0.2.0-slice1"`.
- `app/proguard-rules.pro`: added `kotlinx.serialization` keep rules for `core.data.backup`.
- `app/src/main/res/values/strings.xml`: updated slice badge to `Slice 1 Foundation`.
- `app/src/test/kotlin/com/habitat/companion/v3/core/domain/HabitatInfoTest.kt`: updated assertions to Slice 1 values.
- `README.md`, `docs/adr/0005-privacy-finance-parsing-and-drive-backup.md`, `docs/adr/0007-design-system-stipple-canvas-and-rpg.md`: updated Slice 1 status notes.

## [0.1.0-slice0] — 2026-12-25

Slice 0: Minimal, zero-mock, ADR-compliant single-`:app` skeleton.

### Added
- **Pure-Kotlin Domain (`core/domain/`):** `HabitatInfo.kt`, `model/ThemeMode.kt` (`AMOLED_DARK`, `WARM_PAPER`), `model/IntegrationStatus.kt` (`DORMANT`, `UNAVAILABLE`, `READ_ONLY`, `ACTIVE`).
- **Theme Persistence (`core/data/preferences/`):** `AppPreferencesRepository.kt`, `DataStoreAppPreferencesRepository.kt`.
- **80/20 Design Foundation (`core/design/theme/`):** `HabitatColors.kt` (`#000000` AMOLED Dark & `#F7F3EA` Warm Paper), `HabitatTypography.kt` (bundled Space Grotesk / Inter / JetBrains Mono + `tabular()`), `HabitatMotion.kt` (spring tokens + `isReducedMotion()`), `HabitatTheme.kt` (`LocalHabitatColors`).
- **Dormant Integration Ports (`integration/`):** `CurboxPort` (immutable, no bypass methods), `TasksPort`, `CalendarPort`, `AnkiPort` (read-only), `FitnessPort`, `HealthConnectPort` (foreground-only), `FinanceAlertsPort`.
- **UI Shell:** `TodayPlaceholderScreen`, `BossesPlaceholderScreen`, `HubPlaceholderScreen` (persistent theme toggle + 7 dormant port badges + `HabitatInfo` footer), `HabitatNavBar` (3 tabs), `MainActivity` (`enableEdgeToEdge()` with dynamic system bar icon contrast).
- **Manifest & Hygiene:** `android:allowBackup="false"`, zero `<uses-permission>` declarations, zero Firebase files.
- **Unit Tests:** `HabitatInfoTest.kt`, `ThemeAndStatusTest.kt`.
