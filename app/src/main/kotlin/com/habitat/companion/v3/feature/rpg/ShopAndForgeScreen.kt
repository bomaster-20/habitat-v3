package com.habitat.companion.v3.feature.rpg

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateCard
import com.habitat.companion.v3.core.design.components.HabitatEmptyStateModel
import com.habitat.companion.v3.core.design.components.HabitatLazyThumbCta
import com.habitat.companion.v3.core.design.components.HabitatResponsiveCardGrid
import com.habitat.companion.v3.core.design.components.HabitatSectionCard
import com.habitat.companion.v3.core.design.components.HabitatSheetFrame
import com.habitat.companion.v3.core.design.components.HabitatTwoPaneLayout
import com.habitat.companion.v3.core.design.theme.HabitatRpgMood
import com.habitat.companion.v3.core.design.theme.HabitatRpgMoodSurface
import com.habitat.companion.v3.core.design.theme.HabitatSpacing
import com.habitat.companion.v3.core.design.theme.HabitatTouchTargets
import com.habitat.companion.v3.core.design.theme.HabitatWindowSizeClass
import com.habitat.companion.v3.core.design.theme.LocalHabitatRpgPalette
import com.habitat.companion.v3.core.design.theme.tabular
import com.habitat.companion.v3.core.domain.rpg.RpgCoreSnapshot
import com.habitat.companion.v3.core.domain.rpg.shop.DefaultShopAndRelicCatalog
import com.habitat.companion.v3.core.domain.rpg.shop.RelicDef
import com.habitat.companion.v3.core.domain.rpg.shop.RelicRarity
import com.habitat.companion.v3.core.domain.rpg.shop.ShopAndRelicSnapshot
import com.habitat.companion.v3.core.domain.rpg.shop.ShopItemDef
import com.habitat.companion.v3.core.domain.rpg.wrapped.WrappedDataStatus
import com.habitat.companion.v3.core.ui.layout.HabitatWindowLayoutSpec
import com.habitat.companion.v3.core.ui.rpg.ForgeBeatTimeline
import com.habitat.companion.v3.core.ui.rpg.ShopReceiptBeat

private enum class ShopForgeTab(val label: String) {
    SHOP("Shop"),
    FORGE("Forge"),
    RELICS("Relics")
}

/**
 * Wave 12C Shop, Forge & Relics screen rendered in the cozy `TOWN_SUNLIGHT` mood.
 * Zero real-money IAP, zero Bum Time purchases, zero double-nested cards, and explicit
 * `HabitatSheetFrame` confirmation before buying or forging.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopAndForgeScreen(
    rpgEngineEnabled: Boolean,
    rpgCore: RpgCoreSnapshot,
    shopSnapshot: ShopAndRelicSnapshot,
    onBuyItem: (ShopItemDef) -> Unit,
    onUseItem: (ShopItemDef) -> Unit,
    onForgeRelic: (RelicDef) -> Unit,
    onForgeMysteryRelic: () -> Unit,
    onToggleEquipRelic: (RelicDef) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    latestForgeBeat: ForgeBeatTimeline? = null,
    latestReceiptBeat: ShopReceiptBeat? = null,
    isActionBusy: Boolean = false
) {
    BackHandler(onBack = onBack)

    var selectedTab by rememberSaveable { mutableStateOf(ShopForgeTab.SHOP) }
    var pendingBuy by remember { mutableStateOf<ShopItemDef?>(null) }
    var pendingForge by remember { mutableStateOf<RelicDef?>(null) }
    var pendingMysteryConfirm by rememberSaveable { mutableStateOf(false) }

    HabitatRpgMoodSurface(mood = HabitatRpgMood.TOWN_SUNLIGHT) {
        val sun = LocalHabitatRpgPalette.current
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(sun.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("shop_and_forge_screen")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HabitatSpacing.Sm, vertical = HabitatSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Xs)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("shop_forge_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = sun.inkPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("TOWN SUNLIGHT", style = MaterialTheme.typography.labelSmall, color = sun.accentPrimary)
                    Text("Shop, Forge & Relics", style = MaterialTheme.typography.titleLarge, color = sun.inkPrimary)
                }
            }

            if (!rpgEngineEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(HabitatSpacing.Lg),
                    verticalArrangement = Arrangement.Center
                ) {
                    HabitatEmptyStateCard(
                        state = HabitatEmptyStateModel.DataStatusEmpty(
                            status = WrappedDataStatus.MODULE_DISABLED,
                            moduleLabel = "RPG Engine"
                        )
                    )
                }
                return@HabitatRpgMoodSurface
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val metrics = remember(maxWidth, maxHeight) {
                    HabitatWindowLayoutSpec.resolveMetrics(maxWidth.value.toInt(), maxHeight.value.toInt())
                }
                val isTwoPane = metrics.widthClass == HabitatWindowSizeClass.EXPANDED ||
                    (metrics.widthClass == HabitatWindowSizeClass.MEDIUM && !metrics.isShortHeight && metrics.widthDp >= 700)
                val catalogCols = HabitatWindowLayoutSpec.resolveGridColumns(
                    widthDp = if (isTwoPane) (metrics.widthDp * 0.58f).toInt() else metrics.widthDp,
                    minCardWidthDp = 240,
                    maxColumns = 2
                )

                val balancesCard: @Composable () -> Unit = {
                    HabitatSectionCard(
                        containerColor = sun.surface,
                        contentColor = sun.inkPrimary,
                        accentStripColor = sun.accentPrimary,
                        testTag = "shop_balances_card"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("GOLD", style = MaterialTheme.typography.labelSmall, color = sun.inkSecondary)
                                Text("${rpgCore.goldBalance}", style = MaterialTheme.typography.headlineSmall.tabular(), color = sun.accentPrimary)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("SHARDS", style = MaterialTheme.typography.labelSmall, color = sun.inkSecondary)
                                Text("${shopSnapshot.relicShardsBalance}", style = MaterialTheme.typography.headlineSmall.tabular(), color = sun.arcane)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("EQUIPPED", style = MaterialTheme.typography.labelSmall, color = sun.inkSecondary)
                                Text("${shopSnapshot.equippedRelicIds.size}/${shopSnapshot.maxEquippedRelics}", style = MaterialTheme.typography.headlineSmall.tabular(), color = sun.accentSecondary)
                            }
                        }
                        Text(
                            text = "Virtual Gold & Shards only — zero real-money purchases and zero Bum Time sales.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sun.inkSecondary
                        )
                    }
                }

                val tabsRow: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)
                    ) {
                        ShopForgeTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            Button(
                                onClick = { selectedTab = tab },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) sun.accentPrimary else sun.surfaceContainer,
                                    contentColor = if (selected) sun.onAccentPrimary else sun.inkPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = HabitatTouchTargets.Minimum)
                                    .testTag("shop_tab_${tab.name.lowercase()}")
                            ) {
                                Text(tab.label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                val stagePanel: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)) {
                        if (isTwoPane) {
                            balancesCard()
                        }
                        if (selectedTab == ShopForgeTab.FORGE && latestForgeBeat != null) {
                            ForgeAnvilImpactStage(beat = latestForgeBeat)
                        } else if (latestReceiptBeat != null && (selectedTab == ShopForgeTab.SHOP || selectedTab == ShopForgeTab.RELICS)) {
                            ShopReceiptBanner(receipt = latestReceiptBeat)
                        } else if (isTwoPane) {
                            HabitatSectionCard(
                                containerColor = sun.surfaceElevated,
                                contentColor = sun.inkPrimary,
                                accentStripColor = if (selectedTab == ShopForgeTab.FORGE) sun.arcane else sun.accentPrimary,
                                testTag = "shop_stage_placeholder_card"
                            ) {
                                Text(
                                    text = when (selectedTab) {
                                        ShopForgeTab.SHOP -> "SHOP RECEIPT STAGE"
                                        ShopForgeTab.FORGE -> "FORGE ANVIL STAGE"
                                        ShopForgeTab.RELICS -> "RELIC LOADOUT"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sun.accentPrimary
                                )
                                Text(
                                    text = when (selectedTab) {
                                        ShopForgeTab.SHOP -> "Pick any virtual item to confirm a purchase. Your latest receipt appears here."
                                        ShopForgeTab.FORGE -> "Select a relic to forge or try Mystery Forge below. Deterministic local sparks render here."
                                        ShopForgeTab.RELICS -> "Equip up to ${shopSnapshot.maxEquippedRelics} forged relics simultaneously."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sun.inkSecondary
                                )
                            }
                        }
                        if (isTwoPane && selectedTab == ShopForgeTab.FORGE) {
                            HabitatLazyThumbCta(
                                label = "Mystery Forge (6 Shards)",
                                onClick = { pendingMysteryConfirm = true },
                                enabled = !isActionBusy && shopSnapshot.relicShardsBalance >= 6,
                                leadingIcon = Icons.Rounded.AutoAwesome,
                                testTag = "mystery_forge_cta"
                            )
                        }
                    }
                }

                val catalogContent: @Composable () -> Unit = {
                    when (selectedTab) {
                        ShopForgeTab.SHOP -> {
                            HabitatResponsiveCardGrid(
                                items = DefaultShopAndRelicCatalog.shopItems,
                                columns = catalogCols
                            ) { item, cardMod ->
                                val owned = shopSnapshot.inventoryByItemId[item.itemId] ?: 0
                                HabitatSectionCard(
                                    modifier = cardMod,
                                    containerColor = sun.surface,
                                    contentColor = sun.inkPrimary,
                                    testTag = "shop_item_${item.itemId}"
                                ) {
                                    Text(item.name, style = MaterialTheme.typography.titleMedium, color = sun.inkPrimary)
                                    Text(item.description, style = MaterialTheme.typography.bodySmall, color = sun.inkSecondary)
                                    Text(
                                        text = "${item.goldCost} Gold • Owned $owned/${item.maxOwned}",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = sun.accentPrimary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(HabitatSpacing.Sm)) {
                                        Button(
                                            onClick = { pendingBuy = item },
                                            enabled = !isActionBusy && rpgCore.goldBalance >= item.goldCost && owned < item.maxOwned,
                                            colors = ButtonDefaults.buttonColors(containerColor = sun.accentPrimary, contentColor = sun.onAccentPrimary),
                                            modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum)
                                        ) { Text("Buy (${item.goldCost}g)", style = MaterialTheme.typography.labelLarge.tabular()) }
                                        if (owned > 0) {
                                            OutlinedButton(
                                                onClick = { onUseItem(item) },
                                                modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum)
                                            ) { Text("Use", color = sun.inkPrimary) }
                                        }
                                    }
                                }
                            }
                        }
                        ShopForgeTab.FORGE -> {
                            HabitatResponsiveCardGrid(
                                items = DefaultShopAndRelicCatalog.relics,
                                columns = catalogCols
                            ) { relic, cardMod ->
                                val owned = shopSnapshot.ownedRelics[relic.relicId]
                                val rarityColor = when (relic.rarity) {
                                    RelicRarity.EPIC -> sun.ember
                                    RelicRarity.RARE -> sun.arcane
                                    RelicRarity.COMMON -> sun.shield
                                }
                                HabitatSectionCard(
                                    modifier = cardMod,
                                    containerColor = sun.surface,
                                    contentColor = sun.inkPrimary,
                                    accentStripColor = rarityColor,
                                    testTag = "forge_relic_${relic.relicId}"
                                ) {
                                    Text("${relic.rarity.name} • ${relic.category.name}", style = MaterialTheme.typography.labelSmall, color = rarityColor)
                                    Text(relic.name, style = MaterialTheme.typography.titleMedium, color = sun.inkPrimary)
                                    Text(relic.description, style = MaterialTheme.typography.bodySmall, color = sun.inkSecondary)
                                    val tierText = if (owned != null) "Tier ${owned.tier}/${relic.maxTier}" else "Not forged yet"
                                    Text(
                                        text = "$tierText • Base cost ${relic.baseShardCost} shards",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = sun.inkSecondary
                                    )
                                    Button(
                                        onClick = { pendingForge = relic },
                                        enabled = !isActionBusy && (owned == null || owned.tier < relic.maxTier) && shopSnapshot.relicShardsBalance >= relic.baseShardCost,
                                        colors = ButtonDefaults.buttonColors(containerColor = sun.accentPrimary, contentColor = sun.onAccentPrimary),
                                        modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum)
                                    ) {
                                        Text(if (owned == null) "Forge" else "Upgrade Tier")
                                    }
                                }
                            }
                        }
                        ShopForgeTab.RELICS -> {
                            val ownedDefs = DefaultShopAndRelicCatalog.relics.filter { it.relicId in shopSnapshot.ownedRelics }
                            if (ownedDefs.isEmpty()) {
                                HabitatEmptyStateCard(
                                    state = HabitatEmptyStateModel.FirstRunEmpty(
                                        title = "No relics forged yet",
                                        description = "Gather Relic Shards from dungeon combat or chests, then forge relics in the Forge tab.",
                                        primaryCtaLabel = "Open Forge",
                                        onPrimaryAction = { selectedTab = ShopForgeTab.FORGE },
                                        icon = Icons.Rounded.AutoAwesome
                                    )
                                )
                            } else {
                                HabitatResponsiveCardGrid(
                                    items = ownedDefs,
                                    columns = catalogCols
                                ) { relic, cardMod ->
                                    val owned = shopSnapshot.ownedRelics[relic.relicId]
                                    val equipped = relic.relicId in shopSnapshot.equippedRelicIds
                                    HabitatSectionCard(
                                        modifier = cardMod,
                                        containerColor = sun.surface,
                                        contentColor = sun.inkPrimary,
                                        accentStripColor = if (equipped) sun.accentSecondary else sun.border,
                                        testTag = "owned_relic_${relic.relicId}"
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(relic.name, style = MaterialTheme.typography.titleMedium, color = sun.inkPrimary)
                                                Text(
                                                    text = "Tier ${owned?.tier ?: 1} • ${if (equipped) "Equipped" else "Stored"}",
                                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                                    color = if (equipped) sun.accentSecondary else sun.inkSecondary
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { onToggleEquipRelic(relic) },
                                                modifier = Modifier.heightIn(min = HabitatTouchTargets.Minimum)
                                            ) {
                                                Text(if (equipped) "Unequip" else "Equip", color = sun.inkPrimary)
                                            }
                                        }
                                        Text(relic.description, style = MaterialTheme.typography.bodySmall, color = sun.inkSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                if (isTwoPane) {
                    HabitatTwoPaneLayout(
                        metrics = metrics,
                        primaryWeight = 0.58f,
                        secondaryWeight = 0.42f,
                        enableOnMedium = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = HabitatSpacing.Lg),
                        primary = { paneMod ->
                            LazyColumn(
                                modifier = paneMod,
                                contentPadding = PaddingValues(top = HabitatSpacing.Sm, bottom = HabitatSpacing.Xxl),
                                verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                            ) {
                                item(key = "shop_tabs_left") { tabsRow() }
                                item(key = "shop_catalog_left") { catalogContent() }
                            }
                        },
                        secondary = { paneMod ->
                            LazyColumn(
                                modifier = paneMod,
                                contentPadding = PaddingValues(top = HabitatSpacing.Sm, bottom = HabitatSpacing.Xxl),
                                verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                            ) {
                                item(key = "shop_stage_right") { stagePanel() }
                            }
                        }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(
                                start = HabitatSpacing.Lg,
                                end = HabitatSpacing.Lg,
                                top = HabitatSpacing.Sm,
                                bottom = HabitatSpacing.Xxl
                            ),
                            verticalArrangement = Arrangement.spacedBy(HabitatSpacing.Md)
                        ) {
                            item(key = "shop_balances_single") { balancesCard() }
                            item(key = "shop_tabs_single") { tabsRow() }
                            if ((selectedTab == ShopForgeTab.FORGE && latestForgeBeat != null) ||
                                (latestReceiptBeat != null && (selectedTab == ShopForgeTab.SHOP || selectedTab == ShopForgeTab.RELICS))
                            ) {
                                item(key = "shop_stage_single") { stagePanel() }
                            }
                            item(key = "shop_catalog_single") { catalogContent() }
                        }
                        if (selectedTab == ShopForgeTab.FORGE) {
                            HabitatLazyThumbCta(
                                label = "Mystery Forge (6 Shards)",
                                onClick = { pendingMysteryConfirm = true },
                                enabled = !isActionBusy && shopSnapshot.relicShardsBalance >= 6,
                                leadingIcon = Icons.Rounded.AutoAwesome,
                                modifier = Modifier
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                                    .padding(horizontal = HabitatSpacing.Lg, vertical = HabitatSpacing.Md),
                                testTag = "mystery_forge_cta"
                            )
                        }
                    }
                }
            }
        }

        pendingBuy?.let { item ->
            ModalBottomSheet(onDismissRequest = { pendingBuy = null }) {
                HabitatSheetFrame(
                    title = "Confirm Purchase",
                    subtitle = "${item.goldCost} Gold • Virtual currency only",
                    confirmLabel = "Buy",
                    onConfirm = {
                        onBuyItem(item)
                        pendingBuy = null
                    },
                    onDismiss = { pendingBuy = null },
                    testTag = "shop_buy_confirm_sheet"
                ) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    Text(item.description, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        pendingForge?.let { relic ->
            ModalBottomSheet(onDismissRequest = { pendingForge = null }) {
                HabitatSheetFrame(
                    title = "Confirm Forge",
                    subtitle = "${relic.name} (${relic.rarity.name})",
                    confirmLabel = "Forge",
                    onConfirm = {
                        onForgeRelic(relic)
                        pendingForge = null
                    },
                    onDismiss = { pendingForge = null },
                    testTag = "forge_confirm_sheet"
                ) {
                    Text(relic.description, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Note: Relic multiplier effects are computed read-only until upstream coordinator hooks are connected.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        if (pendingMysteryConfirm) {
            ModalBottomSheet(onDismissRequest = { pendingMysteryConfirm = false }) {
                HabitatSheetFrame(
                    title = "Mystery Forge",
                    subtitle = "Costs 6 Relic Shards",
                    confirmLabel = "Forge",
                    onConfirm = {
                        onForgeMysteryRelic()
                        pendingMysteryConfirm = false
                    },
                    onDismiss = { pendingMysteryConfirm = false },
                    testTag = "mystery_forge_confirm_sheet"
                ) {
                    Text(
                        text = "Deterministically rolls one relic from the catalog using local RNG. Zero real-money spend.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}
