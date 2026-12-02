package com.terraforge.excavation.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.terraforge.excavation.R
import com.terraforge.excavation.data.CharacterCatalog
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.engine.AssetSpriteManager
import com.terraforge.excavation.engine.AssetSpriteManager.drawCharacterFrame
import com.terraforge.excavation.model.*
import com.terraforge.excavation.ui.theme.JetBrainsMonoFamily
import com.terraforge.excavation.ui.theme.TerraForgeColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private data class ArmorPreviewKit(
    val id: String,
    val label: String,
    val equippedArmor: EquippedArmorState? = null
)

private val PREVIEW_KITS = listOf(
    ArmorPreviewKit("base", "Base Look", null),
    ArmorPreviewKit(
        "oak",
        "Oak Set",
        EquippedArmorState(
            head = InventorySlot("oak_helm", 1),
            chest = InventorySlot("oak_chestplate", 1),
            legs = InventorySlot("oak_greaves", 1)
        )
    ),
    ArmorPreviewKit(
        "birch",
        "Birch Set",
        EquippedArmorState(
            head = InventorySlot("birch_helm", 1),
            chest = InventorySlot("birch_chestplate", 1),
            legs = InventorySlot("birch_greaves", 1)
        )
    ),
    ArmorPreviewKit(
        "ironwood",
        "Ironwood",
        EquippedArmorState(
            head = InventorySlot("ironwood_helm", 1),
            chest = InventorySlot("ironwood_chestplate", 1),
            legs = InventorySlot("ironwood_greaves", 1)
        )
    ),
    ArmorPreviewKit(
        "iron",
        "Iron Set",
        EquippedArmorState(
            head = InventorySlot("iron_helm", 1),
            chest = InventorySlot("iron_breastplate", 1),
            legs = InventorySlot("iron_greaves", 1)
        )
    ),
    ArmorPreviewKit(
        "cobalt",
        "Cobalt Plate",
        EquippedArmorState(
            head = InventorySlot("mythril_crown", 1),
            chest = InventorySlot("cobalt_aegis", 1),
            legs = InventorySlot("iron_greaves", 1)
        )
    ),
    ArmorPreviewKit(
        "infernal",
        "Magma Relic",
        EquippedArmorState(
            head = InventorySlot("mythril_crown", 1),
            chest = InventorySlot("cobalt_aegis", 1),
            legs = InventorySlot("infernal_treads", 1)
        )
    )
)

private data class ToolPreviewOption(
    val id: String,
    val label: String,
    val activeItemId: String?,
    val stowedBackItemId: String?
)

private val PREVIEW_TOOLS = listOf(
    ToolPreviewOption("pick", "Pickaxe", "iron_pickaxe", "copper_greatsword"),
    ToolPreviewOption("sword", "Blade", "cryo_frostblade", "iron_pickaxe"),
    ToolPreviewOption("axe", "Wood Axe", "wooden_axe", "wooden_pickaxe"),
    ToolPreviewOption("none", "Unarmed", null, null)
)

@Composable
fun CharacterCreatorScreen(
    initialCustomization: CharacterCustomization,
    onSaveAndExit: (CharacterCustomization) -> Unit
) {
    var draft by remember(initialCustomization) { mutableStateOf(initialCustomization) }
    var activeTab by remember { mutableStateOf("parts") } // "parts" or "colors"
    var animState by remember { mutableStateOf(CharacterAnimationState.IDLE) }
    var isPlaying by remember { mutableStateOf(true) }
    var facing by remember { mutableIntStateOf(1) }
    var previewKitId by remember { mutableStateOf("base") }
    var previewToolId by remember { mutableStateOf("pick") }
    var frameIndex by remember { mutableIntStateOf(0) }

    BackHandler {
        onSaveAndExit(draft)
    }

    val activeKit = remember(previewKitId) {
        PREVIEW_KITS.find { it.id == previewKitId } ?: PREVIEW_KITS.first()
    }
    val activeToolPreview = remember(previewToolId) {
        PREVIEW_TOOLS.find { it.id == previewToolId } ?: PREVIEW_TOOLS.first()
    }

    val context = LocalContext.current
    val sheet = remember(draft, activeKit) {
        AssetSpriteManager.getTintedCharacterSheet(context, draft, activeKit.equippedArmor)
    }

    LaunchedEffect(animState, isPlaying) {
        frameIndex = 0
        while (isPlaying) {
            val frameDelay = (1000L / animState.fps.coerceAtLeast(1)).coerceAtLeast(45L)
            delay(frameDelay)
            frameIndex = (frameIndex + 1) % animState.frames
        }
    }

    val equippedPieceCount = remember(draft.parts) {
        draft.parts.values.count { it.isNotEmpty() && it != "none" }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TerraForgeColors.InkPrimary)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 1020.dp)
                .fillMaxSize(),
            shape = RoundedCornerShape(20.dp),
            color = TerraForgeColors.ParchmentSurface,
            border = BorderStroke(2.dp, TerraForgeColors.LeatherBorder),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.character_creator_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = TerraForgeColors.InkPrimary
                        )
                        Text(
                            text = "$equippedPieceCount Active Pieces · ${animState.label} · Frame ${frameIndex + 1}/${animState.frames}",
                            style = MaterialTheme.typography.labelLarge,
                            color = TerraForgeColors.InkSecondary
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { draft = CharacterCatalog.randomizeCharacterCustomization() },
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .testTag("creator_randomize_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = TerraForgeColors.ParchmentSlot,
                                contentColor = TerraForgeColors.InkPrimary
                            ),
                            border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.randomize_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                draft = CharacterCustomization()
                                previewKitId = "base"
                            },
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .testTag("creator_reset_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = TerraForgeColors.ParchmentSlot,
                                contentColor = TerraForgeColors.InkPrimary
                            ),
                            border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.reset_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { onSaveAndExit(draft) },
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .testTag("creator_save_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TerraForgeColors.WaxRuby,
                                contentColor = TerraForgeColors.CreamHighlight
                            ),
                            border = BorderStroke(1.5.dp, TerraForgeColors.LeatherBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.save_and_back), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                HorizontalDivider(color = TerraForgeColors.LeatherBorder.copy(alpha = 0.4f))

                // Adaptive Workspace: 2 columns in wide/landscape, stacked in compact portrait
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWide = maxWidth >= 560.dp
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CharacterPreviewStageColumn(
                                sheet = sheet,
                                draft = draft,
                                equippedArmor = activeKit.equippedArmor,
                                activePreviewTool = activeToolPreview,
                                animState = animState,
                                frameIndex = frameIndex,
                                facing = facing,
                                isPlaying = isPlaying,
                                previewKitId = previewKitId,
                                previewToolId = previewToolId,
                                onToggleFacing = { facing = if (facing == 1) -1 else 1 },
                                onTogglePlaying = { isPlaying = !isPlaying },
                                onSelectAnim = {
                                    animState = it
                                    isPlaying = true
                                },
                                onSelectKit = { previewKitId = it },
                                onSelectTool = { previewToolId = it },
                                modifier = Modifier
                                    .weight(0.44f)
                                    .fillMaxHeight()
                            )

                            CharacterPartsAndColorsPanel(
                                draft = draft,
                                activeTab = activeTab,
                                onSelectTab = { activeTab = it },
                                onUpdateDraft = { draft = it },
                                onClearArmorPreview = { previewKitId = "base" },
                                modifier = Modifier
                                    .weight(0.56f)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CharacterPreviewStageColumn(
                                sheet = sheet,
                                draft = draft,
                                equippedArmor = activeKit.equippedArmor,
                                activePreviewTool = activeToolPreview,
                                animState = animState,
                                frameIndex = frameIndex,
                                facing = facing,
                                isPlaying = isPlaying,
                                previewKitId = previewKitId,
                                previewToolId = previewToolId,
                                onToggleFacing = { facing = if (facing == 1) -1 else 1 },
                                onTogglePlaying = { isPlaying = !isPlaying },
                                onSelectAnim = {
                                    animState = it
                                    isPlaying = true
                                },
                                onSelectKit = { previewKitId = it },
                                onSelectTool = { previewToolId = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(0.46f)
                            )

                            CharacterPartsAndColorsPanel(
                                draft = draft,
                                activeTab = activeTab,
                                onSelectTab = { activeTab = it },
                                onUpdateDraft = { draft = it },
                                onClearArmorPreview = { previewKitId = "base" },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(0.54f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterPreviewStageColumn(
    sheet: androidx.compose.ui.graphics.ImageBitmap?,
    draft: CharacterCustomization,
    equippedArmor: EquippedArmorState?,
    activePreviewTool: ToolPreviewOption,
    animState: CharacterAnimationState,
    frameIndex: Int,
    facing: Int,
    isPlaying: Boolean,
    previewKitId: String,
    previewToolId: String,
    onToggleFacing: () -> Unit,
    onTogglePlaying: () -> Unit,
    onSelectAnim: (CharacterAnimationState) -> Unit,
    onSelectKit: (String) -> Unit,
    onSelectTool: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeHeldDef = remember(activePreviewTool.activeItemId) {
        activePreviewTool.activeItemId?.let { GameRegistry.ITEM_REGISTRY[it] }
    }
    val stowedBackDef = remember(activePreviewTool.stowedBackItemId) {
        activePreviewTool.stowedBackItemId?.let { GameRegistry.ITEM_REGISTRY[it] }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Animated Stage Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(TerraForgeColors.ParchmentSlot)
                .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(16.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val footY = size.height * 0.85f
                drawOval(
                    color = Color(0x3824170F),
                    topLeft = Offset(size.width * 0.5f - 48.dp.toPx(), footY - 6.dp.toPx()),
                    size = Size(96.dp.toPx(), 16.dp.toPx())
                )
                if (sheet != null) {
                    val spriteH = (size.height * 0.74f).coerceAtMost(175.dp.toPx())
                    val spriteW = spriteH * (com.terraforge.excavation.engine.BeastfolkSpriteEngine.CELL_W.toFloat() / com.terraforge.excavation.engine.BeastfolkSpriteEngine.CELL_H.toFloat())
                    val isSlash = animState == CharacterAnimationState.SLASH
                    val slashProgress = if (isSlash) {
                        (frameIndex.toFloat() / (animState.frames - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    with(com.terraforge.excavation.engine.BeastfolkSpriteEngine) {
                        drawBeastfolkWithEquipment(
                            sheet = sheet,
                            customization = draft,
                            equippedArmor = equippedArmor,
                            animState = animState,
                            frameIndex = frameIndex,
                            footCenterX = size.width * 0.5f,
                            footBottomY = footY,
                            drawWidthPx = spriteW,
                            drawHeightPx = spriteH,
                            facing = facing,
                            activeItem = activeHeldDef,
                            stowedBackItem = stowedBackDef,
                            isSwinging = isSlash,
                            aimAngleRad = if (facing >= 0) 0f else kotlin.math.PI.toFloat(),
                            easedSwingPhase = slashProgress,
                            lungeImpulse = if (isSlash) kotlin.math.sin(slashProgress * kotlin.math.PI.toFloat()) else 0f
                        )
                    }
                }
            }

            // Corner Playback & Flip Controls
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleFacing)
                        .testTag("creator_flip_button"),
                    shape = RoundedCornerShape(8.dp),
                    color = TerraForgeColors.ParchmentSurface,
                    border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Flip,
                            contentDescription = stringResource(R.string.flip_facing),
                            tint = TerraForgeColors.InkPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onTogglePlaying)
                        .testTag("creator_play_pause_button"),
                    shape = RoundedCornerShape(8.dp),
                    color = TerraForgeColors.ParchmentSurface,
                    border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.toggle_animation),
                            tint = TerraForgeColors.InkPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 7-State Animation Strip
        Text(
            text = stringResource(R.string.animation_preview),
            style = MaterialTheme.typography.labelSmall,
            color = TerraForgeColors.InkSecondary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CharacterAnimationState.entries.forEach { state ->
                val active = animState == state
                Surface(
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectAnim(state) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentSlot,
                    border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) TerraForgeColors.CreamHighlight else TerraForgeColors.InkPrimary
                        )
                    }
                }
            }
        }

        // Armor Preview Kits Strip
        Text(
            text = stringResource(R.string.preview_equipped_armor),
            style = MaterialTheme.typography.labelSmall,
            color = TerraForgeColors.InkSecondary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PREVIEW_KITS.forEach { kit ->
                val active = previewKitId == kit.id
                Surface(
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectKit(kit.id) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) TerraForgeColors.LeatherBorder else TerraForgeColors.ParchmentSlot,
                    border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = kit.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) TerraForgeColors.CreamHighlight else TerraForgeColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Held Tool & Stowed Back Gear Preview Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PREVIEW_TOOLS.forEach { toolOpt ->
                val active = previewToolId == toolOpt.id
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectTool(toolOpt.id) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentSlot,
                    border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = toolOpt.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) TerraForgeColors.CreamHighlight else TerraForgeColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterPartsAndColorsPanel(
    draft: CharacterCustomization,
    activeTab: String,
    onSelectTab: (String) -> Unit,
    onUpdateDraft: (CharacterCustomization) -> Unit,
    onClearArmorPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Tab Switcher
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = TerraForgeColors.ParchmentSlot,
            border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "parts" to stringResource(R.string.tab_parts_pieces),
                    "colors" to stringResource(R.string.tab_colors_palettes)
                ).forEach { (tabId, tabLabel) ->
                    val selected = activeTab == tabId
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectTab(tabId) }
                            .testTag("creator_tab_$tabId"),
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) TerraForgeColors.ParchmentSurface else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, TerraForgeColors.LeatherBorder) else null
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = tabLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) TerraForgeColors.InkPrimary else TerraForgeColors.InkSecondary
                            )
                        }
                    }
                }
            }
        }

        if (activeTab == "parts") {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Quick Species & Archetype Presets Strip
                item(key = "species_archetype_presets") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = TerraForgeColors.ParchmentSlot,
                        border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder.copy(alpha = 0.85f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Species & Archetype Presets",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TerraForgeColors.InkPrimary
                                )
                                Text(
                                    text = "Mix & Match Below",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TerraForgeColors.InkSecondary
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CharacterCatalog.CHARACTER_ARCHETYPE_PRESETS.forEach { preset ->
                                    val isPresetActive = draft.parts["head_snout_eye"] == preset.parts["head_snout_eye"] &&
                                        draft.parts["tail"] == preset.parts["tail"] &&
                                        draft.parts["torso_kilt_collar"] == preset.parts["torso_kilt_collar"]
                                    val furSwatch = CharacterCatalog.FUR_PALETTES.find { it.id == preset.furPaletteId }?.ramp
                                    val clothSwatch = CharacterCatalog.CLOTH_PALETTES.find { it.id == preset.clothPaletteId }?.ramp

                                    Surface(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                onClearArmorPreview()
                                                onUpdateDraft(
                                                    CharacterCustomization(
                                                        furPaletteId = preset.furPaletteId,
                                                        clothPaletteId = preset.clothPaletteId,
                                                        armorPaletteId = preset.armorPaletteId,
                                                        fxPaletteId = preset.fxPaletteId,
                                                        parts = preset.parts
                                                    )
                                                )
                                            }
                                            .testTag("creator_preset_${preset.id}"),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isPresetActive) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentSurface,
                                        border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .size(width = 10.dp, height = 28.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .border(0.8.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(4.dp))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxWidth()
                                                        .background(Color(furSwatch?.lightHex ?: 0xFFFACC15))
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxWidth()
                                                        .background(Color(clothSwatch?.midHex ?: 0xFF822733))
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isPresetActive) TerraForgeColors.CreamHighlight else TerraForgeColors.InkPrimary
                                                )
                                                Text(
                                                    text = preset.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isPresetActive) TerraForgeColors.CreamHighlight.copy(alpha = 0.85f) else TerraForgeColors.InkSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                items(CharacterCatalog.CHARACTER_PART_SLOTS, key = { it.slot.key }) { slotSpec ->
                    val currentVariantId = draft.parts[slotSpec.slot.key] ?: slotSpec.variants.first().id
                    val currentVariant = slotSpec.variants.find { it.id == currentVariantId }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = TerraForgeColors.ParchmentSlot,
                        border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder.copy(alpha = 0.75f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "%02d. %s".format(slotSpec.slot.order, slotSpec.slot.label),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TerraForgeColors.InkPrimary
                                )
                                Text(
                                    text = currentVariant?.name ?: "None",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TerraForgeColors.InkSecondary
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                slotSpec.variants.forEach { variant ->
                                    val isSelected = currentVariantId == variant.id
                                    Surface(
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                if (slotSpec.armorSlotBinding != null) {
                                                    onClearArmorPreview()
                                                }
                                                onUpdateDraft(
                                                    draft.copy(
                                                        parts = draft.parts + (slotSpec.slot.key to variant.id)
                                                    )
                                                )
                                            },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSelected) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentSurface,
                                        border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = variant.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSelected) TerraForgeColors.CreamHighlight else TerraForgeColors.InkPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    PalettePickerCard(
                        title = "Fur & Scale Tone",
                        presets = CharacterCatalog.FUR_PALETTES,
                        selectedId = draft.furPaletteId,
                        customHex = draft.customFurHex ?: "#C28452",
                        isFx = false,
                        onSelectPreset = { onUpdateDraft(draft.copy(furPaletteId = it)) },
                        onSelectCustomHex = { hex ->
                            onUpdateDraft(draft.copy(furPaletteId = "custom", customFurHex = hex))
                        }
                    )
                }
                item {
                    PalettePickerCard(
                        title = "Cloth & Cloak",
                        presets = CharacterCatalog.CLOTH_PALETTES,
                        selectedId = draft.clothPaletteId,
                        customHex = draft.customClothHex ?: "#8B323C",
                        isFx = false,
                        onSelectPreset = { onUpdateDraft(draft.copy(clothPaletteId = it)) },
                        onSelectCustomHex = { hex ->
                            onUpdateDraft(draft.copy(clothPaletteId = "custom", customClothHex = hex))
                        }
                    )
                }
                item {
                    PalettePickerCard(
                        title = "Armor Metal",
                        presets = CharacterCatalog.ARMOR_PALETTES,
                        selectedId = draft.armorPaletteId,
                        customHex = draft.customArmorHex ?: "#7B8794",
                        isFx = false,
                        onSelectPreset = { onUpdateDraft(draft.copy(armorPaletteId = it)) },
                        onSelectCustomHex = { hex ->
                            onUpdateDraft(draft.copy(armorPaletteId = "custom", customArmorHex = hex))
                        }
                    )
                }
                item {
                    PalettePickerCard(
                        title = "Aura & Weapon FX",
                        presets = CharacterCatalog.FX_PALETTES,
                        selectedId = draft.fxPaletteId,
                        customHex = draft.customFxHex ?: "#38BDF8",
                        isFx = true,
                        onSelectPreset = { onUpdateDraft(draft.copy(fxPaletteId = it)) },
                        onSelectCustomHex = { hex ->
                            onUpdateDraft(draft.copy(fxPaletteId = "custom", customFxHex = hex))
                        }
                    )
                }
            }
        }
    }
}

private fun parseRgbFromHex(hex: String): Triple<Int, Int, Int> {
    val clean = hex.trim().removePrefix("#")
    val parsed = clean.toLongOrNull(16) ?: 0xC28452L
    val r = ((parsed shr 16) and 0xFF).toInt()
    val g = ((parsed shr 8) and 0xFF).toInt()
    val b = (parsed and 0xFF).toInt()
    return Triple(r, g, b)
}

private fun formatRgbToHex(r: Int, g: Int, b: Int): String {
    return "#%02X%02X%02X".format(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
}

private val CURATED_CUSTOM_SWATCHES = listOf(
    "#D97706", "#DC2626", "#DB2777", "#7C3AED",
    "#2563EB", "#0891B2", "#059669", "#65A30D",
    "#E2E8F0", "#334155"
)

@Composable
private fun PalettePickerCard(
    title: String,
    presets: List<NamedPalettePreset>,
    selectedId: String,
    customHex: String,
    isFx: Boolean,
    onSelectPreset: (String) -> Unit,
    onSelectCustomHex: (String) -> Unit
) {
    val isCustom = selectedId == "custom"
    val activePreset = presets.find { it.id == selectedId } ?: presets.first()
    var showCustomEditor by remember { mutableStateOf(isCustom) }
    val derivedCustomRamp = remember(customHex, isFx) {
        if (isFx) CharacterCatalog.deriveFxRampFromBaseHex(customHex)
        else CharacterCatalog.deriveRampFromBaseHex(customHex)
    }
    val (rVal, gVal, bVal) = remember(customHex) { parseRgbFromHex(customHex) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = TerraForgeColors.ParchmentSlot,
        border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TerraForgeColors.InkPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isCustom) "Custom $customHex" else activePreset.name,
                        fontFamily = if (isCustom) JetBrainsMonoFamily else null,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isCustom) TerraForgeColors.WaxRuby else TerraForgeColors.InkSecondary
                    )
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                showCustomEditor = !showCustomEditor
                                if (showCustomEditor && !isCustom) {
                                    onSelectCustomHex(customHex)
                                }
                            },
                        shape = RoundedCornerShape(6.dp),
                        color = if (showCustomEditor || isCustom) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentSurface,
                        border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
                    ) {
                        Text(
                            text = if (showCustomEditor) "Hide Hex" else "Custom Hex",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (showCustomEditor || isCustom) TerraForgeColors.CreamHighlight else TerraForgeColors.InkPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    val isSelected = !isCustom && preset.id == selectedId
                    Row(
                        modifier = Modifier
                            .size(width = 48.dp, height = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.2.dp,
                                color = if (isSelected) TerraForgeColors.WaxRuby else TerraForgeColors.LeatherBorder,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectPreset(preset.id) }
                    ) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(preset.ramp.outlineHex)))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(preset.ramp.darkHex)))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(preset.ramp.midHex)))
                        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(preset.ramp.lightHex)))
                    }
                }

                // Custom derived 4-stop swatch chip
                Row(
                    modifier = Modifier
                        .size(width = 56.dp, height = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(
                            width = if (isCustom) 2.5.dp else 1.2.dp,
                            color = if (isCustom) TerraForgeColors.WaxRuby else TerraForgeColors.LeatherBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            showCustomEditor = true
                            onSelectCustomHex(customHex)
                        }
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(derivedCustomRamp.outlineHex)))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(derivedCustomRamp.darkHex)))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(derivedCustomRamp.midHex)))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(derivedCustomRamp.lightHex)))
                }
            }

            if (showCustomEditor) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TerraForgeColors.ParchmentSurface)
                        .border(1.dp, TerraForgeColors.LeatherBorder.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Quick hex swatches
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CURATED_CUSTOM_SWATCHES.forEach { swatchHex ->
                            val (sr, sg, sb) = parseRgbFromHex(swatchHex)
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(sr, sg, sb))
                                    .border(
                                        width = if (customHex.equals(swatchHex, ignoreCase = true)) 2.dp else 1.dp,
                                        color = if (customHex.equals(swatchHex, ignoreCase = true)) TerraForgeColors.WaxRuby else TerraForgeColors.LeatherBorder,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onSelectCustomHex(swatchHex) }
                            )
                        }
                    }

                    // RGB Sliders driving automatic 4-stop ramp derivation
                    RgbSliderRow("R", rVal, Color(0xFFDC2626)) { newR ->
                        onSelectCustomHex(formatRgbToHex(newR, gVal, bVal))
                    }
                    RgbSliderRow("G", gVal, Color(0xFF16A34A)) { newG ->
                        onSelectCustomHex(formatRgbToHex(rVal, newG, bVal))
                    }
                    RgbSliderRow("B", bVal, Color(0xFF2563EB)) { newB ->
                        onSelectCustomHex(formatRgbToHex(rVal, gVal, newB))
                    }
                }
            }
        }
    }
}

@Composable
private fun RgbSliderRow(
    channel: String,
    value: Int,
    accent: Color,
    onChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = channel,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Black,
            color = accent,
            modifier = Modifier.width(14.dp)
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent
            ),
            modifier = Modifier
                .weight(1f)
                .height(24.dp)
        )
        Text(
            text = value.toString().padStart(3, ' '),
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.labelSmall,
            color = TerraForgeColors.InkPrimary,
            modifier = Modifier.width(28.dp)
        )
    }
}
