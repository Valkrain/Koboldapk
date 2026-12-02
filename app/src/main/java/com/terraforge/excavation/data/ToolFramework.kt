package com.terraforge.excavation.data

import com.terraforge.excavation.model.*

object ToolFramework {
    private data class BucketBlueprint(
        val id: String,
        val name: String,
        val description: String,
        val tier: Int,
        val woodSpecies: Int? = null,
        val woodVariant: String? = null,
        val spriteAssetPath: String? = null,
        val requiredStation: BlockId,
        val ingredients: List<IngredientSpec>,
        val config: BucketToolConfig
    )

    private val BUCKET_BLUEPRINTS = listOf(
        BucketBlueprint(
            id = "oak_bucket",
            name = "Oak Wooden Bucket",
            description = "Stave-built Oak bucket banded in iron. Scoops and pours up to 64 px (1 full tile) of Water.",
            tier = 0,
            woodSpecies = 0,
            woodVariant = "oak",
            spriteAssetPath = "aistudio/tool-oak-bucket_1024x1024_nearest_2374ba55.png",
            requiredStation = BlockId.WORKBENCH,
            ingredients = listOf(IngredientSpec("wood_pixels", 64)),
            config = BucketToolConfig(
                maxFluidPixels = PIXELS_PER_FULL_BLOCK,
                allowedFluids = setOf(FluidType.WATER),
                heatProof = false,
                acidProof = false,
                isMetal = false,
                staveDarkHex = 0xFF7A4620,
                staveMidHex = 0xFFB66F36,
                staveLightHex = 0xFFE6AE68,
                hoopColorHex = 0xFF3B342E,
                rimHighlightHex = 0xFFF3CFA0
            )
        ),
        BucketBlueprint(
            id = "birch_bucket",
            name = "Birch Wooden Bucket",
            description = "Pale stave-built Birch bucket banded in iron. Scoops and pours up to 64 px (1 full tile) of Water.",
            tier = 0,
            woodSpecies = 1,
            woodVariant = "birch",
            spriteAssetPath = "aistudio/tool-birch-bucket_1024x1024_nearest_74a63bdf.png",
            requiredStation = BlockId.WORKBENCH,
            ingredients = listOf(IngredientSpec("birch_wood_pixels", 64)),
            config = BucketToolConfig(
                maxFluidPixels = PIXELS_PER_FULL_BLOCK,
                allowedFluids = setOf(FluidType.WATER),
                heatProof = false,
                acidProof = false,
                isMetal = false,
                staveDarkHex = 0xFFA68D6A,
                staveMidHex = 0xFFDDD0B5,
                staveLightHex = 0xFFF7EFE0,
                hoopColorHex = 0xFF3B342E,
                rimHighlightHex = 0xFFFFFDF8
            )
        ),
        BucketBlueprint(
            id = "ironwood_bucket",
            name = "Ironwood Wooden Bucket",
            description = "Dense slate-grained Ironwood bucket with riveted hoops. Scoops and pours up to 64 px (1 full tile) of Water.",
            tier = 0,
            woodSpecies = 2,
            woodVariant = "ironwood",
            spriteAssetPath = "aistudio/tool-ironwood-bucket_1024x1024_nearest_2414f828.png",
            requiredStation = BlockId.WORKBENCH,
            ingredients = listOf(IngredientSpec("ironwood_pixels", 64)),
            config = BucketToolConfig(
                maxFluidPixels = PIXELS_PER_FULL_BLOCK,
                allowedFluids = setOf(FluidType.WATER),
                heatProof = false,
                acidProof = false,
                isMetal = false,
                staveDarkHex = 0xFF42505F,
                staveMidHex = 0xFF6E8093,
                staveLightHex = 0xFFA9BACB,
                hoopColorHex = 0xFF252F3A,
                rimHighlightHex = 0xFFCBD5E1
            )
        ),
        BucketBlueprint(
            id = "copper_bucket",
            name = "Copper Metal Bucket",
            description = "Forged heat-resistant Copper bucket. Safely scoops and pours Water, Acid, and Underworld Magma (64 px).",
            tier = 0,
            requiredStation = BlockId.ANVIL,
            ingredients = listOf(IngredientSpec("copper_pixels", 128)),
            config = BucketToolConfig(
                maxFluidPixels = PIXELS_PER_FULL_BLOCK,
                allowedFluids = setOf(FluidType.WATER, FluidType.ACID, FluidType.MAGMA),
                heatProof = true,
                acidProof = true,
                isMetal = true,
                staveDarkHex = 0xFF9A3412,
                staveMidHex = 0xFFEA580C,
                staveLightHex = 0xFFFB923C,
                hoopColorHex = 0xFF7C2D12,
                rimHighlightHex = 0xFFFED7AA
            )
        ),
        BucketBlueprint(
            id = "iron_bucket",
            name = "Tempered Iron Bucket",
            description = "Heavy-gauge Tempered Iron bucket. Safely scoops and pours Water, Acid, and Magma (64 px).",
            tier = 1,
            requiredStation = BlockId.ANVIL,
            ingredients = listOf(IngredientSpec("iron_pixels", 128)),
            config = BucketToolConfig(
                maxFluidPixels = PIXELS_PER_FULL_BLOCK,
                allowedFluids = setOf(FluidType.WATER, FluidType.ACID, FluidType.MAGMA),
                heatProof = true,
                acidProof = true,
                isMetal = true,
                staveDarkHex = 0xFF475569,
                staveMidHex = 0xFF94A3B8,
                staveLightHex = 0xFFCBD5E1,
                hoopColorHex = 0xFF334155,
                rimHighlightHex = 0xFFF8FAFC
            )
        )
    )

    val UTILITY_TOOL_ITEM_REGISTRY: Map<String, ItemDefinition>
    val UTILITY_TOOL_CRAFTING_RECIPES: List<CraftingRecipe>

    private data class TimberVariantConfig(
        val id: String,
        val label: String,
        val woodSpecies: Int,
        val woodPixelItemId: String,
        val iconColorHex: Long,
        val iconAccentHex: Long,
        val swordSprite: String,
        val axeSprite: String,
        val pickaxeSprite: String,
        val shovelSprite: String,
        val chiselSprite: String,
        val fishingRodSprite: String
    )

    private val TIMBER_VARIANTS = listOf(
        TimberVariantConfig(
            id = "oak",
            label = "Oak",
            woodSpecies = 0,
            woodPixelItemId = "wood_pixels",
            iconColorHex = 0xFFB67D4E,
            iconAccentHex = 0xFFDCA868,
            swordSprite = "aistudio/tool-oak-sword_1024x1024_nearest.png",
            axeSprite = "aistudio/tool-oak-axe_1024x1024_nearest_4135b4ab.png",
            pickaxeSprite = "aistudio/tool-oak-pickaxe_1024x1024_nearest_0c249670.png",
            shovelSprite = "aistudio/tool-oak-shovel_1024x1024_nearest_23abf849.png",
            chiselSprite = "aistudio/tool-oak-chisel_1024x1024_nearest_16673f34.png",
            fishingRodSprite = "aistudio/tool-oak-fishing-rod_1024x1024_nearest_7a8ff611.png"
        ),
        TimberVariantConfig(
            id = "birch",
            label = "Birch",
            woodSpecies = 1,
            woodPixelItemId = "birch_wood_pixels",
            iconColorHex = 0xFFC8B8A2,
            iconAccentHex = 0xFFDFD2BE,
            swordSprite = "aistudio/tool-birch-sword_1024x1024_nearest.png",
            axeSprite = "aistudio/tool-birch-axe_1024x1024_nearest_ad785204.png",
            pickaxeSprite = "aistudio/tool-birch-pickaxe_1024x1024_nearest_8f2df70e.png",
            shovelSprite = "aistudio/tool-birch-shovel_1024x1024_nearest_22049531.png",
            chiselSprite = "aistudio/tool-birch-chisel_1024x1024_nearest_5b5ce76b.png",
            fishingRodSprite = "aistudio/tool-birch-fishing-rod_1024x1024_nearest_af56934b.png"
        ),
        TimberVariantConfig(
            id = "ironwood",
            label = "Ironwood",
            woodSpecies = 2,
            woodPixelItemId = "ironwood_pixels",
            iconColorHex = 0xFF79899C,
            iconAccentHex = 0xFF9EB0C4,
            swordSprite = "aistudio/tool-ironwood-sword_1024x1024_nearest.png",
            axeSprite = "aistudio/tool-ironwood-axe_1024x1024_nearest_8fae7eb5.png",
            pickaxeSprite = "aistudio/tool-ironwood-pickaxe_1024x1024_nearest_20a83207.png",
            shovelSprite = "aistudio/tool-ironwood-shovel_1024x1024_nearest_8513652c.png",
            chiselSprite = "aistudio/tool-ironwood-chisel_1024x1024_nearest_680eafe0.png",
            fishingRodSprite = "aistudio/tool-ironwood-fishing-rod_1024x1024_nearest_d2ed77aa.png"
        )
    )

    val TIMBER_GEAR_ITEM_REGISTRY: Map<String, ItemDefinition>
    val TIMBER_GEAR_CRAFTING_RECIPES: List<CraftingRecipe>

    init {
        val utilItems = linkedMapOf<String, ItemDefinition>()
        val utilRecipes = mutableListOf<CraftingRecipe>()
        for (bp in BUCKET_BLUEPRINTS) {
            utilItems[bp.id] = ItemDefinition(
                id = bp.id,
                name = bp.name,
                category = ItemCategory.UTILITY_TOOL,
                description = bp.description,
                maxStack = 1,
                reachTiles = 5.5f,
                useTimeMs = 180L,
                iconColorHex = bp.config.staveMidHex,
                iconAccentHex = bp.config.rimHighlightHex,
                spriteAssetPath = bp.spriteAssetPath,
                woodSpecies = bp.woodSpecies,
                utilityKind = UtilityToolKind.BUCKET,
                bucketConfig = bp.config,
                tier = bp.tier
            )
            utilRecipes.add(
                CraftingRecipe(
                    id = "craft_${bp.id}",
                    resultItemId = bp.id,
                    resultCount = 1,
                    ingredients = bp.ingredients,
                    requiredStation = bp.requiredStation,
                    category = "tools",
                    woodVariant = bp.woodVariant
                )
            )
        }
        UTILITY_TOOL_ITEM_REGISTRY = utilItems
        UTILITY_TOOL_CRAFTING_RECIPES = utilRecipes

        val gearItems = linkedMapOf<String, ItemDefinition>()
        val gearRecipes = mutableListOf<CraftingRecipe>()
        for (tv in TIMBER_VARIANTS) {
            val swordId = "${tv.id}_sword"
            val axeId = "${tv.id}_axe"
            val pickaxeId = "${tv.id}_pickaxe"
            val shovelId = "${tv.id}_shovel"
            val chiselId = "${tv.id}_chisel"
            val rodId = "${tv.id}_fishing_rod"
            val helmId = "${tv.id}_helm"
            val chestId = "${tv.id}_chestplate"
            val legsId = "${tv.id}_greaves"

            val (helmTitle, chestTitle, legsTitle) = when (tv.woodSpecies) {
                1 -> Triple("Birch Winged Visor", "Birch Lamellar Cuirass", "Birch Fluted Greaves")
                2 -> Triple("Ironwood Ridge Casque", "Ironwood Plated Hauberk", "Ironwood Spur Greaves")
                else -> Triple("Oak Heartwood Greathelm", "Oak Heartwood Cuirass", "Oak Bark Greaves")
            }
            val (armorPrimaryHex, armorAccentHex) = when (tv.woodSpecies) {
                1 -> 0xFFDDD0B5L to 0xFFF7EFE0L
                2 -> 0xFF6E8093L to 0xFFA9BACBL
                else -> 0xFFB66F36L to 0xFFE6AE68L
            }

            gearItems[helmId] = ItemDefinition(
                id = helmId,
                name = helmTitle,
                category = ItemCategory.ARMOR,
                description = "+3 Defense, +8% Pixel Carving Power, +5% Swing Arc. Crafted from 128 ${tv.label} Timber Pixels at a Workbench.",
                maxStack = 1,
                armorSlot = "head",
                defenseBonus = 3,
                miningBonus = 0.08f,
                arcBonus = 0.05f,
                iconColorHex = armorPrimaryHex,
                iconAccentHex = armorAccentHex,
                woodSpecies = tv.woodSpecies,
                tier = 0
            )
            gearItems[chestId] = ItemDefinition(
                id = chestId,
                name = chestTitle,
                category = ItemCategory.ARMOR,
                description = "+5 Defense, +8% Swing Damage, +6% Swing Reach. Crafted from 192 ${tv.label} Timber Pixels at a Workbench.",
                maxStack = 1,
                armorSlot = "chest",
                defenseBonus = 5,
                damageBonus = 0.08f,
                reachBonus = 0.06f,
                iconColorHex = armorPrimaryHex,
                iconAccentHex = armorAccentHex,
                woodSpecies = tv.woodSpecies,
                tier = 0
            )
            gearItems[legsId] = ItemDefinition(
                id = legsId,
                name = legsTitle,
                category = ItemCategory.ARMOR,
                description = "+3 Defense, +8% Movement Speed. Crafted from 160 ${tv.label} Timber Pixels at a Workbench.",
                maxStack = 1,
                armorSlot = "legs",
                defenseBonus = 3,
                speedBonus = 0.08f,
                iconColorHex = armorPrimaryHex,
                iconAccentHex = armorAccentHex,
                woodSpecies = tv.woodSpecies,
                tier = 0
            )

            gearItems[swordId] = ItemDefinition(
                id = swordId,
                name = "${tv.label} Wooden Sword",
                category = ItemCategory.SWORD,
                description = "Broad-bladed ${tv.label} timber sword for melee combat and clearing leaves, bushes, and brush.",
                maxStack = 1,
                toolPower = 12,
                pixelCarveBudget = 22,
                weaponDamage = 15,
                swingArcDegrees = 45f,
                reachTiles = 2.25f,
                useTimeMs = 220L,
                element = ElementType.PHYSICAL,
                iconColorHex = tv.iconColorHex,
                iconAccentHex = tv.iconAccentHex,
                spriteAssetPath = tv.swordSprite,
                woodSpecies = tv.woodSpecies,
                tier = 0
            )
            gearItems[axeId] = ItemDefinition(
                id = axeId,
                name = "${tv.label} Wood Axe",
                category = ItemCategory.AXE,
                description = "${tv.label}-hafted felling axe specialized for chopping trees, cacti, and woody flora, plus breaking placed furniture.",
                maxStack = 1,
                toolPower = 15,
                pixelCarveBudget = 26,
                weaponDamage = 19,
                swingArcDegrees = 35f,
                reachTiles = 2.20f,
                useTimeMs = 240L,
                element = ElementType.PHYSICAL,
                iconColorHex = tv.iconColorHex,
                iconAccentHex = tv.iconAccentHex,
                spriteAssetPath = tv.axeSprite,
                woodSpecies = tv.woodSpecies,
                tier = 0
            )
            gearItems[pickaxeId] = ItemDefinition(
                id = pickaxeId,
                name = "${tv.label} Pickaxe",
                category = ItemCategory.PICKAXE,
                description = "Carved ${tv.label} pickaxe for mining Stone, Ores, and Dirt strictly above your standing floor level.",
                maxStack = 1,
                toolPower = 22,
                pixelCarveBudget = 32,
                weaponDamage = 22,
                swingArcDegrees = 35f,
                reachTiles = 2.35f,
                useTimeMs = 215L,
                element = ElementType.PHYSICAL,
                iconColorHex = tv.iconColorHex,
                iconAccentHex = tv.iconAccentHex,
                spriteAssetPath = tv.pickaxeSprite,
                woodSpecies = tv.woodSpecies,
                tier = 0
            )
            gearItems[shovelId] = ItemDefinition(
                id = shovelId,
                name = "${tv.label} Shovel",
                category = ItemCategory.UTILITY_TOOL,
                description = "${tv.label} spade specialized for digging Dirt, Stone, and Sand from below your standing level only.",
                maxStack = 1,
                toolPower = 22,
                pixelCarveBudget = 34,
                weaponDamage = 20,
                swingArcDegrees = 42f,
                reachTiles = 2.85f,
                useTimeMs = 185L,
                element = ElementType.PHYSICAL,
                iconColorHex = tv.iconColorHex,
                iconAccentHex = tv.iconAccentHex,
                spriteAssetPath = tv.shovelSprite,
                woodSpecies = tv.woodSpecies,
                utilityKind = UtilityToolKind.SHOVEL,
                granularBonusMult = 2.25f,
                tier = 0
            )
            gearItems[chiselId] = ItemDefinition(
                id = chiselId,
                name = "${tv.label} Chisel",
                category = ItemCategory.UTILITY_TOOL,
                description = "Precision ${tv.label} chisel. Opens the 2×2 Zoom Workbench to visually & traversably sculpt blocks.",
                maxStack = 1,
                toolPower = 95,
                pixelCarveBudget = 12,
                weaponDamage = 14,
                swingArcDegrees = 18f,
                reachTiles = 3.80f,
                useTimeMs = 120L,
                element = ElementType.PHYSICAL,
                iconColorHex = tv.iconColorHex,
                iconAccentHex = tv.iconAccentHex,
                spriteAssetPath = tv.chiselSprite,
                woodSpecies = tv.woodSpecies,
                utilityKind = UtilityToolKind.CHISEL,
                tier = 0
            )
            gearItems[rodId] = ItemDefinition(
                id = rodId,
                name = "${tv.label} Fishing Rod",
                category = ItemCategory.UTILITY_TOOL,
                description = "Flexible ${tv.label} angling rod. Cast into Water pools and reel in when the bobber dips.",
                maxStack = 1,
                reachTiles = 7.5f,
                useTimeMs = 240L,
                iconColorHex = tv.iconColorHex,
                iconAccentHex = tv.iconAccentHex,
                spriteAssetPath = tv.fishingRodSprite,
                woodSpecies = tv.woodSpecies,
                utilityKind = UtilityToolKind.FISHING_ROD,
                tier = 0
            )

            gearRecipes.addAll(
                listOf(
                    CraftingRecipe("craft_$pickaxeId", pickaxeId, 1, listOf(IngredientSpec(tv.woodPixelItemId, 128)), category = "tools", woodVariant = tv.id),
                    CraftingRecipe("craft_$axeId", axeId, 1, listOf(IngredientSpec(tv.woodPixelItemId, 64)), category = "tools", woodVariant = tv.id),
                    CraftingRecipe("craft_$shovelId", shovelId, 1, listOf(IngredientSpec(tv.woodPixelItemId, 64)), category = "tools", woodVariant = tv.id),
                    CraftingRecipe("craft_$chiselId", chiselId, 1, listOf(IngredientSpec(tv.woodPixelItemId, 64)), category = "tools", woodVariant = tv.id),
                    CraftingRecipe("craft_$rodId", rodId, 1, listOf(IngredientSpec(tv.woodPixelItemId, 64), IngredientSpec("foliage_pixels", 16)), category = "tools", woodVariant = tv.id),
                    CraftingRecipe("craft_$swordId", swordId, 1, listOf(IngredientSpec(tv.woodPixelItemId, 64)), category = "weapons", woodVariant = tv.id),
                    CraftingRecipe("craft_$helmId", helmId, 1, listOf(IngredientSpec(tv.woodPixelItemId, 128)), requiredStation = BlockId.WORKBENCH, category = "armor", woodVariant = tv.id),
                    CraftingRecipe("craft_$chestId", chestId, 1, listOf(IngredientSpec(tv.woodPixelItemId, 192)), requiredStation = BlockId.WORKBENCH, category = "armor", woodVariant = tv.id),
                    CraftingRecipe("craft_$legsId", legsId, 1, listOf(IngredientSpec(tv.woodPixelItemId, 160)), requiredStation = BlockId.WORKBENCH, category = "armor", woodVariant = tv.id)
                )
            )
        }
        TIMBER_GEAR_ITEM_REGISTRY = gearItems
        TIMBER_GEAR_CRAFTING_RECIPES = gearRecipes
    }

    fun isBucketItem(itemDef: ItemDefinition?): Boolean {
        return itemDef != null &&
            itemDef.category == ItemCategory.UTILITY_TOOL &&
            itemDef.utilityKind == UtilityToolKind.BUCKET &&
            itemDef.bucketConfig != null
    }

    fun canBucketHoldFluid(itemDef: ItemDefinition, fluidType: FluidType): Boolean {
        val cfg = itemDef.bucketConfig ?: return false
        if (fluidType == FluidType.NONE) return false
        return fluidType in cfg.allowedFluids
    }
}
