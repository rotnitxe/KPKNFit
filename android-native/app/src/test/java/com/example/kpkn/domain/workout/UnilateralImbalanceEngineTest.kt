package com.example.kpkn.domain.workout

import com.example.kpkn.data.models.BodyMetric
import com.example.kpkn.data.models.BodyObservation
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.UnilateralMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UnilateralImbalanceEngineTest {

    private val nowMs = 1_760_000_000_000L

    private fun unilateralExercise(name: String = "Extensión de Cuádriceps"): Exercise = Exercise(
        id = "ex1",
        name = name,
        unilateralMode = UnilateralMode.UNILATERAL_PAIRED,
        sets = listOf(ExerciseSet(id = "s1", targetReps = 10)),
    )

    private fun bodyObs(metric: BodyMetric, valueCm: Double, ageDays: Long = 5L): BodyObservation = BodyObservation(
        id = "${metric.name}_$ageDays",
        metric = metric,
        valueSi = valueCm,
        unitSi = "cm",
        timestampEpochMs = nowMs - ageDays * 24L * 60L * 60L * 1000L,
    )

    @Test
    fun performanceAsymmetryAloneFlagsLaggingSide() {
        val report = UnilateralImbalanceEngine.detectUnilateralImbalance(
            exercise = unilateralExercise(),
            completedSets = mapOf(
                "ex1_0_L" to CompletedSet(id = "l", reps = 8, weight = 50.0),
                "ex1_0_R" to CompletedSet(id = "r", reps = 11, weight = 50.0),
            ),
            exerciseMuscles = listOf("Cuádriceps"),
            bodyObservations = emptyList(),
            nowEpochMs = nowMs,
        )

        assertNotNull(report)
        assertEquals(ImbalanceSide.LEFT, report!!.laggingSide)
        assertEquals(ImbalanceSide.RIGHT, report.dominantSide)
        assertEquals(ImbalanceSource.PERFORMANCE, report.source)
    }

    @Test
    fun bodyCircumferenceAsymmetryAloneSurfacesForRelevantMuscle() {
        val report = UnilateralImbalanceEngine.detectUnilateralImbalance(
            exercise = unilateralExercise(),
            completedSets = emptyMap(),
            exerciseMuscles = listOf("Cuádriceps"),
            bodyObservations = listOf(
                bodyObs(BodyMetric.THIGH_LEFT, 58.0),
                bodyObs(BodyMetric.THIGH_RIGHT, 60.2),
            ),
            nowEpochMs = nowMs,
        )

        assertNotNull(report)
        assertEquals(ImbalanceSide.LEFT, report!!.laggingSide)
        assertEquals(ImbalanceSource.BODY_MEASUREMENT, report.source)
        assertNotNull(report.bodyEvidence)
        assertEquals("Muslo", report.bodyEvidence!!.segmentLabel)
    }

    @Test
    fun combinedPerformanceAndBodyAsymmetryReportsBothSources() {
        val report = UnilateralImbalanceEngine.detectUnilateralImbalance(
            exercise = unilateralExercise("Curl de Bíceps con Mancuerna"),
            completedSets = mapOf(
                "ex1_0_L" to CompletedSet(id = "l", reps = 10, weight = 14.0),
                "ex1_0_R" to CompletedSet(id = "r", reps = 6, weight = 14.0),
            ),
            exerciseMuscles = listOf("Bíceps"),
            bodyObservations = listOf(
                bodyObs(BodyMetric.ARM_LEFT, 39.5),
                bodyObs(BodyMetric.ARM_RIGHT, 37.8),
            ),
            nowEpochMs = nowMs,
        )

        assertNotNull(report)
        assertEquals(ImbalanceSide.RIGHT, report!!.laggingSide)
        assertEquals(ImbalanceSource.BOTH, report.source)
        assertEquals("Brazo", report.bodyEvidence!!.segmentLabel)
    }

    @Test
    fun balancedSidesAndStaleMeasurementsReturnNull() {
        val staleLeft = bodyObs(BodyMetric.THIGH_LEFT, 55.0, ageDays = 200L)
        val staleRight = bodyObs(BodyMetric.THIGH_RIGHT, 61.0, ageDays = 200L)
        val staleReport = UnilateralImbalanceEngine.detectUnilateralImbalance(
            exercise = unilateralExercise(),
            completedSets = mapOf(
                "ex1_0_L" to CompletedSet(id = "l", reps = 10, weight = 50.0),
                "ex1_0_R" to CompletedSet(id = "r", reps = 10, weight = 50.0),
            ),
            exerciseMuscles = listOf("Cuádriceps"),
            bodyObservations = listOf(staleLeft, staleRight),
            nowEpochMs = nowMs,
        )
        assertNull(staleReport)

        val minorDiffReport = UnilateralImbalanceEngine.detectUnilateralImbalance(
            exercise = unilateralExercise(),
            completedSets = emptyMap(),
            exerciseMuscles = listOf("Cuádriceps"),
            bodyObservations = listOf(
                bodyObs(BodyMetric.THIGH_LEFT, 60.0),
                bodyObs(BodyMetric.THIGH_RIGHT, 60.6),
            ),
            nowEpochMs = nowMs,
        )
        assertNull(minorDiffReport)
    }
}
