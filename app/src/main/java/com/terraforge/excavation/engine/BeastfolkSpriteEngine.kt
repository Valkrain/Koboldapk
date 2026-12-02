package com.terraforge.excavation.engine

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.terraforge.excavation.data.CharacterCatalog
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.model.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Native 32x48 pixel-art Anthropomorphic Beastfolk Explorer Sprite & Equipment Composer.
 *
 * Designed specifically for 2.5-tile heroic proportions (`32x48` native cell grid -> `26.7x40.0` world units)
 * so every anatomical feature (forward beastfolk muzzle/snout, nose tip, bright eye + brow, articulated ears,
 * horns/crest, counter-balancing tail, belted tunic/kilt, pauldrons, greaves) and equipped armor piece
 * is separated by a crisp 1px `#14181F` outline and never blurs or smudges into a blob.
 */
object BeastfolkSpriteEngine {
    const val CELL_W = 32
    const val CELL_H = 48
    const val SHEET_COLS = 12
    const val SHEET_ROWS = 7
    const val SHEET_W = CELL_W * SHEET_COLS // 384
    const val SHEET_H = CELL_H * SHEET_ROWS // 336
    const val FOOT_GROUND_Y = 45

    private const val INK_OUTLINE = 0xFF14181F.toInt()
    private const val EYE_SCLERA = 0xFFFFFDF7.toInt()
    private const val EYE_GOLD_IRIS = 0xFFFBBF24.toInt()
    private const val NOSE_TIP_DARK = 0xFF1E1410.toInt()

    private val heldItemBitmapCache = linkedMapOf<String, ImageBitmap>()

    data class FrameSocketPose(
        val bodyBobY: Int,
        val headBobY: Int,
        val torsoLeanX: Int,
        val leftFootDx: Int,
        val leftFootDy: Int,
        val rightFootDx: Int,
        val rightFootDy: Int,
        val backHandDx: Int,
        val backHandDy: Int,
        val frontHandX: Int,
        val frontHandY: Int,
        val tailTipDy: Int,
        val cloakBillowDx: Int,
        val earFlickDy: Int,
        val isCrouch: Boolean = false
    )

    data class HandSocketWorldOffset(
        val shoulderNormX: Float,
        val shoulderNormY: Float,
        val handNormX: Float,
        val handNormY: Float,
        val backPackNormX: Float,
        val backPackNormY: Float,
        val hipHolsterNormX: Float,
        val hipHolsterNormY: Float
    )

    fun resolveFramePose(animState: CharacterAnimationState, frameIndex: Int): FrameSocketPose {
        val f = ((frameIndex % animState.frames) + animState.frames) % animState.frames
        return when (animState) {
            CharacterAnimationState.IDLE -> {
                val bob = if (f in 2..5) 1 else 0
                val headBob = if (f in 3..6) 1 else 0
                val tailWave = when (f) { 1, 2 -> -1; 5, 6 -> 1; else -> 0 }
                val earFlick = if (f == 4) 1 else 0
                FrameSocketPose(
                    bodyBobY = bob,
                    headBobY = headBob,
                    torsoLeanX = 0,
                    leftFootDx = -2, leftFootDy = 0,
                    rightFootDx = 3, rightFootDy = 0,
                    backHandDx = 4, backHandDy = bob,
                    frontHandX = 20, frontHandY = 27 + bob,
                    tailTipDy = tailWave,
                    cloakBillowDx = if (f in 3..5) -1 else 0,
                    earFlickDy = earFlick
                )
            }

            CharacterAnimationState.WALK -> {
                val phase = (f.toFloat() / 12f) * (2f * PI.toFloat())
                val stride = (sin(phase) * 4.2f).roundToInt()
                val liftL = max(0f, -cos(phase) * 2.2f).roundToInt()
                val liftR = max(0f, cos(phase) * 2.2f).roundToInt()
                val bob = if (abs(stride) <= 1) -1 else 0
                val armSwing = (-sin(phase) * 3.0f).roundToInt()
                FrameSocketPose(
                    bodyBobY = bob,
                    headBobY = bob,
                    torsoLeanX = 1,
                    leftFootDx = -1 - stride, leftFootDy = -liftL,
                    rightFootDx = 2 + stride, rightFootDy = -liftR,
                    backHandDx = 3 - armSwing, backHandDy = bob,
                    frontHandX = 20 + (armSwing / 2), frontHandY = 27 + bob - abs(armSwing) / 3,
                    tailTipDy = (cos(phase) * 1.6f).roundToInt(),
                    cloakBillowDx = -1 - (abs(stride) / 2),
                    earFlickDy = if (bob < 0) 1 else 0
                )
            }

            CharacterAnimationState.SLASH -> {
                when (f) {
                    0 -> FrameSocketPose(0, 0, -1, -3, 0, 2, 0, 3, -1, 15, 22, 1, 0, 0)
                    1 -> FrameSocketPose(-1, -1, -1, -3, 0, 2, 0, 2, -2, 14, 19, 2, -1, -1)
                    2 -> FrameSocketPose(0, 0, 1, -3, 0, 4, 0, 1, 0, 22, 22, -1, -2, 0)
                    3 -> FrameSocketPose(1, 1, 2, -4, 0, 5, 0, 0, 1, 25, 26, -2, -2, 1)
                    4 -> FrameSocketPose(1, 1, 2, -4, 0, 5, 0, 0, 1, 24, 29, -2, -2, 1)
                    5 -> FrameSocketPose(1, 0, 1, -3, 0, 4, 0, 1, 1, 22, 29, -1, -1, 0)
                    6 -> FrameSocketPose(0, 0, 1, -2, 0, 3, 0, 2, 0, 21, 28, 0, -1, 0)
                    else -> FrameSocketPose(0, 0, 0, -2, 0, 3, 0, 3, 0, 20, 27, 0, 0, 0)
                }
            }

            CharacterAnimationState.JUMP -> {
                when (f) {
                    0, 1 -> FrameSocketPose(-1, -1, 1, -2, -2, 2, -3, 4, -2, 21, 24, 2, -1, -1)
                    2, 3 -> FrameSocketPose(-2, -2, 0, -3, -3, 3, -2, 5, -3, 21, 23, 0, -2, 0)
                    4, 5 -> FrameSocketPose(-1, -1, 0, -2, -1, 3, -2, 5, -3, 21, 24, -2, -2, 1)
                    6 -> FrameSocketPose(0, 0, 1, -2, 0, 3, -1, 4, -1, 20, 26, -2, -1, 1)
                    else -> FrameSocketPose(2, 2, 1, -3, 0, 4, 0, 3, 2, 21, 29, 1, -1, 1)
                }
            }

            CharacterAnimationState.CROUCH -> {
                val breathe = if (f in 3..6) 1 else 0
                FrameSocketPose(
                    bodyBobY = 4,
                    headBobY = 4 + breathe,
                    torsoLeanX = 2,
                    leftFootDx = -3, leftFootDy = 0,
                    rightFootDx = 4, rightFootDy = 0,
                    backHandDx = 4, backHandDy = 3,
                    frontHandX = 21, frontHandY = 30,
                    tailTipDy = 1 + breathe,
                    cloakBillowDx = -1,
                    earFlickDy = 1,
                    isCrouch = true
                )
            }

            CharacterAnimationState.DASH -> {
                val phase = (f.toFloat() / 8f) * (2f * PI.toFloat())
                val stride = (sin(phase) * 5.2f).roundToInt()
                val liftL = max(0f, -cos(phase) * 3.0f).roundToInt()
                val liftR = max(0f, cos(phase) * 3.0f).roundToInt()
                val bob = if (f % 4 == 1) -1 else 1
                FrameSocketPose(
                    bodyBobY = bob,
                    headBobY = bob,
                    torsoLeanX = 2,
                    leftFootDx = -1 - stride, leftFootDy = -liftL,
                    rightFootDx = 3 + stride, rightFootDy = -liftR,
                    backHandDx = 4 - (stride / 2), backHandDy = bob,
                    frontHandX = 22 + (stride / 3), frontHandY = 27 + bob,
                    tailTipDy = -1 + (cos(phase).roundToInt()),
                    cloakBillowDx = -3,
                    earFlickDy = 1
                )
            }

            CharacterAnimationState.HIT_DEFEAT -> {
                val recoil = when (f) { 0, 1 -> -2; 2, 3 -> -1; else -> 0 }
                FrameSocketPose(
                    bodyBobY = if (f in 1..4) 1 else 0,
                    headBobY = if (f in 0..3) -1 else 0,
                    torsoLeanX = recoil,
                    leftFootDx = -3, leftFootDy = 0,
                    rightFootDx = 2, rightFootDy = if (f in 0..2) -1 else 0,
                    backHandDx = 2, backHandDy = -2,
                    frontHandX = 18 + recoil, frontHandY = 25,
                    tailTipDy = -2,
                    cloakBillowDx = 1,
                    earFlickDy = 1
                )
            }
        }
    }

    fun getHandSocketWorldOffset(animState: CharacterAnimationState, frameIndex: Int): HandSocketWorldOffset {
        val pose = resolveFramePose(animState, frameIndex)
        val centerCellX = 16f
        val groundCellY = FOOT_GROUND_Y.toFloat()
        val shoulderCellX = 16f + pose.torsoLeanX
        val shoulderCellY = 22f + pose.bodyBobY
        val packCellX = 10f + pose.torsoLeanX
        val packCellY = 22f + pose.bodyBobY
        val hipCellX = 13f + pose.torsoLeanX
        val hipCellY = 30f + pose.bodyBobY

        return HandSocketWorldOffset(
            shoulderNormX = (shoulderCellX - centerCellX) / CELL_W.toFloat(),
            shoulderNormY = (shoulderCellY - groundCellY) / CELL_H.toFloat(),
            handNormX = (pose.frontHandX.toFloat() - centerCellX) / CELL_W.toFloat(),
            handNormY = (pose.frontHandY.toFloat() - groundCellY) / CELL_H.toFloat(),
            backPackNormX = (packCellX - centerCellX) / CELL_W.toFloat(),
            backPackNormY = (packCellY - groundCellY) / CELL_H.toFloat(),
            hipHolsterNormX = (hipCellX - centerCellX) / CELL_W.toFloat(),
            hipHolsterNormY = (hipCellY - groundCellY) / CELL_H.toFloat()
        )
    }

    /**
     * Synthesizes a complete 384x336 (12x7 cells of 32x48) Beastfolk Explorer sprite sheet with
     * distinct per-part 1px `#14181F` outlines so every customization piece and equipped armor
     * tier reads clearly at any zoom level.
     */
    fun buildTintedBeastfolkSheet(
        customization: CharacterCustomization,
        equippedArmor: EquippedArmorState?
    ): ImageBitmap {
        val headDef = equippedArmor?.head?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
        val chestDef = equippedArmor?.chest?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
        val legsDef = equippedArmor?.legs?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }

        val palettes = CharacterCatalog.resolveCharacterPalettes(customization)
        val furRamp = palettes.fur
        val clothRamp = palettes.cloth
        val baseArmorRamp = palettes.armor
        val fxRamp = palettes.fx

        val headArmorRamp = headDef?.let { CharacterCatalog.deriveArmorMaterialRamp(it.iconColorHex, it.iconAccentHex) } ?: baseArmorRamp
        val chestArmorRamp = chestDef?.let { CharacterCatalog.deriveArmorMaterialRamp(it.iconColorHex, it.iconAccentHex) } ?: baseArmorRamp
        val legsArmorRamp = legsDef?.let { CharacterCatalog.deriveArmorMaterialRamp(it.iconColorHex, it.iconAccentHex) } ?: baseArmorRamp

        val hasEquippedHelm = headDef != null
        val hasEquippedChest = chestDef != null
        val hasEquippedLegs = legsDef != null

        // Derive warm cream underbelly/inner-ear/muzzle highlight from fur lightHex
        val furLr = ((furRamp.lightHex ushr 16) and 0xFF).toInt()
        val furLg = ((furRamp.lightHex ushr 8) and 0xFF).toInt()
        val furLb = (furRamp.lightHex and 0xFF).toInt()
        val creamMuzzleArgb = CharacterCatalog.rgbToArgbLong(
            (furLr * 0.35f + 254f * 0.65f).roundToInt().coerceIn(0, 255),
            (furLg * 0.35f + 243f * 0.65f).roundToInt().coerceIn(0, 255),
            (furLb * 0.35f + 199f * 0.65f).roundToInt().coerceIn(0, 255)
        ).toInt()

        val trimBeltArgb = (chestDef?.iconAccentHex ?: headDef?.iconAccentHex ?: 0xFFF59E0BL).toInt()

        val cloakVar = customization.parts["cloak_back"] ?: "heroic_cloak"
        val tailVar = customization.parts["tail"] ?: "heroic_tail"
        val bodyVar = customization.parts["body_limbs"] ?: "heroic_body"
        val headVar = customization.parts["head_snout_eye"] ?: "heroic_head"
        val hornsVar = customization.parts["horns_crest"] ?: "heroic_horns"
        val markingsVar = customization.parts["markings_scars"] ?: "none"
        val greavesVar = customization.parts["greaves_boots"] ?: "heroic_greaves"
        val torsoVar = customization.parts["torso_kilt_collar"] ?: "heroic_torso"
        val pauldronVar = customization.parts["pauldron_bracers"] ?: "heroic_pauldron"
        val fxVar = customization.parts["weapons_offhand_fx"] ?: "heroic_fx"

        val sheetPixels = IntArray(SHEET_W * SHEET_H)
        val layerBuf = IntArray(CELL_W * CELL_H)
        val cellBuf = IntArray(CELL_W * CELL_H)

        for (anim in CharacterAnimationState.entries) {
            val row = anim.row
            for (col in 0 until anim.frames) {
                val pose = resolveFramePose(anim, col)
                cellBuf.fill(0)

                // Helper to clear layerBuf, draw interior pixels, auto-outline with 1px #14181F, and composite onto cellBuf
                fun stampOutlinedPart(drawInterior: (setPx: (Int, Int, Int) -> Unit) -> Unit) {
                    layerBuf.fill(0)
                    drawInterior { lx, ly, argb ->
                        if (lx in 0 until CELL_W && ly in 0 until CELL_H && argb != 0) {
                            layerBuf[ly * CELL_W + lx] = (0xFF shl 24) or (argb and 0x00FFFFFF)
                        }
                    }
                    // Stamp 4-neighbor 1px dark #14181F outline around all filled pixels of this part
                    for (ly in 0 until CELL_H) {
                        val rOff = ly * CELL_W
                        for (lx in 0 until CELL_W) {
                            val c = layerBuf[rOff + lx]
                            if (c != 0) continue
                            val touchesInterior =
                                (lx > 0 && layerBuf[rOff + lx - 1] != 0) ||
                                    (lx < CELL_W - 1 && layerBuf[rOff + lx + 1] != 0) ||
                                    (ly > 0 && layerBuf[(ly - 1) * CELL_W + lx] != 0) ||
                                    (ly < CELL_H - 1 && layerBuf[(ly + 1) * CELL_W + lx] != 0)
                            if (touchesInterior) {
                                cellBuf[rOff + lx] = INK_OUTLINE
                            }
                        }
                    }
                    // Copy interior pixels over cellBuf
                    for (i in 0 until (CELL_W * CELL_H)) {
                        val c = layerBuf[i]
                        if (c != 0) cellBuf[i] = c
                    }
                }

                fun fillRect(setPx: (Int, Int, Int) -> Unit, x0: Int, y0: Int, w: Int, h: Int, argb: Int) {
                    for (dy in 0 until h) {
                        for (dx in 0 until w) {
                            setPx(x0 + dx, y0 + dy, argb)
                        }
                    }
                }

                val isUrsaBody = bodyVar == "ursa_body"
                val isSlenderBody = bodyVar.startsWith("slender")
                val isChibiBody = bodyVar.startsWith("chibi")

                val torsoW = when {
                    isUrsaBody -> 11
                    isSlenderBody -> 7
                    isChibiBody -> 8
                    else -> 9
                }
                val torsoX = (if (isUrsaBody) 11 else if (isSlenderBody) 13 else 12) + pose.torsoLeanX
                val torsoY = (if (isChibiBody) 22 else if (isSlenderBody) 19 else 20) + pose.bodyBobY
                val torsoH = when {
                    isChibiBody -> if (pose.isCrouch) 8 else 10
                    isUrsaBody -> if (pose.isCrouch) 11 else 13
                    else -> if (pose.isCrouch) 10 else 12
                }
                val hipY = torsoY + torsoH - 2
                val limbThickness = when {
                    isUrsaBody -> 4
                    isSlenderBody -> 2
                    else -> 3
                }

                // -----------------------------------------------------------------
                // LAYER 1: Cloak Back / Scarf / Poncho / Wing Cape / Pack (Z = 1)
                // -----------------------------------------------------------------
                if (cloakVar != "none") {
                    stampOutlinedPart { setPx ->
                        val cDark = clothRamp.darkHex.toInt()
                        val cMid = clothRamp.midHex.toInt()
                        val cLight = clothRamp.lightHex.toInt()
                        val billow = pose.cloakBillowDx

                        when {
                            cloakVar == "drake_wings" -> {
                                // Draconic Wing Cape: shoulder wing-thumb claw, dark bone struts, scalloped membrane
                                val wingX = torsoX - 1
                                val wingY = torsoY + 1
                                // Upward thumb claw at wing joint
                                fillRect(setPx, wingX - 2, wingY - 3, 2, 3, baseArmorRamp.lightHex.toInt())
                                // Upper primary wing strut extending back
                                for (i in 0..8) {
                                    val wx = (wingX - i + (billow / 2)).coerceAtLeast(2)
                                    val wy = wingY - 1 + (i / 3)
                                    fillRect(setPx, wx, wy, 2, 2, furRamp.darkHex.toInt())
                                    // Scalloped wing membrane hanging below the strut
                                    val memH = (9 - (i / 2)).coerceAtLeast(3)
                                    for (my in 1..memH) {
                                        val mCol = if (i % 3 == 0) furRamp.darkHex.toInt() else if (my == memH) cLight else cMid
                                        setPx(wx, wy + my, mCol)
                                    }
                                }
                            }

                            cloakVar == "expedition_pack" -> {
                                // Heavy Leather Explorer Pack + Top Bedroll + Glowing Hanging Miner's Lantern
                                val packX = torsoX - 5
                                val packY = torsoY + 1
                                // Top rolled bedroll
                                fillRect(setPx, packX, packY - 2, 6, 3, cMid)
                                fillRect(setPx, packX + 1, packY - 2, 4, 1, cLight)
                                setPx(packX + 2, packY - 1, trimBeltArgb)
                                setPx(packX + 4, packY - 1, trimBeltArgb)
                                // Main rucksack body
                                fillRect(setPx, packX, packY + 1, 6, 9, furRamp.darkHex.toInt())
                                fillRect(setPx, packX + 1, packY + 1, 4, 8, cDark)
                                // Brass buckle & flap
                                fillRect(setPx, packX, packY + 1, 5, 3, cMid)
                                fillRect(setPx, packX + 1, packY + 4, 2, 2, trimBeltArgb)
                                // Hanging glowing FX lantern on rear hook
                                val lanX = (packX - 2 + (billow / 2)).coerceAtLeast(2)
                                val lanY = packY + 5
                                setPx(lanX + 1, lanY - 1, baseArmorRamp.lightHex.toInt())
                                fillRect(setPx, lanX, lanY, 2, 3, fxRamp.midHex.toInt())
                                setPx(lanX, lanY + 1, fxRamp.lightHex.toInt())
                            }

                            cloakVar.startsWith("slender") -> {
                                // Twin Ranger Scarf: high wrapped neck cowl + TWO distinct billowing swallowtail streamers
                                fillRect(setPx, torsoX - 1, torsoY - 1, torsoW + 1, 3, cLight)
                                // Upper scarf streamer
                                for (i in 0..9) {
                                    val sx = (torsoX - 2 - i + billow).coerceAtLeast(2)
                                    val sy = torsoY + (i / 3) + (if (i >= 6) pose.tailTipDy else 0)
                                    val colArgb = if (i >= 7) trimBeltArgb else if (i % 2 == 0) cLight else cMid
                                    fillRect(setPx, sx, sy, 2, 2, colArgb)
                                }
                                // Lower scarf streamer (separated vertically so both tails read clearly)
                                for (i in 0..7) {
                                    val sx = (torsoX - 1 - i + (billow / 2)).coerceAtLeast(3)
                                    val sy = torsoY + 5 + (i / 2)
                                    val colArgb = if (i >= 5) trimBeltArgb else cDark
                                    fillRect(setPx, sx, sy, 2, 2, colArgb)
                                }
                            }

                            cloakVar.startsWith("chibi") -> {
                                // Hooded Scout Poncho: folded travel hood behind neck + short diagonal trimmed poncho
                                fillRect(setPx, torsoX - 3, torsoY - 2, 5, 4, cLight)
                                fillRect(setPx, torsoX - 4, torsoY - 1, 2, 2, cMid)
                                val ponchoLen = 9
                                for (dy in 0 until ponchoLen) {
                                    val cy = torsoY + 1 + dy
                                    val leftX = (torsoX - 2 - (dy / 2) + (billow / 2)).coerceAtLeast(3)
                                    val rightX = torsoX + 4
                                    for (cx in leftX..rightX) {
                                        val isTrim = dy == ponchoLen - 1 || cx == leftX
                                        val colArgb = if (isTrim) trimBeltArgb else if (dy <= 2) cLight else cMid
                                        setPx(cx, cy, colArgb)
                                    }
                                }
                            }

                            else -> {
                                // Heroic Fur-Collar Mantle: thick plush cream-fur shoulder ruff + full scalloped royal cape
                                val cloakLen = 16
                                for (dy in 0 until cloakLen) {
                                    val cy = torsoY + 1 + dy
                                    if (cy >= FOOT_GROUND_Y - 1) break
                                    val flare = (dy / 2) - billow
                                    val leftX = (torsoX - 2 - flare).coerceAtLeast(2)
                                    val rightX = torsoX + 2
                                    for (cx in leftX..rightX) {
                                        // Scalloped bottom teeth
                                        if (dy == cloakLen - 1 && (cx + col) % 2 != 0) continue
                                        val colArgb = when {
                                            dy == cloakLen - 1 || cx == leftX -> cLight
                                            cx >= rightX - 1 || dy >= cloakLen - 3 -> cDark
                                            else -> cMid
                                        }
                                        setPx(cx, cy, colArgb)
                                    }
                                }
                                // Plush cream-fur mantle ruff & golden shoulder clasp
                                fillRect(setPx, torsoX - 3, torsoY - 1, 6, 3, creamMuzzleArgb)
                                fillRect(setPx, torsoX - 2, torsoY, 4, 2, furRamp.lightHex.toInt())
                                fillRect(setPx, torsoX + 1, torsoY, 2, 2, trimBeltArgb)
                            }
                        }
                    }
                }

                // -----------------------------------------------------------------
                // LAYER 2: Beastfolk Counter-Balancing Tail (Z = 2)
                // -----------------------------------------------------------------
                if (tailVar != "none") {
                    stampOutlinedPart { setPx ->
                        val fDark = furRamp.darkHex.toInt()
                        val fMid = furRamp.midHex.toInt()
                        val fLight = furRamp.lightHex.toInt()
                        val baseTx = torsoX - 1
                        val baseTy = hipY

                        when {
                            tailVar == "drake_tail" -> {
                                // Heavy Spined Drake Tail: low sweeping reptilian tail with armor dorsal spines & spade tip
                                val segs = arrayOf(
                                    intArrayOf(baseTx - 2, baseTy - 1, 4, 4),
                                    intArrayOf(baseTx - 5, baseTy + 1, 4, 3),
                                    intArrayOf(baseTx - 8, baseTy + 1 + (pose.tailTipDy / 2), 4, 2),
                                    intArrayOf(baseTx - 10, baseTy + pose.tailTipDy, 3, 3)
                                )
                                segs.forEachIndexed { idx, s ->
                                    fillRect(setPx, s[0], s[1], s[2], s[3], if (idx == segs.lastIndex) baseArmorRamp.lightHex.toInt() else fMid)
                                    // Cream under-scales
                                    fillRect(setPx, s[0], s[1] + s[3] - 1, s[2], 1, creamMuzzleArgb)
                                    // Dorsal spine spike on top of each segment
                                    setPx(s[0] + 1, s[1] - 1, baseArmorRamp.lightHex.toInt())
                                }
                            }

                            tailVar == "lion_tuft" -> {
                                // Tufted Lion Brush Tail: sleek cord curving into a large dark & cream brush tassel
                                fillRect(setPx, baseTx - 2, baseTy - 1, 3, 2, fDark)
                                fillRect(setPx, baseTx - 5, baseTy - 2, 3, 2, fMid)
                                fillRect(setPx, baseTx - 7, baseTy - 4 + pose.tailTipDy, 2, 3, fMid)
                                // Big flared lion brush tuft at tip
                                fillRect(setPx, baseTx - 10, baseTy - 7 + pose.tailTipDy, 4, 4, fDark)
                                fillRect(setPx, baseTx - 10, baseTy - 6 + pose.tailTipDy, 3, 2, creamMuzzleArgb)
                            }

                            tailVar.startsWith("slender") -> {
                                // Ringed Lynx Whip Tail: tall S-curve feline tail with alternating dark tabby rings
                                val pts = arrayOf(
                                    intArrayOf(baseTx - 1, baseTy, 2, 2),
                                    intArrayOf(baseTx - 3, baseTy - 2, 2, 3),
                                    intArrayOf(baseTx - 5, baseTy - 5 + pose.tailTipDy, 2, 4),
                                    intArrayOf(baseTx - 6, baseTy - 9 + pose.tailTipDy, 2, 4),
                                    intArrayOf(baseTx - 4, baseTy - 11 + pose.tailTipDy, 3, 2)
                                )
                                pts.forEachIndexed { idx, p ->
                                    val c = when {
                                        idx == pts.lastIndex -> creamMuzzleArgb
                                        idx % 2 == 1 -> fDark
                                        else -> fLight
                                    }
                                    fillRect(setPx, p[0], p[1], p[2], p[3], c)
                                }
                            }

                            tailVar.startsWith("chibi") -> {
                                // Fluffy Cottontail Pom: large round 5x5 double-puff bobtail with cream center
                                fillRect(setPx, baseTx - 5, baseTy - 5 + pose.tailTipDy, 5, 5, fLight)
                                fillRect(setPx, baseTx - 6, baseTy - 4 + pose.tailTipDy, 5, 3, creamMuzzleArgb)
                                fillRect(setPx, baseTx - 4, baseTy - 6 + pose.tailTipDy, 3, 4, creamMuzzleArgb)
                            }

                            else -> {
                                // Heroic Plush Wolf Plume: thick bushy two-tone wolf/fox tail with large cream diagonal tip
                                fillRect(setPx, baseTx - 2, baseTy - 1, 3, 3, fDark)
                                fillRect(setPx, baseTx - 5, baseTy - 4 + pose.tailTipDy, 4, 5, fMid)
                                fillRect(setPx, baseTx - 8, baseTy - 7 + pose.tailTipDy, 5, 5, fLight)
                                fillRect(setPx, baseTx - 10, baseTy - 9 + pose.tailTipDy, 4, 4, creamMuzzleArgb)
                                fillRect(setPx, baseTx - 7, baseTy - 3 + pose.tailTipDy, 4, 2, creamMuzzleArgb)
                                // Markings on tail if tiger/leopard active
                                if (markingsVar == "markings_slot_01" || markingsVar == "spotted_leopard") {
                                    setPx(baseTx - 4, baseTy - 3 + pose.tailTipDy, fDark)
                                    setPx(baseTx - 6, baseTy - 5 + pose.tailTipDy, fDark)
                                }
                            }
                        }
                    }
                }

                // -----------------------------------------------------------------
                // LAYER 3: Back Arm & Hind Leg (Z = 3, darker shade for depth separation)
                // -----------------------------------------------------------------
                stampOutlinedPart { setPx ->
                    val fDark = furRamp.darkHex.toInt()
                    val fMid = furRamp.midHex.toInt()
                    val lFootX = 12 + pose.leftFootDx
                    val lFootY = FOOT_GROUND_Y + pose.leftFootDy
                    val thighTopY = hipY
                    val legH = (lFootY - thighTopY).coerceAtLeast(4)
                    for (dy in 0 until legH) {
                        val ly = thighTopY + dy
                        val t = dy.toFloat() / max(1, legH - 1).toFloat()
                        val lx = ((torsoX + 1) * (1f - t) + lFootX * t).roundToInt()
                        fillRect(setPx, lx, ly, limbThickness, 1, fDark)
                    }
                    // Hind digitigrade paw
                    val pawW = if (isUrsaBody) 5 else 4
                    fillRect(setPx, lFootX, lFootY - 1, pawW, 2, fMid)
                    setPx(lFootX + pawW - 1, lFootY, INK_OUTLINE)

                    // Back arm & offhand fist
                    val bArmX = torsoX + torsoW - 2 + (pose.backHandDx / 2)
                    val bArmY = torsoY + 2 + pose.backHandDy
                    fillRect(setPx, bArmX, bArmY, limbThickness, 5, fDark)
                    fillRect(setPx, bArmX + 1, bArmY + 4, limbThickness, 2, fMid)
                }

                // -----------------------------------------------------------------
                // LAYER 4: Front Leg & Core Beastfolk Torso (Z = 4)
                // -----------------------------------------------------------------
                stampOutlinedPart { setPx ->
                    val fDark = furRamp.darkHex.toInt()
                    val fMid = furRamp.midHex.toInt()
                    val fLight = furRamp.lightHex.toInt()

                    // Front leg (right foot)
                    val rFootX = 16 + pose.rightFootDx
                    val rFootY = FOOT_GROUND_Y + pose.rightFootDy
                    val legH = (rFootY - hipY).coerceAtLeast(4)
                    for (dy in 0 until legH) {
                        val ly = hipY + dy
                        val t = dy.toFloat() / max(1, legH - 1).toFloat()
                        val lx = ((torsoX + torsoW - 4) * (1f - t) + rFootX * t).roundToInt()
                        fillRect(setPx, lx, ly, limbThickness, 1, fMid)
                        setPx(lx + limbThickness - 1, ly, fLight)
                        if (markingsVar == "markings_slot_01" && dy % 3 == 1) {
                            setPx(lx + 1, ly, fDark)
                        } else if (markingsVar == "runic_war_paint" && dy == 2) {
                            setPx(lx + 1, ly, fxRamp.lightHex.toInt())
                        }
                    }
                    // Front paw
                    val pawW = if (isUrsaBody) 5 else 4
                    fillRect(setPx, rFootX, rFootY - 1, pawW, 2, fLight)

                    // Core furred torso with physique-specific silhouette & chest fur
                    fillRect(setPx, torsoX, torsoY, torsoW, torsoH, fMid)
                    fillRect(setPx, torsoX, torsoY, 2, torsoH, fDark)
                    fillRect(setPx, torsoX + torsoW - 2, torsoY + 1, 2, torsoH - 2, fLight)
                    if (isUrsaBody) {
                        // Broad ursine shoulder hump & wide cream belly patch
                        fillRect(setPx, torsoX - 1, torsoY + 1, torsoW + 1, 4, fMid)
                        fillRect(setPx, torsoX + torsoW - 5, torsoY + 2, 4, torsoH - 4, creamMuzzleArgb)
                    } else if (!isSlenderBody && !isChibiBody) {
                        // Heroic V-tapered upper chest + pronounced cream chest mane
                        fillRect(setPx, torsoX, torsoY + 1, torsoW + 1, 4, fMid)
                        fillRect(setPx, torsoX + torsoW - 3, torsoY + 1, 3, 5, creamMuzzleArgb)
                    } else if (isChibiBody) {
                        // Rounded scout underbelly patch
                        fillRect(setPx, torsoX + 2, torsoY + 2, torsoW - 3, torsoH - 3, creamMuzzleArgb)
                    } else {
                        fillRect(setPx, torsoX + torsoW - 3, torsoY + 1, 2, 4, creamMuzzleArgb)
                    }

                    // Body markings visible on exposed torso
                    when (markingsVar) {
                        "markings_slot_01" -> {
                            fillRect(setPx, torsoX + 1, torsoY + 3, 3, 1, fDark)
                            fillRect(setPx, torsoX + 2, torsoY + 6, 3, 1, fDark)
                        }
                        "spotted_leopard" -> {
                            setPx(torsoX + 2, torsoY + 2, fDark)
                            setPx(torsoX + 4, torsoY + 5, fDark)
                            setPx(torsoX + 2, torsoY + 7, fDark)
                        }
                        "runic_war_paint" -> {
                            fillRect(setPx, torsoX + 3, torsoY + 3, 3, 1, fxRamp.lightHex.toInt())
                            fillRect(setPx, torsoX + 4, torsoY + 5, 2, 1, fxRamp.midHex.toInt())
                        }
                    }
                }

                // -----------------------------------------------------------------
                // LAYER 5: Greaves & Boots (Z = 5, clearly outlined over legs)
                // -----------------------------------------------------------------
                if (greavesVar != "none" || hasEquippedLegs) {
                    stampOutlinedPart { setPx ->
                        val gDark = legsArmorRamp.darkHex.toInt()
                        val gMid = legsArmorRamp.midHex.toInt()
                        val gLight = legsArmorRamp.lightHex.toInt()
                        val cDark = clothRamp.darkHex.toInt()
                        val cMid = clothRamp.midHex.toInt()
                        val cLight = clothRamp.lightHex.toInt()
                        val legsWoodSpecies = legsDef?.woodSpecies

                        val lFootX = 12 + pose.leftFootDx
                        val lFootY = FOOT_GROUND_Y + pose.leftFootDy
                        val rFootX = 16 + pose.rightFootDx
                        val rFootY = FOOT_GROUND_Y + pose.rightFootDy

                        if (hasEquippedLegs) {
                            val bootH = 6
                            fillRect(setPx, lFootX, lFootY - bootH + 1, 3, bootH - 1, gDark)
                            fillRect(setPx, lFootX, lFootY - 1, 4, 2, gMid)
                            setPx(lFootX + 1, lFootY - bootH + 1, gMid)

                            fillRect(setPx, rFootX, rFootY - bootH + 1, 3, bootH - 1, gMid)
                            fillRect(setPx, rFootX + 2, rFootY - bootH + 1, 1, bootH - 1, gLight)
                            fillRect(setPx, rFootX, rFootY - 1, 5, 2, gMid)
                            fillRect(setPx, rFootX + 2, rFootY - 1, 2, 1, gLight)

                            when (legsWoodSpecies) {
                                0 -> {
                                    // Oak Bark Greaves: warm heartwood slats + green leaf-vine knee cuff
                                    fillRect(setPx, rFootX, rFootY - bootH, 3, 2, gLight)
                                    setPx(rFootX + 1, rFootY - bootH + 2, gDark)
                                    setPx(rFootX + 1, rFootY - bootH + 3, gDark)
                                    setPx(rFootX + 2, rFootY - bootH, 0xFF22C55E.toInt())
                                }
                                1 -> {
                                    // Birch Fluted Greaves: ivory timber with dark horizontal lenticel bands + flared cuff
                                    fillRect(setPx, rFootX - 1, rFootY - bootH, 4, 1, gLight)
                                    setPx(rFootX + 1, rFootY - bootH + 2, 0xFF2E241E.toInt())
                                    setPx(rFootX + 2, rFootY - bootH + 4, 0xFF2E241E.toInt())
                                }
                                2 -> {
                                    // Ironwood Spur Greaves: heavy slate-ironwood sabaton with forward knee spur & heel spike
                                    fillRect(setPx, rFootX + 1, rFootY - bootH - 1, 3, 2, gLight)
                                    setPx(rFootX + 3, rFootY - bootH, 0xFFCBD5E1.toInt())
                                    setPx(rFootX - 1, rFootY - 2, gDark)
                                }
                                else -> {
                                    fillRect(setPx, rFootX + 1, rFootY - bootH, 3, 2, gLight)
                                    setPx(rFootX + 2, rFootY - bootH, trimBeltArgb)
                                }
                            }
                        } else {
                            // Distinct Customization Boot Variants when no leg armor overrides
                            when {
                                greavesVar == "talon_wraps" -> {
                                    // Clawed Shin Wraps: bandaged cloth wraps around shin leaving front claws exposed + gold anklet
                                    fillRect(setPx, lFootX, lFootY - 5, 3, 3, cDark)
                                    fillRect(setPx, rFootX, rFootY - 5, 3, 3, cMid)
                                    fillRect(setPx, rFootX, rFootY - 5, 3, 1, cLight)
                                    setPx(rFootX + 1, rFootY - 3, trimBeltArgb) // Gold ankle ring
                                    // Exposed digitigrade talon claws at toe tip
                                    setPx(rFootX + 4, rFootY, gLight)
                                }
                                greavesVar.startsWith("slender") -> {
                                    // Buckled Ranger Boots: tall folded-cuff leather boots with dual gold buckle straps
                                    val bootH = 6
                                    fillRect(setPx, lFootX, lFootY - bootH + 1, 3, bootH - 1, cDark)
                                    fillRect(setPx, lFootX, lFootY - 1, 4, 2, cMid)
                                    fillRect(setPx, rFootX, rFootY - bootH + 1, 3, bootH - 1, cMid)
                                    fillRect(setPx, rFootX - 1, rFootY - bootH, 5, 2, cLight) // Flared folded boot cuff
                                    fillRect(setPx, rFootX, rFootY - 1, 5, 2, cDark)
                                    setPx(rFootX + 2, rFootY - 4, trimBeltArgb) // Upper brass buckle
                                    setPx(rFootX + 2, rFootY - 2, trimBeltArgb) // Lower brass buckle
                                }
                                greavesVar.startsWith("chibi") -> {
                                    // Fur-Cuff Mukluks: cozy frontier boots with thick cream fur ankle roll
                                    val bootH = 5
                                    fillRect(setPx, lFootX, lFootY - bootH + 1, 3, bootH - 1, cDark)
                                    fillRect(setPx, lFootX, lFootY - bootH, 4, 2, creamMuzzleArgb)
                                    fillRect(setPx, rFootX, rFootY - bootH + 1, 4, bootH - 1, cMid)
                                    fillRect(setPx, rFootX - 1, rFootY - bootH, 5, 2, creamMuzzleArgb) // Fluffy cream cuff
                                    setPx(rFootX + 2, rFootY - 2, trimBeltArgb)
                                }
                                else -> {
                                    // Heroic Plated Sabatons: armored metal shin plates with raised knee poleyn & gold rivet
                                    val bootH = 6
                                    fillRect(setPx, lFootX, lFootY - bootH + 1, 3, bootH - 1, gDark)
                                    fillRect(setPx, lFootX, lFootY - 1, 4, 2, gMid)
                                    fillRect(setPx, rFootX, rFootY - bootH + 1, 3, bootH - 1, gMid)
                                    fillRect(setPx, rFootX + 2, rFootY - bootH + 1, 1, bootH - 1, gLight)
                                    fillRect(setPx, rFootX + 1, rFootY - bootH - 1, 3, 2, gLight) // Raised knee poleyn
                                    setPx(rFootX + 2, rFootY - bootH, trimBeltArgb)
                                    fillRect(setPx, rFootX, rFootY - 1, 5, 2, gLight)
                                }
                            }
                        }
                    }
                }

                // -----------------------------------------------------------------
                // LAYER 6: Torso Tunic, Kilt & Equipped Chest Cuirass (Z = 6)
                // -----------------------------------------------------------------
                if (torsoVar != "none" || hasEquippedChest) {
                    stampOutlinedPart { setPx ->
                        val cDark = clothRamp.darkHex.toInt()
                        val cMid = clothRamp.midHex.toInt()
                        val cLight = clothRamp.lightHex.toInt()
                        val chestWoodSpecies = chestDef?.woodSpecies

                        if (hasEquippedChest) {
                            val aDark = chestArmorRamp.darkHex.toInt()
                            val aMid = chestArmorRamp.midHex.toInt()
                            val aLight = chestArmorRamp.lightHex.toInt()

                            // Cloth under-kilt at hips
                            fillRect(setPx, torsoX, hipY - 1, torsoW, 4, cDark)
                            fillRect(setPx, torsoX + 2, hipY - 1, torsoW - 3, 3, cMid)

                            val plateH = (torsoH - 3).coerceAtLeast(6)
                            fillRect(setPx, torsoX, torsoY + 1, torsoW, plateH, aMid)
                            fillRect(setPx, torsoX, torsoY + 1, 2, plateH, aDark)
                            fillRect(setPx, torsoX + torsoW - 3, torsoY + 2, 2, plateH - 2, aLight)

                            when (chestWoodSpecies) {
                                0 -> {
                                    for (sy in (torsoY + 2) until (torsoY + plateH)) {
                                        setPx(torsoX + 3, sy, aDark)
                                        if (torsoW >= 8) setPx(torsoX + 5, sy, aDark)
                                    }
                                    fillRect(setPx, torsoX + 1, torsoY + 1, torsoW - 1, 1, aLight)
                                    fillRect(setPx, torsoX + torsoW - 4, torsoY + 3, 2, 2, 0xFF22C55E.toInt())
                                    setPx(torsoX + torsoW - 3, torsoY + 2, 0xFF86EFAC.toInt())
                                }
                                1 -> {
                                    fillRect(setPx, torsoX + 1, torsoY + 1, torsoW - 1, 2, aLight)
                                    for (lx in (torsoX + 2) until (torsoX + torsoW - 1)) {
                                        setPx(lx, torsoY + 4, aDark)
                                        setPx(lx, torsoY + 7, aDark)
                                    }
                                    setPx(torsoX + 3, torsoY + 3, 0xFF2E241E.toInt())
                                    setPx(torsoX + torsoW - 3, torsoY + 5, 0xFF2E241E.toInt())
                                    fillRect(setPx, torsoX - 1, hipY - 1, 2, 3, aMid)
                                    fillRect(setPx, torsoX + torsoW - 2, hipY - 1, 3, 3, aLight)
                                }
                                2 -> {
                                    fillRect(setPx, torsoX, torsoY, torsoW, 2, aLight)
                                    fillRect(setPx, torsoX + 2, torsoY + 3, torsoW - 4, plateH - 3, aDark)
                                    fillRect(setPx, torsoX + 3, torsoY + 3, torsoW - 5, plateH - 4, aMid)
                                    setPx(torsoX + 2, torsoY + 2, 0xFFCBD5E1.toInt())
                                    setPx(torsoX + torsoW - 2, torsoY + 2, 0xFFCBD5E1.toInt())
                                    setPx(torsoX + torsoW - 2, torsoY + 5, 0xFFCBD5E1.toInt())
                                }
                                else -> {
                                    fillRect(setPx, torsoX + 1, torsoY + 1, torsoW - 1, 1, aLight)
                                    fillRect(setPx, torsoX + torsoW - 4, torsoY + 3, 2, 2, trimBeltArgb)
                                }
                            }
                        } else {
                            // Distinct Customized Outfit Variants when no chest armor overrides
                            when {
                                torsoVar == "tribal_harness" -> {
                                    // Barbarian Fur Sling & Fang Belt: bare chest with diagonal fur pelt strap, fang necklace & tattered kilt
                                    for (i in 0 until (torsoW - 1)) {
                                        val sx = torsoX + 1 + i
                                        val sy = torsoY + 1 + (i * (torsoH - 3)) / max(1, torsoW - 1)
                                        fillRect(setPx, sx, sy, 2, 3, furRamp.darkHex.toInt())
                                        setPx(sx, sy, creamMuzzleArgb)
                                    }
                                    // Bone/fang collar necklace
                                    setPx(torsoX + torsoW - 4, torsoY + 2, creamMuzzleArgb)
                                    setPx(torsoX + torsoW - 2, torsoY + 2, creamMuzzleArgb)
                                    // Jagged fur-trimmed loincloth kilt below belt
                                    fillRect(setPx, torsoX + 1, hipY, torsoW - 1, 4, cDark)
                                    fillRect(setPx, torsoX + 3, hipY, 3, 5, cMid)
                                }

                                torsoVar == "scholar_robe" -> {
                                    // Alchemist Tailcoat: high-collared buttoned coat with long split coattails & glowing belt flask
                                    fillRect(setPx, torsoX, torsoY, torsoW, torsoH + 4, cMid)
                                    fillRect(setPx, torsoX, torsoY, 2, torsoH + 4, cDark)
                                    // Split opening at bottom coattail
                                    fillRect(setPx, torsoX + 3, hipY + 1, 2, 4, 0)
                                    // Gilded lapel edges & glowing throat rune clasp
                                    for (dy in 1 until (torsoH - 2)) {
                                        setPx(torsoX + torsoW - 2, torsoY + dy, trimBeltArgb)
                                    }
                                    fillRect(setPx, torsoX + torsoW - 3, torsoY + 2, 2, 2, fxRamp.lightHex.toInt())
                                    // Glowing alchemy potion flask at hip
                                    fillRect(setPx, torsoX + 1, hipY - 1, 2, 3, fxRamp.midHex.toInt())
                                    setPx(torsoX + 1, hipY - 1, fxRamp.lightHex.toInt())
                                }

                                torsoVar.startsWith("slender") -> {
                                    // Bandolier Vest & Sash: open chest vest showing cream fur + diagonal leather bandolier with vials
                                    fillRect(setPx, torsoX, torsoY + 1, 3, torsoH - 2, cDark)
                                    fillRect(setPx, torsoX + torsoW - 2, torsoY + 1, 2, torsoH - 2, cMid)
                                    // Diagonal bandolier strap across chest
                                    for (i in 0 until (torsoW - 1)) {
                                        val bx = torsoX + 1 + i
                                        val by = torsoY + 1 + i
                                        fillRect(setPx, bx, by, 2, 2, baseArmorRamp.darkHex.toInt())
                                        if (i == 2 || i == 4) {
                                            setPx(bx, by, fxRamp.lightHex.toInt()) // Bandolier alchemy vials
                                        }
                                    }
                                    // Flowing side waist sash hanging past hip
                                    fillRect(setPx, torsoX, hipY - 2, torsoW, 3, cLight)
                                    fillRect(setPx, torsoX - 1, hipY, 3, 4, cLight)
                                }

                                torsoVar.startsWith("chibi") -> {
                                    // Buttoned Scout Tunic: high-collar coat with central brass button placket
                                    fillRect(setPx, torsoX, torsoY, torsoW, torsoH, cMid)
                                    fillRect(setPx, torsoX + 1, torsoY, torsoW - 1, 2, cLight) // High collar
                                    fillRect(setPx, torsoX, torsoY + 1, 2, torsoH - 1, cDark)
                                    // Vertical brass button line down front
                                    for (by in (torsoY + 2) until (hipY - 1) step 2) {
                                        setPx(torsoX + torsoW - 2, by, trimBeltArgb)
                                    }
                                }

                                else -> {
                                    // Heroic Brigandine & Kilt: riveted surcoat with gold collar trim & battle kilt
                                    fillRect(setPx, torsoX, torsoY + 1, torsoW, torsoH + 2, cMid)
                                    fillRect(setPx, torsoX, torsoY + 1, 2, torsoH + 2, cDark)
                                    fillRect(setPx, torsoX + torsoW - 2, torsoY + 1, 2, torsoH - 1, cLight)
                                    // Gold collar trim & V-neck cream fur
                                    fillRect(setPx, torsoX + 1, torsoY + 1, torsoW - 1, 1, trimBeltArgb)
                                    fillRect(setPx, torsoX + torsoW - 3, torsoY + 1, 2, 2, creamMuzzleArgb)
                                    // Metallic brigandine chest studs
                                    setPx(torsoX + 3, torsoY + 4, baseArmorRamp.lightHex.toInt())
                                    setPx(torsoX + torsoW - 3, torsoY + 4, baseArmorRamp.lightHex.toInt())
                                    setPx(torsoX + 3, torsoY + 6, baseArmorRamp.lightHex.toInt())
                                    setPx(torsoX + torsoW - 3, torsoY + 6, baseArmorRamp.lightHex.toInt())
                                }
                            }
                        }

                        // High-contrast Explorer Belt & Buckle at waist
                        val beltY = hipY - 2
                        val buckleArgb = when (chestWoodSpecies) {
                            0 -> 0xFF22C55E.toInt()
                            1 -> 0xFFD97706.toInt()
                            2 -> 0xFFCBD5E1.toInt()
                            else -> trimBeltArgb
                        }
                        fillRect(setPx, torsoX, beltY, torsoW, 2, furRamp.outlineHex.toInt())
                        fillRect(setPx, torsoX + 1, beltY, torsoW - 2, 2, clothRamp.darkHex.toInt())
                        fillRect(setPx, torsoX + torsoW - 4, beltY, 2, 2, buckleArgb)
                    }
                }

                // -----------------------------------------------------------------
                // LAYER 7: Beastfolk Species Head, Snout, Ears, Eye & Markings (Z = 7)
                // -----------------------------------------------------------------
                val headX = 11 + pose.torsoLeanX
                val headY = (if (isChibiBody) 10 else if (isSlenderBody) 7 else 8) + pose.headBobY
                stampOutlinedPart { setPx ->
                    val fDark = furRamp.darkHex.toInt()
                    val fMid = furRamp.midHex.toInt()
                    val fLight = furRamp.lightHex.toInt()
                    val earTopY = headY - 4 + pose.earFlickDy

                    when {
                        headVar == "drake_head" -> {
                            // Scaled Wyrm Drake: angular reptile skull, swept finned ear frills, long jaw with snout horn & fang
                            fillRect(setPx, headX + 1, headY + 2, 9, 8, fMid)
                            fillRect(setPx, headX + 2, headY + 1, 7, 3, fLight)
                            // Armored brow scale ridge
                            fillRect(setPx, headX + 4, headY + 1, 6, 2, baseArmorRamp.lightHex.toInt())
                            // Swept-back finned ear frill at back of skull
                            fillRect(setPx, headX - 2, headY + 2, 3, 6, fDark)
                            fillRect(setPx, headX - 3, headY + 3, 2, 4, fxRamp.midHex.toInt())
                            setPx(headX - 3, headY + 2, baseArmorRamp.lightHex.toInt())
                            setPx(headX - 3, headY + 5, baseArmorRamp.lightHex.toInt())
                            // Long 5px dragon snout with upturned nose horn & white fang
                            val snoutX = headX + 10
                            val snoutY = headY + 5
                            fillRect(setPx, snoutX, snoutY, 5, 4, fMid)
                            fillRect(setPx, snoutX, snoutY, 5, 2, fLight)
                            fillRect(setPx, headX + 6, snoutY + 4, 8, 2, creamMuzzleArgb)
                            // Upturned nasal horn spike at tip of dragon snout
                            fillRect(setPx, snoutX + 4, snoutY - 2, 2, 3, baseArmorRamp.lightHex.toInt())
                            // Sharp white dragon fang tooth protruding from upper jaw
                            setPx(snoutX + 2, snoutY + 4, EYE_SCLERA)
                        }

                        headVar == "ursa_head" -> {
                            // Ursine Grizzly: broad heavy bear skull, round semi-circular bear ears, deep boxy 5x5 muzzle
                            fillRect(setPx, headX, headY + 2, 10, 9, fMid)
                            fillRect(setPx, headX + 1, headY + 1, 8, 10, fMid)
                            fillRect(setPx, headX, headY + 4, 3, 7, fDark)
                            fillRect(setPx, headX + 3, headY + 1, 6, 3, fLight)
                            // Round semi-circular Bear Ears perched on crown
                            fillRect(setPx, headX + 6, headY - 2, 3, 3, fDark)
                            fillRect(setPx, headX + 1, headY - 2, 4, 3, fMid)
                            fillRect(setPx, headX + 2, headY - 1, 2, 2, creamMuzzleArgb)
                            // Heavy boxy 5x5 Grizzly Muzzle + oversized 2x3 dark nose pad
                            val snoutX = headX + 10
                            val snoutY = headY + 5
                            fillRect(setPx, snoutX, snoutY, 5, 5, creamMuzzleArgb)
                            fillRect(setPx, snoutX, snoutY, 3, 2, fLight)
                            fillRect(setPx, headX + 6, snoutY + 4, 8, 2, creamMuzzleArgb)
                            fillRect(setPx, snoutX + 3, snoutY, 2, 3, NOSE_TIP_DARK)
                        }

                        headVar.startsWith("slender") -> {
                            // Tufted Lynx Cat: sleek cranium, tall ears with dark lynx plumes, wide cheek whisker ruffs, compact cat muzzle
                            fillRect(setPx, headX + 1, headY + 2, 9, 8, fMid)
                            fillRect(setPx, headX + 2, headY + 1, 7, 9, fMid)
                            fillRect(setPx, headX + 4, headY + 1, 5, 3, fLight)
                            // Flared Lynx Cheek Whisker Tufts at back and front cheeks
                            fillRect(setPx, headX - 2, headY + 7, 3, 3, creamMuzzleArgb)
                            setPx(headX - 3, headY + 8, creamMuzzleArgb)
                            fillRect(setPx, headX + 5, headY + 8, 5, 3, creamMuzzleArgb)
                            // Tall Lynx Ears with 2px dark plume tips & gold ear ring
                            fillRect(setPx, headX + 6, earTopY, 2, 4, fDark)
                            setPx(headX + 7, earTopY - 2, INK_OUTLINE)
                            setPx(headX + 7, earTopY - 1, fDark)
                            fillRect(setPx, headX + 2, earTopY, 3, 4, fMid)
                            fillRect(setPx, headX + 3, earTopY + 1, 1, 2, creamMuzzleArgb)
                            // Dark Lynx ear-tip plume
                            fillRect(setPx, headX + 3, earTopY - 2, 1, 2, fDark)
                            setPx(headX + 2, earTopY + 2, trimBeltArgb) // Gold lynx ear stud
                            // Compact 3px Feline Muzzle & terracotta-pink cat nose
                            val snoutX = headX + 10
                            val snoutY = headY + 6
                            fillRect(setPx, snoutX, snoutY, 3, 3, creamMuzzleArgb)
                            fillRect(setPx, snoutX, snoutY, 2, 1, fLight)
                            fillRect(setPx, snoutX + 2, snoutY, 2, 2, 0xFFE11D48.toInt())
                        }

                        headVar.startsWith("chibi") -> {
                            // Fennec Fox: huge wide-fanned diagonal wing-ears with cream triangles, white fox cheeks, upturned snout
                            fillRect(setPx, headX + 1, headY + 2, 9, 9, fMid)
                            fillRect(setPx, headX + 2, headY + 1, 7, 9, fLight)
                            // Fluffy white fox lower cheeks
                            fillRect(setPx, headX, headY + 7, 10, 4, creamMuzzleArgb)
                            // Upturned 4px Fox Snout
                            val snoutX = headX + 10
                            val snoutY = headY + 6
                            fillRect(setPx, snoutX, snoutY, 4, 3, fLight)
                            fillRect(setPx, snoutX, snoutY + 2, 4, 2, creamMuzzleArgb)
                            fillRect(setPx, snoutX + 3, snoutY - 1, 2, 2, NOSE_TIP_DARK)
                            // Huge Diagonal Fennec Wing-Ears fanning wide left & up
                            fillRect(setPx, headX + 7, earTopY, 4, 4, fDark)
                            fillRect(setPx, headX + 8, earTopY + 1, 2, 2, creamMuzzleArgb)
                            fillRect(setPx, headX - 3, earTopY - 1, 6, 5, fMid)
                            fillRect(setPx, headX - 4, earTopY - 2, 3, 2, fLight)
                            fillRect(setPx, headX - 2, earTopY, 4, 3, creamMuzzleArgb)
                        }

                        else -> {
                            // Heroic Lupine Wolf: upright triangular wolf ears, swept cheek ruff, 4px squared wolf snout
                            fillRect(setPx, headX + 1, headY + 2, 9, 9, fMid)
                            fillRect(setPx, headX + 2, headY + 1, 7, 10, fMid)
                            fillRect(setPx, headX - 1, headY + 5, 3, 5, fDark)
                            fillRect(setPx, headX + 1, headY + 8, 3, 3, fDark)
                            fillRect(setPx, headX + 4, headY + 1, 5, 3, fLight)
                            val snoutX = headX + 10
                            val snoutY = headY + 6
                            fillRect(setPx, snoutX, snoutY, 4, 4, fLight)
                            fillRect(setPx, headX + 6, snoutY + 3, 7, 2, creamMuzzleArgb)
                            fillRect(setPx, snoutX, snoutY + 2, 4, 2, creamMuzzleArgb)
                            fillRect(setPx, snoutX + 2, snoutY, 2, 2, NOSE_TIP_DARK)
                            // Upright Wolf Ears
                            fillRect(setPx, headX + 6, earTopY + 1, 2, 3, fDark)
                            fillRect(setPx, headX + 2, earTopY, 3, 4, fMid)
                            setPx(headX + 3, earTopY - 1, fLight)
                            fillRect(setPx, headX + 3, earTopY + 1, 1, 2, creamMuzzleArgb)
                        }
                    }

                    // Expressive Species Eye
                    val eyeX = headX + 7
                    val eyeY = headY + 5
                    fillRect(setPx, eyeX, eyeY - 1, 3, 1, fDark)
                    when {
                        headVar == "drake_head" -> {
                            // Fiery crimson/gold reptile slit eye
                            setPx(eyeX, eyeY, 0xFFFDE047.toInt())
                            setPx(eyeX + 1, eyeY, 0xFFDC2626.toInt())
                            setPx(eyeX, eyeY + 1, 0xFFDC2626.toInt())
                            setPx(eyeX + 1, eyeY + 1, INK_OUTLINE)
                        }
                        headVar.startsWith("slender") -> {
                            // Emerald-jade feline slit eye
                            setPx(eyeX, eyeY, EYE_SCLERA)
                            setPx(eyeX + 1, eyeY, INK_OUTLINE)
                            setPx(eyeX, eyeY + 1, 0xFF34D399.toInt())
                            setPx(eyeX + 1, eyeY + 1, INK_OUTLINE)
                        }
                        headVar.startsWith("chibi") -> {
                            // Big 2x3 sparkling Fennec Fox eye
                            setPx(eyeX, eyeY, EYE_SCLERA)
                            setPx(eyeX + 1, eyeY, EYE_SCLERA)
                            setPx(eyeX, eyeY + 1, 0xFF38BDF8.toInt())
                            setPx(eyeX + 1, eyeY + 1, INK_OUTLINE)
                            setPx(eyeX, eyeY + 2, EYE_GOLD_IRIS)
                            setPx(eyeX + 1, eyeY + 2, INK_OUTLINE)
                        }
                        else -> {
                            setPx(eyeX, eyeY, EYE_SCLERA)
                            setPx(eyeX + 1, eyeY, INK_OUTLINE)
                            setPx(eyeX, eyeY + 1, EYE_GOLD_IRIS)
                            setPx(eyeX + 1, eyeY + 1, INK_OUTLINE)
                        }
                    }

                    // Distinct Facial Markings & Scars (drawn over head & snout so every variant pops!)
                    when (markingsVar) {
                        "markings_slot_01" -> {
                            // Tiger Stripes: bold dark & cream stripes across brow, cheek, and muzzle
                            fillRect(setPx, headX + 2, headY + 2, 4, 1, fDark)
                            fillRect(setPx, headX + 1, headY + 4, 4, 1, fDark)
                            fillRect(setPx, headX + 2, headY + 7, 4, 1, fDark)
                            fillRect(setPx, headX + 3, headY + 8, 3, 1, creamMuzzleArgb)
                        }
                        "battle_scars" -> {
                            // Veteran Eye & Snout Scar: high-contrast pale pink scar cutting vertically across eye & snout X-scar
                            val scarPink = 0xFFFDA4AF.toInt()
                            val scarDark = 0xFF9F1239.toInt()
                            setPx(eyeX, eyeY - 2, scarPink)
                            setPx(eyeX, eyeY - 1, scarDark)
                            setPx(eyeX, eyeY + 2, scarPink)
                            setPx(eyeX - 1, eyeY + 3, scarPink)
                            // Crossed stitch scar on snout bridge
                            setPx(headX + 10, headY + 6, scarPink)
                            setPx(headX + 11, headY + 7, scarDark)
                            setPx(headX + 11, headY + 6, scarPink)
                        }
                        "runic_war_paint" -> {
                            // Glowing War Paint: bright FX chevrons under eye, across cheek, and forehead rune
                            val pLight = fxRamp.lightHex.toInt()
                            val pMid = fxRamp.midHex.toInt()
                            fillRect(setPx, headX + 5, headY + 2, 3, 1, pLight)
                            fillRect(setPx, headX + 4, headY + 7, 4, 1, pLight)
                            fillRect(setPx, headX + 5, headY + 8, 3, 1, pMid)
                            setPx(headX + 10, headY + 7, pLight)
                        }
                        "spotted_leopard" -> {
                            // Snow Leopard Rosettes across cranium and cheek
                            setPx(headX + 3, headY + 2, fDark); setPx(headX + 4, headY + 2, creamMuzzleArgb)
                            setPx(headX + 2, headY + 5, fDark); setPx(headX + 3, headY + 5, creamMuzzleArgb)
                            setPx(headX + 4, headY + 8, fDark); setPx(headX + 5, headY + 8, creamMuzzleArgb)
                        }
                        "badger_mask" -> {
                            // Bandit Mask & Blaze: dark charcoal mask around eye + bright white forehead & snout blaze
                            fillRect(setPx, headX + 5, headY + 4, 5, 3, INK_OUTLINE)
                            setPx(eyeX, eyeY, EYE_SCLERA)
                            setPx(eyeX, eyeY + 1, EYE_GOLD_IRIS)
                            fillRect(setPx, headX + 6, headY + 1, 3, 3, EYE_SCLERA)
                            fillRect(setPx, headX + 9, headY + 5, 3, 1, EYE_SCLERA)
                        }
                    }
                }

                // -----------------------------------------------------------------
                // LAYER 8: Horns, Antlers, Crest & Equipped Helmet / Visor Crown (Z = 8)
                // -----------------------------------------------------------------
                if (hasEquippedHelm || hornsVar != "none") {
                    stampOutlinedPart { setPx ->
                        val hDark = headArmorRamp.darkHex.toInt()
                        val hMid = headArmorRamp.midHex.toInt()
                        val hLight = headArmorRamp.lightHex.toInt()
                        val headWoodSpecies = headDef?.woodSpecies

                        // Draw natural horns/antlers/crest when unhelmed, OR let tall horns/antlers protrude above equipped helmets!
                        if (!hasEquippedHelm || hornsVar == "slender_horns" || hornsVar == "drake_horns" || hornsVar == "heroic_horns") {
                            when {
                                hornsVar == "drake_horns" -> {
                                    // Swept Dragon Spires: twin long swept-back dragon horns + forward brow horn
                                    fillRect(setPx, headX + 2, headY - 1, 3, 2, hDark)
                                    fillRect(setPx, headX - 1, headY - 3, 4, 2, hMid)
                                    fillRect(setPx, headX - 4, headY - 5, 4, 2, hLight)
                                    setPx(headX - 4, headY - 5, creamMuzzleArgb)
                                    if (!hasEquippedHelm) {
                                        fillRect(setPx, headX + 8, headY - 2, 2, 3, hLight)
                                    }
                                }
                                hornsVar == "halo_crest" && !hasEquippedHelm -> {
                                    // Runic Gem Diadem: golden brow circlet with glowing FX forehead gem & floating starlight crown
                                    fillRect(setPx, headX + 1, headY + 2, 9, 1, trimBeltArgb)
                                    fillRect(setPx, headX + 7, headY + 1, 3, 3, fxRamp.midHex.toInt())
                                    setPx(headX + 8, headY + 2, fxRamp.lightHex.toInt())
                                    // Floating halo motes above crown
                                    fillRect(setPx, headX + 3, headY - 3, 5, 1, fxRamp.lightHex.toInt())
                                    setPx(headX + 2, headY - 2, fxRamp.midHex.toInt())
                                    setPx(headX + 8, headY - 2, fxRamp.midHex.toInt())
                                }
                                hornsVar.startsWith("slender") -> {
                                    // Royal Stag Antlers: tall branching multi-tined antlers rising 6px above crown
                                    fillRect(setPx, headX + 4, headY - 2, 2, 3, hDark)
                                    fillRect(setPx, headX + 2, headY - 4, 3, 2, hMid)
                                    fillRect(setPx, headX, headY - 6, 2, 3, hLight)
                                    setPx(headX, headY - 6, creamMuzzleArgb)
                                    // Forward & middle antler tines
                                    fillRect(setPx, headX + 5, headY - 5, 2, 2, hLight)
                                    setPx(headX + 6, headY - 6, creamMuzzleArgb)
                                    setPx(headX + 3, headY - 6, creamMuzzleArgb)
                                }
                                hornsVar.startsWith("chibi") && !hasEquippedHelm -> {
                                    // Wild Mohawk Mane: spiky two-tone fur & FX crest running from forehead down the neck
                                    fillRect(setPx, headX + 4, headY - 3, 4, 4, furRamp.lightHex.toInt())
                                    fillRect(setPx, headX + 1, headY - 2, 4, 4, furRamp.midHex.toInt())
                                    fillRect(setPx, headX - 1, headY, 3, 5, furRamp.darkHex.toInt())
                                    // Spiky bright tips
                                    setPx(headX + 6, headY - 4, fxRamp.lightHex.toInt())
                                    setPx(headX + 3, headY - 3, creamMuzzleArgb)
                                    setPx(headX, headY - 1, creamMuzzleArgb)
                                }
                                hornsVar.startsWith("heroic") -> {
                                    // Curved Ram Horns: thick ridged bighorn ram horn curling back, down, and forward around cheek
                                    fillRect(setPx, headX + 3, headY - 2, 4, 2, hMid)
                                    fillRect(setPx, headX, headY - 1, 3, 3, hLight)
                                    fillRect(setPx, headX - 1, headY + 2, 2, 4, hDark)
                                    fillRect(setPx, headX + 1, headY + 5, 3, 2, creamMuzzleArgb)
                                }
                            }
                        }

                        if (hasEquippedHelm) {
                            when {
                                headWoodSpecies == 0 -> {
                                    // Oak Heartwood Greathelm: slatted bark dome + cheek plates + sprouting emerald leaf plume
                                    fillRect(setPx, headX + 1, headY, 9, 4, hMid)
                                    fillRect(setPx, headX + 3, headY, 5, 2, hLight)
                                    setPx(headX + 4, headY + 1, hDark)
                                    setPx(headX + 7, headY + 1, hDark)
                                    fillRect(setPx, headX + 1, headY + 4, 3, 4, hDark)
                                    fillRect(setPx, headX + 2, headY + 4, 2, 3, hMid)
                                    fillRect(setPx, headX + 3, headY - 2, 4, 2, 0xFF15803D.toInt())
                                    fillRect(setPx, headX + 4, headY - 3, 3, 2, 0xFF22C55E.toInt())
                                    setPx(headX + 5, headY - 3, 0xFF86EFAC.toInt())
                                }
                                headWoodSpecies == 1 -> {
                                    // Birch Winged Visor: open-crown ivory circlet with swept birch wing fins & dark lenticel notches
                                    fillRect(setPx, headX + 1, headY + 1, 9, 3, hMid)
                                    fillRect(setPx, headX + 3, headY + 1, 6, 2, hLight)
                                    fillRect(setPx, headX - 2, headY - 1, 3, 3, hLight)
                                    fillRect(setPx, headX - 3, headY - 2, 2, 2, hLight)
                                    fillRect(setPx, headX + 8, headY, 3, 2, hLight)
                                    setPx(headX + 3, headY + 2, 0xFF2E241E.toInt())
                                    setPx(headX + 6, headY + 2, 0xFF2E241E.toInt())
                                    fillRect(setPx, headX + 8, headY + 2, 2, 2, 0xFFD97706.toInt())
                                }
                                headWoodSpecies == 2 -> {
                                    // Ironwood Ridge Casque: dense slate-ironwood helmet with twin forward horn ridges & reinforced nasal guard
                                    fillRect(setPx, headX + 1, headY, 9, 4, hMid)
                                    fillRect(setPx, headX + 2, headY, 6, 2, hLight)
                                    fillRect(setPx, headX + 2, headY - 2, 2, 2, hDark)
                                    fillRect(setPx, headX + 6, headY - 2, 3, 2, hLight)
                                    setPx(headX + 8, headY - 3, 0xFFCBD5E1.toInt())
                                    fillRect(setPx, headX + 9, headY + 2, 2, 4, hLight)
                                    fillRect(setPx, headX + 1, headY + 4, 3, 5, hDark)
                                    setPx(headX + 2, headY + 5, 0xFFCBD5E1.toInt())
                                }
                                headDef?.id == "mythril_crown" -> {
                                    fillRect(setPx, headX + 1, headY + 2, 9, 2, hMid)
                                    fillRect(setPx, headX + 3, headY + 1, 6, 2, hLight)
                                    fillRect(setPx, headX - 1, headY, 2, 3, hLight)
                                    fillRect(setPx, headX + 8, headY - 1, 2, 3, hLight)
                                    fillRect(setPx, headX + 7, headY + 2, 2, 2, trimBeltArgb)
                                }
                                else -> {
                                    fillRect(setPx, headX + 1, headY, 9, 4, hMid)
                                    fillRect(setPx, headX + 3, headY, 5, 2, hLight)
                                    fillRect(setPx, headX + 9, headY + 2, 2, 3, hLight)
                                    fillRect(setPx, headX + 1, headY + 4, 3, 5, hDark)
                                    fillRect(setPx, headX + 2, headY + 4, 2, 4, hMid)
                                    fillRect(setPx, headX + 2, headY - 2, 6, 2, trimBeltArgb)
                                }
                            }
                        }
                    }
                }

                // -----------------------------------------------------------------
                // LAYER 9: Pauldron, Front Arm & Gauntlet (Z = 9)
                // -----------------------------------------------------------------
                stampOutlinedPart { setPx ->
                    val fMid = furRamp.midHex.toInt()
                    val fLight = furRamp.lightHex.toInt()
                    val pDark = chestArmorRamp.darkHex.toInt()
                    val pMid = chestArmorRamp.midHex.toInt()
                    val pLight = chestArmorRamp.lightHex.toInt()
                    val chestWoodSpecies = chestDef?.woodSpecies

                    val shX = torsoX + 2
                    val shY = torsoY + 1
                    val handX = pose.frontHandX
                    val handY = pose.frontHandY

                    // Articulated Front Arm connecting shoulder to front hand socket
                    val steps = max(abs(handX - shX), abs(handY - shY)).coerceAtLeast(1)
                    for (s in 0..steps) {
                        val t = s.toFloat() / steps.toFloat()
                        val ax = (shX + (handX - shX) * t).roundToInt()
                        val ay = (shY + (handY - shY) * t).roundToInt()
                        fillRect(setPx, ax - 1, ay - 1, limbThickness, 2, fMid)
                        setPx(ax, ay - 1, fLight)
                    }

                    // Bracer / Gauntlet cuff at wrist & hand
                    if (hasEquippedChest) {
                        fillRect(setPx, handX - 2, handY - 1, 3, 3, pMid)
                        fillRect(setPx, handX - 1, handY - 1, 2, 2, pLight)
                    } else {
                        when {
                            pauldronVar == "runic_pauldron" -> {
                                fillRect(setPx, handX - 2, handY - 1, 3, 3, pMid)
                                setPx(handX - 1, handY, fxRamp.lightHex.toInt())
                            }
                            pauldronVar.startsWith("chibi") -> {
                                fillRect(setPx, handX - 2, handY - 1, 3, 3, creamMuzzleArgb)
                                fillRect(setPx, handX - 1, handY, 2, 2, pMid)
                            }
                            pauldronVar != "none" -> {
                                fillRect(setPx, handX - 2, handY - 1, 3, 3, pMid)
                                fillRect(setPx, handX - 1, handY - 1, 2, 2, pLight)
                            }
                            else -> {
                                fillRect(setPx, handX - 1, handY - 1, 3, 3, fLight)
                            }
                        }
                    }

                    // Layered Shoulder Pauldron with species or customization-specific silhouette
                    if (hasEquippedChest) {
                        val pW = 6
                        val pH = 5
                        fillRect(setPx, shX - 2, shY - 1, pW, pH, pMid)
                        fillRect(setPx, shX - 2, shY + pH - 2, pW, 1, pDark)
                        fillRect(setPx, shX - 1, shY - 1, pW - 2, 2, pLight)

                        when (chestWoodSpecies) {
                            0 -> {
                                setPx(shX, shY, pDark)
                                setPx(shX, shY + 1, pDark)
                                fillRect(setPx, shX - 1, shY + pH - 2, pW - 2, 1, 0xFF22C55E.toInt())
                            }
                            1 -> {
                                fillRect(setPx, shX - 3, shY - 1, 2, 2, pLight)
                                setPx(shX, shY + 1, 0xFF2E241E.toInt())
                                fillRect(setPx, shX - 1, shY + pH - 2, pW - 2, 1, 0xFFD97706.toInt())
                            }
                            2 -> {
                                setPx(shX - 2, shY - 2, pLight)
                                setPx(shX + 1, shY - 2, 0xFFCBD5E1.toInt())
                                fillRect(setPx, shX - 1, shY + pH - 2, pW - 2, 1, 0xFFCBD5E1.toInt())
                            }
                            else -> {
                                fillRect(setPx, shX - 1, shY + pH - 2, pW - 2, 1, trimBeltArgb)
                            }
                        }
                    } else if (pauldronVar != "none") {
                        when {
                            pauldronVar == "runic_pauldron" -> {
                                // Crystal Core Mantle: ornate geometric shoulder plate with glowing FX crystal center
                                fillRect(setPx, shX - 2, shY - 2, 6, 5, pMid)
                                fillRect(setPx, shX - 3, shY - 2, 2, 2, pLight)
                                fillRect(setPx, shX - 1, shY - 1, 2, 2, fxRamp.lightHex.toInt())
                                setPx(shX, shY, fxRamp.midHex.toInt())
                                fillRect(setPx, shX - 2, shY + 2, 6, 1, trimBeltArgb)
                            }
                            pauldronVar.startsWith("slender") -> {
                                // Spiked Fin Guard: angular swept shoulder fin with twin vertical spikes
                                fillRect(setPx, shX - 3, shY - 1, 6, 3, pMid)
                                fillRect(setPx, shX - 3, shY - 2, 4, 2, pLight)
                                // Twin vertical shoulder spikes
                                fillRect(setPx, shX - 2, shY - 4, 1, 2, pLight)
                                fillRect(setPx, shX + 1, shY - 3, 1, 2, pLight)
                            }
                            pauldronVar.startsWith("chibi") -> {
                                // Fur-Trimmed Epaulet: rounded shoulder guard bordered by a thick cream-fur roll
                                fillRect(setPx, shX - 2, shY - 1, 5, 3, pLight)
                                fillRect(setPx, shX - 2, shY + 1, 5, 2, creamMuzzleArgb)
                                setPx(shX, shY, trimBeltArgb)
                            }
                            else -> {
                                // Heroic Tiered Vanguard Spaulder: double-layered plate with golden rim
                                fillRect(setPx, shX - 2, shY - 1, 6, 5, pMid)
                                fillRect(setPx, shX - 1, shY - 2, 4, 2, pLight)
                                fillRect(setPx, shX - 2, shY + 1, 6, 1, pDark)
                                fillRect(setPx, shX - 2, shY + 3, 6, 1, trimBeltArgb)
                            }
                        }
                    }
                }

                // -----------------------------------------------------------------
                // LAYER 10: Aura & Weapon FX Motes (Z = 10)
                // -----------------------------------------------------------------
                if (fxVar != "none") {
                    val fxLight = (0xFF shl 24) or (fxRamp.lightHex.toInt() and 0x00FFFFFF)
                    val fxMid = (0xFF shl 24) or (fxRamp.midHex.toInt() and 0x00FFFFFF)
                    val fxDark = (0xFF shl 24) or (fxRamp.darkHex.toInt() and 0x00FFFFFF)
                    val phaseShift = (col + row * 3) % 6

                    fun putFx(x: Int, y: Int, argb: Int) {
                        if (x in 1 until CELL_W - 1 && y in 1 until CELL_H - 1) {
                            cellBuf[y * CELL_W + x] = argb
                        }
                    }

                    when {
                        fxVar == "runic_orbit" -> {
                            // Orbiting Rune Orbs: 3 outlined 2x2 glowing spheres orbiting torso & crown
                            val orbs = arrayOf(
                                intArrayOf(headX - 4, headY + 2 + (phaseShift % 3)),
                                intArrayOf(torsoX + torsoW + 2, torsoY + 1 + ((phaseShift + 2) % 4)),
                                intArrayOf(torsoX - 5, hipY - 3 - (phaseShift % 3))
                            )
                            for (o in orbs) {
                                val ox = o[0]; val oy = o[1]
                                putFx(ox, oy - 1, INK_OUTLINE); putFx(ox + 1, oy - 1, INK_OUTLINE)
                                putFx(ox - 1, oy, INK_OUTLINE); putFx(ox + 2, oy, INK_OUTLINE)
                                putFx(ox - 1, oy + 1, INK_OUTLINE); putFx(ox + 2, oy + 1, INK_OUTLINE)
                                putFx(ox, oy + 2, INK_OUTLINE); putFx(ox + 1, oy + 2, INK_OUTLINE)
                                putFx(ox, oy, fxLight); putFx(ox + 1, oy, fxMid)
                                putFx(ox, oy + 1, fxMid); putFx(ox + 1, oy + 1, fxDark)
                            }
                        }

                        fxVar == "lightning_arc" -> {
                            // Crackling Storm Arcs: jagged diagonal lightning bolts snapping around shoulders & boots
                            val bx = torsoX - 3 - (phaseShift % 2)
                            val by = torsoY - 2 + (phaseShift % 3)
                            putFx(bx, by, fxLight)
                            putFx(bx - 1, by + 1, fxLight)
                            putFx(bx, by + 2, fxMid)
                            putFx(bx - 1, by + 3, fxLight)
                            putFx(bx - 2, by + 4, fxDark)

                            val fx2 = torsoX + torsoW + 2
                            val fy2 = hipY - 4 + (phaseShift % 2)
                            putFx(fx2, fy2, fxLight)
                            putFx(fx2 + 1, fy2 + 1, fxMid)
                            putFx(fx2, fy2 + 2, fxLight)
                            putFx(fx2 + 1, fy2 + 3, fxDark)
                        }

                        fxVar.startsWith("slender") -> {
                            // Crescent Wind Blades: curved 4px wind slash arcs & speed streaks behind character
                            val wx = (torsoX - 5 - (phaseShift % 3)).coerceAtLeast(2)
                            val wy = torsoY + 1 + (phaseShift % 2)
                            putFx(wx + 1, wy, fxMid)
                            putFx(wx, wy + 1, fxLight)
                            putFx(wx, wy + 2, fxLight)
                            putFx(wx + 1, wy + 3, fxMid)
                            // Lower wind streak
                            val wx2 = (torsoX - 6 - ((phaseShift + 1) % 3)).coerceAtLeast(2)
                            val wy2 = hipY - 1
                            putFx(wx2, wy2, fxLight)
                            putFx(wx2 + 1, wy2, fxMid)
                            putFx(wx2 + 2, wy2, fxDark)
                        }

                        fxVar.startsWith("chibi") -> {
                            // Starlight Halo & 4-Point Twinkle Stars
                            val haloY = (headY - 5).coerceAtLeast(1)
                            for (hx in (headX + 2)..(headX + 7)) {
                                putFx(hx, haloY, if ((hx + phaseShift) % 2 == 0) fxLight else fxMid)
                            }
                            // 4-point cross star twinkle
                            val sx = (torsoX + torsoW + 3).coerceAtMost(CELL_W - 3)
                            val sy = torsoY + (phaseShift % 4)
                            putFx(sx, sy, fxLight)
                            putFx(sx - 1, sy, fxMid); putFx(sx + 1, sy, fxMid)
                            putFx(sx, sy - 1, fxMid); putFx(sx, sy + 1, fxMid)
                        }

                        else -> {
                            // Heroic Rising Ember Sparks: diamond ember clusters rising around shoulders & weapon hand
                            val s1x = (headX - 3 - (phaseShift / 2)).coerceIn(2, CELL_W - 3)
                            val s1y = (headY + 4 - (phaseShift % 4)).coerceIn(2, CELL_H - 3)
                            putFx(s1x, s1y, fxLight)
                            putFx(s1x, s1y - 1, fxMid)
                            putFx(s1x, s1y + 1, fxDark)
                            putFx(s1x - 1, s1y, fxMid)

                            val s2x = (torsoX + torsoW + 2 + (phaseShift % 2)).coerceIn(2, CELL_W - 3)
                            val s2y = (torsoY + 3 - (phaseShift % 3)).coerceIn(2, CELL_H - 3)
                            putFx(s2x, s2y, fxLight)
                            putFx(s2x, s2y - 1, fxMid)
                            putFx(s2x + 1, s2y, fxDark)
                        }
                    }
                }

                // Blit 32x48 cellBuf into the master 384x336 sheet
                val cellX0 = col * CELL_W
                val cellY0 = row * CELL_H
                for (ly in 0 until CELL_H) {
                    val srcOff = ly * CELL_W
                    val dstOff = (cellY0 + ly) * SHEET_W + cellX0
                    for (lx in 0 until CELL_W) {
                        sheetPixels[dstOff + lx] = cellBuf[srcOff + lx]
                    }
                }
            }
        }

        val bmp = Bitmap.createBitmap(SHEET_W, SHEET_H, Bitmap.Config.ARGB_8888)
        bmp.setPixels(sheetPixels, 0, SHEET_W, 0, 0, SHEET_W, SHEET_H)
        return bmp.asImageBitmap()
    }

    /**
     * Synthesizes a razor-sharp 16x16 native pixel-art sprite for ANY held tool, weapon, bucket,
     * block stack, seed, or consumable so every item in the game can be visibly held in the
     * character's hand and stowed on their back/hip without blurring.
     */
    fun getOrBuildCrispHeldItemBitmap(
        item: ItemDefinition,
        fluidPayload: FluidContainerPayload? = null
    ): ImageBitmap {
        val fluidKey = if (fluidPayload != null && fluidPayload.amountPixels > 0) {
            "${fluidPayload.fluidType.name}_${fluidPayload.amountPixels / 16}"
        } else "empty"
        val cacheKey = "${item.id}|$fluidKey"
        heldItemBitmapCache[cacheKey]?.let { return it }

        val w = 16
        val h = 16
        val px = IntArray(w * h)

        fun setP(x: Int, y: Int, argb: Int) {
            if (x in 0 until w && y in 0 until h) {
                px[y * w + x] = (0xFF shl 24) or (argb and 0x00FFFFFF)
            }
        }

        fun rect(x0: Int, y0: Int, rw: Int, rh: Int, argb: Int) {
            for (dy in 0 until rh) {
                for (dx in 0 until rw) {
                    setP(x0 + dx, y0 + dy, argb)
                }
            }
        }

        val colRamp = CharacterCatalog.deriveArmorMaterialRamp(item.iconColorHex, item.iconAccentHex)
        val headDark = colRamp.darkHex.toInt()
        val headMid = colRamp.midHex.toInt()
        val headLight = colRamp.lightHex.toInt()

        val woodMid = when (item.woodSpecies) {
            1 -> 0xFFD6C7AE.toInt()
            2 -> 0xFF64748B.toInt()
            else -> 0xFF92400E.toInt()
        }
        val woodLight = when (item.woodSpecies) {
            1 -> 0xFFF5EFE6.toInt()
            2 -> 0xFF94A3B8.toInt()
            else -> 0xFFD97706.toInt()
        }

        when (item.category) {
            ItemCategory.PICKAXE -> {
                // Diagonal shaft from bottom-left (2,13) to top-right (11,4)
                for (i in 0..9) {
                    setP(2 + i, 13 - i, woodMid)
                    setP(3 + i, 13 - i, woodLight)
                }
                // Curved double-pointed pickaxe head at top-right
                rect(8, 2, 5, 2, headMid)
                rect(9, 1, 3, 1, headLight)
                rect(6, 3, 2, 2, headLight)
                rect(5, 4, 2, 1, headMid)
                rect(12, 4, 2, 3, headMid)
                rect(13, 6, 2, 2, headDark)
                setP(11, 3, headLight)
            }

            ItemCategory.AXE -> {
                for (i in 0..9) {
                    setP(2 + i, 13 - i, woodMid)
                    setP(3 + i, 13 - i, woodLight)
                }
                // Broad bearded chopping blade
                rect(9, 2, 4, 5, headMid)
                rect(11, 3, 3, 5, headLight)
                rect(10, 7, 3, 2, headDark)
                rect(7, 2, 2, 2, headDark)
            }

            ItemCategory.SWORD -> {
                // Pommel & grip at bottom-left
                rect(1, 13, 2, 2, headLight)
                for (i in 0..2) {
                    setP(3 + i, 12 - i, woodMid)
                    setP(4 + i, 12 - i, woodLight)
                }
                // Crossguard
                rect(4, 7, 2, 2, headLight)
                rect(7, 10, 2, 2, headDark)
                // Tapered fullered broadsword blade extending to (14,1)
                for (i in 0..7) {
                    val bx = 6 + i
                    val by = 9 - i
                    setP(bx, by, headMid)
                    setP(bx, by - 1, headLight)
                    setP(bx + 1, by, headDark)
                }
                setP(14, 1, headLight)
            }

            ItemCategory.UTILITY_TOOL -> {
                when (item.utilityKind) {
                    UtilityToolKind.SHOVEL -> {
                        for (i in 0..7) {
                            setP(2 + i, 13 - i, woodMid)
                            setP(3 + i, 13 - i, woodLight)
                        }
                        // Wide scoop spade head at top-right
                        rect(9, 2, 5, 5, headMid)
                        rect(10, 1, 4, 2, headLight)
                        rect(13, 2, 2, 4, headLight)
                        rect(9, 6, 4, 1, headDark)
                    }
                    UtilityToolKind.CHISEL -> {
                        for (i in 0..5) {
                            setP(3 + i, 12 - i, woodMid)
                            setP(4 + i, 12 - i, woodLight)
                        }
                        // Precision beveled steel chisel tip
                        rect(8, 6, 2, 2, 0xFFF59E0B.toInt())
                        for (i in 0..4) {
                            setP(9 + i, 6 - i, headMid)
                            setP(10 + i, 6 - i, headLight)
                        }
                    }
                    UtilityToolKind.FISHING_ROD -> {
                        for (i in 0..11) {
                            val rx = 2 + i
                            val ry = 13 - i
                            setP(rx, ry, woodMid)
                            if (i < 6) setP(rx + 1, ry, woodLight)
                        }
                        // Reel & dangling line drop
                        rect(5, 10, 2, 2, 0xFF94A3B8.toInt())
                        setP(14, 3, 0xFFE2E8F0.toInt())
                        setP(14, 4, 0xFFE2E8F0.toInt())
                        setP(14, 5, 0xFFEF4444.toInt())
                    }
                    UtilityToolKind.BUCKET -> {
                        val cfg = item.bucketConfig
                        val sDark = (cfg?.staveDarkHex ?: 0xFF7A4620L).toInt()
                        val sMid = (cfg?.staveMidHex ?: 0xFFB66F36L).toInt()
                        val sLight = (cfg?.staveLightHex ?: 0xFFE6AE68L).toInt()
                        val hoop = (cfg?.hoopColorHex ?: 0xFF334155L).toInt()
                        // Arched bail handle
                        rect(5, 2, 6, 1, hoop)
                        setP(4, 3, hoop); setP(11, 3, hoop)
                        // Bucket body
                        rect(4, 5, 8, 8, sMid)
                        rect(4, 5, 2, 8, sLight)
                        rect(10, 5, 2, 8, sDark)
                        rect(4, 7, 8, 1, hoop)
                        rect(4, 11, 8, 1, hoop)
                        if (fluidPayload != null && fluidPayload.amountPixels > 0 && fluidPayload.fluidType != FluidType.NONE) {
                            rect(5, 5, 6, 2, fluidPayload.fluidType.surfaceColorHex.toInt())
                        }
                    }
                    else -> {
                        rect(4, 4, 8, 8, headMid)
                        rect(4, 4, 8, 2, headLight)
                    }
                }
            }

            else -> {
                // Compact 8x8 held block/material/consumable cube in hand
                rect(4, 5, 7, 7, headMid)
                rect(4, 5, 7, 2, headLight)
                rect(4, 5, 2, 7, headLight)
                rect(9, 7, 2, 5, headDark)
                rect(5, 10, 6, 2, headDark)
            }
        }

        // Auto-outline all non-empty pixels with 1px #14181F so the tool stands out cleanly against any background
        val outlined = px.copyOf()
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (px[y * w + x] != 0) continue
                val adj = (x > 0 && px[y * w + x - 1] != 0) ||
                    (x < w - 1 && px[y * w + x + 1] != 0) ||
                    (y > 0 && px[(y - 1) * w + x] != 0) ||
                    (y < h - 1 && px[(y + 1) * w + x] != 0)
                if (adj) {
                    outlined[y * w + x] = INK_OUTLINE
                }
            }
        }

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(outlined, 0, w, 0, 0, w, h)
        val img = bmp.asImageBitmap()
        if (heldItemBitmapCache.size >= 48) {
            val first = heldItemBitmapCache.keys.firstOrNull()
            if (first != null) heldItemBitmapCache.remove(first)
        }
        heldItemBitmapCache[cacheKey] = img
        return img
    }

    /**
     * Renders the character's stowed back/hip equipment (explorer pack, bedroll, and holstered
     * secondary hotbar tool/weapon) behind the character sprite, then draws the character frame,
     * the articulated active tool in the front hand socket, and a crisp front-hand grip cap over the shaft.
     */
    fun DrawScope.drawBeastfolkWithEquipment(
        sheet: ImageBitmap,
        customization: CharacterCustomization,
        equippedArmor: EquippedArmorState?,
        animState: CharacterAnimationState,
        frameIndex: Int,
        footCenterX: Float,
        footBottomY: Float,
        drawWidthPx: Float,
        drawHeightPx: Float,
        facing: Int,
        activeItem: ItemDefinition? = null,
        activeFluidPayload: FluidContainerPayload? = null,
        stowedBackItem: ItemDefinition? = null,
        isSwinging: Boolean = false,
        aimAngleRad: Float = 0f,
        easedSwingPhase: Float = 0f,
        lungeImpulse: Float = 0f,
        arcDegrees: Float = 65f,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
        torsoLeanDeg: Float = 0f
    ) {
        val dirSign = if (facing < 0) -1f else 1f
        val sockets = getHandSocketWorldOffset(animState, frameIndex)
        val pixelUnit = (drawHeightPx / CELL_H.toFloat()).coerceAtLeast(1f)

        // 1. Stowed Back / Hip Offhand Gear (rendered behind the character torso so it never clutters the chest)
        val backItem = stowedBackItem
        if (backItem != null && backItem.id != activeItem?.id) {
            val backBmp = getOrBuildCrispHeldItemBitmap(backItem)
            val stowedSizePx = (14f * pixelUnit).roundToInt().coerceAtLeast(8)
            val packX = footCenterX + dirSign * (sockets.backPackNormX * drawWidthPx)
            val packY = footBottomY + (sockets.backPackNormY * drawHeightPx)
            withTransform({
                scale(scaleX = -dirSign, scaleY = 1f, pivot = Offset(packX, packY))
                rotate(degrees = -28f, pivot = Offset(packX, packY))
            }) {
                drawImage(
                    image = backBmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(backBmp.width, backBmp.height),
                    dstOffset = IntOffset(
                        (packX - stowedSizePx * 0.5f).roundToInt(),
                        (packY - stowedSizePx * 0.65f).roundToInt()
                    ),
                    dstSize = IntSize(stowedSizePx, stowedSizePx),
                    filterQuality = FilterQuality.None
                )
            }
        } else {
            // Compact explorer leather bedroll/satchel on the hip/lower back
            val hipX = footCenterX + dirSign * (sockets.hipHolsterNormX * drawWidthPx)
            val hipY = footBottomY + (sockets.hipHolsterNormY * drawHeightPx)
            val pW = 3.2f * pixelUnit
            val pH = 4.2f * pixelUnit
            drawRect(
                color = Color(0xFF14181F),
                topLeft = Offset(hipX - pW * 0.5f - pixelUnit, hipY - pH * 0.5f - pixelUnit),
                size = Size(pW + pixelUnit * 2f, pH + pixelUnit * 2f)
            )
            drawRect(
                color = Color(0xFF78350F),
                topLeft = Offset(hipX - pW * 0.5f, hipY - pH * 0.5f),
                size = Size(pW, pH)
            )
            drawRect(
                color = Color(0xFFF59E0B),
                topLeft = Offset(hipX - pW * 0.25f, hipY - pixelUnit * 0.5f),
                size = Size(pixelUnit * 1.4f, pixelUnit * 1.4f)
            )
        }

        // 2. Main 10-Layer Beastfolk Explorer Character Frame
        with(AssetSpriteManager) {
            drawCharacterFrame(
                sheet = sheet,
                animState = animState,
                frameIndex = frameIndex,
                footCenterX = footCenterX,
                footBottomY = footBottomY,
                drawWidthPx = drawWidthPx,
                drawHeightPx = drawHeightPx,
                facing = facing,
                scaleX = scaleX,
                scaleY = scaleY,
                torsoLeanDeg = torsoLeanDeg
            )
        }

        // 3. Articulated Active Held Tool / Weapon / Gear in Front Hand Socket + Foreground Hand Grip Cap
        if (activeItem != null) {
            val heldBmp = getOrBuildCrispHeldItemBitmap(activeItem, activeFluidPayload)
            val baseHandX = footCenterX + dirSign * (sockets.handNormX * drawWidthPx)
            val baseHandY = footBottomY + (sockets.handNormY * drawHeightPx)

            val arcSpanDeg = (arcDegrees * 1.12f).coerceIn(72f, 138f)
            val localAimDeg = if (isSwinging) {
                val aimDx = cos(aimAngleRad) * dirSign
                val aimDy = sin(aimAngleRad)
                kotlin.math.atan2(aimDy, aimDx.coerceAtLeast(-0.35f)) * (180f / PI.toFloat())
            } else {
                // Rest carry angle held cleanly forward and clear of the torso
                when (activeItem.category) {
                    ItemCategory.SWORD -> -12f
                    ItemCategory.PICKAXE, ItemCategory.AXE -> -6f
                    else -> 4f
                }
            }
            val swingSweepDeg = if (isSwinging) {
                (-0.56f + easedSwingPhase * 1.12f) * arcSpanDeg
            } else 0f

            val localToolRotDeg = localAimDeg + swingSweepDeg + 38f
            val reachExtendPx = if (isSwinging) (3.8f * pixelUnit * lungeImpulse) else 0f
            val radLocal = (localAimDeg + swingSweepDeg) * (PI.toFloat() / 180f)
            val handX = baseHandX + dirSign * cos(radLocal) * reachExtendPx
            val handY = baseHandY + sin(radLocal) * reachExtendPx

            val toolScaleTiles = when (activeItem.category) {
                ItemCategory.PICKAXE, ItemCategory.AXE, ItemCategory.SWORD -> 17.5f
                ItemCategory.UTILITY_TOOL -> if (activeItem.utilityKind == UtilityToolKind.FISHING_ROD) 19f else 16f
                else -> 13.5f
            }
            val toolSizePx = (toolScaleTiles * pixelUnit * (1f + 0.08f * lungeImpulse)).roundToInt().coerceAtLeast(10)

            withTransform({
                scale(scaleX = dirSign, scaleY = 1f, pivot = Offset(handX, handY))
                rotate(degrees = localToolRotDeg, pivot = Offset(handX, handY))
            }) {
                drawImage(
                    image = heldBmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(heldBmp.width, heldBmp.height),
                    dstOffset = IntOffset(
                        (handX - toolSizePx * 0.22f).roundToInt(),
                        (handY - toolSizePx * 0.78f).roundToInt()
                    ),
                    dstSize = IntSize(toolSizePx, toolSizePx),
                    filterQuality = FilterQuality.None
                )
            }

            // 4. Foreground Front-Hand / Gauntlet Grip Cap wrapped over the tool handle
            val palettes = CharacterCatalog.resolveCharacterPalettes(customization)
            val chestDef = equippedArmor?.chest?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
            val hasGauntlet = chestDef != null || (customization.parts["pauldron_bracers"] ?: "none") != "none"
            val gripColor = if (hasGauntlet) {
                val ramp = chestDef?.let { CharacterCatalog.deriveArmorMaterialRamp(it.iconColorHex, it.iconAccentHex) } ?: palettes.armor
                Color(ramp.lightHex)
            } else {
                Color(palettes.fur.lightHex)
            }
            val gripInner = pixelUnit * 2.2f
            val gripOuter = gripInner + pixelUnit * 1.8f
            drawRect(
                color = Color(0xFF14181F),
                topLeft = Offset(handX - gripOuter * 0.5f, handY - gripOuter * 0.5f),
                size = Size(gripOuter, gripOuter)
            )
            drawRect(
                color = gripColor,
                topLeft = Offset(handX - gripInner * 0.5f, handY - gripInner * 0.5f),
                size = Size(gripInner, gripInner)
            )
        }
    }
}
