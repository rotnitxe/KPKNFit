package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.CalibrationDecisionRecord
import com.example.kpkn.data.models.CalibrationScope
import com.example.kpkn.data.models.CalibrationStatus
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.DifficultySignalV2
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.PlannedTechnique
import com.example.kpkn.data.models.RecordedSetPayload
import com.example.kpkn.data.models.RecordedTechniqueStatus
import com.example.kpkn.data.models.SetEntryV2
import com.example.kpkn.data.models.TechniqueType
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.domain.calibration.CalibrationContext
import com.example.kpkn.domain.calibration.CalibrationDecision
import com.example.kpkn.domain.calibration.CalibrationDecisionType
import com.example.kpkn.domain.calibration.CalibrationEligibility
import com.example.kpkn.domain.calibration.CalibrationReferenceSource
import com.example.kpkn.domain.workout.WorkoutPerformanceHomologationEngine
import com.example.kpkn.services.workout.VoiceSetEditPatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutWave4AuditRegressionTest {

    @Test
    fun `P1-05 homologation converts RIR to RPE scale before comparing plannedIntensity`() {
        val baseEntry = SetEntryV2(
            exerciseId = "ex1",
            setIndex = 0,
            loadMode = LoadModeV2.LOAD,
            unitMode = UnitModeV2.REPS,
            plannedTarget = 8.0,
            actualValue = 8.0,
            loggedLoad = 100.0,
            plannedIntensity = 8.0, // planned RIR 2 -> RPE 8.0
            actualIntensity = 2.0,  // reported RIR 2 -> RPE 8.0 (MATCHED)
            contextKey = "ex1::default",
            completedReps = 8,
        )
        val matched = WorkoutPerformanceHomologationEngine.evaluate(
            entry = baseEntry,
            previous = null,
            actualIntensityMode = IntensityMode.RIR,
        )
        assertEquals(DifficultySignalV2.MATCHED, matched.outcome.difficultySignal)

        val easier = WorkoutPerformanceHomologationEngine.evaluate(
            entry = baseEntry.copy(actualIntensity = 4.0), // RIR 4 -> RPE 6.0 <= 7.5
            previous = null,
            actualIntensityMode = IntensityMode.RIR,
        )
        assertEquals(DifficultySignalV2.EASIER, easier.outcome.difficultySignal)

        val harder = WorkoutPerformanceHomologationEngine.evaluate(
            entry = baseEntry.copy(actualIntensity = 0.5), // RIR 0.5 -> RPE 9.5 >= 8.5
            previous = null,
            actualIntensityMode = IntensityMode.RIR,
        )
        assertEquals(DifficultySignalV2.HARDER, harder.outcome.difficultySignal)
    }

    @Test
    fun `P1-06 applyVoiceEditPatch sets originalLoad on LASTRE and clears isFailure when edited to sub-failure RPE`() {
        val payload = RecordedSetPayload(
            exerciseId = "ex1",
            loadInputMode = LoadModeV2.LASTRE,
            unitMode = UnitModeV2.REPS,
            externalLoad = 10.0,
            bodyWeightSnapshot = 80.0,
            completedReps = 8,
            actualIntensityMode = IntensityMode.RPE,
            actualIntensityValue = 10.0,
            reachedFailure = true,
        )
        val original = CompletedSet(
            id = "cs1",
            weight = 90.0,
            originalLoad = null,
            reps = 8,
            rpe = 10.0,
            isFailure = true,
            recordedPayloadV3 = payload,
        )
        val edited = applyVoiceEditPatch(
            original,
            VoiceSetEditPatch(
                weightKg = 15.0,
                intensityValue = 8.0,
                intensityKind = WorkoutVoiceIntensityKind.RPE,
            ),
        )
        assertEquals(95.0, edited.weight, 0.01)
        assertEquals(15.0, edited.originalLoad!!, 0.01)
        assertFalse(edited.isFailure)
        assertEquals(8.0, edited.rpe!!, 0.01)
    }

    @Test
    fun `P1-08 per-side stacked technique status distinguishes left and right sides`() {
        val exercise = Exercise(
            id = "ex1",
            name = "Curl mancuerna",
            isUnilateral = true,
            sets = listOf(
                ExerciseSet(
                    id = "s1",
                    plannedIntensityTechniques = listOf(PlannedTechnique(id = "pt1", type = TechniqueType.DROP_SET)),
                ),
            ),
        )
        val completed = mapOf(
            "ex1_0_L" to CompletedSet(
                id = "cL",
                weight = 14.0,
                reps = 10,
                side = "left",
                techniqueStatus = RecordedTechniqueStatus.OPEN,
            ),
            "ex1_0_R" to CompletedSet(
                id = "cR",
                weight = 14.0,
                reps = 10,
                side = "right",
                techniqueStatus = RecordedTechniqueStatus.COMPLETED,
            ),
        )
        assertTrue(isStackedTechniqueStillOpen(exercise, 0, completed, "left"))
        assertFalse(isStackedTechniqueStillOpen(exercise, 0, completed, "right"))
    }

    @Test
    fun `P1-12 mergeLiveMutation preserves calibrationDecisions field updates`() {
        val record = CalibrationDecisionRecord(
            id = "dec1",
            sourceSetId = "cs1",
            sessionLogId = "log1",
            exerciseName = "Press",
            decision = CalibrationDecision(
                sourceSetId = "cs1",
                exerciseId = "ex1",
                context = CalibrationContext(configurationId = "cfg1", equipmentKey = "default"),
                capacityKg = 100.0,
                referenceKg = 95.0,
                referenceSource = CalibrationReferenceSource.HISTORY,
                ratio = 1.05,
                factor = 1.05,
                type = CalibrationDecisionType.RAISE,
                affectedSets = emptyList(),
                eligibility = CalibrationEligibility.OK,
                reason = "Test",
                note = null,
                scope = CalibrationScope.SESSION,
                effectiveRepsToFailure = 8,
            ),
            status = CalibrationStatus.SUPERSEDED,
            createdAt = 1_000L,
        )
        val base = WorkoutUiState()
        val candidate = base.copy(calibrationDecisions = listOf(record))
        val merged = mergeCommittedLiveMutation(base = base, candidate = candidate, current = base)
        assertEquals(listOf(record), merged.calibrationDecisions)
    }
}
