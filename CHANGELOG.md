# Changelog

All notable changes to **Habitat Companion V3** (`com.habitat.companion.v3`) are documented here.

## [Unreleased] — Wave 12H (True Tablet Multi-Pane Scaling & Final S21 FE / Honor Pad 10 QA)

Completed **Phase 5 — UI & Craft** with container-measured (`BoxWithConstraints`) responsive multi-pane tablet scaling, two real shell layout fixes (unclamping `EXPANDED` multi-pane workspaces & removing double horizontal padding on `360.dp` phones), a mid-wipe rapid-tap fix in `DungeonMapCanvas.kt`, and full code-level QA across all Phase 5 screens. Zero new third-party dependencies, all `14` frozen Phase 1–4 files + `SynergyHookBridge.kt` (`80`) + `MainActivity.kt` (`317`) + `HabitatDatabase.kt` (`368`, **v6**) + `AndroidManifest.xml` (`16` `<uses-permission>`) untouched, and **`421/421`** unit tests passing across **`96`** XML suites (`+9` new tests).

### Added
- `core/ui/layout/HabitatWindowLayoutSpec.kt` (`227` lines): pure-Kotlin viewport metrics, `computePaneLayout`, `resolveGridColumns`, `resolveReadableMaxWidthDp`, `resolveChromeMode`, `shouldCollapseNavRail`, `computeRoomCanvasScaleCheck`, and `contentRoleForRoute` (zero `android.*` imports).
- `feature/rpg/JourneyAdaptiveLayout.kt` (`94` lines): container-measured `EXPANDED` two-pane (`0.44f`/`0.56f`) shell for `JourneyScreen`.
- `test/.../core/ui/layout/HabitatWindowLayoutSpecTest.kt` (`197` lines, `9` tests): full S21 FE + Honor Pad 10 viewport matrix, auto-hide overrides (all `7` 12B + `6` 12C routes), integer pixel-room scale checks, and defensive edge cases.

### Changed
- **Shell & Adaptive Primitives:** `HabitatAdaptiveLayout.kt` (`259` lines — added `allowFullWidthContent`, `HabitatTwoPaneLayout`, `HabitatReadableContainer`, `HabitatResponsiveCardGrid`), `HabitatNavChrome.kt` (`422` lines — added `forceCollapsed` for `MEDIUM` `80.dp` rail), `HabitatNavigationHost.kt` (`1,223` lines — wired `windowMetrics`, per-route width caps, `allowFullWidthContent = true`, and `forceCollapsed`).
- **Phase 5 Screens:** `JourneyScreen.kt` (`1,100` lines — `EXPANDED` two-pane + `JourneyTab` `maxLines = 2, softWrap = true`), `CombatArenaScreen.kt` (`457` lines — `0.38f`/`0.62f` two-pane + hero readout), `SkillTreeScreen.kt` (`733` lines — `EXPANDED` `0.60f`/`0.40f` inline inspector + `ModalBottomSheet` fallback), `ShopAndForgeScreen.kt` (`520` lines — opt-in `MEDIUM`/`EXPANDED` `0.58f`/`0.42f` two-pane + responsive catalog grid), `WrappedViewerScreen.kt` (`526` lines — Weekly `1`/`2`/`3`-col grid + Yearly `<= 540.dp` poster & `EXPANDED` page-jumper rail), `GamblingFairPlayScreen.kt` (`394` lines — centered `560.dp` readable cap, neutral `OPTED_OUT`, `applyMultipliers = false`), `SynergyDiscoveryScreen.kt` (`207` lines — `1`/`2`/`3`-col responsive grid).
- **QA Fix:** `DungeonMapCanvas.kt` (`412` lines) resumes smoothly from active `wipeProgress` on rapid mid-wipe node taps and swaps strictly to the latest `targetNodeId`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (**Appendix AD**), and ADR-0002.

## [Unreleased] — Wave 12G.5 (5-Hook Live Integration Pass)

Wired the `5` parked runtime hooks cleanly via a late-bound cycle-safe `SynergyHookBridge` and ambient `LocalCanonicalSkillTreeBinding`, preserving all internal algorithms, payout math, RNG, Room DAOs, friction rules, and persisted config states unchanged. `RpgGamblingCoordinator` (`641` lines) remains strictly excluded (`applyMultipliers = false`, `gamblingEnabled = false` default), `JourneyScreen.kt` (`1,108` lines) and all pixel/dungeon/wrapped/gambling visual files remain untouched, Room remains frozen at **v6 (`6.json`)**, manifest at **`16`** `<uses-permission>`, zero new third-party dependencies, and **`412/412`** unit tests passing across **`95`** XML suites (`+4` new Wave 12G.5 tests).

### Added
- `core/ui/synergy/SynergyHookBridge.kt` (`80` lines): pure-Kotlin `@Volatile` late-bound cycle-safe bridge connecting `effectiveRewardConfig`, `effectiveBossConfig`, `effectiveDungeonConfig`, and `effectiveCombatConfig`, falling back to `base.sanitized()` when unbound or when Synergy/RPG is disabled.
- `test/.../core/ui/synergy/SynergyHookBridgeTest.kt` (`3` tests): unbound safe fallback, bound live vs. disabled-module neutrality & base immutability, and default `GamblingConfig().gamblingEnabled == false`.

### Changed
- **4 Minimal Read-Only Coordinator Hooks (no algorithm/RNG/DAO edits):**
  - `RpgCoreCoordinator.kt` (`593` lines): defaulted `effectiveRewardConfigProvider: (RpgRewardConfig) -> RpgRewardConfig = { it }` read at `FrictionGateBypassed`, `EmergencyOverrideUsed`, `awardCustom`, and `applyStandardAward`.
  - `RpgBossCoordinator.kt` (`713` lines): defaulted `effectiveBossConfigProvider: (BossConfig) -> BossConfig = { it }` read in `applyDamageFromSource`.
  - `RpgDungeonCoordinator.kt` (`606` lines): defaulted `effectiveDungeonConfigProvider: (DungeonConfig) -> DungeonConfig = { it }` read in `resolveShrineRest` and `resolveTrapHazard`.
  - `RpgCombatCoordinator.kt` (`582` lines): defaulted `effectiveCombatConfigProvider: (CombatConfig) -> CombatConfig = { it }` read in `performAction`, `evaluatePermadeathDeadline`, and `startEncounterInternal`.
- **DI & Route Assembly (keeping `JourneyScreen.kt` untouched):**
  - `HabitatAppContainer.kt` (`444` lines): instantiates `synergyHookBridge`, passes its `effective*Config` refs into the 4 coordinators, and binds them to `habitatSynergyCoordinator` in `init {}` after construction.
  - `HabitatWave12CRoutes.kt` (`392` lines): forwards `liveHooksWired = container.synergyHookBridge.isBound` to `SynergyDiscoveryScreen` and adds `ProvideCanonicalSkillTreeBinding` collecting `rpgSkillTreeCoordinator.snapshot` + `onboardingCoordinator.state` with double-tap guard and exhaustive `SkillUnlockResult` inline + snackbar feedback.
  - `HabitatNavigationHost.kt` (`1,198` lines): wraps `JourneyScreen(...)` in `ProvideCanonicalSkillTreeBinding(...)`.
- **Honest Status Copy & Canonical Skill Tree UI Separation:**
  - `SkillTreeScreen.kt` (`604` lines): adds `CanonicalSkillTreeBinding` / `LocalCanonicalSkillTreeBinding`, keeps legacy collapsible 3-branch Room unlock section strictly separate, surfaces inline + snackbar feedback and busy guards, and colors `"Live —"` vs. pending notes distinctly.
  - `SynergyBoardMapper.kt` (`148` lines) & `SynergyDiscoveryScreen.kt` (`178` lines): add `LIVE_HOOK_NOTICE` gated on `liveHooksWired = false` default while keeping advisory-only and manual-proof disclaimers intact.
  - `SkillTreeCanvasLayout.kt` (`352` lines): reports `ankiMasteryTag` and `financeDividendTag` as live only when `liveHooksWired == true`, while keeping `studyProofMasteryTag` explicitly marked `PENDING_CONSUMER_MASTERY_NOTICE` (unconsumed in `SynergyLiveEvaluator.kt`). `revealFullMapForScout` also remains unconsumed by map canvases.
- **Tests (`+1` added, assertions expanded):** `SynergyBoardMapperTest.kt` (`+1` live-hook/disclaimer test) and `SkillTreeCanvasLayoutTest.kt` (per-tag `liveHooksWired = false/true` assertions).
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (**Appendix AC**), and ADR-0002.

## [Unreleased] — Wave 12G (Pixel Dungeon Canvas, Stone-Brick Frame, Wipe & Zoom-Out Map)

Upgraded `DungeonMapCanvas.kt` (`395` lines, preserving exact public signatures of `DungeonMapCanvas` and `DungeonMiniPathBar` so `JourneyScreen.kt` stays untouched at `1,108` lines) into a dual-mode pixel-art experience: deterministic `11×9` stone-brick framed `ROOM_VIEW` with blocky `<= 450 ms` midpoint-swapping wipe transitions and zoomable/pannable `FLOOR_MAP_OVERVIEW` with strict `TILE_FOG_SHROUD` fog-of-war. Zero edits to any of the `14` frozen Phase 1–4 files or `9` untouched UI/shell files, Room frozen at **v6 (`6.json`)**, manifest at **`16`** `<uses-permission>`, zero new third-party dependencies, and **`408/408`** unit tests passing (`+13` new Wave 12G tests).

### Added
- **Pure-Kotlin Specs (`core/ui/rpg/pixel/`):** `PixelDungeonRoomLayout.kt` (`345` lines — FNV-1a 64-bit deterministic `11×9` room generator, stone-brick autotile perimeter, door sockets, flanking torches, all `8` canonical `DungeonNodeType` active/cleared layouts, `validateRoomLayout`), `PixelRoomTransitionSpec.kt` (`126` lines — `<= 450 ms` blocky `CHECKER_BAND` & `HORIZONTAL_SHUTTER` wipe with `100%` midpoint coverage and reduced-motion collapse), `DungeonZoomMapSpec.kt` (`124` lines — `ROOM_VIEW <-> FLOOR_MAP_OVERVIEW`, zoom/pan clamp, strict fog-of-war classifier, `>= 48.dp` hit-testing, legacy-to-canonical `DungeonNodeType` bridge).
- **Nearest-Neighbor Zero-`onDraw`-Allocation Views (`feature/rpg/pixel/`):** `PixelDungeonRoomCanvas.kt` (`372` lines), `PixelRoomWipeOverlay.kt` (`71` lines), `PixelFloorMapCanvas.kt` (`418` lines).
- **Pure-JVM Unit Tests (`+13` tests):** `PixelDungeonRoomLayoutTest.kt` (`149` lines, `4` tests), `PixelRoomTransitionSpecTest.kt` (`63` lines, `4` tests), `DungeonZoomMapSpecTest.kt` (`88` lines, `5` tests).

### Changed
- `feature/rpg/DungeonMapCanvas.kt` (`549 -> 395` lines): hosts `ROOM_VIEW` / `FLOOR_MAP_OVERVIEW` toggle + `Reset` controls (`>= 48.dp`), midpoint-swapping wipe on node transitions, and `0 ms` reduced-motion snaps while preserving `DungeonMiniPathBar` verbatim.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Wave `12G [x]` + **Appendix AB**), and ADR-0002.

## [Unreleased] — Wave 12F (Original Indexed Pixel Art & Sprite Pipeline)

Delivered a 100% original, IP-clean 4bpp indexed pixel-art pipeline (`core/ui/rpg/pixel/` + `feature/rpg/pixel/`) ready for Wave 12G's dungeon canvas, stone-brick frame, wipe, and zoom-out map. Zero binary PNG assets, zero third-party dependencies, zero edits to any of the `14` frozen Phase 1–4 files or `9` untouched UI/shell files, Room frozen at **v6 (`6.json`)**, manifest at **`16`** `<uses-permission>`, and **`395/395`** unit tests passing (`+13` new Wave 12F tests).

### Added
- **Pure-Kotlin Sprite Codec & Autotile (`core/ui/rpg/pixel/`):** `PixelSpriteModels.kt` (`315` lines — 4bpp `PixelPalette`, `PixelSpriteFrame`, hex-nibble `decodeIndexedGrid`, `flipHorizontal` involution, reduced-motion-safe `resolveFrameIndex`, integer-only `PixelScaleMath`, 4-bit `DungeonWallAutotile` covering all `16` cardinal masks + `computeBrickFrameBitmask`). Zero `android.*` imports, zero non-deterministic generators, zero clock reads.
- **Original Palettes & Atlas (`core/ui/rpg/pixel/`):** `HabitatPixelPalettes.kt` (`168` lines — `9` cohesive `<= 16`-color palettes harmonized with `TownSunlightHex` / `TorchstoneCavernHex`), `HabitatPixelSpriteTiles.kt` (`902` lines), `HabitatPixelSpriteAtlas.kt` (`552` lines — `36` handcrafted `16×16` sprites / `48` frames covering Hero walk loops, dungeon tiles & brick frame, interactive props, canonical entity/boss tokens, and item icons, mapped cleanly to `DungeonNodeType`, `EnemyKind`, `BossTier`, `ShopItemKind`, and `RelicSlotCategory`).
- **LRU Nearest-Neighbor Renderer (`feature/rpg/pixel/`):** `PixelSpriteCache.kt` (`140` lines — thread-safe bounded `LinkedHashMap` capped at `MAX_CACHED_BITMAPS = 128`), `PixelSpriteComposables.kt` (`257` lines — `FilterQuality.None` integer-snapped `PixelSpriteImage`, reduced-motion frame-0-freezing `AnimatedPixelSprite`, and preview-ready `PixelSpriteAtlasPreview`).
- **Pure-JVM Unit Tests (`+13` tests):** `PixelSpriteCodecTest.kt` (`109` lines, `8` tests), `HabitatPixelSpriteAtlasTest.kt` (`85` lines, `5` tests).
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Wave `12F [x]` + **Appendix AA**), and ADR-0002.

## [Unreleased] — Wave 12E (Shop, Forging, Fair-Play Gambling Animations & Wrapped Story UI)

Delivered deterministic `TOWN_SUNLIGHT` Shop/Forge feedback visuals, strictly outcome-first fair-play animations across all `5` virtual gambling modes (`<= 900 ms`, uniform cubic-out deceleration, zero near-miss rigging, zero Loss-Disguised-As-Win celebration, zero auto-spin), and polished Weekly 7-stat / Yearly 14-page Wrapped story visuals with a poster-framed sanitized Share-Card preview. All `14` frozen Phase 1–4 files plus `MainActivity.kt` (`317`), `HabitatNavigationHost.kt` (`1,192`), `JourneyScreen.kt` (`1,108`), `CombatArenaScreen.kt` (`404`), `SkillTreeScreen.kt` (`555`), Room **v6 (`6.json`)**, and `AndroidManifest.xml` (**`16`** `<uses-permission>`) remain 100% untouched; zero new third-party dependencies; **`382/382`** unit tests passing (`+15` new Wave 12E tests).

### Added
- **Pure-Kotlin Motion Specs (`core/ui/`):** `ShopForgeMotionSpec.kt` (`456` lines — FNV-1a 64-bit sparks capped at `28`, forge/purchase/equip timelines, reduced-motion collapse), `GamblingAnimationSpec.kt` (`283` lines — outcome-first playback, monotonic cubic-out curve, `MAX_ROUND_ANIM_MS = 900L`, strict anti-LDW tone classification, dead-center wheel wedges for all `5` modes), `WrappedStoryMotionSpec.kt` (`132` lines — overflow-safe exact-`Long` count-up, `14`-page progress segments, decimal/money parser skip, `isSafeToShare` accessibility summary guard).
- **GPU-Only Zero-`onDraw`-Allocation Views:** `ShopForgeEffects.kt` (`305` lines), `GamblingMotionViews.kt` (`392` lines), `WrappedStoryVisuals.kt` (`329` lines).
- **Pure-JVM Unit Tests (`+15` tests):** `ShopForgeMotionSpecTest.kt` (`126` lines), `GamblingAnimationSpecTest.kt` (`104` lines), `WrappedStoryMotionSpecTest.kt` (`94` lines).

### Changed
- `ShopAndForgeScreen.kt` (`421` lines): wired `ForgeAnvilImpactStage`, `ShopReceiptBanner`, double-tap busy guard, and `LiveRegionMode.Polite` announcements using defaulted optional parameters.
- `GamblingFairPlayScreen.kt` (`377` lines): wired `GamblingSettledStageCard` with `RESOLVING` control locking, calm matte `LOSS_MATTE` presentation, and instant snap under reduced motion.
- `WrappedViewerScreen.kt` (`416` lines): added 14-segment top story progress bar, exact-`Long` count-up & reveal bars, and poster-framed `WrappedSharePosterCard` inside `HabitatSheetFrame`.
- `HabitatWave12CRoutes.kt` (`324` lines): passed UI-local monotonic settled-outcome events from existing `rpgShopCoordinator` / `rpgGamblingCoordinator` calls without editing any coordinator.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Wave `12E [x]` + Appendix Z), and ADR-0002.

## [Unreleased] — Wave 12D (Stipple Bosses & 5-Branch Skill Tree Canvas)

Delivered 100% original procedural stipple boss portraits (`TORCHSTONE_CAVERN` mood) and an interactive 5-branch radial Skill Tree Canvas (`TOWN_SUNLIGHT` mood) with zero allocations inside `onDraw`, cross-runtime FNV-1a 64-bit deterministic seeding, strict dot-budget caps (`<= 520` portrait / `<= 160` thumbnail), accessible `Canvas`/`List` toggling, `>= 48.dp` zoomed-out node hit targeting, and `HabitatSheetFrame` node inspection with honest mastery-tag hook notices. All `14` frozen Phase 1–4 files, `MainActivity.kt` (`317`), `HabitatNavigationHost.kt` (`1,192`), `JourneyScreen.kt` (`1,108`), Room **v6 (`6.json`)**, and `AndroidManifest.xml` (**`16`** `<uses-permission>`) remain 100% untouched; zero new third-party dependencies; **`367/367`** unit tests passing (`+10` new Wave 12D tests).

### Added
- **Pure-Kotlin Procedural Generators & Layouts (`core/ui/rpg/`):** `StippleBossGenerator.kt` (`486` lines — FNV-1a 64-bit seeding, 6 geometric archetypes, 5 visual states, `MAX_PORTRAIT_DOTS = 520`, `MAX_THUMBNAIL_DOTS = 160`), `SkillTreeCanvasLayout.kt` (`339` lines — canonical Wave 10E 5-branch `25`-node radial hub layout, `fitTransform`, `clampTransform`, `>= 48.dp`-safe `findNodeAt`, `pendingHookNotesFor`). Zero `android.*` imports, zero unseeded RNG, zero wall-clock calls.
- **Procedural Compose Canvases (`feature/rpg/`):** `StippleBossCanvas.kt` (`291` lines — precomputed dots/rings/reusable `Path` inside `TorchstoneCavernPalette`, TalkBack semantics, reduced-motion-safe ambient pulse + `habitatHitImpact`), `SkillTreeGraphCanvas.kt` (`401` lines — pre-measured branch headers, dashed locked edges, diamond capstone double-rings, pinch/pan + Reset View + double-tap reset, reduced-motion-safe unlockable pulse).
- **Pure-JVM Unit Tests (`+10` tests):** `StippleBossGeneratorTest.kt` (`108` lines), `SkillTreeCanvasLayoutTest.kt` (`113` lines).

### Changed
- `CombatArenaScreen.kt` (`404` lines): wired `StippleBossCanvas` hero portrait (active combat) and compact/medium thumbnails (active roster boss card) reflecting exact `LOCKED`/`ACTIVE`/`LOW_HP`/`DEFEATED`/`DOWNED_RECOVERY` states.
- `SkillTreeScreen.kt` (`555` lines): upgraded primary view to the canonical Wave 10E 5-branch DAG (`25` nodes) with explicit `>= 48.dp` `Canvas`/`List` toggle, `ModalBottomSheet` + `HabitatSheetFrame` node inspector (prerequisites checklist, exact cost `tnum`, honest pending-hook notices), and a collapsible legacy 3-branch Room unlock section for zero-breakage compatibility.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Wave `12D [x]` + Appendix Y), and ADR-0002.

## [Unreleased] — Wave 12C (Two-Mood RPG, Wrapped, Gambling & Synergy UI)

Delivered the Two-Mood RPG experience (`TOWN_SUNLIGHT` for Journey/Shop/Forge/Relics/Skill Tree; `TORCHSTONE_CAVERN` for Dungeon Map/Boss Arena/Combat/Run Recap), Weekly 7-stat & Yearly 14-page Wrapped viewer, strictly opt-in fair-play Gambling UI, and read-only Synergy Discovery infographic board without modifying any of the `14` frozen Phase 1–4 files, `MainActivity.kt` (`317`), or wiring the `4` optional Wave 11 coordinator injection lambdas. Added pure-Kotlin display/safety mappers under `core/ui/{rpg,wrapped,gambling,synergy}/` (zero `android.*`), fixed `RunRecapCard.kt` to use exact `Long` minor units instead of `Double`, extracted thin route adapters into `HabitatWave12CRoutes.kt` (`223` lines) so `HabitatNavigationHost.kt` stayed compact at `1,192` lines, and parked `6` Wave 12C auto-hide route keys cleanly in `RpgMoodAndScreenMapper.WAVE_12C_AUTO_HIDE_ROUTES`. Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); zero new dependencies; `legacy_theme_files=42`; **`357/357`** unit tests passing (`+11` new Wave 12C tests).

### Added
- **Pure-Kotlin Display & Safety Mappers (`core/ui/`):** `RpgMoodAndScreenMapper.kt` (`150` lines), `WrappedViewerStateMapper.kt` (`143` lines), `GamblingUiGuardMapper.kt` (`111` lines), `SynergyBoardMapper.kt` (`142` lines) — zero `android.*`, zero copyrighted IP, exact integer basis-point RTP formatting, honest `UNWIRED_HOOK_NOTICE` disclosures for the `4` parked Wave 11 hooks.
- **Two-Mood RPG Screens (`feature/rpg/`):** `ShopAndForgeScreen.kt` (`406` lines, `TOWN_SUNLIGHT` Shop/Forge/Relics tabs, `HabitatLazyThumbCta`, `HabitatSheetFrame` confirmations), `CombatArenaScreen.kt` (`360` lines, `TORCHSTONE_CAVERN` Boss Roster/Arena & Active Combat, elemental intent chips, `Modifier.habitatHitImpact`, 48h downed recovery notice, `HabitatStoppingCueBanner`).
- **Wrapped, Gambling & Synergy Screens:** `WrappedViewerScreen.kt` (`396` lines, Weekly 7-stat feed + Yearly 14-page `HorizontalPager`, reduced-motion instant snap, `isSafeToShare` preview sheet), `GamblingFairPlayScreen.kt` (`359` lines, neutral `OPTED_OUT` gate when disabled, `applyMultipliers = false` banner, single-round stepper, crash-safe Blackjack `Hit`/`Stand`, `HabitatSheetFrame` confirm for `BUM_TIME_MINUTES`, 24h non-shortenable self-exclusion pause), `SynergyDiscoveryScreen.kt` (`175` lines, `discoveredCount / 7`, advisory cards, sanitized 7-card list, manual refresh trigger).
- **Thin Route Adapters:** `HabitatWave12CRoutes.kt` (`223` lines).
- **Unit Tests (`+11` tests):** `RpgMoodAndScreenMapperTest.kt` (`76` lines), `WrappedViewerStateMapperTest.kt` (`120` lines), `GamblingUiGuardMapperTest.kt` (`96` lines), `SynergyBoardMapperTest.kt` (`64` lines).

### Changed
- `RunRecapCard.kt` (`195` lines): wrapped in `HabitatRpgMoodSurface(TORCHSTONE_CAVERN)`, switched to `HabitatSectionCard`, replaced `egpSpentToday: Double` with exact `egpSpentTodayMinor: Long` via `WrappedPrivacySanitizer.formatMinorUnitsCompact`, neutralized legacy game-title comment.
- `DungeonMapCanvas.kt` (`549` lines): applied `TorchstoneCavernPalette` stone, torch-gold, and emissive node accents (`ember`, `frost`, `arcane`, `verdant`, `shield`).
- `SkillTreeScreen.kt` (`548` lines): upgraded summary header to `TownSunlightPalette` + single-level `HabitatSectionCard`.
- `JourneyScreen.kt` (`1,108` lines): added defaulted optional Wave 12C parameters, neutral `MODULE_DISABLED` state, `TOWN_SUNLIGHT` hero summary with honest synergy buff pills & quick links, `TORCHSTONE_CAVERN` dungeon/boss cards, and `Modifier.habitatHitImpact`.
- `HabitatNavigationHost.kt` (`1,192` lines): wired all 5 Wave 12C routes, auto-hide via `RpgMoodAndScreenMapper.shouldAutoHideChrome(routeKey)`, `rpgCoreSnapshot` collection, and top-level nav reset.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Wave `12C [x]` + Appendix X), and ADR-0002.

## [Unreleased] — Wave 12B (Adaptive Navigation Shell & Core Screens Migration)

Adopted Wave 12A's adaptive shell and ethical UX primitives across the live app shell (`MainActivity.kt`, `HabitatNavigationHost.kt`) and core productivity/spoke screens (`TodayScreen.kt`, `TasksScreen.kt`, `StandaloneSpokeScreens.kt`, `HubSlice4Sections.kt`) without modifying any Phase 1–4 domain engine, data store, coordinator, `HabitatDevLabController.kt`, or `feature/rpg/*` file (`4` files untouched). Added pure-Kotlin shell navigation and Paved-Path next-action resolvers under `core/ui/shell/` (`HabitatShellNavMapper.kt`, `HabitatHomeNextActionResolver.kt`), enforced auto-hide chrome on overlays/deep focus, pinned `TODAY` & `HUB` in Compact floating nav (`3..4` tabs, hard `3..5`, Gambling strictly hidden when `gamblingEnabled == false`), reduced motion propagation via `LocalReducedMotion`, single-level `HabitatSectionCard` surfaces (removing nested `INFLOW`/`OUTFLOW` cards), privacy-safe merchant-free integer-only (`Long`) Finance display, `HabitatSheetFrame` wrapping for `FinanceDryRunSheet`, and read-only Synergy advisories on `TodayScreen` (`VOICE_TO_PROOF_PIPELINE` stays manual review only). Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); zero new dependencies; **`346/346`** unit tests passing.

### Added
- **Pure-Kotlin Shell & Action Resolvers (`core/ui/shell/`):** `HabitatShellNavMapper.kt` (`143` lines), `HabitatHomeNextActionResolver.kt` (`112` lines) — zero `android.*`, zero floating-point money formatting.
- **Unit Tests:** `HabitatShellNavMapperTest` (`6` tests, `176` lines), `HabitatHomeNextActionResolverTest` (`4` tests, `142` lines).

### Changed
- `MainActivity.kt` (`317` lines): propagated `LocalReducedMotion` from `uiConfig.simpleMode || uiConfig.motionScale <= 0.01f`.
- `HabitatAdaptiveLayout.kt` (`126` lines): added optional `containerColor` parameter so `HabitatLiquidBackground` shows through `HabitatAdaptiveScaffold`.
- `HabitatNavigationHost.kt` (`1,121` lines): migrated onto `HabitatAdaptiveScaffold` + `HabitatWideNavigationRail` (`Medium`/`Expanded`) + `HabitatFloatingNavBar` (`Compact`, auto-hiding on `AUTO_HIDE_ROUTE_KEYS` / active deep focus), `0.35f` swipe-back parallax (`tween(0)` when reduced motion is active), and read-only Synergy/Gambling snapshot binding.
- `TodayScreen.kt` (`549` lines): added read-only Synergy advisory card, `HabitatStoppingCueBanner` (daily Time Bank cap), Paved-Path `HabitatLazyThumbCta`, `HabitatSectionCard`, and `HabitatEmptyStateCard(FirstRunEmpty)`.
- `TasksScreen.kt` (`252` lines): added live search/filter input distinguishing `FirstRunEmpty` vs. `SearchNoResults` via `HabitatEmptyStateCard`.
- `StandaloneSpokeScreens.kt` (`212` lines): replaced `EnableModuleCallout` with `HabitatEmptyStateCard(DataStatusEmpty(WrappedDataStatus.MODULE_DISABLED, ...))`.
- `HubSlice4Sections.kt` (`460` lines): removed double-nested `INFLOW`/`OUTFLOW` boxes, replaced raw `merchantOrCounterparty` strings with privacy-safe generic source/direction labels + integer-only `Long` formatting, and wrapped `FinanceDryRunSheet` in `HabitatSheetFrame`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Wave `12B [x]` + Appendix W), and ADR-0002.

## [Unreleased] — Wave 12A (Design System & Adaptive Shell Foundations)

Pure Compose Material 3 Expressive design system foundations layered cleanly under `core/design/theme/` (`HabitatColorTokens.kt`, `HabitatShapeAndSpacing.kt`, `HabitatExpressiveMotion.kt`, `HabitatDesignRules.kt`) and `core/design/components/` (`HabitatSurfaces.kt`, `HabitatPrimaryCta.kt`, `HabitatEmptyState.kt`, `HabitatStoppingCue.kt`, `HabitatFloatingNavBar.kt`, `HabitatAdaptiveLayout.kt`, `HabitatSheetFrame.kt`) without modifying any Phase 1–4 engine, coordinator, `HabitatDevLabController.kt`, `MainActivity.kt`, `HabitatNavigationHost.kt`, or `feature/rpg/*` file. Delivers WCAG AA-verified (`>= 5.90:1` across all pairings) Light/Dark core schemes plus two-mood RPG palettes (`TownSunlight` / `TorchstoneCavern`), `4/8/12/16/20/24/32 dp` spacing & `>= 48 dp` touch-target tokens, GPU-only spring motion & `LocalReducedMotion` fallbacks, anti-nested-card hygiene, ethical Lazy-Thumb / Empty-State / Stopping-Cue primitives, opt-in-gated `3..5`-tab `HabitatFloatingNavBar` with auto-hide & quick-action slot, `BoxWithConstraints`-based phone/tablet `HabitatAdaptiveScaffold`, and `HabitatSheetFrame`. Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); zero new dependencies; **`336/336`** unit tests passing.

### Added
- **Theme Tokens & Rules (`core/design/theme/`):** `HabitatColorTokens.kt` (`299`), `HabitatShapeAndSpacing.kt` (`92`), `HabitatExpressiveMotion.kt` (`188`), `HabitatDesignRules.kt` (`152`).
- **UI & Shell Primitives (`core/design/components/`):** `HabitatSurfaces.kt` (`190`), `HabitatPrimaryCta.kt` (`125`), `HabitatEmptyState.kt` (`161`), `HabitatStoppingCue.kt` (`122`), `HabitatFloatingNavBar.kt` (`233`), `HabitatAdaptiveLayout.kt` (`124`), `HabitatSheetFrame.kt` (`149`).
- **Unit Tests:** `HabitatColorTokensTest` (`4` tests), `HabitatFloatingNavRulesTest` (`4` tests), `HabitatEmptyStateRulesTest` (`1` test).

### Changed
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Wave `12A [x]` + Appendix V), and ADR-0002.

## [Unreleased] — Wave 11 (Cross-Module Synergy Glue)

Pure-Kotlin cross-module synergy engine (`core/domain/synergy/`: `SynergyRuntimeModels.kt`, `SynergyCatalog.kt`, `SynergyLiveEvaluator.kt`, reusing Slice 1C `SynergyId` and `SynergyRegistry` verbatim) covering all 7 synergies with dual-endpoint `HabitatModuleId` gating, 1-hop loop-safe `HabitatEventBus` orchestration (`"synergy:<synergyId>:<sourceEventKey>"` bounded FIFO `500` ring, ignoring self-emitted events), anti-compound pure modifier composition (`Wave11CombinedCeilings`, never mutating base configs), `WrappedPrivacySanitizer`-sanitized 7-card infographics, zero gambling coupling (`applyMultipliers = false`), zero Friction/Curbox lock bypass (`EXAM_WEEK_AUTO_LOCKDOWN` tightening/advisory only, `VOICE_TO_PROOF_PIPELINE` strictly `autoApproved = false`), isolated `habitat_synergy` DataStore, process-scoped `HabitatSynergyCoordinator`, additive `EventSource.SYNERGY` / `HabitatEvent.SynergyTriggered`, optional `synergyState: SynergyBackupDto? = null` (`schemaVersion = 1` preserved, zero poison keys), and thin Dev Lab delegations. `feature/rpg/*` UI and all protected/prior coordinators untouched; Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`327/327`** unit tests passing.

### Added
- **Pure-Kotlin Synergy Runtime (`core/domain/synergy/`):** `SynergyRuntimeModels.kt` (`223` lines), `SynergyCatalog.kt` (`86` lines), and `SynergyLiveEvaluator.kt` (`553` lines) — zero `android.*`, zero wall-clock calls, zero `org.json`, zero unseeded `Random`.
- **Persistence & Coordinator (`core/data/synergy/`):** `SynergyPreferencesStore.kt` (`60` lines), `DataStoreSynergyPreferencesStore.kt` (`190` lines, `habitat_synergy` DataStore with FIFO `50`/`500`/`25` bounds and in-memory synthetic isolation), and `HabitatSynergyCoordinator.kt` (`675` lines).
- **Unit Tests:** Expanded `SynergyEngineTest` (`+6` Wave 11 tests), added `HabitatSynergyCoordinatorTest` (`3` tests), and added `exportThenImport_wave11SynergyStateRoundTripsAndStripsSynthetic` to `BackupCodecTest`.

### Changed
- `HabitatEvent.kt`: added `EventSource.SYNERGY` and `HabitatEvent.SynergyTriggered`.
- `HabitatBackupDto.kt`: added optional `synergyState: SynergyBackupDto? = null` (`schemaVersion = 1` preserved; `cinemaPassTokenEligible` omitted to avoid poison-key term `"token"`).
- `HabitatAppContainer.kt` & `HabitatDevLabController.kt`: wired `synergyPreferencesStore` and `habitatSynergyCoordinator` (zero `rpgGamblingCoordinator` reference), added `simulateSynergyEvaluation`, `simulateVoiceToProofDraft`, `simulateExamWeekLockdown`, and `synergyCleared` cleanup in `resetSyntheticDevData()`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix U), and ADR-0002.

## [Unreleased] — Wave 10H (Weekly 7-Stat & Yearly 14-Page Wrapped — Final Phase 3 Wave)

Pure-Kotlin on-device read-only Wrapped aggregator (`core/domain/rpg/wrapped/`: `WrappedModels.kt`, `WrappedPrivacySanitizer.kt`, `WrappedEngine.kt`) producing exact 7-stat Weekly summaries and 14-page Yearly Wrapped reports with zero fabrication (`NO_DATA`, `MODULE_DISABLED`, `OPTED_OUT`), strict `STAKE_LOCK`/`STAKE_WIN`/`STAKE_LOSS` exclusion from focus and Time Bank totals, merchant-free integer-only (`Long`) Finance aggregation, deterministic archetypes (`"Fresh Chapter"` when sparse), SHA-256 `computeContentDiffKey` deduplication, isolated `habitat_rpg_wrapped` DataStore (`12`-week FIFO archive), read-only `RpgWrappedCoordinator`, additive `HabitatEvent.WrappedGenerated`, optional `rpgWrappedState` backup field (`schemaVersion = 1` preserved), and thin Dev Lab delegations. `feature/rpg/*` UI and all prior coordinators untouched; Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`317/317`** unit tests passing.

### Added
- **Pure-Kotlin Wrapped Domain (`core/domain/rpg/wrapped/`):** `WrappedModels.kt`, `WrappedPrivacySanitizer.kt` (strips BiDi/control/HTML, redacts API keys, Bearer tokens, emails, URLs, paths, IBANs, card tails/groups, grouped phones, and 5+ digit runs while preserving `"420 min"`, `"1,250.50 EGP"`, `"2026"`), and `WrappedEngine.kt` (zero `android.*`, zero `Double`/`Float`, zero unseeded `Random`, zero wall-clock calls).
- **Persistence & Coordinator (`core/data/rpg/`):** `WrappedPreferencesStore.kt`, `DataStoreWrappedPreferencesStore.kt` (`habitat_rpg_wrapped` DataStore with `12`-week FIFO cap and in-memory synthetic isolation), and strictly read-only `RpgWrappedCoordinator.kt`.
- **Unit Tests:** `WrappedEngineTest` (`5` tests), `WrappedPrivacySanitizerTest` (`4` tests), `RpgWrappedCoordinatorTest` (`3` tests), and `BackupCodecTest` (`rpgWrappedState` round-trip + legacy v1 null default).

### Changed
- `HabitatEvent.kt`: added `HabitatEvent.WrappedGenerated`.
- `HabitatBackupDto.kt`: added optional defaulted `rpgWrappedState: RpgWrappedBackupDto? = null` (`schemaVersion = 1` preserved).
- `HabitatAppContainer.kt` & `HabitatDevLabController.kt`: wired `wrappedPreferencesStore` and `rpgWrappedCoordinator`, added `simulateWeeklyWrapped` and `simulateYearlyWrapped`, and added `wrappedCleared` cleanup in `resetSyntheticDevData()`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix T), and ADR-0002.

## [Unreleased] — Wave 10G (Isolated Virtual Gambling — 5 Modes)

Pure-Kotlin 5-mode fair deterministic virtual gambling engine (`core/domain/rpg/gambling/`: `GamblingModels.kt`, `GamblingModeCatalog.kt`, `GamblingEngine.kt`: `COIN_FLIP`, `DICE_OVER_UNDER`, `HIGH_LOW_CARD`, `LOOT_WHEEL`, `BLACKJACK`), transparent published RTPs (`0.960..0.985`), `gamblingEnabled = false` opt-in default, daily wager/round/net-loss/cooldown caps + non-shortenable self-exclusion pause, strict dual-currency isolation (`RPG_GOLD` when RPG ON, `BUM_TIME_MINUTES` when RPG OFF), mandatory `applyMultipliers = false` anti-exploit exclusion, debit-before-settle atomicity with crash-safe persisted Blackjack hand, isolated `habitat_rpg_gambling` DataStore, process-scoped `RpgGamblingCoordinator`, reused `HabitatEvent.GambleResolved` event, additive `GAMBLING_WAGER` / `GAMBLING_PAYOUT` ledger types, optional `rpgGamblingState` backup field (`schemaVersion = 1` preserved, stricter pause retained), and thin Dev Lab delegations. `feature/rpg/*` UI and all prior coordinators untouched; Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`304/304`** unit tests passing.

### Added
- **Pure-Kotlin Gambling Domain (`core/domain/rpg/gambling/`):** `GamblingModels.kt`, `GamblingModeCatalog.kt` (`5` modes, 100-weight wheel, exact EV `0.960`), and `GamblingEngine.kt` (seeded deterministic RNG, overshoot-preventing daily loss cap, soft-Ace Blackjack with dealer stand-on-17 & `3:2` natural).
- **Persistence & Coordinator (`core/data/rpg/`):** `GamblingPreferencesStore.kt`, `DataStoreGamblingPreferencesStore.kt` (`habitat_rpg_gambling` DataStore with `50`-entry history, `500`-key seen-request ring, and in-memory synthetic isolation), and `RpgGamblingCoordinator.kt`.
- **Unit Tests:** `GamblingMathAndModesTest` (`7` tests including 10k-spin Monte Carlo RTP check), `GamblingSafetyGuardrailsTest` (`2` tests), `RpgGamblingCoordinatorTest` (`3` tests), and `BackupCodecTest` (`rpgGamblingState` round-trip + legacy v1 null default).

### Changed
- `RpgCoreModels.kt`: added `RpgLedgerEntryType.GAMBLING_WAGER` and `GAMBLING_PAYOUT`.
- `HabitatBackupDto.kt`: added optional defaulted `rpgGamblingState: RpgGamblingBackupDto? = null` (`schemaVersion = 1` preserved).
- `HabitatAppContainer.kt` & `HabitatDevLabController.kt`: wired `gamblingPreferencesStore` and `rpgGamblingCoordinator`, added 3 thin delegations (`simulateGamblingRound`, `simulateBlackjackHand`, `simulateGamblingSafetyCapCheck`), and added `gamblingCleared` cleanup in `resetSyntheticDevData()`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix S), and ADR-0002.

## [Unreleased] — Wave 10F (Shop, Relic Shards, Chests & Forging)

Pure-Kotlin shop economy, consumable effects, deterministic treasure chests, 9-relic catalog, Tier `1..3` directed/mystery forging with `50%` Tier-3 auto-salvage, 3-slot equipped relic cap, monotonic combat shard watermark sync, and combined anti-compound modifier stacking (`core/domain/rpg/shop/`: `ShopAndRelicModels.kt`, `DefaultShopAndRelicCatalog.kt`, `ShopAndRelicEngine.kt`), isolated `habitat_rpg_shop` DataStore, process-scoped `RpgShopCoordinator` (strict `RPG_ENGINE` opt-in gate, zero Bum Time purchases, atomic debit-before-grant via `RpgLedgerEntryType.SHOP_PURCHASE`), reused `RelicShardEarned` / `RelicForged` + additive `ShopItemPurchased` / `ChestClaimed` events, optional `rpgShopState` backup field (`schemaVersion = 1` preserved), and thin Dev Lab delegations. `feature/rpg/*` UI and all prior coordinators untouched; Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`291/291`** unit tests passing.

### Added
- **Pure-Kotlin Shop & Relic Domain (`core/domain/rpg/shop/`):** `ShopAndRelicModels.kt`, `DefaultShopAndRelicCatalog.kt` (`6` original shop items + `9` forgeable relics across `COMMON`/`RARE`/`EPIC`), and `ShopAndRelicEngine.kt` (seeded chest loot, shard watermark sync, directed/mystery forge + salvage, consumable guards, and combined anti-compound safety clamps).
- **Persistence & Coordinator (`core/data/rpg/`):** `ShopPreferencesStore.kt`, `DataStoreShopPreferencesStore.kt` (`habitat_rpg_shop` DataStore with bounded `500`-entry chest ref ring and in-memory synthetic isolation), and `RpgShopCoordinator.kt` (read-only `CombatPreferencesStore.state` watermark sync + `RpgSkillTreeCoordinator.snapshot` composition).
- **Unit Tests:** `ShopAndRelicEngineTest` (`6` tests), `RpgShopCoordinatorTest` (`3` tests), and `BackupCodecTest` (`rpgShopState` round-trip + legacy v1 null default).

### Changed
- `RpgCoreModels.kt`: added `RpgLedgerEntryType.SHOP_PURCHASE` for clean shop debit ledger auditing.
- `HabitatEvent.kt`: reused `RelicShardEarned` / `RelicForged` verbatim and added minimal `ShopItemPurchased` and `ChestClaimed` events.
- `HabitatBackupDto.kt`: added optional defaulted `rpgShopState: RpgShopBackupDto? = null` (`schemaVersion = 1` preserved).
- `HabitatAppContainer.kt` & `HabitatDevLabController.kt`: wired `shopPreferencesStore` and `rpgShopCoordinator`, added 4 thin delegations (`simulateShopBuyItem`, `simulateChestClaim`, `simulateRelicForge`, `simulateRelicEquipToggle`), and added `shopCleared` cleanup in `resetSyntheticDevData()`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix R), and ADR-0002.

## [Unreleased] — Wave 10E (5-Branch Skill Tree DAG)

Pure-Kotlin 25-node 5-branch Skill Tree DAG (`core/domain/rpg/skills/`: `SkillTreeModels.kt`, `DefaultSkillTreeCatalog.kt`, `SkillTreeEngine.kt`) with `ALL`/`ANY` diamond prerequisite gating, Kahn topological cycle validator, `1 SP/level` progression, capped anti-compound `RpgSkillModifierSnapshot.applyTo*Config(base)` helpers (never mutating external base configs, penalty floor `>= 0.50`, zero Friction/Curbox/Time Bank bypass), `revealFullMapForScout` + mastery synergy tags, atomic `50 Gold` respec (`RpgLedgerEntryType.SKILL_RESPEC`), isolated `habitat_rpg_skills` DataStore, process-scoped `RpgSkillTreeCoordinator` (strict `RPG_ENGINE` opt-in gate), additive `SkillNodeUnlocked` / `SkillTreeRespecced` events, optional `rpgSkillTreeState` backup field (`schemaVersion = 1` preserved), and thin Dev Lab delegations. `feature/rpg/*` UI and all prior coordinators untouched; Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`281/281`** unit tests passing.

### Added
- **Pure-Kotlin Skill Tree Domain (`core/domain/rpg/skills/`):** `SkillTreeModels.kt`, `DefaultSkillTreeCatalog.kt` (`FOCUS_STUDY`, `ANKI_RECALL`, `FITNESS_RECOVERY`, `DISCIPLINE_FINANCE`, `DUNGEON_TACTICS` — 5 × 5 diamond DAG, `6 SP`/branch, `30 SP` total), and `SkillTreeEngine.kt`.
- **Persistence & Coordinator (`core/data/rpg/`):** `SkillTreePreferencesStore.kt`, `DataStoreSkillTreePreferencesStore.kt` (`habitat_rpg_skills` DataStore with in-memory synthetic isolation), and `RpgSkillTreeCoordinator.kt`.
- **Unit Tests:** `SkillTreeEngineTest` (7 tests), `RpgSkillTreeCoordinatorTest` (2 tests), and `BackupCodecTest` (`rpgSkillTreeState` round-trip + legacy v1 null default).

### Changed
- `RpgCoreModels.kt`: added `RpgLedgerEntryType.SKILL_RESPEC` for clean respec ledger auditing.
- `HabitatEvent.kt`: added minimal additive `SkillNodeUnlocked` and `SkillTreeRespecced` events.
- `HabitatBackupDto.kt`: added optional defaulted `rpgSkillTreeState: RpgSkillTreeBackupDto? = null` (`schemaVersion = 1` preserved).
- `HabitatAppContainer.kt` & `HabitatDevLabController.kt`: wired `skillTreePreferencesStore` and `rpgSkillTreeCoordinator`, added 3 thin delegations (`simulateSkillUnlock`, `simulateSkillRespec`, `simulateSkillModifierPreview`), and cleared synthetic skill state in `resetSyntheticDevData()`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix Q), and ADR-0002.

## [Unreleased] — Wave 10D (Dungeon Combat, Critters & 2-Day Permadeath)

Pure-Kotlin deterministic turn-based dungeon combat engine (`core/domain/rpg/combat/`: `CombatModels.kt`, `EnemyAndCritterCatalog.kt`, `CombatEngine.kt`, `PermadeathEngine.kt`), original Act 1–4 monster/elite/critter/gate-guardian catalog with prestige scaling, 6 actions (`ATTACK`, 3 mana skills, `DEFEND`, guaranteed-threshold `FLEE`), critter 3-turn escape countdown with `25%` consolation XP, `pendingRelicShardsBanked` drop-hint hook for Wave 10F, fair non-destructive 48-hour permadeath recovery window (`3` real-world actions revive at `50%` HP; expiry resets dungeon floor only + capped `25%` / max `100 Gold` fee, preserving lifetime XP/Level, bosses, and Time Bank), isolated `habitat_rpg_combat` DataStore, process-scoped `RpgCombatCoordinator` subscribing directly to `HabitatEventBus` (strict `RPG_ENGINE` opt-in gate), additive `CombatResolved` / `PermadeathStateChanged` events, optional `rpgCombatState` backup field (`schemaVersion = 1` preserved), and thin Dev Lab delegations. `feature/rpg/*` UI, `RpgCoreCoordinator.kt`, `RpgBossCoordinator.kt`, `RpgDungeonCoordinator.kt`, and `HabitatSpokeCoordinator.kt` untouched; Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`271/271`** unit tests passing.

### Added
- **Pure-Kotlin Combat Domain (`core/domain/rpg/combat/`):** `CombatModels.kt` (multiplier hooks ready for Waves 10E/10F/11), `EnemyAndCritterCatalog.kt` (12 standard, 4 elite, 4 critters, 4 gate guardians), `CombatEngine.kt` (deterministic RNG keyed by `rewardSeed + turnNumber * 7919L`, idempotent `combat:<graphId>:<nodeId>` reward bundles), and `PermadeathEngine.kt` (48h grace window, idempotent recovery actions, capped Gold fee).
- **Persistence & Coordinator (`core/data/rpg/`):** `CombatPreferencesStore.kt`, `DataStoreCombatPreferencesStore.kt` (`habitat_rpg_combat` DataStore with bounded `50`-entry history, `500`-key seen combat/recovery rings + in-memory synthetic isolation), and `RpgCombatCoordinator.kt`.
- **Unit Tests:** `CombatEngineTest` (4 tests), `PermadeathEngineTest` (3 tests), `RpgCombatCoordinatorTest` (3 tests), and `BackupCodecTest` (`rpgCombatState` round-trip + legacy v1 null default).

### Changed
- `HabitatEvent.kt`: added minimal additive `CombatResolved` and `PermadeathStateChanged` events.
- `HabitatBackupDto.kt`: added optional defaulted `rpgCombatState: RpgCombatBackupDto? = null` (`schemaVersion = 1` preserved).
- `HabitatAppContainer.kt` & `HabitatDevLabController.kt`: wired `combatPreferencesStore` and `rpgCombatCoordinator`, added 4 thin delegations (`simulateCombatStart`, `simulateCombatTurn`, `simulateDownedRecoveryWindow`, `simulatePermadeathDeadlineCheck`), and cleared synthetic combat state in `resetSyntheticDevData()`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix P), and ADR-0002.

## [Unreleased] — Wave 10C (Procedural Dungeon Graph & Movement)

Pure-Kotlin deterministic layered forward-DAG procedural dungeon generator (`core/domain/rpg/dungeon/`: `DungeonModels.kt`, `DungeonGraphGenerator.kt`, `DungeonMovementEngine.kt`), crossing-free planar wiring, 8 node types, fog-of-war (`HIDDEN`, `REVEALED`, `CURRENT`, `CLEARED`, `SKIPPED`), earned-action Move Point stamina (opt-in `RPG_ENGINE` gated, zero Time Bank side effects), `PendingNodeTrigger` handoff hooks for Waves 10D/10F, lightweight `SHRINE_REST` heal & non-lethal `TRAP_HAZARD` sting hooks, isolated `habitat_rpg_dungeon` DataStore, process-scoped `RpgDungeonCoordinator` subscribing directly to `HabitatEventBus` (preserving mid-Act position on weekly boss defeats), additive `DungeonMoved` / `DungeonNodeTriggered` events, optional `rpgDungeonState` backup field (`schemaVersion = 1` preserved), and thin Dev Lab delegations. `feature/rpg/*` UI, `RpgCoreCoordinator.kt`, `RpgBossCoordinator.kt`, and `HabitatSpokeCoordinator.kt` untouched; Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`260/260`** unit tests passing.

### Added
- **Pure-Kotlin Dungeon Engine (`core/domain/rpg/dungeon/`):** `DungeonModels.kt`, `DungeonGraphGenerator.kt` (seeded `Random`, SplitMix64 seed derivation, monotone planar cover, invariant validator), and `DungeonMovementEngine.kt` (fog-of-war recompute, blocking pending-encounter guard, stamina dedup/cap, non-lethal trap math).
- **Persistence & Coordinator (`core/data/rpg/`):** `DungeonPreferencesStore.kt`, `DataStoreDungeonPreferencesStore.kt` (`habitat_rpg_dungeon` DataStore with bounded `50`-move history, `500`-key stamina ref ring, `100`-key floor ring + in-memory synthetic isolation), and `RpgDungeonCoordinator.kt`.
- **Unit Tests:** `DungeonGraphGeneratorTest` (3 tests incl. 50-seed invariant stress test), `DungeonMovementEngineTest` (4 tests), `RpgDungeonCoordinatorTest` (4 tests), and `BackupCodecTest` (`rpgDungeonState` round-trip + legacy v1 null default).

### Changed
- `HabitatEvent.kt`: added minimal additive `DungeonMoved` and `DungeonNodeTriggered` events.
- `HabitatBackupDto.kt`: added optional defaulted `rpgDungeonState: RpgDungeonBackupDto? = null` (`schemaVersion = 1` preserved).
- `HabitatAppContainer.kt` & `HabitatDevLabController.kt`: wired `dungeonPreferencesStore` and `rpgDungeonCoordinator`, added 4 thin delegations (`simulateDungeonGenerate`, `simulateDungeonGrantMovePoints`, `simulateDungeonStep`, `simulateDungeonResolvePendingRoom`), and cleared synthetic dungeon state in `resetSyntheticDevData()`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix O), and ADR-0002.

## [Unreleased] — Wave 10B (52-Boss / Acts / Story Packs)

Original non-copyrighted 52-boss roster across 4 Acts × 13 weeks (*"Chronicles of Quiet Iron"*), Exam-Week Mega-Boss promotion (`1.5×` HP/rewards, proportional HP preservation, `90m` Time Bank bounty cap), once-daily missed-habit retaliation (`5 HP/miss`, `25 HP/day` cap, zero Time Bank penalty), friction-gated active boss deletion (`FrictionRuleId.DELETE_BOSS`, `SEVERE` + typed verifier), pure-JVM bounded JSON Story Pack validator (`kotlinx.serialization.json`, `<= 512 KB`, URL/script rejection, stat clamps), isolated `habitat_rpg_boss` DataStore, process-scoped `RpgBossCoordinator` subscribing directly to `HabitatEventBus` (idempotent dual RPG + Time Bank bounties, strict `RPG_ENGINE` opt-in gate), additive `rpgBossState` backup field (`schemaVersion = 1` preserved), and thin Dev Lab delegations. `feature/rpg/*` UI, `RpgCoreCoordinator.kt`, and `HabitatSpokeCoordinator.kt` untouched; Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`248/248`** unit tests passing.

### Added
- **Pure-Kotlin Boss Domain (`core/domain/rpg/`):** `BossModels.kt`, `DefaultBossCatalog.kt` (52 unique non-copyrighted bosses, 4 × `ACT_FINALE_BOSS` with `45m` Time Bank bounty, weekly `20–35m`), `BossStoryPackParser.kt` (zero `org.json`, BiDi/control/HTML sanitizer, URL/script blocker, hard stat clamps with warnings), and `BossEngine.kt` (idempotent damage, Mega-Boss promotion, sequential & prestige cycle rollover, daily retaliation).
- **Persistence & Coordinator (`core/data/rpg/`):** `BossPreferencesStore.kt`, `DataStoreBossPreferencesStore.kt` (`habitat_rpg_boss` DataStore with bounded `100`-entry damage log and `500`-key seen ring + in-memory synthetic isolation), and `RpgBossCoordinator.kt`.
- **Unit Tests:** `BossEngineTest` (5 tests), `BossStoryPackParserTest` (3 tests), `RpgBossCoordinatorTest` (5 tests), and `BackupCodecTest` (`rpgBossState` round-trip + legacy v1 null default).

### Changed
- `HabitatBackupDto.kt`: added optional defaulted `rpgBossState: RpgBossBackupDto? = null` (`schemaVersion = 1` preserved).
- `HabitatAppContainer.kt` & `HabitatDevLabController.kt`: wired `bossPreferencesStore` and `rpgBossCoordinator`, added 4 thin delegations (`simulateBossDamage`, `simulateMegaBossPromotion`, `simulateStoryPackImport`, `simulateMissedHabitRetaliation`), and cleared synthetic boss state in `resetSyntheticDevData()`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix N), and ADR-0002.

## [Unreleased] — Wave 10A (RPG Core Engine)

Pure-Kotlin opt-in RPG economy & progression spine (`core/domain/rpg/RpgCoreModels.kt`, `RpgCoreEngine.kt`: monotonic quadratic leveling curve, scaling HP/Mana pools, append-only ledger fold with `RpgSnapshotAnchor` rolling compaction, deterministic `referenceId` idempotency, non-negative Gold clamping, streak continuity, and multiplier hooks), isolated `habitat_rpg` DataStore (`DataStoreRpgPreferencesStore.kt`), process-scoped `RpgCoreCoordinator.kt` subscribing directly to `HabitatEventBus` (strict `RPG_ENGINE` opt-in gate defaulting `false`, Friction penalties, atomic `Mutex`-guarded `30 Gold -> +10m` exchange delegating to Wave 1B `TimeBankEngine.exchangeGoldForBumMinutes`), additive `rpgCoreState` backup compatibility (`schemaVersion = 1` preserved), and thin Dev Lab delegations. `feature/rpg/*` UI untouched; Room frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`234/234`** unit tests passing.

### Added
- **Pure-Kotlin RPG Core (`core/domain/rpg/`):** `RpgCoreModels.kt` (`RpgStatCurrency`, `RpgLedgerEntryType`, `RpgSnapshotAnchor`, `RpgRewardConfig`, `RpgLedgerEntry`, `RpgCoreSnapshot`, `RpgAwardResult`, `RpgGoldExchangeBuildResult`, `RpgGoldExchangeResult`) and `RpgCoreEngine.kt` (`computeLevelProgress`, `computeSnapshot`, `buildAwardEntry`, `buildFrictionPenaltyEntry`, `buildGoldToBumExchange`, `compactEntriesIfNeeded`).
- **Persistence & Coordinator (`core/data/rpg/`):** `RpgPreferencesStore.kt`, `DataStoreRpgPreferencesStore.kt` (`habitat_rpg` DataStore with FIFO `1_000`-key seen ring, rolling compaction, in-memory Dev Lab isolation, and RPG-only `resetRpgProgress()`), and `RpgCoreCoordinator.kt` (direct `HabitatEventBus` listener, `RPG_ENGINE` opt-in guard, atomic Gold→Bum exchange, `awardCustom()` hook for Waves 10B/10C/11, and isolated Dev Lab simulations).
- **Unit Tests:** `RpgCoreEngineTest` (8 tests), `RpgCoreCoordinatorTest` (3 tests), and `BackupCodecTest` (`rpgCoreState` round-trip + legacy v1 null default).

### Changed
- `HabitatEvent.kt`: added minimal additive `RpgStatsChanged` and `RpgLeveledUp` events.
- `HabitatBackupDto.kt`: added optional defaulted `rpgCoreState: RpgCoreBackupDto? = null` (`schemaVersion = 1` preserved, synthetic entries stripped on export).
- `HabitatAppContainer.kt` & `HabitatDevLabController.kt`: wired `rpgPreferencesStore` and `rpgCoreCoordinator`, added 3 thin 1-line delegations (`simulateRpgXpBurst`, `simulateRpgGoldExchange`, `simulateRpgFrictionPenalty`), and cleared synthetic RPG state in `resetSyntheticDevData()`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix M), and ADR-0002.

## [Unreleased] — Wave 9 (Egypt Finance Alerts — Final Phase 2 Integration)

Pure-Kotlin bilingual EN/AR on-device finance parser (`FinanceAlertParser.kt`: BiDi stripping, Arabic-Indic normalization, OTP/security/declined/promo hard-skips, exact `Long` minor-unit math via `BigDecimal`, PII sanitizer, opaque `SHA-256` fingerprints), cross-source `±5m` Notification + SMS dedup & budget engine (`FinanceBudgetAndDedupEngine.kt`: foreign currency isolation, `TRANSFER_INTERNAL` exclusion, refund subtraction, Wave 5 `AutoPassWindow` cinema cross-check & `dividendEligible` hook), `AndroidManifest.xml` `FinanceAlertNotificationListenerService` `android:exported="true"` fix (preserving `BIND_NOTIFICATION_LISTENER_SERVICE`), isolated `habitat_finance` DataStore (`smsScanEnabled = false` default), thin `FinanceAlertsSyncCoordinator`, and headless Dev Lab hooks. Deleted dormant `FinanceAlertsPort.kt` (**7/7** `*Port.kt` files now removed across `integration/*`). Room remains frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`222/222`** unit tests passing.

### Added
- **Pure-Kotlin Finance Domain (`core/domain/finance/`):** Extended `FinanceModels.kt` (`FinanceSourceChannel`, `FinanceDirection`, `FinanceCategory`, `FinancePermissionState`, `ParsedFinanceTransaction`, `FinanceSkipReason`, `FinanceParseOutcome`, `FinanceBudgetConfig`, `FinanceBudgetSnapshot`, `FinanceIngestionOutcome`); added `FinanceAlertParser.kt` and `FinanceBudgetAndDedupEngine.kt`.
- **Store, Gateway & Coordinator (`integration/financealerts/`):** `FinancePreferencesStore.kt`, `DataStoreFinancePreferencesStore.kt` (`habitat_finance` DataStore with bounded 500-tx / 500-hash rings & in-memory synthetic isolation), `FinanceAlertsGateway.kt`, and `FinanceAlertsSyncCoordinator.kt` (deduped `FinanceLedgerUpdated`, Wave 5 `AutoPassWindow` caching/linking, Dev Lab simulations).
- **Unit Tests:** `FinanceAlertParserTest` (4 tests), `FinanceBudgetAndDedupEngineTest` (4 tests), and `FinancePrivacyAndListenerTest` (3 tests).

### Changed
- `AndroidManifest.xml`: updated `FinanceAlertNotificationListenerService` from `android:exported="false"` to `android:exported="true"` while keeping `android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"` verbatim (zero new `<uses-permission>` entries).
- `AndroidFinanceSmsScanner.kt`: implements `FinanceAlertsGateway` with bounded lookback, opt-in `READ_SMS` checks, zero raw logging, and preserved Wave 1A `FinanceSmsScanResult` compatibility.
- `FinanceAlertNotificationListenerService.kt`: routes in-memory parsed alerts through `FinanceAlertsSyncCoordinator` via `HabitatAppContainer.getInstance(applicationContext)` with `isNotificationListenerGranted()` helper and zero raw text logging.
- `HabitatAppContainer.kt`, `HabitatSpokeCoordinator.kt`, `HabitatDevLabController.kt`: wired `financePreferencesStore` and `financeAlertsSyncCoordinator`, cached Wave 5 `AutoPassWindow`s for cinema cross-checks, delegated SMS scans cleanly, added `requestDisableFinanceSpokeCheck()` (`DISABLE_SPOKE`), `simulateFinanceAlertParse()`, `simulateFinanceBudgetCheck()`, and synthetic Finance cleanup.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix L), and ADR-0005.

### Removed
- Deleted dormant unused `integration/financealerts/FinanceAlertsPort.kt` (final `*Port.kt` removed; `0` remaining).

## [Unreleased] — Wave 8 (openGym)

Pure-Kotlin `openGym` JSON/CSV export parser (`kotlinx.serialization.json`, 5 MB / 500-session bounds, `SHA-256` file idempotency), Epley e1RM & warmup-excluded PR engine (`core/domain/fitness/`), Wave 7 Health Connect cross-source workout dedup merge (reusing `HealthRecoveryEngine.deduplicateExerciseSessions`), Play Store + GitHub/FOSS parity constants (`ch.opengym.app` + legacy candidates), zero-permission SAF document & `OPEN_DOCUMENT_TREE` backup-folder gateway rewrite (`integration/fitness/`), isolated `habitat_fitness` DataStore, thin `FitnessSyncCoordinator` preserving Wave 1A active-boss targeting, and headless Dev Lab hooks. Room remains frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **`16`** (0 added); **`211/211`** unit tests passing.

### Added
- **Pure-Kotlin Fitness Domain (`core/domain/fitness/`):** `FitnessModels.kt` (`OpenGymChannel`, `OpenGymImportFormat`, `WorkoutSetRecord`, `OpenGymWorkoutSession`, `PersonalRecordKind`, `ExerciseBestRecord`, `PersonalRecordHit`, `MergedWorkoutSession`, `OpenGymImportResult`, `FitnessWeeklySummary`, `WorkoutBossDamageSummary`, `FitnessSyncSnapshot`), `OpenGymWorkoutParser.kt` (JSON wrapper/array/single + quoted-comma CSV parser, SQLite/binary/5 MB rejection, `SHA-256` `fileSha256` & `og_<20-hex>` `workoutKey`), and `FitnessDomainEngine.kt` (Epley e1RM capped at 30 reps, silent initial PR baseline seeding, Wave 7 `mergeWithHealthConnect`, `buildBossDamageSummary`, weekly summary, diff key).
- **Contract, Store & Coordinator (`integration/fitness/`):** `FitnessContractConstants.kt` (verified `ch.opengym.app` + legacy candidates, MIME types, URL helpers), `FitnessPreferencesStore.kt`, `DataStoreFitnessPreferencesStore.kt` (`habitat_fitness` DataStore with bounded 100-hash / 300-PR rings & in-memory synthetic isolation), and `FitnessSyncCoordinator.kt` (deduped `WorkoutSynced` / `GymPrLogged`, active-boss handoff, Wave 7 `getRecentExerciseSessions()` merge, and Dev Lab simulations).
- **Unit Tests:** `OpenGymWorkoutParserTest` (4 tests), `FitnessDomainEngineTest` (4 tests), and `FitnessDedupAndBossBridgeTest` (2 tests).

### Changed
- `FitnessGateway.kt` & `AndroidFitnessGateway.kt`: preserved Wave 1A `importFromDocumentUri()` while adding bounded 5 MB SAF `readRawExportFromUri()` supporting both `OPEN_DOCUMENT` and `OPEN_DOCUMENT_TREE` backup folders, safe `takePersistableUriPermission`, and one-time `HabitatEvent.IntegrationActivated(OPEN_GYM)`.
- `ExternalAppLauncher.kt`: updated `OPEN_GYM` lookup to use `FitnessContractConstants.CANDIDATE_PACKAGE_IDS` with `resolveInstalledOpenGymPackage()` parity helper (other spokes untouched).
- `HabitatAppContainer.kt`, `HabitatSpokeCoordinator.kt`, `HabitatDevLabController.kt`: wired `fitnessPreferencesStore`, event-bus-enabled `fitnessGateway`, and `fitnessSyncCoordinator`; preserved Wave 1A active-boss targeting in `importOpenGymFromUri()`; added `requestDisableOpenGymSpokeCheck()` (`DISABLE_SPOKE`), 2 Wave 8 Dev Lab hooks (`simulateOpenGymImport`, `simulateOpenGymHealthConnectMerge`), and synthetic Fitness cleanup.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix K), and ADR-0002.

### Removed
- Deleted dormant unused `integration/fitness/FitnessPort.kt`.

## [Unreleased] — Wave 7 (Health Connect)

Android 14+ APEX `HealthConnectClient.getSdkStatus(context)` fix in `ExternalAppLauncher.kt`, pure-Kotlin Health Connect domain/recovery/Cronometer engine (`core/domain/health/`), strictly read-only `aggregate()` + `readRecords()` rewrite (`integration/healthconnect/`), partial-permission tolerance, `HealthExerciseSession` Wave 8 `openGym` deduplication bridge, isolated `habitat_health` DataStore (rolling 90-day history & 14-day recent exercises), thin `HealthConnectSyncCoordinator`, and headless Dev Lab hooks. Zero Time Bank inflation in Wave 7; Room remains frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count is now **16** (`+android.permission.health.READ_ACTIVE_CALORIES_BURNED`); **`201/201`** unit tests passing.

### Added
- **Pure-Kotlin Health Domain (`core/domain/health/`):** `HealthModels.kt` (`HealthSdkAvailability`, `HealthLaunchAction`, `HealthPermissionStatus`, `HealthRecoveryTier`, `HealthTargetsConfig`, `DailyNutritionSummary`, `HealthExerciseSession`, `HealthDailySnapshot`, `HealthTargetProgress`, `HealthDailyHistoryEntry`, `HealthSyncResult`), `HealthRecoveryEngine.kt` (re-normalized `0..100` recovery score, Cronometer `0.90` tolerance & once-per-day gate, `±5m` cross-source exercise dedup, SHA-256 diff key, 90-day history cap, 14-day exercise retention), and `HealthAvailabilityResolver.kt` (API 33/34+ launch action resolver).
- **Contract, Store & Coordinator (`integration/healthconnect/`):** `HealthConnectContractConstants.kt` (read-only permission set, legacy Play Store fallback constant, Cronometer package hints), `HealthPreferencesStore.kt`, `DataStoreHealthPreferencesStore.kt` (`habitat_health` DataStore with in-memory synthetic isolation), and `HealthConnectSyncCoordinator.kt` (deduped `HealthSnapshotSynced` & once-daily `CronometerTargetReached`, `getRecentExerciseSessions()` Wave 8 hook, and Dev Lab simulations).
- **Unit Tests:** `HealthRecoveryEngineTest` (5 tests), `HealthAvailabilityResolverTest` (4 tests), and `HealthReadOnlyAndDedupTest` (2 tests).

### Changed
- `ExternalAppLauncher.kt`: replaced hardcoded `com.google.android.apps.healthdata` checks for `IntegrationId.HEALTH_CONNECT` with `HealthConnectClient.getSdkStatus(context)` routed via `HealthAvailabilityResolver` (leaving other spokes untouched).
- `HealthConnectGateway.kt` & `AndroidHealthConnectGateway.kt`: strictly read-only (`aggregate()` for steps, sleep, active/total calories, avg HR; `readRecords()` for `NutritionRecord` & `ExerciseSessionRecord`; zero writes), preserved `readTodaySummary()` and `READ_PERMISSIONS` compatibility, partial-permission tolerance, and one-time `HabitatEvent.IntegrationActivated(HEALTH_CONNECT)`.
- `AndroidManifest.xml`: added **`android.permission.health.READ_ACTIVE_CALORIES_BURNED`** only (15 → 16); existing rationale/`VIEW_PERMISSION_USAGE` declarations preserved.
- `HabitatAppContainer.kt`, `HabitatSpokeCoordinator.kt`, `HabitatDevLabController.kt`: wired `healthPreferencesStore`, event-bus-enabled `healthConnectGateway`, and `healthConnectSyncCoordinator`; added `requestDisableHealthConnectSpokeCheck()` (`DISABLE_SPOKE`), 2 Wave 7 Dev Lab hooks (`simulateHealthSnapshot`, `simulateHealthSdkStatusMatrix`), and synthetic Health cleanup.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix J), and ADR-0002.

### Removed
- Deleted dormant unused `integration/healthconnect/HealthConnectPort.kt`.

## [Unreleased] — Wave 6 (AnkiDroid)

Strictly read-only AnkiDroid integration rewrite (`core/domain/anki/`, `integration/anki/`), arbitrary-depth `::` nested deck tree builder with non-double-counted rollups and boundary-safe `Track group` matching, all-unchecked default tracking config, two-stage `15m + 10m` Time Bank payout engine with anti-cheat & small-backlog fairness, exam-module matching (`reviewShieldReady`), daily `Card.REPS` baseline delta calculation (zero fabricated review counts), isolated `habitat_anki` DataStore, thin `AnkiSyncCoordinator`, and headless Dev Lab hooks. Room remains frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **15** (0 added); **`190/190`** unit tests passing.

### Added
- **Pure-Kotlin Anki Domain (`core/domain/anki/`):** `AnkiModels.kt` (`AnkiPermissionState`, `AnkiTargetPreset` `25/50/100/150`, `AnkiRawDeckRow`, `AnkiDeckNode`, `AnkiTrackingConfig`, `AnkiStageEvaluation`, `AnkiExamMatchSummary`, `AnkiDailyHistoryEntry`, `AnkiSyncSnapshot`, `AnkiTreeBuildResult`), `AnkiDeckTreeBuilder.kt` (canonical pathing, implicit parent nodes, boundary-safe `prefix::` group checks, non-double-counted rollups, regex-bounded module matching), and `AnkiStagePayoutEngine.kt` (`S1=15m`, `S2=10m`, daily cap `25m`, zero-review anti-cheat guard, small-backlog fairness, `anki:<date>:s1` / `:s2` reference IDs, 90-day history cap).
- **Read-Only Contract, Store & Coordinator (`integration/anki/`):** `AnkiContractConstants.kt` (aligned verbatim with `HabitatFlashCardsContract` in `FlashCardsContractSubset.kt`, lazy `Uri` init for pure-JVM tests), `AnkiPreferencesStore.kt`, `DataStoreAnkiPreferencesStore.kt` (`habitat_anki` DataStore with daily `Card.REPS` baseline map & in-memory synthetic isolation), and `AnkiSyncCoordinator.kt` (double-checked crash-safe S1/S2 Time Bank idempotency, deduped `AnkiSyncCompleted` / `AnkiStageCleared` emissions, tracking config mutators, and 3 Dev Lab simulations).
- **Unit Tests:** `AnkiDeckTreeBuilderTest` (4 tests), `AnkiStagePayoutEngineTest` (4 tests), and `AnkiContractAndIdempotencyTest` (2 tests).

### Changed
- `AnkiGateway.kt` & `AndroidAnkiGateway.kt`: strictly read-only (`contentResolver.query(...)` only; zero write calls), preserved `pullReadOnlySnapshot()`, added `resolvePermissionState()` and `readDeckRows()`, `kotlinx.serialization.json` `deck_count` parsing, daily `Card.REPS` baseline delta for `reviewedToday`, and one-time `HabitatEvent.IntegrationActivated(ANKI_DROID)`.
- `HabitatAppContainer.kt`, `HabitatSpokeCoordinator.kt`, `HabitatDevLabController.kt`: wired `ankiPreferencesStore`, `ankiGateway`, and `ankiSyncCoordinator`; threaded Calendar `lastExamModuleCodes` into Anki sync; added `requestDisableAnkiSpokeCheck()`, 3 Wave 6 Dev Lab hooks (`simulateAnkiNestedDeckSync`, `simulateAnkiStageClear`, `simulateAnkiExamModuleMatch`), and synthetic Anki cleanup.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix I), and ADR-0002.

### Removed
- Deleted dormant unused `integration/anki/AnkiPort.kt`.

## [Unreleased] — Wave 5 (Calendar)

Pure-Kotlin Calendar domain & schedule parser (`core/domain/calendar/`), clean `CalendarContract.Instances` recurring sync & opt-in `WRITE_CALENDAR` rewrite (`writeEnabled = false` default even when granted; zero Gmail OAuth), cross-calendar deduplication, exam-module detector (`.ics`/`.csv`/`.json` import + `KnownExamModule` mapping), `-1h/+1h` Movie/Booking Auto-Pass with strict safety filters, Task→Calendar time-block planner with `[habitat:task=...]` idempotency tags, isolated `habitat_calendar` DataStore, thin `CalendarSyncCoordinator`, and headless Dev Lab hooks. Room remains frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count is now **15** (`+android.permission.WRITE_CALENDAR`); **`180/180`** unit tests passing.

### Added
- **Pure-Kotlin Calendar Domain (`core/domain/calendar/`):** `CalendarModels.kt`, `CalendarDomainEngine.kt` (dedup by title±5m / `sourceUid` / `habitatTaskKey`, exam keyword & module-code detector with 7d lookahead mapped to Wave 3 `KnownExamModule`, `-1h/+1h` Auto-Pass rejecting `isAllDay` / cancelled / negated / overly long events, `planEventFromTask` clamping `15..240m`, bus diff helpers), and `ExamScheduleFileParser.kt` (`.ics` folded lines / UTC `Z` / `VALUE=DATE` / `STATUS:CANCELLED` skip, `.csv` quoted commas, `.json` array, max-100 cap).
- **Contract, Store & Coordinator (`integration/calendar/`):** `CalendarContractConstants.kt` (lazy `Uri` init for pure-JVM tests), `CalendarPreferencesStore.kt`, `DataStoreCalendarPreferencesStore.kt` (`habitat_calendar` DataStore, `writeEnabled = false` default, bounded `100`-key auto-pass ring, in-memory synthetic isolation), and `CalendarSyncCoordinator.kt` (deduped `ExamWindowChanged` / `MovieWindowDetected` emissions + Dev Lab simulations).
- **Unit Tests:** `CalendarDomainEngineTest` (5 tests), `ExamScheduleFileParserTest` (4 tests), and `CalendarPermissionAndDedupTest` (4 tests).

### Changed
- `CalendarGateway.kt` & `AndroidCalendarGateway.kt`: preserved `fetchTodayAgenda()` compatibility while adding `listCalendars()`, recurring `Instances` `[now-7d, now+60d]` sync, strictly opt-in `createEvent()` / `scheduleTaskBlock()` with local fallback storage, `importExamScheduleText()`, and one-time `HabitatEvent.IntegrationActivated(CALENDAR)`.
- `AndroidManifest.xml`: added **`android.permission.WRITE_CALENDAR`** only (14 → 15).
- `HabitatAppContainer.kt`, `HabitatSpokeCoordinator.kt`, `HabitatDevLabController.kt`: wired `calendarPreferencesStore` & `calendarSyncCoordinator`, added `scheduleTaskBlock()` & `requestDisableCalendarSpokeCheck()` (`DISABLE_SPOKE`), and added 3 Wave 5 Dev Lab hooks plus synthetic calendar cleanup.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix H), and ADR-0002.

### Removed
- Deleted dormant unused `integration/calendar/CalendarPort.kt`.

## [Unreleased] — Wave 4 (Tasks.org)

Pure-Kotlin Tasks.org domain classifier/reconciler (`core/domain/tasks/`), clean `org.tasks.opentasks` gateway rewrite with strictly opt-in writes (`writeEnabled = false` default even when Android grants `WRITE_TASKS`), defensive OpenTasks column reads, daily-reset habit rollover across local midnight, STT batch ingestion preserving `proofContextTag` and Wave 5 calendar hints, isolated `habitat_tasks` DataStore persistence, and headless Dev Lab simulation hooks. Room remains frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count is now **14** (`+org.tasks.permission.WRITE_TASKS`); **`167/167`** unit tests passing.

### Added
- **Pure-Kotlin Tasks Domain (`core/domain/tasks/`):** `TasksModels.kt` (`TaskBucketKind`, `TaskRecurrenceKind`, `TaskSyncPermissionState`, `TaskSourceOrigin`, `ExternalTaskRecord`, `HabitatTaskMetadata`, `NormalizedHabitatTask`, `GroupedTasksSnapshot`, `TaskWriteRequest`, `TaskWriteResult`, `DailyResetEvaluation`, `VoiceBatchMappingResult`) and `TasksDomainEngine.kt` (Egypt Fri–Sat default weekends, RRULE parse/emit, bucket classification, deterministic SHA-256 `idempotencyKey`, midnight habit rollover without losing historical completion timestamps, `fromParsedVoiceBatch`, `buildStudyProofRequest`, reconciliation with deleted-item filtering & local STT dedup, and `findNewlyCompletedTaskKeys`).
- **Contract & Isolated Persistence (`integration/tasks/`):** `TasksContract.kt` (baseline `org.tasks` / `org.tasks.opentasks` constants with lazy `Uri` initialization for pure-JVM testability), `TasksPreferencesStore.kt`, and `DataStoreTasksPreferencesStore.kt` (`habitat_tasks` DataStore, `writeEnabled = false` default, in-memory synthetic task isolation).
- **Unit Tests:** `TasksDomainEngineTest` (5 tests) and `TasksPermissionAndDedupTest` (4 tests).

### Changed
- `TasksGateway.kt` & `AndroidTasksGateway.kt`: preserved `pullReadOnlyTasks()` compatibility while adding grouped sync, strictly opt-in `createTask()` / `markTaskCompleted()`, idempotency dedup, defensive `projection = null` reads with `getColumnIndex >= 0`, local STT fallback storage when write mode is OFF or Tasks.org is missing, and one-time `HabitatEvent.IntegrationActivated(TASKS_ORG)` emission.
- `AndroidManifest.xml`: added **`org.tasks.permission.WRITE_TASKS`** only (13 → 14).
- `HabitatAppContainer.kt`, `HabitatSpokeCoordinator.kt`, `HabitatDevLabController.kt`: wired `tasksPreferencesStore`, deduped `TaskCompleted` events on sync, added `ingestVoiceTaskBatch()` (`TaskCreated`) & `requestDisableTasksSpokeCheck()` (`DISABLE_SPOKE`), and added 3 Wave 4 Dev Lab hooks (`simulateTasksVoiceBatchImport`, `simulateTasksDailyResetRollover`, `simulateTaskStudyProofBinding`) plus synthetic task cleanup.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix G), and ADR-0002.

### Removed
- Deleted dormant unused `integration/tasks/TasksPort.kt`.

## [Unreleased] — Wave 3 (BYOK Gemini AI)

Hardened `LocalSecretVault`, pure-Kotlin BYOK Gemini contracts & strict `responseSchema` builder/parser (`core/domain/ai/`), active late-2026 configurable model presets (`gemini-3.5-flash-lite` default, `gemini-3.8-flash`, `gemini-4-hydrogen`), context-aware study photo proof with anti-duplicate SHA-256 checking and 10-minute offline retry grace queue (`0m` until `PASS`), non-study estimator, zero-`RECORD_AUDIO` `RecognizerIntent` voice-task parser, exam gap filler, isolated `habitat_ai` DataStore + internal draft cache, and headless Dev Lab simulation hooks. Room remains frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count remains **13** (0 added); **`158/158`** unit tests passing.

### Added
- **Pure-Kotlin AI Contracts & Validators (`core/domain/ai/`):** `AiConfigModels.kt` (presets, `AiRuntimeConfig`, `AiErrorKind`, `AiKeyRedactor`), `StudyProofModels.kt`, `StudyProofPolicy.kt` (anti-dup 24h/50-hash check, strict `0m` payout unless `PASS`, 10-min grace window), `NonStudyEstimator.kt` (presets first, clamped `5..240m` / `0..15m` reward), `VoiceTaskParserModels.kt` & `VoiceTaskValidator.kt` (max 12 tasks/batch, `proofContextTag`, offline basic splitter), `ExamGapFillerModels.kt` & `ExamGapFillerValidator.kt` (strict ISO date validation, offline Act placeholders).
- **Schema Builder & Strict Parser (`core/domain/ai/`):** `GeminiJsonSchemaBuilder.kt` (`responseMimeType = "application/json"`, OpenAPI-subset `responseSchema`, `maxOutputTokens >= 2048`) and `GeminiResponseParser.kt` (thinking-part filter, `MAX_TOKENS`/`SAFETY_BLOCKED` detection, strict study-proof `reason` check never auto-passing).
- **Isolated Storage, REST Client & Speech Helper:** `core/data/ai/AiPreferencesStore.kt`, `DataStoreAiPreferencesStore.kt` (`habitat_ai` DataStore + `cacheDir/habitat_proof_drafts/` image storage with in-memory synthetic isolation), `GeminiApiClient.kt` (HTTPS host-pinned, `x-goog-api-key` header, `AiKeyRedactor`, JPEG auto-downscaling, 5 endpoints + ping), and `integration/voice/SpeechRecognizerIntentHelper.kt` (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, zero `RECORD_AUDIO`).
- **Unit Tests:** `StudyProofPolicyTest` (5 tests) and `GeminiResponseParserTest` (5 tests).

### Changed
- `TaskRewardModels.kt`: replaced deprecated `gemini-2.5-*` defaults with `AiModelPresets.DEFAULT_MODEL_ID` (`gemini-3.5-flash-lite`) and `AiModelPresets.PRESET_IDS`.
- `LocalSecretVault.kt`: hardened with newline stripping, atomic temp-file write + rename, and `hasKey()` / `maskedPreview()` / `clearKey()` aliases.
- `HabitatAppContainer.kt`, `HabitatSpokeCoordinator.kt`, `HabitatDevLabController.kt`: wired `aiPreferencesStore` & `geminiApiClient`, added `requestDisableAiProofCheck()` (`DISABLE_AI_PROOF` `SEVERE` friction gate), `purgeExpiredAiProofDrafts()`, and 5 Wave 3 Dev Lab hooks (`simulateStudyProofPass`/`Fail`/`GraceQueue`, `simulateVoiceTaskParse`, `simulateExamGapFill`) plus synthetic draft cleanup.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix F), and ADR-0005.

## [Unreleased] — Wave 2 (Curbox)

Clean AIDL v7 Curbox integration rewrite (`core/domain/curbox/`, `integration/curbox/`), immutable lock command allowlist guard, multi-install release/debug discovery, `FOCUS_GROUP_DETAILS` SHA-256 baseline hashing with honest Focus-exact vs. Standalone-counts-only tamper detection, debounced `ICurboxListener` (`"FOCUS"` & `"FOCUS_GROUPS"`), isolated `habitat_curbox` DataStore persistence, Android 13+ `POST_NOTIFICATIONS` tamper alerts with in-app queue fallback, and headless Dev Lab simulation hook. Room remains frozen at **v6 (`6.json`)**; manifest `<uses-permission>` count is now **13** (`+POST_NOTIFICATIONS`); **`148/148`** unit tests passing.

### Added
- **Pure-Kotlin Curbox Domain (`core/domain/curbox/`):** `CurboxModels.kt` and `CurboxTamperEngine.kt` with deterministic order-invariant SHA-256 `computeGroupHash()`, silent initial baseline capture & package-switch reset, exact Focus package/website diffs (`exactDiffAvailable = true`), honest count-only fallback for older Curbox builds and standalone groups (`APP_BLOCKER`, `KEYWORD`, `GRAYSCALE` — `exactDiffAvailable = false`), `alertOnAdditions = false` default, and early-focus-exit detection past a 60s grace window.
- **Pure-JVM Parser & Persistence (`integration/curbox/`):** `CurboxJsonParser.kt` (using `kotlinx.serialization.json` for zero `org.json` stub risk), `CurboxPreferencesStore.kt`, and `DataStoreCurboxPreferencesStore.kt` (`habitat_curbox` DataStore with in-memory synthetic alert isolation).
- **Tamper Watcher & Notifier (`integration/curbox/`):** `CurboxTamperNotifier.kt` (high-priority `curbox_tamper_alerts` channel, runtime `POST_NOTIFICATIONS` check) and `CurboxTamperWatcher.kt` (diffing, `FrictionRepository.emitCurboxTamperAlert`, notification delivery with in-app queue fallback, and friction-gated baseline reset requiring `MODIFY_CURBOX_ALLOWLIST_SETTINGS`).
- **Unit Tests:** `CurboxTamperEngineTest` (6 tests) and `CurboxJsonParserTest` (5 tests).

### Changed
- `CurboxContract.kt`: added verified AIDL v7 constants (`FOCUS_GROUP_DETAILS`, `APP_BLOCKER_GROUPS`, `KEYWORD_GROUPS`, `GRAYSCALE_GROUPS`, `STATUS`, `REELS_TODAY`, `EVENT_FOCUS_GROUPS`, `ARG_ENDS_AT`, `ACTION_CHECK_UNLOCK_CONDITION`) and `isPermittedCommand` / `requirePermittedCommand` throwing `SecurityException` on any command outside `START_FOCUS`.
- `CurboxGateway.kt` & `AndroidCurboxGateway.kt`: added full snapshot reads, candidate discovery, request-based `startFocus`, debounced `ICurboxListener` (`attachListener`/`detachListener`), `DeadObjectException`/`RemoteException` safety, and one-time `HabitatEvent.IntegrationActivated` emission.
- `AndroidManifest.xml`: added **`android.permission.POST_NOTIFICATIONS`** only (12 → 13).
- `HabitatAppContainer.kt`, `HabitatSpokeCoordinator.kt`, `HabitatDevLabController.kt`: wired `curboxPreferencesStore`, `curboxTamperNotifier`, `curboxTamperWatcher`, listener hooks, friction-gated `requestDisableCurboxCheck()`, and `simulateCurboxTamperFullFlow()`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix E), and ADR-0003.

### Removed
- Deleted dormant unused `integration/curbox/CurboxPort.kt`.

## [Unreleased] — Wave 1C

Pure-Kotlin integration intro metadata (`core/domain/onboarding/`), selectable one-time celebration queue, 7-synergy `SynergyRegistry` & dependency graph engine (`core/domain/synergy/`), isolated `habitat_onboarding` DataStore repository, loop-free `HabitatOnboardingCoordinator`, additive `schemaVersion = 1` backup compatibility, and Wave 1C Dev Lab simulation hooks. All **Phase 1 Core waves (`1A–1C`)** are now complete. Room remains untouched at **v6 (`6.json`)**; **zero** new manifest permissions (12 total).

### Added
- **Onboarding, Intro & Celebrations (`core/domain/onboarding/`):** `OnboardingModels.kt` (`HabitatModuleId` 11 modules bridging 1:1 with `IntegrationId`, default **only** `{CURBOX, GEMINI_AI}`, `CelebrationStyle`: `EXPRESSIVE_MASCOT` default / `ABSTRACT_M3E_BURST`, `CelebrationEventKind`, `ActivationSimulationPlan`), `IntegrationIntroCatalog.kt` (11 accurate specs), and `OnboardingEngine.kt` (one-time celebration dedup, reduced-motion instant collapse, `isFeatureSearchable`, synthetic-only cleanup).
- **SynergyRegistry & Graph (`core/domain/synergy/`):** `SynergyModels.kt`, `SynergyRegistry.kt` (all 7 locked synergies with `requiredModules` vs `enhancedByModules`), and `SynergyEngine.kt` (`evaluateSynergies`, `detectNewlyUnlocked`, `buildDependencyGraph`, `getSynergiesForModule`).
- **Isolated Persistence & Coordinator:** `core/data/onboarding/OnboardingRepository.kt`, `DataStoreOnboardingRepository.kt` (`habitat_onboarding` DataStore, keeping synthetic celebrations strictly in memory), and `app/HabitatOnboardingCoordinator.kt` (process-scoped `SupervisorJob + Dispatchers.Default` observer turning `IntegrationActivated` into `SynergyUnlocked` without loops).
- **Unit Tests:** `OnboardingEngineTest` (5 tests), `SynergyEngineTest` (5 tests), and Wave 1C `onboardingState` round-trip/default assertions in `BackupCodecTest`.

### Changed
- `HabitatBackupDto.kt`: added optional defaulted `onboardingState: OnboardingBackupDto? = null` keeping `schemaVersion = 1` backward-compatible and poison-key guards intact.
- `HabitatDevLabController.kt`: added `simulateIntegrationIntro`, `simulateIntegrationCelebration`, `simulateSynergyCelebration`, and `simulateRpgCelebration`, plus synthetic celebration cleanup inside `resetSyntheticDevData()`.
- `HabitatAppContainer.kt`: wired `onboardingRepository`, `onboardingCoordinator`, and updated `devLabController`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md` (Appendix D), and ADR-0002.

## [Unreleased] — Wave 1B

Pure-Kotlin Time Bank economy engine (`core/domain/timebank/`), customizable Anti-Bum Friction core (`core/domain/friction/`), lossless Room **v5 → v6** persistence (`MIGRATION_5_6`, exported `6.json`), backward-compatible additive backup DTO fields (`schemaVersion = 1`), headless Dev Lab trigger controller (`app/HabitatDevLabController.kt`), and `HabitatAppContainer` wiring. **Zero** new manifest permissions (12 total); `MainActivity.kt` (`311` lines) and `RoomHabitatRepository.kt` (`730` lines) untouched.

### Added
- **Time Bank Economy Engine (`core/domain/timebank/`):** `TimeBankModels.kt` & `TimeBankEngine.kt` with strict V2 defaults (`25->5`, `50->10`, `90->18`, `<15->0`), daily category caps (`LABS 30m`, `LECTURES 20m`, `TASKS_MISC 40m`, `ANKI 25m` with `15+10=25` exact fit), Fri–Sat Egypt default weekend (configurable), hard-capped `1` extra weekend day/week, Free Weekday Pass eligibility rules (`2/mo`, exam-week block), debt-first paydown (with Wave 10E multiplier hook), Piggy Bank routing, clock-skew-safe Early Re-Lock whole-minute refunds (`60s -> +9m`), Gold exchange validator (`30 Gold -> +10m`), and rolling 7-day summaries.
- **Anti-Bum Friction Core (`core/domain/friction/`):** `FrictionModels.kt`, `FrictionDefaultQuotes.kt` (editable pools: `15` reality-check quotes, `5` typed verifiers led by `"Am I choosing to be a bum?"`, `5` blunt Curbox tamper callouts), and `FrictionGateEngine.kt` (tightening=`NONE`, loosening=`STANDARD`/`SEVERE`, hard `20s` countdown floor with anti-skip clock guard, normalized typed verifier check, `24h` cooldown, `15m` `OVERRIDE_DEBT`, and pool-empty fallback safety nets).
- **Room Schema v6 & Repositories:** `TimeBankEntities.kt`, `TimeBankDaos.kt`, `FrictionEntities.kt`, `FrictionDaos.kt`, `MIGRATION_5_6` (6 tables + indexes, zero destructive fallback), exported `app/schemas/.../6.json`, `TimeBankRepository` / `RoomTimeBankRepository`, and `FrictionRepository` / `RoomFrictionRepository` (idempotent default quote seeding; emits `BumTimeChanged`, `FrictionGateTriggered`, `FrictionGateBypassed`, `EmergencyOverrideUsed`, `CurboxTamperDetected`).
- **Headless Dev Lab Hooks:** `core/domain/devlab/DevLabModels.kt` and `app/HabitatDevLabController.kt` guarded by `devLabEnabled` (default `false`) with isolated `isSyntheticDev = true` cleanup.
- **Unit Tests:** `TimeBankEngineTest` (7 tests), `FrictionGateEngineTest` (5 tests), and Wave 1B round-trip/legacy-compat test in `BackupCodecTest`.

### Changed
- `HabitatDatabase.kt`: bumped `version = 5` → `6`, added 6 Wave 1B entities/DAOs and `MIGRATION_5_6`.
- `HabitatBackupDto.kt`: added optional defaulted Wave 1B lists/configs keeping `schemaVersion = 1` readable and poison-key guard intact.
- `AppPreferencesRepository.kt` & `DataStoreAppPreferencesRepository.kt`: added minimal config keys (`timeBankConfig`, `warningDisplayConfig`, `frictionConsequencePolicy`, `devLabEnabled`).
- `HabitatAppContainer.kt`: wired `timeBankRepository`, `frictionRepository`, and `devLabController`.
- Docs: synced `README.md`, `docs/DESIGN_BIBLE.md`, ADR-0003, and ADR-0005.

## [Unreleased] — Wave 1A

29-wave Core-First doc sync, `MainActivity` de-god-file extraction into `app/` coordinators, typed pure-Kotlin `HabitatEventBus` spine (`core/domain/bus/`), and 4 surgical structural bug fixes. Room schema remains untouched at **v5 (`5.json`)**; **zero** new manifest permissions (12 total); **`113/113`** unit tests passing.

### Added
- **Typed Pure-Kotlin Event Bus (`core/domain/bus/`):** `HabitatEvent.kt` (`EventSource` enum + 33 immutable value-typed events) and `HabitatEventBus.kt` (`DefaultHabitatEventBus` with `replay = 0`, `extraBufferCapacity = 64`, `DROP_OLDEST`, and `ofType<T>()`).
- **App Container & Coordinators (`app/`):** `HabitatAppContainer.kt`, `HabitatSpokeCoordinator.kt`, `HabitatBackupCoordinator.kt`, and `HabitatNavigationHost.kt`.
- **Dedicated Tasks Route:** `feature/tasks/TasksScreen.kt` (minimal host reusing `ExpandableTaskCard` & `QuickAddTaskSheet`).
- **Unit Tests:** `HabitatEventBusTest` (4 tests covering fan-out order, `ofType<T>()`, `replay = 0`, and overflow safety).

### Changed
- **Slimmed `MainActivity.kt`:** Reduced from `1,713` → `311` lines (thin lifecycle, edge-to-edge, `habitatv3://pair` deep-link, and activity-launcher host).
- **Structural Fixes:** Routed `UiDestinationId.TASKS` to `TasksScreen` instead of `TodayScreen`; shortened `JourneyTab.STORY_RELICS` label to `"Relics"` with `TextOverflow.Ellipsis` + `softWrap = false`; added `contentKey` on `HubScreen`'s `AnimatedContent`.
- **Docs:** Reconciled `README.md`, `docs/DESIGN_BIBLE.md`, `.agents/AGENTS.md`, and ADR-0002 to the locked 29-wave roadmap and Anti-Spaghetti Refactor Contract.

### Removed
- Deleted redundant `TodayTimelineStrip` composable (and 5 unused imports) from `ui/TodayTaskComponents.kt` so `TodayScreen` renders a single Calendar card (`CalendarSpokeCard`).

## [1.0.0-rc1] — 2026-12-25

Slice 6 (Final Slice / Release Candidate 1): Encrypted LAN QR-code pairing (ECDH P-256 + HKDF-SHA256 + AES-256-GCM, zero `CAMERA` permission), passphrase-encrypted `.hbtenc` backups, lean host-pinned Google Drive `appDataFolder` REST client, R8 full-mode release hardening passing single-DEX (`classes.dex` count == 1, **3.35 MB**), lint clean (**0 errors**), and **109/109 passing unit tests**. Room schema remains untouched at **v5 (`5.json`)**; adds only `android.permission.ACCESS_NETWORK_STATE` (12 total).

### Added
- **Encrypted LAN QR Pairing (`core/domain/sync/`, `core/data/sync/`):**
  - `LanPairingModels.kt`: ephemeral `habitatv3://pair?...` URI encode/decode, RFC1918/link-local/loopback host allow-list, TTL expiry, seen-nonce replay guard, and `PairedDeviceRecord` revocation registry (zero `android.*` imports).
  - `LanSyncCrypto.kt`: native-API ECDH P-256 (`secp256r1`), RFC 5869 HKDF-SHA256, and `AES-256-GCM` framed transport with monotonic per-direction sequence counters (zero BouncyCastle).
  - `LanSyncMerger.kt`: deterministic field-level LWW / monotonic-union merger across tasks, subtasks, bosses, relics, dungeon runs, skill/story/boon unlocks, and sliding-window deduplicated transactions.
  - `LanSyncTransport.kt` & `QrCodeRenderer.kt`: foreground-only on-demand `ServerSocket`/`Socket` transport with AP-isolation messaging and pure-Java `com.google.zxing:core:3.5.3` QR bitmap rendering.
- **Encrypted `.hbtenc` & Google Drive `appDataFolder` (`core/data/backup/`):**
  - `EncryptedBackupEnvelope.kt`: `HBTENC1` envelope using `PBKDF2WithHmacSHA256` (120,000 iterations, enforced >= 100k) + `AES-256-GCM` with double `BackupCodec.findPoisonKey` enforcement (pre-encrypt and post-decrypt).
  - `DriveAppDataClient.kt`: zero-dependency HTTPS REST client host-pinned to `www.googleapis.com` (`instanceFollowRedirects = false`, `spaces=appDataFolder`, scope `drive.appdata`) behind `DriveAuthProvider` (zero hardcoded OAuth client IDs).
- **UI & Deep-Link Wiring:** `feature/hub/LanSyncAndBackupSection.kt` (`LanQrPairingCard`, `LanQrPairingDialog`, `EncryptedBackupCard`, `DriveAppDataCard`), `habitatv3://pair` `ACTION_VIEW` deep-link intent-filter on `MainActivity` (`launchMode="singleTop"`), DataStore pairing registry/nonce keys, and search entries in `SettingsSearchCatalog.kt`.
- **Unit Tests:** `LanPairingProtocolTest` (5), `LanSyncCryptoTest` (4), `LanSyncMergerTest` (1), `EncryptedBackupEnvelopeTest` (3), plus Slice 6 query checks in `SettingsSearchEngineTest` (13) and `HabitatInfoTest` (`SLICE = 6`, `"1.0.0-rc1"`).

### Changed
- **Release Hardening & Lint Fixes:** Hardened `app/proguard-rules.pro` for Room, `kotlinx.serialization`, Health Connect `1.1.0`, Curbox AIDL, `AndroidKeyStore`, LAN crypto, and ZXing; enabled `zxing-core` in `app/build.gradle.kts` (`versionCode = 10`, `versionName = "1.0.0-rc1"`); added `<uses-feature android:name="android.hardware.telephony" android:required="false" />` for Wi-Fi tablets; switched `ActivityHeatmap.kt` to observable `LocalLocale.current.platformLocale` (0 lint errors).
- **Docs:** Updated `README.md`, `NOTICE.md` (ZXing Apache-2.0), `res/values/strings.xml`, and Status Notes in ADR-0004, ADR-0005, and ADR-0006.

## [0.9.0-slice5d] — 2026-12-25

Slice 5D: Flagship UX Polish Pass — reorganized 7-category drill-down `HubScreen` IA (eliminating the sprawling `CustomizationStudioScreen` overlay), pinned Instant Global Search with synonym-aware ranking and highlight pulse, unified "Get Habitat Ready" setup checklist with real live spoke statuses, 60/120 Hz canvas allocation fixes, RTL-safe EGP formatting, and dead-code cleanup. Room schema remains untouched at **v5 (`5.json`)**; adds **zero** new manifest permissions (strictly 11 entries).

### Added
- **Pure-Kotlin Search & Setup Readiness (`core/domain/ui/`):**
  - `SettingsSearchCatalog.kt`: defines the 7 `HubCategoryId` sections (`APPEARANCE`, `LAYOUT`, `MOTION`, `NAVIGATION`, `INTEGRATIONS`, `RPG`, `PRIVACY_AI`), `SearchTargetAction`, `quickSuggestions`, and comprehensive entries covering every slider, dropdown, preset, Boss Theme slot, spoke setup wizard, FAQ (`Allow restricted settings`, `Enable AnkiDroid API`, Curbox `no bypass`), dry-run parser, Tier-2 extensions, backups, AI vault, and licenses.
  - `SettingsSearchEngine`: pure-Kotlin multi-token AND + synonym-aware ranker (`Locale.ROOT` case-insensitive).
  - `SetupStatusResolver.kt`: computes 4 core items and live status (`READY`, `NEEDS_PERMISSION`, `APP_MISSING`, `OFF`) for all 7 spokes strictly from real Room/DataStore/OS state (zero fake checkmarks) plus `isUiCustomized`.
- **Slice 5D UI (`core/design/components/`, `feature/hub/`):**
  - `HabitatHighlightPulse.kt`: reusable `HighlightableSetting` (~1.2s kinematic accent ring pulse, softened under reduced motion / `Simple Mode`).
  - `SetupChecklistSheet.kt`: unified "Get Habitat Ready" sheet with real Core checklist, Optional Spokes status dots, 1-line next actions, install redirects, Synergy Map shortcut, and Wizard launcher.
  - `HubCategoryDetailScreen.kt`: focused drill-down screens for all 7 categories with `BackHandler`, `Reset` per customizable section, and highlight-linked controls.
- **Unit Tests:** `SettingsSearchEngineTest` and `SetupStatusResolverTest`, plus WCAG `0.04045` threshold verification in `ThemeRerollEngineTest`.

### Changed
- **Reorganized Hub & Navigation:** Rewrote `feature/budget/HubScreen.kt` as a calm single-entry Hub Home with pinned Instant Search bar, dismissible setup checklist banner, and 7 grouped category cards (2-column grid on tablets when `maxWidth >= 680.dp && tokens.tabletColumns >= 2`). Updated `MainActivity.kt` to remove the legacy `STUDIO_OVERLAY` branch, track `setupBannerDismissed` and `hasExportedBackup` in DataStore, compute real OS spoke permission status, and route direct `Journey` jumps (`initialTab = MAP | SKILL_TREE` on `JourneyScreen.kt`).
- **Performance, Contrast & RTL Polish:** Cached `nodeMap`, `layerDashEffect`, and reusable `Path` instances in `DungeonMapCanvas.kt`; cached gradient color lists in `HabitatLiquidBackground.kt`; deferred `progress.value` reads and used `derivedStateOf` in `ParticleEmitter.kt`; updated `ThemeRerollEngine.kt` WCAG sRGB linearization threshold from `0.03928` → `0.04045`; aligned `HubSlice4Sections.kt` card shapes/borders to `LocalHabitatStyleTokens` and wrapped EGP currency figures in `LayoutDirection.Ltr` (keeping Arabic merchants RTL).
- **Visibility & Versioning:** Exposed shared studio controls (`HexColorEditorRow`, `WcagContrastBadge`, `StudioPlaygroundContent`, `NavigationBuilderSectionContent`) from `StudioSections.kt`; bumped `HabitatInfo.kt` and `app/build.gradle.kts` to `0.9.0-slice5d` (`versionCode = 9`); updated `res/values/strings.xml`, `HabitatInfoTest.kt`, `README.md`, and `docs/adr/0007-design-system-stipple-canvas-and-rpg.md`.

### Removed
- Deleted superseded dead files `feature/rpg/BossesScreen.kt` (replaced by `JourneyScreen.kt`) and `feature/studio/CustomizationStudioScreen.kt` (replaced by the 7-category drill-down `HubScreen` IA).

## [0.8.0-slice5c] — 2026-12-25

Slice 5C: Timeless 2D procedural dungeon map (minimal accent dot on diverging paths), Weekly Boss finale, overarching minimalist story chapters, Hades/Megabonk-style 3-choice boon draft, dual Skill Tree (Visual Graph + Structured List View), real-data Run Recap card, and real Boss Theme unlocks synced into `HabitatUiConfig.unlockedBossThemeIds`. Upgrades Room schema `4 -> 5`. Adds **zero** new manifest permissions.

### Added
- **Pure-Kotlin Dungeon, Story, Boon & Skill Tree Domain (`core/domain/rpg/`):**
  - `DungeonMapModels.kt` & `DungeonMapGenerator.kt`: deterministic seeded 6-layer graph (`START` → branching `TASK_ROOM`, `LOOT_CACHE`, `CRIT_SHRINE`, `REST_CAMP`, `STORY_BEACON` → converging `WEEKLY_BOSS`) with zero orphans/dead ends, dynamic `startedAtEpochMs`, `availableSteps = 0` on fresh runs, and pure edge-validated step movement (`canMoveTo`, `advanceTo`).
  - `StoryAndBoonCatalog.kt`: 8 contemplative `StoryBeat` chapters unlocked by `STORY_BEACON` and `BOSS_DEFEAT` triggers, 9 `BoonDefinition` passive modifiers, deterministic `pickThreeBoonChoices(seed, ownedIds)`, and modifier aggregation.
  - `SkillTreeModels.kt`: 3-branch `SkillTreeCatalog` (`FOCUS`, `DISCIPLINE`, `RESILIENCE`, 12 nodes with prerequisites, real capped `CombatModifierBundle` feeding `BossDamageEngine` and step/XP math, `0` starting Skill Points) and `BossThemeUnlockResolver` (`boss_obsidian_ember` at 1 defeat, `boss_linen_sage` at 2+ defeats).
- **Room Schema v5 & Backup Compatibility (`core/data/`):**
  - `DungeonRunEntity` (`dungeon_runs`), `SkillUnlockEntity` (`skill_unlocks`), `StoryUnlockEntity` (`story_unlocks`), `OwnedBoonEntity` (`owned_boons`), corresponding DAOs, lossless `MIGRATION_4_5` (zero `fallbackToDestructiveMigration()`), and exported `app/schemas/.../5.json`.
  - Defaulted empty Slice 5C backup lists in `HabitatBackupDto` preserving `schemaVersion = 1` compatibility (`ignoreUnknownKeys = false` and `findPoisonKey` intact).
- **2D Procedural Map, Skill Tree, Story & Recap UI (`feature/rpg/`):**
  - `DungeonMapCanvas.kt` & `DungeonMiniPathBar`: pure Compose `Canvas` diverging paths with cached `StippleCanvas` backdrop, pulsing reachable edges, animated accent player dot, Curbox active focus calm halo ring, and `rpgPixelShapesEnabled` crisp 2D stepped rendering.
  - `SkillTreeScreen.kt`: dual-view `SkillTreeContent` switching via `HabitatExpressiveDropdown` between interactive 2D Visual Tree View and Structured List View.
  - `RunRecapCard.kt`: real-data daily recap (`tnum` tasks, subtasks, damage, steps/nodes, Anki deltas, workouts, EGP spent, relics/boons).
  - `JourneyScreen.kt`: unified `Map | Skill Tree | Story & Relics` screen with Active Boss card, micro-shake/floating damage, `BoonDraftDialog`, boss theme unlock banner with one-tap Apply Theme, Chronicle chapters, Owned Boons, Relic Collection, and `ParticleEmitter`.
- **Unit Tests:** `DungeonMapGeneratorTest`, `SkillTreeTest`, `StoryAndBoonCatalogTest`, and `BossThemeUnlockTest`, plus legacy Slice 5C-less backup decoding test in `BackupCodecTest`.

### Changed
- `HabitatInfo.kt` & `app/build.gradle.kts`: bumped to `0.8.0-slice5c`, `versionCode = 8`.
- `BossDamageEngine.kt`: added `CombatModifierBundle` overloads (`calculateDamage(task, modifiers)` and `calculateSubtaskMicroDamage(modifiers)`).
- `HabitatBuiltInPresets.kt`: updated locked boss theme slot hints (`"Defeat 1 Weekly Boss to unlock"`, `"Defeat 2 Weekly Bosses to unlock"`).
- `HabitatRepository.kt` & `RoomHabitatRepository.kt`: wired real idempotent step/damage awards (tasks, subtasks, Anki/Tasks/Health deltas, openGym sessions/PRs, Curbox focus starts), Weekly Boss defeat run completion, +1 SP rewards, monotonic story unlocks, and `HabitatUiConfig.unlockedBossThemeIds` sync.
- `TodayScreen.kt` (upgraded Weekly Boss peek card with `DungeonMiniPathBar` + steps ready), `PulseScreen.kt` (embedded `RunRecapCard`), `MainActivity.kt` (switched to `JourneyScreen`, initialized active dungeon run, wired boss-defeat & Curbox focus signals), `res/values/strings.xml`, `HabitatInfoTest.kt`, `HabitatRepositoryLogicTest.kt`, `README.md`, and `docs/adr/0007-design-system-stipple-canvas-and-rpg.md`.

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
