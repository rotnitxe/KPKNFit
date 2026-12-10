package com.example.kpkn.domain.workout

import com.example.kpkn.data.models.BodyMetric
import com.example.kpkn.data.models.BodyObservation
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.isEffectivelyUnilateral
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class ImbalanceSide(val label: String, val sideKey: String) {
    LEFT("Izquierda", "left"),
    RIGHT("Derecha", "right"),
}

enum class ImbalanceSource {
    PERFORMANCE,
    BODY_MEASUREMENT,
    BOTH,
}

enum class BilateralBodySegment(
    val label: String,
    val leftMetric: BodyMetric,
    val rightMetric: BodyMetric,
) {
    ARM("Brazo", BodyMetric.ARM_LEFT, BodyMetric.ARM_RIGHT),
    THIGH("Muslo", BodyMetric.THIGH_LEFT, BodyMetric.THIGH_RIGHT),
    CALF("Pantorrilla", BodyMetric.CALF_LEFT, BodyMetric.CALF_RIGHT),
    FOREARM("Antebrazo", BodyMetric.FOREARM_LEFT, BodyMetric.FOREARM_RIGHT),
}

data class BodyAsymmetryEvidence(
    val segmentLabel: String,
    val leftCm: Double,
    val rightCm: Double,
    val diffCm: Double,
    val diffPercent: Double,
    val laggingSide: ImbalanceSide,
)

data class UnilateralImbalanceReport(
    val exerciseId: String,
    val exerciseName: String,
    val laggingSide: ImbalanceSide,
    val dominantSide: ImbalanceSide,
    val source: ImbalanceSource,
    val performanceDeltaPercent: Double?,
    val bodyEvidence: BodyAsymmetryEvidence?,
    val bannerTitle: String,
    val bannerSubtitle: String,
    val sideSymbolTooltip: String,
)

private data class PerformanceAsymmetry(
    val laggingSide: ImbalanceSide,
    val deltaPercent: Double,
    val summary: String,
)

private const val MAX_BODY_OBSERVATION_AGE_MS = 180L * 24L * 60L * 60L * 1000L
private const val MIN_BODY_DIFF_CM = 1.0
private const val MIN_BODY_DIFF_RATIO = 0.03
private const val MIN_PERFORMANCE_DIFF_RATIO = 0.10

/**
 * Pure unilateral asymmetry detector combining live paired-set performance gaps
 * with recent bilateral body-circumference asymmetries mapped to the active muscles.
 */
object UnilateralImbalanceEngine {

    fun detectUnilateralImbalance(
        exercise: Exercise,
        completedSets: Map<String, CompletedSet>,
        exerciseMuscles: List<String>,
        bodyObservations: List<BodyObservation>,
        nowEpochMs: Long,
    ): UnilateralImbalanceReport? {
        if (!exercise.isEffectivelyUnilateral()) return null

        val perf = detectPerformanceAsymmetry(exercise, completedSets)
        val body = detectBodyAsymmetry(exercise, exerciseMuscles, bodyObservations, nowEpochMs)

        if (perf == null && body == null) return null

        val laggingSide = perf?.laggingSide ?: body!!.laggingSide
        val dominantSide = if (laggingSide == ImbalanceSide.LEFT) ImbalanceSide.RIGHT else ImbalanceSide.LEFT
        val source = when {
            perf != null && body != null -> ImbalanceSource.BOTH
            perf != null -> ImbalanceSource.PERFORMANCE
            else -> ImbalanceSource.BODY_MEASUREMENT
        }

        val bannerTitle = when (source) {
            ImbalanceSource.BODY_MEASUREMENT ->
                "Asimetría corporal (${body!!.segmentLabel.lowercase()}) · Lado ${laggingSide.label.lowercase()}"
            ImbalanceSource.PERFORMANCE,
            ImbalanceSource.BOTH ->
                "Desbalance en ${exercise.name} · Lado ${laggingSide.label.lowercase()}"
        }

        val subtitleParts = buildList {
            perf?.summary?.let(::add)
            body?.let { evidence ->
                val leftStr = formatOneDecimal(evidence.leftCm)
                val rightStr = formatOneDecimal(evidence.rightCm)
                val diffStr = formatOneDecimal(evidence.diffCm)
                add(
                    "${evidence.segmentLabel}: I $leftStr cm vs D $rightStr cm (−$diffStr cm)",
                )
            }
        }
        val bannerSubtitle = subtitleParts.joinToString(" · ")
        val sideSymbolTooltip =
            "Lado ${laggingSide.label.lowercase()} más rezagado: $bannerSubtitle"

        return UnilateralImbalanceReport(
            exerciseId = exercise.id,
            exerciseName = exercise.name,
            laggingSide = laggingSide,
            dominantSide = dominantSide,
            source = source,
            performanceDeltaPercent = perf?.deltaPercent,
            bodyEvidence = body,
            bannerTitle = bannerTitle,
            bannerSubtitle = bannerSubtitle,
            sideSymbolTooltip = sideSymbolTooltip,
        )
    }

    internal fun resolveBilateralSegment(
        exercise: Exercise,
        exerciseMuscles: List<String>,
    ): BilateralBodySegment? {
        val haystack = (exerciseMuscles + exercise.name)
            .joinToString(" ")
            .lowercase()

        return when {
            haystack.contains("pantorrill") ||
                haystack.contains("gemelo") ||
                haystack.contains("sóleo") ||
                haystack.contains("soleo") ||
                haystack.contains("calf") ||
                haystack.contains("calves") -> BilateralBodySegment.CALF

            haystack.contains("antebrazo") ||
                haystack.contains("forearm") -> BilateralBodySegment.FOREARM

            haystack.contains("cuádriceps") ||
                haystack.contains("cuadriceps") ||
                haystack.contains("quad") ||
                haystack.contains("isquio") ||
                haystack.contains("femoral") ||
                haystack.contains("hamstring") ||
                haystack.contains("muslo") ||
                haystack.contains("thigh") ||
                haystack.contains("aductor") ||
                haystack.contains("adductor") ||
                haystack.contains("abductor") -> BilateralBodySegment.THIGH

            haystack.contains("bíceps") ||
                haystack.contains("biceps") ||
                haystack.contains("tríceps") ||
                haystack.contains("triceps") ||
                haystack.contains("braquial") ||
                haystack.contains("brazo") ||
                haystack.contains("arm") -> BilateralBodySegment.ARM

            else -> null
        }
    }

    private fun detectPerformanceAsymmetry(
        exercise: Exercise,
        completedSets: Map<String, CompletedSet>,
    ): PerformanceAsymmetry? {
        for (setIdx in exercise.sets.indices.reversed()) {
            val left = completedSets["${exercise.id}_${setIdx}_L"]
                ?.takeIf { !it.skipped && !it.isWarmup }
                ?: continue
            val right = completedSets["${exercise.id}_${setIdx}_R"]
                ?.takeIf { !it.skipped && !it.isWarmup }
                ?: continue

            val leftScore = workScore(left)
            val rightScore = workScore(right)
            if (leftScore > 0.0 && rightScore > 0.0) {
                val ratio = abs(leftScore - rightScore) / max(leftScore, rightScore)
                if (ratio >= MIN_PERFORMANCE_DIFF_RATIO) {
                    val lagging = if (leftScore < rightScore) ImbalanceSide.LEFT else ImbalanceSide.RIGHT
                    val pct = (ratio * 100.0).roundToInt()
                    return PerformanceAsymmetry(
                        laggingSide = lagging,
                        deltaPercent = pct.toDouble(),
                        summary = "Rendimiento −$pct% en lado ${lagging.label.lowercase()}",
                    )
                }
            }

            if (left.reps > 0 && right.reps > 0 && abs(left.reps - right.reps) >= 2) {
                val lagging = if (left.reps < right.reps) ImbalanceSide.LEFT else ImbalanceSide.RIGHT
                val diffReps = abs(left.reps - right.reps)
                val maxReps = max(left.reps, right.reps).coerceAtLeast(1)
                return PerformanceAsymmetry(
                    laggingSide = lagging,
                    deltaPercent = (diffReps.toDouble() / maxReps) * 100.0,
                    summary = "${lagging.label} con $diffReps reps menos (${left.reps} vs ${right.reps})",
                )
            }
        }
        return null
    }

    private fun detectBodyAsymmetry(
        exercise: Exercise,
        exerciseMuscles: List<String>,
        bodyObservations: List<BodyObservation>,
        nowEpochMs: Long,
    ): BodyAsymmetryEvidence? {
        if (bodyObservations.isEmpty()) return null
        val segment = resolveBilateralSegment(exercise, exerciseMuscles) ?: return null
        val cutoff = nowEpochMs - MAX_BODY_OBSERVATION_AGE_MS

        val leftObs = bodyObservations
            .filter { it.metric == segment.leftMetric && it.valueSi in 1.0..300.0 && it.timestampEpochMs >= cutoff }
            .maxByOrNull { it.timestampEpochMs }
            ?: return null
        val rightObs = bodyObservations
            .filter { it.metric == segment.rightMetric && it.valueSi in 1.0..300.0 && it.timestampEpochMs >= cutoff }
            .maxByOrNull { it.timestampEpochMs }
            ?: return null

        val diffCm = abs(leftObs.valueSi - rightObs.valueSi)
        val maxCm = max(leftObs.valueSi, rightObs.valueSi)
        val diffRatio = if (maxCm > 0.0) diffCm / maxCm else 0.0
        if (diffCm < MIN_BODY_DIFF_CM - 1e-6 && diffRatio < MIN_BODY_DIFF_RATIO - 1e-6) return null

        val lagging = if (leftObs.valueSi < rightObs.valueSi) ImbalanceSide.LEFT else ImbalanceSide.RIGHT
        return BodyAsymmetryEvidence(
            segmentLabel = segment.label,
            leftCm = leftObs.valueSi,
            rightCm = rightObs.valueSi,
            diffCm = diffCm,
            diffPercent = ((diffRatio * 1000.0).roundToInt() / 10.0),
            laggingSide = lagging,
        )
    }

    private fun workScore(set: CompletedSet): Double {
        val metric = when {
            (set.timeSeconds ?: 0) > 0 -> set.timeSeconds?.toDouble() ?: 0.0
            set.reps > 0 -> set.reps.toDouble()
            else -> 0.0
        }
        if (metric <= 0.0) return 0.0
        val recordedWeight = CompletedSetLoadSemantics.externalLoadKg(set)
            ?: CompletedSetLoadSemantics.assistanceKg(set)
            ?: set.weight
        return (recordedWeight.coerceAtLeast(0.0) + 1.0) * metric
    }

    private fun formatOneDecimal(value: Double): String {
        val rounded = (value * 10.0).roundToInt() / 10.0
        return if (rounded == rounded.toLong().toDouble()) {
            rounded.toLong().toString()
        } else {
            rounded.toString().replace('.', ',')
        }
    }
}
