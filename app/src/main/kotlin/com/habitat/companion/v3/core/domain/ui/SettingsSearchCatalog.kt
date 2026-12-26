package com.habitat.companion.v3.core.domain.ui

import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.shell.ControlShellSearchMapping
import com.habitat.companion.v3.core.domain.shell.ControlShellSection
import java.util.Locale

/**
 * Pure-Kotlin Information Architecture & Instant Global Settings Search catalog (Slice 5D).
 *
 * ZERO android.* imports allowed anywhere inside core/domain/.
 */
enum class HubCategoryId(
    val title: String,
    val shortTitle: String,
    val subtitle: String,
    val supportsReset: Boolean = false
) {
    APPEARANCE(
        title = "Appearance & Theme",
        shortTitle = "Appearance",
        subtitle = "Simple Mode, presets, reroll, hex colors, backgrounds",
        supportsReset = true
    ),
    LAYOUT(
        title = "Layout, Shapes & Type",
        shortTitle = "Layout & Type",
        subtitle = "Borders, corners, RPG pixel shapes, spacing, fonts",
        supportsReset = true
    ),
    MOTION(
        title = "Motion & Physics",
        shortTitle = "Motion",
        subtitle = "Motion scale, button bounce, haptics, playground",
        supportsReset = true
    ),
    NAVIGATION(
        title = "Navigation",
        shortTitle = "Navigation",
        subtitle = "Tab picker, chrome style, label mode, order",
        supportsReset = true
    ),
    INTEGRATIONS(
        title = "Integrations & Setup",
        shortTitle = "Integrations",
        subtitle = "7 spokes, live status, setup wizards, install links",
        supportsReset = false
    ),
    RPG(
        title = "RPG & Dungeon",
        shortTitle = "RPG",
        subtitle = "Journey tab, Boss Themes, exam-week reset, Skill Tree",
        supportsReset = false
    ),
    PRIVACY_AI(
        title = "AI, Privacy & Backups",
        shortTitle = "Privacy & AI",
        subtitle = "BYOK Gemini vault, finance parser, extensions, JSON backup",
        supportsReset = false
    )
}

enum class SearchTargetAction {
    CATEGORY,
    SPOKE_WIZARD,
    SYNERGY_MAP,
    SETUP_CHECKLIST,
    JOURNEY_MAP,
    JOURNEY_SKILL_TREE,
    DRY_RUN_PARSER
}

data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val category: HubCategoryId,
    val subtitle: String,
    val keywords: Set<String>,
    val targetRoute: String,
    val targetHighlightKey: String,
    val action: SearchTargetAction = SearchTargetAction.CATEGORY,
    val spokeId: IntegrationId? = null
)

fun SettingsSearchEntry.targetShellSection(): ControlShellSection =
    ControlShellSearchMapping.sectionFor(category)

data class RankedSearchResult(
    val entry: SettingsSearchEntry,
    val score: Int
)

object SettingsSearchCatalog {

    val quickSuggestions: List<String> = listOf(
        "bounce",
        "amoled",
        "anki",
        "instapay",
        "gemini",
        "pill",
        "pixel",
        "setup"
    )

    val allEntries: List<SettingsSearchEntry> = listOf(
        // ── 1. Appearance & Theme ────────────────────────────────────────────
        SettingsSearchEntry(
            id = "simple_mode",
            title = "Simple Mode",
            category = HubCategoryId.APPEARANCE,
            subtitle = "Calm flat layout without overwriting saved sliders",
            keywords = setOf("simple", "calm", "flat", "minimal", "dig206", "toggle", "distraction"),
            targetRoute = HubCategoryId.APPEARANCE.name,
            targetHighlightKey = "simple_mode"
        ),
        SettingsSearchEntry(
            id = "theme_reroll",
            title = "Theme Reroll & Undo",
            category = HubCategoryId.APPEARANCE,
            subtitle = "Generate a seeded harmonious palette with WCAG contrast",
            keywords = setOf("reroll", "random", "shuffle", "palette", "color", "colour", "harmony", "undo", "generate"),
            targetRoute = HubCategoryId.APPEARANCE.name,
            targetHighlightKey = "theme_reroll"
        ),
        SettingsSearchEntry(
            id = "built_in_presets",
            title = "Built-In Theme Presets",
            category = HubCategoryId.APPEARANCE,
            subtitle = "M3E Cranked, DIG206 Minimal, AMOLED Void, PaperMatte Desk",
            keywords = setOf("preset", "presets", "amoled", "void", "paper", "papermatte", "cranked", "minimal", "dark", "light", "theme"),
            targetRoute = HubCategoryId.APPEARANCE.name,
            targetHighlightKey = "built_in_presets"
        ),
        SettingsSearchEntry(
            id = "boss_theme_slots",
            title = "Boss Theme Unlocks",
            category = HubCategoryId.APPEARANCE,
            subtitle = "Obsidian Ember (1 defeat) and Linen Sage (2 defeats)",
            keywords = setOf("boss", "theme", "unlock", "obsidian", "ember", "linen", "sage", "reward"),
            targetRoute = HubCategoryId.APPEARANCE.name,
            targetHighlightKey = "boss_theme_slots"
        ),
        SettingsSearchEntry(
            id = "palette_mode",
            title = "Palette Mode",
            category = HubCategoryId.APPEARANCE,
            subtitle = "System, AMOLED Dark (#000000), Warm Paper, Dynamic, DIY Hex",
            keywords = setOf("palette", "mode", "system", "amoled", "black", "dark", "warm", "paper", "dynamic", "wallpaper", "material you", "color"),
            targetRoute = HubCategoryId.APPEARANCE.name,
            targetHighlightKey = "palette_mode"
        ),
        SettingsSearchEntry(
            id = "diy_hex_colors",
            title = "DIY #RRGGBB Hex Colors & WCAG Check",
            category = HubCategoryId.APPEARANCE,
            subtitle = "Edit accent, secondary, background, and surface hex codes",
            keywords = setOf("hex", "rrggbb", "rgb", "color", "colour", "accent", "secondary", "background", "surface", "wcag", "contrast", "diy", "custom"),
            targetRoute = HubCategoryId.APPEARANCE.name,
            targetHighlightKey = "diy_hex_colors"
        ),
        SettingsSearchEntry(
            id = "background_style",
            title = "Background Style",
            category = HubCategoryId.APPEARANCE,
            subtitle = "Solid, Tinted Gradient, or Animated Liquid Gradient",
            keywords = setOf("background", "solid", "tinted", "gradient", "liquid", "wallpaper", "amoled"),
            targetRoute = HubCategoryId.APPEARANCE.name,
            targetHighlightKey = "background_style"
        ),
        SettingsSearchEntry(
            id = "vibrancy",
            title = "Color Vibrancy",
            category = HubCategoryId.APPEARANCE,
            subtitle = "Adjust accent saturation strength (0.2x–1.4x)",
            keywords = setOf("vibrancy", "saturation", "color", "intensity", "vivid", "muted"),
            targetRoute = HubCategoryId.APPEARANCE.name,
            targetHighlightKey = "vibrancy"
        ),
        SettingsSearchEntry(
            id = "stipple_opacity",
            title = "Stipple Opacity",
            category = HubCategoryId.APPEARANCE,
            subtitle = "Tune offscreen-cached stipple dot texture intensity",
            keywords = setOf("stipple", "dots", "texture", "opacity", "canvas", "grain"),
            targetRoute = HubCategoryId.APPEARANCE.name,
            targetHighlightKey = "stipple_opacity"
        ),
        SettingsSearchEntry(
            id = "gradient_speed",
            title = "Gradient Speed",
            category = HubCategoryId.APPEARANCE,
            subtitle = "Control liquid gradient drift speed (paused in Simple Mode)",
            keywords = setOf("gradient", "speed", "liquid", "slow", "fast", "drift"),
            targetRoute = HubCategoryId.APPEARANCE.name,
            targetHighlightKey = "gradient_speed"
        ),

        // ── 2. Layout, Shapes & Type ─────────────────────────────────────────
        SettingsSearchEntry(
            id = "border_style_width",
            title = "Border Style & Width",
            category = HubCategoryId.LAYOUT,
            subtitle = "None, Hairline, or Accent borders (0–3 dp)",
            keywords = setOf("border", "hairline", "outline", "stroke", "width", "1px"),
            targetRoute = HubCategoryId.LAYOUT.name,
            targetHighlightKey = "border_style_width"
        ),
        SettingsSearchEntry(
            id = "corner_radius",
            title = "Card Corner Radius",
            category = HubCategoryId.LAYOUT,
            subtitle = "Roundness of cards and surfaces (0–28 dp)",
            keywords = setOf("corner", "radius", "round", "rounded", "sharp", "shape"),
            targetRoute = HubCategoryId.LAYOUT.name,
            targetHighlightKey = "corner_radius"
        ),
        SettingsSearchEntry(
            id = "segmented_lists",
            title = "Animated Segmented Lists",
            category = HubCategoryId.LAYOUT,
            subtitle = "Group stacked list cards with dynamic outer/inner radii",
            keywords = setOf("segmented", "list", "grouped", "card", "expressive", "morph"),
            targetRoute = HubCategoryId.LAYOUT.name,
            targetHighlightKey = "segmented_lists"
        ),
        SettingsSearchEntry(
            id = "rpg_pixel_shapes",
            title = "Pixelated RPG Shapes",
            category = HubCategoryId.LAYOUT,
            subtitle = "Switch cards and dungeon sigils to crisp 2D stepped geometry",
            keywords = setOf("pixel", "pixelated", "rpg", "chamfer", "retro", "dungeon", "shape", "sigil", "stepped"),
            targetRoute = HubCategoryId.LAYOUT.name,
            targetHighlightKey = "rpg_pixel_shapes"
        ),
        SettingsSearchEntry(
            id = "spacing_grid",
            title = "Padding, Gap, Max Width & Honor Pad Columns",
            category = HubCategoryId.LAYOUT,
            subtitle = "Tune density and multi-column tablet layout (1–3 col)",
            keywords = setOf("padding", "gap", "spacing", "width", "max", "tablet", "honor pad", "columns", "grid", "density", "layout"),
            targetRoute = HubCategoryId.LAYOUT.name,
            targetHighlightKey = "spacing_grid"
        ),
        SettingsSearchEntry(
            id = "font_mood_scale",
            title = "Font Mood & Scale",
            category = HubCategoryId.LAYOUT,
            subtitle = "System, Geometric, or Mono Accent typography (0.85x–1.25x)",
            keywords = setOf("font", "type", "typography", "text", "size", "scale", "mono", "geometric", "space grotesk", "inter"),
            targetRoute = HubCategoryId.LAYOUT.name,
            targetHighlightKey = "font_mood_scale"
        ),

        // ── 3. Motion & Physics ──────────────────────────────────────────────
        SettingsSearchEntry(
            id = "motion_scale",
            title = "Motion Scale",
            category = HubCategoryId.MOTION,
            subtitle = "Global animation speed multiplier (honors Reduced Motion)",
            keywords = setOf("motion", "animation", "speed", "spring", "reduced", "kinematic", "physics", "slow"),
            targetRoute = HubCategoryId.MOTION.name,
            targetHighlightKey = "motion_scale"
        ),
        SettingsSearchEntry(
            id = "button_expressiveness",
            title = "Button Expressiveness",
            category = HubCategoryId.MOTION,
            subtitle = "Spring bounce and press-scale intensity (0.0x–1.5x)",
            keywords = setOf("bounce", "bouncy", "spring", "kinematic", "expressiveness", "button", "press", "squish", "physics"),
            targetRoute = HubCategoryId.MOTION.name,
            targetHighlightKey = "button_expressiveness"
        ),
        SettingsSearchEntry(
            id = "tactile_haptics",
            title = "Tactile Haptics",
            category = HubCategoryId.MOTION,
            subtitle = "Subtle vibration ticks on taps, switches, and dungeon steps",
            keywords = setOf("haptics", "vibration", "tactile", "feedback", "buzz"),
            targetRoute = HubCategoryId.MOTION.name,
            targetHighlightKey = "tactile_haptics"
        ),
        SettingsSearchEntry(
            id = "physics_playground",
            title = "Live Physics Playground",
            category = HubCategoryId.MOTION,
            subtitle = "Test spring buttons, toggles, dropdowns, and cards live",
            keywords = setOf("playground", "sandbox", "test", "preview", "bounce", "spring", "kinematic", "squish"),
            targetRoute = HubCategoryId.MOTION.name,
            targetHighlightKey = "physics_playground"
        ),

        // ── 4. Navigation ────────────────────────────────────────────────────
        SettingsSearchEntry(
            id = "nav_chrome_style",
            title = "Navigation Chrome Style",
            category = HubCategoryId.NAVIGATION,
            subtitle = "Docked Bar, Floating Pill (Spring), or Tablet Rail Auto",
            keywords = setOf("nav", "navigation", "chrome", "pill", "floating", "docked", "bar", "rail", "tablet", "tab"),
            targetRoute = HubCategoryId.NAVIGATION.name,
            targetHighlightKey = "nav_chrome_style"
        ),
        SettingsSearchEntry(
            id = "nav_label_mode",
            title = "Navigation Label Mode",
            category = HubCategoryId.NAVIGATION,
            subtitle = "Always Show, Selected Only, or Icon Only",
            keywords = setOf("nav", "label", "icon", "text", "tab", "hide", "show"),
            targetRoute = HubCategoryId.NAVIGATION.name,
            targetHighlightKey = "nav_label_mode"
        ),
        SettingsSearchEntry(
            id = "nav_start_tab",
            title = "Landing Tab",
            category = HubCategoryId.NAVIGATION,
            subtitle = "Choose which visible destination opens at launch",
            keywords = setOf("start", "landing", "home", "default", "tab", "launch", "nav"),
            targetRoute = HubCategoryId.NAVIGATION.name,
            targetHighlightKey = "nav_start_tab"
        ),
        SettingsSearchEntry(
            id = "nav_tab_builder",
            title = "Tab Picker & Reorder",
            category = HubCategoryId.NAVIGATION,
            subtitle = "Show, hide, and reorder tabs (HUB locked ON for safety)",
            keywords = setOf("tab", "tabs", "order", "reorder", "hide", "show", "module", "filter", "hub", "nav", "navigation", "pill", "rail"),
            targetRoute = HubCategoryId.NAVIGATION.name,
            targetHighlightKey = "nav_tab_builder"
        ),

        // ── 5. Integrations & Setup ──────────────────────────────────────────
        SettingsSearchEntry(
            id = "setup_checklist",
            title = "Get Habitat Ready (Setup Checklist)",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "Core checklist and all optional spoke setups in one view",
            keywords = setOf("setup", "ready", "checklist", "onboarding", "guide", "wizard", "install", "how to", "start"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "setup_checklist_card",
            action = SearchTargetAction.SETUP_CHECKLIST
        ),
        SettingsSearchEntry(
            id = "synergy_overview",
            title = "How Everything Ties Together (Synergy Map)",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "Visual loop of all 7 spokes, install links, and wizards",
            keywords = setOf("synergy", "map", "ties", "loop", "overview", "setup", "wizard", "install", "connections"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "synergy_overview_card",
            action = SearchTargetAction.SYNERGY_MAP
        ),
        SettingsSearchEntry(
            id = "spoke_curbox",
            title = "Curbox Setup & Focus Lock",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "Immutable Binder AIDL v7 bridge (zero bypass/pause controls)",
            keywords = setOf("curbox", "focus", "lock", "no bypass", "bypass", "aidl", "commitment", "anti uninstall", "wizard", "install"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "spoke_curbox",
            action = SearchTargetAction.SPOKE_WIZARD,
            spokeId = IntegrationId.CURBOX
        ),
        SettingsSearchEntry(
            id = "spoke_anki",
            title = "AnkiDroid Setup (Read-Only)",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "Enable AnkiDroid API in settings • pulls review deltas with zero writes",
            keywords = setOf("anki", "ankidroid", "deck", "flashcard", "review", "read only", "api", "enable ankidroid api", "wizard", "install"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "spoke_anki",
            action = SearchTargetAction.SPOKE_WIZARD,
            spokeId = IntegrationId.ANKI
        ),
        SettingsSearchEntry(
            id = "spoke_tasks",
            title = "Tasks.org Setup (Read-Only)",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "Sync external tasks via OpenTasks (READ_TASKS only)",
            keywords = setOf("tasks", "tasks.org", "opentasks", "todo", "read only", "wizard", "install"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "spoke_tasks",
            action = SearchTargetAction.SPOKE_WIZARD,
            spokeId = IntegrationId.TASKS
        ),
        SettingsSearchEntry(
            id = "spoke_calendar",
            title = "Device Calendar Setup",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "Read-only today agenda & timeline strip (READ_CALENDAR)",
            keywords = setOf("calendar", "agenda", "schedule", "lecture", "exam", "read only", "timeline", "wizard"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "spoke_calendar",
            action = SearchTargetAction.SPOKE_WIZARD,
            spokeId = IntegrationId.CALENDAR
        ),
        SettingsSearchEntry(
            id = "spoke_opengym",
            title = "openGym Workout Importer",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "Zero-permission SAF JSON backup import & PR Crit boss damage",
            keywords = setOf("opengym", "gym", "workout", "fitness", "pr", "crit", "json", "saf", "wizard", "install"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "spoke_fitness_opengym",
            action = SearchTargetAction.SPOKE_WIZARD,
            spokeId = IntegrationId.FITNESS_OPENGYM
        ),
        SettingsSearchEntry(
            id = "spoke_health_connect",
            title = "Health Connect Setup",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "Foreground-only steps, sleep, exercise, HR, and calories reads",
            keywords = setOf("health", "health connect", "steps", "sleep", "heart rate", "calories", "read only", "wizard", "install"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "spoke_health_connect",
            action = SearchTargetAction.SPOKE_WIZARD,
            spokeId = IntegrationId.HEALTH_CONNECT
        ),
        SettingsSearchEntry(
            id = "spoke_finance_alerts",
            title = "Egypt Finance Alerts Setup",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "CIB Arabic, InstaPay, Telda, myCIB, NBE • Allow restricted settings guide",
            keywords = setOf("cib", "instapay", "telda", "mycib", "nbe", "egypt", "finance", "bank", "sms", "notification", "restricted", "allow restricted settings", "egp", "budget", "ledger", "wizard"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "spoke_finance_alerts",
            action = SearchTargetAction.SPOKE_WIZARD,
            spokeId = IntegrationId.FINANCE_ALERTS
        ),
        SettingsSearchEntry(
            id = "faq_restricted_settings",
            title = "FAQ: Allow Restricted Settings (Notification Access)",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "Android 13+ requires App Info → ⋮ → Allow restricted settings before enabling Finance Notification Access",
            keywords = setOf("restricted", "allow restricted settings", "notification", "listener", "sideload", "apk", "sms", "cib", "instapay", "telda", "faq", "help", "troubleshoot"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "spoke_finance_alerts",
            action = SearchTargetAction.SPOKE_WIZARD,
            spokeId = IntegrationId.FINANCE_ALERTS
        ),
        SettingsSearchEntry(
            id = "faq_anki_api",
            title = "FAQ: Enable AnkiDroid API",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "In AnkiDroid open Settings → Advanced → Enable AnkiDroid API",
            keywords = setOf("anki", "ankidroid", "api", "deck", "enable", "permission", "read only", "faq", "help", "troubleshoot"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "spoke_anki",
            action = SearchTargetAction.SPOKE_WIZARD,
            spokeId = IntegrationId.ANKI
        ),
        SettingsSearchEntry(
            id = "faq_curbox_immutable",
            title = "FAQ: Why Curbox Has No Bypass",
            category = HubCategoryId.INTEGRATIONS,
            subtitle = "Habitat intentionally exposes zero pause, skip, or unlock methods",
            keywords = setOf("curbox", "no bypass", "bypass", "pause", "skip", "unlock", "lock", "turn off locks", "faq", "help"),
            targetRoute = HubCategoryId.INTEGRATIONS.name,
            targetHighlightKey = "spoke_curbox",
            action = SearchTargetAction.SPOKE_WIZARD,
            spokeId = IntegrationId.CURBOX
        ),

        // ── 6. RPG & Dungeon ─────────────────────────────────────────────────
        SettingsSearchEntry(
            id = "rpg_journey_pin",
            title = "Pin or Unpin Journey Tab",
            category = HubCategoryId.RPG,
            subtitle = "Toggle the Journey (Dungeon Map & Bosses) destination in nav",
            keywords = setOf("journey", "dungeon", "map", "boss", "pin", "unpin", "tab", "rpg"),
            targetRoute = HubCategoryId.RPG.name,
            targetHighlightKey = "rpg_journey_pin"
        ),
        SettingsSearchEntry(
            id = "rpg_pixel_shortcut",
            title = "RPG Pixel Accents",
            category = HubCategoryId.RPG,
            subtitle = "Toggle crisp 2D stepped shapes for dungeon sigils & cards",
            keywords = setOf("pixel", "rpg", "dungeon", "sigil", "retro", "shape", "chamfer"),
            targetRoute = HubCategoryId.RPG.name,
            targetHighlightKey = "rpg_pixel_shortcut"
        ),
        SettingsSearchEntry(
            id = "rpg_boss_themes",
            title = "Boss Theme Unlock Progress",
            category = HubCategoryId.RPG,
            subtitle = "Track real Weekly Boss defeats unlocking Obsidian Ember & Linen Sage",
            keywords = setOf("boss", "theme", "unlock", "obsidian", "linen", "sage", "defeat", "progress", "rpg"),
            targetRoute = HubCategoryId.RPG.name,
            targetHighlightKey = "rpg_boss_themes"
        ),
        SettingsSearchEntry(
            id = "rpg_exam_reset",
            title = "Exam-Week Soft Reset",
            category = HubCategoryId.RPG,
            subtitle = "Zero-punishment weekly boss HP reset for heavy exam weeks",
            keywords = setOf("exam", "reset", "soft reset", "punishment", "streak", "shield", "boss", "rpg"),
            targetRoute = HubCategoryId.RPG.name,
            targetHighlightKey = "rpg_exam_reset"
        ),
        SettingsSearchEntry(
            id = "rpg_open_map",
            title = "Open Dungeon Map & Weekly Boss",
            category = HubCategoryId.RPG,
            subtitle = "Jump directly to the 6-layer procedural 2D map",
            keywords = setOf("dungeon", "map", "boss", "weekly", "journey", "run", "steps", "open", "rpg"),
            targetRoute = HubCategoryId.RPG.name,
            targetHighlightKey = "rpg_open_map",
            action = SearchTargetAction.JOURNEY_MAP
        ),
        SettingsSearchEntry(
            id = "rpg_open_skills",
            title = "Open Dual Skill Tree",
            category = HubCategoryId.RPG,
            subtitle = "Jump directly to FOCUS, DISCIPLINE & RESILIENCE graph/list",
            keywords = setOf("skill", "tree", "skills", "points", "sp", "focus", "discipline", "resilience", "boon", "rpg"),
            targetRoute = HubCategoryId.RPG.name,
            targetHighlightKey = "rpg_open_skills",
            action = SearchTargetAction.JOURNEY_SKILL_TREE
        ),

        // ── 7. AI, Privacy & Backups ─────────────────────────────────────────
        SettingsSearchEntry(
            id = "ai_byok_gemini",
            title = "BYOK Gemini Rewards & AES Vault",
            category = HubCategoryId.PRIVACY_AI,
            subtitle = "Optional opt-in task scoring with AndroidKeyStore AES-256-GCM key vault",
            keywords = setOf("gemini", "ai", "byok", "api", "key", "vault", "keystore", "aes", "reward", "evaluate", "model", "privacy"),
            targetRoute = HubCategoryId.PRIVACY_AI.name,
            targetHighlightKey = "ai_byok_gemini"
        ),
        SettingsSearchEntry(
            id = "finance_dry_run_parser",
            title = "Dry-Run Egypt Finance Parser",
            category = HubCategoryId.PRIVACY_AI,
            subtitle = "Test synthetic CIB, InstaPay, Telda, myCIB, NBE alerts in memory",
            keywords = setOf("dry run", "parser", "test", "cib", "instapay", "telda", "mycib", "nbe", "sms", "finance", "egp", "paste"),
            targetRoute = HubCategoryId.PRIVACY_AI.name,
            targetHighlightKey = "finance_dry_run_parser",
            action = SearchTargetAction.DRY_RUN_PARSER
        ),
        SettingsSearchEntry(
            id = "tier2_extensions",
            title = "Declarative Tier-2 Extensions",
            category = HubCategoryId.PRIVACY_AI,
            subtitle = "Offline manifest validator (SHA-256, poison-key & zero-DEX guard)",
            keywords = setOf("extension", "extensions", "tier 2", "manifest", "json", "sha256", "offline", "plugin", "declarative"),
            targetRoute = HubCategoryId.PRIVACY_AI.name,
            targetHighlightKey = "tier2_extensions"
        ),
        SettingsSearchEntry(
            id = "saf_app_backup",
            title = "Local JSON Backup (Export / Import)",
            category = HubCategoryId.PRIVACY_AI,
            subtitle = "Allow-list schema v1 backup via Android SAF (secrets excluded)",
            keywords = setOf("backup", "export", "import", "restore", "json", "saf", "local", "data", "save", "privacy"),
            targetRoute = HubCategoryId.PRIVACY_AI.name,
            targetHighlightKey = "saf_app_backup"
        ),
        SettingsSearchEntry(
            id = "saf_ui_preset",
            title = "UI Preset JSON Export / Import",
            category = HubCategoryId.PRIVACY_AI,
            subtitle = "Share or back up your active Customization Studio preset",
            keywords = setOf("preset", "ui", "theme", "export", "import", "json", "saf", "share"),
            targetRoute = HubCategoryId.PRIVACY_AI.name,
            targetHighlightKey = "saf_ui_preset"
        ),
        SettingsSearchEntry(
            id = "lan_qr_sync",
            title = "LAN QR Sync (Phone ↔ Tablet)",
            category = HubCategoryId.PRIVACY_AI,
            subtitle = "Encrypted ECDH P-256 + AES-256-GCM Wi-Fi sync & paired device revocation",
            keywords = setOf("qr", "lan", "pair", "pairing", "tablet", "honor", "sync", "revoke", "wifi", "ecdh", "device", "phone"),
            targetRoute = HubCategoryId.PRIVACY_AI.name,
            targetHighlightKey = "lan_qr_sync"
        ),
        SettingsSearchEntry(
            id = "encrypted_hbtenc_backup",
            title = "Encrypted Backup (.hbtenc)",
            category = HubCategoryId.PRIVACY_AI,
            subtitle = "Passphrase-protected PBKDF2-HMAC-SHA256 + AES-256-GCM local backup",
            keywords = setOf("encrypt", "encrypted", "hbtenc", "passphrase", "aes", "pbkdf2", "backup", "export", "import", "privacy"),
            targetRoute = HubCategoryId.PRIVACY_AI.name,
            targetHighlightKey = "encrypted_hbtenc_backup"
        ),
        SettingsSearchEntry(
            id = "google_drive_appdata",
            title = "Google Drive appDataFolder",
            category = HubCategoryId.PRIVACY_AI,
            subtitle = "Host-pinned REST client seam for encrypted cloud backups (scope drive.appdata)",
            keywords = setOf("drive", "google drive", "appdata", "appdatafolder", "cloud", "oauth", "backup", "encrypt", "hbtenc"),
            targetRoute = HubCategoryId.PRIVACY_AI.name,
            targetHighlightKey = "google_drive_appdata"
        ),
        SettingsSearchEntry(
            id = "licenses_version",
            title = "Licenses & Version Summary",
            category = HubCategoryId.PRIVACY_AI,
            subtitle = "AGPL-3.0-or-later, Room v6, package ID, and release info",
            keywords = setOf("license", "licenses", "agpl", "version", "about", "privacy", "notice", "package"),
            targetRoute = HubCategoryId.PRIVACY_AI.name,
            targetHighlightKey = "licenses_version"
        )
    )
}

object SettingsSearchEngine {

    private val synonymGroups: List<Set<String>> = listOf(
        setOf("color", "colour", "palette", "hex", "hue", "tint"),
        setOf("bounce", "bouncy", "spring", "kinematic", "expressive", "squish"),
        setOf("nav", "navigation", "tab", "tabs", "bar", "pill", "rail"),
        setOf("setup", "wizard", "install", "onboard", "checklist", "guide"),
        setOf("backup", "export", "import", "restore", "save"),
        setOf("ai", "gemini", "llm", "key", "vault", "api"),
        setOf("finance", "bank", "sms", "cib", "instapay", "telda", "egp", "budget"),
        setOf("pixel", "retro", "rpg", "dungeon", "boss", "skill"),
        setOf("dark", "amoled", "black", "void"),
        setOf("light", "paper", "papermatte", "warm")
    )

    fun search(
        query: String,
        entries: List<SettingsSearchEntry> = SettingsSearchCatalog.allEntries
    ): List<RankedSearchResult> {
        val normalizedQuery = query.trim().lowercase(Locale.ROOT)
        if (normalizedQuery.isEmpty()) return emptyList()

        val tokens = normalizedQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        return entries.mapNotNull { entry ->
            val score = scoreEntry(entry, normalizedQuery, tokens)
            if (score > 0) RankedSearchResult(entry, score) else null
        }.sortedWith(
            compareByDescending<RankedSearchResult> { it.score }
                .thenBy { it.entry.category.ordinal }
                .thenBy { it.entry.title.lowercase(Locale.ROOT) }
        )
    }

    private fun scoreEntry(
        entry: SettingsSearchEntry,
        fullQuery: String,
        tokens: List<String>
    ): Int {
        val title = entry.title.lowercase(Locale.ROOT)
        val subtitle = entry.subtitle.lowercase(Locale.ROOT)
        val catTitle = entry.category.title.lowercase(Locale.ROOT)
        val keywords = entry.keywords.map { it.lowercase(Locale.ROOT) }

        var total = 0

        // Phrase-level bonuses
        when {
            title == fullQuery -> total += 1000
            title.startsWith(fullQuery) -> total += 700
            title.contains(fullQuery) -> total += 450
            keywords.any { it == fullQuery } -> total += 400
            keywords.any { it.contains(fullQuery) } -> total += 260
            subtitle.contains(fullQuery) -> total += 120
        }

        // Multi-token AND requirement with synonym awareness
        for (token in tokens) {
            val tokenScore = scoreSingleToken(token, title, subtitle, catTitle, keywords)
            if (tokenScore == 0) return 0
            total += tokenScore
        }

        return total
    }

    private fun scoreSingleToken(
        token: String,
        title: String,
        subtitle: String,
        catTitle: String,
        keywords: List<String>
    ): Int {
        val titleWords = title.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        val direct = when {
            titleWords.any { it == token } -> 220
            titleWords.any { it.startsWith(token) } -> 160
            title.contains(token) -> 110
            keywords.any { it == token } -> 140
            keywords.any { it.startsWith(token) } -> 95
            keywords.any { it.contains(token) } -> 70
            catTitle.contains(token) -> 55
            subtitle.contains(token) -> 40
            else -> 0
        }
        if (direct > 0) return direct

        // Synonym fallback (lower rank than direct match)
        val related = synonymGroups.asSequence()
            .filter { group -> token in group }
            .flatten()
            .filter { it != token }
            .toSet()

        if (related.isNotEmpty()) {
            for (syn in related) {
                when {
                    titleWords.any { it == syn } -> return 65
                    keywords.any { it == syn || it.contains(syn) } -> return 50
                    subtitle.contains(syn) -> return 25
                }
            }
        }
        return 0
    }
}
