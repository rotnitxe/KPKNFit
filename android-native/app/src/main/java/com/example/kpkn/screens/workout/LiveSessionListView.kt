package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.RestPauseData
import com.example.kpkn.data.models.DropSetData
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import com.example.kpkn.screens.workout.components.liveContentSwap
import com.example.kpkn.screens.workout.components.liveEnter
import com.example.kpkn.screens.workout.components.liveExit
import com.example.kpkn.screens.onboarding.design.wizardReducedMotion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import com.example.kpkn.data.models.MobilitySeries
import com.example.kpkn.data.models.WarmupSetDefinition
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.kpkn.domain.calibration.CalibrationDecisionType
import com.example.kpkn.ui.design.KpknPrimaryPill
import com.example.kpkn.ui.design.KpknSecondaryPill
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.example.kpkn.domain.workout.LiveInputDockMode
import com.example.kpkn.domain.workout.LiveInputFieldKind
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.RecordedTechniqueStatus
import com.example.kpkn.data.models.resolvedDistanceKm
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.effectiveRepRangeForSide
import com.example.kpkn.data.models.effectiveTargetRepsForSide
import com.example.kpkn.data.models.isEffectivelyUnilateral
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.SetPurpose
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.supersetGroupRefOrLegacyId
import com.example.kpkn.data.models.CalibrationStatus
import com.example.kpkn.domain.training.resolveLiveApreBlock
import com.example.kpkn.data.models.performedPurpose
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.WizardFonts
import com.example.kpkn.screens.workout.components.LiveCalibrationResult
import com.example.kpkn.screens.workout.components.LiveSetDetailSheet
import com.example.kpkn.screens.workout.components.RomBand
import com.example.kpkn.screens.workout.components.liveSetInitialRom
import com.example.kpkn.screens.workout.components.liveSetRomLabel
import com.example.kpkn.screens.workout.components.LiveSheet
import com.example.kpkn.screens.workout.components.LiveSheetNumberGrid
import com.example.kpkn.screens.workout.components.LiveSheetSecondary
import com.example.kpkn.screens.workout.components.LiveSheetSubtitle
import com.example.kpkn.screens.workout.components.LiveSheetLabeledField
import com.example.kpkn.screens.workout.components.LiveSheetMenuRow
import com.example.kpkn.screens.workout.components.LiveSheetPrimary
import com.example.kpkn.screens.workout.components.LiveSheetSectionLabel
import com.example.kpkn.screens.workout.components.LiveSheetSegmented
import com.example.kpkn.screens.workout.components.LiveSheetShortCopy
import com.example.kpkn.screens.workout.components.WorkoutKeyboardField
import com.example.kpkn.screens.workout.components.WorkoutNumericKeyboardDialog
import com.example.kpkn.screens.workout.components.WorkoutNumericTriggerBox
import com.example.kpkn.screens.workout.components.LiveSheetTextAction
import com.example.kpkn.screens.workout.components.RestRef02CardClockPanel
import com.example.kpkn.screens.workout.components.VoiceTargetStyle
import com.example.kpkn.screens.workout.components.voiceFlightTarget
import com.example.kpkn.screens.workout.components.voiceRowTargetKey
import com.example.kpkn.ui.components.icons.KpknLineIcons
import java.util.Locale

/** Una fila de la Lista: una serie real, con su identidad y su lado cuando es unilateral. */
internal data class ListSetRow(
    val exercise: Exercise,
    val exerciseOrder: Int,
    val setIndex: Int,
    val side: String?,
    val key: String,
    val label: String,
    val planned: ExerciseSet,
    val completed: CompletedSet?,
)

internal sealed interface ListSection {
    data class Single(val exercise: Exercise, val order: Int) : ListSection
    data class Superset(val groupId: String, val members: List<Pair<Exercise, Int>>) : ListSection
}

private fun sideLabel(side: String?): String? = when (side) {
    "left" -> "I"
    "right" -> "D"
    else -> null
}

// Tokens de la Lista del prototipo 02 (`.set-row`, `.exercise-row`, `.inline-editor`).
private val ListLine = Color(0x1AFFFFFF)
private val ListRowLine = Color(0x09FFFFFF)
private val ListActiveFill = Color(0x06FFFFFF)
private val ListEditorFill = Color(0x04FFFFFF)
private val ListEditorLine = Color(0x15FFFFFF)
private val ListChipFill = Color(0x05FFFFFF)
private val ListDone = Color(0xFF9EACA4)
private val ListSuperLine = Color(0xFFD0C9BC)
/** Largo del desvanecido de la Lista en sus dos bordes reales (arriba bajo la barra de estado, abajo sobre la barra de navegación). */
private val ListEdgeFade = 28.dp
private val SyneValue = TextStyle(fontFamily = WizardFonts.display, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
private val Body = TextStyle(fontFamily = WizardFonts.body)

/** El descanso que se ve dentro de la Lista: de aproximación, de movilidad, de serie efectiva o ya cumplido. */
private enum class ListRestKind { WARMUP, MOBILITY, WORKING, OVERRUN }

private fun mobilityEntryKey(exerciseId: String, mobilityId: String) = "mob-$exerciseId-$mobilityId"
private fun warmupEntryKey(exerciseId: String, warmupId: String) = "warm-$exerciseId-$warmupId"

/** Un ítem de la Lista; [segment] es la parte de la superficie del ejercicio que pinta (null: fuera de las tarjetas). */
private sealed class ListEntry(val key: String, val segment: ListCardSegment?) {
    class Intro(val count: String) : ListEntry("intro", null)
    class Header(val exercise: Exercise, val summary: String, val collapsed: Boolean, val done: Boolean) :
        ListEntry("ex-${exercise.id}", ListCardSegment.TOP)
    class Collapsed(val exercise: Exercise) : ListEntry("collapsed-${exercise.id}", ListCardSegment.MIDDLE)
    class SubLabel(key: String, val label: String, val count: String, val detail: String? = null) : ListEntry(key, ListCardSegment.MIDDLE)
    class Mobility(val exercise: Exercise, val mobility: MobilitySeries, val index: Int, val done: Boolean, val active: Boolean) :
        ListEntry(mobilityEntryKey(exercise.id, mobility.id), ListCardSegment.MIDDLE)
    class Warmup(
        val exercise: Exercise,
        val warmup: WarmupSetDefinition,
        val index: Int,
        val done: Boolean,
        val active: Boolean,
        val suggestedKg: Double?,
        val recorded: CompletedSet?,
        val workingKg: Double?,
    ) : ListEntry(warmupEntryKey(exercise.id, warmup.id), ListCardSegment.MIDDLE)
    class Rest(val kind: ListRestKind, inCard: Boolean) : ListEntry("rest-${kind.name}", if (inCard) ListCardSegment.MIDDLE else null)
    class SetRow(val row: ListSetRow, val superset: Boolean, val active: Boolean) : ListEntry(row.key, ListCardSegment.MIDDLE)
    class SupersetHead(val groupId: String, val members: List<Exercise>, val letter: String) : ListEntry("sg-$groupId", ListCardSegment.TOP)
    class Round(val groupId: String, val round: Int) : ListEntry("round-$groupId-$round", ListCardSegment.MIDDLE)
    class MemberName(key: String, val badge: String, val name: String, val first: Boolean) : ListEntry(key, ListCardSegment.MIDDLE)
    class End(key: String) : ListEntry(key, ListCardSegment.BOTTOM)
    class Cardio(val exercise: Exercise, val order: Int, val done: Boolean) : ListEntry("cardio-${exercise.id}", null)
    object Tail : ListEntry("list-tail", null)
}

/** Lo que toca hacer en la Lista, en su orden, para saltar al siguiente pendiente tras registrar. */
private fun ListEntry.isPendingStep(): Boolean = when (this) {
    is ListEntry.Mobility -> !done
    is ListEntry.Warmup -> !done
    is ListEntry.SetRow -> row.completed == null
    else -> false
}

/** La carga de trabajo de la que salen las aproximaciones: la primera serie efectiva prevista o ya registrada (nunca se inventa). */
private fun warmupAnchorKg(exercise: Exercise, completedSets: Map<String, CompletedSet>, fallback: Double?): Double? =
    exercise.sets.firstOrNull { !it.isEmptySlot }?.weight?.takeIf { it > 0.0 }
        ?: completedSets["${exercise.id}_0"]?.weight?.takeIf { it > 0.0 }
        ?: completedSets["${exercise.id}_0_L"]?.weight?.takeIf { it > 0.0 }
        ?: completedSets["${exercise.id}_0_R"]?.weight?.takeIf { it > 0.0 }
        ?: fallback?.takeIf { it > 0.0 }

/**
 * Vista Lista de la sesión en vivo (prototipo 02, B · Lista, con los cambios que pidió el usuario el 29-oct): sin cabecera de contexto
 * arriba; «REGISTRO DE LA SESIÓN x / n»; cada ejercicio es una superficie plana propia con su título como jerarquía principal y, dentro y
 * en este orden, su movilidad, sus aproximaciones (con kg y reps reales editables) y sus series efectivas. Lo registrado se queda en la
 * lista marcado y editable; el descanso se ve dentro de la lista, desplegado o minimizado; al terminar un ejercicio se pliega y se
 * despliega el siguiente, y la lista se desplaza sola para que lo que toca ahora quede siempre a la vista. Comparte borrador, historial y
 * registro con la tarjeta; nunca convierte el esfuerzo planificado en realizado.
 */
@Composable
internal fun LiveSessionListView(
    uiState: WorkoutUiState,
    exercises: List<Exercise>,
    currentExerciseId: String?,
    accentColor: Color,
    warmupWorkingWeight: Double?,
    viewModel: WorkoutViewModel,
    onRequestCardioStart: (CardioStartTarget) -> Unit = {},
    modifier: Modifier = Modifier,
    onOpenExerciseOptions: (String) -> Unit = {},
    onOpenTagList: (String) -> Unit = {},
    onOpenSupersetSettings: (String) -> Unit = {},
    /** Descanso de aproximación en marcha (`warmup-rest` del prototipo): segundos que quedan, total y cómo terminarlo. */
    warmupRestRemaining: Int? = null,
    warmupRestTotal: Int? = null,
    warmupRestIsMobility: Boolean = false,
    onEndWarmupRest: () -> Unit = {},
    /** Lo que necesita «Modo visual» dentro del editor: el análisis por serie, cómo abrirlo y los ajustes de vídeo. */
    media: ListEditorMedia = ListEditorMedia(),
    /** Pedido desde «Opciones de la serie» (ejercicio, serie, «advanced» o «details»): abre esa serie con ese panel. */
    panelRequest: Triple<String, Int, String>? = null,
    onPanelRequestConsumed: () -> Unit = {},
    /** Alto de la isla flotante que queda encima (`.list-area { padding-top }`): la lista pasa por debajo al desplazarse. */
    topInset: Dp = 0.dp,
    /** Descanso de una serie efectiva en marcha: segundos que quedan y total. Desplegado, lo cubre la pantalla completa; minimizado, se ve aquí. */
    workingRestRemaining: Int? = null,
    workingRestTotal: Int? = null,
    /** Fuente del desenfoque de la isla de arriba: las filas de la lista se registran aquí para verse borrosas a través del vidrio. */
    hazeState: HazeState? = null,
    onOpenTechniqueInCards: () -> Unit = {},
) {
    val settings by viewModel.settings.collectAsState()
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var collapsedApreKeys by rememberSaveable { mutableStateOf<Set<String>>(emptySet()) }
    var recordRequest by remember { mutableIntStateOf(0) }
    // Un toque en ✓ de una fila cerrada la abre y registra a la vez; tocar el esfuerzo abre su escala.
    var autoRecordKey by remember { mutableStateOf<String?>(null) }
    // Panel que debe abrir el editor de una fila: «scale» (esfuerzo), «advanced» o «details».
    var panelOpen by remember { mutableStateOf<Pair<String, String>?>(null) }
    val canonicalSteps = remember(uiState.session, uiState.activeMode, exercises, uiState.omittedSetKeys) {
        viewModel.workoutStepPositions(uiState)
    }
    val sections = remember(exercises, canonicalSteps) { buildSections(exercises, canonicalSteps) }
    val doneExerciseIds = sections.filterIsInstance<ListSection.Single>().filter { section ->
        !isCardioExercise(section.exercise) && rowsFor(section.exercise, section.order, uiState.completedSets, uiState.omittedSetKeys).let { rows ->
            rows.isNotEmpty() && rows.all { it.completed != null }
        }
    }.map { it.exercise.id }
    // Al abrir la Lista, los ejercicios ya terminados aparecen plegados desde el primer fotograma (sin saltos de desplazamiento).
    var collapsed by rememberSaveable { mutableStateOf(doneExerciseIds) }
    // Ejercicios terminados que la Lista ya plegó: solo se pliega uno en el momento de terminarlo.
    var foldedDone by rememberSaveable { mutableStateOf(doneExerciseIds) }
    var movementSheet by remember { mutableStateOf<Pair<String, String>?>(null) }
    val reduced = wizardReducedMotion()
    val executableSteps = remember(canonicalSteps) {
        canonicalSteps.filter { it.type == WorkoutStepType.WORKING_SET || it.type == WorkoutStepType.CARDIO }
    }
    val workingDone = executableSteps.count { step ->
        val key = if (step.type == WorkoutStepType.CARDIO) {
            WorkoutStepRules.cardioCompletionKey(step.exerciseId, step.setIndex ?: 0)
        } else step.stepKey
        uiState.completedSets[key]?.let { !it.skipped && it.techniqueStatus != RecordedTechniqueStatus.OPEN } == true
    }
    val workingTotal = executableSteps.size

    // Carga sugerida de cada aproximación: la misma fuente que la tarjeta y la voz (kg alcanzables con el material real, ya redondeados;
    // null = falta la carga de trabajo, nunca 0) y la carga de trabajo de la que sale.
    val warmupPlan = remember(exercises, uiState.completedSets, uiState.exerciseTags, warmupWorkingWeight, currentExerciseId) {
        exercises.filter { it.warmupSets.isNotEmpty() }.associate { exercise ->
            val tag = uiState.exerciseTags[exercise.id]
            val anchor = warmupAnchorKg(exercise, uiState.completedSets, warmupWorkingWeight.takeIf { exercise.id == currentExerciseId })
            val suggested = exercise.warmupSets.indices.map { index ->
                viewModel.getWarmupDisplayWeight(exercise = exercise, warmupIndex = index, activeTag = tag, workingWeightAnchor = anchor)
            }
            exercise.id to (suggested to (anchor ?: viewModel.getWarmupWorkingWeightAnchor(exercise, tag)?.takeIf { it > 0.0 }))
        }
    }

    // Dónde va el descanso que corre: tras la aproximación o la movilidad que lo abrió, o tras la serie recién registrada.
    val restModal = uiState.restModalState
    val restKind: ListRestKind? = when {
        warmupRestRemaining != null -> if (warmupRestIsMobility) ListRestKind.MOBILITY else ListRestKind.WARMUP
        workingRestRemaining != null -> ListRestKind.WORKING
        uiState.restOverrun != null && uiState.isRestMinimized && !uiState.isRestTimerRunning -> ListRestKind.OVERRUN
        else -> null
    }
    val restAnchor: String? = when (restKind) {
        ListRestKind.WARMUP -> restModal?.warmupSetId?.let { warmupId ->
            exercises.firstOrNull { exercise -> exercise.warmupSets.any { it.id == warmupId } }?.let { warmupEntryKey(it.id, warmupId) }
        }
        ListRestKind.MOBILITY -> (exercises.firstOrNull { it.id == currentExerciseId } ?: exercises.firstOrNull { it.id == restModal?.exerciseId })
            ?.let { exercise -> exercise.mobilitySeries.lastOrNull()?.let { mobilityEntryKey(exercise.id, it.id) } }
        ListRestKind.WORKING, ListRestKind.OVERRUN -> uiState.setJustLoggedKey
        null -> null
    }

    fun buildEntries(collapsedIds: Set<String>): List<ListEntry> {
        val out = mutableListOf<ListEntry>()
        var restPlaced = false
        fun addRestAfter(key: String) {
            if (restKind != null && !restPlaced && key == restAnchor) {
                out += ListEntry.Rest(restKind, inCard = true)
                restPlaced = true
            }
        }
        fun addPreparation(exercise: Exercise, badge: String?) {
            if (exercise.mobilitySeries.isNotEmpty()) {
                val done = exercise.mobilitySeries.count { mobilityDone(uiState, exercise.id, it.id, it.sets) }
                out += ListEntry.SubLabel("sub-${exercise.id}-mob", "MOVILIDAD", "$done / ${exercise.mobilitySeries.size}", badge)
                exercise.mobilitySeries.forEachIndexed { index, mobility ->
                    val stepKey = WorkoutStepRules.mobilityStepKey(exercise.id, mobility.id)
                    val active = uiState.activeStepKey.let { it == stepKey || it?.startsWith("${stepKey}_set_") == true }
                    out += ListEntry.Mobility(exercise, mobility, index, mobilityDone(uiState, exercise.id, mobility.id, mobility.sets), active)
                    addRestAfter(mobilityEntryKey(exercise.id, mobility.id))
                }
            }
            if (exercise.warmupSets.isNotEmpty()) {
                val plan = warmupPlan[exercise.id]
                val workingKg = plan?.second
                val done = exercise.warmupSets.count { warmupDone(uiState, exercise.id, it.id) }
                val detail = listOfNotNull(badge, workingKg?.let { "Trabajo · ${listNumber(it)} kg" }).joinToString(" · ").ifBlank { null }
                out += ListEntry.SubLabel("sub-${exercise.id}-warm", "APROXIMACIONES", "$done / ${exercise.warmupSets.size}", detail)
                exercise.warmupSets.forEachIndexed { index, warmup ->
                    val stepKey = WorkoutStepRules.warmupStepKey(exercise.id, warmup.id)
                    out += ListEntry.Warmup(
                        exercise = exercise, warmup = warmup, index = index, done = warmupDone(uiState, exercise.id, warmup.id),
                        active = uiState.activeStepKey == stepKey, suggestedKg = plan?.first?.getOrNull(index),
                        recorded = uiState.completedSets[stepKey], workingKg = workingKg,
                    )
                    addRestAfter(warmupEntryKey(exercise.id, warmup.id))
                }
            }
        }
        out += ListEntry.Intro("$workingDone / $workingTotal")
        val supersets = sections.filterIsInstance<ListSection.Superset>()
        sections.forEach { section ->
            when (section) {
                is ListSection.Single -> {
                    val exercise = section.exercise
                    val rows = rowsFor(exercise, section.order, uiState.completedSets, uiState.omittedSetKeys)
                    if (isCardioExercise(exercise)) {
                        val indices = WorkoutStepRules.cardioSetIndices(exercise, uiState.omittedSetKeys)
                        if (indices.isNotEmpty()) out += ListEntry.Cardio(exercise, section.order, indices.all {
                            WorkoutStepRules.cardioCompletionKey(exercise.id, it) in uiState.completedSets
                        })
                        return@forEach
                    }
                    val isCollapsed = exercise.id in collapsedIds
                    val exerciseDone = rows.isNotEmpty() && rows.all { it.completed != null }
                    val registered = rows.count { it.completed != null && !it.completed.skipped }
                    val summary = listOfNotNull(
                        "APRE · revisar".takeIf { exercise.apreBlock != null && resolveLiveApreBlock(exercise) == null },
                        exercise.mobilitySeries.takeIf { it.isNotEmpty() }?.let { list ->
                            "Movilidad ${list.count { mobilityDone(uiState, exercise.id, it.id, it.sets) }}/${list.size}"
                        },
                        exercise.warmupSets.takeIf { it.isNotEmpty() }?.let { list ->
                            "Aprox. ${list.count { warmupDone(uiState, exercise.id, it.id) }}/${list.size}"
                        },
                        "Series $registered/${rows.size}",
                    ).joinToString(" · ")
                    out += ListEntry.Header(exercise, summary, isCollapsed, exerciseDone)
                    if (isCollapsed) {
                        out += ListEntry.Collapsed(exercise)
                    } else {
                        addPreparation(exercise, badge = null)
                        if (exercise.mobilitySeries.isNotEmpty() || exercise.warmupSets.isNotEmpty()) {
                            out += ListEntry.SubLabel("sub-${exercise.id}-work", "SERIES EFECTIVAS", "$registered / ${rows.size}")
                        }
                        rows.forEach { row ->
                            out += ListEntry.SetRow(row, superset = false, active = isActive(row, uiState, currentExerciseId))
                            addRestAfter(row.key)
                        }
                    }
                    out += ListEntry.End("end-${exercise.id}")
                }
                is ListSection.Superset -> {
                    val letter = ('A' + supersets.indexOf(section).coerceAtLeast(0)).toString()
                    out += ListEntry.SupersetHead(section.groupId, section.members.map { it.first }, letter)
                    section.members.filter { isCardioExercise(it.first) }.forEach { (member, order) ->
                        val indices = WorkoutStepRules.cardioSetIndices(member, uiState.omittedSetKeys)
                        if (indices.isNotEmpty()) out += ListEntry.Cardio(member, order, indices.all {
                            WorkoutStepRules.cardioCompletionKey(member.id, it) in uiState.completedSets
                        })
                    }
                    section.members.forEachIndexed { memberIdx, (member, _) ->
                        if (!isCardioExercise(member)) addPreparation(member, badge = "$letter${memberIdx + 1}")
                    }
                    val roundCount = section.members.maxOfOrNull { member -> member.first.sets.indexOfLast { !it.isEmptySlot } + 1 } ?: 0
                    for (round in 0 until roundCount) {
                        if (section.members.none { (member, _) -> !isCardioExercise(member) && member.sets.getOrNull(round)?.isEmptySlot == false && !WorkoutStepRules.isSetOmitted(member.id, round, uiState.omittedSetKeys) }) continue
                        out += ListEntry.Round(section.groupId, round)
                        section.members.forEachIndexed { memberIdx, (member, order) ->
                            if (isCardioExercise(member)) return@forEachIndexed
                            val set = member.sets.getOrNull(round) ?: return@forEachIndexed
                            if (set.isEmptySlot || WorkoutStepRules.isSetOmitted(member.id, round, uiState.omittedSetKeys)) return@forEachIndexed
                            out += ListEntry.MemberName("sm-${member.id}-$round", "$letter${memberIdx + 1}", displayWorkoutExerciseName(member),
                                first = memberIdx == 0)
                            rowsForSet(member, order, round, set, uiState.completedSets, "${round + 1}").forEach { row ->
                                out += ListEntry.SetRow(row, superset = true, active = isActive(row, uiState, currentExerciseId))
                                addRestAfter(row.key)
                            }
                        }
                    }
                    out += ListEntry.End("sg-end-${section.groupId}")
                }
            }
        }
        // Si lo que abrió el descanso está plegado (o no está en la lista), el descanso va arriba, a la vista.
        if (restKind != null && !restPlaced) out.add(1, ListEntry.Rest(restKind, inCard = false))
        out += ListEntry.Tail
        return out
    }

    val entries = buildEntries(collapsed.toSet())
    // El orden completo de lo que toca (sin pliegues) para saltar al siguiente pendiente aunque esté en un ejercicio plegado.
    val stepOrder = buildEntries(emptySet()).filter { it is ListEntry.Mobility || it is ListEntry.Warmup || it is ListEntry.SetRow }

    // Al terminar un ejercicio se pliega y se despliega el siguiente (pedido del usuario, 29-oct).
    LaunchedEffect(doneExerciseIds) {
        val known = foldedDone
        val newlyDone = doneExerciseIds.filter { it !in known }
        if (newlyDone.isNotEmpty()) {
            val singles = sections.filterIsInstance<ListSection.Single>().map { it.exercise.id }
            val nextIds = newlyDone.mapNotNull { id ->
                singles.drop(singles.indexOf(id) + 1).firstOrNull { it !in doneExerciseIds }
            }
            collapsed = (collapsed + newlyDone).distinct() - nextIds.toSet()
        }
        foldedDone = known.filter { it in doneExerciseIds } + newlyDone
    }

    fun unfold(exerciseId: String) {
        if (exerciseId in collapsed) collapsed = collapsed - exerciseId
    }

    fun hasUnresolvedApreProposalForRow(row: ListSetRow): Boolean {
        val state = viewModel.uiState.value
        val completed = state.completedSets[row.key]
            ?: state.completedSets[workoutSetKey(row.exercise.id, row.setIndex, row.side)]
            ?: row.completed
            ?: return false
        return viewModel.calibrationForSet(completed)?.let {
            it.apre != null && it.status == CalibrationStatus.PROPOSED
        } == true
    }

    /** Tras registrar algo, el acordeón salta a lo siguiente pendiente en el orden de la lista (`adjacent(1)` del prototipo). */
    fun advanceFrom(key: String, selectStep: Boolean) {
        val index = stepOrder.indexOfFirst { it.key == key }
        val next = stepOrder.drop(index + 1).firstOrNull { it.isPendingStep() }
        val currentRow = (stepOrder.getOrNull(index) as? ListEntry.SetRow)?.row
        if (currentRow != null && next is ListEntry.SetRow && next.row.exercise.id == currentRow.exercise.id &&
            hasUnresolvedApreProposalForRow(currentRow)
        ) {
            expandedKey = null
            if (selectStep) {
                viewModel.selectWorkoutStep(WorkoutStepRules.workingStepKey(next.row.exercise.id, next.row.setIndex, next.row.side))
            }
            return
        }
        when (next) {
            is ListEntry.SetRow -> {
                expandedKey = next.key
                unfold(next.row.exercise.id)
                if (selectStep) viewModel.selectWorkoutStep(WorkoutStepRules.workingStepKey(next.row.exercise.id, next.row.setIndex, next.row.side))
            }
            is ListEntry.Warmup -> {
                expandedKey = next.key
                unfold(next.exercise.id)
                if (selectStep) viewModel.selectWorkoutStep(WorkoutStepRules.warmupStepKey(next.exercise.id, next.warmup.id))
            }
            is ListEntry.Mobility -> {
                expandedKey = null
                unfold(next.exercise.id)
                if (selectStep) viewModel.selectWorkoutStep(WorkoutStepRules.mobilityStepKey(next.exercise.id, next.mobility.id))
            }
            else -> expandedKey = null
        }
    }

    fun open(row: ListSetRow) {
        val opening = expandedKey != row.key
        expandedKey = if (opening) row.key else null
        if (opening) viewModel.selectWorkoutStep(WorkoutStepRules.workingStepKey(row.exercise.id, row.setIndex, row.side))
    }
    fun openTechnique(row: ListSetRow) {
        val stepKey = WorkoutStepRules.workingStepKey(row.exercise.id, row.setIndex, row.side)
        viewModel.selectWorkoutStep(stepKey)
        if (viewModel.uiState.value.activeStepKey == stepKey) onOpenTechniqueInCards()
    }
    fun openWarmup(entry: ListEntry.Warmup) {
        val opening = expandedKey != entry.key
        expandedKey = if (opening) entry.key else null
        if (opening && !entry.done) viewModel.selectWorkoutStep(WorkoutStepRules.warmupStepKey(entry.exercise.id, entry.warmup.id))
    }
    fun registerWarmup(entry: ListEntry.Warmup, kg: Double?, reps: Int) {
        viewModel.launchWorkoutCommand {
            val result = if (entry.done) viewModel.reportWarmupStepAndAwait(entry.exercise.id, entry.warmup.id, kg, reps)
            else viewModel.completeWarmupStepAndAwait(entry.exercise.id, entry.warmup.id, usedWeightKg = kg, reportedReps = reps)
            if (result.succeeded) advanceFrom(entry.key, selectStep = false)
        }
    }
    fun toggleMobility(entry: ListEntry.Mobility) {
        val done = !entry.done
        viewModel.setMobilityExerciseCompleted(entry.exercise.id, entry.mobility.id, done)
    }
    fun register(row: ListSetRow) {
        if (row.completed?.techniqueStatus == RecordedTechniqueStatus.OPEN) {
            openTechnique(row)
            return
        }
        if (row.completed != null && !row.completed.skipped) {
            viewModel.showSeriesTypeSheet(row.exercise.id, row.setIndex)
            return
        }
        if (expandedKey != row.key) {
            open(row)
            autoRecordKey = row.key
        } else {
            recordRequest++
        }
    }
    fun openEffort(row: ListSetRow) {
        if (expandedKey != row.key) open(row)
        panelOpen = row.key to "scale"
    }
    val orderedRows = stepOrder.filterIsInstance<ListEntry.SetRow>().map { it.row }
    // Como en el prototipo, la Lista abre con el acordeón de lo que toca desplegado (una sola vez: luego manda el usuario): la serie del
    // paso activo o, si toca una aproximación, su editor con los kg. Si toca la movilidad, no se abre nada (no se salta la preparación).
    var initialOpenDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (initialOpenDone) return@LaunchedEffect
        initialOpenDone = true
        if (expandedKey == null) {
            expandedKey = stepOrder.firstOrNull { entry ->
                entry.isPendingStep() && ((entry as? ListEntry.SetRow)?.active == true || (entry as? ListEntry.Warmup)?.active == true)
            }?.key
        }
    }
    LaunchedEffect(panelRequest) {
        val request = panelRequest ?: return@LaunchedEffect
        onPanelRequestConsumed()
        val target = orderedRows.firstOrNull { it.exercise.id == request.first && it.setIndex == request.second } ?: return@LaunchedEffect
        unfold(target.exercise.id)
        expandedKey = target.key
        panelOpen = target.key to request.third
    }

    // Autodesplazamiento (pedido del usuario, 29-oct): lo que toca ahora (el descanso que aparece, el editor abierto o la fila activa)
    // queda siempre a la vista. Solo se mueve si eso no se ve entero y nunca mientras la persona arrastra la lista.
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    val restKey = entries.firstOrNull { it is ListEntry.Rest }?.key
    val activeKey = entries.firstOrNull { entry ->
        when (entry) {
            is ListEntry.SetRow -> entry.active
            is ListEntry.Warmup -> entry.active && !entry.done
            is ListEntry.Mobility -> entry.active && !entry.done
            else -> false
        }
    }?.key
    val focusKey = restKey ?: expandedKey?.takeIf { key -> entries.any { it.key == key } } ?: activeKey
    val density = androidx.compose.ui.platform.LocalDensity.current
    val navBottomDp = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val imeBottomDp = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    val listBottomPadding = (navBottomDp - imeBottomDp).coerceAtLeast(0.dp) + 24.dp
    LaunchedEffect(focusKey) {
        val key = focusKey ?: return@LaunchedEffect
        // Deja que el editor o el descanso terminen de desplegarse antes de medir.
        if (!reduced) delay(LIST_FOCUS_SETTLE_MS)
        // Al menos un fotograma de por medio: sin medir la lista, todo parecería fuera de la vista.
        androidx.compose.runtime.withFrameNanos { }
        if (dragged || listState.isScrollInProgress) return@LaunchedEffect
        val index = entries.indexOfFirst { it.key == key }
        if (index < 0) return@LaunchedEffect
        val info = listState.layoutInfo
        val visibleTop = 0
        val visibleBottom = info.viewportEndOffset - info.afterContentPadding
        val item = info.visibleItemsInfo.firstOrNull { it.key == key }
        if (item != null && item.offset >= visibleTop && item.offset + item.size <= visibleBottom) return@LaunchedEffect
        // Con la fila anterior a la vista, si cabe: da contexto (la serie recién registrada encima de su descanso).
        val roomForContext = item == null || item.size + with(density) { 64.dp.roundToPx() } < visibleBottom
        val target = if (roomForContext) (index - 1).coerceAtLeast(0) else index
        if (reduced) listState.scrollToItem(target) else listState.animateScrollToItem(target)
    }

    val movement = movementSheet?.let { (exerciseId, mobilityId) ->
        entries.filterIsInstance<ListEntry.Mobility>().firstOrNull { it.exercise.id == exerciseId && it.mobility.id == mobilityId }
    }
    movement?.let { entry ->
        LiveListMovementSheet(entry.mobility, mobilityVolume(entry.mobility), entry.done, onToggle = { toggleMobility(entry) },
            onDismiss = { movementSheet = null })
    }

    LiveListStrictTouch {
    LazyColumn(
        state = listState,
        // Desvanecido solo en los dos bordes REALES de la lista (pedido del usuario, 29-oct; contrato `lx-l-medidas`): la lista ocupa toda la
        // pantalla (bajo la barra de estado, bajo la isla y bajo la barra de gestos) y se funde 24 dp arriba (desde y = 0) y 28 dp abajo (hasta el
        // borde físico). La isla de arriba es vidrio: las filas pasan por debajo y se ven desenfocadas a través de ella, sin corte.
        modifier = modifier.fillMaxSize()
            .liveListEdgeMask()
            // La fuente del desenfoque de la isla va DESPUÉS del desvanecido (más adentro): graba las filas sin fundir, así el vidrio
            // las desenfoca también donde, a la vista, ya se han fundido.
            .then(if (hazeState != null) Modifier.hazeSource(state = hazeState) else Modifier)
            .testTag("live-list"),
        // Arriba: cabecera + 14 dp (`topInset`). Abajo: el inset de navegación + 24 dp, para que el último ejercicio pueda subir hasta quedar
        // entero sobre el desvanecido (`lx-l-medidas`). Con el teclado abierto la lista ya termina sobre él: solo quedan los 24 dp.
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, top = topInset, bottom = listBottomPadding),
    ) {
        items(entries, key = { it.key }, contentType = { it::class }) { entry ->
            // Toda aparición, desaparición y recolocación se funde y se desliza (corte inmediato con el movimiento reducido).
            val motion = Modifier.animateItem(
                fadeInSpec = if (reduced) null else tween(220, easing = FastOutSlowInEasing),
                placementSpec = if (reduced) null else tween(280, easing = FastOutSlowInEasing),
                fadeOutSpec = if (reduced) null else tween(160, easing = FastOutSlowInEasing),
            )
            if (entry is ListEntry.End) {
                // El cierre de la superficie del ejercicio y, fuera de ella, más aire que entre filas.
                Column(motion.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(10.dp).listCardSegment(ListCardSegment.BOTTOM).listTapGuard())
                    Spacer(Modifier.height(ListCardGap))
                }
                return@items
            }
            Box(motion.fillMaxWidth().then(entry.segment?.let { Modifier.listCardSegment(it) } ?: Modifier).listTapGuard()) {
                when (entry) {
                    is ListEntry.Intro -> ListIntro("REGISTRO DE LA SESIÓN", entry.count)
                    is ListEntry.Header -> {
                        val activeTagIds = uiState.activeTagsByExercise[entry.exercise.id].orEmpty()
                        val exTags = viewModel.tagsForExercise(entry.exercise.id)
                        val exProfiles = viewModel.profilesForExercise(entry.exercise)
                        val activeTagLabels = exTags
                            .filter { it.id in activeTagIds }
                            .mapNotNull { tag ->
                                val sameNameCount = exTags.count {
                                    com.example.kpkn.domain.workout.WorkoutTagResolver.namesMatch(it.name, tag.name)
                                }
                                val brand = exProfiles.firstOrNull { it.tagId == tag.id }?.machineBrand
                                    ?: exProfiles.takeIf { sameNameCount <= 1 }
                                        ?.firstOrNull { it.tagId == tag.name }?.machineBrand
                                workoutTagDisplayTitle(tag.name, brand).takeIf { it.isNotBlank() }
                            }
                        ExerciseListHeader(
                            exercise = entry.exercise,
                            summary = entry.summary,
                            tagLabel = activeTagLabels.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Default",
                            collapsed = entry.collapsed,
                            done = entry.done,
                            onToggleCollapse = {
                                collapsed = if (entry.collapsed) collapsed - entry.exercise.id else collapsed + entry.exercise.id
                            },
                            onOpenTags = { onOpenTagList(entry.exercise.id) },
                            onOptions = { onOpenExerciseOptions(entry.exercise.id) },
                        )
                    }
                    is ListEntry.Collapsed -> Text(
                        "Tocar para desplegar",
                        Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(role = Role.Button) { unfold(entry.exercise.id) }
                            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 8.dp).testTag("live-list-collapsed-${entry.exercise.id}"),
                        style = Body.copy(fontSize = 12.sp), color = WizardColors.textFaint,
                    )
                    is ListEntry.SubLabel -> LiveListSubLabel(entry.label, entry.count, entry.detail, tag = "live-list-${entry.key}")
                    is ListEntry.Mobility -> LiveListMobilityRow(
                        index = entry.index,
                        mobility = entry.mobility,
                        volume = mobilityVolume(entry.mobility),
                        done = entry.done,
                        active = entry.active,
                        onOpen = { movementSheet = entry.exercise.id to entry.mobility.id },
                        onToggle = { toggleMobility(entry) },
                    )
                    is ListEntry.Warmup -> ListWarmupItem(
                        entry = entry,
                        expanded = expandedKey == entry.key,
                        loadStepKg = resolveExerciseLoadIncrementKg(entry.exercise, settings),
                        onOpen = { openWarmup(entry) },
                        onQuickRegister = {
                            // ✓ en una pendiente: se registra con la carga sugerida y las reps previstas; ya hecha, abre su editor.
                            if (entry.done) openWarmup(entry) else registerWarmup(entry, entry.suggestedKg, entry.warmup.targetReps)
                        },
                        onRegister = { kg, reps -> registerWarmup(entry, kg, reps) },
                        onMarkPending = { viewModel.markWarmupComplete(entry.exercise.id, entry.warmup.id, completed = false) },
                    )
                    is ListEntry.Rest -> ListRestItem(
                        kind = entry.kind,
                        uiState = uiState,
                        exercises = exercises,
                        warmupPlan = warmupPlan,
                        warmupRestRemaining = warmupRestRemaining,
                        warmupRestTotal = warmupRestTotal,
                        workingRestRemaining = workingRestRemaining,
                        workingRestTotal = workingRestTotal,
                        onEndWarmupRest = onEndWarmupRest,
                        viewModel = viewModel,
                    )
                    is ListEntry.SetRow -> {
                        val row = entry.row
                        // `.v2-superset` (filete crema de 2 y 13 de margen) + `.v2-super-exercise` (filete de 1 y 10 de sangría).
                        val inset = if (entry.superset) {
                            Modifier.padding(horizontal = 14.dp).supersetRail(inner = false).padding(start = 13.dp).supersetRail(inner = true).padding(start = 10.dp)
                        } else Modifier.padding(horizontal = 12.dp)
                        Box(inset) {
                            Column {
                                ListRowWithEditor(row, expandedKey == row.key, entry.active, uiState, viewModel,
                                    recordRequest, onOpen = { open(row) }, onRegister = { register(row) }, onClose = { expandedKey = null },
                                    onEffort = { openEffort(row) }, onRecorded = { advanceFrom(row.key, selectStep = false) },
                                    autoRecord = autoRecordKey == row.key, onAutoRecordConsumed = { autoRecordKey = null },
                                    openPanel = panelOpen?.takeIf { it.first == row.key }?.second, onPanelConsumed = { panelOpen = null },
                                     supersetColumns = entry.superset, media = media,
                                     onOpenTechnique = { openTechnique(row) })
                                LiveListApreStrip(
                                    row = row,
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    isEditing = expandedKey == row.key,
                                    isCollapsed = row.key in collapsedApreKeys,
                                    onCollapse = { collapsedApreKeys = collapsedApreKeys + row.key },
                                    onToggleCollapse = {
                                        collapsedApreKeys = if (row.key in collapsedApreKeys) {
                                            collapsedApreKeys - row.key
                                        } else {
                                            collapsedApreKeys + row.key
                                        }
                                    },
                                    onContinue = {
                                        collapsedApreKeys = collapsedApreKeys + row.key
                                        advanceFrom(row.key, selectStep = true)
                                    },
                                    onEdit = {
                                        unfold(row.exercise.id)
                                        expandedKey = row.key
                                        viewModel.selectWorkoutStep(WorkoutStepRules.workingStepKey(row.exercise.id, row.setIndex, row.side))
                                    },
                                )
                            }
                        }
                    }
                    is ListEntry.SupersetHead -> Box(Modifier.padding(horizontal = 14.dp)) {
                        SupersetHeader(entry.members, entry.letter, onSettings = { onOpenSupersetSettings(entry.groupId) })
                    }
                    is ListEntry.Round -> Box(Modifier.padding(horizontal = 14.dp)) { RoundLabel(entry.round, entry.groupId) }
                    is ListEntry.MemberName -> Box(Modifier.padding(horizontal = 14.dp)) { SupersetMemberName(entry.badge, entry.name, entry.first) }
                    is ListEntry.Cardio -> Box(Modifier.padding(bottom = ListCardGap - 6.dp)) {
                        ListCardioBlock(entry.exercise, entry.done) {
                            viewModel.prepareCardioPageFromList(entry.exercise.id)?.let(onRequestCardioStart)
                        }
                    }
                    ListEntry.Tail -> Spacer(Modifier.height(8.dp))
                    is ListEntry.End -> Unit
                }
            }
        }
    }
    }
}

/** Una aproximación de la Lista: su fila y, desplegado debajo, su editor con los kg y las reps reales. */
@Composable
private fun ListWarmupItem(
    entry: ListEntry.Warmup,
    expanded: Boolean,
    loadStepKg: Double = 2.5,
    onOpen: () -> Unit,
    onQuickRegister: () -> Unit,
    onRegister: (Double?, Int) -> Unit,
    onMarkPending: () -> Unit,
) {
    val reduced = wizardReducedMotion()
    val label = "A${entry.index + 1}"
    val recordedKg = entry.recorded?.weight?.takeIf { entry.done && it > 0.0 }
    val recordedReps = entry.recorded?.reps?.takeIf { entry.done && it > 0 }
    val percent = listWarmupPercent(entry.warmup.percentageOfWorkingWeight)
    val hint = when {
        entry.done -> "Registrada · corrige los kg o las reps si hace falta"
        entry.suggestedKg != null && entry.workingKg != null ->
            "Sugerido · ${listNumber(entry.suggestedKg)} kg × ${entry.warmup.targetReps} · $percent de ${listNumber(entry.workingKg)} kg"
        entry.suggestedKg != null -> "Sugerido · ${listNumber(entry.suggestedKg)} kg × ${entry.warmup.targetReps}"
        else -> "Sin carga de trabajo: escribe los kg que usaste"
    }
    Column(Modifier.fillMaxWidth().listAnimatedSize()) {
        LiveListWarmupRow(
            label = label,
            percent = percent,
            dose = listDose(recordedKg ?: entry.suggestedKg, "${recordedReps ?: entry.warmup.targetReps}"),
            done = entry.done,
            active = entry.active && !entry.done,
            expanded = expanded,
            tag = "live-list-warm-row-${entry.exercise.id}-${entry.warmup.id}",
            onOpen = onOpen,
            onCheck = onQuickRegister,
        )
        AnimatedVisibility(visible = expanded, enter = liveEnter(reduced), exit = liveExit(reduced)) {
            LiveListWarmupEditor(
                label = label,
                tag = "live-list-warm-${entry.exercise.id}-${entry.warmup.id}",
                suggestedKg = entry.suggestedKg,
                targetReps = entry.warmup.targetReps,
                recorded = entry.recorded,
                done = entry.done,
                hint = hint,
                loadStepKg = loadStepKg,
                onRegister = onRegister,
                onMarkPending = onMarkPending,
            )
        }
    }
}

/**
 * El descanso dentro de la Lista. El de aproximación o movilidad se ve desplegado (la tarjeta del descanso) o minimizado (una fila
 * compacta) y se alterna entre ambos; el de las series efectivas, desplegado, ocupa la pantalla completa y, minimizado, queda aquí.
 */
@Composable
private fun ListRestItem(
    kind: ListRestKind,
    uiState: WorkoutUiState,
    exercises: List<Exercise>,
    warmupPlan: Map<String, Pair<List<Double?>, Double?>>,
    warmupRestRemaining: Int?,
    warmupRestTotal: Int?,
    workingRestRemaining: Int?,
    workingRestTotal: Int?,
    onEndWarmupRest: () -> Unit,
    viewModel: WorkoutViewModel,
) {
    val reduced = wizardReducedMotion()
    val minimized = uiState.isRestMinimized
    when (kind) {
        ListRestKind.WARMUP, ListRestKind.MOBILITY -> {
            val remaining = (warmupRestRemaining ?: 0).coerceAtLeast(0)
            val total = (warmupRestTotal ?: 60).coerceAtLeast(1)
            val kicker = if (kind == ListRestKind.MOBILITY) "DESCANSO · MOVILIDAD" else "DESCANSO · APROX."
            val warmupExercise = uiState.restModalState?.warmupSetId?.let { id -> exercises.firstOrNull { e -> e.warmupSets.any { it.id == id } } }
            val next = if (kind == ListRestKind.MOBILITY || warmupExercise == null) null else {
                warmupExercise.warmupSets.withIndex().firstOrNull { !warmupDone(uiState, warmupExercise.id, it.value.id) }?.let { (index, warmup) ->
                    val kg = warmupPlan[warmupExercise.id]?.first?.getOrNull(index)
                    "A${index + 1}" to "${kg?.let(::listNumber) ?: "—"} kg × ${warmup.targetReps}"
                }
            }
            AnimatedContent(minimized, transitionSpec = { liveContentSwap(reduced, animateSize = true) }, label = "live-list-rest") { mini ->
                if (mini) {
                    LiveListRestBar("DESCANSO", remaining, 1f - remaining.toFloat() / total, tag = "live-list-rest-mini",
                        onExpand = { viewModel.toggleRestMinimized() }, onAddTime = { viewModel.addPreparationRestTime(15) }, onEnd = onEndWarmupRest,
                        detail = if (kind == ListRestKind.MOBILITY) "movilidad" else "aprox.")
                } else {
                    Box(Modifier.padding(horizontal = 10.dp)) {
                        ListWarmupRest(remaining, total, kicker, next, onEnd = onEndWarmupRest, onMinimize = { viewModel.toggleRestMinimized() },
                            isPaused = uiState.restModalState?.pausedRemainingSeconds != null,
                            onAdjust = { viewModel.addPreparationRestTime(it) }, onTogglePause = { viewModel.toggleRestPause() })
                    }
                }
            }
        }
        ListRestKind.WORKING -> {
            val remaining = (workingRestRemaining ?: 0).coerceAtLeast(0)
            val total = (workingRestTotal ?: 90).coerceAtLeast(1)
            LiveListRestBar(
                kicker = "DESCANSO",
                detail = "serie",
                remainingSeconds = remaining,
                progress = 1f - remaining.toFloat() / total,
                tag = "live-list-rest-mini",
                onExpand = { if (uiState.isRestMinimized) viewModel.toggleRestMinimized() },
                onAddTime = { viewModel.addRestTime(15) },
                onEnd = { viewModel.stopRestTimer() },
            )
        }
        ListRestKind.OVERRUN -> LiveListRestBar(
            kicker = "DESCANSO CUMPLIDO",
            remainingSeconds = null,
            progress = 1f,
            tag = "live-list-rest-mini",
            onExpand = { viewModel.toggleRestMinimized() },
            onAddTime = null,
            onEnd = { viewModel.dismissRestOverrun() },
            endLabel = "Seguir",
        )
    }
}

private const val LIST_FOCUS_SETTLE_MS = 320L

// La fila activa es la del paso activo de la sesión: mientras toca la movilidad o una aproximación, ninguna serie efectiva lo es (antes
// se miraba solo `currentSetIdx`, que sigue en la serie 1 durante la preparación). Una serie ya registrada no se marca como activa.
private fun isActive(row: ListSetRow, uiState: WorkoutUiState, currentExerciseId: String?): Boolean {
    if (row.completed != null && !row.completed.skipped) return false
    val step = uiState.activeStepKey
    return if (step != null) step == WorkoutStepRules.workingStepKey(row.exercise.id, row.setIndex, row.side)
    else row.exercise.id == currentExerciseId && row.setIndex == uiState.currentSetIdx
}

/** El filete de la superserie: 2 dp crema a la izquierda del bloque (`.v2-superset`) y 1 dp tenue por ejercicio. */
private fun Modifier.supersetRail(inner: Boolean): Modifier = drawBehind {
    drawLine(if (inner) Color(0x22FFFFFF) else ListSuperLine, Offset(0f, 0f), Offset(0f, size.height), (if (inner) 1 else 2).dp.toPx())
}

@Composable
private fun ListIntro(label: String, count: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = Body.copy(fontSize = 11.sp, letterSpacing = .7.sp), color = WizardColors.textFaint)
        Text(count, style = Body.copy(fontSize = 11.sp, letterSpacing = .7.sp), color = WizardColors.textFaint)
    }
}

@Composable
private fun ListRowWithEditor(
    row: ListSetRow,
    expanded: Boolean,
    isCurrent: Boolean,
    uiState: WorkoutUiState,
    viewModel: WorkoutViewModel,
    recordRequest: Int,
    onOpen: () -> Unit,
    onRegister: () -> Unit,
    onClose: () -> Unit,
    onEffort: () -> Unit = onOpen,
    onRecorded: () -> Unit = onClose,
    autoRecord: Boolean = false,
    onAutoRecordConsumed: () -> Unit = {},
    openPanel: String? = null,
    onPanelConsumed: () -> Unit = {},
    supersetColumns: Boolean = false,
    media: ListEditorMedia = ListEditorMedia(),
    onOpenTechnique: () -> Unit,
) {
    val displayedRow = liveListDisplayedRow(row, uiState)
    val settings by viewModel.settings.collectAsState()
    val activeTagIds = uiState.activeTagsByExercise[row.exercise.id].orEmpty()
    var quickKeyboardField by rememberSaveable(row.key, activeTagIds) { mutableStateOf<String?>(null) }
    val activeDraft = viewModel.getSetDraft(row.exercise.id, row.setIndex, row.side)
    val openTechnique = row.completed?.techniqueStatus == RecordedTechniqueStatus.OPEN
    val resolvedDisplayedLoadKg = if (displayedRow.completed == null) {
        viewModel.resolveDisplayedSetLoad(displayedRow.exercise, displayedRow.setIndex, displayedRow.side).weightKg
    } else null
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        SetListRow(displayedRow, uiState, active = expanded || isCurrent, onOpen = onOpen, onRegister = onRegister,
            onEffort = onEffort, supersetColumns = supersetColumns, draft = activeDraft,
            resolvedDisplayedLoadKg = resolvedDisplayedLoadKg,
            onEditWeight = { if (displayedRow.completed != null) onOpen() else quickKeyboardField = "weight" },
            onEditValue = { if (displayedRow.completed != null) onOpen() else quickKeyboardField = "value" })
        // El editor de la serie se despliega y se pliega animado (fundido + alto), no a saltos.
        val reducedMotion = wizardReducedMotion()
        AnimatedVisibility(visible = expanded, enter = liveEnter(reducedMotion), exit = liveExit(reducedMotion)) {
            if (openTechnique) {
                Text(
                    "Continuar técnica en Tarjetas",
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpenTechnique)
                        .padding(12.dp).testTag("live-list-open-technique-${row.key}"),
                    style = Body.copy(fontSize = 14.sp),
                    color = WizardColors.text,
                )
            } else androidx.compose.runtime.key(activeTagIds) {
                InlineSetEditor(displayedRow, uiState, viewModel, recordRequest, onRecorded, autoRecord, onAutoRecordConsumed, openPanel, onPanelConsumed, media)
            }
        }
        quickKeyboardField?.let { field ->
            val editingWeight = field == "weight"
            val unit = liveSetUnitMode(displayedRow.exercise, displayedRow.planned)
            val loadStepKey = exerciseLoadIncrementKey(displayedRow.exercise)
            val exerciseLoadStep = resolveExerciseLoadIncrementKg(
                exercise = displayedRow.exercise,
                settings = settings,
                set = displayedRow.planned,
            )
            val activeTagId = activeTagIds.firstOrNull()
            val canInheritAuthored = viewModel.canInheritAuthoredLoadForActiveTag(
                displayedRow.exercise,
                uiState.exerciseTags[displayedRow.exercise.id],
            )
            val suggestedWeightKg = uiState.loadSuggestions[displayedRow.key]?.suggestedWeight?.takeIf { it > 0.0 }
                ?: resolvedDisplayedLoadKg?.takeIf { it > 0.0 }
            val rowHistory = remember(
                displayedRow.exercise.id,
                displayedRow.setIndex,
                displayedRow.side,
                activeTagId,
                uiState.exerciseTags[displayedRow.exercise.id],
                uiState.userCreatedTags,
            ) {
                viewModel.getGhostForSet(
                    exerciseId = displayedRow.exercise.id,
                    setIdx = displayedRow.setIndex,
                    exerciseDbId = displayedRow.exercise.exerciseDbId ?: displayedRow.exercise.exerciseId,
                    activeTag = uiState.exerciseTags[displayedRow.exercise.id],
                    side = displayedRow.side,
                    activeTagId = activeTagId,
                )
            }
            val sessionPriorWeight = suggestedWeightKg
                ?: uiState.completedSets.entries.mapNotNull { (k, completed) ->
                    val parsed = parseCompletedSetKey(k) ?: return@mapNotNull null
                    if (parsed.exerciseId != displayedRow.exercise.id || parsed.setIdx >= displayedRow.setIndex) return@mapNotNull null
                    if (displayedRow.side != null && parsed.side != null && parsed.side != displayedRow.side) return@mapNotNull null
                    if (completed.isWarmup || completed.skipped || completed.weight <= 0.0) return@mapNotNull null
                    val matchesTag = if (activeTagId != null) {
                        completed.tagId == activeTagId || (completed.tagId.isNullOrBlank() && canInheritAuthored)
                    } else true
                    if (!matchesTag) return@mapNotNull null
                    parsed.setIdx to (completed.originalLoad ?: completed.weight)
                }.maxByOrNull { it.first }?.second
            val histPrevWeight = rowHistory?.let {
                com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(it) ?: it.weight
            }?.takeIf { it > 0.0 }
            val histPrevQty = rowHistory?.let {
                completedLiveQuantity(it, unit)?.toLiveNumberString()
            }?.takeIf { it.isNotBlank() }
            val resolvedInitialWeight = initialWeight(displayedRow, suggestedWeightKg, canInheritAuthored).ifBlank {
                sessionPriorWeight?.let {
                    listNumber(com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, exerciseLoadStep))
                }.orEmpty()
            }
            val currentWeight = activeDraft?.weightText?.takeIf { displayedRow.completed == null && it.isNotBlank() }
                ?: resolvedInitialWeight
            val currentValue = activeDraft?.valueText?.takeIf { displayedRow.completed == null && it.isNotBlank() }
                ?: initialValue(displayedRow)
            val qtyLabel = if (unit == UnitModeV2.REPS) "REPS" else unitLabel(unit).uppercase()
            val keyboardFields = listOf(
                WorkoutKeyboardField(
                    label = "KG",
                    title = "Carga · kg",
                    initialValue = currentWeight,
                    allowDecimal = true,
                    kind = LiveInputFieldKind.WEIGHT,
                    previousValue = histPrevWeight?.let(::listNumber),
                    stepDelta = exerciseLoadStep,
                ),
                WorkoutKeyboardField(
                    label = qtyLabel,
                    title = "Cantidad realizada · ${unitLabel(unit)}",
                    initialValue = currentValue,
                    allowDecimal = unit != UnitModeV2.REPS,
                    allowColon = unit == UnitModeV2.TIME,
                    kind = if (unit == UnitModeV2.TIME) LiveInputFieldKind.TIME_MM_SS
                           else if (unit == UnitModeV2.REPS) LiveInputFieldKind.REPS
                           else LiveInputFieldKind.QUANTITY,
                    previousValue = histPrevQty,
                ),
            )
            WorkoutNumericKeyboardDialog(
                title = if (editingWeight) "Carga · kg" else "Cantidad realizada · ${unitLabel(unit)}",
                initialValue = if (editingWeight) currentWeight else currentValue,
                allowDecimal = if (editingWeight) true else unit != UnitModeV2.REPS,
                allowColon = !editingWeight && unit == UnitModeV2.TIME,
                fields = keyboardFields,
                initialFieldIndex = if (editingWeight) 0 else 1,
                showFieldTabs = true,
                initialMode = uiState.preferredInputDockMode,
                allowCustomLoadStep = true,
                loadStepKg = exerciseLoadStep,
                onLoadStepKgChange = { step ->
                    viewModel.setExerciseLoadIncrementKg(loadStepKey, step)
                },
                onModeChange = { dockMode ->
                    viewModel.setPreferredLiveInputDockMode(dockMode)
                },
                onApplyFields = { values ->
                    if (viewModel.uiState.value.activeTagsByExercise[row.exercise.id].orEmpty() != activeTagIds) {
                        quickKeyboardField = null
                        return@WorkoutNumericKeyboardDialog
                    }
                    val nextWeight = values.getOrElse(0) { currentWeight }
                    val nextValue = values.getOrElse(1) { currentValue }
                    val currentRowMode = displayedRow.completed?.loadMode ?: resolvePersistedLoadModeForSet(
                        exerciseId = displayedRow.exercise.id,
                        setIdx = displayedRow.setIndex,
                        tagId = uiState.exerciseTags[displayedRow.exercise.id],
                        persistedLoadModeBySet = uiState.persistedLoadModeBySet,
                        persistedLoadModeByExercise = uiState.persistedLoadModeByExercise,
                    ) ?: displayedRow.planned.loadModeV2 ?: inferDefaultLoadModeFromCatalog(displayedRow.exercise)
                    val nextLoadMode = loadModeAfterEnteredWeight(currentRowMode, nextWeight)
                    if (nextLoadMode != currentRowMode) {
                        viewModel.persistLoadModeForSet(displayedRow.exercise.id, displayedRow.setIndex, nextLoadMode)
                    }
                    val base = viewModel.getSetDraft(displayedRow.exercise.id, displayedRow.setIndex, displayedRow.side) ?: WorkoutSetDraft()
                    viewModel.updateSetDraftFromExercise(
                        displayedRow.exercise,
                        displayedRow.setIndex,
                        displayedRow.side,
                        base.copy(
                            weightText = nextWeight,
                            valueText = nextValue,
                            loadMode = nextLoadMode,
                            weightManuallyFixed = nextWeight != currentWeight || base.weightManuallyFixed == true,
                            isDirty = true,
                        ),
                    )
                    quickKeyboardField = null
                },
                onDismiss = { quickKeyboardField = null },
                onApply = { staged ->
                    if (viewModel.uiState.value.activeTagsByExercise[row.exercise.id].orEmpty() != activeTagIds) {
                        quickKeyboardField = null
                        return@WorkoutNumericKeyboardDialog
                    }
                    val currentRowMode = displayedRow.completed?.loadMode ?: resolvePersistedLoadModeForSet(
                        exerciseId = displayedRow.exercise.id,
                        setIdx = displayedRow.setIndex,
                        tagId = uiState.exerciseTags[displayedRow.exercise.id],
                        persistedLoadModeBySet = uiState.persistedLoadModeBySet,
                        persistedLoadModeByExercise = uiState.persistedLoadModeByExercise,
                    ) ?: displayedRow.planned.loadModeV2 ?: inferDefaultLoadModeFromCatalog(displayedRow.exercise)
                    val nextLoadMode = if (editingWeight) loadModeAfterEnteredWeight(currentRowMode, staged) else currentRowMode
                    if (nextLoadMode != currentRowMode) {
                        viewModel.persistLoadModeForSet(displayedRow.exercise.id, displayedRow.setIndex, nextLoadMode)
                    }
                    val base = viewModel.getSetDraft(displayedRow.exercise.id, displayedRow.setIndex, displayedRow.side) ?: WorkoutSetDraft()
                    val update = if (editingWeight) {
                        base.copy(weightText = staged, loadMode = nextLoadMode, weightManuallyFixed = true, isDirty = true)
                    } else {
                        base.copy(valueText = staged, isDirty = true)
                    }
                    viewModel.updateSetDraftFromExercise(displayedRow.exercise, displayedRow.setIndex, displayedRow.side,
                        update.copy(isDirty = true))
                    quickKeyboardField = null
                },
            )
        }
    }
}

/**
 * La lista muestra el mismo resultado APRE que la tarjeta una vez registrada
 * S3. El registro y su estado vienen del ViewModel persistido, de modo que la
 * propuesta reaparece al cambiar de vista o reanudar la sesión; la aplicación
 * sigue pasando por la misma validación idempotente del ViewModel.
 */
@Composable
private fun LiveListApreStrip(
    row: ListSetRow,
    uiState: WorkoutUiState,
    viewModel: WorkoutViewModel,
    isEditing: Boolean,
    isCollapsed: Boolean,
    onCollapse: () -> Unit,
    onToggleCollapse: () -> Unit,
    onContinue: () -> Unit,
    onEdit: () -> Unit,
) {
    if (isEditing) return
    val completed = row.completed ?: return
    if (completed.performedPurpose() != SetPurpose.AMRAP) return
    val record = viewModel.calibrationForSet(completed)
        ?.takeIf { it.apre != null && it.status != CalibrationStatus.SUPERSEDED }
    if (record == null && completed.apreXrm == null) return

    val busy = uiState.calibrationActionId != null || uiState.recordingSetKey != null
    val program = viewModel.amrapProgramPreview(row.exercise, row.setIndex, completed)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF151515))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .testTag("live-list-apre-proposal-${row.key}"),
    ) {
        if (record == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleCollapse() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val msg = program.message.ifBlank {
                    "APRE ${completed.apreXrm}RM · ${completed.reps} reps × ${listNumber(completed.weight)} kg"
                }
                Text(
                    text = if (isCollapsed) "APRE · S4 completada" else "APRE · $msg",
                    style = Body.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    color = WizardColors.textMuted,
                    maxLines = if (isCollapsed) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (isCollapsed) KpknLineIcons.ChevronDown else KpknLineIcons.ChevronUp,
                    contentDescription = null,
                    tint = WizardColors.textFaint,
                    modifier = Modifier.size(14.dp).padding(start = 6.dp),
                )
            }
            return@Column
        }

        val d = record.decision
        val apreContract = validateApreApplicationContract(uiState, row.exercise, record)
        val proposalKg = record.apre?.set4LoadKg ?: d.capacityKg
        val isHoldProposal = proposalKg != null && kotlin.math.abs(proposalKg - completed.weight) <= 0.05
        val isResolved = record.status != CalibrationStatus.PROPOSED
        val resolvedWeightKg = if (record.status == CalibrationStatus.APPLIED && proposalKg != null) proposalKg else completed.weight
        val resolutionText = when (record.status) {
            CalibrationStatus.APPLIED -> if (record.appliedSetIds.isEmpty()) "APRE · S4 se conserva" else "APRE · carga de S4 aplicada"
            CalibrationStatus.KEPT -> "Conservaste las cargas del plan"
            CalibrationStatus.REVERTED -> "Revertida · cargas pendientes restauradas"
            else -> ""
        }

        if (isResolved && isCollapsed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${listNumber(resolvedWeightKg)} kg",
                    style = Body.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = if (record.status == CalibrationStatus.APPLIED) Color(0xFF5CE1B8) else WizardColors.text,
                    modifier = Modifier.testTag("apre-set4-result"),
                )
                Text(
                    text = resolutionText.ifBlank { "APRE · S4" },
                    style = Body.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    color = if (record.status == CalibrationStatus.APPLIED) Color(0xFF5CE1B8) else WizardColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("calibration-resolution")
                        .clickable { onToggleCollapse() },
                )
                if (record.status == CalibrationStatus.APPLIED) {
                    com.example.kpkn.ui.design.KpknTextAction(
                        text = "Deshacer",
                        onClick = { viewModel.resolveCalibrationDecision(record.id, CalibrationStatus.REVERTED) },
                    )
                }
                Icon(
                    KpknLineIcons.ChevronDown,
                    contentDescription = "Expandir APRE",
                    tint = WizardColors.textFaint,
                    modifier = Modifier.size(16.dp).clickable { onToggleCollapse() },
                )
            }
            return@Column
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                val effortLabel = completed.rir?.let { " · RIR $it" }
                    ?: completed.rpe?.let { " · RPE ${listNumber(it)}" }
                    ?: if (completed.isFailure || completed.actualIntensityMode == IntensityMode.FAILURE) " · Fallo" else ""
                Text(
                    text = "APRE · S3: ${completed.reps} reps × ${listNumber(completed.weight)} kg$effortLabel",
                    style = Body.copy(fontSize = 11.sp),
                    color = WizardColors.textFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                com.example.kpkn.ui.design.KpknTextAction(text = "Corregir", onClick = onEdit)
                if (isResolved) {
                    Icon(
                        KpknLineIcons.ChevronUp,
                        contentDescription = "Plegar APRE",
                        tint = WizardColors.textFaint,
                        modifier = Modifier.padding(start = 4.dp).size(16.dp).clickable { onCollapse() },
                    )
                }
            }
            if (record.status == CalibrationStatus.PROPOSED) {
                if (!apreContract.canApply) {
                    Text(
                        text = apreContract.reviewReason ?: "Revisa las cargas de APRE antes de aplicar S4.",
                        style = Body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        color = Color(0xFFFFB5AD),
                        modifier = Modifier.testTag("calibration-resolution"),
                    )
                    KpknPrimaryPill(
                        text = "Revisar APRE",
                        onClick = onEdit,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().testTag("calibration-review"),
                    )
                } else if (d.type == CalibrationDecisionType.NOT_APPLIED || isHoldProposal || proposalKg == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "Mantener para S4:",
                            style = Body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                            color = WizardColors.text,
                        )
                        Text(
                            text = "${listNumber(proposalKg ?: completed.weight)} kg",
                            style = Body.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            color = WizardColors.text,
                            modifier = Modifier.testTag("apre-set4-result"),
                        )
                    }
                    KpknPrimaryPill(
                        text = "Continuar a S4 · ${listNumber(completed.weight)} kg",
                        onClick = {
                            viewModel.resolveCalibrationDecision(
                                record.id,
                                if (isHoldProposal) CalibrationStatus.APPLIED else CalibrationStatus.KEPT,
                            )
                            onContinue()
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().testTag("calibration-continue"),
                    )
                } else {
                    val delta = proposalKg - completed.weight
                    val sign = if (delta >= 0.0) "+" else ""
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "S4 propuesta:",
                            style = Body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                            color = if (delta > 0.0) Color(0xFF5CE1B8) else WizardColors.text,
                        )
                        Text(
                            text = "${listNumber(proposalKg)} kg",
                            style = Body.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            color = if (delta > 0.0) Color(0xFF5CE1B8) else WizardColors.text,
                            modifier = Modifier.testTag("apre-set4-result"),
                        )
                        Text(
                            text = "($sign${listNumber(delta)} kg)",
                            style = Body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                            color = if (delta > 0.0) Color(0xFF5CE1B8) else WizardColors.textMuted,
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KpknSecondaryPill(
                            text = "Mantener ${listNumber(completed.weight)} kg",
                            onClick = {
                                viewModel.resolveCalibrationDecision(record.id, CalibrationStatus.KEPT)
                                onContinue()
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).testTag("calibration-keep"),
                        )
                        KpknPrimaryPill(
                            text = "Aplicar ${listNumber(proposalKg)} kg",
                            onClick = {
                                viewModel.resolveCalibrationDecision(record.id, CalibrationStatus.APPLIED)
                                onContinue()
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).testTag("calibration-apply"),
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${listNumber(resolvedWeightKg)} kg",
                        style = Body.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = WizardColors.text,
                        modifier = Modifier.testTag("apre-set4-result"),
                    )
                    Text(
                        text = resolutionText,
                        style = Body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        color = WizardColors.textMuted,
                        modifier = Modifier.testTag("calibration-resolution"),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (record.status == CalibrationStatus.APPLIED) {
                        KpknSecondaryPill(
                            text = "Revertir",
                            onClick = { viewModel.resolveCalibrationDecision(record.id, CalibrationStatus.REVERTED) },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).testTag("calibration-revert"),
                        )
                    }
                    KpknPrimaryPill(
                        text = "Continuar a S4",
                        onClick = onContinue,
                        enabled = !busy,
                        modifier = Modifier.weight(1f).testTag("calibration-continue"),
                    )
                }
            }
        }
    }
}

internal fun buildSections(exercises: List<Exercise>, canonicalSteps: List<WorkoutStep>? = null): List<ListSection> {
    val canonicalGroups = canonicalSteps?.mapNotNull { step ->
        step.supersetGroupId?.let { step.exerciseId to it }
    }?.toMap()
    val canonicalOrder = canonicalSteps?.map { it.exerciseId }?.distinct()?.withIndex()?.associate { it.value to it.index }
    fun groupFor(exercise: Exercise) = if (canonicalGroups == null) exercise.supersetGroupRefOrLegacyId()
        else canonicalGroups[exercise.id]
    val out = mutableListOf<ListSection>()
    val visited = mutableSetOf<String>()
    exercises.forEachIndexed { index, exercise ->
        if (!visited.add(exercise.id)) return@forEachIndexed
        val groupId = groupFor(exercise)
        if (groupId.isNullOrBlank()) {
            out += ListSection.Single(exercise, index)
        } else {
            val members = exercises.withIndex()
                .filter { groupFor(it.value) == groupId }
                .sortedBy { canonicalOrder?.get(it.value.id) ?: it.index }
                .map { it.value to it.index }
            members.forEach { visited += it.first.id }
            out += ListSection.Superset(groupId, members)
        }
    }
    return out
}

internal fun rowsFor(exercise: Exercise, order: Int, completedSets: Map<String, CompletedSet>, omittedSetKeys: Set<String> = emptySet()): List<ListSetRow> =
    exercise.sets.flatMapIndexed { setIndex, set ->
        if (set.isEmptySlot || WorkoutStepRules.isSetOmitted(exercise.id, setIndex, omittedSetKeys)) emptyList()
        else rowsForSet(exercise, order, setIndex, set, completedSets, "${setIndex + 1}")
    }

internal fun rowsForSet(
    exercise: Exercise,
    order: Int,
    setIndex: Int,
    set: ExerciseSet,
    completedSets: Map<String, CompletedSet>,
    label: String,
): List<ListSetRow> {
    val sides: List<String?> = if (exercise.isEffectivelyUnilateral()) WorkoutStepRules.workingSidesForSet(exercise, setIndex) else listOf(null)
    return sides.map { side ->
        val key = workoutSetKey(exercise.id, setIndex, side)
        val suffix = sideLabel(side)
        ListSetRow(
            exercise = exercise,
            exerciseOrder = order,
            setIndex = setIndex,
            side = side,
            key = key,
            label = if (suffix == null) label else "$label $suffix",
            planned = set,
            completed = completedSets[key],
        )
    }
}

internal data class LiveListApreSetPresentation(
    val xrmReps: Int,
    val ordinal: Int,
    val role: String,
)

/** El rol sale del marcador por ID, nunca de la posición visual de una AMRAP. */
internal fun liveListApreSetPresentation(exercise: Exercise, setId: String): LiveListApreSetPresentation? {
    val block = resolveLiveApreBlock(exercise) ?: return null
    val ordinal = block.setIds.indexOf(setId).takeIf { it >= 0 }?.plus(1) ?: return null
    val role = when (ordinal) {
        1 -> "BASE"
        2 -> "BASE"
        3 -> "AMRAP → S4"
        4 -> "XRM FUTURO"
        else -> return null
    }
    return LiveListApreSetPresentation(block.variant.xrmReps, ordinal, role)
}

internal fun liveListApreSetLabel(row: ListSetRow): String? {
    val marker = row.exercise.apreBlock ?: return null
    val presentation = liveListApreSetPresentation(row.exercise, row.planned.id)
    if (presentation == null) {
        return "APRE · revisar".takeIf { row.planned.id in marker.setIds }
    }
    return "APRE ${presentation.xrmReps} · S${presentation.ordinal} ${presentation.role}"
}

/** Refleja en la fila y en su editor la asignación APRE S4 ya aplicada al borrador vivo. */
internal fun liveListDisplayedRow(row: ListSetRow, uiState: WorkoutUiState): ListSetRow {
    if (row.completed != null || liveListApreSetPresentation(row.exercise, row.planned.id)?.ordinal != 4) return row
    val appliedLoad = calibrationLoadForSet(uiState, row.exercise, row.setIndex, row.side)
        ?.takeIf { it.calibrated }?.weight ?: return row
    return row.copy(planned = row.planned.copy(weight = appliedLoad))
}

/**
 * Cabecera del ejercicio, la jerarquía principal de la Lista (pedido del usuario, 29-oct): el nombre en Syne 17 (más grande que el
 * resto, sin exagerar), el avance de movilidad, aproximaciones y series debajo, la marca de terminado, el pliegue y ⋯ con sus opciones.
 */
@Composable
private fun ExerciseListHeader(
    exercise: Exercise,
    summary: String,
    tagLabel: String,
    collapsed: Boolean,
    done: Boolean,
    onToggleCollapse: () -> Unit,
    onOpenTags: () -> Unit,
    onOptions: () -> Unit,
) {
    val reduced = wizardReducedMotion()
    val chevron by androidx.compose.animation.core.animateFloatAsState(if (collapsed) 0f else 180f,
        com.example.kpkn.screens.workout.components.liveSpec(reduced, 260), label = "live-list-chevron")
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp)
            .clickable(role = Role.Button, onClick = onToggleCollapse)
            .semantics { contentDescription = "${displayWorkoutExerciseName(exercise)}, ${if (collapsed) "plegado" else "desplegado"}" }
            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 8.dp)
            .testTag("live-list-exercise-${exercise.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = displayWorkoutExerciseName(exercise),
                style = TextStyle(fontFamily = WizardFonts.display, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp),
                color = if (done) WizardColors.textMuted else WizardColors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(summary, Modifier.padding(top = 3.dp), style = Body.copy(fontSize = 12.sp), color = WizardColors.textFaint, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Box(
                Modifier.padding(top = 2.dp)
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(role = Role.Button, onClick = onOpenTags)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("live-list-active-tag-${exercise.id}"),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    "Etiqueta · $tagLabel  ⌄",
                    style = Body.copy(fontSize = 11.sp),
                    color = WizardColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (done) {
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(11.dp)).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) {
                Icon(KpknLineIcons.Check, "Ejercicio terminado", Modifier.size(12.dp), tint = WizardColors.text)
            }
        }
        Icon(KpknLineIcons.ChevronDown, null, Modifier.size(16.dp).graphicsLayer { rotationZ = chevron }, tint = WizardColors.textMuted)
        ListIconButton(KpknLineIcons.More, "Opciones de ${displayWorkoutExerciseName(exercise)}", onOptions, width = 40.dp, size = 18.dp)
    }
}

@Composable
private fun ListIconButton(icon: ImageVector, description: String, onClick: () -> Unit, width: Dp = 44.dp, size: Dp = 16.dp) {
    Box(Modifier.width(width).height(44.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size), tint = WizardColors.textMuted)
    }
}

/** `.v2-super-head` + `.v2-super-plan`: «SUPERSERIE A», los nombres en Syne 18, el ajuste y el plan de rondas y descansos. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun SupersetHeader(members: List<Exercise>, letter: String, onSettings: () -> Unit) {
    val rounds = members.maxOfOrNull { it.sets.indexOfLast { set -> !set.isEmptySlot } + 1 } ?: 0
    val between = members.firstNotNullOfOrNull { it.supersetRestBetween ?: it.restTime }
    val after = members.firstNotNullOfOrNull { it.supersetRestAfter }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).supersetRail(inner = false).padding(start = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SUPERSERIE $letter", style = Body.copy(fontSize = 11.sp, letterSpacing = 1.2.sp), color = WizardColors.textFaint)
                Text(members.joinToString(" + ", transform = ::displayWorkoutExerciseName), Modifier.padding(top = 8.dp),
                    style = TextStyle(fontFamily = WizardFonts.display, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 25.sp),
                    color = WizardColors.text)
            }
            ListIconButton(KpknLineIcons.Sliders, "Configurar superserie", onSettings)
        }
        FlowRow(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOfNotNull("$rounds rondas", between?.let { "Entre ejercicios · $it s" }, after?.let { "Tras ronda · ${KpknClock.format(it)}" })
                .forEach { Text(it, style = Body.copy(fontSize = 11.sp), color = WizardColors.textFaint) }
        }
    }
}

private object KpknClock {
    fun format(seconds: Int): String = "%d:%02d".format(Locale.US, seconds / 60, seconds % 60)
}

@Composable
private fun RoundLabel(round: Int, groupId: String) {
    Row(
        modifier = Modifier.fillMaxWidth().supersetRail(inner = false).padding(start = 15.dp, top = 8.dp, bottom = 10.dp)
            .testTag("live-list-round-$groupId-$round"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("RONDA ${round + 1}", style = Body.copy(fontSize = 11.sp, letterSpacing = .8.sp), color = WizardColors.textMuted)
        Box(Modifier.weight(1f).height(1.dp).background(Color(0x16FFFFFF)))
    }
}

@Composable
private fun SupersetMemberName(badge: String, name: String, first: Boolean) {
    Row(Modifier.fillMaxWidth().supersetRail(inner = false).padding(start = 13.dp).supersetRail(inner = true)
        .padding(start = 10.dp, top = if (first) 0.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(badge, Modifier.clip(RoundedCornerShape(5.dp)).background(Color(0x10FFFFFF)).padding(4.dp),
            style = Body.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), color = WizardColors.text)
        Text(name, style = Body.copy(fontSize = 13.sp), color = WizardColors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * El descanso de aproximación o de movilidad desplegado dentro de la lista: «AHORA · Descanso» con «Minimizar», la tarjeta del descanso y
 * «Terminar descanso». Minimizado, queda como una fila compacta ([LiveListRestBar]) que se vuelve a desplegar.
 */
@Composable
private fun ListWarmupRest(
    remainingSeconds: Int,
    totalSeconds: Int,
    kicker: String,
    next: Pair<String, String>?,
    onEnd: () -> Unit,
    onMinimize: () -> Unit,
    isPaused: Boolean = false,
    onAdjust: (Int) -> Unit = {},
    onTogglePause: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("live-list-warmup-rest")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("AHORA", Modifier.width(52.dp), style = Body.copy(fontSize = 11.sp, letterSpacing = .8.sp), color = WizardColors.textFaint)
            Text("Descanso", Modifier.weight(1f), style = Body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = WizardColors.text)
            Row(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(11.dp)).clickable(role = Role.Button, onClick = onMinimize)
                    .padding(horizontal = 10.dp).testTag("live-list-rest-minimize"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text("Minimizar", style = Body.copy(fontSize = 12.sp), color = WizardColors.textMuted)
                Icon(KpknLineIcons.ChevronUp, null, Modifier.size(14.dp), tint = WizardColors.textMuted)
            }
        }
        Box(Modifier.fillMaxWidth().height(394.dp)) {
            com.example.kpkn.screens.workout.components.RestRef02Card(
                compact = true,
                footer = {
                    com.example.kpkn.screens.workout.components.RestRef02Button("Terminar descanso", onEnd, primary = true,
                        modifier = Modifier.fillMaxWidth(), tag = "live-list-rest-end")
                },
            ) {
                RestRef02CardClockPanel(
                    compact = true,
                    kicker = kicker,
                    remainingSeconds = remainingSeconds,
                    progress = (1f - remainingSeconds.toFloat() / totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f),
                    isPaused = isPaused,
                    animationsOn = true,
                    onExpand = null,
                    // El descanso de aproximación y movilidad se ajusta igual que el de las series (pedido del usuario del 29-oct).
                    onDecrease = { onAdjust(-15) },
                    onTogglePause = onTogglePause,
                    onIncrease = { onAdjust(15) },
                    nextTitle = next?.first,
                    nextDose = next?.second,
                    suggestion = null,
                    onOpenSuggestion = null,
                )
            }
        }
    }
}

private fun mobilityVolume(mobility: MobilitySeries): String =
    mobility.reps?.let { "${mobility.sets} × $it reps" }
        ?: mobility.durationSeconds?.let { "${mobility.sets} × $it s" }
        ?: if (mobility.sets == 1) "1 serie" else "${mobility.sets} series"

private fun mobilityDone(uiState: WorkoutUiState, exerciseId: String, mobilityId: String, sets: Int): Boolean =
    exerciseId in uiState.mobilityCompletedExerciseIds ||
        (0 until sets.coerceAtLeast(1)).all { index ->
            WorkoutStepRules.mobilityStepKey(exerciseId, mobilityId, index) in uiState.mobilityCompletedExerciseIds
        }

private fun warmupDone(uiState: WorkoutUiState, exerciseId: String, warmupId: String): Boolean {
    val key = WorkoutStepRules.warmupStepKey(exerciseId, warmupId)
    return key in uiState.warmupCompletedExerciseIds || exerciseId in uiState.warmupCompletedExerciseIds
}

/**
 * `.set-row` (rejilla 25 · tipo · cifra · esfuerzo · registro): la activa con fondo tenue, filete en tinta a la izquierda y el texto en
 * tinta; las omitidas, atenuadas. El cuadro ✓ registra la serie (o, ya registrada, abre sus opciones con el ajuste).
 */
@Composable
private fun SetListRow(
    row: ListSetRow,
    uiState: WorkoutUiState,
    active: Boolean,
    onOpen: () -> Unit,
    onRegister: () -> Unit,
    onEffort: () -> Unit = onOpen,
    supersetColumns: Boolean = false,
    draft: WorkoutSetDraft? = null,
    resolvedDisplayedLoadKg: Double? = null,
    onEditWeight: () -> Unit = {},
    onEditValue: () -> Unit = {},
) {
    val done = row.completed != null && !row.completed.skipped
    val apreLabel = liveListApreSetLabel(row)
    // Columnas del prototipo: 25 · tipo · 91 · 47 · 24 (en superserie, 18 · tipo · 87 · 43 · 30).
    val indexWidth = if (supersetColumns) 18.dp else 25.dp
    val valueWidth = if (supersetColumns) 87.dp else 91.dp
    val effortWidth = if (supersetColumns) 43.dp else 47.dp
    val registerWidth = if (supersetColumns) 30.dp else 24.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Destino del vuelo de la capa de voz: destella la fila entera (los dos lados de una unilateral comparten la clave de la serie).
            .voiceFlightTarget(voiceRowTargetKey(row.exercise.id, row.setIndex), VoiceTargetStyle.ROW)
            .heightIn(min = 44.dp)
            .alpha(if (row.completed?.skipped == true) .42f else 1f)
            .drawBehind {
                // `.set-row.active`: el fondo sobresale 5 a cada lado (margin −5 / padding 5) y la barra en tinta va en su borde.
                val bleed = 5.dp.toPx()
                if (active) drawRect(ListActiveFill, Offset(-bleed, 0f), androidx.compose.ui.geometry.Size(size.width + bleed * 2, size.height))
                drawLine(if (active) Color(0x14FFFFFF) else ListRowLine, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                // La barra va dentro del borde: fuera de él la recorta el contenedor de la fila y no se ve en el teléfono.
                if (active) drawLine(WizardColors.text, Offset(1.dp.toPx(), 10.dp.toPx()),
                    Offset(1.dp.toPx(), size.height - 10.dp.toPx()), 2.dp.toPx())
            }
            .clickable(onClick = onOpen)
            .semantics { contentDescription = "Serie ${row.label} de ${row.exercise.name}, ${apreLabel ?: rowType(row.planned)}" }
            .padding(top = 3.dp, bottom = 3.dp)
            .testTag("live-list-row-${row.key}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val laggingMatch = row.side != null &&
            uiState.unilateralImbalance?.exerciseId == row.exercise.id &&
            uiState.unilateralImbalance.laggingSide.sideKey == row.side
        Row(
            modifier = Modifier.width(indexWidth),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(row.label, style = Body.copy(fontSize = 12.sp), color = WizardColors.textFaint, textAlign = TextAlign.Center)
            if (laggingMatch) {
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = uiState.unilateralImbalance?.sideSymbolTooltip,
                    tint = Color(0xFFF49A6E),
                    modifier = Modifier.size(10.dp).testTag("live-list-imbalance-badge-${row.key}"),
                )
            }
        }
        Text(apreLabel ?: rowType(row.planned), Modifier.weight(1f), style = Body.copy(fontSize = 12.sp),
            color = if (active) WizardColors.text else WizardColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // La cifra siempre con su unidad («100 kg × 8») y coma decimal; la columna crece o se divide en 2 líneas si hay muchos dígitos.
        BoxWithConstraints(Modifier.widthIn(min = valueWidth, max = 180.dp)) {
            val density = LocalDensity.current
            val activeTagId = uiState.activeTagsByExercise[row.exercise.id]?.firstOrNull()
            val effectiveRowLoadMode = row.completed?.loadMode
                ?: draft?.loadMode
                ?: resolvePersistedLoadModeForSet(
                    exerciseId = row.exercise.id,
                    setIdx = row.setIndex,
                    tagId = activeTagId ?: uiState.exerciseTags[row.exercise.id],
                    persistedLoadModeBySet = uiState.persistedLoadModeBySet,
                    persistedLoadModeByExercise = uiState.persistedLoadModeByExercise,
                )
                ?: row.planned.loadModeV2
                ?: inferDefaultLoadModeFromCatalog(row.exercise)
            val isBodyweight = effectiveRowLoadMode == com.example.kpkn.data.models.LoadModeV2.BODYWEIGHT &&
                (row.completed?.weight ?: 0.0) <= 0.0 && (draft?.weightText?.toDoubleOrNull() ?: 0.0) <= 0.0
            val displayedRow = liveListDisplayedRow(row, uiState)
            val resolvedDisplayLoad = if (row.completed == null && !isBodyweight) {
                resolvedDisplayedLoadKg
            } else null
            val shownLoad = if (isBodyweight) {
                "Peso corporal"
            } else if (row.completed == null) draft?.takeIf { it.weightManuallyFixed == true }?.weightText?.takeIf { it.isNotBlank() }
                ?: displayedRow.takeIf { it.planned !== row.planned }?.planned?.weight?.takeIf { it > 0.0 }?.let(::listNumber)
                ?: resolvedDisplayLoad?.takeIf { it > 0.0 }?.let(::listNumber)
                ?: draft?.weightText?.takeIf { it.isNotBlank() }
                ?: null
            else (com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(row.completed) ?: row.completed.weight)
                ?.takeIf { it > 0.0 }?.let(::listNumber)
            val quantity = listRowQuantity(row)
            val shownQuantity = if (row.completed == null) draft?.valueText?.takeIf { it.isNotBlank() } ?: quantity.first else quantity.first
            val shownUnit = quantity.second
            val totalChars = (shownLoad?.length ?: 1) + shownQuantity.length + (shownUnit?.length ?: 0)
            val twoLines = maxWidth < 130.dp || density.fontScale >= 1.30f || totalChars > 7
            val valueStyle = TextStyle(
                fontFamily = WizardFonts.body,
                fontWeight = FontWeight.Bold,
                fontSize = if (totalChars > 9) 14.sp else 15.sp,
                lineHeight = 18.sp,
                fontFeatureSettings = "'tnum' 1, 'lnum' 1",
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            )
            @Composable fun LoadValue(modifier: Modifier = Modifier) {
                Text(shownLoad ?: "—", modifier.testTag("live-list-set-load-${row.key}")
                    .clickable(role = Role.Button, onClick = onEditWeight)
                    .semantics { contentDescription = "Editar carga de ${row.exercise.name}" },
                    style = valueStyle, color = if (done) WizardColors.textMuted else WizardColors.text, maxLines = 1, softWrap = false)
            }
            @Composable fun QuantityValue(modifier: Modifier = Modifier) {
                Row(modifier.clickable(role = Role.Button, onClick = onEditValue)
                    .semantics { contentDescription = "Editar ${if (shownUnit == null) "repeticiones" else shownUnit} de ${row.exercise.name}" },
                    verticalAlignment = Alignment.Bottom) {
                    Text(shownQuantity, Modifier.alignByBaseline().testTag("live-list-set-value-${row.key}"),
                        style = valueStyle, color = if (done) WizardColors.textMuted else WizardColors.text,
                        maxLines = 1, softWrap = false)
                    shownUnit?.let {
                        Text(
                            " $it",
                            Modifier.alignByBaseline(),
                            style = Body.copy(
                                fontSize = 10.sp,
                                fontFeatureSettings = "'tnum' 1, 'lnum' 1",
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                            color = WizardColors.textFaint,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            Column(Modifier.widthIn(min = valueWidth), horizontalAlignment = Alignment.CenterHorizontally) {
                if (twoLines) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        LoadValue()
                        QuantityValue()
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                        LoadValue(Modifier.alignByBaseline())
                        Text(
                            text = if (isBodyweight) " × " else " kg × ",
                            modifier = Modifier.alignByBaseline(),
                            style = Body.copy(
                                fontSize = 11.sp,
                                fontFeatureSettings = "'tnum' 1, 'lnum' 1",
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                            color = WizardColors.textFaint,
                            maxLines = 1,
                        )
                        QuantityValue(Modifier.alignByBaseline())
                    }
                }
                // Pulido v1 (15): una sola línea bajo la cifra, con el ROM registrado en la serie («+ 2 parciales · ROM 80 %»), como en el historial.
                listOfNotNull(
                    row.completed?.partialReps?.takeIf { it > 0 }?.let { "+ $it parciales" },
                    row.completed?.rom?.let { liveSetRomLabel(it) },
                    liveListApreSetPresentation(row.exercise, row.planned.id)
                        ?.takeIf { it.ordinal == 4 }
                        ?.let { row.completed?.apreXrm?.reference?.capturedLoadKg }
                        ?.takeIf { it.isFinite() && it > 0.0 }
                        ?.let { "XRM futuro · ${listNumber(it)} kg" },
                ).takeIf { it.isNotEmpty() }?.let { parts ->
                    Text(parts.joinToString(" · "), Modifier.padding(top = 3.dp), style = Body.copy(fontSize = 11.sp),
                        color = WizardColors.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
        // `row-effort` es un botón: abre «Esfuerzo realizado» de esa serie.
        Text(performedEffort(row.completed), Modifier.width(effortWidth).heightIn(min = 36.dp).clickable(role = Role.Button, onClick = onEffort)
            .wrapContentHeight(Alignment.CenterVertically).testTag("live-list-row-effort-${row.key}"),
            style = Body.copy(fontSize = 12.sp), color = WizardColors.textFaint, textAlign = TextAlign.End)
        Box(
            Modifier.width(registerWidth).heightIn(min = 40.dp).clickable(role = Role.Button, onClick = onRegister)
                .semantics { contentDescription = if (done) "Editar serie ${row.label} de ${row.exercise.name}" else "Registrar serie ${row.label} de ${row.exercise.name}" }
                .testTag("live-list-row-register-${row.key}"),
            contentAlignment = Alignment.Center,
        ) {
            // Con el registro en cada serie, todas las efectivas llevan su botón: ✓ (también omitidas o con incidencia) o el ajuste si ya está.
            when {
                done && row.completed?.isFailedSet != true -> Icon(KpknLineIcons.Sliders, null, Modifier.size(13.dp), tint = ListDone)
                else -> Box(Modifier.clip(RoundedCornerShape(9.dp)).background(Color(0xFF1A1A1A)).border(1.dp, Color(0x25FFFFFF), RoundedCornerShape(9.dp))
                    .padding(5.dp)) { Icon(KpknLineIcons.Check, null, Modifier.size(14.dp), tint = WizardColors.text) }
            }
        }
    }
}

/**
 * `.inline-editor` del prototipo: la carga en Syne con −/+, la cantidad a la derecha, la referencia y «Parciales / ayuda», el esfuerzo
 * en una fila (RIR 4…0 o RPE 6…10, Fallo y «…» con la escala completa), el estado y «Registrar serie N» a todo el ancho.
 */
@Composable
private fun InlineSetEditor(
    row: ListSetRow,
    uiState: WorkoutUiState,
    viewModel: WorkoutViewModel,
    recordRequest: Int,
    onClose: () -> Unit,
    autoRecord: Boolean = false,
    onAutoRecordConsumed: () -> Unit = {},
    openPanel: String? = null,
    onPanelConsumed: () -> Unit = {},
    media: ListEditorMedia = ListEditorMedia(),
) {
    val savedDraft = viewModel.getSetDraft(row.exercise.id, row.setIndex, row.side)
    val bootCount = liveClockBootCount(androidx.compose.ui.platform.LocalContext.current)
    var activeLoadMode by remember(row.key, row.completed?.loadMode, uiState.persistedLoadModeBySet, uiState.persistedLoadModeByExercise) {
        mutableStateOf(
            row.completed?.loadMode ?: resolvePersistedLoadModeForSet(
                exerciseId = row.exercise.id,
                setIdx = row.setIndex,
                tagId = uiState.exerciseTags[row.exercise.id],
                persistedLoadModeBySet = uiState.persistedLoadModeBySet,
                persistedLoadModeByExercise = uiState.persistedLoadModeByExercise,
            ) ?: row.planned.loadModeV2 ?: inferDefaultLoadModeFromCatalog(row.exercise),
        )
    }
    // La escala puede cambiarse entre RIR y RPE en «Esfuerzo realizado».
    val effectivePlannedRom = row.planned.plannedRom ?: row.exercise.plannedRom
    val defaultRomTarget = effectivePlannedRom
        ?: com.example.kpkn.domain.workout.RomTargetCatalog.defaultForMode(com.example.kpkn.data.models.RomScaleMode.PERCENT)
    val defaultPlannedRomPercent = effectivePlannedRom?.let {
        com.example.kpkn.domain.workout.RomTargetCatalog.toApproxPercent(it).coerceIn(10, 100)
    } ?: 100
    val settings by viewModel.settings.collectAsState()
    val preferredEffortMode = resolvePreferredEffortMode(
        set = row.planned,
        exerciseOverride = uiState.exerciseEffortMetricOverrides[row.exercise.id],
        settingsMetric = settings.intensityMetric,
    )
    var mode by rememberSaveable(row.key) {
        mutableStateOf(
            savedDraft?.effortMode?.takeIf { it == IntensityMode.RPE || it == IntensityMode.RIR }
                ?: row.completed?.actualIntensityMode?.takeIf { it == IntensityMode.RPE || it == IntensityMode.RIR }
                ?: if (row.completed?.rpe != null) IntensityMode.RPE
                else if (row.completed?.rir != null) IntensityMode.RIR
                else preferredEffortMode,
        )
    }
    LaunchedEffect(row.planned, preferredEffortMode) {
        if (row.completed == null && savedDraft?.effortMode !in setOf(IntensityMode.RPE, IntensityMode.RIR)) {
            mode = preferredEffortMode
        }
    }
    val activeTagId = uiState.activeTagsByExercise[row.exercise.id]?.firstOrNull()
    val canInheritAuthored = viewModel.canInheritAuthoredLoadForActiveTag(
        row.exercise,
        uiState.exerciseTags[row.exercise.id],
    )
    val suggestedWeightKg = uiState.loadSuggestions[row.key]?.suggestedWeight?.takeIf { it > 0.0 }
        ?: viewModel.resolveDisplayedSetLoad(row.exercise, row.setIndex, row.side).weightKg?.takeIf { it > 0.0 }
    val inlineFallbackWeight = remember(row.key, uiState.completedSets, uiState.loadSuggestions, activeTagId, canInheritAuthored, suggestedWeightKg) {
        suggestedWeightKg?.let(::listNumber)
            ?: uiState.completedSets.entries.mapNotNull { (k, completed) ->
                val parsed = parseCompletedSetKey(k) ?: return@mapNotNull null
                if (parsed.exerciseId != row.exercise.id || parsed.setIdx >= row.setIndex) return@mapNotNull null
                if (row.side != null && parsed.side != null && parsed.side != row.side) return@mapNotNull null
                if (completed.isWarmup || completed.skipped || completed.weight <= 0.0) return@mapNotNull null
                val matchesTag = if (activeTagId != null) {
                    completed.tagId == activeTagId || (completed.tagId.isNullOrBlank() && canInheritAuthored)
                } else true
                if (!matchesTag) return@mapNotNull null
                parsed.setIdx to (completed.originalLoad ?: completed.weight)
            }.maxByOrNull { it.first }?.second?.let(::listNumber)
            .orEmpty()
    }
    var weightText by rememberSaveable(row.key, activeTagId, suggestedWeightKg, row.planned.weight) {
        mutableStateOf(
            savedDraft?.takeIf { it.weightManuallyFixed == true }?.weightText
                ?: initialWeight(row, suggestedWeightKg, canInheritAuthored).ifBlank { inlineFallbackWeight },
        )
    }
    var valueText by rememberSaveable(row.key, activeTagId) { mutableStateOf(savedDraft?.valueText ?: initialValue(row)) }
    LaunchedEffect(savedDraft?.weightText, savedDraft?.valueText) {
        if (row.completed != null) return@LaunchedEffect
        val nextW = savedDraft?.weightText
        if (nextW != null && nextW != weightText) {
            weightText = nextW
        }
        val nextV = savedDraft?.valueText
        if (nextV != null && nextV != valueText) {
            valueText = nextV
        }
    }
    var seenPlannedValue by remember(row.key) { mutableStateOf(initialValue(row)) }
    LaunchedEffect(row.planned, activeTagId, suggestedWeightKg) {
        if (row.completed != null) return@LaunchedEffect
        val nextValue = initialValue(row)
        if (nextValue != seenPlannedValue && (valueText == seenPlannedValue || valueText.isBlank())) {
            valueText = nextValue
        }
        seenPlannedValue = nextValue
        if (savedDraft?.weightManuallyFixed != true) {
            val nextWeight = initialWeight(row, suggestedWeightKg, canInheritAuthored).ifBlank { inlineFallbackWeight }
            if (nextWeight != weightText) weightText = nextWeight
        }
    }
    var effort by rememberSaveable(row.key) {
        mutableStateOf(savedDraft?.intensityText?.let(::parseDecimal) ?: initialEffortValue(row, mode))
    }
    var failure by rememberSaveable(row.key) { mutableStateOf(row.completed?.isFailure == true || savedDraft?.reachedFailure == true) }
    var partials by rememberSaveable(row.key) { mutableIntStateOf(savedDraft?.partialReps ?: row.completed?.partialReps ?: 0) }
    var assisted by rememberSaveable(row.key) { mutableIntStateOf(savedDraft?.assistedReps ?: row.completed?.assistedReps ?: 0) }
    // Pulido v1 (15): igual que en la tarjeta, el plan del ejercicio (`trackRom`) decide el valor de partida; lo ya guardado manda.
    var rom by rememberSaveable(row.key) {
        mutableStateOf(savedDraft?.rom ?: row.completed?.rom ?: (if (row.exercise.trackRom) defaultPlannedRomPercent else null))
    }
    var recordedRomTarget by remember(row.key) {
        mutableStateOf(savedDraft?.recordedRomTarget ?: row.completed?.recordedRomTarget ?: (if (row.exercise.trackRom) defaultRomTarget else null))
    }
    var note by rememberSaveable(row.key, activeTagId) { mutableStateOf(savedDraft?.notes ?: row.completed?.notes.orEmpty()) }
    // El ROM sigue a `Exercise.trackRom` (la única verdad): si el editor, la tarjeta o la hoja de otra serie lo cambian, esta fila también.
    var seenTracksRom by remember(row.key) { mutableStateOf(row.exercise.trackRom) }
    LaunchedEffect(row.exercise.trackRom) {
        val on = row.exercise.trackRom
        if (on != seenTracksRom) {
            seenTracksRom = on
            rom = if (on) rom ?: defaultPlannedRomPercent else if (row.completed?.rom != null) rom else null
            recordedRomTarget = if (on) recordedRomTarget ?: defaultRomTarget else if (row.completed?.recordedRomTarget != null) recordedRomTarget else null
        }
    }
    var saveRomToProgram by remember(row.exercise.id) { mutableStateOf(false) }
    var showDetail by remember(row.key) { mutableStateOf(false) }
    var showScale by remember(row.key) { mutableStateOf(false) }
    var busy by remember(row.key) { mutableStateOf(false) }
    var error by remember(row.key) { mutableStateOf<String?>(null) }
    // `state.face` del prototipo en la Lista: el editor muestra el registro, «Avanzado» o «Modo visual» en el mismo hueco.
    var face by rememberSaveable(row.key) { mutableStateOf(EDITOR_FACE_FRONT) }
    var drops by remember(row.key) { mutableStateOf(savedDraft?.inlineDropSets ?: row.completed?.dropSets.orEmpty()) }
    var pauses by remember(row.key) { mutableStateOf(savedDraft?.inlineRestPauses ?: row.completed?.restPauses.orEmpty()) }
    var techniqueEditor by remember(row.key) { mutableStateOf(savedDraft?.inlineTechniqueEditor) }
    var failedSet by remember(row.key) { mutableStateOf(row.completed?.isFailedSet == true) }
    // «Modo visual» se abre en su vista expandida, como en la tarjeta; cada «Ampliar» la vuelve a abrir (pedido del usuario, 29-oct).
    var visualExpandRequest by rememberSaveable(row.key) { mutableIntStateOf(0) }
    var visualAutoExpand by rememberSaveable(row.key) { mutableStateOf(false) }
    val unit = liveSetUnitMode(row.exercise, row.planned)
    val timedTargetSeconds = if (unit == UnitModeV2.TIME) {
        row.planned.targetDuration ?: row.planned.plannedTargetV2?.takeIf { it > 0.0 }?.toInt()
    } else null
    var timedClock by remember(row.key, savedDraft?.timedSetAccumulatedMs, savedDraft?.timedSetStartedAtElapsedMs) {
        val now = android.os.SystemClock.elapsedRealtime()
        val started = restoredLiveClockStart(savedDraft?.timedSetStartedAtElapsedMs, savedDraft?.timedSetBootCount, bootCount, now)
        val accumulated = savedDraft?.timedSetAccumulatedMs
            ?: if (unit == UnitModeV2.TIME) parseLiveDurationSeconds(valueText)?.times(1_000L) ?: 0L else 0L
        mutableStateOf(LiveSetClockState(startedAtMs = started, accumulatedMs = accumulated))
    }
    var timedNowMs by remember(row.key) { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    val timedElapsedSeconds = timedClock.seconds(timedNowMs, timedTargetSeconds)
    val timedRemainingSeconds = ((timedTargetSeconds ?: 0) - timedElapsedSeconds).coerceAtLeast(0)
    val timedClockRunning = unit == UnitModeV2.TIME && timedClock.running
    val initialRequest = remember(row.key) { recordRequest }

    fun hasCurrentTags(): Boolean =
        viewModel.uiState.value.activeTagsByExercise[row.exercise.id].orEmpty() ==
            uiState.activeTagsByExercise[row.exercise.id].orEmpty()

    fun persist(weightModified: Boolean = false) {
        if (!hasCurrentTags()) return
        val nextLoadMode = if (weightModified) {
            loadModeAfterEnteredWeight(activeLoadMode, weightText)
        } else {
            activeLoadMode
        }
        if (nextLoadMode != activeLoadMode) {
            activeLoadMode = nextLoadMode
            viewModel.persistLoadModeForSet(row.exercise.id, row.setIndex, nextLoadMode)
        }
        val base = viewModel.getSetDraft(row.exercise.id, row.setIndex, row.side) ?: WorkoutSetDraft()
        viewModel.updateSetDraftFromExercise(
            row.exercise, row.setIndex, row.side,
            base.copy(
                weightText = weightText,
                valueText = valueText,
                intensityText = effort?.let(::formatDecimal),
                effortMode = sanitizeEffortMode(mode, preferredEffortMode),
                loadMode = nextLoadMode,
                inlineDropSets = drops,
                inlineRestPauses = pauses,
                inlineTechniqueEditor = techniqueEditor,
                reachedFailure = failure,
                partialReps = partials.takeIf { it > 0 },
                assistedReps = assisted.takeIf { it > 0 },
                rom = rom,
                recordedRomTarget = recordedRomTarget,
                notes = note.ifBlank { null },
                timedSetAccumulatedMs = timedClock.accumulatedMs,
                timedSetStartedAtElapsedMs = timedClock.startedAtMs,
                timedSetBootCount = bootCount,
                weightManuallyFixed = if (weightModified) true else base.weightManuallyFixed,
                isDirty = true,
            ),
        )
    }

    fun toggleTimedClock() {
        val now = android.os.SystemClock.elapsedRealtime()
        timedNowMs = now
        timedClock = if (timedClock.running) {
            timedClock.stop(now, timedTargetSeconds)
        } else {
            timedClock.start(now, restart = timedClock.complete(now, timedTargetSeconds))
        }
        valueText = timedClock.seconds(now, timedTargetSeconds).toString()
        persist()
    }

    fun finishTimedClock() {
        val now = android.os.SystemClock.elapsedRealtime()
        timedNowMs = now
        if (timedClock.running) timedClock = timedClock.stop(now, timedTargetSeconds)
        valueText = timedClock.seconds(now, timedTargetSeconds).toString()
        persist()
    }

    fun updateTimedValue(newValue: String) {
        valueText = newValue
        if (unit == UnitModeV2.TIME && !timedClock.running) {
            parseLiveDurationSeconds(newValue)?.let { seconds ->
                timedClock = LiveSetClockState(accumulatedMs = seconds * 1_000L)
                timedNowMs = android.os.SystemClock.elapsedRealtime()
            }
        }
        persist()
    }

    LaunchedEffect(row.key, unit, timedClockRunning, timedTargetSeconds) {
        if (unit != UnitModeV2.TIME || !timedClockRunning) return@LaunchedEffect
        while (timedClock.running) {
            delay(1_000)
            val now = android.os.SystemClock.elapsedRealtime()
            timedNowMs = now
            val elapsed = timedClock.seconds(now, timedTargetSeconds)
            if (valueText != elapsed.toString()) {
                valueText = elapsed.toString()
                persist()
            }
            if (timedClock.complete(now, timedTargetSeconds)) {
                timedClock = timedClock.stop(now, timedTargetSeconds)
                valueText = timedClock.seconds(now, timedTargetSeconds).toString()
                persist()
                break
            }
        }
    }

    fun stepWeight(delta: Double) {
        val current = parseDecimal(weightText) ?: (row.planned.weight ?: 0.0)
        weightText = listNumber((current + delta).coerceAtLeast(0.0))
        persist(weightModified = true)
    }

    fun record() {
        val value = if (unit == UnitModeV2.TIME && timedClock.running) {
            timedClock.seconds(android.os.SystemClock.elapsedRealtime(), timedTargetSeconds).toDouble()
        } else if (unit == UnitModeV2.TIME) parseLiveDurationSeconds(valueText)?.toDouble() else parseDecimal(valueText)
        if (value == null || value < 0.0) {
            error = "Completa la cantidad realizada."
            return
        }
        if (weightText.isNotBlank() && parseDecimal(weightText)?.takeIf { it >= 0.0 } == null) {
            error = "Revisa la carga: escribe un número válido."
            return
        }
        if (!failure && !failedSet && effort == null) {
            error = "Marca el esfuerzo para registrar esta serie."
            return
        }
        val performed = weightOrPlanned(row, weightText)
        val normalizedMode = sanitizeEffortMode(mode, preferredEffortMode)
        val performedEffort = if (failure) (if (normalizedMode == IntensityMode.RPE) 10.0 else 0.0) else effort
        busy = true
        error = null
        viewModel.launchWorkoutCommand {
            try {
                if (!hasCurrentTags()) {
                    error = "La etiqueta cambió. Reabre la serie para registrar en el contexto correcto."
                    return@launchWorkoutCommand
                }
                val result = viewModel.recordSetV2(
                    weight = performed,
                    value = value,
                    intensity = performedEffort,
                    advanced = SetAdvancedFeedback(
                        rir = performedEffort?.toInt()?.takeIf { normalizedMode == IntensityMode.RIR && !failure },
                        reachedFailure = failure,
                        isFailedSet = failedSet,
                        failureReason = row.completed?.failureReason,
                        isPartial = partials > 0,
                        skipped = row.completed?.skipped == true,
                        superSetWithExerciseId = row.completed?.superSetWithExerciseId,
                        dropSets = drops,
                        restPauses = pauses,
                        actualIntensityMode = if (failure) IntensityMode.FAILURE else normalizedMode,
                        actualIntensityValue = performedEffort,
                        intensityAdjusted = true,
                        partialReps = partials.takeIf { it > 0 },
                        assistedReps = assisted.takeIf { it > 0 },
                        rom = rom,
                        recordedRomTarget = recordedRomTarget,
                        notes = note.ifBlank { null },
                    ),
                    loadMode = activeLoadMode,
                    unitMode = unit,
                    bodyWeight = viewModel.currentBodyWeight(),
                    side = row.side,
                    tagId = uiState.activeTagsByExercise[row.exercise.id]?.firstOrNull()
                        ?: uiState.exerciseTags[row.exercise.id],
                    setupId = row.planned.setupId,
                    machineBrand = row.planned.machineBrand,
                    setIdxOverride = row.setIndex,
                    expectedExerciseId = row.exercise.id,
                    expectedSetIdx = row.setIndex,
                    expectedSide = row.side,
                    expectedSourceRef = executionRef(uiState, row.exercise, row.setIndex, row.side),
                    expectedActiveTagIds = uiState.activeTagsByExercise[row.exercise.id].orEmpty(),
                )
                if (result.succeeded) {
                    onClose()
                } else {
                    error = (result as? RecordSetResult.Rejected)?.reason
                        ?: "No se pudo guardar la serie. Tus valores se conservan."
                }
            } finally {
                busy = false
            }
        }
    }

    // El ✓ de la fila pide registrar: si el acordeón ya estaba abierto, se registra con lo escrito; si no, se abre y avisa qué falta.
    LaunchedEffect(recordRequest) { if (recordRequest > initialRequest && !busy) record() }
    // Abierta por el ✓ de la fila: registra en el acto (si falta el esfuerzo, lo pide); abierta por el esfuerzo: muestra la escala.
    LaunchedEffect(autoRecord) { if (autoRecord) { onAutoRecordConsumed(); if (!busy) record() } }
    LaunchedEffect(openPanel) {
        when (openPanel) {
            "scale" -> showScale = true
            "advanced" -> face = EDITOR_FACE_ADVANCED
            "details" -> showDetail = true
        }
        if (openPanel != null) onPanelConsumed()
    }
    val history = remember(
        row.key,
        row.side,
        uiState.exerciseTags[row.exercise.id],
        activeTagId,
        uiState.userCreatedTags,
        uiState.completedSets,
    ) {
        viewModel.getGhostForSet(
            exerciseId = row.exercise.id,
            setIdx = row.setIndex,
            exerciseDbId = row.exercise.exerciseDbId ?: row.exercise.exerciseId,
            activeTag = uiState.exerciseTags[row.exercise.id],
            side = row.side,
            activeTagId = activeTagId,
        )
    }
    val thisSessionPrev = remember(
        row.key,
        uiState.completedSets,
        uiState.exerciseTags[row.exercise.id],
        uiState.activeTagsByExercise[row.exercise.id],
    ) {
        resolveThisSessionPreviousSet(
            completedSets = uiState.completedSets,
            exerciseId = row.exercise.id,
            activeSetIndex = row.setIndex,
            cardSide = row.side,
            activeTagToken = uiState.exerciseTags[row.exercise.id],
            activeTagId = uiState.activeTagsByExercise[row.exercise.id]?.firstOrNull(),
        )
    }

    val status = error ?: when {
        row.completed != null -> "Registro existente · actualizar conserva su identidad"
        row.planned.purpose == SetPurpose.CALIBRATOR -> "El ajuste de carga se revisa después del registro"
        effort == null && !failure -> "Elige el esfuerzo que realmente hiciste"
        else -> "Todo listo para registrar"
    }
    val metric = TextStyle(fontFamily = WizardFonts.display, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp,
        fontFeatureSettings = "'tnum' 1", color = WizardColors.text)

    // Frontal ↔ Avanzado ↔ Modo visual: la cara nueva se funde sobre la anterior; el alto lo anima el contenedor de la fila.
    val faceMotionReduced = wizardReducedMotion()
    AnimatedContent(targetState = face, transitionSpec = { liveContentSwap(faceMotionReduced) }, label = "live-list-editor-face") { shownFace ->
        if (shownFace == EDITOR_FACE_ADVANCED) {
            // `inline-editor` con `advancedContent()`: la misma cara «Avanzado» de la tarjeta, dentro de la fila.
            Box(Modifier.fillMaxWidth().height(440.dp).listTapGuard().padding(vertical = 6.dp).testTag("live-list-advanced-${row.key}")) {
                com.example.kpkn.screens.workout.components.SetCardTechniqueBack(
                    currentSet = row.planned,
                    coverWeightLabel = if (weightText.isBlank()) "—" else "$weightText kg",
                    coverValueLabel = if (valueText.isBlank()) "—" else "$valueText ${unitLabel(unit)}",
                    coverIntensityLabel = effort?.let { "${modeLabel(mode)} ${listNumber(it)}" },
                    mainWeight = parseDecimal(weightText) ?: 0.0,
                    mainReps = parseDecimal(valueText)?.toInt() ?: 0,
                    sessionAccentColor = WizardColors.text,
                    isFailedSet = failedSet,
                    onFailedSetChange = { failed -> failedSet = failed; if (failed) failure = false },
                    onFlipBack = { face = EDITOR_FACE_FRONT },
                    onCompleteTechniques = { recordedDrops, recordedPauses ->
                        drops = recordedDrops
                        pauses = recordedPauses
                        techniqueEditor = null
                        persist()
                        face = EDITOR_FACE_FRONT
                    },
                    initialEditorDraft = techniqueEditor,
                    onEditorDraftChange = { draft ->
                        if (techniqueEditor != draft) {
                            techniqueEditor = draft
                            persist()
                        }
                    },
                    noteText = note,
                    onNoteChange = { note = it; persist() },
                    initialDropEnabled = drops.isNotEmpty(),
                    initialRestPauseEnabled = pauses.isNotEmpty(),
                    setNumber = row.setIndex + 1,
                    loadStepKg = resolveExerciseLoadIncrementKg(row.exercise, settings, row.planned),
                    loadMode = activeLoadMode,
                )
            }
        } else if (shownFace == EDITOR_FACE_VISUAL) {
            // `inline-editor` con `mediaContent()` a 350 de alto: la cámara, el álbum y el análisis de esa serie. Al entrar se abre la vista
            // expandida de la tarjeta (la misma superposición, por encima de todo); al plegarla queda esta cara, que ya trae su propio «Expandir» (un solo nombre para la misma acción).
            Column(Modifier.fillMaxWidth().listTapGuard().testTag("live-list-visual-${row.key}")) {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Modo visual · serie ${row.label}", Modifier.weight(1f).padding(start = 4.dp), style = Body.copy(fontSize = 12.sp),
                    color = WizardColors.textFaint)
            }
            Box(Modifier.fillMaxWidth().height(350.dp).padding(bottom = 6.dp)) {
                androidx.compose.runtime.key(visualExpandRequest) {
                com.example.kpkn.screens.workout.components.SetCardExerciseMediaBack(
                    exercise = row.exercise,
                    onFlipBack = { face = EDITOR_FACE_FRONT },
                    startExpanded = visualAutoExpand,
                    setIndex = row.setIndex,
                    side = row.side,
                    weightKg = parseDecimal(weightText)?.takeIf { it > 0.0 },
                    reps = parseDecimal(valueText)?.toInt()?.takeIf { it > 0 },
                    mediaCapture = viewModel.mediaCapture,
                    effortLabel = effort?.let { "${modeLabel(mode)} ${listNumber(it)}" },
                    onShowHistory = { viewModel.showHistoryForExercise(row.exercise) },
                    onOpenAnalysis = media.onOpenAnalysis,
                    videoAnalysis = media.videoAnalysisBySetKey[workoutSetKey(row.exercise.id, row.setIndex,
                        com.example.kpkn.data.media.WorkoutMediaSides.normalize(row.side, row.exercise))],
                    onRetryAnalysis = media.onRetryAnalysis,
                    techniqueVideoSettings = media.techniqueVideoSettings,
                )
                }
            }
            }
            // Pedido consumido: si la fila sale de pantalla y vuelve, la cara no se re-expande sola.
            LaunchedEffect(visualExpandRequest) { if (visualAutoExpand) visualAutoExpand = false }
        } else Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ListEditorFill)
                .drawBehind { drawLine(ListEditorLine, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                // El editor se queda con sus toques: un hueco entre campos no abre nada de otra fila.
                .listTapGuard()
                .padding(start = 14.dp, end = 14.dp, top = 7.dp, bottom = 5.dp)
                .testTag("live-list-editor-${row.key}"),
        ) {
            if (unit == UnitModeV2.TIME) {
                val progress = timedTargetSeconds?.takeIf { it > 0 }
                    ?.let { (timedElapsedSeconds.toFloat() / it.toFloat()).coerceIn(0f, 1f) }
                val completedGoal = !timedClockRunning && progress == 1f
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 7.dp).testTag("live-list-set-clock-${row.key}"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (timedClockRunning && timedTargetSeconds != null) "RESTAN" else "TIEMPO REGISTRADO",
                                style = Body.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .8.sp),
                                color = WizardColors.textFaint)
                            Text(
                                formatLiveDuration(if (timedClockRunning && timedTargetSeconds != null) timedRemainingSeconds else timedElapsedSeconds),
                                Modifier.testTag("live-list-set-clock-value-${row.key}"),
                                style = SyneValue.copy(fontSize = 28.sp, lineHeight = 32.sp),
                                color = if (timedClockRunning) WizardColors.text else WizardColors.textMuted,
                            )
                        }
                        timedTargetSeconds?.takeIf { it > 0 }?.let { target ->
                            Text("Objetivo · ${formatLiveDuration(target)}", style = Body.copy(fontSize = 11.sp), color = WizardColors.textFaint)
                        }
                    }
                    if (progress != null) {
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF282828))) {
                            Box(Modifier.fillMaxWidth(progress).height(4.dp).background(WizardColors.text))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            when {
                                timedClockRunning -> "Pausar"
                                completedGoal -> "Reiniciar"
                                timedElapsedSeconds > 0 -> "Reanudar"
                                else -> "Iniciar"
                            },
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(ListChipFill)
                                .clickable(enabled = !busy, role = Role.Button, onClick = ::toggleTimedClock)
                                .semantics { contentDescription = if (timedClockRunning) "Pausar cronómetro de la serie" else "Iniciar cronómetro de la serie" }
                                .testTag("live-list-set-clock-toggle-${row.key}").padding(vertical = 9.dp),
                            style = Body.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = WizardColors.text, textAlign = TextAlign.Center,
                        )
                        if (timedClockRunning) Text(
                            "Terminar",
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(ListChipFill)
                                .clickable(enabled = !busy, role = Role.Button, onClick = ::finishTimedClock)
                                .testTag("live-list-set-clock-finish-${row.key}").padding(vertical = 9.dp),
                            style = Body.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = WizardColors.text, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val fontScale = LocalDensity.current.fontScale
                val split = maxWidth < 245.dp || fontScale >= 1.35f
                val qtyLabel = if (unit == UnitModeV2.REPS) "REPS" else unitLabel(unit).uppercase()
                val loadStepKey = exerciseLoadIncrementKey(row.exercise)
                val exerciseLoadStep = resolveExerciseLoadIncrementKg(
                    exercise = row.exercise,
                    settings = settings,
                    set = row.planned,
                )
                val histPrevWeight = history?.let {
                    com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(it) ?: it.weight
                }?.takeIf { it > 0.0 }
                val histPrevQty = history?.let {
                    completedLiveQuantity(it, unit)?.toLiveNumberString()
                }?.takeIf { it.isNotBlank() }
                val editorFields = listOf(
                    WorkoutKeyboardField(
                        label = "KG",
                        title = "Carga en kg",
                        initialValue = weightText,
                        allowDecimal = true,
                        stepDelta = exerciseLoadStep,
                        kind = LiveInputFieldKind.WEIGHT,
                        previousValue = histPrevWeight?.let(::listNumber),
                    ),
                    WorkoutKeyboardField(
                        label = qtyLabel,
                        title = "Cantidad realizada · ${unitLabel(unit)}",
                        initialValue = valueText,
                        allowDecimal = unit != UnitModeV2.REPS,
                        allowColon = unit == UnitModeV2.TIME,
                        kind = when (unit) {
                            UnitModeV2.TIME -> LiveInputFieldKind.TIME_MM_SS
                            UnitModeV2.REPS -> LiveInputFieldKind.REPS
                            else -> LiveInputFieldKind.QUANTITY
                        },
                        previousValue = histPrevQty,
                    ),
                )
                val applyEditorFields: (List<String>) -> Unit = { values ->
                    val nextW = values.getOrElse(0) { weightText }
                    val nextV = values.getOrElse(1) { valueText }
                    val weightChanged = nextW != weightText
                    weightText = nextW
                    valueText = nextV
                    if (unit == UnitModeV2.TIME && !timedClock.running) {
                        parseLiveDurationSeconds(nextV)?.let { seconds ->
                            timedClock = LiveSetClockState(accumulatedMs = seconds * 1_000L)
                            timedNowMs = android.os.SystemClock.elapsedRealtime()
                        }
                    }
                    persist(weightModified = weightChanged)
                }
                val onStepChange: (Double) -> Unit = { step ->
                    viewModel.setExerciseLoadIncrementKg(loadStepKey, step)
                }
                if (activeLoadMode == com.example.kpkn.data.models.LoadModeV2.BODYWEIGHT) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "PESO CORPORAL",
                                style = Body.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
                                color = WizardColors.textMuted,
                            )
                            com.example.kpkn.ui.design.KpknTextAction(
                                text = "+ Lastre",
                                onClick = {
                                    activeLoadMode = com.example.kpkn.data.models.LoadModeV2.LASTRE
                                    viewModel.persistLoadModeForSet(
                                        row.exercise.id,
                                        row.setIndex,
                                        com.example.kpkn.data.models.LoadModeV2.LASTRE,
                                    )
                                },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Bottom) {
                            ListMetricField(valueText, ::updateTimedValue, metric.copy(fontSize = 24.sp, lineHeight = 30.sp, textAlign = TextAlign.End),
                                Modifier.widthIn(min = 44.dp).width(IntrinsicSize.Max), "live-list-value-${row.key}", "Cantidad realizada", !busy && !timedClockRunning,
                                decimal = unit != UnitModeV2.REPS, allowColon = unit == UnitModeV2.TIME,
                                fields = editorFields, activeContextIndex = 1, onApplyFields = applyEditorFields,
                                allowCustomLoadStep = true, loadStepKg = exerciseLoadStep, onLoadStepKgChange = onStepChange,
                                initialMode = uiState.preferredInputDockMode, onModeChange = viewModel::setPreferredLiveInputDockMode)
                            Text(when (unit) { UnitModeV2.TIME -> "s"; UnitModeV2.DISTANCE -> "m"; else -> "reps" }, Modifier.padding(start = 4.dp, bottom = 5.dp),
                                style = Body.copy(fontSize = 13.sp, fontFeatureSettings = "'tnum' 1, 'lnum' 1", platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                color = WizardColors.textFaint, maxLines = 1, softWrap = false)
                        }
                    }
                } else if (split) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                ListMetricField(weightText, { weightText = it; persist(weightModified = true) }, metric.copy(fontSize = 28.sp, lineHeight = 34.sp),
                                    Modifier.widthIn(min = 44.dp).width(IntrinsicSize.Max), "live-list-weight-${row.key}", "Carga en kg", !busy, placeholder = "—",
                                    fields = editorFields, activeContextIndex = 0, onApplyFields = applyEditorFields,
                                    allowCustomLoadStep = true, loadStepKg = exerciseLoadStep, onLoadStepKgChange = onStepChange,
                                    initialMode = uiState.preferredInputDockMode, onModeChange = viewModel::setPreferredLiveInputDockMode)
                                Text("kg", Modifier.padding(start = 4.dp, bottom = 6.dp), style = Body.copy(fontSize = 13.sp,
                                    fontFeatureSettings = "'tnum' 1, 'lnum' 1", platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    color = WizardColors.textFaint, maxLines = 1, softWrap = false)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MiniStep(KpknLineIcons.Minus, "Reducir carga", !busy, "live-list-weight-minus-${row.key}") { stepWeight(-exerciseLoadStep) }
                                MiniStep(KpknLineIcons.Plus, "Aumentar carga", !busy, "live-list-weight-plus-${row.key}") { stepWeight(exerciseLoadStep) }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.Bottom) {
                            ListMetricField(valueText, ::updateTimedValue, metric.copy(fontSize = 24.sp, lineHeight = 30.sp, textAlign = TextAlign.Start),
                                Modifier.widthIn(min = 44.dp).width(IntrinsicSize.Max), "live-list-value-${row.key}", "Cantidad realizada", !busy && !timedClockRunning,
                                decimal = unit != UnitModeV2.REPS, allowColon = unit == UnitModeV2.TIME,
                                fields = editorFields, activeContextIndex = 1, onApplyFields = applyEditorFields,
                                allowCustomLoadStep = true, loadStepKg = exerciseLoadStep, onLoadStepKgChange = onStepChange,
                                initialMode = uiState.preferredInputDockMode, onModeChange = viewModel::setPreferredLiveInputDockMode)
                            Text(when (unit) { UnitModeV2.TIME -> "s"; UnitModeV2.DISTANCE -> "m"; else -> "reps" }, Modifier.padding(start = 4.dp, bottom = 5.dp),
                                style = Body.copy(fontSize = 13.sp, fontFeatureSettings = "'tnum' 1, 'lnum' 1", platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                color = WizardColors.textFaint, maxLines = 1, softWrap = false)
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        // La carga lleva más sitio que la cantidad: «102,5 kg» cabe sin que «kg» se parta en dos líneas.
                        Row(Modifier.weight(1.15f), verticalAlignment = Alignment.Bottom) {
                            ListMetricField(weightText, { weightText = it; persist(weightModified = true) }, metric.copy(fontSize = 28.sp, lineHeight = 34.sp),
                                Modifier.widthIn(min = 44.dp).width(IntrinsicSize.Max), "live-list-weight-${row.key}", "Carga en kg", !busy, placeholder = "—",
                                fields = editorFields, activeContextIndex = 0, onApplyFields = applyEditorFields,
                                allowCustomLoadStep = true, loadStepKg = exerciseLoadStep, onLoadStepKgChange = onStepChange,
                                initialMode = uiState.preferredInputDockMode, onModeChange = viewModel::setPreferredLiveInputDockMode)
                            Text("kg", Modifier.padding(start = 4.dp, bottom = 6.dp), style = Body.copy(fontSize = 13.sp,
                                fontFeatureSettings = "'tnum' 1, 'lnum' 1", platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                color = WizardColors.textFaint, maxLines = 1, softWrap = false)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            MiniStep(KpknLineIcons.Minus, "Reducir carga", !busy, "live-list-weight-minus-${row.key}") { stepWeight(-exerciseLoadStep) }
                            MiniStep(KpknLineIcons.Plus, "Aumentar carga", !busy, "live-list-weight-plus-${row.key}") { stepWeight(exerciseLoadStep) }
                        }
                        Row(Modifier.weight(.85f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Bottom) {
                            ListMetricField(valueText, ::updateTimedValue, metric.copy(fontSize = 24.sp, lineHeight = 30.sp, textAlign = TextAlign.End),
                                Modifier.widthIn(min = 44.dp).width(IntrinsicSize.Max), "live-list-value-${row.key}", "Cantidad realizada", !busy && !timedClockRunning,
                                decimal = unit != UnitModeV2.REPS, allowColon = unit == UnitModeV2.TIME,
                                fields = editorFields, activeContextIndex = 1, onApplyFields = applyEditorFields,
                                allowCustomLoadStep = true, loadStepKg = exerciseLoadStep, onLoadStepKgChange = onStepChange,
                                initialMode = uiState.preferredInputDockMode, onModeChange = viewModel::setPreferredLiveInputDockMode)
                            Text(when (unit) { UnitModeV2.TIME -> "s"; UnitModeV2.DISTANCE -> "m"; else -> "reps" }, Modifier.padding(start = 2.dp, bottom = 5.dp),
                                style = Body.copy(fontSize = 13.sp, fontFeatureSettings = "'tnum' 1, 'lnum' 1", platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                color = WizardColors.textFaint, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                // La referencia del prototipo: el historial anterior de esa serie, o el registrado en esta sesión, o «Sin historial».
                Text(
                    history?.let { previous ->
                        formatPreviousSetReference("Anterior", previous, includeKgUnit = true)
                    } ?: thisSessionPrev?.let { previous ->
                        formatPreviousSetReference(previous.label, previous.set, includeKgUnit = true)
                    } ?: "Sin historial",
                    Modifier.weight(1f).testTag("live-list-reference-${row.key}"),
                    style = Body.copy(fontSize = 12.sp), color = WizardColors.textFaint,
                    maxLines = if (rom != null) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis,
                )
                if (rom != null) {
                    // Pulido v1 (15): con ROM activo el hueco de «Parciales / ayuda» lleva la misma banda de 36 dp que la tarjeta
                    // (ROM y valor, deslizador de 10 a 100 % y «Detalle ›», con un punto si hay parciales o ayuda).
                    RomBand(
                        value = rom ?: 100,
                        onValueChange = { next ->
                            val clamped = next.coerceIn(10, 100)
                            rom = clamped
                            if ((recordedRomTarget ?: defaultRomTarget).mode == com.example.kpkn.data.models.RomScaleMode.PERCENT) {
                                recordedRomTarget = com.example.kpkn.data.models.PlannedRomTarget(
                                    mode = com.example.kpkn.data.models.RomScaleMode.PERCENT,
                                    numericValue = clamped,
                                )
                            }
                            persist()
                        },
                        hasDetail = partials > 0 || assisted > 0,
                        onOpenDetail = { showDetail = true },
                        modifier = Modifier.weight(1.6f).padding(start = 8.dp),
                        plannedRom = effectivePlannedRom,
                        recordedRomTarget = recordedRomTarget,
                        onRecordedRomTargetChange = { nextTarget ->
                            val previousMode = (recordedRomTarget ?: effectivePlannedRom)?.mode
                                ?: com.example.kpkn.data.models.RomScaleMode.PERCENT
                            recordedRomTarget = nextTarget
                            rom = com.example.kpkn.domain.workout.RomTargetCatalog.toApproxPercent(nextTarget).coerceIn(10, 100)
                            persist()
                            if (nextTarget.mode != previousMode) {
                                viewModel.setExerciseTrackRom(row.exercise.id, true, saveRomToProgram, plannedRom = nextTarget)
                            }
                        },
                    )
                } else {
                    Text(
                        when {
                            partials > 0 && assisted > 0 -> "+$partials parciales · $assisted con ayuda"
                            partials > 0 -> "+$partials parciales"
                            assisted > 0 -> "$assisted con ayuda"
                            else -> "Parciales / ayuda"
                        },
                        Modifier.heightIn(min = 26.dp).clickable(role = Role.Button) { showDetail = true }.padding(vertical = 5.dp)
                            .testTag("live-list-detail-${row.key}"),
                        style = Body.copy(fontSize = 12.sp), color = WizardColors.textMuted,
                    )
                }
            }
            val listActiveTagIds = uiState.activeTagsByExercise[row.exercise.id].orEmpty()
            val listSubTagOptions = viewModel.tagsForExercise(row.exercise.id)
                .filter { it.id in listActiveTagIds }
                .flatMap { it.subTags }
                .distinctBy { it.id }
            if (listSubTagOptions.isNotEmpty()) {
                val activeSetSubIds = uiState.activeSubTagsBySetKey[row.key].orEmpty()
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listSubTagOptions.forEach { sub ->
                        val active = sub.id in activeSetSubIds
                        com.example.kpkn.ui.design.KpknChip(
                            text = sub.name,
                            selected = active,
                            onClick = { viewModel.toggleSubTagForSet(row.key, sub.id) },
                        )
                    }
                }
            }
            // `.quick-effort`: rótulo del modo, cinco valores, Fallo y «…» con la escala completa.
            Row(Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(modeLabel(mode), Modifier.width(25.dp), style = Body.copy(fontSize = 11.sp), color = WizardColors.textFaint)
                effortOptions(mode).forEach { option ->
                    val picked = if (option == null) failure else !failure && effort == option
                    EffortChip(option?.let(::listNumber) ?: "Fallo", picked, !busy,
                        "live-list-effort-${row.key}-${option?.let(::formatDecimal) ?: "failure"}", Modifier.weight(1f)) {
                        failure = option == null
                        effort = option ?: if (mode == IntensityMode.RPE) 10.0 else 0.0
                        error = null
                        persist()
                    }
                }
                EffortChip("…", false, !busy, "live-list-effort-${row.key}-scale", Modifier.weight(1f)) { showScale = true }
            }
            Text(status, Modifier.fillMaxWidth().padding(vertical = 2.dp), style = Body.copy(fontSize = 12.sp),
                color = if (error != null) Color(0xFFFF9B92) else WizardColors.textFaint, textAlign = TextAlign.Center)
            // `.card-actions` del editor: técnica y opciones de la serie, e historial.
            Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) { face = EDITOR_FACE_ADVANCED }
                    .testTag("live-list-open-advanced-${row.key}"),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(KpknLineIcons.Sliders, null, Modifier.size(15.dp), tint = WizardColors.textMuted)
                    Text(" Avanzado", style = Body.copy(fontSize = 12.sp), color = WizardColors.textMuted)
                }
                Row(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) { visualAutoExpand = true; face = EDITOR_FACE_VISUAL }
                    .testTag("live-list-open-visual-${row.key}"),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(KpknLineIcons.Camera, null, Modifier.size(16.dp), tint = WizardColors.textMuted)
                    Text(" Modo visual", style = Body.copy(fontSize = 12.sp), color = WizardColors.textMuted)
                }
                ListIconButton(KpknLineIcons.History, "Historial del ejercicio", { viewModel.showHistoryForExercise(row.exercise) }, size = 17.dp)
            }
            // `.v2-inline-register`: el registro va en la propia serie.
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 5.dp).height(43.dp).clip(RoundedCornerShape(13.dp))
                    .background(if (busy) WizardColors.ctaDisabled else WizardColors.cta)
                    .clickable(enabled = !busy, role = Role.Button) { record() }
                    .testTag("live-list-register-${row.key}"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(KpknLineIcons.Check, null, Modifier.size(15.dp), tint = WizardColors.ctaContent)
                Text(
                    (if (row.completed != null) "  Actualizar serie " else "  Registrar serie ") + row.label,
                    style = Body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    color = WizardColors.ctaContent,
                )
            }
        }
    }

    if (showDetail) {
        val rowExerciseKey = remember(row.exercise) { viewModel.canonicalExerciseKey(row.exercise) }
        val rowTags = uiState.userCreatedTags[rowExerciseKey].orEmpty()
        val rowActiveTagIds = uiState.activeTagsByExercise[row.exercise.id].orEmpty()
        val rowAvailableSubTags = remember(rowTags, rowActiveTagIds) {
            rowTags.filter { it.id in rowActiveTagIds }.flatMap { it.subTags }.ifEmpty {
                rowTags.flatMap { it.subTags }
            }.distinctBy { it.id }
        }
        val rowSubTagSetKey = if (row.side != null) {
            "${row.exercise.id}_${row.setIndex}_${if (row.side == "left" || row.side.equals("L", ignoreCase = true)) "L" else "R"}"
        } else {
            "${row.exercise.id}_${row.setIndex}"
        }
        LiveSetDetailSheet(
            exerciseName = displayWorkoutExerciseName(row.exercise),
            setLabel = row.label,
            completeReps = valueText,
            onCompleteReps = { valueText = it; persist() },
            partials = partials,
            onPartials = { partials = it.coerceAtLeast(0); persist() },
            assisted = assisted,
            onAssisted = { assisted = it.coerceIn(0, valueText.toIntOrNull() ?: it); persist() },
            romOn = rom != null,
            rom = rom,
            onRomToggle = { on ->
                rom = if (on) (rom ?: defaultPlannedRomPercent) else null
                recordedRomTarget = if (on) (recordedRomTarget ?: defaultRomTarget) else null
                persist()
                // Igual que en la tarjeta: el ejercicio registra ROM como si el editor lo dijera, para el resto de la sesión.
                if (on != row.exercise.trackRom) viewModel.setExerciseTrackRom(row.exercise.id, on, saveRomToProgram)
            },
            onRom = { next ->
                val typed = com.example.kpkn.domain.workout.LiveRom.fromTyped(next)
                rom = typed
                if ((recordedRomTarget ?: defaultRomTarget).mode == com.example.kpkn.data.models.RomScaleMode.PERCENT) {
                    recordedRomTarget = com.example.kpkn.data.models.PlannedRomTarget(
                        mode = com.example.kpkn.data.models.RomScaleMode.PERCENT,
                        numericValue = typed,
                    )
                }
                persist()
            },
            saveToProgram = saveRomToProgram,
            onSaveToProgramChange = { toProgram ->
                saveRomToProgram = toProgram
                viewModel.setExerciseTrackRom(row.exercise.id, rom != null, toProgram)
            },
            note = note,
            onNote = { note = it; persist() },
            onDismiss = { showDetail = false },
            showCompleteReps = unit == UnitModeV2.REPS,
            plannedRom = effectivePlannedRom,
            recordedRomTarget = recordedRomTarget,
            onRecordedRomTargetChange = { nextTarget ->
                val previousMode = (recordedRomTarget ?: effectivePlannedRom)?.mode
                    ?: com.example.kpkn.data.models.RomScaleMode.PERCENT
                recordedRomTarget = nextTarget
                rom = com.example.kpkn.domain.workout.RomTargetCatalog.toApproxPercent(nextTarget).coerceIn(10, 100)
                persist()
                if (nextTarget.mode != previousMode) {
                    viewModel.setExerciseTrackRom(row.exercise.id, true, saveRomToProgram, plannedRom = nextTarget)
                }
            },
            availableSubTags = rowAvailableSubTags,
            activeSubTagIds = uiState.activeSubTagsBySetKey[rowSubTagSetKey].orEmpty(),
            onToggleSubTag = { subTagId -> viewModel.toggleSubTagForSet(rowSubTagSetKey, subTagId) },
        )
    }
    if (showScale) {
        // «Esfuerzo realizado» del prototipo: RIR o RPE, la rejilla completa, «Otro valor…», «Llegué al fallo» y «Dejar sin informar».
        // Elegir un valor no cierra la hoja.
        val values = if (mode == IntensityMode.RPE) {
            (0..5).map { it.toDouble() } + (12..20).map { it / 2.0 }
        } else (10 downTo 0).map { it.toDouble() }
        var custom by remember(row.key, mode) { mutableStateOf("") }
        LiveSheet(title = "Esfuerzo realizado", onDismiss = { showScale = false }, tag = "live-list-effort-sheet") {
            LiveSheetSubtitle("El objetivo del plan es una referencia. Selecciona lo que hiciste.")
            LiveSheetSegmented(listOf(IntensityMode.RIR to "RIR", IntensityMode.RPE to "RPE"), mode, { picked ->
                if (picked != mode) {
                    mode = picked; effort = null; failure = false; persist()
                    viewModel.setExerciseEffortMetricOverride(row.exercise.id, picked)
                }
            })
            LiveSheetNumberGrid(values.map { it to listNumber(it) }, { !failure && effort == it }, { picked ->
                failure = false; effort = picked; error = null; persist()
            }, tagPrefix = "live-list-effort-scale", marked = { plannedEffort(row.planned, mode) == it })
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom) {
                LiveSheetLabeledField("Otro valor…", custom, { custom = it }, Modifier.weight(1f), keyboardType = KeyboardType.Decimal,
                    tag = "live-list-effort-custom")
                LiveSheetSecondary("Aplicar valor", {
                    val parsed = parseDecimal(custom)
                    val max = 10.0
                    if (parsed != null && parsed >= 0.0 && parsed <= max) {
                        failure = false; effort = parsed; error = null; persist()
                    } else {
                        error = "Escribe un valor de 0 a 10."
                    }
                }, Modifier.weight(1f), tag = "live-list-effort-apply")
            }
            LiveSheetSecondary("Llegué al fallo", {
                failure = true; effort = if (mode == IntensityMode.RPE) 10.0 else 0.0; error = null; persist()
            }, Modifier.padding(top = 10.dp))
            LiveSheetTextAction("Dejar sin informar", {
                failure = false; effort = null; persist()
            })
        }
    }
}

private fun plannedEffort(set: ExerciseSet, mode: IntensityMode): Double? =
    if (mode == IntensityMode.RPE) set.targetRPE else set.targetRIR?.toDouble()

@Composable
private fun ListMetricField(
    value: String,
    onChange: (String) -> Unit,
    style: TextStyle,
    modifier: Modifier,
    tag: String,
    description: String,
    enabled: Boolean,
    placeholder: String? = null,
    decimal: Boolean = true,
    allowColon: Boolean = false,
    contextValues: List<Pair<String, String>> = emptyList(),
    activeContextIndex: Int? = null,
    fields: List<WorkoutKeyboardField> = emptyList(),
    onApplyFields: ((List<String>) -> Unit)? = null,
    allowCustomLoadStep: Boolean = false,
    loadStepKg: Double = 2.5,
    onLoadStepKgChange: ((Double) -> Unit)? = null,
    initialMode: LiveInputDockMode = LiveInputDockMode.LENS,
    onModeChange: ((LiveInputDockMode) -> Unit)? = null,
) {
    var keyboardOpen by remember(tag) { mutableStateOf(false) }
    WorkoutNumericTriggerBox(
        value = value,
        enabled = enabled,
        description = description,
        onOpen = { keyboardOpen = true },
        modifier = modifier,
        tag = tag,
        onSetText = onChange,
    ) {
        BasicTextField(
            value = value,
            onValueChange = {},
            enabled = enabled,
            readOnly = true,
            textStyle = style,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = if (allowColon) KeyboardType.Ascii else if (decimal) KeyboardType.Decimal else KeyboardType.Number),
            cursorBrush = SolidColor(WizardColors.text),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty() && placeholder != null) Text(placeholder, style = style.copy(color = WizardColors.textFaint))
                    inner()
                }
            },
        )
    }
    if (keyboardOpen) WorkoutNumericKeyboardDialog(
        title = description,
        initialValue = value,
        allowDecimal = decimal,
        allowColon = allowColon,
        contextValues = contextValues,
        activeContextIndex = activeContextIndex,
        fields = fields,
        initialFieldIndex = activeContextIndex ?: 0,
        initialMode = initialMode,
        showFieldTabs = fields.size > 1,
        allowCustomLoadStep = allowCustomLoadStep,
        loadStepKg = loadStepKg,
        onLoadStepKgChange = onLoadStepKgChange,
        onApplyFields = onApplyFields,
        onDismiss = { keyboardOpen = false },
        onApply = onChange,
        onModeChange = onModeChange,
    )
}

/** `.mini-stepper button`: 32 × 36, radio 10, blanco al 2 %. */
@Composable
private fun MiniStep(icon: ImageVector, description: String, enabled: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 32.dp, height = 36.dp).clip(RoundedCornerShape(10.dp)).background(ListChipFill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }.testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(13.dp), tint = WizardColors.text) }
}

/** `.quick-effort button`: 35 dp, radio 9; el elegido, en tinta. */
@Composable
private fun EffortChip(label: String, selected: Boolean, enabled: Boolean, testTag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(35.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) WizardColors.text else ListChipFill)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = Body.copy(fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = if (selected) Color(0xFF111111) else WizardColors.textMuted,
            maxLines = 1,
        )
    }
}

private fun rowType(set: ExerciseSet): String = when {
    set.purpose == SetPurpose.AMRAP -> "AMRAP"
    set.purpose == SetPurpose.CALIBRATOR -> "Calibrador"
    set.advancedTechnique == null -> "Efectiva"
    else -> when (set.advancedTechnique.lowercase(Locale.US)) {
        "drop", "dropset", "drop_set", "drop-set" -> "Drop-set"
        "pause", "restpause", "rest_pause", "rest-pause" -> "Rest-pause"
        "myo", "myoreps", "myo_reps", "myo-reps" -> "Myo-reps"
        else -> set.advancedTechnique
    }
}

/**
 * La cifra de la fila: «100 kg × 8» (carga × cantidad, pedido del usuario del 29-oct: la carga siempre dice que son kilos), «— kg × 8» sin
 * carga y la unidad si no son repeticiones. Coma decimal es-CL.
 */
private fun rowValue(row: ListSetRow, uiState: WorkoutUiState): androidx.compose.ui.text.AnnotatedString {
    val quantity = listRowQuantity(row)
    val load = if (row.completed != null && !row.completed.skipped) row.completed.weight
        else liveListDisplayedRow(row, uiState).planned.weight ?: row.planned.weight
    return listDose(load, quantity.first, quantity.second)
}

private fun listRowQuantity(row: ListSetRow): Pair<String, String?> {
    val unit = liveSetUnitMode(row.exercise, row.planned)
    val completed = row.completed?.takeIf { !it.skipped }
    if (completed != null) return when (unit) {
        UnitModeV2.TIME -> (completed.timeSeconds ?: completed.reps.takeIf { it > 0 })?.toString()?.let { it to "s" } ?: ("—" to "s")
        UnitModeV2.DISTANCE -> completedLiveQuantity(completed, unit)?.let { listNumber(it) to "m" } ?: ("—" to "m")
        UnitModeV2.CUSTOM -> (completed.recordedPayloadV3?.actualValue ?: completed.homologatedResultV3?.actualValue
            ?: completed.reps.takeIf { it > 0 }?.toDouble())?.let { listNumber(it) to row.exercise.customUnit?.takeIf { label -> label.isNotBlank() } }
            ?: ("—" to row.exercise.customUnit?.takeIf { it.isNotBlank() })
        UnitModeV2.REPS -> completed.reps.takeIf { it > 0 }?.toString()?.let { it to null } ?: ("—" to null)
    }
    val set = row.planned
    val apre = liveListApreSetPresentation(row.exercise, set.id)
    return when (unit) {
        UnitModeV2.TIME -> (set.targetDuration?.toString() ?: set.plannedTargetV2?.takeIf { it > 0.0 }?.let(::listNumber) ?: "—") to "s"
        UnitModeV2.DISTANCE -> (set.plannedTargetV2?.takeIf { it > 0.0 }?.let(::listNumber) ?: "—") to "m"
        UnitModeV2.CUSTOM -> (set.plannedTargetV2?.takeIf { it > 0.0 }?.let(::listNumber) ?: "—") to row.exercise.customUnit?.takeIf { it.isNotBlank() }
        UnitModeV2.REPS -> (if (apre != null && apre.ordinal in 3..4) "${apre.xrmReps}+"
            else set.effectiveRepRangeForSide(row.side)?.format() ?: set.plannedTargetV2?.let(::listNumber) ?: "—") to null
    }
}

internal fun performedEffort(completed: CompletedSet?): String {
    if (completed == null) return "—"
    if (completed.isFailure) return "Fallo"
    completed.rir?.let { return "RIR $it" }
    completed.rpe?.let { return "RPE ${listNumber(it)}" }
    return "—"
}

private fun effortModeOf(set: ExerciseSet): IntensityMode = when (set.intensityMode) {
    IntensityMode.RPE, IntensityMode.RIR -> set.intensityMode
    null -> if (set.targetRPE != null) IntensityMode.RPE else IntensityMode.RIR
    else -> IntensityMode.RIR
}

private fun modeLabel(mode: IntensityMode): String = if (mode == IntensityMode.RPE) "RPE" else "RIR"

/** RIR 4→0 + Fallo; RPE 6→10 + Fallo. `null` representa el fallo muscular. */
internal fun effortOptions(mode: IntensityMode): List<Double?> =
    if (mode == IntensityMode.RPE) listOf(6.0, 7.0, 8.0, 9.0, 10.0, null)
    else listOf(4.0, 3.0, 2.0, 1.0, 0.0, null)

internal fun initialEffortValue(row: ListSetRow, mode: IntensityMode): Double? {
    val completed = row.completed ?: return null
    if (completed.isFailure) return if (mode == IntensityMode.RPE) 10.0 else 0.0
    return if (mode == IntensityMode.RPE) completed.rpe ?: completed.actualIntensityValue else completed.rir?.toDouble() ?: completed.actualIntensityValue
}

private fun initialWeight(
    row: ListSetRow,
    suggestedWeightKg: Double? = null,
    canInheritAuthored: Boolean = true,
): String =
    row.completed?.originalLoad?.takeIf { it > 0.0 }?.let(::listNumber)
        ?: row.completed?.weight?.takeIf { it > 0.0 }?.let(::listNumber)
        ?: suggestedWeightKg?.takeIf { it > 0.0 }?.let(::listNumber)
        ?: row.planned.weight?.takeIf { it > 0.0 && canInheritAuthored }?.let(::listNumber)
        ?: ""

private fun initialValue(row: ListSetRow): String {
    val unit = liveSetUnitMode(row.exercise, row.planned)
    return row.completed?.let { completedLiveQuantity(it, unit)?.toLiveNumberString() }
        ?: when (unit) {
            UnitModeV2.TIME -> row.planned.targetDuration?.toString() ?: row.planned.plannedTargetV2?.toLiveNumberString()
            UnitModeV2.REPS -> row.planned.effectiveTargetRepsForSide(row.side)?.toString() ?: row.planned.plannedTargetV2?.toLiveNumberString()
            else -> row.planned.plannedTargetV2?.toLiveNumberString()
        }.orEmpty()
}

private fun weightOrPlanned(row: ListSetRow, weightText: String): Double =
    parseDecimal(weightText) ?: row.planned.weight ?: 0.0

private fun planSummary(set: ExerciseSet, side: String? = null): String {
    val value = when (set.unitModeV2) {
        UnitModeV2.TIME -> set.targetDuration?.let { "$it s" } ?: set.plannedTargetV2?.let { "${formatDecimal(it)} s" }
        UnitModeV2.DISTANCE -> set.plannedTargetV2?.let { "${formatDecimal(it)} m" } ?: set.targetDuration?.let { "$it s" }
        else -> set.effectiveRepRangeForSide(side)?.let { "${it.format()} reps" } ?: set.plannedTargetV2?.let(::formatDecimal)
    }
    val effort = set.targetRIR?.let { " · RIR $it" } ?: set.targetRPE?.let { " · RPE ${formatDecimal(it)}" } ?: ""
    return when {
        set.weight != null && set.weight > 0.0 && value != null -> "${formatDecimal(set.weight)} × $value$effort"
        set.weight != null && set.weight > 0.0 -> "${formatDecimal(set.weight)} kg$effort"
        value != null -> value + effort
        else -> "Serie"
    }
}

private fun recordedSummary(row: ListSetRow): String {
    val completed = row.completed ?: return "Sin historial"
    val weight = completed.weight.takeIf { it > 0.0 }?.let { "${formatDecimal(it)} × " }.orEmpty()
    val value = completed.reps.takeIf { it > 0 }?.toString()
        ?: completed.timeSeconds?.let { "$it s" }
        ?: completed.distanceKm?.let { "${formatDecimal(it)} km" }
        ?: "—"
    val effort = completed.rir?.let { " · RIR $it" } ?: completed.rpe?.let { " · RPE ${formatDecimal(it)}" } ?: ""
    return weight + value + effort
}

private fun parseDecimal(raw: String): Double? =
    raw.trim().replace(',', '.').toDoubleOrNull()

internal fun formatDecimal(value: Double): String = value.toLiveNumberString().replace(',', '.')

private const val EDITOR_FACE_FRONT = "front"
private const val EDITOR_FACE_ADVANCED = "advanced"
private const val EDITOR_FACE_VISUAL = "visual"

private fun unitLabel(unit: UnitModeV2): String = when (unit) {
    UnitModeV2.TIME -> "s"
    UnitModeV2.DISTANCE -> "m"
    else -> "reps"
}

/** Lo que el anfitrión pasa a «Modo visual» del editor en línea (lo mismo que recibe la tarjeta). */
internal data class ListEditorMedia(
    val videoAnalysisBySetKey: Map<String, SetVideoAnalysisUi> = emptyMap(),
    val onOpenAnalysis: ((String) -> Unit)? = null,
    val onRetryAnalysis: ((String) -> Unit)? = null,
    val techniqueVideoSettings: com.example.kpkn.data.models.TechniqueVideoSettings = com.example.kpkn.data.models.TechniqueVideoSettings(),
)

private fun isCardioExercise(exercise: Exercise): Boolean = cardioDetailsOrNull(exercise) != null

/** El bloque de cardio en Lista: icono, nombre en Syne, «Cardio · 40 min · 9 pasos · Z2 → Z4», el perfil y el botón a su espacio. */
@Composable
private fun ListCardioBlock(exercise: Exercise, done: Boolean, onOpen: () -> Unit) {
    val details = cardioDetailsOrNull(exercise) ?: return
    val steps = remember(details) { cardioSteps(details) }
    val zones = steps.map { it.zone }
    Column(
        Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF111111))
            .border(1.dp, Color(0x10FFFFFF), RoundedCornerShape(24.dp)).padding(16.dp).testTag("live-list-cardio-${exercise.id}"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x0CFFFFFF)), contentAlignment = Alignment.Center) {
                Icon(cardioTypeIcon(details.type), null, Modifier.size(22.dp), tint = WizardColors.text)
            }
            Column(Modifier.weight(1f)) {
                Text(displayWorkoutExerciseName(exercise), style = SyneValue.copy(fontSize = 16.sp, lineHeight = 21.sp), color = WizardColors.text)
                Text(
                    listOfNotNull(
                        "Cardio",
                        "${details.effectiveDurationSeconds() / 60} min".takeIf { details.effectiveDurationSeconds() > 0 },
                        "${steps.size} ${if (steps.size == 1) "paso" else "pasos"}",
                        if (zones.isNotEmpty()) "Z${zones.minOrNull()} → Z${zones.maxOrNull()}" else null,
                    ).joinToString(" · "),
                    Modifier.padding(top = 3.dp), style = Body.copy(fontSize = 12.5.sp), color = WizardColors.textFaint,
                )
            }
        }
        CardioProfile(steps, -1, 0f, Modifier.padding(top = 12.dp))
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).height(50.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (done) Color(0x14FFFFFF) else WizardColors.cta)
                .clickable(role = Role.Button, onClick = onOpen).testTag("live-list-cardio-open-${exercise.id}"),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (done) KpknLineIcons.Check else KpknLineIcons.Play, null, Modifier.size(16.dp), tint = if (done) WizardColors.text else WizardColors.ctaContent)
            Text(if (done) "  Cardio registrado · abrir" else "  Empezar cardio", style = Body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = if (done) WizardColors.text else WizardColors.ctaContent)
        }
    }
}
