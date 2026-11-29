package com.terraforge.excavation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.terraforge.excavation.model.GameScreenState
import com.terraforge.excavation.ui.components.ChiselZoomModal
import com.terraforge.excavation.ui.components.ContainerModal
import com.terraforge.excavation.ui.components.FullScreenMapModal
import com.terraforge.excavation.ui.components.GameDrawerModal
import com.terraforge.excavation.ui.components.WorldLoadingScreen
import com.terraforge.excavation.ui.screens.CharacterCreatorScreen
import com.terraforge.excavation.ui.screens.GameplayScreen
import com.terraforge.excavation.ui.screens.TitleMenuScreen
import com.terraforge.excavation.ui.theme.TerraForgeTheme
import com.terraforge.excavation.viewmodel.GameViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TerraForgeTheme {
                AutoLandscapeStage {
                    TerraForgeRootApp()
                }
            }
        }
    }
}

/**
 * Automatically rotates the game stage 90° into true widescreen landscape whenever the host
 * emulator/device viewport is in portrait (maxWidth < maxHeight), while preserving exact
 * pointer/touch coordinate mapping and full-bleed widescreen proportions.
 */
@Composable
fun AutoLandscapeStage(
    content: @Composable () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0604))
            .safeDrawingPadding()
    ) {
        val isPortraitViewport = constraints.maxWidth < constraints.maxHeight
        if (isPortraitViewport) {
            Box(
                modifier = Modifier
                    .layout { measurable, incomingConstraints ->
                        val landscapeWidth = incomingConstraints.maxHeight
                        val landscapeHeight = incomingConstraints.maxWidth
                        val childConstraints = Constraints.fixed(
                            width = landscapeWidth,
                            height = landscapeHeight
                        )
                        val placeable = measurable.measure(childConstraints)
                        layout(incomingConstraints.maxWidth, incomingConstraints.maxHeight) {
                            val offsetX = (incomingConstraints.maxWidth - landscapeWidth) / 2
                            val offsetY = (incomingConstraints.maxHeight - landscapeHeight) / 2
                            placeable.place(offsetX, offsetY)
                        }
                    }
                    .graphicsLayer {
                        rotationZ = 90f
                    }
            ) {
                content()
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}

@Composable
fun TerraForgeRootApp(
    gameViewModel: GameViewModel = viewModel()
) {
    val uiState by gameViewModel.uiState.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        when (uiState.screenState) {
            GameScreenState.TITLE_MENU -> {
                TitleMenuScreen(
                    characterCustomization = uiState.characterCustomization,
                    hasSavedWorld = uiState.hasSavedWorld,
                    savedWorldName = uiState.savedWorldName,
                    worldNameInput = uiState.worldNameInput,
                    seedInput = uiState.seedInput,
                    uiScalePercent = uiState.uiScalePercent,
                    onChangeWorldNameInput = gameViewModel::setWorldNameInput,
                    onChangeSeedInput = gameViewModel::setSeedInput,
                    onChangeUiScalePercent = gameViewModel::setUiScalePercent,
                    onOpenCharacterCreator = gameViewModel::openCharacterCreator,
                    onResumeSavedWorld = gameViewModel::resumeSavedWorld,
                    onGenerateNewWorld = { gameViewModel.generateAndLaunchNewWorld() }
                )
            }

            GameScreenState.CHARACTER_CREATOR -> {
                CharacterCreatorScreen(
                    initialCustomization = uiState.characterCustomization,
                    onSaveAndExit = gameViewModel::saveCharacterCustomizationAndExit
                )
            }

            GameScreenState.SETTLING_WATER -> {
                WorldLoadingScreen(
                    worldName = uiState.worldName,
                    worldSeed = uiState.worldSeed,
                    progress = uiState.settlingProgress,
                    stageLabel = uiState.settlingStageLabel
                )
            }

            GameScreenState.PLAYING -> {
                BackHandler(
                    enabled = uiState.activeDrawerTab == null &&
                        !uiState.isFullMapOpen &&
                        !uiState.isChiselModalOpen &&
                        uiState.activeContainerKey == null
                ) {
                    gameViewModel.saveAndQuitToTitle()
                }

                GameplayScreen(
                    uiState = uiState,
                    viewModel = gameViewModel
                )

                if (uiState.activeDrawerTab != null) {
                    GameDrawerModal(
                        uiState = uiState,
                        viewModel = gameViewModel,
                        onClose = { gameViewModel.openDrawerTab(null) }
                    )
                }

                if (uiState.isChiselModalOpen) {
                    ChiselZoomModal(
                        uiState = uiState,
                        viewModel = gameViewModel,
                        onClose = { gameViewModel.toggleChiselModal() }
                    )
                }

                if (uiState.isFullMapOpen) {
                    FullScreenMapModal(
                        uiState = uiState,
                        viewModel = gameViewModel,
                        onClose = { gameViewModel.setFullMapOpen(false) }
                    )
                }

                if (uiState.activeContainerKey != null) {
                    ContainerModal(
                        uiState = uiState,
                        viewModel = gameViewModel,
                        onClose = { gameViewModel.closeContainerModal() }
                    )
                }
            }
        }
    }
}
