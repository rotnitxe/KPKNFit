package com.example.kpkn.screens.home

import com.example.kpkn.data.models.DailyWellbeingLog
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.data.models.TodaySessionItem
import com.example.kpkn.domain.performance.StrengthModel
import com.example.kpkn.domain.training.ExerciseProgress
import com.example.kpkn.domain.training.insights.MuscleVolumeAccounting
import com.example.kpkn.domain.training.insights.RpeConversion
import com.example.kpkn.domain.training.insights.VolumeLandmarks
import com.example.kpkn.domain.training.insights.VolumeZone
import java.time.LocalDate

/** Una de las cuatro barras del módulo de Inicio. */
data class HomeMetricWeek(
    val label: String,
    val series: Double,
    val tonnage: Double,
    val effort: Double,
    val aboveMrv: Boolean,
    val worstMuscle: String?,
    val worstSets: Double,
)

data class HomeMuscleVolume(val name: String, val sets: Double, val zone: VolumeZone)

/** Último estado de llegada registrado; null si aún no hay ninguno. */
data class HomeReadiness(val sleep: Int?, val energy: Int?, val stress: Int?, val doms: Int?)

data class HomeLiftProgress(
    val exerciseId: String,
    val name: String,
    val estimated1Rm: Double,
    val deltaKg: Double?,
    val points: List<Double> = emptyList(),
    /** Identidad de ExerciseProgress que abre la trayectoria exacta de esta fila. */
    val progressId: String = "",
    val unitLabel: String = "kg",
    val higherIsBetter: Boolean = true,
)

/** Métrica elegida en el control segmentado de Inicio. */
enum class HomeMetric { SERIES, TONNAGE, EFFORT }

data class HomeTrainingMetrics(
    val weeks: List<HomeMetricWeek> = emptyList(),
    val previousWeeks: List<HomeMetricWeek> = emptyList(),
    val topMuscles: List<HomeMuscleVolume> = emptyList(),
    val readiness: HomeReadiness? = null,
    val progress: List<HomeLiftProgress> = emptyList(),
) {
    fun valueOf(week: HomeMetricWeek, metric: HomeMetric): Double = when (metric) {
        HomeMetric.SERIES -> week.series
        HomeMetric.TONNAGE -> week.tonnage
        HomeMetric.EFFORT -> week.effort
    }

    fun valueAt(index: Int, metric: HomeMetric): Double =
        weeks.getOrNull(index)?.let { valueOf(it, metric) } ?: 0.0

    /** Diferencia contra la misma semana del bloque anterior de cuatro. */
    fun deltaAt(index: Int, metric: HomeMetric): Double? {
        val current = weeks.getOrNull(index) ?: return null
        val previous = previousWeeks.getOrNull(index) ?: return null
        val before = valueOf(previous, metric)
        return if (before > 0.0) valueOf(current, metric) - before else null
    }

    fun unitOf(metric: HomeMetric): String = when (metric) {
        HomeMetric.SERIES -> "series"
        HomeMetric.TONNAGE -> "kg"
        HomeMetric.EFFORT -> "u.a."
    }
}

/** Arma lo que pinta Inicio a partir de lo ya registrado. No escribe nada. */
object HomeTrainingMetricsBuilder {
    private const val WeeksShown = 4

    fun build(
        logs: List<WorkoutLog>,
        wellbeing: List<DailyWellbeingLog>,
        todaySessions: List<TodaySessionItem>,
        today: LocalDate = LocalDate.now(),
        nowMs: Long = System.currentTimeMillis(),
    ): HomeTrainingMetrics {
        val starts = MuscleVolumeAccounting.weekStarts(today, WeeksShown * 2)
        val buckets = starts.map { start -> weekBucket(logs, start) }
        val current = buckets.takeLast(WeeksShown)
        val previous = buckets.dropLast(WeeksShown)

        val weeks = current.mapIndexed { index, bucket ->
            HomeMetricWeek(
                label = if (index == WeeksShown - 1) "AHORA" else "S−${WeeksShown - 1 - index}",
                series = bucket.series,
                tonnage = bucket.tonnage,
                effort = bucket.effort,
                aboveMrv = bucket.aboveMrv,
                worstMuscle = bucket.worstMuscle,
                worstSets = bucket.worstSets,
            )
        }
        val previousWeeks = previous.mapIndexed { index, bucket ->
            HomeMetricWeek(
                label = "S−${WeeksShown * 2 - index - 1}",
                series = bucket.series,
                tonnage = bucket.tonnage,
                effort = bucket.effort,
                aboveMrv = bucket.aboveMrv,
                worstMuscle = bucket.worstMuscle,
                worstSets = bucket.worstSets,
            )
        }

        return HomeTrainingMetrics(
            weeks = weeks,
            previousWeeks = previousWeeks,
            topMuscles = MuscleVolumeAccounting.weeklySets(logs, starts.last())
                .map { (muscle, sets) ->
                    HomeMuscleVolume(muscle, (sets * 10).toInt() / 10.0, VolumeLandmarks.zoneFor(muscle, sets))
                }
                .sortedByDescending { it.sets },
            readiness = readinessOf(wellbeing),
            progress = progressOf(logs, today),
        )
    }

    private data class Bucket(
        val series: Double,
        val tonnage: Double,
        val effort: Double,
        val aboveMrv: Boolean,
        val worstMuscle: String?,
        val worstSets: Double,
    )

    private fun weekBucket(logs: List<WorkoutLog>, weekStart: LocalDate): Bucket {
        val weekEnd = weekStart.plusDays(6)
        val inWeek = logs.filter { log ->
            val date = MuscleVolumeAccounting.recordedDate(log)
            date != null && !date.isBefore(weekStart) && !date.isAfter(weekEnd)
        }
        var series = 0.0
        var tonnage = 0.0
        var effort = 0.0
        inWeek.forEach { log ->
            series += com.example.kpkn.domain.training.insights.RecordedSetAccounting.count(log.completedExercises)
            tonnage += com.example.kpkn.screens.workout.sessionTonnage(log.completedExercises)
            val sessionRpe = RpeConversion.recordedEffort(log.completedExercises).value
            if (sessionRpe != null) effort += sessionRpe * (log.actualDurationSeconds?.div(60.0) ?: log.durationMinutes.toDouble())
        }
        val muscleSets = MuscleVolumeAccounting.weeklySets(logs, weekStart)
        val worst = muscleSets.maxByOrNull { (muscle, value) ->
            value - (VolumeLandmarks.referenceFor(muscle) ?: value)
        }
        val above = muscleSets.any { (muscle, value) -> VolumeLandmarks.zoneFor(muscle, value) == VolumeZone.ABOVE_MRV }
        return Bucket(
            series = series,
            tonnage = tonnage,
            effort = effort,
            aboveMrv = above,
            worstMuscle = worst?.key,
            worstSets = worst?.value ?: 0.0,
        )
    }

    private fun readinessOf(wellbeing: List<DailyWellbeingLog>): HomeReadiness? {
        val latest = wellbeing.maxByOrNull { it.date } ?: return null
        return HomeReadiness(
            sleep = latest.sleepQuality.takeIf { "sleep" in latest.capturedFields },
            energy = latest.energy,
            stress = latest.stressLevel.takeIf { "stress" in latest.capturedFields },
            doms = latest.muscleDoms.values.maxOrNull(),
        )
    }

    private fun progressOf(logs: List<WorkoutLog>, today: LocalDate): List<HomeLiftProgress> {
        return ExerciseProgress.choices(logs).mapNotNull { choice ->
            val report = ExerciseProgress.build(
                logs = logs,
                exerciseId = choice.id,
                window = com.example.kpkn.domain.training.ExerciseProgressWindow.ALL,
                today = today,
            )
            val sameLineagePoints = report.points.lastOrNull()?.lineage?.let { latestLineage ->
                report.points.filter { it.lineage == latestLineage }
            } ?: report.points
            val latest = sameLineagePoints.lastOrNull() ?: return@mapNotNull null
            val previousBest = sameLineagePoints.dropLast(1).let { prior ->
                if (prior.isEmpty()) null
                else if (latest.higherIsBetter) prior.maxOf { it.value }
                else prior.minOf { it.value }
            }
            val unit = when (report.metric) {
                com.example.kpkn.domain.training.ExerciseProgressMetric.E1RM,
                com.example.kpkn.domain.training.ExerciseProgressMetric.MAX_WEIGHT,
                com.example.kpkn.domain.training.ExerciseProgressMetric.VOLUME,
                -> "kg"
                com.example.kpkn.domain.training.ExerciseProgressMetric.BEST_SET ->
                    if (latest.mode == com.example.kpkn.data.models.LoadModeV2.ASSISTED) "kg" else ""
                com.example.kpkn.domain.training.ExerciseProgressMetric.MAX_REPS -> "reps"
                com.example.kpkn.domain.training.ExerciseProgressMetric.EFFORT -> "RIR"
                com.example.kpkn.domain.training.ExerciseProgressMetric.ROM -> "%"
                com.example.kpkn.domain.training.ExerciseProgressMetric.SETS -> "series"
                com.example.kpkn.domain.training.ExerciseProgressMetric.DURATION -> "s"
                com.example.kpkn.domain.training.ExerciseProgressMetric.DISTANCE -> "m"
            }
            HomeLiftProgress(
                exerciseId = choice.id,
                name = choice.name,
                estimated1Rm = latest.value,
                deltaKg = previousBest?.let { latest.value - it },
                points = sameLineagePoints.takeLast(8).map { it.value },
                progressId = choice.id,
                unitLabel = unit,
                higherIsBetter = latest.higherIsBetter,
            )
        }
    }

}
