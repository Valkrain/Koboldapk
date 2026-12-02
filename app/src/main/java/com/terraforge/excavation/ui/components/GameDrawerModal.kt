package com.terraforge.excavation.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.engine.AssetSpriteManager
import com.terraforge.excavation.engine.AssetSpriteManager.drawCharacterFrame
import com.terraforge.excavation.engine.ItemIconComposable
import com.terraforge.excavation.engine.WorldEngine
import com.terraforge.excavation.model.*
import com.terraforge.excavation.ui.theme.JetBrainsMonoFamily
import com.terraforge.excavation.ui.theme.TerraForgeColors
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.terraforge.excavation.viewmodel.GameViewModel
import com.terraforge.excavation.viewmodel.TerraForgeUiState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun GameDrawerModal(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val activeTab = uiState.activeDrawerTab ?: DrawerTab.INVENTORY

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA0C0704))
            .clickable(enabled = true, onClick = {})
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(TerraForgeColors.ParchmentBg)
                .border(3.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(14.dp))
        ) {
            // Top Tab Bar + Close Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerraForgeColors.ParchmentElevated)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val tabs = listOf(
                        DrawerTab.INVENTORY to "Inventory & Craft",
                        DrawerTab.REFORGE to "Reforge Gear",
                        DrawerTab.BOSS_FRAMEWORK to "Boss Framework",
                        DrawerTab.BIOMES to "Biomes & Weather",
                        DrawerTab.WORLD to "World Settings"
                    )
                    for ((tab, title) in tabs) {
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentSlot
                                )
                                .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
                                .clickable { viewModel.openDrawerTab(tab) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("drawer_tab_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) TerraForgeColors.CreamCard else TerraForgeColors.InkTitle,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerraForgeColors.LeatherBorder)
                        .clickable { onClose() }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("close_drawer_button")
                ) {
                    Text(
                        text = "Close ✕",
                        style = MaterialTheme.typography.labelLarge,
                        color = TerraForgeColors.CreamCard,
                        fontSize = 11.sp
                    )
                }
            }

            // Tab Body
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
            ) {
                when (activeTab) {
                    DrawerTab.INVENTORY -> InventoryAndCraftingTab(uiState, viewModel)
                    DrawerTab.REFORGE -> ReforgeGearTab(uiState, viewModel)
                    DrawerTab.BOSS_FRAMEWORK -> BossFrameworkTab(uiState, viewModel)
                    DrawerTab.BIOMES -> BiomesAndWeatherTab(uiState, viewModel)
                    DrawerTab.WORLD -> WorldSettingsTab(uiState, viewModel)
                }
            }
        }
    }
}

@Composable
private fun InventoryAndCraftingTab(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel
) {
    val context = LocalContext.current
    var selectedInvSlot by remember { mutableIntStateOf(uiState.selectedHotbarIdx) }
    var craftCategoryFilter by remember { mutableStateOf("all") }
    var woodSetFilter by remember { mutableStateOf("all") }

    val gearStats = remember(uiState.player.equippedArmor) {
        WorldEngine.getPlayerGearStats(uiState.player)
    }
    val characterSheet = remember(uiState.characterCustomization, uiState.player.equippedArmor) {
        AssetSpriteManager.getTintedCharacterSheet(
            context = context,
            customization = uiState.characterCustomization,
            equippedArmor = uiState.player.equippedArmor
        )
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Left Column: Equipped Armor & 24-Slot Inventory Grid
        Column(
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Equipped Gear Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(TerraForgeColors.CreamCard)
                    .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live Animated Paper Doll with Flip Facing & Active Tool Preview
                var dollFacing by remember { mutableIntStateOf(1) }
                var dollFrame by remember { mutableIntStateOf(0) }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(150L)
                        dollFrame = (dollFrame + 1) % CharacterAnimationState.IDLE.frames
                    }
                }
                val heldSlot = uiState.inventory.getOrNull(uiState.selectedHotbarIdx)
                val heldItemDef = heldSlot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
                val stowedBackDef = remember(uiState.inventory, uiState.selectedHotbarIdx) {
                    (0 until 7).firstNotNullOfOrNull { idx ->
                        if (idx == uiState.selectedHotbarIdx) null
                        else {
                            val s = uiState.inventory.getOrNull(idx)
                            val def = s?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
                            if (def != null && (def.category == ItemCategory.PICKAXE ||
                                    def.category == ItemCategory.AXE ||
                                    def.category == ItemCategory.SWORD ||
                                    def.category == ItemCategory.UTILITY_TOOL)
                            ) def else null
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(width = 70.dp, height = 84.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1A110B))
                        .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
                        .clickable { dollFacing = -dollFacing }
                        .testTag("paper_doll_flip_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (characterSheet != null) {
                            val spriteH = size.height * 0.84f
                            val spriteW = spriteH * (com.terraforge.excavation.engine.BeastfolkSpriteEngine.CELL_W.toFloat() / com.terraforge.excavation.engine.BeastfolkSpriteEngine.CELL_H.toFloat())
                            with(com.terraforge.excavation.engine.BeastfolkSpriteEngine) {
                                drawBeastfolkWithEquipment(
                                    sheet = characterSheet,
                                    customization = uiState.characterCustomization,
                                    equippedArmor = uiState.player.equippedArmor,
                                    animState = CharacterAnimationState.IDLE,
                                    frameIndex = dollFrame,
                                    footCenterX = size.width * 0.48f,
                                    footBottomY = size.height * 0.90f,
                                    drawWidthPx = spriteW,
                                    drawHeightPx = spriteH,
                                    facing = dollFacing,
                                    activeItem = heldItemDef,
                                    activeFluidPayload = heldSlot?.fluidPayload,
                                    stowedBackItem = stowedBackDef
                                )
                            }
                        }
                    }
                    Text(
                        text = if (dollFacing >= 0) "FLIP ▸" else "◂ FLIP",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        color = TerraForgeColors.CreamCard,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .background(Color(0xAA24170F), RoundedCornerShape(bottomStart = 4.dp))
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }

                // 3 Armor Slots
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "EQUIPPED ARMOR • DEF ${gearStats.totalDefense} • CARVE ${(gearStats.miningMult * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = TerraForgeColors.InkTitle,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp
                    )
                    val armorEntries = listOf(
                        Triple("head", "Helm", uiState.player.equippedArmor.head),
                        Triple("chest", "Cuirass", uiState.player.equippedArmor.chest),
                        Triple("legs", "Greaves", uiState.player.equippedArmor.legs)
                    )
                    for ((slotKey, label, equippedSlot) in armorEntries) {
                        val itemDef = equippedSlot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(TerraForgeColors.ParchmentSlot)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (equippedSlot != null) {
                                    ItemIconComposable(itemId = equippedSlot.itemId, sizeDp = 16.dp)
                                }
                                Text(
                                    text = itemDef?.name ?: "$label: Empty",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TerraForgeColors.InkTitle,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (equippedSlot != null) {
                                Text(
                                    text = "Unequip",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TerraForgeColors.WaxRuby,
                                    fontSize = 9.sp,
                                    modifier = Modifier.clickable { viewModel.unequipArmorSlot(slotKey) }
                                )
                            }
                        }
                    }
                }
            }

            // Selected Item Inspector + Equip/Swap Action
            val inspectedSlot = uiState.inventory.getOrNull(selectedInvSlot)
            val inspectedItem = inspectedSlot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
            val inspectedMod = inspectedSlot?.modifierId?.let { GameRegistry.MODIFIER_PREFIXES[it] }
            if (inspectedSlot != null && inspectedItem != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerraForgeColors.CreamCard)
                        .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val prefix = if (inspectedMod != null && inspectedMod.id != "standard") "${inspectedMod.name} " else ""
                        Text(
                            text = "$prefix${inspectedItem.name} (×${inspectedSlot.count})",
                            style = MaterialTheme.typography.titleMedium,
                            color = TerraForgeColors.InkTitle,
                            fontSize = 12.sp
                        )
                        Text(
                            text = inspectedItem.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = TerraForgeColors.InkMuted,
                            fontSize = 10.sp,
                            maxLines = 2
                        )
                    }
                    if (inspectedItem.category == ItemCategory.ARMOR) {
                        Button(
                            onClick = { viewModel.equipArmorFromSlot(selectedInvSlot) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TerraForgeColors.WaxRuby,
                                contentColor = TerraForgeColors.CreamCard
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("equip_armor_button")
                        ) {
                            Text("Equip", fontSize = 11.sp)
                        }
                    }
                }
            }

            // 24-Slot Inventory Grid (Tap to select or swap)
            Text(
                text = "BACKPACK & HOTBAR (TAP TWO SLOTS TO SWAP)",
                style = MaterialTheme.typography.labelSmall,
                color = TerraForgeColors.InkMuted,
                fontSize = 10.sp
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (row in 0 until 3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (col in 0 until 8) {
                            val idx = row * 8 + col
                            val slot = uiState.inventory.getOrNull(idx)
                            val isSelected = selectedInvSlot == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        if (isSelected) TerraForgeColors.CreamCard else TerraForgeColors.ParchmentSlot
                                    )
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) TerraForgeColors.WaxRuby else TerraForgeColors.LeatherBorder,
                                        shape = RoundedCornerShape(7.dp)
                                    )
                                    .clickable {
                                        if (selectedInvSlot != idx && uiState.inventory.getOrNull(selectedInvSlot) != null) {
                                            viewModel.swapInventorySlots(selectedInvSlot, idx)
                                            selectedInvSlot = idx
                                        } else {
                                            selectedInvSlot = idx
                                            if (idx < 8) viewModel.selectHotbarSlot(idx)
                                        }
                                    }
                                    .testTag("inventory_slot_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (slot != null) {
                                    ItemIconComposable(
                                        itemId = slot.itemId,
                                        modifierId = slot.modifierId,
                                        fluidPayload = slot.fluidPayload,
                                        sizeDp = 22.dp
                                    )
                                    if (slot.count > 1) {
                                        Text(
                                            text = slot.count.toString(),
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TerraForgeColors.InkTitle,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right Column: Crafting Workshop
        Column(
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(TerraForgeColors.CreamCard)
                .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val stationLabel = if (uiState.nearbyStations.isEmpty()) {
                "Field Crafting (Stand near Workbench/Anvil for more)"
            } else {
                "Nearby: " + uiState.nearbyStations.mapNotNull { GameRegistry.BLOCK_REGISTRY[it]?.name }.joinToString(", ")
            }
            Text(
                text = "CRAFTING WORKSHOP • $stationLabel",
                style = MaterialTheme.typography.labelSmall,
                color = TerraForgeColors.InkTitle,
                fontWeight = FontWeight.Black,
                fontSize = 10.sp
            )

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val cats = listOf(
                    "all" to "All",
                    "tools" to "Tools",
                    "weapons" to "Weapons",
                    "armor" to "Armor",
                    "furniture" to "Furniture",
                    "building" to "Building",
                    "stations" to "Stations"
                )
                for ((catId, label) in cats) {
                    val active = craftCategoryFilter == catId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentSlot)
                            .clickable { craftCategoryFilter = catId }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) TerraForgeColors.CreamCard else TerraForgeColors.InkTitle,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            // Wood Species Set Filter Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val woodSets = listOf(
                    "all" to "All Sets",
                    "oak" to "Oak Set",
                    "birch" to "Birch Set",
                    "ironwood" to "Ironwood Set"
                )
                for ((setKey, label) in woodSets) {
                    val active = woodSetFilter == setKey
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) TerraForgeColors.LeatherBorder else TerraForgeColors.ParchmentSlot)
                            .clickable { woodSetFilter = setKey }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) TerraForgeColors.CreamCard else TerraForgeColors.InkTitle,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            // Filtered Recipes List
            val filteredRecipes = remember(craftCategoryFilter, woodSetFilter) {
                GameRegistry.CRAFTING_RECIPES.filter { r ->
                    val catOk = craftCategoryFilter == "all" || r.category == craftCategoryFilter
                    val setOk = when (woodSetFilter) {
                        "oak" -> r.resultItemId.startsWith("oak_")
                        "birch" -> r.resultItemId.startsWith("birch_")
                        "ironwood" -> r.resultItemId.startsWith("ironwood_")
                        else -> true
                    }
                    catOk && setOk
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                for (recipe in filteredRecipes) {
                    val itemDef = GameRegistry.ITEM_REGISTRY[recipe.resultItemId] ?: continue
                    val stationOk = recipe.requiredStation == null || recipe.requiredStation in uiState.nearbyStations
                    val hasIngredients = recipe.ingredients.all { ing ->
                        viewModel.countItemInInventory(ing.itemId, uiState.inventory) >= ing.count
                    }
                    val canCraft = stationOk && hasIngredients

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(TerraForgeColors.ParchmentBg)
                            .border(1.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
                            .padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ItemIconComposable(itemId = recipe.resultItemId, sizeDp = 24.dp)
                            Column {
                                Text(
                                    text = "${itemDef.name}${if (recipe.resultCount > 1) " ×${recipe.resultCount}" else ""}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TerraForgeColors.InkTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                                val ingSummary = recipe.ingredients.joinToString(" + ") { ing ->
                                    val have = viewModel.countItemInInventory(ing.itemId, uiState.inventory)
                                    val ingName = if (ing.itemId == GameRegistry.ANY_WOOD_INGREDIENT_ID) {
                                        "Any Wood Pixels"
                                    } else {
                                        GameRegistry.ITEM_REGISTRY[ing.itemId]?.name ?: ing.itemId
                                    }
                                    "$ingName ($have/${ing.count})"
                                }
                                Text(
                                    text = ingSummary,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.sp,
                                    color = if (hasIngredients) TerraForgeColors.EmeraldSuccess else TerraForgeColors.InkMuted
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (canCraft) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentSlot
                                )
                                .clickable(enabled = canCraft) { viewModel.craftRecipe(recipe) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("craft_recipe_${recipe.id}")
                        ) {
                            Text(
                                text = if (!stationOk) "Need Station" else "Craft",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (canCraft) TerraForgeColors.CreamCard else TerraForgeColors.InkMuted,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReforgeGearTab(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel
) {
    val reforgeableIndices = remember(uiState.inventory) {
        uiState.inventory.mapIndexedNotNull { idx, slot ->
            val item = slot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
            if (item != null && (
                item.category == ItemCategory.SWORD ||
                    item.category == ItemCategory.PICKAXE ||
                    item.category == ItemCategory.AXE ||
                    item.category == ItemCategory.UTILITY_TOOL ||
                    item.category == ItemCategory.ARMOR
                )
            ) idx else null
        }
    }
    var selectedSlotIdx by remember(reforgeableIndices) {
        mutableIntStateOf(reforgeableIndices.firstOrNull() ?: 0)
    }

    val targetSlot = uiState.inventory.getOrNull(selectedSlotIdx)
    val targetItem = targetSlot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
    val targetMod = targetSlot?.modifierId?.let { GameRegistry.MODIFIER_PREFIXES[it] }
        ?: GameRegistry.MODIFIER_PREFIXES["standard"]!!

    val quartzCount = viewModel.countItemInInventory("quartz_pixels", uiState.inventory)
    val stoneCount = viewModel.countItemInInventory("stone_pixels", uiState.inventory)
    val woodCount = viewModel.countItemInInventory(GameRegistry.ANY_WOOD_INGREDIENT_ID, uiState.inventory)
    val canReforge = targetSlot != null && (quartzCount >= 32 || stoneCount >= 64 || woodCount >= 64)

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left: Gear Picker
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(TerraForgeColors.CreamCard)
                .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "SELECT GEAR TO REFORGE",
                style = MaterialTheme.typography.labelSmall,
                color = TerraForgeColors.InkTitle,
                fontWeight = FontWeight.Black
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(reforgeableIndices) { _, invIdx ->
                    val slot = uiState.inventory[invIdx] ?: return@itemsIndexed
                    val isSelected = selectedSlotIdx == invIdx
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) TerraForgeColors.ParchmentBg else TerraForgeColors.ParchmentSlot)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) TerraForgeColors.WaxRuby else TerraForgeColors.LeatherBorder,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedSlotIdx = invIdx },
                        contentAlignment = Alignment.Center
                    ) {
                        ItemIconComposable(
                            itemId = slot.itemId,
                            modifierId = slot.modifierId,
                            sizeDp = 28.dp
                        )
                    }
                }
            }
        }

        // Right: Active Modifier Stats & Reforge Action
        Column(
            modifier = Modifier
                .weight(1.2f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(TerraForgeColors.CreamCard)
                .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (targetSlot != null && targetItem != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ItemIconComposable(
                            itemId = targetSlot.itemId,
                            modifierId = targetSlot.modifierId,
                            sizeDp = 36.dp
                        )
                        Column {
                            Text(
                                text = "${targetMod.name} ${targetItem.name}",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(targetMod.colorHex),
                                fontSize = 15.sp
                            )
                            Text(
                                text = targetMod.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = TerraForgeColors.InkMuted
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatBadgeCard("Carving Speed", "${(targetMod.miningSpeedMult * 100).roundToInt()}%", Modifier.weight(1f))
                        StatBadgeCard("Strike Power", "${(targetMod.damageMult * 100).roundToInt()}%", Modifier.weight(1f))
                        StatBadgeCard("Swing Arc", "${(targetMod.arcWidthMult * 100).roundToInt()}%", Modifier.weight(1f))
                    }

                    Text(
                        text = "Cost: 32 Quartz Pixels ($quartzCount) OR 64 Stone Pixels ($stoneCount) OR 64 Wood Pixels ($woodCount)",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = TerraForgeColors.InkMuted
                    )
                }

                Button(
                    onClick = { viewModel.reforgeSlot(selectedSlotIdx) },
                    enabled = canReforge,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TerraForgeColors.WaxRuby,
                        contentColor = TerraForgeColors.CreamCard
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reforge_gear_button")
                ) {
                    Text("Reforge Modifier Prefix", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
private fun StatBadgeCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(TerraForgeColors.ParchmentBg)
            .border(1.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TerraForgeColors.InkMuted, fontSize = 9.sp)
        Text(value, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = TerraForgeColors.InkTitle, fontSize = 13.sp)
    }
}

@Composable
private fun BossFrameworkTab(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "EXTENSIBLE TIERED BOSS FRAMEWORK • WORLD TIER ${uiState.unlockedWorldTier} • ACTIVE ENEMIES: ${viewModel.enemies.size}",
            style = MaterialTheme.typography.labelSmall,
            color = TerraForgeColors.InkTitle,
            fontWeight = FontWeight.Black
        )
        for (boss in GameRegistry.DEFAULT_BOSS_BLUEPRINTS) {
            val biomeName = GameRegistry.BIOME_REGISTRY[boss.targetBiome]?.name ?: boss.targetBiome.name
            val isDefeated = boss.id in uiState.defeatedBossIds
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(TerraForgeColors.CreamCard)
                    .border(
                        width = 1.5.dp,
                        color = if (isDefeated) TerraForgeColors.EmeraldSuccess else TerraForgeColors.LeatherBorder,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tier ${boss.tier} • ${boss.name} ${if (isDefeated) "• DEFEATED" else "• LOCKED"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isDefeated) TerraForgeColors.EmeraldSuccess else TerraForgeColors.WaxRuby,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "$biomeName • ${boss.maxHp} HP • ${boss.baseDamage} DMG",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = TerraForgeColors.InkMuted
                    )
                }
                Text(
                    text = "${boss.title} • ${boss.unlockDescription}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TerraForgeColors.InkTitle
                )
                Text(
                    text = "Phases: ${boss.phases.joinToString(" → ") { "${it.name} (${(it.hpThresholdRatio * 100).roundToInt()}%)" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TerraForgeColors.InkMuted,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "ACTIVE BIOME & DEPTH ENEMY ROSTER (${GameRegistry.ENEMY_ARCHETYPES.size} SPECIES)",
            style = MaterialTheme.typography.labelSmall,
            color = TerraForgeColors.InkTitle,
            fontWeight = FontWeight.Black
        )
        for (archetype in GameRegistry.ENEMY_ARCHETYPES.values) {
            val schedule = when {
                archetype.diurnalOnly -> "Day Only"
                archetype.nocturnalOnly -> "Night Only"
                else -> "All Hours"
            }
            val biomeList = archetype.biomes.joinToString(", ") { b ->
                GameRegistry.BIOME_REGISTRY[b]?.name ?: b.name
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(TerraForgeColors.CreamCard)
                    .border(1.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${archetype.name} (${archetype.style.name.lowercase().replaceFirstChar { it.uppercase() }})",
                        style = MaterialTheme.typography.labelLarge,
                        color = TerraForgeColors.InkTitle,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "$biomeList • $schedule",
                        style = MaterialTheme.typography.bodySmall,
                        color = TerraForgeColors.InkMuted,
                        fontSize = 10.sp
                    )
                }
                Text(
                    text = "${archetype.maxHp} HP · ${archetype.contactDamage} DMG · ${archetype.defense} DEF",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = TerraForgeColors.WaxRuby
                )
            }
        }
    }
}

@Composable
private fun BiomesAndWeatherTab(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "DYNAMIC WEATHER CYCLE OVERRIDE",
            style = MaterialTheme.typography.labelSmall,
            color = TerraForgeColors.InkTitle,
            fontWeight = FontWeight.Black
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (weather in GameRegistry.WEATHER_REGISTRY.values) {
                val active = uiState.activeWeather == weather.id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) TerraForgeColors.WaxRuby else TerraForgeColors.CreamCard)
                        .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
                        .clickable { viewModel.setWeatherOverride(weather.id) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("weather_override_${weather.id.name.lowercase()}")
                ) {
                    Text(
                        text = weather.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) TerraForgeColors.CreamCard else TerraForgeColors.InkTitle,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Text(
            text = "PROCEDURAL BIOME ATLAS",
            style = MaterialTheme.typography.labelSmall,
            color = TerraForgeColors.InkTitle,
            fontWeight = FontWeight.Black
        )
        for (biome in GameRegistry.BIOME_REGISTRY.values) {
            val isCurrent = uiState.currentBiome == biome.id
            val isDormant = biome.id == BiomeId.FROSTPEAK_TUNDRA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(TerraForgeColors.CreamCard)
                    .border(
                        width = if (isCurrent) 2.dp else 1.dp,
                        color = if (isCurrent) TerraForgeColors.WaxRuby else TerraForgeColors.LeatherBorder,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${biome.name} (${biome.stratum}) ${if (isCurrent) "• CURRENT LOCATION" else ""}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isCurrent) TerraForgeColors.WaxRuby else TerraForgeColors.InkTitle,
                        fontSize = 12.sp
                    )
                    if (isDormant) {
                        Text(
                            text = "DORMANT · RESERVED",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0369A1),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFE0F2FE))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = "${biome.description} • Hazard: ${biome.hazardNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TerraForgeColors.InkMuted,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun WorldSettingsTab(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TerraForgeColors.CreamCard)
                .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${uiState.worldName} • Seed #${uiState.worldSeed}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TerraForgeColors.InkTitle
                )
                Text(
                    text = "Local Compressed Archive (GZIP v2) • App-Private Device Storage",
                    style = MaterialTheme.typography.bodySmall,
                    color = TerraForgeColors.InkMuted
                )
            }
            Text(
                text = if (uiState.hasSavedWorld) "ARCHIVE SAVED" else "UNSAVED",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (uiState.hasSavedWorld) TerraForgeColors.EmeraldSuccess else TerraForgeColors.InkMuted
            )
        }

        // UI Scale Slider
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(TerraForgeColors.CreamCard)
                .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Text(
                text = "HUD Scale: ${uiState.uiScalePercent}%",
                style = MaterialTheme.typography.labelLarge,
                color = TerraForgeColors.InkTitle
            )
            Slider(
                value = uiState.uiScalePercent.toFloat(),
                onValueChange = { viewModel.setUiScalePercent(it.roundToInt()) },
                valueRange = 60f..140f,
                colors = SliderDefaults.colors(
                    thumbColor = TerraForgeColors.WaxRuby,
                    activeTrackColor = TerraForgeColors.WaxRuby
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { viewModel.saveWorldNow() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TerraForgeColors.EmeraldSuccess,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("save_world_now_button")
            ) {
                Text("Save World Now", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { viewModel.saveAndQuitToTitle() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TerraForgeColors.WaxRuby,
                    contentColor = TerraForgeColors.CreamCard
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("save_and_exit_button")
            ) {
                Text("Save & Quit to Title", fontWeight = FontWeight.Bold)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { viewModel.quitWithoutSavingToTitle() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TerraForgeColors.LeatherBorder,
                    contentColor = TerraForgeColors.CreamCard
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("quit_without_saving_button")
            ) {
                Text("Quit Without Saving")
            }
            Button(
                onClick = { viewModel.deleteSavedWorld() },
                enabled = uiState.hasSavedWorld,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF7F1D1D),
                    contentColor = TerraForgeColors.CreamCard
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("delete_saved_world_button")
            ) {
                Text("Delete Saved World")
            }
        }
    }
}
