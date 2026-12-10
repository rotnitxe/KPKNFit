package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.Block
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.Macrocycle
import com.example.kpkn.data.models.Mesocycle
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.ProgramWeek
import com.example.kpkn.data.models.ReplacementPersistenceScopeV2
import com.example.kpkn.data.models.RomScaleMode
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SupersetGroup
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.WeekVariant
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.domain.exercises.resolvedCanonicalExerciseId
import com.example.kpkn.domain.workout.RomTargetCatalog
import com.example.kpkn.domain.workout.WorkoutTagResolver
import com.example.kpkn.screens.sessioneditor.CatalogSupersetConfig
import com.example.kpkn.testsupport.RoomTestRule
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class TagAndSessionPersistenceAuditTest {

    @get:Rule
    val roomRule = RoomTestRule()

    private var structuralFixture: StructuralControllerFixture? = null

    @After
    fun tearDown() {
        if (structuralFixture != null) {
            StructuralControllerFixture.close()
            structuralFixture = null
        }
    }

    @Test
    fun pendingStructuralChangesRoundtripViaKotlinxSerialization() {
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val ex = Exercise(id = "ex1", name = "Press Banca", sets = listOf(ExerciseSet(id = "s0", targetReps = 8)))
        val payload: List<PendingStructuralChange> = listOf(
            PendingStructuralChange.AddExercise(
                afterExerciseId = "",
                newExerciseId = "ex1",
                newExerciseName = "Press Banca",
                newExerciseTemplate = ex,
            ),
            PendingStructuralChange.SetExerciseRom(
                exerciseId = "ex1",
                trackRom = true,
                plannedRom = RomTargetCatalog.defaultForMode(RomScaleMode.PERCENT),
                targetExercise = LiveExerciseSlotIdentity.from(ex),
            ),
            PendingStructuralChange.UpdateExercisePrescription(
                exerciseId = "ex1",
                exerciseName = "Press Banca",
                targetExercise = LiveExerciseSlotIdentity.from(ex),
                setDeltas = emptyList(),
                activeMode = WeekVariant.A,
                sourceLogicalLineageId = "plan:p1:b0:s0",
                exerciseBefore = ExerciseLevelPrescriptionSnapshot.from(ex),
                exerciseAfter = ExerciseLevelPrescriptionSnapshot.from(ex.copy(restTime = 120, trackRom = true)),
                setOrderIds = listOf("s0"),
            ),
            PendingStructuralChange.AddSuperset(
                groupId = "g1",
                afterExerciseId = "ex1",
                newExerciseIds = listOf("ex1", "ex2"),
                newExerciseNames = listOf("Press Banca", "Remo"),
                supersetConfig = CatalogSupersetConfig(rounds = 3),
                group = SupersetGroup(id = "g1", exerciseOrder = listOf("ex1", "ex2")),
                addedExercises = listOf(ex.copy(id = "ex2", name = "Remo")),
            ),
        )

        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<List<PendingStructuralChange>>(encoded)
        assertEquals(4, decoded.size)
        assertTrue(decoded[0] is PendingStructuralChange.AddExercise)
        assertTrue(decoded[1] is PendingStructuralChange.SetExerciseRom)
        val rom = decoded[1] as PendingStructuralChange.SetExerciseRom
        assertNotNull(rom.targetExercise)
        val upd = decoded[2] as PendingStructuralChange.UpdateExercisePrescription
        assertEquals(120, upd.exerciseAfter?.restTime)
        val sup = decoded[3] as PendingStructuralChange.AddSuperset
        assertEquals(1, sup.addedExercises.size)
    }

    @Test
    fun crossBlockLineageExerciseLevelPrescriptionAndRomPropagateToFutureBlocks() {
        val setId0 = "slot-set-0"
        val sourceEx = Exercise(
            id = "src-ex",
            name = "Press Banca",
            exerciseDbId = "bench_press",
            catalogConfigurationId = "bench_press__barbell",
            restTime = 90,
            trackRom = false,
            sets = listOf(
                ExerciseSet(
                    id = "s-src-0",
                    plannedSlotId = setId0,
                    targetReps = 8,
                    weight = 80.0,
                    loadModeV2 = LoadModeV2.LOAD,
                    unitModeV2 = UnitModeV2.REPS,
                ),
            ),
        )
        val futureEx = sourceEx.copy(
            id = "fut-ex",
            sets = listOf(
                ExerciseSet(
                    id = "s-fut-0",
                    plannedSlotId = setId0,
                    targetReps = 8,
                    weight = 80.0,
                    loadModeV2 = LoadModeV2.LOAD,
                    unitModeV2 = UnitModeV2.REPS,
                ),
            ),
        )
        val s1 = Session(id = "sess-b0", name = "Push", logicalLineageId = "plan:p1:b0:d1:0", exercises = listOf(sourceEx))
        val s2 = Session(id = "sess-b1", name = "Push", logicalLineageId = "plan:p1:b1:d1:0", exercises = listOf(futureEx))
        val program = Program(
            id = "prog-cross-block",
            name = "Bloques",
            macrocycles = listOf(
                Macrocycle(
                    id = "m",
                    name = "Macro",
                    blocks = listOf(
                        Block(
                            id = "b0",
                            name = "B1",
                            mesocycles = listOf(Mesocycle(id = "ms0", name = "M1", weeks = listOf(ProgramWeek(id = "w0", name = "W1", sessions = listOf(s1))))),
                        ),
                        Block(
                            id = "b1",
                            name = "B2",
                            mesocycles = listOf(Mesocycle(id = "ms1", name = "M2", weeks = listOf(ProgramWeek(id = "w1", name = "W2", sessions = listOf(s2))))),
                        ),
                    ),
                ),
            ),
        )
        val rom = RomTargetCatalog.defaultForMode(RomScaleMode.PERCENT)
        val change = PendingStructuralChange.UpdateExercisePrescription(
            exerciseId = sourceEx.id,
            exerciseName = sourceEx.name,
            targetExercise = LiveExerciseSlotIdentity.from(sourceEx, s1),
            setDeltas = emptyList(),
            activeMode = WeekVariant.A,
            sourceLogicalLineageId = s1.logicalLineageId,
            exerciseBefore = ExerciseLevelPrescriptionSnapshot.from(sourceEx),
            exerciseAfter = ExerciseLevelPrescriptionSnapshot.from(sourceEx.copy(restTime = 150, trackRom = true, plannedRom = rom)),
        )
        val romChange = PendingStructuralChange.SetExerciseRom(
            exerciseId = sourceEx.id,
            trackRom = true,
            plannedRom = rom,
            targetExercise = LiveExerciseSlotIdentity.from(sourceEx, s1),
        )
        val fx = StructuralControllerFixture.open(
            WorkoutUiState(
                session = s1,
                programId = program.id,
                weekId = "w0",
                pendingStructuralChanges = listOf(change, romChange),
                pendingStructuralPersistence = change,
            ),
            programId = program.id,
        )
        structuralFixture = fx
        runBlocking {
            fx.repository.addProgramNow(program).getOrThrow()
            fx.controller.commitAllPendingStructuralChanges(ReplacementPersistenceScopeV2.PERMANENT)
            fx.controller.awaitPendingPersistence()
        }
        val persisted = fx.repository.getProgramById(program.id)!!
        val b0Ex = persisted.macrocycles.single().blocks[0].mesocycles.single().weeks.single().sessions.single().exercises.single()
        val b1Ex = persisted.macrocycles.single().blocks[1].mesocycles.single().weeks.single().sessions.single().exercises.single()
        assertEquals(150, b0Ex.restTime)
        assertEquals(150, b1Ex.restTime)
        assertTrue(b1Ex.trackRom)
        assertTrue(fx.state.pendingStructuralChanges.isEmpty())
    }

    @Test
    fun freshHydrationPrefersNonDefaultTagAndDoesNotClobberOwnsUntaggedHistory() {
        val canonicalKey = "hip_thrust__machine"
        val customTag = WorkoutTagResolver.withNormalized(
            WorkoutTag(
                id = "11111111-1111-4111-8111-111111111111",
                name = "BodyTone",
                exerciseKey = canonicalKey,
                isDefault = false,
                ownsUntaggedHistory = true,
                lastUsedAtIso = "2026-10-10T10:00:00Z",
            ),
        )
        val defaultTag = WorkoutTagResolver.withNormalized(
            WorkoutTag(
                id = "22222222-2222-4222-8222-222222222222",
                name = WorkoutTagResolver.DEFAULT_TAG_NAME,
                exerciseKey = canonicalKey,
                isDefault = true,
                ownsUntaggedHistory = false,
            ),
        )
        val ex = Exercise(
            id = "ex-hip",
            name = "Hip Thrust",
            exerciseDbId = "hip_thrust",
            catalogConfigurationId = canonicalKey,
            workoutTagId = customTag.id,
            sets = listOf(ExerciseSet(id = "s0", targetReps = 5)),
        )
        val s = Session(id = "sess", name = "Glúteo", exercises = listOf(ex))
        val fx = StructuralControllerFixture.open(
            WorkoutUiState(
                session = s,
                userCreatedTags = mapOf(canonicalKey to listOf(customTag, defaultTag)),
                activeTagsByExercise = mapOf(ex.id to listOf(customTag.id)),
                exerciseTags = mapOf(ex.id to customTag.name),
            ),
        )
        structuralFixture = fx
        val nextSession = s.copy(exercises = listOf(ex.copy(workoutTagId = customTag.id)))
        fx.controller.applySessionMutation(nextSession)
        val resolvedDefault = fx.state.userCreatedTags[ex.resolvedCanonicalExerciseId()]
            ?.firstOrNull { it.isDefault }
        if (resolvedDefault != null) {
            assertFalse(
                "Default no debe robar ownsUntaggedHistory cuando una etiqueta personalizada ya es dueña",
                resolvedDefault.ownsUntaggedHistory,
            )
        }
        assertEquals(listOf(customTag.id), fx.state.activeTagsByExercise[ex.id])
    }
}
