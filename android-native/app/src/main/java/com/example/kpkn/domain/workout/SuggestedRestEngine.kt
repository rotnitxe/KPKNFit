package com.example.kpkn.domain.workout

import kotlin.math.abs

/**
 * Motor puro de sugerencia de descanso entre series.
 *
 * Calcula un descanso recomendado (máximo absoluto 5:00 / 300 s) ajustando tanto
 * hacia arriba como hacia abajo respecto al descanso planificado en función de la
 * intensidad percibida (RPE/RIR/fallo), repeticiones, tipo de ejercicio y técnicas.
 */
data class SuggestedRestInput(
    val plannedRestSeconds: Int,
    val restKind: String = "STANDARD",
    val isChainedTechniqueTransition: Boolean = false,
    val actualReps: Int = 0,
    val targetRepsMin: Int? = null,
    val targetRepsMax: Int? = null,
    val actualRpe: Double? = null,
    val targetRpe: Double? = null,
    val actualRir: Int? = null,
    val targetRir: Int? = null,
    val reachedFailure: Boolean = false,
    val technicalBreak: Boolean = false,
    val hasPartials: Boolean = false,
    val isAmrap: Boolean = false,
    val hadStackedTechnique: Boolean = false,
    val exerciseType: String? = null,
    val bodyPart: String? = null,
)

data class SuggestedRestRecommendation(
    val seconds: Int,
    val reason: String? = null,
)

object SuggestedRestEngine {
    const val MAX_SUGGESTED_REST_SECONDS = 300

    private val BYPASS_REST_KINDS = setOf("BETWEEN_SIDES", "SUPERSET_INTRA", "WARMUP")

    private enum class ExerciseClass(val labelEs: String, val defaultRest: Int) {
        BASIC("básico", 180),
        ACCESSORY("accesorio", 120),
        ISOLATION("aislamiento", 75),
    }

    fun suggest(input: SuggestedRestInput): SuggestedRestRecommendation {
        val normalizedKind = input.restKind.trim().uppercase()
        if (input.isChainedTechniqueTransition ||
            input.plannedRestSeconds <= 0 ||
            normalizedKind in BYPASS_REST_KINDS
        ) {
            return SuggestedRestRecommendation(
                seconds = input.plannedRestSeconds.coerceAtLeast(0),
                reason = null,
            )
        }

        val exerciseClass = classifyExercise(input.exerciseType)
        val anchor = if (input.plannedRestSeconds > 0) {
            input.plannedRestSeconds
        } else {
            exerciseClass.defaultRest
        }

        val effectiveRpe = resolveEffectiveRpe(
            actualRpe = input.actualRpe,
            actualRir = input.actualRir,
            reachedFailure = input.reachedFailure,
        )
        val effectiveTargetRpe = resolveTargetRpe(
            targetRpe = input.targetRpe,
            targetRir = input.targetRir,
        )
        val isLowerOrHeavyCompound = isLowerOrHeavyBodyPart(input.bodyPart)

        var intensityDelta = 0
        when {
            input.reachedFailure || (effectiveRpe != null && effectiveRpe >= 9.5) -> {
                intensityDelta += when (exerciseClass) {
                    ExerciseClass.BASIC ->
                        if (isLowerOrHeavyCompound && input.actualReps in 1..6) 45 else 30
                    ExerciseClass.ACCESSORY, ExerciseClass.ISOLATION -> 15
                }
            }
            effectiveRpe != null && effectiveRpe >= 8.5 -> {
                if (exerciseClass == ExerciseClass.BASIC && input.actualReps in 1..6) {
                    intensityDelta += 15
                }
            }
            effectiveRpe != null && effectiveRpe >= 7.0 && effectiveRpe < 8.0 -> {
                if (exerciseClass != ExerciseClass.BASIC && input.plannedRestSeconds >= 90) {
                    intensityDelta -= 15
                }
            }
            effectiveRpe != null && effectiveRpe < 7.0 -> {
                intensityDelta -= 30
            }
        }

        val overEffort = effectiveTargetRpe != null &&
            effectiveRpe != null &&
            effectiveRpe >= effectiveTargetRpe + 1.5
        if (overEffort) {
            intensityDelta += 15
        }

        var profileDelta = 0
        val heavyNeural = exerciseClass == ExerciseClass.BASIC &&
            input.actualReps in 1..5 &&
            (effectiveRpe ?: 0.0) >= 8.0 &&
            input.plannedRestSeconds < 180
        if (heavyNeural) {
            profileDelta += 15
        }

        val highRepControlledIsolation = exerciseClass == ExerciseClass.ISOLATION &&
            input.actualReps >= 15 &&
            effectiveRpe != null &&
            effectiveRpe < 8.5
        if (highRepControlledIsolation) {
            profileDelta -= 15
        }

        val hasExtraTechnique = input.hadStackedTechnique ||
            input.isAmrap ||
            input.technicalBreak ||
            input.hasPartials
        if (hasExtraTechnique) {
            profileDelta += if (exerciseClass == ExerciseClass.BASIC) 30 else 15
        }

        val totalDelta = intensityDelta + profileDelta
        val typeMin = when (exerciseClass) {
            ExerciseClass.ISOLATION -> if (input.plannedRestSeconds <= 45) 30 else 45
            ExerciseClass.ACCESSORY -> 60
            ExerciseClass.BASIC -> 90
        }
        val minAllowed = minOf(input.plannedRestSeconds, typeMin)

        val candidate = if (totalDelta == 0) {
            anchor.coerceAtMost(MAX_SUGGESTED_REST_SECONDS)
        } else {
            val raw = (anchor + totalDelta).coerceAtLeast(0)
            val rounded = ((raw + 7) / 15) * 15
            rounded.coerceIn(minAllowed, MAX_SUGGESTED_REST_SECONDS)
        }

        if (candidate == input.plannedRestSeconds) {
            return SuggestedRestRecommendation(seconds = candidate, reason = null)
        }

        val diff = candidate - input.plannedRestSeconds
        val signText = if (diff > 0) "+$diff s" else "−${abs(diff)} s"
        val reason = when {
            candidate == MAX_SUGGESTED_REST_SECONDS && input.plannedRestSeconds > MAX_SUGGESTED_REST_SECONDS ->
                "Tope recomendado · 5:00"
            diff > 0 && (input.technicalBreak || input.hasPartials) ->
                "Fallo técnico / parciales · $signText"
            diff > 0 && (input.hadStackedTechnique || input.isAmrap) ->
                "Técnica intensiva / AMRAP · $signText"
            diff > 0 && (input.reachedFailure || (effectiveRpe != null && effectiveRpe >= 9.5)) ->
                if (exerciseClass == ExerciseClass.BASIC) {
                    "Esfuerzo máximo en básico · $signText"
                } else {
                    "Serie al límite · $signText"
                }
            diff > 0 && overEffort ->
                "Sobre-esfuerzo respecto al plan · $signText"
            diff > 0 ->
                "Alta exigencia · $signText"
            highRepControlledIsolation && (effectiveRpe ?: 8.5) >= 7.0 ->
                "Serie metabólica controlada · $signText"
            effectiveRpe != null && effectiveRpe < 7.0 ->
                "Serie cómoda en ${exerciseClass.labelEs} · $signText"
            else ->
                "Esfuerzo controlado · $signText"
        }
        return SuggestedRestRecommendation(seconds = candidate, reason = reason)
    }

    private fun classifyExercise(rawType: String?): ExerciseClass {
        val norm = rawType?.trim()?.lowercase().orEmpty()
        return when {
            "básic" in norm || "basic" in norm || "compuest" in norm || "compound" in norm -> ExerciseClass.BASIC
            "aisla" in norm || "isolat" in norm -> ExerciseClass.ISOLATION
            else -> ExerciseClass.ACCESSORY
        }
    }

    private fun isLowerOrHeavyBodyPart(bodyPart: String?): Boolean {
        val norm = bodyPart?.trim()?.lowercase().orEmpty()
        if (norm.isEmpty()) return false
        return norm.contains("lower") ||
            norm.contains("pierna") ||
            norm.contains("leg") ||
            norm.contains("full") ||
            norm.contains("espalda") ||
            norm.contains("back") ||
            norm.contains("glute") ||
            norm.contains("glúteo") ||
            norm.contains("cuád") ||
            norm.contains("quad") ||
            norm.contains("femoral") ||
            norm.contains("hamstring")
    }

    private fun resolveEffectiveRpe(
        actualRpe: Double?,
        actualRir: Int?,
        reachedFailure: Boolean,
    ): Double? = when {
        reachedFailure -> 10.0
        actualRpe != null -> actualRpe.coerceIn(1.0, 10.0)
        actualRir != null -> (10.0 - actualRir).coerceIn(1.0, 10.0)
        else -> null
    }

    private fun resolveTargetRpe(
        targetRpe: Double?,
        targetRir: Int?,
    ): Double? = when {
        targetRpe != null -> targetRpe.coerceIn(1.0, 10.0)
        targetRir != null -> (10.0 - targetRir).coerceIn(1.0, 10.0)
        else -> null
    }
}
