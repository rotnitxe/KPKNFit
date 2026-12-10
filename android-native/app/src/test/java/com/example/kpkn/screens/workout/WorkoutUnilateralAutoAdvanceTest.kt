package com.example.kpkn.screens.workout

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.kpkn.data.db.KpknDatabase
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.OngoingWorkoutState
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.UnilateralMode
import com.example.kpkn.data.models.UnilateralSideOrder
import com.example.kpkn.data.models.UnilateralTarget
import com.example.kpkn.data.models.WorkoutFeatureFlags
import com.example.kpkn.data.repository.ProgramRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutUnilateralAutoAdvanceTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val owner = CoroutineScope(SupervisorJob() + dispatcher)
    private lateinit var repository: ProgramRepository
    private lateinit var persistence: WorkoutPersistenceController
    private lateinit var recorder: WorkoutSetRecorder
    private lateinit var state: WorkoutUiState
    private var nextSetCalls = 0
    private var restCalls = 0

    private fun unilateralSession(restBetweenSidesSeconds: Int): Session = Session(
        id = "uni-session",
        name = "Unilateral QA",
        exercises = listOf(
            Exercise(
                id = "ext",
                name = "Extensión de Cuádriceps",
                unilateralMode = UnilateralMode.UNILATERAL_PAIRED,
                unilateralSideOrder = UnilateralSideOrder.RIGHT_LEFT,
                restBetweenSidesSeconds = restBetweenSidesSeconds,
                restTime = 120,
                sets = listOf(
                    ExerciseSet(
                        id = "s1",
                        targetReps = 8,
                        loadModeV2 = LoadModeV2.LOAD,
                        leftTarget = UnilateralTarget(targetReps = 8),
                        rightTarget = UnilateralTarget(targetReps = 8),
                    ),
                    ExerciseSet(
                        id = "s2",
                        targetReps = 8,
                        loadModeV2 = LoadModeV2.LOAD,
                        leftTarget = UnilateralTarget(targetReps = 8),
                        rightTarget = UnilateralTarget(targetReps = 8),
                    ),
                ),
            ),
        ),
    )

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        repository = ProgramRepository.initForTests(context)
        withTimeout(10_000) { repository.isReady.first { it } }
        repository.resetAllStateSync()
    }

    @After
    fun tearDown() {
        owner.cancel()
        ProgramRepository.closeInstance()
        KpknDatabase.closeInstance()
        Dispatchers.resetMain()
    }

    private fun startWith(session: Session) = runBlocking {
        nextSetCalls = 0
        restCalls = 0
        repository.startWorkout(OngoingWorkoutState(programId = "", session = session, startTime = 100L))
        state = WorkoutUiState(
            session = session,
            startTimeMs = 100L,
            activeStepKey = "ext_0_R",
            currentSetIdx = 0,
            featureFlags = WorkoutFeatureFlags(
                workoutV2Homologation = false,
                workoutV2LoadModes = false,
                workoutV3UnifiedFlow = false,
            ),
        )
        persistence = WorkoutPersistenceController(
            scope = owner,
            programId = "",
            sessionId = session.id,
            getState = { state },
            visibleExercises = { it.session!!.exercises },
            writeOngoing = repository::updateOngoingWorkoutAndFlush,
            persistDispatcher = dispatcher,
            publishDispatcher = dispatcher,
        )
        val gate = WorkoutRecordingGate()
        val ports = Proxy.newProxyInstance(
            WorkoutSetRecorder.Ports::class.java.classLoader,
            arrayOf(WorkoutSetRecorder.Ports::class.java),
        ) { _, method, args ->
            when (method.name) {
                "visibleExercises" -> (args[0] as WorkoutUiState).session!!.exercises
                "activeContextProfile", "inferPlannedIntensity", "computeImbalanceNotice" -> null
                "inferUnitMode" -> UnitModeV2.REPS
                "effectiveLoadModeForExercise" -> LoadModeV2.LOAD
                "currentBodyWeight" -> 75.0
                "canonicalExerciseKey" -> "ext-canonical"
                "inferPlannedTarget" -> 8.0
                "sessionForActiveMode" -> args[0]
                "adjustRestTimeForPace" -> args[0]
                "workoutStepPositions" -> {
                    val s = args[0] as WorkoutUiState
                    WorkoutStepRules.buildWorkingPositions(s.session!!, s.session!!.allExercises(), s.omittedSetKeys)
                }
                "nextIncompleteStepAfter" -> {
                    val s = args[0] as WorkoutUiState
                    val steps = WorkoutStepRules.buildWorkingPositions(s.session!!, s.session!!.allExercises(), s.omittedSetKeys)
                    val curIdx = steps.indexOfFirst { it.stepKey == s.activeStepKey }
                    steps.drop((curIdx + 1).coerceAtLeast(0)).firstOrNull { step ->
                        val sideSuffix = when (step.side) {
                            "left" -> "_L"
                            "right" -> "_R"
                            else -> ""
                        }
                        "${step.exerciseId}_${step.setIndex}$sideSuffix" !in s.completedSets
                    }
                }
                "persistOngoingStateAndAwait" -> runBlocking {
                    @Suppress("UNCHECKED_CAST")
                    persistence.persistAndAwait(args[0] as WorkoutUiState, args[1] as () -> Unit)
                }
                "selectWorkoutStep" -> {
                    val stepKey = args[0] as String
                    val parsed = parseCompletedSetKey(stepKey)
                    state = state.copy(
                        activeStepKey = stepKey,
                        currentSetIdx = parsed?.setIdx ?: state.currentSetIdx,
                    )
                    Unit
                }
                "nextSet" -> { nextSetCalls++; Unit }
                "startRestTimer" -> { restCalls++; Unit }
                else -> Unit
            }
        } as WorkoutSetRecorder.Ports

        recorder = WorkoutSetRecorder(
            tryStartRecording = gate::tryStart,
            finishRecording = gate::finish,
            evaluatedContextKeys = mutableSetOf(),
            repository = repository,
            scope = owner,
            getState = { state },
            updateState = { transform -> state = transform(state) },
            ports = ports,
        )
    }

    @Test
    fun recordingSideOneAutoAdvancesCursorToSideTwoAndInheritsLoadAndRepsWithoutEffort() = runBlocking {
        startWith(unilateralSession(restBetweenSidesSeconds = 0))

        val res1 = recorder.record(
            weight = 60.0,
            value = 8.0,
            intensity = 2.0,
            side = "right",
            loadMode = LoadModeV2.LASTRE,
            unitMode = UnitModeV2.REPS,
        )

        assertEquals(RecordSetResult.Created("ext_0_R"), res1)
        assertEquals("ext_0_L", state.activeStepKey)
        assertEquals(0, state.currentSetIdx)
        assertEquals(0, nextSetCalls)

        val inheritedDraft = state.setDrafts["ext_0_L"]
        assertEquals("60", inheritedDraft?.weightText)
        assertEquals("8", inheritedDraft?.valueText)
        assertEquals(LoadModeV2.LASTRE, inheritedDraft?.loadMode)
        assertNull("LV8: nunca preseleccionar esfuerzo en Lado 2", inheritedDraft?.intensityText)
        assertFalse(inheritedDraft?.reachedFailure ?: true)

        val res2 = recorder.record(
            weight = 60.0,
            value = 8.0,
            intensity = 2.0,
            side = "left",
            loadMode = LoadModeV2.LASTRE,
            unitMode = UnitModeV2.REPS,
        )

        assertEquals(RecordSetResult.Created("ext_0_L"), res2)
        assertEquals("ext_1_R", state.activeStepKey)
    }

    @Test
    fun betweenSidesRestStillAdvancesCursorToSideTwoSoDismissingNeverBouncesToSideOne() = runBlocking {
        startWith(unilateralSession(restBetweenSidesSeconds = 25))

        val res1 = recorder.record(
            weight = 55.0,
            value = 10.0,
            intensity = 8.0,
            side = "right",
            loadMode = LoadModeV2.LOAD,
            unitMode = UnitModeV2.REPS,
        )

        assertEquals(RecordSetResult.Created("ext_0_R"), res1)
        assertEquals(1, restCalls)
        assertEquals("ext_0_L", state.activeStepKey)
        assertEquals("55", state.setDrafts["ext_0_L"]?.weightText)
        assertEquals("10", state.setDrafts["ext_0_L"]?.valueText)
        assertNull(state.setDrafts["ext_0_L"]?.intensityText)
    }
}
