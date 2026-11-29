package com.terraforge.excavation.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.engine.ItemIconComposable
import com.terraforge.excavation.model.*
import com.terraforge.excavation.ui.theme.JetBrainsMonoFamily
import com.terraforge.excavation.ui.theme.TerraForgeColors
import com.terraforge.excavation.viewmodel.GameViewModel
import com.terraforge.excavation.viewmodel.TerraForgeUiState
import kotlin.math.floor

@Composable
fun WorldLoadingScreen(
    worldName: String,
    worldSeed: Int,
    progress: Float,
    stageLabel: String = "Settling Hydrostatic Basins & 8×8 Strata"
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF140C08)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(TerraForgeColors.ParchmentBg)
                .border(3.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(14.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "EXCAVATING $worldName",
                style = MaterialTheme.typography.titleLarge,
                color = TerraForgeColors.InkTitle
            )
            Text(
                text = "Seed #$worldSeed • $stageLabel",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                color = TerraForgeColors.InkMuted
            )
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = TerraForgeColors.WaxRuby,
                trackColor = TerraForgeColors.ParchmentSlot,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
            )
        }
    }
}

@Composable
fun ChiselZoomModal(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    var carveMode by remember { mutableStateOf(true) }
    val world = viewModel.worldBuffers
    val focusTx = uiState.chiselFocusTx.coerceIn(0, world.width - 2)
    val focusTy = uiState.chiselFocusTy.coerceIn(0, world.height - 2)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA0C0704))
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(TerraForgeColors.ParchmentBg)
                .border(3.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: 16x16 Sub-Pixel Magnified Sculpting Canvas (2x2 Tiles)
            Box(
                modifier = Modifier
                    .size(272.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF140C08))
                    .border(2.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                    .testTag("chisel_sculpt_canvas")
                    .pointerInput(focusTx, focusTy, carveMode) {
                        fun applyAtOffset(pos: Offset) {
                            val cellW = size.width / 16f
                            val cellH = size.height / 16f
                            val gx = floor(pos.x / cellW).toInt().coerceIn(0, 15)
                            val gy = floor(pos.y / cellH).toInt().coerceIn(0, 15)
                            val tx = focusTx + (gx / 8)
                            val ty = focusTy + (gy / 8)
                            val px = gx % 8
                            val py = gy % 8
                            viewModel.sculptWithChisel(tx, ty, px, py, carveMode)
                        }
                        detectTapGestures { pos -> applyAtOffset(pos) }
                    }
                    .pointerInput(focusTx, focusTy, carveMode) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val cellW = size.width / 16f
                            val cellH = size.height / 16f
                            val gx = floor(change.position.x / cellW).toInt().coerceIn(0, 15)
                            val gy = floor(change.position.y / cellH).toInt().coerceIn(0, 15)
                            val tx = focusTx + (gx / 8)
                            val ty = focusTy + (gy / 8)
                            val px = gx % 8
                            val py = gy % 8
                            viewModel.sculptWithChisel(tx, ty, px, py, carveMode)
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val rev = uiState.worldRevision
                    if (rev < 0) return@Canvas
                    val cellW = size.width / 16f
                    val cellH = size.height / 16f

                    for (tyOff in 0..1) {
                        for (txOff in 0..1) {
                            val tx = focusTx + txOff
                            val ty = focusTy + tyOff
                            val idx = ty * world.width + tx
                            val bId = BlockId.fromInt(world.blocks[idx])
                            val meta = GameRegistry.BLOCK_REGISTRY[bId]
                            val rowBase = idx * PIXELS_PER_BLOCK_SIDE

                            for (py in 0 until 8) {
                                val rowBits = world.pixelRows[rowBase + py]
                                for (px in 0 until 8) {
                                    val gx = txOff * 8 + px
                                    val gy = tyOff * 8 + py
                                    val destroyed = (rowBits and (1 shl px)) != 0
                                    val col = if (bId == BlockId.AIR || destroyed || meta == null) {
                                        Color(0xFF1F140E)
                                    } else {
                                        if ((px + py) % 3 == 0) Color(meta.accentColorHex) else Color(meta.primaryColorHex)
                                    }
                                    drawRect(
                                        color = col,
                                        topLeft = Offset(gx * cellW, gy * cellH),
                                        size = Size(cellW - 1f, cellH - 1f)
                                    )
                                }
                            }
                        }
                    }

                    // 2x2 Tile boundary divider lines
                    drawLine(
                        color = Color(0xFFFACC15),
                        start = Offset(size.width * 0.5f, 0f),
                        end = Offset(size.width * 0.5f, size.height),
                        strokeWidth = 2f
                    )
                    drawLine(
                        color = Color(0xFFFACC15),
                        start = Offset(0f, size.height * 0.5f),
                        end = Offset(size.width, size.height * 0.5f),
                        strokeWidth = 2f
                    )
                }
            }

            // Right: Mode Toggle & Pan Controls
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "CHISEL 2×2 PRECISION SCULPTOR",
                    style = MaterialTheme.typography.titleMedium,
                    color = TerraForgeColors.InkTitle
                )
                Text(
                    text = "Tap or drag individual 8×8 sub-pixels across the 2×2 tile window ($focusTx, $focusTy).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TerraForgeColors.InkMuted
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { carveMode = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (carveMode) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentSlot,
                            contentColor = if (carveMode) TerraForgeColors.CreamCard else TerraForgeColors.InkTitle
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Carve Pixel", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { carveMode = false },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (!carveMode) TerraForgeColors.EmeraldSuccess else TerraForgeColors.ParchmentSlot,
                            contentColor = if (!carveMode) Color.White else TerraForgeColors.InkTitle
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Restore Pixel", fontWeight = FontWeight.Bold)
                    }
                }

                // Directional Nudge Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = { viewModel.moveChiselFocus(-1, 0) },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        modifier = Modifier.weight(1f)
                    ) { Text("←") }
                    Button(
                        onClick = { viewModel.moveChiselFocus(0, -1) },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        modifier = Modifier.weight(1f)
                    ) { Text("↑") }
                    Button(
                        onClick = { viewModel.moveChiselFocus(0, 1) },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        modifier = Modifier.weight(1f)
                    ) { Text("↓") }
                    Button(
                        onClick = { viewModel.moveChiselFocus(1, 0) },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        modifier = Modifier.weight(1f)
                    ) { Text("→") }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.centerChiselFocus() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TerraForgeColors.ParchmentSlot,
                            contentColor = TerraForgeColors.InkTitle
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Center on Player")
                    }
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TerraForgeColors.WaxRuby,
                            contentColor = TerraForgeColors.CreamCard
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("close_chisel_modal_button")
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
fun FullScreenMapModal(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val world = viewModel.worldBuffers
    var mapZoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC0A0604))
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .background(TerraForgeColors.ParchmentBg)
                .border(3.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(14.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CARTOGRAPHY ATLAS • ${uiState.worldName.uppercase()} (SEED #${uiState.worldSeed})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TerraForgeColors.InkTitle
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { mapZoom = (mapZoom - 0.35f).coerceAtLeast(1f) },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) { Text("Zoom -") }
                    Button(
                        onClick = { mapZoom = (mapZoom + 0.35f).coerceAtMost(3.5f) },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) { Text("Zoom +") }
                    Button(
                        onClick = {
                            mapZoom = 1f
                            panOffset = Offset.Zero
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) { Text("Reset") }
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.WaxRuby),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("close_full_map_button")
                    ) { Text("Close ✕") }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF120B07))
                    .border(2.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            panOffset += dragAmount
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cellW = (size.width / world.width) * mapZoom
                    val cellH = (size.height / world.height) * mapZoom
                    val originX = (size.width - cellW * world.width) * 0.5f + panOffset.x
                    val originY = (size.height - cellH * world.height) * 0.5f + panOffset.y

                    for (ty in 0 until world.height) {
                        for (tx in 0 until world.width) {
                            val idx = ty * world.width + tx
                            if (world.explored[idx] == 0) continue
                            val bId = BlockId.fromInt(world.blocks[idx])
                            val fVol = world.fluids[idx]
                            val col = when {
                                bId != BlockId.AIR -> Color(GameRegistry.BLOCK_REGISTRY[bId]?.primaryColorHex ?: 0xFF64748B)
                                fVol > 0.1f -> Color(FluidType.fromInt(world.fluidTypes[idx]).bodyColorHex)
                                world.walls[idx] != WallId.NONE.id -> Color(0xFF2B1D14)
                                else -> Color(0xFF1E293B)
                            }
                            drawRect(
                                color = col,
                                topLeft = Offset(originX + tx * cellW, originY + ty * cellH),
                                size = Size(cellW + 0.5f, cellH + 0.5f)
                            )
                        }
                    }

                    // Player marker
                    val pTx = uiState.player.x / TILE_SIZE
                    val pTy = uiState.player.y / TILE_SIZE
                    drawCircle(
                        color = Color(0xFFEF4444),
                        radius = 5.5f,
                        center = Offset(originX + pTx * cellW, originY + pTy * cellH)
                    )
                }
            }
        }
    }
}

@Composable
fun ContainerModal(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val key = uiState.activeContainerKey ?: return
    val containerSlots = uiState.containerStorage[key] ?: List(12) { null }
    val blockName = GameRegistry.BLOCK_REGISTRY[uiState.activeContainerBlockId]?.name ?: "Container"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA0C0704))
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(TerraForgeColors.ParchmentBg)
                .border(3.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$blockName Storage ($key) • Tap items to transfer",
                    style = MaterialTheme.typography.titleMedium,
                    color = TerraForgeColors.InkTitle
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { viewModel.storeMatchingToContainer() },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) { Text("Store Matching", fontSize = 11.sp) }
                    Button(
                        onClick = { viewModel.takeAllFromContainer() },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.EmeraldSuccess),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) { Text("Take All", fontSize = 11.sp) }
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.WaxRuby),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("close_container_button")
                    ) { Text("Close ✕", fontSize = 11.sp) }
                }
            }

            // 12 Container Slots (2 rows of 6)
            Text("CONTAINER SLOTS", style = MaterialTheme.typography.labelSmall, color = TerraForgeColors.InkMuted)
            for (r in 0 until 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in 0 until 6) {
                        val idx = r * 6 + c
                        val slot = containerSlots.getOrNull(idx)
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(TerraForgeColors.CreamCard)
                                .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(7.dp))
                                .clickable { viewModel.moveContainerSlotToInventory(idx) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (slot != null) {
                                ItemIconComposable(itemId = slot.itemId, modifierId = slot.modifierId, sizeDp = 24.dp)
                                if (slot.count > 1) {
                                    Text(
                                        text = slot.count.toString(),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TerraForgeColors.InkTitle,
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Player Backpack Slots (3 rows of 8)
            Text("YOUR BACKPACK (TAP TO DEPOSIT)", style = MaterialTheme.typography.labelSmall, color = TerraForgeColors.InkMuted)
            for (r in 0 until 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (c in 0 until 8) {
                        val idx = r * 8 + c
                        val slot = uiState.inventory.getOrNull(idx)
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(TerraForgeColors.ParchmentSlot)
                                .border(1.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(7.dp))
                                .clickable { viewModel.moveInventorySlotToContainer(idx) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (slot != null) {
                                ItemIconComposable(itemId = slot.itemId, modifierId = slot.modifierId, sizeDp = 22.dp)
                                if (slot.count > 1) {
                                    Text(
                                        text = slot.count.toString(),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TerraForgeColors.InkTitle,
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
