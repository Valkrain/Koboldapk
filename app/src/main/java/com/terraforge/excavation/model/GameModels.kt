package com.terraforge.excavation.model

import kotlinx.serialization.Serializable

const val PIXELS_PER_BLOCK_SIDE = 8
const val PIXELS_PER_FULL_BLOCK = 64 // 8 x 8 sub-pixels per block
const val SUB_PIXEL_SIZE_PX = 2
const val TILE_SIZE = 16
const val WORLD_WIDTH = 420
const val WORLD_HEIGHT = 360
const val TOTAL_WORLD_TILES = WORLD_WIDTH * WORLD_HEIGHT
const val MAP_EDGE_PORTAL_RESERVED_TILES = 12

const val CHUNK_SIZE_TILES = 16
const val CHUNK_SIZE_PX = CHUNK_SIZE_TILES * TILE_SIZE // 256 px
const val CHUNKS_X = (WORLD_WIDTH + CHUNK_SIZE_TILES - 1) / CHUNK_SIZE_TILES // 27
const val CHUNKS_Y = (WORLD_HEIGHT + CHUNK_SIZE_TILES - 1) / CHUNK_SIZE_TILES // 23

// Minimum baseline swing stats (1-to-1 with game.ts)
const val MINIMUM_SWING_ARC_DEGREES = 20f
const val MINIMUM_SWING_REACH_TILES = 2.0f
const val MINIMUM_SWING_DAMAGE = 2
const val MINIMUM_TOOL_POWER = 6
const val MINIMUM_PIXEL_CARVE_BUDGET = 10

enum class GameScreenState {
    TITLE_MENU,
    CHARACTER_CREATOR,
    SETTLING_WATER,
    PLAYING
}

enum class DrawerTab(val label: String) {
    INVENTORY("Inventory & Craft"),
    REFORGE("Modifiers"),
    BOSS_FRAMEWORK("Bosses (Locked)"),
    BIOMES("Biome Atlas"),
    WORLD("World & Save")
}

@Serializable
enum class BlockId(val id: Int) {
    AIR(0),
    GRASS(1),
    DIRT(2),
    STONE(3),
    SAND(4),
    SANDSTONE(5),
    SNOW(6),
    PERMAFROST(7),
    WOOD(8),
    LEAVES(9),
    COPPER_ORE(10),
    IRON_ORE(11),
    QUARTZ_CRYSTAL(12),
    MYTHRIL_ORE(13),
    FUNGAL_SOIL(14),
    SPORE_CAP(15),
    COBALT_ORE(16),
    BASALT(17),
    OBSIDIAN(18),
    INFERNAL_ORE(19),
    WOOD_PLANK(20),
    STONE_BRICK(21),
    WOOD_PLATFORM(22),
    TORCH(23),
    WORKBENCH(24),
    FURNACE(25),
    ANVIL(26),
    RUNIC_FORGE(27),
    BOSS_ALTAR(28),
    BEDROCK(29),
    GLASS(30),
    CRYO_ORE(31),
    DOOR(32),
    TABLE(33),
    CHAIR(34),
    BENCH(35),
    BED(36),
    BOOKSHELF(37),
    CHEST(38),
    CRATE(39),
    BARREL(40),
    CACTUS(41),
    BERRY_BUSH(42),
    TREE_SAPLING(43),
    PORTAL_MONOLITH(44),
    PORTAL_RIFT(45);

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromInt(value: Int): BlockId = byId[value] ?: AIR
    }
}

enum class BlockCollisionMode {
    NONE,
    SOLID,
    PLATFORM_WALKTHROUGH
}

enum class FurniturePropKind {
    WORKBENCH,
    PLATFORM,
    DOOR,
    TABLE,
    CHAIR,
    BENCH,
    BED,
    BOOKSHELF,
    CHEST,
    CRATE,
    BARREL
}

@Serializable
enum class WallId(
    val id: Int,
    val displayName: String,
    val colorHex: Long,
    val borderHex: Long,
    val isPlayerRoomWall: Boolean = false
) {
    NONE(0, "None", 0x00000000, 0x00000000, false),
    DIRT_WALL(1, "Earthen Backwall", 0xFF2E1F18, 0xFF231712, false),
    STONE_WALL(2, "Cavern Rock Wall", 0xFF27303F, 0xFF1E2530, false),
    SANDSTONE_WALL(3, "Dune Sandstone Wall", 0xFF4A2508, 0xFF381B05, false),
    ICE_WALL(4, "Glacial Wall", 0xFF0C3B5E, 0xFF082840, false),
    CRYSTAL_WALL(5, "Grotto Quartz Wall", 0xFF2B124C, 0xFF1D0B33, false),
    FUNGAL_WALL(6, "Mycelial Spore Wall", 0xFF131638, 0xFF0C0E26, false),
    BASALT_WALL(7, "Underworld Basalt Wall", 0xFF141115, 0xFF0B090C, false),
    WOOD_HOUSE_WALL(8, "Timber Shelter Wall", 0xFF4F240C, 0xFF3B1A08, true),
    BRICK_HOUSE_WALL(9, "Masonry Shelter Wall", 0xFF2D3748, 0xFF1A202C, true),
    DYNAMIC_OAK_WALL(10, "Oak Timber Wall", 0xFF583015, 0xFF3E200B, true),
    DYNAMIC_BIRCH_WALL(11, "Birch Timber Wall", 0xFF837258, 0xFF61533E, true),
    DYNAMIC_IRONWOOD_WALL(12, "Ironwood Timber Wall", 0xFF374250, 0xFF242C36, true),
    DYNAMIC_STONE_WALL(13, "Masonry Room Wall", 0xFF334155, 0xFF1E293B, true),
    DYNAMIC_DIRT_WALL(14, "Packed Loam Wall", 0xFF3E2A20, 0xFF291B14, true),
    DYNAMIC_SANDSTONE_WALL(15, "Carved Sandstone Wall", 0xFF6B3710, 0xFF4A2508, true),
    DYNAMIC_ICE_WALL(16, "Glacial Room Wall", 0xFF154E78, 0xFF0C3B5E, true),
    DYNAMIC_CRYSTAL_WALL(17, "Crystal Sanctum Wall", 0xFF3B1B66, 0xFF2B124C, true),
    DYNAMIC_FUNGAL_WALL(18, "Mycelial Room Wall", 0xFF1E2252, 0xFF131638, true),
    DYNAMIC_BASALT_WALL(19, "Basalt Sanctum Wall", 0xFF221D24, 0xFF141115, true);

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromInt(value: Int): WallId = byId[value] ?: NONE
    }
}

@Serializable
enum class FluidType(
    val id: Int,
    val displayName: String,
    val shortTag: String,
    val surfaceColorHex: Long,
    val bodyColorHex: Long,
    val crestColorHex: Long
) {
    NONE(0, "Empty", "", 0x00000000, 0xFF6E5641, 0xFF6E5641),
    WATER(1, "Water", "W", 0xFF38BDF8, 0xFF0284C7, 0xFFBAE6FD),
    ACID(2, "Acid", "A", 0xFF4ADE80, 0xFF15803D, 0xFFBBF7D0),
    MAGMA(3, "Magma", "M", 0xFFF97316, 0xFFDC2626, 0xFFFDE047);

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromInt(value: Int): FluidType = byId[value] ?: NONE
    }
}

@Serializable
enum class BiomeId(val key: String) {
    GRASSLANDS("grasslands"),
    VERDANT_FRONTIER("verdant_frontier"),
    SCORCHED_DUNES("scorched_dunes"),
    FROSTPEAK_TUNDRA("frostpeak_tundra"),
    CRYSTAL_GROTTOS("crystal_grottos"),
    MYCELIAL_ABYSS("mycelial_abyss"),
    OBSIDIAN_UNDERWORLD("obsidian_underworld")
}

@Serializable
enum class WeatherId(val key: String) {
    CLEAR("clear"),
    MONSOON_RAIN("monsoon_rain"),
    SANDSTORM("sandstorm"),
    BLIZZARD("blizzard"),
    ASHFALL("ashfall")
}

@Serializable
enum class ElementType(val label: String) {
    PHYSICAL("Physical"),
    THERMAL("Thermal"),
    CRYO("Cryo"),
    STORM("Storm"),
    CORROSIVE("Corrosive")
}

@Serializable
enum class ItemCategory {
    SWORD,
    AXE,
    PICKAXE,
    RANGED,
    EXPLOSIVE,
    UTILITY_TOOL,
    PIXEL_STACK,
    TREE_SEED,
    WALL,
    STATION,
    FURNITURE,
    MATERIAL,
    CONSUMABLE,
    ARMOR
}

@Serializable
enum class UtilityToolKind {
    BUCKET,
    SHOVEL,
    CHISEL,
    FISHING_ROD,
    SIEVE,
    WRENCH
}

data class WeatherVulnerability(
    val weather: WeatherId,
    val multiplier: Float
)

data class BlockMetadata(
    val id: BlockId,
    val name: String,
    val pixelHp: Float,
    val hardness: Int,
    val materialResistance: Float,
    val requiredWorldTier: Int = 0,
    val solid: Boolean,
    val platform: Boolean = false,
    val collisionMode: BlockCollisionMode = if (platform) BlockCollisionMode.PLATFORM_WALKTHROUGH else if (solid) BlockCollisionMode.SOLID else BlockCollisionMode.NONE,
    val contactDamage: Int = 0,
    val lightEmission: FloatArray? = null,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val accentColorHex: Long,
    val dropPixelItemId: String,
    val preferredTool: ItemCategory? = null,
    val preferredElement: ElementType? = null,
    val weatherVulnerability: WeatherVulnerability? = null,
    val isStation: Boolean = false,
    val isFurniture: Boolean = false,
    val isDoor: Boolean = false,
    val isContainer: Boolean = false,
    val isBed: Boolean = false,
    val multiTileWidth: Int = 1,
    val multiTileHeight: Int = 1
)

data class ModifierPrefix(
    val id: String,
    val name: String,
    val damageMult: Float,
    val miningSpeedMult: Float,
    val arcWidthMult: Float,
    val knockbackMult: Float,
    val elementBonus: ElementType? = null,
    val weatherSynergy: WeatherId? = null,
    val weatherBonusMult: Float = 1.0f,
    val colorHex: Long,
    val description: String
)

data class BucketToolConfig(
    val maxFluidPixels: Int = PIXELS_PER_FULL_BLOCK,
    val allowedFluids: Set<FluidType>,
    val heatProof: Boolean = false,
    val acidProof: Boolean = false,
    val isMetal: Boolean = false,
    val staveDarkHex: Long = 0xFF7A4620,
    val staveMidHex: Long = 0xFFB66F36,
    val staveLightHex: Long = 0xFFE6AE68,
    val hoopColorHex: Long = 0xFF3B342E,
    val rimHighlightHex: Long = 0xFFF3CFA0
)

data class ItemDefinition(
    val id: String,
    val name: String,
    val category: ItemCategory,
    val description: String,
    val maxStack: Int,
    val toolPower: Int = 0,
    val pixelCarveBudget: Int = 0,
    val weaponDamage: Int = 0,
    val swingArcDegrees: Float = 35f,
    val reachTiles: Float = 1.5f,
    val useTimeMs: Long = 200L,
    val element: ElementType = ElementType.PHYSICAL,
    val placesBlockId: BlockId? = null,
    val pixelsPerPlacement: Int = PIXELS_PER_FULL_BLOCK,
    val placesWallId: WallId? = null,
    val armorSlot: String? = null, // "head", "chest", "legs"
    val defenseBonus: Int = 0,
    val miningBonus: Float = 0f,
    val damageBonus: Float = 0f,
    val arcBonus: Float = 0f,
    val reachBonus: Float = 0f,
    val speedBonus: Float = 0f,
    val healAmount: Int = 0,
    val iconColorHex: Long,
    val iconAccentHex: Long,
    val spriteAssetPath: String? = null,
    val woodSpecies: Int? = null, // 0=Oak, 1=Birch, 2=Ironwood
    val furnitureKind: FurniturePropKind? = null,
    val utilityKind: UtilityToolKind? = null,
    val bucketConfig: BucketToolConfig? = null,
    val granularBonusMult: Float = 1.0f,
    val tier: Int = 0
)

@Serializable
data class FluidContainerPayload(
    val fluidType: FluidType = FluidType.NONE,
    val amountPixels: Int = 0
)

@Serializable
data class InventorySlot(
    val itemId: String,
    val count: Int,
    val modifierId: String = "standard",
    val fluidPayload: FluidContainerPayload? = null
)

data class IngredientSpec(
    val itemId: String,
    val count: Int
)

data class CraftingRecipe(
    val id: String,
    val resultItemId: String,
    val resultCount: Int,
    val ingredients: List<IngredientSpec>,
    val requiredStation: BlockId? = null,
    val requiredWorldTier: Int = 0,
    val category: String,
    val woodVariant: String? = null
)

data class BiomeDefinition(
    val id: BiomeId,
    val name: String,
    val stratum: String,
    val description: String,
    val ambientColorHex: Long,
    val skyTopColorHex: Long,
    val skyBottomColorHex: Long,
    val primaryBlocks: List<String>,
    val signatureOres: List<String>,
    val unlockTier: Int = 0,
    val hazardNote: String
)

data class WeatherDefinition(
    val id: WeatherId,
    val name: String,
    val description: String,
    val miningMultiplier: Float,
    val elementBoost: ElementType,
    val elementBoostMultiplier: Float,
    val movementSpeedMultiplier: Float,
    val particleColorHex: Long,
    val allowedBiomes: Set<BiomeId>,
    val hazeColorHex: Long,
    val hazeAlpha: Float
)

data class BossPhaseBlueprint(
    val phaseIndex: Int,
    val name: String,
    val hpThresholdRatio: Float,
    val movePattern: String,
    val speedMultiplier: Float = 1f,
    val defenseMultiplier: Float = 1f,
    val attackCooldownMs: Long = 1600L,
    val projectileType: String = "orb",
    val projectileCount: Int = 3,
    val auraColorHex: Long = 0xFF38BDF8
)

data class BossBlueprint(
    val id: String,
    val name: String,
    val title: String,
    val tier: Int,
    val targetBiome: BiomeId,
    val maxHp: Int,
    val baseDamage: Int,
    val baseDefense: Int,
    val width: Float = 48f,
    val height: Float = 48f,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val unlockDescription: String,
    val unlockedOreIds: List<BlockId> = emptyList(),
    val phases: List<BossPhaseBlueprint>
)

enum class EnemyLocomotionStyle {
    HOPPER,
    WALKER,
    FLYER
}

enum class EnemyMovementPhase {
    IDLE,
    WINDUP,
    ACTIVE,
    RECOVER
}

data class EnemyArchetypeDef(
    val id: String,
    val name: String,
    val stratumLabel: String,
    val width: Float,
    val height: Float,
    val style: EnemyLocomotionStyle,
    val maxHp: Int,
    val contactDamage: Int,
    val defense: Int,
    val speed: Float,
    val jumpVy: Float,
    val knockbackResistance: Float,
    val dropItemId: String,
    val dropMin: Int,
    val dropMax: Int,
    val darkColorHex: Long,
    val secondaryColorHex: Long,
    val primaryColorHex: Long,
    val accentColorHex: Long,
    val glowColorHex: Long? = null,
    val biomes: Set<BiomeId> = emptySet(),
    val nocturnalOnly: Boolean = false,
    val diurnalOnly: Boolean = false
)

data class EnemyEntity(
    val id: String,
    val archetypeId: String,
    val name: String,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    val width: Float = 18f,
    val height: Float = 14f,
    val style: EnemyLocomotionStyle = EnemyLocomotionStyle.HOPPER,
    var hp: Int,
    val maxHp: Int,
    val contactDamage: Int,
    val defense: Int = 2,
    val speed: Float,
    val jumpVy: Float = -5.0f,
    val knockbackResistance: Float = 0.2f,
    val isFlyer: Boolean = false,
    val darkColorHex: Long = 0xFF14532D,
    val secondaryColorHex: Long = 0xFF16A34A,
    val primaryColorHex: Long,
    val accentColorHex: Long,
    val glowColorHex: Long? = null,
    val dropItemId: String,
    val dropCount: Int,
    var facing: Int = 1,
    var onGround: Boolean = false,
    var wasOnGround: Boolean = false,
    var phase: EnemyMovementPhase = EnemyMovementPhase.IDLE,
    var phaseTimerMs: Long = 0L,
    var phaseDurationMs: Long = 1100L,
    var hopCycleIndex: Int = 0,
    var scaleX: Float = 1f,
    var scaleY: Float = 1f,
    var shakeOffsetX: Float = 0f,
    var animPhase: Float = 0f,
    var aiTimerMs: Long = 0L,
    var hitFlashMs: Long = 0L,
    var invulnerableMs: Long = 0L,
    var farTimerMs: Long = 0L,
    var nextJumpHeightMult: Float = 1.0f,
    var nextJumpArcMult: Float = 1.0f
)

data class CombatParticleEntity(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val sizePx: Float,
    val colorHex: Long,
    var ttlMs: Long,
    val maxTtlMs: Long,
    val gravity: Float = 0.14f
)

data class SkyRainDropEntity(
    var x: Float,
    var y: Float,
    val vySubPixelsPerStep: Float
)

data class DroppedPixelEntity(
    val id: String,
    val pixelItemId: String,
    val pixelCount: Int,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val colorHex: Long,
    val accentColorHex: Long,
    val createdAtMs: Long = 0L
)

data class FloatingTextEntity(
    val id: String,
    var x: Float,
    var y: Float,
    val vy: Float = -0.35f,
    val text: String,
    val colorHex: Long,
    var ttlMs: Long = 900L,
    val maxTtlMs: Long = 900L
)

data class SwingArcTrace(
    val centerX: Float,
    val centerY: Float,
    val aimAngleRad: Float,
    val arcHalfRad: Float,
    val innerRadiusPx: Float = 6f,
    val outerRadiusPx: Float,
    val colorHex: Long,
    val accentColorHex: Long,
    var ttlMs: Long = 160L,
    val maxTtlMs: Long = 160L
)

enum class FishingBobberPhase {
    CASTING,
    FLOATING,
    BITE
}

data class FishingBobberState(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val targetWaterX: Float,
    val targetWaterY: Float,
    val basinTx: Int,
    val basinTy: Int,
    val rodTier: Int,
    var phase: FishingBobberPhase = FishingBobberPhase.CASTING,
    var timerMs: Long = 0L,
    var waitUntilBiteMs: Long = 2200L,
    var biteWindowMs: Long = 950L
)

data class WholeBlockDamageRecord(
    var damage: Float = 0f,
    val maxHp: Float,
    var lastHitTimeMs: Long,
    var shakeUntilMs: Long = 0L,
    var blockId: BlockId = BlockId.AIR
)

data class FallingTreeTile(
    val relTx: Int,
    val relTy: Int,
    val blockId: BlockId,
    val species: Int,
    val intactPixels: Int,
    val pixelRowMasks: IntArray
)

data class FallingTreeEntity(
    val id: String,
    val species: Int,
    var pivotWorldX: Float,
    var pivotWorldY: Float,
    val collapseMode: String = "directional_tilt", // "directional_tilt" | "downward"
    val fallDir: Float,
    var angleRad: Float = 0f,
    var angularVelocity: Float = 0f,
    var offsetY: Float = 0f,
    var vy: Float = 0f,
    var elapsedMs: Long = 0L,
    val tiles: List<FallingTreeTile>
)

@Serializable
data class EquippedArmorState(
    val head: InventorySlot? = null,
    val chest: InventorySlot? = null,
    val legs: InventorySlot? = null
)

@Serializable
data class PlayerState(
    val x: Float = (WORLD_WIDTH * 0.5f) * TILE_SIZE,
    val y: Float = 36f * TILE_SIZE,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val width: Float = 14f,
    val height: Float = 44f,
    val hp: Int = 120,
    val maxHp: Int = 120,
    val stamina: Float = 100f,
    val maxStamina: Float = 100f,
    val facing: Int = 1,
    val onGround: Boolean = false,
    val swingProgress: Float = 0f,
    val swingDurationMs: Long = 210L,
    val landSquashTimerMs: Long = 0L,
    val aimAngle: Float = 0f,
    val invulnerableTimer: Long = 0L,
    val isCrouching: Boolean = false,
    val hitAnimTimerMs: Long = 0L,
    val equippedArmor: EquippedArmorState = EquippedArmorState(),
    val spawnX: Float = (WORLD_WIDTH * 0.5f) * TILE_SIZE,
    val spawnY: Float = 36f * TILE_SIZE
) {
    val invulnerableMs: Long get() = invulnerableTimer
}

@Serializable
enum class CharacterAnimationState(val label: String, val row: Int, val frames: Int, val fps: Int, val loop: Boolean) {
    IDLE("Idle", 0, 8, 7, true),
    WALK("Walk", 1, 12, 14, true),
    SLASH("Slash", 2, 8, 18, false),
    JUMP("Jump", 3, 8, 12, false),
    CROUCH("Crouch", 4, 8, 7, true),
    DASH("Dash", 5, 8, 16, true),
    HIT_DEFEAT("Hit", 6, 8, 11, false)
}

@Serializable
enum class CharacterPartSlotId(val key: String, val order: Int, val label: String, val optional: Boolean) {
    CLOAK_BACK("cloak_back", 1, "Cloak Back", true),
    TAIL("tail", 2, "Tail", true),
    BODY_LIMBS("body_limbs", 3, "Body & Limbs", false),
    HEAD_SNOUT_EYE("head_snout_eye", 4, "Head & Snout", false),
    HORNS_CREST("horns_crest", 5, "Horns & Crest", true),
    MARKINGS_SCARS("markings_scars", 6, "Markings & Scars", true),
    GREAVES_BOOTS("greaves_boots", 7, "Greaves & Boots", true),
    TORSO_KILT_COLLAR("torso_kilt_collar", 8, "Torso & Kilt", true),
    PAULDRON_BRACERS("pauldron_bracers", 9, "Pauldron & Bracers", true),
    WEAPONS_OFFHAND_FX("weapons_offhand_fx", 10, "Aura & Weapon FX", true)
}

@Serializable
data class PaletteRamp4(
    val outlineHex: Long,
    val darkHex: Long,
    val midHex: Long,
    val lightHex: Long
)

data class NamedPalettePreset(
    val id: String,
    val name: String,
    val ramp: PaletteRamp4
)

enum class PartAnchorGroup {
    GROUND,
    HIP,
    WAIST,
    SHOULDER,
    NECK,
    CROWN,
    FX
}

data class CharacterPartVariant(
    val id: String,
    val name: String,
    val archetype: String, // "heroic", "slender", "chibi", "none"
    val assetPath: String? = null,
    val lutAssetPath: String? = null,
    val extractFromMaster: String? = null
)

data class CharacterPartSlotSpec(
    val slot: CharacterPartSlotId,
    val anchorGroup: PartAnchorGroup,
    val armorSlotBinding: String? = null,
    val variants: List<CharacterPartVariant>
)

@Serializable
data class CharacterCustomization(
    val furPaletteId: String = "golden_sun",
    val clothPaletteId: String = "crimson_guard",
    val armorPaletteId: String = "forged_steel",
    val fxPaletteId: String = "solar_gold",
    val customFurHex: String? = null,
    val customClothHex: String? = null,
    val customArmorHex: String? = null,
    val customFxHex: String? = null,
    val parts: Map<String, String> = mapOf(
        "cloak_back" to "heroic_cloak",
        "tail" to "heroic_tail",
        "body_limbs" to "heroic_body",
        "head_snout_eye" to "heroic_head",
        "horns_crest" to "heroic_horns",
        "markings_scars" to "none",
        "greaves_boots" to "heroic_greaves",
        "torso_kilt_collar" to "heroic_torso",
        "pauldron_bracers" to "heroic_pauldron",
        "weapons_offhand_fx" to "heroic_fx"
    )
)

data class BannerAlert(
    val title: String,
    val subtitle: String,
    val colorHex: Long
)

data class SandPlayerGuard(
    val minGx: Int,
    val maxGx: Int,
    val minGy: Int,
    val maxGy: Int
)

@Serializable
data class MapEdgePortalReservation(
    val edge: String, // "west" | "east"
    val minTx: Int,
    val maxTx: Int,
    val surfaceTy: Int,
    val biome: BiomeId,
    val status: String = "reserved_empty"
)

enum class AmbientCritterKind {
    BUTTERFLY,
    DRAGONFLY,
    FIREFLY,
    LUNA_MOTH,
    SONGBIRD,
    OWL,
    DESERT_HAWK,
    DESERT_BAT,
    SNOW_BUNTING,
    SNOWY_OWL,
    CRYSTAL_MOTH,
    SPORE_DRIFTER,
    EMBER_WISP
}

data class VolumetricLightShaft(
    val entryWorldX: Float,
    val entryWorldY: Float,
    val widthPx: Float,
    val lengthPx: Float,
    val tiltDx: Float,
    val colorHex: Long,
    val intensity: Float
)

data class VolumetricPointEmitter(
    val worldX: Float,
    val worldY: Float,
    val radiusPx: Float,
    val colorHex: Long,
    val intensity: Float,
    val rayVerticesWorld: FloatArray = FloatArray(0)
)

data class AmbientCritterEntity(
    val id: Int,
    val kind: AmbientCritterKind,
    val variant: Int = 0,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var facing: Int = 1,
    var state: String = "flying",
    var stateTimerMs: Float = 1200f,
    var wingPhase: Float = 0f,
    var bobPhase: Float = 0f,
    var perchX: Float = x,
    var perchY: Float = y,
    var perchTileX: Int = 0,
    var perchTileY: Int = 0,
    var alpha: Float = 1f,
    var despawning: Boolean = false,
    val primaryHex: Long = 0xFFFFFFFF,
    val accentHex: Long = 0xFFFFFFFF,
    val glowHex: Long? = null,
    val scale: Float = 1f
)

data class WeatherParticleEntity(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var size: Float,
    var alpha: Float,
    var tier: Int, // 0=far, 1=mid, 2=near
    var phase: Float,
    val colorHex: Long
)

data class WeatherSplashEntity(
    var x: Float,
    var y: Float,
    var ageMs: Float,
    val maxAgeMs: Float,
    val onFluid: Boolean,
    val colorHex: Long
)

enum class BucketActionStatus {
    SCOOPED,
    POURED,
    BLOCKED,
    NOOP
}

data class BucketWorldActionResult(
    val status: BucketActionStatus,
    val nextPayload: FluidContainerPayload?,
    val movedPixels: Int,
    val fluidType: FluidType,
    val message: String? = null,
    val dirtyMinTx: Int,
    val dirtyMaxTx: Int,
    val dirtyMinTy: Int,
    val dirtyMaxTy: Int
)

@Serializable
data class WorldSaveMetadata(
    val formatVersion: Int = 2,
    val worldName: String,
    val worldSeed: Int,
    val worldTime: Float = 0.25f,
    val activeWeather: WeatherId = WeatherId.CLEAR,
    val desertOnWest: Boolean = true,
    val player: PlayerState,
    val inventory: List<InventorySlot?>,
    val selectedHotbarIdx: Int = 0,
    val cameraZoom: Float = 1.65f,
    val unlockedWorldTier: Int = 0,
    val defeatedBossIds: List<String> = emptyList(),
    val containerStorage: Map<String, List<InventorySlot?>> = emptyMap(),
    val edgePortals: List<MapEdgePortalReservation> = emptyList()
)

