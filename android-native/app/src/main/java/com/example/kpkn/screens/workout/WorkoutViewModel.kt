package com.example.kpkn.screens.workout

import com.example.kpkn.domain.performance.StrengthModel
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.kpkn.data.exercises.catalogExerciseIndex
import com.example.kpkn.data.exercises.sharedLoadConfigurationId
import com.example.kpkn.data.voice.VoiceState
import com.example.kpkn.data.models.*
import com.example.kpkn.data.diagnostics.KpknDiagnosticLogger
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.data.repository.WorkoutVoiceHistoryRepository
import com.example.kpkn.data.repository.SharedExerciseLoadReferenceRepository
import com.example.kpkn.data.repository.withConfirmedExerciseReferences
import com.example.kpkn.data.repository.rematerializeExerciseReferences
import com.example.kpkn.domain.training.ExerciseTrainingMax
import com.example.kpkn.data.protocols.PlanLoadReferenceKind
import com.example.kpkn.data.repository.StartWorkoutResult
import com.example.kpkn.domain.discomfort.DiscomfortHistory
import com.example.kpkn.domain.discomfort.DiscomfortSession
import com.example.kpkn.domain.calculations.calculateSuggestedLoad
import com.example.kpkn.domain.calculations.resolveReferenceCapacity
import com.example.kpkn.domain.cardio.CardioIntervalEngine
import com.example.kpkn.domain.cardio.CardioTimerEngine
import com.example.kpkn.domain.cardio.CardioCueRules
import com.example.kpkn.domain.cardio.withSystemOutputPreferences
import com.example.kpkn.domain.cardio.cueFlags
import com.example.kpkn.domain.exercises.normalizedIdentityFields
import com.example.kpkn.domain.exercises.replacedWithCatalogExercise
import com.example.kpkn.screens.sessioneditor.CatalogSelectionDraftBridge
import com.example.kpkn.screens.sessioneditor.CatalogSupersetConfig
import com.example.kpkn.screens.sessioneditor.SessionEditorMoveEngine
import com.example.kpkn.screens.sessioneditor.SessionEditorMoveRequest
import com.example.kpkn.screens.technique.analysis.ReviewedAnalysisDelivery
import com.example.kpkn.domain.exercises.resolvedCanonicalExerciseId
import com.example.kpkn.domain.exercises.ExerciseNicknameResolver
import com.example.kpkn.domain.training.VolumeCalculator
import com.example.kpkn.domain.training.ProgramCalendarEngine
import com.example.kpkn.domain.training.PlanMaterializer
import com.example.kpkn.domain.training.canonicalEquipmentKind
import com.example.kpkn.domain.training.machineRangeForExercise
import com.example.kpkn.domain.workout.LiveSessionReorder
import com.example.kpkn.domain.workout.LiveSetHistoryResolver
import com.example.kpkn.domain.workout.LoadSuggestionEngine
import com.example.kpkn.domain.workout.TagProgressionAnalyzer
import com.example.kpkn.domain.workout.WarmupCalibrationEngine
import com.example.kpkn.domain.workout.warmupTargetLoadKg
import com.example.kpkn.domain.workout.WarmupCalibrationResult
import com.example.kpkn.domain.workout.WarmupEffort
import com.example.kpkn.domain.workout.WarmupEffortReport
import com.example.kpkn.domain.workout.WorkoutStructuralEditor
import com.example.kpkn.domain.workout.SupersetRules
import com.example.kpkn.domain.workout.VoiceHistoryEntry
import com.example.kpkn.domain.workout.VoiceHistoryStatus
import com.example.kpkn.domain.workout.VoiceHistoryValues
import com.example.kpkn.domain.workout.ScheduledTechniqueDefaults
import com.example.kpkn.domain.workout.ScheduledTechniqueKind
import com.example.kpkn.domain.workout.expectedSidesForSet
import com.example.kpkn.domain.workout.isInlineEditorScheduledTechnique
import com.example.kpkn.domain.workout.isSetDone
import com.example.kpkn.domain.workout.isSetDoneWithSides
import com.example.kpkn.domain.workout.isVolumeReplacedTechnique
import com.example.kpkn.domain.workout.scheduledTechniquePlan
import com.example.kpkn.domain.sessionassistant.SeriesTechnique
import com.example.kpkn.domain.sessionassistant.UltraFastEngine
import com.example.kpkn.domain.sessionassistant.UltraFastPlanner
import com.example.kpkn.domain.sessionassistant.ShortenGoal
import com.example.kpkn.domain.sessionassistant.applyMarkedSeriesTechnique
import com.example.kpkn.domain.sessionassistant.withSeriesTechniqueRange
import com.example.kpkn.domain.sessionassistant.withTechnique
import com.example.kpkn.domain.sessionassistant.transformExercisesFlat
import com.example.kpkn.services.workout.WorkoutPacingNotificationManager
import com.example.kpkn.domain.workout.WorkoutContextRecurrenceEngine
import com.example.kpkn.domain.workout.WorkoutPerformanceHomologationEngine
import com.example.kpkn.domain.workout.WorkoutTagResolver
import com.example.kpkn.services.workout.ActiveWorkoutHolder
import com.example.kpkn.services.cardio.CardioGpsForegroundService
import com.example.kpkn.services.cardio.CardioGpsState
import com.example.kpkn.services.cardio.CardioGpsStatus
import com.example.kpkn.services.cardio.CardioGpsTracker
import com.example.kpkn.services.cardio.CardioGpsMilestoneNotifier
import com.example.kpkn.services.cardio.CardioHealthProviderFactory
import com.example.kpkn.services.cardio.CardioCuePlayer
import com.example.kpkn.services.workout.TimerAction
import com.example.kpkn.services.workout.WorkoutRestAlertManager
import com.example.kpkn.services.workout.WorkoutVoiceController
import com.example.kpkn.services.workout.WorkoutVoiceDiagnosticLogger
import com.example.kpkn.services.workout.WorkoutTtsManager
import com.example.kpkn.services.workout.VoiceSessionCommand
import com.example.kpkn.services.workout.VoiceSessionState
import com.example.kpkn.services.workout.VoiceSetEditPatch
import com.example.kpkn.services.workout.VoicePipelineStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import com.example.kpkn.domain.relator.RelatorLongTermMemory
import com.example.kpkn.domain.relator.RelatorMoment
import com.example.kpkn.domain.relator.RelatorMomentClock
import com.example.kpkn.domain.relator.RelatorMomentInput
import com.example.kpkn.domain.relator.RelatorSelectorState
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt


internal class WorkoutRecordingGate(private val canAcquire: () -> Boolean = { true }) {
    private val activeKey = MutableStateFlow<String?>(null)

    fun tryStart(key: String): Boolean = canAcquire() && activeKey.compareAndSet(null, key)

    fun finish(key: String) {
        activeKey.compareAndSet(key, null)
    }

    fun isBusy(): Boolean = activeKey.value != null

    /** Waits for the in-flight recorder to release the gate, without polling. */
    suspend fun awaitIdle(timeoutMs: Long = 10_000L): Boolean {
        if (!isBusy()) return true
        return withTimeoutOrNull(timeoutMs) {
            activeKey.first { it == null }
            true
        } ?: false
    }
}

internal fun canStartWorkoutRecording(state: WorkoutUiState): Boolean =
    state.logAlreadyWrittenId.isNullOrBlank() && state.calibrationActionId == null && !state.isFinishingWorkout && !state.isComplete && !state.isStartingWorkout && !state.isCancellingWorkout && !state.wasCancelled && state.startPersistenceError == null && state.pendingOngoingConflict == null && !state.pendingOngoingCorrupt

internal fun canRunWorkoutTimers(state: WorkoutUiState): Boolean =
    state.logAlreadyWrittenId.isNullOrBlank() && !state.isCancellingWorkout && !state.wasCancelled && !state.isComplete && !state.isFinishingWorkout &&
        state.startPersistenceError == null && state.pendingOngoingConflict == null && !state.pendingOngoingCorrupt

internal suspend fun awaitWorkoutStartupIdle(state: StateFlow<WorkoutUiState>, timeoutMs: Long = 10_000L): Boolean =
    withTimeoutOrNull(timeoutMs) { state.first { !it.isStartingWorkout }; true } == true

class WorkoutViewModel(
    private val appContext: Context,
    private val programId: String,
    private val sessionId: String,
    private val restAlertManager: WorkoutRestAlertManager,
) : ViewModel() {

    private val repository = ProgramRepository.getInstance()
    private val sharedLoadReferences = SharedExerciseLoadReferenceRepository.getInstance(appContext)
    private var ongoingWriterToken = Any()
    private var ongoingWriterGeneration = 0L
    @Volatile private var ongoingWriterReady = false
    private var deferredOnComplete: (() -> Unit)? = null
    private var volumeAdvanceDecisionJob: Job? = null
    private var pendingVoiceDiagnosticOnComplete: (() -> Unit)? = null
    private var mobilityTotalTimerJob: Job? = null
    private var cardioTimerJob: Job? = null
    private var cardioInfoTickerJob: Job? = null
    private var cardioStartCountdownJob: Job? = null
    private var cardioStartRequestId = 0L
    /** Includes the current catalog/custom overlay; aliases are not added after cutover. */
    private val exerciseIndex: Map<String, ExerciseMuscleInfo>
        get() {
            val base = catalogExerciseIndex()
            val aliases = com.example.kpkn.data.exercises.catalogSearchRedirects().mapNotNull { (alias, canonical) ->
                base[canonical.lowercase()]?.let { alias.lowercase() to it }
            }.toMap()
            return base + aliases
        }
    private val voiceRecognizer = WorkoutVoiceRecognizer(appContext.applicationContext)
    private val sessionTtsManager = WorkoutTtsManager(appContext.applicationContext)
    private val voiceController = WorkoutVoiceController(
        context = appContext.applicationContext,
        sharedTtsManager = sessionTtsManager,
    )
    private val performanceRangeStore = PerformanceRangeStore(appContext)
    private val pacingPreferenceWrites = kotlinx.coroutines.sync.Mutex()
    private val pacingPreferenceGeneration = java.util.concurrent.atomic.AtomicLong()
    private val pacingNotifications = WorkoutPacingNotificationManager(appContext)
    private val cardioGpsMilestoneNotifier = CardioGpsMilestoneNotifier(appContext)
    private val cardioHealthProvider = CardioHealthProviderFactory.create(appContext)
    private val cardioCuePlayer = CardioCuePlayer(appContext)

    private val _uiState = MutableStateFlow(
        WorkoutUiState(
            programId = programId,
            preferredInputDockMode = com.example.kpkn.domain.workout.LiveInputDockEngine.parseLiveInputDockMode(
                repository.settings.value.preferredLiveInputDockMode,
            ),
        ),
    )
    val uiState: StateFlow<WorkoutUiState> = _uiState.asStateFlow()
    // Solo memoria: conserva la intención al recrear la composición, sin abrir un chooser tras muerte de proceso.
    internal var pendingFinishStoryShare: Pair<WorkoutStoryData, WorkoutStoryOptions>? = null
    private val latestBodyObservations = MutableStateFlow<List<com.example.kpkn.data.models.BodyObservation>>(emptyList())
    val settings: StateFlow<Settings> = repository.settings
    private val _cardioStartCountdown = MutableStateFlow<CardioStartCountdown?>(null)
    internal val cardioStartCountdown: StateFlow<CardioStartCountdown?> = _cardioStartCountdown.asStateFlow()

    private fun updateUiState(transform: (WorkoutUiState) -> WorkoutUiState) {
        _uiState.update { previous ->
            val next = transform(previous)
            if (next == previous) previous else next.copy(persistenceRevision = previous.persistenceRevision + 1)
        }
    }

    private fun canMutateLivePlan(): Boolean {
        val allowed = canStartWorkoutRecording(_uiState.value) && !recordingGate.isBusy()
        if (!allowed) showWorkoutToast("Espera a que termine el guardado actual.")
        return allowed
    }

    private fun prepareRecordedPerformance(state: WorkoutUiState): WorkoutUiState =
        rebuildRecordedPerformance(state, repository::getContextPerformanceState, repository::getGlobalPerformanceState)

    private val _liveMutationResult = MutableStateFlow<WorkoutMutationResult?>(null)
    val liveMutationResult: StateFlow<WorkoutMutationResult?> = _liveMutationResult.asStateFlow()

    private var lastLiveMutation: kotlinx.coroutines.Deferred<WorkoutMutationResult>? = null

    /**
     * Espera a que el cambio estructural en curso quede publicado. La UI no debe asumir que una
     * mutación ya se aplicó hasta que Room confirma; las pruebas y los comandos encadenados
     * esperan aquí. Devuelve null si no hay mutación o si no termina a tiempo.
     */
    internal suspend fun awaitPendingLiveMutation(timeoutMs: Long = 10_000L): WorkoutMutationResult? =
        withTimeoutOrNull(timeoutMs) {
            val result = lastLiveMutation?.await()
            structuralPersistence.awaitPendingPersistence()
            result
        }

    internal suspend fun awaitPendingStructuralPersistence(timeoutMs: Long = 10_000L) {
        withTimeoutOrNull(timeoutMs) { structuralPersistence.awaitPendingPersistence() }
    }

    private fun commitLiveMutation(base: WorkoutUiState, proposed: WorkoutUiState, afterCommit: () -> Unit = {}): kotlinx.coroutines.Deferred<WorkoutMutationResult> {
        val completion = kotlinx.coroutines.CompletableDeferred<WorkoutMutationResult>()
        lastLiveMutation = completion
        val key = "live-plan:" + base.persistenceRevision
        if (!canStartWorkoutRecording(_uiState.value) || !recordingGate.tryStart(key)) {
            _liveMutationResult.value = WorkoutMutationResult.Busy
            completion.complete(WorkoutMutationResult.Busy)
            showWorkoutToast("Espera a que termine el guardado actual.")
            return completion
        }
        updateUiState { it.copy(recordingSetKey = key) }
        viewModelScope.launch {
            var outcome: WorkoutMutationResult = WorkoutMutationResult.Rejected("La sesión cambió antes de guardar.")
            try {
                if (_uiState.value.startTimeMs == base.startTimeMs && _uiState.value.session == base.session && _uiState.value.activeMode == base.activeMode) {
                    val candidate = prepareRecordedPerformance(proposed).copy(persistenceRevision = _uiState.value.persistenceRevision + 1)
                    val publish = { updateUiState { current -> mergeCommittedLiveMutation(base, candidate, current) } }
                    val result = persistence.persistAndAwait(stateWithLiveTimers(candidate), publish)
                    if (result is WorkoutPersistResult.UiPublicationFailed) publish()
                    outcome = if (result.succeeded) WorkoutMutationResult.Confirmed else
                        WorkoutMutationResult.PersistenceFailed((result as? WorkoutPersistResult.Failed)?.cause)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                completion.cancel(cancelled); throw cancelled
            } catch (error: Exception) { outcome = WorkoutMutationResult.PersistenceFailed(error) }
            finally {
                recordingGate.finish(key)
                updateUiState { if (it.recordingSetKey == key) it.copy(recordingSetKey = null) else it }
            }
            _liveMutationResult.value = outcome
            if (outcome == WorkoutMutationResult.Confirmed) {
                persistOngoingState()
                runCatching { afterCommit() }
            } else showWorkoutToast("No se pudo guardar el cambio. Se conserva la sesión anterior; reintenta.")
            completion.complete(outcome)
        }
        return completion
    }

    private fun requestOmissions(exerciseIds: Set<String> = emptySet(), setKeys: Set<String> = emptySet()) {
        if (!canMutateLivePlan()) return
        val base = _uiState.value
        val timer = base.cardioTimerState?.takeIf(::cardioTimerProtectsSeries)
        if (timer != null) {
            val exercise = visibleExercises(base).firstOrNull { it.id == timer.exerciseId }
            val activeIndex = exercise?.sets?.indexOfFirst { it.id == timer.setId }?.takeIf { it >= 0 } ?: 0
            if (timer.exerciseId in exerciseIds || WorkoutStepRules.omittedSetKey(timer.exerciseId, activeIndex) in setKeys) {
                showWorkoutToast(CARDIO_SERIES_CHANGE_BLOCKED_NOTICE)
                return
            }
        }
        val validExercises = base.session?.let { activeExecutionSession(it, base.activeMode).allExercises() }.orEmpty().map { it.id }.toSet()
        val candidate = base.copy(skippedExerciseIds = base.skippedExerciseIds + (exerciseIds intersect validExercises),
            omittedSetKeys = expandedOmissionKeys(base, exerciseIds intersect validExercises, setKeys))
        if (candidate.skippedExerciseIds == base.skippedExerciseIds && candidate.omittedSetKeys == base.omittedSetKeys) return
        commitLiveMutation(base, candidate) {
            abortRestTimerHard()
            val latest = _uiState.value
            val next = stepNavigator.nextIncompleteStepAfter(latest, includeCurrent = true) ?: stepNavigator.firstIncompleteStep(latest)
            if (next == null) openFinishSheet() else stepNavigator.selectWorkoutStep(next.stepKey)
        }
    }

    private val hostInForeground = java.util.concurrent.atomic.AtomicBoolean(true)
    private val _relatorAssistAck = MutableStateFlow<RelatorAssistAck?>(null)
    val relatorAssistAck: StateFlow<RelatorAssistAck?> = _relatorAssistAck.asStateFlow()
    private var relatorAssistAckJob: Job? = null
    private var lastRelatorAssistKey: String = ""
    private var lastRelatorAssistAtMs: Long = 0L
    private val _relatorResolution = MutableStateFlow(
        RelatorResolution(text = null, holdPrevious = false, phaseKey = "hidden"),
    )
    internal val relatorResolution: StateFlow<RelatorResolution> = _relatorResolution.asStateFlow()
    private val _relatorLoadPopTrigger = MutableStateFlow<Long>(0L)
    val relatorLoadPopTrigger: StateFlow<Long> = _relatorLoadPopTrigger.asStateFlow()
    internal data class RelatorLoadUndo(
        val exerciseId: String,
        val setIndex: Int,
        val side: String?,
        val previousDraft: WorkoutSetDraft?,
        val exerciseIdentity: String,
    )
    private var lastRelatorLoadUndo: RelatorLoadUndo? = null
    private val _relatorWarmupDrafts = MutableStateFlow<Map<String, String>>(emptyMap())
    private val _relatorUiHook = MutableStateFlow<RelatorUiHook?>(null)
    val relatorUiHook: StateFlow<RelatorUiHook?> = _relatorUiHook.asStateFlow()
    private val relatorChangeTracker = RelatorChangeTracker()
    private var relatorSelectorState = RelatorSelectorState()
    private var relatorLongTerm = RelatorLongTermMemory.decode(repository.settings.value.relatorMemoryJson)
    private var lastRelatorText: String? = null
    // Reloj de momentos del relator (LR1g): decide cuándo habla; el mensaje solo se resuelve en ese momento.
    private val relatorMoments = RelatorMomentClock()
    private val relatorTicks = Channel<Unit>(Channel.CONFLATED)
    private var relatorWake: Job? = null
    private var relatorLastSlice: RelatorUiSlice? = null
    private var relatorSliceDirty = false
    private var relatorEditRevision = 0L
    private var relatorAssistKey: String? = null
    private val relatorMilestonesSeen = HashSet<String>()
    private var lastPersistedRelatorMemoryJson: String? = repository.settings.value.relatorMemoryJson
    val cardioGpsState: StateFlow<CardioGpsState> = CardioGpsTracker.state
    val cardioHealthState: StateFlow<com.example.kpkn.services.cardio.CardioHealthState> = cardioHealthProvider.state

    val allUserTags: StateFlow<List<String>> = combine(
        repository.history,
        repository.contextProfiles,
        _uiState.map { it.userCreatedTags }.distinctUntilChanged(),
    ) { historyList, profilesMap, userCreatedTags ->
        val tags = mutableSetOf<String>()

        // Add tags from user-created WorkoutTag names (new system)
        userCreatedTags.values.flatten().forEach { tag ->
            tag.name.takeIf { it.isNotBlank() }?.let { tags.add(it) }
            tag.subTags.forEach { sub ->
                sub.name.takeIf { it.isNotBlank() }?.let { tags.add("${tag.name}·$it") }
            }
        }

        // Legacy: tags from completed sets in history
        historyList.forEach { log ->
            log.completedExercises.forEach { ex ->
                ex.sets.forEach { set ->
                    set.tagId?.takeIf { it.isNotBlank() }?.let { tags.add(it) }
                }
            }
            log.exerciseTags.values.forEach { tag ->
                tag.takeIf { it.isNotBlank() }?.let { tags.add(it) }
            }
        }

        // Legacy: tags from context profiles
        profilesMap.values.forEach { profile ->
            workoutTagDisplayTitle(
                tagName = profile.setupLabel ?: profile.tagId,
                machineBrand = profile.machineBrand,
            ).takeIf { it.isNotBlank() }?.let { tags.add(it) }
        }

        tags.filter { it.isNotBlank() }.toList()
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Logs indexed by canonical exercise id, newest first. Avoids O(N) scans per set. */
    private val historyByExerciseDbId: StateFlow<Map<String, List<WorkoutLog>>> =
        repository.history
            .map(::buildWorkoutHistoryIndexByExerciseDbId)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val restTimer = RestTimerController(
        scope = viewModelScope,
        restAlertManager = restAlertManager,
    )
    val restTimerRemaining: StateFlow<Int> = restTimer.remaining
    val restRecovery: StateFlow<RestRecoveryStatus?> = restTimer.recovery

    /** Session countdown — kept off the god-state so 1 Hz ticks don't recompose the whole screen. */
    val sessionTimeRemainingSeconds: StateFlow<Int?> get() = pacingController.sessionTimeRemainingSeconds

    private val _cardioTimerRemaining = MutableStateFlow(0)
    val cardioTimerRemaining: StateFlow<Int> = _cardioTimerRemaining.asStateFlow()
    private val _cardioTimerElapsed = MutableStateFlow(0)
    val cardioTimerElapsed: StateFlow<Int> = _cardioTimerElapsed.asStateFlow()
    @Volatile private var cardioTickSnapshot: CardioTimerState? = null
    private val _mobilityTimerRemaining = MutableStateFlow(0)
    val mobilityTimerRemaining: StateFlow<Int> = _mobilityTimerRemaining.asStateFlow()

    private var persistence = createPersistenceController(ongoingWriterToken, ongoingWriterGeneration)

    private fun createPersistenceController(token: Any, generation: Long) = WorkoutPersistenceController(
        scope = repository.ongoingPersistenceScope,
        programId = programId,
        sessionId = sessionId,
        getState = { stateWithLiveTimers() },
        visibleExercises = ::visibleExercises,
        writeOngoing = { apply ->
            if (!ongoingWriterReady) WorkoutPersistResult.Skipped
            else repository.updateOwnedOngoingWorkoutAndFlush(token, apply)
        },
        flushPendingWrites = { repository.flushPendingWrites() },
        isAuthorizedSnapshot = { snapshot -> ongoingWriterReady &&
            snapshot.persistenceWriterGeneration == generation && repository.ownsOngoingWorkoutWriter(token) },
    )

    private val recordingGate = WorkoutRecordingGate { ongoingWriterReady && repository.ownsOngoingWorkoutWriter(ongoingWriterToken) }
    private val evaluatedContextKeysThisSession = mutableSetOf<String>()
    private var sessionStartLogged = false

    private val preparationCommitter = WorkoutPreparationCommitter(
        tryStartRecording = { key ->
            canStartWorkoutRecording(_uiState.value) && recordingGate.tryStart(key)
        },
        finishRecording = recordingGate::finish,
        getState = { _uiState.value },
        updateState = ::updateUiState,
        persistAndAwait = { snapshot, onCommitted ->
            persistence.persistAndAwait(stateWithLiveTimers(snapshot), onCommitted)
        },
        onPersistFailure = ::showWorkoutToast,
    )

    private val setRecorder = WorkoutSetRecorder(
        prepareRecordedState = ::prepareRecordedPerformance,
        tryStartRecording = { key ->
            val state = _uiState.value
            canStartWorkoutRecording(state) && recordingGate.tryStart(key)
        },
        finishRecording = recordingGate::finish,
        evaluatedContextKeys = evaluatedContextKeysThisSession,
        repository = repository,
        scope = viewModelScope,
        getState = { _uiState.value },
        updateState = { transform -> updateUiState(transform) },
        ports = object : WorkoutSetRecorder.Ports {
            override fun visibleExercises(state: WorkoutUiState) = this@WorkoutViewModel.visibleExercises(state)
            override fun activeContextProfile(exerciseId: String) = this@WorkoutViewModel.activeContextProfile(exerciseId)
            override fun inferUnitMode(exercise: Exercise, set: ExerciseSet) = this@WorkoutViewModel.inferUnitMode(exercise, set)
            override fun effectiveLoadModeForExercise(exercise: Exercise, setIdx: Int) =
                this@WorkoutViewModel.effectiveLoadModeForExercise(exercise, setIdx)
            override fun currentBodyWeight() = this@WorkoutViewModel.currentBodyWeight()
            override fun canonicalExerciseKey(exercise: Exercise) = this@WorkoutViewModel.canonicalExerciseKey(exercise)
            override fun inferPlannedTarget(set: ExerciseSet, unitMode: UnitModeV2) =
                this@WorkoutViewModel.inferPlannedTarget(set, unitMode)
            override fun inferPlannedIntensity(set: ExerciseSet) = this@WorkoutViewModel.inferPlannedIntensity(set)
            override suspend fun evaluateSetEntryV3(entry: SetEntryV2) = this@WorkoutViewModel.evaluateSetEntryV3(entry)
            override suspend fun evaluateSetEntryV3(entry: SetEntryV2, actualIntensityMode: IntensityMode?) =
                this@WorkoutViewModel.evaluateSetEntryV3(entry, actualIntensityMode)
            override fun workoutStepPositions(state: WorkoutUiState) = this@WorkoutViewModel.workoutStepPositions(state)
            override fun computeImbalanceNotice(
                exercise: Exercise,
                setIdx: Int,
                completedSets: Map<String, CompletedSet>,
            ) = this@WorkoutViewModel.computeImbalanceNotice(exercise, setIdx, completedSets)
            override fun clearDraftForSet(exerciseId: String, setIdx: Int, side: String?) =
                this@WorkoutViewModel.clearDraftForSet(exerciseId, setIdx, side)
            override fun persistLoadModeToProfile(exerciseId: String, loadMode: LoadModeV2) =
                this@WorkoutViewModel.persistLoadModeToProfile(exerciseId, loadMode)
            override fun registerManualLoadOverride(exerciseId: String, setIdx: Int, side: String?, load: Double) =
                this@WorkoutViewModel.registerManualLoadOverride(exerciseId, setIdx, side, load)
            override fun applyScheduledLoadOverride(exerciseId: String, setIdx: Int, side: String?, load: Double) =
                this@WorkoutViewModel.applyScheduledLoadOverride(exerciseId, setIdx, side, load)
            override fun refreshLoadSuggestions(state: WorkoutUiState, onlyExerciseId: String?) =
                this@WorkoutViewModel.refreshLoadSuggestions(state, onlyExerciseId = onlyExerciseId)
            override suspend fun persistOngoingStateAndAwait(snapshot: WorkoutUiState, onCommitted: () -> Unit) =
                persistence.persistAndAwait(snapshot, onCommitted)
            override fun nextSet(stopRest: Boolean, expectedOriginExerciseId: String?) =
                this@WorkoutViewModel.nextSet(stopRest, expectedOriginExerciseId)
            override fun selectWorkoutStep(stepKey: String, preserveRest: Boolean) =
                stepNavigator.selectWorkoutStep(stepKey, preserveRestForNextStep = preserveRest)
            override fun nextIncompleteStepAfter(state: WorkoutUiState) = this@WorkoutViewModel.nextIncompleteStepAfter(state, includeCurrent = false)
            override fun sessionForActiveMode(base: Session, mode: WeekVariant) =
                this@WorkoutViewModel.sessionForActiveMode(base, mode)
            override fun adjustRestTimeForPace(baseSeconds: Int) = this@WorkoutViewModel.adjustRestTimeForPace(baseSeconds)
            override fun startRestTimer(
                seconds: Int,
                advanceOnFinish: Boolean,
                lastSet: CompletedSet?,
                advancedFeedback: SetAdvancedFeedback?,
                kind: RestTimerKind,
            ) = this@WorkoutViewModel.startRestTimer(seconds, advanceOnFinish, lastSet, advancedFeedback, kind = kind)
            override fun checkPaceCoachAlert() = this@WorkoutViewModel.checkPaceCoachAlert()
            override fun onSetRecordedMilestone(exercise: Exercise, weight: Double, reps: Int) {
                this@WorkoutViewModel.considerSessionMilestoneForSet(exercise, weight, reps)
                this@WorkoutViewModel.offerLiveVolumeAdvanceAfterSet()
            }
            // Un fallo al guardar lo cuenta la alerta «No se pudo guardar» (con «Reintentar»), no un aviso suelto.
            override fun onRecordingRejected(message: String) {
                if (!message.startsWith(SAVE_FAILED_PREFIX)) showWorkoutToast(message)
            }
        },
    )

    private val finishController: WorkoutFinishController = WorkoutFinishController(
        scope = viewModelScope,
        appContext = appContext,
        repository = repository,
        programId = programId,
        sessionId = sessionId,
        exerciseIndex = { exerciseIndex },
        performanceRangeStore = performanceRangeStore,
        restAlertManager = restAlertManager,
        restTimer = restTimer,
        getState = { _uiState.value },
        updateState = { transform -> updateUiState(transform) },
        sessionForActiveMode = ::sessionForActiveMode,
        canonicalExerciseKey = ::canonicalExerciseKey,
        catalogInfoForCompletedExercise = ::catalogInfoForCompletedExercise,
        updatePredictionBias = ::updatePredictionBiasFromClosingFeedback,
        deferOnComplete = { cb -> deferredOnComplete = cb },
        prepareVoiceDiagnosticExport = ::prepareVoiceDiagnosticExport,
        awaitRecordingIdle = recordingGate::awaitIdle,
        awaitStructuralPersistence = { structuralPersistence.awaitPendingPersistence() },
        clearActiveWorkout = { ActiveWorkoutHolder.clear(this@WorkoutViewModel) },
        onLogCommitted = ::recordSharedLoadObservations,
        onEmptySession = ::handleEmptySessionFinishBlocked,
        persistOngoing = { persistOngoingStateAndAwait() },
        workoutMediaRepository = runCatching {
            com.example.kpkn.data.repository.WorkoutMediaRepository.getInstance()
        }.getOrNull(),
        mediaSessionKey = {
            WorkoutMediaCaptureController.sessionKey(programId, sessionId, _uiState.value.startTimeMs)
        },
    )

    internal val mediaCapture = WorkoutMediaCaptureController(
        appContext = appContext,
        scope = viewModelScope,
        repository = runCatching {
            com.example.kpkn.data.repository.WorkoutMediaRepository.getInstance()
        }.getOrElse {
            com.example.kpkn.data.repository.WorkoutMediaRepository.init(appContext)
        },
        sessionMeta = {
            val state = _uiState.value
            WorkoutMediaSessionMeta(
                sessionKey = WorkoutMediaCaptureController.sessionKey(programId, sessionId, state.startTimeMs),
                programId = programId,
                sessionId = state.session?.id ?: sessionId,
                sessionName = state.session?.name,
                executionRefs = buildMap {
                    visibleExercises(state).forEach { exercise ->
                        exercise.sets.indices.forEach { index ->
                            listOf<String?>(null, "left", "right").forEach { side ->
                                put(workoutSetKey(exercise.id, index, side), executionRef(state, exercise, index, side))
                            }
                        }
                    }
                },
            )
        },
        onCapturedRef = { mediaId, ref ->
            viewModelScope.launch {
                if (_uiState.value.startTimeMs == ref.executionStartedAtMs) {
                    updateUiState { it.copy(mediaSetBindings = it.mediaSetBindings + (mediaId to ref)) }
                    persistOngoingState()
                }
            }
        },
        // El álbum por ejercicio (LV8) nombra el esfuerzo de cada medio solo si la serie con la que se guardó está en la sesión en curso.
        effortLabelProvider = { media ->
            val state = _uiState.value
            val ref = media.sourceRef ?: state.mediaSetBindings[media.id]
            val set = if (ref != null) (state.completedSets.values + state.archivedCompletedExercises.flatMap { it.sets })
                .firstOrNull { it.sourceRef == ref }
            else if (media.exerciseId in state.legacyMediaInvalidatedExerciseIds) null
            else com.example.kpkn.data.media.ExerciseAlbumModel.completedSetKey(media)?.let { state.completedSets[it] }
            set?.let(com.example.kpkn.data.media.ExerciseAlbumModel::effortLabel)
        },
    )

    private val structuralPersistence: WorkoutStructuralPersistenceController = WorkoutStructuralPersistenceController(
        repository = repository,
        programId = programId,
        sessionId = sessionId,
        finishController = finishController,
        getState = { _uiState.value },
        updateState = { transform -> updateUiState(transform) },
        ports = object : WorkoutStructuralPersistenceController.Ports {
            override fun canMutateWorkout() = canMutateLivePlan()
            override fun onMutationRejected(message: String) = showWorkoutToast(message)
            override fun onScopeNotice(message: String) = showWorkoutToast(message)
            override fun commitStructuralState(base: WorkoutUiState, candidate: WorkoutUiState): Boolean {
                commitLiveMutation(base, candidate) {
                    refreshLoadSuggestions(_uiState.value)
                    val added = candidate.pendingStructuralPersistence as? PendingStructuralChange.AddSet
                    if (added != null && added != base.pendingStructuralPersistence) offerLiveVolumeAdvanceAfterSet()
                }
                return true
            }
            override fun visibleExercises(state: WorkoutUiState) = this@WorkoutViewModel.visibleExercises(state)
            override fun sessionForActiveMode(base: Session, mode: WeekVariant) = this@WorkoutViewModel.sessionForActiveMode(base, mode)
            override fun normalizeSupersetsForWorkout(session: Session) = session.normalizeSupersetsForWorkout()
            override fun canonicalExerciseKey(exercise: Exercise) = this@WorkoutViewModel.canonicalExerciseKey(exercise)
            override fun activeContextProfile(exerciseId: String) = this@WorkoutViewModel.activeContextProfile(exerciseId)
            override fun defaultContextProfileForExercise(exercise: Exercise) = this@WorkoutViewModel.defaultContextProfileForExercise(exercise)
            override fun refreshLoadSuggestions(state: WorkoutUiState) = this@WorkoutViewModel.refreshLoadSuggestions(state)
            override fun persistOngoingState() = this@WorkoutViewModel.persistOngoingState()
            override fun invalidateEditorDraft() = invalidateEditorDraft(System.currentTimeMillis())
            override fun invalidateEditorDraft(liveModifiedAtMs: Long) {
                val state = _uiState.value
                com.example.kpkn.screens.sessioneditor.reconcileSessionEditorDraftAfterLiveCommit(
                    context = appContext,
                    programId = programId,
                    weekId = state.weekId,
                    macroIndex = state.macroIndex,
                    mesoIndex = state.mesoIndex,
                    sessionId = sessionId,
                    liveModifiedAtMs = liveModifiedAtMs,
                )
            }
            override fun firstIncompleteStepKey(state: WorkoutUiState): String? =
                stepNavigator.firstIncompleteStep(state)?.stepKey
            override fun stepKeyExists(state: WorkoutUiState, stepKey: String?): Boolean {
                if (stepKey.isNullOrBlank()) return false
                return stepNavigator.workoutStepPositions(state).any { it.stepKey == stepKey }
            }
            override suspend fun awaitRecordingIdle(timeoutMs: Long): Boolean =
                recordingGate.awaitIdle(timeoutMs)
        },
        coroutineScope = viewModelScope,
    )

    private val pacingController = WorkoutPacingController(
        scope = viewModelScope,
        pacingNotifications = pacingNotifications,
        getState = { _uiState.value },
        updateState = { transform -> updateUiState(transform) },
        persistOngoingState = { persistOngoingState() },
        visibleExercises = ::visibleExercises,
        isVoiceActive = { voiceController.isEnabled() },
        isAppInForeground = { hostInForeground.get() },
        speakViaVoice = { text, essential ->
            voiceController.speakAnnouncement(
                text = text,
                kind = if (essential) {
                    com.example.kpkn.services.workout.VoiceAnnouncementKind.ESSENTIAL
                } else {
                    com.example.kpkn.services.workout.VoiceAnnouncementKind.COMPLETE
                },
            )
        },
    )

    private val tagsContextController = WorkoutTagsContextController(
        repository = repository,
        getState = { _uiState.value },
        updateState = { transform -> updateUiState(transform) },
        persistOngoingState = { persistOngoingState() },
        ports = object : WorkoutTagsContextController.Ports {
            override fun visibleExercises(state: WorkoutUiState) = this@WorkoutViewModel.visibleExercises(state)
            override fun canonicalExerciseKey(exercise: Exercise) = this@WorkoutViewModel.canonicalExerciseKey(exercise)
            override fun refreshLoadSuggestions() = this@WorkoutViewModel.refreshLoadSuggestions()
            override fun refreshLoadSuggestions(onlyExerciseId: String?) =
                this@WorkoutViewModel.refreshLoadSuggestions(onlyExerciseId = onlyExerciseId)
            override fun clearDraftsForExercise(exerciseId: String) {
                updateUiState { state ->
                    val activeTagId = state.activeTagsByExercise[exerciseId]?.firstOrNull()
                    val activeTagSuffix = activeTagId?.let { "#tag#$it" }
                    state.copy(
                        setDrafts = state.setDrafts.filterKeys { key ->
                            if (!key.startsWith("${exerciseId}_")) return@filterKeys true
                            val isActiveUnscoped = "#tag#" !in key
                            val isActiveScoped = activeTagSuffix != null && key.endsWith(activeTagSuffix)
                            !(isActiveUnscoped || isActiveScoped)
                        },
                    )
                }
            }
            override fun switchDraftTagContext(exerciseId: String, fromTagId: String?, toTagId: String?) {
                this@WorkoutViewModel.switchSetDraftTagContext(exerciseId, fromTagId, toTagId)
            }
            override fun untaggedSessionCount(exercise: Exercise, tags: List<WorkoutTag>): Int {
                val keys = identityKeysForExercise(exercise)
                return mergeWorkoutLogsForKeys(historyByExerciseDbId.value, keys).count { log ->
                    val completed = matchingCompletedExercise(log, keys) ?: return@count false
                    WorkoutTagResolver.isUntagged(log, completed)
                }
            }
        },
    )

    private val loadSuggestionController = WorkoutLoadSuggestionController(
        sharedLoadReferences = sharedLoadReferences,
        equipmentInventory = { repository.settings.value.resolvedEquipmentInventory() },
        performanceRangeStore = performanceRangeStore,
        scope = viewModelScope,
        getState = { _uiState.value },
        updateState = { transform -> updateUiState(transform) },
        ports = object : WorkoutLoadSuggestionController.Ports {
            override fun visibleExercises(state: WorkoutUiState) = this@WorkoutViewModel.visibleExercises(state)
            override fun isSetDone(completedSets: Map<String, CompletedSet>, exerciseId: String, setIdx: Int, isUnilateral: Boolean) =
                this@WorkoutViewModel.isSetDone(completedSets, exerciseId, setIdx, isUnilateral)
            override fun effectiveLoadModeForExercise(exercise: Exercise, setIdx: Int?) =
                this@WorkoutViewModel.effectiveLoadModeForExercise(exercise, setIdx)
            override fun canonicalExerciseKey(exercise: Exercise) = this@WorkoutViewModel.canonicalExerciseKey(exercise)
            override fun getWeightSuggestion(exercise: Exercise, setIdx: Int, activeTag: String?) =
                this@WorkoutViewModel.getWeightSuggestion(exercise, setIdx, activeTag)
            override fun getExerciseHistory(exerciseDbId: String, limit: Int, preferredTag: String?) =
                this@WorkoutViewModel.getExerciseHistory(exerciseDbId, limit, preferredTag)
            override fun activeContextProfile(exerciseId: String) =
                this@WorkoutViewModel.activeContextProfile(exerciseId)
            override fun lastComparableSet(
                exercise: Exercise,
                setIdx: Int,
                side: String?,
                tagId: String?,
                loadMode: LoadModeV2,
                unitMode: UnitModeV2,
                skipInSessionFallback: Boolean,
            ) = this@WorkoutViewModel.lastComparableSetForLoad(
                exercise = exercise,
                setIdx = setIdx,
                side = side,
                tagId = tagId,
                loadMode = loadMode,
                unitMode = unitMode,
                skipInSessionFallback = skipInSessionFallback,
            )

            override fun loadIncrementKg(exercise: Exercise, setIdx: Int): Double? {
                val currentSettings = repository.settings.value
                val inventory = currentSettings.resolvedEquipmentInventory()
                val machineInc = inventory?.machines?.singleOrNull {
                    it.configurationId != null && it.configurationId == exercise.catalogConfigurationId
                }?.incrementKg
                val key = exerciseLoadIncrementKey(exercise)
                val overrideInc = currentSettings.exerciseLoadIncrementsKg[key]
                    ?: currentSettings.exerciseLoadIncrementsKg[exercise.id]
                return com.example.kpkn.domain.calculations.LoadRounding.resolveStepKg(
                    exerciseOverrideKg = overrideInc,
                    machineStepKg = machineInc,
                    defaultStepKg = com.example.kpkn.domain.calculations.LoadRounding.defaultStepKg(currentSettings),
                )
            }
        },
    )

    /**
     * Voice "deshacer" / "editar la última serie": Room first through the shared recording gate, then
     * UI state, rest timer and undo token. See [WorkoutVoiceSetMutationController].
     */
    private val voiceSetMutations = WorkoutVoiceSetMutationController(
        programId = programId,
        sessionId = sessionId,
        recordingGate = recordingGate,
        getState = { _uiState.value },
        updateState = { transform -> updateUiState(transform) },
        visibleExercises = ::visibleExercises,
        persistAndAwait = { snapshot, onCommitted ->
            persistence.persistAndAwait(stateWithLiveTimers(snapshot), onCommitted)
        },
        isCurrentUndo = { payload, nowMs -> voiceController.peekPendingUndo(nowMs) == payload },
        clearUndoIf = { payload -> voiceController.clearPendingUndoIf(payload) },
        abortRestTimer = ::abortRestTimerHard,
        reconcileFromRoom = {
            if (!_uiState.value.isCancellingWorkout && !_uiState.value.wasCancelled) loadSession()
        },
        refreshLoadSuggestions = { state, exerciseId -> refreshLoadSuggestions(state, onlyExerciseId = exerciseId) },
        refreshCalibrations = { previous, next ->
            prepareRecordedPerformance(if (!needsCorrectedCalibrationRefresh(previous) && !needsCorrectedCalibrationRefresh(next)) next else withContext(Dispatchers.IO) {
                refreshCorrectedCalibrations(
                    previous,
                    next,
                    repository.history.value,
                    inventory = repository.settings.value.resolvedEquipmentInventory(),
                    settings = repository.settings.value,
                ) { sourceId ->
                    repository.calibrationDecisions.accepted(System.currentTimeMillis(), sourceId)
                }
            })
        },
    )

    private lateinit var stepNavigator: WorkoutStepNavigator
    private lateinit var voiceCommandHandler: WorkoutVoiceCommandHandler
    private lateinit var sessionHydrator: WorkoutSessionHydrator
    private lateinit var restOrchestrator: WorkoutRestTimerOrchestrator
    private lateinit var feedbackController: WorkoutFeedbackController

    private fun initExtractedControllers() {
        stepNavigator = WorkoutStepNavigator(
            scope = viewModelScope,
            getState = { _uiState.value },
            updateState = { transform -> updateUiState(transform) },
            ports = object : WorkoutStepNavigator.Ports {
                override fun requestSetOmissions(keys: Set<String>): Boolean {
                    requestOmissions(setKeys = keys); return true
                }
                override fun requestExerciseOmission(exerciseId: String): Boolean {
                    requestOmissions(exerciseIds = setOf(exerciseId)); return true
                }

                override fun visibleExercises(state: WorkoutUiState) = this@WorkoutViewModel.visibleExercises(state)
                override fun sessionForActiveMode(base: Session, mode: WeekVariant) = this@WorkoutViewModel.sessionForActiveMode(base, mode)
                override fun isSetDone(completedSets: Map<String, CompletedSet>, exerciseId: String, setIdx: Int, isUnilateral: Boolean) =
                    this@WorkoutViewModel.isSetDone(completedSets, exerciseId, setIdx, isUnilateral)
                override fun buildEditingStateForPosition(completedSets: Map<String, CompletedSet>, exercise: Exercise?, setIdx: Int, preferredSide: String?) =
                    this@WorkoutViewModel.buildEditingStateForPosition(completedSets, exercise, setIdx, preferredSide)
                override fun stopRestTimer() = this@WorkoutViewModel.stopRestTimer()
                override fun persistOngoingState(immediate: Boolean) =
                    this@WorkoutViewModel.persistOngoingState(immediate = immediate)
                override suspend fun persistOngoingStateAndAwait() = this@WorkoutViewModel.persistOngoingStateAndAwait()
                override fun refreshLoadSuggestions(state: WorkoutUiState) = loadSuggestionController.refreshLoadSuggestions(state)
                override fun clearDraftForSet(exerciseId: String, setIdx: Int, side: String?) = this@WorkoutViewModel.clearDraftForSet(exerciseId, setIdx, side)
                override fun computeImbalanceNotice(exercise: Exercise, setIdx: Int, completedSets: Map<String, CompletedSet>) =
                    this@WorkoutViewModel.computeImbalanceNotice(exercise, setIdx, completedSets)
                override fun openFinishSheet() = this@WorkoutViewModel.openFinishSheet()
                override fun speakCurrentStepAnnouncementIfEnabled() = voiceCommandHandler.speakCurrentStepAnnouncementIfEnabled()
                override fun isRecordingBusy() = recordingGate.isBusy()
                override fun onRecordingBusyBlocked(message: String) = showWorkoutToast(message)
                override fun canSelectWorkoutStep(state: WorkoutUiState, step: WorkoutStep) =
                    canSelectWorkoutStepWithCardioTimer(state, step)
                override fun onCardioSeriesSelectionBlocked() = showWorkoutToast(CARDIO_SERIES_CHANGE_BLOCKED_NOTICE)
                override fun announcePostExerciseFeedback(exerciseIds: List<String>) =
                    voiceController.onVoicePendingFeedbackPrompt(exerciseIds.toSet())
                override fun announceFinalPostExerciseFeedback(exerciseIds: List<String>) =
                    voiceController.onVoicePendingFinalFeedbackPrompt(exerciseIds.toSet())
            },
        )
        voiceCommandHandler = WorkoutVoiceCommandHandler(
            appContext = appContext,
            scope = viewModelScope,
            voiceRecognizer = voiceRecognizer,
            voiceController = voiceController,
            getState = { _uiState.value },
            updateState = { transform -> updateUiState(transform) },
            ports = object : WorkoutVoiceCommandHandler.Ports {
                override fun visibleExercises(state: WorkoutUiState) = this@WorkoutViewModel.visibleExercises(state)
                override fun workoutStepPositions(state: WorkoutUiState) = stepNavigator.workoutStepPositions(state)
                override fun isSetDone(completedSets: Map<String, CompletedSet>, exerciseId: String, setIdx: Int, isUnilateral: Boolean) =
                    this@WorkoutViewModel.isSetDone(completedSets, exerciseId, setIdx, isUnilateral)
                override fun getSetDraft(exerciseId: String, setIdx: Int, side: String?) = this@WorkoutViewModel.getSetDraft(exerciseId, setIdx, side)
                override fun updateSetDraft(exerciseId: String, setIdx: Int, side: String?, draft: WorkoutSetDraft) =
                    this@WorkoutViewModel.updateSetDraft(exerciseId, setIdx, side, draft)
                override fun clearDraftForSet(exerciseId: String, setIdx: Int, side: String?) = this@WorkoutViewModel.clearDraftForSet(exerciseId, setIdx, side)
                override fun getWeightSuggestionWithAutoRegulation(exercise: Exercise, setIdx: Int, activeTag: String?, side: String?) =
                    loadSuggestionController.getWeightSuggestionWithAutoRegulation(exercise, setIdx, activeTag, side)
                override fun getWarmupSuggestedWeight(exercise: Exercise, warmupIndex: Int, activeTag: String?) =
                    this@WorkoutViewModel.getWarmupSuggestedWeight(exercise, warmupIndex, activeTag)
                override fun getWarmupWorkingWeightAnchor(exercise: Exercise, activeTag: String?) =
                    this@WorkoutViewModel.getWarmupWorkingWeightAnchor(exercise, activeTag)
                override fun speakWarmupAutoRegulation(feedback: String) =
                    voiceController.speakWarmupAutoRegulation(feedback)
                override fun speakWarmupCompletedTransition(exerciseName: String, firstEffectiveKg: Double?, targetReps: Int) =
                    voiceController.speakWarmupCompletedTransition(exerciseName, firstEffectiveKg, targetReps)
                override fun restSecondsRemaining() = restTimer.remaining.value.takeIf { it > 0 }
                override fun canonicalExerciseKey(exercise: Exercise) = this@WorkoutViewModel.canonicalExerciseKey(exercise)
                override fun inferUnitMode(exercise: Exercise, setIdx: Int): UnitModeV2 =
                    exercise.sets.getOrNull(setIdx)?.let { this@WorkoutViewModel.inferUnitMode(exercise, it) }
                        ?: exercise.trainingMode.toUnitModeV2()
                override fun effectiveLoadModeForExercise(exercise: Exercise, setIdx: Int) =
                    this@WorkoutViewModel.effectiveLoadModeForExercise(exercise, setIdx)
                override suspend fun recordSetV2(
                    weight: Double,
                    value: Double,
                    intensity: Double?,
                    advanced: SetAdvancedFeedback,
                    loadMode: LoadModeV2?,
                    unitMode: UnitModeV2?,
                    side: String?,
                    expectedExerciseId: String?,
                    expectedSetIdx: Int?,
                    expectedSide: String?,
                ): Boolean {
                    val targetExerciseId = expectedExerciseId ?: return false
                    val targetSetIdx = expectedSetIdx ?: return false
                    val sideSuffix = when ((expectedSide ?: side)?.lowercase()) {
                        "l", "left" -> "_L"
                        "r", "right" -> "_R"
                        else -> ""
                    }
                    val expectedKey = "${targetExerciseId}_${targetSetIdx}$sideSuffix"
                    if (_uiState.value.completedSets.containsKey(expectedKey)) return false
                    val result = this@WorkoutViewModel.recordSetV2(
                        weight, value, intensity, advanced, loadMode, unitMode, side = side,
                        expectedExerciseId = targetExerciseId, expectedSetIdx = targetSetIdx,
                        expectedSide = expectedSide,
                    )
                    return result.succeeded
                }
                override fun setExerciseTag(exerciseId: String, tag: String) = this@WorkoutViewModel.setExerciseTag(exerciseId, tag)
                override suspend fun awaitVoiceValuesDelivered() = this@WorkoutViewModel.awaitVoiceValuesDelivered()
                override fun onVoiceSessionCapture(
                    interpretation: WorkoutVoiceInterpretation,
                    exerciseId: String,
                    setIdx: Int,
                    side: String?,
                    registered: Boolean,
                    previousDraft: WorkoutSetDraft?,
                ) = recordVoiceSessionCapture(interpretation, exerciseId, setIdx, side, registered, previousDraft)
                override fun skipSet() = stepNavigator.skipSet()
                override fun skipRemainingCurrentExercise() = stepNavigator.skipRemainingCurrentExercise()
                override fun prevSet() = stepNavigator.prevSet()
                override fun finishUpToCurrentPoint() = this@WorkoutViewModel.finishUpToCurrentPoint()
                override fun finalizeVoiceSession() = this@WorkoutViewModel.finalizeVoiceSession()
                override fun cancelWorkout() = this@WorkoutViewModel.cancelWorkout()
                override fun savePostExerciseFeedback(feedback: PostExerciseFeedback) = this@WorkoutViewModel.savePostExerciseFeedback(feedback)
                override fun savePostExerciseFeedbacks(feedbacks: List<PostExerciseFeedback>) = this@WorkoutViewModel.savePostExerciseFeedbacks(feedbacks)
                override fun addSetToCurrentExercise() = this@WorkoutViewModel.addSetToCurrentExercise()
                override fun commitStructuralPersistenceSessionOnly() {
        if (!canMutateLivePlan()) return
                    if (_uiState.value.pendingStructuralPersistence != null) {
                        // Session-only: keep live change, dismiss persistence prompt.
                        clearPendingStructuralPersistence()
                    }
                }
                override fun commitStructuralPersistencePermanent() {
                    if (_uiState.value.pendingStructuralPersistence != null) {
                        val options = replacementScopeOptions()
                        val scope = when {
                            ReplacementPersistenceScopeV2.PERMANENT in options -> ReplacementPersistenceScopeV2.PERMANENT
                            ReplacementPersistenceScopeV2.BLOCK_MATCHING in options -> ReplacementPersistenceScopeV2.BLOCK_MATCHING
                            else -> ReplacementPersistenceScopeV2.SESSION_ONLY
                        }
                        commitStructuralPersistence(scope)
                    }
                }
                override fun clearPendingStructuralPersistence() = this@WorkoutViewModel.clearPendingStructuralPersistence()
                override fun stopRestTimer() = this@WorkoutViewModel.stopRestTimer()
                override fun addRestTime(seconds: Int) = this@WorkoutViewModel.addRestTime(seconds)
                override fun resolvePendingRestSuggestion(useAdaptive: Boolean) =
                    this@WorkoutViewModel.resolvePendingRestSuggestion(useAdaptive)
                override suspend fun undoVoiceRecordedSet(
                    payload: com.example.kpkn.services.workout.VoiceUndoPayload,
                ): WorkoutVoiceMutationResult = voiceSetMutations.undo(payload)
                override suspend fun patchLastCompletedSet(
                    patch: com.example.kpkn.services.workout.VoiceSetEditPatch,
                ): WorkoutVoiceMutationResult = voiceSetMutations.patchLast(patch)
                override fun coachPaceAlert() = _uiState.value.coachPaceAlert
                override fun sessionTimeRemainingSeconds() = sessionTimeRemainingSeconds.value
                override fun setPacingAlertMode(mode: PacingAlertMode) = this@WorkoutViewModel.setPacingAlertMode(mode)
                override fun suggestedWeightReason(exercise: Exercise, setIdx: Int, side: String?): String? {
                    val suggestion = loadSuggestionController.getWeightSuggestionWithAutoRegulation(
                        exercise, setIdx, _uiState.value.exerciseTags[exercise.id], side,
                    ) ?: return null
                    return suggestion.reason.takeIf { it.isNotBlank() }
                        ?: "Basado en tu historial y la fatiga actual."
                }
                override fun liveDrainSummary() = this@WorkoutViewModel.liveDrainSummary()
                override fun moveCurrentExercise(direction: Int) {
                    val state = _uiState.value
                    val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx) ?: return
                    moveExercise(exercise.id, direction)
                }
                override fun replaceExerciseById(exerciseId: String, replacement: ExerciseMuscleInfo) {
                    replaceExercise(exerciseId = exerciseId, replacement = replacement, deferPersistencePrompt = true)
                }
                override fun addExerciseAfter(targetExerciseId: String, exercise: ExerciseMuscleInfo) {
        if (!canMutateLivePlan()) return
                    addExerciseAfter(exerciseId = targetExerciseId, info = exercise)
                }
                override fun addExerciseAtEnd(exercise: ExerciseMuscleInfo) {
        if (!canMutateLivePlan()) return
                    addExerciseAtEnd(info = exercise)
                }
                override fun createLiveSuperset(memberIds: List<String>) {
        if (!canMutateLivePlan()) return
                    createLiveSuperset(memberIds, partId = null, restBetween = 60, restAfter = 120)
                }
                override fun dissolveCurrentSuperset() {
                    val state = _uiState.value
                    val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx) ?: return
                    val groupId = exercise.supersetGroupRefOrLegacyId() ?: return
                    dissolveLiveSuperset(groupId, preferredExerciseId = exercise.id)
                }
                override fun voiceExerciseAliases() = repository.settings.value.voiceExerciseAliases
                override fun enteringExerciseRangeHint(exercise: Exercise): String? {
                    val canonicalId = canonicalExerciseKey(exercise)
                    performanceRangeStore.prefetchIfMissing(canonicalId, viewModelScope)
                    val range = performanceRangeStore.getCached(canonicalId) ?: return null
                    return com.example.kpkn.services.workout.WorkoutVoiceEnteringCue.rangeHint(
                        ermMin = range.ermMin,
                        ermMax = range.ermMax,
                        sampleCount = range.sampleCount,
                        showPRsInWorkout = repository.settings.value.showPRsInWorkout,
                    )
                }
                override fun setSessionTimeLimit(minutes: Int, persistToProgram: Boolean) {
                    this@WorkoutViewModel.setAbsoluteSessionTimeLimit(minutes, persistToSession = persistToProgram)
                }
                override fun selectExercise(index: Int) = this@WorkoutViewModel.selectExercise(index)
                override fun persistVoiceRuntimeState() = this@WorkoutViewModel.persistOngoingState()
                override suspend fun markWarmupComplete(exerciseId: String, warmupSetId: String) =
                    this@WorkoutViewModel.markWarmupCompleteAndAwait(exerciseId, warmupSetId)
                override suspend fun reportWarmupStep(
                    exerciseId: String,
                    warmupSetId: String,
                    usedWeightKg: Double?,
                    reportedReps: Int?,
                ) = this@WorkoutViewModel.reportWarmupStepAndAwait(exerciseId, warmupSetId, usedWeightKg, reportedReps)
                override suspend fun reportWarmupEffortAndLoad(
                    exerciseId: String,
                    warmupSetId: String,
                    usedWeightKg: Double?,
                    reportedReps: Int?,
                    rpe: Double,
                ) = this@WorkoutViewModel.reportWarmupStepAndAwait(exerciseId, warmupSetId, usedWeightKg, reportedReps, rpe)
                override suspend fun recordWarmupHeaviness(exerciseId: String, warmupSetId: String, rpe: Double) =
                    this@WorkoutViewModel.recordWarmupHeavinessAndAwait(exerciseId, warmupSetId, rpe)
                override suspend fun markMobilityComplete(exerciseId: String, mobilitySeriesId: String, mobilitySetIndex: Int) =
                    this@WorkoutViewModel.markMobilityCompleteAndAwait(exerciseId, mobilitySeriesId, mobilitySetIndex)
                override suspend fun markMobilityTotalComplete(exerciseId: String) =
                    this@WorkoutViewModel.markMobilityTotalCompleteAndAwait(exerciseId)
                override suspend fun reportMobilityStep(
                    exerciseId: String,
                    mobilitySeriesId: String,
                    value: Double,
                    unit: PreparationReportUnit,
                    mobilitySetIndex: Int,
                ) = this@WorkoutViewModel.reportMobilityStepAndAwait(exerciseId, mobilitySeriesId, value, unit, mobilitySetIndex)
                override suspend fun skipRemainingPreparation(exerciseId: String) =
                    this@WorkoutViewModel.skipRemainingPreparationAndAwait(exerciseId)
                override fun startMobilityGlobalTimer(exerciseId: String, totalMinutes: Int) =
                    this@WorkoutViewModel.startMobilityGlobalTimer(exerciseId, totalMinutes)
                override fun pauseMobilityGlobalTimer() =
                    this@WorkoutViewModel.pauseMobilityGlobalTimer()
                override fun addMobilityTimerSeconds(seconds: Int) =
                    this@WorkoutViewModel.addMobilityTimerSeconds(seconds)
                override fun resetMobilityGlobalTimer(exerciseId: String) =
                    this@WorkoutViewModel.resetMobilityGlobalTimer(exerciseId)
                override fun addWarmupSetToExercise(exerciseId: String) =
                    this@WorkoutViewModel.addWarmupSetToExercise(exerciseId)
                override fun setInitialTargetWorkingWeight(exerciseId: String, weightKg: Double) =
                    this@WorkoutViewModel.setInitialTargetWorkingWeight(exerciseId, weightKg)
                override fun addComplementaryMobility(exerciseId: String) {
                    val ex = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId } ?: return
                    val existingNames = ex.mobilitySeries.map { it.name.trim().lowercase() }.toSet()
                    val comp = com.example.kpkn.data.models.MobilityExerciseCatalog.getAllMobilityExercises()
                        .firstOrNull { it.name.trim().lowercase() !in existingNames } ?: return
                    this@WorkoutViewModel.addMobilityToCurrentExercise(exerciseId, comp)
                }
                override suspend fun recordCardioSet(durationSeconds: Int, distanceKm: Double?, averageHeartRate: Int?) =
                    this@WorkoutViewModel.recordCardioSet(durationSeconds, distanceKm, averageHeartRate)
                override fun startCardio() = this@WorkoutViewModel.startCardioFromVoice()
                override suspend fun finishCardio() = this@WorkoutViewModel.finishCardioFromVoice()
                override fun skipCardioBlock() = this@WorkoutViewModel.skipCardioBlock()
                override fun pauseCardio() = this@WorkoutViewModel.pauseCardioFromVoice()
                override fun resumeCardio() = this@WorkoutViewModel.resumeCardioFromVoice()
                override fun cardioStatusSpeech() = this@WorkoutViewModel.cardioStatusSpeech()
                override fun setVoiceExerciseQueue(exerciseIds: List<String>) {
                    updateUiState { it.copy(voiceExerciseQueue = exerciseIds) }
                    this@WorkoutViewModel.persistOngoingState()
                }
            },
        )
        sessionHydrator = WorkoutSessionHydrator(
            repository = repository,
            programId = programId,
            sessionId = sessionId,
            claimOngoing = { expected ->
                ongoingWriterReady = false
                persistence.cancelPendingWrites()
                val token = Any()
                val latest = repository.claimOngoingWorkoutWriter(expected, token)
                ongoingWriterToken = token
                ongoingWriterGeneration += 1L
                persistence = createPersistenceController(token, ongoingWriterGeneration)
                updateUiState { it.copy(persistenceWriterGeneration = ongoingWriterGeneration) }
                latest
            },
            getState = { _uiState.value },
            updateState = { transform -> updateUiState(transform) },
            ports = object : WorkoutSessionHydrator.Ports {
                override fun sessionForActiveMode(base: Session, mode: WeekVariant) = this@WorkoutViewModel.sessionForActiveMode(base, mode)
                override fun sanitizeSessionLoadModes(session: Session) = session.sanitizeSessionLoadModes()
                override fun normalizeSupersetsForWorkout(session: Session) = session.normalizeSupersetsForWorkout()
                override fun canonicalExerciseKey(exercise: Exercise) = this@WorkoutViewModel.canonicalExerciseKey(exercise)
                override fun hydrateContextProfiles(exercises: List<Exercise>, resumedState: OngoingWorkoutState?) =
                    tagsContextController.hydrateContextProfiles(exercises, resumedState)
                override fun migrateContextProfilesToTags(profiles: Map<String, WorkoutContextProfile>, exerciseKey: String) =
                    tagsContextController.migrateContextProfilesToTags(profiles, exerciseKey)
                override fun mergeDurableTags(
                    exerciseKey: String,
                    resumed: List<WorkoutTag>,
                    profiles: Map<String, WorkoutContextProfile>,
                ) = tagsContextController.mergeDurableTags(exerciseKey, resumed, profiles)
                override fun resolveResumePosition(exercises: List<Exercise>, completedSets: Map<String, CompletedSet>, preferredExerciseId: String?, preferredSetId: String?) =
                    stepNavigator.resolveResumePosition(exercises, completedSets, preferredExerciseId, preferredSetId)
                override fun parseWorkoutSetKey(key: String, exercises: List<Exercise>?) = this@WorkoutViewModel.parseWorkoutSetKey(key, exercises)?.let {
                    WorkoutSessionHydrator.ParsedWorkoutSetKey(it.exerciseId, it.setIdx, it.side)
                }
                override fun buildEditingStateForPosition(completedSets: Map<String, CompletedSet>, exercise: Exercise?, setIdx: Int, preferredSide: String?) =
                    this@WorkoutViewModel.buildEditingStateForPosition(completedSets, exercise, setIdx, preferredSide)
                override fun refreshLoadSuggestions(state: WorkoutUiState) = loadSuggestionController.refreshLoadSuggestions(state)
                override fun nextIncompleteStepAfter(state: WorkoutUiState, includeCurrent: Boolean) =
                    stepNavigator.nextIncompleteStepAfter(state, includeCurrent)
                override fun firstIncompleteStep(state: WorkoutUiState) =
                    stepNavigator.firstIncompleteStep(state)
                override fun startSessionTimer(remainingSeconds: Int) {
                    if (repository.ownsOngoingWorkoutWriter(ongoingWriterToken)) this@WorkoutViewModel.startSessionTimer(remainingSeconds)
                }
                override fun workoutWidgetsSessionKey() = this@WorkoutViewModel.workoutWidgetsSessionKey()
                override fun bindActiveWorkoutHolder() {
                    if (repository.ownsOngoingWorkoutWriter(ongoingWriterToken)) ActiveWorkoutHolder.set(this@WorkoutViewModel)
                }
                override fun restAlertCapability(soundsEnabled: Boolean): WorkoutSessionHydrator.RestAlertCapability {
                    val cap = restAlertManager.capabilityState(soundsEnabled = soundsEnabled)
                    return WorkoutSessionHydrator.RestAlertCapability(cap.notificationsEnabled, cap.exactAlarmGranted, cap.soundReady)
                }
                override fun openFinishSheet() = this@WorkoutViewModel.openFinishSheet()
            },
        )
        restOrchestrator = WorkoutRestTimerOrchestrator(
            repository = repository,
            restTimer = restTimer,
            voiceController = voiceController,
            getState = { _uiState.value },
            updateState = { transform -> updateUiState(transform) },
            ports = object : WorkoutRestTimerOrchestrator.Ports {
                override fun visibleExercises(state: WorkoutUiState) = this@WorkoutViewModel.visibleExercises(state)
                override fun nextIncompleteStepAfter(state: WorkoutUiState, includeCurrent: Boolean) =
                    stepNavigator.nextIncompleteStepAfter(state, includeCurrent)
                override fun persistOngoingState() = this@WorkoutViewModel.persistOngoingState()
                override fun nextSet(stopRest: Boolean) = this@WorkoutViewModel.nextSet(stopRest)
                override fun openFinishSheet() = this@WorkoutViewModel.openFinishSheet()
                override fun skipExercise(exerciseId: String) = stepNavigator.skipExercise(exerciseId)
                override fun buildPostExerciseFeedbackTarget(state: WorkoutUiState, exercise: Exercise) =
                    stepNavigator.buildPostExerciseFeedbackTarget(state, exercise)
                override fun missingFeedbackExerciseIds(target: PostExerciseFeedbackTarget, state: WorkoutUiState) =
                    stepNavigator.missingFeedbackExerciseIds(target, state)
                override fun getWeightSuggestionWithAutoRegulation(exercise: Exercise, setIdx: Int, activeTag: String?, side: String?) =
                    loadSuggestionController.getWeightSuggestionWithAutoRegulation(exercise, setIdx, activeTag, side)
            },
        )
        feedbackController = WorkoutFeedbackController(
            getState = { _uiState.value },
            updateState = { transform -> updateUiState(transform) },
            ports = object : WorkoutFeedbackController.Ports {
                override fun visibleExercises(state: WorkoutUiState) = this@WorkoutViewModel.visibleExercises(state)
                override fun canonicalExerciseKey(exercise: Exercise) = this@WorkoutViewModel.canonicalExerciseKey(exercise)
                override fun getExerciseHistory(exerciseDbId: String, limit: Int, preferredTag: String?) =
                    this@WorkoutViewModel.getExerciseHistory(exerciseDbId, limit, preferredTag)
                override fun buildPostExerciseFeedbackTarget(state: WorkoutUiState, exercise: Exercise) =
                    stepNavigator.buildPostExerciseFeedbackTarget(state, exercise)
                override fun firstIncompleteStepForExercise(state: WorkoutUiState, exercise: Exercise) =
                    stepNavigator.firstIncompleteStepForExercise(state, exercise)
                override fun buildEditingStateForPosition(
                    completedSets: Map<String, CompletedSet>,
                    exercise: Exercise?,
                    setIdx: Int,
                    preferredSide: String?,
                ) = this@WorkoutViewModel.buildEditingStateForPosition(completedSets, exercise, setIdx, preferredSide)
                override fun persistOngoingState() = this@WorkoutViewModel.persistOngoingState()
                override fun openFinishSheet() = this@WorkoutViewModel.openFinishSheet()
                override fun showDeferredReplacementPromptIfNeeded(exerciseId: String) =
                    structuralPersistence.showDeferredReplacementPromptIfNeeded(exerciseId)
                override fun startRestTimer(
                    seconds: Int,
                    advanceOnFinish: Boolean,
                    lastSet: CompletedSet?,
                    advancedFeedback: SetAdvancedFeedback?,
                ) = this@WorkoutViewModel.startRestTimer(seconds, advanceOnFinish, lastSet, advancedFeedback)
                override fun stopRestTimer() = this@WorkoutViewModel.stopRestTimer()
            },
        )
    }

    private fun updatePredictionBiasFromClosingFeedback(@Suppress("UNUSED_PARAMETER") closingFeedback: SessionClosingFeedback) {
        // Single memory: adaptive cache (τ). Finish edits only persist battery anchors.
    }

    // Last log for ghost performance (by sessionId)
    val lastLog: WorkoutLog? get() = repository.getLogsForSession(sessionId).firstOrNull()

    init {
        initExtractedControllers()
        startRelatorPipeline()
        watchRestOverrun()
        watchUnilateralImbalances()
        voiceController.initialize(viewModelScope)
        voiceController.structuralPersistenceOptionsProvider = { replacementScopeOptions().toSet() }
        voiceController.structuralPersistencePromptProvider = { voiceStructuralPersistencePrompt(replacementScopeOptions()) }
        voiceController.structuralPersistenceSuccessProvider = { voiceStructuralPersistenceSuccess(replacementScopeOptions()) }
        voiceController.verbosityProvider = { repository.settings.value.voiceVerbosity }
        voiceController.noiseProfileProvider = { repository.settings.value.voiceNoiseProfile }
        voiceController.captureModeProvider = { repository.settings.value.voiceCaptureMode }
        voiceController.musicAecProvider = { repository.settings.value.voiceMusicAec }
        voiceController.customPhrasesProvider = { repository.settings.value.voiceCustomIntensityPhrases }
        voiceController.autoSuggestLoadsProvider = { repository.settings.value.voiceAutoSuggestLoads }
        voiceController.sessionExercisesProvider = {
            visibleExercises(_uiState.value).map { exercise ->
                exercise.id to displayWorkoutExerciseName(exercise)
            }
        }
        voiceController.sessionExerciseAliasesProvider = {
            repository.settings.value.voiceExerciseAliases
        }
        voiceController.exerciseInfoProvider = provider@{
            val s = _uiState.value
            val exercises = visibleExercises(s)
            val exercise = exercises.getOrNull(s.currentExerciseIdx) ?: return@provider null
            val plannedSet = exercise.sets.getOrNull(s.currentSetIdx)
            val unitMode = plannedSet?.let { inferUnitMode(exercise, it) } ?: exercise.trainingMode.toUnitModeV2()
            val loadMode = effectiveLoadModeForExercise(exercise, s.currentSetIdx)
            val tagNames = s.userCreatedTags[canonicalExerciseKey(exercise)].orEmpty().map { it.name }.toSet()
            val currentStep = s.activeStepKey?.let { key -> workoutStepPositions(s).firstOrNull { it.stepKey == key } }
            val round = currentStep?.supersetRoundIndex?.let { it + 1 }
            val sidePending = exercise.isEffectivelyUnilateral() && (
                !s.completedSets.containsKey("${exercise.id}_${s.currentSetIdx}_L") ||
                !s.completedSets.containsKey("${exercise.id}_${s.currentSetIdx}_R")
            )
            val completedSidesCount = if (exercise.isEffectivelyUnilateral()) {
                (if (s.completedSets.containsKey("${exercise.id}_${s.currentSetIdx}_L")) 1 else 0) +
                (if (s.completedSets.containsKey("${exercise.id}_${s.currentSetIdx}_R")) 1 else 0)
            } else 0
            val pendingSide = if (exercise.isEffectivelyUnilateral()) {
                exercise.expectedSidesForSet(s.currentSetIdx).firstOrNull { side ->
                    !s.completedSets.containsKey("${exercise.id}_${s.currentSetIdx}_${side.take(1).uppercase()}")
                }
            } else {
                null
            }
            WorkoutVoiceController.ExerciseInfo(
                exercise = exercise,
                setIndex = s.currentSetIdx,
                totalSets = exercise.sets.size,
                isTimeMode = unitMode == UnitModeV2.TIME,
                unitMode = unitMode,
                loadMode = loadMode,
                customUnit = exercise.customUnit,
                trackRom = exercise.trackRom,
                tagNames = tagNames,
                isUnilateral = exercise.isEffectivelyUnilateral(),
                baseIntensityMode = exercise.sets.getOrNull(s.currentSetIdx)?.intensityMode,
                setDraft = getSetDraft(exercise.id, s.currentSetIdx, pendingSide),
                suggestedWeight = getWeightSuggestionWithAutoRegulation(
                    exercise, s.currentSetIdx, side = pendingSide,
                )?.suggestedWeight,
                restSecondsRemaining = restTimer.remaining.value.takeIf { it > 0 },
                nextExerciseName = exercises.getOrNull(s.currentExerciseIdx + 1)?.name,
                showPostExerciseSheet = s.showPostExerciseSheet,
                showFinishSheet = s.showFinishSheet,
                supersetRound = round,
                isUnilateralSidePending = sidePending,
                completedSidesCount = completedSidesCount,
                pendingUnilateralSide = pendingSide,
                isWarmupPhase = currentStep?.type == WorkoutStepType.WARMUP,
                isMobilityPhase = currentStep?.type in setOf(
                    WorkoutStepType.MOBILITY,
                    WorkoutStepType.MOBILITY_GROUP,
                    WorkoutStepType.MOBILITY_TOTAL,
                ),
            )
        }
        voiceController.cardioTimerActiveProvider = {
            _uiState.value.cardioTimerState?.status in setOf(
                CardioExecutionStatus.RUNNING,
                CardioExecutionStatus.PAUSED,
            )
        }
        voiceController.hapticEnabledProvider = { repository.settings.value.hapticFeedbackEnabled }
        sessionTtsManager.setSpeechRate(repository.settings.value.ttsSpeechRate)
        voiceController.onCommandDetected = { command -> recordVoiceCommand(command); voiceCommandHandler.handleVoiceCommand(command) }
        voiceController.onStageChanged = { stage ->
            updateUiState { state ->
                state.copy(
                    voiceSessionEnabled = if (stage == VoicePipelineStage.FAILED || stage == VoicePipelineStage.DISABLED) false else state.voiceSessionEnabled,
                    voiceSessionState = voiceController.state.value,
                )
            }
        }
        voiceController.onError = {
            updateUiState { it.copy(voiceSessionState = voiceController.state.value) }
        }
        viewModelScope.launch {
            combine(restTimer.remaining, restTimer.recovery) { remaining, recovery ->
                remaining to recovery
            }.collect { (remaining, recovery) ->
                if (voiceController.isEnabled() && _uiState.value.isRestTimerRunning) {
                    voiceController.onRestCountdownTick(remainingSeconds = remaining)
                }
            }
        }
        viewModelScope.launch {
            cardioGpsState.collect { gps ->
                val state = _uiState.value
                val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
                    ?.takeIf { it.isCardio && it.cardioDetails?.requiresGps == true }
                    ?: return@collect
                val expectedKey = cardioGpsSessionKey(exercise.id, state.currentSetIdx)
                if (gps.sessionKey == expectedKey && gps.status != CardioGpsStatus.INACTIVE) {
                    cardioGpsMilestoneNotifier.notifyReached(
                        sessionKey = expectedKey,
                        distanceMeters = gps.distanceMeters,
                        targetDistanceKm = exercise.cardioDetails?.targetDistanceKm,
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.settings
                .map { com.example.kpkn.domain.workout.LiveInputDockEngine.parseLiveInputDockMode(it.preferredLiveInputDockMode) }
                .distinctUntilChanged()
                .collect { mode ->
                    updateUiState { if (it.preferredInputDockMode == mode) it else it.copy(preferredInputDockMode = mode) }
                }
        }
        viewModelScope.launch {
            repository.settings
                .map { Triple(it.weightUnit, it.defaultLoadIncrementKg, it.defaultLoadIncrementLb) }
                .distinctUntilChanged()
                .collect {
                    val state = _uiState.value
                    if (state.session != null) {
                        loadSuggestionController.refreshLoadSuggestions(state)
                    }
                }
        }
        // Fase 4.4: aplicar el flag AEC en caliente al cambiar el setting (solo si la
        // voz está activa; en arranque startListening ya lo aplica vía provider).
        viewModelScope.launch {
            repository.settings
                .map { it.voiceMusicAec }
                .distinctUntilChanged()
                .collect { aec ->
                    if (voiceController.isEnabled()) voiceController.setMusicAec(aec)
                }
        }
        viewModelScope.launch {
            if (!repository.isReady.value) {
                repository.isReady.first { it }
            }
            if (!loadSession()) {
                // Si pasado un momento la sesión sigue sin abrirse, la pantalla pasa a un error con salida (no a una carga infinita).
                // La espera da margen a un programa recién creado que aún no llegó a la lista.
                viewModelScope.launch {
                    kotlinx.coroutines.delay(SESSION_LOAD_FAILURE_GRACE_MS)
                    updateUiState { if (it.session == null) it.copy(sessionLoadFailed = true) else it }
                }
                repository.programs.first { programs -> programs.any { it.id == programId } }
                if (_uiState.value.session == null) {
                    if (loadSession()) applyStoredPacingAlertModeIfNeeded()
                }
            } else {
                applyStoredPacingAlertModeIfNeeded()
            }
        }
    }

    /** «Reintentar» del error de apertura: vuelve a leer la sesión (la pantalla de carga ya no existe; esto es solo la salida del fallo). */
    fun retryLoadSession() {
        if (_uiState.value.isStartingWorkout || _uiState.value.session != null) return
        updateUiState { it.copy(sessionLoadFailed = false, startPersistenceError = null) }
        viewModelScope.launch {
            if (loadSession()) {
                applyStoredPacingAlertModeIfNeeded()
            } else {
                updateUiState { if (it.session == null) it.copy(sessionLoadFailed = true) else it }
            }
        }
    }

    private suspend fun applyStoredPacingAlertModeIfNeeded() {
        val stored = withContext(Dispatchers.IO) {
            appContext.getSharedPreferences("workout_prefs", Context.MODE_PRIVATE)
                .getString("pacing_alert_mode", null)
        } ?: return
        val mode = PacingAlertMode.fromStored(stored)
        if (_uiState.value.pacingAlertMode != mode) {
            pacingController.setPacingAlertMode(mode)
        }
    }

    private suspend fun loadSession(): Boolean {
        if (_uiState.value.isCancellingWorkout || _uiState.value.wasCancelled) return false
        updateUiState { it.copy(isStartingWorkout = true) }
        ongoingWriterReady = false
        var loadSucceeded = false
        val loaded = try {
            restAlertManager.preloadPreferences()
            if (_uiState.value.isCancellingWorkout || _uiState.value.wasCancelled) return false
            sessionHydrator.loadSession().also { loaded ->
                if (loaded) updateUiState { prepareRecordedPerformance(it) }
                loadSucceeded = loaded
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Exception) {
            updateUiState { it.copy(startPersistenceError = error.message ?: "No se pudo preparar la sesión. Reintenta.") }
            false
        } finally {
            ongoingWriterReady = loadSucceeded && repository.ownsOngoingWorkoutWriter(ongoingWriterToken)
            updateUiState { it.copy(isStartingWorkout = false) }
        }
        if (ongoingWriterReady && canRunWorkoutTimers(_uiState.value)) {
            _uiState.value.restModalState?.let(restOrchestrator::restore)
            val state = _uiState.value
            val current = visibleExercises(state)
                .getOrNull(state.currentExerciseIdx)
            state.cardioTimerState?.takeIf { it.setId == null && it.exerciseId == current?.id }?.let { legacy ->
                updateUiState { it.copy(cardioTimerState = legacy.copy(
                    setId = current?.sets?.getOrNull(state.currentSetIdx)?.id,
                    executionStartedAtMs = legacy.executionStartedAtMs.takeIf { value -> value > 0L }
                        ?: (legacy.updatedAtMs - legacy.elapsedSeconds * 1_000L).coerceAtLeast(state.startTimeMs),
                )) }
            }
            current
            ?.takeIf { it.isCardio && it.cardioDetails?.requiresGps == true }
            ?.let(::restoreCardioGpsIfAvailable)
            resumeRestoredMobilityTotalTimerIfNeeded()
            resumeRestoredCardioTimerIfNeeded()
        }
        if (loaded && !sessionStartLogged) {
            sessionStartLogged = true
            val state = _uiState.value
            KpknDiagnosticLogger.registerLiveSession(sessionId, voiceController.isEnabled())
            KpknDiagnosticLogger.event(
                namespace = "workout",
                name = "session_started",
                fields = mapOf(
                    "programId" to programId,
                    "workoutSessionId" to sessionId,
                    "sessionName" to state.session?.name,
                    "plannedExercises" to state.session?.allExercises()?.size,
                    "exerciseCount" to state.session?.allExercises()?.size,
                    "voiceEnabled" to voiceController.isEnabled(),
                ),
                sessionId = sessionId,
            )
        }
        return loaded
    }

    /** Rehydrates a persisted mobility timer after process death and accounts for wall-clock time. */
    fun resumeHostTimers() {
        hostInForeground.set(true)
        if (_uiState.value.session == null || _uiState.value.isStartingWorkout) return
        if (!ongoingWriterReady || !repository.ownsOngoingWorkoutWriter(ongoingWriterToken)) {
            viewModelScope.launch { loadSession() }
            return
        }
        resumeRestoredMobilityTotalTimerIfNeeded()
        resumeRestoredCardioTimerIfNeeded()
    }

    internal fun onOngoingWriterSuperseded() {
        ongoingWriterReady = false
        persistence.cancelPendingWrites()
        cardioStartCountdownJob?.cancel()
        cardioStartCountdownJob = null
        _cardioStartCountdown.value = null
        cardioTimerJob?.cancel()
        mobilityTotalTimerJob?.cancel()
        cardioInfoTickerJob?.cancel()
        pacingController.cancelSessionTimer()
        restTimer.cancelJob()
        cardioHealthProvider.stop()
        onVoiceHostPaused()
    }

    fun notifyHostBackgrounded() {
        hostInForeground.set(false)
    }

    private fun resumeRestoredMobilityTotalTimerIfNeeded() {
        val restored = _uiState.value.mobilityTotalTimerState
            ?.takeIf { it.isRunning }
            ?: return
        val isGlobalTimer = visibleExercises(_uiState.value).any { candidate ->
            WorkoutStepRules.mobilityGlobalTimerKey(candidate.id) == restored.stepKey
        }
        val exercise = visibleExercises(_uiState.value).firstOrNull { candidate ->
            WorkoutStepRules.mobilityTotalStepKey(candidate.id) == restored.stepKey ||
                WorkoutStepRules.mobilityGlobalTimerKey(candidate.id) == restored.stepKey
        } ?: return
        val nowMs = System.currentTimeMillis()
        val endMs = restored.endsAtMs.takeIf { it > 0L }
            ?: (restored.updatedAtMs + restored.remainingSeconds * 1_000L)
        val remaining = ((endMs - nowMs + 999L) / 1_000L).toInt().coerceIn(0, restored.totalSeconds)
        updateUiState { state ->
            state.copy(
                mobilityTotalTimerState = restored.copy(
                    remainingSeconds = remaining,
                    isRunning = remaining > 0,
                    updatedAtMs = nowMs,
                    endsAtMs = endMs,
                ),
            )
        }
        publishMobilityTick(remaining)
        if (remaining <= 0) {
            if (isGlobalTimer) {
                updateUiState { state ->
                    state.copy(
                        mobilityTotalTimerState = restored.copy(
                            remainingSeconds = 0,
                            isRunning = false,
                            updatedAtMs = System.currentTimeMillis(),
                        ),
                    )
                }
                persistOngoingState()
            } else {
                markMobilityTotalComplete(exercise.id)
            }
        } else if (mobilityTotalTimerJob?.isActive != true) {
            launchMobilityTimer(restored.stepKey, exercise.id, isGlobalTimer)
        }
    }

    /** Rehydrates a cardio countdown after process death and accounts for elapsed wall-clock time. */
    private fun resumeRestoredCardioTimerIfNeeded() {
        val restored = _uiState.value.cardioTimerState
            ?.takeIf { it.status == CardioExecutionStatus.RUNNING }
            ?: return
        val updated = CardioTimerEngine.restore(restored, System.currentTimeMillis())
        updateUiState { state -> state.copy(cardioTimerState = updated) }
        publishCardioTick(updated)
        persistOngoingState()
        if (updated.status == CardioExecutionStatus.RUNNING) {
            cardioHealthProvider.start(updated.exerciseId)
            launchCardioInfoTicker(updated.exerciseId)
            launchCardioTimerJob(updated.exerciseId)
            val stateAfter = _uiState.value
            val matchingExercise = visibleExercises(stateAfter).firstOrNull { it.id == updated.exerciseId }
            if (matchingExercise?.cardioDetails?.requiresGps == true &&
                CardioGpsTracker.hasLocationPermission(appContext) &&
                CardioGpsTracker.state.value.status == CardioGpsStatus.INACTIVE
            ) {
                val startedAt = updated.executionStartedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                runCatching {
                    CardioGpsForegroundService.start(
                        appContext,
                        cardioGpsSessionKey(updated.exerciseId, stateAfter.currentSetIdx),
                        startedAt,
                    )
                }
            }
        }
    }

    private fun workoutWidgetsSessionKey(): String = "$programId::$sessionId"

    fun replacementScopeOptions(): List<ReplacementPersistenceScopeV2> {
        val program = repository.getProgramById(programId)
            ?: return listOf(ReplacementPersistenceScopeV2.SESSION_ONLY)
        return WorkoutEditingRules.replacementPersistenceOptions(program, sessionId)
            .filter { it != ReplacementPersistenceScopeV2.MESOCYCLE_MATCHING }
    }
    private fun voiceStructuralPersistencePrompt(
        options: List<ReplacementPersistenceScopeV2>,
    ): String = when {
        ReplacementPersistenceScopeV2.PERMANENT in options ->
            "Serie añadida. Di solo hoy o guardar en el programa."
        else ->
            "Serie añadida. Este cambio solo se guardará hoy."
    }

    private fun voiceStructuralPersistenceSuccess(
        options: List<ReplacementPersistenceScopeV2>,
    ): String = when {
        ReplacementPersistenceScopeV2.PERMANENT in options -> "Serie guardada permanentemente."
        else -> "Cambio guardado solo hoy."
    }


    fun setHeaderWidgetVisibility(
        showRmCalculator: Boolean? = null,
        showRealtimeRings: Boolean? = null,
    ) {
        val current = _uiState.value.headerWidgets
        val updated = current.copy(
            showRmCalculator = showRmCalculator ?: current.showRmCalculator,
            showRealtimeRings = showRealtimeRings ?: current.showRealtimeRings,
        )
        updateUiState { it.copy(headerWidgets = updated) }

        val key = workoutWidgetsSessionKey()
        repository.updateSettings { settings ->
            settings.copy(
                workoutV2HeaderWidgetsBySession = settings.workoutV2HeaderWidgetsBySession + (key to updated),
            )
        }
    }

    fun currentBodyWeight(): Double? = repository.settings.value.userVitals.weight

    fun setCurrentBodyWeight(weight: Double) {
        repository.updateSettings { settings ->
            settings.copy(userVitals = settings.userVitals.copy(weight = weight))
        }
    }

    fun canonicalExerciseKey(exercise: Exercise): String = exercise.resolvedCanonicalExerciseId()

    private fun inferDefaultLoadModeFromCatalog(exercise: Exercise): LoadModeV2 {
        val info = catalogInfoForExercise(exercise) ?: return LoadModeV2.LOAD
        val equipment = info.equipment?.lowercase().orEmpty()
        val name = exercise.name.lowercase()
        return when {
            equipment.contains("peso corporal") || equipment.contains("bodyweight") || equipment.contains("calistenia") -> LoadModeV2.BODYWEIGHT
            equipment.contains("asist") || name.contains("asist") || equipment.contains("assisted") || name.contains("assisted") -> LoadModeV2.ASSISTED
            else -> LoadModeV2.LOAD
        }
    }

    private fun Session.sanitizeSessionLoadModes(): Session {
        val transform: (Exercise) -> Exercise = { exercise ->
            val defaultMode = inferDefaultLoadModeFromCatalog(exercise)
            exercise.copy(
                sets = exercise.sets.map { set ->
                    if (set.loadModeV2 == null) set.copy(loadModeV2 = defaultMode) else set
                }
            )
        }
        return copy(
            exercises = exercises.map(transform),
            parts = parts.map { part -> part.copy(exercises = part.exercises.map(transform)) },
            sessionB = sessionB?.sanitizeSessionLoadModes(),
            sessionC = sessionC?.sanitizeSessionLoadModes(),
            sessionD = sessionD?.sanitizeSessionLoadModes(),
        )
    }

    private fun catalogInfoForExercise(exercise: Exercise): ExerciseMuscleInfo? {
        return com.example.kpkn.data.exercises.resolveCatalogExerciseInfo(
            catalogConfigurationId = exercise.catalogConfigurationId,
            exerciseDbId = exercise.exerciseDbId,
            exerciseId = exercise.exerciseId,
            exerciseName = exercise.name,
        )
    }

    private fun catalogInfoForCompletedExercise(exercise: CompletedExercise): ExerciseMuscleInfo? {
        return com.example.kpkn.data.exercises.resolveCatalogExerciseInfo(
            catalogConfigurationId = exercise.catalogConfigurationId,
            exerciseDbId = exercise.exerciseDbId,
            exerciseId = exercise.exerciseId,
            exerciseName = exercise.exerciseName,
        )
    }

    fun dominantMuscleGroupFor(exercise: Exercise): String? {
        val info = catalogInfoForExercise(exercise) ?: return null
        val involvedMuscles = com.example.kpkn.domain.exercises.ExerciseMuscleResolver
            .effectiveMusclesForVolume(exercise, catalogExerciseIndex())
        val dominant = involvedMuscles
            .filter { resolveMuscleVolumeContribution(it, capAtOne = false) > 0.0 }
            .maxByOrNull { involvement ->
                resolveMuscleVolumeContribution(involvement, capAtOne = false) + when (involvement.role) {
                    MuscleRole.PRIMARY -> 1.0
                    MuscleRole.SECONDARY -> 0.45
                    MuscleRole.STABILIZER -> 0.20
                    MuscleRole.NEUTRALIZER -> 0.10
                }
            }
            ?: involvedMuscles.firstOrNull()
            ?: return null
        return VolumeCalculator.normalizeCanonicalMuscleGroup(dominant.muscle, dominant.emphasis)
    }

    private fun defaultContextProfileForExercise(exercise: Exercise): WorkoutContextProfile = tagsContextController.defaultContextProfileForExercise(exercise)


    private fun hydrateContextProfiles(
        exercises: List<Exercise>,
        resumedState: OngoingWorkoutState?,
    ): Pair<Map<String, WorkoutContextProfile>, Map<String, String>> = tagsContextController.hydrateContextProfiles(exercises, resumedState)


    fun profilesForExercise(exercise: Exercise): List<WorkoutContextProfile> = tagsContextController.profilesForExercise(exercise)


    fun activeContextProfile(exerciseId: String): WorkoutContextProfile? = tagsContextController.activeContextProfile(exerciseId)


    fun setActiveContextProfile(exerciseId: String, profileId: String) = tagsContextController.setActiveContextProfile(exerciseId, profileId)


    fun upsertContextProfile(
        exercise: Exercise,
        profile: WorkoutContextProfile,
        makeActive: Boolean = true,
    ) = tagsContextController.upsertContextProfile(exercise, profile, makeActive)


    // ─── Tag CRUD (new multi-tag system) ──────────────────────────────────────

    fun createTag(exerciseId: String, name: String, setup: TagSetupInput? = null): CreateTagResult =
        tagsContextController.createTag(exerciseId, name, setup)

    fun upsertWorkoutTag(tag: WorkoutTag) = repository.upsertWorkoutTag(tag)

    fun adoptUntaggedHistory(exerciseId: String, tagId: String) =
        tagsContextController.adoptUntaggedHistory(exerciseId, tagId)

    fun rejectUntaggedAdoption(exerciseId: String, newTagId: String) =
        tagsContextController.rejectUntaggedAdoption(exerciseId, newTagId)

    fun resetTagHistory(exerciseId: String, tagId: String) =
        tagsContextController.resetTagHistory(exerciseId, tagId)

    fun upsertTagSetup(exerciseId: String, tagId: String, setup: TagSetupInput, makeActive: Boolean = true) =
        tagsContextController.upsertTagSetup(exerciseId, tagId, setup, makeActive = makeActive)

    fun profileForTag(exerciseId: String, tagId: String): WorkoutContextProfile? =
        tagsContextController.profileForTag(exerciseId, tagId)


    fun deleteTag(exerciseId: String, tagId: String) = tagsContextController.deleteTag(exerciseId, tagId)


    fun renameTag(exerciseId: String, tagId: String, newName: String, machineBrand: String? = null): RenameTagResult =
        tagsContextController.renameTag(exerciseId, tagId, newName, machineBrand)


    fun toggleMainTagActive(exerciseId: String, tagId: String) {
        tagsContextController.toggleMainTagActive(exerciseId, tagId)
    }

    fun selectMainTag(exerciseId: String, tagId: String) = tagsContextController.selectMainTag(exerciseId, tagId)

    fun lastLoadLabelForTag(exercise: Exercise, tag: WorkoutTag): String {
        val keys = identityKeysForExercise(exercise)
        val configId = sharedLoadConfigurationId(exercise)
        val logs = mergeWorkoutLogsForKeys(historyByExerciseDbId.value, keys)
        val allTags = tagsForExercise(exercise.id)
        val brand = profileForTag(exercise.id, tag.id)?.machineBrand
        return WorkoutTagLastLoad.label(
            tag = tag,
            currentSessionSetsNewestLast = currentSessionSetsNewestLast(exercise.id),
            historicalLogsNewestFirst = logs,
            matchingExercise = { log -> LiveSetHistoryResolver.matchingCompletedExercise(log, keys, configId) },
            allTags = allTags.ifEmpty { listOf(tag) },
            activeMachineBrand = brand,
        )
    }

    internal fun tagProgressionHint(exercise: Exercise): RelatorTagProgressHint? {
        val tags = tagsForExercise(exercise.id)
        if (tags.size < TagProgressionAnalyzer.MIN_COMPARABLE_TAGS) return null
        val keys = identityKeysForExercise(exercise)
        val logs = mergeWorkoutLogsForKeys(historyByExerciseDbId.value, keys)
        val series = tags.map { tag ->
            val e1rmsOldestFirst = logs.asReversed().mapNotNull { log ->
                val completed = matchingCompletedExercise(log, keys) ?: return@mapNotNull null
                if (!WorkoutTagResolver.logMatchesTag(log, completed, tag, tags)) return@mapNotNull null
                completed.sets
                    .filter { set ->
                        !set.isWarmup &&
                            !set.skipped &&
                            com.example.kpkn.domain.workout.CompletedSetLoadSemantics.supportsEstimatedOneRm(set) &&
                            (com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(set) ?: 0.0) > 0 &&
                            set.reps > 0
                    }
                    .maxOfOrNull { set -> StrengthModel.estimate1RM(set) }
                    ?.takeIf { it > 0.0 }
            }
            TagProgressionAnalyzer.TagSeries(
                tagId = tag.id,
                tagName = tag.name,
                sessionE1rmsOldestFirst = e1rmsOldestFirst,
            )
        }
        val insight = TagProgressionAnalyzer.bestProgressTag(series) ?: return null
        return RelatorTagProgressHint(tagName = insight.tagName)
    }

    fun historyForTag(exercise: Exercise, tag: WorkoutTag, limit: Int = 8): List<ExerciseHistoryEntry> {
        val safeLimit = limit.coerceAtLeast(0)
        if (safeLimit == 0) return emptyList()
        val keys = identityKeysForExercise(exercise)
        val configId = sharedLoadConfigurationId(exercise)
        val allTags = tagsForExercise(exercise.id).ifEmpty { listOf(tag) }
        val activeBrand = profileForTag(exercise.id, tag.id)?.machineBrand
        val logs = LiveSetHistoryResolver.sortLogsNewestFirst(
            mergeWorkoutLogsForKeys(historyByExerciseDbId.value, keys),
        )
        val currentSets = currentSessionSetsNewestLast(exercise.id)
            .filter { set ->
                !set.isWarmup && LiveSetHistoryResolver.setMatchesTagStrictInCurrentSession(
                    set = set,
                    tag = tag,
                    allTags = allTags,
                    activeMachineBrand = activeBrand,
                )
            }
        val today = if (currentSets.isNotEmpty()) {
            listOf(
                ExerciseHistoryEntry(
                    date = java.time.LocalDate.now().toString(),
                    sets = currentSets.toList(),
                    e1rm = null,
                    tag = tag.name,
                ),
            )
        } else {
            emptyList()
        }
        val historical = logs.mapNotNull { log ->
            val ex = LiveSetHistoryResolver.matchingCompletedExercise(log, keys, configId) ?: return@mapNotNull null
            if (!WorkoutTagResolver.logMatchesTag(log, ex, tag, allTags)) {
                return@mapNotNull null
            }
            val logTagName = WorkoutTagResolver.lookupLogTagName(log, ex)
            val logTagId = WorkoutTagResolver.lookupLogTagId(log, ex)
            val taggedSets = ex.sets.filter { set ->
                LiveSetHistoryResolver.setMatchesTagStrict(
                    set = set,
                    tag = tag,
                    allTags = allTags,
                    logExerciseTag = logTagName,
                    logExerciseTagId = logTagId,
                    activeMachineBrand = activeBrand,
                )
            }
            if (taggedSets.isEmpty()) return@mapNotNull null
            val best1rm = taggedSets
                .filter { s ->
                    !s.isWarmup &&
                        !s.skipped &&
                        com.example.kpkn.domain.workout.CompletedSetLoadSemantics.supportsEstimatedOneRm(s) &&
                        (com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(s) ?: 0.0) > 0 &&
                        s.reps > 0
                }
                .maxOfOrNull { s -> StrengthModel.estimate1RM(s) }
                ?.takeIf { it.isFinite() && it > 0.0 }
            ExerciseHistoryEntry(
                date = log.date,
                sets = taggedSets,
                e1rm = best1rm,
                catalogConfigurationId = ex.catalogConfigurationId,
                tag = tag.name,
            )
        }.take(safeLimit)
        return today + historical
    }

    fun addSubTag(exerciseId: String, tagId: String, name: String, category: SubTagCategory) = tagsContextController.addSubTag(exerciseId, tagId, name, category)


    fun removeSubTag(exerciseId: String, tagId: String, subTagId: String) = tagsContextController.removeSubTag(exerciseId, tagId, subTagId)


    fun toggleSubTagActive(exerciseId: String, subTagId: String) = tagsContextController.toggleSubTagActive(exerciseId, subTagId)

    fun toggleSubTagForSet(setKey: String, subTagId: String) = tagsContextController.toggleSubTagForSet(setKey, subTagId)


    fun clearAllTags(exerciseId: String) = tagsContextController.clearAllTags(exerciseId)


    fun tagsForExercise(exerciseId: String): List<WorkoutTag> = tagsContextController.tagsForExercise(exerciseId)


    fun activeMainTags(exerciseId: String): List<WorkoutTag> = tagsContextController.activeMainTags(exerciseId)


    fun activeSubTags(exerciseId: String): List<WorkoutSubTag> = tagsContextController.activeSubTags(exerciseId)


    /**
     * Auto-migrate legacy WorkoutContextProfile → WorkoutTag
     */
    private fun migrateContextProfilesToTags(
        profiles: Map<String, WorkoutContextProfile>,
        exerciseKey: String,
    ): List<WorkoutTag> = tagsContextController.migrateContextProfilesToTags(profiles, exerciseKey)


    private fun inferUnitMode(exercise: Exercise, set: ExerciseSet): UnitModeV2 =
        set.resolveUnitModeV2(exercise.trainingMode)

    private fun inferLoadMode(set: ExerciseSet): LoadModeV2 = set.loadModeV2 ?: LoadModeV2.LOAD

    private fun effectiveLoadModeForExercise(exercise: Exercise, setIdx: Int? = null): LoadModeV2 {
        val state = _uiState.value
        val activeTagToken = activeLoadTagId(state, exercise.id) ?: state.exerciseTags[exercise.id]
        if (setIdx != null) {
            resolvePersistedLoadModeForSet(
                exerciseId = exercise.id,
                setIdx = setIdx,
                tagId = activeTagToken,
                persistedLoadModeBySet = state.persistedLoadModeBySet,
                persistedLoadModeByExercise = state.persistedLoadModeByExercise,
            )?.let { return it }
        } else {
            val exKey = workoutExerciseContextKey(exercise.id, activeTagToken)
            state.persistedLoadModeByExercise[exKey]?.let { return it }
        }
        val plannedSet = setIdx?.let { exercise.sets.getOrNull(it) }
        return plannedSet?.let(::inferLoadMode)
            ?: exercise.sets.firstOrNull()?.let(::inferLoadMode)
            ?: LoadModeV2.LOAD
    }

    private fun inferPlannedTarget(set: ExerciseSet, unitMode: UnitModeV2): Double? = when (unitMode) {
        UnitModeV2.TIME -> set.plannedTargetV2 ?: set.targetDuration?.toDouble()
        UnitModeV2.DISTANCE -> set.plannedTargetV2 ?: set.targetReps?.toDouble()
        UnitModeV2.REPS -> set.plannedRepAnchor()?.toDouble() ?: set.plannedTargetV2
        UnitModeV2.CUSTOM -> set.plannedTargetV2 ?: set.targetReps?.toDouble() ?: set.targetDuration?.toDouble()
    }

    private fun inferPlannedIntensity(set: ExerciseSet): Double? = when {
        set.isFailure || set.intensityMode == IntensityMode.FAILURE -> null
        set.targetRPE != null -> set.targetRPE
        set.targetRIR != null -> (10 - set.targetRIR).toDouble()
        else -> null
    }

    private fun globalPerformanceKey(entry: SetEntryV2): String = entry.resolvedCanonicalExerciseId()

    private fun evaluateSetEntryV3(entry: SetEntryV2, actualIntensityMode: IntensityMode? = null): WorkoutPerformanceHomologationEngine.EvaluationResult {
        val previousContext = _uiState.value.contextualPerformanceCache[entry.contextKey]
            ?: repository.getContextPerformanceState(entry.contextKey)
        val previousGlobal = _uiState.value.globalPerformanceCache[globalPerformanceKey(entry)]
            ?: repository.getGlobalPerformanceState(globalPerformanceKey(entry))
        val result = WorkoutPerformanceHomologationEngine.evaluate(
            entry = entry,
            previous = previousContext,
            previousGlobal = previousGlobal,
            actualIntensityMode = actualIntensityMode,
        )
        val canonicalId = entry.resolvedCanonicalExerciseId()
        val rangeData = performanceRangeStore.getCached(canonicalId)
        val homologatedWithRange = if (rangeData != null && rangeData.ermMax > rangeData.ermMin) {
            result.homologated.copy(
                ermRangeMin = rangeData.ermMin,
                ermRangeMax = rangeData.ermMax,
            )
        } else {
            result.homologated
        }
        performanceRangeStore.prefetchIfMissing(canonicalId, viewModelScope)
        return result.copy(homologated = homologatedWithRange)
    }

    fun computeSetOutcomeV2(entry: SetEntryV2): SetOutcomeV2 = evaluateSetEntryV3(entry).outcome

    fun suggestNextLoadV2(entry: SetEntryV2): WeightSuggestion? {
        val previousContext = _uiState.value.contextualPerformanceCache[entry.contextKey]
            ?: repository.getContextPerformanceState(entry.contextKey)
        val previousGlobal = _uiState.value.globalPerformanceCache[globalPerformanceKey(entry)]
            ?: repository.getGlobalPerformanceState(globalPerformanceKey(entry))
        val outcome = WorkoutPerformanceHomologationEngine.evaluate(
            entry = entry,
            previous = previousContext,
            previousGlobal = previousGlobal,
        ).outcome
        val load = outcome.suggestedNextLoad ?: return null
        val reason = outcome.suggestionReason ?: "Sugerencia contextual"
        return WeightSuggestion(suggestedWeight = load, reason = reason)
    }

    /**
     * Lifecycle-safe command boundary for live workout actions.  Composables
     * must not own recorder coroutines: their remembered scope is cancelled
     * when the pager/finish sheet leaves composition, which used to surface
     * the literal "The coroutine scope left the composition" failure.
     */
    private val _saveFailureRetry = MutableStateFlow<(() -> Unit)?>(null)
    /** Reintento del último registro que no se pudo guardar; mientras no sea nulo se muestra «No se pudo guardar». */
    val saveFailureRetry: StateFlow<(() -> Unit)?> = _saveFailureRetry.asStateFlow()
    fun dismissSaveFailure() { _saveFailureRetry.value = null }

    fun launchWorkoutCommand(command: suspend () -> Unit) {
        viewModelScope.launch {
            command()
        }
    }

    suspend fun recordSetV2(
        weight: Double,
        value: Double,
        intensity: Double?,
        advanced: SetAdvancedFeedback = SetAdvancedFeedback(),
        loadMode: LoadModeV2? = null,
        unitMode: UnitModeV2? = null,
        bodyWeight: Double? = null,
        side: String? = null,
        tagId: String? = null,
        setupId: String? = null,
        machineBrand: String? = null,
        amrapOverride: Boolean = false,
        setIdxOverride: Int? = null,
        expectedExerciseId: String? = null,
        expectedSetIdx: Int? = null,
        expectedSide: String? = null,
        expectedSourceRef: com.example.kpkn.data.models.WorkoutSetExecutionRef? = null,
        expectedActiveTagIds: List<String>? = null,
    ): RecordSetResult {
        // Once finish owns the session, no new record can enter the recorder.
        // An already-running record is allowed to complete and is awaited by
        // WorkoutFinishController before it snapshots the log.
        if (!canStartWorkoutRecording(_uiState.value)) return RecordSetResult.Rejected("El entreno está cerrándose.")
        lastRelatorLoadUndo = null
        val exercise = visibleExercises(_uiState.value).getOrNull(_uiState.value.currentExerciseIdx)
        val result = try {
            setRecorder.record(
                weight = weight,
                value = value,
                intensity = intensity,
                advanced = advanced,
                loadMode = loadMode,
                unitMode = unitMode,
                bodyWeight = bodyWeight,
                side = side,
                tagId = tagId,
                setupId = setupId,
                machineBrand = machineBrand,
                amrapOverride = amrapOverride,
                setIdxOverride = setIdxOverride,
                expectedExerciseId = expectedExerciseId,
                expectedSetIdx = expectedSetIdx,
                expectedSide = expectedSide,
                expectedSourceRef = expectedSourceRef,
                expectedActiveTagIds = expectedActiveTagIds,
            )
        } catch (error: Exception) {
            KpknDiagnosticLogger.event(
                namespace = "workout",
                name = "set_persistence_failed",
                fields = mapOf(
                    "programId" to programId,
                    "workoutSessionId" to sessionId,
                    "exerciseId" to exercise?.id,
                    "setIndex" to (expectedSetIdx ?: _uiState.value.currentSetIdx),
                    "exceptionType" to error.javaClass.name,
                    "exceptionMessage" to error.message,
                ),
                sessionId = sessionId,
            )
            if (error is kotlinx.coroutines.CancellationException) throw error
            RecordSetResult.PersistenceFailed(error)
        }
        if (result is RecordSetResult.PersistenceFailed) {
            // «No se pudo guardar» (prototipo 02): «Reintentar» repite este mismo registro; el borrador sigue en la serie.
            _saveFailureRetry.value = {
                _saveFailureRetry.value = null
                launchWorkoutCommand {
                    recordSetV2(weight, value, intensity, advanced, loadMode, unitMode, bodyWeight, side, tagId, setupId, machineBrand,
                        amrapOverride, setIdxOverride, expectedExerciseId, expectedSetIdx, expectedSide, expectedSourceRef)
                }
            }
        }
        val committedKey = when (result) {
            is RecordSetResult.Created -> result.setKey
            is RecordSetResult.Updated -> result.setKey
            else -> null
        }
        if (committedKey != null && !_uiState.value.isCancellingWorkout && !_uiState.value.wasCancelled) {
            val committedSet = repository.ongoingWorkout.value?.takeIf {
                it.programId == programId && it.session.id == sessionId && it.startTime == _uiState.value.startTimeMs
            }?.completedSets?.get(committedKey)
            if (committedSet != null && _uiState.value.completedSets[committedKey] != committedSet) {
                try { loadSession() } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { showWorkoutToast("La serie quedó guardada. Reabre la sesión para recuperar la pantalla.") }
            }
        }
        val afterCount = _uiState.value.completedSets.size
        if (result.succeeded) {
            (expectedExerciseId ?: exercise?.id)?.let { recordedExerciseId ->
                markVoiceHistoryRegistered(
                    recordedExerciseId,
                    expectedSetIdx ?: _uiState.value.currentSetIdx,
                    expectedSide ?: side,
                )
            }
            KpknDiagnosticLogger.event(
                namespace = "workout",
                name = "set_recorded",
                fields = mapOf(
                    "programId" to programId,
                    "workoutSessionId" to sessionId,
                    "exerciseId" to exercise?.id,
                    "exerciseName" to exercise?.name,
                    "setIndex" to (expectedSetIdx ?: _uiState.value.currentSetIdx),
                    "side" to (expectedSide ?: side),
                    "weight" to weight,
                    "weightKg" to weight,
                    "value" to value,
                    "reps" to value.takeIf { unitMode != UnitModeV2.TIME },
                    "timeSec" to value.takeIf { unitMode == UnitModeV2.TIME },
                    "intensity" to intensity,
                    "rpe" to intensity,
                    "completedSetCount" to afterCount,
                    "source" to if (voiceController.isEnabled()) "voice" else "manual_ui",
                    "failedSet" to advanced.isFailedSet,
                    "executionError" to advanced.executionError,
                ),
                sessionId = sessionId,
            )
            KpknDiagnosticLogger.event(
                namespace = "workout",
                name = "set_persistence_succeeded",
                fields = mapOf(
                    "programId" to programId,
                    "workoutSessionId" to sessionId,
                    "exerciseId" to exercise?.id,
                    "setIndex" to (expectedSetIdx ?: _uiState.value.currentSetIdx),
                    "side" to (expectedSide ?: side),
                ),
                sessionId = sessionId,
            )
        }
        return result
    }

    /**
     * Removes an execution-error record and returns the cursor to that exact
     * working step. This is intentionally an undo, not an edit: AUGE/history
     * must not retain a failed placeholder once the athlete reverts it.
     */
    fun revertExecutionError(
        exerciseId: String,
        setIdx: Int,
        side: String? = null,
    ) {
        if (!canMutateLivePlan()) return
        val key = buildCompletedSetKey(exerciseId, setIdx, side)
        val state = _uiState.value
        val recorded = state.completedSets[key] ?: return
        val isExecutionError = recorded.isFailedSet ||
            recorded.failureReason == "execution_error" ||
            recorded.recordedPayloadV3?.executionError == true
        if (!isExecutionError) return
        val exerciseIdx = visibleExercises(state).indexOfFirst { it.id == exerciseId }
            .takeIf { it >= 0 } ?: return
        val exercise = visibleExercises(state).getOrNull(exerciseIdx) ?: return
        val restoredStepKey = WorkoutStepRules.workingStepKey(exerciseId, setIdx, side)
        val current = state
        val nowMs = System.currentTimeMillis()
        val updatedCalibrations = current.calibrationDecisions.map { decision ->
            if (decision.sourceSetId == recorded.id &&
                decision.status != com.example.kpkn.data.models.CalibrationStatus.SUPERSEDED
            ) {
                decision.copy(
                    status = com.example.kpkn.data.models.CalibrationStatus.SUPERSEDED,
                    resolvedAt = nowMs,
                )
            } else {
                decision
            }
        }
        val candidate = current.copy(
                completedSets = current.completedSets - key,
                calibrationDecisions = updatedCalibrations,
                setAdvancedFeedback = current.setAdvancedFeedback - key,
                planDeviations = current.planDeviations.filterNot {
                    it.exerciseId == exerciseId && it.setIdx == setIdx
                },
                currentExerciseIdx = exerciseIdx,
                currentSetIdx = setIdx,
                activeStepKey = restoredStepKey,
                editingState = buildEditingStateForPosition(
                    completedSets = current.completedSets - key,
                    exercise = exercise,
                    setIdx = setIdx,
                    preferredSide = side,
                ),
                pendingRestSuggestion = null,
                restModalState = null,
                isRestTimerRunning = false,
                showExecutionErrorDiscomfortSheet = false,
                showPostExerciseSheet = false,
                showFinishSheet = false,
                isComplete = false,
                setJustLoggedKey = current.setJustLoggedKey.takeUnless { it == key },
                lastSetOutcomeV2 = null,
                lastHomologatedResultV3 = null,
                imbalanceNotice = null,
            )
        commitLiveMutation(state, candidate) { stopRestTimer(); clearDraftForSet(exerciseId, setIdx, side) }
    }

    fun checkPaceCoachAlert() = pacingController.checkPaceCoachAlert()

    fun checkLocalBudgetGuide(
        scopeKey: String,
        scopeLabel: String,
        progress: Float,
        isExerciseScope: Boolean,
    ) = pacingController.checkLocalBudgetGuide(scopeKey, scopeLabel, progress, isExerciseScope)

    fun ensureLocalBudgetStart(scopeKey: String) {
        if (scopeKey.isBlank() || scopeKey in _uiState.value.localBudgetStartedAtMs) return
        updateUiState {
            it.copy(localBudgetStartedAtMs = it.localBudgetStartedAtMs + (scopeKey to System.currentTimeMillis()))
        }
        persistOngoingState()
    }

    private fun adjustRestTimeForPace(baseSeconds: Int) = pacingController.adjustRestTimeForPace(baseSeconds)

    // ─── Navigation ───────────────────────────────────────────────────────────

    private fun sessionForActiveMode(base: Session, mode: WeekVariant): Session = when (mode) {
        WeekVariant.A -> base
        WeekVariant.B -> base.sessionB ?: base
        WeekVariant.C -> base.sessionC ?: base
        WeekVariant.D -> base.sessionD ?: base
    }

    private fun Session.normalizeSupersetsForWorkout(): Session =
        SupersetRules.normalizeSession(this).copy(
            sessionB = sessionB?.let(SupersetRules::normalizeSession),
            sessionC = sessionC?.let(SupersetRules::normalizeSession),
            sessionD = sessionD?.let(SupersetRules::normalizeSession),
        )

    /**
     * Returns true when a set slot is filled, accounting for bilateral (single key)
     * and unilateral (paired _L / _R keys) plus single-side (only L or only R).
     */
    fun isSetDone(completedSets: Map<String, CompletedSet>, exerciseId: String, setIdx: Int, isUnilateral: Boolean): Boolean {
        val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId }
            ?: _uiState.value.session?.allExercises()?.firstOrNull { it.id == exerciseId }
        if (exercise != null) return exercise.isSetDone(completedSets, setIdx)
        val sides = if (isUnilateral) listOf("L", "R") else listOf("B")
        return isSetDoneWithSides(completedSets, exerciseId, setIdx, sides)
    }

    private fun buildCompletedSetKey(exerciseId: String, setIdx: Int, side: String?): String = when (side) {
        "left" -> "${exerciseId}_${setIdx}_L"
        "right" -> "${exerciseId}_${setIdx}_R"
        else -> "${exerciseId}_${setIdx}"
    }

    private fun counterpartSide(side: String): String = if (side == "left") "right" else "left"

    private fun buildEditingStateForPosition(
        completedSets: Map<String, CompletedSet>,
        exercise: Exercise?,
        setIdx: Int,
        preferredSide: String? = null,
    ): WorkoutEditingState? = WorkoutEditingRules.buildEditingState(
        completedSets = completedSets,
        exercise = exercise,
        setIdx = setIdx,
        preferredSide = preferredSide,
    )

    /** Card callbacks carry catalog identity because replacement deliberately retains the session-slot ID. */
    internal fun updateSetDraftFromExercise(
        sourceExercise: Exercise,
        setIdx: Int,
        side: String? = null,
        draft: WorkoutSetDraft,
    ) {
        val current = visibleExercises(_uiState.value).firstOrNull { it.id == sourceExercise.id }
        if (!workoutSetDraftSourceIsCurrent(current, sourceExercise, setIdx)) return
        updateSetDraft(sourceExercise.id, setIdx, side, draft)
    }

    fun updateSetDraft(
        exerciseId: String,
        setIdx: Int,
        side: String? = null,
        draft: WorkoutSetDraft,
    ) {
        val currentState = _uiState.value
        val tagId = activeLoadTagId(currentState, exerciseId)
        val key = workoutSetKey(exerciseId, setIdx, side)
        val fallbackKey = if (side != null) workoutSetKey(exerciseId, setIdx) else null
        val taggedKey = tagScopedWorkoutSetDraftKey(key, tagId)
        val taggedFallbackKey = fallbackKey?.let { tagScopedWorkoutSetDraftKey(it, tagId) }
        val stampedDraft = draft.copy(tagId = tagId)
        val previousDraft = currentState.setDrafts[taggedKey]
            ?: currentState.setDrafts[key]?.takeIf { it.tagId == tagId || it.tagId == null }
            ?: taggedFallbackKey?.let(currentState.setDrafts::get)
            ?: fallbackKey?.let(currentState.setDrafts::get)?.takeIf { it.tagId == tagId || it.tagId == null }
        updateUiState { state ->
            state.copy(
                setDrafts = if (stampedDraft.isDirty) {
                    val saved = stampedDraft.copy(updatedAtMs = System.currentTimeMillis())
                    state.setDrafts + (key to saved) + (taggedKey to saved)
                } else {
                    state.setDrafts
                        .minus(key)
                        .minus(taggedKey)
                        .let { map -> fallbackKey?.let(map::minus) ?: map }
                        .let { map -> taggedFallbackKey?.let(map::minus) ?: map }
                },
            )
        }
        if (draft.loadMode != null && draft.loadMode != previousDraft?.loadMode) {
            persistLoadModeToProfile(exerciseId, draft.loadMode)
        }
        // Debounce only for keystroke drafts — structural events use immediate=true default.
        persistOngoingState(immediate = false)
    }

    private fun persistLoadModeToProfile(exerciseId: String, loadMode: LoadModeV2) {
        val state = _uiState.value
        val profileId = state.activeContextProfileByExerciseId[exerciseId] ?: return
        val profile = state.contextProfilesV3[profileId] ?: return
        if (profile.loadMode == loadMode) return
        val updated = profile.copy(
            loadMode = loadMode,
            lastUsedAtIso = java.time.Instant.now().toString(),
        )
        repository.upsertContextProfile(updated)
        updateUiState {
            it.copy(contextProfilesV3 = it.contextProfilesV3 + (updated.id to updated))
        }
    }

    fun getSetDraft(
        exerciseId: String,
        setIdx: Int,
        side: String? = null,
    ): WorkoutSetDraft? {
        val state = _uiState.value
        val tagId = activeLoadTagId(state, exerciseId)
        fun currentFor(key: String): WorkoutSetDraft? =
            state.setDrafts[tagScopedWorkoutSetDraftKey(key, tagId)]
                ?: state.setDrafts[key]?.takeIf { it.tagId == tagId || it.tagId == null }
        val exact = currentFor(workoutSetKey(exerciseId, setIdx, side))
        if (exact != null) return exact

        if (side != null) {
            return currentFor(workoutSetKey(exerciseId, setIdx))
        }

        return listOfNotNull(
            currentFor(workoutSetKey(exerciseId, setIdx)),
            currentFor(workoutSetKey(exerciseId, setIdx, "left")),
            currentFor(workoutSetKey(exerciseId, setIdx, "right")),
        ).maxByOrNull { it.updatedAtMs }
    }

    private fun activeLoadTagId(state: WorkoutUiState, exerciseId: String): String? =
        state.activeTagsByExercise[exerciseId]?.firstOrNull()
            ?: visibleExercises(state).firstOrNull { it.id == exerciseId }?.workoutTagId

    private fun switchSetDraftTagContext(exerciseId: String, fromTagId: String?, toTagId: String?) {
        updateUiState { state ->
            state.copy(setDrafts = switchWorkoutSetDraftTagContext(
                state.setDrafts, exerciseId, fromTagId, toTagId,
            ))
        }
    }

    /**
     * Aplica el resultado revisado del analizador al borrador de la serie pendiente de ese vídeo. No registra la serie: eso sigue
     * siendo un paso aparte, y una serie ya registrada no se reescribe desde aquí.
     */
    fun applyReviewedAnalysis(delivery: ReviewedAnalysisDelivery) {
        val key = videoAnalysisBySetKey.value.entries
            .firstOrNull { it.value.mediaId == delivery.mediaId }
            ?.key ?: return
        if (_uiState.value.completedSets.containsKey(key)) return
        val parsed = parseCompletedSetKey(key) ?: return
        val current = getSetDraft(parsed.exerciseId, parsed.setIdx, parsed.side) ?: WorkoutSetDraft()
        updateSetDraft(
            exerciseId = parsed.exerciseId,
            setIdx = parsed.setIdx,
            side = parsed.side,
            draft = current.copy(
                valueText = delivery.complete.toString(),
                partialReps = delivery.partial.coerceAtLeast(0),
                isDirty = true,
            ),
        )
        showWorkoutToast("Resultado incorporado al borrador. Aún no registra la serie.")
    }

    fun beginEditingSet(
        exerciseId: String,
        setIdx: Int,
        side: String? = null,
    ) {
        val state = _uiState.value
        val exercises = visibleExercises(state)
        val exerciseIdx = exercises.indexOfFirst { it.id == exerciseId }
        val exercise = exercises.getOrNull(exerciseIdx) ?: return
        val editingState = buildEditingStateForPosition(
            completedSets = state.completedSets,
            exercise = exercise,
            setIdx = setIdx,
            preferredSide = side,
        ) ?: return
        updateUiState {
            it.copy(
                currentExerciseIdx = exerciseIdx,
                currentSetIdx = editingState.setIdx,
                activeStepKey = WorkoutStepRules.workingStepKey(exerciseId, setIdx, side),
                pendingRestSuggestion = null,
                restModalState = null,
                editingState = editingState,
            )
        }
        persistOngoingState()
    }

    fun endEditingSet() {
        updateUiState { it.copy(editingState = null) }
        persistOngoingState()
    }

    fun discardSetDraft(
        exerciseId: String,
        setIdx: Int,
        side: String? = null,
    ) {
        clearDraftForSet(exerciseId, setIdx, side)
        persistOngoingState()
    }

    fun discardAllDraftsForSet(
        exerciseId: String,
        setIdx: Int,
    ) {
        clearDraftForSet(exerciseId, setIdx, null)
        clearDraftForSet(exerciseId, setIdx, "left")
        clearDraftForSet(exerciseId, setIdx, "right")
        persistOngoingState()
    }

    fun editingState(): WorkoutEditingState? = _uiState.value.editingState

    fun startVoiceInput(
        exerciseId: String,
        setIdx: Int,
        side: String?,
        isTimeMode: Boolean,
        isUnilateral: Boolean,
    ) = voiceCommandHandler.startVoiceInput(exerciseId, setIdx, side, isTimeMode, isUnilateral)


    fun cancelVoiceInput() = voiceCommandHandler.cancelVoiceInput()


    fun showVoiceError(exerciseId: String, setIdx: Int, side: String?, message: String) =
        voiceCommandHandler.showVoiceError(exerciseId, setIdx, side, message)


    fun consumeVoiceAppliedMessage(exerciseId: String, setIdx: Int, side: String?) =
        voiceCommandHandler.consumeVoiceAppliedMessage(exerciseId, setIdx, side)


    fun confirmVoiceInput(
        exerciseId: String,
        setIdx: Int,
        side: String?,
        isTimeMode: Boolean,
        baseIntensityMode: IntensityMode?,
    ) {
        val confirmation = _uiState.value.voiceUiState as? WorkoutVoiceUiState.Confirmation
        voiceCommandHandler.confirmVoiceInput(exerciseId, setIdx, side, isTimeMode, baseIntensityMode)
        val applied = _uiState.value.voiceUiState as? WorkoutVoiceUiState.Applied
        if (confirmation != null && applied != null &&
            applied.exerciseId == exerciseId && applied.setIdx == setIdx &&
            confirmation.interpretation.transcript.isNotBlank()
        ) {
            recordVoiceCapture(confirmation.interpretation, exerciseId, setIdx, applied.side ?: side)
        }
    }


    private val voiceHistoryRepository by lazy {
        WorkoutVoiceHistoryRepository.forDatabase(
            appContext,
            com.example.kpkn.data.db.KpknDatabase.getInstance(appContext),
        )
    }
    private val _voiceHistory = MutableStateFlow<List<VoiceHistoryEntry>>(emptyList())
    /** Capturas de voz confirmadas de la sesión en curso; nunca audio. */
    val voiceHistory: StateFlow<List<VoiceHistoryEntry>> = _voiceHistory.asStateFlow()
    private val _voiceHistoryNotice = MutableStateFlow<String?>(null)
    val voiceHistoryNotice: StateFlow<String?> = _voiceHistoryNotice.asStateFlow()
    private var voiceHistoryJob: Job? = null
    private var voiceHistoryKey: String? = null

    fun observeVoiceHistory() {
        val key = currentVoiceHistoryKey() ?: return
        if (voiceHistoryJob?.isActive == true && voiceHistoryKey == key) return
        voiceHistoryJob?.cancel()
        voiceHistoryKey = key
        _voiceCommands.value = emptyList()
        voiceHistoryJob = viewModelScope.launch {
            voiceHistoryRepository.observe(key).collect { _voiceHistory.value = it }
        }
    }

    private val _voiceCommands = MutableStateFlow<List<com.example.kpkn.domain.workout.VoiceCommandRecord>>(emptyList())
    /** Comandos de voz aplicados en la sesión en curso (registros «Comando» de la cápsula); no se persisten. */
    val voiceCommands: StateFlow<List<com.example.kpkn.domain.workout.VoiceCommandRecord>> = _voiceCommands.asStateFlow()

    /** Anota un comando que cambia la sesión con lo que se aplicó; las consultas y los registros de series no son comandos. */
    private fun recordVoiceCommand(command: VoiceSessionCommand) {
        val state = _uiState.value
        val (value, detail) = when (command) {
            is VoiceSessionCommand.AdjustRestTime -> {
                if (!state.isRestTimerRunning) return
                val d = command.deltaSeconds
                (if (d >= 0) "+$d s" else "−${-d} s") to "descanso"
            }
            VoiceSessionCommand.SkipRest -> "Terminar descanso" to "descanso"
            VoiceSessionCommand.UseAdaptiveRest -> "Descanso sugerido" to "descanso"
            VoiceSessionCommand.NextExercise -> "Siguiente ejercicio" to "navegación"
            VoiceSessionCommand.PreviousExercise -> "Ejercicio anterior" to "navegación"
            VoiceSessionCommand.SkipSet -> "Saltar serie" to "serie"
            VoiceSessionCommand.AddSet -> "Añadir serie" to "serie"
            VoiceSessionCommand.UndoLastSet -> "Deshacer serie" to "serie"
            VoiceSessionCommand.StartVideoCapture -> "Iniciar vídeo" to "captura"
            VoiceSessionCommand.StartVideoCaptureAnyway -> "Grabar de todas formas" to "captura"
            VoiceSessionCommand.StopVideoCapture -> "Detener vídeo" to "captura"
            VoiceSessionCommand.StartCardio -> "Empezar cardio" to "cardio"
            VoiceSessionCommand.PauseCardio -> "Pausar cardio" to "cardio"
            VoiceSessionCommand.ResumeCardio -> "Reanudar cardio" to "cardio"
            VoiceSessionCommand.SkipCardioBlock -> "Saltar paso" to "cardio"
            VoiceSessionCommand.FinishCardio -> "Terminar cardio" to "cardio"
            else -> return
        }
        val now = System.currentTimeMillis()
        _voiceCommands.value = _voiceCommands.value + com.example.kpkn.domain.workout.VoiceCommandRecord(
            id = "cmd-$now-${_voiceCommands.value.size}",
            atEpochMs = now,
            transcript = voiceController.lastCommandTranscript,
            value = value,
            detail = detail,
        )
    }

    fun consumeVoiceHistoryNotice() {
        _voiceHistoryNotice.value = null
    }

    /**
     * Modo Voz como capa: lo que la cápsula muestra en vivo. La frase parcial del reconocedor mientras el usuario habla y el texto que
     * KPKN está diciendo por el TTS (el mismo que se oye). El nivel del micrófono va aparte ([voiceLevelDb]) para que la onda no
     * recomponga el resto de la cápsula.
     */
    val voiceLive: StateFlow<com.example.kpkn.screens.workout.components.VoiceLiveFeed> = combine(
        voiceController.state.map { it.partialText to it.stage }.distinctUntilChanged(),
        voiceController.spokenText,
    ) { (partial, stage), spoken ->
        com.example.kpkn.screens.workout.components.VoiceLiveFeed(
            partialText = partial,
            listening = stage == VoicePipelineStage.LISTENING || stage == VoicePipelineStage.PROCESSING ||
                stage == VoicePipelineStage.CONFIRM_WAIT,
            spokenText = spoken?.takeIf { it.isNotBlank() },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.example.kpkn.screens.workout.components.VoiceLiveFeed())

    /** Nivel real del micrófono (dB, ≤ 0; 0 = sin dato) para la onda del orbe de la cápsula. */
    val voiceLevelDb: StateFlow<Float> = voiceController.state.map { it.rmsLevel }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0f)

    /** «Detener» de la cápsula mientras KPKN habla: corta la locución y vuelve a escuchar. */
    fun stopVoiceSpeech() = voiceController.stopSpeaking()

    // v-record: con la cápsula a la vista, la serie dictada espera a que los valores lleguen a su campo (como mucho
    // VOICE_FLIGHT_MAX_MS) antes de registrarse. Sin cápsula, o con movimiento reducido, no espera nada.
    @Volatile private var voiceFlightArmed = false
    @Volatile private var voiceFlightDone: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    fun setVoiceFlightArmed(armed: Boolean) {
        voiceFlightArmed = armed
        if (!armed) voiceFlightDone?.complete(Unit)
    }

    @Volatile private var voiceValuesDeliveredAtMs = 0L

    /** La cápsula avisa de que los valores ya brillan en su campo (o de que esta frase no tiene valores que llevar). */
    fun onVoiceValuesDelivered() {
        voiceValuesDeliveredAtMs = android.os.SystemClock.elapsedRealtime()
        voiceFlightDone?.complete(Unit)
    }

    private suspend fun awaitVoiceValuesDelivered() {
        if (!voiceFlightArmed) return
        // La cápsula pudo avisar antes de que esta espera empezara (frase sin valores que volar).
        if (android.os.SystemClock.elapsedRealtime() - voiceValuesDeliveredAtMs < 400L) return
        val done = kotlinx.coroutines.CompletableDeferred<Unit>()
        voiceFlightDone = done
        try {
            kotlinx.coroutines.withTimeoutOrNull(VOICE_FLIGHT_MAX_MS) { done.await() }
        } finally {
            if (voiceFlightDone === done) voiceFlightDone = null
        }
    }

    // Borrador de cada serie antes de una frase que quedó «Por revisar»: «Descartar» lo devuelve tal cual.
    private val voiceReviewPreviousDrafts = mutableMapOf<String, WorkoutSetDraft?>()

    /**
     * Una frase de la sesión de voz (manos libres / música) terminó en una serie. Registrada: su captura entra como «Registrada»
     * (la cápsula enseña el recibo). Sin datos suficientes: entra «Por revisar» con lo entendido y la serie sin registrar.
     */
    private fun recordVoiceSessionCapture(
        interpretation: WorkoutVoiceInterpretation,
        exerciseId: String,
        setIdx: Int,
        side: String?,
        registered: Boolean,
        previousDraft: WorkoutSetDraft?,
    ) {
        if (interpretation.transcript.isBlank()) return
        val key = currentVoiceHistoryKey() ?: return
        val historySide = voiceHistorySide(side)
        // Una revisión anterior de la misma serie queda sustituida por esta frase (nunca dos capturas para una serie).
        val replaced = _voiceHistory.value.filter {
            it.status == VoiceHistoryStatus.REVIEW && it.exerciseId == exerciseId && it.setIdx == setIdx && it.side == historySide
        }.map { it.id }
        val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId }
        val unitMode = exercise?.sets?.getOrNull(setIdx)?.let { inferUnitMode(exercise, it) }
        val metric = interpretation.resolvedMetricValue
        val now = System.currentTimeMillis()
        val entry = VoiceHistoryEntry(
            id = UUID.randomUUID().toString(),
            sessionKey = key,
            exerciseId = exerciseId,
            exerciseName = exercise?.name ?: exerciseId,
            setIdx = setIdx,
            side = historySide,
            transcript = interpretation.transcript,
            values = VoiceHistoryValues(
                weightKg = interpretation.weightKg,
                reps = if (unitMode == UnitModeV2.REPS) metric?.roundToInt() else null,
                seconds = if (unitMode == UnitModeV2.TIME) metric?.roundToInt() else null,
                distanceKm = interpretation.distanceKm,
                averageHeartRate = interpretation.averageHeartRate,
                intensityValue = interpretation.intensityValue,
                intensityKind = interpretation.intensityKind?.name,
                reachedFailure = interpretation.reachedFailure,
                isFailedSet = interpretation.isFailedSet,
                helpedReps = interpretation.helpedReps,
            ),
            status = if (registered) VoiceHistoryStatus.REGISTERED else VoiceHistoryStatus.REVIEW,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        val previous = if (registered) null else (replaced.firstOrNull()?.let { voiceReviewPreviousDrafts[it] } ?: previousDraft)
        replaced.forEach { voiceReviewPreviousDrafts.remove(it) }
        if (!registered) voiceReviewPreviousDrafts[entry.id] = previous
        viewModelScope.launch {
            runCatching {
                replaced.forEach { voiceHistoryRepository.delete(it) }
                voiceHistoryRepository.record(entry)
            }
        }
    }

    fun speakVoiceExample() {
        if (!_uiState.value.voiceSessionEnabled) return
        voiceController.speakAnnouncement("Registrar cien kilos, ocho repeticiones, RIR dos.")
    }

    fun pauseVoiceConversation() = disableVoice()

    fun resumeVoiceConversation() = enableVoice()

    /**
     * Confirma una captura «Por revisar»: registra la serie con los valores corregidos.
     * El registro pasa por el mismo camino que cualquier serie; la captura no se duplica.
     */
    fun confirmVoiceHistoryCapture(entryId: String, weightKg: Double, reps: Int, rir: Double?) {
        val entry = _voiceHistory.value.firstOrNull { it.id == entryId }
        if (entry == null) {
            _voiceHistoryNotice.value = "La serie ya no está disponible."
            return
        }
        viewModelScope.launch {
            val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == entry.exerciseId }
            val unitMode = exercise?.sets?.getOrNull(entry.setIdx)
                ?.let { inferUnitMode(exercise, it) }
                ?: UnitModeV2.REPS
            val reachedFailure = rir != null && rir < 0.0
            val rirValue = rir?.takeIf { it >= 0.0 }
            val advanced = when {
                reachedFailure -> SetAdvancedFeedback(
                    reachedFailure = true,
                    actualIntensityMode = IntensityMode.FAILURE,
                )
                rirValue != null -> SetAdvancedFeedback(
                    actualIntensityMode = IntensityMode.RIR,
                    actualIntensityValue = rirValue,
                    rir = rirValue.roundToInt(),
                )
                else -> SetAdvancedFeedback()
            }
            val result = recordSetV2(
                weight = weightKg,
                value = reps.toDouble(),
                intensity = rirValue,
                advanced = advanced,
                unitMode = unitMode,
                side = entry.side,
                expectedExerciseId = entry.exerciseId,
                expectedSetIdx = entry.setIdx,
                expectedSide = entry.side,
            )
            if (!result.succeeded) {
                _voiceHistoryNotice.value = "La serie ya no está disponible."
                return@launch
            }
            val now = System.currentTimeMillis()
            val values = entry.values.copy(
                weightKg = weightKg,
                reps = reps,
                intensityValue = rirValue,
                intensityKind = if (rirValue != null) WorkoutVoiceIntensityKind.RIR.name else entry.values.intensityKind,
                reachedFailure = reachedFailure,
            )
            voiceHistoryRepository.correct(entry.id, values, now)
            voiceHistoryRepository.markRegistered(entry.sessionKey, entry.exerciseId, entry.setIdx, entry.side, now)
            _voiceHistoryNotice.value = "Registro confirmado. Se actualiza la misma serie."
        }
    }

    /** «Descartar» de una captura «Por revisar»: la tarjeta queda como estaba y la captura desaparece. */
    fun discardVoiceHistoryCapture(entryId: String) {
        val entry = _voiceHistory.value.firstOrNull { it.id == entryId } ?: return
        if (entry.status != VoiceHistoryStatus.REVIEW) return
        // La frase de la sesión de voz ya había llevado sus valores al borrador: se devuelve el borrador de antes de la frase.
        if (voiceReviewPreviousDrafts.containsKey(entry.id)) {
            val previous = voiceReviewPreviousDrafts.remove(entry.id)
            val alreadyDone = _uiState.value.completedSets.keys.any { key ->
                key == workoutSetKey(entry.exerciseId, entry.setIdx, entry.side) || key == workoutSetKey(entry.exerciseId, entry.setIdx)
            }
            if (!alreadyDone) {
                if (previous != null) updateSetDraft(entry.exerciseId, entry.setIdx, entry.side, previous)
                else clearDraftForSet(entry.exerciseId, entry.setIdx, entry.side)
                persistOngoingState()
            }
        }
        viewModelScope.launch { voiceHistoryRepository.delete(entry.id) }
    }

    /**
     * «Deshacer» del recibo de voz: quita la serie que la voz acaba de registrar (solo la última y dentro de su ventana, como el comando
     * «deshacer») y su captura. Si ya no se puede, lo dice y no toca nada.
     */
    fun undoVoiceHistoryCapture(entryId: String) {
        val entry = _voiceHistory.value.firstOrNull { it.id == entryId } ?: return
        if (entry.status != VoiceHistoryStatus.REGISTERED) return
        viewModelScope.launch {
            // El token es el que armó la voz al registrar: sin él (o si es de otra serie) ya no se puede deshacer.
            val payload = voiceController.peekPendingUndo(System.currentTimeMillis())
                ?.takeIf { it.exerciseId == entry.exerciseId && it.setIdx == entry.setIdx }
            if (payload == null) {
                _voiceHistoryNotice.value = "Ya no se puede deshacer esa serie. Edítala si hace falta."
                return@launch
            }
            val result = voiceSetMutations.undo(payload)
            if (!result.isCommitted) {
                _voiceHistoryNotice.value = "Ya no se puede deshacer esa serie. Edítala si hace falta."
                return@launch
            }
            voiceHistoryRepository.delete(entry.id)
            _voiceHistoryNotice.value = "Serie ${entry.setIdx + 1} deshecha."
        }
    }

    /** Corrige una captura ya registrada; actualiza la misma serie y conserva la auditoría. */
    fun correctVoiceHistoryCapture(entryId: String, weightKg: Double, reps: Int, rir: Double?) {
        val entry = _voiceHistory.value.firstOrNull { it.id == entryId }
        if (entry == null) {
            _voiceHistoryNotice.value = "La serie ya no está disponible."
            return
        }
        if (entry.status == VoiceHistoryStatus.REVIEW) {
            confirmVoiceHistoryCapture(entryId, weightKg, reps, rir)
            return
        }
        viewModelScope.launch {
            val reachedFailure = rir != null && rir < 0.0
            val rirValue = rir?.takeIf { it >= 0.0 }
            val result = voiceSetMutations.patchAt(
                workoutSetKey(entry.exerciseId, entry.setIdx, entry.side),
                CompletedSetPatch(
                    edit = VoiceSetEditPatch(
                        weightKg = weightKg,
                        metricValue = reps,
                        intensityValue = rirValue,
                        intensityKind = if (rirValue != null) WorkoutVoiceIntensityKind.RIR else null,
                    ),
                    reachedFailure = if (rir != null) reachedFailure else null,
                    allowNonRepMetric = true,
                ),
            )
            if (!result.isCommitted) {
                _voiceHistoryNotice.value = "La serie ya no está disponible."
                return@launch
            }
            val now = System.currentTimeMillis()
            voiceHistoryRepository.correct(
                entry.id,
                entry.values.copy(
                    weightKg = weightKg,
                    reps = reps,
                    intensityValue = rirValue,
                    intensityKind = if (rirValue != null) WorkoutVoiceIntensityKind.RIR.name else entry.values.intensityKind,
                    reachedFailure = reachedFailure,
                ),
                now,
            )
            _voiceHistoryNotice.value = "Registro confirmado. Se actualiza la misma serie."
        }
    }

    private fun currentVoiceHistoryKey(): String? {
        val state = _uiState.value
        val session = state.session ?: return null
        return WorkoutMediaCaptureController.sessionKey(state.programId, session.id, state.startTimeMs)
    }

    private fun voiceHistorySide(side: String?): String? = when (side?.lowercase()) {
        "l", "left", "izquierda" -> "left"
        "r", "right", "derecha" -> "right"
        else -> null
    }

    private fun recordVoiceCapture(
        interpretation: WorkoutVoiceInterpretation,
        exerciseId: String,
        setIdx: Int,
        side: String?,
    ) {
        val key = currentVoiceHistoryKey() ?: return
        val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId }
        val unitMode = exercise?.sets?.getOrNull(setIdx)?.let { inferUnitMode(exercise, it) }
        val metric = interpretation.resolvedMetricValue
        val now = System.currentTimeMillis()
        val entry = VoiceHistoryEntry(
            id = UUID.randomUUID().toString(),
            sessionKey = key,
            exerciseId = exerciseId,
            exerciseName = exercise?.name ?: exerciseId,
            setIdx = setIdx,
            side = voiceHistorySide(side),
            transcript = interpretation.transcript,
            values = VoiceHistoryValues(
                weightKg = interpretation.weightKg,
                reps = if (unitMode == UnitModeV2.REPS) metric?.roundToInt() else null,
                seconds = if (unitMode == UnitModeV2.TIME) metric?.roundToInt() else null,
                distanceKm = interpretation.distanceKm,
                averageHeartRate = interpretation.averageHeartRate,
                intensityValue = interpretation.intensityValue,
                intensityKind = interpretation.intensityKind?.name,
                reachedFailure = interpretation.reachedFailure,
                isFailedSet = interpretation.isFailedSet,
                helpedReps = interpretation.helpedReps,
            ),
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        viewModelScope.launch {
            runCatching { voiceHistoryRepository.record(entry) }
        }
    }

    private fun markVoiceHistoryRegistered(exerciseId: String, setIdx: Int, side: String?) {
        val key = voiceHistoryKey ?: currentVoiceHistoryKey() ?: return
        viewModelScope.launch {
            runCatching {
                voiceHistoryRepository.markRegistered(
                    key, exerciseId, setIdx, voiceHistorySide(side), System.currentTimeMillis(),
                )
            }
        }
    }


    fun toggleVoiceSession() {
        if (_uiState.value.voiceSessionEnabled) disableVoice() else enableVoice()
    }


    fun enableVoice(captureModeOverride: VoiceCaptureMode? = null) = run {
        if (!repository.settings.value.hasChosenVoiceCaptureMode && captureModeOverride == null) {
            updateUiState { it.copy(showVoiceCaptureModeDialog = true) }
            return@run
        }
        WorkoutVoiceDiagnosticLogger.initialize(appContext)
        WorkoutVoiceDiagnosticLogger.start(programId, sessionId)
        WorkoutVoiceDiagnosticLogger.event(
            "voice_environment",
            WorkoutVoiceDiagnosticLogger.environmentFields(appContext) +
                WorkoutVoiceDiagnosticLogger.runtimeStateFields(appContext),
        )
        WorkoutVoiceDiagnosticLogger.event("voice_enable_requested")
        voiceCommandHandler.enableVoice(captureModeOverride)
        val voiceEnabled = voiceController.isEnabled()
        KpknDiagnosticLogger.updateLiveSessionVoiceMode(sessionId, voiceEnabled)
        WorkoutVoiceDiagnosticLogger.event("voice_enable_result", mapOf("enabled" to voiceEnabled))
        if (voiceController.isEnabled()) {
            repository.updateSettings {
                it.copy(voiceTutorialVersionSeen = HYBRID_VOICE_TUTORIAL_VERSION)
            }
        }
    }

    /** Elige modo de captura (diálogo obligatorio / header / tarjeta) y lo aplica en caliente. */
    /** Guarda la vista de registro elegida (Tarjetas o Lista) como preferencia para las próximas sesiones. */
    fun setLiveSessionViewPreference(view: String) {
        repository.updateSettings { if (it.liveSessionView == view) it else it.copy(liveSessionView = view) }
    }

    /** Guarda el último modo del dock numérico usado en vivo (Deslizar ↔ Teclado). */
    fun setPreferredLiveInputDockMode(mode: com.example.kpkn.domain.workout.LiveInputDockMode) {
        updateUiState { if (it.preferredInputDockMode == mode) it else it.copy(preferredInputDockMode = mode) }
        repository.updateSettings {
            if (it.preferredLiveInputDockMode == mode.name) it else it.copy(preferredLiveInputDockMode = mode.name)
        }
    }

    fun setVoiceCaptureMode(mode: VoiceCaptureMode) {
        WorkoutVoiceDiagnosticLogger.event(
            "voice_mode_dialog_chosen",
            mapOf("mode" to mode.name),
        )
        repository.updateSettings {
            it.copy(voiceCaptureMode = mode, hasChosenVoiceCaptureMode = true)
        }
        if (voiceController.isEnabled()) voiceController.setCaptureMode(mode)
    }

    fun requestVoiceCaptureModeChoice() {
        updateUiState { it.copy(showVoiceCaptureModeDialog = true) }
    }

    fun hideVoiceCaptureModeDialog() {
        updateUiState { it.copy(showVoiceCaptureModeDialog = false) }
    }

    fun disableVoice() {
        WorkoutVoiceDiagnosticLogger.event("voice_disable_requested")
        voiceCommandHandler.disableVoice()
        KpknDiagnosticLogger.updateLiveSessionVoiceMode(sessionId, false)
    }

    private fun prepareVoiceDiagnosticExport() {
        repository.ongoingPersistenceScope.launch(Dispatchers.IO) {
            try {
                if (!WorkoutVoiceDiagnosticLogger.hasExportableData()) return@launch
                WorkoutVoiceDiagnosticLogger.event("workout_completed")
                val reason = if (WorkoutVoiceDiagnosticLogger.isAutomaticStorageConfigured()) {
                    "workout_completed_auto_saved"
                } else {
                    "workout_completed_local_only"
                }
                WorkoutVoiceDiagnosticLogger.close(reason)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) {
                KpknDiagnosticLogger.event(namespace = "workout", name = "postcommit_diagnostic_failed",
                    fields = mapOf("exceptionType" to error.javaClass.name), sessionId = sessionId)
            }
        }
    }

    fun completeVoiceDiagnosticExport(uri: Uri?) {
        viewModelScope.launch(Dispatchers.IO) {
            val exported = uri?.let(WorkoutVoiceDiagnosticLogger::exportTo) ?: false
            WorkoutVoiceDiagnosticLogger.event(
                if (uri == null) "export_cancelled" else if (exported) "export_succeeded" else "export_failed",
            )
            WorkoutVoiceDiagnosticLogger.close(if (exported) "exported" else "export_not_completed")
            withContext(Dispatchers.Main) {
                val callback = pendingVoiceDiagnosticOnComplete
                pendingVoiceDiagnosticOnComplete = null
                callback?.invoke()
                updateUiState { it.copy(pendingVoiceDiagnosticExportName = null) }
            }
        }
    }

    /** Hands-free: keep capture running in background. Resume revalidates mic permission. */
    fun onVoiceHostPaused() = voiceCommandHandler.onVoiceHostPaused()
    fun onVoiceHostResumed() = voiceCommandHandler.onVoiceHostResumed()
















    private fun watchUnilateralImbalances() {
        val bodyFlow = runCatching {
            com.example.kpkn.data.repository.BodyProgressRepository.getInstance(appContext).observations
        }.getOrNull()
        if (bodyFlow != null) {
            viewModelScope.launch(Dispatchers.Default) {
                bodyFlow.collect { obs -> latestBodyObservations.value = obs }
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            combine(
                _uiState.map { state ->
                    val activeExercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
                    Triple(activeExercise, state.completedSets, state.currentSetIdx)
                }.distinctUntilChanged(),
                latestBodyObservations,
            ) { (activeExercise, completedSets, _), bodyObs ->
                activeExercise?.let { computeUnilateralImbalanceReportFor(it, completedSets, bodyObs) }
            }
                .distinctUntilChanged()
                .collect { report ->
                    updateUiState { current ->
                        val fallbackNotice = visibleExercises(current).getOrNull(current.currentExerciseIdx)?.let {
                            computeImbalanceNotice(it, current.currentSetIdx, current.completedSets)
                        }
                        current.copy(
                            unilateralImbalance = report,
                            imbalanceNotice = report?.bannerSubtitle ?: fallbackNotice,
                        )
                    }
                }
        }
    }

    private fun computeUnilateralImbalanceReportFor(
        exercise: Exercise,
        completedSets: Map<String, CompletedSet>,
        bodyObservations: List<com.example.kpkn.data.models.BodyObservation> = latestBodyObservations.value,
    ): com.example.kpkn.domain.workout.UnilateralImbalanceReport? {
        if (!exercise.isEffectivelyUnilateral()) return null
        val info = catalogInfoForExercise(exercise)
        val muscles = buildList {
            info?.involvedMuscles?.forEach { add(it.muscle) }
            exercise.effectiveMuscles?.forEach { add(it.muscle) }
        }
        return com.example.kpkn.domain.workout.UnilateralImbalanceEngine.detectUnilateralImbalance(
            exercise = exercise,
            completedSets = completedSets,
            exerciseMuscles = muscles,
            bodyObservations = bodyObservations,
            nowEpochMs = System.currentTimeMillis(),
        )
    }

    private fun computeImbalanceNotice(
        exercise: Exercise,
        setIdx: Int,
        completedSets: Map<String, CompletedSet>,
    ): String? {
        if (!exercise.isEffectivelyUnilateral()) return null
        val left = completedSets[buildCompletedSetKey(exercise.id, setIdx, "left")] ?: return null
        val right = completedSets[buildCompletedSetKey(exercise.id, setIdx, "right")] ?: return null
        val reasons = mutableListOf<String>()

        // RPE asymmetry
        val leftRpe = left.rpe
        val rightRpe = right.rpe
        if (leftRpe != null && rightRpe != null && kotlin.math.abs(leftRpe - rightRpe) > 1.0) {
            val dominant = if (leftRpe > rightRpe) "izquierdo" else "derecho"
            reasons.add("RPE $dominant mayor (${"%.1f".format(maxOf(leftRpe, rightRpe))} vs ${"%.1f".format(minOf(leftRpe, rightRpe))})")
        }

        // RIR asymmetry
        val leftRir = left.rir
        val rightRir = right.rir
        if (leftRir != null && rightRir != null && kotlin.math.abs(leftRir - rightRir) > 1) {
            val dominant = if ((leftRir ?: 0) < (rightRir ?: 0)) "izquierdo" else "derecho"
            reasons.add("Menos reserva lado $dominant (RIR ${minOf(leftRir, rightRir)} vs ${maxOf(leftRir, rightRir)})")
        }

        // Reps asymmetry
        if (left.reps > 0 && right.reps > 0 && kotlin.math.abs(left.reps - right.reps) > 2) {
            val dominant = if (left.reps > right.reps) "izquierdo" else "derecho"
            reasons.add("Reps $dominant mayor (${maxOf(left.reps, right.reps)} vs ${minOf(left.reps, right.reps)})")
        }

        // Weight/eRM asymmetry
        val leftWork = unilateralWorkScore(left)
        val rightWork = unilateralWorkScore(right)
        if (leftWork > 0.0 && rightWork > 0.0) {
            val ratio = kotlin.math.abs(leftWork - rightWork) / maxOf(leftWork, rightWork)
            if (ratio > 0.10) {
                val dominant = if (leftWork > rightWork) "izquierdo" else "derecho"
                reasons.add("Carga $dominant ${(ratio * 100).toInt()}% mayor")
            }
        }

        if (reasons.isEmpty()) return null
        return "Desbalance en ${exercise.name}: ${reasons.joinToString("; ")}. Considera trabajo unilateral."
    }

    private fun unilateralWorkScore(set: CompletedSet): Double {
        val metric = when {
            (set.timeSeconds ?: 0) > 0 -> set.timeSeconds?.toDouble() ?: 0.0
            set.reps > 0 -> set.reps.toDouble()
            else -> 0.0
        }
        val recordedWeight = com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(set)
            ?: com.example.kpkn.domain.workout.CompletedSetLoadSemantics.assistanceKg(set)
            ?: 0.0
        return (recordedWeight.coerceAtLeast(0.0) + 1.0) * metric
    }



    /** Drenaje acumulado de la sesión en vivo (SNC, muscular, espinal en %). */
    fun liveDrainSummary(): Triple<Int, Int, Int>? = null


    private fun buildLiveCompletedExercises(
        completedSets: Map<String, CompletedSet>,
        @Suppress("UNUSED_PARAMETER") allExercises: List<Exercise>,
    ): List<CompletedExercise> {
        val session = _uiState.value.session ?: return emptyList()
        val active = sessionForActiveMode(session, _uiState.value.activeMode)
        return toCompletedExercises(
            session = active,
            completedSets = completedSets,
            skippedExerciseIds = _uiState.value.skippedExerciseIds,
            catalogIndex = exerciseIndex,
        )
    }

    private fun resolveResumePosition(
        exercises: List<Exercise>,
        completedSets: Map<String, CompletedSet>,
        preferredExerciseId: String?,
        preferredSetId: String?,
    ): Pair<Int, Int> = stepNavigator.resolveResumePosition(exercises, completedSets, preferredExerciseId, preferredSetId)


    /** Los ejercicios a la vista (sin los omitidos), en el orden de la sesión. Interno: el descanso lo usa para decir qué toca después. */
    internal fun visibleExercises(state: WorkoutUiState): List<Exercise> {
        val base = state.session ?: return emptyList()
        val byMode = sessionForActiveMode(base, state.activeMode).liveRoadmapExercises()
        if (state.skippedExerciseIds.isEmpty()) return byMode
        return byMode.filterNot { it.id in state.skippedExerciseIds }
    }

    private data class ParsedWorkoutSetKey(
        val exerciseId: String,
        val setIdx: Int,
        val side: String?,
    )

    private fun parseWorkoutSetKey(key: String, exercises: List<Exercise>? = null): ParsedWorkoutSetKey? {
        val knownExercises = exercises ?: visibleExercises(_uiState.value)
        val matchedExercise = knownExercises
            .sortedByDescending { it.id.length }
            .firstOrNull { key == it.id || key.startsWith("${it.id}_") }
            ?: return null
        val suffix = key.removePrefix(matchedExercise.id).removePrefix("_")
        if (suffix.isBlank()) return null
        val parts = suffix.split("_")
        val setIdx = parts.firstOrNull()?.toIntOrNull() ?: return null
        val side = when (parts.getOrNull(1)?.uppercase(Locale.ROOT)) {
            "L" -> "left"
            "R" -> "right"
            else -> null
        }
        return ParsedWorkoutSetKey(
            exerciseId = matchedExercise.id,
            setIdx = setIdx,
            side = side,
        )
    }

    private fun coerceLoadStep(weight: Double): Double =
        LoadSuggestionEngine.roundLoad(weight)

    private fun isAssistedExercise(exercise: Exercise, setIdx: Int): Boolean {
        return effectiveLoadModeForExercise(exercise, setIdx) == LoadModeV2.ASSISTED
    }

    private fun manualOverrideForSet(exerciseId: String, setIdx: Int, side: String? = null): Double? {
        val state = _uiState.value
        val tagId = activeLoadTagId(state, exerciseId)
        val baseKey = workoutSetKey(exerciseId, setIdx, side)
        val exact = tagId?.let { state.manualLoadOverrides[tagScopedWorkoutSetDraftKey(baseKey, it)] }
            ?: state.manualLoadOverrides[baseKey]
        if (exact != null) return exact
        if (side == null) return null
        val unsidedKey = workoutSetKey(exerciseId, setIdx)
        return tagId?.let { state.manualLoadOverrides[tagScopedWorkoutSetDraftKey(unsidedKey, it)] }
            ?: state.manualLoadOverrides[unsidedKey]
    }

    private fun registerManualLoadOverride(exerciseId: String, setIdx: Int, side: String?, load: Double) {
        val state = _uiState.value
        val tagId = activeLoadTagId(state, exerciseId)
        val baseKey = workoutSetKey(exerciseId, setIdx, side)
        val targetKey = tagId?.let { tagScopedWorkoutSetDraftKey(baseKey, it) } ?: baseKey
        updateUiState {
            it.copy(manualLoadOverrides = it.manualLoadOverrides + (targetKey to load.coerceAtLeast(0.0)))
        }
    }

    internal fun calibrationForSet(completed: CompletedSet?): com.example.kpkn.data.models.CalibrationDecisionRecord? =
        completed?.let { done -> _uiState.value.calibrationDecisions.lastOrNull {
            it.sourceSetId == done.id && it.status != com.example.kpkn.data.models.CalibrationStatus.SUPERSEDED
        } }

    internal fun amrapProgramPreview(exercise: Exercise, index: Int, completed: CompletedSet): LiveAmrapProgramPreview =
        liveAmrapProgramPreview(repository.getProgramById(programId), exercise, exercise.sets[index], completed, _uiState.value.weekId)

    fun resolveCalibrationDecision(id: String, action: com.example.kpkn.data.models.CalibrationStatus) {
        if (!canStartWorkoutRecording(_uiState.value) || _uiState.value.recordingSetKey != null) return
        val gateKey = "calibration:$id"
        if (!recordingGate.tryStart(gateKey)) return
        updateUiState { it.copy(calibrationActionId = id, calibrationError = null) }
        viewModelScope.launch {
            try {
                val captured = _uiState.value
                val candidate = withContext(Dispatchers.IO) {
                    resolveCalibration(captured, id, action, System.currentTimeMillis())
                }
                if (candidate.calibrationDecisions == captured.calibrationDecisions) return@launch
                val result = persistOngoingStateAndAwait(candidate) {
                    updateUiState { it.copy(calibrationDecisions = candidate.calibrationDecisions) }
                }
                if (result is WorkoutPersistResult.UiPublicationFailed) updateUiState {
                    it.copy(calibrationDecisions = candidate.calibrationDecisions)
                }
                if (result.succeeded) refreshLoadSuggestions(_uiState.value)
                else updateUiState { it.copy(calibrationError = CalibrationActionFailure(id, "No se pudo guardar la decisión. Reintenta; las cargas se conservan.")) }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                updateUiState { it.copy(calibrationError = CalibrationActionFailure(id, "No se pudo guardar la decisión. Reintenta; las cargas se conservan.")) }
            } finally {
                // Publish idle only after releasing the gate: an observer may immediately record S4.
                recordingGate.finish(gateKey)
                updateUiState { it.copy(calibrationActionId = null) }
            }
        }
    }

    /**
     * Keeps the next phase's deterministic load in the ongoing live state.
     * It intentionally uses the existing optional override map (no Room
     * migration) and is separate from the user's explicit load action.
     */
    private fun applyScheduledLoadOverride(exerciseId: String, setIdx: Int, side: String?, load: Double) {
        val safeLoad = load.takeIf { it > 0.0 } ?: return
        val tagId = activeLoadTagId(_uiState.value, exerciseId)
        val baseKey = workoutSetKey(exerciseId, setIdx, side)
        val targetKey = tagId?.let { tagScopedWorkoutSetDraftKey(baseKey, it) } ?: baseKey
        updateUiState {
            it.copy(manualLoadOverrides = it.manualLoadOverrides + (targetKey to safeLoad))
        }
    }

    fun resolveDisplayedSetLoad(
        exercise: Exercise,
        setIdx: Int,
        side: String? = null,
    ): ResolvedSetLoadUi {
        val state = _uiState.value
        val set = exercise.sets.getOrNull(setIdx)
        val draft = getSetDraft(exercise.id, setIdx, side)
        val draftLoad = draft?.takeIf { it.weightManuallyFixed == true }
            ?.weightText
            ?.replace(',', '.')
            ?.toDoubleOrNull()
            ?.takeIf { it.isFinite() && it > 0.0 }
        if (draftLoad != null) {
            return ResolvedSetLoadUi(weightKg = draftLoad, isFromDraft = true)
        }
        val activeTagId = activeLoadTagId(state, exercise.id)
        val activeTagName = state.exerciseTags[exercise.id]
        val suggestion = getWeightSuggestionWithAutoRegulation(
            exercise = exercise,
            setIdx = setIdx,
            activeTag = activeTagName,
            side = side,
        )
        if (setIdx == 0) {
            val calibrated = getCalibratedWorkingWeight(
                exercise = exercise,
                baseWorkingWeightKg = suggestion?.suggestedWeight,
                activeTag = activeTagName,
            )?.takeIf { it > 0.0 }
            if (calibrated != null) {
                val note = getWarmupCalibrationNote(exercise, suggestion?.suggestedWeight) ?: suggestion?.reason
                return ResolvedSetLoadUi(
                    weightKg = calibrated,
                    isDownwardAdjustment = suggestion?.isDownwardAdjustment == true,
                    reason = note,
                    referenceLoadKg = suggestion?.referenceLoadKg,
                )
            }
        }
        if (suggestion != null && suggestion.suggestedWeight > 0.0) {
            return ResolvedSetLoadUi(
                weightKg = suggestion.suggestedWeight,
                isDownwardAdjustment = suggestion.isDownwardAdjustment,
                reason = suggestion.reason,
                referenceLoadKg = suggestion.referenceLoadKg,
            )
        }
        val exerciseTags = tagsForExercise(exercise.id)
        val activeTagObj = activeTagId?.let { id -> exerciseTags.firstOrNull { it.id == id } }
        val canInheritAuthored = when {
            activeTagObj != null ->
                activeTagObj.isDefault || activeTagObj.ownsUntaggedHistory || exercise.workoutTagId == activeTagObj.id
            activeTagId != null ->
                WorkoutTagResolver.isDefaultName(activeTagName) || exercise.workoutTagId == activeTagId
            else -> true
        }
        if (canInheritAuthored && set != null) {
            val sideTarget = when (side) {
                "left" -> set.leftTarget ?: set.rightTarget
                "right" -> set.rightTarget ?: set.leftTarget
                else -> null
            }
            val planWeight = (sideTarget?.weight ?: set.weight)?.takeIf { it.isFinite() && it > 0.0 }
            if (planWeight != null) {
                return ResolvedSetLoadUi(weightKg = planWeight, reason = "Carga del plan")
            }
        }
        return ResolvedSetLoadUi(weightKg = null)
    }

    private fun clearDraftForSet(exerciseId: String, setIdx: Int, side: String?) {
        val exactKey = workoutSetKey(exerciseId, setIdx, side)
        val fallbackKey = if (side != null) workoutSetKey(exerciseId, setIdx) else null
        updateUiState {
            it.copy(
                setDrafts = it.setDrafts
                    .minus(exactKey)
                    .let { map -> fallbackKey?.let(map::minus) ?: map }
            )
        }
    }







    fun getContextualLoadSuggestion(
        exercise: Exercise,
        setIdx: Int,
        activeTag: String? = null,
        side: String? = null,
    ): WorkoutLoadSuggestionUi? = loadSuggestionController.getContextualLoadSuggestion(exercise, setIdx, activeTag, side)


    private fun refreshLoadSuggestions(
        state: WorkoutUiState = _uiState.value,
        trackPulses: Boolean = true,
        onlyExerciseId: String? = null,
    ) = loadSuggestionController.refreshLoadSuggestions(state, trackPulses, onlyExerciseId)


    fun confirmDiscardOngoingAndStart() = startCurrentWorkout(replaceExisting = true)

    private fun startCurrentWorkout(replaceExisting: Boolean) {
        val state = _uiState.value
        val session = state.session ?: return
        if (state.isStartingWorkout || state.isCancellingWorkout || state.wasCancelled || state.isComplete) return
        updateUiState { it.copy(isStartingWorkout = true) }
        viewModelScope.launch {
        val result = try { repository.startWorkout(
            OngoingWorkoutState(
                programId = programId,
                session = session.normalizedIdentityFields(),
                startTime = state.startTimeMs,
                activeExerciseIndex = state.currentExerciseIdx,
                activeSetIndex = state.currentSetIdx,
                activeStepKey = state.activeStepKey,
                weekId = state.weekId,
                macroIndex = state.macroIndex,
                mesoIndex = state.mesoIndex,
                activeMode = state.activeMode,
                completedSets = state.completedSets,
                skippedExerciseIds = state.skippedExerciseIds,
                omittedSetKeys = state.omittedSetKeys,
                archivedCompletedExercises = state.archivedCompletedExercises,
                warmupCompletedExerciseIds = state.warmupCompletedExerciseIds,
                mobilityCompletedExerciseIds = state.mobilityCompletedExerciseIds,
                mobilityTotalCompletedStepKeys = state.mobilityTotalCompletedStepKeys,
                setDrafts = state.setDrafts,
                exerciseNotes = state.exerciseNotes,
                postExerciseFeedbackByExerciseId = state.postExerciseFeedbackByExerciseId,
                activeTags = state.activeTagsByExercise,
                userCreatedTags = state.userCreatedTags,
                contextProfilesV3 = state.contextProfilesV3,
                activeContextProfileByExerciseId = state.activeContextProfileByExerciseId,
                plannedSessionBaseline = state.plannedSessionBaseline,
            ),
            replaceExisting = replaceExisting,
            expectedReplacement = state.pendingOngoingConflict,
        ) } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Throwable) { StartWorkoutResult.Failed(error) }
        finally { updateUiState { it.copy(isStartingWorkout = false) } }
        if (_uiState.value.wasCancelled) return@launch
        if (result == StartWorkoutResult.Started) {
            if (replaceExisting) restAlertManager.cancelRestAlerts(cancelFinished = true)
            updateUiState { it.copy(pendingOngoingConflict = null, pendingOngoingCorrupt = false, startPersistenceError = null) }
            if (!loadSession()) {
                updateUiState { it.copy(startPersistenceError = "No se pudo reabrir el entreno. Reintenta.") }
            }
        } else if (result is StartWorkoutResult.Conflict) {
            updateUiState { it.copy(pendingOngoingConflict = result.existing, startPersistenceError = null) }
        } else {
            updateUiState { it.copy(startPersistenceError = "No se pudo iniciar el entreno. Reintenta.") }
            showWorkoutToast("No se pudo iniciar el entreno. Reintenta.")
        }
        }
    }

    fun dismissOngoingConflict() {
        updateUiState { it.copy(pendingOngoingConflict = null) }
    }

    fun dismissOngoingCorrupt() {
        updateUiState { it.copy(pendingOngoingCorrupt = false) }
    }

    /**
     * Persists ongoing session snapshot.
     * - immediate=true (default): enqueue an IO write of the latest state. Consecutive immediate
     *   calls within ~150 ms coalesce to one write. Does not block Main.
     * - immediate=false: debounced drafts only; joined by [flushOngoingForBackground]/[onCleared].
     * After a recorded set use [persistOngoingStateAndAwait], not immediate=true.
     */
    private fun persistOngoingState(state: WorkoutUiState = _uiState.value, immediate: Boolean = true) {
        persistence.persist(state, immediate)
    }

    /** Suspend variant of durable persist (preferred inside coroutines / recordSetV2). */
    private suspend fun persistOngoingStateAndAwait(
        state: WorkoutUiState = _uiState.value,
        onCommitted: (() -> Unit)? = null,
    ): WorkoutPersistResult {
        return persistence.persistAndAwait(state, onCommitted)
    }

    private fun stateWithLiveTimers(state: WorkoutUiState = _uiState.value): WorkoutUiState {
        val tick = cardioTickSnapshot
        val cardio = state.cardioTimerState?.let { base ->
            if (base.status == CardioExecutionStatus.RUNNING && tick?.status == CardioExecutionStatus.RUNNING &&
                base.exerciseId == tick.exerciseId && base.setId == tick.setId &&
                base.executionStartedAtMs == tick.executionStartedAtMs && base.updatedAtMs <= tick.updatedAtMs
            ) {
                base.copy(
                    remainingSeconds = tick.remainingSeconds,
                    elapsedSeconds = tick.elapsedSeconds,
                    updatedAtMs = tick.updatedAtMs,
                    endsAtMs = tick.endsAtMs,
                )
            } else {
                base
            }
        }
        val mobility = state.mobilityTotalTimerState?.let { base ->
            if (base.isRunning) {
                base.copy(remainingSeconds = _mobilityTimerRemaining.value)
            } else {
                base
            }
        }
        return if (cardio === state.cardioTimerState && mobility === state.mobilityTotalTimerState) {
            state
        } else {
            state.copy(cardioTimerState = cardio, mobilityTotalTimerState = mobility)
        }
    }

    private fun liveCardioTimer(): CardioTimerState? = stateWithLiveTimers().cardioTimerState

    private fun liveMobilityTimer(): MobilityTotalTimerState? = stateWithLiveTimers().mobilityTotalTimerState

    private fun publishCardioTick(state: CardioTimerState?) {
        cardioTickSnapshot = state
        _cardioTimerRemaining.value = state?.remainingSeconds ?: 0
        _cardioTimerElapsed.value = state?.elapsedSeconds ?: 0
    }

    private fun publishMobilityTick(remainingSeconds: Int) {
        _mobilityTimerRemaining.value = remainingSeconds.coerceAtLeast(0)
    }

    private fun CardioTimerState.withSyncedEndsAt(nowMs: Long): CardioTimerState =
        if (status == CardioExecutionStatus.RUNNING) {
            copy(endsAtMs = nowMs + remainingSeconds.coerceAtLeast(0) * 1000L)
        } else {
            copy(endsAtMs = 0L)
        }

    fun flushOngoingForBackground() {
        persistence.flushForBackground()
    }

    suspend fun flushOngoingForBackgroundAndAwait() {
        persistence.flushForBackgroundSuspend()
    }

    private fun withModeSession(base: Session, mode: WeekVariant, update: (Session) -> Session): Session =
        WorkoutStructuralEditor.withModeSession(base, mode, update)

    private fun exerciseTarget(base: Session, mode: WeekVariant, exerciseId: String): LiveExerciseSlotIdentity? {
        val modeSession = sessionForActiveMode(base, mode)
        val exercise = modeSession.allExercises().firstOrNull { it.id == exerciseId } ?: return null
        return LiveExerciseSlotIdentity.from(exercise, modeSession)
    }

    private fun liveSessionLineage(base: Session): String? {
        base.logicalLineageId?.takeIf { it.isNotBlank() }?.let { return it }
        val dayId = base.allExercises().firstNotNullOfOrNull { it.recipeDayId?.takeIf { id -> id.isNotBlank() } } ?: return null
        val recipe = repository.getProgramById(programId)?.sourceRecipe ?: return null
        return "recipe:${recipe.id}@${recipe.contentVersion}/day:$dayId"
    }

    private fun Session.replaceExerciseById(exerciseId: String, update: (Exercise) -> Exercise): Session =
        WorkoutStructuralEditor.replaceExerciseById(this, exerciseId, update)

    private fun Session.moveExerciseById(exerciseId: String, direction: Int): Session =
        WorkoutStructuralEditor.moveExerciseById(this, exerciseId, direction)

    private fun Session.reorderExercisesByIds(partId: String?, orderedExerciseIds: List<String>): Session =
        WorkoutStructuralEditor.reorderExercisesByIds(this, partId, orderedExerciseIds)

    private fun resolveWorkoutLoadStepKg(exercise: Exercise): Double {
        val currentSettings = repository.settings.value
        val inventory = currentSettings.resolvedEquipmentInventory()
        val machineInc = inventory?.machines?.singleOrNull {
            it.configurationId != null && it.configurationId == exercise.catalogConfigurationId
        }?.incrementKg
        val key = exerciseLoadIncrementKey(exercise)
        val overrideInc = currentSettings.exerciseLoadIncrementsKg[key]
            ?: currentSettings.exerciseLoadIncrementsKg[exercise.id]
        return com.example.kpkn.domain.calculations.LoadRounding.resolveStepKg(
            exerciseOverrideKg = overrideInc,
            machineStepKg = machineInc,
            defaultStepKg = com.example.kpkn.domain.calculations.LoadRounding.defaultStepKg(currentSettings),
        )
    }

    private fun ExerciseSet.normalizeWorkoutSet(exercise: Exercise): ExerciseSet {
        val normalized = WorkoutEditingRules.normalizeLiveEditedSet(exercise.trainingMode, this)
        val rawAuto = calculateSuggestedLoad(exercise, normalized)
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.let { com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, resolveWorkoutLoadStepKg(exercise)) }
        val autoWeight = rawAuto ?: normalized.weight
        return normalized.copy(weight = autoWeight ?: normalized.weight)
    }

    internal fun workoutStepPositions(state: WorkoutUiState): List<WorkoutStep> = stepNavigator.workoutStepPositions(state)

    /** Canonical global cursor used by pager/preparation guards. */
    internal fun firstIncompleteStep(state: WorkoutUiState): WorkoutStep? =
        stepNavigator.firstIncompleteStep(state)

    /** Series de fuerza/cardio aún sin hacer, para el aviso del resumen final. Solo lectura. */
    internal fun pendingSeriesSteps(state: WorkoutUiState): List<WorkoutStep> =
        stepNavigator.pendingSeriesSteps(state)

    private fun warmupCompletionKey(exerciseId: String, warmupSetId: String): String =
        stepNavigator.warmupCompletionKey(exerciseId, warmupSetId)

    private fun mobilityCompletionKey(
        exerciseId: String,
        mobilityId: String,
        mobilitySetIndex: Int = 0,
    ): String = stepNavigator.mobilityCompletionKey(exerciseId, mobilityId, mobilitySetIndex)


    private fun nextIncompleteStepAfter(
        state: WorkoutUiState,
        includeCurrent: Boolean = false,
    ): WorkoutStep? = stepNavigator.nextIncompleteStepAfter(state, includeCurrent)



    private fun shouldConfirmAdaptiveRestChange(baseRest: Int, adaptiveRest: Int): Boolean {
        if (adaptiveRest <= 0 || baseRest <= 0 || adaptiveRest == baseRest) return false
        return abs(adaptiveRest - baseRest) >= 15
    }

    /** Cancels rest timer jobs/alarms without applying pending feedback/finish side-effects. */
    private fun abortRestTimerHard() {
        restTimer.abortHard()
    }

    private fun isFinishSnapshotStepCompleted(
        state: WorkoutUiState,
        visible: List<Exercise>,
        step: WorkoutStep,
    ): Boolean = when (step.type) {
        WorkoutStepType.CARDIO -> WorkoutStepRules.cardioCompletionKey(step.exerciseId, step.setIndex ?: 0) in state.completedSets
        WorkoutStepType.MOBILITY,
        WorkoutStepType.MOBILITY_GROUP -> {
            val mobilityId = step.mobilitySeriesId ?: return false
            WorkoutStepRules.mobilityStepKey(step.exerciseId, mobilityId, step.mobilitySetIndex) in
                state.mobilityCompletedExerciseIds
        }
        WorkoutStepType.MOBILITY_TOTAL -> step.stepKey in state.mobilityTotalCompletedStepKeys
        WorkoutStepType.WARMUP -> {
            val warmupId = step.warmupSetId ?: return false
            step.exerciseId in state.warmupCompletedExerciseIds ||
                WorkoutStepRules.warmupStepKey(step.exerciseId, warmupId) in state.warmupCompletedExerciseIds
        }
        WorkoutStepType.WORKING_SET -> {
            val setIndex = step.setIndex ?: return false
            val exercise = visible.firstOrNull { it.id == step.exerciseId } ?: return false
            if (exercise.isEffectivelyUnilateral() && step.side != null) {
                buildCompletedSetKey(exercise.id, setIndex, step.side) in state.completedSets
            } else {
                isSetDone(state.completedSets, exercise.id, setIndex, exercise.isEffectivelyUnilateral())
            }
        }
    }

    private fun openFinishSheet() {
        abortRestTimerHard()
        voiceController.resetFeedbackPromptFlags()
        updateUiState { state ->
            // Rotation/process recovery must reuse the original finish clock
            // and input hash instead of creating a second operation.
            val existingSnapshot = state.finishResumeSnapshot
            if (existingSnapshot != null) {
                return@updateUiState state.copy(showFinishSheet = true, finishClosedPending = false)
            }
            val visible = visibleExercises(state)
            val currentExercise = visible.getOrNull(state.currentExerciseIdx)
            val canonicalSteps = workoutStepPositions(state)
            val activeStep = state.activeStepKey?.let { key -> canonicalSteps.firstOrNull { it.stepKey == key } }
            val snapshotExercise = activeStep?.exerciseId
                ?.let { exerciseId -> visible.firstOrNull { it.id == exerciseId } }
                ?: currentExercise
            val snapshotSetIdx = activeStep?.setIndex ?: state.currentSetIdx
            val snapshotExerciseIdx = snapshotExercise?.let(visible::indexOf)?.takeIf { it >= 0 }
            val lastRenderableStep = canonicalSteps.asReversed().firstOrNull { step ->
                isFinishSnapshotStepCompleted(state, visible, step)
            }
            val snapshot = FinishResumeSnapshot(
                exerciseId = snapshotExercise?.id ?: activeStep?.exerciseId,
                setId = snapshotExercise?.sets?.getOrNull(snapshotSetIdx)?.id,
                side = state.editingState?.side ?: activeStep?.side,
                activeStepKey = activeStep?.stepKey,
                editingState = state.editingState,
                skippedExerciseIds = state.skippedExerciseIds,
                lastRenderableStepKey = lastRenderableStep?.stepKey,
                currentExerciseIdx = snapshotExerciseIdx ?: state.currentExerciseIdx,
                currentSetIdx = snapshotSetIdx,
                finishOperationId = UUID.randomUUID().toString(),
                completionInstantIso = Instant.now().toString(),
                completedSetInputHash = com.example.kpkn.domain.workout.WorkoutCompletionFingerprint.completedSetInputHash(state.completedSets),
            )
            state.copy(
                showFinishSheet = true,
                finishClosedPending = false,
                finishResumeSnapshot = snapshot,
                postExerciseTargetIdx = -1,
                postExerciseFeedbackTarget = null,
                pendingPostExerciseIdx = -1,
                pendingPostExerciseId = null,
                pendingPostExerciseTargetStepKey = null,
                showPostExerciseSheet = false,
                pendingRestSuggestion = null,
                restModalState = null,
                editingState = null,
                continuityTransitionTarget = null,
                continuityFeedbackExerciseId = null,
                isRestTimerRunning = false,
            )
        }
        persistOngoingState()
    }

    fun announceWorkoutSessionSummary(summary: WorkoutSessionSummary) {
        if (!voiceController.isEnabled()) return
        if (summary.isPlaceholder) return
        val nextSessionText = repository.programs.value.firstOrNull { it.id == programId }?.let { program ->
            val projection = ProgramCalendarEngine.project(program)
            val today = java.time.LocalDate.now()
            program.macrocycles.asSequence()
                .flatMap { it.blocks.asSequence() }
                .flatMap { it.mesocycles.asSequence() }
                .flatMap { it.weeks.asSequence() }
                .flatMap { week -> week.sessions.asSequence().map { session -> week.id to session } }
                .mapNotNull { (weekId, session) ->
                    projection.scheduledDateFor(session, weekId)?.takeIf { !it.isBefore(today) }?.let { it to session.name }
                }
                .minByOrNull { it.first }
                ?.let { (date, name) ->
                    val days = java.time.temporal.ChronoUnit.DAYS.between(today, date)
                    if (days == 0L) "Tu próxima sesión es $name hoy."
                    else "Tu próxima sesión es $name en $days días."
                }
        } ?: "No existe una próxima sesión programada fiable."
        val discomfortText = if (summary.discomforts.isEmpty()) {
            "No registraste molestias."
        } else {
            "Molestias: ${summary.discomforts.joinToString("; ")} ."
        }
        voiceController.announceSessionSummary(
            "Registraste ${summary.recordedSets} series en ${summary.durationMinutes} minutos. $discomfortText " +
                "$nextSessionText Para finalizar, di sesión terminada.",
        )
    }


    private fun carryOrHydrateTagsForVariant(
        state: WorkoutUiState,
        preview: WorkoutUiState,
        modeExercises: List<Exercise>,
    ): WorkoutUiState {
        val previousByCanonical = state.session
            ?.let { sessionForActiveMode(it, state.activeMode).allExercises() }
            .orEmpty()
            .mapNotNull { prevEx ->
                val tagIds = state.activeTagsByExercise[prevEx.id] ?: return@mapNotNull null
                val tagName = state.exerciseTags[prevEx.id] ?: return@mapNotNull null
                canonicalExerciseKey(prevEx).lowercase() to (tagName to tagIds)
            }
            .toMap()
        val updatedUserTags = state.userCreatedTags.toMutableMap()
        val addedNames = mutableMapOf<String, String>()
        val addedIds = mutableMapOf<String, List<String>>()
        modeExercises.forEach { ex ->
            if (ex.id in preview.activeTagsByExercise) return@forEach
            val exKey = canonicalExerciseKey(ex)
            val mergedTags = (repository.getWorkoutTagsForExercise(exKey) + updatedUserTags[exKey].orEmpty())
                .distinctBy { it.id }
                .toMutableList()
            val anyNonDefaultOwnsUntagged = mergedTags.any {
                !it.isDefault && !WorkoutTagResolver.isDefaultName(it.name) && it.ownsUntaggedHistory
            }
            val existingDefault = mergedTags.firstOrNull { it.isDefault || WorkoutTagResolver.isDefaultName(it.name) }
            val defaultTag = existingDefault?.let { existing ->
                existing.copy(isDefault = true, ownsUntaggedHistory = !anyNonDefaultOwnsUntagged).also { upd ->
                    if (upd != existing) repository.upsertWorkoutTag(upd)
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
            val defIdx = mergedTags.indexOfFirst { it.id == defaultTag.id }
            if (defIdx >= 0) mergedTags[defIdx] = defaultTag else mergedTags += defaultTag
            updatedUserTags[exKey] = mergedTags

            val explicitTag = ex.workoutTagId?.let { id -> mergedTags.firstOrNull { it.id == id } }
            val carriedTag = if (explicitTag == null) {
                previousByCanonical[exKey.lowercase()]?.second?.firstOrNull()?.let { cid ->
                    mergedTags.firstOrNull { it.id == cid }
                }
            } else null
            val chosen = explicitTag
                ?: carriedTag
                ?: mergedTags.filterNot { it.isDefault || WorkoutTagResolver.isDefaultName(it.name) }
                    .filter { it.lastUsedAtIso.isNotBlank() }
                    .maxByOrNull { it.lastUsedAtIso }
                ?: defaultTag
            addedNames[ex.id] = chosen.name
            addedIds[ex.id] = listOf(chosen.id)
        }
        if (addedIds.isEmpty()) return preview
        return preview.copy(
            userCreatedTags = updatedUserTags,
            exerciseTags = preview.exerciseTags + addedNames,
            activeTagsByExercise = preview.activeTagsByExercise + addedIds,
        )
    }

    fun setActiveMode(mode: WeekVariant) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        if (state.activeMode == mode) return
        if (!cardioTimerAllowsVariantChange(state.cardioTimerState)) {
            showWorkoutToast(CARDIO_SERIES_CHANGE_BLOCKED_NOTICE)
            return
        }
        val session = state.session
        if (session != null && mode != WeekVariant.A) {
            val materialized = when (mode) {
                WeekVariant.B -> session.sessionB
                WeekVariant.C -> session.sessionC
                WeekVariant.D -> session.sessionD
                WeekVariant.A -> session
            }
            if (materialized == null) {
                showWorkoutToast("El modo ${mode.name} no está materializado en esta sesión.")
                return
            }
        }

        val rawPreview = switchRecordedWorkoutVariant(state, mode)
        val modeExercises = visibleExercises(rawPreview)
        val preview = carryOrHydrateTagsForVariant(state, rawPreview, modeExercises)
        val (resolvedExerciseIdx, resolvedSetIdx) = resolveResumePosition(
            exercises = modeExercises,
            completedSets = preview.completedSets,
            preferredExerciseId = null,
            preferredSetId = null,
        )

        val candidate = preview.copy(currentExerciseIdx = resolvedExerciseIdx, currentSetIdx = resolvedSetIdx)
        commitLiveMutation(state, candidate.copy(activeStepKey = nextIncompleteStepAfter(candidate, includeCurrent = true)?.stepKey)) { refreshLoadSuggestions(_uiState.value) }
    }

    fun createLiveSuperset(
        exerciseIds: List<String>,
        partId: String? = null,
        restBetween: Int = 60,
        restAfter: Int = 120,
        rounds: Int? = null,
        undoLabel: String = "Crear superserie",
        existingGroupId: String? = null,
    ) {
        val state = _uiState.value
        val base = state.session ?: return
        val targetIds = exerciseIds.distinct()
        if (targetIds.size < 2) return
        val snapshot = captureGodModeUndoSnapshot(undoLabel)
        val groupId = existingGroupId ?: java.util.UUID.randomUUID().toString()
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            SupersetRules.createSuperset(
                session = modeSession,
                groupId = groupId,
                exerciseIds = targetIds,
                restBetweenExercises = restBetween,
                restAfterSuperset = restAfter,
                rounds = rounds?.coerceAtLeast(1),
                anchorPartId = partId,
                anchorExerciseId = targetIds.firstOrNull(),
            )
        }
        if (updatedSession == base) return
        val activeUpdated = sessionForActiveMode(updatedSession, state.activeMode)
        val createdGroup = activeUpdated.allSupersetGroups().firstOrNull { it.id == groupId } ?: return
        val memberNames = targetIds.mapNotNull { id ->
            activeUpdated.allExercises().firstOrNull { it.id == id }?.name
        }
        val currentId = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.id
        val preferredId = currentId?.takeIf { it in targetIds }
            ?: targetIds.firstOrNull { id ->
                val member = activeUpdated.allExercises().firstOrNull { it.id == id } ?: return@firstOrNull false
                member.sets.indices.any { idx -> !member.isSetDone(state.completedSets, idx) }
            }
            ?: targetIds.firstOrNull()
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = preferredId,
        ) { candidate ->
            val change = PendingStructuralChange.AddSuperset(
                groupId = groupId,
                afterExerciseId = targetIds.firstOrNull(),
                newExerciseIds = targetIds,
                newExerciseNames = memberNames,
                supersetConfig = CatalogSupersetConfig(
                    rounds = rounds ?: createdGroup.rounds ?: 1,
                    restBetweenExercisesSeconds = restBetween,
                    restAfterSupersetSeconds = restAfter,
                ),
                group = createdGroup,
                activeMode = state.activeMode,
                exerciseTargets = targetIds.mapNotNull { id -> exerciseTarget(base, state.activeMode, id)?.let { id to it } }.toMap(),
            )
            enqueuePendingStructuralChange(
                candidate.copy(godModeUndoStack = candidate.godModeUndoStack + snapshot),
                change,
                showPrompt = true,
            )
        }
    }

    fun addCatalogExerciseToLiveSuperset(groupId: String, catalogExercise: ExerciseMuscleInfo) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val modeSession = sessionForActiveMode(base, state.activeMode)
        val existingMembers = SupersetRules.orderedMembers(modeSession, groupId)
        if (existingMembers.size >= 4) {
            showWorkoutToast("Máximo 4 ejercicios por superserie")
            return
        }
        val undoSnapshot = captureGodModeUndoSnapshot("Añadir a superserie")
        var newExerciseId: String? = null
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            val group = modeSession.allSupersetGroups().firstOrNull { it.id == groupId } ?: return@withModeSession modeSession
            val members = SupersetRules.orderedMembers(modeSession, groupId)
            val template = members.firstOrNull() ?: return@withModeSession modeSession

            val generatedId = UUID.randomUUID().toString()
            newExerciseId = generatedId
            val newExercise = template.copy(
                id = generatedId,
                occurrenceId = null,
                recipeDayId = null,
                recipeSlotId = null,
                sets = template.sets.ifEmpty { listOf(ExerciseSet(id = UUID.randomUUID().toString())) }
                    .map { it.copy(id = UUID.randomUUID().toString()) },
                warmupSets = emptyList(),
                mobilitySeries = emptyList(),
                supersetGroupRef = groupId,
                supersetId = groupId,
                supersetRestBetween = group.restBetweenExercises,
                supersetRestAfter = group.restAfterSuperset,
            ).replacedWithCatalogExercise(
                info = catalogExercise,
                selectedAspects = CatalogSelectionDraftBridge.consume(catalogExercise.id)?.selectedAspects,
            ).copy(occurrenceId = null, recipeDayId = null, recipeSlotId = null)

            val memberIds = members.map { it.id }
            val inserted = insertExerciseAfterSupersetMembers(modeSession, memberIds, newExercise)
            SupersetRules.createSuperset(
                session = inserted,
                groupId = groupId,
                exerciseIds = memberIds + generatedId,
                restBetweenExercises = group.restBetweenExercises,
                restAfterSuperset = group.restAfterSuperset,
                rounds = group.rounds,
                anchorPartId = group.visualPlacement?.partId,
                anchorExerciseId = group.visualPlacement?.anchorExerciseId ?: memberIds.firstOrNull(),
            )
        }
        if (updatedSession == base) return
        val activeUpdated = sessionForActiveMode(updatedSession, state.activeMode)
        val updatedGroup = activeUpdated.allSupersetGroups().firstOrNull { it.id == groupId } ?: return
        val memberIds = updatedGroup.exerciseOrder
        val memberExercises = activeUpdated.allExercises().filter { it.id in memberIds }
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = newExerciseId,
            persistToProgram = false,
            candidateTransform = { current ->
                val change = PendingStructuralChange.AddSuperset(
                    groupId = groupId,
                    afterExerciseId = memberIds.firstOrNull(),
                    newExerciseIds = memberIds,
                    newExerciseNames = memberExercises.map { it.name },
                    supersetConfig = CatalogSupersetConfig(
                        rounds = updatedGroup.rounds ?: 1,
                        restBetweenExercisesSeconds = updatedGroup.restBetweenExercises,
                        restAfterSupersetSeconds = updatedGroup.restAfterSuperset,
                    ),
                    group = updatedGroup,
                    activeMode = state.activeMode,
                    exerciseTargets = memberExercises
                        .filter { it.id != newExerciseId }
                        .associate { it.id to LiveExerciseSlotIdentity.from(it, activeUpdated) },
                    afterExerciseTarget = memberIds.firstOrNull()?.let { exerciseTarget(base, state.activeMode, it) },
                    addedExercises = listOfNotNull(memberExercises.firstOrNull { it.id == newExerciseId }),
                )
                enqueuePendingStructuralChange(
                    current.copy(godModeUndoStack = current.godModeUndoStack + undoSnapshot),
                    change,
                    showPrompt = true,
                )
            },
        )
    }

    fun addExercisesAsLiveSuperset(
        catalogExercises: List<ExerciseMuscleInfo>,
        config: CatalogSupersetConfig? = null,
        targetExerciseId: String? = null,
    ) {
        if (!canMutateLivePlan()) return
        if (catalogExercises.size < 2) return
        val state = _uiState.value
        val base = state.session ?: return
        val effectiveConfig = config ?: CatalogSupersetConfig()
        val groupId = UUID.randomUUID().toString()
        val newExerciseIds = mutableListOf<String>()
        val newExerciseNames = mutableListOf<String>()

        var createdExercises: List<Exercise> = emptyList()
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            var currentSession = modeSession
            val requestedAnchor = targetExerciseId
                ?.let { id -> modeSession.allExercises().firstOrNull { it.id == id } }
            val anchorExerciseId = requestedAnchor?.let { anchor ->
                val existingGroupId = anchor.supersetGroupRefOrLegacyId()
                if (existingGroupId == null) {
                    anchor.id
                } else {
                    SupersetRules.orderedMembers(modeSession, existingGroupId).lastOrNull()?.id ?: anchor.id
                }
            }
            var insertionAnchor = anchorExerciseId
            createdExercises = catalogExercises.map { info ->
                val newId = UUID.randomUUID().toString()
                newExerciseIds.add(newId)
                newExerciseNames.add(info.name)
                val baseEx = Exercise(
                    id = newId,
                    name = info.name,
                    exerciseDbId = info.id,
                    sets = (0 until effectiveConfig.rounds.coerceAtLeast(1)).map {
                        ExerciseSet(
                            id = UUID.randomUUID().toString(),
                            targetReps = 10,
                            targetRPE = 8.0,
                            loadModeV2 = LoadModeV2.LOAD,
                        )
                    },
                    restTime = effectiveConfig.restBetweenExercisesSeconds,
                    supersetGroupRef = groupId,
                    supersetId = groupId,
                    supersetRestBetween = effectiveConfig.restBetweenExercisesSeconds,
                    supersetRestAfter = effectiveConfig.restAfterSupersetSeconds,
                ).replacedWithCatalogExercise(
                    info = info,
                    selectedAspects = CatalogSelectionDraftBridge.consume(info.id)?.selectedAspects,
                )
                currentSession = if (insertionAnchor == null) {
                    structuralPersistence.insertExerciseAtEnd(currentSession, baseEx)
                } else {
                    structuralPersistence.insertExerciseAfter(currentSession, insertionAnchor, baseEx)
                }
                insertionAnchor = newId
                baseEx
            }
            val anchorPartId = anchorExerciseId?.let { anchorId ->
                currentSession.parts.firstOrNull { part -> part.exercises.any { it.id == anchorId } }?.id
            }
            SupersetRules.createSuperset(
                session = currentSession,
                groupId = groupId,
                exerciseIds = newExerciseIds,
                restBetweenExercises = effectiveConfig.restBetweenExercisesSeconds,
                restAfterSuperset = effectiveConfig.restAfterSupersetSeconds,
                rounds = effectiveConfig.rounds,
                anchorPartId = anchorPartId,
                anchorExerciseId = newExerciseIds.firstOrNull() ?: anchorExerciseId,
            )
        }

        if (updatedSession == base) return
        val activeUpdated = sessionForActiveMode(updatedSession, state.activeMode)
        val createdGroup = activeUpdated.allSupersetGroups().firstOrNull { it.id == groupId } ?: return
        val undoSnapshot = captureGodModeUndoSnapshot("Crear superserie")
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = newExerciseIds.firstOrNull(),
            persistToProgram = false,
            candidateTransform = {
                val change = PendingStructuralChange.AddSuperset(
                    groupId = groupId,
                    afterExerciseId = targetExerciseId,
                    newExerciseIds = newExerciseIds,
                    newExerciseNames = newExerciseNames,
                    supersetConfig = effectiveConfig,
                    group = createdGroup,
                    activeMode = state.activeMode,
                    afterExerciseTarget = targetExerciseId?.let { id -> exerciseTarget(base, state.activeMode, id) },
                    addedExercises = createdExercises,
                )
                enqueuePendingStructuralChange(
                    it.copy(godModeUndoStack = it.godModeUndoStack + undoSnapshot),
                    change,
                    showPrompt = true,
                )
            },
        )
    }

    private fun insertExerciseAfterSupersetMembers(
        session: Session,
        memberIds: List<String>,
        exercise: Exercise,
    ): Session = WorkoutStructuralEditor.insertExerciseAfterSupersetMembers(session, memberIds, exercise)

    fun dissolveLiveSuperset(groupId: String, preferredExerciseId: String? = null) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val memberNames = visibleExercises(state)
            .filter { it.supersetGroupRefOrLegacyId() == groupId }
            .map { it.name }
        val snapshot = captureGodModeUndoSnapshot("Disolver superserie")
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            SupersetRules.dissolve(modeSession, groupId)
        }
        if (updatedSession == base) return
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = preferredExerciseId,
            persistToProgram = false,
            candidateTransform = {
                val change = PendingStructuralChange.DissolveSuperset(
                    groupId = groupId,
                    exerciseNames = memberNames,
                    targetExercises = sessionForActiveMode(base, state.activeMode).let { modeSession ->
                        modeSession.allExercises()
                            .filter { ex -> ex.supersetGroupRefOrLegacyId() == groupId }
                            .map { ex -> LiveExerciseSlotIdentity.from(ex, modeSession) }
                    },
                )
                enqueuePendingStructuralChange(
                    it.copy(godModeUndoStack = it.godModeUndoStack + snapshot),
                    change,
                    showPrompt = true,
                )
            },
        )
    }

    fun removeExerciseFromLiveSuperset(exerciseId: String) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val baseMode = sessionForActiveMode(base, state.activeMode)
        val groupId = visibleExercises(state).firstOrNull { it.id == exerciseId }
            ?.supersetGroupRefOrLegacyId()
            ?: return
        val oldMembers = baseMode.allExercises().filter { it.supersetGroupRefOrLegacyId() == groupId }
        val snapshot = captureGodModeUndoSnapshot("Sacar de superserie")
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            SupersetRules.removeExercise(modeSession, groupId, exerciseId)
        }
        if (updatedSession == base) return
        val nextMode = sessionForActiveMode(updatedSession, state.activeMode)
        val nextGroup = nextMode.allSupersetGroups().firstOrNull { it.id == groupId }
        val queuedChange: PendingStructuralChange = if (nextGroup == null || nextGroup.exerciseOrder.size < 2) {
            PendingStructuralChange.DissolveSuperset(
                groupId = groupId,
                exerciseNames = oldMembers.map { it.name },
                targetExercises = oldMembers.map { LiveExerciseSlotIdentity.from(it, baseMode) },
            )
        } else {
            val remainingMembers = nextGroup.exerciseOrder.mapNotNull { id -> nextMode.allExercises().firstOrNull { it.id == id } }
            PendingStructuralChange.AddSuperset(
                groupId = groupId,
                afterExerciseId = nextGroup.exerciseOrder.firstOrNull(),
                newExerciseIds = nextGroup.exerciseOrder,
                newExerciseNames = remainingMembers.map { it.name },
                supersetConfig = CatalogSupersetConfig(
                    rounds = nextGroup.rounds ?: 1,
                    restBetweenExercisesSeconds = nextGroup.restBetweenExercises,
                    restAfterSupersetSeconds = nextGroup.restAfterSuperset,
                ),
                group = nextGroup,
                activeMode = state.activeMode,
                exerciseTargets = remainingMembers.associate { ex ->
                    ex.id to LiveExerciseSlotIdentity.from(ex, baseMode)
                },
            )
        }
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = exerciseId,
            candidateTransform = {
                enqueuePendingStructuralChange(
                    it.copy(godModeUndoStack = it.godModeUndoStack + snapshot),
                    queuedChange,
                    showPrompt = false,
                )
            },
        )
    }

    fun joinExerciseToLiveSuperset(exerciseId: String, groupId: String) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val modeSession = sessionForActiveMode(base, state.activeMode)
        val memberIds = SupersetRules.orderedMembers(modeSession, groupId).map { it.id }
        if (memberIds.size >= 4) {
            showWorkoutToast("Máximo 4 ejercicios por superserie")
            return
        }
        val mergedMemberIds = (memberIds + exerciseId).distinct()
        if (mergedMemberIds.size < 2) return
        if (mergedMemberIds.size > 4) {
            showWorkoutToast("Máximo 4 ejercicios por superserie")
            return
        }
        val group = modeSession.allSupersetGroups().firstOrNull { it.id == groupId } ?: return
        createLiveSuperset(
            mergedMemberIds,
            partId = group.visualPlacement?.partId,
            restBetween = group.restBetweenExercises,
            restAfter = group.restAfterSuperset,
            rounds = group.rounds,
            undoLabel = "Unir a superserie",
            existingGroupId = groupId,
        )
    }

    fun moveLiveExerciseToPart(exerciseId: String, targetPartId: String) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val snapshot = captureGodModeUndoSnapshot("Mover de grupo")
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            val sourcePartId = modeSession.parts.firstOrNull { part ->
                part.exercises.any { it.id == exerciseId }
            }?.id
            if (sourcePartId == targetPartId) return@withModeSession modeSession
            SessionEditorMoveEngine.move(
                modeSession,
                SessionEditorMoveRequest(
                    sourcePartId = sourcePartId,
                    exerciseId = exerciseId,
                    targetPartId = targetPartId,
                    targetIndex = null,
                    moveAsGroup = false,
                ),
            )
        }
        if (updatedSession == base) return
        val reorderChange = buildReorderPendingChange(base, updatedSession, state.activeMode, isGlobal = true)
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = exerciseId,
            persistToProgram = false,
            candidateTransform = {
                enqueuePendingStructuralChange(
                    it.copy(godModeUndoStack = it.godModeUndoStack + snapshot),
                    reorderChange,
                    showPrompt = false,
                )
            },
        )
    }

    fun updateLiveSupersetRest(groupId: String, restBetween: Int?, restAfter: Int?, rounds: Int?) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val baseMode = sessionForActiveMode(base, state.activeMode)
        val currentExerciseId = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.id
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            SupersetRules.updateRest(
                session = modeSession,
                groupId = groupId,
                restBetweenExercises = restBetween,
                restAfterSuperset = restAfter,
                rounds = rounds,
            )
        }
        if (updatedSession == base) return
        val nextMode = sessionForActiveMode(updatedSession, state.activeMode)
        val updatedGroup = nextMode.allSupersetGroups().firstOrNull { it.id == groupId }
        val queuedChange = updatedGroup?.let { grp ->
            val members = grp.exerciseOrder.mapNotNull { id -> nextMode.allExercises().firstOrNull { it.id == id } }
            PendingStructuralChange.AddSuperset(
                groupId = groupId,
                afterExerciseId = grp.exerciseOrder.firstOrNull(),
                newExerciseIds = grp.exerciseOrder,
                newExerciseNames = members.map { it.name },
                supersetConfig = CatalogSupersetConfig(
                    rounds = grp.rounds ?: 1,
                    restBetweenExercisesSeconds = grp.restBetweenExercises,
                    restAfterSupersetSeconds = grp.restAfterSuperset,
                ),
                group = grp,
                activeMode = state.activeMode,
                exerciseTargets = members.associate { ex -> ex.id to LiveExerciseSlotIdentity.from(ex, baseMode) },
            )
        }
        applySessionMutation(updatedSession, preferredExerciseId = currentExerciseId)
        if (queuedChange != null) {
            updateUiState { enqueuePendingStructuralChange(it, queuedChange, showPrompt = false) }
        }
    }

    fun moveExercise(exerciseId: String, direction: Int) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            modeSession.moveExerciseById(exerciseId, direction)
        }
        if (updatedSession == base) return

        val reorderChange = buildReorderPendingChange(base, updatedSession, state.activeMode, isGlobal = false)
        val currentId = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.id
        applySessionMutation(updatedSession, preferredExerciseId = currentId)
        updateUiState { enqueuePendingStructuralChange(it, reorderChange, showPrompt = false) }
    }

    fun reorderExercises(partId: String?, orderedExerciseIds: List<String>) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val currentExerciseId = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.id
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            modeSession.reorderExercisesByIds(partId, orderedExerciseIds.distinct())
        }
        if (updatedSession == base) return

        val reorderChange = buildReorderPendingChange(base, updatedSession, state.activeMode, isGlobal = partId == null)
        applySessionMutation(updatedSession, preferredExerciseId = currentExerciseId, persistToProgram = false)
        updateUiState { enqueuePendingStructuralChange(it, reorderChange, showPrompt = false) }
    }

    private fun buildReorderPendingChange(
        base: Session,
        updatedSession: Session,
        activeMode: WeekVariant,
        isGlobal: Boolean,
        originalPartMap: Map<String, String> = emptyMap(),
    ): PendingStructuralChange.ReorderExercises {
        val activeSession = sessionForActiveMode(updatedSession, activeMode)
        val allOrdered = activeSession.allExercises()
        val ids = allOrdered.map { it.id }
        val orderedCanonicalKeys = allOrdered.map { it.resolvedCanonicalExerciseId() }
        val orderedPartKeys = allOrdered.map { exercise ->
            activeSession.parts.firstOrNull { part -> part.exercises.any { it.id == exercise.id } }?.name
        }
        return PendingStructuralChange.ReorderExercises(
            orderedExerciseIds = ids,
            originalPartMap = originalPartMap,
            isGlobal = isGlobal,
            orderedExerciseCanonicalKeys = orderedCanonicalKeys,
            orderedExercisePartKeys = orderedPartKeys,
            orderedExerciseTargets = ids.mapNotNull { id -> exerciseTarget(base, activeMode, id) },
        )
    }

    /**
     * Ordena la sesión en vivo con [LiveSessionReorder] (LV4, 10.1): el orden pedido SE APLICA (si para lograrlo un ejercicio cambia de
     * grupo, cambia) y los ejercicios que no vienen en la lista (los omitidos) se conservan. Antes, el reparto por partes ignoraba en
     * silencio el orden que no cabía en ellas y, sin partes, se llevaba por delante los omitidos.
     */
    private fun reorderLive(orderedExerciseIds: List<String>) {
        val state = _uiState.value
        val base = state.session ?: return
        val currentExerciseId = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.id
        val ids = orderedExerciseIds.distinct()
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            LiveSessionReorder.plan(modeSession, ids).session
        }
        if (updatedSession == base) return
        applySessionMutation(updatedSession, preferredExerciseId = currentExerciseId, persistToProgram = false)
    }

    fun reorderExercisesPreservingParts(orderedExerciseIds: List<String>) = reorderLive(orderedExerciseIds)

    @Suppress("UNUSED_PARAMETER")
    fun reorderExercisesGlobally(orderedExerciseIds: List<String>, originalPartMap: Map<String, String>) =
        reorderLive(orderedExerciseIds)

    fun applyReorderAndPromptPersistence(orderedExerciseIds: List<String>, originalPartMap: Map<String, String>, isGlobal: Boolean) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val ids = orderedExerciseIds.distinct()
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            LiveSessionReorder.plan(modeSession, ids).session
        }
        if (updatedSession == base) return
        val snapshot = captureGodModeUndoSnapshot("Reordenar ejercicios")
        val activeSession = sessionForActiveMode(updatedSession, state.activeMode)
        val orderedCanonicalKeys = activeSession.allExercises().map { it.resolvedCanonicalExerciseId() }
        // Nombre de la parte de cada ejercicio, en el mismo orden que las claves de arriba (null = suelto).
        val orderedPartKeys = activeSession.allExercises().map { exercise ->
            activeSession.parts.firstOrNull { part -> part.exercises.any { it.id == exercise.id } }?.name
        }
        val currentExerciseId = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.id
        // El «Deshacer» y la pregunta de guardado viajan en el candidato: el commit publica después y no debe pisarlos (LV4).
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = currentExerciseId,
            persistToProgram = false,
            candidateTransform = {
                val change = PendingStructuralChange.ReorderExercises(
                    orderedExerciseIds = ids,
                    originalPartMap = originalPartMap,
                    isGlobal = isGlobal,
                    orderedExerciseCanonicalKeys = orderedCanonicalKeys,
                    orderedExercisePartKeys = orderedPartKeys,
                    orderedExerciseTargets = ids.mapNotNull { id -> exerciseTarget(base, state.activeMode, id) },
                )
                enqueuePendingStructuralChange(
                    it.copy(godModeUndoStack = it.godModeUndoStack + snapshot),
                    change,
                    showPrompt = true,
                )
            },
        )
    }

    fun updateExerciseDefinition(exerciseId: String, persistToProgram: Boolean = false, transform: (Exercise) -> Exercise) {
        updateExerciseDefinitionConfirmed(exerciseId, persistToProgram, transform, persistReferences = true)
    }

    /** Confirmation boundary for the editable exercise sheet; setup/recording paths stay session-only. */
    fun saveExerciseDefinitionFromEditSheet(exerciseId: String, draft: Exercise, onResult: (Boolean) -> Unit = {}) {
        updateExerciseDefinitionConfirmed(
            exerciseId = exerciseId,
            persistToProgram = false,
            transform = { current -> draft.copy(id = current.id) },
            persistReferences = true,
            promptForPrescription = true,
            onResult = onResult,
        )
    }

    /**
     * Saves planned-set edits by applying only prescription fields to the latest live exercise
     * by stable set ID, then offers the same persistence scope as the full exercise editor.
     * Recorded execution state and unrelated live edits remain intact.
     */
    fun saveExercisePrescriptionFromLiveConfig(exerciseId: String, editedSetsById: Map<String, ExerciseSet>) {
        if (editedSetsById.isEmpty()) return
        updateExerciseDefinitionConfirmed(
            exerciseId = exerciseId,
            persistToProgram = false,
            transform = { current ->
                current.copy(
                    sets = current.sets.map { currentSet ->
                        editedSetsById[currentSet.id]?.let { edited ->
                            val normalized = WorkoutEditingRules.normalizeLiveEditedSet(current.trainingMode, edited)
                            SetPrescriptionSnapshot.from(normalized).applyTo(currentSet)
                        } ?: currentSet
                    },
                )
            },
            persistReferences = false,
            promptForPrescription = true,
            normalizeLiveEdit = false,
        )
    }

    /**
     * Pulido v1 (15): «Registrar ROM» de «Detalle del registro» fija `Exercise.trackRom` en el ejercicio de la sesión en curso, el mismo dato
     * que el interruptor del editor de entreno: las series que quedan nacen con el slider de ROM (o sin él). Solo toca el plan del programa con [persistToProgram].
     */
    fun setExerciseTrackRom(
        exerciseId: String,
        trackRom: Boolean,
        persistToProgram: Boolean = false,
        plannedRom: PlannedRomTarget? = null,
    ) {
        var resolvedPlannedRom: PlannedRomTarget? = plannedRom
        updateExerciseDefinition(exerciseId, persistToProgram = persistToProgram) { exercise ->
            val nextPlannedRom = if (trackRom) {
                plannedRom ?: exercise.plannedRom ?: com.example.kpkn.domain.workout.RomTargetCatalog.defaultForMode(
                    RomScaleMode.PERCENT,
                )
            } else {
                exercise.plannedRom
            }
            resolvedPlannedRom = nextPlannedRom
            if (exercise.trackRom == trackRom && exercise.plannedRom == nextPlannedRom) {
                exercise
            } else {
                exercise.copy(trackRom = trackRom, plannedRom = nextPlannedRom)
            }
        }
        // «Guardar también en el programa»: sin él, el ROM vale solo para esta sesión.
        if (persistToProgram) viewModelScope.launch {
            awaitPendingLiveMutation()
            structuralPersistence.persistExerciseTrackRom(exerciseId, trackRom, resolvedPlannedRom)
        }
    }

    private fun updateExerciseDefinitionConfirmed(exerciseId: String, persistToProgram: Boolean,
        transform: (Exercise) -> Exercise, persistReferences: Boolean, promptForPrescription: Boolean = false,
        normalizeLiveEdit: Boolean = true, onResult: ((Boolean) -> Unit)? = null) {
        if (!canMutateLivePlan()) { onResult?.invoke(false); return }
        val state = _uiState.value
        val base = state.session ?: run { onResult?.invoke(false); return }
        val previous = sessionForActiveMode(base, state.activeMode).allExercises().firstOrNull { it.id == exerciseId } ?: run { onResult?.invoke(false); return }
        val proposed = previous?.let { current ->
            val transformed = transform(current)
            if (normalizeLiveEdit) WorkoutEditingRules.normalizeLiveEditedExercise(transformed) else transformed
        } ?: run { onResult?.invoke(false); return }
        val changesLaterality = proposed.isEffectivelyUnilateral() != previous.isEffectivelyUnilateral()
        if (changesLaterality && previous.sets.indices.any { index ->
            val keys = previous.completionKeysForSet(index)
            keys.any { it in state.completedSets } && !keys.all { it in state.completedSets }
        }) {
            showWorkoutToast("Completa u omite el lado pendiente antes de cambiar la lateralidad.")
            onResult?.invoke(false)
            return
        }
        // El editor ya contiene altas, bajas y orden explícitos; el controlador separa las series
        // realizadas al cambiar lateralidad sin reconstruir la propuesta por índice.
        val pendingOnlyDraft = proposed
        val previousSetIds = previous.sets.mapTo(mutableSetOf()) { it.id }
        val pendingOnly = assignStablePrescriptionSlots(previous, pendingOnlyDraft)
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            modeSession.replaceExerciseById(exerciseId) { pendingOnly }
        }
        if (updatedSession == base) { onResult?.invoke(true); return }
        val next = sessionForActiveMode(updatedSession, state.activeMode).allExercises().firstOrNull { it.id == exerciseId }
        if (persistReferences && next != null &&
            (previous.referenceTrainingMax != next.referenceTrainingMax ||
                previous.reference1RM != next.reference1RM ||
                previous.prFor1RM != next.prFor1RM)) {
            saveSharedLoadReferencesForLiveExercise(next)
        }
        if (persistToProgram && persistReferences && repository.getProgramById(programId) != null && next != null &&
            (previous.referenceTrainingMax != next.referenceTrainingMax || previous.reference1RM != next.reference1RM)) {
            // Only write directly to the program when caller explicitly requested immediate program persistence.
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val saved = repository.mutateProgramNow(programId) { program ->
                        repository.withConfirmedExerciseReferences(program, program, listOf(next), System.currentTimeMillis(),
                            "live-reference:${java.util.UUID.randomUUID()}", "Referencia confirmada en entrenamiento")
                    }
                    if (saved) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        if (_uiState.value.startTimeMs == state.startTimeMs && _uiState.value.session == base)
                            updateExerciseDefinitionConfirmed(
                                exerciseId,
                                persistToProgram,
                                { next },
                                persistReferences = false,
                                promptForPrescription = promptForPrescription,
                                onResult = onResult,
                            )
                        else { showWorkoutToast("Referencia guardada en el programa; la sesión cambió durante el guardado."); onResult?.invoke(false) }
                    } else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { showWorkoutToast("No se pudo guardar la referencia del programa. Se conservó la anterior."); onResult?.invoke(false) }
                } catch (failure: Exception) {
                    if (failure is kotlinx.coroutines.CancellationException) throw failure
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { showWorkoutToast("No se pudo guardar la referencia del programa. Se conservó la anterior."); onResult?.invoke(false) }
                }
            }
            return
        }
        var pendingChange: PendingStructuralChange? = null
        if (!persistToProgram && programId.isNotBlank() && repository.getProgramById(programId) != null) {
            val previousById = previous.sets.withIndex().associateBy { it.value.id }
            val pendingIds = pendingOnly.sets.mapTo(mutableSetOf()) { it.id }
            val deltas = pendingOnly.sets.mapIndexedNotNull { afterIndex, after ->
                val (beforeIndex, before) = previousById[after.id] ?: return@mapIndexedNotNull null
                val beforePrescription = SetPrescriptionSnapshot.from(before)
                val afterPrescription = SetPrescriptionSnapshot.from(after)
                PrescriptionSetDelta(
                    setOrdinal = beforeIndex,
                    targetSetId = before.id,
                    before = beforePrescription,
                    after = afterPrescription,
                    targetPlannedSlotId = before.plannedSlotId ?: after.plannedSlotId,
                )
                    .takeIf { beforePrescription != afterPrescription }
            }
            val additions = pendingOnly.sets.mapIndexedNotNull { index, after ->
                if (after.id in previousSetIds) return@mapIndexedNotNull null
                PrescriptionSetAddition(
                    setOrdinal = index,
                    sourceSetId = after.id,
                    plannedSlotId = after.plannedSlotId,
                    prescription = SetPrescriptionSnapshot.from(after),
                    afterPlannedSlotId = pendingOnly.sets.getOrNull(index - 1)?.plannedSlotId,
                    insertAtStart = index == 0,
                )
            }
            val removals = previous.sets.mapIndexedNotNull { beforeIndex, before ->
                if (before.id in pendingIds) null else PrescriptionSetRemoval(
                    sourceSetId = before.id,
                    plannedSlotId = before.plannedSlotId,
                    sourceSetOrdinal = beforeIndex,
                )
            }
            val exerciseBefore = ExerciseLevelPrescriptionSnapshot.from(previous)
            val exerciseAfter = ExerciseLevelPrescriptionSnapshot.from(pendingOnly)
            val beforeRemainingIds = previous.sets.map { it.id }.filter { it in pendingIds }
            val afterRemainingIds = pendingOnly.sets.map { it.id }.filter { it in previousSetIds }
            val setOrderIds = if (beforeRemainingIds != afterRemainingIds) {
                pendingOnly.sets.map { it.id }
            } else {
                emptyList()
            }
            if (deltas.isNotEmpty() || additions.isNotEmpty() || removals.isNotEmpty() ||
                exerciseBefore != exerciseAfter || setOrderIds.isNotEmpty()
            ) {
                pendingChange = PendingStructuralChange.UpdateExercisePrescription(
                    exerciseId = exerciseId,
                    exerciseName = displayWorkoutExerciseName(previous),
                    targetExercise = LiveExerciseSlotIdentity.from(previous, sessionForActiveMode(base, state.activeMode)),
                    setDeltas = deltas,
                    activeMode = state.activeMode,
                    sourceLogicalLineageId = liveSessionLineage(base),
                    setAdditions = additions,
                    setRemovals = removals,
                    exerciseBefore = exerciseBefore,
                    exerciseAfter = exerciseAfter,
                    setOrderIds = setOrderIds,
                    setOrderSlotIds = if (setOrderIds.isNotEmpty()) pendingOnly.sets.map { it.plannedSlotId.orEmpty() } else emptyList(),
                )
            }
        }
        val previousMutation = lastLiveMutation
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = exerciseId,
            persistToProgram = persistToProgram,
        ) { candidate ->
            pendingChange?.let { enqueuePendingStructuralChange(candidate, it, showPrompt = promptForPrescription) }
                ?: candidate
        }
        if (onResult != null) {
            val submitted = lastLiveMutation
            if (submitted == null || submitted === previousMutation) onResult(false)
            else viewModelScope.launch { onResult(submitted.await() == WorkoutMutationResult.Confirmed) }
        }
    }

    /** Pure list for preparation: only missing TM references required by this session. */
    fun missingTrainingMaxes(session: Session): List<ExerciseTrainingMax.Missing> =
        ExerciseTrainingMax.missing(repository.getProgramById(programId), session)

    fun confirmTrainingMax(exerciseId: String, kg: Double) {
        if (!kg.isFinite() || kg <= 0.0) return
        val state = _uiState.value
        val base = state.session ?: return
        val exercise = sessionForActiveMode(base, state.activeMode).allExercises().firstOrNull { it.id == exerciseId } ?: return
        if (repository.getProgramById(programId) == null) {
            sessionWithConfirmedTrainingMax(state, null, exercise, kg)?.let {
                applySessionMutation(it, preferredExerciseId = exerciseId)
            }
            return
        }
        // Save first; only a successful durable update changes the live session and clears the preparation request.
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val saved = repository.mutateProgramNow(programId) { program ->
                    val captured = ExerciseTrainingMax.capture(program, exercise, PlanLoadReferenceKind.EXERCISE_TM,
                        kg, System.currentTimeMillis(), "preparation:${java.util.UUID.randomUUID()}", "TM confirmado en la preparación")
                    repository.rematerializeExerciseReferences(captured)
                }
                if (saved) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    val current = _uiState.value
                    if(current.startTimeMs != state.startTimeMs || current.session?.id != state.session?.id)
                        return@withContext
                    sessionWithConfirmedTrainingMax(current, repository.getProgramById(programId), exercise, kg)?.let {
                        applySessionMutation(it, preferredExerciseId = exerciseId)
                    }
                } else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { showWorkoutToast("No se pudo guardar el TM. Tu referencia anterior se conserva.") }
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { showWorkoutToast("No se pudo guardar el TM. Tu referencia anterior se conserva.") }
            }
        }
    }

    // ── Serie por serie: cambiar tipo (Normal / Dropset / Rest-Pause) ───────

    fun updatePlannedSeriesTechnique(
        exerciseId: String, fromIdx: Int, toIdx: Int, technique: SeriesTechnique,
        selectedIndices: Set<Int>? = null,
    ) {
        val indices = selectedIndices?.takeIf { it.isNotEmpty() } ?: (fromIdx.coerceAtLeast(0)..toIdx.coerceAtLeast(fromIdx)).toSet()
        applyPendingSeriesTechnique(listOf(exerciseId), technique, mapOf(exerciseId to indices))
    }

    fun applyPendingSeriesTechnique(exerciseIds: List<String>, technique: SeriesTechnique,
        selected: Map<String, Set<Int>> = emptyMap()) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val updated = pendingTechniqueMutation(state, exerciseIds.toSet(), technique, selected) ?: return
        if (updated == state.session) return
        val undoSnapshot = captureGodModeUndoSnapshot(when (technique) {
            SeriesTechnique.DROPSET -> "Convertir a dropset"
            SeriesTechnique.REST_PAUSE -> "Convertir a rest-pause"
            SeriesTechnique.NORMAL -> "Quitar técnica de serie"
        })
        val current = visibleExercises(state).getOrNull(state.currentExerciseIdx)
        val currentSetId = current?.sets?.getOrNull(state.currentSetIdx)?.id
        val baseSession = state.session
        val modeBefore = baseSession?.let { sessionForActiveMode(it, state.activeMode) }
        val modeAfter = sessionForActiveMode(updated, state.activeMode)
        val techChanges = if (baseSession != null && modeBefore != null &&
            programId.isNotBlank() && repository.getProgramById(programId) != null
        ) {
            exerciseIds.distinct().mapNotNull { id ->
                val prevEx = modeBefore.allExercises().firstOrNull { it.id == id } ?: return@mapNotNull null
                val nextEx = modeAfter.allExercises().firstOrNull { it.id == id } ?: return@mapNotNull null
                if (prevEx == nextEx) return@mapNotNull null
                val prevById = prevEx.sets.withIndex().associateBy { it.value.id }
                val nextIds = nextEx.sets.mapTo(mutableSetOf()) { it.id }
                val prevIds = prevEx.sets.mapTo(mutableSetOf()) { it.id }
                val deltas = nextEx.sets.mapIndexedNotNull { _, after ->
                    val (beforeIndex, before) = prevById[after.id] ?: return@mapIndexedNotNull null
                    val beforeSnap = SetPrescriptionSnapshot.from(before)
                    val afterSnap = SetPrescriptionSnapshot.from(after)
                    PrescriptionSetDelta(
                        setOrdinal = beforeIndex,
                        targetSetId = before.id,
                        before = beforeSnap,
                        after = afterSnap,
                        targetPlannedSlotId = before.plannedSlotId ?: after.plannedSlotId,
                    ).takeIf { beforeSnap != afterSnap }
                }
                val additions = nextEx.sets.mapIndexedNotNull { index, after ->
                    if (after.id in prevIds) return@mapIndexedNotNull null
                    PrescriptionSetAddition(
                        setOrdinal = index,
                        sourceSetId = after.id,
                        plannedSlotId = after.plannedSlotId,
                        prescription = SetPrescriptionSnapshot.from(after),
                        afterPlannedSlotId = nextEx.sets.getOrNull(index - 1)?.plannedSlotId,
                        insertAtStart = index == 0,
                    )
                }
                val removals = prevEx.sets.mapIndexedNotNull { beforeIndex, before ->
                    if (before.id in nextIds) null else PrescriptionSetRemoval(
                        sourceSetId = before.id,
                        plannedSlotId = before.plannedSlotId,
                        sourceSetOrdinal = beforeIndex,
                    )
                }
                if (deltas.isEmpty() && additions.isEmpty() && removals.isEmpty()) return@mapNotNull null
                PendingStructuralChange.UpdateExercisePrescription(
                    exerciseId = id,
                    exerciseName = displayWorkoutExerciseName(prevEx),
                    targetExercise = LiveExerciseSlotIdentity.from(prevEx, modeBefore),
                    setDeltas = deltas,
                    activeMode = state.activeMode,
                    sourceLogicalLineageId = liveSessionLineage(baseSession),
                    setAdditions = additions,
                    setRemovals = removals,
                )
            }
        } else emptyList()
        structuralPersistence.applySessionMutation(
            updated,
            preferredExerciseId = current?.id,
            preferredSetId = currentSetId,
            candidateTransform = { cur ->
                val withUndo = cur.copy(godModeUndoStack = cur.godModeUndoStack + undoSnapshot)
                techChanges.fold(withUndo) { acc, change ->
                    enqueuePendingStructuralChange(acc, change, showPrompt = false)
                }
            },
        )
        val updatedState = state.copy(session = updated)
        val updatedVisible = visibleExercises(updatedState)
        val activeEx = current?.id?.let { id -> updatedVisible.firstOrNull { it.id == id } }
            ?: updatedVisible.getOrNull(state.currentExerciseIdx)
        val activeSet = currentSetId?.let { setId -> activeEx?.sets?.firstOrNull { it.id == setId } }
            ?: activeEx?.sets?.getOrNull(state.currentSetIdx)
        if (state.isRestTimerRunning &&
            activeEx != null &&
            activeEx.id in exerciseIds &&
            activeSet != null &&
            activeSet.isVolumeReplacedTechnique() &&
            !activeSet.isInlineEditorScheduledTechnique()
        ) {
            val plan = activeSet.scheduledTechniquePlan()
            when {
                activeSet.isDropSet || plan?.kind == ScheduledTechniqueKind.DROP_SET -> {
                    stopRestTimer()
                }
                activeSet.isRestPause || plan?.kind == ScheduledTechniqueKind.REST_PAUSE -> {
                    val pauseSeconds = (plan?.pauseSeconds ?: ScheduledTechniqueDefaults.REST_PAUSE_SECONDS)
                        .coerceAtLeast(1)
                    if (restTimerRemaining.value > pauseSeconds) {
                        val wasMinimized = state.isRestMinimized
                        updateUiState {
                            it.copy(
                                pendingRestSuggestion = null,
                                restModalState = null,
                            )
                        }
                        startRestTimer(
                            seconds = pauseSeconds,
                            preserveElapsed = false,
                        )
                        if (wasMinimized) {
                            updateUiState { if (it.isRestTimerRunning) it.copy(isRestMinimized = true) else it }
                        }
                    }
                }
            }
        }
        if (activeEx != null && activeEx.id in exerciseIds) {
            refreshLoadSuggestions(_uiState.value, onlyExerciseId = activeEx.id)
        }
    }

    fun removeSetFromExercise(exerciseId: String, setIndex: Int) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val exercise = visibleExercises(state).firstOrNull { it.id == exerciseId } ?: return
        if (exercise.sets.size <= 1) return
        val base = state.session ?: return
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            WorkoutStructuralEditor.removeSetFromExercise(modeSession, exerciseId, setIndex)
        }
        if (updatedSession == base) return
        // El «Deshacer» solo se guarda si de verdad cambia algo (LV4, 10.2): antes se guardaba al entrar, aunque no hubiera nada que quitar.
        val undoSnapshot = captureGodModeUndoSnapshot("Eliminar serie")
        val targetExercise = exerciseTarget(base, state.activeMode, exerciseId)
        val exerciseSlot = visibleExercises(state).indexOfFirst { ex -> ex.id == exerciseId }.takeIf { idx -> idx >= 0 }
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = exerciseId,
            persistToProgram = false,
            candidateTransform = {
                val change = PendingStructuralChange.RemoveSet(
                    exerciseId = exerciseId,
                    exerciseName = displayWorkoutExerciseName(exercise),
                    setIndex = setIndex,
                    targetSetId = exercise.sets.getOrNull(setIndex)?.id,
                    plannedSlotId = exercise.sets.getOrNull(setIndex)?.plannedSlotId,
                    exerciseSlot = exerciseSlot,
                    exerciseCanonicalKey = exercise.resolvedCanonicalExerciseId(),
                    targetExercise = targetExercise,
                )
                enqueuePendingStructuralChange(
                    it.copy(godModeUndoStack = it.godModeUndoStack + undoSnapshot),
                    change,
                    showPrompt = true,
                )
            },
        )
    }

    fun removeExerciseFromSession(exerciseId: String) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val visible = visibleExercises(state)
        if (visible.size <= 1) return
        val exercise = visible.firstOrNull { it.id == exerciseId } ?: return
        val idx = visible.indexOfFirst { it.id == exerciseId }
        val neighborId = visible.getOrNull(idx + 1)?.id ?: visible.getOrNull(idx - 1)?.id
        val currentId = visible.getOrNull(state.currentExerciseIdx)?.id
        val preferredId = if (currentId != null && currentId != exerciseId) currentId else neighborId
        val base = state.session ?: return
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            WorkoutStructuralEditor.removeExerciseById(modeSession, exerciseId)
        }
        if (updatedSession == base) return
        // El «Deshacer» solo se guarda si de verdad se elimina algo (LV4, 10.2): con un solo ejercicio a la vista no se puede eliminar y
        // antes se guardaba igual una entrada que no deshacía nada.
        val undoSnapshot = captureGodModeUndoSnapshot("Eliminar ejercicio")
        val targetExercise = exerciseTarget(base, state.activeMode, exerciseId)
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = preferredId,
            persistToProgram = false,
            candidateTransform = {
                val change = PendingStructuralChange.RemoveExercise(
                    exerciseId = exerciseId,
                    exerciseName = displayWorkoutExerciseName(exercise),
                    exerciseSlot = idx.takeIf { slot -> slot >= 0 },
                    exerciseCanonicalKey = exercise.resolvedCanonicalExerciseId(),
                    targetExercise = targetExercise,
                )
                enqueuePendingStructuralChange(
                    it.copy(godModeUndoStack = it.godModeUndoStack + undoSnapshot),
                    change,
                    showPrompt = true,
                )
            },
        )
    }

    fun removeExercisesFromSession(exerciseIds: List<String>) {
        if (!canMutateLivePlan()) return
        val ids = exerciseIds.distinct()
        if (ids.isEmpty()) return
        val state = _uiState.value
        val visible = visibleExercises(state)
        if (visible.size <= ids.size) return
        val names = ids.map { id -> visible.firstOrNull { it.id == id }?.let(::displayWorkoutExerciseName) ?: id }
        val neighborId = visible.firstOrNull { it.id !in ids }?.id
        val base = state.session ?: return
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            WorkoutStructuralEditor.removeExercisesByIds(modeSession, ids)
        }
        if (updatedSession == base) return
        val undoSnapshot = captureGodModeUndoSnapshot("Eliminar ejercicios")
        val targetExercises = ids.mapNotNull { id -> exerciseTarget(base, state.activeMode, id) }
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = neighborId,
            persistToProgram = false,
            candidateTransform = {
                val change = PendingStructuralChange.RemoveExercises(
                    exerciseIds = ids,
                    exerciseNames = names,
                    targetExercises = targetExercises,
                )
                enqueuePendingStructuralChange(
                    it.copy(godModeUndoStack = it.godModeUndoStack + undoSnapshot),
                    change,
                    showPrompt = true,
                )
            },
        )
    }

    fun setExerciseNickname(nicknameKey: String, nickname: String?) {
        val trimmed = nickname?.trim().orEmpty()
        val previous = repository.settings.value.exerciseNicknames[nicknameKey]
        if (previous.orEmpty() == trimmed) return
        repository.updateSettings { settings ->
            val next = settings.exerciseNicknames.toMutableMap()
            if (trimmed.isBlank()) next.remove(nicknameKey) else next[nicknameKey] = trimmed
            settings.copy(exerciseNicknames = next)
        }
        ExerciseNicknameResolver.nicknames = repository.settings.value.exerciseNicknames
    }

    fun setExerciseLoadIncrementKg(exerciseKey: String, incrementKg: Double?) {
        val clean = incrementKg?.let { com.example.kpkn.domain.workout.LiveInputDockEngine.clampStepKg(it) }
        repository.updateSettings { settings ->
            val next = settings.exerciseLoadIncrementsKg.toMutableMap()
            if (clean == null) next.remove(exerciseKey) else next[exerciseKey] = clean
            settings.copy(exerciseLoadIncrementsKg = next)
        }
        val state = _uiState.value
        val matchingExerciseId = visibleExercises(state)
            .firstOrNull { exerciseLoadIncrementKey(it) == exerciseKey || it.id == exerciseKey }
            ?.id
        refreshLoadSuggestions(state, onlyExerciseId = matchingExerciseId)
    }

    fun setExerciseEffortMetricOverride(exerciseId: String, mode: IntensityMode) {
        val sanitized = if (mode == IntensityMode.RPE) IntensityMode.RPE else IntensityMode.RIR
        updateUiState { state ->
            state.copy(
                exerciseEffortMetricOverrides = state.exerciseEffortMetricOverrides + (exerciseId to sanitized),
            )
        }
    }

    fun showSeriesTypeSheet(exerciseId: String, fromIdx: Int = 0, toIdx: Int? = null) {
        val ex = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId } ?: return
        if (ex.sets.isEmpty()) return
        val start = fromIdx.coerceIn(0, (ex.sets.size - 1).coerceAtLeast(0))
        val end = (toIdx ?: ex.sets.lastIndex).coerceIn(start, ex.sets.lastIndex)
        updateUiState { it.copy(seriesTypeTarget = SeriesTypeTarget(exerciseId, start, end)) }
    }

    fun hideSeriesTypeSheet() {
        updateUiState { it.copy(seriesTypeTarget = null) }
    }

    // ── Acortar sesión (modo ultrarrápido guiado por un objetivo) ─────────

    /**
     * Abre «Acortar sesión» con un objetivo que propone el motor (lo que falta y el límite de la sesión). La persona solo cambia el
     * objetivo o excluye una línea; el resto lo decide [UltraFastPlanner].
     */
    fun previewUltraFast() {
        val result = planShortenSession(_uiState.value, goal = null, excluded = emptySet()) ?: return
        updateUiState { it.copy(ultraFastPreview = result.preview, showShortenSessionSheet = true) }
    }

    /** Cambia el objetivo (píldoras «−10 min», «Lo mínimo eficaz»…) y recalcula; conserva las exclusiones. */
    fun setShortenSessionGoal(goal: ShortenGoal) {
        val current = _uiState.value.ultraFastPreview
        val result = planShortenSession(_uiState.value, goal, current?.excludedItemIds.orEmpty()) ?: return
        updateUiState { it.copy(ultraFastPreview = result.preview) }
    }

    /** Excluye (o devuelve) una línea de la propuesta; el motor compensa con las demás para seguir cerca del objetivo. */
    fun toggleShortenSessionItem(itemId: String) {
        val current = _uiState.value.ultraFastPreview ?: return
        val excluded = if (itemId in current.excludedItemIds) current.excludedItemIds - itemId else current.excludedItemIds + itemId
        val result = planShortenSession(_uiState.value, current.goal, excluded) ?: return
        updateUiState { it.copy(ultraFastPreview = result.preview) }
    }

    private fun planShortenSession(
        state: WorkoutUiState,
        goal: ShortenGoal?,
        excluded: Set<String>,
    ): com.example.kpkn.domain.sessionassistant.UltraFastApplyResult? {
        val base = state.session ?: return null
        val modeSession = sessionForActiveMode(base, state.activeMode)
        // Lo registrado y lo omitido nunca cambia ni cuenta como pendiente.
        val recorded = protectedRecordedSetIds(modeSession, state.completedSets)
        val protectedIds = modeSession.allExercises().associate { ex ->
            ex.id to (recorded[ex.id].orEmpty() + ex.sets.filterIndexed { index, _ ->
                ex.completionKeysForSet(index).any { it in state.omittedSetKeys }
            }.map { it.id })
        }
        val current = visibleExercises(state).getOrNull(state.currentExerciseIdx)
        return UltraFastPlanner.plan(
            session = modeSession,
            exerciseIndex = catalogExerciseIndex(),
            goal = goal,
            excludedItemIds = excluded,
            protectedSetIdsByExercise = protectedIds,
            lockedExerciseIds = setOfNotNull(state.cardioTimerState?.exerciseId),
            ignoredExerciseIds = state.skippedExerciseIds,
            currentExerciseId = current?.id,
            elapsedSeconds = ((System.currentTimeMillis() - state.startTimeMs) / 1000).toInt().coerceAtLeast(0),
            sessionLimitMinutes = state.targetDurationMinutes ?: base.targetDurationMinutes,
        )
    }

    fun openQuickRecording() { updateUiState { it.copy(showShortenSessionSheet = false, showUltraFastSheet = true) } }

    fun hideShortenSessionSheet() { updateUiState { it.copy(showShortenSessionSheet = false) } }

    fun hideUltraFastSheet() {
        updateUiState { it.copy(showUltraFastSheet = false) }
    }

    fun toggleUltraFastManualOverride(exerciseId: String) {
        updateUiState { state ->
            val current = state.ultraFastManualOverrides[exerciseId]
            val next = when (current) {
                null -> true
                true -> false
                false -> null
            }
            val nextMap = if (next == null) state.ultraFastManualOverrides - exerciseId else state.ultraFastManualOverrides + (exerciseId to next)
            // Recompute preview live
            val base = state.session ?: return@updateUiState state.copy(ultraFastManualOverrides = nextMap)
            val modeSession = sessionForActiveMode(base, state.activeMode)
            val preview = UltraFastEngine.preview(
                modeSession,
                catalogExerciseIndex(),
                nextMap,
                loggedWorkingSetCounts(modeSession.allExercises(), state.completedSets),
                protectedSetIdsByExercise = protectedRecordedSetIds(modeSession, state.completedSets),
            )
            state.copy(ultraFastManualOverrides = nextMap, ultraFastPreview = preview)
        }
    }

    /** Aplica la propuesta vigente (su objetivo y sus exclusiones), recalculada sobre lo registrado en este momento. */
    fun applyUltraFast() {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val modeSession = sessionForActiveMode(base, state.activeMode)
        // Snapshot for revert
        val snapshot = modeSession
        val shown = state.ultraFastPreview
        val result = planShortenSession(state, shown?.goal, shown?.excludedItemIds.orEmpty()) ?: return
        // Re-inject transformed flat back into session structure (parts vs loose)
        val flatById = result.transformedExercises.associateBy { it.id }
        val supersets = result.supersetGroups
        val updatedBase = withModeSession(base, state.activeMode) { ms ->
            val newLoose = ms.exercises.map { ex -> flatById[ex.id] ?: ex }
            val newParts = ms.parts.map { part -> part.copy(exercises = part.exercises.map { ex -> flatById[ex.id] ?: ex }) }
            val mapped = ms.copy(exercises = newLoose, parts = newParts, supersetGroups = supersets)
            // El cardio accesorio que la propuesta quita sale de la sesión de hoy; «Deshacer» lo devuelve con la instantánea.
            if (result.removedExerciseIds.isEmpty()) mapped
            else WorkoutStructuralEditor.removeExercisesByIds(mapped, result.removedExerciseIds)
        }
        structuralPersistence.applySessionMutation(updatedBase, candidateTransform = {
            it.copy(ultraFastSnapshot = snapshot, ultraFastCompletedSetsSnapshot = emptyMap(),
                ultraFastPreview = result.preview, ultraFastApplied = true,
                ultraFastSavedSeconds = result.preview.savedSeconds, showShortenSessionSheet = false)
        })
    }

    fun revertUltraFast() {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val snapshot = state.ultraFastSnapshot ?: return
        val base = state.session ?: return
        val restored = withModeSession(base, state.activeMode) { snapshot }
        structuralPersistence.applySessionMutation(restored, candidateTransform = {
            it.copy(ultraFastSnapshot = null, ultraFastCompletedSetsSnapshot = emptyMap(), ultraFastPreview = null,
                ultraFastApplied = false, ultraFastSavedSeconds = 0, ultraFastManualOverrides = emptyMap())
        })
    }

    fun dismissUltraFastAppliedBanner() {
        updateUiState { it.copy(ultraFastApplied = false) }
    }

    fun setQuickRecordingTechnique(exerciseId: String, fromIndex: Int, technique: SeriesTechnique) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx) ?: return
        if (exercise.id != exerciseId || state.currentSetIdx != fromIndex) return
        val updated = com.example.kpkn.domain.sessionassistant.applyQuickSeriesTechnique(
            exercise, state.completedSets, fromIndex, technique,
        )
        if (updated == exercise) return
        val undoSnapshot = captureGodModeUndoSnapshot("Técnica del registro rápido")
        val baseSession = state.session ?: return
        val updatedSession = withModeSession(baseSession, state.activeMode) { ms ->
            ms.replaceExerciseById(exerciseId) { updated }
        }
        structuralPersistence.applySessionMutation(
            updatedSession,
            preferredExerciseId = exerciseId,
            preferredSetId = updated.sets.getOrNull(fromIndex)?.id,
            candidateTransform = { it.copy(godModeUndoStack = it.godModeUndoStack + undoSnapshot) },
        )
    }

    fun updateExerciseSetPlan(exerciseId: String, setId: String, transform: (ExerciseSet) -> ExerciseSet) {
        if (!canMutateLivePlan()) return
        updateExerciseDefinition(exerciseId) { exercise ->
            exercise.copy(
                sets = exercise.sets.map { set ->
                    if (set.id == setId) transform(set).normalizeWorkoutSet(exercise) else set
                }
            )
        }
    }

    /**
     * Añade una serie al final del ejercicio de turno o, con [exerciseId], al ejercicio en el que se pidió (las opciones de la serie, LV11:
     * en una superserie la serie pulsada puede ser de un miembro que no es el de turno). Guarda su «Deshacer» como cualquier cambio de
     * estructura.
     */
    fun addSetToCurrentExercise(exerciseId: String? = null) {
        if (!canMutateLivePlan()) return
        val visible = visibleExercises(_uiState.value)
        val target = exerciseId?.let { id -> visible.firstOrNull { it.id == id } }
            ?: visible.getOrNull(_uiState.value.currentExerciseIdx)
            ?: return
        val currentExerciseId = target.id
        val exerciseName = displayWorkoutExerciseName(target)
        val newSetId = UUID.randomUUID().toString()
        val newPlannedSlotId = "live-set:$newSetId"
        val sourceSetOrdinal = target.sets.size
        val afterPlannedSlotId = target.sets.lastOrNull()?.plannedSlotId
        val state = _uiState.value
        val session = state.session ?: return
        val undo = captureGodModeUndoSnapshot("Añadir serie")
        val updatedSession = withModeSession(session, state.activeMode) { mode ->
            mode.replaceExerciseById(currentExerciseId) { exercise ->
                val effectiveMode = effectiveLoadModeForExercise(exercise, exercise.sets.lastIndex.takeIf { it >= 0 })
                exercise.copy(sets = exercise.sets + plannedSetAfterLast(
                    exercise,
                    loadMode = effectiveMode,
                    id = newSetId,
                    plannedSlotId = newPlannedSlotId,
                ))
            }
        }
        val change = PendingStructuralChange.AddSet(
            exerciseId = currentExerciseId,
            exerciseName = exerciseName,
            exerciseSlot = visible.indexOf(target).takeIf { it >= 0 },
            exerciseCanonicalKey = target.resolvedCanonicalExerciseId(),
            targetExercise = LiveExerciseSlotIdentity.from(target, sessionForActiveMode(session, state.activeMode)),
            newSetId = newSetId,
            plannedSlotId = newPlannedSlotId,
            sourceSetOrdinal = sourceSetOrdinal,
            afterPlannedSlotId = afterPlannedSlotId,
        )
        structuralPersistence.applySessionMutation(updatedSession, preferredExerciseId = currentExerciseId) { candidate ->
            enqueuePendingStructuralChange(
                candidate.copy(godModeUndoStack = candidate.godModeUndoStack + undo),
                change,
                showPrompt = true,
            )
        }
    }

    fun addExerciseAfter(exerciseId: String, info: ExerciseMuscleInfo) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val base = state.session ?: return
        val newId = UUID.randomUUID().toString()
        val newExerciseName = info.name
        val activeBase = sessionForActiveMode(base, state.activeMode)
        val afterExerciseSlot = activeBase.allExercises()
            .indexOfFirst { it.id == exerciseId }.takeIf { it >= 0 }
        val afterExerciseCanonicalKey = activeBase.allExercises().firstOrNull { it.id == exerciseId }?.resolvedCanonicalExerciseId()
        var newExerciseTemplate: Exercise? = null
        val updatedSession = withModeSession(base, state.activeMode) { modeSession ->
            val template = modeSession.allExercises().firstOrNull { it.id == exerciseId }
                ?: modeSession.allExercises().lastOrNull()
                ?: return@withModeSession modeSession
            val newExercise = structuralPersistence.buildReplacementExercise(template.copy(id = newId), info).copy(
                id = newId,
                occurrenceId = null,
                recipeDayId = null,
                recipeSlotId = null,
                supersetId = null,
                supersetGroupRef = null,
                supersetRestBetween = null,
                supersetRestAfter = null,
                mobilitySeries = emptyList(),
                mobilityConfig = null,
                slotRole = null,
                sets = listOf(ExerciseSet(id = UUID.randomUUID().toString())),
            )
            newExerciseTemplate = newExercise
            structuralPersistence.insertExerciseAfter(modeSession, exerciseId, newExercise)
        }
        if (updatedSession == base) return
        val undo = captureGodModeUndoSnapshot("Agregar ejercicio")
        val afterExerciseTarget = exerciseTarget(base, state.activeMode, exerciseId)
        structuralPersistence.applySessionMutation(updatedSession, preferredExerciseId = newId) { candidate ->
            val change = PendingStructuralChange.AddExercise(
                afterExerciseId = exerciseId,
                newExerciseId = newId,
                newExerciseName = newExerciseName,
                afterExerciseSlot = afterExerciseSlot,
                afterExerciseCanonicalKey = afterExerciseCanonicalKey,
                afterExerciseTarget = afterExerciseTarget,
                newExerciseTemplate = newExerciseTemplate,
            )
            enqueuePendingStructuralChange(
                candidate.copy(
                    godModeUndoStack = candidate.godModeUndoStack + undo,
                    pendingEditSheetExerciseId = newId,
                ),
                change,
                showPrompt = true,
            )
        }
    }

    fun addExercisesAfter(exerciseId: String, infos: List<ExerciseMuscleInfo>) {
        if (!canMutateLivePlan()) return
        if (infos.isEmpty()) return
        if (infos.size == 1) {
            addExerciseAfter(exerciseId, infos.first())
            return
        }
        val state = _uiState.value
        val base = state.session ?: return
        var lastInsertedId = exerciseId
        var firstNewId: String? = null
        val allNewIds = mutableListOf<String>()
        val allNewNames = mutableListOf<String>()
        val allNewTemplates = mutableListOf<Exercise>()
        var updated = base
        for (info in infos) {
            val newId = UUID.randomUUID().toString()
            if (firstNewId == null) firstNewId = newId
            allNewIds.add(newId)
            allNewNames.add(info.name)
            val curTarget = lastInsertedId
            var inserted: Exercise? = null
            updated = withModeSession(updated, state.activeMode) { modeSession ->
                val template = modeSession.allExercises().firstOrNull { it.id == curTarget }
                    ?: modeSession.allExercises().lastOrNull()
                    ?: Exercise(id = newId, name = info.name, exerciseDbId = info.id)
                val newExercise = structuralPersistence.buildReplacementExercise(template.copy(id = newId), info).copy(
                    id = newId,
                    occurrenceId = null,
                    recipeDayId = null,
                    recipeSlotId = null,
                    supersetId = null,
                    supersetGroupRef = null,
                    supersetRestBetween = null,
                    supersetRestAfter = null,
                    mobilitySeries = emptyList(),
                    mobilityConfig = null,
                    slotRole = null,
                    sets = listOf(ExerciseSet(id = UUID.randomUUID().toString())),
                )
                inserted = newExercise
                structuralPersistence.insertExerciseAfter(modeSession, curTarget, newExercise)
            }
            inserted?.let(allNewTemplates::add)
            lastInsertedId = newId
        }
        if (updated == base) return
        val undoSnapshot = captureGodModeUndoSnapshot("Agregar ejercicios")
        val afterExerciseTarget = exerciseTarget(base, state.activeMode, exerciseId)
        structuralPersistence.applySessionMutation(
            updated,
            preferredExerciseId = firstNewId,
            persistToProgram = false,
            candidateTransform = {
                val change = PendingStructuralChange.AddExercises(
                    afterExerciseId = exerciseId,
                    newExerciseIds = allNewIds,
                    newExerciseNames = allNewNames,
                    newExerciseTemplates = allNewTemplates,
                    afterExerciseTarget = afterExerciseTarget,
                )
                enqueuePendingStructuralChange(
                    it.copy(
                        godModeUndoStack = it.godModeUndoStack + undoSnapshot,
                        pendingEditSheetExerciseId = firstNewId,
                    ),
                    change,
                    showPrompt = true,
                )
            },
        )
    }

    fun addExerciseAtEnd(info: ExerciseMuscleInfo) = addExercisesAtEnd(listOf(info))

    fun addExercisesAtEnd(infos: List<ExerciseMuscleInfo>) {
        if (!canMutateLivePlan() || infos.isEmpty()) return
        val state = _uiState.value
        val base = state.session ?: return
        val last = sessionForActiveMode(base, state.activeMode).allExercises().lastOrNull()
        if (last != null) { addExercisesAfter(last.id, infos); return }
        val templates = infos.map { info ->
            val id = UUID.randomUUID().toString()
            structuralPersistence.buildReplacementExercise(Exercise(id, info.name, exerciseDbId = info.id), info)
                .copy(
                    id = id,
                    supersetId = null,
                    supersetGroupRef = null,
                    supersetRestBetween = null,
                    supersetRestAfter = null,
                    mobilitySeries = emptyList(),
                    mobilityConfig = null,
                    slotRole = null,
                    sets = listOf(ExerciseSet(UUID.randomUUID().toString())),
                )
        }
        val updated = withModeSession(base, state.activeMode) { mode ->
            templates.fold(mode) { session, exercise -> structuralPersistence.insertExerciseAtEnd(session, exercise) }
        }
        val undoSnapshot = captureGodModeUndoSnapshot(if (infos.size == 1) "Agregar ejercicio" else "Agregar ejercicios")
        structuralPersistence.applySessionMutation(updated, preferredExerciseId = templates.first().id, candidateTransform = {
            val change = PendingStructuralChange.AddExercises(
                null,
                templates.map { ex -> ex.id },
                templates.map { ex -> ex.name },
                templates,
            )
            enqueuePendingStructuralChange(
                it.copy(
                    godModeUndoStack = it.godModeUndoStack + undoSnapshot,
                    pendingEditSheetExerciseId = templates.first().id,
                ),
                change,
                showPrompt = true,
            )
        })
    }

    private fun enqueuePendingStructuralChange(
        current: WorkoutUiState,
        change: PendingStructuralChange,
        showPrompt: Boolean = true,
    ): WorkoutUiState {
        val nextQueue = when (change) {
            is PendingStructuralChange.UpdateExercisePrescription -> {
                var coalescedIntoAdd = false
                val updatedAdds = current.pendingStructuralChanges.map { existing ->
                    when {
                        existing is PendingStructuralChange.AddExercise &&
                            existing.newExerciseId == change.exerciseId -> {
                            coalescedIntoAdd = true
                            val latestEx = current.session
                                ?.let { sessionForActiveMode(it, change.activeMode) }
                                ?.allExercises()
                                ?.firstOrNull { it.id == change.exerciseId }
                            if (latestEx != null) existing.copy(newExerciseTemplate = latestEx) else existing
                        }
                        existing is PendingStructuralChange.AddExercises &&
                            change.exerciseId in existing.newExerciseIds -> {
                            coalescedIntoAdd = true
                            val modeExById = current.session
                                ?.let { sessionForActiveMode(it, change.activeMode) }
                                ?.allExercises()
                                ?.associateBy { it.id }
                                .orEmpty()
                            existing.copy(newExerciseTemplates = existing.newExerciseTemplates.map { tpl -> modeExById[tpl.id] ?: tpl })
                        }
                        else -> existing
                    }
                }
                if (coalescedIntoAdd) updatedAdds else updatedAdds + change
            }
            is PendingStructuralChange.SetExerciseRom -> {
                current.pendingStructuralChanges.filterNot {
                    it is PendingStructuralChange.SetExerciseRom && it.exerciseId == change.exerciseId
                } + change
            }
            is PendingStructuralChange.SetSessionTargetDuration -> {
                current.pendingStructuralChanges.filterNot {
                    it is PendingStructuralChange.SetSessionTargetDuration
                } + change
            }
            else -> current.pendingStructuralChanges + change
        }
        return current.copy(
            pendingStructuralChanges = nextQueue,
            pendingStructuralPersistence = if (showPrompt) change else current.pendingStructuralPersistence,
        )
    }

    fun clearPendingEditSheetExerciseId() {
        updateUiState { it.copy(pendingEditSheetExerciseId = null) }
    }

    fun clearPendingStructuralPersistence() {
        updateUiState { current ->
            val dismissedId = current.pendingStructuralPersistence?.operationId
            current.copy(
                pendingStructuralPersistence = null,
                pendingStructuralChanges = if (dismissedId != null) {
                    current.pendingStructuralChanges.filterNot { it.operationId == dismissedId }
                } else current.pendingStructuralChanges,
            )
        }
    }

    fun commitStructuralPersistence(scope: ReplacementPersistenceScopeV2) {
        viewModelScope.launch { structuralPersistence.commitStructuralPersistence(scope) }
    }

    fun commitPendingProgramChangesPermanent(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            structuralPersistence.commitAllPendingStructuralChanges(ReplacementPersistenceScopeV2.PERMANENT)
            structuralPersistence.awaitPendingPersistence()
            onDone()
        }
    }

    fun discardPendingProgramChangesToSessionOnly() {
        viewModelScope.launch {
            structuralPersistence.commitAllPendingStructuralChanges(ReplacementPersistenceScopeV2.SESSION_ONLY)
        }
    }

    private fun applySessionMutation(
        updatedSession: Session,
        preferredExerciseId: String? = null,
        preferredSetId: String? = null,
        persistToProgram: Boolean = false,
    ) = structuralPersistence.applySessionMutation(updatedSession, preferredExerciseId, preferredSetId, persistToProgram)

    fun addMobilityExerciseToSession(name: String, durationSeconds: Int = 60) {
        val mobilityExercise = Exercise(
            id = UUID.randomUUID().toString(),
            name = name,
            exerciseDbId = "mobility_custom_${UUID.randomUUID()}",
            trainingMode = TrainingMode.TIME,
            restTime = 30,
            sets = listOf(
                ExerciseSet(
                    id = UUID.randomUUID().toString(),
                    targetDuration = durationSeconds,
                    unitModeV2 = UnitModeV2.TIME,
                )
            ),
        )
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val session = state.session ?: return
        val updated = withModeSession(session, state.activeMode) { ms ->
            if (ms.parts.isNotEmpty()) ms.copy(parts = ms.parts.mapIndexed { index, part ->
                if (index == 0) part.copy(exercises = listOf(mobilityExercise) + part.exercises) else part
            }) else ms.copy(exercises = listOf(mobilityExercise) + ms.exercises)
        }
        structuralPersistence.applySessionMutation(
            updated,
            preferredExerciseId = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.id,
        ) { candidate ->
            val lastEx = sessionForActiveMode(session, state.activeMode).allExercises().lastOrNull()
            val change = PendingStructuralChange.AddExercise(
                afterExerciseId = lastEx?.id.orEmpty(),
                newExerciseId = mobilityExercise.id,
                newExerciseName = mobilityExercise.name,
                afterExerciseCanonicalKey = lastEx?.resolvedCanonicalExerciseId(),
                afterExerciseTarget = lastEx?.let { LiveExerciseSlotIdentity.from(it, sessionForActiveMode(session, state.activeMode)) },
                newExerciseTemplate = mobilityExercise,
            )
            enqueuePendingStructuralChange(candidate, change, showPrompt = false)
        }
    }

    fun dismissPendingReplacementPersistencePrompt() =
        structuralPersistence.dismissPendingReplacementPersistencePrompt()

    fun commitPendingReplacementPersistence(scope: ReplacementPersistenceScopeV2) {
        viewModelScope.launch { structuralPersistence.commitPendingReplacementPersistence(scope) }
    }

    fun replaceExercise(
        exerciseId: String,
        replacement: ExerciseMuscleInfo,
        deferPersistencePrompt: Boolean = false,
    ) = structuralPersistence.replaceExercise(exerciseId, replacement, deferPersistencePrompt)

    fun revealReplacementPersistencePrompt(exerciseId: String) =
        structuralPersistence.showDeferredReplacementPromptIfNeeded(exerciseId)

    fun replaceCardioExercise(
        exerciseId: String,
        replacement: com.example.kpkn.data.models.CardioCatalogItem,
    ) = structuralPersistence.replaceCardioExercise(exerciseId, replacement)

    fun applyReplacementDecision(
        exerciseId: String,
        replacement: ExerciseMuscleInfo,
        scope: ReplacementPersistenceScopeV2,
    ) = structuralPersistence.applyReplacementDecision(exerciseId, replacement, scope)

    fun skipExercise(exerciseId: String) {
        // Solo se omite lo que está a la vista (LV4, 10.2): un ejercicio ya omitido o que no existe no tiene nada que omitir ni que
        // deshacer, y antes dejaba igual su entrada de «Deshacer».
        if (visibleExercises(_uiState.value).none { it.id == exerciseId }) return
        pushGodModeUndo("Omitir ejercicio")
        skipExerciseInternal(exerciseId)
    }

    fun skipExercises(exerciseIds: List<String>) {
        if (!canMutateLivePlan()) return
        val visibleIds = visibleExercises(_uiState.value).map { it.id }.toSet()
        val ids = exerciseIds.distinct().filter { it in visibleIds }
        if (ids.isEmpty()) return
        pushGodModeUndo(if (ids.size == 1) "Omitir ejercicio" else "Omitir ejercicios")
        requestOmissions(exerciseIds = ids.toSet())
    }

    private fun skipExerciseInternal(exerciseId: String) {
        requestOmissions(exerciseIds = setOf(exerciseId))
    }


    fun skipRemainingCurrentExercise() = stepNavigator.skipRemainingCurrentExercise()


    fun deferSkipRemainingCurrentExercise(exerciseId: String? = null) {
        val restState = _uiState.value.restModalState ?: return
        if (restState.skipCurrentExerciseOnFinish) return
        val targetId = exerciseId ?: restState.exerciseId ?: return
        if (stepNavigator.pendingSeriesSteps(_uiState.value).none { it.exerciseId == targetId }) return
        updateUiState {
            it.copy(
                restModalState = restState.copy(skipCurrentExerciseOnFinish = true, skipExerciseIdOnFinish = targetId),
            )
        }
        persistOngoingState()
    }

    fun skipCurrentSupersetRound(stepKey: String? = null) = stepNavigator.skipCurrentSupersetRound(stepKey)


    fun skipSet() = stepNavigator.skipSet()

    fun omitSet(exerciseId: String, setIdx: Int) {
        if (!canMutateLivePlan()) return
        val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId } ?: return
        if (setIdx !in exercise.sets.indices) return
        val key = WorkoutStepRules.omittedSetKey(exerciseId, setIdx)
        // Una serie ya omitida no se omite dos veces ni deja otra entrada de «Deshacer» (LV4, 10.2).
        if (key in _uiState.value.omittedSetKeys) return
        pushGodModeUndo("Omitir serie")
        requestOmissions(setKeys = setOf(key))
    }

    internal fun performRelatorAssist(action: RelatorAssistAction) {
        viewModelScope.launch { performRelatorAssistAndAwait(action) }
    }

    internal suspend fun performRelatorAssistAndAwait(action: RelatorAssistAction): RelatorAssistAck {
        val assistKey = listOf(
            action.kind.name,
            action.exerciseId,
            action.setIndex.toString(),
            action.side,
            action.mobilityId,
            action.span,
            action.undoPreviousLoad.toString(),
        ).joinToString(":")
        val now = System.currentTimeMillis()
        if (assistKey == lastRelatorAssistKey && now - lastRelatorAssistAtMs < 500L) return RelatorAssistAck(action.kind, applied = false)
        lastRelatorAssistKey = assistKey
        lastRelatorAssistAtMs = now
        val targetName = relatorAssistTargetName(action)
        val previousMutation = lastLiveMutation
        var applied = when (action.kind) {
            RelatorAssistActionKind.JUMP_TO_SET -> {
                if (action.exerciseId.isBlank() || action.setIndex < 0) {
                    false
                } else {
                    restoreSkippedExercise(action.exerciseId)
                    val side = action.side.takeIf { it.isNotBlank() }
                    selectWorkoutStep(WorkoutStepRules.workingStepKey(action.exerciseId, action.setIndex, side))
                    true
                }
            }
            RelatorAssistActionKind.OMIT_SET -> {
                if (action.exerciseId.isBlank() || action.setIndex < 0) {
                    false
                } else {
                    val key = WorkoutStepRules.omittedSetKey(action.exerciseId, action.setIndex)
                    val already = key in _uiState.value.omittedSetKeys
                    omitSet(action.exerciseId, action.setIndex)
                    !already && key in _uiState.value.omittedSetKeys
                }
            }
            RelatorAssistActionKind.JUMP_TO_EXERCISE -> {
                restoreSkippedExercise(action.exerciseId)
                val idx = visibleExercises(_uiState.value).indexOfFirst { it.id == action.exerciseId }
                if (idx >= 0) {
                    selectExercise(idx)
                    true
                } else {
                    false
                }
            }
            RelatorAssistActionKind.MOVE_EXERCISE_END -> moveExerciseToSessionEnd(action.exerciseId)
            RelatorAssistActionKind.JUMP_TO_SIDE -> {
                val side = action.side.takeIf { it.isNotBlank() }
                if (side == null || action.exerciseId.isBlank() || action.setIndex < 0) {
                    false
                } else {
                    selectWorkoutStep(WorkoutStepRules.workingStepKey(action.exerciseId, action.setIndex, side))
                    true
                }
            }
            RelatorAssistActionKind.CONVERT_DROPSETS -> convertRemainingIncompleteToDropsets()
            RelatorAssistActionKind.HALVE_SETS -> halveRemainingIncompleteSets()
            RelatorAssistActionKind.PREVIEW_ULTRAFAST -> {
                if (_uiState.value.ultraFastApplied) {
                    false
                } else {
                    previewUltraFast()
                    _uiState.value.showShortenSessionSheet
                }
            }
            RelatorAssistActionKind.ADD_MOBILITY -> {
                val mobility = MobilityExerciseCatalog.findById(action.mobilityId)
                    ?: MobilityExerciseCatalog.searchMobility(action.clickableSpan()).firstOrNull {
                        it.id == action.mobilityId ||
                            it.name.equals(action.clickableSpan(), ignoreCase = true)
                    }
                val exerciseId = action.exerciseId.ifBlank {
                    visibleExercises(_uiState.value).getOrNull(_uiState.value.currentExerciseIdx)?.id
                }
                if (mobility == null || exerciseId == null) {
                    false
                } else {
                    val before = visibleExercises(_uiState.value)
                        .firstOrNull { it.id == exerciseId }
                        ?.mobilitySeries
                        ?.size
                        ?: 0
                    addMobilityToCurrentExercise(exerciseId, mobility)
                    val after = visibleExercises(_uiState.value)
                        .firstOrNull { it.id == exerciseId }
                        ?.mobilitySeries
                        ?.size
                        ?: 0
                    after > before
                }
            }
            RelatorAssistActionKind.APPLY_SUGGESTED_LOAD -> applyRelatorSuggestedLoad(action)
            RelatorAssistActionKind.ADJUST_LOAD -> applyRelatorLoadAdjust(action)
            RelatorAssistActionKind.START_REST -> {
                startRestTimer(seconds = (action.restSeconds ?: 90).coerceAtLeast(1))
                true
            }
            RelatorAssistActionKind.EXTEND_REST -> {
                addRestTime(action.restSeconds ?: 15)
                true
            }
            RelatorAssistActionKind.SKIP_REMAINING_WARMUPS -> {
                val exerciseId = action.exerciseId.ifBlank {
                    visibleExercises(_uiState.value).getOrNull(_uiState.value.currentExerciseIdx)?.id.orEmpty()
                }
                if (exerciseId.isBlank()) {
                    false
                } else {
                    skipWarmupPreparationForExercisesAndAwait(listOf(exerciseId)).succeeded
                }
            }
            RelatorAssistActionKind.OPEN_REPLACE -> {
                val exerciseId = relatorAssistExerciseId(action)
                if (exerciseId.isBlank()) {
                    false
                } else {
                    _relatorUiHook.value = RelatorUiHook(RelatorAssistActionKind.OPEN_REPLACE, exerciseId)
                    true
                }
            }
            RelatorAssistActionKind.OPEN_READINESS -> {
                _relatorUiHook.value = RelatorUiHook(
                    RelatorAssistActionKind.OPEN_READINESS,
                    relatorAssistExerciseId(action),
                )
                true
            }
            RelatorAssistActionKind.OPEN_TECHNIQUE -> {
                val exerciseId = relatorAssistExerciseId(action)
                if (exerciseId.isBlank()) {
                    false
                } else {
                    updateUiState { it.copy(pendingEditSheetExerciseId = exerciseId) }
                    _relatorUiHook.value = RelatorUiHook(RelatorAssistActionKind.OPEN_TECHNIQUE, exerciseId)
                    true
                }
            }
            RelatorAssistActionKind.OPEN_HISTORY -> {
                val exercise = visibleExercises(_uiState.value)
                    .firstOrNull { it.id == relatorAssistExerciseId(action) }
                if (exercise == null) {
                    false
                } else {
                    showHistoryForExercise(exercise)
                    true
                }
            }
            RelatorAssistActionKind.CAPTURE_MEDIA -> {
                val exerciseId = relatorAssistExerciseId(action)
                mediaCapture.requestOpenMediaFace(exerciseId)
                _relatorUiHook.value = RelatorUiHook(
                    RelatorAssistActionKind.CAPTURE_MEDIA,
                    exerciseId,
                )
                true
            }
            RelatorAssistActionKind.OPEN_ALBUM -> {
                mediaCapture.openAlbumSheet()
                _relatorUiHook.value = RelatorUiHook(
                    RelatorAssistActionKind.OPEN_ALBUM,
                    relatorAssistExerciseId(action),
                )
                true
            }
        }
        val mutation = lastLiveMutation
        if (mutation != null && mutation !== previousMutation && action.kind in setOf(
                RelatorAssistActionKind.OMIT_SET, RelatorAssistActionKind.MOVE_EXERCISE_END,
                RelatorAssistActionKind.CONVERT_DROPSETS, RelatorAssistActionKind.HALVE_SETS, RelatorAssistActionKind.ADD_MOBILITY)) {
            applied = mutation.await() == WorkoutMutationResult.Confirmed
        }
        val loadUndo = lastRelatorLoadUndo?.takeIf {
            applied && !action.undoPreviousLoad &&
                (action.kind == RelatorAssistActionKind.APPLY_SUGGESTED_LOAD || action.kind == RelatorAssistActionKind.ADJUST_LOAD)
        }
        fun actualKg(text: String?): Double? = text?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        val ack = RelatorAssistAck(
            kind = action.kind, applied = applied, detail = targetName,
            appliedWeightKg = loadUndo?.let { actualKg(getSetDraft(it.exerciseId, it.setIndex, it.side)?.weightText) },
            previousWeightKg = actualKg(loadUndo?.previousDraft?.weightText),
            canUndoLoad = loadUndo != null,
        )
        publishRelatorAssistAck(ack)
        return ack
    }

    private fun relatorAssistTargetName(action: RelatorAssistAction): String {
        val state = _uiState.value
        val all = state.session
            ?.let { sessionForActiveMode(it, state.activeMode).allExercises() }
            .orEmpty()
        val visible = visibleExercises(state)
        val id = action.exerciseId.ifBlank {
            visible.getOrNull(state.currentExerciseIdx)?.id.orEmpty()
        }
        val raw = all.firstOrNull { it.id == id }?.name
            ?: visible.firstOrNull { it.id == id }?.name
            ?: action.label
        return shortAssistName(raw)
    }

    private fun publishRelatorAssistAck(ack: RelatorAssistAck) {
        _relatorAssistAck.value = ack
        relatorAssistAckJob?.cancel()
        relatorAssistAckJob = viewModelScope.launch {
            delay(RELATOR_ASSIST_CONFIRM_MS)
            if (_relatorAssistAck.value == ack) {
                _relatorAssistAck.value = null
            }
        }
    }

    private fun relatorAssistExerciseId(action: RelatorAssistAction): String {
        val state = _uiState.value
        return action.exerciseId.ifBlank {
            visibleExercises(state).getOrNull(state.currentExerciseIdx)?.id.orEmpty()
        }
    }

    private fun applyRelatorSuggestedLoad(action: RelatorAssistAction): Boolean {
        val state = _uiState.value
        val exerciseId = relatorAssistExerciseId(action)
        val exercise = visibleExercises(state).firstOrNull { it.id == exerciseId } ?: return false
        val setIdx = action.setIndex.takeIf { it >= 0 } ?: state.currentSetIdx
        val side = action.side.takeIf { it.isNotBlank() } ?: state.editingState?.side
        val kg = action.weightKg
            ?: getWeightSuggestionWithAutoRegulation(exercise, setIdx, state.exerciseTags[exerciseId], side)
                ?.suggestedWeight
            ?: return false
        val previous = getSetDraft(exerciseId, setIdx, side)
        lastRelatorLoadUndo = RelatorLoadUndo(exerciseId, setIdx, side, previous, relatorExerciseIdentity(exercise))
        updateSetDraft(
            exerciseId,
            setIdx,
            side,
            (previous ?: WorkoutSetDraft()).copy(weightText = formatRelatorLoad(kg), isDirty = true),
        )
        triggerRelatorLoadPop()
        return true
    }

    private fun applyRelatorLoadAdjust(action: RelatorAssistAction): Boolean {
        val state = _uiState.value
        val exerciseId = relatorAssistExerciseId(action)
        val exercise = visibleExercises(state).firstOrNull { it.id == exerciseId } ?: return false
        val setIdx = action.setIndex.takeIf { it >= 0 } ?: state.currentSetIdx
        val side = action.side.takeIf { it.isNotBlank() } ?: state.editingState?.side
        if (action.undoPreviousLoad || action.label.startsWith("vuelve a", ignoreCase = true)) {
            if (lastRelatorLoadUndo?.exerciseIdentity != relatorExerciseIdentity(exercise)) {
                lastRelatorLoadUndo = null
                return false
            }
            val undo = lastRelatorLoadUndo?.takeIf {
                it.exerciseId == exerciseId && it.setIndex == setIdx && it.side == side
            } ?: return false
            val restored = undo.previousDraft ?: WorkoutSetDraft()
            updateSetDraft(exerciseId, setIdx, side, restored)
            lastRelatorLoadUndo = null
            triggerRelatorLoadPop()
            return true
        }
        val previous = getSetDraft(exerciseId, setIdx, side)
        val currentKg = action.weightKg
            ?: previous?.weightText?.replace(',', '.')?.toDoubleOrNull()
            ?: getWeightSuggestionWithAutoRegulation(exercise, setIdx, state.exerciseTags[exerciseId], side)
                ?.suggestedWeight
            ?: exercise.sets.getOrNull(setIdx)?.weight
            ?: return false
        val next = if (action.weightKg != null && action.loadDeltaPercent == null) {
            currentKg
        } else {
            currentKg * (1.0 + (action.loadDeltaPercent ?: -5.0) / 100.0)
        }
        val rounded = LoadSuggestionEngine.roundLoad(next.coerceAtLeast(0.0))
        lastRelatorLoadUndo = RelatorLoadUndo(exerciseId, setIdx, side, previous, relatorExerciseIdentity(exercise))
        updateSetDraft(
            exerciseId,
            setIdx,
            side,
            (previous ?: WorkoutSetDraft()).copy(weightText = formatRelatorLoad(rounded), isDirty = true),
        )
        triggerRelatorLoadPop()
        return true
    }

    fun triggerRelatorLoadPop() {
        _relatorLoadPopTrigger.value = System.currentTimeMillis()
    }

    fun updateRelatorWarmupDrafts(drafts: Map<String, String>) {
        if (_relatorWarmupDrafts.value != drafts) {
            _relatorWarmupDrafts.value = drafts
        }
    }

    fun consumeRelatorUiHook() {
        _relatorUiHook.value = null
    }

    @OptIn(FlowPreview::class)
    private fun startRelatorPipeline() {
        val queries = RelatorBuilderQueries(
            getSetDraft = { id, idx, side -> getSetDraft(id, idx, side) },
            getWeightSuggestion = { ex, idx, tag, side ->
                getWeightSuggestionWithAutoRegulation(ex, idx, tag, side)
            },
            getPreviousSessionFirstSetWeight = { ex, tag -> getPreviousSessionFirstSetWeight(ex, tag) },
            getExerciseHistory = { ex, limit, tag -> getExerciseHistory(ex, limit, tag) },
            bestEstimated1Rm = { bestEstimated1RmForExercise(it) },
            tagProgressionHint = { tagProgressionHint(it) },
            latestDiscomfortIds = { latestDiscomfortIdsForExercise(it) },
            recentWorkoutLogs = { recentWorkoutLogs(it) },
            visibleExercises = { visibleExercises(it) },
            workoutStepPositions = { workoutStepPositions(it) },
            warmupSuggestedWeight = { ex, idx, tag, anchor ->
                getWarmupSuggestedWeight(ex, idx, tag, anchor)
            },
        )
        // Un único consumidor, el reloj de momentos (LR1g). Los cambios de estado, los segundos de descanso y de sesión,
        // las ayudas y los borradores solo le avisan: el mensaje se resuelve cuando el reloj decide un momento.
        viewModelScope.launch {
            relatorTicks.consumeEach { relatorMomentStep(queries) }
        }
        viewModelScope.launch {
            _uiState.map { RelatorUiSlice.from(it) }.distinctUntilChanged().collect { slice ->
                val previous = relatorLastSlice
                // Un cambio de borrador sin cambiar de serie ni registrar es una edición (cuenta para USER_EDIT).
                if (previous != null &&
                    previous.currentExerciseIdx == slice.currentExerciseIdx &&
                    previous.currentSetIdx == slice.currentSetIdx &&
                    previous.editingSide == slice.editingSide &&
                    previous.completedSetCount == slice.completedSetCount &&
                    previous.restRunning == slice.restRunning &&
                    previous.draftFingerprint != slice.draftFingerprint
                ) {
                    relatorEditRevision += 1L
                }
                relatorLastSlice = slice
                relatorSliceDirty = true
                relatorTicks.trySend(Unit)
            }
        }
        viewModelScope.launch { restTimerRemaining.collect { relatorTicks.trySend(Unit) } }
        viewModelScope.launch { sessionTimeRemainingSeconds.collect { relatorTicks.trySend(Unit) } }
        viewModelScope.launch { _relatorAssistAck.collect { relatorTicks.trySend(Unit) } }
        viewModelScope.launch { _relatorWarmupDrafts.collect { relatorTicks.trySend(Unit) } }
    }

    /** Un paso del reloj de momentos (LR1g): mira las señales, y solo si toca un momento resuelve el mensaje. */
    private suspend fun relatorMomentStep(queries: RelatorBuilderQueries) {
        val state = _uiState.value
        val now = relatorNowMs()
        val visible = visibleExercises(state)
        val current = visible.getOrNull(state.currentExerciseIdx)
        if (relatorSliceDirty) {
            relatorSliceDirty = false
            // La ayuda de estructura sale del snapshot: se mira cuando cambia el estado, con un rastreador propio.
            val probe = withContext(Dispatchers.Default) {
                buildRelatorSnapshot(state, queries, idleCycle = 0, tracker = RelatorChangeTracker())
            }
            relatorAssistKey = probe.assistOffer?.stickyKey
        }
        val milestone = relatorMilestoneKey(state, visible)
        val input = RelatorMomentInput(
            nowMs = now,
            setKey = "${current?.id.orEmpty()}|${state.currentSetIdx}|${state.activeStepKey.orEmpty()}|${state.editingState?.side.orEmpty()}",
            exerciseId = current?.id.orEmpty(),
            resting = state.isRestTimerRunning,
            loggedKey = relatorLastSlice?.lastLoggedKey,
            editRevision = relatorEditRevision,
            assistKey = relatorAssistKey,
            restRemainingSeconds = restTimerRemaining.value,
            restPlannedSeconds = state.restModalState?.plannedSeconds ?: 0,
            milestoneKey = milestone,
        )
        val moment = relatorMoments.step(input)
        relatorWake?.cancel()
        relatorWake = null
        relatorMoments.nextWakeMs(now)?.let { wakeAt ->
            relatorWake = viewModelScope.launch {
                delay((wakeAt - relatorNowMs()).coerceAtLeast(0L))
                relatorTicks.trySend(Unit)
            }
        }
        if (moment == null) return
        val packed = withContext(Dispatchers.Default) {
            val snapshot = buildRelatorSnapshot(
                state = state,
                queries = queries,
                idleCycle = if (moment == RelatorMoment.IDLE_NUDGE) 1 else 0,
                tracker = relatorChangeTracker,
            )
            val context = RelatorContextBuilder.buildContext(
                state = state,
                snapshot = snapshot,
                restRemainingSeconds = restTimerRemaining.value,
                sessionTimeRemainingSeconds = sessionTimeRemainingSeconds.value,
                queries = queries,
                moment = moment,
            )
            val result = WorkoutRelatorEngine.resolve(
                context = context,
                snapshot = snapshot,
                selectorState = relatorSelectorState,
                longTermMemory = relatorLongTerm,
                previousText = lastRelatorText,
            )
            Pair(result, WorkoutRelatorEngine.toUiResolution(result, context))
        }
        val result = packed.first
        val ui = packed.second
        relatorSelectorState = result.selectorState
        if (result.longTermMemory != relatorLongTerm) {
            relatorLongTerm = result.longTermMemory
            val encoded = relatorLongTerm.encode()
            if (encoded != lastPersistedRelatorMemoryJson) {
                lastPersistedRelatorMemoryJson = encoded
                repository.updateSettings { settings ->
                    settings.copy(relatorMemoryJson = encoded)
                }
            }
        }
        if (!ui.holdPrevious) lastRelatorText = ui.text
        _relatorResolution.value = ui
    }

    private fun buildRelatorSnapshot(
        state: WorkoutUiState,
        queries: RelatorBuilderQueries,
        idleCycle: Int,
        tracker: RelatorChangeTracker,
    ): LiveRelatorSnapshot = RelatorContextBuilder.buildSnapshot(
        state = state,
        queries = queries,
        tracker = tracker,
        restRemainingSeconds = restTimerRemaining.value,
        sessionTimeRemainingSeconds = sessionTimeRemainingSeconds.value,
        idleCycle = idleCycle,
        warmupWeightDrafts = _relatorWarmupDrafts.value,
        assistAck = _relatorAssistAck.value,
        gender = repository.settings.value.userVitals.gender,
        speechMemory = RelatorSpeechMemory(relatorSelectorState.fingerprints),
        shownConceptIds = relatorSelectorState.conceptSpokenThisSession,
    )

    /**
     * Hito de sesión que el reloj aún no ha visto (LR1g): mitad, último ejercicio o tiempo justo. Cada uno se entrega
     * una sola vez; el reloj lo convierte en MILESTONE.
     */
    private fun relatorMilestoneKey(state: WorkoutUiState, visible: List<Exercise>): String? {
        val total = visible.filter { !it.isCardio }.sumOf { it.sets.size }
        val done = state.completedSets.count { (_, set) -> !set.isWarmup && !set.skipped }
        val remaining = sessionTimeRemainingSeconds.value
        val applicable = buildList {
            if (total > 0 && done * 2 >= total) add("HALF")
            if (visible.isNotEmpty() && state.currentExerciseIdx >= visible.lastIndex) add("LAST_EXERCISE")
            if (remaining != null && remaining in 1..900) add("TIGHT_TIME")
        }
        val next = applicable.firstOrNull { it !in relatorMilestonesSeen } ?: return null
        relatorMilestonesSeen += next
        return next
    }

    private fun relatorNowMs(): Long = System.nanoTime() / 1_000_000L

    fun markWorkoutTagEducationSeen() {
        if (repository.settings.value.hasSeenWorkoutTagEducation) return
        repository.updateSettings { settings ->
            settings.copy(hasSeenWorkoutTagEducation = true)
        }
    }

    private fun restoreSkippedExercise(exerciseId: String) {
        if (!canMutateLivePlan()) return
        if (exerciseId.isBlank()) return
        var restored = false
        updateUiState { state ->
            if (exerciseId !in state.skippedExerciseIds) return@updateUiState state
            restored = true
            state.copy(skippedExerciseIds = state.skippedExerciseIds - exerciseId)
        }
        if (restored) persistOngoingState()
    }

    private fun moveExerciseToSessionEnd(exerciseId: String): Boolean {
        if (exerciseId.isBlank()) return false
        val state = _uiState.value
        val base = state.session ?: return false
        val modeSession = sessionForActiveMode(base, state.activeMode)
        val all = modeSession.allExercises()
        val target = all.firstOrNull { it.id == exerciseId } ?: return false
        // Una superserie es una unidad: si el ejercicio es miembro, se va al final con todo su bloque.
        val groupId = target.supersetGroupRefOrLegacyId()
        val moving = if (groupId != null) {
            all.filter { it.supersetGroupRefOrLegacyId() == groupId }.map { it.id }
        } else {
            listOf(exerciseId)
        }
        // El «Deshacer» se guarda ya sabiendo que el ejercicio existe (LV4, 10.2) y antes de devolverlo a la sesión si estaba omitido.
        pushGodModeUndo("Mover ejercicio al final")
        restoreSkippedExercise(exerciseId)
        reorderLive(all.map { it.id }.filterNot { it in moving } + moving)
        return true
    }

    private fun convertRemainingIncompleteToDropsets(): Boolean {
        val before = lastLiveMutation
        applyPendingSeriesTechnique(visibleExercises(_uiState.value).map { it.id }, SeriesTechnique.DROPSET)
        return lastLiveMutation !== before
    }

    private fun halveRemainingIncompleteSets(): Boolean {
        if (!canMutateLivePlan()) return false
        val state = _uiState.value
        val visible = visibleExercises(state)
        val currentIdx = state.currentExerciseIdx
        val currentSetIdx = state.currentSetIdx
        val extraOmits = mutableSetOf<String>()
        visible.forEachIndexed { exIdx, exercise ->
            val incomplete = exercise.sets.indices.filter { idx ->
                !WorkoutStepRules.isSetOmitted(exercise.id, idx, state.omittedSetKeys) &&
                    exercise.completionKeysForSet(idx).any { it !in state.completedSets }
            }
            if (incomplete.size <= 1) return@forEachIndexed
            incomplete.takeLast(incomplete.size / 2).forEach { idx ->
                extraOmits += WorkoutStepRules.omittedSetKey(exercise.id, idx)
            }
        }
        if (extraOmits.isEmpty()) return false
        pushGodModeUndo("Reducir series a la mitad")
        requestOmissions(setKeys = extraOmits)
        return true
    }

    private fun pushGodModeUndo(label: String) {
        val snapshot = captureGodModeUndoSnapshot(label)
        updateUiState { it.copy(godModeUndoStack = it.godModeUndoStack + snapshot) }
    }

    private fun captureGodModeUndoSnapshot(label: String): GodModeUndoSnapshot {
        val state = _uiState.value
        val modeSession = state.session?.let { sessionForActiveMode(it, state.activeMode) }
        return GodModeUndoSnapshot(
            label = label,
            session = modeSession,
            skippedExerciseIds = state.skippedExerciseIds,
            omittedSetKeys = state.omittedSetKeys,
            currentExerciseIdx = state.currentExerciseIdx,
            currentSetIdx = state.currentSetIdx,
            activeStepKey = state.activeStepKey,
            completedSets = state.completedSets,
            setDrafts = state.setDrafts,
            manualLoadOverrides = state.manualLoadOverrides,
            activeMode = state.activeMode,
            pendingStructuralChangesCount = state.pendingStructuralChanges.size,
        )
    }

    fun revertGodModeChange(stackIndex: Int) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val snapshot = state.godModeUndoStack.getOrNull(stackIndex) ?: return
        restoredWorkoutPlan(state, snapshot).rejection?.let { showWorkoutToast(it); return }
        val candidate = restoreWorkoutPlan(state, snapshot).copy(
            godModeUndoStack = godModeUndoStackAfterRevert(state.godModeUndoStack, stackIndex))
        commitLiveMutation(state, candidate) { refreshLoadSuggestions(_uiState.value) }
    }

    fun revertPlanAspect(aspectId: String) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val baseline = state.plannedSessionBaseline ?: return
        val current = state.session?.let { sessionForActiveMode(it, state.activeMode) } ?: return
        val aspects = diffSessionPlan(
            baseline = baseline,
            current = current,
            skippedExerciseIds = state.skippedExerciseIds,
            omittedSetKeys = state.omittedSetKeys,
            exerciseName = ::displayWorkoutExerciseName,
        )
        val aspect = aspects.firstOrNull { it.id == aspectId } ?: return
        val reverted = applySessionPlanAspectRevert(
            aspect = aspect,
            baseline = baseline,
            current = current,
            skippedExerciseIds = state.skippedExerciseIds,
            omittedSetKeys = state.omittedSetKeys,
        )
        val pendingPlan = pendingLateralityPlan(state, withModeSession(state.session ?: return, state.activeMode) { _ -> reverted.session })
        pendingPlan.rejection?.let { showWorkoutToast(it); return }
        val restoredSession = pendingPlan.session
        val preserved = preserveWorkoutRecords(state, restoredSession)
        val restoredMode = sessionForActiveMode(restoredSession, state.activeMode)
        val nextVisible = restoredMode.liveRoadmapExercises().filterNot { it.id in reverted.skippedExerciseIds }
        val clampedExIdx = state.currentExerciseIdx.coerceIn(0, nextVisible.lastIndex.coerceAtLeast(0))
        val targetEx = nextVisible.getOrNull(clampedExIdx)
        val clampedSetIdx = state.currentSetIdx.coerceIn(0, (targetEx?.sets?.lastIndex ?: 0).coerceAtLeast(0))
        val nextSteps = WorkoutStepRules.buildSteps(
            session = restoredMode,
            visibleExercises = nextVisible,
            omittedSetKeys = reverted.omittedSetKeys,
        )
        val resolvedStepKey = state.activeStepKey?.takeIf { key -> nextSteps.any { it.stepKey == key } }
            ?: targetEx?.let { ex ->
                nextSteps.firstOrNull { it.exerciseId == ex.id && it.setIndex == clampedSetIdx }?.stepKey
                    ?: nextSteps.firstOrNull { it.exerciseId == ex.id }?.stepKey
            }
            ?: nextSteps.firstOrNull()?.stepKey
        val candidate = state.copy(
            session = restoredSession,
            completedSets = preserved.completed,
            archivedCompletedExercises = preserved.archived,
            currentExerciseIdx = clampedExIdx,
            currentSetIdx = clampedSetIdx,
            activeStepKey = resolvedStepKey,
            editingState = null,
            setDrafts = remapIndexKeyedMap(current, restoredMode, state.setDrafts),
            manualLoadOverrides = remapIndexKeyedMap(current, restoredMode, state.manualLoadOverrides),
            persistedLoadModeBySet = remapIndexKeyedMap(current, restoredMode, state.persistedLoadModeBySet),
            setAdvancedFeedback = remapIndexKeyedMap(current, restoredMode, state.setAdvancedFeedback),
            activeSubTagsBySetKey = remapIndexKeyedMap(current, restoredMode, state.activeSubTagsBySetKey),
            skippedExerciseIds = reverted.skippedExerciseIds,
            omittedSetKeys = reverted.omittedSetKeys,
            pendingStructuralPersistence = null,
            pendingStructuralChanges = state.pendingStructuralChanges.filterNot { change ->
                when (change) {
                    is PendingStructuralChange.AddExercise -> aspect.exerciseId == change.newExerciseId
                    is PendingStructuralChange.RemoveExercise -> aspect.exerciseId == change.exerciseId
                    is PendingStructuralChange.AddSet -> aspect.exerciseId == change.exerciseId
                    is PendingStructuralChange.RemoveSet -> aspect.exerciseId == change.exerciseId
                    is PendingStructuralChange.UpdateExercisePrescription -> aspect.exerciseId == change.exerciseId
                    is PendingStructuralChange.SetExerciseRom -> aspect.exerciseId == change.exerciseId
                    is PendingStructuralChange.ReorderExercises -> aspect.kind == SessionPlanAspectKind.REORDERED
                    is PendingStructuralChange.AddSuperset -> aspect.kind == SessionPlanAspectKind.SUPERSET_CREATED
                    is PendingStructuralChange.DissolveSuperset -> aspect.kind == SessionPlanAspectKind.SUPERSET_DISSOLVED
                    else -> false
                }
            },
        )
        commitLiveMutation(state, candidate) {
            refreshLoadSuggestions(_uiState.value)
        }
    }

    fun dismissGodModeUndoBanner() {
        updateUiState { it.copy(godModeUndoStack = emptyList()) }
    }


    fun markWarmupComplete(exerciseId: String) {
        viewModelScope.launch { markWarmupCompleteForExercisesAndAwait(listOf(exerciseId)) }
    }

    /** Completes exactly one warm-up card and starts its configured rest. */
    fun completeWarmupStep(
        exerciseId: String,
        warmupSetId: String,
        usedWeightKg: Double? = null,
        reportedReps: Int? = null,
    ) {
        viewModelScope.launch { completeWarmupStepAndAwait(exerciseId, warmupSetId, usedWeightKg, reportedReps) }
    }

    internal suspend fun markWarmupCompleteAndAwait(exerciseId: String, warmupSetId: String): WorkoutPersistResult =
        completeWarmupStepAndAwait(exerciseId, warmupSetId)

    internal suspend fun completeWarmupStepAndAwait(
        exerciseId: String,
        warmupSetId: String,
        usedWeightKg: Double? = null,
        reportedReps: Int? = null,
        report: PreparationReport? = null,
        rpe: Double? = null,
    ): WorkoutPersistResult {
        val state = _uiState.value
        val exercise = visibleExercises(state).firstOrNull { it.id == exerciseId }
            ?: return WorkoutPersistResult.Skipped
        val warmup = exercise.warmupSets.firstOrNull { it.id == warmupSetId }
            ?: return WorkoutPersistResult.Skipped
        val key = warmupCompletionKey(exerciseId, warmupSetId)
        val alreadyCompleted = key in state.warmupCompletedExerciseIds || exerciseId in state.warmupCompletedExerciseIds
        if (alreadyCompleted && report == null && rpe == null) return WorkoutPersistResult.Skipped

        val previous = state.completedSets[key]
        val completed = (previous ?: CompletedSet(id = key)).copy(
            weight = usedWeightKg?.coerceAtLeast(0.0) ?: previous?.weight ?: 0.0,
            reps = reportedReps?.coerceAtLeast(0) ?: previous?.reps ?: warmup.targetReps,
            rpe = rpe?.coerceIn(1.0, 10.0) ?: previous?.rpe,
            isWarmup = true,
        )
        val reports = if (report == null) state.preparationReports else state.preparationReports + (key to report)
        val candidate = state.copy(
            completedSets = state.completedSets + (key to completed),
            warmupCompletedExerciseIds = state.warmupCompletedExerciseIds + key,
            preparationReports = reports,
            persistenceRevision = state.persistenceRevision + 1,
        )
        val result = preparationCommitter.commit(key, candidate)
        if (!result.succeeded) return result

        if (!alreadyCompleted) {
            KpknDiagnosticLogger.event(
                namespace = "workout",
                name = "warmup_completed",
                fields = mapOf(
                    "exerciseId" to exerciseId,
                    "warmupSetId" to warmupSetId,
                    "usedWeightKg" to completed.weight,
                    "reportedReps" to completed.reps,
                ),
            )
            // Rest and navigation are post-commit effects; a failed Room write keeps
            // the active card and its editable values intact.
            if (canRunWorkoutTimers(_uiState.value)) {
                startPreparationRestIfNeeded(
                    seconds = warmup.restBetween ?: 0,
                    kind = RestTimerKind.WARMUP,
                    lastSet = completed,
                )
            }
        }
        return result
    }

    fun reportWarmupStep(
        exerciseId: String,
        warmupSetId: String,
        usedWeightKg: Double?,
        reportedReps: Int?,
    ) {
        viewModelScope.launch { reportWarmupStepAndAwait(exerciseId, warmupSetId, usedWeightKg, reportedReps) }
    }

    internal suspend fun reportWarmupStepAndAwait(
        exerciseId: String,
        warmupSetId: String,
        usedWeightKg: Double?,
        reportedReps: Int?,
        rpe: Double? = null,
    ): WorkoutPersistResult = completeWarmupStepAndAwait(
        exerciseId = exerciseId,
        warmupSetId = warmupSetId,
        usedWeightKg = usedWeightKg,
        reportedReps = reportedReps,
        report = PreparationReport(
            value = (reportedReps?.toDouble() ?: usedWeightKg ?: 0.0),
            unit = PreparationReportUnit.REPS,
            weightKg = usedWeightKg,
            reps = reportedReps,
        ),
        rpe = rpe,
    )

    fun markWarmupComplete(exerciseId: String, warmupSetId: String, completed: Boolean = true) {
        if (completed) {
            viewModelScope.launch { markWarmupCompleteAndAwait(exerciseId, warmupSetId) }
            return
        }
        viewModelScope.launch { setWarmupCompletionAndAwait(exerciseId, warmupSetId, completed = false) }
    }

    private suspend fun setWarmupCompletionAndAwait(
        exerciseId: String,
        warmupSetId: String,
        completed: Boolean,
    ): WorkoutPersistResult {
        val state = _uiState.value
        val key = warmupCompletionKey(exerciseId, warmupSetId)
        val alreadyCompleted = key in state.warmupCompletedExerciseIds || exerciseId in state.warmupCompletedExerciseIds
        if (completed == alreadyCompleted) return WorkoutPersistResult.Skipped
        if (completed) return completeWarmupStepAndAwait(exerciseId, warmupSetId)
        val candidate = state.copy(
            warmupCompletedExerciseIds = state.warmupCompletedExerciseIds - key - exerciseId,
            preparationReports = state.preparationReports - key,
            persistenceRevision = state.persistenceRevision + 1,
        )
        return preparationCommitter.commit(key, candidate)
    }

    private suspend fun markWarmupCompleteForExercisesAndAwait(exerciseIds: List<String>): WorkoutPersistResult {
        val state = _uiState.value
        val exercises = visibleExercises(state).filter { it.id in exerciseIds }.ifEmpty { return WorkoutPersistResult.Skipped }
        val completedIds = exercises.flatMap { exercise ->
            listOf(exercise.id) + exercise.warmupSets.map { warmupCompletionKey(exercise.id, it.id) }
        }.toSet()
        val candidate = state.copy(
            warmupCompletedExerciseIds = state.warmupCompletedExerciseIds + completedIds,
            persistenceRevision = state.persistenceRevision + 1,
        )
        val result = preparationCommitter.commit("warmup-skip:${exerciseIds.sorted().joinToString()}", candidate)
        if (result.succeeded && canRunWorkoutTimers(_uiState.value)) advanceAfterPreparation(exercises.first().id)
        return result
    }

    fun skipWarmupPreparationForExercises(exerciseIds: List<String>) {
        viewModelScope.launch { skipWarmupPreparationForExercisesAndAwait(exerciseIds) }
    }

    internal suspend fun skipWarmupPreparationForExercisesAndAwait(exerciseIds: List<String>): WorkoutPersistResult {
        val state = _uiState.value
        val exercises = visibleExercises(state).filter { it.id in exerciseIds }.ifEmpty { return WorkoutPersistResult.Skipped }
        val keys = exercises.flatMap { exercise -> exercise.warmupSets.map { warmupCompletionKey(exercise.id, it.id) } }
        if (keys.isEmpty()) return WorkoutPersistResult.Skipped
        val candidate = state.copy(
            warmupCompletedExerciseIds = state.warmupCompletedExerciseIds + keys,
            persistenceRevision = state.persistenceRevision + 1,
        )
        val result = preparationCommitter.commit("warmup-skip:${exerciseIds.sorted().joinToString()}", candidate)
        if (result.succeeded && canRunWorkoutTimers(_uiState.value)) advanceAfterPreparation(exercises.first().id)
        return result
    }

    fun recordWarmupWeight(exerciseId: String, warmupSetId: String, weightKg: Double) {
        if (!canMutateLivePlan() || !weightKg.isFinite() || weightKg < 0.0) return
        val state = _uiState.value
        val key = warmupCompletionKey(exerciseId, warmupSetId)
        val current = _uiState.value.completedSets[key]
        val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId } ?: return
        val warmup = exercise.warmupSets.firstOrNull { it.id == warmupSetId } ?: return
        val completed = (current ?: CompletedSet(id = key)).copy(
            weight = weightKg.coerceAtLeast(0.0),
            reps = warmup.targetReps,
            isWarmup = true,
        )
        commitLiveMutation(state, state.copy(completedSets = state.completedSets + (key to completed)))
    }

    fun recordWarmupEffort(exerciseId: String, warmupSetId: String, effort: com.example.kpkn.domain.workout.WarmupEffort) {
        val rpe = when (effort) {
            com.example.kpkn.domain.workout.WarmupEffort.LIGHT -> 5.0
            com.example.kpkn.domain.workout.WarmupEffort.NORMAL -> 7.0
            com.example.kpkn.domain.workout.WarmupEffort.HEAVY -> 9.0
        }
        recordWarmupHeaviness(exerciseId, warmupSetId, rpe)
    }

    fun addWarmupSetToExercise(exerciseId: String) {
        val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId } ?: return
        val lastPercentage = exercise.warmupSets.lastOrNull()?.percentageOfWorkingWeight ?: 0.5
        val nextPercentage = if (lastPercentage < 0.9) (lastPercentage + 0.15).coerceAtMost(0.9) else 0.9
        val nextReps = ((exercise.warmupSets.lastOrNull()?.targetReps ?: 6) - 1).coerceAtLeast(1)
        val newWarmup = com.example.kpkn.data.models.WarmupSetDefinition(
            id = java.util.UUID.randomUUID().toString(),
            percentageOfWorkingWeight = nextPercentage,
            targetReps = nextReps,
            restBetween = 60,
        )
        updateExerciseDefinition(exerciseId, persistToProgram = false) { ex ->
            ex.copy(warmupSets = ex.warmupSets + newWarmup)
        }
    }

    fun setInitialTargetWorkingWeight(exerciseId: String, weightKg: Double) {
        val safeWeight = weightKg.coerceAtLeast(0.0)
        updateExerciseDefinition(exerciseId, persistToProgram = false) { ex ->
            ex.copy(
                sets = ex.sets.mapIndexed { idx, s ->
                    if (idx == 0 && (s.weight == null || (s.weight ?: 0.0) <= 0.0)) s.copy(weight = safeWeight) else s
                },
                reference1RM = ex.reference1RM ?: (safeWeight * 1.2),
            )
        }
    }

    fun addMobilityToCurrentExercise(exerciseId: String, mobility: com.example.kpkn.data.models.MobilityExercise) {
        val catalog = MobilityExerciseCatalog.findById(mobility.id) ?: return
        val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId } ?: return
        val already = exercise.mobilitySeries.any { series ->
            series.id == catalog.id ||
                series.exerciseDbId == catalog.id ||
                series.catalogConfigurationId == catalog.id ||
                series.name.equals(catalog.name, ignoreCase = true)
        }
        if (already) return
        pushGodModeUndo("Añadir movilidad")
        val newSeries = com.example.kpkn.data.models.MobilitySeries(
            id = catalog.id,
            exerciseDbId = catalog.id,
            name = catalog.name,
            sets = 1,
            durationSeconds = catalog.durationSeconds,
            notes = catalog.description,
            associatedDiscomforts = catalog.discomfortIds,
            bodyZones = listOf(catalog.bodyRegion),
            unit = com.example.kpkn.data.models.MobilityUnit.SECONDS,
            catalogConfigurationId = catalog.id,
        )
        updateExerciseDefinition(exerciseId, persistToProgram = false) { ex ->
            if (ex.mobilitySeries.any { it.id == catalog.id || it.catalogConfigurationId == catalog.id }) {
                ex
            } else {
                ex.copy(mobilitySeries = ex.mobilitySeries + newSeries)
            }
        }
    }

    fun addMobilityTimerSeconds(seconds: Int) {
        val current = liveMobilityTimer() ?: return
        val newTotal = (current.totalSeconds + seconds).coerceAtLeast(1)
        val newRemaining = (current.remainingSeconds + seconds).coerceAtLeast(0)
        val nowMs = System.currentTimeMillis()
        updateUiState { state ->
            state.copy(
                mobilityTotalTimerState = current.copy(
                    totalSeconds = newTotal,
                    remainingSeconds = newRemaining,
                    updatedAtMs = nowMs,
                    endsAtMs = if (current.isRunning) nowMs + newRemaining * 1000L else 0L,
                ),
            )
        }
        publishMobilityTick(newRemaining)
        persistOngoingState()
    }

    fun resetMobilityGlobalTimer(exerciseId: String) {
        pauseMobilityGlobalTimer()
        val key = WorkoutStepRules.mobilityGlobalTimerKey(exerciseId)
        val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId } ?: return
        val configuredSeconds = (exercise.mobilityConfig?.totalMinutes ?: 1).coerceAtLeast(1) * 60
        updateUiState { state ->
            state.copy(
                mobilityTotalTimerState = MobilityTotalTimerState(
                    stepKey = key,
                    totalSeconds = configuredSeconds,
                    remainingSeconds = configuredSeconds,
                    isRunning = false,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }
        publishMobilityTick(configuredSeconds)
        persistOngoingState()
    }

    fun advanceAfterPreparation(exerciseId: String) {
        val state = _uiState.value
        // A checkbox/skip/report callback may still be awaiting Room. Never move
        // the visible cursor while that completion has not been acknowledged.
        if (recordingGate.isBusy() || !canRunWorkoutTimers(state)) return
        // Respect the user's course: advance to the next incomplete step after the
        // current cursor — never jump back to an earlier incomplete mobility/warmup.
        val targetStep = stepNavigator.nextIncompleteStepAfter(state, includeCurrent = false)
            ?: stepNavigator.nextIncompleteStepAfter(state, includeCurrent = true)
        targetStep?.let { step ->
            selectWorkoutStep(step.stepKey)
        } ?: openFinishSheet()
    }

    fun skipMobilityPreparation(exerciseId: String) {
        skipMobilityPreparationForExercises(listOf(exerciseId))
    }

    fun skipMobilityPreparationForExercises(exerciseIds: List<String>) {
        viewModelScope.launch { skipMobilityPreparationForExercisesAndAwait(exerciseIds) }
    }

    internal suspend fun skipMobilityPreparationForExercisesAndAwait(exerciseIds: List<String>): WorkoutPersistResult {
        val state = _uiState.value
        val exercises = visibleExercises(state).filter { it.id in exerciseIds }.ifEmpty { return WorkoutPersistResult.Skipped }
        val mobilityKeys = exercises.flatMap { exercise ->
            exercise.mobilitySeries.flatMap { mobility ->
                (0 until mobility.sets.coerceAtLeast(1)).map { mobilitySetIndex ->
                    mobilityCompletionKey(exercise.id, mobility.id, mobilitySetIndex)
                }
            }
        }
        if (mobilityKeys.isEmpty()) return WorkoutPersistResult.Skipped
        val candidate = state.copy(
            mobilityCompletedExerciseIds = state.mobilityCompletedExerciseIds + mobilityKeys,
            persistenceRevision = state.persistenceRevision + 1,
        )
        val result = preparationCommitter.commit("mobility-skip:${exerciseIds.sorted().joinToString()}", candidate)
        if (result.succeeded && canRunWorkoutTimers(_uiState.value)) advanceAfterPreparation(exercises.first().id)
        return result
    }

    fun skipWarmupPreparation(exerciseId: String) {
        skipWarmupPreparationForExercises(listOf(exerciseId))
    }

    fun recordWarmupHeaviness(exerciseId: String, warmupSetId: String, rpe: Double) {
        viewModelScope.launch { recordWarmupHeavinessAndAwait(exerciseId, warmupSetId, rpe) }
    }

    internal suspend fun recordWarmupHeavinessAndAwait(
        exerciseId: String,
        warmupSetId: String,
        rpe: Double,
    ): WorkoutPersistResult {
        val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId }
            ?: return WorkoutPersistResult.Skipped
        val warmup = exercise.warmupSets.firstOrNull { it.id == warmupSetId } ?: return WorkoutPersistResult.Skipped
        val state = _uiState.value
        val key = warmupCompletionKey(exerciseId, warmupSetId)
        val current = state.completedSets[key]
        // LV-C: el % es de la carga de TRABAJO (la misma base que la tarjeta), no del 1RM; la capacidad solo cubre su ausencia. Si la
        // tarjeta muestra unos kg alcanzables con el material, se registran esos mismos.
        val warmupIndex = exercise.warmupSets.indexOfFirst { it.id == warmupSetId }
        val activeTag = state.exerciseTags[exerciseId]
        val targetWeight = getWarmupSuggestedWeight(exercise, warmupIndex, activeTag)
            ?: warmupTargetLoadKg(
                percentageOfWorkingWeight = warmup.percentageOfWorkingWeight,
                workingLoadKg = getWarmupWorkingWeightAnchor(exercise, activeTag)
                    ?: exercise.sets.firstOrNull { it.weight != null && it.weight > 0.0 }?.weight,
                referenceCapacityKg = resolveReferenceCapacity(exercise),
            )
        val completed = (current ?: CompletedSet(id = key)).copy(
            weight = if ((current?.weight ?: 0.0) > 0.0) current?.weight ?: targetWeight else targetWeight,
            reps = warmup.targetReps,
            rpe = rpe.coerceIn(1.0, 10.0),
            isWarmup = true,
        )
        val candidate = state.copy(
            completedSets = state.completedSets + (key to completed),
            persistenceRevision = state.persistenceRevision + 1,
        )
        return preparationCommitter.commit(key, candidate)
    }

    /** Completes exactly one planned mobility series occurrence. */
    fun completeMobilityStep(exerciseId: String, mobilityId: String, mobilitySetIndex: Int = 0) {
        viewModelScope.launch { completeMobilityStepAndAwait(exerciseId, mobilityId, mobilitySetIndex) }
    }

    internal suspend fun markMobilityCompleteAndAwait(
        exerciseId: String,
        mobilityId: String,
        mobilitySetIndex: Int = 0,
    ): WorkoutPersistResult = completeMobilityStepAndAwait(exerciseId, mobilityId, mobilitySetIndex)

    private suspend fun completeMobilityStepAndAwait(
        exerciseId: String,
        mobilityId: String,
        mobilitySetIndex: Int = 0,
        report: PreparationReport? = null,
    ): WorkoutPersistResult {
        val state = _uiState.value
        val exercise = visibleExercises(state).firstOrNull { it.id == exerciseId } ?: return WorkoutPersistResult.Skipped
        val mobility = exercise.mobilitySeries.firstOrNull { it.id == mobilityId } ?: return WorkoutPersistResult.Skipped
        val key = mobilityCompletionKey(exerciseId, mobilityId, mobilitySetIndex)
        val alreadyCompleted = key in state.mobilityCompletedExerciseIds
        if (alreadyCompleted && report == null) return WorkoutPersistResult.Skipped
        val candidate = state.copy(
            mobilityCompletedExerciseIds = state.mobilityCompletedExerciseIds + key,
            preparationReports = if (report == null) state.preparationReports else state.preparationReports + (key to report),
            persistenceRevision = state.persistenceRevision + 1,
        )
        val result = preparationCommitter.commit(key, candidate)
        if (!result.succeeded) return result
        if (!alreadyCompleted) {
            KpknDiagnosticLogger.event(
                namespace = "workout",
                name = "mobility_completed",
                fields = mapOf("exerciseId" to exerciseId, "mobilityId" to mobilityId, "setIndex" to mobilitySetIndex),
            )
            // Stay on the same MOV card for inline rest; Continuar advances course.
            if (canRunWorkoutTimers(_uiState.value)) {
                startPreparationRestIfNeeded(
                    seconds = mobility.restBetweenSeconds,
                    kind = RestTimerKind.WARMUP,
                    lastSet = CompletedSet(id = key),
                )
            }
        }
        return result
    }

    fun reportMobilityStep(
        exerciseId: String,
        mobilityId: String,
        value: Double,
        unit: PreparationReportUnit,
        mobilitySetIndex: Int = 0,
    ) {
        viewModelScope.launch { reportMobilityStepAndAwait(exerciseId, mobilityId, value, unit, mobilitySetIndex) }
    }

    internal suspend fun reportMobilityStepAndAwait(
        exerciseId: String,
        mobilityId: String,
        value: Double,
        unit: PreparationReportUnit,
        mobilitySetIndex: Int = 0,
    ): WorkoutPersistResult = completeMobilityStepAndAwait(
        exerciseId = exerciseId,
        mobilityId = mobilityId,
        mobilitySetIndex = mobilitySetIndex,
        report = PreparationReport(value.coerceAtLeast(0.0), unit),
    )

    internal suspend fun markMobilityTotalCompleteAndAwait(exerciseId: String): WorkoutPersistResult {
        val state = _uiState.value
        val key = WorkoutStepRules.mobilityTotalStepKey(exerciseId)
        if (key in state.mobilityTotalCompletedStepKeys) return WorkoutPersistResult.Skipped
        val candidate = state.copy(
            mobilityTotalCompletedStepKeys = state.mobilityTotalCompletedStepKeys + key,
            mobilityTotalTimerState = null,
            persistenceRevision = state.persistenceRevision + 1,
        )
        val result = preparationCommitter.commit(key, candidate)
        if (!result.succeeded) return result
        mobilityTotalTimerJob?.cancel()
        mobilityTotalTimerJob = null
        publishMobilityTick(0)
        KpknDiagnosticLogger.event(
            namespace = "workout",
            name = "mobility_total_completed",
            fields = mapOf("exerciseId" to exerciseId),
        )
        if (canRunWorkoutTimers(_uiState.value)) advanceAfterPreparation(exerciseId)
        return result
    }

    fun announceCurrentStepOnReadinessDismissed() {
        voiceCommandHandler.speakCurrentStepAnnouncementIfEnabled()
    }

    fun markMobilityTotalComplete(exerciseId: String) {
        viewModelScope.launch { markMobilityTotalCompleteAndAwait(exerciseId) }
    }

    fun startMobilityTotalTimer(exerciseId: String, totalMinutes: Int) {
        if (!canRunWorkoutTimers(_uiState.value)) return
        val key = WorkoutStepRules.mobilityTotalStepKey(exerciseId)
        val current = _uiState.value
        if (key in current.mobilityTotalCompletedStepKeys) return
        if (current.mobilityTotalTimerState?.stepKey == key && current.mobilityTotalTimerState.isRunning) return
        val totalSeconds = totalMinutes.coerceAtLeast(1) * 60
        val remaining = current.mobilityTotalTimerState
            ?.takeIf { it.stepKey == key }
            ?.remainingSeconds
            ?.coerceIn(0, totalSeconds)
            ?: totalSeconds
        if (remaining <= 0) {
            markMobilityTotalComplete(exerciseId)
            return
        }
        val nowMs = System.currentTimeMillis()
        updateUiState {
            it.copy(
                mobilityTotalTimerState = MobilityTotalTimerState(
                    stepKey = key,
                    totalSeconds = totalSeconds,
                    remainingSeconds = remaining,
                    isRunning = true,
                    updatedAtMs = nowMs,
                    endsAtMs = nowMs + remaining * 1000L,
                ),
                activeStepKey = key,
            )
        }
        publishMobilityTick(remaining)
        persistOngoingState()
        launchMobilityTimer(key, exerciseId, isGlobal = false)
    }

    fun pauseMobilityTotalTimer() {
        mobilityTotalTimerJob?.cancel()
        mobilityTotalTimerJob = null
        if (_uiState.value.mobilityTotalTimerState?.isRunning != true) return
        val remaining = liveMobilityTimer()?.remainingSeconds
            ?: _uiState.value.mobilityTotalTimerState?.remainingSeconds
            ?: return
        updateUiState { state ->
            val timer = state.mobilityTotalTimerState ?: return@updateUiState state
            state.copy(
                mobilityTotalTimerState = timer.copy(
                    remainingSeconds = remaining,
                    isRunning = false,
                    updatedAtMs = System.currentTimeMillis(),
                    endsAtMs = 0L,
                ),
            )
        }
        publishMobilityTick(remaining)
        persistOngoingState()
    }

    fun resumeMobilityTotalTimer(exerciseId: String, totalMinutes: Int) =
        startMobilityTotalTimer(exerciseId, totalMinutes)

    fun completeMobilityTotalTimer(exerciseId: String) = markMobilityTotalComplete(exerciseId)

    /**
     * Runs the single focused-mobility timer without creating a navigation step.
     * The checklist remains the source of completion; the timer is only the shared
     * execution clock and is persisted in the ongoing workout state.
     */
    fun startMobilityGlobalTimer(exerciseId: String, totalMinutes: Int) {
        if (!canRunWorkoutTimers(_uiState.value)) return
        val exercise = visibleExercises(_uiState.value).firstOrNull { it.id == exerciseId } ?: return
        if (exercise.mobilitySeries.isEmpty()) return
        val key = WorkoutStepRules.mobilityGlobalTimerKey(exerciseId)
        val totalSeconds = totalMinutes.coerceAtLeast(1) * 60
        val current = _uiState.value
        if (current.mobilityTotalTimerState?.stepKey == key && current.mobilityTotalTimerState.isRunning) return
        val remaining = current.mobilityTotalTimerState
            ?.takeIf { it.stepKey == key }
            ?.remainingSeconds
            ?.takeIf { it > 0 }
            ?.coerceAtMost(totalSeconds)
            ?: totalSeconds
        val nowMs = System.currentTimeMillis()
        updateUiState {
            it.copy(
                mobilityTotalTimerState = MobilityTotalTimerState(
                    stepKey = key,
                    totalSeconds = totalSeconds,
                    remainingSeconds = remaining,
                    isRunning = true,
                    updatedAtMs = nowMs,
                    endsAtMs = nowMs + remaining * 1000L,
                ),
            )
        }
        publishMobilityTick(remaining)
        persistOngoingState()
        launchMobilityTimer(key, exerciseId, isGlobal = true)
    }

    private fun launchMobilityTimer(key: String, exerciseId: String, isGlobal: Boolean) {
        mobilityTotalTimerJob?.cancel()
        mobilityTotalTimerJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val timer = _uiState.value.mobilityTotalTimerState
                    ?.takeIf { it.stepKey == key && it.isRunning }
                    ?: return@launch
                val nowMs = System.currentTimeMillis()
                val nextRemaining = ((timer.endsAtMs - nowMs + 999L) / 1_000L).toInt().coerceAtLeast(0)
                publishMobilityTick(nextRemaining)
                if (nextRemaining == 0) {
                    if (isGlobal) {
                        updateUiState { it.copy(mobilityTotalTimerState = timer.copy(
                            remainingSeconds = 0, isRunning = false, updatedAtMs = nowMs,
                        )) }
                        persistOngoingState()
                    } else {
                        markMobilityTotalComplete(exerciseId)
                    }
                    return@launch
                }
                persistOngoingState(immediate = false)
            }
        }
    }

    fun pauseMobilityGlobalTimer() = pauseMobilityTotalTimer()

    fun firstIncompleteStepForExercise(exercise: Exercise): WorkoutStep? =
        stepNavigator.firstIncompleteStepForExercise(_uiState.value, exercise)

    fun skipRemainingPreparation(exerciseId: String) {
        viewModelScope.launch { skipRemainingPreparationAndAwait(exerciseId) }
    }

    internal suspend fun skipRemainingPreparationAndAwait(exerciseId: String): WorkoutPersistResult {
        val state = _uiState.value
        val exercise = visibleExercises(state).firstOrNull { it.id == exerciseId }
            ?: return WorkoutPersistResult.Skipped
        val mobilityKeys = exercise.mobilitySeries.flatMap { mobility ->
            (0 until mobility.sets.coerceAtLeast(1)).map { mobilitySetIndex ->
                mobilityCompletionKey(exerciseId, mobility.id, mobilitySetIndex)
            }
        }
        val warmupKeys = exercise.warmupSets.map { warmupCompletionKey(exerciseId, it.id) }
        if (mobilityKeys.isEmpty() && warmupKeys.isEmpty()) return WorkoutPersistResult.Skipped
        val candidate = state.copy(
            mobilityCompletedExerciseIds = state.mobilityCompletedExerciseIds + mobilityKeys,
            warmupCompletedExerciseIds = state.warmupCompletedExerciseIds + warmupKeys,
            persistenceRevision = state.persistenceRevision + 1,
        )
        val result = preparationCommitter.commit("prep-skip:$exerciseId", candidate)
        if (result.succeeded && canRunWorkoutTimers(_uiState.value)) advanceAfterPreparation(exerciseId)
        return result
    }

    fun setMobilityExerciseCompleted(
        exerciseId: String,
        mobilityId: String,
        completed: Boolean,
    ) {
        viewModelScope.launch { setMobilityExerciseCompletedAndAwait(exerciseId, mobilityId, completed) }
    }

    private suspend fun setMobilityExerciseCompletedAndAwait(
        exerciseId: String,
        mobilityId: String,
        completed: Boolean,
    ): WorkoutPersistResult {
        val state = _uiState.value
        val exercise = visibleExercises(state).firstOrNull { it.id == exerciseId } ?: return WorkoutPersistResult.Skipped
        if (exercise.mobilitySeries.none { it.id == mobilityId }) return WorkoutPersistResult.Skipped
        val mobility = exercise.mobilitySeries.first { it.id == mobilityId }
        val keys = (0 until mobility.sets.coerceAtLeast(1)).map { idx ->
            mobilityCompletionKey(exerciseId, mobilityId, idx)
        }
        val alreadyDone = keys.all { it in state.mobilityCompletedExerciseIds }
        if (completed == alreadyDone) return WorkoutPersistResult.Skipped
        val candidate = if (completed) {
            state.copy(
                mobilityCompletedExerciseIds = state.mobilityCompletedExerciseIds + keys,
                persistenceRevision = state.persistenceRevision + 1,
            )
        } else {
            state.copy(
                mobilityCompletedExerciseIds = state.mobilityCompletedExerciseIds - keys.toSet(),
                preparationReports = state.preparationReports - keys.toSet(),
                persistenceRevision = state.persistenceRevision + 1,
            )
        }
        val result = preparationCommitter.commit("mobility-checklist:$exerciseId:$mobilityId", candidate)
        if (!result.succeeded) return result
        if (completed) {
            KpknDiagnosticLogger.event(
                namespace = "workout",
                name = "mobility_completed",
                fields = mapOf("exerciseId" to exerciseId, "mobilityId" to mobilityId, "sets" to mobility.sets),
            )
        }
        return result
    }

    fun markMobilityComplete(
        exerciseId: String,
        mobilityId: String,
        mobilitySetIndex: Int = 0,
        completed: Boolean = true,
    ) {
        if (completed) {
            viewModelScope.launch { markMobilityCompleteAndAwait(exerciseId, mobilityId, mobilitySetIndex) }
            return
        }
        viewModelScope.launch { setMobilityCompletionAndAwait(exerciseId, mobilityId, mobilitySetIndex, false) }
    }

    private suspend fun setMobilityCompletionAndAwait(
        exerciseId: String,
        mobilityId: String,
        mobilitySetIndex: Int,
        completed: Boolean,
    ): WorkoutPersistResult {
        val state = _uiState.value
        val key = mobilityCompletionKey(exerciseId, mobilityId, mobilitySetIndex)
        val alreadyCompleted = key in state.mobilityCompletedExerciseIds
        if (completed == alreadyCompleted) return WorkoutPersistResult.Skipped
        if (completed) return completeMobilityStepAndAwait(exerciseId, mobilityId, mobilitySetIndex)
        val candidate = state.copy(
            mobilityCompletedExerciseIds = state.mobilityCompletedExerciseIds - key,
            preparationReports = state.preparationReports - key,
            persistenceRevision = state.persistenceRevision + 1,
        )
        return preparationCommitter.commit(key, candidate)
    }

    private fun startPreparationRestIfNeeded(
        seconds: Int,
        kind: RestTimerKind,
        lastSet: CompletedSet?,
    ) {
        if (seconds <= 0) return
        val state = _uiState.value
        if (state.showPostExerciseSheet || state.showFinishSheet || state.activeStepKey.isNullOrBlank()) return
        startRestTimer(
            seconds = seconds,
            advanceOnFinish = false,
            lastSet = lastSet,
            kind = kind,
        )
    }

    fun cardioGpsSessionKey(exerciseId: String): String {
        val state = _uiState.value
        return cardioGpsSessionKey(state, exerciseId, state.currentSetIdx)
    }

    fun cardioGpsSessionKey(exerciseId: String, setIndex: Int): String =
        cardioGpsSessionKey(_uiState.value, exerciseId, setIndex)

    private fun cardioGpsSessionKey(state: WorkoutUiState, exerciseId: String, setIndex: Int): String {
        val exercise = visibleExercises(state).firstOrNull { it.id == exerciseId }
        val setId = exercise?.sets?.getOrNull(setIndex)?.id ?: setIndex.toString()
        return "$programId::$sessionId::${state.startTimeMs}::$exerciseId::$setId"
    }

    /** Read the live cursor at callback time so an offscreen pager card cannot mutate another set. */
    fun isCurrentCardioPageAction(exerciseId: String, setIndex: Int, expectedSetId: String? = null): Boolean {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.isCardio }
            ?: return false
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if (expectedSetId != null && setId != expectedSetId) return false
        return setIndex in WorkoutStepRules.cardioSetIndices(exercise, state.omittedSetKeys) &&
            cardioTimerAllowsTarget(state.cardioTimerState, exercise.id, setIndex, setId) &&
            isCardioPageActionAllowed(
                pageExerciseId = exerciseId,
                pageSetIndex = setIndex,
                activeExerciseId = exercise.id,
                activeSetIndex = state.currentSetIdx,
                activeStepKey = state.activeStepKey,
            )
    }

    internal fun isCurrentCardioStartTarget(target: CardioStartTarget): Boolean =
        (target.executionStartedAtMs == 0L || _uiState.value.startTimeMs == target.executionStartedAtMs) &&
            isCurrentCardioPageAction(target.exerciseId, target.setIndex, target.setId)

    /** Selects the exact pending (or already-running) cardio block before leaving Lista. */
    internal fun prepareCardioPageFromList(requestedExerciseId: String): CardioStartTarget? {
        val state = _uiState.value
        val exercises = visibleExercises(state)
        val requested = exercises.firstOrNull { it.id == requestedExerciseId && it.isCardio } ?: return null
        val protectedTimer = state.cardioTimerState?.takeIf(::cardioTimerProtectsSeries)
        val protectedExercise = protectedTimer?.let { timer ->
            exercises.firstOrNull { it.id == timer.exerciseId && it.isCardio }
        }
        val exercise = protectedExercise ?: requested
        val protectedSetIndex = protectedTimer
            ?.takeIf { protectedExercise?.id == exercise.id }
            ?.let { timer -> timer.setId?.let { id -> exercise.sets.indexOfFirst { it.id == id } } ?: 0 }
            ?.takeIf { it in WorkoutStepRules.cardioSetIndices(exercise, state.omittedSetKeys) }
        val setIndex = protectedSetIndex
            ?: preferredPendingCardioSetIndex(exercise, state.completedSets, null, state.omittedSetKeys)
            ?: WorkoutStepRules.cardioSetIndices(exercise, state.omittedSetKeys).lastOrNull()
            ?: return null

        // Selecting the canonical step first prevents an old card callback from
        // being accepted after the view transition.
        selectWorkoutStep(WorkoutStepRules.cardioStepKey(exercise.id, setIndex))

        val selected = _uiState.value
        if (!isCurrentCardioPageAction(exercise.id, setIndex)) return null
        val setId = exercise.sets.getOrNull(setIndex)?.id
        val matchingTimer = selected.cardioTimerState?.takeIf {
            isTimerForCardioSet(it, exercise.id, setIndex, setId)
        }
        val completed = WorkoutStepRules.cardioCompletionKey(exercise.id, setIndex) in selected.completedSets
        val shouldStart = !completed && !cardioTimerProtectsSeries(matchingTimer)
        return CardioStartTarget(
            exerciseId = exercise.id,
            setIndex = setIndex,
            setId = setId,
            requiresGps = exercise.cardioDetails?.requiresGps == true,
            shouldStart = shouldStart,
            executionStartedAtMs = selected.startTimeMs,
            openCardsTemporarily = true,
        )
    }

    /** Starts a ViewModel-owned countdown for one execution and one exact cardio series. */
    internal fun cancelCardioStartCountdown() {
        cardioStartRequestId += 1L
        cardioStartCountdownJob?.cancel()
        cardioStartCountdownJob = null
        _cardioStartCountdown.value = null
    }

    fun startCardioCountdown(
        exerciseId: String,
        setIndex: Int,
        useGps: Boolean = true,
        expectedSetId: String? = null,
    ) {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.isCardio && it.id == exerciseId }
            ?: return
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if (!isCurrentCardioPageAction(exerciseId, setIndex, expectedSetId) ||
            !canStartWorkoutRecording(state) || !canRunWorkoutTimers(state) ||
            WorkoutStepRules.cardioCompletionKey(exerciseId, setIndex) in state.completedSets ||
            cardioTimerProtectsSeries(state.cardioTimerState?.takeIf { isTimerForCardioSet(it, exerciseId, setIndex, setId) })) return

        val active = _cardioStartCountdown.value
        if (active != null && active.executionStartedAtMs == state.startTimeMs &&
            active.exerciseId == exerciseId && active.setIndex == setIndex && active.setId == setId) return

        cardioStartCountdownJob?.cancel()
        val request = CardioStartCountdown(
            requestId = ++cardioStartRequestId,
            executionStartedAtMs = state.startTimeMs,
            exerciseId = exerciseId,
            setIndex = setIndex,
            setId = setId,
            remainingSeconds = 3,
            useGps = useGps && exercise.cardioDetails?.requiresGps == true,
        )
        _cardioStartCountdown.value = request
        cardioStartCountdownJob = viewModelScope.launch {
            try {
                for (remaining in 3 downTo 1) {
                    if (!isCardioStartCountdownCurrent(request)) return@launch
                    _cardioStartCountdown.value = request.copy(remainingSeconds = remaining)
                    delay(900L)
                }
                if (!isCardioStartCountdownCurrent(request)) return@launch
                completeCardioCountdownRequest(request)
            } finally {
                if (_cardioStartCountdown.value?.requestId == request.requestId) {
                    _cardioStartCountdown.value = null
                }
            }
        }
    }

    /** Salta la cuenta atrás 3-2-1 del cardio e inicia inmediatamente el paso/GPS correspondiente. */
    fun skipCardioStartCountdown() {
        val active = _cardioStartCountdown.value ?: return
        cardioStartCountdownJob?.cancel()
        cardioStartCountdownJob = null
        if (isCardioStartCountdownCurrent(active)) {
            completeCardioCountdownRequest(active)
        }
        if (_cardioStartCountdown.value?.requestId == active.requestId) {
            _cardioStartCountdown.value = null
        }
    }

    private fun completeCardioCountdownRequest(request: CardioStartCountdown) {
        val currentExercise = visibleExercises(_uiState.value).firstOrNull { it.id == request.exerciseId } ?: return
        if (request.useGps && !com.example.kpkn.services.cardio.CardioGpsTracker.hasLocationPermission(appContext)) {
            cardioGpsPermissionDenied(request.exerciseId, request.setIndex)
            return
        }
        if (request.useGps) startCardioGps(request.exerciseId, request.setIndex)
        else startCardioTimer(request.exerciseId, currentExercise.cardioDetails?.effectiveDurationSeconds() ?: 1, request.setIndex)
    }

    private fun isCardioStartCountdownCurrent(request: CardioStartCountdown): Boolean {
        val state = _uiState.value
        val exercise = visibleExercises(state).firstOrNull { it.id == request.exerciseId } ?: return false
        return state.startTimeMs == request.executionStartedAtMs &&
            exercise.sets.getOrNull(request.setIndex)?.id == request.setId &&
            isCurrentCardioPageAction(request.exerciseId, request.setIndex) &&
            WorkoutStepRules.cardioCompletionKey(request.exerciseId, request.setIndex) !in state.completedSets &&
            !cardioTimerProtectsSeries(state.cardioTimerState?.takeIf {
                isTimerForCardioSet(it, request.exerciseId, request.setIndex, request.setId)
            })
    }

    private fun canSelectWorkoutStepWithCardioTimer(state: WorkoutUiState, step: WorkoutStep): Boolean =
        cardioTimerAllowsWorkoutStep(
            timer = state.cardioTimerState,
            step = step,
            visibleExercises = visibleExercises(state),
        )

    fun restoreCardioGpsIfAvailable(exercise: Exercise) {
        if (!exercise.isCardio || exercise.cardioDetails?.requiresGps != true) return
        val state = _uiState.value
        val setIndex = state.currentSetIdx
        val key = cardioGpsSessionKey(exercise.id, setIndex)
        val persisted = repository.ongoingWorkout.value
        val timer = persisted?.cardioTimerState
        val legacyCutoff = timer?.executionStartedAtMs?.takeIf { it > 0L }
            ?: timer?.updatedAtMs?.takeIf { it > 0L }?.let { updated ->
                (updated - timer.elapsedSeconds * 1_000L).coerceAtLeast(state.startTimeMs)
            }
        val restoredActiveCardio = legacyCutoff != null && persisted?.startTime == state.startTimeMs &&
            persisted.activeExerciseId == exercise.id && persisted.activeSetIndex == setIndex &&
            persisted.cardioTimerState?.exerciseId == exercise.id &&
            persisted.cardioTimerState?.status != CardioExecutionStatus.RECORDED
        viewModelScope.launch {
            CardioGpsTracker.restoreIfAvailable(
                appContext, key,
                legacySessionKey = if (restoredActiveCardio) "$programId::$sessionId::${exercise.id}" else null,
                executionStartedAtMs = state.startTimeMs,
                legacyMinPointAtMs = legacyCutoff ?: state.startTimeMs,
            )
        }
    }

    fun startCardioGps(expectedExerciseId: String? = null, expectedSetIndex: Int? = null) {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.isCardio && (expectedExerciseId == null || it.id == expectedExerciseId) }
            ?: return
        val setIndex = expectedSetIndex ?: state.currentSetIdx
        if (!isCurrentCardioPageAction(exercise.id, setIndex) || !canStartWorkoutRecording(state)) return
        val details = exercise.cardioDetails?.takeIf { it.requiresGps } ?: return
        startCardioTimer(exercise.id, details.effectiveDurationSeconds(), setIndex)
        val timer = _uiState.value.cardioTimerState ?: return
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if (!isTimerForCardioSet(timer, exercise.id, setIndex, setId) || timer.status != CardioExecutionStatus.RUNNING) return
        val startedAt = timer.executionStartedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        CardioGpsForegroundService.start(appContext, cardioGpsSessionKey(exercise.id, setIndex), startedAt)
    }

    fun pauseCardioGps(expectedExerciseId: String? = null, expectedSetIndex: Int? = null) {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.takeIf { it.isCardio } ?: return
        val setIndex = expectedSetIndex ?: state.currentSetIdx
        if (expectedExerciseId != null && exercise.id != expectedExerciseId) return
        if (!isCurrentCardioPageAction(exercise.id, setIndex)) return
        ownedCardioGpsKey(exercise.id, setIndex)?.let { CardioGpsForegroundService.pause(appContext, it) }
        pauseCardioTimer(exercise.id, setIndex)
    }

    fun resumeCardioGps(expectedExerciseId: String? = null, expectedSetIndex: Int? = null) {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.takeIf { it.isCardio } ?: return
        val setIndex = expectedSetIndex ?: state.currentSetIdx
        if ((expectedExerciseId != null && exercise.id != expectedExerciseId) ||
            !isCurrentCardioPageAction(exercise.id, setIndex) || !canStartWorkoutRecording(state) || !canRunWorkoutTimers(state)) return
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if (!cardioTimerAllowsTarget(state.cardioTimerState, exercise.id, setIndex, setId)) return
        val key = cardioGpsSessionKey(exercise.id, setIndex)
        if (CardioGpsTracker.state.value.sessionKey != key) return
        startCardioTimer(exercise.id, exercise.cardioDetails?.effectiveDurationSeconds() ?: 1, setIndex)
        val resumed = _uiState.value.cardioTimerState ?: return
        if (!isTimerForCardioSet(resumed, exercise.id, setIndex, setId) || resumed.status != CardioExecutionStatus.RUNNING) return
        ownedCardioGpsKey(exercise.id, setIndex)?.let { CardioGpsForegroundService.resume(appContext, it) }
    }

    private fun ownedCardioGpsKey(exerciseId: String, setIndex: Int): String? {
        if (!isCurrentCardioPageAction(exerciseId, setIndex)) return null
        val expected = cardioGpsSessionKey(exerciseId, setIndex)
        return CardioGpsTracker.state.value.sessionKey?.takeIf { it == expected }
    }

    fun cardioGpsPermissionDenied(expectedExerciseId: String? = null, expectedSetIndex: Int? = null) {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.isCardio && it.cardioDetails?.requiresGps == true &&
                (expectedExerciseId == null || it.id == expectedExerciseId) }
            ?: return
        val setIndex = expectedSetIndex ?: state.currentSetIdx
        if (!isCurrentCardioPageAction(exercise.id, setIndex)) return
        CardioGpsTracker.markPermissionDenied(cardioGpsSessionKey(exercise.id, setIndex))
    }

    fun startCardioTimer(exerciseId: String, totalSeconds: Int, expectedSetIndex: Int? = null) {
        val state = _uiState.value
        val currentExercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.isCardio && it.id == exerciseId }
            ?: return
        val setIndex = expectedSetIndex ?: state.currentSetIdx
        if (!isCurrentCardioPageAction(exerciseId, setIndex) || !canRunWorkoutTimers(state)) return
        val setId = currentExercise.sets.getOrNull(setIndex)?.id
        if (!cardioTimerAllowsTarget(state.cardioTimerState, exerciseId, setIndex, setId) ||
            state.cardioTimerState?.status == CardioExecutionStatus.AWAITING_CONFIRMATION) return
        val exercise = currentExercise
        val details = exercise.cardioDetails
        val currentTimer = liveCardioTimer() ?: state.cardioTimerState
        val previousTimer = currentTimer?.takeIf { isTimerForCardioSet(it, exerciseId, setIndex, setId) }
        if (previousTimer?.status == CardioExecutionStatus.RUNNING) {
            cardioHealthProvider.start(exerciseId)
            launchCardioInfoTicker(exerciseId)
            launchCardioTimerJob(exerciseId)
            return
        }
        val isFreshStart = previousTimer == null || previousTimer.status == CardioExecutionStatus.READY
        val isLibre = details != null && !details.hasIntervals() && details.targetDurationSeconds == null
        val safeTotal = if (isLibre) {
            0
        } else {
            (totalSeconds.takeIf { it > 0 } ?: details?.effectiveDurationSeconds() ?: 1)
                .coerceAtLeast(1)
        }
        val now = System.currentTimeMillis()
        val base = cardioTimerForStart(exerciseId, setId, currentTimer, safeTotal, isLibre, now)
        val running = CardioTimerEngine.start(base, now)
        updateUiState {
            it.copy(
                cardioTimerState = running,
                activeStepKey = WorkoutStepRules.cardioStepKey(exerciseId, setIndex),
            )
        }
        if (isFreshStart && details != null) dispatchCardioCue(details, CardioCueRules.sessionStartCue(details))
        publishCardioTick(running)
        persistOngoingState()
        cardioHealthProvider.start(exerciseId)
        launchCardioInfoTicker(exerciseId)
        launchCardioTimerJob(exerciseId)
    }

    /** Plays only a countdown cue for the still-current ready cardio card. */
    fun playCardioCountdownCue(exerciseId: String, expectedSetIndex: Int, remaining: Int) {
        if (remaining !in 1..3) return
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.id == exerciseId && it.isCardio } ?: return
        if (!isCurrentCardioPageAction(exerciseId, expectedSetIndex) || !canRunWorkoutTimers(state)) return
        val details = exercise.cardioDetails ?: return
        dispatchCardioCue(details, CardioCueRules.sessionCountdownCue(remaining, details))
    }

    private fun dispatchCardioCue(details: CardioDetails, cue: com.example.kpkn.domain.cardio.CardioCuePlan) {
        val settings = repository.settings.value
        val gated = cue.withSystemOutputPreferences(settings.soundsEnabled, settings.hapticFeedbackEnabled)
        cardioCuePlayer.play(gated)
        if (details.cueFlags().voice && voiceController.isEnabled()) {
            cue.speech?.let(voiceController::speakAnnouncement)
        }
    }

    private fun launchCardioTimerJob(exerciseId: String) {
        cardioTimerJob?.cancel()
        cardioTimerJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val nowMs = System.currentTimeMillis()
                val timer = liveCardioTimer()
                    ?.takeIf { it.exerciseId == exerciseId && it.status == CardioExecutionStatus.RUNNING }
                    ?: return@launch
                val ticked = CardioTimerEngine.restore(timer, nowMs)
                if (ticked === timer) continue
                val activeExercise = _uiState.value.let { st -> visibleExercises(st).firstOrNull { it.id == exerciseId } }
                val activeDetails = activeExercise?.cardioDetails
                val cut = if (activeDetails != null) {
                    autoCutCardioBlockIfReached(activeDetails, ticked)
                } else {
                    ticked
                }
                val updated = if (
                    cut.status != ticked.status ||
                    cut.elapsedSeconds != ticked.elapsedSeconds ||
                    cut.remainingSeconds != ticked.remainingSeconds ||
                    cut.gpsBlockIndex != ticked.gpsBlockIndex ||
                    cut.gpsBlockStartMeters != ticked.gpsBlockStartMeters
                ) {
                    cut.withSyncedEndsAt(nowMs)
                } else {
                    ticked
                }
                publishCardioTick(updated)
                if (updated.status != CardioExecutionStatus.RUNNING || updated !== ticked) {
                    updateUiState { state -> state.copy(cardioTimerState = updated) }
                }
                persistOngoingState(immediate = false)
                // Cues remain independent of the microphone; speech uses the announcement channel.
                runCatching {
                    val details = activeDetails
                    if (details?.hasIntervals() == true) {
                        val prev = CardioIntervalEngine.progressAt(details, timer.elapsedSeconds)
                        val curr = CardioIntervalEngine.progressAt(details, updated.elapsedSeconds)
                        if (curr != null) {
                            val transition = CardioCueRules.transitionCue(prev, curr, details)
                            val countdown = curr.currentBlock?.let {
                                CardioCueRules.countdownCue(curr.remainingInBlock, it.type, details)
                            }
                            dispatchCardioCue(details, transition)
                            if (countdown != null) dispatchCardioCue(details, countdown)
                            if (voiceController.isEnabled() && transition.speech == null && details.cueFlags().voice && prev?.currentIndex != curr.currentIndex && curr.currentBlock != null && !curr.isComplete && details.hiit == null) {
                                val b = curr.currentBlock
                                val speedLabel = b.speedKmh?.let { "${it.toString().trimEnd('0').trimEnd('.') } km/h" }
                                    ?: b.watts?.let { "${it}W" }
                                    ?: b.rpm?.let { "${it} RPM" }
                                    ?: b.intensityLevel?.let { "nivel $it" }
                                    ?: "nivel ${details.resolvedIntensityLevel()}"
                                voiceController.speakAnnouncement("Bloque ${curr.currentIndex + 1}: ${CardioIntervalEngine.blockTypeLabel(b.type)} a $speedLabel.")
                            }
                        }
                    }
                }
                if (updated.status != CardioExecutionStatus.RUNNING) return@launch
            }
        }
    }

    /** Auto-cuts only a configured work block; session completion remains manual. */
    private fun autoCutCardioBlockIfReached(details: CardioDetails, state: CardioTimerState): CardioTimerState {
        if (!details.hasIntervals() || state.status != CardioExecutionStatus.RUNNING) return state
        val progress = CardioIntervalEngine.progressAt(details, state.elapsedSeconds) ?: return state
        val block = progress.currentBlock ?: return state
        if (block.type != com.example.kpkn.data.models.CardioBlockType.WORK) return state
        val blockElapsed = (block.durationSeconds - progress.remainingInBlock).coerceAtLeast(0)
        val gps = CardioGpsTracker.state.value
        val expectedSetToken = state.setId ?: _uiState.value.currentSetIdx.toString()
        val gpsMatchesActiveSet = details.requiresGps &&
            gps.sessionKey == "$programId::$sessionId::${_uiState.value.startTimeMs}::${state.exerciseId}::$expectedSetToken"
        val currentGpsMeters = if (gpsMatchesActiveSet) gps.distanceMeters else 0.0
        val anchoredState = if (gpsMatchesActiveSet &&
            (state.gpsBlockIndex != progress.currentIndex || state.gpsBlockStartMeters == null)
        ) state.copy(gpsBlockIndex = progress.currentIndex, gpsBlockStartMeters = currentGpsMeters) else state
        val blockMeters = if (gpsMatchesActiveSet) {
            (currentGpsMeters - (anchoredState.gpsBlockStartMeters ?: currentGpsMeters)).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val targetDistanceReached = block.targetDistanceMeters?.let { target ->
            blockMeters >= target && blockMeters > 0.0
        } == true
        val targetKcalReached = block.targetKcal?.let { target ->
            val weight = currentBodyWeight()?.takeIf { it > 0.0 } ?: return@let false
            val estimate = com.example.kpkn.domain.calculations.CardioCalorieEngine.estimate(
                com.example.kpkn.domain.calculations.CardioCalorieInput(
                    details = details.copy(
                        intervalBlocks = listOf(block.copy(durationSeconds = blockElapsed.coerceAtLeast(1))),
                        intervalRounds = 1,
                    ),
                    weightKg = weight,
                    durationSeconds = blockElapsed,
                ),
            )
            estimate >= target
        } == true
        return if (targetDistanceReached || targetKcalReached) {
            CardioTimerEngine.skipToNextBlock(details, anchoredState, System.currentTimeMillis())
        } else {
            anchoredState
        }
    }

    fun pauseCardioTimer(expectedExerciseId: String? = null, expectedSetIndex: Int? = null) {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.takeIf { it.isCardio } ?: return
        val setIndex = expectedSetIndex ?: state.currentSetIdx
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if ((expectedExerciseId != null && exercise.id != expectedExerciseId) ||
            !isCurrentCardioPageAction(exercise.id, setIndex)) return
        val current = liveCardioTimer()
            ?.takeIf { isTimerForCardioSet(it, exercise.id, setIndex, setId) && it.status == CardioExecutionStatus.RUNNING }
            ?: return
        cardioTimerJob?.cancel()
        cardioTimerJob = null
        cardioInfoTickerJob?.cancel()
        cardioInfoTickerJob = null
        cardioHealthProvider.stop()
        val paused = CardioTimerEngine.pause(current, System.currentTimeMillis())
        updateUiState { it.copy(cardioTimerState = paused) }
        publishCardioTick(paused)
        persistOngoingState()
    }

    fun pauseCardioFromVoice(): Boolean {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.takeIf { it.isCardio } ?: return false
        val setIndex = state.currentSetIdx
        val timer = state.cardioTimerState ?: return false
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if (timer.status != CardioExecutionStatus.RUNNING || !isTimerForCardioSet(timer, exercise.id, setIndex, setId) ||
            !isCurrentCardioPageAction(exercise.id, setIndex)) return false
        if (exercise.cardioDetails?.requiresGps == true) {
            pauseCardioGps(exercise.id, setIndex)
        } else {
            pauseCardioTimer(exercise.id, setIndex)
        }
        return _uiState.value.cardioTimerState?.status == CardioExecutionStatus.PAUSED
    }

    fun resumeCardioFromVoice(): Boolean {
        val state = _uiState.value
        val timer = state.cardioTimerState ?: return false
        if (timer.status != CardioExecutionStatus.PAUSED) return false
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.isCardio && it.id == timer.exerciseId } ?: return false
        val setIndex = state.currentSetIdx
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if (!isTimerForCardioSet(timer, exercise.id, setIndex, setId) || !isCurrentCardioPageAction(exercise.id, setIndex)) return false
        val gpsKey = cardioGpsSessionKey(exercise.id, setIndex)
        if (exercise.cardioDetails?.requiresGps == true && CardioGpsTracker.state.value.sessionKey == gpsKey) {
            resumeCardioGps(exercise.id, setIndex)
        } else {
            startCardioTimer(exercise.id, timer.totalSeconds, setIndex)
        }
        return _uiState.value.cardioTimerState?.status == CardioExecutionStatus.RUNNING
    }

    fun skipCardioBlock(expectedExerciseId: String? = null, expectedSetIndex: Int? = null): Boolean {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.takeIf { it.isCardio }
            ?: return false
        val setIndex = expectedSetIndex ?: state.currentSetIdx
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if ((expectedExerciseId != null && exercise.id != expectedExerciseId) ||
            !isCurrentCardioPageAction(exercise.id, setIndex)) return false
        val details = exercise.cardioDetails?.takeIf { it.hasIntervals() } ?: return false
        val timer = liveCardioTimer()?.takeIf { isTimerForCardioSet(it, exercise.id, setIndex, setId) } ?: return false
        val nowMs = System.currentTimeMillis()
        val updated = CardioTimerEngine.skipToNextBlock(details, timer, nowMs).withSyncedEndsAt(nowMs)
        updateUiState { it.copy(cardioTimerState = updated) }
        publishCardioTick(updated)
        persistOngoingState()
        if (updated.status != CardioExecutionStatus.RUNNING) {
            cardioTimerJob?.cancel()
            cardioHealthProvider.stop()
        }
        return true
    }

    fun cardioStatusSpeech(): String? {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.takeIf { it.isCardio }
            ?: return null
        val details = exercise.cardioDetails ?: return null
        val setId = exercise.sets.getOrNull(state.currentSetIdx)?.id
        val timer = liveCardioTimer()?.takeIf { isTimerForCardioSet(it, exercise.id, state.currentSetIdx, setId) } ?: return null
        val progress = CardioIntervalEngine.progressAt(details, timer.elapsedSeconds)
        if (progress == null) return "Cardio: ${formatCardioStatusTime(timer.remainingSeconds)} restantes."
        if (progress.isComplete) return "Cardio terminado."
        val current = progress.currentBlock?.let { CardioIntervalEngine.blockTypeLabel(it.type) } ?: "bloque actual"
        val next = progress.nextBlock?.let { CardioIntervalEngine.blockTypeLabel(it.type) } ?: "fin"
        return "${current}, ${formatCardioStatusTime(progress.remainingInBlock)} restantes. Siguiente: $next."
    }

    private fun formatCardioStatusTime(totalSeconds: Int): String =
        "${(totalSeconds.coerceAtLeast(0) / 60).toString().padStart(2, '0')}:${(totalSeconds.coerceAtLeast(0) % 60).toString().padStart(2, '0')}"

    private fun launchCardioInfoTicker(exerciseId: String) {
        cardioInfoTickerJob?.cancel()
        cardioInfoTickerJob = viewModelScope.launch {
            while (true) {
                val timer = liveCardioTimer()
                    ?.takeIf { it.exerciseId == exerciseId && it.status == CardioExecutionStatus.RUNNING }
                    ?: return@launch
                val now = System.currentTimeMillis()
                val elapsedSinceLast = (now - timer.lastInfoAnnouncedAtMs).coerceAtLeast(0L)
                val waitMs = if (timer.lastInfoAnnouncedAtMs <= 0L) {
                    CARDIO_INFO_INTERVAL_MS
                } else {
                    (CARDIO_INFO_INTERVAL_MS - elapsedSinceLast).coerceAtLeast(1_000L)
                }
                delay(waitMs)
                val current = liveCardioTimer()
                    ?.takeIf { it.exerciseId == exerciseId && it.status == CardioExecutionStatus.RUNNING }
                    ?: return@launch
                val announcedAt = System.currentTimeMillis()
                updateUiState { state ->
                    val base = state.cardioTimerState ?: current
                    state.copy(cardioTimerState = base.copy(lastInfoAnnouncedAtMs = announcedAt))
                }
                persistOngoingState(immediate = false)
                if (voiceController.isEnabled()) {
                    voiceController.speakFeedbackUpdated("Cardio en curso: ${current.elapsedSeconds / 60} minutos realizados.")
                }
            }
        }
    }

    fun requestCardioRecord(
        exerciseId: String,
        durationSeconds: Int,
        distanceKm: Double?,
        averageHeartRate: Int?,
        expectedSetIndex: Int? = null,
    ) {
        val state = _uiState.value
        if (!canStartWorkoutRecording(state)) return
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.isCardio && it.id == exerciseId }
            ?: return
        val setIndex = expectedSetIndex ?: state.currentSetIdx
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if (!isCurrentCardioPageAction(exerciseId, setIndex) ||
            !cardioTimerAllowsTarget(state.cardioTimerState, exerciseId, setIndex, setId)) return
        val live = liveCardioTimer()?.takeIf { isTimerForCardioSet(it, exerciseId, setIndex, setId) }
        if (state.cardioTimerState?.let { !cardioTimerAllowsTarget(it, exerciseId, setIndex, setId) } == true) return
        cardioTimerJob?.cancel()
        cardioTimerJob = null
        cardioInfoTickerJob?.cancel()
        cardioInfoTickerJob = null
        cardioHealthProvider.stop()
        val details = exercise.cardioDetails ?: return
        if (details.requiresGps) ownedCardioGpsKey(exerciseId, setIndex)?.let { CardioGpsForegroundService.pause(appContext, it) }
        val total = live?.totalSeconds
            ?: details.effectiveDurationSeconds().coerceAtLeast(1)
        val elapsed = durationSeconds.coerceAtLeast(0)
        val base = live
            ?: CardioTimerState(exerciseId, total, (total - elapsed).coerceAtLeast(0),
                executionStartedAtMs = System.currentTimeMillis() - elapsed * 1_000L,
                setId = setId)
        val awaiting = CardioTimerEngine.requestConfirmation(
            base.copy(
                totalSeconds = total,
                remainingSeconds = (total - elapsed).coerceAtLeast(0),
                elapsedSeconds = elapsed,
                distanceKm = distanceKm,
                averageHeartRate = averageHeartRate,
            ),
            System.currentTimeMillis(),
        )
        updateUiState { it.copy(cardioTimerState = awaiting) }
        publishCardioTick(awaiting)
        persistOngoingState()
    }

    fun cancelCardioRecord(expectedExerciseId: String? = null, expectedSetIndex: Int? = null) {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)?.takeIf { it.isCardio } ?: return
        val setIndex = expectedSetIndex ?: state.currentSetIdx
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if ((expectedExerciseId != null && exercise.id != expectedExerciseId) ||
            !isCurrentCardioPageAction(exercise.id, setIndex)) return
        val current = (liveCardioTimer() ?: state.cardioTimerState)
            ?.takeIf { isTimerForCardioSet(it, exercise.id, setIndex, setId) } ?: return
        val cancelled = CardioTimerEngine.cancelConfirmation(current, System.currentTimeMillis())
        updateUiState { it.copy(cardioTimerState = cancelled) }
        publishCardioTick(cancelled)
        persistOngoingState()
    }

    fun startCardioFromVoice(): Boolean {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.isCardio }
            ?: return false
        val setIndex = state.currentSetIdx
        if (!isCurrentCardioPageAction(exercise.id, setIndex)) return false
        if (exercise.cardioDetails?.requiresGps == true && CardioGpsTracker.hasLocationPermission(appContext)) {
            startCardioGps(exercise.id, setIndex)
        } else {
            startCardioTimer(exercise.id, exercise.cardioDetails?.effectiveDurationSeconds() ?: 1, setIndex)
        }
        return _uiState.value.cardioTimerState?.let {
            isTimerForCardioSet(it, exercise.id, setIndex, exercise.sets.getOrNull(setIndex)?.id) &&
                it.status == CardioExecutionStatus.RUNNING
        } == true
    }

    suspend fun finishCardioFromVoice(): Boolean {
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.isCardio }
            ?: return false
        val setIndex = state.currentSetIdx
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if (!isCurrentCardioPageAction(exercise.id, setIndex)) return false
        val details = exercise.cardioDetails ?: return false
        val timer = (liveCardioTimer() ?: state.cardioTimerState)?.takeIf { isTimerForCardioSet(it, exercise.id, setIndex, setId) }
        val gpsKey = cardioGpsSessionKey(exercise.id, setIndex)
        val gps = CardioGpsTracker.state.value.takeIf { it.sessionKey == gpsKey }
        val duration = timer?.elapsedSeconds?.takeIf { it > 0 }
            ?: gps?.elapsedActiveSeconds?.toInt()?.takeIf { it > 0 }
            ?: return false
        val distance = gps?.distanceMeters?.div(1_000.0)?.takeIf { it > 0.0 }
            ?: timer?.distanceKm
        val heartRate = timer?.averageHeartRate ?: cardioHealthState.value.heartRateBpm
        return recordCardioSetUsingGps(duration, distance, heartRate, exercise.id, setIndex)
    }

    suspend fun recordCardioSetUsingGps(
        manualDurationSeconds: Int,
        manualDistanceKm: Double?,
        averageHeartRate: Int?,
        expectedExerciseId: String? = null,
        expectedSetIndex: Int? = null,
        expectedSourceRef: com.example.kpkn.data.models.WorkoutSetExecutionRef? = null,
        /** El esfuerzo real que la persona marcó al terminar (iteración 03); nunca el planificado. */
        actualRpe: Double? = null,
    ): Boolean {
        return recordCardioSet(
            manualDurationSeconds,
            manualDistanceKm,
            averageHeartRate,
            expectedExerciseId = expectedExerciseId,
            expectedSetIndex = expectedSetIndex,
            actualRpe = actualRpe,
            expectedSourceRef = expectedSourceRef,
        )
    }

    suspend fun recordCardioSet(
        durationSeconds: Int,
        distanceKm: Double?,
        averageHeartRate: Int?,
        kmSplitPaces: List<Int> = emptyList(),
        expectedExerciseId: String? = null,
        expectedSetIndex: Int? = null,
        actualRpe: Double? = null,
        expectedSourceRef: com.example.kpkn.data.models.WorkoutSetExecutionRef? = null,
    ): Boolean {
        if (!canStartWorkoutRecording(_uiState.value) || durationSeconds <= 0 ||
            distanceKm?.let { !it.isFinite() || it < 0.0 } == true ||
            averageHeartRate?.let { it !in 30..240 } == true || actualRpe?.let { !it.isFinite() || it !in 0.0..10.0 } == true) return false
        val state = _uiState.value
        val exercise = visibleExercises(state).getOrNull(state.currentExerciseIdx)
            ?.takeIf { it.isCardio && (expectedExerciseId == null || it.id == expectedExerciseId) }
            ?: return false
        val setIndex = expectedSetIndex ?: state.currentSetIdx
        if (expectedSourceRef?.let { it != executionRef(state, exercise, setIndex, null) } == true) return false
        val setId = exercise.sets.getOrNull(setIndex)?.id
        if (!isCurrentCardioPageAction(exercise.id, setIndex)) return false
        val activeTimer = liveCardioTimer() ?: state.cardioTimerState
        if (activeTimer != null && !cardioTimerAllowsTarget(activeTimer, exercise.id, setIndex, setId)) return false
        val details = exercise.cardioDetails ?: return false
        val key = WorkoutStepRules.cardioCompletionKey(exercise.id, setIndex)
        if (!recordingGate.tryStart(key)) return false
        updateUiState { it.copy(recordingSetKey = key) }
        var committed = false
        try {
        val liveTimer = liveCardioTimer()
        cardioTimerJob?.cancel()
        cardioTimerJob = null
        cardioInfoTickerJob?.cancel()
        cardioInfoTickerJob = null
        cardioHealthProvider.stop()
        if (liveTimer?.status == CardioExecutionStatus.RUNNING) {
            val paused = CardioTimerEngine.pause(liveTimer, System.currentTimeMillis())
            updateUiState { it.copy(cardioTimerState = paused) }
            publishCardioTick(paused)
        }
        val gpsKey = cardioGpsSessionKey(exercise.id, setIndex)
        // The record owns the gate before stopping providers; cancellation now waits for this commit.
        val hadActiveGpsSession = exercise.cardioDetails?.requiresGps == true &&
            CardioGpsTracker.state.value.sessionKey == gpsKey
        val gpsSnapshot = if (hadActiveGpsSession) CardioGpsTracker.stop(gpsKey) else null
        if (hadActiveGpsSession || gpsSnapshot != null) CardioGpsForegroundService.stop(appContext, gpsKey)
        val durationSeconds = gpsSnapshot?.elapsedActiveSeconds?.toInt()?.takeIf { it > 0 } ?: durationSeconds
        val distanceKm = gpsSnapshot?.distanceMeters?.div(1_000.0)?.takeIf { it > 0.0 } ?: distanceKm
        val kmSplitPaces = gpsSnapshot?.let { com.example.kpkn.domain.cardio.CardioGpsEngine.kmSplitPaces(it.points) }
            ?: kmSplitPaces.ifEmpty { state.completedSets[key]?.kmSplitPaces.orEmpty() }
        val calories = currentBodyWeight()?.takeIf { it > 0 }?.let { weight ->
            com.example.kpkn.domain.calculations.CardioCalorieEngine.estimate(
                com.example.kpkn.domain.calculations.CardioCalorieInput(
                details = details,
                weightKg = weight,
                durationSeconds = durationSeconds,
                averageHeartRate = averageHeartRate,
                ),
            )
        }
        val completed = CompletedSet(
            id = state.completedSets[key]?.id ?: java.util.UUID.randomUUID().toString(),
            recordedAtMs = if (key in state.completedSets) state.completedSets[key]?.recordedAtMs else System.currentTimeMillis(),
            sourceRef = state.completedSets[key]?.sourceRef ?: executionRef(state, exercise, setIndex, null),
            timeSeconds = durationSeconds,
            distanceKm = distanceKm,
            avgHeartRate = averageHeartRate,
            calories = calories,
            rpe = actualRpe,
            kmSplitPaces = kmSplitPaces,
            gpsTrack = gpsSnapshot ?: state.completedSets[key]?.gpsTrack,
        )
        val alreadyCompleted = state.completedSets.containsKey(key)
        val applyRecorded: (WorkoutUiState) -> WorkoutUiState = {
            it.copy(
                completedSets = it.completedSets + (key to completed),
                cardioTimerState = it.cardioTimerState
                    ?.takeIf { timer -> isTimerForCardioSet(timer, exercise.id, setIndex, setId) }
                    ?.let { timer -> timer.copy(
                        totalSeconds = timer.totalSeconds.coerceAtLeast(durationSeconds),
                        remainingSeconds = 0,
                        elapsedSeconds = durationSeconds.coerceAtLeast(0),
                        status = CardioExecutionStatus.RECORDED,
                        updatedAtMs = System.currentTimeMillis(),
                        distanceKm = distanceKm,
                        averageHeartRate = averageHeartRate,
                    ) },
            )
        }
        val result = persistence.persistAndAwait(applyRecorded(stateWithLiveTimers())) {
            updateUiState(applyRecorded)
        }
        if (!result.succeeded) {
            showWorkoutToast("No se pudo guardar el cardio. Tus datos y ruta se conservan; reintenta.")
            return false
        }
        committed = true
        if (result is WorkoutPersistResult.UiPublicationFailed) updateUiState(applyRecorded)
        CardioGpsTracker.clearSession(gpsKey)
        if (!alreadyCompleted) {
            dispatchCardioCue(details, CardioCueRules.sessionFinishCue(details))
            stepNavigator.nextSet()
        }
        return true
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Throwable) {
            if (committed) {
                if (!_uiState.value.isCancellingWorkout && !_uiState.value.wasCancelled) {
                    try { loadSession() } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                    catch (_: Exception) { /* Room already committed; reopening can recover the screen. */ }
                }
                showWorkoutToast("El cardio quedó guardado; se ha recuperado la sesión.")
                return true
            }
            showWorkoutToast("No se pudo guardar el cardio. Tus datos y ruta se conservan; reintenta.")
            return false
        } finally {
            recordingGate.finish(key)
            updateUiState { if (it.recordingSetKey == key) it.copy(recordingSetKey = null) else it }
        }
    }

    fun resolvePendingRestSuggestion(useAdaptive: Boolean) {
        val pending = _uiState.value.pendingRestSuggestion ?: return
        restOrchestrator.applySuggestion(
            suggestedSeconds = if (useAdaptive) pending.adaptiveSeconds else pending.plannedSeconds,
            lastSet = pending.lastSet,
            advancedFeedback = pending.advancedFeedback,
        )
    }

    // Voice undo / edit-last-set live in WorkoutVoiceSetMutationController (Room first; see voiceSetMutations).

    fun finishUpToCurrentPoint() {
        stopCardioGpsIfRunning()
        stopRestTimer()
        val state = _uiState.value
        val visible = visibleExercises(state)
        val currentExercise = visible.getOrNull(state.currentExerciseIdx)
        val currentExerciseOmitted = currentExercise
            ?.takeIf { exercise ->
                exercise.sets.indices.any { setIdx ->
                    !isSetDone(state.completedSets, exercise.id, setIdx, exercise.isEffectivelyUnilateral())
                }
            }
            ?.id
        val omittedIds = visible
            .drop((state.currentExerciseIdx + 1).coerceAtLeast(0))
            .map { it.id }
            .toMutableSet()
            .apply {
                currentExerciseOmitted?.let(::add)
            }
            .toSet()
        // El resumen se abre ANTES de omitir lo que queda: su foto de «dónde estaba la persona» (ejercicio, serie y omitidos de antes)
        // es la de la sesión intacta y «Volver», Atrás o tocar fuera la devuelven tal cual. Antes se omitía primero y la foto ya llevaba
        // los omitidos: al cerrar el resumen desde «Terminar hasta acá» desaparecían los ejercicios y, si aún no había hecho el actual,
        // la sesión se quedaba sin ninguno: en negro y sin salida (LV4, 15).
        openFinishSheet()
        updateUiState {
            it.copy(
                skippedExerciseIds = it.skippedExerciseIds + omittedIds,
            )
        }
        val updatedState = _uiState.value
        val newVisible = visibleExercises(updatedState)
        if (updatedState.currentExerciseIdx >= newVisible.size) {
            updateUiState {
                it.copy(currentExerciseIdx = (newVisible.size - 1).coerceAtLeast(0))
            }
        }
        persistOngoingState()
    }

    fun selectExercise(idx: Int) {
        lastRelatorLoadUndo = null
        stepNavigator.selectExercise(idx)
    }

    fun nextSet(
        stopRest: Boolean = true,
        expectedOriginExerciseId: String? = null,
        expandActiveRest: Boolean = false,
    ) {
        lastRelatorLoadUndo = null
        stepNavigator.nextSet(stopRest, expectedOriginExerciseId, expandActiveRest)
    }

    fun selectSupersetGroup(groupId: String) {
        lastRelatorLoadUndo = null
        stepNavigator.selectSupersetGroup(groupId)
    }

    fun selectWorkoutStep(stepKey: String, preserveRestForNextStep: Boolean = false) {
        lastRelatorLoadUndo = null
        stepNavigator.selectWorkoutStep(stepKey, preserveRestForNextStep)
    }

    fun navigateAdjacentWorkingStep(forward: Boolean) {
        lastRelatorLoadUndo = null
        stepNavigator.navigateAdjacentWorkingStep(forward)
    }

    fun navigateAdjacentExerciseGroup(forward: Boolean) {
        lastRelatorLoadUndo = null
        stepNavigator.navigateAdjacentExerciseGroup(forward)
    }

    fun persistLoadModeForSet(exerciseId: String, setIdx: Int, mode: LoadModeV2) {
        val state = _uiState.value
        val activeTagToken = activeLoadTagId(state, exerciseId) ?: state.exerciseTags[exerciseId]
        val ctxKey = workoutSetContextKey(exerciseId, setIdx, activeTagToken)
        val exKey = workoutExerciseContextKey(exerciseId, activeTagToken)
        updateUiState {
            it.copy(
                persistedLoadModeBySet = it.persistedLoadModeBySet + (ctxKey to mode),
                persistedLoadModeByExercise = it.persistedLoadModeByExercise + (exKey to mode),
            )
        }
        persistOngoingState(immediate = false)
    }

    fun selectSupersetRound(roundIdx: Int) {
        lastRelatorLoadUndo = null
        stepNavigator.selectSupersetRound(roundIdx)
    }

    fun selectExerciseInSupersetRound(exerciseId: String) {
        lastRelatorLoadUndo = null
        stepNavigator.selectExerciseInSupersetRound(exerciseId)
    }


    fun recoverFromOrphanPostExerciseSheet() {
        val state = _uiState.value
        if (!state.showPostExerciseSheet) return
        val visible = visibleExercises(state)
        val hasTarget = visible.getOrNull(state.postExerciseTargetIdx) != null
        if (hasTarget || state.postExerciseFeedbackTarget != null) return
        updateUiState {
            it.copy(
                showPostExerciseSheet = false,
                postExerciseTargetIdx = -1,
                postExerciseFeedbackTarget = null,
                pendingPostExerciseIdx = -1,
                pendingPostExerciseId = null,
                pendingPostExerciseTargetStepKey = null,
            )
        }
        persistOngoingState()
    }

    // ─── Rest Timer ───────────────────────────────────────────────────────────

    fun jumpToSet(setIdx: Int) = stepNavigator.jumpToSet(setIdx)


    fun prevSet() = stepNavigator.prevSet()


    fun startRestTimer(
        seconds: Int,
        advanceOnFinish: Boolean = false,
        lastSet: CompletedSet? = null,
        advancedFeedback: SetAdvancedFeedback? = null,
        preserveElapsed: Boolean = false,
        kind: RestTimerKind = RestTimerKind.STANDARD,
    ) {
        if (!canRunWorkoutTimers(_uiState.value)) return
        restOrchestrator.start(seconds, advanceOnFinish, lastSet, advancedFeedback, preserveElapsed, kind)
    }

    fun addRestTime(seconds: Int) = restOrchestrator.addTime(seconds)

    /**
     * ±15 s del descanso de preparación (aproximación o movilidad): el mismo ajuste que [addRestTime], pero sin cambiar la vista. Ajustar
     * el tiempo reinicia el reloj y eso lo expande; desde la tarjeta minimizada se queda minimizado.
     */
    fun addPreparationRestTime(seconds: Int) {
        val wasMinimized = _uiState.value.isRestMinimized
        restOrchestrator.addTime(seconds)
        if (wasMinimized) updateUiState { if (it.isRestTimerRunning) it.copy(isRestMinimized = true) else it }
    }

    fun pauseRestTimer() = restOrchestrator.pause()

    fun resumeRestTimer() = restOrchestrator.resume()

    fun toggleRestPause() = restOrchestrator.togglePause()

    fun stopRestTimer() = restOrchestrator.stop()

    fun startSessionTimer(totalSeconds: Int) {
        if (!canRunWorkoutTimers(_uiState.value)) return
        pacingController.startSessionTimer(totalSeconds)
    }

    fun adjustSessionTimeLimit(minutes: Int) = pacingController.adjustSessionTimeLimit(minutes)

    fun setAbsoluteSessionTimeLimit(totalMinutes: Int, persistToSession: Boolean = false) {
        pacingController.setAbsoluteSessionTimeLimit(totalMinutes)
        if (persistToSession) {
            persistSessionTargetDuration(totalMinutes)
            updateUiState { it.copy(customTargetDurationMinutes = null) }
            persistOngoingState()
        }
    }

    fun clearSessionTimeLimit(persistToSession: Boolean = false) {
        pacingController.clearSessionTimeLimit(persistToSession)
        if (persistToSession) {
            persistSessionTargetDuration(null)
        }
    }

    fun setPacingAlertMode(mode: PacingAlertMode) {
        pacingController.setPacingAlertMode(mode)
        val generation = pacingPreferenceGeneration.incrementAndGet()
        repository.ongoingPersistenceScope.launch(Dispatchers.IO) {
            pacingPreferenceWrites.withLock {
                if (generation != pacingPreferenceGeneration.get()) return@withLock
                appContext.getSharedPreferences("workout_prefs", Context.MODE_PRIVATE)
                    .edit().putString("pacing_alert_mode", mode.toStored()).apply()
            }
        }
    }

    private var exerciseNotePersistJob: Job? = null

    fun setExerciseNote(exerciseId: String, note: String, flush: Boolean = false) {
        val trimmed = note.trim()
        updateUiState {
            it.copy(
                exerciseNotes = if (trimmed.isBlank()) {
                    it.exerciseNotes - exerciseId
                } else {
                    it.exerciseNotes + (exerciseId to trimmed)
                },
            )
        }
        exerciseNotePersistJob?.cancel()
        if (flush) {
            persistOngoingState()
            return
        }
        exerciseNotePersistJob = viewModelScope.launch {
            delay(450L)
            persistOngoingState()
        }
    }

    /** Forces any pending note debounce to disk (e.g. before finish / leave). */
    fun flushExerciseNotes() {
        exerciseNotePersistJob?.cancel()
        exerciseNotePersistJob = null
        persistOngoingState()
    }

    fun considerSessionMilestoneForSet(exercise: Exercise, weight: Double, reps: Int) {
        if (weight <= 0 || reps <= 0) return
        val state = _uiState.value
        val recorded = state.setJustLoggedKey?.let { key ->
            state.completedSets[key]?.takeIf {
                (key.startsWith("${exercise.id}_") || key == exercise.id) &&
                    it.reps == reps &&
                    (it.weight == weight ||
                        com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(it) == weight ||
                        com.example.kpkn.domain.workout.CompletedSetLoadSemantics.assistanceKg(it) == weight)
            }
        }
        val activeLoadMode = effectiveLoadModeForExercise(exercise, state.currentSetIdx)
        if (recorded != null) {
            if (!com.example.kpkn.domain.workout.CompletedSetLoadSemantics.supportsEstimatedOneRm(recorded)) return
        } else if (activeLoadMode != LoadModeV2.LOAD) {
            return
        }
        val e1rm = recorded?.let { StrengthModel.estimate1RM(it) } ?: StrengthModel.estimate1RM(weight, reps)
        if (!e1rm.isFinite() || e1rm <= 0.0) return
        val historyBest = getExerciseHistory(exercise, limit = 20)
            .mapNotNull { it.e1rm }
            .maxOrNull() ?: 0.0
        val sessionWorkingE1rms = state.completedSets
            .filterKeys { key ->
                (key.startsWith("${exercise.id}_") || key == exercise.id) &&
                    !key.contains("_warmup_") &&
                    !key.contains("_mobility_")
            }
            .values
            .filter {
                !it.isWarmup &&
                    !it.skipped &&
                    com.example.kpkn.domain.workout.CompletedSetLoadSemantics.supportsEstimatedOneRm(it) &&
                    (com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(it) ?: 0.0) > 0.0 &&
                    it.reps > 0
            }
            .map { StrengthModel.estimate1RM(it) }
            .filter { it.isFinite() && it > 0.0 }
            .sortedDescending()
        // Current set is already in completedSets; previous best excludes the top match of this e1rm once.
        val sessionBestPrevious = when {
            sessionWorkingE1rms.isEmpty() -> 0.0
            sessionWorkingE1rms.first() <= e1rm + 0.05 && sessionWorkingE1rms.first() >= e1rm - 0.05 ->
                sessionWorkingE1rms.drop(1).firstOrNull() ?: 0.0
            else -> sessionWorkingE1rms.first()
        }
        val milestoneBest = state.sessionMilestones
            .filter { it.exerciseId == exercise.id && it.kind == "pr_e1rm" }
            .maxOfOrNull { it.value } ?: 0.0
        if (!shouldRecordPrE1rmMilestone(e1rm, historyBest, maxOf(sessionBestPrevious, milestoneBest))) {
            considerStarGoalMilestone(exercise, e1rm, weight, reps)
            return
        }
        val milestone = SessionMilestone(
            id = java.util.UUID.randomUUID().toString(),
            exerciseId = exercise.id,
            exerciseName = displayWorkoutExerciseName(exercise),
            kind = "pr_e1rm",
            label = "Nuevo PR e1RM",
            value = e1rm,
            detail = "${weight.toTrimmedNumberString()} kg × $reps → ${e1rm.toTrimmedNumberString()} kg",
            createdAtIso = java.time.Instant.now().toString(),
        )
        updateUiState { current ->
            val withoutOlderSame = current.sessionMilestones.filterNot { m ->
                m.exerciseId == exercise.id && m.kind == "pr_e1rm" && m.value < e1rm
            }
            current.copy(sessionMilestones = withoutOlderSame + milestone)
        }
        considerStarGoalMilestone(exercise, e1rm, weight, reps)
        persistOngoingState()
    }

    // Star RM progress is tag-agnostic: any tag of this starred exercise can hit the goal.
    private fun considerStarGoalMilestone(
        exercise: Exercise,
        e1rm: Double,
        weight: Double,
        reps: Int,
    ) {
        val goal = exercise.goal1RM?.takeIf { it > 0.0 } ?: return
        if (!exercise.isStarTarget) return
        if (e1rm + 0.05 < goal) return
        val already = _uiState.value.sessionMilestones.any {
            it.exerciseId == exercise.id && it.kind == "star_goal_reached"
        }
        if (already) return
        val milestone = SessionMilestone(
            id = java.util.UUID.randomUUID().toString(),
            exerciseId = exercise.id,
            exerciseName = displayWorkoutExerciseName(exercise),
            kind = "star_goal_reached",
            label = "Meta estrella alcanzada",
            value = e1rm,
            detail = "${weight.toTrimmedNumberString()} kg × $reps → ${e1rm.toTrimmedNumberString()} kg (meta ${goal.toTrimmedNumberString()} kg)",
            createdAtIso = java.time.Instant.now().toString(),
        )
        updateUiState { it.copy(sessionMilestones = it.sessionMilestones + milestone) }
        persistOngoingState()
    }

    private var sessionNotePersistJob: Job? = null

    fun setRecordedSport(sportId: String?) {
        require(sportId == null || com.example.kpkn.domain.multisport.SportId.entries.any { it.name == sportId })
        updateUiState { it.copy(recordedSportId = sportId) }
        persistOngoingState()
    }

    /** Estado de llegada del día: observación de bienestar, nunca un cambio de cargas. */
    fun dismissAutomaticReadiness() {
        if (!_uiState.value.automaticReadinessPending) return
        updateUiState { it.copy(automaticReadinessPending = false) }
        persistOngoingState()
    }

    fun loadReadiness() {
        viewModelScope.launch {
            try {
                val today = java.time.LocalDate.now().toString()
                val original = com.example.kpkn.data.repository.TrainingObservationRepository
                    .getInstance(appContext).getWellbeingLogs().firstOrNull { it.date == today }
                updateUiState { it.copy(todayWellbeing = original) }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
              catch (_: Exception) { /* Preserve the current original on transient failure. */ }
        }
    }

    fun recordReadiness(log: com.example.kpkn.data.models.DailyWellbeingLog,
                        onSaved: () -> Unit, onError: () -> Unit) {
        viewModelScope.launch {
            try {
                val observations = com.example.kpkn.data.repository.TrainingObservationRepository.getInstance(appContext)
                observations.upsertWellbeing(log)
                val saved = observations.getWellbeingLogs().firstOrNull { it.date == log.date } ?: log
                updateUiState { it.copy(todayWellbeing = saved) }
                onSaved()
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
              catch (_: Exception) { onError() }
        }
    }

    fun setSessionNotes(note: String, flush: Boolean = false) {
        updateUiState { it.copy(sessionNotes = note) }
        sessionNotePersistJob?.cancel()
        if (flush) {
            sessionNotePersistJob = viewModelScope.launch { persistSessionNotesSnapshot() }
            return
        }
        sessionNotePersistJob = viewModelScope.launch {
            delay(450)
            persistSessionNotesSnapshot()
        }
    }

    private suspend fun persistSessionNotesSnapshot() {
        // Await the write so a quick close or navigation cannot leave the draft only in UI state.
        val state = _uiState.value
        persistOngoingStateAndAwait(state)
    }

    fun saveSessionNote(text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        val note = com.example.kpkn.data.models.SessionSavedNote(
            id = java.util.UUID.randomUUID().toString(),
            text = trimmed,
            createdAtIso = java.time.Instant.now().toString(),
        )
        updateUiState {
            it.copy(
                sessionSavedNotes = it.sessionSavedNotes + note,
                sessionNotes = trimmed,
            )
        }
        persistOngoingState()
    }

    fun addSessionChecklistItem(text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        val item = SessionChecklistItem(
            id = java.util.UUID.randomUUID().toString(),
            text = trimmed,
            done = false,
        )
        updateUiState { it.copy(sessionChecklist = it.sessionChecklist + item) }
        persistOngoingState()
    }

    fun toggleSessionChecklistItem(id: String) {
        updateUiState { state ->
            state.copy(
                sessionChecklist = state.sessionChecklist.map { item ->
                    if (item.id == id) item.copy(done = !item.done) else item
                },
            )
        }
        persistOngoingState()
    }

    fun removeSessionChecklistItem(id: String) {
        updateUiState { it.copy(sessionChecklist = it.sessionChecklist.filterNot { item -> item.id == id }) }
        persistOngoingState()
    }

    fun addSessionPhoto(sourceUri: android.net.Uri) {
        mediaCapture.ensureLegacyImport()
        mediaCapture.ingestUri(sourceUri, WorkoutMediaCaptureRequest())
    }

    fun removeSessionPhoto(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val match = mediaCapture.sessionMedia.value.firstOrNull { it.filePath == path }
            if (match != null) {
                mediaCapture.delete(match.id)
            } else {
                runCatching { java.io.File(path).delete() }
            }
            updateUiState { it.copy(sessionPhotos = it.sessionPhotos.filterNot { photo -> photo == path }) }
            persistOngoingState()
        }
    }

    fun removeSessionMedia(id: String) {
        mediaCapture.delete(id)
    }

    fun syncLegacySessionPhotosIntoMedia() {
        mediaCapture.ingestLegacyPaths(_uiState.value.sessionPhotos)
    }

    fun retryPendingMediaCaptures() {
        mediaCapture.retryPendingCaptures()
    }

    private fun persistSessionTargetDuration(totalMinutes: Int?) {
        if (!canMutateLivePlan()) return
        val state = _uiState.value
        val session = state.session ?: return
        val updatedSession = withModeSession(session, state.activeMode) { active ->
            active.copy(targetDurationMinutes = totalMinutes)
        }
        commitLiveMutation(state, state.copy(session = updatedSession, targetDurationMinutes = totalMinutes)) {
            if (state.programId.isNotBlank() && state.weekId.isNotBlank()) {
                viewModelScope.launch { structuralPersistence.persistSessionTargetDuration(totalMinutes) }
            }
        }
    }

    fun dismissCancellationError() { updateUiState { it.copy(cancellationError = null) } }

    fun retryStartWorkout() {
        if (_uiState.value.session == null) {
            viewModelScope.launch { repository.isReady.first { it }; loadSession() }
        } else startCurrentWorkout(replaceExisting = false)
    }

    fun cancelWorkout() = discardWorkout()

    /** Discard is acknowledged by Room before any terminal state or navigation. */
    private fun discardWorkout(onDeleted: (() -> Unit)? = null) {
        val state = _uiState.value
        if (state.isCancellingWorkout || state.wasCancelled || state.isFinishingWorkout) return
        updateUiState { it.copy(isCancellingWorkout = true, cancellationError = null) }
        stopRuntimeForDiscard()
        viewModelScope.launch {
            var deleteCommitted = false
            try {
                check(awaitWorkoutStartupIdle(uiState)) { "El inicio aún está terminando." }
                check(recordingGate.awaitIdle()) { "El registro aún está terminando." }
                val settled = _uiState.value
                val expected = settled.session?.let {
                    OngoingWorkoutState(programId = programId, session = it, startTime = settled.startTimeMs)
                }
                val gpsKey = CardioGpsTracker.state.value.sessionKey?.takeIf {
                    it.startsWith("$programId::$sessionId::${settled.startTimeMs}::")
                }
                // A recorder that was already committing may have scheduled effects;
                // stop them again after the gate drains and before Room acknowledges discard.
                stopRuntimeForDiscard()
                withContext(kotlinx.coroutines.NonCancellable) {
                    repository.clearOngoingWorkoutAndFlush(expected)
                    deleteCommitted = true
                    // A confirmed delete is terminal even when lifecycle or an
                    // ancillary callback interrupts the remaining cleanup.
                    updateUiState { it.copy(isCancellingWorkout = false, wasCancelled = true, cancellationError = null) }
                    if (gpsKey != null) CardioGpsTracker.clearSession(gpsKey)
                    ActiveWorkoutHolder.clear(this@WorkoutViewModel)
                    KpknDiagnosticLogger.event(
                        namespace = "workout", name = "session_abandoned",
                        fields = mapOf("programId" to programId, "workoutSessionId" to sessionId, "reason" to "cancelled"),
                        sessionId = sessionId,
                    )
                    KpknDiagnosticLogger.endLiveSession(sessionId)
                    onDeleted?.invoke()
                }
            } catch (error: kotlinx.coroutines.CancellationException) { throw error }
            catch (error: Throwable) {
                if (deleteCommitted) {
                    ActiveWorkoutHolder.clear(this@WorkoutViewModel)
                    KpknDiagnosticLogger.event(
                        namespace = "workout", name = "cancel_post_commit_failed",
                        fields = mapOf("exceptionType" to error.javaClass.name), sessionId = sessionId,
                    )
                    return@launch
                }
                val message = "No se pudo descartar el entreno. Tus datos se conservan; reintenta."
                updateUiState { it.copy(isCancellingWorkout = false, cancellationError = message) }
                showWorkoutToast(message)
            }
        }
    }

    private fun stopRuntimeForDiscard() {
        if (::voiceCommandHandler.isInitialized) voiceCommandHandler.disableVoice()
        cardioTimerJob?.cancel()
        cardioTimerJob = null
        cardioInfoTickerJob?.cancel()
        cardioInfoTickerJob = null
        mobilityTotalTimerJob?.cancel()
        mobilityTotalTimerJob = null
        cardioHealthProvider.stop()
        stopCardioGpsIfRunning()
        pacingController.cancelSessionTimer()
        restTimer.abortHard(cancelFinished = true)
        mediaCapture.stopIfRecording()
        updateUiState { current ->
            current.copy(
                restTimerTotal = 0,
                isRestTimerRunning = false,
                isRestMinimized = false,
                restModalState = null,
                voiceTimedSet = current.voiceTimedSet?.copy(isRunning = false),
                mobilityTotalTimerState = current.mobilityTotalTimerState?.copy(
                    isRunning = false,
                    remainingSeconds = _mobilityTimerRemaining.value.coerceAtLeast(0),
                    updatedAtMs = System.currentTimeMillis(),
                    endsAtMs = 0L,
                ),
                cardioTimerState = current.cardioTimerState?.copy(
                    status = CardioExecutionStatus.PAUSED,
                    elapsedSeconds = _cardioTimerElapsed.value,
                    remainingSeconds = _cardioTimerRemaining.value,
                ),
            )
        }
    }

    fun abandonWorkoutWithoutSaving(onClearedUi: () -> Unit) = discardWorkout(onClearedUi)


    fun handleTimerAction(action: TimerAction, expectedTimerId: String) {
        if (!repository.ownsOngoingWorkoutWriter(ongoingWriterToken) ||
            restTimer.activeRestTimerId != expectedTimerId || !_uiState.value.isRestTimerRunning
        ) return
        when (action) {
            is TimerAction.SkipTimer -> stopRestTimer()
            is TimerAction.AddTime -> addRestTime(15)
            is TimerAction.SubtractTime -> {
                val remaining = restTimer.remaining.value
                if (remaining > 15) {
                    addRestTime(-15)
                } else {
                    stopRestTimer()
                }
            }
        }
    }

    fun clearContinuityTransitionTarget() {
        updateUiState { state ->
            if (state.continuityTransitionTarget == null) state
            else state.copy(continuityTransitionTarget = null)
        }
    }

    fun dismissContinuityFeedbackPrompt() {
        updateUiState { it.copy(continuityFeedbackExerciseId = null) }
    }

    // ─── Post-exercise sheet ──────────────────────────────────────────────────

    fun requestPostExerciseFeedback(exerciseIdx: Int) {
        voiceController.resetFeedbackPromptFlags()
        feedbackController.requestPostExerciseFeedback(exerciseIdx)
        if (voiceController.isEnabled()) {
            voiceController.announceFeedbackSheetPrompt(isFinal = false)
        }
    }

    fun savePostExerciseFeedback(feedback: PostExerciseFeedback) {
        feedbackController.savePostExerciseFeedback(feedback)
        feedbackDrafts.clear()
        voiceController.completeVoiceFeedbackPrompt()
    }

    fun savePostExerciseFeedbacks(feedbacks: List<PostExerciseFeedback>) {
        feedbackController.savePostExerciseFeedbacks(feedbacks)
        feedbackDrafts.clear()
        voiceController.completeVoiceFeedbackPrompt()
    }

    // ─── Feedback tras el ejercicio: borrador compartido y motor de molestias (LV6, B1–B3) ─────────────────

    private val feedbackDrafts = PostExerciseFeedbackDraftHolder()

    /** El borrador del feedback de [exercises]: el MISMO para la pantalla completa y la tarjeta del descanso (lo elegido no se pierde al minimizar). */
    internal fun feedbackDraftFor(
        exercises: List<Exercise>,
        saved: Map<String, PostExerciseFeedback>,
    ): PostExerciseFeedbackDraft = feedbackDrafts.draftFor(exercises, saved)

    /** Lo que el motor de molestias dice para el feedback: se calcula fuera del hilo principal y se guarda por ejercicio. */
    internal val feedbackInsightSource: FeedbackInsightSource by lazy {
        FeedbackInsightSource(
            inputs = ::feedbackEngineInputs,
            lastSessionDiscomfortIds = { _uiState.value.previousSessionDiscomforts },
            dispatcher = Dispatchers.Default,
        )
    }

    /** Las entradas del motor para una petición: la sesión en curso y las últimas semanas de entrenos. Corre fuera del hilo principal. */
    private fun feedbackEngineInputs(request: FeedbackInsightsRequest): Pair<DiscomfortSession, DiscomfortHistory> {
        val state = _uiState.value
        val savedTechnique = state.postExerciseFeedbackByExerciseId.mapValues { it.value.technicalQuality }
        val session = FeedbackDiscomfortInputs.session(
            exercises = visibleExercises(state),
            completedSets = state.completedSets,
            technicalByExerciseId = savedTechnique + request.technicalBuckets,
            focusExerciseIds = request.exerciseIds,
            infoOf = { exercise ->
                com.example.kpkn.data.exercises.resolveCatalogExerciseInfo(
                    catalogConfigurationId = exercise.catalogConfigurationId,
                    exerciseDbId = exercise.exerciseDbId,
                    exerciseId = exercise.exerciseId,
                    exerciseName = exercise.name,
                )
            },
            nameOf = ::displayWorkoutExerciseName,
        )
        val nowMs = System.currentTimeMillis()
        val cutoffMs = nowMs - FEEDBACK_HISTORY_DAYS * 24L * 60L * 60L * 1000L
        val logs = repository.history.value.filter { com.example.kpkn.domain.time.TrainingDates.logDateMs(it) >= cutoffMs }
        val history = DiscomfortHistory(
            logs = logs,
            now = java.time.Instant.ofEpochMilli(nowMs),
            exerciseCatalog = com.example.kpkn.data.exercises.exerciseCatalogSnapshot(),
        )
        return session to history
    }

    fun dismissExecutionErrorDiscomfortSheet(discomfortIds: List<String>) =
        feedbackController.dismissExecutionErrorDiscomfortSheet(discomfortIds)

    /** «Ahora no»: el descanso sigue y el borrador se conserva para cuando vuelva el formulario. */
    fun deferPostExerciseSheet() {
        feedbackController.deferPostExerciseSheet()
    }

    fun dismissPostExerciseSheet() {
        feedbackController.dismissPostExerciseSheet()
        feedbackDrafts.clear()
        voiceController.completeVoiceFeedbackPrompt()
    }

    // ─── Tags / Setup ─────────────────────────────────────────────────────────

    private fun syncActiveProfileTag(exerciseId: String, tag: String?) {
        val currentState = _uiState.value
        val exercise = visibleExercises(currentState).firstOrNull { it.id == exerciseId } ?: return
        val exerciseKey = canonicalExerciseKey(exercise)
        val existingId = currentState.activeContextProfileByExerciseId[exerciseId]
        val existingProfile = existingId?.let(currentState.contextProfilesV3::get)
        if (tag == null) {
            val untaggedProfile = currentState.contextProfilesV3.values
                .filter { it.exerciseKey == exerciseKey && it.tagId == null }
                .maxByOrNull { it.usageCount }
            updateUiState {
                it.copy(
                    activeContextProfileByExerciseId = if (untaggedProfile != null) {
                        it.activeContextProfileByExerciseId + (exerciseId to untaggedProfile.id)
                    } else {
                        it.activeContextProfileByExerciseId - exerciseId
                    },
                )
            }
            return
        }
        val now = java.time.Instant.now().toString()
        val reusableForSameTag = existingProfile?.takeIf {
            it.tagId == tag || (it.tagId == null && !it.id.contains("|"))
        }
        val matchingForTag = reusableForSameTag ?: currentState.contextProfilesV3.values
            .filter { it.exerciseKey == exerciseKey && it.tagId == tag }
            .maxByOrNull { it.usageCount }
        val updatedProfile = if (matchingForTag != null) {
            matchingForTag.copy(
                tagId = tag,
                lastUsedAtIso = now,
                usageCount = matchingForTag.usageCount + 1,
            )
        } else {
            defaultContextProfileForExercise(exercise).copy(
                id = "$exerciseKey|${UUID.randomUUID()}",
                tagId = tag,
                createdAtIso = now,
                lastUsedAtIso = now,
                usageCount = 1,
            )
        }
        repository.upsertContextProfile(updatedProfile)
        updateUiState {
            it.copy(
                contextProfilesV3 = it.contextProfilesV3 + (updatedProfile.id to updatedProfile),
                activeContextProfileByExerciseId = it.activeContextProfileByExerciseId + (exerciseId to updatedProfile.id),
            )
        }
    }

    fun setExerciseTag(exerciseId: String, tag: String) {
        val previousTagId = activeLoadTagId(_uiState.value, exerciseId)
        val requestedTag = tag.trim()
        if (requestedTag.isBlank()) {
            clearExerciseTag(exerciseId)
            return
        }
        val existingTags = tagsForExercise(exerciseId)
        val normalizedRequestedTag = normalizeVoiceTagName(requestedTag)
        val match = existingTags.firstOrNull { candidate ->
            normalizeVoiceTagName(candidate.name) == normalizedRequestedTag ||
                normalizeVoiceTagName(
                    workoutTagDisplayTitle(candidate.name, profileForTag(exerciseId, candidate.id)?.machineBrand),
                ) == normalizedRequestedTag
        }
        val selectedTagName: String
        val selectedTagId: String?
        if (match != null) {
            if (match.id !in _uiState.value.activeTagsByExercise[exerciseId].orEmpty()) {
                toggleMainTagActive(exerciseId, match.id)
            }
            selectedTagName = match.name
            selectedTagId = match.id
        } else {
            // createTag ya deja la etiqueta activa. Un segundo toggle la apagaba.
            val created = when (val result = createTag(exerciseId, requestedTag)) {
                is CreateTagResult.Created -> {
                    if (result.untaggedSessionCount > 0) {
                        adoptUntaggedHistory(exerciseId, result.tag.id)
                    }
                    result.tag
                }
                is CreateTagResult.Duplicate -> tagsForExercise(exerciseId)
                    .firstOrNull { WorkoutTagResolver.namesMatch(it.name, result.existingName) }
                    ?: WorkoutTag(name = requestedTag)
                CreateTagResult.InvalidName -> WorkoutTag(name = requestedTag)
            }
            selectedTagName = created.name.takeIf { it.isNotBlank() } ?: requestedTag
            selectedTagId = created.id.takeIf { it.isNotBlank() }
        }
        // Legacy compat: also set exerciseTags
        updateUiState { it.copy(exerciseTags = it.exerciseTags + (exerciseId to selectedTagName)) }
        val currentState = _uiState.value
        val exerciseKey = visibleExercises(currentState).firstOrNull { it.id == exerciseId }?.let { canonicalExerciseKey(it) }
        val bestProfile = exerciseKey?.let { key ->
            currentState.contextProfilesV3.values
                .filter {
                    it.exerciseKey == key &&
                        (it.tagId == selectedTagId ||
                            it.tagId == selectedTagName ||
                            it.setupLabel == selectedTagName)
                }
                .maxByOrNull { it.usageCount }
        }
        if (bestProfile != null) {
            setActiveContextProfile(exerciseId, bestProfile.id)
        } else {
            syncActiveProfileTag(exerciseId, selectedTagId ?: selectedTagName)
        }
        val nextTagId = activeLoadTagId(_uiState.value, exerciseId)
        if (previousTagId != nextTagId) switchSetDraftTagContext(exerciseId, previousTagId, nextTagId)
        refreshLoadSuggestions(onlyExerciseId = exerciseId)
        persistOngoingState()
    }

    private fun normalizeVoiceTagName(value: String): String =
        java.text.Normalizer.normalize(value.trim().lowercase(), java.text.Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")

    fun clearExerciseTag(exerciseId: String) {
        val previousTagId = activeLoadTagId(_uiState.value, exerciseId)
        clearAllTags(exerciseId)
        syncActiveProfileTag(exerciseId, null)
        val nextTagId = activeLoadTagId(_uiState.value, exerciseId)
        if (previousTagId != nextTagId) switchSetDraftTagContext(exerciseId, previousTagId, nextTagId)
        refreshLoadSuggestions(onlyExerciseId = exerciseId)
        persistOngoingState()
    }

    // ─── History sheet ────────────────────────────────────────────────────────

    fun showHistoryFor(exerciseDbId: String) {
        updateUiState { it.copy(showHistorySheet = true, historySheetExerciseDbId = exerciseDbId) }
    }

    fun showHistoryForExercise(exercise: Exercise) {
        val key = exercise.exerciseDbId
            ?: exercise.exerciseId
            ?: exercise.canonicalExerciseId
            ?: identityKeysForExercise(exercise).firstOrNull()
            ?: return
        showHistoryFor(key)
    }

    fun hideHistorySheet() {
        updateUiState { it.copy(showHistorySheet = false, historySheetExerciseDbId = null) }
    }

    // ─── Finish ───────────────────────────────────────────────────────────────

    fun showFinish() {
        openFinishSheet()
    }
    fun hideFinish() {
        if (_uiState.value.finishSessionSaved) {
            completePostSaveFinish()
            return
        }
        if (!canMutateLivePlan()) return
        abortRestTimerHard()
        updateUiState { state ->
            val snapshot = state.finishResumeSnapshot
            // Lo omitido es lo de ANTES del resumen (LV4, 15): la lista visible y el índice del cursor se calculan sobre ella, no sobre lo
            // que el propio resumen omitió («Terminar hasta acá»). Una sesión sin un solo ejercicio a la vista no tiene nada que enseñar ni
            // por dónde salir: si todo estaba omitido, vuelve todo.
            val allExerciseIds = state.session
                ?.let { sessionForActiveMode(it, state.activeMode).allExercises().map { exercise -> exercise.id } }
                .orEmpty()
            val restoredSkipped = (snapshot?.skippedExerciseIds ?: state.skippedExerciseIds).let { skipped ->
                if (allExerciseIds.isNotEmpty() && allExerciseIds.all { it in skipped }) emptySet() else skipped
            }
            val restoredState = state.copy(skippedExerciseIds = restoredSkipped)
            val visible = visibleExercises(restoredState)
            val canonicalSteps = workoutStepPositions(restoredState)
            val snapshotStep = snapshot?.activeStepKey
                ?.let { key -> canonicalSteps.firstOrNull { it.stepKey == key } }
            val fallbackStep = snapshot?.lastRenderableStepKey
                ?.let { key -> canonicalSteps.firstOrNull { it.stepKey == key } }
            val snapshotExercise = snapshot?.exerciseId
                ?.let { id -> visible.firstOrNull { it.id == id } }
            val snapshotSetStillExists = snapshot?.setId?.let { setId ->
                snapshotExercise?.sets?.any { it.id == setId } == true
            } ?: true
            // A replacement can keep the exercise ID while rebuilding its
            // sets. If the stable set ID disappeared, the old step key is no
            // longer a valid resume anchor; use the last completed canonical
            // step instead of reopening the replacement at set 0.
            val snapshotWasReplaced = snapshot?.setId != null && !snapshotSetStillExists
            val restoredExercise = if (snapshotWasReplaced) {
                fallbackStep?.let { step -> visible.firstOrNull { it.id == step.exerciseId } }
            } else {
                snapshotExercise
                    ?: snapshotStep?.let { step -> visible.firstOrNull { it.id == step.exerciseId } }
                    ?: fallbackStep?.let { step -> visible.firstOrNull { it.id == step.exerciseId } }
            }
                ?: visible.lastOrNull { it.id !in snapshot?.skippedExerciseIds.orEmpty() }
                ?: visible.lastOrNull()
            val restoredExerciseIdx = restoredExercise?.let { visible.indexOf(it) }
                ?.takeIf { it >= 0 }
                ?: 0
            val effectiveSnapshot = snapshot?.takeUnless { snapshotWasReplaced }
            val restoredSetIdx = effectiveSnapshot?.setId
                ?.let { setId -> restoredExercise?.sets?.indexOfFirst { it.id == setId } }
                ?.takeIf { it >= 0 }
                ?: snapshotStep?.takeUnless { snapshotWasReplaced }?.setIndex
                ?: fallbackStep?.setIndex
                ?: effectiveSnapshot?.currentSetIdx?.takeIf { restoredExercise != null && it in restoredExercise.sets.indices }
                ?: 0
            val restoredStep = snapshotStep?.takeIf { !snapshotWasReplaced && it.exerciseId == restoredExercise?.id }
                ?: fallbackStep?.takeIf { it.exerciseId == restoredExercise?.id }
            val restoredStepKey = restoredStep?.stepKey
                ?: restoredExercise?.let { ex ->
                    canonicalSteps.firstOrNull {
                        it.exerciseId == ex.id &&
                            it.setIndex == restoredSetIdx &&
                            (snapshot?.side == null || it.side == snapshot.side)
                    }?.stepKey
                        ?: "${ex.id}_$restoredSetIdx"
                }
            val restoredEditingState = effectiveSnapshot?.editingState?.takeIf { editing ->
                restoredExercise?.id == editing.exerciseId &&
                    editing.setIdx in restoredExercise.sets.indices &&
                    canonicalSteps.any { step ->
                        step.stepKey == editing.setKey &&
                            step.exerciseId == editing.exerciseId &&
                            step.type == WorkoutStepType.WORKING_SET
                    }
            }

            state.copy(
                showFinishSheet = false,
                // El cierre queda pendiente: la sesión enseña un botón para volver al resumen (LV4, 15).
                finishClosedPending = state.showFinishSheet || snapshot != null,
                currentExerciseIdx = restoredExerciseIdx,
                currentSetIdx = restoredSetIdx,
                activeStepKey = restoredStepKey,
                editingState = restoredEditingState,
                skippedExerciseIds = restoredSkipped,
                finishResumeSnapshot = null,
            )
        }
        persistOngoingState()
    }

    /**
     * «Seguir con ellas» del aviso de series pendientes del resumen final: cierra la hoja
     * (como «Volver») y salta a la primera serie de fuerza/cardio que sigue sin hacerse.
     * No cambia la navegación automática (nextSet / nextIncompleteStepAfter).
     */
    fun continuePendingSeriesFromFinish() {
        val target = stepNavigator.pendingSeriesSteps(_uiState.value).firstOrNull() ?: return
        hideFinish()
        stepNavigator.selectWorkoutStep(target.stepKey)
    }

    fun recoverFinishSheet() {
        // Re-show without recapturing: the original snapshot is the resume anchor.
        if (_uiState.value.finishResumeSnapshot != null) {
            updateUiState { it.copy(showFinishSheet = it.finishResumeSnapshot != null) }
        }
    }

    fun completePostSaveFinish() {
        abortRestTimerHard()
        updateUiState {
            it.copy(
                isComplete = true,
                showFinishSheet = false,
                finishSessionSaved = false,
            )
        }
        val onComplete = deferredOnComplete
        deferredOnComplete = null
        onComplete?.invoke()
    }

    fun finishWorkout(
        notes: String,
        fatigueLevel: Int,
        closingFeedback: SessionClosingFeedback,
        deferCompletionForStory: Boolean = false,
        onComplete: () -> Unit = {},
        onFailure: (Exception) -> Unit = {},
    ) {
        flushExerciseNotes()
        mobilityTotalTimerJob?.cancel()
        mobilityTotalTimerJob = null
        abortRestTimerHard()
        cardioStartCountdownJob?.cancel()
        cardioStartCountdownJob = null
        _cardioStartCountdown.value = null
        cardioTimerJob?.cancel()
        cardioTimerJob = null
        cardioInfoTickerJob?.cancel()
        cardioInfoTickerJob = null
        cardioHealthProvider.stop()
        stopCardioGpsIfRunning()
        finishController.finish(
            notes = notes,
            fatigueLevel = fatigueLevel,
            closingFeedback = closingFeedback,
            deferCompletionForStory = deferCompletionForStory,
            onComplete = {
                val gpsKey = CardioGpsTracker.state.value.sessionKey?.takeIf {
                    it.startsWith("$programId::$sessionId::${_uiState.value.startTimeMs}::")
                }
                if (gpsKey != null) CardioGpsTracker.clearSession(gpsKey)
                KpknDiagnosticLogger.endLiveSession(sessionId)
                onComplete()
            },
            onFailure = onFailure,
        )
    }

    /**
     * Cierre de sesión disparado por voz (P0: save desacoplado de Compose).
     * Construye el [SessionClosingFeedback] con lo dictado (voiceFinal*) y delega en
     * [finishWorkout] en el acto; los guards de WorkoutFinishController.finish
     * (isFinishingWorkout/isComplete) absorben el doble disparo del LaunchedEffect
     * de la sheet, y finalizeWorkout es idempotente por log.id.
     * El TTS «guardado» suena SOLO en onComplete, es decir, después del write real.
     */
    fun finalizeVoiceSession() {
        val state = _uiState.value
        if (state.isFinishingWorkout || state.isComplete) return
        // Sin series no hay nada que guardar; el guard de finish da el feedback.
        if (state.completedSets.isEmpty()) return
        val additionalNote = state.voiceFinalAdditionalDiscomfortNote?.trim()?.takeIf { it.isNotBlank() }
        val closingFeedback = SessionClosingFeedback(
            discomforts = (
                state.voiceFinalDiscomforts.map { discomfortLabel(it) } +
                    listOfNotNull(additionalNote)
                ).distinct(),
            clarityRating = null,
            environmentTags = emptyList(),
            additionalDiscomfortNote = additionalNote,
            stillPresentDiscomfortIds = state.voiceFinalDiscomforts,
        )
        val voiceEnabled = voiceController.isEnabled()
        finishWorkout(
            notes = state.voiceFinalNotes.orEmpty().trim(),
            fatigueLevel = 0,
            closingFeedback = closingFeedback,
            deferCompletionForStory = voiceEnabled,
            onComplete = {
                // TTS post-write: suena recién cuando finalizeWorkout ya persistió el log.
                voiceController.speakSessionSaved()
                if (voiceEnabled) {
                    viewModelScope.launch {
                        kotlinx.coroutines.delay(1_800L)
                        completePostSaveFinish()
                    }
                }
            },
            onFailure = {
                voiceController.speakFeedbackUpdated(
                    "No pude guardar la sesión. Intenta decir «sesión terminada» de nuevo o toca guardar en pantalla."
                )
            },
        )
    }

    /** Guard P0 de sesión vacía: finish abortó sin series; avisa por voz y por UI. */
    private fun handleEmptySessionFinishBlocked() {
        updateUiState {
            it.copy(
                emptyFinishGuardNotice = FINISH_EMPTY_SESSION_GUIDANCE
            )
        }
        if (voiceController.isEnabled()) {
            voiceController.speakFeedbackUpdated(
                "No registré ninguna serie en esta sesión, así que no guardé nada. " +
                    "Registra series o di cancelar sesión para descartarla."
            )
        }
    }

    fun consumeEmptyFinishGuardNotice() {
        updateUiState { it.copy(emptyFinishGuardNotice = null) }
    }

    fun consumeFinishWarning() {
        updateUiState { it.copy(finishWarning = null) }
    }

    fun showWorkoutToast(message: String) {
        updateUiState { it.copy(workoutToastNotice = message) }
    }

    fun consumeWorkoutToastNotice() {
        updateUiState { it.copy(workoutToastNotice = null) }
    }

    fun completeRestIfStuckAtZero() {
        if (_uiState.value.restModalState?.pausedRemainingSeconds != null) return
        restTimer.fireNaturalFinishIfIdleAtZero()
    }

    fun shareWorkoutToStory(
        context: Context,
        sessionName: String,
        completedExercises: List<CompletedExercise>,
        durationMinutes: Int,
        totalVolume: Double,
        totalSets: Int,
        previousTotalSets: Int? = null,
        previousVolume: Double? = null,
        previousDurationMinutes: Int? = null,
        previousBestEstimated1RM: Double? = null,
        currentBestEstimated1RM: Double? = null,
    ) {
        viewModelScope.launch {
            WorkoutShareService.shareToInstagramStory(
                context = context,
                sessionName = sessionName,
                completedExercises = completedExercises,
                durationMinutes = durationMinutes,
                totalVolume = totalVolume,
                totalSets = totalSets,
                previousTotalSets = previousTotalSets,
                previousVolume = previousVolume,
                previousDurationMinutes = previousDurationMinutes,
                previousBestEstimated1RM = previousBestEstimated1RM,
                currentBestEstimated1RM = currentBestEstimated1RM,
            )
        }
    }

    private fun offerLiveVolumeAdvanceAfterSet() {
        finishController.offerLiveVolumeAdvance()
    }

    fun acceptVolumeAdvance() = resolveVolumeAdvance(applyDiscount = true)

    fun dismissVolumeAdvance() = resolveVolumeAdvance(applyDiscount = false)

    private fun resolveVolumeAdvance(applyDiscount: Boolean) {
        val state = _uiState.value
        val owner = ongoingWriterToken
        if (!state.showVolumeAdvanceModal || state.pendingVolumeAdvances.isEmpty() ||
            volumeAdvanceDecisionJob?.isActive == true || !repository.ownsOngoingWorkoutWriter(owner)
        ) return
        val ongoing = repository.ongoingWorkout.value?.takeIf {
            it.programId == state.programId && it.session.id == state.session?.id && it.startTime == state.startTimeMs
        } ?: return
        val decisionKey = "volume-advance:${state.startTimeMs}"
        if (!recordingGate.tryStart(decisionKey)) {
            showWorkoutToast("Espera a que termine el guardado actual.")
            return
        }
        volumeAdvanceDecisionJob = viewModelScope.launch {
            try {
                val discounts = if (applyDiscount) {
                    state.pendingVolumeAdvances.groupBy { it.targetSessionId }.mapValues { (_, advances) ->
                        advances.flatMap { it.discountProposals }.groupBy { it.exerciseId }
                            .mapValues { (_, proposals) -> proposals.sumOf { it.discountSets.toInt().coerceIn(0, 99) } }
                            .filterValues { it > 0 }
                    }
                } else emptyMap()
                check(repository.resolveWorkoutVolumeAdvance(ongoing, owner, discounts))
                val finishAfter = !ongoing.logAlreadyWrittenId.isNullOrBlank()
                if (finishAfter) prepareVoiceDiagnosticExport()
                updateUiState { it.copy(
                    pendingVolumeAdvances = emptyList(),
                    showVolumeAdvanceModal = false,
                    volumeAdvanceHandled = true,
                    isComplete = finishAfter || it.isComplete,
                ) }
                if (finishAfter) {
                    ActiveWorkoutHolder.clear(this@WorkoutViewModel)
                    val onComplete = deferredOnComplete
                    deferredOnComplete = null
                    onComplete?.invoke()
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showWorkoutToast("No se pudo confirmar el adelanto de volumen. Reintenta.")
            } finally {
                recordingGate.finish(decisionKey)
            }
        }
    }

    fun toggleRestMinimized() {
        updateUiState { it.copy(isRestMinimized = !it.isRestMinimized) }
    }

    // ─── Descanso cumplido y forma del reloj (LV6) ────────────────────────────

    /**
     * La forma del reloj de descanso que eligió la persona con las pestañas «Torre · Pista · Espiral»: vale para el resto de la sesión
     * y la ven igual la pantalla completa y la tarjeta. Nula = cada descanso toma la que le toca por su orden. Solo interfaz: no se
     * guarda en el modelo y, si el proceso muere, vuelve a rotar.
     */
    private val _restClockShapeChoice = MutableStateFlow<RestClockShape?>(null)
    val restClockShapeChoice: StateFlow<RestClockShape?> = _restClockShapeChoice.asStateFlow()

    fun chooseRestClockShape(shape: RestClockShape) {
        _restClockShapeChoice.value = shape
    }

    /** La persona cierra la capa de «Descanso cumplido» («Empezar la serie N» o Atrás). No toca alarmas ni servicio. */
    fun dismissRestOverrun() {
        updateUiState { if (it.restOverrun != null) it.copy(restOverrun = null) else it }
    }

    /**
     * «Necesito +30 s»: arranca un descanso nuevo de [seconds] del mismo tipo con la vía de siempre (`startRestTimer`: mismas alarmas,
     * mismo servicio, misma voz). El cursor ya está en la serie que toca, así que el descanso nuevo sale con el mismo ejercicio.
     */
    fun extendRestAfterOverrun(seconds: Int = RestOverrunPolicy.EXTEND_SECONDS) {
        val overrun = _uiState.value.restOverrun ?: return
        updateUiState { it.copy(restOverrun = null, pendingRestSuggestion = null) }
        startRestTimer(seconds = seconds, kind = overrun.kind)
    }

    /** Lo que decide cuándo muere la capa: lo registrado, el cursor y el descanso. Se compara para no mirar todo el estado. */
    private data class RestOverrunWatchKey(
        val overrun: RestOverrun?,
        val exerciseIdx: Int,
        val setIdx: Int,
        val activeStepKey: String?,
        val setJustLoggedKey: String?,
        val completedCount: Int,
        val restRunning: Boolean,
        val closing: Boolean,
    )

    /**
     * Vigila la capa de «Descanso cumplido»: se va al registrar o tocar otra serie, al cambiar de ejercicio, al arrancar otro descanso,
     * al ir al cierre y a los 5 minutos. La regla es [RestOverrunPolicy.shouldDismiss].
     */
    private fun watchRestOverrun() {
        viewModelScope.launch {
            _uiState
                .map { state ->
                    RestOverrunWatchKey(
                        overrun = state.restOverrun,
                        exerciseIdx = state.currentExerciseIdx,
                        setIdx = state.currentSetIdx,
                        activeStepKey = state.activeStepKey,
                        setJustLoggedKey = state.setJustLoggedKey,
                        completedCount = state.completedSets.size,
                        restRunning = state.isRestTimerRunning,
                        closing = state.showPostExerciseSheet || state.showFinishSheet || state.isComplete,
                    )
                }
                .distinctUntilChanged()
                .collectLatest { key ->
                    val overrun = key.overrun ?: return@collectLatest
                    val now = System.currentTimeMillis()
                    if (RestOverrunPolicy.shouldDismiss(overrun, _uiState.value, now)) {
                        dismissRestOverrun()
                        return@collectLatest
                    }
                    delay(RestOverrunPolicy.remainingLifeMs(overrun, now))
                    if (_uiState.value.restOverrun == overrun) dismissRestOverrun()
                }
        }
    }

    fun minimizeRestOverlay() {
        updateUiState { it.copy(isRestMinimized = true) }
    }

    // ─── Ghost performance ────────────────────────────────────────────────────

    /**
     * Returns the last completed working set for this exercise/set position.
     * Strictly isolated by canonical identity, catalog configuration, tag UUID, and side.
     */
    fun getGhostForSet(
        exerciseId: String,
        setIdx: Int,
        exerciseDbId: String? = null,
        activeTag: String? = null,
        side: String? = null,
        activeTagId: String? = null,
    ): CompletedSet? {
        val state = _uiState.value
        val exercise = visibleExercises(state).firstOrNull { it.id == exerciseId }
            ?: Exercise(
                id = exerciseId,
                exerciseId = exerciseDbId ?: exerciseId,
                exerciseDbId = exerciseDbId,
                canonicalExerciseId = exerciseDbId,
                name = "",
            )
        val keys = identityKeysForExercise(exercise)
        val tags = tagsForExercise(exercise.id).ifEmpty { tagsForExerciseKey(canonicalExerciseKey(exercise)) }
        val resolvedTagId = activeTagId
            ?: state.activeTagsByExercise[exerciseId]?.firstOrNull()
            ?: exercise.workoutTagId
        val activeTagObj = resolvedTagId?.let { id -> tags.firstOrNull { it.id == id } }
            ?: activeTag?.takeIf { it.isNotBlank() }?.let { token ->
                WorkoutTagResolver.resolveTag(token, tags)
                    ?: WorkoutTag(
                        id = token,
                        name = token,
                        ownsUntaggedHistory = WorkoutTagResolver.isDefaultName(token),
                    )
            }
        val activeBrand = activeTagObj?.let { profileForTag(exerciseId, it.id)?.machineBrand }
        val logs = mergeWorkoutLogsForKeys(historyByExerciseDbId.value, keys)
            .ifEmpty { repository.history.value }
        return LiveSetHistoryResolver.previousSetFor(
            exercise = exercise,
            setIdx = setIdx,
            side = side,
            activeTag = activeTagObj,
            allTags = tags,
            logsNewestFirst = logs,
            activeMachineBrand = activeBrand,
        )
    }

    // ─── Exercise history ─────────────────────────────────────────────────────

    /**
     * Returns up to [limit] history entries for [exerciseDbId].
     * If [preferredTag] is provided, only sessions of that tag are returned.
     */
    fun getExerciseHistory(
        exerciseDbId: String,
        limit: Int = 10,
        preferredTag: String? = null,
    ): List<ExerciseHistoryEntry> {
        val matched = visibleExercises(_uiState.value).firstOrNull {
            exerciseDbId in identityKeysForExercise(it)
        }
        val tags = matched?.let { tagsForExercise(it.id) }?.ifEmpty { tagsForExerciseKey(exerciseDbId) }
            ?: tagsForExerciseKey(exerciseDbId)
        return historyEntriesForKeys(
            keys = matched?.let(::identityKeysForExercise) ?: setOf(exerciseDbId.lowercase(Locale.ROOT)),
            limit = limit,
            preferredTag = preferredTag,
            tags = tags,
            strictTag = preferredTag != null,
            configurationId = matched?.let(::sharedLoadConfigurationId),
        )
    }

    fun getExerciseHistory(
        exercise: Exercise,
        limit: Int = 10,
        preferredTag: String? = null,
    ): List<ExerciseHistoryEntry> {
        val tags = tagsForExercise(exercise.id).ifEmpty {
            tagsForExerciseKey(canonicalExerciseKey(exercise))
        }
        return historyEntriesForKeys(
            keys = identityKeysForExercise(exercise),
            limit = limit,
            preferredTag = preferredTag,
            tags = tags,
            strictTag = preferredTag != null,
            configurationId = sharedLoadConfigurationId(exercise),
        )
    }

    /** Last completed set for the exact catalog configuration, tag UUID, side, mode and unit. */
    private fun lastComparableSetForLoad(
        exercise: Exercise,
        setIdx: Int,
        side: String?,
        tagId: String?,
        loadMode: LoadModeV2,
        unitMode: UnitModeV2,
        skipInSessionFallback: Boolean = false,
    ): CompletedSet? {
        val exerciseKey = canonicalExerciseKey(exercise)
        val tags = _uiState.value.userCreatedTags[exerciseKey].orEmpty()
            .ifEmpty { repository.getWorkoutTagsForExercise(exerciseKey) }
        val effectiveTagId = tagId ?: tags.firstOrNull { it.ownsUntaggedHistory || it.isDefault }?.id
        val tag = effectiveTagId?.let { id -> tags.firstOrNull { it.id == id } }
        val tagBrand = tag?.let { profileForTag(exercise.id, it.id)?.machineBrand }
        if (!skipInSessionFallback && setIdx > 0) {
            val inSessionPrevious = ((setIdx - 1) downTo 0)
                .asSequence()
                .mapNotNull { prevIdx -> _uiState.value.completedSets[workoutSetKey(exercise.id, prevIdx, side)] }
                .firstOrNull { completed ->
                    if (completed.isWarmup || completed.skipped ||
                        completed.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN ||
                        completed.dropSets.isNotEmpty() || completed.restPauses.isNotEmpty()
                    ) return@firstOrNull false
                    if (tag != null) {
                        val hasTagMeta = !completed.tagId.isNullOrBlank() || !completed.tagName.isNullOrBlank()
                        val tagOk = if (hasTagMeta) {
                            LiveSetHistoryResolver.setMatchesTagStrict(
                                set = completed,
                                tag = tag,
                                allTags = tags,
                                logExerciseTag = null,
                                logExerciseTagId = null,
                                activeMachineBrand = tagBrand,
                            )
                        } else {
                            tag.ownsUntaggedHistory
                        }
                        if (!tagOk) return@firstOrNull false
                    }
                    val actualMode = completed.loadMode ?: completed.recordedPayloadV3?.loadInputMode
                        ?: completed.homologatedResultV3?.loadMode ?: LoadModeV2.LOAD
                    val actualUnit = completed.recordedPayloadV3?.unitMode
                        ?: completed.homologatedResultV3?.unitMode ?: UnitModeV2.REPS
                    actualMode == loadMode && actualUnit == unitMode &&
                        completed.reps > 0 &&
                        com.example.kpkn.domain.workout.LoadSuggestionEngine.inputLoad(completed, actualMode) > 0.0
                }
            if (inSessionPrevious != null) return inSessionPrevious
        }
        val configurationId = sharedLoadConfigurationId(exercise) ?: return null
        val keys = identityKeysForExercise(exercise)
        val sameNameTagCount = tag?.let { currentTag ->
            tags.count { WorkoutTagResolver.namesMatch(it.name, currentTag.name) }
        } ?: 0
        val logs = LiveSetHistoryResolver.sortLogsNewestFirst(
            mergeWorkoutLogsForKeys(historyByExerciseDbId.value, keys),
        )
        for (log in logs) {
            val completed = matchingCompletedExercise(log, keys) ?: continue
            if (sharedLoadConfigurationId(completed) != configurationId) continue
            if (tag != null && !WorkoutTagResolver.isAfterReset(log.date, tag.historyResetAtIso)) continue
            val resolvedLogTag = WorkoutTagResolver.resolvedTagIdFromLog(log, completed, tags)
            val logMatches = when {
                resolvedLogTag != null && effectiveTagId != null -> resolvedLogTag == effectiveTagId
                resolvedLogTag == null && effectiveTagId != null ->
                    tag?.ownsUntaggedHistory == true && WorkoutTagResolver.isUntagged(log, completed)
                effectiveTagId == null ->
                    resolvedLogTag == null || tags.firstOrNull { it.id == resolvedLogTag }?.ownsUntaggedHistory == true
                else -> true
            }
            if (!logMatches) continue
            fun isComparableSet(set: CompletedSet): Boolean {
                if (set.side != side || set.isWarmup || set.skipped ||
                    set.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN ||
                    set.dropSets.isNotEmpty() || set.restPauses.isNotEmpty()
                ) return false
                val setTagId = when {
                    !set.tagId.isNullOrBlank() && WorkoutTagResolver.isInternalId(set.tagId) -> set.tagId
                    !set.tagId.isNullOrBlank() && sameNameTagCount <= 1 ->
                        tags.firstOrNull { WorkoutTagResolver.namesMatch(it.name, set.tagId) }?.id
                    !set.tagName.isNullOrBlank() && sameNameTagCount <= 1 ->
                        tags.firstOrNull { WorkoutTagResolver.namesMatch(it.name, set.tagName) }?.id
                    !set.tagName.isNullOrBlank() && tag != null ->
                        if (WorkoutTagResolver.namesMatch(tag.name, set.tagName) &&
                            (set.machineBrand.isNullOrBlank() ||
                                set.machineBrand.trim().equals(tagBrand?.trim(), ignoreCase = true))
                        ) tag.id else "__mismatch__"
                    else -> null
                }
                if (effectiveTagId != null && setTagId != null && setTagId != effectiveTagId) return false
                val actualMode = set.loadMode ?: set.recordedPayloadV3?.loadInputMode
                    ?: set.homologatedResultV3?.loadMode ?: LoadModeV2.LOAD
                val actualUnit = set.recordedPayloadV3?.unitMode ?: set.homologatedResultV3?.unitMode ?: UnitModeV2.REPS
                return actualMode == loadMode && actualUnit == unitMode && set.reps > 0 &&
                    com.example.kpkn.domain.workout.LoadSuggestionEngine.inputLoad(set, actualMode) > 0.0
            }
            var fallbackSet: CompletedSet? = null
            for ((position, set) in completed.sets.withIndex().reversed()) {
                if (!isComparableSet(set)) continue
                val resolvedIndex = set.setIndex ?: position
                if (resolvedIndex == setIdx) return set
                if (fallbackSet == null) fallbackSet = set
            }
            if (fallbackSet != null) return fallbackSet
        }
        return null
    }

    private fun recordSharedLoadObservations(log: WorkoutLog) {
        val state = _uiState.value
        val exercises = visibleExercises(state)
        // Seed exact historical evidence lazily as each session closes. This lets existing logs
        // participate in homologation without rewriting any workout observation.
        val logs = (historyByExerciseDbId.value.values.flatten() + log).distinctBy { it.id }
        viewModelScope.launch(Dispatchers.Default) {
            data class ObservationKey(
                val exerciseKey: String,
                val configurationId: String,
                val tagId: String?,
                val unit: UnitModeV2,
                val mode: LoadModeV2,
                val convention: LoadQuantityConvention,
            )
            logs.forEach { sourceLog ->
                val observedAtMs = runCatching { Instant.parse(sourceLog.date).toEpochMilli() }
                    .getOrDefault(System.currentTimeMillis())
                val bestByIdentity = mutableMapOf<ObservationKey, Double>()
                sourceLog.completedExercises.forEach completedLoop@{ completed ->
                    val configurationId = sharedLoadConfigurationId(completed) ?: return@completedLoop
                    val exercise = exercises.firstOrNull {
                        sharedLoadConfigurationId(it) == configurationId
                    } ?: return@completedLoop
                    val exerciseKey = canonicalExerciseKey(exercise)
                    val tags = tagsForExerciseKey(exerciseKey)
                    val projectedDefault = tags.firstOrNull { it.isDefault || WorkoutTagResolver.isDefaultName(it.name) }?.id
                    completed.sets.forEach setLoop@{ set ->
                        if (set.isWarmup || set.skipped || set.side != null ||
                            set.techniqueStatus == com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN ||
                            set.dropSets.isNotEmpty() || set.restPauses.isNotEmpty() ||
                            set.performedPurpose() != null && set.performedPurpose() != SetPurpose.NONE ||
                            (set.rom != null && set.rom != 100) || set.reps <= 0
                        ) return@setLoop
                        val mode = set.loadMode ?: set.recordedPayloadV3?.loadInputMode ?: set.homologatedResultV3?.loadMode
                            ?: return@setLoop
                        val unit = set.recordedPayloadV3?.unitMode ?: set.homologatedResultV3?.unitMode ?: UnitModeV2.REPS
                        if (mode != LoadModeV2.LOAD || unit != UnitModeV2.REPS) return@setLoop
                        val effortKnown = set.rpe != null || set.rir != null || set.isFailure || set.isFailedSet ||
                            set.actualIntensityMode == IntensityMode.FAILURE || set.actualIntensityMode == IntensityMode.RPE ||
                            set.actualIntensityMode == IntensityMode.RIR
                        if (!effortKnown) return@setLoop
                        val convention = exercise.loadQuantityConvention
                        if (convention == LoadQuantityConvention.UNSPECIFIED) return@setLoop
                        val explicitName = set.tagName ?: sourceLog.exerciseTags[completed.exerciseId]
                        val tagId = set.tagId
                            ?: sourceLog.exerciseTagIds[completed.exerciseId]
                            ?: explicitName?.let { name -> tags.firstOrNull { WorkoutTagResolver.namesMatch(it.name, name) }?.id }
                            ?: projectedDefault
                        val capacity = StrengthModel.estimate1RM(set).takeIf { it.isFinite() && it > 0.0 } ?: return@setLoop
                        val key = ObservationKey(exerciseKey, configurationId, tagId, unit, mode, convention)
                        bestByIdentity[key] = maxOf(bestByIdentity[key] ?: 0.0, capacity)
                    }
                }
                bestByIdentity.forEach { (key, capacity) ->
                    sharedLoadReferences.recordComparableObservation(
                        exerciseKey = key.exerciseKey,
                        configurationId = key.configurationId,
                        tagId = key.tagId,
                        unitMode = key.unit.name,
                        loadMode = key.mode.name,
                        quantityConvention = key.convention.name,
                        sessionId = sourceLog.id,
                        observedAtMs = observedAtMs,
                        capacityKg = capacity,
                    )
                }
            }
        }
    }

    private fun saveSharedLoadReferencesForLiveExercise(exercise: Exercise) {
        val configurationId = sharedLoadConfigurationId(exercise) ?: return
        val exerciseKey = canonicalExerciseKey(exercise)
        val tagId = _uiState.value.activeTagsByExercise[exercise.id]?.firstOrNull() ?: exercise.workoutTagId
        val unitMode = exercise.trainingMode.toUnitModeV2()
        val loadMode = exercise.sets.firstNotNullOfOrNull { it.loadModeV2 } ?: LoadModeV2.LOAD
        val now = System.currentTimeMillis()
        val pr = exercise.prFor1RM
        if (pr != null && exercise.reference1RM?.let { it.isFinite() && it > 0.0 } == true) {
            sharedLoadReferences.save(
                com.example.kpkn.data.models.SharedExerciseLoadReference(
                    id = com.example.kpkn.data.models.sharedLoadReferenceId(
                        exerciseKey, configurationId, tagId, unitMode, loadMode,
                        exercise.loadQuantityConvention,
                        com.example.kpkn.data.models.SharedLoadReferenceKind.ESTIMATED_PR,
                    ),
                    exerciseKey = exerciseKey,
                    configurationId = configurationId,
                    tagId = tagId,
                    unitMode = unitMode,
                    loadMode = loadMode,
                    quantityConvention = exercise.loadQuantityConvention,
                    kind = com.example.kpkn.data.models.SharedLoadReferenceKind.ESTIMATED_PR,
                    baseValueKg = exercise.reference1RM,
                    sourceAtMs = now,
                    sourceId = "live-pr:${exercise.id}",
                    prWeightKg = pr.weight,
                    prReps = pr.reps,
                    effortMode = pr.effortMode,
                    effortValue = pr.effortValue,
                ),
            )
        } else {
            exercise.reference1RM?.takeIf { it.isFinite() && it > 0.0 }?.let { value ->
                sharedLoadReferences.save(
                    com.example.kpkn.data.models.SharedExerciseLoadReference(
                        id = com.example.kpkn.data.models.sharedLoadReferenceId(
                            exerciseKey, configurationId, tagId, unitMode, loadMode,
                            exercise.loadQuantityConvention,
                            com.example.kpkn.data.models.SharedLoadReferenceKind.ONE_RM,
                        ),
                        exerciseKey = exerciseKey,
                        configurationId = configurationId,
                        tagId = tagId,
                        unitMode = unitMode,
                        loadMode = loadMode,
                        quantityConvention = exercise.loadQuantityConvention,
                        kind = com.example.kpkn.data.models.SharedLoadReferenceKind.ONE_RM,
                        baseValueKg = value,
                        sourceAtMs = now,
                        sourceId = "live-1rm:${exercise.id}",
                    ),
                )
            }
        }
        exercise.referenceTrainingMax?.takeIf { it.isFinite() && it > 0.0 }?.let { value ->
            sharedLoadReferences.save(
                com.example.kpkn.data.models.SharedExerciseLoadReference(
                    id = com.example.kpkn.data.models.sharedLoadReferenceId(
                        exerciseKey, configurationId, tagId, unitMode, loadMode,
                        exercise.loadQuantityConvention,
                        com.example.kpkn.data.models.SharedLoadReferenceKind.TRAINING_MAX,
                    ),
                    exerciseKey = exerciseKey,
                    configurationId = configurationId,
                    tagId = tagId,
                    unitMode = unitMode,
                    loadMode = loadMode,
                    quantityConvention = exercise.loadQuantityConvention,
                    kind = com.example.kpkn.data.models.SharedLoadReferenceKind.TRAINING_MAX,
                    baseValueKg = value,
                    sourceAtMs = now,
                    sourceId = "live-tm:${exercise.id}",
                ),
            )
        }
    }

    private fun tagsForExerciseKey(exerciseKey: String): List<WorkoutTag> {
        val fromState = _uiState.value.userCreatedTags[exerciseKey].orEmpty()
        if (fromState.isNotEmpty()) return fromState
        return repository.getWorkoutTagsForExercise(exerciseKey)
    }

    fun bestEstimated1RmForExercise(exercise: Exercise): Double =
        getExerciseHistory(exercise, limit = 20, preferredTag = null).mapNotNull { it.e1rm }.maxOrNull() ?: 0.0

    fun latestDiscomfortIdsForExercise(exercise: Exercise): List<String> {
        val keys = identityKeysForExercise(exercise)
        return latestDiscomfortIdsFromLogs(
            logsNewestFirst = mergeWorkoutLogsForKeys(historyByExerciseDbId.value, keys),
            exerciseKeys = keys,
            exerciseName = exercise.name,
        )
    }

    private fun historyEntriesForKeys(
        keys: Set<String>,
        limit: Int,
        preferredTag: String?,
        tags: List<WorkoutTag> = emptyList(),
        strictTag: Boolean = preferredTag != null,
        configurationId: String? = null,
    ): List<ExerciseHistoryEntry> {
        val all = LiveSetHistoryResolver.sortLogsNewestFirst(
            mergeWorkoutLogsForKeys(historyByExerciseDbId.value, keys),
        )
        val resolvedTag = WorkoutTagResolver.resolveTag(preferredTag, tags)
            ?: preferredTag?.trim()?.takeIf { it.isNotEmpty() }?.let { token ->
                WorkoutTag(id = token, name = token, ownsUntaggedHistory = false)
            }
        val filtered = WorkoutTagResolver.filterLogs(
            logs = all,
            matchingExercise = { log -> LiveSetHistoryResolver.matchingCompletedExercise(log, keys, configurationId) },
            tag = resolvedTag,
            allTags = tags,
            strict = strictTag,
        )
        return filtered.take(limit).mapNotNull { log ->
            val ex = LiveSetHistoryResolver.matchingCompletedExercise(log, keys, configurationId) ?: return@mapNotNull null
            val relevantSets = if (resolvedTag != null && strictTag) {
                val logTagName = WorkoutTagResolver.lookupLogTagName(log, ex)
                val logTagId = WorkoutTagResolver.lookupLogTagId(log, ex)
                ex.sets.filter { set ->
                    LiveSetHistoryResolver.setMatchesTagStrict(
                        set = set,
                        tag = resolvedTag,
                        allTags = tags.ifEmpty { listOf(resolvedTag) },
                        logExerciseTag = logTagName,
                        logExerciseTagId = logTagId,
                    )
                }
            } else {
                ex.sets
            }
            val best1rm = relevantSets
                .filter { s ->
                    !s.isWarmup &&
                        !s.skipped &&
                        com.example.kpkn.domain.workout.CompletedSetLoadSemantics.supportsEstimatedOneRm(s) &&
                        (com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(s) ?: 0.0) > 0 &&
                        s.reps > 0
                }
                .maxOfOrNull { s -> StrengthModel.estimate1RM(s) }
                ?.takeIf { it > 0.0 }
            val latestV2Outcome = relevantSets
                .asReversed()
                .mapNotNull { it.setOutcomeV2 }
                .firstOrNull()
            ExerciseHistoryEntry(
                date = log.date,
                sets = relevantSets,
                e1rm = best1rm,
                catalogConfigurationId = ex.catalogConfigurationId,
                tag = resolvedTag?.name ?: WorkoutTagResolver.lookupLogTagName(log, ex) ?: log.exerciseTags[ex.exerciseId],
                notes = log.exerciseNotes[ex.exerciseId],
                latestHistoryColor = latestV2Outcome?.historyColor,
                latestMetricType = latestV2Outcome?.metricType,
                latestMetricValue = latestV2Outcome?.metricValue,
            )
        }
    }

    private fun matchingCompletedExercise(
        log: com.example.kpkn.data.models.WorkoutLog,
        keys: Set<String>,
    ) = log.completedExercises.firstOrNull { identityKeysOverlap(identityKeysForCompleted(it), keys) }

    /** Logs from the last [maxAgeHours] hours, newest-first, for intra/24h relator hints. */
    fun recentWorkoutLogs(maxAgeHours: Int = 36, nowMs: Long = System.currentTimeMillis()): List<com.example.kpkn.data.models.WorkoutLog> {
        val cutoff = nowMs - maxAgeHours * 3_600_000L
        return repository.history.value
            .filter { com.example.kpkn.domain.time.TrainingDates.logDateMs(it) in cutoff..nowMs && com.example.kpkn.domain.time.TrainingDates.logDateMs(it) > 0L }
            .sortedByDescending { com.example.kpkn.domain.time.TrainingDates.logDateMs(it) }
    }

    /** First working-set load (kg) for [exercise] — aligned with [LiveSetHistoryResolver]. */
    fun getPreviousSessionFirstSetWeight(
        exercise: Exercise,
        activeTag: String? = null,
        activeTagId: String? = null,
    ): Double? {
        val state = _uiState.value
        val keys = identityKeysForExercise(exercise)
        val configId = sharedLoadConfigurationId(exercise)
        val logs = mergeWorkoutLogsForKeys(historyByExerciseDbId.value, keys)
        val tags = tagsForExercise(exercise.id).ifEmpty { tagsForExerciseKey(canonicalExerciseKey(exercise)) }
        val resolvedTagId = activeTagId ?: state.activeTagsByExercise[exercise.id]?.firstOrNull() ?: exercise.workoutTagId
        val tag = resolvedTagId?.let { id -> tags.firstOrNull { it.id == id } }
            ?: WorkoutTagResolver.resolveTag(activeTag, tags)
            ?: WorkoutTag(
                id = activeTag.orEmpty(),
                name = activeTag.orEmpty(),
                ownsUntaggedHistory = activeTag.isNullOrBlank(),
            )
        val activeBrand = profileForTag(exercise.id, tag.id)?.machineBrand
        val firstSet = LiveSetHistoryResolver.previousSetFor(
            exercise = exercise,
            setIdx = 0,
            side = null,
            activeTag = tag,
            allTags = tags.ifEmpty { listOf(tag) },
            logsNewestFirst = logs,
            activeMachineBrand = activeBrand,
        )
        if (firstSet != null) {
            return LiveSetHistoryResolver.inputLoadKg(firstSet).takeIf { it > 0.0 }
        }
        val topSet = LiveSetHistoryResolver.topWorkingSetForTag(
            tag = tag,
            allTags = tags.ifEmpty { listOf(tag) },
            currentSessionSetsNewestLast = emptyList(),
            historicalLogsNewestFirst = logs,
            matchingExercise = { log -> LiveSetHistoryResolver.matchingCompletedExercise(log, keys, configId) },
            activeMachineBrand = activeBrand,
        )
        return topSet?.let { LiveSetHistoryResolver.inputLoadKg(it).takeIf { w -> w > 0.0 } }
    }

    /**
     * Analiza el historial (más reciente primero) buscando la misma molestia
     * reportada en al menos [minConsecutiveSessions] sesiones consecutivas que
     * contengan este ejercicio/patrón de movimiento.
     *
     * Prioriza `stillPresentDiscomfortIds` (molestia no resuelta) frente a
     * `discomfortIds` crudos del reporte.
     */
    fun persistentDiscomfortForExercise(
        exercise: Exercise,
        minConsecutiveSessions: Int = 3,
    ): PersistentDiscomfortHit? {
        val matchKeys = buildSet {
            exercise.exerciseId?.let(::add)
            exercise.exerciseDbId?.let(::add)
            exercise.canonicalExerciseId?.let(::add)
            exercise.relativeToCanonicalExerciseId?.let(::add)
        }
        fun idsForLog(log: com.example.kpkn.data.models.WorkoutLog): Set<String> {
            val reports = log.postExerciseReports.filter { report ->
                report.discomfortIds.any { it != "none" } &&
                    (
                        report.exerciseId in matchKeys ||
                            report.canonicalExerciseId in matchKeys ||
                            report.exerciseDbId in matchKeys
                        )
            }
            if (reports.isEmpty()) return emptySet()
            val reported = reports.flatMap { it.discomfortIds }.filter { it != "none" }.toSet()
            if (reported.isEmpty()) return emptySet()
            // Preferir molestias marcadas como aún presentes al cerrar la sesión.
            val still = log.stillPresentDiscomfortIds.filter { it != "none" }.toSet()
            if (still.isNotEmpty()) {
                val overlap = still.intersect(reported)
                if (overlap.isNotEmpty()) return overlap
            }
            return reported
        }
        val sessionsWithDiscomfort = repository.history.value
            .sortedByDescending { it.date }
            .mapNotNull { log -> idsForLog(log).takeIf { it.isNotEmpty() } }
        if (sessionsWithDiscomfort.isEmpty()) return null

        val firstSessionDiscomforts = sessionsWithDiscomfort.first()
        val consecutive = firstSessionDiscomforts.mapNotNull { discomfortId ->
            var count = 1
            for (next in sessionsWithDiscomfort.drop(1)) {
                if (discomfortId in next) count++ else break
            }
            if (count >= minConsecutiveSessions) discomfortId else null
        }
        if (consecutive.isEmpty()) return null
        val id = consecutive.first()
        val label = DISCOMFORT_CATALOG.find { it.id == id }?.label ?: id
        return PersistentDiscomfortHit(id = id, label = label)
    }

    /** Contexto de presentación del cierre desde los datos locales ya cargados. */
    internal fun finishPresentationContext(
        today: java.time.LocalDate? = null,
    ): FinishPresentationContext {
        val state = _uiState.value
        val sessionLocalDate = today ?: finishSessionLocalDate(state.startTimeMs)
        val photos = mediaCapture.sessionMedia.value
            .filter { it.kind == com.example.kpkn.data.models.WorkoutMediaKind.PHOTO }
            .map { item -> StoryPhoto(item.filePath, item.exerciseName,
                if (item.weightKg != null && item.reps != null) "${finishNumber(item.weightKg)}\u00A0kg × ${item.reps}" else item.caption,
                setIndex = item.setIndex, createdAtMs = item.createdAtMs, isPr = item.isPr) }
        val currentLogId = listOf(programId, sessionId, state.weekId.ifBlank { "noweek" }, state.startTimeMs.toString()).joinToString("|")
        val exerciseNames = state.session?.allExercises().orEmpty().associate { it.id to it.name }
        val legacyPhotos = state.exercisePhotos.flatMap { (id, paths) -> paths.map { StoryPhoto(it, exerciseNames[id]) } }
        return FinishPresentationContext(
            program = repository.getProgramById(programId),
            weekNumber = state.livePlanContext?.weekIndexInBlock,
            history = repository.history.value.filter { it.id != currentLogId && com.example.kpkn.domain.time.TrainingDates.logDateMs(it) in 1 until state.startTimeMs },
            photos = (photos + legacyPhotos + state.sessionPhotos.map { StoryPhoto(it) }).distinctBy { it.path },
            calories = null,
            records = state.sessionMilestones.count { it.kind == "pr_e1rm" },
            milestones = state.sessionMilestones.filter { it.kind != "pr_e1rm" },
            today = sessionLocalDate,
            programId = programId,
            sessionId = sessionId,
            sessionStartMs = state.startTimeMs,
            postExerciseFeedbackByExerciseId = state.postExerciseFeedbackByExerciseId,
        )
    }

    fun latestCompletedSessionSnapshot(): WorkoutShareSnapshot? {
        val last = repository.getLogsForSession(sessionId)
            .maxByOrNull { it.date }
            ?: return null
        val allSets = last.completedExercises.flatMap { it.sets }
        val bestEstimated1RM = allSets
            .filter {
                !it.isWarmup &&
                    !it.skipped &&
                    com.example.kpkn.domain.workout.CompletedSetLoadSemantics.supportsEstimatedOneRm(it) &&
                    (com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(it) ?: 0.0) > 0 &&
                    it.reps > 0
            }
            .maxOfOrNull { StrengthModel.estimate1RM(it) }
            ?.takeIf { it > 0.0 }
        return WorkoutShareSnapshot(
            totalVolume = com.example.kpkn.domain.workout.CompletedSetLoadSemantics.historicalLogTonnageKg(last),
            totalSets = allSets.size,
            durationMinutes = last.durationMinutes,
            bestEstimated1RM = bestEstimated1RM,
        )
    }

    // ─── Weight suggestion ────────────────────────────────────────────────────

    /**
     * Suggests a working weight for [setIdx].
     * When [activeTag] is set, prioritizes history from sessions with that same tag,
     * so "Press Smith" and "Press libre" don't contaminate each other.
     */
    fun getWeightSuggestion(exercise: Exercise, setIdx: Int, activeTag: String? = null): WeightSuggestion? {
        if (LoadSuggestionEngine.shouldDeferToNativeProgression(exercise, setIdx)) return null
        val set = exercise.sets.getOrNull(setIdx) ?: return null
        val mode = effectiveLoadModeForExercise(exercise, setIdx)
        val isApreBlockSet = com.example.kpkn.domain.training.resolveLiveApreBlock(exercise)?.indices?.contains(setIdx) == true
        if (isApreBlockSet && mode == LoadModeV2.LOAD) {
            val explicitWeight = set.weight?.takeIf { it.isFinite() && it > 0.0 }
            if (explicitWeight != null) {
                return WeightSuggestion(explicitWeight, "Carga del plan", suggestedLoadMode = mode)
            }
        }
        val raw = com.example.kpkn.domain.calculations.calculateSuggestedLoad(exercise, set)
            ?: set.weight ?: set.consolidatedWeight ?: exercise.consolidatedWeight?.weightKg
            ?: if (mode == LoadModeV2.BODYWEIGHT) 0.0 else return null
        if (!raw.isFinite() || raw < 0.0) return null
        val rounded = if (mode == LoadModeV2.BODYWEIGHT || raw <= 0.0) raw
        else com.example.kpkn.domain.calculations.LoadRounding.roundToStep(raw, resolveWorkoutLoadStepKg(exercise))
        return WeightSuggestion(rounded, "Carga del plan", suggestedLoadMode = mode)
    }

    private fun currentSessionSetsNewestLast(exerciseId: String): List<CompletedSet> =
        _uiState.value.completedSets.entries
            .mapNotNull { (key, set) ->
                val parsed = parseCompletedSetKey(key) ?: return@mapNotNull null
                if (parsed.exerciseId != exerciseId) return@mapNotNull null
                Triple(parsed.setIdx, parsed.side.orEmpty(), set)
            }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .map { it.third }

    private fun inputLoadForSuggestion(set: CompletedSet, loadMode: LoadModeV2): Double =
        LoadSuggestionEngine.inputLoad(set, loadMode)

    fun canInheritAuthoredLoadForActiveTag(
        exercise: Exercise,
        activeTag: String? = _uiState.value.exerciseTags[exercise.id],
    ): Boolean = loadSuggestionController.canInheritAuthoredLoadForActiveTag(_uiState.value, exercise, activeTag)

    fun getWeightSuggestionWithAutoRegulation(
        exercise: Exercise,
        setIdx: Int,
        activeTag: String? = null,
        side: String? = null,
    ): WeightSuggestion? = loadSuggestionController.getWeightSuggestionWithAutoRegulation(exercise, setIdx, activeTag, side)


    fun getWarmupWorkingWeightAnchor(
        exercise: Exercise,
        activeTag: String? = null,
    ): Double? = loadSuggestionController.getWarmupWorkingWeightAnchor(exercise, activeTag)

    /**
     * FUENTE ÚNICA de cargas de aproximación (40/60/80 % de la carga de
     * trabajo) para la tarjeta, el relator, la página V2 y la voz: un solo
     * Realizer con el inventario real de `Settings` (discos con cantidades,
     * mancuerna por pareja, kettlebell, máquina por configuración exacta o
     * estación cable/Smith declarada), la calibración AUTO de esfuerzos y el
     * piso por etiqueta.
     *
     * Devuelve la carga ALCANZABLE o null = porcentaje pendiente (nunca 0 ni
     * kilogramos inventados). Solo sugiere: la edición manual/autor manda, así
     * que el peso registrado en la tarjeta no se toca. El parser de voz no
     * cambia: recibe este mismo valor (null → anuncia sin kg).
     */
    fun getWarmupSuggestedWeight(
        exercise: Exercise,
        warmupIndex: Int,
        activeTag: String? = null,
        workingWeightAnchor: Double? = null,
    ): Double? {
        exercise.warmupSets.getOrNull(warmupIndex) ?: return null
        val workingWeight = workingWeightAnchor ?: getWarmupWorkingWeightAnchor(exercise, activeTag)
        val inventory = repository.settings.value.resolvedEquipmentInventory()
        val equipmentKind = canonicalEquipmentKind(catalogInfoForExercise(exercise)?.equipment)
        // Piso por etiqueta: mismo perfil y misma clave de tag que ya usa el
        // motor de sugerencias (WorkoutLoadSuggestionController.applyTaggedBaseLoadFloor).
        val contextProfile = activeContextProfile(exercise.id)
        val activeTagKey = activeTag?.takeIf { it.isNotBlank() } ?: contextProfile?.tagId
        val plan = PlanMaterializer.realizeWarmupLoads(
            warmups = exercise.warmupSets,
            workingLoadKg = workingWeight,
            inventory = inventory,
            loadMode = effectiveLoadModeForExercise(exercise, 0),
            taggedProfile = contextProfile,
            activeTagId = activeTagKey,
            machine = inventory.machineRangeForExercise(exercise.catalogConfigurationId, equipmentKind),
            configurationId = exercise.catalogConfigurationId,
            equipmentKind = equipmentKind,
            effortReports = warmupEffortReports(exercise),
            // La tarjeta muestra cada paso con su kg alcanzable aunque se
            // repita: el colapso de duplicados es de prescripción, no de vista.
            deduplicate = false,
        )
        return plan.entries.getOrNull(warmupIndex)?.realizedKg?.takeIf { it > 0.0 }
    }

    /**
     * Carga que se ENSEÑA en cada aproximación (tarjeta y Lista): la alcanzable con el material real si la hay; si el material no
     * está acreditado (sin discos ni barra configurados), el porcentaje sobre la carga de trabajo con el redondeo de la app. El usuario
     * la corrige antes de registrar (pedido del 29-oct: «los pesos van en kg»). Sin carga de trabajo o sin carga externa: null.
     */
    fun getWarmupDisplayWeight(
        exercise: Exercise,
        warmupIndex: Int,
        activeTag: String? = null,
        workingWeightAnchor: Double? = null,
    ): Double? {
        getWarmupSuggestedWeight(exercise, warmupIndex, activeTag, workingWeightAnchor)?.let { return it }
        val warmup = exercise.warmupSets.getOrNull(warmupIndex) ?: return null
        val loadMode = effectiveLoadModeForExercise(exercise, 0)
        if (loadMode == LoadModeV2.BODYWEIGHT || loadMode == LoadModeV2.ASSISTED) return null
        val working = (workingWeightAnchor ?: getWarmupWorkingWeightAnchor(exercise, activeTag))?.takeIf { it > 0.0 } ?: return null
        val percent = warmup.percentageOfWorkingWeight.let { if (it <= 1.0) it * 100.0 else it }.takeIf { it > 0.0 } ?: return null
        return roundWorkoutLoadSuggestion(working * percent / 100.0).takeIf { it > 0.0 }
    }

    /** First effective-load anchor after approximation feedback is recorded. */
    fun getCalibratedWorkingWeight(
        exercise: Exercise,
        baseWorkingWeightKg: Double?,
        activeTag: String? = null,
    ): Double? {
        if (exercise.warmupSets.isEmpty()) return null
        val reports = warmupEffortReports(exercise)
        if (reports.isEmpty()) return null
        val workingWeight = baseWorkingWeightKg
            ?: getWarmupWorkingWeightAnchor(exercise, activeTag)
            ?: return null
        return warmupCalibration(exercise, workingWeight)
            .firstEffectiveLoadKg
            ?.takeIf { it > 0.0 }
            ?.let(::roundWorkoutLoadSuggestion)
    }

    fun getWarmupCalibrationNote(
        exercise: Exercise,
        workingWeightAnchor: Double?,
    ): String? {
        if (warmupEffortReports(exercise).isEmpty()) return null
        val result = warmupCalibration(exercise, workingWeightAnchor)
        return result.note ?: "Carga sugerida calibrada de forma conservadora."
    }

    private fun warmupCalibration(
        exercise: Exercise,
        workingWeightKg: Double?,
    ): WarmupCalibrationResult = WarmupCalibrationEngine.calibrateWorkingLoad(
        programmedPercentages = exercise.warmupSets.map { it.percentageOfWorkingWeight },
        workingLoadKg = workingWeightKg,
        reports = warmupEffortReports(exercise),
    )

    private fun warmupEffortReports(exercise: Exercise): List<WarmupEffortReport> {
        val completedSets = _uiState.value.completedSets
        return exercise.warmupSets.mapIndexedNotNull { index, warmup ->
            val rpe = completedSets[warmupCompletionKey(exercise.id, warmup.id)]?.rpe
                ?: return@mapIndexedNotNull null
            WarmupEffortReport(
                warmupIndex = index,
                effort = when {
                    rpe <= 5.0 -> WarmupEffort.LIGHT
                    rpe >= 9.0 -> WarmupEffort.HEAVY
                    else -> WarmupEffort.NORMAL
                },
            )
        }
    }

    private fun latestTechniqueSignal(
        exerciseId: String,
        exerciseDbId: String,
    ): Int {
        val reports = repository.history.value
            .sortedByDescending { it.date }
            .flatMap { log ->
                log.postExerciseReports.filter { report ->
                    report.exerciseId == exerciseId ||
                        report.canonicalExerciseId == exerciseDbId ||
                        report.exerciseDbId == exerciseDbId ||
                        report.exerciseDbId == null && report.exerciseId == exerciseDbId
                }
            }
            .take(2)

        if (reports.isEmpty()) return 0

        val latest = reports.first().technicalQuality.coerceIn(1, 10)
        val previous = reports.getOrNull(1)?.technicalQuality?.coerceIn(1, 10)
        return when {
            previous != null && latest >= previous + 1 -> 1
            previous != null && latest <= previous - 1 -> -1
            latest >= 9 -> 1
            latest <= 6 -> -1
            else -> 0
        }
    }



    private fun estimatedSessionCapacity(set: CompletedSet): Double? =
        LoadSuggestionEngine.estimatedCapacity(set)

    private fun roundWorkoutLoadSuggestion(weight: Double): Double = coerceLoadStep(weight)

    private fun formatWorkoutWeight(weight: Double): String {
        return if (weight % 1.0 == 0.0) {
            weight.toInt().toString()
        } else {
            weight.toString().trimEnd('0').trimEnd('.')
        }
    }

    // ─── 1RM estimate ─────────────────────────────────────────────────────────

    fun estimateBrzycki1RM(weight: Double, reps: Int): Double? {
        if (reps <= 0 || reps >= 37 || weight <= 0) return null
        return StrengthModel.estimate1RM(weight, reps).takeIf { it > 0.0 }
    }

    fun shouldShowRealtimeRingsWidget(): Boolean =
        _uiState.value.featureFlags.workoutV2HeaderWidgets && _uiState.value.headerWidgets.showRealtimeRings

    fun shouldShowRmCalculatorWidget(): Boolean =
        _uiState.value.featureFlags.workoutV2HeaderWidgets && _uiState.value.headerWidgets.showRmCalculator

    private fun stopCardioGpsIfRunning() {
        val state = _uiState.value
        val key = CardioGpsTracker.state.value.sessionKey?.takeIf {
            it.startsWith("$programId::$sessionId::${state.startTimeMs}::")
        } ?: return
        runCatching { CardioGpsTracker.stop(key) }
        runCatching { CardioGpsForegroundService.stop(appContext, key) }
    }

    override fun onCleared() {
        val ownsExecution = repository.ownsOngoingWorkoutWriter(ongoingWriterToken)
        if (ownsExecution) stopCardioGpsIfRunning()
        cardioStartCountdownJob?.cancel()
        _cardioStartCountdown.value = null
        cardioTimerJob?.cancel()
        mobilityTotalTimerJob?.cancel()
        cardioInfoTickerJob?.cancel()
        cardioHealthProvider.stop()
        mediaCapture.stopIfRecording()
        persistence.enqueueFinalSnapshot()
        super.onCleared()
        ActiveWorkoutHolder.clear(this@WorkoutViewModel)
        if (::voiceCommandHandler.isInitialized) {
            voiceCommandHandler.cancelVoiceInput()
            voiceCommandHandler.disableVoice()
        }
        runCatching { voiceController.shutdown() }
        pacingController.cancelSessionTimer()
        runCatching { sessionTtsManager.shutdown() }
        runCatching { cardioCuePlayer.shutdown() }
        // The durable session may outlive this screen; explicit finish/discard aborts its alerts.
        restTimer.detachScreen()
    }

    companion object {
        private const val CARDIO_SERIES_CHANGE_BLOCKED_NOTICE =
            "Registra esta serie o vuelve a ella para reanudarla antes de cambiar."
        private const val CARDIO_INFO_INTERVAL_MS = 10 * 60 * 1_000L
        private const val HYBRID_VOICE_TUTORIAL_VERSION = 3

        fun factory(
            appContext: Context,
            programId: String,
            sessionId: String,
            restAlertManager: WorkoutRestAlertManager,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    WorkoutViewModel(appContext.applicationContext, programId, sessionId, restAlertManager) as T
            }
    }

    private val videoMediaRepository by lazy {
        com.example.kpkn.data.repository.WorkoutMediaRepository.init(appContext)
    }

    private val videoAnalysisController by lazy {
        WorkoutVideoAnalysisController(
            scope = viewModelScope,
            sessionKeys = uiState.map { state ->
                state.session?.let {
                    WorkoutMediaCaptureController.sessionKey(programId, sessionId, state.startTimeMs)
                }
            },
            completedSets = uiState.map { it.completedSets }.distinctUntilChanged(),
            exercises = uiState.map(::visibleExercises).distinctUntilChanged(),
            repository = com.example.kpkn.data.repository.VideoAnalysisRepository.init(appContext),
            mediaRepository = videoMediaRepository,
            executionBindings = uiState.map { Triple(it.startTimeMs, it.activeMode, it.mediaSetBindings) }.distinctUntilChanged().map { it.third },
            executionMatches = { ref -> ref.executionStartedAtMs == _uiState.value.startTimeMs && ref.variant == _uiState.value.activeMode },
            legacyAssociationsValid = { id -> id !in _uiState.value.legacyMediaInvalidatedExerciseIds }
        )
    }

    internal val videoAnalysisBySetKey: StateFlow<Map<String, SetVideoAnalysisUi>>
        get() = videoAnalysisController.videoAnalysisBySetKey

    /** Solo una acción explícita corrige la serie; primero Room, después la foto del vídeo. */
    internal fun patchCompletedSet(setKey: String, patch: CompletedSetPatch) {
        val requestedStart = _uiState.value.startTimeMs
        viewModelScope.launch {
            if (_uiState.value.startTimeMs != requestedStart) return@launch
            val result = voiceSetMutations.patchAt(setKey, patch)
            if (result is WorkoutVoiceMutationResult.Committed) {
                val committed = result.set ?: return@launch
                try {
                    videoMediaRepository.syncSetSnapshots(
                        WorkoutMediaCaptureController.sessionKey(programId, sessionId, requestedStart),
                        mapOf(result.setKey to committed),
                        legacyInvalidatedExerciseIds = _uiState.value.legacyMediaInvalidatedExerciseIds,
                    )
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    showWorkoutToast("La serie quedó guardada, pero no se pudo actualizar el vídeo.")
                }
            } else {
                WorkoutVoiceMutationFeedback.forEdit(result)?.let(::showWorkoutToast)
            }
        }
    }

    internal val videoThumbBadgeByMediaId: StateFlow<Map<String, com.example.kpkn.screens.workout.design.VideoThumbBadge>>
        get() = videoAnalysisController.videoThumbBadgeByMediaId

    private val videoAnalysisRetry by lazy { WorkoutVideoAnalysisRetry(viewModelScope) }

    internal fun retryVideoAnalysis(mediaId: String) { videoAnalysisRetry.retry(mediaId) }
}

private const val SAVE_FAILED_PREFIX = "No se pudo guardar la serie."

/** Tope de la espera de una serie dictada mientras sus valores vuelan a la tarjeta (v-record: 0,5 s + vuelo escalonado de 1,16 s). */
private const val VOICE_FLIGHT_MAX_MS = 2_000L

/** Cuánto espera la apertura de la sesión antes de declararla fallida y mostrar el error con salida (da margen a un programa recién creado). */
private const val SESSION_LOAD_FAILURE_GRACE_MS = 2_500L
