# Habitat Companion V3

Local-first Android companion hub for focused study, habit execution, grounded RPG progression, and privacy-preserving personal finance tracking. Built with Kotlin, Jetpack Compose, Material 3 Expressive (`1.5.0`), Room (`2.7.1`, schema v5), DataStore, Health Connect (`1.1.0`), `kizitonwose/Calendar` (`2.10.1`), and ZXing Core (`3.5.3`) inside a single `:app` module.

| Property | Value |
| --- | --- |
| Application ID | `com.habitat.companion.v3` *(installs cleanly side-by-side with companion apps)* |
| Current Version | `1.0.0-rc1` (`versionCode = 10`, Slice 6 / Release Candidate 1) |
| Android SDKs | `minSdk = 26` · `targetSdk = 36` · `compileSdk = 37` |
| Toolchain | AGP `9.1.1` · Gradle `9.3.1` · Kotlin `2.2.21` · KSP `2.3.4` · JDK `21` |
| License | `GNU AGPL-3.0-or-later` (see [`LICENSE`](LICENSE)) |

> **Screenshots:** Redacted real-device screenshots are pending capture and have not yet been committed to this repository.

---

## Wave Progression (29-Wave Core-First, Anti-Spaghetti Plan)

> **AI Agents — Anti-Auto-Build Lock:** **Do NOT auto-start, auto-continue, or chain into future waves.** Read [`docs/DESIGN_BIBLE.md`](docs/DESIGN_BIBLE.md) and [`.agents/AGENTS.md`](.agents/AGENTS.md) first, execute **only** the single wave explicitly requested by the user, sync docs, and stop.

| Wave | Phase | Scope | Status |
| --- | --- | --- | --- |
| **0** | Baseline | Design Bible, Re-Import Guard & Read-Only Audit | `[x]` |
| **1A** | Phase 1 — Cores | 29-Wave Doc Sync, De-Spaghetti Refactor & Typed `HabitatEventBus` Spine | `[x]` |
| **1B** | Phase 1 — Cores | Time Bank & Customizable Anti-Bum Friction Core (rotating quotes, emojis, `"Am I choosing to be a bum?"`, consequences, Dev Lab hooks) | `[x]` |
| **1C** | Phase 1 — Cores | Integration Intro, Selectable Celebrations (**puppy/mascot vs. M3E burst**) & `SynergyRegistry` Core | `[x]` |
| **2** | Phase 2 — Integrations | Curbox (`FOCUS_GROUP_DETAILS` exact hash + `onChanged("FOCUS_GROUPS")`, standalone counts/state only) | `[x]` |
| **3** | Phase 2 — Integrations | BYOK Gemini AI (`LocalSecretVault`, offline fallback, strict schema bounds) | `[x]` |
| **4** | Phase 2 — Integrations | Tasks.org (Read+Write) | `[x]` |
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
| **10G** | Phase 3 — RPG Engines | Isolated Virtual Gambling (5 modes; Bum Time when RPG OFF, Gold + Bum Time when RPG ON) | `[x]` |
| **10H** | Phase 3 — RPG Engines | Weekly 7-stat + Yearly 14-page Wrapped Engine | `[x]` |
| **11** | Phase 4 — Glue | All 7 Cross-Integration Synergies + Live `ON_RESUME` Setup Builder State (only Curbox + AI Proof default ON) + `habitatv3://pair` QR sync extension | `[x]` |
| **12A** | Phase 5 — UI & Craft | Design System, Pure AMOLED / Warm Paper, V2 Theme Editor, Chrome, Flexible 3–8+ Tab Bar & Double-Tap Search Bubble | `[x]` |
| **12B** | Phase 5 — UI & Craft | Morphing Animated Tab Icons, Selectable Celebration Overlay, Wiggly Downloading Bar, 20s Friction Gate, Quote Studio & `?` Hints | `[x]` |
| **12C** | Phase 5 — UI & Craft | Core Screens, Setup Builder, Finance Overhaul, Nested Anki Browser, Profile+Heatmap, Settings Overhaul & Dev Lab UI | `[x]` |
| **12D** | Phase 5 — UI & Craft | Stipple Bosses & 5-Branch Skill Tree Canvas | `[x]` |
| **12E** | Phase 5 — UI & Craft | Shop, Forging, Gambling Animations & Wrapped UI | `[x]` |
| **12F** | Phase 5 — UI & Craft | **Pokémon R/S/E Pixel Art Asset & Sprite Pipeline** | `[x]` |
| **12G** | Phase 5 — UI & Craft | **Pixel Dungeon Canvas, Stone-Brick Frame, Wipe & Zoom-Out Map** | `[x]` |
| **12G.5** | Phase 5 — UI & Craft | **5-Hook Live Integration Pass** (`SynergyHookBridge`, 4 RPG coordinator config hooks, canonical Skill Tree unlock wiring & honest tag copy) | `[x]` |
| **12H** | Phase 5 — UI & Craft | True Tablet Multi-Pane Scaling & Final S21 FE / Honor Pad 10 QA | `[x]` |

---

## Key Features

### Today Sanctuary
- **Calm, glanceable daily cockpit** with cached `StippleCanvas` artwork, tabular numeric KPIs (`tnum`), and a 12-week GitHub-style Activity Heatmap (`kizitonwose/Calendar` `2.10.1`) driven solely by persisted Room timestamps.
- **Tasks & Inline Subtasks:** Collapsible Calendar timeline strip, expandable spring-animated task cards with inline subtask CRUD (`task_subtasks` with foreign-key cascade), Frog/PR chips, quick-add sheet, and a Weekly Boss peek card featuring `DungeonMiniPathBar`.

### Grounded RPG & Journey Loop (`JourneyScreen`)
- **Procedural 2D Dungeon Map (`DungeonMapCanvas`):** Deterministic 6-layer branching graph (`START` → `TASK_ROOM`, `LOOT_CACHE`, `CRIT_SHRINE`, `REST_CAMP`, `STORY_BEACON` → `WEEKLY_BOSS`) with a minimal glowing accent dot moving along diverging paths and optional stepped/pixelated geometry (`rpgPixelShapesEnabled`).
- **Combat & Rewards (`BossDamageEngine` & `RelicRng`):** Base `10` HP damage, Frog crit `20` HP, PR crit `25` HP, Frog+PR crit `30` HP, deterministic seeded relics (`COMMON`, `RARE`, `EPIC`, `GOLDEN`), and zero-punishment **Exam-Week Reset**.
- **Story, Boons & Skill Tree:** 8 contemplative story chapters, 9 passive boons with deterministic 3-choice drafts (`StoryAndBoonCatalog`), a 3-branch `SkillTreeScreen` (`FOCUS`, `DISCIPLINE`, `RESILIENCE`, 12 nodes with dual Visual Graph + List views), real-data `RunRecapCard`, and monotonic Boss Theme unlocks (`boss_obsidian_ember`, `boss_linen_sage`).

### On-Device Egypt Finance Alert Parser
- Supports `CIB_ARABIC`, `INSTAPAY`, `TELDA`, `MY_CIB`, and `NBE_PHONE_CASH` plus Wave 9 bilingual EN/AR `FinanceAlertParser` (`EGP`, `USD`, `SAR`, `EUR`, `AED`), BiDi/Unicode isolate stripping, Arabic-Indic digit normalization, and strictly `Long` minor-unit arithmetic.
- Applies pre-parse hard-skips for OTPs, verification/`كود`/`رمز`, declined/failed, insufficient funds, promos, and balance-only messages, strips card tails/IBANs/phones/reference IDs, plus `±5m` cross-source Notification + SMS deduplication (`FinanceBudgetAndDedupEngine`), `TRANSFER_INTERNAL` exclusion, refund subtraction, and Wave 5 `AutoPassWindow` cinema cross-check linking.
- Notification-listener-first (`android:exported="true"` with `BIND_NOTIFICATION_LISTENER_SERVICE`), strictly opt-in `smsScanEnabled = false` default (`READ_SMS` only, **zero `RECEIVE_SMS`**), isolated `habitat_finance` DataStore, and zero raw message retention or logging.

### Backups, LAN Sync & Adaptive UI
- **Encrypted `.hbtenc` Backups (`EncryptedBackupEnvelope`):** `HBTENC1` envelope using `PBKDF2WithHmacSHA256` (120,000 iterations) + `AES-256-GCM` with double poison-key rejection (pre-encrypt and post-decrypt).
- **Allow-List JSON Backup (`BackupCodec`):** Versioned `schemaVersion = 1` codec (`ignoreUnknownKeys = false`) with recursive poison-key guards; plus an optional host-pinned Google Drive `appDataFolder` REST client (`DriveAppDataClient` behind `DriveAuthProvider`, zero hardcoded OAuth secrets).
- **Encrypted LAN QR Sync (`habitatv3://pair`):** Foreground-only phone ↔ tablet sync using native ECDH P-256 + RFC 5869 HKDF-SHA256 + AES-256-GCM, monotonic sequence replay protection, deterministic LWW/union merge (`LanSyncMerger`), explicit device revocation, and pure-Java ZXing `3.5.3` QR rendering (**zero `CAMERA` permission**).
- **Adaptive Material 3 Expressive Chrome & Hub:** Phone `HabitatFloatingPillNavBar` ↔ tablet `HabitatWideNavigationRail`, 7-category drill-down `HubScreen` IA with pinned Instant Global Search (`SettingsSearchCatalog` / `SettingsSearchEngine`) and highlight pulse, dismissible "Get Habitat Ready" checklist, seeded WCAG-clamped `ThemeRerollEngine`, and non-destructive `Simple Mode`.
- **Optional BYOK AI Reward Evaluator:** Default **OFF**. Uses `AndroidKeyStore` AES-256-GCM (`LocalSecretVault`) and HTTPS-only calls to `generativelanguage.googleapis.com` with offline fallback.

### Opt-In Integrations (All Defaulted OFF)
- **7 Tier-1 Spokes (`IntegrationRegistry`):**
  - **Curbox** — local Binder AIDL v7 bridge to start user-confirmed focus sessions and observe live state.
  - **AnkiDroid** — strictly read-only `FlashCardsContract` nested `::` deck tree, `Track group` rollups, two-stage `15m+10m` Time Bank payout, and exam module matching (`Card.REPS` daily baseline delta; zero writes).
  - **Tasks.org** — foreground `org.tasks.opentasks` sync with `READ_TASKS` and strictly opt-in `WRITE_TASKS` (write toggle OFF by default).
  - **Device Calendar** — foreground recurring `CalendarContract.Instances` sync (`READ_CALENDAR`), exam schedule parser (`.ics`/`.csv`/`.json`), `-1h/+1h` Movie/Booking Auto-Pass, and strictly opt-in `WRITE_CALENDAR` (OFF by default; zero Gmail OAuth).
  - **openGym** — zero-permission SAF JSON/CSV & backup-folder importer (`SHA-256` idempotency, Epley e1RM/PR engine, Play Store + GitHub parity, Wave 7 Health Connect cross-source dedup merge, active-boss PR Crit targeting).
  - **Health Connect (`1.1.0`)** — Android 14+ APEX `getSdkStatus` detection, strictly read-only foreground `aggregate()`/`readRecords()` reads (steps, sleep, exercise, HR, Cronometer nutrition, active/total calories), recovery score engine, and `HealthExerciseSession` bridge for openGym.
  - **Finance Alerts** — on-device Egypt debit/wallet parser and local EGP ledger.
- **Tier-2 Declarative Extensions Hub:** Offline-validated JSON manifests (`ExtensionManifestValidator`) with SHA-256 checks, poison-key guards, and executable-field rejection (**zero dynamic DEX**).

---

## Privacy & Architecture Guardrails

- **Local-first, zero cloud lock-in:** Zero backend server, Firebase, Analytics, Crashlytics, ads, Play Billing, or BouncyCastle.
- **Pure-Kotlin domain layer:** `core/domain/` contains zero `android.*` imports; `core/data/` isolates Room, DataStore, crypto, and backup codecs.
- **Package & lock hygiene:** Integration packages live under `integration.*` (never `.int.*`). Curbox integration enforces an **immutable goal-lock boundary** — zero stop, pause, bypass, or disable controls exist anywhere in Habitat.
- **Backup & network hardening:** `android:allowBackup="false"`, `android:usesCleartextTraffic="false"`, and zero secrets, keystores, or personal SMS fixtures committed to Git (enforced by `.gitignore`).
- **16 Scoped Manifest Permissions** (zero `CAMERA`, zero `RECEIVE_SMS`, zero `WRITE_*` health, zero Gmail OAuth/`GET_ACCOUNTS`, zero `READ_HEALTH_DATA_IN_BACKGROUND`, zero `READ_HEALTH_DATA_HISTORY`, zero `QUERY_ALL_PACKAGES`, zero broad storage permissions):
  - Normal install-time: `INTERNET` (opt-in HTTPS BYOK Gemini / Drive client only), `ACCESS_NETWORK_STATE` (Wi-Fi check for foreground LAN sync).
  - Runtime notifications: `POST_NOTIFICATIONS` (Android 13+ Curbox tamper alerts, with graceful in-app queue fallback when denied).
  - Opt-in spoke permissions: `READ_CALENDAR`, `WRITE_CALENDAR` (strictly opt-in; Habitat write toggle defaults OFF), `org.tasks.permission.READ_TASKS`, `org.tasks.permission.WRITE_TASKS` (strictly opt-in; Habitat write toggle defaults OFF), `com.ichi2.anki.permission.READ_WRITE_DATABASE` (required by AnkiDroid even for read-only queries; zero writes performed), optional `READ_SMS` (`android.hardware.telephony` marked `required="false"` for Wi-Fi tablets), and 7 read-only Health Connect permissions (`READ_STEPS`, `READ_SLEEP`, `READ_EXERCISE`, `READ_HEART_RATE`, `READ_NUTRITION`, `READ_ACTIVE_CALORIES_BURNED`, `READ_TOTAL_CALORIES_BURNED`).
  - Opt-in `NotificationListenerService` (`android:exported="false"`) gated by `BIND_NOTIFICATION_LISTENER_SERVICE`.

---

## Installing From GitHub Releases

1. **Choose the right APK:**
   - **`habitat-v3-<tag>-release-signed.apk`** *(when permanent signing secrets are configured)*: R8-shrunk, recommended for daily use and seamless in-place updates.
   - **`habitat-v3-<tag>-debug.apk`** *(published when permanent signing secrets are not yet configured)*: Installable on devices right away. **Warning:** Ephemeral CI debug certificates rotate on every workflow run — always export a `.hbtenc` backup and uninstall the previous debug build before installing a newer ephemeral debug APK.
   - **`habitat-v3-<tag>-release-unsigned.apk`**: R8-shrunk release artifact for inspection and single-DEX verification (not directly installable without signing).

2. **Verify integrity before installing:**
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```

3. **Android 13–16 sideload permissions (`READ_SMS` / Notification Access):**
   If Android blocks sensitive permissions for a sideloaded APK, open **Settings → Apps → Habitat Companion V3 → ⋮ (top right) → Allow restricted settings**, then return to enable Notification Access or optional foreground SMS scanning.

4. **OEM background & battery notes:**
   - **Samsung (One UI):** Open **App info → Battery → Unrestricted** so foreground/focus state updates aren't aggressively killed.
   - **Honor (MagicOS):** Open **App info → App launch → Manage manually** and enable auto-launch / secondary launch / run in background as needed.

5. **Companion app & sync tips:**
   - **AnkiDroid:** Open AnkiDroid **Settings → Advanced → Enable AnkiDroid API** before activating the AnkiDroid spoke.
   - **Phone ↔ Tablet LAN sync:** Keep both devices on the same Wi-Fi network (some public/campus routers enable AP isolation, blocking peer-to-peer sockets). No camera permission is required; pairing opens via `habitatv3://pair` deep links or manual URI paste.

---

## Building & Publishing Releases

### Automated GitHub Actions Release (`.github/workflows/release.yml`)
1. In GitHub, open **Settings → Actions → General → Workflow permissions** and select **Read and write permissions**.
2. Push a version tag (or run **Release Habitat V3** manually via `workflow_dispatch`):
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
   Tags matching `-(alpha|beta|rc)` are automatically marked as prereleases (`make_latest: "false"`). Built APKs and `SHA256SUMS.txt` are always uploaded as workflow artifacts (`habitat-v3-<tag>-apks`, 30-day retention) before publishing the GitHub Release.

### Optional: Permanent Release Signing Secrets
Generate a permanent release keystore locally (never commit it to Git):
```bash
keytool -genkeypair -v \
  -keystore habitat-release.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias habitat-release
```

Encode it as Base64:
- **Linux / macOS:**
  ```bash
  base64 -w 0 habitat-release.jks   # Linux
  base64 -i habitat-release.jks | tr -d '\n'   # macOS
  ```
- **Windows (PowerShell):**
  ```powershell
  [Convert]::ToBase64String([IO.File]::ReadAllBytes("habitat-release.jks"))
  ```

Add these 4 repository secrets under **Settings → Secrets and variables → Actions**:

| Secret Name | Value |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded contents of `habitat-release.jks` |
| `RELEASE_KEYSTORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | Key alias (e.g., `habitat-release`) |
| `RELEASE_KEY_PASSWORD` | Key password |

### Local Gradle Commands
```bash
./gradlew :app:testDebugUnitTest --no-daemon
./gradlew :app:assembleDebug --no-daemon
./gradlew :app:assembleRelease --no-daemon
```
*(Ensure a local `debug.keystore` matching `app/build.gradle.kts` `debugConfig` exists for debug builds; never commit `*.keystore` or `*.jks` files.)*

---

## Documentation & Architecture Decision Records

- [`CHANGELOG.md`](CHANGELOG.md) — Release history across Slices 0–6 (`1.0.0-rc1`).
- [`.github/workflows/ci.yml`](.github/workflows/ci.yml) — Push/PR verification workflow (unit tests, lint, unsigned R8 release single-DEX check).
- [`.github/workflows/release.yml`](.github/workflows/release.yml) — Automated APK build, artifact upload, checksums, and GitHub Release publication.
- Architecture Decision Records:
  - [`ADR-0001: Clean-Base Repository, Side-by-Side Package ID & AGPL-3.0-or-later`](docs/adr/0001-clean-base-package-and-license.md)
  - [`ADR-0002: Modular Spoke Topology & Local-First Foreground-Only Sync`](docs/adr/0002-module-topology-and-local-first-sync.md)
  - [`ADR-0003: Two-Tier Hybrid Plugin System & Immutable Goal-Lock Boundary`](docs/adr/0003-hybrid-plugins-and-immutable-locks.md)
  - [`ADR-0004: AGP 9.x Built-In Kotlin, CI Hygiene & Release-Only Single-DEX Gate`](docs/adr/0004-agp9-toolchain-r8-and-single-dex.md)
  - [`ADR-0005: On-Device Finance Parsing & Allow-List Google Drive Backups`](docs/adr/0005-privacy-finance-parsing-and-drive-backup.md)
  - [`ADR-0006: Encrypted LAN QR-Code Pairing (Phone ↔ Tablet)`](docs/adr/0006-encrypted-lan-qr-pairing.md)
  - [`ADR-0007: 80/20 Hybrid Design System, Living StippleCanvas & Milestone Bosses`](docs/adr/0007-design-system-stipple-canvas-and-rpg.md)

*(Note: `SECURITY.md`, `CONTRIBUTING.md`, `docs/releases/`, and `docs/screenshots/` are not yet present in this repository.)*

---

## License & Upstream Attributions

Licensed under **GNU AGPL-3.0-or-later** — see [`LICENSE`](LICENSE) and [`NOTICE.md`](NOTICE.md).

| Project / Library | License | Usage in Habitat Companion V3 |
| --- | --- | --- |
| **Curbox** (`curbox-app/curbox-android`) | GPL-3.0-or-later | IPC/AIDL v7 contract & immutable goal-lock patterns |
| **PennyWise** (`sarim2000/pennywiseai-tracker`) | AGPL-3.0 | On-device Egypt SMS/notification parser & sliding-window dedup patterns |
| **openGym** (`DuarteSantos8/openGym`) | AGPL-3.0 | SAF JSON backup/export schema compatibility & PR importer |
| **Tasks.org** (`tasks/tasks`) / **OpenTasks** (`tasks/opentasks`) | GPL-3.0 / Apache-2.0 | `org.tasks.opentasks` ContentProvider contract & `READ_TASKS` permission |
| **AnkiDroid** (`FlashCardsContract.kt`) | All-permissive contract | Read-only contract header preserved verbatim (no LGPL write API bundled) |
| **kizitonwose/Calendar** (`2.10.1`) | MIT | 12-week Activity Heatmap rendering |
| **AndroidX / Jetpack** (Material 3 `1.5.0`, Health Connect `1.1.0`, Room `2.7.1`, DataStore `1.1.7`) | Apache-2.0 | Core UI, persistence, preferences, and Health Connect read adapter |
| **ZXing Core** (`com.google.zxing:core:3.5.3`) | Apache-2.0 | Pure-Java QR matrix encoder for LAN pairing (zero `CAMERA` permission) |