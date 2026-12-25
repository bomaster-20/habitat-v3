# ADR-0002: Modular Spoke Topology & Local-First Foreground-Only Sync

- **Status:** Accepted (Pre-Slice 0, 2026-12-25)
- **Context:** A monolithic hub makes builds brittle, couples third-party contracts, and encourages battery-draining background polling.
- **Decision:**
  1. Partition into thin `:app`, pure-Kotlin `:core:domain`, `:core:data`, `:core:design`, dormant `:int:*` spokes (`:int:curbox`, `:int:tasks`, `:int:calendar`, `:int:anki`, `:int:fitness`, `:int:health-connect`, `:int:finance-alerts`), and thin `:feature:*` modules (`:feature:rpg`, `:feature:budget`, plus shell/daily views).
  2. Enforce zero hosted backend, zero user accounts, and **foreground-only event syncing** (on lifecycle resume or explicit user pull), eliminating background daemons and Play background-health declarations.
  3. Keep `:core:domain` 100% free of Android SDK imports so boss math, loot tables, and finance dedup run as fast JVM unit tests.
- **Consequences:** Clean compilation boundaries and strong battery life. Cross-app changes appear on next foreground resume rather than via continuous push daemons.