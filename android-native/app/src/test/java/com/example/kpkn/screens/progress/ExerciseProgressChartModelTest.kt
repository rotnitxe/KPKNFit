package com.example.kpkn.screens.progress

import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.domain.training.ExerciseProgressMetric
import com.example.kpkn.domain.training.ExerciseProgressPoint
import com.example.kpkn.domain.training.ExerciseProgressReport
import com.example.kpkn.screens.progress.design.charts.EffortDisplayScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExerciseProgressChartModelTest {

    private fun point(
        logId: String,
        date: LocalDate,
        weight: Double,
        reps: Int,
        value: Double = weight,
        isPr: Boolean = false,
        breaksBefore: Boolean = false,
        mode: LoadModeV2 = LoadModeV2.LOAD,
        lineage: String = "cfg:sample|$mode|REPS|reps@$reps",
        higherIsBetter: Boolean = true,
    ): ExerciseProgressPoint = ExerciseProgressPoint(
        logId = logId,
        date = date,
        session = "Full Upper",
        lineage = lineage,
        context = "$reps reps",
        mode = mode,
        unitMode = UnitModeV2.REPS,
        value = value,
        higherIsBetter = higherIsBetter,
        bestSet = CompletedSet(id = "set-$logId-$reps", weight = weight, reps = reps, rir = 2),
        sets = 2,
        explanation = "${weight.toInt()} kg × $reps reps",
        isPr = isPr,
        breaksBefore = breaksBefore,
    )

    @Test
    fun modoTodasConectaConPunteadoAlCambiarRepsYMarcaSoloUnPrAbsoluto() {
        val raw = listOf(
            point("l1", LocalDate.of(2026, 11, 23), 85.0, reps = 4, isPr = true, breaksBefore = false),
            point("l2", LocalDate.of(2026, 11, 25), 65.0, reps = 6, isPr = true, breaksBefore = true),
            point("l3", LocalDate.of(2026, 11, 27), 35.0, reps = 10, isPr = true, breaksBefore = true),
            point("l4", LocalDate.of(2026, 11, 29), 30.0, reps = 12, isPr = true, breaksBefore = true),
            point("l5", LocalDate.of(2026, 12, 1), 50.0, reps = 8, isPr = true, breaksBefore = true),
            point("l6", LocalDate.of(2026, 12, 4), 25.0, reps = 6, isPr = false, breaksBefore = true),
        )
        val report = ExerciseProgressReport(
            choice = null,
            metric = ExerciseProgressMetric.MAX_WEIGHT,
            available = setOf(ExerciseProgressMetric.MAX_WEIGHT),
            points = raw,
            records = emptyList(),
        )

        val projection = ExerciseProgressChartModel.project(report)

        assertEquals(6, projection.points.size)
        // Solo el 85 kg recibe el PR absoluto en el lienzo
        assertEquals(1, projection.points.count { it.isAbsolutePr })
        assertEquals("l1", projection.absolutePrPoint?.sourcePoint?.logId)
        // Los otros PRs de rango se conservan como insignia contextual de tooltip
        assertEquals("PR 6 reps", projection.points[1].repPrBadge)
        // Cambios de rango en modo Todas usan línea discontinua, nunca puntos huérfanos sin trazado
        assertFalse(projection.points[0].dashedFromPrevious)
        assertTrue(projection.points[1].dashedFromPrevious)
        assertTrue(projection.hasDashedContextTransitions)
        // Fechas humanas sin formato ISO
        assertEquals("23 nov → 4 dic", projection.dateRangeLabel)
        assertFalse(projection.dateRangeLabel!!.contains("2026-11"))
        // Opciones de filtro por rango generadas automáticamente
        assertTrue(projection.filterOptions.any { it.key == "ALL" && it.label == "Todas" })
        assertTrue(projection.filterOptions.any { it.key == "reps@6" && it.label == "6 reps" })
    }

    @Test
    fun mediaEsAritmeticaRealYNoPromedioDeExtremos() {
        val raw = listOf(85.0, 65.0, 35.0, 30.0, 50.0, 25.0).mapIndexed { idx, w ->
            point("l$idx", LocalDate.of(2026, 11, 23).plusDays(idx.toLong()), w, reps = 6)
        }
        val report = ExerciseProgressReport(
            choice = null,
            metric = ExerciseProgressMetric.MAX_WEIGHT,
            available = setOf(ExerciseProgressMetric.MAX_WEIGHT),
            points = raw,
            records = emptyList(),
        )

        val projection = ExerciseProgressChartModel.project(report)

        val expectedMean = listOf(85.0, 65.0, 35.0, 30.0, 50.0, 25.0).average() // 48.333...
        assertEquals(expectedMean, projection.trueMean!!, 0.01)
        assertNotEquals(55.0, projection.trueMean!!, 1.0)
        assertEquals("Media: 48,3 kg", projection.trueMeanLabel)
    }

    @Test
    fun filtrarPorRangoDeRepsAislaLaTrayectoriaSinCortes() {
        val raw = listOf(
            point("l1", LocalDate.of(2026, 11, 23), 85.0, reps = 4, isPr = true),
            point("l2", LocalDate.of(2026, 11, 25), 60.0, reps = 6, isPr = true),
            point("l3", LocalDate.of(2026, 12, 1), 65.0, reps = 6, isPr = true),
        )
        val report = ExerciseProgressReport(
            choice = null,
            metric = ExerciseProgressMetric.MAX_WEIGHT,
            available = setOf(ExerciseProgressMetric.MAX_WEIGHT),
            points = raw,
            records = emptyList(),
        )

        val filtered = ExerciseProgressChartModel.project(report, activeFilterKey = "reps@6")

        assertEquals(2, filtered.points.size)
        assertFalse(filtered.hasDashedContextTransitions)
        assertEquals(62.5, filtered.trueMean!!, 0.01)
        assertEquals(5.0, filtered.periodDelta!!, 0.01)
        assertEquals("l3", filtered.absolutePrPoint?.sourcePoint?.logId)
    }

    @Test
    fun esfuerzoConvierteRirARpeConservandoTendenciaYMedia() {
        val raw = listOf(
            point("l1", LocalDate.of(2026, 11, 20), 80.0, reps = 6, value = 2.0, lineage = "cfg|LOAD|REPS"),
            point("l2", LocalDate.of(2026, 11, 27), 80.0, reps = 6, value = 1.0, lineage = "cfg|LOAD|REPS"),
        )
        val report = ExerciseProgressReport(
            choice = null,
            metric = ExerciseProgressMetric.EFFORT,
            available = setOf(ExerciseProgressMetric.EFFORT),
            points = raw,
            records = emptyList(),
        )

        val rirProj = ExerciseProgressChartModel.project(report, effortScale = EffortDisplayScale.RIR)
        val rpeProj = ExerciseProgressChartModel.project(report, effortScale = EffortDisplayScale.RPE)

        assertEquals("RIR", rirProj.unitLabel)
        assertEquals(2.0, rirProj.points[0].displayValue, 0.01)
        assertEquals(-1.0, rirProj.periodDelta!!, 0.01)

        assertEquals("RPE", rpeProj.unitLabel)
        assertEquals(8.0, rpeProj.points[0].displayValue, 0.01)
        assertEquals(9.0, rpeProj.points[1].displayValue, 0.01)
        assertEquals(1.0, rpeProj.periodDelta!!, 0.01)
        assertEquals("Media: 8,5 RPE", rpeProj.trueMeanLabel)
    }

    @Test
    fun modoAsistidoUsaEtiquetaDeAsistenciaYPrEnMenorCarga() {
        val raw = listOf(
            point("l1", LocalDate.of(2026, 11, 20), 45.0, reps = 8, isPr = true, mode = LoadModeV2.ASSISTED, higherIsBetter = false),
            point("l2", LocalDate.of(2026, 11, 27), 35.0, reps = 8, isPr = true, mode = LoadModeV2.ASSISTED, higherIsBetter = false),
        )
        val report = ExerciseProgressReport(
            choice = null,
            metric = ExerciseProgressMetric.MAX_WEIGHT,
            available = setOf(ExerciseProgressMetric.MAX_WEIGHT),
            points = raw,
            records = emptyList(),
        )

        val proj = ExerciseProgressChartModel.project(report)

        assertEquals("kg asistencia ↓", proj.unitLabel)
        assertEquals("l2", proj.absolutePrPoint?.sourcePoint?.logId)
    }
}
