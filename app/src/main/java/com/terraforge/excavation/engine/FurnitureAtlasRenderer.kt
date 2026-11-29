package com.terraforge.excavation.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import com.terraforge.excavation.data.FurnitureRegistry
import com.terraforge.excavation.data.FurnitureRegistry.PropSpriteVariantKey
import com.terraforge.excavation.data.FurnitureRegistry.WoodStyleKey
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.model.*
import kotlin.math.min

/**
 * Multi-Tile Furniture, Auto-Connecting Platform & Beam, Crafted Block, and 2x2 Crafting Station
 * pixel-art bitmap manager matching web `furnitureAtlas_c0c7615f`.
 */
object FurnitureAtlasRenderer {
    private const val MAX_PLATFORM_BEAM_DROP = 6

    private val extendedPlatformEndCache = mutableMapOf<String, IntArray>()
    private val singlePlatformCache = mutableMapOf<WoodStyleKey, IntArray>()
    private val rawPropPixelsCache = mutableMapOf<String, Pair<IntArray, Pair<Int, Int>>?>()
    private val multiTilePropCache = mutableMapOf<String, Pair<IntArray, Pair<Int, Int>>>()
    private val stationCanvasCache = mutableMapOf<BlockId, IntArray>()
    private val craftedBlockCache = mutableMapOf<String, IntArray>()

    private fun getRawPropPixels(
        context: Context,
        wood: WoodStyleKey,
        variant: PropSpriteVariantKey
    ): Pair<IntArray, Pair<Int, Int>>? {
        val key = "${wood.key}:${variant.name}"
        if (rawPropPixelsCache.containsKey(key)) return rawPropPixelsCache[key]
        val path = FurnitureRegistry.FURNITURE_PROP_ASSETS[wood]?.get(variant) ?: run {
            rawPropPixelsCache[key] = null
            return null
        }
        val bmp = AssetSpriteManager.loadBitmap(context, path) ?: run {
            rawPropPixelsCache[key] = null
            return null
        }
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val entry = px to (bmp.width to bmp.height)
        rawPropPixelsCache[key] = entry
        return entry
    }

    private fun getExtendedPlatformEndPixels(
        context: Context,
        wood: WoodStyleKey,
        isLeft: Boolean
    ): IntArray? {
        val variant = if (isLeft) PropSpriteVariantKey.PLATFORM_LEFT else PropSpriteVariantKey.PLATFORM_RIGHT
        val key = "${wood.key}:${variant.name}"
        extendedPlatformEndCache[key]?.let { return it }
        val (srcPx, dims) = getRawPropPixels(context, wood, variant) ?: return null
        if (dims.first != 16 || dims.second != 16) return srcPx
        val d = srcPx.copyOf()

        val sampleStartX = if (isLeft) 6 else 4
        val profile = IntArray(6) { i -> d[8 * 16 + sampleStartX + i] }
        val outlineArgb = if (((profile[0] ushr 24) and 0xFF) > 128) profile[0] else 0xFF26160E.toInt()

        for (y in 10 until 16) {
            for (x in 0 until 16) {
                d[y * 16 + x] = 0
            }
        }
        for (y in 10 until 16) {
            val startX = if (isLeft) y - 2 else 12 - y
            for (i in 0 until 6) {
                val px = startX + i
                if (px !in 0 until 16) continue
                d[y * 16 + px] = if (y == 15) outlineArgb else profile[i]
            }
        }
        extendedPlatformEndCache[key] = d
        return d
    }

    private fun getSinglePlatformPixels(context: Context, wood: WoodStyleKey): IntArray? {
        singlePlatformCache[wood]?.let { return it }
        val left = getRawPropPixels(context, wood, PropSpriteVariantKey.PLATFORM_LEFT) ?: return null
        val right = getRawPropPixels(context, wood, PropSpriteVariantKey.PLATFORM_RIGHT) ?: return null
        val out = IntArray(16 * 16)
        for (y in 0 until 16) {
            for (x in 0 until 8) out[y * 16 + x] = left.first[y * left.second.first + x]
            for (x in 8 until 16) out[y * 16 + x] = right.first[y * right.second.first + x]
        }
        singlePlatformCache[wood] = out
        return out
    }

    private fun getMultiTilePropPixels(
        context: Context,
        wood: WoodStyleKey,
        variant: PropSpriteVariantKey,
        tilesW: Int,
        tilesH: Int
    ): Pair<IntArray, Pair<Int, Int>>? {
        val key = "${wood.key}:${variant.name}:${tilesW}x$tilesH"
        multiTilePropCache[key]?.let { return it }
        val (srcPx, srcDims) = getRawPropPixels(context, wood, variant) ?: return null
        val sw = srcDims.first
        val sh = srcDims.second
        val targetW = tilesW * 16
        val targetH = tilesH * 16
        val out = IntArray(targetW * targetH)
        for (y in 0 until targetH) {
            val sy = (y * sh / targetH).coerceIn(0, sh - 1)
            for (x in 0 until targetW) {
                val sx = (x * sw / targetW).coerceIn(0, sw - 1)
                out[y * targetW + x] = srcPx[sy * sw + sx]
            }
        }
        val entry = out to (targetW to targetH)
        multiTilePropCache[key] = entry
        return entry
    }

    private fun getStation32x32Pixels(blockId: BlockId): IntArray {
        stationCanvasCache[blockId]?.let { return it }
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val p = Paint().apply { isAntiAlias = false }
        fun r(x: Int, y: Int, w: Int, h: Int, col: Long) {
            p.color = col.toInt()
            c.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), p)
        }

        when (blockId) {
            BlockId.FURNACE -> {
                r(2, 4, 28, 28, 0xFF1B222D); r(3, 5, 26, 26, 0xFF475569)
                r(9, 0, 14, 5, 0xFF1B222D); r(10, 1, 12, 4, 0xFF64748B); r(10, 1, 11, 1, 0xFF94A3B8)
                r(3, 5, 25, 2, 0xFF94A3B8); r(3, 5, 2, 25, 0xFF94A3B8)
                var yy = 11
                while (yy <= 27) { r(3, yy, 26, 1, 0xFF334155); yy += 5 }
                r(8, 14, 16, 15, 0xFF111827); r(10, 12, 12, 2, 0xFF111827)
                r(9, 17, 14, 11, 0xFFDC2626); r(10, 18, 12, 9, 0xFFEA580C)
                r(11, 20, 10, 6, 0xFFFACC15); r(13, 22, 6, 3, 0xFFFEF08A)
                r(1, 28, 30, 4, 0xFF1B222D); r(2, 29, 28, 2, 0xFF64748B)
            }
            BlockId.ANVIL -> {
                r(6, 19, 20, 13, 0xFF24170F); r(7, 20, 18, 11, 0xFF7D411A); r(7, 20, 12, 11, 0xFFB66F36)
                r(6, 24, 20, 3, 0xFF334155)
                r(8, 14, 16, 6, 0xFF1B222D); r(11, 10, 10, 5, 0xFF1B222D)
                r(9, 15, 14, 4, 0xFF475569); r(12, 11, 8, 4, 0xFF475569)
                r(1, 5, 30, 6, 0xFF1B222D); r(3, 4, 24, 2, 0xFF1B222D)
                r(2, 6, 28, 4, 0xFF64748B); r(4, 5, 22, 3, 0xFF94A3B8); r(4, 5, 22, 1, 0xFFE2E8F0)
            }
            BlockId.RUNIC_FORGE -> {
                r(2, 3, 28, 29, 0xFF042F2E); r(3, 4, 26, 27, 0xFF0F766E)
                r(4, 5, 24, 2, 0xFF2DD4BF); r(9, 11, 14, 14, 0xFF2DD4BF); r(12, 14, 8, 8, 0xFFCCFBF1)
            }
            else -> {
                r(2, 4, 28, 28, 0xFF1F091D); r(3, 5, 26, 26, 0xFF4C1D4B)
                r(7, 8, 18, 4, 0xFFF43F5E); r(12, 14, 8, 12, 0xFFF43F5E); r(14, 16, 4, 8, 0xFFFDA4AF)
            }
        }
        val out = IntArray(32 * 32)
        bmp.getPixels(out, 0, 32, 0, 0, 32, 32)
        stationCanvasCache[blockId] = out
        return out
    }

    private data class CraftedPalette(
        val outline: Long,
        val seam: Long,
        val highlight: Long,
        val mid: Long,
        val midAlt: Long,
        val shadow: Long,
        val rivet: Long?,
        val pattern: String
    )

    private fun resolveCraftedPalette(blockId: BlockId, species: Int): CraftedPalette {
        if (blockId == BlockId.WOOD_PLANK || blockId == BlockId.WOOD) {
            return when (species and 0x03) {
                1 -> CraftedPalette(0xFF382315, 0xFF7C5D41, 0xFFF7EFE0, 0xFFDDD0B5, 0xFFCFC0A1, 0xFFAE9A77, 0xFF60778E, "planks")
                2 -> CraftedPalette(0xFF18212C, 0xFF313E4D, 0xFFA9BACB, 0xFF6E8093, 0xFF5D6E80, 0xFF435161, 0xFFE4C07B, "planks")
                else -> CraftedPalette(0xFF341B0E, 0xFF5B3117, 0xFFE6AE68, 0xFFB66F36, 0xFFA35E2B, 0xFF7D411A, 0xFF5E758C, "planks")
            }
        }
        return when (blockId) {
            BlockId.DIRT, BlockId.GRASS -> CraftedPalette(
                0xFF2D1A10, 0xFF4B2E1E, 0xFF9B7152, 0xFF765138, 0xFF65432D, 0xFF4E3220,
                if (blockId == BlockId.GRASS) 0xFF4ADE80 else 0xFF8A6347, "tamped_earth"
            )
            BlockId.STONE, BlockId.STONE_BRICK -> CraftedPalette(
                0xFF1B222D, 0xFF334155, 0xFFA3B3C6, 0xFF738498, 0xFF64748B, 0xFF475569, null, "masonry"
            )
            BlockId.SAND, BlockId.SANDSTONE -> CraftedPalette(
                0xFF3D1F0B, 0xFF743D15, 0xFFF6CB7A, 0xFFCC8A3A, 0xFFB77328, 0xFF8E5218, null, "masonry"
            )
            BlockId.SNOW, BlockId.PERMAFROST -> CraftedPalette(
                0xFF1C3554, 0xFF4E7AA8, 0xFFF2FAFF,
                if (blockId == BlockId.SNOW) 0xFFD5E9F8 else 0xFF7BC8F6,
                if (blockId == BlockId.SNOW) 0xFFBFD8EE else 0xFF53AEE8,
                if (blockId == BlockId.SNOW) 0xFF8DB2D3 else 0xFF2E7DBB, null, "cut_ice"
            )
            BlockId.BASALT -> CraftedPalette(
                0xFF111318, 0xFF262A34, 0xFF687082, 0xFF3F4552, 0xFF333844, 0xFF222630, null, "masonry"
            )
            BlockId.OBSIDIAN -> CraftedPalette(
                0xFF11091C, 0xFF331A52, 0xFF9D6CE0, 0xFF4C2875, 0xFF3A1D5C, 0xFF23103A, 0xFFC084FC, "framed_ore"
            )
            BlockId.GLASS -> CraftedPalette(
                0xFF1E3A52, 0xFF4C7A9C, 0xFFF0F9FF, 0xFFBAE6FD, 0xFF7DD3FC, 0xFF38BDF8, null, "glass_pane"
            )
            else -> {
                val meta = GameRegistry.BLOCK_REGISTRY[blockId]
                CraftedPalette(
                    0xFF1B222D,
                    meta?.secondaryColorHex ?: 0xFF334155,
                    meta?.accentColorHex ?: 0xFFE2E8F0,
                    meta?.primaryColorHex ?: 0xFF64748B,
                    meta?.secondaryColorHex ?: 0xFF475569,
                    0xFF273140,
                    meta?.accentColorHex ?: 0xFFFDE68A,
                    "framed_ore"
                )
            }
        }
    }

    fun getCraftedBlock16x16Pixels(blockId: BlockId, species: Int): IntArray {
        val key = if (blockId == BlockId.WOOD_PLANK || blockId == BlockId.WOOD) "plank_${species and 0x03}" else "blk_${blockId.id}"
        craftedBlockCache[key]?.let { return it }

        val pal = resolveCraftedPalette(blockId, species)
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val p = Paint().apply { isAntiAlias = false }
        fun r(x: Int, y: Int, w: Int, h: Int, col: Long) {
            p.color = col.toInt()
            c.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), p)
        }

        if (pal.pattern != "glass_pane") {
            r(0, 0, 16, 16, pal.mid)
        }

        when (pal.pattern) {
            "planks" -> {
                val bands = arrayOf(Triple(1, 4, 10), Triple(6, 4, 5), Triple(11, 4, 12))
                for (i in bands.indices) {
                    val (y, h, jointX) = bands[i]
                    r(1, y, 14, h, if (i % 2 == 0) pal.mid else pal.midAlt)
                    r(1, y, 13, 1, pal.highlight)
                    r(1, y + h - 1, 14, 1, pal.shadow)
                    if (y + h < 15) r(1, y + h, 14, 1, pal.seam)
                    r(jointX, y, 1, h, pal.seam)
                    r(jointX + 1, y + 1, 1, h - 2, pal.highlight)
                    pal.rivet?.let { rv ->
                        r(maxOf(2, jointX - 2), y + 1, 1, 1, rv)
                        r(minOf(13, jointX + 2), y + 2, 1, 1, rv)
                    }
                }
            }
            "masonry" -> {
                r(1, 1, 14, 14, pal.seam)
                fun brick(x: Int, y: Int, w: Int, h: Int, alt: Boolean) {
                    r(x, y, w, h, if (alt) pal.midAlt else pal.mid)
                    r(x, y, w - 1, 1, pal.highlight); r(x, y, 1, h - 1, pal.highlight)
                    r(x + 1, y + h - 1, w - 1, 1, pal.shadow); r(x + w - 1, y + 1, 1, h - 1, pal.shadow)
                }
                brick(1, 1, 7, 6, false); brick(9, 1, 6, 6, true)
                brick(1, 8, 4, 7, true); brick(6, 8, 9, 7, false)
            }
            "tamped_earth" -> {
                r(1, 1, 14, 14, pal.mid); r(1, 1, 14, 2, pal.highlight)
                r(1, 6, 14, 3, pal.midAlt); r(1, 12, 14, 3, pal.shadow)
                r(1, 5, 14, 1, pal.seam); r(1, 10, 14, 1, pal.seam)
                val rv = pal.rivet ?: pal.highlight
                r(2, 2, 2, 1, rv); r(11, 2, 2, 1, rv); r(5, 7, 3, 1, rv); r(9, 12, 3, 1, rv)
            }
            "cut_ice" -> {
                r(1, 1, 14, 14, pal.mid); r(1, 1, 13, 2, pal.highlight); r(1, 1, 2, 13, pal.highlight)
                r(3, 5, 11, 6, pal.midAlt); r(2, 13, 13, 2, pal.shadow); r(13, 2, 2, 13, pal.shadow)
                r(4, 4, 2, 1, 0xFFFFFFFF); r(3, 5, 1, 2, 0xFFFFFFFF); r(9, 8, 2, 1, 0xFFFFFFFF)
            }
            "glass_pane" -> {
                r(1, 1, 14, 14, 0x5CBAE6FD)
                r(7, 1, 2, 14, pal.seam); r(1, 7, 14, 2, pal.seam)
                r(2, 2, 3, 1, pal.highlight); r(2, 3, 1, 2, pal.highlight)
                r(10, 10, 2, 1, pal.highlight); r(10, 11, 1, 2, pal.highlight)
            }
            else -> {
                r(1, 1, 14, 14, pal.shadow); r(2, 2, 12, 12, pal.mid)
                r(2, 2, 11, 2, pal.highlight); r(2, 2, 2, 11, pal.highlight)
                r(4, 4, 8, 8, pal.midAlt); r(4, 11, 9, 1, pal.seam); r(11, 4, 1, 8, pal.seam)
                val rv = pal.rivet ?: pal.highlight
                r(2, 2, 1, 1, rv); r(13, 2, 1, 1, rv); r(2, 13, 1, 1, rv); r(13, 13, 1, 1, rv)
            }
        }
        r(0, 0, 16, 1, pal.outline); r(0, 15, 16, 1, pal.outline)
        r(0, 0, 1, 16, pal.outline); r(15, 0, 1, 16, pal.outline)

        val out = IntArray(16 * 16)
        bmp.getPixels(out, 0, 16, 0, 0, 16, 16)
        craftedBlockCache[key] = out
        return out
    }

    private fun shouldPlatformColumnHaveBeam(world: WorldBuffers, tx: Int, platTy: Int): Boolean {
        val rowBase = platTy * world.width
        if (BlockId.fromInt(world.blocks[rowBase + tx]) != BlockId.WOOD_PLATFORM) return false
        var spanLeft = tx
        while (spanLeft > 0 && BlockId.fromInt(world.blocks[rowBase + spanLeft - 1]) == BlockId.WOOD_PLATFORM) spanLeft--
        var spanRight = tx
        while (spanRight < world.width - 1 && BlockId.fromInt(world.blocks[rowBase + spanRight + 1]) == BlockId.WOOD_PLATFORM) spanRight++
        val spanLen = spanRight - spanLeft + 1
        val relX = tx - spanLeft
        return when {
            spanLen == 1 -> true
            spanLen == 2 -> relX == 0
            spanLen <= 4 -> relX == 1 || relX == spanLen - 2
            else -> relX == 1 || relX == spanLen - 2 || (relX > 1 && relX < spanLen - 2 && (relX - 1) % 4 == 0)
        }
    }

    private fun isPlatformBeamGrounded(world: WorldBuffers, tx: Int, platTy: Int): Boolean {
        val maxCheckY = min(world.height - 1, platTy + MAX_PLATFORM_BEAM_DROP + 1)
        for (checkY in (platTy + 1)..maxCheckY) {
            if (BlockId.fromInt(world.blocks[checkY * world.width + tx]) != BlockId.AIR) return true
        }
        return false
    }

    private fun blitSliceToChunk(
        scratchPixels: IntArray,
        srcPx: IntArray,
        srcW: Int,
        srcH: Int,
        sx0: Int,
        sy0: Int,
        sw: Int,
        sh: Int,
        dstTileLeft: Int,
        dstTileTop: Int,
        dx0: Int,
        dy0: Int,
        dw: Int,
        dh: Int,
        world: WorldBuffers,
        tileIdx: Int,
        destroyedCount: Int,
        shadeFn: (Int, Int, Int) -> Int
    ) {
        val rowBase = tileIdx * PIXELS_PER_BLOCK_SIDE
        for (y in 0 until dh) {
            val tilePy = dy0 + y
            if (tilePy !in 0 until TILE_SIZE) continue
            val sy = (sy0 + (y * sh) / dh).coerceIn(0, srcH - 1)
            val dstRow = (dstTileTop + tilePy) * CHUNK_SIZE_PX + dstTileLeft
            val destroyedRow = if (destroyedCount > 0) world.pixelRows[rowBase + (tilePy shr 1)] else 0
            for (x in 0 until dw) {
                val tilePx = dx0 + x
                if (tilePx !in 0 until TILE_SIZE) continue
                if (destroyedCount > 0 && (destroyedRow and (1 shl (tilePx shr 1))) != 0) continue
                val sx = (sx0 + (x * sw) / dw).coerceIn(0, srcW - 1)
                val argb = srcPx[sy * srcW + sx]
                if (((argb ushr 24) and 0xFF) > 100) {
                    scratchPixels[dstRow + tilePx] = shadeFn(argb, tilePx, tilePy)
                }
            }
        }
    }

    /**
     * Renders auto-extending vertical support beams beneath WOOD_PLATFORM tiles into AIR tiles.
     */
    fun rasterizeAutoPlatformBeamToChunk(
        context: Context,
        scratchPixels: IntArray,
        world: WorldBuffers,
        tx: Int,
        ty: Int,
        tilePixelLeft: Int,
        tilePixelTop: Int,
        shadeFn: (Int, Int, Int) -> Int
    ): Boolean {
        var platTy = -1
        for (d in 1..MAX_PLATFORM_BEAM_DROP) {
            val checkY = ty - d
            if (checkY < 0) break
            val bId = BlockId.fromInt(world.blocks[checkY * world.width + tx])
            if (bId == BlockId.WOOD_PLATFORM) {
                platTy = checkY
                break
            }
            if (bId != BlockId.AIR) return false
        }
        if (platTy < 0) return false
        if (!shouldPlatformColumnHaveBeam(world, tx, platTy)) return false
        if (!isPlatformBeamGrounded(world, tx, platTy)) return false

        val platMeta = world.floraMeta[platTy * world.width + tx]
        val wood = FurnitureRegistry.woodSpeciesToKey(platMeta)
        val (beamPx, dims) = getRawPropPixels(context, wood, PropSpriteVariantKey.PLATFORM_BEAM) ?: return false
        if (dims.first != 16 || dims.second != 16) return false

        val belowId = if (ty + 1 < world.height) BlockId.fromInt(world.blocks[(ty + 1) * world.width + tx]) else BlockId.STONE
        val isBottom = belowId != BlockId.AIR || ty >= platTy + MAX_PLATFORM_BEAM_DROP

        val tileIdx = ty * world.width + tx
        blitSliceToChunk(scratchPixels, beamPx, 16, 16, 0, 7, 16, 7, tilePixelLeft, tilePixelTop, 0, 0, 16, 7, world, tileIdx, 0, shadeFn)
        blitSliceToChunk(scratchPixels, beamPx, 16, 16, 0, 7, 16, 7, tilePixelLeft, tilePixelTop, 0, 7, 16, 7, world, tileIdx, 0, shadeFn)
        if (isBottom) {
            blitSliceToChunk(scratchPixels, beamPx, 16, 16, 0, 14, 16, 2, tilePixelLeft, tilePixelTop, 0, 14, 16, 2, world, tileIdx, 0, shadeFn)
        } else {
            blitSliceToChunk(scratchPixels, beamPx, 16, 16, 0, 7, 16, 2, tilePixelLeft, tilePixelTop, 0, 14, 16, 2, world, tileIdx, 0, shadeFn)
        }
        return true
    }

    /**
     * Renders any furniture prop, multi-tile station, 1x3 door slice, or auto-connecting platform + beam cap.
     */
    fun rasterizeFurnitureOrPlatformToChunk(
        context: Context,
        scratchPixels: IntArray,
        world: WorldBuffers,
        tx: Int,
        ty: Int,
        tileIdx: Int,
        blockId: BlockId,
        tilePixelLeft: Int,
        tilePixelTop: Int,
        shadeFn: (Int, Int, Int) -> Int
    ): Boolean {
        val meta = world.floraMeta[tileIdx]
        val wood = FurnitureRegistry.woodSpeciesToKey(meta)
        val destroyedCount = world.destroyedPixelCounts[tileIdx]

        // 1. Auto-connecting Wood Platform with left/right/center/single caps & underside beam capital
        if (blockId == BlockId.WOOD_PLATFORM) {
            val rowBase = ty * world.width
            val hasLeft = tx > 0 && BlockId.fromInt(world.blocks[rowBase + tx - 1]) == BlockId.WOOD_PLATFORM
            val hasRight = tx < world.width - 1 && BlockId.fromInt(world.blocks[rowBase + tx + 1]) == BlockId.WOOD_PLATFORM

            if (destroyedCount == 0 && shouldPlatformColumnHaveBeam(world, tx, ty)) {
                val beamEntry = getRawPropPixels(context, wood, PropSpriteVariantKey.PLATFORM_BEAM)
                if (beamEntry != null && beamEntry.second.first == 16 && beamEntry.second.second == 16) {
                    val beamPx = beamEntry.first
                    val belowId = if (ty + 1 < world.height) BlockId.fromInt(world.blocks[(ty + 1) * world.width + tx]) else BlockId.STONE
                    val continuesDown = belowId == BlockId.AIR && isPlatformBeamGrounded(world, tx, ty)
                    when {
                        continuesDown -> blitSliceToChunk(scratchPixels, beamPx, 16, 16, 0, 0, 16, 11, tilePixelLeft, tilePixelTop, 0, 5, 16, 11, world, tileIdx, 0, shadeFn)
                        belowId != BlockId.AIR -> {
                            blitSliceToChunk(scratchPixels, beamPx, 16, 16, 0, 0, 16, 9, tilePixelLeft, tilePixelTop, 0, 5, 16, 9, world, tileIdx, 0, shadeFn)
                            blitSliceToChunk(scratchPixels, beamPx, 16, 16, 0, 14, 16, 2, tilePixelLeft, tilePixelTop, 0, 14, 16, 2, world, tileIdx, 0, shadeFn)
                        }
                        else -> {
                            blitSliceToChunk(scratchPixels, beamPx, 16, 16, 0, 0, 16, 7, tilePixelLeft, tilePixelTop, 0, 5, 16, 7, world, tileIdx, 0, shadeFn)
                            blitSliceToChunk(scratchPixels, beamPx, 16, 16, 0, 14, 16, 2, tilePixelLeft, tilePixelTop, 0, 12, 16, 2, world, tileIdx, 0, shadeFn)
                        }
                    }
                }
            }

            val platPx = when {
                hasLeft && hasRight -> getRawPropPixels(context, wood, PropSpriteVariantKey.PLATFORM_CENTER)?.first
                !hasLeft && hasRight -> getExtendedPlatformEndPixels(context, wood, isLeft = true)
                hasLeft && !hasRight -> getExtendedPlatformEndPixels(context, wood, isLeft = false)
                else -> getSinglePlatformPixels(context, wood) ?: getRawPropPixels(context, wood, PropSpriteVariantKey.PLATFORM_CENTER)?.first
            } ?: return false

            blitSliceToChunk(scratchPixels, platPx, 16, 16, 0, 0, 16, 16, tilePixelLeft, tilePixelTop, 0, 0, 16, 16, world, tileIdx, destroyedCount, shadeFn)
            return true
        }

        // 2. 1x3 Door sliced top (part=2), middle (part=1), bottom (part=0)
        if (blockId == BlockId.DOOR) {
            val isOpen = (meta and WorldEngine.DOOR_OPEN_BIT) != 0
            val part = ((meta ushr 6) and 0x03).coerceIn(0, 2)
            val variant = if (isOpen) PropSpriteVariantKey.DOOR_OPEN else PropSpriteVariantKey.DOOR_CLOSED
            val (doorPx, dims) = getRawPropPixels(context, wood, variant) ?: return false
            val srcW = dims.first
            val dstX = if (isOpen) 0 else 4
            val dstW = if (isOpen) 16 else 8
            val srcY = when (part) { 2 -> 0; 1 -> 5; else -> 10 }
            val srcH = 6
            blitSliceToChunk(scratchPixels, doorPx, dims.first, dims.second, 0, srcY, srcW, srcH, tilePixelLeft, tilePixelTop, dstX, 0, dstW, 16, world, tileIdx, destroyedCount, shadeFn)
            return true
        }

        // 3. Bespoke 2x2 Crafting Stations (Furnace, Anvil, Runic Forge, Boss Altar)
        if (blockId == BlockId.FURNACE || blockId == BlockId.ANVIL || blockId == BlockId.RUNIC_FORGE || blockId == BlockId.BOSS_ALTAR) {
            val stPx = getStation32x32Pixels(blockId)
            val resolved = WorldParityEngine.resolvePropOriginTile(world, tx, ty)
            if (resolved.width == 1 && resolved.height == 1) {
                blitSliceToChunk(scratchPixels, stPx, 32, 32, 0, 0, 32, 32, tilePixelLeft, tilePixelTop, 0, 0, 16, 16, world, tileIdx, destroyedCount, shadeFn)
            } else {
                val dx = (tx - resolved.originTx).coerceIn(0, resolved.width - 1)
                val dy = (resolved.originTy - ty).coerceIn(0, resolved.height - 1)
                val rowFromTop = resolved.height - 1 - dy
                blitSliceToChunk(scratchPixels, stPx, 32, 32, dx * 16, rowFromTop * 16, 16, 16, tilePixelLeft, tilePixelTop, 0, 0, 16, 16, world, tileIdx, destroyedCount, shadeFn)
            }
            return true
        }

        // 4. Multi-tile Wood Furniture & Workbench
        val variant = when (blockId) {
            BlockId.WORKBENCH -> PropSpriteVariantKey.WORKBENCH
            BlockId.TABLE -> PropSpriteVariantKey.TABLE
            BlockId.CHAIR -> PropSpriteVariantKey.CHAIR
            BlockId.BENCH -> PropSpriteVariantKey.BENCH
            BlockId.BED -> PropSpriteVariantKey.BED
            BlockId.BOOKSHELF -> PropSpriteVariantKey.BOOKSHELF
            BlockId.CHEST -> PropSpriteVariantKey.CHEST
            BlockId.CRATE -> PropSpriteVariantKey.CRATE
            BlockId.BARREL -> PropSpriteVariantKey.BARREL
            else -> return false
        }

        val resolved = WorldParityEngine.resolvePropOriginTile(world, tx, ty)
        if (resolved.width == 1 && resolved.height == 1) {
            val (rawPx, dims) = getRawPropPixels(context, wood, variant) ?: return false
            blitSliceToChunk(scratchPixels, rawPx, dims.first, dims.second, 0, 0, dims.first, dims.second, tilePixelLeft, tilePixelTop, 0, 0, 16, 16, world, tileIdx, destroyedCount, shadeFn)
            return true
        }

        val (multiPx, dims) = getMultiTilePropPixels(context, wood, variant, resolved.width, resolved.height) ?: return false
        val dx = (tx - resolved.originTx).coerceIn(0, resolved.width - 1)
        val dy = (resolved.originTy - ty).coerceIn(0, resolved.height - 1)
        val rowFromTop = resolved.height - 1 - dy
        blitSliceToChunk(scratchPixels, multiPx, dims.first, dims.second, dx * 16, rowFromTop * 16, 16, 16, tilePixelLeft, tilePixelTop, 0, 0, 16, 16, world, tileIdx, destroyedCount, shadeFn)
        return true
    }
}
