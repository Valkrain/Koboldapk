package com.terraforge.excavation.engine

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.terraforge.excavation.data.FurnitureRegistry
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.model.*
import kotlin.math.*

/**
 * Dirty-Tracked 16x16-Tile Chunk Bitmap Cache + High-Resolution Per-2x2-Sub-Pixel GPU Lightmap + Section 8.3 Enemy Pixel-Art Renderer.
 * - Chunks bake pure unlit 1.0f albedo and ONLY rebuild when geometry changes (`geometryDirtyChunks`).
 * - Per-2x2-sub-pixel volumetric lighting, carved-edge rim highlights, day/night solar attenuation, and colored light tint
 *   are rendered at 60 FPS via a single high-res (`8x8` texels per tile) `BlendMode.Modulate` GPU lightmap pass.
 */
object ChunkRenderer {
    private val chunkUnlitPixels = arrayOfNulls<IntArray>(CHUNKS_X * CHUNKS_Y)
    private val chunkBitmaps = arrayOfNulls<ImageBitmap>(CHUNKS_X * CHUNKS_Y)
    private val chunkBackingBitmaps = arrayOfNulls<Bitmap>(CHUNKS_X * CHUNKS_Y)
    private val litChunkScratchPixels = IntArray(CHUNK_SIZE_PX * CHUNK_SIZE_PX)
    private var tilesetPixels: IntArray? = null
    private var tilesetW: Int = 144
    private var tilesetH: Int = 80
    private var lastRenderedSeed: Int = -1

    // Precomputed 256-entry fixed-point (0..256) gamma LUT for light.coerceIn(0.06f, 1.0f).pow(0.85f)
    private val LIGHT_GAMMA_LUT = IntArray(256) { i ->
        val norm = (i / 255f).coerceIn(0.06f, 1.0f)
        (norm.pow(0.85f) * 256f).roundToInt().coerceIn(0, 256)
    }

    fun clearAllCaches() {
        chunkUnlitPixels.fill(null)
        chunkBitmaps.fill(null)
        chunkBackingBitmaps.fill(null)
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

    /**
     * Preloads the tileset on a background thread and marks chunks dirty so the UI RenderThread
     * uploads every chunk texture cleanly on its own HWUI context without cross-thread stale SkImages.
     */
    @Synchronized
    fun prewarmVisibleChunks(
        context: Context,
        world: WorldBuffers,
        centerTx: Int,
        centerTy: Int,
        radiusChunksX: Int = 2,
        radiusChunksY: Int = 2
    ) {
        ensureTilesetLoaded(context)
        chunkUnlitPixels.fill(null)
        chunkBitmaps.fill(null)
        world.markAllChunksDirty()
        lastRenderedSeed = world.seed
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
            chunkUnlitPixels.fill(null)
            chunkBitmaps.fill(null)
            world.markAllChunksDirty()
            lastRenderedSeed = world.seed
        }

        // Include a 1-chunk margin around the viewport so no tree top, branch, or terrain edge is ever clipped
        val minCx = ((minTx / CHUNK_SIZE_TILES) - 1).coerceIn(0, CHUNKS_X - 1)
        val maxCx = ((maxTx / CHUNK_SIZE_TILES) + 1).coerceIn(0, CHUNKS_X - 1)
        val minCy = ((minTy / CHUNK_SIZE_TILES) - 1).coerceIn(0, CHUNKS_Y - 1)
        val maxCy = ((maxTy / CHUNK_SIZE_TILES) + 1).coerceIn(0, CHUNKS_Y - 1)
        val curSunB = world.currentSunBrightness

        for (cy in minCy..maxCy) {
            val worldChunkY = cy * CHUNK_SIZE_PX
            val screenY = ((worldChunkY - camY) * scale).roundToInt()
            val nextScreenY = (((worldChunkY + CHUNK_SIZE_PX) - camY) * scale).roundToInt()
            if (nextScreenY < -64 || screenY > size.height.roundToInt() + 64) continue

            for (cx in minCx..maxCx) {
                val worldChunkX = cx * CHUNK_SIZE_PX
                val screenX = ((worldChunkX - camX) * scale).roundToInt()
                val nextScreenX = (((worldChunkX + CHUNK_SIZE_PX) - camX) * scale).roundToInt()
                if (nextScreenX < -64 || screenX > size.width.roundToInt() + 64) continue

                val cIdx = cy * CHUNKS_X + cx
                var unlit = chunkUnlitPixels[cIdx]
                val isGeomDirty = world.geometryDirtyChunks[cIdx]
                if (unlit == null || isGeomDirty) {
                    unlit = buildChunkUnlitPixels(context, world, cx, cy, cIdx)
                    chunkUnlitPixels[cIdx] = unlit
                    world.geometryDirtyChunks[cIdx] = false
                    world.dirtyChunks[cIdx] = true
                }

                var img = chunkBitmaps[cIdx]
                val sunDiff = abs(world.chunkBakedSunBrightness[cIdx] - curSunB)
                if (img == null || world.dirtyChunks[cIdx] || sunDiff >= 0.008f) {
                    img = buildLitChunkImageBitmap(world, cx, cy, cIdx, unlit)
                    chunkBitmaps[cIdx] = img
                    world.dirtyChunks[cIdx] = false
                    world.chunkBakedSunBrightness[cIdx] = curSunB
                }

                drawImage(
                    image = img,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(CHUNK_SIZE_PX, CHUNK_SIZE_PX),
                    dstOffset = IntOffset(screenX, screenY),
                    dstSize = IntSize(max(1, nextScreenX - screenX), max(1, nextScreenY - screenY)),
                    filterQuality = FilterQuality.None
                )
            }
        }
    }

    private fun isFullOpaqueBlockOccludingWall(world: WorldBuffers, idx: Int, blockId: BlockId): Boolean {
        if (blockId == BlockId.AIR || world.destroyedPixelCounts[idx] > 0) return false
        return when (blockId) {
            BlockId.GLASS,
            BlockId.TORCH,
            BlockId.PORTAL_MONOLITH,
            BlockId.PORTAL_RIFT,
            BlockId.TREE_SAPLING,
            BlockId.WOOD,
            BlockId.LEAVES,
            BlockId.BERRY_BUSH,
            BlockId.CACTUS,
            BlockId.WORKBENCH,
            BlockId.WOOD_PLATFORM,
            BlockId.FURNACE,
            BlockId.ANVIL,
            BlockId.RUNIC_FORGE,
            BlockId.BOSS_ALTAR -> false
            else -> !FurnitureRegistry.isFurnitureBlockId(blockId)
        }
    }

    private fun shadeStaticFactor(argb: Int, factor256: Int): Int {
        val r = (((argb ushr 16) and 0xFF) * factor256) shr 8
        val g = (((argb ushr 8) and 0xFF) * factor256) shr 8
        val b = ((argb and 0xFF) * factor256) shr 8
        return (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    }

    private val scratchPixels = IntArray(CHUNK_SIZE_PX * CHUNK_SIZE_PX)

    private fun buildChunkUnlitPixels(
        context: Context,
        world: WorldBuffers,
        cx: Int,
        cy: Int,
        cIdx: Int
    ): IntArray {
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
                val blockId = BlockId.fromInt(world.blocks[idx])
                val fMeta = world.floraMeta[idx]
                val species = fMeta and 0x03

                // 1. Background Wall (Static recessed depth 0.78f / 0.72f)
                val wallId = WallId.fromInt(world.walls[idx])
                if (wallId != WallId.NONE && !isFullOpaqueBlockOccludingWall(world, idx, blockId)) {
                    val wallPrimary = shadeStaticFactor(wallId.colorHex.toInt(), 200) // ~0.78f
                    val wallBorder = shadeStaticFactor(wallId.borderHex.toInt(), 184) // ~0.72f
                    for (py in 0 until TILE_SIZE) {
                        val rowOffset = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                        val isPlankSeam = wallId.isPlayerRoomWall && (py % 4 == 0)
                        for (px in 0 until TILE_SIZE) {
                            val isMortar = isPlankSeam ||
                                ((px + (py / 4) * 5) % 8 == 0 && py % 4 == 1) ||
                                ((tx + ty + px + py) % 7 == 0)
                            scratchPixels[rowOffset + px] = if (isMortar) wallBorder else wallPrimary
                        }
                    }
                }

                // 2. Foreground Block / Organic Flora / Furniture / Dual-Layer Sand Overlays (Pure unlit 1.0f albedo)
                if (blockId != BlockId.AIR) {
                    if (blockId == BlockId.BEDROCK) {
                        for (py in 0 until TILE_SIZE) {
                            val rowOffset = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                            for (px in 0 until TILE_SIZE) {
                                scratchPixels[rowOffset + px] = 0xFF000000.toInt()
                            }
                        }
                    } else {
                        val blockMeta = GameRegistry.BLOCK_REGISTRY[blockId]
                        if (blockMeta != null) {
                            val isCraftedPlaced = blockId != BlockId.SAND &&
                                blockId != BlockId.CACTUS &&
                                blockId != BlockId.LEAVES &&
                                blockId != BlockId.BERRY_BUSH &&
                                ((fMeta and WorldEngine.PLAYER_PLACED_BIT) != 0 ||
                                    blockId == BlockId.WOOD_PLANK ||
                                    blockId == BlockId.STONE_BRICK ||
                                    blockId == BlockId.GLASS)

                            if (FurnitureRegistry.isFurnitureBlockId(blockId) ||
                                blockId == BlockId.WORKBENCH ||
                                blockId == BlockId.WOOD_PLATFORM ||
                                blockId == BlockId.FURNACE ||
                                blockId == BlockId.ANVIL ||
                                blockId == BlockId.RUNIC_FORGE ||
                                blockId == BlockId.BOSS_ALTAR
                            ) {
                                val drew = FurnitureAtlasRenderer.rasterizeFurnitureOrPlatformToChunk(
                                    context = context,
                                    scratchPixels = scratchPixels,
                                    world = world,
                                    tx = tx,
                                    ty = ty,
                                    tileIdx = idx,
                                    blockId = blockId,
                                    tilePixelLeft = tilePixelLeft,
                                    tilePixelTop = tilePixelTop
                                ) { argb, _, _ ->
                                    (0xFF shl 24) or (argb and 0x00FFFFFF)
                                }
                                if (!drew) {
                                    rasterizePropToChunk(
                                        context = context,
                                        blockId = blockId,
                                        species = species,
                                        floraMeta = fMeta,
                                        tilePixelLeft = tilePixelLeft,
                                        tilePixelTop = tilePixelTop
                                    )
                                }
                            } else if (blockId == BlockId.TORCH) {
                                rasterizeTorchToChunk(tilePixelLeft, tilePixelTop)
                            } else if (blockId == BlockId.PORTAL_MONOLITH) {
                                rasterizePortalMonolithToChunk(
                                    world = world,
                                    tx = tx,
                                    ty = ty,
                                    floraMeta = fMeta,
                                    tilePixelLeft = tilePixelLeft,
                                    tilePixelTop = tilePixelTop
                                )
                            } else if (blockId == BlockId.PORTAL_RIFT) {
                                rasterizePortalRiftToChunk(
                                    floraMeta = fMeta,
                                    tilePixelLeft = tilePixelLeft,
                                    tilePixelTop = tilePixelTop
                                )
                            } else if (blockId == BlockId.TREE_SAPLING) {
                                rasterizeSaplingToChunk(tilePixelLeft, tilePixelTop, species)
                            } else if (isCraftedPlaced) {
                                rasterizeCraftedBlockToChunk(
                                    world = world,
                                    idx = idx,
                                    tx = tx,
                                    blockId = blockId,
                                    species = species,
                                    tilePixelLeft = tilePixelLeft,
                                    tilePixelTop = tilePixelTop
                                )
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
                                    tilePixelTop = tilePixelTop
                                )
                            }
                        }
                    }
                } else {
                    val drewBeam = FurnitureAtlasRenderer.rasterizeAutoPlatformBeamToChunk(
                        context = context,
                        scratchPixels = scratchPixels,
                        world = world,
                        tx = tx,
                        ty = ty,
                        tilePixelLeft = tilePixelLeft,
                        tilePixelTop = tilePixelTop
                    ) { argb, _, _ ->
                        (0xFF shl 24) or (argb and 0x00FFFFFF)
                    }
                    if (!drewBeam && ty + 1 < h) {
                        rasterizeBiomeGroundFlora(
                            world = world,
                            idx = idx,
                            tx = tx,
                            ty = ty,
                            tilePixelLeft = tilePixelLeft,
                            tilePixelTop = tilePixelTop
                        )
                    }
                }
            }
        }

        val unlitOut = chunkUnlitPixels[cIdx] ?: IntArray(CHUNK_SIZE_PX * CHUNK_SIZE_PX)
        System.arraycopy(scratchPixels, 0, unlitOut, 0, CHUNK_SIZE_PX * CHUNK_SIZE_PX)
        return unlitOut
    }

    /**
     * Modulates cached unlit 256x256 chunk pixels by the world's per-2x2-sub-pixel volumetric light
     * and day/night RGB color temperature, preserving 100% transparency (`alpha == 0`) on empty sky/air
     * pixels so no offscreen `saveLayer` or `BlendMode.Modulate` pass is ever required.
     */
    private fun buildLitChunkImageBitmap(
        world: WorldBuffers,
        cx: Int,
        cy: Int,
        cIdx: Int,
        unlitPixels: IntArray
    ): ImageBitmap {
        val startTx = cx * CHUNK_SIZE_TILES
        val startTy = cy * CHUNK_SIZE_TILES
        val w = world.width
        val h = world.height

        for (localTy in 0 until CHUNK_SIZE_TILES) {
            val ty = startTy + localTy
            val tilePixelTop = localTy * TILE_SIZE
            if (ty >= h) {
                for (py in 0 until TILE_SIZE) {
                    val rOff = (tilePixelTop + py) * CHUNK_SIZE_PX
                    for (px in 0 until CHUNK_SIZE_PX) {
                        litChunkScratchPixels[rOff + px] = 0
                    }
                }
                continue
            }

            for (localTx in 0 until CHUNK_SIZE_TILES) {
                val tx = startTx + localTx
                val tilePixelLeft = localTx * TILE_SIZE
                if (tx >= w) {
                    for (py in 0 until TILE_SIZE) {
                        val rOff = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                        for (px in 0 until TILE_SIZE) {
                            litChunkScratchPixels[rOff + px] = 0
                        }
                    }
                    continue
                }

                val idx = ty * w + tx
                val blockId = BlockId.fromInt(world.blocks[idx])
                if (blockId == BlockId.TORCH || blockId == BlockId.PORTAL_RIFT || blockId == BlockId.BEDROCK) {
                    for (py in 0 until TILE_SIZE) {
                        val rOff = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                        for (px in 0 until TILE_SIZE) {
                            litChunkScratchPixels[rOff + px] = unlitPixels[rOff + px]
                        }
                    }
                    continue
                }

                val tintRgb = world.getEffectiveTileTintRgb(idx, tx, ty)
                val tr256 = 184 + ((((tintRgb ushr 16) and 0xFF) * 72) shr 8)
                val tg256 = 184 + ((((tintRgb ushr 8) and 0xFF) * 72) shr 8)
                val tb256 = 184 + (((tintRgb and 0xFF) * 72) shr 8)

                val rowBase = idx * PIXELS_PER_BLOCK_SIDE
                val hasDestroyed = world.destroyedPixelCounts[idx] > 0
                val isCanopyEmbeddedWood = blockId == BlockId.WOOD && isWoodTileCanopyEmbedded(world, tx, ty)
                val isEdgeTile = blockId != BlockId.AIR && (
                    hasDestroyed ||
                        isTileEdgeExposedToAir(world, blockId, tx, ty - 1) ||
                        isTileEdgeExposedToAir(world, blockId, tx, ty + 1, isBottomDirection = true) ||
                        isTileEdgeExposedToAir(world, blockId, tx - 1, ty) ||
                        isTileEdgeExposedToAir(world, blockId, tx + 1, ty)
                    )

                for (subY in 0 until PIXELS_PER_BLOCK_SIDE) {
                    val destroyedMask = world.pixelRows[rowBase + subY]
                    val sandMask = world.sandOverlayRows[rowBase + subY]
                    val py0 = tilePixelTop + (subY shl 1)
                    val row0 = py0 * CHUNK_SIZE_PX + tilePixelLeft
                    val row1 = row0 + CHUNK_SIZE_PX

                    for (subX in 0 until PIXELS_PER_BLOCK_SIDE) {
                        val px0 = subX shl 1
                        val u00 = unlitPixels[row0 + px0]
                        val u01 = unlitPixels[row0 + px0 + 1]
                        val u10 = unlitPixels[row1 + px0]
                        val u11 = unlitPixels[row1 + px0 + 1]
                        if (u00 == 0 && u01 == 0 && u10 == 0 && u11 == 0) {
                            litChunkScratchPixels[row0 + px0] = 0
                            litChunkScratchPixels[row0 + px0 + 1] = 0
                            litChunkScratchPixels[row1 + px0] = 0
                            litChunkScratchPixels[row1 + px0 + 1] = 0
                            continue
                        }

                        val bit = 1 shl subX
                        val isSubEmpty = blockId != BlockId.AIR &&
                            (destroyedMask and bit) != 0 &&
                            (sandMask and bit) == 0 &&
                            !isCanopyEmbeddedWood

                        var subLight = world.getSubPixelLightFloat(idx, subX, subY)
                        if (blockId == BlockId.PORTAL_MONOLITH && subLight < 0.18f) {
                            subLight = 0.18f
                        } else if (isEdgeTile && !isSubEmpty && subLight > 0.35f) {
                            val isBoundaryOrCarved = subX == 0 || subX == 7 || subY == 0 || subY == 7 || hasDestroyed
                            if (isBoundaryOrCarved) {
                                subLight = (subLight * 1.12f).coerceAtMost(1.0f)
                            }
                        }

                        val lutIdx = (subLight * 255f).toInt().coerceIn(0, 255)
                        val l256 = LIGHT_GAMMA_LUT[lutIdx]
                        val mulR = (l256 * tr256) shr 8
                        val mulG = (l256 * tg256) shr 8
                        val mulB = (l256 * tb256) shr 8

                        fun modPx(argb: Int): Int {
                            if (argb == 0) return 0
                            val r = (((argb ushr 16) and 0xFF) * mulR) shr 8
                            val g = (((argb ushr 8) and 0xFF) * mulG) shr 8
                            val b = ((argb and 0xFF) * mulB) shr 8
                            return (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
                        }

                        litChunkScratchPixels[row0 + px0] = modPx(u00)
                        litChunkScratchPixels[row0 + px0 + 1] = modPx(u01)
                        litChunkScratchPixels[row1 + px0] = modPx(u10)
                        litChunkScratchPixels[row1 + px0 + 1] = modPx(u11)
                    }
                }
            }
        }

        var bmp = chunkBackingBitmaps[cIdx]
        if (bmp == null) {
            bmp = Bitmap.createBitmap(CHUNK_SIZE_PX, CHUNK_SIZE_PX, Bitmap.Config.ARGB_8888)
            chunkBackingBitmaps[cIdx] = bmp
        }
        bmp.setPixels(litChunkScratchPixels, 0, CHUNK_SIZE_PX, 0, 0, CHUNK_SIZE_PX, CHUNK_SIZE_PX)
        bmp.prepareToDraw()
        val img = bmp.asImageBitmap()
        chunkBitmaps[cIdx] = img
        return img
    }

    private fun isTileEdgeExposedToAir(
        world: WorldBuffers,
        selfId: BlockId,
        ntx: Int,
        nty: Int,
        isBottomDirection: Boolean = false
    ): Boolean {
        if (ntx !in 0 until world.width || nty !in 0 until world.height) return false
        val nIdx = nty * world.width + ntx
        val nId = BlockId.fromInt(world.blocks[nIdx])
        val isOpenDoor = nId == BlockId.DOOR && (world.floraMeta[nIdx] and WorldEngine.DOOR_OPEN_BIT) != 0
        val isNeighborSolid = (GameRegistry.BLOCK_REGISTRY[nId]?.solid == true) && !isOpenDoor
        return when (selfId) {
            BlockId.LEAVES -> nId != BlockId.LEAVES && nId != BlockId.BERRY_BUSH && nId != BlockId.WOOD
            BlockId.BERRY_BUSH -> nId != BlockId.LEAVES && nId != BlockId.BERRY_BUSH
            BlockId.WOOD -> {
                if (isBottomDirection && isNeighborSolid) false
                else nId != BlockId.WOOD && nId != BlockId.LEAVES
            }
            BlockId.CACTUS -> {
                if (isBottomDirection && (nId == BlockId.SAND || nId == BlockId.SANDSTONE)) false
                else nId != BlockId.CACTUS
            }
            else -> !isNeighborSolid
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
        // Canopy-embedded sculpted WOOD limb tiles fill their background sub-pixels with foliage, so they are not open air
        if ((selfId == BlockId.LEAVES || selfId == BlockId.WOOD) &&
            nId == BlockId.WOOD &&
            isWoodTileCanopyEmbedded(world, ntx, nty)
        ) {
            return false
        }
        val bit = 1 shl subX
        val isDestroyed = (world.pixelRows[nIdx * PIXELS_PER_BLOCK_SIDE + subY] and bit) != 0
        if (!isDestroyed) return false
        val hasSand = (world.sandOverlayRows[nIdx * PIXELS_PER_BLOCK_SIDE + subY] and bit) != 0
        return !hasSand
    }

    private fun isWoodTileCanopyEmbedded(world: WorldBuffers, tx: Int, ty: Int): Boolean {
        val w = world.width
        val h = world.height
        if (tx !in 1 until (w - 1) || ty !in 1 until (h - 1)) return false
        val idx = ty * w + tx
        if ((world.floraMeta[idx] and WorldEngine.TREE_ATTACHMENT_BIT) == 0) return false
        val upId = BlockId.fromInt(world.blocks[(ty - 1) * w + tx])
        val downId = BlockId.fromInt(world.blocks[(ty + 1) * w + tx])
        val leftId = BlockId.fromInt(world.blocks[ty * w + (tx - 1)])
        val rightId = BlockId.fromInt(world.blocks[ty * w + (tx + 1)])
        var leafCount = 0
        if (upId == BlockId.LEAVES) leafCount++
        if (downId == BlockId.LEAVES) leafCount++
        if (leftId == BlockId.LEAVES) leafCount++
        if (rightId == BlockId.LEAVES) leafCount++
        return leafCount >= 2 || (upId == BlockId.LEAVES && (leftId == BlockId.WOOD || rightId == BlockId.WOOD || downId == BlockId.WOOD))
    }

    private fun computeAdjacentWoodEdgeCenterPx(
        world: WorldBuffers,
        ntx: Int,
        nty: Int,
        edgeType: Int // 0 = top row of neighbor below, 1 = right col of neighbor left, 2 = left col of neighbor right
    ): Int {
        if (ntx !in 0 until world.width || nty !in 0 until world.height) return -1
        val nIdx = nty * world.width + ntx
        if (BlockId.fromInt(world.blocks[nIdx]) != BlockId.WOOD) return -1
        if ((world.floraMeta[nIdx] and WorldEngine.PLAYER_PLACED_BIT) != 0) return -1
        val nRowBase = nIdx * PIXELS_PER_BLOCK_SIDE
        var sumCoord = 0
        var count = 0
        when (edgeType) {
            0 -> {
                val topRowMask = world.pixelRows[nRowBase]
                for (sx in 0 until PIXELS_PER_BLOCK_SIDE) {
                    if ((topRowMask and (1 shl sx)) == 0) {
                        sumCoord += sx * 2 + 1
                        count++
                    }
                }
            }
            1 -> {
                for (sy in 0 until PIXELS_PER_BLOCK_SIDE) {
                    if ((world.pixelRows[nRowBase + sy] and (1 shl 7)) == 0) {
                        sumCoord += sy * 2 + 1
                        count++
                    }
                }
            }
            2 -> {
                for (sy in 0 until PIXELS_PER_BLOCK_SIDE) {
                    if ((world.pixelRows[nRowBase + sy] and 1) == 0) {
                        sumCoord += sy * 2 + 1
                        count++
                    }
                }
            }
        }
        return if (count > 0) (sumCoord / count).coerceIn(2, 13) else -1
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
        tilePixelTop: Int
    ) {
        val (primaryHex, secondaryHex, accentHex) = resolveBlockPalette3(blockId, species, blockMeta)
        val rawPrimary = (0xFF shl 24) or (primaryHex.toInt() and 0x00FFFFFF)
        val rawSecondary = (0xFF shl 24) or (secondaryHex.toInt() and 0x00FFFFFF)
        val rawAccent = (0xFF shl 24) or (accentHex.toInt() and 0x00FFFFFF)
        val rawOutline = 0xFF14181F.toInt()

        val rawSandPrimary = 0xFFEAB308.toInt()
        val rawSandAccent = 0xFFFEF08A.toInt()
        val rawBerryRuby = 0xFFE11D48.toInt()
        val rawBerrySpec = 0xFFFFF1F2.toInt()

        // If this is a sculpted WOOD limb/fork embedded inside the leaf canopy, backfill non-wood sub-pixels with canopy leaves
        val isCanopyEmbeddedWood = blockId == BlockId.WOOD && isWoodTileCanopyEmbedded(world, tx, ty)
        val leavesMeta = GameRegistry.BLOCK_REGISTRY[BlockId.LEAVES]
        val (leafPrimHex, leafSecHex, leafAccHex) = if (isCanopyEmbeddedWood && leavesMeta != null) {
            resolveBlockPalette3(BlockId.LEAVES, species, leavesMeta)
        } else {
            Triple(0L, 0L, 0L)
        }
        val rawLeafPrimary = (0xFF shl 24) or (leafPrimHex.toInt() and 0x00FFFFFF)
        val rawLeafSecondary = (0xFF shl 24) or (leafSecHex.toInt() and 0x00FFFFFF)
        val rawLeafAccent = (0xFF shl 24) or (leafAccHex.toInt() and 0x00FFFFFF)

        // If this is a LEAVES tile touching the end of a trunk or limb, compute terminating branch entry centers
        val bottomWoodCenterPx = if (blockId == BlockId.LEAVES) computeAdjacentWoodEdgeCenterPx(world, tx, ty + 1, 0) else -1
        val leftWoodCenterPy = if (blockId == BlockId.LEAVES) computeAdjacentWoodEdgeCenterPx(world, tx - 1, ty, 1) else -1
        val rightWoodCenterPy = if (blockId == BlockId.LEAVES) computeAdjacentWoodEdgeCenterPx(world, tx + 1, ty, 2) else -1
        val hasTerminatingBranches = bottomWoodCenterPx >= 0 || leftWoodCenterPy >= 0 || rightWoodCenterPy >= 0
        val woodMeta = if (hasTerminatingBranches) GameRegistry.BLOCK_REGISTRY[BlockId.WOOD] else null
        val (woodPrimHex, woodSecHex, woodAccHex) = if (hasTerminatingBranches && woodMeta != null) {
            resolveBlockPalette3(BlockId.WOOD, species, woodMeta)
        } else {
            Triple(0L, 0L, 0L)
        }
        val rawWoodPrimary = (0xFF shl 24) or (woodPrimHex.toInt() and 0x00FFFFFF)
        val rawWoodSecondary = (0xFF shl 24) or (woodSecHex.toInt() and 0x00FFFFFF)
        val rawWoodAccent = (0xFF shl 24) or (woodAccHex.toInt() and 0x00FFFFFF)

        val rowBase = idx * PIXELS_PER_BLOCK_SIDE
        val hasTopOpen = isTileEdgeExposedToAir(world, blockId, tx, ty - 1)
        val hasBottomOpen = isTileEdgeExposedToAir(world, blockId, tx, ty + 1, isBottomDirection = true)
        val hasLeftOpen = isTileEdgeExposedToAir(world, blockId, tx - 1, ty)
        val hasRightOpen = isTileEdgeExposedToAir(world, blockId, tx + 1, ty)

        val isRipeBerryBush = (blockId == BlockId.BERRY_BUSH || blockId == BlockId.CACTUS) &&
            (floraMeta and WorldEngine.BERRY_RIPE_BIT) != 0
        val hasGrassOverlay = (blockId == BlockId.DIRT && (floraMeta and WorldEngine.GRASS_OVERLAY_BIT) != 0) ||
            blockId == BlockId.GRASS

        // For grass-covered dirt (including carved slopes, steps, and angles), find the topmost
        // air-exposed intact sub-pixel in each sub-column `subX` so the lush turf crust follows the slope contour!
        val colTurfStartPy = if (hasGrassOverlay) {
            IntArray(PIXELS_PER_BLOCK_SIDE) { colX ->
                val colBit = 1 shl colX
                var startPy = -1
                for (ry in 0 until PIXELS_PER_BLOCK_SIDE) {
                    val rMask = world.pixelRows[rowBase + ry]
                    if ((rMask and colBit) != 0) continue // Destroyed sub-pixel
                    val openAboveAtCol = if (ry == 0) {
                        hasTopOpen || isNeighborSubPixelOpen(world, blockId, tx, ty - 1, colX, 7)
                    } else {
                        val aboveMask = world.pixelRows[rowBase + ry - 1]
                        val aboveSand = world.sandOverlayRows[rowBase + ry - 1]
                        (aboveMask and colBit) != 0 && (aboveSand and colBit) == 0
                    }
                    if (openAboveAtCol) {
                        startPy = ry * 2
                        break
                    }
                    // Also check if this topmost intact sub-pixel in the column is exposed on an angled left/right slope face
                    val openSideSlope = if (colX == 0) {
                        hasLeftOpen || isNeighborSubPixelOpen(world, blockId, tx - 1, ty, 7, ry)
                    } else if (colX == 7) {
                        hasRightOpen || isNeighborSubPixelOpen(world, blockId, tx + 1, ty, 0, ry)
                    } else {
                        val lBit = 1 shl (colX - 1)
                        val rBit = 1 shl (colX + 1)
                        val sMask = world.sandOverlayRows[rowBase + ry]
                        ((rMask and lBit) != 0 && (sMask and lBit) == 0) ||
                            ((rMask and rBit) != 0 && (sMask and rBit) == 0)
                    }
                    if (openSideSlope && ry <= 5) {
                        startPy = ry * 2
                    }
                    break // Only the topmost intact sub-pixel of each column can start a top/slope turf cap
                }
                startPy
            }
        } else null

        for (subY in 0 until PIXELS_PER_BLOCK_SIDE) {
            val destroyedMask = world.pixelRows[rowBase + subY]
            val sandOverlayMask = world.sandOverlayRows[rowBase + subY]

            for (subX in 0 until PIXELS_PER_BLOCK_SIDE) {
                val bit = 1 shl subX
                val isDestroyed = (destroyedMask and bit) != 0
                val hasSandOverlay = (sandOverlayMask and bit) != 0

                if (isDestroyed && !hasSandOverlay && !isCanopyEmbeddedWood) continue

                val renderAsCanopyLeafBackfill = isDestroyed && !hasSandOverlay && isCanopyEmbeddedWood
                if (renderAsCanopyLeafBackfill) {
                    val openTopEdge = subY == 0 && isNeighborSubPixelOpen(world, BlockId.LEAVES, tx, ty - 1, subX, 7)
                    val openBotEdge = subY == 7 && isNeighborSubPixelOpen(world, BlockId.LEAVES, tx, ty + 1, subX, 0, isBottomDirection = true)
                    val openLeftEdge = subX == 0 && isNeighborSubPixelOpen(world, BlockId.LEAVES, tx - 1, ty, 7, subY)
                    val openRightEdge = subX == 7 && isNeighborSubPixelOpen(world, BlockId.LEAVES, tx + 1, ty, 0, subY)

                    for (dy in 0..1) {
                        val py = subY * 2 + dy
                        val dstRow = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                        for (dx in 0..1) {
                            val px = subX * 2 + dx
                            val isOutline = (dy == 0 && openTopEdge) ||
                                (dy == 1 && openBotEdge) ||
                                (dx == 0 && openLeftEdge) ||
                                (dx == 1 && openRightEdge)
                            val leafArgb = pickTexturedBlockPixel(
                                blockId = BlockId.LEAVES,
                                species = species,
                                hasGrassOverlay = false,
                                localTurfPy = -1,
                                tx = tx,
                                ty = ty,
                                px = px,
                                py = py,
                                subX = subX,
                                subY = subY,
                                isPixelOutline = isOutline,
                                isInnerRimHighlight = !isOutline && ((dy == 1 && openTopEdge) || (dx == 1 && openLeftEdge)),
                                isInnerEdgeShadow = !isOutline && ((dy == 0 && openBotEdge) || (dx == 0 && openRightEdge)),
                                isOpenAbove = openTopEdge,
                                isRipeBerryBush = false,
                                primaryArgb = rawLeafPrimary,
                                secondaryArgb = rawLeafSecondary,
                                accentArgb = rawLeafAccent,
                                outlineArgb = rawOutline,
                                berryRubyArgb = rawBerryRuby,
                                berrySpecArgb = rawBerrySpec
                            )
                            scratchPixels[dstRow + px] = (0xFF shl 24) or (leafArgb and 0x00FFFFFF)
                        }
                    }
                    continue
                }

                val isInternalWoodToLeafAbove = isCanopyEmbeddedWood && subY > 0 && ((world.pixelRows[rowBase + subY - 1] and bit) != 0)
                val isInternalWoodToLeafBelow = isCanopyEmbeddedWood && subY < 7 && ((world.pixelRows[rowBase + subY + 1] and bit) != 0)
                val isInternalWoodToLeafLeft = isCanopyEmbeddedWood && subX > 0 && ((destroyedMask and (1 shl (subX - 1))) != 0)
                val isInternalWoodToLeafRight = isCanopyEmbeddedWood && subX < 7 && ((destroyedMask and (1 shl (subX + 1))) != 0)

                val isOpenAbove = if (subY > 0) {
                    if (isCanopyEmbeddedWood) false else {
                        val aboveBit = world.pixelRows[rowBase + subY - 1] and bit
                        val aboveSand = world.sandOverlayRows[rowBase + subY - 1] and bit
                        aboveBit != 0 && aboveSand == 0
                    }
                } else {
                    hasTopOpen || isNeighborSubPixelOpen(world, blockId, tx, ty - 1, subX, 7)
                }

                val isOpenBelow = if (subY < 7) {
                    if (isCanopyEmbeddedWood) false else {
                        val belowBit = world.pixelRows[rowBase + subY + 1] and bit
                        val belowSand = world.sandOverlayRows[rowBase + subY + 1] and bit
                        belowBit != 0 && belowSand == 0
                    }
                } else {
                    hasBottomOpen || isNeighborSubPixelOpen(world, blockId, tx, ty + 1, subX, 0, isBottomDirection = true)
                }

                val isOpenLeft = if (subX > 0) {
                    if (isCanopyEmbeddedWood) false else {
                        val lBit = 1 shl (subX - 1)
                        (destroyedMask and lBit) != 0 && (sandOverlayMask and lBit) == 0
                    }
                } else {
                    hasLeftOpen || isNeighborSubPixelOpen(world, blockId, tx - 1, ty, 7, subY)
                }

                val isOpenRight = if (subX < 7) {
                    if (isCanopyEmbeddedWood) false else {
                        val rBit = 1 shl (subX + 1)
                        (destroyedMask and rBit) != 0 && (sandOverlayMask and rBit) == 0
                    }
                } else {
                    hasRightOpen || isNeighborSubPixelOpen(world, blockId, tx + 1, ty, 0, subY)
                }

                val colStartPy = colTurfStartPy?.get(subX) ?: -1

                for (dy in 0..1) {
                    val py = subY * 2 + dy
                    val localTurfPy = if (colStartPy >= 0 && py >= colStartPy) (py - colStartPy) else -1
                    val dstRow = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                    for (dx in 0..1) {
                        val px = subX * 2 + dx
                        val isPixelOutline = (dy == 0 && isOpenAbove) ||
                            (dy == 1 && isOpenBelow) ||
                            (dx == 0 && isOpenLeft) ||
                            (dx == 1 && isOpenRight)
                        val isInnerRimHighlight = !isPixelOutline && (
                            (dy == 1 && isOpenAbove) ||
                                (dx == 1 && isOpenLeft) ||
                                (dy == 0 && isInternalWoodToLeafAbove) ||
                                (dx == 0 && isInternalWoodToLeafLeft)
                            )
                        val isInnerEdgeShadow = !isPixelOutline && (
                            (dy == 0 && isOpenBelow) ||
                                (dx == 0 && isOpenRight) ||
                                (dy == 1 && isInternalWoodToLeafBelow) ||
                                (dx == 1 && isInternalWoodToLeafRight)
                            )

                        val unshadedArgb = if (hasSandOverlay && isDestroyed) {
                            when {
                                isPixelOutline -> rawOutline
                                isInnerRimHighlight || (px + py + tx) % 3 == 0 -> rawSandAccent
                                else -> rawSandPrimary
                            }
                        } else {
                            val termBranchArgb = if (!isPixelOutline && hasTerminatingBranches) {
                                pickTerminatingCanopyBranchArgb(
                                    species = species,
                                    tx = tx,
                                    ty = ty,
                                    px = px,
                                    py = py,
                                    bottomWoodCenterPx = bottomWoodCenterPx,
                                    leftWoodCenterPy = leftWoodCenterPy,
                                    rightWoodCenterPy = rightWoodCenterPy,
                                    woodPrimaryArgb = rawWoodPrimary,
                                    woodSecondaryArgb = rawWoodSecondary,
                                    woodAccentArgb = rawWoodAccent,
                                    outlineArgb = rawOutline
                                )
                            } else 0

                            if (termBranchArgb != 0) {
                                termBranchArgb
                            } else {
                                pickTexturedBlockPixel(
                                    blockId = blockId,
                                    species = species,
                                    hasGrassOverlay = hasGrassOverlay,
                                    localTurfPy = localTurfPy,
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
                        }
                        scratchPixels[dstRow + px] = (0xFF shl 24) or (unshadedArgb and 0x00FFFFFF)
                    }
                }
            }
        }
    }

    /**
     * Renders tapered Y-forking terminating woody branches inside a `BlockId.LEAVES` tile wherever
     * a vertical trunk, ascending bough, or lateral limb enters the foliage tile from an adjacent `BlockId.WOOD` tile.
     */
    private fun pickTerminatingCanopyBranchArgb(
        species: Int,
        tx: Int,
        ty: Int,
        px: Int,
        py: Int,
        bottomWoodCenterPx: Int,
        leftWoodCenterPy: Int,
        rightWoodCenterPy: Int,
        woodPrimaryArgb: Int,
        woodSecondaryArgb: Int,
        woodAccentArgb: Int,
        outlineArgb: Int
    ): Int {
        fun shadeBarkTwig(offsetFromAxis: Float, halfWidth: Float): Int {
            if (species == 1 && ((ty * 16 + py + tx) % 5 == 0) && abs(offsetFromAxis) <= 0.6f) {
                return outlineArgb
            }
            return when {
                offsetFromAxis <= -halfWidth * 0.35f -> woodAccentArgb
                offsetFromAxis >= halfWidth * 0.35f -> woodSecondaryArgb
                else -> woodPrimaryArgb
            }
        }

        // 1. Trunk or ascending bough entering from bottom edge (py = 15 upward to py = 4)
        if (bottomWoodCenterPx >= 0 && py >= 4) {
            val cx = bottomWoodCenterPx.toFloat()
            if (py >= 10) {
                // Main ascending stem from py=15 to py=10, tapering from halfWidth 2.1px to 1.3px
                val t = (15 - py) / 5f
                val halfW = 2.1f - 0.8f * t
                val dx = px - cx
                if (abs(dx) <= halfW) {
                    return shadeBarkTwig(dx, halfW)
                }
            }
            if (py in 4..11) {
                // Left and right diverging Y-fork twigs from (cx, 11) to (cx - 4.5, 4) and (cx + 4.5, 4)
                val forkProgress = (11 - py) / 7f
                val twigHalfW = (1.35f - 0.65f * forkProgress).coerceAtLeast(0.65f)
                val leftTwigX = cx - 0.6f - forkProgress * 4.2f
                val rightTwigX = cx + 0.6f + forkProgress * 4.2f
                val dxLeft = px - leftTwigX
                if (abs(dxLeft) <= twigHalfW) {
                    return shadeBarkTwig(dxLeft, twigHalfW)
                }
                val dxRight = px - rightTwigX
                if (abs(dxRight) <= twigHalfW) {
                    return shadeBarkTwig(dxRight, twigHalfW)
                }
            }
        }

        // 2. Lateral limb entering from left edge (px = 0 rightward to px = 11)
        if (leftWoodCenterPy >= 0 && px <= 11) {
            val cy = leftWoodCenterPy.toFloat()
            if (px <= 5) {
                val t = px / 5f
                val halfW = 1.95f - 0.7f * t
                val dy = py - cy
                if (abs(dy) <= halfW) {
                    return shadeBarkTwig(dy, halfW)
                }
            }
            if (px in 4..11) {
                val forkProgress = (px - 4) / 7f
                val twigHalfW = (1.25f - 0.6f * forkProgress).coerceAtLeast(0.62f)
                val upTwigY = cy - 0.4f - forkProgress * 3.6f
                val downTwigY = cy + 0.4f + forkProgress * 3.2f
                val dyUp = py - upTwigY
                if (abs(dyUp) <= twigHalfW) {
                    return shadeBarkTwig(dyUp, twigHalfW)
                }
                val dyDown = py - downTwigY
                if (abs(dyDown) <= twigHalfW) {
                    return shadeBarkTwig(dyDown, twigHalfW)
                }
            }
        }

        // 3. Lateral limb entering from right edge (px = 15 leftward to px = 4)
        if (rightWoodCenterPy >= 0 && px >= 4) {
            val cy = rightWoodCenterPy.toFloat()
            if (px >= 10) {
                val t = (15 - px) / 5f
                val halfW = 1.95f - 0.7f * t
                val dy = py - cy
                if (abs(dy) <= halfW) {
                    return shadeBarkTwig(dy, halfW)
                }
            }
            if (px in 4..11) {
                val forkProgress = (11 - px) / 7f
                val twigHalfW = (1.25f - 0.6f * forkProgress).coerceAtLeast(0.62f)
                val upTwigY = cy - 0.4f - forkProgress * 3.6f
                val downTwigY = cy + 0.4f + forkProgress * 3.2f
                val dyUp = py - upTwigY
                if (abs(dyUp) <= twigHalfW) {
                    return shadeBarkTwig(dyUp, twigHalfW)
                }
                val dyDown = py - downTwigY
                if (abs(dyDown) <= twigHalfW) {
                    return shadeBarkTwig(dyDown, twigHalfW)
                }
            }
        }

        return 0
    }

    private fun pickTexturedBlockPixel(
        blockId: BlockId,
        species: Int,
        hasGrassOverlay: Boolean,
        localTurfPy: Int,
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

        // 3. Desert Cactus (4-stop ribbed cylinder + #FEF3C7 cream spines + fruiting ruby Prickly Pear crown)
        if (blockId == BlockId.CACTUS) {
            if (isRipeBerryBush && py in 1..6 && px in 4..11) {
                val isBorder = px == 4 || px == 11 || py == 1 || py == 6
                return when {
                    isBorder -> outlineArgb
                    px == 6 && py == 2 -> berrySpecArgb
                    px in 5..7 && py in 2..3 -> 0xFFFB7185.toInt()
                    (px == 8 && py == 4) || (px == 10 && py == 3) -> 0xFFFEF3C7.toInt()
                    else -> berryRubyArgb
                }
            }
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

        // 4. Grass Turf Overlay on Soil (stepped sunlit crest + overhanging turf blades + crisp earth shadow across flat & sloped tiles)
        if (hasGrassOverlay && localTurfPy >= 0) {
            val bladeHash = (px * 5 + tx * 11) and 7
            val bladeDepth = when {
                bladeHash <= 1 -> 5
                bladeHash <= 4 -> 4
                else -> 3
            }
            if (localTurfPy <= bladeDepth) {
                return when {
                    isInnerRimHighlight || localTurfPy == 1 -> 0xFF86EFAC.toInt() // Sunlit turf highlight
                    localTurfPy == bladeDepth -> 0xFF15803D.toInt()               // Deep turf shadow tip
                    else -> 0xFF22C55E.toInt()                                    // Vibrant meadow midtone
                }
            }
            if (localTurfPy == bladeDepth + 1) {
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
        tilePixelTop: Int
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
                        scratchPixels[dstRow + px] = (0xFF shl 24) or (argb and 0x00FFFFFF)
                    }
                }
            }
        } else {
            val meta = GameRegistry.BLOCK_REGISTRY[blockId]
            val col = (0xFF shl 24) or ((meta?.primaryColorHex ?: 0xFF854D0EL).toInt() and 0x00FFFFFF)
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

    /**
     * Renders ancient unbreakable dark monolith stone (`BlockId.PORTAL_MONOLITH`) with #14181F outlines,
     * 4-stop obsidian-slate ashlar masonry, and subtle dull-grey runic grooves.
     */
    private fun rasterizePortalMonolithToChunk(
        world: WorldBuffers,
        tx: Int,
        ty: Int,
        floraMeta: Int,
        tilePixelLeft: Int,
        tilePixelTop: Int
    ) {
        val w = world.width
        val h = world.height
        val hasRuneInlay = (floraMeta and 0x02) != 0

        fun isMonolithOrSolidNeighbor(nx: Int, ny: Int): Boolean {
            if (nx !in 0 until w || ny !in 0 until h) return true
            val nb = BlockId.fromInt(world.blocks[ny * w + nx])
            return nb == BlockId.PORTAL_MONOLITH || (nb != BlockId.AIR && nb != BlockId.PORTAL_RIFT && nb != BlockId.TORCH)
        }

        val openTop = !isMonolithOrSolidNeighbor(tx, ty - 1)
        val openBottom = !isMonolithOrSolidNeighbor(tx, ty + 1)
        val openLeft = !isMonolithOrSolidNeighbor(tx - 1, ty)
        val openRight = !isMonolithOrSolidNeighbor(tx + 1, ty)

        val outlineRaw = 0xFF14181F.toInt()
        val shadowRaw = 0xFF171B22.toInt()
        val primaryRaw = 0xFF1F252F.toInt()
        val bevelRaw = 0xFF282F3B.toInt()
        val runeHighlightRaw = 0xFF343B46.toInt()

        for (py in 0 until TILE_SIZE) {
            val subY = py shr 1
            val dstRow = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
            for (px in 0 until TILE_SIZE) {
                val subX = px shr 1
                val isOuterOutline = (openTop && py == 0) ||
                    (openBottom && py == 15) ||
                    (openLeft && px == 0) ||
                    (openRight && px == 15)

                val isTopBevel = (openTop && py in 1..2) || (openLeft && px in 1..2 && py in 1..13)
                val isBottomShadow = (openBottom && py in 13..14) || (openRight && px in 13..14)

                // Crisp 2x2 sub-pixel ashlar seam & carved runic glyph inlay
                val isMortarSeam = (subY == 0 || subY == 4) ||
                    (subY < 4 && subX == ((tx * 3) and 7)) ||
                    (subY >= 4 && subX == (((tx * 3) + 4) and 7))

                val isRunePixel = hasRuneInlay && (
                    (subX in 2..5 && (subY == 2 || subY == 5)) ||
                        ((subX == 3 || subX == 4) && subY in 1..6)
                    ) && !((subX == 3 || subX == 4) && (subY == 3 || subY == 4))

                val rawArgb = when {
                    isOuterOutline -> outlineRaw
                    isRunePixel -> runeHighlightRaw
                    isMortarSeam -> shadowRaw
                    isTopBevel -> bevelRaw
                    isBottomShadow -> shadowRaw
                    ((subX + subY + tx + ty) and 3) == 0 -> bevelRaw
                    else -> primaryRaw
                }
                scratchPixels[dstRow + px] = rawArgb
            }
        }
    }

    /**
     * Renders the cached base 16x16 side-facing dull-grey swirling portal veil (`BlockId.PORTAL_RIFT`),
     * emanating horizontally outward from the dark runic stone spine into a curved pixel-art leading edge.
     */
    private fun rasterizePortalRiftToChunk(
        floraMeta: Int,
        tilePixelLeft: Int,
        tilePixelTop: Int
    ) {
        val distFromStone = floraMeta and 0x03 // 0 = inner tile against stone spine, 1 = outer leading tile
        val localY = (floraMeta ushr 2) and 0x03 // 0 = bottom, 3 = top
        val isEast = (floraMeta and 0x10) != 0
        val outlineCol = 0xFF14181F.toInt()
        val deepGrey = 0xFF1B1F26.toInt()
        val midGrey = 0xFF232830.toInt()
        val swirlGrey = 0xFF2E343E.toInt()
        val coreGrey = 0xFF3B424E.toInt()

        for (py in 0 until TILE_SIZE) {
            val subY = py shr 1
            val archSubY = (3 - localY) * 8 + subY // 0..31 from top of the 4-tile opening to bottom
            val normY = (archSubY - 15.5f) / 15.5f
            val maxOutwardSub = (14.6f - 2.8f * (normY * normY)).toInt().coerceIn(9, 15)
            val dstRow = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
            for (px in 0 until TILE_SIZE) {
                val subX = px shr 1
                val localSubFromStone = if (!isEast) subX else (7 - subX)
                val outwardSubX = distFromStone * 8 + localSubFromStone // 0..15 outward from the stone spine
                if (outwardSubX > maxOutwardSub) continue

                val isStoneJoin = outwardSubX == 0 && (if (!isEast) px == 0 else px == 15)
                val isLeadingOutline = outwardSubX == maxOutwardSub
                val isTopOrBottomOutline = (localY == 3 && py == 0) || (localY == 0 && py == 15)

                val normOut = outwardSubX / 15f
                val swirlWave = kotlin.math.sin(normOut * 5.2f + normY * 3.8f)

                scratchPixels[dstRow + px] = when {
                    isStoneJoin || isLeadingOutline || isTopOrBottomOutline -> outlineCol
                    outwardSubX <= 2 || (normOut < 0.55f && swirlWave > 0.25f) -> coreGrey
                    normOut < 0.72f && swirlWave > -0.25f -> swirlGrey
                    outwardSubX < maxOutwardSub - 1 -> midGrey
                    else -> deepGrey
                }
            }
        }
    }

    private fun rasterizeSaplingToChunk(
        tilePixelLeft: Int,
        tilePixelTop: Int,
        species: Int
    ) {
        val outlineCol = 0xFF14181F.toInt()
        val stemCol = 0xFF92491D.toInt()
        val leafDark = when (species) {
            1 -> 0xFF15803D.toInt()
            2 -> 0xFF115E59.toInt()
            else -> 0xFF14532D.toInt()
        }
        val leafMid = when (species) {
            1 -> 0xFF4ADE80.toInt()
            2 -> 0xFF14B8A6.toInt()
            else -> 0xFF22C55E.toInt()
        }
        val leafHi = 0xFF86EFAC.toInt()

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

    private fun rasterizeCraftedBlockToChunk(
        world: WorldBuffers,
        idx: Int,
        tx: Int,
        blockId: BlockId,
        species: Int,
        tilePixelLeft: Int,
        tilePixelTop: Int
    ) {
        val craftedPx = FurnitureAtlasRenderer.getCraftedBlock16x16Pixels(blockId, species)
        val rowBase = idx * PIXELS_PER_BLOCK_SIDE
        val rawSandPrimary = 0xFFEAB308.toInt()
        val rawSandAccent = 0xFFFEF08A.toInt()
        for (subY in 0 until PIXELS_PER_BLOCK_SIDE) {
            val destroyedMask = world.pixelRows[rowBase + subY]
            val sandMask = world.sandOverlayRows[rowBase + subY]
            for (subX in 0 until PIXELS_PER_BLOCK_SIDE) {
                val bit = 1 shl subX
                val isDestroyed = (destroyedMask and bit) != 0
                val hasSand = (sandMask and bit) != 0
                if (isDestroyed && !hasSand) continue
                for (dy in 0..1) {
                    val py = subY * 2 + dy
                    val dstRow = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                    for (dx in 0..1) {
                        val px = subX * 2 + dx
                        val argb = if (isDestroyed && hasSand) {
                            if ((px + py + tx) % 3 == 0) rawSandAccent else rawSandPrimary
                        } else {
                            craftedPx[py * 16 + px]
                        }
                        if (((argb ushr 24) and 0xFF) > 60) {
                            scratchPixels[dstRow + px] = (0xFF shl 24) or (argb and 0x00FFFFFF)
                        }
                    }
                }
            }
        }
    }

    private fun floraDecorHash(x: Int, y: Int, seed: Int): Int {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        return (h xor (h ushr 16)) and 0x7FFFFFFF
    }

    /**
     * Chunk-baked pixel-art biome ground flora matching web `drawChunkBakedGroundFlora`:
     * Woodland mushrooms & arching ferns, 6 wildflower palettes, varied meadow blades,
     * desert mini-cacti & sagebrush, tundra heather & frost grass, and glowing fungal shoots.
     */
    private fun rasterizeBiomeGroundFlora(
        world: WorldBuffers,
        idx: Int,
        tx: Int,
        ty: Int,
        tilePixelLeft: Int,
        tilePixelTop: Int
    ) {
        if (ty <= 1 || ty >= world.height - 2) return
        if (world.fluids[idx] > 0.1f || WallId.fromInt(world.walls[idx]) != WallId.NONE) return

        val belowIdx = (ty + 1) * world.width + tx
        val belowBlock = BlockId.fromInt(world.blocks[belowIdx])
        if (world.destroyedPixelCounts[belowIdx] > 0 &&
            (world.pixelRows[belowIdx * PIXELS_PER_BLOCK_SIDE] and 0xFF) != 0
        ) return

        val hasGrass = WorldEngine.hasGrassOverlay(world, belowIdx)
        if (!hasGrass &&
            belowBlock != BlockId.GRASS &&
            belowBlock != BlockId.SAND &&
            belowBlock != BlockId.SNOW &&
            belowBlock != BlockId.FUNGAL_SOIL
        ) return

        val opaqueArgbMask = 0xFF shl 24
        fun fillRect(x0: Int, y0: Int, w: Int, h: Int, argb: Int) {
            val unlitArgb = opaqueArgbMask or (argb and 0x00FFFFFF)
            for (dy in 0 until h) {
                val py = y0 + dy
                if (py !in 0 until TILE_SIZE) continue
                val rowOff = (tilePixelTop + py) * CHUNK_SIZE_PX + tilePixelLeft
                for (dx in 0 until w) {
                    val px = x0 + dx
                    if (px !in 0 until TILE_SIZE) continue
                    scratchPixels[rowOff + px] = unlitArgb
                }
            }
        }

        val h = floraDecorHash(tx, ty, world.seed + 9187)
        val roll = h % 100
        val sub = (h ushr 8) % 16
        val centerDist = abs(tx - world.width / 2)

        // 1. Grasslands & Verdant Woodland Floor (only on tiles where grass has actually grown)
        if (hasGrass || belowBlock == BlockId.GRASS) {
            val surfaceBiome = WorldEngine.getBiomeAtTile(tx, ty, world.width, world.height, world.desertOnWest)
            val isGrasslands = surfaceBiome == BiomeId.GRASSLANDS
            if (roll >= (if (isGrasslands) 84 else 66)) return

            var isShaded = false
            if (!isGrasslands) {
                for (dy in 1..5) {
                    if (ty - dy < 0) break
                    val aboveB = BlockId.fromInt(world.blocks[(ty - dy) * world.width + tx])
                    if (aboveB == BlockId.LEAVES || aboveB == BlockId.WOOD) {
                        isShaded = true
                        break
                    }
                }
            }

            if (isShaded && roll < 14) {
                val mx = 3 + (sub % 5)
                val capCol = when (sub % 3) { 0 -> 0xFFD9463E; 1 -> 0xFFD97706; else -> 0xFFE7D5B8 }.toInt()
                val spotCol = (if (sub % 3 == 0) 0xFFFEF3C7 else 0xFFFFFBEB).toInt()
                fillRect(mx + 2, 12, 2, 4, 0xFFE5D3B3.toInt())
                fillRect(mx + 7, 13, 1, 3, 0xFFE5D3B3.toInt())
                fillRect(mx, 10, 6, 2, capCol); fillRect(mx + 1, 9, 4, 1, capCol)
                fillRect(mx + 5, 12, 4, 2, capCol)
                fillRect(mx + 1, 10, 1, 1, spotCol); fillRect(mx + 4, 10, 1, 1, spotCol)
                return
            }

            if (!isGrasslands && ((isShaded && roll < 40) || roll < 22)) {
                val ox = 2 + (sub % 3)
                fillRect(ox + 4, 12, 2, 4, 0xFF166534.toInt())
                fillRect(ox + 2, 11, 2, 3, 0xFF166534.toInt()); fillRect(ox + 6, 11, 2, 3, 0xFF166534.toInt())
                fillRect(ox + 1, 9, 3, 2, 0xFF22A352.toInt()); fillRect(ox + 6, 9, 3, 2, 0xFF22A352.toInt())
                fillRect(ox + 4, 8, 2, 4, 0xFF22A352.toInt())
                fillRect(ox, 8, 2, 1, 0xFF4ADE80.toInt()); fillRect(ox + 8, 8, 2, 1, 0xFF4ADE80.toInt())
                fillRect(ox + 4, 7, 2, 1, 0xFF4ADE80.toInt())
                return
            }

            val flowerCutoff = if (isGrasslands) 44 else 36
            if (roll < flowerCutoff && centerDist > 1) {
                val palettes = arrayOf(
                    0xFFF43F5E.toInt() to 0xFFFDA4AF.toInt(),
                    0xFFFACC15.toInt() to 0xFFFEF08A.toInt(),
                    0xFF60A5FA.toInt() to 0xFFBFDBFE.toInt(),
                    0xFFC084FC.toInt() to 0xFFF3E8FF.toInt(),
                    0xFFFB923C.toInt() to 0xFFFED7AA.toInt(),
                    0xFFFFFFFF.toInt() to 0xFFFEF9C3.toInt()
                )
                val (petal, hl) = palettes[sub % palettes.size]
                val fx1 = 2 + (sub % 4)
                val fx2 = 9 + ((sub ushr 1) % 3)
                fillRect(fx1 + 1, 11, 1, 5, 0xFF15803D.toInt()); fillRect(fx2, 12, 1, 4, 0xFF15803D.toInt())
                fillRect(fx1 - 1, 14, 1, 2, 0xFF15803D.toInt()); fillRect(fx2 + 2, 13, 1, 3, 0xFF15803D.toInt())
                fillRect(fx1 + 2, 13, 1, 3, 0xFF22C55E.toInt())
                fillRect(fx1, 9, 3, 2, petal); fillRect(fx2 - 1, 10, 3, 2, petal)
                fillRect(fx1 + 1, 9, 1, 1, hl); fillRect(fx2, 10, 1, 1, hl)
                if (isGrasslands && (h and 3) == 0) {
                    val (p3, h3) = palettes[(sub + 2) % palettes.size]
                    val fx3 = 5 + (sub % 3)
                    fillRect(fx3 + 1, 12, 1, 4, 0xFF15803D.toInt())
                    fillRect(fx3, 11, 2, 2, p3); fillRect(fx3, 11, 1, 1, h3)
                }
                return
            }

            val blades = 3 + (sub % 3)
            for (b in 0 until blades) {
                val bx = 1 + ((b * 3 + (sub % 3)) % 13)
                val bh = 3 + ((h + b * 7) % 4)
                val lean = if (((h + b) and 1) == 0) 1 else -1
                fillRect(bx, 16 - min(3, bh), 1, min(3, bh), (if (b % 2 == 0) 0xFF15803D else 0xFF166534).toInt())
                fillRect(bx, 16 - bh + 1, 1, max(1, bh - 2), (if (b % 2 == 0) 0xFF22C55E else 0xFF4ADE80).toInt())
                if (bh >= 5) fillRect((bx + lean).coerceIn(0, 15), 16 - bh, 1, 1, 0xFF86EFAC.toInt())
            }
            return
        }

        // 2. Scorched Dunes Desert Flora
        if (belowBlock == BlockId.SAND) {
            if (world.destroyedPixelCounts[belowIdx] > 0) return
            val leftBelow = if (tx > 0) BlockId.fromInt(world.blocks[belowIdx - 1]) else BlockId.AIR
            val rightBelow = if (tx < world.width - 1) BlockId.fromInt(world.blocks[belowIdx + 1]) else BlockId.AIR
            if (leftBelow == BlockId.AIR || rightBelow == BlockId.AIR || roll >= 26) return
            if (roll < 9) {
                val cx = 5 + (sub % 4)
                fillRect(cx, 8, 4, 8, 0xFF14532D.toInt())
                fillRect(cx + 1, 7, 2, 9, 0xFF15803D.toInt())
                fillRect(cx + 1, 8, 1, 7, 0xFF22C55E.toInt())
                val armDir = if (sub % 2 == 0) -1 else 1
                val ax = if (armDir < 0) cx - 2 else cx + 4
                fillRect(ax, 10, 2, 4, 0xFF15803D.toInt())
                fillRect(if (armDir < 0) ax else cx + 3, 12, 3, 2, 0xFF15803D.toInt())
                if (sub % 3 == 0) fillRect(cx + 1, 6, 2, 1, 0xFFF43F5E.toInt())
            } else {
                val sx = 2 + (sub % 5)
                fillRect(sx + 2, 13, 4, 3, 0xFFA16207.toInt())
                fillRect(sx + 1, 11, 2, 3, 0xFFCA8A04.toInt()); fillRect(sx + 5, 11, 2, 3, 0xFFCA8A04.toInt())
                fillRect(sx, 10, 1, 2, 0xFFEAB308.toInt()); fillRect(sx + 7, 10, 1, 2, 0xFFEAB308.toInt())
                fillRect(sx + 3, 10, 2, 3, 0xFFEAB308.toInt())
            }
            return
        }

        // 3. Frostpeak Tundra Flora
        if (belowBlock == BlockId.SNOW) {
            if (roll >= 34) return
            val fx = 2 + (sub % 4)
            if (roll < 15) {
                fillRect(fx + 3, 12, 3, 4, 0xFF1E3A5F.toInt())
                fillRect(fx + 1, 10, 7, 3, 0xFF0F766E.toInt()); fillRect(fx + 3, 9, 3, 2, 0xFF0F766E.toInt())
                fillRect(fx + 1, 10, 2, 1, 0xFFE0F2FE.toInt()); fillRect(fx + 4, 9, 2, 1, 0xFFE0F2FE.toInt())
                fillRect(fx + 6, 10, 2, 1, 0xFFE0F2FE.toInt())
            } else {
                fillRect(fx + 2, 13, 1, 3, 0xFF334155.toInt()); fillRect(fx + 6, 12, 1, 4, 0xFF334155.toInt())
                fillRect(fx + 1, 11, 1, 2, 0xFF7DD3FC.toInt()); fillRect(fx + 5, 10, 1, 2, 0xFF7DD3FC.toInt())
                fillRect(fx + 8, 12, 1, 2, 0xFF7DD3FC.toInt())
            }
            return
        }

        // 4. Bioluminescent Fungal Soil Flora
        if (belowBlock == BlockId.FUNGAL_SOIL && roll < 42) {
            val biome = WorldEngine.getBiomeAtTile(tx, ty, world.width, world.height, world.desertOnWest)
            val glowCap = (if (biome == BiomeId.MYCELIAL_ABYSS || sub % 2 == 0) 0xFF2DD4BF else 0xFFA855F7).toInt()
            val mx = 3 + (sub % 5)
            fillRect(mx + 2, 12, 2, 4, 0xFF818CF8.toInt())
            fillRect(mx, 10, 6, 2, glowCap); fillRect(mx + 1, 9, 4, 1, glowCap)
            fillRect(mx + 2, 10, 2, 1, 0xFFECFEFF.toInt())
        }
    }

    /**
     * Renders 4-stage pixel-art cracks & hit-shake flash over damaged player-placed blocks & furniture props.
     */
    fun DrawScope.drawWholeBlockDamageOverlays(
        world: WorldBuffers,
        damageMap: Map<Int, WholeBlockDamageRecord>,
        nowMs: Long,
        camLeftWorldX: Float,
        camTopWorldY: Float,
        scale: Float,
        minTx: Int,
        maxTx: Int,
        minTy: Int,
        maxTy: Int
    ) {
        if (damageMap.isEmpty()) return
        val crackDark = Color(0xFF14181F).copy(alpha = 0.85f)
        val crackEdge = Color(0xFFFFFBEB).copy(alpha = 0.28f)
        val px = scale

        for ((tileIdx, rec) in damageMap) {
            if (rec.damage <= 0f || rec.maxHp <= 0f) continue
            val tx = tileIdx % world.width
            val ty = tileIdx / world.width
            if (tx !in minTx..maxTx || ty !in minTy..maxTy) continue

            val progress = (rec.damage / rec.maxHp).coerceIn(0f, 1f)
            val stage = when {
                progress < 0.25f -> 1
                progress < 0.50f -> 2
                progress < 0.75f -> 3
                else -> 4
            }
            val shakeAge = (nowMs - rec.lastHitTimeMs).coerceAtLeast(0L)
            val shakeOffset = if (shakeAge < 160L) {
                sin(shakeAge * 0.14f) * (1f - shakeAge / 160f) * 1.4f * scale
            } else 0f

            val left = (tx * TILE_SIZE - camLeftWorldX) * scale + shakeOffset
            val top = (ty * TILE_SIZE - camTopWorldY) * scale

            fun crackPixel(cx: Int, cy: Int, w: Int = 2, h: Int = 2) {
                drawRect(crackDark, Offset(left + cx * px, top + cy * px), Size(w * px, h * px))
                drawRect(crackEdge, Offset(left + (cx + 1) * px, top + (cy + 1) * px), Size(px, px))
            }

            // Stage 1: center fracture
            crackPixel(7, 7); crackPixel(9, 5)
            // Stage 2: diagonal branches
            if (stage >= 2) {
                crackPixel(5, 9); crackPixel(11, 3); crackPixel(9, 9)
            }
            // Stage 3: spreading fissures
            if (stage >= 3) {
                crackPixel(3, 11); crackPixel(11, 11); crackPixel(5, 5); crackPixel(13, 7)
            }
            // Stage 4: imminent shatter
            if (stage >= 4) {
                crackPixel(2, 3); crackPixel(12, 13); crackPixel(3, 7); crackPixel(7, 13); crackPixel(7, 2)
            }
        }
    }

    private fun shadeArgb(argb: Int, light: Float): Int {
        val lutIdx = (light * 255f).toInt().coerceIn(0, 255)
        val l256 = LIGHT_GAMMA_LUT[lutIdx]
        val r = (((argb ushr 16) and 0xFF) * l256) shr 8
        val g = (((argb ushr 8) and 0xFF) * l256) shr 8
        val b = ((argb and 0xFF) * l256) shr 8
        return (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    }

    private fun shadeArgbTinted(argb: Int, light: Float, tintRgb: Int): Int {
        val lutIdx = (light * 255f).toInt().coerceIn(0, 255)
        val l256 = LIGHT_GAMMA_LUT[lutIdx]
        // Fixed-point (0..256) tint multiplier: 0.72 + 0.28 * (tintChannel / 255) ≈ (184 + ((tintChannel * 72) shr 8))
        val tr256 = 184 + ((((tintRgb ushr 16) and 0xFF) * 72) shr 8)
        val tg256 = 184 + ((((tintRgb ushr 8) and 0xFF) * 72) shr 8)
        val tb256 = 184 + (((tintRgb and 0xFF) * 72) shr 8)
        val mulR = (l256 * tr256) shr 8
        val mulG = (l256 * tg256) shr 8
        val mulB = (l256 * tb256) shr 8
        val r = (((argb ushr 16) and 0xFF) * mulR) shr 8
        val g = (((argb ushr 8) and 0xFF) * mulG) shr 8
        val b = ((argb and 0xFF) * mulB) shr 8
        return (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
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
        scale: Float,
        lightLevel: Float = 1f
    ) {
        val isHitFlash = enemy.hitFlashMs > 0L
        val shade = if (isHitFlash) 1f else lightLevel.coerceIn(0.12f, 1f).pow(0.82f)
        fun shadeCol(c: Color): Color = if (isHitFlash) c else Color(
            red = (c.red * shade).coerceIn(0f, 1f),
            green = (c.green * shade).coerceIn(0f, 1f),
            blue = (c.blue * shade).coerceIn(0f, 1f),
            alpha = c.alpha
        )
        val outlineCol = Color(0xFF14181F)
        val darkCol = if (isHitFlash) Color(0xFFF59E0B) else shadeCol(Color(enemy.darkColorHex))
        val secCol = if (isHitFlash) Color(0xFFFDE68A) else shadeCol(Color(enemy.secondaryColorHex))
        val priCol = if (isHitFlash) Color(0xFFFFFDF7) else shadeCol(Color(enemy.primaryColorHex))
        val accCol = if (isHitFlash) Color(0xFFFFFFFF) else shadeCol(Color(enemy.accentColorHex))
        val creamCol = shadeCol(Color(0xFFFEF3C7))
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
