package com.example.kpkn.domain.workout

import com.example.kpkn.data.exercises.sharedLoadConfigurationId
import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.domain.exercises.normalizeExerciseIdentityToken
import com.example.kpkn.domain.exercises.resolveCanonicalExerciseId
import com.example.kpkn.domain.time.TrainingDates
import java.util.Locale

/**
 * Single deterministic source of truth for per-set previous history ("Anterior") and
 * per-tag top working set resolution.
 *
 * Enforces:
 * - Lowercase canonical/identity key matching
 * - Strict `catalogConfigurationId` matching when declared
 * - Strict tag UUID isolation (zero cross-tag fallback)
 * - Chronological sorting via [TrainingDates.logDateMs]
 * - Working-set filtering and unilateral `side` + `setIndex` alignment
 */
object LiveSetHistoryResolver {

    fun identityKeysFor(exercise: Exercise): Set<String> = identityKeysFor(
        canonicalId = exercise.canonicalExerciseId,
        exerciseDbId = exercise.exerciseDbId,
        catalogDefinitionId = exercise.catalogDefinitionId,
        exerciseId = exercise.exerciseId ?: exercise.id,
        name = exercise.name,
    )

    fun identityKeysFor(exercise: CompletedExercise): Set<String> = identityKeysFor(
        canonicalId = exercise.canonicalExerciseId,
        exerciseDbId = exercise.exerciseDbId,
        catalogDefinitionId = exercise.catalogDefinitionId,
        exerciseId = exercise.exerciseId,
        name = exercise.exerciseName,
    )

    fun identityKeysFor(
        canonicalId: String?,
        exerciseDbId: String?,
        catalogDefinitionId: String?,
        exerciseId: String?,
        name: String,
    ): Set<String> {
        val keys = linkedSetOf<String>()
        fun add(raw: String?) {
            raw?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }?.let(keys::add)
        }
        add(canonicalId)
        add(exerciseDbId)
        add(catalogDefinitionId)
        add(exerciseId)
        val token = normalizeExerciseIdentityToken(name)
        if (token.isNotBlank()) keys += "custom:$token"
        keys += resolveCanonicalExerciseId(
            explicitCanonicalId = canonicalId,
            exerciseDbId = exerciseDbId,
            exerciseId = exerciseId,
            exerciseName = name,
            fallbackId = exerciseId,
        ).lowercase(Locale.ROOT)
        return keys.filter { it.isNotBlank() }.toSet()
    }

    fun matchingCompletedExercise(
        log: WorkoutLog,
        exercise: Exercise,
        keys: Set<String> = identityKeysFor(exercise),
    ): CompletedExercise? {
        val configId = sharedLoadConfigurationId(exercise)
        return log.completedExercises.firstOrNull { completed ->
            if (!identityKeysOverlap(identityKeysFor(completed), keys)) return@firstOrNull false
            if (configId != null) {
                sharedLoadConfigurationId(completed) == configId
            } else {
                true
            }
        }
    }

    fun matchingCompletedExercise(
        log: WorkoutLog,
        keys: Set<String>,
        configurationId: String?,
    ): CompletedExercise? = log.completedExercises.firstOrNull { completed ->
        if (!identityKeysOverlap(identityKeysFor(completed), keys)) return@firstOrNull false
        if (configurationId != null) {
            sharedLoadConfigurationId(completed) == configurationId
        } else {
            true
        }
    }

    fun previousSetFor(
        exercise: Exercise,
        setIdx: Int,
        side: String? = null,
        activeTag: WorkoutTag? = null,
        allTags: List<WorkoutTag> = emptyList(),
        logsNewestFirst: List<WorkoutLog>,
        activeMachineBrand: String? = null,
    ): CompletedSet? {
        if (setIdx < 0 || logsNewestFirst.isEmpty()) return null
        val keys = identityKeysFor(exercise)
        val configId = sharedLoadConfigurationId(exercise)
        val normalizedSide = normalizeSide(side)
        val sortedLogs = sortLogsNewestFirst(logsNewestFirst)
        val allowBodyweight = exercise.sets.getOrNull(setIdx)?.loadModeV2 == LoadModeV2.BODYWEIGHT

        for (log in sortedLogs) {
            if (activeTag != null && !WorkoutTagResolver.isAfterReset(log.date, activeTag.historyResetAtIso)) {
                continue
            }
            val completed = matchingCompletedExercise(log, keys, configId) ?: continue
            if (activeTag != null && !logCouldContainTag(log, completed, activeTag, allTags)) {
                continue
            }

            val logTagName = WorkoutTagResolver.lookupLogTagName(log, completed)
            val logTagId = WorkoutTagResolver.lookupLogTagId(log, completed)

            val eligibleSets = completed.sets.filter { set ->
                isEligiblePreviousSet(
                    set = set,
                    expectedSide = normalizedSide,
                    allowBodyweight = allowBodyweight,
                ) && (
                    activeTag == null || setMatchesTagStrict(
                        set = set,
                        tag = activeTag,
                        allTags = allTags,
                        logExerciseTag = logTagName,
                        logExerciseTagId = logTagId,
                        activeMachineBrand = activeMachineBrand,
                    )
                    )
            }
            if (eligibleSets.isEmpty()) continue

            // Prefer exact setIndex match; if missing (legacy logs without setIndex), use working-set ordinal.
            val exact = eligibleSets.firstOrNull { it.setIndex == setIdx }
            if (exact != null) return exact

            val unindexedMatch = eligibleSets
                .filter { it.setIndex == null }
                .getOrNull(setIdx)
            if (unindexedMatch != null) return unindexedMatch

            val ordinalMatch = eligibleSets.getOrNull(setIdx)
            if (ordinalMatch != null) return ordinalMatch
        }
        return null
    }

    fun topWorkingSetForTag(
        exercise: Exercise,
        tag: WorkoutTag,
        allTags: List<WorkoutTag> = listOf(tag),
        currentSessionSetsNewestLast: List<CompletedSet>,
        historicalLogsNewestFirst: List<WorkoutLog>,
        activeMachineBrand: String? = null,
    ): CompletedSet? {
        val currentMatches = currentSessionSetsNewestLast.filter { set ->
            isWorkingLoadSet(set) && setMatchesTagStrictInCurrentSession(
                set = set,
                tag = tag,
                allTags = allTags,
                activeMachineBrand = activeMachineBrand,
            )
        }
        if (currentMatches.isNotEmpty()) {
            return pickTopWorkingSet(currentMatches)
        }

        val keys = identityKeysFor(exercise)
        val configId = sharedLoadConfigurationId(exercise)
        return topWorkingSetForTag(
            tag = tag,
            allTags = allTags,
            currentSessionSetsNewestLast = emptyList(),
            historicalLogsNewestFirst = historicalLogsNewestFirst,
            matchingExercise = { log -> matchingCompletedExercise(log, keys, configId) },
            activeMachineBrand = activeMachineBrand,
        )
    }

    fun topWorkingSetForTag(
        tag: WorkoutTag,
        allTags: List<WorkoutTag> = listOf(tag),
        currentSessionSetsNewestLast: List<CompletedSet>,
        historicalLogsNewestFirst: List<WorkoutLog>,
        matchingExercise: (WorkoutLog) -> CompletedExercise?,
        activeMachineBrand: String? = null,
    ): CompletedSet? {
        val currentMatches = currentSessionSetsNewestLast.filter { set ->
            isWorkingLoadSet(set) && setMatchesTagStrictInCurrentSession(
                set = set,
                tag = tag,
                allTags = allTags,
                activeMachineBrand = activeMachineBrand,
            )
        }
        if (currentMatches.isNotEmpty()) {
            return pickTopWorkingSet(currentMatches)
        }

        val sortedLogs = sortLogsNewestFirst(historicalLogsNewestFirst)
        for (log in sortedLogs) {
            if (!WorkoutTagResolver.isAfterReset(log.date, tag.historyResetAtIso)) continue
            val completed = matchingExercise(log) ?: continue
            if (!logCouldContainTag(log, completed, tag, allTags)) continue
            val logTagName = WorkoutTagResolver.lookupLogTagName(log, completed)
            val logTagId = WorkoutTagResolver.lookupLogTagId(log, completed)
            val matchingSets = completed.sets.filter { set ->
                isWorkingLoadSet(set) && setMatchesTagStrict(
                    set = set,
                    tag = tag,
                    allTags = allTags,
                    logExerciseTag = logTagName,
                    logExerciseTagId = logTagId,
                    activeMachineBrand = activeMachineBrand,
                )
            }
            if (matchingSets.isNotEmpty()) {
                return pickTopWorkingSet(matchingSets)
            }
        }
        return null
    }

    fun sortLogsNewestFirst(logs: List<WorkoutLog>): List<WorkoutLog> {
        if (logs.size <= 1) return logs
        return logs.sortedWith(
            compareByDescending<WorkoutLog> { TrainingDates.logDateMs(it) }
                .thenByDescending { it.date },
        )
    }

    fun isWorkingLoadSet(set: CompletedSet): Boolean =
        !set.isWarmup &&
            !set.skipped &&
            !set.isFailedSet &&
            set.reps > 0 &&
            CompletedSetLoadSemantics.mode(set) != LoadModeV2.BODYWEIGHT &&
            inputLoadKg(set) > 0.0

    fun inputLoadKg(set: CompletedSet): Double =
        LoadSuggestionEngine.inputLoad(set, LoadSuggestionEngine.resolvedLoadMode(set))

    private fun pickTopWorkingSet(sets: List<CompletedSet>): CompletedSet? {
        if (sets.isEmpty()) return null
        var best = sets.first()
        var bestLoad = inputLoadKg(best)
        for (i in 1 until sets.size) {
            val candidate = sets[i]
            val load = inputLoadKg(candidate)
            if (load > bestLoad + 1e-6 ||
                (kotlin.math.abs(load - bestLoad) <= 1e-6 && candidate.reps >= best.reps)
            ) {
                best = candidate
                bestLoad = load
            }
        }
        return best
    }

    private fun isEligiblePreviousSet(
        set: CompletedSet,
        expectedSide: String?,
        allowBodyweight: Boolean,
    ): Boolean {
        if (set.isWarmup || set.skipped || set.isFailedSet) return false
        val setSide = normalizeSide(set.side)
        if (expectedSide != null && setSide != null && setSide != expectedSide) return false
        val mode = CompletedSetLoadSemantics.mode(set)
        if (mode == LoadModeV2.BODYWEIGHT) return allowBodyweight && set.reps > 0
        return set.reps > 0 && inputLoadKg(set) > 0.0
    }

    private fun logCouldContainTag(
        log: WorkoutLog,
        completed: CompletedExercise,
        tag: WorkoutTag,
        allTags: List<WorkoutTag>,
    ): Boolean {
        val hasSetMatch = completed.sets.any { set ->
            !set.tagId.isNullOrBlank() || !set.tagName.isNullOrBlank()
        }
        if (hasSetMatch) {
            return true
        }
        return WorkoutTagResolver.logMatchesTag(
            log = log,
            exercise = completed,
            tag = tag,
            allTags = allTags.ifEmpty { listOf(tag) },
        )
    }

    fun setMatchesTagStrictInCurrentSession(
        set: CompletedSet,
        tag: WorkoutTag,
        allTags: List<WorkoutTag>,
        activeMachineBrand: String? = null,
    ): Boolean {
        if (set.tagId.isNullOrBlank() && set.tagName.isNullOrBlank()) {
            return false
        }
        return setMatchesTagStrict(
            set = set,
            tag = tag,
            allTags = allTags,
            logExerciseTag = null,
            logExerciseTagId = null,
            activeMachineBrand = activeMachineBrand,
        )
    }

    fun setMatchesTagStrict(
        set: CompletedSet,
        tag: WorkoutTag,
        allTags: List<WorkoutTag>,
        logExerciseTag: String?,
        logExerciseTagId: String?,
        activeMachineBrand: String? = null,
    ): Boolean {
        val sameNameCount = allTags.count { WorkoutTagResolver.namesMatch(it.name, tag.name) }
        val setId = set.tagId?.trim().orEmpty()
        if (setId.isNotEmpty()) {
            return if (WorkoutTagResolver.isInternalId(setId)) {
                setId == tag.id
            } else if (sameNameCount <= 1) {
                setId == tag.id || WorkoutTagResolver.namesMatch(setId, tag.name)
            } else {
                setId == tag.id || (
                    WorkoutTagResolver.namesMatch(setId, tag.name) &&
                        brandCompatible(set.machineBrand, activeMachineBrand)
                    )
            }
        }
        val setName = set.tagName?.trim().orEmpty()
        if (setName.isNotEmpty()) {
            if (!WorkoutTagResolver.namesMatch(setName, tag.name)) return false
            return if (sameNameCount <= 1) true else brandCompatible(set.machineBrand, activeMachineBrand)
        }
        if (!logExerciseTagId.isNullOrBlank()) {
            val trimmed = logExerciseTagId.trim()
            return if (WorkoutTagResolver.isInternalId(trimmed)) {
                trimmed == tag.id
            } else {
                trimmed == tag.id || (sameNameCount <= 1 && WorkoutTagResolver.namesMatch(trimmed, tag.name))
            }
        }
        if (!logExerciseTag.isNullOrBlank()) {
            val trimmed = logExerciseTag.trim()
            return if (WorkoutTagResolver.isInternalId(trimmed)) {
                trimmed == tag.id
            } else {
                trimmed == tag.id || (sameNameCount <= 1 && WorkoutTagResolver.namesMatch(trimmed, tag.name))
            }
        }
        return tag.ownsUntaggedHistory
    }

    private fun brandCompatible(setBrand: String?, activeBrand: String?): Boolean {
        val a = WorkoutTagResolver.normalizeBrand(setBrand)
        val b = WorkoutTagResolver.normalizeBrand(activeBrand)
        if (a.isEmpty() || b.isEmpty()) return a == b
        return a == b
    }

    private fun normalizeSide(raw: String?): String? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
        "l", "left" -> "left"
        "r", "right" -> "right"
        else -> null
    }

    private fun identityKeysOverlap(left: Set<String>, right: Set<String>): Boolean =
        left.any { it in right }
}
