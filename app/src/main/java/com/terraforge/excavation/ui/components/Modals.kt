package com.terraforge.excavation.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.engine.AssetSpriteManager
import com.terraforge.excavation.engine.ItemIconComposable
import com.terraforge.excavation.model.*
import com.terraforge.excavation.ui.theme.JetBrainsMonoFamily
import com.terraforge.excavation.ui.theme.TerraForgeColors
import com.terraforge.excavation.viewmodel.GameViewModel
import com.terraforge.excavation.viewmodel.TerraForgeUiState
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun WorldLoadingScreen(
    worldName: String,
    worldSeed: Int,
    progress: Float,
    stageLabel: String = "Settling Hydrostatic Basins & 8×8 Strata"
) {
    val context = LocalContext.current
    val dayBg = remember { AssetSpriteManager.loadImageBitmap(context, AssetSpriteManager.START_MENU_DAY_BG) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF140C08)),
        contentAlignment = Alignment.Center
    ) {
        if (dayBg != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawImage(
                    image = dayBg,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(dayBg.width, dayBg.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    filterQuality = FilterQuality.None
                )
                drawRect(color = Color(0x66120A06), size = size)
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(TerraForgeColors.ParchmentBg.copy(alpha = 0.95f))
                .border(3.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(14.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "EXCAVATING ${worldName.uppercase()}",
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
            Text(
                text = "${(progress.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = TerraForgeColors.WaxRuby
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
                .widthIn(max = 720.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(TerraForgeColors.ParchmentBg)
                .border(3.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: 16x16 Sub-Pixel Magnified Sculpting Canvas flanked by directional pan arrows
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(
                    onClick = { viewModel.moveChiselFocus(0, -1) },
                    colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) { Text("↑", fontWeight = FontWeight.Black) }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Button(
                        onClick = { viewModel.moveChiselFocus(-1, 0) },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.size(width = 34.dp, height = 56.dp)
                    ) { Text("←", fontWeight = FontWeight.Black) }

                    Box(
                        modifier = Modifier
                            .size(236.dp)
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
                                    val hasGrassCap = bId == BlockId.DIRT && (world.floraMeta[idx] and 0x04) != 0
                                    val fType = FluidType.fromInt(world.fluidTypes[idx])
                                    val hasWall = world.walls[idx] != WallId.NONE.id

                                    for (py in 0 until 8) {
                                        val rowBits = world.pixelRows[rowBase + py]
                                        val sandBits = world.sandOverlayRows[rowBase + py]
                                        val fluidBits = world.fluidRows[rowBase + py]
                                        for (px in 0 until 8) {
                                            val gx = txOff * 8 + px
                                            val gy = tyOff * 8 + py
                                            val bit = 1 shl px
                                            val destroyed = (rowBits and bit) != 0
                                            val hasSand = (sandBits and bit) != 0
                                            val hasFluid = (fluidBits and bit) != 0 && fType != FluidType.NONE

                                            val col = when {
                                                hasSand -> if ((px + py) % 2 == 0) Color(0xFFE8C684) else Color(0xFFC49A54)
                                                bId == BlockId.AIR || destroyed || meta == null -> {
                                                    if (hasWall) Color(0xFF2B1C12) else Color(0xFF17100C)
                                                }
                                                hasGrassCap && py <= 1 -> {
                                                    if ((px + py) % 2 == 0) Color(0xFF4ADE80) else Color(0xFF22C55E)
                                                }
                                                else -> {
                                                    if ((px + py) % 3 == 0) Color(meta.accentColorHex) else Color(meta.primaryColorHex)
                                                }
                                            }
                                            drawRect(
                                                color = col,
                                                topLeft = Offset(gx * cellW, gy * cellH),
                                                size = Size(cellW - 0.8f, cellH - 0.8f)
                                            )
                                            if (hasFluid) {
                                                drawRect(
                                                    color = Color(fType.bodyColorHex).copy(alpha = 0.62f),
                                                    topLeft = Offset(gx * cellW, gy * cellH),
                                                    size = Size(cellW - 0.8f, cellH - 0.8f)
                                                )
                                            }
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

                    Button(
                        onClick = { viewModel.moveChiselFocus(1, 0) },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.size(width = 34.dp, height = 56.dp)
                    ) { Text("→", fontWeight = FontWeight.Black) }
                }

                Button(
                    onClick = { viewModel.moveChiselFocus(0, 1) },
                    colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) { Text("↓", fontWeight = FontWeight.Black) }
            }

            // Right: Mode Toggle, World Paused Badge & Controls
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CHISEL 2×2 SCULPTOR",
                        style = MaterialTheme.typography.titleMedium,
                        color = TerraForgeColors.InkTitle
                    )
                    Text(
                        text = "WORLD PAUSED",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = TerraForgeColors.CreamCard,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(TerraForgeColors.WaxRuby)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "Tap or drag 8×8 sub-pixels across tile window ($focusTx, $focusTy). Supports terrain, grass caps, fluids & sand overlays.",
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
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Carve Pixel", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { carveMode = false },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (!carveMode) TerraForgeColors.EmeraldSuccess else TerraForgeColors.ParchmentSlot,
                            contentColor = if (!carveMode) Color.White else TerraForgeColors.InkTitle
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Restore Pixel", fontWeight = FontWeight.Bold)
                    }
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
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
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
                            .heightIn(min = 48.dp)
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
    var mapZoom by remember { mutableFloatStateOf(1.25f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var canvasSizePx by remember { mutableStateOf(Size.Zero) }

    // Pre-bake 1:1 420x360 crisp ImageBitmap instead of 151,200 drawRect calls per frame
    val mapBitmap = remember(uiState.worldRevision) {
        val w = world.width
        val h = world.height
        val pixels = IntArray(w * h)
        val unexpColor = 0xFF120B07.toInt()
        val bedrockColor = 0xFF000000.toInt()
        val sandOverlayColor = 0xFFE8C684.toInt()
        val wallColor = 0xFF2B1D14.toInt()
        val skyColor = 0xFF284B6E.toInt()
        val cavernColor = 0xFF15100D.toInt()

        for (ty in 0 until h) {
            val rowOff = ty * w
            for (tx in 0 until w) {
                val idx = rowOff + tx
                if (world.explored[idx] == 0) {
                    pixels[idx] = unexpColor
                    continue
                }
                val bId = BlockId.fromInt(world.blocks[idx])
                val fVol = world.fluids[idx]
                val rowBase = idx * PIXELS_PER_BLOCK_SIDE
                val hasSand = world.sandOverlayRows[rowBase] != 0 ||
                    world.sandOverlayRows[rowBase + 3] != 0 ||
                    world.sandOverlayRows[rowBase + 7] != 0
                pixels[idx] = when {
                    bId == BlockId.BEDROCK -> bedrockColor
                    bId != BlockId.AIR -> (GameRegistry.BLOCK_REGISTRY[bId]?.primaryColorHex ?: 0xFF64748BL).toInt()
                    hasSand -> sandOverlayColor
                    fVol > 0.1f -> FluidType.fromInt(world.fluidTypes[idx]).bodyColorHex.toInt()
                    world.walls[idx] != WallId.NONE.id -> wallColor
                    ty <= world.surfaceHeights[tx] -> skyColor
                    else -> cavernColor
                }
            }
        }
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    fun centerOnPlayer() {
        if (canvasSizePx.width <= 0f || canvasSizePx.height <= 0f) return
        val baseCellW = canvasSizePx.width / world.width
        val baseCellH = canvasSizePx.height / world.height
        val baseScale = minOf(baseCellW, baseCellH)
        val drawW = world.width * baseScale * mapZoom
        val drawH = world.height * baseScale * mapZoom
        val pFracX = (uiState.player.x / TILE_SIZE) / world.width
        val pFracY = (uiState.player.y / TILE_SIZE) / world.height
        panOffset = Offset(
            x = (0.5f - pFracX) * drawW,
            y = (0.5f - pFracY) * drawH
        )
    }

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
                    color = TerraForgeColors.InkTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { mapZoom = (mapZoom - 0.4f).coerceAtLeast(1f) },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) { Text("-") }
                    Button(
                        onClick = { mapZoom = (mapZoom + 0.4f).coerceAtMost(5.0f) },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) { Text("+") }
                    Button(
                        onClick = {
                            if (mapZoom < 2.0f) mapZoom = 2.4f
                            centerOnPlayer()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.EmeraldSuccess),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("map_center_player_button")
                    ) { Text("Center") }
                    Button(
                        onClick = {
                            mapZoom = 1f
                            panOffset = Offset.Zero
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerraForgeColors.LeatherBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("map_fit_button")
                    ) { Text("Fit") }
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
                        detectTransformGestures { _, pan, zoomDelta, _ ->
                            mapZoom = (mapZoom * zoomDelta).coerceIn(1f, 5.5f)
                            panOffset += pan
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    canvasSizePx = size
                    val baseScale = minOf(size.width / world.width, size.height / world.height)
                    val cellPx = baseScale * mapZoom
                    val drawW = world.width * cellPx
                    val drawH = world.height * cellPx
                    val originX = (size.width - drawW) * 0.5f + panOffset.x
                    val originY = (size.height - drawH) * 0.5f + panOffset.y

                    drawImage(
                        image = mapBitmap,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(mapBitmap.width, mapBitmap.height),
                        dstOffset = IntOffset(originX.roundToInt(), originY.roundToInt()),
                        dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                        filterQuality = FilterQuality.None
                    )

                    // Spawn beacon (emerald green)
                    val sx = originX + (world.spawnX / TILE_SIZE) * cellPx
                    val sy = originY + (world.spawnY / TILE_SIZE) * cellPx
                    drawCircle(color = Color(0xFF14181F), radius = 6.5f, center = Offset(sx, sy))
                    drawCircle(color = Color(0xFF22C55E), radius = 4.8f, center = Offset(sx, sy))

                    // Active enemies (orange dots)
                    for (enemy in viewModel.enemies) {
                        val ex = originX + (enemy.x / TILE_SIZE) * cellPx
                        val ey = originY + (enemy.y / TILE_SIZE) * cellPx
                        drawCircle(color = Color(0xFFF97316), radius = 3.5f, center = Offset(ex, ey))
                    }

                    // Player crimson marker
                    val pTx = (uiState.player.x + uiState.player.width * 0.5f) / TILE_SIZE
                    val pTy = (uiState.player.y + uiState.player.height * 0.5f) / TILE_SIZE
                    val px = originX + pTx * cellPx
                    val py = originY + pTy * cellPx
                    drawCircle(color = Color(0xFF14181F), radius = 7.2f, center = Offset(px, py))
                    drawCircle(color = Color(0xFFEF4444), radius = 5.4f, center = Offset(px, py))
                }
            }
        }
    }
}

private fun formatContainerBadge(slot: InventorySlot, item: ItemDefinition?): String? {
    val payload = slot.fluidPayload
    if (payload != null && payload.amountPixels > 0 && payload.fluidType != FluidType.NONE) {
        val prefix = payload.fluidType.shortTag
        val pct = (payload.amountPixels * 100f / PIXELS_PER_FULL_BLOCK).roundToInt().coerceIn(1, 100)
        return "$prefix$pct%"
    }
    if (slot.count <= 1) return null
    val isPixel = item?.category == ItemCategory.PIXEL_STACK ||
        item?.category == ItemCategory.WALL ||
        item?.category == ItemCategory.MATERIAL
    return if (slot.count >= 1000) "${"%.1f".format(slot.count / 1000f)}k"
    else if (isPixel) "${slot.count}p"
    else slot.count.toString()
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
    val displayTitle = uiState.activeContainerTitle.ifBlank {
        GameRegistry.BLOCK_REGISTRY[uiState.activeContainerBlockId]?.name ?: "Container"
    }
    var lastTouchedSlot by remember(key) { mutableStateOf<InventorySlot?>(null) }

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
                    text = "$displayTitle ($key) • Tap to transfer",
                    style = MaterialTheme.typography.titleMedium,
                    color = TerraForgeColors.InkTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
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
                        val item = slot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
                        val badge = slot?.let { formatContainerBadge(it, item) }
                        val modTint = slot?.modifierId
                            ?.takeIf { it != "standard" }
                            ?.let { GameRegistry.MODIFIER_PREFIXES[it]?.colorHex }
                            ?.let { Color(it) }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(TerraForgeColors.CreamCard)
                                .border(
                                    width = if (modTint != null) 2.dp else 1.5.dp,
                                    color = modTint ?: TerraForgeColors.LeatherBorder,
                                    shape = RoundedCornerShape(7.dp)
                                )
                                .clickable {
                                    lastTouchedSlot = slot
                                    viewModel.moveContainerSlotToInventory(idx)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (slot != null) {
                                ItemIconComposable(
                                    itemId = slot.itemId,
                                    modifierId = slot.modifierId,
                                    fluidPayload = slot.fluidPayload,
                                    sizeDp = 26.dp
                                )
                                if (badge != null) {
                                    Text(
                                        text = badge,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TerraForgeColors.InkTitle,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .background(TerraForgeColors.CreamCard.copy(alpha = 0.8f), RoundedCornerShape(3.dp))
                                            .padding(horizontal = 2.dp)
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
                        val item = slot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
                        val badge = slot?.let { formatContainerBadge(it, item) }
                        val modTint = slot?.modifierId
                            ?.takeIf { it != "standard" }
                            ?.let { GameRegistry.MODIFIER_PREFIXES[it]?.colorHex }
                            ?.let { Color(it) }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(TerraForgeColors.ParchmentSlot)
                                .border(
                                    width = if (modTint != null) 1.8.dp else 1.dp,
                                    color = modTint ?: TerraForgeColors.LeatherBorder,
                                    shape = RoundedCornerShape(7.dp)
                                )
                                .clickable {
                                    lastTouchedSlot = slot
                                    viewModel.moveInventorySlotToContainer(idx)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (slot != null) {
                                ItemIconComposable(
                                    itemId = slot.itemId,
                                    modifierId = slot.modifierId,
                                    fluidPayload = slot.fluidPayload,
                                    sizeDp = 24.dp
                                )
                                if (badge != null) {
                                    Text(
                                        text = badge,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TerraForgeColors.InkTitle,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .background(TerraForgeColors.CreamCard.copy(alpha = 0.8f), RoundedCornerShape(3.dp))
                                            .padding(horizontal = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Inspected / last transferred item footer
            val footerSlot = lastTouchedSlot
            val footerItem = footerSlot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
            if (footerSlot != null && footerItem != null) {
                val modName = footerSlot.modifierId
                    ?.takeIf { it != "standard" }
                    ?.let { GameRegistry.MODIFIER_PREFIXES[it]?.name }
                val label = if (modName != null) "$modName ${footerItem.name}" else footerItem.name
                Text(
                    text = "$label — ${footerItem.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TerraForgeColors.InkMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
