# Habitat Companion V3 (`habitat-v3`)

Local-first Android companion hub (`com.habitat.companion.v3`, `AGPL-3.0-or-later`) built with Kotlin, Jetpack Compose, Material 3 Expressive (`1.5.0` stable), Room (`2.7.1` schema v3), DataStore, Health Connect (`1.1.0` stable), `kizitonwose/Calendar` (`2.10.1`), and AGP `9.1.1` built-in Kotlin inside a single `:app` module.

## Status

- **Current phase:** **Slice 5B Complete (Cohesive Tasks/Subtasks + Calendar, Spoke Setup Wizards, Install Links, Synergy Overview & Optional BYOK Gemini Reward Evaluator)**
- **Version:** `0.7.0-slice5b` (`versionCode = 7`, `HabitatInfo.SLICE = 5`)
- **SDKs:** `compileSdk = 37` (required by `material3:1.5.0` stable), `targetSdk = 36`, `minSdk = 26`
- **Next slices:** Slice 5C (2D Procedural Dungeon Dot Map, Weekly Boss, Story, Skill Tree & Boss Theme unlocks), Slice 5D (LAN QR Sync / Google Drive `appDataFolder`), Slice 6 (R8 single-DEX release gate) — not yet started.

## Completed Slices

- [x] **Slice 0 (`0.1.0-slice0`)** — Clean skeleton, `AMOLED_DARK` / `WARM_PAPER` design tokens, tabular typography, reduced-motion spring helpers, DataStore theme persistence, 7 dormant integration port interfaces (`integration/*`).
- [x] **Slice 1 (`0.2.0-slice1`)** — Pure-Kotlin RPG engine (`BossDamageEngine`, `RelicRng`, `TaskModels`), pure-Kotlin Egypt finance alert parser (`CIB_ARABIC`, `INSTAPAY`, `TELDA`, `MY_CIB`, `NBE_PHONE_CASH`), 10-minute SHA-256 deduplication (`FinanceDeduplicator`), Room database v1, versioned allow-list JSON backup (`schemaVersion = 1`) with recursive poison-key guard.
- [x] **Slice 2 (`0.3.0-slice2`)** — Audit fixes, Material 3 Expressive (`1.5.0` stable) theme (`@OptIn` isolated in `core/design/`), adaptive `ShortNavigationBar` ↔ `WideNavigationRail`, 3-way `SYSTEM` / `AMOLED_DARK` / `WARM_PAPER` theme selector, `StippleCanvas`, `ParticleEmitter`, 12-week `kizitonwose/Calendar` Activity Heatmap, interactive `TodayScreen`, `BossesScreen`, `HubScreen`, SAF JSON backup/restore.
- [x] **Slice 3 (`0.4.0-slice3`)** — Dynamic boss `startDateEpochMs` cycle math (zero Jan 1 hardcoding), explicit lossless Room `Migration(1, 2)` (`2.json`), central `HabitatStyleTokens` seam, toggleable 7-spoke registry (`IntegrationRegistry`, all OFF by default in DataStore), simulated cancellable Activation Explainer Sheet, and first 4 foreground-only Tier-1 spokes (**Curbox**, **AnkiDroid**, **Tasks.org**, **Calendar**).
- [x] **Slice 4 (`0.5.0-slice4`)** — Carry-over fixes (`org.tasks.permission.READ_TASKS` activation-time prompt, cross-bucket 10-minute sliding-window finance deduplication, explicit lossless Room `Migration(2, 3)` emitting `3.json`), remaining 3 locked Tier-1 spokes (**openGym** SAF JSON importer with `#191`-tolerant DTOs & PR Crit boss damage, **Health Connect `1.1.0`** foreground-only read adapter + rationale activity/alias, **Finance Alerts** opt-in `NotificationListenerService` + optional foreground `READ_SMS` scan + Dry-Run paste sheet + tokenized EGP Budget Ledger card), and offline-validated **Tier-2 Declarative Extensions Hub** (`ExtensionManifestValidator`, SHA-256 + poison-key + executable-field rejection, zero dynamic DEX).
- [x] **Slice 5A (`0.6.0-slice5a`)** — Pure-Kotlin `HabitatUiConfig` (`schemaVersion = 1`), `NavigationFilterResolver` (`HUB` locked ON, inactive spoke filtering, `startDestination` fallback), `ThemeRerollEngine` (seeded HSL harmony + WCAG >= 4.5:1 foreground clamping), 4 built-in presets + 2 locked Boss Theme slots (Slice 5C), strict `HabitatUiConfigCodec` with SAF Export/Import, kinematic M3E design system (`HabitatSegmentedCard`, `HabitatExpressiveDropdown`, `HabitatExpressiveControls`, `HabitatLiquidBackground`, RPG chamfered shapes, non-destructive `Simple Mode`), Floating Pill / Docked Bar / Tablet Rail Auto chrome, unified `Pulse` screen, Today Weekly Boss peek card, and full 5-section **Customization Studio** with Live Physics Playground. Zero added manifest permissions; Room remains unchanged at v3.
- [x] **Slice 5B (`0.7.0-slice5b`)** — Lossless Room `Migration(3, 4)` (`4.json`) adding `task_subtasks` with `FOREIGN KEY(taskId) REFERENCES tasks(id) ON DELETE CASCADE` and nullable `evaluatedDamageOverride` / `evaluatedXp` / `evaluationReason` on `tasks`; collapsible Today Calendar timeline strip + expandable task cards with inline subtask CRUD & `X / Y` progress; `ExternalAppLinks` + `ExternalAppLauncher` (`ACTION_VIEW` install links); 4-step tailored **Spoke Setup Wizard** + **Synergy Overview** ("How Everything Ties Together"); and optional **BYOK Gemini Reward Evaluator** (`geminiRewardsEnabled` default `false`, `AndroidKeyStore` AES-256-GCM encrypted `LocalSecretVault` in `noBackupFilesDir`, strict HTTPS-only `HttpURLConnection` to `generativelanguage.googleapis.com` with `x-goog-api-key` header and offline fallback).

## Slice 5B Manifest Permissions & Privacy Posture

- `android.permission.INTERNET` (**added in Slice 5B**, `android:usesCleartextTraffic="false"`): used **strictly** for opt-in, user-initiated HTTPS calls to `https://generativelanguage.googleapis.com/` when BYOK Gemini Reward Evaluation is enabled with a user-supplied key. Zero background calls, zero telemetry, zero finance/SMS/health/calendar data sent.
- `android.permission.READ_CALENDAR` (requested at Calendar activation; never `WRITE_CALENDAR`).
- `org.tasks.permission.READ_TASKS` (requested at Tasks.org activation; never `WRITE_TASKS`).
- `com.ichi2.anki.permission.READ_WRITE_DATABASE` (required by AnkiDroid even for read-only `ContentResolver.query()`; Habitat executes **zero writes**).
- `android.permission.READ_SMS` (optional opt-in foreground inbox scan only; **zero `RECEIVE_SMS`** background receiver).
- `android.permission.health.READ_STEPS`, `READ_SLEEP`, `READ_EXERCISE`, `READ_HEART_RATE`, `READ_NUTRITION`, `READ_TOTAL_CALORIES_BURNED` (**zero `READ_HEALTH_DATA_IN_BACKGROUND`**, **zero `WRITE_*`**).
- Opt-in `NotificationListenerService` (`BIND_NOTIFICATION_LISTENER_SERVICE`, `android:exported="false"`): early-returns immediately when `FINANCE_ALERTS` is OFF and **never** persists raw alert text.
- **Zero storage permissions**, **zero Firebase/Analytics/Crashlytics/Play Billing/dynamic DEX**.

## Verification

- `compile_applet` (debug APK build) passes cleanly.
- `./gradlew :app:testDebugUnitTest --no-daemon` passes all JVM unit test suites.
- Room schemas tracked at `app/schemas/com.habitat.companion.v3.core.data.db.HabitatDatabase/1.json`, `2.json`, `3.json`, and `4.json`.
- License & upstream attribution preserved in [`LICENSE`](LICENSE) and [`NOTICE.md`](NOTICE.md).
- Architecture Decision Records preserved under [`docs/adr/`](docs/adr/).