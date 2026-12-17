package com.example.kpkn.screens.workout
import com.example.kpkn.data.models.performedPurpose

import com.example.kpkn.ui.tour.TourAnchors
import com.example.kpkn.ui.tour.tourAnchor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kpkn.ui.design.KpknType
import com.example.kpkn.screens.onboarding.design.WizardColors
import androidx.compose.ui.zIndex
import kotlin.math.absoluteValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.kpkn.data.models.*
import com.example.kpkn.domain.exercises.nicknameKey
import com.example.kpkn.domain.sessionassistant.SeriesTechnique
import com.example.kpkn.domain.workout.isSetDone
import com.example.kpkn.domain.workout.isVolumeReplacedTechnique
import com.example.kpkn.screens.workout.components.LocalLivePagerAdaptScale
import com.example.kpkn.screens.workout.components.LocalLivePagerShouldReflow
import com.example.kpkn.screens.workout.components.LocalLivePagerWorkingSetVisualHeightPx
import com.example.kpkn.screens.workout.components.LocalLiveViewportPolicy
import com.example.kpkn.ui.adapt.LocalViewportAdapt
import com.example.kpkn.ui.adapt.LiveViewportPolicyMath
import com.example.kpkn.screens.workout.components.SetInputCardV2
import com.example.kpkn.screens.workout.components.WorkoutMobilityChecklistItem
import com.example.kpkn.screens.workout.components.WorkoutWarmupDisplaySet
import com.example.kpkn.screens.workout.components.WorkoutUiTokens
import com.example.kpkn.screens.workout.design.completedVideoCorrectionPatch
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import com.example.kpkn.ui.components.KpknAlertDialog


@Composable
internal fun WorkoutV2Body(
    modifier: Modifier,
    uiState: WorkoutUiState,
    settings: com.example.kpkn.data.models.Settings,
    viewModel: WorkoutViewModel,
    currentExercise: Exercise?,
    visibleExercises: List<Exercise>,
    currentSet: ExerciseSet?,
    selectedContextTab: WorkoutExerciseContextTab?,
    onSelectedContextTabChange: (WorkoutExerciseContextTab?) -> Unit,
    sessionAccentColor: Color,
    headerExerciseName: String,
    headerExerciseChips: List<String> = emptyList(),
    headerSessionName: String,
    headerGroupName: String?,
    headerStartTimeMs: Long,
    headerIsComplete: Boolean,
    headerBackground: SessionBackground?,
    headerProgram: com.example.kpkn.data.models.Program? = null,
    headerExerciseTag: String?,
    onToggleVoice: () -> Unit = {},
    onStoryClick: () -> Unit = {},
    onMoreSessionOptionsClick: () -> Unit = {},
    rmSelectedWeight: Double? = null,
    onRmWeightConsumed: () -> Unit = {},
    onExpandHistory: () -> Unit,
    onExpandTags: () -> Unit,
    onExpandSetup: () -> Unit,
    onExpandReplace: () -> Unit,
    onExpandEdit: () -> Unit,
    /** «Editar» de las opciones de una serie: abre las series del ejercicio en el que se pulsó (no siempre el de turno). */
    onEditExercise: (exerciseId: String) -> Unit = {},
    onEditExerciseAtSet: (exerciseId: String, setIndex: Int) -> Unit = { id, _ -> onEditExercise(id) },
    onRequestCardioGps: (exerciseId: String, setIndex: Int) -> Unit = { _, _ -> },
    onRequestCardioStart: (CardioStartTarget) -> Unit = {},
    recordActionHolder: RecordActionHolder = remember { RecordActionHolder() },
    recordFabHolder: RecordFabHolder = remember { RecordFabHolder() },
    adaptActionHolder: AdaptActionHolder = remember { AdaptActionHolder() },
    liveSetStepperHolder: LiveSetStepperHolder = remember { LiveSetStepperHolder() },
    cardsHazeState: HazeState = remember { HazeState() },
    isUnilateral: Boolean = false,
    selectedUnilateralSideOverride: String? = null,
    onSelectedUnilateralSideOverride: (String?) -> Unit = {},
    activeSide: String? = null,
    showingPostExerciseCard: Boolean = false,
    isMobilityActive: Boolean = false,
    isWarmupActive: Boolean = false,
    warmupDisplaySets: List<WorkoutWarmupDisplaySet> = emptyList(),
    warmupWorkingWeight: Double? = null,
    catalogV2: com.example.kpkn.domain.exercises.catalogv2.ExerciseCatalogV2? = null,
    overlayHazeState: HazeState = remember { HazeState() },
    roadmapExpanded: Boolean = false,
    dockBottomClearance: Dp = 140.dp,
    onCreateSuperset: () -> Unit = {},
    onReplaceExercise: (String) -> Unit = {},
    requestLiveTagList: Boolean = false,
    onRequestLiveTagListConsumed: () -> Unit = {},
    skipExerciseLabel: String? = null,
    onSkipExercise: (() -> Unit)? = null,
    onRetryPendingCaptures: () -> Unit = {},
    onOpenTechniqueAnalysis: (String) -> Unit = {},
    liveSessionView: LiveSessionView = LiveSessionView.CARDS,
    onOpenExerciseOptions: (exerciseId: String) -> Unit = {},
    onOpenSupersetSettings: (groupId: String) -> Unit = {},
    sessionTimeRequest: Int = 0,
    onOpenTechniqueInCards: () -> Unit = {},
) {
    val videoAnalysis by viewModel.videoAnalysisBySetKey.collectAsStateWithLifecycle()
    val videoThumbBadges by viewModel.videoThumbBadgeByMediaId.collectAsStateWithLifecycle()
    // «Avanzado» o «Parciales y ROM» pedidos desde «Opciones de la serie» (ejercicio, serie, panel): los abre la tarjeta o la Lista.
    var seriesPanelRequest by remember { mutableStateOf<Triple<String, Int, String>?>(null) }
    var imbalanceBannerDismissedKey by remember { mutableStateOf<String?>(null) }
    var imbalanceBannerReopenNonce by remember { mutableIntStateOf(0) }
    val restVideoMedia by viewModel.mediaCapture.sessionMedia.collectAsStateWithLifecycle()
    val restVideoKey = uiState.setJustLoggedKey
    val restVideo = restVideoKey?.let(videoAnalysis::get)
    val restVideoSlot: (@Composable () -> Unit)? = if (restVideoKey != null && restVideo != null) {
        { com.example.kpkn.screens.workout.design.WorkoutRestVideoLine(
            media = restVideoMedia.firstOrNull { it.id == restVideo.mediaId },
            value = restVideo,
            badge = videoThumbBadges[restVideo.mediaId],
            onPatch = { viewModel.patchCompletedSet(restVideoKey, it) },
            onOpenAnalysis = onOpenTechniqueAnalysis,
            onRetryAnalysis = { viewModel.retryVideoAnalysis(it) },
        ) }
    } else null

    val allUserTags by viewModel.allUserTags.collectAsStateWithLifecycle()
    val cardioGpsState by viewModel.cardioGpsState.collectAsStateWithLifecycle()
    val cardioHealthState by viewModel.cardioHealthState.collectAsStateWithLifecycle()
    val cardioStartCountdown by viewModel.cardioStartCountdown.collectAsStateWithLifecycle()
    val restTimerRemaining by viewModel.restTimerRemaining.collectAsStateWithLifecycle()
    val restShapeChoice by viewModel.restClockShapeChoice.collectAsStateWithLifecycle()
    val openMediaFaceExerciseId by viewModel.mediaCapture.requestOpenMediaFaceExerciseId.collectAsStateWithLifecycle()
    fun cardioStartCountdownFor(exerciseId: String, setIndex: Int, setId: String?): CardioStartCountdown? =
        cardioStartCountdown.takeIf {
            cardioCountdownBelongsToPage(it, uiState.startTimeMs, exerciseId, setIndex, setId)
        }
    val workingRestActive = uiState.isRestTimerRunning &&
        uiState.restModalState != null &&
        uiState.restModalState?.kind != RestTimerKind.WARMUP
    val warmupRestActive = uiState.isRestTimerRunning &&
        uiState.restModalState?.kind == RestTimerKind.WARMUP
    // LV6: la forma del reloj que eligió la persona, «Descanso cumplido» como una página más del paginador (con el descanso minimizado)
    // y el chip «Descanso 2:41 · +15 s» de cuando el descanso sigue corriendo y otra página está a la vista.
    val restOverrunOnCard = uiState.restOverrun != null && uiState.isRestMinimized && !uiState.isRestTimerRunning
    val restChipHolder = remember { com.example.kpkn.screens.workout.components.RestChipHolder() }
    var cardioLocked by remember(currentExercise?.id) { mutableStateOf(false) }
    var cardioShowContext by remember(currentExercise?.id) { mutableStateOf(true) }
    LaunchedEffect(currentExercise?.id, currentExercise?.cardioDetails?.requiresGps) {
        currentExercise
            ?.takeIf { it.isCardio && it.cardioDetails?.requiresGps == true }
            ?.let(viewModel::restoreCardioGpsIfAvailable)
    }
    var pendingUpdateAction by remember { mutableStateOf<Pair<() -> Unit, () -> Unit>?>(null) }
    var tagManagerTagId by remember { mutableStateOf<String?>(null) }
    var showTagListOverlay by remember { mutableStateOf(false) }
    var tagTargetExerciseId by remember(currentExercise?.id) { mutableStateOf(currentExercise?.id) }
    var showCreateTagDialog by remember { mutableStateOf(false) }
    var pendingUntaggedAdoption by remember { mutableStateOf<PendingUntaggedAdoption?>(null) }
    LaunchedEffect(requestLiveTagList) {
        if (requestLiveTagList) {
            tagTargetExerciseId = currentExercise?.id
            showTagListOverlay = true
            onRequestLiveTagListConsumed()
        }
    }
    val currentExerciseKey = remember(
        currentExercise?.id,
        currentExercise?.canonicalExerciseId,
        currentExercise?.exerciseDbId,
        currentExercise?.exerciseId,
        currentExercise?.catalogConfigurationId,
        currentExercise?.name,
    ) {
        currentExercise?.let { viewModel.canonicalExerciseKey(it) } ?: ""
    }
    val currentExerciseTags: List<WorkoutTag> = remember(currentExerciseKey, uiState.userCreatedTags) {
        uiState.userCreatedTags[currentExerciseKey].orEmpty()
    }
    val currentExerciseActiveMainTags = remember(currentExercise?.id, currentExerciseTags, uiState.activeTagsByExercise) {
        val exId = currentExercise?.id ?: return@remember emptyList<WorkoutTag>()
        val tagIds = uiState.activeTagsByExercise[exId].orEmpty()
        currentExerciseTags.filter { it.id in tagIds }
    }
    fun resolveWorkingSetKeyForExercise(targetEx: Exercise?): String? {
        val ex = targetEx ?: return null
        val exId = ex.id
        val step = uiState.activeStepKey
        val isWorkingStepForEx = step != null &&
            step.startsWith("${exId}_") &&
            !step.startsWith("${exId}_warmup_") &&
            !step.startsWith("${exId}_mobility") &&
            !step.startsWith("${exId}_cardio") &&
            ex.mobilitySeries.none { mob -> step.startsWith("${exId}_${mob.id}") }
        if (isWorkingStepForEx) return step
        val idx = if (ex.id == currentExercise?.id) uiState.currentSetIdx.coerceAtLeast(0) else 0
        return if (ex.isEffectivelyUnilateral()) {
            val firstSet = ex.sets.getOrNull(idx)
            val suffix = if (firstSet?.leftTarget == null && firstSet?.rightTarget != null) "R" else "L"
            "${exId}_${idx}_$suffix"
        } else {
            "${exId}_$idx"
        }
    }
    val currentActiveSetKey = remember(currentExercise?.id, currentExercise?.sets, uiState.activeStepKey, uiState.currentSetIdx) {
        resolveWorkingSetKeyForExercise(currentExercise)
    }
    val currentExerciseActiveSubTags = remember(currentActiveSetKey, currentExerciseTags, uiState.activeSubTagsBySetKey) {
        val setKey = currentActiveSetKey ?: return@remember emptyList<WorkoutSubTag>()
        val subTagIds = uiState.activeSubTagsBySetKey[setKey].orEmpty()
        currentExerciseTags.flatMap { it.subTags }.filter { it.id in subTagIds }
    }
    val tagTargetExercise = visibleExercises.firstOrNull { it.id == tagTargetExerciseId } ?: currentExercise
    val tagTargetExerciseKey = tagTargetExercise?.let(viewModel::canonicalExerciseKey).orEmpty()
    val tagTargetTags = remember(tagTargetExercise?.id, allUserTags, uiState.userCreatedTags) {
        tagTargetExercise?.let { viewModel.tagsForExercise(it.id) }.orEmpty()
    }
    val tagTargetActiveIds = tagTargetExercise?.id?.let { uiState.activeTagsByExercise[it].orEmpty() }.orEmpty()
    val tagTargetActiveMainTags = tagTargetTags.filter { it.id in tagTargetActiveIds }
    val tagTargetProfiles = tagTargetExercise?.let { viewModel.profilesForExercise(it) }.orEmpty()
    val currentExerciseProfiles = currentExercise?.let { viewModel.profilesForExercise(it) }.orEmpty()
    val currentExerciseActiveTagLabels = remember(
        currentExercise?.id,
        currentExerciseActiveMainTags,
        currentExerciseProfiles,
    ) {
        currentExerciseActiveMainTags.associate { tag ->
            val sameNameCount = currentExerciseTags.count {
                com.example.kpkn.domain.workout.WorkoutTagResolver.namesMatch(it.name, tag.name)
            }
            val brand = currentExerciseProfiles.firstOrNull { it.tagId == tag.id }?.machineBrand
                ?: currentExerciseProfiles.takeIf { sameNameCount <= 1 }
                    ?.firstOrNull { it.tagId == tag.name }?.machineBrand
            tag.id to workoutTagDisplayTitle(
                tagName = tag.name,
                machineBrand = brand,
            )
        }
    }
    var expandedSupersetWarmups by remember { mutableStateOf<Set<String>>(emptySet()) }
    var warmupWeightDrafts by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val recordActionScopeOwner = remember(
        uiState.programId,
        uiState.weekId,
        uiState.startTimeMs,
        currentExercise?.id,
    ) { Any() }

    DisposableEffect(recordActionScopeOwner, recordActionHolder) {
        onDispose { recordActionHolder.clearIfOwner(recordActionScopeOwner) }
    }

    LaunchedEffect(currentExercise?.id) {
        warmupWeightDrafts = emptyMap()
    }
    LaunchedEffect(warmupWeightDrafts) {
        viewModel.updateRelatorWarmupDrafts(warmupWeightDrafts)
    }

    DisposableEffect(Unit) {
        onDispose {
            recordFabHolder.visible = false
            recordFabHolder.isUpdateMode = false
            recordFabHolder.activePageKey = null
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val compactHeaderLayout = maxHeight < 800.dp

        val sessionTimeRemainingSeconds by viewModel.sessionTimeRemainingSeconds.collectAsStateWithLifecycle()
        val relatorLoadPopTrigger by viewModel.relatorLoadPopTrigger.collectAsStateWithLifecycle()
        val density = LocalDensity.current
        var headerHeightPx by remember { mutableIntStateOf(0) }
        val navigationBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
        val imeBottom = with(density) { WindowInsets.ime.getBottom(this).toDp() }
        val stageBottomClearance = maxOf(navigationBottom, imeBottom) + dockBottomClearance
        // La franja permanente del Relator se retiró (Refinamiento 02, D3). La asistencia contextual
        // sigue disponible en las sugerencias de la tarjeta y en el descanso.
        val feedbackOnCard = feedbackLivesOnCard(
            feedbackShowing = uiState.showPostExerciseSheet,
            isRestTimerRunning = uiState.isRestTimerRunning,
            isRestMinimized = uiState.isRestMinimized,
            restKind = uiState.restModalState?.kind,
            pagerVisible = liveSessionView == LiveSessionView.CARDS &&
                currentExercise?.isCardio != true &&
                !uiState.showFinishSheet &&
                !showingPostExerciseCard,
        )
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .onSizeChanged { headerHeightPx = it.height }
                    .zIndex(8f),
            ) {
            val paceWork = remember(visibleExercises, uiState.completedSets, uiState.omittedSetKeys) {
                sessionPaceWork(visibleExercises, uiState.completedSets, uiState.omittedSetKeys)
            }
            val remainingPlannedRestSeconds = remember(visibleExercises, uiState.completedSets, uiState.omittedSetKeys) {
                remainingPlannedRestSeconds(visibleExercises, uiState.completedSets, uiState.omittedSetKeys)
            }
            val isCurrentCardio = liveSessionView != LiveSessionView.LIST && currentExercise?.let { cardioDetailsOrNull(it) != null } == true
            WorkoutHeaderBar(
                exerciseName = headerExerciseName,
                exerciseChips = headerExerciseChips,
                sessionName = headerSessionName,
                groupName = headerGroupName,
                protocolLabel = uiState.livePlanContext?.sourceProtocolName?.let { name ->
                    val id = uiState.livePlanContext?.sourceProtocolId
                    val emoji = id?.let { com.example.kpkn.data.protocols.PROTOCOL_LIBRARY.firstOrNull { it.id == id }?.emoji }
                    listOfNotNull(emoji, name).joinToString(" ")
                },
                startTimeMs = headerStartTimeMs,
                isComplete = headerIsComplete,
                background = headerBackground,
                program = headerProgram,
                sessionTimeRemainingSeconds = sessionTimeRemainingSeconds,
                onAdjustTimeLimit = { viewModel.adjustSessionTimeLimit(it) },
                onSetAbsoluteTimeLimit = { minutes, persist ->
                    viewModel.setAbsoluteSessionTimeLimit(minutes, persistToSession = persist)
                },
                onClearTimeLimit = { persist ->
                    viewModel.clearSessionTimeLimit(persistToSession = persist)
                },
                pacingAlertMode = uiState.pacingAlertMode,
                onPacingAlertModeChange = { viewModel.setPacingAlertMode(it) },
                currentTargetMinutes = resolveEffectiveSessionTargetMinutes(
                    customTargetDurationMinutes = uiState.customTargetDurationMinutes,
                    targetDurationMinutes = uiState.targetDurationMinutes,
                    sessionTargetDurationMinutes = uiState.session?.targetDurationMinutes,
                ),
                sessionHasProgrammedTime = uiState.session?.targetDurationMinutes != null,
                completedWorkingSetCount = paceWork.completed,
                totalWorkingSetCount = paceWork.total,
                totalExerciseCount = visibleExercises.size,
                pacingAlertMessage = uiState.pacingAlertMessage,
                coachPaceAlert = uiState.coachPaceAlert,
                exerciseTag = headerExerciseTag,
                isSuperset = currentExercise?.supersetGroupRefOrLegacyId()
                    ?.let { groupId ->
                        visibleExercises.count { it.supersetGroupRefOrLegacyId() == groupId } > 1
                    } == true,
                activeMainTags = currentExerciseActiveMainTags,
                activeMainTagLabels = currentExerciseActiveTagLabels,
                activeSubTags = currentExerciseActiveSubTags,
                hasCreatedTags = currentExerciseTags.isNotEmpty(),
                onTagClick = { tagId ->
                    tagTargetExerciseId = currentExercise?.id
                    tagManagerTagId = tagId
                },
                onRemoveSubTag = { subTagId ->
                    currentActiveSetKey?.let { viewModel.toggleSubTagForSet(it, subTagId) }
                },
                onOpenTagList = {
                    tagTargetExerciseId = currentExercise?.id
                    showTagListOverlay = true
                },
                voiceCaptureMode = settings.voiceCaptureMode.takeIf { uiState.voiceSessionEnabled },
                onVoiceCaptureModeChange = { mode -> viewModel.setVoiceCaptureMode(mode) },
                voiceSessionEnabled = uiState.voiceSessionEnabled,
                voiceSessionState = uiState.voiceSessionState,
                onToggleVoice = onToggleVoice,
                onStoryClick = onStoryClick,
                onMoreClick = onMoreSessionOptionsClick,
                compactLayout = compactHeaderLayout,
                onUltraFastPreview = { viewModel.previewUltraFast() },
                ultraFastApplied = uiState.ultraFastApplied,
                ultraFastSavedSeconds = uiState.ultraFastSavedSeconds,
                onRevertUltraFast = { viewModel.revertUltraFast() },
                onReplaceClick = onExpandReplace,
                nicknameKey = currentExercise?.nicknameKey(),
                nicknameValue = currentExercise?.nicknameKey()?.let { key ->
                    com.example.kpkn.domain.exercises.ExerciseNicknameResolver.nicknames[key]
                }.orEmpty(),
                canonicalExerciseName = currentExercise?.name ?: headerExerciseName,
                onNicknameChange = currentExercise?.nicknameKey()?.let { key ->
                    { value -> viewModel.setExerciseNickname(key, value.ifBlank { null }) }
                },
                onCreateSupersetClick = onCreateSuperset,
                bodyHazeState = cardsHazeState,
                sessionTimeRequest = sessionTimeRequest,
                showExerciseContext = liveSessionView != LiveSessionView.LIST && (!isCurrentCardio || cardioShowContext),
                cardioLayout = isCurrentCardio,
                exerciseContextAlpha = if (isCurrentCardio && cardioLocked) 0.5f else 1f,
                glassCapsule = liveSessionView == LiveSessionView.LIST,
                remainingPlannedRestSeconds = remainingPlannedRestSeconds,
                onOpenExerciseOptions = currentExercise?.let { ex -> { onOpenExerciseOptions(ex.id) } },
            )
            }
            Spacer(Modifier.height(0.dp))
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val effectiveAvailableHeight = maxHeight
                val windowAdapt = LocalViewportAdapt.current
                // Window scale only — pager-hole / dock / readiness sheet must not
                // reshape the card. No animation: that tween was the post-readiness squash.
                val liveAdaptScale = windowAdapt.uniformScale
                val pagerAdapt = WorkoutUiTokens.livePagerViewportAdapt(
                    availableWidth = maxWidth,
                    availableHeight = effectiveAvailableHeight,
                    godModeActive = false,
                )
                val liveViewportPolicy = LiveViewportPolicyMath.compute(
                    widthDp = windowAdapt.widthDp,
                    heightDp = windowAdapt.heightDp,
                    godModeActive = false,
                ).copy(
                    // 22:9 leftover must not stretch Y or refill X after the slim.
                    cardHeightMul = 1f,
                    cardPageFillX = 0f,
                )
                val workingSetVisualHeightPx = remember { mutableIntStateOf(0) }
                CompositionLocalProvider(
                    LocalLiveSessionCompactLayout provides compactHeaderLayout,
                    LocalLivePagerAdaptScale provides liveAdaptScale,
                    LocalLivePagerShouldReflow provides pagerAdapt.shouldReflow,
                    LocalLivePagerWorkingSetVisualHeightPx provides workingSetVisualHeightPx,
                    LocalLiveViewportPolicy provides liveViewportPolicy,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            // La Lista llega hasta el borde físico inferior (bajo la barra de gestos; solo cede ante el teclado) y funde ahí
                            // 28 dp; el hueco del dock solo existe en las Tarjetas.
                            .padding(
                                bottom = if (liveSessionView == LiveSessionView.LIST) imeBottom
                                else if (currentExercise?.let(::cardioDetailsOrNull) != null) maxOf(navigationBottom, imeBottom)
                                else stageBottomClearance + 12.dp,
                            ),
                    ) {
            val createTagAndRoute: (String, TagSetupInput?) -> CreateTagResult = { name, setup ->
                val exercise = tagTargetExercise ?: currentExercise
                if (exercise == null) CreateTagResult.InvalidName else {
                    val result = viewModel.createTag(exercise.id, name, setup)
                    when (result) {
                        is CreateTagResult.Created -> {
                            showCreateTagDialog = false
                            showTagListOverlay = false
                            if (result.untaggedSessionCount > 0) {
                                pendingUntaggedAdoption = PendingUntaggedAdoption(
                                    exerciseId = exercise.id,
                                    tagId = result.tag.id,
                                    tagName = result.tag.name,
                                    sessionCount = result.untaggedSessionCount,
                                )
                            } else {
                                showTagListOverlay = true
                            }
                        }
                        is CreateTagResult.Duplicate,
                        CreateTagResult.InvalidName,
                        -> Unit
                    }
                    result
                }
            }

            // ─── Tag manager modal ────────────────────────────────────────────
            if (tagManagerTagId != null && tagTargetExercise != null) {
                val exercise = tagTargetExercise
                val tag = tagTargetActiveMainTags.firstOrNull { it.id == tagManagerTagId }
                    ?: tagTargetTags.firstOrNull { it.id == tagManagerTagId }
                if (tag != null) {
                    val tagProfile = viewModel.profileForTag(exercise.id, tag.id)
                    WorkoutTagManagerModal(
                        tag = tag,
                        exerciseId = exercise.id,
                        onRename = { newName ->
                            viewModel.renameTag(exercise.id, tag.id, newName)
                        },
                        onRenameWithSetup = { newName, brand ->
                            viewModel.renameTag(exercise.id, tag.id, newName, brand)
                        },
                        onDelete = {
                            viewModel.deleteTag(exercise.id, tag.id)
                            tagManagerTagId = null
                        },
                        onResetHistory = {
                            viewModel.resetTagHistory(exercise.id, tag.id)
                        },
                        onAddSubTag = { name, category ->
                            viewModel.addSubTag(exercise.id, tag.id, name, category)
                        },
                        onRemoveSubTag = { subTagId ->
                            viewModel.removeSubTag(exercise.id, tag.id, subTagId)
                        },
                        onToggleSubTagActive = { subTagId ->
                            val targetSetKey = resolveWorkingSetKeyForExercise(exercise) ?: "${exercise.id}_0"
                            viewModel.toggleSubTagForSet(targetSetKey, subTagId)
                        },
                        activeSubTagIds = uiState.activeSubTagsBySetKey[
                            resolveWorkingSetKeyForExercise(exercise) ?: "${exercise.id}_0",
                        ].orEmpty(),
                        onDismiss = { tagManagerTagId = null },
                        onViewAll = {
                            tagManagerTagId = null
                            showTagListOverlay = true
                        },
                        history = viewModel.historyForTag(exercise, tag),
                        machineBrand = tagProfile?.machineBrand.orEmpty(),
                        baseLoadKg = (tagProfile?.baseLoadKg ?: tagProfile?.setupDetails?.baseLoadKg)
                            ?.takeIf { it > 0 }
                            ?.toString()
                            .orEmpty(),
                        setupNotes = (tagProfile?.notes ?: tagProfile?.setupDetails?.equipmentNotes).orEmpty(),
                        onSaveSetup = { setup ->
                            val isActive = tag.id in uiState.activeTagsByExercise[exercise.id].orEmpty()
                            viewModel.upsertTagSetup(exercise.id, tag.id, setup, makeActive = isActive)
                        },
                        exerciseName = displayWorkoutExerciseName(exercise),
                        referenceLabel = viewModel.lastLoadLabelForTag(exercise, tag),
                    )
                } else {
                    tagManagerTagId = null
                }
            }

            if (showTagListOverlay && tagTargetExercise != null) {
                val exercise = tagTargetExercise
                val activeIds = uiState.activeTagsByExercise[exercise.id].orEmpty()
                WorkoutTagListOverlay(
                    rows = tagTargetTags.map { tag ->
                        val sameNameCount = tagTargetTags.count {
                            com.example.kpkn.domain.workout.WorkoutTagResolver.namesMatch(it.name, tag.name)
                        }
                        val brand = tagTargetProfiles.firstOrNull { it.tagId == tag.id }?.machineBrand
                            ?: tagTargetProfiles.takeIf { sameNameCount <= 1 }
                                ?.firstOrNull { it.tagId == tag.name }?.machineBrand
                        WorkoutTagListRow(
                            tag = tag,
                            title = workoutTagDisplayTitle(
                                tagName = tag.name,
                                machineBrand = brand,
                            ),
                            lastLoadLabel = viewModel.lastLoadLabelForTag(exercise, tag),
                            isActive = tag.id in activeIds,
                        )
                    },
                    onSelectTag = { tagId ->
                        viewModel.selectMainTag(exercise.id, tagId)
                    },
                    exerciseName = displayWorkoutExerciseName(exercise),
                    onCreateTag = {
                        showTagListOverlay = false
                        showCreateTagDialog = true
                    },
                    onDismiss = { showTagListOverlay = false },
                    hasSeenEducation = settings.hasSeenWorkoutTagEducation,
                    onOpened = { viewModel.markWorkoutTagEducationSeen() },
                    onCreateInline = createTagAndRoute,
                    onManageTag = { tagId -> showTagListOverlay = false; tagManagerTagId = tagId },
                    activeSubTagIds = uiState.activeSubTagsBySetKey[
                        resolveWorkingSetKeyForExercise(exercise) ?: "${exercise.id}_0",
                    ].orEmpty(),
                    onToggleSubTag = {
                        val targetListSetKey = resolveWorkingSetKeyForExercise(exercise) ?: "${exercise.id}_0"
                        viewModel.toggleSubTagForSet(targetListSetKey, it)
                    },
                )
            }

            // ─── Create tag dialog ────────────────────────────────────────────
            if (showCreateTagDialog && tagTargetExercise != null) {
                WorkoutCreateTagOverlay(
                    onCreate = createTagAndRoute,
                    onDismiss = {
                        showCreateTagDialog = false
                        showTagListOverlay = true
                    },
                )
            }

            pendingUntaggedAdoption?.let { pending ->
                WorkoutUntaggedAdoptionDialog(
                    pending = pending,
                    onAdopt = {
                        viewModel.adoptUntaggedHistory(pending.exerciseId, pending.tagId)
                        tagTargetExerciseId = pending.exerciseId
                        pendingUntaggedAdoption = null
                        showTagListOverlay = true
                    },
                    onReject = {
                        viewModel.rejectUntaggedAdoption(pending.exerciseId, pending.tagId)
                        tagTargetExerciseId = pending.exerciseId
                        pendingUntaggedAdoption = null
                        showTagListOverlay = true
                    },
                    onDismiss = {
                        viewModel.rejectUntaggedAdoption(pending.exerciseId, pending.tagId)
                        tagTargetExerciseId = pending.exerciseId
                        pendingUntaggedAdoption = null
                        showTagListOverlay = true
                    },
                )
            }

            val stageScrollState = rememberScrollState()
            // Alto visible del escenario: con él la tarjeta se centra entre el título y el roadmap (pedido del usuario, 29-oct).
            var stageHeightPx by remember { mutableIntStateOf(0) }
            Column(
                modifier = Modifier.fillMaxSize().onSizeChanged { stageHeightPx = it.height }.then(
                    if (currentExercise?.isCardio != true && !showingPostExerciseCard && liveSessionView != LiveSessionView.LIST)
                        Modifier.verticalScroll(stageScrollState) else Modifier,
                ),
            ) {

            // Give Lista and Tarjetas separate Compose identities. Each surface owns
            // different lazy-list/pager state; reusing a remembered pager slot while
            // the list branch is mounted can leave callbacks bound to the old page.
            key(liveSessionView) {
            if (liveSessionView == LiveSessionView.LIST) {
                // La Lista registra desde cada serie: el FAB del roadmap no aplica aquí.
                SideEffect {
                    recordFabHolder.visible = false
                    recordFabHolder.isUpdateMode = false
                    liveSetStepperHolder.snapshot = null
                }
                LiveSessionListView(
                    uiState = uiState,
                    exercises = visibleExercises,
                    currentExerciseId = currentExercise?.id,
                    accentColor = sessionAccentColor,
                    warmupWorkingWeight = warmupWorkingWeight,
                    viewModel = viewModel,
                    onRequestCardioStart = { target ->
                        onRequestCardioStart(target)
                    },
                    onOpenTechniqueInCards = onOpenTechniqueInCards,
                    // `.island` flota sobre la Lista (prototipo 02): la lista sube bajo la cabecera y empieza 14 por debajo de ella.
                    modifier = Modifier.fillMaxSize().extendUnderHeader(headerHeightPx),
                    topInset = with(density) { headerHeightPx.toDp() } + 14.dp,
                    hazeState = cardsHazeState,
                    warmupRestRemaining = if (warmupRestActive) restTimerRemaining else null,
                    warmupRestTotal = if (warmupRestActive) {
                        uiState.restModalState?.totalRestSeconds() ?: 60
                    } else null,
                    warmupRestIsMobility = warmupRestActive && uiState.restModalState?.warmupSetId.isNullOrBlank(),
                    onEndWarmupRest = { viewModel.stopRestTimer() },
                    media = ListEditorMedia(
                        videoAnalysisBySetKey = videoAnalysis,
                        onOpenAnalysis = onOpenTechniqueAnalysis,
                        onRetryAnalysis = { viewModel.retryVideoAnalysis(it) },
                        techniqueVideoSettings = settings.techniqueVideo,
                    ),
                    panelRequest = seriesPanelRequest,
                    onPanelRequestConsumed = { seriesPanelRequest = null },
                    // Sin cabecera de contexto en la Lista (pedido del usuario, 29-oct): cada ejercicio lleva su propio título.
                    // El descanso de las series efectivas: desplegado lo cubre la pantalla completa; minimizado queda en la lista.
                    workingRestRemaining = if (workingRestActive) restTimerRemaining else null,
                    workingRestTotal = if (workingRestActive) uiState.restModalState?.totalRestSeconds() else null,
                    onOpenExerciseOptions = onOpenExerciseOptions,
                    onOpenSupersetSettings = onOpenSupersetSettings,
                    onOpenTagList = { exerciseId ->
                        tagTargetExerciseId = exerciseId
                        showTagListOverlay = true
                    },
                )
            } else if (currentExercise != null && (
                    currentSet != null ||
                        currentExercise.isCardio ||
                        currentExercise.mobilitySeries.isNotEmpty() ||
                        currentExercise.warmupSets.isNotEmpty()
                    )) {
                if (!showingPostExerciseCard) {
                    val currentSetForUi = currentSet ?: ExerciseSet(id = "${currentExercise.id}_cardio")
                    // Exercise management actions live in the roadmap long-press
                    // context sheet. Keeping this zone dedicated to the active
                    // set/cardio stage prevents the old chip row from consuming
                    // vertical space and avoids two competing action surfaces.

                    if (currentExercise.isCardio) {
                        SideEffect {
                            recordFabHolder.visible = false
                            recordFabHolder.isUpdateMode = false
                        }
                        LaunchedEffect(currentExercise.id) {
                            liveSetStepperHolder.snapshot = null
                            liveSetStepperHolder.onSelectPage = {}
                            liveSetStepperHolder.onAddSet = null
                            liveSetStepperHolder.onLongPressPage = null
                            liveSetStepperHolder.onNavigateAdjacentExercise = null
                            workingSetVisualHeightPx.intValue = 0
                        }
                        val cardioDetails = currentExercise.cardioDetails
                        val cardioSetIndices = WorkoutStepRules.cardioSetIndices(currentExercise, uiState.omittedSetKeys)
                        val currentCardioSetIndex = uiState.currentSetIdx
                            .takeIf { it in cardioSetIndices }
                            ?: cardioSetIndices.firstOrNull()
                            ?: 0
                        val currentCardioSetId = currentExercise.sets.getOrNull(currentCardioSetIndex)?.id
                        val currentCardioSetUi = cardioSetUiStateForPage(
                            exerciseId = currentExercise.id,
                            setIndex = currentCardioSetIndex,
                            setId = currentCardioSetId,
                            completedSets = uiState.completedSets,
                            timerState = uiState.cardioTimerState,
                        )
                        if (cardioSetIndices.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "Este ejercicio de cardio no tiene series configuradas.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                )
                            }
                        } else {
                        val cardioPageActionIsCurrent = {
                            viewModel.isCurrentCardioPageAction(currentExercise.id, currentCardioSetIndex)
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (cardioSetIndices.size > 1) {
                                CardioSetSelectorPills(
                                    setIndices = cardioSetIndices,
                                    selectedSetIndex = currentCardioSetIndex,
                                    isSetCompleted = { setIndex ->
                                        WorkoutStepRules.cardioCompletionKey(currentExercise.id, setIndex) in uiState.completedSets
                                    },
                                    onSelectSet = { setIndex ->
                                        viewModel.selectWorkoutStep(
                                            WorkoutStepRules.cardioStepKey(currentExercise.id, setIndex),
                                        )
                                    },
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            if (cardioDetails != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                ) {
                                    key(cardioPageIdentity(currentExercise.id, currentCardioSetIndex, currentCardioSetId)) {
                                    CardioTimerTickReader(viewModel) { tickRemaining, tickElapsed ->
                                        CardioLiveCard(
                                            modifier = Modifier.fillMaxSize(),
                                            details = cardioDetails,
                                            completedSet = currentCardioSetUi.completedSet,
                                            accentColor = sessionAccentColor,
                                            countdownRemaining = cardioStartCountdownFor(currentExercise.id, currentCardioSetIndex, currentCardioSetId)?.remainingSeconds ?: 0,
                                            countdownRequestId = cardioStartCountdownFor(currentExercise.id, currentCardioSetIndex, currentCardioSetId)?.requestId,
                                            onRequestStart = { useGps ->
                                                if (cardioPageActionIsCurrent()) onRequestCardioStart(
                                                    CardioStartTarget(
                                                        currentExercise.id,
                                                        currentCardioSetIndex,
                                                        currentCardioSetId,
                                                        cardioDetails.requiresGps,
                                                        shouldStart = true,
                                                        useGps = useGps && cardioDetails.requiresGps,
                                                        executionStartedAtMs = uiState.startTimeMs,
                                                    ),
                                                )
                                            },
                                            executionState = overlayCardioTimerTick(
                                                currentCardioSetUi.timerState,
                                                tickRemaining,
                                                tickElapsed,
                                            ),
                                            liveHeartRateBpm = cardioHealthState.heartRateBpm.takeIf {
                                                cardioHealthState.exerciseId == currentExercise.id
                                            },
                                            onCountdownCue = { remaining -> viewModel.playCardioCountdownCue(currentExercise.id, currentCardioSetIndex, remaining) },
                                            onSkipCountdown = { viewModel.skipCardioStartCountdown() },
                                            onLockedChanged = { cardioLocked = it },
                                            onShowExerciseContextChanged = { cardioShowContext = it },
                                            onStartTimer = {
                                                if (cardioPageActionIsCurrent()) {
                                                    val isLibre = !cardioDetails.hasIntervals() &&
                                                        cardioDetails.targetDurationSeconds == null
                                                    viewModel.startCardioTimer(
                                                        currentExercise.id,
                                                        if (isLibre) 0 else cardioDetails.effectiveDurationSeconds(),
                                                        currentCardioSetIndex,
                                                    )
                                                }
                                            },
                                            onPauseTimer = { if (cardioPageActionIsCurrent()) viewModel.pauseCardioTimer(currentExercise.id, currentCardioSetIndex) },
                                            onSkipBlock = { if (cardioPageActionIsCurrent()) viewModel.skipCardioBlock(currentExercise.id, currentCardioSetIndex) },
                                            onRequestRecord = { duration, distance, heartRate ->
                                                if (cardioPageActionIsCurrent()) {
                                                    viewModel.requestCardioRecord(currentExercise.id, duration, distance, heartRate, currentCardioSetIndex)
                                                }
                                            },
                                            onCancelRecord = { if (cardioPageActionIsCurrent()) viewModel.cancelCardioRecord(currentExercise.id, currentCardioSetIndex) },
                                            gpsState = cardioGpsState.takeIf { it.sessionKey == viewModel.cardioGpsSessionKey(currentExercise.id, currentCardioSetIndex) },
                                            onRequestGps = { if (cardioPageActionIsCurrent()) onRequestCardioGps(currentExercise.id, currentCardioSetIndex) },
                                            onPauseGps = { if (cardioPageActionIsCurrent()) viewModel.pauseCardioGps(currentExercise.id, currentCardioSetIndex) },
                                            onResumeGps = { if (cardioPageActionIsCurrent()) viewModel.resumeCardioGps(currentExercise.id, currentCardioSetIndex) },
                                            exerciseName = displayWorkoutExerciseName(currentExercise),
                                            maxHeartRateBpm = (settings.userVitals.age ?: settings.age)?.takeIf { it in 10..100 }?.let { 220 - it },
                                            bodyWeightKg = viewModel.currentBodyWeight(),
                                            onRecordWithRpe = { duration, distance, heartRate, rpe ->
                                                if (cardioPageActionIsCurrent()) {
                                                    viewModel.recordCardioSetUsingGps(duration, distance, heartRate, currentExercise.id, currentCardioSetIndex, executionRef(uiState, currentExercise, currentCardioSetIndex, null), actualRpe = rpe)
                                                } else {
                                                    false
                                                }
                                            },
                                            transitionIn = buildCardioTransitionIn(visibleExercises, currentExercise.id, uiState.completedSets.keys),
                                            transitionOut = buildCardioTransitionOut(visibleExercises, currentExercise.id, uiState, viewModel),
                                            onNavigatePreviousExercise = if (visibleExercises.indexOfFirst { it.id == currentExercise.id } > 0) {
                                                { viewModel.navigateAdjacentWorkingStep(false) }
                                            } else null,
                                            onRecord = { duration, distance, heartRate ->
                                                if (cardioPageActionIsCurrent()) {
                                                    viewModel.recordCardioSetUsingGps(duration, distance, heartRate, currentExercise.id, currentCardioSetIndex, executionRef(uiState, currentExercise, currentCardioSetIndex, null))
                                                } else {
                                                    false
                                                }
                                            },
                                        )
                                    }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        "Este bloque de cardio no tiene configuración.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    TextButton(onClick = {
                                        if (cardioPageActionIsCurrent()) viewModel.skipCardioBlock(currentExercise.id, currentCardioSetIndex)
                                    }) {
                                        Text("Volver al roadmap")
                                    }
                                }
                            }
                        }
                        }
                    } else {

                    val canonicalSteps = remember(uiState.session, uiState.activeMode, visibleExercises, uiState.omittedSetKeys) {
                        viewModel.workoutStepPositions(uiState)
                    }
                    val currentSupersetGroupId = canonicalSteps.firstOrNull { it.exerciseId == currentExercise.id }?.supersetGroupId
                    val restAnchorExercise = remember(uiState.setJustLoggedKey, visibleExercises, currentExercise) {
                        uiState.setJustLoggedKey
                            ?.let(::parseCompletedSetKey)
                            ?.exerciseId
                            ?.let { id -> visibleExercises.firstOrNull { it.id == id } }
                            ?: currentExercise
                    }
                    val restAnchorGroupId = restAnchorExercise.supersetGroupRefOrLegacyId()
                    val pagerFollowsRestAnchor = workingRestActive && (
                        restAnchorExercise.id == currentExercise.id ||
                            (restAnchorGroupId != null && restAnchorGroupId == currentSupersetGroupId)
                        )
                    val pagerExercise = if (pagerFollowsRestAnchor) restAnchorExercise else currentExercise
                    val pagerSupersetGroupId = canonicalSteps.firstOrNull { it.exerciseId == pagerExercise.id }?.supersetGroupId
                    val pagerSupersetSteps = remember(pagerSupersetGroupId, canonicalSteps) {
                        pagerSupersetGroupId?.let { id -> canonicalSteps.filter { it.supersetGroupId == id } }.orEmpty()
                    }
                    val pagerSupersetMembers = remember(pagerSupersetSteps, visibleExercises) {
                        val visibleById = visibleExercises.associateBy(Exercise::id)
                        pagerSupersetSteps.map { it.exerciseId }.distinct().mapNotNull(visibleById::get)
                    }

                    val isSupersetForPager = pagerSupersetMembers.size > 1 && pagerSupersetGroupId != null
                    val prepMobilityMembers = if (isSupersetForPager) {
                        pagerSupersetMembers.filter { it.mobilitySeries.isNotEmpty() }
                    } else {
                        listOfNotNull(pagerExercise.takeIf { it.mobilitySeries.isNotEmpty() })
                    }
                    val prepWarmupMembers = if (isSupersetForPager) {
                        pagerSupersetMembers.filter { it.warmupSets.isNotEmpty() }
                    } else {
                        listOfNotNull(pagerExercise.takeIf { it.warmupSets.isNotEmpty() })
                    }
                    val isAnyMobilityActive = when {
                        uiState.activeStepKey != null -> {
                            val key = uiState.activeStepKey
                            prepMobilityMembers.any { member ->
                                key == WorkoutStepRules.mobilityGlobalTimerKey(member.id) ||
                                    member.mobilitySeries.any { mob ->
                                        (0 until mob.sets.coerceAtLeast(1)).any { idx ->
                                            key == WorkoutStepRules.mobilityStepKey(member.id, mob.id, idx)
                                        }
                                    }
                            }
                        }
                        else -> isMobilityActive && prepMobilityMembers.isNotEmpty()
                    }
                    val isAnyWarmupActive = when {
                        uiState.activeStepKey != null -> {
                            val key = uiState.activeStepKey
                            !isAnyMobilityActive && prepWarmupMembers.any { member ->
                                member.warmupSets.any { wu ->
                                    key == WorkoutStepRules.warmupStepKey(member.id, wu.id)
                                }
                            }
                        }
                        else -> isWarmupActive && !isAnyMobilityActive && prepWarmupMembers.isNotEmpty()
                    }
                    val livePhase = when {
                        isAnyMobilityActive && prepMobilityMembers.isNotEmpty() -> LivePageType.MOBILITY
                        isAnyWarmupActive && prepWarmupMembers.isNotEmpty() -> LivePageType.WARMUP
                        else -> LivePageType.NORMAL
                    }

                    val setPagerPages = remember(
                        pagerExercise.id,
                        pagerSupersetGroupId,
                        pagerSupersetMembers,
                         pagerSupersetSteps,
                        pagerExercise.sets,
                        pagerExercise.isEffectivelyUnilateral(),
                        pagerExercise.unilateralSideOrder,
                        prepMobilityMembers,
                        prepWarmupMembers,
                        workingRestActive,
                        restOverrunOnCard,
                        uiState.currentSetIdx,
                        uiState.setJustLoggedKey,
                        uiState.omittedSetKeys,
                    ) {
                        val list = mutableListOf<WorkoutSetSwipePage>()
                        // Continuous carousel: [MOV phase?][APR phase?][working…][REST?]
                        if (prepMobilityMembers.isNotEmpty()) {
                            val first = firstPrepMemberOrNull(prepMobilityMembers)
                            val firstMobility = first?.mobilitySeries?.firstOrNull()
                            if (first != null) {
                            list.add(
                                WorkoutSetSwipePage(
                                    type = LivePageType.MOBILITY,
                                    setIndex = 0,
                                    exerciseId = first.id,
                                    mobilityId = firstMobility?.id,
                                    stepKey = firstMobility?.let {
                                        WorkoutStepRules.mobilityStepKey(first.id, it.id, 0)
                                    },
                                ),
                            )
                            }
                        }
                        if (prepWarmupMembers.isNotEmpty()) {
                            val first = firstPrepMemberOrNull(prepWarmupMembers)
                            val firstWarmup = first?.warmupSets?.firstOrNull()
                            if (first != null) {
                            list.add(
                                WorkoutSetSwipePage(
                                    type = LivePageType.WARMUP,
                                    setIndex = 0,
                                    exerciseId = first.id,
                                    warmupSetId = firstWarmup?.id,
                                    stepKey = firstWarmup?.let {
                                        WorkoutStepRules.warmupStepKey(first.id, it.id)
                                    },
                                ),
                            )
                            }
                        }
                        if (isSupersetForPager) {
                            pagerSupersetSteps.forEach { step ->
                                val setIndex = step.setIndex ?: return@forEach
                                val type = when (step.type) {
                                    WorkoutStepType.WORKING_SET -> LivePageType.NORMAL
                                    WorkoutStepType.CARDIO -> LivePageType.CARDIO
                                    else -> return@forEach
                                }
                                list.add(WorkoutSetSwipePage(type, setIndex, step.side, step.exerciseId, stepKey = step.stepKey))
                            }
                        } else if (pagerExercise.isCardio) {
                            WorkoutStepRules.cardioSetIndices(pagerExercise, uiState.omittedSetKeys).forEach { setIndex ->
                                list.add(
                                    WorkoutSetSwipePage(
                                        type = LivePageType.CARDIO,
                                        setIndex = setIndex,
                                        exerciseId = pagerExercise.id,
                                    ),
                                )
                            }
                        } else {
                            val pagerIsUnilateral = pagerExercise.isEffectivelyUnilateral()
                            pagerExercise.sets.forEachIndexed { i, set ->
                                if (set.isEmptySlot) return@forEachIndexed
                                if (WorkoutStepRules.isSetOmitted(pagerExercise.id, i, uiState.omittedSetKeys)) {
                                    return@forEachIndexed
                                }
                                if (pagerIsUnilateral) {
                                    val expectedSides = pagerExercise.expectedSidesForSet(i)
                                    expectedSides.forEach { side ->
                                        list.add(
                                            WorkoutSetSwipePage(
                                                type = LivePageType.NORMAL,
                                                setIndex = i,
                                                side = side,
                                                exerciseId = pagerExercise.id,
                                            ),
                                        )
                                    }
                                } else {
                                    list.add(
                                        WorkoutSetSwipePage(
                                            type = LivePageType.NORMAL,
                                            setIndex = i,
                                            side = null,
                                            exerciseId = pagerExercise.id,
                                        ),
                                    )
                                }
                            }
                        }

                        if (workingRestActive || restOverrunOnCard) {
                            val restPage = WorkoutSetSwipePage(
                                type = LivePageType.REST,
                                setIndex = uiState.currentSetIdx,
                                exerciseId = pagerExercise.id,
                                stepKey = "rest:${pagerExercise.id}",
                            )
                            val insertAt = restPageInsertIndex(
                                pages = list,
                                loggedKey = uiState.setJustLoggedKey,
                                anchorExerciseId = pagerExercise.id,
                            )
                            list.add(insertAt, restPage)
                        }
                        list.ifEmpty {
                            listOf(WorkoutSetSwipePage(type = LivePageType.NORMAL, setIndex = 0, side = null, exerciseId = pagerExercise.id))
                        }
                    }
                    val totalSetPages = setPagerPages.size.coerceAtLeast(1)
                    // Stable across prep↔working so peek continuity survives phase changes.
                    val pagerScopeKey = pagerSupersetGroupId ?: pagerExercise.id
                    key(pagerScopeKey) {
                        val firstIncompleteForExercise = viewModel.firstIncompleteStepForExercise(currentExercise)
                        val activeSwipePageIndex = remember(
                            setPagerPages,
                            uiState.activeStepKey,
                            uiState.currentExerciseIdx,
                            uiState.currentSetIdx,
                            activeSide,
                            isUnilateral,
                            firstIncompleteForExercise?.stepKey,
                            isAnyMobilityActive,
                            isAnyWarmupActive,
                            workingRestActive,
                            uiState.isRestMinimized,
                            warmupRestActive,
                            uiState.restModalState?.warmupSetId,
                        ) {
                            if (workingRestActive && !uiState.isRestMinimized) {
                                val restIdx = setPagerPages.indexOfFirst { it.type == LivePageType.REST }
                                if (restIdx >= 0) return@remember restIdx
                            }
                            val inlineWarmupRest = warmupRestActive && !uiState.restModalState?.warmupSetId.isNullOrBlank()
                            val inlineMobilityRest = warmupRestActive && uiState.restModalState?.warmupSetId.isNullOrBlank()
                            if (inlineMobilityRest) {
                                val mobIdx = setPagerPages.indexOfFirst { it.type == LivePageType.MOBILITY }
                                if (mobIdx >= 0) return@remember mobIdx
                            }
                            if (inlineWarmupRest) {
                                val warmIdx = setPagerPages.indexOfFirst { it.type == LivePageType.WARMUP }
                                if (warmIdx >= 0) return@remember warmIdx
                            }
                            val currentExId = visibleExercises.getOrNull(uiState.currentExerciseIdx)?.id ?: currentExercise.id
                            val activeKey = uiState.activeStepKey
                            val index = setPagerPages.indexOfFirst { page ->
                                when (page.type) {
                                    LivePageType.MOBILITY -> isAnyMobilityActive
                                    LivePageType.WARMUP -> isAnyWarmupActive
                                    LivePageType.REST -> false
                                    LivePageType.CARDIO -> {
                                        val pageExId = page.exerciseId ?: currentExercise.id
                                        pageExId == currentExId &&
                                            !isAnyMobilityActive &&
                                            !isAnyWarmupActive &&
                                            (
                                                activeKey == WorkoutStepRules.cardioStepKey(pageExId, page.setIndex) ||
                                                    (activeKey == null && page.setIndex == uiState.currentSetIdx)
                                                )
                                    }
                                    LivePageType.NORMAL -> {
                                        val pageExId = page.exerciseId ?: currentExercise.id
                                        if (pageExId != currentExId) return@indexOfFirst false
                                        if (isAnyMobilityActive || isAnyWarmupActive) return@indexOfFirst false
                                        val pageKey = WorkoutStepRules.workingStepKey(pageExId, page.setIndex, page.side)
                                        when {
                                            activeKey != null -> activeKey == pageKey
                                            firstIncompleteForExercise?.type == WorkoutStepType.WORKING_SET ->
                                                page.setIndex == uiState.currentSetIdx &&
                                                    (!isUnilateral || page.side == activeSide)
                                            else ->
                                                page.setIndex == uiState.currentSetIdx &&
                                                    (!isUnilateral || page.side == activeSide)
                                        }
                                    }
                                }
                            }
                            if (index >= 0) index else {
                                setPagerPages.indexOfFirst { it.type == LivePageType.NORMAL || it.type == LivePageType.CARDIO }
                                    .takeIf { it >= 0 } ?: 0
                            }
                        }
                        val pagerState = rememberPagerState(initialPage = activeSwipePageIndex, pageCount = { totalSetPages })
                        val pagerSyncCoordinator = remember(pagerScopeKey) { WorkoutPagerSyncCoordinator() }

                        LaunchedEffect(
                            pagerState.settledPage,
                            showingPostExerciseCard,
                            workingRestActive,
                            uiState.isRestMinimized,
                            uiState.completedSets,
                            currentExercise.isCardio,
                            setPagerPages,
                        ) {
                            val settledPage = setPagerPages.getOrNull(pagerState.settledPage)
                            recordFabHolder.activePageKey = settledPage?.let { page ->
                                workoutRecordPageKey(
                                    page = page,
                                    fallbackExerciseId = currentExercise.id,
                                    supersetGroupId = currentSupersetGroupId,
                                )
                            }
                            recordFabHolder.visible = shouldShowWorkoutRecordFab(
                                pageType = settledPage?.type,
                                showingPostExerciseCard = showingPostExerciseCard,
                                workingRestActive = workingRestActive,
                                isCardio = currentExercise.isCardio,
                                amrapResultWithMinimizedRest = uiState.isRestMinimized && settledPage?.type == LivePageType.NORMAL &&
                                    settledPage?.let { page -> uiState.completedSets[workoutSetKey(page.exerciseId ?: currentExercise.id, page.setIndex, page.side)] != null } == true,
                            )
                            if (!recordFabHolder.visible) {
                                recordFabHolder.isUpdateMode = false
                            }
                        }

                        LaunchedEffect(totalSetPages) {
                            if (pagerState.currentPage >= totalSetPages) {
                                pagerState.scrollToPage((totalSetPages - 1).coerceAtLeast(0))
                            }
                        }

                        val latestUiState = rememberUpdatedState(uiState)
                        val latestPagerPages = rememberUpdatedState(setPagerPages)
                        val latestCurrentExercise = rememberUpdatedState(currentExercise)
                        val latestVisibleExercises = rememberUpdatedState(visibleExercises)
                        val latestSelectedSideOverride = rememberUpdatedState(selectedUnilateralSideOverride)
                        val latestOnSelectedSideOverride = rememberUpdatedState(onSelectedUnilateralSideOverride)
                        val latestWorkingRestActive = rememberUpdatedState(workingRestActive)
                        LaunchedEffect(pagerScopeKey) {
                            snapshotFlow { pagerState.settledPage }
                                .distinctUntilChanged()
                                .collect { settledPage ->
                                    val origin = pagerSyncCoordinator.onSettledPage(settledPage)
                                    val state = latestUiState.value
                                    val pages = latestPagerPages.value
                                    val exercise = latestCurrentExercise.value
                                    val exercises = latestVisibleExercises.value
                                    val pageSpec = pages.getOrNull(settledPage) ?: return@collect
                                    // REST is a transient live page — never rewrite the workout cursor.
                                    if (pageSpec.type == LivePageType.REST) return@collect
                                    // During working rest, pager swipes are visual-only (review/update).
                                    if (latestWorkingRestActive.value) return@collect
                                    val targetExId = pageSpec.exerciseId ?: exercise.id
                                    val targetExercise = exercises.firstOrNull { it.id == targetExId }

                                    val targetStepKey = workoutPagerStepKey(targetExId, pageSpec)
                                    if (!shouldSyncSettledPagerPage(
                                            origin = origin,
                                            activeStepKey = state.activeStepKey,
                                            activeStepType = exercises.asSequence()
                                                .mapNotNull { activePagerStepType(state, it) }
                                                .firstOrNull(),
                                            targetStepKey = targetStepKey,
                                        )
                                    ) {
                                        return@collect
                                    }
                                    viewModel.selectWorkoutStep(targetStepKey)
                                    if (pageSpec.type == LivePageType.NORMAL &&
                                        targetExercise?.isEffectivelyUnilateral() == true &&
                                        latestSelectedSideOverride.value != pageSpec.side
                                    ) {
                                        latestOnSelectedSideOverride.value(pageSpec.side)
                                    }
                                }
                        }
                        var forcePagerScrollEpoch by remember { mutableStateOf(0) }
                        var forcePagerScrollPage by remember { mutableStateOf<Int?>(null) }
                        var lastHandledForceEpoch by remember { mutableStateOf(0) }
                        // Último destino canónico atendido: la guarda de movilidad solo vale cuando el destino no cambió (el usuario ya
                        // deslizó fuera de la movilidad). Si el destino acaba de pasar a movilidad (‹ o el MOV del roadmap desde una
                        // serie o desde la aproximación) hay que ir: antes la guarda lo bloqueaba y no se podía volver a la movilidad.
                        var lastCanonicalPage by remember { mutableStateOf<Int?>(null) }
                        LaunchedEffect(
                            activeSwipePageIndex,
                            totalSetPages,
                            uiState.isRestMinimized,
                            workingRestActive,
                            restOverrunOnCard,
                            forcePagerScrollEpoch,
                        ) {
                            pagerSyncCoordinator.reconcilePageCount(totalSetPages)
                            val forcedRequested = forcePagerScrollEpoch != lastHandledForceEpoch
                            lastHandledForceEpoch = forcePagerScrollEpoch
                            val forcedTarget = if (forcedRequested) forcePagerScrollPage else null
                            val targetPage = when {
                                forcedTarget != null -> forcedTarget
                                (workingRestActive || restOverrunOnCard) && uiState.isRestMinimized -> return@LaunchedEffect
                                else -> {
                                    val settledType = setPagerPages.getOrNull(pagerState.settledPage)?.type
                                    val targetType = setPagerPages.getOrNull(activeSwipePageIndex)?.type
                                    val canonicalChanged = lastCanonicalPage != null && lastCanonicalPage != activeSwipePageIndex
                                    lastCanonicalPage = activeSwipePageIndex
                                    if (!canonicalChanged && shouldIgnoreCanonicalMobilityScroll(targetType, settledType)) {
                                        return@LaunchedEffect
                                    }
                                    activeSwipePageIndex
                                }
                            }
                            if (targetPage in 0 until totalSetPages &&
                                targetPage != pagerState.settledPage
                            ) {
                                val scrollToken = pagerSyncCoordinator.beginProgrammaticScrollToken(targetPage)
                                try {
                                    if (targetPage != pagerState.currentPage) {
                                        pagerState.animateScrollToPage(
                                            page = targetPage,
                                            animationSpec = tween(
                                                durationMillis = 260,
                                                easing = FastOutSlowInEasing,
                                            ),
                                        )
                                    }
                                } catch (error: Throwable) {
                                    // Keep the programmatic origin until the settled-page collector
                                    // observes its target; clear only if this token still owns it.
                                    pagerSyncCoordinator.clearProgrammaticScrollToken(targetPage, scrollToken)
                                    throw error
                                }
                            }
                        }
                        val requestPagerPage: (Int) -> Unit = requestPagerPage@{ pageIndex ->
                            val targetPage = setPagerPages.getOrNull(pageIndex) ?: return@requestPagerPage
                            val targetExerciseId = targetPage.exerciseId ?: currentExercise.id
                            if (targetPage.type != LivePageType.REST) {
                                val key = when (targetPage.type) {
                                    LivePageType.CARDIO -> WorkoutStepRules.cardioStepKey(targetExerciseId, targetPage.setIndex)
                                    LivePageType.NORMAL -> WorkoutStepRules.workingStepKey(
                                        targetExerciseId,
                                        targetPage.setIndex,
                                        targetPage.side,
                                    )
                                    LivePageType.WARMUP, LivePageType.MOBILITY ->
                                        targetPage.stepKey ?: workoutPagerStepKey(targetExerciseId, targetPage)
                                    LivePageType.REST -> ""
                                }
                                if (key.isNotBlank()) {
                                    RepairBenchmarkTrace.selectionRequested(key)
                                    viewModel.selectWorkoutStep(key)
                                }
                            }
                            forcePagerScrollPage = pageIndex
                            forcePagerScrollEpoch++
                        }
                        // El descanso se presenta en su página o a pantalla completa, sin chip flotante.
                        SideEffect { restChipHolder.visible = false }
                        DisposableEffect(pagerScopeKey) { onDispose { restChipHolder.visible = false } }
                        val timelineElements = remember(
                            pagerExercise,
                            pagerSupersetGroupId,
                            pagerSupersetMembers,
                            setPagerPages,
                            uiState.completedSets,
                            uiState.activeStepKey,
                            uiState.currentSetIdx,
                            uiState.setJustLoggedKey,
                            activeSide,
                            isAnyMobilityActive,
                            isAnyWarmupActive,
                            uiState.mobilityCompletedExerciseIds,
                            uiState.warmupCompletedExerciseIds,
                            uiState.mobilityTotalTimerState,
                            workingRestActive,
                            restTimerRemaining,
                            uiState.restModalState?.activeSeconds,
                            uiState.restModalState?.plannedSeconds,
                        ) {
                            val list = mutableListOf<TimelineElement>()
                            val isSuperset = pagerSupersetMembers.size > 1 && pagerSupersetGroupId != null
                            val mobilityMembers = if (isSuperset) pagerSupersetMembers.filter { it.mobilitySeries.isNotEmpty() } else listOfNotNull(pagerExercise.takeIf { it.mobilitySeries.isNotEmpty() })
                            if (mobilityMembers.isNotEmpty()) {
                                val mobilityTargets = mobilityMembers.flatMap { member ->
                                    member.mobilitySeries.map { mobility ->
                                        val key = WorkoutStepRules.mobilityStepKey(member.id, mobility.id, 0)
                                        TimelineElement.PreparationTarget(key) { viewModel.selectWorkoutStep(key) }
                                    }
                                }
                                val mobilityKeys = mobilityMembers.flatMap { member ->
                                    member.mobilitySeries.map { WorkoutStepRules.mobilityStepKey(member.id, it.id, 0) }
                                }
                                val isMobDone = mobilityMembers.all { member ->
                                    member.id in uiState.mobilityCompletedExerciseIds ||
                                        member.mobilitySeries.all { mob ->
                                            WorkoutStepRules.mobilityStepKey(member.id, mob.id, 0) in
                                                uiState.mobilityCompletedExerciseIds
                                        }
                                }
                                val completedMobCount = mobilityKeys.count { it in uiState.mobilityCompletedExerciseIds }
                                val mobProgress = when {
                                    isMobDone -> 1f
                                    mobilityKeys.isEmpty() -> 0f
                                    else -> (completedMobCount.toFloat() / mobilityKeys.size).coerceIn(0f, 1f)
                                }
                                val isAnyMobActive = isAnyMobilityActive

                                list.add(
                                    TimelineElement.MobilityPill(
                                        isCurrent = isAnyMobActive,
                                        isCompleted = isMobDone,
                                        progress = mobProgress,
                                        navigationTargets = mobilityTargets,
                                        activeNavigationTargetIndex = mobilityTargets.indexOfFirst {
                                            it.stepKey == uiState.activeStepKey
                                        }.takeIf { it >= 0 },
                                        onSelect = {
                                            val first = mobilityMembers.first()
                                            first.mobilitySeries.firstOrNull()?.let { mob ->
                                                viewModel.selectWorkoutStep(WorkoutStepRules.mobilityStepKey(first.id, mob.id, 0))
                                            }
                                        },
                                    )
                                )
                            }

                            val warmupMembers = if (isSuperset) pagerSupersetMembers.filter { it.warmupSets.isNotEmpty() } else listOfNotNull(pagerExercise.takeIf { it.warmupSets.isNotEmpty() })
                            if (warmupMembers.isNotEmpty()) {
                                val warmupTargets = warmupMembers.flatMap { member ->
                                    member.warmupSets.map { warmup ->
                                        val key = WorkoutStepRules.warmupStepKey(member.id, warmup.id)
                                        TimelineElement.PreparationTarget(key) { viewModel.selectWorkoutStep(key) }
                                    }
                                }
                                val allWarmupKeys = warmupMembers.flatMap { member ->
                                    member.warmupSets.map { WorkoutStepRules.warmupStepKey(member.id, it.id) }
                                }
                                val isWarmDone = warmupMembers.all { member ->
                                    member.id in uiState.warmupCompletedExerciseIds ||
                                        member.warmupSets.all {
                                            WorkoutStepRules.warmupStepKey(member.id, it.id) in uiState.warmupCompletedExerciseIds
                                        }
                                }
                                val completedWarmCount = when {
                                    isWarmDone -> allWarmupKeys.size
                                    else -> allWarmupKeys.count { key ->
                                        key in uiState.warmupCompletedExerciseIds ||
                                            warmupMembers.any { m ->
                                                m.id in uiState.warmupCompletedExerciseIds &&
                                                    m.warmupSets.any { wu ->
                                                        WorkoutStepRules.warmupStepKey(m.id, wu.id) == key
                                                    }
                                            }
                                    }
                                }
                                val warmProgress = when {
                                    isWarmDone -> 1f
                                    allWarmupKeys.isEmpty() -> 0f
                                    else -> (completedWarmCount.toFloat() / allWarmupKeys.size).coerceIn(0f, 1f)
                                }
                                val isAnyWarmActive = isAnyWarmupActive

                                list.add(
                                    TimelineElement.WarmupPill(
                                        isCurrent = isAnyWarmActive,
                                        isCompleted = isWarmDone,
                                        progress = warmProgress,
                                        navigationTargets = warmupTargets,
                                        activeNavigationTargetIndex = warmupTargets.indexOfFirst {
                                            it.stepKey == uiState.activeStepKey
                                        }.takeIf { it >= 0 },
                                        onSelect = {
                                            val first = warmupMembers.first()
                                            first.warmupSets.firstOrNull()?.let { warmup ->
                                                viewModel.selectWorkoutStep(WorkoutStepRules.warmupStepKey(first.id, warmup.id))
                                            }
                                        },
                                    )
                                )
                            }

                            // Stepper: MOV, APROX and effective working sets only (no M1/A1).
                            if (isSupersetForPager) {
                                setPagerPages.forEachIndexed { index, page ->
                                    if (page.type != LivePageType.CARDIO) return@forEachIndexed
                                    val id = page.exerciseId ?: return@forEachIndexed
                                    val completionKey = WorkoutStepRules.cardioCompletionKey(id, page.setIndex)
                                    val state = if (completionKey in uiState.completedSets) WorkoutSetCardVisualState.COMPLETED
                                        else WorkoutSetCardVisualState.FUTURE
                                    list.add(TimelineElement.BilateralSet(pageIndex = index, label = "C${page.setIndex + 1}", state = state))
                                }
                                val roundPages = setPagerPages.withIndex().filter { it.value.type == LivePageType.NORMAL }
                                    .groupBy { it.value.setIndex }
                                for ((roundIdx, pages) in roundPages) {
                                    val roundKeys = pages.mapNotNull { (_, page) ->
                                        page.exerciseId?.let { workoutSetKey(it, roundIdx, page.side) }
                                    }
                                    val roundDone = roundKeys.isNotEmpty() && roundKeys.all { uiState.completedSets.containsKey(it) }
                                    val isCurrentRound = (uiState.currentSetIdx == roundIdx) && !isAnyMobilityActive && !isAnyWarmupActive
                                    list.add(
                                        TimelineElement.RoundBadge(
                                            roundIndex = roundIdx,
                                            isCurrentRound = isCurrentRound,
                                            isAllDone = roundDone,
                                            firstPageIndex = pages.first().index,
                                        )
                                    )

                                    val roundMemberIds = pages.mapNotNull { it.value.exerciseId }.distinct()
                                    roundMemberIds.forEachIndexed { exIdx, memberId ->
                                        val member = pagerSupersetMembers.firstOrNull { it.id == memberId } ?: return@forEachIndexed
                                        if (member.isEffectivelyUnilateral()) {
                                            val leftPageIdx = setPagerPages.indexOfFirst {
                                                it.type == LivePageType.NORMAL &&
                                                    it.exerciseId == member.id &&
                                                    it.setIndex == roundIdx &&
                                                    it.side == "left"
                                            }.takeIf { it >= 0 }
                                            val rightPageIdx = setPagerPages.indexOfFirst {
                                                it.type == LivePageType.NORMAL &&
                                                    it.exerciseId == member.id &&
                                                    it.setIndex == roundIdx &&
                                                    it.side == "right"
                                            }.takeIf { it >= 0 }
                                            val leftDone = uiState.completedSets.containsKey("${member.id}_${roundIdx}_L")
                                            val rightDone = uiState.completedSets.containsKey("${member.id}_${roundIdx}_R")
                                            val leftActive = !isAnyMobilityActive && !isAnyWarmupActive && (
                                                uiState.activeStepKey == WorkoutStepRules.workingStepKey(member.id, roundIdx, "left") ||
                                                    (uiState.activeStepKey == null && uiState.currentSetIdx == roundIdx && member.id == currentExercise.id && activeSide == "left")
                                                )
                                            val rightActive = !isAnyMobilityActive && !isAnyWarmupActive && (
                                                uiState.activeStepKey == WorkoutStepRules.workingStepKey(member.id, roundIdx, "right") ||
                                                    (uiState.activeStepKey == null && uiState.currentSetIdx == roundIdx && member.id == currentExercise.id && activeSide == "right")
                                                )

                                            list.add(
                                                TimelineElement.UnilateralSet(
                                                    roundIndex = roundIdx,
                                                    setLabel = "S${exIdx + 1}",
                                                    leftPageIndex = leftPageIdx,
                                                    leftState = if (leftActive) WorkoutSetCardVisualState.ACTIVE else if (leftDone) WorkoutSetCardVisualState.COMPLETED else WorkoutSetCardVisualState.FUTURE,
                                                    rightPageIndex = rightPageIdx,
                                                    rightState = if (rightActive) WorkoutSetCardVisualState.ACTIVE else if (rightDone) WorkoutSetCardVisualState.COMPLETED else WorkoutSetCardVisualState.FUTURE,
                                                    volumeReplaced = member.sets.getOrNull(roundIdx)?.isVolumeReplacedTechnique() == true,
                                                )
                                            )
                                        } else {
                                            val pageIdx = setPagerPages.indexOfFirst {
                                                it.type == LivePageType.NORMAL &&
                                                    it.exerciseId == member.id &&
                                                    it.setIndex == roundIdx
                                            }.coerceAtLeast(0)
                                            val isDone = uiState.completedSets.containsKey("${member.id}_$roundIdx")
                                            val isActive = !isAnyMobilityActive && !isAnyWarmupActive && (
                                                (uiState.activeStepKey == null && uiState.currentSetIdx == roundIdx && member.id == currentExercise.id) ||
                                                    uiState.activeStepKey == WorkoutStepRules.workingStepKey(member.id, roundIdx, null)
                                                )

                                            list.add(
                                                TimelineElement.BilateralSet(
                                                    roundIndex = roundIdx,
                                                    pageIndex = pageIdx,
                                                    label = "S${exIdx + 1}",
                                                    state = if (isActive) WorkoutSetCardVisualState.ACTIVE else if (isDone) WorkoutSetCardVisualState.COMPLETED else WorkoutSetCardVisualState.FUTURE,
                                                    volumeReplaced = member.sets.getOrNull(roundIdx)?.isVolumeReplacedTechnique() == true,
                                                )
                                            )
                                        }
                                    }
                                }
                            } else if (pagerExercise.isCardio) {
                                WorkoutStepRules.cardioSetIndices(pagerExercise, uiState.omittedSetKeys).forEach { setIndex ->
                                    val isDone = WorkoutStepRules.cardioCompletionKey(pagerExercise.id, setIndex) in uiState.completedSets
                                    val isActive = !isAnyMobilityActive && !isAnyWarmupActive && (
                                        uiState.activeStepKey == WorkoutStepRules.cardioStepKey(pagerExercise.id, setIndex) ||
                                            (uiState.activeStepKey == null && uiState.currentSetIdx == setIndex)
                                        )
                                    val cardioPageIdx = setPagerPages.indexOfFirst {
                                        it.type == LivePageType.CARDIO && it.exerciseId == pagerExercise.id && it.setIndex == setIndex
                                    }.coerceAtLeast(0)
                                    list.add(
                                        TimelineElement.BilateralSet(
                                            pageIndex = cardioPageIdx,
                                            label = "C${setIndex + 1}",
                                            state = if (isDone) {
                                                WorkoutSetCardVisualState.COMPLETED
                                            } else if (isActive) {
                                                WorkoutSetCardVisualState.ACTIVE
                                            } else {
                                                WorkoutSetCardVisualState.FUTURE
                                            },
                                        )
                                    )
                                }
                            } else {
                                pagerExercise.sets.forEachIndexed { setIdx, _ ->
                                    if (pagerExercise.sets[setIdx].isEmptySlot ||
                                        WorkoutStepRules.isSetOmitted(pagerExercise.id, setIdx, uiState.omittedSetKeys)
                                    ) {
                                        return@forEachIndexed
                                    }
                                    if (pagerExercise.isEffectivelyUnilateral()) {
                                        val leftPageIdx = setPagerPages.indexOfFirst {
                                            it.type == LivePageType.NORMAL && it.setIndex == setIdx && it.side == "left"
                                        }.takeIf { it >= 0 }
                                        val rightPageIdx = setPagerPages.indexOfFirst {
                                            it.type == LivePageType.NORMAL && it.setIndex == setIdx && it.side == "right"
                                        }.takeIf { it >= 0 }
                                        val leftDone = uiState.completedSets.containsKey("${pagerExercise.id}_${setIdx}_L")
                                        val rightDone = uiState.completedSets.containsKey("${pagerExercise.id}_${setIdx}_R")
                                        val leftActive = !isAnyMobilityActive && !isAnyWarmupActive && (
                                            uiState.activeStepKey == WorkoutStepRules.workingStepKey(pagerExercise.id, setIdx, "left") ||
                                                (uiState.activeStepKey == null && uiState.currentSetIdx == setIdx && activeSide == "left")
                                            )
                                        val rightActive = !isAnyMobilityActive && !isAnyWarmupActive && (
                                            uiState.activeStepKey == WorkoutStepRules.workingStepKey(pagerExercise.id, setIdx, "right") ||
                                                (uiState.activeStepKey == null && uiState.currentSetIdx == setIdx && activeSide == "right")
                                            )

                                        list.add(
                                            TimelineElement.UnilateralSet(
                                                setLabel = "S${setIdx + 1}",
                                                leftPageIndex = leftPageIdx,
                                                leftState = if (leftActive) WorkoutSetCardVisualState.ACTIVE else if (leftDone) WorkoutSetCardVisualState.COMPLETED else WorkoutSetCardVisualState.FUTURE,
                                                rightPageIndex = rightPageIdx,
                                                rightState = if (rightActive) WorkoutSetCardVisualState.ACTIVE else if (rightDone) WorkoutSetCardVisualState.COMPLETED else WorkoutSetCardVisualState.FUTURE,
                                                volumeReplaced = pagerExercise.sets.getOrNull(setIdx)?.isVolumeReplacedTechnique() == true,
                                            )
                                        )
                                    } else {
                                        val pageIdx = setPagerPages.indexOfFirst {
                                            it.type == LivePageType.NORMAL && it.setIndex == setIdx
                                        }.coerceAtLeast(0)
                                        val isDone = uiState.completedSets.containsKey("${pagerExercise.id}_$setIdx")
                                        val isActive = !isAnyMobilityActive && !isAnyWarmupActive && (
                                            (uiState.activeStepKey == null && uiState.currentSetIdx == setIdx) ||
                                                uiState.activeStepKey == WorkoutStepRules.workingStepKey(pagerExercise.id, setIdx, null)
                                            )

                                        list.add(
                                            TimelineElement.BilateralSet(
                                                pageIndex = pageIdx,
                                                label = "S${setIdx + 1}",
                                                state = if (isActive) WorkoutSetCardVisualState.ACTIVE else if (isDone) WorkoutSetCardVisualState.COMPLETED else WorkoutSetCardVisualState.FUTURE,
                                                volumeReplaced = pagerExercise.sets.getOrNull(setIdx)?.isVolumeReplacedTechnique() == true,
                                            )
                                        )
                                    }
                                }
                            }
                            if (workingRestActive) {
                                val restPageIdx = setPagerPages.indexOfFirst { it.type == LivePageType.REST }
                                if (restPageIdx >= 0) {
                                    val total = (
                                        uiState.restModalState?.activeSeconds
                                            ?: uiState.restModalState?.plannedSeconds
                                            ?: 90
                                        ).coerceAtLeast(1)
                                    val remaining = restTimerRemaining.coerceAtLeast(0)
                                    val mm = remaining / 60
                                    val ss = remaining % 60
                                    val restPill = TimelineElement.RestPill(
                                        pageIndex = restPageIdx,
                                        progress = (1f - remaining.toFloat() / total).coerceIn(0f, 1f),
                                        remainingLabel = "%d:%02d".format(mm, ss),
                                    )
                                    val insertAt = timelineRestInsertIndex(list, restPageIdx)
                                    list.add(insertAt, restPill)
                                }
                            }
                            list
                        }

                        val activeTimelineElementIndex = remember(
                            timelineElements,
                            activeSwipePageIndex,
                            isAnyMobilityActive,
                            isAnyWarmupActive,
                            workingRestActive,
                            uiState.isRestMinimized,
                        ) {
                            if (workingRestActive && !uiState.isRestMinimized) {
                                val restIdx = timelineElements.indexOfFirst { it is TimelineElement.RestPill }
                                if (restIdx >= 0) return@remember restIdx
                            }
                            if (isAnyMobilityActive) {
                                val mobIdx = timelineElements.indexOfFirst { it is TimelineElement.MobilityPill }
                                if (mobIdx >= 0) return@remember mobIdx
                            }
                            if (isAnyWarmupActive) {
                                val warmIdx = timelineElements.indexOfFirst { it is TimelineElement.WarmupPill }
                                if (warmIdx >= 0) return@remember warmIdx
                            }
                            val idx = timelineElements.indexOfFirst { elem ->
                                when (elem) {
                                    is TimelineElement.BilateralSet -> elem.pageIndex == activeSwipePageIndex
                                    is TimelineElement.UnilateralSet -> elem.leftPageIndex == activeSwipePageIndex || elem.rightPageIndex == activeSwipePageIndex
                                    is TimelineElement.RestPill -> elem.pageIndex == activeSwipePageIndex
                                    else -> false
                                }
                            }
                            if (idx >= 0) idx else 0
                        }

                         val timelineSets = remember(canonicalSteps, currentExercise.id, currentSupersetGroupId) {
                             canonicalSteps.filter { step ->
                                 val owned = if (currentSupersetGroupId != null) step.supersetGroupId == currentSupersetGroupId
                                     else step.exerciseId == currentExercise.id
                                 owned && (step.type == WorkoutStepType.WORKING_SET || step.type == WorkoutStepType.CARDIO)
                             }
                         }
                         val totalTimelineCompletedCount = timelineSets.count { step ->
                             val key = if (step.type == WorkoutStepType.CARDIO) {
                                 WorkoutStepRules.cardioCompletionKey(step.exerciseId, step.setIndex ?: 0)
                             } else step.stepKey
                             key in uiState.completedSets
                         }
                         val totalTimelineSetsCount = timelineSets.size.coerceAtLeast(1)

                    val currentPart = remember(uiState.currentExerciseIdx, uiState.session?.parts, visibleExercises) {
                        val exId = visibleExercises.getOrNull(uiState.currentExerciseIdx)?.id ?: return@remember null
                        uiState.session?.parts?.firstOrNull { part -> part.exercises.any { it.id == exId } }
                    }

                    val exerciseBudgetKey = "ex:${currentExercise.id}"
                    val partBudgetKey = currentPart?.id?.let { "part:$it" }
                    val skipExerciseBudget = currentExercise.isCardio
                    val skipPartBudget = currentPart?.isCardioPart() == true

                    LaunchedEffect(exerciseBudgetKey, skipExerciseBudget) {
                        if (!skipExerciseBudget) viewModel.ensureLocalBudgetStart(exerciseBudgetKey)
                    }
                    LaunchedEffect(partBudgetKey, skipPartBudget) {
                        if (partBudgetKey != null && !skipPartBudget) {
                            viewModel.ensureLocalBudgetStart(partBudgetKey)
                        }
                    }

                    var localBudgetTick by remember { mutableIntStateOf(0) }
                    LaunchedEffect(currentExercise.id, currentPart?.id) {
                        while (true) {
                            kotlinx.coroutines.delay(1000L)
                            localBudgetTick++
                        }
                    }
                    val nowMs = remember(localBudgetTick) { System.currentTimeMillis() }

                    val exerciseSecondsElapsed = uiState.localBudgetStartedAtMs[exerciseBudgetKey]?.let { started ->
                        ((nowMs - started) / 1000L).toInt().coerceAtLeast(0)
                    } ?: 0
                    val partSecondsElapsed = partBudgetKey?.let { key ->
                        uiState.localBudgetStartedAtMs[key]?.let { started ->
                            ((nowMs - started) / 1000L).toInt().coerceAtLeast(0)
                        }
                    } ?: 0

                    val exerciseBudgetMin = currentExercise.targetDurationMinutes.takeUnless { skipExerciseBudget }
                    val partBudgetMin = currentPart?.targetDurationMinutes.takeUnless { skipPartBudget }
                    if (exerciseBudgetMin != null && exerciseBudgetMin > 0) {
                        val progress = (exerciseSecondsElapsed.toFloat() / (exerciseBudgetMin * 60)).coerceIn(0f, 1f)
                        LaunchedEffect(exerciseBudgetKey, progress) {
                            viewModel.checkLocalBudgetGuide(
                                scopeKey = exerciseBudgetKey,
                                scopeLabel = spokenWorkoutExerciseName(currentExercise),
                                progress = progress,
                                isExerciseScope = true,
                            )
                        }
                    }
                    if (partBudgetMin != null && partBudgetMin > 0) {
                        val progress = (partSecondsElapsed.toFloat() / (partBudgetMin * 60)).coerceIn(0f, 1f)
                        LaunchedEffect(partBudgetKey, progress) {
                            viewModel.checkLocalBudgetGuide(
                                scopeKey = partBudgetKey.orEmpty(),
                                scopeLabel = currentPart?.name.orEmpty(),
                                progress = progress,
                                isExerciseScope = false,
                            )
                        }
                    }

                    // Session/exercise time remaining lives in the header timer chip
                    // (and the existing blue timeline). A second bar here would
                    // steal pager height and force the stage to scroll.

                    // Publish set stepper into the bottom roadmap container (not above the card).
                    // The + action belongs to the exercise, not to the currently
                    // displayed preparation phase, so its slot stays stable while
                    // moving between MOV/APR and working sets.
                    val canAddSetToCurrentExercise = !currentExercise.isCardio
                    SideEffect {
                        liveSetStepperHolder.onSelectPage = requestPagerPage
                        liveSetStepperHolder.onAddSet = if (canAddSetToCurrentExercise) {
                            { viewModel.addSetToCurrentExercise() }
                        } else {
                            null
                        }
                        liveSetStepperHolder.onLongPressPage = { pageIndex ->
                            val page = setPagerPages.getOrNull(pageIndex)
                            if (page != null && page.type == LivePageType.NORMAL) {
                                val exId = page.exerciseId ?: currentExercise.id
                                viewModel.showSeriesTypeSheet(exId, page.setIndex, page.setIndex)
                            }
                        }
                        liveSetStepperHolder.onNavigateAdjacentExercise = { forward ->
                            viewModel.navigateAdjacentWorkingStep(forward)
                        }
                        val next = LiveSetStepperSnapshot(
                            elements = timelineElements,
                            activeElementIndex = activeTimelineElementIndex,
                            completedCount = totalTimelineCompletedCount,
                            totalCount = totalTimelineSetsCount,
                            sessionAccentColor = sessionAccentColor,
                            canAddSet = canAddSetToCurrentExercise,
                            activePageIndex = pagerState.settledPage,
                            activeStepKey = uiState.activeStepKey,
                            calibratedPageLoads = setPagerPages.mapIndexedNotNull { pageIndex, page ->
                                if (page.type != LivePageType.NORMAL) return@mapIndexedNotNull null
                                val owner = uiState.session?.allExercises()?.firstOrNull { it.id == (page.exerciseId ?: currentExercise.id) }
                                    ?: return@mapIndexedNotNull null
                                calibrationLoadForSet(uiState, owner, page.setIndex, page.side)?.takeIf { it.calibrated }
                                    ?.let { pageIndex to it.weight }
                            }.toMap(),
                        )
                        if (liveSetStepperHolder.snapshot != next) {
                            liveSetStepperHolder.snapshot = next
                        }
                    }
                    DisposableEffect(currentExercise.id) {
                        onDispose {
                            liveSetStepperHolder.snapshot = null
                            liveSetStepperHolder.onSelectPage = {}
                            liveSetStepperHolder.onAddSet = null
                            liveSetStepperHolder.onLongPressPage = null
                            liveSetStepperHolder.onNavigateAdjacentExercise = null
                        }
                    }

                    // La tarjeta (y su pila) queda centrada en el hueco entre el título y el roadmap, no pegada al título.
                    val stageHeightDp = with(density) { stageHeightPx.toDp() }
                    val cardBlockDp = liveSessionCardHeight() +
                        (if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= LiveCardStackMinScreenHeightDp) LiveCardStackRoom else 0.dp)
                    val centerGap = ((stageHeightDp - stageBottomClearance - cardBlockDp) / 2).coerceIn(6.dp, 120.dp)
                    Spacer(Modifier.height(if (stageHeightPx > 0) centerGap else 6.dp))
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth(),
                    ) {
                        val availableWidth = maxWidth
                        val liveCardStackEnabled = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= LiveCardStackMinScreenHeightDp
                        val cardScale = WorkoutUiTokens.effectiveLivePagerCardScale()
                        val peekPadding = 24.dp
                        val edgeSwipeThresholdPx = with(density) { 48.dp.toPx() }
                        val exerciseEnteredAtMs = remember(currentExercise.id) { System.currentTimeMillis() }
                        val edgeNavigationConnection = remember(pagerState, totalSetPages, currentExercise.id, exerciseEnteredAtMs) {
                            var boundaryDrag = 0f
                            object : NestedScrollConnection {
                                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                    if (source != NestedScrollSource.UserInput) {
                                        boundaryDrag = 0f
                                    } else if (
                                        (pagerState.currentPage == 0 && pagerState.currentPageOffsetFraction <= 0.001f && available.x > 0f) ||
                                        (pagerState.currentPage >= totalSetPages - 1 && pagerState.currentPageOffsetFraction >= -0.001f && available.x < 0f)
                                    ) {
                                        boundaryDrag += available.x
                                    } else {
                                        boundaryDrag = 0f
                                    }
                                    return Offset.Zero
                                }

                                override suspend fun onPreFling(available: Velocity): Velocity {
                                    val settlingGuardActive = uiState.recordingSetKey != null ||
                                        (System.currentTimeMillis() - exerciseEnteredAtMs) < 350L
                                    if (!settlingGuardActive && boundaryDrag > edgeSwipeThresholdPx && pagerState.currentPage == 0) {
                                        boundaryDrag = 0f
                                        viewModel.navigateAdjacentExerciseGroup(forward = false)
                                    } else if (!settlingGuardActive && boundaryDrag < -edgeSwipeThresholdPx && pagerState.currentPage >= totalSetPages - 1) {
                                        boundaryDrag = 0f
                                        viewModel.navigateAdjacentExerciseGroup(forward = true)
                                    } else {
                                        boundaryDrag = 0f
                                    }
                                    return Velocity.Zero
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth().background(Color.Transparent),
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 1200.dp)
                                    .nestedScroll(edgeNavigationConnection)
                                    .drawWithContent {
                                        drawContent()
                                        val visiblePage = setPagerPages.getOrNull(pagerState.settledPage)
                                        val visibleStepKey = visiblePage?.let { pageSpec ->
                                            val exerciseId = pageSpec.exerciseId ?: currentExercise.id
                                            workoutPagerStepKey(exerciseId, pageSpec)
                                        }
                                        val requestedStepKey = uiState.activeStepKey
                                        if (
                                            uiState.session != null &&
                                            requestedStepKey != null &&
                                            !pagerState.isScrollInProgress &&
                                            pagerState.settledPage == activeSwipePageIndex &&
                                            visibleStepKey == requestedStepKey
                                        ) {
                                            RepairBenchmarkTrace.workoutBodyDrawn(
                                                activeStepKey = requestedStepKey,
                                                completedSetCount = uiState.completedSets.size,
                                            )
                                        }
                                    },
                            // Iteración 04 (variante B): las dos tarjetas siguientes asoman apiladas bajo la actual; el relleno inferior
                            // deja sitio a la pila dentro del carrusel.
                            contentPadding = PaddingValues(start = peekPadding, end = peekPadding,
                                bottom = if (liveCardStackEnabled) LiveCardStackRoom else 0.dp),
                            verticalAlignment = Alignment.Top,
                            pageSpacing = 14.dp,
                            beyondViewportPageCount = 2,
                            // Pase entre tarjetas más ágil (pedido del usuario, 29-oct): el asentado dura 240 ms en lugar del muelle lento.
                            flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
                                state = pagerState,
                                snapAnimationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                            ),
                            key = { index ->
                                val page = setPagerPages.getOrNull(index)
                                val pageExerciseId = page?.exerciseId ?: currentExercise.id
                                when (page?.type) {
                                    LivePageType.CARDIO -> "${pageExerciseId}:cardio:${page.setIndex}"
                                    LivePageType.NORMAL -> "$pageExerciseId:${page.setIndex}:${page.side ?: "B"}"
                                    LivePageType.WARMUP -> "${currentSupersetGroupId ?: currentExercise.id}:warmup:phase"
                                    LivePageType.MOBILITY -> "${currentSupersetGroupId ?: currentExercise.id}:mobility:phase"
                                    LivePageType.REST -> "${pageExerciseId}:rest"
                                    null -> "${pageExerciseId}:fallback:$index"
                                }
                            },
                            ) { page ->
                                val pageSpec = setPagerPages.getOrNull(page)
                                    ?: WorkoutSetSwipePage(
                                        type = LivePageType.NORMAL,
                                        setIndex = uiState.currentSetIdx,
                                        side = activeSide,
                                    )
                                val adaptWarmupHeight = pageSpec.type == LivePageType.WARMUP && !warmupRestActive
                                val recordActionPageKey = workoutRecordPageKey(
                                    page = pageSpec,
                                    fallbackExerciseId = currentExercise.id,
                                    supersetGroupId = currentSupersetGroupId,
                                )
                                // Posición de la página respecto de la actual: > 0 las siguientes (en la pila), < 0 las anteriores.
                                val stackOffset = (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                                val stackExercise = pageSpec.exerciseId?.let { id -> visibleExercises.firstOrNull { it.id == id } } ?: currentExercise
                                val stackLoadStepKg = pageSpec.takeIf { it.type == LivePageType.NORMAL }?.let { normalPage ->
                                    val stackSet = stackExercise.sets.getOrNull(normalPage.setIndex)
                                    stackSet?.let { set ->
                                        com.example.kpkn.screens.workout.calibrationIncrement(
                                            exercise = stackExercise,
                                            set = set,
                                            inventory = settings.resolvedEquipmentInventory(),
                                            customIncrementsKg = settings.exerciseLoadIncrementsKg,
                                            defaultStepKg = com.example.kpkn.domain.calculations.LoadRounding.defaultStepKg(settings),
                                        )
                                    }
                                } ?: com.example.kpkn.domain.calculations.LoadRounding.defaultStepKg(settings)
                                val stackSuggestedWeight = if (pageSpec.type == LivePageType.NORMAL) {
                                    uiState.loadSuggestions[workoutSetKey(stackExercise.id, pageSpec.setIndex, pageSpec.side)]?.suggestedWeight
                                        ?: pageSpec.side?.let { uiState.loadSuggestions[workoutSetKey(stackExercise.id, pageSpec.setIndex)]?.suggestedWeight }
                                } else null
                                val stackCanInherit = viewModel.canInheritAuthoredLoadForActiveTag(
                                    stackExercise,
                                    uiState.exerciseTags[stackExercise.id],
                                )
                                val stackLabel = liveCardStackLabel(
                                    page = pageSpec,
                                    exercise = stackExercise,
                                    suggestedWeight = stackSuggestedWeight,
                                    loadStepKg = stackLoadStepKg,
                                    canInheritAuthoredLoad = stackCanInherit,
                                )
                                val stackMeasurer = rememberTextMeasurer()
                                val stackLabelStyle = KpknType.caption.copy(fontSize = 10.sp, lineHeight = 13.sp, color = WizardColors.textFaint)
                                val pageStride = with(LocalDensity.current) { (availableWidth - peekPadding * 2 + 14.dp).toPx() }
                                // La página absorbe sus toques (no atraviesan a la tarjeta apilada debajo) y, si no es la actual, su
                                // contenido no recibe ninguno; el deslizamiento del carrusel sigue igual.
                                LiveCardTouchShield(
                                    isCurrent = page == pagerState.currentPage,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(liveCardStackZ(stackOffset))
                                        .graphicsLayer {
                                            val stack = liveCardStackTransform(stackOffset, pageStride, this.density, liveCardStackEnabled)
                                            translationX = stack.translationX
                                            translationY = stack.translationY
                                            scaleX = stack.scale
                                            scaleY = stack.scale
                                            rotationZ = stack.rotation
                                            alpha = stack.alpha
                                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                                            clip = false
                                            // Cada tarjeta de la pila proyecta su sombra real de elevación sobre la de debajo (pedido del
                                            // usuario, 29-oct), con el contorno redondeado de la tarjeta.
                                            shape = LiveCardShadowShape
                                            shadowElevation = 16.dp.toPx()
                                            ambientShadowColor = Color.Black
                                            spotShadowColor = Color.Black
                                        }
                                        .drawWithContent {
                                            drawContent()
                                            // En la pila: la tarjeta se oscurece y su borde inferior dice qué serie es.
                                            val depth = if (liveCardStackEnabled) stackOffset.coerceIn(0f, 1f) else 0f
                                            if (depth > 0f) {
                                                val radius = 25.dp.toPx()
                                                drawRoundRect(Color.Black.copy(alpha = .45f * depth),
                                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius))
                                                val strip = 30.dp.toPx()
                                                drawRoundRect(Color(0xFF151515).copy(alpha = depth),
                                                    topLeft = Offset(0f, size.height - strip - radius),
                                                    size = androidx.compose.ui.geometry.Size(size.width, strip + radius),
                                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius))
                                                val text = stackMeasurer.measure(stackLabel, stackLabelStyle)
                                                drawText(text, alpha = depth, topLeft = Offset((size.width - text.size.width) / 2f,
                                                    size.height - strip + (strip - text.size.height) / 2f))
                                            }
                                        },
                                ) {
                        LiveSessionCardFrame(adaptHeightToContent = adaptWarmupHeight) {
                        val pageExercise = pageSpec.exerciseId?.let { id -> visibleExercises.firstOrNull { it.id == id } } ?: currentExercise
                        val isActivePage = page == pagerState.settledPage
                        val isSettledPage = isActivePage
                        val pageContentModifier = Modifier.fillMaxWidth().then(
                            if (adaptWarmupHeight) Modifier.wrapContentHeight() else Modifier.fillMaxHeight(),
                        )
                        Box(modifier = pageContentModifier) {
                        Box(modifier = pageContentModifier) {
                        when (pageSpec.type) {
                            LivePageType.MOBILITY -> {
                                val mobilityItems = prepMobilityMembers.flatMap { member ->
                                    member.mobilitySeries.map { mobility ->
                                        com.example.kpkn.screens.workout.components.WorkoutMobilityChecklistItem(
                                            stepKey = WorkoutStepRules.mobilityStepKey(member.id, mobility.id, 0),
                                            exerciseId = member.id,
                                            exerciseName = member.name,
                                            mobility = mobility,
                                            mobilitySetIndex = 0,
                                        )
                                    }
                                }
                                val firstMobilityEx = firstPrepMemberOrNull(prepMobilityMembers) ?: pageExercise
                                val globalTimerKey = WorkoutStepRules.mobilityGlobalTimerKey(firstMobilityEx.id)
                                val globalTimer = uiState.mobilityTotalTimerState?.takeIf { it.stepKey == globalTimerKey }
                                val totalMinutes = prepMobilityMembers.maxOfOrNull { it.mobilityConfig?.totalMinutes ?: 1 } ?: 1
                                MobilityTimerTickReader(viewModel) { tickRemaining ->
                                com.example.kpkn.screens.workout.components.MobilityPhaseLiveCard(
                                    restEndInRoadmap = true,
                                    items = mobilityItems,
                                    completedStepKeys = uiState.mobilityCompletedExerciseIds,
                                    remainingSeconds = if (globalTimer?.isRunning == true) {
                                        tickRemaining
                                    } else {
                                        globalTimer?.remainingSeconds ?: (totalMinutes * 60)
                                    },
                                    totalMinutes = totalMinutes,
                                    isTimerRunning = globalTimer?.isRunning == true,
                                    sessionAccentColor = sessionAccentColor,
                                    onToggleComplete = { item, completed ->
                                        viewModel.setMobilityExerciseCompleted(
                                            exerciseId = item.exerciseId,
                                            mobilityId = item.mobility.id,
                                            completed = completed,
                                        )
                                    },
                                    onStartTimer = {
                                        viewModel.startMobilityGlobalTimer(firstMobilityEx.id, totalMinutes)
                                    },
                                    onPauseTimer = viewModel::pauseMobilityGlobalTimer,
                                    onAddTimerSeconds = { seconds -> viewModel.addMobilityTimerSeconds(seconds) },
                                    onResetTimer = { viewModel.resetMobilityGlobalTimer(firstMobilityEx.id) },
                                    onSkip = {
                                        viewModel.skipMobilityPreparationForExercises(prepMobilityMembers.map { it.id })
                                    },
                                    onContinue = {
                                        viewModel.advanceAfterPreparation(firstMobilityEx.id)
                                    },
                                    inlineRestRemainingSeconds = if (warmupRestActive && uiState.restModalState?.warmupSetId.isNullOrBlank()) {
                                        restTimerRemaining
                                    } else {
                                        null
                                    },
                                    inlineRestTotalSeconds = if (warmupRestActive && uiState.restModalState?.warmupSetId.isNullOrBlank()) {
                                        (uiState.restModalState?.totalRestSeconds() ?: 60).coerceAtLeast(1)
                                    } else {
                                        null
                                    },
                                    onSkipInlineRest = if (warmupRestActive && uiState.restModalState?.warmupSetId.isNullOrBlank()) {
                                        { viewModel.stopRestTimer() }
                                    } else {
                                        null
                                    },
                                    // El descanso de movilidad corre en el mismo reloj que el de las series (kind WARMUP): se expande y
                                    // minimiza con isRestMinimized y acepta ±15 s y pausa igual que el de las series.
                                    inlineRestPaused = uiState.restModalState?.pausedRemainingSeconds != null,
                                    inlineRestExpanded = !uiState.isRestMinimized,
                                    onToggleInlineRestExpanded = { viewModel.toggleRestMinimized() },
                                    onAdjustInlineRest = { viewModel.addPreparationRestTime(it) },
                                    onToggleInlineRestPause = { viewModel.toggleRestPause() },
                                    exerciseName = displayWorkoutExerciseName(firstMobilityEx),
                                    recordActionHolder = recordActionHolder,
                                    recordActionScopeOwner = recordActionScopeOwner,
                                    recordActionPageKey = recordActionPageKey,
                                    recordFabHolder = recordFabHolder,
                                    isActivePage = isActivePage,
                                    nextIsWarmup = prepWarmupMembers.isNotEmpty(),
                                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                                )
                                }
                            }
                            LivePageType.WARMUP -> {
                                val showBadges = prepWarmupMembers.size > 1
                                val warmupRows = buildList {
                                    var globalWarmupIndex = 0
                                    prepWarmupMembers.forEach { member ->
                                        val memberWorkingWeight = member.sets.firstOrNull()?.weight
                                            ?: uiState.completedSets["${member.id}_0"]?.weight
                                            ?: uiState.completedSets["${member.id}_0_L"]?.weight
                                            ?: uiState.completedSets["${member.id}_0_R"]?.weight
                                            ?: warmupWorkingWeight
                                        member.warmupSets.forEachIndexed { warmupIndex, warmup ->
                                            val key = WorkoutStepRules.warmupStepKey(member.id, warmup.id)
                                            val completedSet = uiState.completedSets[key]
                                            // Fuente única (mismo hook que tarjeta y voz):
                                            // kg alcanzables con el inventario real o
                                            // null = porcentaje pendiente, nunca 0.
                                            val suggestedKg = viewModel.getWarmupDisplayWeight(
                                                exercise = member,
                                                warmupIndex = warmupIndex,
                                                activeTag = uiState.exerciseTags[member.id],
                                                workingWeightAnchor = memberWorkingWeight,
                                            )
                                            val isCompleted = member.id in uiState.warmupCompletedExerciseIds ||
                                                key in uiState.warmupCompletedExerciseIds
                                            add(
                                                com.example.kpkn.screens.workout.components.WarmupPhaseRow(
                                                    exerciseId = member.id,
                                                    exerciseBadge = if (showBadges) member.name else null,
                                                    index = globalWarmupIndex++,
                                                    warmup = warmup,
                                                    suggestedWeightKg = suggestedKg,
                                                    actualWeightKg = completedSet?.weight?.takeIf { it > 0.0 },
                                                    isCompleted = isCompleted,
                                                    actualReps = completedSet?.reps?.takeIf { isCompleted && it > 0 },
                                                    // El mismo paso de −/+ que la carga de la serie efectiva (`quickLoadIncrementFor`).
                                                    loadIncrementKg = member.sets.firstOrNull()?.let {
                                                        resolveExerciseLoadIncrementKg(
                                                            exercise = member,
                                                            settings = settings,
                                                            set = it,
                                                        )
                                                    } ?: com.example.kpkn.domain.calculations.LoadRounding.defaultStepKg(settings),
                                                ),
                                            )
                                        }
                                    }
                                }
                                val firstWarmupEx = prepWarmupMembers.firstOrNull() ?: pageExercise
                                // Carga de la primera serie efectiva, si se conoce (nunca se inventa).
                                val firstWorkingWeight = (
                                    firstWarmupEx.sets.firstOrNull()?.weight
                                        ?: uiState.completedSets["${firstWarmupEx.id}_0"]?.weight
                                        ?: uiState.completedSets["${firstWarmupEx.id}_0_L"]?.weight
                                        ?: uiState.completedSets["${firstWarmupEx.id}_0_R"]?.weight
                                        ?: warmupWorkingWeight
                                    )?.takeIf { it > 0.0 }
                                com.example.kpkn.screens.workout.components.WarmupPhaseLiveCard(
                                    restEndInRoadmap = true,
                                    rows = warmupRows,
                                    sessionAccentColor = sessionAccentColor,
                                    onToggleComplete = { row, completed, weightKg ->
                                        if (completed) {
                                            viewModel.completeWarmupStep(row.exerciseId, row.warmup.id, usedWeightKg = weightKg)
                                        } else {
                                            viewModel.markWarmupComplete(row.exerciseId, row.warmup.id, completed = false)
                                        }
                                    },
                                    // Registrar (la marca o el botón del roadmap) guarda los kg y las reps que muestra la tarjeta.
                                    onCompleteWithReps = { row, weightKg, reps ->
                                        viewModel.completeWarmupStep(row.exerciseId, row.warmup.id, usedWeightKg = weightKg, reportedReps = reps)
                                    },
                                    exerciseName = displayWorkoutExerciseName(firstWarmupEx),
                                    onSkip = {
                                        viewModel.skipWarmupPreparationForExercises(prepWarmupMembers.map { it.id })
                                    },
                                    onContinue = {
                                        viewModel.advanceAfterPreparation(firstWarmupEx.id)
                                    },
                                    onAddSet = {
                                        viewModel.addWarmupSetToExercise(firstWarmupEx.id)
                                    },
                                    inlineRestRemainingSeconds = if (warmupRestActive && !uiState.restModalState?.warmupSetId.isNullOrBlank()) {
                                        restTimerRemaining
                                    } else {
                                        null
                                    },
                                    inlineRestTotalSeconds = if (warmupRestActive && !uiState.restModalState?.warmupSetId.isNullOrBlank()) {
                                        (uiState.restModalState?.totalRestSeconds() ?: 60).coerceAtLeast(1)
                                    } else {
                                        null
                                    },
                                    onSkipInlineRest = if (warmupRestActive && !uiState.restModalState?.warmupSetId.isNullOrBlank()) {
                                        { viewModel.stopRestTimer() }
                                    } else {
                                        null
                                    },
                                    // El descanso de aproximación es el mismo reloj que el de las series (kind WARMUP): vista expandida o
                                    // minimizada con isRestMinimized, ±15 s y pausa con las mismas acciones del ViewModel.
                                    inlineRestPaused = uiState.restModalState?.pausedRemainingSeconds != null,
                                    inlineRestExpanded = !uiState.isRestMinimized,
                                    onToggleInlineRestExpanded = { viewModel.toggleRestMinimized() },
                                    onAdjustInlineRest = { viewModel.addPreparationRestTime(it) },
                                    onToggleInlineRestPause = { viewModel.toggleRestPause() },
                                    recordActionHolder = recordActionHolder,
                                    recordActionScopeOwner = recordActionScopeOwner,
                                    recordActionPageKey = recordActionPageKey,
                                    recordFabHolder = recordFabHolder,
                                    isActivePage = isActivePage,
                                    onWeightDraft = { row, text ->
                                        val key = "${row.exerciseId}_${row.warmup.id}"
                                        warmupWeightDrafts = warmupWeightDrafts + (key to text)
                                    },
                                    workingWeightKg = firstWorkingWeight,
                                    effectiveSetCount = prepWarmupMembers.sumOf { it.sets.size },
                                    modifier = Modifier.fillMaxWidth().wrapContentHeight(unbounded = true),
                                )
                            }
                            LivePageType.CARDIO -> {
                                val pageSetIndex = pageSpec.setIndex
                                val pageSetId = pageExercise.sets.getOrNull(pageSetIndex)?.id
                                val cardioPageActionIsCurrent = {
                                    viewModel.isCurrentCardioPageAction(pageExercise.id, pageSetIndex)
                                }
                                val pageCardioGpsKey = viewModel.cardioGpsSessionKey(pageExercise.id, pageSetIndex)
                                val pageCardioGpsState = cardioGpsState.takeIf { it.sessionKey == pageCardioGpsKey }
                                val pageCardioUiState = cardioSetUiStateForPage(
                                    exerciseId = pageExercise.id,
                                    setIndex = pageSetIndex,
                                    setId = pageSetId,
                                    completedSets = uiState.completedSets,
                                    timerState = uiState.cardioTimerState,
                                )
                                val cardioDetails = cardioDetailsOrNull(pageExercise)
                                if (cardioDetails != null) {
                                key(cardioPageIdentity(pageExercise.id, pageSetIndex, pageSetId)) {
                                CardioTimerTickReader(viewModel) { tickRemaining, tickElapsed ->
                                CardioLiveCard(
                                    details = cardioDetails,
                                    completedSet = pageCardioUiState.completedSet,
                                    accentColor = sessionAccentColor,
                                    countdownRemaining = cardioStartCountdownFor(pageExercise.id, pageSetIndex, pageSetId)?.remainingSeconds ?: 0,
                                    countdownRequestId = cardioStartCountdownFor(pageExercise.id, pageSetIndex, pageSetId)?.requestId,
                                    onRequestStart = { useGps ->
                                        if (cardioPageActionIsCurrent()) onRequestCardioStart(
                                            CardioStartTarget(
                                                pageExercise.id,
                                                pageSetIndex,
                                                pageSetId,
                                                cardioDetails.requiresGps,
                                                shouldStart = true,
                                                useGps = useGps && cardioDetails.requiresGps,
                                                executionStartedAtMs = uiState.startTimeMs,
                                            ),
                                        )
                                    },
                                    executionState = overlayCardioTimerTick(
                                        pageCardioUiState.timerState,
                                        tickRemaining,
                                        tickElapsed,
                                    ),
                                    liveHeartRateBpm = cardioHealthState.heartRateBpm.takeIf { cardioHealthState.exerciseId == pageExercise.id },
                                    onCountdownCue = { remaining -> viewModel.playCardioCountdownCue(pageExercise.id, pageSetIndex, remaining) },
                                    onStartTimer = {
                                        if (cardioPageActionIsCurrent()) {
                                            viewModel.startCardioTimer(
                                                pageExercise.id,
                                                cardioDetails.effectiveDurationSeconds(),
                                                pageSetIndex,
                                            )
                                        }
                                    },
                                    onPauseTimer = { if (cardioPageActionIsCurrent()) viewModel.pauseCardioTimer(pageExercise.id, pageSetIndex) },
                                    onSkipBlock = { if (cardioPageActionIsCurrent()) viewModel.skipCardioBlock(pageExercise.id, pageSetIndex) },
                                    onRequestRecord = { duration, distance, heartRate ->
                                        if (cardioPageActionIsCurrent()) {
                                            viewModel.requestCardioRecord(pageExercise.id, duration, distance, heartRate, pageSetIndex)
                                        }
                                    },
                                    onCancelRecord = { if (cardioPageActionIsCurrent()) viewModel.cancelCardioRecord(pageExercise.id, pageSetIndex) },
                                    gpsState = pageCardioGpsState,
                                    onRequestGps = { if (cardioPageActionIsCurrent()) onRequestCardioGps(pageExercise.id, pageSetIndex) },
                                    onPauseGps = { if (cardioPageActionIsCurrent()) viewModel.pauseCardioGps(pageExercise.id, pageSetIndex) },
                                    onResumeGps = { if (cardioPageActionIsCurrent()) viewModel.resumeCardioGps(pageExercise.id, pageSetIndex) },
                                    exerciseName = displayWorkoutExerciseName(pageExercise),
                                    maxHeartRateBpm = (settings.userVitals.age ?: settings.age)?.takeIf { it in 10..100 }?.let { 220 - it },
                                    bodyWeightKg = viewModel.currentBodyWeight(),
                                    onSkipCountdown = { viewModel.skipCardioStartCountdown() },
                                    onLockedChanged = { if (pageExercise.id == currentExercise?.id) cardioLocked = it },
                                    onShowExerciseContextChanged = { if (pageExercise.id == currentExercise?.id) cardioShowContext = it },
                                    transitionIn = buildCardioTransitionIn(visibleExercises, pageExercise.id, uiState.completedSets.keys),
                                    transitionOut = buildCardioTransitionOut(visibleExercises, pageExercise.id, uiState, viewModel),
                                    onRecordWithRpe = { duration, distance, heartRate, rpe ->
                                        if (cardioPageActionIsCurrent()) {
                                            viewModel.recordCardioSetUsingGps(duration, distance, heartRate, pageExercise.id, pageSetIndex, executionRef(uiState, pageExercise, pageSetIndex, null), actualRpe = rpe)
                                        } else {
                                            false
                                        }
                                    },
                                    onRecord = { duration, distance, heartRate ->
                                        if (cardioPageActionIsCurrent()) {
                                            viewModel.recordCardioSetUsingGps(duration, distance, heartRate, pageExercise.id, pageSetIndex, executionRef(uiState, pageExercise, pageSetIndex, null))
                                        } else {
                                            false
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                }
                                }
                                }
                            }
                            LivePageType.REST -> {
                                val restState = uiState.restModalState
                                val restOverrun = uiState.restOverrun
                                // La MISMA forma que la pantalla completa (LV6): la elegida o la que toca por el orden del descanso.
                                val restShape = restClockShapeForEvent(restState, restOverrun, restShapeChoice)
                                // «Siguiente: Serie 2 · 95 kg × 4–6 · RIR 2»: la serie real que toca.
                                val restNext = remember(
                                    visibleExercises,
                                    uiState.currentExerciseIdx,
                                    uiState.currentSetIdx,
                                    uiState.setJustLoggedKey,
                                    uiState.exerciseTags,
                                    uiState.activeTagsByExercise,
                                    uiState.loadSuggestions,
                                    uiState.completedSets,
                                    uiState.manualLoadOverrides,
                                    uiState.setDrafts,
                                    uiState.calibrationDecisions,
                                    uiState.activeStepKey,
                                ) {
                                    restNextSetSummary(
                                        exercises = visibleExercises,
                                        currentExerciseIdx = uiState.currentExerciseIdx,
                                        currentSetIdx = uiState.currentSetIdx,
                                        justLoggedExerciseId = uiState.setJustLoggedKey?.let(::parseCompletedSetKey)?.exerciseId,
                                        nameOf = ::displayWorkoutExerciseName,
                                        suggestedKgForSide = { exercise, setIdx, side ->
                                            viewModel.getWeightSuggestionWithAutoRegulation(
                                                exercise,
                                                setIdx,
                                                uiState.exerciseTags[exercise.id],
                                                side = side,
                                            )?.suggestedWeight
                                        },
                                        activeStepKey = uiState.activeStepKey,
                                        resolvedLoad = viewModel::resolveDisplayedSetLoad,
                                    )
                                }
                                if (feedbackOnCard) {
                                    // El feedback de la última serie (LV6, B3, F4) en la tarjeta del descanso: el mismo borrador y el mismo
                                    // guardado que la pantalla completa; expandir vuelve a ella con lo ya elegido.
                                    val feedbackTarget = visibleExercises.getOrNull(uiState.postExerciseTargetIdx) ?: currentExercise
                                    val feedbackExercises = remember(feedbackTarget, visibleExercises) {
                                        buildFeedbackExercisesForTarget(feedbackTarget, visibleExercises)
                                    }
                                    WorkoutPostExerciseFeedbackCard(
                                        feedbackExercises = feedbackExercises,
                                        postExerciseFeedbackByExerciseId = uiState.postExerciseFeedbackByExerciseId,
                                        viewModel = viewModel,
                                        remainingSeconds = restTimerRemaining.coerceAtLeast(0),
                                        totalSeconds = restState?.totalRestSeconds() ?: 90,
                                        shape = restShape,
                                        clockActive = isActivePage,
                                        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                                        videoSlot = restVideoSlot,
                                    )
                                } else if (restOverrun != null && restState == null) {
                                    // «Descanso cumplido» (LV6, F6) en la tarjeta: el descanso ya se cerró, esto solo cambia lo que se ve.
                                    com.example.kpkn.screens.workout.components.RestOverrunCard(
                                        overrun = restOverrun,
                                        shape = restShape,
                                        nextSet = restNext,
                                        onStart = { viewModel.dismissRestOverrun() },
                                        onExtend = { viewModel.extendRestAfterOverrun() },
                                        onExpand = { viewModel.toggleRestMinimized() },
                                        clockActive = isActivePage,
                                        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                                        onExtendSeconds = { viewModel.extendRestAfterOverrun(it) },
                                        exerciseName = displayWorkoutExerciseName(restAnchorExercise),
                                    )
                                } else {
                                    val total = restState?.totalRestSeconds() ?: 90
                                    com.example.kpkn.screens.workout.components.RestLiveCard(
                                        remainingSeconds = restTimerRemaining.coerceAtLeast(0),
                                        totalSeconds = total,
                                        sessionAccentColor = sessionAccentColor,
                                        restState = restState,
                                        pendingRestSuggestion = uiState.pendingRestSuggestion,
                                        lastSetOutcome = uiState.lastSetOutcomeV2,
                                        lastCompletedSet = uiState.setJustLoggedKey?.let { uiState.completedSets[it] },
                                        onDecrease = { viewModel.addRestTime(-15) },
                                        onIncrease = { viewModel.addRestTime(15) },
                                        onSkip = { viewModel.stopRestTimer() },
                                        onUseAdaptive = { viewModel.resolvePendingRestSuggestion(useAdaptive = true) },
                                        onExpand = { viewModel.toggleRestMinimized() },
                                        isAdaptiveActive = isAdaptiveRestActive(restState, uiState.pendingRestSuggestion),
                                        skipExerciseLabel = skipExerciseLabel,
                                        onSkipExercise = onSkipExercise,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight()
                                            .then(
                                                if (uiState.isRestMinimized && isActivePage) {
                                                    Modifier.tourAnchor(TourAnchors.WORKOUT_DESCANSO)
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                        shape = restShape,
                                        nextSet = restNext,
                                        lastCompletedCustomUnit = restAnchorExercise.customUnit,
                                        clockActive = isActivePage,
                                        videoSlot = restVideoSlot,
                                        isPaused = restState?.pausedRemainingSeconds != null,
                                        onTogglePause = { viewModel.toggleRestPause() },
                                    )
                                }
                            }
                            LivePageType.NORMAL -> {
                                val targetExercise = visibleExercises.firstOrNull { it.id == pageSpec.exerciseId } ?: currentExercise
                                val targetIsUnilateral = targetExercise.isEffectivelyUnilateral()
                                val activeSetIndex = pageSpec.setIndex.coerceIn(0, (targetExercise.sets.size - 1).coerceAtLeast(0))
                                val activeSet = targetExercise.sets.getOrNull(activeSetIndex) ?: currentSetForUi
                                val cardSide = pageSpec.side ?: (if (targetIsUnilateral) activeSide else null)
                                val targetActiveTagId = uiState.activeTagsByExercise[targetExercise.id]?.firstOrNull()
                                val activeGhostSet = remember(
                                    isActivePage,
                                    targetExercise.id,
                                    activeSetIndex,
                                    cardSide,
                                    uiState.exerciseTags[targetExercise.id],
                                    targetActiveTagId,
                                    uiState.userCreatedTags,
                                    uiState.activeContextProfileByExerciseId,
                                    uiState.completedSets,
                                ) {
                                    if (!isActivePage) {
                                        null
                                    } else {
                                        viewModel.getGhostForSet(
                                            exerciseId = targetExercise.id,
                                            setIdx = activeSetIndex,
                                            exerciseDbId = targetExercise.exerciseDbId ?: targetExercise.exerciseId,
                                            activeTag = uiState.exerciseTags[targetExercise.id],
                                            side = cardSide,
                                            activeTagId = targetActiveTagId,
                                        )
                                    }
                                }
                                val activeWeightSuggestion = remember(
                                    isActivePage,
                                    targetExercise.id,
                                    activeSetIndex,
                                    uiState.exerciseTags[targetExercise.id],
                                    targetActiveTagId,
                                    uiState.userCreatedTags,
                                    uiState.loadSuggestions,
                                    uiState.completedSets,
                                    uiState.manualLoadOverrides,
                                    uiState.currentAutoRegulation,
                                    uiState.sleepQuality,
                                    cardSide,
                                    uiState.calibrationDecisions,
                                ) {
                                    if (!isActivePage) {
                                        null
                                    } else {
                                    val baseWeightSuggestion = viewModel.getWeightSuggestionWithAutoRegulation(
                                        targetExercise,
                                        activeSetIndex,
                                        activeTag = uiState.exerciseTags[targetExercise.id],
                                        side = cardSide,
                                    )
                                    val calibratedWorkingWeight = if (activeSetIndex == 0) {
                                        viewModel.getCalibratedWorkingWeight(
                                            exercise = targetExercise,
                                            baseWorkingWeightKg = baseWeightSuggestion?.suggestedWeight,
                                            activeTag = uiState.exerciseTags[targetExercise.id],
                                        )
                                    } else {
                                        null
                                    }
                                    baseWeightSuggestion?.let { suggestion ->
                                        calibratedWorkingWeight?.let { calibratedWeight ->
                                            suggestion.copy(
                                                suggestedWeight = calibratedWeight,
                                                reason = viewModel.getWarmupCalibrationNote(
                                                    exercise = targetExercise,
                                                    workingWeightAnchor = suggestion.suggestedWeight,
                                                ) ?: suggestion.reason,
                                            )
                                        } ?: suggestion
                                    }
                                    }
                                }
                                val sessionCompletedSet = uiState.completedSets[
                                    if (targetIsUnilateral) {
                                        when (cardSide) {
                                            "left" -> "${targetExercise.id}_${activeSetIndex}_L"
                                            "right" -> "${targetExercise.id}_${activeSetIndex}_R"
                                            else -> "${targetExercise.id}_${activeSetIndex}"
                                        }
                                    } else {
                                        "${targetExercise.id}_${activeSetIndex}"
                                    }
                                ]
                                if (targetExercise.isCardio) {
                                    val cardioPageActionIsCurrent = {
                                        viewModel.isCurrentCardioPageAction(targetExercise.id, activeSetIndex)
                                    }
                                    val targetCardioGpsKey = viewModel.cardioGpsSessionKey(targetExercise.id, activeSetIndex)
                                    val targetCardioGpsState = cardioGpsState.takeIf {
                                        it.sessionKey == targetCardioGpsKey
                                    }
                                    val cardioPageUiState = cardioSetUiStateForPage(
                                        exerciseId = targetExercise.id,
                                        setIndex = activeSetIndex,
                                        setId = targetExercise.sets.getOrNull(activeSetIndex)?.id,
                                        completedSets = uiState.completedSets,
                                        timerState = uiState.cardioTimerState,
                                    )
                                    val cardioDetails = cardioDetailsOrNull(targetExercise)
                                    if (cardioDetails != null) {
                                    key(cardioPageIdentity(targetExercise.id, activeSetIndex, targetExercise.sets.getOrNull(activeSetIndex)?.id)) {
                                    CardioTimerTickReader(viewModel) { tickRemaining, tickElapsed ->
                                    CardioLiveCard(
                                        details = cardioDetails,
                                        completedSet = cardioPageUiState.completedSet,
                                        accentColor = sessionAccentColor,
                                        countdownRemaining = cardioStartCountdownFor(
                                            targetExercise.id,
                                            activeSetIndex,
                                            targetExercise.sets.getOrNull(activeSetIndex)?.id,
                                        )?.remainingSeconds ?: 0,
                                        countdownRequestId = cardioStartCountdownFor(
                                            targetExercise.id,
                                            activeSetIndex,
                                            targetExercise.sets.getOrNull(activeSetIndex)?.id,
                                        )?.requestId,
                                        onRequestStart = { useGps ->
                                            if (cardioPageActionIsCurrent()) onRequestCardioStart(
                                                CardioStartTarget(
                                                    targetExercise.id,
                                                    activeSetIndex,
                                                    targetExercise.sets.getOrNull(activeSetIndex)?.id,
                                                    cardioDetails.requiresGps,
                                                    shouldStart = true,
                                                    useGps = useGps && cardioDetails.requiresGps,
                                                    executionStartedAtMs = uiState.startTimeMs,
                                                ),
                                            )
                                        },
                                        executionState = overlayCardioTimerTick(
                                            cardioPageUiState.timerState,
                                            tickRemaining,
                                            tickElapsed,
                                        ),
                                        liveHeartRateBpm = cardioHealthState.heartRateBpm.takeIf { cardioHealthState.exerciseId == targetExercise.id },
                                        onCountdownCue = { remaining -> viewModel.playCardioCountdownCue(targetExercise.id, activeSetIndex, remaining) },
                                        onStartTimer = {
                                            if (cardioPageActionIsCurrent()) {
                                                viewModel.startCardioTimer(
                                                    targetExercise.id,
                                                    cardioDetails.effectiveDurationSeconds(),
                                                    activeSetIndex,
                                                )
                                            }
                                        },
                                        onPauseTimer = { if (cardioPageActionIsCurrent()) viewModel.pauseCardioTimer(targetExercise.id, activeSetIndex) },
                                        onSkipBlock = { if (cardioPageActionIsCurrent()) viewModel.skipCardioBlock(targetExercise.id, activeSetIndex) },
                                        onRequestRecord = { duration, distance, heartRate ->
                                            if (cardioPageActionIsCurrent()) {
                                                viewModel.requestCardioRecord(targetExercise.id, duration, distance, heartRate, activeSetIndex)
                                            }
                                        },
                                        onCancelRecord = { if (cardioPageActionIsCurrent()) viewModel.cancelCardioRecord(targetExercise.id, activeSetIndex) },
                                        gpsState = targetCardioGpsState,
                                        onRequestGps = { if (cardioPageActionIsCurrent()) onRequestCardioGps(targetExercise.id, activeSetIndex) },
                                        onPauseGps = { if (cardioPageActionIsCurrent()) viewModel.pauseCardioGps(targetExercise.id, activeSetIndex) },
                                        onResumeGps = { if (cardioPageActionIsCurrent()) viewModel.resumeCardioGps(targetExercise.id, activeSetIndex) },
                                        exerciseName = displayWorkoutExerciseName(targetExercise),
                                        maxHeartRateBpm = (settings.userVitals.age ?: settings.age)?.takeIf { it in 10..100 }?.let { 220 - it },
                                        bodyWeightKg = viewModel.currentBodyWeight(),
                                        onSkipCountdown = { viewModel.skipCardioStartCountdown() },
                                        onLockedChanged = { if (targetExercise.id == currentExercise?.id) cardioLocked = it },
                                        onShowExerciseContextChanged = { if (targetExercise.id == currentExercise?.id) cardioShowContext = it },
                                        transitionIn = buildCardioTransitionIn(visibleExercises, targetExercise.id, uiState.completedSets.keys),
                                        transitionOut = buildCardioTransitionOut(visibleExercises, targetExercise.id, uiState, viewModel),
                                        onRecordWithRpe = { duration, distance, heartRate, rpe ->
                                            if (cardioPageActionIsCurrent()) {
                                                viewModel.recordCardioSetUsingGps(duration, distance, heartRate, targetExercise.id, activeSetIndex, executionRef(uiState, targetExercise, activeSetIndex, null), actualRpe = rpe)
                                            } else {
                                                false
                                            }
                                        },
                                        onRecord = { duration, distance, heartRate ->
                                            if (cardioPageActionIsCurrent()) {
                                                viewModel.recordCardioSetUsingGps(duration, distance, heartRate, targetExercise.id, activeSetIndex, executionRef(uiState, targetExercise, activeSetIndex, null))
                                            } else {
                                                false
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    }
                                    }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .tourAnchor(TourAnchors.WORKOUT_SERIE),
                                    ) {
                                        WorkoutSetInputOwner(targetExercise, activeSet.id, executionKey = executionRef(uiState, targetExercise, activeSetIndex, cardSide)) {
                                            val loadStepKey = com.example.kpkn.screens.workout.exerciseLoadIncrementKey(targetExercise)
                                            val activeTagToken = uiState.exerciseTags[targetExercise.id]
                                            val activeTagId = uiState.activeTagsByExercise[targetExercise.id]?.firstOrNull()
                                            val thisSessionPrev = if (isActivePage) {
                                                resolveThisSessionPreviousSet(
                                                    completedSets = uiState.completedSets,
                                                    exerciseId = targetExercise.id,
                                                    activeSetIndex = activeSetIndex,
                                                    cardSide = cardSide,
                                                    activeTagToken = activeTagToken,
                                                    activeTagId = activeTagId,
                                                )
                                            } else {
                                                null
                                            }
                                            val thisSessionWorkingWeight = if (!isActivePage) {
                                                null
                                            } else if (thisSessionPrev != null && !thisSessionPrev.set.isWarmup && thisSessionPrev.set.weight > 0.0) {
                                                thisSessionPrev.set.weight
                                            } else {
                                                resolveThisSessionPreviousSet(
                                                    completedSets = uiState.completedSets,
                                                    exerciseId = targetExercise.id,
                                                    activeSetIndex = activeSetIndex,
                                                    cardSide = cardSide,
                                                    activeTagToken = activeTagToken,
                                                    activeTagId = activeTagId,
                                                    includeWarmups = false,
                                                    requirePositiveWeight = true,
                                                )?.set?.weight
                                            }
                                            SetInputCardV2(
                                                equipmentInventory = settings.resolvedEquipmentInventory(),
                                                customLoadStepKg = settings.exerciseLoadIncrementsKg[loadStepKey]
                                                    ?: settings.exerciseLoadIncrementsKg[targetExercise.id],
                                                onCustomLoadStepChange = { step ->
                                                    viewModel.setExerciseLoadIncrementKg(loadStepKey, step)
                                                },
                                                defaultLoadStepKg = com.example.kpkn.domain.calculations.LoadRounding.defaultStepKg(settings),
                                                preferredInputDockMode = uiState.preferredInputDockMode,
                                                onPreferredInputDockModeChange = viewModel::setPreferredLiveInputDockMode,
                                                preferredIntensityMetric = settings.intensityMetric,
                                                exerciseEffortOverride = uiState.exerciseEffortMetricOverrides[targetExercise.id],
                                                onEffortMetricOverrideChange = { mode ->
                                                    viewModel.setExerciseEffortMetricOverride(targetExercise.id, mode)
                                                },
                                                unilateralImbalance = uiState.unilateralImbalance?.takeIf { it.exerciseId == targetExercise.id },
                                                onImbalanceSymbolClick = {
                                                    imbalanceBannerDismissedKey = null
                                                    imbalanceBannerReopenNonce++
                                                },
                                    exercise = targetExercise,
                                    setIndex = activeSetIndex,
                                    currentSet = activeSet,
                                    recordActionHolder = recordActionHolder,
                                    recordActionScopeOwner = recordActionScopeOwner,
                                    recordActionPageKey = recordActionPageKey,
                                    recordFabHolder = recordFabHolder,
                                    adaptActionHolder = adaptActionHolder,
                                    ghostSet = activeGhostSet,
                                    sessionCompletedSet = sessionCompletedSet,
                                    videoAnalysis = videoAnalysis[workoutSetKey(targetExercise.id, activeSetIndex, com.example.kpkn.data.media.WorkoutMediaSides.normalize(cardSide, targetExercise))],
                                    onVideoCorrect = { result ->
                                        viewModel.patchCompletedSet(
                                            workoutSetKey(targetExercise.id, activeSetIndex, com.example.kpkn.data.media.WorkoutMediaSides.normalize(cardSide, targetExercise)),
                                            completedVideoCorrectionPatch(result),
                                        )
                                    },
                                    onVideoMarkFailure = {
                                        viewModel.patchCompletedSet(
                                            workoutSetKey(targetExercise.id, activeSetIndex, com.example.kpkn.data.media.WorkoutMediaSides.normalize(cardSide, targetExercise)),
                                            CompletedSetPatch(reachedFailure = true),
                                        )
                                    },
                                    onOpenAnalysis = onOpenTechniqueAnalysis,
                                    weightSuggestion = activeWeightSuggestion,
                                    previousSessionFirstSetWeight = if (isActivePage) {
                                        viewModel.getPreviousSessionFirstSetWeight(
                                            exercise = targetExercise,
                                            activeTag = uiState.exerciseTags[targetExercise.id],
                                            activeTagId = targetActiveTagId,
                                        )
                                    } else {
                                        null
                                    },
                                    thisSessionPreviousWorkingWeight = thisSessionWorkingWeight,
                                    thisSessionPreviousSet = thisSessionPrev?.set,
                                    thisSessionPreviousSetLabel = thisSessionPrev?.label,
                                    activeTag = targetActiveTagId ?: uiState.exerciseTags[targetExercise.id],
                                    canInheritAuthoredLoad = viewModel.canInheritAuthoredLoadForActiveTag(
                                        targetExercise,
                                        uiState.exerciseTags[targetExercise.id],
                                    ),
                                    availableSubTags = run {
                                        val activeTagIds = uiState.activeTagsByExercise[targetExercise.id].orEmpty()
                                        viewModel.tagsForExercise(targetExercise.id)
                                            .filter { it.id in activeTagIds }
                                            .flatMap { it.subTags }
                                    },
                                    activeSubTagIds = run {
                                        val subTagSetKey = if (targetIsUnilateral && cardSide != null) {
                                            "${targetExercise.id}_${activeSetIndex}_${if (cardSide == "left" || cardSide.equals("L", ignoreCase = true)) "L" else "R"}"
                                        } else {
                                            "${targetExercise.id}_$activeSetIndex"
                                        }
                                        uiState.activeSubTagsBySetKey[subTagSetKey].orEmpty()
                                    },
                                    onToggleSubTag = { subTagId ->
                                        val subTagSetKey = if (targetIsUnilateral && cardSide != null) {
                                            "${targetExercise.id}_${activeSetIndex}_${if (cardSide == "left" || cardSide.equals("L", ignoreCase = true)) "L" else "R"}"
                                        } else {
                                            "${targetExercise.id}_$activeSetIndex"
                                        }
                                        viewModel.toggleSubTagForSet(subTagSetKey, subTagId)
                                    },
                                    sessionAccentColor = sessionAccentColor,
                                    persistedLoadModeBySet = uiState.persistedLoadModeBySet,
                                    persistedLoadModeByExercise = uiState.persistedLoadModeByExercise,
                                    amrapResultPanel = if (sessionCompletedSet?.performedPurpose()?.isAmrap == true) {
                                        { edit ->
                                            com.example.kpkn.screens.workout.components.LiveCalibrationResult(
                                                state = uiState, exercise = targetExercise, completed = sessionCompletedSet,
                                                record = viewModel.calibrationForSet(sessionCompletedSet),
                                                program = viewModel.amrapProgramPreview(targetExercise, activeSetIndex, sessionCompletedSet),
                                                onResolve = viewModel::resolveCalibrationDecision,
                                                onContinue = {
                                                    viewModel.nextSet(
                                                        stopRest = false,
                                                        expectedOriginExerciseId = targetExercise.id,
                                                        expandActiveRest = true,
                                                    )
                                                },
                                                onEdit = edit,
                                                restRemainingSeconds = restTimerRemaining.takeIf { uiState.isRestTimerRunning && uiState.isRestMinimized },
                                                onOpenRest = {
                                                    if (uiState.isRestTimerRunning && uiState.isRestMinimized) {
                                                        viewModel.toggleRestMinimized()
                                                    }
                                                },
                                            )
                                        }
                                    } else null,
                                    isActivePage = isActivePage,
                                    isSettledPage = isSettledPage,
                                    initialDraft = viewModel.getSetDraft(targetExercise.id, activeSetIndex, cardSide),
                                    onDraftChange = { draft, side ->
                                        viewModel.updateSetDraftFromExercise(targetExercise, activeSetIndex, side, draft)
                                    },
                                    activeSide = cardSide,
                                    sideLocked = targetIsUnilateral && cardSide != null,
                                    rmSuggestedWeight = rmSelectedWeight,
                                    onRmWeightConsumed = onRmWeightConsumed,
                                    onShowHistory = {
                                        viewModel.showHistoryForExercise(targetExercise)
                                    },
                                    onConfigureSet = { viewModel.showSeriesTypeSheet(targetExercise.id, activeSetIndex, activeSetIndex) },
                                    // «Registrar ROM» de «Detalle del registro»: el mismo dato que el interruptor del editor, para el resto de la sesión.
                                    onTrackRomChange = { on, toProgram -> viewModel.setExerciseTrackRom(targetExercise.id, on, toProgram) },
                                    onPlannedRomChange = { target, toProgram -> viewModel.setExerciseTrackRom(targetExercise.id, true, toProgram, plannedRom = target) },
                                    // «RONDA n · A1»: la letra del ejercicio dentro de su superserie (A1, A2…), en el orden de la sesión.
                                    supersetLabel = targetExercise.takeIf { it.isInSuperset() }?.let { member ->
                                        val group = member.supersetGroupRef?.takeIf { it.isNotBlank() } ?: member.supersetId
                                        val position = visibleExercises.filter {
                                            (it.supersetGroupRef?.takeIf { ref -> ref.isNotBlank() } ?: it.supersetId) == group
                                        }.indexOfFirst { it.id == member.id }
                                        if (position >= 0) "A${position + 1}" else null
                                    },
                                    onSetBodyWeight = { bw: Double -> viewModel.setCurrentBodyWeight(bw) },
                                    initialBodyWeight = viewModel.currentBodyWeight(),
                                    onExecutionError = { effort ->
                                        viewModel.launchWorkoutCommand {
                                            viewModel.recordSetV2(
                                                weight = 0.0,
                                                value = 0.0,
                                                intensity = null,
                                                advanced = SetAdvancedFeedback(
                                                    executionError = true,
                                                    failureReason = "execution_error",
                                                    isFailedSet = true,
                                                    rir = effort.rir,
                                                    reachedFailure = effort.reachedFailure,
                                                    actualIntensityMode = effort.actualIntensityMode,
                                                    actualIntensityValue = effort.actualIntensityValue,
                                                    intensityAdjusted = effort.intensityAdjusted,
                                                ),
                                                loadMode = resolvePersistedLoadModeForSet(
                                                    exerciseId = targetExercise.id,
                                                    setIdx = activeSetIndex,
                                                    tagId = targetActiveTagId ?: uiState.exerciseTags[targetExercise.id],
                                                    persistedLoadModeBySet = uiState.persistedLoadModeBySet,
                                                    persistedLoadModeByExercise = uiState.persistedLoadModeByExercise,
                                                ) ?: activeSet.loadModeV2,
                                                unitMode = activeSet.unitModeV2,
                                                bodyWeight = viewModel.currentBodyWeight(),
                                                side = cardSide,
                                                tagId = targetActiveTagId ?: uiState.exerciseTags[targetExercise.id],
                                                setupId = activeSet.setupId,
                                                machineBrand = activeSet.machineBrand,
                                                amrapOverride = false,
                                                setIdxOverride = activeSetIndex,
                                                expectedExerciseId = targetExercise.id,
                                                expectedSetIdx = activeSetIndex,
                                                expectedSide = cardSide,
                                                expectedSourceRef = executionRef(uiState, targetExercise, activeSetIndex, cardSide),
                                            )
                                        }
                                    },
                                    onRevertExecutionError = {
                                        viewModel.revertExecutionError(
                                            exerciseId = targetExercise.id,
                                            setIdx = activeSetIndex,
                                            side = cardSide,
                                        )
                                    },
                                    onRecordV2 = { loadMode: LoadModeV2, unitMode: UnitModeV2, weight: Double, value: Double, intensity: Double?, advanced: SetAdvancedFeedback, amrap: Boolean, bodyWeight: Double?, side: String?, onResult: (RecordSetResult) -> Unit ->
                                        val updateKey = if (side != null) {
                                            "${targetExercise.id}_${activeSetIndex}_${side.take(1).uppercase()}"
                                        } else {
                                            "${targetExercise.id}_$activeSetIndex"
                                        }
                                        val action: () -> Unit = {
                                            viewModel.launchWorkoutCommand {
                                                val result = viewModel.recordSetV2(
                                                    weight = weight,
                                                    value = value,
                                                    intensity = intensity,
                                                    advanced = advanced,
                                                    loadMode = loadMode,
                                                    unitMode = unitMode,
                                                    bodyWeight = bodyWeight,
                                                    side = side,
                                                    tagId = targetActiveTagId ?: uiState.exerciseTags[targetExercise.id],
                                                    setupId = activeSet.setupId,
                                                    machineBrand = activeSet.machineBrand,
                                                    amrapOverride = amrap,
                                                    setIdxOverride = activeSetIndex,
                                                    expectedExerciseId = targetExercise.id,
                                                    expectedSetIdx = activeSetIndex,
                                                    expectedSide = side ?: cardSide,
                                                    expectedSourceRef = executionRef(uiState, targetExercise, activeSetIndex, side ?: cardSide),
                                                    expectedActiveTagIds = uiState.activeTagsByExercise[targetExercise.id].orEmpty(),
                                                )
                                                onResult(result)
                                            }
                                            Unit
                                        }
                                        if (uiState.completedSets.containsKey(updateKey)) {
                                            pendingUpdateAction = action to {
                                                onResult(RecordSetResult.Rejected("Actualización cancelada."))
                                            }
                                        } else {
                                            action.invoke()
                                        }
                                    },
                                    mediaCapture = viewModel.mediaCapture,
                                    onRetryPendingCaptures = onRetryPendingCaptures,
                                    openMediaFace = isSettledPage && openMediaFaceExerciseId == targetExercise.id,
                                    onMediaFaceConsumed = { viewModel.mediaCapture.consumeOpenMediaFace() },
                                    panelRequest = seriesPanelRequest?.takeIf {
                                        isSettledPage && it.first == targetExercise.id && it.second == activeSetIndex
                                    }?.third,
                                    onPanelRequestConsumed = { seriesPanelRequest = null },
                                    sessionMilestones = uiState.sessionMilestones,
                                    lastHomologatedResultV3 = sessionCompletedSet?.homologatedResultV3
                                        ?: uiState.lastHomologatedResultV3?.takeIf {
                                            uiState.setJustLoggedKey?.startsWith("${targetExercise.id}_$activeSetIndex") == true
                                        },
                                    techniqueVideoSettings = settings.techniqueVideo,
                                    loadPopTrigger = relatorLoadPopTrigger,
                                    videoThumbBadges = videoThumbBadges,
                                    onRetryAnalysis = { viewModel.retryVideoAnalysis(it) },
                                        )
                                        }
                                    }
                                }
                            }
                        }
                        } // scrim
                        } // outer card Box
                        } // LivePagerCardFrame
                            } // peek graphicsLayer Box
                        } // HorizontalPager
                        } // pager and detailed series stepper
                    } // BoxWithConstraints
                    } // key(pagerScopeKey)
                    } // strength / prep pager (non-cardio)
                } else {
                    SideEffect { liveSetStepperHolder.snapshot = null }
                }
            }
            }
                    } // Column(padding horizontal) exercise stage
                    } // pager slot column
                } // CompositionLocalProvider
            } // BoxWithConstraints body
        } // header + body Column

    // ── Opciones de la serie (LV11, A1): pulsación larga en un paso de la serie ───────────────────────────────────────────────
    uiState.seriesTypeTarget?.let { target ->
        val ex = visibleExercises.firstOrNull { it.id == target.exerciseId } ?: currentExercise
        if (ex != null) {
            com.example.kpkn.screens.workout.components.SeriesOptionsSheet(
                exercise = ex,
                target = target,
                completedSets = uiState.completedSets,
                omittedSetKeys = uiState.omittedSetKeys,
                setDraftKeys = uiState.setDrafts.keys,
                manualLoadKeys = uiState.manualLoadOverrides.keys,
                bottomClearance = dockBottomClearance,
                onDismiss = { viewModel.hideSeriesTypeSheet() },
                onApply = { t, technique ->
                    viewModel.updatePlannedSeriesTechnique(
                        exerciseId = t.exerciseId,
                        fromIdx = t.fromSetIdx,
                        toIdx = t.toSetIdx,
                        technique = technique,
                        selectedIndices = t.selectedSetIndices,
                    )
                    viewModel.hideSeriesTypeSheet()
                },
                onEdit = { onEditExerciseAtSet(ex.id, target.fromSetIdx) },
                onAdvanced = { seriesPanelRequest = Triple(ex.id, target.fromSetIdx, "advanced") },
                onDetails = { seriesPanelRequest = Triple(ex.id, target.fromSetIdx, "details") },
                onAddSet = { viewModel.addSetToCurrentExercise(ex.id) },
                onSkipSet = { setIndex -> viewModel.omitSet(ex.id, setIndex) },
                onDeleteSet = { setIndex -> viewModel.removeSetFromExercise(ex.id, setIndex) },
            )
        }
    }
    if (uiState.showShortenSessionSheet) {
        // «Acortar sesión»: objetivo en píldoras y una línea por cambio que se puede excluir (la propuesta la calcula el ViewModel).
        com.example.kpkn.screens.workout.components.ShortenSessionSheet(
            preview = uiState.ultraFastPreview,
            applyEnabled = uiState.recordingSetKey == null,
            onGoal = viewModel::setShortenSessionGoal,
            onToggleItem = viewModel::toggleShortenSessionItem,
            onApply = { viewModel.applyUltraFast() },
            onQuickRecord = viewModel::openQuickRecording,
            onDismiss = viewModel::hideShortenSessionSheet,
        )
    }
    if (uiState.showUltraFastSheet) {
        val quickExercise = currentExercise
        if (quickExercise == null || isWarmupActive || isMobilityActive) {
            com.example.kpkn.screens.workout.components.LiveSheet(title = "Registro rápido", onDismiss = viewModel::hideUltraFastSheet,
                tag = "live-quick-blocked", footer = { close -> com.example.kpkn.screens.workout.components.LiveSheetPrimary("Volver a la sesión", close) }) {
                com.example.kpkn.screens.workout.components.LiveSheetSubtitle("Termina la preparación en su tarjeta antes de registrar la serie de trabajo.")
            }
        } else {
            val quickSetIndex = uiState.currentSetIdx
            val quickSet = quickExercise.sets.getOrNull(quickSetIndex)
            key(quickExercise.id, quickSetIndex, activeSide) {
                var quickBusy by remember { mutableStateOf(false) }
                var quickError by remember { mutableStateOf<String?>(null) }
                com.example.kpkn.screens.workout.components.UltraFastRecordSheet(
                    exercise = quickExercise,
                    completedSets = uiState.completedSets,
                    currentSetIndex = quickSetIndex,
                    busy = quickBusy,
                    error = quickError,
                    onTechnique = { technique ->
                        if (!quickBusy) {
                            viewModel.setQuickRecordingTechnique(quickExercise.id, quickSetIndex, technique)
                        }
                    },
                    onRecord = record@{ weight, reps, rir ->
                        if (quickBusy || quickSet == null || rir == null) return@record
                        quickBusy = true
                        quickError = null
                        viewModel.launchWorkoutCommand {
                            try {
                                val result = viewModel.recordSetV2(
                                    weight = weight, value = reps.toDouble(), intensity = rir.toDouble(),
                                    advanced = SetAdvancedFeedback(
                                        rir = rir, reachedFailure = rir == 0, actualIntensityMode = IntensityMode.RIR,
                                        actualIntensityValue = rir.toDouble(), intensityAdjusted = true,
                                    ),
                                    loadMode = resolvePersistedLoadModeForSet(
                                        exerciseId = quickExercise.id, setIdx = quickSetIndex,
                                        tagId = uiState.exerciseTags[quickExercise.id],
                                        persistedLoadModeBySet = uiState.persistedLoadModeBySet,
                                        persistedLoadModeByExercise = uiState.persistedLoadModeByExercise,
                                    ) ?: quickSet.loadModeV2,
                                    unitMode = quickSet.unitModeV2 ?: UnitModeV2.REPS,
                                    bodyWeight = viewModel.currentBodyWeight(), side = activeSide,
                                    tagId = uiState.exerciseTags[quickExercise.id], setupId = quickSet.setupId,
                                    machineBrand = quickSet.machineBrand,
                                    setIdxOverride = quickSetIndex, expectedExerciseId = quickExercise.id,
                                    expectedSetIdx = quickSetIndex, expectedSide = activeSide,
                                    expectedSourceRef = executionRef(uiState, quickExercise, quickSetIndex, activeSide),
                                )
                                // The recorder closes this sheet at durable publication.
                                // A late return must not close a newly reopened quick form.
                                if (!result.succeeded) quickError = when (result) {
                                    is RecordSetResult.Rejected -> result.reason
                                    else -> "No se pudo guardar la serie. Tus valores siguen aquí; vuelve a intentar."
                                }
                            } finally { quickBusy = false }
                        }
                    },
                    onDismiss = { if (!quickBusy) viewModel.hideUltraFastSheet() },
                )
            }
        }
    }

    val saveFailureRetry by viewModel.saveFailureRetry.collectAsStateWithLifecycle()
    saveFailureRetry?.let { retry ->
        com.example.kpkn.screens.workout.components.LiveAlert(
            title = "No se pudo guardar",
            text = "Tu borrador sigue disponible. Reintenta cuando quieras.",
            primaryLabel = "Reintentar",
            onPrimary = retry,
            secondaryLabel = "Volver al registro",
            onSecondary = { viewModel.dismissSaveFailure() },
            onDismiss = { viewModel.dismissSaveFailure() },
            icon = com.example.kpkn.ui.components.icons.KpknLineIcons.Repeat,
            tag = "live-save-failed",
        )
    }
    pendingUpdateAction?.let { pending ->
        com.example.kpkn.screens.workout.components.LiveAlert(
            title = "Actualizar serie",
            text = "Esta serie ya estaba registrada. ¿Quieres actualizarla?",
            primaryLabel = "Actualizar",
            onPrimary = {
                val action = pendingUpdateAction?.first
                pendingUpdateAction = null
                action?.invoke()
            },
            secondaryLabel = "Cancelar",
            onSecondary = {
                pendingUpdateAction = null
                pending.second()
            },
            onDismiss = {
                pendingUpdateAction = null
                pending.second()
            },
            icon = com.example.kpkn.ui.components.icons.KpknLineIcons.Repeat,
        )
    }

        if (!showingPostExerciseCard) {
            val activeImbalance = uiState.unilateralImbalance?.takeIf { currentExercise?.id == it.exerciseId }
            val fallbackNotice = if (activeImbalance == null) imbalanceNoticeText(uiState.imbalanceNotice) else null
            val bannerTitle = activeImbalance?.bannerTitle ?: fallbackNotice?.let { "Desbalance unilateral" }
            val bannerSubtitle = activeImbalance?.bannerSubtitle ?: fallbackNotice
            val bannerKey = activeImbalance?.let {
                "${it.exerciseId}:${it.laggingSide}:${it.source}:${it.bannerSubtitle}"
            } ?: fallbackNotice

            LaunchedEffect(bannerKey, imbalanceBannerReopenNonce) {
                imbalanceBannerDismissedKey = null
                if (bannerKey != null) {
                    delay(6_000L)
                    imbalanceBannerDismissedKey = bannerKey
                }
            }

            if (bannerTitle != null && bannerSubtitle != null && imbalanceBannerDismissedKey != bannerKey) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, top = 8.dp)
                        .zIndex(8f)
                        .fillMaxWidth()
                        .testTag("unilateral-imbalance-banner"),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF01C1B19),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x70F49A6E)),
                    tonalElevation = 6.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0x26F49A6E)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFFF49A6E),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = bannerTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFF2EEE6),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                            Text(
                                text = bannerSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB5B1AC),
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { imbalanceBannerDismissedKey = bannerKey },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar aviso de desbalance",
                                tint = Color(0xFF9C9892),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}


internal enum class LivePageType { CARDIO, NORMAL, WARMUP, MOBILITY, REST }

internal data class WorkoutSetSwipePage(
    val type: LivePageType,
    val setIndex: Int,
    val side: String? = null,
    val exerciseId: String? = null,
    val warmupSetId: String? = null,
    val mobilityId: String? = null,
    val stepKey: String? = null,
)



internal fun Exercise.expectedSidesForSet(setIndex: Int): List<String> {
    return WorkoutStepRules.workingSidesForSet(this, setIndex)
}

internal fun Exercise.completionKeysForSet(setIndex: Int): List<String> {
    if (setIndex !in sets.indices) return emptyList()
    if (!isEffectivelyUnilateral()) return listOf("${id}_$setIndex")

    val set = sets[setIndex]
    val hasLeftOnly = set.leftTarget != null && set.rightTarget == null
    val hasRightOnly = set.rightTarget != null && set.leftTarget == null
    return when {
        hasLeftOnly -> listOf("${id}_${setIndex}_L")
        hasRightOnly -> listOf("${id}_${setIndex}_R")
        else -> listOf("${id}_${setIndex}_L", "${id}_${setIndex}_R")
    }
}

/** Sube el contenido [px] para que pase por debajo de la cabecera (que va encima con zIndex) sin cambiar el sitio que ocupa. */
private fun Modifier.extendUnderHeader(px: Int): Modifier = layout { measurable, constraints ->
    val extra = px.coerceAtLeast(0)
    val placeable = measurable.measure(
        constraints.copy(
            minHeight = constraints.minHeight + extra,
            maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + extra else constraints.maxHeight,
        ),
    )
    layout(placeable.width, (placeable.height - extra).coerceAtLeast(0)) { placeable.place(0, -extra) }
}

private fun Modifier.livePagerFullBleed(horizontalInset: Dp): Modifier =
    layout { measurable, constraints ->
        val extra = (horizontalInset * 2).roundToPx()
        val childMaxWidth = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth + extra).coerceAtLeast(0)
        } else {
            constraints.maxWidth
        }
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = childMaxWidth,
                maxWidth = childMaxWidth,
            ),
        )
        layout(width = constraints.maxWidth, height = placeable.height) {
            placeable.placeRelative(x = -extra / 2, y = 0)
        }
    }

@Composable
private fun CardioSetSelectorPills(
    setIndices: List<Int>,
    selectedSetIndex: Int,
    isSetCompleted: (Int) -> Boolean,
    onSelectSet: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        setIndices.forEach { setIndex ->
            val selected = setIndex == selectedSetIndex
            val completed = isSetCompleted(setIndex)
            val bg = if (selected) Color(0xFFF2EEE6) else Color(0x0DFFFFFF)
            val fg = when {
                selected -> Color(0xFF111111)
                completed -> Color(0xFF43D18C)
                else -> Color(0xB8F2EEE6)
            }
            Box(
                Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).background(bg)
                    .clickable(role = androidx.compose.ui.semantics.Role.Tab) { onSelectSet(setIndex) }
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Serie ${setIndex + 1}" + if (completed) " · Registrada" else "",
                    style = androidx.compose.ui.text.TextStyle(fontFamily = com.example.kpkn.screens.onboarding.design.WizardFonts.body, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun buildCardioTransitionIn(
    visibleExercises: List<Exercise>,
    exerciseId: String,
    completedSets: Set<String>,
): CardioTransitionInfo? {
    val position = visibleExercises.indexOfFirst { it.id == exerciseId }.takeIf { it > 0 } ?: return null
    val strength = visibleExercises.take(position).filter { cardioDetailsOrNull(it) == null }
    if (strength.isEmpty()) return null
    val doneSets = strength.sumOf { ex -> ex.sets.indices.count { i -> ex.completionKeysForSet(i).any { it in completedSets } } }
    return CardioTransitionInfo("Terminaste la fuerza: ${strength.size} ${if (strength.size == 1) "ejercicio" else "ejercicios"} y $doneSets ${if (doneSets == 1) "serie" else "series"}.")
}

private fun buildCardioTransitionOut(
    visibleExercises: List<Exercise>,
    exerciseId: String,
    uiState: WorkoutUiState,
    viewModel: WorkoutViewModel,
): CardioTransitionOutInfo? {
    val position = visibleExercises.indexOfFirst { it.id == exerciseId }.takeIf { it >= 0 } ?: return null
    val nextIdx = (position + 1 until visibleExercises.size).firstOrNull { cardioDetailsOrNull(visibleExercises[it]) == null }
        ?: return null
    val next = visibleExercises[nextIdx]
    val first = next.sets.firstOrNull()
    val firstKg = first?.weight?.takeIf { it > 0.0 }
    val firstReps = first?.targetReps ?: first?.targetRepsRange?.max
    val ghost = viewModel.getGhostForSet(
        exerciseId = next.id,
        setIdx = 0,
        exerciseDbId = next.exerciseDbId ?: next.exerciseId,
        activeTag = uiState.exerciseTags[next.id],
        activeTagId = uiState.activeTagsByExercise[next.id]?.firstOrNull(),
    )
    return CardioTransitionOutInfo(
        exerciseName = displayWorkoutExerciseName(next),
        meta = listOfNotNull(
            "${next.sets.size} ${if (next.sets.size == 1) "serie" else "series"}",
            next.restTime?.takeIf { it > 0 }?.let { "descanso ${com.example.kpkn.ui.design.KpknSetFormat.rest(it)}" },
        ).joinToString(" · "),
        firstSet = when {
            firstKg != null && firstReps != null -> "${formatDecimal(firstKg)} kg × $firstReps"
            firstReps != null -> "× $firstReps"
            else -> null
        },
        planEffort = first?.targetRIR?.let { "RIR $it · plan" } ?: first?.targetRPE?.let { "RPE ${formatDecimal(it)} · plan" },
        lastTime = ghost?.takeIf { it.reps > 0 }?.let { g ->
            (if (g.weight > 0.0) "${formatDecimal(g.weight)} × ${g.reps}" else "× ${g.reps}") +
                (g.rir?.let { " · RIR $it" } ?: g.rpe?.let { " · RPE ${formatDecimal(it)}" } ?: "")
        },
        chips = next.warmupSets.indices.map { "A${it + 1}" } + next.sets.indices.map { "${it + 1}" },
        footnote = next.warmupSets.firstOrNull()?.let { w ->
            firstKg?.let { kg -> "Aproximación A1 · ${formatDecimal(kg * w.percentageOfWorkingWeight / 100.0)} kg × ${w.targetReps} antes de la primera serie" }
        },
        onContinue = { viewModel.selectExercise(nextIdx) },
    )
}
