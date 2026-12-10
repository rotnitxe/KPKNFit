package com.example.kpkn.screens.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import com.example.kpkn.ui.components.KpknSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kpkn.data.models.CalibrationDecisionRecord
import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.SessionChecklistItem
import com.example.kpkn.domain.training.insights.RpeConversion
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CancellationException
import kotlin.math.max

/**
 * Cierre de la sesión (Pulido v1 · punto 18): UNA hoja sin scroll con volumen, cuatro anillos, músculos, mejoras, historia y las
 * tres acciones rápidas; Anotaciones es un panel que entra desde la derecha. El estado vive aquí; el dibujo, en [FinishSheetContent].
 * `calibrationDecisions` se sigue aceptando (la decisión se guarda igual) pero el lienzo aprobado no tiene sitio para su resumen.
 */
internal enum class FinishSheetStage { REVIEW, SAVED }

@Composable
internal fun RecordedSessionFinishSheet(
    name: String,
    completedExercises: List<CompletedExercise>,
    durationMinutes: Int,
    initialNotes: String,
    saving: Boolean,
    discomforts: List<String> = emptyList(),
    @Suppress("UNUSED_PARAMETER") calibrationDecisions: List<CalibrationDecisionRecord> = emptyList(),
    presentation: FinishPresentationContext = FinishPresentationContext(),
    checklist: List<SessionChecklistItem> = emptyList(),
    onAddTask: (String) -> Unit = {},
    onToggleTask: (String) -> Unit = {},
    onRemoveTask: (String) -> Unit = {},
    onSummaryReady: (WorkoutSessionSummary) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onShareAfterSave: (WorkoutStoryData, WorkoutStoryOptions) -> Unit = { _, _ -> },
    onCancelShareAfterSave: () -> Unit = {},
    onNotes: (String) -> Unit,
    onAlbum: () -> Unit,
    onConfirm: (String, Double?) -> Unit,
    onDismiss: () -> Unit,
    onDiscardEmpty: () -> Unit = {},
    /** Series planificadas de la sesión (para el anillo «Series»); null = las hechas. */
    plannedSets: Int? = null,
    /** Tiempo objetivo de la sesión en minutos (para el anillo «Duración»); null = vuelta de reloj de 60 min. */
    targetMinutes: Int? = null,
    /** Duración exacta para conservar sesiones de menos de un minuto en el resumen. */
    durationSeconds: Int = durationMinutes * 60,
    /** «No se pudo guardar la sesión…» en rojo suave sobre el botón; la hoja se queda y el botón vuelve a estar activo. */
    errorMessage: String? = null,
    /** Open the existing story preview when this sheet was requested from the live header/menu. */
    openStoryOnStart: Boolean = false,
    /** True once durable Room save succeeded; switches single KpknSheet into Stage SAVED. */
    sessionSaved: Boolean = false,
    onFinishDone: () -> Unit = onDismiss,
    /** Await the note draft write when the user leaves the notes panel or finish sheet. */
    onNotesCommitted: (String) -> Unit = onNotes,
    pendingSeriesNotice: PendingSeriesNotice? = null,
    onContinuePending: () -> Unit = {},
    pendingProgramChangesCount: Int = 0,
    onSavePendingProgramChanges: () -> Unit = {},
    onDiscardPendingProgramChanges: () -> Unit = {},
) {
    var notes by rememberSaveable { mutableStateOf(initialNotes) }
    var effort by rememberSaveable { mutableStateOf<Double?>(null) }
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    var panelKind by rememberSaveable { mutableStateOf(FinishPanelKind.NOTES) }
    var showEmptyDiscardConfirmation by rememberSaveable { mutableStateOf(false) }
    var storyOptions by rememberSaveable(stateSaver = storyOptionsSaver) { mutableStateOf(WorkoutStoryOptions()) }
    val finishScrollState = rememberScrollState()
    // El mensaje de error se queda mientras la hoja siga abierta (el aviso del controlador se consume al mostrarse).
    var shownError by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(errorMessage) { if (errorMessage != null) shownError = errorMessage }
    LaunchedEffect(saving) { if (saving) shownError = null }

    val lifts = remember(completedExercises, presentation) { buildFinishLiftProgress(completedExercises, presentation.history, presentation.today) }
    val finishRecords = remember(completedExercises, presentation.history) {
        buildFinishRecords(completedExercises, presentation.history)
    }
    val sessionRpe = RpeConversion.sessionRpe(effort, completedExercises)
    val recordedEffort = remember(completedExercises) { RpeConversion.recordedEffort(completedExercises) }
    val story = remember(name, completedExercises, presentation, durationMinutes, sessionRpe, recordedEffort, lifts, finishRecords) {
        WorkoutStoryData(
            name, presentation.copy(currentExercises = completedExercises), durationMinutes, sessionTonnage(completedExercises), logicalSetCountFromCompleted(completedExercises),
            finishAverageRir(completedExercises), "Sin registro", lifts, sessionRpe = sessionRpe ?: recordedEffort.value,
            finishRecords = finishRecords,
        )
    }
    LaunchedEffect(name, completedExercises, durationMinutes) {
        onSummaryReady(WorkoutSessionSummary(durationMinutes, logicalSetCountFromCompleted(completedExercises), discomforts))
    }
    val model = remember(name, completedExercises, durationMinutes, durationSeconds, sessionRpe, presentation, lifts, plannedSets, targetMinutes, finishRecords) {
        buildFinishModel(name, completedExercises, durationMinutes, sessionRpe, presentation, lifts, plannedSets, targetMinutes, durationSeconds, finishRecords)
    }
    val blocked = finishEmptySessionGuidance(completedExercises)

    val config = LocalConfiguration.current
    val tier = finishTierFor(config.screenHeightDp, config.fontScale, heavy = model.record != null || model.cardio != null || shownError != null)
    val dims = FinishDims(
        tier = tier, big = config.fontScale > 1.15f, dense = model.record != null || model.cardio != null, hasError = shownError != null,
        roomy = config.screenHeightDp * 0.94f / config.fontScale.coerceAtLeast(0.5f) >= 840f,
    )
    val ridges = remember(completedExercises) { finishRidges(completedExercises) }
    val ridgeRecord = remember(completedExercises, model.record) {
        model.record?.let { r -> completedExercises.filter { it.cardioDetails == null }.indexOfFirst { it.exerciseId == r.exerciseId } } ?: -1
    }
    val activeStoryBg = remember(story, storyOptions) {
        com.example.kpkn.screens.stories.resolveStoryBackground(story, storyOptions).label
    }
    val state = FinishSheetState(
        model = model, dims = dims, saving = saving, errorMessage = shownError, blockedMessage = blocked, notes = notes,
        photoCount = presentation.photos.size, shareAfterSave = false, panelOpen = panelOpen, panelKind = panelKind, checklist = checklist,
        effortSelected = effort, storyThumb = null, ridges = ridges, ridgeRecordIndex = ridgeRecord,
        storyTemplateSummary = "${storyOptions.template.label} · $activeStoryBg",
        pendingSeriesNotice = pendingSeriesNotice,
        pendingProgramChangesCount = pendingProgramChangesCount,
    )
    var lastCommittedNotes by rememberSaveable { mutableStateOf(initialNotes) }
    fun commitNotesIfChanged() {
        if (notes != lastCommittedNotes) {
            lastCommittedNotes = notes
            onNotesCommitted(notes)
        }
    }
    val actions = FinishSheetActions(
        onShare = {},
        onPrepareStory = {},
        onOpenNotes = { panelKind = FinishPanelKind.NOTES; panelOpen = true },
        onOpenRate = { panelKind = FinishPanelKind.EFFORT; panelOpen = true },
        onOpenTasks = { panelKind = FinishPanelKind.TASKS; panelOpen = true },
        onClosePanel = {
            if (panelKind == FinishPanelKind.NOTES) commitNotesIfChanged()
            panelOpen = false
        },
        onPhotos = onAlbum,
        onSave = {
            onCancelShareAfterSave()
            onConfirm(notes, effort)
        },
        onBack = {
            if (!saving) {
                if (sessionSaved) {
                    onFinishDone()
                } else {
                    commitNotesIfChanged()
                    onDismiss()
                }
            }
        },
        onDiscard = { if (!saving && model.empty) showEmptyDiscardConfirmation = true },
        onNotes = { notes = it; onNotes(it) }, onEffort = { effort = it },
        onAddTask = onAddTask, onToggleTask = onToggleTask, onRemoveTask = onRemoveTask, onContinuePending = onContinuePending,
        onSavePendingProgramChanges = onSavePendingProgramChanges,
        onDiscardPendingProgramChanges = onDiscardPendingProgramChanges,
    )

    // Entrada puntual desde el menú de cabecera en vivo: abre directo la historia sin alterar la sesión ni activar «Guardar sesión».
    if (openStoryOnStart && !sessionSaved) {
        WorkoutStorySheet(
            data = story,
            hazeState = remember { HazeState() },
            options = storyOptions,
            onOptionsChange = { storyOptions = it },
            shareAfterSave = false,
            onShareAfterSaveChange = {},
            onDismiss = {
                commitNotesIfChanged()
                onDismiss()
            },
            embedded = false,
            showShareAfterSaveToggle = false,
        )
        return
    }

    val stage = if (sessionSaved) FinishSheetStage.SAVED else FinishSheetStage.REVIEW
    // Una única ventana KpknSheet con dos fases secuenciales: REVIEW -> SAVED.
    KpknSheet(
        onDismissRequest = {
            if (!saving) {
                if (sessionSaved) {
                    onFinishDone()
                } else {
                    commitNotesIfChanged()
                    onDismiss()
                }
            }
        },
        dismissible = !saving,
        showDragHandle = false,
        maxHeightFraction = 0.94f,
        stableHeightFraction = if (model.empty && !sessionSaved) null else 0.94f,
        backdropScrim = Color(0xA8000000),
        surfaceColor = Color(0xFF1B1B1D),
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = stage,
            label = "finish-sheet-stage",
        ) { currentStage ->
            when (currentStage) {
                FinishSheetStage.REVIEW -> {
                    Box(Modifier.fillMaxWidth().then(if (model.empty) Modifier else Modifier.fillMaxHeight())) {
                        FinishSheetContent(state, actions, scrollState = finishScrollState)
                        Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF)))
                    }
                }
                FinishSheetStage.SAVED -> {
                    androidx.compose.foundation.layout.Column(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .padding(top = 12.dp, bottom = 14.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .size(width = 40.dp, height = 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0x33FFFFFF)),
                        )
                        androidx.compose.foundation.layout.Column(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                "Sesión guardada ✓",
                                style = androidx.compose.ui.text.TextStyle(
                                    fontFamily = com.example.kpkn.screens.onboarding.design.WizardFonts.display,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    fontSize = 21.sp,
                                    letterSpacing = (-0.5).sp,
                                ),
                                color = Color(0xFF7FE3B0),
                                modifier = Modifier.testTag("finish-saved-header"),
                            )
                            Text(
                                name,
                                style = com.example.kpkn.screens.workout.components.Lx.inter(12.5.sp),
                                color = Color(0xFF9C9892),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            WorkoutStorySheet(
                                data = story,
                                hazeState = remember { HazeState() },
                                options = storyOptions,
                                onOptionsChange = { storyOptions = it },
                                shareAfterSave = false,
                                onShareAfterSaveChange = {},
                                onDismiss = onFinishDone,
                                embedded = true,
                                showShareAfterSaveToggle = false,
                                showHeader = false,
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .height(50.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFFF2EEE6))
                                .clickable(
                                    role = androidx.compose.ui.semantics.Role.Button,
                                    onClick = onFinishDone,
                                )
                                .testTag("finish-done-home"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Listo · Ir al inicio",
                                style = com.example.kpkn.screens.workout.components.Lx.inter(
                                    15.sp,
                                    androidx.compose.ui.text.font.FontWeight.SemiBold,
                                ),
                                color = Color(0xFF111111),
                            )
                        }
                    }
                }
            }
        }
    }
    if (showEmptyDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { showEmptyDiscardConfirmation = false },
            title = { Text("¿Descartar esta sesión?") },
            text = { Text("Todavía no hay series ni datos de cardio guardados. Se eliminará el borrador de esta sesión.") },
            confirmButton = { TextButton(onClick = { showEmptyDiscardConfirmation = false; onDiscardEmpty() }) { Text("Descartar") } },
            dismissButton = { TextButton(onClick = { showEmptyDiscardConfirmation = false }) { Text("Seguir en la sesión") } },
        )
    }
}

/**
 * Las líneas del encabezado: una por ejercicio de fuerza (hasta cinco) con un pico por serie; la altura de cada pico es el peso de la
 * serie respecto a la más pesada de la sesión, entre 0,3 y 0,95 como en el lienzo.
 */
internal fun finishRidges(completed: List<CompletedExercise>): List<List<Float>> {
    val strength = completed.filter { it.cardioDetails == null }.map { ex -> ex.sets.filter { !it.skipped && !it.isWarmup } }.filter { it.isNotEmpty() }
    val heaviest = max(1.0, strength.maxOfOrNull { sets -> sets.maxOf { it.weight } } ?: 1.0)
    return strength.take(5).map { sets -> sets.take(6).map { (0.3f + 0.65f * (it.weight / heaviest).toFloat()).coerceIn(0.3f, 0.95f) } }
}
