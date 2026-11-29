package com.terraforge.excavation.engine

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.model.*
import kotlin.math.*

/**
 * Dirty-Tracked 16x16-Tile Chunk Bitmap Cache + Section 8.3 Enemy Pixel-Art Renderer.
 * Converts thousands of per-tile drawRect calls into ~6-12 ImageBitmap chunk blits per frame for 60 FPS.
 */
object ChunkRenderer {
    private val chunkBitmaps = arrayOfNulls<ImageBitmap>(CHUNKS_X * CHUNKS_Y)
    private val scratchPixels = IntArray(CHUNK_SIZE_PX * CHUNK_SIZE_PX)
    private var tilesetPixels: IntArray? = null
    private var tilesetW: Int = 144
    private var tilesetH: Int = 80
    private var lastRenderedSeed: Int = -1

    fun clearAllCaches() {
        chunkBitmaps.fill(null)
        lastRenderedSeed = -1
    }

    private fun ensureTilesetLoaded(context: Context) {
        if (tilesetPixels != null) return
        val bmp = AssetSpriteManager.loadBitmap(context, AssetSpriteManager.VARIED_TILESET_ASSET)
        if (bmp != null) {
            tilesetW = bmp.width
            tilesetH = bmp.height
            val arr = IntArray(tilesetW * tilesetH)
            bmp.getPixels(arr, 0, tilesetW, 0, 0, tilesetW, tilesetH)
            tilesetPixels = arr
        }
    }

    fun DrawScope.drawVisibleChunks(
        context: Context,
        world: WorldBuffers,
        camX: Float,
        camY: Float,
        scale: Float,
        minTx: Int,
        maxTx: Int,
        minTy: Int,
        maxTy: Int
    ) {
        ensureTilesetLoaded(context)
        if (world.seed != lastRenderedSeed) {
            chunkBitmaps.fill(null)
            world.markAllChunksDirty()
            lastRenderedSeed = world.seed
        }

        val minCx = (minTx / CHUNK_SIZE_TILES).coerceIn(0, CHUNKS_X - 1)
        val maxCx = (maxTx / CHUNK_SIZE_TILES).coerceIn(0, CHUNKS_X - 1)
        val minCy = (minTy / CHUNK_SIZE_TILES).coerceIn(0, CHUNKS_Y - 1)
        val maxCy = (maxTy / CHUNK_SIZE_TILES).coerceIn(0, CHUNKS_Y - 1)

        var rebuiltThisFrame = 0
        val maxRebuildsPerFrame = 6

        for (cy in minCy..maxCy) {
            for (cx in minCx..maxCx) {
                val cIdx = cy * CHUNKS_X + cx
                var img = chunkBitmaps[cIdx]
                if (img == null || (world.dirtyChunks[cIdx] && rebuiltThisFrame < maxRebuildsPerFrame)) {
                    img = buildChunkImageBitmap(context, world, cx, cy)
                    chunkBitmaps[cIdx] = img
                    world.dirtyChunks[cIdx] = false
                    rebuiltThisFrame++
                }
                if (img != null) {
                    val worldChunkX = cx * CHUNK_SIZE_PX
                    val worldChunkY = cy * CHUNK_SIZE_PX
                    val screenX = ((worldChunkX - camX) * scale).roundToInt()
                    val screenY = ((worldChunkY - camY) * scale).roundToInt()
                    val nextScreenX = (((worldChunkX + CHUNK_SIZE_PX) - camX) * scale).roundToInt()
                    val nextScreenY = (((worldChunkY + CHUNK_SIZE_PX) - camY) * scale).roundToInt()

                    drawImage(
                        image = img,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(CHUNK_SIZE_PX, CHUNK_SIZE_PX),
                        dstOffset = IntOffset(screenX, screenY),
                        dstSize = IntSize(nextScreenX - screenX, nextScreenY - screenY),
                        filterQuality = FilterQuality.None
                    )
                }
            }
        }
    }

    private fun buildChunkImageBitmap(
        context: Context,
        world: WorldBuffers,
        cx: Int,
        cy: Int
    ): ImageBitmap {
        scratchPixels.fill(0)
        val startTx = cx * CHUNK_SIZE_TILES
        val startTy = cy * CHUNK_SIZE_TILES
        val w = world.width
        val h = world.height

        for (localTy in 0 until CHUNK_SIZE_TILES) {
            val ty = startTy + localTy
            if (ty >= h) continue
            val tilePixelTop = localTy * TILE_SIZE

            for (localTx in 0 until CHUNK_SIZE_TILES) {
                val tx = startTx + localTx
                if (tx >= w) continue
                val tilePixelLeft = localTx * TILE_SIZE
                val idx = ty * w + tx
                val light = world.lightLevels[idx].coerceIn(0.04f, 1.0f)
                val tintRgb = world.tileLightColorRgb[idx]

                // 1. Background Wall (Per-2x2-Sub-Pixel Volumetric Illumination)
                val wallId = WallId.fromInt(world.walls[idx])
                if (wallId != WallId.NONE) {
                    val baseWallPrimary = wallId.colorHex.toInt()
                    val baseWallBorder = wallId.borderHex.toInt()
                    for (subY in 0 until PIXELS_PER_BLOCK_SIDE) {
                        for (subX in 0 until PIXELS_PER_BLOCK_SIDE) {
                            val subLight = world.getSubPixelLightFloat(idx, subX, subY)
                            val wallPrimary = shadeArgbTinted(baseWallPrimary, subLight * 0.78f, tintRgb)
                            val wallBorder = shadeArgbTinted(baseWallBorder, subLight * 0.72f, tintRgb)
                            for (dy in 0..1) {
                                val py = (subY shl 1) + dy
                                val rowOffset = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                                val isPlankSeam = wallId.isPlayerRoomWall && (py % 4 == 0)
                                for (dx in 0..1) {
                                    val px = (subX shl 1) + dx
                                    val isMortar = isPlankSeam ||
                                        ((px + (py / 4) * 5) % 8 == 0 && py % 4 == 1) ||
                                        ((tx + ty + px + py) % 7 == 0)
                                    scratchPixels[rowOffset + px] = if (isMortar) wallBorder else wallPrimary
                                }
                            }
                        }
                    }
                }

                // 2. Foreground Block / Organic Flora / Furniture / Dual-Layer Sand Overlays
                val blockId = BlockId.fromInt(world.blocks[idx])
                val fMeta = world.floraMeta[idx]
                val species = fMeta and 0x03

                if (blockId != BlockId.AIR) {
                    val blockMeta = GameRegistry.BLOCK_REGISTRY[blockId]
                    if (blockMeta != null) {
                        if (blockMeta.isFurniture || blockId == BlockId.WORKBENCH || blockId == BlockId.WOOD_PLATFORM) {
                            rasterizePropToChunk(
                                context = context,
                                blockId = blockId,
                                species = species,
                                floraMeta = fMeta,
                                tilePixelLeft = tilePixelLeft,
                                tilePixelTop = tilePixelTop,
                                light = light
                            )
                        } else if (blockId == BlockId.TORCH) {
                            rasterizeTorchToChunk(tilePixelLeft, tilePixelTop)
                        } else if (blockId == BlockId.TREE_SAPLING) {
                            rasterizeSaplingToChunk(tilePixelLeft, tilePixelTop, species, light)
                        } else {
                            rasterizeSubPixelBlockToChunk(
                                world = world,
                                idx = idx,
                                tx = tx,
                                ty = ty,
                                blockId = blockId,
                                species = species,
                                floraMeta = fMeta,
                                blockMeta = blockMeta,
                                tilePixelLeft = tilePixelLeft,
                                tilePixelTop = tilePixelTop,
                                light = light
                            )
                        }
                    }
                } else if (ty + 1 < h) {
                    val belowIdx = (ty + 1) * w + tx
                    if (WorldEngine.hasGrassOverlay(world, belowIdx) &&
                        world.fluids[idx] <= 0.1f &&
                        world.fluids[belowIdx] <= 0.25f &&
                        (world.pixelRows[belowIdx * PIXELS_PER_BLOCK_SIDE] and 0xFF) == 0 &&
                        world.destroyedPixelCounts[belowIdx] < 16
                    ) {
                        rasterizeGrassTuftsAndFlowers(
                            world = world,
                            idx = idx,
                            tx = tx,
                            ty = ty,
                            belowFloraMeta = world.floraMeta[belowIdx],
                            tilePixelLeft = tilePixelLeft,
                            tilePixelTop = tilePixelTop,
                            tintRgb = tintRgb
                        )
                    }
                }
            }
        }

        val bmp = Bitmap.createBitmap(CHUNK_SIZE_PX, CHUNK_SIZE_PX, Bitmap.Config.ARGB_8888)
        bmp.setPixels(scratchPixels, 0, CHUNK_SIZE_PX, 0, 0, CHUNK_SIZE_PX, CHUNK_SIZE_PX)
        return bmp.asImageBitmap()
    }

    private fun isTileEdgeExposedToAir(
        world: WorldBuffers,
        selfId: BlockId,
        ntx: Int,
        nty: Int,
        isBottomDirection: Boolean = false
    ): Boolean {
        if (ntx !in 0 until world.width || nty !in 0 until world.height) return false
        val nId = BlockId.fromInt(world.blocks[nty * world.width + ntx])
        return when (selfId) {
            BlockId.LEAVES, BlockId.BERRY_BUSH -> nId != BlockId.LEAVES && nId != BlockId.BERRY_BUSH
            BlockId.WOOD -> {
                if (isBottomDirection && (GameRegistry.BLOCK_REGISTRY[nId]?.solid == true)) false
                else nId != BlockId.WOOD && nId != BlockId.LEAVES
            }
            BlockId.CACTUS -> {
                if (isBottomDirection && (nId == BlockId.SAND || nId == BlockId.SANDSTONE)) false
                else nId != BlockId.CACTUS
            }
            else -> GameRegistry.BLOCK_REGISTRY[nId]?.solid != true
        }
    }

    private fun isNeighborSubPixelOpen(
        world: WorldBuffers,
        selfId: BlockId,
        ntx: Int,
        nty: Int,
        subX: Int,
        subY: Int,
        isBottomDirection: Boolean = false
    ): Boolean {
        if (ntx !in 0 until world.width || nty !in 0 until world.height) return false
        val nIdx = nty * world.width + ntx
        val nId = BlockId.fromInt(world.blocks[nIdx])
        if (isTileEdgeExposedToAir(world, selfId, ntx, nty, isBottomDirection)) return true
        val bit = 1 shl subX
        val isDestroyed = (world.pixelRows[nIdx * PIXELS_PER_BLOCK_SIDE + subY] and bit) != 0
        if (!isDestroyed) return false
        val hasSand = (world.sandOverlayRows[nIdx * PIXELS_PER_BLOCK_SIDE + subY] and bit) != 0
        return !hasSand
    }

    private fun rasterizeSubPixelBlockToChunk(
        world: WorldBuffers,
        idx: Int,
        tx: Int,
        ty: Int,
        blockId: BlockId,
        species: Int,
        floraMeta: Int,
        blockMeta: BlockMetadata,
        tilePixelLeft: Int,
        tilePixelTop: Int,
        light: Float
    ) {
        val (primaryHex, secondaryHex, accentHex) = resolveBlockPalette3(blockId, species, blockMeta)
        val rawPrimary = primaryHex.toInt()
        val rawSecondary = secondaryHex.toInt()
        val rawAccent = accentHex.toInt()
        val rawOutline = 0xFF14181F.toInt()

        val rawSandPrimary = 0xFFEAB308.toInt()
        val rawSandAccent = 0xFFFEF08A.toInt()
        val rawBerryRuby = 0xFFE11D48.toInt()
        val rawBerrySpec = 0xFFFFF1F2.toInt()

        val tintRgb = world.tileLightColorRgb[idx]
        val rowBase = idx * PIXELS_PER_BLOCK_SIDE
        val hasTopOpen = isTileEdgeExposedToAir(world, blockId, tx, ty - 1)
        val hasBottomOpen = isTileEdgeExposedToAir(world, blockId, tx, ty + 1, isBottomDirection = true)
        val hasLeftOpen = isTileEdgeExposedToAir(world, blockId, tx - 1, ty)
        val hasRightOpen = isTileEdgeExposedToAir(world, blockId, tx + 1, ty)

        val isRipeBerryBush = blockId == BlockId.BERRY_BUSH && (floraMeta and WorldEngine.BERRY_RIPE_BIT) != 0
        val hasGrassOverlay = (blockId == BlockId.DIRT && (floraMeta and WorldEngine.GRASS_OVERLAY_BIT) != 0) ||
            blockId == BlockId.GRASS

        for (subY in 0 until PIXELS_PER_BLOCK_SIDE) {
            val destroyedMask = world.pixelRows[rowBase + subY]
            val sandOverlayMask = world.sandOverlayRows[rowBase + subY]

            for (subX in 0 until PIXELS_PER_BLOCK_SIDE) {
                val bit = 1 shl subX
                val isDestroyed = (destroyedMask and bit) != 0
                val hasSandOverlay = (sandOverlayMask and bit) != 0

                if (isDestroyed && !hasSandOverlay) continue

                val isOpenAbove = if (subY > 0) {
                    val aboveBit = world.pixelRows[rowBase + subY - 1] and bit
                    val aboveSand = world.sandOverlayRows[rowBase + subY - 1] and bit
                    aboveBit != 0 && aboveSand == 0
                } else {
                    hasTopOpen || isNeighborSubPixelOpen(world, blockId, tx, ty - 1, subX, 7)
                }

                val isOpenBelow = if (subY < 7) {
                    val belowBit = world.pixelRows[rowBase + subY + 1] and bit
                    val belowSand = world.sandOverlayRows[rowBase + subY + 1] and bit
                    belowBit != 0 && belowSand == 0
                } else {
                    hasBottomOpen || isNeighborSubPixelOpen(world, blockId, tx, ty + 1, subX, 0, isBottomDirection = true)
                }

                val isOpenLeft = if (subX > 0) {
                    val lBit = 1 shl (subX - 1)
                    (destroyedMask and lBit) != 0 && (sandOverlayMask and lBit) == 0
                } else {
                    hasLeftOpen || isNeighborSubPixelOpen(world, blockId, tx - 1, ty, 7, subY)
                }

                val isOpenRight = if (subX < 7) {
                    val rBit = 1 shl (subX + 1)
                    (destroyedMask and rBit) != 0 && (sandOverlayMask and rBit) == 0
                } else {
                    hasRightOpen || isNeighborSubPixelOpen(world, blockId, tx + 1, ty, 0, subY)
                }

                val isCarvedEdge = isOpenAbove || isOpenBelow || isOpenLeft || isOpenRight

                val baseSubLight = world.getSubPixelLightFloat(idx, subX, subY)
                val subLight = if (isCarvedEdge && baseSubLight > 0.35f) {
                    (baseSubLight * 1.12f).coerceAtMost(1.0f)
                } else {
                    baseSubLight
                }

                for (dy in 0..1) {
                    val py = subY * 2 + dy
                    val dstRow = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                    for (dx in 0..1) {
                        val px = subX * 2 + dx
                        val isPixelOutline = (dy == 0 && isOpenAbove) ||
                            (dy == 1 && isOpenBelow) ||
                            (dx == 0 && isOpenLeft) ||
                            (dx == 1 && isOpenRight)
                        val isInnerRimHighlight = !isPixelOutline && (
                            (dy == 1 && isOpenAbove) || (dx == 1 && isOpenLeft)
                            )
                        val isInnerEdgeShadow = !isPixelOutline && (
                            (dy == 0 && isOpenBelow) || (dx == 0 && isOpenRight)
                            )

                        val unshadedArgb = if (hasSandOverlay && isDestroyed) {
                            when {
                                isPixelOutline -> rawOutline
                                isInnerRimHighlight || (px + py + tx) % 3 == 0 -> rawSandAccent
                                else -> rawSandPrimary
                            }
                        } else {
                            pickTexturedBlockPixel(
                                blockId = blockId,
                                species = species,
                                hasGrassOverlay = hasGrassOverlay,
                                tx = tx,
                                ty = ty,
                                px = px,
                                py = py,
                                subX = subX,
                                subY = subY,
                                isPixelOutline = isPixelOutline,
                                isInnerRimHighlight = isInnerRimHighlight,
                                isInnerEdgeShadow = isInnerEdgeShadow,
                                isOpenAbove = isOpenAbove,
                                isRipeBerryBush = isRipeBerryBush,
                                primaryArgb = rawPrimary,
                                secondaryArgb = rawSecondary,
                                accentArgb = rawAccent,
                                outlineArgb = rawOutline,
                                berryRubyArgb = rawBerryRuby,
                                berrySpecArgb = rawBerrySpec
                            )
                        }
                        scratchPixels[dstRow + px] = shadeArgbTinted(unshadedArgb, subLight, tintRgb)
                    }
                }
            }
        }
    }

    private fun pickTexturedBlockPixel(
        blockId: BlockId,
        species: Int,
        hasGrassOverlay: Boolean,
        tx: Int,
        ty: Int,
        px: Int,
        py: Int,
        subX: Int,
        subY: Int,
        isPixelOutline: Boolean,
        isInnerRimHighlight: Boolean,
        isInnerEdgeShadow: Boolean,
        isOpenAbove: Boolean,
        isRipeBerryBush: Boolean,
        primaryArgb: Int,
        secondaryArgb: Int,
        accentArgb: Int,
        outlineArgb: Int,
        berryRubyArgb: Int,
        berrySpecArgb: Int
    ): Int {
        // Universal 1px #14181F silhouette outline on exposed air/carved edges (matches character & prop sprites)
        if (isPixelOutline) return outlineArgb

        // 1. Organic 4-Stop Leaf Canopy & Multi-Tile Berry Bushes (clustered lobes, zero noisy dither)
        if (blockId == BlockId.LEAVES || blockId == BlockId.BERRY_BUSH) {
            if (isInnerRimHighlight) return accentArgb
            if (isInnerEdgeShadow) return secondaryArgb

            if (isRipeBerryBush) {
                val berryA = px in 3..5 && py in 3..5
                val berryB = px in 10..12 && py in 9..11
                val berryC = (tx + ty) % 2 == 0 && px in 7..9 && py in 7..9
                if (berryA || berryB || berryC) {
                    val localX = when {
                        berryA -> px - 3
                        berryB -> px - 10
                        else -> px - 7
                    }
                    val localY = when {
                        berryA -> py - 3
                        berryB -> py - 9
                        else -> py - 7
                    }
                    return when {
                        localX == 0 && localY == 0 -> berrySpecArgb
                        localX == 2 || localY == 2 -> outlineArgb
                        else -> berryRubyArgb
                    }
                }
            }

            // Clustered 4x4 foliage lobes for rich hand-pixelled leaf silhouette volume
            val worldPx = tx * TILE_SIZE + px
            val worldPy = ty * TILE_SIZE + py
            val shiftX = worldPx + ((worldPy / 4) * 2)
            val lx = shiftX and 3
            val ly = worldPy and 3
            val lobeId = ((shiftX shr 2) * 37 + (worldPy shr 2) * 59) and 7
            return when {
                lx == 0 && ly == 0 && lobeId < 5 -> accentArgb
                (lx == 1 && ly == 0 && lobeId < 3) || (lx == 0 && ly == 1 && lobeId < 4) -> accentArgb
                lx == 3 || ly == 3 -> secondaryArgb
                lobeId == 7 && lx in 1..2 && ly in 1..2 -> secondaryArgb
                else -> primaryArgb
            }
        }

        // 2. Cylindrical 4-Stop Tree Trunks (Oak, Birch, Ironwood)
        if (blockId == BlockId.WOOD) {
            if (px <= 2 || isInnerRimHighlight) return accentArgb
            if (px >= 12 || isInnerEdgeShadow) return secondaryArgb
            if (species == 1) {
                // Birch: creamy white bark with crisp horizontal dark lenticels
                val rowSeg = (ty * 16 + py)
                val isLenticel = (rowSeg % 6 == 2 && px in 4..8) || (rowSeg % 9 == 5 && px in 8..12)
                return when {
                    isLenticel -> outlineArgb
                    px in 3..4 -> accentArgb
                    px >= 11 -> secondaryArgb
                    else -> primaryArgb
                }
            }
            // Oak & Ironwood vertical bark ridges
            val barkPhase = (py + tx * 3 + ty * 5) % 6
            val grooveLeft = (px == 5 && barkPhase < 4) || (px == 9 && (barkPhase + 2) % 6 < 4)
            val grooveRim = (px == 4 && barkPhase < 4) || (px == 8 && (barkPhase + 2) % 6 < 4)
            return when {
                grooveLeft -> secondaryArgb
                grooveRim -> accentArgb
                else -> primaryArgb
            }
        }

        // 3. Desert Cactus (4-stop ribbed cylinder + #FEF3C7 cream spines)
        if (blockId == BlockId.CACTUS) {
            if (isInnerRimHighlight) return accentArgb
            if (isInnerEdgeShadow) return secondaryArgb
            val spineDot = (px == 2 || px == 7 || px == 13) && (py + ty * 3) % 5 == 1
            if (spineDot) return 0xFFFEF3C7.toInt()
            return when {
                px in 2..3 || px == 7 -> accentArgb
                px == 5 || px == 10 || px >= 12 -> secondaryArgb
                else -> primaryArgb
            }
        }

        // 4. Grass Turf Overlay on Soil (stepped sunlit crest + overhanging turf blades + crisp earth shadow)
        if (hasGrassOverlay) {
            val bladeHash = (px * 5 + tx * 11) and 7
            val bladeDepth = when {
                bladeHash <= 1 -> 5
                bladeHash <= 4 -> 4
                else -> 3
            }
            if (py <= bladeDepth) {
                return when {
                    isInnerRimHighlight || py == 1 -> 0xFF86EFAC.toInt() // Sunlit turf highlight
                    py == bladeDepth -> 0xFF15803D.toInt()               // Deep turf shadow tip
                    else -> 0xFF22C55E.toInt()                           // Vibrant meadow midtone
                }
            }
            if (py == bladeDepth + 1) {
                return 0xFF3A2319.toInt() // Warm soil shadow directly under turf overhang
            }
        }

        // 5. Snow Cap Crust
        if (blockId == BlockId.SNOW && (py <= 4 || isOpenAbove)) {
            return when {
                isInnerRimHighlight || py == 1 -> accentArgb
                py >= 4 -> secondaryArgb
                else -> primaryArgb
            }
        }

        // 6. Ore Veins & Crystal Seams (4-stop outlined mineral nuggets in host stone)
        val isOre = blockId == BlockId.COPPER_ORE || blockId == BlockId.IRON_ORE ||
            blockId == BlockId.CRYO_ORE || blockId == BlockId.QUARTZ_CRYSTAL ||
            blockId == BlockId.MYTHRIL_ORE || blockId == BlockId.COBALT_ORE ||
            blockId == BlockId.INFERNAL_ORE
        if (isOre) {
            val oreCx = 3 + ((tx * 7 + ty * 3) and 3)
            val oreCy = 4 + ((tx * 5 + ty * 11) and 3)
            val oreCx2 = 10 + ((tx * 13 + ty) and 1)
            val oreCy2 = 10 + ((tx + ty * 7) and 1)
            val d1 = abs(px - oreCx) + abs(py - oreCy)
            val d2 = abs(px - oreCx2) + abs(py - oreCy2)
            val minDist = min(d1, d2)
            if (minDist <= 2) {
                val cx = if (d1 <= d2) oreCx else oreCx2
                val cy = if (d1 <= d2) oreCy else oreCy2
                return when {
                    px < cx && py < cy -> accentArgb
                    px == cx && py == cy && (blockId == BlockId.QUARTZ_CRYSTAL || blockId == BlockId.MYTHRIL_ORE || blockId == BlockId.INFERNAL_ORE) -> 0xFFFFFDF7.toInt()
                    px > cx || py > cy -> secondaryArgb
                    else -> secondaryArgb
                }
            } else if (minDist == 3 && ((px + py) and 1) == 0) {
                return outlineArgb // Crisp dark pocket shadow framing the ore nugget
            }
        }

        // 7. Exposed air inner rim bevels for character-matched block depth
        if (isInnerRimHighlight) return accentArgb
        if (isInnerEdgeShadow) return secondaryArgb

        // 8. Varied tileset atlas modulation (columns 0..5 only) for Dirt & Stone
        val atlas = tilesetPixels
        if (atlas != null && (blockId == BlockId.DIRT || blockId == BlockId.GRASS || blockId == BlockId.STONE)) {
            var h = tx * 374761393 + ty * 668265263 + 1442695041
            h = (h xor (h ushr 13)) * 1274126177
            h = h xor (h ushr 16)
            val colIdx = (h and 0x7fffffff) % 6
            val rowIdx = if (blockId == BlockId.STONE) 1 else 0
            val ax = colIdx * 16 + px
            val ay = rowIdx * 16 + py
            val sample = atlas[ay * tilesetW + ax]
            val alpha = (sample ushr 24) and 0xFF
            if (alpha >= 128) {
                val sr = (sample ushr 16) and 0xFF
                val sg = (sample ushr 8) and 0xFF
                val sb = sample and 0xFF
                val lum = (sr * 299 + sg * 587 + sb * 114) / 1000
                return when {
                    lum > 152 -> accentArgb
                    lum < 102 -> secondaryArgb
                    else -> primaryArgb
                }
            }
        }

        // 9. Sand & Sandstone warm dune strata
        if (blockId == BlockId.SAND || blockId == BlockId.SANDSTONE) {
            val grainHash = ((px * 19 + py * 31 + tx * 43 + ty * 61) xor ((px + tx) * 13)) and 15
            return when {
                blockId == BlockId.SANDSTONE && py % 5 == 0 && grainHash < 10 -> secondaryArgb
                grainHash == 0 || grainHash == 7 -> accentArgb
                grainHash == 2 || grainHash == 11 -> secondaryArgb
                else -> primaryArgb
            }
        }

        // 10. Masonry, Wood Planks, Basalt, Obsidian & Misc solids
        if (blockId == BlockId.STONE_BRICK) {
            val brickY = py % 8
            val brickX = (px + (if (py >= 8) 8 else 0)) % 16
            if (brickY == 0 || brickX == 0) return secondaryArgb
            if (brickY == 1 || brickX == 1) return accentArgb
            return primaryArgb
        }
        if (blockId == BlockId.WOOD_PLANK) {
            if (py % 4 == 0) return outlineArgb
            if (py % 4 == 1) return accentArgb
            if ((px + (py / 4) * 7) % 12 == 0) return secondaryArgb
            return primaryArgb
        }

        val hash = (px * 7 + py * 13 + tx * 17 + ty * 23) and 15
        return when {
            hash == 0 || hash == 5 -> accentArgb
            hash == 1 || hash == 8 -> secondaryArgb
            else -> primaryArgb
        }
    }

    private fun rasterizePropToChunk(
        context: Context,
        blockId: BlockId,
        species: Int,
        floraMeta: Int,
        tilePixelLeft: Int,
        tilePixelTop: Int,
        light: Float
    ) {
        val woodKey = when (species) {
            1 -> "birch"
            2 -> "ironwood"
            else -> "oak"
        }
        val isOpenDoor = blockId == BlockId.DOOR && (floraMeta and WorldEngine.DOOR_OPEN_BIT) != 0
        val itemLookupId = when (blockId) {
            BlockId.WORKBENCH -> "${woodKey}_workbench"
            BlockId.WOOD_PLATFORM -> "${woodKey}_platform"
            BlockId.DOOR -> "${woodKey}_door"
            BlockId.TABLE -> "${woodKey}_table"
            BlockId.CHAIR -> "${woodKey}_chair"
            BlockId.BENCH -> "${woodKey}_bench"
            BlockId.BED -> "${woodKey}_bed"
            BlockId.BOOKSHELF -> "${woodKey}_bookshelf"
            BlockId.CHEST -> "${woodKey}_chest"
            BlockId.CRATE -> "${woodKey}_crate"
            BlockId.BARREL -> "${woodKey}_barrel"
            else -> null
        }
        val assetPath = if (isOpenDoor) {
            when (species) {
                1 -> "aistudio/prop-birch-door-open_16x16_a6928e0e.png"
                2 -> "aistudio/prop-ironwood-door-open_16x16_76ab6f36.png"
                else -> "aistudio/prop-oak-door-open_16x16_ed314a95.png"
            }
        } else {
            itemLookupId?.let { GameRegistry.ITEM_REGISTRY[it]?.spriteAssetPath }
        }

        val bmp = assetPath?.let { AssetSpriteManager.loadBitmap(context, it) }
        if (bmp != null) {
            val bw = bmp.width.coerceAtMost(TILE_SIZE)
            val bh = bmp.height.coerceAtMost(TILE_SIZE)
            for (py in 0 until bh) {
                val dstRow = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                for (px in 0 until bw) {
                    val argb = bmp.getPixel(px, py)
                    if (((argb ushr 24) and 0xFF) > 100) {
                        scratchPixels[dstRow + px] = shadeArgb(argb, light)
                    }
                }
            }
        } else {
            val meta = GameRegistry.BLOCK_REGISTRY[blockId]
            val col = shadeArgb((meta?.primaryColorHex ?: 0xFF854D0EL).toInt(), light)
            val maxH = if (blockId == BlockId.WOOD_PLATFORM) 5 else TILE_SIZE
            for (py in 0 until maxH) {
                val dstRow = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                for (px in 0 until TILE_SIZE) {
                    scratchPixels[dstRow + px] = col
                }
            }
        }
    }

    private fun rasterizeTorchToChunk(tilePixelLeft: Int, tilePixelTop: Int) {
        val outlineCol = 0xFF14181F.toInt()
        val woodDark = 0xFF5C280B.toInt()
        val woodMid = 0xFF92491D.toInt()
        val ironRing = 0xFF94A3B8.toInt()
        val flameSpec = 0xFFFFFDF7.toInt()
        val flameGold = 0xFFFDE047.toInt()
        val flameMid = 0xFFFB923C.toInt()
        val flameOuter = 0xFFDC2626.toInt()

        fun put(px: Int, py: Int, argb: Int) {
            if (px !in 0 until TILE_SIZE || py !in 0 until TILE_SIZE) return
            scratchPixels[(tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft + px] = argb
        }

        // Outlined torch wooden shaft + iron sconce collar
        for (py in 7..15) {
            put(6, py, outlineCol)
            put(9, py, outlineCol)
            put(7, py, if (py == 7) ironRing else woodMid)
            put(8, py, if (py == 7) ironRing else woodDark)
        }
        put(7, 15, outlineCol)
        put(8, 15, outlineCol)

        // Outlined 4-stop teardrop ember flame
        val flameRows = arrayOf(
            "..oo.." to 1,
            ".oYYo." to 2,
            ".oWWo." to 3,
            "oOYYOo" to 4,
            "oROORo" to 5,
            ".oRRo." to 6
        )
        for ((pattern, py) in flameRows) {
            for (i in pattern.indices) {
                val px = 5 + i
                val col = when (pattern[i]) {
                    'o' -> outlineCol
                    'R' -> flameOuter
                    'O' -> flameMid
                    'Y' -> flameGold
                    'W' -> flameSpec
                    else -> 0
                }
                if (col != 0) put(px, py, col)
            }
        }
    }

    private fun rasterizeSaplingToChunk(tilePixelLeft: Int, tilePixelTop: Int, species: Int, light: Float) {
        val outlineCol = shadeArgb(0xFF14181F.toInt(), light)
        val stemCol = shadeArgb(0xFF92491D.toInt(), light)
        val leafDark = shadeArgb(
            when (species) {
                1 -> 0xFF15803D.toInt()
                2 -> 0xFF115E59.toInt()
                else -> 0xFF14532D.toInt()
            },
            light
        )
        val leafMid = shadeArgb(
            when (species) {
                1 -> 0xFF4ADE80.toInt()
                2 -> 0xFF14B8A6.toInt()
                else -> 0xFF22C55E.toInt()
            },
            light
        )
        val leafHi = shadeArgb(0xFF86EFAC.toInt(), light)

        fun put(px: Int, py: Int, argb: Int) {
            if (px !in 0 until TILE_SIZE || py !in 0 until TILE_SIZE) return
            scratchPixels[(tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft + px] = argb
        }

        for (py in 10..15) {
            put(6, py, outlineCol)
            put(7, py, stemCol)
            put(8, py, stemCol)
            put(9, py, outlineCol)
        }
        for (py in 4..10) {
            for (px in 4..11) {
                val dist = abs(px - 7.5f) + abs(py - 7f)
                when {
                    dist > 4.2f -> Unit
                    dist > 3.2f -> put(px, py, outlineCol)
                    px <= 6 && py <= 6 -> put(px, py, leafHi)
                    px >= 9 || py >= 9 -> put(px, py, leafDark)
                    else -> put(px, py, leafMid)
                }
            }
        }
    }

    private fun resolveBlockPalette3(blockId: BlockId, species: Int, meta: BlockMetadata): Triple<Long, Long, Long> {
        if (blockId == BlockId.WOOD || blockId == BlockId.WOOD_PLANK) {
            return when (species) {
                1 -> Triple(0xFFE7DFD1L, 0xFFAE9C84L, 0xFFFAF6EEL) // Birch
                2 -> Triple(0xFF4A2E1CL, 0xFF26160CL, 0xFF7D5944L) // Ironwood
                else -> Triple(meta.primaryColorHex, meta.secondaryColorHex, meta.accentColorHex) // Oak
            }
        }
        if (blockId == BlockId.LEAVES) {
            return when (species) {
                1 -> Triple(0xFF22C55EL, 0xFF15803DL, 0xFF86EFACL) // Birch canopy
                2 -> Triple(0xFF0D9488L, 0xFF115E59L, 0xFF5EEAD4L) // Ironwood canopy
                else -> Triple(0xFF16A34AL, 0xFF14532DL, 0xFF4ADE80L) // Oak canopy
            }
        }
        return Triple(meta.primaryColorHex, meta.secondaryColorHex, meta.accentColorHex)
    }

    private fun rasterizeGrassTuftsAndFlowers(
        world: WorldBuffers,
        idx: Int,
        tx: Int,
        ty: Int,
        belowFloraMeta: Int,
        tilePixelLeft: Int,
        tilePixelTop: Int,
        tintRgb: Int
    ) {
        val variant = (belowFloraMeta and WorldEngine.GRASS_FLORA_MASK) ushr WorldEngine.GRASS_FLORA_SHIFT
        val hash = (tx * 73 + ty * 37 + variant * 19) and 0xFF
        val outlineCol = 0xFF14181F.toInt()
        val turfDeep = 0xFF15803D.toInt()
        val turfMid = 0xFF22C55E.toInt()
        val turfTip = 0xFF86EFAC.toInt()

        fun paintPx(px: Int, py: Int, argb: Int) {
            if (px !in 0 until TILE_SIZE || py !in 0 until TILE_SIZE) return
            val subLight = world.getSubPixelLightFloat(idx, px shr 1, py shr 1)
            scratchPixels[(tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft + px] =
                shadeArgbTinted(argb, subLight, tintRgb)
        }

        // Crisp dark-backed grass blades sprouting cleanly from soil turf
        val b1 = 2 + (hash % 3)
        val b2 = 7 + ((hash shr 2) % 3)
        val b3 = 12 + ((hash shr 4) % 2)

        paintPx(b1 - 1, 15, outlineCol); paintPx(b1, 15, turfDeep); paintPx(b1, 14, turfMid); paintPx(b1 + 1, 13, turfTip)
        paintPx(b2 - 1, 15, outlineCol); paintPx(b2, 15, turfDeep); paintPx(b2, 14, turfMid); paintPx(b2, 13, turfTip)
        if ((hash and 1) == 0) {
            paintPx(b3 + 1, 15, outlineCol); paintPx(b3, 15, turfDeep); paintPx(b3, 14, turfMid); paintPx(b3 - 1, 13, turfTip)
        }

        // Wildflowers with crisp 1px dark silhouette shadow behind petals so they read cleanly over sky
        if (variant >= 2 || (hash % 5 == 0)) {
            val fx = (5 + ((hash shr 3) % 6)).coerceIn(3, 12)
            val stemH = if (variant == 3) 4 else 3
            for (dy in 0 until stemH) {
                paintPx(fx - 1, 15 - dy, outlineCol)
                paintPx(fx, 15 - dy, turfDeep)
            }
            val headY = 15 - stemH
            val petalColor = when {
                variant == 2 -> 0xFFFACC15.toInt() // Golden dandelion
                variant == 3 -> 0xFFFB7185.toInt() // Wild meadow rose
                else -> 0xFF38BDF8.toInt()         // Sky bluebell
            }
            // Dark outline framing flower bloom
            paintPx(fx - 2, headY, outlineCol)
            paintPx(fx + 2, headY, outlineCol)
            paintPx(fx, headY - 2, outlineCol)
            paintPx(fx - 1, headY - 1, outlineCol)
            paintPx(fx + 1, headY - 1, outlineCol)
            // Flower petals + specular #FFFDF7 pistil center
            paintPx(fx - 1, headY, petalColor)
            paintPx(fx + 1, headY, petalColor)
            paintPx(fx, headY - 1, petalColor)
            paintPx(fx, headY + 1, petalColor)
            paintPx(fx, headY, 0xFFFFFDF7.toInt())
        }
    }

    private fun shadeArgb(argb: Int, light: Float): Int {
        val l = light.coerceIn(0.07f, 1.0f).pow(0.84f)
        val r = (((argb ushr 16) and 0xFF) * l).toInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * l).toInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * l).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun shadeArgbTinted(argb: Int, light: Float, tintRgb: Int): Int {
        val l = light.coerceIn(0.07f, 1.0f).pow(0.82f)
        val tr = ((tintRgb ushr 16) and 0xFF) / 255f
        val tg = ((tintRgb ushr 8) and 0xFF) / 255f
        val tb = (tintRgb and 0xFF) / 255f
        val r = (((argb ushr 16) and 0xFF) * l * (0.82f + 0.18f * tr)).toInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * l * (0.82f + 0.18f * tg)).toInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * l * (0.82f + 0.18f * tb)).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /**
     * Section 2.3 & 8.3: Grounded Contact Shadow Ray under Player or Enemy
     * width = max(8, round(entity.width * (0.55 + 0.4 * shadowFactor))) px, height = 2 px
     */
    fun DrawScope.drawEntityContactShadow(
        world: WorldBuffers,
        entityCenterX: Float,
        entityBottomY: Float,
        entityWidth: Float,
        camX: Float,
        camY: Float,
        scale: Float
    ) {
        val (shadowFactor, groundY) = WorldEngine.castContactShadowRay(world, entityCenterX, entityBottomY)
        if (shadowFactor <= 0.04f) return
        val shadowWWorld = max(8f, (entityWidth * (0.55f + 0.4f * shadowFactor)).roundToInt().toFloat())
        val sx = (entityCenterX - shadowWWorld * 0.5f - camX) * scale
        val sy = (groundY - 1f - camY) * scale
        val sw = shadowWWorld * scale
        val sh = 2f * scale

        drawRect(
            color = Color(0xFF0A0604).copy(alpha = (0.34f * shadowFactor).coerceIn(0f, 0.5f)),
            topLeft = Offset(sx, sy),
            size = Size(sw, sh)
        )
        drawRect(
            color = Color(0xFF0A0604).copy(alpha = (0.22f * shadowFactor).coerceIn(0f, 0.4f)),
            topLeft = Offset(sx + sw * 0.2f, sy),
            size = Size(sw * 0.6f, sh)
        )
    }

    /**
     * Section 8.3: Enemy Pixel-Art Shading & Visual Effect Standards
     * - 1px border in #14181F (OUTLINE)
     * - 4-Stop Shading Ramp: darkColor -> secondaryColor -> primaryColor -> accentColor
     * - Teeth/Claws/Horns: #FEF3C7 (CREAM)
     * - Eye & Gem Specular Pinpoint: 1x1 px in #FFFDF7 (SPECULAR)
     * - Hit-Flash Override Palette for 140 ms on damage
     * - Squash & stretch (scaleX, scaleY) + windup shakeOffsetX
     */
    fun DrawScope.drawBibleEnemy(
        enemy: EnemyEntity,
        camX: Float,
        camY: Float,
        scale: Float
    ) {
        val isHitFlash = enemy.hitFlashMs > 0L
        val outlineCol = Color(0xFF14181F)
        val darkCol = if (isHitFlash) Color(0xFFF59E0B) else Color(enemy.darkColorHex)
        val secCol = if (isHitFlash) Color(0xFFFDE68A) else Color(enemy.secondaryColorHex)
        val priCol = if (isHitFlash) Color(0xFFFFFDF7) else Color(enemy.primaryColorHex)
        val accCol = if (isHitFlash) Color(0xFFFFFFFF) else Color(enemy.accentColorHex)
        val creamCol = Color(0xFFFEF3C7)
        val specCol = Color(0xFFFFFDF7)

        val footX = (enemy.x + enemy.width * 0.5f + enemy.shakeOffsetX - camX) * scale
        val footY = (enemy.y + enemy.height - camY) * scale
        val ew = enemy.width * scale
        val eh = enemy.height * scale
        val px = scale.coerceAtLeast(1.5f)
        val dir = if (enemy.facing >= 0) 1f else -1f

        scale(scaleX = enemy.scaleX, scaleY = enemy.scaleY, pivot = Offset(footX, footY)) {
            val left = footX - ew * 0.5f
            val top = footY - eh

            fun drawOutlinedBox(x: Float, y: Float, w: Float, h: Float, fill: Color) {
                drawRect(
                    color = outlineCol,
                    topLeft = Offset(x - px, y - px),
                    size = Size(w + px * 2f, h + px * 2f)
                )
                drawRect(
                    color = fill,
                    topLeft = Offset(x, y),
                    size = Size(w, h)
                )
            }

            when (enemy.archetypeId) {
                // 1. Meadow Slime (16x13 Hopper): Rounded gelatinous dome with floating nucleus & top-left crest highlight
                "meadow_slime" -> {
                    drawOutlinedBox(left + px, top + px * 2f, ew - px * 2f, eh - px * 2f, darkCol)
                    drawOutlinedBox(left, top + px * 4f, ew, eh - px * 4f, darkCol)
                    drawRect(secCol, Offset(left + px, top + px * 3f), Size(ew - px * 2f, eh - px * 4f))
                    drawRect(priCol, Offset(left + px * 2f, top + px * 2f), Size(ew - px * 4f, eh * 0.55f))
                    // Suspended floating nucleus
                    val nucY = top + eh * 0.45f + sin(enemy.animPhase * 2.5f) * px * 0.6f
                    drawRect(darkCol, Offset(footX - px * 1.8f, nucY), Size(px * 3.6f, px * 2.8f))
                    drawRect(accCol, Offset(footX - px * 1.1f, nucY + px * 0.5f), Size(px * 2.2f, px * 1.6f))
                    // Specular gelatinous sheen
                    drawRect(accCol, Offset(left + px * 2.2f, top + px * 2.5f), Size(px * 2.5f, px * 1.2f))
                }

                // 2. Spore Stalker (16x18 Hopper): Spotted fungal mushroom cap over segmented fibrous stalk
                "spore_stalker" -> {
                    // Stalk
                    val stalkW = ew * 0.52f
                    val stalkLeft = footX - stalkW * 0.5f
                    drawOutlinedBox(stalkLeft, top + eh * 0.44f, stalkW, eh * 0.56f, darkCol)
                    drawRect(secCol, Offset(stalkLeft + px, top + eh * 0.46f), Size(stalkW - px * 2f, eh * 0.48f))
                    // Broad Fungal Dome Cap
                    drawOutlinedBox(left, top + px, ew, eh * 0.48f, darkCol)
                    drawRect(secCol, Offset(left + px, top + px * 1.5f), Size(ew - px * 2f, eh * 0.38f))
                    drawRect(priCol, Offset(left + px * 2f, top + px), Size(ew - px * 4f, eh * 0.26f))
                    // Glowing Bioluminescent Spore Spots
                    drawRect(accCol, Offset(left + px * 2.2f, top + px * 2.2f), Size(px * 1.8f, px * 1.8f))
                    drawRect(accCol, Offset(left + ew - px * 4.2f, top + px * 2.6f), Size(px * 1.6f, px * 1.6f))
                    drawRect(creamCol, Offset(footX - px * 0.8f, top + px * 1.4f), Size(px * 1.6f, px * 1.4f))
                }

                // 3. Night Wraith (16x24 Flyer): Hooded spectral cowl with tattered fluttering hem & glowing lantern core
                "night_wraith" -> {
                    val sway = sin(enemy.animPhase * 2.2f) * px * 1.2f
                    // Upper Hood & Cloak
                    drawOutlinedBox(left + px, top, ew - px * 2f, eh * 0.68f, darkCol)
                    drawRect(secCol, Offset(left + px * 2f, top + px), Size(ew - px * 4f, eh * 0.55f))
                    drawRect(priCol, Offset(left + px * 3f, top + px), Size(ew - px * 6f, eh * 0.30f))
                    // Tattered spectral tail wisps
                    for (t in 0..2) {
                        val tx = left + px + t * (ew * 0.30f) + sway * (if (t == 1) -0.7f else 1f)
                        drawOutlinedBox(tx, top + eh * 0.65f, ew * 0.22f, eh * 0.32f, secCol)
                    }
                    // Inner Void Face & Spectral Lantern Core
                    val faceX = if (dir > 0f) left + ew * 0.42f else left + ew * 0.16f
                    drawRect(outlineCol, Offset(faceX, top + eh * 0.16f), Size(ew * 0.40f, eh * 0.24f))
                    drawRect(accCol, Offset(footX - px * 1.2f, top + eh * 0.48f), Size(px * 2.4f, px * 2.4f))
                    drawRect(specCol, Offset(footX - px * 0.5f, top + eh * 0.50f), Size(px * 1.0f, px * 1.0f))
                }

                // 4. Briar Beetle (18x13 Walker): Domed thorny carapace with forward cream mandibles & 6 skittering legs
                "briar_beetle" -> {
                    drawOutlinedBox(left, top + px * 2f, ew, eh - px * 3f, darkCol)
                    drawRect(secCol, Offset(left + px, top + px * 2.5f), Size(ew - px * 2f, eh - px * 4.5f))
                    drawRect(priCol, Offset(left + px * 2f, top + px * 2f), Size(ew - px * 4f, eh * 0.45f))
                    drawRect(accCol, Offset(left + ew * 0.3f, top + px * 2.2f), Size(ew * 0.4f, px * 1.5f))
                    // Thorny dorsal horn & forward cream mandibles
                    val hornX = if (dir > 0f) left + ew - px * 2.2f else left + px * 0.6f
                    drawOutlinedBox(hornX, top, px * 1.8f, px * 2.6f, creamCol)
                    val mandX = if (dir > 0f) left + ew else left - px * 2.0f
                    drawRect(creamCol, Offset(mandX, top + eh * 0.55f), Size(px * 2.0f, px * 1.6f))
                    // 3 Pairs of skittering legs
                    val legShift = sin(enemy.animPhase * 7f) * px
                    for (i in 0..2) {
                        val lx = left + (i + 0.5f) * (ew / 3f)
                        drawRect(outlineCol, Offset(lx, footY - px + (if (i % 2 == 0) legShift else -legShift)), Size(px * 1.5f, px * 2.2f))
                    }
                }

                // 5. Timber Fang (22x16 Walker): Lupine predator with pointed ears, snout, cream fangs, tail & 4 legs
                "timber_fang" -> {
                    // Torso
                    drawOutlinedBox(left + px * 2f, top + eh * 0.28f, ew - px * 4f, eh * 0.50f, darkCol)
                    drawRect(secCol, Offset(left + px * 3f, top + eh * 0.30f), Size(ew - px * 6f, eh * 0.40f))
                    drawRect(priCol, Offset(left + px * 3.5f, top + eh * 0.28f), Size(ew - px * 7f, eh * 0.22f))
                    // Lupine Head, Pointed Ears & Snout
                    val headX = if (dir > 0f) left + ew * 0.56f else left
                    drawOutlinedBox(headX, top + eh * 0.10f, ew * 0.42f, eh * 0.46f, secCol)
                    drawRect(priCol, Offset(headX + px, top + eh * 0.12f), Size(ew * 0.32f, eh * 0.22f))
                    // Ears
                    drawOutlinedBox(headX + px, top - px * 0.8f, px * 2.0f, px * 2.4f, darkCol)
                    // Cream Fangs
                    val fangX = if (dir > 0f) headX + ew * 0.34f else headX + px * 0.4f
                    drawRect(creamCol, Offset(fangX, top + eh * 0.52f), Size(px * 1.5f, px * 2.2f))
                    // Tail
                    val tailX = if (dir > 0f) left - px * 1.5f else left + ew - px * 1.5f
                    drawOutlinedBox(tailX, top + eh * 0.22f, px * 3.0f, px * 2.2f, secCol)
                    // 4 Animated Prowl Legs
                    val stride = sin(enemy.animPhase * 6.5f) * px * 1.4f
                    for (i in 0..3) {
                        val lx = left + px * 2.5f + i * ((ew - px * 6f) / 3f)
                        val ly = footY - eh * 0.24f + (if (i % 2 == 0) stride else -stride)
                        drawOutlinedBox(lx, ly, px * 1.8f, eh * 0.24f, darkCol)
                        drawRect(creamCol, Offset(lx, ly + eh * 0.18f), Size(px * 1.8f, px * 1.0f))
                    }
                }

                // 6. Dune Scorpion (20x14 Walker): Segmented arachnid with arched stinger tail & forward pincers
                "dune_scorpion" -> {
                    // Low Carapace
                    drawOutlinedBox(left + px * 2f, top + eh * 0.42f, ew - px * 4f, eh * 0.44f, darkCol)
                    drawRect(secCol, Offset(left + px * 3f, top + eh * 0.45f), Size(ew - px * 6f, eh * 0.34f))
                    drawRect(priCol, Offset(left + px * 4f, top + eh * 0.42f), Size(ew - px * 8f, eh * 0.20f))
                    // Arched Segmented Stinger Tail overhead
                    val tailBaseX = if (dir > 0f) left + px else left + ew - px * 3.5f
                    val stingerTipX = if (dir > 0f) left + ew * 0.45f else left + ew * 0.35f
                    drawOutlinedBox(tailBaseX, top + eh * 0.12f, px * 2.6f, eh * 0.34f, secCol)
                    drawOutlinedBox(
                        min(tailBaseX, stingerTipX),
                        top,
                        abs(stingerTipX - tailBaseX) + px * 2.5f,
                        px * 2.4f,
                        priCol
                    )
                    // Cream Barbed Stinger Tip & Forward Claws
                    drawRect(creamCol, Offset(stingerTipX, top + px * 0.4f), Size(px * 2.2f, px * 2.2f))
                    val clawX = if (dir > 0f) left + ew - px else left - px * 2.4f
                    drawOutlinedBox(clawX, top + eh * 0.46f, px * 3.2f, px * 2.4f, accCol)
                    drawRect(creamCol, Offset(clawX + (if (dir > 0f) px * 2.0f else 0f), top + eh * 0.48f), Size(px * 1.4f, px * 1.8f))
                    // Skittering arachnid legs
                    val legShift = sin(enemy.animPhase * 7.5f) * px
                    for (i in 0..3) {
                        val lx = left + px * 2.5f + i * ((ew - px * 5f) / 3f)
                        drawRect(outlineCol, Offset(lx, footY - px * 1.5f + (if (i % 2 == 0) legShift else -legShift)), Size(px * 1.4f, px * 2.2f))
                    }
                }

                // 7. Scarab Flyer (16x14 Flyer): Golden jewel beetle with open fluttering wings & cream mandibles
                "scarab_flyer" -> {
                    val wingFlap = sin(enemy.animPhase * 5.2f) * (eh * 0.26f)
                    // Translucent Wing Pair
                    drawOutlinedBox(left - px * 2.8f, top + eh * 0.18f + wingFlap, px * 3.6f, eh * 0.34f, accCol)
                    drawOutlinedBox(left + ew - px * 0.8f, top + eh * 0.18f - wingFlap, px * 3.6f, eh * 0.34f, accCol)
                    // Jewel Carapace
                    drawOutlinedBox(left + px, top + px * 1.5f, ew - px * 2f, eh - px * 3f, darkCol)
                    drawRect(secCol, Offset(left + px * 2f, top + px * 2.2f), Size(ew - px * 4f, eh - px * 4.5f))
                    drawRect(priCol, Offset(left + px * 2.5f, top + px * 2.0f), Size(ew - px * 5f, eh * 0.42f))
                    drawRect(accCol, Offset(footX - px * 1.4f, top + px * 2.5f), Size(px * 2.8f, px * 2.0f))
                    // Cream Mandibles
                    val mandX = if (dir > 0f) left + ew - px * 1.2f else left - px * 0.8f
                    drawRect(creamCol, Offset(mandX, top + eh * 0.56f), Size(px * 1.8f, px * 1.6f))
                }

                // 8. Cavern Bat (16x12 Flyer): Winged nocturnal mammal with large ears, membrane wings & fangs
                "cavern_bat" -> {
                    val wingFlap = sin(enemy.animPhase * 5.0f) * (eh * 0.34f)
                    // Leathery Wing Membranes
                    drawOutlinedBox(left - px * 3.2f, top + eh * 0.24f + wingFlap, px * 4.2f, eh * 0.42f, darkCol)
                    drawRect(secCol, Offset(left - px * 2.4f, top + eh * 0.28f + wingFlap), Size(px * 2.8f, eh * 0.28f))
                    drawOutlinedBox(left + ew - px, top + eh * 0.24f - wingFlap, px * 4.2f, eh * 0.42f, darkCol)
                    drawRect(secCol, Offset(left + ew - px * 0.4f, top + eh * 0.28f - wingFlap), Size(px * 2.8f, eh * 0.28f))
                    // Compact Torso & Pointed Ears
                    drawOutlinedBox(left + ew * 0.20f, top + eh * 0.20f, ew * 0.60f, eh * 0.66f, darkCol)
                    drawRect(secCol, Offset(left + ew * 0.26f, top + eh * 0.26f), Size(ew * 0.48f, eh * 0.52f))
                    drawRect(priCol, Offset(left + ew * 0.30f, top + eh * 0.26f), Size(ew * 0.40f, eh * 0.25f))
                    drawOutlinedBox(left + ew * 0.22f, top, px * 1.8f, px * 2.4f, secCol)
                    drawOutlinedBox(left + ew * 0.62f, top, px * 1.8f, px * 2.4f, secCol)
                    // Twin Cream Fangs
                    drawRect(creamCol, Offset(footX - px * 1.4f, top + eh * 0.66f), Size(px * 1.0f, px * 1.6f))
                    drawRect(creamCol, Offset(footX + px * 0.4f, top + eh * 0.66f), Size(px * 1.0f, px * 1.6f))
                }

                // 9. Granite Crawler (18x12 Walker): Craggy stone-armoredlithic bug with crystal dorsal ridge
                "granite_crawler" -> {
                    drawOutlinedBox(left, top + px * 2.5f, ew, eh - px * 3.5f, darkCol)
                    drawRect(secCol, Offset(left + px, top + px * 3.2f), Size(ew - px * 2f, eh - px * 5f))
                    drawRect(priCol, Offset(left + px * 2f, top + px * 2.8f), Size(ew - px * 4f, eh * 0.38f))
                    // Craggy dorsal stone spikes
                    drawOutlinedBox(left + ew * 0.22f, top + px * 0.4f, px * 2.4f, px * 2.4f, priCol)
                    drawOutlinedBox(left + ew * 0.55f, top, px * 2.6f, px * 2.8f, accCol)
                    // Lithic mandibles & legs
                    val legShift = sin(enemy.animPhase * 6.8f) * px
                    for (i in 0..2) {
                        val lx = left + (i + 0.4f) * (ew / 3f)
                        drawRect(outlineCol, Offset(lx, footY - px + (if (i % 2 == 0) legShift else -legShift)), Size(px * 1.8f, px * 2.0f))
                    }
                }

                // 10. Quartz Sentinel (18x22 Flyer): Faceted diamond core with orbiting shards (pull inward 1px in WINDUP)
                "quartz_sentinel" -> {
                    val coreW = ew * 0.56f
                    val coreH = eh * 0.68f
                    val coreLeft = footX - coreW * 0.5f
                    val coreTop = top + eh * 0.16f
                    // Central Faceted Crystal Core
                    drawOutlinedBox(coreLeft, coreTop, coreW, coreH, darkCol)
                    drawRect(secCol, Offset(coreLeft + px, coreTop + px), Size(coreW - px * 2f, coreH - px * 2f))
                    drawRect(priCol, Offset(coreLeft + px * 1.5f, coreTop + px * 1.5f), Size(coreW - px * 3f, coreH * 0.52f))
                    drawRect(accCol, Offset(footX - px * 1.4f, coreTop + coreH * 0.32f), Size(px * 2.8f, px * 3.6f))
                    drawRect(specCol, Offset(footX - px * 0.5f, coreTop + coreH * 0.38f), Size(px * 1.1f, px * 1.1f))

                    // Section 7.3 Rule 5C: Orbiting crystal shards pull inward by 1 px during WINDUP
                    val pullInPx = if (enemy.phase == EnemyMovementPhase.WINDUP) px * 1.0f else 0f
                    val orbitRx = (ew * 0.50f - pullInPx).coerceAtLeast(px * 2f)
                    val orbitRy = (eh * 0.36f - pullInPx).coerceAtLeast(px * 2f)
                    for (s in 0..3) {
                        val ang = enemy.animPhase * 1.8f + s * (PI.toFloat() * 0.5f)
                        val sx = footX + cos(ang) * orbitRx - px * 1.4f
                        val sy = (top + eh * 0.50f) + sin(ang) * orbitRy - px * 1.8f
                        drawOutlinedBox(sx, sy, px * 2.8f, px * 3.6f, priCol)
                        drawRect(accCol, Offset(sx + px * 0.5f, sy + px * 0.5f), Size(px * 1.4f, px * 1.8f))
                    }
                }

                // 11. Abyssal Floater (18x20 Flyer): Bioluminescent medusa bell with trailing tentacles
                "abyssal_floater" -> {
                    // Pulsing Medusa Umbrella Bell
                    val bellH = eh * 0.54f
                    drawOutlinedBox(left, top, ew, bellH, darkCol)
                    drawRect(secCol, Offset(left + px, top + px), Size(ew - px * 2f, bellH - px * 2f))
                    drawRect(priCol, Offset(left + px * 2f, top + px), Size(ew - px * 4f, bellH * 0.56f))
                    drawRect(accCol, Offset(left + ew * 0.26f, top + px * 1.5f), Size(ew * 0.48f, px * 2.2f))
                    // 4 Trailing Bioluminescent Tentacles
                    for (t in 0..3) {
                        val sway = sin(enemy.animPhase * 3.2f + t * 1.2f) * px * 1.3f
                        val tx = left + px * 2f + t * ((ew - px * 5f) / 3f) + sway
                        val ty = top + bellH
                        val th = eh * (if (t == 1 || t == 2) 0.44f else 0.34f)
                        drawOutlinedBox(tx, ty, px * 1.6f, th, secCol)
                        drawRect(accCol, Offset(tx + px * 0.3f, ty + th * 0.5f), Size(px * 1.0f, px * 1.8f))
                    }
                }

                // 12. Magma Imp (16x18 Flyer): Fiery horned devil flyer with bat wings & ember tail
                "magma_imp" -> {
                    val wingFlap = sin(enemy.animPhase * 4.8f) * (eh * 0.25f)
                    // Fiery Wings
                    drawOutlinedBox(left - px * 2.6f, top + eh * 0.25f + wingFlap, px * 3.2f, eh * 0.34f, secCol)
                    drawOutlinedBox(left + ew - px * 0.6f, top + eh * 0.25f - wingFlap, px * 3.2f, eh * 0.34f, secCol)
                    // Imp Body & Head
                    drawOutlinedBox(left + px * 1.5f, top + px * 2.2f, ew - px * 3f, eh - px * 3.5f, darkCol)
                    drawRect(secCol, Offset(left + px * 2.5f, top + px * 3.0f), Size(ew - px * 5f, eh - px * 5.2f))
                    drawRect(priCol, Offset(left + px * 3.0f, top + px * 2.8f), Size(ew - px * 6f, eh * 0.42f))
                    // Twin Curved Cream Horns
                    drawOutlinedBox(left + px * 1.8f, top, px * 1.8f, px * 2.6f, creamCol)
                    drawOutlinedBox(left + ew - px * 3.6f, top, px * 1.8f, px * 2.6f, creamCol)
                    // Glowing Ember Heart
                    drawRect(accCol, Offset(footX - px * 1.5f, top + eh * 0.52f), Size(px * 3.0f, px * 2.4f))
                }

                // 13. Basalt Brute (24x28 Walker): Towering tectonic golem with horned shoulders & glowing magma fissures
                "basalt_brute" -> {
                    // Massive Basalt Torso & Shoulder Plates
                    drawOutlinedBox(left, top + eh * 0.14f, ew, eh * 0.62f, darkCol)
                    drawRect(secCol, Offset(left + px * 1.5f, top + eh * 0.18f), Size(ew - px * 3f, eh * 0.52f))
                    drawRect(priCol, Offset(left + px * 2.5f, top + eh * 0.16f), Size(ew - px * 5f, eh * 0.25f))
                    // Armored Head & Cream Tectonic Shoulder Horns
                    drawOutlinedBox(footX - ew * 0.26f, top + px, ew * 0.52f, eh * 0.22f, secCol)
                    drawOutlinedBox(left - px * 0.5f, top, px * 2.6f, px * 3.8f, creamCol)
                    drawOutlinedBox(left + ew - px * 2.1f, top, px * 2.6f, px * 3.8f, creamCol)
                    // Glowing Molten Magma Chest Fissures (Stop 4 Accent)
                    drawRect(accCol, Offset(footX - ew * 0.22f, top + eh * 0.36f), Size(ew * 0.44f, px * 2.0f))
                    drawRect(accCol, Offset(footX - px * 1.2f, top + eh * 0.28f), Size(px * 2.4f, eh * 0.26f))
                    // Heavy Pillar Legs
                    val stompShift = sin(enemy.animPhase * 4.5f) * px
                    drawOutlinedBox(left + px * 2f, footY - eh * 0.26f + stompShift, ew * 0.30f, eh * 0.26f, darkCol)
                    drawOutlinedBox(left + ew - px * 2f - ew * 0.30f, footY - eh * 0.26f - stompShift, ew * 0.30f, eh * 0.26f, darkCol)
                }

                // Fallback generic 4-stop shaded sprite
                else -> {
                    drawOutlinedBox(left, top, ew, eh, darkCol)
                    drawRect(secCol, Offset(left + px, top + px), Size(ew - px * 2f, eh - px * 3f))
                    drawRect(priCol, Offset(left + px * 2f, top + px), Size(ew - px * 4f, eh * 0.55f))
                    drawRect(accCol, Offset(left + ew * 0.25f, top + px * 1.5f), Size(ew * 0.5f, px * 2f))
                }
            }

            // Universal Eye & 1x1 Specular Pinpoint (#FFFDF7)
            val eyeX = if (enemy.facing >= 0) left + ew * 0.64f else left + ew * 0.20f
            val eyeY = when (enemy.archetypeId) {
                "spore_stalker" -> top + eh * 0.54f
                "basalt_brute" -> top + eh * 0.10f
                "dune_scorpion" -> top + eh * 0.48f
                else -> top + eh * 0.30f
            }
            drawRect(
                color = outlineCol,
                topLeft = Offset(eyeX, eyeY),
                size = Size(px * 2.2f, px * 2.2f)
            )
            drawRect(
                color = accCol,
                topLeft = Offset(eyeX + px * 0.3f, eyeY + px * 0.3f),
                size = Size(px * 1.5f, px * 1.5f)
            )
            drawRect(
                color = specCol,
                topLeft = Offset(eyeX + px * 0.4f, eyeY + px * 0.4f),
                size = Size(px * 1.0f, px * 1.0f)
            )
        }

        // Section 2.3: Enemy Health Bar: width = max(18, enemy.width) px, height = 3 px (+1px #14181F border)
        if (enemy.hp < enemy.maxHp) {
            val barWorldW = max(18f, enemy.width)
            val barW = barWorldW * scale
            val barH = 3f * scale
            val borderPx = 1f * scale
            val barX = footX - barW * 0.5f
            val barY = (enemy.y - 6f - camY) * scale
            val hpRatio = (enemy.hp.toFloat() / enemy.maxHp.toFloat()).coerceIn(0f, 1f)

            drawRect(
                color = outlineCol,
                topLeft = Offset(barX - borderPx, barY - borderPx),
                size = Size(barW + borderPx * 2f, barH + borderPx * 2f)
            )
            drawRect(
                color = Color(0xFF27171A),
                topLeft = Offset(barX, barY),
                size = Size(barW, barH)
            )
            drawRect(
                color = Color(0xFFEF4444),
                topLeft = Offset(barX, barY),
                size = Size(barW * hpRatio, barH)
            )
        }
    }
}
