package com.terraforge.excavation.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.engine.AssetSpriteManager
import com.terraforge.excavation.engine.AssetSpriteManager.drawCharacterFrame
import com.terraforge.excavation.engine.ItemIconComposable
import com.terraforge.excavation.engine.WorldEngine
import com.terraforge.excavation.engine.ChunkRenderer.drawBibleEnemy
import com.terraforge.excavation.engine.ChunkRenderer.drawEntityContactShadow
import com.terraforge.excavation.engine.ChunkRenderer.drawVisibleChunks
import com.terraforge.excavation.model.*
import com.terraforge.excavation.ui.theme.JetBrainsMonoFamily
import com.terraforge.excavation.ui.theme.TerraForgeColors
import com.terraforge.excavation.viewmodel.GameViewModel
import com.terraforge.excavation.viewmodel.TerraForgeUiState
import kotlin.math.*

@Composable
fun GameplayScreen(
    uiState: TerraForgeUiState,
    viewModel: GameViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val world = viewModel.worldBuffers
    val zoom = uiState.cameraZoom
    // Decoupled 60 FPS canvas clock (read only inside the Canvas DrawScope)
    val frameTickState = viewModel.frameTick.collectAsStateWithLifecycle()

    // Tinted 18-slot indexed LUT character sprite sheet
    val characterSheet = remember(uiState.characterCustomization, uiState.player.equippedArmor) {
        AssetSpriteManager.getTintedCharacterSheet(
            context = context,
            customization = uiState.characterCustomization,
            equippedArmor = uiState.player.equippedArmor
        )
    }

    // Parallax backgrounds by biome & time of day
    val isDaytime = WorldEngine.computeSunBrightness(uiState.worldTime) >= 0.52f
    val parallaxPrefix = when (uiState.currentBiome) {
        BiomeId.SCORCHED_DUNES -> if (isDaytime) "desert_day" else "desert_twilight"
        BiomeId.FROSTPEAK_TUNDRA -> if (isDaytime) "snow_day" else "snow_twilight"
        else -> if (isDaytime) "forest_day" else "forest_twilight"
    }
    val skyBmp = remember(parallaxPrefix) {
        val path = when (parallaxPrefix) {
            "desert_day" -> "aistudio/01_desert_day_sky_640x360_cc50496c.png"
            "desert_twilight" -> "aistudio/01_desert_twilight_sky_640x360_d657a067.png"
            "snow_day" -> "aistudio/01_snow_day_sky_640x360_854e2147.png"
            "snow_twilight" -> "aistudio/01_snow_twilight_sky_640x360_cb2ce7f6.png"
            "forest_twilight" -> "aistudio/01_forest_twilight_sky_640x360_4012a2bf.png"
            else -> "aistudio/01_forest_day_sky_640x360_5b1fbdee.png"
        }
        AssetSpriteManager.loadImageBitmap(context, path)
    }
    val farBmp = remember(parallaxPrefix) {
        val path = when (parallaxPrefix) {
            "desert_day" -> "aistudio/02_desert_day_far_640x360_d4cc890c.png"
            "desert_twilight" -> "aistudio/02_desert_twilight_far_640x360_340774da.png"
            "snow_day" -> "aistudio/02_snow_day_far_640x360_527a3282.png"
            "snow_twilight" -> "aistudio/02_snow_twilight_far_640x360_dce22104.png"
            "forest_twilight" -> "aistudio/02_forest_twilight_far_640x360_c53f74f9.png"
            else -> "aistudio/02_forest_day_far_640x360_c75957cc.png"
        }
        AssetSpriteManager.loadImageBitmap(context, path)
    }
    val midBmp = remember(parallaxPrefix) {
        val path = when (parallaxPrefix) {
            "desert_day" -> "aistudio/03_desert_day_mid_640x360_9d4272c0.png"
            "desert_twilight" -> "aistudio/03_desert_twilight_mid_640x360_f8edfd49.png"
            "snow_day" -> "aistudio/03_snow_day_mid_640x360_71925acc.png"
            "snow_twilight" -> "aistudio/03_snow_twilight_mid_640x360_739cf5b4.png"
            "forest_twilight" -> "aistudio/03_forest_twilight_mid_640x360_f4f57db3.png"
            else -> "aistudio/03_forest_day_mid_640x360_0f7be0c1.png"
        }
        AssetSpriteManager.loadImageBitmap(context, path)
    }

    val activeSlot = uiState.inventory.getOrNull(uiState.selectedHotbarIdx)
    val activeItem = activeSlot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
    val heldSprite = remember(activeItem?.id) {
        activeItem?.spriteAssetPath?.let { AssetSpriteManager.loadImageBitmap(context, it) }
    }
    val isChiselEquipped = activeItem?.utilityKind == UtilityToolKind.CHISEL

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0604))
    ) {
        // 1. Primary 2D World Sandbox Canvas (60 FPS Chunk-Cached Rendering)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("world_sandbox_canvas")
                .pointerInput(uiState.cameraZoom) {
                    detectTapGestures { tapOffset ->
                        val liveP = viewModel.livePlayer
                        val pCenterX = liveP.x + liveP.width * 0.5f
                        val pCenterY = liveP.y + liveP.height * 0.5f
                        val scale = uiState.cameraZoom * 2.2f
                        val viewWorldW = size.width / scale
                        val viewWorldH = size.height / scale
                        val camX = (pCenterX - viewWorldW * 0.5f).coerceIn(0f, (world.width * TILE_SIZE - viewWorldW).coerceAtLeast(0f))
                        val camY = (pCenterY - viewWorldH * 0.5f).coerceIn(0f, (world.height * TILE_SIZE - viewWorldH).coerceAtLeast(0f))
                        val worldX = camX + tapOffset.x / scale
                        val worldY = camY + tapOffset.y / scale
                        val tx = floor(worldX / TILE_SIZE).toInt()
                        val ty = floor(worldY / TILE_SIZE).toInt()

                        if (!viewModel.interactWithWorldTile(tx, ty)) {
                            val angle = atan2(worldY - pCenterY, worldX - pCenterX)
                            viewModel.updateAttackInput(true, angle, worldX, worldY)
                        }
                    }
                }
                .pointerInput(uiState.cameraZoom) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val liveP = viewModel.livePlayer
                            val pCenterX = liveP.x + liveP.width * 0.5f
                            val pCenterY = liveP.y + liveP.height * 0.5f
                            val scale = uiState.cameraZoom * 2.2f
                            val viewWorldW = size.width / scale
                            val viewWorldH = size.height / scale
                            val camX = (pCenterX - viewWorldW * 0.5f).coerceIn(0f, (world.width * TILE_SIZE - viewWorldW).coerceAtLeast(0f))
                            val camY = (pCenterY - viewWorldH * 0.5f).coerceIn(0f, (world.height * TILE_SIZE - viewWorldH).coerceAtLeast(0f))
                            val worldX = camX + startOffset.x / scale
                            val worldY = camY + startOffset.y / scale
                            val angle = atan2(worldY - pCenterY, worldX - pCenterX)
                            viewModel.updateAttackInput(true, angle, worldX, worldY)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val liveP = viewModel.livePlayer
                            val pCenterX = liveP.x + liveP.width * 0.5f
                            val pCenterY = liveP.y + liveP.height * 0.5f
                            val scale = uiState.cameraZoom * 2.2f
                            val viewWorldW = size.width / scale
                            val viewWorldH = size.height / scale
                            val camX = (pCenterX - viewWorldW * 0.5f).coerceIn(0f, (world.width * TILE_SIZE - viewWorldW).coerceAtLeast(0f))
                            val camY = (pCenterY - viewWorldH * 0.5f).coerceIn(0f, (world.height * TILE_SIZE - viewWorldH).coerceAtLeast(0f))
                            val worldX = camX + change.position.x / scale
                            val worldY = camY + change.position.y / scale
                            val angle = atan2(worldY - pCenterY, worldX - pCenterX)
                            viewModel.updateAttackInput(true, angle, worldX, worldY)
                        },
                        onDragEnd = {
                            viewModel.updateAttackInput(false, 0f, 0f, 0f)
                        },
                        onDragCancel = {
                            viewModel.updateAttackInput(false, 0f, 0f, 0f)
                        }
                    )
                }
        ) {
            // Read frameTick inside the draw phase so ONLY the Canvas redraws at 60 FPS
            val tick = frameTickState.value
            if (tick < 0L) return@Canvas

            val livePlayer = viewModel.livePlayer
            val screenW = size.width
            val screenH = size.height
            val scale = zoom * 2.2f
            val pCenterX = livePlayer.x + livePlayer.width * 0.5f
            val pCenterY = livePlayer.y + livePlayer.height * 0.5f

            val viewWorldW = screenW / scale
            val viewWorldH = screenH / scale
            val camX = (pCenterX - viewWorldW * 0.5f).coerceIn(0f, (world.width * TILE_SIZE - viewWorldW).coerceAtLeast(0f))
            val camY = (pCenterY - viewWorldH * 0.5f).coerceIn(0f, (world.height * TILE_SIZE - viewWorldH).coerceAtLeast(0f))

            // A. Draw Parallax Sky & Horizon Layers
            val biomeDef = GameRegistry.BIOME_REGISTRY[uiState.currentBiome]
                ?: GameRegistry.BIOME_REGISTRY[BiomeId.GRASSLANDS]!!
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(biomeDef.skyTopColorHex),
                        Color(biomeDef.skyBottomColorHex)
                    )
                ),
                size = size
            )

            if (skyBmp != null) {
                drawImage(
                    image = skyBmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(skyBmp.width, skyBmp.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(screenW.roundToInt(), screenH.roundToInt()),
                    alpha = 0.85f,
                    filterQuality = FilterQuality.None
                )
            }
            if (farBmp != null) {
                val shiftFar = ((camX * 0.15f) % screenW).roundToInt()
                drawImage(
                    image = farBmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(farBmp.width, farBmp.height),
                    dstOffset = IntOffset(-shiftFar, 0),
                    dstSize = IntSize(screenW.roundToInt(), screenH.roundToInt()),
                    alpha = 0.88f,
                    filterQuality = FilterQuality.None
                )
                drawImage(
                    image = farBmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(farBmp.width, farBmp.height),
                    dstOffset = IntOffset(screenW.roundToInt() - shiftFar, 0),
                    dstSize = IntSize(screenW.roundToInt(), screenH.roundToInt()),
                    alpha = 0.88f,
                    filterQuality = FilterQuality.None
                )
            }
            if (midBmp != null) {
                val shiftMid = ((camX * 0.32f) % screenW).roundToInt()
                drawImage(
                    image = midBmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(midBmp.width, midBmp.height),
                    dstOffset = IntOffset(-shiftMid, 0),
                    dstSize = IntSize(screenW.roundToInt(), screenH.roundToInt()),
                    alpha = 0.92f,
                    filterQuality = FilterQuality.None
                )
                drawImage(
                    image = midBmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(midBmp.width, midBmp.height),
                    dstOffset = IntOffset(screenW.roundToInt() - shiftMid, 0),
                    dstSize = IntSize(screenW.roundToInt(), screenH.roundToInt()),
                    alpha = 0.92f,
                    filterQuality = FilterQuality.None
                )
            }

            // Visible tile bounds
            val minTx = floor(camX / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
            val maxTx = ceil((camX + viewWorldW) / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
            val minTy = floor(camY / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
            val maxTy = ceil((camY + viewWorldH) / TILE_SIZE).toInt().coerceIn(0, world.height - 1)

            val tileScreenPx = TILE_SIZE * scale
            val subPixelScreenPx = tileScreenPx / PIXELS_PER_BLOCK_SIDE

            // B. Render Cached 16x16-Tile Chunks (Walls, Blocks, Sub-Pixels, Sand Overlays, Flora, Props)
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

            // B2. Render Felled Falling Trees rotating/dropping before bursting into wood & foliage pixels
            for (tree in viewModel.fallingTrees) {
                val pivotScreenX = (tree.pivotWorldX - camX) * scale
                val pivotScreenY = (tree.pivotWorldY - camY) * scale
                val deg = tree.angleRad * (180f / PI.toFloat())
                rotate(degrees = deg, pivot = Offset(pivotScreenX, pivotScreenY)) {
                    for (tile in tree.tiles) {
                        if (tile.intactPixels <= 0) continue
                        val isWood = tile.blockId == BlockId.WOOD
                        val outlineColor = Color(0xFF14181F)
                        val primaryColor = if (isWood) {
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
                        val secondaryColor = if (isWood) {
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

                        val tileLeft = pivotScreenX + (tile.relTx - 0.5f) * tileScreenPx
                        val tileTop = pivotScreenY + (tile.relTy - 1f) * tileScreenPx
                        val pxEdge = (scale * 1f).coerceAtLeast(1f)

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

            // C. Render Dynamic 8x8 Sub-Pixel Cellular Fluids (4-stop depth, crisp rim & animated crest foam)
            val animTimeSec = (System.currentTimeMillis() % 60000L) / 1000f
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
                            val deepBodyColor = Color(fType.bodyColorHex).copy(alpha = if (fType == FluidType.MAGMA) 0.96f else 0.78f)
                            val midSurfaceColor = when (fType) {
                                FluidType.WATER -> Color(0xFF0EA5E9).copy(alpha = 0.72f)
                                FluidType.ACID -> Color(0xFF10B981).copy(alpha = 0.78f)
                                FluidType.MAGMA -> Color(0xFFF97316).copy(alpha = 0.96f)
                                else -> deepBodyColor
                            }
                            val crestColor = Color(fType.crestColorHex).copy(alpha = 0.96f)
                            val rimOutlineColor = Color(0xFF14181F).copy(alpha = if (fType == FluidType.MAGMA) 0.85f else 0.48f)
                            val specGlintColor = Color(0xFFFFFDF7).copy(alpha = 0.92f)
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
                                            // Crisp character-matched top rim + bright pixel crest + animated foam glint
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

            // C2. Dynamic Sub-Pixel Volumetric Light Shafts & Occluded Colored Emissive Ray Cones
            val volumetricPath = Path()

            // 1. Sunlight / Moonlight Volumetric God-Ray Shafts Streaming Through Carved 2x2 Breaches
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

                // Illuminated volumetric dust motes drifting inside the carved light shaft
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

            // 2. Sub-Pixel-Occluded Colored Volumetric Ray Fans (Torches, Crystals, Magma, Forges, Lantern)
            val rayCount = 24
            val angleStep = (2f * PI.toFloat()) / rayCount
            for (emitter in world.activeVolumetricEmitters) {
                val emScreenX = (emitter.worldX - camX) * scale
                val emScreenY = (emitter.worldY - camY) * scale
                val maxRadScreen = emitter.radiusPx * scale
                if (emScreenX + maxRadScreen < -20f || emScreenX - maxRadScreen > screenW + 20f ||
                    emScreenY + maxRadScreen < -20f || emScreenY - maxRadScreen > screenH + 20f
                ) {
                    continue
                }

                volumetricPath.reset()
                for (rIdx in 0 until rayCount) {
                    val theta = rIdx * angleStep
                    val hitDistWorld = WorldEngine.traceVolumetricRayDistancePx(
                        world = world,
                        startWorldX = emitter.worldX,
                        startWorldY = emitter.worldY,
                        angleRad = theta,
                        maxDistPx = emitter.radiusPx
                    )
                    val vx = (emitter.worldX + cos(theta) * hitDistWorld - camX) * scale
                    val vy = (emitter.worldY + sin(theta) * hitDistWorld - camY) * scale
                    if (rIdx == 0) {
                        volumetricPath.moveTo(vx, vy)
                    } else {
                        volumetricPath.lineTo(vx, vy)
                    }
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

            // D. Render Dropped Harvested Pixels (Section 2.3: 3x3 world px with 1x1 highlight corner)
            for (drop in viewModel.droppedPixels) {
                val dx = (drop.x - camX) * scale
                val dy = (drop.y - camY) * scale
                val pSize = (3f * scale).coerceAtLeast(3.5f)
                val cornerSize = (1f * scale).coerceAtLeast(1.2f)
                drawRect(
                    color = Color(drop.colorHex),
                    topLeft = Offset(dx - pSize * 0.5f, dy - pSize * 0.5f),
                    size = Size(pSize, pSize)
                )
                drawRect(
                    color = Color(drop.accentColorHex),
                    topLeft = Offset(dx - pSize * 0.5f, dy - pSize * 0.5f),
                    size = Size(cornerSize, cornerSize)
                )
            }

            // E. Render Bible Enemies with Grounded Contact Shadows & 4-Stop Shaded Sprites (Section 8)
            for (enemy in viewModel.enemies) {
                val eFootX = enemy.x + enemy.width * 0.5f
                val eFootY = enemy.y + enemy.height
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
                    scale = scale
                )
            }

            // F. Render Combat Impact Particles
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

            // G. Render 360° Swing-Arc Traces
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

            // H. Render Player Grounded Contact Shadow, Character Sprite & Held Tool/Weapon
            drawEntityContactShadow(
                world = world,
                entityCenterX = livePlayer.x + livePlayer.width * 0.5f,
                entityBottomY = livePlayer.y + livePlayer.height,
                entityWidth = livePlayer.width,
                camX = camX,
                camY = camY,
                scale = scale
            )

            val footCenterX = (livePlayer.x + livePlayer.width * 0.5f - camX) * scale
            val footBottomY = (livePlayer.y + livePlayer.height - camY) * scale
            val charDrawW = 24f * scale
            val charDrawH = 48f * scale

            // Section 2.1: All 7 Character Animation Rows (IDLE, WALK, SLASH, JUMP, CROUCH, DASH, HIT_DEFEAT)
            val animState = when {
                livePlayer.hitAnimTimerMs > 0L -> CharacterAnimationState.HIT_DEFEAT
                livePlayer.swingProgress > 0.08f -> CharacterAnimationState.SLASH
                !livePlayer.onGround -> CharacterAnimationState.JUMP
                livePlayer.isCrouching -> CharacterAnimationState.CROUCH
                abs(livePlayer.vx) > 2.62f -> CharacterAnimationState.DASH
                abs(livePlayer.vx) > 0.22f -> CharacterAnimationState.WALK
                else -> CharacterAnimationState.IDLE
            }
            val animFrame = when (animState) {
                CharacterAnimationState.SLASH -> {
                    ((1f - livePlayer.swingProgress.coerceIn(0f, 1f)) * animState.frames)
                        .toInt()
                        .coerceIn(0, animState.frames - 1)
                }
                CharacterAnimationState.HIT_DEFEAT -> {
                    val progress = 1f - (livePlayer.hitAnimTimerMs.toFloat() / 420f).coerceIn(0f, 1f)
                    (progress * animState.frames).toInt().coerceIn(0, animState.frames - 1)
                }
                CharacterAnimationState.JUMP -> {
                    when {
                        livePlayer.vy < -2.2f -> 0
                        livePlayer.vy < 0f -> 1
                        livePlayer.vy < 2.5f -> 2
                        else -> 3
                    }.coerceIn(0, animState.frames - 1)
                }
                CharacterAnimationState.CROUCH -> {
                    (animState.frames - 1).coerceAtLeast(0)
                }
                else -> {
                    ((System.currentTimeMillis() / (1000L / animState.fps)) % animState.frames).toInt()
                }
            }

            if (characterSheet != null) {
                drawCharacterFrame(
                    sheet = characterSheet,
                    animState = animState,
                    frameIndex = animFrame,
                    footCenterX = footCenterX,
                    footBottomY = footBottomY,
                    drawWidthPx = charDrawW,
                    drawHeightPx = charDrawH,
                    facing = livePlayer.facing
                )
            } else {
                drawRect(
                    color = Color(0xFFD97706),
                    topLeft = Offset(footCenterX - livePlayer.width * 0.5f * scale, footBottomY - livePlayer.height * scale),
                    size = Size(livePlayer.width * scale, livePlayer.height * scale)
                )
            }

            // Held tool/weapon sprite during swing or ready stance
            if (heldSprite != null && (livePlayer.swingProgress > 0.01f || activeItem != null)) {
                val handX = footCenterX + livePlayer.facing * (4.5f * scale)
                val handY = footBottomY - (13f * scale)
                val swingOffsetDeg = if (livePlayer.swingProgress > 0.05f) {
                    (0.5f - livePlayer.swingProgress) * 95f * livePlayer.facing
                } else {
                    livePlayer.facing * 15f
                }
                val baseDeg = if (livePlayer.swingProgress > 0.05f) {
                    livePlayer.aimAngle * (180f / PI.toFloat()) + 45f
                } else {
                    if (livePlayer.facing >= 0) 25f else -115f
                }
                val toolSizePx = (15f * scale).roundToInt()

                rotate(degrees = baseDeg + swingOffsetDeg, pivot = Offset(handX, handY)) {
                    drawImage(
                        image = heldSprite,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(heldSprite.width, heldSprite.height),
                        dstOffset = IntOffset(
                            (handX - toolSizePx * 0.25f).roundToInt(),
                            (handY - toolSizePx * 0.75f).roundToInt()
                        ),
                        dstSize = IntSize(toolSizePx, toolSizePx),
                        filterQuality = FilterQuality.None
                    )
                }
            }

            // H1b. Render Cast Fishing Line, Pixel-Art Bobber & Bite Splash Rings
            val bobber = viewModel.activeBobber
            if (bobber != null) {
                val rodTipX = footCenterX + livePlayer.facing * (11.5f * scale)
                val rodTipY = footBottomY - (18.5f * scale)
                val bobberScreenX = (bobber.x - camX) * scale
                val bobberScreenY = (bobber.y - camY) * scale

                // Multi-segment sagging fishing line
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

                // Bite splash rings & droplets
                if (bobber.phase == FishingBobberPhase.BITE) {
                    val pulse = ((System.currentTimeMillis() % 320L) / 320f)
                    drawCircle(
                        color = Color(0xFF7DD3FC).copy(alpha = (1f - pulse) * 0.85f),
                        radius = (3.5f + pulse * 7.5f) * scale,
                        center = Offset(bobberScreenX, bobberScreenY + 1.5f * scale),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = (1.1f * scale).coerceAtLeast(1.5f))
                    )
                }

                // Pixel-art bobber (1px dark border #14181F, cream top #FEF3C7, crimson bottom #E11D48)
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

            // H2. Render Floating Combat, Healing & Harvest Numbers (FloatingTextEntity)
            if (viewModel.floatingTexts.isNotEmpty()) {
                val textPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (11f * (scale / 3.5f).coerceIn(0.85f, 1.35f)) * density
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
                for (ft in viewModel.floatingTexts) {
                    val fx = (ft.x - camX) * scale
                    val fy = (ft.y - camY) * scale
                    val alphaInt = ((ft.ttlMs.toFloat() / ft.maxTtlMs.toFloat()).coerceIn(0f, 1f) * 255).toInt()
                    val rgb = (ft.colorHex.toInt() and 0x00FFFFFF)
                    // 1px dark outline (#14181F)
                    textPaint.color = (alphaInt shl 24) or 0x14181F
                    drawContext.canvas.nativeCanvas.drawText(ft.text, fx + 2f, fy + 2f, textPaint)
                    drawContext.canvas.nativeCanvas.drawText(ft.text, fx - 1.5f, fy, textPaint)
                    // Lit text fill
                    textPaint.color = (alphaInt shl 24) or rgb
                    drawContext.canvas.nativeCanvas.drawText(ft.text, fx, fy, textPaint)
                }
            }

            // I. Weather Particles & Dynamic Shelter Haze Overlay (Section 5.5)
            val weatherDef = GameRegistry.WEATHER_REGISTRY[uiState.activeWeather]
            if (weatherDef != null) {
                val effectiveHazeAlpha = weatherDef.hazeAlpha * viewModel.hazeExposure.coerceIn(0f, 1f)
                if (effectiveHazeAlpha > 0.01f) {
                    drawRect(
                        color = Color(weatherDef.hazeColorHex).copy(alpha = effectiveHazeAlpha),
                        size = size
                    )
                }

                if (uiState.activeWeather != WeatherId.CLEAR && viewModel.hazeExposure > 0.15f) {
                    val pColor = Color(weatherDef.particleColorHex).copy(alpha = 0.55f * viewModel.hazeExposure)
                    val wTick = (System.currentTimeMillis() / 28L)
                    val pCount = when (uiState.activeWeather) {
                        WeatherId.MONSOON_RAIN, WeatherId.BLIZZARD -> 38
                        else -> 32
                    }
                    val dx = when (uiState.activeWeather) {
                        WeatherId.SANDSTORM -> 8.5f
                        WeatherId.ASHFALL -> 5.0f
                        else -> -4.0f
                    }
                    for (i in 0 until pCount) {
                        val px = ((i * 97 + wTick * 9) % screenW.toInt().coerceAtLeast(1)).toFloat()
                        val py = ((i * 53 + wTick * 14) % screenH.toInt().coerceAtLeast(1)).toFloat()
                        drawLine(
                            color = pColor,
                            start = Offset(px, py),
                            end = Offset(px + dx, py + 13f),
                            strokeWidth = 2f
                        )
                    }
                }
            }
        }

        // 2. Complete Gameplay HUD Overlay
        GameplayHudOverlay(
            uiState = uiState,
            viewModel = viewModel,
            isChiselEquipped = isChiselEquipped
        )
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

    val activeSlot = uiState.inventory.getOrNull(uiState.selectedHotbarIdx)
    val swingStats = remember(activeSlot, player.equippedArmor, uiState.activeWeather) {
        WorldEngine.resolveActiveSwingStats(activeSlot, player, uiState.activeWeather)
    }
    val gearStats = remember(player.equippedArmor) {
        WorldEngine.getPlayerGearStats(player)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        // 1. Top-Left: Health Bar & Biome/Defense Pill
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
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

            // Biome & Weather sub-badge
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(TerraForgeColors.DarkSurface.copy(alpha = 0.82f))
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
                Text(
                    text = "•",
                    color = TerraForgeColors.ParchmentSlot,
                    fontSize = 10.sp
                )
                Text(
                    text = weatherDef?.name ?: "Clear Skies",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(weatherDef?.particleColorHex ?: 0xFFFACC15),
                    fontSize = 10.sp
                )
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
            modifier = Modifier.align(Alignment.TopEnd),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Clickable Minimap Box
            Box(
                modifier = Modifier
                    .size(width = 104.dp, height = 58.dp)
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

            // Zoom - / + controls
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (uiState.isChiselModalOpen) TerraForgeColors.WaxRuby else TerraForgeColors.ParchmentBg
                    )
                    .border(2.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                    .clickable { viewModel.toggleChiselModal() }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("toggle_chisel_modal_button")
            ) {
                Text(
                    text = if (uiState.isChiselModalOpen) "Close 2×2" else "Chisel 2×2",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (uiState.isChiselModalOpen) TerraForgeColors.CreamCard else TerraForgeColors.InkTitle,
                    fontWeight = FontWeight.Black
                )
            }
        }

        // 5. Bottom-Left: Enlarged 128dp Virtual Analog Movement Thumbstick (low deadzone, zero touch-slop)
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 10.dp, bottom = 8.dp)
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

        // 6. Bottom-Right: Enlarged 128dp Aim/Action Thumbstick + 8-Slot Hotbar + Bag Button
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 10.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VirtualThumbstickComposable(
                label = "AIM",
                accentColor = TerraForgeColors.WaxRuby,
                sizeDp = 128.dp,
                deadzone = 0.06f,
                onVectorChanged = { active, nx, ny ->
                    if (active && hypot(nx, ny) > 0.06f) {
                        val angle = atan2(ny, nx)
                        val liveP = viewModel.livePlayer
                        val pCenterX = liveP.x + liveP.width * 0.5f
                        val pCenterY = liveP.y + liveP.height * 0.5f
                        val reachPx = swingStats.reachTiles * TILE_SIZE * 0.85f
                        val targetX = pCenterX + cos(angle) * reachPx
                        val targetY = pCenterY + sin(angle) * reachPx
                        viewModel.updateAttackInput(true, angle, targetX, targetY)
                    } else {
                        viewModel.updateAttackInput(false, 0f, 0f, 0f)
                    }
                },
                modifier = Modifier.testTag("attack_thumbstick")
            )

            // 8-Slot Hotbar + Bag Drawer Button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(TerraForgeColors.ParchmentBg.copy(alpha = 0.96f))
                    .border(2.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                for (idx in 0 until 8) {
                    val slot = uiState.inventory.getOrNull(idx)
                    val isSelected = uiState.selectedHotbarIdx == idx
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                if (isSelected) TerraForgeColors.CreamCard else TerraForgeColors.ParchmentSlot
                            )
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) TerraForgeColors.WaxRuby else TerraForgeColors.LeatherBorder,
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
                                sizeDp = 24.dp
                            )
                            if (slot.count > 1) {
                                Text(
                                    text = if (slot.count > 999) "${slot.count / 1000}k" else slot.count.toString(),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TerraForgeColors.InkTitle,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 2.dp, bottom = 1.dp)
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

                // Inventory / Crafting Drawer Button
                Box(
                    modifier = Modifier
                        .size(width = 46.dp, height = 40.dp)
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
                        fontSize = 10.sp
                    )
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
        val spanX = 36
        val spanY = 20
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
                val color = when {
                    bId != BlockId.AIR -> Color(GameRegistry.BLOCK_REGISTRY[bId]?.primaryColorHex ?: 0xFF64748B)
                    fVol > 0.1f -> Color(FluidType.fromInt(world.fluidTypes[idx]).bodyColorHex)
                    world.walls[idx] != WallId.NONE.id -> Color(0xFF2B1D14)
                    else -> Color(0xFF1E293B)
                }
                drawRect(
                    color = color,
                    topLeft = Offset((dx + spanX) * cellW, (dy + spanY) * cellH),
                    size = Size(cellW + 0.5f, cellH + 0.5f)
                )
            }
        }

        // Player beacon dot
        drawCircle(
            color = Color(0xFFEF4444),
            radius = 3.5f,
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
