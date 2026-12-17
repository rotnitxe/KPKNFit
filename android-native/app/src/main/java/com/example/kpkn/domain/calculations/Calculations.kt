package com.example.kpkn.domain.calculations

import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.MobilitySeries
import com.example.kpkn.data.models.SmartLoadBasis
import com.example.kpkn.data.models.TrainingMode
import com.example.kpkn.data.models.UnilateralTarget
import com.example.kpkn.data.models.supersetGroupRefOrLegacyId
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.data.models.plannedRepAnchor
import com.example.kpkn.domain.exercises.resolvedCanonicalExerciseId
import com.example.kpkn.data.protocols.LoadBasis
import com.example.kpkn.domain.training.Apre
import com.example.kpkn.domain.training.TrainingMaxResolver
import com.example.kpkn.domain.training.observedApreXrmBlock
import com.example.kpkn.domain.training.resolveLiveApreBlock
import com.example.kpkn.domain.performance.StrengthModel
import com.example.kpkn.domain.workout.EffectiveSetFatigueModel
import com.example.kpkn.domain.workout.LoadSuggestionEngine
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt

// ─── Adaptadores heredados de 1RM ────────────────────────────────────────────

/** Version vigente de los snapshots de capacidad; los anteriores se conservan como historia. */
const val CAPACITY_ESTIMATOR_VERSION = 2
const val WORKOUT_DERIVED_ESTIMATOR_VERSION = 4

/** El modelo único sustituye las fórmulas seleccionables anteriores. */
@Deprecated("Usa StrengthModel.estimate1RM")
fun calculateBrzycki1RM(weight: Double, reps: Int, isAmrap: Boolean = false): Double =
    StrengthModel.estimate1RM(weight, reps, isAmrap = isAmrap)

@Deprecated("Usa StrengthModel.estimate1RM")
fun calculateEpley1RM(weight: Double, reps: Int): Double = StrengthModel.estimate1RM(weight, reps)

@Deprecated("Usa StrengthModel.estimate1RM")
fun calculateLander1RM(weight: Double, reps: Int): Double = StrengthModel.estimate1RM(weight, reps)

@Deprecated("Usa StrengthModel.estimate1RM")
fun calculateHybrid1RM(weight: Double, reps: Int, isAmrap: Boolean = false): Double =
    StrengthModel.estimate1RM(weight, reps, isAmrap = isAmrap)

@Deprecated("Usa StrengthModel.weightFor")
fun calculateWeightFrom1RM(e1rm: Double, reps: Int): Double = StrengthModel.weightFor(e1rm, reps)

@Deprecated("Usa StrengthModel.weightFor")
fun calculateWeightFrom1RMAndIntensity(reference1RM: Double, set: ExerciseSet): Double? =
    StrengthModel.weightFor(reference1RM, set)

fun calculateGeneralizedCapacity(load: Double, metric: Double): Double {
    if (load <= 0 || metric <= 0) return 0.0
    if (metric <= 1.0) return load
    val normalizedMetric = metric.coerceAtMost(300.0)
    val capacity = when {
        normalizedMetric <= 10.0 -> load * (36.0 / (37.0 - normalizedMetric))
        normalizedMetric <= 20.0 -> load * (1.0 + normalizedMetric / 30.0)
        else -> load * (1 + 20.0 / 30.0) * (1 + (normalizedMetric - 20.0) / 80.0).pow(0.9)
    }
    return round(capacity * 10.0) / 10.0
}

fun calculateLoadFromGeneralizedCapacity(capacity: Double, metric: Double): Double {
    if (capacity <= 0 || metric <= 0) return 0.0
    if (metric <= 1.0) return capacity
    val normalizedMetric = metric.coerceAtMost(300.0)
    val load = when {
        normalizedMetric <= 10.0 -> capacity * ((37.0 - normalizedMetric) / 36.0)
        normalizedMetric <= 20.0 -> capacity / (1.0 + normalizedMetric / 30.0)
        else -> capacity / ((1 + 20.0 / 30.0) * (1 + (normalizedMetric - 20.0) / 80.0).pow(0.9))
    }
    return round(load * 10.0) / 10.0
}

fun estimateRepsFromPercent1RM(percent: Double): Int {
    val boundedPercent = percent.coerceIn(45.0, 100.0)
    return (1..30).minByOrNull { reps ->
        kotlin.math.abs(estimatePercent1RM(reps) - boundedPercent)
    } ?: 1
}

private fun roundSuggestedLoad(weight: Double): Double {
    // Saltos de 0.25 kg, nuncaando a ≤2 decimales.
    val stepped = (weight * 4.0).roundToInt() / 4.0
    return kotlin.math.round(stepped * 100.0) / 100.0
}

private fun assistanceFactor(metric: Double): Double {
    if (metric <= 0.0) return 0.0
    val normalizedMetric = metric.coerceAtMost(300.0)
    return when {
        normalizedMetric <= 1.0 -> 1.0
        normalizedMetric <= 10.0 -> 36.0 / (37.0 - normalizedMetric)
        normalizedMetric <= 20.0 -> 1.0 + normalizedMetric / 30.0
        else -> (1 + 20.0 / 30.0) * (1 + (normalizedMetric - 20.0) / 80.0).pow(0.9)
    }
}

private fun calculateAssistedLoadFromPr(
    prAssistance: Double,
    prMetric: Double,
    targetMetric: Double,
): Double {
    if (prAssistance <= 0.0 || prMetric <= 0.0 || targetMetric <= 0.0) return 0.0
    val prFactor = assistanceFactor(prMetric)
    if (prFactor <= 0.0) return 0.0
    val targetFactor = assistanceFactor(targetMetric)
    return prAssistance * (targetFactor / prFactor)
}

/** Lastre kg from a lastre PR (kg × metric), never treating that PR weight as a barbell 1RM. */
private fun calculateLastreLoadFromPr(
    prLastre: Double,
    prMetric: Double,
    targetMetric: Double,
): Double {
    if (prLastre <= 0.0 || prMetric <= 0.0 || targetMetric <= 0.0) return 0.0
    val capacity = calculateGeneralizedCapacity(prLastre, prMetric)
    return calculateLoadFromGeneralizedCapacity(capacity, targetMetric)
}

private fun plannedMetricForMode(set: ExerciseSet, trainingMode: TrainingMode): Double? = when (trainingMode) {
    TrainingMode.TIME -> set.targetDuration?.toDouble()
    TrainingMode.SOLO_RPE -> null
    else -> set.plannedRepAnchor()?.toDouble()
}

private fun effectiveMetricForSuggestion(set: ExerciseSet, trainingMode: TrainingMode): Double? {
    if (trainingMode == TrainingMode.RM) {
        val percent = set.targetPercentageRM ?: return null
        return estimateRepsFromPercent1RM(percent).toDouble()
    }
    val baseMetric = plannedMetricForMode(set, trainingMode) ?: return null
    return when (trainingMode) {
        TrainingMode.REPS -> when {
            set.intensityMode == IntensityMode.FAILURE ||
                set.purpose.isAmrap ||
                set.intensityMode == IntensityMode.SOLO_RM -> baseMetric
            set.targetRIR != null -> baseMetric + set.targetRIR
            set.targetRPE != null -> baseMetric + (10 - set.targetRPE).roundToInt()
            else -> baseMetric + 2.0
        }
        TrainingMode.TIME,
        TrainingMode.DISTANCE,
        TrainingMode.CUSTOM,
        -> {
            val multiplier = when {
                set.intensityMode == IntensityMode.FAILURE ||
                    set.purpose.isAmrap -> 1.0
                set.targetRIR != null -> 1.0 + (set.targetRIR * 0.05)
                set.targetRPE != null -> 1.0 + ((10.0 - set.targetRPE).coerceAtLeast(0.0) * 0.05)
                else -> 1.10
            }
            (baseMetric * multiplier).coerceAtLeast(1.0)
        }
        TrainingMode.SOLO_RPE -> null
        TrainingMode.RM -> null
        TrainingMode.AMRAP -> baseMetric
    }
}

fun resolveReferenceCapacity(exercise: Exercise): Double? {
    exercise.reference1RM?.takeIf { it > 0.0 }?.let { return it }
    val pr = exercise.prFor1RM ?: return null
    if (pr.weight <= 0 || pr.reps <= 0) return null
    val rir = pr.effortValue?.toInt()?.takeIf { pr.effortMode == com.example.kpkn.data.models.PrEffortMode.RIR }
    val rpe = pr.effortValue?.takeIf { pr.effortMode == com.example.kpkn.data.models.PrEffortMode.RPE }
    val toFailure = pr.effortMode == com.example.kpkn.data.models.PrEffortMode.FAILURE
    return when (exercise.trainingMode) {
        TrainingMode.REPS,
        TrainingMode.RM,
        -> StrengthModel.estimate1RM(pr.weight, pr.reps, rir = rir, rpe = rpe, toFailure = toFailure)
        TrainingMode.TIME,
        TrainingMode.DISTANCE,
        TrainingMode.CUSTOM,
        -> calculateGeneralizedCapacity(pr.weight, pr.reps.toDouble())
        TrainingMode.SOLO_RPE -> null
        TrainingMode.AMRAP -> StrengthModel.estimate1RM(pr.weight, pr.reps, rir = rir, rpe = rpe, toFailure = toFailure)
    }
}

fun resolveReferenceCapacity(
    exercise: Exercise,
    history: List<WorkoutLog>,
): Double? {
    resolveReferenceCapacity(exercise)?.let { return it }

    val canonicalId = exercise.resolvedCanonicalExerciseId()
    return history.asSequence()
        .flatMap { it.completedExercises.asSequence() }
        .filter { completed -> completed.resolvedCanonicalExerciseId() == canonicalId }
        .flatMap { completed -> completed.sets.asSequence() }
        .filter { set ->
            !set.isWarmup &&
                !set.skipped &&
                com.example.kpkn.domain.workout.CompletedSetLoadSemantics.supportsEstimatedOneRm(set) &&
                (com.example.kpkn.domain.workout.CompletedSetLoadSemantics.externalLoadKg(set) ?: 0.0) > 0.0 &&
                set.reps > 0
        }
        .map { set -> StrengthModel.estimate1RM(set) }
        .filter { it.isFinite() && it > 0.0 }
        .maxOrNull()
}

enum class SmartLoadReferenceSource { ONE_RM, EXPLICIT_TRAINING_MAX, RECIPE_TRAINING_MAX, DEFAULT_TRAINING_MAX }

data class SmartLoadReference(val basis: SmartLoadBasis, val kilograms: Double, val source: SmartLoadReferenceSource)

/** Resolves only the optional smart-load preference. Explicit set.loadBasis prescriptions use their own reference. */
fun resolveSmartLoadReference(exercise: Exercise, history: List<WorkoutLog> = emptyList()): SmartLoadReference? {
    val basis = exercise.smartLoadBasis ?: SmartLoadBasis.ONE_RM
    if (basis == SmartLoadBasis.ONE_RM) {
        val oneRm = if (history.isEmpty()) resolveReferenceCapacity(exercise) else resolveReferenceCapacity(exercise, history)
        return oneRm?.takeIf { it.isFinite() && it > 0.0 }
            ?.let { SmartLoadReference(basis, it, SmartLoadReferenceSource.ONE_RM) }
    }

    exercise.referenceTrainingMax?.takeIf { it.isFinite() && it > 0.0 }?.let {
        return SmartLoadReference(basis, it, SmartLoadReferenceSource.EXPLICIT_TRAINING_MAX)
    }
    val capacity = (if (history.isEmpty()) resolveReferenceCapacity(exercise) else resolveReferenceCapacity(exercise, history))
        ?: return null
    val recipeFraction = exercise.loadReference?.metadata?.tmFraction
        ?.takeIf { it.isFinite() && it > 0.0 && it <= 1.0 }
    val fraction = recipeFraction ?: 0.90
    val source = if (recipeFraction == null) SmartLoadReferenceSource.DEFAULT_TRAINING_MAX
        else SmartLoadReferenceSource.RECIPE_TRAINING_MAX
    return (capacity * fraction).takeIf { it.isFinite() && it > 0.0 }
        ?.let { SmartLoadReference(basis, it, source) }
}

private fun generatedLoadReference(exercise: Exercise, set: ExerciseSet, history: List<WorkoutLog>?): Double? {
    fun oneRm() = if (history.isNullOrEmpty()) resolveReferenceCapacity(exercise) else resolveReferenceCapacity(exercise, history)
    return when (set.loadBasis) {
        null -> if (history.isNullOrEmpty()) resolveSmartLoadReference(exercise)?.kilograms
            else resolveSmartLoadReference(exercise, history)?.kilograms
        LoadBasis.PERCENT_1RM -> oneRm()
        LoadBasis.PERCENT_TM -> exercise.referenceTrainingMax?.takeIf { it.isFinite() && it > 0.0 }
        else -> oneRm()
    }
}

/** PERCENT_TM declares the reference base, not authorship or a guessed history 1RM. */
private fun explicitTrainingMaxLoad(exercise: Exercise, set: ExerciseSet): Double? {
    val trainingMax = exercise.referenceTrainingMax?.takeIf { it.isFinite() && it > 0.0 } ?: return null
    val percent = set.targetPercentageRM?.takeIf { it.isFinite() && it > 0.0 } ?: return null
    return TrainingMaxResolver.loadKg(percent, trainingMax)?.takeIf { it.isFinite() && it > 0.0 }
}

/**
 * Referencia (kg) sobre la que se lee el `targetPercentageRM` de [set], según su base de carga:
 * - `PERCENT_TM`: SOLO el TM declarado (`referenceTrainingMax`); jamás el 1RM ni una capacidad deducida;
 * - cualquier otra base con porcentaje (`PERCENT_1RM`, `PERCENT_DESIRED_MAX`, sin base...): el 1RM declarado
 *   (`reference1RM`), que siempre significa 1RM.
 * null = falta la referencia de esa base (la carga queda pendiente, nunca se rellena con la otra).
 */
fun percentLoadReferenceKg(exercise: Exercise, set: ExerciseSet): Double? {
    val reference = if (set.loadBasis == LoadBasis.PERCENT_TM) exercise.referenceTrainingMax else exercise.reference1RM
    return reference?.takeIf { it.isFinite() && it > 0.0 }
}

/** Kg de un `%RM` declarado leído sobre la referencia de su base ([percentLoadReferenceKg]); null si falta el porcentaje o la referencia. */
fun percentLoadKg(exercise: Exercise, set: ExerciseSet): Double? {
    val percent = set.targetPercentageRM?.takeIf { it.isFinite() && it > 0.0 } ?: return null
    val reference = percentLoadReferenceKg(exercise, set) ?: return null
    return (percent / 100.0 * reference).takeIf { it.isFinite() && it > 0.0 }
}

/**
 * `%RM` de [set] expresado sobre el 1RM: el porcentaje tal cual para las bases de 1RM; para `PERCENT_TM`, el porcentaje por
 * TM ÷ 1RM (con el TM y el 1RM declarados). null si no hay porcentaje o no se puede convertir (nunca mezcla las bases).
 */
fun percentOfOneRm(exercise: Exercise, set: ExerciseSet): Double? {
    val percent = set.targetPercentageRM?.takeIf { it.isFinite() && it > 0.0 } ?: return null
    if (set.loadBasis != LoadBasis.PERCENT_TM) return percent
    val trainingMax = percentLoadReferenceKg(exercise, set) ?: return null
    val oneRm = exercise.reference1RM?.takeIf { it.isFinite() && it > 0.0 } ?: return null
    return percent * trainingMax / oneRm
}

/** Qué referencia falta para resolver los `%RM` declarados de un ejercicio, separada por base (1RM o TM). */
data class MissingPercentReferences(val oneRm: Boolean, val trainingMax: Boolean) {
    val any: Boolean get() = oneRm || trainingMax
}

/**
 * Las series `PERCENT_TM` necesitan el TM; las demás con porcentaje, el 1RM ([resolved1RM], que puede venir de un PR).
 * Un TM no sustituye a un 1RM ni al revés: cada base avisa de su propia falta.
 */
fun missingPercentReferences(exercise: Exercise, resolved1RM: Double?): MissingPercentReferences {
    val withPercent = exercise.sets.filter { it.targetPercentageRM != null }
    val needsTm = withPercent.any { it.loadBasis == LoadBasis.PERCENT_TM } &&
        withPercent.first { it.loadBasis == LoadBasis.PERCENT_TM }.let { percentLoadReferenceKg(exercise, it) } == null
    val needsOneRm = withPercent.any { it.loadBasis != LoadBasis.PERCENT_TM } && resolved1RM == null
    return MissingPercentReferences(oneRm = needsOneRm, trainingMax = needsTm)
}

private fun resolveApreBlockSetWeight(
    exercise: Exercise,
    set: ExerciseSet,
    history: List<WorkoutLog>?,
): Double? {
    if (exercise.trainingMode == TrainingMode.RM &&
        set.loadBasis == LoadBasis.PERCENT_TM &&
        observedApreXrmBlock(exercise) == null
    ) {
        return null
    }
    val apreBlock = resolveLiveApreBlock(exercise) ?: return null
    val blockIdx = apreBlock.indices.indexOfFirst { idx -> exercise.sets.getOrNull(idx)?.id == set.id }
    if (blockIdx < 0) return null
    set.weight?.takeIf { it.isFinite() && it > 0.0 }?.let { return it }
    val step = Apre.resolveBlockIncrementKg(
        blockIncrementKg = exercise.apreBlock?.incrementKg,
        recipeIncrementKg = exercise.loadReference?.metadata?.loadIncrementKg,
    )
    observedApreXrmBlock(exercise)?.let {
        val capturedXrm = exercise.loadReference?.capturedLoadKg?.takeIf { kg -> kg.isFinite() && kg > 0.0 }
        if (capturedXrm != null) {
            val fraction = when (blockIdx) {
                0 -> Apre.SET1_FRACTION
                1 -> Apre.SET2_FRACTION
                else -> 1.0
            }
            return LoadSuggestionEngine.roundLoad(capturedXrm * fraction, step)
        }
    }
    val oneRm = generatedLoadReference(exercise, set, history) ?: return null
    return Apre.block(oneRm, apreBlock.variant, step).getOrNull(blockIdx)?.loadKg
}

fun calculateSuggestedLoad(exercise: Exercise, set: ExerciseSet): Double? =
    calculateSuggestedLoadInternal(exercise, set, side = null)

private fun calculateSuggestedLoadInternal(
    exercise: Exercise,
    set: ExerciseSet,
    side: String?,
): Double? {
    val loadMode = set.loadModeV2 ?: LoadModeV2.LOAD
    if (loadMode == LoadModeV2.BODYWEIGHT) return 0.0
    if (loadMode == LoadModeV2.ASSISTED || loadMode == LoadModeV2.LASTRE) {
        val pr = exercise.prFor1RM ?: return null
        val targetMetric = effectiveMetricForSuggestion(set, exercise.trainingMode) ?: return null
        val suggested = if (loadMode == LoadModeV2.ASSISTED) {
            calculateAssistedLoadFromPr(
                prAssistance = pr.weight,
                prMetric = pr.reps.toDouble(),
                targetMetric = targetMetric,
            )
        } else {
            val baseLastre = calculateLastreLoadFromPr(
                prLastre = pr.weight,
                prMetric = pr.reps.toDouble(),
                targetMetric = targetMetric,
            )
            if (EffectiveSetFatigueModel.isEffectivePlannedSet(set)) {
                baseLastre * EffectiveSetFatigueModel.cumulativePlannedRetention(exercise, set, side)
            } else baseLastre
        }
        return if (suggested > 0.0) roundSuggestedLoad(suggested) else null
    }

    resolveApreBlockSetWeight(exercise, set, history = null)?.let { return it }

    if (exercise.trainingMode == TrainingMode.RM && set.loadBasis == LoadBasis.PERCENT_TM) {
        return explicitTrainingMaxLoad(exercise, set)
    }
    val referenceCapacity = generatedLoadReference(exercise, set, null) ?: return null
    val rawSuggested = when (exercise.trainingMode) {
        TrainingMode.RM -> {
            val percent = (set.targetPercentageRM ?: estimatePercent1RM(set.plannedRepAnchor() ?: 1)).coerceIn(40.0, 100.0)
            referenceCapacity * percent / 100.0
        }
        TrainingMode.SOLO_RPE -> null
        TrainingMode.REPS -> {
            val effectiveMetric = effectiveMetricForSuggestion(set, exercise.trainingMode)?.roundToInt() ?: return null
            StrengthModel.weightFor(referenceCapacity, effectiveMetric)
        }
        TrainingMode.TIME,
        TrainingMode.DISTANCE,
        TrainingMode.CUSTOM,
        -> {
            val effectiveMetric = effectiveMetricForSuggestion(set, exercise.trainingMode) ?: return null
            calculateLoadFromGeneralizedCapacity(referenceCapacity, effectiveMetric)
        }
        TrainingMode.AMRAP -> {
            val effectiveMetric = effectiveMetricForSuggestion(set, exercise.trainingMode)?.roundToInt() ?: return null
            StrengthModel.weightFor(referenceCapacity, effectiveMetric)
        }
    } ?: return null
    val appliesFatigue = (exercise.trainingMode == TrainingMode.REPS || exercise.trainingMode == TrainingMode.AMRAP) &&
        EffectiveSetFatigueModel.isEffectivePlannedSet(set)
    val suggested = if (appliesFatigue) {
        rawSuggested * EffectiveSetFatigueModel.cumulativePlannedRetention(exercise, set, side)
    } else rawSuggested
    return if (suggested > 0.0) roundSuggestedLoad(suggested) else null
}

fun calculateSuggestedLoadForTarget(
    exercise: Exercise,
    set: ExerciseSet,
    sideTarget: UnilateralTarget?,
    side: String? = null,
): Double? {
    if (sideTarget == null) return calculateSuggestedLoadInternal(exercise, set, side)
    val resolvedSide = side ?: when {
        sideTarget === set.leftTarget || sideTarget == set.leftTarget -> "L"
        sideTarget === set.rightTarget || sideTarget == set.rightTarget -> "R"
        else -> null
    }
    val effectiveIntensityMode = sideTarget.intensityMode ?: set.intensityMode
    val isFailure = effectiveIntensityMode == IntensityMode.FAILURE
    val projectedSet = set.copy(
        weight = sideTarget.weight,
        targetReps = sideTarget.targetReps ?: set.targetReps,
        targetRepsRange = sideTarget.targetRepsRange,
        targetDuration = sideTarget.targetDuration ?: set.targetDuration,
        plannedTargetV2 = sideTarget.targetValue ?: set.plannedTargetV2,
        intensityMode = effectiveIntensityMode,
        targetRPE = if (isFailure) null else sideTarget.targetRPE,
        targetRIR = if (isFailure) null else sideTarget.targetRIR,
        isFailure = isFailure,
    )
    return calculateSuggestedLoadInternal(exercise, projectedSet, resolvedSide)
}

fun calculateSuggestedLoad(
    exercise: Exercise,
    set: ExerciseSet,
    history: List<WorkoutLog>,
): Double? {
    val loadMode = set.loadModeV2 ?: LoadModeV2.LOAD
    if (loadMode == LoadModeV2.BODYWEIGHT) return 0.0
    if (loadMode == LoadModeV2.ASSISTED || loadMode == LoadModeV2.LASTRE) {
        val pr = exercise.prFor1RM ?: return null
        val targetMetric = effectiveMetricForSuggestion(set, exercise.trainingMode) ?: return null
        val suggested = if (loadMode == LoadModeV2.ASSISTED) {
            calculateAssistedLoadFromPr(
                prAssistance = pr.weight,
                prMetric = pr.reps.toDouble(),
                targetMetric = targetMetric,
            )
        } else {
            val baseLastre = calculateLastreLoadFromPr(
                prLastre = pr.weight,
                prMetric = pr.reps.toDouble(),
                targetMetric = targetMetric,
            )
            if (EffectiveSetFatigueModel.isEffectivePlannedSet(set)) {
                baseLastre * EffectiveSetFatigueModel.cumulativePlannedRetention(exercise, set)
            } else baseLastre
        }
        return if (suggested > 0.0) roundSuggestedLoad(suggested) else null
    }

    resolveApreBlockSetWeight(exercise, set, history = history)?.let { return it }

    if (exercise.trainingMode == TrainingMode.RM && set.loadBasis == LoadBasis.PERCENT_TM) {
        return explicitTrainingMaxLoad(exercise, set)
    }
    val referenceCapacity = generatedLoadReference(exercise, set, history) ?: return null
    val rawSuggested = when (exercise.trainingMode) {
        TrainingMode.RM -> {
            val percent = (set.targetPercentageRM ?: estimatePercent1RM(set.plannedRepAnchor() ?: 1)).coerceIn(40.0, 100.0)
            referenceCapacity * percent / 100.0
        }
        TrainingMode.SOLO_RPE -> null
        TrainingMode.REPS -> {
            val effectiveMetric = effectiveMetricForSuggestion(set, exercise.trainingMode)?.roundToInt() ?: return null
            StrengthModel.weightFor(referenceCapacity, effectiveMetric)
        }
        TrainingMode.TIME,
        TrainingMode.DISTANCE,
        TrainingMode.CUSTOM,
        -> {
            val effectiveMetric = effectiveMetricForSuggestion(set, exercise.trainingMode) ?: return null
            calculateLoadFromGeneralizedCapacity(referenceCapacity, effectiveMetric)
        }
        TrainingMode.AMRAP -> {
            val effectiveMetric = effectiveMetricForSuggestion(set, exercise.trainingMode)?.roundToInt() ?: return null
            StrengthModel.weightFor(referenceCapacity, effectiveMetric)
        }
    } ?: return null
    val appliesFatigue = (exercise.trainingMode == TrainingMode.REPS || exercise.trainingMode == TrainingMode.AMRAP) &&
        EffectiveSetFatigueModel.isEffectivePlannedSet(set)
    val suggested = if (appliesFatigue) {
        rawSuggested * EffectiveSetFatigueModel.cumulativePlannedRetention(exercise, set)
    } else rawSuggested
    return if (suggested > 0.0) roundSuggestedLoad(suggested) else null
}

fun calculateEstimatedMetric(exercise: Exercise, set: ExerciseSet): Double? = when (exercise.trainingMode) {
    TrainingMode.RM -> {
        val percent = set.targetPercentageRM ?: return null
        estimateRepsFromPercent1RM(percent).toDouble()
    }
    TrainingMode.TIME -> set.targetDuration?.toDouble()
    TrainingMode.DISTANCE,
    TrainingMode.CUSTOM,
    TrainingMode.REPS,
    -> set.plannedRepAnchor()?.toDouble()
    TrainingMode.SOLO_RPE -> null
    TrainingMode.AMRAP -> set.plannedRepAnchor()?.toDouble()
}

// ─── RPE / RIR conversions ───────────────────────────────────────────────────

fun rpeToRir(rpe: Double): Int = maxOf(0, (10 - maxOf(0.0, rpe)).toInt())
fun rirToRpe(rir: Int): Double = maxOf(0.0, 10 - maxOf(0, rir).toDouble())

// ─── FFMI ────────────────────────────────────────────────────────────────────
// 1:1 port of calculateFFMI from calculations.ts

data class FfmiResult(
    val ffmi: Double,
    val normalizedFfmi: Double,
    val interpretation: String,
    val leanBodyMass: Double,
)

fun calculateFFMI(heightCm: Double, weightKg: Double, bodyFatPercent: Double): FfmiResult? {
    if (heightCm <= 0 || weightKg <= 0 || bodyFatPercent < 0) return null
    val heightM = heightCm / 100.0
    val leanBodyMass = weightKg * (1 - bodyFatPercent / 100.0)
    val ffmi = leanBodyMass / (heightM * heightM)
    val normalizedFfmi = ffmi + 6.1 * (1.8 - heightM)
    val interpretation = when {
        normalizedFfmi >= 26 -> "Superior/Elite"
        normalizedFfmi >= 22 -> "Excelente"
        normalizedFfmi >= 20 -> "Promedio"
        else                 -> "Novato"
    }
    return FfmiResult(
        ffmi = round(ffmi * 10.0) / 10.0,
        normalizedFfmi = round(normalizedFfmi * 10.0) / 10.0,
        interpretation = interpretation,
        leanBodyMass = round(leanBodyMass * 10.0) / 10.0,
    )
}

// ─── IPF GL Points ───────────────────────────────────────────────────────────
// 1:1 port of calculateIPFGLPoints from calculations.ts

enum class IpfEquipment { CLASSIC, EQUIPPED }
enum class IpfLift { TOTAL, BENCH, SQUAT, DEADLIFT }

fun calculateIPFGLPoints(
    totalLifted: Double,
    bodyWeight: Double,
    gender: String,
    equipment: IpfEquipment,
    weightUnit: String = "kg",
): Double {
    if (totalLifted <= 0 || bodyWeight <= 0) return 0.0
    val isFemale = gender == "female" || gender == "transfemale"
    var bwKg = if (weightUnit == "lbs") bodyWeight * 0.45359237 else bodyWeight
    val totalKg = if (weightUnit == "lbs") totalLifted * 0.45359237 else totalLifted

    // Minimum bodyweight guard (same as TS)
    bwKg = if (isFemale) bwKg.coerceAtLeast(35.0) else bwKg.coerceAtLeast(40.0)

    // Coefficients: A, B, C per gender+equipment (classic-total)
    data class Coeffs(val a: Double, val b: Double, val c: Double)
    val coeffs = when {
        !isFemale && equipment == IpfEquipment.EQUIPPED -> Coeffs(1236.25115, 1449.21864, 0.01644)
        !isFemale && equipment == IpfEquipment.CLASSIC  -> Coeffs(1199.72839, 1025.18162, 0.00921)
        isFemale && equipment == IpfEquipment.EQUIPPED  -> Coeffs(758.63878,  949.31382,  0.02435)
        else                                             -> Coeffs(610.32796,  1045.59282, 0.03048)
    }
    val denominator = coeffs.a - coeffs.b * exp(-coeffs.c * bwKg)
    if (denominator == 0.0) return 0.0
    val coefficient = 100.0 / denominator
    return round(coefficient * totalKg * 100.0) / 100.0
}

// ─── DOTS (OpenPowerlifting polynomial) ──────────────────────────────────────

fun calculateDotsPoints(
    totalLifted: Double,
    bodyWeight: Double,
    gender: String,
    weightUnit: String = "kg",
): Double {
    if (totalLifted <= 0 || bodyWeight <= 0) return 0.0
    val isFemale = gender == "female" || gender == "transfemale"
    var bwKg = if (weightUnit == "lbs") bodyWeight * 0.45359237 else bodyWeight
    val totalKg = if (weightUnit == "lbs") totalLifted * 0.45359237 else totalLifted
    bwKg = if (isFemale) bwKg.coerceAtLeast(35.0) else bwKg.coerceAtLeast(40.0)
    data class DotsCoeffs(val a: Double, val b: Double, val c: Double, val d: Double, val e: Double)
    val dots = if (isFemale) {
        DotsCoeffs(-57.96288, 13.6175032, -0.1126655495, 0.0005158568, -0.0000010706)
    } else {
        DotsCoeffs(-307.75076, 24.0900756, -0.1918759221, 0.0007391293, -0.0000010930)
    }
    val coeff = dots.a + dots.b * bwKg + dots.c * bwKg * bwKg + dots.d * bwKg * bwKg * bwKg +
        dots.e * bwKg * bwKg * bwKg * bwKg
    if (coeff == 0.0) return 0.0
    return round((500.0 * totalKg / coeff) * 100.0) / 100.0
}

// ─── Wilks 1994 (WPC / GPA-style meets) ──────────────────────────────────────

fun calculateWilksPoints(
    totalLifted: Double,
    bodyWeight: Double,
    gender: String,
    weightUnit: String = "kg",
): Double {
    if (totalLifted <= 0 || bodyWeight <= 0) return 0.0
    val isFemale = gender == "female" || gender == "transfemale"
    var bwKg = if (weightUnit == "lbs") bodyWeight * 0.45359237 else bodyWeight
    val totalKg = if (weightUnit == "lbs") totalLifted * 0.45359237 else totalLifted
    bwKg = if (isFemale) bwKg.coerceAtLeast(35.0) else bwKg.coerceAtLeast(40.0)
    data class WilksCoeffs(
        val a: Double,
        val b: Double,
        val c: Double,
        val d: Double,
        val e: Double,
        val f: Double,
    )
    val wilks = if (isFemale) {
        WilksCoeffs(594.31747775582, -27.23842536447, 0.82112226871, -0.00930733913, 4.7315821e-05, -9.054e-08)
    } else {
        WilksCoeffs(-216.0475144, 16.2606339, -0.002388645, -0.00113732, 7.01863e-06, -1.291e-08)
    }
    val denom = wilks.a + wilks.b * bwKg + wilks.c * bwKg.pow(2.0) + wilks.d * bwKg.pow(3.0) +
        wilks.e * bwKg.pow(4.0) + wilks.f * bwKg.pow(5.0)
    if (denom == 0.0) return 0.0
    return round((500.0 * totalKg / denom) * 100.0) / 100.0
}

// ─── Weight rounding ─────────────────────────────────────────────────────────

fun roundWeight(weight: Double, unit: String = "kg"): Double {
    val increment = if (unit == "lbs") 2.5 else 1.25
    val result = round(weight / increment) * increment
    return if (result < 0.0) 0.0 else result
}

fun estimatePercent1RM(repsToFailure: Int): Double {
    if (repsToFailure <= 0) return 100.0
    val percent = when {
        repsToFailure <= 1 -> 100.0
        repsToFailure <= 3 -> 100.0 - ((repsToFailure - 1) * 4.0)
        repsToFailure <= 6 -> 92.0 - ((repsToFailure - 3) * 3.0)
        repsToFailure <= 10 -> 83.0 - ((repsToFailure - 6) * 2.0)
        else -> maxOf(45.0, 75.0 - ((repsToFailure - 10) * 1.3))
    }
    return (percent * 10).roundToInt() / 10.0
}

fun getEffectiveRepsForRM(set: ExerciseSet): Int? {
    val reps = set.plannedRepAnchor() ?: return null
    if (set.purpose.isAmrap) return reps
    return when (set.intensityMode) {
        IntensityMode.FAILURE, IntensityMode.SOLO_RM -> reps
        IntensityMode.RIR -> reps + (set.targetRIR ?: 0)
        IntensityMode.RPE -> reps + (10 - (set.targetRPE ?: 8.0)).roundToInt()
        else -> reps + 2
    }.coerceAtLeast(1)
}

fun suggestRestSeconds(
    setCount: Int,
    averageRpe: Double = 8.0,
    averagePercent1RM: Double? = null,
): Int {
    val base = when {
        averagePercent1RM != null && averagePercent1RM >= 88 -> 240
        averagePercent1RM != null && averagePercent1RM >= 80 -> 180
        averageRpe >= 9.5 -> 210
        averageRpe >= 8.5 -> 150
        averageRpe >= 7.5 -> 120
        else -> 90
    }
    val densityPenalty = when {
        setCount >= 8 -> 30
        setCount >= 5 -> 15
        else -> 0
    }
    return (base + densityPenalty).coerceIn(45, 300)
}

fun estimateSessionDurationMinutes(totalSets: Int, averageRestSeconds: Int): Int {
    val workSeconds = totalSets * 55
    val restSeconds = totalSets * averageRestSeconds
    val transitions = (totalSets / 3) * 20
    return ((workSeconds + restSeconds + transitions) / 60.0).roundToInt().coerceAtLeast(5)
}

// ─── Session Time Breakdown ───────────────────────────────────────────────────

data class SessionTimeBreakdown(
    /** Tiempo de setup por ejercicio (ajuste de máquina, cambio de peso, etc.) */
    val setupSeconds: Int,
    /** Tiempo de ejecución de todas las series (trabajo real) */
    val executionSeconds: Int,
    /** Sumatoria total de todos los descansos (incluyendo supersets) */
    val restSeconds: Int,
    /** Tiempo de calentamiento/movilidad global + series de aproximación + movilidad por ejercicio */
    val warmupSeconds: Int,
    /** setupSeconds + executionSeconds + restSeconds + warmupSeconds */
    val totalSeconds: Int,
    val exerciseCount: Int,
    val totalSetCount: Int,
) {
    val totalMinutes: Int get() = (totalSeconds / 60.0).roundToInt().coerceAtLeast(1)
    val setupMinutes: Int get() = (setupSeconds / 60.0).roundToInt()
    val executionMinutes: Int get() = (executionSeconds / 60.0).roundToInt()
    val restMinutes: Int get() = (restSeconds / 60.0).roundToInt()
    val warmupMinutes: Int get() = (warmupSeconds / 60.0).roundToInt()
}

/**
 * Calcula un desglose detallado del tiempo estimado de sesión.
 *
 * - Ejercicios TIME: usa [ExerciseSet.targetDuration] para el tiempo de ejecución.
 * - Dropsets programados: cada mini-drop añade ~6 s al execution (3 reps × 2 s).
 * - Rest-pause programados: cada mini-serie añade sus reps + tiempo de pausa al total.
 * - Supersets: el descanso entre ejercicios del mismo superset se cuenta 1 sola vez
 *   (no se duplica por cada miembro del superset).
 * - Series de movilidad ([com.example.kpkn.data.models.WarmupExercise]): se suman al bloque
 *   de calentamiento global, usando su [WarmupExercise.duration] si está disponible, o
 *   estimando a partir de sus series y repeticiones.
 * - Series de aproximación por ejercicio ([com.example.kpkn.data.models.WarmupSetDefinition]):
 *   ~30 s de ejecución + descanso propio de cada serie de aproximación.
 * - Series de movilidad por ejercicio ([com.example.kpkn.data.models.MobilitySeries]):
 *   usa [MobilitySeries.durationSeconds] o las repeticiones si están disponibles, e incluye
 *   el descanso programado entre series.
 */
fun calculateSessionTimeBreakdown(
    exercises: List<Exercise>,
    supersetGroups: List<com.example.kpkn.data.models.SupersetGroup>,
    sessionWarmup: List<com.example.kpkn.data.models.WarmupExercise> = emptyList(),
    globalMobilitySeries: List<MobilitySeries> = emptyList(),
    averageSetupSeconds: Int = 60,
    averageWorkSeconds: Int = 45,
    restTimerDefaultSeconds: Int = 90,
): SessionTimeBreakdown {
    var setupSec = 0
    var executionSec = 0
    var restSec = 0
    var warmupSec = 0

    // ── Bloque de calentamiento/movilidad global (session.warmup) ─────────────
    // Cada WarmupExercise aporta su duración explícita, o una estimación basada en
    // sus series y repeticiones (4 s/rep como referencia), más 15 s de transición.
    sessionWarmup.forEach { warmupExercise ->
        val exerciseDuration = when {
            warmupExercise.duration != null && warmupExercise.duration > 0 ->
                warmupExercise.duration
            else -> {
                val sets = warmupExercise.sets?.coerceAtLeast(1) ?: 1
                val repsStr = warmupExercise.reps
                val repsEstimate = repsStr?.filter { it.isDigit() }?.toIntOrNull() ?: 10
                sets * repsEstimate * 4  // ~4 s/rep
            }
        }
        warmupSec += exerciseDuration + 15  // +15 s de transición entre ejercicios de movilidad
    }

    // ── Grupos globales de movilidad (SessionPart.isMobilityGroup) ───────────
    globalMobilitySeries.forEach { mobility ->
        val setCount = mobility.sets.coerceAtLeast(1)
        val repsEstimate = mobility.reps?.filter { it.isDigit() }?.toIntOrNull()?.coerceAtLeast(1)
        val secondsPerSet = mobility.durationSeconds?.takeIf { it > 0 }
            ?: repsEstimate?.times(4)
            ?: 30
        warmupSec += secondsPerSet * setCount
    }

    // IDs de supersets ya procesados (para no duplicar descanso intra-superset)
    val supersetGroupsProcessed = mutableSetOf<String>()

    exercises.forEach { exercise ->
        setupSec += averageSetupSeconds

        // ── Series de aproximación (exercise.warmupSets) ──────────────────────
        // Cada WarmupSetDefinition = ~30 s de ejecución + descanso propio (restBetween ?: 45 s)
        exercise.warmupSets.forEach { approxSet ->
            warmupSec += 30  // ejecución de la serie de aproximación
            warmupSec += (approxSet.restBetween ?: 45)  // descanso post-serie
        }

        // ── Series de movilidad por ejercicio (exercise.mobilitySeries) ───────
        // Usa durationSeconds/repeticiones si están definidos y suma descansos entre series.
        exercise.mobilitySeries.forEach { mobility ->
            val setCount = mobility.sets.coerceAtLeast(1)
            val repsEstimate = mobility.reps?.filter { it.isDigit() }?.toIntOrNull()?.coerceAtLeast(1)
            val mobilityDuration = when {
                mobility.durationSeconds != null && mobility.durationSeconds > 0 ->
                    mobility.durationSeconds * setCount
                repsEstimate != null -> repsEstimate * 4 * setCount
                else -> 30 * setCount
            }
            warmupSec += mobilityDuration
        }

        // Cardio: intervals expand to total circuit time; legacy single-block uses targetDuration.
        exercise.cardioDetails?.let { cardio ->
            executionSec += cardio.effectiveDurationSeconds()
            return@forEach
        }

        val sets = exercise.sets.filterNot { it.isEmptySlot }
        if (sets.isEmpty()) return@forEach

        sets.forEachIndexed { setIndex, set ->
            // ── Ejecución de la serie principal ──────────────────────────────
            val setExecSec = when (exercise.trainingMode) {
                TrainingMode.TIME -> set.targetDuration ?: averageWorkSeconds
                else -> averageWorkSeconds
            }
            executionSec += setExecSec

            // ── Drop-sets programados (cada drop ~3 reps × 2 s = 6 s) ───────
            val drops = set.plannedIntensityTechniques.filter {
                it.type == com.example.kpkn.data.models.TechniqueType.DROP_SET
            }
            val dropCount = drops.sumOf { technique ->
                technique.params["weightPcts"]?.split(",")?.filter { it.isNotBlank() }?.size
                    ?: technique.params["count"]?.toIntOrNull()
                    ?: 1
            }.coerceAtLeast(if (set.isDropSet && drops.isEmpty()) 1 else 0)
            executionSec += dropCount * 6

            // ── Rest-pause programados ────────────────────────────────────────
            val rpTechniques = set.plannedIntensityTechniques.filter {
                it.type == com.example.kpkn.data.models.TechniqueType.REST_PAUSE
            }
            rpTechniques.forEach { technique ->
                val miniSetCount = technique.params["count"]?.toIntOrNull() ?: 3
                val pauseSec    = technique.params["pauseSeconds"]?.toIntOrNull() ?: 10
                val miniReps    = technique.params["reps"]?.toIntOrNull() ?: 3
                executionSec += miniSetCount * miniReps * 2   // ~2 s por rep
                restSec      += miniSetCount * pauseSec
            }
            // Fallback: rest-pauses directos en el set (sin technique planeada)
            if (set.isRestPause && rpTechniques.isEmpty()) {
                val rpCount = set.restPauses.size.coerceAtLeast(3)
                executionSec += rpCount * 3 * 2
                restSec      += rpCount * 10
            }
        }

        // ── Descanso del ejercicio ─────────────────────────────────────────────
        val exerciseRestSec = exercise.restTime ?: restTimerDefaultSeconds
        // Entre lados unilateral (BETWEEN_SIDES) por set — preview ahora lo cuenta
        val betweenSidesSec = exercise.restBetweenSidesSeconds?.takeIf { it > 0 } ?: 0
        if (betweenSidesSec > 0) {
            // Paired L+R ≈ 1 set con 1 descanso entre lados; single-side no tiene betweenSides
            // Aproximación: 1 betweenSides por set si ejercicio es unilateral
            restSec += betweenSidesSec * sets.size
        }
        val supersetRef = exercise.supersetGroupRefOrLegacyId()

        if (supersetRef != null) {
            val group = supersetGroups.firstOrNull { it.id == supersetRef }
            if (group != null && supersetRef !in supersetGroupsProcessed) {
                // Descanso intra-superset y post-superset se cuentan 1 sola vez por grupo
                // Round indices remain stable across deleted slots. Count only
                // members that execute in each round, independently of list order.
                val members = group.exerciseOrder.mapNotNull { id -> exercises.firstOrNull { it.id == id } }
                val rounds = maxOf(group.rounds ?: 0, members.maxOfOrNull { it.sets.size } ?: 0)
                val activeRounds = (0 until rounds).mapNotNull { round ->
                    val count = members.count { it.sets.getOrNull(round)?.isEmptySlot == false }
                    (round to count).takeIf { count > 0 }
                }
                activeRounds.forEachIndexed { index, (round, memberCount) ->
                    restSec += (group.roundRestBetweenExercises[round] ?: group.restBetweenExercises) * (memberCount - 1)
                    if (index < activeRounds.lastIndex) {
                        restSec += group.roundRestAfterSuperset[round] ?: group.restAfterSuperset
                    }
                }
                supersetGroupsProcessed.add(supersetRef)
            }
            // Para miembros adicionales del superset no se añade descanso individual
        } else {
            restSec += sets.dropLast(1).sumOf { (it.restAfterSeconds ?: exerciseRestSec).coerceAtLeast(0) }
        }
    }

    val total = setupSec + executionSec + restSec + warmupSec
    return SessionTimeBreakdown(
        setupSeconds     = setupSec,
        executionSeconds = executionSec,
        restSeconds      = restSec,
        warmupSeconds    = warmupSec,
        totalSeconds     = total,
        exerciseCount    = exercises.size,
        // Cardio is a continuous block, never a strength-series count.  Older
        // sessions may still carry synthetic ExerciseSet rows, so do not let
        // those legacy rows leak into editor/time summaries.
        totalSetCount    = exercises.sumOf { exercise ->
            if (exercise.cardioDetails != null) 0 else exercise.sets.count { !it.isEmptySlot }
        },
    )
}

