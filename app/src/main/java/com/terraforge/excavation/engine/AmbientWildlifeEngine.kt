package com.terraforge.excavation.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.terraforge.excavation.model.*
import kotlin.math.*
import kotlin.random.Random

/**
 * Biome- & Time-Aware Ambient Wildlife Engine (13 pixel-art species, max 20 active critters).
 * Matches web `ambientWildlifeEngine` with perching on flora/tree crowns, flight/hover/glide state machines,
 * biome/time fade despawning, and unified `#14181F` outlined pixel-art rendering.
 */
object AmbientWildlifeEngine {
    private const val MAX_AMBIENT_CRITTERS = 20
    private val OUTLINE_COLOR = Color(0xFF14181F)

    private val critters = mutableListOf<AmbientCritterEntity>()
    private var nextId = 1
    private var spawnCooldownMs = 0f

    fun clear() {
        critters.clear()
        spawnCooldownMs = 0f
    }

    private fun isPerchableFloraOrCrownBlock(bId: BlockId): Boolean {
        return bId == BlockId.LEAVES ||
            bId == BlockId.BERRY_BUSH ||
            bId == BlockId.CACTUS ||
            bId == BlockId.SPORE_CAP ||
            bId == BlockId.QUARTZ_CRYSTAL ||
            bId == BlockId.WOOD
    }

    private fun canSpeciesPerch(species: AmbientCritterKind): Boolean {
        return species == AmbientCritterKind.BUTTERFLY ||
            species == AmbientCritterKind.DRAGONFLY ||
            species == AmbientCritterKind.LUNA_MOTH ||
            species == AmbientCritterKind.SONGBIRD ||
            species == AmbientCritterKind.OWL ||
            species == AmbientCritterKind.DESERT_HAWK ||
            species == AmbientCritterKind.SNOW_BUNTING ||
            species == AmbientCritterKind.SNOWY_OWL ||
            species == AmbientCritterKind.CRYSTAL_MOTH
    }

    private fun pickSpeciesForBiomeAndTime(biome: BiomeId, isDaytime: Boolean): AmbientCritterKind {
        return when (biome) {
            BiomeId.GRASSLANDS -> if (isDaytime) {
                if (Random.nextFloat() < 0.62f) AmbientCritterKind.BUTTERFLY else AmbientCritterKind.DRAGONFLY
            } else {
                if (Random.nextFloat() < 0.72f) AmbientCritterKind.FIREFLY else AmbientCritterKind.LUNA_MOTH
            }
            BiomeId.VERDANT_FRONTIER -> if (isDaytime) {
                if (Random.nextFloat() < 0.78f) AmbientCritterKind.SONGBIRD else AmbientCritterKind.BUTTERFLY
            } else {
                if (Random.nextFloat() < 0.72f) AmbientCritterKind.OWL else AmbientCritterKind.FIREFLY
            }
            BiomeId.SCORCHED_DUNES -> if (isDaytime) {
                if (Random.nextFloat() < 0.70f) AmbientCritterKind.DESERT_HAWK else AmbientCritterKind.DRAGONFLY
            } else {
                AmbientCritterKind.DESERT_BAT
            }
            BiomeId.FROSTPEAK_TUNDRA -> if (isDaytime) {
                AmbientCritterKind.SNOW_BUNTING
            } else {
                AmbientCritterKind.SNOWY_OWL
            }
            BiomeId.CRYSTAL_GROTTOS -> AmbientCritterKind.CRYSTAL_MOTH
            BiomeId.MYCELIAL_ABYSS -> AmbientCritterKind.SPORE_DRIFTER
            BiomeId.OBSIDIAN_UNDERWORLD -> AmbientCritterKind.EMBER_WISP
        }
    }

    private fun isCritterCompatibleWithBiomeAndTime(
        species: AmbientCritterKind,
        biome: BiomeId,
        isDaytime: Boolean
    ): Boolean {
        if (biome == BiomeId.CRYSTAL_GROTTOS) return species == AmbientCritterKind.CRYSTAL_MOTH
        if (biome == BiomeId.MYCELIAL_ABYSS) return species == AmbientCritterKind.SPORE_DRIFTER
        if (biome == BiomeId.OBSIDIAN_UNDERWORLD) return species == AmbientCritterKind.EMBER_WISP

        return if (isDaytime) {
            species == AmbientCritterKind.BUTTERFLY ||
                species == AmbientCritterKind.DRAGONFLY ||
                species == AmbientCritterKind.SONGBIRD ||
                species == AmbientCritterKind.DESERT_HAWK ||
                species == AmbientCritterKind.SNOW_BUNTING
        } else {
            species == AmbientCritterKind.FIREFLY ||
                species == AmbientCritterKind.LUNA_MOTH ||
                species == AmbientCritterKind.OWL ||
                species == AmbientCritterKind.DESERT_BAT ||
                species == AmbientCritterKind.SNOWY_OWL
        }
    }

    fun update(
        world: WorldBuffers,
        cameraCenterX: Float,
        cameraCenterY: Float,
        viewWorldW: Float,
        viewWorldH: Float,
        sunBrightness: Float,
        isPaused: Boolean,
        dtMs: Float
    ) {
        if (isPaused) return
        val isDaytime = sunBrightness >= 0.38f
        val clampedDt = dtMs.coerceIn(4f, 50f)
        val dtSec = clampedDt / 1000f

        spawnCooldownMs -= clampedDt
        if (critters.size < MAX_AMBIENT_CRITTERS && spawnCooldownMs <= 0f) {
            spawnCooldownMs = 260f
            trySpawnCritterNearViewport(world, cameraCenterX, cameraCenterY, viewWorldW, viewWorldH, isDaytime)
        }

        val maxDistX = viewWorldW * 0.85f + 180f
        val maxDistY = viewWorldH * 0.85f + 160f

        var i = critters.lastIndex
        while (i >= 0) {
            val c = critters[i]

            if (abs(c.x - cameraCenterX) > maxDistX ||
                abs(c.y - cameraCenterY) > maxDistY ||
                c.x < TILE_SIZE * 2f ||
                c.x > (world.width - 2) * TILE_SIZE ||
                c.y < TILE_SIZE * 2f ||
                c.y > (world.height - 2) * TILE_SIZE
            ) {
                critters.removeAt(i)
                i--
                continue
            }

            val tx = floor(c.x / TILE_SIZE).toInt().coerceIn(1, world.width - 2)
            val ty = floor(c.y / TILE_SIZE).toInt().coerceIn(1, world.height - 2)
            val localBiome = WorldEngine.getBiomeAtTile(tx, ty, world.width, world.height, world.desertOnWest)

            if (!isCritterCompatibleWithBiomeAndTime(c.kind, localBiome, isDaytime)) {
                c.despawning = true
            }

            if (c.despawning) {
                c.alpha -= dtSec * 0.85f
                if (c.alpha <= 0.02f) {
                    critters.removeAt(i)
                    i--
                    continue
                }
            } else if (c.alpha < 1f) {
                c.alpha = (c.alpha + dtSec * 1.4f).coerceAtMost(1f)
            }

            c.stateTimerMs -= clampedDt
            c.bobPhase += dtSec * 3.8f

            if (c.state == "perched") {
                c.wingPhase += dtSec * 2.2f
                val pBlock = BlockId.fromInt(world.blocks[c.perchTileY * world.width + c.perchTileX])
                if (pBlock == BlockId.AIR || c.stateTimerMs <= 0f || c.despawning) {
                    c.state = "flying"
                    c.stateTimerMs = 2600f + Random.nextFloat() * 3400f
                    c.vx = (if (Random.nextFloat() < 0.5f) -1f else 1f) * (24f + Random.nextFloat() * 26f)
                    c.vy = -18f - Random.nextFloat() * 16f
                    c.facing = if (c.vx >= 0f) 1 else -1
                }
                i--
                continue
            }

            if (c.state == "perching_approach") {
                c.wingPhase += dtSec * 16f
                val dx = c.perchX - c.x
                val dy = c.perchY - c.y
                val dist = hypot(dx, dy)
                val pBlock = BlockId.fromInt(world.blocks[c.perchTileY * world.width + c.perchTileX])
                if (pBlock == BlockId.AIR) {
                    c.state = "flying"
                    c.stateTimerMs = 2400f
                    i--
                    continue
                }
                if (dist <= 3.5f) {
                    c.x = c.perchX
                    c.y = c.perchY
                    c.vx = 0f
                    c.vy = 0f
                    c.state = "perched"
                    c.stateTimerMs = 2800f + Random.nextFloat() * 4200f
                    i--
                    continue
                }
                val approachSpeed = 38f
                c.vx = (dx / dist) * approachSpeed
                c.vy = (dy / dist) * approachSpeed
                c.x += c.vx * dtSec
                c.y += c.vy * dtSec
                if (abs(c.vx) > 1f) c.facing = if (c.vx >= 0f) 1 else -1
                i--
                continue
            }

            when (c.kind) {
                AmbientCritterKind.DRAGONFLY -> {
                    c.wingPhase += dtSec * 34f
                    if (c.stateTimerMs <= 0f) {
                        if (c.state == "hovering") {
                            c.state = "flying"
                            c.stateTimerMs = 550f + Random.nextFloat() * 750f
                            val angle = (Random.nextFloat() - 0.5f) * 0.9f
                            val dir = if (Random.nextFloat() < 0.5f) -1f else 1f
                            val speed = 58f + Random.nextFloat() * 32f
                            c.vx = cos(angle) * speed * dir
                            c.vy = sin(angle) * speed * 0.45f
                        } else {
                            c.state = "hovering"
                            c.stateTimerMs = 650f + Random.nextFloat() * 1100f
                            c.vx *= 0.12f
                            c.vy *= 0.12f
                        }
                    }
                }
                AmbientCritterKind.DESERT_HAWK -> {
                    c.wingPhase += dtSec * (if (c.state == "gliding") 3.5f else 10f)
                    if (c.stateTimerMs <= 0f) {
                        c.state = if (Random.nextFloat() < 0.72f) "gliding" else "flying"
                        c.stateTimerMs = 2400f + Random.nextFloat() * 3200f
                        val dir = if (Random.nextFloat() < 0.35f) -c.facing else c.facing
                        c.vx = dir * (34f + Random.nextFloat() * 18f)
                        c.vy = (Random.nextFloat() - 0.48f) * 10f
                    }
                    c.vy = sin(c.bobPhase * 0.65f) * 7f
                }
                AmbientCritterKind.SONGBIRD,
                AmbientCritterKind.SNOW_BUNTING,
                AmbientCritterKind.OWL,
                AmbientCritterKind.SNOWY_OWL -> {
                    val isOwl = c.kind == AmbientCritterKind.OWL || c.kind == AmbientCritterKind.SNOWY_OWL
                    c.wingPhase += dtSec * (if (isOwl) 11.5f else 18.5f)
                    if (c.stateTimerMs <= 0f) {
                        if (!c.despawning && Random.nextFloat() < 0.65f && tryAcquireNearbyPerch(world, c)) {
                            i--
                            continue
                        }
                        c.state = "flying"
                        c.stateTimerMs = 1800f + Random.nextFloat() * 2600f
                        val dir = if (Random.nextFloat() < 0.30f) -c.facing else c.facing
                        val speed = if (isOwl) 32f + Random.nextFloat() * 16f else 44f + Random.nextFloat() * 22f
                        c.vx = dir * speed
                        c.vy = (Random.nextFloat() - 0.5f) * 18f
                    }
                    c.vy += sin(c.bobPhase * 1.4f) * 9f * dtSec
                }
                AmbientCritterKind.BUTTERFLY,
                AmbientCritterKind.LUNA_MOTH,
                AmbientCritterKind.CRYSTAL_MOTH -> {
                    c.wingPhase += dtSec * 14.5f
                    if (c.stateTimerMs <= 0f) {
                        if (!c.despawning && Random.nextFloat() < 0.48f && tryAcquireNearbyPerch(world, c)) {
                            i--
                            continue
                        }
                        c.state = "flying"
                        c.stateTimerMs = 1200f + Random.nextFloat() * 1900f
                        val dir = if (Random.nextFloat() < 0.40f) -c.facing else c.facing
                        c.vx = dir * (16f + Random.nextFloat() * 18f)
                        c.vy = (Random.nextFloat() - 0.5f) * 14f
                    }
                    c.vy = sin(c.bobPhase * 2.1f) * 14f
                }
                else -> {
                    val isBat = c.kind == AmbientCritterKind.DESERT_BAT
                    c.wingPhase += dtSec * (if (isBat) 21f else 9.5f)
                    if (c.stateTimerMs <= 0f) {
                        c.state = "flying"
                        c.stateTimerMs = 1400f + Random.nextFloat() * 2200f
                        val dir = if (Random.nextFloat() < 0.45f) -c.facing else c.facing
                        val speed = if (isBat) 42f + Random.nextFloat() * 22f else 12f + Random.nextFloat() * 14f
                        c.vx = dir * speed
                        c.vy = (Random.nextFloat() - 0.5f) * (if (isBat) 20f else 10f)
                    }
                    c.vy = sin(c.bobPhase * (if (isBat) 2.6f else 1.3f)) * (if (isBat) 16f else 8f)
                }
            }

            val nextX = c.x + c.vx * dtSec
            val nextY = c.y + c.vy * dtSec
            val checkTx = floor(nextX / TILE_SIZE).toInt().coerceIn(1, world.width - 2)
            val checkTy = floor(nextY / TILE_SIZE).toInt().coerceIn(1, world.height - 2)
            val surfY = world.surfaceHeights[checkTx] * TILE_SIZE.toFloat()

            val isSubterranean = c.kind == AmbientCritterKind.CRYSTAL_MOTH ||
                c.kind == AmbientCritterKind.SPORE_DRIFTER ||
                c.kind == AmbientCritterKind.EMBER_WISP

            if (!isSubterranean) {
                val minSkyY = if (c.kind == AmbientCritterKind.DESERT_HAWK) surfY - TILE_SIZE * 14f else surfY - TILE_SIZE * 9f
                val maxGroundY = surfY - TILE_SIZE * 1.15f
                if (nextY > maxGroundY) {
                    c.vy = -abs(c.vy) - 14f
                } else if (nextY < minSkyY) {
                    c.vy = abs(c.vy) + 10f
                }
            }

            val blockAtNext = BlockId.fromInt(world.blocks[checkTy * world.width + checkTx])
            if (blockAtNext != BlockId.AIR && !isPerchableFloraOrCrownBlock(blockAtNext)) {
                c.vx = -c.vx
                c.vy = -c.vy * 0.8f - 8f
            } else {
                c.x = nextX
                c.y = nextY
            }

            if (abs(c.vx) > 1.2f) {
                c.facing = if (c.vx >= 0f) 1 else -1
            }

            i--
        }
    }

    private fun tryAcquireNearbyPerch(world: WorldBuffers, c: AmbientCritterEntity): Boolean {
        if (!canSpeciesPerch(c.kind)) return false
        val baseTx = floor(c.x / TILE_SIZE).toInt()
        val baseTy = floor(c.y / TILE_SIZE).toInt()
        for (attempt in 0 until 10) {
            val tx = baseTx + floor((Random.nextFloat() - 0.5f) * 14f).toInt()
            val ty = baseTy + floor((Random.nextFloat() - 0.35f) * 12f).toInt()
            if (tx !in 2 until world.width - 2 || ty !in 3 until world.height - 2) continue
            val bId = BlockId.fromInt(world.blocks[ty * world.width + tx])
            if (!isPerchableFloraOrCrownBlock(bId)) continue
            val aboveId = BlockId.fromInt(world.blocks[(ty - 1) * world.width + tx])
            if (aboveId != BlockId.AIR) continue

            c.perchTileX = tx
            c.perchTileY = ty
            c.perchX = (tx + 0.25f + Random.nextFloat() * 0.5f) * TILE_SIZE
            c.perchY = ty * TILE_SIZE - 2f
            c.state = "perching_approach"
            c.stateTimerMs = 3500f
            return true
        }
        return false
    }

    private fun trySpawnCritterNearViewport(
        world: WorldBuffers,
        cameraCenterX: Float,
        cameraCenterY: Float,
        viewWorldW: Float,
        viewWorldH: Float,
        isDaytime: Boolean
    ) {
        val spawnX = cameraCenterX + (Random.nextFloat() - 0.5f) * (viewWorldW + 180f)
        val spawnY = cameraCenterY + (Random.nextFloat() - 0.5f) * (viewWorldH + 120f)
        val tx = floor(spawnX / TILE_SIZE).toInt()
        val ty = floor(spawnY / TILE_SIZE).toInt()
        if (tx !in 4 until world.width - 4 || ty !in 4 until world.height - 4) return

        val surfTy = world.surfaceHeights[tx]
        val biome = WorldEngine.getBiomeAtTile(tx, ty, world.width, world.height, world.desertOnWest)
        val isUnderground = biome == BiomeId.CRYSTAL_GROTTOS ||
            biome == BiomeId.MYCELIAL_ABYSS ||
            biome == BiomeId.OBSIDIAN_UNDERWORLD

        val finalY: Float
        if (isUnderground) {
            if (ty <= surfTy + 6) return
            if (BlockId.fromInt(world.blocks[ty * world.width + tx]) != BlockId.AIR) return
            finalY = spawnY
        } else {
            val skyOffsetTiles = 2f + Random.nextFloat() * 7f
            val targetTy = max(4, floor(surfTy - skyOffsetTiles).toInt())
            if (abs(targetTy * TILE_SIZE - cameraCenterY) > viewWorldH * 0.8f + 140f) return
            if (BlockId.fromInt(world.blocks[targetTy * world.width + tx]) != BlockId.AIR) return
            finalY = targetTy * TILE_SIZE + Random.nextFloat() * TILE_SIZE
        }

        val kind = pickSpeciesForBiomeAndTime(biome, isDaytime)
        val dir = if (Random.nextFloat() < 0.5f) 1 else -1
        val speed = when (kind) {
            AmbientCritterKind.DRAGONFLY -> 52f
            AmbientCritterKind.SONGBIRD, AmbientCritterKind.SNOW_BUNTING, AmbientCritterKind.DESERT_BAT -> 40f
            AmbientCritterKind.DESERT_HAWK -> 34f
            else -> 18f
        }

        critters.add(
            AmbientCritterEntity(
                id = nextId++,
                kind = kind,
                variant = Random.nextInt(3),
                x = spawnX,
                y = finalY,
                vx = dir * speed,
                vy = (Random.nextFloat() - 0.5f) * 10f,
                facing = dir,
                state = if (kind == AmbientCritterKind.DESERT_HAWK) "gliding" else "flying",
                stateTimerMs = 1200f + Random.nextFloat() * 2400f,
                wingPhase = Random.nextFloat() * (PI.toFloat() * 2f),
                bobPhase = Random.nextFloat() * (PI.toFloat() * 2f),
                perchX = spawnX,
                perchY = finalY,
                perchTileX = tx,
                perchTileY = ty,
                alpha = 0.05f,
                despawning = false
            )
        )
    }

    fun DrawScope.renderAmbientWildlife(
        camLeftWorldX: Float,
        camTopWorldY: Float,
        scale: Float,
        viewWorldW: Float,
        viewWorldH: Float,
        world: WorldBuffers? = null
    ) {
        if (critters.isEmpty()) return
        val camCenterX = camLeftWorldX + viewWorldW * 0.5f
        val camCenterY = camTopWorldY + viewWorldH * 0.5f
        val halfW = viewWorldW * 0.5f + 48f
        val halfH = viewWorldH * 0.5f + 48f

        for (c in critters) {
            if (abs(c.x - camCenterX) > halfW || abs(c.y - camCenterY) > halfH) continue
            val a = c.alpha.coerceIn(0f, 1f)
            if (a <= 0.01f) continue

            val basePx = round(c.x)
            val basePy = round(c.y)

            val isBioluminescent = c.kind == AmbientCritterKind.FIREFLY ||
                c.kind == AmbientCritterKind.CRYSTAL_MOTH ||
                c.kind == AmbientCritterKind.SPORE_DRIFTER ||
                c.kind == AmbientCritterKind.EMBER_WISP

            val critterShade = if (isBioluminescent || world == null) {
                1.0f
            } else {
                val tx = floor(c.x / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
                val ty = floor(c.y / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
                val idx = ty * world.width + tx
                world.getEffectiveTileLight(idx, tx, ty).coerceIn(0.16f, 1.0f).pow(0.80f)
            }

            fun pxRect(dx: Float, dy: Float, w: Float, h: Float, col: Color) {
                val sx = (basePx + dx - camLeftWorldX) * scale
                val sy = (basePy + dy - camTopWorldY) * scale
                val shadedCol = if (col == OUTLINE_COLOR || critterShade >= 0.99f) {
                    col.copy(alpha = (col.alpha * a).coerceIn(0f, 1f))
                } else {
                    Color(
                        red = (col.red * critterShade).coerceIn(0f, 1f),
                        green = (col.green * critterShade).coerceIn(0f, 1f),
                        blue = (col.blue * critterShade).coerceIn(0f, 1f),
                        alpha = (col.alpha * a).coerceIn(0f, 1f)
                    )
                }
                drawRect(
                    color = shadedCol,
                    topLeft = Offset(sx, sy),
                    size = Size(w * scale, h * scale)
                )
            }

            when (c.kind) {
                AmbientCritterKind.BUTTERFLY,
                AmbientCritterKind.LUNA_MOTH,
                AmbientCritterKind.CRYSTAL_MOTH -> {
                    val flap = if (c.state == "perched") 0.35f else sin(c.wingPhase)
                    val (primary, accent) = when (c.kind) {
                        AmbientCritterKind.LUNA_MOTH -> Color(0xFF86EFAC) to Color(0xFFDCFCE7)
                        AmbientCritterKind.CRYSTAL_MOTH -> {
                            val p = if (c.variant == 0) Color(0xFF38BDF8) else Color(0xFFC084FC)
                            p to Color(0xFFE0F2FE)
                        }
                        else -> when (c.variant) {
                            1 -> Color(0xFFFACC15) to Color(0xFFFEF08A)
                            2 -> Color(0xFF38BDF8) to Color(0xFFBAE6FD)
                            else -> Color(0xFFF97316) to Color(0xFFFDE047)
                        }
                    }
                    if (c.kind == AmbientCritterKind.CRYSTAL_MOTH) {
                        pxRect(-4f, -4f, 9f, 9f, primary.copy(alpha = 0.22f))
                    }
                    val wingLift = if (flap >= 0f) -2f else 1f
                    val wingSpan = if (abs(flap) > 0.35f) 3f else 2f
                    pxRect(-1f, -1f, 3f, 3f, OUTLINE_COLOR)
                    pxRect(-wingSpan - 1f, wingLift - 1f, wingSpan * 2f + 3f, 4f, OUTLINE_COLOR)
                    pxRect(-wingSpan, wingLift, wingSpan * 2f + 1f, 2f, primary)
                    pxRect(if (c.facing > 0) 1f else -wingSpan, wingLift, 1f, 1f, accent)
                    pxRect(0f, 0f, 1f, 2f, OUTLINE_COLOR)
                }

                AmbientCritterKind.DRAGONFLY -> {
                    val bodyCol = when (c.variant) {
                        0 -> Color(0xFF14B8A6)
                        1 -> Color(0xFF38BDF8)
                        else -> Color(0xFFF59E0B)
                    }
                    val wingBuzz = if (sin(c.wingPhase) >= 0f) -1f else 0f
                    pxRect(-4f, -1f, 9f, 3f, OUTLINE_COLOR)
                    pxRect(-1f, -2f + wingBuzz, 3f, 1f, Color(0xFFE0F2FE))
                    pxRect(0f, 1f - wingBuzz, 2f, 1f, Color(0xFFE0F2FE))
                    pxRect(-3f, 0f, 7f, 1f, bodyCol)
                    pxRect(c.facing * 3f, 0f, 1f, 1f, Color(0xFFFEF08A))
                }

                AmbientCritterKind.FIREFLY, AmbientCritterKind.EMBER_WISP -> {
                    val isEmber = c.kind == AmbientCritterKind.EMBER_WISP
                    val pulse = 0.55f + 0.45f * sin(c.wingPhase * 0.8f + c.bobPhase)
                    val haloCol = if (isEmber) Color(0xFFFB923C).copy(alpha = 0.28f * pulse) else Color(0xFFBEF264).copy(alpha = 0.28f * pulse)
                    pxRect(-3f, -3f, 7f, 7f, haloCol)
                    pxRect(-1f, -2f, 3f, 4f, OUTLINE_COLOR)
                    pxRect(-1f, -1f, 3f, 1f, if (isEmber) Color(0xFF7C2D12) else Color(0xFF334155))
                    pxRect(0f, 0f, 1f, 2f, if (isEmber) Color(0xFFFDE047) else Color(0xFFBEF264))
                }

                AmbientCritterKind.SPORE_DRIFTER -> {
                    val pulse = 0.6f + 0.4f * sin(c.bobPhase * 1.4f)
                    val isTeal = c.variant % 2 == 0
                    val capCol = if (isTeal) Color(0xFF2DD4BF) else Color(0xFFE879F9)
                    val rimCol = if (isTeal) Color(0xFF99F6E4) else Color(0xFFF5D0FE)
                    pxRect(-4f, -4f, 9f, 9f, capCol.copy(alpha = 0.22f * pulse))
                    pxRect(-2f, -3f, 5f, 4f, OUTLINE_COLOR)
                    pxRect(-1f, 1f, 3f, 2f, OUTLINE_COLOR)
                    pxRect(-1f, -2f, 3f, 2f, capCol)
                    pxRect(0f, -2f, 1f, 1f, rimCol)
                    val sway = if (sin(c.wingPhase * 0.5f) >= 0f) 1f else 0f
                    pxRect(-1f + sway, 1f, 1f, 2f, capCol)
                    pxRect(1f - sway, 1f, 1f, 1f, capCol)
                }

                AmbientCritterKind.SONGBIRD, AmbientCritterKind.SNOW_BUNTING -> {
                    val (plumage, belly) = when {
                        c.kind == AmbientCritterKind.SNOW_BUNTING -> Color(0xFFF8FAFC) to Color(0xFF94A3B8)
                        c.variant == 1 -> Color(0xFF3B82F6) to Color(0xFFE2E8F0)
                        c.variant == 2 -> Color(0xFFEAB308) to Color(0xFFFEF08A)
                        else -> Color(0xFFEF4444) to Color(0xFFFCA5A5)
                    }
                    pxRect(-3f, -3f, 7f, 5f, OUTLINE_COLOR)
                    pxRect(-2f, -2f, 5f, 3f, plumage)
                    pxRect(-1f, 0f, 3f, 1f, belly)
                    pxRect(c.facing * 3f, -1f, 1f, 1f, Color(0xFFF59E0B))
                    pxRect(c.facing * 1f, -2f, 1f, 1f, OUTLINE_COLOR)
                    if (c.state != "perched") {
                        val wingUp = sin(c.wingPhase) >= 0f
                        pxRect(-1f, if (wingUp) -5f else 1f, 3f, 2f, OUTLINE_COLOR)
                        pxRect(0f, if (wingUp) -4f else 1f, 2f, 1f, plumage)
                    }
                }

                AmbientCritterKind.OWL, AmbientCritterKind.SNOWY_OWL -> {
                    val isSnowy = c.kind == AmbientCritterKind.SNOWY_OWL
                    val bodyCol = if (isSnowy) Color(0xFFF1F5F9) else Color(0xFF78350F)
                    val chestCol = if (isSnowy) Color(0xFFCBD5E1) else Color(0xFFB45309)
                    pxRect(-3f, -4f, 7f, 7f, OUTLINE_COLOR)
                    pxRect(-2f, -3f, 5f, 5f, bodyCol)
                    pxRect(-1f, -1f, 3f, 3f, chestCol)
                    pxRect(-1f, -2f, 1f, 1f, Color(0xFFFACC15))
                    pxRect(1f, -2f, 1f, 1f, Color(0xFFFACC15))
                    if (c.state != "perched") {
                        val wingY = if (sin(c.wingPhase) >= 0f) -3f else -1f
                        pxRect(-6f, wingY - 1f, 3f, 3f, OUTLINE_COLOR)
                        pxRect(4f, wingY - 1f, 3f, 3f, OUTLINE_COLOR)
                        pxRect(-5f, wingY, 2f, 1f, bodyCol)
                        pxRect(4f, wingY, 2f, 1f, bodyCol)
                    }
                }

                AmbientCritterKind.DESERT_HAWK -> {
                    val bodyCol = Color(0xFF92400E)
                    pxRect(-4f, -3f, 9f, 5f, OUTLINE_COLOR)
                    pxRect(-3f, -2f, 7f, 3f, bodyCol)
                    pxRect(-1f, 0f, 3f, 1f, Color(0xFFFEF3C7))
                    pxRect(c.facing * 4f, -1f, 1f, 2f, Color(0xFFFBBF24))
                    if (c.state != "perched") {
                        val wingLift = when {
                            c.state == "gliding" -> -1f
                            sin(c.wingPhase) >= 0f -> -3f
                            else -> 1f
                        }
                        pxRect(-7f, wingLift - 1f, 15f, 3f, OUTLINE_COLOR)
                        pxRect(-6f, wingLift, 13f, 1f, bodyCol)
                    }
                }

                AmbientCritterKind.DESERT_BAT -> {
                    val wingLift = if (sin(c.wingPhase) >= 0f) -2f else 1f
                    pxRect(-4f, wingLift - 1f, 9f, 3f, OUTLINE_COLOR)
                    pxRect(-1f, -2f, 3f, 4f, OUTLINE_COLOR)
                    pxRect(-3f, wingLift, 7f, 1f, Color(0xFF475569))
                    pxRect(0f, -1f, 1f, 2f, Color(0xFF475569))
                    pxRect(if (c.facing > 0) 1f else -1f, -1f, 1f, 1f, Color(0xFFF97316))
                }
            }
        }
    }
}
