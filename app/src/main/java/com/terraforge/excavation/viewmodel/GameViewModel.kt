package com.terraforge.excavation.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.terraforge.excavation.data.FurnitureRegistry
import com.terraforge.excavation.data.GameRegistry
import com.terraforge.excavation.engine.AmbientWildlifeEngine
import com.terraforge.excavation.engine.ChunkRenderer
import com.terraforge.excavation.engine.ParallaxBackgroundEngine
import com.terraforge.excavation.engine.ResolvedSwingStats
import com.terraforge.excavation.engine.WeatherAmbientEngine
import com.terraforge.excavation.engine.WorldBuffers
import com.terraforge.excavation.engine.WorldEngine
import com.terraforge.excavation.engine.WorldParityEngine
import com.terraforge.excavation.engine.WorldSaveStorage
import com.terraforge.excavation.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.*
import kotlin.random.Random

data class TerraForgeUiState(
    val screenState: GameScreenState = GameScreenState.TITLE_MENU,
    val worldNameInput: String = "",
    val seedInput: String = "",
    val worldName: String = "Verdant Hollow",
    val worldSeed: Int = 42815,
    val uiScalePercent: Int = 100,
    val hasSavedWorld: Boolean = false,
    val savedWorldName: String = "",
    val characterCustomization: CharacterCustomization = CharacterCustomization(),
    val player: PlayerState = PlayerState(),
    val inventory: List<InventorySlot?> = GameRegistry.createStarterInventory(),
    val selectedHotbarIdx: Int = 0,
    val forceStrikeWithNonTool: Boolean = false,
    val activeDrawerTab: DrawerTab? = null,
    val isFullMapOpen: Boolean = false,
    val isChiselModalOpen: Boolean = false,
    val chiselFocusTx: Int = WORLD_WIDTH / 2,
    val chiselFocusTy: Int = 55,
    val activeContainerKey: String? = null,
    val activeContainerBlockId: BlockId = BlockId.CHEST,
    val activeContainerSpecies: Int = 0,
    val activeContainerTitle: String = "Oak Chest",
    val containerStorage: Map<String, List<InventorySlot?>> = emptyMap(),
    val currentBiome: BiomeId = BiomeId.GRASSLANDS,
    val activeWeather: WeatherId = WeatherId.CLEAR,
    val isPlayerSheltered: Boolean = false,
    val nearbyStations: List<BlockId> = emptyList(),
    val cameraZoom: Float = 1.65f,
    val worldTime: Float = 0.14f,
    val unlockedWorldTier: Int = 0,
    val defeatedBossIds: List<String> = emptyList(),
    val settlingProgress: Float = 0f,
    val settlingStageLabel: String = "Carving Strata & 3–5 Block Sandstone Buffer",
    val bannerAlert: BannerAlert? = null,
    val worldRevision: Int = 0
)

private const val ENABLE_ENEMY_SPAWNING = false

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(TerraForgeUiState())
    val uiState: StateFlow<TerraForgeUiState> = _uiState.asStateFlow()

    // High-frequency 60 FPS frame ticker read ONLY inside the World Canvas draw scope
    private val _frameTick = MutableStateFlow(0L)
    val frameTick: StateFlow<Long> = _frameTick.asStateFlow()

    var worldBuffers: WorldBuffers = WorldBuffers()
        private set

    // Live 60 FPS player & simulation state (avoids full Compose HUD recomposition every 16ms)
    var livePlayer: PlayerState = PlayerState()
        private set
    var liveWorldTime: Float = 0.14f
        private set
    var hazeExposure: Float = 0f
        private set
    var liveViewportWorldW: Float = 420f
        private set
    var liveViewportWorldH: Float = 240f
        private set

    val enemies = mutableListOf<EnemyEntity>()
    val combatParticles = mutableListOf<CombatParticleEntity>()
    val skyRainDrops = mutableListOf<SkyRainDropEntity>()
    val droppedPixels = mutableListOf<DroppedPixelEntity>()
    val fallingTrees = mutableListOf<FallingTreeEntity>()
    val floatingTexts = mutableListOf<FloatingTextEntity>()
    val swingTraces = mutableListOf<SwingArcTrace>()
    val wholeBlockDamageMap = HashMap<Int, WholeBlockDamageRecord>()
    var activeBobber: FishingBobberState? = null
        private set

    // Thumbstick inputs
    private var moveThumbX: Float = 0f
    private var moveThumbY: Float = 0f
    private var attackActive: Boolean = false
    private var attackAimAngle: Float = 0f
    private var attackTargetWorldX: Float = 0f
    private var attackTargetWorldY: Float = 0f

    private var lastActionTimeMs: Long = 0L
    private var simAccumulator32Ms: Long = 0L
    private var fluidTickCounter: Int = 0
    private var enemySpawnTimerMs: Long = 8000L
    private var saplingGrowthTimerMs: Long = 0L
    private var grassSpreadTimerMs: Long = 0L
    private var coyoteTimerMs: Long = 0L
    private var bannerClearTimeMs: Long = 0L
    private var lastLitPlayerTx: Int = -1
    private var lastLitPlayerTy: Int = -1
    private var lastLitSunBrightness: Float = -1f
    private var hudSyncCounter: Int = 0
    private val saveMutex = Mutex()

    init {
        loadPersistedProfile()
        startGameLoop()
    }

    fun updateViewportWorldBounds(worldW: Float, worldH: Float) {
        if (worldW > 32f && worldH > 32f) {
            liveViewportWorldW = worldW
            liveViewportWorldH = worldH
        }
    }

    private fun loadPersistedProfile() {
        val ctx = getApplication<Application>()
        val loadedCustom = WorldSaveStorage.loadCharacterCustomization(ctx)
        val hasSave = WorldSaveStorage.hasSavedWorld(ctx)
        val savedName = WorldSaveStorage.getSavedWorldName(ctx)
        val uiScale = WorldSaveStorage.loadUiScalePercent(ctx)

        _uiState.update {
            it.copy(
                characterCustomization = loadedCustom,
                hasSavedWorld = hasSave && savedName.isNotEmpty(),
                savedWorldName = savedName,
                uiScalePercent = uiScale
            )
        }
    }

    fun setWorldNameInput(name: String) {
        _uiState.update { it.copy(worldNameInput = name) }
    }

    fun setSeedInput(seed: String) {
        _uiState.update { it.copy(seedInput = seed) }
    }

    fun setUiScalePercent(percent: Int) {
        val clamped = percent.coerceIn(60, 140)
        WorldSaveStorage.saveUiScalePercent(getApplication(), clamped)
        _uiState.update { it.copy(uiScalePercent = clamped) }
    }

    fun openCharacterCreator() {
        _uiState.update { it.copy(screenState = GameScreenState.CHARACTER_CREATOR) }
    }

    fun saveCharacterCustomizationAndExit(next: CharacterCustomization) {
        WorldSaveStorage.saveCharacterCustomization(getApplication(), next)
        _uiState.update {
            it.copy(
                characterCustomization = next,
                screenState = GameScreenState.TITLE_MENU
            )
        }
    }

    fun generateAndLaunchNewWorld(seedOverride: Int? = null, nameOverride: String? = null) {
        val s = _uiState.value
        val finalSeed = seedOverride ?: s.seedInput.trim().toIntOrNull()?.let { abs(it) }?.takeIf { it > 0 }
            ?: GameRegistry.rollRandomFiveDigitSeed()
        val finalName = nameOverride?.takeIf { it.isNotBlank() }
            ?: s.worldNameInput.trim().takeIf { it.isNotEmpty() }
            ?: GameRegistry.generateRandomWorldName()

        _uiState.update {
            it.copy(
                screenState = GameScreenState.SETTLING_WATER,
                worldName = finalName,
                worldSeed = finalSeed,
                settlingProgress = 0.08f,
                settlingStageLabel = "Carving Strata & 3–5 Block Sandstone Buffer",
                activeDrawerTab = null,
                isFullMapOpen = false,
                isChiselModalOpen = false,
                activeContainerKey = null
            )
        }

        viewModelScope.launch {
            delay(40)
            ChunkRenderer.clearAllCaches()
            val generated = withContext(Dispatchers.Default) {
                WorldEngine.generateWorld(finalSeed) { progress, stageLabel ->
                    _uiState.update {
                        it.copy(
                            settlingProgress = progress,
                            settlingStageLabel = stageLabel
                        )
                    }
                }
            }
            val spawnTx = (generated.spawnX / TILE_SIZE).roundToInt().coerceIn(0, generated.width - 1)
            val spawnTy = (generated.spawnY / TILE_SIZE).roundToInt().coerceIn(0, generated.height - 1)
            _uiState.update {
                it.copy(
                    settlingProgress = 1.0f,
                    settlingStageLabel = "World Settled & Ready"
                )
            }
            delay(40)

            generated.seedActivePhysicsTiles()
            worldBuffers = generated
            enemies.clear()
            combatParticles.clear()
            skyRainDrops.clear()
            droppedPixels.clear()
            fallingTrees.clear()
            floatingTexts.clear()
            swingTraces.clear()
            wholeBlockDamageMap.clear()
            AmbientWildlifeEngine.clear()
            activeBobber = null

            val startBiome = WorldEngine.getBiomeAtTile(spawnTx, spawnTy, generated.width, generated.height, generated.desertOnWest)
            val globalAvgSurfY = ParallaxBackgroundEngine.computeGlobalAverageSurfaceTileY(generated)
            ParallaxBackgroundEngine.resetTransitionState(startBiome, globalAvgSurfY)

            val starterPlayer = WorldEngine.resolveSafePlayerPosition(
                world = generated,
                player = PlayerState(
                    x = generated.spawnX,
                    y = generated.spawnY,
                    spawnX = generated.spawnX,
                    spawnY = generated.spawnY,
                    onGround = true
                )
            )
            generated.spawnY = starterPlayer.spawnY
            livePlayer = starterPlayer
            liveWorldTime = 0.14f
            hazeExposure = 0f
            coyoteTimerMs = 0L
            grassSpreadTimerMs = 0L
            enemySpawnTimerMs = 4000L
            lastLitPlayerTx = spawnTx
            lastLitPlayerTy = spawnTy
            val startSunB = WorldEngine.computeSunBrightness(liveWorldTime)
            lastLitSunBrightness = startSunB

            withContext(Dispatchers.Default) {
                val appCtx = getApplication<Application>()
                WorldEngine.updateLightingAndExploration(
                    world = generated,
                    playerTx = spawnTx,
                    playerTy = spawnTy,
                    sunBrightness = startSunB,
                    worldTime = liveWorldTime,
                    playerExactX = starterPlayer.x + starterPlayer.width * 0.5f,
                    playerExactY = starterPlayer.y + starterPlayer.height * 0.5f
                )
                ParallaxBackgroundEngine.prewarmAssets(appCtx, startBiome)
                ChunkRenderer.prewarmVisibleChunks(appCtx, generated, spawnTx, spawnTy)
            }

            _uiState.update {
                it.copy(
                    screenState = GameScreenState.PLAYING,
                    player = starterPlayer,
                    inventory = GameRegistry.createStarterInventory(),
                    selectedHotbarIdx = 0,
                    forceStrikeWithNonTool = false,
                    chiselFocusTx = spawnTx,
                    chiselFocusTy = spawnTy,
                    containerStorage = emptyMap(),
                    currentBiome = startBiome,
                    activeWeather = WeatherId.CLEAR,
                    isPlayerSheltered = false,
                    cameraZoom = 1.65f,
                    worldTime = 0.14f,
                    unlockedWorldTier = 0,
                    defeatedBossIds = emptyList(),
                    worldRevision = it.worldRevision + 1,
                    bannerAlert = BannerAlert(
                        title = "Welcome to $finalName",
                        subtitle = "Seed #$finalSeed • 420×360 World • 8×8 Sub-Pixel Carving & 60 FPS Engine",
                        colorHex = 0xFFB52B36
                    )
                )
            }
            bannerClearTimeMs = System.currentTimeMillis() + 4500L
        }
    }

    fun resumeSavedWorld() {
        val ctx = getApplication<Application>()
        _uiState.update {
            it.copy(
                screenState = GameScreenState.SETTLING_WATER,
                settlingProgress = 0.25f,
                settlingStageLabel = "Loading Local World Archive..."
            )
        }
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                WorldSaveStorage.loadWorld(ctx)
            }
            if (loaded == null) {
                generateAndLaunchNewWorld()
                return@launch
            }
            val (w, meta) = loaded
            w.seedActivePhysicsTiles()
            ChunkRenderer.clearAllCaches()
            worldBuffers = w
            enemies.clear()
            combatParticles.clear()
            skyRainDrops.clear()
            droppedPixels.clear()
            fallingTrees.clear()
            floatingTexts.clear()
            swingTraces.clear()
            wholeBlockDamageMap.clear()
            AmbientWildlifeEngine.clear()
            activeBobber = null

            val safeLoadedPlayer = WorldEngine.resolveSafePlayerPosition(w, meta.player)
            w.spawnY = safeLoadedPlayer.spawnY
            livePlayer = safeLoadedPlayer
            liveWorldTime = meta.worldTime
            hazeExposure = 0f
            enemySpawnTimerMs = 4000L

            val pTx = (safeLoadedPlayer.x / TILE_SIZE).roundToInt().coerceIn(0, w.width - 1)
            val pTy = (safeLoadedPlayer.y / TILE_SIZE).roundToInt().coerceIn(0, w.height - 1)
            val startBiome = WorldEngine.getBiomeAtTile(pTx, pTy, w.width, w.height, w.desertOnWest)
            val globalAvgSurfY = ParallaxBackgroundEngine.computeGlobalAverageSurfaceTileY(w)
            ParallaxBackgroundEngine.resetTransitionState(startBiome, globalAvgSurfY)

            val sunB = WorldEngine.computeSunBrightness(liveWorldTime)
            lastLitPlayerTx = pTx
            lastLitPlayerTy = pTy
            lastLitSunBrightness = sunB

            withContext(Dispatchers.Default) {
                WorldEngine.updateLightingAndExploration(
                    world = w,
                    playerTx = pTx,
                    playerTy = pTy,
                    sunBrightness = sunB,
                    worldTime = liveWorldTime,
                    playerExactX = safeLoadedPlayer.x + safeLoadedPlayer.width * 0.5f,
                    playerExactY = safeLoadedPlayer.y + safeLoadedPlayer.height * 0.5f
                )
                ParallaxBackgroundEngine.prewarmAssets(ctx, startBiome)
                ChunkRenderer.prewarmVisibleChunks(ctx, w, pTx, pTy)
            }

            _uiState.update {
                it.copy(
                    screenState = GameScreenState.PLAYING,
                    worldName = meta.worldName,
                    worldSeed = meta.worldSeed,
                    player = safeLoadedPlayer,
                    inventory = meta.inventory.ifEmpty { GameRegistry.createStarterInventory() },
                    selectedHotbarIdx = meta.selectedHotbarIdx.coerceIn(0, 7),
                    cameraZoom = meta.cameraZoom.coerceIn(1.1f, 2.75f),
                    worldTime = meta.worldTime,
                    activeWeather = meta.activeWeather,
                    currentBiome = startBiome,
                    isPlayerSheltered = WeatherAmbientEngine.isPositionSheltered(w, pTx, pTy),
                    unlockedWorldTier = meta.unlockedWorldTier,
                    defeatedBossIds = meta.defeatedBossIds,
                    containerStorage = meta.containerStorage,
                    chiselFocusTx = pTx,
                    chiselFocusTy = pTy,
                    activeDrawerTab = null,
                    isFullMapOpen = false,
                    isChiselModalOpen = false,
                    activeContainerKey = null,
                    hasSavedWorld = true,
                    savedWorldName = meta.worldName,
                    worldRevision = it.worldRevision + 1,
                    bannerAlert = BannerAlert(
                        title = "Resumed ${meta.worldName}",
                        subtitle = "Seed #${meta.worldSeed} loaded from local compressed archive",
                        colorHex = 0xFF166534
                    )
                )
            }
            bannerClearTimeMs = System.currentTimeMillis() + 3500L
        }
    }

    private fun snapshotSaveMetadata(): Pair<WorldBuffers, WorldSaveMetadata> {
        val s = _uiState.value
        val w = worldBuffers
        val metadata = WorldSaveMetadata(
            formatVersion = 2,
            worldName = s.worldName,
            worldSeed = s.worldSeed,
            worldTime = liveWorldTime,
            activeWeather = s.activeWeather,
            desertOnWest = w.desertOnWest,
            player = livePlayer,
            inventory = s.inventory,
            selectedHotbarIdx = s.selectedHotbarIdx,
            cameraZoom = s.cameraZoom,
            unlockedWorldTier = s.unlockedWorldTier,
            defeatedBossIds = s.defeatedBossIds,
            containerStorage = s.containerStorage,
            edgePortals = w.edgePortals.toList()
        )
        return w to metadata
    }

    fun saveWorldNow() {
        val (w, metadata) = snapshotSaveMetadata()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                saveMutex.withLock {
                    WorldSaveStorage.saveWorld(getApplication(), w, metadata)
                }
            }
            if (ok) {
                showBanner("World Saved", "${metadata.worldName} archived locally (GZIP v2)", 0xFF166534)
                _uiState.update {
                    it.copy(
                        player = metadata.player,
                        hasSavedWorld = true,
                        savedWorldName = metadata.worldName
                    )
                }
            } else {
                showBanner("Save Error", "Could not write local world archive", 0xFFB52B36)
            }
        }
    }

    fun autoSaveWorldInBackground() {
        if (_uiState.value.screenState != GameScreenState.PLAYING) return
        val (w, metadata) = snapshotSaveMetadata()
        viewModelScope.launch(Dispatchers.IO) {
            val ok = saveMutex.withLock {
                WorldSaveStorage.saveWorld(getApplication(), w, metadata)
            }
            if (ok) {
                _uiState.update {
                    it.copy(
                        player = metadata.player,
                        hasSavedWorld = true,
                        savedWorldName = metadata.worldName
                    )
                }
            }
        }
    }

    fun deleteSavedWorld() {
        viewModelScope.launch(Dispatchers.IO) {
            saveMutex.withLock {
                WorldSaveStorage.deleteSavedWorld(getApplication())
            }
            _uiState.update {
                it.copy(
                    hasSavedWorld = false,
                    savedWorldName = ""
                )
            }
            showBanner("Save Deleted", "Local world archive removed", 0xFF92400E)
        }
    }

    fun saveAndQuitToTitle() {
        val (w, metadata) = snapshotSaveMetadata()
        _uiState.update {
            it.copy(
                screenState = GameScreenState.TITLE_MENU,
                player = metadata.player,
                hasSavedWorld = true,
                savedWorldName = metadata.worldName,
                activeDrawerTab = null,
                isFullMapOpen = false,
                isChiselModalOpen = false,
                activeContainerKey = null
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            saveMutex.withLock {
                WorldSaveStorage.saveWorld(getApplication(), w, metadata)
            }
        }
    }

    fun quitWithoutSavingToTitle() {
        _uiState.update {
            it.copy(
                screenState = GameScreenState.TITLE_MENU,
                activeDrawerTab = null,
                isFullMapOpen = false,
                isChiselModalOpen = false,
                activeContainerKey = null
            )
        }
    }

    fun showBanner(title: String, subtitle: String, colorHex: Long = 0xFFB52B36) {
        bannerClearTimeMs = System.currentTimeMillis() + 3400L
        _uiState.update {
            it.copy(bannerAlert = BannerAlert(title, subtitle, colorHex))
        }
    }

    fun selectHotbarSlot(idx: Int) {
        _uiState.update {
            val slot = it.inventory.getOrNull(idx)
            val item = slot?.let { sl -> GameRegistry.ITEM_REGISTRY[sl.itemId] }
            val isChisel = item?.utilityKind == UtilityToolKind.CHISEL
            if (item?.utilityKind != UtilityToolKind.FISHING_ROD) {
                activeBobber = null
            }
            it.copy(
                selectedHotbarIdx = idx.coerceIn(0, 7),
                isChiselModalOpen = if (!isChisel) false else it.isChiselModalOpen
            )
        }
    }

    fun toggleForceStrike() {
        _uiState.update { it.copy(forceStrikeWithNonTool = !it.forceStrikeWithNonTool) }
    }

    fun openDrawerTab(tab: DrawerTab?) {
        _uiState.update {
            it.copy(
                player = livePlayer,
                activeDrawerTab = tab,
                isFullMapOpen = false,
                isChiselModalOpen = false,
                activeContainerKey = null
            )
        }
    }

    fun setFullMapOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                player = livePlayer,
                isFullMapOpen = open,
                activeDrawerTab = if (open) null else it.activeDrawerTab,
                isChiselModalOpen = if (open) false else it.isChiselModalOpen
            )
        }
    }

    fun toggleChiselModal() {
        _uiState.update { state ->
            val nextOpen = !state.isChiselModalOpen
            val pTx = ((livePlayer.x + livePlayer.width * 0.5f) / TILE_SIZE).toInt().coerceIn(0, worldBuffers.width - 2)
            val pTy = ((livePlayer.y + livePlayer.height * 0.5f) / TILE_SIZE).toInt().coerceIn(0, worldBuffers.height - 2)
            state.copy(
                player = livePlayer,
                isChiselModalOpen = nextOpen,
                chiselFocusTx = if (nextOpen) pTx else state.chiselFocusTx,
                chiselFocusTy = if (nextOpen) pTy else state.chiselFocusTy
            )
        }
    }

    fun moveChiselFocus(dTx: Int, dTy: Int) {
        _uiState.update { state ->
            val pTx = ((livePlayer.x + livePlayer.width * 0.5f) / TILE_SIZE).toInt()
            val pTy = ((livePlayer.y + livePlayer.height * 0.5f) / TILE_SIZE).toInt()
            val nextTx = (state.chiselFocusTx + dTx).coerceIn((pTx - 3).coerceAtLeast(0), (pTx + 2).coerceAtMost(worldBuffers.width - 2))
            val nextTy = (state.chiselFocusTy + dTy).coerceIn((pTy - 3).coerceAtLeast(0), (pTy + 2).coerceAtMost(worldBuffers.height - 2))
            state.copy(chiselFocusTx = nextTx, chiselFocusTy = nextTy)
        }
    }

    fun centerChiselFocus() {
        _uiState.update { state ->
            val pTx = ((livePlayer.x + livePlayer.width * 0.5f) / TILE_SIZE).toInt().coerceIn(0, worldBuffers.width - 2)
            val pTy = ((livePlayer.y + livePlayer.height * 0.5f) / TILE_SIZE).toInt().coerceIn(0, worldBuffers.height - 2)
            state.copy(chiselFocusTx = pTx, chiselFocusTy = pTy)
        }
    }

    fun sculptWithChisel(tx: Int, ty: Int, px: Int, py: Int, carve: Boolean) {
        val changed = WorldEngine.sculptSubPixelWithChisel(
            world = worldBuffers,
            tx = tx,
            ty = ty,
            px = px,
            py = py,
            carve = carve,
            outFallingTrees = fallingTrees
        )
        if (changed) {
            val pCenterX = livePlayer.x + livePlayer.width * 0.5f
            val pCenterY = livePlayer.y + livePlayer.height * 0.5f
            val pTx = (pCenterX / TILE_SIZE).toInt().coerceIn(0, worldBuffers.width - 1)
            val pTy = (pCenterY / TILE_SIZE).toInt().coerceIn(0, worldBuffers.height - 1)
            WorldEngine.updateLightingAndExploration(
                world = worldBuffers,
                playerTx = pTx,
                playerTy = pTy,
                sunBrightness = WorldEngine.computeSunBrightness(liveWorldTime),
                worldTime = liveWorldTime,
                playerExactX = pCenterX,
                playerExactY = pCenterY
            )
            _frameTick.value += 1L
            _uiState.update { it.copy(worldRevision = it.worldRevision + 1) }
        }
    }

    fun adjustCameraZoom(delta: Float) {
        _uiState.update {
            it.copy(cameraZoom = (it.cameraZoom + delta).coerceIn(1.1f, 2.75f))
        }
    }

    fun setWeatherOverride(weather: WeatherId) {
        val wDef = GameRegistry.WEATHER_REGISTRY[weather]
        showBanner(
            title = "Weather Shift: ${wDef?.name ?: weather.name}",
            subtitle = wDef?.description ?: "",
            colorHex = wDef?.particleColorHex ?: 0xFF38BDF8
        )
        _uiState.update { it.copy(activeWeather = weather) }
    }

    fun updateMovementThumbstick(nx: Float, ny: Float) {
        moveThumbX = nx.coerceIn(-1f, 1f)
        moveThumbY = ny.coerceIn(-1f, 1f)
    }

    fun updateAttackInput(active: Boolean, angleRad: Float, targetWorldX: Float, targetWorldY: Float) {
        attackActive = active
        attackAimAngle = angleRad
        attackTargetWorldX = targetWorldX
        attackTargetWorldY = targetWorldY
    }

    /**
     * Handles direct tap on a world tile (resolving multi-tile prop origins for 1x3 Doors,
     * 2x2 Chests/Crates/Barrels, 3x2 Homestead Beds with sleep-until-dawn, or connected Berry Bushes).
     */
    fun interactWithWorldTile(tx: Int, ty: Int): Boolean {
        if (tx !in 1 until (worldBuffers.width - 1) || ty !in 1 until (worldBuffers.height - 1)) return false
        val s = _uiState.value
        val pCenterX = livePlayer.x + livePlayer.width * 0.5f
        val pCenterY = livePlayer.y + livePlayer.height * 0.5f
        val tileCenterX = (tx + 0.5f) * TILE_SIZE
        val tileCenterY = (ty + 0.5f) * TILE_SIZE
        if (hypot(tileCenterX - pCenterX, tileCenterY - pCenterY) > 6.2f * TILE_SIZE) return false

        val origin = WorldParityEngine.resolvePropOriginTile(worldBuffers, tx, ty)
        val blockId = origin.blockId

        when (blockId) {
            BlockId.DOOR -> {
                val nextOpen = (origin.meta and WorldEngine.DOOR_OPEN_BIT) == 0
                for (dy in 0 until origin.height) {
                    val segTy = origin.originTy - dy
                    if (segTy !in 1 until (worldBuffers.height - 1)) continue
                    for (dx in 0 until origin.width) {
                        val segTx = origin.originTx + dx
                        if (segTx !in 1 until (worldBuffers.width - 1)) continue
                        val segIdx = segTy * worldBuffers.width + segTx
                        if (BlockId.fromInt(worldBuffers.blocks[segIdx]) == BlockId.DOOR) {
                            worldBuffers.floraMeta[segIdx] = WorldParityEngine.packFurnitureMeta(
                                species = origin.species,
                                dx = dx,
                                dy = dy,
                                doorOpen = nextOpen
                            )
                            worldBuffers.markChunkDirtyAtTile(segTx, segTy)
                        }
                    }
                }
                WorldEngine.updateDynamicRoomsAround(worldBuffers, origin.originTx, origin.originTy)
                _frameTick.value += 1L
                return true
            }
            BlockId.CHEST, BlockId.CRATE, BlockId.BARREL -> {
                val key = "${origin.originTx},${origin.originTy}"
                val title = FurnitureRegistry.getContainerDisplayTitle(blockId, origin.species)
                val existing = s.containerStorage[key] ?: List<InventorySlot?>(12) { null }
                _uiState.update {
                    it.copy(
                        player = livePlayer,
                        activeContainerKey = key,
                        activeContainerBlockId = blockId,
                        activeContainerSpecies = origin.species,
                        activeContainerTitle = title,
                        containerStorage = it.containerStorage + (key to existing)
                    )
                }
                return true
            }
            BlockId.BED -> {
                val newSpawnX = (origin.originTx + 1) * TILE_SIZE.toFloat()
                val newSpawnY = ((origin.originTy + 1) * TILE_SIZE.toFloat() - livePlayer.height).coerceAtLeast(2f * TILE_SIZE)
                val sunBrightness = WorldEngine.computeSunBrightness(liveWorldTime)
                if (sunBrightness < 0.48f) {
                    liveWorldTime = 0.02f // Dawn 06:28 AM
                    val regrown = WorldParityEngine.respawnGrasslandsBerryBushes(worldBuffers)
                    livePlayer = livePlayer.copy(
                        spawnX = newSpawnX,
                        spawnY = newSpawnY,
                        hp = livePlayer.maxHp
                    )
                    val subtitle = if (regrown > 0) {
                        "Spawn set • Rested until dawn & $regrown berry bushes regrew"
                    } else {
                        "Spawn set • Rested until dawn & restored full health"
                    }
                    showBanner("Rested Until Dawn", subtitle, 0xFF166534)
                } else {
                    livePlayer = livePlayer.copy(spawnX = newSpawnX, spawnY = newSpawnY)
                    showBanner("Homestead Spawn Point Set", "You will respawn at this Homestead Bed", 0xFF166534)
                }
                _uiState.update {
                    it.copy(player = livePlayer, worldTime = liveWorldTime)
                }
                return true
            }
            BlockId.BERRY_BUSH -> {
                val cluster = WorldParityEngine.resolveConnectedBushTiles(worldBuffers, tx, ty)
                var pickedClusters = 0
                for (bIdx in cluster) {
                    if ((worldBuffers.floraMeta[bIdx] and WorldEngine.BERRY_RIPE_BIT) != 0) {
                        worldBuffers.floraMeta[bIdx] = worldBuffers.floraMeta[bIdx] and WorldEngine.BERRY_RIPE_BIT.inv()
                        worldBuffers.markChunkDirtyAtTile(bIdx % worldBuffers.width, bIdx / worldBuffers.width)
                        pickedClusters++
                    }
                }
                if (pickedClusters > 0) {
                    val yieldCount = Random.nextInt(1, 3) + (pickedClusters / 2)
                    addItemToInventory("wild_berry", yieldCount)
                    floatingTexts.add(
                        FloatingTextEntity(
                            id = "ft_${System.nanoTime()}",
                            x = tileCenterX,
                            y = tileCenterY - 8f,
                            text = "+$yieldCount Wild Berry",
                            colorHex = 0xFFE11D48
                        )
                    )
                    _frameTick.value += 1L
                    return true
                }
            }
            else -> {}
        }
        return false
    }

    fun closeContainerModal() {
        _uiState.update { it.copy(activeContainerKey = null) }
    }

    fun moveContainerSlotToInventory(containerIdx: Int) {
        val s = _uiState.value
        val key = s.activeContainerKey ?: return
        val containerSlots = s.containerStorage[key]?.toMutableList() ?: return
        val slot = containerSlots.getOrNull(containerIdx) ?: return

        val updatedInv = insertSlotIntoList(s.inventory.toMutableList(), slot)
        if (updatedInv != null) {
            containerSlots[containerIdx] = null
            _uiState.update {
                it.copy(
                    inventory = updatedInv,
                    containerStorage = it.containerStorage + (key to containerSlots)
                )
            }
        }
    }

    fun moveInventorySlotToContainer(inventoryIdx: Int) {
        val s = _uiState.value
        val key = s.activeContainerKey ?: return
        val containerSlots = s.containerStorage[key]?.toMutableList() ?: return
        val invSlots = s.inventory.toMutableList()
        val slot = invSlots.getOrNull(inventoryIdx) ?: return

        val updatedContainer = insertSlotIntoList(containerSlots, slot)
        if (updatedContainer != null) {
            invSlots[inventoryIdx] = null
            _uiState.update {
                it.copy(
                    inventory = invSlots,
                    containerStorage = it.containerStorage + (key to updatedContainer)
                )
            }
        }
    }

    fun takeAllFromContainer() {
        val s = _uiState.value
        val key = s.activeContainerKey ?: return
        val containerSlots = s.containerStorage[key]?.toMutableList() ?: return
        var invSlots = s.inventory.toMutableList()

        for (i in containerSlots.indices) {
            val slot = containerSlots[i] ?: continue
            val nextInv = insertSlotIntoList(invSlots, slot)
            if (nextInv != null) {
                invSlots = nextInv.toMutableList()
                containerSlots[i] = null
            }
        }
        _uiState.update {
            it.copy(
                inventory = invSlots,
                containerStorage = it.containerStorage + (key to containerSlots)
            )
        }
    }

    fun storeMatchingToContainer() {
        val s = _uiState.value
        val key = s.activeContainerKey ?: return
        var containerSlots = s.containerStorage[key]?.toMutableList() ?: return
        val invSlots = s.inventory.toMutableList()
        val existingIds = containerSlots.mapNotNull { it?.itemId }.toSet()

        for (i in invSlots.indices) {
            val slot = invSlots[i] ?: continue
            if (slot.itemId in existingIds) {
                val nextCont = insertSlotIntoList(containerSlots, slot)
                if (nextCont != null) {
                    containerSlots = nextCont.toMutableList()
                    invSlots[i] = null
                }
            }
        }
        _uiState.update {
            it.copy(
                inventory = invSlots,
                containerStorage = it.containerStorage + (key to containerSlots)
            )
        }
    }

    private fun insertSlotIntoList(
        list: MutableList<InventorySlot?>,
        incoming: InventorySlot
    ): List<InventorySlot?>? {
        val def = GameRegistry.ITEM_REGISTRY[incoming.itemId] ?: return null
        if (def.maxStack > 1) {
            for (i in list.indices) {
                val existing = list[i]
                if (existing != null && existing.itemId == incoming.itemId && existing.count < def.maxStack) {
                    val space = def.maxStack - existing.count
                    val add = min(space, incoming.count)
                    list[i] = existing.copy(count = existing.count + add)
                    val rem = incoming.count - add
                    if (rem <= 0) return list
                    return insertSlotIntoList(list, incoming.copy(count = rem))
                }
            }
        }
        val emptyIdx = list.indexOfFirst { it == null }
        if (emptyIdx != -1) {
            list[emptyIdx] = incoming
            return list
        }
        return null
    }

    fun swapInventorySlots(indexA: Int, indexB: Int) {
        if (indexA == indexB) return
        _uiState.update { state ->
            val list = state.inventory.toMutableList()
            if (indexA in list.indices && indexB in list.indices) {
                val tmp = list[indexA]
                list[indexA] = list[indexB]
                list[indexB] = tmp
            }
            state.copy(inventory = list)
        }
    }

    fun equipArmorFromSlot(slotIndex: Int) {
        _uiState.update { state ->
            val inv = state.inventory.toMutableList()
            val slot = inv.getOrNull(slotIndex) ?: return@update state
            val item = GameRegistry.ITEM_REGISTRY[slot.itemId] ?: return@update state
            if (item.category != ItemCategory.ARMOR || item.armorSlot == null) return@update state

            val eq = livePlayer.equippedArmor
            val (prevEquipped, nextEq) = when (item.armorSlot) {
                "head" -> eq.head to eq.copy(head = slot)
                "chest" -> eq.chest to eq.copy(chest = slot)
                "legs" -> eq.legs to eq.copy(legs = slot)
                else -> return@update state
            }
            inv[slotIndex] = prevEquipped
            livePlayer = livePlayer.copy(equippedArmor = nextEq)
            state.copy(
                inventory = inv,
                player = livePlayer
            )
        }
    }

    fun unequipArmorSlot(armorSlot: String) {
        _uiState.update { state ->
            val eq = livePlayer.equippedArmor
            val target = when (armorSlot) {
                "head" -> eq.head
                "chest" -> eq.chest
                "legs" -> eq.legs
                else -> null
            } ?: return@update state

            val inv = state.inventory.toMutableList()
            val emptyIdx = inv.indexOfFirst { it == null }
            if (emptyIdx == -1) return@update state
            inv[emptyIdx] = target
            val nextEq = when (armorSlot) {
                "head" -> eq.copy(head = null)
                "chest" -> eq.copy(chest = null)
                "legs" -> eq.copy(legs = null)
                else -> eq
            }
            livePlayer = livePlayer.copy(equippedArmor = nextEq)
            state.copy(
                inventory = inv,
                player = livePlayer
            )
        }
    }

    fun countItemInInventory(itemId: String, inventory: List<InventorySlot?> = _uiState.value.inventory): Int {
        if (itemId == GameRegistry.ANY_WOOD_INGREDIENT_ID) {
            return inventory.filterNotNull()
                .filter { it.itemId in GameRegistry.WOOD_PIXEL_ITEM_IDS }
                .sumOf { it.count }
        }
        return inventory.filterNotNull()
            .filter { it.itemId == itemId }
            .sumOf { it.count }
    }

    private fun consumeItemFromInventory(inv: MutableList<InventorySlot?>, itemId: String, needed: Int): Boolean {
        if (countItemInInventory(itemId, inv) < needed) return false
        var remaining = needed
        for (i in inv.indices) {
            val slot = inv[i] ?: continue
            val matches = if (itemId == GameRegistry.ANY_WOOD_INGREDIENT_ID) {
                slot.itemId in GameRegistry.WOOD_PIXEL_ITEM_IDS
            } else {
                slot.itemId == itemId
            }
            if (matches) {
                val take = min(remaining, slot.count)
                val left = slot.count - take
                inv[i] = if (left > 0) slot.copy(count = left) else null
                remaining -= take
                if (remaining <= 0) return true
            }
        }
        return true
    }

    fun craftRecipe(recipe: CraftingRecipe) {
        val s = _uiState.value
        if (recipe.requiredStation != null && recipe.requiredStation !in s.nearbyStations) return
        val inv = s.inventory.toMutableList()
        for (ing in recipe.ingredients) {
            if (countItemInInventory(ing.itemId, inv) < ing.count) return
        }
        for (ing in recipe.ingredients) {
            consumeItemFromInventory(inv, ing.itemId, ing.count)
        }
        val craftedSlot = InventorySlot(
            itemId = recipe.resultItemId,
            count = recipe.resultCount,
            modifierId = "standard"
        )
        val updated = insertSlotIntoList(inv, craftedSlot) ?: inv
        val itemDef = GameRegistry.ITEM_REGISTRY[recipe.resultItemId]
        showBanner("Crafted ${itemDef?.name ?: recipe.resultItemId}", "+${recipe.resultCount} added to inventory", 0xFF166534)
        _uiState.update { it.copy(inventory = updated) }
    }

    fun reforgeSlot(slotIndex: Int) {
        val s = _uiState.value
        val inv = s.inventory.toMutableList()
        val slot = inv.getOrNull(slotIndex) ?: return

        val spent = when {
            countItemInInventory("quartz_pixels", inv) >= 32 ->
                consumeItemFromInventory(inv, "quartz_pixels", 32)
            countItemInInventory("stone_pixels", inv) >= 64 ->
                consumeItemFromInventory(inv, "stone_pixels", 64)
            countItemInInventory(GameRegistry.ANY_WOOD_INGREDIENT_ID, inv) >= 64 ->
                consumeItemFromInventory(inv, GameRegistry.ANY_WOOD_INGREDIENT_ID, 64)
            else -> false
        }
        if (!spent) return

        val candidates = GameRegistry.MODIFIER_PREFIXES.keys.filter { it != slot.modifierId }
        val nextModId = candidates[Random.nextInt(candidates.size)]
        val nextMod = GameRegistry.MODIFIER_PREFIXES[nextModId]!!
        inv[slotIndex] = slot.copy(modifierId = nextModId)
        val itemDef = GameRegistry.ITEM_REGISTRY[slot.itemId]
        showBanner(
            title = "Reforged: ${nextMod.name} ${itemDef?.name ?: ""}",
            subtitle = nextMod.description,
            colorHex = nextMod.colorHex
        )
        _uiState.update { it.copy(inventory = inv) }
    }

    private fun addItemToInventory(itemId: String, count: Int) {
        if (count <= 0) return
        _uiState.update { state ->
            val updated = insertSlotIntoList(
                state.inventory.toMutableList(),
                InventorySlot(itemId, count, "standard")
            ) ?: state.inventory
            state.copy(inventory = updated)
        }
    }

    private fun startGameLoop() {
        viewModelScope.launch {
            var lastTick = System.currentTimeMillis()
            var nextSleepMs = 16L
            while (true) {
                delay(nextSleepMs)
                val tickStart = System.currentTimeMillis()
                val dtMs = (tickStart - lastTick).coerceIn(8L, 40L)
                lastTick = tickStart

                val state = _uiState.value
                if (state.screenState != GameScreenState.PLAYING) {
                    nextSleepMs = 16L
                    continue
                }

                val isPaused = state.activeDrawerTab != null ||
                    state.isFullMapOpen ||
                    state.isChiselModalOpen ||
                    state.activeContainerKey != null
                if (isPaused) {
                    nextSleepMs = 16L
                    continue
                }

                stepGameplayTick(dtMs, tickStart)
                val stepElapsedMs = System.currentTimeMillis() - tickStart
                nextSleepMs = (16L - stepElapsedMs).coerceIn(4L, 16L)
            }
        }
    }

    /**
     * Section 5.1 & 5.2: 60 FPS Frame Delta Normalized Gameplay Loop (dtFactor = dtMs / 16.6667f)
     */
    private fun stepGameplayTick(dtMs: Long, nowMs: Long) {
        val dtFactor = dtMs / 16.6667f
        val s = _uiState.value
        val w = worldBuffers
        var player = livePlayer
        val prevHp = player.hp

        // 1. Advance in-game day/night cycle + daily 6:00 AM (0.00 wrap) berry regrowth check
        val prevWorldTime = liveWorldTime
        liveWorldTime = (liveWorldTime + dtMs * 0.0000032f) % 1.0f
        if (liveWorldTime < prevWorldTime) {
            WorldParityEngine.respawnGrasslandsBerryBushes(w)
        }
        val sunBrightness = WorldEngine.computeSunBrightness(liveWorldTime)
        w.currentSunBrightness = sunBrightness
        w.currentSkyTintRgb = (WorldEngine.computeAmbientSkyTintRgb(sunBrightness) and 0xFFFFFFL).toInt()

        // 2. Section 5.2: Player Movement, Buoyancy, Jump & Automatic 4-Sub-Pixel Ground Step-Up
        val pCenterTx = ((player.x + player.width * 0.5f) / TILE_SIZE).toInt().coerceIn(0, w.width - 1)
        val pCenterTy = ((player.y + player.height * 0.5f) / TILE_SIZE).toInt().coerceIn(0, w.height - 1)
        val inFluid = w.fluids[pCenterTy * w.width + pCenterTx] > 0.25f

        val weatherDef = GameRegistry.WEATHER_REGISTRY[s.activeWeather]
            ?: GameRegistry.WEATHER_REGISTRY[WeatherId.CLEAR]!!
        val gearStats = WorldEngine.getPlayerGearStats(player)
        val hasHorizInput = abs(moveThumbX) > 0.06f
        val targetVx = if (hasHorizInput) {
            moveThumbX * 4.15f * gearStats.speedMult * weatherDef.movementSpeedMultiplier
        } else {
            0f
        }
        var vx = if (hasHorizInput) {
            val accelLerp = min(1f, (if (player.onGround) 0.72f else 0.44f) * dtFactor)
            player.vx + (targetVx - player.vx) * accelLerp
        } else {
            val brakeLerp = min(1f, (if (player.onGround) 0.78f else 0.24f) * dtFactor)
            val damped = player.vx * (1f - brakeLerp)
            if (player.onGround && abs(damped) < 0.14f) 0f else damped
        }

        if (player.onGround) {
            coyoteTimerMs = 100L
        } else {
            coyoteTimerMs = (coyoteTimerMs - dtMs).coerceAtLeast(0L)
        }

        val gravity = if (player.vy < 0f) 0.38f else 0.43f
        var vy = if (inFluid) {
            min(4.2f, player.vy + gravity * 0.45f * dtFactor)
        } else {
            min(10.5f, player.vy + gravity * dtFactor)
        }

        var facing = player.facing
        if (moveThumbX > 0.06f) facing = 1
        else if (moveThumbX < -0.06f) facing = -1

        // Snappy Jump (-7.65 with coyote time & variable hop) or Swim impulse (-4.6)
        if (moveThumbY < -0.34f) {
            if (player.onGround || coyoteTimerMs > 0L) {
                vy = -7.65f
                coyoteTimerMs = 0L
            } else if (inFluid) {
                vy = -4.6f
            }
        } else if (vy < -2.6f && !inFluid) {
            vy *= (1f - min(1f, 0.22f * dtFactor))
        }

        // Horizontal movement + Section 5.2 Automatic Sub-Pixel Step-Up (up to 4 sub-pixels = 8 world px)
        var nextX = (player.x + vx * dtFactor).coerceIn(TILE_SIZE.toFloat(), (w.width - 2) * TILE_SIZE.toFloat())
        var nextY = player.y
        if (collidesWithSolidTerrain(w, nextX, nextY, player.width, player.height)) {
            var steppedUp = false
            if (player.onGround || coyoteTimerMs > 0L) {
                for (stepSub in 1..4) {
                    val testY = nextY - stepSub * SUB_PIXEL_SIZE_PX
                    if (!collidesWithSolidTerrain(w, nextX, testY, player.width, player.height)) {
                        nextY = testY
                        steppedUp = true
                        break
                    }
                }
            }
            if (!steppedUp) {
                nextX = player.x
                vx = 0f
            }
        }

        // Vertical collision & platform landing
        val prevOnGround = player.onGround
        val preCollisionVy = vy
        val candidateY = (nextY + vy * dtFactor).coerceIn(TILE_SIZE.toFloat(), (w.height - 4) * TILE_SIZE.toFloat())
        var onGround = false
        val droppingThrough = moveThumbY > 0.55f
        if (collidesWithSolidTerrain(w, nextX, candidateY, player.width, player.height) ||
            (vy > 0f && !droppingThrough && collidesWithPlatformFloor(w, nextX, nextY, candidateY, player.width, player.height))
        ) {
            if (vy > 0f) onGround = true
            vy = 0f
        } else {
            nextY = candidateY
        }

        val justLandedHard = !prevOnGround && onGround && preCollisionVy > 1.8f
        val nextLandSquashMs = if (justLandedHard) {
            145L
        } else {
            (player.landSquashTimerMs - dtMs).coerceAtLeast(0L)
        }

        val swingDur = player.swingDurationMs.coerceIn(110L, 360L).toFloat()
        val nextSwingProgress = (player.swingProgress - (dtMs.toFloat() / swingDur)).coerceAtLeast(0f)
        val nextInvuln = (player.invulnerableMs - dtMs).coerceAtLeast(0L)
        val nextHitAnim = (player.hitAnimTimerMs - dtMs).coerceAtLeast(0L)
        val isCrouching = onGround && moveThumbY > 0.35f && abs(moveThumbX) < 0.35f

        player = player.copy(
            x = nextX,
            y = nextY,
            vx = vx,
            vy = vy,
            facing = facing,
            onGround = onGround,
            isCrouching = isCrouching,
            swingProgress = nextSwingProgress,
            landSquashTimerMs = nextLandSquashMs,
            invulnerableTimer = nextInvuln,
            hitAnimTimerMs = nextHitAnim
        )

        // Section 5.2: Cactus Prickle Contact Check (baseDmg = 6, netDmg = max(2, 6 - floor(defense * 0.35)), i-frames = 36 frames = 600ms)
        if (player.invulnerableMs <= 0L && touchesCactusTile(w, player)) {
            val defense = gearStats.totalDefense
            val netDmg = max(2, 6 - floor(defense * 0.35f).toInt())
            val nextHp = (player.hp - netDmg).coerceAtLeast(1)
            val kbDir = if (player.facing >= 0) -1f else 1f
            player = player.copy(
                hp = nextHp,
                vx = kbDir * 3.1f,
                vy = -2.5f,
                invulnerableTimer = 600L, // 36 frames @ 60 FPS
                hitAnimTimerMs = 420L
            )
            floatingTexts.add(
                FloatingTextEntity(
                    id = "cact_${System.nanoTime()}",
                    x = player.x + player.width * 0.5f,
                    y = player.y - 4f,
                    text = "-$netDmg",
                    colorHex = 0xFFEF4444
                )
            )
        }

        // 3. Execute active attack / excavation / whole-block / soft-terrain swap / building / bucket / consumable action
        val activeSlot = s.inventory.getOrNull(s.selectedHotbarIdx)
        val activeItem = activeSlot?.let { GameRegistry.ITEM_REGISTRY[it.itemId] }
        val swingStats = WorldEngine.resolveActiveSwingStats(activeSlot, player, s.activeWeather)
        val itemUseMs = (activeItem?.useTimeMs ?: 190L).coerceIn(110L, 340L)

        if (attackActive && nowMs - lastActionTimeMs >= itemUseMs) {
            lastActionTimeMs = nowMs
            val pCenterX = player.x + player.width * 0.5f
            val pCenterY = player.y + player.height * 0.5f
            val aimFacing = if (cos(attackAimAngle) >= 0f) 1 else -1
            player = player.copy(
                facing = aimFacing,
                aimAngle = attackAimAngle,
                swingProgress = 1.0f,
                swingDurationMs = itemUseMs
            )

            val shouldUseNonCombatOrBuild = activeItem != null &&
                !swingStats.isWeaponOrTool &&
                !s.forceStrikeWithNonTool

            if (shouldUseNonCombatOrBuild && activeSlot != null) {
                player = handleNonToolAction(player, activeSlot, activeItem, attackTargetWorldX, attackTargetWorldY, swingStats, nowMs)
            } else {
                val arcHalfRad = (swingStats.arcDegrees * 0.5f) * (PI.toFloat() / 180f)
                val playerStandingY = player.y + player.height - 0.5f
                swingTraces.add(
                    SwingArcTrace(
                        centerX = pCenterX,
                        centerY = pCenterY,
                        aimAngleRad = attackAimAngle,
                        arcHalfRad = arcHalfRad,
                        outerRadiusPx = swingStats.reachTiles * TILE_SIZE,
                        colorHex = swingStats.colorHex,
                        accentColorHex = swingStats.accentColorHex
                    )
                )

                // Always strike enemies in the arc (swords, axes, pickaxes, shovels, bare-hand strike)
                applySwingToEnemies(pCenterX, pCenterY, attackAimAngle, arcHalfRad, swingStats)

                // Whole-block damage for player-placed blocks, stations & multi-tile furniture
                val prefTx = floor(attackTargetWorldX / TILE_SIZE).toInt().coerceIn(1, w.width - 2)
                val prefTy = floor(attackTargetWorldY / TILE_SIZE).toInt().coerceIn(1, w.height - 2)
                val wholeHit = if (activeItem?.category != ItemCategory.SWORD) {
                    WorldParityEngine.applyWholeBlockSwingHit(
                        world = w,
                        damageMap = wholeBlockDamageMap,
                        softTerrainSwapMode = false,
                        pivotX = pCenterX,
                        pivotY = pCenterY,
                        aimAngleRad = attackAimAngle,
                        preferredTx = prefTx,
                        preferredTy = prefTy,
                        swingStats = swingStats,
                        activeItem = activeItem,
                        activeWeather = s.activeWeather,
                        unlockedWorldTier = s.unlockedWorldTier,
                        outParticles = combatParticles,
                        nowMs = nowMs
                    )
                } else null

                if (wholeHit != null && wholeHit.hit) {
                    if (wholeHit.broken) {
                        handleBrokenWholeBlock(w, wholeHit)
                    }
                } else {
                    // Per-pixel carving on natural terrain, trees, bushes, cacti (including Sword foliage slicing)
                    WorldEngine.applySwingArcPerPixelDestruction(
                        world = w,
                        centerX = pCenterX,
                        centerY = pCenterY,
                        playerStandingY = playerStandingY,
                        aimAngleRad = attackAimAngle,
                        swingStats = swingStats,
                        activeItem = activeItem,
                        activeWeather = s.activeWeather,
                        outDrops = droppedPixels,
                        outFallingTrees = fallingTrees,
                        unlockedWorldTier = s.unlockedWorldTier
                    )
                }
            }
        }

        // Step active fishing pole bobber if cast
        stepFishingBobberTick(w, player, activeItem, dtMs, dtFactor)

        // 4. Section 5.3 & 5.4: Step Cellular Fluid seamlessly every 16ms frame (60 Hz), and Granular Sand / Sky Rain every 32ms
        val pCenterX = player.x + player.width * 0.5f
        val pCenterY = player.y + player.height * 0.5f
        val pTx = (pCenterX / TILE_SIZE).toInt().coerceIn(0, w.width - 1)
        val pTy = (pCenterY / TILE_SIZE).toInt().coerceIn(0, w.height - 1)

        fluidTickCounter++
        WorldEngine.stepFluidSimulation(w, pTx, pTy, fluidTickCounter, s.activeWeather, fallingTrees, droppedPixels)

        simAccumulator32Ms += dtMs
        if (simAccumulator32Ms >= 32L) {
            simAccumulator32Ms %= 32L
            WorldParityEngine.computePlayerSandHeadGuard(w, player)
            WorldEngine.stepSandPhysics(w, pTx, pTy, fallingTrees, droppedPixels)
            player = WorldParityEngine.liftPlayerOutOfSettlingSand(w, player)
            if (fluidTickCounter % 4 == 0) {
                WorldParityEngine.evaluateSandShiftFloraSupport(
                    world = w,
                    minTx = pTx - 18,
                    maxTx = pTx + 18,
                    minTy = pTy - 14,
                    maxTy = pTy + 14,
                    outDrops = droppedPixels
                )
            }
            stepSkyBorneMonsoonRain(w, pTx, pTy, s.activeWeather)
        }

        // Section 3.5: Tree Sapling Growth Check (every 4.0 in-game hours ~ 35 seconds real-time)
        saplingGrowthTimerMs += dtMs
        if (saplingGrowthTimerMs >= 35_000L) {
            saplingGrowthTimerMs = 0L
            WorldEngine.stepSaplingGrowthCheck(w)
        }

        // Living Grass Overlay Spread Tick (slowly creeps outward from grass tiles onto air + ambient-lit bare dirt & slopes)
        grassSpreadTimerMs += dtMs
        if (grassSpreadTimerMs >= 3_200L) {
            grassSpreadTimerMs = 0L
            WorldEngine.stepGrassSpreadTick(w, pTx, pTy)
        }

        // Section 5.5: Shelter-Aware Weather Haze Exposure Interpolation
        val overworldBiomeAtPlayer = WorldEngine.getBiomeAtTile(pTx, pTy, w.width, w.height, w.desertOnWest)
        val isSheltered = WeatherAmbientEngine.isPositionSheltered(w, pTx, pTy)
        val isAboveSurface = pTy <= w.surfaceHeights[pTx] + 2
        val targetHaze = if (s.activeWeather != WeatherId.CLEAR &&
            isAboveSurface &&
            overworldBiomeAtPlayer in weatherDef.allowedBiomes &&
            !isSheltered
        ) 1.0f else 0.0f
        hazeExposure += (targetHaze - hazeExposure) * min(1f, dtMs * 0.0045f)

        // 4b. Step Ambient Wildlife (13 biome/time species, max 20 critters)
        AmbientWildlifeEngine.update(
            world = w,
            cameraCenterX = pCenterX,
            cameraCenterY = pCenterY,
            viewWorldW = liveViewportWorldW,
            viewWorldH = liveViewportWorldH,
            sunBrightness = sunBrightness,
            isPaused = false,
            dtMs = dtMs.toFloat()
        )

        // 5. Step Dropped Material Pixel Entities (3x3 world px with magnet pickup)
        val dropIter = droppedPixels.iterator()
        while (dropIter.hasNext()) {
            val d = dropIter.next()
            val dx = pCenterX - d.x
            val dy = pCenterY - d.y
            val dist = hypot(dx, dy)
            if (dist < 14f) {
                addItemToInventory(d.pixelItemId, d.pixelCount)
                dropIter.remove()
                continue
            }
            if (dist < 52f) {
                d.vx += (dx / dist) * 0.42f * dtFactor
                d.vy += (dy / dist) * 0.42f * dtFactor
            } else {
                d.vy = min(6.5f, d.vy + 0.24f * dtFactor)
            }
            val nx = d.x + d.vx * dtFactor
            val ny = d.y + d.vy * dtFactor
            val tx = (nx / TILE_SIZE).toInt().coerceIn(0, w.width - 1)
            val ty = (ny / TILE_SIZE).toInt().coerceIn(0, w.height - 1)
            if (!WorldEngine.isTileSolidForCollision(w, tx, ty)) {
                d.x = nx
                d.y = ny
            } else {
                d.vx *= 0.5f
                d.vy = 0f
            }
        }

        // 5b. Step Falling Felled Trees (visual topple/drop -> burst into all remaining wood & leaf pixels)
        stepFallingTreesTick(w, dtMs, dtFactor)

        // 6. Section 7: Step 13-Archetype Multi-Phase Enemy Spawning & Locomotion State Machines
        player = stepEnemiesTick(w, player, dtMs, dtFactor, sunBrightness)

        // 7. Step Combat Particles, Swing Traces, Whole-Block Decay & Floating Text
        val partIter = combatParticles.iterator()
        while (partIter.hasNext()) {
            val pt = partIter.next()
            pt.x += pt.vx * dtFactor
            pt.y += pt.vy * dtFactor
            pt.vy += 0.12f * dtFactor
            pt.ttlMs -= dtMs
            if (pt.ttlMs <= 0L) partIter.remove()
        }
        val traceIter = swingTraces.iterator()
        while (traceIter.hasNext()) {
            val tr = traceIter.next()
            tr.ttlMs -= dtMs
            if (tr.ttlMs <= 0L) traceIter.remove()
        }
        val ftIter = floatingTexts.iterator()
        while (ftIter.hasNext()) {
            val ft = ftIter.next()
            ft.y -= 0.35f * dtFactor
            ft.ttlMs -= dtMs
            if (ft.ttlMs <= 0L) ftIter.remove()
        }

        // 8. Dynamic Sub-Pixel Volumetric Lighting & Exploration (runs immediately on any 2x2 sub-pixel removal!)
        hudSyncCounter++
        if (hudSyncCounter % 30 == 0 && wholeBlockDamageMap.isNotEmpty()) {
            val dmgIter = wholeBlockDamageMap.entries.iterator()
            while (dmgIter.hasNext()) {
                val entry = dmgIter.next()
                if (nowMs - entry.value.lastHitTimeMs > 6500L) {
                    dmgIter.remove()
                }
            }
        }
        val sunDelta = abs(sunBrightness - lastLitSunBrightness)
        if (w.subPixelLightingDirty || pTx != lastLitPlayerTx || pTy != lastLitPlayerTy || sunDelta >= 0.012f) {
            lastLitPlayerTx = pTx
            lastLitPlayerTy = pTy
            lastLitSunBrightness = sunBrightness
            WorldEngine.updateLightingAndExploration(
                world = w,
                playerTx = pTx,
                playerTy = pTy,
                sunBrightness = sunBrightness,
                worldTime = liveWorldTime,
                playerExactX = pCenterX,
                playerExactY = pCenterY
            )
        }

        livePlayer = player
        _frameTick.value += 1L

        // 9. Event-Driven HUD Sync (only recompose Compose HUD when HUD-visible fields change!)
        val clearBanner = bannerClearTimeMs in 1..nowMs
        if (player.hp != prevHp || clearBanner || hudSyncCounter % 12 == 0) {
            val stations = mutableListOf<BlockId>()
            for (ty in (pTy - 4).coerceAtLeast(0)..(pTy + 4).coerceAtMost(w.height - 1)) {
                for (tx in (pTx - 4).coerceAtLeast(0)..(pTx + 4).coerceAtMost(w.width - 1)) {
                    val bId = BlockId.fromInt(w.blocks[ty * w.width + tx])
                    if (GameRegistry.BLOCK_REGISTRY[bId]?.isStation == true && bId !in stations) {
                        stations.add(bId)
                    }
                }
            }
            if (overworldBiomeAtPlayer != s.currentBiome ||
                player.hp != s.player.hp ||
                isSheltered != s.isPlayerSheltered ||
                stations != s.nearbyStations ||
                clearBanner ||
                hudSyncCounter % 36 == 0
            ) {
                _uiState.update {
                    it.copy(
                        player = player,
                        worldTime = liveWorldTime,
                        currentBiome = overworldBiomeAtPlayer,
                        isPlayerSheltered = isSheltered,
                        nearbyStations = stations,
                        bannerAlert = if (clearBanner) null else it.bannerAlert
                    )
                }
            }
        }
    }

    private fun handleBrokenWholeBlock(world: WorldBuffers, hit: WorldParityEngine.WholeBlockHitResult) {
        val origin = WorldParityEngine.resolvePropOriginTile(world, hit.tx, hit.ty)
        val species = origin.species
        val blockId = origin.blockId

        // If breaking a container, spill any stored items as pickups/inventory before clearing
        if (blockId == BlockId.CHEST || blockId == BlockId.CRATE || blockId == BlockId.BARREL) {
            val key = "${origin.originTx},${origin.originTy}"
            val stored = _uiState.value.containerStorage[key]
            if (stored != null) {
                for (slot in stored) {
                    if (slot != null && slot.count > 0) {
                        addItemToInventory(slot.itemId, slot.count)
                    }
                }
                _uiState.update {
                    it.copy(
                        containerStorage = it.containerStorage - key,
                        activeContainerKey = if (it.activeContainerKey == key) null else it.activeContainerKey
                    )
                }
            }
        }

        WorldParityEngine.clearMultiTileFurniture(world, origin, wholeBlockDamageMap)
        WorldEngine.updateDynamicRoomsAround(world, origin.originTx, origin.originTy)

        val dropX = (origin.originTx + origin.width * 0.5f) * TILE_SIZE
        val dropY = (origin.originTy - origin.height * 0.5f + 0.5f) * TILE_SIZE
        val furnItemId = FurnitureRegistry.getFurnitureDropItemId(blockId, species)
        if (furnItemId != null) {
            val itemDef = GameRegistry.ITEM_REGISTRY[furnItemId]
            droppedPixels.add(
                DroppedPixelEntity(
                    id = "wb_${System.nanoTime()}",
                    pixelItemId = furnItemId,
                    pixelCount = 1,
                    x = dropX,
                    y = dropY,
                    vx = (Random.nextFloat() - 0.5f) * 1.8f,
                    vy = -2.2f,
                    colorHex = itemDef?.iconColorHex ?: 0xFFB66F36,
                    accentColorHex = itemDef?.iconAccentHex ?: 0xFFE6AE68
                )
            )
        } else {
            val blockMeta = GameRegistry.BLOCK_REGISTRY[blockId]
            val dropItemId = if (blockId == BlockId.WOOD_PLANK || blockId == BlockId.WOOD) {
                FurnitureRegistry.getWoodPixelItemIdForSpecies(species)
            } else {
                blockMeta?.dropPixelItemId ?: "dirt_pixels"
            }
            val dropCount = if (blockId == BlockId.TORCH) 1 else PIXELS_PER_FULL_BLOCK
            droppedPixels.add(
                DroppedPixelEntity(
                    id = "wb_${System.nanoTime()}",
                    pixelItemId = dropItemId,
                    pixelCount = dropCount,
                    x = dropX,
                    y = dropY,
                    vx = (Random.nextFloat() - 0.5f) * 1.8f,
                    vy = -2.0f,
                    colorHex = blockMeta?.primaryColorHex ?: 0xFF94A3B8,
                    accentColorHex = blockMeta?.accentColorHex ?: 0xFFCBD5E1
                )
            )
        }
    }

    /**
     * Section 5.4: Monsoon Downpour Sky-Borne Water Spawning
     * Spawns physical FluidType.WATER sub-pixels at the top of the visible sky viewport in
     * Grasslands / Verdant Frontier that fall at 12-16 sub-pixels per step until striking terrain/roof/puddle.
     */
    private fun stepSkyBorneMonsoonRain(
        world: WorldBuffers,
        playerTx: Int,
        playerTy: Int,
        activeWeather: WeatherId
    ) {
        if (activeWeather == WeatherId.MONSOON_RAIN && skyRainDrops.size < 28) {
            repeat(2) {
                val rTx = (playerTx + Random.nextInt(-26, 27)).coerceIn(8, world.width - 8)
                val surfY = world.surfaceHeights[rTx]
                val colBiome = WorldEngine.getBiomeAtTile(rTx, surfY, world.width, world.height, world.desertOnWest)
                if (colBiome == BiomeId.GRASSLANDS || colBiome == BiomeId.VERDANT_FRONTIER) {
                    val spawnTopTy = (playerTy - 16).coerceAtLeast(4)
                    if (spawnTopTy < surfY) {
                        skyRainDrops.add(
                            SkyRainDropEntity(
                                x = (rTx + Random.nextFloat()) * TILE_SIZE,
                                y = spawnTopTy * TILE_SIZE.toFloat(),
                                vySubPixelsPerStep = Random.nextInt(12, 17).toFloat()
                            )
                        )
                    }
                }
            }
        }

        val iter = skyRainDrops.iterator()
        while (iter.hasNext()) {
            val drop = iter.next()
            val nextY = drop.y + drop.vySubPixelsPerStep * SUB_PIXEL_SIZE_PX
            val tx = (drop.x / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
            val ty = (nextY / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
            val idx = ty * world.width + tx
            if (WorldEngine.isTileSolidForCollision(world, tx, ty) || world.fluids[idx] > 0.05f || ty >= world.surfaceHeights[tx]) {
                val landTy = (ty - 1).coerceIn(2, world.height - 3)
                val landIdx = landTy * world.width + tx
                if (world.blocks[landIdx] == BlockId.AIR.id && world.fluids[landIdx] < 0.75f) {
                    world.addFluidSubPixels(landIdx, FluidType.WATER, 1)
                }
                iter.remove()
            } else {
                drop.y = nextY
            }
        }
    }

    private fun hasSolidRoofAbove(world: WorldBuffers, tx: Int, ty: Int): Boolean {
        for (checkY in (ty - 1) downTo (ty - 14).coerceAtLeast(2)) {
            if (WorldEngine.isTileSolidForCollision(world, tx, checkY)) return true
        }
        return false
    }

    private fun touchesCactusTile(world: WorldBuffers, player: PlayerState): Boolean {
        val minTx = floor((player.x - 1f) / TILE_SIZE).toInt().coerceAtLeast(0)
        val maxTx = floor((player.x + player.width + 1f) / TILE_SIZE).toInt().coerceAtMost(world.width - 1)
        val minTy = floor((player.y - 1f) / TILE_SIZE).toInt().coerceAtLeast(0)
        val maxTy = floor((player.y + player.height + 1f) / TILE_SIZE).toInt().coerceAtMost(world.height - 1)
        for (ty in minTy..maxTy) {
            for (tx in minTx..maxTx) {
                if (BlockId.fromInt(world.blocks[ty * world.width + tx]) == BlockId.CACTUS) {
                    return true
                }
            }
        }
        return false
    }

    private fun handleNonToolAction(
        player: PlayerState,
        slot: InventorySlot,
        item: ItemDefinition,
        targetWorldX: Float,
        targetWorldY: Float,
        swingStats: ResolvedSwingStats,
        nowMs: Long
    ): PlayerState {
        val s = _uiState.value
        val w = worldBuffers
        val pCenterX = player.x + player.width * 0.5f
        val pCenterY = player.y + player.height * 0.5f

        // 1. Consumable healing food
        if (item.category == ItemCategory.CONSUMABLE && item.healAmount > 0) {
            if (player.hp < player.maxHp) {
                val healed = (player.hp + item.healAmount).coerceAtMost(player.maxHp)
                val inv = s.inventory.toMutableList()
                val rem = slot.count - 1
                inv[s.selectedHotbarIdx] = if (rem > 0) slot.copy(count = rem) else null
                floatingTexts.add(
                    FloatingTextEntity(
                        id = "heal_${System.nanoTime()}",
                        x = pCenterX,
                        y = player.y - 8f,
                        text = "+${item.healAmount} HP",
                        colorHex = 0xFF22C55E
                    )
                )
                val updatedPlayer = player.copy(hp = healed)
                _uiState.update {
                    it.copy(player = updatedPlayer, inventory = inv)
                }
                return updatedPlayer
            }
            return player
        }

        val tx = floor(targetWorldX / TILE_SIZE).toInt().coerceIn(1, w.width - 2)
        val ty = floor(targetWorldY / TILE_SIZE).toInt().coerceIn(1, w.height - 2)
        val tileCenterX = (tx + 0.5f) * TILE_SIZE
        val tileCenterY = (ty + 0.5f) * TILE_SIZE
        if (hypot(tileCenterX - pCenterX, tileCenterY - pCenterY) > item.reachTiles * TILE_SIZE + 16f) return player

        val idx = ty * w.width + tx

        // 2. Artisan Chisel: allow direct visual 2x2 sub-pixel sculpting on blocks
        if (item.utilityKind == UtilityToolKind.CHISEL) {
            val localPx = (((targetWorldX - tx * TILE_SIZE) / SUB_PIXEL_SIZE_PX).toInt()).coerceIn(0, PIXELS_PER_BLOCK_SIDE - 1)
            val localPy = (((targetWorldY - ty * TILE_SIZE) / SUB_PIXEL_SIZE_PX).toInt()).coerceIn(0, PIXELS_PER_BLOCK_SIDE - 1)
            val rowOffset = idx * PIXELS_PER_BLOCK_SIDE + localPy
            val alreadyCarved = (w.pixelRows[rowOffset] and (1 shl localPx)) != 0
            if (WorldEngine.sculptSubPixelWithChisel(w, tx, ty, localPx, localPy, carve = !alreadyCarved, outFallingTrees = fallingTrees)) {
                _uiState.update { it.copy(worldRevision = it.worldRevision + 1) }
            }
            return player
        }

        // 3. Fishing Pole: cast into water that has enough fluid pixels (32+ water sub-pixels in basin) or reel in
        if (item.utilityKind == UtilityToolKind.FISHING_ROD) {
            val bobber = activeBobber
            if (bobber != null) {
                if (bobber.phase == FishingBobberPhase.BITE) {
                    reelInFishingCatch(bobber, w)
                    activeBobber = null
                } else if (bobber.timerMs >= 260L) {
                    activeBobber = null
                }
                return player
            }

            val (waterPixels, bestWaterCoords) = WorldEngine.countWaterSubPixelsInBasin(w, tx, ty)
            if (waterPixels >= 32) {
                val (wTx, wTy) = bestWaterCoords
                val wIdx = wTy * w.width + wTx
                val waterHeightRatio = w.fluids[wIdx].coerceIn(0.25f, 1.0f)
                val targetX = (wTx + 0.5f) * TILE_SIZE
                val targetY = (wTy + 1f - waterHeightRatio * 0.78f) * TILE_SIZE
                val dx = targetX - pCenterX
                val dy = targetY - (pCenterY - 4f)
                activeBobber = FishingBobberState(
                    x = pCenterX + player.facing * 6f,
                    y = pCenterY - 6f,
                    vx = dx * 0.14f,
                    vy = dy * 0.14f - 1.6f,
                    targetWaterX = targetX,
                    targetWaterY = targetY,
                    basinTx = wTx,
                    basinTy = wTy,
                    rodTier = item.tier,
                    phase = FishingBobberPhase.CASTING,
                    timerMs = 0L,
                    waitUntilBiteMs = Random.nextLong(1700L, 3100L),
                    biteWindowMs = 950L
                )
            }
            return player
        }

        // 4. Bucket: full web 3x3 scoop + top-up + 5-tile spread pour + metal hazard gate
        if (item.utilityKind == UtilityToolKind.BUCKET && item.bucketConfig != null) {
            val res = WorldParityEngine.executeBucketWorldAction(w, tx, ty, slot, item)
            when (res.status) {
                BucketActionStatus.SCOOPED, BucketActionStatus.POURED -> {
                    val inv = s.inventory.toMutableList()
                    inv[s.selectedHotbarIdx] = slot.copy(fluidPayload = res.nextPayload)
                    spawnCombatParticles(tileCenterX, tileCenterY, 5, res.fluidType.surfaceColorHex)
                    _uiState.update { it.copy(inventory = inv) }
                }
                BucketActionStatus.BLOCKED -> {
                    val msg = res.message ?: "Needs Metal Bucket!"
                    floatingTexts.add(
                        FloatingTextEntity(
                            id = "bkt_${System.nanoTime()}",
                            x = tileCenterX,
                            y = tileCenterY - 10f,
                            text = msg,
                            colorHex = 0xFFFB923C
                        )
                    )
                    showBanner("Hazard Fluid Blocked", msg, 0xFFEA580C)
                }
                BucketActionStatus.NOOP -> {}
            }
            return player
        }

        // 5. Place Background Wall
        val placesWall = item.placesWallId
        if (placesWall != null) {
            if (w.walls[idx] != placesWall.id && slot.count >= item.pixelsPerPlacement) {
                w.walls[idx] = placesWall.id
                w.markChunkDirtyAtTile(tx, ty)
                val inv = s.inventory.toMutableList()
                val left = slot.count - item.pixelsPerPlacement
                inv[s.selectedHotbarIdx] = if (left > 0) slot.copy(count = left) else null
                _uiState.update { it.copy(inventory = inv) }
            }
            return player
        }

        // 6. Plant Tree Seed (places BlockId.TREE_SAPLING which matures via Section 3.5 or grows if watered)
        if (item.category == ItemCategory.TREE_SEED) {
            val belowBlock = BlockId.fromInt(w.blocks[(ty + 1) * w.width + tx])
            if (w.blocks[idx] == BlockId.AIR.id && (belowBlock == BlockId.GRASS || belowBlock == BlockId.DIRT || belowBlock == BlockId.SNOW)) {
                w.blocks[idx] = BlockId.TREE_SAPLING.id
                w.floraMeta[idx] = (item.woodSpecies ?: 0) and 0x03
                w.markChunkDirtyAtTile(tx, ty)
                val inv = s.inventory.toMutableList()
                val left = slot.count - 1
                inv[s.selectedHotbarIdx] = if (left > 0) slot.copy(count = left) else null
                _uiState.update { it.copy(inventory = inv) }
            }
            return player
        }

        // 7. Soft-Terrain Swap OR Place Solid Block / Multi-Tile Station / Furniture Prop
        val placesBlock = item.placesBlockId ?: return player
        val cost = item.pixelsPerPlacement.coerceAtLeast(1)
        if (slot.count < cost) return player

        val existingBlock = BlockId.fromInt(w.blocks[idx])
        val (fw, fh) = FurnitureRegistry.getFurnitureFootprint(placesBlock)

        // Soft-terrain swap: when holding a 1x1 block resource and aiming at soft natural terrain
        if (fw == 1 && fh == 1 && existingBlock != BlockId.AIR && WorldParityEngine.isHeldResourceItem(item) &&
            WorldParityEngine.isSoftSwappableTerrainBlock(existingBlock) &&
            (w.floraMeta[idx] and WorldEngine.PLAYER_PLACED_BIT) == 0
        ) {
            val swapHit = WorldParityEngine.applyWholeBlockSwingHit(
                world = w,
                damageMap = wholeBlockDamageMap,
                softTerrainSwapMode = true,
                pivotX = pCenterX,
                pivotY = pCenterY,
                aimAngleRad = attackAimAngle,
                preferredTx = tx,
                preferredTy = ty,
                swingStats = swingStats,
                activeItem = item,
                activeWeather = s.activeWeather,
                unlockedWorldTier = s.unlockedWorldTier,
                outParticles = combatParticles,
                nowMs = nowMs
            )
            if (swapHit != null && swapHit.broken) {
                val oldMeta = GameRegistry.BLOCK_REGISTRY[existingBlock]
                val dropItemId = oldMeta?.dropPixelItemId ?: "dirt_pixels"
                val dropCount = swapHit.remainingIntactPixels.coerceAtLeast(1)
                droppedPixels.add(
                    DroppedPixelEntity(
                        id = "swap_${System.nanoTime()}",
                        pixelItemId = dropItemId,
                        pixelCount = dropCount,
                        x = tileCenterX,
                        y = tileCenterY,
                        vx = (Random.nextFloat() - 0.5f) * 1.6f,
                        vy = -1.8f,
                        colorHex = oldMeta?.primaryColorHex ?: 0xFF8C5A3C,
                        accentColorHex = oldMeta?.accentColorHex ?: 0xFFB07A55
                    )
                )
                wholeBlockDamageMap.remove(idx)
                WorldParityEngine.evictOverlaySandFromTile(w, idx)
                w.blocks[idx] = placesBlock.id
                w.destroyedPixelCounts[idx] = 0
                WorldEngine.resetTilePixels(w, idx)
                w.floraMeta[idx] = ((item.woodSpecies ?: 0) and 0x03) or WorldEngine.PLAYER_PLACED_BIT
                w.markChunkDirtyAtTile(tx, ty)
                WorldEngine.updateDynamicRoomsAround(w, tx, ty)

                val inv = s.inventory.toMutableList()
                val left = slot.count - cost
                inv[s.selectedHotbarIdx] = if (left > 0) slot.copy(count = left) else null
                _uiState.update { it.copy(inventory = inv) }
            }
            return player
        }

        // Standard placement into AIR (supports multi-tile 2x2 / 3x2 / 1x3 / 2x3 furniture & stations)
        val meta = GameRegistry.BLOCK_REGISTRY[placesBlock] ?: return player
        if (fw > 1 || fh > 1) {
            if (!WorldParityEngine.canPlaceMultiTileFurniture(w, tx, ty, placesBlock)) return player
            if (meta.solid) {
                val propLeft = tx * TILE_SIZE.toFloat()
                val propRight = (tx + fw) * TILE_SIZE.toFloat()
                val propTop = (ty - fh + 1) * TILE_SIZE.toFloat()
                val propBottom = (ty + 1) * TILE_SIZE.toFloat()
                val overlapsPlayer = player.x + player.width > propLeft &&
                    player.x < propRight &&
                    player.y + player.height > propTop &&
                    player.y < propBottom
                if (overlapsPlayer) return player
            }
            WorldParityEngine.stampMultiTileFurniture(w, tx, ty, placesBlock, (item.woodSpecies ?: 0) and 0x03)
            if (meta.solid || placesBlock == BlockId.DOOR) {
                WorldEngine.updateDynamicRoomsAround(w, tx, ty)
            }
            val inv = s.inventory.toMutableList()
            val left = slot.count - cost
            inv[s.selectedHotbarIdx] = if (left > 0) slot.copy(count = left) else null
            _uiState.update { it.copy(inventory = inv) }
            return player
        }

        if (w.blocks[idx] != BlockId.AIR.id) return player
        if (meta.solid) {
            val tileLeft = tx * TILE_SIZE.toFloat()
            val tileRight = (tx + 1) * TILE_SIZE.toFloat()
            val tileTop = ty * TILE_SIZE.toFloat()
            val tileBottom = (ty + 1) * TILE_SIZE.toFloat()
            val overlapsPlayer = player.x + player.width > tileLeft &&
                player.x < tileRight &&
                player.y + player.height > tileTop &&
                player.y < tileBottom
            if (overlapsPlayer) return player
        }

        WorldParityEngine.evictOverlaySandFromTile(w, idx)
        w.blocks[idx] = placesBlock.id
        w.destroyedPixelCounts[idx] = 0
        WorldEngine.resetTilePixels(w, idx)
        w.floraMeta[idx] = ((item.woodSpecies ?: 0) and 0x03) or WorldEngine.PLAYER_PLACED_BIT
        w.markChunkDirtyAtTile(tx, ty)

        if (meta.solid && ty + 1 < w.height) {
            val belowIdx = (ty + 1) * w.width + tx
            if (w.blocks[belowIdx] == BlockId.DIRT.id && (w.floraMeta[belowIdx] and WorldEngine.GRASS_OVERLAY_BIT) != 0) {
                w.floraMeta[belowIdx] = w.floraMeta[belowIdx] and (WorldEngine.GRASS_OVERLAY_BIT or WorldEngine.GRASS_FLORA_MASK).inv()
                w.markChunkDirtyAtTile(tx, ty + 1)
            }
        }

        if (meta.solid || placesBlock == BlockId.DOOR) {
            WorldEngine.updateDynamicRoomsAround(w, tx, ty)
        }

        val inv = s.inventory.toMutableList()
        val left = slot.count - cost
        inv[s.selectedHotbarIdx] = if (left > 0) slot.copy(count = left) else null
        _uiState.update { it.copy(inventory = inv) }
        return player
    }

    private fun stepFishingBobberTick(
        world: WorldBuffers,
        player: PlayerState,
        activeItem: ItemDefinition?,
        dtMs: Long,
        dtFactor: Float
    ) {
        val bobber = activeBobber ?: return
        if (activeItem?.utilityKind != UtilityToolKind.FISHING_ROD) {
            activeBobber = null
            return
        }
        val pCenterX = player.x + player.width * 0.5f
        val pCenterY = player.y + player.height * 0.5f
        if (hypot(bobber.x - pCenterX, bobber.y - pCenterY) > 12f * TILE_SIZE) {
            activeBobber = null
            return
        }

        bobber.timerMs += dtMs
        when (bobber.phase) {
            FishingBobberPhase.CASTING -> {
                bobber.x += (bobber.targetWaterX - bobber.x) * min(1f, 0.25f * dtFactor)
                bobber.y += (bobber.targetWaterY - bobber.y) * min(1f, 0.25f * dtFactor)
                if (hypot(bobber.targetWaterX - bobber.x, bobber.targetWaterY - bobber.y) <= 3.5f || bobber.timerMs >= 320L) {
                    bobber.x = bobber.targetWaterX
                    bobber.y = bobber.targetWaterY
                    bobber.phase = FishingBobberPhase.FLOATING
                    bobber.timerMs = 0L
                    spawnCombatParticles(bobber.x, bobber.y, 4, 0xFF7DD3FC)
                }
            }
            FishingBobberPhase.FLOATING -> {
                val (waterPixels, _) = WorldEngine.countWaterSubPixelsInBasin(world, bobber.basinTx, bobber.basinTy)
                if (waterPixels < 24) {
                    activeBobber = null
                    return
                }
                bobber.y = bobber.targetWaterY + sin(bobber.timerMs * 0.006f) * 1.6f
                if (bobber.timerMs >= bobber.waitUntilBiteMs) {
                    bobber.phase = FishingBobberPhase.BITE
                    bobber.timerMs = 0L
                    spawnCombatParticles(bobber.x, bobber.y, 6, 0xFF38BDF8)
                }
            }
            FishingBobberPhase.BITE -> {
                bobber.y = bobber.targetWaterY + 3.5f + sin(bobber.timerMs * 0.03f) * 1.2f
                if (bobber.timerMs >= bobber.biteWindowMs) {
                    if (attackActive) {
                        reelInFishingCatch(bobber, world)
                        activeBobber = null
                    } else {
                        bobber.phase = FishingBobberPhase.FLOATING
                        bobber.timerMs = 0L
                        bobber.waitUntilBiteMs = Random.nextLong(1600L, 2900L)
                    }
                }
            }
        }
    }

    private fun reelInFishingCatch(bobber: FishingBobberState, world: WorldBuffers) {
        val isDeepCavern = bobber.basinTy > world.surfaceHeights[bobber.basinTx.coerceIn(0, world.width - 1)] + 24
        val roll = Random.nextFloat()
        val (caughtId, caughtCount, colorHex) = when {
            bobber.rodTier >= 1 && isDeepCavern && roll < 0.35f ->
                Triple("abyssal_anglerfish", 1, 0xFF2DD4BF)
            bobber.rodTier >= 1 && roll < 0.62f ->
                Triple("sunscale_perch", 1, 0xFFF59E0B)
            roll < 0.72f ->
                Triple("frontier_carp", 1, 0xFF38BDF8)
            roll < 0.88f ->
                if (bobber.rodTier >= 1) Triple("iron_pixels", 32, 0xFFCBD5E1)
                else Triple("copper_pixels", 24, 0xFFEA580C)
            else ->
                if (bobber.rodTier >= 1) Triple("quartz_pixels", 24, 0xFFC084FC)
                else Triple("sunscale_perch", 1, 0xFFF59E0B)
        }
        addItemToInventory(caughtId, caughtCount)
        val itemDef = GameRegistry.ITEM_REGISTRY[caughtId]
        spawnCombatParticles(bobber.x, bobber.y, 8, colorHex)
        floatingTexts.add(
            FloatingTextEntity(
                id = "fish_${System.nanoTime()}",
                x = bobber.x,
                y = bobber.y - 8f,
                text = "+$caughtCount ${itemDef?.name ?: caughtId}",
                colorHex = colorHex
            )
        )
    }

    /**
     * Section 6.2: Player Weapon Swing Damage Against Enemies
     */
    private fun applySwingToEnemies(
        centerX: Float,
        centerY: Float,
        aimAngleRad: Float,
        arcHalfRad: Float,
        swingStats: ResolvedSwingStats
    ) {
        val outerRadiusPx = swingStats.reachTiles * TILE_SIZE
        val iter = enemies.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            if (e.invulnerableMs > 0L) continue
            val ex = e.x + e.width * 0.5f
            val ey = e.y + e.height * 0.5f
            val dx = ex - centerX
            val dy = ey - centerY
            val distToEnemy = hypot(dx, dy)
            val maxReach = outerRadiusPx + max(e.width, e.height) * 0.55f

            if (distToEnemy <= maxReach) {
                val angleToEnemy = atan2(dy, dx)
                val angleDiff = abs(atan2(sin(angleToEnemy - aimAngleRad), cos(angleToEnemy - aimAngleRad)))
                if (angleDiff <= arcHalfRad + 0.32f) {
                    // mitigatedDamage = max(1, round(rawWeaponDamage - enemyDef.defense * 0.45))
                    val mitigatedDamage = max(1, (swingStats.damage - e.defense * 0.45f).roundToInt())
                    e.hp -= mitigatedDamage
                    e.hitFlashMs = 140L
                    e.invulnerableMs = 180L

                    // kbScale = max(0.2, 1 - enemyDef.knockbackResistance)
                    val kbScale = max(0.2f, 1f - e.knockbackResistance)
                    val knockDir = if (dx >= 0f) 1f else -1f
                    e.vx = knockDir * (3.2f + min(2.4f, swingStats.damage * 0.08f)) * kbScale
                    e.vy = -2.4f * kbScale

                    floatingTexts.add(
                        FloatingTextEntity(
                            id = "dmg_${System.nanoTime()}",
                            x = ex,
                            y = e.y - 4f,
                            text = "-$mitigatedDamage",
                            colorHex = 0xFFFACC15
                        )
                    )
                    spawnCombatParticles(ex, ey, 4, e.accentColorHex)

                    if (e.hp <= 0) {
                        droppedPixels.add(
                            DroppedPixelEntity(
                                id = "edrop_${System.nanoTime()}",
                                pixelItemId = e.dropItemId,
                                pixelCount = e.dropCount,
                                x = ex,
                                y = ey,
                                vx = (Random.nextFloat() - 0.5f) * 2.2f,
                                vy = -2.6f,
                                colorHex = e.primaryColorHex,
                                accentColorHex = e.accentColorHex
                            )
                        )
                        spawnCombatParticles(ex, ey, 7, e.primaryColorHex)
                        iter.remove()
                    }
                }
            }
        }
    }

    private fun stepFallingTreesTick(
        world: WorldBuffers,
        dtMs: Long,
        dtFactor: Float
    ) {
        if (fallingTrees.isEmpty()) return
        val iter = fallingTrees.iterator()
        while (iter.hasNext()) {
            val tree = iter.next()
            tree.elapsedMs += dtMs

            // Drop pivot downward if ground directly under pivot was excavated
            val pivotTx = (tree.pivotWorldX / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
            val belowTy = (tree.pivotWorldY / TILE_SIZE).toInt().coerceIn(0, world.height - 1)
            if (!WorldEngine.isFullSupportingBlockForTree(world, pivotTx, belowTy) &&
                !WorldEngine.collidesWithSolidSubPixels(world, tree.pivotWorldX - 4f, tree.pivotWorldY, 8f, 2f)
            ) {
                tree.vy = min(6.2f, tree.vy + 0.34f * dtFactor)
                val nextPivotY = tree.pivotWorldY + tree.vy * dtFactor
                if (!WorldEngine.collidesWithSolidSubPixels(world, tree.pivotWorldX - 4f, nextPivotY, 8f, 2f)) {
                    tree.pivotWorldY = nextPivotY
                } else {
                    tree.vy = 0f
                }
            } else {
                tree.vy = 0f
            }

            // Accelerate toppling rotation toward horizontal impact
            tree.angularVelocity += tree.fallDir * 0.16f * dtFactor
            tree.angleRad += tree.angularVelocity * dtFactor * 0.055f

            val targetAngle = 1.34f
            if (abs(tree.angleRad) >= targetAngle || tree.elapsedMs >= 780L) {
                val finalAngle = tree.angleRad.coerceIn(-targetAngle, targetAngle)
                WorldEngine.spawnDropsForFelledTreeTiles(
                    species = tree.species,
                    pivotWorldX = tree.pivotWorldX,
                    pivotWorldY = tree.pivotWorldY,
                    fallDir = tree.fallDir,
                    angleRad = finalAngle,
                    tiles = tree.tiles,
                    outDrops = droppedPixels
                )
                val cosA = cos(finalAngle)
                val sinA = sin(finalAngle)
                val leafColor = when (tree.species) {
                    1 -> 0xFF22C55EL
                    2 -> 0xFF0D9488L
                    else -> 0xFF16A34AL
                }
                val woodColor = when (tree.species) {
                    1 -> 0xFFD6C7B2L
                    2 -> 0xFF3B2314L
                    else -> 0xFF78350FL
                }
                // Impact burst particles along the fallen trunk and canopy
                for (sample in 1..4) {
                    val localY = -sample * TILE_SIZE * 1.4f
                    val px = tree.pivotWorldX - localY * sinA
                    val py = tree.pivotWorldY + localY * cosA
                    spawnCombatParticles(px, py, 4, if (sample <= 2) woodColor else leafColor)
                }
                iter.remove()
            }
        }
    }

    private fun spawnCombatParticles(x: Float, y: Float, count: Int, colorHex: Long) {
        repeat(count) {
            combatParticles.add(
                CombatParticleEntity(
                    x = x,
                    y = y,
                    vx = (Random.nextFloat() - 0.5f) * 3.2f,
                    vy = -Random.nextFloat() * 2.8f - 0.5f,
                    sizePx = Random.nextFloat() * 1.8f + 2.0f,
                    colorHex = colorHex,
                    ttlMs = 360L,
                    maxTtlMs = 360L
                )
            )
        }
    }

    /**
     * Section 7.1, 7.2 & 7.3: Global Enemy Spawning, Safe-Zone Exclusions & Multi-Phase Locomotion State Machines
     */
    private fun stepEnemiesTick(
        world: WorldBuffers,
        player: PlayerState,
        dtMs: Long,
        dtFactor: Float,
        sunBrightness: Float
    ): PlayerState {
        if (!ENABLE_ENEMY_SPAWNING) {
            if (enemies.isNotEmpty()) {
                enemies.clear()
            }
            return player
        }

        var curPlayer = player
        val pCenterX = curPlayer.x + curPlayer.width * 0.5f
        val pCenterY = curPlayer.y + curPlayer.height * 0.5f
        val isDaytime = sunBrightness >= 0.42f

        // Section 7.1: Spawn Attempt every 12,000 ms (MAX_ACTIVE_ENEMIES = 5) using parity viewport & safe-zone spawner
        enemySpawnTimerMs += dtMs
        if (enemySpawnTimerMs >= WorldParityEngine.ENEMY_SPAWN_INTERVAL_MS && enemies.size < WorldParityEngine.MAX_ACTIVE_ENEMIES) {
            enemySpawnTimerMs = 0L
            val camLeftX = (pCenterX - liveViewportWorldW * 0.5f).coerceIn(0f, (world.width * TILE_SIZE - liveViewportWorldW).coerceAtLeast(0f))
            val camTopY = (pCenterY - liveViewportWorldH * 0.5f).coerceIn(0f, (world.height * TILE_SIZE - liveViewportWorldH).coerceAtLeast(0f))
            WorldParityEngine.trySpawnEnemyParity(
                world = world,
                enemies = enemies,
                player = curPlayer,
                cameraX = camLeftX,
                cameraY = camTopY,
                viewWorldW = liveViewportWorldW,
                viewWorldH = liveViewportWorldH,
                sunBrightness = sunBrightness
            )
        }

        val iter = enemies.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            e.hitFlashMs = (e.hitFlashMs - dtMs).coerceAtLeast(0L)
            e.invulnerableMs = (e.invulnerableMs - dtMs).coerceAtLeast(0L)
            e.animPhase += dtFactor * 0.14f

            val ex = e.x + e.width * 0.5f
            val ey = e.y + e.height * 0.5f
            val dx = pCenterX - ex
            val dy = pCenterY - ey
            val distPx = hypot(dx, dy)
            val distTiles = distPx / TILE_SIZE

            // Section 7.1: Despawn Rules
            if (distTiles > 62f) {
                iter.remove()
                continue
            }
            if (distTiles > 48f) {
                e.farTimerMs += dtMs
                if (e.farTimerMs >= 6_000L) {
                    iter.remove()
                    continue
                }
            } else {
                e.farTimerMs = 0L
            }
            // Nocturnal Night Wraiths despawn in daytime when > 18 tiles from player
            if (e.archetypeId == "night_wraith" && isDaytime && distTiles > 18f) {
                iter.remove()
                continue
            }

            // Step signature 4-phase movement state machine (Section 7.3)
            e.wasOnGround = e.onGround
            stepEnemyArchetypeLocomotion(world, e, dx, dy, distTiles, dtMs, dtFactor)

            // Apply velocity & terrain collision
            if (e.isFlyer) {
                val nx = (e.x + e.vx * dtFactor).coerceIn(TILE_SIZE.toFloat(), (world.width - 2) * TILE_SIZE.toFloat())
                val ny = (e.y + e.vy * dtFactor).coerceIn(TILE_SIZE.toFloat(), (world.height - 4) * TILE_SIZE.toFloat())
                if (!collidesWithSolidTerrain(world, nx, e.y, e.width, e.height)) e.x = nx else e.vx = -e.vx * 0.5f
                if (!collidesWithSolidTerrain(world, e.x, ny, e.width, e.height)) e.y = ny else e.vy = -e.vy * 0.5f
            } else {
                val grav = if (e.style == EnemyLocomotionStyle.HOPPER) 0.34f else 0.36f
                e.vy = min(9.2f, e.vy + grav * dtFactor)

                var nx = (e.x + e.vx * dtFactor).coerceIn(TILE_SIZE.toFloat(), (world.width - 2) * TILE_SIZE.toFloat())
                if (collidesWithSolidTerrain(world, nx, e.y, e.width, e.height)) {
                    // Step-up or jump over 1-tile obstacle for walkers
                    if (e.onGround && !collidesWithSolidTerrain(world, nx, e.y - TILE_SIZE, e.width, e.height)) {
                        e.y -= TILE_SIZE * 0.5f
                    } else {
                        nx = e.x
                        if (e.onGround && e.style == EnemyLocomotionStyle.WALKER) {
                            e.vy = e.jumpVy * 0.75f
                        }
                    }
                }
                e.x = nx

                val ny = (e.y + e.vy * dtFactor).coerceIn(TILE_SIZE.toFloat(), (world.height - 4) * TILE_SIZE.toFloat())
                if (collidesWithSolidTerrain(world, e.x, ny, e.width, e.height)) {
                    if (e.vy > 0f) e.onGround = true
                    e.vy = 0f
                } else {
                    e.y = ny
                    e.onGround = false
                }
            }

            // Section 5.2: Enemy Contact Damage & Knockback (i-frames = 42 frames = 700ms)
            if (curPlayer.invulnerableMs <= 0L) {
                val overlaps = curPlayer.x + curPlayer.width > e.x &&
                    curPlayer.x < e.x + e.width &&
                    curPlayer.y + curPlayer.height > e.y &&
                    curPlayer.y < e.y + e.height
                if (overlaps) {
                    val defense = WorldEngine.getPlayerGearStats(curPlayer).totalDefense
                    val netDmg = max(2, e.contactDamage - floor(defense * 0.45f).toInt())
                    val nextHp = curPlayer.hp - netDmg
                    floatingTexts.add(
                        FloatingTextEntity(
                            id = "phit_${System.nanoTime()}",
                            x = pCenterX,
                            y = curPlayer.y - 6f,
                            text = "-$netDmg",
                            colorHex = 0xFFEF4444
                        )
                    )
                    val kbDir = if (pCenterX >= ex) 1f else -1f
                    curPlayer = if (nextHp <= 0) {
                        showBanner("Excavator Defeated", "Respawned at Homestead Spawn Point", 0xFFB52B36)
                        curPlayer.copy(
                            x = curPlayer.spawnX,
                            y = curPlayer.spawnY,
                            vx = 0f,
                            vy = 0f,
                            hp = curPlayer.maxHp,
                            invulnerableTimer = 1400L,
                            hitAnimTimerMs = 720L
                        )
                    } else {
                        curPlayer.copy(
                            hp = nextHp,
                            vx = kbDir * 3.4f,
                            vy = -2.8f,
                            invulnerableTimer = 700L,
                            hitAnimTimerMs = 420L
                        )
                    }
                }
            }
        }
        return curPlayer
    }

    /**
     * Section 7.3: Signature Multi-Phase Enemy Movement State Machines ('idle' -> 'windup' -> 'active' -> 'recover')
     */
    private fun stepEnemyArchetypeLocomotion(
        world: WorldBuffers,
        e: EnemyEntity,
        dxToPlayer: Float,
        dyToPlayer: Float,
        distTiles: Float,
        dtMs: Long,
        dtFactor: Float
    ) {
        val dirX = if (dxToPlayer >= 0f) 1 else -1
        e.phaseTimerMs += dtMs
        val ratio = (e.phaseTimerMs.toFloat() / e.phaseDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        e.shakeOffsetX = 0f

        when (e.archetypeId) {
            // 1. Gelatinous & Fungal Hoppers (meadow_slime, spore_stalker):
            //    Visible gelatinous jiggle before bouncing, variable pauses, variable height & arc
            "meadow_slime", "spore_stalker" -> {
                if (e.onGround && e.phase != EnemyMovementPhase.ACTIVE) {
                    e.vx = 0f // Ground Friction Rule: never slides along ground
                }
                when (e.phase) {
                    EnemyMovementPhase.IDLE -> {
                        val idleWobble = sin(e.animPhase * 1.9f) * 0.03f
                        e.scaleX = 1f + idleWobble
                        e.scaleY = 1f - idleWobble * 0.8f
                        e.facing = dirX
                        if (e.phaseTimerMs >= e.phaseDurationMs && e.onGround) {
                            e.phase = EnemyMovementPhase.WINDUP
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = Random.nextLong(380L, 640L)
                            e.nextJumpHeightMult = 0.62f + Random.nextFloat() * 0.86f
                            e.nextJumpArcMult = 0.65f + Random.nextFloat() * 1.75f
                        }
                    }
                    EnemyMovementPhase.WINDUP -> {
                        // Multi-frequency gelatinous pre-bounce jiggle + squash windup
                        val jiggle = sin(e.phaseTimerMs * 0.052f) * 0.14f + sin(e.phaseTimerMs * 0.115f) * 0.06f
                        val chargeSquash = 0.18f + 0.16f * ((e.nextJumpHeightMult - 0.62f) / 0.86f).coerceIn(0f, 1f)
                        e.shakeOffsetX = (sin(e.phaseTimerMs * 0.14f) * (1.2f + ratio * 1.1f)).roundToInt().toFloat()
                        e.scaleX = (1f + chargeSquash * ratio + jiggle).coerceIn(0.75f, 1.50f)
                        e.scaleY = (1f - chargeSquash * 0.88f * ratio - jiggle * 0.9f).coerceIn(0.58f, 1.35f)
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.ACTIVE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 1400L
                            e.facing = dirX
                            e.vy = e.jumpVy * e.nextJumpHeightMult
                            e.vx = e.facing * e.speed * e.nextJumpArcMult
                            e.onGround = false
                        }
                    }
                    EnemyMovementPhase.ACTIVE -> {
                        val stretch = (abs(e.vy) * 0.055f).coerceIn(0.06f, 0.28f)
                        e.scaleX = 1f - stretch * 0.72f
                        e.scaleY = 1f + stretch
                        if (!e.wasOnGround && e.onGround) {
                            e.vx = 0f
                            e.phase = EnemyMovementPhase.RECOVER
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = Random.nextLong(210L, 340L)
                            val puffCount = if (e.nextJumpHeightMult > 1.1f) 7 else 4
                            spawnCombatParticles(
                                x = e.x + e.width * 0.5f,
                                y = e.y + e.height,
                                count = puffCount,
                                colorHex = e.primaryColorHex
                            )
                        }
                    }
                    EnemyMovementPhase.RECOVER -> {
                        val rec = 1f - ratio
                        val settleWobble = sin(e.phaseTimerMs * 0.045f) * 0.09f * rec
                        e.scaleX = 1f + 0.26f * rec + settleWobble
                        e.scaleY = 1f - 0.23f * rec - settleWobble
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.hopCycleIndex = (e.hopCycleIndex + 1) % 4
                            e.phase = EnemyMovementPhase.IDLE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = if (e.archetypeId == "meadow_slime") {
                                Random.nextLong(480L, 2150L)
                            } else {
                                Random.nextLong(420L, 1850L)
                            }
                        }
                    }
                }
            }

            // 2. Pouncing Lupine Predator (timber_fang)
            "timber_fang" -> {
                when (e.phase) {
                    EnemyMovementPhase.IDLE -> {
                        e.facing = dirX
                        e.vx = e.facing * e.speed * 0.85f
                        e.scaleX = 1f
                        e.scaleY = 1f
                        if (e.phaseTimerMs >= e.phaseDurationMs && e.onGround && distTiles in 2.0f..10.5f) {
                            e.phase = EnemyMovementPhase.WINDUP
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 380L
                            spawnCombatParticles(e.x + e.width * 0.5f, e.y + e.height, 3, 0xFFD6C7B2)
                        }
                    }
                    EnemyMovementPhase.WINDUP -> {
                        e.vx = 0f
                        e.shakeOffsetX = if ((e.phaseTimerMs / 40L) % 2L == 0L) 1f else -1f
                        e.scaleX = 1f + 0.14f * ratio
                        e.scaleY = 1f - 0.18f * ratio
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.ACTIVE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 540L
                            e.facing = dirX
                            e.vx = e.facing * e.speed * 2.15f
                            e.vy = -4.3f
                        }
                    }
                    EnemyMovementPhase.ACTIVE -> {
                        e.scaleX = 1.14f
                        e.scaleY = 0.91f
                        if (e.phaseTimerMs >= e.phaseDurationMs || (!e.wasOnGround && e.onGround)) {
                            e.phase = EnemyMovementPhase.RECOVER
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 260L
                        }
                    }
                    EnemyMovementPhase.RECOVER -> {
                        e.vx *= 0.65f.pow(dtFactor)
                        val rec = 1f - ratio
                        e.scaleX = 1f + 0.10f * rec
                        e.scaleY = 1f - 0.10f * rec
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.IDLE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = Random.nextLong(1050L, 1551L)
                        }
                    }
                }
            }

            // 3. Heavy Tectonic Golem (basalt_brute)
            "basalt_brute" -> {
                when (e.phase) {
                    EnemyMovementPhase.IDLE -> {
                        e.vx = 0f
                        e.scaleX = 1f
                        e.scaleY = 1f
                        e.facing = dirX
                        if (e.phaseTimerMs >= 320L) {
                            e.phase = EnemyMovementPhase.WINDUP
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 260L
                        }
                    }
                    EnemyMovementPhase.WINDUP -> {
                        e.vx = 0f
                        e.scaleX = 0.96f
                        e.scaleY = 1f + 0.07f * ratio
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.ACTIVE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 380L
                            e.facing = dirX
                        }
                    }
                    EnemyMovementPhase.ACTIVE -> {
                        e.vx = e.facing * e.speed * 1.55f
                        e.scaleX = 1.04f
                        e.scaleY = 0.97f
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.RECOVER
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 300L
                            spawnCombatParticles(e.x + e.width * 0.5f, e.y + e.height, 6, e.accentColorHex)
                        }
                    }
                    EnemyMovementPhase.RECOVER -> {
                        e.vx = 0f
                        val rec = 1f - ratio
                        e.scaleX = 1f + 0.09f * rec
                        e.scaleY = 1f - 0.08f * rec
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.IDLE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 320L
                        }
                    }
                }
            }

            // 4. Chitin & Carapace Skitterers (briar_beetle, dune_scorpion, granite_crawler)
            "briar_beetle", "dune_scorpion", "granite_crawler" -> {
                when (e.phase) {
                    EnemyMovementPhase.IDLE -> {
                        e.vx = 0f
                        e.scaleX = 1f
                        e.scaleY = 1f
                        e.facing = dirX
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            if (distTiles <= 4.8f) {
                                e.phase = EnemyMovementPhase.WINDUP
                                e.phaseTimerMs = 0L
                                e.phaseDurationMs = 220L
                            } else {
                                e.phase = EnemyMovementPhase.ACTIVE
                                e.phaseTimerMs = 0L
                                e.phaseDurationMs = Random.nextLong(460L, 721L)
                            }
                        }
                    }
                    EnemyMovementPhase.WINDUP -> {
                        e.vx = 0f
                        e.shakeOffsetX = if ((e.phaseTimerMs / 35L) % 2L == 0L) 1f else -1f
                        e.scaleX = 1.09f
                        e.scaleY = 0.90f
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.ACTIVE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = Random.nextLong(460L, 721L)
                            e.facing = dirX
                        }
                    }
                    EnemyMovementPhase.ACTIVE, EnemyMovementPhase.RECOVER -> {
                        e.vx = e.facing * e.speed * 1.52f
                        e.scaleX = 1.04f
                        e.scaleY = 0.96f
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.IDLE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = Random.nextLong(280L, 451L)
                        }
                    }
                }
            }

            // 5A. Medusa Jet Pulse Flyer (abyssal_floater)
            "abyssal_floater" -> {
                val dist = hypot(dxToPlayer, dyToPlayer).coerceAtLeast(1f)
                when (e.phase) {
                    EnemyMovementPhase.IDLE -> {
                        e.vx *= 0.92f.pow(dtFactor)
                        e.vy *= 0.92f.pow(dtFactor)
                        e.scaleX = 1f
                        e.scaleY = 1f
                        if (e.phaseTimerMs >= 420L) {
                            e.phase = EnemyMovementPhase.WINDUP
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 460L
                        }
                    }
                    EnemyMovementPhase.WINDUP -> {
                        e.scaleX = 1f - 0.13f * ratio
                        e.scaleY = 1f + 0.13f * ratio
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.ACTIVE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 540L
                            e.facing = dirX
                            e.vx = (dxToPlayer / dist) * e.speed * 1.75f
                            e.vy = (dyToPlayer / dist) * e.speed * 1.55f - 0.65f
                            spawnCombatParticles(e.x + e.width * 0.5f, e.y + e.height, 4, e.accentColorHex)
                        }
                    }
                    EnemyMovementPhase.ACTIVE, EnemyMovementPhase.RECOVER -> {
                        e.scaleX = 1.13f
                        e.scaleY = 0.89f
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.IDLE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 420L
                        }
                    }
                }
            }

            // 5B. Flutter & Swoop Dive Flyers (cavern_bat, scarab_flyer)
            "cavern_bat", "scarab_flyer" -> {
                val dist = hypot(dxToPlayer, dyToPlayer).coerceAtLeast(1f)
                when (e.phase) {
                    EnemyMovementPhase.IDLE -> {
                        e.facing = dirX
                        val targetHoverY = dyToPlayer - 28f
                        val hDist = hypot(dxToPlayer, targetHoverY).coerceAtLeast(1f)
                        e.vx = (dxToPlayer / hDist) * e.speed
                        e.vy = (targetHoverY / hDist) * e.speed + sin(e.animPhase * 2.6f) * 0.95f
                        e.scaleX = 1f
                        e.scaleY = 1f
                        if (e.phaseTimerMs >= e.phaseDurationMs && distTiles <= 9.5f) {
                            e.phase = EnemyMovementPhase.WINDUP
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 260L
                        }
                    }
                    EnemyMovementPhase.WINDUP -> {
                        e.vx = 0f
                        e.vy = -0.35f
                        e.shakeOffsetX = if ((e.phaseTimerMs / 35L) % 2L == 0L) 1f else -1f
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.ACTIVE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 460L
                            e.facing = dirX
                            e.vx = (dxToPlayer / dist) * e.speed * 1.75f
                            e.vy = (dyToPlayer / dist) * e.speed * 1.75f
                        }
                    }
                    EnemyMovementPhase.ACTIVE -> {
                        e.scaleX = 1.08f
                        e.scaleY = 0.92f
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.RECOVER
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 320L
                        }
                    }
                    EnemyMovementPhase.RECOVER -> {
                        e.vy = -1.1f
                        e.scaleX = 1f
                        e.scaleY = 1f
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.IDLE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = Random.nextLong(850L, 1251L)
                        }
                    }
                }
            }

            // 5C. Phase-Glide & Charged Linear Dart Flyers (night_wraith, quartz_sentinel, magma_imp)
            else -> {
                val dist = hypot(dxToPlayer, dyToPlayer).coerceAtLeast(1f)
                when (e.phase) {
                    EnemyMovementPhase.IDLE -> {
                        e.facing = dirX
                        e.vx = (dxToPlayer / dist) * e.speed * 0.85f
                        e.vy = (dyToPlayer / dist) * e.speed * 0.85f + sin(e.animPhase * 1.35f) * 0.55f
                        e.scaleX = 1f
                        e.scaleY = 1f
                        if (e.phaseTimerMs >= e.phaseDurationMs && distTiles <= 11.0f) {
                            e.phase = EnemyMovementPhase.WINDUP
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 360L
                            spawnCombatParticles(e.x + e.width * 0.5f, e.y + e.height * 0.5f, 3, e.accentColorHex)
                        }
                    }
                    EnemyMovementPhase.WINDUP -> {
                        e.vx = 0f
                        e.vy = 0f
                        e.shakeOffsetX = if ((e.phaseTimerMs / 35L) % 2L == 0L) 1.1f else -1.1f
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.ACTIVE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = 420L
                            e.facing = dirX
                            e.vx = (dxToPlayer / dist) * e.speed * 1.85f
                            e.vy = (dyToPlayer / dist) * e.speed * 1.85f
                        }
                    }
                    EnemyMovementPhase.ACTIVE, EnemyMovementPhase.RECOVER -> {
                        e.scaleX = 1.08f
                        e.scaleY = 0.93f
                        if (e.phaseTimerMs >= e.phaseDurationMs) {
                            e.phase = EnemyMovementPhase.IDLE
                            e.phaseTimerMs = 0L
                            e.phaseDurationMs = Random.nextLong(950L, 1401L)
                        }
                    }
                }
            }
        }
    }

    /**
     * Section 7.1: Spawn Distance Ring 16..32 tiles from player + Safe-Zone Exclusions
     */
    private fun trySpawnOffscreenBibleEnemy(
        world: WorldBuffers,
        player: PlayerState,
        isDaytime: Boolean
    ) {
        val pTx = ((player.x + player.width * 0.5f) / TILE_SIZE).toInt()
        val pTy = ((player.y + player.height * 0.5f) / TILE_SIZE).toInt()
        val spawnInitTx = (player.spawnX / TILE_SIZE).toInt()
        val spawnInitTy = (player.spawnY / TILE_SIZE).toInt()

        repeat(6) {
            val side = if (Random.nextBoolean()) 1 else -1
            val distTiles = Random.nextInt(16, 33) // Section 7.1: 16..32 tiles outside player position (at least 2 tiles outside viewport)
            val sTx = (pTx + side * distTiles).coerceIn(16, world.width - 16)
            val sTy = if (pTy > world.surfaceHeights[pTx] + 10) {
                (pTy + Random.nextInt(-10, 11)).coerceIn(world.surfaceHeights[sTx] + 6, world.height - 8)
            } else {
                (world.surfaceHeights[sTx] - 2).coerceAtLeast(6)
            }

            // Safe-Zone Exclusion 3: Within 18 tiles of initial world spawn point
            if (hypot((sTx - spawnInitTx).toFloat(), (sTy - spawnInitTy).toFloat()) <= 18f) return@repeat

            // Safe-Zone Exclusion 1 & 4: Room wall or liquid/solid in 2x2 clearance box
            var safeZoneOrBlocked = false
            for (dy in 0..1) {
                for (dx in 0..1) {
                    val checkIdx = (sTy + dy) * world.width + (sTx + dx)
                    val wId = WallId.fromInt(world.walls[checkIdx])
                    if (wId.isPlayerRoomWall ||
                        world.fluids[checkIdx] > 0.08f ||
                        WorldEngine.isTileSolidForCollision(world, sTx + dx, sTy + dy)
                    ) {
                        safeZoneOrBlocked = true
                    }
                }
            }
            if (safeZoneOrBlocked) return@repeat

            // Safe-Zone Exclusion 2: Within 18 tiles of any placed BlockId.BED
            val bedMinX = (sTx - 18).coerceAtLeast(0)
            val bedMaxX = (sTx + 18).coerceAtMost(world.width - 1)
            val bedMinY = (sTy - 18).coerceAtLeast(0)
            val bedMaxY = (sTy + 18).coerceAtMost(world.height - 1)
            for (by in bedMinY..bedMaxY) {
                for (bx in bedMinX..bedMaxX) {
                    if (BlockId.fromInt(world.blocks[by * world.width + bx]) == BlockId.BED &&
                        hypot((sTx - bx).toFloat(), (sTy - by).toFloat()) <= 18f
                    ) {
                        safeZoneOrBlocked = true
                        break
                    }
                }
                if (safeZoneOrBlocked) break
            }
            if (safeZoneOrBlocked) return@repeat

            val spawnBiome = WorldEngine.getBiomeAtTile(sTx, sTy, world.width, world.height, world.desertOnWest)
            val eligible = GameRegistry.ENEMY_ARCHETYPES.values.filter { def ->
                spawnBiome in def.biomes &&
                    (!def.diurnalOnly || isDaytime) &&
                    (!def.nocturnalOnly || !isDaytime)
            }
            val chosen = eligible.randomOrNull() ?: GameRegistry.ENEMY_ARCHETYPES.values.first()

            enemies.add(
                EnemyEntity(
                    id = "en_${System.nanoTime()}",
                    archetypeId = chosen.id,
                    name = chosen.name,
                    x = sTx * TILE_SIZE.toFloat(),
                    y = sTy * TILE_SIZE.toFloat(),
                    width = chosen.width,
                    height = chosen.height,
                    style = chosen.style,
                    hp = chosen.maxHp,
                    maxHp = chosen.maxHp,
                    contactDamage = chosen.contactDamage,
                    defense = chosen.defense,
                    speed = chosen.speed,
                    jumpVy = chosen.jumpVy,
                    knockbackResistance = chosen.knockbackResistance,
                    isFlyer = chosen.style == EnemyLocomotionStyle.FLYER,
                    darkColorHex = chosen.darkColorHex,
                    secondaryColorHex = chosen.secondaryColorHex,
                    primaryColorHex = chosen.primaryColorHex,
                    accentColorHex = chosen.accentColorHex,
                    dropItemId = chosen.dropItemId,
                    dropCount = Random.nextInt(chosen.dropMin, chosen.dropMax + 1),
                    phaseDurationMs = if (chosen.id == "meadow_slime" || chosen.id == "spore_stalker") {
                        Random.nextLong(450L, 1950L)
                    } else {
                        900L
                    }
                )
            )
            return
        }
    }

    private fun collidesWithSolidTerrain(
        world: WorldBuffers,
        x: Float,
        y: Float,
        w: Float,
        h: Float
    ): Boolean {
        return WorldEngine.collidesWithSolidSubPixels(world, x, y, w, h)
    }

    private fun collidesWithPlatformFloor(
        world: WorldBuffers,
        x: Float,
        prevY: Float,
        nextY: Float,
        w: Float,
        h: Float
    ): Boolean {
        val prevFootTy = floor((prevY + h - 0.5f) / TILE_SIZE).toInt()
        val nextFootTy = floor((nextY + h) / TILE_SIZE).toInt()
        if (nextFootTy < prevFootTy) return false

        val minTx = floor((x + 1.5f) / TILE_SIZE).toInt()
        val maxTx = floor((x + w - 1.5f) / TILE_SIZE).toInt()
        for (tx in minTx..maxTx) {
            if (WorldEngine.isTilePlatform(world, tx, nextFootTy)) {
                val platTop = nextFootTy * TILE_SIZE.toFloat()
                if (prevY + h <= platTop + 5f && nextY + h >= platTop) {
                    return true
                }
            }
        }
        return false
    }
}
