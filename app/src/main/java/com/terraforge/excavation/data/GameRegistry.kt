package com.terraforge.excavation.data

import com.terraforge.excavation.model.*
import kotlin.random.Random

object GameRegistry {
    const val ANY_WOOD_INGREDIENT_ID = "any_wood_pixels"
    val WOOD_PIXEL_ITEM_IDS = setOf("wood_pixels", "birch_wood_pixels", "ironwood_pixels")

    val BLOCK_REGISTRY: Map<BlockId, BlockMetadata> = mapOf(
        BlockId.AIR to BlockMetadata(
            id = BlockId.AIR,
            name = "Air",
            pixelHp = 0f,
            hardness = 0,
            materialResistance = 0f,
            solid = false,
            primaryColorHex = 0x00000000,
            secondaryColorHex = 0x00000000,
            accentColorHex = 0x00000000,
            dropPixelItemId = ""
        ),
        BlockId.GRASS to BlockMetadata(
            id = BlockId.GRASS,
            name = "Verdant Turf",
            pixelHp = 1.0f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = true,
            primaryColorHex = 0xFF75513E,
            secondaryColorHex = 0xFF22C55E,
            accentColorHex = 0xFF86EFAC,
            dropPixelItemId = "dirt_pixels"
        ),
        BlockId.DIRT to BlockMetadata(
            id = BlockId.DIRT,
            name = "Loam Soil",
            pixelHp = 0.9f,
            hardness = 5,
            materialResistance = 0.15f,
            solid = true,
            primaryColorHex = 0xFF75513E,
            secondaryColorHex = 0xFF55382B,
            accentColorHex = 0xFF946A52,
            dropPixelItemId = "dirt_pixels"
        ),
        BlockId.STONE to BlockMetadata(
            id = BlockId.STONE,
            name = "Granite Stone",
            pixelHp = 1.8f,
            hardness = 10,
            materialResistance = 0.45f,
            solid = true,
            primaryColorHex = 0xFF64748B,
            secondaryColorHex = 0xFF475569,
            accentColorHex = 0xFF94A3B8,
            dropPixelItemId = "stone_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.SAND to BlockMetadata(
            id = BlockId.SAND,
            name = "Scorched Sand",
            pixelHp = 0.85f,
            hardness = 5,
            materialResistance = 0.1f,
            solid = true,
            primaryColorHex = 0xFFEAB308,
            secondaryColorHex = 0xFFCA8A04,
            accentColorHex = 0xFFFEF08A,
            dropPixelItemId = "sand_pixels"
        ),
        BlockId.SANDSTONE to BlockMetadata(
            id = BlockId.SANDSTONE,
            name = "Hardened Sandstone",
            pixelHp = 2.1f,
            hardness = 12,
            materialResistance = 0.55f,
            solid = true,
            primaryColorHex = 0xFFC26119,
            secondaryColorHex = 0xFF92400E,
            accentColorHex = 0xFFEA8C38,
            dropPixelItemId = "sandstone_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.SNOW to BlockMetadata(
            id = BlockId.SNOW,
            name = "Glacial Snow",
            pixelHp = 0.8f,
            hardness = 5,
            materialResistance = 0.1f,
            solid = true,
            primaryColorHex = 0xFFE2E8F0,
            secondaryColorHex = 0xFFCBD5E1,
            accentColorHex = 0xFFF8FAFC,
            dropPixelItemId = "snow_pixels"
        ),
        BlockId.PERMAFROST to BlockMetadata(
            id = BlockId.PERMAFROST,
            name = "Permafrost Ice",
            pixelHp = 2.2f,
            hardness = 12,
            materialResistance = 0.6f,
            solid = true,
            primaryColorHex = 0xFF38BDF8,
            secondaryColorHex = 0xFF0284C7,
            accentColorHex = 0xFFBAE6FD,
            dropPixelItemId = "permafrost_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.WOOD to BlockMetadata(
            id = BlockId.WOOD,
            name = "Ancient Timber",
            pixelHp = 1.1f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = false,
            primaryColorHex = 0xFF92491D,
            secondaryColorHex = 0xFF5C280B,
            accentColorHex = 0xFFC27238,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.LEAVES to BlockMetadata(
            id = BlockId.LEAVES,
            name = "Canopy Foliage",
            pixelHp = 0.45f,
            hardness = 2,
            materialResistance = 0.05f,
            solid = false,
            primaryColorHex = 0xFF16A34A,
            secondaryColorHex = 0xFF14532D,
            accentColorHex = 0xFF86EFAC,
            dropPixelItemId = "foliage_pixels",
            preferredTool = ItemCategory.SWORD
        ),
        BlockId.COPPER_ORE to BlockMetadata(
            id = BlockId.COPPER_ORE,
            name = "Copper Vein",
            pixelHp = 2.4f,
            hardness = 12,
            materialResistance = 0.65f,
            solid = true,
            primaryColorHex = 0xFF64748B,
            secondaryColorHex = 0xFFEA580C,
            accentColorHex = 0xFFFB923C,
            dropPixelItemId = "copper_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.IRON_ORE to BlockMetadata(
            id = BlockId.IRON_ORE,
            name = "Iron Deposit",
            pixelHp = 3.1f,
            hardness = 25,
            materialResistance = 0.9f,
            solid = true,
            primaryColorHex = 0xFF475569,
            secondaryColorHex = 0xFFCBD5E1,
            accentColorHex = 0xFFF1F5F9,
            dropPixelItemId = "iron_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.CRYO_ORE to BlockMetadata(
            id = BlockId.CRYO_ORE,
            name = "Cryo-Shard Ore",
            pixelHp = 3.4f,
            hardness = 30,
            materialResistance = 1.0f,
            solid = true,
            lightEmission = floatArrayOf(0.15f, 0.45f, 0.65f),
            primaryColorHex = 0xFF0369A1,
            secondaryColorHex = 0xFF38BDF8,
            accentColorHex = 0xFFE0F2FE,
            dropPixelItemId = "cryo_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.QUARTZ_CRYSTAL to BlockMetadata(
            id = BlockId.QUARTZ_CRYSTAL,
            name = "Prismatic Quartz",
            pixelHp = 3.6f,
            hardness = 30,
            materialResistance = 1.1f,
            solid = true,
            lightEmission = floatArrayOf(0.55f, 0.25f, 0.75f),
            primaryColorHex = 0xFF6B21A8,
            secondaryColorHex = 0xFFC084FC,
            accentColorHex = 0xFFF3E8FF,
            dropPixelItemId = "quartz_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.MYTHRIL_ORE to BlockMetadata(
            id = BlockId.MYTHRIL_ORE,
            name = "Mythril Seam",
            pixelHp = 4.5f,
            hardness = 45,
            materialResistance = 1.4f,
            solid = true,
            lightEmission = floatArrayOf(0.1f, 0.65f, 0.55f),
            primaryColorHex = 0xFF334155,
            secondaryColorHex = 0xFF2DD4BF,
            accentColorHex = 0xFF99F6E4,
            dropPixelItemId = "mythril_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.FUNGAL_SOIL to BlockMetadata(
            id = BlockId.FUNGAL_SOIL,
            name = "Mycelial Matrix",
            pixelHp = 2.2f,
            hardness = 20,
            materialResistance = 0.6f,
            solid = true,
            lightEmission = floatArrayOf(0.15f, 0.2f, 0.55f),
            primaryColorHex = 0xFF1E1B4B,
            secondaryColorHex = 0xFF4338CA,
            accentColorHex = 0xFF818CF8,
            dropPixelItemId = "fungal_pixels"
        ),
        BlockId.SPORE_CAP to BlockMetadata(
            id = BlockId.SPORE_CAP,
            name = "Luminous Spore Cap",
            pixelHp = 1.6f,
            hardness = 10,
            materialResistance = 0.35f,
            solid = true,
            lightEmission = floatArrayOf(0.25f, 0.75f, 0.55f),
            primaryColorHex = 0xFF065F46,
            secondaryColorHex = 0xFF10B981,
            accentColorHex = 0xFF6EE7B7,
            dropPixelItemId = "spore_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.COBALT_ORE to BlockMetadata(
            id = BlockId.COBALT_ORE,
            name = "Abyssal Cobalt",
            pixelHp = 5.2f,
            hardness = 55,
            materialResistance = 1.7f,
            solid = true,
            lightEmission = floatArrayOf(0.15f, 0.35f, 0.85f),
            primaryColorHex = 0xFF1E293B,
            secondaryColorHex = 0xFF3B82F6,
            accentColorHex = 0xFF93C5FD,
            dropPixelItemId = "cobalt_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.BASALT to BlockMetadata(
            id = BlockId.BASALT,
            name = "Volcanic Basalt",
            pixelHp = 4.2f,
            hardness = 45,
            materialResistance = 1.3f,
            solid = true,
            primaryColorHex = 0xFF18181B,
            secondaryColorHex = 0xFF27272A,
            accentColorHex = 0xFF52525B,
            dropPixelItemId = "basalt_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.OBSIDIAN to BlockMetadata(
            id = BlockId.OBSIDIAN,
            name = "Vitrified Obsidian",
            pixelHp = 6.0f,
            hardness = 60,
            materialResistance = 2.0f,
            solid = true,
            lightEmission = floatArrayOf(0.25f, 0.1f, 0.35f),
            primaryColorHex = 0xFF09090B,
            secondaryColorHex = 0xFF3B0764,
            accentColorHex = 0xFF7E22CE,
            dropPixelItemId = "obsidian_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.INFERNAL_ORE to BlockMetadata(
            id = BlockId.INFERNAL_ORE,
            name = "Infernal Corestone",
            pixelHp = 7.2f,
            hardness = 75,
            materialResistance = 2.4f,
            solid = true,
            lightEmission = floatArrayOf(0.95f, 0.35f, 0.08f),
            primaryColorHex = 0xFF450A0A,
            secondaryColorHex = 0xFFEF4444,
            accentColorHex = 0xFFFBBF24,
            dropPixelItemId = "infernal_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.WOOD_PLANK to BlockMetadata(
            id = BlockId.WOOD_PLANK,
            name = "Timber Plank",
            pixelHp = 1.4f,
            hardness = 5,
            materialResistance = 0.25f,
            solid = true,
            primaryColorHex = 0xFF92400E,
            secondaryColorHex = 0xFF78350F,
            accentColorHex = 0xFFB45309,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.STONE_BRICK to BlockMetadata(
            id = BlockId.STONE_BRICK,
            name = "Fortified Stone Brick",
            pixelHp = 2.8f,
            hardness = 15,
            materialResistance = 0.75f,
            solid = true,
            primaryColorHex = 0xFF475569,
            secondaryColorHex = 0xFF334155,
            accentColorHex = 0xFF64748B,
            dropPixelItemId = "brick_pixels",
            preferredTool = ItemCategory.PICKAXE
        ),
        BlockId.WOOD_PLATFORM to BlockMetadata(
            id = BlockId.WOOD_PLATFORM,
            name = "Scaffolding Platform",
            pixelHp = 0.7f,
            hardness = 5,
            materialResistance = 0.1f,
            solid = false,
            platform = true,
            isFurniture = true,
            primaryColorHex = 0xFFB45309,
            secondaryColorHex = 0xFF78350F,
            accentColorHex = 0xFFF59E0B,
            dropPixelItemId = "oak_platform",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.TORCH to BlockMetadata(
            id = BlockId.TORCH,
            name = "Ember Torch",
            pixelHp = 0.4f,
            hardness = 2,
            materialResistance = 0f,
            solid = false,
            lightEmission = floatArrayOf(1.0f, 0.78f, 0.38f),
            primaryColorHex = 0xFF78350F,
            secondaryColorHex = 0xFFF59E0B,
            accentColorHex = 0xFFFEF08A,
            dropPixelItemId = "torch"
        ),
        BlockId.WORKBENCH to BlockMetadata(
            id = BlockId.WORKBENCH,
            name = "Artisan Workbench",
            pixelHp = 1.5f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = false,
            platform = true,
            isStation = true,
            isFurniture = true,
            primaryColorHex = 0xFF92400E,
            secondaryColorHex = 0xFFD97706,
            accentColorHex = 0xFFFDE68A,
            dropPixelItemId = "oak_workbench"
        ),
        BlockId.FURNACE to BlockMetadata(
            id = BlockId.FURNACE,
            name = "Smelting Furnace",
            pixelHp = 2.0f,
            hardness = 10,
            materialResistance = 0.4f,
            solid = false,
            platform = true,
            isStation = true,
            lightEmission = floatArrayOf(0.95f, 0.45f, 0.15f),
            primaryColorHex = 0xFF334155,
            secondaryColorHex = 0xFFEA580C,
            accentColorHex = 0xFFFACC15,
            dropPixelItemId = "furnace"
        ),
        BlockId.ANVIL to BlockMetadata(
            id = BlockId.ANVIL,
            name = "Forgemaster Anvil",
            pixelHp = 2.5f,
            hardness = 15,
            materialResistance = 0.6f,
            solid = false,
            platform = true,
            isStation = true,
            primaryColorHex = 0xFF475569,
            secondaryColorHex = 0xFF94A3B8,
            accentColorHex = 0xFFE2E8F0,
            dropPixelItemId = "anvil"
        ),
        BlockId.RUNIC_FORGE to BlockMetadata(
            id = BlockId.RUNIC_FORGE,
            name = "Runic Mythril Forge",
            pixelHp = 3.5f,
            hardness = 30,
            materialResistance = 1.0f,
            solid = false,
            platform = true,
            isStation = true,
            lightEmission = floatArrayOf(0.25f, 0.85f, 0.75f),
            primaryColorHex = 0xFF0F766E,
            secondaryColorHex = 0xFF2DD4BF,
            accentColorHex = 0xFFCCFBF1,
            dropPixelItemId = "runic_forge"
        ),
        BlockId.BOSS_ALTAR to BlockMetadata(
            id = BlockId.BOSS_ALTAR,
            name = "Titan Resonance Altar",
            pixelHp = 4.5f,
            hardness = 30,
            materialResistance = 1.2f,
            solid = false,
            platform = true,
            isStation = true,
            lightEmission = floatArrayOf(0.65f, 0.25f, 0.45f),
            primaryColorHex = 0xFF31102F,
            secondaryColorHex = 0xFFF43F5E,
            accentColorHex = 0xFFFDA4AF,
            dropPixelItemId = "stone_pixels"
        ),
        BlockId.BEDROCK to BlockMetadata(
            id = BlockId.BEDROCK,
            name = "Mantle Bedrock",
            pixelHp = 999999f,
            hardness = 999,
            materialResistance = 999f,
            solid = true,
            primaryColorHex = 0xFF09090B,
            secondaryColorHex = 0xFF18181B,
            accentColorHex = 0xFF27272A,
            dropPixelItemId = ""
        ),
        BlockId.GLASS to BlockMetadata(
            id = BlockId.GLASS,
            name = "Tempered Glass",
            pixelHp = 0.9f,
            hardness = 5,
            materialResistance = 0.15f,
            solid = true,
            primaryColorHex = 0xFF38BDF8,
            secondaryColorHex = 0xFF7DD3FC,
            accentColorHex = 0xFFE0F2FE,
            dropPixelItemId = "glass_pixels"
        ),
        BlockId.DOOR to BlockMetadata(
            id = BlockId.DOOR,
            name = "Timber Door",
            pixelHp = 1.4f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = true,
            isFurniture = true,
            isDoor = true,
            primaryColorHex = 0xFF92400E,
            secondaryColorHex = 0xFF78350F,
            accentColorHex = 0xFFD97706,
            dropPixelItemId = "oak_door"
        ),
        BlockId.TABLE to BlockMetadata(
            id = BlockId.TABLE,
            name = "Timber Table",
            pixelHp = 1.3f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = false,
            platform = true,
            isFurniture = true,
            primaryColorHex = 0xFF92400E,
            secondaryColorHex = 0xFF78350F,
            accentColorHex = 0xFFD97706,
            dropPixelItemId = "oak_table"
        ),
        BlockId.CHAIR to BlockMetadata(
            id = BlockId.CHAIR,
            name = "Timber Chair",
            pixelHp = 1.1f,
            hardness = 5,
            materialResistance = 0.15f,
            solid = false,
            platform = true,
            isFurniture = true,
            primaryColorHex = 0xFF92400E,
            secondaryColorHex = 0xFF78350F,
            accentColorHex = 0xFFD97706,
            dropPixelItemId = "oak_chair"
        ),
        BlockId.BENCH to BlockMetadata(
            id = BlockId.BENCH,
            name = "Timber Bench",
            pixelHp = 1.2f,
            hardness = 5,
            materialResistance = 0.15f,
            solid = false,
            platform = true,
            isFurniture = true,
            primaryColorHex = 0xFF92400E,
            secondaryColorHex = 0xFF78350F,
            accentColorHex = 0xFFD97706,
            dropPixelItemId = "oak_bench"
        ),
        BlockId.BED to BlockMetadata(
            id = BlockId.BED,
            name = "Homestead Bed",
            pixelHp = 1.5f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = false,
            platform = true,
            isFurniture = true,
            isBed = true,
            primaryColorHex = 0xFFB52B36,
            secondaryColorHex = 0xFF92400E,
            accentColorHex = 0xFFF7EEDB,
            dropPixelItemId = "oak_bed"
        ),
        BlockId.BOOKSHELF to BlockMetadata(
            id = BlockId.BOOKSHELF,
            name = "Scholar Bookshelf",
            pixelHp = 1.6f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = false,
            platform = true,
            isFurniture = true,
            primaryColorHex = 0xFF78350F,
            secondaryColorHex = 0xFFB52B36,
            accentColorHex = 0xFFFACC15,
            dropPixelItemId = "oak_bookshelf"
        ),
        BlockId.CHEST to BlockMetadata(
            id = BlockId.CHEST,
            name = "Storage Chest",
            pixelHp = 1.6f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = false,
            platform = true,
            isFurniture = true,
            isContainer = true,
            primaryColorHex = 0xFF92400E,
            secondaryColorHex = 0xFFD97706,
            accentColorHex = 0xFFFACC15,
            dropPixelItemId = "oak_chest"
        ),
        BlockId.CRATE to BlockMetadata(
            id = BlockId.CRATE,
            name = "Cargo Crate",
            pixelHp = 1.4f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = false,
            platform = true,
            isFurniture = true,
            isContainer = true,
            primaryColorHex = 0xFFB45309,
            secondaryColorHex = 0xFF78350F,
            accentColorHex = 0xFFFDE68A,
            dropPixelItemId = "oak_crate"
        ),
        BlockId.BARREL to BlockMetadata(
            id = BlockId.BARREL,
            name = "Cooper Barrel",
            pixelHp = 1.5f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = false,
            platform = true,
            isFurniture = true,
            isContainer = true,
            primaryColorHex = 0xFF78350F,
            secondaryColorHex = 0xFF52525B,
            accentColorHex = 0xFFD97706,
            dropPixelItemId = "oak_barrel"
        ),
        BlockId.CACTUS to BlockMetadata(
            id = BlockId.CACTUS,
            name = "Desert Cactus",
            pixelHp = 0.75f,
            hardness = 4,
            materialResistance = 0.1f,
            solid = false,
            contactDamage = 6,
            primaryColorHex = 0xFF3A7840,
            secondaryColorHex = 0xFF244F2E,
            accentColorHex = 0xFF8ED16B,
            dropPixelItemId = "cactus_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.BERRY_BUSH to BlockMetadata(
            id = BlockId.BERRY_BUSH,
            name = "Meadow Berry Bush",
            pixelHp = 0.45f,
            hardness = 2,
            materialResistance = 0.05f,
            solid = false,
            primaryColorHex = 0xFF15803D,
            secondaryColorHex = 0xFF166534,
            accentColorHex = 0xFFE11D48,
            dropPixelItemId = "foliage_pixels",
            preferredTool = ItemCategory.SWORD
        ),
        BlockId.TREE_SAPLING to BlockMetadata(
            id = BlockId.TREE_SAPLING,
            name = "Tree Sapling",
            pixelHp = 0.4f,
            hardness = 2,
            materialResistance = 0.05f,
            solid = false,
            primaryColorHex = 0xFF22C55E,
            secondaryColorHex = 0xFF8B5A2B,
            accentColorHex = 0xFF86EFAC,
            dropPixelItemId = "oak_seed",
            preferredTool = ItemCategory.AXE
        )
    )

    val MODIFIER_PREFIXES: Map<String, ModifierPrefix> = mapOf(
        "standard" to ModifierPrefix(
            id = "standard",
            name = "Standard",
            damageMult = 1.0f,
            miningSpeedMult = 1.0f,
            arcWidthMult = 1.0f,
            knockbackMult = 1.0f,
            colorHex = 0xFF6E5641,
            description = "Balanced baseline swing arc with no elemental bias."
        ),
        "shattering" to ModifierPrefix(
            id = "shattering",
            name = "Shattering",
            damageMult = 1.25f,
            miningSpeedMult = 1.3f,
            arcWidthMult = 1.15f,
            knockbackMult = 1.2f,
            elementBonus = ElementType.PHYSICAL,
            colorHex = 0xFF8C4600,
            description = "+25% pixel-carving damage & +15% wider swing arc."
        ),
        "molten" to ModifierPrefix(
            id = "molten",
            name = "Molten",
            damageMult = 1.3f,
            miningSpeedMult = 1.2f,
            arcWidthMult = 1.1f,
            knockbackMult = 1.15f,
            elementBonus = ElementType.THERMAL,
            weatherSynergy = WeatherId.ASHFALL,
            weatherBonusMult = 1.3f,
            colorHex = 0xFFB52B36,
            description = "+30% thermal carving power; melts Ice & surges +30% during Ashfall."
        ),
        "cryo_charged" to ModifierPrefix(
            id = "cryo_charged",
            name = "Cryo-Charged",
            damageMult = 1.28f,
            miningSpeedMult = 1.22f,
            arcWidthMult = 1.12f,
            knockbackMult = 1.1f,
            elementBonus = ElementType.CRYO,
            weatherSynergy = WeatherId.BLIZZARD,
            weatherBonusMult = 1.3f,
            colorHex = 0xFF1E4D7B,
            description = "+28% cryo carving power; fractures Infernal Ore & surges +30% in Blizzards."
        ),
        "tempest" to ModifierPrefix(
            id = "tempest",
            name = "Tempest",
            damageMult = 1.22f,
            miningSpeedMult = 1.35f,
            arcWidthMult = 1.25f,
            knockbackMult = 1.25f,
            elementBonus = ElementType.STORM,
            weatherSynergy = WeatherId.MONSOON_RAIN,
            weatherBonusMult = 1.35f,
            colorHex = 0xFF6B21A8,
            description = "+25% wider swing arc & +35% resonant pixel carving in Monsoon Rain."
        ),
        "corrosive" to ModifierPrefix(
            id = "corrosive",
            name = "Corrosive",
            damageMult = 1.32f,
            miningSpeedMult = 1.22f,
            arcWidthMult = 1.1f,
            knockbackMult = 1.05f,
            elementBonus = ElementType.CORROSIVE,
            weatherSynergy = WeatherId.SANDSTORM,
            weatherBonusMult = 1.3f,
            colorHex = 0xFF166534,
            description = "Halves material resistance per pixel and surges +30% in Sandstorms."
        ),
        "titan_forged" to ModifierPrefix(
            id = "titan_forged",
            name = "Titan-Forged",
            damageMult = 1.45f,
            miningSpeedMult = 1.35f,
            arcWidthMult = 1.3f,
            knockbackMult = 1.35f,
            elementBonus = ElementType.PHYSICAL,
            colorHex = 0xFF78350F,
            description = "Masterwork calibration granting +45% pixel carving budget and +30% swing arc."
        )
    )

    val ITEM_REGISTRY: Map<String, ItemDefinition> = buildMap {
        // Timber sets: Oak (0), Birch (1), Ironwood (2)
        data class TimberMeta(
            val key: String,
            val label: String,
            val species: Int,
            val color: Long,
            val accent: Long,
            val swordAsset: String,
            val axeAsset: String,
            val pickaxeAsset: String,
            val shovelAsset: String,
            val chiselAsset: String,
            val bucketAsset: String,
            val fishingRodAsset: String
        )

        val timbers = listOf(
            TimberMeta(
                "oak", "Oak", 0, 0xFFB67D4E, 0xFFDCA868,
                "aistudio/tool-oak-sword_1024x1024_nearest.png",
                "aistudio/tool-oak-axe_1024x1024_nearest_4135b4ab.png",
                "aistudio/tool-oak-pickaxe_1024x1024_nearest_0c249670.png",
                "aistudio/tool-oak-shovel_1024x1024_nearest_23abf849.png",
                "aistudio/tool-oak-chisel_1024x1024_nearest_16673f34.png",
                "aistudio/tool-oak-bucket_1024x1024_nearest_2374ba55.png",
                "aistudio/tool-oak-fishing-rod_1024x1024_nearest_7a8ff611.png"
            ),
            TimberMeta(
                "birch", "Birch", 1, 0xFFDDD0B5, 0xFFF7EFE0,
                "aistudio/tool-birch-sword_1024x1024_nearest.png",
                "aistudio/tool-birch-axe_1024x1024_nearest_ad785204.png",
                "aistudio/tool-birch-pickaxe_1024x1024_nearest_8f2df70e.png",
                "aistudio/tool-birch-shovel_1024x1024_nearest_22049531.png",
                "aistudio/tool-birch-chisel_1024x1024_nearest_5b5ce76b.png",
                "aistudio/tool-birch-bucket_1024x1024_nearest_74a63bdf.png",
                "aistudio/tool-birch-fishing-rod_1024x1024_nearest_af56934b.png"
            ),
            TimberMeta(
                "ironwood", "Ironwood", 2, 0xFF6E8093, 0xFFA9BACB,
                "aistudio/tool-ironwood-sword_1024x1024_nearest.png",
                "aistudio/tool-ironwood-axe_1024x1024_nearest_8fae7eb5.png",
                "aistudio/tool-ironwood-pickaxe_1024x1024_nearest_20a83207.png",
                "aistudio/tool-ironwood-shovel_1024x1024_nearest_8513652c.png",
                "aistudio/tool-ironwood-chisel_1024x1024_nearest_680eafe0.png",
                "aistudio/tool-ironwood-bucket_1024x1024_nearest_2414f828.png",
                "aistudio/tool-ironwood-fishing-rod_1024x1024_nearest_d2ed77aa.png"
            )
        )

        for (t in timbers) {
            put(
                "${t.key}_sword",
                ItemDefinition(
                    id = "${t.key}_sword",
                    name = "${t.label} Sword",
                    category = ItemCategory.SWORD,
                    description = "Dedicated combat blade with a 45° swing arc and 1.5-tile reach. Deals damage and knockback to enemies.",
                    maxStack = 1,
                    toolPower = 0,
                    weaponDamage = 16 + t.species * 3,
                    pixelCarveBudget = 0,
                    swingArcDegrees = 45f,
                    reachTiles = 1.5f,
                    iconColorHex = t.color,
                    iconAccentHex = t.accent,
                    spriteAssetPath = t.swordAsset,
                    woodSpecies = t.species,
                    tier = 0
                )
            )
            put(
                "${t.key}_axe",
                ItemDefinition(
                    id = "${t.key}_axe",
                    name = "${t.label} Axe",
                    category = ItemCategory.AXE,
                    description = "Starter ${t.label} axe with a 38° arc. Harvests trees, berry bushes, and desert cacti.",
                    maxStack = 1,
                    toolPower = 14 + t.species,
                    weaponDamage = 11 + t.species * 2,
                    pixelCarveBudget = 28 + t.species * 4,
                    swingArcDegrees = 38f,
                    reachTiles = 1.65f,
                    iconColorHex = t.color,
                    iconAccentHex = t.accent,
                    spriteAssetPath = t.axeAsset,
                    woodSpecies = t.species,
                    tier = 0
                )
            )
            put(
                "${t.key}_pickaxe",
                ItemDefinition(
                    id = "${t.key}_pickaxe",
                    name = "${t.label} Pickaxe",
                    category = ItemCategory.PICKAXE,
                    description = "Starter ${t.label} pickaxe. Excels at destroying terrain and ore blocks above the player's standing level (up to Copper tier).",
                    maxStack = 1,
                    toolPower = 14 + t.species,
                    weaponDamage = 10 + t.species * 2,
                    pixelCarveBudget = 32 + t.species * 4,
                    swingArcDegrees = 38f,
                    reachTiles = 1.75f,
                    iconColorHex = t.color,
                    iconAccentHex = t.accent,
                    spriteAssetPath = t.pickaxeAsset,
                    woodSpecies = t.species,
                    tier = 0
                )
            )
            put(
                "${t.key}_shovel",
                ItemDefinition(
                    id = "${t.key}_shovel",
                    name = "${t.label} Shovel",
                    category = ItemCategory.UTILITY_TOOL,
                    utilityKind = UtilityToolKind.SHOVEL,
                    description = "Starter ${t.label} shovel. Exclusively destroys terrain and mineral blocks under the player's standing level (up to Copper tier).",
                    maxStack = 1,
                    toolPower = 14 + t.species,
                    weaponDamage = 9 + t.species * 2,
                    pixelCarveBudget = 38 + t.species * 5,
                    swingArcDegrees = 48f,
                    reachTiles = 1.75f,
                    iconColorHex = t.color,
                    iconAccentHex = t.accent,
                    spriteAssetPath = t.shovelAsset,
                    woodSpecies = t.species,
                    tier = 0
                )
            )
            put(
                "${t.key}_chisel",
                ItemDefinition(
                    id = "${t.key}_chisel",
                    name = "${t.label} Artisan Chisel",
                    category = ItemCategory.UTILITY_TOOL,
                    utilityKind = UtilityToolKind.CHISEL,
                    description = "Precision sculpting tool that carves or restores individual 2×2 sub-pixels on blocks for visual shaping.",
                    maxStack = 1,
                    toolPower = 30 + t.species * 5,
                    weaponDamage = 8,
                    pixelCarveBudget = 4,
                    swingArcDegrees = 22f,
                    reachTiles = 2.2f,
                    iconColorHex = t.color,
                    iconAccentHex = t.accent,
                    spriteAssetPath = t.chiselAsset,
                    woodSpecies = t.species,
                    tier = 0
                )
            )
            put(
                "${t.key}_bucket",
                ItemDefinition(
                    id = "${t.key}_bucket",
                    name = "${t.label} Cooper Bucket",
                    category = ItemCategory.UTILITY_TOOL,
                    utilityKind = UtilityToolKind.BUCKET,
                    bucketConfig = BucketToolConfig(
                        maxFluidPixels = 64,
                        allowedFluids = if (t.species == 2) setOf(FluidType.WATER, FluidType.ACID) else setOf(FluidType.WATER),
                        acidProof = t.species == 2
                    ),
                    description = "Carries up to 64 fluid sub-pixels (1 full tile) of Water${if (t.species == 2) " or Acid" else ""}.",
                    maxStack = 1,
                    reachTiles = 4.0f,
                    iconColorHex = t.color,
                    iconAccentHex = t.accent,
                    spriteAssetPath = t.bucketAsset,
                    woodSpecies = t.species,
                    tier = 0
                )
            )
            put(
                "${t.key}_fishing_rod",
                ItemDefinition(
                    id = "${t.key}_fishing_rod",
                    name = "${t.label} Angler Rod",
                    category = ItemCategory.UTILITY_TOOL,
                    utilityKind = UtilityToolKind.FISHING_ROD,
                    description = "Cast into water basins with at least 32 water sub-pixels to catch Frontier Carp and Sunscale Perch.",
                    maxStack = 1,
                    reachTiles = 6.5f,
                    iconColorHex = t.color,
                    iconAccentHex = t.accent,
                    spriteAssetPath = t.fishingRodAsset,
                    woodSpecies = t.species,
                    tier = 0
                )
            )
        }

        // Higher-Tier Pickaxes (Destroy blocks above player standing level)
        put(
            "stone_pickaxe",
            ItemDefinition(
                id = "stone_pickaxe",
                name = "Granite Pickaxe",
                category = ItemCategory.PICKAXE,
                description = "Stone-quality pickaxe (45° arc, 1.9-tile reach). Destroys blocks above standing level up to Iron Deposits and Fungal Soil.",
                maxStack = 1,
                toolPower = 28,
                weaponDamage = 18,
                pixelCarveBudget = 46,
                swingArcDegrees = 45f,
                reachTiles = 1.9f,
                iconColorHex = 0xFF64748B,
                iconAccentHex = 0xFFE2E8F0,
                tier = 0
            )
        )
        put(
            "copper_pickaxe",
            ItemDefinition(
                id = "copper_pickaxe",
                name = "Copper Resonance Pickaxe",
                category = ItemCategory.PICKAXE,
                description = "Copper-quality pickaxe (55° arc, 2.1-tile reach). Destroys blocks above standing level up to Cryo-Shards and Prismatic Quartz.",
                maxStack = 1,
                toolPower = 38,
                weaponDamage = 24,
                pixelCarveBudget = 64,
                swingArcDegrees = 55f,
                reachTiles = 2.1f,
                iconColorHex = 0xFFEA580C,
                iconAccentHex = 0xFFFDBA74,
                tier = 1
            )
        )
        put(
            "iron_pickaxe",
            ItemDefinition(
                id = "iron_pickaxe",
                name = "Tempered Iron Pickaxe",
                category = ItemCategory.PICKAXE,
                description = "Iron-quality pickaxe (65° arc, 2.5-tile reach). Destroys blocks above standing level up to Mythril and Volcanic Basalt.",
                maxStack = 1,
                toolPower = 52,
                weaponDamage = 32,
                pixelCarveBudget = 92,
                swingArcDegrees = 65f,
                reachTiles = 2.5f,
                iconColorHex = 0xFFCBD5E1,
                iconAccentHex = 0xFFF8FAFC,
                tier = 1
            )
        )
        put(
            "mythril_pickaxe",
            ItemDefinition(
                id = "mythril_pickaxe",
                name = "Mythril Storm Pick",
                category = ItemCategory.PICKAXE,
                description = "Mythril-quality pickaxe (78° arc, 3.0-tile reach). Destroys blocks above standing level up to Cobalt, Obsidian, and Infernal Corestone.",
                maxStack = 1,
                toolPower = 78,
                weaponDamage = 44,
                pixelCarveBudget = 135,
                swingArcDegrees = 78f,
                reachTiles = 3.0f,
                element = ElementType.STORM,
                iconColorHex = 0xFF2DD4BF,
                iconAccentHex = 0xFFCCFBF1,
                tier = 2
            )
        )
        put(
            "infernal_breaker",
            ItemDefinition(
                id = "infernal_breaker",
                name = "Infernal Worldbreaker",
                category = ItemCategory.PICKAXE,
                description = "Apex Infernal pickaxe (90° arc, 3.5-tile reach). Carves any block above standing level at maximum speed.",
                maxStack = 1,
                toolPower = 120,
                weaponDamage = 60,
                pixelCarveBudget = 220,
                swingArcDegrees = 90f,
                reachTiles = 3.5f,
                element = ElementType.THERMAL,
                iconColorHex = 0xFFEF4444,
                iconAccentHex = 0xFFFDE047,
                tier = 3
            )
        )

        // Higher-Tier Shovels (Exclusively destroy blocks under player standing level)
        put(
            "stone_shovel",
            ItemDefinition(
                id = "stone_shovel",
                name = "Granite Trench Shovel",
                category = ItemCategory.UTILITY_TOOL,
                utilityKind = UtilityToolKind.SHOVEL,
                description = "Stone-quality shovel. Destroys blocks under the player's standing level up to Iron Deposits and Hardened Sandstone.",
                maxStack = 1,
                toolPower = 28,
                weaponDamage = 15,
                pixelCarveBudget = 54,
                swingArcDegrees = 52f,
                reachTiles = 1.95f,
                iconColorHex = 0xFF64748B,
                iconAccentHex = 0xFFE2E8F0,
                tier = 0
            )
        )
        put(
            "copper_shovel",
            ItemDefinition(
                id = "copper_shovel",
                name = "Copper Excavator Shovel",
                category = ItemCategory.UTILITY_TOOL,
                utilityKind = UtilityToolKind.SHOVEL,
                description = "Copper-quality shovel. Destroys blocks under the player's standing level up to Cryo-Shard Ore and Prismatic Quartz.",
                maxStack = 1,
                toolPower = 38,
                weaponDamage = 20,
                pixelCarveBudget = 74,
                swingArcDegrees = 58f,
                reachTiles = 2.2f,
                iconColorHex = 0xFFEA580C,
                iconAccentHex = 0xFFFDBA74,
                tier = 1
            )
        )
        put(
            "iron_shovel",
            ItemDefinition(
                id = "iron_shovel",
                name = "Tempered Iron Shovel",
                category = ItemCategory.UTILITY_TOOL,
                utilityKind = UtilityToolKind.SHOVEL,
                description = "Iron-quality shovel. Destroys blocks under the player's standing level up to Mythril Seams and Volcanic Basalt.",
                maxStack = 1,
                toolPower = 52,
                weaponDamage = 28,
                pixelCarveBudget = 104,
                swingArcDegrees = 66f,
                reachTiles = 2.55f,
                iconColorHex = 0xFFCBD5E1,
                iconAccentHex = 0xFFF8FAFC,
                tier = 1
            )
        )
        put(
            "mythril_shovel",
            ItemDefinition(
                id = "mythril_shovel",
                name = "Mythril Sinker Shovel",
                category = ItemCategory.UTILITY_TOOL,
                utilityKind = UtilityToolKind.SHOVEL,
                description = "Mythril-quality shovel. Destroys blocks under the player's standing level up to Abyssal Cobalt, Obsidian, and Infernal Corestone.",
                maxStack = 1,
                toolPower = 78,
                weaponDamage = 38,
                pixelCarveBudget = 148,
                swingArcDegrees = 78f,
                reachTiles = 3.0f,
                element = ElementType.STORM,
                iconColorHex = 0xFF2DD4BF,
                iconAccentHex = 0xFFCCFBF1,
                tier = 2
            )
        )
        put(
            "infernal_shovel",
            ItemDefinition(
                id = "infernal_shovel",
                name = "Infernal Mantle Spade",
                category = ItemCategory.UTILITY_TOOL,
                utilityKind = UtilityToolKind.SHOVEL,
                description = "Apex Infernal shovel. Rapidly excavates any block under the player's standing level.",
                maxStack = 1,
                toolPower = 120,
                weaponDamage = 52,
                pixelCarveBudget = 230,
                swingArcDegrees = 90f,
                reachTiles = 3.5f,
                element = ElementType.THERMAL,
                iconColorHex = 0xFFEF4444,
                iconAccentHex = 0xFFFDE047,
                tier = 3
            )
        )

        // Higher-Tier Axes (Exclusively destroy trees, bushes, cacti, and fungal spore caps)
        put(
            "stone_axe",
            ItemDefinition(
                id = "stone_axe",
                name = "Granite Cleaving Axe",
                category = ItemCategory.AXE,
                description = "Stone-quality axe. Rapidly fells trees, multi-tile berry bushes, and desert Saguaro cacti.",
                maxStack = 1,
                toolPower = 28,
                weaponDamage = 19,
                pixelCarveBudget = 48,
                swingArcDegrees = 45f,
                reachTiles = 1.85f,
                iconColorHex = 0xFF64748B,
                iconAccentHex = 0xFFE2E8F0,
                tier = 0
            )
        )
        put(
            "copper_axe",
            ItemDefinition(
                id = "copper_axe",
                name = "Copper Forester Axe",
                category = ItemCategory.AXE,
                description = "Copper-quality axe. Harvests dense Ironwood pines, giant trees, and luminous Spore Caps.",
                maxStack = 1,
                toolPower = 38,
                weaponDamage = 25,
                pixelCarveBudget = 68,
                swingArcDegrees = 52f,
                reachTiles = 2.1f,
                iconColorHex = 0xFFEA580C,
                iconAccentHex = 0xFFFDBA74,
                tier = 1
            )
        )
        put(
            "iron_axe",
            ItemDefinition(
                id = "iron_axe",
                name = "Tempered Iron Broadaxe",
                category = ItemCategory.AXE,
                description = "Iron-quality broadaxe with a 62° arc. Clears entire tree trunks, bushes, and cacti in sweeping strokes.",
                maxStack = 1,
                toolPower = 52,
                weaponDamage = 34,
                pixelCarveBudget = 96,
                swingArcDegrees = 62f,
                reachTiles = 2.4f,
                iconColorHex = 0xFFCBD5E1,
                iconAccentHex = 0xFFF8FAFC,
                tier = 1
            )
        )
        put(
            "mythril_axe",
            ItemDefinition(
                id = "mythril_axe",
                name = "Mythril Tempest Greataxe",
                category = ItemCategory.AXE,
                description = "Mythril-quality greataxe. Instantaneously harvests massive tree canopies, trunks, bushes, and cacti.",
                maxStack = 1,
                toolPower = 78,
                weaponDamage = 46,
                pixelCarveBudget = 145,
                swingArcDegrees = 75f,
                reachTiles = 2.9f,
                element = ElementType.STORM,
                iconColorHex = 0xFF2DD4BF,
                iconAccentHex = 0xFFCCFBF1,
                tier = 2
            )
        )
        put(
            "infernal_axe",
            ItemDefinition(
                id = "infernal_axe",
                name = "Infernal Timbercleaver",
                category = ItemCategory.AXE,
                description = "Apex Infernal axe. Fells any tree, bush, cactus, or fungal structure with a 88° arc.",
                maxStack = 1,
                toolPower = 120,
                weaponDamage = 64,
                pixelCarveBudget = 220,
                swingArcDegrees = 88f,
                reachTiles = 3.4f,
                element = ElementType.THERMAL,
                iconColorHex = 0xFFEF4444,
                iconAccentHex = 0xFFFDE047,
                tier = 3
            )
        )

        // Higher-Tier Swords, Buckets & Fishing Rods
        put(
            "stone_sword",
            ItemDefinition(
                id = "stone_sword",
                name = "Granite Edge Blade",
                category = ItemCategory.SWORD,
                description = "Stone-quality combat sword with a 54° arc and 1.8-tile reach. Deals danger exclusively to enemies.",
                maxStack = 1,
                toolPower = 0,
                weaponDamage = 28,
                pixelCarveBudget = 0,
                swingArcDegrees = 54f,
                reachTiles = 1.8f,
                iconColorHex = 0xFF64748B,
                iconAccentHex = 0xFFE2E8F0,
                tier = 0
            )
        )
        put(
            "copper_greatsword",
            ItemDefinition(
                id = "copper_greatsword",
                name = "Copper Cleaver",
                category = ItemCategory.SWORD,
                description = "Copper-quality combat blade with a 65° arc and 2.2-tile reach. Deals high danger to enemies.",
                maxStack = 1,
                toolPower = 0,
                weaponDamage = 42,
                pixelCarveBudget = 0,
                swingArcDegrees = 65f,
                reachTiles = 2.2f,
                iconColorHex = 0xFFFB923C,
                iconAccentHex = 0xFFFFEDD5,
                tier = 1
            )
        )
        put(
            "cryo_frostblade",
            ItemDefinition(
                id = "cryo_frostblade",
                name = "Frostpeak Gladius",
                category = ItemCategory.SWORD,
                description = "Tier 2 Cryo-infused combat blade with a 75° swing arc and 2.7-tile reach.",
                maxStack = 1,
                toolPower = 0,
                weaponDamage = 74,
                pixelCarveBudget = 0,
                swingArcDegrees = 75f,
                reachTiles = 2.7f,
                element = ElementType.CRYO,
                iconColorHex = 0xFF38BDF8,
                iconAccentHex = 0xFFE0F2FE,
                tier = 2
            )
        )
        put(
            "iron_bucket",
            ItemDefinition(
                id = "iron_bucket",
                name = "Tempered Iron Bucket",
                category = ItemCategory.UTILITY_TOOL,
                utilityKind = UtilityToolKind.BUCKET,
                bucketConfig = BucketToolConfig(
                    maxFluidPixels = 64,
                    allowedFluids = setOf(FluidType.WATER, FluidType.ACID),
                    acidProof = true
                ),
                description = "Reinforced iron bucket that safely carries up to 64 sub-pixels of Water or corrosive Acid.",
                maxStack = 1,
                reachTiles = 4.5f,
                iconColorHex = 0xFFCBD5E1,
                iconAccentHex = 0xFFF8FAFC,
                tier = 1
            )
        )
        put(
            "infernal_bucket",
            ItemDefinition(
                id = "infernal_bucket",
                name = "Obsidian Crucible Bucket",
                category = ItemCategory.UTILITY_TOOL,
                utilityKind = UtilityToolKind.BUCKET,
                bucketConfig = BucketToolConfig(
                    maxFluidPixels = 64,
                    allowedFluids = setOf(FluidType.WATER, FluidType.ACID, FluidType.MAGMA),
                    heatProof = true,
                    acidProof = true
                ),
                description = "Heat-proof crucible bucket capable of carrying Water, Acid, and molten Magma.",
                maxStack = 1,
                reachTiles = 5.0f,
                iconColorHex = 0xFF7E22CE,
                iconAccentHex = 0xFFFDE047,
                tier = 2
            )
        )
        put(
            "iron_fishing_rod",
            ItemDefinition(
                id = "iron_fishing_rod",
                name = "Master Iron Angler Rod",
                category = ItemCategory.UTILITY_TOOL,
                utilityKind = UtilityToolKind.FISHING_ROD,
                description = "High-tensile iron fishing pole. Casts into water pools with 32+ fluid pixels to reel in rare fish and sunken ore caches.",
                maxStack = 1,
                reachTiles = 8.0f,
                iconColorHex = 0xFFCBD5E1,
                iconAccentHex = 0xFF38BDF8,
                tier = 1
            )
        )

        // Armor Pieces
        put(
            "iron_helm",
            ItemDefinition(
                id = "iron_helm",
                name = "Vanguard Iron Helm",
                category = ItemCategory.ARMOR,
                armorSlot = "head",
                description = "+6 Defense & +12% Carving Speed.",
                maxStack = 1,
                defenseBonus = 6,
                miningBonus = 0.12f,
                iconColorHex = 0xFF94A3B8,
                iconAccentHex = 0xFFF1F5F9,
                tier = 1
            )
        )
        put(
            "iron_breastplate",
            ItemDefinition(
                id = "iron_breastplate",
                name = "Vanguard Iron Cuirass",
                category = ItemCategory.ARMOR,
                armorSlot = "chest",
                description = "+10 Defense & +15% Carve Power.",
                maxStack = 1,
                defenseBonus = 10,
                damageBonus = 0.15f,
                iconColorHex = 0xFF64748B,
                iconAccentHex = 0xFFE2E8F0,
                tier = 1
            )
        )
        put(
            "iron_greaves",
            ItemDefinition(
                id = "iron_greaves",
                name = "Vanguard Iron Greaves",
                category = ItemCategory.ARMOR,
                armorSlot = "legs",
                description = "+7 Defense, +12% Move Speed, & +10% Swing Arc Width.",
                maxStack = 1,
                defenseBonus = 7,
                arcBonus = 0.10f,
                speedBonus = 0.12f,
                iconColorHex = 0xFF475569,
                iconAccentHex = 0xFFCBD5E1,
                tier = 1
            )
        )
        put(
            "mythril_crown",
            ItemDefinition(
                id = "mythril_crown",
                name = "Mythril Resonance Crown",
                category = ItemCategory.ARMOR,
                armorSlot = "head",
                description = "+11 Defense, +22% Carving Speed, & +15% Reach.",
                maxStack = 1,
                defenseBonus = 11,
                miningBonus = 0.22f,
                reachBonus = 0.15f,
                iconColorHex = 0xFF2DD4BF,
                iconAccentHex = 0xFFCCFBF1,
                tier = 2
            )
        )
        put(
            "cobalt_aegis",
            ItemDefinition(
                id = "cobalt_aegis",
                name = "Abyssal Cobalt Aegis",
                category = ItemCategory.ARMOR,
                armorSlot = "chest",
                description = "+16 Defense, +25% Carve Power, & +15% Swing Arc.",
                maxStack = 1,
                defenseBonus = 16,
                damageBonus = 0.25f,
                arcBonus = 0.15f,
                iconColorHex = 0xFF3B82F6,
                iconAccentHex = 0xFF93C5FD,
                tier = 2
            )
        )
        put(
            "infernal_treads",
            ItemDefinition(
                id = "infernal_treads",
                name = "Infernal Magma Treads",
                category = ItemCategory.ARMOR,
                armorSlot = "legs",
                description = "+14 Defense, +22% Move Speed, +20% Carve Power, & +20% Reach.",
                maxStack = 1,
                defenseBonus = 14,
                damageBonus = 0.20f,
                reachBonus = 0.20f,
                speedBonus = 0.22f,
                iconColorHex = 0xFFEF4444,
                iconAccentHex = 0xFFFBBF24,
                tier = 3
            )
        )

        // Material Pixel Stacks (64 px = 1 block)
        fun addPixelStack(id: String, name: String, desc: String, block: BlockId, col: Long, acc: Long, species: Int = 0) {
            put(
                id,
                ItemDefinition(
                    id = id,
                    name = name,
                    category = ItemCategory.PIXEL_STACK,
                    description = desc,
                    maxStack = 999999,
                    placesBlockId = block,
                    pixelsPerPlacement = PIXELS_PER_FULL_BLOCK,
                    reachTiles = 5.5f,
                    iconColorHex = col,
                    iconAccentHex = acc,
                    woodSpecies = species
                )
            )
        }

        addPixelStack("wood_pixels", "Oak Timber Pixels", "Warm golden Oak timber pixels (64 px places 1 Oak Plank block).", BlockId.WOOD_PLANK, 0xFFB66F36, 0xFFE6AE68, 0)
        addPixelStack("birch_wood_pixels", "Birch Timber Pixels", "Pale ivory Birch timber pixels (64 px places 1 Birch Plank block).", BlockId.WOOD_PLANK, 0xFFDDD0B5, 0xFFF7EFE0, 1)
        addPixelStack("ironwood_pixels", "Ironwood Timber Pixels", "Dense slate Ironwood pixels (64 px places 1 Ironwood Plank block).", BlockId.WOOD_PLANK, 0xFF6E8093, 0xFFA9BACB, 2)
        addPixelStack("foliage_pixels", "Canopy Foliage Pixels", "Harvested leaf canopy pixels (64 px places 1 Foliage block).", BlockId.LEAVES, 0xFF15803D, 0xFF4ADE80)
        addPixelStack("dirt_pixels", "Loam Soil Pixel Stack", "Harvested earth pixels (64 px places 1 Loam Soil block).", BlockId.DIRT, 0xFF5C4033, 0xFF22C55E)
        addPixelStack("stone_pixels", "Granite Stone Pixel Stack", "Harvested granite pixels (64 px places 1 Granite Stone block).", BlockId.STONE, 0xFF64748B, 0xFF94A3B8)
        addPixelStack("sand_pixels", "Scorched Sand Pixel Stack", "Silica sand pixels (64 px places 1 Sand block).", BlockId.SAND, 0xFFEAB308, 0xFFFEF08A)
        addPixelStack("sandstone_pixels", "Sandstone Pixel Stack", "Desert sandstone pixels (64 px places 1 Sandstone block).", BlockId.SANDSTONE, 0xFFB45309, 0xFFF59E0B)
        addPixelStack("snow_pixels", "Glacial Snow Pixel Stack", "Frostpeak snow pixels (64 px places 1 Snow block).", BlockId.SNOW, 0xFFCBD5E1, 0xFFF8FAFC)
        addPixelStack("permafrost_pixels", "Permafrost Pixel Stack", "Sub-zero ice pixels (64 px places 1 Permafrost block).", BlockId.PERMAFROST, 0xFF0284C7, 0xFFBAE6FD)
        addPixelStack("copper_pixels", "Copper Ore Pixel Stack", "Metallic copper pixels for Copper tools and blocks.", BlockId.COPPER_ORE, 0xFFEA580C, 0xFFFB923C)
        addPixelStack("iron_pixels", "Iron Ore Pixel Stack", "Ferrous iron pixels for Anvils, Iron tools, and Vanguard Armor.", BlockId.IRON_ORE, 0xFF94A3B8, 0xFFF1F5F9)
        addPixelStack("cryo_pixels", "Cryo-Shard Pixel Stack", "Luminous sub-zero crystal pixels from Frostpeak Tundra.", BlockId.CRYO_ORE, 0xFF0369A1, 0xFF7DD3FC)
        addPixelStack("quartz_pixels", "Prismatic Quartz Pixels", "Resonant crystal pixels for reforging modifiers and light blocks.", BlockId.QUARTZ_CRYSTAL, 0xFF9333EA, 0xFFF3E8FF)
        addPixelStack("mythril_pixels", "Mythril Pixel Stack", "High-tensile subterranean mythril pixels from Crystal Grottos.", BlockId.MYTHRIL_ORE, 0xFF14B8A6, 0xFF99F6E4)
        addPixelStack("fungal_pixels", "Mycelial Matrix Pixels", "Bioluminescent fungal soil pixels from the Mycelial Abyss.", BlockId.FUNGAL_SOIL, 0xFF4338CA, 0xFF818CF8)
        addPixelStack("spore_pixels", "Luminous Spore Pixels", "Glowing spore cap pixels for torches and cavern lighting.", BlockId.SPORE_CAP, 0xFF10B981, 0xFF6EE7B7)
        addPixelStack("cobalt_pixels", "Abyssal Cobalt Pixels", "Deep subterranean cobalt pixels from the Mycelial Abyss.", BlockId.COBALT_ORE, 0xFF2563EB, 0xFF93C5FD)
        addPixelStack("basalt_pixels", "Volcanic Basalt Pixels", "Dark mantle rock pixels from the Obsidian Underworld.", BlockId.BASALT, 0xFF27272A, 0xFF71717A)
        addPixelStack("obsidian_pixels", "Vitrified Obsidian Pixels", "Volcanic glass pixels formed where water meets magma.", BlockId.OBSIDIAN, 0xFF581C87, 0xFFC084FC)
        addPixelStack("infernal_pixels", "Infernal Corestone Pixels", "Glowing mantle ore pixels from the lowest level.", BlockId.INFERNAL_ORE, 0xFFDC2626, 0xFFFBBF24)
        addPixelStack("brick_pixels", "Masonry Brick Pixels", "Dressed stone masonry pixels (64 px places 1 Stone Brick block).", BlockId.STONE_BRICK, 0xFF475569, 0xFF94A3B8)
        addPixelStack("glass_pixels", "Tempered Glass Pixels", "Transparent skylight pixels smelted from Sand (64 px per block).", BlockId.GLASS, 0xFF38BDF8, 0xFFE0F2FE)
        addPixelStack("cactus_pixels", "Cactus Flesh Pixels", "Succulent desert cactus pixels (64 px places 1 Cactus block).", BlockId.CACTUS, 0xFF3A7840, 0xFF8ED16B)

        // Seeds & Consumables
        put(
            "oak_seed",
            ItemDefinition(
                id = "oak_seed",
                name = "Oak Tree Seed",
                category = ItemCategory.TREE_SEED,
                description = "Plant on soil or turf to sprout an Oak Sapling.",
                maxStack = 999,
                placesBlockId = BlockId.TREE_SAPLING,
                pixelsPerPlacement = 1,
                reachTiles = 5f,
                iconColorHex = 0xFF22C55E,
                iconAccentHex = 0xFFB66F36,
                woodSpecies = 0
            )
        )
        put(
            "birch_seed",
            ItemDefinition(
                id = "birch_seed",
                name = "Birch Tree Seed",
                category = ItemCategory.TREE_SEED,
                description = "Plant on soil or turf to sprout a Birch Sapling.",
                maxStack = 999,
                placesBlockId = BlockId.TREE_SAPLING,
                pixelsPerPlacement = 1,
                reachTiles = 5f,
                iconColorHex = 0xFF84CC16,
                iconAccentHex = 0xFFF7EFE0,
                woodSpecies = 1
            )
        )
        put(
            "ironwood_seed",
            ItemDefinition(
                id = "ironwood_seed",
                name = "Ironwood Pine Seed",
                category = ItemCategory.TREE_SEED,
                description = "Plant on soil, turf, or snow to sprout an Ironwood Sapling.",
                maxStack = 999,
                placesBlockId = BlockId.TREE_SAPLING,
                pixelsPerPlacement = 1,
                reachTiles = 5f,
                iconColorHex = 0xFF0D9488,
                iconAccentHex = 0xFFA9BACB,
                woodSpecies = 2
            )
        )
        put(
            "wild_berry",
            ItemDefinition(
                id = "wild_berry",
                name = "Wild Meadow Berries",
                category = ItemCategory.CONSUMABLE,
                description = "Juicy ruby berries picked from Grasslands bushes. Restores 15 HP.",
                maxStack = 99,
                healAmount = 15,
                iconColorHex = 0xFFE11D48,
                iconAccentHex = 0xFFFDA4AF
            )
        )
        put(
            "cactus_fruit",
            ItemDefinition(
                id = "cactus_fruit",
                name = "Prickly Pear Fruit",
                category = ItemCategory.CONSUMABLE,
                description = "Sweet ruby cactus fruit from desert cacti. Restores 24 HP.",
                maxStack = 99,
                healAmount = 24,
                iconColorHex = 0xFFE11D48,
                iconAccentHex = 0xFFFDA4AF
            )
        )
        put(
            "frontier_carp",
            ItemDefinition(
                id = "frontier_carp",
                name = "Frontier Carp",
                category = ItemCategory.CONSUMABLE,
                description = "Freshwater river carp caught with an Angler Rod. Restores 20 HP.",
                maxStack = 99,
                healAmount = 20,
                iconColorHex = 0xFF38BDF8,
                iconAccentHex = 0xFFBAE6FD
            )
        )
        put(
            "sunscale_perch",
            ItemDefinition(
                id = "sunscale_perch",
                name = "Sunscale Perch",
                category = ItemCategory.CONSUMABLE,
                description = "Golden-scaled perch reeled from deep water basins. Restores 35 HP.",
                maxStack = 99,
                healAmount = 35,
                iconColorHex = 0xFFF59E0B,
                iconAccentHex = 0xFFFEF08A
            )
        )
        put(
            "abyssal_anglerfish",
            ItemDefinition(
                id = "abyssal_anglerfish",
                name = "Abyssal Anglerfish",
                category = ItemCategory.CONSUMABLE,
                description = "Bioluminescent deep-cavern fish caught with a Master Angler Rod. Restores 55 HP.",
                maxStack = 99,
                healAmount = 55,
                iconColorHex = 0xFF2DD4BF,
                iconAccentHex = 0xFFCCFBF1
            )
        )

        // Stations & Torches
        put(
            "torch",
            ItemDefinition(
                id = "torch",
                name = "Ember Torch",
                category = ItemCategory.STATION,
                description = "Radiates warm light outward and illuminates subterranean caverns.",
                maxStack = 999,
                placesBlockId = BlockId.TORCH,
                pixelsPerPlacement = 1,
                reachTiles = 5.5f,
                iconColorHex = 0xFFF59E0B,
                iconAccentHex = 0xFFFEF08A
            )
        )
        put(
            "furnace",
            ItemDefinition(
                id = "furnace",
                name = "Smelting Furnace",
                category = ItemCategory.STATION,
                description = "High-temperature masonry kiln for smelting glass, bricks, and metallic gear.",
                maxStack = 99,
                placesBlockId = BlockId.FURNACE,
                pixelsPerPlacement = 1,
                reachTiles = 5.0f,
                iconColorHex = 0xFF475569,
                iconAccentHex = 0xFFEA580C
            )
        )
        put(
            "anvil",
            ItemDefinition(
                id = "anvil",
                name = "Forgemaster Anvil",
                category = ItemCategory.STATION,
                description = "Heavy iron anvil required for forging Iron tools and Vanguard armor.",
                maxStack = 99,
                placesBlockId = BlockId.ANVIL,
                pixelsPerPlacement = 1,
                reachTiles = 5.0f,
                iconColorHex = 0xFF64748B,
                iconAccentHex = 0xFFE2E8F0
            )
        )
        put(
            "runic_forge",
            ItemDefinition(
                id = "runic_forge",
                name = "Runic Mythril Forge",
                category = ItemCategory.STATION,
                description = "Arcane subterranean forge for Mythril, Cobalt, and Infernal equipment.",
                maxStack = 99,
                placesBlockId = BlockId.RUNIC_FORGE,
                pixelsPerPlacement = 1,
                reachTiles = 5.0f,
                iconColorHex = 0xFF0F766E,
                iconAccentHex = 0xFF2DD4BF
            )
        )

        // Wood Furniture & Platforms across Oak, Birch, Ironwood
        data class PropAssetSpec(val suffix: String, val label: String, val blockId: BlockId, val cat: ItemCategory, val oakPng: String, val birchPng: String, val ironwoodPng: String)

        val propSpecs = listOf(
            PropAssetSpec("workbench", "Workbench", BlockId.WORKBENCH, ItemCategory.STATION, "aistudio/prop-oak-workbench_16x16_818b0fe7.png", "aistudio/prop-birch-workbench_16x16_42a27dc7.png", "aistudio/prop-ironwood-workbench_16x16_e21ad49d.png"),
            PropAssetSpec("platform", "Platform", BlockId.WOOD_PLATFORM, ItemCategory.FURNITURE, "aistudio/prop-oak-platform-center_16x16_2cf16381.png", "aistudio/prop-birch-platform-center_16x16_f76b3e02.png", "aistudio/prop-ironwood-platform-center_16x16_33d1348f.png"),
            PropAssetSpec("door", "Door", BlockId.DOOR, ItemCategory.FURNITURE, "aistudio/prop-oak-door-closed_8x16_06bb1138.png", "aistudio/prop-birch-door-closed_8x16_83d157a8.png", "aistudio/prop-ironwood-door-closed_8x16_266a0287.png"),
            PropAssetSpec("table", "Table", BlockId.TABLE, ItemCategory.FURNITURE, "aistudio/prop-oak-table_16x16_26f8319a.png", "aistudio/prop-birch-table_16x16_bb7dcde5.png", "aistudio/prop-ironwood-table_16x16_010c6712.png"),
            PropAssetSpec("chair", "Chair", BlockId.CHAIR, ItemCategory.FURNITURE, "aistudio/prop-oak-chair_16x16_c2c9152d.png", "aistudio/prop-birch-chair_16x16_8d6d9092.png", "aistudio/prop-ironwood-chair_16x16_d6b29140.png"),
            PropAssetSpec("bench", "Bench", BlockId.BENCH, ItemCategory.FURNITURE, "aistudio/prop-oak-bench_16x16_ee35ca06.png", "aistudio/prop-birch-bench_16x16_8b9109c9.png", "aistudio/prop-ironwood-bench_16x16_ea769c8a.png"),
            PropAssetSpec("bed", "Homestead Bed", BlockId.BED, ItemCategory.FURNITURE, "aistudio/prop-oak-bed_16x16_6f24b283.png", "aistudio/prop-birch-bed_16x16_40c8f096.png", "aistudio/prop-ironwood-bed_16x16_883e8dfe.png"),
            PropAssetSpec("bookshelf", "Bookshelf", BlockId.BOOKSHELF, ItemCategory.FURNITURE, "aistudio/prop-oak-bookshelf_16x16_f0198aea.png", "aistudio/prop-birch-bookshelf_16x16_9a70ba15.png", "aistudio/prop-ironwood-bookshelf_16x16_3c615036.png"),
            PropAssetSpec("chest", "Chest", BlockId.CHEST, ItemCategory.FURNITURE, "aistudio/prop-oak-chest_16x16_a0bb53b8.png", "aistudio/prop-birch-chest_16x16_ce99fb94.png", "aistudio/prop-ironwood-chest_16x16_65770316.png"),
            PropAssetSpec("crate", "Crate", BlockId.CRATE, ItemCategory.FURNITURE, "aistudio/prop-oak-crate_16x16_a5089e20.png", "aistudio/prop-birch-crate_16x16_bb02192c.png", "aistudio/prop-ironwood-crate_16x16_b8c5dfa0.png"),
            PropAssetSpec("barrel", "Barrel", BlockId.BARREL, ItemCategory.FURNITURE, "aistudio/prop-oak-barrel_16x16_08b2202e.png", "aistudio/prop-birch-barrel_16x16_d87c78c2.png", "aistudio/prop-ironwood-barrel_16x16_01e0e501.png")
        )

        for (t in timbers) {
            for (p in propSpecs) {
                val asset = when (t.species) {
                    0 -> p.oakPng
                    1 -> p.birchPng
                    else -> p.ironwoodPng
                }
                val id = "${t.key}_${p.suffix}"
                put(
                    id,
                    ItemDefinition(
                        id = id,
                        name = "${t.label} ${p.label}",
                        category = p.cat,
                        description = "Crafted ${t.label} ${p.label.lowercase()} for homestead base building.",
                        maxStack = 99,
                        placesBlockId = p.blockId,
                        pixelsPerPlacement = 1,
                        reachTiles = 5.5f,
                        iconColorHex = t.color,
                        iconAccentHex = t.accent,
                        spriteAssetPath = asset,
                        woodSpecies = t.species
                    )
                )
            }
        }

        // Monster Loot Drop Items (Bible Section 7.2)
        put(
            "gelatinous_core",
            ItemDefinition(
                id = "gelatinous_core",
                name = "Gelatinous Core",
                category = ItemCategory.PIXEL_STACK,
                description = "Translucent elastic core dropped by Meadow Slimes.",
                maxStack = 999,
                iconColorHex = 0xFF22C55E,
                iconAccentHex = 0xFF86EFAC
            )
        )
        put(
            "shadow_essence",
            ItemDefinition(
                id = "shadow_essence",
                name = "Shadow Essence",
                category = ItemCategory.PIXEL_STACK,
                description = "Condensed nocturnal wisp dropped by Night Wraiths.",
                maxStack = 999,
                iconColorHex = 0xFF6366F1,
                iconAccentHex = 0xFFC7D2FE
            )
        )
        put(
            "chitin_husk",
            ItemDefinition(
                id = "chitin_husk",
                name = "Chitin Husk",
                category = ItemCategory.PIXEL_STACK,
                description = "Hardened carapace plate harvested from frontier predators and crawlers.",
                maxStack = 999,
                iconColorHex = 0xFF854D0E,
                iconAccentHex = 0xFFFDE047
            )
        )
        put(
            "venom_stinger",
            ItemDefinition(
                id = "venom_stinger",
                name = "Venom Stinger",
                category = ItemCategory.PIXEL_STACK,
                description = "Barbed desert stinger dropped by Dune Scorpions and Scarab Flyers.",
                maxStack = 999,
                iconColorHex = 0xFFD97706,
                iconAccentHex = 0xFF84CC16
            )
        )
        put(
            "echo_wing",
            ItemDefinition(
                id = "echo_wing",
                name = "Echo Wing",
                category = ItemCategory.PIXEL_STACK,
                description = "Leathery subterranean membrane dropped by Cavern Bats.",
                maxStack = 999,
                iconColorHex = 0xFF475569,
                iconAccentHex = 0xFF94A3B8
            )
        )
        put(
            "resonant_geode",
            ItemDefinition(
                id = "resonant_geode",
                name = "Resonant Geode",
                category = ItemCategory.PIXEL_STACK,
                description = "Humming crystalline shard core dropped by Quartz Sentinels.",
                maxStack = 999,
                iconColorHex = 0xFFA855F7,
                iconAccentHex = 0xFFF0ABFC
            )
        )
        put(
            "bioluminescent_gland",
            ItemDefinition(
                id = "bioluminescent_gland",
                name = "Bioluminescent Gland",
                category = ItemCategory.PIXEL_STACK,
                description = "Glowing spore organ dropped by Spore Stalkers and Abyssal Floaters.",
                maxStack = 999,
                iconColorHex = 0xFF10B981,
                iconAccentHex = 0xFF6EE7B7
            )
        )
        put(
            "infernal_cinder_heart",
            ItemDefinition(
                id = "infernal_cinder_heart",
                name = "Infernal Cinder Heart",
                category = ItemCategory.PIXEL_STACK,
                description = "Molten mantle core dropped by Magma Imps and Basalt Brutes.",
                maxStack = 999,
                iconColorHex = 0xFFEF4444,
                iconAccentHex = 0xFFFDE047
            )
        )
    }

    val CRAFTING_RECIPES: List<CraftingRecipe> = buildList {
        val woodVariants = listOf(
            Triple("oak", "wood_pixels", "Oak"),
            Triple("birch", "birch_wood_pixels", "Birch"),
            Triple("ironwood", "ironwood_pixels", "Ironwood")
        )

        // Stations & Building
        add(
            CraftingRecipe(
                id = "craft_torch",
                resultItemId = "torch",
                resultCount = 4,
                ingredients = listOf(IngredientSpec(ANY_WOOD_INGREDIENT_ID, 16)),
                category = "stations"
            )
        )
        for ((wKey, wItem, _) in woodVariants) {
            add(
                CraftingRecipe(
                    id = "craft_${wKey}_workbench",
                    resultItemId = "${wKey}_workbench",
                    resultCount = 1,
                    ingredients = listOf(IngredientSpec(wItem, 64)),
                    category = "stations",
                    woodVariant = wKey
                )
            )
            add(
                CraftingRecipe(
                    id = "craft_${wKey}_platform",
                    resultItemId = "${wKey}_platform",
                    resultCount = 4,
                    ingredients = listOf(IngredientSpec(wItem, 32)),
                    category = "building",
                    woodVariant = wKey
                )
            )
        }
        add(
            CraftingRecipe(
                id = "craft_furnace",
                resultItemId = "furnace",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("stone_pixels", 128),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.WORKBENCH,
                category = "stations"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_anvil",
                resultItemId = "anvil",
                resultCount = 1,
                ingredients = listOf(IngredientSpec("iron_pixels", 128)),
                requiredStation = BlockId.FURNACE,
                category = "stations"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_runic_forge",
                resultItemId = "runic_forge",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("mythril_pixels", 128),
                    IngredientSpec("quartz_pixels", 64)
                ),
                requiredStation = BlockId.ANVIL,
                category = "stations"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_brick_pixels",
                resultItemId = "brick_pixels",
                resultCount = 64,
                ingredients = listOf(IngredientSpec("stone_pixels", 64)),
                requiredStation = BlockId.FURNACE,
                category = "building"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_glass_pixels",
                resultItemId = "glass_pixels",
                resultCount = 64,
                ingredients = listOf(IngredientSpec("sand_pixels", 64)),
                requiredStation = BlockId.FURNACE,
                category = "building"
            )
        )

        // Furniture sets
        val furnitureCosts = listOf(
            "door" to 48,
            "table" to 64,
            "chair" to 32,
            "bench" to 48,
            "bed" to 96,
            "bookshelf" to 96,
            "chest" to 64,
            "crate" to 48,
            "barrel" to 56
        )
        for ((wKey, wItem, _) in woodVariants) {
            for ((fSuffix, cost) in furnitureCosts) {
                add(
                    CraftingRecipe(
                        id = "craft_${wKey}_$fSuffix",
                        resultItemId = "${wKey}_$fSuffix",
                        resultCount = 1,
                        ingredients = listOf(IngredientSpec(wItem, cost)),
                        requiredStation = BlockId.WORKBENCH,
                        category = "furniture",
                        woodVariant = wKey
                    )
                )
            }
        }

        // Timber Tools & Weapons
        for ((wKey, wItem, _) in woodVariants) {
            add(
                CraftingRecipe(
                    id = "craft_${wKey}_pickaxe",
                    resultItemId = "${wKey}_pickaxe",
                    resultCount = 1,
                    ingredients = listOf(IngredientSpec(wItem, 96)),
                    category = "tools",
                    woodVariant = wKey
                )
            )
            add(
                CraftingRecipe(
                    id = "craft_${wKey}_axe",
                    resultItemId = "${wKey}_axe",
                    resultCount = 1,
                    ingredients = listOf(IngredientSpec(wItem, 80)),
                    category = "tools",
                    woodVariant = wKey
                )
            )
            add(
                CraftingRecipe(
                    id = "craft_${wKey}_shovel",
                    resultItemId = "${wKey}_shovel",
                    resultCount = 1,
                    ingredients = listOf(IngredientSpec(wItem, 64)),
                    category = "tools",
                    woodVariant = wKey
                )
            )
            add(
                CraftingRecipe(
                    id = "craft_${wKey}_chisel",
                    resultItemId = "${wKey}_chisel",
                    resultCount = 1,
                    ingredients = listOf(IngredientSpec(wItem, 64)),
                    category = "tools",
                    woodVariant = wKey
                )
            )
            add(
                CraftingRecipe(
                    id = "craft_${wKey}_bucket",
                    resultItemId = "${wKey}_bucket",
                    resultCount = 1,
                    ingredients = listOf(IngredientSpec(wItem, 64)),
                    requiredStation = BlockId.WORKBENCH,
                    category = "tools",
                    woodVariant = wKey
                )
            )
            add(
                CraftingRecipe(
                    id = "craft_${wKey}_fishing_rod",
                    resultItemId = "${wKey}_fishing_rod",
                    resultCount = 1,
                    ingredients = listOf(IngredientSpec(wItem, 80)),
                    requiredStation = BlockId.WORKBENCH,
                    category = "tools",
                    woodVariant = wKey
                )
            )
            add(
                CraftingRecipe(
                    id = "craft_${wKey}_sword",
                    resultItemId = "${wKey}_sword",
                    resultCount = 1,
                    ingredients = listOf(IngredientSpec(wItem, 80)),
                    category = "weapons",
                    woodVariant = wKey
                )
            )
        }

        // Higher-Tier Pickaxes, Shovels, Axes, Buckets, Fishing Rods & Weapons
        add(
            CraftingRecipe(
                id = "craft_stone_pickaxe",
                resultItemId = "stone_pickaxe",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("stone_pixels", 128),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.WORKBENCH,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_stone_shovel",
                resultItemId = "stone_shovel",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("stone_pixels", 96),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.WORKBENCH,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_stone_axe",
                resultItemId = "stone_axe",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("stone_pixels", 112),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.WORKBENCH,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_stone_sword",
                resultItemId = "stone_sword",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("stone_pixels", 112),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 48)
                ),
                requiredStation = BlockId.WORKBENCH,
                category = "weapons"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_copper_pickaxe",
                resultItemId = "copper_pickaxe",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("copper_pixels", 128),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.FURNACE,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_copper_shovel",
                resultItemId = "copper_shovel",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("copper_pixels", 96),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.FURNACE,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_copper_axe",
                resultItemId = "copper_axe",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("copper_pixels", 112),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.FURNACE,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_iron_pickaxe",
                resultItemId = "iron_pickaxe",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("iron_pixels", 160),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.ANVIL,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_iron_shovel",
                resultItemId = "iron_shovel",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("iron_pixels", 128),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.ANVIL,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_iron_axe",
                resultItemId = "iron_axe",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("iron_pixels", 144),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.ANVIL,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_iron_bucket",
                resultItemId = "iron_bucket",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("iron_pixels", 96)
                ),
                requiredStation = BlockId.ANVIL,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_iron_fishing_rod",
                resultItemId = "iron_fishing_rod",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("iron_pixels", 96),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 64)
                ),
                requiredStation = BlockId.ANVIL,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_mythril_pickaxe",
                resultItemId = "mythril_pickaxe",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("mythril_pixels", 192),
                    IngredientSpec("quartz_pixels", 64)
                ),
                requiredStation = BlockId.RUNIC_FORGE,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_mythril_shovel",
                resultItemId = "mythril_shovel",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("mythril_pixels", 160),
                    IngredientSpec("quartz_pixels", 64)
                ),
                requiredStation = BlockId.RUNIC_FORGE,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_mythril_axe",
                resultItemId = "mythril_axe",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("mythril_pixels", 176),
                    IngredientSpec("quartz_pixels", 64)
                ),
                requiredStation = BlockId.RUNIC_FORGE,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_infernal_breaker",
                resultItemId = "infernal_breaker",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("infernal_pixels", 256),
                    IngredientSpec("obsidian_pixels", 128)
                ),
                requiredStation = BlockId.RUNIC_FORGE,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_infernal_shovel",
                resultItemId = "infernal_shovel",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("infernal_pixels", 224),
                    IngredientSpec("obsidian_pixels", 96)
                ),
                requiredStation = BlockId.RUNIC_FORGE,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_infernal_axe",
                resultItemId = "infernal_axe",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("infernal_pixels", 224),
                    IngredientSpec("obsidian_pixels", 96)
                ),
                requiredStation = BlockId.RUNIC_FORGE,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_infernal_bucket",
                resultItemId = "infernal_bucket",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("obsidian_pixels", 128),
                    IngredientSpec("infernal_pixels", 96)
                ),
                requiredStation = BlockId.RUNIC_FORGE,
                category = "tools"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_copper_greatsword",
                resultItemId = "copper_greatsword",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("copper_pixels", 128),
                    IngredientSpec(ANY_WOOD_INGREDIENT_ID, 48)
                ),
                requiredStation = BlockId.FURNACE,
                category = "weapons"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_cryo_frostblade",
                resultItemId = "cryo_frostblade",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("cryo_pixels", 160),
                    IngredientSpec("iron_pixels", 96)
                ),
                requiredStation = BlockId.ANVIL,
                category = "weapons"
            )
        )

        // Armor Recipes
        add(
            CraftingRecipe(
                id = "craft_iron_helm",
                resultItemId = "iron_helm",
                resultCount = 1,
                ingredients = listOf(IngredientSpec("iron_pixels", 128)),
                requiredStation = BlockId.ANVIL,
                category = "armor"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_iron_breastplate",
                resultItemId = "iron_breastplate",
                resultCount = 1,
                ingredients = listOf(IngredientSpec("iron_pixels", 192)),
                requiredStation = BlockId.ANVIL,
                category = "armor"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_iron_greaves",
                resultItemId = "iron_greaves",
                resultCount = 1,
                ingredients = listOf(IngredientSpec("iron_pixels", 144)),
                requiredStation = BlockId.ANVIL,
                category = "armor"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_mythril_crown",
                resultItemId = "mythril_crown",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("mythril_pixels", 160),
                    IngredientSpec("quartz_pixels", 64)
                ),
                requiredStation = BlockId.RUNIC_FORGE,
                category = "armor"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_cobalt_aegis",
                resultItemId = "cobalt_aegis",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("cobalt_pixels", 220),
                    IngredientSpec("mythril_pixels", 96)
                ),
                requiredStation = BlockId.RUNIC_FORGE,
                category = "armor"
            )
        )
        add(
            CraftingRecipe(
                id = "craft_infernal_treads",
                resultItemId = "infernal_treads",
                resultCount = 1,
                ingredients = listOf(
                    IngredientSpec("infernal_pixels", 192),
                    IngredientSpec("obsidian_pixels", 96)
                ),
                requiredStation = BlockId.RUNIC_FORGE,
                category = "armor"
            )
        )
    }

    val BIOME_REGISTRY: Map<BiomeId, BiomeDefinition> = mapOf(
        BiomeId.GRASSLANDS to BiomeDefinition(
            id = BiomeId.GRASSLANDS,
            name = "Heartland Grasslands",
            stratum = "Overworld",
            description = "Central rolling meadows with Oak & Birch trees, berry bushes, and gentle water basins.",
            ambientColorHex = 0xFF22C55E,
            skyTopColorHex = 0xFF1E3A8A,
            skyBottomColorHex = 0xFF60A5FA,
            primaryBlocks = listOf("Verdant Turf", "Loam Soil", "Ancient Timber"),
            signatureOres = listOf("Copper Vein", "Iron Deposit"),
            hazardNote = "Safe central homestead spawn zone with regrowing wild berry bushes."
        ),
        BiomeId.VERDANT_FRONTIER to BiomeDefinition(
            id = BiomeId.VERDANT_FRONTIER,
            name = "Verdant Frontier",
            stratum = "Overworld",
            description = "Dense old-growth forest canopy teeming with tall timber, deep loam, and shallow copper seams.",
            ambientColorHex = 0xFF15803D,
            skyTopColorHex = 0xFF064E3B,
            skyBottomColorHex = 0xFF34D399,
            primaryBlocks = listOf("Verdant Turf", "Ancient Timber", "Canopy Foliage"),
            signatureOres = listOf("Copper Vein", "Iron Deposit"),
            hazardNote = "Frequent Monsoon Rain accelerates soil and turf excavation by +30%."
        ),
        BiomeId.SCORCHED_DUNES to BiomeDefinition(
            id = BiomeId.SCORCHED_DUNES,
            name = "Scorched Dunes",
            stratum = "Overworld",
            description = "Arid western desert of shifting granular sand dunes, hardened sandstone cliffs, and fruiting saguaros.",
            ambientColorHex = 0xFFEAB308,
            skyTopColorHex = 0xFF7C2D12,
            skyBottomColorHex = 0xFFFBBF24,
            primaryBlocks = listOf("Scorched Sand", "Hardened Sandstone", "Desert Cactus"),
            signatureOres = listOf("Copper Vein", "Prismatic Quartz"),
            hazardNote = "Granular sand collapses downward under gravity; wild cacti deal 6 contact damage."
        ),
        BiomeId.FROSTPEAK_TUNDRA to BiomeDefinition(
            id = BiomeId.FROSTPEAK_TUNDRA,
            name = "Frostpeak Tundra",
            stratum = "Overworld",
            description = "Glacial eastern highlands of snowdrifts, permafrost ice caverns, and dense Ironwood pines.",
            ambientColorHex = 0xFF38BDF8,
            skyTopColorHex = 0xFF0F172A,
            skyBottomColorHex = 0xFF7DD3FC,
            primaryBlocks = listOf("Glacial Snow", "Permafrost Ice", "Ironwood Timber"),
            signatureOres = listOf("Cryo-Shard Ore", "Iron Deposit"),
            hazardNote = "Blizzards empower Cryo weapons (+30%) while slightly slowing unsheltered travel."
        ),
        BiomeId.CRYSTAL_GROTTOS to BiomeDefinition(
            id = BiomeId.CRYSTAL_GROTTOS,
            name = "Crystal Grottos",
            stratum = "Underground",
            description = "Resonant subterranean geode caverns illuminated by Prismatic Quartz and Mythril seams.",
            ambientColorHex = 0xFFC084FC,
            skyTopColorHex = 0xFF1E1B4B,
            skyBottomColorHex = 0xFF4C1D95,
            primaryBlocks = listOf("Granite Stone", "Prismatic Quartz"),
            signatureOres = listOf("Prismatic Quartz", "Mythril Seam"),
            hazardNote = "High-hardness rock strata require Granite or Iron pickaxes to carve efficiently."
        ),
        BiomeId.MYCELIAL_ABYSS to BiomeDefinition(
            id = BiomeId.MYCELIAL_ABYSS,
            name = "Mycelial Abyss",
            stratum = "Underground",
            description = "Bioluminescent fungal caverns with glowing spore caps, acid pools, and Abyssal Cobalt.",
            ambientColorHex = 0xFF10B981,
            skyTopColorHex = 0xFF064E3B,
            skyBottomColorHex = 0xFF1E1B4B,
            primaryBlocks = listOf("Mycelial Matrix", "Luminous Spore Cap"),
            signatureOres = listOf("Abyssal Cobalt", "Mythril Seam"),
            hazardNote = "Caustic acid basins require Ironwood or metal buckets to scoop."
        ),
        BiomeId.OBSIDIAN_UNDERWORLD to BiomeDefinition(
            id = BiomeId.OBSIDIAN_UNDERWORLD,
            name = "Obsidian Underworld",
            stratum = "Lowest Level",
            description = "Deep volcanic mantle above the bedrock floor filled with basalt, obsidian, and glowing magma lakes.",
            ambientColorHex = 0xFFEF4444,
            skyTopColorHex = 0xFF18181B,
            skyBottomColorHex = 0xFF7F1D1D,
            primaryBlocks = listOf("Volcanic Basalt", "Vitrified Obsidian"),
            signatureOres = listOf("Infernal Corestone", "Vitrified Obsidian"),
            hazardNote = "Water meeting magma crystallizes into Vitrified Obsidian on contact."
        )
    )

    val WEATHER_REGISTRY: Map<WeatherId, WeatherDefinition> = mapOf(
        WeatherId.CLEAR to WeatherDefinition(
            id = WeatherId.CLEAR,
            name = "Clear Skies",
            description = "Calm frontier atmosphere with standard excavation and movement conditions.",
            miningMultiplier = 1.0f,
            elementBoost = ElementType.PHYSICAL,
            elementBoostMultiplier = 1.0f,
            movementSpeedMultiplier = 1.0f,
            particleColorHex = 0xFFFDE68A,
            allowedBiomes = BiomeId.entries.toSet(),
            hazeColorHex = 0x00000000,
            hazeAlpha = 0f
        ),
        WeatherId.MONSOON_RAIN to WeatherDefinition(
            id = WeatherId.MONSOON_RAIN,
            name = "Monsoon Rain",
            description = "Sky-borne downpour that fills exposed surface basins and boosts Storm carving by +35%.",
            miningMultiplier = 1.15f,
            elementBoost = ElementType.STORM,
            elementBoostMultiplier = 1.35f,
            movementSpeedMultiplier = 0.92f,
            particleColorHex = 0xFF38BDF8,
            allowedBiomes = setOf(BiomeId.GRASSLANDS, BiomeId.VERDANT_FRONTIER),
            hazeColorHex = 0xFF0F172A,
            hazeAlpha = 0.14f
        ),
        WeatherId.SANDSTORM to WeatherDefinition(
            id = WeatherId.SANDSTORM,
            name = "Raging Sandstorm",
            description = "Abrasive desert gale that boosts Corrosive carving by +30% and yields +20% mining speed.",
            miningMultiplier = 1.20f,
            elementBoost = ElementType.CORROSIVE,
            elementBoostMultiplier = 1.30f,
            movementSpeedMultiplier = 0.82f,
            particleColorHex = 0xFFF59E0B,
            allowedBiomes = setOf(BiomeId.SCORCHED_DUNES),
            hazeColorHex = 0xFF78350F,
            hazeAlpha = 0.22f
        ),
        WeatherId.BLIZZARD to WeatherDefinition(
            id = WeatherId.BLIZZARD,
            name = "Whiteout Blizzard",
            description = "Sub-zero squall boosting Cryo weapons by +30% and mining yield by +15%.",
            miningMultiplier = 1.15f,
            elementBoost = ElementType.CRYO,
            elementBoostMultiplier = 1.30f,
            movementSpeedMultiplier = 0.78f,
            particleColorHex = 0xFFE0F2FE,
            allowedBiomes = setOf(BiomeId.FROSTPEAK_TUNDRA, BiomeId.VERDANT_FRONTIER),
            hazeColorHex = 0xFFBAE6FD,
            hazeAlpha = 0.24f
        ),
        WeatherId.ASHFALL to WeatherDefinition(
            id = WeatherId.ASHFALL,
            name = "Volcanic Ashfall",
            description = "Thermal cinder fallout that boosts Thermal carving by +30% and mining yield by +25%.",
            miningMultiplier = 1.25f,
            elementBoost = ElementType.THERMAL,
            elementBoostMultiplier = 1.30f,
            movementSpeedMultiplier = 0.90f,
            particleColorHex = 0xFFFB923C,
            allowedBiomes = setOf(BiomeId.GRASSLANDS, BiomeId.SCORCHED_DUNES),
            hazeColorHex = 0xFF450A0A,
            hazeAlpha = 0.18f
        )
    )

    // Complete 13 Enemy Archetypes Table (Bible Section 2.2 & Section 7.2)
    val ENEMY_ARCHETYPES: List<EnemyArchetypeDef> = listOf(
        EnemyArchetypeDef(
            id = "meadow_slime",
            name = "Meadow Slime",
            width = 18f,
            height = 14f,
            style = EnemyLocomotionStyle.HOPPER,
            maxHp = 32,
            contactDamage = 7,
            defense = 1,
            speed = 1.15f,
            jumpVy = -5.4f,
            knockbackResistance = 0.10f,
            dropItemId = "gelatinous_core",
            dropMin = 1,
            dropMax = 2,
            darkColorHex = 0xFF14532D,
            secondaryColorHex = 0xFF16A34A,
            primaryColorHex = 0xFF4ADE80,
            accentColorHex = 0xFFDCFCE7,
            biomes = setOf(BiomeId.GRASSLANDS),
            diurnalOnly = true
        ),
        EnemyArchetypeDef(
            id = "night_wraith",
            name = "Night Wraith",
            width = 20f,
            height = 26f,
            style = EnemyLocomotionStyle.FLYER,
            maxHp = 46,
            contactDamage = 12,
            defense = 2,
            speed = 1.45f,
            jumpVy = 0.0f,
            knockbackResistance = 0.20f,
            dropItemId = "shadow_essence",
            dropMin = 1,
            dropMax = 2,
            darkColorHex = 0xFF1E1B4B,
            secondaryColorHex = 0xFF4338CA,
            primaryColorHex = 0xFF818CF8,
            accentColorHex = 0xFFE0E7FF,
            biomes = setOf(BiomeId.GRASSLANDS, BiomeId.VERDANT_FRONTIER, BiomeId.SCORCHED_DUNES),
            nocturnalOnly = true
        ),
        EnemyArchetypeDef(
            id = "briar_beetle",
            name = "Briar Beetle",
            width = 20f,
            height = 14f,
            style = EnemyLocomotionStyle.WALKER,
            maxHp = 44,
            contactDamage = 10,
            defense = 4,
            speed = 1.25f,
            jumpVy = -4.6f,
            knockbackResistance = 0.30f,
            dropItemId = "chitin_husk",
            dropMin = 1,
            dropMax = 2,
            darkColorHex = 0xFF14331A,
            secondaryColorHex = 0xFF15803D,
            primaryColorHex = 0xFF65A30D,
            accentColorHex = 0xFFBEF264,
            biomes = setOf(BiomeId.VERDANT_FRONTIER),
            diurnalOnly = true
        ),
        EnemyArchetypeDef(
            id = "timber_fang",
            name = "Timber Fang",
            width = 26f,
            height = 18f,
            style = EnemyLocomotionStyle.WALKER,
            maxHp = 58,
            contactDamage = 14,
            defense = 3,
            speed = 1.75f,
            jumpVy = -5.8f,
            knockbackResistance = 0.25f,
            dropItemId = "chitin_husk",
            dropMin = 1,
            dropMax = 3,
            darkColorHex = 0xFF27170C,
            secondaryColorHex = 0xFF5C3A21,
            primaryColorHex = 0xFF9A6B47,
            accentColorHex = 0xFFFDE047,
            biomes = setOf(BiomeId.VERDANT_FRONTIER),
            nocturnalOnly = true
        ),
        EnemyArchetypeDef(
            id = "dune_scorpion",
            name = "Dune Scorpion",
            width = 24f,
            height = 16f,
            style = EnemyLocomotionStyle.WALKER,
            maxHp = 54,
            contactDamage = 13,
            defense = 4,
            speed = 1.40f,
            jumpVy = -4.8f,
            knockbackResistance = 0.30f,
            dropItemId = "venom_stinger",
            dropMin = 1,
            dropMax = 2,
            darkColorHex = 0xFF451A03,
            secondaryColorHex = 0xFF92400E,
            primaryColorHex = 0xFFD97706,
            accentColorHex = 0xFF84CC16,
            biomes = setOf(BiomeId.SCORCHED_DUNES)
        ),
        EnemyArchetypeDef(
            id = "scarab_flyer",
            name = "Scarab Flyer",
            width = 18f,
            height = 15f,
            style = EnemyLocomotionStyle.FLYER,
            maxHp = 48,
            contactDamage = 12,
            defense = 3,
            speed = 1.60f,
            jumpVy = 0.0f,
            knockbackResistance = 0.15f,
            dropItemId = "venom_stinger",
            dropMin = 1,
            dropMax = 2,
            darkColorHex = 0xFF3B1A08,
            secondaryColorHex = 0xFFB45309,
            primaryColorHex = 0xFFF59E0B,
            accentColorHex = 0xFF38BDF8,
            biomes = setOf(BiomeId.SCORCHED_DUNES),
            nocturnalOnly = true
        ),
        EnemyArchetypeDef(
            id = "cavern_bat",
            name = "Cavern Bat",
            width = 18f,
            height = 14f,
            style = EnemyLocomotionStyle.FLYER,
            maxHp = 38,
            contactDamage = 10,
            defense = 2,
            speed = 1.65f,
            jumpVy = 0.0f,
            knockbackResistance = 0.10f,
            dropItemId = "echo_wing",
            dropMin = 1,
            dropMax = 2,
            darkColorHex = 0xFF1E293B,
            secondaryColorHex = 0xFF334155,
            primaryColorHex = 0xFF64748B,
            accentColorHex = 0xFFF43F5E,
            biomes = setOf(BiomeId.CRYSTAL_GROTTOS)
        ),
        EnemyArchetypeDef(
            id = "granite_crawler",
            name = "Granite Crawler",
            width = 20f,
            height = 15f,
            style = EnemyLocomotionStyle.WALKER,
            maxHp = 56,
            contactDamage = 12,
            defense = 5,
            speed = 1.15f,
            jumpVy = -5.0f,
            knockbackResistance = 0.40f,
            dropItemId = "chitin_husk",
            dropMin = 1,
            dropMax = 2,
            darkColorHex = 0xFF1F2937,
            secondaryColorHex = 0xFF4B5563,
            primaryColorHex = 0xFF9CA3AF,
            accentColorHex = 0xFFFBBF24,
            biomes = setOf(BiomeId.CRYSTAL_GROTTOS)
        ),
        EnemyArchetypeDef(
            id = "quartz_sentinel",
            name = "Quartz Sentinel",
            width = 22f,
            height = 28f,
            style = EnemyLocomotionStyle.FLYER,
            maxHp = 82,
            contactDamage = 17,
            defense = 7,
            speed = 1.35f,
            jumpVy = 0.0f,
            knockbackResistance = 0.45f,
            dropItemId = "resonant_geode",
            dropMin = 1,
            dropMax = 2,
            darkColorHex = 0xFF3B0764,
            secondaryColorHex = 0xFF7E22CE,
            primaryColorHex = 0xFFC084FC,
            accentColorHex = 0xFF2DD4BF,
            biomes = setOf(BiomeId.CRYSTAL_GROTTOS)
        ),
        EnemyArchetypeDef(
            id = "spore_stalker",
            name = "Spore Stalker",
            width = 20f,
            height = 22f,
            style = EnemyLocomotionStyle.HOPPER,
            maxHp = 96,
            contactDamage = 19,
            defense = 6,
            speed = 1.40f,
            jumpVy = -5.8f,
            knockbackResistance = 0.35f,
            dropItemId = "bioluminescent_gland",
            dropMin = 1,
            dropMax = 2,
            darkColorHex = 0xFF064E3B,
            secondaryColorHex = 0xFF059669,
            primaryColorHex = 0xFF34D399,
            accentColorHex = 0xFFA7F3D0,
            biomes = setOf(BiomeId.MYCELIAL_ABYSS)
        ),
        EnemyArchetypeDef(
            id = "abyssal_floater",
            name = "Abyssal Floater",
            width = 20f,
            height = 24f,
            style = EnemyLocomotionStyle.FLYER,
            maxHp = 88,
            contactDamage = 18,
            defense = 5,
            speed = 1.30f,
            jumpVy = 0.0f,
            knockbackResistance = 0.25f,
            dropItemId = "bioluminescent_gland",
            dropMin = 1,
            dropMax = 3,
            darkColorHex = 0xFF0C4A6E,
            secondaryColorHex = 0xFF0284C7,
            primaryColorHex = 0xFF38BDF8,
            accentColorHex = 0xFF6EE7B7,
            biomes = setOf(BiomeId.MYCELIAL_ABYSS)
        ),
        EnemyArchetypeDef(
            id = "magma_imp",
            name = "Magma Imp",
            width = 20f,
            height = 22f,
            style = EnemyLocomotionStyle.FLYER,
            maxHp = 115,
            contactDamage = 23,
            defense = 8,
            speed = 1.65f,
            jumpVy = 0.0f,
            knockbackResistance = 0.35f,
            dropItemId = "infernal_cinder_heart",
            dropMin = 1,
            dropMax = 2,
            darkColorHex = 0xFF450A0A,
            secondaryColorHex = 0xFFB91C1C,
            primaryColorHex = 0xFFEF4444,
            accentColorHex = 0xFFFDE047,
            biomes = setOf(BiomeId.OBSIDIAN_UNDERWORLD)
        ),
        EnemyArchetypeDef(
            id = "basalt_brute",
            name = "Basalt Brute",
            width = 28f,
            height = 28f,
            style = EnemyLocomotionStyle.WALKER,
            maxHp = 145,
            contactDamage = 26,
            defense = 11,
            speed = 1.15f,
            jumpVy = -5.2f,
            knockbackResistance = 0.60f,
            dropItemId = "infernal_cinder_heart",
            dropMin = 1,
            dropMax = 3,
            darkColorHex = 0xFF18181B,
            secondaryColorHex = 0xFF3F3F46,
            primaryColorHex = 0xFF71717A,
            accentColorHex = 0xFFFB923C,
            biomes = setOf(BiomeId.OBSIDIAN_UNDERWORLD)
        )
    )

    val DEFAULT_BOSS_BLUEPRINTS: List<BossBlueprint> = listOf(
        BossBlueprint(
            id = "warden_briar",
            name = "Sylvan Golem: Briarheart",
            title = "Guardian of the Verdant Frontier",
            tier = 1,
            targetBiome = BiomeId.VERDANT_FRONTIER,
            maxHp = 1800,
            baseDamage = 24,
            baseDefense = 8,
            primaryColorHex = 0xFF15803D,
            secondaryColorHex = 0xFFF59E0B,
            unlockDescription = "Dormant Tier 1 Resonance Altar boss. Unlocks Mythril & Crystal Grottos progression in a future update.",
            phases = listOf(
                BossPhaseBlueprint(0, "Canopy Awakening", 1.0f, "hover_sweep"),
                BossPhaseBlueprint(1, "Bramble Surge", 0.5f, "charge_dash")
            )
        ),
        BossBlueprint(
            id = "prism_archon",
            name = "Archon of the Grotto",
            title = "Crystalline Resonance Sovereign",
            tier = 2,
            targetBiome = BiomeId.CRYSTAL_GROTTOS,
            maxHp = 3400,
            baseDamage = 38,
            baseDefense = 16,
            primaryColorHex = 0xFF9333EA,
            secondaryColorHex = 0xFF2DD4BF,
            unlockDescription = "Dormant Tier 2 Resonance Altar boss. Unlocks Abyssal Cobalt & Underworld Seals in a future update.",
            phases = listOf(
                BossPhaseBlueprint(0, "Prismatic Orbit", 1.0f, "orbit_barrage"),
                BossPhaseBlueprint(1, "Shatter Nova", 0.65f, "teleport_slam"),
                BossPhaseBlueprint(2, "Mythril Overdrive", 0.3f, "charge_dash")
            )
        ),
        BossBlueprint(
            id = "igneous_titan",
            name = "Pyroclast: Mantle Titan",
            title = "Sovereign of the Obsidian Underworld",
            tier = 3,
            targetBiome = BiomeId.OBSIDIAN_UNDERWORLD,
            maxHp = 5600,
            baseDamage = 55,
            baseDefense = 24,
            primaryColorHex = 0xFFDC2626,
            secondaryColorHex = 0xFFFBBF24,
            unlockDescription = "Dormant Tier 3 Apex Resonance boss residing above the Mantle Bedrock.",
            phases = listOf(
                BossPhaseBlueprint(0, "Magma Tide", 1.0f, "hover_sweep"),
                BossPhaseBlueprint(1, "Obsidian Cataclysm", 0.55f, "orbit_barrage"),
                BossPhaseBlueprint(2, "Corestone Supernova", 0.25f, "teleport_slam")
            )
        )
    )

    val CHARACTER_PART_SLOTS: List<CharacterPartSlotSpec> = listOf(
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.CLOAK_BACK,
            armorSlotBinding = "chest",
            variants = listOf(
                CharacterPartVariant("heroic_cloak", "Heroic Mantle", "heroic"),
                CharacterPartVariant("slender_cloak", "Slender Cape", "slender"),
                CharacterPartVariant("chibi_cloak", "Chibi Cloak", "chibi", "aistudio/01_cloak_back_60f_4x_29474c48.png", "aistudio/01_cloak_back_indexed_lut_60f_4x_696070bc.png"),
                CharacterPartVariant("none", "None", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.TAIL,
            variants = listOf(
                CharacterPartVariant("heroic_tail", "Heroic Tail", "heroic"),
                CharacterPartVariant("slender_tail", "Slender Whip", "slender"),
                CharacterPartVariant("chibi_tail", "Chibi Tuft", "chibi", "aistudio/02_tail_60f_4x_e3db3110.png", "aistudio/02_tail_indexed_lut_60f_4x_e75a0899.png"),
                CharacterPartVariant("none", "None", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.BODY_LIMBS,
            variants = listOf(
                CharacterPartVariant("heroic_body", "Heroic Frame", "heroic"),
                CharacterPartVariant("slender_body", "Slender Frame", "slender"),
                CharacterPartVariant("chibi_body", "Chibi Frame", "chibi", "aistudio/03_body_limbs_60f_4x_34efa55e.png", "aistudio/03_body_limbs_indexed_lut_60f_4x_2273f9f6.png")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.HEAD_SNOUT_EYE,
            variants = listOf(
                CharacterPartVariant("heroic_head", "Heroic Head", "heroic"),
                CharacterPartVariant("slender_head", "Slender Head", "slender"),
                CharacterPartVariant("chibi_head", "Chibi Head", "chibi", "aistudio/04_head_snout_eye_60f_4x_8f9429ac.png", "aistudio/04_head_snout_eye_indexed_lut_60f_4x_1fb634b1.png")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.HORNS_CREST,
            armorSlotBinding = "head",
            variants = listOf(
                CharacterPartVariant("heroic_horns", "Heroic Crest", "heroic"),
                CharacterPartVariant("slender_horns", "Slender Horns", "slender"),
                CharacterPartVariant("chibi_horns", "Chibi Ridge", "chibi", "aistudio/05_horns_crest_60f_4x_c2402846.png", "aistudio/05_horns_crest_indexed_lut_60f_4x_fc54de54.png"),
                CharacterPartVariant("none", "None", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.MARKINGS_SCARS,
            variants = listOf(
                CharacterPartVariant("none", "None", "none"),
                CharacterPartVariant("markings_slot_01", "Markings Layer", "chibi", "aistudio/06_markings_scars_60f_4x_c6ba7cec.png", "aistudio/06_markings_scars_indexed_lut_60f_4x_c6ba7cec.png")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.GREAVES_BOOTS,
            armorSlotBinding = "legs",
            variants = listOf(
                CharacterPartVariant("heroic_greaves", "Heroic Greaves", "heroic"),
                CharacterPartVariant("slender_greaves", "Slender Boots", "slender"),
                CharacterPartVariant("chibi_greaves", "Chibi Greaves", "chibi", "aistudio/07_greaves_boots_60f_4x_8356ffb6.png", "aistudio/07_greaves_boots_indexed_lut_60f_4x_0384e7c9.png"),
                CharacterPartVariant("none", "Barefoot", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.TORSO_KILT_COLLAR,
            armorSlotBinding = "chest",
            variants = listOf(
                CharacterPartVariant("heroic_torso", "Heroic Kilt", "heroic"),
                CharacterPartVariant("slender_torso", "Slender Tunic", "slender"),
                CharacterPartVariant("chibi_torso", "Chibi Tunic", "chibi", "aistudio/08_torso_kilt_collar_60f_4x_2fb2a31b.png", "aistudio/08_torso_kilt_collar_indexed_lut_60f_4x_2f347cfb.png"),
                CharacterPartVariant("none", "None", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.PAULDRON_BRACERS,
            armorSlotBinding = "chest",
            variants = listOf(
                CharacterPartVariant("heroic_pauldron", "Heroic Pauldron", "heroic"),
                CharacterPartVariant("slender_pauldron", "Slender Guard", "slender"),
                CharacterPartVariant("chibi_pauldron", "Chibi Pauldron", "chibi", "aistudio/09_pauldron_bracers_60f_4x_677d04bb.png", "aistudio/09_pauldron_bracers_indexed_lut_60f_4x_5ef693c8.png"),
                CharacterPartVariant("none", "None", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.WEAPONS_OFFHAND_FX,
            variants = listOf(
                CharacterPartVariant("heroic_fx", "Heroic Sparks", "heroic"),
                CharacterPartVariant("slender_fx", "Slender Motes", "slender"),
                CharacterPartVariant("chibi_fx", "Chibi Sparks", "chibi", "aistudio/10_weapons_offhand_fx_60f_4x_044c1ead.png", "aistudio/10_weapons_offhand_fx_indexed_lut_60f_4x_37e11c1f.png"),
                CharacterPartVariant("none", "None", "none")
            )
        )
    )

    val FUR_PALETTES: List<NamedPalettePreset> = listOf(
        NamedPalettePreset("golden_sun", "Golden Sun", PaletteRamp4(0xFF241708, 0xFF854D0E, 0xFFCA8A04, 0xFFFACC15)),
        NamedPalettePreset("russet_fox", "Russet Ember", PaletteRamp4(0xFF27110B, 0xFF7C2D12, 0xFFC2410C, 0xFFFB923C)),
        NamedPalettePreset("obsidian_wolf", "Ash Slate", PaletteRamp4(0xFF111318, 0xFF334155, 0xFF64748B, 0xFFCBD5E1)),
        NamedPalettePreset("frost_mane", "Frost Pelt", PaletteRamp4(0xFF182433, 0xFF4B6B8A, 0xFF93B4D1, 0xFFE6F2FA)),
        NamedPalettePreset("moss_warden", "Verdant Scale", PaletteRamp4(0xFF102114, 0xFF1E5631, 0xFF3F8F4F, 0xFF86D48A)),
        NamedPalettePreset("chestnut_bear", "Chestnut Hide", PaletteRamp4(0xFF21130D, 0xFF5C3422, 0xFF8C5338, 0xFFC78A68)),
        NamedPalettePreset("dusk_panther", "Dusk Indigo", PaletteRamp4(0xFF161224, 0xFF3B2E66, 0xFF634EA3, 0xFFA594E0))
    )

    val CLOTH_PALETTES: List<NamedPalettePreset> = listOf(
        NamedPalettePreset("crimson_guard", "Crimson Wax", PaletteRamp4(0xFF210B0E, 0xFF571B23, 0xFF822733, 0xFFAD3B49)),
        NamedPalettePreset("forest_cloak", "Pine Weave", PaletteRamp4(0xFF0B1F14, 0xFF1B4D32, 0xFF2D734C, 0xFF4EA372)),
        NamedPalettePreset("cobalt_banner", "Cobalt Linen", PaletteRamp4(0xFF0D192E, 0xFF1D3E73, 0xFF2E5FA8, 0xFF5C92DB)),
        NamedPalettePreset("ochre_nomad", "Desert Ochre", PaletteRamp4(0xFF241809, 0xFF6E4A16, 0xFFA37024, 0xFFD6A14B)),
        NamedPalettePreset("amethyst_robe", "Royal Plum", PaletteRamp4(0xFF1C0D26, 0xFF4C2166, 0xFF743699, 0xFFA663CC)),
        NamedPalettePreset("charcoal_scout", "Shadow Cloth", PaletteRamp4(0xFF121010, 0xFF2E2927, 0xFF4D4542, 0xFF756A65)),
        NamedPalettePreset("parchment_tunic", "Ivory Wool", PaletteRamp4(0xFF2E2318, 0xFF78624B, 0xFFB09679, 0xFFE6D3B8))
    )

    val ARMOR_PALETTES: List<NamedPalettePreset> = listOf(
        NamedPalettePreset("forged_steel", "Forged Steel", PaletteRamp4(0xFF18181B, 0xFF52525B, 0xFF8E8E99, 0xFFD4D4D8)),
        NamedPalettePreset("burnished_bronze", "Copper Plate", PaletteRamp4(0xFF261409, 0xFF783B18, 0xFFB8622A, 0xFFE89D63)),
        NamedPalettePreset("gilded_plate", "Gilded Brass", PaletteRamp4(0xFF241B07, 0xFF7A5912, 0xFFBA8E23, 0xFFF2D06B)),
        NamedPalettePreset("mythril_weave", "Mythril Sheen", PaletteRamp4(0xFF0C2629, 0xFF1D6B70, 0xFF38B2AC, 0xFFA8F5EC)),
        NamedPalettePreset("obsidian_mail", "Obsidian Plate", PaletteRamp4(0xFF0F0B1A, 0xFF2E1F4D, 0xFF56398A, 0xFF9975D1)),
        NamedPalettePreset("cobalt_iron", "Cobalt Plate", PaletteRamp4(0xFF0C162B, 0xFF21407A, 0xFF3B6EC2, 0xFF93BFF7)),
        NamedPalettePreset("infernal_slag", "Infernal Forged", PaletteRamp4(0xFF210A08, 0xFF6E1E16, 0xFFB53826, 0xFFF58556))
    )

    val FX_PALETTES: List<NamedPalettePreset> = listOf(
        NamedPalettePreset("solar_gold", "Solar Spark", PaletteRamp4(0xFF92400E, 0xFFFBBF24, 0xFFFDE68A, 0xFFFFFBEB)),
        NamedPalettePreset("arcane_cyan", "Arcane Frost", PaletteRamp4(0xFF0E4E6E, 0xFF0EA5E9, 0xFF7DD3FC, 0xFFF0F9FF)),
        NamedPalettePreset("emerald_wisp", "Verdant Wisp", PaletteRamp4(0xFF14532D, 0xFF10B981, 0xFF6EE7B7, 0xFFECFDF5)),
        NamedPalettePreset("crimson_ember", "Ember Flare", PaletteRamp4(0xFF7F1D1D, 0xFFEF4444, 0xFFFCA5A5, 0xFFFEF2F2)),
        NamedPalettePreset("violet_rift", "Aether Violet", PaletteRamp4(0xFF4C1D95, 0xFF8B5CF6, 0xFFC4B5FD, 0xFFF5F3FF)),
        NamedPalettePreset("moonlight_silver", "Moonlit Mist", PaletteRamp4(0xFF334155, 0xFF94A3B8, 0xFFE2E8F0, 0xFFFFFFFF))
    )

    fun createStarterInventory(): List<InventorySlot?> {
        val list = MutableList<InventorySlot?>(24) { null }
        val timbers = listOf("oak", "birch", "ironwood")
        val chosen = timbers[Random.nextInt(timbers.size)]
        list[0] = InventorySlot("${chosen}_sword", 1, "standard")
        list[1] = InventorySlot("${chosen}_axe", 1, "standard")
        list[2] = InventorySlot("${chosen}_pickaxe", 1, "standard")
        list[3] = InventorySlot("${chosen}_shovel", 1, "standard")
        list[4] = InventorySlot("${chosen}_chisel", 1, "standard")
        list[5] = InventorySlot("${chosen}_bucket", 1, "standard")
        list[6] = InventorySlot("${chosen}_fishing_rod", 1, "standard")
        list[7] = InventorySlot("torch", 16, "standard")
        return list
    }

    fun randomizeCharacterCustomization(): CharacterCustomization {
        val parts = mutableMapOf<String, String>()
        for (slotSpec in CHARACTER_PART_SLOTS) {
            if (slotSpec.slot == CharacterPartSlotId.MARKINGS_SCARS) {
                parts[slotSpec.slot.key] = "none"
                continue
            }
            val nonEmpty = slotSpec.variants.filter { it.id != "none" }
            parts[slotSpec.slot.key] = if (slotSpec.slot.optional && Random.nextFloat() > 0.8f) {
                "none"
            } else {
                nonEmpty[Random.nextInt(nonEmpty.size)].id
            }
        }
        return CharacterCustomization(
            furPaletteId = FUR_PALETTES[Random.nextInt(FUR_PALETTES.size)].id,
            clothPaletteId = CLOTH_PALETTES[Random.nextInt(CLOTH_PALETTES.size)].id,
            armorPaletteId = ARMOR_PALETTES[Random.nextInt(ARMOR_PALETTES.size)].id,
            fxPaletteId = FX_PALETTES[Random.nextInt(FX_PALETTES.size)].id,
            parts = parts
        )
    }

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
