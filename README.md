# Habitat Companion V3 (`habitat-v3`)

Clean-base, modular, local-first Android companion hub (`com.habitat.companion.v3`) licensed under **AGPL-3.0-or-later**. Installs side-by-side with V2 (`habitat-companion-V2`, frozen as read-only reference).

> **Note for AI tools:** Do **not** import this repository into Google AI Studio **Build mode** (Build mode enforces single-module Android projects, lacks Android GitHub export, and can overwrite docs-only repos). Use **AI Studio Playground** with `.agents/AGENTS.md` in System Instructions and the ADRs below attached.

## Repo Map & Read Order (For Humans & Agents)

1. **[`.agents/AGENTS.md`](.agents/AGENTS.md)** — Canonical guardrails, module topology, agent routing, and Definition of Done.
2. **[`docs/adr/`](docs/adr/)** — Architecture Decision Records (frozen before Slice 0):
   - [`0001-clean-base-package-and-license.md`](docs/adr/0001-clean-base-package-and-license.md) — Clean repo, side-by-side package ID, `AGPL-3.0-or-later`
   - [`0002-module-topology-and-local-first-sync.md`](docs/adr/0002-module-topology-and-local-first-sync.md) — Multi-module spoke layout, no backend, foreground-only sync
   - [`0003-hybrid-plugins-and-immutable-locks.md`](docs/adr/0003-hybrid-plugins-and-immutable-locks.md) — Dormant Tier-1 spokes, declarative Tier-2 Hub, no lock bypass, read-only Anki
   - [`0004-agp9-toolchain-r8-and-single-dex.md`](docs/adr/0004-agp9-toolchain-r8-and-single-dex.md) — AGP 9.x built-in Kotlin, CI caching, release-only single-DEX gate
   - [`0005-privacy-finance-parsing-and-drive-backup.md`](docs/adr/0005-privacy-finance-parsing-and-drive-backup.md) — On-device Egypt SMS/InstaPay parsing + allow-list Drive backups excluding API keys
   - [`0006-encrypted-lan-qr-pairing.md`](docs/adr/0006-encrypted-lan-qr-pairing.md) — Encrypted phone ↔ tablet LAN QR pairing
   - [`0007-design-system-stipple-canvas-and-rpg.md`](docs/adr/0007-design-system-stipple-canvas-and-rpg.md) — 80/20 M3E + Curbox theme, `StippleCanvas`, `ParticleEmitter`, Milestone Bosses
3. **[`NOTICE.md`](NOTICE.md)** & **[`LICENSE`](LICENSE)** — AGPL-3.0-or-later and verified upstream notices.
4. **[`.github/workflows/ci.yml`](.github/workflows/ci.yml)** — Test, lint, R8 release build, and single-DEX verification gate.
5. **[`docs/reference/`](docs/reference/)** — 15 snapshotted upstream contract/reference docs (Curbox, Tasks.org, openGym, PennyWise, AnkiDroid `FlashCardsContract.kt`, Health Connect records).
6. **[`docs/fixtures/`](docs/fixtures/)** — Sanitized test fixtures drop zone (`opengym/` and `finance-sms/`). Never commit unredacted personal data.

## Status

- **Current phase:** Pre-Slice 0 docs freeze (DIG206 exam break: Dec 26–30, 2026).
- **Slice 0 kickoff:** Dec 31, 2026 (`gradle/libs.versions.toml`, `build-logic/`, `gradlew`, `.gitattributes` ready, empty multi-module tree).
- **Expected CI state right now:** Red X on `chmod +x gradlew` until Slice 0 commits the Gradle wrapper.
- **Open decision before Slice 0:** Confirm **CI-first** builds vs. **side-by-side Temurin JDK 21 + headless Android SDK** locally (keeping global JDK 25 untouched).