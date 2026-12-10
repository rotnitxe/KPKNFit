package com.example.kpkn.screens.progress

import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.domain.training.ExerciseProgressMetric
import com.example.kpkn.domain.training.ExerciseProgressPoint
import com.example.kpkn.domain.training.ExerciseProgressReport
import com.example.kpkn.screens.progress.design.charts.EffortDisplayScale
import com.example.kpkn.screens.progress.design.charts.TrendChartPoint
import com.example.kpkn.screens.progress.design.charts.valueFromRir
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/** Opción contextual de filtrado de trayectoria dentro de la gráfica (p. ej. "Todas", "6 reps", "8 reps"). */
data class TrajectoryFilterOption(
    val key: String,
    val label: String,
    val sessionCount: Int,
    val bestValueLabel: String? = null,
)

/** Punto proyectado y saneado para el lienzo interactivo de progreso por ejercicio. */
data class ProjectedExercisePoint(
    val sourcePoint: ExerciseProgressPoint,
    val displayValue: Double,
    val unitLabel: String,
    val formattedValue: String,
    val humanDateLabel: String,
    val humanFullDateLabel: String,
    val dashedFromPrevious: Boolean,
    val isAbsolutePr: Boolean,
    val repPrBadge: String? = null,
    val bubbleTitle: String,
    val bubbleValue: String,
    val bubbleSubtitle: String? = null,
) {
    fun toTrendChartPoint(): TrendChartPoint = TrendChartPoint(
        date = sourcePoint.date,
        value = displayValue,
        dateLabel = humanDateLabel,
        bubbleTitle = bubbleTitle,
        bubbleValue = bubbleValue,
        bubbleSubtitle = bubbleSubtitle,
        isHighlightedPr = isAbsolutePr,
        dashedFromPrevious = dashedFromPrevious,
    )
}

/** Proyección completa del gráfico interactivo de ejercicio: filtros, puntos, media aritmética real y delta. */
data class ExerciseChartProjection(
    val metric: ExerciseProgressMetric,
    val activeFilterKey: String,
    val filterOptions: List<TrajectoryFilterOption>,
    val points: List<ProjectedExercisePoint>,
    val trendPoints: List<TrendChartPoint>,
    val latestPoint: ProjectedExercisePoint?,
    val absolutePrPoint: ProjectedExercisePoint?,
    val trueMean: Double?,
    val periodDelta: Double?,
    val unitLabel: String,
    val dateRangeLabel: String?,
    val trueMeanLabel: String?,
    val hasDashedContextTransitions: Boolean,
)

object ExerciseProgressChartModel {
    private val spanishLocale: Locale = Locale.forLanguageTag("es")
    private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", spanishLocale)
    private val monthYearFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yy", spanishLocale)
    private val fullDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", spanishLocale)

    internal const val ALL_FILTER_KEY = "ALL"

    fun project(
        report: ExerciseProgressReport,
        activeFilterKey: String = ALL_FILTER_KEY,
        effortScale: EffortDisplayScale = EffortDisplayScale.RIR,
    ): ExerciseChartProjection {
        val rawPoints = report.points
        if (rawPoints.isEmpty()) {
            val defaultUnit = metricUnitLabel(report.metric, null, effortScale)
            return ExerciseChartProjection(
                metric = report.metric,
                activeFilterKey = ALL_FILTER_KEY,
                filterOptions = emptyList(),
                points = emptyList(),
                trendPoints = emptyList(),
                latestPoint = null,
                absolutePrPoint = null,
                trueMean = null,
                periodDelta = null,
                unitLabel = defaultUnit,
                dateRangeLabel = null,
                trueMeanLabel = null,
                hasDashedContextTransitions = false,
            )
        }

        val filterOptions = buildFilterOptions(report.metric, rawPoints, effortScale)
        val resolvedFilterKey = if (
            activeFilterKey != ALL_FILTER_KEY && filterOptions.any { it.key == activeFilterKey }
        ) {
            activeFilterKey
        } else {
            ALL_FILTER_KEY
        }

        val scopedRaw = if (resolvedFilterKey == ALL_FILTER_KEY) {
            rawPoints
        } else {
            rawPoints.filter { repFilterKeyFor(report.metric, it) == resolvedFilterKey }
        }

        // Proyecta a lo sumo 1 punto representativo por sesión (logId) conservando orden cronológico.
        val sessionPoints = aggregateOnePerSession(scopedRaw, report.metric)
        val firstDate = sessionPoints.firstOrNull()?.date
        val lastDate = sessionPoints.lastOrNull()?.date
        val longSpan = firstDate != null && lastDate != null && ChronoUnit.DAYS.between(firstDate, lastDate) > 365

        val absolutePrLogId = resolveAbsolutePrLogId(sessionPoints, report.metric)

        val projected = sessionPoints.mapIndexed { index, pt ->
            val previous = sessionPoints.getOrNull(index - 1)
            val dashed = resolvedFilterKey == ALL_FILTER_KEY &&
                previous != null &&
                previous.lineage != pt.lineage
            val isAbsolutePr = pt.logId == absolutePrLogId &&
                report.metric != ExerciseProgressMetric.EFFORT &&
                report.metric != ExerciseProgressMetric.ROM

            val displayValue = displayValueFor(pt, report.metric, effortScale)
            val unit = metricUnitLabel(report.metric, pt, effortScale)
            val formatted = "${formatNumber(displayValue)}${if (unit.isNotEmpty()) " $unit" else ""}"
            val humanShort = formatHumanDate(pt.date, longSpan = false)
            val humanAxis = formatHumanDate(pt.date, longSpan = longSpan)
            val humanFull = formatFullHumanDate(pt.date)

            val repBadge = if (pt.isPr && !isAbsolutePr && report.metric != ExerciseProgressMetric.EFFORT && report.metric != ExerciseProgressMetric.ROM) {
                if (pt.bestSet.reps > 0) "PR ${pt.bestSet.reps} reps" else "PR de serie"
            } else {
                null
            }

            val setDetails = formatBestSetSummary(pt)
            val subtitle = buildList {
                if (setDetails.isNotBlank()) add(setDetails)
                if (pt.sets > 0) add("${pt.sets} ${if (pt.sets == 1) "serie" else "series"}")
                if (isAbsolutePr) add("PR absoluto")
                else if (repBadge != null) add(repBadge)
            }.joinToString(" · ").ifBlank { pt.explanation }

            ProjectedExercisePoint(
                sourcePoint = pt,
                displayValue = displayValue,
                unitLabel = unit,
                formattedValue = formatted,
                humanDateLabel = humanAxis,
                humanFullDateLabel = humanFull,
                dashedFromPrevious = dashed,
                isAbsolutePr = isAbsolutePr,
                repPrBadge = repBadge,
                bubbleTitle = "$humanShort · ${pt.session}",
                bubbleValue = formatted,
                bubbleSubtitle = subtitle,
            )
        }

        val trueMean = if (projected.isNotEmpty()) {
            projected.map { it.displayValue }.average()
        } else {
            null
        }
        val latest = projected.lastOrNull()
        val earliest = projected.firstOrNull()
        val periodDelta = if (projected.size >= 2 && earliest != null && latest != null) {
            latest.displayValue - earliest.displayValue
        } else {
            null
        }
        val unitLabel = latest?.unitLabel ?: metricUnitLabel(report.metric, null, effortScale)
        val dateRangeLabel = if (earliest != null && latest != null) {
            val startStr = formatHumanDate(earliest.sourcePoint.date, longSpan = longSpan)
            val endStr = formatHumanDate(latest.sourcePoint.date, longSpan = longSpan)
            if (startStr == endStr) startStr else "$startStr → $endStr"
        } else {
            null
        }
        val trueMeanLabel = trueMean?.let { mean ->
            "Media: ${formatNumber(mean)}${if (unitLabel.isNotEmpty()) " $unitLabel" else ""}"
        }

        return ExerciseChartProjection(
            metric = report.metric,
            activeFilterKey = resolvedFilterKey,
            filterOptions = filterOptions,
            points = projected,
            trendPoints = projected.map { it.toTrendChartPoint() },
            latestPoint = latest,
            absolutePrPoint = projected.firstOrNull { it.isAbsolutePr },
            trueMean = trueMean,
            periodDelta = periodDelta,
            unitLabel = unitLabel,
            dateRangeLabel = dateRangeLabel,
            trueMeanLabel = trueMeanLabel,
            hasDashedContextTransitions = projected.any { it.dashedFromPrevious },
        )
    }

    internal fun formatNumber(value: Double): String =
        BigDecimal.valueOf(value)
            .setScale(1, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
            .replace('.', ',')

    internal fun formatSignedDelta(delta: Double, unitLabel: String): String {
        if (abs(delta) < 0.05) return "±0${if (unitLabel.isNotEmpty()) " $unitLabel" else ""}"
        val prefix = if (delta > 0) "+" else "−"
        val body = formatNumber(abs(delta))
        return "$prefix$body${if (unitLabel.isNotEmpty()) " $unitLabel" else ""}"
    }

    internal fun formatHumanDate(date: LocalDate, longSpan: Boolean = false): String =
        date.format(if (longSpan) monthYearFormatter else shortDateFormatter).replace(".", "")

    internal fun formatFullHumanDate(date: LocalDate): String =
        date.format(fullDateFormatter).replace(".", "")

    private fun buildFilterOptions(
        metric: ExerciseProgressMetric,
        points: List<ExerciseProgressPoint>,
        effortScale: EffortDisplayScale,
    ): List<TrajectoryFilterOption> {
        if (metric !in setOf(ExerciseProgressMetric.MAX_WEIGHT, ExerciseProgressMetric.BEST_SET, ExerciseProgressMetric.MAX_REPS)) {
            return emptyList()
        }
        val grouped = points.groupBy { repFilterKeyFor(metric, it) }.filterKeys { it != null }
        if (grouped.size <= 1) return emptyList()

        val options = mutableListOf(
            TrajectoryFilterOption(
                key = ALL_FILTER_KEY,
                label = "Todas",
                sessionCount = points.distinctBy { it.logId }.size,
            ),
        )
        val sortedBuckets = grouped.entries.sortedWith(
            compareBy<Map.Entry<String?, List<ExerciseProgressPoint>>> { entry ->
                val raw = entry.key.orEmpty().removePrefix("reps@")
                raw.toDoubleOrNull() ?: Double.MAX_VALUE
            }.thenBy { it.key.orEmpty() },
        )
        sortedBuckets.forEach { (key, bucketPoints) ->
            val raw = key!!.removePrefix("reps@")
            val label = when (metric) {
                ExerciseProgressMetric.MAX_REPS -> {
                    val kg = raw.toDoubleOrNull()
                    when {
                        kg != null && kg > 0.0 -> "${formatNumber(kg)} kg"
                        raw == "sin-detalle" -> "Peso corporal"
                        else -> raw
                    }
                }
                else -> {
                    val reps = raw.toIntOrNull()
                    when {
                        reps == 1 -> "1 rep"
                        reps != null -> "$reps reps"
                        else -> raw
                    }
                }
            }
            val bestPoint = bucketPoints.maxWithOrNull(
                Comparator { a, b ->
                    val va = displayValueFor(a, metric, effortScale)
                    val vb = displayValueFor(b, metric, effortScale)
                    if (a.higherIsBetter) va.compareTo(vb) else vb.compareTo(va)
                },
            )
            val bestStr = bestPoint?.let {
                val unit = metricUnitLabel(metric, it, effortScale)
                "${formatNumber(displayValueFor(it, metric, effortScale))}${if (unit.isNotEmpty()) " $unit" else ""}"
            }
            options += TrajectoryFilterOption(
                key = key,
                label = label,
                sessionCount = bucketPoints.distinctBy { it.logId }.size,
                bestValueLabel = bestStr,
            )
        }
        return options
    }

    private fun repFilterKeyFor(metric: ExerciseProgressMetric, point: ExerciseProgressPoint): String? {
        val marker = "|reps@"
        val idx = point.lineage.lastIndexOf(marker)
        if (idx >= 0) {
            return "reps@${point.lineage.substring(idx + marker.length)}"
        }
        return when (metric) {
            ExerciseProgressMetric.MAX_WEIGHT, ExerciseProgressMetric.BEST_SET ->
                if (point.bestSet.reps > 0) "reps@${point.bestSet.reps}" else null
            ExerciseProgressMetric.MAX_REPS ->
                if (point.bestSet.weight > 0.0) "reps@${point.bestSet.weight}" else "reps@sin-detalle"
            else -> null
        }
    }

    private fun aggregateOnePerSession(
        points: List<ExerciseProgressPoint>,
        metric: ExerciseProgressMetric,
    ): List<ExerciseProgressPoint> {
        val bySession = linkedMapOf<String, MutableList<ExerciseProgressPoint>>()
        points.forEach { pt -> bySession.getOrPut(pt.logId) { mutableListOf() }.add(pt) }
        return bySession.values.map { group ->
            if (group.size == 1) {
                group.first()
            } else {
                val best = group.maxWith(
                    Comparator { a, b ->
                        when (metric) {
                            ExerciseProgressMetric.EFFORT -> a.value.compareTo(b.value)
                            else -> if (a.higherIsBetter) a.value.compareTo(b.value) else b.value.compareTo(a.value)
                        }
                    },
                )
                best.copy(isPr = group.any { it.isPr })
            }
        }
    }

    private fun resolveAbsolutePrLogId(
        points: List<ExerciseProgressPoint>,
        metric: ExerciseProgressMetric,
    ): String? {
        if (points.isEmpty() || metric == ExerciseProgressMetric.EFFORT || metric == ExerciseProgressMetric.ROM) {
            return null
        }
        val anyPr = points.any { it.isPr }
        if (!anyPr && points.size < 2) return null
        val higherIsBetter = points.last().higherIsBetter
        val bestValue = if (higherIsBetter) points.maxOf { it.value } else points.minOf { it.value }
        return points.firstOrNull { abs(it.value - bestValue) < 1e-6 }?.logId
    }

    private fun displayValueFor(
        point: ExerciseProgressPoint,
        metric: ExerciseProgressMetric,
        effortScale: EffortDisplayScale,
    ): Double = if (metric == ExerciseProgressMetric.EFFORT) {
        effortScale.valueFromRir(point.value)
    } else {
        point.value
    }

    private fun metricUnitLabel(
        metric: ExerciseProgressMetric,
        point: ExerciseProgressPoint?,
        effortScale: EffortDisplayScale,
    ): String = when {
        metric == ExerciseProgressMetric.EFFORT -> effortScale.label
        point != null && metric == ExerciseProgressMetric.BEST_SET && point.mode == LoadModeV2.ASSISTED -> "kg asistencia ↓"
        point != null && metric == ExerciseProgressMetric.MAX_WEIGHT && point.mode == LoadModeV2.ASSISTED -> "kg asistencia ↓"
        point != null && metric == ExerciseProgressMetric.MAX_WEIGHT && point.mode == LoadModeV2.LASTRE -> "kg lastre"
        else -> metric.unit
    }

    private fun formatBestSetSummary(point: ExerciseProgressPoint): String {
        val s = point.bestSet
        return when {
            s.weight > 0.0 && s.reps > 0 -> "${formatNumber(s.weight)} kg × ${s.reps} reps"
            s.reps > 0 -> "${s.reps} reps"
            s.timeSeconds != null && s.timeSeconds > 0 -> "${s.timeSeconds} s"
            else -> ""
        }
    }
}
