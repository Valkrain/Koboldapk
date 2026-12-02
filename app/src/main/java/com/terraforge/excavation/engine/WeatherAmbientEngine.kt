package com.terraforge.excavation.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.model.*
import kotlin.math.*

/**
 * Shelter-Aware, Biome-Restricted Weather Ambient Engine matching web `weatherAmbientEngine`:
 * - `getColumnWeatherRoofTileY`: finds the first solid roof/overhang above or at surface in column `tx`
 * - Smoothly fades atmospheric haze indoors/underground (`hazeExposureFactor`)
 * - Sandstorm: 14 swirling sinusoidal wind ribbons, 92 tumbling silica grains, dune saltation kicks
 * - Blizzard: 118 3-tier flakes (deep fine, tumbling mid, 5x5 crystalline crosses) + gale streaks + frosty vignette
 * - Ashfall: 56 fluttering charcoal ash flakes + 30 pulsing glowing ember cinders
 * - Monsoon Rain: surface/pool micro-splash droplet crowns where falling rain strikes exposed ground or puddles
 */
object WeatherAmbientEngine {
    private val cachedColumnRoofY = IntArray(WORLD_WIDTH)
    private val swirlPath = Path()

    /**
     * Scans from top of sky down to `surfaceHeights[tx]` to find the first solid roof/overhang
     * (blocks with `solid == true` or `WOOD_PLATFORM`, excluding open doors).
     */
    fun getColumnWeatherRoofTileY(world: WorldBuffers, tx: Int): Int {
        val clampedTx = tx.coerceIn(0, world.width - 1)
        val surfY = world.surfaceHeights[clampedTx].coerceIn(1, world.height - 2)
        for (ty in 1..surfY) {
            val idx = ty * world.width + clampedTx
            val bId = BlockId.fromInt(world.blocks[idx])
            if (bId == BlockId.AIR) continue
            if (bId == BlockId.DOOR && (world.floraMeta[idx] and WorldEngine.DOOR_OPEN_BIT) != 0) continue
            val meta = GameRegistry.BLOCK_REGISTRY[bId]
            if (meta != null && (meta.solid || bId == BlockId.WOOD_PLATFORM)) {
                return ty
            }
        }
        return surfY
    }

    /**
     * Checks whether the player at tile `(tx, ty)` is sheltered (underground, behind a background wall, or beneath a roof).
     */
    fun isPositionSheltered(world: WorldBuffers, tx: Int, ty: Int): Boolean {
        val cx = tx.coerceIn(1, world.width - 2)
        val cy = ty.coerceIn(1, world.height - 2)
        val surfY = world.surfaceHeights[cx]
        if (cy > surfY) return true
        val idx = cy * world.width + cx
        if (WallId.fromInt(world.walls[idx]) != WallId.NONE) return true
        val roofY = getColumnWeatherRoofTileY(world, cx)
        return cy >= roofY
    }

    private fun isTileValidForWeatherParticle(
        world: WorldBuffers,
        weather: WeatherId,
        tx: Int,
        ty: Int
    ): Boolean {
        if (tx !in 1 until world.width - 1 || ty !in 1 until world.height - 1) return false
        val surfY = world.surfaceHeights[tx]
        if (ty > surfY) return false
        val colBiome = WorldEngine.getBiomeAtTile(tx, surfY, world.width, world.height, world.desertOnWest)
        if (!GameRegistry.isWeatherAllowedInBiome(weather, colBiome)) return false
        val roofY = if (tx in cachedColumnRoofY.indices) cachedColumnRoofY[tx] else getColumnWeatherRoofTileY(world, tx)
        if (ty >= roofY) return false
        if (WallId.fromInt(world.walls[ty * world.width + tx]) != WallId.NONE) return false
        return true
    }

    private fun DrawScope.renderShelterAwareHaze(
        weather: WeatherId,
        animClockMs: Float,
        exposureFactor: Float
    ) {
        if (weather == WeatherId.CLEAR || exposureFactor <= 0.008f) return
        val wDef = GameRegistry.WEATHER_REGISTRY[weather] ?: return
        if (wDef.hazeAlpha <= 0f) return

        val cw = size.width
        val ch = size.height
        val baseAlpha = wDef.hazeAlpha * exposureFactor.coerceIn(0f, 1f)

        when (weather) {
            WeatherId.SANDSTORM -> {
                val pulse = 0.92f + sin(animClockMs * 0.0022f) * 0.08f
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color(0xFF92400E).copy(alpha = (baseAlpha * 0.65f * pulse).coerceIn(0f, 0.9f)),
                        0.55f to Color(0xFFB45309).copy(alpha = (baseAlpha * 0.85f * pulse).coerceIn(0f, 0.9f)),
                        1.0f to Color(0xFFD97706).copy(alpha = (baseAlpha * 1.05f * pulse).coerceIn(0f, 0.9f))
                    ),
                    size = Size(cw, ch)
                )
            }
            WeatherId.BLIZZARD -> {
                val pulse = 0.93f + sin(animClockMs * 0.0028f) * 0.07f
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color(0xFFE0F2FE).copy(alpha = (baseAlpha * 0.95f * pulse).coerceIn(0f, 0.9f)),
                        0.50f to Color(0xFFBAE6FD).copy(alpha = (baseAlpha * 0.68f * pulse).coerceIn(0f, 0.9f)),
                        1.0f to Color(0xFFF0F9FF).copy(alpha = (baseAlpha * 0.88f * pulse).coerceIn(0f, 0.9f))
                    ),
                    size = Size(cw, ch)
                )
                drawRect(
                    brush = Brush.radialGradient(
                        0.0f to Color.Transparent,
                        0.45f to Color.Transparent,
                        1.0f to Color(0xFFE0F2FE).copy(alpha = (baseAlpha * 0.75f * pulse).coerceIn(0f, 0.85f)),
                        center = Offset(cw * 0.5f, ch * 0.5f),
                        radius = max(cw, ch) * 0.72f
                    ),
                    size = Size(cw, ch)
                )
            }
            WeatherId.MONSOON_RAIN -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color(0xFF0F172A).copy(alpha = (baseAlpha * 0.95f).coerceIn(0f, 0.85f)),
                        1.0f to Color(0xFF1E3A5F).copy(alpha = (baseAlpha * 0.65f).coerceIn(0f, 0.85f))
                    ),
                    size = Size(cw, ch)
                )
            }
            WeatherId.ASHFALL -> {
                val pulse = 0.92f + sin(animClockMs * 0.0019f) * 0.08f
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color(0xFF29120C).copy(alpha = (baseAlpha * 0.85f * pulse).coerceIn(0f, 0.85f)),
                        1.0f to Color(0xFF7C2D12).copy(alpha = (baseAlpha * 0.72f * pulse).coerceIn(0f, 0.85f))
                    ),
                    size = Size(cw, ch)
                )
            }
            WeatherId.CLEAR -> Unit
        }
    }

    fun DrawScope.renderBiomeWeatherAmbientPass(
        world: WorldBuffers,
        weather: WeatherId,
        camLeftWorldX: Float,
        camTopWorldY: Float,
        renderZoom: Float,
        startTx: Int,
        endTx: Int,
        startTy: Int,
        animClockMs: Float,
        hazeExposureFactor: Float
    ) {
        val cw = size.width
        val ch = size.height
        if (cw <= 0f || ch <= 0f) return

        renderShelterAwareHaze(weather, animClockMs, hazeExposureFactor)
        if (weather == WeatherId.CLEAR) return

        val cacheMinTx = (startTx - 4).coerceIn(1, world.width - 2)
        val cacheMaxTx = (endTx + 4).coerceIn(cacheMinTx, world.width - 2)
        var anyValidCol = false
        for (tx in cacheMinTx..cacheMaxTx) {
            val surfY = world.surfaceHeights[tx]
            if (startTy <= surfY) {
                val colBiome = WorldEngine.getBiomeAtTile(tx, surfY, world.width, world.height, world.desertOnWest)
                if (GameRegistry.isWeatherAllowedInBiome(weather, colBiome)) {
                    anyValidCol = true
                }
            }
            if (tx in cachedColumnRoofY.indices) {
                cachedColumnRoofY[tx] = getColumnWeatherRoofTileY(world, tx)
            }
        }
        if (!anyValidCol) return

        fun wrapMod(v: Float, m: Float): Float {
            val r = v % m
            return if (r < 0f) r + m else r
        }

        when (weather) {
            WeatherId.SANDSTORM -> {
                val sandPalette = arrayOf(
                    Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFD97706), Color(0xFFB45309)
                )

                // Layer A: 14 Swirling Sinusoidal Sand Eddies (zero per-frame Path allocations)
                for (e in 0 until 14) {
                    val speedX = 0.52f + (e % 3) * 0.14f
                    val baseSx = wrapMod(e * 137f + animClockMs * speedX, cw + 120f) - 60f
                    val sy = wrapMod(e * 83f + animClockMs * 0.08f + sin(animClockMs * 0.003f + e * 1.7f) * 28f, ch)
                    val tx = floor((camLeftWorldX + baseSx / renderZoom) / TILE_SIZE).toInt()
                    val ty = floor((camTopWorldY + sy / renderZoom) / TILE_SIZE).toInt()
                    if (!isTileValidForWeatherParticle(world, weather, tx, ty)) continue

                    swirlPath.reset()
                    val segs = 6
                    for (s in 0..segs) {
                        val t = s.toFloat() / segs
                        val swirlPhase = animClockMs * 0.008f + e * 2.1f + t * PI.toFloat() * 1.65f
                        val px = baseSx + t * 34f + cos(swirlPhase) * 5f
                        val py = sy + sin(swirlPhase) * (6f + (e % 3) * 2f)
                        if (s == 0) swirlPath.moveTo(px, py) else swirlPath.lineTo(px, py)
                    }
                    drawPath(
                        path = swirlPath,
                        color = if (e % 2 == 0) Color(0xFFFDE047).copy(alpha = 0.26f) else Color(0xFFF59E0B).copy(alpha = 0.24f),
                        style = Stroke(width = 1.6f)
                    )
                }

                // Layer B: 92 Tumbling Silica Sand Grains
                for (i in 0 until 92) {
                    val layer = i % 3
                    val speedX = when (layer) { 0 -> 0.48f; 1 -> 0.72f; else -> 0.96f }
                    val speedY = when (layer) { 0 -> 0.12f; 1 -> 0.18f; else -> 0.24f }
                    val swirlRadius = when (layer) { 0 -> 9f; 1 -> 15f; else -> 22f }
                    val swirlAngle = animClockMs * (0.005f + layer * 0.0018f) + i * 1.13f

                    val sx = wrapMod(i * 79f + animClockMs * speedX + cos(swirlAngle) * swirlRadius, cw)
                    val sy = wrapMod(i * 53f + animClockMs * speedY + sin(swirlAngle) * (swirlRadius * 0.65f), ch)
                    val tx = floor((camLeftWorldX + sx / renderZoom) / TILE_SIZE).toInt()
                    val ty = floor((camTopWorldY + sy / renderZoom) / TILE_SIZE).toInt()
                    if (!isTileValidForWeatherParticle(world, weather, tx, ty)) continue

                    val alpha = when (layer) { 0 -> 0.42f; 1 -> 0.64f; else -> 0.82f }
                    val col = sandPalette[i and 3]
                    val grainW = if (layer == 2) 4f else 3f
                    val grainH = if (layer == 0) 2f else 2.5f
                    drawRect(
                        color = col.copy(alpha = alpha),
                        topLeft = Offset(round(sx), round(sy)),
                        size = Size(grainW, grainH)
                    )
                    if (layer == 2 && (i and 1) == 0) {
                        drawRect(
                            color = col.copy(alpha = 0.32f),
                            topLeft = Offset(round(sx - 6f), round(sy + 0.5f)),
                            size = Size(5f, 1.5f)
                        )
                    }
                }

                // Layer C: Surface Saltation Dust Kicks
                for (tx in startTx.coerceIn(1, world.width - 2)..endTx.coerceIn(1, world.width - 2)) {
                    val surfY = world.surfaceHeights[tx]
                    val colBiome = WorldEngine.getBiomeAtTile(tx, surfY, world.width, world.height, world.desertOnWest)
                    if (!GameRegistry.isWeatherAllowedInBiome(weather, colBiome)) continue
                    val roofY = if (tx in cachedColumnRoofY.indices) cachedColumnRoofY[tx] else getColumnWeatherRoofTileY(world, tx)
                    val aboveIdx = max(1, roofY - 1) * world.width + tx
                    if (WallId.fromInt(world.walls[aboveIdx]) != WallId.NONE) continue

                    val phase = animClockMs * 0.011f + tx * 1.9f
                    val bouncePx = abs(sin(phase)) * 10f + 1f
                    val wx = tx * TILE_SIZE + wrapMod(animClockMs * 0.45f + tx * 7f, TILE_SIZE.toFloat())
                    val wy = roofY * TILE_SIZE - bouncePx / renderZoom
                    val sx = (wx - camLeftWorldX) * renderZoom
                    val sy = (wy - camTopWorldY) * renderZoom
                    if (sx < -8f || sx > cw + 8f || sy < -8f || sy > ch + 8f) continue

                    drawRect(
                        color = (if ((tx and 1) == 0) Color(0xFFFDE047) else Color(0xFFF59E0B)).copy(alpha = 0.55f),
                        topLeft = Offset(round(sx), round(sy)),
                        size = Size(2.5f, 2f)
                    )
                }
            }

            WeatherId.BLIZZARD -> {
                for (i in 0 until 118) {
                    val tier = when { i < 44 -> 0; i < 94 -> 1; else -> 2 }
                    val speedX = when (tier) { 0 -> -0.18f; 1 -> -0.32f; else -> -0.48f }
                    val speedY = when (tier) { 0 -> 0.28f; 1 -> 0.44f; else -> 0.62f }
                    val swayAmp = when (tier) { 0 -> 10f; 1 -> 18f; else -> 24f }
                    val swayFreq = when (tier) { 0 -> 0.0024f; 1 -> 0.0036f; else -> 0.0048f }

                    val sx = wrapMod(i * 89f + animClockMs * speedX + sin(animClockMs * swayFreq + i * 1.37f) * swayAmp, cw)
                    val sy = wrapMod(i * 61f + animClockMs * speedY, ch)
                    val tx = floor((camLeftWorldX + sx / renderZoom) / TILE_SIZE).toInt()
                    val ty = floor((camTopWorldY + sy / renderZoom) / TILE_SIZE).toInt()
                    if (!isTileValidForWeatherParticle(world, weather, tx, ty)) continue

                    val rx = round(sx)
                    val ry = round(sy)
                    when (tier) {
                        0 -> drawRect(Color(0xFFBAE6FD).copy(alpha = 0.48f), Offset(rx, ry), Size(2f, 2f))
                        1 -> drawRect(
                            (if ((i and 1) == 0) Color.White else Color(0xFFF0F9FF)).copy(alpha = 0.80f),
                            Offset(rx, ry),
                            Size(3f, 3f)
                        )
                        else -> {
                            drawRect(Color(0xFFE0F2FE).copy(alpha = 0.94f), Offset(rx - 2f, ry), Size(5f, 1.5f))
                            drawRect(Color(0xFFE0F2FE).copy(alpha = 0.94f), Offset(rx, ry - 2f), Size(1.5f, 5f))
                            drawRect(Color.White.copy(alpha = 0.94f), Offset(rx - 0.5f, ry - 0.5f), Size(2.5f, 2.5f))
                        }
                    }
                }

                // Angled blizzard gale streaks
                for (g in 0 until 12) {
                    val sx = wrapMod(g * 149f - animClockMs * 0.68f, cw)
                    val sy = wrapMod(g * 97f + animClockMs * 0.42f, ch)
                    val tx = floor((camLeftWorldX + sx / renderZoom) / TILE_SIZE).toInt()
                    val ty = floor((camTopWorldY + sy / renderZoom) / TILE_SIZE).toInt()
                    if (!isTileValidForWeatherParticle(world, weather, tx, ty)) continue
                    drawLine(
                        color = Color(0xFFE0F2FE).copy(alpha = 0.24f),
                        start = Offset(sx, sy),
                        end = Offset(sx - 18f, sy + 10f),
                        strokeWidth = 1.2f
                    )
                }
            }

            WeatherId.ASHFALL -> {
                val ashColors = arrayOf(Color(0xFF94A3B8), Color(0xFF64748B), Color(0xFF475569))
                for (i in 0 until 56) {
                    val sway = sin(animClockMs * 0.0028f + i * 1.41f) * 22f
                    val sx = wrapMod(i * 83f + animClockMs * 0.11f + sway, cw)
                    val sy = wrapMod(i * 71f + animClockMs * (0.20f + (i % 3) * 0.05f), ch)
                    val tx = floor((camLeftWorldX + sx / renderZoom) / TILE_SIZE).toInt()
                    val ty = floor((camTopWorldY + sy / renderZoom) / TILE_SIZE).toInt()
                    if (!isTileValidForWeatherParticle(world, weather, tx, ty)) continue
                    drawRect(
                        color = ashColors[i % 3].copy(alpha = 0.62f),
                        topLeft = Offset(round(sx), round(sy)),
                        size = Size(if (i % 2 == 0) 3f else 2.5f, 2f)
                    )
                }

                for (e in 0 until 30) {
                    val swirlX = sin(animClockMs * 0.0042f + e * 2.05f) * 18f
                    val swirlY = cos(animClockMs * 0.0035f + e * 1.65f) * 10f
                    val sx = wrapMod(e * 113f + animClockMs * 0.16f + swirlX, cw)
                    val sy = wrapMod(e * 89f + animClockMs * 0.24f + swirlY, ch)
                    val tx = floor((camLeftWorldX + sx / renderZoom) / TILE_SIZE).toInt()
                    val ty = floor((camTopWorldY + sy / renderZoom) / TILE_SIZE).toInt()
                    if (!isTileValidForWeatherParticle(world, weather, tx, ty)) continue
                    val pulse = 0.55f + 0.45f * sin(animClockMs * 0.012f + e * 1.9f)
                    val rx = round(sx)
                    val ry = round(sy)
                    drawRect(Color(0xFFFB923C).copy(alpha = 0.78f * pulse), Offset(rx - 1f, ry - 1f), Size(3.5f, 3.5f))
                    drawRect(Color(0xFFFDE047).copy(alpha = 0.95f * pulse), Offset(rx, ry), Size(1.5f, 1.5f))
                }
            }

            WeatherId.MONSOON_RAIN -> {
                for (tx in startTx.coerceIn(1, world.width - 2)..endTx.coerceIn(1, world.width - 2)) {
                    val surfY = world.surfaceHeights[tx]
                    val colBiome = WorldEngine.getBiomeAtTile(tx, surfY, world.width, world.height, world.desertOnWest)
                    if (!GameRegistry.isWeatherAllowedInBiome(weather, colBiome)) continue

                    val roofY = if (tx in cachedColumnRoofY.indices) cachedColumnRoofY[tx] else getColumnWeatherRoofTileY(world, tx)
                    val landTy = roofY - 1
                    if (landTy < 1 || landTy > surfY) continue
                    val landIdx = landTy * world.width + tx
                    if (WallId.fromInt(world.walls[landIdx]) != WallId.NONE) continue

                    val hasLandingWater =
                        (world.fluidTypes[landIdx] == FluidType.WATER.id && world.fluids[landIdx] > 0f) ||
                        (landTy > 1 && world.fluidTypes[(landTy - 1) * world.width + tx] == FluidType.WATER.id && world.fluids[(landTy - 1) * world.width + tx] > 0f) ||
                        BlockId.fromInt(world.blocks[roofY * world.width + tx]) != BlockId.AIR

                    if (!hasLandingWater) continue

                    val cycle = wrapMod(animClockMs * 0.0085f + tx * 1.73f, 1f)
                    if (cycle > 0.55f) continue
                    val t = cycle / 0.55f
                    val poolVol = if (world.fluidTypes[landIdx] == FluidType.WATER.id) world.fluids[landIdx] else 0f
                    val impactWorldX = tx * TILE_SIZE + (((tx * 37 + (animClockMs / 180f).toInt()) % 12) + 2)
                    val impactWorldY = (roofY - min(0.85f, poolVol)) * TILE_SIZE

                    val sx = (impactWorldX - camLeftWorldX) * renderZoom
                    val sy = (impactWorldY - camTopWorldY) * renderZoom
                    if (sx < -8f || sx > cw + 8f || sy < -8f || sy > ch + 8f) continue

                    val spread = (1.5f + t * 4.5f) * max(1f, renderZoom * 0.65f)
                    val lift = sin(t * PI.toFloat()) * 3.5f * max(1f, renderZoom * 0.65f)
                    val splashCol = Color(0xFFBAE6FD).copy(alpha = (1f - t) * 0.82f)
                    drawRect(splashCol, Offset(round(sx - spread), round(sy - lift - 1f)), Size(2f, 2f))
                    drawRect(splashCol, Offset(round(sx + spread - 1f), round(sy - lift - 1f)), Size(2f, 2f))
                }
            }

            WeatherId.CLEAR -> Unit
        }
    }
}
