package com.example.kpkn.screens.sessioneditor

import com.example.kpkn.data.models.*
import com.example.kpkn.domain.exercises.normalizedIdentityFields
import com.example.kpkn.domain.exercises.replacedWithCatalogExercise
import com.example.kpkn.domain.exercises.resolvedCanonicalExerciseId
import com.example.kpkn.domain.training.resolveLiveApreBlock
import androidx.lifecycle.viewModelScope
import com.example.kpkn.domain.workout.SupersetRules
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun SessionEditorViewModel.openSupersetManager(partId: String?, supersetId: String) {
    updateUi {
        it.copy(
            sheet = SessionEditorSheet.SUPERSERIE_MANAGER,
            supersetManagerPartId = partId,
            supersetManagerSupersetId = supersetId,
        )
    }
}

fun SessionEditorViewModel.togglePartCollapsed(partId: String) {
    updateUi { state ->
        val collapsed = state.collapsedPartIds.toMutableSet()
        if (!collapsed.add(partId)) collapsed.remove(partId)
        state.copy(collapsedPartIds = collapsed)
    }
}

fun SessionEditorViewModel.addPart() {
    val currentParts = currentUiState.activeVariantSession?.parts.orEmpty()
    val nextColor = PART_COLORS[currentParts.size % PART_COLORS.size]
    updateSession {
        it.copy(parts = it.parts + SessionPart(UUID.randomUUID().toString(), "Grupo ${it.parts.size + 1}", color = nextColor))
    }
}

fun SessionEditorViewModel.removePart(partId: String, keepExercises: Boolean) = updateSession { session ->
    val removedPart = session.parts.firstOrNull { it.id == partId } ?: return@updateSession session
    val remaining = session.parts.filterNot { it.id == partId }

    session.copy(
        parts = remaining,
        exercises = if (keepExercises) session.exercises + removedPart.exercises else session.exercises,
    )
}

fun SessionEditorViewModel.updatePartName(partId: String, name: String) = updateSession { session ->
    session.copy(parts = session.parts.map { if (it.id == partId) it.copy(name = name) else it })
}

fun SessionEditorViewModel.updatePartColor(partId: String, color: String) = updateSession { session ->
    session.copy(parts = session.parts.map { if (it.id == partId) it.copy(color = color) else it })
}

fun SessionEditorViewModel.movePartToIndex(partId: String, targetIndex: Int) = updateSession { session ->
    val movedPart = session.parts.firstOrNull { it.id == partId } ?: return@updateSession session
    val grouped = session.parts.filterNot { it.isUncategorizedPart() }
    val remaining = grouped.filterNot { it.id == partId }.toMutableList()
    val safeTarget = targetIndex.coerceIn(0, remaining.size)
    remaining.add(safeTarget, movedPart)

    val uncategorized = session.parts.filter { it.isUncategorizedPart() }
    session.copy(parts = remaining.toList() + uncategorized)
}

fun SessionEditorViewModel.openPicker(partId: String?, exerciseId: String? = null, searchQuery: String = "") {
    updateUi {
        it.copy(
            sheet = SessionEditorSheet.EXERCISE_PICKER,
            pickerTargetPartId = partId,
            pickerTargetExerciseId = exerciseId,
            searchQuery = searchQuery,
            quickActionsPartId = null,
            quickActionsExerciseId = null,
        )
    }
}

fun SessionEditorViewModel.openRelationshipPicker(partId: String?, exerciseId: String) {
    val current = currentUiState.activeVariantSession ?: return
    val target = if (partId == null) {
        current.exercises.firstOrNull { it.id == exerciseId }
    } else {
        current.parts.firstOrNull { it.id == partId }?.exercises?.firstOrNull { it.id == exerciseId }
    } ?: return

    updateUi {
        it.copy(
            sheet = SessionEditorSheet.RELATIONSHIP_PICKER,
            pickerTargetPartId = partId,
            pickerTargetExerciseId = exerciseId,
            searchQuery = "",
            quickActionsPartId = null,
            quickActionsExerciseId = null,
        )
    }
}

/** Abre el picker para añadir ejercicios sueltos (sin grupo). */
fun SessionEditorViewModel.openPickerForUncategorized() {
    openPicker(partId = null)
}

fun SessionEditorViewModel.setSearchQuery(query: String) { updateUi { it.copy(searchQuery = query) } }

fun SessionEditorViewModel.toggleExerciseSelection(exerciseId: String) {
    val current = currentUiState.selectedExercisesIds
    updateUi { it.copy(selectedExercisesIds = if (exerciseId in current) current - exerciseId else current + exerciseId) }
    persistDraft()
}

fun SessionEditorViewModel.clearExerciseSelection() {
    updateUi { it.copy(selectedExercisesIds = emptySet()) }
    persistDraft()
}

fun SessionEditorViewModel.linkExerciseRelativeTo(partId: String?, exerciseId: String, anchorExerciseId: String?) {
    val state = currentUiState
    val session = state.activeVariantSession ?: return
    val anchor = if (anchorExerciseId == null) {
        null
    } else {
        // Search in current session first, then in all program candidates
        session.allExercises().firstOrNull { it.id == anchorExerciseId }
            ?: state.allProgramExerciseCandidates.firstOrNull { it.exerciseId == anchorExerciseId }?.let { candidate ->
                // Build a minimal Exercise from candidate for resolvedCanonicalExerciseId()
                Exercise(
                    id = candidate.exerciseId,
                    name = candidate.exerciseName,
                    exerciseDbId = candidate.exerciseDbId,
                )
            }
    }
    updateExercise(partId, exerciseId) { current ->
        if (anchor == null) {
            current.copy(
                relativeToCanonicalExerciseId = null,
                relationshipType = null,
                relationshipNotes = null,
            ).normalizedIdentityFields()
        } else {
            current.copy(
                relativeToCanonicalExerciseId = anchor.resolvedCanonicalExerciseId(),
                relationshipType = current.relationshipType ?: ExerciseRelationshipType.VARIATION,
                relationshipNotes = current.relationshipNotes ?: "Relativo a ${anchor.name}",
            ).normalizedIdentityFields()
        }
    }
    closeSheet()
}

fun SessionEditorViewModel.updateExerciseRelationshipType(
    partId: String?,
    exerciseId: String,
    relationshipType: ExerciseRelationshipType?,
) = updateExercise(partId, exerciseId) { exercise ->
    exercise.copy(relationshipType = relationshipType).normalizedIdentityFields()
}

fun SessionEditorViewModel.updateExerciseRelationshipNotes(
    partId: String?,
    exerciseId: String,
    notes: String?,
) = updateExercise(partId, exerciseId) { exercise ->
        exercise.copy(relationshipNotes = notes).normalizedIdentityFields()
    }

fun SessionEditorViewModel.getRuleDefaultsForPart(partId: String?): SessionEditorRuleDefaults {
    if (partId == null) return currentUiState.ruleDefaults
    return currentUiState.partRuleDefaults[partId] ?: currentUiState.ruleDefaults
}

fun SessionEditorViewModel.addExerciseToPart(partId: String?, info: ExerciseMuscleInfo): String {
    val currentSession = currentUiState.activeVariantSession
    val newExercise = hydrateSharedLoadReferences(
        catalogExerciseForSession(
            info = info,
            history = repository.history.value,
            defaults = getRuleDefaultsForPart(partId),
            isMeetDay = currentSession?.isMeetDay == true,
        ),
    )
    updateSession { session ->
        if (partId == null) {
            session.copy(exercises = session.exercises + newExercise)
        } else {
            session.copy(parts = session.parts.map { if (it.id == partId) it.copy(exercises = it.exercises + newExercise) else it })
        }
    }
    closeSheet()
    return newExercise.id
}

fun SessionEditorViewModel.addExercisesToPart(partId: String?, infos: List<ExerciseMuscleInfo>): List<String> {
    val currentSession = currentUiState.activeVariantSession
    val newExercises = infos.map { info ->
        hydrateSharedLoadReferences(
            catalogExerciseForSession(
                info = info,
                history = repository.history.value,
                defaults = getRuleDefaultsForPart(partId),
                isMeetDay = currentSession?.isMeetDay == true,
            ),
        )
    }
    updateSession { session ->
        if (partId == null) {
            session.copy(exercises = session.exercises + newExercises)
        } else {
            session.copy(parts = session.parts.map { part ->
                if (part.id == partId) part.copy(exercises = part.exercises + newExercises)
                else part
            })
        }
    }
    closeSheet()
    return newExercises.map { it.id }
}

/**
 * Catalog CREATE_SUPERSET commit. Exercises and the group are assembled in
 * one editor mutation; the UI never observes an intermediate list of loose
 * exercises and then a second grouping mutation.
 */
fun SessionEditorViewModel.addExercisesAsSupersetToPart(
    partId: String?,
    infos: List<ExerciseMuscleInfo>,
    config: CatalogSupersetConfig,
): List<String> {
    if (infos.size < 2) return addExercisesToPart(partId, infos)
    if (infos.size > 4) return emptyList()
    val currentSession = currentUiState.activeVariantSession ?: return emptyList()
    if (partId != null && currentSession.parts.none { it.id == partId }) return emptyList()
    val rounds = config.rounds.coerceAtLeast(1)
    val newExercises = infos.map { info ->
        val base = hydrateSharedLoadReferences(
            catalogExerciseForSession(
                info = info,
                history = repository.history.value,
                defaults = getRuleDefaultsForPart(partId),
                isMeetDay = currentSession.isMeetDay,
            ),
        )
        base.copy(
            sets = List(rounds) { index ->
                val existing = base.sets.getOrNull(index)
                    ?: base.sets.lastOrNull()
                    ?: ExerciseSet(id = UUID.randomUUID().toString())
                existing.copy(id = UUID.randomUUID().toString())
            },
            restTime = config.restBetweenExercisesSeconds.coerceAtLeast(0),
        )
    }
    val groupId = UUID.randomUUID().toString()
    val updated = if (partId == null) {
        SupersetRules.createSuperset(
            session = currentSession.copy(exercises = currentSession.exercises + newExercises),
            groupId = groupId,
            exerciseIds = newExercises.map { it.id },
            restBetweenExercises = config.restBetweenExercisesSeconds,
            restAfterSuperset = config.restAfterSupersetSeconds,
            rounds = rounds,
            anchorPartId = null,
            anchorExerciseId = newExercises.first().id,
        )
    } else {
        val withMembers = currentSession.copy(
            parts = currentSession.parts.map { part ->
                if (part.id == partId) part.copy(exercises = part.exercises + newExercises) else part
            },
        )
        SupersetRules.createSuperset(
            session = withMembers,
            groupId = groupId,
            exerciseIds = newExercises.map { it.id },
            restBetweenExercises = config.restBetweenExercisesSeconds,
            restAfterSuperset = config.restAfterSupersetSeconds,
            rounds = rounds,
            anchorPartId = partId,
            anchorExerciseId = newExercises.first().id,
        )
    }
    updateSession { updated }
    closeSheet()
    return newExercises.map { it.id }
}

fun SessionEditorViewModel.replaceExerciseInPart(partId: String?, exerciseId: String, info: ExerciseMuscleInfo) {
    updateExercise(partId, exerciseId) { current ->
        val cached = if (info.catalogRevision == null) CatalogSelectionDraftBridge.consume(info.id) else null
        current.replacedWithCatalogInfo(info = info, cached = cached, history = repository.history.value)
    }
    closeSheet()
}

/**
 * Reemplazo desde el catálogo. SE10: el ejercicio reemplazado lleva la identidad v2 de la configuración elegida y un
 * occurrenceId: el que ya tenía o, si la sesión venía sin él (antes del campo), uno nuevo. Sin él el cortafuegos bloquea.
 */
internal fun Exercise.replacedWithCatalogInfo(
    info: ExerciseMuscleInfo,
    cached: CatalogSelectionDraftBridge.VariantSelection?,
    history: List<WorkoutLog>,
): Exercise {
    val replaced = replacedWithCatalogExercise(
        info = info,
        selectedAspects = cached?.selectedAspects,
        variantName = cached?.variantName,
        variantGroupId = cached?.variantGroupId,
        variantGroupName = cached?.variantGroupName,
    )
    return replaced
        .copy(occurrenceId = replaced.occurrenceId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString())
        .withSharedPerformanceFromHistory(history)
}

/** Ejercicio de catálogo listo para la sesión (SE10: helper extraído de addExerciseToPart, addExercisesToPart y la superserie). */
internal fun catalogExerciseForSession(
    info: ExerciseMuscleInfo,
    history: List<WorkoutLog>,
    defaults: SessionEditorRuleDefaults,
    isMeetDay: Boolean,
): Exercise {
    val mobility = if (info.category.equals("Movilidad", ignoreCase = true)) {
        MobilityExerciseCatalog.findById(info.id)
    } else null
    if (mobility != null) {
        return Exercise(
            id = UUID.randomUUID().toString(),
            name = mobility.name,
            exerciseDbId = mobility.id,
            sets = listOf(
                ExerciseSet(
                    id = UUID.randomUUID().toString(),
                    targetDuration = mobility.durationSeconds.coerceAtLeast(1),
                    unitModeV2 = UnitModeV2.TIME,
                    timeProgressionStrategyV3 = TimeProgressionStrategyV3.TIME_ONLY,
                ),
            ),
            trainingMode = TrainingMode.TIME,
            customUnit = "s",
        )
    }
    return createExerciseFromInfo(info, history)
        .let { base -> if (isMeetDay) base.asCompetitionMovement() else base }
        .withSessionEditorDefaults(defaults, info)
}

fun SessionEditorViewModel.removeExercise(partId: String?, exerciseId: String) = updateSession { session ->
    val stripped = if (partId == null) {
        session.copy(exercises = session.exercises.filterNot { ex -> ex.id == exerciseId })
    } else {
        session.copy(parts = session.parts.map { if (it.id == partId) it.copy(exercises = it.exercises.filterNot { ex -> ex.id == exerciseId }) else it })
    }
    stripped.normalizeSession()
}

fun SessionEditorViewModel.moveExercise(partId: String?, exerciseId: String, direction: Int) = updateSession { session ->
    if (partId == null) {
        session.copy(exercises = moveItem(session.exercises, exerciseId, direction) { it.id })
    } else {
        session.copy(parts = session.parts.map { part ->
            if (part.id == partId) part.copy(exercises = moveItem(part.exercises, exerciseId, direction) { it.id }) else part
        })
    }
}

fun SessionEditorViewModel.moveExerciseToPart(
    sourcePartId: String?,
    exerciseId: String,
    targetPartId: String?,
    targetIndex: Int? = null,
    moveAsGroup: Boolean = true,
    targetGroupId: String? = null,
) = updateSession { session ->
    // One transaction for every drag scope. Keeping the ViewModel on the same
    // pure engine as the controller prevents block moves and member moves from
    // disagreeing about index correction, group membership or cardio zones.
    SessionEditorMoveEngine.move(
        session,
        SessionEditorMoveRequest(
            sourcePartId = sourcePartId,
            exerciseId = exerciseId,
            targetPartId = targetPartId,
            targetIndex = targetIndex,
            moveAsGroup = moveAsGroup,
            targetGroupId = targetGroupId,
        ),
    )
}

fun SessionEditorViewModel.updateExercise(partId: String?, exerciseId: String, transform: (Exercise) -> Exercise) = updateSession { session ->
    fun update(exercise: Exercise): Exercise {
        if (exercise.id != exerciseId) return exercise
        val changed = transform(exercise)
        // APRE manual prescribe REPS con propósito propio; no es un cambio de modo que limpie sus series.
        val validManualApre = changed.trainingMode == TrainingMode.REPS &&
            changed.apreBlock != null && resolveLiveApreBlock(changed) != null
        val withPurpose = if (changed.trainingMode != exercise.trainingMode && !validManualApre) {
            changed.withTrainingMode(changed.trainingMode)
        } else changed
        val normalized = withPurpose.normalizeExercise()
        val tagChanged = normalized.workoutTagId != exercise.workoutTagId
        if (tagChanged) {
            val rebased = normalized.copy(
                reference1RM = if (normalized.reference1RM == exercise.reference1RM) null else normalized.reference1RM,
                referenceTrainingMax = if (normalized.referenceTrainingMax == exercise.referenceTrainingMax) null else normalized.referenceTrainingMax,
                prFor1RM = if (normalized.prFor1RM == exercise.prFor1RM) null else normalized.prFor1RM,
            )
            return hydrateSharedLoadReferences(rebased)
        }
        return if (normalized.reference1RM != exercise.reference1RM ||
            normalized.referenceTrainingMax != exercise.referenceTrainingMax ||
            normalized.prFor1RM != exercise.prFor1RM ||
            normalized.catalogConfigurationId != exercise.catalogConfigurationId ||
            normalized.sets.map { it.loadModeV2 } != exercise.sets.map { it.loadModeV2 } ||
            normalized.loadQuantityConvention != exercise.loadQuantityConvention
        ) saveSharedLoadReferences(normalized) else normalized
    }
    if (partId == null) {
        session.copy(exercises = session.exercises.map(::update))
    } else {
        session.copy(parts = session.parts.map { part ->
            if (part.id != partId) part else part.copy(exercises = part.exercises.map(::update))
        })
    }
}

fun SessionEditorViewModel.addSet(partId: String?, exerciseId: String, side: String? = null) = updateExercise(partId, exerciseId) { exercise ->
    val template = exercise.sets.lastOrNull()
    val defaults = currentUiState.ruleDefaults
    val nextSet = template?.let { createNextSetTemplate(exercise, it) } ?: ExerciseSet(
        id = UUID.randomUUID().toString(),
        targetReps = if (defaults.applyToNewItems) defaults.reps.coerceAtLeast(1) else 8,
        targetRPE = if (defaults.applyToNewItems) defaults.rpe.coerceIn(1.0, 10.0) else null,
        intensityMode = if (defaults.applyToNewItems) IntensityMode.RPE else null,
    )
    fun ExerciseSet.defaultSideTarget(): UnilateralTarget = UnilateralTarget(
        weight = weight,
        targetReps = targetReps,
        targetRepsRange = targetRepsRange,
        targetDuration = targetDuration,
        targetValue = plannedTargetV2,
        targetRPE = targetRPE,
        targetRIR = targetRIR,
        intensityMode = intensityMode,
    )
    val defaultSideTarget = nextSet.defaultSideTarget()
    if (side == "left") {
        val rightOnlyIndex = exercise.sets.indexOfLast { it.rightTarget != null && it.leftTarget == null }
        if (rightOnlyIndex >= 0) {
            val mergedSets = exercise.sets.toMutableList()
            val targetSet = mergedSets[rightOnlyIndex]
            mergedSets[rightOnlyIndex] = targetSet.copy(leftTarget = targetSet.leftTarget ?: targetSet.rightTarget ?: targetSet.defaultSideTarget())
            return@updateExercise exercise.copy(sets = mergedSets)
        }
    } else if (side == "right") {
        val leftOnlyIndex = exercise.sets.indexOfLast { it.leftTarget != null && it.rightTarget == null }
        if (leftOnlyIndex >= 0) {
            val mergedSets = exercise.sets.toMutableList()
            val targetSet = mergedSets[leftOnlyIndex]
            mergedSets[leftOnlyIndex] = targetSet.copy(rightTarget = targetSet.rightTarget ?: targetSet.leftTarget ?: targetSet.defaultSideTarget())
            return@updateExercise exercise.copy(sets = mergedSets)
        }
    }
    val sideSpecificSet = when (side) {
        "left" -> nextSet.copy(leftTarget = nextSet.leftTarget ?: defaultSideTarget, rightTarget = null)
        "right" -> nextSet.copy(leftTarget = null, rightTarget = nextSet.rightTarget ?: defaultSideTarget)
        else -> if (exercise.isEffectivelyUnilateral()) {
            nextSet.copy(
                leftTarget = nextSet.leftTarget ?: defaultSideTarget,
                rightTarget = nextSet.rightTarget ?: defaultSideTarget,
            )
        } else {
            nextSet
        }
    }
    exercise.copy(sets = exercise.sets + sideSpecificSet)
}

fun SessionEditorViewModel.removeSet(partId: String?, exerciseId: String, setId: String) = updateExercise(partId, exerciseId) { exercise ->
    val activeCount = exercise.sets.count { !it.isEmptySlot }
    val target = exercise.sets.firstOrNull { it.id == setId } ?: return@updateExercise exercise
    if (activeCount <= 1 || target.isEmptySlot) return@updateExercise exercise
    if (exercise.supersetGroupRefOrLegacyId() != null) {
        // Superset rounds share their positional index. Removing an item would move
        // every later round up, so keep a serialized empty slot instead.
        exercise.copy(sets = exercise.sets.map { set ->
            if (set.id == target.id) ExerciseSet(id = set.id, isEmptySlot = true) else set
        })
    } else {
        exercise.copy(sets = exercise.sets.filterNot { it.id == setId })
    }
}

fun SessionEditorViewModel.moveSet(partId: String?, exerciseId: String, setId: String, direction: Int) = updateExercise(partId, exerciseId) { exercise ->
    exercise.copy(sets = moveItem(exercise.sets, setId, direction) { it.id })
}

fun SessionEditorViewModel.updateSet(partId: String?, exerciseId: String, setId: String, transform: (ExerciseSet) -> ExerciseSet) =
    updateExercise(partId, exerciseId) { exercise ->
            exercise.copy(sets = exercise.sets.map { if (it.id == setId) transform(it).normalizeSet(exercise) else it })
        }

fun SessionEditorViewModel.openWarmup(exerciseId: String) {
    updateUi {
        it.copy(
            sheet = SessionEditorSheet.WARMUP,
            warmupExerciseId = exerciseId,
            quickActionsPartId = null,
            quickActionsExerciseId = null,
        )
    }
}

fun SessionEditorViewModel.openExerciseQuickActions(partId: String?, exerciseId: String) {
    updateUi {
        it.copy(
            sheet = SessionEditorSheet.QUICK_ACTIONS,
            quickActionsPartId = partId,
            quickActionsExerciseId = exerciseId,
            pickerTargetPartId = null,
            pickerTargetExerciseId = null,
            warmupExerciseId = null,
            searchQuery = "",
        )
    }
}

fun SessionEditorViewModel.triggerQuickActionOpenPicker() {
    val state = currentUiState
    val exerciseId = state.quickActionsExerciseId ?: return
    val targetExercise = state.activeVariantSession
        ?.let { session ->
            if (state.quickActionsPartId == null) {
                session.exercises.firstOrNull { it.id == exerciseId }
            } else {
                session.parts
                    .firstOrNull { it.id == state.quickActionsPartId }
                    ?.exercises
                    ?.firstOrNull { it.id == exerciseId }
            }
        }

    if (targetExercise?.cardioDetails != null) {
        openCardioPicker(partId = state.quickActionsPartId, exerciseId = exerciseId)
        return
    }

    val contextualQuery = targetExercise?.name.orEmpty()

    openPicker(
        partId = state.quickActionsPartId,
        exerciseId = exerciseId,
        searchQuery = contextualQuery,
    )
}

fun SessionEditorViewModel.triggerQuickActionOpenWarmup() {
    val exerciseId = currentUiState.quickActionsExerciseId ?: return
    openWarmup(exerciseId)
}

fun SessionEditorViewModel.triggerQuickActionOpenMobility() {
    val state = currentUiState
    if (state.quickActionsExerciseId == null) return
    updateUi {
        it.copy(
            sheet = SessionEditorSheet.MOBILITY_PICKER,
            searchQuery = "",
        )
    }
}

/** D9: abre el catálogo de movilidad apuntando al grupo de movilidad de la sesión (sin ejercicio). */
fun SessionEditorViewModel.openPartMobilityPicker(partId: String) {
    updateUi {
        it.copy(
            sheet = SessionEditorSheet.MOBILITY_PICKER,
            quickActionsPartId = partId,
            quickActionsExerciseId = null,
            warmupExerciseId = null,
            searchQuery = "",
        )
    }
}

/** H3 + D9: añade el movimiento al ejercicio o al grupo de movilidad que abrió el catálogo. */
fun SessionEditorViewModel.addMobilityToTarget(info: MobilityExercise) {
    val state = currentUiState
    val exerciseId = state.quickActionsExerciseId
    if (exerciseId != null) {
        updateExercise(state.quickActionsPartId, exerciseId) { exercise ->
            if (exercise.mobilitySeries.any { it.catalogIdentityKey() == info.id }) {
                exercise
            } else {
                exercise.copy(
                    mobilitySeries = exercise.mobilitySeries + info.toMobilitySeries("Movilidad asociada a ${exercise.name}"),
                    mobilityConfig = exercise.mobilityConfig ?: MobilityConfig(),
                )
            }
        }
        return
    }
    val partId = state.quickActionsPartId ?: return
    updateSession { session ->
        session.copy(
            parts = session.parts.map { part ->
                if (part.id != partId) {
                    part
                } else if (part.mobilitySeries.any { it.catalogIdentityKey() == info.id }) {
                    part
                } else {
                    part.copy(
                        mobilitySeries = part.mobilitySeries + info.toMobilitySeries("Movilidad de la sesión"),
                        mobilityConfig = part.mobilityConfig ?: MobilityConfig(),
                    )
                }
            },
        )
    }
}

private fun MobilityExercise.toMobilitySeries(notes: String) = MobilitySeries(
    id = UUID.randomUUID().toString(),
    exerciseDbId = id,
    name = name,
    sets = 1,
    durationSeconds = durationSeconds,
    unit = MobilityUnit.SECONDS,
    catalogConfigurationId = id,
    notes = notes,
    associatedDiscomforts = discomfortIds,
    bodyZones = listOf(bodyRegion),
    movementPatterns = listOf(category),
)

fun SessionEditorViewModel.removeMobilitySeries(partId: String?, exerciseId: String, mobilityId: String) {
    updateExercise(partId, exerciseId) { exercise ->
        exercise.copy(mobilitySeries = exercise.mobilitySeries.filterNot { it.id == mobilityId })
    }
}

/** Quita el movimiento del ejercicio o del grupo de movilidad de la sesión según el objetivo abierto. */
fun SessionEditorViewModel.removeMobilityTarget(partId: String?, exerciseId: String?, mobilityId: String) {
    if (exerciseId != null) {
        removeMobilitySeries(partId, exerciseId, mobilityId)
    } else if (partId != null) {
        removeMobilityFromPart(partId, mobilityId)
    }
}

fun SessionEditorViewModel.updatePartMobility(
    partId: String,
    mobilityId: String,
    transform: (MobilitySeries) -> MobilitySeries,
) = updateSession { session ->
    session.copy(
        parts = session.parts.map { part ->
            if (part.id != partId) part else part.copy(
                mobilitySeries = part.mobilitySeries.map { mobility ->
                    if (mobility.id == mobilityId) transform(mobility) else mobility
                },
            )
        },
    )
}

fun SessionEditorViewModel.moveMobilityInPart(partId: String, mobilityId: String, delta: Int) = updateSession { session ->
    session.copy(
        parts = session.parts.map { part ->
            if (part.id != partId) return@map part
            val reordered = part.mobilitySeries.toMutableList()
            val from = reordered.indexOfFirst { it.id == mobilityId }
            if (from >= 0) {
                val to = (from + delta).coerceIn(0, reordered.lastIndex)
                if (to != from) reordered.add(to, reordered.removeAt(from))
            }
            part.copy(mobilitySeries = reordered)
        },
    )
}

fun SessionEditorViewModel.removeMobilityFromPart(partId: String, mobilityId: String) = updateSession { session ->
    session.copy(
        parts = session.parts.map { part ->
            if (part.id != partId) part else part.copy(
                mobilitySeries = part.mobilitySeries.filterNot { it.id == mobilityId },
            )
        },
    )
}

fun SessionEditorViewModel.updatePartMobilityConfig(partId: String, config: MobilityConfig) = updateSession { session ->
    session.copy(
        parts = session.parts.map { part ->
            if (part.id == partId) part.copy(mobilityConfig = config) else part
        },
    )
}

/**
 * «Eliminar» de las acciones rápidas (ER1f): sin diálogo, como deslizar un ejercicio en la lista. Es un borrado blando con «Deshacer»
 * (`requestExerciseRemoval`); si el ejercicio es miembro de una superserie, sale de ella.
 */
fun SessionEditorViewModel.triggerQuickActionDelete() {
    val state = currentUiState
    val exerciseId = state.quickActionsExerciseId ?: return
    updateUi {
        it.copy(
            sheet = SessionEditorSheet.NONE,
            quickActionsPartId = null,
            quickActionsExerciseId = null,
        )
    }
    // The explicit Delete action deletes the exercise; swipe still offers ungrouping.
    requestExerciseRemoval(state.quickActionsPartId, exerciseId)
}

fun SessionEditorViewModel.updateWarmupSets(partId: String?, exerciseId: String, sets: List<WarmupSetDefinition>) = updateExercise(partId, exerciseId) { it.copy(warmupSets = sets) }

fun SessionEditorViewModel.applyRuleDefaultsToSession(partId: String? = null): ApplyRulesOutcome {
    val state = currentUiState
    val target = state.activeVariantSession ?: return ApplyRulesOutcome.NoChanges
    val defaults = getRuleDefaultsForPart(partId)
    // ER2c: como `updateSession`, un cambio de %RM que haga la regla recalcula su carga con `rmSetLoadKg` (SessionEditorRmLoads.kt).
    val transformedTarget = SessionEditorRulesEngine.applyDefaults(
        session = target,
        defaults = defaults,
        partId = partId,
        exerciseIndex = exerciseIndex,
    ).withExplicitRmLoads(target)
    val outcome = SessionEditorRulesEngine.evaluateApply(
        session = target,
        defaults = defaults,
        partId = partId,
        exerciseIndex = exerciseIndex,
    )
    if (outcome is ApplyRulesOutcome.Applied) {
        val updatedTarget = transformedTarget.copy(lastModifiedAtMs = System.currentTimeMillis())
        val base = state.session ?: return ApplyRulesOutcome.NoChanges
        val updatedBase = when (state.activeVariant) {
            WeekVariant.A -> updatedTarget
            WeekVariant.B -> base.copy(sessionB = updatedTarget)
            WeekVariant.C -> base.copy(sessionC = updatedTarget)
            WeekVariant.D -> base.copy(sessionD = updatedTarget)
        }
        val committedState = state.copy(
            session = updatedBase,
            dayOfWeek = updatedTarget.dayOfWeek ?: state.dayOfWeek,
            hasUnsavedChanges = updatedBase != state.originalSession,
        )
        replaceUiState(committedState)
        // Persistir el mismo estado que acaba de recibir la UI evita que cerrar
        // y reabrir el editor recupere la sesión anterior desde el draft.
        scheduleEditorAnalysis()
        // Capture/invalidate the delayed snapshot first; then the immediate
        // durable draft write receives the newest revision and cannot be made
        // stale by this same edit's debounce setup.
        scheduleAutoSave()
        persistDraft(committedState)
        closeSheet()
    }
    // En NoChanges / ScopeNotFound la sheet queda abierta para que el usuario ajuste valores.
    return outcome
}

fun SessionEditorViewModel.patchRuleDefaults(
    partId: String? = null,
    transform: (SessionEditorRuleDefaults) -> SessionEditorRuleDefaults,
) {
    updateUi { state ->
        if (partId == null) {
            state.copy(ruleDefaults = transform(state.ruleDefaults))
        } else {
            val current = state.partRuleDefaults[partId] ?: state.ruleDefaults
            val newMap = state.partRuleDefaults.toMutableMap()
            newMap[partId] = transform(current)
            state.copy(partRuleDefaults = newMap)
        }
    }
    // F0 C1: persist draft inmediato sin tocar session.lastModifiedAtMs ni AUGE
    persistDraft()
}

fun SessionEditorViewModel.updateRuleDefaults(
    partId: String? = null,
    setCount: Int? = null,
    reps: Int? = null,
    rpe: Double? = null,
    normalRestSeconds: Int? = null,
    betweenSidesRestSeconds: Int? = null,
    supersetBetweenRestSeconds: Int? = null,
    supersetRoundRestSeconds: Int? = null,
    applyToNewItems: Boolean? = null,
    intensityType: DefaultIntensityType? = null,
) {
    updateUi { state ->
        if (partId == null) {
            state.copy(
                ruleDefaults = state.ruleDefaults.copy(
                    setCount = setCount ?: state.ruleDefaults.setCount,
                    reps = reps ?: state.ruleDefaults.reps,
                    rpe = rpe ?: state.ruleDefaults.rpe,
                    normalRestSeconds = normalRestSeconds ?: state.ruleDefaults.normalRestSeconds,
                    betweenSidesRestSeconds = betweenSidesRestSeconds ?: state.ruleDefaults.betweenSidesRestSeconds,
                    supersetBetweenRestSeconds = supersetBetweenRestSeconds ?: state.ruleDefaults.supersetBetweenRestSeconds,
                    supersetRoundRestSeconds = supersetRoundRestSeconds ?: state.ruleDefaults.supersetRoundRestSeconds,
                    applyToNewItems = applyToNewItems ?: state.ruleDefaults.applyToNewItems,
                    intensityType = intensityType ?: state.ruleDefaults.intensityType,
                )
            )
        } else {
            val current = state.partRuleDefaults[partId] ?: state.ruleDefaults
            val updatedPart = current.copy(
                setCount = setCount ?: current.setCount,
                reps = reps ?: current.reps,
                rpe = rpe ?: current.rpe,
                normalRestSeconds = normalRestSeconds ?: current.normalRestSeconds,
                betweenSidesRestSeconds = betweenSidesRestSeconds ?: current.betweenSidesRestSeconds,
                supersetBetweenRestSeconds = supersetBetweenRestSeconds ?: current.supersetBetweenRestSeconds,
                supersetRoundRestSeconds = supersetRoundRestSeconds ?: current.supersetRoundRestSeconds,
                applyToNewItems = applyToNewItems ?: current.applyToNewItems,
                intensityType = intensityType ?: current.intensityType,
            )
            val newMap = state.partRuleDefaults.toMutableMap()
            newMap[partId] = updatedPart
            state.copy(partRuleDefaults = newMap)
        }
    }
    // F0 C1: draft local no se pierde al salir sin Aplicar
    persistDraft()
}

fun SessionEditorViewModel.openMobilityPicker(partId: String?, exerciseId: String) {
    updateUi {
        it.copy(
            sheet = SessionEditorSheet.MOBILITY_PICKER,
            quickActionsPartId = partId,
            quickActionsExerciseId = exerciseId,
            pickerTargetPartId = null,
            pickerTargetExerciseId = null,
            warmupExerciseId = null,
            searchQuery = "",
        )
    }
}

fun SessionEditorViewModel.updateRuleLimits(maxRPE: Double?, maxExercisesPerMuscle: Int?) {
    updateUi { state ->
        state.copy(
            ruleLimits = SessionEditorRulesEngine.normalizeRuleLimits(
                existing = state.ruleLimits,
                maxRPE = maxRPE,
                maxExercisesPerMuscle = maxExercisesPerMuscle,
            )
        )
    }
    persistDraft()
}

fun SessionEditorViewModel.updateAdvancedRuleLimits(
    maxVolumePerMuscleSession: Double?,
    maxVolumePerMuscleWeekly: Double?,
    maxSamePatternPerSession: Int?,
    rigidLimits: Boolean,
) {
    updateUi { state ->
        state.copy(
            ruleLimits = SessionEditorRulesEngine.normalizeAdvancedRuleLimits(
                existing = state.ruleLimits,
                maxVolumePerMuscleSession = maxVolumePerMuscleSession,
                maxVolumePerMuscleWeekly = maxVolumePerMuscleWeekly,
                maxSamePatternPerSession = maxSamePatternPerSession,
                rigidLimits = rigidLimits,
            )
        )
    }
    persistDraft()
}

fun SessionEditorViewModel.applyGlobalIntensityAdjustment(
    targetMode: IntensityMode,
    value: Double,
    targetMuscles: Set<String>?,
) {
    updateSession { session ->
        SessionEditorRulesEngine.applyGlobalIntensityAdjustment(
            session = session,
            targetMode = targetMode,
            value = value,
            targetMuscles = targetMuscles,
            exerciseIndex = exerciseIndex,
        )
    }
}

/** Ventana para deshacer el borrado de un ejercicio desde la lista (ER1b): el ejercicio sigue en la sesión mientras tanto. */
internal const val EXERCISE_REMOVAL_UNDO_WINDOW_MS = 5_000L

/**
 * Borrado de un ejercicio pendiente de confirmar (ER1b). Con [supersetGroupId] sale de su superserie; si no, sale de la sesión o de su grupo.
 * Lo guarda [SessionEditorUiState.pendingExerciseRemoval] y lo lee la lista para poner el aviso «Deshacer» en su sitio.
 */
data class PendingExerciseRemoval(
    val token: Long,
    val partId: String?,
    val exerciseId: String,
    val supersetGroupId: String?,
)

/**
 * Deslizar un ejercicio para quitarlo (ER1b): el ejercicio se queda en la sesión 5 s, con «Ejercicio eliminado» y «Deshacer» en su sitio.
 * Si nadie lo deshace, se quita de verdad; deshacer lo deja donde estaba, sin tocar el orden ni las superseries.
 */
fun SessionEditorViewModel.requestExerciseRemoval(partId: String?, exerciseId: String, supersetGroupId: String? = null) {
    // Si había otro borrado pendiente, se confirma ya: solo hay un aviso a la vez.
    commitPendingExerciseRemoval()
    val token = System.nanoTime()
    updateUi { it.copy(pendingExerciseRemoval = PendingExerciseRemoval(token, partId, exerciseId, supersetGroupId)) }
    viewModelScope.launch {
        delay(EXERCISE_REMOVAL_UNDO_WINDOW_MS)
        if (uiState.value.pendingExerciseRemoval?.token == token) commitPendingExerciseRemoval()
    }
}

/** Deshace el borrado pendiente: el ejercicio se queda donde estaba. */
fun SessionEditorViewModel.undoExerciseRemoval() {
    updateUi { it.copy(pendingExerciseRemoval = null) }
}

/** Quita de verdad el ejercicio cuyo borrado está pendiente, si lo hay. */
fun SessionEditorViewModel.commitPendingExerciseRemoval() {
    val pending = uiState.value.pendingExerciseRemoval ?: return
    updateUi { it.copy(pendingExerciseRemoval = null) }
    val groupId = pending.supersetGroupId
    if (groupId != null) {
        removeExerciseFromSupersetGroup(groupId, pending.partId, pending.exerciseId)
    } else {
        removeExercise(pending.partId, pending.exerciseId)
    }
}
