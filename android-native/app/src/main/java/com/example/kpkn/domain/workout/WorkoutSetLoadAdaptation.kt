package com.example.kpkn.domain.workout

import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.RecordedTechniqueStatus
import com.example.kpkn.data.models.SetPurpose
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.performedPurpose
import com.example.kpkn.data.models.plannedRepAnchor
import com.example.kpkn.domain.calculations.LoadRoundDirection
import com.example.kpkn.domain.calculations.LoadRounding
import com.example.kpkn.domain.performance.StrengthModel
import kotlin.math.floor
import kotlin.math.roundToInt

data class IntraSessionLoadSuggestion(
    val weightKg: Double,
    val reason: String,
    val isAdjusted: Boolean,
    val isDownwardAdjustment: Boolean = false,
    val referenceLoadKg: Double? = null,
)

data class CrossSessionLoadResult(
    val weightKg: Double,
    val isDownwardAdjustment: Boolean,
    val referenceLoadKg: Double,
    val reason: String? = null,
)

/** Pure, conservative reduction and intra-session/cross-session progression rules. */
object WorkoutSetLoadAdaptation {
    fun reductionPercent(
        actual: CompletedSet,
        target: ExerciseSet,
        expectedSide: String?,
        expectedLoadMode: LoadModeV2,
        expectedUnitMode: UnitModeV2,
        previousPlannedSet: ExerciseSet? = null,
    ): Int? {
        if (!isEligiblePriorSet(actual, expectedSide, expectedLoadMode, expectedUnitMode)) return null

        val evaluationTarget = previousPlannedSet ?: target
        val rom = actual.rom ?: actual.recordedPayloadV3?.romPercent
        if ((rom != null && rom < 100) || isExecutionIssue(actual)) return 20
        val minimumReps = evaluationTarget.targetRepsRange?.min
            ?: evaluationTarget.targetReps
            ?: evaluationTarget.plannedRepAnchor()
        if (minimumReps != null && actual.reps < minimumReps) return 20

        val targetRpe = evaluationTarget.targetRPE
        val targetRir = evaluationTarget.targetRIR
        val toFailure = evaluationTarget.isFailure || evaluationTarget.intensityMode == IntensityMode.FAILURE ||
            targetRir == 0 || targetRpe?.let { it >= 10.0 } == true
        if (toFailure) return null
        val actualFailure = isExplicitFailure(actual)
        val actualRpe = resolvedRpe(actual)
        val actualRir = effectiveRir(actual)
        val significantOvershoot = when {
            targetRpe != null -> when {
                actualFailure && targetRpe <= 8.0 -> true
                actualRpe != null -> actualRpe - targetRpe >= 1.5
                actualRir != null -> (10.0 - actualRir) - targetRpe >= 1.5
                else -> false
            }
            targetRir != null -> when {
                actualFailure && targetRir >= 2 -> true
                actualRir != null -> targetRir.toDouble() - actualRir >= 1.5
                actualRpe != null -> targetRir.toDouble() - (10.0 - actualRpe) >= 1.5
                else -> false
            }
            else -> false
        }
        return 15.takeIf { significantOvershoot }
    }

    /** For reductions, floor to the equipment step; no declared step means 0.25 kg. */
    fun reducedLoadKg(actualLoadKg: Double, reductionPercent: Int, incrementKg: Double? = null): Double? {
        if (!actualLoadKg.isFinite() || actualLoadKg <= 0.0 || reductionPercent !in setOf(15, 20)) return null
        val step = incrementKg?.takeIf { it.isFinite() && it > 0.0 } ?: 0.25
        val proposed = actualLoadKg * (100 - reductionPercent) / 100.0
        return (floor((proposed + 1e-9) / step) * step).coerceAtLeast(0.0)
    }

    fun suggestNextSetLoad(
        priorSetsInSession: List<CompletedSet>,
        nextSet: ExerciseSet,
        previousPlannedSet: ExerciseSet? = null,
        expectedSide: String? = null,
        expectedLoadMode: LoadModeV2 = LoadModeV2.LOAD,
        expectedUnitMode: UnitModeV2 = UnitModeV2.REPS,
        stepKg: Double = LoadRounding.DEFAULT_INCREMENT_KG,
    ): IntraSessionLoadSuggestion? {
        val eligible = priorSetsInSession.filter {
            isEligiblePriorSet(it, expectedSide, expectedLoadMode, expectedUnitMode)
        }
        if (eligible.isEmpty()) return null
        val last = eligible.last()
        val lastLoad = LoadSuggestionEngine.inputLoad(last, LoadModeV2.LOAD)
        if (!lastLoad.isFinite() || lastLoad <= 0.0) return null
        val safeStep = stepKg.takeIf { it.isFinite() && it > 0.0 } ?: LoadRounding.DEFAULT_INCREMENT_KG
        val completedCount = eligible.size

        val reduction = reductionPercent(
            actual = last,
            target = nextSet,
            expectedSide = expectedSide,
            expectedLoadMode = expectedLoadMode,
            expectedUnitMode = expectedUnitMode,
            previousPlannedSet = previousPlannedSet,
        )
        val explicitLowerDrop = nextSet.weight != null &&
            nextSet.weight > 0.0 && (
                (previousPlannedSet?.weight != null && nextSet.weight < previousPlannedSet.weight - 1e-4) ||
                    (nextSet.isDropSet && nextSet.weight < lastLoad - 1e-4)
                )
        if (explicitLowerDrop && reduction != 20) {
            return null
        }

        val nextTargetReps = nextSet.targetReps ?: nextSet.plannedRepAnchor()
        val previousPlannedReps = previousPlannedSet?.let { it.targetReps ?: it.plannedRepAnchor() }
        val plannedRepsChanged = previousPlannedReps != null && nextTargetReps != null && nextTargetReps != previousPlannedReps
        val repProjectedBase = if (plannedRepsChanged && nextTargetReps > 0 && nextTargetReps != last.reps) {
            val e1rm = StrengthModel.estimate1RM(last)
            val forNextReps = if (e1rm.isFinite() && e1rm > 0.0) {
                StrengthModel.weightFor(e1rm, nextSet.copy(targetReps = nextTargetReps))
            } else null
            when {
                forNextReps == null || !forNextReps.isFinite() || forNextReps <= 0.0 -> lastLoad
                nextTargetReps > last.reps -> forNextReps.coerceAtMost(lastLoad)
                else -> forNextReps
            }
        } else {
            lastLoad
        }

        if (reduction == 20) {
            val rounded = LoadRounding.roundToStep(lastLoad * 0.80, safeStep, LoadRoundDirection.FLOOR)
            return IntraSessionLoadSuggestion(
                weightKg = rounded,
                reason = "Reducir 20 % · reps bajo el mínimo o ROM incompleto",
                isAdjusted = true,
                isDownwardAdjustment = rounded < lastLoad - 1e-4,
                referenceLoadKg = lastLoad,
            )
        }

        val actualRpe = resolvedRpe(last)
        val actualRir = effectiveRir(last)
        val targetRpe = nextSet.targetRPE ?: nextSet.targetRIR?.let { 10.0 - it }
            ?: if (nextSet.isFailure || nextSet.intensityMode == IntensityMode.FAILURE) 10.0 else null

        if (reduction == 15) {
            val overshoot = if (actualRpe != null && targetRpe != null) (actualRpe - targetRpe).coerceAtLeast(0.0) else 1.0
            val rounded = if (overshoot >= 1.5) {
                val dropRatio = if (overshoot >= 2.0) 0.15 else 0.10
                val floored = LoadRounding.roundToStep(repProjectedBase * (1.0 - dropRatio), safeStep, LoadRoundDirection.FLOOR)
                if (floored >= lastLoad && lastLoad > safeStep) {
                    LoadRounding.roundToStep(lastLoad - safeStep, safeStep, LoadRoundDirection.NEAREST)
                } else {
                    floored
                }
            } else {
                val mildDrop = (0.035 + overshoot * 0.015).coerceAtMost(0.08)
                val nearest = LoadRounding.roundToStep(repProjectedBase * (1.0 - mildDrop), safeStep, LoadRoundDirection.NEAREST)
                if (nearest >= lastLoad && lastLoad > safeStep) {
                    LoadRounding.roundToStep(lastLoad - safeStep, safeStep, LoadRoundDirection.NEAREST)
                } else {
                    nearest
                }
            }
            return IntraSessionLoadSuggestion(
                weightKg = rounded,
                reason = "Sugerido · ajuste por esfuerzo en serie previa",
                isAdjusted = rounded < lastLoad - 1e-4,
                isDownwardAdjustment = rounded < lastLoad - 1e-4,
                referenceLoadKg = lastLoad,
            )
        }

        val isEffectiveTransition = EffectiveSetFatigueModel.isEffectivePlannedSet(nextSet) &&
            (previousPlannedSet == null || EffectiveSetFatigueModel.isEffectivePlannedSet(previousPlannedSet))
        val explicitHigherLoad = nextSet.weight != null &&
            nextSet.weight > 0.0 &&
            previousPlannedSet?.weight != null &&
            nextSet.weight > previousPlannedSet.weight + 1e-4
        val repChanged = nextTargetReps != null && nextTargetReps != last.reps

        if (isEffectiveTransition && !explicitHigherLoad) {
            val drop = EffectiveSetFatigueModel.liveDropFraction(
                actualRpe = actualRpe,
                actualRir = actualRir?.toDouble(),
                reachedFailure = isExplicitFailure(last),
                previousPlannedSet = previousPlannedSet,
                completedEffectiveCount = completedCount,
            )
            val fatiguedBase = repProjectedBase * (1.0 - drop)
            val nearestFatigued = LoadRounding.roundToStep(fatiguedBase, safeStep, LoadRoundDirection.NEAREST)
            val shouldGuardStall = nearestFatigued >= lastLoad - 1e-4 &&
                (nextTargetReps == null || nextTargetReps >= last.reps) &&
                lastLoad > safeStep &&
                (safeStep / lastLoad) <= 0.08
            val finalWeight = if (shouldGuardStall) {
                val floored = LoadRounding.roundToStep(fatiguedBase, safeStep, LoadRoundDirection.FLOOR)
                if (floored < lastLoad - 1e-4) floored
                else LoadRounding.roundToStep((lastLoad - safeStep).coerceAtLeast(safeStep), safeStep, LoadRoundDirection.NEAREST)
            } else {
                nearestFatigued
            }
            val lowered = finalWeight < lastLoad - 1e-4
            val dropPct = (drop * 100.0).roundToInt().coerceAtLeast(1)
            return IntraSessionLoadSuggestion(
                weightKg = finalWeight,
                reason = when {
                    lowered && repChanged -> "Fatiga (-$dropPct %) y ajuste a $nextTargetReps reps · serie $completedCount"
                    lowered -> "Fatiga acumulada (-$dropPct %) · serie $completedCount"
                    repChanged -> "Ajustado a $nextTargetReps reps · serie $completedCount"
                    else -> "Basado en serie $completedCount"
                },
                isAdjusted = lowered || repChanged,
                isDownwardAdjustment = lowered,
                referenceLoadKg = if (lowered) lastLoad else null,
            )
        }

        val roundedCarryover = LoadRounding.roundToStep(repProjectedBase, safeStep, LoadRoundDirection.NEAREST)
        val roundedChanged = repChanged &&
            kotlin.math.abs(roundedCarryover - LoadRounding.roundToStep(lastLoad, safeStep, LoadRoundDirection.NEAREST)) > 1e-4
        val isDownward = roundedChanged && roundedCarryover < lastLoad - 1e-4
        return IntraSessionLoadSuggestion(
            weightKg = roundedCarryover,
            reason = if (roundedChanged) "Ajustado a $nextTargetReps reps · serie $completedCount" else "Basado en serie $completedCount",
            isAdjusted = roundedChanged,
            isDownwardAdjustment = isDownward,
            referenceLoadKg = if (isDownward) lastLoad else null,
        )
    }

    /**
     * Progresión determinista entre sesiones:
     * - Si el usuario cumplió o superó reps, ROM e intensidad, NUNCA retrocede por debajo del peso real levantado
     *   (ni siquiera cuando el plan traía un authored más bajo).
     * - Si falló reps, tuvo ROM < 100%, error técnico o sobrepasó la intensidad, ajusta de forma realista
     *   usando e1RM (StrengthModel) con bandas de seguridad.
     */
    fun suggestCrossSessionLoad(
        previousActual: CompletedSet,
        targetSet: ExerciseSet,
        authoredWeight: Double?,
        stepKg: Double = LoadRounding.DEFAULT_INCREMENT_KG,
    ): CrossSessionLoadResult? {
        val prevWeight = LoadSuggestionEngine.inputLoad(previousActual, LoadModeV2.LOAD)
        if (!prevWeight.isFinite() || prevWeight <= 0.0 || previousActual.reps <= 0) return null
        val safeStep = stepKg.takeIf { it.isFinite() && it > 0.0 } ?: LoadRounding.DEFAULT_INCREMENT_KG

        val prevPlannedRange = previousActual.recordedPayloadV3?.plannedRepRange
        val prevPlannedSnapshot = previousActual.recordedPayloadV3?.plannedTargetSnapshot?.roundToInt()?.takeIf { it > 0 }
            ?: previousActual.setOutcomeV2?.plannedTarget?.roundToInt()?.takeIf { it > 0 }
        val prevPlannedMinReps = prevPlannedRange?.min
            ?: prevPlannedSnapshot
            ?: targetSet.targetRepsRange?.min
            ?: targetSet.targetReps
            ?: targetSet.plannedRepAnchor()
        val prevPlannedMaxReps = prevPlannedRange?.max
            ?: prevPlannedSnapshot
            ?: targetSet.targetRepsRange?.max
            ?: targetSet.targetReps
            ?: targetSet.plannedRepAnchor()

        val actualFailure = isExplicitFailure(previousActual)
        val actualRpe = resolvedRpe(previousActual)
        val actualRir = effectiveRir(previousActual)
        val targetRpe = targetSet.targetRPE
            ?: targetSet.targetRIR?.let { 10.0 - it }
            ?: if (targetSet.isFailure || targetSet.intensityMode == IntensityMode.FAILURE) 10.0 else null
        val targetToFailure = targetSet.isFailure || targetSet.intensityMode == IntensityMode.FAILURE ||
            targetSet.targetRIR == 0 || (targetSet.targetRPE ?: 0.0) >= 10.0

        val metReps = prevPlannedMinReps == null || previousActual.reps >= prevPlannedMinReps
        val rom = previousActual.rom ?: previousActual.recordedPayloadV3?.romPercent
        val hasExecutionIssue = isExecutionIssue(previousActual)
        val metRom = (rom == null || rom >= 100) && !hasExecutionIssue
        val metIntensity = when {
            targetToFailure -> true
            targetRpe != null && actualRpe != null -> actualRpe <= targetRpe + 1.0
            else -> true
        }

        if (metReps && metRom && metIntensity) {
            val newTargetReps = targetSet.targetReps ?: targetSet.plannedRepAnchor()
            val prevRangeLow = prevPlannedMinReps ?: previousActual.reps
            val prevRangeHigh = prevPlannedMaxReps ?: prevRangeLow
            val repTargetChanged = newTargetReps != null &&
                newTargetReps != previousActual.reps &&
                newTargetReps !in prevRangeLow..prevRangeHigh

            if (repTargetChanged) {
                val e1rm = StrengthModel.estimate1RM(
                    weight = prevWeight,
                    reps = previousActual.reps,
                    rir = if (actualFailure) 0 else actualRir?.roundToInt(),
                    rpe = if (actualRir == null) actualRpe else null,
                    toFailure = actualFailure,
                )
                val projected = if (e1rm > 0.0) {
                    StrengthModel.weightFor(e1rm, targetSet.copy(targetReps = newTargetReps))
                } else null
                if (projected != null && projected.isFinite() && projected > 0.0) {
                    val rounded = LoadRounding.roundToStep(projected, safeStep, LoadRoundDirection.NEAREST)
                        .coerceAtLeast(safeStep)
                    val isDownward = rounded < prevWeight - 1e-4
                    return CrossSessionLoadResult(
                        weightKg = rounded,
                        isDownwardAdjustment = isDownward,
                        referenceLoadKg = prevWeight,
                        reason = "Ajustado a $newTargetReps reps desde sesión previa",
                    )
                }
            }

            val roundedPrev = LoadRounding.roundToStep(prevWeight, safeStep, LoadRoundDirection.NEAREST)
                .coerceAtLeast(safeStep)
            val hasValidPlanStepUp = authoredWeight != null &&
                authoredWeight.isFinite() &&
                authoredWeight > prevWeight + 1e-4 &&
                authoredWeight <= prevWeight * 1.10
            if (hasValidPlanStepUp) {
                val roundedAuthored = LoadRounding.roundToStep(authoredWeight!!, safeStep, LoadRoundDirection.NEAREST)
                    .coerceAtLeast(safeStep)
                return CrossSessionLoadResult(
                    weightKg = roundedAuthored,
                    isDownwardAdjustment = false,
                    referenceLoadKg = prevWeight,
                    reason = "Progresión del plan sobre sesión previa",
                )
            }
            if (targetRpe != null && actualRpe != null && actualRpe <= targetRpe - 1.5) {
                val bumped = LoadRounding.roundToStep(prevWeight + safeStep, safeStep, LoadRoundDirection.NEAREST)
                    .coerceAtLeast(safeStep)
                return CrossSessionLoadResult(
                    weightKg = bumped,
                    isDownwardAdjustment = false,
                    referenceLoadKg = prevWeight,
                    reason = "Margen técnico disponible · +${safeStep.toString().removeSuffix(".0")} kg",
                )
            }
            return CrossSessionLoadResult(
                weightKg = roundedPrev,
                isDownwardAdjustment = false,
                referenceLoadKg = prevWeight,
                reason = "Último antecedente comparable de la etiqueta",
            )
        }

        // Case B: missed reps, incomplete ROM / execution error, or severe intensity overshoot.
        val rirForEstimate = if (actualFailure) 0 else actualRir?.roundToInt()
        val e1rm = StrengthModel.estimate1RM(
            weight = prevWeight,
            reps = previousActual.reps.coerceAtLeast(1),
            rir = rirForEstimate,
            rpe = if (actualRir == null) actualRpe else null,
            toFailure = actualFailure,
        )
        val targetRepsForProj = targetSet.targetReps
            ?: targetSet.plannedRepAnchor()
            ?: prevPlannedMinReps
            ?: previousActual.reps
        val projected = if (e1rm > 0.0) {
            StrengthModel.weightFor(e1rm, targetSet.copy(targetReps = targetRepsForProj))
        } else null

        val minAllowed = LoadRounding.roundToStep(prevWeight * 0.75, safeStep, LoadRoundDirection.FLOOR)
            .coerceAtLeast(safeStep)
        val romErrorCap = LoadRounding.roundToStep(prevWeight * 0.85, safeStep, LoadRoundDirection.FLOOR)
            .coerceAtLeast(safeStep)
        val rawFloorPrev = LoadRounding.roundToStep(prevWeight - 1e-4, safeStep, LoadRoundDirection.FLOOR)
        val oneStepBelow = (if (rawFloorPrev < prevWeight - 1e-4) rawFloorPrev else rawFloorPrev - safeStep)
            .coerceAtLeast(safeStep)

        val candidate = projected?.takeIf { it.isFinite() && it > 0.0 }?.let {
            LoadRounding.roundToStep(it, safeStep, LoadRoundDirection.FLOOR).coerceAtLeast(safeStep)
        } ?: LoadRounding.roundToStep(prevWeight * 0.90, safeStep, LoadRoundDirection.FLOOR)
            .coerceAtLeast(safeStep)

        val cappedWeight = if (!metRom) {
            minOf(candidate, romErrorCap, oneStepBelow).coerceAtLeast(minAllowed)
        } else {
            minOf(candidate, oneStepBelow).coerceAtLeast(minAllowed)
        }

        val reason = when {
            !metRom -> "Carga ajustada · ROM o ejecución en sesión previa"
            !metReps -> "Carga ajustada a reps objetivo desde sesión previa"
            else -> "Carga ajustada por esfuerzo en sesión previa"
        }
        return CrossSessionLoadResult(
            weightKg = cappedWeight,
            isDownwardAdjustment = cappedWeight < prevWeight - 1e-4,
            referenceLoadKg = prevWeight,
            reason = reason,
        )
    }

    private fun isEligiblePriorSet(
        actual: CompletedSet,
        expectedSide: String?,
        expectedLoadMode: LoadModeV2,
        expectedUnitMode: UnitModeV2,
    ): Boolean {
        if (actual.isWarmup || actual.skipped || actual.side != expectedSide ||
            actual.techniqueStatus == RecordedTechniqueStatus.OPEN ||
            actual.dropSets.isNotEmpty() || actual.restPauses.isNotEmpty() ||
            (actual.performedPurpose() != null && actual.performedPurpose() != SetPurpose.NONE)
        ) return false
        val actualMode = actual.loadMode ?: actual.recordedPayloadV3?.loadInputMode ?: actual.homologatedResultV3?.loadMode ?: LoadModeV2.LOAD
        val actualUnit = actual.recordedPayloadV3?.unitMode ?: actual.homologatedResultV3?.unitMode ?: UnitModeV2.REPS
        return expectedLoadMode == LoadModeV2.LOAD && actualMode == LoadModeV2.LOAD &&
            expectedUnitMode == UnitModeV2.REPS && actualUnit == UnitModeV2.REPS &&
            actual.weight > 0.0 && actual.reps > 0
    }

    private fun isExecutionIssue(set: CompletedSet): Boolean =
        set.isFailedSet ||
            set.failureReason == "execution_error" ||
            set.recordedPayloadV3?.executionError == true ||
            set.recordedPayloadV3?.failedSet == true

    private fun isExplicitFailure(set: CompletedSet): Boolean =
        set.isFailure || set.isFailedSet ||
            set.recordedPayloadV3?.reachedFailure == true || set.recordedPayloadV3?.failedSet == true ||
            set.actualIntensityMode == IntensityMode.FAILURE

    internal fun effectiveRir(set: CompletedSet): Double? {
        if (isExplicitFailure(set)) return 0.0
        val explicitRir = set.rir?.toDouble()
            ?: set.actualIntensityValue?.takeIf { set.actualIntensityMode == IntensityMode.RIR && it.isFinite() }
        if (explicitRir != null) return explicitRir.coerceIn(0.0, 10.0)
        val explicitRpe = set.rpe
            ?: set.actualIntensityValue?.takeIf { set.actualIntensityMode == IntensityMode.RPE && it.isFinite() }
        return explicitRpe?.let { (10.0 - it).coerceIn(0.0, 10.0) }
    }

    private fun resolvedRpe(set: CompletedSet): Double? {
        if (isExplicitFailure(set)) return 10.0
        val explicitRpe = set.rpe ?: set.actualIntensityValue
            ?.takeIf { set.actualIntensityMode == IntensityMode.RPE && it.isFinite() }
        if (explicitRpe != null) return explicitRpe.coerceIn(1.0, 10.0)
        val explicitRir = set.rir?.toDouble() ?: set.actualIntensityValue
            ?.takeIf { set.actualIntensityMode == IntensityMode.RIR && it.isFinite() }
        return explicitRir?.let { (10.0 - it).coerceIn(1.0, 10.0) }
    }
}
