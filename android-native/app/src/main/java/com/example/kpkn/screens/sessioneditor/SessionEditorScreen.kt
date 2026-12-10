package com.example.kpkn.screens.sessioneditor

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.LazyItemScope
import com.example.kpkn.domain.exercises.resolveCatalogInfoForDisplay
import com.example.kpkn.screens.sessioneditor.components.LocalEdListDragging
import com.example.kpkn.screens.sessioneditor.design.edEditorDragAutoScrollDelta
import com.example.kpkn.ui.design.KpknSurface
import com.example.kpkn.ui.design.depth.KpknGradient
import com.example.kpkn.ui.design.depth.kpknGradient
import com.example.kpkn.screens.sessioneditor.frame.EdMotion
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.kpkn.data.exercises.catalogExerciseIndex
import com.example.kpkn.data.models.*
import com.example.kpkn.domain.exercises.*
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.sessioneditor.components.rememberSessionEditorSpacing
import com.example.kpkn.ui.components.KpknAlertDialog
import com.example.kpkn.ui.components.KpknSnackbar
import com.example.kpkn.ui.components.KpknSheet
import com.example.kpkn.ui.components.SnackbarType
import com.example.kpkn.ui.components.showKpknSnackbar
import com.example.kpkn.ui.design.KpknPrimaryPill
import com.example.kpkn.ui.design.KpknType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

import com.example.kpkn.screens.sessioneditor.components.SessionExerciseDetailSheet
import com.example.kpkn.screens.sessioneditor.components.sheets.SessionEditorSheets
import com.example.kpkn.screens.sessioneditor.components.assistant.AsRulesActions
import com.example.kpkn.screens.sessioneditor.components.assistant.AssistantCallbacks
import com.example.kpkn.screens.sessioneditor.components.sheets.AssistantGlassOverlay
import com.example.kpkn.screens.sessioneditor.frame.SessionEditorFrameBlockNotice
import com.example.kpkn.screens.sessioneditor.frame.FrameAddActions
import com.example.kpkn.screens.sessioneditor.frame.SessionEditorFrameBottomBar
import com.example.kpkn.screens.sessioneditor.frame.SessionEditorFrameBottomBarHeight
import com.example.kpkn.screens.sessioneditor.frame.SessionEditorFrameHeader
import com.example.kpkn.screens.sessioneditor.frame.SessionEditorFrameTopBar
import com.example.kpkn.screens.sessioneditor.frame.SessionEditorFrameTopBarHeight
import com.example.kpkn.screens.sessioneditor.frame.SessionEditorFrameWeekSheet
import com.example.kpkn.screens.sessioneditor.frame.adjacentWeekDay
import com.example.kpkn.screens.sessioneditor.frame.frameDayIndex
import com.example.kpkn.screens.sessioneditor.frame.frameDayLabel
import com.example.kpkn.screens.sessioneditor.frame.frameDayWeekLabel
import com.example.kpkn.screens.sessioneditor.frame.frameWeekNumber
import com.example.kpkn.screens.sessioneditor.frame.isRedundantWhileSaveBlocked
import com.example.kpkn.screens.sessioneditor.frame.SessionEditorLoadErrorState
import com.example.kpkn.screens.sessioneditor.frame.SessionEditorLoadingState
import com.example.kpkn.screens.sessioneditor.frame.sessionFrameSummaryChips
import com.example.kpkn.screens.sessioneditor.design.SessionEditorDropHintBanner
import com.example.kpkn.screens.sessioneditor.frame.frameVariantName
import com.example.kpkn.screens.sessioneditor.frame.frameWeekOrder
import com.example.kpkn.screens.sessioneditor.frame.neighbourSessionDay
import com.example.kpkn.screens.sessioneditor.frame.nextFreeVariant
import com.example.kpkn.screens.sessioneditor.frame.primarySessionOnDay
import com.example.kpkn.screens.sessioneditor.frame.sessionFrameSummary
import com.example.kpkn.screens.onboarding.design.wizardReducedMotion
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlin.math.roundToInt
import com.example.kpkn.ui.components.KpknAlertDialog
import com.example.kpkn.screens.workout.RepairBenchmarkTrace

private fun importedEditorDisplayName(name: String): String =
    Regex("(?i)^d[ií]a\\s*\\d+\\s*[—–·-]\\s*").replace(name, "").trim().ifBlank { name }


@Composable
fun SessionEditorScreen(
    programId: String,
    sessionId: String,
    onBack: () -> Unit,
    onOpenExerciseDetail: (String) -> Unit = {},
    onOpenCatalog: ((CatalogLaunchRequest) -> Unit)? = null,
    catalogResult: CatalogResult? = null,
    onCatalogResultConsumed: () -> Unit = {},
    onSavedAndExit: () -> Unit = onBack,
    draftWeekId: String? = null,
    draftMacroIndex: Int? = null,
    draftMesoIndex: Int? = null,
    draftDayOfWeek: Int? = null,
    repairBenchmarkEditorRequestId: Long = 0L,
    importedProgramStore: ImportedProgramEditorStore? = null,
    importedOriginTitle: String? = null,
    importedOriginText: String? = null,
    viewModel: SessionEditorViewModel = viewModel(
        key = importedProgramStore?.let { "import-editor:${it.instanceKey}:$sessionId" },
        factory = SessionEditorViewModel.factory(
            programId = programId,
            sessionId = sessionId,
            draftWeekId = draftWeekId,
            draftMacroIndex = draftMacroIndex,
            draftMesoIndex = draftMesoIndex,
            draftDayOfWeek = draftDayOfWeek,
            importedProgramStore = importedProgramStore,
        )
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val allTemplates by viewModel.allTemplates.collectAsStateWithLifecycle()
    val userTemplates by viewModel.userTemplates.collectAsStateWithLifecycle()
    val templatesReady by viewModel.templatesReady.collectAsStateWithLifecycle()
    val corruptTemplateIds by viewModel.corruptTemplateIds.collectAsStateWithLifecycle()
    // Aviso fijo del guardado automático cuando el cortafuegos o la validación lo bloquean (ER1a §5).
    val autoSaveBlock by viewModel.autoSaveBlock.collectAsStateWithLifecycle()
    val archivedUserTemplates = remember(userTemplates) { userTemplates.filter { it.isArchived } }
    val session = uiState.activeVariantSession ?: uiState.session
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    // La hoja «Semana» (el navegador de días y sesiones) se abre desde el texto de la píldora de la fila superior.
    var showWeekSheet by rememberSaveable { mutableStateOf(false) }
    var pendingAutoExpandExerciseId by rememberSaveable { mutableStateOf<String?>(null) }
    var showImportedOrigin by rememberSaveable(sessionId) { mutableStateOf(false) }
    var catalogRequestInFlight by rememberSaveable { mutableStateOf(false) }
    var catalogRequestId by rememberSaveable { mutableStateOf<String?>(null) }
    // La ficha del catálogo de un ejercicio de la sesión se abre dentro del editor (ER1f): «Ficha» de las acciones rápidas.
    var editorDetailExerciseId by rememberSaveable { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun openAssistantSheet() {
        // Dismiss the group-name BasicTextField before the overlay is composed;
        // otherwise Android can keep its yellow insertion handle visible above
        // the sheet even though the field is visually covered.
        clearSessionEditorAssistantFocus(focusManager, keyboardController)
        viewModel.openSheet(SessionEditorSheet.ASSISTANT)
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    // Al pasar a segundo plano, lo pendiente va también al programa (ER1a §5).
                    viewModel.flushProgramAutoSaveInBackground()
                    viewModel.saveDraftForExit()
                }
                Lifecycle.Event.ON_STOP -> viewModel.saveDraftForExit()
                Lifecycle.Event.ON_RESUME -> {
                    // The editor ViewModel already owns the current session and
                    // process-death recovery loads it in init. Reloading every
                    // resume races catalog results (and other unsaved edits),
                    // replacing them with the pre-navigation draft.
                    val current = viewModel.uiState.value
                    if (current.session == null || current.loadErrorMessage != null) {
                        viewModel.retryLoadSession()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.saveDraftForExit()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Guardado automático (ER1a §5): cada cambio de la sesión o de sus reglas, y la sesión recién cargada con cambios
    // pendientes, programan el guardado en el programa al quedarse quieta la mano (1,2 s).
    LaunchedEffect(uiState.session, uiState.ruleDefaults, uiState.partRuleDefaults, uiState.ruleLimits, uiState.pendingTransferToDays) {
        if (viewModel.currentUiState.hasUnsavedChanges) viewModel.scheduleProgramAutoSave()
    }

    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.updateBackgroundValue(uri.toString(), SessionBackgroundType.IMAGE)
        }
    }

    val hazeState = remember { HazeState() }

    // Pulido v1 · cardio del editor: los avisos de la tarjeta de cardio (plantilla aplicada, bloque duplicado…) salen en la misma snackbar.
    LaunchedEffect(viewModel) {
        com.example.kpkn.screens.sessioneditor.components.CardioMessages.flow.collect { viewModel.showCardioMessage(it) }
    }

    // Snackbar for auto-save and navigation messages from ViewModel
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            // ED-A · A6: un solo aviso por estado. Si el aviso fijo de «guardado bloqueado» ya cuenta lo mismo, la snackbar no lo repite.
            if (isRedundantWhileSaveBlocked(msg, autoSaveBlock?.message)) {
                viewModel.clearSnackbarMessage()
                return@LaunchedEffect
            }
            val draftFailure = msg.startsWith("No se pudieron guardar tus cambios") ||
                msg.startsWith("No se pudieron descartar tus cambios")
            val isDangerMsg = draftFailure ||
                msg.startsWith("No se pudo") ||
                msg.startsWith("No pudimos") ||
                msg.startsWith("Error")
            val isWarningMsg = !isDangerMsg && (
                msg.contains("falta", ignoreCase = true) ||
                    msg.contains("revisa", ignoreCase = true) ||
                    msg.contains("inválid", ignoreCase = true) ||
                    msg.contains("bloquead", ignoreCase = true) ||
                    msg.contains("sin cambios", ignoreCase = true)
                )
            val snackbarType = when {
                isDangerMsg -> SnackbarType.DANGER
                isWarningMsg -> SnackbarType.SUGGESTION
                else -> SnackbarType.SUCCESS
            }
            val action = snackbarHostState.showKpknSnackbar(
                msg,
                snackbarType,
                actionLabel = if (draftFailure) "Reintentar" else null,
            )
            viewModel.clearSnackbarMessage()
            if (action == SnackbarResult.ActionPerformed && draftFailure) {
                scope.launch {
                    if (msg.startsWith("No se pudieron descartar")) {
                        val pendingSwitch = uiState.pendingSessionSwitchId != null
                        val discarded = if (pendingSwitch) {
                            viewModel.discardAndSwitchPendingSessionAndAwait()
                        } else {
                            viewModel.discardDraftForCurrentSessionAndAwait()
                        }
                        if (discarded && !pendingSwitch) {
                            onBack()
                        }
                    } else {
                        viewModel.saveDraftForExitAndAwait()
                    }
                }
            }
        }
    }

    val editorSpacing = rememberSessionEditorSpacing()
    val density = LocalDensity.current
    // La lista deja sitio para la isla inferior y para la barra de gestos, para que no tape el último elemento.
    val navigationBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Pulido v1 · EDITOR · A2: 128 dp de margen inferior en el lienzo (`.ed-scroll`): la barra (12 + 64) y 42 dp libres encima.
    val contentBottomPadding = navigationBarBottom + SessionEditorFrameBottomBarHeight + 54.dp
    // Arriba, igual: la fila superior (barra de estado + islas de vidrio, y el aviso de guardado si lo hay) flota sobre la lista, que pasa
    // por debajo. Mientras no se haya medido la fila, el hueco es la barra de estado + 56 dp; después, lo que mida de verdad.
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var topOverlayPx by remember { mutableIntStateOf(0) }
    // Pulido v1 · EDITOR · A2: el lienzo deja 12 dp entre la isla y el principio del contenido (`.ed-scroll{padding-top:104px}` con la isla a 36 + 56).
    val listTopPadding = maxOf(statusBarTop + SessionEditorFrameTopBarHeight + 8.dp, with(density) { topOverlayPx.toDp() }) + 12.dp
    val fabBottomPadding = editorSpacing.fabBottomPadding
    val exerciseInfoById = catalogExerciseIndex()

    // The editor keeps its ViewModel state while the catalog is on the navigation
    // stack. The route returns only IDs, then the existing mutation methods apply
    // them and close the picker.
    LaunchedEffect(uiState.sheet, onOpenCatalog) {
        if (uiState.sheet != SessionEditorSheet.EXERCISE_PICKER || onOpenCatalog == null) {
            if (uiState.sheet != SessionEditorSheet.EXERCISE_PICKER) catalogRequestInFlight = false
            return@LaunchedEffect
        }
        if (!catalogRequestInFlight) {
            catalogRequestInFlight = true
            val request = uiState.catalogLaunchRequest()
            catalogRequestId = request.requestId
            onOpenCatalog(request)
        }
    }
    LaunchedEffect(catalogResult?.requestId) {
        val result = catalogResult ?: return@LaunchedEffect
        if (catalogRequestId != null && result.requestId != catalogRequestId) {
            val expectedRequestId = catalogRequestId
            android.util.Log.e("SessionEditorScreen", "Rejecting catalog result for unknown requestId=${result.requestId}; expected=$expectedRequestId")
            onCatalogResultConsumed()
            catalogRequestInFlight = false
            catalogRequestId = null
            val action = snackbarHostState.showKpknSnackbar(
                message = "No se pudo aplicar la selección de ejercicios. Vuelve a intentarlo.",
                type = SnackbarType.DANGER,
                actionLabel = "Reintentar",
            )
            if (action == SnackbarResult.ActionPerformed && onOpenCatalog != null) {
                val retry = uiState.catalogLaunchRequest()
                catalogRequestInFlight = true
                catalogRequestId = retry.requestId
                onOpenCatalog(retry)
            } else {
                viewModel.closeSheet()
            }
            return@LaunchedEffect
        }
        val targetPartId = uiState.pickerTargetPartId
        val targetExerciseId = uiState.pickerTargetExerciseId
        val expectedRequest = uiState.catalogLaunchRequest(catalogRequestId ?: result.requestId)
        if (catalogRequestId != null && !result.isValidFor(expectedRequest)) {
            android.util.Log.e("SessionEditorScreen", "Catalog result rejected: invalid request context/action/version")
            val action = snackbarHostState.showKpknSnackbar(
                message = "No se pudo aplicar la selección de ejercicios. Vuelve a intentarlo.",
                type = SnackbarType.DANGER,
                actionLabel = "Reintentar",
            )
            onCatalogResultConsumed()
            catalogRequestInFlight = false
            catalogRequestId = null
            if (action == SnackbarResult.ActionPerformed && onOpenCatalog != null) {
                val retry = expectedRequest.copy(requestId = UUID.randomUUID().toString())
                catalogRequestInFlight = true
                catalogRequestId = retry.requestId
                onOpenCatalog(retry)
            } else {
                viewModel.closeSheet()
            }
            return@LaunchedEffect
        }
        if (result.canceled) {
            viewModel.closeSheet()
        } else {
            val unresolved = result.unresolvedSelectionIds(exerciseInfoById)
            if (unresolved.isNotEmpty()) {
                android.util.Log.e("SessionEditorScreen", "Catalog result rejected atomically; unresolved=$unresolved")
                val action = snackbarHostState.showKpknSnackbar(
                    message = "No se pudieron resolver todos los ejercicios; vuelve a intentarlo",
                    type = SnackbarType.DANGER,
                    actionLabel = "Reintentar",
                )
                onCatalogResultConsumed()
                catalogRequestInFlight = false
                catalogRequestId = null
                if (action == SnackbarResult.ActionPerformed && onOpenCatalog != null) {
                    val retry = expectedRequest.copy(requestId = UUID.randomUUID().toString())
                    catalogRequestInFlight = true
                    catalogRequestId = retry.requestId
                    onOpenCatalog(retry)
                } else {
                    viewModel.closeSheet()
                }
                return@LaunchedEffect
            }
            val infos = result.resolveSelectedInfos(exerciseInfoById)
            if (result.commitAction == CatalogCommitAction.CREATE_SUPERSET && targetExerciseId == null) {
                viewModel.addExercisesAsSupersetToPart(
                    partId = targetPartId,
                    infos = infos,
                    config = result.supersetConfig ?: CatalogSupersetConfig(),
                )
            } else if (targetExerciseId != null) {
                infos.firstOrNull()?.let { info ->
                    viewModel.replaceExerciseInPart(targetPartId, targetExerciseId, info)
                } ?: viewModel.closeSheet()
            } else if (infos.isNotEmpty()) {
                viewModel.addExercisesToPart(targetPartId, infos)
            } else {
                viewModel.closeSheet()
            }
        }
        catalogRequestId = null
        onCatalogResultConsumed()
    }
    val dragController = viewModel.dragController
    val dragUi by viewModel.dragUiState.collectAsStateWithLifecycle()
    val partBounds = dragController.partBounds
    val partContentBounds = dragController.partContentBounds
    val exerciseBounds = dragController.exerciseBounds
    var looseContentBounds by dragController::looseContentBounds
    val gripRegistry = remember { SessionEditorGripRegistry() }
    var dragHostWindowOrigin by remember { mutableStateOf(Offset.Zero) }
    var expandedExerciseIds by remember(session?.id) { mutableStateOf(emptySet<String>()) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val dragHaptics = LocalHapticFeedback.current
    LaunchedEffect(session?.id) {
        // Cambio de sesión: los bounds pertenecen al layout anterior.
        settleJob?.cancel()
        settleJob = null
        gripRegistry.clear()
        viewModel.clearDragForSessionChange()
    }
    LaunchedEffect(session?.parts, session?.exercises, uiState.collapsedPartIds) {
        val active = session ?: return@LaunchedEffect
        dragController.invalidateLayoutCachesIfIdle()
        dragController.pruneBounds(active, uiState.collapsedPartIds)
    }
    val draggingPartId = dragUi.draggingPartId
    val partDropTargetId = dragUi.partDropTargetId
    val partDropTargetIndex = dragUi.partDropTargetIndex
    val draggingExerciseId = dragUi.draggingExerciseId
    val draggingExercisePartId = dragUi.draggingExercisePartId
    val exerciseDropTargetKey = dragUi.exerciseDropTargetKey
    val exerciseDropTargetPartId = dragUi.exerciseDropTargetPartId
    val exerciseDropTargetIndex = dragUi.exerciseDropTargetIndex
    val exerciseDropOutOfRange = dragUi.exerciseDropOutOfRange
    var lazyColumnWindowBoundsRaw by remember { mutableStateOf<Rect?>(null) }
    // Ventana útil de la lista: sin el hueco superior que ocupa la fila de vidrio, porque `LazyListItemInfo.offset` cuenta desde ahí
    // (el padding superior no entra en el offset) y el auto-scroll del arrastre no debe activarse bajo las islas.
    val lazyColumnWindowBounds: Rect? = lazyColumnWindowBoundsRaw?.let { raw ->
        Rect(raw.left, raw.top + with(density) { listTopPadding.toPx() }, raw.right, raw.bottom)
    }

    fun currentListGeometry(): Map<String, Rect> {
        val windowBounds = lazyColumnWindowBounds ?: return emptyMap()
        val visible = listState.layoutInfo.visibleItemsInfo.mapNotNull { itemInfo ->
            val key = itemInfo.key as? String ?: return@mapNotNull null
            SessionEditorVisibleItem(key = key, offset = itemInfo.offset, size = itemInfo.size)
        }
        return collectSessionEditorListGeometry(visible, windowBounds, session)
    }

    fun beginExerciseDrag(
        partId: String,
        exerciseId: String,
        pointerWindow: Offset,
        explicitScope: ExerciseDragScope? = null,
    ): Boolean {
        settleJob?.cancel()
        settleJob = null
        if (expandedExerciseIds.isNotEmpty()) {
            expandedExerciseIds = emptySet()
        }
        val container = if (partId == SessionEditorDragController.LOOSE_PART_ID) {
            session?.exercises
        } else {
            session?.parts?.firstOrNull { it.id == partId }?.exercises
        }
        val groupId = container?.firstOrNull { it.id == exerciseId }?.supersetGroupRefOrLegacyId()
        val isSupersetBlock = groupId != null && (container?.count { it.supersetGroupRefOrLegacyId() == groupId } ?: 0) >= 2
        val scopeToUse = explicitScope ?: if (isSupersetBlock) ExerciseDragScope.BLOCK else ExerciseDragScope.INDIVIDUAL
        return dragController.beginExerciseDrag(
            partId = partId,
            exerciseId = exerciseId,
            grabOffset = Offset(24f, 24f),
            liveBounds = currentListGeometry().takeIf { it.isNotEmpty() },
            pointerStartWindow = pointerWindow,
            session = session,
            collapsedPartIds = uiState.collapsedPartIds,
            dragScope = scopeToUse,
        )
    }

    fun beginPartDrag(partId: String, grabRect: Rect?, pointerWindow: Offset?): Boolean {
        if (expandedExerciseIds.isNotEmpty()) {
            expandedExerciseIds = emptySet()
        }
        val geometry = currentListGeometry()
        val livePartBounds = geometry
            .filterKeys { it.startsWith("header|") }
            .mapKeys { it.key.removePrefix("header|") }
            .takeIf { it.isNotEmpty() }
        return dragController.beginPartDrag(
            partId = partId,
            livePartBounds = livePartBounds,
            liveStartRect = grabRect,
            pointerStartWindow = pointerWindow,
            groupedParts = session?.parts?.filterNot { it.isUncategorizedPart() },
        )
    }

    // Al soltar, congelamos el destino al instante y asentamos brevemente la ficha sin recalcular.
    val settleProgress = remember { Animatable(0f) }
    var settling by remember { mutableStateOf(false) }
    var settleFrom by remember { mutableStateOf(Offset.Zero) }
    var settleTo by remember { mutableStateOf(Offset.Zero) }
    val reducedMotionForDrag = wizardReducedMotion()

    fun commitFrozenExerciseDrag() {
        val activeSession = session ?: return
        val result = dragController.commitFrozenExerciseDrag(activeSession) { fromPartId, exerciseId, toPartId, toIndex ->
            viewModel.moveExerciseToPart(
                sourcePartId = fromPartId,
                exerciseId = exerciseId,
                targetPartId = toPartId,
                targetIndex = toIndex,
                moveAsGroup = dragController.draggingExerciseScope == ExerciseDragScope.BLOCK,
                targetGroupId = dragController.exerciseDropTargetGroupId,
            )
        }
        if (result == ExerciseDragEndResult.OutOfRange) {
            scope.launch {
                snackbarHostState.showKpknSnackbar("Zona no válida", SnackbarType.DANGER)
            }
        }
    }

    fun endExerciseDrag() {
        if (settling) return
        val frozen = dragController.freezeExerciseDropForSettle() ?: return
        val slot = dragController.dragSlotRect
        val start = dragController.dragStartExerciseRect
        val hasTarget = !frozen.outOfRange && frozen.targetIndex != null
        val activeSession = session
        val isNoOpOrInvalid = activeSession != null && frozen.targetPartId != null && frozen.targetIndex != null && run {
            val plan = planExerciseDrop(
                session = activeSession,
                sourcePartId = frozen.sourcePartId,
                exerciseId = frozen.exerciseId,
                scope = frozen.scope,
                targetPartId = frozen.targetPartId,
                targetIndex = frozen.targetIndex,
                targetGroupId = frozen.targetGroupId,
                outOfRange = frozen.outOfRange,
            )
            plan.kind == SessionEditorDropKind.NONE || plan.kind == SessionEditorDropKind.INVALID
        }
        if (slot == null || start == null || !hasTarget || isNoOpOrInvalid || reducedMotionForDrag) {
            commitFrozenExerciseDrag()
            return
        }
        settling = true
        settleFrom = dragController.draggingExerciseOffset
        val viewport = lazyColumnWindowBounds
        val clampedSlotTop = if (viewport != null) {
            slot.top.coerceIn(viewport.top, (viewport.bottom - slot.height).coerceAtLeast(viewport.top))
        } else {
            slot.top
        }
        settleTo = Offset(0f, clampedSlotTop - start.top)
        settleJob = scope.launch {
            try {
                settleProgress.snapTo(0f)
                settleProgress.animateTo(1f, tween(durationMillis = 160, easing = FastOutSlowInEasing))
                commitFrozenExerciseDrag()
            } finally {
                settling = false
                settleJob = null
            }
        }
    }

    fun cancelExerciseDrag() {
        settleJob?.cancel()
        settleJob = null
        settling = false
        dragController.cancelExerciseDrag()
    }

    if (session == null) {
        // ED-A · A6: una sola franja por estado (cargando, error), sin otro aviso encima.
        val loadErrorMessage = uiState.loadErrorMessage
        if (loadErrorMessage != null) {
            SessionEditorLoadErrorState(
                message = loadErrorMessage,
                onBack = onBack,
                onRetry = viewModel::retryLoadSession,
            )
        } else {
            SessionEditorLoadingState()
        }
        return
    }
    val sessionListItems = remember(
        session.parts,
        session.exercises,
        session.supersetGroups,
        session.cardioFirst,
        uiState.collapsedPartIds,
        uiState.strengthSpaceCommitted,
        uiState.cardioSpaceCommitted,
        uiState.cardioSpacePlacement,
    ) {
        buildSessionListItems(
            session = session,
            collapsedPartIds = uiState.collapsedPartIds,
            showStrengthDivider = uiState.strengthSpaceCommitted,
            cardioSpaceCommitted = uiState.cardioSpaceCommitted,
            cardioAtStart = when (uiState.cardioSpacePlacement) {
                CardioSpacePlacement.START -> true
                CardioSpacePlacement.END -> false
                null -> null
            },
        )
    }
    val scrollableListItems = remember(sessionListItems) {
        sessionListItems.drop(1)
    }
    val allExercisesForUi = remember(session.exercises, session.parts) { session.allExercises() }
    // ED-A · A3: qué pasaría si se soltara ahora el ejercicio que se arrastra; lo pinta el aviso de arriba y las señales de la lista.
    val dropPlan = if (draggingExerciseId != null) {
        planExerciseDrop(
            session = session,
            sourcePartId = draggingExercisePartId,
            exerciseId = draggingExerciseId,
            scope = dragController.draggingExerciseScope,
            targetPartId = exerciseDropTargetPartId,
            targetIndex = exerciseDropTargetIndex,
            targetGroupId = dragUi.exerciseDropTargetGroupId,
            outOfRange = exerciseDropOutOfRange,
        )
    } else {
        null
    }

    // Auto-scroll al ejercicio recién añadido (índice = Hero + offset en scrollable)
    LaunchedEffect(pendingAutoExpandExerciseId) {
        val expandId = pendingAutoExpandExerciseId ?: return@LaunchedEffect
        val targetIndex = lazyColumnIndexForExercise(scrollableListItems, expandId)
        if (targetIndex >= 0) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    val groupedParts = remember(session.parts) { session.parts.filterNot { it.isUncategorizedPart() } }
    fun updateExerciseDrag(delta: Offset) {
        val activeSession = session ?: return
        dragController.updateExerciseDrag(delta, activeSession, groupedParts)
    }

    fun projectedShiftFor(
        partId: String,
        index: Int,
        exerciseId: String,
        itemHeight: Float = (dragController.frozenExerciseBounds["$partId|$exerciseId"]
            ?: exerciseBounds["$partId|$exerciseId"])?.height ?: 88f,
    ): Float {
        val activeSession = session ?: return 0f
        return dragController.calculateProjectedShift(activeSession, partId, index, exerciseId, itemHeight)
    }

    // Salir (la flecha o el Atrás del sistema): guarda lo pendiente en el programa y, si lo bloquea, el borrador local. Sale igual:
    // lo escrito queda en el borrador y el aviso se ve al volver. Sin diálogo de «Salir del editor» (ER1a §5).
    fun exitEditor() {
        focusManager.clearFocus(force = true)
        scope.launch {
            viewModel.flushProgramAutoSaveAndAwait()
            if (viewModel.saveDraftForExitAndAwait()) onBack()
        }
    }
    BackHandler(enabled = uiState.sheet == SessionEditorSheet.NONE && !showWeekSheet) { exitEditor() }
    BackHandler(enabled = uiState.sheet == SessionEditorSheet.ASSISTANT) {
        viewModel.closeSheet()
    }

    var editorRootBounds by remember { mutableStateOf<Rect?>(null) }

    // Auto-scroll durante drag: congelado en cuanto el usuario suelta el dedo (settling == true).
    LaunchedEffect(draggingExerciseId, draggingPartId, settling, lazyColumnWindowBounds) {
        if (settling || (draggingExerciseId == null && draggingPartId == null)) return@LaunchedEffect
        while (isActive && !settling) {
            val viewport = lazyColumnWindowBounds
            if (viewport == null) {
                delay(16)
                continue
            }
            val pointerY: Float? = when {
                dragController.draggingExerciseId != null -> dragController.currentExercisePointer()?.y
                dragController.draggingPartId != null -> {
                    val partPointer = dragController.dragPartPointerStartWindow
                    if (partPointer != null) {
                        partPointer.y + dragController.draggingPartOffsetY
                    } else {
                        val start = dragController.dragStartPartRect
                        if (start != null) start.center.y + dragController.draggingPartOffsetY else null
                    }
                }
                else -> null
            }
            if (pointerY == null) {
                delay(16)
                continue
            }
            val canScroll = listState.layoutInfo.totalItemsCount > 0
            if (!canScroll) {
                delay(16)
                continue
            }
            val delta = edEditorDragAutoScrollDelta(pointerY, viewport.top, viewport.bottom, density.density)
            if (delta != 0f) {
                var consumed = 0f
                listState.scroll { consumed = scrollBy(delta) }
                if (consumed != 0f) {
                    dragController.applyScrollDelta(consumed, currentListGeometry())
                    if (dragController.draggingExerciseId != null) {
                        dragController.recomputeExerciseDropTarget()
                    } else if (dragController.draggingPartId != null) {
                        dragController.recomputePartDropTarget()
                    }
                }
            }
            delay(16)
        }
    }

    LaunchedEffect(draggingExerciseId, draggingPartId, settling) {
        if (settling || (draggingExerciseId == null && draggingPartId == null)) return@LaunchedEffect
        snapshotFlow {
            val window = lazyColumnWindowBounds
            val rows = listState.layoutInfo.visibleItemsInfo.map { item ->
                Triple(item.key as? String, item.offset, item.size)
            }
            window to rows
        }.collect { (window, rows) ->
            if (window == null || settling) return@collect
            val visible = rows.mapNotNull { (key, offset, size) ->
                key?.let { SessionEditorVisibleItem(it, offset, size) }
            }
            val geometry = collectSessionEditorListGeometry(visible, window, session)
            dragController.refreshVisibleGeometryDuringDrag(geometry)
            if (dragController.draggingExerciseId != null) {
                dragController.recomputeExerciseDropTarget()
            } else if (dragController.draggingPartId != null) {
                dragController.recomputePartDropTarget()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { editorRootBounds = it.boundsInWindow() }
            .drawWithContent {
                drawContent()
                RepairBenchmarkTrace.editorReadyDrawn(
                    requestId = repairBenchmarkEditorRequestId,
                    ready = session != null && uiState.loadErrorMessage == null,
                )
            },
    ) {
        // ER1a: fila superior fija, cabecera sin portada, lista, y barra inferior Añadir · Asistente · Reglas (sin FAB arrastrable).
        val currentDay = uiState.dayOfWeek ?: session.dayOfWeek
        val orderedWeekDays = remember(uiState.weekStartDay) { frameWeekOrder(uiState.weekStartDay) }
        val importedEditorContext = if (importedProgramStore == null) null else {
            val weekNumber = frameWeekNumber(uiState.roadmapOptions, uiState.weekId) ?: 1
            val dayIndex = frameDayIndex(orderedWeekDays, currentDay)
            "Semana $weekNumber · Día ${if (dayIndex >= 0) dayIndex + 1 else 1}"
        }
        val displaySessionName = if (importedEditorContext != null) importedEditorDisplayName(session.name) else session.name
        val importedEditorCaption = importedEditorContext?.let { "$it · $displaySessionName" }
        val sessionDays = remember(uiState.siblingSessions) { uiState.siblingSessions.mapNotNull { it.dayOfWeek }.toSet() }
        val previousDay = neighbourSessionDay(orderedWeekDays, currentDay, sessionDays, step = -1)
        val nextDay = neighbourSessionDay(orderedWeekDays, currentDay, sessionDays, step = 1)
        // Pulido v1 · EDITOR · A2: mientras un borrado espera su «Deshacer», los minutos y las fichas ya cuentan sin ese ejercicio (bajan al borrar y
        // suben al deshacer), aunque el ejercicio siga en la sesión durante los 5 s del aviso.
        val pendingRemovalId = uiState.pendingExerciseRemoval?.exerciseId
        val statsSession = remember(session, pendingRemovalId) {
            if (pendingRemovalId == null) session else session.withoutExercise(pendingRemovalId)
        }
        val statsExercises = remember(statsSession) { statsSession.allExercises() }
        val pendingMinutes = remember(statsSession, pendingRemovalId) {
            if (pendingRemovalId == null) null else sessionEditorDurationMinutes(statsSession)
        }
        // La duración sale de la misma fuente que el FAB de tiempo de antes (SE9/SE12): sin ejercicios, no hay minutos.
        val timeMinutes = sessionTimeFabMinutes(
            hasExercises = statsExercises.isNotEmpty(),
            breakdownMinutes = pendingMinutes ?: uiState.sessionTimeBreakdown?.totalMinutes,
            fallbackMinutes = uiState.estimatedDurationMinutes,
        )
        // Una sesión solo de cardio no cuenta series (ED-A · A2b): «2 ejercicios · ≈ 42 min».
        val summaryChips = sessionFrameSummaryChips(
            exercises = statsExercises.size,
            sets = statsSession.workingSetCount(),
            minutes = timeMinutes,
            showSets = !(statsExercises.isNotEmpty() && statsExercises.all { it.isCardio }),
        )

        // Cambio de día: el contenido nuevo entra deslizándose desde el lado del día (220 ms); con movimiento reducido, un fundido.
        val slideX = remember { Animatable(0f) }
        val slideAlpha = remember { Animatable(1f) }
        val reducedMotion = wizardReducedMotion()
        var listWidthPx by remember { mutableIntStateOf(0) }
        var shownSessionId by remember { mutableStateOf<String?>(null) }
        var shownDay by remember { mutableStateOf<Int?>(null) }
        var slideForward by remember { mutableStateOf(true) }
        LaunchedEffect(session.id) {
            val previousId = shownSessionId
            val previousDayValue = shownDay
            shownSessionId = session.id
            shownDay = currentDay
            if (previousId == null || previousId == session.id) return@LaunchedEffect
            val oldIndex = frameDayIndex(orderedWeekDays, previousDayValue)
            val newIndex = frameDayIndex(orderedWeekDays, currentDay)
            slideForward = oldIndex < 0 || newIndex < 0 || newIndex >= oldIndex
            if (reducedMotion) {
                slideAlpha.snapTo(0f)
                slideAlpha.animateTo(1f, tween(durationMillis = 120))
            } else {
                // pulido:animacion ed-J11 el contenido entra 240 ms con --ed-ease desde 40 dp del lado del día y fundiéndose (`sc.animate(...)`)
                val travel = with(density) { 40.dp.toPx() }
                slideAlpha.snapTo(0f)
                slideX.snapTo(if (slideForward) travel else -travel)
                launch { slideAlpha.animateTo(1f, tween(durationMillis = 240, easing = EdMotion.Standard)) }
                slideX.animateTo(0f, tween(durationMillis = 240, easing = EdMotion.Standard))
            }
        }

        // Las flechas y la píldora pasan por el mismo camino que el gesto del original (requestSessionSwitch).
        fun goToSessionDay(day: Int?) {
            val target = day?.let { primarySessionOnDay(uiState.siblingSessions, it) } ?: return
            viewModel.requestSessionSwitch(target.id)
        }
        // El gesto de la cabecera va al día contiguo, como el original (selectRoadmapDay).
        fun swipeToAdjacentDay(step: Int): Boolean {
            val target = adjacentWeekDay(orderedWeekDays, currentDay, step) ?: return false
            viewModel.selectRoadmapDay(target)
            return true
        }

        var nameFocusTrigger by remember { mutableIntStateOf(0) }

        // La lista ocupa toda la pantalla dentro de un contenedor con fondo de lienzo (`KpknSurface.canvas`) que actúa como `hazeSource`,
        // hermano directo de AMBAS barras de vidrio (`SessionEditorFrameTopBar` y `SessionEditorFrameBottomBar`).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(KpknSurface.canvas)
                .hazeSource(state = hazeState)
                .onGloballyPositioned { dragHostWindowOrigin = it.positionInWindow() }
                .sessionEditorDragHost(
                    registry = gripRegistry,
                    enabled = !settling && uiState.sheet == SessionEditorSheet.NONE,
                    hostWindowOriginProvider = { dragHostWindowOrigin },
                    haptics = dragHaptics,
                    onBeginDrag = { target, gripRect, pointerWindow ->
                        when (target) {
                            is SessionEditorDragTarget.Exercise -> beginExerciseDrag(
                                partId = target.partId,
                                exerciseId = target.exerciseId,
                                pointerWindow = pointerWindow,
                                explicitScope = target.scope,
                            )
                            is SessionEditorDragTarget.Part -> beginPartDrag(
                                partId = target.partId,
                                grabRect = currentListGeometry()["header|${target.partId}"] ?: gripRect,
                                pointerWindow = pointerWindow,
                            )
                        }
                    },
                    onDragDelta = { target, delta ->
                        when (target) {
                            is SessionEditorDragTarget.Exercise -> updateExerciseDrag(delta)
                            is SessionEditorDragTarget.Part -> dragController.updatePartDrag(delta.y, groupedParts)
                        }
                    },
                    onDragEnd = { target ->
                        when (target) {
                            is SessionEditorDragTarget.Exercise -> endExerciseDrag()
                            is SessionEditorDragTarget.Part -> {
                                dragController.freezePartDropForSettle()
                                dragController.commitFrozenPartDrag(groupedParts) { partId, index ->
                                    viewModel.movePartToIndex(partId, index)
                                }
                            }
                        }
                    },
                    onDragCancel = { target ->
                        when (target) {
                            is SessionEditorDragTarget.Exercise -> cancelExerciseDrag()
                            is SessionEditorDragTarget.Part -> dragController.cancelPartDrag()
                        }
                    },
                ),
        ) {
            CompositionLocalProvider(LocalSessionEditorGripRegistry provides gripRegistry) {
            LazyColumn(
                state = listState,
                userScrollEnabled = draggingExerciseId == null && draggingPartId == null,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .onSizeChanged { listWidthPx = it.width }
                    .graphicsLayer {
                        translationX = slideX.value
                        alpha = slideAlpha.value
                    }
                    .onGloballyPositioned { lazyColumnWindowBoundsRaw = it.boundsInWindow() },
                contentPadding = PaddingValues(top = listTopPadding, bottom = contentBottomPadding),
            ) {
                    // Índice 0: la cabecera. La lista va después, así que los índices de auto-scroll no cambian.
                    item {
                        SessionEditorFrameHeader(
                            sessionId = session.id,
                            name = displaySessionName,
                            description = (session.description ?: if (importedEditorContext != null) session.focus else null).orEmpty(),
                            protocolLabel = uiState.protocolLabel,
                            summaryChips = summaryChips,
                            onNameChange = viewModel::updateSessionName,
                            onDescriptionChange = viewModel::updateSessionDescription,
                            onDaySwipe = ::swipeToAdjacentDay,
                            importedContextLabel = importedEditorContext,
                            nameFocusTrigger = nameFocusTrigger,
                        )
                    }
            items(scrollableListItems, key = { it.stableKey }, contentType = { it::class }) { listItem ->
                val isItemDragging = when (listItem) {
                    is SessionListItem.LooseExercise -> draggingExerciseId == listItem.exerciseId
                    is SessionListItem.PartExercise -> draggingExerciseId == listItem.exerciseId
                    is SessionListItem.LooseSuperset -> draggingExerciseId != null && listItem.memberIds.any { it == draggingExerciseId }
                    is SessionListItem.PartSuperset -> draggingExerciseId != null && listItem.memberIds.any { it == draggingExerciseId }
                    is SessionListItem.PartHeader -> draggingPartId == listItem.partId
                    else -> false
                }
                val rowItemModifier = if (isItemDragging || reducedMotion) {
                    Modifier
                } else {
                    Modifier.animateItem(
                        fadeInSpec = tween(durationMillis = 220, easing = EdMotion.Standard),
                        placementSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        fadeOutSpec = tween(durationMillis = 160, easing = EdMotion.Ease),
                    )
                }
                CompositionLocalProvider(LocalEdListDragging provides (draggingExerciseId != null || draggingPartId != null)) {
                SessionEditorListItem(
                    itemModifier = rowItemModifier,
                    listItem = listItem,
                    session = session,
                    groupedParts = groupedParts,
                    uiState = uiState,
                    exerciseInfoById = exerciseInfoById,
                    dragController = dragController,
                    draggingExerciseId = draggingExerciseId,
                    exerciseDropTargetKey = exerciseDropTargetKey,
                    exerciseDropTargetPartId = exerciseDropTargetPartId,
                    exerciseDropTargetIndex = exerciseDropTargetIndex,
                    exerciseDropTargetGroupId = dragUi.exerciseDropTargetGroupId,
                    draggingExercisePartId = draggingExercisePartId,
                    dropPlan = dropPlan,
                    draggingPartId = draggingPartId,
                    partDropTargetId = partDropTargetId,
                    pendingAutoExpandExerciseId = pendingAutoExpandExerciseId,
                    onPendingAutoExpandHandled = { exerciseId ->
                        if (pendingAutoExpandExerciseId == exerciseId) pendingAutoExpandExerciseId = null
                    },
                    onLooseBoundsReport = { rect ->
                        dragController.setLooseContentBounds(rect, fromStrengthAddActions = false)
                    },
                    onStrengthAddActionsBoundsReport = { rect ->
                        dragController.setLooseContentBounds(rect, fromStrengthAddActions = true)
                    },
                    onPartContentBoundsReport = { partId, rect ->
                        dragController.setPartContentBounds(partId, rect)
                    },
                    beginExerciseDrag = { pId, exId, ptr -> beginExerciseDrag(pId, exId, ptr) },
                    updateExerciseDrag = ::updateExerciseDrag,
                    endExerciseDrag = ::endExerciseDrag,
                    cancelExerciseDrag = ::cancelExerciseDrag,
                    beginPartDrag = { pId, rect, ptr -> beginPartDrag(pId, rect, ptr) },
                    cancelPartDrag = dragController::cancelPartDrag,
                    projectedShiftFor = ::projectedShiftFor,
                    viewModel = viewModel,
                    expandedExerciseIds = expandedExerciseIds,
                    onExerciseExpandedChange = { exId, open ->
                        expandedExerciseIds = if (open) expandedExerciseIds + exId else expandedExerciseIds - exId
                    },
                )
                }
            }
            }
            }
        }

            // Pulido v1 · EDITOR · A2: el único velo es un degradado negro corto detrás de la barra de estado (`.ed-topfade`, 44 dp), para que el reloj y
            // los iconos del sistema se lean siempre; la isla de vidrio no lleva velo propio.
            // pulido:degradado ed-G02 .ed-topfade linear-gradient(#000 20%, #0000)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusBarTop + 16.dp)
                    .zIndex(240f)
                    .kpknGradient(KpknGradient.VeloNegroSale1),
            )

            // Fila superior: UNA isla de vidrio (atrás · día · ⋯) y, debajo, el aviso fijo de guardado bloqueado. Flotan sobre la lista,
            // que pasa por debajo; la altura que miden fija el hueco superior de la lista.
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .zIndex(250f)
                    .onSizeChanged { topOverlayPx = it.height },
            ) {
                SessionEditorFrameTopBar(
                    dayLabel = frameDayWeekLabel(
                        day = currentDay,
                        // Solo se nombra la semana si el programa las distingue (varias semanas, o una simple con bucles).
                        weekNumber = if (uiState.roadmapOptions.size > 1 || (uiState.isSimpleProgram && uiState.hasActiveLoops)) {
                            frameWeekNumber(uiState.roadmapOptions, uiState.weekId)
                        } else {
                            null
                        },
                        sessionName = session.name,
                    ),
                    forward = slideForward,
                    canGoPrevious = previousDay != null,
                    canGoNext = nextDay != null,
                    onBack = ::exitEditor,
                    onPrevious = { goToSessionDay(previousDay) },
                    onNext = { goToSessionDay(nextDay) },
                    onOpenWeek = { showWeekSheet = true },
                    onTransfer = { viewModel.openSheet(SessionEditorSheet.TRANSFER) },
                    onHistory = { viewModel.openSheet(SessionEditorSheet.HISTORY) },
                    hazeState = hazeState,
                    weekOpen = showWeekSheet,
                    importedSessionCaption = importedEditorCaption,
                )
                // Aviso fijo: el guardado automático lo ha bloqueado (cortafuegos o validación). Lo escrito sigue en pantalla.
                autoSaveBlock?.let { block ->
                    SessionEditorFrameBlockNotice(
                        message = block.message,
                        onOpenExercise = block.exerciseId?.let { exerciseId -> { pendingAutoExpandExerciseId = exerciseId } },
                        onFocusSessionName = {
                            scope.launch {
                                listState.animateScrollToItem(0)
                                nameFocusTrigger++
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

        // Barra inferior fija (Pulido v1 · EDITOR · A2): tiempo · Añadir partido · Asistente. «Reglas» es ahora la 4.ª pestaña del Asistente y
        // tocar los minutos abre Asistente › Reglas › Tiempo. Va sobre la lista, con el vidrio que lee la lista; baja al 38 % al arrastrar una fila.
        val hasStrengthSpace = session.exercises.isNotEmpty() ||
            groupedParts.any { !it.isCardioPart() } ||
            uiState.strengthSpaceCommitted
        val hasCardioSpace = session.hasCardioPart() || uiState.cardioSpaceCommitted
        if (importedProgramStore != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xF01B1B1D))
                    .border(1.dp, Color(0xFF363638), RoundedCornerShape(32.dp))
                    .padding(8.dp)
                    .zIndex(260f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    timeMinutes?.let { "$it min" } ?: "—",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFF0ECE6),
                )
                Button(
                    onClick = ::exitEditor,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("session_editor_import_save"),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF0ECE6),
                        contentColor = Color(0xFF151413),
                    ),
                ) {
                    Text("Guardar sesión", fontWeight = FontWeight.SemiBold)
                }
            }
        } else SessionEditorFrameBottomBar(
            hazeState = hazeState,
            suggestionCount = uiState.assistantReport?.ajustes?.size ?: 0,
            estimatedMinutes = timeMinutes,
            limitMinutes = session.targetDurationMinutes,
            onAdd = { viewModel.openPickerForUncategorized() },
            onAssistant = ::openAssistantSheet,
            onTime = { viewModel.openAssistantRulesTime() },
            dimmed = draggingExerciseId != null || draggingPartId != null,
            changeKey = session.id,
            hasStrengthSpace = hasStrengthSpace,
            hasCardioSpace = hasCardioSpace,
            addActions = FrameAddActions(
                onExercise = { viewModel.openPickerForUncategorized() },
                onCardio = { viewModel.openCardioPicker(session.parts.firstOrNull { it.isCardioPart() }?.id) },
                onGroup = viewModel::addPart,
                onCardioSpace = viewModel::createCardioSpace,
                onStrengthSpace = viewModel::commitStrengthSpace,
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .zIndex(260f),
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = SessionEditorFrameBottomBarHeight + 24.dp),
        ) { KpknSnackbar(it) }

        if (showWeekSheet) {
            SessionEditorFrameWeekSheet(
                orderedDays = orderedWeekDays,
                sessions = uiState.siblingSessions,
                currentSessionId = session.id,
                currentDayOfWeek = currentDay,
                competitionKeyDaysInWeek = uiState.competitionKeyDaysInWeek,
                roadmapOptions = uiState.roadmapOptions,
                currentWeekId = uiState.weekId,
                isSimpleProgram = uiState.isSimpleProgram,
                hasActiveLoops = uiState.hasActiveLoops,
                activeVariant = uiState.activeVariant,
                availableVariants = uiState.availableVariants,
                // B/C/D names live on the base session even while the editor shows one derivative.
                variantName = { variant -> frameVariantName(uiState.session ?: session, variant) },
                nextVariant = nextFreeVariant(uiState.availableVariants),
                defaultVariantName = "${session.name.ifBlank { "Sesión" }} – Rápida",
                onSelectSession = { id -> viewModel.requestSessionSwitch(id) },
                onSetMainSession = { id ->
                    // Lo pendiente se guarda antes: cambiar la principal recarga la sesión.
                    scope.launch {
                        viewModel.flushProgramAutoSaveAndAwait()
                        viewModel.setMainSessionForDay(id)
                    }
                },
                onCreateSessionForDay = { day -> viewModel.createSessionForDay(day) },
                onSelectRoadmapOption = { option -> viewModel.selectRoadmapOption(option) },
                onSelectVariant = { variant ->
                    viewModel.commitActiveVariantChanges()
                    viewModel.switchVariant(variant)
                },
                onCreateVariant = { variant, name -> viewModel.createVariant(variant, name) },
                onDeleteActiveVariant = { viewModel.deleteVariant(uiState.activeVariant) },
                onDismiss = { showWeekSheet = false },
            )
        }

        val previewExercise = draggingExerciseId?.let { activeId -> allExercisesForUi.firstOrNull { it.id == activeId } }
        val previewPartId = draggingExercisePartId
        val previewRect = if (previewPartId != null && draggingExerciseId != null) {
            dragController.dragStartExerciseRect ?: exerciseBounds["$previewPartId|$draggingExerciseId"]
        } else {
            null
        }
        val previewSupersetCount = if (previewExercise != null && previewPartId != null) {
            val list = if (previewPartId == "__loose__") session.exercises
            else session.parts.firstOrNull { it.id == previewPartId }?.exercises.orEmpty()
            val gid = previewExercise.supersetGroupRefOrLegacyId()
            if (gid != null) list.count { it.supersetGroupRefOrLegacyId() == gid } else 0
        } else {
            0
        }
        val previewIsGroup = dragController.draggingExerciseScope == ExerciseDragScope.BLOCK && previewSupersetCount >= 2
        if (previewExercise != null && previewRect != null) {
            DragLiftPreview(
                exercise = previewExercise,
                exerciseInfo = resolveCatalogInfoForDisplay(previewExercise, exerciseInfoById),
                rect = previewRect,
                offsetProvider = {
                    if (settling) {
                        Offset(
                            settleFrom.x + (settleTo.x - settleFrom.x) * settleProgress.value,
                            settleFrom.y + (settleTo.y - settleFrom.y) * settleProgress.value,
                        )
                    } else {
                        dragController.draggingExerciseOffset
                    }
                },
                settled = settling,
                rootBounds = editorRootBounds,
                modifier = Modifier.zIndex(500f),
                titleOverride = if (previewIsGroup) "Superserie" else null,
                subtitleOverride = if (previewIsGroup) {
                    "$previewSupersetCount ejercicios"
                } else {
                    null
                },
            )
        }
        SessionEditorInvalidDropBanner(
            visible = exerciseDropOutOfRange && draggingExerciseId != null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 72.dp)
                .zIndex(510f),
        )
        SessionEditorDropHintBanner(
            plan = dropPlan?.takeIf { !exerciseDropOutOfRange },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 60.dp)
                .zIndex(510f),
        )
        val draggingPart = draggingPartId?.let { id -> groupedParts.firstOrNull { it.id == id } }
        val partPreviewRect = draggingPartId?.let { dragController.dragStartPartRect ?: partBounds[it] }
        if (draggingPart != null && partPreviewRect != null) {
            DragPartLiftPreview(
                partName = draggingPart.name,
                rect = partPreviewRect,
                offsetYProvider = { dragController.draggingPartOffsetY },
                rootBounds = editorRootBounds,
                modifier = Modifier.zIndex(500f),
            )
        }

        if (uiState.sheet == SessionEditorSheet.ASSISTANT) {
            AssistantGlassOverlay(
                uiState = uiState,
                templates = allTemplates,
                hazeState = hazeState,
                exerciseIndex = viewModel.exerciseIndex,
                archivedUserTemplates = archivedUserTemplates,
                templatesReady = templatesReady,
                corruptTemplateIds = corruptTemplateIds,
                callbacks = AssistantCallbacks(
                    onDismiss = viewModel::closeSheet,
                    onApplySuggestion = { suggestion, detailIds, position -> viewModel.applyAssistantSuggestionUndoable(suggestion, detailIds, position) },
                    onDismissSuggestion = viewModel::dismissAssistantSuggestion,
                    onUndoOutcome = viewModel::undoAssistantOutcome,
                    onApplySmartLoadBasis = viewModel::applyAssistantSmartLoadBasis,
                    onUndoSmartLoadBasis = viewModel::undoAssistantSmartLoadBasis,
                    onTemplateSearchChange = viewModel::setTemplateSearchQuery,
                    onSelectTemplate = viewModel::selectTemplate,
                    onConfirmApplyTemplate = viewModel::confirmTemplateApply,
                    onCancelTemplateApply = viewModel::cancelTemplateApply,
                    onUndoTemplateApply = viewModel::undoTemplateApply,
                    onFinishTemplateApply = viewModel::finishTemplateApply,
                    onArchiveUserTemplate = viewModel::archiveUserTemplate,
                    onRestoreUserTemplate = viewModel::restoreUserTemplate,
                    onDeleteUserTemplate = viewModel::deleteUserTemplate,
                    onEditUserTemplate = { template, name, description, difficulty, focus, duration, splitIds, dayLabels, autoGeneration ->
                        viewModel.updateUserTemplateMetadataNow(
                            template = template,
                            name = name,
                            description = description,
                            difficulty = difficulty,
                            focusCategory = focus,
                            durationClass = duration,
                            splitIds = splitIds,
                            splitDayLabels = dayLabels,
                            autoGenerationEligible = autoGeneration,
                        )
                    },
                    onSaveCurrentTemplate = { name, description -> viewModel.saveCurrentSessionAsTemplateNow(name, description) },
                    onRefreshTimeCoach = viewModel::refreshTimeCoachSuggestions,
                    onConsumeEntry = viewModel::consumeAssistantEntry,
                    rules = AsRulesActions(
                        onApplyRules = viewModel::applyRuleDefaultsToSession,
                        onRuleDefaultsChange = { partId, setCount, reps, rpe, normalRest, sideRest, supersetBetween, supersetRound, applyToNew, intensityType ->
                            viewModel.updateRuleDefaults(
                                partId = partId,
                                setCount = setCount,
                                reps = reps,
                                rpe = rpe,
                                normalRestSeconds = normalRest,
                                betweenSidesRestSeconds = sideRest,
                                supersetBetweenRestSeconds = supersetBetween,
                                supersetRoundRestSeconds = supersetRound,
                                applyToNewItems = applyToNew,
                                intensityType = intensityType,
                            )
                        },
                        onPatchRuleDefaults = viewModel::patchRuleDefaults,
                        onRuleLimitsChange = { maxRPE, maxExercisesPerMuscle ->
                            viewModel.updateRuleLimits(maxRPE = maxRPE, maxExercisesPerMuscle = maxExercisesPerMuscle)
                        },
                        onAdvancedRuleLimitsChange = { maxSessionVolume, maxWeeklyVolume, maxPattern, rigid ->
                            viewModel.updateAdvancedRuleLimits(
                                maxVolumePerMuscleSession = maxSessionVolume,
                                maxVolumePerMuscleWeekly = maxWeeklyVolume,
                                maxSamePatternPerSession = maxPattern,
                                rigidLimits = rigid,
                            )
                        },
                        onApplyGlobalIntensityAdjustment = viewModel::applyGlobalIntensityAdjustment,
                        setTargetDuration = viewModel::setTargetDuration,
                        setPartTargetDuration = viewModel::setPartTargetDuration,
                        setExerciseTargetDuration = viewModel::setExerciseTargetDuration,
                        onDistributeTargetAcrossParts = viewModel::distributeTargetDurationAcrossParts,
                        onApplyRuleTemplate = { templateId, partId -> viewModel.applyRuleTemplate(templateId, partId) },
                        onSaveRuleTemplate = viewModel::saveCurrentRulesAsTemplate,
                        onRenameRuleTemplate = viewModel::renameRuleTemplate,
                        onDeleteRuleTemplate = viewModel::deleteRuleTemplate,
                        onApplyTimeCoachSuggestion = viewModel::applyTimeCoachSuggestion,
                        onDismissTimeCoachSuggestion = viewModel::dismissTimeCoachSuggestion,
                    ),
                ),
            )
        }

        if (showImportedOrigin) {
            importedOriginText?.takeIf(String::isNotBlank)?.let { originText ->
                KpknSheet(
                    onDismissRequest = { showImportedOrigin = false },
                    maxHeightFraction = 0.92f,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 700.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Texto de origen", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        importedOriginTitle?.takeIf(String::isNotBlank)?.let { title ->
                            Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(originText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        TextButton(onClick = { showImportedOrigin = false }) { Text("Cerrar") }
                    }
                }
            }
        }
    }

    SessionEditorSheets(
        uiState = uiState,
        onDismiss = viewModel::closeSheet,
        onPickImage = { openDocument.launch(arrayOf("image/*")) },
        onSelectGradient = { viewModel.updateBackgroundValue(it, SessionBackgroundType.COLOR) },
        onBackgroundBlurChange = { viewModel.updateBackgroundStyle(blur = it) },
        onBackgroundBrightnessChange = { viewModel.updateBackgroundStyle(brightness = it) },
        onCoverBrightnessChange = viewModel::updateFilterBrightness,
        onCoverContrastChange = { viewModel.updateCoverFilters(contrast = it) },
        onCoverSaturationChange = { viewModel.updateCoverFilters(saturation = it) },
        onCoverGrayscaleChange = { viewModel.updateCoverFilters(grayscale = it) },
        onCoverVignetteChange = { viewModel.updateCoverFilters(vignette = it) },
        onCoverMotionChange = viewModel::updateCoverMotion,
        onLabelPositionChange = viewModel::updateLabelPosition,
        onExerciseSearch = viewModel::setSearchQuery,
        onSelectExercise = { info ->
            val targetPartId = uiState.pickerTargetPartId
            val targetExerciseId = uiState.pickerTargetExerciseId
            when {
                targetExerciseId != null -> {
                    viewModel.replaceExerciseInPart(targetPartId, targetExerciseId, info)
                    pendingAutoExpandExerciseId = targetExerciseId
                }
                else -> {
                    pendingAutoExpandExerciseId = viewModel.addExerciseToPart(targetPartId, info)
                }
            }
        },
        onMultiSelectExercises = { infos ->
            val targetPartId = uiState.pickerTargetPartId
            viewModel.addExercisesToPart(targetPartId, infos)
        },
        onToggleExerciseSelection = viewModel::toggleExerciseSelection,
        onClearExerciseSelection = viewModel::clearExerciseSelection,
        onCloneCurrentToTargets = { targetKeys, selectedExerciseIds, applyMode ->
            // «Se copia ahora»: al confirmar, la copia va al programa en el acto (no «al guardar»).
            val staged = viewModel.cloneCurrentSessionToTargets(targetKeys, selectedExerciseIds, applyMode)
            scope.launch {
                if (!staged.success) {
                    snackbarHostState.showKpknSnackbar(staged.message, SnackbarType.DANGER)
                    return@launch
                }
                val saved = viewModel.flushProgramAutoSaveAndAwait()
                snackbarHostState.showKpknSnackbar(
                    if (saved) "Copia hecha en ${targetKeys.size} día(s)." else "La copia no se guardó. Revisa el aviso de arriba.",
                    if (saved) SnackbarType.SUCCESS else SnackbarType.DANGER,
                )
            }
        },
        onImportFromSource = { sourceSessionId, selectedExerciseIds, applyMode ->
            val result = viewModel.importFromSourceSession(sourceSessionId, selectedExerciseIds, applyMode)
            scope.launch {
                if (result.success) viewModel.flushProgramAutoSaveAndAwait()
                snackbarHostState.showKpknSnackbar(
                    result.message,
                    if (result.success) SnackbarType.SUCCESS else SnackbarType.DANGER,
                )
            }
        },
        onSave = { saveScope ->
            focusManager.clearFocus(force = true)
            val hasPendingSwitch = uiState.pendingSessionSwitchId != null
            scope.launch {
                val saveResult = viewModel.saveSession(saveScope)
                if (saveResult.success && !hasPendingSwitch) {
                    onSavedAndExit()
                } else if (!saveResult.success) {
                    val action = snackbarHostState.showKpknSnackbar(
                        saveResult.message,
                        SnackbarType.DANGER,
                        actionLabel = "Reintentar",
                    )
                    if (action == SnackbarResult.ActionPerformed) {
                        val retry = viewModel.saveSession(saveScope)
                        if (retry.success && !hasPendingSwitch) onSavedAndExit()
                        else if (!retry.success) snackbarHostState.showKpknSnackbar(retry.message, SnackbarType.DANGER)
                    }
                } else {
                    snackbarHostState.showKpknSnackbar(
                        saveResult.message,
                        SnackbarType.SUCCESS,
                    )
                }
            }
        },
        onDiscardSwitch = if (uiState.pendingSessionSwitchId != null) viewModel::discardAndSwitchPendingSession else null,
        onWarmupSave = { exerciseId, sets ->
            val partId = session.parts.firstOrNull { part -> part.exercises.any { it.id == exerciseId } }?.id
            viewModel.updateWarmupSets(partId, exerciseId, sets)
            viewModel.closeSheet()
        },
        onRestoreSnapshot = viewModel::restoreDraftSnapshot,
        onQuickActionOpenPicker = viewModel::triggerQuickActionOpenPicker,
        onQuickActionOpenWarmup = viewModel::triggerQuickActionOpenWarmup,
        onQuickActionOpenMobility = viewModel::triggerQuickActionOpenMobility,
        onAddMobilityExercise = viewModel::addMobilityToTarget,
        onRemoveMobilityExercise = { info ->
            // D9: el catálogo puede apuntar a un ejercicio o al grupo de movilidad de la sesión.
            val partId = uiState.quickActionsPartId
            val exerciseId = uiState.quickActionsExerciseId
            val targetSeries = when {
                exerciseId != null -> session.allExercises()
                    .firstOrNull { it.id == exerciseId }
                    ?.mobilitySeries
                partId != null -> session.parts.firstOrNull { it.id == partId }?.mobilitySeries
                else -> null
            }.orEmpty()
            targetSeries.firstOrNull { it.catalogIdentityKey() == info.id }?.let { existing ->
                viewModel.removeMobilityTarget(partId, exerciseId, existing.id)
            }
        },
        onAddCardio = viewModel::addCardioToPart,
        onQuickActionDelete = viewModel::triggerQuickActionDelete,
        onQuickActionDuplicate = viewModel::duplicateQuickActionExercise,
        onToggleCardioPlacement = viewModel::toggleCardioPlacement,
        onQuickActionCreateSuperset = viewModel::triggerQuickActionCreateSuperset,
        onQuickActionManageSuperset = viewModel::triggerQuickActionManageSuperset,
        onLinkExerciseRelativeTo = viewModel::linkExerciseRelativeTo,
        onOpenSupersetManager = viewModel::openSupersetManager,
        onUpdateSupersetRestBetween = viewModel::updateSupersetRestBetween,
        onUpdateSupersetRestAfter = viewModel::updateSupersetRestAfter,
        onRemoveFromSuperset = viewModel::removeFromSuperset,
        onSupersetDraftUpdate = viewModel::updateSupersetDraft,
        onCreateSupersetGroup = viewModel::createSupersetGroupFromDraft,
        onOpenSupersetCreator = viewModel::openSupersetCreator,
        // ER1f: la ficha se abre aquí dentro; el parámetro externo `onOpenExerciseDetail` ya no recibe la acción.
        onOpenExerciseDetail = { id -> editorDetailExerciseId = id },
        onOpenCatalog = viewModel::openPickerForUncategorized,
        useFullPageCatalog = onOpenCatalog != null,
        allTemplates = allTemplates,
        onSelectTemplate = viewModel::selectTemplate,
        onConfirmApplyTemplate = viewModel::confirmTemplateApply,
        onCancelTemplateApply = viewModel::cancelTemplateApply,
        onTemplateSearchChange = viewModel::setTemplateSearchQuery,
        archivedUserTemplates = archivedUserTemplates,
        templatesReady = templatesReady,
        corruptTemplateIds = corruptTemplateIds,
        onArchiveUserTemplate = viewModel::archiveUserTemplate,
        onRestoreUserTemplate = viewModel::restoreUserTemplate,
        onDeleteUserTemplate = viewModel::deleteUserTemplate,
        onEditUserTemplate = { template, name, description, difficulty, focus, duration, splitIds, dayLabels, autoGeneration ->
            viewModel.updateUserTemplateMetadataNow(
                template = template,
                name = name,
                description = description,
                difficulty = difficulty,
                focusCategory = focus,
                durationClass = duration,
                splitIds = splitIds,
                splitDayLabels = dayLabels,
                autoGenerationEligible = autoGeneration,
            )
        },
        onSaveCurrentTemplate = { name, description ->
            viewModel.saveCurrentSessionAsTemplateNow(name, description)
        },
    )

    // La ficha de un ejercicio de la sesión (ER1f): el mismo cuerpo que la del catálogo, sin «Añadir/Quitar».
    editorDetailExerciseId?.let { detailId ->
        val detailExercise = (uiState.activeVariantSession ?: uiState.session)
            ?.allExercises()
            ?.firstOrNull { it.id == detailId }
        if (detailExercise != null) {
            SessionExerciseDetailSheet(
                exercise = detailExercise,
                onDismiss = { editorDetailExerciseId = null },
                cardioHistory = detailExercise.cardioDetails?.type?.let { uiState.cardioHistoryByType[it] },
            )
        }
    }

    if (uiState.liveDraftConflict != null) {
        KpknAlertDialog(
            onDismissRequest = {},
            title = {
                Text(
                    text = "Cambios en vivo y borrador sin guardar",
                    style = KpknType.dialogTitle,
                    color = WizardColors.text,
                )
            },
            text = {
                Text(
                    text = "Esta sesión cambió en el entrenamiento en vivo mientras tenías un borrador sin guardar en el editor. Elige qué versión quieres conservar.",
                    style = KpknType.body,
                    color = WizardColors.textMuted,
                )
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpknPrimaryPill(
                        text = "Mantener mi borrador",
                        onClick = { viewModel.resolveLiveDraftConflict(keepDraft = true) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = { viewModel.resolveLiveDraftConflict(keepDraft = false) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Usar cambios de la sesión")
                    }
                }
            },
        )
    } else {
        uiState.pendingLiveEditConflict?.let { pending ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = {},
                title = { Text("El entreno y el editor cambiaron los mismos campos") },
                text = {
                    Column(
                        modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Elige qué valor conservar en cada campo. Los cambios en otros campos se combinarán automáticamente.")
                        pending.conflicts.forEach { conflict ->
                            val hasChoice = pending.remoteChoices.containsKey(conflict.path)
                            val useRemote = pending.remoteChoices[conflict.path] == true
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(conflict.label(), fontWeight = FontWeight.SemiBold)
                                Text("Antes: ${conflict.valueText(conflict.base)}")
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(onClick = { viewModel.chooseLiveEditConflict(conflict.path, false) }) {
                                        Text(if (hasChoice && !useRemote) "✓ Mis cambios" else "Mis cambios")
                                    }
                                    TextButton(onClick = { viewModel.chooseLiveEditConflict(conflict.path, true) }) {
                                        Text(if (hasChoice && useRemote) "✓ Entreno en vivo" else "Entreno en vivo")
                                    }
                                }
                                Text("Editor: ${conflict.valueText(conflict.local)}")
                                Text("Entreno: ${conflict.valueText(conflict.remote)}")
                            }
                        }
                    }
                },
                confirmButton = {},
            )
        }
    }
}
