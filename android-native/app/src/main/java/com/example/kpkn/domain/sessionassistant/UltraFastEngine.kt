package com.example.kpkn.domain.sessionassistant

import com.example.kpkn.data.models.DropSetData
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.PlannedTechnique
import com.example.kpkn.data.models.RestPauseData
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SupersetGroup
import com.example.kpkn.data.models.TechniqueType
import com.example.kpkn.data.models.plannedRepAnchor
import com.example.kpkn.data.models.supersetGroupRefOrLegacyId
import com.example.kpkn.domain.calculations.calculateSessionTimeBreakdown
import com.example.kpkn.domain.workout.ScheduledTechniqueDefaults
import java.util.UUID

object UltraFastEngine {

    private val NICHE_TOKENS = setOf(
        "zercher", "jefferson", "good morning", "buenos días", "buenos dias",
        "sissy", "guillotine", "landmine 180", "meadows", "z press", "behind the neck",
    )

    // ── Public API ───────────────────────────────────────────────────────

    fun preview(
        session: Session,
        exerciseIndex: Map<String, ExerciseMuscleInfo>,
        manualOverrides: Map<String, Boolean> = emptyMap(),
        completedSetCountByExercise: Map<String, Int> = emptyMap(),
        protectedSetIdsByExercise: Map<String, Set<String>> = emptyMap(),
    ): UltraFastPreview {
        val beforeBd = calculateSessionTimeBreakdown(
            exercises = session.allExercises(),
            supersetGroups = session.allSupersetGroups(),
            sessionWarmup = session.warmup,
        )
        val result = applyInternal(session, exerciseIndex, manualOverrides, completedSetCountByExercise, protectedSetIdsByExercise = protectedSetIdsByExercise)
        val afterBd = calculateSessionTimeBreakdown(
            exercises = result.transformedExercisesFlat,
            supersetGroups = result.supersetGroups,
            sessionWarmup = session.warmup,
        )
        val saved = (beforeBd.totalSeconds - afterBd.totalSeconds).coerceAtLeast(0)
        return result.preview.copy(
            beforeSeconds = beforeBd.totalSeconds,
            afterSeconds = afterBd.totalSeconds,
            savedSeconds = saved,
        )
    }

    fun apply(
        session: Session,
        exerciseIndex: Map<String, ExerciseMuscleInfo>,
        manualOverrides: Map<String, Boolean> = emptyMap(),
        completedSetCountByExercise: Map<String, Int> = emptyMap(),
        customSetCounts: Map<String, Int> = emptyMap(),
        protectedSetIdsByExercise: Map<String, Set<String>> = emptyMap(),
    ): UltraFastApplyResult {
        val result = applyInternal(session, exerciseIndex, manualOverrides, completedSetCountByExercise, customSetCounts, protectedSetIdsByExercise)
        val beforeBd = calculateSessionTimeBreakdown(session.allExercises(), session.allSupersetGroups(), session.warmup)
        val afterBd = calculateSessionTimeBreakdown(result.transformedExercisesFlat, result.supersetGroups, session.warmup)
        val preview = result.preview.copy(
            beforeSeconds = beforeBd.totalSeconds,
            afterSeconds = afterBd.totalSeconds,
            savedSeconds = (beforeBd.totalSeconds - afterBd.totalSeconds).coerceAtLeast(0),
        )
        return UltraFastApplyResult(
            transformedExercises = result.transformedExercisesFlat,
            supersetGroups = result.supersetGroups,
            preview = preview,
        )
    }

    fun isProtectedBasic(
        exercise: Exercise,
        info: ExerciseMuscleInfo?,
    ): Boolean {
        val nameLower = exercise.name.lowercase()
        val infoNameLower = info?.name?.lowercase().orEmpty()
        val combinedName = "$nameLower $infoNameLower"
        val equipmentRaw = info?.equipment ?: ""
        val equipmentLower = equipmentRaw.lowercase()

        // Catalog id direct hit (fast path)
        val dbId = exercise.exerciseDbId?.lowercase()
        val cfgId = exercise.catalogConfigurationId?.lowercase()
        if (dbId != null && dbId in UltraFastConfig.PROTECTED_CATALOG_IDS) return true
        if (cfgId != null && cfgId in UltraFastConfig.PROTECTED_CATALOG_IDS) return true

        // Family check (el nombre es el canonical verbatim del catálogo)
        val isSquat = UltraFastConfig.isSquatFamily(combinedName)
        val isDeadlift = UltraFastConfig.isDeadliftFamily(combinedName)
        val isBench = UltraFastConfig.isBenchFamily(combinedName) && combinedName.contains("plano")

        if (isSquat) {
            if ("búlgara" in combinedName || "bulgara" in combinedName) return true
            if ("zercher" in combinedName) return true
            return true
        }
        if (isDeadlift) {
            if ("zercher" in combinedName) return true
            val isBar = UltraFastConfig.isBarbellEquipment(equipmentLower, combinedName)
            return isBar || "peso muerto" in combinedName
        }
        if (isBench) {
            // El nombre verbatim ya no lleva implemento: la protección de
            // banca decide por id de catálogo (fast path) o equipment del
            // índice. Sin ninguno de los dos no se puede confirmar barra →
            // no proteger por nombre.
            if (cfgId != null || dbId != null || equipmentLower.isNotBlank()) {
                val isBar = UltraFastConfig.isBarbellEquipment(equipmentLower, combinedName)
                return isBar
            }
            return false
        }
        return false
    }

    fun isDangerous(
        exercise: Exercise,
        info: ExerciseMuscleInfo?,
    ): Boolean {
        val nameLower = (exercise.name + " " + (info?.name ?: "")).lowercase()
        if (info?.tier?.uppercase() == "T0") return true
        if (UltraFastConfig.DANGEROUS_NAME_TOKENS.any { it in nameLower }) return true
        if (NICHE_TOKENS.any { it in nameLower }) return true
        if ((info?.technicalDifficulty ?: 0.0) >= 4.5 && (info?.type?.lowercase()?.contains("básico") == true)) return true
        return false
    }

    fun isIsolationEligible(
        exercise: Exercise,
        info: ExerciseMuscleInfo?,
    ): Boolean {
        if (info == null) {
            val nm = exercise.name.lowercase()
            val isoHints = listOf("curl", "extension", "elevac", "apertura", "vuelo", "patada", "cruce", "polea", "pec deck", "lateral")
            return isoHints.any { it in nm }
        }
        val type = info.type?.lowercase().orEmpty()
        val isIsol = type.contains("aislam") || type.contains("aislamiento") || type.contains("isolation") || type.contains("accessor")
        if (isIsol) return true
        val primaries = info.involvedMuscles.count { it.role == com.example.kpkn.data.models.MuscleRole.PRIMARY }
        if (primaries == 1 && info.articulationType?.uppercase() == "AISLADO") return true
        if (primaries == 1 && type.contains("accesor")) return true
        return false
    }

    // ── Internal ───────────────────────────────────────────────────────

    private data class InternalResult(
        val transformedExercisesFlat: List<Exercise>,
        val supersetGroups: List<SupersetGroup>,
        val preview: UltraFastPreview,
    )

    private fun applyInternal(
        session: Session,
        exerciseIndex: Map<String, ExerciseMuscleInfo>,
        manualOverrides: Map<String, Boolean>,
        completedSetCountByExercise: Map<String, Int> = emptyMap(),
        customSetCounts: Map<String, Int> = emptyMap(),
        protectedSetIdsByExercise: Map<String, Set<String>> = emptyMap(),
    ): InternalResult {
        val all = session.allExercises()
        val transformed = mutableListOf<Exercise>()
        val perExerciseChanges = mutableListOf<UltraFastExerciseChange>()

        for (ex in all) {
            val info = resolveInfo(ex, exerciseIndex)
            val isProtected = isProtectedBasic(ex, info)
            val isDanger = isDangerous(ex, info)
            val override = manualOverrides[ex.id]
            val allowDensifyOnProtected = override == true
            val protectedIds = protectedSetIdsByExercise[ex.id].orEmpty()
            val loggedCount = maxOf(completedSetCountByExercise[ex.id] ?: 0, protectedIds.size)
            fun keepSets(count: Int): List<ExerciseSet> {
                val pending = ex.sets.filterNot { it.id in protectedIds }.take((count - protectedIds.size).coerceAtLeast(0)).map { it.id }.toSet()
                return ex.sets.filter { it.id in protectedIds || it.id in pending }
            }

            val beforeSets = ex.sets.size
            val beforeTech = techniqueLabel(ex)

            var afterExercise = ex
            var reason = UltraFastReason.ISOLATION_DENSIFIED
            var wasReduced = false
            var wasDensified = false

            when {
                override == false -> {
                    afterExercise = ex
                    reason = UltraFastReason.COMPOUND_REDUCED
                }
                ex.sets.any { it.isDropSet || it.isRestPause } -> {
                    // A chosen intensive technique preserves every planned series and its identity.
                    afterExercise = ex
                    wasDensified = true
                    reason = UltraFastReason.ISOLATION_DENSIFIED
                }
                loggedCount > 0 && (isIsolationEligible(ex, info) || allowDensifyOnProtected) -> {
                    val target = reduceTarget(beforeSets).coerceAtLeast(loggedCount)
                    if (target < beforeSets) {
                        afterExercise = ex.copy(sets = keepSets(target))
                        wasReduced = true
                    }
                    reason = UltraFastReason.COMPOUND_REDUCED
                }
                (isProtected || isDanger) && !allowDensifyOnProtected -> {
                    val target = reduceTarget(beforeSets).coerceAtLeast(loggedCount)
                    if (target < beforeSets) {
                        afterExercise = ex.copy(sets = keepSets(target))
                        wasReduced = true
                        reason = if (isProtected) UltraFastReason.PROTECTED_BASIC else UltraFastReason.DANGEROUS_COMPLEX
                    } else {
                        reason = if (isProtected) UltraFastReason.PROTECTED_BASIC else UltraFastReason.DANGEROUS_COMPLEX
                    }
                }
                (isProtected || isDanger) && allowDensifyOnProtected -> {
                    afterExercise = densifyExercise(ex, info)
                    wasDensified = true
                    reason = UltraFastReason.MANUAL_OVERRIDE_ALLOWED
                }
                isIsolationEligible(ex, info) -> {
                    afterExercise = densifyExercise(ex, info)
                    wasDensified = true
                    reason = UltraFastReason.ISOLATION_DENSIFIED
                }
                else -> {
                    val target = reduceTarget(beforeSets).coerceAtLeast(loggedCount)
                    if (target < beforeSets) {
                        afterExercise = ex.copy(sets = keepSets(target))
                        wasReduced = true
                    }
                    reason = UltraFastReason.COMPOUND_REDUCED
                }
            }

            afterExercise = halveRest(afterExercise)
            val customTarget = customSetCounts[ex.id]
            if (customTarget != null && customTarget > 0 && !wasDensified) {
                val keep = customTarget.coerceAtLeast(loggedCount).coerceAtLeast(1)
                val source = if (keep <= ex.sets.size) keepSets(keep) else afterExercise.sets
                afterExercise = afterExercise.copy(sets = source)

            }
            transformed += afterExercise
            perExerciseChanges += UltraFastExerciseChange(
                exerciseId = ex.id,
                exerciseName = ex.name,
                beforeSets = beforeSets,
                afterSets = afterExercise.sets.size,
                beforeTechnique = beforeTech,
                afterTechnique = techniqueLabel(afterExercise),
                reason = reason,
                wasDensified = wasDensified,
                wasReduced = wasReduced,
            )
        }

        // Step 3: supersets for same machine (polea/smith) + antagonistic
        val supersetChanges = mutableListOf<UltraFastSupersetChange>()
        val supersetGroupsToAdd = mutableListOf<SupersetGroup>()

        val byMachine = mutableMapOf<String, MutableList<Exercise>>()
        for (ex in transformed) {
            val info = resolveInfo(ex, exerciseIndex)
            val equipmentRaw = info?.equipment ?: ""
            val key = UltraFastConfig.machineKeyForSuperset(equipmentRaw, null) ?: continue
            byMachine.getOrPut(key) { mutableListOf() } += ex
        }

        for ((machineKey, bucket) in byMachine) {
            if (bucket.size < 2) continue
            val free = bucket.filter { ex ->
                val orig = all.find { it.id == ex.id }
                orig?.supersetGroupRefOrLegacyId() == null
            }
            if (free.size < 2) continue
            val used = mutableSetOf<String>()
            for (i in free.indices) {
                val a = free[i]
                if (a.id in used) continue
                val aInfo = resolveInfo(a, exerciseIndex)
                val partnerIdx = free.indexOfFirst { b ->
                    b.id !in used && b.id != a.id && areGoodAntagonistPair(aInfo, resolveInfo(b, exerciseIndex))
                }
                if (partnerIdx < 0) continue
                val b = free[partnerIdx]
                used += a.id
                used += b.id
                val groupId = "ultra_fast_ss_${UUID.randomUUID()}"
                val rounds = maxOf(a.sets.size, b.sets.size).coerceAtLeast(1)
                val group = SupersetGroup(
                    id = groupId,
                    exerciseOrder = listOf(a.id, b.id),
                    restBetweenExercises = 15,
                    restAfterSuperset = 45,
                    rounds = rounds,
                    roundRestBetweenExercises = (0 until rounds).associateWith { 15 },
                    roundRestAfterSuperset = (0 until rounds).associateWith { 45 },
                )
                supersetGroupsToAdd += group
                supersetChanges += UltraFastSupersetChange(
                    exerciseIdA = a.id,
                    exerciseIdB = b.id,
                    nameA = a.name,
                    nameB = b.name,
                    machineKey = machineKey,
                )
            }
        }

        val existingIds = session.allSupersetGroups().map { it.id }.toSet()
        val finalSupersets = session.allSupersetGroups().map { halveSupersetRest(it) }.toMutableList()
        val exerciseById = transformed.associateBy { it.id }.toMutableMap()
        for (group in supersetGroupsToAdd) {
            for (exId in group.exerciseOrder) {
                val ex = exerciseById[exId] ?: continue
                exerciseById[exId] = ex.copy(
                    supersetGroupRef = group.id,
                    supersetId = group.id,
                    supersetRestBetween = group.restBetweenExercises,
                    supersetRestAfter = group.restAfterSuperset,
                )
            }
            if (group.id !in existingIds) {
                finalSupersets += group
            }
        }
        val finalFlat = all.map { orig -> exerciseById[orig.id] ?: orig }

        val preview = UltraFastPreview(
            beforeSeconds = 0,
            afterSeconds = 0,
            savedSeconds = 0,
            perExercise = perExerciseChanges,
            supersets = supersetChanges,
        )

        return InternalResult(finalFlat, finalSupersets, preview)
    }

    internal fun reduceTarget(n: Int): Int = when (n) {
        4 -> 2
        3 -> 2
        2 -> 1
        1 -> 1
        else -> when {
            n >= 5 -> 2
            n <= 0 -> 0
            else -> n.coerceAtMost(2)
        }
    }

    private fun defaultRestSeconds(): Int = 90

    private fun halvedRestSeconds(value: Int): Int = (value / 2).coerceAtLeast(1)

    private fun halveRest(exercise: Exercise): Exercise {
        val rest = exercise.restTime ?: defaultRestSeconds()
        return exercise.copy(
            restTime = halvedRestSeconds(rest),
            restBetweenSidesSeconds = exercise.restBetweenSidesSeconds?.let { halvedRestSeconds(it) },
            supersetRestBetween = exercise.supersetRestBetween?.let { halvedRestSeconds(it) },
            supersetRestAfter = exercise.supersetRestAfter?.let { halvedRestSeconds(it) },
        )
    }

    private fun halveSupersetRest(group: SupersetGroup): SupersetGroup = group.copy(
        restBetweenExercises = halvedRestSeconds(group.restBetweenExercises),
        restAfterSuperset = halvedRestSeconds(group.restAfterSuperset),
        roundRestBetweenExercises = group.roundRestBetweenExercises.mapValues { halvedRestSeconds(it.value) },
        roundRestAfterSuperset = group.roundRestAfterSuperset.mapValues { halvedRestSeconds(it.value) },
    )

    private fun densifyExercise(exercise: Exercise, info: ExerciseMuscleInfo?): Exercise {
        val equipment = (info?.equipment ?: "").lowercase()
        val isPolea = UltraFastConfig.isPoleaEquipment(equipment) ||
            UltraFastConfig.isPoleaEquipment(exercise.name.lowercase())
        return exercise.copy(sets = exercise.sets.map { set ->
            val anchor = set.plannedRepAnchor() ?: 8
            val weight = set.weight ?: 0.0
            if (isPolea) set.copy(
                isRestPause = true, isDropSet = false, dropSets = emptyList(),
                restPauses = listOf(
                    RestPauseData(restTime = 15, reps = (anchor / 2).coerceAtLeast(3)),
                    RestPauseData(restTime = 15, reps = (anchor / 3).coerceAtLeast(2)),
                ),
            ) else set.copy(
                isDropSet = true, isRestPause = false, restPauses = emptyList(),
                dropSets = listOf(
                    DropSetData(weight = (weight * .85).coerceAtLeast(0.0), reps = (anchor / 2).coerceAtLeast(4)),
                    DropSetData(weight = (weight * .70).coerceAtLeast(0.0), reps = (anchor / 2).coerceAtLeast(4)),
                ),
            )
        })
    }

    private fun techniqueLabel(exercise: Exercise): String {
        val s = exercise.sets.firstOrNull() ?: return "Normal"
        return when {
            s.isDropSet -> "Dropset"
            s.isRestPause -> "Rest-Pause"
            else -> "Normal"
        }
    }

    internal fun resolveInfo(
        exercise: Exercise,
        index: Map<String, ExerciseMuscleInfo>,
    ): ExerciseMuscleInfo? {
        val key = exercise.exerciseDbId?.lowercase()?.takeIf { it.isNotBlank() }
            ?: exercise.catalogConfigurationId?.lowercase()?.takeIf { it.isNotBlank() }
            ?: exercise.name.lowercase()
        return index[key] ?: index[exercise.name.lowercase()] ?: index[exercise.exerciseId?.lowercase() ?: ""]
    }

    internal fun areGoodAntagonistPair(
        a: ExerciseMuscleInfo?,
        b: ExerciseMuscleInfo?,
    ): Boolean {
        if (a == null || b == null) return false
        val antagonistic = antagonisticForces(a.force, b.force) || antagonisticChains(a.chain, b.chain)
        val differentMuscles = primaryMuscles(a).intersect(primaryMuscles(b)).isEmpty()
        return antagonistic || differentMuscles
    }

    private fun antagonisticForces(a: String?, b: String?): Boolean {
        val x = a?.lowercase().orEmpty()
        val y = b?.lowercase().orEmpty()
        if (x.isBlank() || y.isBlank()) return false
        val push = listOf("empuje", "push", "press")
        val pull = listOf("tirón", "tiron", "pull", "row", "remo")
        return (push.any { it in x } && pull.any { it in y }) ||
            (pull.any { it in x } && push.any { it in y })
    }

    private fun antagonisticChains(a: String?, b: String?): Boolean {
        val x = a?.lowercase().orEmpty()
        val y = b?.lowercase().orEmpty()
        return (x.contains("anterior") && y.contains("posterior")) ||
            (x.contains("posterior") && y.contains("anterior"))
    }

    private fun primaryMuscles(info: ExerciseMuscleInfo): Set<String> =
        info.involvedMuscles
            .filter { it.role == com.example.kpkn.data.models.MuscleRole.PRIMARY }
            .map { (it.muscle + " " + (it.emphasis ?: "")).trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()
            .ifEmpty {
                info.involvedMuscles.map { (it.muscle + " " + (it.emphasis ?: "")).trim().lowercase() }.filter { it.isNotBlank() }.toSet()
            }
}

// ── Helpers for series technique editing ──────────────────────────────────

fun ExerciseSet.withTechnique(technique: SeriesTechnique): ExerciseSet = when (technique) {
    SeriesTechnique.NORMAL -> copy(
        isDropSet = false,
        isRestPause = false,
        dropSets = emptyList(),
        restPauses = emptyList(),
        restAfterSeconds = null,
        plannedIntensityTechniques = plannedIntensityTechniques.filter {
            it.type != TechniqueType.DROP_SET && it.type != TechniqueType.REST_PAUSE
        },
    )
    SeriesTechnique.DROPSET -> {
        val dropCount = 1
        copy(
            isDropSet = true,
            isRestPause = false,
            restPauses = emptyList(),
            dropSets = emptyList(),
            plannedIntensityTechniques = plannedIntensityTechniques.filter {
                it.type != TechniqueType.REST_PAUSE && it.type != TechniqueType.DROP_SET
            } + PlannedTechnique(
                id = UUID.randomUUID().toString(),
                type = TechniqueType.DROP_SET,
                params = mapOf(
                    "weightDropKg" to "5",
                    "reps" to "3",
                    "count" to dropCount.toString(),
                ),
            ),
        )
    }
    SeriesTechnique.REST_PAUSE -> {
        copy(
            isRestPause = true,
            isDropSet = false,
            dropSets = emptyList(),
            restPauses = emptyList(),
            plannedIntensityTechniques = plannedIntensityTechniques.filter {
                it.type != TechniqueType.DROP_SET && it.type != TechniqueType.REST_PAUSE
            } + PlannedTechnique(
                id = UUID.randomUUID().toString(),
                type = TechniqueType.REST_PAUSE,
                params = mapOf(
                    "count" to "2",
                    "pauseSeconds" to "15",
                    "reps" to "3",
                ),
            ),
        )
    }
}

const val MARKED_DROPSET_WEIGHT_DROP_KG = ScheduledTechniqueDefaults.DROP_KG
const val MARKED_REST_PAUSE_SECONDS = ScheduledTechniqueDefaults.REST_PAUSE_SECONDS

/**
 * Dropset / rest-pause between marked incomplete sets.
 * Dropset: rest 0 after each marked set that has a later marked follow-up; next marked weight −5 kg.
 * Rest-pause: 15 s rest override, same weight. Normal: clear technique and rest override.
 */
fun applyMarkedSeriesTechnique(
    sets: List<ExerciseSet>,
    selectedIndices: Set<Int>,
    technique: SeriesTechnique,
    skipIndex: (Int) -> Boolean = { false },
    recordedLoadForIndex: (Int) -> Double? = { null },
): List<ExerciseSet> {
    if (sets.isEmpty() || selectedIndices.isEmpty()) return sets
    val eligible = selectedIndices
        .filter { it in sets.indices && !skipIndex(it) && (technique == SeriesTechnique.NORMAL || it > 0) }
        .sorted()
    if (eligible.isEmpty()) return sets
    val eligibleSet = eligible.toSet()
    val dropWeights = mutableMapOf<Int, Double>()
    if (technique == SeriesTechnique.DROPSET) {
        for (followIdx in eligible) {
            val prevWeight = dropWeights[followIdx - 1]
                ?: recordedLoadForIndex(followIdx - 1)
                ?: sets.getOrNull(followIdx - 1)?.weight
                ?: 0.0
            val dropped = com.example.kpkn.domain.workout.nextDropInputLoad(prevWeight, MARKED_DROPSET_WEIGHT_DROP_KG,
                sets[followIdx].loadModeV2 ?: sets.getOrNull(followIdx - 1)?.loadModeV2 ?: LoadModeV2.LOAD)
            dropWeights[followIdx] = dropped
        }
    }
    val rpWeights = mutableMapOf<Int, Double>()
    if (technique == SeriesTechnique.REST_PAUSE) {
        for (followIdx in eligible) {
            val prevWeight = rpWeights[followIdx - 1]
                ?: recordedLoadForIndex(followIdx - 1)
                ?: sets.getOrNull(followIdx - 1)?.weight
                ?: 0.0
            rpWeights[followIdx] = prevWeight
        }
    }
    return sets.mapIndexed { idx, set ->
        if (idx !in eligibleSet) set
        else {
            val withFlags = stampBetweenMarkedTechnique(set.withTechnique(technique))
            when (technique) {
                SeriesTechnique.NORMAL -> withFlags.copy(
                    isDropSet = false,
                    isRestPause = false,
                    restAfterSeconds = null,
                    isFailure = false,
                    intensityMode = if (withFlags.intensityMode == IntensityMode.FAILURE) IntensityMode.RPE else withFlags.intensityMode,
                )
                SeriesTechnique.REST_PAUSE -> withFlags.copy(
                    restAfterSeconds = MARKED_REST_PAUSE_SECONDS,
                    weight = rpWeights[idx] ?: withFlags.weight,
                    targetReps = ScheduledTechniqueDefaults.FOLLOW_UP_REPS,
                    targetRepsRange = null,
                    plannedTargetV2 = ScheduledTechniqueDefaults.FOLLOW_UP_REPS.toDouble(),
                    leftTarget = withFlags.leftTarget?.copy(
                        targetReps = ScheduledTechniqueDefaults.FOLLOW_UP_REPS,
                        targetRepsRange = null,
                    ),
                    rightTarget = withFlags.rightTarget?.copy(
                        targetReps = ScheduledTechniqueDefaults.FOLLOW_UP_REPS,
                        targetRepsRange = null,
                    ),
                    isFailure = true,
                    intensityMode = IntensityMode.FAILURE,
                )
                SeriesTechnique.DROPSET -> {
                    val hasFollowUp = (idx + 1) in eligibleSet
                    withFlags.copy(
                        restAfterSeconds = if (hasFollowUp) 0 else null,
                        weight = dropWeights[idx] ?: withFlags.weight,
                        targetReps = ScheduledTechniqueDefaults.FOLLOW_UP_REPS,
                        targetRepsRange = null,
                        plannedTargetV2 = ScheduledTechniqueDefaults.FOLLOW_UP_REPS.toDouble(),
                        leftTarget = withFlags.leftTarget?.copy(
                            targetReps = ScheduledTechniqueDefaults.FOLLOW_UP_REPS,
                            targetRepsRange = null,
                        ),
                        rightTarget = withFlags.rightTarget?.copy(
                            targetReps = ScheduledTechniqueDefaults.FOLLOW_UP_REPS,
                            targetRepsRange = null,
                        ),
                        isFailure = true,
                        intensityMode = IntensityMode.FAILURE,
                    )
                }
            }
        }
    }
}

private fun stampBetweenMarkedTechnique(set: ExerciseSet): ExerciseSet {
    if (set.plannedIntensityTechniques.none {
            it.type == TechniqueType.DROP_SET || it.type == TechniqueType.REST_PAUSE
        }
    ) {
        return set
    }
    return set.copy(
        plannedIntensityTechniques = set.plannedIntensityTechniques.map { technique ->
            if (technique.type == TechniqueType.DROP_SET || technique.type == TechniqueType.REST_PAUSE) {
                val cleaned = technique.params - "inlineEditor" - "weightPcts"
                technique.copy(params = cleaned + ("betweenMarked" to "true") + ("chainSet" to "true"))
            } else {
                technique
            }
        },
    )
}

fun Exercise.withSeriesTechniqueRange(
    fromIdx: Int,
    toIdx: Int,
    technique: SeriesTechnique,
    onlyFuture: Boolean = false,
    currentIdx: Int = -1,
): Exercise {
    if (sets.isEmpty()) return this
    val safeFrom = fromIdx.coerceIn(0, sets.lastIndex)
    val safeTo = toIdx.coerceIn(safeFrom, sets.lastIndex)
    val newSets = sets.mapIndexed { idx, set ->
        if (idx < safeFrom || idx > safeTo) set
        else {
            if (onlyFuture && idx <= currentIdx) set
            else set.withTechnique(technique)
        }
    }
    return copy(sets = newSets)
}

fun Session.transformExercisesFlat(transform: (Exercise) -> Exercise): Session {
    return copy(
        exercises = exercises.map(transform),
        parts = parts.map { part -> part.copy(exercises = part.exercises.map(transform)) },
    )
}
