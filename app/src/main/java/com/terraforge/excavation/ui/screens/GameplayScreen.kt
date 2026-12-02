package com.terraforge.excavation.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.data.ToolFramework
import com.terraforge.excavation.engine.AmbientWildlifeEngine
import com.terraforge.excavation.engine.AssetSpriteManager
import com.terraforge.excavation.engine.AssetSpriteManager.drawCharacterFrame
import com.terraforge.excavation.engine.BeastfolkSpriteEngine
import com.terraforge.excavation.engine.ChunkRenderer.drawBibleEnemy
import com.terraforge.excavation.engine.ChunkRenderer.drawEntityContactShadow
import com.terraforge.excavation.engine.ChunkRenderer.drawVisibleChunks
import com.terraforge.excavation.engine.ChunkRenderer.drawWholeBlockDamageOverlays
import com.terraforge.excavation.engine.ItemIconComposable
import com.terraforge.excavation.engine.ParallaxBackgroundEngine
import com.terraforge.excavation.engine.WeatherAmbientEngine
import com.terraforge.excavation.engine.WorldEngine
import com.terraforge.excavation.model.*
import com.terraforge.excavation.ui.theme.JetBrainsMonoFamily
import com.terraforge.excavation.ui.theme.TerraForgeColors
import com.terraforge.excavation.viewmodel.GameViewModel
import com.terraforge.excavation.viewmodel.TerraForgeUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

@Composable
fun GameplayScreen(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val world = viewModel.worldBuffers
    val zoom = uiState.cameraZoom
    // Decoupled 60 FPS canvas clock (read only inside the Canvas DrawScope)
    val frameTickState = viewModel.frameTick.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.autoSaveWorldInBackground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Tinted 10-layer indexed LUT character sprite sheet
    val characterSheet = remember(uiState.characterCustomization, uiState.player.equippedArmor) {
        AssetSpriteManager.getTintedCharacterSheet(
            context = context,
            customization = uiState.characterCustomization,
            equippedArmor = uiState.player.equippedArmor
        )
    }

    val activeSlot = uiState.inventory.getOrNull(uiState.selectedHotbarIdx)
    val activeItem = activeSlot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
    val stowedBackItem = remember(uiState.inventory, uiState.selectedHotbarIdx) {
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
    val isChiselEquipped = activeItem?.utilityKind == UtilityToolKind.CHISEL
    val swingStats = remember(activeSlot, uiState.player.equippedArmor, uiState.activeWeather) {
        WorldEngine.resolveActiveSwingStats(activeSlot, uiState.player, uiState.activeWeather)
    }

    // Dynamic Floating Attack Thumbstick state (spawns at pointer-down on hold/drag)
    var floatingStickActive by remember { mutableStateOf(false) }
    var floatingStickAnchor by remember { mutableStateOf(Offset.Zero) }
    var floatingStickKnob by remember { mutableStateOf(Offset.Zero) }
    var floatingStickAimAngle by remember { mutableFloatStateOf(0f) }
    var floatingStickPullMag by remember { mutableFloatStateOf(0f) }

    // Frame dt tracker for smooth ParallaxBackgroundEngine cross-fades
    val lastDrawMsRef = remember { longArrayOf(System.currentTimeMillis()) }
    val reusableVolumetricPath = remember { Path() }
    val floatingTextPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
    }
    val globalSurfaceTileY = remember(uiState.worldRevision, world.seed) {
        ParallaxBackgroundEngine.computeGlobalAverageSurfaceTileY(world)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0604))
    ) {
        // 1. Primary 2D World Sandbox Canvas (60 FPS Chunk-Cached Rendering + Tap/Floating-Stick Arbiter)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("world_sandbox_canvas")
                .pointerInput(uiState.cameraZoom, swingStats.reachTiles) {
                    val dragThresholdPx = with(density) { 10.dp.toPx() }
                    val maxRadiusPx = with(density) { 46.dp.toPx() }
                    val holdThresholdMs = 220L

                    fun screenToWorld(pos: Offset): Pair<Float, Float> {
                        val liveP = viewModel.livePlayer
                        val pCenterX = liveP.x + liveP.width * 0.5f
                        val pCenterY = liveP.y + liveP.height * 0.5f
                        val scale = uiState.cameraZoom * 2.2f
                        val viewWorldW = size.width / scale
                        val viewWorldH = size.height / scale
                        val camX = (pCenterX - viewWorldW * 0.5f).coerceIn(0f, (world.width * TILE_SIZE - viewWorldW).coerceAtLeast(0f))
                        val camY = (pCenterY - viewWorldH * 0.5f).coerceIn(0f, (world.height * TILE_SIZE - viewWorldH).coerceAtLeast(0f))
                        return Pair(camX + pos.x / scale, camY + pos.y / scale)
                    }

                    fun dispatchFloatingStick(anchor: Offset, current: Offset) {
                        val delta = current - anchor
                        val dist = delta.getDistance()
                        val clamped = if (dist > maxRadiusPx && dist > 0.001f) {
                            delta * (maxRadiusPx / dist)
                        } else {
                            delta
                        }
                        floatingStickKnob = clamped
                        val mag = if (maxRadiusPx > 0f) (dist / maxRadiusPx).coerceIn(0f, 1f) else 0f
                        floatingStickPullMag = mag

                        val liveP = viewModel.livePlayer
                        val pCenterX = liveP.x + liveP.width * 0.5f
                        val pCenterY = liveP.y + liveP.height * 0.5f
                        val reachPx = swingStats.reachTiles * TILE_SIZE * 0.85f

                        if (dist > 4f) {
                            val angle = atan2(delta.y, delta.x)
                            floatingStickAimAngle = angle
                            val targetX = pCenterX + cos(angle) * reachPx
                            val targetY = pCenterY + sin(angle) * reachPx
                            viewModel.updateAttackInput(true, angle, targetX, targetY)
                        } else {
                            val (wx, wy) = screenToWorld(anchor)
                            val angle = atan2(wy - pCenterY, wx - pCenterX)
                            floatingStickAimAngle = angle
                            viewModel.updateAttackInput(true, angle, wx, wy)
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        val downTime = System.currentTimeMillis()
                        var engagedStick = false
                        var released = false

                        // Wait phase: discriminate quick tap (<220ms & <10dp drag) vs hold/drag floating stick
                        while (!engagedStick && !released) {
                            val remainingMs = (holdThresholdMs - (System.currentTimeMillis() - downTime)).coerceAtLeast(1L)
                            val event = withTimeoutOrNull(remainingMs) { awaitPointerEvent() }
                            if (event == null) {
                                // Hold duration exceeded -> engage floating stick right at anchor
                                engagedStick = true
                                floatingStickActive = true
                                floatingStickAnchor = downPos
                                dispatchFloatingStick(downPos, downPos)
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                released = true
                                break
                            }
                            val movedDist = (change.position - downPos).getDistance()
                            if (movedDist >= dragThresholdPx) {
                                change.consume()
                                engagedStick = true
                                floatingStickActive = true
                                floatingStickAnchor = downPos
                                dispatchFloatingStick(downPos, change.position)
                                break
                            }
                        }

                        if (!engagedStick) {
                            // Quick tap -> world interaction first (door, chest, bed, berry bush), else single strike/build
                            val (worldX, worldY) = screenToWorld(downPos)
                            val tx = floor(worldX / TILE_SIZE).toInt()
                            val ty = floor(worldY / TILE_SIZE).toInt()
                            if (!viewModel.interactWithWorldTile(tx, ty)) {
                                val liveP = viewModel.livePlayer
                                val pCenterX = liveP.x + liveP.width * 0.5f
                                val pCenterY = liveP.y + liveP.height * 0.5f
                                val angle = atan2(worldY - pCenterY, worldX - pCenterX)
                                viewModel.updateAttackInput(true, angle, worldX, worldY)
                                coroutineScope.launch {
                                    delay(95L)
                                    if (!floatingStickActive) {
                                        viewModel.updateAttackInput(false, 0f, 0f, 0f)
                                    }
                                }
                            }
                        } else {
                            // Continuous floating-thumbstick drag loop
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    change?.consume()
                                    break
                                }
                                change.consume()
                                dispatchFloatingStick(downPos, change.position)
                            }
                            floatingStickActive = false
                            floatingStickKnob = Offset.Zero
                            floatingStickPullMag = 0f
                            viewModel.updateAttackInput(false, 0f, 0f, 0f)
                        }
                    }
                }
        ) {
            // Read frameTick inside the draw phase so ONLY the Canvas redraws at 60 FPS
            val tick = frameTickState.value
            if (tick < 0L) return@Canvas

            val nowMs = System.currentTimeMillis()
            val dtMs = (nowMs - lastDrawMsRef[0]).coerceIn(1L, 64L).toFloat()
            lastDrawMsRef[0] = nowMs

            val livePlayer = viewModel.livePlayer
            val screenW = size.width
            val screenH = size.height
            val scale = zoom * 2.2f
            val pCenterX = livePlayer.x + livePlayer.width * 0.5f
            val pCenterY = livePlayer.y + livePlayer.height * 0.5f

            val viewWorldW = screenW / scale
            val viewWorldH = screenH / scale
            viewModel.updateViewportWorldBounds(viewWorldW, viewWorldH)

            val rawCamX = (pCenterX - viewWorldW * 0.5f).coerceIn(0f, (world.width * TILE_SIZE - viewWorldW).coerceAtLeast(0f))
            val rawCamY = (pCenterY - viewWorldH * 0.5f).coerceIn(0f, (world.height * TILE_SIZE - viewWorldH).coerceAtLeast(0f))
            val camX = (rawCamX * scale).roundToInt() / scale
            val camY = (rawCamY * scale).roundToInt() / scale
            val camCenterX = camX + viewWorldW * 0.5f
            val camCenterY = camY + viewWorldH * 0.5f

            // 1. Subterranean Void Base + Full Parity Multi-Biome 2D Parallax Sky, Sun/Moon, Aurora & Subterranean Cavern Backdrop
            drawRect(color = Color(0xFF0A0604), size = size)
            val centerTx = (camCenterX / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
            val localSurfaceTileY = world.surfaceHeights[centerTx]
            with(ParallaxBackgroundEngine) {
                renderParallaxBackdrop(
                    context = context,
                    cameraCenterX = camCenterX,
                    cameraCenterY = camCenterY,
                    worldTime = viewModel.liveWorldTime,
                    activeBiome = uiState.currentBiome,
                    localSurfaceTileY = localSurfaceTileY,
                    dtMs = dtMs,
                    renderScale = scale,
                    globalSurfaceTileY = globalSurfaceTileY,
                    worldWidthTiles = world.width
                )
            }

            // Visible tile bounds
            val minTx = floor(camX / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
            val maxTx = ceil((camX + viewWorldW) / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
            val minTy = floor(camY / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
            val maxTy = ceil((camY + viewWorldH) / TILE_SIZE).toInt().coerceIn(0, world.height - 1)

            val tileScreenPx = TILE_SIZE * scale
            val subPixelScreenPx = tileScreenPx / PIXELS_PER_BLOCK_SIDE

            // 2. Render Cached 16x16-Tile Chunks with Per-2x2-Sub-Pixel Volumetric Lighting & Day/Night Color Temperature
            drawVisibleChunks(
                context = context,
                world = world,
                camX = camX,
                camY = camY,
                scale = scale,
                minTx = minTx,
                maxTx = maxTx,
                minTy = minTy,
                maxTy = maxTy
            )

            // 2b. Live 60 FPS Dormant Side-Facing Dark-Ash Portal Veil Pass (muted dark-ash swirl with slow drift)
            val portalTimeSec = (nowMs % 3600_000L) / 1000f
            val riftDeepGrey = Color(0xFF1B1F26)
            val riftMidGrey = Color(0xFF232830)
            val riftSwirlGrey = Color(0xFF2E343E)
            val riftCoreGrey = Color(0xFF3B424E)
            val riftMoteGrey = Color(0xFF4A5260)
            val riftOutline = Color(0xFF14181F)
            val px1 = (scale * 1f).coerceAtLeast(1f)
            for (ty in minTy..maxTy) {
                val rowOff = ty * world.width
                for (tx in minTx..maxTx) {
                    val idx = rowOff + tx
                    if (BlockId.fromInt(world.blocks[idx]) != BlockId.PORTAL_RIFT) continue
                    val fMeta = world.floraMeta[idx]
                    val distFromStone = fMeta and 0x03 // 0 = emerging from dark stone spine, 1 = outer billowing veil front
                    val localY = (fMeta ushr 2) and 0x03 // 0 = bottom row, 3 = top row
                    val isEast = (fMeta and 0x10) != 0
                    val tileLeftScreen = (tx * TILE_SIZE - camX) * scale
                    val tileTopScreen = (ty * TILE_SIZE - camY) * scale

                    for (subY in 0 until PIXELS_PER_BLOCK_SIDE) {
                        val archSubY = (3 - localY) * 8 + subY // 0..31 from top of the 4-tile opening to bottom
                        val normY = (archSubY - 15.5f) / 15.5f
                        val billowOffset = 0.45f * sin(normY * 4.0f - portalTimeSec * 0.85f)
                        val maxOutwardSub = (14.6f - 2.8f * (normY * normY) + billowOffset).toInt().coerceIn(9, 15)
                        val sy = tileTopScreen + subY * subPixelScreenPx
                        for (subX in 0 until PIXELS_PER_BLOCK_SIDE) {
                            val localSubFromStone = if (!isEast) subX else (7 - subX)
                            val outwardSubX = distFromStone * 8 + localSubFromStone // 0..15 outward from the stone spine
                            if (outwardSubX > maxOutwardSub) continue

                            val normOut = outwardSubX / 15f
                            // Slow, sluggish dormant ash waves & eddies drifting outward from the dark stone spine
                            val outwardStream = sin(normOut * 6.4f - portalTimeSec * 1.15f + sin(normY * 3.4f + portalTimeSec * 0.65f))
                            val eddyCurl = cos(normY * 5.2f - normOut * 4.0f + portalTimeSec * 0.82f)
                            val wave = outwardStream * 0.62f + eddyCurl * 0.38f - normOut * 0.36f
                            val isMote = outwardSubX in 1 until (maxOutwardSub - 1) &&
                                sin(normOut * 11f - portalTimeSec * 1.45f + archSubY * 0.95f) > 0.94f

                            val isLeadingOutline = outwardSubX == maxOutwardSub
                            val subColor = when {
                                isLeadingOutline -> riftOutline
                                isMote -> riftMoteGrey
                                outwardSubX <= 1 || wave > 0.46f -> riftCoreGrey
                                wave > -0.02f -> riftSwirlGrey
                                wave > -0.46f && outwardSubX < maxOutwardSub - 1 -> riftMidGrey
                                else -> riftDeepGrey
                            }
                            val sx = tileLeftScreen + subX * subPixelScreenPx
                            drawRect(
                                color = subColor,
                                topLeft = Offset(sx, sy),
                                size = Size(subPixelScreenPx + 0.4f, subPixelScreenPx + 0.4f)
                            )
                        }
                    }

                    // Crisp 1px #14181F outline where the portal veil meets the dark stone emitter spine, lintel, and plinth
                    if (distFromStone == 0) {
                        val spineEdgeX = if (!isEast) tileLeftScreen else (tileLeftScreen + tileScreenPx - px1)
                        drawRect(riftOutline, Offset(spineEdgeX, tileTopScreen), Size(px1, tileScreenPx))
                    }
                    if (localY == 3) {
                        drawRect(riftOutline, Offset(tileLeftScreen, tileTopScreen), Size(tileScreenPx, px1))
                    }
                    if (localY == 0) {
                        drawRect(riftOutline, Offset(tileLeftScreen, tileTopScreen + tileScreenPx - px1), Size(tileScreenPx, px1))
                    }
                }
            }

            // 3. Felled Falling Trees rotating/dropping before bursting into wood & foliage pixels
            for (tree in viewModel.fallingTrees) {
                val pivotScreenX = (tree.pivotWorldX - camX) * scale
                val pivotScreenY = (tree.pivotWorldY - camY) * scale
                val deg = tree.angleRad * (180f / PI.toFloat())
                val treeTx = (tree.pivotWorldX / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
                val treeTy = (tree.pivotWorldY / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
                val treeIdx = treeTy * world.width + treeTx
                val treeShade = world.getEffectiveTileLight(treeIdx, treeTx, treeTy).coerceIn(0.08f, 1.0f).pow(0.85f)
                val treeTint = world.getEffectiveTileTintRgb(treeIdx, treeTx, treeTy)
                val tTr = ((treeTint ushr 16) and 0xFF) / 255f
                val tTg = ((treeTint ushr 8) and 0xFF) / 255f
                val tTb = (treeTint and 0xFF) / 255f
                fun shadeTreeColor(c: Color): Color = Color(
                    red = (c.red * treeShade * (0.72f + 0.28f * tTr)).coerceIn(0f, 1f),
                    green = (c.green * treeShade * (0.72f + 0.28f * tTg)).coerceIn(0f, 1f),
                    blue = (c.blue * treeShade * (0.72f + 0.28f * tTb)).coerceIn(0f, 1f),
                    alpha = c.alpha
                )
                val outlineColor = shadeTreeColor(Color(0xFF14181F))
                val pxEdge = (scale * 1f).coerceAtLeast(1f)

                rotate(degrees = deg, pivot = Offset(pivotScreenX, pivotScreenY)) {
                    for (tile in tree.tiles) {
                        if (tile.intactPixels <= 0) continue
                        val tileLeft = pivotScreenX + (tile.relTx - 0.5f) * tileScreenPx
                        val tileTop = pivotScreenY + (tile.relTy - 1f) * tileScreenPx
                        for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                            val destroyedMask = tile.pixelRowMasks[py] and 0xFF
                            if (destroyedMask == 0xFF) continue
                            val subTop = tileTop + py * subPixelScreenPx
                            var px = 0
                            while (px < PIXELS_PER_BLOCK_SIDE) {
                                if ((destroyedMask and (1 shl px)) == 0) {
                                    var spanEnd = px + 1
                                    while (spanEnd < PIXELS_PER_BLOCK_SIDE && (destroyedMask and (1 shl spanEnd)) == 0) {
                                        spanEnd++
                                    }
                                    val spanLeft = tileLeft + px * subPixelScreenPx
                                    val spanW = (spanEnd - px) * subPixelScreenPx + 0.3f
                                    drawRect(
                                        color = outlineColor,
                                        topLeft = Offset(spanLeft - pxEdge, subTop - pxEdge),
                                        size = Size(spanW + pxEdge * 2f, subPixelScreenPx + pxEdge * 2f)
                                    )
                                    px = spanEnd
                                } else {
                                    px++
                                }
                            }
                        }
                    }

                    for (tile in tree.tiles) {
                        if (tile.intactPixels <= 0) continue
                        val isWood = tile.blockId == BlockId.WOOD
                        val primaryColor = shadeTreeColor(
                            if (isWood) {
                                when (tile.species) {
                                    1 -> Color(0xFFE7DFD1)
                                    2 -> Color(0xFF4A2E1C)
                                    else -> Color(0xFF92491D)
                                }
                            } else {
                                when (tile.species) {
                                    1 -> Color(0xFF22C55E)
                                    2 -> Color(0xFF0D9488)
                                    else -> Color(0xFF16A34A)
                                }
                            }
                        )
                        val secondaryColor = shadeTreeColor(
                            if (isWood) {
                                when (tile.species) {
                                    1 -> Color(0xFFAE9C84)
                                    2 -> Color(0xFF26160C)
                                    else -> Color(0xFF5C280B)
                                }
                            } else {
                                when (tile.species) {
                                    1 -> Color(0xFF15803D)
                                    2 -> Color(0xFF115E59)
                                    else -> Color(0xFF14532D)
                                }
                            }
                        )

                        val tileLeft = pivotScreenX + (tile.relTx - 0.5f) * tileScreenPx
                        val tileTop = pivotScreenY + (tile.relTy - 1f) * tileScreenPx
                        for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                            val destroyedMask = tile.pixelRowMasks[py] and 0xFF
                            if (destroyedMask == 0xFF) continue
                            val subTop = tileTop + py * subPixelScreenPx
                            var px = 0
                            while (px < PIXELS_PER_BLOCK_SIDE) {
                                if ((destroyedMask and (1 shl px)) == 0) {
                                    var spanEnd = px + 1
                                    while (spanEnd < PIXELS_PER_BLOCK_SIDE && (destroyedMask and (1 shl spanEnd)) == 0) {
                                        spanEnd++
                                    }
                                    val spanLeft = tileLeft + px * subPixelScreenPx
                                    val spanW = (spanEnd - px) * subPixelScreenPx + 0.3f
                                    drawRect(
                                        color = if ((py + tile.relTx) % 3 == 0) secondaryColor else primaryColor,
                                        topLeft = Offset(spanLeft, subTop),
                                        size = Size(spanW, subPixelScreenPx + 0.3f)
                                    )
                                    px = spanEnd
                                } else {
                                    px++
                                }
                            }
                        }
                    }
                }
            }

            // 4. Dynamic 8x8 Sub-Pixel Cellular Fluids (4-stop depth, cavern occlusion & crest foam)
            val animTimeSec = (nowMs % 60000L) / 1000f
            val wavePhase = (animTimeSec * 4.2f).toInt()
            for (ty in minTy..maxTy) {
                val screenY = (ty * TILE_SIZE - camY) * scale
                val rowOffset = ty * world.width
                for (tx in minTx..maxTx) {
                    val idx = rowOffset + tx
                    val fluidVol = world.fluids[idx]
                    if (fluidVol > 0.005f) {
                        val fType = FluidType.fromInt(world.fluidTypes[idx])
                        if (fType != FluidType.NONE) {
                            val screenX = (tx * TILE_SIZE - camX) * scale
                            val rowBase = idx * PIXELS_PER_BLOCK_SIDE
                            val isMagma = fType == FluidType.MAGMA
                            val tileLight = world.getEffectiveTileLight(idx, tx, ty).coerceIn(0.07f, 1.0f)
                            val fluidShade = if (isMagma) 1.0f else tileLight.pow(0.85f)
                            val tintRgb = world.getEffectiveTileTintRgb(idx, tx, ty)
                            val tr = ((tintRgb ushr 16) and 0xFF) / 255f
                            val tg = ((tintRgb ushr 8) and 0xFF) / 255f
                            val tb = (tintRgb and 0xFF) / 255f
                            fun shadeFluidColor(c: Color): Color = if (isMagma) {
                                c
                            } else {
                                Color(
                                    red = (c.red * fluidShade * (0.72f + 0.28f * tr)).coerceIn(0f, 1f),
                                    green = (c.green * fluidShade * (0.72f + 0.28f * tg)).coerceIn(0f, 1f),
                                    blue = (c.blue * fluidShade * (0.72f + 0.28f * tb)).coerceIn(0f, 1f),
                                    alpha = c.alpha
                                )
                            }

                            val deepBodyColor = shadeFluidColor(
                                Color(fType.bodyColorHex).copy(alpha = if (isMagma) 0.96f else 0.78f)
                            )
                            val midSurfaceColor = shadeFluidColor(
                                when (fType) {
                                    FluidType.WATER -> Color(0xFF0EA5E9).copy(alpha = 0.72f)
                                    FluidType.ACID -> Color(0xFF10B981).copy(alpha = 0.78f)
                                    FluidType.MAGMA -> Color(0xFFF97316).copy(alpha = 0.96f)
                                    else -> deepBodyColor
                                }
                            )
                            val crestColor = shadeFluidColor(Color(fType.crestColorHex).copy(alpha = 0.96f))
                            val rimOutlineColor = Color(0xFF14181F).copy(
                                alpha = if (isMagma) 0.85f else (0.48f * (0.35f + 0.65f * tileLight))
                            )
                            val specGlintColor = shadeFluidColor(Color(0xFFFFFDF7).copy(alpha = 0.92f))
                            val rimH = (1f * scale).coerceAtLeast(1f)

                            for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                                val fMask = world.fluidRows[rowBase + py]
                                if (fMask == 0) continue
                                val aboveMask = if (py > 0) {
                                    world.fluidRows[rowBase + py - 1]
                                } else if (ty > 0) {
                                    world.fluidRows[((ty - 1) * world.width + tx) * PIXELS_PER_BLOCK_SIDE + 7]
                                } else 0

                                val subTop = screenY + py * subPixelScreenPx
                                val bodyTint = if (py <= 2 && fluidVol < 0.92f) midSurfaceColor else deepBodyColor
                                var px = 0
                                while (px < PIXELS_PER_BLOCK_SIDE) {
                                    val bit = 1 shl px
                                    if ((fMask and bit) != 0) {
                                        val isCrest = (aboveMask and bit) == 0
                                        var spanEnd = px + 1
                                        while (spanEnd < PIXELS_PER_BLOCK_SIDE) {
                                            val nextBit = 1 shl spanEnd
                                            if ((fMask and nextBit) != 0 && (((aboveMask and nextBit) == 0) == isCrest)) {
                                                spanEnd++
                                            } else {
                                                break
                                            }
                                        }
                                        val spanLeft = screenX + px * subPixelScreenPx
                                        val spanW = (spanEnd - px) * subPixelScreenPx + 0.4f
                                        drawRect(
                                            color = bodyTint,
                                            topLeft = Offset(spanLeft, subTop),
                                            size = Size(spanW, subPixelScreenPx + 0.4f)
                                        )
                                        if (isCrest) {
                                            drawRect(
                                                color = rimOutlineColor,
                                                topLeft = Offset(spanLeft, subTop - rimH * 0.6f),
                                                size = Size(spanW, rimH)
                                            )
                                            drawRect(
                                                color = crestColor,
                                                topLeft = Offset(spanLeft, subTop + rimH * 0.4f),
                                                size = Size(spanW, (subPixelScreenPx * 0.55f).coerceAtLeast(1.4f))
                                            )
                                            if (((tx + px + wavePhase) and 3) == 0 && spanEnd - px >= 2) {
                                                val glintLeft = screenX + (px + 1) * subPixelScreenPx
                                                drawRect(
                                                    color = specGlintColor,
                                                    topLeft = Offset(glintLeft, subTop + rimH * 0.4f),
                                                    size = Size(subPixelScreenPx * 0.85f, (subPixelScreenPx * 0.42f).coerceAtLeast(1.2f))
                                                )
                                            }
                                        }
                                        px = spanEnd
                                    } else {
                                        px++
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Physical sky-borne Monsoon Rain droplets
            for (drop in viewModel.skyRainDrops) {
                val rx = (drop.x - camX) * scale
                val ry = (drop.y - camY) * scale
                if (rx in -10f..screenW + 10f && ry in -20f..screenH + 20f) {
                    drawRect(
                        color = Color(0xCC38BDF8),
                        topLeft = Offset(rx, ry),
                        size = Size((2f * scale).coerceAtLeast(2f), (4.5f * scale).coerceAtLeast(5f))
                    )
                }
            }

            // 5. Sub-Pixel Volumetric Light Shafts & Occluded Colored Emissive Ray Fans
            val volumetricPath = reusableVolumetricPath
            for (shaft in world.activeVolumetricShafts) {
                val topX = (shaft.entryWorldX - camX) * scale
                val topY = (shaft.entryWorldY - camY) * scale
                val topW = (shaft.widthPx * scale).coerceAtLeast(2f * scale)
                val botY = ((shaft.entryWorldY + shaft.lengthPx) - camY) * scale
                val botX = ((shaft.entryWorldX + shaft.tiltDx) - camX) * scale - topW * 0.35f
                val botW = topW * 1.75f

                if (topX + botW < -40f || topX - botW > screenW + 40f || botY < -20f || topY > screenH + 20f) {
                    continue
                }

                val shaftColor = Color(shaft.colorHex)
                val coreAlpha = (0.22f * shaft.intensity).coerceIn(0.05f, 0.28f)

                volumetricPath.reset()
                volumetricPath.moveTo(topX, topY)
                volumetricPath.lineTo(topX + topW, topY)
                volumetricPath.lineTo(botX + botW, botY)
                volumetricPath.lineTo(botX, botY)
                volumetricPath.close()

                drawPath(
                    path = volumetricPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            shaftColor.copy(alpha = coreAlpha),
                            shaftColor.copy(alpha = coreAlpha * 0.55f),
                            Color.Transparent
                        ),
                        startY = topY,
                        endY = botY
                    ),
                    blendMode = BlendMode.Plus
                )

                val moteSeed = (shaft.entryWorldX.toInt() * 31 + shaft.entryWorldY.toInt() * 17)
                for (m in 0..2) {
                    val mFrac = ((m * 0.33f + animTimeSec * 0.14f + (moteSeed and 15) * 0.06f) % 1.0f)
                    val mx = topX + (botX - topX) * mFrac + topW * (0.25f + 0.5f * ((moteSeed + m * 7) % 5) / 5f)
                    val my = topY + (botY - topY) * mFrac
                    drawCircle(
                        color = shaftColor.copy(alpha = coreAlpha * (1f - mFrac) * 1.6f),
                        radius = (1.1f * scale).coerceAtLeast(1.5f),
                        center = Offset(mx, my),
                        blendMode = BlendMode.Plus
                    )
                }
            }

            for (emitter in world.activeVolumetricEmitters) {
                val emScreenX = (emitter.worldX - camX) * scale
                val emScreenY = (emitter.worldY - camY) * scale
                val maxRadScreen = emitter.radiusPx * scale
                if (emScreenX + maxRadScreen < -20f || emScreenX - maxRadScreen > screenW + 20f ||
                    emScreenY + maxRadScreen < -20f || emScreenY - maxRadScreen > screenH + 20f
                ) {
                    continue
                }
                val verts = emitter.rayVerticesWorld
                if (verts.size < 6) continue

                volumetricPath.reset()
                var vIdx = 0
                while (vIdx + 1 < verts.size) {
                    val vx = (verts[vIdx] - camX) * scale
                    val vy = (verts[vIdx + 1] - camY) * scale
                    if (vIdx == 0) {
                        volumetricPath.moveTo(vx, vy)
                    } else {
                        volumetricPath.lineTo(vx, vy)
                    }
                    vIdx += 2
                }
                volumetricPath.close()

                val emColor = Color(emitter.colorHex)
                val flicker = 0.94f + 0.06f * sin(animTimeSec * 7.5f + emitter.worldX * 0.2f)
                val centerAlpha = (0.26f * emitter.intensity * flicker).coerceIn(0.06f, 0.34f)

                drawPath(
                    path = volumetricPath,
                    brush = Brush.radialGradient(
                        colors = listOf(
                            emColor.copy(alpha = centerAlpha),
                            emColor.copy(alpha = centerAlpha * 0.45f),
                            Color.Transparent
                        ),
                        center = Offset(emScreenX, emScreenY),
                        radius = maxRadScreen.coerceAtLeast(8f)
                    ),
                    blendMode = BlendMode.Plus
                )
            }

            // 6. Whole-Block 4-Stage Crack & Shake Overlays on Player-Placed Blocks & Furniture
            drawWholeBlockDamageOverlays(
                world = world,
                damageMap = viewModel.wholeBlockDamageMap,
                nowMs = nowMs,
                camLeftWorldX = camX,
                camTopWorldY = camY,
                scale = scale,
                minTx = minTx,
                maxTx = maxTx,
                minTy = minTy,
                maxTy = maxTy
            )

            // 7. Ambient Critter Wildlife (13 Species, Perching, Fireflies, Birds, Bats, Crystal Moths)
            with(AmbientWildlifeEngine) {
                renderAmbientWildlife(
                    camLeftWorldX = camX,
                    camTopWorldY = camY,
                    scale = scale,
                    viewWorldW = viewWorldW,
                    viewWorldH = viewWorldH,
                    world = world
                )
            }

            // 8. Dropped Harvested Pixels (3x3 world px with 1x1 highlight corner, shaded by local day/night light)
            for (drop in viewModel.droppedPixels) {
                val dx = (drop.x - camX) * scale
                val dy = (drop.y - camY) * scale
                val dTx = (drop.x / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
                val dTy = (drop.y / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
                val dShade = world.getEffectiveTileLight(dTy * world.width + dTx, dTx, dTy).coerceIn(0.18f, 1.0f).pow(0.80f)
                val pSize = (3f * scale).coerceAtLeast(3.5f)
                val cornerSize = (1f * scale).coerceAtLeast(1.2f)
                val mainCol = Color(drop.colorHex)
                val accCol = Color(drop.accentColorHex)
                drawRect(
                    color = Color(
                        red = (mainCol.red * dShade).coerceIn(0f, 1f),
                        green = (mainCol.green * dShade).coerceIn(0f, 1f),
                        blue = (mainCol.blue * dShade).coerceIn(0f, 1f),
                        alpha = mainCol.alpha
                    ),
                    topLeft = Offset(dx - pSize * 0.5f, dy - pSize * 0.5f),
                    size = Size(pSize, pSize)
                )
                drawRect(
                    color = Color(
                        red = (accCol.red * dShade).coerceIn(0f, 1f),
                        green = (accCol.green * dShade).coerceIn(0f, 1f),
                        blue = (accCol.blue * dShade).coerceIn(0f, 1f),
                        alpha = accCol.alpha
                    ),
                    topLeft = Offset(dx - pSize * 0.5f, dy - pSize * 0.5f),
                    size = Size(cornerSize, cornerSize)
                )
            }

            // 9. Biome/Stratum Enemies (13 Species with Grounded Contact Shadows & 4-Stop Shaded Pixel Art)
            for (enemy in viewModel.enemies) {
                val eFootX = enemy.x + enemy.width * 0.5f
                val eFootY = enemy.y + enemy.height
                val eTx = (eFootX / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
                val eTy = ((enemy.y + enemy.height * 0.5f) / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
                val eLight = world.getEffectiveTileLight(eTy * world.width + eTx, eTx, eTy)
                drawEntityContactShadow(
                    world = world,
                    entityCenterX = eFootX,
                    entityBottomY = eFootY,
                    entityWidth = enemy.width,
                    camX = camX,
                    camY = camY,
                    scale = scale
                )
                drawBibleEnemy(
                    enemy = enemy,
                    camX = camX,
                    camY = camY,
                    scale = scale,
                    lightLevel = eLight
                )
            }

            // 10. Combat Impact Particles
            for (pt in viewModel.combatParticles) {
                val px = (pt.x - camX) * scale
                val py = (pt.y - camY) * scale
                val pAlpha = (pt.ttlMs.toFloat() / pt.maxTtlMs.toFloat()).coerceIn(0f, 1f)
                val pSz = (pt.sizePx * scale).coerceAtLeast(2f)
                drawRect(
                    color = Color(pt.colorHex).copy(alpha = pAlpha),
                    topLeft = Offset(px - pSz * 0.5f, py - pSz * 0.5f),
                    size = Size(pSz, pSz)
                )
            }

            // 11. 360° Swing-Arc Traces
            for (trace in viewModel.swingTraces) {
                val cx = (trace.centerX - camX) * scale
                val cy = (trace.centerY - camY) * scale
                val radiusPx = trace.outerRadiusPx * scale
                val alpha = (trace.ttlMs.toFloat() / trace.maxTtlMs.toFloat()).coerceIn(0f, 1f)
                val startDeg = (trace.aimAngleRad - trace.arcHalfRad) * (180f / PI.toFloat())
                val sweepDeg = (trace.arcHalfRad * 2f) * (180f / PI.toFloat())

                drawArc(
                    color = Color(trace.colorHex).copy(alpha = alpha * 0.42f),
                    startAngle = startDeg,
                    sweepAngle = sweepDeg,
                    useCenter = true,
                    topLeft = Offset(cx - radiusPx, cy - radiusPx),
                    size = Size(radiusPx * 2f, radiusPx * 2f)
                )
                drawArc(
                    color = Color(trace.accentColorHex).copy(alpha = alpha * 0.85f),
                    startAngle = startDeg,
                    sweepAngle = sweepDeg,
                    useCenter = false,
                    topLeft = Offset(cx - radiusPx, cy - radiusPx),
                    size = Size(radiusPx * 2f, radiusPx * 2f),
                    style = Stroke(width = 2.5f * scale)
                )
            }

            // 12. Player Contact Shadow, 10-Layer Character Sprite & Held Tool/Weapon
            drawEntityContactShadow(
                world = world,
                entityCenterX = livePlayer.x + livePlayer.width * 0.5f,
                entityBottomY = livePlayer.y + livePlayer.height,
                entityWidth = livePlayer.width * 1.28f,
                camX = camX,
                camY = camY,
                scale = scale
            )

            val footCenterX = (livePlayer.x + livePlayer.width * 0.5f - camX) * scale
            val footBottomY = (livePlayer.y + livePlayer.height - camY) * scale
            // 2.5-tile heroic proportions (40 world pixels tall, exact 32:48 aspect ratio = 26.67 x 40.0 world px)
            val charDrawH = 40f * scale
            val charDrawW = (40f * (BeastfolkSpriteEngine.CELL_W.toFloat() / BeastfolkSpriteEngine.CELL_H.toFloat())) * scale

            val swingPhase = (1f - livePlayer.swingProgress.coerceIn(0f, 1f))
            val easedSwingPhase = 1f - (1f - swingPhase) * (1f - swingPhase) * (1f - swingPhase)
            val isSwinging = livePlayer.swingProgress > 0.04f
            val lungeImpulse = if (isSwinging) sin(swingPhase * PI.toFloat()) else 0f

            val animState = when {
                livePlayer.hitAnimTimerMs > 0L -> CharacterAnimationState.HIT_DEFEAT
                isSwinging -> CharacterAnimationState.SLASH
                !livePlayer.onGround -> CharacterAnimationState.JUMP
                livePlayer.landSquashTimerMs > 55L && abs(livePlayer.vx) < 0.8f -> CharacterAnimationState.JUMP
                livePlayer.isCrouching -> CharacterAnimationState.CROUCH
                abs(livePlayer.vx) > 2.62f -> CharacterAnimationState.DASH
                abs(livePlayer.vx) > 0.22f -> CharacterAnimationState.WALK
                else -> CharacterAnimationState.IDLE
            }
            val animFrame = when (animState) {
                CharacterAnimationState.SLASH -> {
                    (easedSwingPhase * animState.frames)
                        .toInt()
                        .coerceIn(0, animState.frames - 1)
                }
                CharacterAnimationState.HIT_DEFEAT -> {
                    val progress = 1f - (livePlayer.hitAnimTimerMs.toFloat() / 420f).coerceIn(0f, 1f)
                    (progress * animState.frames).toInt().coerceIn(0, animState.frames - 1)
                }
                CharacterAnimationState.JUMP -> {
                    if (livePlayer.onGround && livePlayer.landSquashTimerMs > 0L) {
                        7
                    } else {
                        when {
                            livePlayer.vy < -5.4f -> 0
                            livePlayer.vy < -3.0f -> 1
                            livePlayer.vy < -1.1f -> 2
                            livePlayer.vy < 0.2f -> 3
                            livePlayer.vy < 1.4f -> 4
                            livePlayer.vy < 3.6f -> 5
                            else -> 6
                        }.coerceIn(0, animState.frames - 1)
                    }
                }
                CharacterAnimationState.CROUCH -> (animState.frames - 1).coerceAtLeast(0)
                else -> ((nowMs / (1000L / animState.fps)) % animState.frames).toInt()
            }

            // Dynamic jump/landing squash-and-stretch + attack lunge/torso lean
            var charScaleX = 1f
            var charScaleY = 1f
            var torsoLeanDeg = 0f

            if (!livePlayer.onGround) {
                when {
                    livePlayer.vy < -1.2f -> {
                        val riseRatio = (-livePlayer.vy / 7.65f).coerceIn(0f, 1f)
                        charScaleX = 1f - 0.10f * riseRatio
                        charScaleY = 1f + 0.11f * riseRatio
                    }
                    abs(livePlayer.vy) <= 1.2f -> {
                        val apexRatio = 1f - (abs(livePlayer.vy) / 1.2f).coerceIn(0f, 1f)
                        charScaleX = 1f + 0.04f * apexRatio
                        charScaleY = 1f - 0.03f * apexRatio
                    }
                    else -> {
                        val fallRatio = ((livePlayer.vy - 1.2f) / 8.5f).coerceIn(0f, 1f)
                        charScaleX = 1f - 0.08f * fallRatio
                        charScaleY = 1f + 0.09f * fallRatio
                    }
                }
                torsoLeanDeg = (livePlayer.vx * 1.35f).coerceIn(-6.5f, 6.5f)
            } else if (livePlayer.landSquashTimerMs > 0L) {
                val landRatio = (livePlayer.landSquashTimerMs.toFloat() / 145f).coerceIn(0f, 1f)
                val landWave = sin(landRatio * PI.toFloat())
                charScaleX = 1f + 0.14f * landWave
                charScaleY = 1f - 0.12f * landWave
            }

            if (isSwinging) {
                charScaleX *= (1f + 0.05f * lungeImpulse)
                charScaleY *= (1f - 0.03f * lungeImpulse)
                torsoLeanDeg += livePlayer.facing * (7.5f * lungeImpulse)
            }

            val lungeShiftX = if (isSwinging) cos(livePlayer.aimAngle) * (1.8f * scale * lungeImpulse) else 0f
            val renderFootX = footCenterX + lungeShiftX

            if (characterSheet != null) {
                with(BeastfolkSpriteEngine) {
                    drawBeastfolkWithEquipment(
                        sheet = characterSheet,
                        customization = uiState.characterCustomization,
                        equippedArmor = uiState.player.equippedArmor,
                        animState = animState,
                        frameIndex = animFrame,
                        footCenterX = renderFootX,
                        footBottomY = footBottomY,
                        drawWidthPx = charDrawW,
                        drawHeightPx = charDrawH,
                        facing = livePlayer.facing,
                        activeItem = activeItem,
                        activeFluidPayload = activeSlot?.fluidPayload,
                        stowedBackItem = stowedBackItem,
                        isSwinging = isSwinging,
                        aimAngleRad = livePlayer.aimAngle,
                        easedSwingPhase = easedSwingPhase,
                        lungeImpulse = lungeImpulse,
                        arcDegrees = swingStats.arcDegrees,
                        scaleX = charScaleX,
                        scaleY = charScaleY,
                        torsoLeanDeg = torsoLeanDeg
                    )
                }
            } else {
                drawRect(
                    color = Color(0xFFD97706),
                    topLeft = Offset(renderFootX - livePlayer.width * 0.5f * scale, footBottomY - livePlayer.height * scale),
                    size = Size(livePlayer.width * scale, livePlayer.height * scale)
                )
            }

            // 13. Cast Fishing Line, Pixel-Art Bobber & Bite Splash Rings
            val bobber = viewModel.activeBobber
            if (bobber != null) {
                val rodTipX = footCenterX + livePlayer.facing * (13.2f * scale)
                val rodTipY = footBottomY - (18.5f * scale)
                val bobberScreenX = (bobber.x - camX) * scale
                val bobberScreenY = (bobber.y - camY) * scale

                val segments = 8
                val sagPx = if (bobber.phase == FishingBobberPhase.BITE) 2f * scale else 6f * scale
                var prevX = rodTipX
                var prevY = rodTipY
                for (s in 1..segments) {
                    val t = s.toFloat() / segments.toFloat()
                    val curX = rodTipX + (bobberScreenX - rodTipX) * t
                    val parabola = 4f * t * (1f - t)
                    val curY = rodTipY + (bobberScreenY - rodTipY) * t + parabola * sagPx
                    drawLine(
                        color = Color(0xFFE2E8F0),
                        start = Offset(prevX, prevY),
                        end = Offset(curX, curY),
                        strokeWidth = (0.9f * scale).coerceAtLeast(1.5f)
                    )
                    prevX = curX
                    prevY = curY
                }

                if (bobber.phase == FishingBobberPhase.BITE) {
                    val pulse = ((nowMs % 320L) / 320f)
                    drawCircle(
                        color = Color(0xFF7DD3FC).copy(alpha = (1f - pulse) * 0.85f),
                        radius = (3.5f + pulse * 7.5f) * scale,
                        center = Offset(bobberScreenX, bobberScreenY + 1.5f * scale),
                        style = Stroke(width = (1.1f * scale).coerceAtLeast(1.5f))
                    )
                }

                val bHalfW = 2.2f * scale
                val bHalfH = 2.8f * scale
                drawRect(
                    color = Color(0xFF14181F),
                    topLeft = Offset(bobberScreenX - bHalfW - 1f, bobberScreenY - bHalfH - 1f),
                    size = Size(bHalfW * 2f + 2f, bHalfH * 2f + 2f)
                )
                drawRect(
                    color = Color(0xFFFEF3C7),
                    topLeft = Offset(bobberScreenX - bHalfW, bobberScreenY - bHalfH),
                    size = Size(bHalfW * 2f, bHalfH)
                )
                drawRect(
                    color = Color(0xFFE11D48),
                    topLeft = Offset(bobberScreenX - bHalfW, bobberScreenY),
                    size = Size(bHalfW * 2f, bHalfH)
                )
            }

            // 15. Biome-Gated Shelter-Aware Weather Ambient Pass (Rain, Sandstorm, Blizzard, Ashfall, Spores)
            with(WeatherAmbientEngine) {
                renderBiomeWeatherAmbientPass(
                    world = world,
                    weather = uiState.activeWeather,
                    camLeftWorldX = camX,
                    camTopWorldY = camY,
                    renderZoom = scale,
                    startTx = minTx,
                    endTx = maxTx,
                    startTy = minTy,
                    animClockMs = (nowMs % 3_600_000L).toFloat(),
                    hazeExposureFactor = viewModel.hazeExposure
                )
            }

            // 16. Floating Combat, Healing, Bucket & Harvest Numbers (on top of lightmap & haze, zero per-frame Paint allocation)
            if (viewModel.floatingTexts.isNotEmpty()) {
                floatingTextPaint.textSize = (11f * (scale / 3.5f).coerceIn(0.85f, 1.35f)) * density.density
                for (ft in viewModel.floatingTexts) {
                    val fx = (ft.x - camX) * scale
                    val fy = (ft.y - camY) * scale
                    val alphaInt = ((ft.ttlMs.toFloat() / ft.maxTtlMs.toFloat()).coerceIn(0f, 1f) * 255).toInt()
                    val rgb = (ft.colorHex.toInt() and 0x00FFFFFF)
                    floatingTextPaint.color = (alphaInt shl 24) or 0x14181F
                    drawContext.canvas.nativeCanvas.drawText(ft.text, fx + 2f, fy + 2f, floatingTextPaint)
                    drawContext.canvas.nativeCanvas.drawText(ft.text, fx - 1.5f, fy, floatingTextPaint)
                    floatingTextPaint.color = (alphaInt shl 24) or rgb
                    drawContext.canvas.nativeCanvas.drawText(ft.text, fx, fy, floatingTextPaint)
                }
            }
        }

        // 2. Dynamic Floating Attack Thumbstick Overlay (matches web FloatingAttackThumbstick parchment/crimson chrome)
        if (floatingStickActive) {
            FloatingAttackThumbstickOverlay(
                anchor = floatingStickAnchor,
                knobOffset = floatingStickKnob,
                aimAngleRad = floatingStickAimAngle,
                pullMag = floatingStickPullMag
            )
        }

        // 3. Complete Gameplay HUD Overlay
        GameplayHudOverlay(
            uiState = uiState,
            viewModel = viewModel,
            isChiselEquipped = isChiselEquipped
        )
    }
}

@Composable
private fun FloatingAttackThumbstickOverlay(
    anchor: Offset,
    knobOffset: Offset,
    aimAngleRad: Float,
    pullMag: Float
) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("attack_thumbstick")
    ) {
        val outerR = 46.dp.toPx()
        val innerGuideR = outerR * 0.52f
        val knobR = 18.dp.toPx()

        // Parchment outer base disc with crimson rim
        drawCircle(
            color = TerraForgeColors.ParchmentBg.copy(alpha = 0.78f),
            radius = outerR,
            center = anchor
        )
        drawCircle(
            color = TerraForgeColors.WaxRuby.copy(alpha = 0.92f),
            radius = outerR,
            center = anchor,
            style = Stroke(width = 2.5.dp.toPx())
        )

        // Subtle inner ring & crosshair guides
        drawCircle(
            color = TerraForgeColors.LeatherBorder.copy(alpha = 0.34f),
            radius = innerGuideR,
            center = anchor,
            style = Stroke(width = 1.2.dp.toPx())
        )
        drawLine(
            color = TerraForgeColors.LeatherBorder.copy(alpha = 0.28f),
            start = Offset(anchor.x - outerR * 0.72f, anchor.y),
            end = Offset(anchor.x + outerR * 0.72f, anchor.y),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = TerraForgeColors.LeatherBorder.copy(alpha = 0.28f),
            start = Offset(anchor.x, anchor.y - outerR * 0.72f),
            end = Offset(anchor.x, anchor.y + outerR * 0.72f),
            strokeWidth = 1.dp.toPx()
        )

        // Rim directional aim pip when pulled beyond deadzone
        if (pullMag > 0.14f) {
            val pipX = anchor.x + cos(aimAngleRad) * (outerR + 2.dp.toPx())
            val pipY = anchor.y + sin(aimAngleRad) * (outerR + 2.dp.toPx())
            drawCircle(
                color = Color(0xFF14181F),
                radius = 5.5.dp.toPx(),
                center = Offset(pipX, pipY)
            )
            drawCircle(
                color = TerraForgeColors.WaxRuby,
                radius = 4.dp.toPx(),
                center = Offset(pipX, pipY)
            )
        }

        // Crimson thumb knob with crisp outline & cream highlight
        val knobCenter = anchor + knobOffset
        drawCircle(
            color = Color(0xFF14181F),
            radius = knobR + 1.5.dp.toPx(),
            center = knobCenter
        )
        drawCircle(
            color = TerraForgeColors.WaxRuby,
            radius = knobR,
            center = knobCenter
        )
        drawCircle(
            color = TerraForgeColors.CreamCard.copy(alpha = 0.45f),
            radius = knobR * 0.44f,
            center = Offset(knobCenter.x - knobR * 0.18f, knobCenter.y - knobR * 0.18f)
        )
    }
}

private fun formatWorldClock(worldTime: Float): String {
    val hoursFloat = ((worldTime * 24f + 6f) % 24f + 24f) % 24f
    val hh = floor(hoursFloat).toInt().coerceIn(0, 23)
    val mm = floor((hoursFloat - hh) * 60f).toInt().coerceIn(0, 59)
    return "%02d:%02d".format(hh, mm)
}

private fun formatSlotBadge(slot: InventorySlot, item: ItemDefinition?): String? {
    val payload = slot.fluidPayload
    if (payload != null && payload.amountPixels > 0 && payload.fluidType != FluidType.NONE) {
        val prefix = payload.fluidType.shortTag
        val pct = (payload.amountPixels * 100f / PIXELS_PER_FULL_BLOCK).roundToInt().coerceIn(1, 100)
        return "$prefix$pct%"
    }
    if (slot.count <= 1) return null
    val isPixelMaterial = item?.category == ItemCategory.PIXEL_STACK ||
        item?.category == ItemCategory.WALL ||
        item?.category == ItemCategory.MATERIAL
    return when {
        slot.count >= 1000 -> "${"%.1f".format(slot.count / 1000f)}k"
        isPixelMaterial -> "${slot.count}p"
        else -> slot.count.toString()
    }
}

@Composable
private fun GameplayHudOverlay(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel,
    isChiselEquipped: Boolean
) {
    val player = uiState.player
    val hpPercent = (player.hp.toFloat() / player.maxHp.toFloat()).coerceIn(0f, 1f)
    val biomeDef = GameRegistry.BIOME_REGISTRY[uiState.currentBiome]
    val weatherDef = GameRegistry.WEATHER_REGISTRY[uiState.activeWeather]
    val hudScale = (uiState.uiScalePercent / 100f).coerceIn(0.70f, 1.30f)

    val activeSlot = uiState.inventory.getOrNull(uiState.selectedHotbarIdx)
    val activeItem = activeSlot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
    val gearStats = remember(player.equippedArmor) {
        WorldEngine.getPlayerGearStats(player)
    }

    val world = viewModel.worldBuffers
    val pTx = ((player.x + player.width * 0.5f) / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
    val pFootTy = ((player.y + player.height) / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
    val surfaceTy = world.surfaceHeights[pTx]
    val depthDelta = pFootTy - surfaceTy
    val depthLabel = when {
        abs(depthDelta) <= 3 -> "Surf"
        depthDelta > 3 -> "${depthDelta}m Deep"
        else -> "+${-depthDelta}m Sky"
    }
    val clockLabel = formatWorldClock(uiState.worldTime)

    val showActionToggle = activeItem != null && (
        activeItem.category == ItemCategory.PIXEL_STACK ||
            activeItem.category == ItemCategory.WALL ||
            activeItem.category == ItemCategory.STATION ||
            activeItem.category == ItemCategory.FURNITURE ||
            activeItem.category == ItemCategory.TREE_SEED ||
            activeItem.category == ItemCategory.CONSUMABLE ||
            ToolFramework.isBucketItem(activeItem)
        )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // 1. Top-Left: Health Bar, Defense, Clock, Depth & Biome/Weather/Shelter Pill
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .graphicsLayer(
                    scaleX = hudScale,
                    scaleY = hudScale,
                    transformOrigin = TransformOrigin(0f, 0f)
                )
                .testTag("hud_health_bar"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(TerraForgeColors.ParchmentBg.copy(alpha = 0.94f))
                    .border(2.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "HP",
                    style = MaterialTheme.typography.labelSmall,
                    color = TerraForgeColors.WaxRuby,
                    fontWeight = FontWeight.Black
                )
                Box(
                    modifier = Modifier
                        .width(104.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF2B1B12))
                        .border(1.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(4.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(hpPercent)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(TerraForgeColors.WaxRuby, Color(0xFFE11D48))
                                )
                            )
                    )
                }
                Text(
                    text = "${player.hp}/${player.maxHp}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TerraForgeColors.InkTitle
                )
                if (gearStats.totalDefense > 0) {
                    Text(
                        text = "DEF ${gearStats.totalDefense}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TerraForgeColors.LeatherBorder
                    )
                }
            }

            // Biome, Weather, Clock, Depth & Shelter sub-badge
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(TerraForgeColors.DarkSurface.copy(alpha = 0.84f))
                    .border(1.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = biomeDef?.name ?: "Grasslands",
                    style = MaterialTheme.typography.labelSmall,
                    color = TerraForgeColors.CreamCard,
                    fontSize = 10.sp
                )
                Text("•", color = TerraForgeColors.ParchmentSlot, fontSize = 10.sp)
                Text(
                    text = weatherDef?.name ?: "Clear Skies",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(weatherDef?.particleColorHex ?: 0xFFFACC15),
                    fontSize = 10.sp
                )
                Text("•", color = TerraForgeColors.ParchmentSlot, fontSize = 10.sp)
                Text(
                    text = "$clockLabel · $depthLabel",
                    fontFamily = JetBrainsMonoFamily,
                    color = TerraForgeColors.ParchmentBg,
                    fontSize = 10.sp
                )
                if (uiState.isPlayerSheltered) {
                    Text(
                        text = "SHELTERED",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF4ADE80),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF064E3B))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }

        // 2. Top-Center: Event Banner Alert
        val alert = uiState.bannerAlert
        if (alert != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
                    .widthIn(max = 360.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TerraForgeColors.ParchmentBg.copy(alpha = 0.96f))
                    .border(2.dp, Color(alert.colorHex), RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TerraForgeColors.InkTitle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = alert.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TerraForgeColors.InkMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 3. Top-Right: Minimap & Camera Zoom Controls
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .graphicsLayer(
                    scaleX = hudScale,
                    scaleY = hudScale,
                    transformOrigin = TransformOrigin(1f, 0f)
                ),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 112.dp, height = 62.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF140C08))
                    .border(2.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
                    .clickable { viewModel.setFullMapOpen(true) }
                    .testTag("open_full_map_button")
            ) {
                MinimapCanvas(uiState = uiState, viewModel = viewModel)
                Text(
                    text = "MAP",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = TerraForgeColors.CreamCard,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .background(Color(0x991A0F0A))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(TerraForgeColors.ParchmentBg.copy(alpha = 0.94f))
                    .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(TerraForgeColors.ParchmentSlot)
                        .clickable { viewModel.adjustCameraZoom(-0.25f) }
                        .testTag("zoom_out_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("-", fontWeight = FontWeight.Black, color = TerraForgeColors.InkTitle)
                }
                Text(
                    text = "${(uiState.cameraZoom * 100).roundToInt()}%",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = TerraForgeColors.InkTitle
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(TerraForgeColors.ParchmentSlot)
                        .clickable { viewModel.adjustCameraZoom(0.25f) }
                        .testTag("zoom_in_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", fontWeight = FontWeight.Black, color = TerraForgeColors.InkTitle)
                }
            }
        }

        // 4. Right Edge: Chisel 2x2 Precision Modal Button (when Chisel is equipped)
        if (isChiselEquipped) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (uiState.isChiselModalOpen) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentBg
                    )
                    .border(2.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                    .clickable { viewModel.toggleChiselModal() }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("toggle_chisel_modal_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (uiState.isChiselModalOpen) "Close 2×2" else "Chisel 2×2",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (uiState.isChiselModalOpen) TerraForgeColors.CreamCard else TerraForgeColors.InkTitle,
                    fontWeight = FontWeight.Black
                )
            }
        }

        // 5. Bottom-Left: Enlarged 128dp Virtual Analog Movement Thumbstick
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 10.dp, bottom = 8.dp)
                .graphicsLayer(
                    scaleX = hudScale,
                    scaleY = hudScale,
                    transformOrigin = TransformOrigin(0f, 1f)
                )
        ) {
            VirtualThumbstickComposable(
                label = "MOVE / JUMP",
                accentColor = TerraForgeColors.LeatherBorder,
                sizeDp = 128.dp,
                deadzone = 0.06f,
                onVectorChanged = { active, nx, ny ->
                    if (active) {
                        viewModel.updateMovementThumbstick(nx, ny)
                    } else {
                        viewModel.updateMovementThumbstick(0f, 0f)
                    }
                },
                modifier = Modifier.testTag("movement_thumbstick")
            )
        }

        // 6. Bottom-Right: Action Mode Toggle Pill + Leading BAG Button + 8-Slot Hotbar
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 10.dp, bottom = 8.dp)
                .graphicsLayer(
                    scaleX = hudScale,
                    scaleY = hudScale,
                    transformOrigin = TransformOrigin(1f, 1f)
                ),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showActionToggle && activeItem != null) {
                val isBucket = ToolFramework.isBucketItem(activeItem)
                val pillLabel = when {
                    uiState.forceStrikeWithNonTool -> "Action: Min Strike (Carve/Hit)"
                    isBucket -> "Action: Scoop / Pour"
                    activeItem.category == ItemCategory.CONSUMABLE -> "Action: Eat / Use"
                    else -> "Action: Build / Plant"
                }
                val pillBg = when {
                    uiState.forceStrikeWithNonTool -> TerraForgeColors.WaxRuby
                    isBucket -> Color(0xFF0369A1)
                    activeItem.category == ItemCategory.CONSUMABLE -> TerraForgeColors.EmeraldSuccess
                    else -> TerraForgeColors.LeatherBorder
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(pillBg)
                        .border(1.5.dp, TerraForgeColors.ParchmentBg, RoundedCornerShape(8.dp))
                        .clickable { viewModel.toggleForceStrike() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("action_mode_toggle_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$pillLabel · Tap to Swap",
                        style = MaterialTheme.typography.labelSmall,
                        color = TerraForgeColors.CreamCard,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp
                    )
                }
            }

            // Leading-left Crimson BAG Button + 8-Slot Hotbar (web GameplayHud parity)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(TerraForgeColors.ParchmentBg.copy(alpha = 0.96f))
                    .border(2.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 46.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(TerraForgeColors.WaxRuby)
                        .border(1.5.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(7.dp))
                        .clickable {
                            val nextTab = if (uiState.activeDrawerTab != null) null else DrawerTab.INVENTORY
                            viewModel.openDrawerTab(nextTab)
                        }
                        .testTag("open_inventory_drawer_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "BAG",
                        style = MaterialTheme.typography.labelSmall,
                        color = TerraForgeColors.CreamCard,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp
                    )
                }

                for (idx in 0 until 8) {
                    val slot = uiState.inventory.getOrNull(idx)
                    val slotItem = slot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
                    val isSelected = uiState.selectedHotbarIdx == idx
                    val badge = slot?.let { formatSlotBadge(it, slotItem) }
                    val modTint = slot?.modifierId
                        ?.takeIf { it != "standard" }
                        ?.let { GameRegistry.MODIFIER_PREFIXES[it]?.colorHex }
                        ?.let { Color(it) }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                if (isSelected) TerraForgeColors.CreamCard else TerraForgeColors.ParchmentSlot
                            )
                            .border(
                                width = if (isSelected) 2.2.dp else 1.dp,
                                color = when {
                                    isSelected -> TerraForgeColors.WaxRuby
                                    modTint != null -> modTint
                                    else -> TerraForgeColors.LeatherBorder
                                },
                                shape = RoundedCornerShape(7.dp)
                            )
                            .clickable { viewModel.selectHotbarSlot(idx) }
                            .testTag("hotbar_slot_$idx"),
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
                                        .background(TerraForgeColors.CreamCard.copy(alpha = 0.78f), RoundedCornerShape(3.dp))
                                        .padding(horizontal = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${idx + 1}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 7.sp,
                            color = TerraForgeColors.InkMuted,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 2.dp, top = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimapCanvas(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel
) {
    val world = viewModel.worldBuffers

    Canvas(modifier = Modifier.fillMaxSize()) {
        val rev = uiState.worldRevision
        if (rev < 0) return@Canvas

        val player = viewModel.livePlayer
        val pTx = ((player.x + player.width * 0.5f) / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
        val pTy = ((player.y + player.height * 0.5f) / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
        val spanX = 38
        val spanY = 21
        val cellW = size.width / (spanX * 2f)
        val cellH = size.height / (spanY * 2f)

        for (dy in -spanY until spanY) {
            val ty = pTy + dy
            if (ty !in 0 until world.height) continue
            for (dx in -spanX until spanX) {
                val tx = pTx + dx
                if (tx !in 0 until world.width) continue
                val idx = ty * world.width + tx
                if (world.explored[idx] == 0) continue

                val bId = BlockId.fromInt(world.blocks[idx])
                val fVol = world.fluids[idx]
                val rowBase = idx * PIXELS_PER_BLOCK_SIDE
                val hasSandOverlay = world.sandOverlayRows[rowBase] != 0 ||
                    world.sandOverlayRows[rowBase + 3] != 0 ||
                    world.sandOverlayRows[rowBase + 7] != 0
                val surfY = world.surfaceHeights[tx]
                val color = when {
                    bId == BlockId.BEDROCK -> Color(0xFF000000)
                    bId != BlockId.AIR -> Color(GameRegistry.BLOCK_REGISTRY[bId]?.primaryColorHex ?: 0xFF64748B)
                    hasSandOverlay -> Color(0xFFE8C684)
                    fVol > 0.1f -> Color(FluidType.fromInt(world.fluidTypes[idx]).bodyColorHex)
                    world.walls[idx] != WallId.NONE.id -> Color(0xFF2B1D14)
                    ty <= surfY -> Color(0xFF284B6E)
                    else -> Color(0xFF15100D)
                }
                drawRect(
                    color = color,
                    topLeft = Offset((dx + spanX) * cellW, (dy + spanY) * cellH),
                    size = Size(cellW + 0.5f, cellH + 0.5f)
                )
            }
        }

        // Spawn beacon (emerald green)
        val spawnDx = (world.spawnX / TILE_SIZE).toInt() - pTx
        val spawnDy = (world.spawnY / TILE_SIZE).toInt() - pTy
        if (spawnDx in -spanX until spanX && spawnDy in -spanY until spanY) {
            drawCircle(
                color = Color(0xFF22C55E),
                radius = 3.2f,
                center = Offset((spawnDx + spanX) * cellW, (spawnDy + spanY) * cellH)
            )
        }

        // Active enemy markers (orange)
        for (enemy in viewModel.enemies) {
            val eTx = ((enemy.x + enemy.width * 0.5f) / TILE_SIZE).toInt()
            val eTy = ((enemy.y + enemy.height * 0.5f) / TILE_SIZE).toInt()
            val edx = eTx - pTx
            val edy = eTy - pTy
            if (edx in -spanX until spanX && edy in -spanY until spanY) {
                drawCircle(
                    color = Color(0xFFF97316),
                    radius = 2.4f,
                    center = Offset((edx + spanX) * cellW, (edy + spanY) * cellH)
                )
            }
        }

        // Player crimson beacon dot
        drawCircle(
            color = Color(0xFF14181F),
            radius = 4.6f,
            center = Offset(size.width * 0.5f, size.height * 0.5f)
        )
        drawCircle(
            color = Color(0xFFEF4444),
            radius = 3.4f,
            center = Offset(size.width * 0.5f, size.height * 0.5f)
        )
    }
}

@Composable
private fun VirtualThumbstickComposable(
    label: String,
    accentColor: Color,
    onVectorChanged: (active: Boolean, nx: Float, ny: Float) -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 128.dp,
    deadzone: Float = 0.06f
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(TerraForgeColors.ParchmentBg.copy(alpha = if (isDragging) 0.88f else 0.66f))
            .border(2.5.dp, accentColor, CircleShape)
            .pointerInput(deadzone) {
                val maxRadius = size.width * 0.37f
                val center = Offset(size.width * 0.5f, size.height * 0.5f)

                fun dispatchPosition(pos: Offset) {
                    val raw = pos - center
                    val dist = raw.getDistance()
                    val clamped = if (dist > maxRadius && dist > 0f) raw * (maxRadius / dist) else raw
                    knobOffset = clamped
                    val normMag = if (maxRadius > 0f) (dist / maxRadius).coerceIn(0f, 1f) else 0f
                    if (normMag <= deadzone || dist <= 0.001f) {
                        onVectorChanged(true, 0f, 0f)
                    } else {
                        val rescaledMag = ((normMag - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
                        val dirX = raw.x / dist
                        val dirY = raw.y / dist
                        onVectorChanged(true, (dirX * rescaledMag).coerceIn(-1f, 1f), (dirY * rescaledMag).coerceIn(-1f, 1f))
                    }
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    isDragging = true
                    dispatchPosition(down.position)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            change?.consume()
                            break
                        }
                        change.consume()
                        dispatchPosition(change.position)
                    }

                    isDragging = false
                    knobOffset = Offset.Zero
                    onVectorChanged(false, 0f, 0f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width * 0.5f, size.height * 0.5f)
            drawCircle(
                color = accentColor.copy(alpha = 0.14f),
                radius = size.minDimension * 0.37f,
                center = c
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.32f),
                radius = size.minDimension * 0.37f,
                center = c,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(
                color = accentColor,
                radius = size.minDimension * 0.21f,
                center = c + knobOffset
            )
            drawCircle(
                color = Color(0xFFFFFDF7).copy(alpha = 0.35f),
                radius = size.minDimension * 0.09f,
                center = c + knobOffset
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TerraForgeColors.InkTitle,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp)
        )
    }
}
