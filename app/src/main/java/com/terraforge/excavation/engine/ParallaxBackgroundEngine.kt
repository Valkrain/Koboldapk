package com.terraforge.excavation.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.terraforge.excavation.model.BiomeId
import com.terraforge.excavation.model.TILE_SIZE
import com.terraforge.excavation.model.WORLD_WIDTH
import kotlin.math.*

/**
 * Multi-Layer 2D Pixel-Art Parallax Background Engine:
 * - Upscaled separate overworld layers (Sky/Clouds, Orbital Sun/Moon + Halo, Aurora Veil, Far Mountains, Mid Foothills)
 * - Locked to the world's Global Average Surface Horizon so layers scroll smoothly up, down, left, and right
 *   at distinct screen-calibrated parallax ratios as the player moves, climbs hills, or jumps
 * - Seamless zenith sky extension and stepped ground strata extension so black bars never appear
 * - Smooth cross-fade into a 3-layer 2D-scrolling Subterranean Cavern Parallax Backdrop underground
 *   (Far Vault Arches, Mid Pillars & Stratum Veins, Near Cavern Rock Ribs)
 */
object ParallaxBackgroundEngine {
    enum class ParallaxBiomeKey { GRASSLANDS, FOREST, DESERT, SNOW }

    enum class CavernThemeKey {
        STONE_CAVERN,
        CRYSTAL_GROTTOS,
        MYCELIAL_ABYSS,
        OBSIDIAN_UNDERWORLD
    }

    private data class CelestialMaskSpec(
        val cx: Int,
        val cy: Int,
        val radius: Int,
        val preserveAuroraColors: Set<Int>? = null
    )

    private data class BiomeTimeSpec(
        val skyPath: String,
        val farPath: String,
        val midPath: String,
        val celestialMask: CelestialMaskSpec,
        val glowCoreRgb: Triple<Int, Int, Int>,
        val glowOuterRgb: Triple<Int, Int, Int>,
        val glowIntensity: Float
    )

    private data class BiomeParallaxSpec(
        val day: BiomeTimeSpec,
        val twilight: BiomeTimeSpec
    )

    private data class ProcessedSkyBundle(
        val cleanSky: ImageBitmap,
        val celestial: ImageBitmap,
        val celestialWidth: Int,
        val celestialHeight: Int,
        val auroraVeil: ImageBitmap?,
        val topBandColor: Color,
        val bottomBandColor: Color
    )

    private data class ProcessedLayerBundle(
        val image: ImageBitmap,
        val bottomFillColor: Color,
        val midEarthColor: Color,
        val deepEarthColor: Color
    )

    private data class CavernParallaxBundle(
        val baseColor: Color,
        val farVault: ImageBitmap,
        val midPillars: ImageBitmap,
        val nearRibs: ImageBitmap
    )

    private val SNOW_AURORA_COLORS = setOf(0x38BDF8, 0x2C8C8C, 0x5EEAD4)

    private val SPECS: Map<ParallaxBiomeKey, BiomeParallaxSpec> = mapOf(
        ParallaxBiomeKey.GRASSLANDS to BiomeParallaxSpec(
            day = BiomeTimeSpec(
                skyPath = "procedural:grasslands_day_sky",
                farPath = "procedural:grasslands_day_far",
                midPath = "procedural:grasslands_day_mid",
                celestialMask = CelestialMaskSpec(210, 70, 34),
                glowCoreRgb = Triple(255, 248, 210),
                glowOuterRgb = Triple(253, 224, 130),
                glowIntensity = 0.78f
            ),
            twilight = BiomeTimeSpec(
                skyPath = "procedural:grasslands_twilight_sky",
                farPath = "procedural:grasslands_twilight_far",
                midPath = "procedural:grasslands_twilight_mid",
                celestialMask = CelestialMaskSpec(210, 70, 30),
                glowCoreRgb = Triple(236, 242, 255),
                glowOuterRgb = Triple(148, 163, 232),
                glowIntensity = 0.48f
            )
        ),
        ParallaxBiomeKey.FOREST to BiomeParallaxSpec(
            day = BiomeTimeSpec(
                skyPath = "aistudio/01_forest_day_sky_640x360_5b1fbdee.png",
                farPath = "aistudio/02_forest_day_far_640x360_c75957cc.png",
                midPath = "aistudio/03_forest_day_mid_640x360_0f7be0c1.png",
                celestialMask = CelestialMaskSpec(118, 68, 33),
                glowCoreRgb = Triple(255, 246, 200),
                glowOuterRgb = Triple(253, 224, 130),
                glowIntensity = 0.72f
            ),
            twilight = BiomeTimeSpec(
                skyPath = "aistudio/01_forest_twilight_sky_640x360_4012a2bf.png",
                farPath = "aistudio/02_forest_twilight_far_640x360_c53f74f9.png",
                midPath = "aistudio/03_forest_twilight_mid_640x360_f4f57db3.png",
                celestialMask = CelestialMaskSpec(118, 66, 31),
                glowCoreRgb = Triple(236, 238, 255),
                glowOuterRgb = Triple(148, 163, 232),
                glowIntensity = 0.46f
            )
        ),
        ParallaxBiomeKey.DESERT to BiomeParallaxSpec(
            day = BiomeTimeSpec(
                skyPath = "aistudio/01_desert_day_sky_640x360_cc50496c.png",
                farPath = "aistudio/02_desert_day_far_640x360_d4cc890c.png",
                midPath = "aistudio/03_desert_day_mid_640x360_9d4272c0.png",
                celestialMask = CelestialMaskSpec(320, 74, 39),
                glowCoreRgb = Triple(255, 244, 198),
                glowOuterRgb = Triple(251, 178, 92),
                glowIntensity = 0.85f
            ),
            twilight = BiomeTimeSpec(
                skyPath = "aistudio/01_desert_twilight_sky_640x360_d657a067.png",
                farPath = "aistudio/02_desert_twilight_far_640x360_340774da.png",
                midPath = "aistudio/03_desert_twilight_mid_640x360_f8edfd49.png",
                celestialMask = CelestialMaskSpec(320, 78, 33),
                glowCoreRgb = Triple(252, 224, 178),
                glowOuterRgb = Triple(204, 108, 120),
                glowIntensity = 0.48f
            )
        ),
        ParallaxBiomeKey.SNOW to BiomeParallaxSpec(
            day = BiomeTimeSpec(
                skyPath = "aistudio/01_snow_day_sky_640x360_854e2147.png",
                farPath = "aistudio/02_snow_day_far_640x360_527a3282.png",
                midPath = "aistudio/03_snow_day_mid_640x360_71925acc.png",
                celestialMask = CelestialMaskSpec(500, 66, 32),
                glowCoreRgb = Triple(255, 255, 255),
                glowOuterRgb = Triple(186, 230, 253),
                glowIntensity = 0.78f
            ),
            twilight = BiomeTimeSpec(
                skyPath = "aistudio/01_snow_twilight_sky_640x360_cb2ce7f6.png",
                farPath = "aistudio/02_snow_twilight_far_640x360_dce22104.png",
                midPath = "aistudio/03_snow_twilight_mid_640x360_739cf5b4.png",
                celestialMask = CelestialMaskSpec(500, 66, 30, SNOW_AURORA_COLORS),
                glowCoreRgb = Triple(232, 246, 255),
                glowOuterRgb = Triple(94, 212, 236),
                glowIntensity = 0.52f
            )
        )
    )

    private val skyCache = mutableMapOf<String, ProcessedSkyBundle?>()
    private val layerCache = mutableMapOf<String, ProcessedLayerBundle?>()
    private val cavernCache = mutableMapOf<CavernThemeKey, CavernParallaxBundle>()

    private val biomeWeights = mutableMapOf(
        ParallaxBiomeKey.GRASSLANDS to 1f,
        ParallaxBiomeKey.FOREST to 0f,
        ParallaxBiomeKey.DESERT to 0f,
        ParallaxBiomeKey.SNOW to 0f
    )
    private val cavernWeights = mutableMapOf(
        CavernThemeKey.STONE_CAVERN to 1f,
        CavernThemeKey.CRYSTAL_GROTTOS to 0f,
        CavernThemeKey.MYCELIAL_ABYSS to 0f,
        CavernThemeKey.OBSIDIAN_UNDERWORLD to 0f
    )
    private var lastOverworldBiome = ParallaxBiomeKey.GRASSLANDS
    private var globalHorizonSurfaceTileY: Float = 55f
    private var windAccumSec: Float = 0f

    /**
     * Computes the world's global average surface horizon elevation across all interior playable columns.
     */
    fun computeGlobalAverageSurfaceTileY(world: WorldBuffers): Float {
        if (world.width <= 2) return 55f
        var sum = 0L
        var count = 0
        for (tx in 1 until (world.width - 1)) {
            val sy = world.surfaceHeights[tx]
            if (sy > 0) {
                sum += sy
                count++
            }
        }
        return if (count > 0) (sum.toFloat() / count.toFloat()) else 55f
    }

    fun resetTransitionState(initialBiome: BiomeId, surfaceTileY: Int) {
        resetTransitionState(initialBiome, surfaceTileY.toFloat())
    }

    fun resetTransitionState(initialBiome: BiomeId, globalSurfaceTileY: Float) {
        val mapped = mapBiomeId(initialBiome) ?: ParallaxBiomeKey.GRASSLANDS
        lastOverworldBiome = mapped
        for (k in ParallaxBiomeKey.entries) {
            biomeWeights[k] = if (k == mapped) 1f else 0f
        }
        val cavTarget = mapCavernTheme(initialBiome, 0f)
        for (ck in CavernThemeKey.entries) {
            cavernWeights[ck] = if (ck == cavTarget) 1f else 0f
        }
        globalHorizonSurfaceTileY = globalSurfaceTileY.coerceIn(16f, 240f)
        windAccumSec = 0f
    }

    /**
     * Preloads and caches overworld day/night skies, mountain/hill layers, and subterranean cavern layers
     * on a background thread so entering gameplay never stalls the UI RenderThread.
     */
    fun prewarmAssets(context: Context, activeBiome: BiomeId = BiomeId.GRASSLANDS) {
        val primaryKey = mapBiomeId(activeBiome) ?: ParallaxBiomeKey.GRASSLANDS
        val orderedBiomes = listOf(primaryKey) + ParallaxBiomeKey.entries.filter { it != primaryKey }
        for (biomeKey in orderedBiomes) {
            val spec = SPECS[biomeKey] ?: continue
            getOrBuildSky(context, spec.day)
            getOrBuildSky(context, spec.twilight)
            getOrBuildLayer(context, spec.day.farPath)
            getOrBuildLayer(context, spec.twilight.farPath)
            getOrBuildLayer(context, spec.day.midPath)
            getOrBuildLayer(context, spec.twilight.midPath)
        }
        getOrBuildCavernTheme(CavernThemeKey.STONE_CAVERN)
    }

    private fun mapBiomeId(biome: BiomeId): ParallaxBiomeKey? = when (biome) {
        BiomeId.GRASSLANDS -> ParallaxBiomeKey.GRASSLANDS
        BiomeId.VERDANT_FRONTIER -> ParallaxBiomeKey.FOREST
        BiomeId.SCORCHED_DUNES -> ParallaxBiomeKey.DESERT
        BiomeId.FROSTPEAK_TUNDRA -> ParallaxBiomeKey.SNOW
        else -> null
    }

    private fun mapCavernTheme(biome: BiomeId, depthBelowHorizonTiles: Float): CavernThemeKey = when (biome) {
        BiomeId.OBSIDIAN_UNDERWORLD -> CavernThemeKey.OBSIDIAN_UNDERWORLD
        BiomeId.MYCELIAL_ABYSS -> CavernThemeKey.MYCELIAL_ABYSS
        BiomeId.CRYSTAL_GROTTOS -> CavernThemeKey.CRYSTAL_GROTTOS
        else -> when {
            depthBelowHorizonTiles > 175f -> CavernThemeKey.OBSIDIAN_UNDERWORLD
            depthBelowHorizonTiles > 105f -> CavernThemeKey.MYCELIAL_ABYSS
            depthBelowHorizonTiles > 42f -> CavernThemeKey.CRYSTAL_GROTTOS
            else -> CavernThemeKey.STONE_CAVERN
        }
    }

    private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = clamp01((x - edge0) / (edge1 - edge0))
        return t * t * (3f - 2f * t)
    }

    private fun rgbIntToColor(rgb: Int): Color {
        val r = (rgb ushr 16) and 0xFF
        val g = (rgb ushr 8) and 0xFF
        val b = rgb and 0xFF
        return Color(red = r, green = g, blue = b, alpha = 255)
    }

    private fun scaleColorBrightness(c: Color, factor: Float): Color {
        return Color(
            red = (c.red * factor).coerceIn(0f, 1f),
            green = (c.green * factor).coerceIn(0f, 1f),
            blue = (c.blue * factor).coerceIn(0f, 1f),
            alpha = 1f
        )
    }

    private fun getOrBuildSky(context: Context, spec: BiomeTimeSpec): ProcessedSkyBundle? {
        if (skyCache.containsKey(spec.skyPath)) return skyCache[spec.skyPath]
        val isNight = !spec.skyPath.contains("_day_")
        val isProcedural = spec.skyPath.startsWith("procedural:")
        val srcBmp = if (isProcedural) {
            generateGrasslandsBitmap(spec.skyPath)
        } else {
            AssetSpriteManager.loadBitmap(context, spec.skyPath)
        }
        val processed = srcBmp?.let { processSkyBitmap(it, spec, isNight = isNight, isProcedural = isProcedural) }
        skyCache[spec.skyPath] = processed
        return processed
    }

    private fun getOrBuildLayer(context: Context, path: String): ProcessedLayerBundle? {
        if (layerCache.containsKey(path)) return layerCache[path]
        val isNight = !path.contains("_day_")
        val isProcedural = path.startsWith("procedural:")
        val rawBmp = if (isProcedural) {
            generateGrasslandsBitmap(path)
        } else {
            AssetSpriteManager.loadBitmap(context, path)
        }
        val srcBmp = if (rawBmp != null && isNight && !isProcedural) {
            applyNocturnalNightGradeToTerrainBitmap(rawBmp)
        } else {
            rawBmp
        }
        val processed = srcBmp?.let {
            val baseCol = sampleBottomColor(it)
            ProcessedLayerBundle(
                image = it.asImageBitmap(),
                bottomFillColor = baseCol,
                midEarthColor = scaleColorBrightness(baseCol, 0.82f),
                deepEarthColor = scaleColorBrightness(baseCol, 0.66f)
            )
        }
        layerCache[path] = processed
        return processed
    }

    /**
     * Transforms asset-based twilight mountain and hill layers (Forest, Desert, Snow) into distinct
     * nocturnal moonlit Night parallax layers while preserving crisp #14181F pixel-art outlines.
     */
    private fun applyNocturnalNightGradeToTerrainBitmap(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val argb = pixels[i]
            val a = (argb ushr 24) and 0xFF
            if (a < 16) continue
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            // Preserve crisp #14181F dark pixel-art outlines
            if (r <= 26 && g <= 30 && b <= 38) continue
            val lum = (r * 0.28f + g * 0.52f + b * 0.20f)
            val nr = (r * 0.26f + lum * 0.08f + 6f).roundToInt().coerceIn(8, 155)
            val ng = (g * 0.34f + lum * 0.12f + 10f).roundToInt().coerceIn(12, 175)
            val nb = (b * 0.50f + lum * 0.22f + 22f).roundToInt().coerceIn(22, 215)
            pixels[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun getOrBuildCavernTheme(theme: CavernThemeKey): CavernParallaxBundle {
        cavernCache[theme]?.let { return it }
        val built = generateCavernParallaxBundle(theme)
        cavernCache[theme] = built
        return built
    }

    /**
     * Generates a 3-layer 2D-tileable 320x180 pixel-art subterranean cavern parallax backdrop
     * matching the unified #14181F outline and 4-stop color ramp aesthetic.
     */
    private fun generateCavernParallaxBundle(theme: CavernThemeKey): CavernParallaxBundle {
        val w = 320
        val h = 180
        val outline = 0xFF14181F.toInt()

        val pal = when (theme) {
            CavernThemeKey.STONE_CAVERN -> intArrayOf(
                0xFF12161F.toInt(),
                0xFF1A202C.toInt(),
                0xFF252F3F.toInt(),
                0xFF334155.toInt(),
                0xFF38BDF8.toInt(),
                0xFFBAE6FD.toInt()
            )
            CavernThemeKey.CRYSTAL_GROTTOS -> intArrayOf(
                0xFF111526.toInt(),
                0xFF1B223C.toInt(),
                0xFF283257.toInt(),
                0xFF3B497A.toInt(),
                0xFFC084FC.toInt(),
                0xFF38BDF8.toInt()
            )
            CavernThemeKey.MYCELIAL_ABYSS -> intArrayOf(
                0xFF0E1329.toInt(),
                0xFF151C3D.toInt(),
                0xFF1F2956.toInt(),
                0xFF2E3C78.toInt(),
                0xFF2DD4BF.toInt(),
                0xFFE879F9.toInt()
            )
            CavernThemeKey.OBSIDIAN_UNDERWORLD -> intArrayOf(
                0xFF160D10.toInt(),
                0xFF241419.toInt(),
                0xFF361D24.toInt(),
                0xFF4D2831.toInt(),
                0xFFF97316.toInt(),
                0xFFFDE047.toInt()
            )
        }
        val baseRgb = pal[0]
        val vaultDark = pal[1]
        val vaultMid = pal[2]
        val vaultLight = pal[3]
        val veinPrimary = pal[4]
        val veinAccent = pal[5]

        val kX = (PI * 2.0 / w).toFloat()
        val kY = (PI * 2.0 / h).toFloat()

        // 1. Cavern Layer 01: Far Vault Masonry & Recessed Stone Archways (100% opaque 2D-seamless)
        val farBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val farCanvas = AndroidCanvas(farBmp)
        val paint = Paint().apply { isAntiAlias = false }
        fun rect(c: AndroidCanvas, x: Int, y: Int, rw: Int, rh: Int, col: Int) {
            paint.color = col
            c.drawRect(x.toFloat(), y.toFloat(), (x + rw).toFloat(), (y + rh).toFloat(), paint)
        }

        rect(farCanvas, 0, 0, w, h, baseRgb)
        var py = 0
        while (py < h) {
            var px = 0
            while (px < w) {
                val wave = sin(px * kX * 2f + py * kY) + cos(px * kX * 3f - py * kY * 2f) * 0.6f
                val brickRow = (py / 18)
                val brickOffset = if (brickRow % 2 == 0) 0 else 20
                val isMortarY = (py % 18) == 0
                val isMortarX = ((px + brickOffset) % 40) == 0
                val col = when {
                    isMortarY || isMortarX -> outline
                    wave > 0.65f -> vaultMid
                    wave > -0.25f -> vaultDark
                    else -> baseRgb
                }
                rect(farCanvas, px, py, 2, 2, col)
                px += 2
            }
            py += 2
        }

        // Recessed cathedral cavern arches across Far Vault
        for (archIdx in 0 until 4) {
            val archCenterX = archIdx * 80 + 40
            for (dx in -28..28 step 2) {
                val archH = (sqrt(max(0f, 1f - (dx / 28f).pow(2))) * 54f).roundToInt() and 1.inv()
                val wx = ((archCenterX + dx) % w + w) % w
                rect(farCanvas, wx, 24, 2, archH, baseRgb)
                rect(farCanvas, wx, 22, 2, 2, outline)
                rect(farCanvas, wx, 24 + archH, 2, 2, vaultLight)
            }
        }

        // 2. Cavern Layer 02: Mid-Depth Rock Buttresses, Stalactite Columns & Glowing Veins
        val midBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val midCanvas = AndroidCanvas(midBmp)
        for (colIdx in 0 until 5) {
            val cx = colIdx * 64 + 26
            val baseHalfW = 10 + (colIdx % 2) * 4
            var y = 0
            while (y < h) {
                val pinch = sin(y * kY) // hourglass column profile (wide at top & bottom, narrow in middle)
                val halfW = max(6, ((baseHalfW * (1.15f - 0.52f * pinch)).roundToInt() / 2) * 2)
                for (dx in -halfW - 2..halfW + 2 step 2) {
                    val wx = ((cx + dx) % w + w) % w
                    val col = when {
                        abs(dx) >= halfW -> outline
                        dx < -halfW / 3 -> vaultLight
                        dx <= halfW / 3 -> vaultMid
                        else -> vaultDark
                    }
                    rect(midCanvas, wx, y, 2, 2, col)
                }
                // Embedded glowing crystal / fungal / magma veins inside the pillar
                val hash = ((colIdx * 97 + y * 31) and 0x7FFFFFFF)
                if (hash % 11 == 0) {
                    val vx = ((cx + ((hash % 7) - 3) * 2) % w + w) % w
                    val vCol = if (hash % 2 == 0) veinPrimary else veinAccent
                    rect(midCanvas, vx, y, 2, 4, vCol)
                }
                y += 2
            }
        }

        // Horizontal rock bridge bands connecting mid pillars so vertical tiling is seamless
        var bx = 0
        while (bx < w) {
            val bridgeY = (((88f + sin(bx * kX * 2f) * 10f) / 2f).roundToInt()) * 2
            rect(midCanvas, bx, bridgeY - 2, 2, 2, outline)
            rect(midCanvas, bx, bridgeY, 2, 4, vaultLight)
            rect(midCanvas, bx, bridgeY + 4, 2, 8, vaultMid)
            rect(midCanvas, bx, bridgeY + 12, 2, 4, vaultDark)
            rect(midCanvas, bx, bridgeY + 16, 2, 2, outline)
            if ((bx / 2) % 9 == 0) {
                rect(midCanvas, bx, bridgeY + 4, 2, 2, veinPrimary)
            }
            bx += 2
        }

        // 3. Cavern Layer 03: Near Silhouetted Rock Ribs, Stalactites & Stalagmites
        val nearBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val nearCanvas = AndroidCanvas(nearBmp)
        var nx = 0
        while (nx < w) {
            // Hanging top stalactite teeth & bottom stalagmite teeth that meet seamlessly on Y wrap
            val topTooth = (((18f + sin(nx * kX * 3f + 0.4f) * 10f + cos(nx * kX * 7f) * 6f) / 2f).roundToInt()).coerceAtLeast(6) * 2
            val botTooth = (((18f + cos(nx * kX * 3f + 1.7f) * 10f + sin(nx * kX * 6f) * 6f) / 2f).roundToInt()).coerceAtLeast(6) * 2

            rect(nearCanvas, nx, 0, 2, topTooth - 2, vaultDark)
            rect(nearCanvas, nx, topTooth - 4, 2, 2, vaultMid)
            rect(nearCanvas, nx, topTooth - 2, 2, 2, outline)

            rect(nearCanvas, nx, h - botTooth, 2, 2, outline)
            rect(nearCanvas, nx, h - botTooth + 2, 2, 2, vaultLight)
            rect(nearCanvas, nx, h - botTooth + 4, 2, botTooth - 4, vaultDark)

            if ((nx / 2) % 17 == 0) {
                rect(nearCanvas, nx, topTooth - 6, 2, 2, veinAccent)
                rect(nearCanvas, nx, h - botTooth + 4, 2, 2, veinPrimary)
            }
            nx += 2
        }

        // Foreground vertical rib Buttresses every 160px
        for (ribIdx in 0 until 2) {
            val rx = ribIdx * 160 + 76
            var ry = 0
            while (ry < h) {
                val ribHalf = 6 + (((sin(ry * kY * 2f) * 3f).roundToInt()))
                for (dx in -ribHalf - 2..ribHalf + 2 step 2) {
                    val wx = ((rx + dx) % w + w) % w
                    val col = when {
                        abs(dx) >= ribHalf -> outline
                        dx < 0 -> vaultMid
                        else -> vaultDark
                    }
                    rect(nearCanvas, wx, ry, 2, 2, col)
                }
                ry += 2
            }
        }

        return CavernParallaxBundle(
            baseColor = rgbIntToColor(baseRgb),
            farVault = farBmp.asImageBitmap(),
            midPillars = midBmp.asImageBitmap(),
            nearRibs = nearBmp.asImageBitmap()
        )
    }

    private fun generateGrasslandsBitmap(key: String): Bitmap {
        val w = 640
        val h = 360
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        val paint = Paint().apply { isAntiAlias = false }
        val isDay = key.contains("_day_")

        fun rect(x: Int, y: Int, rw: Int, rh: Int, argb: Int) {
            paint.color = argb
            canvas.drawRect(x.toFloat(), y.toFloat(), (x + rw).toFloat(), (y + rh).toFloat(), paint)
        }

        if (key.endsWith("_sky")) {
            val bands = if (isDay) {
                listOf(
                    74 to 0xFF2D88CF.toInt(),
                    148 to 0xFF43A0E0.toInt(),
                    222 to 0xFF63B8ED.toInt(),
                    292 to 0xFF8CD1F6.toInt(),
                    360 to 0xFFBBE6FC.toInt()
                )
            } else {
                listOf(
                    76 to 0xFF070C1E.toInt(),
                    152 to 0xFF0D1734.toInt(),
                    226 to 0xFF15244D.toInt(),
                    294 to 0xFF1E3264.toInt(),
                    360 to 0xFF29417A.toInt()
                )
            }
            var yStart = 0
            for ((yEnd, col) in bands) {
                rect(0, yStart, w, yEnd - yStart, col)
                yStart = yEnd
            }

            if (!isDay) {
                for (i in 0 until 96) {
                    val sx = ((i * 197 + 43) % 318) * 2
                    val sy = ((i * 89 + 17) % 116) * 2
                    if (hypot((sx - 210).toFloat(), (sy - 70).toFloat()) < 42f) continue
                    val starCol = when {
                        i % 5 == 0 -> 0xFFFFFFFF.toInt()
                        i % 2 == 0 -> 0xFFDBEAFE.toInt()
                        else -> 0xFF7DD3FC.toInt()
                    }
                    rect(sx, sy, 2, 2, starCol)
                }
            }

            fun drawCloud(cx: Int, cy: Int, hw: Int, ph: Int, topC: Int, midC: Int, shC: Int) {
                var dx = -hw
                while (dx <= hw) {
                    val nx = dx.toFloat() / hw
                    val lobeA = sqrt(max(0f, 1f - nx * nx))
                    val nb = (dx - hw * 0.35f) / (hw * 0.5f)
                    val lobeB = sqrt(max(0f, 1f - nb * nb)) * 0.72f
                    val nc = (dx + hw * 0.42f) / (hw * 0.44f)
                    val lobeC = sqrt(max(0f, 1f - nc * nc)) * 0.65f
                    val hPx = max(2, (max(lobeA, max(lobeB, lobeC)) * ph).roundToInt() and 1.inv())
                    val wrapX = ((cx + dx) % w + w) % w
                    rect(wrapX, cy - 4, 2, 4, shC)
                    if (hPx > 4) {
                        rect(wrapX, cy - hPx + 4, 2, max(2, hPx - 8), midC)
                        rect(wrapX, cy - hPx, 2, 4, topC)
                    }
                    dx += 2
                }
            }

            if (isDay) {
                drawCloud(88, 132, 56, 24, 0xFFFFFFFF.toInt(), 0xFFECF6FF.toInt(), 0xFFCEE6FA.toInt())
                drawCloud(342, 108, 48, 20, 0xFFFFFFFF.toInt(), 0xFFECF6FF.toInt(), 0xFFCEE6FA.toInt())
                drawCloud(518, 148, 64, 26, 0xFFFFFFFF.toInt(), 0xFFECF6FF.toInt(), 0xFFCEE6FA.toInt())
                drawCloud(214, 186, 44, 18, 0xFFF5FBFF.toInt(), 0xFFE2F1FD.toInt(), 0xFFC6E2F9.toInt())
            } else {
                drawCloud(92, 138, 54, 20, 0xFF2B3E6E.toInt(), 0xFF1F2E56.toInt(), 0xFF141F3D.toInt())
                drawCloud(356, 112, 46, 18, 0xFF273966.toInt(), 0xFF1C2A4F.toInt(), 0xFF121C38.toInt())
                drawCloud(526, 152, 60, 22, 0xFF304475.toInt(), 0xFF22335C.toInt(), 0xFF162242.toInt())
            }

            val celCx = 210
            val celCy = 70
            if (isDay) {
                var py = celCy - 30
                while (py <= celCy + 30) {
                    var px = celCx - 30
                    while (px <= celCx + 30) {
                        val d = hypot((px - celCx).toFloat(), (py - celCy).toFloat())
                        if (d <= 28f) {
                            val c = when {
                                d <= 16f -> 0xFFFFFBE0.toInt()
                                d <= 22f -> 0xFFFDE047.toInt()
                                else -> 0xFFFBBF24.toInt()
                            }
                            rect(px, py, 2, 2, c)
                        }
                        px += 2
                    }
                    py += 2
                }
            } else {
                var py = celCy - 26
                while (py <= celCy + 26) {
                    var px = celCx - 26
                    while (px <= celCx + 26) {
                        val d = hypot((px - celCx).toFloat(), (py - celCy).toFloat())
                        val sd = hypot((px - (celCx + 7)).toFloat(), (py - (celCy - 4)).toFloat())
                        if (d <= 22f) {
                            val c = when {
                                d <= 17f && sd > 15f -> 0xFFF0F6FF.toInt()
                                d <= 17f -> 0xFF182447.toInt()
                                else -> 0xFF253966.toInt()
                            }
                            rect(px, py, 2, 2, c)
                        }
                        px += 2
                    }
                    py += 2
                }
            }
            return bmp
        }

        val k1 = (PI * 2.0 / w).toFloat()
        if (key.endsWith("_far")) {
            val outline = 0xFF14181F.toInt()
            val ridgeHi = (if (isDay) 0xFF6FB59B else 0xFF2E4966).toInt()
            val ridgeUp = (if (isDay) 0xFF51967D else 0xFF20354D).toInt()
            val ridgeLo = (if (isDay) 0xFF3D7A66 else 0xFF152438).toInt()
            val hillHi = (if (isDay) 0xFF478C72 else 0xFF223952).toInt()
            val hillBody = (if (isDay) 0xFF346E5A else 0xFF16263A).toInt()
            val hillDeep = (if (isDay) 0xFF27594A else 0xFF0E1A2A).toInt()

            var px = 0
            while (px < w) {
                val backY = (((178f + sin(px * k1 * 2f + 0.5f) * 22f + sin(px * k1 * 3f + 1.9f) * 12f + cos(px * k1 * 5f) * 5f) / 2f).roundToInt()) * 2
                rect(px, backY - 2, 2, 2, outline)
                rect(px, backY, 2, 4, ridgeHi)
                rect(px, backY + 4, 2, 32, ridgeUp)
                rect(px, backY + 36, 2, h - (backY + 36), ridgeLo)

                val frontY = (((206f + sin(px * k1 * 2f + 2.7f) * 16f + cos(px * k1 * 4f + 0.8f) * 10f) / 2f).roundToInt()) * 2
                rect(px, frontY - 2, 2, 2, outline)
                rect(px, frontY, 2, 4, hillHi)
                rect(px, frontY + 4, 2, 38, hillBody)
                rect(px, frontY + 42, 2, h - (frontY + 42), hillDeep)
                px += 2
            }
            return bmp
        }

        // Layer 03: Rolling wildflower meadow hills
        val outline = 0xFF14181F.toInt()
        val turfRim = (if (isDay) 0xFF4ADE80 else 0xFF255947).toInt()
        val meadowTop = (if (isDay) 0xFF22C55E else 0xFF1A4236).toInt()
        val meadowMid = (if (isDay) 0xFF16A34A else 0xFF123029).toInt()
        val meadowLow = (if (isDay) 0xFF15803D else 0xFF0C221E).toInt()
        val meadowBase = (if (isDay) 0xFF14532D else 0xFF071614).toInt()
        val flowerColors = if (isDay) {
            intArrayOf(0xFFF43F5E.toInt(), 0xFFFACC15.toInt(), 0xFF60A5FA.toInt(), 0xFFC084FC.toInt(), 0xFFFFFBEB.toInt())
        } else {
            intArrayOf(0xFF881337.toInt(), 0xFFA16207.toInt(), 0xFF2563EB.toInt(), 0xFF6B21A8.toInt(), 0xFF94A3B8.toInt())
        }

        var px = 0
        while (px < w) {
            val hillY = (((238f + sin(px * k1 * 2f + 1.1f) * 18f + cos(px * k1 * 3f + 2.2f) * 10f + sin(px * k1 * 6f) * 4f) / 2f).roundToInt()) * 2
            rect(px, hillY - 2, 2, 2, outline)
            rect(px, hillY, 2, 4, turfRim)
            rect(px, hillY + 4, 2, 18, meadowTop)
            rect(px, hillY + 22, 2, 28, meadowMid)
            rect(px, hillY + 50, 2, 34, meadowLow)
            rect(px, hillY + 84, 2, h - (hillY + 84), meadowBase)

            val foreY = (((272f + sin(px * k1 * 3f + 0.2f) * 12f + cos(px * k1 * 5f + 1.4f) * 6f) / 2f).roundToInt()) * 2
            rect(px, foreY - 2, 2, 2, outline)
            rect(px, foreY, 2, 2, meadowTop)
            rect(px, foreY + 2, 2, 20, meadowMid)
            rect(px, foreY + 22, 2, 28, meadowLow)
            rect(px, foreY + 50, 2, h - (foreY + 50), meadowBase)

            val h1 = ((px * 73 + 19).toLong() * 2654435761L and 0xFFFFFFFFL).toInt()
            val hu = h1 and 0x7FFFFFFF
            if (hu % 11 == 0) {
                val fy = hillY + 6 + ((hu ushr 4) % 14) * 2
                rect(px, fy, 2, 2, flowerColors[(hu ushr 8) % flowerColors.size])
            }
            if (hu % 13 == 0) {
                val fy2 = foreY + 4 + ((hu ushr 6) % 10) * 2
                rect(px, fy2, 2, 2, flowerColors[(hu ushr 10) % flowerColors.size])
            }
            px += 2
        }
        return bmp
    }

    private fun processSkyBitmap(
        srcBmp: Bitmap,
        spec: BiomeTimeSpec,
        isNight: Boolean = false,
        isProcedural: Boolean = false
    ): ProcessedSkyBundle {
        val w = srcBmp.width
        val h = srcBmp.height
        val pixels = IntArray(w * h)
        srcBmp.getPixels(pixels, 0, w, 0, 0, w, h)

        val mask = spec.celestialMask
        val auroraSet = mask.preserveAuroraColors
        val bandRgb = IntArray(h)
        val rowKeys = IntArray(32)
        val rowCounts = IntArray(32)

        for (y in 0 until h) {
            var uniqueCount = 0
            var bestKey = 0
            var bestCount = -1
            val rowOff = y * w
            var x = 0
            while (x < w) {
                if (abs(x - mask.cx) > mask.radius + 4 || abs(y - mask.cy) > mask.radius + 4) {
                    val rgb = pixels[rowOff + x] and 0xFFFFFF
                    if (auroraSet == null || !auroraSet.contains(rgb)) {
                        var matchIdx = -1
                        for (k in 0 until uniqueCount) {
                            if (rowKeys[k] == rgb) {
                                matchIdx = k
                                break
                            }
                        }
                        val next = if (matchIdx >= 0) {
                            val c = rowCounts[matchIdx] + 1
                            rowCounts[matchIdx] = c
                            c
                        } else if (uniqueCount < rowKeys.size) {
                            rowKeys[uniqueCount] = rgb
                            rowCounts[uniqueCount] = 1
                            uniqueCount++
                            1
                        } else {
                            1
                        }
                        if (next > bestCount) {
                            bestCount = next
                            bestKey = rgb
                        }
                    }
                }
                x += 4
            }
            bandRgb[y] = bestKey
        }

        val spriteSize = mask.radius * 2 + 4
        val celPixels = IntArray(spriteSize * spriteSize)
        val half = spriteSize / 2
        val rSq = mask.radius * mask.radius

        val minY = max(0, mask.cy - mask.radius)
        val maxY = min(h - 1, mask.cy + mask.radius)
        val minX = max(0, mask.cx - mask.radius)
        val maxX = min(w - 1, mask.cx + mask.radius)

        for (y in minY..maxY) {
            val dy = y - mask.cy
            val brgb = bandRgb[y]
            val br = (brgb ushr 16) and 0xFF
            val bg = (brgb ushr 8) and 0xFF
            val bb = brgb and 0xFF
            for (x in minX..maxX) {
                val dx = x - mask.cx
                if (dx * dx + dy * dy > rSq) continue
                val idx = y * w + x
                val rgb = pixels[idx] and 0xFFFFFF
                if (auroraSet != null && auroraSet.contains(rgb)) continue
                val r = (rgb ushr 16) and 0xFF
                val g = (rgb ushr 8) and 0xFF
                val b = rgb and 0xFF
                if (abs(r - br) + abs(g - bg) + abs(b - bb) > 10) {
                    val sx = dx + half
                    val sy = dy + half
                    if (sx in 0 until spriteSize && sy in 0 until spriteSize) {
                        celPixels[sy * spriteSize + sx] = (0xFF shl 24) or rgb
                    }
                    pixels[idx] = (0xFF shl 24) or brgb
                }
            }
        }

        val celBmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        if (auroraSet != null) {
            val cCanvas = AndroidCanvas(celBmp)
            val cPaint = Paint().apply { isAntiAlias = false }
            var py = 0
            while (py < spriteSize) {
                var px = 0
                while (px < spriteSize) {
                    val dx = px + 1f - half
                    val dy = py + 1f - half
                    val dist = hypot(dx, dy)
                    if (dist <= 23f) {
                        val sDist = hypot(dx - 7f, dy + 4f)
                        cPaint.color = when {
                            dist <= 17f && sDist > 15f -> 0xFFF0F6FF.toInt()
                            dist <= 17f -> 0xFF182447.toInt()
                            else -> 0xFF253966.toInt()
                        }
                        cCanvas.drawRect(px.toFloat(), py.toFloat(), (px + 2).toFloat(), (py + 2).toFloat(), cPaint)
                    }
                    px += 2
                }
                py += 2
            }
        } else {
            celBmp.setPixels(celPixels, 0, spriteSize, 0, 0, spriteSize, spriteSize)
        }

        var auroraVeilImg: ImageBitmap? = null
        if (auroraSet != null) {
            val aPixels = IntArray(w * h)
            val maxAy = min(h, 150)
            for (y in 0 until maxAy) {
                val brgb = bandRgb[y]
                val rowOff = y * w
                for (x in 0 until w) {
                    val rgb = pixels[rowOff + x] and 0xFFFFFF
                    if (auroraSet.contains(rgb)) {
                        aPixels[rowOff + x] = (235 shl 24) or rgb
                        pixels[rowOff + x] = (0xFF shl 24) or brgb
                    }
                }
            }
            val aBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            aBmp.setPixels(aPixels, 0, w, 0, 0, w, h)
            auroraVeilImg = aBmp.asImageBitmap()
        }

        // Convert asset-based twilight sky layers into deep nocturnal starry night skies
        if (isNight && !isProcedural) {
            fun gradeNightSkyRgb(rgb: Int): Int {
                val r = (rgb ushr 16) and 0xFF
                val g = (rgb ushr 8) and 0xFF
                val b = rgb and 0xFF
                // Preserve bright star pinpoints
                if (r > 210 && g > 210 && b > 218) return rgb
                val lum = (r * 0.25f + g * 0.45f + b * 0.30f)
                val nr = (r * 0.22f + lum * 0.06f + 6f).roundToInt().coerceIn(6, 130)
                val ng = (g * 0.28f + lum * 0.10f + 12f).roundToInt().coerceIn(10, 150)
                val nb = (b * 0.48f + lum * 0.18f + 26f).roundToInt().coerceIn(24, 195)
                return (nr shl 16) or (ng shl 8) or nb
            }
            for (y in 0 until h) {
                bandRgb[y] = gradeNightSkyRgb(bandRgb[y])
                val rowOff = y * w
                for (x in 0 until w) {
                    val rgb = pixels[rowOff + x] and 0xFFFFFF
                    pixels[rowOff + x] = (0xFF shl 24) or gradeNightSkyRgb(rgb)
                }
            }
            // Add crisp 2x2 pixel-art starfield across the upper nocturnal sky bands
            for (i in 0 until 78) {
                val sx = ((i * 193 + 37) % (w / 2 - 2)) * 2
                val sy = ((i * 83 + 11) % 98) * 2
                val starCol = when {
                    i % 4 == 0 -> (0xFF shl 24) or 0xFFF8FAFC.toInt()
                    i % 2 == 0 -> (0xFF shl 24) or 0xFFBFDBFE.toInt()
                    else -> (0xFF shl 24) or 0xFF7DD3FC.toInt()
                }
                for (dy in 0..1) {
                    val py = sy + dy
                    if (py >= h) continue
                    for (dx in 0..1) {
                        val px = sx + dx
                        if (px < w) {
                            pixels[py * w + px] = starCol
                        }
                    }
                }
            }
        }

        val cleanBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        cleanBmp.setPixels(pixels, 0, w, 0, 0, w, h)

        val topRgb = bandRgb[min(4, h - 1)]
        val botRgb = bandRgb[max(0, h - 6)]

        return ProcessedSkyBundle(
            cleanSky = cleanBmp.asImageBitmap(),
            celestial = celBmp.asImageBitmap(),
            celestialWidth = spriteSize,
            celestialHeight = spriteSize,
            auroraVeil = auroraVeilImg,
            topBandColor = rgbIntToColor(topRgb),
            bottomBandColor = rgbIntToColor(botRgb)
        )
    }

    private fun sampleBottomColor(bmp: Bitmap): Color {
        val w = bmp.width
        val h = bmp.height
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0
        for (y in max(0, h - 12) until h) {
            var x = 0
            while (x < w) {
                val argb = bmp.getPixel(x, y)
                if (((argb ushr 24) and 0xFF) > 200) {
                    rSum += (argb ushr 16) and 0xFF
                    gSum += (argb ushr 8) and 0xFF
                    bSum += argb and 0xFF
                    count++
                }
                x += 8
            }
        }
        if (count == 0) return Color(0xFF14532D)
        return Color(
            red = (rSum / count).toInt().coerceIn(0, 255),
            green = (gSum / count).toInt().coerceIn(0, 255),
            blue = (bSum / count).toInt().coerceIn(0, 255),
            alpha = 255
        )
    }

    fun DrawScope.renderParallaxBackdrop(
        context: Context,
        cameraCenterX: Float,
        cameraCenterY: Float,
        worldTime: Float,
        activeBiome: BiomeId,
        localSurfaceTileY: Int,
        dtMs: Float,
        renderScale: Float = 3.63f,
        globalSurfaceTileY: Float = globalHorizonSurfaceTileY,
        worldWidthTiles: Int = WORLD_WIDTH
    ) {
        val cw = size.width
        val ch = size.height
        if (cw <= 0f || ch <= 0f) return

        val clampedDtMs = dtMs.coerceIn(1f, 64f)
        windAccumSec = (windAccumSec + clampedDtMs * 0.001f) % 36000f

        // 1. Update Overworld Biome blend weights
        val overworldTarget = mapBiomeId(activeBiome)
        if (overworldTarget != null) {
            lastOverworldBiome = overworldTarget
        }
        val targetBiome = lastOverworldBiome
        val biomeRate = (1f - exp(-clampedDtMs * 0.0038f)).coerceIn(0f, 1f)
        var weightSum = 0f
        for (k in ParallaxBiomeKey.entries) {
            val target = if (k == targetBiome) 1f else 0f
            var next = (biomeWeights[k] ?: 0f) + (target - (biomeWeights[k] ?: 0f)) * biomeRate
            if (next < 0.002f) next = 0f
            biomeWeights[k] = next
            weightSum += next
        }
        if (weightSum > 0f) {
            for (k in ParallaxBiomeKey.entries) {
                biomeWeights[k] = (biomeWeights[k] ?: 0f) / weightSum
            }
        }

        // 2. Fixed Global Average Surface Horizon Anchor (never moves up/down with local hill columns!)
        if (globalSurfaceTileY > 1f) {
            globalHorizonSurfaceTileY = globalSurfaceTileY
        }
        val horizonWorldY = globalHorizonSurfaceTileY * TILE_SIZE
        val worldCenterX = (worldWidthTiles * TILE_SIZE) * 0.5f

        // Screen-calibrated 2D camera displacement from the fixed world horizon anchor
        val effectiveScale = renderScale.coerceIn(1.5f, 8.0f)
        val camScreenDx = (cameraCenterX - worldCenterX) * effectiveScale
        val camScreenDy = (cameraCenterY - horizonWorldY) * effectiveScale

        // Depth below local terrain surface drives smooth Overworld <-> Subterranean Cavern cross-fade
        // (Never fade in the dark cavern backdrop while the player is at or above the local surface, even in low valleys)
        val depthBelowHorizonTiles = (cameraCenterY - horizonWorldY) / TILE_SIZE
        val depthBelowLocalTiles = (cameraCenterY - localSurfaceTileY * TILE_SIZE) / TILE_SIZE
        val effectiveUndergroundTiles = max(0f, depthBelowLocalTiles)

        val cavernMix = smoothstep(3.5f, 16.5f, effectiveUndergroundTiles)
        val overworldMix = 1f - cavernMix

        // Update Cavern Theme weights smoothly
        val targetCavernTheme = mapCavernTheme(activeBiome, depthBelowHorizonTiles)
        var cavSum = 0f
        for (ck in CavernThemeKey.entries) {
            val target = if (ck == targetCavernTheme) 1f else 0f
            var next = (cavernWeights[ck] ?: 0f) + (target - (cavernWeights[ck] ?: 0f)) * biomeRate
            if (next < 0.002f) next = 0f
            cavernWeights[ck] = next
            cavSum += next
        }
        if (cavSum > 0f) {
            for (ck in CavernThemeKey.entries) {
                cavernWeights[ck] = (cavernWeights[ck] ?: 0f) / cavSum
            }
        }

        // =========================================================================
        // A. OVERWORLD MULTI-LAYER 2D PARALLAX STACK
        // =========================================================================
        if (overworldMix > 0.003f) {
            val normTime = ((worldTime % 1f) + 1f) % 1f
            // Unified clock convention: 0.00 = 06:00 Dawn, 0.25 = 12:00 Noon, 0.50 = 18:00 Dusk, 0.75 = 00:00 Midnight
            val solarSin = sin(normTime * PI.toFloat() * 2f)
            val twilightMix = 1f - smoothstep(-0.22f, 0.22f, solarSin)
            val dayMix = 1f - twilightMix
            // Golden hour warmth peaks during the sunrise (0.94..0.08) and sunset (0.42..0.56) buffer windows
            val dawnWarmth = 1f - smoothstep(0.0f, 0.09f, min(abs(normTime - 0.01f), abs(normTime - 1.01f)))
            val duskWarmth = 1f - smoothstep(0.0f, 0.09f, abs(normTime - 0.49f))
            val goldenHourWarmth = max(dawnWarmth, duskWarmth).coerceIn(0f, 1f)

            // Scale 640x360 layers to at least 1.56x viewport height so full pixel-art mountain & hill artwork
            // always reaches the bottom of the screen with generous vertical parallax headroom
            val zoomScaleMod = (effectiveScale / 3.63f).coerceIn(0.92f, 1.38f)
            val layerScale = max(1.52f, ((ch * 1.58f) / 360f) * zoomScaleMod)
            val tileW = (640f * layerScale).roundToInt().coerceAtLeast(1)
            val tileH = (360f * layerScale).roundToInt().coerceAtLeast(ch.roundToInt() + 64)

            // Minimum Y offset that still keeps the bottom edge of the 640x360 bitmap flush with or below screen bottom (ch)
            val minFullCoverY = (ch.roundToInt() - tileH + 2).coerceAtMost(0)
            // Soft-clamped vertical camera displacement so ascending to any height above surface never pulls layers off the bottom
            val softCamDy = tanh(camScreenDy / (ch * 0.90f).coerceAtLeast(1f)) * (ch * 0.42f)

            val horizonScreenY = ch * 0.64f
            val skyY = (horizonScreenY - tileH * 0.66f - softCamDy * 0.16f).roundToInt().coerceIn(minFullCoverY, 0)
            val celestialOffsetY = -softCamDy * 0.18f
            val farY = (horizonScreenY - tileH * 0.68f - softCamDy * 0.28f).roundToInt().coerceIn(minFullCoverY, 0)
            val midY = (horizonScreenY - tileH * 0.70f - softCamDy * 0.44f).roundToInt().coerceIn(minFullCoverY, 0)

            val activeBiomes = ParallaxBiomeKey.entries
                .filter { (biomeWeights[it] ?: 0f) > 0.005f }
                .sortedByDescending { biomeWeights[it] ?: 0f }

            fun drawOverworldSkyLayer(
                sky: ProcessedSkyBundle,
                speedX: Float,
                windDriftPx: Float,
                drawY: Int,
                alpha: Float
            ) {
                if (alpha <= 0.004f) return
                val a = clamp01(alpha)

                // Always paint a full-screen zenith-to-horizon gradient base first so NO black bar can ever appear
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            sky.topBandColor.copy(alpha = a),
                            sky.bottomBandColor.copy(alpha = a)
                        ),
                        startY = 0f,
                        endY = ch
                    ),
                    topLeft = Offset.Zero,
                    size = Size(cw, ch)
                )

                if (drawY > 0) {
                    drawRect(
                        color = sky.topBandColor.copy(alpha = a),
                        topLeft = Offset.Zero,
                        size = Size(cw, drawY + 2f)
                    )
                }

                val rawShift = camScreenDx * speedX + windDriftPx
                val modShift = ((rawShift % tileW) + tileW) % tileW
                var x = -floor(modShift).toInt()
                while (x < cw) {
                    drawImage(
                        image = sky.cleanSky,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(sky.cleanSky.width, sky.cleanSky.height),
                        dstOffset = IntOffset(x, drawY),
                        dstSize = IntSize(tileW, tileH),
                        alpha = a,
                        filterQuality = FilterQuality.None
                    )
                    x += tileW
                }

                if (drawY + tileH < ch) {
                    drawRect(
                        color = sky.bottomBandColor.copy(alpha = a),
                        topLeft = Offset(0f, (drawY + tileH - 2).toFloat().coerceAtLeast(0f)),
                        size = Size(cw, (ch - (drawY + tileH) + 4f).coerceAtLeast(2f))
                    )
                }
            }

            fun drawOverworldTerrainLayer(
                layer: ProcessedLayerBundle,
                speedX: Float,
                drawY: Int,
                alpha: Float
            ) {
                if (alpha <= 0.004f) return
                val a = clamp01(alpha)

                val rawShift = camScreenDx * speedX
                val modShift = ((rawShift % tileW) + tileW) % tileW
                val startX = -floor(modShift).toInt()
                var x = startX
                while (x < cw) {
                    drawImage(
                        image = layer.image,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(layer.image.width, layer.image.height),
                        dstOffset = IntOffset(x, drawY),
                        dstSize = IntSize(tileW, tileH),
                        alpha = a,
                        filterQuality = FilterQuality.None
                    )
                    x += tileW
                }

                // If drawY + tileH ever sits above ch, seamlessly tile the lower pixel-art hillside strip to the bottom of the screen
                val srcStripH = 48.coerceAtMost(layer.image.height)
                val dstStripH = (srcStripH * layerScale).roundToInt().coerceAtLeast(16)
                var fillY = drawY + tileH - 2
                while (fillY < ch.roundToInt()) {
                    var fx = startX
                    while (fx < cw) {
                        drawImage(
                            image = layer.image,
                            srcOffset = IntOffset(0, layer.image.height - srcStripH),
                            srcSize = IntSize(layer.image.width, srcStripH),
                            dstOffset = IntOffset(fx, fillY),
                            dstSize = IntSize(tileW, dstStripH),
                            alpha = a,
                            filterQuality = FilterQuality.None
                        )
                        fx += tileW
                    }
                    fillY += dstStripH - 2
                }
            }

            fun drawTiledOverlay(
                img: ImageBitmap,
                speedX: Float,
                driftPx: Float,
                drawY: Int,
                alpha: Float
            ) {
                if (alpha <= 0.004f) return
                val a = clamp01(alpha)
                val rawShift = camScreenDx * speedX + driftPx
                val modShift = ((rawShift % tileW) + tileW) % tileW
                var x = -floor(modShift).toInt()
                while (x < cw) {
                    drawImage(
                        image = img,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(img.width, img.height),
                        dstOffset = IntOffset(x, drawY),
                        dstSize = IntSize(tileW, tileH),
                        alpha = a,
                        filterQuality = FilterQuality.None
                    )
                    x += tileW
                }
            }

            fun drawCelestial(
                sky: ProcessedSkyBundle,
                cx: Float,
                cy: Float,
                cScale: Float,
                alpha: Float,
                coreRgb: Triple<Int, Int, Int>,
                outerRgb: Triple<Int, Int, Int>,
                glowIntensity: Float,
                horizonWarmth: Float
            ) {
                if (alpha <= 0.004f) return
                val drawW = (sky.celestialWidth * cScale).roundToInt().coerceAtLeast(1)
                val drawH = (sky.celestialHeight * cScale).roundToInt().coerceAtLeast(1)

                val outerR = (outerRgb.first + (255 - outerRgb.first) * horizonWarmth * 0.35f).roundToInt().coerceIn(0, 255)
                val outerG = (outerRgb.second + (165 - outerRgb.second) * horizonWarmth * 0.35f).roundToInt().coerceIn(0, 255)
                val outerB = (outerRgb.third * (1f - horizonWarmth * 0.45f)).roundToInt().coerceIn(0, 255)

                val coreColor = Color(coreRgb.first, coreRgb.second, coreRgb.third)
                val outerColor = Color(outerR, outerG, outerB)

                val outerRadius = drawW * (2.6f + horizonWarmth * 0.65f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to coreColor.copy(alpha = clamp01(alpha * glowIntensity * 0.55f)),
                            0.32f to outerColor.copy(alpha = clamp01(alpha * glowIntensity * 0.28f)),
                            0.70f to outerColor.copy(alpha = clamp01(alpha * glowIntensity * 0.09f)),
                            1.0f to outerColor.copy(alpha = 0f)
                        ),
                        center = Offset(cx, cy),
                        radius = outerRadius
                    ),
                    radius = outerRadius,
                    center = Offset(cx, cy),
                    blendMode = BlendMode.Screen
                )

                val coronaRadius = drawW * 0.92f
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to coreColor.copy(alpha = clamp01(alpha * glowIntensity * 0.62f)),
                            0.55f to outerColor.copy(alpha = clamp01(alpha * glowIntensity * 0.22f)),
                            1.0f to outerColor.copy(alpha = 0f)
                        ),
                        center = Offset(cx, cy),
                        radius = coronaRadius
                    ),
                    radius = coronaRadius,
                    center = Offset(cx, cy),
                    blendMode = BlendMode.Screen
                )

                drawImage(
                    image = sky.celestial,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(sky.celestialWidth, sky.celestialHeight),
                    dstOffset = IntOffset((cx - drawW * 0.5f).roundToInt(), (cy - drawH * 0.5f).roundToInt()),
                    dstSize = IntSize(drawW, drawH),
                    alpha = clamp01(alpha),
                    filterQuality = FilterQuality.None
                )
            }

            val cloudDriftPx = windAccumSec * 3.5f * layerScale
            val sunBrightness = WorldEngine.computeSunBrightness(worldTime)
            val deepNightVeilAlpha = (((0.36f - sunBrightness) / 0.26f).coerceIn(0f, 1f) * 0.36f * overworldMix).coerceIn(0f, 0.42f)

            // PASS 1: Layer 01 Sky & Clouds (speedX = 0.10f, speedY = 0.14f) with zero-ghosting dawn/dusk crossfade
            for (biome in activeBiomes) {
                val bw = (biomeWeights[biome] ?: 0f) * overworldMix
                val spec = SPECS[biome] ?: continue
                when {
                    dayMix >= 0.996f -> {
                        getOrBuildSky(context, spec.day)?.let { daySky ->
                            drawOverworldSkyLayer(daySky, 0.10f, cloudDriftPx, skyY, bw)
                        }
                    }
                    twilightMix >= 0.996f -> {
                        getOrBuildSky(context, spec.twilight)?.let { nightSky ->
                            drawOverworldSkyLayer(nightSky, 0.10f, cloudDriftPx, skyY, bw)
                        }
                    }
                    else -> {
                        // Render opaque daytime sky foundation at full biome weight and crossfade night sky cleanly on top
                        getOrBuildSky(context, spec.day)?.let { daySky ->
                            drawOverworldSkyLayer(daySky, 0.10f, cloudDriftPx, skyY, bw)
                        }
                        getOrBuildSky(context, spec.twilight)?.let { nightSky ->
                            drawOverworldSkyLayer(nightSky, 0.10f, cloudDriftPx, skyY, bw * twilightMix)
                        }
                    }
                }
            }

            // Golden Hour Horizon Glow Band during Sunrise & Sunset Twilight Buffers
            if (goldenHourWarmth > 0.01f) {
                val glowAlpha = clamp01(goldenHourWarmth * overworldMix * 0.36f)
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.42f to Color(0xFFFB923C).copy(alpha = glowAlpha * 0.55f),
                            0.72f to Color(0xFFF59E0B).copy(alpha = glowAlpha),
                            1.0f to Color(0xFF7C2D12).copy(alpha = glowAlpha * 0.35f)
                        ),
                        startY = (horizonScreenY - ch * 0.42f + celestialOffsetY).coerceAtLeast(0f),
                        endY = (horizonScreenY + ch * 0.18f + celestialOffsetY).coerceAtMost(ch)
                    ),
                    topLeft = Offset.Zero,
                    size = Size(cw, ch)
                )
            }

            // PASS 2: Strictly Exclusive Orbital Sun OR Crescent Moon with Sunrise/Sunset & Moonrise/Moonset Twilight Buffer
            val celestialShiftX = -camScreenDx * 0.03f
            when {
                normTime in 0.04f..0.46f -> {
                    val sunProgress = ((normTime - 0.04f) / 0.42f).coerceIn(0f, 1f)
                    val sunElev = sin(sunProgress * PI.toFloat())
                    val sunEdgeAlpha = smoothstep(0.0f, 0.11f, sunProgress) * (1f - smoothstep(0.89f, 1.0f, sunProgress))
                    val sunAlpha = sunEdgeAlpha * overworldMix
                    val sunX = (cw * (0.12f + sunProgress * 0.76f) + celestialShiftX).coerceIn(-cw * 0.2f, cw * 1.2f)
                    val sunY = horizonScreenY + ch * (0.06f - sunElev * 0.50f) + celestialOffsetY
                    val horizonWarmth = 1f - smoothstep(0.05f, 0.52f, sunElev)
                    for (biome in activeBiomes) {
                        val bw = biomeWeights[biome] ?: 0f
                        val daySpec = SPECS[biome]?.day ?: continue
                        val daySky = getOrBuildSky(context, daySpec) ?: continue
                        drawCelestial(
                            daySky, sunX, sunY, layerScale * 0.94f, sunAlpha * bw,
                            daySpec.glowCoreRgb, daySpec.glowOuterRgb, daySpec.glowIntensity, horizonWarmth
                        )
                    }
                }
                normTime in 0.54f..0.96f -> {
                    val moonProgress = ((normTime - 0.54f) / 0.42f).coerceIn(0f, 1f)
                    val moonElev = sin(moonProgress * PI.toFloat())
                    val moonEdgeAlpha = smoothstep(0.0f, 0.11f, moonProgress) * (1f - smoothstep(0.89f, 1.0f, moonProgress))
                    val moonAlpha = moonEdgeAlpha * overworldMix
                    val moonX = (cw * (0.14f + moonProgress * 0.72f) + celestialShiftX).coerceIn(-cw * 0.2f, cw * 1.2f)
                    val moonY = horizonScreenY + ch * (0.06f - moonElev * 0.48f) + celestialOffsetY
                    for (biome in activeBiomes) {
                        val bw = biomeWeights[biome] ?: 0f
                        val nightSpec = SPECS[biome]?.twilight ?: continue
                        val nightSky = getOrBuildSky(context, nightSpec) ?: continue
                        drawCelestial(
                            nightSky, moonX, moonY, layerScale * 0.94f, moonAlpha * bw,
                            nightSpec.glowCoreRgb, nightSpec.glowOuterRgb, nightSpec.glowIntensity, 0f
                        )
                    }
                }
            }

            // PASS 2B: Snow Night Aurora Veil
            val snowWeight = biomeWeights[ParallaxBiomeKey.SNOW] ?: 0f
            if (snowWeight > 0.005f && twilightMix > 0.005f) {
                val snowSpec = SPECS[ParallaxBiomeKey.SNOW]?.twilight
                val snowSky = snowSpec?.let { getOrBuildSky(context, it) }
                snowSky?.auroraVeil?.let { aurora ->
                    drawTiledOverlay(aurora, 0.14f, windAccumSec * 2.0f * layerScale, skyY, snowWeight * twilightMix * overworldMix)
                }
            }

            // PASS 3: Layer 02 Far Mountains / Mesas / Highland Ridges (speedX = 0.26f, speedY = 0.30f)
            // Uses full-opacity foundation + crossfaded night overlay so solid mountains never ghost during dawn/dusk
            for (biome in activeBiomes) {
                val bw = (biomeWeights[biome] ?: 0f) * overworldMix
                val spec = SPECS[biome] ?: continue
                when {
                    dayMix >= 0.996f -> {
                        getOrBuildLayer(context, spec.day.farPath)?.let { dayFar ->
                            drawOverworldTerrainLayer(dayFar, 0.26f, farY, bw)
                        }
                    }
                    twilightMix >= 0.996f -> {
                        getOrBuildLayer(context, spec.twilight.farPath)?.let { nightFar ->
                            drawOverworldTerrainLayer(nightFar, 0.26f, farY, bw)
                        }
                    }
                    else -> {
                        getOrBuildLayer(context, spec.day.farPath)?.let { dayFar ->
                            drawOverworldTerrainLayer(dayFar, 0.26f, farY, bw)
                        }
                        getOrBuildLayer(context, spec.twilight.farPath)?.let { nightFar ->
                            drawOverworldTerrainLayer(nightFar, 0.26f, farY, bw * twilightMix)
                        }
                    }
                }
            }

            // PASS 4: Layer 03 Closest Rolling Meadows / Pines / Dunes (speedX = 0.50f, speedY = 0.52f)
            for (biome in activeBiomes) {
                val bw = (biomeWeights[biome] ?: 0f) * overworldMix
                val spec = SPECS[biome] ?: continue
                when {
                    dayMix >= 0.996f -> {
                        getOrBuildLayer(context, spec.day.midPath)?.let { dayMid ->
                            drawOverworldTerrainLayer(dayMid, 0.50f, midY, bw)
                        }
                    }
                    twilightMix >= 0.996f -> {
                        getOrBuildLayer(context, spec.twilight.midPath)?.let { nightMid ->
                            drawOverworldTerrainLayer(nightMid, 0.50f, midY, bw)
                        }
                    }
                    else -> {
                        getOrBuildLayer(context, spec.day.midPath)?.let { dayMid ->
                            drawOverworldTerrainLayer(dayMid, 0.50f, midY, bw)
                        }
                        getOrBuildLayer(context, spec.twilight.midPath)?.let { nightMid ->
                            drawOverworldTerrainLayer(nightMid, 0.50f, midY, bw * twilightMix)
                        }
                    }
                }
            }

            // Deep Night Nocturnal Ambient Veil over distant mountain & hill silhouettes so background matches deep dark night surface
            if (deepNightVeilAlpha > 0.005f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xFF050814).copy(alpha = deepNightVeilAlpha * 0.22f),
                            0.38f to Color(0xFF050814).copy(alpha = deepNightVeilAlpha * 0.65f),
                            1.0f to Color(0xFF040711).copy(alpha = deepNightVeilAlpha)
                        ),
                        startY = 0f,
                        endY = ch
                    ),
                    topLeft = Offset.Zero,
                    size = Size(cw, ch)
                )
            }
        }

        // =========================================================================
        // B. SUBTERRANEAN CAVERN 3-LAYER 2D PARALLAX BACKDROP (Cross-Fades Underground)
        // =========================================================================
        if (cavernMix > 0.003f) {
            val zoomScaleMod = (effectiveScale / 3.63f).coerceIn(0.84f, 1.36f)
            val cavScale = max(2.2f, ((ch * 0.85f) / 180f) * zoomScaleMod)
            val cavW = (320f * cavScale).roundToInt().coerceAtLeast(1)
            val cavH = (180f * cavScale).roundToInt().coerceAtLeast(1)

            val activeCavernThemes = CavernThemeKey.entries
                .filter { (cavernWeights[it] ?: 0f) > 0.005f }
                .sortedByDescending { cavernWeights[it] ?: 0f }

            fun drawTiled2D(
                img: ImageBitmap,
                speedX: Float,
                speedY: Float,
                alpha: Float
            ) {
                if (alpha <= 0.004f) return
                val a = clamp01(alpha)
                val rawShiftX = camScreenDx * speedX
                val rawShiftY = camScreenDy * speedY
                val modX = ((rawShiftX % cavW) + cavW) % cavW
                val modY = ((rawShiftY % cavH) + cavH) % cavH

                var y = -floor(modY).toInt()
                while (y < ch) {
                    var x = -floor(modX).toInt()
                    while (x < cw) {
                        drawImage(
                            image = img,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(img.width, img.height),
                            dstOffset = IntOffset(x, y),
                            dstSize = IntSize(cavW, cavH),
                            alpha = a,
                            filterQuality = FilterQuality.None
                        )
                        x += cavW
                    }
                    y += cavH
                }
            }

            // Cavern Pass 1: Far Vault Masonry & Recessed Stone Archways (speedX = 0.12f, speedY = 0.14f)
            for (theme in activeCavernThemes) {
                val tw = (cavernWeights[theme] ?: 0f) * cavernMix
                val bundle = getOrBuildCavernTheme(theme)
                drawRect(
                    color = bundle.baseColor.copy(alpha = clamp01(tw)),
                    topLeft = Offset.Zero,
                    size = Size(cw, ch)
                )
                drawTiled2D(bundle.farVault, 0.12f, 0.14f, tw)
            }

            // Cavern Pass 2: Mid-Depth Rock Buttresses & Stratum Veins (speedX = 0.26f, speedY = 0.28f)
            for (theme in activeCavernThemes) {
                val tw = (cavernWeights[theme] ?: 0f) * cavernMix
                val bundle = getOrBuildCavernTheme(theme)
                drawTiled2D(bundle.midPillars, 0.26f, 0.28f, tw)
            }

            // Cavern Pass 3: Near Silhouetted Rock Ribs & Stalactites (speedX = 0.44f, speedY = 0.46f)
            for (theme in activeCavernThemes) {
                val tw = (cavernWeights[theme] ?: 0f) * cavernMix
                val bundle = getOrBuildCavernTheme(theme)
                drawTiled2D(bundle.nearRibs, 0.44f, 0.46f, tw)
            }
        }
    }
}
