package com.terraforge.excavation.engine

import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.model.*
import kotlin.math.*
import kotlin.random.Random

class WorldBuffers(
    val width: Int = WORLD_WIDTH,
    val height: Int = WORLD_HEIGHT
) {
    val totalTiles = width * height
    val blocks = IntArray(totalTiles)
    val walls = IntArray(totalTiles)
    val naturalWalls = IntArray(totalTiles)
    val destroyedPixelCounts = IntArray(totalTiles)
    val pixelRows = IntArray(totalTiles * PIXELS_PER_BLOCK_SIDE)
    val sandOverlayRows = IntArray(totalTiles * PIXELS_PER_BLOCK_SIDE)
    val fluidRows = IntArray(totalTiles * PIXELS_PER_BLOCK_SIDE)
    val floraMeta = IntArray(totalTiles)
    val fluids = FloatArray(totalTiles)
    val fluidTypes = IntArray(totalTiles)
    val surfaceHeights = IntArray(width)
    val lightLevels = FloatArray(totalTiles) { 1f }
    val subPixelLight = ByteArray(totalTiles * PIXELS_PER_FULL_BLOCK) { -1 }
    val tileLightColorRgb = IntArray(totalTiles) { 0xFFFDF8 }
    val tileLitSunBrightness = FloatArray(totalTiles) { -1f }
    val chunkBakedSunBrightness = FloatArray(CHUNKS_X * CHUNKS_Y) { -1f }
    var currentSunBrightness: Float = 1.0f
    var currentSkyTintRgb: Int = 0xFFFDF8
    val explored = IntArray(totalTiles)
    val dirtyChunks = BooleanArray(CHUNKS_X * CHUNKS_Y) { true }
    val geometryDirtyChunks = BooleanArray(CHUNKS_X * CHUNKS_Y) { true }
    var subPixelLightingDirty: Boolean = true

    // Wake-driven active physics bitsets for runtime sand and cellular fluid simulation
    val activePhysicsTiles = BooleanArray(totalTiles)
    val activePhysicsRowCounts = IntArray(height)
    var activePhysicsTotalCount: Int = 0
    val fluidMovedThisTick = BooleanArray(totalTiles)

    @Volatile
    var activeVolumetricShafts: List<VolumetricLightShaft> = emptyList()
    @Volatile
    var activeVolumetricEmitters: List<VolumetricPointEmitter> = emptyList()

    var seed: Int = 42815
    var desertOnWest: Boolean = true
    var spawnX: Float = (width / 2f) * TILE_SIZE
    var spawnY: Float = 55f * TILE_SIZE
    val edgePortals = mutableListOf<MapEdgePortalReservation>()

    fun wakePhysicsTile(tx: Int, ty: Int) {
        if (tx !in 1 until (width - 1) || ty !in 1 until (height - 1)) return
        val idx = ty * width + tx
        if (!activePhysicsTiles[idx]) {
            activePhysicsTiles[idx] = true
            activePhysicsRowCounts[ty]++
            activePhysicsTotalCount++
        }
    }

    fun sleepPhysicsTile(tx: Int, ty: Int) {
        if (tx !in 0 until width || ty !in 0 until height) return
        val idx = ty * width + tx
        if (activePhysicsTiles[idx]) {
            activePhysicsTiles[idx] = false
            activePhysicsRowCounts[ty] = (activePhysicsRowCounts[ty] - 1).coerceAtLeast(0)
            activePhysicsTotalCount = (activePhysicsTotalCount - 1).coerceAtLeast(0)
        }
    }

    fun wakePhysicsNeighborhood(tx: Int, ty: Int, radius: Int = 2) {
        val minNx = (tx - radius).coerceAtLeast(1)
        val maxNx = (tx + radius).coerceAtMost(width - 2)
        val minNy = (ty - radius).coerceAtLeast(1)
        val maxNy = (ty + radius).coerceAtMost(height - 2)
        for (ny in minNy..maxNy) {
            val rowOff = ny * width
            for (nx in minNx..maxNx) {
                val nIdx = rowOff + nx
                if (!activePhysicsTiles[nIdx]) {
                    activePhysicsTiles[nIdx] = true
                    activePhysicsRowCounts[ny]++
                    activePhysicsTotalCount++
                }
            }
        }
    }

    /**
     * Seeds activePhysicsTiles across all tiles containing sand, sand overlays, or fluids
     * (used on world load/generation so any unsettled tiles perform one verification pass and go to sleep).
     */
    fun seedActivePhysicsTiles() {
        activePhysicsTiles.fill(false)
        activePhysicsRowCounts.fill(0)
        activePhysicsTotalCount = 0
        for (ty in 2 until (height - 2)) {
            val rowOff = ty * width
            for (tx in 2 until (width - 2)) {
                val idx = rowOff + tx
                val bId = blocks[idx]
                val hasFluid = fluidTypes[idx] != FluidType.NONE.id || fluids[idx] > 0.005f
                var hasSand = bId == BlockId.SAND.id
                if (!hasSand) {
                    val rb = idx * PIXELS_PER_BLOCK_SIDE
                    for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                        if ((sandOverlayRows[rb + py] and 0xFF) != 0) {
                            hasSand = true
                            break
                        }
                    }
                }
                if (hasSand || hasFluid) {
                    wakePhysicsNeighborhood(tx, ty, 1)
                }
            }
        }
    }

    fun getSubPixelLightFloat(idx: Int, subX: Int, subY: Int): Float {
        val tx = idx % width
        val ty = idx / width
        val surfY = surfaceHeights[tx]
        val litSun = tileLitSunBrightness[idx]
        if (litSun < 0f && ty < surfY) {
            // Un-visited sky/canopy tile above the active lighting window: illuminate at full sky/dapple solar brightness
            return (currentSunBrightness * 0.94f).coerceIn(0.08f, 1.0f)
        }
        val subIdx = (idx shl 6) or ((subY and 7) shl 3) or (subX and 7)
        val raw = subPixelLight[subIdx].toInt() and 0xFF
        val base = (raw / 255f).coerceIn(0.04f, 1.0f)
        if (litSun < 0f) {
            return if (ty <= surfY + 3) {
                (base * currentSunBrightness).coerceIn(0.06f, 1.0f)
            } else {
                base
            }
        } else if (abs(litSun - currentSunBrightness) > 0.004f) {
            if (ty <= surfY + 3 && base <= litSun + 0.06f) {
                val ratio = currentSunBrightness / litSun.coerceAtLeast(0.10f)
                return (base * ratio).coerceIn(0.06f, 1.0f)
            }
        }
        return base
    }

    fun getEffectiveTileLight(idx: Int, tx: Int, ty: Int): Float {
        val surfY = surfaceHeights[tx]
        val litSun = tileLitSunBrightness[idx]
        if (litSun < 0f && ty < surfY) {
            return (currentSunBrightness * 0.94f).coerceIn(0.08f, 1.0f)
        }
        val rawLight = lightLevels[idx].coerceIn(0.04f, 1.0f)
        if (ty <= surfY + 3) {
            if (litSun < 0f) {
                return (rawLight * currentSunBrightness).coerceIn(0.07f, 1.0f)
            } else if (abs(litSun - currentSunBrightness) > 0.004f && rawLight <= litSun + 0.06f) {
                val ratio = currentSunBrightness / litSun.coerceAtLeast(0.10f)
                return (rawLight * ratio).coerceIn(0.07f, 1.0f)
            }
        }
        return rawLight
    }

    fun getEffectiveTileTintRgb(idx: Int, tx: Int, ty: Int): Int {
        val litSun = tileLitSunBrightness[idx]
        val surfY = surfaceHeights[tx]
        if (ty <= surfY + 3 && (litSun < 0f || abs(litSun - currentSunBrightness) > 0.008f)) {
            return currentSkyTintRgb
        }
        return tileLightColorRgb[idx]
    }

    fun markChunkDirtyAtTile(tx: Int, ty: Int) {
        if (tx !in 0 until width || ty !in 0 until height) return
        val cx = tx / CHUNK_SIZE_TILES
        val cy = ty / CHUNK_SIZE_TILES
        fun dirtyChunk(ncx: Int, ncy: Int) {
            if (ncx in 0 until CHUNKS_X && ncy in 0 until CHUNKS_Y) {
                val cIdx = ncy * CHUNKS_X + ncx
                if (cIdx in dirtyChunks.indices) {
                    dirtyChunks[cIdx] = true
                    geometryDirtyChunks[cIdx] = true
                }
            }
        }
        dirtyChunk(cx, cy)
        val localX = tx % CHUNK_SIZE_TILES
        val localY = ty % CHUNK_SIZE_TILES
        if (localX == 0) dirtyChunk(cx - 1, cy)
        if (localX == CHUNK_SIZE_TILES - 1) dirtyChunk(cx + 1, cy)
        if (localY == 0) dirtyChunk(cx, cy - 1)
        if (localY == CHUNK_SIZE_TILES - 1) dirtyChunk(cx, cy + 1)
        subPixelLightingDirty = true
        wakePhysicsNeighborhood(tx, ty, 4)
    }

    fun markAllChunksDirty() {
        dirtyChunks.fill(true)
        geometryDirtyChunks.fill(true)
        chunkBakedSunBrightness.fill(-1f)
        subPixelLightingDirty = true
    }

    /**
     * Section 1: Cellular Fluid Sub-Pixel Index formula: fluidIdx = (idx << 6) | (py << 3) | px
     * Tile Fluid Fill Ratio: fluids[idx] = activeFluidSubPixels / 64.0
     */
    fun syncTileFluidRatio(idx: Int) {
        if (idx !in 0 until totalTiles) return
        val rowBase = idx * PIXELS_PER_BLOCK_SIDE
        var activeSubPixels = 0
        for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
            activeSubPixels += Integer.bitCount(fluidRows[rowBase + py] and 0xFF)
        }
        fluids[idx] = activeSubPixels / 64.0f
        if (activeSubPixels == 0) {
            fluidTypes[idx] = FluidType.NONE.id
        }
    }

    fun setTileFluidVolume(idx: Int, type: FluidType, ratio: Float) {
        if (idx !in 0 until totalTiles) return
        val rowBase = idx * PIXELS_PER_BLOCK_SIDE
        for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
            fluidRows[rowBase + py] = 0
        }
        val tx = idx % width
        val ty = idx / width
        val targetPixels = (ratio.coerceIn(0f, 1f) * PIXELS_PER_FULL_BLOCK).roundToInt()
        if (targetPixels <= 0 || type == FluidType.NONE) {
            fluids[idx] = 0f
            fluidTypes[idx] = FluidType.NONE.id
            wakePhysicsNeighborhood(tx, ty, 2)
            return
        }
        var placed = 0
        val bId = BlockId.fromInt(blocks[idx])
        val isSolidBlock = bId != BlockId.AIR && (GameRegistry.BLOCK_REGISTRY[bId]?.solid == true)
        for (py in (PIXELS_PER_BLOCK_SIDE - 1) downTo 0) {
            var mask = 0
            val destroyedRow = pixelRows[rowBase + py]
            val sandRow = sandOverlayRows[rowBase + py]
            for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                if (placed >= targetPixels) break
                val bit = 1 shl px
                val canOccupy = !isSolidBlock || ((destroyedRow and bit) != 0 && (sandRow and bit) == 0)
                if (canOccupy) {
                    mask = mask or bit
                    placed++
                }
            }
            fluidRows[rowBase + py] = mask
        }
        fluidTypes[idx] = type.id
        fluids[idx] = placed / 64.0f
        wakePhysicsNeighborhood(tx, ty, 2)
    }

    fun addFluidSubPixels(idx: Int, type: FluidType, count: Int): Int {
        if (idx !in 0 until totalTiles || count <= 0 || type == FluidType.NONE) return 0
        val rowBase = idx * PIXELS_PER_BLOCK_SIDE
        val bId = BlockId.fromInt(blocks[idx])
        val isSolidBlock = bId != BlockId.AIR && (GameRegistry.BLOCK_REGISTRY[bId]?.solid == true)
        var added = 0
        for (py in (PIXELS_PER_BLOCK_SIDE - 1) downTo 0) {
            var fMask = fluidRows[rowBase + py] and 0xFF
            val destroyedRow = pixelRows[rowBase + py]
            val sandRow = sandOverlayRows[rowBase + py]
            for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                if (added >= count) break
                val bit = 1 shl px
                if ((fMask and bit) != 0) continue
                val canOccupy = !isSolidBlock || ((destroyedRow and bit) != 0 && (sandRow and bit) == 0)
                if (canOccupy) {
                    fMask = fMask or bit
                    added++
                }
            }
            fluidRows[rowBase + py] = fMask
            if (added >= count) break
        }
        if (added > 0) {
            fluidTypes[idx] = type.id
            syncTileFluidRatio(idx)
            wakePhysicsNeighborhood(idx % width, idx / width, 2)
        }
        return added
    }
}

data class ResolvedGearStats(
    val totalDefense: Int,
    val miningMult: Float,
    val damageMult: Float,
    val arcMult: Float,
    val reachMult: Float,
    val speedMult: Float = 1f
)

data class ResolvedSwingStats(
    val isWeaponOrTool: Boolean,
    val toolPower: Int,
    val effectiveToolPower: Float,
    val damage: Int,
    val pixelCarveBudget: Int,
    val arcDegrees: Float,
    val reachTiles: Float,
    val colorHex: Long,
    val accentColorHex: Long,
    val element: ElementType = ElementType.PHYSICAL,
    val miningSpeedMult: Float = 1f,
    val weatherSynergyMult: Float = 1f,
    val effectiveCarveBudget: Float = 10f
)

object WorldEngine {
    const val PLAYER_PLACED_BIT = 0x10
    const val DOOR_OPEN_BIT = 0x20
    const val BERRY_RIPE_BIT = 0x40
    const val BUSH_TOP_ROW_BIT = 0x80
    const val CACTUS_BARREL_BIT = 0x100
    const val TREE_ATTACHMENT_BIT = 0x200
    const val GRASS_OVERLAY_BIT = 0x400
    const val GRASS_FLORA_SHIFT = 11
    const val GRASS_FLORA_MASK = 0x1800
    const val TREE_BRANCHED_V2_BIT = 0x2000
    const val TREE_CROWN_ROUNDED_V3_BIT = 0x4000

    private const val MAX_ROOM_INTERIOR_TILES = 1800

    fun hasGrassOverlay(world: WorldBuffers, idx: Int): Boolean {
        if (idx !in 0 until world.totalTiles) return false
        val bId = world.blocks[idx]
        return (bId == BlockId.DIRT.id && (world.floraMeta[idx] and GRASS_OVERLAY_BIT) != 0) ||
            bId == BlockId.GRASS.id
    }

    fun computeSunBrightness(worldTime: Float): Float {
        val normTime = ((worldTime % 1f) + 1f) % 1f
        val angle = normTime * (2f * PI.toFloat())
        val rawSin = sin(angle) // 0.0 at 06:00 Dawn (0.00), +1.0 at 12:00 Noon (0.25), 0.0 at 18:00 Dusk (0.50), -1.0 at 00:00 Midnight (0.75)
        // Smooth S-curve across dawn/dusk twilight buffers: 0.10f at deep dark midnight up to 1.00f at solar noon
        val normalized = ((rawSin + 1f) * 0.5f).coerceIn(0f, 1f)
        val curved = normalized * normalized * (3f - 2f * normalized)
        return (0.10f + curved * 0.90f).coerceIn(0.10f, 1.0f)
    }

    /**
     * Smoothly interpolates the ambient sky light RGB color temperature across:
     * - Solar Noon (sunBrightness >= 0.80f): Crisp Solar Ivory (255, 252, 240)
     * - Golden Hour Sunrise/Sunset (sunBrightness ~ 0.56f): Warm Sunset Amber-Gold (255, 194, 126)
     * - Twilight Buffer Gap (sunBrightness ~ 0.34f): Dusk Rose-Violet (178, 138, 204)
     * - Deep Dark Night (sunBrightness <= 0.10f): Nocturnal Midnight Blue-Indigo (88, 114, 182)
     */
    fun computeAmbientSkyTintRgb(sunBrightness: Float): Long {
        fun lerpInt(a: Int, b: Int, t: Float): Int = (a + (b - a) * t.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        val r: Int
        val g: Int
        val b: Int
        when {
            sunBrightness >= 0.56f -> {
                val t = ((sunBrightness - 0.56f) / 0.44f).coerceIn(0f, 1f)
                r = lerpInt(255, 255, t)
                g = lerpInt(194, 252, t)
                b = lerpInt(126, 240, t)
            }
            sunBrightness >= 0.34f -> {
                val t = ((sunBrightness - 0.34f) / 0.22f).coerceIn(0f, 1f)
                r = lerpInt(178, 255, t)
                g = lerpInt(138, 194, t)
                b = lerpInt(204, 126, t)
            }
            else -> {
                val t = ((sunBrightness - 0.10f) / 0.24f).coerceIn(0f, 1f)
                r = lerpInt(88, 178, t)
                g = lerpInt(114, 138, t)
                b = lerpInt(182, 204, t)
            }
        }
        return 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    /**
     * Section 3.1: Murmur3 32-bit Finalizer for 50/50 West/East Flank Parity
     */
    fun isDesertOnWestForSeed(seed: Int): Boolean {
        var h = seed xor -0x61c88647 // 0x9e3779b9
        h = (h xor (h ushr 16)) * -0x7a143595 // 0x85ebca6b
        h = (h xor (h ushr 13)) * -0x3d4d51cb // 0xc2b2ae35
        h = h xor (h ushr 16)
        return ((h xor seed) and 1) == 0
    }

    /**
     * Section 3.1 & 3.2: Horizontal Overworld & Vertical Subterranean Biome Partition
     */
    fun getBiomeAtTile(
        tx: Int,
        ty: Int,
        width: Int = WORLD_WIDTH,
        height: Int = WORLD_HEIGHT,
        desertOnWest: Boolean = true
    ): BiomeId {
        val undergroundThreshold = (0.31f * height).toInt() // 111
        val midAbyssY = (0.56f * height).toInt() // 201
        val underworldThreshold = (0.81f * height).toInt() // 291

        if (ty >= underworldThreshold) {
            return BiomeId.OBSIDIAN_UNDERWORLD
        }
        if (ty >= undergroundThreshold) {
            val splitX = width * 0.5f + sin(ty * 0.12f) * 18f
            return if (ty >= midAbyssY || tx >= splitX) {
                BiomeId.MYCELIAL_ABYSS
            } else {
                BiomeId.CRYSTAL_GROTTOS
            }
        }

        val westFlankEnd = (0.31f * width).toInt() // 130
        val eastFlankStart = (0.69f * width).toInt() // 289
        return when {
            tx < westFlankEnd -> if (desertOnWest) BiomeId.SCORCHED_DUNES else BiomeId.VERDANT_FRONTIER
            tx > eastFlankStart -> if (desertOnWest) BiomeId.VERDANT_FRONTIER else BiomeId.SCORCHED_DUNES
            else -> BiomeId.GRASSLANDS
        }
    }

    // 2D Value Noise & FBM (Section 3.3 & 3.4)
    private fun hash2D(ix: Int, iy: Int, seed: Int): Float {
        var n = ix * 374761393 + iy * 668265263 + seed * 1442695041
        n = (n xor (n ushr 13)) * 1274126177
        n = n xor (n ushr 16)
        return (n and 0x7fffffff).toFloat() / 2147483647.0f
    }

    private fun noise2D(x: Float, y: Float, seed: Int): Float {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val fx = x - ix
        val fy = y - iy
        val ux = fx * fx * (3f - 2f * fx)
        val uy = fy * fy * (3f - 2f * fy)
        val v00 = hash2D(ix, iy, seed)
        val v10 = hash2D(ix + 1, iy, seed)
        val v01 = hash2D(ix, iy + 1, seed)
        val v11 = hash2D(ix + 1, iy + 1, seed)
        val a = v00 + (v10 - v00) * ux
        val b = v01 + (v11 - v01) * ux
        return a + (b - a) * uy
    }

    fun fbm2D(x: Float, y: Float, seed: Int, octaves: Int): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            sum += noise2D(x * freq, y * freq, seed + i * 101) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2f
        }
        return if (norm > 0f) sum / norm else 0.5f
    }

    /**
     * Generates a complete 420x360 world following Section 3 + multi-pass full-world settling:
     * 1. Build base strata & 3-5 block SANDSTONE buffer beneath desert dunes (zero desert sand/walls/cacti yet).
     * 2. Carve caverns below desert buffer, scatter ores, add fluid basins & underground sand pockets, then spawn desert sand.
     * 3. Run Global Full-World Settling Pass 1 across all 420x360 tiles until all sand & fluids settle.
     * 4. Run Global Full-World Verification Settling Pass 2 for fluids & sand, then recompute settled surfaceHeights.
     * 5. Spawn desert background walls (at/below settled surface), desert cacti on settled sand, trees, landmarks & lighting.
     */
    fun generateWorld(
        seed: Int,
        onProgress: ((Float, String) -> Unit)? = null
    ): WorldBuffers {
        val world = WorldBuffers()
        world.seed = seed
        val desertOnWest = isDesertOnWestForSeed(seed)
        world.desertOnWest = desertOnWest

        val rng = Random(seed)
        val w = world.width
        val h = world.height
        val baseSurfaceY = (0.16f * h).toInt() // 57
        val undergroundThreshold = (0.31f * h).toInt() // 111
        val underworldThreshold = (0.81f * h).toInt() // 291
        val westFlankEnd = (0.31f * w).toInt() // 130
        val eastFlankStart = (0.69f * w).toInt() // 289
        val centerX = w / 2

        onProgress?.invoke(0.08f, "Shaping Strata & 3–5 Block Sandstone Buffer")

        // 1. Section 3.3: Surface Heightmap Formula
        for (x in 0 until w) {
            val n1 = fbm2D(x * 0.032f, 0f, seed, 3)
            val n2 = fbm2D(x * 0.100f, 10f, seed + 77, 2)
            val standardOffset = (n1 - 0.5f) * 22f + (n2 - 0.5f) * 7f
            val duneWave = sin(x * 0.048f + (seed % 31) * 0.4f) * 4.4f +
                sin(x * 0.024f + 1.4f) * 3.2f +
                (fbm2D(x * 0.036f, 5f, seed + 313, 2) - 0.5f) * 3.2f

            val duneBlend = if (desertOnWest) {
                ((westFlankEnd - x).toFloat() / 14f).coerceIn(0f, 1f)
            } else {
                ((x - eastFlankStart).toFloat() / 14f).coerceIn(0f, 1f)
            }

            val blendedOffset = (standardOffset * (1f - duneBlend * 0.78f) + duneWave * (duneBlend * 0.9f)).roundToInt()
            world.surfaceHeights[x] = (baseSurfaceY + blendedOffset).coerceIn(18, baseSurfaceY + 18)
        }

        // Spawn Plateau Flattening: for x in [centerX - 8 .. centerX + 8]
        val centerSurfY = world.surfaceHeights[centerX]
        for (x in (centerX - 8)..(centerX + 8)) {
            if (x in 0 until w) {
                world.surfaceHeights[x] = centerSurfY
            }
        }
        // Section 1: Flatten 14-Tile Map-Edge Portal Reserves at West (0..13) and East (406..419)
        val westPortalSurfY = world.surfaceHeights[MAP_EDGE_PORTAL_RESERVED_TILES]
        for (x in 0 until MAP_EDGE_PORTAL_RESERVED_TILES) {
            world.surfaceHeights[x] = westPortalSurfY
        }
        val eastPortalSurfY = world.surfaceHeights[w - MAP_EDGE_PORTAL_RESERVED_TILES - 1]
        for (x in (w - MAP_EDGE_PORTAL_RESERVED_TILES) until w) {
            world.surfaceHeights[x] = eastPortalSurfY
        }

        // Precompute per-column sand depths & 3–5 block Sandstone Buffer depths
        val localSandDepths = IntArray(w)
        val sandstoneBufferDepths = IntArray(w)
        val isDesertSurfaceCol = BooleanArray(w)
        for (tx in 0 until w) {
            val surfY = world.surfaceHeights[tx]
            val overworldBiome = getBiomeAtTile(tx, surfY, w, h, desertOnWest)
            isDesertSurfaceCol[tx] = (overworldBiome == BiomeId.SCORCHED_DUNES)

            val distIntoDesert = if (desertOnWest) (westFlankEnd - tx) else (tx - eastFlankStart)
            val rawSandDepth = 12 + (fbm2D(tx * 0.055f, 3f, seed + 411, 2) * 5f).roundToInt()
            val edgeTaper = ((distIntoDesert + 2).toFloat() / 9f).coerceIn(0f, 1f)
            localSandDepths[tx] = max(4, (rawSandDepth * (0.35f + 0.65f * edgeTaper)).roundToInt())
            // Guaranteed 3 to 5 block sandstone buffer beneath desert sand
            sandstoneBufferDepths[tx] = 3 + (fbm2D(tx * 0.085f, 11f, seed + 619, 2) * 2.99f).toInt().coerceIn(0, 2)
        }

        // 2. Section 3.4: Soil, 3-5 Block Desert Sandstone Buffer & Subterranean Strata
        //    (Desert surface SAND and Desert Background Walls are intentionally NOT placed yet!)
        for (tx in 0 until w) {
            val surfY = world.surfaceHeights[tx]
            val overworldBiome = getBiomeAtTile(tx, surfY, w, h, desertOnWest)
            val localSandDepth = localSandDepths[tx]
            val bufferDepth = sandstoneBufferDepths[tx]
            val grasslandsDirtDepth = 14 + (fbm2D(tx * 0.06f, 7f, seed + 517, 2) * 4f).roundToInt()
            val verdantDirtDepth = 7

            for (ty in 0 until h) {
                val idx = ty * w + tx
                if (ty == 0 || ty == h - 1 || tx == 0 || tx == w - 1) {
                    world.blocks[idx] = BlockId.BEDROCK.id
                    world.walls[idx] = if (ty >= underworldThreshold) WallId.BASALT_WALL.id else WallId.NONE.id
                    world.naturalWalls[idx] = world.walls[idx]
                    continue
                }
                if (ty < surfY) {
                    world.blocks[idx] = BlockId.AIR.id
                    world.walls[idx] = WallId.NONE.id
                    world.naturalWalls[idx] = WallId.NONE.id
                    continue
                }

                val depth = ty - surfY
                when {
                    ty >= underworldThreshold -> {
                        val isObsidian = fbm2D(tx * 0.14f, ty * 0.14f, seed + 505, 2) > 0.68f
                        world.blocks[idx] = if (isObsidian) BlockId.OBSIDIAN.id else BlockId.BASALT.id
                        world.walls[idx] = WallId.BASALT_WALL.id
                        world.naturalWalls[idx] = WallId.BASALT_WALL.id
                    }
                    ty >= undergroundThreshold -> {
                        val ugBiome = getBiomeAtTile(tx, ty, w, h, desertOnWest)
                        if (ugBiome == BiomeId.MYCELIAL_ABYSS) {
                            val isFungal = fbm2D(tx * 0.12f, ty * 0.12f, seed + 303, 2) > 0.42f
                            world.blocks[idx] = if (isFungal) BlockId.FUNGAL_SOIL.id else BlockId.STONE.id
                            world.walls[idx] = WallId.FUNGAL_WALL.id
                            world.naturalWalls[idx] = WallId.FUNGAL_WALL.id
                        } else {
                            world.blocks[idx] = BlockId.STONE.id
                            world.walls[idx] = WallId.CRYSTAL_WALL.id
                            world.naturalWalls[idx] = WallId.CRYSTAL_WALL.id
                        }
                    }
                    overworldBiome == BiomeId.SCORCHED_DUNES -> {
                        // Defer desert background walls until after sand settles (Stage 4)
                        world.walls[idx] = WallId.NONE.id
                        world.naturalWalls[idx] = WallId.NONE.id
                        world.blocks[idx] = when {
                            depth <= localSandDepth -> BlockId.AIR.id // Sand spawns after buffer & caverns are ready
                            depth <= localSandDepth + bufferDepth -> BlockId.SANDSTONE.id // 3-5 block Sandstone Buffer
                            depth <= localSandDepth + bufferDepth + 10 -> BlockId.SANDSTONE.id
                            else -> BlockId.STONE.id
                        }
                    }
                    depth == 0 -> {
                        world.blocks[idx] = BlockId.DIRT.id
                        val floraVariant = rng.nextInt(4)
                        world.floraMeta[idx] = GRASS_OVERLAY_BIT or (floraVariant shl GRASS_FLORA_SHIFT)
                        world.walls[idx] = WallId.NONE.id
                        world.naturalWalls[idx] = WallId.NONE.id
                    }
                    overworldBiome == BiomeId.VERDANT_FRONTIER -> {
                        world.blocks[idx] = if (depth <= verdantDirtDepth) BlockId.DIRT.id else BlockId.STONE.id
                        val wId = if (depth <= verdantDirtDepth) WallId.DIRT_WALL.id else WallId.STONE_WALL.id
                        world.walls[idx] = wId
                        world.naturalWalls[idx] = wId
                    }
                    else -> {
                        world.blocks[idx] = if (depth <= grasslandsDirtDepth) BlockId.DIRT.id else BlockId.STONE.id
                        val wId = if (depth <= grasslandsDirtDepth) WallId.DIRT_WALL.id else WallId.STONE_WALL.id
                        world.walls[idx] = wId
                        world.naturalWalls[idx] = wId
                    }
                }
            }
        }

        // 3. Carve Subterranean Caverns & Tunnels (preserving the 3–5 block desert sandstone buffer)
        repeat(165) {
            var cx = rng.nextInt(16, w - 16).toFloat()
            var cy = rng.nextInt(baseSurfaceY + 12, h - 10).toFloat()
            val steps = rng.nextInt(18, 44)
            var angle = rng.nextFloat() * (2f * PI.toFloat())
            for (s in 0 until steps) {
                val radius = rng.nextInt(2, 5)
                val icx = cx.roundToInt()
                val icy = cy.roundToInt()
                for (dy in -radius..radius) {
                    for (dx in -radius..radius) {
                        val dSq = dx * dx + dy * dy
                        if (dSq <= radius * radius) {
                            val tx = icx + dx
                            val ty = icy + dy
                            if (tx in 6 until (w - 6)) {
                                val minCavernTy = if (isDesertSurfaceCol[tx]) {
                                    world.surfaceHeights[tx] + localSandDepths[tx] + sandstoneBufferDepths[tx] + 1
                                } else {
                                    world.surfaceHeights[tx] + 7
                                }
                                if (ty in minCavernTy until (h - 6)) {
                                    world.blocks[ty * w + tx] = BlockId.AIR.id
                                }
                            }
                        }
                    }
                }
                angle += (rng.nextFloat() - 0.5f) * 0.85f
                cx = (cx + cos(angle) * 2.2f).coerceIn(10f, (w - 10).toFloat())
                cy = (cy + sin(angle) * 1.7f).coerceIn((baseSurfaceY + 10).toFloat(), (h - 8).toFloat())
            }
        }

        // 4. Scatter Ore Veins Across Strata
        fun scatterOre(blockId: BlockId, count: Int, minY: Int, maxY: Int, clusterRadius: Int) {
            repeat(count) {
                val cx = rng.nextInt(8, w - 8)
                val cy = rng.nextInt(minY.coerceAtLeast(baseSurfaceY + 4), maxY.coerceAtMost(h - 6))
                for (dy in -clusterRadius..clusterRadius) {
                    for (dx in -clusterRadius..clusterRadius) {
                        if (dx * dx + dy * dy <= clusterRadius * clusterRadius && rng.nextFloat() < 0.72f) {
                            val tx = cx + dx
                            val ty = cy + dy
                            if (tx in 4 until (w - 4) && ty in (world.surfaceHeights[tx] + 4) until (h - 5)) {
                                val idx = ty * w + tx
                                if (world.blocks[idx] != BlockId.AIR.id && world.blocks[idx] != BlockId.BEDROCK.id) {
                                    world.blocks[idx] = blockId.id
                                }
                            }
                        }
                    }
                }
            }
        }

        scatterOre(BlockId.COPPER_ORE, 120, baseSurfaceY + 6, undergroundThreshold + 30, 2)
        scatterOre(BlockId.IRON_ORE, 110, baseSurfaceY + 16, undergroundThreshold + 75, 2)
        scatterOre(BlockId.CRYO_ORE, 65, baseSurfaceY + 14, undergroundThreshold + 60, 2)
        scatterOre(BlockId.QUARTZ_CRYSTAL, 85, undergroundThreshold, underworldThreshold - 10, 2)
        scatterOre(BlockId.MYTHRIL_ORE, 75, undergroundThreshold + 15, underworldThreshold - 5, 2)
        scatterOre(BlockId.SPORE_CAP, 70, undergroundThreshold + 10, underworldThreshold - 10, 2)
        scatterOre(BlockId.COBALT_ORE, 68, undergroundThreshold + 45, underworldThreshold, 2)
        scatterOre(BlockId.INFERNAL_ORE, 75, underworldThreshold, h - 6, 2)

        onProgress?.invoke(0.20f, "Spawning Desert Dunes, Pockets & Fluid Basins")

        // 5. Populate Fluid Basins & Drainable Underground Sand Pockets Connected to Open Caverns
        for (tx in 24 until (w - 24) step 34) {
            if (abs(tx - centerX) <= 16) continue
            val surfY = world.surfaceHeights[tx]
            val biome = getBiomeAtTile(tx, surfY, w, h, desertOnWest)
            if ((biome == BiomeId.GRASSLANDS || biome == BiomeId.VERDANT_FRONTIER) && rng.nextFloat() < 0.55f) {
                for (dx in -3..3) {
                    val bx = (tx + dx).coerceIn(16, w - 16)
                    val by = world.surfaceHeights[bx]
                    for (depth in 0..(2 - abs(dx) / 2)) {
                        val py = by + depth
                        val idx = py * w + bx
                        world.blocks[idx] = BlockId.AIR.id
                        world.setTileFluidVolume(idx, FluidType.WATER, 0.92f)
                    }
                }
            }
        }
        // Underground cavern water pockets / basins
        for (tx in 18 until (w - 18) step 22) {
            for (ty in (baseSurfaceY + 26) until (underworldThreshold - 14) step 24) {
                val idx = ty * w + tx
                if (world.blocks[idx] == BlockId.AIR.id && world.blocks[(ty + 1) * w + tx] == BlockId.AIR.id) {
                    for (dy in 0..1) {
                        for (dx in -2..2) {
                            val px = (tx + dx).coerceIn(8, w - 8)
                            val py = (ty + dy).coerceIn(baseSurfaceY + 20, underworldThreshold - 10)
                            val pIdx = py * w + px
                            if (world.blocks[pIdx] == BlockId.AIR.id) {
                                world.setTileFluidVolume(pIdx, FluidType.WATER, 0.85f)
                            }
                        }
                    }
                    break
                }
            }
        }
        // Underworld magma pools
        for (tx in 14 until (w - 14)) {
            for (ty in (h - 22) until (h - 4)) {
                val idx = ty * w + tx
                if (world.blocks[idx] == BlockId.AIR.id && ty >= h - 14) {
                    world.setTileFluidVolume(idx, FluidType.MAGMA, 1.0f)
                }
            }
        }

        // Underground Sand Pockets connected to open caverns / pockets / basins (drain during Pass 1 & Pass 2)
        populateUndergroundSandPockets(
            world = world,
            localSandDepths = localSandDepths,
            sandstoneBufferDepths = sandstoneBufferDepths,
            isDesertSurfaceCol = isDesertSurfaceCol,
            underworldThreshold = underworldThreshold,
            rng = rng
        )

        // Spawn Desert Surface Sand ON TOP of the 3–5 block Sandstone Buffer
        for (tx in 0 until w) {
            if (!isDesertSurfaceCol[tx]) continue
            val surfY = world.surfaceHeights[tx]
            val localSandDepth = localSandDepths[tx]
            for (depth in 0..localSandDepth) {
                val ty = surfY + depth
                if (ty >= h - 5) break
                val idx = ty * w + tx
                if (world.blocks[idx] == BlockId.AIR.id && world.fluidTypes[idx] == FluidType.NONE.id) {
                    world.blocks[idx] = BlockId.SAND.id
                    world.destroyedPixelCounts[idx] = 0
                    resetTilePixels(world, idx)
                }
            }
        }

        // 6. Global Full-World Settling Pass 1: Settle all fluid & sand across every cavern, pocket & basin
        onProgress?.invoke(0.28f, "Settling World Sand & Fluids (Pass 1)")
        settleWorldSandAndFluidsPass(
            world = world,
            maxIterations = 200,
            progressBase = 0.28f,
            progressSpan = 0.32f,
            stageLabel = "Settling World Sand & Fluids (Pass 1)",
            onProgress = onProgress
        )

        // 7. Global Full-World Settling Pass 2: Perform another full pass of fluid & sand to verify equilibrium
        onProgress?.invoke(0.62f, "Verifying & Re-Settling Basins (Pass 2)")
        settleWorldSandAndFluidsPass(
            world = world,
            maxIterations = 160,
            progressBase = 0.62f,
            progressSpan = 0.22f,
            stageLabel = "Verifying & Re-Settling Basins (Pass 2)",
            onProgress = onProgress
        )

        // Recompute exact column surfaceHeights from the final settled terrain
        recomputeSettledSurfaceHeights(world)

        // 8. Post-Settling Desert Background Walls (strictly at & below final settled surface)
        onProgress?.invoke(0.86f, "Placing Desert Walls & Settled Flora")
        applyPostSettlingDesertBackgroundWalls(
            world = world,
            localSandDepths = localSandDepths,
            sandstoneBufferDepths = sandstoneBufferDepths,
            undergroundThreshold = undergroundThreshold
        )

        // 9. Section 2.3 Flora (spawned AFTER all sand & fluid have settled!):
        //    Saguaro & Barrel Cacti on settled desert sand, plus Grasslands/Verdant Trees & Bushes
        var nextFloraTx = MAP_EDGE_PORTAL_RESERVED_TILES + 4
        while (nextFloraTx < w - MAP_EDGE_PORTAL_RESERVED_TILES - 6) {
            if (abs(nextFloraTx - centerX) <= 9) {
                nextFloraTx += 4
                continue
            }
            val surfY = world.surfaceHeights[nextFloraTx]
            if (surfY <= 6 || surfY >= h - 6) {
                nextFloraTx += 3
                continue
            }
            val groundIdx = surfY * w + nextFloraTx
            val groundBlock = BlockId.fromInt(world.blocks[groundIdx])
            val biome = getBiomeAtTile(nextFloraTx, surfY, w, h, desertOnWest)

            when (biome) {
                BiomeId.SCORCHED_DUNES -> {
                    val isSettledFullSand = groundBlock == BlockId.SAND &&
                        world.destroyedPixelCounts[groundIdx] == 0 &&
                        world.fluids[groundIdx] <= 0.01f &&
                        world.blocks[(surfY - 1) * w + nextFloraTx] == BlockId.AIR.id &&
                        world.fluids[(surfY - 1) * w + nextFloraTx] <= 0.01f
                    if (isSettledFullSand && rng.nextFloat() < 0.54f) {
                        if (rng.nextFloat() < 0.68f) {
                            // Multi-tile Saguaro Cactus (1-3 tiles wide x 3-6 tiles tall)
                            plantSaguaroCactus(world, nextFloraTx, surfY - 1, rng)
                            nextFloraTx += rng.nextInt(6, 11)
                        } else {
                            // 1x1 Barrel Cactus (16x16 px)
                            plantBarrelCactus(world, nextFloraTx, surfY - 1)
                            nextFloraTx += rng.nextInt(4, 8)
                        }
                    } else {
                        nextFloraTx += 3
                    }
                }
                BiomeId.GRASSLANDS, BiomeId.VERDANT_FRONTIER -> {
                    if (hasGrassOverlay(world, groundIdx) && world.fluids[groundIdx] <= 0.01f) {
                        val roll = rng.nextFloat()
                        val treeChance = if (biome == BiomeId.VERDANT_FRONTIER) 0.56f else 0.38f
                        if (roll < treeChance) {
                            val sizeRoll = rng.nextFloat()
                            val sizeClass = when {
                                sizeRoll < 0.30f -> 0 // Small: trunk 4-6, canopy radius 2-3
                                sizeRoll < 0.80f -> 1 // Medium: trunk 7-10, canopy radius 3-4
                                else -> 2             // Giant: trunk 11-15, canopy radius 5-6
                            }
                            val species = when {
                                biome == BiomeId.VERDANT_FRONTIER && rng.nextFloat() < 0.35f -> 2 // Ironwood
                                rng.nextFloat() < 0.45f -> 1 // Birch
                                else -> 0 // Oak
                            }
                            plantOrganicTree(world, nextFloraTx, surfY - 1, species, sizeClass, rng)
                            val spacing = when (sizeClass) {
                                2 -> rng.nextInt(11, 15)
                                1 -> rng.nextInt(8, 12)
                                else -> rng.nextInt(6, 9)
                            }
                            nextFloraTx += spacing
                        } else if (roll < treeChance + 0.32f) {
                            val bushWidth = if (rng.nextFloat() < 0.55f) 2 else 3
                            if (canFitSurfaceCluster(world, nextFloraTx, bushWidth)) {
                                plantMultiTileBushCluster(world, nextFloraTx, surfY - 1, widthTiles = bushWidth, heightTiles = 2)
                                nextFloraTx += bushWidth + rng.nextInt(4, 8)
                            } else {
                                nextFloraTx += 3
                            }
                        } else {
                            nextFloraTx += 3
                        }
                    } else {
                        nextFloraTx += 3
                    }
                }
                else -> {
                    nextFloraTx += 4
                }
            }
        }

        // 10. Keep West/East 12-tile map-edge portal zones reserved & empty + stamp 1-tile 4-edge bedrock frame
        WorldParityEngine.buildMapEdgePortalReservations(world)
        WorldParityEngine.stampWorldBorderFrame(world, convertLegacyInnerBedrock = false)

        // 11. Spawn Clearing & Starter 2x2 Artisan Workbench
        val spawnSurfY = world.surfaceHeights[centerX]
        for (clearDy in 1..3) {
            val clearTy = (spawnSurfY - clearDy).coerceAtLeast(2)
            for (clearDx in -1..1) {
                val clearTx = (centerX + clearDx).coerceIn(2, w - 3)
                val clearIdx = clearTy * w + clearTx
                world.blocks[clearIdx] = BlockId.AIR.id
                world.floraMeta[clearIdx] = 0
                resetTilePixels(world, clearIdx)
            }
        }
        world.spawnX = centerX * TILE_SIZE.toFloat()
        world.spawnY = spawnSurfY * TILE_SIZE.toFloat() - 44f

        val wbTx = centerX + 3
        val wbTy = world.surfaceHeights[wbTx] - 1
        if (wbTy > 5 && WorldParityEngine.canPlaceMultiTileFurniture(world, wbTx, wbTy, BlockId.WORKBENCH)) {
            WorldParityEngine.stampMultiTileFurniture(world, wbTx, wbTy, BlockId.WORKBENCH, species = 0)
        } else if (wbTy > 4) {
            world.blocks[wbTy * w + wbTx] = BlockId.WORKBENCH.id
            world.floraMeta[wbTy * w + wbTx] = WorldParityEngine.packFurnitureMeta(0, 0, 0)
        }

        onProgress?.invoke(0.95f, "Illuminating Settled Terrain")
        updateLightingAndExploration(world, centerX, spawnSurfY - 1, sunBrightness = 0.9f)
        world.markAllChunksDirty()
        return world
    }

    /**
     * Lifts the player (and their spawnY if embedded) cleanly above any overlapping surface or solid sub-pixels
     * so the player never starts or loads partially sunk inside surface tiles.
     */
    fun resolveSafePlayerPosition(world: WorldBuffers, player: PlayerState): PlayerState {
        var safeY = player.y
        if (collidesWithSolidSubPixels(world, player.x, safeY, player.width, player.height)) {
            for (step in 1..(TILE_SIZE * 8)) {
                val candidateY = (player.y - step.toFloat()).coerceAtLeast(TILE_SIZE * 2f)
                if (!collidesWithSolidSubPixels(world, player.x, candidateY, player.width, player.height)) {
                    safeY = candidateY
                    break
                }
            }
            if (collidesWithSolidSubPixels(world, player.x, safeY, player.width, player.height)) {
                val tx = ((player.x + player.width * 0.5f) / TILE_SIZE).toInt().coerceIn(2, world.width - 3)
                safeY = world.surfaceHeights[tx] * TILE_SIZE.toFloat() - player.height
            }
        }
        var safeSpawnY = player.spawnY
        if (collidesWithSolidSubPixels(world, player.spawnX, safeSpawnY, player.width, player.height)) {
            val sTx = ((player.spawnX + player.width * 0.5f) / TILE_SIZE).toInt().coerceIn(2, world.width - 3)
            safeSpawnY = world.surfaceHeights[sTx] * TILE_SIZE.toFloat() - player.height
        }
        return player.copy(
            y = safeY,
            spawnY = safeSpawnY,
            vy = 0f,
            onGround = true
        )
    }

    private fun populateUndergroundSandPockets(
        world: WorldBuffers,
        localSandDepths: IntArray,
        sandstoneBufferDepths: IntArray,
        isDesertSurfaceCol: BooleanArray,
        underworldThreshold: Int,
        rng: Random
    ) {
        val w = world.width
        val h = world.height
        var placedPockets = 0
        for (tx in 16 until (w - 16) step 7) {
            val minPocketTy = if (isDesertSurfaceCol[tx]) {
                world.surfaceHeights[tx] + localSandDepths[tx] + sandstoneBufferDepths[tx] + 3
            } else {
                world.surfaceHeights[tx] + 20
            }
            val maxPocketTy = (underworldThreshold - 16).coerceAtLeast(minPocketTy + 4)
            if (minPocketTy >= maxPocketTy) continue

            // Search for cavern ceilings / upper cavern openings to seed drainable sand pockets
            for (ty in minPocketTy until maxPocketTy) {
                val idx = ty * w + tx
                val here = world.blocks[idx]
                val below1 = world.blocks[(ty + 1) * w + tx]
                val below2 = world.blocks[(ty + 2) * w + tx]
                val below3 = world.blocks[(ty + 3) * w + tx]
                if (here != BlockId.AIR.id &&
                    here != BlockId.SAND.id &&
                    below1 == BlockId.AIR.id &&
                    below2 == BlockId.AIR.id &&
                    below3 == BlockId.AIR.id
                ) {
                    val chance = if (isDesertSurfaceCol[tx]) 0.58f else 0.24f
                    if (rng.nextFloat() < chance) {
                        val halfW = rng.nextInt(1, 3)
                        val pocketH = rng.nextInt(2, 4)
                        for (dx in -halfW..halfW) {
                            val ptx = (tx + dx).coerceIn(8, w - 8)
                            val colSafeMinTy = if (isDesertSurfaceCol[ptx]) {
                                world.surfaceHeights[ptx] + localSandDepths[ptx] + sandstoneBufferDepths[ptx] + 2
                            } else {
                                world.surfaceHeights[ptx] + 14
                            }
                            for (dy in 0 until pocketH) {
                                val pty = ty - dy
                                if (pty < colSafeMinTy || pty >= h - 6) continue
                                val pIdx = pty * w + ptx
                                val curB = BlockId.fromInt(world.blocks[pIdx])
                                if ((curB == BlockId.STONE || curB == BlockId.SANDSTONE || curB == BlockId.FUNGAL_SOIL || curB == BlockId.AIR) &&
                                    world.fluidTypes[pIdx] == FluidType.NONE.id
                                ) {
                                    world.blocks[pIdx] = BlockId.SAND.id
                                    world.destroyedPixelCounts[pIdx] = 0
                                    resetTilePixels(world, pIdx)
                                }
                            }
                        }
                        placedPockets++
                        break
                    }
                }
            }
            if (placedPockets >= 42) break
        }
    }

    private fun recomputeSettledSurfaceHeights(world: WorldBuffers) {
        val w = world.width
        val h = world.height
        for (tx in 0 until w) {
            var settledY = (0.16f * h).toInt()
            for (ty in 4 until (h - 4)) {
                val idx = ty * w + tx
                if (world.blocks[idx] != BlockId.AIR.id || world.fluidTypes[idx] != FluidType.NONE.id) {
                    settledY = ty
                    break
                }
            }
            world.surfaceHeights[tx] = settledY
        }
    }

    private fun applyPostSettlingDesertBackgroundWalls(
        world: WorldBuffers,
        localSandDepths: IntArray,
        sandstoneBufferDepths: IntArray,
        undergroundThreshold: Int
    ) {
        val w = world.width
        val h = world.height
        for (tx in 0 until w) {
            val settledSurfY = world.surfaceHeights[tx]
            if (getBiomeAtTile(tx, settledSurfY, w, h, world.desertOnWest) != BiomeId.SCORCHED_DUNES) {
                continue
            }
            val sandstoneFloorDepth = localSandDepths[tx] + sandstoneBufferDepths[tx] + 10
            for (ty in 0 until undergroundThreshold.coerceAtMost(h - 4)) {
                val idx = ty * w + tx
                when {
                    ty < settledSurfY -> {
                        world.walls[idx] = WallId.NONE.id
                        world.naturalWalls[idx] = WallId.NONE.id
                    }
                    ty == settledSurfY && world.destroyedPixelCounts[idx] > 0 -> {
                        // Keep sloped surface sub-pixels clean against the sky
                        world.walls[idx] = WallId.NONE.id
                        world.naturalWalls[idx] = WallId.NONE.id
                    }
                    else -> {
                        val depth = ty - settledSurfY
                        val bId = BlockId.fromInt(world.blocks[idx])
                        val wallId = if (depth <= sandstoneFloorDepth || bId == BlockId.SAND || bId == BlockId.SANDSTONE) {
                            WallId.SANDSTONE_WALL.id
                        } else {
                            WallId.STONE_WALL.id
                        }
                        world.walls[idx] = wallId
                        world.naturalWalls[idx] = wallId
                    }
                }
            }
        }
    }

    private fun settleWorldSandAndFluidsPass(
        world: WorldBuffers,
        maxIterations: Int,
        progressBase: Float,
        progressSpan: Float,
        stageLabel: String,
        onProgress: ((Float, String) -> Unit)?
    ) {
        val w = world.width
        val h = world.height
        val total = world.totalTiles

        var activeCurr = BooleanArray(total)
        var activeNext = BooleanArray(total)
        var rowActiveCurr = BooleanArray(h)
        var rowActiveNext = BooleanArray(h)

        fun markActiveRegion(tx: Int, ty: Int) {
            val minNx = (tx - 1).coerceAtLeast(2)
            val maxNx = (tx + 1).coerceAtMost(w - 3)
            val minNy = (ty - 1).coerceAtLeast(3)
            val maxNy = (ty + 1).coerceAtMost(h - 4)
            for (ny in minNy..maxNy) {
                rowActiveNext[ny] = true
                val rOff = ny * w
                for (nx in minNx..maxNx) {
                    activeNext[rOff + nx] = true
                }
            }
        }

        // Seed every sand, overlay-sand, or fluid tile across the entire 420x360 world
        for (ty in 3 until (h - 3)) {
            val rOff = ty * w
            for (tx in 2 until (w - 2)) {
                val idx = rOff + tx
                val bId = world.blocks[idx]
                val hasFluid = world.fluidTypes[idx] != FluidType.NONE.id || world.fluids[idx] > 0.005f
                var hasSand = bId == BlockId.SAND.id
                if (!hasSand) {
                    val rb = idx * PIXELS_PER_BLOCK_SIDE
                    for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                        if ((world.sandOverlayRows[rb + py] and 0xFF) != 0) {
                            hasSand = true
                            break
                        }
                    }
                }
                if (hasSand || hasFluid) {
                    activeCurr[idx] = true
                    rowActiveCurr[ty] = true
                }
            }
        }

        for (iter in 0 until maxIterations) {
            activeNext.fill(false)
            rowActiveNext.fill(false)
            var movedAny = false
            val leftToRight = (iter and 1) == 0

            for (ty in (h - 4) downTo 3) {
                if (!rowActiveCurr[ty]) continue
                for (stepTx in 2..(w - 3)) {
                    val tx = if (leftToRight) stepTx else ((w - 3) - (stepTx - 2))
                    val idx = ty * w + tx
                    if (!activeCurr[idx]) continue

                    // A. Granular Sand Settling at (tx, ty)
                    val sandMoved = stepSandTileAt(
                        world = world,
                        tx = tx,
                        ty = ty,
                        markDirty = false,
                        onMovedTarget = { nTx, nTy -> markActiveRegion(nTx, nTy) }
                    )
                    if (sandMoved) {
                        movedAny = true
                        markActiveRegion(tx, ty)
                    }

                    // B. Hydrostatic Fluid Settling at (tx, ty)
                    val fluidMoved = stepFluidTileAt(
                        world = world,
                        tx = tx,
                        ty = ty,
                        minX = 2,
                        maxX = w - 3,
                        minY = 3,
                        maxY = h - 4,
                        fluidTickCount = iter,
                        magmaEveryTick = true,
                        markDirty = false,
                        onMovedTarget = { nTx, nTy -> markActiveRegion(nTx, nTy) }
                    )
                    if (fluidMoved) {
                        movedAny = true
                        markActiveRegion(tx, ty)
                    }
                }
            }

            if (onProgress != null && iter % 10 == 0) {
                val frac = (iter.toFloat() / maxIterations.toFloat()).coerceIn(0f, 0.95f)
                onProgress.invoke(progressBase + progressSpan * frac, stageLabel)
            }

            if (!movedAny) {
                break
            }
            val tmpA = activeCurr
            activeCurr = activeNext
            activeNext = tmpA
            val tmpR = rowActiveCurr
            rowActiveCurr = rowActiveNext
            rowActiveNext = tmpR
        }
        onProgress?.invoke(progressBase + progressSpan, stageLabel)
    }

    private fun buildMapEdgePortalPlinth(world: WorldBuffers, startTx: Int) {
        val w = world.width
        val surfY = world.surfaceHeights[startTx.coerceIn(0, w - 1)]
        if (surfY < 10) return
        // 6-tile wide STONE_BRICK plinth base at surfY
        for (dx in 0..5) {
            val tx = (startTx + dx).coerceIn(1, w - 2)
            world.blocks[surfY * w + tx] = BlockId.STONE_BRICK.id
            world.walls[surfY * w + tx] = WallId.BASALT_WALL.id
        }
        // Twin OBSIDIAN portal pillars + lintel arch
        for (dy in 1..4) {
            val ty = surfY - dy
            val leftTx = (startTx + 1).coerceIn(1, w - 2)
            val rightTx = (startTx + 4).coerceIn(1, w - 2)
            world.blocks[ty * w + leftTx] = BlockId.OBSIDIAN.id
            world.blocks[ty * w + rightTx] = BlockId.OBSIDIAN.id
            for (ix in (leftTx + 1) until rightTx) {
                world.walls[ty * w + ix] = WallId.CRYSTAL_WALL.id
            }
        }
        val lintelTy = surfY - 5
        for (dx in 1..4) {
            val tx = (startTx + dx).coerceIn(1, w - 2)
            world.blocks[lintelTy * w + tx] = BlockId.OBSIDIAN.id
        }
        // Portal beacon torches
        val torchTy = surfY - 1
        world.blocks[torchTy * w + startTx.coerceIn(1, w - 2)] = BlockId.TORCH.id
        world.blocks[torchTy * w + (startTx + 5).coerceIn(1, w - 2)] = BlockId.TORCH.id
    }

    private fun canFitSurfaceCluster(world: WorldBuffers, startTx: Int, widthTiles: Int): Boolean {
        if (startTx < 6 || startTx + widthTiles >= world.width - 6) return false
        val baseSurfY = world.surfaceHeights[startTx]
        for (dx in 0 until widthTiles) {
            val tx = startTx + dx
            if (world.surfaceHeights[tx] != baseSurfY) return false
            if (!hasGrassOverlay(world, baseSurfY * world.width + tx)) return false
            if (world.blocks[(baseSurfY - 1) * world.width + tx] != BlockId.AIR.id) return false
            if (world.blocks[(baseSurfY - 2) * world.width + tx] != BlockId.AIR.id) return false
        }
        return true
    }

    /**
     * Section 2.3: Bush Clusters (2x2 tiles = 32x32 px or 3x2 tiles = 48x32 px)
     * Pre-sculpts outer 8x8 sub-pixels (`pixelRows`) into a rounded organic dome shrub silhouette.
     */
    fun plantMultiTileBushCluster(
        world: WorldBuffers,
        startTx: Int,
        baseTy: Int,
        widthTiles: Int,
        heightTiles: Int = 2
    ) {
        val w = world.width
        val totalSubW = widthTiles * PIXELS_PER_BLOCK_SIDE
        val totalSubH = heightTiles * PIXELS_PER_BLOCK_SIDE
        val centerSubX = (totalSubW - 1) * 0.5f
        val centerSubY = totalSubH - 2.5f
        val radX = totalSubW * 0.52f
        val radY = totalSubH * 0.86f

        for (dy in 0 until heightTiles) {
            val ty = baseTy - (heightTiles - 1 - dy)
            if (ty !in 2 until (world.height - 2)) continue
            for (dx in 0 until widthTiles) {
                val tx = startTx + dx
                if (tx !in 2 until (w - 2)) continue
                val idx = ty * w + tx
                world.blocks[idx] = BlockId.BERRY_BUSH.id
                world.floraMeta[idx] = BERRY_RIPE_BIT or (if (dy == 0) BUSH_TOP_ROW_BIT else 0)
                resetTilePixels(world, idx)

                var destroyed = 0
                val rowBase = idx * PIXELS_PER_BLOCK_SIDE
                for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                    var rowMask = 0
                    val globalSubY = dy * PIXELS_PER_BLOCK_SIDE + py
                    for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                        val globalSubX = dx * PIXELS_PER_BLOCK_SIDE + px
                        val nx = (globalSubX - centerSubX) / radX
                        val ny = (globalSubY - centerSubY) / radY
                        // Keep base anchored to ground on bottom row, sculpt rounded dome on top/sides
                        val wobble = ((globalSubX * 7 + globalSubY * 13) % 5) * 0.035f
                        val outsideDome = (nx * nx + ny * ny) > (1.02f + wobble)
                        if (outsideDome && !(dy == heightTiles - 1 && py >= 6 && abs(nx) < 0.88f)) {
                            rowMask = rowMask or (1 shl px)
                            destroyed++
                        }
                    }
                    world.pixelRows[rowBase + py] = rowMask
                }
                world.destroyedPixelCounts[idx] = destroyed.coerceAtMost(PIXELS_PER_FULL_BLOCK - 4)
                world.markChunkDirtyAtTile(tx, ty)
            }
        }
    }

    /**
     * Section 2.3: Natural Mature Trees
     * - Small Tree (sizeClass = 0): trunk 4-6 tiles, canopy radius 2-3 tiles
     * - Medium Tree (sizeClass = 1): trunk 7-10 tiles, canopy radius 3-4 tiles
     * - Giant Tree (sizeClass = 2): trunk 11-15 tiles, canopy radius 5-6 tiles
     * Pre-sculpts root flares, side branches, and rounded sub-pixel canopy domes.
     */
    private data class CanopyLobeSpec(
        val centerSubX: Float,
        val centerSubY: Float,
        val radXSub: Float,
        val radYSub: Float,
        val seedOffset: Int
    )

    private data class WoodBoughSegment(
        val startSubX: Float,
        val startSubY: Float,
        val endSubX: Float,
        val endSubY: Float,
        val startRadSub: Float,
        val endRadSub: Float,
        val dirSign: Int,
        val isForkedTrunk: Boolean
    )

    fun plantOrganicTree(
        world: WorldBuffers,
        trunkTx: Int,
        baseTy: Int,
        species: Int,
        sizeClass: Int,
        rng: Random = Random(trunkTx * 31 + baseTy)
    ) {
        val w = world.width
        val h = world.height
        val trunkHeight = when (sizeClass) {
            2 -> rng.nextInt(11, 16)
            1 -> rng.nextInt(7, 11)
            else -> rng.nextInt(4, 7)
        }
        val canopyRadius = when (sizeClass) {
            2 -> rng.nextInt(4, 6)
            1 -> rng.nextInt(3, 5)
            else -> rng.nextInt(2, 4)
        }

        val isForkedTrunk = sizeClass >= 1 && rng.nextFloat() < 0.68f
        val mainStemHeight = if (isForkedTrunk) {
            (trunkHeight * 0.56f).toInt().coerceAtLeast(4)
        } else {
            trunkHeight
        }
        val forkOriginTy = (baseTy - mainStemHeight + 1).coerceAtLeast(6)
        val topCenterTy = (baseTy - trunkHeight + 1).coerceAtLeast(5)

        val canopyLobes = ArrayList<CanopyLobeSpec>(8)
        val boughSegments = ArrayList<WoodBoughSegment>(8)

        // 1. Plan Primary Crown / Forked Upper Trunks
        if (isForkedTrunk) {
            val leftSpan = if (sizeClass == 2) rng.nextInt(2, 4) else rng.nextInt(1, 3)
            val rightSpan = if (sizeClass == 2) rng.nextInt(2, 4) else rng.nextInt(1, 3)
            val leftRise = (trunkHeight - mainStemHeight + rng.nextInt(0, 2)).coerceAtLeast(3)
            val rightRise = (trunkHeight - mainStemHeight + rng.nextInt(-1, 2)).coerceAtLeast(3)

            val leftEndTx = (trunkTx - leftSpan).coerceIn(4, w - 5)
            val leftEndTy = (forkOriginTy - leftRise).coerceAtLeast(5)
            val rightEndTx = (trunkTx + rightSpan).coerceIn(4, w - 5)
            val rightEndTy = (forkOriginTy - rightRise).coerceAtLeast(5)

            val originSubX = trunkTx * PIXELS_PER_BLOCK_SIDE + 4.0f
            val originSubY = forkOriginTy * PIXELS_PER_BLOCK_SIDE + 4.0f
            val leftEndSubX = leftEndTx * PIXELS_PER_BLOCK_SIDE + 4.0f
            val leftEndSubY = leftEndTy * PIXELS_PER_BLOCK_SIDE + 5.0f
            val rightEndSubX = rightEndTx * PIXELS_PER_BLOCK_SIDE + 4.0f
            val rightEndSubY = rightEndTy * PIXELS_PER_BLOCK_SIDE + 5.0f

            val startR = if (sizeClass == 2) 3.1f else 2.7f
            val endR = if (sizeClass == 2) 2.0f else 1.75f
            boughSegments.add(
                WoodBoughSegment(originSubX - 0.8f, originSubY, leftEndSubX, leftEndSubY, startR, endR, -1, true)
            )
            boughSegments.add(
                WoodBoughSegment(originSubX + 0.8f, originSubY, rightEndSubX, rightEndSubY, startR, endR, 1, true)
            )

            val forkCrownRad = canopyRadius * 0.84f + 0.55f
            canopyLobes.add(
                CanopyLobeSpec(
                    centerSubX = leftEndSubX - 1.5f,
                    centerSubY = leftEndSubY - 3.5f,
                    radXSub = forkCrownRad * PIXELS_PER_BLOCK_SIDE,
                    radYSub = (forkCrownRad * 0.84f) * PIXELS_PER_BLOCK_SIDE,
                    seedOffset = trunkTx * 13 + 1
                )
            )
            canopyLobes.add(
                CanopyLobeSpec(
                    centerSubX = rightEndSubX + 1.5f,
                    centerSubY = rightEndSubY - 3.5f,
                    radXSub = forkCrownRad * PIXELS_PER_BLOCK_SIDE,
                    radYSub = (forkCrownRad * 0.84f) * PIXELS_PER_BLOCK_SIDE,
                    seedOffset = trunkTx * 17 + 2
                )
            )

            // Central high crown bridge lobe so forked trees form a rich multi-dome silhouette
            val midCrownSubX = (leftEndSubX + rightEndSubX) * 0.5f
            val midCrownSubY = min(leftEndSubY, rightEndSubY) - 4.5f
            canopyLobes.add(
                CanopyLobeSpec(
                    centerSubX = midCrownSubX,
                    centerSubY = midCrownSubY,
                    radXSub = (canopyRadius * 0.88f + 0.4f) * PIXELS_PER_BLOCK_SIDE,
                    radYSub = (canopyRadius * 0.76f + 0.4f) * PIXELS_PER_BLOCK_SIDE,
                    seedOffset = trunkTx * 23 + 3
                )
            )
            if (sizeClass == 2 && rng.nextFloat() < 0.65f) {
                boughSegments.add(
                    WoodBoughSegment(
                        startSubX = originSubX,
                        startSubY = originSubY - 2f,
                        endSubX = midCrownSubX,
                        endSubY = midCrownSubY + 4f,
                        startRadSub = 2.4f,
                        endRadSub = 1.6f,
                        dirSign = if (rng.nextBoolean()) 1 else -1,
                        isForkedTrunk = true
                    )
                )
            }
        } else {
            val crownSubX = (trunkTx + 0.5f) * PIXELS_PER_BLOCK_SIDE
            val crownSubY = (topCenterTy + 0.35f) * PIXELS_PER_BLOCK_SIDE
            canopyLobes.add(
                CanopyLobeSpec(
                    centerSubX = crownSubX,
                    centerSubY = crownSubY,
                    radXSub = (canopyRadius + 0.65f) * PIXELS_PER_BLOCK_SIDE,
                    radYSub = (canopyRadius * 0.85f + 0.65f) * PIXELS_PER_BLOCK_SIDE,
                    seedOffset = trunkTx * 11
                )
            )
        }

        // 2. Plan Multi-Tile Lateral Limbs & Secondary Foliage Clusters
        if (sizeClass == 0 && trunkHeight >= 5 && rng.nextFloat() < 0.72f) {
            val side = if (rng.nextBoolean()) -1 else 1
            val limbStartTy = (baseTy - (trunkHeight * 0.55f).toInt()).coerceAtLeast(6)
            val limbEndTx = (trunkTx + side * rng.nextInt(1, 3)).coerceIn(4, w - 5)
            val limbEndTy = (limbStartTy - 1).coerceAtLeast(5)
            val sSubX = trunkTx * PIXELS_PER_BLOCK_SIDE + 4f + side * 2f
            val sSubY = limbStartTy * PIXELS_PER_BLOCK_SIDE + 4f
            val eSubX = limbEndTx * PIXELS_PER_BLOCK_SIDE + 4f
            val eSubY = limbEndTy * PIXELS_PER_BLOCK_SIDE + 4f
            boughSegments.add(WoodBoughSegment(sSubX, sSubY, eSubX, eSubY, 2.05f, 1.35f, side, false))
            canopyLobes.add(
                CanopyLobeSpec(
                    centerSubX = eSubX + side * 2.5f,
                    centerSubY = eSubY - 2.0f,
                    radXSub = 2.15f * PIXELS_PER_BLOCK_SIDE,
                    radYSub = 1.75f * PIXELS_PER_BLOCK_SIDE,
                    seedOffset = trunkTx * 29 + side
                )
            )
        } else if (sizeClass >= 1) {
            val limbSides = if (rng.nextBoolean()) intArrayOf(-1, 1) else intArrayOf(1, -1)
            val fracs = if (sizeClass == 2) floatArrayOf(0.40f, 0.54f, 0.70f) else floatArrayOf(0.44f, 0.64f)
            for (i in fracs.indices) {
                val side = limbSides[i % 2]
                val limbStartTy = (baseTy - (trunkHeight * fracs[i]).toInt()).coerceAtLeast(6)
                val limbStartTx = if (isForkedTrunk && limbStartTy < forkOriginTy) {
                    val fProgress = ((forkOriginTy - limbStartTy).toFloat() / (trunkHeight - mainStemHeight).coerceAtLeast(1)).coerceIn(0f, 1f)
                    (trunkTx + (side * fProgress * 1.5f).roundToInt()).coerceIn(4, w - 5)
                } else {
                    trunkTx
                }
                val limbSpanTiles = if (sizeClass == 2) rng.nextInt(2, 4) else 2
                val limbRiseTiles = if (sizeClass == 2 && i > 0) rng.nextInt(1, 3) else 1
                val limbEndTx = (limbStartTx + side * limbSpanTiles).coerceIn(4, w - 5)
                val limbEndTy = (limbStartTy - limbRiseTiles).coerceAtLeast(5)

                val sSubX = limbStartTx * PIXELS_PER_BLOCK_SIDE + 4f + side * 1.5f
                val sSubY = limbStartTy * PIXELS_PER_BLOCK_SIDE + 4f
                val eSubX = limbEndTx * PIXELS_PER_BLOCK_SIDE + 4f
                val eSubY = limbEndTy * PIXELS_PER_BLOCK_SIDE + 4f
                val sRad = if (sizeClass == 2) 2.55f else 2.25f
                val eRad = if (sizeClass == 2) 1.55f else 1.45f
                boughSegments.add(WoodBoughSegment(sSubX, sSubY, eSubX, eSubY, sRad, eRad, side, false))

                val lobeRadTiles = if (sizeClass == 2) (2.75f + (i % 2) * 0.35f) else 2.35f
                canopyLobes.add(
                    CanopyLobeSpec(
                        centerSubX = eSubX + side * 2.5f,
                        centerSubY = eSubY - 2.5f,
                        radXSub = lobeRadTiles * PIXELS_PER_BLOCK_SIDE,
                        radYSub = (lobeRadTiles * 0.80f) * PIXELS_PER_BLOCK_SIDE,
                        seedOffset = trunkTx * 37 + i * 19
                    )
                )
            }
        }

        // 3. Stamp Multi-Lobe Organic Leaf Canopy First (so trunk, limbs, and terminating branches carve/embed cleanly)
        var minCanopyTx = w - 4
        var maxCanopyTx = 3
        var minCanopyTy = h - 5
        var maxCanopyTy = 3
        for (lobe in canopyLobes) {
            val lMinTx = floor((lobe.centerSubX - lobe.radXSub - 4f) / PIXELS_PER_BLOCK_SIDE).toInt()
            val lMaxTx = ceil((lobe.centerSubX + lobe.radXSub + 4f) / PIXELS_PER_BLOCK_SIDE).toInt()
            val lMinTy = floor((lobe.centerSubY - lobe.radYSub - 4f) / PIXELS_PER_BLOCK_SIDE).toInt()
            val lMaxTy = ceil((lobe.centerSubY + lobe.radYSub + 4f) / PIXELS_PER_BLOCK_SIDE).toInt()
            if (lMinTx < minCanopyTx) minCanopyTx = lMinTx
            if (lMaxTx > maxCanopyTx) maxCanopyTx = lMaxTx
            if (lMinTy < minCanopyTy) minCanopyTy = lMinTy
            if (lMaxTy > maxCanopyTy) maxCanopyTy = lMaxTy
        }
        minCanopyTx = minCanopyTx.coerceIn(3, w - 4)
        maxCanopyTx = maxCanopyTx.coerceIn(minCanopyTx, w - 4)
        minCanopyTy = minCanopyTy.coerceIn(3, h - 5)
        maxCanopyTy = maxCanopyTy.coerceIn(minCanopyTy, min(baseTy - 2, h - 5).coerceAtLeast(minCanopyTy))

        val tempMasks = IntArray(PIXELS_PER_BLOCK_SIDE)
        for (ty in minCanopyTy..maxCanopyTy) {
            for (tx in minCanopyTx..maxCanopyTx) {
                val idx = ty * w + tx
                if (world.blocks[idx] != BlockId.AIR.id) continue

                val rowBase = idx * PIXELS_PER_BLOCK_SIDE
                var intactPixels = 0

                for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                    var rowMask = 0
                    val subY = ty * PIXELS_PER_BLOCK_SIDE + py + 0.5f
                    for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                        val subX = tx * PIXELS_PER_BLOCK_SIDE + px + 0.5f
                        var insideAnyLobe = false
                        for (lobeIdx in 0 until canopyLobes.size) {
                            val lobe = canopyLobes[lobeIdx]
                            val nx = (subX - lobe.centerSubX) / lobe.radXSub
                            val ny = (subY - lobe.centerSubY) / lobe.radYSub
                            if (abs(nx) > 1.15f || abs(ny) > 1.15f) continue
                            val angle = atan2(ny, nx)
                            val ripple = sin(angle * 5f + lobe.seedOffset) * 0.08f + cos(angle * 3f + lobeIdx) * 0.06f
                            if (nx * nx + ny * ny <= 1.0f + ripple) {
                                insideAnyLobe = true
                                break
                            }
                        }
                        if (!insideAnyLobe) {
                            rowMask = rowMask or (1 shl px)
                        } else {
                            intactPixels++
                        }
                    }
                    tempMasks[py] = rowMask
                }

                val isDomeCapOrRim = intactPixels >= 2 && (
                    (tempMasks[PIXELS_PER_BLOCK_SIDE - 1] and 0xFF) != 0xFF ||
                        (tempMasks[0] and 0xFF) != 0xFF ||
                        tempMasks.any { ((it and 1) == 0) || ((it and (1 shl 7)) == 0) }
                    )
                if (intactPixels >= 8 || isDomeCapOrRim) {
                    world.blocks[idx] = BlockId.LEAVES.id
                    world.floraMeta[idx] = species and 0x03
                    for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                        world.pixelRows[rowBase + py] = tempMasks[py]
                    }
                    world.destroyedPixelCounts[idx] = PIXELS_PER_FULL_BLOCK - intactPixels
                    world.markChunkDirtyAtTile(tx, ty)
                }
            }
        }

        // 4. Stamp Main Vertical Trunk Column (full 64/64 supporting blocks up to forkOriginTy or topCenterTy)
        for (dy in 0 until mainStemHeight) {
            val ty = baseTy - dy
            if (ty <= 4) break
            val idx = ty * w + trunkTx
            world.blocks[idx] = BlockId.WOOD.id
            world.floraMeta[idx] = (species and 0x03) or (if (dy == 0) (TREE_BRANCHED_V2_BIT or TREE_CROWN_ROUNDED_V3_BIT) else 0)
            resetTilePixels(world, idx)
            world.destroyedPixelCounts[idx] = 0
            world.markChunkDirtyAtTile(trunkTx, ty)
        }

        // If central leader tree, stamp a tapered terminating Y-fork extending 1 tile up into the main crown foliage
        if (!isForkedTrunk) {
            val crownTermSubX = trunkTx * PIXELS_PER_BLOCK_SIDE + 4.0f
            val crownTermSubY = topCenterTy * PIXELS_PER_BLOCK_SIDE + 1.0f
            stampTerminatingCanopyBranchesAtSubPixel(
                world = world,
                tipSubX = crownTermSubX,
                tipSubY = crownTermSubY,
                dirX = 0f,
                dirY = -1f,
                species = species
            )
        }

        // 5. Stamp Sculpted Diagonal Root Flares at baseTy (left and right of trunk)
        if (sizeClass >= 1) {
            for (side in intArrayOf(-1, 1)) {
                val rTx = trunkTx + side
                if (rTx in 3 until (w - 3) && world.blocks[baseTy * w + rTx] == BlockId.AIR.id) {
                    val rIdx = baseTy * w + rTx
                    world.blocks[rIdx] = BlockId.WOOD.id
                    world.floraMeta[rIdx] = (species and 0x03) or TREE_ATTACHMENT_BIT
                    var destroyed = 0
                    val rowBase = rIdx * PIXELS_PER_BLOCK_SIDE
                    for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                        var mask = 0
                        val fillWidth = (py + 1).coerceIn(1, 6)
                        for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                            val distFromTrunk = if (side == -1) (7 - px) else px
                            if (distFromTrunk >= fillWidth) {
                                mask = mask or (1 shl px)
                                destroyed++
                            }
                        }
                        world.pixelRows[rowBase + py] = mask
                    }
                    world.destroyedPixelCounts[rIdx] = destroyed
                    world.markChunkDirtyAtTile(rTx, baseTy)
                }
            }
        }

        // 6. Stamp Forked Upper Trunks, Multi-Tile Limbs, and Terminating Canopy Branches
        for (seg in boughSegments) {
            stampSubPixelWoodBough(world, seg, species)
        }
    }

    /**
     * Stamps a continuous sub-pixel tapered wood bough (forked trunk or multi-tile lateral limb)
     * from `(startSubX, startSubY)` to `(endSubX, endSubY)`, unioning wood sub-pixels across tile boundaries
     * and ending with diverging terminating wood branches inside the surrounding leaf canopy.
     */
    private fun stampSubPixelWoodBough(
        world: WorldBuffers,
        seg: WoodBoughSegment,
        species: Int
    ) {
        val dx = seg.endSubX - seg.startSubX
        val dy = seg.endSubY - seg.startSubY
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val steps = (dist * 2.2f).toInt().coerceAtLeast(10)

        for (step in 0..steps) {
            val t = step.toFloat() / steps.toFloat()
            // Subtle upward arch on lateral limbs for organic tree bough posture
            val archY = if (!seg.isForkedTrunk) -sin(t * PI.toFloat()) * 1.4f else 0f
            val cx = seg.startSubX + dx * t
            val cy = seg.startSubY + dy * t + archY
            val rad = seg.startRadSub + (seg.endRadSub - seg.startRadSub) * t
            carveWoodSubPixelDisk(world, cx, cy, rad, species)
        }

        val normDx = dx / dist
        val normDy = dy / dist
        stampTerminatingCanopyBranchesAtSubPixel(
            world = world,
            tipSubX = seg.endSubX,
            tipSubY = seg.endSubY,
            dirX = normDx,
            dirY = normDy,
            species = species
        )
    }

    /**
     * Extends two diverging tapered wooden branch prongs from the tip of a trunk or limb
     * into the surrounding leaf canopy so every trunk/limb connects seamlessly into its foliage.
     */
    private fun stampTerminatingCanopyBranchesAtSubPixel(
        world: WorldBuffers,
        tipSubX: Float,
        tipSubY: Float,
        dirX: Float,
        dirY: Float,
        species: Int
    ) {
        val baseAngle = atan2(dirY, dirX)
        val forkAngles = floatArrayOf(baseAngle - 0.58f, baseAngle + 0.58f)
        for (angle in forkAngles) {
            val cosA = cos(angle)
            val sinA = sin(angle)
            val prongLenSub = 5.5f
            val steps = 10
            for (s in 1..steps) {
                val t = s.toFloat() / steps.toFloat()
                val px = tipSubX + cosA * (prongLenSub * t)
                val py = tipSubY + sinA * (prongLenSub * t)
                val rad = (1.45f * (1f - t * 0.52f)).coerceAtLeast(0.72f)
                carveWoodSubPixelDisk(world, px, py, rad, species)
            }
        }
    }

    private fun carveWoodSubPixelDisk(
        world: WorldBuffers,
        centerSubX: Float,
        centerSubY: Float,
        radiusSub: Float,
        species: Int
    ) {
        val w = world.width
        val h = world.height
        val minSubX = floor(centerSubX - radiusSub).toInt()
        val maxSubX = ceil(centerSubX + radiusSub).toInt()
        val minSubY = floor(centerSubY - radiusSub).toInt()
        val maxSubY = ceil(centerSubY + radiusSub).toInt()
        val rSq = radiusSub * radiusSub

        for (gsy in minSubY..maxSubY) {
            val ty = gsy shr 3
            if (ty !in 4 until (h - 5)) continue
            val py = gsy and 7
            for (gsx in minSubX..maxSubX) {
                val tx = gsx shr 3
                if (tx !in 3 until (w - 3)) continue
                val px = gsx and 7

                val ddx = (gsx + 0.5f) - centerSubX
                val ddy = (gsy + 0.5f) - centerSubY
                if (ddx * ddx + ddy * ddy > rSq) continue

                val idx = ty * w + tx
                val curBlock = BlockId.fromInt(world.blocks[idx])
                if (curBlock != BlockId.AIR && curBlock != BlockId.LEAVES && curBlock != BlockId.WOOD) continue

                val rowBase = idx * PIXELS_PER_BLOCK_SIDE
                if (curBlock != BlockId.WOOD) {
                    // Convert air or leaf tile into a sculpted TREE_ATTACHMENT_BIT wood tile (starts all bits destroyed = 0xFF)
                    world.blocks[idx] = BlockId.WOOD.id
                    world.floraMeta[idx] = (species and 0x03) or TREE_ATTACHMENT_BIT
                    for (r in 0 until PIXELS_PER_BLOCK_SIDE) {
                        world.pixelRows[rowBase + r] = 0xFF
                    }
                    world.destroyedPixelCounts[idx] = PIXELS_PER_FULL_BLOCK
                }

                val bit = 1 shl px
                val curMask = world.pixelRows[rowBase + py]
                if ((curMask and bit) != 0) {
                    world.pixelRows[rowBase + py] = curMask and bit.inv()
                    world.destroyedPixelCounts[idx] = (world.destroyedPixelCounts[idx] - 1).coerceAtLeast(0)
                    world.markChunkDirtyAtTile(tx, ty)
                }
            }
        }
    }

    /**
     * Upgrades legacy un-branched natural trees in existing saved worlds to v2 branching trees with
     * forked trunks, multi-tile limbs, and terminating canopy branches.
     * Skips any tree that has player-placed blocks nearby or has already been upgraded.
     */
    fun upgradeLegacyNaturalTrees(world: WorldBuffers) {
        val w = world.width
        val h = world.height
        val treeBases = ArrayList<Triple<Int, Int, Int>>() // (trunkTx, baseTy, species)

        for (tx in 14 until (w - 14)) {
            val surfY = world.surfaceHeights[tx]
            if (surfY !in 8 until (h - 8)) continue
            val baseTy = surfY - 1
            val baseIdx = baseTy * w + tx
            if (BlockId.fromInt(world.blocks[baseIdx]) != BlockId.WOOD) continue
            val meta = world.floraMeta[baseIdx]
            if ((meta and PLAYER_PLACED_BIT) != 0 || (meta and TREE_ATTACHMENT_BIT) != 0) continue
            if ((meta and TREE_CROWN_ROUNDED_V3_BIT) != 0) continue

            // Verify there is at least 3 tiles of vertical trunk above baseTy
            var trunkH = 0
            while (baseTy - trunkH > 4) {
                val tIdx = (baseTy - trunkH) * w + tx
                val tBlock = BlockId.fromInt(world.blocks[tIdx])
                val tMeta = world.floraMeta[tIdx]
                if (tBlock == BlockId.WOOD && (tMeta and PLAYER_PLACED_BIT) == 0 && (tMeta and TREE_ATTACHMENT_BIT) == 0) {
                    trunkH++
                } else {
                    break
                }
            }
            if (trunkH >= 4) {
                treeBases.add(Triple(tx, baseTy, meta and 0x03))
            }
        }

        if (treeBases.isEmpty()) return

        for ((trunkTx, baseTy, species) in treeBases) {
            // Check that no player-placed blocks sit within the tree's immediate envelope
            var hasPlayerBuild = false
            var trunkH = 0
            for (dy in 0..16) {
                val ty = baseTy - dy
                if (ty <= 3) break
                val cIdx = ty * w + trunkTx
                if (BlockId.fromInt(world.blocks[cIdx]) == BlockId.WOOD &&
                    (world.floraMeta[cIdx] and TREE_ATTACHMENT_BIT) == 0
                ) {
                    trunkH = dy + 1
                }
                for (dx in -6..6) {
                    val tx = trunkTx + dx
                    if (tx !in 2 until (w - 2)) continue
                    if ((world.floraMeta[ty * w + tx] and PLAYER_PLACED_BIT) != 0) {
                        hasPlayerBuild = true
                        break
                    }
                }
                if (hasPlayerBuild) break
            }
            if (hasPlayerBuild) continue

            // Clear old tree's connected natural WOOD & LEAVES via BFS
            val visited = HashSet<Int>()
            val queue = ArrayDeque<Int>()
            val startIdx = baseTy * w + trunkTx
            visited.add(startIdx)
            queue.addLast(startIdx)
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                val cx = curr % w
                val cy = curr / w
                world.blocks[curr] = BlockId.AIR.id
                world.floraMeta[curr] = 0
                world.destroyedPixelCounts[curr] = 0
                resetTilePixels(world, curr)

                for (nyOff in -1..1) {
                    val ny = cy + nyOff
                    if (ny !in 3..baseTy) continue
                    for (nxOff in -1..1) {
                        val nx = cx + nxOff
                        if (nx !in 3 until (w - 3) || abs(nx - trunkTx) > 6) continue
                        val nIdx = ny * w + nx
                        if (nIdx in visited) continue
                        val nb = BlockId.fromInt(world.blocks[nIdx])
                        val nMeta = world.floraMeta[nIdx]
                        if ((nMeta and PLAYER_PLACED_BIT) != 0) continue
                        if (nb == BlockId.WOOD || nb == BlockId.LEAVES) {
                            visited.add(nIdx)
                            queue.addLast(nIdx)
                        }
                    }
                }
            }

            val sizeClass = when {
                trunkH >= 11 -> 2
                trunkH >= 7 -> 1
                else -> 0
            }
            plantOrganicTree(world, trunkTx, baseTy, species, sizeClass, Random(world.seed xor (trunkTx * 73 + baseTy)))
        }
    }

    /**
     * Section 2.3: Multi-Tile Saguaro Cactus (1-3 tiles wide x 3-6 tiles tall)
     */
    private fun plantSaguaroCactus(world: WorldBuffers, trunkTx: Int, baseTy: Int, rng: Random) {
        val w = world.width
        val height = rng.nextInt(3, 7)
        for (dy in 0 until height) {
            val ty = baseTy - dy
            if (ty <= 4) break
            val idx = ty * w + trunkTx
            world.blocks[idx] = BlockId.CACTUS.id
            world.floraMeta[idx] = BERRY_RIPE_BIT
            resetTilePixels(world, idx)
            // Tapered 6-sub-pixel wide central rib column with rounded top crown
            val rowBase = idx * PIXELS_PER_BLOCK_SIDE
            var destroyed = 0
            for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                val mask = if (dy == height - 1 && py == 0) {
                    destroyed += 4
                    0b11000011
                } else {
                    destroyed += 2
                    0b10000001
                }
                world.pixelRows[rowBase + py] = mask
            }
            world.destroyedPixelCounts[idx] = destroyed
            world.markChunkDirtyAtTile(trunkTx, ty)
        }

        // Optional left & right Saguaro arms (making 2 or 3 tiles wide)
        if (height >= 4) {
            for (side in intArrayOf(-1, 1)) {
                if (rng.nextFloat() < 0.75f) {
                    val armTx = trunkTx + side
                    val armBaseTy = baseTy - rng.nextInt(1, height - 1)
                    if (armTx in 4 until (w - 4) && armBaseTy > 5) {
                        for (ady in 0..1) {
                            val ty = armBaseTy - ady
                            val idx = ty * w + armTx
                            if (world.blocks[idx] == BlockId.AIR.id) {
                                world.blocks[idx] = BlockId.CACTUS.id
                                world.floraMeta[idx] = BERRY_RIPE_BIT
                                resetTilePixels(world, idx)
                                val rowBase = idx * PIXELS_PER_BLOCK_SIDE
                                var destroyed = 0
                                for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                                    var mask = 0
                                    for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                                        val isElbow = ady == 0 && py >= 4 && (if (side == -1) px >= 2 else px <= 5)
                                        val isRiser = px in 2..5 && !(ady == 1 && py == 0 && (px == 2 || px == 5))
                                        if (!isElbow && !isRiser) {
                                            mask = mask or (1 shl px)
                                            destroyed++
                                        }
                                    }
                                    world.pixelRows[rowBase + py] = mask
                                }
                                world.destroyedPixelCounts[idx] = destroyed
                                world.markChunkDirtyAtTile(armTx, ty)
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Section 2.3: Barrel Cactus (16x16 px single tile with rounded dome sub-pixels)
     */
    private fun plantBarrelCactus(world: WorldBuffers, tx: Int, ty: Int) {
        if (tx !in 4 until (world.width - 4) || ty !in 4 until (world.height - 4)) return
        val idx = ty * world.width + tx
        if (world.blocks[idx] != BlockId.AIR.id) return
        world.blocks[idx] = BlockId.CACTUS.id
        world.floraMeta[idx] = BERRY_RIPE_BIT or CACTUS_BARREL_BIT
        val rowBase = idx * PIXELS_PER_BLOCK_SIDE
        val masks = intArrayOf(
            0b11100111,
            0b11000011,
            0b10000001,
            0b00000000,
            0b00000000,
            0b00000000,
            0b10000001,
            0b11000011
        )
        var destroyed = 0
        for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
            world.pixelRows[rowBase + py] = masks[py]
            destroyed += Integer.bitCount(masks[py])
        }
        world.destroyedPixelCounts[idx] = destroyed
        world.markChunkDirtyAtTile(tx, ty)
    }

    /**
     * Section 3.5: Tree Sapling Growth Formula
     * Every 4.0 in-game hours: 25% chance to mature into Small (30%), Medium (50%), or Giant (20%).
     */
    fun stepSaplingGrowthCheck(world: WorldBuffers) {
        val w = world.width
        for (ty in 8 until (world.height - 10)) {
            for (tx in 8 until (w - 8)) {
                val idx = ty * w + tx
                if (BlockId.fromInt(world.blocks[idx]) != BlockId.TREE_SAPLING) continue
                if (Random.nextFloat() >= 0.25f) continue

                val species = world.floraMeta[idx] and 0x03
                val roll = Random.nextFloat()
                var targetClass = when {
                    roll < 0.30f -> 0
                    roll < 0.80f -> 1
                    else -> 2
                }
                // Headroom requirement check with fallback to smaller size class
                while (targetClass >= 0) {
                    val reqH = when (targetClass) {
                        2 -> 15
                        1 -> 10
                        else -> 6
                    }
                    var clear = true
                    for (dy in 1..reqH) {
                        val checkTy = ty - dy
                        if (checkTy <= 3 || world.blocks[checkTy * w + tx] != BlockId.AIR.id) {
                            clear = false
                            break
                        }
                    }
                    if (clear) break
                    targetClass--
                }
                if (targetClass >= 0) {
                    world.blocks[idx] = BlockId.AIR.id
                    plantOrganicTree(world, tx, ty, species, targetClass, Random(System.nanoTime()))
                }
            }
        }
    }

    private fun isTileAirOrAmbientLightPassable(world: WorldBuffers, checkIdx: Int): Boolean {
        if (world.fluids[checkIdx] > 0.30f) return false
        val bId = BlockId.fromInt(world.blocks[checkIdx])
        return when (bId) {
            BlockId.AIR,
            BlockId.TORCH,
            BlockId.TREE_SAPLING,
            BlockId.BERRY_BUSH,
            BlockId.WOOD_PLATFORM,
            BlockId.GLASS,
            BlockId.LEAVES -> true
            BlockId.WOOD -> (world.floraMeta[checkIdx] and PLAYER_PLACED_BIT) == 0
            else -> {
                // A partially carved solid tile with an open vertical air channel lets ambient surface light through
                val meta = GameRegistry.BLOCK_REGISTRY[bId]
                if (meta?.solid == true) {
                    world.destroyedPixelCounts[checkIdx] >= 28
                } else {
                    true
                }
            }
        }
    }

    /**
     * Checks whether the air space at `(airTx, airTy)` receives direct or canopy-dappled
     * ambient surface light from the sky through open air / foliage / glass — NOT light
     * diffused through solid terrain tiles and NOT sealed inside a room or cave.
     */
    private fun hasAmbientSurfaceSkyLightAtAirTile(world: WorldBuffers, airTx: Int, airTy: Int): Boolean {
        if (airTx !in 1 until (world.width - 1) || airTy !in 1 until (world.height - 4)) return false
        val w = world.width
        val airIdx = airTy * w + airTx
        if (!isTileAirOrAmbientLightPassable(world, airIdx)) return false

        // Must be near the surface horizon (never deep underground in caverns)
        val localSurfY = world.surfaceHeights[airTx]
        if (airTy > localSurfY + 14) return false

        // Trace an unblocked ambient sky path upward (allowing up to 1 tile lateral drift per step for overhangs/slopes)
        var curMinX = airTx
        var curMaxX = airTx
        val targetSkyY = (localSurfY - 2).coerceAtLeast(1)
        if (airTy <= targetSkyY) return true

        for (ty in (airTy - 1) downTo targetSkyY) {
            var nextMinX = w
            var nextMaxX = -1
            val expandMin = (curMinX - 1).coerceAtLeast(1)
            val expandMax = (curMaxX + 1).coerceAtMost(w - 2)
            for (tx in expandMin..expandMax) {
                val idx = ty * w + tx
                // Background walls placed inside an enclosed player shelter block open ambient sky
                val wallId = WallId.fromInt(world.walls[idx])
                val isEnclosedSolidRoof = !isTileAirOrAmbientLightPassable(world, idx)
                val isNaturalOrOpenWall = wallId == WallId.NONE || wallId == WallId.DIRT_WALL || wallId == WallId.DYNAMIC_DIRT_WALL
                if (!isEnclosedSolidRoof && isNaturalOrOpenWall) {
                    if (tx < nextMinX) nextMinX = tx
                    if (tx > nextMaxX) nextMaxX = tx
                }
            }
            if (nextMinX > nextMaxX) {
                // Solid terrain roof blocks direct ambient surface light (only diffused through-tile light reaches below)
                return false
            }
            curMinX = nextMinX.coerceIn(airTx - 4, airTx + 4)
            curMaxX = nextMaxX.coerceIn(airTx - 4, airTx + 4)
        }
        return true
    }

    /**
     * Returns true if the sub-pixel `(subX, subY)` of neighbor tile `(nTx, nTy)` is open air
     * (either an air/flora tile without deep fluid, or a carved-out sub-pixel with no sand overlay).
     */
    private fun isNeighborSubPixelOpenAir(world: WorldBuffers, nTx: Int, nTy: Int, subX: Int, subY: Int): Boolean {
        if (nTx !in 0 until world.width || nTy !in 0 until world.height) return false
        val nIdx = nTy * world.width + nTx
        if (world.fluids[nIdx] > 0.25f) return false
        val nBlock = BlockId.fromInt(world.blocks[nIdx])
        if (nBlock == BlockId.AIR ||
            nBlock == BlockId.TORCH ||
            nBlock == BlockId.TREE_SAPLING ||
            nBlock == BlockId.BERRY_BUSH ||
            nBlock == BlockId.WOOD_PLATFORM
        ) {
            return true
        }
        val nMeta = GameRegistry.BLOCK_REGISTRY[nBlock]
        if (nMeta?.solid != true) return true
        val row = nIdx * PIXELS_PER_BLOCK_SIDE + subY
        val bit = 1 shl subX
        return (world.pixelRows[row] and bit) != 0 && (world.sandOverlayRows[row] and bit) == 0
    }

    /**
     * Checks if a `BlockId.DIRT` tile (whether full, sloped, stepped, or carved at an angle)
     * has at least one intact dirt sub-pixel exposed to open air on its top or angled side face
     * AND receives direct ambient surface light through that open air (not diffused through solid tiles).
     */
    private fun canSoilHoldGrassOverlay(world: WorldBuffers, tx: Int, ty: Int): Boolean {
        if (tx !in 1 until (world.width - 1) || ty !in 2 until (world.height - 4)) return false
        val w = world.width
        val idx = ty * w + tx
        val bId = world.blocks[idx]
        if (bId != BlockId.DIRT.id && bId != BlockId.GRASS.id) return false
        if (world.fluids[idx] > 0.25f) return false
        if (world.destroyedPixelCounts[idx] >= PIXELS_PER_FULL_BLOCK) return false

        val rowBase = idx * PIXELS_PER_BLOCK_SIDE
        var exposedAtTopEdge = false
        var exposedInsideCarvedSlope = false
        var exposedAtLeftSlope = false
        var exposedAtRightSlope = false

        for (subY in 0 until PIXELS_PER_BLOCK_SIDE) {
            val rowMask = world.pixelRows[rowBase + subY]
            for (subX in 0 until PIXELS_PER_BLOCK_SIDE) {
                val bit = 1 shl subX
                if ((rowMask and bit) != 0) continue // Destroyed sub-pixel

                // 1. Intact sub-pixel at top boundary of tile (subY == 0)
                if (subY == 0) {
                    if (isNeighborSubPixelOpenAir(world, tx, ty - 1, subX, PIXELS_PER_BLOCK_SIDE - 1)) {
                        exposedAtTopEdge = true
                    }
                } else {
                    // 2. Intact sub-pixel inside a carved slope/angle whose sub-pixel directly above (subX, subY - 1) is carved open air
                    val aboveRow = rowBase + subY - 1
                    if ((world.pixelRows[aboveRow] and bit) != 0 && (world.sandOverlayRows[aboveRow] and bit) == 0) {
                        exposedInsideCarvedSlope = true
                    }
                }

                // 3. Diagonal / side slope exposure on left or right faces
                if (subX == 0) {
                    if (isNeighborSubPixelOpenAir(world, tx - 1, ty, PIXELS_PER_BLOCK_SIDE - 1, subY)) {
                        exposedAtLeftSlope = true
                    }
                } else {
                    val lBit = 1 shl (subX - 1)
                    if ((rowMask and lBit) != 0 && (world.sandOverlayRows[rowBase + subY] and lBit) == 0) {
                        exposedInsideCarvedSlope = true
                    }
                }
                if (subX == PIXELS_PER_BLOCK_SIDE - 1) {
                    if (isNeighborSubPixelOpenAir(world, tx + 1, ty, 0, subY)) {
                        exposedAtRightSlope = true
                    }
                } else {
                    val rBit = 1 shl (subX + 1)
                    if ((rowMask and rBit) != 0 && (world.sandOverlayRows[rowBase + subY] and rBit) == 0) {
                        exposedInsideCarvedSlope = true
                    }
                }
            }
        }

        if (!exposedAtTopEdge && !exposedInsideCarvedSlope && !exposedAtLeftSlope && !exposedAtRightSlope) {
            return false
        }

        // Verify that at least one of the open air spaces touching this exposed dirt surface
        // receives true ambient surface sky light (not underground light diffused through solid tiles)
        if (exposedAtTopEdge && hasAmbientSurfaceSkyLightAtAirTile(world, tx, ty - 1)) return true
        if (exposedInsideCarvedSlope && (
                hasAmbientSurfaceSkyLightAtAirTile(world, tx, ty - 1) ||
                    (tx > 1 && hasAmbientSurfaceSkyLightAtAirTile(world, tx - 1, ty)) ||
                    (tx < w - 2 && hasAmbientSurfaceSkyLightAtAirTile(world, tx + 1, ty)) ||
                    (tx > 1 && hasAmbientSurfaceSkyLightAtAirTile(world, tx - 1, ty - 1)) ||
                    (tx < w - 2 && hasAmbientSurfaceSkyLightAtAirTile(world, tx + 1, ty - 1))
                )
        ) {
            return true
        }
        if (exposedAtLeftSlope && (
                hasAmbientSurfaceSkyLightAtAirTile(world, tx - 1, ty) ||
                    hasAmbientSurfaceSkyLightAtAirTile(world, tx - 1, ty - 1)
                )
        ) {
            return true
        }
        if (exposedAtRightSlope && (
                hasAmbientSurfaceSkyLightAtAirTile(world, tx + 1, ty) ||
                    hasAmbientSurfaceSkyLightAtAirTile(world, tx + 1, ty - 1)
                )
        ) {
            return true
        }

        return false
    }

    /**
     * Slowly grows grass outward from existing grass tiles onto adjacent bare dirt tiles
     * (including carved slopes, steps, and angles) when exposed to open air and ambient surface light.
     * Never spontaneously auto-fills isolated bare dirt without a neighboring grass source.
     */
    fun stepGrassSpreadTick(world: WorldBuffers, centerTx: Int, centerTy: Int) {
        val w = world.width
        val h = world.height
        val minTx = (centerTx - 56).coerceAtLeast(2)
        val maxTx = (centerTx + 56).coerceAtMost(w - 3)
        var spreadCount = 0
        val maxSpreadPerTick = 2
        val hasDaylightForGrowth = world.currentSunBrightness >= 0.25f

        // Snapshot existing grass tiles before spreading so a single tick never chain-cascades across multiple tiles
        val eligibleToGrow = ArrayList<Int>(4)

        fun evaluateSoilTile(tx: Int, ty: Int) {
            val idx = ty * w + tx
            val bId = world.blocks[idx]
            if (bId != BlockId.DIRT.id && bId != BlockId.GRASS.id) return
            val hasGrass = hasGrassOverlay(world, idx)
            val canHold = canSoilHoldGrassOverlay(world, tx, ty)

            if (hasGrass && !canHold) {
                if (bId == BlockId.GRASS.id) {
                    world.blocks[idx] = BlockId.DIRT.id
                }
                world.floraMeta[idx] = world.floraMeta[idx] and (GRASS_OVERLAY_BIT or GRASS_FLORA_MASK).inv()
                world.markChunkDirtyAtTile(tx, ty)
                world.markChunkDirtyAtTile(tx, ty - 1)
                return
            }

            // Grass only grows during ambient surface daylight/twilight and only from an adjacent existing grass tile
            if (!hasGrass && canHold && hasDaylightForGrowth && spreadCount < maxSpreadPerTick) {
                var adjacentGrassWeight = 0f
                for (dy in -1..1) {
                    val ny = ty + dy
                    if (ny !in 2 until (h - 4)) continue
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = tx + dx
                        if (nx !in 1 until (w - 1)) continue
                        val nIdx = ny * w + nx
                        if (hasGrassOverlay(world, nIdx)) {
                            // Direct horizontal or 1-tile diagonal slope neighbor
                            adjacentGrassWeight += if (dy == 0) 1.0f else 0.85f
                        }
                    }
                }
                // Also support steep 2-tile vertical steps/slopes if the intermediate air column is open
                if (adjacentGrassWeight == 0f) {
                    for (dx in -1..1) {
                        if (dx == 0) continue
                        val nx = tx + dx
                        if (nx !in 1 until (w - 1)) continue
                        for (dy in intArrayOf(-2, 2)) {
                            val ny = ty + dy
                            if (ny !in 2 until (h - 4)) continue
                            if (hasGrassOverlay(world, ny * w + nx)) {
                                adjacentGrassWeight += 0.45f
                            }
                        }
                    }
                }

                if (adjacentGrassWeight > 0f) {
                    // Slow, organic spread chance (~6.5% for 1 neighbor, capped at 11% for multiple neighbors)
                    val chance = (0.065f * adjacentGrassWeight).coerceAtMost(0.11f)
                    if (Random.nextFloat() < chance) {
                        eligibleToGrow.add(idx)
                        spreadCount++
                    }
                }
            }
        }

        // 1. Evaluate active region around the player (surface to upper slopes/trenches)
        for (tx in minTx..maxTx) {
            val surfY = world.surfaceHeights[tx]
            val minTy = (min(surfY - 4, centerTy - 24)).coerceAtLeast(4)
            val maxTy = (max(surfY + 14, centerTy + 20)).coerceAtMost(h - 6)
            for (ty in minTy..maxTy) {
                evaluateSoilTile(tx, ty)
            }
        }

        // 2. Sample a light sweep of global surface columns so distant grass also creeps slowly
        repeat(24) {
            val tx = Random.nextInt(4, w - 4)
            val surfY = world.surfaceHeights[tx]
            for (dy in -2..3) {
                val ty = (surfY + dy).coerceIn(4, h - 6)
                evaluateSoilTile(tx, ty)
            }
        }

        // Apply newly grown grass overlays after scan completes
        for (i in 0 until eligibleToGrow.size) {
            val idx = eligibleToGrow[i]
            val tx = idx % w
            val ty = idx / w
            val floraVariant = Random.nextInt(4)
            val baseMeta = world.floraMeta[idx] and (GRASS_OVERLAY_BIT or GRASS_FLORA_MASK).inv()
            world.floraMeta[idx] = baseMeta or GRASS_OVERLAY_BIT or (floraVariant shl GRASS_FLORA_SHIFT)
            world.markChunkDirtyAtTile(tx, ty)
            world.markChunkDirtyAtTile(tx, ty - 1)
        }
    }

    /**
     * Section 4: Dynamic Room Background Walls & Enclosure Mechanics
     * Flood-fills interior components around (centerTx, centerTy).
     * Valid room: <= 1,800 tiles, bounded by solid blocks or BlockId.DOOR, >= 1 DOOR on perimeter,
     * never leaks to map border or open sky above surfaceHeights[x].
     */
    fun updateDynamicRoomsAround(world: WorldBuffers, centerTx: Int, centerTy: Int) {
        val w = world.width
        val h = world.height
        val globalVisited = HashSet<Int>()

        for (dy in -2..2) {
            for (dx in -2..2) {
                val startTx = centerTx + dx
                val startTy = centerTy + dy
                if (startTx !in 1 until (w - 1) || startTy !in 1 until (h - 1)) continue
                val startIdx = startTy * w + startTx
                if (startIdx in globalVisited) continue
                if (isRoomBoundaryTile(world, startTx, startTy)) continue

                evaluateRoomComponent(world, startTx, startTy, globalVisited)
            }
        }
    }

    private fun isRoomBoundaryTile(world: WorldBuffers, tx: Int, ty: Int): Boolean {
        val idx = ty * world.width + tx
        val bId = BlockId.fromInt(world.blocks[idx])
        if (bId == BlockId.DOOR) return true
        val meta = GameRegistry.BLOCK_REGISTRY[bId] ?: return false
        return meta.solid
    }

    private fun evaluateRoomComponent(
        world: WorldBuffers,
        startTx: Int,
        startTy: Int,
        globalVisited: HashSet<Int>
    ) {
        val w = world.width
        val h = world.height
        val queue = IntArray(MAX_ROOM_INTERIOR_TILES + 8)
        var head = 0
        var tail = 0

        val startIdx = startTy * w + startTx
        queue[tail++] = startIdx
        globalVisited.add(startIdx)

        val interiorIndices = ArrayList<Int>(128)
        val voteCounts = HashMap<WallId, Int>()
        var hasDoorOnPerimeter = false
        var leakedOutdoors = false
        var adjacentExistingRoomWall: WallId? = null

        while (head < tail) {
            val currIdx = queue[head++]
            interiorIndices.add(currIdx)

            val cx = currIdx % w
            val cy = currIdx / w

            // Check leak to map border or open sky above surfaceHeights[cx]
            if (cx <= 1 || cx >= w - 2 || cy <= 1 || cy >= h - 2 || cy < world.surfaceHeights[cx] - 1) {
                leakedOutdoors = true
            }

            val ns = intArrayOf(
                currIdx - 1,
                currIdx + 1,
                currIdx - w,
                currIdx + w
            )
            for (nIdx in ns) {
                val nx = nIdx % w
                val ny = nIdx / w
                if (nx !in 0 until w || ny !in 0 until h) {
                    leakedOutdoors = true
                    continue
                }
                if (isRoomBoundaryTile(world, nx, ny)) {
                    val bId = BlockId.fromInt(world.blocks[nIdx])
                    if (bId == BlockId.DOOR) {
                        hasDoorOnPerimeter = true
                    }
                    val voteWall = resolveMaterialWallVote(bId, world.floraMeta[nIdx])
                    if (voteWall != null) {
                        voteCounts[voteWall] = (voteCounts[voteWall] ?: 0) + 1
                    }
                    val nWall = WallId.fromInt(world.walls[nIdx])
                    if (nWall.isPlayerRoomWall && adjacentExistingRoomWall == null) {
                        adjacentExistingRoomWall = nWall
                    }
                } else if (nIdx !in globalVisited) {
                    globalVisited.add(nIdx)
                    if (tail < MAX_ROOM_INTERIOR_TILES) {
                        queue[tail++] = nIdx
                    } else {
                        leakedOutdoors = true
                    }
                }
            }
        }

        val isValidRoom = !leakedOutdoors &&
            hasDoorOnPerimeter &&
            interiorIndices.size in 4..MAX_ROOM_INTERIOR_TILES

        if (isValidRoom) {
            val chosenWall = adjacentExistingRoomWall
                ?: voteCounts.maxByOrNull { it.value }?.key
                ?: WallId.DYNAMIC_OAK_WALL
            for (idx in interiorIndices) {
                if (world.walls[idx] != chosenWall.id) {
                    world.walls[idx] = chosenWall.id
                    world.markChunkDirtyAtTile(idx % w, idx / w)
                }
            }
        } else {
            // Breach Rule: revert any dynamic room walls in this component back to naturalWalls
            for (idx in interiorIndices) {
                val curWall = WallId.fromInt(world.walls[idx])
                if (curWall.isPlayerRoomWall && curWall != WallId.WOOD_HOUSE_WALL && curWall != WallId.BRICK_HOUSE_WALL) {
                    val nat = world.naturalWalls[idx]
                    if (world.walls[idx] != nat) {
                        world.walls[idx] = nat
                        world.markChunkDirtyAtTile(idx % w, idx / w)
                    }
                }
            }
        }
    }

    private fun resolveMaterialWallVote(blockId: BlockId, floraMeta: Int): WallId? {
        val species = floraMeta and 0x03
        return when (blockId) {
            BlockId.WOOD, BlockId.WOOD_PLANK, BlockId.DOOR -> when (species) {
                1 -> WallId.DYNAMIC_BIRCH_WALL
                2 -> WallId.DYNAMIC_IRONWOOD_WALL
                else -> WallId.DYNAMIC_OAK_WALL
            }
            BlockId.STONE, BlockId.STONE_BRICK, BlockId.COPPER_ORE, BlockId.IRON_ORE,
            BlockId.QUARTZ_CRYSTAL, BlockId.MYTHRIL_ORE, BlockId.COBALT_ORE, BlockId.GLASS -> WallId.DYNAMIC_STONE_WALL
            BlockId.DIRT, BlockId.GRASS -> WallId.DYNAMIC_DIRT_WALL
            BlockId.SAND, BlockId.SANDSTONE -> WallId.DYNAMIC_SANDSTONE_WALL
            BlockId.SNOW, BlockId.PERMAFROST, BlockId.CRYO_ORE -> WallId.DYNAMIC_ICE_WALL
            BlockId.FUNGAL_SOIL, BlockId.SPORE_CAP -> WallId.DYNAMIC_FUNGAL_WALL
            BlockId.BASALT, BlockId.OBSIDIAN, BlockId.INFERNAL_ORE -> WallId.DYNAMIC_BASALT_WALL
            else -> null
        }
    }

    fun isTileSolidForCollision(world: WorldBuffers, tx: Int, ty: Int): Boolean {
        if (tx < 0 || tx >= world.width || ty < 0 || ty >= world.height) return true
        val idx = ty * world.width + tx
        val blockId = BlockId.fromInt(world.blocks[idx])
        if (blockId == BlockId.AIR) return false
        if (blockId == BlockId.DOOR) {
            return (world.floraMeta[idx] and DOOR_OPEN_BIT) == 0
        }
        val meta = GameRegistry.BLOCK_REGISTRY[blockId] ?: return false
        return meta.solid
    }

    /**
     * Checks if a specific 2x2 world-pixel sub-pixel `(px, py)` inside tile `(tx, ty)` is solid
     * (used for Section 5.2 sub-pixel AABB collision, automatic 4-sub-pixel ground step-up, and dual-layer sand physics).
     */
    fun isSubPixelSolid(world: WorldBuffers, tx: Int, ty: Int, px: Int, py: Int): Boolean {
        if (tx !in 0 until world.width || ty !in 0 until world.height) return true
        val idx = ty * world.width + tx
        val rowOffset = idx * PIXELS_PER_BLOCK_SIDE + py.coerceIn(0, 7)
        val bit = 1 shl px.coerceIn(0, 7)
        if ((world.sandOverlayRows[rowOffset] and bit) != 0) return true
        val blockId = BlockId.fromInt(world.blocks[idx])
        if (blockId == BlockId.AIR) return false
        if (blockId == BlockId.DOOR) return (world.floraMeta[idx] and DOOR_OPEN_BIT) == 0
        val meta = GameRegistry.BLOCK_REGISTRY[blockId] ?: return false
        if (!meta.solid) return false
        val rowMask = world.pixelRows[rowOffset]
        return (rowMask and bit) == 0
    }

    /**
     * Section 5.2: True 2x2 Sub-Pixel AABB Terrain Collision Check
     */
    fun collidesWithSolidSubPixels(
        world: WorldBuffers,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ): Boolean {
        val minSubX = floor((x + 1.2f) / SUB_PIXEL_SIZE_PX).toInt()
        val maxSubX = floor((x + w - 1.2f) / SUB_PIXEL_SIZE_PX).toInt()
        val minSubY = floor((y + 1.2f) / SUB_PIXEL_SIZE_PX).toInt()
        val maxSubY = floor((y + h - 0.6f) / SUB_PIXEL_SIZE_PX).toInt()

        for (subY in minSubY..maxSubY) {
            val ty = subY shr 3
            val py = subY and 7
            for (subX in minSubX..maxSubX) {
                val tx = subX shr 3
                val px = subX and 7
                if (isSubPixelSolid(world, tx, ty, px, py)) return true
            }
        }
        return false
    }

    /**
     * Section 1: Cellular Fluid Sub-Pixel Index lookup: fluidIdx = (idx << 6) | (py << 3) | px
     */
    fun isFluidSubPixelActive(world: WorldBuffers, fluidIdx: Int): Boolean {
        val idx = fluidIdx ushr 6
        if (idx !in 0 until world.totalTiles) return false
        val py = (fluidIdx ushr 3) and 7
        val px = fluidIdx and 7
        return (world.fluidRows[idx * PIXELS_PER_BLOCK_SIDE + py] and (1 shl px)) != 0
    }

    fun isTilePlatform(world: WorldBuffers, tx: Int, ty: Int): Boolean {
        if (tx < 0 || tx >= world.width || ty < 0 || ty >= world.height) return false
        val idx = ty * world.width + tx
        val blockId = BlockId.fromInt(world.blocks[idx])
        val meta = GameRegistry.BLOCK_REGISTRY[blockId] ?: return false
        return meta.platform
    }

    fun getPlayerGearStats(player: PlayerState): ResolvedGearStats {
        var defense = 0
        var miningBonus = 0f
        var damageBonus = 0f
        var arcBonus = 0f
        var reachBonus = 0f
        var speedBonus = 0f

        listOf(player.equippedArmor.head, player.equippedArmor.chest, player.equippedArmor.legs).forEach { slot ->
            if (slot != null) {
                val item = GameRegistry.ITEM_REGISTRY[slot.itemId]
                val mod = GameRegistry.MODIFIER_PREFIXES[slot.modifierId] ?: GameRegistry.MODIFIER_PREFIXES["standard"]!!
                if (item != null) {
                    defense += item.defenseBonus
                    miningBonus += item.miningBonus * mod.miningSpeedMult
                    damageBonus += item.damageBonus * mod.damageMult
                    arcBonus += item.arcBonus * mod.arcWidthMult
                    reachBonus += item.reachBonus
                    speedBonus += item.speedBonus
                }
            }
        }

        return ResolvedGearStats(
            totalDefense = defense,
            miningMult = 1f + miningBonus,
            damageMult = 1f + damageBonus,
            arcMult = 1f + arcBonus,
            reachMult = 1f + reachBonus,
            speedMult = 1f + speedBonus
        )
    }

    fun resolveActiveSwingStats(
        slot: InventorySlot?,
        player: PlayerState,
        activeWeather: WeatherId,
        unlockedWorldTier: Int = 0
    ): ResolvedSwingStats {
        val gear = getPlayerGearStats(player)
        val item = slot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
        val isToolOrWeapon = item != null && (
            item.category == ItemCategory.SWORD ||
                item.category == ItemCategory.AXE ||
                item.category == ItemCategory.PICKAXE ||
                item.utilityKind == UtilityToolKind.SHOVEL
            )
        val mod = if (isToolOrWeapon) {
            slot?.modifierId?.let { GameRegistry.MODIFIER_PREFIXES[it] }
                ?: GameRegistry.MODIFIER_PREFIXES["standard"]!!
        } else {
            GameRegistry.MODIFIER_PREFIXES["standard"]!!
        }
        val weatherDef = GameRegistry.WEATHER_REGISTRY[activeWeather] ?: GameRegistry.WEATHER_REGISTRY[WeatherId.CLEAR]!!
        val tierMult = 1f + unlockedWorldTier * 0.08f
        val activeElement = mod.elementBonus ?: (if (isToolOrWeapon) item?.element else null) ?: ElementType.PHYSICAL

        val baseArcDeg = if (isToolOrWeapon) item?.swingArcDegrees ?: MINIMUM_SWING_ARC_DEGREES else MINIMUM_SWING_ARC_DEGREES
        val baseReachTiles = if (isToolOrWeapon) item?.reachTiles ?: MINIMUM_SWING_REACH_TILES else MINIMUM_SWING_REACH_TILES
        val baseDamage = if (isToolOrWeapon) item?.weaponDamage ?: MINIMUM_SWING_DAMAGE else MINIMUM_SWING_DAMAGE
        val baseToolPower = if (isToolOrWeapon) item?.toolPower ?: MINIMUM_TOOL_POWER else MINIMUM_TOOL_POWER
        val baseBudget = if (isToolOrWeapon) item?.pixelCarveBudget ?: MINIMUM_PIXEL_CARVE_BUDGET else MINIMUM_PIXEL_CARVE_BUDGET

        val weatherSynergyMult = if (mod.weatherSynergy == activeWeather) mod.weatherBonusMult else 1f
        val elementWeatherMult = if (activeWeather != WeatherId.CLEAR && activeElement == weatherDef.elementBoost) {
            weatherDef.elementBoostMultiplier
        } else 1f

        val effectiveArcDegrees = (baseArcDeg * 1.35f * mod.arcWidthMult * gear.arcMult).coerceIn(20f, 168f)
        val effectiveReachTiles = ((baseReachTiles + 0.65f) * gear.reachMult).coerceIn(2.0f, 6.5f)
        val effectiveDamageFloat = baseDamage * mod.damageMult * gear.damageMult * tierMult * weatherSynergyMult * elementWeatherMult
        val effectiveToolPowerInt = (baseToolPower * gear.miningMult * tierMult).roundToInt()
        val effectiveCarveBudgetFloat = (baseBudget * 1.2f * (effectiveDamageFloat / 15f) *
            mod.miningSpeedMult * gear.miningMult * weatherDef.miningMultiplier * weatherSynergyMult).coerceAtLeast(1.5f)

        return ResolvedSwingStats(
            isWeaponOrTool = isToolOrWeapon,
            toolPower = effectiveToolPowerInt,
            effectiveToolPower = effectiveToolPowerInt * mod.miningSpeedMult * weatherDef.miningMultiplier * weatherSynergyMult,
            damage = effectiveDamageFloat.roundToInt().coerceAtLeast(2),
            pixelCarveBudget = effectiveCarveBudgetFloat.roundToInt().coerceAtLeast(2),
            arcDegrees = effectiveArcDegrees,
            reachTiles = effectiveReachTiles,
            colorHex = if (isToolOrWeapon && item != null) item.iconColorHex else 0xFF94A3B8,
            accentColorHex = if (isToolOrWeapon && item != null) item.iconAccentHex else 0xFFE2E8F0,
            element = activeElement,
            miningSpeedMult = mod.miningSpeedMult,
            weatherSynergyMult = weatherSynergyMult,
            effectiveCarveBudget = effectiveCarveBudgetFloat
        )
    }

    /**
     * Counts active FluidType.WATER sub-pixels in the 3x3 basin around (centerTx, centerTy).
     * Returns Pair(totalWaterSubPixels, Pair(bestWaterTx, bestWaterTy)).
     */
    fun countWaterSubPixelsInBasin(
        world: WorldBuffers,
        centerTx: Int,
        centerTy: Int
    ): Pair<Int, Pair<Int, Int>> {
        var totalWaterPixels = 0
        var bestTx = centerTx
        var bestTy = centerTy
        var bestDist = Int.MAX_VALUE

        for (dy in -2..2) {
            val ty = centerTy + dy
            if (ty !in 1 until (world.height - 1)) continue
            for (dx in -2..2) {
                val tx = centerTx + dx
                if (tx !in 1 until (world.width - 1)) continue
                val idx = ty * world.width + tx
                if (FluidType.fromInt(world.fluidTypes[idx]) == FluidType.WATER && world.fluids[idx] > 0.01f) {
                    val tilePixels = (world.fluids[idx] * PIXELS_PER_FULL_BLOCK).roundToInt().coerceIn(1, PIXELS_PER_FULL_BLOCK)
                    totalWaterPixels += tilePixels
                    val dist = abs(dx) + abs(dy)
                    if (dist < bestDist) {
                        bestDist = dist
                        bestTx = tx
                        bestTy = ty
                    }
                }
            }
        }
        return totalWaterPixels to (bestTx to bestTy)
    }

    /**
     * Section 6.1: Mining & Sub-Pixel Carving Formula with Strict Tool Role Separation:
     * - Pickaxes (ItemCategory.PICKAXE): Only destroy non-flora blocks ABOVE the player's standing level (wy < playerStandingY).
     * - Shovels (UtilityToolKind.SHOVEL): Only destroy non-flora blocks UNDER the player's standing level (wy >= playerStandingY).
     * - Axes (ItemCategory.AXE): Only destroy trees, berry bushes, cacti, fungal spore caps, and wooden props/stations.
     * - Swords (ItemCategory.SWORD): Deal danger to enemies only (0 block destruction).
     * - All tools enforce material quality tier checks (swingStats.toolPower >= meta.hardness).
     */
    fun applySwingArcPerPixelDestruction(
        world: WorldBuffers,
        centerX: Float,
        centerY: Float,
        playerStandingY: Float,
        aimAngleRad: Float,
        swingStats: ResolvedSwingStats,
        activeItem: ItemDefinition?,
        activeWeather: WeatherId,
        outDrops: MutableList<DroppedPixelEntity>,
        outFallingTrees: MutableList<FallingTreeEntity>? = null,
        unlockedWorldTier: Int = 0
    ): Int {
        val isPickaxe = activeItem?.category == ItemCategory.PICKAXE
        val isShovel = activeItem?.utilityKind == UtilityToolKind.SHOVEL
        val isAxe = activeItem?.category == ItemCategory.AXE
        val isSword = activeItem?.category == ItemCategory.SWORD
        val isBareHandOrOther = !isPickaxe && !isShovel && !isAxe && !isSword

        val reachPx = swingStats.reachTiles * TILE_SIZE
        val arcHalfRad = (swingStats.arcDegrees * 0.5f) * (PI.toFloat() / 180f)
        val innerRadSq = 9f
        val outerRadSq = reachPx * reachPx
        val minTx = floor((centerX - reachPx) / TILE_SIZE).toInt().coerceAtLeast(1)
        val maxTx = ceil((centerX + reachPx) / TILE_SIZE).toInt().coerceAtMost(world.width - 2)
        val minTy = floor((centerY - reachPx) / TILE_SIZE).toInt().coerceAtLeast(1)
        val maxTy = ceil((centerY + reachPx) / TILE_SIZE).toInt().coerceAtMost(world.height - 2)

        val weatherDef = GameRegistry.WEATHER_REGISTRY[activeWeather] ?: GameRegistry.WEATHER_REGISTRY[WeatherId.CLEAR]!!
        val subPixelSize = TILE_SIZE.toFloat() / PIXELS_PER_BLOCK_SIDE

        data class SubPixelCandidate(
            val tileIdx: Int,
            val tx: Int,
            val ty: Int,
            val px: Int,
            val py: Int,
            val worldX: Float,
            val worldY: Float,
            val distSq: Float,
            val isSandOverlay: Boolean
        )

        val candidates = ArrayList<SubPixelCandidate>(64)

        for (ty in minTy..maxTy) {
            for (tx in minTx..maxTx) {
                val idx = ty * world.width + tx
                val blockId = BlockId.fromInt(world.blocks[idx])
                if (blockId == BlockId.AIR ||
                    blockId == BlockId.BEDROCK ||
                    blockId == BlockId.PORTAL_MONOLITH ||
                    blockId == BlockId.PORTAL_RIFT
                ) continue
                val hasSandOverlay = blockId != BlockId.SAND && WorldParityEngine.countOverlaySandPixels(world, idx) > 0

                val pRowBase = idx * PIXELS_PER_BLOCK_SIDE
                val tileWorldX = tx * TILE_SIZE.toFloat()
                val tileWorldY = ty * TILE_SIZE.toFloat()

                for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                    val rowBits = world.pixelRows[pRowBase + py] and 0xFF
                    val sandBits = if (hasSandOverlay) (world.sandOverlayRows[pRowBase + py] and 0xFF) else 0
                    if (rowBits == 0xFF && sandBits == 0) continue

                    val wy = tileWorldY + (py + 0.5f) * subPixelSize
                    val dy = wy - centerY

                    for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                        val bit = 1 shl px
                        val hostIntact = (rowBits and bit) == 0
                        val overlayHere = hasSandOverlay && (sandBits and bit) != 0
                        if (!hostIntact && !overlayHere) continue

                        val wx = tileWorldX + (px + 0.5f) * subPixelSize
                        val dx = wx - centerX
                        val distSq = dx * dx + dy * dy
                        if (distSq < innerRadSq || distSq > outerRadSq) continue

                        val angle = atan2(dy, dx)
                        val angleDiff = abs(atan2(sin(angle - aimAngleRad), cos(angle - aimAngleRad)))
                        if (angleDiff <= arcHalfRad) {
                            candidates.add(
                                SubPixelCandidate(
                                    tileIdx = idx, tx = tx, ty = ty, px = px, py = py,
                                    worldX = wx, worldY = wy, distSq = distSq,
                                    isSandOverlay = !hostIntact && overlayHere
                                )
                            )
                        }
                    }
                }
            }
        }

        if (candidates.isEmpty()) return 0
        candidates.sortBy { it.distSq }

        var remainingEnergy = max(1.5f, swingStats.effectiveCarveBudget)
        var totalCarvedPixels = 0
        var roomCheckTx = -1
        var roomCheckTy = -1

        data class TileCarveGroup(
            val tx: Int,
            val ty: Int,
            val blockId: BlockId,
            val tileMeta: Int,
            var fullyCleared: Boolean = false,
            var count: Int = 0,
            var sumX: Float = 0f,
            var sumY: Float = 0f
        )

        val carvedGroups = linkedMapOf<Int, TileCarveGroup>()
        val modifiedTiles = linkedSetOf<Int>()

        for (c in candidates) {
            if (remainingEnergy <= 0f) break
            val hostId = BlockId.fromInt(world.blocks[c.tileIdx])
            if (hostId == BlockId.AIR) continue
            val hostMeta = world.floraMeta[c.tileIdx]
            // Player-placed blocks & furniture are handled via applyWholeBlockSwingHit (with crack feedback)
            if (!c.isSandOverlay && ((hostMeta and PLAYER_PLACED_BIT) != 0 || com.terraforge.excavation.data.FurnitureRegistry.isFurnitureBlockId(hostId) || hostId == BlockId.TORCH)) {
                continue
            }

            val blockId = if (c.isSandOverlay) BlockId.SAND else hostId
            val meta = GameRegistry.BLOCK_REGISTRY[blockId] ?: continue

            val isTreeOrWoody = !c.isSandOverlay && (blockId == BlockId.WOOD || blockId == BlockId.CACTUS || blockId == BlockId.SPORE_CAP)
            val isSoftBrush = !c.isSandOverlay && (blockId == BlockId.LEAVES || blockId == BlockId.BERRY_BUSH || blockId == BlockId.TREE_SAPLING)
            val isTerrainOrStone = c.isSandOverlay || (!isTreeOrWoody && !isSoftBrush)

            when {
                isAxe -> if (!isTreeOrWoody && !isSoftBrush) continue
                isSword -> if (!isSoftBrush && blockId != BlockId.CACTUS && blockId != BlockId.SPORE_CAP) continue
                isPickaxe -> if (!isTerrainOrStone || c.worldY >= playerStandingY) continue
                isShovel -> if (!isTerrainOrStone || c.worldY < playerStandingY) continue
                isBareHandOrOther -> if (!isSoftBrush) continue
            }

            if (meta.requiredWorldTier > unlockedWorldTier) continue

            var checkedPower = swingStats.toolPower
            if (activeItem != null && meta.preferredTool == activeItem.category) {
                checkedPower = (checkedPower * 1.35f).roundToInt()
            } else if (isShovel) {
                checkedPower = (checkedPower * 1.45f).roundToInt()
            }
            if (checkedPower < meta.hardness) continue

            var synergyMult = 1.0f
            val isGranular = c.isSandOverlay || blockId == BlockId.SAND || blockId == BlockId.DIRT || blockId == BlockId.GRASS || blockId == BlockId.SNOW || blockId == BlockId.FUNGAL_SOIL
            if (activeItem != null && meta.preferredTool == activeItem.category) {
                synergyMult *= 1.55f
            } else if (isShovel) {
                synergyMult *= if (isGranular) (activeItem?.granularBonusMult ?: 2.25f) else 1.25f
            }
            if (meta.weatherVulnerability?.weather == activeWeather) {
                synergyMult *= meta.weatherVulnerability.multiplier
            }
            synergyMult *= swingStats.weatherSynergyMult
            if (activeWeather != WeatherId.CLEAR && weatherDef.elementBoost == swingStats.element) {
                synergyMult *= weatherDef.elementBoostMultiplier
            }
            if (meta.preferredElement != null && meta.preferredElement == swingStats.element) {
                synergyMult *= 1.4f
            }

            val effectiveResistance = if (swingStats.element == ElementType.CORROSIVE) {
                meta.materialResistance * 0.45f
            } else {
                meta.materialResistance
            }
            val pixelEnergyCost = max(0.18f, (meta.pixelHp + effectiveResistance) / synergyMult)
            if (remainingEnergy < pixelEnergyCost && totalCarvedPixels > 0) break

            val pRowIdx = c.tileIdx * PIXELS_PER_BLOCK_SIDE + c.py
            val bit = 1 shl c.px

            if (c.isSandOverlay) {
                if ((world.sandOverlayRows[pRowIdx] and bit) != 0) {
                    world.sandOverlayRows[pRowIdx] = world.sandOverlayRows[pRowIdx] and bit.inv()
                    remainingEnergy -= pixelEnergyCost
                    totalCarvedPixels++
                    world.markChunkDirtyAtTile(c.tx, c.ty)
                    val gKey = (c.tileIdx shl 1) or 1
                    val grp = carvedGroups.getOrPut(gKey) {
                        TileCarveGroup(c.tx, c.ty, BlockId.SAND, 0)
                    }
                    grp.count++
                    grp.sumX += c.worldX
                    grp.sumY += c.worldY
                }
                continue
            }

            if ((world.pixelRows[pRowIdx] and bit) != 0) continue
            world.pixelRows[pRowIdx] = world.pixelRows[pRowIdx] or bit
            world.destroyedPixelCounts[c.tileIdx] += 1
            remainingEnergy -= pixelEnergyCost
            totalCarvedPixels++
            modifiedTiles.add(c.tileIdx)
            world.markChunkDirtyAtTile(c.tx, c.ty)
            if (c.py == 0 && c.ty > 0) world.markChunkDirtyAtTile(c.tx, c.ty - 1)

            // If top-surface turf sub-pixels of a grass-covered dirt block are carved away, strip the grass overlay
            // so the newly exposed/sloped bare soil must slowly regrow grass from a neighboring grass tile
            if (c.py <= 1 && (blockId == BlockId.DIRT || blockId == BlockId.GRASS) && hasGrassOverlay(world, c.tileIdx)) {
                val topRowCarved = Integer.bitCount(world.pixelRows[c.tileIdx * PIXELS_PER_BLOCK_SIDE] and 0xFF)
                if (topRowCarved >= 3) {
                    if (world.blocks[c.tileIdx] == BlockId.GRASS.id) {
                        world.blocks[c.tileIdx] = BlockId.DIRT.id
                    }
                    world.floraMeta[c.tileIdx] = world.floraMeta[c.tileIdx] and (GRASS_OVERLAY_BIT or GRASS_FLORA_MASK).inv()
                    if (c.ty > 0) world.markChunkDirtyAtTile(c.tx, c.ty - 1)
                }
            }

            val gKey = c.tileIdx shl 1
            val grp = carvedGroups.getOrPut(gKey) {
                TileCarveGroup(c.tx, c.ty, blockId, hostMeta)
            }
            grp.count++
            grp.sumX += c.worldX
            grp.sumY += c.worldY

            // Berry bushes are evaluated as a connected cluster below at 75% removal
            if (blockId != BlockId.BERRY_BUSH && world.destroyedPixelCounts[c.tileIdx] >= PIXELS_PER_FULL_BLOCK) {
                grp.fullyCleared = true
                val overlayCount = WorldParityEngine.countOverlaySandPixels(world, c.tileIdx)
                val baseRow = c.tileIdx * PIXELS_PER_BLOCK_SIDE
                if (overlayCount > 0 && blockId != BlockId.SAND) {
                    world.blocks[c.tileIdx] = BlockId.SAND.id
                    world.floraMeta[c.tileIdx] = 0
                    for (ry in 0 until PIXELS_PER_BLOCK_SIDE) {
                        val sBits = world.sandOverlayRows[baseRow + ry] and 0xFF
                        world.pixelRows[baseRow + ry] = sBits.inv() and 0xFF
                        world.sandOverlayRows[baseRow + ry] = 0
                    }
                    world.destroyedPixelCounts[c.tileIdx] = PIXELS_PER_FULL_BLOCK - overlayCount
                } else {
                    world.blocks[c.tileIdx] = BlockId.AIR.id
                    world.destroyedPixelCounts[c.tileIdx] = 0
                    world.floraMeta[c.tileIdx] = 0
                    resetTilePixels(world, c.tileIdx)
                    roomCheckTx = c.tx
                    roomCheckTy = c.ty
                }
                if (c.ty > 0) world.markChunkDirtyAtTile(c.tx, c.ty - 1)
            }
        }

        // 75% connected Berry Bush collapse + ripe berry bonus harvest
        val evaluatedBushes = HashSet<Int>()
        for (grp in carvedGroups.values.toList()) {
            if (grp.blockId != BlockId.BERRY_BUSH) continue
            val tileIdx = grp.ty * world.width + grp.tx
            if (tileIdx in evaluatedBushes) continue
            if (BlockId.fromInt(world.blocks[tileIdx]) != BlockId.BERRY_BUSH) continue
            val cluster = WorldParityEngine.resolveConnectedBushTiles(world, grp.tx, grp.ty)
            if (cluster.isEmpty()) continue
            var destroyedTotal = 0
            var wasRipe = false
            var minBx = Int.MAX_VALUE
            var maxBx = Int.MIN_VALUE
            var minBy = Int.MAX_VALUE
            var maxBy = Int.MIN_VALUE
            for (bIdx in cluster) {
                evaluatedBushes.add(bIdx)
                destroyedTotal += world.destroyedPixelCounts[bIdx]
                if ((world.floraMeta[bIdx] and BERRY_RIPE_BIT) != 0) wasRipe = true
                val bx = bIdx % world.width
                val by = bIdx / world.width
                minBx = min(minBx, bx); maxBx = max(maxBx, bx)
                minBy = min(minBy, by); maxBy = max(maxBy, by)
            }
            val totalPixels = cluster.size * PIXELS_PER_FULL_BLOCK
            if (destroyedTotal >= ceil(totalPixels * 0.75f).toInt()) {
                for (bIdx in cluster) {
                    val remainingIntact = (PIXELS_PER_FULL_BLOCK - world.destroyedPixelCounts[bIdx]).coerceAtLeast(0)
                    val bx = bIdx % world.width
                    val by = bIdx / world.width
                    val bMeta = world.floraMeta[bIdx]
                    val bg = carvedGroups.getOrPut(bIdx shl 1) {
                        TileCarveGroup(bx, by, BlockId.BERRY_BUSH, bMeta)
                    }
                    bg.count += remainingIntact
                    bg.sumX += (bx + 0.5f) * TILE_SIZE * max(1, remainingIntact)
                    bg.sumY += (by + 0.5f) * TILE_SIZE * max(1, remainingIntact)
                    bg.fullyCleared = true
                    totalCarvedPixels += remainingIntact
                    world.blocks[bIdx] = BlockId.AIR.id
                    world.floraMeta[bIdx] = 0
                    world.destroyedPixelCounts[bIdx] = 0
                    resetTilePixels(world, bIdx)
                    world.markChunkDirtyAtTile(bx, by)
                }
                if (wasRipe) {
                    val clusterWidth = maxBx - minBx + 1
                    val berryCount = when {
                        clusterWidth >= 3 -> Random.nextInt(3, 7)
                        clusterWidth >= 2 -> Random.nextInt(2, 5)
                        else -> Random.nextInt(1, 4)
                    }
                    outDrops.add(
                        DroppedPixelEntity(
                            id = "berry_${System.nanoTime()}_$tileIdx",
                            pixelItemId = "wild_berry",
                            pixelCount = berryCount,
                            x = ((minBx + maxBx + 1) * 0.5f) * TILE_SIZE,
                            y = ((minBy + maxBy + 1) * 0.5f) * TILE_SIZE,
                            vx = (Random.nextFloat() - 0.5f) * 2.2f,
                            vy = -2.6f,
                            colorHex = 0xFFE11D48,
                            accentColorHex = 0xFFFDA4AF
                        )
                    )
                }
            }
        }

        // Tree detachment & dynamic room check
        for (tileIdx in modifiedTiles) {
            val tx = tileIdx % world.width
            val ty = tileIdx / world.width
            val fallDir = if ((tx + 0.5f) * TILE_SIZE >= centerX) 1f else -1f
            detachUnsupportedTreesAround(world, tx, ty, fallDir, outDrops, outFallingTrees)
        }
        if (roomCheckTx != -1) {
            updateDynamicRoomsAround(world, roomCheckTx, roomCheckTy)
        }

        // Spawn physical dropped entities (1..8 bundles per carved tile, plus sapling seeds & prickly pear fruit)
        for (grp in carvedGroups.values) {
            val meta = GameRegistry.BLOCK_REGISTRY[grp.blockId] ?: continue
            if (grp.count <= 0) continue

            if (grp.blockId == BlockId.TREE_SAPLING) {
                if (grp.fullyCleared) {
                    val seedId = GameRegistry.getTreeSeedItemIdForSpecies(grp.tileMeta)
                    val seedDef = GameRegistry.ITEM_REGISTRY[seedId]
                    outDrops.add(
                        DroppedPixelEntity(
                            id = "sap_${System.nanoTime()}_${grp.tx}_${grp.ty}",
                            pixelItemId = seedId,
                            pixelCount = 1,
                            x = (grp.tx + 0.5f) * TILE_SIZE,
                            y = (grp.ty + 0.5f) * TILE_SIZE,
                            vx = (Random.nextFloat() - 0.5f) * 1.8f,
                            vy = -2.2f,
                            colorHex = seedDef?.iconColorHex ?: 0xFF22C55E,
                            accentColorHex = seedDef?.iconAccentHex ?: 0xFFB66F36
                        )
                    )
                }
                continue
            }

            val species = grp.tileMeta and 0x03
            val dropId = resolvePixelStackDropId(grp.blockId, species, meta)
            if (dropId.isNotEmpty()) {
                val isWood = grp.blockId == BlockId.WOOD || grp.blockId == BlockId.WOOD_PLANK
                val woodCols = if (isWood) GameRegistry.getWoodDropColors(species) else null
                val primaryCol = woodCols?.first ?: meta.primaryColorHex
                val secondaryCol = woodCols?.second ?: meta.secondaryColorHex
                val accentCol = woodCols?.third ?: meta.accentColorHex

                val numEntities = min(grp.count, ceil(grp.count / 3f).toInt().coerceIn(1, 8))
                val basePer = grp.count / numEntities
                var rem = grp.count % numEntities
                val avgX = grp.sumX / grp.count
                val avgY = grp.sumY / grp.count

                for (i in 0 until numEntities) {
                    val bundle = basePer + if (rem > 0) { rem--; 1 } else 0
                    outDrops.add(
                        DroppedPixelEntity(
                            id = "px_${System.nanoTime()}_${grp.tx}_${grp.ty}_$i",
                            pixelItemId = dropId,
                            pixelCount = bundle,
                            x = avgX + (Random.nextFloat() - 0.5f) * 4f,
                            y = avgY + (Random.nextFloat() - 0.5f) * 4f,
                            vx = (Random.nextFloat() - 0.5f) * 2.8f,
                            vy = -Random.nextFloat() * 2.4f - 0.6f,
                            colorHex = if (i % 2 == 0) primaryCol else secondaryCol,
                            accentColorHex = accentCol
                        )
                    )
                }
            }

            // Fruiting desert cactus crowns drop a healing Prickly Pear Fruit
            if (grp.blockId == BlockId.CACTUS && grp.fullyCleared && (grp.tileMeta and BERRY_RIPE_BIT) != 0) {
                outDrops.add(
                    DroppedPixelEntity(
                        id = "cfruit_${System.nanoTime()}_${grp.tx}_${grp.ty}",
                        pixelItemId = "cactus_fruit",
                        pixelCount = 1,
                        x = (grp.tx + 0.5f) * TILE_SIZE,
                        y = (grp.ty + 0.35f) * TILE_SIZE,
                        vx = (Random.nextFloat() - 0.5f) * 2.2f,
                        vy = -2.7f,
                        colorHex = 0xFFE11D48,
                        accentColorHex = 0xFFFDA4AF
                    )
                )
            }
        }

        return totalCarvedPixels
    }

    /**
     * Checks whether `(tx, ty)` is a completely intact full block capable of supporting a tree above it.
     */
    fun isFullSupportingBlockForTree(world: WorldBuffers, tx: Int, ty: Int): Boolean {
        if (tx !in 0 until world.width || ty !in 0 until world.height) return false
        val idx = ty * world.width + tx
        val bId = BlockId.fromInt(world.blocks[idx])
        if (bId == BlockId.AIR ||
            bId == BlockId.LEAVES ||
            bId == BlockId.DOOR ||
            bId == BlockId.TORCH ||
            bId == BlockId.TREE_SAPLING ||
            bId == BlockId.BERRY_BUSH
        ) {
            return false
        }
        val meta = GameRegistry.BLOCK_REGISTRY[bId] ?: return false
        if (!meta.solid) return false
        return world.destroyedPixelCounts[idx] == 0
    }

    /**
     * Checks `(tx, ty)` and `(tx, ty - 1)` whenever pixels are removed.
     * When a tree block no longer has another full block under it, detaches the entire unsupported tree
     * and canopy into a `FallingTreeEntity` (or immediate drops if `outFallingTrees == null`).
     */
    fun detachUnsupportedTreesAround(
        world: WorldBuffers,
        tx: Int,
        ty: Int,
        fallDir: Float = 1f,
        outDrops: MutableList<DroppedPixelEntity>? = null,
        outFallingTrees: MutableList<FallingTreeEntity>? = null
    ) {
        for (checkDy in 0 downTo -1) {
            val checkTy = ty + checkDy
            if (checkTy !in 2 until (world.height - 2)) continue
            val idx = checkTy * world.width + tx
            val bId = BlockId.fromInt(world.blocks[idx])
            if (bId != BlockId.WOOD) continue
            val metaFlags = world.floraMeta[idx]
            if ((metaFlags and PLAYER_PLACED_BIT) != 0 || (metaFlags and TREE_ATTACHMENT_BIT) != 0) continue

            if (!isFullSupportingBlockForTree(world, tx, checkTy + 1)) {
                detachTreeAtBase(world, tx, checkTy, fallDir, outDrops, outFallingTrees)
            }
        }
    }

    private fun detachTreeAtBase(
        world: WorldBuffers,
        trunkTx: Int,
        baseUnsupportedTy: Int,
        fallDir: Float,
        outDrops: MutableList<DroppedPixelEntity>?,
        outFallingTrees: MutableList<FallingTreeEntity>?
    ) {
        val w = world.width
        val h = world.height
        val baseIdx = baseUnsupportedTy * w + trunkTx
        val treeSpecies = world.floraMeta[baseIdx] and 0x03

        // Walk down first if contiguous unsupported trunk blocks exist below baseUnsupportedTy
        var rootTy = baseUnsupportedTy
        while (rootTy + 1 < h - 1) {
            val belowIdx = (rootTy + 1) * w + trunkTx
            val belowId = BlockId.fromInt(world.blocks[belowIdx])
            val belowFlags = world.floraMeta[belowIdx]
            if (belowId == BlockId.WOOD &&
                (belowFlags and PLAYER_PLACED_BIT) == 0 &&
                (belowFlags and TREE_ATTACHMENT_BIT) == 0 &&
                !isFullSupportingBlockForTree(world, trunkTx, rootTy + 2)
            ) {
                rootTy++
            } else {
                break
            }
        }

        // BFS collect all connected WOOD & LEAVES tiles belonging to this tree at or above rootTy
        val visited = LinkedHashSet<Int>()
        val queue = ArrayDeque<Int>()
        val startIdx = rootTy * w + trunkTx
        visited.add(startIdx)
        queue.addLast(startIdx)

        val collectedTiles = ArrayList<FallingTreeTile>(48)

        while (queue.isNotEmpty()) {
            val currIdx = queue.removeFirst()
            val cx = currIdx % w
            val cy = currIdx / w
            val bId = BlockId.fromInt(world.blocks[currIdx])
            val fMeta = world.floraMeta[currIdx]
            val rowBase = currIdx * PIXELS_PER_BLOCK_SIDE
            val masks = IntArray(PIXELS_PER_BLOCK_SIDE) { py -> world.pixelRows[rowBase + py] }
            val intact = (PIXELS_PER_FULL_BLOCK - world.destroyedPixelCounts[currIdx]).coerceAtLeast(0)

            collectedTiles.add(
                FallingTreeTile(
                    relTx = cx - trunkTx,
                    relTy = cy - rootTy,
                    blockId = bId,
                    species = fMeta and 0x03,
                    intactPixels = intact,
                    pixelRowMasks = masks
                )
            )

            // Clear from world grid immediately so sunlight & shadows react right away
            world.blocks[currIdx] = BlockId.AIR.id
            world.destroyedPixelCounts[currIdx] = 0
            world.floraMeta[currIdx] = 0
            resetTilePixels(world, currIdx)
            world.markChunkDirtyAtTile(cx, cy)

            for (nyOffset in -1..1) {
                val ny = cy + nyOffset
                if (ny !in 2 until (h - 2)) continue
                // Allow low-hanging limb canopies up to 1 tile below rootTy (without touching ground root flares below a mid-trunk cut)
                if (ny > rootTy) continue
                for (nxOffset in -1..1) {
                    if (nxOffset == 0 && nyOffset == 0) continue
                    val nx = cx + nxOffset
                    if (nx !in 2 until (w - 2) || abs(nx - trunkTx) > 10) continue
                    val nIdx = ny * w + nx
                    if (nIdx in visited) continue
                    val nb = BlockId.fromInt(world.blocks[nIdx])
                    val nFlags = world.floraMeta[nIdx]
                    if ((nFlags and PLAYER_PLACED_BIT) != 0) continue
                    if (nb == BlockId.WOOD || nb == BlockId.LEAVES) {
                        visited.add(nIdx)
                        queue.addLast(nIdx)
                    }
                }
            }
        }

        if (collectedTiles.isEmpty()) return

        if (outFallingTrees != null) {
            outFallingTrees.add(
                FallingTreeEntity(
                    id = "ftree_${System.nanoTime()}_$trunkTx",
                    species = treeSpecies,
                    pivotWorldX = (trunkTx + 0.5f) * TILE_SIZE,
                    pivotWorldY = (rootTy + 1f) * TILE_SIZE,
                    fallDir = if (fallDir >= 0f) 1f else -1f,
                    angleRad = 0f,
                    angularVelocity = 0.25f * (if (fallDir >= 0f) 1f else -1f),
                    vy = 0f,
                    elapsedMs = 0L,
                    tiles = collectedTiles
                )
            )
        } else if (outDrops != null) {
            spawnDropsForFelledTreeTiles(
                species = treeSpecies,
                pivotWorldX = (trunkTx + 0.5f) * TILE_SIZE,
                pivotWorldY = (rootTy + 1f) * TILE_SIZE,
                fallDir = if (fallDir >= 0f) 1f else -1f,
                angleRad = 1.25f * (if (fallDir >= 0f) 1f else -1f),
                tiles = collectedTiles,
                outDrops = outDrops
            )
        }
    }

    fun spawnDropsForFelledTreeTiles(
        species: Int,
        pivotWorldX: Float,
        pivotWorldY: Float,
        fallDir: Float,
        angleRad: Float,
        tiles: List<FallingTreeTile>,
        outDrops: MutableList<DroppedPixelEntity>
    ) {
        val cosA = cos(angleRad)
        val sinA = sin(angleRad)
        val woodDropId = getWoodPixelItemForSpecies(species)
        var totalWoodTiles = 0

        for (tile in tiles) {
            if (tile.intactPixels <= 0) continue
            val localX = tile.relTx * TILE_SIZE.toFloat()
            val localY = (tile.relTy - 0.5f) * TILE_SIZE.toFloat()
            val wx = pivotWorldX + localX * cosA - localY * sinA
            val wy = pivotWorldY + localX * sinA + localY * cosA

            val isWood = tile.blockId == BlockId.WOOD
            if (isWood) totalWoodTiles++
            val dropId = if (isWood) getWoodPixelItemForSpecies(tile.species) else "foliage_pixels"
            val (pCol, _, aCol) = resolveTreePaletteColors(tile.blockId, tile.species)
            outDrops.add(
                DroppedPixelEntity(
                    id = "fdrop_${System.nanoTime()}_${tile.relTx}_${tile.relTy}",
                    pixelItemId = dropId,
                    pixelCount = tile.intactPixels,
                    x = wx,
                    y = wy,
                    vx = fallDir * (0.6f + Random.nextFloat() * 1.6f),
                    vy = -1.6f - Random.nextFloat() * 1.4f,
                    colorHex = pCol,
                    accentColorHex = aCol
                )
            )
        }

        val seedId = when (species) {
            1 -> "birch_seed"
            2 -> "ironwood_seed"
            else -> "oak_seed"
        }
        val seedCount = if (totalWoodTiles >= 8) 2 else 1
        outDrops.add(
            DroppedPixelEntity(
                id = "fseed_${System.nanoTime()}",
                pixelItemId = seedId,
                pixelCount = seedCount,
                x = pivotWorldX + fallDir * TILE_SIZE * 2f,
                y = pivotWorldY - 8f,
                vx = fallDir * 1.1f,
                vy = -2.4f,
                colorHex = 0xFF22C55E,
                accentColorHex = 0xFFFACC15
            )
        )
    }

    private fun resolveTreePaletteColors(blockId: BlockId, species: Int): Triple<Long, Long, Long> {
        if (blockId == BlockId.WOOD) {
            return when (species) {
                1 -> Triple(0xFFD6C7B2L, 0xFF9E8C76L, 0xFFF5EFE6L)
                2 -> Triple(0xFF3B2314L, 0xFF1E130BL, 0xFF64748BL)
                else -> Triple(0xFF78350FL, 0xFF451A03L, 0xFF92400EL)
            }
        }
        return when (species) {
            1 -> Triple(0xFF22C55EL, 0xFF15803DL, 0xFF86EFACL)
            2 -> Triple(0xFF0D9488L, 0xFF115E59L, 0xFF5EEAD4L)
            else -> Triple(0xFF16A34AL, 0xFF14532DL, 0xFF4ADE80L)
        }
    }

    fun getWoodPixelItemForSpecies(species: Int): String = when (species) {
        1 -> "birch_wood_pixels"
        2 -> "ironwood_pixels"
        else -> "wood_pixels"
    }

    private fun resolvePixelStackDropId(blockId: BlockId, species: Int, meta: BlockMetadata): String {
        if (blockId == BlockId.WOOD || blockId == BlockId.WOOD_PLANK) {
            return getWoodPixelItemForSpecies(species)
        }
        return meta.dropPixelItemId
    }

    fun resolveTileDropItemId(blockId: BlockId, floraMeta: Int): String {
        val species = floraMeta and 0x03
        val prefix = when (species) {
            1 -> "birch"
            2 -> "ironwood"
            else -> "oak"
        }
        return when (blockId) {
            BlockId.WORKBENCH -> "${prefix}_workbench"
            BlockId.WOOD_PLATFORM -> "${prefix}_platform"
            BlockId.DOOR -> "${prefix}_door"
            BlockId.TABLE -> "${prefix}_table"
            BlockId.CHAIR -> "${prefix}_chair"
            BlockId.BENCH -> "${prefix}_bench"
            BlockId.BED -> "${prefix}_bed"
            BlockId.BOOKSHELF -> "${prefix}_bookshelf"
            BlockId.CHEST -> "${prefix}_chest"
            BlockId.CRATE -> "${prefix}_crate"
            BlockId.BARREL -> "${prefix}_barrel"
            else -> GameRegistry.BLOCK_REGISTRY[blockId]?.dropPixelItemId ?: ""
        }
    }

    fun resetTilePixels(world: WorldBuffers, tileIdx: Int) {
        val base = tileIdx * PIXELS_PER_BLOCK_SIDE
        for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
            world.pixelRows[base + py] = 0
            world.sandOverlayRows[base + py] = 0
        }
    }

    fun sculptSubPixelWithChisel(
        world: WorldBuffers,
        tx: Int,
        ty: Int,
        px: Int,
        py: Int,
        carve: Boolean,
        outFallingTrees: MutableList<FallingTreeEntity>? = null
    ): Boolean {
        if (tx !in 0 until world.width || ty !in 0 until world.height) return false
        if (px !in 0 until PIXELS_PER_BLOCK_SIDE || py !in 0 until PIXELS_PER_BLOCK_SIDE) return false
        val idx = ty * world.width + tx
        val blockId = BlockId.fromInt(world.blocks[idx])
        if (blockId == BlockId.AIR ||
            blockId == BlockId.BEDROCK ||
            blockId == BlockId.TORCH ||
            blockId == BlockId.PORTAL_MONOLITH ||
            blockId == BlockId.PORTAL_RIFT
        ) return false
        val meta = GameRegistry.BLOCK_REGISTRY[blockId] ?: return false
        if (meta.isFurniture || meta.isStation) return false

        val rowIdx = idx * PIXELS_PER_BLOCK_SIDE + py
        val bit = 1 shl px
        val isDestroyed = (world.pixelRows[rowIdx] and bit) != 0

        val changed = if (carve) {
            if (isDestroyed || world.destroyedPixelCounts[idx] >= PIXELS_PER_FULL_BLOCK - 1) {
                false
            } else {
                world.pixelRows[rowIdx] = world.pixelRows[rowIdx] or bit
                world.destroyedPixelCounts[idx] += 1
                true
            }
        } else {
            if (!isDestroyed) {
                false
            } else {
                world.pixelRows[rowIdx] = world.pixelRows[rowIdx] and bit.inv()
                world.sandOverlayRows[rowIdx] = world.sandOverlayRows[rowIdx] and bit.inv()
                world.destroyedPixelCounts[idx] = (world.destroyedPixelCounts[idx] - 1).coerceAtLeast(0)
                true
            }
        }
        if (changed) {
            if (carve && py <= 1 && (blockId == BlockId.DIRT || blockId == BlockId.GRASS) && hasGrassOverlay(world, idx)) {
                val topRowCarved = Integer.bitCount(world.pixelRows[idx * PIXELS_PER_BLOCK_SIDE] and 0xFF)
                if (topRowCarved >= 3) {
                    if (world.blocks[idx] == BlockId.GRASS.id) {
                        world.blocks[idx] = BlockId.DIRT.id
                    }
                    world.floraMeta[idx] = world.floraMeta[idx] and (GRASS_OVERLAY_BIT or GRASS_FLORA_MASK).inv()
                    if (ty > 0) world.markChunkDirtyAtTile(tx, ty - 1)
                }
            }
            world.markChunkDirtyAtTile(tx, ty)
            if (carve) {
                detachUnsupportedTreesAround(world, tx, ty, fallDir = 1f, outFallingTrees = outFallingTrees)
            }
            updateDynamicRoomsAround(world, tx, ty)
        }
        return changed
    }

    private fun countTileFluidSubPixels(world: WorldBuffers, idx: Int): Int {
        val rowBase = idx * PIXELS_PER_BLOCK_SIDE
        var total = 0
        for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
            total += Integer.bitCount(world.fluidRows[rowBase + py] and 0xFF)
        }
        return total
    }

    /**
     * Section 5.4: True Cellular Fluid Sub-Pixel Simulation (`fluidRows` where `fluids[idx] = activeFluidSubPixels / 64.0`)
     * Water conserves 100% of its volume (zero soil drainage) and flows continuously downward, diagonally,
     * and horizontally across connected basins until every fluid surface settles completely flat.
     */
    private fun wakeConnectedHorizontalFluidSpan(world: WorldBuffers, tx: Int, ty: Int, maxSpanTiles: Int = 8) {
        val w = world.width
        val h = world.height
        for (dy in -1..1) {
            val ny = ty + dy
            if (ny !in 1 until (h - 1)) continue
            val rowOff = ny * w
            for (dir in intArrayOf(-1, 1)) {
                for (step in 1..maxSpanTiles) {
                    val nx = tx + dir * step
                    if (nx !in 1 until (w - 1)) break
                    val nIdx = rowOff + nx
                    if (world.fluidTypes[nIdx] != FluidType.NONE.id && world.fluids[nIdx] > 0.005f) {
                        world.wakePhysicsTile(nx, ny)
                        if (ny > 1) world.wakePhysicsTile(nx, ny - 1)
                    } else if (isTileSolidForCollision(world, nx, ny) && world.destroyedPixelCounts[nIdx] == 0) {
                        break
                    }
                }
            }
        }
    }

    fun stepFluidSimulation(
        world: WorldBuffers,
        centerTx: Int = world.width / 2,
        centerTy: Int = 57,
        fluidTickCount: Int = 0,
        activeWeather: WeatherId = WeatherId.CLEAR,
        outFallingTrees: MutableList<FallingTreeEntity>? = null,
        outDrops: MutableList<DroppedPixelEntity>? = null
    ) {
        if (world.activePhysicsTotalCount <= 0) return
        val w = world.width
        val h = world.height
        val minX = (centerTx - 54).coerceAtLeast(2)
        val maxX = (centerTx + 54).coerceAtMost(w - 3)
        val minY = (centerTy - 42).coerceAtLeast(4)
        val maxY = (centerTy + 42).coerceAtMost(h - 4)
        val leftToRight = (fluidTickCount and 1) == 0

        for (ty in maxY downTo minY) {
            if (world.activePhysicsRowCounts[ty] <= 0) continue
            val rowOff = ty * w
            for (stepTx in minX..maxX) {
                val tx = if (leftToRight) stepTx else (maxX - (stepTx - minX))
                val idx = rowOff + tx
                if (!world.activePhysicsTiles[idx]) continue
                val fType = FluidType.fromInt(world.fluidTypes[idx])
                val hasFluid = fType != FluidType.NONE && world.fluids[idx] > 0.005f
                if (!hasFluid) {
                    continue
                }
                val isPendingMagma = fType == FluidType.MAGMA && (fluidTickCount % 3 != 0)
                val isActiveAcid = fType == FluidType.ACID
                val moved = stepFluidTileAt(
                    world = world,
                    tx = tx,
                    ty = ty,
                    minX = minX,
                    maxX = maxX,
                    minY = minY,
                    maxY = maxY,
                    fluidTickCount = fluidTickCount,
                    magmaEveryTick = false,
                    markDirty = true,
                    outFallingTrees = outFallingTrees,
                    outDrops = outDrops,
                    onMovedTarget = { nTx, nTy ->
                        world.wakePhysicsNeighborhood(nTx, nTy, 2)
                        if (nTx != tx || nTy != ty) {
                            wakeConnectedHorizontalFluidSpan(world, nTx, nTy, 7)
                        }
                    }
                )
                if (moved) {
                    world.wakePhysicsNeighborhood(tx, ty, 2)
                    wakeConnectedHorizontalFluidSpan(world, tx, ty, 7)
                }
                if (moved || isPendingMagma || isActiveAcid) {
                    world.fluidMovedThisTick[idx] = true
                }
            }
        }
    }

    private fun isFluidSubPixelSupportedBelow(
        world: WorldBuffers,
        subX: Int,
        subY: Int
    ): Boolean {
        val belowSubY = subY + 1
        val bTx = subX shr 3
        val bTy = belowSubY shr 3
        if (bTx !in 1 until (world.width - 1) || bTy !in 1 until (world.height - 1)) return true
        val bPx = subX and 7
        val bPy = belowSubY and 7
        if (isSubPixelSolid(world, bTx, bTy, bPx, bPy)) return true
        val bIdx = bTy * world.width + bTx
        return (world.fluidRows[bIdx * PIXELS_PER_BLOCK_SIDE + bPy] and (1 shl bPx)) != 0
    }

    private inline fun stepFluidTileAt(
        world: WorldBuffers,
        tx: Int,
        ty: Int,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int,
        fluidTickCount: Int,
        magmaEveryTick: Boolean,
        markDirty: Boolean,
        outFallingTrees: MutableList<FallingTreeEntity>? = null,
        outDrops: MutableList<DroppedPixelEntity>? = null,
        crossinline onMovedTarget: (Int, Int) -> Unit = { _, _ -> }
    ): Boolean {
        val w = world.width
        val h = world.height
        val idx = ty * w + tx
        val rowBase = idx * PIXELS_PER_BLOCK_SIDE

        var activeSubPixels = countTileFluidSubPixels(world, idx)
        if (activeSubPixels == 0 && world.fluids[idx] > 0.015f) {
            val fTypeInit = FluidType.fromInt(world.fluidTypes[idx])
            world.setTileFluidVolume(idx, fTypeInit, world.fluids[idx])
            activeSubPixels = countTileFluidSubPixels(world, idx)
        }
        if (activeSubPixels == 0) {
            world.fluids[idx] = 0f
            world.fluidTypes[idx] = FluidType.NONE.id
            return false
        }

        val fType = FluidType.fromInt(world.fluidTypes[idx])
        if (fType == FluidType.NONE) {
            for (py in 0 until PIXELS_PER_BLOCK_SIDE) world.fluidRows[rowBase + py] = 0
            world.fluids[idx] = 0f
            return false
        }

        // Section 5.4: Magma high viscosity (flows every 3rd tick in runtime; every tick during worldgen settle)
        if (!magmaEveryTick && fType == FluidType.MAGMA && (fluidTickCount % 3 != 0)) {
            return false
        }

        if (markDirty) {
            val belowIdx = (ty + 1) * w + tx
            val belowBlock = BlockId.fromInt(world.blocks[belowIdx])

            // Section 5.4: Acid corrodes organic/soft sub-pixels below
            if (fType == FluidType.ACID &&
                (belowBlock == BlockId.LEAVES || belowBlock == BlockId.BERRY_BUSH || hasGrassOverlay(world, belowIdx)) &&
                Random.nextFloat() < 0.12f
            ) {
                val belowBase = belowIdx * PIXELS_PER_BLOCK_SIDE
                for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                    val intactMask = (world.pixelRows[belowBase + py].inv()) and 0xFF
                    if (intactMask != 0) {
                        val bitToCorrode = intactMask and -intactMask
                        world.pixelRows[belowBase + py] = world.pixelRows[belowBase + py] or bitToCorrode
                        world.destroyedPixelCounts[belowIdx] = (world.destroyedPixelCounts[belowIdx] + 1).coerceAtMost(64)
                        world.markChunkDirtyAtTile(tx, ty + 1)
                        detachUnsupportedTreesAround(world, tx, ty + 1, 1f, outDrops, outFallingTrees)
                        break
                    }
                }
                if (world.destroyedPixelCounts[belowIdx] >= 64) {
                    world.blocks[belowIdx] = BlockId.AIR.id
                    world.destroyedPixelCounts[belowIdx] = 0
                    resetTilePixels(world, belowIdx)
                    detachUnsupportedTreesAround(world, tx, ty + 1, 1f, outDrops, outFallingTrees)
                }
            }

            // Section 5.4: Magma melts snow & permafrost ice
            if (fType == FluidType.MAGMA && (belowBlock == BlockId.SNOW || belowBlock == BlockId.PERMAFROST)) {
                world.blocks[belowIdx] = BlockId.AIR.id
                resetTilePixels(world, belowIdx)
                world.destroyedPixelCounts[belowIdx] = 0
                world.setTileFluidVolume(belowIdx, FluidType.WATER, 0.5f)
                world.markChunkDirtyAtTile(tx, ty + 1)
                detachUnsupportedTreesAround(world, tx, ty + 1, 1f, outDrops, outFallingTrees)
            }
        }

        val scanDir = if (((tx + ty + fluidTickCount) and 1) == 0) 1 else -1
        val maxFallSteps = if (fType == FluidType.MAGMA) 2 else 4
        var tileModified = false

        for (py in (PIXELS_PER_BLOCK_SIDE - 1) downTo 0) {
            val rowMask = world.fluidRows[rowBase + py] and 0xFF
            if (rowMask == 0) continue

            for (step in 0 until PIXELS_PER_BLOCK_SIDE) {
                val px = if (scanDir == 1) step else (7 - step)
                val bit = 1 shl px
                if ((world.fluidRows[rowBase + py] and bit) == 0) continue

                val globalSubX = (tx shl 3) + px
                val globalSubY = (ty shl 3) + py

                // 1. Continuous gravity fall & diagonal cascade (up to maxFallSteps sub-pixels per step so waterfalls pour naturally)
                var curSubX = globalSubX
                var curSubY = globalSubY
                var fellSteps = 0
                while (fellSteps < maxFallSteps) {
                    val cTx = curSubX shr 3
                    val cTy = curSubY shr 3
                    val cPx = curSubX and 7
                    val cPy = curSubY and 7
                    val cIdx = cTy * w + cTx
                    val cRowIdx = cIdx * PIXELS_PER_BLOCK_SIDE + cPy
                    val cBit = 1 shl cPx
                    val stepDir = if (((cTx + cTy + cPy + fluidTickCount) and 1) == 0) scanDir else -scanDir

                    if (tryMoveFluidSubPixel(world, cIdx, cRowIdx, cBit, fType, curSubX, curSubY + 1, markDirty)) {
                        curSubY += 1
                        fellSteps++
                    } else if (tryMoveFluidSubPixel(world, cIdx, cRowIdx, cBit, fType, curSubX + stepDir, curSubY + 1, markDirty)) {
                        curSubX += stepDir
                        curSubY += 1
                        fellSteps++
                    } else if (tryMoveFluidSubPixel(world, cIdx, cRowIdx, cBit, fType, curSubX - stepDir, curSubY + 1, markDirty)) {
                        curSubX -= stepDir
                        curSubY += 1
                        fellSteps++
                    } else {
                        break
                    }
                }
                if (fellSteps > 0) {
                    tileModified = true
                    if ((curSubX shr 3) != tx || (curSubY shr 3) != ty) {
                        activeSubPixels--
                    }
                    onMovedTarget(curSubX shr 3, curSubY shr 3)
                    continue
                }

                // 2. Hydrostatic horizontal surface scan across supported surface / fluid pool
                //    (Never projects horizontally across open unsupported air; stops and pours down at the very first ledge drop!)
                var movedHorizontally = false
                val maxRun = if (fType == FluidType.MAGMA) 16 else 48
                for (dirPass in 0..1) {
                    val dir = if (dirPass == 0) scanDir else -scanDir
                    for (runDist in 1..maxRun) {
                        val targetSubX = globalSubX + dir * runDist
                        val nTx = targetSubX shr 3
                        if (nTx !in minX..maxX) break
                        val nPx = targetSubX and 7
                        if (isSubPixelSolid(world, nTx, ty, nPx, py)) break

                        val nIdx = ty * w + nTx
                        val nFluidType = FluidType.fromInt(world.fluidTypes[nIdx])
                        if (nFluidType != FluidType.NONE && nFluidType != fType) {
                            if (runDist == 1 && tryMoveFluidSubPixel(world, idx, rowBase + py, bit, fType, targetSubX, globalSubY, markDirty)) {
                                tileModified = true
                                activeSubPixels--
                                movedHorizontally = true
                                onMovedTarget(nTx, ty)
                            }
                            break
                        }

                        val nRowIdx = nIdx * PIXELS_PER_BLOCK_SIDE + py
                        val nBit = 1 shl nPx
                        val targetOccupied = (world.fluidRows[nRowIdx] and nBit) != 0
                        if (targetOccupied) {
                            // If this occupied fluid cell has no support underneath it, stop scanning through mid-air fluid
                            if (!isFluidSubPixelSupportedBelow(world, targetSubX, globalSubY)) {
                                break
                            }
                            continue
                        }

                        val belowSubY = globalSubY + 1
                        val bTx = nTx
                        val bTy = belowSubY shr 3
                        val bPy = belowSubY and 7
                        val hasLowerDrop = bTy in 1 until (h - 2) &&
                            !isSubPixelSolid(world, bTx, bTy, nPx, bPy) &&
                            (world.fluidRows[(bTy * w + bTx) * PIXELS_PER_BLOCK_SIDE + bPy] and nBit) == 0

                        if (hasLowerDrop) {
                            // Reached a ledge / drain drop! Pour directly into the drop cell (targetSubX, belowSubY)
                            // and NEVER continue scanning horizontally across open air beyond this ledge.
                            val movedIntoDrop = tryMoveFluidSubPixel(world, idx, rowBase + py, bit, fType, targetSubX, belowSubY, markDirty) ||
                                tryMoveFluidSubPixel(world, idx, rowBase + py, bit, fType, targetSubX, globalSubY, markDirty)
                            if (movedIntoDrop) {
                                tileModified = true
                                activeSubPixels--
                                movedHorizontally = true
                                onMovedTarget(nTx, bTy)
                            }
                            break
                        }

                        // Target is empty and supported below (by solid floor or fluid below): level crest into the nearest basin low spot
                        val targetSubCount = if (nIdx == idx) activeSubPixels else countTileFluidSubPixels(world, nIdx)
                        val shouldLevelCrest = (nIdx != idx && activeSubPixels - targetSubCount >= 1) ||
                            (py < 7 && (world.fluidRows[rowBase + py + 1] and bit) != 0)

                        if (shouldLevelCrest) {
                            if (tryMoveFluidSubPixel(world, idx, rowBase + py, bit, fType, targetSubX, globalSubY, markDirty)) {
                                tileModified = true
                                if (nIdx != idx) activeSubPixels--
                                movedHorizontally = true
                                onMovedTarget(nTx, ty)
                            }
                        }
                        // Always stop at the first empty cell in this direction so fluid advances contiguously instead of teleporting across air
                        break
                    }
                    if (movedHorizontally) break
                }
            }
        }

        if (tileModified) {
            world.syncTileFluidRatio(idx)
            if (markDirty && fType == FluidType.MAGMA) {
                world.subPixelLightingDirty = true
            }
        }
        return tileModified
    }

    private fun tryMoveFluidSubPixel(
        world: WorldBuffers,
        srcTileIdx: Int,
        srcRowIdx: Int,
        srcBit: Int,
        fType: FluidType,
        targetSubX: Int,
        targetSubY: Int,
        markDirty: Boolean = true
    ): Boolean {
        val nTx = targetSubX shr 3
        val nTy = targetSubY shr 3
        if (nTx !in 1 until (world.width - 1) || nTy !in 1 until (world.height - 2)) return false
        val nPx = targetSubX and 7
        val nPy = targetSubY and 7
        if (isSubPixelSolid(world, nTx, nTy, nPx, nPy)) return false

        val nIdx = nTy * world.width + nTx
        val nRowIdx = nIdx * PIXELS_PER_BLOCK_SIDE + nPy
        val nBit = 1 shl nPx
        val nFluidType = FluidType.fromInt(world.fluidTypes[nIdx])

        // Water extinguishes Magma into OBSIDIAN (Section 5.4)
        if (nFluidType != FluidType.NONE && nFluidType != fType) {
            if ((fType == FluidType.WATER && nFluidType == FluidType.MAGMA) ||
                (fType == FluidType.MAGMA && nFluidType == FluidType.WATER)
            ) {
                world.blocks[nIdx] = BlockId.OBSIDIAN.id
                resetTilePixels(world, nIdx)
                world.destroyedPixelCounts[nIdx] = 0
                world.setTileFluidVolume(nIdx, FluidType.NONE, 0f)
                world.fluidRows[srcRowIdx] = world.fluidRows[srcRowIdx] and srcBit.inv()
                world.syncTileFluidRatio(srcTileIdx)
                if (markDirty) world.markChunkDirtyAtTile(nTx, nTy)
                return true
            }
            return false
        }

        if ((world.fluidRows[nRowIdx] and nBit) != 0) return false

        world.fluidRows[srcRowIdx] = world.fluidRows[srcRowIdx] and srcBit.inv()
        world.fluidRows[nRowIdx] = world.fluidRows[nRowIdx] or nBit
        world.fluidTypes[nIdx] = fType.id
        if (nIdx != srcTileIdx) {
            world.syncTileFluidRatio(nIdx)
        }
        return true
    }

    /**
     * Section 5.3: Granular Sand & Dual-Layer Sand Overlay Physics (`sandOverlayRows`)
     * Each 2x2 sub-pixel grain checks directly below `(px, py + 1)`.
     * If blocked, checks diagonal down-left `(px - 1, py + 1)` and down-right `(px + 1, py + 1)`.
     * When falling sand enters a non-SAND block that has carved-out missing sub-pixels (`pixelRows` bit == 1),
     * the sand grain occupies `sandOverlayRows[(idx << 3) + py]` bit `px` without overwriting the host block's `BlockId`.
     */
    fun stepSandPhysics(
        world: WorldBuffers,
        centerTx: Int = world.width / 2,
        centerTy: Int = 57,
        outFallingTrees: MutableList<FallingTreeEntity>? = null,
        outDrops: MutableList<DroppedPixelEntity>? = null
    ) {
        if (world.activePhysicsTotalCount <= 0) return
        val w = world.width
        val h = world.height
        val minX = (centerTx - 48).coerceAtLeast(2)
        val maxX = (centerTx + 48).coerceAtMost(w - 3)
        val minY = (centerTy - 38).coerceAtLeast(4)
        val maxY = (centerTy + 38).coerceAtMost(h - 5)

        for (ty in maxY downTo minY) {
            if (world.activePhysicsRowCounts[ty] <= 0) continue
            val rowOff = ty * w
            for (tx in minX..maxX) {
                val idx = rowOff + tx
                if (!world.activePhysicsTiles[idx]) continue
                val fluidKeptAwake = world.fluidMovedThisTick[idx]
                world.fluidMovedThisTick[idx] = false
                val sandMoved = stepSandTileAt(
                    world = world,
                    tx = tx,
                    ty = ty,
                    markDirty = true,
                    outFallingTrees = outFallingTrees,
                    outDrops = outDrops,
                    onMovedTarget = { nTx, nTy -> world.wakePhysicsNeighborhood(nTx, nTy, 2) }
                )
                if (sandMoved) {
                    world.wakePhysicsNeighborhood(tx, ty, 2)
                } else if (!fluidKeptAwake) {
                    world.sleepPhysicsTile(tx, ty)
                }
            }
        }
    }

    private inline fun stepSandTileAt(
        world: WorldBuffers,
        tx: Int,
        ty: Int,
        markDirty: Boolean,
        outFallingTrees: MutableList<FallingTreeEntity>? = null,
        outDrops: MutableList<DroppedPixelEntity>? = null,
        crossinline onMovedTarget: (Int, Int) -> Unit = { _, _ -> }
    ): Boolean {
        val w = world.width
        val idx = ty * w + tx
        val blockId = BlockId.fromInt(world.blocks[idx])
        val rowBase = idx * PIXELS_PER_BLOCK_SIDE

        val isSandBlock = blockId == BlockId.SAND
        var hasOverlaySand = false
        if (!isSandBlock) {
            for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                if ((world.sandOverlayRows[rowBase + py] and 0xFF) != 0) {
                    hasOverlaySand = true
                    break
                }
            }
        }
        if (!isSandBlock && !hasOverlaySand) return false

        // Fast whole-tile vertical drop when a full undamaged SAND tile has pure dry AIR directly below
        val belowIdx = (ty + 1) * w + tx
        if (isSandBlock &&
            world.destroyedPixelCounts[idx] == 0 &&
            world.blocks[belowIdx] == BlockId.AIR.id &&
            world.fluidTypes[belowIdx] == FluidType.NONE.id
        ) {
            world.blocks[belowIdx] = BlockId.SAND.id
            world.destroyedPixelCounts[belowIdx] = 0
            resetTilePixels(world, belowIdx)
            world.blocks[idx] = BlockId.AIR.id
            world.destroyedPixelCounts[idx] = 0
            resetTilePixels(world, idx)
            if (markDirty) {
                world.markChunkDirtyAtTile(tx, ty)
                world.markChunkDirtyAtTile(tx, ty + 1)
                detachUnsupportedTreesAround(world, tx, ty, 1f, outDrops, outFallingTrees)
            }
            onMovedTarget(tx, ty + 1)
            return true
        }

        // Per-grain 2x2 sub-pixel bottom-to-top step (Section 5.3)
        var sourceChanged = false
        for (py in (PIXELS_PER_BLOCK_SIDE - 1) downTo 0) {
            val rowIdx = rowBase + py
            val dir = if (((tx + ty + py) and 1) == 0) 1 else -1

            for (step in 0 until PIXELS_PER_BLOCK_SIDE) {
                val px = if (dir == 1) step else (7 - step)
                val bit = 1 shl px

                val hasGrain = if (isSandBlock) {
                    (world.pixelRows[rowIdx] and bit) == 0
                } else {
                    (world.sandOverlayRows[rowIdx] and bit) != 0
                }
                if (!hasGrain) continue

                val globalSubX = (tx shl 3) + px
                val globalSubY = (ty shl 3) + py

                var targetSubX = globalSubX
                val targetSubY = globalSubY + 1
                var moved = tryPlaceSandGrainAt(world, targetSubX, targetSubY, idx, rowIdx, bit, markDirty)
                if (!moved) {
                    targetSubX = globalSubX - dir
                    moved = tryPlaceSandGrainAt(world, targetSubX, targetSubY, idx, rowIdx, bit, markDirty)
                }
                if (!moved) {
                    targetSubX = globalSubX + dir
                    moved = tryPlaceSandGrainAt(world, targetSubX, targetSubY, idx, rowIdx, bit, markDirty)
                }

                if (moved) {
                    sourceChanged = true
                    if (isSandBlock) {
                        world.pixelRows[rowIdx] = world.pixelRows[rowIdx] or bit
                        world.destroyedPixelCounts[idx] += 1
                    } else {
                        world.sandOverlayRows[rowIdx] = world.sandOverlayRows[rowIdx] and bit.inv()
                    }
                    onMovedTarget(targetSubX shr 3, targetSubY shr 3)
                }
            }
        }

        if (sourceChanged) {
            if (isSandBlock && world.destroyedPixelCounts[idx] >= PIXELS_PER_FULL_BLOCK) {
                world.blocks[idx] = BlockId.AIR.id
                world.destroyedPixelCounts[idx] = 0
                resetTilePixels(world, idx)
            }
            if (markDirty) {
                world.markChunkDirtyAtTile(tx, ty)
                if (isSandBlock) {
                    detachUnsupportedTreesAround(world, tx, ty, 1f, outDrops, outFallingTrees)
                }
            }
        }
        return sourceChanged
    }

    private fun tryPlaceSandGrainAt(
        world: WorldBuffers,
        targetSubX: Int,
        targetSubY: Int,
        srcTileIdx: Int = -1,
        srcRowIdx: Int = -1,
        srcBit: Int = 0,
        markDirty: Boolean = true
    ): Boolean {
        val nTx = targetSubX shr 3
        val nTy = targetSubY shr 3
        if (nTx !in 1 until (world.width - 1) || nTy !in 1 until (world.height - 2)) return false
        val nPx = targetSubX and 7
        val nPy = targetSubY and 7
        val nIdx = nTy * world.width + nTx
        val nBlock = BlockId.fromInt(world.blocks[nIdx])
        val nRowBase = nIdx * PIXELS_PER_BLOCK_SIDE
        val nRowIdx = nRowBase + nPy
        val nBit = 1 shl nPx

        val placed = when {
            nBlock == BlockId.AIR -> {
                // Promote AIR tile to a partial BlockId.SAND containing this single 2x2 sand grain
                world.blocks[nIdx] = BlockId.SAND.id
                for (ry in 0 until PIXELS_PER_BLOCK_SIDE) {
                    world.pixelRows[nRowBase + ry] = 0xFF
                    world.sandOverlayRows[nRowBase + ry] = 0
                }
                world.pixelRows[nRowIdx] = 0xFF and nBit.inv()
                world.destroyedPixelCounts[nIdx] = PIXELS_PER_FULL_BLOCK - 1
                if (markDirty) world.markChunkDirtyAtTile(nTx, nTy)
                true
            }
            nBlock == BlockId.SAND -> {
                // Occupy empty sub-pixel slot in existing SAND block
                if ((world.pixelRows[nRowIdx] and nBit) != 0) {
                    world.pixelRows[nRowIdx] = world.pixelRows[nRowIdx] and nBit.inv()
                    world.destroyedPixelCounts[nIdx] = (world.destroyedPixelCounts[nIdx] - 1).coerceAtLeast(0)
                    if (markDirty) world.markChunkDirtyAtTile(nTx, nTy)
                    true
                } else {
                    false
                }
            }
            nBlock != BlockId.BEDROCK && nBlock != BlockId.DOOR &&
                GameRegistry.BLOCK_REGISTRY[nBlock]?.isFurniture != true &&
                GameRegistry.BLOCK_REGISTRY[nBlock]?.isStation != true -> {
                // Section 5.3 Dual-Layer Sand Overlay: occupy missing carved sub-pixel in non-SAND host block
                val isCarvedGap = (world.pixelRows[nRowIdx] and nBit) != 0
                val isOverlayFree = (world.sandOverlayRows[nRowIdx] and nBit) == 0
                if (isCarvedGap && isOverlayFree) {
                    world.sandOverlayRows[nRowIdx] = world.sandOverlayRows[nRowIdx] or nBit
                    if (markDirty) world.markChunkDirtyAtTile(nTx, nTy)
                    true
                } else {
                    false
                }
            }
            else -> false
        }

        // If sand fell onto a sub-pixel occupied by fluid, swap/displace that fluid sub-pixel upward!
        if (placed && (world.fluidRows[nRowIdx] and nBit) != 0) {
            val nFluidType = FluidType.fromInt(world.fluidTypes[nIdx])
            world.fluidRows[nRowIdx] = world.fluidRows[nRowIdx] and nBit.inv()
            if (nFluidType != FluidType.NONE && srcTileIdx >= 0 && srcRowIdx >= 0 && srcBit != 0 &&
                (world.fluidTypes[srcTileIdx] == FluidType.NONE.id || world.fluidTypes[srcTileIdx] == nFluidType.id) &&
                (world.fluidRows[srcRowIdx] and srcBit) == 0
            ) {
                world.fluidRows[srcRowIdx] = world.fluidRows[srcRowIdx] or srcBit
                world.fluidTypes[srcTileIdx] = nFluidType.id
                world.syncTileFluidRatio(srcTileIdx)
            } else if (nFluidType != FluidType.NONE && nTy > 1) {
                world.addFluidSubPixels((nTy - 1) * world.width + nTx, nFluidType, 1)
            }
            world.syncTileFluidRatio(nIdx)
        }

        return placed
    }

    /**
     * Section 8.3: Grounded Contact Shadow Ray
     * Projects downward in 2px sub-pixel steps up to 3.5 tiles (56 px);
     * returns shadowFactor = max(0, 1 - distAboveGround / 56) and groundY.
     */
    fun castContactShadowRay(world: WorldBuffers, centerX: Float, bottomY: Float): Pair<Float, Float> {
        val tx = (centerX / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
        var stepPx = 0
        while (stepPx <= 56) {
            val checkY = bottomY + stepPx
            val ty = (checkY / TILE_SIZE).toInt()
            if (ty >= world.height) break
            if (ty >= 0) {
                val px = ((centerX % TILE_SIZE) / SUB_PIXEL_SIZE_PX).toInt().coerceIn(0, 7)
                val py = ((checkY % TILE_SIZE) / SUB_PIXEL_SIZE_PX).toInt().coerceIn(0, 7)
                if (isSubPixelSolid(world, tx, ty, px, py) || isTilePlatform(world, tx, ty)) {
                    val factor = (1f - stepPx / 56f).coerceIn(0f, 1f)
                    return factor to checkY
                }
            }
            stepPx += 2
        }
        return 0f to bottomY
    }

    // Pre-allocated zero-GC scratch arrays for the windowed 2x2 sub-pixel lighting solver
    private const val LIGHT_WIN_HALF_TX = 36
    private const val LIGHT_WIN_HALF_TY = 32
    private const val MAX_WIN_SUB_W = (LIGHT_WIN_HALF_TX * 2 + 1) * PIXELS_PER_BLOCK_SIDE
    private const val MAX_WIN_SUB_H = (LIGHT_WIN_HALF_TY * 2 + 1) * PIXELS_PER_BLOCK_SIDE
    private val subLightScratch = IntArray(MAX_WIN_SUB_W * MAX_WIN_SUB_H)
    private val subMediumScratch = ByteArray(MAX_WIN_SUB_W * MAX_WIN_SUB_H) // 0=Air/CarvedGap, 1=Water, 2=Solid, 3=Leaves
    private val subEmissiveScratch = ByteArray(MAX_WIN_SUB_W * MAX_WIN_SUB_H)
    private val subBfsQueue = IntArray(MAX_WIN_SUB_W * MAX_WIN_SUB_H)

    /**
     * Traces a volumetric light ray in sub-pixel increments from `(startWorldX, startWorldY)`
     * along `angleRad` up to `maxDistPx`. Passes through open air, GLASS, and carved 2x2 sub-pixel gaps
     * (`pixelRows` bit == 1), and stops at intact opaque 2x2 solid sub-pixels.
     */
    fun traceVolumetricRayDistancePx(
        world: WorldBuffers,
        startWorldX: Float,
        startWorldY: Float,
        angleRad: Float,
        maxDistPx: Float
    ): Float {
        val dirX = cos(angleRad)
        val dirY = sin(angleRad)
        var dist = 4f
        val step = 4.0f // 2 sub-pixels (4 world px) for fast 60 FPS ray fan tracing
        while (dist < maxDistPx) {
            val wx = startWorldX + dirX * dist
            val wy = startWorldY + dirY * dist
            val tx = (wx / TILE_SIZE).toInt()
            val ty = (wy / TILE_SIZE).toInt()
            if (tx !in 0 until world.width || ty !in 0 until world.height) return dist
            val bId = BlockId.fromInt(world.blocks[ty * world.width + tx])
            if (bId != BlockId.AIR && bId != BlockId.GLASS && bId != BlockId.TORCH && bId != BlockId.PORTAL_RIFT) {
                val px = ((wx % TILE_SIZE) / SUB_PIXEL_SIZE_PX).toInt().coerceIn(0, 7)
                val py = ((wy % TILE_SIZE) / SUB_PIXEL_SIZE_PX).toInt().coerceIn(0, 7)
                if (isSubPixelSolid(world, tx, ty, px, py)) {
                    return (dist + 1.5f).coerceAtMost(maxDistPx)
                }
            }
            dist += step
        }
        return maxDistPx
    }

    private const val VOLUMETRIC_EMITTER_RAY_COUNT = 16

    /**
     * Pre-computes the 16-vertex occluded world-space polygon for a VolumetricPointEmitter
     * during lighting solver updates so the 60 FPS draw loop never runs ray marches per frame.
     */
    fun buildVolumetricEmitterPolygon(
        world: WorldBuffers,
        worldX: Float,
        worldY: Float,
        radiusPx: Float
    ): FloatArray {
        val pts = FloatArray(VOLUMETRIC_EMITTER_RAY_COUNT * 2)
        val angleStep = (2f * PI.toFloat()) / VOLUMETRIC_EMITTER_RAY_COUNT
        for (rIdx in 0 until VOLUMETRIC_EMITTER_RAY_COUNT) {
            val theta = rIdx * angleStep
            val hitDistWorld = traceVolumetricRayDistancePx(
                world = world,
                startWorldX = worldX,
                startWorldY = worldY,
                angleRad = theta,
                maxDistPx = radiusPx
            )
            pts[rIdx * 2] = worldX + cos(theta) * hitDistWorld
            pts[rIdx * 2 + 1] = worldY + sin(theta) * hitDistWorld
        }
        return pts
    }

    /**
     * Dynamic Sub-Pixel Volumetric Lighting Solver:
     * 1. Sub-Pixel Sky Ray Pass: Traces vertical/angled sunlight columns down each 2x2 sub-pixel column
     *    through AIR, GLASS, and carved 2x2 sub-pixel gaps (`pixelRows` bit == 1). Detects active
     *    VolumetricLightShafts where light squeezes through carved roof/wall pinholes or cave breaches.
     * 2. Multi-Spectrum Emissive Seeding: Seeds sub-pixel luminance and RGB color temperature from
     *    the Player Lantern, Torches, Stations, remaining intact sub-pixels of Glowing Crystals/Ores,
     *    and active cellular Magma sub-pixels (`fluidRows`).
     * 3. Sub-Pixel BFS Flood Propagation: Flood-fills light through carved 2x2 gaps and open air while
     *    depositing 1-3 sub-pixels of directional rim illumination onto exposed solid sub-pixel edges.
     */
    fun updateLightingAndExploration(
        world: WorldBuffers,
        playerTx: Int,
        playerTy: Int,
        sunBrightness: Float,
        worldTime: Float = 0.35f,
        playerExactX: Float = (playerTx + 0.5f) * TILE_SIZE,
        playerExactY: Float = (playerTy + 0.5f) * TILE_SIZE
    ) {
        val w = world.width
        val h = world.height
        val minX = (playerTx - LIGHT_WIN_HALF_TX).coerceAtLeast(0)
        val maxX = (playerTx + LIGHT_WIN_HALF_TX).coerceAtMost(w - 1)
        val minY = (playerTy - LIGHT_WIN_HALF_TY).coerceAtLeast(0)
        val maxY = (playerTy + LIGHT_WIN_HALF_TY).coerceAtMost(h - 1)

        val winTilesW = maxX - minX + 1
        val winTilesH = maxY - minY + 1
        val winSubW = winTilesW * PIXELS_PER_BLOCK_SIDE
        val winSubH = winTilesH * PIXELS_PER_BLOCK_SIDE
        val totalWinSubs = winSubW * winSubH

        val ambientFloor = 18
        for (i in 0 until totalWinSubs) {
            subLightScratch[i] = ambientFloor
            subMediumScratch[i] = 0
            subEmissiveScratch[i] = 0
        }

        // 1. Classify every 2x2 sub-pixel in the active window:
        //    0 = Open Air / Carved 2x2 Gap / Glass (full light transmission)
        //    1 = Water sub-pixel (filtered transmission)
        //    2 = Intact Solid Sub-Pixel (occludes rays, attenuates light over 10 full blocks)
        //    3 = Translucent Leaves / Berry Bush (gentle leaf dapple without dark ground shadow)
        for (ty in minY..maxY) {
            val baseSubY = (ty - minY) shl 3
            for (tx in minX..maxX) {
                val baseSubX = (tx - minX) shl 3
                val idx = ty * w + tx
                val bId = BlockId.fromInt(world.blocks[idx])
                val rowBase = idx * PIXELS_PER_BLOCK_SIDE
                val fType = FluidType.fromInt(world.fluidTypes[idx])

                for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                    val winY = baseSubY + py
                    val winRowOffset = winY * winSubW + baseSubX
                    val fluidMask = world.fluidRows[rowBase + py] and 0xFF

                    for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                        val bit = 1 shl px
                        val hasFluid = (fluidMask and bit) != 0
                        val isNaturalTreeWood = bId == BlockId.WOOD &&
                            (world.floraMeta[idx] and PLAYER_PLACED_BIT) == 0 &&
                            ty < world.surfaceHeights[tx]
                        val medium: Byte = when {
                            bId == BlockId.AIR ||
                                bId == BlockId.GLASS ||
                                bId == BlockId.TORCH ||
                                bId == BlockId.PORTAL_RIFT ||
                                (bId == BlockId.PORTAL_MONOLITH && (world.floraMeta[idx] and 0x01) != 0) -> {
                                if (hasFluid && fType == FluidType.WATER) 1 else 0
                            }
                            bId == BlockId.LEAVES || bId == BlockId.BERRY_BUSH || isNaturalTreeWood -> {
                                val isCarved = (world.pixelRows[rowBase + py] and bit) != 0
                                if (isCarved && !isNaturalTreeWood) 0 else 3
                            }
                            else -> {
                                if (isSubPixelSolid(world, tx, ty, px, py)) 2 else 0
                            }
                        }
                        subMediumScratch[winRowOffset + px] = medium
                    }
                }
            }
        }

        var qHead = 0
        var qTail = 0
        val sunColorHex = computeAmbientSkyTintRgb(sunBrightness)
        world.currentSunBrightness = sunBrightness
        world.currentSkyTintRgb = (sunColorHex and 0xFFFFFFL).toInt()
        val sunTiltPerSubY = sin((worldTime - 0.25f) * PI.toFloat() * 2f) * 0.28f

        val nextShafts = ArrayList<VolumetricLightShaft>(48)
        val nextEmitters = ArrayList<VolumetricPointEmitter>(32)

        // 2. Stage 1: Sub-Pixel Sky Ray Pass, Surface Skin & Leaf Dapple tied directly to Day/Night sunBrightness
        val skyBaseLum = (sunBrightness * 255f).roundToInt().coerceIn(24, 255)
        val leafDappleFloor = (skyBaseLum * 0.84f).roundToInt().coerceAtLeast(ambientFloor)
        for (localSubX in 0 until winSubW) {
            val globalSubX = (minX shl 3) + localSubX
            val tx = globalSubX shr 3
            val px = globalSubX and 7
            val surfY = world.surfaceHeights[tx]

            // Trace from surface downward (even above minY) so solid attenuation depth is accurate.
            // Never count natural tree trunks/branches above surfY as underground solid roof occlusion!
            var solidSubsTraversed = 0
            var rayLum = if (minY <= surfY) {
                skyBaseLum
            } else {
                var accumSolidSubs = 0
                for (checkTy in surfY until minY) {
                    val cIdx = checkTy * w + tx
                    val cBId = BlockId.fromInt(world.blocks[cIdx])
                    val isNaturalWood = cBId == BlockId.WOOD && (world.floraMeta[cIdx] and PLAYER_PLACED_BIT) == 0
                    if (cBId != BlockId.AIR && cBId != BlockId.GLASS && cBId != BlockId.TORCH &&
                        cBId != BlockId.LEAVES && cBId != BlockId.BERRY_BUSH && !isNaturalWood
                    ) {
                        for (cpy in 0 until PIXELS_PER_BLOCK_SIDE) {
                            if (isSubPixelSolid(world, tx, checkTy, px, cpy)) {
                                accumSolidSubs++
                            }
                        }
                    }
                }
                solidSubsTraversed = accumSolidSubs
                val block1 = accumSolidSubs.coerceAtMost(8)
                val blocks2to4 = (accumSolidSubs - 8).coerceIn(0, 24)
                val deep = (accumSolidSubs - 32).coerceAtLeast(0)
                val totalDrop = block1 + blocks2to4 * 2 + deep * 3
                (skyBaseLum - totalDrop).coerceAtLeast(ambientFloor)
            }

            var blockedBySolidRoof = (minY > surfY && solidSubsTraversed > 0)
            var passedThroughOverhang = false
            var apertureStartSubY = -1
            var aperturePeakLum = 0

            for (localSubY in 0 until winSubH) {
                val globalSubY = (minY shl 3) + localSubY
                val ty = globalSubY shr 3
                val winIdx = localSubY * winSubW + localSubX
                val medium = subMediumScratch[winIdx].toInt()

                if (!blockedBySolidRoof && !passedThroughOverhang && ty >= surfY) {
                    val leftSolid = localSubX > 0 && subMediumScratch[winIdx - 1].toInt() == 2
                    val rightSolid = localSubX < winSubW - 1 && subMediumScratch[winIdx + 1].toInt() == 2
                    val hasBackwall = world.walls[ty * w + tx] != WallId.NONE.id
                    if (leftSolid || rightSolid || hasBackwall) {
                        passedThroughOverhang = true
                    }
                }

                when (medium) {
                    0 -> {
                        if (blockedBySolidRoof) {
                            // Sky rays never filter through solid roofs into underground caverns
                            rayLum = ambientFloor
                            apertureStartSubY = -1
                        } else {
                            if (rayLum > subLightScratch[winIdx]) {
                                subLightScratch[winIdx] = rayLum
                                if (qTail < subBfsQueue.size) {
                                    subBfsQueue[qTail++] = winIdx
                                }
                            }
                            if (passedThroughOverhang && rayLum >= 120 && ty <= surfY + 8) {
                                if (apertureStartSubY == -1) {
                                    apertureStartSubY = globalSubY
                                    aperturePeakLum = rayLum
                                }
                            }
                            if (ty > surfY) {
                                rayLum = (rayLum - 1).coerceAtLeast(ambientFloor)
                            }
                        }
                    }
                    3 -> {
                        if (blockedBySolidRoof) {
                            rayLum = ambientFloor
                        } else {
                            // Tree Leaves, Canopy Branches & Berry Bushes: preserve faint dapple (~84% floor) without dark ground shadows
                            val dappleStep = if (((globalSubX + globalSubY) and 1) == 0) 1 else 0
                            rayLum = (rayLum - dappleStep).coerceAtLeast(leafDappleFloor)
                            if (rayLum > subLightScratch[winIdx]) {
                                subLightScratch[winIdx] = rayLum
                                if (qTail < subBfsQueue.size) {
                                    subBfsQueue[qTail++] = winIdx
                                }
                            }
                        }
                    }
                    1 -> {
                        if (blockedBySolidRoof) {
                            rayLum = ambientFloor
                        } else {
                            rayLum = (rayLum - 1).coerceAtLeast(ambientFloor)
                            if (rayLum > subLightScratch[winIdx]) {
                                subLightScratch[winIdx] = rayLum
                                if (qTail < subBfsQueue.size) {
                                    subBfsQueue[qTail++] = winIdx
                                }
                            }
                        }
                    }
                    else -> {
                        // Smooth 10-block solid light taper on surface terrain; never re-radiate sky shafts into caverns
                        if (rayLum > subLightScratch[winIdx]) {
                            subLightScratch[winIdx] = rayLum
                            if (!blockedBySolidRoof && solidSubsTraversed == 0 && qTail < subBfsQueue.size) {
                                subBfsQueue[qTail++] = winIdx
                            }
                        }
                        if (apertureStartSubY != -1) {
                            val shaftLenSub = globalSubY - apertureStartSubY
                            if (!blockedBySolidRoof && shaftLenSub >= 4 && nextShafts.size < 44) {
                                recordOrMergeVolumetricShaft(
                                    shafts = nextShafts,
                                    entryWorldX = globalSubX * SUB_PIXEL_SIZE_PX.toFloat(),
                                    entryWorldY = apertureStartSubY * SUB_PIXEL_SIZE_PX.toFloat(),
                                    lengthPx = (shaftLenSub * SUB_PIXEL_SIZE_PX).toFloat().coerceAtMost(132f),
                                    tiltDx = shaftLenSub * SUB_PIXEL_SIZE_PX * sunTiltPerSubY,
                                    colorHex = sunColorHex,
                                    intensity = (aperturePeakLum / 255f).coerceIn(0.25f, 1.0f)
                                )
                            }
                            apertureStartSubY = -1
                        }
                        if (ty >= surfY) {
                            blockedBySolidRoof = true
                            solidSubsTraversed++
                            val decay = when {
                                solidSubsTraversed <= 8 -> 1
                                solidSubsTraversed <= 32 -> 2
                                else -> 3
                            }
                            rayLum = (rayLum - decay).coerceAtLeast(ambientFloor)
                        }
                    }
                }
            }

            if (apertureStartSubY != -1 && !blockedBySolidRoof) {
                val endGlobalSubY = (minY shl 3) + winSubH
                val shaftLenSub = endGlobalSubY - apertureStartSubY
                if (shaftLenSub >= 5 && nextShafts.size < 44) {
                    recordOrMergeVolumetricShaft(
                        shafts = nextShafts,
                        entryWorldX = globalSubX * SUB_PIXEL_SIZE_PX.toFloat(),
                        entryWorldY = apertureStartSubY * SUB_PIXEL_SIZE_PX.toFloat(),
                        lengthPx = (shaftLenSub * SUB_PIXEL_SIZE_PX).toFloat().coerceAtMost(132f),
                        tiltDx = shaftLenSub * SUB_PIXEL_SIZE_PX * sunTiltPerSubY,
                        colorHex = sunColorHex,
                        intensity = (aperturePeakLum / 255f).coerceIn(0.25f, 1.0f)
                    )
                }
            }
        }

        // 3. Stage 2: Seed Emissive Point Sources & Sub-Pixel Glowing Materials
        data class ColorEmitter(val tx: Int, val ty: Int, val radiusTiles: Float, val r: Int, val g: Int, val b: Int, val weight: Float)
        val colorEmitters = ArrayList<ColorEmitter>(32)

        // Player Lantern: glows underground or at dusk/night to carve a warm playable light pool in the dark
        val safePlayerTx = playerTx.coerceIn(0, w - 1)
        val playerDepthTiles = playerTy - world.surfaceHeights[safePlayerTx]
        val isUnderground = playerDepthTiles > 2
        val isDuskOrNight = sunBrightness < 0.72f
        if (isUnderground || isDuskOrNight) {
            val nightWeight = if (isDuskOrNight) ((0.72f - sunBrightness) / 0.48f).coerceIn(0.28f, 1.0f) else 0f
            val depthWeight = if (isUnderground) ((playerDepthTiles - 2) / 5f).coerceIn(0.4f, 1.0f) else 0f
            val lanternStrength = max(nightWeight, depthWeight).coerceIn(0.28f, 1.0f)
            val pSubX = ((playerExactX / SUB_PIXEL_SIZE_PX).toInt() - (minX shl 3)).coerceIn(0, winSubW - 1)
            val pSubY = ((playerExactY / SUB_PIXEL_SIZE_PX).toInt() - (minY shl 3)).coerceIn(0, winSubH - 1)
            val lanternLum = (206 + 44 * lanternStrength).roundToInt().coerceIn(195, 250)
            seedSubPixelLight(pSubX, pSubY, lanternLum, winSubW, winSubH) { winIdx ->
                if (qTail < subBfsQueue.size) subBfsQueue[qTail++] = winIdx
            }
            colorEmitters.add(ColorEmitter(playerTx, playerTy, 10.2f, 255, 230, 178, 1.25f * lanternStrength))
            val lanternWorldY = playerExactY - 4f
            nextEmitters.add(
                VolumetricPointEmitter(
                    worldX = playerExactX,
                    worldY = lanternWorldY,
                    radiusPx = 94f,
                    colorHex = 0xFFFDE68AL,
                    intensity = 0.60f * lanternStrength,
                    rayVerticesWorld = buildVolumetricEmitterPolygon(world, playerExactX, lanternWorldY, 94f)
                )
            )
        }

        for (ty in minY..maxY) {
            val baseSubY = (ty - minY) shl 3
            for (tx in minX..maxX) {
                val baseSubX = (tx - minX) shl 3
                val idx = ty * w + tx
                val bId = BlockId.fromInt(world.blocks[idx])
                val meta = GameRegistry.BLOCK_REGISTRY[bId]
                val rowBase = idx * PIXELS_PER_BLOCK_SIDE

                // Block light emitters (Torches, Stations, Crystals, Glowing Ores, Spore Caps)
                if (meta?.lightEmission != null) {
                    val intactRatio = ((PIXELS_PER_FULL_BLOCK - world.destroyedPixelCounts[idx]).coerceIn(1, 64)) / 64f
                    val (emLum, emHex, radTiles) = when (bId) {
                        BlockId.TORCH -> Triple(255, 0xFFFB923CL, 11.5f)
                        BlockId.FURNACE -> Triple(242, 0xFFF97316L, 8.5f)
                        BlockId.RUNIC_FORGE -> Triple(248, 0xFFC084FCL, 9.5f)
                        BlockId.BOSS_ALTAR -> Triple(245, 0xFFF43F5EL, 9.5f)
                        BlockId.QUARTZ_CRYSTAL -> Triple((228 * intactRatio).toInt().coerceAtLeast(110), 0xFFF472B6L, 7.5f * (0.5f + 0.5f * intactRatio))
                        BlockId.MYTHRIL_ORE -> Triple((220 * intactRatio).toInt().coerceAtLeast(105), 0xFF34D399L, 7.0f * (0.5f + 0.5f * intactRatio))
                        BlockId.COBALT_ORE -> Triple((215 * intactRatio).toInt().coerceAtLeast(100), 0xFF38BDF8L, 6.8f * (0.5f + 0.5f * intactRatio))
                        BlockId.CRYO_ORE -> Triple((222 * intactRatio).toInt().coerceAtLeast(105), 0xFF7DD3FCL, 7.2f * (0.5f + 0.5f * intactRatio))
                        BlockId.SPORE_CAP -> Triple((225 * intactRatio).toInt().coerceAtLeast(105), 0xFFA855F7L, 7.5f * (0.5f + 0.5f * intactRatio))
                        BlockId.INFERNAL_ORE -> Triple((232 * intactRatio).toInt().coerceAtLeast(115), 0xFFFB7185L, 7.5f * (0.5f + 0.5f * intactRatio))
                        BlockId.PORTAL_RIFT -> Triple(118, 0xFF525B68L, 3.2f)
                        else -> Triple(215, 0xFFFDE047L, 6.5f)
                    }

                    // Seed each intact sub-pixel of the emissive block so carving pixels dynamically reshapes the light!
                    for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                        val destroyedMask = world.pixelRows[rowBase + py]
                        for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                            if (bId == BlockId.TORCH || (destroyedMask and (1 shl px)) == 0) {
                                seedSubPixelLight(baseSubX + px, baseSubY + py, emLum, winSubW, winSubH) { winIdx ->
                                    if (qTail < subBfsQueue.size) subBfsQueue[qTail++] = winIdx
                                }
                            }
                        }
                    }

                    val er = ((emHex ushr 16) and 0xFF).toInt()
                    val eg = ((emHex ushr 8) and 0xFF).toInt()
                    val eb = (emHex and 0xFF).toInt()
                    val colorWeight = if (bId == BlockId.PORTAL_RIFT) 0.32f else intactRatio
                    colorEmitters.add(ColorEmitter(tx, ty, radTiles, er, eg, eb, colorWeight))

                    if (nextEmitters.size < 28) {
                        val volIntensity = if (bId == BlockId.PORTAL_RIFT) {
                            0.18f
                        } else {
                            (0.48f + 0.35f * intactRatio).coerceIn(0.35f, 0.88f)
                        }
                        val emWorldX = (tx + 0.5f) * TILE_SIZE
                        val emWorldY = (ty + 0.5f) * TILE_SIZE
                        val emRadiusPx = radTiles * TILE_SIZE * 0.85f
                        nextEmitters.add(
                            VolumetricPointEmitter(
                                worldX = emWorldX,
                                worldY = emWorldY,
                                radiusPx = emRadiusPx,
                                colorHex = emHex,
                                intensity = volIntensity,
                                rayVerticesWorld = buildVolumetricEmitterPolygon(world, emWorldX, emWorldY, emRadiusPx)
                            )
                        )
                    }
                }

                // Cellular Magma Sub-Pixels emit light from each active magma sub-pixel in fluidRows
                if (FluidType.fromInt(world.fluidTypes[idx]) == FluidType.MAGMA && world.fluids[idx] > 0.015f) {
                    var magmaSubs = 0
                    for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                        val fMask = world.fluidRows[rowBase + py] and 0xFF
                        if (fMask == 0) continue
                        for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                            if ((fMask and (1 shl px)) != 0) {
                                magmaSubs++
                                seedSubPixelLight(baseSubX + px, baseSubY + py, 238, winSubW, winSubH) { winIdx ->
                                    if (qTail < subBfsQueue.size) subBfsQueue[qTail++] = winIdx
                                }
                            }
                        }
                    }
                    if (magmaSubs > 0) {
                        val mRatio = (magmaSubs / 64f).coerceIn(0.2f, 1.0f)
                        colorEmitters.add(ColorEmitter(tx, ty, 7.5f, 255, 115, 36, mRatio))
                        if (nextEmitters.size < 28 && magmaSubs >= 8) {
                            val emWorldX = (tx + 0.5f) * TILE_SIZE
                            val emWorldY = (ty + 0.5f) * TILE_SIZE
                            val emRadiusPx = 68f * (0.55f + 0.45f * mRatio)
                            nextEmitters.add(
                                VolumetricPointEmitter(
                                    worldX = emWorldX,
                                    worldY = emWorldY,
                                    radiusPx = emRadiusPx,
                                    colorHex = 0xFFF97316L,
                                    intensity = 0.62f * mRatio,
                                    rayVerticesWorld = buildVolumetricEmitterPolygon(world, emWorldX, emWorldY, emRadiusPx)
                                )
                            )
                        }
                    }
                }
            }
        }

        world.activeVolumetricShafts = nextShafts
        world.activeVolumetricEmitters = nextEmitters

        // 4. Stage 3: Sub-Pixel BFS Flood-Fill Through Carved 2x2 Gaps & Rim Illumination
        while (qHead < qTail) {
            val currIdx = subBfsQueue[qHead++]
            val currLum = subLightScratch[currIdx]
            if (currLum <= ambientFloor + 6) continue

            val currMedium = subMediumScratch[currIdx].toInt()
            val currEmissive = subEmissiveScratch[currIdx].toInt() == 1
            val cx = currIdx % winSubW
            val cy = currIdx / winSubW

            // 4-neighbor sub-pixel propagation (Left, Right, Up, Down)
            if (cx > 0) propagateSubPixelStep(currIdx - 1, currLum, currMedium, currEmissive) { nextIdx ->
                if (qTail < subBfsQueue.size) subBfsQueue[qTail++] = nextIdx
            }
            if (cx < winSubW - 1) propagateSubPixelStep(currIdx + 1, currLum, currMedium, currEmissive) { nextIdx ->
                if (qTail < subBfsQueue.size) subBfsQueue[qTail++] = nextIdx
            }
            if (cy > 0) propagateSubPixelStep(currIdx - winSubW, currLum, currMedium, currEmissive) { nextIdx ->
                if (qTail < subBfsQueue.size) subBfsQueue[qTail++] = nextIdx
            }
            if (cy < winSubH - 1) propagateSubPixelStep(currIdx + winSubW, currLum, currMedium, currEmissive) { nextIdx ->
                if (qTail < subBfsQueue.size) subBfsQueue[qTail++] = nextIdx
            }
        }

        // 5. Write back per-sub-pixel luminance and tile RGB light tint (rendered directly via High-Res 2x2 Sub-Pixel GPU Lightmap)
        val sunR = ((sunColorHex ushr 16) and 0xFF).toInt()
        val sunG = ((sunColorHex ushr 8) and 0xFF).toInt()
        val sunB = (sunColorHex and 0xFF).toInt()

        for (ty in minY..maxY) {
            val baseSubY = (ty - minY) shl 3
            for (tx in minX..maxX) {
                val baseSubX = (tx - minX) shl 3
                val idx = ty * w + tx
                val subBase = idx shl 6

                var sumLum = 0

                var tileLightChanged = false
                for (py in 0 until PIXELS_PER_BLOCK_SIDE) {
                    val winRow = (baseSubY + py) * winSubW + baseSubX
                    val subRow = subBase or (py shl 3)
                    for (px in 0 until PIXELS_PER_BLOCK_SIDE) {
                        val newLum = subLightScratch[winRow + px].coerceIn(18, 255)
                        sumLum += newLum
                        val newByte = newLum.toByte()
                        val prevByte = world.subPixelLight[subRow or px]
                        if (prevByte != newByte) {
                            world.subPixelLight[subRow or px] = newByte
                            tileLightChanged = true
                        }
                    }
                }

                val avgLight = (sumLum / (64f * 255f)).coerceIn(0.07f, 1.0f)
                world.lightLevels[idx] = avgLight
                world.tileLitSunBrightness[idx] = sunBrightness

                // Compute blended RGB color temperature for this tile from sunlight + nearby emissive sources
                val surfY = world.surfaceHeights[tx]
                val skyWeight = if (ty <= surfY + 2) 1.5f else (1.0f - (ty - surfY) / 12f).coerceAtLeast(0.10f)
                var accumR = sunR * skyWeight
                var accumG = sunG * skyWeight
                var accumB = sunB * skyWeight
                var totalWeight = skyWeight

                for (i in 0 until colorEmitters.size) {
                    val em = colorEmitters[i]
                    val dx = (tx - em.tx).toFloat()
                    if (abs(dx) >= em.radiusTiles) continue
                    val dy = (ty - em.ty).toFloat()
                    if (abs(dy) >= em.radiusTiles) continue
                    val dSq = dx * dx + dy * dy
                    val rSq = em.radiusTiles * em.radiusTiles
                    if (dSq < rSq) {
                        val wFactor = (1f - sqrt(dSq) / em.radiusTiles) * em.weight * 1.95f
                        accumR += em.r * wFactor
                        accumG += em.g * wFactor
                        accumB += em.b * wFactor
                        totalWeight += wFactor
                    }
                }

                val finalR = (accumR / totalWeight).roundToInt().coerceIn(88, 255)
                val finalG = (accumG / totalWeight).roundToInt().coerceIn(105, 255)
                val finalB = (accumB / totalWeight).roundToInt().coerceIn(120, 255)
                val newRgb = (finalR shl 16) or (finalG shl 8) or finalB
                if (world.tileLightColorRgb[idx] != newRgb) {
                    world.tileLightColorRgb[idx] = newRgb
                    tileLightChanged = true
                }

                if (tileLightChanged) {
                    val cx = tx / CHUNK_SIZE_TILES
                    val cy = ty / CHUNK_SIZE_TILES
                    if (cx in 0 until CHUNKS_X && cy in 0 until CHUNKS_Y) {
                        world.dirtyChunks[cy * CHUNKS_X + cx] = true
                    }
                }

                if (avgLight >= 0.14f) {
                    val pdx = (tx - playerTx).toFloat()
                    val pdy = (ty - playerTy).toFloat()
                    if (pdx * pdx + pdy * pdy <= 400f) {
                        world.explored[idx] = 1
                    }
                }
            }
        }

        world.subPixelLightingDirty = false
    }

    private fun txSafe(tx: Int, w: Int): Int = tx.coerceIn(0, w - 1)

    private inline fun seedSubPixelLight(
        localSubX: Int,
        localSubY: Int,
        lum: Int,
        winSubW: Int,
        winSubH: Int,
        enqueue: (Int) -> Unit
    ) {
        if (localSubX !in 0 until winSubW || localSubY !in 0 until winSubH) return
        val winIdx = localSubY * winSubW + localSubX
        subEmissiveScratch[winIdx] = 1
        if (lum > subLightScratch[winIdx]) {
            subLightScratch[winIdx] = lum
            enqueue(winIdx)
        }
    }

    private inline fun propagateSubPixelStep(
        neighborWinIdx: Int,
        currLum: Int,
        currMedium: Int,
        currEmissive: Boolean,
        enqueue: (Int) -> Unit
    ) {
        val medium = subMediumScratch[neighborWinIdx].toInt()
        // Prevent non-emissive solid blocks from leaking sky/ambient light out into dark cavern air
        if (currMedium == 2 && medium != 2 && !currEmissive) return

        // Cost per 2x2 sub-pixel step:
        //  - Open air or carved 2x2 sub-pixel gap: -2 (travels ~15 tiles through caves/tunnels)
        //  - Tree leaves / berry bushes: -1 (keeps light open under trees with soft dapple)
        //  - Water sub-pixel: -2
        //  - Intact solid sub-pixel: -10 (illuminates 1-3 block cavern wall rim without bleeding through roofs)
        val stepDecay = when (medium) {
            0 -> 2
            3 -> 1
            1 -> 2
            else -> 10
        }
        val nextLum = currLum - stepDecay
        if (nextLum > subLightScratch[neighborWinIdx] + 2) {
            subLightScratch[neighborWinIdx] = nextLum
            enqueue(neighborWinIdx)
        }
    }

    private fun recordOrMergeVolumetricShaft(
        shafts: ArrayList<VolumetricLightShaft>,
        entryWorldX: Float,
        entryWorldY: Float,
        lengthPx: Float,
        tiltDx: Float,
        colorHex: Long,
        intensity: Float
    ) {
        val lastIdx = shafts.size - 1
        if (lastIdx >= 0) {
            val prev = shafts[lastIdx]
            if (abs((prev.entryWorldX + prev.widthPx) - entryWorldX) <= 2.5f &&
                abs(prev.entryWorldY - entryWorldY) <= 6f &&
                prev.widthPx < 28f
            ) {
                shafts[lastIdx] = prev.copy(
                    widthPx = prev.widthPx + SUB_PIXEL_SIZE_PX,
                    lengthPx = (prev.lengthPx + lengthPx) * 0.5f,
                    intensity = max(prev.intensity, intensity)
                )
                return
            }
        }
        shafts.add(
            VolumetricLightShaft(
                entryWorldX = entryWorldX,
                entryWorldY = entryWorldY,
                widthPx = SUB_PIXEL_SIZE_PX.toFloat(),
                lengthPx = lengthPx,
                tiltDx = tiltDx,
                colorHex = colorHex,
                intensity = intensity
            )
        )
    }
}
