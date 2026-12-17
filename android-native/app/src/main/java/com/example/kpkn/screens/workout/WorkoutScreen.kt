package com.example.kpkn.screens.workout

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.graphics.toColorInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.kpkn.data.models.SessionBackground
import com.example.kpkn.data.models.SessionBackgroundType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kpkn.data.exercises.exerciseCatalogSnapshot
import com.example.kpkn.data.exercises.catalogExerciseIndex
import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.resolveUnitModeV2
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSetupDetails
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.data.models.InvolvedMuscle
import com.example.kpkn.data.models.HistoryColorV2
import com.example.kpkn.data.models.DiscomfortCatalogEntry
import com.example.kpkn.data.models.DiscomfortSection
import com.example.kpkn.data.models.DISCOMFORT_CATALOG
import com.example.kpkn.data.models.HomologatedPerformanceResult
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.DISCOMFORT_CATALOG_BY_ID
import com.example.kpkn.data.models.MobilityExercise
import com.example.kpkn.data.models.MobilityExerciseCatalog
import com.example.kpkn.data.models.SetOutcomeV2
import com.example.kpkn.data.models.isCardio
import com.example.kpkn.data.models.MuscleRole
import com.example.kpkn.data.models.ReplacementPersistenceScopeV2
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SupersetGroup
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.TrainingMode
import com.example.kpkn.data.models.UnilateralTarget
import com.example.kpkn.data.models.UnilateralSideOrder
import com.example.kpkn.data.models.isInSuperset
import com.example.kpkn.data.models.isEffectivelyUnilateral
import com.example.kpkn.data.models.effectiveSupersetGroupFor
import com.example.kpkn.data.models.supersetGroupRefOrLegacyId
import com.example.kpkn.data.models.WeekVariant
import com.example.kpkn.data.models.SessionPart
import com.example.kpkn.data.models.WorkoutContextProfile
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.data.models.WorkoutSubTag
import com.example.kpkn.data.models.SubTagCategory
import com.example.kpkn.data.models.WorkoutHeaderWidgets
import com.example.kpkn.screens.workout.ExerciseHistoryEntry
import com.example.kpkn.data.models.PostExerciseFeedback
import com.example.kpkn.data.models.unresolvedDiscomfortIdsFrom
import com.example.kpkn.domain.exercises.exerciseDisplayParts
import com.example.kpkn.domain.exercises.ExerciseMuscleResolver
import com.example.kpkn.domain.workout.SupersetRules
import com.example.kpkn.domain.workout.expectedSideNamesForSetIndex
import com.example.kpkn.screens.sessioneditor.CompactModeSelector
import com.example.kpkn.screens.sessioneditor.ExerciseSetsCarousel
import com.example.kpkn.screens.sessioneditor.SideOrderChip
import com.example.kpkn.screens.sessioneditor.UnilateralModeSelector
import com.example.kpkn.screens.sessioneditor.toggledBilateralUnilateral
import com.example.kpkn.services.workout.PermissionGuideHelper
import com.example.kpkn.services.workout.TechniqueCaptureVoiceLink
import com.example.kpkn.services.workout.WorkoutRestAlertManager
import com.example.kpkn.services.workout.WorkoutVoicePermissionHelper
import com.example.kpkn.services.workout.WorkoutVoiceDiagnosticLogger
import com.example.kpkn.services.cardio.CardioGpsTracker
import com.example.kpkn.ui.components.KpknSnackbar
import com.example.kpkn.ui.components.SnackbarType
import com.example.kpkn.ui.components.showKpknSnackbar
import com.example.kpkn.screens.workout.components.SetInputCardV2
import com.example.kpkn.screens.workout.components.VoiceCaptureModeDialog
import com.example.kpkn.screens.workout.components.VoiceConversationSurface
import com.example.kpkn.screens.workout.components.LiveUndoPillHost
import com.example.kpkn.screens.workout.components.WorkoutRoadmapBar
import com.example.kpkn.screens.workout.components.cockpitVerticalGesture
import com.example.kpkn.screens.workout.components.WorkoutSessionAlbumSheet
import com.example.kpkn.screens.workout.components.SessionPhotoCaptureActions
import com.example.kpkn.screens.workout.components.WorkoutUiTokens
import com.example.kpkn.ui.components.kpknGlassOrFallback
import com.example.kpkn.ui.adapt.LocalViewportAdapt
import com.example.kpkn.screens.workout.components.RoadmapMode
import com.example.kpkn.screens.workout.components.RoadmapPendingAction
import com.example.kpkn.screens.workout.components.RestTimerOverlay
import com.example.kpkn.screens.workout.components.RestTimerPill
import com.example.kpkn.screens.workout.components.VolumeAdvanceModal
import com.example.kpkn.ui.components.LocalKpknOverlayHost
import com.example.kpkn.ui.tour.TourAnchorScroller
import com.example.kpkn.ui.tour.TourAnchors
import com.example.kpkn.ui.tour.TourIds
import com.example.kpkn.ui.tour.TourScripts
import com.example.kpkn.ui.tour.tourAnchor
import com.example.kpkn.screens.workout.components.WorkoutRecordFab
import com.example.kpkn.screens.workout.components.MinimalMuscleSlider
import com.example.kpkn.data.models.discomfortLabel
import com.example.kpkn.data.models.DropSetData
import com.example.kpkn.data.models.RestPauseData
import kotlinx.coroutines.launch
import java.util.Locale
import com.example.kpkn.data.models.DailyWellbeingLog
import com.example.kpkn.data.models.Gender
import java.time.LocalDate
import java.util.UUID
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlin.math.roundToInt
import com.example.kpkn.screens.sessioneditor.components.ExercisePickerSheet
import com.example.kpkn.screens.sessioneditor.CatalogLaunchOrigin
import com.example.kpkn.screens.sessioneditor.CatalogCommitAction
import com.example.kpkn.screens.sessioneditor.CatalogLaunchRequest
import com.example.kpkn.screens.sessioneditor.CatalogResult
import com.example.kpkn.ui.components.KpknAlertDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    programId: String,
    sessionId: String,
    onBack: () -> Unit,
    onComplete: () -> Unit = onBack,
    onSessionEndedDurable: () -> Unit = {},
    onNavigateToWikiLab: (String) -> Unit = {},
    onOpenCatalog: ((CatalogLaunchRequest) -> Unit)? = null,
    catalogResult: CatalogResult? = null,
    onCatalogResultConsumed: () -> Unit = {},
    onOpenExistingWorkout: (programId: String, sessionId: String) -> Unit = { _, _ -> },
    onOpenTechniqueAnalysis: (String) -> Unit = {},
    reviewedAnalysisResult: com.example.kpkn.screens.technique.analysis.ReviewedAnalysisDelivery? = null,
    onReviewedAnalysisConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    DisposableEffect(programId, sessionId) {
        val repairBenchmarkIoWindow = RepairBenchmarkTrace.beginUiIoWindow("workout")
        onDispose { RepairBenchmarkTrace.endUiIoWindow(repairBenchmarkIoWindow) }
    }
    val restAlertManager = remember(context) { WorkoutRestAlertManager(context) }
    val viewModel: WorkoutViewModel = viewModel(
        factory = WorkoutViewModel.factory(
            appContext = context,
            programId = programId,
            sessionId = sessionId,
            restAlertManager = restAlertManager,
        )
    )
    val voicePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { grants ->
            val micOk = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED ||
                grants[Manifest.permission.RECORD_AUDIO] == true
            if (micOk) {
                viewModel.requestVoiceCaptureModeChoice()
            } else {
                viewModel.showWorkoutToast(com.example.kpkn.services.workout.WorkoutVoiceModelFailedPolicy.MIC_PERMISSION_MESSAGE)
            }
        }
    )
    val pendingCardioGpsTarget = remember { mutableStateOf<Pair<String, Int>?>(null) }
    var pendingCardioStartTarget by remember { mutableStateOf<CardioStartTarget?>(null) }
    var pendingCardioStartPermissionTarget by remember { mutableStateOf<CardioStartTarget?>(null) }
    val gpsPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { grants ->
            val locationOk = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED ||
                grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            val target = pendingCardioGpsTarget.value
            pendingCardioGpsTarget.value = null
            val startTarget = pendingCardioStartPermissionTarget
            pendingCardioStartPermissionTarget = null
            if (startTarget != null && viewModel.isCurrentCardioStartTarget(startTarget)) {
                if (locationOk) viewModel.startCardioCountdown(startTarget.exerciseId, startTarget.setIndex, useGps = true, expectedSetId = startTarget.setId)
                else viewModel.cardioGpsPermissionDenied(startTarget.exerciseId, startTarget.setIndex)
            } else if (target != null && viewModel.isCurrentCardioPageAction(target.first, target.second)) {
                if (locationOk) viewModel.startCardioGps(target.first, target.second)
                else viewModel.cardioGpsPermissionDenied(target.first, target.second)
            }
        },
    )
    val voiceDiagnosticExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
        onResult = viewModel::completeVoiceDiagnosticExport,
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val voiceHistory by viewModel.voiceHistory.collectAsStateWithLifecycle()
    val voiceCommands by viewModel.voiceCommands.collectAsStateWithLifecycle()
    val voiceHistoryNotice by viewModel.voiceHistoryNotice.collectAsStateWithLifecycle()
    val sessionMedia by viewModel.mediaCapture.sessionMedia.collectAsStateWithLifecycle()
    val mediaCaptureError by viewModel.mediaCapture.captureError.collectAsStateWithLifecycle()
    val showSessionAlbumSheet by viewModel.mediaCapture.showSessionAlbumSheet.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.wasCancelled) {
        if (uiState.wasCancelled) {
            onSessionEndedDurable()
            onBack()
        }
    }
    LaunchedEffect(
        uiState.finishSessionSaved,
        uiState.isComplete,
        uiState.logAlreadyWrittenId,
        uiState.showVolumeAdvanceModal,
    ) {
        val ended = uiState.finishSessionSaved ||
            uiState.isComplete ||
            (!uiState.logAlreadyWrittenId.isNullOrBlank() && !uiState.showVolumeAdvanceModal)
        if (ended) onSessionEndedDurable()
    }
    LaunchedEffect(reviewedAnalysisResult) {
        val result = reviewedAnalysisResult ?: return@LaunchedEffect
        viewModel.applyReviewedAnalysis(result)
        onReviewedAnalysisConsumed()
    }
    LaunchedEffect(uiState.session?.id, uiState.startTimeMs) {
        viewModel.syncLegacySessionPhotosIntoMedia()
    }
    val onToggleVoice: () -> Unit = {
        if (uiState.voiceSessionEnabled) {
            viewModel.toggleVoiceSession()
        } else {
            val needed = WorkoutVoicePermissionHelper
                .permissionsToRequestForVoiceEnable(
                    context = context,
                    includeNotifications = true,
                )
            if (needed.isEmpty()) {
                viewModel.requestVoiceCaptureModeChoice()
            } else {
                voicePermissionsLauncher.launch(needed)
            }
        }
    }
    // El grabador de técnica no duplica el control de voz: pide el mismo flujo
    // de permisos y selector que el botón del header.
    val latestToggleVoice by rememberUpdatedState(onToggleVoice)
    LaunchedEffect(Unit) {
        TechniqueCaptureVoiceLink.voiceToggleRequests.collect { latestToggleVoice() }
    }
    LaunchedEffect(uiState.voiceSessionEnabled) {
        TechniqueCaptureVoiceLink.setVoiceEnabled(uiState.voiceSessionEnabled)
    }
    DisposableEffect(Unit) {
        onDispose {
            TechniqueCaptureVoiceLink.setVoiceEnabled(false)
            TechniqueCaptureVoiceLink.clearGuideSpeech()
        }
    }
    val allUserTags by viewModel.allUserTags.collectAsStateWithLifecycle()
    val session = uiState.session
    val restTimerRemaining by viewModel.restTimerRemaining.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    var showExitDialog by rememberSaveable { mutableStateOf(false) }
    var liveSessionDestination by rememberSaveable(programId, sessionId) { mutableStateOf<LiveSessionDestination?>(null) }
    var showVoiceConversation by rememberSaveable(programId, sessionId) { mutableStateOf(false) }
    LaunchedEffect(uiState.session?.id, uiState.startTimeMs) {
        if (uiState.session != null) viewModel.observeVoiceHistory()
    }
    LaunchedEffect(voiceHistoryNotice) {
        if (voiceHistoryNotice != null) {
            kotlinx.coroutines.delay(2500)
            viewModel.consumeVoiceHistoryNotice()
        }
    }
    var sessionTimeRequest by remember { mutableIntStateOf(0) }
    var storyFromHeader by rememberSaveable { mutableStateOf(false) }
    var headerStoryOptions by rememberSaveable(stateSaver = storyOptionsSaver) { mutableStateOf(WorkoutStoryOptions()) }
    // El roadmap mide 132 dp (B) en ventanas de 820 dp de alto o más y 112 dp (A) en las demás.
    val dockBottomClearance = liveSessionLineHeight() + 8.dp

    // ─── Readiness sheet state ─────────────────────────────────────────────────
    val overlayHazeState = remember { HazeState() }
    var readinessSheetDismissed by rememberSaveable(programId, sessionId, uiState.startTimeMs) {
        mutableStateOf(true)
    }
    val showReadinessSheet = uiState.automaticReadinessPending || !readinessSheetDismissed
    // Lo que quedó pendiente al cerrar una capa por accidente (LV4, 15): el estado previo sin responder y el resumen final sin guardar.
    // Mientras estén pendientes, la fila del asa del cockpit enseña la píldora que los vuelve a abrir.
    val readinessPending = false // Optional preparation has no unanswered calibration gate.
    val finishPending = uiState.finishClosedPending && !uiState.showFinishSheet
    val structureSheets = rememberWorkoutStructureSheetsState()
    var pendingCatalogRequest by remember { mutableStateOf<CatalogLaunchRequest?>(null) }
    val hasContextTabOpen = structureSheets.selectedExerciseContextTab != null
    val hasChildBackOverlay =
        uiState.showVolumeAdvanceModal ||
            uiState.showFinishSheet ||
            uiState.showHistorySheet ||
            structureSheets.hasOpenDrawer()



    val settings by com.example.kpkn.data.repository.ProgramRepository.getInstance().settings.collectAsStateWithLifecycle()
    // La preferencia sigue siendo global, pero una sesión exclusivamente de cardio necesita su preparación dedicada.
    // La vista efectiva no escribe de vuelta sobre Settings.liveSessionView.
    var temporaryLiveSessionView by remember(programId, sessionId, uiState.startTimeMs) {
        mutableStateOf<LiveSessionView?>(null)
    }
    val liveSessionView = temporaryLiveSessionView ?: effectiveLiveSessionView(session, settings.liveSessionView)
    LaunchedEffect(liveSessionView, pendingCardioStartTarget, uiState.startTimeMs) {
        val target = pendingCardioStartTarget ?: return@LaunchedEffect
        if (!viewModel.isCurrentCardioStartTarget(target)) {
            pendingCardioStartTarget = null
            temporaryLiveSessionView = null
            return@LaunchedEffect
        }
        if (liveSessionView != LiveSessionView.CARDS) return@LaunchedEffect
        if (pendingCardioStartPermissionTarget != null) return@LaunchedEffect
        pendingCardioStartTarget = null
        if (!target.shouldStart) return@LaunchedEffect
        if (target.useGps && !CardioGpsTracker.hasLocationPermission(context)) {
            pendingCardioStartPermissionTarget = target
            gpsPermissionsLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        } else {
            viewModel.startCardioCountdown(target.exerciseId, target.setIndex, useGps = target.useGps, expectedSetId = target.setId)
        }
    }
    val allPrograms by com.example.kpkn.data.repository.ProgramRepository.getInstance().programs.collectAsStateWithLifecycle()
    val activeProgram = remember(allPrograms, programId) { allPrograms.firstOrNull { it.id == programId } }
    LaunchedEffect(settings.exerciseNicknames) {
        com.example.kpkn.domain.exercises.ExerciseNicknameResolver.nicknames = settings.exerciseNicknames
    }

    LaunchedEffect(uiState.pendingVoiceDiagnosticExportName) {
        uiState.pendingVoiceDiagnosticExportName?.let(voiceDiagnosticExportLauncher::launch)
    }

    // Navigation waits until the user saves or cancels the voice diagnostic export.
    LaunchedEffect(uiState.isComplete, uiState.pendingVoiceDiagnosticExportName) {
        if (uiState.isComplete && uiState.pendingVoiceDiagnosticExportName == null) {
            RepairBenchmarkTrace.workoutExitNavigationCommitted()
            onComplete()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.onVoiceHostPaused()
                    viewModel.flushOngoingForBackground()
                    viewModel.notifyHostBackgrounded()
                }
                Lifecycle.Event.ON_STOP -> viewModel.flushOngoingForBackground()
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.onVoiceHostResumed()
                    viewModel.resumeHostTimers()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (session == null) {
        // Sin pantalla de carga (pedido del usuario, 29-oct): mientras la sesión se abre se pinta el armazón de la sesión en vivo, con el
        // mismo fondo, sin giro, sin texto y sin botón; si la apertura falla, un error honesto con salida.
        WorkoutOpeningFrame(
            failed = uiState.sessionLoadFailed,
            onBack = onBack,
            onRetry = viewModel::retryLoadSession,
        )
        return
    }

    // Recorrido de la primera sesión: cuando ya cargó y la hoja de preparación se cerró (si no, taparía el recorrido).
    val tourHost = LocalKpknOverlayHost.current
    TourAnchorScroller(TourAnchors.WORKOUT_SERIE) {
        if (uiState.isRestTimerRunning && !uiState.isRestMinimized) {
            viewModel.toggleRestMinimized()
        }
    }
    TourAnchorScroller(TourAnchors.WORKOUT_SIGUIENTE) {
        if (uiState.isRestTimerRunning && !uiState.isRestMinimized) {
            viewModel.toggleRestMinimized()
        }
    }
    val repoReady by com.example.kpkn.data.repository.ProgramRepository.getInstance().isReady.collectAsStateWithLifecycle()
    LaunchedEffect(showReadinessSheet, repoReady) {
        if (!showReadinessSheet && repoReady) tourHost?.startTour(TourIds.FIRST_WORKOUT, TourScripts.firstWorkout)
    }

    val modeSession = remember(session, uiState.activeMode) {
        when (uiState.activeMode) {
            WeekVariant.A -> session
            WeekVariant.B -> session.sessionB ?: session
            WeekVariant.C -> session.sessionC ?: session
            WeekVariant.D -> session.sessionD ?: session
        }
    }
    val modeExercises = remember(modeSession) { modeSession.liveRoadmapExercises() }
    val skipped = uiState.skippedExerciseIds
    val visibleExercises = remember(modeExercises, skipped) {
        modeExercises.filterNot { it.id in skipped }
    }


    val completedExercisesForSummary = remember(
        modeSession,
        uiState.completedSets,
        uiState.skippedExerciseIds,
        uiState.archivedCompletedExercises,
    ) {
        uiState.archivedCompletedExercises + toCompletedExercises(
            session = modeSession,
            completedSets = uiState.completedSets,
            skippedExerciseIds = uiState.skippedExerciseIds,
            catalogIndex = catalogExerciseIndex(),
        )
    }
    val currentExercise = visibleExercises.getOrNull(uiState.currentExerciseIdx)
    val currentSet = currentExercise?.sets?.getOrNull(uiState.currentSetIdx)
    val keepCardioScreenOn = uiState.cardioTimerState?.status == com.example.kpkn.data.models.CardioExecutionStatus.RUNNING &&
        currentExercise?.cardioDetails?.let { details ->
            details.keepScreenOn || details.hiit?.keepScreenOn == true
        } == true
    DisposableEffect(keepCardioScreenOn) {
        val window = (context as? Activity)?.window
        if (keepCardioScreenOn) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (keepCardioScreenOn) {
                window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
    val rest = uiState.restModalState
    val canonicalRestSteps = if (rest == null) emptyList() else viewModel.workoutStepPositions(uiState)
    val pendingRestSteps = if (rest == null) emptyList() else viewModel.pendingSeriesSteps(uiState)
    val originIndex = canonicalRestSteps.indexOfFirst { it.stepKey == rest?.originStepKey }
    val origin = canonicalRestSteps.getOrNull(originIndex)
    val remainingRoundStep = if (origin?.supersetGroupId != null && origin.supersetRoundIndex != null) {
        val pendingKeys = pendingRestSteps.mapTo(mutableSetOf()) { it.stepKey }
        canonicalRestSteps.asSequence().drop(originIndex + 1).firstOrNull { step ->
            step.supersetGroupId == origin.supersetGroupId &&
                step.supersetRoundIndex == origin.supersetRoundIndex && step.stepKey in pendingKeys
        }
    } else null
    val skipExercise = (origin?.exerciseId ?: rest?.exerciseId)
        ?.takeIf { origin?.supersetGroupId == null && rest?.kind != RestTimerKind.SUPERSET_INTRA && rest?.kind != RestTimerKind.SUPERSET_ROUND }
        ?.takeIf { id -> pendingRestSteps.any { it.exerciseId == id } }
        ?.let { id -> visibleExercises.firstOrNull { it.id == id } }
    val skipExerciseLabel = when {
        remainingRoundStep != null -> "Saltar ronda"
        skipExercise != null -> "Saltar series restantes de ${displayWorkoutExerciseName(skipExercise)} e ir al siguiente ejercicio"
        else -> null
    }
    val onSkipExerciseFromRest: (() -> Unit)? = when {
        remainingRoundStep != null -> ({ viewModel.skipCurrentSupersetRound(remainingRoundStep.stepKey) })
        skipExercise != null -> ({ viewModel.deferSkipRemainingCurrentExercise(skipExercise.id) })
        else -> null
    }
    val activeTag = currentExercise?.let { uiState.exerciseTags[it.id] }
    val activeTagDisplay = activeTag?.let { tag ->
        workoutTagDisplayTitle(tag, currentExercise?.let { viewModel.activeContextProfile(it.id)?.machineBrand })
    }
    val activeTagId = currentExercise?.id?.let { uiState.activeTagsByExercise[it]?.firstOrNull() }
    val ghostSet = remember(
        currentExercise?.id,
        currentExercise?.exerciseDbId,
        currentExercise?.exerciseId,
        uiState.currentSetIdx,
        activeTag,
        activeTagId,
        uiState.userCreatedTags,
        uiState.completedSets,
    ) {
        currentExercise?.let {
            viewModel.getGhostForSet(
                exerciseId = it.id,
                setIdx = uiState.currentSetIdx,
                exerciseDbId = it.exerciseDbId ?: it.exerciseId,
                activeTag = activeTag,
                activeTagId = activeTagId,
            )
        }
    }
    val weightSuggestion = remember(
        currentExercise?.id,
        uiState.currentSetIdx,
        activeTag,
        activeTagId,
        uiState.userCreatedTags,
        uiState.loadSuggestions,
        uiState.manualLoadOverrides,
        uiState.completedSets,
        uiState.currentAutoRegulation,
        uiState.sleepQuality,
        uiState.readinessNeuralOverride,
        uiState.readinessMuscularOverride,
        uiState.readinessSpinalOverride,
    ) {
        currentExercise?.let {
            viewModel.getWeightSuggestionWithAutoRegulation(it, uiState.currentSetIdx, activeTag)
        }
    }

    val recordActionHolder = remember { RecordActionHolder() }
    val recordFabHolder = remember { RecordFabHolder() }
    val liveSetStepperHolder = remember { LiveSetStepperHolder() }
    val isUnilateralDock = currentExercise?.isEffectivelyUnilateral() == true
    var selectedUnilateralSideOverride by remember(currentExercise?.id, uiState.currentSetIdx, uiState.activeStepKey) {
        mutableStateOf<String?>(null)
    }
    val activeDockSide = remember(
        currentExercise?.id,
        currentExercise?.unilateralSideOrder,
        uiState.completedSets,
        uiState.currentSetIdx,
        uiState.activeStepKey,
        isUnilateralDock,
        selectedUnilateralSideOverride,
    ) {
        if (currentExercise == null || !isUnilateralDock) {
            null
        } else {
            val expectedSides = currentExercise.expectedSidesForSet(uiState.currentSetIdx)
            val stepSide = when {
                uiState.activeStepKey == WorkoutStepRules.workingStepKey(currentExercise.id, uiState.currentSetIdx, "left") -> "left"
                uiState.activeStepKey == WorkoutStepRules.workingStepKey(currentExercise.id, uiState.currentSetIdx, "right") -> "right"
                else -> null
            }
            selectedUnilateralSideOverride
                ?.takeIf { it in expectedSides }
                ?: stepSide?.takeIf { it in expectedSides }
                ?: expectedSides.firstOrNull { side ->
                    !uiState.completedSets.containsKey("${currentExercise.id}_${uiState.currentSetIdx}_${side.take(1).uppercase()}")
                }
                ?: expectedSides.firstOrNull()
        }
    }
    val showingPostExerciseCardDock = currentExercise != null &&
        uiState.showPostExerciseSheet &&
        uiState.postExerciseTargetIdx == uiState.currentExerciseIdx
    val cardsHazeStateDock = remember { HazeState() }

    var lastAnnouncedSetKey by rememberSaveable { mutableStateOf<String?>(null) }
    val rmSelectedWeight = remember { mutableStateOf<Double?>(null) }

    val renderedParts = remember(modeSession) {
        if (modeSession.parts.isNotEmpty()) {
            modeSession.parts
        } else {
            listOf(
                SessionPart(
                    id = "default",
                    name = "Sesión principal",
                    exercises = modeSession.exercises,
                )
            )
        }
    }

    val originalExercisePartMap = remember(renderedParts) {
        val map = mutableMapOf<String, String>()
        for (part in renderedParts) {
            for (ex in part.exercises) {
                map[ex.id] = part.name
            }
        }
        map
    }

    val currentPartName = remember(uiState.currentExerciseIdx, modeSession.parts, visibleExercises) {
        val exId = visibleExercises.getOrNull(uiState.currentExerciseIdx)?.id ?: return@remember "Sesión"
        modeSession.parts.firstOrNull { part -> part.exercises.any { it.id == exId } }?.name
    }

    LaunchedEffect(currentExercise?.id) {
        structureSheets.selectedExerciseContextTab = null
    }

    LaunchedEffect(catalogResult?.requestId) {
        val result = catalogResult ?: return@LaunchedEffect
        val expectedRequest = pendingCatalogRequest
        if (expectedRequest != null && !result.matches(expectedRequest)) {
            android.util.Log.e(
                "WorkoutScreen",
                "Rejecting catalog result for request ${result.requestId}; expected ${expectedRequest.requestId}",
            )
            onCatalogResultConsumed()
            pendingCatalogRequest = null
            val action = snackbarHostState.showKpknSnackbar(
                message = "El resultado del catálogo ya no corresponde a esta solicitud",
                type = SnackbarType.DANGER,
                actionLabel = "Reintentar",
            )
            if (action == SnackbarResult.ActionPerformed && onOpenCatalog != null) {
                val retry = expectedRequest.copy(requestId = UUID.randomUUID().toString())
                pendingCatalogRequest = retry
                onOpenCatalog(retry)
            }
            return@LaunchedEffect
        }
        // A result can outlive the transient request remembered by this
        // screen (process recreation or a navigation round-trip). Rebuild a
        // validation request from the self-contained result in that case;
        // never bypass action/origin/version validation just because the
        // caller lost its in-memory request.
        val validationRequest = expectedRequest ?: CatalogLaunchRequest(
            requestId = result.requestId,
            contractVersion = result.contractVersion,
            origin = result.origin,
            selectionMode = result.selectionMode,
            targetExerciseId = result.targetExerciseId,
        )
        if (!result.isValidFor(validationRequest)) {
            android.util.Log.e("WorkoutScreen", "Catalog result rejected: invalid request context/action/version")
            val action = snackbarHostState.showKpknSnackbar(
                message = "Resultado de catálogo inválido; no se aplicó ningún cambio",
                type = SnackbarType.DANGER,
                actionLabel = "Reintentar",
            )
            onCatalogResultConsumed()
            pendingCatalogRequest = null
            if (action == SnackbarResult.ActionPerformed && onOpenCatalog != null && expectedRequest != null) {
                val retry = expectedRequest.copy(requestId = UUID.randomUUID().toString())
                pendingCatalogRequest = retry
                onOpenCatalog(retry)
            }
            return@LaunchedEffect
        }
        val exerciseInfoById = catalogExerciseIndex()
        val unresolved = result.unresolvedSelectionIds(exerciseInfoById)
        if (!result.canceled && unresolved.isNotEmpty()) {
            android.util.Log.e("WorkoutScreen", "Catalog result rejected atomically; unresolved=$unresolved")
            val action = snackbarHostState.showKpknSnackbar(
                message = "No se pudieron resolver todos los ejercicios; vuelve a intentarlo",
                type = SnackbarType.DANGER,
                actionLabel = "Reintentar",
            )
            onCatalogResultConsumed()
            pendingCatalogRequest = null
            if (action == SnackbarResult.ActionPerformed && expectedRequest != null && onOpenCatalog != null) {
                val retry = expectedRequest.copy(requestId = UUID.randomUUID().toString())
                pendingCatalogRequest = retry
                onOpenCatalog(retry)
            }
            return@LaunchedEffect
        }
        val infos = result.resolveSelectedInfos(exerciseInfoById)
        if (!result.canceled) {
            if (result.commitAction == CatalogCommitAction.CREATE_SUPERSET && infos.isNotEmpty()) {
                viewModel.addExercisesAsLiveSuperset(
                    catalogExercises = infos,
                    config = result.supersetConfig,
                    targetExerciseId = result.targetExerciseId ?: expectedRequest?.targetExerciseId,
                )
                structureSheets.addCatalogToSupersetGroupId = null
                structureSheets.addCatalogSearchQuery = ""
                structureSheets.addCatalogSelectedIds = emptySet()
            } else {
                val origin = result.origin
                val targetExerciseId = result.targetExerciseId ?: pendingCatalogRequest?.targetExerciseId
                when (origin) {
                    CatalogLaunchOrigin.SUPERSET -> {
                        targetExerciseId?.let { groupId ->
                            infos.forEach { info -> viewModel.addCatalogExerciseToLiveSuperset(groupId, info) }
                        }
                        structureSheets.addCatalogToSupersetGroupId = null
                        structureSheets.addCatalogSearchQuery = ""
                        structureSheets.addCatalogSelectedIds = emptySet()
                    }
                    CatalogLaunchOrigin.LIVE_SESSION, CatalogLaunchOrigin.SESSION_EDITOR -> {
                        if (targetExerciseId != null) {
                            viewModel.addExercisesAfter(targetExerciseId, infos)
                        } else if (infos.isNotEmpty()) {
                            viewModel.addExercisesAtEnd(infos)
                        }
                        structureSheets.addExerciseAfterId = null
                        structureSheets.addExerciseAtEnd = false
                        structureSheets.addExerciseSearchQuery = ""
                        structureSheets.addExerciseSelectedIds = emptySet()
                    }
                    CatalogLaunchOrigin.REPLACEMENT -> {
                        val replacement = infos.firstOrNull()
                        if (targetExerciseId != null && replacement != null) {
                            viewModel.replaceExercise(
                                exerciseId = targetExerciseId,
                                replacement = replacement,
                                deferPersistencePrompt = true,
                            )
                            viewModel.revealReplacementPersistencePrompt(targetExerciseId)
                        }
                        structureSheets.showReplaceExercisePicker = false
                        structureSheets.replaceTargetExerciseId = null
                    }
                    else -> Unit
                }
            }
        } else {
            structureSheets.addCatalogToSupersetGroupId = null
            structureSheets.addExerciseAfterId = null
            structureSheets.addExerciseAtEnd = false
            structureSheets.createSupersetFromCatalogAnchorId = null
            structureSheets.showReplaceExercisePicker = false
            structureSheets.replaceTargetExerciseId = null
        }
        pendingCatalogRequest = null
        onCatalogResultConsumed()
    }



    LaunchedEffect(uiState.isRestTimerRunning) {
        if (!uiState.isRestTimerRunning) return@LaunchedEffect
        if (PermissionGuideHelper.isExactAlarmGranted(context)) return@LaunchedEffect
        val result = snackbarHostState.showKpknSnackbar(
            message = "Activa alarmas exactas para que el descanso suene con precisión",
            type = SnackbarType.SUGGESTION,
            actionLabel = "Ajustes",
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) {
            PermissionGuideHelper.openExactAlarmSettings(context)
        }
    }

    LaunchedEffect(restTimerRemaining, uiState.isRestTimerRunning) {
        if (RestStuckAtZeroPolicy.shouldComplete(uiState.isRestTimerRunning, restTimerRemaining)) {
            viewModel.completeRestIfStuckAtZero()
        }
    }

    LaunchedEffect(uiState.setJustLoggedKey, uiState.lastHomologatedResultV3) {
        val loggedKey = uiState.setJustLoggedKey
        if (loggedKey.isNullOrBlank() || loggedKey == lastAnnouncedSetKey) return@LaunchedEffect

        val achievementMessage = buildWorkoutAchievementMessage(
            homologated = uiState.lastHomologatedResultV3,
        )

        lastAnnouncedSetKey = loggedKey
        if (achievementMessage != null) {
            snackbarHostState.showKpknSnackbar(
                message = achievementMessage,
                type = SnackbarType.ACHIEVEMENT,
            )
        }
    }

    val sessionLivePalette = remember(session.background) {
        com.example.kpkn.screens.sessioneditor.resolveSessionLivePalette(session.background)
    }
    val sessionAccentColor = sessionLivePalette.accent

    val postExerciseTarget = visibleExercises.getOrNull(uiState.postExerciseTargetIdx) ?: currentExercise
    val isShowingFeedback = uiState.showPostExerciseSheet && postExerciseTarget != null
    val catalogV2 = remember { com.example.kpkn.data.exercises.catalogv2.CatalogV2ProcessCache.peek()?.catalog }

    val firstIncompleteStep = remember(
        session,
        uiState.completedSets,
        uiState.warmupCompletedExerciseIds,
        uiState.mobilityCompletedExerciseIds,
        uiState.mobilityTotalCompletedStepKeys,
        currentExercise?.id,
    ) {
        currentExercise?.let { viewModel.firstIncompleteStepForExercise(it) }
    }

    val isMobilityOverlayActive = remember(
        firstIncompleteStep,
        uiState.activeStepKey,
        currentExercise?.id,
        currentExercise?.mobilitySeries,
        uiState.mobilityCompletedExerciseIds,
        uiState.isRestTimerRunning,
        isShowingFeedback,
    ) {
        if (uiState.isRestTimerRunning || isShowingFeedback || currentExercise == null) return@remember false
        if (currentExercise.mobilitySeries.isEmpty()) return@remember false

        val activeStepIsMobility = uiState.activeStepKey != null && currentExercise.mobilitySeries.any { mob ->
            (0 until mob.sets.coerceAtLeast(1)).any { idx ->
                uiState.activeStepKey == WorkoutStepRules.mobilityStepKey(currentExercise.id, mob.id, idx)
            }
        }
        val firstStepIsMobility = firstIncompleteStep?.type == WorkoutStepType.MOBILITY ||
            firstIncompleteStep?.type == WorkoutStepType.MOBILITY_GROUP ||
            firstIncompleteStep?.type == WorkoutStepType.MOBILITY_TOTAL

        activeStepIsMobility || firstStepIsMobility
    }

    val warmupWorkingWeight: Double? = remember(
        currentExercise?.id,
        currentExercise?.reference1RM,
        currentExercise?.goal1RM,
        currentExercise?.calculated1RM,
        uiState.exerciseTags[currentExercise?.id],
        uiState.activeTagsByExercise[currentExercise?.id],
        uiState.loadSuggestions,
        uiState.completedSets,
    ) {
        val ex = currentExercise ?: return@remember null
        val auto = viewModel.getWeightSuggestionWithAutoRegulation(
            ex,
            0,
            uiState.exerciseTags[ex.id],
        )?.suggestedWeight?.takeIf { it > 0.0 }
        val ghost = viewModel.getGhostForSet(
            exerciseId = ex.id,
            setIdx = 0,
            exerciseDbId = ex.exerciseDbId ?: ex.exerciseId,
            activeTag = uiState.exerciseTags[ex.id],
            activeTagId = uiState.activeTagsByExercise[ex.id]?.firstOrNull(),
        )?.weight?.takeIf { it > 0.0 }
        val consolidated = ex.consolidatedWeight?.weightKg
        val firstSet = ex.sets.firstOrNull { it.weight != null && (it.weight ?: 0.0) > 0.0 }?.weight
        auto ?: ghost ?: consolidated ?: firstSet
    }

    val warmupDisplaySets = remember(
        currentExercise?.id,
        currentExercise?.warmupSets,
        warmupWorkingWeight,
        uiState.exerciseTags[currentExercise?.id],
    ) {
        currentExercise?.warmupSets?.mapIndexed { warmupIndex, warmup ->
            com.example.kpkn.screens.workout.components.WorkoutWarmupDisplaySet(
                percentage = warmup.percentageOfWorkingWeight,
                reps = warmup.targetReps,
                targetWeight = viewModel.getWarmupSuggestedWeight(
                    exercise = currentExercise,
                    warmupIndex = warmupIndex,
                    activeTag = uiState.exerciseTags[currentExercise.id],
                    workingWeightAnchor = warmupWorkingWeight,
                )?.takeIf { it > 0.0 },
            )
        }.orEmpty()
    }

    val isWarmupOverlayActive = remember(
        firstIncompleteStep,
        uiState.activeStepKey,
        currentExercise?.id,
        currentExercise?.warmupSets,
        uiState.warmupCompletedExerciseIds,
        isMobilityOverlayActive,
        uiState.isRestTimerRunning,
        isShowingFeedback,
    ) {
        if (isMobilityOverlayActive || uiState.isRestTimerRunning || isShowingFeedback || currentExercise == null) return@remember false
        if (currentExercise.warmupSets.isEmpty()) return@remember false

        val activeStepIsWarmup = uiState.activeStepKey != null && currentExercise.warmupSets.any {
            uiState.activeStepKey == WorkoutStepRules.warmupStepKey(currentExercise.id, it.id)
        }
        val firstStepIsWarmup = firstIncompleteStep?.type == WorkoutStepType.WARMUP

        activeStepIsWarmup || firstStepIsWarmup
    }

    val canReturnToMobilityFromWarmup = isWarmupOverlayActive && (currentExercise?.mobilitySeries?.isNotEmpty() == true)

    Box(modifier = Modifier.fillMaxSize()) {
        if (uiState.sessionMissingFromProgram) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .zIndex(30f)
                    .statusBarsPadding(),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    "Esta sesión ya no está en el programa; puedes terminar o abandonar lo registrado.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .hazeSource(state = overlayHazeState)
            .drawWithContent {
                drawContent()
                RepairBenchmarkTrace.workoutReadyDrawn(
                    actualSessionId = uiState.session?.id,
                    isStartingWorkout = uiState.isStartingWorkout,
                    sessionMissingFromProgram = uiState.sessionMissingFromProgram,
                )
            },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = dockBottomClearance + 8.dp)
                    .zIndex(20f),
            ) { KpknSnackbar(it) }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            val headerExerciseInfo = currentExercise?.let { workoutCatalogInfo(it) }
            val headerGroup = resolveWorkoutHeaderGroupLabel(
                partName = currentPartName,
                type = headerExerciseInfo?.type,
                category = headerExerciseInfo?.category,
            )
            WorkoutV2Body(
            modifier = Modifier.fillMaxSize(),
            uiState = uiState,
            settings = settings,
            viewModel = viewModel,
            onOpenTechniqueInCards = { temporaryLiveSessionView = LiveSessionView.CARDS },
            onRetryPendingCaptures = viewModel::retryPendingMediaCaptures,
            currentExercise = currentExercise,
            visibleExercises = visibleExercises,
            currentSet = currentSet,
            selectedContextTab = structureSheets.selectedExerciseContextTab,
            onSelectedContextTabChange = { structureSheets.selectedExerciseContextTab = it },
            rmSelectedWeight = rmSelectedWeight.value,
            onRmWeightConsumed = { rmSelectedWeight.value = null },
            sessionAccentColor = sessionAccentColor,
            headerExerciseName = currentExercise?.let { exerciseDisplayParts(it, headerExerciseInfo, settings.exerciseNicknames).parentName } ?: session.name,
            headerExerciseChips = currentExercise?.let { exerciseDisplayParts(it, headerExerciseInfo, settings.exerciseNicknames).chips }.orEmpty(),
            headerSessionName = workoutHeaderSessionTitle(session.name, uiState.livePlanContext?.weekIndexInBlock),
            headerGroupName = headerGroup,
            headerStartTimeMs = uiState.startTimeMs,
            headerIsComplete = uiState.isComplete,
            headerBackground = session.background,
            headerProgram = activeProgram,
            headerExerciseTag = activeTagDisplay,
            onToggleVoice = onToggleVoice,
            onStoryClick = { storyFromHeader = true },
            onMoreSessionOptionsClick = { liveSessionDestination = LiveSessionDestination.MENU },
            recordActionHolder = recordActionHolder,
            recordFabHolder = recordFabHolder,
            liveSetStepperHolder = liveSetStepperHolder,
            cardsHazeState = cardsHazeStateDock,
            isUnilateral = isUnilateralDock,
            selectedUnilateralSideOverride = selectedUnilateralSideOverride,
            onSelectedUnilateralSideOverride = { selectedUnilateralSideOverride = it },
            activeSide = activeDockSide,
            showingPostExerciseCard = showingPostExerciseCardDock,
            onExpandHistory = {
                currentExercise?.let { viewModel.showHistoryForExercise(it) }
            },
            onExpandTags = {
                structureSheets.requestLiveTagList = true
            },
            onExpandSetup = {
                currentExercise?.id?.let { structureSheets.setupSheetExerciseId = it }
            },
            onExpandReplace = {
                currentExercise?.id?.let {
                    structureSheets.replaceTargetExerciseId = it
                    structureSheets.replaceSearchQuery = if (currentExercise.catalogDefinitionId == null) currentExercise.name else ""
                    structureSheets.showReplaceExercisePicker = true
                }
            },
            onExpandEdit = {
                currentExercise?.id?.let {
                    structureSheets.editSheetInitialSetIndex = null
                    structureSheets.editSheetExerciseId = it
                }
            },
            // «Editar series» de las opciones de una serie: abre «Editar series» enfocado en ese ejercicio y serie.
            onEditExercise = { exerciseId ->
                structureSheets.editSheetInitialSetIndex = null
                structureSheets.editSheetExerciseId = exerciseId
            },
            onEditExerciseAtSet = { exerciseId, setIndex ->
                structureSheets.editSheetInitialSetIndex = setIndex
                structureSheets.editSheetExerciseId = exerciseId
            },
            onOpenExerciseOptions = { exerciseId ->
                structureSheets.exerciseContextForceMemberActions = false
                structureSheets.exerciseContextExerciseId = exerciseId
            },
            onOpenSupersetSettings = { groupId -> structureSheets.supersetSettingsGroupId = groupId },
            onRequestCardioGps = { exerciseId, setIndex ->
                if (viewModel.isCurrentCardioPageAction(exerciseId, setIndex) &&
                    CardioGpsTracker.hasLocationPermission(context)) {
                    viewModel.startCardioGps(exerciseId, setIndex)
                } else {
                    if (viewModel.isCurrentCardioPageAction(exerciseId, setIndex)) {
                        pendingCardioGpsTarget.value = exerciseId to setIndex
                        gpsPermissionsLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    }
                }
            },
            onRequestCardioStart = { target ->
                if (viewModel.isCurrentCardioStartTarget(target)) {
                    if (target.openCardsTemporarily) temporaryLiveSessionView = LiveSessionView.CARDS
                    pendingCardioStartTarget = target
                }
            },
            isMobilityActive = isMobilityOverlayActive,
            isWarmupActive = isWarmupOverlayActive,
            warmupDisplaySets = warmupDisplaySets,
            warmupWorkingWeight = warmupWorkingWeight,
            catalogV2 = catalogV2,
            overlayHazeState = overlayHazeState,
            roadmapExpanded = false,
            dockBottomClearance = if (liveSessionView == LiveSessionView.LIST) 16.dp else dockBottomClearance,
            onCreateSuperset = {
                currentExercise?.id?.let {
                    structureSheets.workoutSupersetSelectedExerciseId = it
                    structureSheets.showWorkoutSupersetCreator = true
                }
            },
            onReplaceExercise = { exerciseId ->
                val target = visibleExercises.firstOrNull { it.id == exerciseId }
                structureSheets.replaceTargetExerciseId = exerciseId
                structureSheets.replaceSearchQuery = if (target?.catalogDefinitionId == null) {
                    target?.name.orEmpty()
                } else {
                    ""
                }
                structureSheets.showReplaceExercisePicker = true
            },
            requestLiveTagList = structureSheets.requestLiveTagList,
            onRequestLiveTagListConsumed = { structureSheets.requestLiveTagList = false },
            skipExerciseLabel = skipExerciseLabel,
            onSkipExercise = onSkipExerciseFromRest,
            onOpenTechniqueAnalysis = onOpenTechniqueAnalysis,
            liveSessionView = liveSessionView,
            sessionTimeRequest = sessionTimeRequest,
            )
            // El cardio tiene su espacio propio a pantalla completa (iteración 03): el roadmap no se pinta encima (salía vacío al empezar
            // un cardio desde la Lista y empujaba los controles del cardio).
            val emptyCardioDock = currentExercise?.isCardio == true
            if (liveSessionView == LiveSessionView.CARDS && !emptyCardioDock) {
            val livePaceWork = remember(visibleExercises, uiState.completedSets, uiState.omittedSetKeys) {
                sessionPaceWork(visibleExercises, uiState.completedSets, uiState.omittedSetKeys)
            }
            LiveSessionLine(
                exercises = visibleExercises,
                currentExerciseId = currentExercise?.id,
                snapshot = liveSetStepperHolder.snapshot,
                supersetGroups = modeSession.allSupersetGroups(),
                onOpenRoute = { liveSessionDestination = LiveSessionDestination.ROUTE },
                onSelectPage = { liveSetStepperHolder.onSelectPage(it) },
                onSelectExercise = { id -> visibleExercises.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let(viewModel::selectExercise) },
                onSelectSuperset = viewModel::selectSupersetGroup,
                onOpenExerciseOptions = { id ->
                    structureSheets.exerciseContextForceMemberActions = false
                    structureSheets.exerciseContextExerciseId = id
                },
                onNavigateAdjacentExercise = { forward -> viewModel.navigateAdjacentWorkingStep(forward) },
                stepperSnapshotProvider = { liveSetStepperHolder.snapshot },
                recordVisible = recordFabHolder.visible && uiState.seriesTypeTarget == null,
                recordEnabled = canStartWorkoutRecording(uiState) && canInvokeWorkoutRecordFab(
                    hasActivePageAction = recordActionHolder.actionForPage(recordFabHolder.activePageKey) != null,
                    isRecording = uiState.recordingSetKey != null,
                    isFinishing = uiState.isFinishingWorkout,
                    isCancelling = uiState.isCancellingWorkout,
                    startPersistenceError = uiState.startPersistenceError,
                    isComplete = uiState.isComplete,
                    finishSheetOpen = uiState.showFinishSheet,
                ),
                isUpdateMode = recordFabHolder.isUpdateMode,
                recordLabel = recordFabHolder.label,
                onRecord = { recordActionHolder.actionForPage(recordFabHolder.activePageKey)?.invoke() },
                pendingActions = buildList {
                    if (readinessPending) add(RoadmapPendingAction("Estado previo") { readinessSheetDismissed = false })
                    if (finishPending) add(RoadmapPendingAction("Terminar") { viewModel.finishUpToCurrentPoint() })
                },
                undoStack = uiState.godModeUndoStack,
                completedSets = uiState.completedSets,
                omittedSetKeys = uiState.omittedSetKeys,
                onUndo = { index -> viewModel.revertGodModeChange(index) },
                sessionCompletedCount = livePaceWork.completed,
                sessionTotalCount = livePaceWork.total,
                restActive = uiState.isRestTimerRunning,
                restRemainingSeconds = if (uiState.isRestTimerRunning) restTimerRemaining else uiState.restModalState?.activeSeconds,
                restPlannedSeconds = uiState.restModalState?.plannedSeconds,
                onEndRest = { viewModel.stopRestTimer() },
                modifier = Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp).zIndex(5f),
            )
            }
        }
    }

    LiveSessionSheetsHost(
            calibratedLoads = calibrationRouteLoads(uiState),
        destination = liveSessionDestination,
        onDestination = { liveSessionDestination = it },
        exercises = visibleExercises,
        completedSets = uiState.completedSets,
        completedExercises = completedExercisesForSummary,
        omittedSetKeys = uiState.omittedSetKeys,
        currentExerciseId = currentExercise?.id,
        activeLoadMode = currentSet?.loadModeV2 ?: LoadModeV2.LOAD,
        currentSetNumber = liveRoadmapActiveSetNumber(liveSetStepperHolder.snapshot),
        warmupCompletedIds = uiState.warmupCompletedExerciseIds,
        mobilityCompletedIds = uiState.mobilityCompletedExerciseIds,
        mobilityTotalCompletedStepKeys = uiState.mobilityTotalCompletedStepKeys,
        restActive = uiState.isRestTimerRunning,
        restRemainingSeconds = if (uiState.isRestTimerRunning) restTimerRemaining else uiState.restModalState?.activeSeconds,
        activeStepKey = uiState.activeStepKey,
        onSelectStep = viewModel::selectWorkoutStep,
        supersetGroups = modeSession.allSupersetGroups(),
        liveEnergySummary = uiState.liveEnergySummary,
        bodyWeight = viewModel.currentBodyWeight(),
        onUseRmWeight = { rmSelectedWeight.value = it },
        startTimeMs = uiState.startTimeMs,
        targetMinutes = resolveEffectiveSessionTargetMinutes(uiState.customTargetDurationMinutes, uiState.targetDurationMinutes, session?.targetDurationMinutes),
        onSelectExercise = { id -> visibleExercises.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let(viewModel::selectExercise) },
        onSelectSuperset = viewModel::selectSupersetGroup,
        onOpenExerciseOptions = { id ->
            structureSheets.exerciseContextForceMemberActions = false
            structureSheets.exerciseContextExerciseId = id
        },
        onAddExercise = {
            structureSheets.addExerciseAfterId = currentExercise?.id ?: visibleExercises.lastOrNull()?.id
            structureSheets.addExerciseAtEnd = structureSheets.addExerciseAfterId == null
            structureSheets.addExerciseSearchQuery = ""
            structureSheets.addExerciseSelectedIds = emptySet()
        },
        onSelectSet = { id, index ->
            val targetExercise = visibleExercises.firstOrNull { it.id == id }
            if (targetExercise != null && targetExercise.isEffectivelyUnilateral()) {
                val sideNames = targetExercise.expectedSideNamesForSetIndex(index)
                val targetSide = sideNames.firstOrNull { side ->
                    WorkoutStepRules.workingStepKey(id, index, side) !in uiState.completedSets
                } ?: sideNames.firstOrNull()
                viewModel.selectWorkoutStep(
                    WorkoutStepRules.workingStepKey(id, index, targetSide),
                    preserveRestForNextStep = uiState.isRestTimerRunning,
                )
            } else {
                viewModel.selectWorkoutStep(
                    WorkoutStepRules.workingStepKey(id, index),
                    preserveRestForNextStep = uiState.isRestTimerRunning,
                )
            }
        },
        onReorder = {
            structureSheets.reorderSheetExerciseIds = visibleExercises.map { it.id }
            structureSheets.showReorderSheet = true
        },
        milestones = uiState.sessionMilestones,
        sessionNotes = uiState.sessionNotes,
        sessionSavedNotes = uiState.sessionSavedNotes,
        sessionChecklist = uiState.sessionChecklist,
        onSessionNotesChange = viewModel::setSessionNotes,
        onSaveSessionNote = viewModel::saveSessionNote,
        onAddChecklistItem = viewModel::addSessionChecklistItem,
        onToggleChecklistItem = viewModel::toggleSessionChecklistItem,
        onRemoveChecklistItem = viewModel::removeSessionChecklistItem,
        onOpenPhotos = { viewModel.mediaCapture.openAlbumSheet() },
        onOpenVoice = { showVoiceConversation = true },
        onOpenStory = { storyFromHeader = true },
        ultraFastApplied = uiState.ultraFastApplied,
        onOpenRest = { if (uiState.isRestTimerRunning && uiState.isRestMinimized) viewModel.toggleRestMinimized() },
        sessionAccentColor = sessionAccentColor,
        currentView = liveSessionView,
        onSelectView = {
            viewModel.cancelCardioStartCountdown()
            temporaryLiveSessionView = null
            pendingCardioStartTarget = null
            pendingCardioStartPermissionTarget = null
            viewModel.setLiveSessionViewPreference(it.name)
        },
        sessionTitle = workoutHeaderSessionTitle(session.name, uiState.livePlanContext?.weekIndexInBlock),
        sessionProgress = sessionPaceWork(visibleExercises, uiState.completedSets, uiState.omittedSetKeys)
            .let { "${it.completed} de ${it.total} series" },
        onOpenReadiness = { readinessSheetDismissed = false },
        onOpenSessionTime = { sessionTimeRequest++ },
        onQuickRecord = { viewModel.openQuickRecording() },
        onShortenSession = { viewModel.previewUltraFast() },
        onFinishSession = { viewModel.showFinish() },
        onOpenReferenceHistory = currentExercise?.let { exercise -> { viewModel.showHistoryForExercise(exercise) } },
    )

    LaunchedEffect(uiState.pendingEditSheetExerciseId) {
        uiState.pendingEditSheetExerciseId?.let { exId ->
            structureSheets.editSheetExerciseId = exId
            viewModel.clearPendingEditSheetExerciseId()
        }
    }

    val relatorUiHook by viewModel.relatorUiHook.collectAsStateWithLifecycle()
    LaunchedEffect(relatorUiHook) {
        val hook = relatorUiHook ?: return@LaunchedEffect
        when (hook.kind) {
            RelatorAssistActionKind.OPEN_REPLACE -> {
                val exercise = visibleExercises.firstOrNull { it.id == hook.exerciseId }
                    ?: currentExercise
                val id = exercise?.id ?: hook.exerciseId
                if (id.isNotBlank()) {
                    structureSheets.replaceTargetExerciseId = id
                    structureSheets.replaceSearchQuery =
                        if (exercise?.catalogDefinitionId == null) exercise?.name.orEmpty() else ""
                    structureSheets.showReplaceExercisePicker = true
                }
            }
            RelatorAssistActionKind.OPEN_READINESS -> {
                readinessSheetDismissed = false
            }
            RelatorAssistActionKind.OPEN_TECHNIQUE -> {
                if (hook.exerciseId.isNotBlank()) {
                    structureSheets.editSheetExerciseId = hook.exerciseId
                }
            }
            RelatorAssistActionKind.CAPTURE_MEDIA -> {
                viewModel.mediaCapture.requestOpenMediaFace(hook.exerciseId)
            }
            RelatorAssistActionKind.OPEN_ALBUM -> {
                viewModel.mediaCapture.openAlbumSheet()
            }
            else -> Unit
        }
        viewModel.consumeRelatorUiHook()
    }

    if (showSessionAlbumSheet) {
        WorkoutSessionAlbumSheet(
            media = sessionMedia,
            onDismiss = { viewModel.mediaCapture.dismissAlbumSheet() },
            onDelete = { viewModel.removeSessionMedia(it) },
            onOpenAnalysis = onOpenTechniqueAnalysis,
            captureActions = {
                SessionPhotoCaptureActions(
                    onAddPhoto = viewModel::addSessionPhoto,
                    onBeginCameraCapture = { viewModel.mediaCapture.beginExternalPhotoCapture(WorkoutMediaCaptureRequest()) },
                    onCompleteCameraCapture = { id, succeeded -> viewModel.mediaCapture.completeExternalPhotoCaptureById(id, succeeded); Unit },
                    onCameraLaunchFailed = { id -> viewModel.mediaCapture.failExternalCameraLaunch(id); Unit },
                    captureError = mediaCaptureError,
                    onRetryPendingCaptures = viewModel::retryPendingMediaCaptures,
                )
            },
        )
    }


    }

    val activeRestModalState = uiState.restModalState
    val workingRestActive = uiState.isRestTimerRunning &&
        uiState.restModalState != null &&
        uiState.restModalState?.kind != RestTimerKind.WARMUP
    val showWorkingRestOverlay = workingRestActive && !uiState.isRestMinimized
    // «Descanso cumplido» a pantalla completa (LV6): la capa que queda cuando el descanso llegó a 0 y la persona estaba en la pantalla completa.
    val showRestOverrunOverlay = uiState.restOverrun != null && !uiState.isRestTimerRunning && !uiState.isRestMinimized
    val showRestOverlayHost = isShowingFeedback || showWorkingRestOverlay || showRestOverrunOverlay

    if (showRestOverlayHost) {
        val currentRoundCompletedSets = currentExercise
            ?.supersetGroupRefOrLegacyId()
            ?.let { groupId ->
                visibleExercises
                    .filter { it.supersetGroupRefOrLegacyId() == groupId }
                    .mapNotNull { member ->
                        val key = "${member.id}_${uiState.currentSetIdx}"
                        uiState.completedSets[key]?.let {
                            RestCompletedSetSummary(
                                exerciseName = displayWorkoutExerciseName(member),
                                set = it,
                                customUnit = member.customUnit,
                            )
                        }
                    }
            }
            .orEmpty()

        val restState = activeRestModalState ?: WorkoutRestModalState(
            exerciseId = postExerciseTarget?.id,
            exerciseName = postExerciseTarget?.let(::displayWorkoutExerciseName).orEmpty(),
            kind = RestTimerKind.STANDARD,
            plannedSeconds = postExerciseTarget?.restTime ?: 90,
            endsAtMs = 0L,
            activeSeconds = 0,
        )

        val feedbackExercises = remember(postExerciseTarget, visibleExercises) {
            buildFeedbackExercisesForTarget(postExerciseTarget, visibleExercises)
        }

        WorkoutRestOverlayHost(
            viewModel = viewModel,
            isRestTimerRunning = uiState.isRestTimerRunning,
            isRestMinimized = uiState.isRestMinimized,
            restState = restState,
            pendingRestSuggestion = uiState.pendingRestSuggestion,
            lastSetOutcome = uiState.lastSetOutcomeV2,
            lastCompletedSet = uiState.setJustLoggedKey?.let { uiState.completedSets[it] },
            lastCompletedSets = currentRoundCompletedSets,
            sessionAccentColor = sessionAccentColor,
            hazeState = overlayHazeState,
            skipExerciseLabel = skipExerciseLabel,
            onSkipExercise = onSkipExerciseFromRest,
            postExerciseFeedbackContent = if (isShowingFeedback) {
                {
                    WorkoutPostExerciseFeedbackContent(
                        feedbackExercises = feedbackExercises,
                        postExerciseFeedbackByExerciseId = uiState.postExerciseFeedbackByExerciseId,
                        sessionAccentColor = sessionAccentColor,
                        viewModel = viewModel,
                    )
                }
            } else {
                null
            },
            feedbackExerciseCount = feedbackExercises.size,
            forceShowForFeedback = isShowingFeedback,
            pagerVisible = liveSessionView == LiveSessionView.CARDS &&
                currentExercise?.isCardio != true &&
                !uiState.showFinishSheet &&
                !showingPostExerciseCardDock,
            onOpenTechniqueAnalysis = onOpenTechniqueAnalysis,
        )
    }

    val dismissReadinessSheet = {
        readinessSheetDismissed = true
        viewModel.dismissAutomaticReadiness()
        viewModel.announceCurrentStepOnReadinessDismissed()
    }

    val backAction = resolveWorkoutBackAction(
        WorkoutOverlayFlags(
            showExitDialog = showExitDialog,
            showVolumeAdvance = uiState.showVolumeAdvanceModal,
            showNonDismissibleModal = uiState.showExecutionErrorDiscomfortSheet,
            showFinishSheet = uiState.showFinishSheet,
            hasDrawerOpen = uiState.showHistorySheet || structureSheets.hasOpenDrawer(),
            hasContextTabOpen = hasContextTabOpen,
            showReadiness = showReadinessSheet,
            canReturnToMobilityFromWarmup = canReturnToMobilityFromWarmup,
            isRestOverlayVisible = (uiState.isRestTimerRunning || uiState.restOverrun != null) && !uiState.isRestMinimized,
            showPostExerciseFeedback = uiState.showPostExerciseSheet,
            cockpitExpanded = false,
        ),
    )
    BackHandler(enabled = !showExitDialog && liveSessionDestination == null && !showSessionAlbumSheet) {
        if (!hasChildBackOverlay) {
            when (backAction) {
                WorkoutBackAction.CONSUME_VOLUME_ADVANCE,
                WorkoutBackAction.CONSUME_NON_DISMISSIBLE_MODAL,
                -> Unit
                WorkoutBackAction.DISMISS_FINISH_SHEET -> viewModel.hideFinish()
                WorkoutBackAction.DISMISS_DRAWER -> {
                    if (uiState.showHistorySheet) viewModel.hideHistorySheet()
                    else if (hasContextTabOpen) structureSheets.selectedExerciseContextTab = null
                    else structureSheets.exerciseContextExerciseId = null
                }
                WorkoutBackAction.RETURN_TO_MOBILITY_FROM_WARMUP -> {
                    currentExercise?.mobilitySeries?.firstOrNull()?.let { firstMob ->
                        viewModel.selectWorkoutStep(WorkoutStepRules.mobilityStepKey(currentExercise.id, firstMob.id, 0))
                    }
                }
                WorkoutBackAction.MINIMIZE_REST -> viewModel.minimizeRestOverlay()
                WorkoutBackAction.DISMISS_POST_EXERCISE_FEEDBACK -> viewModel.dismissPostExerciseSheet()
                WorkoutBackAction.DISMISS_READINESS -> dismissReadinessSheet()
                WorkoutBackAction.COLLAPSE_COCKPIT -> Unit
                WorkoutBackAction.SHOW_EXIT_DIALOG -> showExitDialog = true
                WorkoutBackAction.DISMISS_EXIT_DIALOG,
                WorkoutBackAction.DISMISS_MOBILITY_PICKER,
                -> Unit
            }
        }
    }

    WorkoutSessionOverlaysHost(
        viewModel = viewModel,
        uiState = uiState,
        session = session,
        visibleExercises = visibleExercises,
        showReadinessSheet = showReadinessSheet,
        readinessHaze = overlayHazeState,
        bottomHazeState = overlayHazeState,
        gender = settings.userVitals.gender,
        onReadinessDismissed = dismissReadinessSheet,
        voiceSessionEnabled = uiState.voiceSessionEnabled,
        voiceCaptureMode = settings.voiceCaptureMode,
        onVoiceToggle = onToggleVoice,
        onVoiceCaptureModeChange = { mode -> viewModel.setVoiceCaptureMode(mode) },
        showExitDialog = showExitDialog,
        onShowExitDialogChange = { showExitDialog = it },
        onBack = onBack,
        onUseHistoryWeight = { rmSelectedWeight.value = it },
        onOpenExerciseOptions = { id ->
            structureSheets.exerciseContextForceMemberActions = false
            structureSheets.exerciseContextExerciseId = id
        },
    )

    WorkoutStructureSheetsHost(
        state = structureSheets,
        viewModel = viewModel,
        uiState = uiState,
        modeSession = modeSession,
        visibleExercises = visibleExercises,
        currentExercise = currentExercise,
        currentSet = currentSet,
        renderedParts = renderedParts,
        originalExercisePartMap = originalExercisePartMap,
        sessionAccentColor = sessionAccentColor,
        bottomHazeState = overlayHazeState,
        allUserTags = allUserTags,
        context = context,
        onNavigateToWikiLab = onNavigateToWikiLab,
        onOpenCatalog = onOpenCatalog?.let { open ->
            { request ->
                pendingCatalogRequest = request
                open(request)
            }
        },
    )

    // ─── Quick discomfort sheet (execution error, non-last-set) ────────────────
    if (uiState.showExecutionErrorDiscomfortSheet && currentExercise != null) {
        QuickExecutionErrorDiscomfortSheet(
            exerciseName = displayWorkoutExerciseName(currentExercise),
            onSave = { discomfortIds ->
                viewModel.dismissExecutionErrorDiscomfortSheet(discomfortIds)
                if (discomfortIds.any { it.isNotBlank() && it != "none" }) {
                    snackbarScope.launch {
                        snackbarHostState.showKpknSnackbar(
                            message = "Molestia registrada",
                            type = SnackbarType.SUCCESS,
                            duration = SnackbarDuration.Short,
                        )
                    }
                }
            },
            onDismiss = { viewModel.dismissExecutionErrorDiscomfortSheet(emptyList()) },
        )
    }

    var recordedFinishStory by remember { mutableStateOf(viewModel.pendingFinishStoryShare) }
    if (storyFromHeader) {
        val presentation = viewModel.finishPresentationContext()
        val completed = completedExercisesForSummary
        val story = WorkoutStoryData(
            session.name, presentation.copy(currentExercises = completed), ((System.currentTimeMillis() - uiState.startTimeMs) / 60_000).toInt().coerceAtLeast(0),
            sessionTonnage(completed), logicalSetCountFromCompleted(completed), finishAverageRir(completed), "Sin registro",
            buildFinishLiftProgress(completed, presentation.history, presentation.today),
            sessionRpe = com.example.kpkn.domain.training.insights.RpeConversion.recordedEffort(completed).value,
            finishRecords = buildFinishRecords(completed, presentation.history),
        )
        WorkoutStorySheet(data = story, hazeState = overlayHazeState, options = headerStoryOptions,
            onOptionsChange = { headerStoryOptions = it }, shareAfterSave = false,
            onShareAfterSaveChange = {}, onDismiss = { storyFromHeader = false })
    }
    LaunchedEffect(uiState.showFinishSheet) {
        if (!uiState.showFinishSheet) { recordedFinishStory = null; viewModel.pendingFinishStoryShare = null }
    }

    // ─── Finish sheet ─────────────────────────────────────────────────────────
    // Aviso one-shot del guard P0 de sesión vacía (finish abortado sin series).
    LaunchedEffect(uiState.emptyFinishGuardNotice) {
        val notice = uiState.emptyFinishGuardNotice
        if (notice != null) {
            android.widget.Toast.makeText(context, notice, android.widget.Toast.LENGTH_LONG).show()
            viewModel.consumeEmptyFinishGuardNotice()
        }
    }
    LaunchedEffect(uiState.finishWarning) {
        val warning = uiState.finishWarning
        if (warning != null) {
            // Con la hoja de cierre abierta el aviso se lee dentro de ella (en rojo suave sobre «Guardar sesión»), no en un toast.
            if (!uiState.showFinishSheet) android.widget.Toast.makeText(context, warning, android.widget.Toast.LENGTH_LONG).show()
            viewModel.consumeFinishWarning()
        }
    }
    LaunchedEffect(uiState.workoutToastNotice) {
        val notice = uiState.workoutToastNotice
        if (notice != null) {
            android.widget.Toast.makeText(context, notice, android.widget.Toast.LENGTH_SHORT).show()
            viewModel.consumeWorkoutToastNotice()
        }
    }
    if (uiState.showFinishSheet) {
        val completionMs = uiState.finishResumeSnapshot?.completionInstantIso?.let {
            runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull()
        } ?: System.currentTimeMillis()
        RecordedSessionFinishSheet(
            name = session.name,
            completedExercises = completedExercisesForSummary,
            durationMinutes = ((completionMs - uiState.startTimeMs) / 60_000).toInt().coerceAtLeast(0),
            durationSeconds = ((completionMs - uiState.startTimeMs) / 1_000).toInt().coerceAtLeast(0),
            initialNotes = uiState.sessionNotes,
            saving = uiState.isFinishingWorkout,
            calibrationDecisions = uiState.calibrationDecisions,
            plannedSets = sessionPaceWork(visibleExercises, uiState.completedSets, uiState.omittedSetKeys).total,
            targetMinutes = resolveEffectiveSessionTargetMinutes(uiState.customTargetDurationMinutes, uiState.targetDurationMinutes, session?.targetDurationMinutes),
            errorMessage = uiState.finishWarning,
            onNotesCommitted = { viewModel.setSessionNotes(it, flush = true) },
            discomforts = uiState.postExerciseFeedbackByExerciseId.values.flatMap { it.discomfortIds }.filter { it != "none" }.distinct(),
            presentation = viewModel.finishPresentationContext(),
            checklist = uiState.sessionChecklist,
            onAddTask = viewModel::addSessionChecklistItem,
            onToggleTask = viewModel::toggleSessionChecklistItem,
            onRemoveTask = viewModel::removeSessionChecklistItem,
            onSummaryReady = viewModel::announceWorkoutSessionSummary,
            pendingSeriesNotice = buildPendingSeriesNotice(viewModel.pendingSeriesSteps(uiState)),
            onContinuePending = viewModel::continuePendingSeriesFromFinish,
            pendingProgramChangesCount = uiState.pendingStructuralChanges.size,
            onSavePendingProgramChanges = { viewModel.commitPendingProgramChangesPermanent() },
            onDiscardPendingProgramChanges = viewModel::discardPendingProgramChangesToSessionOnly,
            onShareAfterSave = { story,options -> recordedFinishStory=story to options; viewModel.pendingFinishStoryShare = recordedFinishStory },
            onCancelShareAfterSave = { recordedFinishStory = null; viewModel.pendingFinishStoryShare = null },
            onNotes = viewModel::setSessionNotes,
            onAlbum = { viewModel.mediaCapture.openAlbumSheet() },
            sessionSaved = uiState.finishSessionSaved,
            onFinishDone = viewModel::completePostSaveFinish,
            onConfirm = { notes, effort ->
                val shareIntent = recordedFinishStory
                var shareConsumed = false
                viewModel.finishWorkout(
                    notes = notes,
                    fatigueLevel = 0,
                    closingFeedback = SessionClosingFeedback(
                        discomforts = emptyList(), sessionEffortRpe = effort,
                        finishOperationId = uiState.finishResumeSnapshot?.finishOperationId,
                        completionInstantIso = uiState.finishResumeSnapshot?.completionInstantIso,
                    ),
                    deferCompletionForStory = true,
                    onComplete = {
                        if (!shareConsumed) {
                            shareConsumed = true
                            recordedFinishStory = null
                            viewModel.pendingFinishStoryShare = null
                            shareIntent?.let { (story, options) ->
                                WorkoutShareService.shareAfterFinish(context.applicationContext, story, options)
                            }
                        }
                    },
                )
            },
            onDismiss = {
                recordedFinishStory = null
                viewModel.pendingFinishStoryShare = null
                if (uiState.finishSessionSaved) viewModel.completePostSaveFinish() else viewModel.hideFinish()
            },
            onDiscardEmpty = {
                recordedFinishStory = null
                viewModel.pendingFinishStoryShare = null
                viewModel.cancelWorkout()
            },
        )
    }

    if (uiState.showVoiceCaptureModeDialog) {
        // The tutorial and workout controller share one remote ASR engine. Transfer
        // ownership only after the old capture has actually stopped.
        var voicePortReady by remember { mutableStateOf(false) }
        var voiceStopFailed by remember { mutableStateOf(false) }
        var voiceStopAttempt by remember { mutableIntStateOf(0) }
        LaunchedEffect(voiceStopAttempt) {
            voicePortReady = false
            voiceStopFailed = false
            viewModel.disableVoice()
            val stopped = try {
                com.example.kpkn.services.workout.WorkoutVoiceRuntime.stopEngineAndAwaitWithoutUiCallback()
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
              catch (_: Exception) { false }
            voicePortReady = stopped
            voiceStopFailed = !stopped
        }
        if (voiceStopFailed) {
            com.example.kpkn.screens.workout.components.LiveAlert(
                title = "Preparar el micrófono",
                text = "No se pudo cerrar la captura anterior. Puedes volver a intentarlo.",
                primaryLabel = "Reintentar", onPrimary = { voiceStopAttempt++ },
                secondaryLabel = "Volver", onSecondary = viewModel::hideVoiceCaptureModeDialog,
                onDismiss = viewModel::hideVoiceCaptureModeDialog,
                icon = com.example.kpkn.ui.components.icons.KpknLineIcons.Mic,
            )
        }
        if (voicePortReady) VoiceCaptureModeDialog(
            onChosen = { mode ->
                viewModel.setVoiceCaptureMode(mode)
                viewModel.hideVoiceCaptureModeDialog()
                viewModel.enableVoice(mode)
            },
            onDismissRequest = { viewModel.hideVoiceCaptureModeDialog() },
        )
    }

    // Prototipo 02 (`conflict` → `discard`): primero «Ya hay una sesión en curso»; descartar pide una segunda confirmación.
    var reviewingDiscard by remember { mutableStateOf(false) }
    uiState.pendingOngoingConflict?.let { existing ->
        if (!reviewingDiscard) {
            com.example.kpkn.screens.workout.components.LiveAlert(
                title = "Ya hay una sesión en curso",
                text = "Puedes reanudar ${existing.session.name}. Empezar otra descartaría la sesión pendiente.",
                primaryLabel = "Reanudar sesión",
                onPrimary = {
                    val existingProgramId = existing.programId
                    val existingSessionId = existing.session.id
                    viewModel.dismissOngoingConflict()
                    onOpenExistingWorkout(existingProgramId, existingSessionId)
                },
                secondaryLabel = "Revisar descarte",
                onSecondary = { reviewingDiscard = true },
                onDismiss = {
                    viewModel.dismissOngoingConflict()
                    onBack()
                },
                tag = "live-conflict-alert",
            )
        } else {
            com.example.kpkn.screens.workout.components.LiveAlert(
                title = "¿Descartar la sesión pendiente?",
                text = "Se perderían los datos de esa sesión que todavía no hayas guardado.",
                primaryLabel = "Conservar sesión",
                onPrimary = { reviewingDiscard = false },
                secondaryLabel = "Descartar sesión",
                onSecondary = {
                    reviewingDiscard = false
                    viewModel.confirmDiscardOngoingAndStart()
                },
                dangerSecondary = true,
                onDismiss = { reviewingDiscard = false },
                tag = "live-discard-alert",
            )
        }
    }

    if (uiState.pendingOngoingCorrupt) {
        com.example.kpkn.screens.workout.components.LiveAlert(
            title = "No se pudo leer el entrenamiento",
            text = "No se pudo leer el entrenamiento en curso. Puedes reintentar o descartarlo.",
            primaryLabel = "Volver",
            onPrimary = {
                viewModel.dismissOngoingCorrupt()
                onBack()
            },
            secondaryLabel = "Descartar y empezar este",
            onSecondary = { viewModel.confirmDiscardOngoingAndStart() },
            dangerSecondary = true,
            onDismiss = {
                viewModel.dismissOngoingCorrupt()
                onBack()
            },
            icon = com.example.kpkn.ui.components.icons.KpknLineIcons.Alert,
        )
    }

    uiState.cancellationError?.let { error ->
        com.example.kpkn.screens.workout.components.LiveAlert(
            title = "No se pudo cancelar el entreno",
            text = error,
            primaryLabel = if (uiState.isCancellingWorkout) "Reintentando…" else "Reintentar",
            onPrimary = { if (!uiState.isCancellingWorkout) viewModel.cancelWorkout() },
            primaryEnabled = !uiState.isCancellingWorkout,
            onDismiss = {}, dismissible = false,
            icon = com.example.kpkn.ui.components.icons.KpknLineIcons.Alert,
        )
    }

    if (
        uiState.startPersistenceError != null &&
        uiState.pendingOngoingConflict == null &&
        !uiState.pendingOngoingCorrupt
    ) {
        com.example.kpkn.screens.workout.components.LiveAlert(
            title = "No se pudo iniciar el entreno",
            text = "Tus datos se conservan. Puedes reintentar el inicio.",
            primaryLabel = "Reintentar", onPrimary = { viewModel.retryStartWorkout() },
            onDismiss = {}, dismissible = false,
            icon = com.example.kpkn.ui.components.icons.KpknLineIcons.Alert,
        )
    }

    // Modo Voz como capa (iteración 03): la cápsula flota sobre la sesión mientras la voz está en uso (también en pausa) y se abre
    // hacia arriba con los registros. «Desactivar Modo Voz» la retira.
    var voiceCapsuleVisible by rememberSaveable(programId, sessionId) { mutableStateOf(false) }
    LaunchedEffect(uiState.voiceSessionEnabled) { if (uiState.voiceSessionEnabled) voiceCapsuleVisible = true }
    val guideSpeech by com.example.kpkn.services.workout.TechniqueCaptureVoiceLink.guideSpeech.collectAsStateWithLifecycle()
    val recorderOpen by com.example.kpkn.services.workout.TechniqueCaptureVoiceLink.recorderOpen.collectAsStateWithLifecycle()
    LaunchedEffect(guideSpeech) {
        if (guideSpeech != null) {
            kotlinx.coroutines.delay(4_500)
            com.example.kpkn.services.workout.TechniqueCaptureVoiceLink.guideSpeechShown()
        }
    }
    // La capa viva lee la frase parcial, el nivel del micrófono y el TTS solo dentro de la cápsula (no recomponen la pantalla).
    val voiceLive = viewModel.voiceLive.collectAsStateWithLifecycle()
    val voiceLevelDb = viewModel.voiceLevelDb.collectAsStateWithLifecycle()
    // La frase que el parser acaba de llevar al borrador de una serie: «Entendido» y el vuelo de sus valores a su campo.
    val voiceApplied = uiState.voiceUiState as? WorkoutVoiceUiState.Applied
    val voiceHeard = remember(voiceApplied) {
        voiceApplied?.let { applied ->
            val exercise = visibleExercises.firstOrNull { it.id == applied.exerciseId }
            val unit = when (exercise?.let { ex -> ex.sets.getOrNull(applied.setIdx)?.resolveUnitModeV2(ex.trainingMode) }) {
                com.example.kpkn.data.models.UnitModeV2.TIME -> "s"
                com.example.kpkn.data.models.UnitModeV2.DISTANCE -> "m"
                com.example.kpkn.data.models.UnitModeV2.CUSTOM -> exercise?.customUnit?.takeIf { it.isNotBlank() } ?: "u"
                else -> "reps"
            }
            com.example.kpkn.screens.workout.components.voiceHeardCapture(
                applied, exercise?.let(::displayWorkoutExerciseName) ?: applied.exerciseId, unit, System.currentTimeMillis(),
            )
        }
    }
    if (voiceCapsuleVisible || showVoiceConversation) {
        com.example.kpkn.screens.workout.components.VoiceCapsuleLayer(
            entries = voiceHistory,
            commands = voiceCommands,
            voiceEnabled = uiState.voiceSessionEnabled,
            context = com.example.kpkn.screens.workout.components.VoiceCapsuleContext(
                exerciseName = currentExercise?.let(::displayWorkoutExerciseName) ?: session.name,
                setLabel = "serie ${uiState.currentSetIdx + 1}",
                captureModeLabel = when (settings.voiceCaptureMode) {
                    com.example.kpkn.data.models.VoiceCaptureMode.HANDS_FREE -> "Manos libres"
                    com.example.kpkn.data.models.VoiceCaptureMode.MUSIC -> "Con música"
                },
                resting = uiState.isRestTimerRunning,
                capturing = recorderOpen,
                listView = liveSessionView == LiveSessionView.LIST,
                restRemainingSeconds = restTimerRemaining.takeIf { uiState.isRestTimerRunning },
                plannedReps = currentExercise?.sets?.getOrNull(uiState.currentSetIdx)?.targetReps,
            ),
            expanded = showVoiceConversation,
            onExpandedChange = { showVoiceConversation = it },
            bottomPadding = if (liveSessionView == LiveSessionView.LIST) 22.dp else dockBottomClearance + 8.dp,
            notice = voiceHistoryNotice,
            guideSpeech = guideSpeech,
            onStopGuide = { com.example.kpkn.services.workout.TechniqueCaptureVoiceLink.requestStopGuide() },
            onTogglePause = {
                if (uiState.voiceSessionEnabled) viewModel.pauseVoiceConversation()
                else viewModel.resumeVoiceConversation()
            },
            onDisable = {
                viewModel.disableVoice()
                voiceCapsuleVisible = false
                showVoiceConversation = false
            },
            onListenExample = viewModel::speakVoiceExample,
            onConfirmCorrection = { entryId, weight, reps, rir ->
                viewModel.correctVoiceHistoryCapture(entryId, weight, reps, rir)
            },
            onUndo = viewModel::undoVoiceHistoryCapture,
            onDiscard = viewModel::discardVoiceHistoryCapture,
            modifier = Modifier.navigationBarsPadding(),
            live = voiceLive,
            levelDb = voiceLevelDb,
            heard = voiceHeard,
            onStopSpeech = viewModel::stopVoiceSpeech,
            onFlightArmedChange = viewModel::setVoiceFlightArmed,
            onValuesDelivered = viewModel::onVoiceValuesDelivered,
        )
    }
}

/**
 * Lo que se ve mientras la sesión en vivo termina de abrirse (pedido del usuario, 29-oct: fuera la pantalla «Cargando sesión de
 * entrenamiento…»). Es el armazón de la propia sesión: el mismo fondo de la pantalla, la cápsula de la sesión y la tarjeta en su sitio,
 * quietas, sin giro, sin texto y sin botón, así que al llegar los datos solo se rellena lo que ya estaba. Si la apertura falla
 * (la sesión ya no está en el programa o la lectura dio error) pasa a un aviso con «Reintentar» y «Volver».
 */
@Composable
private fun WorkoutOpeningFrame(
    failed: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
) {
    BackHandler { onBack() }
    val capsuleShape = RoundedCornerShape(30.dp)
    val cardShape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(capsuleShape)
                    .background(com.example.kpkn.ui.components.KpknFloating.Surface)
                    .border(1.dp, com.example.kpkn.ui.components.KpknFloating.Border, capsuleShape),
            )
            Box(
                modifier = Modifier
                    .padding(top = 18.dp, bottom = 120.dp)
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(cardShape)
                    .background(Color.White.copy(alpha = 0.035f)),
            )
        }
        if (failed) {
            com.example.kpkn.screens.workout.components.LiveAlert(
                title = "No se pudo abrir la sesión",
                text = "Tus datos se conservan. Puedes reintentar o volver.",
                primaryLabel = "Reintentar",
                onPrimary = onRetry,
                secondaryLabel = "Volver",
                onSecondary = onBack,
                onDismiss = onBack,
                icon = com.example.kpkn.ui.components.icons.KpknLineIcons.Alert,
                tag = "live-open-failed",
            )
        }
    }
}
