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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.terraforge.excavation.data.CharacterCatalog
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.model.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object AssetSpriteManager {
    private val bitmapCache = mutableMapOf<String, Bitmap?>()
    private val imageBitmapCache = mutableMapOf<String, ImageBitmap?>()
    private val lutBufferCache = mutableMapOf<String, ByteArray?>()
    private val decomposedMasterCache = mutableMapOf<String, Map<CharacterPartSlotId, ByteArray>>()
    private val tintedCharSheetCache = linkedMapOf<String, ImageBitmap>()

    const val START_MENU_DAY_BG = "aistudio/start_menu_forest_cave_day_full_flattened_background_1920x1080_eefef91d.png"
    const val START_MENU_NIGHT_BG = "aistudio/start_menu_forest_cave_twilight_full_flattened_background_1920x1080_acdd7670.png"
    const val VARIED_TILESET_ASSET = "aistudio/all_varied_tileset_144x80_16x16_45b31921.png"

    const val HEROIC_MASTER = "aistudio/heroic_master_60f_4x_21b4702f.png"
    const val SLENDER_MASTER = "aistudio/slender_master_60f_4x_fc99d6e0.png"
    const val CHIBI_MASTER = "aistudio/chibi_master_60f_4x_58a25265.png"

    const val CHAR_SHEET_W = BeastfolkSpriteEngine.SHEET_W
    const val CHAR_SHEET_H = BeastfolkSpriteEngine.SHEET_H
    const val CHAR_CELL_W = BeastfolkSpriteEngine.CELL_W
    const val CHAR_CELL_H = BeastfolkSpriteEngine.CELL_H
    const val CHAR_SHEET_COLS = BeastfolkSpriteEngine.SHEET_COLS
    const val CHAR_SHEET_ROWS = BeastfolkSpriteEngine.SHEET_ROWS

    private val CANONICAL_HEX_TO_LUT = mapOf(
        0x241708 to 12,
        0x854D0E to 24,
        0xCA8A04 to 36,
        0xFACC15 to 48,
        0x210B0E to 60,
        0x571B23 to 72,
        0x822733 to 84,
        0xAD3B49 to 96,
        0x18181B to 108,
        0x52525B to 120,
        0x8E8E99 to 132,
        0xD4D4D8 to 144,
        0xFEF3C7 to 168,
        0xF59E0B to 180,
        0xFFFBEB to 192,
        0xFDE68A to 204,
        0xFFFFFF to 216,
        0xFBBF24 to 228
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

    private fun isFurLut(lut: Int) = lut == 12 || lut == 24 || lut == 36 || lut == 48
    private fun isClothLut(lut: Int) = lut == 60 || lut == 72 || lut == 84 || lut == 96
    private fun isArmorLut(lut: Int) = lut == 108 || lut == 120 || lut == 132 || lut == 144
    private fun isFxLut(lut: Int) = lut == 192 || lut == 204 || lut == 228

    private fun remapShadeToFurLut(lut: Int): Int = when (lut) {
        12, 60, 108 -> 12
        24, 72, 120 -> 24
        36, 84, 132, 180 -> 36
        else -> 48
    }

    private fun loadLutBuffer(context: Context, assetPath: String): ByteArray? {
        if (lutBufferCache.containsKey(assetPath)) return lutBufferCache[assetPath]
        val bmp = loadBitmap(context, assetPath) ?: run {
            lutBufferCache[assetPath] = null
            return null
        }
        val total = CHAR_SHEET_W * CHAR_SHEET_H
        if (bmp.width != CHAR_SHEET_W || bmp.height != CHAR_SHEET_H) {
            lutBufferCache[assetPath] = null
            return null
        }
        val px = IntArray(total)
        bmp.getPixels(px, 0, CHAR_SHEET_W, 0, 0, CHAR_SHEET_W, CHAR_SHEET_H)
        val out = ByteArray(total)
        for (i in 0 until total) {
            val argb = px[i]
            if (((argb ushr 24) and 0xFF) >= 128) {
                out[i] = ((argb ushr 16) and 0xFF).toByte()
            }
        }
        lutBufferCache[assetPath] = out
        return out
    }

    /**
     * Exact port of web `decomposeMasterSheetToPartBuffers`: splits `heroic_master` or `slender_master`
     * into 10 clean Z-ordered per-slot indexed-LUT byte buffers so every part can mix freely with Chibi.
     */
    private fun getDecomposedMasterParts(
        context: Context,
        archetype: String
    ): Map<CharacterPartSlotId, ByteArray>? {
        decomposedMasterCache[archetype]?.let { return it }
        val masterPath = when (archetype) {
            "slender" -> SLENDER_MASTER
            "chibi" -> CHIBI_MASTER
            else -> HEROIC_MASTER
        }
        val bmp = loadBitmap(context, masterPath) ?: return null
        if (bmp.width != CHAR_SHEET_W || bmp.height != CHAR_SHEET_H) return null

        val total = CHAR_SHEET_W * CHAR_SHEET_H
        val src = IntArray(total)
        bmp.getPixels(src, 0, CHAR_SHEET_W, 0, 0, CHAR_SHEET_W, CHAR_SHEET_H)

        val parts = CharacterPartSlotId.entries.associateWith { ByteArray(total) }
        val cellLut = IntArray(CHAR_CELL_W * CHAR_CELL_H)

        for (row in 0 until CHAR_SHEET_ROWS) {
            val cellY0 = row * CHAR_CELL_H
            for (col in 0 until CHAR_SHEET_COLS) {
                val cellX0 = col * CHAR_CELL_W
                cellLut.fill(0)

                var hasPixels = false
                var eyeY = -1
                var eyeX = -1
                var topNonFxY = 999
                var feetY = -1
                var beltY = -1

                for (ly in 0 until CHAR_CELL_H) {
                    val sy = cellY0 + ly
                    val rowBase = sy * CHAR_SHEET_W
                    for (lx in 0 until CHAR_CELL_W) {
                        val argb = src[rowBase + cellX0 + lx]
                        if (((argb ushr 24) and 0xFF) < 128) continue
                        val rgb = argb and 0xFFFFFF
                        val lut = CANONICAL_HEX_TO_LUT[rgb] ?: continue
                        cellLut[ly * CHAR_CELL_W + lx] = lut
                        hasPixels = true

                        if (!isFxLut(lut)) {
                            if (ly < topNonFxY) topNonFxY = ly
                            if (ly > feetY) feetY = ly
                        }
                        if (lut == 216 && eyeY == -1) {
                            eyeY = ly
                            eyeX = lx
                        }
                        if (lut == 180 && ly > beltY) {
                            beltY = ly
                        }
                    }
                }

                if (!hasPixels) continue

                if (eyeY == -1) {
                    eyeY = min(CHAR_CELL_H - 36, topNonFxY + 12)
                    eyeX = 32
                }
                if (feetY == -1) feetY = 123
                if (beltY == -1) beltY = max(eyeY + 24, feetY - 52)

                val neckOffset = if (archetype == "slender") 8 else 12
                val neckY = min(beltY - 4, eyeY + neckOffset)

                var kneeY = max(beltY + 12, feetY - 36)
                var detectedArmorTop = -1
                var lyScan = min(CHAR_CELL_H - 1, feetY - 8)
                while (lyScan >= beltY + 6) {
                    var armorCount = 0
                    for (lx in 16 until 54) {
                        if (isArmorLut(cellLut[lyScan * CHAR_CELL_W + lx])) armorCount++
                    }
                    if (armorCount >= 8) {
                        detectedArmorTop = lyScan
                    } else if (detectedArmorTop != -1) {
                        break
                    }
                    lyScan--
                }
                if (detectedArmorTop != -1) kneeY = detectedArmorTop

                var torsoLeftX = 20
                var minTorsoCol = 999
                val yFrom = max(neckY + 4, beltY - 12).coerceIn(0, CHAR_CELL_H - 1)
                val yTo = min(kneeY - 2, beltY + 8).coerceIn(0, CHAR_CELL_H - 1)
                for (ly in yFrom..yTo) {
                    for (lx in 16 until 48) {
                        val l = cellLut[ly * CHAR_CELL_W + lx]
                        if (l == 180 || isArmorLut(l) || isFurLut(l)) {
                            if (lx < minTorsoCol) minTorsoCol = lx
                        }
                    }
                }
                if (minTorsoCol < 40) {
                    torsoLeftX = minTorsoCol.coerceIn(16, 22)
                }

                val cloakBuf = parts[CharacterPartSlotId.CLOAK_BACK]!!
                val tailBuf = parts[CharacterPartSlotId.TAIL]!!
                val bodyBuf = parts[CharacterPartSlotId.BODY_LIMBS]!!
                val headBuf = parts[CharacterPartSlotId.HEAD_SNOUT_EYE]!!
                val hornsBuf = parts[CharacterPartSlotId.HORNS_CREST]!!
                val greavesBuf = parts[CharacterPartSlotId.GREAVES_BOOTS]!!
                val torsoBuf = parts[CharacterPartSlotId.TORSO_KILT_COLLAR]!!
                val pauldronBuf = parts[CharacterPartSlotId.PAULDRON_BRACERS]!!
                val fxBuf = parts[CharacterPartSlotId.WEAPONS_OFFHAND_FX]!!

                for (ly in 0 until CHAR_CELL_H) {
                    val sy = cellY0 + ly
                    val rowOff = sy * CHAR_SHEET_W
                    for (lx in 0 until CHAR_CELL_W) {
                        val lut = cellLut[ly * CHAR_CELL_W + lx]
                        if (lut == 0) continue
                        val dst = rowOff + cellX0 + lx
                        val lutByte = lut.toByte()

                        if (isFxLut(lut)) {
                            fxBuf[dst] = lutByte
                            continue
                        }
                        if (ly <= eyeY - 3 && lx <= eyeX + 4 && (lut == 168 || isFurLut(lut))) {
                            hornsBuf[dst] = lutByte
                            continue
                        }
                        if (ly < neckY) {
                            if (isArmorLut(lut) || isClothLut(lut)) {
                                when {
                                    lx < torsoLeftX -> cloakBuf[dst] = lutByte
                                    isArmorLut(lut) -> pauldronBuf[dst] = lutByte
                                    else -> torsoBuf[dst] = lutByte
                                }
                                continue
                            }
                            headBuf[dst] = lutByte
                            continue
                        }
                        if (ly >= kneeY) {
                            if (isArmorLut(lut) || isClothLut(lut)) {
                                greavesBuf[dst] = lutByte
                                bodyBuf[dst] = remapShadeToFurLut(lut).toByte()
                            } else if (isFurLut(lut) || lut == 168) {
                                if (lx < torsoLeftX - 2 && ly < kneeY + 8) {
                                    tailBuf[dst] = lutByte
                                } else {
                                    bodyBuf[dst] = lutByte
                                }
                            }
                            continue
                        }
                        if (isClothLut(lut) && lx < torsoLeftX) {
                            cloakBuf[dst] = lutByte
                            continue
                        }
                        if (isFurLut(lut) && lx < torsoLeftX && ly >= beltY - 12) {
                            tailBuf[dst] = lutByte
                            continue
                        }
                        if (isArmorLut(lut)) {
                            pauldronBuf[dst] = lutByte
                            if (lx >= torsoLeftX) {
                                bodyBuf[dst] = remapShadeToFurLut(lut).toByte()
                            }
                            continue
                        }
                        if (isClothLut(lut) || lut == 180) {
                            torsoBuf[dst] = lutByte
                            bodyBuf[dst] = remapShadeToFurLut(lut).toByte()
                            continue
                        }
                        bodyBuf[dst] = lutByte
                    }
                }
            }
        }

        decomposedMasterCache[archetype] = parts
        return parts
    }

    private fun computeJointOffsetY(
        anchorGroup: PartAnchorGroup,
        srcArchetype: String,
        bodyArchetype: String,
        headArchetype: String
    ): Int {
        if (srcArchetype == "none") return 0
        val bodyJ = CharacterCatalog.ARCHETYPE_JOINTS[bodyArchetype] ?: return 0
        val headJ = CharacterCatalog.ARCHETYPE_JOINTS[headArchetype] ?: bodyJ
        val srcJ = CharacterCatalog.ARCHETYPE_JOINTS[srcArchetype] ?: return 0

        val rawDy = when (anchorGroup) {
            PartAnchorGroup.GROUND -> 0
            PartAnchorGroup.HIP -> bodyJ.hipY - srcJ.hipY
            PartAnchorGroup.WAIST -> bodyJ.waistY - srcJ.waistY
            PartAnchorGroup.SHOULDER, PartAnchorGroup.FX -> bodyJ.shoulderY - srcJ.shoulderY
            PartAnchorGroup.NECK -> bodyJ.neckY - srcJ.neckY
            PartAnchorGroup.CROWN -> (bodyJ.neckY - headJ.neckY) + (headJ.crownY - srcJ.crownY)
        }
        return (rawDy / 4f).roundToInt() * 4
    }

    private fun buildLutLookupTable(
        fur: PaletteRamp4,
        cloth: PaletteRamp4,
        armor: PaletteRamp4,
        fx: PaletteRamp4,
        trimOverrideArgb: Long?
    ): IntArray {
        val table = IntArray(256)
        val furLr = ((fur.lightHex ushr 16) and 0xFF).toInt()
        val furLg = ((fur.lightHex ushr 8) and 0xFF).toInt()
        val furLb = (fur.lightHex and 0xFF).toInt()
        val creamArgb = CharacterCatalog.rgbToArgbLong(
            (furLr * 0.35f + 254f * 0.65f).roundToInt().coerceIn(0, 255),
            (furLg * 0.35f + 243f * 0.65f).roundToInt().coerceIn(0, 255),
            (furLb * 0.35f + 199f * 0.65f).roundToInt().coerceIn(0, 255)
        ).toInt()
        val trimArgb = (trimOverrideArgb ?: 0xFFF59E0BL).toInt()

        val canonicalSlots = intArrayOf(12, 24, 36, 48, 60, 72, 84, 96, 108, 120, 132, 144, 168, 180, 192, 204, 216, 228)
        for (g in 1 until 256) {
            var bestSlot = 12
            var bestDist = 999
            for (s in canonicalSlots) {
                val d = abs(g - s)
                if (d < bestDist) {
                    bestDist = d
                    bestSlot = s
                }
            }
            table[g] = when (bestSlot) {
                12 -> fur.outlineHex.toInt()
                24 -> fur.darkHex.toInt()
                36 -> fur.midHex.toInt()
                48 -> fur.lightHex.toInt()
                60 -> cloth.outlineHex.toInt()
                72 -> cloth.darkHex.toInt()
                84 -> cloth.midHex.toInt()
                96 -> cloth.lightHex.toInt()
                108 -> armor.outlineHex.toInt()
                120 -> armor.darkHex.toInt()
                132 -> armor.midHex.toInt()
                144 -> armor.lightHex.toInt()
                168 -> creamArgb
                180 -> trimArgb
                192 -> fx.lightHex.toInt()
                204 -> fx.midHex.toInt()
                216 -> 0xFFFFFFFF.toInt()
                228 -> fx.darkHex.toInt()
                else -> fur.midHex.toInt()
            }
        }
        return table
    }

    /**
     * Full 10-Layer Native 32x48 Pixel-Art Beastfolk Explorer Sprite Compositor:
     * Mixes Heroic, Slender, and Chibi/Scout per-slot pieces with crisp 1px #14181F component outlines,
     * custom hex color ramps, and independent Head/Chest/Legs equipped armor geometry & material tinting.
     */
    fun getTintedCharacterSheet(
        context: Context,
        customization: CharacterCustomization,
        equippedArmor: EquippedArmorState? = null
    ): ImageBitmap? {
        val headDef = equippedArmor?.head?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
        val chestDef = equippedArmor?.chest?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
        val legsDef = equippedArmor?.legs?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }

        val armorKey = "${headDef?.id ?: "-"}|${chestDef?.id ?: "-"}|${legsDef?.id ?: "-"}"
        val partsKey = CharacterCatalog.CHARACTER_PART_SLOTS.joinToString(",") { slotSpec ->
            "${slotSpec.slot.key}:${customization.parts[slotSpec.slot.key] ?: "none"}"
        }
        val cacheKey = listOf(
            "beastfolk_v2",
            customization.furPaletteId, customization.customFurHex ?: "",
            customization.clothPaletteId, customization.customClothHex ?: "",
            customization.armorPaletteId, customization.customArmorHex ?: "",
            customization.fxPaletteId, customization.customFxHex ?: "",
            partsKey, armorKey
        ).joinToString("|")

        tintedCharSheetCache[cacheKey]?.let { return it }

        val imgBmp = BeastfolkSpriteEngine.buildTintedBeastfolkSheet(
            customization = customization,
            equippedArmor = equippedArmor
        )
        if (tintedCharSheetCache.size >= 16) {
            val oldestKey = tintedCharSheetCache.keys.firstOrNull()
            if (oldestKey != null) tintedCharSheetCache.remove(oldestKey)
        }
        tintedCharSheetCache[cacheKey] = imgBmp
        return imgBmp
    }

    fun DrawScope.drawCharacterFrame(
        sheet: ImageBitmap,
        animState: CharacterAnimationState,
        frameIndex: Int,
        footCenterX: Float,
        footBottomY: Float,
        drawWidthPx: Float,
        drawHeightPx: Float,
        facing: Int,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
        torsoLeanDeg: Float = 0f
    ) {
        val clampedFrame = ((frameIndex % animState.frames) + animState.frames) % animState.frames
        val srcX = clampedFrame * CHAR_CELL_W
        val srcY = animState.row * CHAR_CELL_H
        val footRatio = (BeastfolkSpriteEngine.FOOT_GROUND_Y + 1f) / CHAR_CELL_H.toFloat()
        val topY = footBottomY - drawHeightPx * footRatio
        val leftX = footCenterX - drawWidthPx * 0.5f
        val dirSign = if (facing == -1) -1f else 1f
        val pivot = Offset(footCenterX, footBottomY)

        withTransform({
            if (abs(torsoLeanDeg) > 0.05f) {
                rotate(degrees = torsoLeanDeg, pivot = pivot)
            }
            scale(scaleX = dirSign * scaleX, scaleY = scaleY, pivot = pivot)
        }) {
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
        if (item == null || w <= 0f || h <= 0f) return@Canvas

        // Dashed Modifier Aura Ring (matches web ItemIcon)
        if (modPrefix != null && modPrefix.id != "standard") {
            drawCircle(
                color = Color(modPrefix.colorHex).copy(alpha = 0.85f),
                radius = w * 0.46f,
                center = Offset(w * 0.5f, h * 0.5f),
                style = Stroke(
                    width = (w * 0.065f).coerceAtLeast(1.2f),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.13f, w * 0.08f))
                )
            )
        }

        val bucketCfg = item.bucketConfig
        val hasFluid = bucketCfg != null &&
            fluidPayload != null &&
            fluidPayload.amountPixels > 0 &&
            fluidPayload.fluidType != FluidType.NONE
        val fillRatio = if (hasFluid && bucketCfg != null && fluidPayload != null) {
            (fluidPayload.amountPixels.toFloat() / max(1, bucketCfg.maxFluidPixels)).coerceIn(0f, 1f)
        } else 0f

        // 1. Sprite-backed items (all 45 furniture/doors/platforms, 18 timber tools, 3 wooden buckets)
        if (sprite != null) {
            drawImage(
                image = sprite,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(sprite.width, sprite.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                filterQuality = FilterQuality.None
            )
            if (hasFluid && fluidPayload != null) {
                val barH = (h * 0.17f).coerceAtLeast(3.5f)
                val barX = w * 0.08f
                val barW = w * 0.84f
                val barY = h - barH
                drawRect(Color(0xFF24170F), Offset(barX, barY), Size(barW, barH))
                val innerW = (barW - 2f) * max(0.18f, fillRatio)
                drawRect(Color(fluidPayload.fluidType.surfaceColorHex), Offset(barX + 1f, barY + 1f), Size(innerW, (barH - 2f) * 0.55f))
                drawRect(Color(fluidPayload.fluidType.bodyColorHex), Offset(barX + 1f, barY + 1f + (barH - 2f) * 0.55f), Size(innerW, (barH - 2f) * 0.45f))
            }
            return@Canvas
        }

        // 2. Crisp 16x16 Pixel-Art Metal Buckets (Copper / Tempered Iron)
        if (item.category == ItemCategory.UTILITY_TOOL && item.utilityKind == UtilityToolKind.BUCKET && bucketCfg != null) {
            val u = w / 16f
            fun p(x: Int, y: Int, pw: Int, ph: Int, col: Color) {
                drawRect(col, Offset(x * u, y * u), Size(pw * u, ph * u))
            }
            val darkOutline = Color(0xFF24170F)
            val hoop = Color(bucketCfg.hoopColorHex)
            val staveDark = Color(bucketCfg.staveDarkHex)
            val staveMid = Color(bucketCfg.staveMidHex)
            val staveLight = Color(bucketCfg.staveLightHex)
            val rimHi = Color(bucketCfg.rimHighlightHex)

            // Forged arched carry bail
            p(5, 1, 6, 1, darkOutline); p(4, 2, 1, 1, darkOutline); p(11, 2, 1, 1, darkOutline)
            p(3, 3, 1, 2, darkOutline); p(12, 3, 1, 2, darkOutline)
            p(5, 2, 6, 1, hoop); p(4, 3, 1, 1, hoop); p(11, 3, 1, 1, hoop)

            // Outer silhouette outline
            p(2, 5, 12, 1, darkOutline); p(2, 6, 1, 4, darkOutline); p(13, 6, 1, 4, darkOutline)
            p(3, 10, 1, 4, darkOutline); p(12, 10, 1, 4, darkOutline); p(4, 14, 8, 1, darkOutline)

            // Interior cavity or live liquid meniscus
            p(3, 5, 10, 2, staveDark)
            if (hasFluid && fluidPayload != null) {
                p(4, 5, 8, 2, Color(fluidPayload.fluidType.bodyColorHex))
                p(4, 5, max(3, (8f * fillRatio).roundToInt()), 1, Color(fluidPayload.fluidType.surfaceColorHex))
                p(5, 5, 2, 1, Color(0xFFFFFDF7))
            } else {
                p(4, 5, 8, 2, darkOutline.copy(alpha = 0.72f))
            }

            // Rim + tapered forged metallic body
            p(3, 7, 10, 1, rimHi)
            p(3, 8, 10, 2, staveMid)
            p(4, 10, 8, 4, staveMid)
            p(4, 8, 2, 6, staveLight)
            p(5, 8, 1, 5, rimHi)
            p(10, 8, 2, 6, staveDark)
            p(12, 8, 1, 2, staveDark)

            // Dual metal hoops
            p(3, 8, 10, 1, hoop)
            p(4, 12, 8, 1, hoop)
            p(4, 8, 2, 1, rimHi.copy(alpha = 0.45f))
            p(5, 12, 2, 1, rimHi.copy(alpha = 0.35f))

            if (hasFluid && fluidPayload != null && fillRatio >= 0.75f) {
                p(9, 7, 2, 1, Color(fluidPayload.fluidType.surfaceColorHex))
            }
            return@Canvas
        }

        // 3. 24x24 Crisp Pixel-Art / Vector Icons matching ItemIcon_9fff379e.txt
        val u = w / 24f
        fun p24(x: Float, y: Float, pw: Float, ph: Float, col: Color) {
            drawRect(col, Offset(x * u, y * u), Size(pw * u, ph * u))
        }
        val col = Color(item.iconColorHex)
        val acc = Color(item.iconAccentHex)

        when (item.category) {
            ItemCategory.PICKAXE -> {
                drawLine(Color(0xFFA16207), Offset(4f * u, 20f * u), Offset(14f * u, 10f * u), strokeWidth = 2.6f * u, cap = StrokeCap.Round)
                val head = Path().apply {
                    moveTo(9f * u, 5f * u)
                    cubicTo(13f * u, 4f * u, 19f * u, 6f * u, 19f * u, 15f * u)
                    cubicTo(16f * u, 11f * u, 12f * u, 9f * u, 9f * u, 5f * u)
                    close()
                }
                drawPath(head, col)
                drawPath(head, acc, style = Stroke(width = 1.3f * u))
            }

            ItemCategory.AXE -> {
                drawLine(Color(0xFF78350F), Offset(5f * u, 19f * u), Offset(15f * u, 9f * u), strokeWidth = 2.6f * u, cap = StrokeCap.Round)
                val blade = Path().apply {
                    moveTo(11f * u, 5f * u)
                    lineTo(19f * u, 7f * u)
                    cubicTo(20f * u, 11f * u, 18f * u, 15f * u, 13f * u, 15f * u)
                    close()
                }
                drawPath(blade, col)
                drawPath(blade, acc, style = Stroke(width = 1.3f * u))
            }

            ItemCategory.SWORD -> {
                drawLine(Color(0xFF78350F), Offset(4f * u, 20f * u), Offset(9f * u, 15f * u), strokeWidth = 2.5f * u, cap = StrokeCap.Round)
                drawLine(acc, Offset(7f * u, 13f * u), Offset(11f * u, 17f * u), strokeWidth = 2.2f * u, cap = StrokeCap.Round)
                val blade = Path().apply {
                    moveTo(9f * u, 15f * u)
                    lineTo(19f * u, 4f * u)
                    lineTo(20f * u, 5f * u)
                    lineTo(11f * u, 17f * u)
                    close()
                }
                drawPath(blade, col)
                drawPath(blade, acc, style = Stroke(width = 1.1f * u))
            }

            ItemCategory.PIXEL_STACK -> {
                val coords = floatArrayOf(4f, 9.75f, 15.5f)
                for (ry in 0..2) {
                    for (rx in 0..2) {
                        val isPrimary = (rx + ry) % 2 == 0
                        p24(coords[rx], coords[ry], 4.5f, 4.5f, if (isPrimary) col else acc.copy(alpha = 0.85f))
                        if (isPrimary) {
                            drawRect(acc, Offset(coords[rx] * u, coords[ry] * u), Size(4.5f * u, 4.5f * u), style = Stroke(width = 0.7f * u))
                        }
                    }
                }
            }

            ItemCategory.WALL -> {
                p24(4f, 4f, 16f, 16f, col)
                drawRect(acc, Offset(4f * u, 4f * u), Size(16f * u, 16f * u), style = Stroke(width = 1.5f * u))
                drawLine(acc, Offset(4f * u, 12f * u), Offset(20f * u, 12f * u), strokeWidth = 1.2f * u)
                drawLine(acc, Offset(12f * u, 4f * u), Offset(12f * u, 12f * u), strokeWidth = 1.2f * u)
            }

            ItemCategory.STATION -> {
                p24(3f, 10f, 18f, 10f, col)
                drawRect(acc, Offset(3f * u, 10f * u), Size(18f * u, 10f * u), style = Stroke(width = 1.5f * u))
                val top = Path().apply {
                    moveTo(6f * u, 10f * u); lineTo(6f * u, 6f * u); lineTo(18f * u, 6f * u); lineTo(18f * u, 10f * u)
                }
                drawPath(top, acc, style = Stroke(width = 1.7f * u))
            }

            ItemCategory.ARMOR -> {
                val ink = Color(0xFF14181F)
                val darkCol = Color(
                    red = (col.red * 0.62f).coerceIn(0f, 1f),
                    green = (col.green * 0.60f).coerceIn(0f, 1f),
                    blue = (col.blue * 0.58f).coerceIn(0f, 1f),
                    alpha = 1f
                )
                val barkLenticel = Color(0xFF2E241E)
                val steelRivet = Color(0xFFCBD5E1)

                when (item.armorSlot) {
                    "head" -> {
                        when (item.woodSpecies) {
                            0 -> {
                                // Oak Bark Casque: rounded heartwood dome, vertical bark grooves, cheek flaps, emerald leaf crest
                                p24(10f, 2f, 4f, 3f, ink)
                                p24(5f, 5f, 14f, 12f, ink)
                                p24(4f, 10f, 3f, 8f, ink)
                                p24(17f, 10f, 3f, 8f, ink)
                                // Main oak dome
                                p24(6f, 6f, 12f, 7f, col)
                                p24(7f, 6f, 10f, 2f, acc)
                                // Cheek guards & open brow
                                p24(5f, 11f, 3f, 6f, col)
                                p24(16f, 11f, 3f, 6f, col)
                                p24(8f, 13f, 8f, 3f, ink) // visor opening
                                // Vertical bark grooves
                                p24(8f, 7f, 1f, 5f, darkCol)
                                p24(12f, 7f, 1f, 5f, darkCol)
                                p24(15f, 7f, 1f, 5f, darkCol)
                                // Emerald leaf crest on top
                                p24(11f, 3f, 2f, 3f, Color(0xFF22C55E))
                                p24(9f, 4f, 2f, 2f, Color(0xFF15803D))
                                p24(13f, 4f, 2f, 2f, Color(0xFF86EFAC))
                            }
                            1 -> {
                                // Birch Winged Visor: ivory crown, swept winged fins, dark horizontal lenticels, amber brow gem
                                p24(3f, 5f, 18f, 12f, ink)
                                p24(2f, 4f, 3f, 6f, ink)
                                p24(19f, 4f, 3f, 6f, ink)
                                // Pale ivory helm body
                                p24(6f, 6f, 12f, 6f, col)
                                p24(7f, 6f, 10f, 2f, acc)
                                // Swept winged side fins
                                p24(3f, 5f, 3f, 5f, acc)
                                p24(4f, 8f, 2f, 6f, col)
                                p24(18f, 5f, 3f, 5f, acc)
                                p24(18f, 8f, 2f, 6f, col)
                                // Open visor cutout
                                p24(7f, 12f, 10f, 4f, ink)
                                // Horizontal Birch lenticel marks
                                p24(7f, 8f, 3f, 1f, barkLenticel)
                                p24(14f, 9f, 3f, 1f, barkLenticel)
                                p24(9f, 10f, 2f, 1f, barkLenticel)
                                // Amber center gem
                                p24(11f, 9f, 2f, 3f, Color(0xFFD97706))
                                p24(11f, 9f, 1f, 1f, Color(0xFFFDE68A))
                            }
                            2 -> {
                                // Ironwood Ridge Helm: twin top horns, slate-grey casque, nasal guard, steel rivets
                                p24(5f, 2f, 3f, 4f, ink)
                                p24(16f, 2f, 3f, 4f, ink)
                                p24(5f, 5f, 14f, 14f, ink)
                                // Twin horn spikes
                                p24(6f, 3f, 2f, 3f, acc)
                                p24(16f, 3f, 2f, 3f, acc)
                                // Heavy slate dome & cheek plates
                                p24(6f, 6f, 12f, 6f, col)
                                p24(7f, 6f, 10f, 2f, acc)
                                p24(6f, 12f, 3f, 6f, darkCol)
                                p24(15f, 12f, 3f, 6f, darkCol)
                                // Central nasal bar & visor slits
                                p24(9f, 12f, 6f, 5f, ink)
                                p24(11f, 11f, 2f, 6f, acc)
                                // Frost-steel rivets
                                p24(7f, 8f, 1f, 1f, steelRivet)
                                p24(16f, 8f, 1f, 1f, steelRivet)
                                p24(7f, 15f, 1f, 1f, steelRivet)
                                p24(16f, 15f, 1f, 1f, steelRivet)
                            }
                            else -> {
                                // Metal Helm / Mythril Crown
                                p24(5f, 4f, 14f, 15f, ink)
                                p24(6f, 5f, 12f, 7f, col)
                                p24(7f, 5f, 10f, 2f, acc)
                                p24(6f, 12f, 3f, 6f, col)
                                p24(15f, 12f, 3f, 6f, col)
                                p24(9f, 12f, 6f, 5f, ink)
                                p24(8f, 10f, 8f, 2f, acc)
                            }
                        }
                    }

                    "legs" -> {
                        // Pair of sculpted Greaves (left & right leg guards)
                        p24(4f, 4f, 7f, 16f, ink)
                        p24(13f, 4f, 7f, 16f, ink)
                        p24(3f, 16f, 8f, 4f, ink)
                        p24(13f, 16f, 8f, 4f, ink)
                        // Main greave shafts & boot toes
                        p24(5f, 5f, 5f, 11f, col)
                        p24(14f, 5f, 5f, 11f, col)
                        p24(4f, 17f, 6f, 2f, darkCol)
                        p24(14f, 17f, 6f, 2f, darkCol)

                        when (item.woodSpecies) {
                            0 -> {
                                // Oak Greaves: vertical bark slats + emerald leaf knee trim
                                p24(5f, 5f, 5f, 2f, Color(0xFF22C55E))
                                p24(14f, 5f, 5f, 2f, Color(0xFF22C55E))
                                p24(6f, 5f, 2f, 1f, Color(0xFF86EFAC))
                                p24(15f, 5f, 2f, 1f, Color(0xFF86EFAC))
                                p24(7f, 7f, 1f, 9f, darkCol)
                                p24(16f, 7f, 1f, 9f, darkCol)
                            }
                            1 -> {
                                // Birch Greaves: pale ivory cuffs + dark horizontal lenticel stripes + amber knee stud
                                p24(5f, 5f, 5f, 2f, acc)
                                p24(14f, 5f, 5f, 2f, acc)
                                p24(6f, 6f, 2f, 1f, Color(0xFFD97706))
                                p24(15f, 6f, 2f, 1f, Color(0xFFD97706))
                                p24(5f, 9f, 4f, 1f, barkLenticel)
                                p24(15f, 10f, 4f, 1f, barkLenticel)
                                p24(6f, 13f, 3f, 1f, barkLenticel)
                                p24(14f, 13f, 3f, 1f, barkLenticel)
                            }
                            2 -> {
                                // Ironwood Greaves: angular knee poleyn spurs + frost-steel rivets
                                p24(4f, 5f, 6f, 3f, acc)
                                p24(14f, 5f, 6f, 3f, acc)
                                p24(6f, 9f, 1f, 1f, steelRivet)
                                p24(17f, 9f, 1f, 1f, steelRivet)
                                p24(6f, 14f, 1f, 1f, steelRivet)
                                p24(17f, 14f, 1f, 1f, steelRivet)
                            }
                            else -> {
                                // Metal / Infernal Greaves
                                p24(5f, 5f, 5f, 2f, acc)
                                p24(14f, 5f, 5f, 2f, acc)
                                p24(5f, 11f, 5f, 1f, acc)
                                p24(14f, 11f, 5f, 1f, acc)
                            }
                        }
                    }

                    else -> {
                        // Chestplate / Cuirass ("chest")
                        p24(3f, 4f, 18f, 8f, ink)
                        p24(5f, 11f, 14f, 9f, ink)
                        // Shoulder pauldrons & chest torso
                        p24(4f, 5f, 4f, 6f, acc)
                        p24(16f, 5f, 4f, 6f, acc)
                        p24(6f, 6f, 12f, 13f, col)
                        // Neckline scoop
                        p24(9f, 4f, 6f, 3f, ink)
                        // Belt band
                        p24(6f, 16f, 12f, 2f, darkCol)

                        when (item.woodSpecies) {
                            0 -> {
                                // Oak Cuirass: vertical heartwood bark slats + emerald leaf chest emblem
                                p24(8f, 8f, 1f, 8f, darkCol)
                                p24(11f, 8f, 1f, 8f, darkCol)
                                p24(15f, 8f, 1f, 8f, darkCol)
                                p24(4f, 5f, 3f, 2f, Color(0xFF22C55E))
                                p24(17f, 5f, 3f, 2f, Color(0xFF22C55E))
                                p24(10f, 15f, 4f, 3f, Color(0xFF22C55E))
                                p24(11f, 16f, 2f, 1f, Color(0xFF86EFAC))
                            }
                            1 -> {
                                // Birch Cuirass: horizontal lamellar bands, dark bark lenticels, winged shoulders, amber buckle
                                p24(3f, 4f, 3f, 2f, acc)
                                p24(18f, 4f, 3f, 2f, acc)
                                p24(6f, 9f, 12f, 1f, barkLenticel)
                                p24(6f, 13f, 12f, 1f, barkLenticel)
                                p24(7f, 7f, 3f, 1f, barkLenticel)
                                p24(14f, 11f, 3f, 1f, barkLenticel)
                                p24(10f, 16f, 4f, 2f, Color(0xFFD97706))
                                p24(11f, 16f, 2f, 1f, Color(0xFFFDE68A))
                            }
                            2 -> {
                                // Ironwood Cuirass: spiked pauldrons, heavy center ridge, frost-steel rivets
                                p24(3f, 3f, 2f, 3f, acc)
                                p24(19f, 3f, 2f, 3f, acc)
                                p24(11f, 7f, 2f, 9f, acc)
                                p24(7f, 8f, 1f, 1f, steelRivet)
                                p24(16f, 8f, 1f, 1f, steelRivet)
                                p24(7f, 14f, 1f, 1f, steelRivet)
                                p24(16f, 14f, 1f, 1f, steelRivet)
                                p24(10f, 16f, 4f, 2f, steelRivet)
                            }
                            else -> {
                                // Metal Cuirass (Iron / Cobalt Aegis)
                                p24(7f, 7f, 10f, 2f, acc)
                                p24(11f, 8f, 2f, 8f, acc)
                                p24(10f, 16f, 4f, 2f, acc)
                            }
                        }
                    }
                }
            }

            ItemCategory.TREE_SEED -> {
                val stemCol = when (item.woodSpecies) {
                    1 -> Color(0xFFD6C7AE)
                    2 -> Color(0xFF475569)
                    else -> Color(0xFF78350F)
                }
                drawLine(stemCol, Offset(12f * u, 19f * u), Offset(12f * u, 11f * u), strokeWidth = 2.2f * u, cap = StrokeCap.Round)
                drawCircle(col, 3.6f * u, Offset(9.2f * u, 9.5f * u))
                drawCircle(col, 3.6f * u, Offset(14.8f * u, 7.5f * u))
                drawCircle(acc, 2.2f * u, Offset(12f * u, 19.5f * u))
            }

            ItemCategory.CONSUMABLE -> {
                when (item.id) {
                    "frontier_carp", "golden_perch" -> {
                        val ink = Color(0xFF24170F)
                        p24(8f, 6f, 9f, 2f, ink); p24(6f, 8f, 13f, 8f, ink); p24(3f, 7f, 3f, 10f, ink); p24(8f, 16f, 9f, 2f, ink)
                        p24(4f, 8f, 2f, 3f, acc); p24(4f, 13f, 2f, 3f, col); p24(6f, 10f, 2f, 4f, col)
                        p24(8f, 8f, 9f, 4f, acc); p24(8f, 12f, 9f, 4f, col); p24(17f, 10f, 2f, 4f, col)
                        p24(15f, 10f, 2f, 2f, ink); p24(15f, 10f, 1f, 1f, Color(0xFFF7EEDB))
                    }
                    "wild_berry" -> {
                        p24(9f, 3f, 6f, 2f, Color(0xFF16301B)); p24(7f, 5f, 4f, 2f, Color(0xFF22C55E))
                        p24(13f, 5f, 4f, 2f, Color(0xFF15803D)); p24(11f, 4f, 2f, 3f, Color(0xFF16301B))
                        val darkRuby = Color(0xFF6B102A)
                        p24(5f, 8f, 6f, 6f, darkRuby); p24(13f, 8f, 6f, 6f, darkRuby); p24(9f, 12f, 6f, 7f, darkRuby)
                        p24(6f, 9f, 4f, 4f, col); p24(14f, 9f, 4f, 4f, Color(0xFFBE123C)); p24(10f, 13f, 4f, 5f, col)
                        p24(7f, 9f, 2f, 2f, acc); p24(15f, 10f, 1f, 2f, acc); p24(11f, 14f, 2f, 2f, Color(0xFFFFF9E6))
                    }
                    else -> {
                        // Cactus Fruit (Prickly Pear)
                        val darkRuby = Color(0xFF6B102A)
                        p24(7f, 4f, 10f, 2f, darkRuby); p24(5f, 6f, 14f, 10f, darkRuby)
                        p24(7f, 16f, 10f, 3f, darkRuby); p24(9f, 19f, 6f, 2f, Color(0xFF17331E))
                        p24(7f, 6f, 10f, 10f, col); p24(8f, 5f, 8f, 2f, col); p24(8f, 15f, 8f, 3f, Color(0xFFBE123C))
                        p24(8f, 7f, 3f, 4f, acc); p24(13f, 9f, 2f, 2f, Color(0xFFFFF9E6))
                        p24(10f, 13f, 2f, 2f, Color(0xFFFFF9E6)); p24(10f, 18f, 4f, 2f, Color(0xFF3A7840))
                    }
                }
            }

            ItemCategory.MATERIAL -> {
                val ink = Color(0xFF14181F)
                p24(6f, 3f, 12f, 2f, ink); p24(4f, 5f, 16f, 13f, ink); p24(6f, 18f, 12f, 2f, ink)
                when (item.id) {
                    "gelatinous_core" -> {
                        p24(6f, 5f, 12f, 12f, col); p24(5f, 7f, 14f, 9f, col)
                        p24(7f, 6f, 4f, 3f, acc); p24(8f, 7f, 2f, 2f, Color(0xFFFFFDF7)); p24(10f, 10f, 5f, 5f, Color(0xFF15803D))
                    }
                    "chitin_husk" -> {
                        p24(6f, 5f, 12f, 12f, col); p24(7f, 6f, 10f, 2f, acc)
                        p24(7f, 10f, 10f, 2f, Color(0xFF3F6212)); p24(7f, 14f, 10f, 2f, Color(0xFF3F6212)); p24(8f, 7f, 3f, 2f, Color(0xFFFFFDF7))
                    }
                    "venom_stinger" -> {
                        p24(7f, 5f, 10f, 9f, col); p24(9f, 14f, 6f, 4f, Color(0xFF92400E))
                        p24(14f, 5f, 3f, 4f, acc); p24(8f, 7f, 4f, 3f, acc); p24(15f, 5f, 2f, 2f, Color(0xFF84CC16))
                    }
                    "shadow_essence" -> {
                        p24(6f, 5f, 12f, 12f, Color(0xFF3B0764)); p24(7f, 6f, 10f, 10f, col)
                        p24(9f, 7f, 6f, 7f, acc); p24(10f, 9f, 3f, 3f, Color(0xFFFFFDF7))
                    }
                    "echo_wing" -> {
                        p24(5f, 6f, 14f, 10f, col); p24(6f, 6f, 12f, 3f, acc)
                        p24(7f, 9f, 2f, 6f, Color(0xFF1E293B)); p24(11f, 9f, 2f, 6f, Color(0xFF1E293B)); p24(15f, 9f, 2f, 6f, Color(0xFF1E293B))
                    }
                    "resonant_geode" -> {
                        p24(6f, 5f, 12f, 12f, Color(0xFF581C87)); p24(7f, 6f, 10f, 10f, col)
                        p24(8f, 7f, 6f, 6f, acc); p24(9f, 8f, 3f, 3f, Color(0xFFFFFDF7))
                    }
                    "bioluminescent_gland" -> {
                        p24(6f, 5f, 12f, 12f, Color(0xFF065F46)); p24(7f, 6f, 10f, 10f, col)
                        p24(8f, 7f, 5f, 5f, acc); p24(13f, 12f, 3f, 3f, acc); p24(9f, 8f, 2f, 2f, Color(0xFFFFFDF7))
                    }
                    "infernal_cinder_heart" -> {
                        p24(6f, 5f, 12f, 12f, Color(0xFF7F1D1D)); p24(7f, 6f, 10f, 10f, col)
                        p24(8f, 7f, 8f, 6f, Color(0xFFF97316)); p24(9f, 8f, 5f, 4f, acc); p24(10f, 9f, 2f, 2f, Color(0xFFFFFDF7))
                    }
                    else -> {
                        p24(6f, 5f, 12f, 12f, col); p24(8f, 7f, 6f, 6f, acc)
                    }
                }
            }

            else -> {
                p24(5f, 5f, 14f, 14f, col)
                p24(7f, 8f, 10f, 8f, acc)
            }
        }
    }
}
