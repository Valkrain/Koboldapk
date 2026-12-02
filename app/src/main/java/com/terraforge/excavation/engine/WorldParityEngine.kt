package com.terraforge.excavation.engine

import com.terraforge.excavation.data.FurnitureRegistry
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.data.ToolFramework
import com.terraforge.excavation.model.*
import kotlin.math.*
import kotlin.random.Random

/**
 * Modular parity simulation helpers matching web `worldGen.ts`, `sandPhysics.ts`,
 * `bucketActions.ts`, `destruction.ts`, `floraGen.ts`, and `enemyEngine.ts`.
 */
object WorldParityEngine {
    const val MAX_ACTIVE_ENEMIES = 5
    const val ENEMY_SPAWN_INTERVAL_MS = 12_000L
    const val SAFE_SPAWN_BED_RADIUS_TILES = 18
    const val MIN_SPAWN_DIST_TILES = 16
    const val MAX_SPAWN_DIST_TILES = 32
    const val DESPAWN_DIST_TILES = 48

    data class PropOriginInfo(
        val originTx: Int,
        val originTy: Int,
        val width: Int,
        val height: Int,
        val blockId: BlockId,
        val species: Int,
        val meta: Int
    )

    data class WholeBlockHitResult(
        val hit: Boolean,
        val broken: Boolean,
        val blockedReason: String? = null,
        val tx: Int,
        val ty: Int,
        val tileIdx: Int,
        val blockId: BlockId,
        val tileMeta: Int,
        val damageRatio: Float,
        val remainingIntactPixels: Int,
        val dirtyMinTx: Int,
        val dirtyMaxTx: Int,
        val dirtyMinTy: Int,
        val dirtyMaxTy: Int
    )

    /**
     * Stamps a 1-tile pure-black indestructible BEDROCK perimeter around all 4 edges
     * (`x = 0`, `x = w - 1`, `y = 0`, `y = h - 1`). When loading legacy saves that stamped
     * 4 bottom rows of bedrock (`h-4..h-2`), optionally converts inner bedrock rows to BASALT.
     */
    fun stampWorldBorderFrame(world: WorldBuffers, convertLegacyInnerBedrock: Boolean = false) {
        val w = world.width
        val h = world.height

        if (convertLegacyInnerBedrock) {
            for (ty in (h - 4).coerceAtLeast(1) until (h - 1)) {
                for (tx in 1 until (w - 1)) {
                    val idx = ty * w + tx
                    if (world.blocks[idx] == BlockId.BEDROCK.id) {
                        world.blocks[idx] = BlockId.BASALT.id
                        world.destroyedPixelCounts[idx] = 0
                        WorldEngine.resetTilePixels(world, idx)
                    }
                }
            }
        }

        fun stampBorderTile(tx: Int, ty: Int) {
            val idx = ty * w + tx
            world.blocks[idx] = BlockId.BEDROCK.id
            world.destroyedPixelCounts[idx] = 0
            world.floraMeta[idx] = 0
            WorldEngine.resetTilePixels(world, idx)
            world.setTileFluidVolume(idx, FluidType.NONE, 0f)
        }

        for (tx in 0 until w) {
            stampBorderTile(tx, 0)
            stampBorderTile(tx, h - 1)
        }
        for (ty in 0 until h) {
            stampBorderTile(0, ty)
            stampBorderTile(w - 1, ty)
        }
    }

    /**
     * Stamps the West and East map-edge portal monoliths flush against the left (tx = 0) and right (tx = w - 1)
     * screen edges in a side-facing C-shaped profile:
     * - Solid dark-stone vertical spine against the screen edge (depthFromEdge in 0..1, ty in surfY - 6..surfY)
     * - Solid dark-stone base plinth (depthFromEdge in 0..4, ty = surfY)
     * - Solid dark-stone overhanging upper lintel (depthFromEdge in 0..4 at ty = surfY - 5, 0..3 at ty = surfY - 6)
     * - Walk-through swirling dull-grey portal veil emanating outward from the stone spine (depthFromEdge in 2..3, ty in surfY - 4..surfY - 1)
     */
    fun buildMapEdgePortalReservations(world: WorldBuffers) {
        val w = world.width
        val h = world.height
        val westMidTx = (MAP_EDGE_PORTAL_RESERVED_TILES / 2).coerceIn(1, w - 2)
        val eastMidTx = (w - 1 - MAP_EDGE_PORTAL_RESERVED_TILES / 2).coerceIn(1, w - 2)
        val westSurfY = world.surfaceHeights[westMidTx].coerceIn(10, h - 10)
        val eastSurfY = world.surfaceHeights[eastMidTx].coerceIn(10, h - 10)
        val westBiome = WorldEngine.getBiomeAtTile(westMidTx, westSurfY, w, h, world.desertOnWest)
        val eastBiome = WorldEngine.getBiomeAtTile(eastMidTx, eastSurfY, w, h, world.desertOnWest)

        stampFlushSidePortalMonolith(world, isEastEdge = false, surfY = westSurfY, biome = westBiome)
        stampFlushSidePortalMonolith(world, isEastEdge = true, surfY = eastSurfY, biome = eastBiome)

        world.edgePortals.clear()
        world.edgePortals.add(
            MapEdgePortalReservation(
                edge = "west",
                minTx = 0,
                maxTx = MAP_EDGE_PORTAL_RESERVED_TILES,
                surfaceTy = westSurfY,
                biome = westBiome,
                status = "active_dormant_side_monolith"
            )
        )
        world.edgePortals.add(
            MapEdgePortalReservation(
                edge = "east",
                minTx = (w - 1 - MAP_EDGE_PORTAL_RESERVED_TILES).coerceAtLeast(1),
                maxTx = w - 1,
                surfaceTy = eastSurfY,
                biome = eastBiome,
                status = "active_dormant_side_monolith"
            )
        )
    }

    private fun stampFlushSidePortalMonolith(
        world: WorldBuffers,
        isEastEdge: Boolean,
        surfY: Int,
        biome: BiomeId
    ) {
        val w = world.width
        val h = world.height
        if (surfY - 7 < 1 || surfY + 1 >= h - 1) return

        fun txAt(depthFromEdge: Int): Int = if (!isEastEdge) depthFromEdge else (w - 1 - depthFromEdge)

        // 1. Clean up any legacy inland portal blocks or flora across the 12-tile terrace (depthFromEdge in 1..11)
        for (depth in 1..MAP_EDGE_PORTAL_RESERVED_TILES) {
            val tx = txAt(depth)
            if (tx !in 1 until (w - 1)) continue
            for (dy in 1..7) {
                val ty = surfY - dy
                if (ty !in 1 until (h - 1)) continue
                val idx = ty * w + tx
                val bId = BlockId.fromInt(world.blocks[idx])
                if (depth <= 7 || bId == BlockId.PORTAL_MONOLITH || bId == BlockId.PORTAL_RIFT) {
                    world.blocks[idx] = BlockId.AIR.id
                    world.floraMeta[idx] = 0
                    if (bId == BlockId.PORTAL_MONOLITH || bId == BlockId.PORTAL_RIFT) {
                        world.walls[idx] = WallId.NONE.id
                    }
                    world.fluids[idx] = 0f
                    world.fluidTypes[idx] = FluidType.NONE.id
                    world.destroyedPixelCounts[idx] = 0
                    WorldEngine.resetTilePixels(world, idx)
                    world.markChunkDirtyAtTile(tx, ty)
                }
            }
            // Restore natural terrace surface block for inland tiles beyond the 5-tile C-bracket plinth (depth in 5..11)
            if (depth >= 5) {
                val surfIdx = surfY * w + tx
                val surfBlock = BlockId.fromInt(world.blocks[surfIdx])
                if (surfBlock == BlockId.PORTAL_MONOLITH || surfBlock == BlockId.PORTAL_RIFT || surfBlock == BlockId.AIR) {
                    val isDesert = biome == BiomeId.SCORCHED_DUNES
                    world.blocks[surfIdx] = if (isDesert) BlockId.SAND.id else BlockId.DIRT.id
                    world.floraMeta[surfIdx] = if (isDesert) 0 else WorldEngine.GRASS_OVERLAY_BIT
                    world.walls[surfIdx] = if (isDesert) WallId.SANDSTONE_WALL.id else WallId.DIRT_WALL.id
                    world.destroyedPixelCounts[surfIdx] = 0
                    WorldEngine.resetTilePixels(world, surfIdx)
                    world.surfaceHeights[tx] = surfY
                    world.markChunkDirtyAtTile(tx, surfY)
                }
            }
        }

        // 2. Ensure solid stone sub-foundation directly beneath the plinth (ty = surfY + 1, depthFromEdge in 0..4)
        val subTy = surfY + 1
        if (subTy in 1 until (h - 1)) {
            for (depth in 0..4) {
                val tx = txAt(depth)
                if (tx !in 0 until w) continue
                val idx = subTy * w + tx
                if (depth == 0) {
                    world.blocks[idx] = BlockId.BEDROCK.id
                } else if (world.blocks[idx] == BlockId.AIR.id) {
                    world.blocks[idx] = BlockId.BASALT.id
                }
                world.destroyedPixelCounts[idx] = 0
                WorldEngine.resetTilePixels(world, idx)
            }
        }

        fun setPortalStone(depthFromEdge: Int, ty: Int, runeAccentBit: Boolean = false) {
            val tx = txAt(depthFromEdge)
            if (tx !in 0 until w || ty !in 1 until (h - 1)) return
            val idx = ty * w + tx
            world.blocks[idx] = BlockId.PORTAL_MONOLITH.id
            // bit 0 = 0 (SOLID collision for entire C-shaped stone spine, plinth, and lintel)
            // bit 1 = 1 for carved runic emitter conduits
            world.floraMeta[idx] = if (runeAccentBit) 0x02 else 0x00
            world.walls[idx] = WallId.BASALT_WALL.id
            world.fluids[idx] = 0f
            world.fluidTypes[idx] = FluidType.NONE.id
            world.destroyedPixelCounts[idx] = 0
            WorldEngine.resetTilePixels(world, idx)
            world.markChunkDirtyAtTile(tx, ty)
        }

        // 3. Solid Base Plinth flush with screen edge (ty = surfY, depthFromEdge in 0..4)
        for (depth in 0..4) {
            val tx = txAt(depth)
            setPortalStone(depth, surfY, runeAccentBit = (depth == 1 || depth == 3))
            if (tx in 0 until w) {
                world.surfaceHeights[tx] = surfY
            }
        }

        // 4. Solid Vertical Dark-Stone Spine flush against screen edge (ty in surfY - 4..surfY - 1, depthFromEdge in 0..1)
        for (dy in 1..4) {
            val ty = surfY - dy
            // Outermost screen-edge column (depth = 0): heavy solid monolith spine
            setPortalStone(depthFromEdge = 0, ty = ty, runeAccentBit = false)
            // Inner spine column facing the portal veil (depth = 1): carved runic emitter column
            setPortalStone(depthFromEdge = 1, ty = ty, runeAccentBit = true)
        }

        // 5. Walk-Through Swirling Dull-Grey Portal Veil emanating outward from the stone spine (depthFromEdge in 2..3, ty in surfY - 4..surfY - 1)
        val eastFlag = if (isEastEdge) 0x10 else 0x00
        for (dy in 1..4) {
            val ty = surfY - dy
            val localY = (dy - 1) and 0x03 // 0 = bottom of veil, 3 = top of veil
            for (depth in 2..3) {
                val tx = txAt(depth)
                if (tx !in 1 until (w - 1) || ty !in 1 until (h - 1)) continue
                val distFromStone = (depth - 2) and 0x03 // 0 = emerging from stone spine, 1 = outer billowing veil front
                val idx = ty * w + tx
                world.blocks[idx] = BlockId.PORTAL_RIFT.id
                world.floraMeta[idx] = distFromStone or (localY shl 2) or eastFlag
                world.walls[idx] = if (distFromStone == 0) WallId.BASALT_WALL.id else WallId.NONE.id
                world.fluids[idx] = 0f
                world.fluidTypes[idx] = FluidType.NONE.id
                world.destroyedPixelCounts[idx] = 0
                WorldEngine.resetTilePixels(world, idx)
                world.markChunkDirtyAtTile(tx, ty)
            }
        }

        // 6. Solid Overhanging Upper Stone Lintel (ty = surfY - 5 for depth 0..4, and ty = surfY - 6 for depth 0..3)
        for (depth in 0..4) {
            setPortalStone(depth, surfY - 5, runeAccentBit = (depth == 1 || depth == 3))
        }
        for (depth in 0..3) {
            setPortalStone(depth, surfY - 6, runeAccentBit = (depth == 1 || depth == 2))
        }
    }

    /**
     * Packs furniture/station tile metadata:
     * bits 0..1: woodSpecies (0=Oak, 1=Birch, 2=Ironwood)
     * bits 2..3: dx offset from bottom-left origin (0..3)
     * bit 4: PLAYER_PLACED_BIT (0x10)
     * bit 5: DOOR_OPEN_BIT (0x20)
     * bits 6..7: dy offset upward from bottom-left origin (0..3)
     */
    fun packFurnitureMeta(species: Int, dx: Int, dy: Int, doorOpen: Boolean = false): Int {
        return (species and 0x03) or
            ((dx and 0x03) shl 2) or
            WorldEngine.PLAYER_PLACED_BIT or
            (if (doorOpen) WorldEngine.DOOR_OPEN_BIT else 0) or
            ((dy and 0x03) shl 6)
    }

    fun resolvePropOriginTile(world: WorldBuffers, tx: Int, ty: Int): PropOriginInfo {
        if (tx !in 0 until world.width || ty !in 0 until world.height) {
            return PropOriginInfo(tx, ty, 1, 1, BlockId.AIR, 0, 0)
        }
        val idx = ty * world.width + tx
        val blockId = BlockId.fromInt(world.blocks[idx])
        val meta = world.floraMeta[idx]
        val (fw, fh) = FurnitureRegistry.getFurnitureFootprint(blockId)
        if (fw == 1 && fh == 1) {
            return PropOriginInfo(tx, ty, 1, 1, blockId, meta and 0x03, meta)
        }
        val dx = (meta ushr 2) and 0x03
        val dy = (meta ushr 6) and 0x03
        val candidateOriginTx = (tx - dx).coerceIn(0, world.width - 1)
        val candidateOriginTy = (ty + dy).coerceIn(0, world.height - 1)
        val cIdx = candidateOriginTy * world.width + candidateOriginTx
        if (BlockId.fromInt(world.blocks[cIdx]) == blockId) {
            val cMeta = world.floraMeta[cIdx]
            return PropOriginInfo(
                originTx = candidateOriginTx,
                originTy = candidateOriginTy,
                width = fw,
                height = fh,
                blockId = blockId,
                species = cMeta and 0x03,
                meta = cMeta
            )
        }
        // Fallback scan for legacy 1x1-stamped stations/doors
        return PropOriginInfo(tx, ty, 1, 1, blockId, meta and 0x03, meta)
    }

    fun canPlaceMultiTileFurniture(
        world: WorldBuffers,
        originTx: Int,
        originTy: Int,
        blockId: BlockId
    ): Boolean {
        val (fw, fh) = FurnitureRegistry.getFurnitureFootprint(blockId)
        for (dy in 0 until fh) {
            val ty = originTy - dy
            if (ty !in 1 until (world.height - 1)) return false
            for (dx in 0 until fw) {
                val tx = originTx + dx
                if (tx !in 1 until (world.width - 1)) return false
                val existing = BlockId.fromInt(world.blocks[ty * world.width + tx])
                if (existing != BlockId.AIR) return false
            }
        }
        return true
    }

    fun stampMultiTileFurniture(
        world: WorldBuffers,
        originTx: Int,
        originTy: Int,
        blockId: BlockId,
        species: Int
    ) {
        val (fw, fh) = FurnitureRegistry.getFurnitureFootprint(blockId)
        for (dy in 0 until fh) {
            val ty = originTy - dy
            if (ty !in 1 until (world.height - 1)) continue
            for (dx in 0 until fw) {
                val tx = originTx + dx
                if (tx !in 1 until (world.width - 1)) continue
                val idx = ty * world.width + tx
                world.blocks[idx] = blockId.id
                world.destroyedPixelCounts[idx] = 0
                WorldEngine.resetTilePixels(world, idx)
                world.floraMeta[idx] = packFurnitureMeta(species, dx, dy, doorOpen = false)
                world.markChunkDirtyAtTile(tx, ty)
            }
        }
    }

    fun clearMultiTileFurniture(
        world: WorldBuffers,
        origin: PropOriginInfo,
        damageMap: MutableMap<Int, WholeBlockDamageRecord>? = null
    ) {
        for (dy in 0 until origin.height) {
            val ty = origin.originTy - dy
            if (ty !in 1 until (world.height - 1)) continue
            for (dx in 0 until origin.width) {
                val tx = origin.originTx + dx
                if (tx !in 1 until (world.width - 1)) continue
                val idx = ty * world.width + tx
                if (BlockId.fromInt(world.blocks[idx]) == origin.blockId) {
                    damageMap?.remove(idx)
                    evictOverlaySandFromTile(world, idx)
                    world.blocks[idx] = BlockId.AIR.id
                    world.floraMeta[idx] = 0
                    world.destroyedPixelCounts[idx] = 0
                    WorldEngine.resetTilePixels(world, idx)
                    world.markChunkDirtyAtTile(tx, ty)
                }
            }
        }
    }

    /**
     * Evicts any non-incorporated granular sand overlay from a tile (called on tile repair, chisel restore, or whole-block break).
     */
    fun evictOverlaySandFromTile(world: WorldBuffers, tileIdx: Int) {
        if (tileIdx !in 0 until world.totalTiles) return
        val base = tileIdx * PIXELS_PER_BLOCK_SIDE
        for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
            world.sandOverlayRows[base + py] = 0
        }
    }

    fun countOverlaySandPixels(world: WorldBuffers, tileIdx: Int): Int {
        if (tileIdx !in 0 until world.totalTiles) return 0
        val base = tileIdx * PIXELS_PER_BLOCK_SIDE
        var total = 0
        for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
            total += Integer.bitCount(world.sandOverlayRows[base + py] and 0xFF)
        }
        return total
    }

    /**
     * Web `sandPhysics.ts` `computePlayerSandHeadGuard`:
     * Protects the player's head/upper torso from being packed in when beneath a solid non-sand ceiling.
     */
    fun computePlayerSandHeadGuard(world: WorldBuffers, player: PlayerState): SandPlayerGuard? {
        val subSize = SUB_PIXEL_SIZE_PX.toFloat()
        val minGx = floor((player.x + 0.5f) / subSize).toInt()
        val maxGx = floor((player.x + player.width - 0.5f) / subSize).toInt()
        val headTopGy = floor(player.y / subSize).toInt()

        var hasSolidCeiling = false
        for (checkGy in max(0, headTopGy - 2) until headTopGy) {
            val ty = checkGy shr 3
            val py = checkGy and 7
            for (gx in minGx..maxGx) {
                val tx = gx shr 3
                if (tx !in 0 until world.width || ty !in 0 until world.height) {
                    hasSolidCeiling = true
                    break
                }
                val tIdx = ty * world.width + tx
                val bId = BlockId.fromInt(world.blocks[tIdx])
                if (bId != BlockId.AIR && bId != BlockId.SAND && GameRegistry.BLOCK_REGISTRY[bId]?.solid == true) {
                    if ((world.pixelRows[(tIdx shl 3) + py] and (1 shl (gx and 7))) == 0) {
                        hasSolidCeiling = true
                        break
                    }
                }
            }
            if (hasSolidCeiling) break
        }

        if (!hasSolidCeiling) return null
        return SandPlayerGuard(
            minGx = minGx - 1,
            maxGx = maxGx + 1,
            minGy = headTopGy,
            maxGy = floor((player.y + player.height * 0.72f) / subSize).toInt()
        )
    }

    /**
     * Web `sandPhysics.ts` `liftPlayerOutOfSettlingSand`:
     * Smoothly lifts the player up onto rising/settling sand grains so avalanches never bury or trap them.
     */
    fun liftPlayerOutOfSettlingSand(world: WorldBuffers, player: PlayerState): PlayerState {
        val subSize = SUB_PIXEL_SIZE_PX.toFloat()
        val minGx = floor((player.x + 0.1f) / subSize).toInt()
        val maxGx = floor((player.x + player.width - 0.1f) / subSize).toInt()
        val minGy = floor((player.y + 0.1f) / subSize).toInt()
        val maxGy = floor((player.y + player.height - 0.1f) / subSize).toInt()

        var overlapsSand = false
        for (gy in minGy..maxGy) {
            if (overlapsSand) break
            val ty = gy shr 3
            if (ty !in 0 until world.height) continue
            val py = gy and 7
            for (gx in minGx..maxGx) {
                val tx = gx shr 3
                if (tx !in 0 until world.width) continue
                val tIdx = ty * world.width + tx
                val bId = BlockId.fromInt(world.blocks[tIdx])
                val bit = 1 shl (gx and 7)
                val rowIdx = (tIdx shl 3) + py
                if (bId == BlockId.SAND && (world.pixelRows[rowIdx] and bit) == 0) {
                    overlapsSand = true
                    break
                }
                if (bId != BlockId.AIR && bId != BlockId.SAND && (world.sandOverlayRows[rowIdx] and bit) != 0) {
                    overlapsSand = true
                    break
                }
            }
        }
        if (!overlapsSand) return player

        for (step in 1..14) {
            val candidateY = player.y - step * subSize
            if (candidateY < TILE_SIZE) break
            val cMinGy = floor((candidateY + 0.1f) / subSize).toInt()
            val cMaxGy = floor((candidateY + player.height - 0.1f) / subSize).toInt()

            var blocked = false
            for (gy in cMinGy..cMaxGy) {
                if (blocked) break
                val ty = gy shr 3
                if (ty !in 0 until world.height) {
                    blocked = true
                    break
                }
                val py = gy and 7
                for (gx in minGx..maxGx) {
                    val tx = gx shr 3
                    if (tx !in 0 until world.width) {
                        blocked = true
                        break
                    }
                    val tIdx = ty * world.width + tx
                    val bId = BlockId.fromInt(world.blocks[tIdx])
                    val bit = 1 shl (gx and 7)
                    val rowIdx = (tIdx shl 3) + py
                    if (bId != BlockId.AIR && GameRegistry.BLOCK_REGISTRY[bId]?.solid == true) {
                        if ((world.pixelRows[rowIdx] and bit) == 0) {
                            blocked = true
                            break
                        }
                    }
                    if (bId != BlockId.AIR && bId != BlockId.SAND && (world.sandOverlayRows[rowIdx] and bit) != 0) {
                        blocked = true
                        break
                    }
                }
            }

            if (!blocked) {
                val neededLift = player.y - candidateY
                return player.copy(
                    y = player.y - min(neededLift, 6f),
                    vy = if (player.vy > 0f) 0f else player.vy,
                    onGround = true
                )
            }
        }
        return player
    }

    /**
     * Checks if shifting sand removed support beneath desert cacti, saplings, or berry bushes.
     */
    fun evaluateSandShiftFloraSupport(
        world: WorldBuffers,
        minTx: Int,
        maxTx: Int,
        minTy: Int,
        maxTy: Int,
        outDrops: MutableList<DroppedPixelEntity>
    ) {
        val w = world.width
        val h = world.height
        val x0 = minTx.coerceIn(1, w - 2)
        val x1 = maxTx.coerceIn(1, w - 2)
        val y0 = (minTy - 2).coerceIn(1, h - 2)
        val y1 = maxTy.coerceIn(1, h - 2)

        for (ty in y1 downTo y0) {
            for (tx in x0..x1) {
                val idx = ty * w + tx
                val bId = BlockId.fromInt(world.blocks[idx])
                if (bId != BlockId.CACTUS && bId != BlockId.TREE_SAPLING) continue
                val belowIdx = (ty + 1) * w + tx
                val belowId = BlockId.fromInt(world.blocks[belowIdx])
                val hasSupport = belowId == bId ||
                    (GameRegistry.BLOCK_REGISTRY[belowId]?.solid == true && world.destroyedPixelCounts[belowIdx] < 40)
                if (!hasSupport) {
                    val meta = world.floraMeta[idx]
                    val intact = (PIXELS_PER_FULL_BLOCK - world.destroyedPixelCounts[idx]).coerceAtLeast(1)
                    world.blocks[idx] = BlockId.AIR.id
                    world.floraMeta[idx] = 0
                    world.destroyedPixelCounts[idx] = 0
                    WorldEngine.resetTilePixels(world, idx)
                    world.markChunkDirtyAtTile(tx, ty)

                    val dropItemId = if (bId == BlockId.TREE_SAPLING) {
                        FurnitureRegistry.getTreeSeedItemIdForSpecies(meta)
                    } else {
                        "cactus_pixels"
                    }
                    val dropCount = if (bId == BlockId.TREE_SAPLING) 1 else intact
                    val bMeta = GameRegistry.BLOCK_REGISTRY[bId]
                    outDrops.add(
                        DroppedPixelEntity(
                            id = "sandflora_${System.nanoTime()}_$idx",
                            pixelItemId = dropItemId,
                            pixelCount = dropCount,
                            x = (tx + 0.5f) * TILE_SIZE,
                            y = (ty + 0.5f) * TILE_SIZE,
                            vx = (Random.nextFloat() - 0.5f) * 1.8f,
                            vy = -1.8f,
                            colorHex = bMeta?.primaryColorHex ?: 0xFF3A7840,
                            accentColorHex = bMeta?.accentColorHex ?: 0xFF8ED16B
                        )
                    )
                    if (bId == BlockId.CACTUS && (meta and WorldEngine.BERRY_RIPE_BIT) != 0) {
                        outDrops.add(
                            DroppedPixelEntity(
                                id = "cfruit_shift_${System.nanoTime()}_$idx",
                                pixelItemId = "cactus_fruit",
                                pixelCount = 1,
                                x = (tx + 0.5f) * TILE_SIZE,
                                y = (ty + 0.35f) * TILE_SIZE,
                                vx = (Random.nextFloat() - 0.5f) * 2.0f,
                                vy = -2.4f,
                                colorHex = 0xFFE11D48,
                                accentColorHex = 0xFFFDA4AF
                            )
                        )
                    }
                }
            }
        }
    }

    /**
     * Daily dawn (6:00 AM) berry regrowth: each harvested Grasslands berry bush cluster
     * has a 20% chance to regrow ripe ruby berries.
     */
    fun respawnGrasslandsBerryBushes(world: WorldBuffers): Int {
        val w = world.width
        val h = world.height
        val visited = HashSet<Int>()
        var regrownClusters = 0

        for (ty in 2 until (h - 2)) {
            for (tx in 2 until (w - 2)) {
                val idx = ty * w + tx
                if (idx in visited) continue
                if (BlockId.fromInt(world.blocks[idx]) != BlockId.BERRY_BUSH) continue
                val cluster = resolveConnectedBushTiles(world, tx, ty)
                var hasAnyUnripe = false
                for (tIdx in cluster) {
                    visited.add(tIdx)
                    if ((world.floraMeta[tIdx] and WorldEngine.BERRY_RIPE_BIT) == 0) {
                        hasAnyUnripe = true
                    }
                }
                if (hasAnyUnripe && Random.nextFloat() < 0.20f) {
                    regrownClusters++
                    for (tIdx in cluster) {
                        world.floraMeta[tIdx] = world.floraMeta[tIdx] or WorldEngine.BERRY_RIPE_BIT
                        world.markChunkDirtyAtTile(tIdx % w, tIdx / w)
                    }
                }
            }
        }
        return regrownClusters
    }

    /**
     * Flood-fills a connected multi-tile BERRY_BUSH shrub cluster (1x1, 2x2, or 3x2).
     */
    fun resolveConnectedBushTiles(world: WorldBuffers, startTx: Int, startTy: Int): List<Int> {
        val w = world.width
        val h = world.height
        val startIdx = startTy * w + startTx
        if (BlockId.fromInt(world.blocks[startIdx]) != BlockId.BERRY_BUSH) return emptyList()
        val result = ArrayList<Int>(6)
        val queue = ArrayDeque<Int>()
        val seen = HashSet<Int>()
        queue.add(startIdx)
        seen.add(startIdx)
        while (queue.isNotEmpty() && result.size < 12) {
            val cur = queue.removeFirst()
            result.add(cur)
            val cx = cur % w
            val cy = cur / w
            val neighbors = intArrayOf(
                if (cx > 1) cur - 1 else -1,
                if (cx < w - 2) cur + 1 else -1,
                if (cy > 1) cur - w else -1,
                if (cy < h - 2) cur + w else -1
            )
            for (n in neighbors) {
                if (n >= 0 && n !in seen && BlockId.fromInt(world.blocks[n]) == BlockId.BERRY_BUSH) {
                    seen.add(n)
                    queue.add(n)
                }
            }
        }
        return result
    }

    /**
     * Exact web `bucketActions.ts` 3x3 scoop + top-up + 5-tile spread pour with metal hazard gate.
     */
    fun executeBucketWorldAction(
        world: WorldBuffers,
        targetTx: Int,
        targetTy: Int,
        slot: InventorySlot,
        itemDef: ItemDefinition
    ): BucketWorldActionResult {
        val cfg = itemDef.bucketConfig
        if (cfg == null || targetTx !in 1 until (world.width - 1) || targetTy !in 1 until (world.height - 1)) {
            return BucketWorldActionResult(
                BucketActionStatus.NOOP, slot.fluidPayload, 0, FluidType.NONE,
                dirtyMinTx = targetTx, dirtyMaxTx = targetTx, dirtyMinTy = targetTy, dirtyMaxTy = targetTy
            )
        }

        val currentPayload = slot.fluidPayload?.takeIf { it.amountPixels > 0 && it.fluidType != FluidType.NONE }
        val currentAmount = currentPayload?.amountPixels ?: 0
        val currentType = currentPayload?.fluidType ?: FluidType.NONE

        val scoopOffsets = arrayOf(
            0 to 0, 0 to 1, -1 to 0, 1 to 0, 0 to -1,
            -1 to 1, 1 to 1, -1 to -1, 1 to -1
        )

        fun findNearbyFluid(): FluidType {
            for ((dx, dy) in scoopOffsets) {
                val tx = targetTx + dx
                val ty = targetTy + dy
                if (tx !in 1 until (world.width - 1) || ty !in 1 until (world.height - 1)) continue
                val tIdx = ty * world.width + tx
                val fType = FluidType.fromInt(world.fluidTypes[tIdx])
                if (world.fluids[tIdx] > 0f && fType != FluidType.NONE) {
                    if (currentType == FluidType.NONE || fType == currentType) return fType
                }
            }
            val cIdx = targetTy * world.width + targetTx
            val cf = FluidType.fromInt(world.fluidTypes[cIdx])
            return if (world.fluids[cIdx] > 0f && cf != FluidType.NONE) cf else FluidType.NONE
        }

        val nearbyFluid = findNearbyFluid()
        val wantsScoop = currentAmount < cfg.maxFluidPixels &&
            nearbyFluid != FluidType.NONE &&
            (currentType == FluidType.NONE || currentType == nearbyFluid)

        if (wantsScoop) {
            if (!ToolFramework.canBucketHoldFluid(itemDef, nearbyFluid)) {
                return BucketWorldActionResult(
                    status = BucketActionStatus.BLOCKED,
                    nextPayload = currentPayload,
                    movedPixels = 0,
                    fluidType = nearbyFluid,
                    message = "Needs Metal Bucket for ${nearbyFluid.displayName}!",
                    dirtyMinTx = targetTx, dirtyMaxTx = targetTx, dirtyMinTy = targetTy, dirtyMaxTy = targetTy
                )
            }
            var needed = cfg.maxFluidPixels - currentAmount
            var scooped = 0
            var minTx = targetTx
            var maxTx = targetTx
            var minTy = targetTy
            var maxTy = targetTy

            for ((dx, dy) in scoopOffsets) {
                if (needed <= 0) break
                val tx = targetTx + dx
                val ty = targetTy + dy
                if (tx !in 1 until (world.width - 1) || ty !in 1 until (world.height - 1)) continue
                val tIdx = ty * world.width + tx
                if (world.fluids[tIdx] <= 0f || FluidType.fromInt(world.fluidTypes[tIdx]) != nearbyFluid) continue

                val rowBase = tIdx * PIXELS_PER_BLOCK_SIDE
                var removedFromTile = 0
                for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                    if (needed <= 0) break
                    var mask = world.fluidRows[rowBase + py] and 0xFF
                    if (mask == 0) continue
                    for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                        if (needed <= 0) break
                        val bit = 1 shl px
                        if ((mask and bit) != 0) {
                            mask = mask and bit.inv()
                            needed--
                            scooped++
                            removedFromTile++
                        }
                    }
                    world.fluidRows[rowBase + py] = mask
                }
                if (removedFromTile > 0) {
                    world.syncTileFluidRatio(tIdx)
                    world.markChunkDirtyAtTile(tx, ty)
                    minTx = min(minTx, tx)
                    maxTx = max(maxTx, tx)
                    minTy = min(minTy, ty)
                    maxTy = max(maxTy, ty)
                }
            }

            if (scooped > 0) {
                return BucketWorldActionResult(
                    status = BucketActionStatus.SCOOPED,
                    nextPayload = FluidContainerPayload(nearbyFluid, currentAmount + scooped),
                    movedPixels = scooped,
                    fluidType = nearbyFluid,
                    dirtyMinTx = minTx, dirtyMaxTx = maxTx, dirtyMinTy = minTy, dirtyMaxTy = maxTy
                )
            }
        }

        // Pour path: spread across up to 5 tiles, preserving overflow remainder
        if (currentAmount > 0 && currentType != FluidType.NONE) {
            val pourOffsets = arrayOf(0 to 0, 0 to -1, -1 to 0, 1 to 0, 0 to 1)
            var remaining = currentAmount
            var poured = 0
            var minTx = targetTx
            var maxTx = targetTx
            var minTy = targetTy
            var maxTy = targetTy

            for ((dx, dy) in pourOffsets) {
                if (remaining <= 0) break
                val tx = targetTx + dx
                val ty = targetTy + dy
                if (tx !in 1 until (world.width - 1) || ty !in 1 until (world.height - 1)) continue
                val tIdx = ty * world.width + tx
                val existingType = FluidType.fromInt(world.fluidTypes[tIdx])
                if (existingType != FluidType.NONE && existingType != currentType && world.fluids[tIdx] > 0f) continue

                val added = world.addFluidSubPixels(tIdx, currentType, remaining)
                if (added > 0) {
                    remaining -= added
                    poured += added
                    world.markChunkDirtyAtTile(tx, ty)
                    minTx = min(minTx, tx)
                    maxTx = max(maxTx, tx)
                    minTy = min(minTy, ty)
                    maxTy = max(maxTy, ty)
                }
            }

            if (poured > 0) {
                return BucketWorldActionResult(
                    status = BucketActionStatus.POURED,
                    nextPayload = if (remaining > 0) FluidContainerPayload(currentType, remaining) else null,
                    movedPixels = poured,
                    fluidType = currentType,
                    dirtyMinTx = minTx, dirtyMaxTx = maxTx, dirtyMinTy = minTy, dirtyMaxTy = maxTy
                )
            }
        }

        return BucketWorldActionResult(
            BucketActionStatus.NOOP, currentPayload, 0, FluidType.NONE,
            dirtyMinTx = targetTx, dirtyMaxTx = targetTx, dirtyMinTy = targetTy, dirtyMaxTy = targetTy
        )
    }

    fun isSoftSwappableTerrainBlock(blockId: BlockId): Boolean {
        return blockId == BlockId.GRASS ||
            blockId == BlockId.DIRT ||
            blockId == BlockId.SAND ||
            blockId == BlockId.SNOW ||
            blockId == BlockId.PERMAFROST ||
            blockId == BlockId.FUNGAL_SOIL ||
            blockId == BlockId.LEAVES
    }

    fun isHeldResourceItem(itemDef: ItemDefinition?): Boolean {
        if (itemDef == null) return false
        return itemDef.category == ItemCategory.PIXEL_STACK ||
            itemDef.placesBlockId != null ||
            itemDef.placesWallId != null
    }

    fun computeWholeBlockMaxHp(blockId: BlockId): Float {
        val bMeta = GameRegistry.BLOCK_REGISTRY[blockId] ?: return 40f
        return max(
            18f,
            (bMeta.hardness * 2.6f +
                bMeta.pixelHp * 22f +
                bMeta.materialResistance * 24f +
                bMeta.requiredWorldTier * 60f).roundToInt().toFloat()
        )
    }

    fun applyWholeBlockSwingHit(
        world: WorldBuffers,
        damageMap: MutableMap<Int, WholeBlockDamageRecord>,
        softTerrainSwapMode: Boolean,
        pivotX: Float,
        pivotY: Float,
        aimAngleRad: Float,
        preferredTx: Int,
        preferredTy: Int,
        swingStats: ResolvedSwingStats,
        activeItem: ItemDefinition?,
        activeWeather: WeatherId,
        unlockedWorldTier: Int,
        outParticles: MutableList<CombatParticleEntity>,
        nowMs: Long
    ): WholeBlockHitResult? {
        val arcHalfRad = (swingStats.arcDegrees * 0.5f) * (PI.toFloat() / 180f)
        val reachTiles = if (softTerrainSwapMode) {
            max(swingStats.reachTiles, (activeItem?.reachTiles ?: 5.5f) + 0.5f)
        } else {
            swingStats.reachTiles
        }
        val outerRadiusPx = reachTiles * TILE_SIZE

        fun isEligible(tx: Int, ty: Int): Boolean {
            if (tx !in 1 until (world.width - 1) || ty !in 1 until (world.height - 1)) return false
            val idx = ty * world.width + tx
            val bId = BlockId.fromInt(world.blocks[idx])
            if (bId == BlockId.AIR ||
                bId == BlockId.BEDROCK ||
                bId == BlockId.PORTAL_MONOLITH ||
                bId == BlockId.PORTAL_RIFT
            ) return false
            val playerPlaced = (world.floraMeta[idx] and WorldEngine.PLAYER_PLACED_BIT) != 0 ||
                FurnitureRegistry.isFurnitureBlockId(bId) ||
                bId == BlockId.TORCH
            return if (!softTerrainSwapMode) {
                playerPlaced
            } else {
                !playerPlaced && isSoftSwappableTerrainBlock(bId)
            }
        }

        var chosenTx = -1
        var chosenTy = -1

        if (isEligible(preferredTx, preferredTy)) {
            val cx = (preferredTx + 0.5f) * TILE_SIZE
            val cy = (preferredTy + 0.5f) * TILE_SIZE
            if (hypot(cx - pivotX, cy - pivotY) <= outerRadiusPx + TILE_SIZE * 0.6f) {
                chosenTx = preferredTx
                chosenTy = preferredTy
            }
        }

        if (chosenTx == -1 && !softTerrainSwapMode) {
            val minTx = max(1, floor((pivotX - outerRadiusPx) / TILE_SIZE).toInt())
            val maxTx = min(world.width - 2, floor((pivotX + outerRadiusPx) / TILE_SIZE).toInt())
            val minTy = max(1, floor((pivotY - outerRadiusPx) / TILE_SIZE).toInt())
            val maxTy = min(world.height - 2, floor((pivotY + outerRadiusPx) / TILE_SIZE).toInt())
            var bestScore = Float.POSITIVE_INFINITY
            for (ty in minTy..maxTy) {
                for (tx in minTx..maxTx) {
                    if (!isEligible(tx, ty)) continue
                    val cx = (tx + 0.5f) * TILE_SIZE
                    val cy = (ty + 0.5f) * TILE_SIZE
                    val dx = cx - pivotX
                    val dy = cy - pivotY
                    val dist = hypot(dx, dy)
                    if (dist > outerRadiusPx + TILE_SIZE * 0.45f) continue
                    val angleDiff = abs(atan2(sin(atan2(dy, dx) - aimAngleRad), cos(atan2(dy, dx) - aimAngleRad)))
                    if (angleDiff > arcHalfRad + 0.25f) continue
                    val score = dist + angleDiff * 48f
                    if (score < bestScore) {
                        bestScore = score
                        chosenTx = tx
                        chosenTy = ty
                    }
                }
            }
        }

        if (chosenTx == -1) return null

        val propOrigin = if (!softTerrainSwapMode) {
            resolvePropOriginTile(world, chosenTx, chosenTy)
        } else {
            val idx = chosenTy * world.width + chosenTx
            PropOriginInfo(chosenTx, chosenTy, 1, 1, BlockId.fromInt(world.blocks[idx]), 0, world.floraMeta[idx])
        }

        val tileIdx = propOrigin.originTy * world.width + propOrigin.originTx
        val blockId = BlockId.fromInt(world.blocks[tileIdx])
        val tileMeta = world.floraMeta[tileIdx]
        val blockMeta = GameRegistry.BLOCK_REGISTRY[blockId] ?: return null

        if (softTerrainSwapMode && blockMeta.requiredWorldTier > unlockedWorldTier) {
            return WholeBlockHitResult(
                hit = false, broken = false,
                blockedReason = "Requires Tier ${blockMeta.requiredWorldTier} Unlock",
                tx = propOrigin.originTx, ty = propOrigin.originTy, tileIdx = tileIdx,
                blockId = blockId, tileMeta = tileMeta, damageRatio = 0f, remainingIntactPixels = 0,
                dirtyMinTx = propOrigin.originTx, dirtyMaxTx = propOrigin.originTx + propOrigin.width - 1,
                dirtyMinTy = propOrigin.originTy - propOrigin.height + 1, dirtyMaxTy = propOrigin.originTy
            )
        }

        var synergyMult = if (softTerrainSwapMode) 1.15f else 1.0f
        if (!softTerrainSwapMode && activeItem != null) {
            if (blockMeta.preferredTool == activeItem.category) synergyMult *= 1.55f
            else if (activeItem.utilityKind == UtilityToolKind.SHOVEL && isSoftSwappableTerrainBlock(blockId)) {
                synergyMult *= activeItem.granularBonusMult
            } else {
                synergyMult *= 1.2f
            }
            if (blockMeta.weatherVulnerability?.weather == activeWeather) {
                synergyMult *= blockMeta.weatherVulnerability.multiplier
            }
            if (blockMeta.preferredElement != null && blockMeta.preferredElement == swingStats.element) {
                synergyMult *= 1.4f
            }
        }

        val maxHp = computeWholeBlockMaxHp(blockId)
        var rec = damageMap[tileIdx]
        if (rec == null || rec.blockId != blockId || nowMs - rec.lastHitTimeMs > 6500L) {
            rec = WholeBlockDamageRecord(damage = 0f, maxHp = maxHp, lastHitTimeMs = nowMs, shakeUntilMs = 0L, blockId = blockId)
        }

        val swingDamage = if (softTerrainSwapMode) {
            18f * synergyMult
        } else {
            max(8f, (swingStats.toolPower * 0.5f + swingStats.damage * 0.7f) * synergyMult)
        }

        rec.damage += swingDamage
        rec.lastHitTimeMs = nowMs
        rec.shakeUntilMs = nowMs + 145L

        for (py in 0 until propOrigin.height) {
            val segY = propOrigin.originTy - py
            if (segY !in 0 until world.height) continue
            for (px in 0 until propOrigin.width) {
                val segX = propOrigin.originTx + px
                if (segX !in 0 until world.width) continue
                val segIdx = segY * world.width + segX
                if (BlockId.fromInt(world.blocks[segIdx]) == blockId) {
                    damageMap[segIdx] = rec
                }
            }
        }

        val broken = rec.damage >= maxHp
        val damageRatio = (rec.damage / maxHp).coerceIn(0f, 1f)

        val isWood = blockId == BlockId.WOOD || blockId == BlockId.WOOD_PLANK || FurnitureRegistry.isFurnitureBlockId(blockId)
        val woodCols = if (isWood) FurnitureRegistry.getWoodDropColors(tileMeta) else null
        val pCol = woodCols?.first ?: blockMeta.primaryColorHex
        val aCol = woodCols?.third ?: blockMeta.accentColorHex
        val cx = (chosenTx + 0.5f) * TILE_SIZE
        val cy = (chosenTy + 0.5f) * TILE_SIZE
        val count = if (broken) 7 else 3
        for (i in 0 until count) {
            outParticles.add(
                CombatParticleEntity(
                    x = cx + (Random.nextFloat() - 0.5f) * 10f,
                    y = cy + (Random.nextFloat() - 0.5f) * 10f,
                    vx = (Random.nextFloat() - 0.5f) * (if (broken) 3.8f else 2.4f),
                    vy = -Random.nextFloat() * (if (broken) 2.8f else 1.8f) - 0.4f,
                    sizePx = if (broken) 2.6f else 2.1f,
                    colorHex = if (i % 2 == 0) pCol else aCol,
                    ttlMs = if (broken) 340L else 230L,
                    maxTtlMs = if (broken) 340L else 230L,
                    gravity = 0.16f
                )
            )
        }

        return WholeBlockHitResult(
            hit = true,
            broken = broken,
            tx = propOrigin.originTx,
            ty = propOrigin.originTy,
            tileIdx = tileIdx,
            blockId = blockId,
            tileMeta = tileMeta,
            damageRatio = damageRatio,
            remainingIntactPixels = (PIXELS_PER_FULL_BLOCK - world.destroyedPixelCounts[tileIdx]).coerceAtLeast(0),
            dirtyMinTx = propOrigin.originTx,
            dirtyMaxTx = propOrigin.originTx + propOrigin.width - 1,
            dirtyMinTy = propOrigin.originTy - propOrigin.height + 1,
            dirtyMaxTy = propOrigin.originTy
        )
    }

    /**
     * Exact web `enemyEngine.ts` `pickEnemyArchetypeForTile` + safe-zone offscreen spawner.
     */
    fun pickEnemyArchetypeForTile(
        world: WorldBuffers,
        tx: Int,
        ty: Int,
        sunBrightness: Float
    ): String {
        val clampedTx = tx.coerceIn(0, world.width - 1)
        val surfaceTy = world.surfaceHeights[clampedTx]
        val isDaytime = sunBrightness >= 0.42f

        if (ty <= surfaceTy + 4) {
            val surfaceBiome = WorldEngine.getBiomeAtTile(clampedTx, surfaceTy, world.width, world.height, world.desertOnWest)
            return when (surfaceBiome) {
                BiomeId.SCORCHED_DUNES -> {
                    if (isDaytime) "dune_scorpion"
                    else if (Random.nextFloat() < 0.55f) "scarab_flyer" else "dune_scorpion"
                }
                BiomeId.VERDANT_FRONTIER, BiomeId.FROSTPEAK_TUNDRA -> {
                    if (isDaytime) "briar_beetle"
                    else if (Random.nextFloat() < 0.65f) "timber_fang" else "night_wraith"
                }
                else -> if (isDaytime) "meadow_slime" else "night_wraith"
            }
        }

        val depthRatio = ty.toFloat() / world.height.toFloat()
        val tileBiome = WorldEngine.getBiomeAtTile(clampedTx, ty, world.width, world.height, world.desertOnWest)
        return when {
            tileBiome == BiomeId.OBSIDIAN_UNDERWORLD || depthRatio >= 0.78f ->
                if (Random.nextFloat() < 0.52f) "magma_imp" else "basalt_brute"
            tileBiome == BiomeId.MYCELIAL_ABYSS || depthRatio >= 0.54f ->
                if (Random.nextFloat() < 0.52f) "spore_stalker" else "abyssal_floater"
            tileBiome == BiomeId.CRYSTAL_GROTTOS || depthRatio >= 0.31f ->
                if (Random.nextFloat() < 0.62f) "quartz_sentinel" else "cavern_bat"
            else ->
                if (Random.nextFloat() < 0.52f) "cavern_bat" else "granite_crawler"
        }
    }

    private fun isNearPlacedBed(world: WorldBuffers, tx: Int, ty: Int, radiusTiles: Int): Boolean {
        val minTx = max(0, tx - radiusTiles)
        val maxTx = min(world.width - 1, tx + radiusTiles)
        val minTy = max(0, ty - radiusTiles)
        val maxTy = min(world.height - 1, ty + radiusTiles)
        val rSq = radiusTiles * radiusTiles
        for (y in minTy..maxTy) {
            val rowBase = y * world.width
            for (x in minTx..maxTx) {
                if (world.blocks[rowBase + x] == BlockId.BED.id) {
                    val dx = x - tx
                    val dy = y - ty
                    if (dx * dx + dy * dy <= rSq) return true
                }
            }
        }
        return false
    }

    private fun isTilePassableForSpawn(world: WorldBuffers, tx: Int, ty: Int): Boolean {
        if (tx !in 2 until (world.width - 2) || ty !in 2 until (world.height - 2)) return false
        val idx = ty * world.width + tx
        val blockId = BlockId.fromInt(world.blocks[idx])
        val meta = world.floraMeta[idx]
        if (GameRegistry.resolveBlockCollisionMode(blockId, meta) != BlockCollisionMode.NONE) return false
        if (blockId == BlockId.CACTUS || blockId == BlockId.TORCH) return false
        val fluid = if (world.fluids[idx] > 0.08f) FluidType.fromInt(world.fluidTypes[idx]) else FluidType.NONE
        if (fluid == FluidType.MAGMA || fluid == FluidType.ACID) return false
        return true
    }

    private fun hasSolidFootingAt(world: WorldBuffers, tx: Int, ty: Int): Boolean {
        if (tx !in 0 until world.width || ty !in 0 until world.height) return false
        val idx = ty * world.width + tx
        val mode = GameRegistry.resolveBlockCollisionMode(BlockId.fromInt(world.blocks[idx]), world.floraMeta[idx])
        return mode == BlockCollisionMode.SOLID || mode == BlockCollisionMode.PLATFORM_WALKTHROUGH
    }

    fun trySpawnEnemyParity(
        world: WorldBuffers,
        enemies: MutableList<EnemyEntity>,
        player: PlayerState,
        cameraX: Float,
        cameraY: Float,
        viewWorldW: Float,
        viewWorldH: Float,
        sunBrightness: Float
    ) {
        // Enemy spawning is disabled; only desert cacti deal contact damage to the player.
        enemies.clear()
        return

        val playerCenterTx = floor((player.x + player.width * 0.5f) / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
        val playerCenterTy = floor((player.y + player.height * 0.5f) / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
        val playerSurfaceTy = world.surfaceHeights[playerCenterTx]
        val isDaytime = sunBrightness >= 0.42f
        val playerOnSurface = playerCenterTy <= playerSurfaceTy + 6
        val playerSurfaceBiome = WorldEngine.getBiomeAtTile(playerCenterTx, playerSurfaceTy, world.width, world.height, world.desertOnWest)

        if (isDaytime && playerOnSurface && playerSurfaceBiome == BiomeId.GRASSLANDS && enemies.size >= 2) {
            return
        }

        val spawnBedTx = floor(player.spawnX / TILE_SIZE).toInt()
        val spawnBedTy = floor(player.spawnY / TILE_SIZE).toInt()

        for (attempt in 0 until 26) {
            val dir = if (Random.nextBoolean()) 1 else -1
            val distX = Random.nextInt(MIN_SPAWN_DIST_TILES, MAX_SPAWN_DIST_TILES + 1)
            val tx = playerCenterTx + dir * distX
            if (tx !in 4 until (world.width - 4)) continue

            val ty = if (playerOnSurface && Random.nextFloat() < 0.78f) {
                world.surfaceHeights[tx] - 1
            } else {
                playerCenterTy + floor((Random.nextFloat() - 0.45f) * 24f).toInt()
            }
            if (ty !in 4 until (world.height - 4)) continue

            // Offscreen check with 2-tile margin
            val worldX = tx * TILE_SIZE.toFloat()
            val worldY = ty * TILE_SIZE.toFloat()
            if (worldX >= cameraX - TILE_SIZE * 2f &&
                worldX <= cameraX + viewWorldW + TILE_SIZE * 2f &&
                worldY >= cameraY - TILE_SIZE * 2f &&
                worldY <= cameraY + viewWorldH + TILE_SIZE * 2f
            ) {
                continue
            }

            // Safe-zone 1: never spawn inside enclosed shelter walls
            val wallHere = WallId.fromInt(world.walls[ty * world.width + tx])
            val wallAbove = WallId.fromInt(world.walls[(ty - 1) * world.width + tx])
            if (wallHere.isPlayerRoomWall || wallAbove.isPlayerRoomWall) continue

            // Safe-zone 2: 18-tile spawn/bed perimeter
            val dSpawnSq = (tx - spawnBedTx) * (tx - spawnBedTx) + (ty - spawnBedTy) * (ty - spawnBedTy)
            if (dSpawnSq <= SAFE_SPAWN_BED_RADIUS_TILES * SAFE_SPAWN_BED_RADIUS_TILES) continue
            if (isNearPlacedBed(world, tx, ty, SAFE_SPAWN_BED_RADIUS_TILES)) continue

            val archetypeId = pickEnemyArchetypeForTile(world, tx, ty, sunBrightness)
            val def = GameRegistry.ENEMY_ARCHETYPES[archetypeId] ?: continue

            val isFlyer = def.style == EnemyLocomotionStyle.FLYER
            var spawnTy = ty
            if (!isFlyer) {
                // Snap downward onto footing within 6 tiles
                var foundGround = false
                for (drop in 0..6) {
                    val checkTy = ty + drop
                    if (checkTy >= world.height - 3) break
                    if (isTilePassableForSpawn(world, tx, checkTy) &&
                        isTilePassableForSpawn(world, tx, checkTy - 1) &&
                        hasSolidFootingAt(world, tx, checkTy + 1)
                    ) {
                        spawnTy = checkTy
                        foundGround = true
                        break
                    }
                }
                if (!foundGround) continue
            } else {
                if (!isTilePassableForSpawn(world, tx, spawnTy) || !isTilePassableForSpawn(world, tx, spawnTy - 1)) {
                    continue
                }
            }

            val spawnWorldX = tx * TILE_SIZE + (TILE_SIZE - def.width) * 0.5f
            val spawnWorldY = (spawnTy + 1) * TILE_SIZE - def.height
            val dropCount = Random.nextInt(def.dropMin, def.dropMax + 1)

            enemies.add(
                EnemyEntity(
                    id = "enemy_${System.nanoTime()}_${enemies.size}",
                    archetypeId = def.id,
                    name = def.name,
                    x = spawnWorldX,
                    y = spawnWorldY,
                    width = def.width,
                    height = def.height,
                    style = def.style,
                    hp = def.maxHp,
                    maxHp = def.maxHp,
                    contactDamage = def.contactDamage,
                    defense = def.defense,
                    speed = def.speed,
                    jumpVy = def.jumpVy,
                    knockbackResistance = def.knockbackResistance,
                    isFlyer = isFlyer,
                    darkColorHex = def.darkColorHex,
                    secondaryColorHex = def.secondaryColorHex,
                    primaryColorHex = def.primaryColorHex,
                    accentColorHex = def.accentColorHex,
                    glowColorHex = def.glowColorHex,
                    dropItemId = def.dropItemId,
                    dropCount = dropCount,
                    facing = if (spawnWorldX < player.x) 1 else -1
                )
            )
            return
        }
    }
}
