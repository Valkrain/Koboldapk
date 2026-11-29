package com.terraforge.excavation.data

import com.terraforge.excavation.model.*

object FurnitureRegistry {
    const val ANY_WOOD_INGREDIENT_ID = "any_wood_pixels"

    val WOOD_PIXEL_ITEM_IDS = listOf(
        "wood_pixels",
        "birch_wood_pixels",
        "ironwood_pixels"
    )

    val TREE_SEED_ITEM_IDS = listOf(
        "oak_seed",
        "birch_seed",
        "ironwood_seed",
        "tree_seed"
    )

    enum class WoodStyleKey(val key: String, val label: String, val species: Int) {
        OAK("oak", "Oak", 0),
        BIRCH("birch", "Birch", 1),
        IRONWOOD("ironwood", "Ironwood", 2)
    }

    enum class PropSpriteVariantKey {
        WORKBENCH,
        TABLE,
        CHAIR,
        BENCH,
        BED,
        BOOKSHELF,
        CHEST,
        CRATE,
        BARREL,
        DOOR_CLOSED,
        DOOR_OPEN,
        PLATFORM_CENTER,
        PLATFORM_LEFT,
        PLATFORM_RIGHT,
        PLATFORM_BEAM
    }

    fun woodSpeciesToKey(species: Int): WoodStyleKey {
        return when (species and 0x03) {
            1 -> WoodStyleKey.BIRCH
            2 -> WoodStyleKey.IRONWOOD
            else -> WoodStyleKey.OAK
        }
    }

    fun getWoodPixelItemIdForSpecies(species: Int): String {
        return when (species and 0x03) {
            1 -> "birch_wood_pixels"
            2 -> "ironwood_pixels"
            else -> "wood_pixels"
        }
    }

    fun getTreeSeedItemIdForSpecies(species: Int): String {
        return when (species and 0x03) {
            1 -> "birch_seed"
            2 -> "ironwood_seed"
            else -> "oak_seed"
        }
    }

    fun isTreeSeedItemId(itemId: String): Boolean = itemId in TREE_SEED_ITEM_IDS

    fun getWoodDisplayName(species: Int): String {
        return when (species and 0x03) {
            1 -> "Birch"
            2 -> "Ironwood"
            else -> "Oak"
        }
    }

    fun getWoodDropColors(species: Int): Triple<Long, Long, Long> {
        return when (species and 0x03) {
            1 -> Triple(0xFFDDD0B5L, 0xFFB8A482L, 0xFFF7EFE0L)
            2 -> Triple(0xFF6E8093L, 0xFF435161L, 0xFFA9BACBL)
            else -> Triple(0xFFB66F36L, 0xFF7D411AL, 0xFFE6AE68L)
        }
    }

    /**
     * Exact asset paths to all 45 bundled Oak, Birch, and Ironwood furniture, door & platform PNGs.
     */
    val FURNITURE_PROP_ASSETS: Map<WoodStyleKey, Map<PropSpriteVariantKey, String>> = mapOf(
        WoodStyleKey.OAK to mapOf(
            PropSpriteVariantKey.WORKBENCH to "aistudio/prop-oak-workbench_16x16_818b0fe7.png",
            PropSpriteVariantKey.TABLE to "aistudio/prop-oak-table_16x16_26f8319a.png",
            PropSpriteVariantKey.CHAIR to "aistudio/prop-oak-chair_16x16_c2c9152d.png",
            PropSpriteVariantKey.BENCH to "aistudio/prop-oak-bench_16x16_ee35ca06.png",
            PropSpriteVariantKey.BED to "aistudio/prop-oak-bed_16x16_6f24b283.png",
            PropSpriteVariantKey.BOOKSHELF to "aistudio/prop-oak-bookshelf_16x16_f0198aea.png",
            PropSpriteVariantKey.CHEST to "aistudio/prop-oak-chest_16x16_a0bb53b8.png",
            PropSpriteVariantKey.CRATE to "aistudio/prop-oak-crate_16x16_a5089e20.png",
            PropSpriteVariantKey.BARREL to "aistudio/prop-oak-barrel_16x16_08b2202e.png",
            PropSpriteVariantKey.DOOR_CLOSED to "aistudio/prop-oak-door-closed_8x16_06bb1138.png",
            PropSpriteVariantKey.DOOR_OPEN to "aistudio/prop-oak-door-open_16x16_ed314a95.png",
            PropSpriteVariantKey.PLATFORM_CENTER to "aistudio/prop-oak-platform-center_16x16_2cf16381.png",
            PropSpriteVariantKey.PLATFORM_LEFT to "aistudio/prop-oak-platform-left_16x16_c22fdaba.png",
            PropSpriteVariantKey.PLATFORM_RIGHT to "aistudio/prop-oak-platform-right_16x16_7488ee04.png",
            PropSpriteVariantKey.PLATFORM_BEAM to "aistudio/prop-oak-platform-beam_16x16_21e7c41c.png"
        ),
        WoodStyleKey.BIRCH to mapOf(
            PropSpriteVariantKey.WORKBENCH to "aistudio/prop-birch-workbench_16x16_42a27dc7.png",
            PropSpriteVariantKey.TABLE to "aistudio/prop-birch-table_16x16_bb7dcde5.png",
            PropSpriteVariantKey.CHAIR to "aistudio/prop-birch-chair_16x16_8d6d9092.png",
            PropSpriteVariantKey.BENCH to "aistudio/prop-birch-bench_16x16_8b9109c9.png",
            PropSpriteVariantKey.BED to "aistudio/prop-birch-bed_16x16_40c8f096.png",
            PropSpriteVariantKey.BOOKSHELF to "aistudio/prop-birch-bookshelf_16x16_9a70ba15.png",
            PropSpriteVariantKey.CHEST to "aistudio/prop-birch-chest_16x16_ce99fb94.png",
            PropSpriteVariantKey.CRATE to "aistudio/prop-birch-crate_16x16_bb02192c.png",
            PropSpriteVariantKey.BARREL to "aistudio/prop-birch-barrel_16x16_d87c78c2.png",
            PropSpriteVariantKey.DOOR_CLOSED to "aistudio/prop-birch-door-closed_8x16_83d157a8.png",
            PropSpriteVariantKey.DOOR_OPEN to "aistudio/prop-birch-door-open_16x16_a6928e0e.png",
            PropSpriteVariantKey.PLATFORM_CENTER to "aistudio/prop-birch-platform-center_16x16_f76b3e02.png",
            PropSpriteVariantKey.PLATFORM_LEFT to "aistudio/prop-birch-platform-left_16x16_2839646a.png",
            PropSpriteVariantKey.PLATFORM_RIGHT to "aistudio/prop-birch-platform-right_16x16_f117d224.png",
            PropSpriteVariantKey.PLATFORM_BEAM to "aistudio/prop-birch-platform-beam_16x16_86823746.png"
        ),
        WoodStyleKey.IRONWOOD to mapOf(
            PropSpriteVariantKey.WORKBENCH to "aistudio/prop-ironwood-workbench_16x16_e21ad49d.png",
            PropSpriteVariantKey.TABLE to "aistudio/prop-ironwood-table_16x16_010c6712.png",
            PropSpriteVariantKey.CHAIR to "aistudio/prop-ironwood-chair_16x16_d6b29140.png",
            PropSpriteVariantKey.BENCH to "aistudio/prop-ironwood-bench_16x16_ea769c8a.png",
            PropSpriteVariantKey.BED to "aistudio/prop-ironwood-bed_16x16_883e8dfe.png",
            PropSpriteVariantKey.BOOKSHELF to "aistudio/prop-ironwood-bookshelf_16x16_3c615036.png",
            PropSpriteVariantKey.CHEST to "aistudio/prop-ironwood-chest_16x16_65770316.png",
            PropSpriteVariantKey.CRATE to "aistudio/prop-ironwood-crate_16x16_b8c5dfa0.png",
            PropSpriteVariantKey.BARREL to "aistudio/prop-ironwood-barrel_16x16_01e0e501.png",
            PropSpriteVariantKey.DOOR_CLOSED to "aistudio/prop-ironwood-door-closed_8x16_266a0287.png",
            PropSpriteVariantKey.DOOR_OPEN to "aistudio/prop-ironwood-door-open_16x16_76ab6f36.png",
            PropSpriteVariantKey.PLATFORM_CENTER to "aistudio/prop-ironwood-platform-center_16x16_33d1348f.png",
            PropSpriteVariantKey.PLATFORM_LEFT to "aistudio/prop-ironwood-platform-left_16x16_1bf3aab2.png",
            PropSpriteVariantKey.PLATFORM_RIGHT to "aistudio/prop-ironwood-platform-right_16x16_99c0302b.png",
            PropSpriteVariantKey.PLATFORM_BEAM to "aistudio/prop-ironwood-platform-beam_16x16_f623548e.png"
        )
    )

    fun getPropAssetPath(species: Int, variant: PropSpriteVariantKey): String {
        val style = woodSpeciesToKey(species)
        return FURNITURE_PROP_ASSETS[style]?.get(variant)
            ?: FURNITURE_PROP_ASSETS[WoodStyleKey.OAK]!![PropSpriteVariantKey.WORKBENCH]!!
    }

    fun getFurnitureItemSpritePath(wood: WoodStyleKey, kind: FurniturePropKind): String {
        val variant = when (kind) {
            FurniturePropKind.WORKBENCH -> PropSpriteVariantKey.WORKBENCH
            FurniturePropKind.TABLE -> PropSpriteVariantKey.TABLE
            FurniturePropKind.CHAIR -> PropSpriteVariantKey.CHAIR
            FurniturePropKind.BENCH -> PropSpriteVariantKey.BENCH
            FurniturePropKind.BED -> PropSpriteVariantKey.BED
            FurniturePropKind.BOOKSHELF -> PropSpriteVariantKey.BOOKSHELF
            FurniturePropKind.CHEST -> PropSpriteVariantKey.CHEST
            FurniturePropKind.CRATE -> PropSpriteVariantKey.CRATE
            FurniturePropKind.BARREL -> PropSpriteVariantKey.BARREL
            FurniturePropKind.DOOR -> PropSpriteVariantKey.DOOR_OPEN
            FurniturePropKind.PLATFORM -> PropSpriteVariantKey.PLATFORM_CENTER
        }
        return FURNITURE_PROP_ASSETS[wood]!![variant]!!
    }

    fun isFurnitureBlockId(blockId: BlockId): Boolean {
        return when (blockId) {
            BlockId.WOOD_PLATFORM,
            BlockId.WORKBENCH,
            BlockId.FURNACE,
            BlockId.ANVIL,
            BlockId.RUNIC_FORGE,
            BlockId.BOSS_ALTAR,
            BlockId.DOOR,
            BlockId.TABLE,
            BlockId.CHAIR,
            BlockId.BENCH,
            BlockId.BED,
            BlockId.BOOKSHELF,
            BlockId.CHEST,
            BlockId.CRATE,
            BlockId.BARREL -> true
            else -> false
        }
    }

    /**
     * Proportional multi-tile footprint (width, height in 16x16 tiles) sized to fit the 1.5x3-tile player.
     */
    fun getFurnitureFootprint(blockId: BlockId): Pair<Int, Int> {
        return when (blockId) {
            BlockId.BED -> 3 to 2
            BlockId.BOOKSHELF -> 2 to 3
            BlockId.DOOR -> 1 to 3
            BlockId.CHAIR -> 1 to 2
            BlockId.TABLE,
            BlockId.CHEST,
            BlockId.CRATE,
            BlockId.BARREL,
            BlockId.BENCH,
            BlockId.WORKBENCH,
            BlockId.FURNACE,
            BlockId.ANVIL,
            BlockId.RUNIC_FORGE,
            BlockId.BOSS_ALTAR -> 2 to 2
            else -> 1 to 1
        }
    }

    fun getFurnitureDropItemId(blockId: BlockId, species: Int): String? {
        val s = species and 0x03
        val prefix = when (s) {
            1 -> "birch"
            2 -> "ironwood"
            else -> "oak"
        }
        return when (blockId) {
            BlockId.WORKBENCH -> if (s == 0) "workbench" else "${prefix}_workbench"
            BlockId.FURNACE -> "furnace"
            BlockId.ANVIL -> "anvil"
            BlockId.WOOD_PLATFORM -> if (s == 0) "wood_platform" else "${prefix}_platform"
            BlockId.DOOR -> "${prefix}_door"
            BlockId.TABLE -> "${prefix}_table"
            BlockId.CHAIR -> "${prefix}_chair"
            BlockId.BENCH -> "${prefix}_bench"
            BlockId.BED -> "${prefix}_bed"
            BlockId.BOOKSHELF -> "${prefix}_bookshelf"
            BlockId.CHEST -> "${prefix}_chest"
            BlockId.CRATE -> "${prefix}_crate"
            BlockId.BARREL -> "${prefix}_barrel"
            else -> null
        }
    }

    fun getContainerDisplayTitle(blockId: BlockId, species: Int): String {
        val wood = getWoodDisplayName(species)
        return when (blockId) {
            BlockId.CHEST -> "$wood Chest"
            BlockId.CRATE -> "$wood Crate"
            BlockId.BARREL -> "$wood Barrel"
            else -> "$wood Storage"
        }
    }

    val FURNITURE_BLOCK_REGISTRY: Map<BlockId, BlockMetadata> = mapOf(
        BlockId.DOOR to BlockMetadata(
            id = BlockId.DOOR,
            name = "Timber Door",
            pixelHp = 1.0f,
            hardness = 5,
            materialResistance = 0.15f,
            solid = true,
            collisionMode = BlockCollisionMode.SOLID,
            isFurniture = true,
            isDoor = true,
            multiTileWidth = 1,
            multiTileHeight = 3,
            primaryColorHex = 0xFFA35E2B,
            secondaryColorHex = 0xFF7D411A,
            accentColorHex = 0xFFE6AE68,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.TABLE to BlockMetadata(
            id = BlockId.TABLE,
            name = "Crafted Table",
            pixelHp = 0.9f,
            hardness = 5,
            materialResistance = 0.15f,
            solid = false,
            platform = true,
            collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH,
            isFurniture = true,
            multiTileWidth = 2,
            multiTileHeight = 2,
            primaryColorHex = 0xFFB66F36,
            secondaryColorHex = 0xFF7D411A,
            accentColorHex = 0xFFE6AE68,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.CHAIR to BlockMetadata(
            id = BlockId.CHAIR,
            name = "Crafted Chair",
            pixelHp = 0.8f,
            hardness = 5,
            materialResistance = 0.1f,
            solid = false,
            platform = true,
            collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH,
            isFurniture = true,
            multiTileWidth = 1,
            multiTileHeight = 2,
            primaryColorHex = 0xFFB66F36,
            secondaryColorHex = 0xFF7D411A,
            accentColorHex = 0xFFE6AE68,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.BENCH to BlockMetadata(
            id = BlockId.BENCH,
            name = "Crafted Bench",
            pixelHp = 0.85f,
            hardness = 5,
            materialResistance = 0.12f,
            solid = false,
            platform = true,
            collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH,
            isFurniture = true,
            multiTileWidth = 2,
            multiTileHeight = 2,
            primaryColorHex = 0xFFB66F36,
            secondaryColorHex = 0xFF7D411A,
            accentColorHex = 0xFFE6AE68,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.BED to BlockMetadata(
            id = BlockId.BED,
            name = "Crafted Bed",
            pixelHp = 0.9f,
            hardness = 5,
            materialResistance = 0.12f,
            solid = false,
            platform = true,
            collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH,
            isFurniture = true,
            isBed = true,
            multiTileWidth = 3,
            multiTileHeight = 2,
            primaryColorHex = 0xFFB66F36,
            secondaryColorHex = 0xFF2E7D32,
            accentColorHex = 0xFFF7EFE0,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.BOOKSHELF to BlockMetadata(
            id = BlockId.BOOKSHELF,
            name = "Crafted Bookshelf",
            pixelHp = 1.0f,
            hardness = 5,
            materialResistance = 0.18f,
            solid = false,
            platform = true,
            collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH,
            isFurniture = true,
            multiTileWidth = 2,
            multiTileHeight = 3,
            primaryColorHex = 0xFF92400E,
            secondaryColorHex = 0xFF1E40AF,
            accentColorHex = 0xFFE6AE68,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.CHEST to BlockMetadata(
            id = BlockId.CHEST,
            name = "Storage Chest",
            pixelHp = 1.1f,
            hardness = 5,
            materialResistance = 0.2f,
            solid = false,
            platform = true,
            collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH,
            isFurniture = true,
            isContainer = true,
            multiTileWidth = 2,
            multiTileHeight = 2,
            primaryColorHex = 0xFFB66F36,
            secondaryColorHex = 0xFF5E758C,
            accentColorHex = 0xFFE6AE68,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.CRATE to BlockMetadata(
            id = BlockId.CRATE,
            name = "Storage Crate",
            pixelHp = 0.95f,
            hardness = 5,
            materialResistance = 0.15f,
            solid = false,
            platform = true,
            collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH,
            isFurniture = true,
            isContainer = true,
            multiTileWidth = 2,
            multiTileHeight = 2,
            primaryColorHex = 0xFFB66F36,
            secondaryColorHex = 0xFF5E758C,
            accentColorHex = 0xFFE6AE68,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        ),
        BlockId.BARREL to BlockMetadata(
            id = BlockId.BARREL,
            name = "Storage Barrel",
            pixelHp = 0.95f,
            hardness = 5,
            materialResistance = 0.15f,
            solid = false,
            platform = true,
            collisionMode = BlockCollisionMode.PLATFORM_WALKTHROUGH,
            isFurniture = true,
            isContainer = true,
            multiTileWidth = 2,
            multiTileHeight = 2,
            primaryColorHex = 0xFFA35E2B,
            secondaryColorHex = 0xFF5E758C,
            accentColorHex = 0xFFE6AE68,
            dropPixelItemId = "wood_pixels",
            preferredTool = ItemCategory.AXE
        )
    )

    private data class WoodStyleSpec(
        val key: WoodStyleKey,
        val woodPixelId: String,
        val iconColorHex: Long,
        val iconAccentHex: Long
    )

    private val WOOD_STYLES = listOf(
        WoodStyleSpec(WoodStyleKey.OAK, "wood_pixels", 0xFFB66F36, 0xFFE6AE68),
        WoodStyleSpec(WoodStyleKey.BIRCH, "birch_wood_pixels", 0xFFDDD0B5, 0xFFF7EFE0),
        WoodStyleSpec(WoodStyleKey.IRONWOOD, "ironwood_pixels", 0xFF6E8093, 0xFFA9BACB)
    )

    private data class PropBlueprint(
        val kind: FurniturePropKind,
        val blockId: BlockId,
        val suffix: String,
        val oakLegacyId: String? = null,
        val titleSuffix: String,
        val category: ItemCategory,
        val recipeCategory: String,
        val woodCost: Int,
        val extraIngredient: IngredientSpec? = null,
        val resultCount: Int,
        val requiresWorkbench: Boolean,
        val maxStack: Int,
        val description: (String) -> String
    )

    private val PROP_BLUEPRINTS = listOf(
        PropBlueprint(
            FurniturePropKind.WORKBENCH, BlockId.WORKBENCH, "workbench", "workbench",
            "Workbench", ItemCategory.STATION, "stations", 128, null, 1, false, 99
        ) { w -> "Full-sized 2×2 $w artisan workbench. Stand near any Workbench to unlock furniture, masonry, and tool blueprints." },
        PropBlueprint(
            FurniturePropKind.PLATFORM, BlockId.WOOD_PLATFORM, "platform", "wood_platform",
            "Platform", ItemCategory.FURNITURE, "building", 32, null, 8, false, 999
        ) { w -> "Auto-connecting $w one-way scaffolding with flush angled end braces and auto-generated support beams." },
        PropBlueprint(
            FurniturePropKind.DOOR, BlockId.DOOR, "door", null,
            "Door", ItemCategory.FURNITURE, "furniture", 96, null, 1, true, 99
        ) { w -> "Full-height 1×3 $w doorway. Tap to swing open or latch closed." },
        PropBlueprint(
            FurniturePropKind.BED, BlockId.BED, "bed", null,
            "Bed", ItemCategory.FURNITURE, "furniture", 128, IngredientSpec("foliage_pixels", 32), 1, true, 99
        ) { w -> "Full-scale 3×2 $w bed sized for your character. Tap to set your home spawn point and rest until dawn." },
        PropBlueprint(
            FurniturePropKind.CHEST, BlockId.CHEST, "chest", null,
            "Chest", ItemCategory.FURNITURE, "furniture", 128, null, 1, true, 99
        ) { w -> "Large 2×2 banded $w storage chest holding 12 persistent inventory slots. Tap to open." },
        PropBlueprint(
            FurniturePropKind.BARREL, BlockId.BARREL, "barrel", null,
            "Barrel", ItemCategory.FURNITURE, "furniture", 96, null, 1, true, 99
        ) { w -> "Large 2×2 hooped $w storage barrel holding 12 persistent inventory slots. Tap to open." },
        PropBlueprint(
            FurniturePropKind.CRATE, BlockId.CRATE, "crate", null,
            "Crate", ItemCategory.FURNITURE, "furniture", 96, null, 1, true, 99
        ) { w -> "Large 2×2 reinforced $w cargo crate holding 12 persistent inventory slots. Tap to open." },
        PropBlueprint(
            FurniturePropKind.TABLE, BlockId.TABLE, "table", null,
            "Table", ItemCategory.FURNITURE, "furniture", 96, null, 1, true, 99
        ) { w -> "Full-scale 2×2 $w dining & drafting table with a flat standable tabletop." },
        PropBlueprint(
            FurniturePropKind.CHAIR, BlockId.CHAIR, "chair", null,
            "Chair", ItemCategory.FURNITURE, "furniture", 64, null, 1, true, 99
        ) { w -> "High-backed 1×2 $w wooden chair scaled to fit tables and character seating." },
        PropBlueprint(
            FurniturePropKind.BENCH, BlockId.BENCH, "bench", null,
            "Bench", ItemCategory.FURNITURE, "furniture", 80, null, 1, true, 99
        ) { w -> "Wide 2×2 $w timber bench crafted to match tables and cabin halls." },
        PropBlueprint(
            FurniturePropKind.BOOKSHELF, BlockId.BOOKSHELF, "bookshelf", null,
            "Bookshelf", ItemCategory.FURNITURE, "furniture", 128, null, 1, true, 99
        ) { w -> "Tall 2×3 $w library bookcase stocked with leatherbound tomes." }
    )

    val FURNITURE_ITEM_REGISTRY: Map<String, ItemDefinition>
    val FURNITURE_CRAFTING_RECIPES: List<CraftingRecipe>

    init {
        val items = linkedMapOf<String, ItemDefinition>()
        val recipes = mutableListOf<CraftingRecipe>()
        for (wood in WOOD_STYLES) {
            for (bp in PROP_BLUEPRINTS) {
                val itemId = if (wood.key == WoodStyleKey.OAK && bp.oakLegacyId != null) {
                    bp.oakLegacyId
                } else {
                    "${wood.key.key}_${bp.suffix}"
                }
                items[itemId] = ItemDefinition(
                    id = itemId,
                    name = "${wood.key.label} ${bp.titleSuffix}",
                    category = bp.category,
                    description = bp.description(wood.key.label),
                    maxStack = bp.maxStack,
                    placesBlockId = bp.blockId,
                    pixelsPerPlacement = 1,
                    reachTiles = if (bp.kind == FurniturePropKind.PLATFORM) 7f else 6.5f,
                    useTimeMs = if (bp.kind == FurniturePropKind.PLATFORM) 85L else 130L,
                    iconColorHex = wood.iconColorHex,
                    iconAccentHex = wood.iconAccentHex,
                    spriteAssetPath = getFurnitureItemSpritePath(wood.key, bp.kind),
                    woodSpecies = wood.key.species,
                    furnitureKind = bp.kind,
                    tier = 0
                )
                val ingredients = buildList {
                    add(IngredientSpec(wood.woodPixelId, bp.woodCost))
                    if (bp.extraIngredient != null) add(bp.extraIngredient)
                }
                recipes.add(
                    CraftingRecipe(
                        id = "craft_$itemId",
                        resultItemId = itemId,
                        resultCount = bp.resultCount,
                        ingredients = ingredients,
                        requiredStation = if (bp.requiresWorkbench) BlockId.WORKBENCH else null,
                        category = bp.recipeCategory,
                        woodVariant = wood.key.key
                    )
                )
            }
        }
        FURNITURE_ITEM_REGISTRY = items
        FURNITURE_CRAFTING_RECIPES = recipes
    }
}
