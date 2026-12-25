package com.habitat.companion.v3.feature.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatExpressiveButton
import com.habitat.companion.v3.core.design.components.HabitatExpressiveDropdown
import com.habitat.companion.v3.core.design.components.HabitatExpressiveToggle
import com.habitat.companion.v3.core.design.components.HabitatSegmentedCard
import com.habitat.companion.v3.core.design.components.SegmentPosition
import com.habitat.companion.v3.core.design.theme.HabitatMotion
import com.habitat.companion.v3.core.design.theme.LocalHabitatColors
import com.habitat.companion.v3.core.design.theme.LocalHabitatStyleTokens
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.model.IntegrationId
import com.habitat.companion.v3.core.domain.ui.HabitatUiConfig
import com.habitat.companion.v3.core.domain.ui.NavChromeStyle
import com.habitat.companion.v3.core.domain.ui.NavLabelMode
import com.habitat.companion.v3.core.domain.ui.NavigationFilterResolver
import com.habitat.companion.v3.core.domain.ui.ThemeRerollEngine
import com.habitat.companion.v3.core.domain.ui.UiDestinationId
import java.util.Locale

@Composable
internal fun StudioAccordionSection(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    position: SegmentPosition,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val reducedMotion = HabitatMotion.isReducedMotion()
    val chevronAngle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = HabitatMotion.expressiveSpring(
            motionScale = tokens.motionScale,
            expressiveness = tokens.buttonExpressiveness,
            reducedMotion = reducedMotion,
            simpleMode = tokens.simpleMode
        ),
        label = "studio_section_chevron_$testTag"
    )

    HabitatSegmentedCard(
        position = position,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = onToggle,
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag(testTag)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                        tint = if (expanded) colors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = chevronAngle }
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (reducedMotion || tokens.simpleMode) fadeIn() else expandVertically(
                    animationSpec = HabitatMotion.morphSpring(tokens.motionScale, false, false)
                ) + fadeIn(),
                exit = if (reducedMotion || tokens.simpleMode) fadeOut() else shrinkVertically(
                    animationSpec = HabitatMotion.morphSpring(tokens.motionScale, false, false)
                ) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
fun HexColorEditorRow(
    label: String,
    currentArgb: Long,
    onValidColor: (Long) -> Unit,
    testTag: String
) {
    val colors = LocalHabitatColors.current
    var text by remember(currentArgb) { mutableStateOf(ThemeRerollEngine.formatRgbHex(currentArgb)) }
    val parsed = ThemeRerollEngine.parseRgbHexOrNull(text)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color(HabitatUiConfig.ensureOpaqueArgb(parsed ?: currentArgb)))
                .border(1.dp, colors.border, CircleShape)
        )
        OutlinedTextField(
            value = text,
            onValueChange = { next ->
                val trimmed = next.take(9)
                text = trimmed
                ThemeRerollEngine.parseRgbHexOrNull(trimmed)?.let(onValidColor)
            },
            label = { Text(label) },
            placeholder = { Text("#RRGGBB") },
            singleLine = true,
            isError = parsed == null,
            modifier = Modifier
                .weight(1f)
                .testTag(testTag)
        )
    }
}

@Composable
fun WcagContrastBadge(
    backgroundHex: Long,
    surfaceHex: Long,
    accentHex: Long
) {
    val colors = LocalHabitatColors.current
    val tokens = LocalHabitatStyleTokens.current
    val fgHex = ThemeRerollEngine.pickReadableForeground(backgroundHex, surfaceHex)
    val textRatio = ThemeRerollEngine.contrastRatio(fgHex, backgroundHex)
    val accentRatio = ThemeRerollEngine.contrastRatio(accentHex, surfaceHex)
    val passText = textRatio >= ThemeRerollEngine.MIN_TEXT_CONTRAST_RATIO
    val badgeColor = if (passText) colors.positive else colors.danger

    Surface(
        shape = tokens.cardShape(12.dp),
        color = badgeColor.copy(alpha = 0.14f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (passText) "WCAG AA PASS" else "WCAG CLAMPED",
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor
            )
            Text(
                text = String.format(Locale.ROOT, "Text %.1f:1 • Accent %.1f:1", textRatio, accentRatio),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun StudioPlaygroundContent() {
    val colors = LocalHabitatColors.current
    var demoToggle by remember { mutableStateOf(true) }
    var demoChoice by remember { mutableStateOf("Balanced") }
    var tapCount by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LocalHabitatStyleTokens.current.cardShape())
            .background(colors.elevated.copy(alpha = 0.55f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "LIVE PHYSICS PLAYGROUND",
            style = MaterialTheme.typography.labelSmall,
            color = colors.gold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HabitatExpressiveButton(
                onClick = { tapCount++ },
                modifier = Modifier.weight(1f),
                testTag = "studio_playground_button"
            ) {
                Text("Squish ($tapCount)", style = MaterialTheme.typography.labelLarge)
            }
            HabitatExpressiveButton(
                onClick = { demoToggle = !demoToggle },
                outlined = true,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (demoToggle) "On" else "Off", color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Spring toggle preview", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HabitatExpressiveToggle(checked = demoToggle, onCheckedChange = { demoToggle = it })
        }
        HabitatExpressiveDropdown(
            label = "Sample expressive menu",
            options = listOf("Balanced", "Ultra Bouncy", "Paper Calm"),
            selected = demoChoice,
            optionLabel = { it },
            onSelected = { demoChoice = it },
            testTag = "studio_playground_dropdown"
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf("Grouped Row A", "Grouped Row B", "Grouped Row C").forEachIndexed { i, text ->
                HabitatSegmentedCard(
                    position = SegmentPosition.of(i, 3),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun NavigationBuilderSectionContent(
    uiConfig: HabitatUiConfig,
    enabledSpokes: Set<IntegrationId>,
    onUpdateConfig: (HabitatUiConfig) -> Unit
) {
    val colors = LocalHabitatColors.current
    var showAllModules by remember { mutableStateOf(false) }

    val filterOptions = listOf(false, true)
    HabitatExpressiveDropdown(
        label = "Destination filter",
        options = filterOptions,
        selected = showAllModules,
        optionLabel = { if (it) "Show All Destinations" else "Active Modules Only" },
        optionSubtitle = {
            if (it) "Configure tabs even before enabling their spokes"
            else "Hide tabs whose spoke is currently OFF"
        },
        onSelected = { showAllModules = it },
        testTag = "studio_nav_filter_dropdown"
    )

    HabitatExpressiveDropdown(
        label = "Navigation chrome style",
        options = NavChromeStyle.entries,
        selected = uiConfig.navChromeStyle,
        optionLabel = {
            when (it) {
                NavChromeStyle.DOCKED_BAR -> "Docked Bar"
                NavChromeStyle.FLOATING_PILL -> "Floating Pill (Spring)"
                NavChromeStyle.TABLET_RAIL_AUTO -> "Tablet Rail Auto"
            }
        },
        onSelected = { onUpdateConfig(uiConfig.copy(navChromeStyle = it)) },
        testTag = "studio_nav_chrome_dropdown"
    )

    HabitatExpressiveDropdown(
        label = "Label mode",
        options = NavLabelMode.entries,
        selected = uiConfig.navLabelMode,
        optionLabel = {
            when (it) {
                NavLabelMode.ALWAYS -> "Always Show"
                NavLabelMode.SELECTED_ONLY -> "Selected Only"
                NavLabelMode.ICON_ONLY -> "Icon Only"
            }
        },
        onSelected = { onUpdateConfig(uiConfig.copy(navLabelMode = it)) },
        testTag = "studio_nav_label_dropdown"
    )

    val visibleOptions = NavigationFilterResolver.resolveVisibleDestinations(
        configured = uiConfig.navDestinations,
        enabledSpokes = enabledSpokes,
        filterByActiveModules = true
    )
    HabitatExpressiveDropdown(
        label = "Landing tab",
        options = visibleOptions,
        selected = NavigationFilterResolver.resolveStartDestination(uiConfig.startDestination, visibleOptions),
        optionLabel = { NavigationFilterResolver.metaFor(it).label },
        onSelected = { onUpdateConfig(uiConfig.copy(startDestination = it)) },
        testTag = "studio_nav_start_dropdown"
    )

    val available = NavigationFilterResolver.availableForBuilder(enabledSpokes, showAllModules)
    val ordered = buildList {
        uiConfig.navDestinations.forEach { id ->
            if (available.any { it.id == id } && id !in this) add(id)
        }
        available.forEach { meta ->
            if (meta.id !in this) add(meta.id)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Visible tabs & order (HUB is always locked ON so you can never get locked out):",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ordered.forEachIndexed { idx, destId ->
            val meta = NavigationFilterResolver.metaFor(destId)
            val isVisible = destId in uiConfig.navDestinations
            val moduleReady = NavigationFilterResolver.isModuleAvailable(destId, enabledSpokes)

            HabitatSegmentedCard(
                position = SegmentPosition.of(idx, ordered.size),
                containerColor = colors.elevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(meta.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            if (meta.lockedVisible) {
                                Icon(Icons.Rounded.Lock, contentDescription = "Locked visible", tint = colors.gold, modifier = Modifier.size(14.dp))
                            }
                        }
                        val statusText = when {
                            meta.lockedVisible -> "Locked ON (safety)"
                            !moduleReady -> "Spoke OFF — filtered while inactive"
                            isVisible -> "Visible in nav bar"
                            else -> "Hidden"
                        }
                        Text(statusText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (isVisible) {
                        IconButton(
                            onClick = {
                                onUpdateConfig(
                                    uiConfig.copy(navDestinations = NavigationFilterResolver.moveUp(uiConfig.navDestinations, destId))
                                )
                            },
                            modifier = Modifier.testTag("nav_move_up_${destId.name.lowercase()}")
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move ${meta.label} up", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                onUpdateConfig(
                                    uiConfig.copy(navDestinations = NavigationFilterResolver.moveDown(uiConfig.navDestinations, destId))
                                )
                            },
                            modifier = Modifier.testTag("nav_move_down_${destId.name.lowercase()}")
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move ${meta.label} down", modifier = Modifier.size(18.dp))
                        }
                    }
                    HabitatExpressiveToggle(
                        checked = isVisible || meta.lockedVisible,
                        enabled = !meta.lockedVisible,
                        onCheckedChange = { enable ->
                            val nextNav = NavigationFilterResolver.toggleDestination(uiConfig.navDestinations, destId, enable)
                            val nextStart = NavigationFilterResolver.resolveStartDestination(uiConfig.startDestination, nextNav)
                            onUpdateConfig(uiConfig.copy(navDestinations = nextNav, startDestination = nextStart))
                        },
                        testTag = "nav_toggle_${destId.name.lowercase()}"
                    )
                }
            }
        }
    }
}
