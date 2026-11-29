package com.terraforge.excavation.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.terraforge.excavation.R
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.engine.AssetSpriteManager
import com.terraforge.excavation.engine.AssetSpriteManager.drawCharacterFrame
import com.terraforge.excavation.engine.WorldEngine
import com.terraforge.excavation.model.CharacterAnimationState
import com.terraforge.excavation.model.CharacterCustomization
import com.terraforge.excavation.ui.theme.TerraForgeColors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CharacterMiniPreview(
    customization: CharacterCustomization,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sheet = remember(customization) {
        AssetSpriteManager.getTintedCharacterSheet(context, customization)
    }
    val infiniteTransition = rememberInfiniteTransition(label = "mini_preview_idle")
    val frameFloat by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "idle_frame"
    )

    Canvas(modifier = modifier.size(width = 40.dp, height = 44.dp)) {
        if (sheet != null) {
            drawCharacterFrame(
                sheet = sheet,
                animState = CharacterAnimationState.IDLE,
                frameIndex = frameFloat.toInt(),
                footCenterX = size.width * 0.5f,
                footBottomY = size.height - 2.dp.toPx(),
                drawWidthPx = size.width * 0.9f,
                drawHeightPx = size.height * 1.45f,
                facing = 1
            )
        }
    }
}

@Composable
fun TitleMenuScreen(
    characterCustomization: CharacterCustomization,
    hasSavedWorld: Boolean,
    savedWorldName: String,
    worldNameInput: String,
    seedInput: String,
    uiScalePercent: Int,
    onChangeWorldNameInput: (String) -> Unit,
    onChangeSeedInput: (String) -> Unit,
    onChangeUiScalePercent: (Int) -> Unit,
    onOpenCharacterCreator: () -> Unit,
    onResumeSavedWorld: () -> Unit,
    onGenerateNewWorld: () -> Unit
) {
    val context = LocalContext.current
    val dayBg = remember { AssetSpriteManager.loadImageBitmap(context, AssetSpriteManager.START_MENU_DAY_BG) }
    val nightBg = remember { AssetSpriteManager.loadImageBitmap(context, AssetSpriteManager.START_MENU_NIGHT_BG) }

    var menuTime by remember { mutableFloatStateOf(0.18f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(50L)
            menuTime = (menuTime + 50f * 0.000015f) % 1.0f
        }
    }

    val sunBrightness = WorldEngine.computeSunBrightness(menuTime)
    val normalizedDay = ((sunBrightness - 0.22f) / (1.0f - 0.22f)).coerceIn(0f, 1f)
    val smoothDay = normalizedDay * normalizedDay * (3f - 2f * normalizedDay)
    val nightBlend = (1f - smoothDay).coerceIn(0f, 1f)
    val twilightAlpha = ((1f - abs(nightBlend - 0.5f) * 2.2f).coerceAtLeast(0f)) * 0.16f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TerraForgeColors.DeepVoid)
    ) {
        // Pixel-art forest cave daytime + twilight cross-fade background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            if (dayBg != null) {
                drawImage(
                    image = dayBg,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(dayBg.width, dayBg.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(w, h),
                    filterQuality = FilterQuality.None
                )
            }
            if (nightBg != null && nightBlend > 0.01f) {
                drawImage(
                    image = nightBg,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(nightBg.width, nightBg.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(w, h),
                    alpha = nightBlend,
                    filterQuality = FilterQuality.None
                )
            }
            if (twilightAlpha > 0.005f) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFB923C).copy(alpha = twilightAlpha),
                            Color(0xFFBE185D).copy(alpha = twilightAlpha * 0.5f),
                            Color.Transparent
                        )
                    )
                )
            }
        }

        // Centered Warm Parchment & Leather Start Menu Card
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                shape = RoundedCornerShape(16.dp),
                color = TerraForgeColors.ParchmentSurface.copy(alpha = 0.94f),
                border = BorderStroke(2.dp, TerraForgeColors.LeatherBorder),
                shadowElevation = 14.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.title_terraforge),
                        style = MaterialTheme.typography.headlineMedium,
                        color = TerraForgeColors.InkPrimary,
                        textAlign = TextAlign.Center
                    )

                    // Character Creator Launcher Row
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenCharacterCreator)
                            .testTag("open_character_creator_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = TerraForgeColors.ParchmentSlot,
                        border = BorderStroke(1.5.dp, TerraForgeColors.LeatherBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 42.dp, height = 46.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(TerraForgeColors.ParchmentSurface)
                                        .border(1.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CharacterMiniPreview(customization = characterCustomization)
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.character_creator_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TerraForgeColors.InkPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.character_creator_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TerraForgeColors.InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.character_creator_title),
                                tint = TerraForgeColors.WaxRuby,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Resume Saved World Button
                    if (hasSavedWorld) {
                        Button(
                            onClick = onResumeSavedWorld,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("resume_saved_world_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TerraForgeColors.WaxRuby,
                                contentColor = TerraForgeColors.CreamHighlight
                            ),
                            border = BorderStroke(1.5.dp, TerraForgeColors.LeatherBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.load_world_format, savedWorldName),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }

                    // Generate New World Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = TerraForgeColors.ParchmentSlot,
                        border = BorderStroke(1.5.dp, TerraForgeColors.LeatherBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.generate_new_world),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TerraForgeColors.InkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.blank_random_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TerraForgeColors.InkSecondary
                                )
                            }

                            // World Name & 5-Digit Seed Inputs
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // World Name Input + Randomizer
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(TerraForgeColors.CreamHighlight)
                                            .border(1.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (worldNameInput.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.optional_world_name),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TerraForgeColors.InkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = worldNameInput,
                                            onValueChange = onChangeWorldNameInput,
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = TerraForgeColors.InkPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            cursorBrush = SolidColor(TerraForgeColors.WaxRuby),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("world_name_input")
                                        )
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onChangeWorldNameInput(GameRegistry.generateRandomWorldName()) }
                                            .testTag("randomize_world_name_button"),
                                        shape = RoundedCornerShape(8.dp),
                                        color = TerraForgeColors.ParchmentSurface,
                                        border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = stringResource(R.string.roll_random_world_name),
                                                tint = TerraForgeColors.InkPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }

                                // Seed Input + Randomizer
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(TerraForgeColors.CreamHighlight)
                                            .border(1.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (seedInput.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.optional_seed),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TerraForgeColors.InkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = seedInput,
                                            onValueChange = { raw ->
                                                onChangeSeedInput(raw.filter { it.isDigit() }.take(7))
                                            },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            textStyle = MaterialTheme.typography.labelLarge.copy(
                                                color = TerraForgeColors.InkPrimary
                                            ),
                                            cursorBrush = SolidColor(TerraForgeColors.WaxRuby),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("seed_input")
                                        )
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onChangeSeedInput(GameRegistry.rollRandomFiveDigitSeed().toString()) }
                                            .testTag("randomize_seed_button"),
                                        shape = RoundedCornerShape(8.dp),
                                        color = TerraForgeColors.ParchmentSurface,
                                        border = BorderStroke(1.dp, TerraForgeColors.LeatherBorder)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = stringResource(R.string.roll_random_seed),
                                                tint = TerraForgeColors.InkPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = onGenerateNewWorld,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("generate_world_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TerraForgeColors.WaxRuby,
                                    contentColor = TerraForgeColors.CreamHighlight
                                ),
                                border = BorderStroke(1.5.dp, TerraForgeColors.LeatherBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.generate_and_launch),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }

                    // UI Scale Slider Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = TerraForgeColors.ParchmentSlot,
                        border = BorderStroke(1.5.dp, TerraForgeColors.LeatherBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.ui_scale_label),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TerraForgeColors.InkPrimary
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${uiScalePercent}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TerraForgeColors.WaxRuby
                                    )
                                    if (uiScalePercent != 100) {
                                        Text(
                                            text = stringResource(R.string.reset_label),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TerraForgeColors.InkPrimary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(TerraForgeColors.ParchmentSurface)
                                                .border(1.dp, TerraForgeColors.LeatherBorder, RoundedCornerShape(4.dp))
                                                .clickable { onChangeUiScalePercent(100) }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Slider(
                                value = uiScalePercent.toFloat(),
                                onValueChange = { onChangeUiScalePercent((it / 5f).roundToInt() * 5) },
                                valueRange = 60f..140f,
                                steps = 15,
                                colors = SliderDefaults.colors(
                                    thumbColor = TerraForgeColors.WaxRuby,
                                    activeTrackColor = TerraForgeColors.WaxRuby,
                                    inactiveTrackColor = TerraForgeColors.ParchmentSurface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .testTag("ui_scale_slider")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WorldLoadingScreen(
    worldName: String,
    worldSeed: Int,
    progress: Float
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TerraForgeColors.InkPrimary)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = TerraForgeColors.ParchmentSurface,
            border = BorderStroke(2.dp, TerraForgeColors.LeatherBorder)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = worldName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TerraForgeColors.InkPrimary
                )
                Text(
                    text = "Seed #$worldSeed · ${stringResource(R.string.world_loading_title)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TerraForgeColors.InkSecondary,
                    textAlign = TextAlign.Center
                )
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    color = TerraForgeColors.WaxRuby,
                    trackColor = TerraForgeColors.ParchmentSlot
                )
            }
        }
    }
}
