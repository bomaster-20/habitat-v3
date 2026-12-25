# ADR-0004: AGP 9.x Built-In Kotlin, CI Hygiene & Release-Only Single-DEX Gate

- **Status:** Accepted (Pre-Slice 0, 2026-12-25)
- **Context:** AGP 9.0+ changed plugin wiring and CI defaults shifted in late 2026; unshrunk debug builds naturally exceed 64k method refs and cannot pass single-DEX gates.
- **Decision:**
  1. Use **AGP 9.5.x** (requires Gradle 9.6.0+, JDK 21, Android Studio Rabbit 2/3; fall back to AGP 9.0–9.2 only if local Studio lags) with **built-in Kotlin**—do NOT apply `org.jetbrains.kotlin.android` or legacy `applicationVariants` DSL.
  2. Centralize versions in `gradle/libs.versions.toml` and build rules in `build-logic/`.
  3. Pin stable libraries: `material3:1.5.0`, `connect-client:1.1.0`, `kizitonwose/Calendar:2.10.1`.
  4. Gate **R8 full-mode** (zero missing rules) and **exact single-DEX (`classes.dex` count == 1)** on `:app:assembleRelease` ONLY inside GitHub Actions.
  5. Use `actions/checkout@v7`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6` with `cache-provider: basic` (MIT license, avoiding v6's proprietary default), and `actions/upload-artifact@v7`.
- **Consequences:** Fast, reproducible CI from Commit #1 with zero signing secrets required until Slice 5.