package com.example.kpkn.screens.sessioneditor

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.kpkn.screens.onboarding.design.wizardReducedMotion
import com.example.kpkn.screens.sessioneditor.components.EdRemoval
import com.example.kpkn.screens.sessioneditor.components.LocalEdRemoval
import com.example.kpkn.screens.sessioneditor.frame.EdMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SessionPart
import com.example.kpkn.data.models.cardioPart
import com.example.kpkn.data.models.hasCardioPart
import com.example.kpkn.data.models.isCardioPart
import com.example.kpkn.data.models.supersetGroupRefOrLegacyId
import com.example.kpkn.domain.exercises.resolveCatalogInfoForDisplay
import com.example.kpkn.screens.sessioneditor.components.EdFooterLink
import com.example.kpkn.screens.sessioneditor.components.EdFooterPill
import com.example.kpkn.screens.sessioneditor.components.ExerciseEditorCard
import com.example.kpkn.screens.sessioneditor.components.GroupEditorCard
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.entreno.SymbolPalette
import com.example.kpkn.screens.sessioneditor.components.CardioEmptyModule
import com.example.kpkn.screens.sessioneditor.components.CardioSpaceLabel
import com.example.kpkn.screens.sessioneditor.components.SessionEditorEmptyState
import com.example.kpkn.screens.sessioneditor.components.SessionEditorSpace
import com.example.kpkn.screens.sessioneditor.components.SessionEditorSpaceOption
import com.example.kpkn.screens.sessioneditor.components.SupersetGroupEditorCard
import com.example.kpkn.screens.sessioneditor.design.SessionEditorDashedAddButton
import com.example.kpkn.screens.sessioneditor.design.SessionEditorOutsideDropZone
import com.example.kpkn.screens.sessioneditor.design.SessionExerciseUndoNotice
import com.example.kpkn.screens.sessioneditor.design.SessionGroupLabel
import com.example.kpkn.screens.sessioneditor.design.SessionModuleEdge
import com.example.kpkn.screens.sessioneditor.design.SessionModuleSlot
import com.example.kpkn.ui.components.icons.KpknLineIcons
import com.example.kpkn.ui.design.KpknSecondaryPill
import com.example.kpkn.ui.design.KpknSurface
import com.example.kpkn.ui.design.KpknTextAction
import com.example.kpkn.ui.design.KpknType
import com.example.kpkn.data.models.CardioType
import com.example.kpkn.domain.cardio.CardioTypeHistory
import com.example.kpkn.data.models.SupersetGroup

/**
 * Pinta un ítem de la lista. Cada grupo, el espacio de cardio y los ejercicios sueltos son módulos (SESSION_EDITOR_R1 §3): cada ítem
 * pinta su trozo del módulo con el borde que le da [SessionListItem] y no lleva color de grupo.
 */
@Composable
private fun rememberTagsForExercise(
    viewModel: SessionEditorViewModel,
): (Exercise) -> List<com.example.kpkn.data.models.WorkoutTag> {
    val workoutTagsMap by viewModel.workoutTags.collectAsStateWithLifecycle()
    return remember(workoutTagsMap, viewModel) {
        { target -> viewModel.workoutTagsForExercise(target) }
    }
}

@Composable
internal fun SessionEditorListItem(
    listItem: SessionListItem,
    session: Session,
    groupedParts: List<SessionPart>,
    uiState: SessionEditorUiState,
    exerciseInfoById: Map<String, ExerciseMuscleInfo>,
    dragController: SessionEditorDragController,
    draggingExerciseId: String?,
    exerciseDropTargetKey: String?,
    exerciseDropTargetPartId: String?,
    exerciseDropTargetIndex: Int?,
    exerciseDropTargetGroupId: String? = null,
    draggingExercisePartId: String? = null,
    dropPlan: SessionEditorDropPlan? = null,
    draggingPartId: String?,
    partDropTargetId: String?,
    pendingAutoExpandExerciseId: String?,
    onPendingAutoExpandHandled: (String) -> Unit,
    onLooseBoundsReport: (Rect) -> Unit,
    onStrengthAddActionsBoundsReport: (Rect) -> Unit = onLooseBoundsReport,
    onPartContentBoundsReport: (String, Rect) -> Unit,
    beginExerciseDrag: (String, String, Offset) -> Unit,
    updateExerciseDrag: (Offset) -> Unit,
    endExerciseDrag: () -> Unit,
    cancelExerciseDrag: () -> Unit = {},
    beginPartDrag: (String, Rect?, Offset?) -> Unit,
    cancelPartDrag: () -> Unit = {},
    projectedShiftFor: (String, Int, String) -> Float,
    viewModel: SessionEditorViewModel,
    expandedExerciseIds: Set<String> = emptySet(),
    onExerciseExpandedChange: (String, Boolean) -> Unit = { _, _ -> },
    /** Pulido v1 · EDITOR · A2: el movimiento de la lista (`animateItem`): las filas suben al borrar una y se apartan al soltar una ordenada. */
    itemModifier: Modifier = Modifier,
) {
    val supersetGroupsById = remember(session.supersetGroups) {
        session.supersetGroups.associateBy { it.id }
    }
    val workoutTagsMap by viewModel.workoutTags.collectAsStateWithLifecycle()
    val tagsForExercise: (Exercise) -> List<com.example.kpkn.data.models.WorkoutTag> = remember(workoutTagsMap) {
        { target -> viewModel.workoutTagsForExercise(target) }
    }
    // El ejercicio cuyo borrado espera el «Deshacer» (ER1b): su fila se cambia por el aviso mientras tanto.
    val pendingRemovalId = uiState.pendingExerciseRemoval?.exerciseId
    // Durante un arrastre, el módulo de destino (si no es el de origen) lleva el filete en tinta y la superserie de destino, el suyo (ED-A · A3).
    fun moduleIsDropTarget(partId: String): Boolean =
        draggingExerciseId != null && exerciseDropTargetPartId == partId && draggingExercisePartId != partId
    val supersetDropTargetId = exerciseDropTargetGroupId.takeIf { draggingExerciseId != null }
    val canShowExerciseIndicator = draggingExerciseId != null &&
        (dropPlan == null || (dropPlan.kind != SessionEditorDropKind.NONE && dropPlan.kind != SessionEditorDropKind.INVALID))
    when (listItem) {
        is SessionListItem.PartHeader -> {
            val part = groupedParts.firstOrNull { it.id == listItem.partId } ?: return
            val isDropTargetBefore = partDropTargetId == "BEFORE_${part.id}" && draggingPartId != part.id
            val isCollapsed = part.id in uiState.collapsedPartIds
            val isDropTargetAfter = partDropTargetId == "AFTER_${part.id}" && draggingPartId != part.id && isCollapsed
            val isExerciseDropOnCollapsedPart = isCollapsed &&
                canShowExerciseIndicator &&
                exerciseDropTargetPartId == part.id &&
                exerciseDropTargetGroupId == null

            Column(modifier = itemModifier.fillMaxWidth()) {
                if (isDropTargetBefore) {
                    SessionEditorDropIndicator(
                        visible = true,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
                SessionModuleSlot(edge = listItem.edge, highlighted = moduleIsDropTarget(part.id), dividerVisible = draggingExerciseId == null) {
                    GroupEditorCard(
                        part = part,
                        collapsed = isCollapsed,
                        onToggleCollapse = { viewModel.togglePartCollapsed(part.id) },
                        onRename = { viewModel.updatePartName(part.id, it) },
                        onRemove = { keepExercises -> viewModel.removePart(part.id, keepExercises) },
                        isDragging = draggingPartId == part.id,
                        isDropTarget = isDropTargetBefore,
                        onBoundsChange = { rect -> dragController.registerPartBoundsDuringDrag(part.id, rect) },
                        onDragStart = { grabRect, pointerWindow -> beginPartDrag(part.id, grabRect, pointerWindow) },
                        onDrag = { deltaY -> dragController.updatePartDrag(deltaY, groupedParts) },
                        onDragEnd = {
                            dragController.endPartDrag(groupedParts) { partId, index ->
                                viewModel.movePartToIndex(partId, index)
                            }
                        },
                        onDragCancel = cancelPartDrag,
                        gripRegistrationKey = "part-header|${part.id}",
                        gripTarget = SessionEditorDragTarget.Part(part.id),
                        // D9 · el grupo de movilidad de la sesión se edita en su sitio.
                        onOpenPartMobility = { viewModel.openPartMobilityPicker(part.id) },
                        onUpdatePartMobility = { mobilityId, transform ->
                            viewModel.updatePartMobility(part.id, mobilityId, transform)
                        },
                        onRemovePartMobility = { mobilityId ->
                            viewModel.removeMobilityFromPart(part.id, mobilityId)
                        },
                        onMovePartMobility = { mobilityId, delta ->
                            viewModel.moveMobilityInPart(part.id, mobilityId, delta)
                        },
                        onUpdatePartMobilityConfig = { config ->
                            viewModel.updatePartMobilityConfig(part.id, config)
                        },
                    )
                }
                if (isDropTargetAfter || isExerciseDropOnCollapsedPart) {
                    SessionEditorDropIndicator(
                        visible = true,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }

        is SessionListItem.LooseExercise -> {
            val exercise = session.exercises.firstOrNull { it.id == listItem.exerciseId } ?: return
            val isLooseInsertBefore = canShowExerciseIndicator &&
                exerciseDropTargetPartId == "__loose__" &&
                exerciseDropTargetGroupId == null &&
                exerciseDropTargetIndex == listItem.indexInLoose &&
                draggingExerciseId != exercise.id

            Column(
                modifier = itemModifier
                    .fillMaxWidth()
                    .onGloballyPositioned { onLooseBoundsReport(it.boundsInWindow()) },
            ) {
                SessionEditorDropIndicator(visible = isLooseInsertBefore)
                SessionModuleSlot(edge = listItem.edge, highlighted = moduleIsDropTarget("__loose__"), dividerVisible = draggingExerciseId == null) {
                    LooseExerciseItem(
                        exercise = exercise,
                        index = listItem.indexInLoose,
                        exercises = session.exercises,
                        session = session,
                        cardioHistoryByType = uiState.cardioHistoryByType,
                        exerciseInfoById = exerciseInfoById,
                        competitionMovementIds = uiState.competitionMovementIds,
                        programCandidatesList = uiState.allProgramExerciseCandidates,
                        draggingExerciseId = draggingExerciseId,
                        exerciseDropTargetKey = exerciseDropTargetKey,
                        exerciseDropTargetPartId = exerciseDropTargetPartId,
                        exerciseDropTargetIndex = exerciseDropTargetIndex,
                        exerciseBounds = dragController.exerciseBounds,
                        dragController = dragController,
                        pendingAutoExpandExerciseId = pendingAutoExpandExerciseId,
                        onPendingAutoExpandHandled = onPendingAutoExpandHandled,
                        beginExerciseDrag = beginExerciseDrag,
                        updateExerciseDrag = updateExerciseDrag,
                        endExerciseDrag = endExerciseDrag,
                        cancelExerciseDrag = cancelExerciseDrag,
                        projectedShiftFor = projectedShiftFor,
                        viewModel = viewModel,
                        shiftYForBounds = 0f,
                        pendingRemovalId = pendingRemovalId,
                        expanded = exercise.id in expandedExerciseIds,
                        onExpandedChange = { open -> onExerciseExpandedChange(exercise.id, open) },
                    )
                }
            }
        }

        is SessionListItem.PartExercise -> {
            val part = groupedParts.firstOrNull { it.id == listItem.partId } ?: return
            val exercise = part.exercises.firstOrNull { it.id == listItem.exerciseId } ?: return
            val isPartInsertBefore = canShowExerciseIndicator &&
                exerciseDropTargetPartId == part.id &&
                exerciseDropTargetGroupId == null &&
                exerciseDropTargetIndex == listItem.indexInPart &&
                draggingExerciseId != exercise.id

            Column(
                modifier = itemModifier
                    .fillMaxWidth()
                    .onGloballyPositioned { onPartContentBoundsReport(part.id, it.boundsInWindow()) },
            ) {
                SessionEditorDropIndicator(visible = isPartInsertBefore)
                SessionModuleSlot(edge = listItem.edge, highlighted = moduleIsDropTarget(part.id), dividerVisible = draggingExerciseId == null) {
                    PartExerciseItem(
                        exercise = exercise,
                        part = part,
                        index = listItem.indexInPart,
                        session = session,
                        cardioHistoryByType = uiState.cardioHistoryByType,
                        exerciseInfoById = exerciseInfoById,
                        competitionMovementIds = uiState.competitionMovementIds,
                        programCandidatesList = uiState.allProgramExerciseCandidates,
                        draggingExerciseId = draggingExerciseId,
                        exerciseDropTargetKey = exerciseDropTargetKey,
                        exerciseDropTargetPartId = exerciseDropTargetPartId,
                        exerciseDropTargetIndex = exerciseDropTargetIndex,
                        exerciseBounds = dragController.exerciseBounds,
                        dragController = dragController,
                        pendingAutoExpandExerciseId = pendingAutoExpandExerciseId,
                        onPendingAutoExpandHandled = onPendingAutoExpandHandled,
                        beginExerciseDrag = beginExerciseDrag,
                        updateExerciseDrag = updateExerciseDrag,
                        endExerciseDrag = endExerciseDrag,
                        cancelExerciseDrag = cancelExerciseDrag,
                        projectedShiftFor = projectedShiftFor,
                        viewModel = viewModel,
                        shiftYForBounds = 0f,
                        pendingRemovalId = pendingRemovalId,
                        expanded = exercise.id in expandedExerciseIds,
                        onExpandedChange = { open -> onExerciseExpandedChange(exercise.id, open) },
                    )
                }
            }
        }

        is SessionListItem.LooseSuperset -> {
            val supersetGroup = supersetGroupsById[listItem.groupId] ?: return
            val supersetMembers = listItem.memberIds.mapNotNull { id ->
                session.exercises.firstOrNull { it.id == id }
            }
            if (supersetMembers.size < 2) return
            val isLooseSupersetInsertBefore = canShowExerciseIndicator &&
                exerciseDropTargetPartId == "__loose__" &&
                exerciseDropTargetGroupId == null &&
                exerciseDropTargetIndex == listItem.indexInLoose &&
                draggingExerciseId != null &&
                supersetMembers.none { it.id == draggingExerciseId }

            Column(
                modifier = itemModifier
                    .fillMaxWidth()
                    .onGloballyPositioned { onLooseBoundsReport(it.boundsInWindow()) },
            ) {
                SessionEditorDropIndicator(visible = isLooseSupersetInsertBefore)
                SessionModuleSlot(edge = listItem.edge, highlighted = moduleIsDropTarget("__loose__"), dividerVisible = draggingExerciseId == null) {
                    LooseSupersetItem(
                        supersetGroup = supersetGroup,
                        supersetMembers = supersetMembers,
                        index = listItem.indexInLoose,
                        exercises = session.exercises,
                        session = session,
                        exerciseInfoById = exerciseInfoById,
                        competitionMovementIds = uiState.competitionMovementIds,
                        programCandidatesList = uiState.allProgramExerciseCandidates,
                        draggingExerciseId = draggingExerciseId,
                        exerciseDropTargetKey = exerciseDropTargetKey,
                        exerciseDropTargetPartId = exerciseDropTargetPartId,
                        exerciseDropTargetIndex = exerciseDropTargetIndex,
                        exerciseBounds = dragController.exerciseBounds,
                        dragController = dragController,
                        pendingAutoExpandExerciseId = pendingAutoExpandExerciseId,
                        onPendingAutoExpandHandled = onPendingAutoExpandHandled,
                        beginExerciseDrag = beginExerciseDrag,
                        updateExerciseDrag = updateExerciseDrag,
                        endExerciseDrag = endExerciseDrag,
                        cancelExerciseDrag = cancelExerciseDrag,
                        projectedShiftFor = projectedShiftFor,
                        viewModel = viewModel,
                        shiftYForBounds = 0f,
                        collapsedPartIds = uiState.collapsedPartIds,
                        isSupersetDropTarget = canShowExerciseIndicator && supersetDropTargetId == supersetGroup.id,
                        showMemberDropIndicator = canShowExerciseIndicator && supersetDropTargetId == supersetGroup.id,
                        pendingRemovalId = pendingRemovalId,
                        expandedExerciseIds = expandedExerciseIds,
                        onExerciseExpandedChange = onExerciseExpandedChange,
                    )
                }
            }
        }

        is SessionListItem.PartSuperset -> {
            val part = groupedParts.firstOrNull { it.id == listItem.partId } ?: return
            val supersetGroup = supersetGroupsById[listItem.groupId] ?: return
            val supersetMembers = listItem.memberIds.mapNotNull { id ->
                part.exercises.firstOrNull { it.id == id }
            }
            if (supersetMembers.size < 2) return
            val isPartSupersetInsertBefore = canShowExerciseIndicator &&
                exerciseDropTargetPartId == part.id &&
                exerciseDropTargetGroupId == null &&
                exerciseDropTargetIndex == listItem.indexInPart &&
                draggingExerciseId != null &&
                supersetMembers.none { it.id == draggingExerciseId }

            Column(
                modifier = itemModifier
                    .fillMaxWidth()
                    .onGloballyPositioned { onPartContentBoundsReport(part.id, it.boundsInWindow()) },
            ) {
                SessionEditorDropIndicator(visible = isPartSupersetInsertBefore)
                SessionModuleSlot(edge = listItem.edge, highlighted = moduleIsDropTarget(part.id), dividerVisible = draggingExerciseId == null) {
                    PartSupersetItem(
                        supersetGroup = supersetGroup,
                        supersetMembers = supersetMembers,
                        part = part,
                        index = listItem.indexInPart,
                        session = session,
                        exerciseInfoById = exerciseInfoById,
                        competitionMovementIds = uiState.competitionMovementIds,
                        programCandidatesList = uiState.allProgramExerciseCandidates,
                        draggingExerciseId = draggingExerciseId,
                        exerciseDropTargetKey = exerciseDropTargetKey,
                        exerciseDropTargetPartId = exerciseDropTargetPartId,
                        exerciseDropTargetIndex = exerciseDropTargetIndex,
                        exerciseBounds = dragController.exerciseBounds,
                        dragController = dragController,
                        pendingAutoExpandExerciseId = pendingAutoExpandExerciseId,
                        onPendingAutoExpandHandled = onPendingAutoExpandHandled,
                        beginExerciseDrag = beginExerciseDrag,
                        updateExerciseDrag = updateExerciseDrag,
                        endExerciseDrag = endExerciseDrag,
                        cancelExerciseDrag = cancelExerciseDrag,
                        projectedShiftFor = projectedShiftFor,
                        viewModel = viewModel,
                        shiftYForBounds = 0f,
                        collapsedPartIds = uiState.collapsedPartIds,
                        isSupersetDropTarget = canShowExerciseIndicator && supersetDropTargetId == supersetGroup.id,
                        showMemberDropIndicator = canShowExerciseIndicator && supersetDropTargetId == supersetGroup.id,
                        pendingRemovalId = pendingRemovalId,
                        expandedExerciseIds = expandedExerciseIds,
                        onExerciseExpandedChange = onExerciseExpandedChange,
                    )
                }
            }
        }

        is SessionListItem.LooseEndGap -> {
            val isDropTargetAtEndOfLoose = canShowExerciseIndicator &&
                exerciseDropTargetPartId == "__loose__" &&
                exerciseDropTargetGroupId == null &&
                exerciseDropTargetIndex != null &&
                exerciseDropTargetIndex >= session.exercises.size
            SessionEditorDropIndicator(
                visible = isDropTargetAtEndOfLoose,
                modifier = Modifier.padding(vertical = 2.dp),
            )
            // Sin ejercicios sueltos, «Sin grupo» no tiene sitio donde verse: su señal aparece sobre el primer grupo (ED-A · A3).
            SessionEditorOutsideDropZone(
                visible = draggingExerciseId != null &&
                    session.exercises.isEmpty() &&
                    dropPlan?.kind == SessionEditorDropKind.OUT_OF_GROUP,
            )
        }

        is SessionListItem.PartAddExercise -> {
            val part = groupedParts.firstOrNull { it.id == listItem.partId } ?: return
            val displayName = part.name.trim().ifBlank { "este grupo" }
            val isCardioSpace = part.isCardioPart()
            val isDropTargetAtEnd = canShowExerciseIndicator &&
                exerciseDropTargetPartId == part.id &&
                exerciseDropTargetGroupId == null &&
                exerciseDropTargetIndex != null &&
                exerciseDropTargetIndex >= part.exercises.size
            SessionEditorDropIndicator(
                visible = isDropTargetAtEnd,
                modifier = Modifier.padding(vertical = 2.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned {
                        val rect = it.boundsInWindow()
                        dragController.registerPartFooterBounds(part.id, rect)
                        onPartContentBoundsReport(part.id, rect)
                    },
            ) {
                SessionModuleSlot(edge = listItem.edge, highlighted = moduleIsDropTarget(part.id), dividerVisible = draggingExerciseId == null) {
                    if (isCardioSpace) {
                        KpknTextAction(
                            text = "Añadir cardio",
                            onClick = { viewModel.openCardioPicker(part.id) },
                            // Mismo borde que «Añadir ejercicio» (ER1f).
                            modifier = Modifier.padding(horizontal = 16.dp),
                            leadingIcon = KpknLineIcons.Plus,
                        )
                    } else {
                        // ED-A · A1: el recuadro de trazos de Main, «+ Añadir a Principal».
                        SessionEditorDashedAddButton(
                            text = "Añadir a $displayName",
                            onClick = { viewModel.openPicker(part.id) },
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp),
                        )
                    }
                }
            }
            val isDropTargetAfter = partDropTargetId == "AFTER_${part.id}" && draggingPartId != part.id
            if (isDropTargetAfter) {
                SessionEditorDropIndicator(
                    visible = true,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }

        SessionListItem.StrengthAddActions -> {
            val isEmptySession = session.exercises.isEmpty() &&
                session.parts.none { !it.isUncategorizedPart() }
            // ED-A · A2: Fuerza y Cardio son los dos espacios de una sesión. La persona entrena uno, el otro o los dos.
            val hasStrengthSpace = session.exercises.isNotEmpty() ||
                groupedParts.any { !it.isCardioPart() } ||
                uiState.strengthSpaceCommitted
            val hasCardioSpace = session.hasCardioPart() || uiState.cardioSpaceCommitted
            val noExercises = session.exercises.isEmpty() && session.parts.all { it.exercises.isEmpty() }
            val showChooser = !hasStrengthSpace && !hasCardioSpace

            Column(
                modifier = Modifier
                    // Pulido v1 · EDITOR · A2: `.ed-foot` deja 14 dp tras el módulo (12 los pone el propio módulo) y 6 abajo.
                    .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp)
                    .fillMaxWidth()
                    .then(
                        if (isEmptySession) {
                            Modifier.onGloballyPositioned {
                                onStrengthAddActionsBoundsReport(it.boundsInWindow())
                            }
                        } else {
                            Modifier
                        },
                    ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showChooser) {
                    SessionEditorEmptyState(
                        onChooseStrength = viewModel::commitStrengthSpace,
                        onChooseCardio = viewModel::commitCardioSpace,
                    )
                } else {
                    if (hasStrengthSpace) {
                        EdFooterLink(text = "Añadir ejercicio", onClick = viewModel::openPickerForUncategorized)
                        EdFooterPill(text = "Nuevo grupo", onClick = viewModel::addPart)
                    }
                    // El otro espacio queda abajo como opción pendiente: la grande con su símbolo mientras la sesión no tiene ejercicios y la
                    // píldora de siempre cuando ya los tiene.
                    if (!hasCardioSpace) {
                        if (noExercises) {
                            PendingSpaceLabel()
                            SessionEditorSpaceOption(space = SessionEditorSpace.CARDIO, onClick = viewModel::commitCardioSpace)
                        } else {
                            KpknSecondaryPill(
                                text = "Crear espacio de cardio",
                                onClick = viewModel::createCardioSpace,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (!hasStrengthSpace) {
                        if (noExercises) {
                            PendingSpaceLabel()
                            SessionEditorSpaceOption(space = SessionEditorSpace.STRENGTH, onClick = viewModel::commitStrengthSpace)
                        } else {
                            KpknSecondaryPill(
                                text = "Añadir fuerza",
                                onClick = viewModel::commitStrengthSpace,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        is SessionListItem.CardioAddActions -> {
            // Pulido v1 · cardio del editor (punto 11): sin «Añadir cardio» dentro del módulo. El alta sale del «+» del rótulo, del menú de la
            // barra «Añadir» y del menú de pulsación larga; este pie solo existe cuando no hay ningún cardio (el estado vacío).
            val cardioPart = session.parts.firstOrNull { it.isCardioPart() }
            val targetPartId = cardioPart?.id
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned {
                        val rect = it.boundsInWindow()
                        if (targetPartId != null) {
                            dragController.registerPartFooterBounds(targetPartId, rect)
                            onPartContentBoundsReport(targetPartId, rect)
                        }
                    },
            ) {
                CardioEmptyModule(onAdd = { viewModel.openCardioPicker(targetPartId) })
            }
        }

        is SessionListItem.CardioDivider -> {
            // «CARDIO · AL FINAL ——— ↑ +» (punto 26): la posición vive en el rótulo, con una flecha pequeña que lo pasa antes o después de la
            // fuerza; sin los dos espacios, solo «CARDIO». El «+» es el alta de otro cardio.
            CardioSpaceLabel(
                canMove = listItem.canMove,
                cardioFirst = listItem.showCardioFirst,
                onMove = viewModel::toggleCardioPlacement,
                onAdd = { viewModel.openCardioPicker(session.parts.firstOrNull { it.isCardioPart() }?.id) },
            )
        }

        is SessionListItem.StrengthDivider -> {
            // Con la fuerza primero y ya con contenido, la lista empieza sin rótulo, como en Main (ED-A · A1).
            val hasStrengthContent = session.exercises.isNotEmpty() || groupedParts.any { !it.isCardioPart() }
            if (listItem.showCardioFirst || !hasStrengthContent) {
                SessionGroupLabel(
                    label = "FUERZA",
                    moveLabel = if (listItem.canMove) {
                        if (listItem.showCardioFirst) "Mover al inicio" else "Mover al final"
                    } else {
                        null
                    },
                    onMove = viewModel::toggleCardioPlacement,
                )
            }
        }

        // El selector grande «Al inicio / Al final» desaparece (punto 26): la posición vive en el rótulo CARDIO.
        SessionListItem.CardioPlacement -> Unit

        // Los ejercicios sueltos se nombran cuando la sesión tiene grupos, para que no parezcan un grupo huérfano (ER2b).
        SessionListItem.LooseGroupLabel -> SessionGroupLabel(label = "SIN GRUPO")

        SessionListItem.Hero -> Unit
    }
}

/**
 * Fila de un ejercicio, o su aviso «Ejercicio eliminado» mientras el borrado espera el «Deshacer» (ER1b): el aviso ocupa su sitio.
 */
@Composable
private fun ExerciseRowOrUndo(
    pending: Boolean,
    onUndo: () -> Unit,
    cardio: Boolean = false,
    @Suppress("UNUSED_PARAMETER") shiftTarget: Float = 0f,
    row: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalEdRemoval provides EdRemoval(
            pending = pending,
            onUndo = onUndo,
            label = if (cardio) "Cardio eliminado" else "Ejercicio eliminado",
        ),
    ) {
        row()
    }
}

@Composable
private fun LooseExerciseItem(
    exercise: Exercise,
    index: Int,
    exercises: List<Exercise>,
    session: Session,
    cardioHistoryByType: Map<CardioType, CardioTypeHistory> = emptyMap(),
    exerciseInfoById: Map<String, ExerciseMuscleInfo>,
    competitionMovementIds: Set<String>,
    programCandidatesList: List<ProgramExerciseCandidate>,
    draggingExerciseId: String?,
    exerciseDropTargetKey: String?,
    exerciseDropTargetPartId: String?,
    exerciseDropTargetIndex: Int?,
    exerciseBounds: MutableMap<String, Rect>,
    dragController: SessionEditorDragController,
    pendingAutoExpandExerciseId: String?,
    onPendingAutoExpandHandled: (String) -> Unit,
    beginExerciseDrag: (String, String, Offset) -> Unit,
    updateExerciseDrag: (Offset) -> Unit,
    endExerciseDrag: () -> Unit,
    cancelExerciseDrag: () -> Unit = {},
    projectedShiftFor: (String, Int, String) -> Float,
    viewModel: SessionEditorViewModel,
    shiftYForBounds: Float = 0f,
    pendingRemovalId: String? = null,
    expanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    val partId = "__loose__"
    val accentHex = resolveExerciseAccentHex(session, partColor = null)
    val coverAccentHex = resolveCoverAccentId(session.background)
    val tagsForExercise = rememberTagsForExercise(viewModel)

    key("loose|${exercise.id}") {
        ExerciseRowOrUndo(
            pending = pendingRemovalId == exercise.id,
            onUndo = { viewModel.undoExerciseRemoval() },
            cardio = exercise.cardioDetails != null,
        ) {
            ExerciseEditorCard(
                exercise = exercise,
                exerciseInfo = resolveCatalogInfoForDisplay(exercise, exerciseInfoById),
                accentHex = accentHex,
                coverAccentHex = coverAccentHex,
                partId = partId,
                isCompetitionMovement = exercise.matchesCompetitionMovement(competitionMovementIds),
                modifier = Modifier.fillMaxWidth(),
                enableDrag = true,
                isDragging = draggingExerciseId == exercise.id,
                isDropTarget = (
                    exerciseDropTargetKey == "$partId|${exercise.id}" ||
                        (exerciseDropTargetPartId == partId && exerciseDropTargetIndex == index)
                    ) && draggingExerciseId != exercise.id,
                isPartDropTarget = exerciseDropTargetPartId == partId && draggingExerciseId != exercise.id,
                onBoundsChange = { rect ->
                    if (!dragController.isExerciseDragging) {
                        exerciseBounds["$partId|${exercise.id}"] = rect
                    }
                },
                onDragStart = { pointerWindow -> beginExerciseDrag(partId, exercise.id, pointerWindow) },
                onDrag = updateExerciseDrag,
                onDragEnd = { endExerciseDrag() },
                onDragCancel = { cancelExerciseDrag() },
                expandedOverride = expanded,
                onExpandedChange = onExpandedChange,
                gripRegistrationKey = "ex|$partId|${exercise.id}",
                gripTarget = SessionEditorDragTarget.Exercise(partId, exercise.id, ExerciseDragScope.INDIVIDUAL),
                onUpdateExercise = { updater -> viewModel.updateExercise(null, exercise.id, updater) },
                tagOptions = tagsForExercise(exercise),
                onSaveTag = viewModel::saveWorkoutTag,
                onDeleteTag = viewModel::deleteWorkoutTag,
                onDeleteExercise = { viewModel.requestExerciseRemoval(null, exercise.id) },
                onAddSet = { side -> viewModel.addSet(null, exercise.id, side) },
                onUpdateSet = { setId, updater -> viewModel.updateSet(null, exercise.id, setId, updater) },
                onRemoveSet = { setId -> viewModel.removeSet(null, exercise.id, setId) },
                onMoveSet = { setId, dir -> viewModel.moveSet(null, exercise.id, setId, dir) },
                onRemoveMobility = { mobilityId -> viewModel.removeMobilitySeries(null, exercise.id, mobilityId) },
                onOpenQuickActions = { viewModel.openExerciseQuickActions(null, exercise.id) },
                onOpenSuperset = {
                    val groupId = exercise.supersetGroupRefOrLegacyId()
                    if (groupId == null) viewModel.openSupersetCreator(null, listOf(exercise.id))
                    else viewModel.openSupersetManager(null, groupId)
                },
                onOpenMobility = { viewModel.openMobilityPicker(null, exercise.id) },
                relationshipAnchorName = resolveRelationshipAnchorName(
                    session,
                    exercise,
                    programCandidatesList,
                ),
                onOpenRelationshipPicker = { viewModel.openRelationshipPicker(null, exercise.id) },
                onClearRelationship = { viewModel.linkExerciseRelativeTo(null, exercise.id, null) },
                onUpdateRelationshipType = { type -> viewModel.updateExerciseRelationshipType(null, exercise.id, type) },
                onUpdateRelationshipNotes = { notes -> viewModel.updateExerciseRelationshipNotes(null, exercise.id, notes) },
                autoExpand = pendingAutoExpandExerciseId == exercise.id,
                onAutoExpandHandled = {
                    if (pendingAutoExpandExerciseId == exercise.id) onPendingAutoExpandHandled(exercise.id)
                },
                cardioFirst = session.cardioFirst,
                // ED-A · A2b: el «Al inicio / Al final» del cardio solo se ofrece si la sesión también tiene fuerza.
                showCardioPlacementChip = exercise.cardioDetails != null &&
                    session.hasStrengthContent() &&
                    session.cardioPart()?.exercises?.firstOrNull()?.id == exercise.id,
                onToggleCardioPlacement = viewModel::toggleCardioPlacement,
                cardioHistory = exercise.cardioDetails?.type?.let { cardioHistoryByType[it] },
            )
        }
    }
}

@Composable
private fun PartExerciseItem(
    exercise: Exercise,
    part: SessionPart,
    index: Int,
    session: Session,
    cardioHistoryByType: Map<CardioType, CardioTypeHistory> = emptyMap(),
    exerciseInfoById: Map<String, ExerciseMuscleInfo>,
    competitionMovementIds: Set<String>,
    programCandidatesList: List<ProgramExerciseCandidate>,
    draggingExerciseId: String?,
    exerciseDropTargetKey: String?,
    exerciseDropTargetPartId: String?,
    exerciseDropTargetIndex: Int?,
    exerciseBounds: MutableMap<String, Rect>,
    dragController: SessionEditorDragController,
    pendingAutoExpandExerciseId: String?,
    onPendingAutoExpandHandled: (String) -> Unit,
    beginExerciseDrag: (String, String, Offset) -> Unit,
    updateExerciseDrag: (Offset) -> Unit,
    endExerciseDrag: () -> Unit,
    cancelExerciseDrag: () -> Unit = {},
    projectedShiftFor: (String, Int, String) -> Float,
    viewModel: SessionEditorViewModel,
    shiftYForBounds: Float = 0f,
    pendingRemovalId: String? = null,
    expanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    val tagsForExercise = rememberTagsForExercise(viewModel)
    key("${part.id}|${exercise.id}") {
        val accentHex = resolveExerciseAccentHex(session, part.color)
        val coverAccentHex = resolveCoverAccentId(session.background)
        ExerciseRowOrUndo(
            pending = pendingRemovalId == exercise.id,
            onUndo = { viewModel.undoExerciseRemoval() },
            cardio = exercise.cardioDetails != null,
        ) {
            ExerciseEditorCard(
                exercise = exercise,
                exerciseInfo = resolveCatalogInfoForDisplay(exercise, exerciseInfoById),
                accentHex = accentHex,
                coverAccentHex = coverAccentHex,
                partId = part.id,
                isCompetitionMovement = exercise.matchesCompetitionMovement(competitionMovementIds),
                modifier = Modifier.fillMaxWidth(),
                enableDrag = true,
                isDragging = draggingExerciseId == exercise.id,
                isDropTarget = (
                    exerciseDropTargetKey == "${part.id}|${exercise.id}" ||
                        (exerciseDropTargetPartId == part.id && exerciseDropTargetIndex == index)
                    ) && draggingExerciseId != exercise.id,
                isPartDropTarget = exerciseDropTargetPartId == part.id && draggingExerciseId != exercise.id,
                onBoundsChange = { rect ->
                    if (!dragController.isExerciseDragging) {
                        exerciseBounds["${part.id}|${exercise.id}"] = rect
                    }
                },
                onDragStart = { pointerWindow -> beginExerciseDrag(part.id, exercise.id, pointerWindow) },
                onDrag = updateExerciseDrag,
                onDragEnd = { endExerciseDrag() },
                onDragCancel = { cancelExerciseDrag() },
                expandedOverride = expanded,
                onExpandedChange = onExpandedChange,
                gripRegistrationKey = "ex|${part.id}|${exercise.id}",
                gripTarget = SessionEditorDragTarget.Exercise(part.id, exercise.id, ExerciseDragScope.INDIVIDUAL),
                onUpdateExercise = { updater -> viewModel.updateExercise(part.id, exercise.id, updater) },
                tagOptions = tagsForExercise(exercise),
                onSaveTag = viewModel::saveWorkoutTag,
                onDeleteTag = viewModel::deleteWorkoutTag,
                onDeleteExercise = { viewModel.requestExerciseRemoval(part.id, exercise.id) },
                onAddSet = { side -> viewModel.addSet(part.id, exercise.id, side) },
                onUpdateSet = { setId, updater -> viewModel.updateSet(part.id, exercise.id, setId, updater) },
                onRemoveSet = { setId -> viewModel.removeSet(part.id, exercise.id, setId) },
                onMoveSet = { setId, dir -> viewModel.moveSet(part.id, exercise.id, setId, dir) },
                onRemoveMobility = { mobilityId -> viewModel.removeMobilitySeries(part.id, exercise.id, mobilityId) },
                onOpenQuickActions = { viewModel.openExerciseQuickActions(part.id, exercise.id) },
                onOpenSuperset = {
                    val groupId = exercise.supersetGroupRefOrLegacyId()
                    if (groupId == null) viewModel.openSupersetCreator(part.id, listOf(exercise.id))
                    else viewModel.openSupersetManager(part.id, groupId)
                },
                onOpenMobility = { viewModel.openMobilityPicker(part.id, exercise.id) },
                relationshipAnchorName = resolveRelationshipAnchorName(
                    session,
                    exercise,
                    programCandidatesList,
                ),
                onOpenRelationshipPicker = { viewModel.openRelationshipPicker(part.id, exercise.id) },
                onClearRelationship = { viewModel.linkExerciseRelativeTo(part.id, exercise.id, null) },
                onUpdateRelationshipType = { type -> viewModel.updateExerciseRelationshipType(part.id, exercise.id, type) },
                onUpdateRelationshipNotes = { notes -> viewModel.updateExerciseRelationshipNotes(part.id, exercise.id, notes) },
                autoExpand = pendingAutoExpandExerciseId == exercise.id,
                onAutoExpandHandled = {
                    if (pendingAutoExpandExerciseId == exercise.id) onPendingAutoExpandHandled(exercise.id)
                },
                cardioFirst = session.cardioFirst,
                // ED-A · A2b: el «Al inicio / Al final» del cardio solo se ofrece si la sesión también tiene fuerza.
                showCardioPlacementChip = exercise.cardioDetails != null &&
                    session.hasStrengthContent() &&
                    session.cardioPart()?.exercises?.firstOrNull()?.id == exercise.id,
                onToggleCardioPlacement = viewModel::toggleCardioPlacement,
                cardioHistory = exercise.cardioDetails?.type?.let { cardioHistoryByType[it] },
            )
        }
    }
}

@Composable
private fun LooseSupersetItem(
    supersetGroup: SupersetGroup,
    supersetMembers: List<Exercise>,
    index: Int,
    exercises: List<Exercise>,
    session: Session,
    exerciseInfoById: Map<String, ExerciseMuscleInfo>,
    competitionMovementIds: Set<String>,
    programCandidatesList: List<ProgramExerciseCandidate>,
    draggingExerciseId: String?,
    exerciseDropTargetKey: String?,
    exerciseDropTargetPartId: String?,
    exerciseDropTargetIndex: Int?,
    exerciseBounds: MutableMap<String, Rect>,
    dragController: SessionEditorDragController,
    pendingAutoExpandExerciseId: String?,
    onPendingAutoExpandHandled: (String) -> Unit,
    beginExerciseDrag: (String, String, Offset) -> Unit,
    updateExerciseDrag: (Offset) -> Unit,
    endExerciseDrag: () -> Unit,
    cancelExerciseDrag: () -> Unit = {},
    projectedShiftFor: (String, Int, String) -> Float,
    viewModel: SessionEditorViewModel,
    shiftYForBounds: Float = 0f,
    collapsedPartIds: Set<String> = emptySet(),
    pendingRemovalId: String? = null,
    isSupersetDropTarget: Boolean = false,
    showMemberDropIndicator: Boolean = false,
    expandedExerciseIds: Set<String> = emptySet(),
    onExerciseExpandedChange: (String, Boolean) -> Unit = { _, _ -> },
) {
    val partId = "__loose__"
    val accentHex = resolveExerciseAccentHex(session, partColor = null)
    val coverAccentHex = resolveCoverAccentId(session.background)
    val firstMember = supersetMembers.first()
    val tagsForExercise = rememberTagsForExercise(viewModel)
    val firstIndexInLoose = exercises.indexOfFirst { it.id == firstMember.id }

    SupersetGroupEditorCard(
        group = supersetGroup,
        exercises = supersetMembers,
        accentHex = accentHex,
        partId = null,
        isDragging = draggingExerciseId == firstMember.id && dragController.draggingExerciseScope == ExerciseDragScope.BLOCK,
        isDropTarget = isSupersetDropTarget,
        modifier = Modifier,
        onBoundsChange = { rect ->
            if (!dragController.isExerciseDragging) {
                exerciseBounds["$partId|${firstMember.id}"] = rect
            }
        },
        onDragStart = { pointerWindow -> beginExerciseDrag(partId, firstMember.id, pointerWindow) },
        onDrag = updateExerciseDrag,
        onDragEnd = { endExerciseDrag() },
        onDragCancel = { cancelExerciseDrag() },
        blockGripKey = "ss-block|$partId|${supersetGroup.id}",
        blockGripTarget = SessionEditorDragTarget.Exercise(partId, firstMember.id, ExerciseDragScope.BLOCK),
        onOpenSupersetCreator = viewModel::openSupersetCreator,
        onUpdateSupersetRest = viewModel::updateSupersetRest,
        onUpdateRoundRest = viewModel::updateSupersetRoundRest,
        onClearRoundRest = viewModel::clearSupersetRoundRest,
        onToggleOptional = viewModel::toggleSupersetOptional,
        onUpdateExercise = { exerciseId, updater -> viewModel.updateExercise(null, exerciseId, updater) },
        onAddSet = { exerciseId -> viewModel.addSet(null, exerciseId) },
        onUpdateSet = { exerciseId, setId, updater -> viewModel.updateSet(null, exerciseId, setId, updater) },
        onRemoveSet = { exerciseId, setId -> viewModel.removeSet(null, exerciseId, setId) },
        onMoveSet = { exerciseId, setId, dir -> viewModel.moveSet(null, exerciseId, setId, dir) },
        onRemoveRound = { roundIndex -> viewModel.removeSupersetRound(supersetGroup.id, null, roundIndex) },
        relationshipAnchorName = { member ->
            resolveRelationshipAnchorName(session, member, programCandidatesList)
        },
        availableTagsForExercise = tagsForExercise,
        onSaveWorkoutTag = viewModel::saveWorkoutTag,
        onDeleteWorkoutTag = viewModel::deleteWorkoutTag,
        onOpenRelationshipPicker = { exerciseId -> viewModel.openRelationshipPicker(null, exerciseId) },
        onClearRelationship = { exerciseId -> viewModel.linkExerciseRelativeTo(null, exerciseId, null) },
        onRemoveFromSuperset = { groupId, exerciseId -> viewModel.removeExerciseFromSupersetGroup(groupId, null, exerciseId) },
        onDeleteExerciseFromSuperset = { groupId, exerciseId -> viewModel.deleteExerciseFromSupersetGroup(groupId, null, exerciseId) },
        onDissolve = viewModel::dissolveSupersetGroup,
        onDeleteGroup = viewModel::deleteSupersetGroup,
        onAddRound = {
            val nextRound = ((supersetGroup.rounds ?: supersetMembers.maxOfOrNull { it.sets.size } ?: 0) + 1).coerceAtLeast(1)
            viewModel.updateSupersetRest(supersetGroup.id, null, null, nextRound)
            supersetMembers.forEach { member ->
                if (member.sets.size < nextRound) viewModel.addSet(null, member.id)
            }
        },
        onReorderMembers = { order -> viewModel.updateSupersetOrder(supersetGroup.id, order) },
    ) {
        // Each member exposes its own handle. The group header still drags the
        // complete block, while a member handle can leave/join another group.
        supersetMembers.forEachIndexed { position, member ->
            val memberIndex = exercises.indexOfFirst { it.id == member.id }.takeIf { it >= 0 } ?: index
            val isInsertBeforeMember = showMemberDropIndicator &&
                exerciseDropTargetPartId == partId &&
                exerciseDropTargetIndex == memberIndex &&
                draggingExerciseId != member.id
            SessionEditorDropIndicator(visible = isInsertBeforeMember)
            key("loose|${member.id}") {
                ExerciseRowOrUndo(
                    pending = pendingRemovalId == member.id,
                    onUndo = { viewModel.undoExerciseRemoval() },
                ) {
                    ExerciseEditorCard(
                        exercise = member,
                        exerciseInfo = resolveCatalogInfoForDisplay(member, exerciseInfoById),
                        accentHex = accentHex,
                        coverAccentHex = coverAccentHex,
                        partId = partId,
                        isCompetitionMovement = member.matchesCompetitionMovement(competitionMovementIds),
                        modifier = Modifier.fillMaxWidth(),
                        enableDrag = true,
                        isDragging = draggingExerciseId == member.id,
                        isDropTarget = (
                            exerciseDropTargetKey == "$partId|${member.id}" ||
                                (exerciseDropTargetPartId == partId && exerciseDropTargetIndex == memberIndex)
                            ) && draggingExerciseId != member.id,
                        isPartDropTarget = exerciseDropTargetPartId == partId && draggingExerciseId != member.id,
                        onBoundsChange = { rect ->
                            val key = "$partId|${member.id}"
                            if (dragController.isExerciseDragging &&
                                dragController.draggingExerciseScope == ExerciseDragScope.INDIVIDUAL
                            ) {
                                dragController.registerSupersetMemberBoundsDuringDrag(key, rect)
                            } else if (!dragController.isExerciseDragging) {
                                exerciseBounds[key] = rect
                            }
                        },
                        onDragStart = { pointerWindow ->
                            dragController.beginExerciseDrag(
                                partId = partId,
                                exerciseId = member.id,
                                liveBounds = mapOf("$partId|${member.id}" to (exerciseBounds["$partId|${member.id}"] ?: Rect.Zero))
                                    .filterValues { it != Rect.Zero }
                                    .takeIf { it.isNotEmpty() },
                                pointerStartWindow = pointerWindow,
                                session = session,
                                collapsedPartIds = collapsedPartIds,
                                dragScope = ExerciseDragScope.INDIVIDUAL,
                            )
                        },
                        onDrag = updateExerciseDrag,
                        onDragEnd = { endExerciseDrag() },
                        onDragCancel = { cancelExerciseDrag() },
                        expandedOverride = member.id in expandedExerciseIds,
                        onExpandedChange = { open -> onExerciseExpandedChange(member.id, open) },
                        gripRegistrationKey = "ss-member|$partId|${member.id}",
                        gripTarget = SessionEditorDragTarget.Exercise(partId, member.id, ExerciseDragScope.INDIVIDUAL),
                        onUpdateExercise = { updater -> viewModel.updateExercise(null, member.id, updater) },
                        tagOptions = tagsForExercise(member),
                        onSaveTag = viewModel::saveWorkoutTag,
                        onDeleteTag = viewModel::deleteWorkoutTag,
                        // Deslizar un miembro lo saca de la superserie (como antes), con «Deshacer».
                        onDeleteExercise = {
                            viewModel.requestExerciseRemoval(null, member.id, supersetGroupId = supersetGroup.id)
                        },
                        onAddSet = { viewModel.addSet(null, member.id) },
                        onUpdateSet = { setId, updater -> viewModel.updateSet(null, member.id, setId, updater) },
                        onRemoveSet = { setId -> viewModel.removeSet(null, member.id, setId) },
                        onMoveSet = { setId, dir -> viewModel.moveSet(null, member.id, setId, dir) },
                        onRemoveMobility = { mobilityId -> viewModel.removeMobilitySeries(null, member.id, mobilityId) },
                        onOpenQuickActions = { viewModel.openExerciseQuickActions(null, member.id) },
                        onOpenSuperset = {
                            val groupId = member.supersetGroupRefOrLegacyId()
                            if (groupId == null) viewModel.openSupersetCreator(null, listOf(member.id))
                            else viewModel.openSupersetManager(null, groupId)
                        },
                        onOpenMobility = { viewModel.openMobilityPicker(null, member.id) },
                        relationshipAnchorName = resolveRelationshipAnchorName(
                            session,
                            member,
                            programCandidatesList,
                        ),
                        onOpenRelationshipPicker = { viewModel.openRelationshipPicker(null, member.id) },
                        onClearRelationship = { viewModel.linkExerciseRelativeTo(null, member.id, null) },
                        onUpdateRelationshipType = { type -> viewModel.updateExerciseRelationshipType(null, member.id, type) },
                        onUpdateRelationshipNotes = { notes -> viewModel.updateExerciseRelationshipNotes(null, member.id, notes) },
                        autoExpand = pendingAutoExpandExerciseId == member.id,
                        onAutoExpandHandled = {
                            if (pendingAutoExpandExerciseId == member.id) onPendingAutoExpandHandled(member.id)
                        },
                        suppressIndividualRest = true,
                        memberBadge = "A${position + 1}",
                    )
                }
            }
            if (position < supersetMembers.lastIndex) SupersetMemberDivider()
        }
        val appendIndexInLoose = if (firstIndexInLoose >= 0) firstIndexInLoose + supersetMembers.size else index + supersetMembers.size
        val isInsertAfterLastMember = showMemberDropIndicator &&
            exerciseDropTargetPartId == partId &&
            exerciseDropTargetIndex != null &&
            exerciseDropTargetIndex >= appendIndexInLoose &&
            draggingExerciseId != supersetMembers.last().id
        SessionEditorDropIndicator(visible = isInsertAfterLastMember)
    }
}

@Composable
private fun PartSupersetItem(
    supersetGroup: SupersetGroup,
    supersetMembers: List<Exercise>,
    part: SessionPart,
    index: Int,
    session: Session,
    exerciseInfoById: Map<String, ExerciseMuscleInfo>,
    competitionMovementIds: Set<String>,
    programCandidatesList: List<ProgramExerciseCandidate>,
    draggingExerciseId: String?,
    exerciseDropTargetKey: String?,
    exerciseDropTargetPartId: String?,
    exerciseDropTargetIndex: Int?,
    exerciseBounds: MutableMap<String, Rect>,
    dragController: SessionEditorDragController,
    pendingAutoExpandExerciseId: String?,
    onPendingAutoExpandHandled: (String) -> Unit,
    beginExerciseDrag: (String, String, Offset) -> Unit,
    updateExerciseDrag: (Offset) -> Unit,
    endExerciseDrag: () -> Unit,
    cancelExerciseDrag: () -> Unit = {},
    projectedShiftFor: (String, Int, String) -> Float,
    viewModel: SessionEditorViewModel,
    shiftYForBounds: Float = 0f,
    collapsedPartIds: Set<String> = emptySet(),
    pendingRemovalId: String? = null,
    isSupersetDropTarget: Boolean = false,
    showMemberDropIndicator: Boolean = false,
    expandedExerciseIds: Set<String> = emptySet(),
    onExerciseExpandedChange: (String, Boolean) -> Unit = { _, _ -> },
) {
    val accentHex = resolveExerciseAccentHex(session, part.color)
    val coverAccentHex = resolveCoverAccentId(session.background)
    val firstMember = supersetMembers.first()
    val tagsForExercise = rememberTagsForExercise(viewModel)
    val firstIndexInPart = part.exercises.indexOfFirst { it.id == firstMember.id }

    SupersetGroupEditorCard(
        group = supersetGroup,
        exercises = supersetMembers,
        accentHex = accentHex,
        partId = part.id,
        isDragging = draggingExerciseId == firstMember.id && dragController.draggingExerciseScope == ExerciseDragScope.BLOCK,
        isDropTarget = isSupersetDropTarget,
        modifier = Modifier,
        onBoundsChange = { rect ->
            if (!dragController.isExerciseDragging) {
                exerciseBounds["${part.id}|${firstMember.id}"] = rect
            }
        },
        onDragStart = { pointerWindow -> beginExerciseDrag(part.id, firstMember.id, pointerWindow) },
        onDrag = updateExerciseDrag,
        onDragEnd = { endExerciseDrag() },
        onDragCancel = { cancelExerciseDrag() },
        blockGripKey = "ss-block|${part.id}|${supersetGroup.id}",
        blockGripTarget = SessionEditorDragTarget.Exercise(part.id, firstMember.id, ExerciseDragScope.BLOCK),
        onOpenSupersetCreator = viewModel::openSupersetCreator,
        onUpdateSupersetRest = viewModel::updateSupersetRest,
        onUpdateRoundRest = viewModel::updateSupersetRoundRest,
        onClearRoundRest = viewModel::clearSupersetRoundRest,
        onToggleOptional = viewModel::toggleSupersetOptional,
        onUpdateExercise = { exerciseId, updater -> viewModel.updateExercise(part.id, exerciseId, updater) },
        onAddSet = { exerciseId -> viewModel.addSet(part.id, exerciseId) },
        onUpdateSet = { exerciseId, setId, updater -> viewModel.updateSet(part.id, exerciseId, setId, updater) },
        onRemoveSet = { exerciseId, setId -> viewModel.removeSet(part.id, exerciseId, setId) },
        onMoveSet = { exerciseId, setId, dir -> viewModel.moveSet(part.id, exerciseId, setId, dir) },
        onRemoveRound = { roundIndex -> viewModel.removeSupersetRound(supersetGroup.id, part.id, roundIndex) },
        relationshipAnchorName = { member ->
            resolveRelationshipAnchorName(session, member, programCandidatesList)
        },
        availableTagsForExercise = tagsForExercise,
        onSaveWorkoutTag = viewModel::saveWorkoutTag,
        onDeleteWorkoutTag = viewModel::deleteWorkoutTag,
        onOpenRelationshipPicker = { exerciseId -> viewModel.openRelationshipPicker(part.id, exerciseId) },
        onClearRelationship = { exerciseId -> viewModel.linkExerciseRelativeTo(part.id, exerciseId, null) },
        onRemoveFromSuperset = { groupId, exerciseId -> viewModel.removeExerciseFromSupersetGroup(groupId, part.id, exerciseId) },
        onDeleteExerciseFromSuperset = { groupId, exerciseId -> viewModel.deleteExerciseFromSupersetGroup(groupId, part.id, exerciseId) },
        onDissolve = viewModel::dissolveSupersetGroup,
        onDeleteGroup = viewModel::deleteSupersetGroup,
        onAddRound = {
            val nextRound = ((supersetGroup.rounds ?: supersetMembers.maxOfOrNull { it.sets.size } ?: 0) + 1).coerceAtLeast(1)
            viewModel.updateSupersetRest(supersetGroup.id, null, null, nextRound)
            supersetMembers.forEach { member ->
                if (member.sets.size < nextRound) viewModel.addSet(part.id, member.id)
            }
        },
        onReorderMembers = { order -> viewModel.updateSupersetOrder(supersetGroup.id, order) },
    ) {
        // The header drags the complete block; each member handle can opt into
        // an individual move to leave or join another group.
        supersetMembers.forEachIndexed { position, member ->
            val memberIndex = part.exercises.indexOfFirst { it.id == member.id }.takeIf { it >= 0 } ?: index
            val isInsertBeforeMember = showMemberDropIndicator &&
                exerciseDropTargetPartId == part.id &&
                exerciseDropTargetIndex == memberIndex &&
                draggingExerciseId != member.id
            SessionEditorDropIndicator(visible = isInsertBeforeMember)
            key("${part.id}|${member.id}") {
                ExerciseRowOrUndo(
                    pending = pendingRemovalId == member.id,
                    onUndo = { viewModel.undoExerciseRemoval() },
                ) {
                    ExerciseEditorCard(
                        exercise = member,
                        exerciseInfo = resolveCatalogInfoForDisplay(member, exerciseInfoById),
                        accentHex = accentHex,
                        coverAccentHex = coverAccentHex,
                        partId = part.id,
                        isCompetitionMovement = member.matchesCompetitionMovement(competitionMovementIds),
                        modifier = Modifier.fillMaxWidth(),
                        enableDrag = true,
                        isDragging = draggingExerciseId == member.id,
                        isDropTarget = (
                            exerciseDropTargetKey == "${part.id}|${member.id}" ||
                                (exerciseDropTargetPartId == part.id && exerciseDropTargetIndex == memberIndex)
                            ) && draggingExerciseId != member.id,
                        isPartDropTarget = exerciseDropTargetPartId == part.id && draggingExerciseId != member.id,
                        onBoundsChange = { rect ->
                            val key = "${part.id}|${member.id}"
                            if (dragController.isExerciseDragging &&
                                dragController.draggingExerciseScope == ExerciseDragScope.INDIVIDUAL
                            ) {
                                dragController.registerSupersetMemberBoundsDuringDrag(key, rect)
                            } else if (!dragController.isExerciseDragging) {
                                exerciseBounds[key] = rect
                            }
                        },
                        onDragStart = { pointerWindow ->
                            dragController.beginExerciseDrag(
                                partId = part.id,
                                exerciseId = member.id,
                                liveBounds = mapOf("${part.id}|${member.id}" to (exerciseBounds["${part.id}|${member.id}"] ?: Rect.Zero))
                                    .filterValues { it != Rect.Zero }
                                    .takeIf { it.isNotEmpty() },
                                pointerStartWindow = pointerWindow,
                                session = session,
                                collapsedPartIds = collapsedPartIds,
                                dragScope = ExerciseDragScope.INDIVIDUAL,
                            )
                        },
                        onDrag = updateExerciseDrag,
                        onDragEnd = { endExerciseDrag() },
                        onDragCancel = { cancelExerciseDrag() },
                        expandedOverride = member.id in expandedExerciseIds,
                        onExpandedChange = { open -> onExerciseExpandedChange(member.id, open) },
                        gripRegistrationKey = "ss-member|${part.id}|${member.id}",
                        gripTarget = SessionEditorDragTarget.Exercise(part.id, member.id, ExerciseDragScope.INDIVIDUAL),
                        onUpdateExercise = { updater -> viewModel.updateExercise(part.id, member.id, updater) },
                        tagOptions = tagsForExercise(member),
                        onSaveTag = viewModel::saveWorkoutTag,
                        onDeleteTag = viewModel::deleteWorkoutTag,
                        onDeleteExercise = {
                            viewModel.requestExerciseRemoval(part.id, member.id, supersetGroupId = supersetGroup.id)
                        },
                        onAddSet = { viewModel.addSet(part.id, member.id) },
                        onUpdateSet = { setId, updater -> viewModel.updateSet(part.id, member.id, setId, updater) },
                        onRemoveSet = { setId -> viewModel.removeSet(part.id, member.id, setId) },
                        onMoveSet = { setId, dir -> viewModel.moveSet(part.id, member.id, setId, dir) },
                        onRemoveMobility = { mobilityId -> viewModel.removeMobilitySeries(part.id, member.id, mobilityId) },
                        onOpenQuickActions = { viewModel.openExerciseQuickActions(part.id, member.id) },
                        onOpenSuperset = {
                            val groupId = member.supersetGroupRefOrLegacyId()
                            if (groupId == null) viewModel.openSupersetCreator(part.id, listOf(member.id))
                            else viewModel.openSupersetManager(part.id, groupId)
                        },
                        onOpenMobility = { viewModel.openMobilityPicker(part.id, member.id) },
                        relationshipAnchorName = resolveRelationshipAnchorName(
                            session,
                            member,
                            programCandidatesList,
                        ),
                        onOpenRelationshipPicker = { viewModel.openRelationshipPicker(part.id, member.id) },
                        onClearRelationship = { viewModel.linkExerciseRelativeTo(part.id, member.id, null) },
                        onUpdateRelationshipType = { type -> viewModel.updateExerciseRelationshipType(part.id, member.id, type) },
                        onUpdateRelationshipNotes = { notes -> viewModel.updateExerciseRelationshipNotes(part.id, member.id, notes) },
                        autoExpand = pendingAutoExpandExerciseId == member.id,
                        onAutoExpandHandled = {
                            if (pendingAutoExpandExerciseId == member.id) onPendingAutoExpandHandled(member.id)
                        },
                        suppressIndividualRest = true,
                        memberBadge = "A${position + 1}",
                    )
                }
            }
            if (position < supersetMembers.lastIndex) SupersetMemberDivider()
        }
        val appendIndexInPart = if (firstIndexInPart >= 0) firstIndexInPart + supersetMembers.size else index + supersetMembers.size
        val isInsertAfterLastMember = showMemberDropIndicator &&
            exerciseDropTargetPartId == part.id &&
            exerciseDropTargetIndex != null &&
            exerciseDropTargetIndex >= appendIndexInPart &&
            draggingExerciseId != supersetMembers.last().id
        SessionEditorDropIndicator(visible = isInsertAfterLastMember)
    }
}

/** «AÑADIR A LA SESIÓN»: el rótulo de la opción pendiente, el espacio que todavía no está en la sesión (ED-A · A2). */
@Composable
private fun PendingSpaceLabel() {
    Text(
        text = "AÑADIR A LA SESIÓN",
        style = KpknType.eyebrow,
        color = WizardColors.textMuted,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
    )
}

/** Línea de 1 dp al 6 % entre dos miembros de una superserie, sangrada para no cruzar el raíl. */
@Composable
private fun SupersetMemberDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 16.dp)
            .height(1.dp)
            .background(KpknSurface.divider),
    )
}
