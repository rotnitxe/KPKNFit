package com.example.kpkn.screens.workout

import android.content.Context
import com.example.kpkn.data.exercises.catalogExerciseIndex
import com.example.kpkn.data.exercises.resolveCatalogExerciseInfoInIndex
import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.data.models.MuscleAdvance
import com.example.kpkn.data.models.MuscleRole
import com.example.kpkn.data.models.OmittedExercise
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.WeekVariant
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.data.models.discomfortLabel
import com.example.kpkn.domain.exercises.normalizedIdentityFields
import com.example.kpkn.domain.exercises.resolvedCanonicalExerciseId
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.data.diagnostics.KpknDiagnosticLogger
import com.example.kpkn.domain.exercises.ExerciseMuscleResolver
import com.example.kpkn.domain.training.ProgramCalendarEngine
import com.example.kpkn.domain.training.ProgramProgressEngine
import com.example.kpkn.domain.training.VolumeCalculator
import com.example.kpkn.domain.workout.WorkoutStructuralEditor
import com.example.kpkn.domain.workout.WorkoutTagResolver
import com.example.kpkn.services.workout.ActiveWorkoutHolder
import com.example.kpkn.services.workout.WorkoutRestAlertManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.Instant
import java.util.concurrent.TimeoutException

/**
 * Guidance for the P0 empty-session guard: a session without recorded sets is
 * never saved.  The finish sheet shows it while the guard would block, so the
 * block is never silent.
 */
internal const val FINISH_EMPTY_SESSION_GUIDANCE =
    "Registra al menos una serie para terminar o abandona sin guardar."

/** Aviso cuando guardar falla por un error inesperado: nunca se muestra el texto técnico de la excepción. */
internal const val FINISH_SAVE_FAILED_MESSAGE =
    "No se pudo guardar la sesión. Tu entreno sigue en curso: inténtalo de nuevo."

/** Aviso cuando no se puede calcular el resumen de recuperación de la hoja final. */
internal const val FINISH_PREVIEW_FAILED_MESSAGE =
    "No se pudo calcular el estado muscular. Cierra e inténtalo de nuevo."

/** Errores del guardado que ya traen un texto en español pensado para la persona. */
private val FINISH_USER_FACING_MESSAGES = setOf(
    "La ejecución activa cambió; vuelve a abrir la sesión.",
    "No hay una sesión activa que conservar.",
)

/** Texto para la persona cuando guardar falla (mensaje conocido en español o el genérico). */
internal fun finishFailureMessage(error: Throwable): String =
    error.message?.takeIf { it in FINISH_USER_FACING_MESSAGES } ?: FINISH_SAVE_FAILED_MESSAGE

/** Single source of the predicate that makes [WorkoutFinishController.finish] abort. */
internal fun isFinishBlockedForEmptySession(completedExercises: List<CompletedExercise>): Boolean =
    logicalSetCountFromCompleted(completedExercises) == 0

/** Message for the finish sheet, or null when the session has sets and can be saved. */
internal fun finishEmptySessionGuidance(completedExercises: List<CompletedExercise>): String? =
    FINISH_EMPTY_SESSION_GUIDANCE.takeIf { isFinishBlockedForEmptySession(completedExercises) }

/**
 * Owns workout finish flow: build log, persist, performance snapshots, volume-advance gate.
 */
class WorkoutFinishController(
    private val scope: CoroutineScope,
    private val appContext: Context,
    private val repository: ProgramRepository,
    private val programId: String,
    private val sessionId: String,
    private val exerciseIndex: () -> Map<String, ExerciseMuscleInfo>,
    private val performanceRangeStore: PerformanceRangeStore,
    private val restAlertManager: WorkoutRestAlertManager,
    private val restTimer: RestTimerController,
    private val getState: () -> WorkoutUiState,
    private val updateState: ((WorkoutUiState) -> WorkoutUiState) -> Unit,
    private val sessionForActiveMode: (Session, WeekVariant) -> Session,
    private val canonicalExerciseKey: (Exercise) -> String,
    private val catalogInfoForCompletedExercise: (CompletedExercise) -> ExerciseMuscleInfo?,
    private val updatePredictionBias: (SessionClosingFeedback) -> Unit,
    private val deferOnComplete: (() -> Unit) -> Unit,
    private val prepareVoiceDiagnosticExport: () -> Unit,
    /** Aviso cuando finish aborta por sesión sin series (guard P0 de log hueco). */
    private val onEmptySession: () -> Unit = {},
    /** Test seam; production supplies WorkoutRecordingGate.awaitIdle. */
    private val awaitRecordingIdle: suspend (Long) -> Boolean = { true },
    private val awaitStructuralPersistence: suspend () -> Unit = {},
    private val persistOngoing: suspend () -> Unit = {},
    private val workoutMediaRepository: com.example.kpkn.data.repository.WorkoutMediaRepository? = null,
    private val mediaSessionKey: () -> String = { "" },
    private val clearActiveWorkout: () -> Unit = { ActiveWorkoutHolder.clear() },
    private val onLogCommitted: (WorkoutLog) -> Unit = {},
) {
    fun finish(
        notes: String,
        fatigueLevel: Int,
        closingFeedback: SessionClosingFeedback,
        deferCompletionForStory: Boolean = false,
        onComplete: () -> Unit = {},
        onFailure: (Exception) -> Unit = {},
    ) {
        val initialState = getState()
        if (!initialState.logAlreadyWrittenId.isNullOrBlank()) {
            if (initialState.showVolumeAdvanceModal && initialState.pendingVolumeAdvances.isNotEmpty()) {
                updateState { it.copy(isFinishingWorkout = false, showFinishSheet = false) }
            } else if (deferCompletionForStory && initialState.finishSessionSaved) {
                updateState { it.copy(isFinishingWorkout = false, showFinishSheet = true) }
            } else {
                updateState { it.copy(isFinishingWorkout = false) }
            }
            return
        }
        if (!canStartWorkoutRecording(initialState) || initialState.session == null) return
        updateState { it.copy(isFinishingWorkout = true, finishWarning = null) }

        scope.launch {
            var durableLogId: String? = null
            var retainedVolumeModal = false
            var committedVolumeAdvances: List<MuscleAdvance> = emptyList()
            var onCompleteAttempted = false
            try {
                if (!awaitRecordingIdle(10_000L)) {
                    val warning = "No pude cerrar la sesión porque una serie sigue grabándose. Reintenta cuando termine."
                    KpknDiagnosticLogger.event(
                        namespace = "workout",
                        name = "session_finish_blocked_recording_timeout",
                        fields = mapOf(
                            "programId" to programId,
                            "workoutSessionId" to sessionId,
                            "timeoutMs" to 10_000L,
                        ),
                        sessionId = sessionId,
                    )
                    updateState {
                        it.copy(
                            isFinishingWorkout = false,
                            showFinishSheet = true,
                            finishWarning = warning,
                        )
                    }
                    runCatching { onFailure(TimeoutException(warning)) }
                    return@launch
                }

                awaitStructuralPersistence()

                // Read the state only after the recorder and structural persistence are idle
                // so the final in-flight set and queued structure changes are included.
                val state = getState()
                val session = state.session ?: run {
                    updateState { it.copy(isFinishingWorkout = false) }
                    return@launch
                }
                val activeSession = sessionForActiveMode(session, state.activeMode)
                val allExercises = activeSession.allExercises()
                val currentExerciseIndex = exerciseIndex()

                val completedExercises = (state.archivedCompletedExercises + toCompletedExercises(
                    session = activeSession,
                    completedSets = state.completedSets,
                    skippedExerciseIds = state.skippedExerciseIds,
                    catalogIndex = currentExerciseIndex,
                    includeCardioDetails = true,
                )).map { ex -> ex.copy(sets = ex.sets.map { set ->
                    if (set.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN)
                        set.copy(techniqueStatus = com.example.kpkn.data.models.RecordedTechniqueStatus.SKIPPED) else set
                }) }

        // Guard P0 de sesión vacía: sin series completadas no se persiste un log hueco
        // (drenaría 0 y taparía el problema); se aborta con feedback al usuario.
                if (isFinishBlockedForEmptySession(completedExercises)) {
            KpknDiagnosticLogger.event(
                namespace = "workout",
                name = "finish_blocked_empty_session",
                fields = mapOf(
                    "programId" to programId,
                    "workoutSessionId" to sessionId,
                    "reason" to "empty_session",
                ),
                sessionId = sessionId,
            )
            updateState { it.copy(isFinishingWorkout = false) }
            onEmptySession()
                    return@launch
                }

                val skippedWithNoSets = allExercises.filter { exercise ->
            exercise.id in state.skippedExerciseIds &&
                state.completedSets.keys.none { key -> key.startsWith("${exercise.id}_") }
        }
                val omittedExercises = skippedWithNoSets.map { exercise ->
            val catalogInfo = resolveCatalogExerciseInfoInIndex(
                index = currentExerciseIndex,
                catalogConfigurationId = exercise.catalogConfigurationId,
                exerciseDbId = exercise.exerciseDbId,
                exerciseId = exercise.exerciseId,
                exerciseName = exercise.name,
            )
            val displayName = com.example.kpkn.domain.exercises.exerciseDisplayParts(exercise, catalogInfo).text
            OmittedExercise(
                exerciseId = exercise.id,
                exerciseName = displayName,
                exerciseDbId = canonicalExerciseKey(exercise),
                variantName = exercise.variantName,
                selectedAspects = exercise.selectedAspects,
                effectiveMuscles = exercise.effectiveMuscles?.takeIf { it.isNotEmpty() } ?: catalogInfo?.involvedMuscles,
            )
        }

                val totalVolume = sessionTonnage(completedExercises)

                val logId = listOf(
            programId,
            sessionId,
            state.weekId.ifBlank { "noweek" },
            state.startTimeMs.toString(),
                ).joinToString("|")

                val finishSnapshot = state.finishResumeSnapshot
                val completionInstantIso = closingFeedback.completionInstantIso
                    ?: finishSnapshot?.completionInstantIso
                    ?: Instant.now().toString()
                val completionMs = runCatching { Instant.parse(completionInstantIso).toEpochMilli() }
                    .getOrElse { System.currentTimeMillis() }
                val durationMs = (completionMs - state.startTimeMs).coerceAtLeast(0L)
                val durationMinutes = (durationMs / 60000).toInt().coerceAtLeast(1)
                val finishOperationId = closingFeedback.finishOperationId
                    ?: finishSnapshot?.finishOperationId
                    ?: "finish-$logId"
                val completionLocalDate = runCatching {
                    com.example.kpkn.domain.time.ActivityLocalDate.fromInstantIso(completionInstantIso)
                }.getOrElse {
                    runCatching { LocalDate.parse(completionInstantIso.take(10)) }.getOrDefault(LocalDate.now())
                }
                val sessionLocalDate = finishSessionLocalDate(state.startTimeMs, fallback = completionLocalDate)
                val actualDate = com.example.kpkn.domain.time.ActivityLocalDate.formatIsoDate(sessionLocalDate)
                val scheduledDate = scheduledDateForSession(state.weekId, session)
                val scheduleDeltaDays = scheduledDate
                    ?.let { runCatching { ChronoUnit.DAYS.between(LocalDate.parse(it), LocalDate.parse(actualDate)).toInt() }.getOrNull() }

                val log = WorkoutLog(
                    id = logId,
                    programId = programId,
                    sessionId = sessionId,
                    sessionName = session.name,
                    date = completionInstantIso,
                    scheduledDate = scheduledDate,
                    actualDate = actualDate,
                    scheduleDeltaDays = scheduleDeltaDays,
                    durationMinutes = durationMinutes,
                    actualDurationSeconds = durationMs / 1000,
                    actualDurationSource = "elapsed_session_clock",
                    completedExercises = completedExercises,
                    fatigueLevel = null,
                    sessionEffortRpe = closingFeedback.sessionEffortRpe?.takeIf { it.isFinite() && it in 0.0..10.0 },
                    sessionEffortProtocol = closingFeedback.sessionEffortRpe?.let { "session_rpe_0_10_v1" },
                    discomforts = (
                        closingFeedback.discomforts +
                            state.postExerciseFeedbackByExerciseId.values
                                .flatMap { fb -> fb.discomfortIds }
                                .filter { it != "none" }
                                .map { discomfortLabel(it) }
                        ).distinct(),
                    notes = notes.ifBlank { state.sessionNotes }.ifBlank { null },
                    totalVolume = totalVolume,
                    weekId = state.weekId,
                    macroIndex = state.macroIndex,
                    mesoIndex = state.mesoIndex,
                    clarityRating = closingFeedback.clarityRating,
                    environmentTags = closingFeedback.environmentTags,
                    planDeviations = state.planDeviations,
                    exerciseTags = state.exerciseTags,
                    exerciseTagIds = state.activeTagsByExercise.mapValues { (_, ids) -> ids.firstOrNull().orEmpty() }
                        .filterValues { it.isNotBlank() },
                    exerciseNotes = state.exerciseNotes,
                    exercisePhotos = state.exercisePhotos,
                    sessionMilestones = state.sessionMilestones,
                    sessionNotes = state.sessionNotes,
                    recordedSportId = state.recordedSportId,
                    calibrationDecisions = state.calibrationDecisions.map { it.copy(sessionLogId = logId) },
                    sessionSavedNotes = state.sessionSavedNotes,
                    sessionPhotos = state.sessionPhotos,
                    sessionChecklist = state.sessionChecklist,
                    contextualPerformanceStateV2 = state.contextualPerformanceCache,
                    globalPerformanceStateV3 = state.globalPerformanceCache,
                    contextProfilesV3 = state.contextProfilesV3,
                    replacementDecisionsV2 = repository.getReplacementDecisions(programId)
                        .filter { it.sessionId == sessionId }
                        .take(24),
                    postExerciseReports = state.postExerciseFeedbackByExerciseId.values.map { fb ->
                        com.example.kpkn.data.models.ExerciseDiscomfortReport(
                            exerciseId = fb.exerciseId,
                            exerciseDbId = fb.exerciseDbId,
                            canonicalExerciseId = fb.canonicalExerciseId,
                            exerciseName = fb.exerciseName,
                            technicalQuality = fb.technicalQuality,
                            discomfortIds = fb.discomfortIds.filter { it != "none" },
                            notes = fb.notes,
                            perceivedIntensityRpe = fb.perceivedIntensityRpe,
                            perceivedFailure = fb.perceivedFailure,
                            limitingFactors = fb.limitingFactors,
                        )
                    },
                    omittedExercises = omittedExercises,
                    preparationReports = state.preparationReports,
                    recordedWarmupSets = state.completedSets.filterValues { it.isWarmup },
                    omittedSeries = expandedOmissionKeys(state),
                    mediaSetBindings = state.mediaSetBindings,
                    legacyMediaInvalidatedExerciseIds = state.legacyMediaInvalidatedExerciseIds,
                    variantProgress = state.variantProgress + (state.activeMode to snapshotVariantProgress(state)),
                    energySummary = null,
                    stillPresentDiscomfortIds = (
                        closingFeedback.stillPresentDiscomfortIds +
                            state.postExerciseFeedbackByExerciseId.values.flatMap { it.stillPresentDiscomfortIds }
                        ).distinct(),
                ).normalizedIdentityFields()

                val volumeDeltas = if (state.volumeAdvanceHandled) {
                    emptyList()
                } else {
                    computeVolumeDelta(
                        plannedSession = session,
                        completedSets = state.completedSets,
                    )
                }
                val keepOngoingForVolume = shouldKeepOngoingForVolumeAdvance(
                    volumeDeltas = volumeDeltas,
                    volumeAdvanceHandled = state.volumeAdvanceHandled,
                )
                val retainOngoingForVolume = keepOngoingForVolume && state.programId.isNotBlank()
                retainedVolumeModal = retainOngoingForVolume
                committedVolumeAdvances = volumeDeltas
                val mediaKey = mediaSessionKey().takeIf { it.isNotBlank() }
                withContext(NonCancellable) {
                    if (programId.isNotBlank()) {
                        runCatching { syncChangedActiveTagsToProgram(state, System.currentTimeMillis()) }
                    }
                    runCatching { repository.flushPendingWrites() }
                    repository.finalizeWorkout(
                        log,
                        clearOngoing = !retainOngoingForVolume,
                        mediaSessionKey = mediaKey,
                        retainedOngoingTransform = if (retainOngoingForVolume) {
                            { ongoing ->
                                ongoing.copy(
                                    pendingVolumeAdvances = volumeDeltas,
                                    showVolumeAdvanceModal = true,
                                    showFinishSheet = false,
                                    finishResumeSnapshot = null,
                                    logAlreadyWrittenId = log.id,
                                )
                            }
                        } else {
                            null
                        },
                        expectedExecutionStartTimeMs = state.startTimeMs,
                    )
                    // Mark the commit before returning to the caller's cancellable context.
                    durableLogId = log.id
                    runPostCommitSafely(log.id, "shared_load_references") { onLogCommitted(log) }
                }

                if (retainOngoingForVolume) {
                    runPostCommitSafely(log.id, "defer_volume_completion") { deferOnComplete(onComplete) }
                    updateState {
                        it.copy(
                            pendingVolumeAdvances = volumeDeltas,
                            showVolumeAdvanceModal = true,
                            showFinishSheet = false,
                            finishSessionSaved = false,
                            isFinishingWorkout = false,
                            finishResumeSnapshot = null,
                            logAlreadyWrittenId = log.id,
                        )
                    }
                } else if (deferCompletionForStory) {
                    runPostCommitSafely(log.id, "defer_story_completion") { deferOnComplete(onComplete) }
                    updateState {
                        it.copy(
                            finishSessionSaved = true,
                            showFinishSheet = true,
                            isFinishingWorkout = false,
                            finishResumeSnapshot = null,
                            logAlreadyWrittenId = log.id,
                        )
                    }
                } else {
                    // The log and ongoing clear are durable. Publish success before
                    // diagnostics, history, timer cleanup, or user callbacks run.
                    updateState {
                        it.copy(
                            isComplete = true,
                            showFinishSheet = false,
                            isFinishingWorkout = false,
                            finishResumeSnapshot = null,
                            logAlreadyWrittenId = log.id,
                        )
                    }
                }

                runPostCommitSafely(log.id, "post_persisted_diagnostics") {
                    KpknDiagnosticLogger.event(
                        namespace = "workout",
                        name = "session_finished",
                        fields = mapOf(
                            "programId" to programId,
                            "workoutSessionId" to sessionId,
                            "logId" to log.id,
                            "completedExerciseCount" to log.completedExercises.size,
                            "completedSetCount" to log.completedExercises.sumOf { it.sets.size },
                            "setsDone" to log.completedExercises.sumOf { it.sets.size },
                            "setsPlanned" to activeSession.allExercises().sumOf { it.sets.size },
                            "durationMs" to durationMs,
                            "durationMinutes" to durationMinutes,
                            "totalVolume" to totalVolume,
                            "volumeKg" to totalVolume,
                            "savedLogId" to log.id,
                            "finishOperationId" to finishOperationId,
                            "completionInstantIso" to completionInstantIso,
                        ),
                        sessionId = sessionId,
                    )
                }
                runPostCommitSafely(log.id, "cancel_rest_alerts") { restAlertManager.cancelRestAlerts(cancelFinished = true) }
                runPostCommitSafely(log.id, "clear_rest_timer") { restTimer.clearActiveTimerId() }
                schedulePostCommitPersistence(log, activeSession, state)

                if (retainOngoingForVolume) return@launch

                runPostCommitSafely(log.id, "prepare_voice_diagnostics") { prepareVoiceDiagnosticExport() }
                runPostCommitSafely(log.id, "clear_active_workout") { clearActiveWorkout() }
                if (!deferCompletionForStory) {
                    onCompleteAttempted = true
                    runPostCommitSafely(log.id, "completion_callback") { onComplete() }
                }
            } catch (error: Exception) {
                val savedLogId = durableLogId
                if (error is CancellationException && savedLogId == null) {
                    // The scope was cancelled (screen left / ViewModel cleared) before the Room
                    // commit. Nothing was saved and nothing failed: release the "finishing" latch so
                    // the next «Terminar» works, never show the cancellation text as a warning, and
                    // rethrow so structured concurrency keeps working.
                    KpknDiagnosticLogger.event(
                        namespace = "workout",
                        name = "session_finish_cancelled",
                        fields = mapOf(
                            "programId" to programId,
                            "workoutSessionId" to sessionId,
                            "exceptionType" to error.javaClass.name,
                        ),
                        sessionId = sessionId,
                    )
                    runCatching { updateState { it.copy(isFinishingWorkout = false) } }
                    throw error
                }
                if (savedLogId != null) {
                    // The Room commit already succeeded. Keep the terminal/modal
                    // state and never report an ancillary failure as a save failure.
                    reportPostCommitFailure(savedLogId, "finish_post_commit", error)
                    runCatching {
                        updateState {
                            if (retainedVolumeModal) {
                                it.copy(
                                    pendingVolumeAdvances = committedVolumeAdvances,
                                    showVolumeAdvanceModal = true,
                                    showFinishSheet = false,
                                    finishSessionSaved = false,
                                    isFinishingWorkout = false,
                                    finishResumeSnapshot = null,
                                    logAlreadyWrittenId = savedLogId,
                                )
                            } else if (deferCompletionForStory) {
                                it.copy(
                                    finishSessionSaved = true,
                                    showFinishSheet = true,
                                    isFinishingWorkout = false,
                                    finishResumeSnapshot = null,
                                    logAlreadyWrittenId = savedLogId,
                                )
                            } else {
                                it.copy(
                                    isComplete = true,
                                    showFinishSheet = false,
                                    isFinishingWorkout = false,
                                    finishResumeSnapshot = null,
                                    logAlreadyWrittenId = savedLogId,
                                )
                            }
                        }
                    }
                    if (!retainedVolumeModal) {
                        runPostCommitSafely(savedLogId, "clear_active_workout_recovery") { clearActiveWorkout() }
                        if (!deferCompletionForStory && !onCompleteAttempted) {
                            onCompleteAttempted = true
                            runPostCommitSafely(savedLogId, "completion_callback_recovery") { onComplete() }
                        }
                    }
                    if (error is CancellationException) throw error
                    return@launch
                }
                error.printStackTrace()
                KpknDiagnosticLogger.event(
                    namespace = "workout",
                    name = "session_finish_failed",
                    fields = mapOf(
                        "programId" to programId,
                        "workoutSessionId" to sessionId,
                        "exceptionType" to error.javaClass.name,
                        "exceptionMessage" to error.message,
                    ),
                    sessionId = sessionId,
                )
                updateState {
                    it.copy(
                        isFinishingWorkout = false,
                        finishWarning = finishFailureMessage(error),
                    )
                }
                // (P0) El caller (p.ej. cierre por voz) puede avisar que el save falló.
                runCatching { onFailure(error) }
            }
        }
    }

    private fun schedulePostCommitPersistence(
        log: WorkoutLog,
        activeSession: Session,
        state: WorkoutUiState,
    ) {
        val contextualPerformance = state.contextualPerformanceCache.values.toList()
        val globalPerformance = state.globalPerformanceCache.values.toList()
        val feedbackSnapshot = state.postExerciseFeedbackByExerciseId.toMap()
        runCatching {
            repository.ongoingPersistenceScope.launch {
                runCatching {
                    com.example.kpkn.screens.sessioneditor.TrainedSessionVersionStore
                        .getInstance(appContext)
                        .maybeAppendAfterTraining(
                            sessionId = sessionId,
                            session = activeSession,
                            reason = "Sesión entrenada",
                        )
                }.onFailure { error -> reportPostCommitFailure(log.id, "trained_session_history", error) }

                runCatching {
                    contextualPerformance.forEach { repository.upsertContextPerformanceState(it) }
                    globalPerformance.forEach { repository.upsertGlobalPerformanceState(it) }
                    performanceRangeStore.persistFinishedSessionPerformance(
                        completedExercises = log.completedExercises,
                        sessionId = sessionId,
                        postExerciseFeedbackByExerciseId = feedbackSnapshot,
                    )
                }.onFailure { error -> reportPostCommitFailure(log.id, "performance_snapshots", error) }
            }
        }.onFailure { error -> reportPostCommitFailure(log.id, "enqueue_finish_persistence", error) }
    }

    private fun runPostCommitSafely(logId: String, operation: String, action: () -> Unit) {
        runCatching(action).onFailure { error -> reportPostCommitFailure(logId, operation, error) }
    }

    private fun reportPostCommitFailure(logId: String, operation: String, error: Throwable) {
        runCatching {
            KpknDiagnosticLogger.event(
                namespace = "workout",
                name = "session_finish_auxiliary_failed",
                fields = mapOf(
                    "programId" to programId,
                    "workoutSessionId" to sessionId,
                    "logId" to logId,
                    "operation" to operation,
                    "exceptionType" to error.javaClass.name,
                    "exceptionMessage" to error.message,
                ),
                sessionId = sessionId,
            )
        }
        runCatching {
            updateState { state ->
                if (state.finishWarning != null) state else state.copy(
                    finishWarning = "Entreno guardado, pero no se pudo completar una actualización secundaria.",
                )
            }
        }
    }

    fun computeVolumeDelta(
        plannedSession: Session,
        completedSets: Map<String, CompletedSet>,
    ): List<MuscleAdvance> {
        val state = getState()
        val activeMode = state.activeMode
        val baseline = sessionForActiveMode(state.plannedSessionBaseline ?: plannedSession, activeMode)
        val live = sessionForActiveMode(state.session ?: plannedSession, activeMode)
        val resolvedWeekId = ProgramProgressEngine.templateWeekIdFromInstance(state.weekId)
            ?.takeIf { state.weekId.isNotBlank() }
            ?: state.weekId
        return computeWorkoutVolumeDelta(
            programId = state.programId,
            macroIndex = state.macroIndex,
            mesoIndex = state.mesoIndex,
            weekId = resolvedWeekId,
            plannedSession = baseline,
            completedSets = completedSets,
            exerciseIndex = exerciseIndex(),
            repository = repository,
            liveSession = live,
        )
    }

    fun offerLiveVolumeAdvance() {
        val state = getState()
        if (state.showVolumeAdvanceModal || state.volumeAdvanceHandled) return
        val live = state.session ?: return
        val deltas = computeVolumeDelta(live, state.completedSets)
        if (deltas.isEmpty()) return
        updateState {
            it.copy(
                pendingVolumeAdvances = deltas,
                showVolumeAdvanceModal = true,
            )
        }
    }

    private fun scheduledDateForSession(weekId: String?, session: Session): String? {
        if (weekId.isNullOrBlank()) return null
        val program = repository.getProgramById(programId) ?: return null
        val projection = ProgramCalendarEngine.project(program)
        val projectedWeek = projection.weeks.firstOrNull { it.weekId == weekId || it.weekInstanceId == weekId }
        if (projectedWeek?.sessionDates?.containsKey(session.id) == true && projectedWeek.sessionDates[session.id] == null) return null
        val projected = projection.scheduledDateFor(session, weekId)
        if (projected != null) return projected.toString()
        val week = program.macrocycles
            .asSequence()
            .flatMap { macro -> macro.blocks.asSequence() }
            .flatMap { block -> block.mesocycles.asSequence() }
            .flatMap { meso -> meso.weeks.asSequence() }
            .firstOrNull { it.id == weekId }
            ?: return null
        val day = session.dayOfWeek?.coerceIn(1, 7)
        val explicit = day?.let { week.trainingDayDates[it] }
        if (!explicit.isNullOrBlank()) return explicit
        val start = runCatching { LocalDate.parse(week.startDate) }.getOrNull() ?: return null
        return day?.let { start.plusDays((it - 1).toLong()).toString() } ?: week.startDate
    }

    private suspend fun syncChangedActiveTagsToProgram(state: WorkoutUiState, nowMs: Long) {
        val liveSession = state.session ?: return
        val modeSession = sessionForActiveMode(liveSession, state.activeMode)
        data class DesiredTagUpdate(
            val identity: LiveExerciseSlotIdentity,
            val targetTagId: String,
        )
        val desiredUpdates = modeSession.allExercises().mapNotNull { ex ->
            val activeTagId = state.activeTagsByExercise[ex.id]?.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            if (activeTagId == ex.workoutTagId) return@mapNotNull null
            val exKey = canonicalExerciseKey(ex)
            val activeTag = state.userCreatedTags[exKey]?.firstOrNull { it.id == activeTagId }
            val activeTagName = activeTag?.name ?: state.exerciseTags[ex.id]
            // Avoid pinning Default onto an exercise that intentionally had no explicit tag.
            if (ex.workoutTagId == null && (activeTag?.isDefault == true || WorkoutTagResolver.isDefaultName(activeTagName))) {
                return@mapNotNull null
            }
            DesiredTagUpdate(
                identity = LiveExerciseSlotIdentity.from(ex, modeSession),
                targetTagId = activeTagId,
            )
        }
        if (desiredUpdates.isEmpty()) return

        val snapshot = repository.getProgramById(programId) ?: return
        val effectiveWeekId = ProgramProgressEngine.templateWeekIdFromInstance(state.weekId)
            ?.takeIf { state.weekId.isNotBlank() }
            ?: state.weekId
        if (effectiveWeekId.isBlank()) return

        var sourceWeekOrdinal = -1
        var sourceVariant: WeekVariant? = null
        var sourceLineage: String? = null
        var sourceMesoLocal = state.mesoIndex
        var sourceMacro = state.macroIndex
        var sourceMesoGlobal = state.mesoIndex
        var ordinal = 0
        snapshot.macrocycles.forEachIndexed { mIdx, macro ->
            var mesoOffset = 0
            macro.blocks.forEach { block ->
                block.mesocycles.forEachIndexed { localMeso, meso ->
                    val globalMeso = mesoOffset + localMeso
                    meso.weeks.forEach { week ->
                        val weekOrd = ordinal++
                        val matchesWeek = week.id == effectiveWeekId || week.id == state.weekId
                        if (matchesWeek) {
                            val matchSession = week.sessions.firstOrNull { it.id == sessionId }
                            if (matchSession != null) {
                                sourceWeekOrdinal = weekOrd
                                sourceVariant = week.variant
                                sourceLineage = matchSession.logicalLineageId
                                sourceMacro = mIdx
                                sourceMesoLocal = localMeso
                                sourceMesoGlobal = globalMeso
                            }
                        }
                    }
                }
                mesoOffset += block.mesocycles.size
            }
        }
        if (sourceWeekOrdinal < 0) return

        fun sameLineage(expected: String?, candidate: String?): Boolean {
            if (expected == null || candidate == null) return false
            if (expected == candidate) return true
            if (expected.startsWith("plan:") && candidate.startsWith("plan:")) {
                val pattern = Regex(":b\\d+:")
                return expected.replace(pattern, ":b*:") == candidate.replace(pattern, ":b*:")
            }
            return false
        }

        val opId = "finish-tag-sync:$programId:$effectiveWeekId:$sessionId:${state.activeMode.name}:${state.startTimeMs}"
        repository.commitLiveProgramLineageEditNow(
            programId = programId,
            weekId = effectiveWeekId,
            macroIndex = sourceMacro,
            mesoIndex = sourceMesoGlobal,
            sessionId = sessionId,
            variant = state.activeMode,
            operationId = opId,
            reason = "Sincronizó etiquetas activas al finalizar sesión",
            transform = { latestProgram ->
                var ord = 0
                var anyChanged = false
                val updatedProgram = latestProgram.copy(
                    macrocycles = latestProgram.macrocycles.mapIndexed { mIdx, macro ->
                        macro.copy(blocks = macro.blocks.map { block ->
                            block.copy(mesocycles = block.mesocycles.mapIndexed { lMeso, meso ->
                                meso.copy(weeks = meso.weeks.map { week ->
                                    val weekOrd = ord++
                                    val isSourceWeek = mIdx == sourceMacro && lMeso == sourceMesoLocal &&
                                        (week.id == effectiveWeekId || week.id == state.weekId)
                                    val isFutureVariantWeek = weekOrd > sourceWeekOrdinal &&
                                        (week.variant ?: WeekVariant.A) == (sourceVariant ?: WeekVariant.A)
                                    if (!isSourceWeek && !isFutureVariantWeek) return@map week
                                    val updatedSessions = week.sessions.map { candidateSession ->
                                        val isSource = isSourceWeek && candidateSession.id == sessionId
                                        val isFutureSameLineage = isFutureVariantWeek &&
                                            sameLineage(sourceLineage, candidateSession.logicalLineageId)
                                        if (!isSource && !isFutureSameLineage) return@map candidateSession
                                        val nextSession = WorkoutStructuralEditor.withModeSession(candidateSession, state.activeMode) { targetMode ->
                                            var changedMode = targetMode
                                            desiredUpdates.forEach { upd ->
                                                val allEx = changedMode.allExercises()
                                                val matchEx = allEx.filter(upd.identity::matches).singleOrNull()
                                                    ?: if (isSource) allEx.firstOrNull { it.id == upd.identity.exerciseId } else null
                                                        ?: if (!upd.identity.hasStableRecipeSlot && !upd.identity.canonicalExerciseKey.isNullOrBlank()) {
                                                            allEx.filter {
                                                                it.resolvedCanonicalExerciseId().equals(upd.identity.canonicalExerciseKey, ignoreCase = true)
                                                            }.singleOrNull()
                                                        } else null
                                                if (matchEx != null && matchEx.workoutTagId != upd.targetTagId) {
                                                    changedMode = WorkoutStructuralEditor.replaceExerciseById(changedMode, matchEx.id) {
                                                        it.copy(workoutTagId = upd.targetTagId)
                                                    }
                                                }
                                            }
                                            changedMode
                                        }
                                        if (nextSession != candidateSession) {
                                            anyChanged = true
                                            nextSession.copy(lastModifiedAtMs = nowMs)
                                        } else candidateSession
                                    }
                                    if (updatedSessions == week.sessions) week else week.copy(sessions = updatedSessions)
                                })
                            })
                        })
                    },
                )
                if (anyChanged) updatedProgram else null
            },
        )
    }
}

internal fun computeMuscleSetSurplus(
    plannedSession: Session,
    liveSession: Session,
    completedSets: Map<String, CompletedSet>,
    exerciseIndex: Map<String, ExerciseMuscleInfo>,
): Map<String, Double> {
    fun primaryMuscleIds(exercise: Exercise): List<String> {
        resolveCatalogExerciseInfoInIndex(
            index = exerciseIndex,
            catalogConfigurationId = exercise.catalogConfigurationId,
            exerciseDbId = exercise.exerciseDbId,
            exerciseId = exercise.exerciseId,
            exerciseName = exercise.name,
        ) ?: return emptyList()
        return ExerciseMuscleResolver.effectiveMusclesForVolume(exercise, exerciseIndex)
            .filter { it.role == MuscleRole.PRIMARY }
            .map { VolumeCalculator.normalizeCanonicalMuscleGroup(it.muscle, it.emphasis) }
            .filter { it.isNotBlank() }
    }

    val plannedPerMuscle = mutableMapOf<String, Double>()
    for (exercise in plannedSession.allExercises()) {
        for (muscleId in primaryMuscleIds(exercise)) {
            plannedPerMuscle[muscleId] = (plannedPerMuscle[muscleId] ?: 0.0) + exercise.sets.size
        }
    }

    val completedByExercise = liveSession.allExercises().associate { exercise ->
        exercise.id to logicalWorkingSetCount(exercise, completedSets)
    }

    val actualPerMuscle = mutableMapOf<String, Double>()
    for (exercise in liveSession.allExercises()) {
        val sets = completedByExercise[exercise.id] ?: 0
        if (sets == 0) continue
        for (muscleId in primaryMuscleIds(exercise)) {
            actualPerMuscle[muscleId] = (actualPerMuscle[muscleId] ?: 0.0) + sets
        }
    }

    val surplus = mutableMapOf<String, Double>()
    (plannedPerMuscle.keys + actualPerMuscle.keys).forEach { muscleId ->
        val delta = (actualPerMuscle[muscleId] ?: 0.0) - (plannedPerMuscle[muscleId] ?: 0.0)
        if (delta > 0) surplus[muscleId] = delta
    }
    return surplus
}

internal fun computeWorkoutVolumeDelta(
    programId: String,
    macroIndex: Int,
    mesoIndex: Int,
    weekId: String,
    plannedSession: Session,
    completedSets: Map<String, CompletedSet>,
    exerciseIndex: Map<String, ExerciseMuscleInfo>,
    repository: ProgramRepository,
    liveSession: Session = plannedSession,
): List<MuscleAdvance> {
    if (programId.isEmpty()) return emptyList()

    val surplusMuscles = computeMuscleSetSurplus(
        plannedSession = plannedSession,
        liveSession = liveSession,
        completedSets = completedSets,
        exerciseIndex = exerciseIndex,
    )
    if (surplusMuscles.isEmpty()) return emptyList()

    val program = repository.getProgramById(programId) ?: return emptyList()
    val week = program.macrocycles
        .getOrNull(macroIndex)?.blocks
        ?.flatMap { it.mesocycles }
        ?.getOrNull(mesoIndex)?.weeks
        ?.firstOrNull { it.id == weekId } ?: return emptyList()
    val weekSessions = week.sessions

    val nextSession = com.example.kpkn.domain.sessionassistant.SessionAssistantEngine.findNextSessionWithMuscles(
        currentSessionId = liveSession.id.ifBlank { plannedSession.id },
        weekSessions = weekSessions,
        muscleIds = surplusMuscles.keys.toList(),
        exerciseIndex = exerciseIndex,
    ) ?: return emptyList()

    return com.example.kpkn.domain.sessionassistant.SessionAssistantEngine.computeProposedDiscounts(
        currentSession = plannedSession,
        nextSession = nextSession,
        targetMuscles = surplusMuscles.keys.toList(),
        completedSets = completedSets,
        exerciseIndex = exerciseIndex,
        liveSession = liveSession,
    ).map { advance ->
        advance.copy(
            muscleName = VolumeCalculator.normalizeCanonicalMuscleGroup(advance.muscleId)
                .ifBlank { advance.muscleName.ifBlank { advance.muscleId } },
        )
    }
}

internal fun shouldKeepOngoingForVolumeAdvance(
    volumeDeltas: List<*>,
    volumeAdvanceHandled: Boolean,
): Boolean = !volumeAdvanceHandled && volumeDeltas.isNotEmpty()
