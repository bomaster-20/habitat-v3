# ADR-0002: Modular Spoke Topology & Local-First Foreground-Only Sync

- **Status:** Accepted (Pre-Slice 0, 2026-12-25)
- **Context:** A monolithic hub makes builds brittle, couples third-party contracts, and encourages battery-draining background polling.
- **Decision:**
  1. Partition into thin `:app`, pure-Kotlin `:core:domain`, `:core:data`, `:core:design`, dormant `:int:*` spokes (`:int:curbox`, `:int:tasks`, `:int:calendar`, `:int:anki`, `:int:fitness`, `:int:health-connect`, `:int:finance-alerts`), and thin `:feature:*` modules (`:feature:rpg`, `:feature:budget`, plus shell/daily views).
  2. Enforce zero hosted backend, zero user accounts, and **foreground-only event syncing** (on lifecycle resume or explicit user pull), eliminating background daemons and Play background-health declarations.
  3. Keep `:core:domain` 100% free of Android SDK imports so boss math, loot tables, and finance dedup run as fast JVM unit tests.
- **Consequences:** Clean compilation boundaries and strong battery life. Cross-app changes appear on next foreground resume rather than via continuous push daemons.

- **Status Note (Slice 5B, 2026-12-25):** Added **one** manifest permission (`android.permission.INTERNET`) with `android:usesCleartextTraffic="false"` strictly for opt-in, user-initiated HTTPS requests to `https://generativelanguage.googleapis.com/` when the user enables BYOK Gemini task reward evaluation (`geminiRewardsEnabled` defaults to `false`). No background polling, hosted backend, accounts, Firebase, analytics, or telemetry were introduced; all 7 spokes remain foreground-only.

- **Status Note (Wave 1A, 2026-12-25):** Within the single `:app` module, introduced the pure-Kotlin typed event bus spine under `core/domain/bus/` (`HabitatEvent`, `HabitatEventBus`, `DefaultHabitatEventBus`, `replay = 0`) and extracted process-scoped wiring and coordinators into `app/` (`HabitatAppContainer`, `HabitatSpokeCoordinator`, `HabitatBackupCoordinator`, `HabitatNavigationHost`), slimming `MainActivity.kt` from `1,713` to `311` lines without altering Room v5, `habitatv3://pair` LAN QR sync, or foreground-only sync boundaries.