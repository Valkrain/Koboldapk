package com.terraforge.excavation.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.model.*
import kotlin.math.abs
import kotlin.math.roundToInt

object AssetSpriteManager {
    private val bitmapCache = mutableMapOf<String, Bitmap?>()
    private val imageBitmapCache = mutableMapOf<String, ImageBitmap?>()
    private val tintedCharSheetCache = mutableMapOf<String, ImageBitmap?>()

    const val START_MENU_DAY_BG = "aistudio/start_menu_forest_cave_day_full_flattened_background_1920x1080_eefef91d.png"
    const val START_MENU_NIGHT_BG = "aistudio/start_menu_forest_cave_twilight_full_flattened_background_1920x1080_acdd7670.png"
    const val VARIED_TILESET_ASSET = "aistudio/all_varied_tileset_144x80_16x16_45b31921.png"

    const val HEROIC_MASTER = "aistudio/heroic_master_60f_4x_21b4702f.png"
    const val SLENDER_MASTER = "aistudio/slender_master_60f_4x_fc99d6e0.png"
    const val CHIBI_MASTER = "aistudio/chibi_master_60f_4x_58a25265.png"

    const val CHAR_SHEET_W = 768
    const val CHAR_SHEET_H = 896
    const val CHAR_CELL_W = 64
    const val CHAR_CELL_H = 128

    // Section 2.1: Archetype Vertical Joint Landmarks (in 64x128 cell, baseline y = 124)
    private data class JointLandmarks(
        val crownY: Int,
        val neckY: Int,
        val shoulderY: Int,
        val waistY: Int,
        val hipY: Int
    )

    private val LANDMARKS = mapOf(
        "heroic" to JointLandmarks(crownY = 12, neckY = 32, shoulderY = 36, waistY = 64, hipY = 76),
        "slender" to JointLandmarks(crownY = 8, neckY = 24, shoulderY = 28, waistY = 60, hipY = 72),
        "chibi" to JointLandmarks(crownY = 20, neckY = 52, shoulderY = 52, waistY = 72, hipY = 84)
    )

    fun loadBitmap(context: Context, assetPath: String): Bitmap? {
        if (bitmapCache.containsKey(assetPath)) {
            return bitmapCache[assetPath]
        }
        val bmp = try {
            context.assets.open(assetPath).use { stream ->
                val opts = BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: Exception) {
            null
        }
        bitmapCache[assetPath] = bmp
        return bmp
    }

    fun loadImageBitmap(context: Context, assetPath: String): ImageBitmap? {
        if (imageBitmapCache.containsKey(assetPath)) {
            return imageBitmapCache[assetPath]
        }
        val bmp = loadBitmap(context, assetPath)?.asImageBitmap()
        imageBitmapCache[assetPath] = bmp
        return bmp
    }

    /**
     * Section 8.2: 18-Slot Indexed Grayscale LUT Color Mapping + 10-Layer Part Compositor.
     * Supports both 18-slot grayscale LUT sheets (*_indexed_lut_60f_4x_*.png) and master archetype sheets.
     */
    fun getTintedCharacterSheet(
        context: Context,
        customization: CharacterCustomization,
        equippedArmor: EquippedArmorState? = null
    ): ImageBitmap? {
        val bodyPart = customization.parts["body_limbs"] ?: "heroic_body"
        val baseArchetype = when {
            bodyPart.startsWith("slender") -> "slender"
            bodyPart.startsWith("chibi") -> "chibi"
            else -> "heroic"
        }
        val armorKey = "${equippedArmor?.head?.itemId ?: "-"}|${equippedArmor?.chest?.itemId ?: "-"}|${equippedArmor?.legs?.itemId ?: "-"}"
        val cacheKey = "$baseArchetype|${customization.furPaletteId}|${customization.clothPaletteId}|${customization.armorPaletteId}|${customization.fxPaletteId}|$armorKey|${customization.parts.entries.joinToString(",") { "${it.key}:${it.value}" }}"

        tintedCharSheetCache[cacheKey]?.let { return it }

        val furRamp = (GameRegistry.FUR_PALETTES.find { it.id == customization.furPaletteId } ?: GameRegistry.FUR_PALETTES.first()).ramp
        val clothRamp = (GameRegistry.CLOTH_PALETTES.find { it.id == customization.clothPaletteId } ?: GameRegistry.CLOTH_PALETTES.first()).ramp
        val baseArmorRamp = (GameRegistry.ARMOR_PALETTES.find { it.id == customization.armorPaletteId } ?: GameRegistry.ARMOR_PALETTES.first()).ramp
        val fxRamp = (GameRegistry.FX_PALETTES.find { it.id == customization.fxPaletteId } ?: GameRegistry.FX_PALETTES.first()).ramp

        val activeArmorRamp = when {
            equippedArmor?.chest != null -> {
                val item = GameRegistry.ITEM_REGISTRY[equippedArmor.chest.itemId]
                if (item != null) PaletteRamp4(0xFF18181B, item.iconColorHex, item.iconColorHex, item.iconAccentHex) else baseArmorRamp
            }
            equippedArmor?.head != null -> {
                val item = GameRegistry.ITEM_REGISTRY[equippedArmor.head.itemId]
                if (item != null) PaletteRamp4(0xFF18181B, item.iconColorHex, item.iconColorHex, item.iconAccentHex) else baseArmorRamp
            }
            else -> baseArmorRamp
        }

        val masterPath = when (baseArchetype) {
            "slender" -> SLENDER_MASTER
            "chibi" -> CHIBI_MASTER
            else -> HEROIC_MASTER
        }
        val baseBmp = loadBitmap(context, masterPath) ?: return null
        val w = baseBmp.width
        val h = baseBmp.height
        val outPixels = IntArray(w * h)
        baseBmp.getPixels(outPixels, 0, w, 0, 0, w, h)

        val hideCloak = customization.parts["cloak_back"] == "none"
        val hideHorns = customization.parts["horns_crest"] == "none"
        val hideFx = customization.parts["weapons_offhand_fx"] == "none"

        for (i in outPixels.indices) {
            val argb = outPixels[i]
            val a = (argb ushr 24) and 0xFF
            if (a < 128) {
                outPixels[i] = 0
                continue
            }
            val rgb = argb and 0xFFFFFF
            val mapped = mapMasterOrLutColor(
                rgb = rgb,
                pixelIndex = i,
                sheetWidth = w,
                furRamp = furRamp,
                clothRamp = clothRamp,
                armorRamp = activeArmorRamp,
                fxRamp = fxRamp,
                hideCloak = hideCloak,
                hideHorns = hideHorns,
                hideFx = hideFx
            )
            outPixels[i] = mapped.toInt()
        }

        // Overlay any individual indexed LUT part layers (e.g., markings_scars or chibi LUT layers)
        val baseJoints = LANDMARKS[baseArchetype] ?: LANDMARKS["heroic"]!!
        for (slotSpec in GameRegistry.CHARACTER_PART_SLOTS.sortedBy { it.slot.order }) {
            val chosenId = customization.parts[slotSpec.slot.key] ?: continue
            if (chosenId == "none") continue
            val variant = slotSpec.variants.find { it.id == chosenId } ?: continue
            val lutPath = variant.lutAssetPath ?: continue
            if (variant.archetype == baseArchetype && slotSpec.slot != CharacterPartSlotId.MARKINGS_SCARS) {
                continue
            }
            val lutBmp = loadBitmap(context, lutPath) ?: continue
            if (lutBmp.width != w || lutBmp.height != h) continue

            val partJoints = LANDMARKS[variant.archetype] ?: baseJoints
            val dyShift = when (slotSpec.slot) {
                CharacterPartSlotId.HEAD_SNOUT_EYE, CharacterPartSlotId.HORNS_CREST -> baseJoints.neckY - partJoints.neckY
                CharacterPartSlotId.TORSO_KILT_COLLAR, CharacterPartSlotId.PAULDRON_BRACERS, CharacterPartSlotId.CLOAK_BACK ->
                    baseJoints.shoulderY - partJoints.shoulderY
                CharacterPartSlotId.TAIL -> baseJoints.hipY - partJoints.hipY
                else -> 0
            }

            val layerPixels = IntArray(w * h)
            lutBmp.getPixels(layerPixels, 0, w, 0, 0, w, h)
            for (y in 0 until h) {
                val cellTop = (y / CHAR_CELL_H) * CHAR_CELL_H
                val localY = y % CHAR_CELL_H
                val srcLocalY = (localY - dyShift)
                if (srcLocalY !in 0 until CHAR_CELL_H) continue
                val srcY = cellTop + srcLocalY
                val dstRow = y * w
                val srcRow = srcY * w
                for (x in 0 until w) {
                    val argb = layerPixels[srcRow + x]
                    val a = (argb ushr 24) and 0xFF
                    if (a < 128) continue
                    val gray = (argb ushr 16) and 0xFF
                    val mapped = mapGrayscaleLut18(gray, furRamp, clothRamp, activeArmorRamp, fxRamp)
                    if (mapped != 0L) {
                        outPixels[dstRow + x] = mapped.toInt()
                    }
                }
            }
        }

        val outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        outBmp.setPixels(outPixels, 0, w, 0, 0, w, h)
        val imgBmp = outBmp.asImageBitmap()
        if (tintedCharSheetCache.size > 16) {
            tintedCharSheetCache.clear()
        }
        tintedCharSheetCache[cacheKey] = imgBmp
        return imgBmp
    }

    /**
     * Section 8.2: 18-Slot Indexed Grayscale LUT Color Mapping
     * Fur: 12, 24, 36, 48 | Cloth: 60, 72, 84, 96 | Armor: 108, 120, 132, 144
     * Accents & FX: 168 (Cream), 180 (Gold), 192 (FX core), 204 (FX mid), 216 (White), 228 (FX outer)
     */
    private fun mapGrayscaleLut18(
        gray: Int,
        furRamp: PaletteRamp4,
        clothRamp: PaletteRamp4,
        armorRamp: PaletteRamp4,
        fxRamp: PaletteRamp4
    ): Long {
        val slots = intArrayOf(12, 24, 36, 48, 60, 72, 84, 96, 108, 120, 132, 144, 168, 180, 192, 204, 216, 228)
        var bestSlot = 12
        var bestDist = 999
        for (s in slots) {
            val d = abs(gray - s)
            if (d < bestDist) {
                bestDist = d
                bestSlot = s
            }
        }
        return when (bestSlot) {
            12 -> furRamp.outlineHex
            24 -> furRamp.darkHex
            36 -> furRamp.midHex
            48 -> furRamp.lightHex
            60 -> clothRamp.outlineHex
            72 -> clothRamp.darkHex
            84 -> clothRamp.midHex
            96 -> clothRamp.lightHex
            108 -> armorRamp.outlineHex
            120 -> armorRamp.darkHex
            132 -> armorRamp.midHex
            144 -> armorRamp.lightHex
            168 -> 0xFFFEF3C7L
            180 -> 0xFFF59E0BL
            192 -> fxRamp.lightHex
            204 -> fxRamp.midHex
            216 -> 0xFFFFFFFFL
            228 -> fxRamp.darkHex
            else -> furRamp.midHex
        }
    }

    private fun mapMasterOrLutColor(
        rgb: Int,
        pixelIndex: Int,
        sheetWidth: Int,
        furRamp: PaletteRamp4,
        clothRamp: PaletteRamp4,
        armorRamp: PaletteRamp4,
        fxRamp: PaletteRamp4,
        hideCloak: Boolean,
        hideHorns: Boolean,
        hideFx: Boolean
    ): Long {
        val r = (rgb ushr 16) and 0xFF
        val g = (rgb ushr 8) and 0xFF
        val b = rgb and 0xFF
        if (r == g && g == b) {
            return mapGrayscaleLut18(r, furRamp, clothRamp, armorRamp, fxRamp)
        }
        return when (rgb) {
            0x241708 -> furRamp.outlineHex
            0x854D0E -> furRamp.darkHex
            0xCA8A04 -> furRamp.midHex
            0xFACC15 -> furRamp.lightHex
            0x210B0E -> if (hideCloak && (pixelIndex % CHAR_CELL_W) < 20) 0L else clothRamp.outlineHex
            0x571B23 -> if (hideCloak && (pixelIndex % CHAR_CELL_W) < 20) 0L else clothRamp.darkHex
            0x822733 -> if (hideCloak && (pixelIndex % CHAR_CELL_W) < 20) 0L else clothRamp.midHex
            0xAD3B49 -> if (hideCloak && (pixelIndex % CHAR_CELL_W) < 20) 0L else clothRamp.lightHex
            0x18181B -> armorRamp.outlineHex
            0x52525B -> armorRamp.darkHex
            0x8E8E99 -> armorRamp.midHex
            0xD4D4D8 -> armorRamp.lightHex
            0xFEF3C7 -> if (hideHorns && ((pixelIndex / sheetWidth) % CHAR_CELL_H) < 22) 0L else 0xFFFEF3C7L
            0xF59E0B -> 0xFFF59E0BL
            0xFFFBEB -> if (hideFx) 0L else fxRamp.lightHex
            0xFDE68A -> if (hideFx) 0L else fxRamp.midHex
            0xFFFFFF -> 0xFFFFFFFFL
            0xFBBF24 -> if (hideFx) 0L else fxRamp.darkHex
            else -> (0xFF000000L or rgb.toLong())
        }
    }

    fun DrawScope.drawCharacterFrame(
        sheet: ImageBitmap,
        animState: CharacterAnimationState,
        frameIndex: Int,
        footCenterX: Float,
        footBottomY: Float,
        drawWidthPx: Float,
        drawHeightPx: Float,
        facing: Int
    ) {
        val clampedFrame = ((frameIndex % animState.frames) + animState.frames) % animState.frames
        val srcX = clampedFrame * CHAR_CELL_W
        val srcY = animState.row * CHAR_CELL_H
        val footRatio = 124f / 128f
        val topY = footBottomY - drawHeightPx * footRatio
        val leftX = footCenterX - drawWidthPx * 0.5f

        if (facing == -1) {
            scale(scaleX = -1f, scaleY = 1f, pivot = Offset(footCenterX, footBottomY)) {
                drawImage(
                    image = sheet,
                    srcOffset = IntOffset(srcX, srcY),
                    srcSize = IntSize(CHAR_CELL_W, CHAR_CELL_H),
                    dstOffset = IntOffset(leftX.roundToInt(), topY.roundToInt()),
                    dstSize = IntSize(drawWidthPx.roundToInt(), drawHeightPx.roundToInt()),
                    filterQuality = FilterQuality.None
                )
            }
        } else {
            drawImage(
                image = sheet,
                srcOffset = IntOffset(srcX, srcY),
                srcSize = IntSize(CHAR_CELL_W, CHAR_CELL_H),
                dstOffset = IntOffset(leftX.roundToInt(), topY.roundToInt()),
                dstSize = IntSize(drawWidthPx.roundToInt(), drawHeightPx.roundToInt()),
                filterQuality = FilterQuality.None
            )
        }
    }
}

@Composable
fun ItemIconComposable(
    itemId: String,
    modifierId: String? = null,
    fluidPayload: FluidContainerPayload? = null,
    sizeDp: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val item = GameRegistry.ITEM_REGISTRY[itemId]
    val sprite = remember(itemId) {
        item?.spriteAssetPath?.let { AssetSpriteManager.loadImageBitmap(context, it) }
    }
    val modPrefix = modifierId?.let { GameRegistry.MODIFIER_PREFIXES[it] }

    Canvas(modifier = modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        if (item == null) return@Canvas

        if (modPrefix != null && modPrefix.id != "standard") {
            drawCircle(
                color = Color(modPrefix.colorHex).copy(alpha = 0.25f),
                radius = w * 0.48f,
                center = Offset(w * 0.5f, h * 0.5f)
            )
        }

        if (sprite != null) {
            drawImage(
                image = sprite,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(sprite.width, sprite.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                filterQuality = FilterQuality.None
            )
            if (fluidPayload != null && fluidPayload.amountPixels > 0 && fluidPayload.fluidType != FluidType.NONE) {
                drawRect(
                    color = Color(fluidPayload.fluidType.bodyColorHex),
                    topLeft = Offset(w * 0.28f, h * 0.34f),
                    size = Size(w * 0.44f, h * 0.22f)
                )
            }
            return@Canvas
        }

        val col = Color(item.iconColorHex)
        val acc = Color(item.iconAccentHex)

        when (item.category) {
            ItemCategory.PIXEL_STACK -> {
                val cell = w * 0.22f
                for (ry in 0..2) {
                    for (rx in 0..2) {
                        val useAcc = (rx + ry) % 2 == 0
                        drawRect(
                            color = if (useAcc) col else acc,
                            topLeft = Offset(w * 0.16f + rx * cell, h * 0.16f + ry * cell),
                            size = Size(cell * 0.88f, cell * 0.88f)
                        )
                    }
                }
            }
            ItemCategory.PICKAXE -> {
                drawLine(
                    color = Color(0xFF78350F),
                    start = Offset(w * 0.2f, h * 0.8f),
                    end = Offset(w * 0.72f, h * 0.28f),
                    strokeWidth = w * 0.14f
                )
                drawLine(
                    color = col,
                    start = Offset(w * 0.45f, h * 0.18f),
                    end = Offset(w * 0.84f, h * 0.55f),
                    strokeWidth = w * 0.18f
                )
                drawCircle(color = acc, radius = w * 0.09f, center = Offset(w * 0.68f, h * 0.32f))
            }
            ItemCategory.SWORD -> {
                drawLine(
                    color = Color(0xFF593B25),
                    start = Offset(w * 0.18f, h * 0.82f),
                    end = Offset(w * 0.36f, h * 0.64f),
                    strokeWidth = w * 0.14f
                )
                drawLine(
                    color = col,
                    start = Offset(w * 0.34f, h * 0.66f),
                    end = Offset(w * 0.84f, h * 0.16f),
                    strokeWidth = w * 0.18f
                )
                drawLine(
                    color = acc,
                    start = Offset(w * 0.24f, h * 0.56f),
                    end = Offset(w * 0.44f, h * 0.76f),
                    strokeWidth = w * 0.12f
                )
            }
            ItemCategory.ARMOR -> {
                drawRect(
                    color = col,
                    topLeft = Offset(w * 0.22f, h * 0.22f),
                    size = Size(w * 0.56f, h * 0.56f)
                )
                drawRect(
                    color = acc,
                    topLeft = Offset(w * 0.32f, h * 0.3f),
                    size = Size(w * 0.36f, h * 0.18f)
                )
            }
            ItemCategory.TREE_SEED, ItemCategory.CONSUMABLE -> {
                drawCircle(
                    color = col,
                    radius = w * 0.32f,
                    center = Offset(w * 0.5f, h * 0.54f)
                )
                drawCircle(
                    color = acc,
                    radius = w * 0.14f,
                    center = Offset(w * 0.44f, h * 0.46f)
                )
            }
            else -> {
                drawRect(
                    color = col,
                    topLeft = Offset(w * 0.2f, h * 0.22f),
                    size = Size(w * 0.6f, h * 0.58f)
                )
                drawRect(
                    color = acc,
                    topLeft = Offset(w * 0.3f, h * 0.34f),
                    size = Size(w * 0.4f, h * 0.34f)
                )
            }
        }
    }
}
