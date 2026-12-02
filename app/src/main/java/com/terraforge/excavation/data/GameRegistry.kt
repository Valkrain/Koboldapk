package com.terraforge.excavation.data

import com.terraforge.excavation.model.*
import kotlin.random.Random

object GameRegistry {
    const val ANY_WOOD_INGREDIENT_ID = FurnitureRegistry.ANY_WOOD_INGREDIENT_ID
    val WOOD_PIXEL_ITEM_IDS = FurnitureRegistry.WOOD_PIXEL_ITEM_IDS

    fun getWoodPixelItemIdForSpecies(species: Int) = FurnitureRegistry.getWoodPixelItemIdForSpecies(species)
    fun getTreeSeedItemIdForSpecies(species: Int) = FurnitureRegistry.getTreeSeedItemIdForSpecies(species)
    fun isTreeSeedItemId(itemId: String) = FurnitureRegistry.isTreeSeedItemId(itemId)
    fun getWoodDisplayName(species: Int) = FurnitureRegistry.getWoodDisplayName(species)
    fun getWoodDropColors(species: Int) = FurnitureRegistry.getWoodDropColors(species)
    fun isFurnitureBlockId(blockId: BlockId) = FurnitureRegistry.isFurnitureBlockId(blockId)
    fun getFurnitureFootprint(blockId: BlockId) = FurnitureRegistry.getFurnitureFootprint(blockId)
    fun getFurnitureDropItemId(blockId: BlockId, species: Int) = FurnitureRegistry.getFurnitureDropItemId(blockId, species)

    val BLOCK_REGISTRY: Map<BlockId, BlockMetadata> = buildMap {
        put(BlockId.AIR, BlockMetadata(BlockId.AIR, "Air", 0f, 0, 0f, 0, false, collisionMode = BlockCollisionMode.NONE, primaryColorHex = 0x00000000, secondaryColorHex = 0x00000000, accentColorHex = 0x00000000, dropPixelItemId = ""))
        put(BlockId.GRASS, BlockMetadata(BlockId.GRASS, "Verdant Turf", 1.0f, 5, 0.2f, 0, true, primaryColorHex = 0xFF4B3621, secondaryColorHex = 0xFF22C55E, accentColorHex = 0xFF15803D, dropPixelItemId = "dirt_pixels", weatherVulnerability = WeatherVulnerability(WeatherId.MONSOON_RAIN, 1.3f)))
        put(BlockId.DIRT, BlockMetadata(BlockId.DIRT, "Loam Soil", 0.9f, 5, 0.15f, 0, true, primaryColorHex = 0xFF5C4033, secondaryColorHex = 0xFF473127, accentColorHex = 0xFF7A5948, dropPixelItemId = "dirt_pixels", weatherVulnerability = WeatherVulnerability(WeatherId.MONSOON_RAIN, 1.35f)))
        put(BlockId.STONE, BlockMetadata(BlockId.STONE, "Granite Stone", 1.8f, 10, 0.45f, 0, true, primaryColorHex = 0xFF64748B, secondaryColorHex = 0xFF475569, accentColorHex = 0xFF94A3B8, dropPixelItemId = "stone_pixels", preferredTool = ItemCategory.PICKAXE))
        put(BlockId.SAND, BlockMetadata(BlockId.SAND, "Scorched Sand", 0.85f, 5, 0.1f, 0, true, primaryColorHex = 0xFFEAB308, secondaryColorHex = 0xFFCA8A04, accentColorHex = 0xFFFEF08A, dropPixelItemId = "sand_pixels", weatherVulnerability = WeatherVulnerability(WeatherId.SANDSTORM, 1.4f)))
        put(BlockId.SANDSTONE, BlockMetadata(BlockId.SANDSTONE, "Hardened Sandstone", 2.1f, 12, 0.55f, 0, true, primaryColorHex = 0xFFB45309, secondaryColorHex = 0xFF92400E, accentColorHex = 0xFFD97706, dropPixelItemId = "sandstone_pixels", weatherVulnerability = WeatherVulnerability(WeatherId.SANDSTORM, 1.3f), preferredTool = ItemCategory.PICKAXE))
        put(BlockId.SNOW, BlockMetadata(BlockId.SNOW, "Glacial Snow", 0.8f, 5, 0.1f, 0, true, primaryColorHex = 0xFFE2E8F0, secondaryColorHex = 0xFFCBD5E1, accentColorHex = 0xFFF8FAFC, dropPixelItemId = "snow_pixels", preferredElement = ElementType.THERMAL, weatherVulnerability = WeatherVulnerability(WeatherId.ASHFALL, 1.5f)))
        put(BlockId.PERMAFROST, BlockMetadata(BlockId.PERMAFROST, "Permafrost Ice", 2.2f, 12, 0.6f, 0, true, primaryColorHex = 0xFF38BDF8, secondaryColorHex = 0xFF0284C7, accentColorHex = 0xFFBAE6FD, dropPixelItemId = "permafrost_pixels", preferredElement = ElementType.THERMAL, preferredTool = ItemCategory.PICKAXE))
        put(BlockId.WOOD, BlockMetadata(BlockId.WOOD, "Ancient Timber", 1.1f, 5, 0.2f, 0, false, collisionMode = BlockCollisionMode.NONE, primaryColorHex = 0xFF78350F, secondaryColorHex = 0xFF451A03, accentColorHex = 0xFF9A3412, dropPixelItemId = "wood_pixels", preferredElement = ElementType.THERMAL, preferredTool = ItemCategory.AXE))
        put(BlockId.LEAVES, BlockMetadata(BlockId.LEAVES, "Canopy Foliage", 0.45f, 2, 0.05f, 0, false, collisionMode = BlockCollisionMode.NONE, primaryColorHex = 0xFF15803D, secondaryColorHex = 0xFF166534, accentColorHex = 0xFF4ADE80, dropPixelItemId = "foliage_pixels", preferredTool = ItemCategory.SWORD))
        put(BlockId.COPPER_ORE, BlockMetadata(BlockId.COPPER_ORE, "Copper Vein", 2.4f, 12, 0.65f, 0, true, primaryColorHex = 0xFF64748B, secondaryColorHex = 0xFFEA580C, accentColorHex = 0xFFFB923C, dropPixelItemId = "copper_pixels", preferredTool = ItemCategory.PICKAXE))
        put(BlockId.IRON_ORE, BlockMetadata(BlockId.IRON_ORE, "Iron Deposit", 3.1f, 25, 0.9f, 0, true, primaryColorHex = 0xFF475569, secondaryColorHex = 0xFFCBD5E1, accentColorHex = 0xFFF1F5F9, dropPixelItemId = "iron_pixels", preferredTool = ItemCategory.PICKAXE))
        put(BlockId.CRYO_ORE, BlockMetadata(BlockId.CRYO_ORE, "Cryo-Shard Ore", 3.4f, 30, 1.0f, 0, true, lightEmission = floatArrayOf(0.15f, 0.45f, 0.65f), primaryColorHex = 0xFF0369A1, secondaryColorHex = 0xFF38BDF8, accentColorHex = 0xFFE0F2FE, dropPixelItemId = "cryo_pixels", preferredElement = ElementType.THERMAL, preferredTool = ItemCategory.PICKAXE))
        put(BlockId.QUARTZ_CRYSTAL, BlockMetadata(BlockId.QUARTZ_CRYSTAL, "Prismatic Quartz", 3.6f, 30, 1.1f, 0, true, lightEmission = floatArrayOf(0.55f, 0.25f, 0.75f), primaryColorHex = 0xFF6B21A8, secondaryColorHex = 0xFFC084FC, accentColorHex = 0xFFF3E8FF, dropPixelItemId = "quartz_pixels", preferredTool = ItemCategory.PICKAXE))
        put(BlockId.MYTHRIL_ORE, BlockMetadata(BlockId.MYTHRIL_ORE, "Mythril Seam", 4.5f, 45, 1.4f, 0, true, lightEmission = floatArrayOf(0.1f, 0.65f, 0.55f), primaryColorHex = 0xFF334155, secondaryColorHex = 0xFF2DD4BF, accentColorHex = 0xFF99F6E4, dropPixelItemId = "mythril_pixels", weatherVulnerability = WeatherVulnerability(WeatherId.MONSOON_RAIN, 1.25f), preferredTool = ItemCategory.PICKAXE))
        put(BlockId.FUNGAL_SOIL, BlockMetadata(BlockId.FUNGAL_SOIL, "Mycelial Matrix", 2.2f, 20, 0.6f, 0, true, lightEmission = floatArrayOf(0.15f, 0.2f, 0.55f), primaryColorHex = 0xFF1E1B4B, secondaryColorHex = 0xFF4338CA, accentColorHex = 0xFF818CF8, dropPixelItemId = "fungal_pixels"))
        put(BlockId.SPORE_CAP, BlockMetadata(BlockId.SPORE_CAP, "Luminous Spore Cap", 1.6f, 10, 0.35f, 0, true, lightEmission = floatArrayOf(0.25f, 0.75f, 0.55f), primaryColorHex = 0xFF065F46, secondaryColorHex = 0xFF10B981, accentColorHex = 0xFF6EE7B7, dropPixelItemId = "spore_pixels", preferredTool = ItemCategory.AXE))
        put(BlockId.COBALT_ORE, BlockMetadata(BlockId.COBALT_ORE, "Abyssal Cobalt", 5.2f, 55, 1.7f, 0, true, lightEmission = floatArrayOf(0.15f, 0.35f, 0.85f), primaryColorHex = 0xFF1E293B, secondaryColorHex = 0xFF3B82F6, accentColorHex = 0xFF93C5FD, dropPixelItemId = "cobalt_pixels", preferredTool = ItemCategory.PICKAXE))
        put(BlockId.BASALT, BlockMetadata(BlockId.BASALT, "Volcanic Basalt", 4.2f, 45, 1.3f, 0, true, primaryColorHex = 0xFF18181B, secondaryColorHex = 0xFF27272A, accentColorHex = 0xFF52525B, dropPixelItemId = "basalt_pixels", preferredTool = ItemCategory.PICKAXE))
        put(BlockId.OBSIDIAN, BlockMetadata(BlockId.OBSIDIAN, "Vitrified Obsidian", 6.0f, 60, 2.0f, 0, true, lightEmission = floatArrayOf(0.25f, 0.1f, 0.35f), primaryColorHex = 0xFF09090B, secondaryColorHex = 0xFF3B0764, accentColorHex = 0xFF7E22CE, dropPixelItemId = "obsidian_pixels", preferredTool = ItemCategory.PICKAXE))
        put(BlockId.INFERNAL_ORE, BlockMetadata(BlockId.INFERNAL_ORE, "Infernal Corestone", 7.2f, 75, 2.4f, 0, true, lightEmission = floatArrayOf(0.95f, 0.35f, 0.08f), primaryColorHex = 0xFF450A0A, secondaryColorHex = 0xFFEF4444, accentColorHex = 0xFFFBBF24, dropPixelItemId = "infernal_pixels", preferredElement = ElementType.CRYO, weatherVulnerability = WeatherVulnerability(WeatherId.BLIZZARD, 1.35f), preferredTool = ItemCategory.PICKAXE))
        put(BlockId.WOOD_PLANK, BlockMetadata(BlockId.WOOD_PLANK, "Timber Plank", 1.4f, 5, 0.25f, 0, true, primaryColorHex = 0xFF92400E, secondaryColorHex = 0xFF78350F, accentColorHex = 0xFFB45309, dropPixelItemId = "plank_pixels", preferredTool = ItemCategory.AXE))
        put(BlockId.STONE_BRICK, BlockMetadata(BlockId.STONE_BRICK, "Fortified Stone Brick", 2.8f, 15, 0.75f, 0, true, primaryColorHex = 0xFF475569, secondaryColorHex = 0xFF334155, accentColorHex = 0xFF64748B, dropPixelItemId = "brick_pixels", preferredTool = ItemCategory.PICKAXE))
        put(BlockId.WOOD_PLATFORM, BlockMetadata(BlockId.WOOD_PLATFORM, "Scaffolding Platform", 0.7f, 5, 0.1f, 0, false, platform = true, collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH, primaryColorHex = 0xFFB45309, secondaryColorHex = 0xFF78350F, accentColorHex = 0xFFF59E0B, dropPixelItemId = "wood_pixels", preferredTool = ItemCategory.AXE))
        put(BlockId.TORCH, BlockMetadata(BlockId.TORCH, "Ember Torch", 0.4f, 2, 0f, 0, false, collisionMode = BlockCollisionMode.NONE, lightEmission = floatArrayOf(1.0f, 0.78f, 0.38f), primaryColorHex = 0xFF78350F, secondaryColorHex = 0xFFF59E0B, accentColorHex = 0xFFFEF08A, dropPixelItemId = "wood_pixels"))
        put(BlockId.WORKBENCH, BlockMetadata(BlockId.WORKBENCH, "Artisan Workbench", 1.5f, 5, 0.2f, 0, false, platform = true, collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH, isStation = true, multiTileWidth = 2, multiTileHeight = 2, primaryColorHex = 0xFF92400E, secondaryColorHex = 0xFFD97706, accentColorHex = 0xFFFDE68A, dropPixelItemId = "wood_pixels"))
        put(BlockId.FURNACE, BlockMetadata(BlockId.FURNACE, "Smelting Furnace", 2.0f, 10, 0.4f, 0, false, platform = true, collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH, isStation = true, multiTileWidth = 2, multiTileHeight = 2, lightEmission = floatArrayOf(0.95f, 0.45f, 0.15f), primaryColorHex = 0xFF334155, secondaryColorHex = 0xFFEA580C, accentColorHex = 0xFFFACC15, dropPixelItemId = "stone_pixels"))
        put(BlockId.ANVIL, BlockMetadata(BlockId.ANVIL, "Forgemaster Anvil", 2.5f, 15, 0.6f, 0, false, platform = true, collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH, isStation = true, multiTileWidth = 2, multiTileHeight = 2, primaryColorHex = 0xFF475569, secondaryColorHex = 0xFF94A3B8, accentColorHex = 0xFFE2E8F0, dropPixelItemId = "iron_pixels"))
        put(BlockId.RUNIC_FORGE, BlockMetadata(BlockId.RUNIC_FORGE, "Runic Mythril Forge", 3.5f, 30, 1.0f, 0, false, platform = true, collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH, isStation = true, multiTileWidth = 2, multiTileHeight = 2, lightEmission = floatArrayOf(0.25f, 0.85f, 0.75f), primaryColorHex = 0xFF0F766E, secondaryColorHex = 0xFF2DD4BF, accentColorHex = 0xFFCCFBF1, dropPixelItemId = "mythril_pixels"))
        put(BlockId.BOSS_ALTAR, BlockMetadata(BlockId.BOSS_ALTAR, "Titan Resonance Altar (Dormant)", 4.5f, 30, 1.2f, 0, false, platform = true, collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH, isStation = true, multiTileWidth = 2, multiTileHeight = 2, lightEmission = floatArrayOf(0.65f, 0.25f, 0.45f), primaryColorHex = 0xFF31102F, secondaryColorHex = 0xFFF43F5E, accentColorHex = 0xFFFDA4AF, dropPixelItemId = "stone_pixels"))
        put(BlockId.BEDROCK, BlockMetadata(BlockId.BEDROCK, "Mantle Bedrock", 999999f, 999, 999f, 99, true, primaryColorHex = 0xFF09090B, secondaryColorHex = 0xFF18181B, accentColorHex = 0xFF27272A, dropPixelItemId = ""))
        put(BlockId.GLASS, BlockMetadata(BlockId.GLASS, "Tempered Glass", 0.9f, 5, 0.15f, 0, true, primaryColorHex = 0xFF38BDF8, secondaryColorHex = 0xFF7DD3FC, accentColorHex = 0xFFE0F2FE, dropPixelItemId = "glass_pixels"))
        put(BlockId.CACTUS, BlockMetadata(BlockId.CACTUS, "Desert Cactus", 0.75f, 4, 0.1f, 0, false, collisionMode = BlockCollisionMode.NONE, contactDamage = 6, primaryColorHex = 0xFF3A7840, secondaryColorHex = 0xFF244F2E, accentColorHex = 0xFF8ED16B, dropPixelItemId = "cactus_pixels", preferredTool = ItemCategory.AXE))
        put(BlockId.BERRY_BUSH, BlockMetadata(BlockId.BERRY_BUSH, "Meadow Berry Bush", 0.45f, 2, 0.05f, 0, false, collisionMode = BlockCollisionMode.NONE, primaryColorHex = 0xFF15803D, secondaryColorHex = 0xFF166534, accentColorHex = 0xFFE11D48, dropPixelItemId = "foliage_pixels", preferredTool = ItemCategory.SWORD))
        put(BlockId.TREE_SAPLING, BlockMetadata(BlockId.TREE_SAPLING, "Tree Sapling", 0.4f, 2, 0.05f, 0, false, collisionMode = BlockCollisionMode.NONE, primaryColorHex = 0xFF22C55E, secondaryColorHex = 0xFF8B5A2B, accentColorHex = 0xFF86EFAC, dropPixelItemId = "oak_seed", preferredTool = ItemCategory.AXE))
        put(BlockId.PORTAL_MONOLITH, BlockMetadata(BlockId.PORTAL_MONOLITH, "Ancient Portal Monolith", 999999f, 999, 999f, 99, true, collisionMode = BlockCollisionMode.SOLID, primaryColorHex = 0xFF1A1E26, secondaryColorHex = 0xFF232832, accentColorHex = 0xFF343B46, dropPixelItemId = ""))
        put(BlockId.PORTAL_RIFT, BlockMetadata(BlockId.PORTAL_RIFT, "Dormant Portal Rift", 999999f, 999, 999f, 99, false, collisionMode = BlockCollisionMode.NONE, lightEmission = floatArrayOf(0.22f, 0.24f, 0.27f), primaryColorHex = 0xFF2E343E, secondaryColorHex = 0xFF1B1F26, accentColorHex = 0xFF3B424E, dropPixelItemId = ""))
        putAll(FurnitureRegistry.FURNITURE_BLOCK_REGISTRY)
    }

    fun resolveBlockCollisionMode(blockId: BlockId, tileMeta: Int = 0): BlockCollisionMode {
        if (blockId == BlockId.AIR || blockId == BlockId.PORTAL_RIFT) return BlockCollisionMode.NONE
        if (blockId == BlockId.PORTAL_MONOLITH) {
            // Bit 0 == 1 marks walk-through archway pillars; Bit 0 == 0 marks solid base plinth and upper lintel arch
            return if ((tileMeta and 0x01) != 0) BlockCollisionMode.NONE else BlockCollisionMode.SOLID
        }
        if (blockId == BlockId.DOOR) {
            return if ((tileMeta and 0x20) != 0) BlockCollisionMode.NONE else BlockCollisionMode.SOLID
        }
        val meta = BLOCK_REGISTRY[blockId] ?: return BlockCollisionMode.NONE
        if ((blockId == BlockId.LEAVES || blockId == BlockId.CACTUS) && (tileMeta and 0x10) != 0) {
            return BlockCollisionMode.PLATFORM_WALKTHROUGH
        }
        if (meta.multiTileHeight > 1 && meta.collisionMode == BlockCollisionMode.PLATFORM_WALKTHROUGH) {
            val dy = (tileMeta and 0xC0) ushr 6
            return if (blockId == BlockId.BED || blockId == BlockId.CHAIR || blockId == BlockId.BENCH) {
                if (dy == 0) BlockCollisionMode.PLATFORM_WALKTHROUGH else BlockCollisionMode.NONE
            } else {
                if (dy == meta.multiTileHeight - 1) BlockCollisionMode.PLATFORM_WALKTHROUGH else BlockCollisionMode.NONE
            }
        }
        return meta.collisionMode
    }

    val MODIFIER_PREFIXES: Map<String, ModifierPrefix> = linkedMapOf(
        "standard" to ModifierPrefix("standard", "Standard", 1.0f, 1.0f, 1.0f, 1.0f, null, null, 1.0f, 0xFF6E5641, "Balanced baseline swing arc with no elemental bias."),
        "shattering" to ModifierPrefix("shattering", "Shattering", 1.25f, 1.3f, 1.15f, 1.2f, ElementType.PHYSICAL, null, 1.0f, 0xFF8C4600, "+25% pixel-carving damage & +15% wider swing arc."),
        "molten" to ModifierPrefix("molten", "Molten", 1.3f, 1.2f, 1.1f, 1.15f, ElementType.THERMAL, WeatherId.ASHFALL, 1.3f, 0xFFB52B36, "+30% thermal carving power; melts Ice & surges +30% during Ashfall."),
        "cryo_charged" to ModifierPrefix("cryo_charged", "Cryo-Charged", 1.28f, 1.22f, 1.12f, 1.1f, ElementType.CRYO, WeatherId.BLIZZARD, 1.3f, 0xFF1E4D7B, "+28% cryo carving power; fractures Infernal Ore & surges +30% in Blizzards."),
        "tempest" to ModifierPrefix("tempest", "Tempest", 1.22f, 1.35f, 1.25f, 1.25f, ElementType.STORM, WeatherId.MONSOON_RAIN, 1.35f, 0xFF6B21A8, "+25% wider swing arc & +35% resonant pixel carving in Monsoon Rain."),
        "corrosive" to ModifierPrefix("corrosive", "Corrosive", 1.32f, 1.22f, 1.1f, 1.05f, ElementType.CORROSIVE, WeatherId.SANDSTORM, 1.3f, 0xFF166534, "Halves material resistance per pixel and surges +30% in Sandstorms."),
        "titan_forged" to ModifierPrefix("titan_forged", "Titan-Forged", 1.45f, 1.35f, 1.3f, 1.35f, ElementType.PHYSICAL, null, 1.0f, 0xFF78350F, "Masterwork calibration granting +45% pixel carving budget and +30% swing arc.")
    )

    val ITEM_REGISTRY: Map<String, ItemDefinition> = buildMap {
        // Legacy fallbacks
        put("wooden_sword", ItemDefinition("wooden_sword", "Oak Wooden Sword", ItemCategory.SWORD, "Starter compact blade with a 45° swing arc and 2.25-tile reach. Slices foliage, soil, sand, and timber pixels.", 1, toolPower = 12, pixelCarveBudget = 22, weaponDamage = 15, swingArcDegrees = 45f, reachTiles = 2.25f, useTimeMs = 220L, element = ElementType.PHYSICAL, iconColorHex = 0xFFB67D4E, iconAccentHex = 0xFFDCA868, spriteAssetPath = "aistudio/tool-oak-sword_1024x1024_nearest.png", woodSpecies = 0, tier = 0))
        put("wooden_axe", ItemDefinition("wooden_axe", "Oak Wood Axe", ItemCategory.AXE, "Starter compact chopping axe with a focused 35° arc and 2.2-tile reach. Carves notches into trees to trigger directional collapse.", 1, toolPower = 15, pixelCarveBudget = 26, weaponDamage = 19, swingArcDegrees = 35f, reachTiles = 2.20f, useTimeMs = 240L, element = ElementType.PHYSICAL, iconColorHex = 0xFFB67D4E, iconAccentHex = 0xFFDCA868, spriteAssetPath = "aistudio/tool-oak-axe_1024x1024_nearest_4135b4ab.png", woodSpecies = 0, tier = 0))
        put("wooden_pickaxe", ItemDefinition("wooden_pickaxe", "Oak Pickaxe", ItemCategory.PICKAXE, "Crafted from 128 Timber Pixels. Compact 35° arc and 2.35-tile reach for carving Granite Stone and Copper.", 1, toolPower = 22, pixelCarveBudget = 32, weaponDamage = 22, swingArcDegrees = 35f, reachTiles = 2.35f, useTimeMs = 215L, element = ElementType.PHYSICAL, iconColorHex = 0xFFB67D4E, iconAccentHex = 0xFFDCA868, spriteAssetPath = "aistudio/tool-oak-pickaxe_1024x1024_nearest_0c249670.png", woodSpecies = 0, tier = 0))

        // Higher-tier Pickaxes & Swords
        put("stone_pickaxe", ItemDefinition("stone_pickaxe", "Granite Pickaxe", ItemCategory.PICKAXE, "45° swing arc and 2.65-tile reach. Carves Iron Deposits, Cryo-Shards, and Prismatic Quartz.", 1, toolPower = 35, pixelCarveBudget = 46, weaponDamage = 30, swingArcDegrees = 45f, reachTiles = 2.65f, useTimeMs = 200L, element = ElementType.PHYSICAL, iconColorHex = 0xFF64748B, iconAccentHex = 0xFFE2E8F0, tier = 0))
        put("copper_pickaxe", ItemDefinition("copper_pickaxe", "Copper Resonance Pickaxe", ItemCategory.PICKAXE, "55° swing arc and 3.0-tile reach for efficient subterranean rock carving.", 1, toolPower = 48, pixelCarveBudget = 64, weaponDamage = 42, swingArcDegrees = 55f, reachTiles = 3.0f, useTimeMs = 185L, element = ElementType.PHYSICAL, iconColorHex = 0xFFEA580C, iconAccentHex = 0xFFFDBA74, tier = 0))
        put("iron_pickaxe", ItemDefinition("iron_pickaxe", "Tempered Iron Pickaxe", ItemCategory.PICKAXE, "Tier 1 pickaxe with a 65° arc and 3.4-tile reach. Carves Mythril, Cobalt, and Basalt.", 1, toolPower = 65, pixelCarveBudget = 92, weaponDamage = 58, swingArcDegrees = 65f, reachTiles = 3.4f, useTimeMs = 170L, element = ElementType.PHYSICAL, iconColorHex = 0xFFCBD5E1, iconAccentHex = 0xFFF8FAFC, tier = 1))
        put("mythril_pickaxe", ItemDefinition("mythril_pickaxe", "Mythril Storm Pick", ItemCategory.PICKAXE, "Tier 2 master pickaxe with a 78° arc and 3.9-tile reach. Carves Obsidian and Infernal Corestone.", 1, toolPower = 85, pixelCarveBudget = 135, weaponDamage = 82, swingArcDegrees = 78f, reachTiles = 3.9f, useTimeMs = 150L, element = ElementType.STORM, iconColorHex = 0xFF2DD4BF, iconAccentHex = 0xFFCCFBF1, tier = 2))
        put("infernal_breaker", ItemDefinition("infernal_breaker", "Infernal Worldbreaker", ItemCategory.PICKAXE, "Tier 3 Apex excavator with a wide 90° swing arc and 4.5-tile reach.", 1, toolPower = 120, pixelCarveBudget = 220, weaponDamage = 125, swingArcDegrees = 90f, reachTiles = 4.5f, useTimeMs = 130L, element = ElementType.THERMAL, iconColorHex = 0xFFEF4444, iconAccentHex = 0xFFFDE047, tier = 3))
        put("copper_greatsword", ItemDefinition("copper_greatsword", "Copper Cleaver", ItemCategory.SWORD, "Mid-tier sweeping blade with a 65° arc and 3.0-tile reach.", 1, toolPower = 35, pixelCarveBudget = 60, weaponDamage = 38, swingArcDegrees = 65f, reachTiles = 3.0f, useTimeMs = 200L, element = ElementType.PHYSICAL, iconColorHex = 0xFFFB923C, iconAccentHex = 0xFFFFEDD5, tier = 0))
        put("cryo_frostblade", ItemDefinition("cryo_frostblade", "Frostpeak Gladius", ItemCategory.SWORD, "Tier 1 Cryo-infused blade with a 75° swing arc and 3.5-tile reach.", 1, toolPower = 80, pixelCarveBudget = 115, weaponDamage = 72, swingArcDegrees = 75f, reachTiles = 3.5f, useTimeMs = 175L, element = ElementType.CRYO, iconColorHex = 0xFF38BDF8, iconAccentHex = 0xFFE0F2FE, tier = 1))

        // Timber pixels & seeds
        put("wood_pixels", ItemDefinition("wood_pixels", "Oak Timber Pixels", ItemCategory.PIXEL_STACK, "Warm golden Oak timber pixels. Places solid crafted Oak planks (64 px) and crafts Oak furniture.", 999999, placesBlockId = BlockId.WOOD_PLANK, pixelsPerPlacement = PIXELS_PER_FULL_BLOCK, reachTiles = 5.5f, useTimeMs = 85L, iconColorHex = 0xFFB66F36, iconAccentHex = 0xFFE6AE68, woodSpecies = 0))
        put("birch_wood_pixels", ItemDefinition("birch_wood_pixels", "Birch Timber Pixels", ItemCategory.PIXEL_STACK, "Pale ivory Birch timber pixels. Places solid crafted Birch planks (64 px) and crafts Birch furniture.", 999999, placesBlockId = BlockId.WOOD_PLANK, pixelsPerPlacement = PIXELS_PER_FULL_BLOCK, reachTiles = 5.5f, useTimeMs = 85L, iconColorHex = 0xFFDDD0B5, iconAccentHex = 0xFFF7EFE0, woodSpecies = 1))
        put("ironwood_pixels", ItemDefinition("ironwood_pixels", "Ironwood Timber Pixels", ItemCategory.PIXEL_STACK, "Dense slate-grey Ironwood pixels from highland and Frostpeak trees. Places solid Ironwood planks (64 px) and crafts Ironwood furniture.", 999999, placesBlockId = BlockId.WOOD_PLANK, pixelsPerPlacement = PIXELS_PER_FULL_BLOCK, reachTiles = 5.5f, useTimeMs = 85L, iconColorHex = 0xFF6E8093, iconAccentHex = 0xFFA9BACB, woodSpecies = 2))
        put("foliage_pixels", ItemDefinition("foliage_pixels", "Canopy Foliage Pixel Stack", ItemCategory.PIXEL_STACK, "Harvested leaf canopy pixels dropped when carving or collapsing trees (64 px places 1 8×8 Foliage block).", 999999, placesBlockId = BlockId.LEAVES, pixelsPerPlacement = PIXELS_PER_FULL_BLOCK, reachTiles = 5f, useTimeMs = 90L, iconColorHex = 0xFF15803D, iconAccentHex = 0xFF4ADE80))

        put("oak_seed", ItemDefinition("oak_seed", "Oak Tree Seed", ItemCategory.TREE_SEED, "Dropped when an Oak tree collapses. Plant on soil or turf to sprout an Oak Sapling (25% chance to mature every 4 in-game hours).", 999, reachTiles = 5f, useTimeMs = 180L, iconColorHex = 0xFF22C55E, iconAccentHex = 0xFFB66F36, woodSpecies = 0))
        put("birch_seed", ItemDefinition("birch_seed", "Birch Tree Seed", ItemCategory.TREE_SEED, "Dropped when a Birch tree collapses. Plant on soil or turf to sprout a Birch Sapling (25% chance to mature every 4 in-game hours).", 999, reachTiles = 5f, useTimeMs = 180L, iconColorHex = 0xFF84CC16, iconAccentHex = 0xFFF7EFE0, woodSpecies = 1))
        put("ironwood_seed", ItemDefinition("ironwood_seed", "Ironwood Pine Seed", ItemCategory.TREE_SEED, "Dropped when an Ironwood Pine tree collapses. Plant on soil, turf, or snow to sprout an Ironwood Sapling (25% chance to mature every 4 in-game hours).", 999, reachTiles = 5f, useTimeMs = 180L, iconColorHex = 0xFF0D9488, iconAccentHex = 0xFFA9BACB, woodSpecies = 2))
        put("tree_seed", ItemDefinition("tree_seed", "Oak Tree Seed", ItemCategory.TREE_SEED, "Dropped when an Oak tree collapses. Plant on soil or turf to sprout an Oak Sapling (25% chance to mature every 4 in-game hours).", 999, reachTiles = 5f, useTimeMs = 180L, iconColorHex = 0xFF22C55E, iconAccentHex = 0xFFB66F36, woodSpecies = 0))

        fun addPixelStack(id: String, name: String, desc: String, block: BlockId, col: Long, acc: Long, tier: Int = 0, reach: Float = 6f, useMs: Long = 90L) {
            put(id, ItemDefinition(id, name, ItemCategory.PIXEL_STACK, desc, 999999, placesBlockId = block, pixelsPerPlacement = PIXELS_PER_FULL_BLOCK, reachTiles = reach, useTimeMs = useMs, iconColorHex = col, iconAccentHex = acc, tier = tier))
        }
        addPixelStack("dirt_pixels", "Loam Soil Pixel Stack", "Harvested earth pixels. Spend 64 px to reconstruct or place a full 8×8 Loam Soil block.", BlockId.DIRT, 0xFF5C4033, 0xFF22C55E)
        addPixelStack("stone_pixels", "Granite Stone Pixel Stack", "Harvested granite pixels. Spend 64 px to place a full 8×8 Granite Stone block.", BlockId.STONE, 0xFF64748B, 0xFF94A3B8)
        addPixelStack("sand_pixels", "Scorched Sand Pixel Stack", "Silica sand pixels. Spend 64 px to place an 8×8 Sand block or smelt into Glass Pixels.", BlockId.SAND, 0xFFEAB308, 0xFFFEF08A)
        addPixelStack("sandstone_pixels", "Sandstone Pixel Stack", "Desert sandstone pixels. Spend 64 px to reconstruct an 8×8 Hardened Sandstone block.", BlockId.SANDSTONE, 0xFFB45309, 0xFFF59E0B)
        addPixelStack("snow_pixels", "Glacial Snow Pixel Stack", "Frostpeak snow pixels. Spend 64 px to place a full 8×8 Glacial Snow block.", BlockId.SNOW, 0xFFCBD5E1, 0xFFF8FAFC)
        addPixelStack("permafrost_pixels", "Permafrost Pixel Stack", "Dense sub-zero ice pixels. Spend 64 px to place a full 8×8 Permafrost block.", BlockId.PERMAFROST, 0xFF0284C7, 0xFFBAE6FD)
        addPixelStack("copper_pixels", "Copper Ore Pixel Stack", "Metallic copper pixels used to forge Copper tools or place 8×8 Copper blocks.", BlockId.COPPER_ORE, 0xFFEA580C, 0xFFFB923C)
        addPixelStack("iron_pixels", "Iron Ore Pixel Stack", "Ferrous iron pixels used for Anvils, Iron Pickaxes, and Vanguard Armor.", BlockId.IRON_ORE, 0xFF94A3B8, 0xFFF1F5F9)
        addPixelStack("cryo_pixels", "Cryo-Shard Pixel Stack", "Luminous sub-zero crystal pixels harvested from Frostpeak Tundra.", BlockId.CRYO_ORE, 0xFF0369A1, 0xFF7DD3FC)
        addPixelStack("quartz_pixels", "Prismatic Quartz Pixel Stack", "Resonant crystal pixels used for reforging weapon modifiers and placing light blocks.", BlockId.QUARTZ_CRYSTAL, 0xFF9333EA, 0xFFF3E8FF)
        addPixelStack("mythril_pixels", "Mythril Pixel Stack", "High-tensile subterranean mythril pixels from the Crystal Grottos.", BlockId.MYTHRIL_ORE, 0xFF14B8A6, 0xFF99F6E4, tier = 1)
        addPixelStack("fungal_pixels", "Mycelial Matrix Pixel Stack", "Bioluminescent fungal soil pixels from the Mycelial Abyss.", BlockId.FUNGAL_SOIL, 0xFF4338CA, 0xFF818CF8)
        addPixelStack("spore_pixels", "Luminous Spore Pixel Stack", "Glowing spore cap pixels used for torches and illuminating cavern bases.", BlockId.SPORE_CAP, 0xFF10B981, 0xFF6EE7B7)
        addPixelStack("cobalt_pixels", "Abyssal Cobalt Pixel Stack", "Deep subterranean cobalt pixels harvested from the Mycelial Abyss.", BlockId.COBALT_ORE, 0xFF2563EB, 0xFF93C5FD, tier = 1)
        addPixelStack("basalt_pixels", "Volcanic Basalt Pixel Stack", "Dark mantle rock pixels from the Obsidian Underworld.", BlockId.BASALT, 0xFF27272A, 0xFF71717A, tier = 1)
        addPixelStack("obsidian_pixels", "Vitrified Obsidian Pixel Stack", "Volcanic glass pixels formed where water meets Underworld magma.", BlockId.OBSIDIAN, 0xFF581C87, 0xFFC084FC, tier = 1)
        addPixelStack("infernal_pixels", "Infernal Corestone Pixel Stack", "Glowing mantle ore pixels from the lowest level of the world.", BlockId.INFERNAL_ORE, 0xFFDC2626, 0xFFFBBF24, tier = 2)
        addPixelStack("plank_pixels", "Refined Plank Pixel Stack", "Milled structural timber pixels (64 px places 1 full 8×8 Timber Plank block).", BlockId.WOOD_PLANK, 0xFF92400E, 0xFFD97706, reach = 6.5f, useMs = 85L)
        addPixelStack("brick_pixels", "Masonry Brick Pixel Stack", "Dressed stone masonry pixels (64 px places 1 full 8×8 Stone Brick block).", BlockId.STONE_BRICK, 0xFF475569, 0xFF94A3B8, reach = 6.5f, useMs = 85L)
        addPixelStack("glass_pixels", "Tempered Glass Pixel Stack", "Transparent skylight pixels smelted from Scorched Sand pixels (64 px per 8×8 block).", BlockId.GLASS, 0xFF38BDF8, 0xFFE0F2FE, reach = 6.5f, useMs = 85L)
        addPixelStack("cactus_pixels", "Cactus Flesh Pixel Stack", "Succulent desert cactus pixels harvested from wild saguaros and barrel cacti (64 px places 1 traversable Cactus block).", BlockId.CACTUS, 0xFF3A7840, 0xFF8ED16B, reach = 5.5f)

        // Consumables
        put("cactus_fruit", ItemDefinition("cactus_fruit", "Prickly Pear Fruit", ItemCategory.CONSUMABLE, "Sweet ruby cactus fruit harvested from flowering desert saguaros and barrel cacti. Tap to eat and restore 24 HP.", 99, healAmount = 24, useTimeMs = 180L, iconColorHex = 0xFFE11D48, iconAccentHex = 0xFFFDA4AF))
        put("wild_berry", ItemDefinition("wild_berry", "Wild Meadow Berries", ItemCategory.CONSUMABLE, "Juicy ruby berries hand-picked from Grasslands berry bushes. Bushes regrow berries at dawn (6:00 AM). Tap to eat and restore 15 HP.", 99, healAmount = 15, useTimeMs = 160L, iconColorHex = 0xFFE11D48, iconAccentHex = 0xFFFDA4AF))
        put("frontier_carp", ItemDefinition("frontier_carp", "Frontier Carp", ItemCategory.CONSUMABLE, "Freshwater river carp caught with a Fishing Rod. Tap to eat and restore 20 HP.", 99, healAmount = 20, useTimeMs = 180L, iconColorHex = 0xFF38BDF8, iconAccentHex = 0xFFBAE6FD))
        put("golden_perch", ItemDefinition("golden_perch", "Sunscale Perch", ItemCategory.CONSUMABLE, "Prized shimmering perch reeled from deep pools. Tap to eat and restore 36 HP.", 99, healAmount = 36, useTimeMs = 180L, iconColorHex = 0xFFF59E0B, iconAccentHex = 0xFFFEF08A))

        // Modular registries
        putAll(FurnitureRegistry.FURNITURE_ITEM_REGISTRY)
        putAll(ToolFramework.UTILITY_TOOL_ITEM_REGISTRY)
        putAll(ToolFramework.TIMBER_GEAR_ITEM_REGISTRY)

        // Stations, torches & backwalls
        put("torch", ItemDefinition("torch", "Ember Torch", ItemCategory.STATION, "Radiates warm light outward and penetrates up to 10 blocks deep into terrain.", 999, placesBlockId = BlockId.TORCH, pixelsPerPlacement = 1, reachTiles = 7f, useTimeMs = 95L, iconColorHex = 0xFFF59E0B, iconAccentHex = 0xFFFEF08A))
        put("wood_house_wall", ItemDefinition("wood_house_wall", "Timber Shelter Backwall", ItemCategory.WALL, "Background shelter wall for enclosing base interiors.", 999, placesWallId = WallId.WOOD_HOUSE_WALL, reachTiles = 7f, useTimeMs = 85L, iconColorHex = 0xFF78350F, iconAccentHex = 0xFF92400E))
        put("brick_house_wall", ItemDefinition("brick_house_wall", "Masonry Shelter Backwall", ItemCategory.WALL, "Reinforced stone background wall for underground fortresses.", 999, placesWallId = WallId.BRICK_HOUSE_WALL, reachTiles = 7f, useTimeMs = 85L, iconColorHex = 0xFF334155, iconAccentHex = 0xFF64748B))
        put("furnace", ItemDefinition("furnace", "Smelting Furnace", ItemCategory.STATION, "Place in world to fuse ore pixel stacks into high-tier tools and tempered glass.", 99, placesBlockId = BlockId.FURNACE, pixelsPerPlacement = 1, reachTiles = 6f, useTimeMs = 140L, iconColorHex = 0xFFEA580C, iconAccentHex = 0xFFFACC15))
        put("anvil", ItemDefinition("anvil", "Forgemaster Anvil", ItemCategory.STATION, "Place in world to forge metal pickaxes, armor, and reforge modifiers.", 99, placesBlockId = BlockId.ANVIL, pixelsPerPlacement = 1, reachTiles = 6f, useTimeMs = 140L, iconColorHex = 0xFF64748B, iconAccentHex = 0xFFE2E8F0))

        // Armor
        put("iron_helm", ItemDefinition("iron_helm", "Iron Vanguard Helm", ItemCategory.ARMOR, "+6 Defense, +15% Pixel Carving Power, +10% Swing Arc.", 1, armorSlot = "head", defenseBonus = 6, miningBonus = 0.15f, arcBonus = 0.10f, iconColorHex = 0xFF94A3B8, iconAccentHex = 0xFFE2E8F0, tier = 0))
        put("iron_breastplate", ItemDefinition("iron_breastplate", "Iron Cuirass", ItemCategory.ARMOR, "+9 Defense, +15% Swing Damage, +12% Swing Reach.", 1, armorSlot = "chest", defenseBonus = 9, damageBonus = 0.15f, reachBonus = 0.12f, iconColorHex = 0xFF64748B, iconAccentHex = 0xFFCBD5E1, tier = 0))
        put("iron_greaves", ItemDefinition("iron_greaves", "Iron Strider Greaves", ItemCategory.ARMOR, "+6 Defense, +15% Movement Speed.", 1, armorSlot = "legs", defenseBonus = 6, speedBonus = 0.15f, iconColorHex = 0xFF475569, iconAccentHex = 0xFF94A3B8, tier = 0))
        put("mythril_crown", ItemDefinition("mythril_crown", "Mythril Resonance Visor", ItemCategory.ARMOR, "+12 Defense, +30% Pixel Carving Power, +18% Swing Arc.", 1, armorSlot = "head", defenseBonus = 12, miningBonus = 0.30f, arcBonus = 0.18f, iconColorHex = 0xFF14B8A6, iconAccentHex = 0xFF99F6E4, tier = 1))
        put("cobalt_aegis", ItemDefinition("cobalt_aegis", "Abyssal Cobalt Plate", ItemCategory.ARMOR, "+18 Defense, +28% Swing Damage, +20% Swing Reach.", 1, armorSlot = "chest", defenseBonus = 18, damageBonus = 0.28f, reachBonus = 0.20f, iconColorHex = 0xFF2563EB, iconAccentHex = 0xFF93C5FD, tier = 2))
        put("infernal_treads", ItemDefinition("infernal_treads", "Infernal Magmawalkers", ItemCategory.ARMOR, "+15 Defense, +25% Movement Speed & Underworld Magma Immunity.", 1, armorSlot = "legs", defenseBonus = 15, speedBonus = 0.25f, iconColorHex = 0xFFDC2626, iconAccentHex = 0xFFFBBF24, tier = 3))

        // Enemy resource drops (8 distinct materials)
        put("gelatinous_core", ItemDefinition("gelatinous_core", "Gelatinous Slime Core", ItemCategory.MATERIAL, "Translucent elastic nucleus harvested from Sunlit Grasslands Meadow Slimes. Reserved for future alchemical and adhesive crafting.", 999, iconColorHex = 0xFF22C55E, iconAccentHex = 0xFF86EFAC, tier = 0))
        put("chitin_husk", ItemDefinition("chitin_husk", "Hardened Chitin Husk", ItemCategory.MATERIAL, "Ribbed carapace plating dropped by Briar Beetles, Timber Fangs, and Granite Crawlers. Reserved for future composite armor and reinforced tools.", 999, iconColorHex = 0xFF65A30D, iconAccentHex = 0xFFBEF264, tier = 0))
        put("venom_stinger", ItemDefinition("venom_stinger", "Scorched Venom Stinger", ItemCategory.MATERIAL, "Barbed desert stinger and chitin wing casing harvested from Dune Scorpions and Scarab Flyers in the Scorched Dunes.", 999, iconColorHex = 0xFFD97706, iconAccentHex = 0xFFFDE047, tier = 0))
        put("shadow_essence", ItemDefinition("shadow_essence", "Nocturnal Shadow Essence", ItemCategory.MATERIAL, "Condensed twilight wisp dropped by Night Wraiths under the cover of darkness. Reserved for future nocturnal and arcane crafting.", 999, iconColorHex = 0xFF7E22CE, iconAccentHex = 0xFFE9D5FF, tier = 1))
        put("echo_wing", ItemDefinition("echo_wing", "Subterranean Echo Wing", ItemCategory.MATERIAL, "Acoustic leathery wing membrane dropped by Cavern Bats in the shallow underground strata.", 999, iconColorHex = 0xFF475569, iconAccentHex = 0xFF94A3B8, tier = 0))
        put("resonant_geode", ItemDefinition("resonant_geode", "Resonant Crystal Core", ItemCategory.MATERIAL, "Harmonic prismatic shard harvested from Quartz Sentinels in the Crystal Grottos.", 999, iconColorHex = 0xFF9333EA, iconAccentHex = 0xFFF3E8FF, tier = 1))
        put("bioluminescent_gland", ItemDefinition("bioluminescent_gland", "Bioluminescent Spore Gland", ItemCategory.MATERIAL, "Luminous spore sac harvested from Spore Stalkers and Abyssal Floaters in the Mycelial Abyss.", 999, iconColorHex = 0xFF10B981, iconAccentHex = 0xFF6EE7B7, tier = 1))
        put("infernal_cinder_heart", ItemDefinition("infernal_cinder_heart", "Infernal Cinder Heart", ItemCategory.MATERIAL, "Smoldering volcanic core dropped by Magma Imps and Basalt Brutes in the Obsidian Underworld.", 999, iconColorHex = 0xFFEF4444, iconAccentHex = 0xFFFDE047, tier = 2))
    }

    val CRAFTING_RECIPES: List<CraftingRecipe> = buildList {
        addAll(ToolFramework.TIMBER_GEAR_CRAFTING_RECIPES)
        add(CraftingRecipe("craft_torch_hand", "torch", 6, listOf(IngredientSpec(ANY_WOOD_INGREDIENT_ID, 32)), category = "building"))
        addAll(FurnitureRegistry.FURNITURE_CRAFTING_RECIPES)
        addAll(ToolFramework.UTILITY_TOOL_CRAFTING_RECIPES)

        add(CraftingRecipe("craft_stone_pickaxe", "stone_pickaxe", 1, listOf(IngredientSpec("stone_pixels", 192), IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)), BlockId.WORKBENCH, category = "tools"))
        add(CraftingRecipe("craft_furnace", "furnace", 1, listOf(IngredientSpec("stone_pixels", 256), IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)), BlockId.WORKBENCH, category = "stations"))
        add(CraftingRecipe("craft_brick_pixels", "brick_pixels", 128, listOf(IngredientSpec("stone_pixels", 128)), BlockId.WORKBENCH, category = "building"))
        add(CraftingRecipe("craft_glass_pixels", "glass_pixels", 128, listOf(IngredientSpec("sand_pixels", 64)), BlockId.FURNACE, category = "building"))
        add(CraftingRecipe("craft_copper_pickaxe", "copper_pickaxe", 1, listOf(IngredientSpec("copper_pixels", 192), IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)), BlockId.WORKBENCH, category = "tools"))
        add(CraftingRecipe("craft_copper_greatsword", "copper_greatsword", 1, listOf(IngredientSpec("copper_pixels", 192), IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)), BlockId.WORKBENCH, category = "weapons"))
        add(CraftingRecipe("craft_anvil", "anvil", 1, listOf(IngredientSpec("iron_pixels", 192)), BlockId.FURNACE, category = "stations"))
        add(CraftingRecipe("craft_iron_pickaxe", "iron_pickaxe", 1, listOf(IngredientSpec("iron_pixels", 256), IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)), BlockId.ANVIL, category = "tools"))
        add(CraftingRecipe("craft_cryo_frostblade", "cryo_frostblade", 1, listOf(IngredientSpec("cryo_pixels", 256), IngredientSpec("iron_pixels", 128)), BlockId.ANVIL, category = "weapons"))
        add(CraftingRecipe("craft_mythril_pickaxe", "mythril_pickaxe", 1, listOf(IngredientSpec("mythril_pixels", 256), IngredientSpec("quartz_pixels", 128)), BlockId.ANVIL, category = "tools"))
        add(CraftingRecipe("craft_infernal_breaker", "infernal_breaker", 1, listOf(IngredientSpec("infernal_pixels", 320), IngredientSpec("obsidian_pixels", 128)), BlockId.ANVIL, category = "tools"))

        add(CraftingRecipe("craft_iron_helm", "iron_helm", 1, listOf(IngredientSpec("iron_pixels", 192)), BlockId.ANVIL, category = "armor"))
        add(CraftingRecipe("craft_iron_breastplate", "iron_breastplate", 1, listOf(IngredientSpec("iron_pixels", 320)), BlockId.ANVIL, category = "armor"))
        add(CraftingRecipe("craft_iron_greaves", "iron_greaves", 1, listOf(IngredientSpec("iron_pixels", 256)), BlockId.ANVIL, category = "armor"))
        add(CraftingRecipe("craft_mythril_crown", "mythril_crown", 1, listOf(IngredientSpec("mythril_pixels", 256)), BlockId.ANVIL, category = "armor"))
        add(CraftingRecipe("craft_cobalt_aegis", "cobalt_aegis", 1, listOf(IngredientSpec("cobalt_pixels", 320)), BlockId.ANVIL, category = "armor"))
        add(CraftingRecipe("craft_infernal_treads", "infernal_treads", 1, listOf(IngredientSpec("infernal_pixels", 256)), BlockId.ANVIL, category = "armor"))
    }

    val BIOME_REGISTRY: Map<BiomeId, BiomeDefinition> = linkedMapOf(
        BiomeId.GRASSLANDS to BiomeDefinition(BiomeId.GRASSLANDS, "Sunlit Grasslands", "Overworld", "Open central meadowland of lush wildflowers, berry bushes, deep loam soil, and treeless rolling horizons.", 0xFF0F172A, 0xFF0284C7, 0xFF7DD3FC, listOf("Verdant Turf (64 px)", "Loam Soil (64 px)", "Meadow Berry Bush"), listOf("Copper Vein", "Iron Deposit"), 0, "Peaceful starting meadow; harvested berry bushes have a 20% chance each dawn (6:00 AM) to regrow berries."),
        BiomeId.SCORCHED_DUNES to BiomeDefinition(BiomeId.SCORCHED_DUNES, "Scorched Dunes", "Overworld", "Rolling desert expanse of deep flowing silica dunes atop subterranean sandstone caverns.", 0xFF451A03, 0xFF7C2D12, 0xFFD97706, listOf("Scorched Sand (64 px)", "Hardened Sandstone (64 px)"), listOf("Copper Vein", "Iron Deposit"), 0, "Frequent Sandstorms boost Corrosive tools and erode exposed Sandstone pixels."),
        BiomeId.VERDANT_FRONTIER to BiomeDefinition(BiomeId.VERDANT_FRONTIER, "Verdant Frontier", "Overworld", "Temperate ancient woodland rich in oak, birch, and ironwood timber, surface lakes, and ore seams.", 0xFF0F172A, 0xFF0284C7, 0xFF38BDF8, listOf("Verdant Turf (64 px)", "Loam Soil (64 px)", "Ancient Timber (64 px)"), listOf("Copper Vein", "Iron Deposit"), 0, "Dense woodland flanks; Monsoon Rains replenish surface water basins."),
        BiomeId.FROSTPEAK_TUNDRA to BiomeDefinition(BiomeId.FROSTPEAK_TUNDRA, "Frostpeak Tundra", "Overworld", "Glacial plateau layered with permafrost ice and sub-zero Cryo-Shard veins (dormant in Overworld generation).", 0xFF082F49, 0xFF0369A1, 0xFF7DD3FC, listOf("Glacial Snow (64 px)", "Permafrost Ice (64 px)"), listOf("Cryo-Shard Ore", "Iron Deposit"), 0, "Blizzards chill movement by 15% while surging Cryo-Charged pixel carving."),
        BiomeId.CRYSTAL_GROTTOS to BiomeDefinition(BiomeId.CRYSTAL_GROTTOS, "Crystal Grottos", "Underground", "Upper-mid subterranean cavern network illuminated by Prismatic Quartz and Mythril seams.", 0xFF1E1035, 0xFF090514, 0xFF1E1035, listOf("Granite Stone (64 px)", "Prismatic Quartz (64 px)"), listOf("Prismatic Quartz", "Mythril Seam"), 0, "Prismatic Quartz pixels can be spent to reforge tool swing-arc modifiers."),
        BiomeId.MYCELIAL_ABYSS to BiomeDefinition(BiomeId.MYCELIAL_ABYSS, "Mycelial Abyss", "Underground", "Deep bioluminescent fungal caverns containing spore structures, acid pools, and Abyssal Cobalt.", 0xFF0B1536, 0xFF05081A, 0xFF0F1F4B, listOf("Mycelial Matrix (64 px)", "Luminous Spore Cap (64 px)"), listOf("Abyssal Cobalt", "Prismatic Quartz"), 0, "Corrosive acid pools guard the deep Abyssal Cobalt pixel veins."),
        BiomeId.OBSIDIAN_UNDERWORLD to BiomeDefinition(BiomeId.OBSIDIAN_UNDERWORLD, "Obsidian Underworld", "Lowest Level", "The lowest volcanic mantle stratum of basalt pillars, magma oceans, and Infernal Corestone.", 0xFF2A0808, 0xFF140303, 0xFF450A0A, listOf("Volcanic Basalt (64 px)", "Vitrified Obsidian (64 px)"), listOf("Infernal Corestone", "Vitrified Obsidian"), 0, "Direct water-to-magma contact crystallizes 64-pixel Vitrified Obsidian blocks.")
    )

    val WEATHER_REGISTRY: Map<WeatherId, WeatherDefinition> = linkedMapOf(
        WeatherId.CLEAR to WeatherDefinition(WeatherId.CLEAR, "Clear Skies", "Calm atmospheric conditions across the surface.", 1.0f, ElementType.PHYSICAL, 1.0f, 1.0f, 0x00000000, BiomeId.entries.toSet(), 0xFF000000, 0f),
        WeatherId.MONSOON_RAIN to WeatherDefinition(WeatherId.MONSOON_RAIN, "Monsoon Downpour", "Softens soil (+30% soil pixel carving), replenishes surface water, and boosts Storm gear.", 1.15f, ElementType.STORM, 1.3f, 0.96f, 0xFF38BDF8, setOf(BiomeId.GRASSLANDS, BiomeId.VERDANT_FRONTIER), 0xFF1E3A5F, 0.18f),
        WeatherId.SANDSTORM to WeatherDefinition(WeatherId.SANDSTORM, "Abrasive Sandstorm", "High-velocity grit erodes Sandstone (+30% desert carving) and amplifies Corrosive tools.", 1.2f, ElementType.CORROSIVE, 1.3f, 0.9f, 0xFFF59E0B, setOf(BiomeId.SCORCHED_DUNES), 0xFFB45309, 0.24f),
        WeatherId.BLIZZARD to WeatherDefinition(WeatherId.BLIZZARD, "Sub-Zero Blizzard", "Freezing gale slows movement by 15% but fractures superheated rock and boosts Cryo carving.", 1.12f, ElementType.CRYO, 1.3f, 0.85f, 0xFFE0F2FE, setOf(BiomeId.FROSTPEAK_TUNDRA, BiomeId.VERDANT_FRONTIER), 0xFFBAE6FD, 0.25f),
        WeatherId.ASHFALL to WeatherDefinition(WeatherId.ASHFALL, "Volcanic Ashfall", "Ember fallout weakens ice blocks (+40% ice carving) and supercharges Thermal tools.", 1.18f, ElementType.THERMAL, 1.3f, 0.95f, 0xFFFB923C, setOf(BiomeId.GRASSLANDS, BiomeId.SCORCHED_DUNES), 0xFF431407, 0.19f)
    )

    fun isWeatherAllowedInBiome(weather: WeatherId, biome: BiomeId): Boolean {
        if (weather == WeatherId.CLEAR) return true
        val def = WEATHER_REGISTRY[weather] ?: return false
        return biome in def.allowedBiomes
    }

    fun rollNaturalWeatherForBiome(surfaceBiome: BiomeId, forceActive: Boolean = false): WeatherId {
        val candidates = WeatherId.entries.filter { it != WeatherId.CLEAR && isWeatherAllowedInBiome(it, surfaceBiome) }
        if (candidates.isEmpty()) return WeatherId.CLEAR
        if (!forceActive && Random.nextFloat() > 0.65f) return WeatherId.CLEAR
        return when (surfaceBiome) {
            BiomeId.SCORCHED_DUNES -> if (Random.nextFloat() < 0.78f) WeatherId.SANDSTORM else WeatherId.ASHFALL
            BiomeId.FROSTPEAK_TUNDRA -> WeatherId.BLIZZARD
            BiomeId.VERDANT_FRONTIER -> if (Random.nextFloat() < 0.62f) WeatherId.MONSOON_RAIN else WeatherId.BLIZZARD
            BiomeId.GRASSLANDS -> if (Random.nextFloat() < 0.74f) WeatherId.MONSOON_RAIN else WeatherId.ASHFALL
            else -> candidates[Random.nextInt(candidates.size)]
        }
    }

    val DEFAULT_BOSS_BLUEPRINTS: List<BossBlueprint> = listOf(
        BossBlueprint(
            id = "overworld_sentinel",
            name = "Tier 1: Overworld Guardian Archetype",
            title = "Horizon Construct · Locked Until Future Version",
            tier = 1,
            targetBiome = BiomeId.VERDANT_FRONTIER,
            maxHp = 750,
            baseDamage = 22,
            baseDefense = 6,
            width = 64f,
            height = 64f,
            primaryColorHex = 0xFFF59E0B,
            secondaryColorHex = 0xFFFEF08A,
            unlockDescription = "Boss spawning is currently locked for peaceful 16×16 per-pixel sandbox testing.",
            unlockedOreIds = listOf(BlockId.MYTHRIL_ORE, BlockId.COBALT_ORE),
            phases = listOf(
                BossPhaseBlueprint(0, "Phase 1: Aerial Recon Sweep", 1.0f, "hover_sweep", 1.0f, 1.0f, 1700L, "orb", 3, 0xFFF59E0B),
                BossPhaseBlueprint(1, "Phase 2: Overdrive Charge", 0.55f, "charge_dash", 1.45f, 0.85f, 1250L, "orb", 5, 0xFFEF4444)
            )
        ),
        BossBlueprint(
            id = "cavern_sovereign",
            name = "Tier 2: Subterranean Colossus Archetype",
            title = "Prismatic Sovereign · Locked Until Future Version",
            tier = 2,
            targetBiome = BiomeId.CRYSTAL_GROTTOS,
            maxHp = 1450,
            baseDamage = 34,
            baseDefense = 12,
            width = 74f,
            height = 74f,
            primaryColorHex = 0xFF38BDF8,
            secondaryColorHex = 0xFFC084FC,
            unlockDescription = "Boss spawning is currently locked for peaceful 16×16 per-pixel sandbox testing.",
            unlockedOreIds = listOf(BlockId.INFERNAL_ORE),
            phases = listOf(
                BossPhaseBlueprint(0, "Phase 1: Crystalline Refraction", 1.0f, "orbit_barrage", 1.1f, 1.1f, 1500L, "crystal_shard", 5, 0xFF38BDF8)
            )
        ),
        BossBlueprint(
            id = "underworld_titan",
            name = "Tier 3: Lowest-Level Sovereign Archetype",
            title = "Obsidian Mantle Titan · Locked Until Future Version",
            tier = 3,
            targetBiome = BiomeId.OBSIDIAN_UNDERWORLD,
            maxHp = 2400,
            baseDamage = 48,
            baseDefense = 18,
            width = 88f,
            height = 88f,
            primaryColorHex = 0xFFEF4444,
            secondaryColorHex = 0xFFFDE047,
            unlockDescription = "Boss spawning is currently locked for peaceful 16×16 per-pixel sandbox testing.",
            unlockedOreIds = emptyList(),
            phases = listOf(
                BossPhaseBlueprint(0, "Phase 1: Tectonic Magma Barrage", 1.0f, "hover_sweep", 1.2f, 1.2f, 1350L, "magma_meteor", 6, 0xFFF97316)
            )
        )
    )

    val ENEMY_ARCHETYPES: Map<String, EnemyArchetypeDef> = linkedMapOf(
        "meadow_slime" to EnemyArchetypeDef("meadow_slime", "Meadow Slime", "Grasslands · Day", 18f, 14f, EnemyLocomotionStyle.HOPPER, 32, 7, 1, 1.15f, -5.4f, 0.1f, "gelatinous_core", 1, 2, 0xFF14532D, 0xFF16A34A, 0xFF22C55E, 0xFF86EFAC, biomes = setOf(BiomeId.GRASSLANDS), diurnalOnly = true),
        "night_wraith" to EnemyArchetypeDef("night_wraith", "Night Wraith", "Surface · Night", 20f, 26f, EnemyLocomotionStyle.FLYER, 46, 12, 2, 1.45f, 0f, 0.2f, "shadow_essence", 1, 2, 0xFF2E1065, 0xFF4C1D95, 0xFF7E22CE, 0xFFE9D5FF, glowColorHex = 0x47A855F7, biomes = setOf(BiomeId.GRASSLANDS, BiomeId.VERDANT_FRONTIER, BiomeId.SCORCHED_DUNES), nocturnalOnly = true),
        "briar_beetle" to EnemyArchetypeDef("briar_beetle", "Briar Beetle", "Verdant Frontier · Day", 20f, 14f, EnemyLocomotionStyle.WALKER, 44, 10, 4, 1.25f, -4.6f, 0.3f, "chitin_husk", 1, 2, 0xFF1A2E05, 0xFF365314, 0xFF4D7C0F, 0xFFBEF264, biomes = setOf(BiomeId.VERDANT_FRONTIER), diurnalOnly = true),
        "timber_fang" to EnemyArchetypeDef("timber_fang", "Timber Fang", "Verdant Frontier · Night", 26f, 18f, EnemyLocomotionStyle.WALKER, 58, 14, 3, 1.75f, -5.8f, 0.25f, "chitin_husk", 1, 3, 0xFF291306, 0xFF542A10, 0xFF854D0E, 0xFFFBBF24, biomes = setOf(BiomeId.VERDANT_FRONTIER), nocturnalOnly = true),
        "dune_scorpion" to EnemyArchetypeDef("dune_scorpion", "Dune Scorpion", "Scorched Dunes", 24f, 16f, EnemyLocomotionStyle.WALKER, 54, 13, 4, 1.4f, -4.8f, 0.3f, "venom_stinger", 1, 2, 0xFF451A03, 0xFF92400E, 0xFFD97706, 0xFFA3E635, biomes = setOf(BiomeId.SCORCHED_DUNES)),
        "scarab_flyer" to EnemyArchetypeDef("scarab_flyer", "Scarab Flyer", "Scorched Dunes · Night", 18f, 15f, EnemyLocomotionStyle.FLYER, 48, 12, 3, 1.6f, 0f, 0.15f, "venom_stinger", 1, 2, 0xFF451A03, 0xFF78350F, 0xFFCA8A04, 0xFFFEF08A, biomes = setOf(BiomeId.SCORCHED_DUNES), nocturnalOnly = true),
        "cavern_bat" to EnemyArchetypeDef("cavern_bat", "Cavern Bat", "Shallow Underground", 18f, 14f, EnemyLocomotionStyle.FLYER, 38, 10, 2, 1.65f, 0f, 0.1f, "echo_wing", 1, 2, 0xFF1E293B, 0xFF334155, 0xFF64748B, 0xFFFB7185),
        "granite_crawler" to EnemyArchetypeDef("granite_crawler", "Granite Crawler", "Shallow Underground", 20f, 15f, EnemyLocomotionStyle.WALKER, 56, 12, 5, 1.15f, -5.0f, 0.4f, "chitin_husk", 1, 2, 0xFF1E293B, 0xFF334155, 0xFF64748B, 0xFF38BDF8, glowColorHex = 0x3338BDF8),
        "quartz_sentinel" to EnemyArchetypeDef("quartz_sentinel", "Quartz Sentinel", "Crystal Grottos", 22f, 28f, EnemyLocomotionStyle.FLYER, 82, 17, 7, 1.35f, 0f, 0.45f, "resonant_geode", 1, 2, 0xFF3B0764, 0xFF6B21A8, 0xFFA855F7, 0xFFF3E8FF, glowColorHex = 0x52C084FC, biomes = setOf(BiomeId.CRYSTAL_GROTTOS)),
        "spore_stalker" to EnemyArchetypeDef("spore_stalker", "Spore Stalker", "Mycelial Abyss", 20f, 22f, EnemyLocomotionStyle.HOPPER, 96, 19, 6, 1.4f, -5.8f, 0.35f, "bioluminescent_gland", 1, 2, 0xFF064E3B, 0xFF047857, 0xFF10B981, 0xFFA7F3D0, glowColorHex = 0x4710B981, biomes = setOf(BiomeId.MYCELIAL_ABYSS)),
        "abyssal_floater" to EnemyArchetypeDef("abyssal_floater", "Abyssal Floater", "Mycelial Abyss", 20f, 24f, EnemyLocomotionStyle.FLYER, 88, 18, 5, 1.3f, 0f, 0.25f, "bioluminescent_gland", 1, 3, 0xFF1E1B4B, 0xFF312E81, 0xFF4F46E5, 0xFF34D399, glowColorHex = 0x4D34D399, biomes = setOf(BiomeId.MYCELIAL_ABYSS)),
        "magma_imp" to EnemyArchetypeDef("magma_imp", "Magma Imp", "Obsidian Underworld", 20f, 22f, EnemyLocomotionStyle.FLYER, 115, 23, 8, 1.65f, 0f, 0.35f, "infernal_cinder_heart", 1, 2, 0xFF450A0A, 0xFF991B1B, 0xFFEF4444, 0xFFFDE047, glowColorHex = 0x57F97316, biomes = setOf(BiomeId.OBSIDIAN_UNDERWORLD)),
        "basalt_brute" to EnemyArchetypeDef("basalt_brute", "Basalt Brute", "Obsidian Underworld", 28f, 28f, EnemyLocomotionStyle.WALKER, 145, 26, 11, 1.15f, -5.2f, 0.6f, "infernal_cinder_heart", 1, 3, 0xFF18181B, 0xFF27272A, 0xFF52525B, 0xFFF97316, glowColorHex = 0x4DEF4444, biomes = setOf(BiomeId.OBSIDIAN_UNDERWORLD))
    )

    val CHARACTER_PART_SLOTS get() = CharacterCatalog.CHARACTER_PART_SLOTS
    val FUR_PALETTES get() = CharacterCatalog.FUR_PALETTES
    val CLOTH_PALETTES get() = CharacterCatalog.CLOTH_PALETTES
    val ARMOR_PALETTES get() = CharacterCatalog.ARMOR_PALETTES
    val FX_PALETTES get() = CharacterCatalog.FX_PALETTES

    /**
     * 1-to-1 with app.ts createStarterInventory():
     * Randomly selects Oak, Birch, or Ironwood and equips slots 0..4 (Sword, Axe, Pickaxe, Shovel, Chisel).
     */
    fun createStarterInventory(): List<InventorySlot?> {
        val list = MutableList<InventorySlot?>(24) { null }
        val timbers = listOf("oak", "birch", "ironwood")
        val chosen = timbers[Random.nextInt(timbers.size)]
        list[0] = InventorySlot("${chosen}_sword", 1, "standard")
        list[1] = InventorySlot("${chosen}_axe", 1, "standard")
        list[2] = InventorySlot("${chosen}_pickaxe", 1, "standard")
        list[3] = InventorySlot("${chosen}_shovel", 1, "standard")
        list[4] = InventorySlot("${chosen}_chisel", 1, "standard")
        return list
    }

    fun randomizeCharacterCustomization(): CharacterCustomization = CharacterCatalog.randomizeCharacterCustomization()

    private val WORLD_FIRST_WORDS = listOf(
        "Verdant", "Sunken", "Obsidian", "Gilded", "Frostpeak",
        "Mycelial", "Scorched", "Prismatic", "Runic", "Ember",
        "Whispering", "Ironwood", "Shattered", "Abyssal"
    )
    private val WORLD_SECOND_WORDS = listOf(
        "Hollow", "Basin", "Frontier", "Grotto", "Reach",
        "Bastion", "Chasm", "Expanse", "Sanctum", "Delve",
        "Ridge", "Vanguard", "Caldera", "Vale"
    )

    fun generateRandomWorldName(): String {
        val w1 = WORLD_FIRST_WORDS[Random.nextInt(WORLD_FIRST_WORDS.size)]
        val w2 = WORLD_SECOND_WORDS[Random.nextInt(WORLD_SECOND_WORDS.size)]
        return "$w1 $w2"
    }

    fun rollRandomFiveDigitSeed(): Int = Random.nextInt(10000, 99999)
}
