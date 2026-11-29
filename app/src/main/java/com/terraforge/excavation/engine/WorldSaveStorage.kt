package com.terraforge.excavation.engine

import android.content.Context
import com.terraforge.excavation.model.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.min

/**
 * Local compressed world save storage (app-private internal filesDir).
 * Stores world tile/sub-pixel buffers in a GZIP-compressed binary archive (`world_save_v2.bin.gz`)
 * alongside compact JSON metadata (`world_meta_v2.json`), with automatic migration from legacy
 * SharedPreferences snapshots. Audio preferences are intentionally omitted.
 */
object WorldSaveStorage {
    private const val PREFS_NAME = "terraforge_prefs"
    private const val KEY_CHAR_CUSTOM = "char_custom"
    private const val KEY_UI_SCALE = "ui_scale_percent"
    private const val KEY_SAVED_WORLD_NAME = "saved_world_name"
    private const val KEY_LEGACY_SAVED_WORLD = "saved_world"

    private const val WORLD_BIN_FILENAME = "world_save_v2.bin.gz"
    private const val WORLD_META_FILENAME = "world_meta_v2.json"
    private const val MAGIC_HEADER = 0x54465332 // "TFS2"
    private const val FORMAT_VERSION = 2

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    private data class LegacySavedWorldSnapshot(
        val worldName: String = "Verdant Hollow",
        val worldSeed: Int = 42815,
        val player: PlayerState = PlayerState(),
        val inventory: List<InventorySlot?> = emptyList(),
        val blocks: List<Int> = emptyList(),
        val walls: List<Int> = emptyList(),
        val naturalWalls: List<Int> = emptyList(),
        val destroyedCounts: List<Int> = emptyList(),
        val pixelRows: List<Int> = emptyList(),
        val sandOverlayRows: List<Int> = emptyList(),
        val fluidRows: List<Int> = emptyList(),
        val floraMeta: List<Int> = emptyList(),
        val fluids: List<Float> = emptyList(),
        val fluidTypes: List<Int> = emptyList(),
        val explored: List<Int> = emptyList(),
        val containerStorage: Map<String, List<InventorySlot?>> = emptyMap()
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun worldBinFile(context: Context) = File(context.filesDir, WORLD_BIN_FILENAME)
    private fun worldMetaFile(context: Context) = File(context.filesDir, WORLD_META_FILENAME)

    fun loadCharacterCustomization(context: Context): CharacterCustomization {
        val raw = prefs(context).getString(KEY_CHAR_CUSTOM, null) ?: return CharacterCustomization()
        return try {
            json.decodeFromString<CharacterCustomization>(raw)
        } catch (_: Exception) {
            CharacterCustomization()
        }
    }

    fun saveCharacterCustomization(context: Context, custom: CharacterCustomization) {
        try {
            prefs(context).edit().putString(KEY_CHAR_CUSTOM, json.encodeToString(custom)).apply()
        } catch (_: Exception) {
        }
    }

    fun loadUiScalePercent(context: Context): Int {
        return prefs(context).getInt(KEY_UI_SCALE, 100).coerceIn(60, 140)
    }

    fun saveUiScalePercent(context: Context, percent: Int) {
        prefs(context).edit().putInt(KEY_UI_SCALE, percent.coerceIn(60, 140)).apply()
    }

    fun hasSavedWorld(context: Context): Boolean {
        val hasV2 = worldBinFile(context).exists() && worldMetaFile(context).exists()
        if (hasV2) return true
        val legacyRaw = prefs(context).getString(KEY_LEGACY_SAVED_WORLD, null)
        return !legacyRaw.isNullOrBlank()
    }

    fun getSavedWorldName(context: Context): String {
        val cached = prefs(context).getString(KEY_SAVED_WORLD_NAME, "") ?: ""
        if (cached.isNotBlank()) return cached
        val metaFile = worldMetaFile(context)
        if (metaFile.exists()) {
            try {
                val meta = json.decodeFromString<WorldSaveMetadata>(metaFile.readText())
                if (meta.worldName.isNotBlank()) return meta.worldName
            } catch (_: Exception) {
            }
        }
        return ""
    }

    fun saveWorld(context: Context, world: WorldBuffers, metadata: WorldSaveMetadata): Boolean {
        return try {
            val binTmp = File(context.filesDir, "$WORLD_BIN_FILENAME.tmp")
            val metaTmp = File(context.filesDir, "$WORLD_META_FILENAME.tmp")
            val binTarget = worldBinFile(context)
            val metaTarget = worldMetaFile(context)

            DataOutputStream(
                BufferedOutputStream(
                    GZIPOutputStream(FileOutputStream(binTmp)),
                    16384
                )
            ).use { out ->
                out.writeInt(MAGIC_HEADER)
                out.writeInt(FORMAT_VERSION)
                out.writeInt(world.seed)
                out.writeInt(world.width)
                out.writeInt(world.height)
                out.writeBoolean(world.desertOnWest)
                out.writeFloat(world.spawnX)
                out.writeFloat(world.spawnY)

                val total = world.totalTiles
                for (i in 0 until total) out.writeByte(world.blocks[i] and 0xFF)
                for (i in 0 until total) out.writeByte(world.walls[i] and 0xFF)
                for (i in 0 until total) out.writeByte(world.naturalWalls[i] and 0xFF)
                for (i in 0 until total) out.writeByte(world.destroyedPixelCounts[i] and 0xFF)

                val rowCount = world.pixelRows.size
                for (i in 0 until rowCount) out.writeByte(world.pixelRows[i] and 0xFF)
                for (i in 0 until rowCount) out.writeByte(world.sandOverlayRows[i] and 0xFF)
                for (i in 0 until rowCount) out.writeByte(world.fluidRows[i] and 0xFF)

                for (i in 0 until total) out.writeInt(world.floraMeta[i])
                for (i in 0 until total) out.writeByte(world.fluidTypes[i] and 0xFF)
                for (i in 0 until total) out.writeByte(world.explored[i] and 0xFF)
                for (tx in 0 until world.width) out.writeShort(world.surfaceHeights[tx])
                out.flush()
            }

            metaTmp.writeText(json.encodeToString(metadata))

            if (binTarget.exists()) binTarget.delete()
            if (!binTmp.renameTo(binTarget)) {
                binTmp.copyTo(binTarget, overwrite = true)
                binTmp.delete()
            }

            if (metaTarget.exists()) metaTarget.delete()
            if (!metaTmp.renameTo(metaTarget)) {
                metaTmp.copyTo(metaTarget, overwrite = true)
                metaTmp.delete()
            }

            // Update lightweight index name and clean any obsolete legacy SharedPreferences blob
            prefs(context).edit()
                .putString(KEY_SAVED_WORLD_NAME, metadata.worldName)
                .remove(KEY_LEGACY_SAVED_WORLD)
                .apply()

            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadWorld(context: Context): Pair<WorldBuffers, WorldSaveMetadata>? {
        val binFile = worldBinFile(context)
        val metaFile = worldMetaFile(context)

        if (binFile.exists() && metaFile.exists()) {
            try {
                val meta = json.decodeFromString<WorldSaveMetadata>(metaFile.readText())
                val world = DataInputStream(
                    BufferedInputStream(
                        GZIPInputStream(FileInputStream(binFile)),
                        16384
                    )
                ).use { inp ->
                    val magic = inp.readInt()
                    val version = inp.readInt()
                    if (magic != MAGIC_HEADER || version != FORMAT_VERSION) return null

                    val seed = inp.readInt()
                    val width = inp.readInt()
                    val height = inp.readInt()
                    if (width != WORLD_WIDTH || height != WORLD_HEIGHT) return null

                    val desertOnWest = inp.readBoolean()
                    val spawnX = inp.readFloat()
                    val spawnY = inp.readFloat()

                    val w = WorldBuffers(width, height)
                    w.seed = seed
                    w.desertOnWest = desertOnWest
                    w.spawnX = spawnX
                    w.spawnY = spawnY

                    val total = w.totalTiles
                    for (i in 0 until total) w.blocks[i] = inp.readUnsignedByte()
                    for (i in 0 until total) w.walls[i] = inp.readUnsignedByte()
                    for (i in 0 until total) w.naturalWalls[i] = inp.readUnsignedByte()
                    for (i in 0 until total) w.destroyedPixelCounts[i] = inp.readUnsignedByte()

                    val rowCount = w.pixelRows.size
                    for (i in 0 until rowCount) w.pixelRows[i] = inp.readUnsignedByte()
                    for (i in 0 until rowCount) w.sandOverlayRows[i] = inp.readUnsignedByte()
                    for (i in 0 until rowCount) w.fluidRows[i] = inp.readUnsignedByte()

                    for (i in 0 until total) w.floraMeta[i] = inp.readInt()
                    for (i in 0 until total) w.fluidTypes[i] = inp.readUnsignedByte()
                    for (i in 0 until total) w.explored[i] = inp.readUnsignedByte()
                    for (tx in 0 until width) w.surfaceHeights[tx] = inp.readUnsignedShort()

                    // Recompute derived fluid ratios from sub-pixel rows
                    for (i in 0 until total) {
                        w.syncTileFluidRatio(i)
                    }
                    w
                }

                // Ensure 1-tile perimeter bedrock frame & edge portal reservations are intact
                WorldParityEngine.stampWorldBorderFrame(world, convertLegacyInnerBedrock = false)
                if (meta.edgePortals.isNotEmpty()) {
                    world.edgePortals.clear()
                    world.edgePortals.addAll(meta.edgePortals)
                } else {
                    WorldParityEngine.buildMapEdgePortalReservations(world)
                }
                world.markAllChunksDirty()
                return world to meta
            } catch (_: Exception) {
                // Fall through to legacy check if v2 files were corrupted
            }
        }

        return tryMigrateLegacySharedPrefsSave(context)
    }

    private fun tryMigrateLegacySharedPrefsSave(context: Context): Pair<WorldBuffers, WorldSaveMetadata>? {
        val raw = prefs(context).getString(KEY_LEGACY_SAVED_WORLD, null) ?: return null
        return try {
            val snap = json.decodeFromString<LegacySavedWorldSnapshot>(raw)
            if (snap.blocks.size != TOTAL_WORLD_TILES) return null

            val w = WorldBuffers(WORLD_WIDTH, WORLD_HEIGHT)
            w.seed = snap.worldSeed
            w.desertOnWest = WorldEngine.isDesertOnWestForSeed(snap.worldSeed)

            for (i in 0 until min(w.totalTiles, snap.blocks.size)) {
                val rawBlock = snap.blocks[i]
                var fMeta = snap.floraMeta.getOrElse(i) { 0 }
                if (rawBlock == BlockId.GRASS.id) {
                    w.blocks[i] = BlockId.DIRT.id
                    val variant = (i * 13) and 0x03
                    fMeta = (fMeta and (WorldEngine.GRASS_OVERLAY_BIT or WorldEngine.GRASS_FLORA_MASK).inv()) or
                        WorldEngine.GRASS_OVERLAY_BIT or
                        (variant shl WorldEngine.GRASS_FLORA_SHIFT)
                } else {
                    w.blocks[i] = rawBlock
                }
                w.walls[i] = snap.walls.getOrElse(i) { 0 }
                w.naturalWalls[i] = snap.naturalWalls.getOrElse(i) { w.walls[i] }
                w.destroyedPixelCounts[i] = snap.destroyedCounts.getOrElse(i) { 0 }
                w.floraMeta[i] = fMeta
                w.fluids[i] = snap.fluids.getOrElse(i) { 0f }
                w.fluidTypes[i] = snap.fluidTypes.getOrElse(i) { 0 }
                w.explored[i] = snap.explored.getOrElse(i) { 0 }
            }

            for (i in 0 until min(w.pixelRows.size, snap.pixelRows.size)) {
                w.pixelRows[i] = snap.pixelRows[i]
                w.sandOverlayRows[i] = snap.sandOverlayRows.getOrElse(i) { 0 }
                w.fluidRows[i] = snap.fluidRows.getOrElse(i) { 0 }
            }

            if (snap.fluidRows.isEmpty()) {
                for (i in 0 until w.totalTiles) {
                    val fType = FluidType.fromInt(w.fluidTypes[i])
                    if (w.fluids[i] > 0.01f && fType != FluidType.NONE) {
                        w.setTileFluidVolume(i, fType, w.fluids[i])
                    }
                }
            } else {
                for (i in 0 until w.totalTiles) {
                    w.syncTileFluidRatio(i)
                }
            }

            for (tx in 0 until w.width) {
                var sy = 57
                for (ty in 8 until w.height) {
                    val bId = BlockId.fromInt(w.blocks[ty * w.width + tx])
                    if (bId != BlockId.AIR && bId != BlockId.LEAVES && bId != BlockId.WOOD &&
                        bId != BlockId.BERRY_BUSH && bId != BlockId.CACTUS
                    ) {
                        sy = ty
                        break
                    }
                }
                w.surfaceHeights[tx] = sy
            }

            w.spawnX = snap.player.spawnX
            w.spawnY = snap.player.spawnY

            // Upgrade legacy 4-row bedrock floor into 1-tile 4-edge perimeter border frame
            WorldParityEngine.stampWorldBorderFrame(w, convertLegacyInnerBedrock = true)
            WorldParityEngine.buildMapEdgePortalReservations(w)
            w.markAllChunksDirty()

            val migratedMeta = WorldSaveMetadata(
                formatVersion = FORMAT_VERSION,
                worldName = snap.worldName,
                worldSeed = snap.worldSeed,
                worldTime = 0.44f,
                activeWeather = WeatherId.CLEAR,
                desertOnWest = w.desertOnWest,
                player = snap.player,
                inventory = snap.inventory,
                selectedHotbarIdx = 0,
                cameraZoom = 1.65f,
                unlockedWorldTier = 0,
                defeatedBossIds = emptyList(),
                containerStorage = snap.containerStorage,
                edgePortals = w.edgePortals.toList()
            )

            // Persist immediately in v2 format and remove legacy SharedPreferences blob
            saveWorld(context, w, migratedMeta)
            w to migratedMeta
        } catch (_: Exception) {
            null
        }
    }

    fun deleteSavedWorld(context: Context) {
        try {
            worldBinFile(context).delete()
            worldMetaFile(context).delete()
            prefs(context).edit()
                .remove(KEY_SAVED_WORLD_NAME)
                .remove(KEY_LEGACY_SAVED_WORLD)
                .apply()
        } catch (_: Exception) {
        }
    }
}
