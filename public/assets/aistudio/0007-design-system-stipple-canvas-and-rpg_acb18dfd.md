# ADR-0007: 80/20 Hybrid Design System, Living StippleCanvas & Milestone Bosses

- **Status:** Accepted (Pre-Slice 0, 2026-12-25)
- **Context:** Pure Material defaults feel flat and generic, while heavy decorative shaders hurt battery life and PaperMatte readability; punitive streaks cause burnout during med-school exam weeks.
- **Decision:**
  1. **80% Material 3 Expressive (`material3:1.5.0`):** `MaterialExpressiveTheme`, bounce-heavy `MotionScheme.expressive()`, connected `ButtonGroup` / `ToggleButton` / `SplitButton`, `Modifier.graphicsLayer` spring physics, shape morphing, `ShortNavigationBar` (S21 FE) ↔ `WideNavigationRail` (Honor Pad 10). Isolate experimental APIs (`MaterialShapes`, `LoadingIndicator`) inside `:core:design`.
  2. **20% Curbox Identity:** True AMOLED `#000000` dark / warm Paper light theme (high legibility on Honor Pad 10 PaperMatte), `1px` hairlines, tabular numerals (`"tnum"`).
  3. **Hero Visuals:** Multi-layer living breathing **`StippleCanvas`** for hero moments + **`ParticleEmitter`** for celebration reveals. Offscreen-cached, particle-capped, paused off-screen, and respecting `animator_duration_scale == 0`.
  4. **Activity Heatmap:** `kizitonwose/Calendar` `2.10.1` GitHub-style heatmap combining tasks, Anki reviews, and workouts.
  5. **`:feature:rpg` Loop:** **Weekly Milestone Bosses** (3–5 starter bosses), **PR / Frog crits** (openGym PRs & priority tasks), guaranteed **Golden Relic Caches** (Megabonk-style choices) with `ParticleEmitter` + haptic-stop reveal, seeded RNG for deterministic tests, and **zero punishment on exam-week resets**.
- **Consequences:** Tactile, cohesive visual identity tailored to both AMOLED and PaperMatte displays, paired with an encouraging gamification loop that survives heavy exam blocks.