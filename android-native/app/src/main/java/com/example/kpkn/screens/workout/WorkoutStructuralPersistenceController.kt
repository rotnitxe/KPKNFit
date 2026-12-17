package com.example.kpkn.screens.workout

import com.example.kpkn.data.exercises.catalogExerciseIndex
import com.example.kpkn.data.models.Block
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.Macrocycle
import com.example.kpkn.data.models.ManualOverrideScope
import com.example.kpkn.data.models.Mesocycle
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.ProgramWeek
import com.example.kpkn.data.models.ReplacementPersistenceScopeV2
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.WeekVariant
import com.example.kpkn.data.models.WorkoutContextProfile
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.data.models.isEffectivelyUnilateral
import com.example.kpkn.data.models.supersetGroupRefOrLegacyId
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.data.repository.LiveProgramEditCommit
import com.example.kpkn.data.repository.withConfirmedExerciseReferences
import com.example.kpkn.domain.exercises.resolvedCanonicalExerciseId
import com.example.kpkn.domain.training.PlanMaterializer
import com.example.kpkn.domain.training.ProgramProgressEngine
import com.example.kpkn.domain.workout.LiveSessionReorder
import com.example.kpkn.domain.workout.SupersetRules
import com.example.kpkn.domain.workout.WorkoutStructuralEditor
import com.example.kpkn.domain.workout.WorkoutTagResolver
import com.example.kpkn.domain.workout.expectedSidesForSetIndex
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Structural session mutations and program-persistence for live edits / replacements.
 */
class WorkoutStructuralPersistenceController(
    private val repository: ProgramRepository,
    private val programId: String,
    private val sessionId: String,
    private val finishController: WorkoutFinishController,
    private val getState: () -> WorkoutUiState,
    private val updateState: ((WorkoutUiState) -> WorkoutUiState) -> Unit,
    private val ports: Ports,
    private val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
) {
    interface Ports {
        fun canMutateWorkout(): Boolean = true
        fun onMutationRejected(message: String) = Unit
        fun onScopeNotice(message: String) = Unit
        /** True when the production owner has taken the candidate through its durable write lane. */
        fun commitStructuralState(base: WorkoutUiState, candidate: WorkoutUiState): Boolean = false
        fun visibleExercises(state: WorkoutUiState): List<Exercise>
        fun sessionForActiveMode(base: Session, mode: WeekVariant): Session
        fun normalizeSupersetsForWorkout(session: Session): Session
        fun canonicalExerciseKey(exercise: Exercise): String
        fun activeContextProfile(exerciseId: String): WorkoutContextProfile?
        fun defaultContextProfileForExercise(exercise: Exercise): WorkoutContextProfile
        fun refreshLoadSuggestions(state: WorkoutUiState)
        fun persistOngoingState()
        fun invalidateEditorDraft()
        fun invalidateEditorDraft(liveModifiedAtMs: Long) = invalidateEditorDraft()
        fun firstIncompleteStepKey(state: WorkoutUiState): String?
        fun stepKeyExists(state: WorkoutUiState, stepKey: String?): Boolean
        suspend fun awaitRecordingIdle(timeoutMs: Long = 5_000L): Boolean = true
    }

    private var deferredReplacementPrompt: PendingReplacementPersistencePrompt? = null
    private val persistenceMutex = Mutex()
    private val structuralCommitInFlight = AtomicBoolean(false)
    private val replacementCommitInFlight = AtomicBoolean(false)
    private val activePersistenceJobs = java.util.Collections.synchronizedSet(mutableSetOf<Job>())

    internal suspend fun awaitPendingPersistence() {
        while (true) {
            val snapshot = synchronized(activePersistenceJobs) { activePersistenceJobs.toList() }
            if (snapshot.isEmpty()) break
            snapshot.forEach { it.join() }
        }
    }

    private fun launchPersistenceWork(block: suspend () -> Unit) {
        val job = coroutineScope.launch(
            context = Dispatchers.Main.immediate,
            start = CoroutineStart.LAZY,
        ) {
            persistenceMutex.withLock {
                block()
            }
        }
        activePersistenceJobs.add(job)
        job.invokeOnCompletion { activePersistenceJobs.remove(job) }
        job.start()
    }

    suspend fun commitStructuralPersistence(scope: ReplacementPersistenceScopeV2) {
        ports.awaitRecordingIdle()
        if (!ports.canMutateWorkout()) return
        val state = getState()
        val change = state.pendingStructuralPersistence ?: return
        if (programId.isBlank() || scope == ReplacementPersistenceScopeV2.SESSION_ONLY) {
            updateState { current ->
                current.copy(
                    pendingStructuralPersistence = if (current.pendingStructuralPersistence == change) null else current.pendingStructuralPersistence,
                    pendingStructuralChanges = current.pendingStructuralChanges.filterNot { it.operationId == change.operationId },
                )
            }
            ports.persistOngoingState()
            publishVolumeAdvanceIfNeeded()
            return
        }

        if (!structuralCommitInFlight.compareAndSet(false, true)) return
        launchPersistenceWork {
            try {
                persistSingleStructuralChange(change, getState(), notifyRejections = true)
                ports.persistOngoingState()
                publishVolumeAdvanceIfNeeded()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                runCatching {
                    android.util.Log.w("WorkoutPersistence", "commitStructuralPersistence failed", error)
                }
                ports.onMutationRejected("No se pudo guardar el cambio en el programa. Se conserva tu sesión; reintenta o elige «Solo hoy».")
            } finally {
                structuralCommitInFlight.set(false)
            }
        }
    }

    suspend fun commitAllPendingStructuralChanges(scope: ReplacementPersistenceScopeV2) {
        ports.awaitRecordingIdle()
        if (!ports.canMutateWorkout()) return
        val state = getState()
        if (state.pendingStructuralChanges.isEmpty() && state.pendingStructuralPersistence == null) return
        if (programId.isBlank() || scope == ReplacementPersistenceScopeV2.SESSION_ONLY) {
            updateState {
                it.copy(
                    pendingStructuralPersistence = null,
                    pendingStructuralChanges = emptyList(),
                )
            }
            ports.persistOngoingState()
            publishVolumeAdvanceIfNeeded()
            return
        }
        if (!structuralCommitInFlight.compareAndSet(false, true)) return
        launchPersistenceWork {
            try {
                val queue = getState().pendingStructuralChanges.toList()
                for (change in queue) {
                    val ok = persistSingleStructuralChange(change, getState(), notifyRejections = true)
                    if (!ok) break
                }
                ports.persistOngoingState()
                publishVolumeAdvanceIfNeeded()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                runCatching {
                    android.util.Log.w("WorkoutPersistence", "commitAllPendingStructuralChanges failed", error)
                }
                ports.onMutationRejected("No se pudo guardar uno de los cambios en el programa. Reintenta o elige «Solo hoy».")
            } finally {
                structuralCommitInFlight.set(false)
            }
        }
    }

    private suspend fun persistSingleStructuralChange(
        change: PendingStructuralChange,
        state: WorkoutUiState,
        notifyRejections: Boolean,
    ): Boolean {
        val nowMs = System.currentTimeMillis()
        val program = repository.getProgramById(programId)
        val location = program?.let { findSessionLocation(it, sessionId, state) }
        val effectiveScope = sanitizeLiveEditPersistenceScope(program, ReplacementPersistenceScopeV2.PERMANENT)
        if (effectiveScope == ReplacementPersistenceScopeV2.PERMANENT &&
            program != null && location != null && hasDuplicateSessionIdentityInWeek(program, location)
        ) {
            if (notifyRejections) {
                ports.onMutationRejected(
                    "No se pudo guardar permanentemente: la semana activa contiene sesiones con el mismo identificador. " +
                        "La edición se conserva en esta sesión y el programa no se modificó.",
                )
            }
            return false
        }
        var sourceOnlyBecauseLineageIsMissing = false
        var skippedFutureCount = 0
        var alreadySynced = false
        var sourceExerciseMissingFromProgram = false
        val saved = if (effectiveScope == ReplacementPersistenceScopeV2.PERMANENT && program != null && location != null) {
            val source = sourceSessionAtLocation(program, location) ?: return false
            val expectedLineage = ((change as? PendingStructuralChange.UpdateExercisePrescription)?.sourceLogicalLineageId
                ?: state.session?.logicalLineageId)
                ?.takeIf { it.isNotBlank() }
                ?: logicalLineageFor(program, source)
            val hasFutureWeeks = com.example.kpkn.domain.training.ProgramLineageNormalizer.hasFutureWeeksOfVariant(
                program = program,
                sourceWeekOrdinal = location.programWeekOrdinal,
                variant = location.weekVariant,
            )
            sourceOnlyBecauseLineageIsMissing = expectedLineage.isNullOrBlank() && hasFutureWeeks
            repository.commitLiveProgramLineageEditNow(
                programId = programId,
                weekId = location.weekId,
                macroIndex = location.macroIndex,
                mesoIndex = location.mesoIndex,
                sessionId = sessionId,
                variant = when (change) {
                    is PendingStructuralChange.UpdateExercisePrescription -> change.activeMode
                    is PendingStructuralChange.AddSuperset -> change.activeMode
                    else -> state.activeMode
                },
                operationId = change.operationId,
                reason = structuralChangeReason(change),
                transform = { latestProgram ->
                    val latestLocation = findSessionLocation(latestProgram, sessionId, state) ?: return@commitLiveProgramLineageEditNow null
                    if (!sameSourceLocation(location, latestLocation)) return@commitLiveProgramLineageEditNow null
                    val latestSource = sourceSessionAtLocation(latestProgram, latestLocation)
                        ?: return@commitLiveProgramLineageEditNow null
                    if (expectedLineage != null && !sameLogicalLineage(expectedLineage, logicalLineageFor(latestProgram, latestSource))) {
                        return@commitLiveProgramLineageEditNow null
                    }
                    val result = applyStructuralChangeToBlockResult(
                        latestProgram,
                        latestLocation,
                        change,
                        state,
                        nowMs,
                        expectedLineage,
                    )
                    skippedFutureCount = result.skippedFutures
                    sourceExerciseMissingFromProgram = result.sourceMissing
                    if (result.sourceMissing) {
                        return@commitLiveProgramLineageEditNow null
                    }
                    val programWithRefs = if (
                        change is PendingStructuralChange.UpdateExercisePrescription &&
                        (change.exerciseBefore?.reference1RM != change.exerciseAfter?.reference1RM ||
                            change.exerciseBefore?.referenceTrainingMax != change.exerciseAfter?.referenceTrainingMax)
                    ) {
                        val updatedSourceEx = findSessionLocation(result.program, sessionId, state)
                            ?.let { sourceSessionAtLocation(result.program, it) }
                            ?.let { ports.sessionForActiveMode(it, change.activeMode) }
                            ?.allExercises()
                            ?.firstOrNull { it.id == change.exerciseId }
                        if (updatedSourceEx != null) {
                            repository.withConfirmedExerciseReferences(
                                previous = latestProgram,
                                updated = result.program,
                                exercises = listOf(updatedSourceEx),
                                nowMs = nowMs,
                                sourceId = "live-reference:${change.operationId}",
                                reason = "Referencia confirmada en entrenamiento",
                            )
                        } else result.program
                    } else result.program
                    if (programWithRefs == latestProgram) {
                        if (result.sourceMatched && result.skippedFutures == 0) {
                            alreadySynced = true
                        }
                        return@commitLiveProgramLineageEditNow null
                    }
                    applyManualOverridesForChangedSessions(
                        before = latestProgram,
                        after = programWithRefs,
                        reason = "Edición permanente en vivo",
                        nowMs = nowMs,
                        sourceSessionId = sessionId,
                        sourceWeekId = location.weekId,
                        templateSource = expectedLineage != null && latestProgram.simpleProgramKind == com.example.kpkn.data.models.SimpleProgramKind.CYCLIC,
                    )
                },
            ) != null
        } else false
        if (!saved && !alreadySynced) {
            runCatching {
                android.util.Log.w(
                    "WorkoutPersistence",
                    "commitStructuralPersistence rejected programId=$programId sessionId=$sessionId change=${change::class.simpleName} sourceMissing=$sourceExerciseMissingFromProgram",
                )
            }
            if (notifyRejections) {
                val isSingleExerciseChange = change is PendingStructuralChange.UpdateExercisePrescription ||
                    change is PendingStructuralChange.AddSet ||
                    change is PendingStructuralChange.RemoveSet ||
                    change is PendingStructuralChange.RemoveExercise
                val message = if (sourceExerciseMissingFromProgram && isSingleExerciseChange) {
                    "Este ejercicio solo existe en la sesión de hoy y no forma parte del programa."
                } else {
                    "No se pudo guardar el cambio en el programa. Se conserva tu sesión; reintenta o elige «Solo hoy»."
                }
                ports.onMutationRejected(message)
            }
            return false
        }
        if (sourceOnlyBecauseLineageIsMissing) {
            ports.onScopeNotice("El cambio se guardó solo en esta sesión; las semanas futuras no se modificaron.")
        } else if (skippedFutureCount > 0) {
            ports.onScopeNotice("Se guardó el cambio. Algunas semanas futuras con estructura distinta se conservaron sin cambios.")
        }
        ports.invalidateEditorDraft(nowMs)
        updateState { current ->
            current.copy(
                pendingStructuralPersistence = if (current.pendingStructuralPersistence?.operationId == change.operationId) {
                    null
                } else current.pendingStructuralPersistence,
                pendingStructuralChanges = current.pendingStructuralChanges.filterNot { it.operationId == change.operationId },
            )
        }
        return true
    }

    private fun publishVolumeAdvanceIfNeeded() {
        val currentSession = getState().session
        if (currentSession != null && programId.isNotEmpty()) {
            val deltas = finishController.computeVolumeDelta(currentSession, getState().completedSets)
            if (deltas.isNotEmpty()) {
                updateState { it.copy(
                    pendingVolumeAdvances = deltas,
                    showVolumeAdvanceModal = true,
                )}
            }
        }
    }

    private fun applyManualOverridesForChangedSessions(
        before: Program,
        after: Program,
        reason: String,
        nowMs: Long,
        sourceSessionId: String? = null,
        sourceWeekId: String? = null,
        templateSource: Boolean = false,
    ): Program {
        var result = after
        val beforeSessions = before.macrocycles
            .flatMap { it.blocks }
            .flatMap { it.mesocycles }
            .flatMap { it.weeks }
            .flatMap { week -> week.sessions.map { (week.id to it.id) to it } }
            .toMap()
        after.macrocycles
            .flatMap { it.blocks }
            .flatMap { it.mesocycles }
            .flatMap { it.weeks }
            .forEach { week ->
                week.sessions.forEach { session ->
                    val prev = beforeSessions[week.id to session.id]
                    if (prev != session) {
                        result = PlanMaterializer.withManualSessionOverride(
                            program = result,
                            sessionId = session.id,
                            weekId = week.id,
                            weekOccurrence = null,
                            recipeDayId = session.allExercises().firstNotNullOfOrNull { it.recipeDayId },
                            scope = if (week.id != sourceWeekId || session.id != sourceSessionId || templateSource) {
                                ManualOverrideScope.TEMPLATE_FUTURE_OCCURRENCES
                            } else ManualOverrideScope.SESSION,
                            reason = reason,
                            nowMs = nowMs,
                        )
                    }
                }
            }
        return result
    }

    private fun structuralChangeReason(change: PendingStructuralChange): String = when (change) {
        is PendingStructuralChange.AddSet -> "Añadió una serie a ${change.exerciseName}"
        is PendingStructuralChange.AddExercise -> "Añadió ${change.newExerciseName}"
        is PendingStructuralChange.AddExercises -> "Añadió ${change.newExerciseNames.size} ejercicios"
        is PendingStructuralChange.AddSuperset -> "Creó una superserie"
        is PendingStructuralChange.ReorderExercises -> "Reordenó ejercicios"
        is PendingStructuralChange.RemoveSet -> "Quitó una serie de ${change.exerciseName}"
        is PendingStructuralChange.RemoveExercise -> "Quitó ${change.exerciseName}"
        is PendingStructuralChange.RemoveExercises -> "Quitó ${change.exerciseNames.size} ejercicios"
        is PendingStructuralChange.DissolveSuperset -> "Disolvió una superserie"
        is PendingStructuralChange.SetExerciseRom -> "Actualizó el registro de ROM"
        is PendingStructuralChange.SetSessionTargetDuration -> "Actualizó la duración objetivo"
        is PendingStructuralChange.UpdateExercisePrescription -> "Actualizó la prescripción de ${change.exerciseName}"
    }

    private data class BlockStructuralResult(
        val program: Program,
        val sourceChanged: Boolean,
        val sourceMatched: Boolean,
        val sourceMissing: Boolean,
        val skippedFutures: Int,
    )

    private fun applyStructuralChangeToBlock(
        program: Program,
        location: SessionLocationCursor,
        change: PendingStructuralChange,
        state: WorkoutUiState,
        nowMs: Long = System.currentTimeMillis(),
        expectedLineage: String? = null,
    ): Program = applyStructuralChangeToBlockResult(
        program = program,
        location = location,
        change = change,
        state = state,
        nowMs = nowMs,
        expectedLineage = expectedLineage,
    ).program

    private fun applyStructuralChangeToBlockResult(
        program: Program,
        location: SessionLocationCursor,
        change: PendingStructuralChange,
        state: WorkoutUiState,
        nowMs: Long = System.currentTimeMillis(),
        expectedLineage: String? = null,
    ): BlockStructuralResult {
        val sourceSession = program.macrocycles.getOrNull(location.macroIndex)
            ?.blocks?.getOrNull(location.blockIndex)?.mesocycles
            ?.getOrNull(location.mesoLocalIndex)
            ?.weeks
            ?.firstOrNull { it.id == location.weekId }
            ?.sessions
            ?.firstOrNull { it.id == sessionId }
            ?: return BlockStructuralResult(program, sourceChanged = false, sourceMatched = false, sourceMissing = true, skippedFutures = 0)
        if (expectedLineage != null && !sameLogicalLineage(expectedLineage, logicalLineageFor(program, sourceSession))) {
            return BlockStructuralResult(program, sourceChanged = false, sourceMatched = false, sourceMissing = false, skippedFutures = 0)
        }

        var sourceChanged = false
        var futureChanged = false
        var sourceMatched = false
        var sourceFailed = false
        var skippedFutures = 0
        var programWeekOrdinal = 0
        val updated = program.copy(macrocycles = program.macrocycles.mapIndexed { macroIndex, macro ->
            macro.copy(blocks = macro.blocks.mapIndexed { blockIndex, block ->
                block.copy(mesocycles = block.mesocycles.mapIndexed { mesoLocalIndex, mesocycle ->
                    mesocycle.copy(weeks = mesocycle.weeks.map { week ->
                        val weekOrdinal = programWeekOrdinal++
                        val isSourceWeek = macroIndex == location.macroIndex &&
                            blockIndex == location.blockIndex &&
                            mesoLocalIndex == location.mesoLocalIndex &&
                            week.id == location.weekId
                        val sessions = week.sessions.mapIndexed sessionLoop@{ sessionIndex, target ->
                            val exactSource = isSourceWeek &&
                                sessionIndex == location.sessionSlot &&
                                target.id == sessionId
                            val sameFutureLineage = expectedLineage != null &&
                                weekOrdinal > location.programWeekOrdinal &&
                                (week.variant ?: WeekVariant.A) == (location.weekVariant ?: WeekVariant.A) &&
                                sameLogicalLineage(expectedLineage, logicalLineageFor(program, target))
                            if (!exactSource && !sameFutureLineage) return@sessionLoop target
                            var occurrenceFailed = false
                            val changedSession = applyPendingStructuralChangeToSession(
                                target,
                                change,
                                state,
                                isSourceOccurrence = exactSource,
                                onMappingFailure = {
                                    occurrenceFailed = true
                                    if (exactSource) sourceFailed = true else skippedFutures++
                                },
                            )
                            if (exactSource && !occurrenceFailed) sourceMatched = true
                            if (occurrenceFailed || changedSession == target) target else {
                                if (exactSource) sourceChanged = true else futureChanged = true
                                changedSession.copy(lastModifiedAtMs = nowMs)
                            }
                        }
                        if (sessions == week.sessions) week else week.copy(sessions = sessions)
                    })
                })
            })
        })
        val anyChanged = sourceChanged || futureChanged || updated != program
        if (!anyChanged || !sourceMatched || sourceFailed) {
            return BlockStructuralResult(
                program = program,
                sourceChanged = false,
                sourceMatched = sourceMatched && !sourceFailed,
                sourceMissing = sourceFailed,
                skippedFutures = skippedFutures,
            )
        }
        return BlockStructuralResult(
            program = updated,
            sourceChanged = true,
            sourceMatched = true,
            sourceMissing = false,
            skippedFutures = skippedFutures,
        )
    }

    private fun applyPendingStructuralChangeToSession(
        targetSession: Session,
        change: PendingStructuralChange,
        state: WorkoutUiState,
        isSourceOccurrence: Boolean = false,
        onMappingFailure: () -> Unit = {},
    ): Session = withModeSession(
        targetSession,
        when (change) {
            is PendingStructuralChange.AddSuperset -> change.activeMode
            is PendingStructuralChange.UpdateExercisePrescription -> change.activeMode
            else -> state.activeMode
        },
    ) { modeSession ->
        when (change) {
            is PendingStructuralChange.AddSet -> {
                val targetExercise = if (change.targetExercise != null) {
                    resolveExerciseForOccurrence(modeSession, change.targetExercise, isSourceOccurrence)
                } else if (isSourceOccurrence) {
                    change.exerciseSlot?.let { modeSession.exerciseAtSlot(it) }
                        ?: change.exerciseCanonicalKey?.let { key ->
                        modeSession.allExercises().firstOrNull { it.resolvedCanonicalExerciseId().equals(key, ignoreCase = true) }
                    }
                        ?: modeSession.allExercises().firstOrNull { it.id == change.exerciseId }
                } else {
                    change.exerciseCanonicalKey?.takeIf { it.isNotBlank() }?.let { key ->
                        modeSession.allExercises().filter { it.resolvedCanonicalExerciseId().equals(key, ignoreCase = true) }.singleOrNull()
                    }
                }
                val allowOrdinalFallback = !isSourceOccurrence &&
                    targetExercise != null &&
                    change.targetExercise?.hasStableRecipeSlot != true &&
                    change.afterPlannedSlotId.isNullOrBlank() &&
                    targetExercise.sets.none { !it.plannedSlotId.isNullOrBlank() }
                if (targetExercise == null || (!isSourceOccurrence && change.plannedSlotId.isNullOrBlank() && !allowOrdinalFallback)) {
                    onMappingFailure()
                    return@withModeSession modeSession
                }
                modeSession.replaceExerciseById(targetExercise.id) { exercise ->
                    val sets = exercise.sets.toMutableList()
                    val insertionIndex = if (isSourceOccurrence) {
                        sets.size
                    } else when {
                        !change.afterPlannedSlotId.isNullOrBlank() -> {
                            val anchors = sets.mapIndexedNotNull { index, set ->
                                index.takeIf { set.plannedSlotId == change.afterPlannedSlotId }
                            }
                            anchors.singleOrNull()?.plus(1) ?: if (allowOrdinalFallback) {
                                (change.sourceSetOrdinal ?: sets.size).coerceIn(0, sets.size)
                            } else {
                                onMappingFailure()
                                return@replaceExerciseById exercise
                            }
                        }
                        change.sourceSetOrdinal == 0 -> 0
                        change.sourceSetOrdinal == null || change.sourceSetOrdinal == sets.size -> sets.size
                        allowOrdinalFallback -> change.sourceSetOrdinal.coerceIn(0, sets.size)
                        else -> {
                            onMappingFailure()
                            return@replaceExerciseById exercise
                        }
                    }
                    sets.add(
                        insertionIndex,
                        plannedSetAfterLast(
                            exercise,
                            id = if (isSourceOccurrence) change.newSetId else UUID.randomUUID().toString(),
                            plannedSlotId = change.plannedSlotId,
                        ),
                    )
                    WorkoutEditingRules.normalizeLiveEditedExercise(exercise.copy(sets = sets))
                }
            }
            is PendingStructuralChange.AddExercise -> {
                val afterExercise = if (change.afterExerciseTarget != null) {
                    resolveExerciseForOccurrence(modeSession, change.afterExerciseTarget, isSourceOccurrence)
                } else if (isSourceOccurrence) {
                    change.afterExerciseSlot?.let { modeSession.exerciseAtSlot(it) }
                        ?: change.afterExerciseCanonicalKey?.let { key ->
                        modeSession.allExercises().firstOrNull { it.resolvedCanonicalExerciseId().equals(key, ignoreCase = true) }
                    }
                } else null
                val template = change.newExerciseTemplate ?: return@withModeSession modeSession
                if ((!isSourceOccurrence && change.afterExerciseTarget == null && change.afterExerciseId.isNotBlank()) ||
                    (change.afterExerciseTarget != null && afterExercise == null) ||
                    (change.afterExerciseId.isNotBlank() && afterExercise == null)
                ) {
                    onMappingFailure()
                    return@withModeSession modeSession
                }
                val cloned = if (isSourceOccurrence) {
                    template.copy(id = change.newExerciseId)
                } else {
                    template.copy(
                        id = UUID.randomUUID().toString(),
                        occurrenceId = null,
                        sets = template.sets.map { it.copy(id = UUID.randomUUID().toString()) },
                    )
                }
                if (afterExercise == null) insertExerciseAtEnd(modeSession, cloned)
                else insertExerciseAfter(modeSession, afterExercise.id, cloned)
            }
            is PendingStructuralChange.AddExercises -> {
                var current = modeSession
                var afterId = if (change.afterExerciseTarget != null) {
                    resolveExerciseForOccurrence(modeSession, change.afterExerciseTarget, isSourceOccurrence)?.id
                } else if (isSourceOccurrence) change.afterExerciseId else null
                if ((!isSourceOccurrence && change.afterExerciseTarget == null && !change.afterExerciseId.isNullOrBlank()) ||
                    ((change.afterExerciseTarget != null || change.afterExerciseId != null) && afterId == null) ||
                    (afterId != null && modeSession.allExercises().none { it.id == afterId })
                ) {
                    onMappingFailure()
                    return@withModeSession modeSession
                }
                val templates = change.newExerciseTemplates.takeIf { it.size == change.newExerciseIds.size }
                    ?: run { onMappingFailure(); return@withModeSession modeSession }
                templates.forEach { rawTemplate ->
                    val template = if (isSourceOccurrence) {
                        rawTemplate
                    } else {
                        rawTemplate.copy(
                            id = UUID.randomUUID().toString(),
                            occurrenceId = null,
                            sets = rawTemplate.sets.map { it.copy(id = UUID.randomUUID().toString()) },
                        )
                    }
                    current = if (afterId == null) insertExerciseAtEnd(current, template)
                    else insertExerciseAfter(current, afterId, template)
                    afterId = template.id
                }
                current
            }
            is PendingStructuralChange.AddSuperset -> {
                val liveById = state.session
                    ?.let { ports.sessionForActiveMode(it, change.activeMode) }
                    ?.allExercises()
                    ?.associateBy { it.id }
                    .orEmpty()
                val addedById = change.addedExercises.associateBy { it.id } + liveById
                val clonedLiveById = mutableMapOf<String, Exercise>()
                val mappedIds = if (change.exerciseTargets.isEmpty() && change.addedExercises.isEmpty()) {
                    if (!isSourceOccurrence) {
                        onMappingFailure()
                        return@withModeSession modeSession
                    }
                    val liveIds = liveById.keys
                    change.newExerciseIds.takeIf { ids -> ids.all { it in liveIds } }
                        ?: run { onMappingFailure(); return@withModeSession modeSession }
                } else {
                    change.newExerciseIds.map { sourceId ->
                        val identity = change.exerciseTargets[sourceId]
                        if (identity != null) {
                            resolveExerciseForOccurrence(modeSession, identity, isSourceOccurrence)?.id
                        } else {
                            val template = addedById[sourceId] ?: return@map null
                            if (isSourceOccurrence) {
                                clonedLiveById[sourceId] = template.copy(id = sourceId)
                                sourceId
                            } else {
                                val nextId = UUID.randomUUID().toString()
                                clonedLiveById[nextId] = template.copy(
                                    id = nextId,
                                    occurrenceId = null,
                                    recipeDayId = null,
                                    recipeSlotId = null,
                                    supersetGroupRef = change.groupId,
                                    supersetId = change.groupId,
                                    sets = template.sets.map { it.copy(id = UUID.randomUUID().toString()) },
                                )
                                nextId
                            }
                        }
                    }.takeIf { ids -> ids.all { it != null } }?.filterNotNull()
                        ?: run { onMappingFailure(); return@withModeSession modeSession }
                }
                val mappedAfterTarget = change.afterExerciseTarget?.let {
                    resolveExerciseForOccurrence(modeSession, it, isSourceOccurrence)
                }
                if (change.afterExerciseTarget != null && mappedAfterTarget == null) {
                    onMappingFailure()
                    return@withModeSession modeSession
                }
                val remappedIds = change.newExerciseIds.zip(mappedIds).toMap()
                val mappedAnchor = mappedAfterTarget?.id
                    ?: remappedIds[change.afterExerciseId]
                    ?: change.afterExerciseId
                if (change.afterExerciseId != null && mappedAnchor == null) {
                    onMappingFailure()
                    return@withModeSession modeSession
                }
                val mappedGroup = change.group.copy(
                    exerciseOrder = mappedIds,
                    visualPlacement = change.group.visualPlacement?.copy(
                        anchorExerciseId = change.group.visualPlacement.anchorExerciseId
                            ?.let { remappedIds[it] ?: it },
                    ),
                )
                val replayChange = change.copy(
                    newExerciseIds = mappedIds,
                    afterExerciseId = mappedAnchor,
                    group = mappedGroup,
                )
                replayAddSupersetOnModeSession(
                    modeSession = modeSession,
                    liveExercisesById = clonedLiveById.ifEmpty { liveById },
                    change = replayChange,
                    insertAfter = ::insertExerciseAfter,
                    insertEnd = ::insertExerciseAtEnd,
                )
            }
            is PendingStructuralChange.DissolveSuperset -> {
                val groupId = if (change.targetExercises.isEmpty()) {
                    if (isSourceOccurrence) change.groupId else null
                } else {
                    val targetIds = change.targetExercises.map { resolveExerciseForOccurrence(modeSession, it, isSourceOccurrence)?.id }
                        .takeIf { ids -> ids.all { it != null } }?.filterNotNull()?.toSet()
                        ?: run { onMappingFailure(); return@withModeSession modeSession }
                    modeSession.allSupersetGroups().firstOrNull { group ->
                        targetIds.all { targetId -> targetId in group.exerciseOrder }
                    }?.id ?: run { onMappingFailure(); return@withModeSession modeSession }
                } ?: run { onMappingFailure(); return@withModeSession modeSession }
                SupersetRules.dissolve(modeSession, groupId)
            }
            is PendingStructuralChange.ReorderExercises -> {
                if (change.orderedExerciseTargets.isEmpty()) {
                    if (isSourceOccurrence) reorderSessionByCanonicalKeys(modeSession, change) else {
                        onMappingFailure()
                        modeSession
                    }
                } else {
                    val ids = change.orderedExerciseTargets.map { resolveExerciseForOccurrence(modeSession, it, isSourceOccurrence)?.id }
                        .takeIf { matches -> matches.all { it != null } }?.filterNotNull()
                        ?: run {
                            if (change.orderedExerciseCanonicalKeys.isNotEmpty() &&
                                change.orderedExerciseTargets.none { it.hasStableRecipeSlot }
                            ) {
                                return@withModeSession reorderSessionByCanonicalKeys(modeSession, change)
                            }
                            onMappingFailure()
                            return@withModeSession modeSession
                        }
                    LiveSessionReorder.plan(modeSession, ids).session
                }
            }
            is PendingStructuralChange.RemoveSet -> {
                val targetExercise = if (change.targetExercise != null) {
                    resolveExerciseForOccurrence(modeSession, change.targetExercise, isSourceOccurrence)
                } else if (isSourceOccurrence) {
                    change.exerciseSlot?.let { modeSession.exerciseAtSlot(it) }
                        ?: change.exerciseCanonicalKey?.let { key ->
                        modeSession.allExercises().firstOrNull { it.resolvedCanonicalExerciseId().equals(key, ignoreCase = true) }
                    }
                        ?: modeSession.allExercises().firstOrNull { it.id == change.exerciseId }
                } else {
                    change.exerciseCanonicalKey?.takeIf { it.isNotBlank() }?.let { key ->
                        modeSession.allExercises().filter { it.resolvedCanonicalExerciseId().equals(key, ignoreCase = true) }.singleOrNull()
                    }
                }
                if (targetExercise == null) {
                    onMappingFailure()
                    return@withModeSession modeSession
                }
                val allowOrdinalFallback = !isSourceOccurrence &&
                    change.targetExercise?.hasStableRecipeSlot != true &&
                    targetExercise.sets.none { !it.plannedSlotId.isNullOrBlank() }
                val matchingSetIndices = if (isSourceOccurrence) {
                    change.targetSetId?.let { setId ->
                        targetExercise.sets.mapIndexedNotNull { index, set -> index.takeIf { set.id == setId } }
                    }.orEmpty().ifEmpty {
                        change.plannedSlotId?.takeIf { it.isNotBlank() }?.let { slotId ->
                            targetExercise.sets.mapIndexedNotNull { index, set -> index.takeIf { set.plannedSlotId == slotId } }
                        }.orEmpty()
                    }
                } else {
                    change.plannedSlotId?.takeIf { it.isNotBlank() }?.let { slotId ->
                        targetExercise.sets.mapIndexedNotNull { index, set -> index.takeIf { set.plannedSlotId == slotId } }
                    }.orEmpty()
                }
                val targetSetIndex = when {
                    matchingSetIndices.isNotEmpty() -> matchingSetIndices.singleOrNull()
                    isSourceOccurrence -> change.setIndex.takeIf { it in targetExercise.sets.indices }
                    change.plannedSlotId.isNullOrBlank() &&
                        change.targetExercise?.hasStableRecipeSlot != true &&
                        targetExercise.sets.getOrNull(change.setIndex)?.plannedSlotId.isNullOrBlank() ->
                        change.setIndex.takeIf { it in targetExercise.sets.indices }
                    allowOrdinalFallback -> change.setIndex.takeIf { it in targetExercise.sets.indices }
                    else -> null
                } ?: run { onMappingFailure(); return@withModeSession modeSession }
                WorkoutStructuralEditor.removeSetFromExercise(modeSession, targetExercise.id, targetSetIndex)
            }
            is PendingStructuralChange.RemoveExercise -> {
                val targetExercise = if (change.targetExercise != null) {
                    resolveExerciseForOccurrence(modeSession, change.targetExercise, isSourceOccurrence)
                } else if (isSourceOccurrence) {
                    change.exerciseSlot?.let { modeSession.exerciseAtSlot(it) }
                        ?: change.exerciseCanonicalKey?.let { key ->
                        modeSession.allExercises().firstOrNull { it.resolvedCanonicalExerciseId().equals(key, ignoreCase = true) }
                    }
                        ?: modeSession.allExercises().firstOrNull { it.id == change.exerciseId }
                } else {
                    change.exerciseCanonicalKey?.takeIf { it.isNotBlank() }?.let { key ->
                        modeSession.allExercises().filter { it.resolvedCanonicalExerciseId().equals(key, ignoreCase = true) }.singleOrNull()
                    }
                }
                if (targetExercise == null) {
                    onMappingFailure()
                    return@withModeSession modeSession
                }
                WorkoutStructuralEditor.removeExerciseById(modeSession, targetExercise.id)
            }
            is PendingStructuralChange.RemoveExercises -> {
                val ids = if (change.targetExercises.isNotEmpty()) {
                    change.targetExercises.map { resolveExerciseForOccurrence(modeSession, it, isSourceOccurrence)?.id }
                        .takeIf { matches -> matches.all { it != null } }?.filterNotNull()
                        ?: run { onMappingFailure(); return@withModeSession modeSession }
                } else {
                    if (!isSourceOccurrence) {
                        onMappingFailure()
                        return@withModeSession modeSession
                    }
                    change.exerciseIds
                }
                WorkoutStructuralEditor.removeExercisesByIds(modeSession, ids)
            }
            is PendingStructuralChange.SetExerciseRom -> {
                val targetExercise = change.targetExercise?.let {
                    resolveExerciseForOccurrence(modeSession, it, isSourceOccurrence)
                } ?: if (isSourceOccurrence) {
                    modeSession.allExercises().firstOrNull { it.id == change.exerciseId }
                } else null
                if (targetExercise == null) {
                    onMappingFailure()
                    return@withModeSession modeSession
                }
                modeSession.replaceExerciseById(targetExercise.id) { exercise ->
                    val nextPlannedRom = if (change.trackRom) {
                        change.plannedRom ?: exercise.plannedRom ?: com.example.kpkn.domain.workout.RomTargetCatalog.defaultForMode(
                            com.example.kpkn.data.models.RomScaleMode.PERCENT,
                        )
                    } else {
                        exercise.plannedRom
                    }
                    if (exercise.trackRom == change.trackRom && exercise.plannedRom == nextPlannedRom) {
                        exercise
                    } else {
                        exercise.copy(trackRom = change.trackRom, plannedRom = nextPlannedRom)
                    }
                }
            }
            is PendingStructuralChange.SetSessionTargetDuration -> {
                modeSession.copy(targetDurationMinutes = change.targetDurationMinutes)
            }
            is PendingStructuralChange.UpdateExercisePrescription -> {
                val targetExercise = resolveExerciseForOccurrence(modeSession, change.targetExercise, isSourceOccurrence)
                    ?: run { onMappingFailure(); return@withModeSession modeSession }
                val allowOrdinalFallbackInFuture = !change.targetExercise.hasStableRecipeSlot &&
                    targetExercise.sets.none { !it.plannedSlotId.isNullOrBlank() }
                val sets = targetExercise.sets.toMutableList()
                for (delta in change.setDeltas) {
                    val matching = when {
                        isSourceOccurrence -> {
                            sets.mapIndexedNotNull { index, set -> index.takeIf { set.id == delta.targetSetId } }
                                .ifEmpty {
                                    delta.targetPlannedSlotId?.takeIf { it.isNotBlank() }?.let { slotId ->
                                        sets.mapIndexedNotNull { index, set -> index.takeIf { set.plannedSlotId == slotId } }
                                    }.orEmpty()
                                }
                                .ifEmpty {
                                    listOfNotNull(delta.setOrdinal.takeIf { it in sets.indices })
                                }
                        }
                        !delta.targetPlannedSlotId.isNullOrBlank() -> {
                            sets.mapIndexedNotNull { index, set -> index.takeIf { set.plannedSlotId == delta.targetPlannedSlotId } }
                        }
                        !change.targetExercise.hasStableRecipeSlot &&
                            sets.getOrNull(delta.setOrdinal)?.plannedSlotId.isNullOrBlank() -> {
                            listOfNotNull(delta.setOrdinal.takeIf { it in sets.indices })
                        }
                        allowOrdinalFallbackInFuture -> {
                            listOfNotNull(delta.setOrdinal.takeIf { it in sets.indices })
                        }
                        else -> emptyList()
                    }
                    val targetIndex = matching.singleOrNull()
                    if (targetIndex == null) {
                        if (isSourceOccurrence) {
                            sets.add(
                                delta.setOrdinal.coerceIn(0, sets.size),
                                delta.after.applyTo(ExerciseSet(id = delta.targetSetId, plannedSlotId = delta.targetPlannedSlotId)),
                            )
                            continue
                        }
                        onMappingFailure()
                        return@withModeSession modeSession
                    }
                    val updated = delta.applyTo(sets[targetIndex], source = isSourceOccurrence) ?: run {
                        onMappingFailure()
                        return@withModeSession modeSession
                    }
                    sets[targetIndex] = updated
                }
                for (removal in change.setRemovals) {
                    val matching = when {
                        isSourceOccurrence -> {
                            sets.mapIndexedNotNull { index, set -> index.takeIf { set.id == removal.sourceSetId } }
                                .ifEmpty {
                                    removal.plannedSlotId?.takeIf { it.isNotBlank() }?.let { slotId ->
                                        sets.mapIndexedNotNull { index, set -> index.takeIf { set.plannedSlotId == slotId } }
                                    }.orEmpty()
                                }
                                .ifEmpty {
                                    listOfNotNull(removal.sourceSetOrdinal?.takeIf { it in sets.indices })
                                }
                        }
                        !removal.plannedSlotId.isNullOrBlank() -> {
                            sets.mapIndexedNotNull { index, set -> index.takeIf { set.plannedSlotId == removal.plannedSlotId } }
                        }
                        !change.targetExercise.hasStableRecipeSlot &&
                            removal.sourceSetOrdinal != null &&
                            sets.getOrNull(removal.sourceSetOrdinal)?.plannedSlotId.isNullOrBlank() -> {
                            listOfNotNull(removal.sourceSetOrdinal.takeIf { it in sets.indices })
                        }
                        allowOrdinalFallbackInFuture -> {
                            listOfNotNull(removal.sourceSetOrdinal?.takeIf { it in sets.indices })
                        }
                        else -> emptyList()
                    }
                    val targetIndex = matching.singleOrNull()
                    if (targetIndex == null) {
                        if (isSourceOccurrence) continue
                        onMappingFailure()
                        return@withModeSession modeSession
                    }
                    sets.removeAt(targetIndex)
                }
                for (addition in change.setAdditions.sortedBy { it.setOrdinal }) {
                    val matching = sets.withIndex().filter { (_, set) ->
                        !addition.plannedSlotId.isNullOrBlank() && set.plannedSlotId == addition.plannedSlotId
                    }
                    if (matching.isNotEmpty()) {
                        val alreadyApplied = matching.size == 1 &&
                            SetPrescriptionSnapshot.from(matching.single().value) == addition.prescription
                        if (alreadyApplied) continue
                        onMappingFailure()
                        return@withModeSession modeSession
                    }
                    if (!isSourceOccurrence && addition.plannedSlotId.isNullOrBlank() && !allowOrdinalFallbackInFuture) {
                        onMappingFailure()
                        return@withModeSession modeSession
                    }
                    val insertionIndex = when {
                        !addition.afterPlannedSlotId.isNullOrBlank() -> {
                            val anchors = sets.mapIndexedNotNull { index, set ->
                                index.takeIf { set.plannedSlotId == addition.afterPlannedSlotId }
                            }
                            val anchorIndex = anchors.singleOrNull() ?: if (isSourceOccurrence || allowOrdinalFallbackInFuture) {
                                (addition.setOrdinal - 1).coerceIn(-1, sets.lastIndex)
                            } else {
                                onMappingFailure()
                                return@withModeSession modeSession
                            }
                            anchorIndex + 1
                        }
                        addition.insertAtStart -> 0
                        addition.setOrdinal in 0..sets.size && (isSourceOccurrence || allowOrdinalFallbackInFuture || addition.setOrdinal == sets.size) ->
                            addition.setOrdinal
                        isSourceOccurrence || allowOrdinalFallbackInFuture -> addition.setOrdinal.coerceIn(0, sets.size)
                        else -> {
                            onMappingFailure()
                            return@withModeSession modeSession
                        }
                    }
                    if (insertionIndex !in 0..sets.size) {
                        onMappingFailure()
                        return@withModeSession modeSession
                    }
                    val added = addition.prescription.applyTo(
                        ExerciseSet(
                            id = if (isSourceOccurrence) addition.sourceSetId else UUID.randomUUID().toString(),
                            plannedSlotId = addition.plannedSlotId,
                        ),
                    )
                    sets.add(insertionIndex, added)
                }
                if (change.setOrderIds.isNotEmpty() && sets.size > 1) {
                    val slotBySourceId = buildMap {
                        change.setDeltas.forEach { d -> if (!d.targetPlannedSlotId.isNullOrBlank()) put(d.targetSetId, d.targetPlannedSlotId) }
                        change.setAdditions.forEach { a -> if (!a.plannedSlotId.isNullOrBlank()) put(a.sourceSetId, a.plannedSlotId) }
                        change.setOrderIds.forEachIndexed { idx, srcId ->
                            val slotId = change.setOrderSlotIds.getOrNull(idx)
                            if (!slotId.isNullOrBlank()) put(srcId, slotId)
                        }
                    }
                    if (isSourceOccurrence) {
                        val byId = sets.associateBy { it.id }
                        val reordered = change.setOrderIds.mapNotNull { byId[it] }
                        val seenIds = reordered.map { it.id }.toSet()
                        if (reordered.isNotEmpty()) {
                            sets.clear()
                            sets.addAll(reordered + byId.values.filterNot { it.id in seenIds })
                        }
                    } else {
                        val slotOrder = if (change.setOrderSlotIds.size == change.setOrderIds.size &&
                            change.setOrderSlotIds.all { it.isNotBlank() }
                        ) {
                            change.setOrderSlotIds
                        } else {
                            change.setOrderIds.mapNotNull { slotBySourceId[it] }
                        }
                        if (slotOrder.size == change.setOrderIds.size) {
                            val bySlot = sets.groupBy { it.plannedSlotId }
                            if (slotOrder.all { bySlot[it]?.size == 1 }) {
                                val reordered = slotOrder.mapNotNull { bySlot[it]?.singleOrNull() }
                                val seenIds = reordered.map { it.id }.toSet()
                                if (reordered.isNotEmpty()) {
                                    val remaining = sets.filterNot { it.id in seenIds }
                                    sets.clear()
                                    sets.addAll(reordered + remaining)
                                }
                            }
                        }
                    }
                }
                modeSession.replaceExerciseById(targetExercise.id) { exercise ->
                    val updated = applyExerciseLevelPrescriptionSnapshot(
                        current = exercise.copy(sets = sets),
                        before = change.exerciseBefore,
                        after = change.exerciseAfter,
                        source = isSourceOccurrence,
                    )
                    val block = updated.apreBlock
                    if (block != null && (!isSourceOccurrence || block.setIds.any { id -> updated.sets.none { it.id == id } })) {
                        val slotBySourceId = buildMap {
                            change.setDeltas.forEach { d -> if (!d.targetPlannedSlotId.isNullOrBlank()) put(d.targetSetId, d.targetPlannedSlotId) }
                            change.setAdditions.forEach { a -> if (!a.plannedSlotId.isNullOrBlank()) put(a.sourceSetId, a.plannedSlotId) }
                            change.setOrderIds.forEachIndexed { idx, srcId ->
                                val slotId = change.setOrderSlotIds.getOrNull(idx)
                                if (!slotId.isNullOrBlank()) put(srcId, slotId)
                            }
                        }
                        val targetBySlot = updated.sets.mapNotNull { s -> s.plannedSlotId?.let { it to s.id } }.toMap()
                        val remappedIds = block.setIds.mapIndexedNotNull { pos, sourceSetId ->
                            val direct = updated.sets.firstOrNull { it.id == sourceSetId }?.id
                            val viaSlot = slotBySourceId[sourceSetId]?.let { targetBySlot[it] }
                            val viaOrdinal = updated.sets.getOrNull(pos)?.id
                            direct ?: viaSlot ?: viaOrdinal
                        }
                        if (remappedIds.size == block.setIds.size && remappedIds.distinct().size == remappedIds.size) {
                            updated.copy(apreBlock = block.copy(setIds = remappedIds))
                        } else updated
                    } else updated
                }
            }
        }
    }

    private fun uniqueExerciseFor(session: Session, identity: LiveExerciseSlotIdentity): Exercise? =
        session.allExercises().filter(identity::matches).singleOrNull()

    private fun resolveExerciseForOccurrence(
        modeSession: Session,
        identity: LiveExerciseSlotIdentity,
        isSourceOccurrence: Boolean,
    ): Exercise? {
        uniqueExerciseFor(modeSession, identity)?.let { return it }
        val all = modeSession.allExercises()
        if (isSourceOccurrence) {
            all.filter { it.id == identity.exerciseId }.singleOrNull()?.let { return it }
        }
        if (identity.hasStableRecipeSlot) return null

        val configCandidates = identity.catalogConfigurationId?.takeIf { it.isNotBlank() }?.let { configId ->
            all.filter { it.catalogConfigurationId == configId }
        }.orEmpty()
        val candidates = configCandidates.ifEmpty {
            identity.canonicalExerciseKey?.takeIf { it.isNotBlank() }?.let { key ->
                all.filter { it.resolvedCanonicalExerciseId().equals(key, ignoreCase = true) }
            }.orEmpty()
        }
        if (candidates.size == 1) return candidates.single()
        if (candidates.size > 1) {
            identity.occurrenceOrdinalOfCanonical?.let { ordinal ->
                candidates.getOrNull(ordinal)?.let { return it }
            }
            identity.exerciseSlotIndex?.let { slotIdx ->
                val atSlot = modeSession.exerciseAtSlot(slotIdx)
                if (atSlot != null && atSlot in candidates) return atSlot
            }
            return null
        }
        if (isSourceOccurrence) {
            identity.exerciseSlotIndex?.let { slotIdx ->
                val atSlot = modeSession.exerciseAtSlot(slotIdx)
                if (atSlot != null && atSlot.id == identity.exerciseId) return atSlot
            }
        }
        return null
    }

    private fun findTargetSession(
        program: Program,
        location: SessionLocationCursor,
        state: WorkoutUiState,
    ): Session? {
        val weekIdInProgram = programWeekId(program, state.weekId)
        return program.macrocycles
            .getOrNull(location.macroIndex)?.blocks
            ?.flatMap { it.mesocycles }
            ?.getOrNull(location.mesoIndex)?.weeks
            ?.firstOrNull { it.id == weekIdInProgram }
            ?.sessions
            ?.firstOrNull { it.id == sessionId }
    }

    /**
     * El id con el que el programa guarda la semana de la sesión (LV4, 10.1). En un programa simple cíclico la sesión en vivo trabaja con
     * el id de la INSTANCIA de la semana (`inst_c1_<plantilla>`) y el programa guarda la semana por el de su PLANTILLA: buscarla por el id
     * de la instancia no encontraba nada y «guardar para siempre» (reordenar, agregar, quitar…) no guardaba nada. Si el programa ya tiene una
     * semana con ese id exacto se usa; si no, el de su plantilla.
     */
    private fun programWeekId(program: Program, weekId: String): String {
        val exact = program.macrocycles.any { macro ->
            macro.blocks.any { block -> block.mesocycles.any { meso -> meso.weeks.any { it.id == weekId } } }
        }
        return if (exact) weekId else ProgramProgressEngine.templateWeekIdFromInstance(weekId) ?: weekId
    }

    private fun reorderSessionByCanonicalKeys(
        session: Session,
        change: PendingStructuralChange.ReorderExercises,
    ): Session {
        val keys = change.orderedExerciseCanonicalKeys
        if (keys.isEmpty()) return session
        // Las claves canónicas de la sesión de cada semana dan los ids de SUS ejercicios en el orden pedido (lo que no case va detrás);
        // el reparto entre grupos es el mismo que en vivo.
        val ordered = reorderExercisesByCanonicalKeys(session.allExercises(), keys)
        return LiveSessionReorder.plan(session, ordered.map { it.id }).session
    }

    private fun reorderExercisesByCanonicalKeys(
        exercises: List<Exercise>,
        keys: List<String>,
    ): List<Exercise> {
        val pools = exercises.groupBy { it.resolvedCanonicalExerciseId().lowercase() }
            .mapValues { (_, value) -> value.toMutableList() }
            .toMutableMap()
        val selected = keys.mapNotNull { key -> pools[key.lowercase()]?.removeFirstOrNull() }
        val selectedIds = selected.map { it.id }.toSet()
        return selected + exercises.filterNot { it.id in selectedIds }
    }

    @Suppress("UNUSED_PARAMETER")
    fun applySessionMutation(
        updatedSession: Session,
        preferredExerciseId: String? = null,
        preferredSetId: String? = null,
        persistToProgram: Boolean = false,
        candidateTransform: (WorkoutUiState) -> WorkoutUiState = { it },
    ) {
        if (!ports.canMutateWorkout()) return
        val state = getState()
        val previousSession = state.session
        val pendingPlan = pendingLateralityPlan(state, updatedSession)
        pendingPlan.rejection?.let { ports.onMutationRejected(it); return }
        val normalizedSession = ports.normalizeSupersetsForWorkout(pendingPlan.session)
        val previousMode = previousSession?.let { ports.sessionForActiveMode(it, state.activeMode) }
        val nextMode = ports.sessionForActiveMode(normalizedSession, state.activeMode)
        val preserved = preserveWorkoutRecords(state, normalizedSession)
        val remappedCompleted = preserved.completed
        val remappedOmitted = if (previousSession != null) {
            remapIndexKeyedSet(checkNotNull(previousMode), nextMode, state.omittedSetKeys)
        } else {
            state.omittedSetKeys
        }
        val remappedDraftsBefore = if (previousSession != null) {
            remapIndexKeyedMap(checkNotNull(previousMode), nextMode, state.setDrafts)
        } else {
            state.setDrafts
        }
        val remappedOverrides = if (previousSession != null) {
            remapIndexKeyedMap(checkNotNull(previousMode), nextMode, state.manualLoadOverrides)
        } else {
            state.manualLoadOverrides
        }
        val remappedLoadModesBefore = if (previousSession != null) {
            remapIndexKeyedMap(checkNotNull(previousMode), nextMode, state.persistedLoadModeBySet)
        } else {
            state.persistedLoadModeBySet
        }
        val remappedAdvanced = if (previousSession != null) {
            remapIndexKeyedMap(checkNotNull(previousMode), nextMode, state.setAdvancedFeedback)
        } else {
            state.setAdvancedFeedback
        }
        // Si el plan de una serie cambia (p. ej. su tipo de carga en «Editar series»), manda sobre lo que la sesión recordaba de ella:
        // el modo con el que se registró otra serie y los borradores. Antes ganaba lo recordado y el tipo «volvía al que había» (LV5).
        val reconciled = if (previousSession != null) {
            reconcileRuntimeWithPlanEdit(
                previous = ports.sessionForActiveMode(previousSession, state.activeMode),
                next = ports.sessionForActiveMode(normalizedSession, state.activeMode),
                completedSets = remappedCompleted,
                exerciseTags = state.exerciseTags,
                runtime = LiveEditRuntime(
                    persistedLoadModeBySet = remappedLoadModesBefore,
                    persistedLoadModeByExercise = state.persistedLoadModeByExercise,
                    setDrafts = remappedDraftsBefore,
                ),
            )
        } else {
            LiveEditRuntime(remappedLoadModesBefore, state.persistedLoadModeByExercise, remappedDraftsBefore)
        }
        val remappedLoadModes = reconciled.persistedLoadModeBySet
        val remappedDrafts = reconciled.setDrafts
        val liveExerciseIds = nextMode.allExercises().map { it.id }.toSet()
        val preview = state.copy(
            session = normalizedSession,
            completedSets = remappedCompleted,
            omittedSetKeys = remappedOmitted,
        )
        val visible = ports.visibleExercises(preview)
        val previousCurrent = ports.visibleExercises(state).getOrNull(state.currentExerciseIdx)
        val targetExerciseId = preferredExerciseId ?: previousCurrent?.id
        val targetSetId = preferredSetId ?: previousCurrent?.takeIf { it.id == targetExerciseId }?.sets?.getOrNull(state.currentSetIdx)?.id
        val resolvedExerciseIdx = targetExerciseId
            ?.let { targetId -> visible.indexOfFirst { it.id == targetId } }
            ?.takeIf { it >= 0 }
            ?: state.currentExerciseIdx.coerceIn(0, visible.lastIndex.coerceAtLeast(0))
        val resolvedSetIdx = targetSetId
            ?.let { targetSetId ->
                visible.getOrNull(resolvedExerciseIdx)
                    ?.sets
                    ?.indexOfFirst { it.id == targetSetId }
                    ?.takeIf { it >= 0 }
            }
            ?: state.currentSetIdx.coerceIn(
                0,
                (visible.getOrNull(resolvedExerciseIdx)?.sets?.lastIndex ?: 0).coerceAtLeast(0),
            )
        val hydratedUserTags = state.userCreatedTags.toMutableMap()
        val addedTagsByExerciseId = mutableMapOf<String, Pair<String, List<String>>>()
        nextMode.allExercises().forEach { ex ->
            val prevEx = previousMode?.allExercises()?.firstOrNull { it.id == ex.id }
            val keyChanged = prevEx != null && ports.canonicalExerciseKey(prevEx) != ports.canonicalExerciseKey(ex)
            val tagChanged = prevEx != null && prevEx.workoutTagId != ex.workoutTagId
            if (ex.id !in state.activeTagsByExercise || keyChanged || tagChanged) {
                val (exKey, tags, chosen) = hydrateTagsForExercise(ex, hydratedUserTags)
                hydratedUserTags[exKey] = tags
                addedTagsByExerciseId[ex.id] = chosen.name to listOf(chosen.id)
            }
        }

        val transform: (WorkoutUiState) -> WorkoutUiState = {
            // El modo de carga recordado es SOLO lo que la sesión vio hacer (registros y ajustes de «Editar series»): el plan se queda
            // en el plan. Antes, cada edición de un ejercicio copiaba los modos de su plan al recuerdo de todas sus series, y desde ese
            // momento una edición posterior del plan perdía contra su propia copia: el tipo de carga «volvía al que había». Además se
            // vaciaba el recuerdo de TODOS los demás ejercicios (LV5).
            val persistedByExercise = it.persistedLoadModeByExercise.filterKeys { key ->
                key in liveExerciseIds || liveExerciseIds.any { id -> key.startsWith("$id|") }
            }
            val next = it.copy(
                session = normalizedSession,
                currentExerciseIdx = resolvedExerciseIdx,
                currentSetIdx = resolvedSetIdx,
                completedSets = remappedCompleted,
                archivedCompletedExercises = preserved.archived,
                preparationReports = preservePreparationReports(state, normalizedSession),
                legacyMediaInvalidatedExerciseIds = it.legacyMediaInvalidatedExerciseIds +
                    previousMode?.allExercises().orEmpty().filter { before ->
                        val after = nextMode.allExercises().firstOrNull { ex -> ex.id == before.id }
                        after == null || before.sets.map { set -> set.id } != after.sets.map { set -> set.id } ||
                            workoutSetInputIdentity(before) != workoutSetInputIdentity(after)
                    }.map { ex -> ex.id },
                omittedSetKeys = remappedOmitted,
                setDrafts = remappedDrafts,
                manualLoadOverrides = remappedOverrides,
                persistedLoadModeBySet = remappedLoadModes,
                persistedLoadModeByExercise = persistedByExercise,
                setAdvancedFeedback = remappedAdvanced,
                skippedExerciseIds = pruneExerciseIdSet(it.skippedExerciseIds, liveExerciseIds),
                warmupCompletedExerciseIds = preservePreparationCompletionKeys(state, normalizedSession, it.warmupCompletedExerciseIds),
                mobilityCompletedExerciseIds = preservePreparationCompletionKeys(state, normalizedSession, it.mobilityCompletedExerciseIds),
                mobilityTotalCompletedStepKeys = preservePreparationCompletionKeys(state, normalizedSession, it.mobilityTotalCompletedStepKeys),
                postExerciseFeedbackByExerciseId = pruneExerciseIdMap(
                    it.postExerciseFeedbackByExerciseId,
                    liveExerciseIds,
                ),
                userCreatedTags = if (addedTagsByExerciseId.isNotEmpty()) hydratedUserTags else it.userCreatedTags,
                exerciseTags = if (addedTagsByExerciseId.isNotEmpty()) {
                    it.exerciseTags + addedTagsByExerciseId.mapValues { (_, pair) -> pair.first }
                } else it.exerciseTags,
                activeTagsByExercise = if (addedTagsByExerciseId.isNotEmpty()) {
                    it.activeTagsByExercise + addedTagsByExerciseId.mapValues { (_, pair) -> pair.second }
                } else it.activeTagsByExercise,
            )
            val previousWorking = state.activeStepKey?.let(::parseCompletedSetKey)?.takeIf { it.exerciseId == previousCurrent?.id }
            val currentExercise = ports.visibleExercises(next).getOrNull(resolvedExerciseIdx)
            val retainedStep = if (previousWorking != null && currentExercise != null)
                WorkoutStepRules.workingStepKey(currentExercise.id, resolvedSetIdx, previousWorking.side) else next.activeStepKey
            val resolvedStep = retainedStep?.takeIf { ports.stepKeyExists(next, it) } ?: ports.firstIncompleteStepKey(next)
            val stepOwner = ports.visibleExercises(next).filter { ex -> resolvedStep == ex.id || resolvedStep?.startsWith("${ex.id}_") == true }.maxByOrNull { ex -> ex.id.length }
            val parsed = resolvedStep?.let(::parseCompletedSetKey)?.takeIf { it.exerciseId == stepOwner?.id }
            val nextVisible = ports.visibleExercises(next)
            val remappedPendingPostIdx = it.pendingPostExerciseId?.let { pendingId ->
                nextVisible.indexOfFirst { ex -> ex.id == pendingId }
            } ?: it.pendingPostExerciseIdx
            val hasValidPendingId = it.pendingPostExerciseId == null || remappedPendingPostIdx >= 0
            next.copy(
                activeStepKey = resolvedStep,
                currentExerciseIdx = stepOwner?.let { ex -> nextVisible.indexOfFirst { it.id == ex.id } } ?: resolvedExerciseIdx,
                currentSetIdx = parsed?.setIdx ?: resolvedSetIdx,
                pendingPostExerciseIdx = if (hasValidPendingId) remappedPendingPostIdx else -1,
                pendingPostExerciseId = if (hasValidPendingId) it.pendingPostExerciseId else null,
                pendingPostExerciseTargetStepKey = if (hasValidPendingId) it.pendingPostExerciseTargetStepKey else null,
                editingState = null,
            )
        }
        val candidate = candidateTransform(transform(state))
        if (!ports.commitStructuralState(state, candidate)) {
            updateState { candidateTransform(transform(it)) }
            ports.refreshLoadSuggestions(getState())
            ports.persistOngoingState()
        }
    }

    fun persistSessionToProgram(updatedSession: Session) {
        val state = getState()
        if (state.weekId.isBlank() || programId.isBlank()) return
        launchPersistenceWork {
            val nowMs = System.currentTimeMillis()
            val saved = repository.mutateProgramNow(programId) { latestProgram ->
                if (!WorkoutEditingRules.canPersistLiveStructuralChanges(latestProgram, sessionId)) {
                    return@mutateProgramNow null
                }
                val weekIdInProgram = programWeekId(latestProgram, state.weekId)
                var sessionFound = false
                var changed = false
                val updatedProgram = latestProgram.updateWeekSessions(state.macroIndex, state.mesoIndex, weekIdInProgram) { sessions ->
                    sessions.map { session ->
                        if (session.id == sessionId) {
                            sessionFound = true
                            if (session != updatedSession) {
                                changed = true
                                updatedSession.copy(lastModifiedAtMs = nowMs)
                            } else {
                                session
                            }
                        } else {
                            session
                        }
                    }
                }
                if (!sessionFound) return@mutateProgramNow null
                if (!changed) return@mutateProgramNow latestProgram
                PlanMaterializer.withManualSessionOverride(
                    program = updatedProgram,
                    sessionId = sessionId,
                    weekId = weekIdInProgram,
                    weekOccurrence = null,
                    recipeDayId = null,
                    scope = ManualOverrideScope.SESSION,
                    reason = "Edición estructural en vivo",
                    nowMs = nowMs,
                )
            }
            if (saved) {
                ports.invalidateEditorDraft(nowMs)
            } else {
                ports.onMutationRejected("No se pudo guardar el cambio en el programa. Se conserva tu sesión.")
            }
        }
    }

    /**
     * Pulido v1 (15): «Guardar también en el programa» de «Detalle del registro». Fija `Exercise.trackRom` del ejercicio en la sesión del
     * programa (la semana en curso), el mismo dato que el interruptor «Registrar ROM» del editor. Sin programa o con un programa que no
     * admite cambios en vivo, no hace nada: el ROM sigue valiendo para esta sesión.
     */
    suspend fun persistExerciseTrackRom(
        exerciseId: String,
        trackRom: Boolean,
        plannedRom: com.example.kpkn.data.models.PlannedRomTarget? = null,
    ) {
        val state = getState()
        val program = repository.getProgramById(programId) ?: return
        val location = findSessionLocation(program, sessionId, state) ?: return
        val targetExercise = state.session?.let { s ->
            ports.sessionForActiveMode(s, state.activeMode).let { ms ->
                ms.allExercises().firstOrNull { it.id == exerciseId }?.let { ex -> LiveExerciseSlotIdentity.from(ex, ms) }
            }
        }
        val change = PendingStructuralChange.SetExerciseRom(exerciseId, trackRom, plannedRom, targetExercise)
        try {
            repository.commitLiveProgramSessionEditNow(
                programId = programId,
                weekId = programWeekId(program, state.weekId),
                macroIndex = location.macroIndex,
                mesoIndex = location.mesoIndex,
                sessionId = sessionId,
                variant = state.activeMode,
                operationId = change.operationId,
                reason = structuralChangeReason(change),
                transform = { latest ->
                    val updated = applyPendingStructuralChangeToSession(latest, change, state)
                    if (updated == latest) updated else updated.copy(lastModifiedAtMs = System.currentTimeMillis())
                },
            ) ?: error("La sesión del programa no recibió el cambio de ROM.")
        } catch (error: Exception) {
            updateState { it.copy(pendingStructuralPersistence = change) }
            ports.onMutationRejected("No se guardó el ROM en el programa. Puedes reintentar.")
        }
    }

    suspend fun persistSessionTargetDuration(targetDurationMinutes: Int?) {
        val state = getState()
        val program = repository.getProgramById(programId) ?: return
        val location = findSessionLocation(program, sessionId, state) ?: return
        val change = PendingStructuralChange.SetSessionTargetDuration(targetDurationMinutes)
        try {
            repository.commitLiveProgramSessionEditNow(
                programId = programId,
                weekId = programWeekId(program, state.weekId),
                macroIndex = location.macroIndex,
                mesoIndex = location.mesoIndex,
                sessionId = sessionId,
                variant = state.activeMode,
                operationId = change.operationId,
                reason = structuralChangeReason(change),
                transform = { latest ->
                    val updated = applyPendingStructuralChangeToSession(latest, change, state)
                    if (updated == latest) updated else updated.copy(lastModifiedAtMs = System.currentTimeMillis())
                },
            ) ?: error("La sesión del programa no recibió la duración objetivo.")
        } catch (error: Exception) {
            updateState { it.copy(pendingStructuralPersistence = change) }
            ports.onMutationRejected("No se guardó la duración en el programa. Puedes reintentar.")
        }
    }

    fun dismissPendingReplacementPersistencePrompt() {
        deferredReplacementPrompt = null
        updateState { it.copy(pendingReplacementPersistencePrompt = null) }
    }

    suspend fun commitPendingReplacementPersistence(scope: ReplacementPersistenceScopeV2) {
        ports.awaitRecordingIdle()
        if (!ports.canMutateWorkout()) return
        val state = getState()
        val prompt = state.pendingReplacementPersistencePrompt ?: return
        if (state.session == null) return
        val programSnapshot = repository.getProgramById(programId)
        val locationSnapshot = programSnapshot?.let { findSessionLocation(it, sessionId, state) }
        val effectiveScope = sanitizeLiveEditPersistenceScope(programSnapshot, scope)

        if (effectiveScope == ReplacementPersistenceScopeV2.SESSION_ONLY || programId.isBlank()) {
            if (programSnapshot != null && locationSnapshot != null) {
                runCatching {
                    repository.createAndSaveReplacementDecision(
                        programId = programId,
                        sessionId = sessionId,
                        macroIndex = state.macroIndex,
                        mesoIndex = state.mesoIndex,
                        weekId = state.weekId,
                        sessionSlot = locationSnapshot.sessionSlot,
                        exerciseSlot = prompt.sourceExerciseSlot ?: -1,
                        fromExerciseDbId = prompt.sourceExerciseDbId,
                        toExerciseDbId = replacementToExerciseDbId(prompt.replacement),
                        scopeType = ReplacementPersistenceScopeV2.SESSION_ONLY,
                        fromCatalogRevision = prompt.fromCatalogRevision,
                        fromDefinitionId = prompt.fromCatalogDefinitionId,
                        fromConfigurationId = prompt.fromCatalogConfigurationId,
                        toCatalogRevision = prompt.replacement.catalogRevision,
                        toDefinitionId = prompt.replacement.catalogDefinitionId,
                        toConfigurationId = prompt.replacement.catalogConfigurationId,
                    )
                }
            }
            updateState { it.copy(pendingReplacementPersistencePrompt = null) }
            return
        }

        if (!replacementCommitInFlight.compareAndSet(false, true)) return
        launchPersistenceWork {
            try {
                val nowMs = System.currentTimeMillis()
                val outcome = persistReplacementPrompt(prompt, state, effectiveScope, nowMs)
                val commit = outcome.commit
                val saved = commit != null
                if (!saved && !outcome.alreadySynced) {
                    runCatching {
                        android.util.Log.w(
                            "WorkoutPersistence",
                            "commitPendingReplacementPersistence rejected programId=$programId sessionId=$sessionId sourceMissing=${outcome.sourceMissing}",
                        )
                    }
                    val message = if (outcome.sourceMissing) {
                        "Este ejercicio solo existe en la sesión de hoy y no forma parte del programa."
                    } else {
                        "No se pudo guardar el reemplazo en el programa. Se conserva tu sesión; reintenta o elige «Solo esta vez»."
                    }
                    ports.onMutationRejected(message)
                    return@launchPersistenceWork
                }
                val decisionLocation = commit?.let { findSessionLocation(it.program, sessionId, state) }
                    ?: locationSnapshot
                val hasFutureWeeks = (commit?.program ?: programSnapshot)?.let { prog ->
                    decisionLocation != null &&
                        com.example.kpkn.domain.training.ProgramLineageNormalizer.hasFutureWeeksOfVariant(
                            program = prog,
                            sourceWeekOrdinal = decisionLocation.programWeekOrdinal,
                            variant = prompt.activeMode,
                        )
                } == true
                if (prompt.sourceLogicalLineageId.isNullOrBlank() && hasFutureWeeks) {
                    ports.onScopeNotice("El reemplazo se guardó solo en esta sesión; las semanas futuras no se modificaron.")
                } else if (outcome.skippedFutures > 0) {
                    ports.onScopeNotice("Se guardó el reemplazo. Algunas semanas futuras con estructura distinta se conservaron sin cambios.")
                }
                decisionLocation?.let { loc ->
                    runCatching {
                        repository.createAndSaveReplacementDecision(
                            programId = programId,
                            sessionId = sessionId,
                            macroIndex = state.macroIndex,
                            mesoIndex = state.mesoIndex,
                            weekId = state.weekId,
                            sessionSlot = loc.sessionSlot,
                            exerciseSlot = prompt.sourceExerciseSlot ?: -1,
                            fromExerciseDbId = prompt.sourceExerciseDbId,
                            toExerciseDbId = replacementToExerciseDbId(prompt.replacement),
                            scopeType = effectiveScope,
                            fromCatalogRevision = prompt.fromCatalogRevision,
                            fromDefinitionId = prompt.fromCatalogDefinitionId,
                            fromConfigurationId = prompt.fromCatalogConfigurationId,
                            toCatalogRevision = prompt.replacement.catalogRevision,
                            toDefinitionId = prompt.replacement.catalogDefinitionId,
                            toConfigurationId = prompt.replacement.catalogConfigurationId,
                        )
                    }
                }
                ports.invalidateEditorDraft(nowMs)
                updateState { current ->
                    if (current.pendingReplacementPersistencePrompt == prompt) {
                        current.copy(pendingReplacementPersistencePrompt = null)
                    } else current
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                runCatching {
                    android.util.Log.w("WorkoutPersistence", "commitPendingReplacementPersistence failed", error)
                }
                ports.onMutationRejected("No se pudo guardar el reemplazo en el programa. Se conserva tu sesión; reintenta o elige «Solo esta vez».")
            } finally {
                replacementCommitInFlight.set(false)
            }
        }
    }

    private data class ReplacementPersistOutcome(
        val commit: LiveProgramEditCommit? = null,
        val alreadySynced: Boolean = false,
        val sourceMissing: Boolean = false,
        val skippedFutures: Int = 0,
    )

    private suspend fun persistReplacementPrompt(
        prompt: PendingReplacementPersistencePrompt,
        state: WorkoutUiState,
        scope: ReplacementPersistenceScopeV2,
        nowMs: Long,
    ): ReplacementPersistOutcome {
        if (scope != ReplacementPersistenceScopeV2.PERMANENT) return ReplacementPersistOutcome()
        val snapshot = repository.getProgramById(programId) ?: return ReplacementPersistOutcome()
        val snapshotLocation = findSessionLocation(snapshot, sessionId, state) ?: return ReplacementPersistOutcome()
        val source = sourceSessionAtLocation(snapshot, snapshotLocation) ?: return ReplacementPersistOutcome()
        val target = prompt.sourceTarget ?: LiveExerciseSlotIdentity(exerciseId = prompt.exerciseId)
        val expectedLineage = prompt.sourceLogicalLineageId?.takeIf { it.isNotBlank() }
        val resolvedSnapshotExercise = resolveExerciseForOccurrence(
            ports.sessionForActiveMode(source, prompt.activeMode),
            target,
            isSourceOccurrence = true,
        ) ?: return ReplacementPersistOutcome(sourceMissing = true)
        if (replacementIsSameCatalogIdentity(resolvedSnapshotExercise, prompt.replacement)) {
            return ReplacementPersistOutcome(alreadySynced = true)
        }

        var alreadySynced = false
        var sourceMissing = false
        var skippedFutures = 0
        val commit = repository.commitLiveProgramLineageEditNow(
            programId = programId,
            weekId = snapshotLocation.weekId,
            macroIndex = snapshotLocation.macroIndex,
            mesoIndex = snapshotLocation.mesoIndex,
            sessionId = sessionId,
            variant = prompt.activeMode,
            operationId = prompt.operationId,
            reason = "Reemplazó ${state.session?.allExercises()?.firstOrNull { it.id == prompt.exerciseId }?.name ?: "un ejercicio"} por ${prompt.replacement.name}",
            transform = { latestProgram ->
                val latestLocation = findSessionLocation(latestProgram, sessionId, state)
                    ?: return@commitLiveProgramLineageEditNow null
                if (!sameSourceLocation(snapshotLocation, latestLocation)) return@commitLiveProgramLineageEditNow null
                val latestSource = sourceSessionAtLocation(latestProgram, latestLocation)
                    ?: return@commitLiveProgramLineageEditNow null
                if (expectedLineage != null && !sameLogicalLineage(expectedLineage, logicalLineageFor(latestProgram, latestSource))) {
                    return@commitLiveProgramLineageEditNow null
                }
                val sourceMatch = resolveExerciseForOccurrence(
                    ports.sessionForActiveMode(latestSource, prompt.activeMode),
                    target,
                    isSourceOccurrence = true,
                )
                if (sourceMatch == null) {
                    sourceMissing = true
                    return@commitLiveProgramLineageEditNow null
                }
                val result = applyReplacementToProgramResult(
                    program = latestProgram,
                    location = latestLocation,
                    expectedLineage = expectedLineage,
                    sourceTarget = target,
                    replacement = prompt.replacement,
                    activeMode = prompt.activeMode,
                    nowMs = nowMs,
                    selectedAspects = prompt.selectedAspects,
                    variantName = prompt.variantName,
                    variantGroupId = prompt.variantGroupId,
                    variantGroupName = prompt.variantGroupName,
                )
                skippedFutures = result.skippedFutures
                if (result.program == latestProgram) {
                    if (replacementIsSameCatalogIdentity(sourceMatch, prompt.replacement)) {
                        alreadySynced = true
                    }
                    null
                } else applyManualOverridesForChangedSessions(
                    before = latestProgram,
                    after = result.program,
                    reason = "Reemplazo de ejercicio en vivo",
                    nowMs = nowMs,
                    sourceSessionId = sessionId,
                    sourceWeekId = latestLocation.weekId,
                    templateSource = expectedLineage != null &&
                        latestProgram.simpleProgramKind == com.example.kpkn.data.models.SimpleProgramKind.CYCLIC,
                )
            },
        )
        return ReplacementPersistOutcome(
            commit = commit,
            alreadySynced = alreadySynced,
            sourceMissing = sourceMissing,
            skippedFutures = skippedFutures,
        )
    }

    private fun hydrateTagsForExercise(
        exercise: Exercise,
        existingUserTags: Map<String, List<WorkoutTag>>,
    ): Triple<String, List<WorkoutTag>, WorkoutTag> {
        val exKey = ports.canonicalExerciseKey(exercise)
        val mergedTags = (repository.getWorkoutTagsForExercise(exKey) + existingUserTags[exKey].orEmpty())
            .distinctBy { it.id }
            .toMutableList()
        val anyNonDefaultOwnsUntagged = mergedTags.any {
            !it.isDefault && !WorkoutTagResolver.isDefaultName(it.name) && it.ownsUntaggedHistory
        }
        val existingDefault = mergedTags.firstOrNull { it.isDefault || WorkoutTagResolver.isDefaultName(it.name) }
        val defaultTag = existingDefault?.let { existing ->
            existing.copy(isDefault = true, ownsUntaggedHistory = !anyNonDefaultOwnsUntagged).also { updated ->
                if (updated != existing) repository.upsertWorkoutTag(updated)
            }
        } ?: WorkoutTagResolver.withNormalized(
            WorkoutTag(
                id = UUID.randomUUID().toString(),
                name = WorkoutTagResolver.DEFAULT_TAG_NAME,
                exerciseKey = exKey,
                createdAtIso = java.time.Instant.now().toString(),
                lastUsedAtIso = java.time.Instant.now().toString(),
                ownsUntaggedHistory = !anyNonDefaultOwnsUntagged,
                isDefault = true,
            ),
        ).also { created -> repository.upsertWorkoutTag(created) }
        val defaultIdx = mergedTags.indexOfFirst { it.id == defaultTag.id }
        if (defaultIdx >= 0) mergedTags[defaultIdx] = defaultTag else mergedTags += defaultTag
        val chosen = exercise.workoutTagId?.let { id -> mergedTags.firstOrNull { it.id == id } }
            ?: mergedTags
                .filterNot { it.isDefault || WorkoutTagResolver.isDefaultName(it.name) }
                .filter { it.lastUsedAtIso.isNotBlank() }
                .maxByOrNull { it.lastUsedAtIso }
            ?: defaultTag
        return Triple(exKey, mergedTags.toList(), chosen)
    }

    fun replaceExercise(
        exerciseId: String,
        replacement: ExerciseMuscleInfo,
        deferPersistencePrompt: Boolean = false,
    ) {
        if (!ports.canMutateWorkout()) return
        val state = getState()
        val base = state.session ?: return
        val modeSession = ports.sessionForActiveMode(base, state.activeMode)
        val sourceExercise = modeSession.allExercises().firstOrNull { it.id == exerciseId } ?: return
        val sourceExerciseSlot = modeSession.allExercises().indexOfFirst { it.id == exerciseId }.takeIf { it >= 0 }
        if (replacementIsSameCatalogIdentity(sourceExercise, replacement)) {
            return
        }

        val archivedOriginal = toCompletedExercises(
            session = Session(id = modeSession.id, name = sourceExercise.name, exercises = listOf(sourceExercise)),
            completedSets = state.completedSets.mapValues { (key, set) ->
                val parsed = parseCompletedSetKey(key)
                if (parsed?.exerciseId == sourceExercise.id) set.copy(sourceRef = set.sourceRef ?: executionRef(state, sourceExercise, parsed.setIdx, parsed.side))
                else if (set.isWarmup && key.startsWith("${sourceExercise.id}_warmup_")) set.copy(sourceRef = set.sourceRef ?: com.example.kpkn.data.models.WorkoutSetExecutionRef(
                    state.startTimeMs, state.activeMode, sourceExercise.occurrenceId ?: sourceExercise.id, key.removePrefix("${sourceExercise.id}_warmup_"), null, executionConfigurationId(sourceExercise))) else set
            },
            catalogIndex = catalogExerciseIndex(),
            includeWarmupSets = true,
        )

        val cachedReplacementSelection = if (replacement.catalogRevision == null) {
            com.example.kpkn.screens.sessioneditor.CatalogSelectionDraftBridge.consume(replacement.id)
        } else {
            null
        }
        val builtTemplate = replacementExerciseFor(
            old = sourceExercise,
            replacement = replacement,
            selectedAspects = cachedReplacementSelection?.selectedAspects,
            variantName = cachedReplacementSelection?.variantName,
            variantGroupId = cachedReplacementSelection?.variantGroupId,
            variantGroupName = cachedReplacementSelection?.variantGroupName,
        )
        val pendingSets = pendingReplacementSets(sourceExercise, builtTemplate, state.completedSets, state.omittedSetKeys)
        if (pendingSets.isEmpty()) {
            ports.onMutationRejected("Todas las series de este ejercicio ya están completadas.")
            return
        }
        val updatedSession = withModeSession(base, state.activeMode) { activeSession ->
            activeSession.replaceExerciseById(exerciseId) { old ->
                val built = replacementExerciseFor(
                    old = old,
                    replacement = replacement,
                    selectedAspects = cachedReplacementSelection?.selectedAspects,
                    variantName = cachedReplacementSelection?.variantName,
                    variantGroupId = cachedReplacementSelection?.variantGroupId,
                    variantGroupName = cachedReplacementSelection?.variantGroupName,
                )
                built.copy(sets = pendingReplacementSets(old, built, state.completedSets, state.omittedSetKeys))
            }
        }

        val cleanedCompleted = state.completedSets.filterKeys { !it.startsWith("${exerciseId}_") }
        val cleanedAdvanced = state.setAdvancedFeedback.filterKeys { !it.startsWith("${exerciseId}_") }
        val cleanedFeedback = state.postExerciseFeedbackByExerciseId - exerciseId
        val updatedExercise = ports.sessionForActiveMode(updatedSession, state.activeMode)
            .allExercises()
            .firstOrNull { it.id == exerciseId }
        val hydratedTagResult = updatedExercise?.let { hydrateTagsForExercise(it, state.userCreatedTags) }
        val hydratedExKey = hydratedTagResult?.first
        val hydratedTags = hydratedTagResult?.second
        val chosenTag = hydratedTagResult?.third
        val refreshedProfile = updatedExercise?.let { exercise ->
            ports.defaultContextProfileForExercise(exercise).copy(
                id = "${ports.canonicalExerciseKey(exercise)}|${UUID.randomUUID()}",
                tagId = chosenTag?.id,
                setupProfileId = null,
                setupLabel = exercise.setupDetails?.seatPosition ?: exercise.setupDetails?.pinPosition,
                machineBrand = null,
                createdAtIso = java.time.Instant.now().toString(),
                lastUsedAtIso = java.time.Instant.now().toString(),
                usageCount = 1,
            )
        }
        if (refreshedProfile != null) {
            repository.upsertContextProfile(refreshedProfile)
        }

        val programSnapshot = repository.getProgramById(programId)
        if (deferPersistencePrompt && programSnapshot?.let { program ->
                WorkoutEditingRules.canPersistLiveStructuralChanges(program, sessionId)
            } == true) {
            val sourceLocation = findSessionLocation(programSnapshot, sessionId, state)
            val sourceSession = sourceLocation?.let { sourceSessionAtLocation(programSnapshot, it) }
            val sourceLineage = base.logicalLineageId?.takeIf { it.isNotBlank() }
                ?: sourceSession?.let { logicalLineageFor(programSnapshot, it) }
            deferredReplacementPrompt = captureReplacementPromptIdentity(
                exerciseId = exerciseId,
                replacement = replacement,
                sourceExercise = sourceExercise,
                sourceExerciseSlot = sourceExerciseSlot,
                sourceLogicalLineageId = sourceLineage,
                activeMode = state.activeMode,
                modeSession = modeSession,
                selectedAspects = cachedReplacementSelection?.selectedAspects,
                variantName = cachedReplacementSelection?.variantName,
                variantGroupId = cachedReplacementSelection?.variantGroupId,
                variantGroupName = cachedReplacementSelection?.variantGroupName,
            )
        }

        val activeVisible = ports.visibleExercises(state)
        val replacingCurrent = activeVisible.getOrNull(state.currentExerciseIdx)?.id == exerciseId

        val normalizedUpdatedSession = ports.normalizeSupersetsForWorkout(updatedSession)
        val newVisible = ports.visibleExercises(state.copy(session = normalizedUpdatedSession))
        val replacementModeSession = ports.sessionForActiveMode(normalizedUpdatedSession, state.activeMode)
        val replacementExercise = replacementModeSession.allExercises().firstOrNull { it.id == exerciseId }
        val keptSetIdx = 0.coerceIn(
            0,
            (replacementExercise?.sets?.lastIndex ?: 0).coerceAtLeast(0),
        )
        val replacementSide = if (replacementExercise?.isEffectivelyUnilateral() == true) {
            when (replacementExercise.expectedSidesForSetIndex(keptSetIdx).firstOrNull()?.uppercase()) {
                "R" -> "right"
                "L" -> "left"
                else -> "left"
            }
        } else null
        val replacementStepKey = WorkoutStepRules.workingStepKey(exerciseId, keptSetIdx, replacementSide)
        val newExerciseIdx = if (replacingCurrent) {
            state.currentExerciseIdx.coerceIn(0, (newVisible.size - 1).coerceAtLeast(0))
        } else {
            newVisible.indexOfFirst { it.id == activeVisible.getOrNull(state.currentExerciseIdx)?.id }
                .takeIf { it >= 0 } ?: state.currentExerciseIdx
        }
        val newActiveStepKey = if (
            replacingCurrent || state.activeStepKey?.startsWith("${exerciseId}_") == true
        ) replacementStepKey else state.activeStepKey
        val newSetIdx = if (replacingCurrent) keptSetIdx else state.currentSetIdx

        val transform: (WorkoutUiState) -> WorkoutUiState = {
            it.copy(
                session = normalizedUpdatedSession,
                currentExerciseIdx = newExerciseIdx,
                currentSetIdx = newSetIdx,
                activeStepKey = newActiveStepKey,
                editingState = if (it.editingState?.exerciseId == exerciseId) null else it.editingState,
                completedSets = cleanedCompleted,
                setAdvancedFeedback = cleanedAdvanced,
                postExerciseFeedbackByExerciseId = cleanedFeedback,
                omittedSetKeys = it.omittedSetKeys.filterNot { key -> key.startsWith("${exerciseId}_") }.toSet(),
                skippedExerciseIds = it.skippedExerciseIds - exerciseId,
                warmupCompletedExerciseIds = preservePreparationCompletionKeys(state, normalizedUpdatedSession, it.warmupCompletedExerciseIds),
                mobilityCompletedExerciseIds = preservePreparationCompletionKeys(state, normalizedUpdatedSession, it.mobilityCompletedExerciseIds),
                mobilityTotalCompletedStepKeys = preservePreparationCompletionKeys(state, normalizedUpdatedSession, it.mobilityTotalCompletedStepKeys),
                archivedCompletedExercises = it.archivedCompletedExercises + archivedOriginal,
                preparationReports = preservePreparationReports(state, normalizedUpdatedSession),
                legacyMediaInvalidatedExerciseIds = it.legacyMediaInvalidatedExerciseIds + exerciseId,
                contextProfilesV3 = if (refreshedProfile != null) {
                    it.contextProfilesV3 + (refreshedProfile.id to refreshedProfile)
                } else {
                    it.contextProfilesV3
                },
                activeContextProfileByExerciseId = if (refreshedProfile != null) {
                    it.activeContextProfileByExerciseId + (exerciseId to refreshedProfile.id)
                } else {
                    it.activeContextProfileByExerciseId
                },
                userCreatedTags = if (hydratedExKey != null && hydratedTags != null) {
                    it.userCreatedTags + (hydratedExKey to hydratedTags)
                } else {
                    it.userCreatedTags
                },
                exerciseTags = if (chosenTag != null) {
                    it.exerciseTags + (exerciseId to chosenTag.name)
                } else {
                    it.exerciseTags - exerciseId
                },
                activeTagsByExercise = if (chosenTag != null) {
                    it.activeTagsByExercise + (exerciseId to listOf(chosenTag.id))
                } else {
                    it.activeTagsByExercise - exerciseId
                },
                activeSubTagsByExercise = it.activeSubTagsByExercise - exerciseId,
                activeSubTagsBySetKey = it.activeSubTagsBySetKey.filterKeys { key -> !key.startsWith("${exerciseId}_") },
                loadSuggestions = it.loadSuggestions.filterKeys { key -> !key.startsWith("${exerciseId}_") },
                setDrafts = it.setDrafts.filterKeys { key -> !key.startsWith("${exerciseId}_") },
                manualLoadOverrides = it.manualLoadOverrides.filterKeys { key -> !key.startsWith("${exerciseId}_") },
            ).withoutLoadStateOfExercise(exerciseId)
        }
        if (!ports.commitStructuralState(state, transform(state))) updateState(transform)
        ports.refreshLoadSuggestions(getState())
        ports.persistOngoingState()
    }

    fun replaceCardioExercise(
        exerciseId: String,
        replacement: com.example.kpkn.data.models.CardioCatalogItem,
    ) {
        if (!ports.canMutateWorkout()) return
        val state = getState()
        val base = state.session ?: return
        val source = ports.sessionForActiveMode(base, state.activeMode).allExercises().firstOrNull { it.id == exerciseId } ?: return
        val pending = WorkoutStepRules.cardioSetIndices(source).filter { index ->
            WorkoutStepRules.cardioCompletionKey(exerciseId, index) !in state.completedSets &&
                !WorkoutStepRules.isSetOmitted(exerciseId, index, state.omittedSetKeys)
        }
        if (pending.isEmpty()) {
            ports.onMutationRejected("Este ejercicio ya no tiene series pendientes que reemplazar.")
            return
        }
        var updatedCardioExercise: Exercise? = null
        val updatedSession = withModeSession(base, state.activeMode) { activeSession ->
            activeSession.replaceExerciseById(exerciseId) { old ->
                val existingDetails = old.cardioDetails
                val newDetails = existingDetails?.copy(
                    type = replacement.type,
                    requiresGps = replacement.requiresGps,
                    supportsDistance = replacement.supportsDistance,
                    targetDistanceKm = if (replacement.supportsDistance) existingDetails.targetDistanceKm else null,
                ) ?: com.example.kpkn.data.models.CardioDetails(
                    type = replacement.type,
                    requiresGps = replacement.requiresGps,
                    supportsDistance = replacement.supportsDistance,
                )
                val synced = if (newDetails.hasIntervals()) newDetails.copy(targetDurationSeconds = newDetails.totalIntervalSeconds()) else newDetails
                old.copy(
                    sets = old.sets.filterIndexed { index, _ -> index in pending },
                    name = replacement.name,
                    catalogDefinitionId = replacement.id,
                    cardioDetails = synced,
                    targetDurationMinutes = synced.targetDurationSeconds?.let { (it / 60).coerceAtLeast(1) } ?: 0,
                ).also { updatedCardioExercise = it }
            }
        }

        val currentExerciseId = ports.visibleExercises(state).getOrNull(state.currentExerciseIdx)?.id
        val pendingIds = pending.mapNotNull { source.sets.getOrNull(it)?.id }.toSet()
        val removals = source.sets.mapIndexedNotNull { index, set ->
            if (set.id in pendingIds) null else PrescriptionSetRemoval(
                sourceSetId = set.id,
                plannedSlotId = set.plannedSlotId,
                sourceSetOrdinal = index,
            )
        }
        val queuedCardioChange = updatedCardioExercise?.let { afterEx ->
            PendingStructuralChange.UpdateExercisePrescription(
                exerciseId = exerciseId,
                exerciseName = replacement.name,
                targetExercise = LiveExerciseSlotIdentity.from(source, ports.sessionForActiveMode(base, state.activeMode)),
                setDeltas = emptyList(),
                activeMode = state.activeMode,
                sourceLogicalLineageId = base.logicalLineageId?.takeIf { it.isNotBlank() }
                    ?: repository.getProgramById(programId)?.let { logicalLineageFor(it, base) },
                setRemovals = removals,
                exerciseBefore = ExerciseLevelPrescriptionSnapshot.from(source),
                exerciseAfter = ExerciseLevelPrescriptionSnapshot.from(afterEx),
            )
        }
        applySessionMutation(
            updatedSession,
            preferredExerciseId = currentExerciseId,
            candidateTransform = { current ->
                if (queuedCardioChange == null) current
                else current.copy(pendingStructuralChanges = current.pendingStructuralChanges + queuedCardioChange)
            },
        )
    }

    fun applyReplacementDecision(
        exerciseId: String,
        replacement: ExerciseMuscleInfo,
        scope: ReplacementPersistenceScopeV2,
    ) {
        if (!ports.canMutateWorkout()) return
        if (getState().session?.let { ports.sessionForActiveMode(it, getState().activeMode).allExercises().any { ex -> ex.id == exerciseId } } != true) return
        replaceExercise(exerciseId, replacement, deferPersistencePrompt = true)
        showDeferredReplacementPromptIfNeeded(exerciseId)
        coroutineScope.launch { commitPendingReplacementPersistence(scope) }
    }

    fun showDeferredReplacementPromptIfNeeded(exerciseId: String) {
        val prompt = deferredReplacementPrompt ?: return
        if (prompt.exerciseId != exerciseId) return
        deferredReplacementPrompt = null
        updateState { it.copy(pendingReplacementPersistencePrompt = prompt) }
    }

    /**
     * El ejercicio que ocupa el hueco de [old] tras elegir [replacement]. Hereda solo lo que define el producto (series planificadas,
     * descanso e intensidad objetivo); ver [replacementExerciseFor]. Las altas de ejercicio también pasan por aquí.
     */
    fun buildReplacementExercise(old: Exercise, replacement: ExerciseMuscleInfo): Exercise {
        val cached = if (replacement.catalogRevision == null) {
            com.example.kpkn.screens.sessioneditor.CatalogSelectionDraftBridge.consume(replacement.id)
        } else {
            null
        }
        return replacementExerciseFor(
            old = old,
            replacement = replacement,
            selectedAspects = cached?.selectedAspects,
            variantName = cached?.variantName,
            variantGroupId = cached?.variantGroupId,
            variantGroupName = cached?.variantGroupName,
        )
    }

    private fun replacementIsSameCatalogIdentity(
        old: Exercise,
        replacement: ExerciseMuscleInfo,
    ): Boolean {
        val sameId = replacement.id == old.exerciseDbId ||
            replacement.id == old.exerciseId ||
            replacement.id == old.canonicalExerciseId
        val sameDefinition = replacement.catalogDefinitionId == null ||
            replacement.catalogDefinitionId == old.catalogDefinitionId
        val sameConfiguration = replacement.catalogConfigurationId == null ||
            replacement.catalogConfigurationId == old.catalogConfigurationId
        val sameName = replacement.name.equals(old.name, ignoreCase = true)
        return sameId && sameDefinition && sameConfiguration && sameName
    }

    fun insertExerciseAfter(session: Session, currentExerciseId: String, newExercise: Exercise): Session {
        if (session.parts.isNotEmpty()) {
            var found = false
            val newParts = session.parts.map { part ->
                val idx = part.exercises.indexOfFirst { it.id == currentExerciseId }
                if (idx == -1) part
                else {
                    found = true
                    part.copy(exercises = part.exercises.toMutableList().apply { add(idx + 1, newExercise) })
                }
            }
            if (found) return session.copy(parts = newParts)
        }
        val idx = session.exercises.indexOfFirst { it.id == currentExerciseId }
        if (idx != -1) {
            return session.copy(exercises = session.exercises.toMutableList().apply { add(idx + 1, newExercise) })
        }
        return insertExerciseAtEnd(session, newExercise)
    }

    fun insertExerciseAtEnd(session: Session, newExercise: Exercise): Session {
        if (session.parts.isNotEmpty()) {
            return session.copy(parts = session.parts.mapIndexed { idx, part ->
                if (idx == session.parts.lastIndex) {
                    part.copy(exercises = part.exercises + newExercise)
                } else part
            })
        }
        return session.copy(exercises = session.exercises + newExercise)
    }

    private fun withModeSession(base: Session, mode: WeekVariant, update: (Session) -> Session): Session =
        WorkoutStructuralEditor.withModeSession(base, mode, update)

    private fun Session.replaceExerciseById(exerciseId: String, update: (Exercise) -> Exercise): Session =
        WorkoutStructuralEditor.replaceExerciseById(this, exerciseId, update)

    private data class SessionLocationCursor(
        val macroIndex: Int,
        val blockIndex: Int,
        val blockId: String,
        val mesoLocalIndex: Int,
        val mesoIndex: Int,
        val weekId: String,
        val weekIndex: Int,
        val blockWeekOrdinal: Int,
        val programWeekOrdinal: Int,
        val weekVariant: WeekVariant?,
        val dayOfWeek: Int?,
        val sessionSlot: Int,
    )

    private fun findSessionLocation(
        program: Program,
        targetSessionId: String,
        sourceState: WorkoutUiState,
    ): SessionLocationCursor? {
        val candidates = mutableListOf<SessionLocationCursor>()
        var programWeekOrdinal = 0
        program.macrocycles.forEachIndexed { macroIndex, macro ->
            var mesoOffset = 0
            macro.blocks.forEachIndexed { blockIndex, block ->
                block.mesocycles.forEachIndexed { mesoLocalIdx, meso ->
                    val flattenedMeso = mesoOffset + mesoLocalIdx
                    meso.weeks.forEachIndexed { weekIndex, week ->
                        val currentProgramWeekOrdinal = programWeekOrdinal++
                        week.sessions.forEachIndexed { sessionSlot, candidateSession ->
                            if (candidateSession.id == targetSessionId) {
                                candidates += SessionLocationCursor(
                                    macroIndex = macroIndex,
                                    blockIndex = blockIndex,
                                    blockId = block.id,
                                    mesoLocalIndex = mesoLocalIdx,
                                    mesoIndex = flattenedMeso,
                                    weekId = week.id,
                                    weekIndex = weekIndex,
                                    blockWeekOrdinal = block.mesocycles.take(mesoLocalIdx).sumOf { it.weeks.size } + weekIndex,
                                    programWeekOrdinal = currentProgramWeekOrdinal,
                                    weekVariant = week.variant,
                                    dayOfWeek = candidateSession.dayOfWeek,
                                    sessionSlot = sessionSlot,
                                )
                            }
                        }
                    }
                }
                mesoOffset += block.mesocycles.size
            }
        }
        if (candidates.isEmpty()) return null

        // `sessionId` is not globally unique in a few legacy programs. The active week is the
        // occurrence identity; if it no longer exists, fail closed instead of selecting the first
        // matching ID from a past week.
        val requestedWeekId = sourceState.weekId.takeIf { it.isNotBlank() }?.let { programWeekId(program, it) }
        val occurrenceCandidates = if (requestedWeekId != null) {
            candidates.filter { it.weekId == requestedWeekId }
        } else candidates
        if (occurrenceCandidates.isEmpty()) return null

        val session = sourceState.session
        val dayCandidates = session?.dayOfWeek?.let { day ->
            occurrenceCandidates.filter { it.dayOfWeek == day }
        }?.takeIf { it.isNotEmpty() } ?: occurrenceCandidates
        return dayCandidates.singleOrNull()
    }

    private fun sameSourceLocation(expected: SessionLocationCursor, current: SessionLocationCursor): Boolean =
        expected.macroIndex == current.macroIndex &&
            expected.blockId == current.blockId &&
            expected.mesoLocalIndex == current.mesoLocalIndex &&
            expected.weekId == current.weekId &&
            expected.weekVariant == current.weekVariant &&
            expected.sessionSlot == current.sessionSlot

    private fun logicalLineageFor(program: Program, session: Session): String? =
        session.logicalLineageId?.takeIf { it.isNotBlank() } ?: run {
            val recipeDayId = session.allExercises().firstNotNullOfOrNull { it.recipeDayId } ?: return null
            val recipe = program.sourceRecipe ?: return null
            "recipe:${recipe.id}@${recipe.contentVersion}/day:$recipeDayId"
        }

    private fun sameLogicalLineage(expected: String?, candidate: String?): Boolean {
        if (expected == candidate) return true
        if (expected == null || candidate == null) return false
        if (expected.startsWith("plan:") && candidate.startsWith("plan:")) {
            val blockPattern = Regex(":b\\d+:")
            return expected.replace(blockPattern, ":b*:") == candidate.replace(blockPattern, ":b*:")
        }
        return false
    }

    private fun sourceSessionAtLocation(
        program: Program,
        location: SessionLocationCursor,
    ): Session? = program.macrocycles
        .getOrNull(location.macroIndex)
        ?.blocks
        ?.getOrNull(location.blockIndex)
        ?.mesocycles
        ?.getOrNull(location.mesoLocalIndex)
        ?.weeks
        ?.firstOrNull { it.id == location.weekId }
        ?.sessions
        ?.getOrNull(location.sessionSlot)
        ?.takeIf { it.id == sessionId }

    /**
     * Program version history and durable mutation APIs use sessionId as the occurrence key.
     * Same-week duplicates cannot be versioned or committed unambiguously, so keep the live edit
     * local instead of risking a write to a sibling occurrence.
     */
    private fun hasDuplicateSessionIdentityInWeek(
        program: Program,
        location: SessionLocationCursor,
    ): Boolean {
        val week = program.macrocycles.getOrNull(location.macroIndex)
            ?.blocks?.flatMap { it.mesocycles }
            ?.getOrNull(location.mesoIndex)
            ?.weeks?.firstOrNull { it.id == location.weekId }
            ?: return true
        return week.sessions.count { it.id == sessionId } > 1
    }

    private fun Session.exerciseAtSlot(slot: Int): Exercise? = allExercises().getOrNull(slot)

    private data class ReplacementBlockResult(
        val program: Program,
        val skippedFutures: Int,
    )

    private fun applyReplacementToProgramResult(
        program: Program,
        location: SessionLocationCursor,
        expectedLineage: String?,
        sourceTarget: LiveExerciseSlotIdentity,
        replacement: ExerciseMuscleInfo,
        activeMode: WeekVariant,
        nowMs: Long,
        selectedAspects: Map<String, String>? = null,
        variantName: String? = null,
        variantGroupId: String? = null,
        variantGroupName: String? = null,
    ): ReplacementBlockResult {
        val source = sourceSessionAtLocation(program, location) ?: return ReplacementBlockResult(program, 0)
        if (expectedLineage != null && !sameLogicalLineage(expectedLineage, logicalLineageFor(program, source))) {
            return ReplacementBlockResult(program, 0)
        }
        if (resolveExerciseForOccurrence(ports.sessionForActiveMode(source, activeMode), sourceTarget, isSourceOccurrence = true) == null) {
            return ReplacementBlockResult(program, 0)
        }
        var sourceChanged = false
        var skippedFutures = 0
        var programWeekOrdinal = 0
        var changed = false
        val updated = program.copy(macrocycles = program.macrocycles.mapIndexed { macroIndex, macro ->
            macro.copy(blocks = macro.blocks.mapIndexed { blockIndex, block ->
                block.copy(mesocycles = block.mesocycles.mapIndexed { mesoLocalIndex, meso ->
                    meso.copy(weeks = meso.weeks.map { week ->
                        val weekOrdinal = programWeekOrdinal++
                        val eligibleFutureOccurrence = expectedLineage != null &&
                            weekOrdinal > location.programWeekOrdinal &&
                            (week.variant ?: WeekVariant.A) == (location.weekVariant ?: WeekVariant.A)
                        val isSourceWeek = macroIndex == location.macroIndex &&
                            blockIndex == location.blockIndex &&
                            mesoLocalIndex == location.mesoLocalIndex &&
                            week.id == location.weekId
                        val sessions = week.sessions.mapIndexed sessionLoop@{ sessionIndex, target ->
                            val exactSource = isSourceWeek &&
                                sessionIndex == location.sessionSlot &&
                                target.id == sessionId
                            val sameFutureLineage = eligibleFutureOccurrence &&
                                sameLogicalLineage(expectedLineage, logicalLineageFor(program, target))
                            if (!exactSource && !sameFutureLineage) return@sessionLoop target
                            val modeSession = ports.sessionForActiveMode(target, activeMode)
                            val targetExercise = resolveExerciseForOccurrence(
                                modeSession,
                                sourceTarget,
                                isSourceOccurrence = exactSource,
                            ) ?: run {
                                if (sameFutureLineage) skippedFutures++
                                return@sessionLoop target
                            }
                            val changedSession = withModeSession(target, activeMode) { active ->
                                active.replaceExerciseById(targetExercise.id) { old ->
                                    if (selectedAspects != null || variantName != null || variantGroupId != null || variantGroupName != null) {
                                        replacementExerciseFor(
                                            old = old,
                                            replacement = replacement,
                                            selectedAspects = selectedAspects,
                                            variantName = variantName,
                                            variantGroupId = variantGroupId,
                                            variantGroupName = variantGroupName,
                                        )
                                    } else {
                                        buildReplacementExercise(old, replacement)
                                    }
                                }
                            }
                            if (changedSession == target) target else {
                                changed = true
                                if (exactSource) sourceChanged = true
                                changedSession.copy(lastModifiedAtMs = nowMs)
                            }
                        }
                        if (sessions == week.sessions) week else week.copy(sessions = sessions)
                    })
                })
            })
        })
        if (!changed || !sourceChanged) return ReplacementBlockResult(program, skippedFutures)
        return ReplacementBlockResult(updated, skippedFutures)
    }

    private fun upsertEditedProgramSession(
        weekId: String,
        macroIndex: Int,
        mesoIndex: Int,
        session: Session,
        permanent: Boolean,
    ) {
        val stamped = if (permanent) {
            session.copy(lastModifiedAtMs = System.currentTimeMillis())
        } else {
            session
        }
        repository.upsertSessionInProgram(programId, weekId, macroIndex, mesoIndex, stamped)
    }

    private fun sanitizeLiveEditPersistenceScope(
        program: Program?,
        requested: ReplacementPersistenceScopeV2,
    ): ReplacementPersistenceScopeV2 {
        if (program == null) return ReplacementPersistenceScopeV2.SESSION_ONLY
        val permanentAllowed = WorkoutEditingRules.canPersistLiveStructuralChanges(program)
        return when (requested) {
            ReplacementPersistenceScopeV2.PERMANENT -> if (permanentAllowed) {
                ReplacementPersistenceScopeV2.PERMANENT
            } else ReplacementPersistenceScopeV2.SESSION_ONLY
            ReplacementPersistenceScopeV2.SESSION_ONLY -> ReplacementPersistenceScopeV2.SESSION_ONLY
            ReplacementPersistenceScopeV2.MESOCYCLE_MATCHING -> ReplacementPersistenceScopeV2.SESSION_ONLY
            ReplacementPersistenceScopeV2.BLOCK_MATCHING -> if (permanentAllowed) {
                ReplacementPersistenceScopeV2.PERMANENT
            } else ReplacementPersistenceScopeV2.SESSION_ONLY
        }
    }

    private fun Program.updateWeekSessions(
        macroIndex: Int,
        mesoIndex: Int,
        weekId: String,
        transform: (List<Session>) -> List<Session>,
    ): Program {
        var matchedExact = false
        val exact = copy(
            macrocycles = macrocycles.mapIndexed { currentMacroIndex, macro ->
                if (currentMacroIndex != macroIndex) return@mapIndexed macro
                var globalMesoIndex = 0
                macro.copy(blocks = macro.blocks.map { block ->
                    block.copy(mesocycles = block.mesocycles.map { meso ->
                        val currentGlobalMeso = globalMesoIndex++
                        if (currentGlobalMeso != mesoIndex) {
                            meso
                        } else {
                            meso.copy(weeks = meso.weeks.map { week ->
                                if (week.id != weekId) {
                                    week
                                } else {
                                    matchedExact = true
                                    week.copy(sessions = transform(week.sessions))
                                }
                            })
                        }
                    })
                })
            },
        )
        if (matchedExact) return exact
        return copy(
            macrocycles = macrocycles.map { macro ->
                macro.copy(blocks = macro.blocks.map { block ->
                    block.copy(mesocycles = block.mesocycles.map { meso ->
                        meso.copy(weeks = meso.weeks.map { week ->
                            if (week.id == weekId) week.copy(sessions = transform(week.sessions)) else week
                        })
                    })
                })
            },
        )
    }
}
