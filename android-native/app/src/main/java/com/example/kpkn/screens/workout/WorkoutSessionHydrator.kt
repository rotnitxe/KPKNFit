package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.ActiveProgramState
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.OngoingWorkoutState
import com.example.kpkn.data.models.Block
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SimpleProgramKind
import com.example.kpkn.data.models.WeekVariant
import com.example.kpkn.data.models.WorkoutContextProfile
import com.example.kpkn.data.models.WorkoutHeaderWidgets
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.data.models.isEffectivelyUnilateral
import com.example.kpkn.data.models.isSimpleProgram
import com.example.kpkn.data.models.performedPurpose
import com.example.kpkn.data.models.normalizeMobilityCompatibility
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.data.repository.StartWorkoutResult
import com.example.kpkn.domain.exercises.normalizedIdentityFields
import com.example.kpkn.domain.exercises.resolvedCanonicalExerciseId
import com.example.kpkn.domain.exercises.catalogv2.SessionCatalogNameReconciler
import com.example.kpkn.domain.training.ProgramProgressEngine
import com.example.kpkn.domain.training.ProgramExecutionReplacementEngine
import com.example.kpkn.domain.relator.RelatorProgressionContext
import com.example.kpkn.domain.workout.WorkoutContextRecurrenceEngine
import com.example.kpkn.domain.workout.WorkoutTagResolver
import com.example.kpkn.services.workout.ActiveWorkoutHolder

/**
 * Session bootstrap: program lookup, resume state, profile/tag hydration, rest restore.
 */
class WorkoutSessionHydrator(
    private val repository: ProgramRepository,
    private val programId: String,
    private val sessionId: String,
    private val getState: () -> WorkoutUiState,
    private val updateState: ((WorkoutUiState) -> WorkoutUiState) -> Unit,
    private val ports: Ports,
    private val claimOngoing: suspend (OngoingWorkoutState) -> OngoingWorkoutState = { it },
) {
    interface Ports {
        fun sessionForActiveMode(base: Session, mode: WeekVariant): Session
        fun sanitizeSessionLoadModes(session: Session): Session
        fun normalizeSupersetsForWorkout(session: Session): Session
        fun canonicalExerciseKey(exercise: Exercise): String
        fun hydrateContextProfiles(
            exercises: List<Exercise>,
            resumedState: OngoingWorkoutState?,
        ): Pair<Map<String, WorkoutContextProfile>, Map<String, String>>
        fun migrateContextProfilesToTags(
            profiles: Map<String, WorkoutContextProfile>,
            exerciseKey: String,
        ): List<com.example.kpkn.data.models.WorkoutTag>
        fun mergeDurableTags(
            exerciseKey: String,
            resumed: List<com.example.kpkn.data.models.WorkoutTag>,
            profiles: Map<String, WorkoutContextProfile>,
        ): List<com.example.kpkn.data.models.WorkoutTag>
        fun resolveResumePosition(
            exercises: List<Exercise>,
            completedSets: Map<String, com.example.kpkn.data.models.CompletedSet>,
            preferredExerciseId: String?,
            preferredSetId: String?,
        ): Pair<Int, Int>
        fun parseWorkoutSetKey(key: String, exercises: List<Exercise>?): ParsedWorkoutSetKey?
        fun buildEditingStateForPosition(
            completedSets: Map<String, com.example.kpkn.data.models.CompletedSet>,
            exercise: Exercise?,
            setIdx: Int,
            preferredSide: String? = null,
        ): WorkoutEditingState?
        fun refreshLoadSuggestions(state: WorkoutUiState)
        fun nextIncompleteStepAfter(state: WorkoutUiState, includeCurrent: Boolean = false): WorkoutStep?
        fun firstIncompleteStep(state: WorkoutUiState): WorkoutStep?
        fun startSessionTimer(remainingSeconds: Int)
        fun workoutWidgetsSessionKey(): String
        fun bindActiveWorkoutHolder()
        fun restAlertCapability(soundsEnabled: Boolean): RestAlertCapability
        fun openFinishSheet()
    }

    data class RestAlertCapability(
        val notificationsEnabled: Boolean,
        val exactAlarmGranted: Boolean,
        val soundReady: Boolean,
    )

    data class ParsedWorkoutSetKey(
        val exerciseId: String,
        val setIdx: Int,
        val side: String?,
    )

    suspend fun loadSession(): Boolean {
        repository.mutateProgramNow(programId) { current -> com.example.kpkn.domain.training.ExerciseTrainingMax.migrate(current) }
        val program = repository.getProgramById(programId) ?: return false
        var foundSession: Session? = null
        var foundWeekId = ""
        var foundWeekIsLoopWeek = false
        var foundMacroIdx = 0
        var foundMesoIdx = 0
        var foundBlock: Block? = null

        outer@ for ((macroIdx, macro) in program.macrocycles.withIndex()) {
            var mesoOffset = 0
            for (block in macro.blocks) {
                for ((mesoIdx, meso) in block.mesocycles.withIndex()) {
                    val flattenedMesoIdx = mesoOffset + mesoIdx
                    for (week in meso.weeks) {
                        val s = week.sessions.find { it.id == sessionId }
                        if (s != null) {
                            foundSession = s
                            foundWeekId = week.id
                            foundWeekIsLoopWeek = week.isLoopWeek
                            foundMacroIdx = macroIdx
                            foundMesoIdx = flattenedMesoIdx
                            foundBlock = block
                            break@outer
                        }
                    }
                }
                mesoOffset += block.mesocycles.size
            }
        }

        val active = repository.activeProgramState.value?.takeIf { it.programId == programId }
        val rawSession = foundSession
        if (rawSession != null &&
            !foundWeekIsLoopWeek &&
            program.isSimpleProgram &&
            program.simpleProgramKind == SimpleProgramKind.CYCLIC &&
            program.loops.any { it.mode == com.example.kpkn.data.models.LoopMode.PROGRESSIVE_WAVE }
        ) {
            val activeCycle = (program.runState?.cycleNumber ?: active?.currentCycleNumber ?: com.example.kpkn.domain.training.LoopEngine.getCurrentCycle(program)).coerceAtLeast(1)
            val programLogs = repository.getLogsForProgram(programId)
            val hydratedForWave = com.example.kpkn.domain.training.ExerciseTrainingMax.hydrateSession(program, rawSession)
            foundSession = com.example.kpkn.domain.training.LoopWaveModulator.applyActiveWavesToSession(
                program = program,
                session = hydratedForWave,
                cycleNumber = activeCycle,
                workoutLogs = programLogs,
            )
        }
        val sessionMissingFromProgram = foundSession == null
        val snapshotForThis = snapshotMatchesLiveSession(
            repository.ongoingWorkout.value,
            programId,
            sessionId,
        )?.let { claimOngoing(it) }
        if (foundSession == null) {
            val snap = snapshotForThis ?: return false
            foundSession = snap.session
            if (foundWeekId.isBlank()) foundWeekId = snap.weekId.orEmpty()
            foundMacroIdx = snap.macroIndex ?: 0
            foundMesoIdx = snap.mesoIndex ?: 0
        }
        val session = foundSession ?: return false
        val resumedState = snapshotForThis
        val acceptedCalibrations = repository.calibrationDecisions.accepted(System.currentTimeMillis(),
            excludingSessionLogId = resumedState?.let {
                com.example.kpkn.data.repository.CalibrationDecisionRepository.executionId(programId, sessionId, it.startTime)
            })
        val priorSessionLog = if (resumedState == null) {
            repository.getLogsForSession(sessionId)
                .filter { it.programId == programId }
                .maxByOrNull { it.date }
        } else {
            null
        }

        val resolvedWeekId = resolveWorkoutWeekId(
            program = program,
            templateOrInstanceWeekId = resumedState?.weekId ?: foundWeekId,
            active = active,
        )

        val restoredMode = resumedState?.activeMode ?: WeekVariant.A
        val executionSession = if (resumedState == null) {
            ProgramExecutionReplacementEngine.applyPending(
                program = program,
                session = session,
                programRunId = program.runState?.runId ?: active?.programRunId,
                cycleNumber = program.runState?.cycleNumber ?: active?.currentCycleNumber,
                weekTemplateId = ProgramProgressEngine.templateWeekIdFromInstance(foundWeekId) ?: foundWeekId,
                weekInstanceId = resolvedWeekId,
                variant = restoredMode,
            ).session
        } else {
            session
        }
        val restoredSession = com.example.kpkn.domain.training.ExerciseTrainingMax.hydrateSession(program, resumedState?.session ?: executionSession)
            .normalizeMobilityCompatibility()
            .normalizedIdentityFields()
            .let(::reconcileHydratedSessionNames)
            .let(ports::normalizeSupersetsForWorkout)
            .let(ports::sanitizeSessionLoadModes)
        val restoredCompletedSets = resumedState?.completedSets ?: emptyMap()
        val restoredSkippedExerciseIds = resumedState?.skippedExerciseIds ?: emptySet()
        val restoredOmittedSetKeys = resumedState?.omittedSetKeys ?: emptySet()
        val restoredWarmupCompletedExerciseIds = resumedState?.warmupCompletedExerciseIds ?: emptySet()
        val restoredMobilityCompletedExerciseIds = resumedState?.mobilityCompletedExerciseIds ?: emptySet()
        val restoredMobilityTotalCompletedStepKeys = resumedState?.mobilityTotalCompletedStepKeys ?: emptySet()
        val exercisesForMode = ports.sessionForActiveMode(restoredSession, restoredMode).allExercises()
        // Legacy Surtido completion was one block key. The current focused
        // checklist needs every planned occurrence marked individually so resume
        // cannot reopen a mobility block that was already completed.
        val migratedMobilityCompletedExerciseIds = buildSet {
            addAll(restoredMobilityCompletedExerciseIds)
            exercisesForMode.forEach { exercise ->
                if (WorkoutStepRules.mobilityTotalStepKey(exercise.id) in restoredMobilityTotalCompletedStepKeys) {
                    exercise.mobilitySeries.forEach { mobility ->
                        repeat(mobility.sets.coerceAtLeast(1)) { mobilitySetIndex ->
                            add(WorkoutStepRules.mobilityStepKey(exercise.id, mobility.id, mobilitySetIndex))
                        }
                    }
                }
            }
        }
        val restoredMobilityTotalTimerState = resumedState?.mobilityTotalTimerState?.let { timer ->
            val legacyExercise = exercisesForMode.firstOrNull { exercise ->
                WorkoutStepRules.mobilityTotalStepKey(exercise.id) == timer.stepKey
            }
            legacyExercise?.let {
                timer.copy(stepKey = WorkoutStepRules.mobilityGlobalTimerKey(it.id))
            } ?: timer
        }
        val restoredCardioTimerState = resumedState?.cardioTimerState
        val restoredPreparationReports = resumedState?.preparationReports ?: emptyMap()
        val hydratedProfiles = ports.hydrateContextProfiles(
            exercises = exercisesForMode,
            resumedState = resumedState,
        )
        val restoredActiveProfiles = hydratedProfiles.second.toMutableMap()
        val restoredTags = (resumedState?.exerciseTags ?: emptyMap()).toMutableMap()
        val restoredActiveSubTags = resumedState?.activeSubTags?.toMutableMap() ?: mutableMapOf()
        val restoredActiveSubTagsBySetKey = (resumedState?.activeSubTagsBySetKey ?: emptyMap()).toMutableMap()
        exercisesForMode.forEach { exercise ->
            exercise.sets.forEachIndexed { setIndex, plannedSet ->
                val baseKey = "${exercise.id}_$setIndex"
                val seeded = restoredCompletedSets[baseKey]?.subTagIds?.takeIf { it.isNotEmpty() } ?: plannedSet.subTagIds
                if (seeded.isNotEmpty() && !restoredActiveSubTagsBySetKey.containsKey(baseKey)) {
                    restoredActiveSubTagsBySetKey[baseKey] = seeded
                }
                if (exercise.isEffectivelyUnilateral()) {
                    listOf("L", "R").forEach { side ->
                        val sideKey = "${baseKey}_$side"
                        val sideSeeded = restoredCompletedSets[sideKey]?.subTagIds?.takeIf { it.isNotEmpty() } ?: plannedSet.subTagIds
                        if (sideSeeded.isNotEmpty() && !restoredActiveSubTagsBySetKey.containsKey(sideKey)) {
                            restoredActiveSubTagsBySetKey[sideKey] = sideSeeded
                        }
                    }
                }
            }
        }
        val restoredUserCreatedTags = resumedState?.userCreatedTags?.toMutableMap() ?: mutableMapOf()

        exercisesForMode.forEach { exercise ->
            val exKey = ports.canonicalExerciseKey(exercise)
            val merged = ports.mergeDurableTags(exKey, restoredUserCreatedTags[exKey].orEmpty(), hydratedProfiles.first)
            restoredUserCreatedTags[exKey] = merged
        }

        val restoredActiveTags = mutableMapOf<String, List<String>>()
        if (resumedState != null) {
            val rawActive = resumedState.activeTags
            if (rawActive.isNotEmpty()) {
                rawActive.forEach { (exId, tokens) ->
                    val resolved = tokens.mapNotNull { token -> resolveStoredTagId(exId, token, restoredUserCreatedTags, exercisesForMode) }
                    if (resolved.isNotEmpty()) restoredActiveTags[exId] = listOf(resolved.first())
                }
            } else {
                restoredTags.forEach { (exId, tagName) ->
                    resolveStoredTagId(exId, tagName, restoredUserCreatedTags, exercisesForMode)?.let { id ->
                        restoredActiveTags[exId] = listOf(id)
                    }
                }
            }
        }

        if (resumedState == null) {
            val sortedHistoryLogs = repository.history.value
                .sortedByDescending { com.example.kpkn.domain.time.TrainingDates.logDateMs(it) }
            for (exercise in exercisesForMode) {
                val exKey = ports.canonicalExerciseKey(exercise)
                val configId = exercise.catalogConfigurationId?.takeIf { it.isNotBlank() }
                val tags = restoredUserCreatedTags[exKey].orEmpty().toMutableList()
                val anyNonDefaultOwnsUntagged = tags.any {
                    !it.isDefault && !WorkoutTagResolver.isDefaultName(it.name) && it.ownsUntaggedHistory
                }
                val selectedPlanTag = exercise.workoutTagId?.let { id ->
                    tags.firstOrNull { it.id == id && !it.isDefault && !WorkoutTagResolver.isDefaultName(it.name) }
                        ?: tags.firstOrNull { it.id == id }
                }
                val existingDefault = tags.firstOrNull { it.isDefault || WorkoutTagResolver.isDefaultName(it.name) }
                val defaultTag = existingDefault?.let { existing ->
                    val targetOwnsUntagged = if (anyNonDefaultOwnsUntagged) false else true
                    existing.copy(isDefault = true, ownsUntaggedHistory = targetOwnsUntagged).also { updated ->
                        if (updated != existing) repository.upsertWorkoutTag(updated)
                    }
                } ?: WorkoutTagResolver.withNormalized(
                    com.example.kpkn.data.models.WorkoutTag(
                        id = java.util.UUID.randomUUID().toString(),
                        name = WorkoutTagResolver.DEFAULT_TAG_NAME,
                        exerciseKey = exKey,
                        createdAtIso = java.time.Instant.now().toString(),
                        lastUsedAtIso = java.time.Instant.now().toString(),
                        ownsUntaggedHistory = !anyNonDefaultOwnsUntagged,
                        isDefault = true,
                    ),
                ).also { created -> repository.upsertWorkoutTag(created) }
                val defaultIdx = tags.indexOfFirst { it.id == defaultTag.id }
                if (defaultIdx >= 0) tags[defaultIdx] = defaultTag else tags += defaultTag
                restoredUserCreatedTags[exKey] = tags

                fun tagFromLog(log: com.example.kpkn.data.models.WorkoutLog): WorkoutTag? {
                    val matchedEx = log.completedExercises.firstOrNull { ce ->
                        val sameConfig = configId != null && ce.catalogConfigurationId == configId
                        val sameKey = ce.resolvedCanonicalExerciseId().equals(exKey, ignoreCase = true) || ce.exerciseId == exercise.id
                        sameConfig || (configId == null && sameKey)
                    }
                    val fromSet = matchedEx?.sets?.lastOrNull { !it.skipped && !it.isWarmup && !it.tagId.isNullOrBlank() }?.tagId
                    val fromMap = matchedEx?.let { ce -> log.exerciseTagIds[ce.exerciseId] } ?: log.exerciseTagIds[exercise.id]
                    val tid = fromSet ?: fromMap ?: return null
                    return tags.firstOrNull { it.id == tid }
                }

                val historyTag = priorSessionLog?.let(::tagFromLog)
                    ?: sortedHistoryLogs.firstNotNullOfOrNull(::tagFromLog)
                val recentNonDefaultTag = tags
                    .filterNot { it.id == defaultTag.id || it.isDefault || WorkoutTagResolver.isDefaultName(it.name) }
                    .filter { it.lastUsedAtIso.isNotBlank() }
                    .maxByOrNull { it.lastUsedAtIso }
                val chosen = selectedPlanTag?.takeUnless { it.id == defaultTag.id }
                    ?: historyTag
                    ?: recentNonDefaultTag
                    ?: defaultTag
                restoredActiveTags[exercise.id] = listOf(chosen.id)
                restoredTags[exercise.id] = chosen.name
                val chosenProfile = hydratedProfiles.first.values.firstOrNull { profile ->
                    profile.exerciseKey == exKey &&
                        (profile.tagId == chosen.id || profile.tagId == chosen.name)
                }
                chosenProfile?.let { restoredActiveProfiles[exercise.id] = it.id }
            }
        } else {
            hydratedProfiles.second.forEach { (exerciseId, profileId) ->
                val profileTag = hydratedProfiles.first[profileId]?.legacyTagName() ?: return@forEach
                restoredTags.putIfAbsent(exerciseId, profileTag)
            }
        }
        // A resumed execution keeps its own selected UUID. If that execution has
        // no recoverable choice, use the planned UUID and finally its stable Default.
        exercisesForMode.filter { it.id !in restoredActiveTags }.forEach { exercise ->
            val exKey = ports.canonicalExerciseKey(exercise)
            val tags = restoredUserCreatedTags[exKey].orEmpty().toMutableList()
            val anyNonDefaultOwnsUntagged = tags.any {
                !it.isDefault && !WorkoutTagResolver.isDefaultName(it.name) && it.ownsUntaggedHistory
            }
            val existingDefault = tags.firstOrNull { it.isDefault || WorkoutTagResolver.isDefaultName(it.name) }
            val default = existingDefault
                ?.let { it.copy(isDefault = true, ownsUntaggedHistory = !anyNonDefaultOwnsUntagged) }
                ?: WorkoutTagResolver.withNormalized(
                    com.example.kpkn.data.models.WorkoutTag(
                        id = java.util.UUID.randomUUID().toString(),
                        name = WorkoutTagResolver.DEFAULT_TAG_NAME,
                        exerciseKey = exKey,
                        createdAtIso = java.time.Instant.now().toString(),
                        lastUsedAtIso = java.time.Instant.now().toString(),
                        ownsUntaggedHistory = !anyNonDefaultOwnsUntagged,
                        isDefault = true,
                    ),
                )
            val defaultIdx = tags.indexOfFirst { it.id == default.id }
            if (defaultIdx >= 0) {
                if (tags[defaultIdx] != default) repository.upsertWorkoutTag(default)
                tags[defaultIdx] = default
            } else {
                tags += default
                repository.upsertWorkoutTag(default)
            }
            restoredUserCreatedTags[exKey] = tags
            val executionTag = restoredTags[exercise.id]?.let { token ->
                tags.firstOrNull { it.id == token || WorkoutTagResolver.namesMatch(it.name, token) }
            }
            val plannedTag = exercise.workoutTagId?.let { id -> tags.firstOrNull { it.id == id } }
            val chosen = executionTag ?: plannedTag ?: default
            restoredActiveTags[exercise.id] = listOf(chosen.id)
            restoredTags[exercise.id] = chosen.name
            hydratedProfiles.first.values.firstOrNull { profile ->
                profile.exerciseKey == exKey && (profile.tagId == chosen.id || profile.tagId == chosen.name)
            }?.let { restoredActiveProfiles[exercise.id] = it.id }
        }
        val resumeProbe = WorkoutUiState(
            session = restoredSession,
            activeMode = restoredMode,
            completedSets = restoredCompletedSets,
            skippedExerciseIds = restoredSkippedExerciseIds,
            omittedSetKeys = restoredOmittedSetKeys,
            warmupCompletedExerciseIds = restoredWarmupCompletedExerciseIds,
            mobilityCompletedExerciseIds = migratedMobilityCompletedExerciseIds,
            mobilityTotalCompletedStepKeys = restoredMobilityTotalCompletedStepKeys,
        )
        val modeSession = ports.sessionForActiveMode(restoredSession, restoredMode)
        val visibleForResume = modeSession.liveRoadmapExercises().filterNot { it.id in restoredSkippedExerciseIds }
        val resumeSteps = WorkoutStepRules.buildSteps(
            session = modeSession,
            visibleExercises = visibleForResume,
            omittedSetKeys = restoredOmittedSetKeys,
        )
        val amrapResultResumeStep = resumedState?.let { snapshot ->
            resumeSteps.firstOrNull { step ->
                val index = step.setIndex ?: return@firstOrNull false
                val selected = step.stepKey == snapshot.activeStepKey ||
                    (snapshot.activeStepKey == null && step.exerciseId == snapshot.activeExerciseId &&
                        exercisesForMode.firstOrNull { it.id == step.exerciseId }?.sets?.getOrNull(index)?.id == snapshot.activeSetId)
                selected && restoredCompletedSets[workoutSetKey(step.exerciseId, index, step.side)]
                    ?.performedPurpose()?.isAmrap == true
            }
        }
        val restoredResumeStep = resumedState?.let {
            preferredProtectedCardioResumeStep(
                timer = restoredCardioTimerState,
                exercises = visibleForResume,
                completedSets = restoredCompletedSets,
                availableSteps = resumeSteps,
            ) ?: amrapResultResumeStep
                ?: it.restModalState?.let { _ -> resumeSteps.firstOrNull { step -> step.stepKey == it.activeStepKey } }
                ?: ports.firstIncompleteStep(resumeProbe)
        }
        val restoredExerciseIdx = restoredResumeStep
            ?.let { step -> visibleForResume.indexOfFirst { it.id == step.exerciseId }.takeIf { it >= 0 } }
            ?: 0
        val restoredSetIdx = restoredResumeStep?.setIndex?.coerceAtLeast(0) ?: 0
        val restoredStartTime = resumedState?.startTime ?: System.currentTimeMillis()
        val settings = repository.settings.value
        val featureFlags = settings.workoutFeatureFlags
        val headerWidgets = settings.workoutV2HeaderWidgetsBySession[ports.workoutWidgetsSessionKey()]
            ?: WorkoutHeaderWidgets()
        val restoredEditingState = resumedState?.editingSetKey?.let { key ->
            ports.parseWorkoutSetKey(key, exercisesForMode)?.let { parsed ->
                ports.buildEditingStateForPosition(
                    completedSets = restoredCompletedSets,
                    exercise = exercisesForMode.firstOrNull { it.id == parsed.exerciseId },
                    setIdx = parsed.setIdx,
                    preferredSide = parsed.side,
                )
            }
        }

        val restoredRestState = resumedState?.restModalState
        val restoredSuggestions = buildMap<String, WorkoutLoadSuggestionUi> {
            val reasons = resumedState?.loadSuggestionReasons ?: emptyMap()
            resumedState?.dynamicWeights?.forEach { (key, weight) ->
                put(
                    key,
                    WorkoutLoadSuggestionUi(
                        suggestedWeight = weight,
                        originalWeight = weight,
                        reason = reasons[key] ?: "Sugerencia restaurada",
                    ),
                )
            }
        }

        updateState {
            it.copy(
                session = restoredSession,
                loadSuggestions = restoredSuggestions,
                activeMode = restoredMode,
                weekId = resolvedWeekId,
                macroIndex = foundMacroIdx,
                mesoIndex = foundMesoIdx,
                currentExerciseIdx = restoredExerciseIdx,
                currentSetIdx = restoredSetIdx,
                activeStepKey = restoredResumeStep?.stepKey,
                completedSets = restoredCompletedSets,
                skippedExerciseIds = restoredSkippedExerciseIds,
                omittedSetKeys = restoredOmittedSetKeys,
                warmupCompletedExerciseIds = restoredWarmupCompletedExerciseIds,
                mobilityCompletedExerciseIds = migratedMobilityCompletedExerciseIds,
                mobilityTotalCompletedStepKeys = restoredMobilityTotalCompletedStepKeys,
                mobilityTotalTimerState = restoredMobilityTotalTimerState,
                cardioTimerState = restoredCardioTimerState,
                preparationReports = restoredPreparationReports,
                exerciseTags = restoredTags,
                activeTagsByExercise = restoredActiveTags,
                activeSubTagsByExercise = restoredActiveSubTags,
                activeSubTagsBySetKey = restoredActiveSubTagsBySetKey,
                userCreatedTags = restoredUserCreatedTags,
                startTimeMs = restoredStartTime,
                featureFlags = featureFlags,
                contextualPerformanceCache = repository.contextPerformance.value,
                globalPerformanceCache = repository.globalPerformance.value,
                contextProfilesV3 = hydratedProfiles.first,
                activeContextProfileByExerciseId = restoredActiveProfiles,
                headerWidgets = headerWidgets,
                readinessNeuralOverride = resumedState?.readinessNeuralOverride,
                readinessMuscularOverride = resumedState?.readinessMuscularOverride,
                readinessSpinalOverride = resumedState?.readinessSpinalOverride,
                readinessMuscleOverrides = resumedState?.readinessMuscleOverrides ?: emptyMap(),
                automaticReadinessPending = resumedState?.automaticReadinessPending ?: false,
                setDrafts = resumedState?.setDrafts ?: emptyMap(),
                manualLoadOverrides = resumedState?.manualLoadOverrides ?: emptyMap(),
                calibrationDecisions = resumedState?.calibrationDecisions.orEmpty(),
                acceptedCalibrationReferences = acceptedCalibrations,
                isRestMinimized = amrapResultResumeStep != null,
                restModalState = restoredRestState,
                editingState = restoredEditingState,
                persistedLoadModeBySet = resumedState?.persistedLoadModeBySet ?: emptyMap(),
                persistedLoadModeByExercise = resumedState?.persistedLoadModeByExercise?.takeIf { it.isNotEmpty() }
                    ?: buildMap {
                        for ((id, profile) in hydratedProfiles.first) {
                            val lm = profile.loadMode ?: continue
                            val exKey = workoutExerciseContextKey(profile.exerciseKey, profile.tagId)
                            put(exKey, lm)
                        }
                    },
                customTargetDurationMinutes = resumedState?.customTargetDurationMinutes,
                targetDurationMinutes = resolveEffectiveSessionTargetMinutes(
                    customTargetDurationMinutes = resumedState?.customTargetDurationMinutes,
                    targetDurationMinutes = null,
                    sessionTargetDurationMinutes = restoredSession.targetDurationMinutes,
                ),
                pacingAlertMode = PacingAlertMode.fromStored(resumedState?.pacingAlertMode),
                localBudgetStartedAtMs = resumedState?.localBudgetStartedAtMs.orEmpty(),
                exerciseNotes = resumedState?.exerciseNotes?.takeIf { it.isNotEmpty() }
                    ?: priorSessionLog?.exerciseNotes.orEmpty(),
                exercisePhotos = resumedState?.exercisePhotos.orEmpty(),
                sessionMilestones = resumedState?.sessionMilestones.orEmpty(),
                pendingStructuralChanges = resumedState?.pendingStructuralChanges.orEmpty(),
                sessionNotes = resumedState?.sessionNotes.orEmpty(),
                recordedSportId = resumedState?.recordedSportId,
                sessionSavedNotes = resumedState?.sessionSavedNotes ?: priorSessionLog?.sessionSavedNotes.orEmpty(),
                plannedSessionBaseline = resumedState?.plannedSessionBaseline
                    ?: ports.sessionForActiveMode(
                        session.normalizeMobilityCompatibility()
                            .let(ports::normalizeSupersetsForWorkout)
                            .let(ports::sanitizeSessionLoadModes),
                        restoredMode,
                    ),
                sessionPhotos = resumedState?.sessionPhotos.orEmpty(),
                sessionChecklist = resumedState?.sessionChecklist ?: priorSessionLog?.sessionChecklist.orEmpty(),
                voiceTimedSet = resumedState?.voiceTimedSet?.copy(isRunning = false),
                voiceExerciseQueue = resumedState?.voiceExerciseQueue.orEmpty(),
                voicePendingFeedbackExerciseIds = resumedState?.voicePendingFeedbackExerciseIds.orEmpty(),
                postExerciseFeedbackByExerciseId = resumedState?.postExerciseFeedbackByExerciseId.orEmpty(),
                planDeviations = resumedState?.planDeviations.orEmpty(),
                showFinishSheet = resumedState?.showFinishSheet == true,
                finishResumeSnapshot = resumedState?.finishResumeSnapshot,
                godModeUndoStack = resumedState?.godModeUndoStack.orEmpty(),
                pendingVolumeAdvances = resumedState?.pendingVolumeAdvances.orEmpty(),
                showVolumeAdvanceModal = resumedState?.showVolumeAdvanceModal == true,
                volumeAdvanceHandled = resumedState?.volumeAdvanceHandled == true,
                archivedCompletedExercises = resumedState?.archivedCompletedExercises.orEmpty(),
                mediaSetBindings = resumedState?.mediaSetBindings.orEmpty(),
                legacyMediaInvalidatedExerciseIds = resumedState?.legacyMediaInvalidatedExerciseIds.orEmpty(),
                variantProgress = resumedState?.variantProgress.orEmpty(),
                logAlreadyWrittenId = resumedState?.logAlreadyWrittenId,
                sessionMissingFromProgram = sessionMissingFromProgram,
                livePlanContext = buildLivePlanContext(program, foundWeekId, foundBlock),
            )
        }

        restoredRestState?.let { saved ->
            val capability = ports.restAlertCapability(soundsEnabled = settings.soundsEnabled)
            updateState { it.copy(restModalState = saved.copy(
                notificationsEnabled = capability.notificationsEnabled,
                exactAlarmGranted = capability.exactAlarmGranted,
                soundReady = capability.soundReady,
            )) }
        }
        // Starting the timer restores its default expanded state; V7 keeps the selected result visible.
        if (amrapResultResumeStep != null) updateState { it.copy(isRestMinimized = true) }

        ports.refreshLoadSuggestions(getState())
        updateState { state ->
            if (!state.activeStepKey.isNullOrBlank()) {
                state
            } else {
                state.copy(activeStepKey = ports.nextIncompleteStepAfter(state, includeCurrent = true)?.stepKey)
            }
        }
        val hydrated = getState()
        when {
            hydrated.showVolumeAdvanceModal && hydrated.pendingVolumeAdvances.isNotEmpty() -> Unit
            hydrated.showFinishSheet || hydrated.finishResumeSnapshot != null -> {
                ports.openFinishSheet()
            }
            resumedState != null &&
                hydrated.logAlreadyWrittenId.isNullOrBlank() &&
                restoredRestState == null &&
                ports.firstIncompleteStep(hydrated) == null -> {
                ports.openFinishSheet()
            }
        }

        var persistBlocked = false
        if (resumedState == null) {
            val initialExercise = exercisesForMode.firstOrNull()
            val startResult = repository.startWorkout(
                OngoingWorkoutState(
                    programId = programId,
                    session = restoredSession.normalizedIdentityFields()
                        .let(::reconcileHydratedSessionNames),
                    startTime = restoredStartTime,
                    activeExerciseId = initialExercise?.id,
                    activeSetId = initialExercise?.sets?.firstOrNull()?.id,
                    activeSetIndex = 0,
                    activeExerciseIndex = 0,
                    activeStepKey = getState().activeStepKey,
                    macroIndex = foundMacroIdx,
                    mesoIndex = foundMesoIdx,
                    weekId = resolvedWeekId,
                    activeMode = restoredMode,
                    exerciseTags = restoredTags,
                    activeTags = restoredActiveTags,
                    activeSubTags = restoredActiveSubTags,
                    activeSubTagsBySetKey = restoredActiveSubTagsBySetKey,
                    userCreatedTags = restoredUserCreatedTags,
                    contextProfilesV3 = hydratedProfiles.first,
                    activeContextProfileByExerciseId = restoredActiveProfiles,
                    skippedExerciseIds = restoredSkippedExerciseIds,
                    omittedSetKeys = restoredOmittedSetKeys,
                    plannedSessionBaseline = getState().plannedSessionBaseline,
                    warmupCompletedExerciseIds = restoredWarmupCompletedExerciseIds,
                    mobilityCompletedExerciseIds = restoredMobilityCompletedExerciseIds,
                    mobilityTotalCompletedStepKeys = restoredMobilityTotalCompletedStepKeys,
                    mobilityTotalTimerState = restoredMobilityTotalTimerState,
                    preparationReports = restoredPreparationReports,
                    readinessNeuralOverride = resumedState?.readinessNeuralOverride,
                    readinessMuscularOverride = resumedState?.readinessMuscularOverride,
                    readinessSpinalOverride = resumedState?.readinessSpinalOverride,
                    readinessMuscleOverrides = resumedState?.readinessMuscleOverrides ?: emptyMap(),
                    automaticReadinessPending = true,
                    dynamicWeights = getState().loadSuggestions.mapValues { entry -> entry.value.suggestedWeight },
                    loadSuggestionReasons = getState().loadSuggestions.mapValues { entry -> entry.value.reason },
                    setDrafts = getState().setDrafts,
                    manualLoadOverrides = getState().manualLoadOverrides,
                    editingSetKey = getState().editingState?.setKey,
                    restModalState = getState().restModalState,
                    sessionNotes = getState().sessionNotes,
                    recordedSportId = getState().recordedSportId,
                    sessionSavedNotes = getState().sessionSavedNotes,
                    sessionChecklist = getState().sessionChecklist,
                )
            )
            when (startResult) {
                StartWorkoutResult.Started -> {
                    updateState { it.copy(automaticReadinessPending = true) }
                    claimOngoing(checkNotNull(repository.ongoingWorkout.value))
                }
                is StartWorkoutResult.Conflict -> {
                    persistBlocked = true
                    updateState { it.copy(pendingOngoingConflict = startResult.existing) }
                }
                StartWorkoutResult.Corrupt -> {
                    persistBlocked = true
                    updateState { it.copy(pendingOngoingCorrupt = true) }
                }
                is StartWorkoutResult.Failed, StartWorkoutResult.NotFound -> {
                    persistBlocked = true
                    updateState { it.copy(startPersistenceError = "No se pudo iniciar el entreno. Reintenta.") }
                }
            }
        }
        if (!persistBlocked) {
            ports.bindActiveWorkoutHolder()
        }
        val lastLog = repository.history.value.firstOrNull { it.programId == programId && it.id != sessionId }
        // Solo molestias marcadas como aún presentes (no resueltas) en la sesión pasada.
        val lastDiscomforts = lastLog?.stillPresentDiscomfortIds
            ?.filter { it != "none" }
            ?.distinct()
            .orEmpty()
        if (lastDiscomforts.isNotEmpty()) {
            updateState { it.copy(previousSessionDiscomforts = lastDiscomforts) }
        }
        val targetMinutes = resolveEffectiveSessionTargetMinutes(
            customTargetDurationMinutes = getState().customTargetDurationMinutes,
            targetDurationMinutes = getState().targetDurationMinutes,
            sessionTargetDurationMinutes = restoredSession.targetDurationMinutes,
        )
        if (!persistBlocked && targetMinutes != null) {
            val elapsedSeconds = ((System.currentTimeMillis() - restoredStartTime) / 1000L).coerceAtLeast(0)
            val remainingSeconds = ((targetMinutes * 60) - elapsedSeconds).toInt()
            ports.startSessionTimer(remainingSeconds)
        }
        return true
    }

    private fun resolveWorkoutWeekId(
        program: Program,
        templateOrInstanceWeekId: String,
        active: ActiveProgramState?,
    ): String {
        if (templateOrInstanceWeekId.isBlank()) return templateOrInstanceWeekId
        if (!(program.isSimpleProgram && program.simpleProgramKind == SimpleProgramKind.CYCLIC)) {
            return templateOrInstanceWeekId
        }
        val cycle = program.runState?.cycleNumber
            ?: active?.currentCycleNumber
            ?: program.loopState?.currentCycle?.coerceAtLeast(1)
            ?: 1
        val templateWeekId = ProgramProgressEngine.templateWeekIdFromInstance(templateOrInstanceWeekId)
            ?: templateOrInstanceWeekId
        val activeInstance = active?.currentWeekInstanceId
        if (activeInstance != null &&
            ProgramProgressEngine.templateWeekIdFromInstance(activeInstance) == templateWeekId
        ) {
            return activeInstance
        }
        return ProgramProgressEngine.instanceIdFor(cycle, templateWeekId)
    }

    private fun reconcileHydratedSessionNames(session: Session): Session {
        // D6 del plan 2026-09-16: las sesiones históricas se auto-reparan al
        // cargar. Sin índice runtime (cold-start) se devuelve intacta.
        if (!com.example.kpkn.data.exercises.isExerciseCatalogV2RuntimeReady()) return session
        return SessionCatalogNameReconciler.reconcileSession(
            session,
            com.example.kpkn.data.exercises.catalogConfigurationDisplayNameIndex(),
        )
    }

    private fun resolveStoredTagId(
        exerciseId: String,
        token: String?,
        tagsByKey: Map<String, List<WorkoutTag>>,
        exercises: List<Exercise>,
    ): String? {
        if (token.isNullOrBlank()) return null
        val exercise = exercises.firstOrNull { it.id == exerciseId } ?: return null
        val exKey = ports.canonicalExerciseKey(exercise)
        val tags = tagsByKey[exKey].orEmpty()
        return WorkoutTagResolver.resolveTag(token, tags)?.id
    }
}

internal fun snapshotMatchesLiveSession(
    snapshot: OngoingWorkoutState?,
    programId: String,
    sessionId: String,
): OngoingWorkoutState? = snapshot?.takeIf { it.programId == programId && it.session.id == sessionId }

internal fun resolveHydrationSession(
    foundInProgram: Session?,
    snapshot: OngoingWorkoutState?,
    programId: String,
    sessionId: String,
): Pair<Session, Boolean>? {
    val matching = snapshotMatchesLiveSession(snapshot, programId, sessionId)
    if (foundInProgram != null) return foundInProgram to false
    val snapSession = matching?.session ?: return null
    return snapSession to true
}

internal fun buildLivePlanContext(
    program: Program,
    weekId: String,
    foundBlock: Block? = null,
): LivePlanContext {
    val block = foundBlock ?: program.macrocycles
        .asSequence()
        .flatMap { it.blocks.asSequence() }
        .firstOrNull { candidate ->
            candidate.mesocycles.any { meso -> meso.weeks.any { it.id == weekId } }
        }
    val weeks = block?.mesocycles.orEmpty().flatMap { it.weeks }
    val weekIndex = weeks.indexOfFirst { it.id == weekId }.takeIf { it >= 0 }
    val protocolName = program.sourceProtocolId
        ?.let { id -> com.example.kpkn.data.protocols.PROTOCOL_LIBRARY.firstOrNull { it.id == id }?.name }
        ?: program.structureTemplateId
            ?.let { id -> com.example.kpkn.data.protocols.PROTOCOL_LIBRARY.firstOrNull { it.id == id }?.name }
    return LivePlanContext(
        sourceProtocolId = program.sourceProtocolId,
        sourceProtocolName = protocolName,
        mode = program.mode,
        trainingPhase = program.trainingPhase,
        goals = program.goals,
        autoregulationMode = program.autoregulationMode,
        blockGoal = block?.goal,
        blockProgressionScheme = block?.progressionScheme,
        blockName = block?.name,
        weekIndexInBlock = weekIndex?.plus(1),
        weeksInBlock = weeks.size.takeIf { it > 0 },
        progression = program.sourceRecipe?.progression,
        autoregulationHooks = program.sourceRecipe?.autoregulationHooks.orEmpty(),
        progressionContext = program.sourceRecipe?.let { recipe ->
            RelatorProgressionContext(
                recipe = recipe,
                sourceProtocolId = program.sourceProtocolId,
                profile = program.powerliftingProfile,
                // The run stores no verified frozen-cycle streak or GZCLP close evidence.
                frozenCyclesBefore = null,
                tierCheck = null,
            )
        },
    )
}
