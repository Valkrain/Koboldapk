package com.terraforge.excavation.data

import com.terraforge.excavation.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

object CharacterCatalog {
    data class SpriteJointLandmarks(
        val crownY: Int,
        val neckY: Int,
        val shoulderY: Int,
        val waistY: Int,
        val hipY: Int
    )

    val ARCHETYPE_JOINTS: Map<String, SpriteJointLandmarks> = mapOf(
        "chibi" to SpriteJointLandmarks(crownY = 20, neckY = 52, shoulderY = 52, waistY = 72, hipY = 84),
        "heroic" to SpriteJointLandmarks(crownY = 12, neckY = 32, shoulderY = 36, waistY = 64, hipY = 76),
        "slender" to SpriteJointLandmarks(crownY = 8, neckY = 24, shoulderY = 28, waistY = 60, hipY = 72)
    )

    data class CharacterArchetypePreset(
        val id: String,
        val label: String,
        val subtitle: String,
        val furPaletteId: String,
        val clothPaletteId: String,
        val armorPaletteId: String,
        val fxPaletteId: String,
        val parts: Map<String, String>
    )

    val CHARACTER_ARCHETYPE_PRESETS: List<CharacterArchetypePreset> = listOf(
        CharacterArchetypePreset(
            id = "wolf_vanguard",
            label = "Wolf Vanguard",
            subtitle = "Fur-Collared Lupine Knight",
            furPaletteId = "golden_sun",
            clothPaletteId = "crimson_guard",
            armorPaletteId = "forged_steel",
            fxPaletteId = "solar_gold",
            parts = mapOf(
                "cloak_back" to "heroic_cloak",
                "tail" to "heroic_tail",
                "body_limbs" to "heroic_body",
                "head_snout_eye" to "heroic_head",
                "horns_crest" to "heroic_horns",
                "markings_scars" to "battle_scars",
                "greaves_boots" to "heroic_greaves",
                "torso_kilt_collar" to "heroic_torso",
                "pauldron_bracers" to "heroic_pauldron",
                "weapons_offhand_fx" to "heroic_fx"
            )
        ),
        CharacterArchetypePreset(
            id = "lynx_ranger",
            label = "Lynx Stalker",
            subtitle = "Twin-Scarf Feline Duelist",
            furPaletteId = "obsidian_wolf",
            clothPaletteId = "forest_cloak",
            armorPaletteId = "burnished_bronze",
            fxPaletteId = "emerald_wisp",
            parts = mapOf(
                "cloak_back" to "slender_cloak",
                "tail" to "slender_tail",
                "body_limbs" to "slender_body",
                "head_snout_eye" to "slender_head",
                "horns_crest" to "none",
                "markings_scars" to "markings_slot_01",
                "greaves_boots" to "slender_greaves",
                "torso_kilt_collar" to "slender_torso",
                "pauldron_bracers" to "slender_pauldron",
                "weapons_offhand_fx" to "slender_fx"
            )
        ),
        CharacterArchetypePreset(
            id = "fennec_scout",
            label = "Fennec Scout",
            subtitle = "Big-Eared Desert Explorer",
            furPaletteId = "russet_fox",
            clothPaletteId = "cobalt_banner",
            armorPaletteId = "gilded_plate",
            fxPaletteId = "arcane_cyan",
            parts = mapOf(
                "cloak_back" to "chibi_cloak",
                "tail" to "chibi_tail",
                "body_limbs" to "chibi_body",
                "head_snout_eye" to "chibi_head",
                "horns_crest" to "halo_crest",
                "markings_scars" to "badger_mask",
                "greaves_boots" to "chibi_greaves",
                "torso_kilt_collar" to "chibi_torso",
                "pauldron_bracers" to "chibi_pauldron",
                "weapons_offhand_fx" to "chibi_fx"
            )
        ),
        CharacterArchetypePreset(
            id = "scaled_drake",
            label = "Scaled Drake",
            subtitle = "Horned Wyrm Delver",
            furPaletteId = "moss_warden",
            clothPaletteId = "ochre_nomad",
            armorPaletteId = "infernal_slag",
            fxPaletteId = "crimson_ember",
            parts = mapOf(
                "cloak_back" to "drake_wings",
                "tail" to "drake_tail",
                "body_limbs" to "heroic_body",
                "head_snout_eye" to "drake_head",
                "horns_crest" to "drake_horns",
                "markings_scars" to "runic_war_paint",
                "greaves_boots" to "talon_wraps",
                "torso_kilt_collar" to "tribal_harness",
                "pauldron_bracers" to "slender_pauldron",
                "weapons_offhand_fx" to "runic_orbit"
            )
        ),
        CharacterArchetypePreset(
            id = "ursine_brawler",
            label = "Ursine Brawler",
            subtitle = "Heavy Bear Excavator",
            furPaletteId = "chestnut_bear",
            clothPaletteId = "charcoal_scout",
            armorPaletteId = "forged_steel",
            fxPaletteId = "solar_gold",
            parts = mapOf(
                "cloak_back" to "expedition_pack",
                "tail" to "lion_tuft",
                "body_limbs" to "ursa_body",
                "head_snout_eye" to "ursa_head",
                "horns_crest" to "chibi_horns",
                "markings_scars" to "battle_scars",
                "greaves_boots" to "heroic_greaves",
                "torso_kilt_collar" to "tribal_harness",
                "pauldron_bracers" to "heroic_pauldron",
                "weapons_offhand_fx" to "lightning_arc"
            )
        ),
        CharacterArchetypePreset(
            id = "mystic_stag",
            label = "Aether Stag",
            subtitle = "Antlered Runic Alchemist",
            furPaletteId = "dusk_panther",
            clothPaletteId = "amethyst_robe",
            armorPaletteId = "mythril_weave",
            fxPaletteId = "violet_rift",
            parts = mapOf(
                "cloak_back" to "slender_cloak",
                "tail" to "slender_tail",
                "body_limbs" to "slender_body",
                "head_snout_eye" to "heroic_head",
                "horns_crest" to "slender_horns",
                "markings_scars" to "spotted_leopard",
                "greaves_boots" to "slender_greaves",
                "torso_kilt_collar" to "scholar_robe",
                "pauldron_bracers" to "runic_pauldron",
                "weapons_offhand_fx" to "runic_orbit"
            )
        )
    )

    val CHARACTER_PART_SLOTS: List<CharacterPartSlotSpec> = listOf(
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.CLOAK_BACK,
            anchorGroup = PartAnchorGroup.SHOULDER,
            armorSlotBinding = "chest",
            variants = listOf(
                CharacterPartVariant("heroic_cloak", "Fur-Collar Mantle", "heroic", extractFromMaster = "heroic"),
                CharacterPartVariant("slender_cloak", "Twin Ranger Scarf", "slender", extractFromMaster = "slender"),
                CharacterPartVariant(
                    "chibi_cloak", "Hooded Scout Poncho", "chibi",
                    assetPath = "aistudio/01_cloak_back_60f_4x_29474c48.png",
                    lutAssetPath = "aistudio/01_cloak_back_indexed_lut_60f_4x_696070bc.png"
                ),
                CharacterPartVariant("drake_wings", "Draconic Wing Cape", "heroic"),
                CharacterPartVariant("expedition_pack", "Bedroll & Lantern Pack", "heroic"),
                CharacterPartVariant("none", "None", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.TAIL,
            anchorGroup = PartAnchorGroup.HIP,
            variants = listOf(
                CharacterPartVariant("heroic_tail", "Plush Wolf Plume", "heroic", extractFromMaster = "heroic"),
                CharacterPartVariant("slender_tail", "Ringed Lynx Whip", "slender", extractFromMaster = "slender"),
                CharacterPartVariant(
                    "chibi_tail", "Fluffy Cottontail Pom", "chibi",
                    assetPath = "aistudio/02_tail_60f_4x_e3db3110.png",
                    lutAssetPath = "aistudio/02_tail_indexed_lut_60f_4x_e75a0899.png"
                ),
                CharacterPartVariant("drake_tail", "Spined Drake Tail", "heroic"),
                CharacterPartVariant("lion_tuft", "Tufted Lion Brush", "slender"),
                CharacterPartVariant("none", "Tailless", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.BODY_LIMBS,
            anchorGroup = PartAnchorGroup.GROUND,
            variants = listOf(
                CharacterPartVariant("heroic_body", "Vanguard Athletic", "heroic", extractFromMaster = "heroic"),
                CharacterPartVariant("slender_body", "Stalker Lithe", "slender", extractFromMaster = "slender"),
                CharacterPartVariant(
                    "chibi_body", "Compact Scout", "chibi",
                    assetPath = "aistudio/03_body_limbs_60f_4x_34efa55e.png",
                    lutAssetPath = "aistudio/03_body_limbs_indexed_lut_60f_4x_2273f9f6.png"
                ),
                CharacterPartVariant("ursa_body", "Ursine Brawler", "heroic")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.HEAD_SNOUT_EYE,
            anchorGroup = PartAnchorGroup.NECK,
            variants = listOf(
                CharacterPartVariant("heroic_head", "Lupine Wolf", "heroic", extractFromMaster = "heroic"),
                CharacterPartVariant("slender_head", "Tufted Lynx Cat", "slender", extractFromMaster = "slender"),
                CharacterPartVariant(
                    "chibi_head", "Fennec Fox", "chibi",
                    assetPath = "aistudio/04_head_snout_eye_60f_4x_8f9429ac.png",
                    lutAssetPath = "aistudio/04_head_snout_eye_indexed_lut_60f_4x_1fb634b1.png"
                ),
                CharacterPartVariant("drake_head", "Scaled Wyrm Drake", "heroic"),
                CharacterPartVariant("ursa_head", "Ursine Grizzly", "heroic")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.HORNS_CREST,
            anchorGroup = PartAnchorGroup.CROWN,
            armorSlotBinding = "head",
            variants = listOf(
                CharacterPartVariant("heroic_horns", "Curved Ram Horns", "heroic", extractFromMaster = "heroic"),
                CharacterPartVariant("slender_horns", "Royal Stag Antlers", "slender", extractFromMaster = "slender"),
                CharacterPartVariant(
                    "chibi_horns", "Wild Mohawk Mane", "chibi",
                    assetPath = "aistudio/05_horns_crest_60f_4x_c2402846.png",
                    lutAssetPath = "aistudio/05_horns_crest_indexed_lut_60f_4x_fc54de54.png"
                ),
                CharacterPartVariant("drake_horns", "Swept Dragon Spires", "heroic"),
                CharacterPartVariant("halo_crest", "Runic Gem Diadem", "slender"),
                CharacterPartVariant("none", "None", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.MARKINGS_SCARS,
            anchorGroup = PartAnchorGroup.NECK,
            variants = listOf(
                CharacterPartVariant("none", "Clean Pelt", "none"),
                CharacterPartVariant(
                    "markings_slot_01", "Tiger Stripes", "chibi",
                    assetPath = "aistudio/06_markings_scars_60f_4x_c6ba7cec.png",
                    lutAssetPath = "aistudio/06_markings_scars_indexed_lut_60f_4x_c6ba7cec.png"
                ),
                CharacterPartVariant("battle_scars", "Veteran Eye & Snout Scar", "heroic"),
                CharacterPartVariant("runic_war_paint", "Glowing War Paint", "slender"),
                CharacterPartVariant("spotted_leopard", "Leopard Rosettes", "slender"),
                CharacterPartVariant("badger_mask", "Bandit Mask & Blaze", "chibi")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.GREAVES_BOOTS,
            anchorGroup = PartAnchorGroup.GROUND,
            armorSlotBinding = "legs",
            variants = listOf(
                CharacterPartVariant("heroic_greaves", "Plated Sabatons", "heroic", extractFromMaster = "heroic"),
                CharacterPartVariant("slender_greaves", "Buckled Ranger Boots", "slender", extractFromMaster = "slender"),
                CharacterPartVariant(
                    "chibi_greaves", "Fur-Cuff Mukluks", "chibi",
                    assetPath = "aistudio/07_greaves_boots_60f_4x_8356ffb6.png",
                    lutAssetPath = "aistudio/07_greaves_boots_indexed_lut_60f_4x_0384e7c9.png"
                ),
                CharacterPartVariant("talon_wraps", "Clawed Shin Wraps", "slender"),
                CharacterPartVariant("none", "Barefoot Claws", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.TORSO_KILT_COLLAR,
            anchorGroup = PartAnchorGroup.WAIST,
            armorSlotBinding = "chest",
            variants = listOf(
                CharacterPartVariant("heroic_torso", "Brigandine & Kilt", "heroic", extractFromMaster = "heroic"),
                CharacterPartVariant("slender_torso", "Bandolier Vest & Sash", "slender", extractFromMaster = "slender"),
                CharacterPartVariant(
                    "chibi_torso", "Buttoned Scout Tunic", "chibi",
                    assetPath = "aistudio/08_torso_kilt_collar_60f_4x_2fb2a31b.png",
                    lutAssetPath = "aistudio/08_torso_kilt_collar_indexed_lut_60f_4x_2f347cfb.png"
                ),
                CharacterPartVariant("tribal_harness", "Fur Sling & Fang Belt", "heroic"),
                CharacterPartVariant("scholar_robe", "Alchemist Tailcoat", "slender"),
                CharacterPartVariant("none", "Bare Fur & Belt", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.PAULDRON_BRACERS,
            anchorGroup = PartAnchorGroup.SHOULDER,
            armorSlotBinding = "chest",
            variants = listOf(
                CharacterPartVariant("heroic_pauldron", "Tiered Vanguard Spaulder", "heroic", extractFromMaster = "heroic"),
                CharacterPartVariant("slender_pauldron", "Spiked Fin Guard", "slender", extractFromMaster = "slender"),
                CharacterPartVariant(
                    "chibi_pauldron", "Fur-Trimmed Epaulet", "chibi",
                    assetPath = "aistudio/09_pauldron_bracers_60f_4x_677d04bb.png",
                    lutAssetPath = "aistudio/09_pauldron_bracers_indexed_lut_60f_4x_5ef693c8.png"
                ),
                CharacterPartVariant("runic_pauldron", "Crystal Core Mantle", "slender"),
                CharacterPartVariant("none", "Unarmored Arms", "none")
            )
        ),
        CharacterPartSlotSpec(
            slot = CharacterPartSlotId.WEAPONS_OFFHAND_FX,
            anchorGroup = PartAnchorGroup.FX,
            variants = listOf(
                CharacterPartVariant("heroic_fx", "Rising Ember Sparks", "heroic", extractFromMaster = "heroic"),
                CharacterPartVariant("slender_fx", "Crescent Wind Blades", "slender", extractFromMaster = "slender"),
                CharacterPartVariant(
                    "chibi_fx", "Starlight Halo & Twinkles", "chibi",
                    assetPath = "aistudio/10_weapons_offhand_fx_60f_4x_044c1ead.png",
                    lutAssetPath = "aistudio/10_weapons_offhand_fx_indexed_lut_60f_4x_37e11c1f.png"
                ),
                CharacterPartVariant("runic_orbit", "Orbiting Rune Orbs", "heroic"),
                CharacterPartVariant("lightning_arc", "Crackling Storm Arcs", "slender"),
                CharacterPartVariant("none", "None", "none")
            )
        )
    )

    val FUR_PALETTES = listOf(
        NamedPalettePreset("golden_sun", "Golden Sun", PaletteRamp4(0xFF241708, 0xFF854D0E, 0xFFCA8A04, 0xFFFACC15)),
        NamedPalettePreset("russet_fox", "Russet Ember", PaletteRamp4(0xFF27110B, 0xFF7C2D12, 0xFFC2410C, 0xFFFB923C)),
        NamedPalettePreset("obsidian_wolf", "Ash Slate", PaletteRamp4(0xFF111318, 0xFF334155, 0xFF64748B, 0xFFCBD5E1)),
        NamedPalettePreset("frost_mane", "Frost Pelt", PaletteRamp4(0xFF182433, 0xFF4B6B8A, 0xFF93B4D1, 0xFFE6F2FA)),
        NamedPalettePreset("moss_warden", "Verdant Scale", PaletteRamp4(0xFF102114, 0xFF1E5631, 0xFF3F8F4F, 0xFF86D48A)),
        NamedPalettePreset("chestnut_bear", "Chestnut Hide", PaletteRamp4(0xFF21130D, 0xFF5C3422, 0xFF8C5338, 0xFFC78A68)),
        NamedPalettePreset("dusk_panther", "Dusk Indigo", PaletteRamp4(0xFF161224, 0xFF3B2E66, 0xFF634EA3, 0xFFA594E0))
    )

    val CLOTH_PALETTES = listOf(
        NamedPalettePreset("crimson_guard", "Crimson Wax", PaletteRamp4(0xFF210B0E, 0xFF571B23, 0xFF822733, 0xFFAD3B49)),
        NamedPalettePreset("forest_cloak", "Pine Weave", PaletteRamp4(0xFF0B1F14, 0xFF1B4D32, 0xFF2D734C, 0xFF4EA372)),
        NamedPalettePreset("cobalt_banner", "Cobalt Linen", PaletteRamp4(0xFF0D192E, 0xFF1D3E73, 0xFF2E5FA8, 0xFF5C92DB)),
        NamedPalettePreset("ochre_nomad", "Desert Ochre", PaletteRamp4(0xFF241809, 0xFF6E4A16, 0xFFA37024, 0xFFD6A14B)),
        NamedPalettePreset("amethyst_robe", "Royal Plum", PaletteRamp4(0xFF1C0D26, 0xFF4C2166, 0xFF743699, 0xFFA663CC)),
        NamedPalettePreset("charcoal_scout", "Shadow Cloth", PaletteRamp4(0xFF121010, 0xFF2E2927, 0xFF4D4542, 0xFF756A65)),
        NamedPalettePreset("parchment_tunic", "Ivory Wool", PaletteRamp4(0xFF2E2318, 0xFF78624B, 0xFFB09679, 0xFFE6D3B8))
    )

    val ARMOR_PALETTES = listOf(
        NamedPalettePreset("forged_steel", "Forged Steel", PaletteRamp4(0xFF18181B, 0xFF52525B, 0xFF8E8E99, 0xFFD4D4D8)),
        NamedPalettePreset("burnished_bronze", "Copper Plate", PaletteRamp4(0xFF261409, 0xFF783B18, 0xFFB8622A, 0xFFE89D63)),
        NamedPalettePreset("gilded_plate", "Gilded Brass", PaletteRamp4(0xFF241B07, 0xFF7A5912, 0xFFBA8E23, 0xFFF2D06B)),
        NamedPalettePreset("mythril_weave", "Mythril Sheen", PaletteRamp4(0xFF0C2629, 0xFF1D6B70, 0xFF38B2AC, 0xFFA8F5EC)),
        NamedPalettePreset("obsidian_mail", "Obsidian Plate", PaletteRamp4(0xFF0F0B1A, 0xFF2E1F4D, 0xFF56398A, 0xFF9975D1)),
        NamedPalettePreset("cobalt_iron", "Cobalt Plate", PaletteRamp4(0xFF0C162B, 0xFF21407A, 0xFF3B6EC2, 0xFF93BFF7)),
        NamedPalettePreset("infernal_slag", "Infernal Forged", PaletteRamp4(0xFF210A08, 0xFF6E1E16, 0xFFB53826, 0xFFF58556))
    )

    val FX_PALETTES = listOf(
        NamedPalettePreset("solar_gold", "Solar Spark", PaletteRamp4(0xFF92400E, 0xFFFBBF24, 0xFFFDE68A, 0xFFFFFBEB)),
        NamedPalettePreset("arcane_cyan", "Arcane Frost", PaletteRamp4(0xFF0E4E6E, 0xFF0EA5E9, 0xFF7DD3FC, 0xFFF0F9FF)),
        NamedPalettePreset("emerald_wisp", "Verdant Wisp", PaletteRamp4(0xFF14532D, 0xFF10B981, 0xFF6EE7B7, 0xFFECFDF5)),
        NamedPalettePreset("crimson_ember", "Ember Flare", PaletteRamp4(0xFF7F1D1D, 0xFFEF4444, 0xFFFCA5A5, 0xFFFEF2F2)),
        NamedPalettePreset("violet_rift", "Aether Violet", PaletteRamp4(0xFF4C1D95, 0xFF8B5CF6, 0xFFC4B5FD, 0xFFF5F3FF)),
        NamedPalettePreset("moonlight_silver", "Moonlit Mist", PaletteRamp4(0xFF334155, 0xFF94A3B8, 0xFFE2E8F0, 0xFFFFFFFF))
    )

    fun buildArchetypePartsPreset(archetype: String): Map<String, String> = mapOf(
        "cloak_back" to "${archetype}_cloak",
        "tail" to "${archetype}_tail",
        "body_limbs" to "${archetype}_body",
        "head_snout_eye" to "${archetype}_head",
        "horns_crest" to "${archetype}_horns",
        "markings_scars" to "none",
        "greaves_boots" to "${archetype}_greaves",
        "torso_kilt_collar" to "${archetype}_torso",
        "pauldron_bracers" to "${archetype}_pauldron",
        "weapons_offhand_fx" to "${archetype}_fx"
    )

    private fun clampByte(v: Float): Int = v.roundToInt().coerceIn(0, 255)

    fun parseHexToRgb(hex: String): Triple<Int, Int, Int> {
        val clean = hex.trim().removePrefix("#")
        val full = if (clean.length == 3) {
            "${clean[0]}${clean[0]}${clean[1]}${clean[1]}${clean[2]}${clean[2]}"
        } else clean
        val value = full.toIntOrNull(16) ?: return Triple(180, 140, 80)
        return Triple((value ushr 16) and 0xFF, (value ushr 8) and 0xFF, value and 0xFF)
    }

    fun rgbToArgbLong(r: Int, g: Int, b: Int): Long {
        val rr = r.coerceIn(0, 255).toLong()
        val gg = g.coerceIn(0, 255).toLong()
        val bb = b.coerceIn(0, 255).toLong()
        return 0xFF000000L or (rr shl 16) or (gg shl 8) or bb
    }

    fun argbLongToHex(argb: Long): String {
        val r = ((argb ushr 16) and 0xFF).toInt()
        val g = ((argb ushr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return String.format("#%02X%02X%02X", r, g, b)
    }

    fun deriveRampFromBaseHex(baseHex: String): PaletteRamp4 {
        val (r, g, b) = parseHexToRgb(baseHex)
        return PaletteRamp4(
            outlineHex = rgbToArgbLong(clampByte(r * 0.2f), clampByte(g * 0.18f), clampByte(b * 0.22f)),
            darkHex = rgbToArgbLong(clampByte(r * 0.62f), clampByte(g * 0.58f), clampByte(b * 0.64f)),
            midHex = rgbToArgbLong(r, g, b),
            lightHex = rgbToArgbLong(
                clampByte(r + (255 - r) * 0.44f),
                clampByte(g + (255 - g) * 0.42f),
                clampByte(b + (255 - b) * 0.36f)
            )
        )
    }

    fun deriveFxRampFromBaseHex(baseHex: String): PaletteRamp4 {
        val (r, g, b) = parseHexToRgb(baseHex)
        return PaletteRamp4(
            outlineHex = rgbToArgbLong(clampByte(r * 0.45f), clampByte(g * 0.45f), clampByte(b * 0.45f)),
            darkHex = rgbToArgbLong(r, g, b),
            midHex = rgbToArgbLong(
                clampByte(r + (255 - r) * 0.52f),
                clampByte(g + (255 - g) * 0.52f),
                clampByte(b + (255 - b) * 0.52f)
            ),
            lightHex = rgbToArgbLong(
                clampByte(r + (255 - r) * 0.88f),
                clampByte(g + (255 - g) * 0.88f),
                clampByte(b + (255 - b) * 0.88f)
            )
        )
    }

    fun deriveArmorMaterialRamp(iconColorHex: Long, iconAccentHex: Long): PaletteRamp4 {
        val r = ((iconColorHex ushr 16) and 0xFF).toInt()
        val g = ((iconColorHex ushr 8) and 0xFF).toInt()
        val b = (iconColorHex and 0xFF).toInt()
        val ar = ((iconAccentHex ushr 16) and 0xFF).toInt()
        val ag = ((iconAccentHex ushr 8) and 0xFF).toInt()
        val ab = (iconAccentHex and 0xFF).toInt()
        return PaletteRamp4(
            outlineHex = rgbToArgbLong(clampByte(r * 0.2f), clampByte(g * 0.19f), clampByte(b * 0.22f)),
            darkHex = rgbToArgbLong(clampByte(r * 0.58f), clampByte(g * 0.56f), clampByte(b * 0.62f)),
            midHex = rgbToArgbLong(r, g, b),
            lightHex = rgbToArgbLong(
                clampByte(ar * 0.72f + minOf(255, r + 65) * 0.28f),
                clampByte(ag * 0.72f + minOf(255, g + 65) * 0.28f),
                clampByte(ab * 0.72f + minOf(255, b + 65) * 0.28f)
            )
        )
    }

    data class ResolvedCharacterPalettes(
        val fur: PaletteRamp4,
        val cloth: PaletteRamp4,
        val armor: PaletteRamp4,
        val fx: PaletteRamp4
    )

    fun resolveCharacterPalettes(custom: CharacterCustomization): ResolvedCharacterPalettes {
        val fur = if (custom.furPaletteId == "custom" && !custom.customFurHex.isNullOrBlank()) {
            deriveRampFromBaseHex(custom.customFurHex)
        } else {
            (FUR_PALETTES.find { it.id == custom.furPaletteId } ?: FUR_PALETTES.first()).ramp
        }
        val cloth = if (custom.clothPaletteId == "custom" && !custom.customClothHex.isNullOrBlank()) {
            deriveRampFromBaseHex(custom.customClothHex)
        } else {
            (CLOTH_PALETTES.find { it.id == custom.clothPaletteId } ?: CLOTH_PALETTES.first()).ramp
        }
        val armor = if (custom.armorPaletteId == "custom" && !custom.customArmorHex.isNullOrBlank()) {
            deriveRampFromBaseHex(custom.customArmorHex)
        } else {
            (ARMOR_PALETTES.find { it.id == custom.armorPaletteId } ?: ARMOR_PALETTES.first()).ramp
        }
        val fx = if (custom.fxPaletteId == "custom" && !custom.customFxHex.isNullOrBlank()) {
            deriveFxRampFromBaseHex(custom.customFxHex)
        } else {
            (FX_PALETTES.find { it.id == custom.fxPaletteId } ?: FX_PALETTES.first()).ramp
        }
        return ResolvedCharacterPalettes(fur, cloth, armor, fx)
    }

    fun randomizeCharacterCustomization(): CharacterCustomization {
        val parts = mutableMapOf<String, String>()
        for (slotSpec in CHARACTER_PART_SLOTS) {
            val nonEmpty = slotSpec.variants.filter { it.id != "none" }
            parts[slotSpec.slot.key] = if (slotSpec.slot.optional && nonEmpty.isNotEmpty()) {
                if (Random.nextFloat() < 0.78f) nonEmpty[Random.nextInt(nonEmpty.size)].id else "none"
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
}
