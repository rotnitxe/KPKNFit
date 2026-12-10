package com.example.kpkn.screens.workout.swarm

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import com.example.kpkn.BuildConfig
import com.example.kpkn.MainActivity
import com.example.kpkn.data.db.KpknDatabase
import com.example.kpkn.data.db.dbJson
import com.example.kpkn.data.db.toEntity
import com.example.kpkn.data.db.toOngoingWorkoutState
import com.example.kpkn.data.db.toWorkoutLog
import com.example.kpkn.data.models.Block
import com.example.kpkn.data.models.BodyMetric
import com.example.kpkn.data.models.BodyMetricSource
import com.example.kpkn.data.models.BodyObservation
import com.example.kpkn.data.models.BodyObservationMethod
import com.example.kpkn.data.models.BodyObservationQuality
import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.InvolvedMuscle
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.Macrocycle
import com.example.kpkn.data.models.Mesocycle
import com.example.kpkn.data.models.MuscleRole
import com.example.kpkn.data.models.PlannedTechnique
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.ProgramWeek
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SetPurpose
import com.example.kpkn.data.models.TechniqueType
import com.example.kpkn.data.models.TrainingMode
import com.example.kpkn.data.models.UnilateralMode
import com.example.kpkn.data.models.UnilateralSideOrder
import com.example.kpkn.data.models.UnilateralTarget
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.data.repository.BodyProgressRepository
import com.example.kpkn.data.repository.CompetitionRepository
import com.example.kpkn.data.repository.NutritionRepository
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.data.repository.SharedExerciseLoadReferenceRepository
import com.example.kpkn.data.repository.VideoAnalysisRepository
import com.example.kpkn.data.repository.WorkoutMediaRepository
import com.example.kpkn.data.repository.WorkoutVoiceHistoryRepository
import com.example.kpkn.screens.workout.WorkoutUiState
import com.example.kpkn.screens.workout.WorkoutViewModel
import com.example.kpkn.services.workout.ActiveWorkoutHolder
import com.example.kpkn.services.workout.WorkoutVoiceRuntime
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

internal object SwarmContract {
    const val BENCH_ID = "swarm-ex-bench"
    const val UNI_ID = "swarm-ex-uni"
    const val TECH_ID = "swarm-ex-tech"
    const val REPLACE_ID = "swarm-ex-replace"
}

internal class SwarmFixtureContext(
    base: Context,
    private val suffix: String,
) : ContextWrapper(base) {
    private val prefNames = linkedSetOf<String>()

    override fun getApplicationContext(): Context = this

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
        val isolated = "qa-swarm-$suffix-$name"
        synchronized(prefNames) { prefNames += isolated }
        return baseContext.getSharedPreferences(isolated, mode)
    }

    fun clearOwnPreferences() {
        synchronized(prefNames) {
            prefNames.toList().also { prefNames.clear() }
        }.forEach(baseContext::deleteSharedPreferences)
    }
}

internal class SwarmHarness(
    val suffix: String = InstrumentationRegistry.getArguments().getString("qaSwarmId") ?: System.nanoTime().toString(),
    val processDeathMode: String = InstrumentationRegistry.getArguments().getString("qaSwarmMode").orEmpty(),
) {
    val programId = "qa-swarm-prog-$suffix"
    val pastSessionId = "qa-swarm-past-$suffix"
    val sessionId = "qa-swarm-live-$suffix"
    val futureSessionId = "qa-swarm-future-$suffix"
    val pastLogId = "qa-swarm-past-log-$suffix"
    val databaseName = "qa-swarm-$suffix.db"

    lateinit var fixtureContext: SwarmFixtureContext
        private set
    lateinit var repository: ProgramRepository
        private set
    private var launchedActivity: MainActivity? = null
    private var originalLaunchIntent: Intent? = null
    private var pendingReopenSessionId: String? = null
    private var pendingReopenBlock: (suspend (KpknDatabase, List<WorkoutLog>) -> Unit)? = null
    private var testBodyFailed: Boolean = false

    fun scheduleColdReopenVerification(
        expectedSessionId: String = sessionId,
        block: suspend (KpknDatabase, List<WorkoutLog>) -> Unit,
    ) {
        pendingReopenSessionId = expectedSessionId
        pendingReopenBlock = block
    }

    fun createRuleChain(
        compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
        restTimerAutoStartProvider: () -> Boolean = { false },
        activeVmProvider: () -> WorkoutViewModel? = { null },
        expectCleanFinishProvider: () -> Boolean = { false },
        onResetPerTest: () -> Unit = {},
    ): RuleChain {
        val fixtureRule = object : ExternalResource() {
            override fun before() {
                pendingReopenSessionId = null
                pendingReopenBlock = null
                testBodyFailed = false
                onResetPerTest()
                setUp(restTimerAutoStart = restTimerAutoStartProvider())
            }

            override fun after() {
                if (processDeathMode == "seed") {
                    closeSingletons()
                    return
                }
                try {
                    closeSingletons()
                    val reopenBlock = pendingReopenBlock
                    if (!testBodyFailed && reopenBlock != null) {
                        reopenDatabaseAndVerifyLog(
                            expectedSessionId = pendingReopenSessionId ?: sessionId,
                            block = reopenBlock,
                        )
                    }
                } finally {
                    closeSingletons()
                    if (::fixtureContext.isInitialized) {
                        fixtureContext.deleteDatabase(databaseName)
                        fixtureContext.clearOwnPreferences()
                    }
                }
            }
        }

        val intentAndWorkoutCleanupRule = object : TestRule {
            override fun apply(base: Statement, description: Description): Statement = object : Statement() {
                override fun evaluate() {
                    var bodyError: Throwable? = null
                    try {
                        base.evaluate()
                    } catch (t: Throwable) {
                        testBodyFailed = true
                        bodyError = t
                        throw t
                    } finally {
                        try {
                            runCatching { runBlocking { WorkoutVoiceRuntime.stopEngineAndAwaitWithoutUiCallback() } }
                            val vm = activeVmProvider() ?: ActiveWorkoutHolder.get()
                            if (processDeathMode == "seed") {
                                vm?.let { runCatching { runBlocking { withTimeout(20_000) { it.flushOngoingForBackgroundAndAwait() } } } }
                            } else if (!expectCleanFinishProvider() && vm != null && vm.uiState.value.session?.id == sessionId && !vm.uiState.value.wasCancelled) {
                                runCatching {
                                    InstrumentationRegistry.getInstrumentation().runOnMainSync {
                                        vm.cancelWorkout()
                                    }
                                    runBlocking { withTimeout(15_000) { vm.uiState.first { it.wasCancelled } } }
                                }
                            }
                        } catch (cleanupError: Throwable) {
                            if (bodyError != null) bodyError.addSuppressed(cleanupError) else bodyError = cleanupError
                        } finally {
                            val activity = launchedActivity
                            val original = originalLaunchIntent
                            launchedActivity = null
                            originalLaunchIntent = null
                            if (activity != null && original != null) {
                                try {
                                    InstrumentationRegistry.getInstrumentation().runOnMainSync {
                                        if (!activity.isDestroyed) {
                                            activity.intent = Intent(original)
                                        }
                                    }
                                } catch (restoreError: Throwable) {
                                    if (bodyError != null) bodyError.addSuppressed(restoreError) else throw restoreError
                                }
                            }
                        }
                    }
                }
            }
        }

        return RuleChain.outerRule(fixtureRule)
            .around(compose)
            .around(intentAndWorkoutCleanupRule)
    }

    fun setUp(restTimerAutoStart: Boolean = false) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        check(app.packageName == "com.example.kpkn.dbg") {
            "La suite swarm solo puede ejecutarse sobre KPKN Dev (com.example.kpkn.dbg), actual=${app.packageName}"
        }
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        check(info.longVersionCode == BuildConfig.VERSION_CODE.toLong() && info.versionName == BuildConfig.VERSION_NAME) {
            "El APK instalado (${info.versionName}/${info.longVersionCode}) no coincide con BuildConfig (${BuildConfig.VERSION_NAME}/${BuildConfig.VERSION_CODE})."
        }

        fixtureContext = SwarmFixtureContext(app, suffix)
        closeSingletons()
        repository = ProgramRepository.initForTestsWithDatabaseFile(fixtureContext, databaseName)
        setDatabaseSingleton(repository.databaseForTests())

        runBlocking {
            withTimeout(60_000) { repository.isReady.first { it } }
            repository.updateSettings {
                it.copy(
                    onboardingCompleted = true,
                    restTimerAutoStart = restTimerAutoStart,
                    tourSeen = it.tourSeen + setOf("tour-home", "tour-training", "tour-first-workout"),
                )
            }
            withTimeout(15_000) {
                repository.settings.first { s -> s.onboardingCompleted && s.restTimerAutoStart == restTimerAutoStart }
            }

            if (processDeathMode != "resume" && processDeathMode != "cleanup") {
                val addResult = repository.addProgramNow(buildTortureProgram())
                assertTrue("Debe sembrarse el programa de tortura Fase 1", addResult.isSuccess)
                seedBodyAsymmetryObservations()
                seedPastWorkoutLog()
            }
        }
    }

    fun tearDown(activeViewModel: WorkoutViewModel? = null, expectCleanFinish: Boolean = false) {
        runCatching { runBlocking { WorkoutVoiceRuntime.stopEngineAndAwaitWithoutUiCallback() } }
        if (processDeathMode == "seed") {
            activeViewModel?.let { vm ->
                runBlocking { withTimeout(20_000) { vm.flushOngoingForBackgroundAndAwait() } }
            }
            closeSingletons()
            return
        }
        try {
            if (!expectCleanFinish && activeViewModel != null && activeViewModel.uiState.value.session?.id == sessionId && !activeViewModel.uiState.value.wasCancelled) {
                runCatching {
                    InstrumentationRegistry.getInstrumentation().runOnMainSync {
                        activeViewModel.cancelWorkout()
                    }
                    runBlocking { withTimeout(15_000) { activeViewModel.uiState.first { it.wasCancelled } } }
                }
            }
        } finally {
            closeSingletons()
            if (::fixtureContext.isInitialized) {
                fixtureContext.deleteDatabase(databaseName)
                fixtureContext.clearOwnPreferences()
            }
        }
    }

    fun reopenDatabaseAndVerifyLog(
        expectedSessionId: String = sessionId,
        block: suspend (KpknDatabase, List<WorkoutLog>) -> Unit = { _, _ -> },
    ) {
        closeSingletons()
        val reopenedRepo = ProgramRepository.initForTestsWithDatabaseFile(fixtureContext, databaseName)
        val reopenedDb = reopenedRepo.databaseForTests()
        setDatabaseSingleton(reopenedDb)
        try {
            runBlocking {
                withTimeout(60_000) { reopenedRepo.isReady.first { it } }
                assertNull(
                    "ongoing_workout debe seguir null tras cerrar y reabrir Room",
                    reopenedDb.stateDao().getOngoingWorkout(),
                )
                val logs = reopenedDb.workoutLogDao().getAll().mapNotNull { it.toWorkoutLog() }
                assertTrue(
                    "Debe sobrevivir al menos un WorkoutLog de sesión=$expectedSessionId tras reabrir disco",
                    logs.any { it.sessionId == expectedSessionId },
                )
                block(reopenedDb, logs)
            }
        } finally {
            closeSingletons()
        }
    }

    fun launchLiveSession(
        compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
        resumeExisting: Boolean = false,
    ): WorkoutViewModel {
        compose.activityRule.scenario.onActivity { activity ->
            launchedActivity = activity
            if (originalLaunchIntent == null) {
                originalLaunchIntent = Intent(activity.intent)
            }
            activity.startActivity(
                Intent(activity, MainActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .setData(Uri.parse("kpkn://workout/$programId/$sessionId"))
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        compose.waitUntil(45_000) {
            ActiveWorkoutHolder.get()?.uiState?.value?.let {
                it.session?.id == sessionId && !it.isStartingWorkout
            } == true
        }
        val vm = requireNotNull(ActiveWorkoutHolder.get())

        // Wait for animated KpknBrandSplash overlay to disappear so it cannot swallow clicks.
        runCatching {
            compose.waitUntil(15_000) {
                compose.onAllNodesWithContentDescription("KPKN", useUnmergedTree = true)
                    .fetchSemanticsNodes(atLeastOneRootRequired = false)
                    .isEmpty()
            }
        }

        waitUntilWithUiDump(compose, "permissions-skip | readiness-confirm | live-session-route | secondary_pill_avanzado", 35_000) {
            hasTag(compose, "permissions-skip") ||
                hasTag(compose, "readiness-confirm") ||
                hasTag(compose, "live-session-route") ||
                hasTag(compose, "secondary_pill_avanzado")
        }
        if (hasTag(compose, "permissions-skip")) {
            compose.onNodeWithTag("permissions-skip", useUnmergedTree = true).performClick()
            compose.waitUntil(15_000) { !hasTag(compose, "permissions-skip") }
        }
        if (hasTag(compose, "readiness-confirm")) {
            compose.onNodeWithTag("readiness-confirm", useUnmergedTree = true).performClick()
        } else if (!resumeExisting) {
            waitUntilWithUiDump(compose, "readiness-confirm | live-session-route | secondary_pill_avanzado", 25_000) {
                hasTag(compose, "readiness-confirm") ||
                    hasTag(compose, "live-session-route") ||
                    hasTag(compose, "secondary_pill_avanzado")
            }
            if (hasTag(compose, "readiness-confirm")) {
                compose.onNodeWithTag("readiness-confirm", useUnmergedTree = true).performClick()
            }
        }

        waitUntilWithUiDump(compose, "live-session-route | secondary_pill_avanzado", 30_000) {
            hasTag(compose, "live-session-route") || hasTag(compose, "secondary_pill_avanzado")
        }
        assertEquals(programId, vm.uiState.value.programId)
        assertEquals(sessionId, repository.ongoingWorkout.value?.session?.id)
        return vm
    }

    private fun waitUntilWithUiDump(
        compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
        description: String,
        timeoutMs: Long,
        condition: () -> Boolean,
    ) {
        try {
            compose.waitUntil(timeoutMs, condition)
        } catch (error: Throwable) {
            val vmState = ActiveWorkoutHolder.get()?.uiState?.value
            val visibleUi = runCatching {
                compose.onAllNodes(SemanticsMatcher("all") { true }, useUnmergedTree = true)
                    .fetchSemanticsNodes(atLeastOneRootRequired = false)
                    .flatMap { node ->
                        val tag = node.config.getOrNull(SemanticsProperties.TestTag).orEmpty()
                        val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                        (listOf(tag) + texts).filter(String::isNotBlank)
                    }
                    .distinct()
                    .take(80)
                    .joinToString()
            }.getOrDefault("unavailable")
            throw AssertionError(
                "Timed out waiting for [$description]; session=${vmState?.session?.id}, starting=${vmState?.isStartingWorkout}, " +
                    "program=${vmState?.programId}, visibleUi=$visibleUi",
                error,
            )
        }
    }

    private suspend fun seedBodyAsymmetryObservations() {
        val db = repository.databaseForTests()
        val now = System.currentTimeMillis()
        val left = BodyObservation(
            id = "swarm-body-thigh-left-$suffix",
            metric = BodyMetric.THIGH_LEFT,
            valueSi = 57.5,
            unitSi = "cm",
            timestampEpochMs = now - 60_000L,
            source = BodyMetricSource.MANUAL,
            method = BodyObservationMethod.TAPE,
            quality = BodyObservationQuality.MEASURED,
        )
        val right = BodyObservation(
            id = "swarm-body-thigh-right-$suffix",
            metric = BodyMetric.THIGH_RIGHT,
            valueSi = 59.5,
            unitSi = "cm",
            timestampEpochMs = now - 60_000L,
            source = BodyMetricSource.MANUAL,
            method = BodyObservationMethod.TAPE,
            quality = BodyObservationQuality.MEASURED,
        )
        db.bodyProgressDao().upsertObservations(listOf(left.toEntity(), right.toEntity()))
    }

    private fun seedPastWorkoutLog() {
        val db = repository.databaseForTests().openHelper.writableDatabase
        val pastLog = WorkoutLog(
            id = pastLogId,
            programId = programId,
            sessionId = pastSessionId,
            sessionName = "Sesión Pasada Tortura",
            date = "2026-11-18T10:00:00.000Z",
            durationMinutes = 35,
            totalVolume = 1500.0,
            completedExercises = listOf(
                CompletedExercise(
                    exerciseId = SwarmContract.BENCH_ID,
                    exerciseName = "Press banca QA",
                    sets = listOf(
                        CompletedSet(id = "past-b0", weight = 60.0, reps = 8, rir = 2, setIndex = 0),
                    ),
                ),
            ),
        )
        val entity = pastLog.toEntity()
        db.execSQL(
            "INSERT OR REPLACE INTO workout_logs (id, programId, sessionId, date, data) VALUES (?, ?, ?, ?, ?)",
            arrayOf(entity.id, entity.programId, entity.sessionId, entity.date, entity.data),
        )
    }

    private fun buildTortureProgram(): Program {
        val bench = Exercise(
            id = SwarmContract.BENCH_ID,
            name = "Press banca QA",
            exerciseDbId = "bench-press",
            canonicalExerciseId = "bench-press",
            restTime = 90,
            trainingMode = TrainingMode.REPS,
            trackRom = true,
            effectiveMuscles = listOf(
                InvolvedMuscle("Pectorales", MuscleRole.PRIMARY),
                InvolvedMuscle("Tríceps", MuscleRole.SECONDARY),
            ),
            sets = List(3) { idx ->
                ExerciseSet(
                    id = "bench-set-$idx",
                    targetReps = 8,
                    targetRIR = 2,
                    intensityMode = IntensityMode.RIR,
                    weight = 62.5,
                    loadModeV2 = LoadModeV2.LOAD,
                    unitModeV2 = UnitModeV2.REPS,
                    plannedSlotId = "slot-bench-$idx",
                )
            },
        )

        val uni = Exercise(
            id = SwarmContract.UNI_ID,
            name = "Extensión de cuádriceps unilateral QA",
            exerciseDbId = "leg-extension",
            canonicalExerciseId = "leg-extension",
            restTime = 120,
            trainingMode = TrainingMode.REPS,
            unilateralMode = UnilateralMode.UNILATERAL_PAIRED,
            unilateralSideOrder = UnilateralSideOrder.RIGHT_LEFT,
            restBetweenSidesSeconds = 45,
            effectiveMuscles = listOf(InvolvedMuscle("Cuádriceps", MuscleRole.PRIMARY)),
            sets = List(2) { idx ->
                ExerciseSet(
                    id = "uni-set-$idx",
                    targetReps = 10,
                    targetRIR = 2,
                    intensityMode = IntensityMode.RIR,
                    weight = 35.0,
                    loadModeV2 = LoadModeV2.LOAD,
                    unitModeV2 = UnitModeV2.REPS,
                    leftTarget = UnilateralTarget(targetReps = 10, targetRIR = 2, weight = 35.0),
                    rightTarget = UnilateralTarget(targetReps = 10, targetRIR = 2, weight = 35.0),
                    plannedSlotId = "slot-uni-$idx",
                )
            },
        )

        val tech = Exercise(
            id = SwarmContract.TECH_ID,
            name = "Curl bíceps técnicas QA",
            exerciseDbId = "barbell-curl",
            canonicalExerciseId = "barbell-curl",
            restTime = 90,
            trainingMode = TrainingMode.REPS,
            effectiveMuscles = listOf(InvolvedMuscle("Bíceps", MuscleRole.PRIMARY)),
            sets = listOf(
                ExerciseSet(
                    id = "tech-set-drop",
                    targetReps = 10,
                    targetRIR = 1,
                    intensityMode = IntensityMode.RIR,
                    weight = 25.0,
                    isDropSet = true,
                    dropSets = emptyList(),
                    plannedIntensityTechniques = listOf(
                        PlannedTechnique(
                            id = "drop-tech",
                            type = TechniqueType.DROP_SET,
                            params = mapOf("count" to "2"),
                        ),
                    ),
                    loadModeV2 = LoadModeV2.LOAD,
                    unitModeV2 = UnitModeV2.REPS,
                    plannedSlotId = "slot-tech-0",
                ),
                ExerciseSet(
                    id = "tech-set-rp",
                    targetReps = 10,
                    targetRIR = 1,
                    intensityMode = IntensityMode.RIR,
                    weight = 25.0,
                    isRestPause = true,
                    restPauses = emptyList(),
                    plannedIntensityTechniques = listOf(
                        PlannedTechnique(
                            id = "rp-tech",
                            type = TechniqueType.REST_PAUSE,
                            params = mapOf("count" to "2", "pauseSeconds" to "4"),
                        ),
                    ),
                    loadModeV2 = LoadModeV2.LOAD,
                    unitModeV2 = UnitModeV2.REPS,
                    plannedSlotId = "slot-tech-1",
                ),
                ExerciseSet(
                    id = "tech-set-amrap",
                    targetReps = 8,
                    amrapMinimumReps = 8,
                    purpose = SetPurpose.AMRAP,
                    targetRIR = 1,
                    intensityMode = IntensityMode.RIR,
                    weight = 20.0,
                    loadModeV2 = LoadModeV2.LOAD,
                    unitModeV2 = UnitModeV2.REPS,
                    plannedSlotId = "slot-tech-2",
                ),
            ),
        )

        val replaceEx = Exercise(
            id = SwarmContract.REPLACE_ID,
            name = "Sentadilla trasera QA",
            exerciseDbId = "back-squat",
            canonicalExerciseId = "back-squat",
            restTime = 120,
            trainingMode = TrainingMode.REPS,
            effectiveMuscles = listOf(
                InvolvedMuscle("Cuádriceps", MuscleRole.PRIMARY),
                InvolvedMuscle("Glúteos", MuscleRole.SECONDARY),
            ),
            sets = List(4) { idx ->
                ExerciseSet(
                    id = "replace-set-$idx",
                    targetReps = 6,
                    targetRIR = 2,
                    intensityMode = IntensityMode.RIR,
                    weight = 80.0,
                    loadModeV2 = LoadModeV2.LOAD,
                    unitModeV2 = UnitModeV2.REPS,
                    plannedSlotId = "slot-replace-$idx",
                )
            },
        )

        fun buildSession(id: String, name: String, day: Int) = Session(
            id = id,
            name = name,
            dayOfWeek = day,
            assignedDays = listOf(day),
            exercises = listOf(bench, uni, tech, replaceEx),
            logicalLineageId = "lineage-swarm-$suffix",
        )

        return Program(
            id = programId,
            name = "Programa Tortura Fase 1",
            macrocycles = listOf(
                Macrocycle(
                    id = "macro-$suffix",
                    name = "Macro Swarm",
                    blocks = listOf(
                        Block(
                            id = "block-$suffix",
                            name = "Bloque Swarm",
                            mesocycles = listOf(
                                Mesocycle(
                                    id = "meso-$suffix",
                                    name = "Meso Swarm",
                                    weeks = listOf(
                                        ProgramWeek(
                                            id = "week-1-$suffix",
                                            name = "Semana 1",
                                            sessions = listOf(buildSession(pastSessionId, "Sesión Pasada Tortura", 1)),
                                        ),
                                        ProgramWeek(
                                            id = "week-2-$suffix",
                                            name = "Semana 2",
                                            sessions = listOf(buildSession(sessionId, "Sesión Tortura Fase 1", 3)),
                                        ),
                                        ProgramWeek(
                                            id = "week-3-$suffix",
                                            name = "Semana 3",
                                            sessions = listOf(buildSession(futureSessionId, "Sesión Futura Tortura", 5)),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
    }

    fun closeSingletons() {
        runCatching { BodyProgressRepository.closeInstance() }
        runCatching { CompetitionRepository.closeInstance() }
        runCatching { SharedExerciseLoadReferenceRepository.closeInstance() }
        runCatching { WorkoutVoiceHistoryRepository.closeInstance() }
        runCatching { VideoAnalysisRepository.closeInstance() }
        NutritionRepository.closeInstance()
        WorkoutMediaRepository.closeInstance()
        ProgramRepository.closeInstance()
        KpknDatabase.closeInstance()
        setDatabaseSingleton(null)
    }

    private fun setDatabaseSingleton(database: KpknDatabase?) {
        KpknDatabase::class.java.getDeclaredField("INSTANCE").apply {
            isAccessible = true
        }.set(null, database)
    }
}

internal object LiveSessionInvariantChecker {
    fun assertStepInvariants(
        stepLabel: String,
        uiState: WorkoutUiState,
        repository: ProgramRepository,
        verifyRoomParity: Boolean = false,
    ) {
        val completed = uiState.completedSets
        val ids = completed.values.map { it.id }
        assertEquals(
            "[$stepLabel] No debe haber UUIDs duplicados en completedSets: $ids",
            ids.size,
            ids.distinct().size,
        )

        completed.forEach { (key, set) ->
            assertTrue("[$stepLabel] Peso no finito/negativo en $key: ${set.weight}", set.weight.isFinite() && set.weight >= 0.0)
            assertTrue("[$stepLabel] Reps negativas en $key: ${set.reps}", set.reps >= 0)
            set.timeSeconds?.let { assertTrue("[$stepLabel] timeSeconds negativo en $key: $it", it >= 0) }
            set.rpe?.let { assertTrue("[$stepLabel] RPE fuera de rango en $key: $it", it.isFinite() && it in 0.0..10.0) }
            set.rir?.let { assertTrue("[$stepLabel] RIR fuera de rango en $key: $it", it in 0..15) }
            if (key.endsWith("_L")) {
                assertEquals("[$stepLabel] Clave _L debe guardar side=left ($key)", "left", set.side)
            } else if (key.endsWith("_R")) {
                assertEquals("[$stepLabel] Clave _R debe guardar side=right ($key)", "right", set.side)
            }
        }

        val visibleCount = uiState.session?.allExercises()?.size ?: 0
        if (visibleCount > 0) {
            assertTrue(
                "[$stepLabel] currentExerciseIdx=${uiState.currentExerciseIdx} fuera de rango (0..${visibleCount - 1})",
                uiState.currentExerciseIdx in 0 until visibleCount,
            )
        }

        if (verifyRoomParity) {
            val ongoing = repository.ongoingWorkout.value
            assertNotNull("[$stepLabel] ongoingWorkout en memoria no puede ser null mientras la sesión vive", ongoing)
            assertEquals("[$stepLabel] Desfase de keys entre uiState.completedSets y repository.ongoingWorkout", completed.keys, ongoing!!.completedSets.keys)
            completed.forEach { (k, uiSet) ->
                val repoSet = ongoing.completedSets[k]
                assertEquals("[$stepLabel] ID distinto en $k", uiSet.id, repoSet?.id)
                assertEquals("[$stepLabel] Peso distinto en $k", uiSet.weight, repoSet?.weight ?: -1.0, 0.0001)
                assertEquals("[$stepLabel] Reps distintas en $k", uiSet.reps, repoSet?.reps)
                assertEquals("[$stepLabel] Side distinto en $k", uiSet.side, repoSet?.side)
            }

            val rawEntity = runBlocking { repository.databaseForTests().stateDao().getOngoingWorkout() }
            val persisted = rawEntity?.toOngoingWorkoutState()
            assertNotNull("[$stepLabel] Fila ongoing_workout en SQLite no puede ser null", persisted)
            assertEquals("[$stepLabel] Desfase de keys entre UI y SQLite ongoing_workout", completed.keys, persisted!!.completedSets.keys)
        }
    }
}

internal fun hasTag(
    compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
    tag: String,
): Boolean = compose.onAllNodesWithTag(tag, useUnmergedTree = true)
    .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

internal fun hasText(
    compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
    text: String,
    substring: Boolean = false,
): Boolean = compose.onAllNodesWithText(text, substring = substring, useUnmergedTree = true)
    .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

internal fun frontNodeWithTag(
    compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
    tag: String,
): SemanticsNodeInteraction = selectFrontNode(compose, hasTestTag(tag), "tag=$tag")

internal fun frontNodeWithContentDescription(
    compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
    label: String,
): SemanticsNodeInteraction = selectFrontNode(compose, hasContentDescription(label), "desc=$label")

private fun selectFrontNode(
    compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
    matcher: SemanticsMatcher,
    label: String,
): SemanticsNodeInteraction {
    var chosenId: Int? = null
    compose.waitUntil(15_000) {
        val visible = compose.onAllNodes(matcher, useUnmergedTree = true)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .filter { it.boundsInRoot.width > 1f && it.boundsInRoot.height > 1f }
        if (visible.isEmpty()) {
            false
        } else {
            val minTop = visible.minOf { it.boundsInRoot.top }
            chosenId = visible.lastOrNull { kotlin.math.abs(it.boundsInRoot.top - minTop) <= 2f }?.id
                ?: visible.last().id
            true
        }
    }
    val id = requireNotNull(chosenId) { "No se encontró nodo frontal visible para $label" }
    return compose.onNode(
        matcher and SemanticsMatcher("front card node id=$id ($label)") { it.id == id },
        useUnmergedTree = true,
    )
}

internal fun clickTagIfScrollable(
    compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
    tag: String,
) {
    val node = compose.onNodeWithTag(tag, useUnmergedTree = true)
    runCatching {
        if (SemanticsMatcher("scrollable") { true }.matches(node.fetchSemanticsNode())) {
            node.performScrollTo()
        }
    }
    runCatching { node.performScrollTo() }
    node.performClick()
}

internal fun captureSwarmScreenshot(tagName: String) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context = instrumentation.targetContext
    val dir = context.getExternalFilesDir("swarm-shots")
        ?: File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "swarm-shots")
    dir.mkdirs()
    val safeName = tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    val outFile = File(dir, "$safeName.png")
    val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
    try {
        outFile.outputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
        }
    } finally {
        bitmap.recycle()
    }
}

internal fun dismissRestIfRunning(
    compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>,
    vm: WorkoutViewModel,
) {
    compose.waitForIdle()
    if (vm.uiState.value.isRestTimerRunning) {
        compose.runOnUiThread { vm.stopRestTimer() }
        compose.waitUntil(10_000) {
            !vm.uiState.value.isRestTimerRunning && !hasTag(compose, "rest-fullscreen")
        }
    }
}
