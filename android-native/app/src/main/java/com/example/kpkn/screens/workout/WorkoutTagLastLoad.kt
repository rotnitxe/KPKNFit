package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.domain.workout.LiveSetHistoryResolver

internal object WorkoutTagLastLoad {
    const val EMPTY_LABEL = "Sin historial"

    fun format(weightKg: Double, reps: Int): String = "Top set · ${formatWeightKg(weightKg)} kg × $reps"

    fun label(
        tagId: String,
        tagName: String,
        currentSessionSetsNewestLast: List<CompletedSet>,
        historicalLogsNewestFirst: List<WorkoutLog>,
        ownsUntaggedHistory: Boolean = false,
        historyResetAtIso: String? = null,
        allTags: List<WorkoutTag> = emptyList(),
        activeMachineBrand: String? = null,
        matchingExercise: (WorkoutLog) -> CompletedExercise?,
    ): String {
        val load = lastWorkingLoad(
            tagId = tagId,
            tagName = tagName,
            currentSessionSetsNewestLast = currentSessionSetsNewestLast,
            historicalLogsNewestFirst = historicalLogsNewestFirst,
            ownsUntaggedHistory = ownsUntaggedHistory,
            historyResetAtIso = historyResetAtIso,
            allTags = allTags,
            activeMachineBrand = activeMachineBrand,
            matchingExercise = matchingExercise,
        ) ?: return EMPTY_LABEL
        return format(load.first, load.second)
    }

    fun label(
        tag: WorkoutTag,
        currentSessionSetsNewestLast: List<CompletedSet>,
        historicalLogsNewestFirst: List<WorkoutLog>,
        allTags: List<WorkoutTag> = listOf(tag),
        activeMachineBrand: String? = null,
        matchingExercise: (WorkoutLog) -> CompletedExercise?,
    ): String = label(
        tagId = tag.id,
        tagName = tag.name,
        currentSessionSetsNewestLast = currentSessionSetsNewestLast,
        historicalLogsNewestFirst = historicalLogsNewestFirst,
        ownsUntaggedHistory = tag.ownsUntaggedHistory,
        historyResetAtIso = tag.historyResetAtIso,
        allTags = allTags,
        activeMachineBrand = activeMachineBrand,
        matchingExercise = matchingExercise,
    )

    fun lastWorkingLoad(
        tag: WorkoutTag,
        currentSessionSetsNewestLast: List<CompletedSet>,
        historicalLogsNewestFirst: List<WorkoutLog>,
        allTags: List<WorkoutTag> = listOf(tag),
        activeMachineBrand: String? = null,
        matchingExercise: (WorkoutLog) -> CompletedExercise?,
    ): Pair<Double, Int>? = lastWorkingLoad(
        tagId = tag.id,
        tagName = tag.name,
        currentSessionSetsNewestLast = currentSessionSetsNewestLast,
        historicalLogsNewestFirst = historicalLogsNewestFirst,
        ownsUntaggedHistory = tag.ownsUntaggedHistory,
        historyResetAtIso = tag.historyResetAtIso,
        allTags = allTags,
        activeMachineBrand = activeMachineBrand,
        matchingExercise = matchingExercise,
    )

    fun lastWorkingLoad(
        tagId: String,
        tagName: String,
        currentSessionSetsNewestLast: List<CompletedSet>,
        historicalLogsNewestFirst: List<WorkoutLog>,
        ownsUntaggedHistory: Boolean = false,
        historyResetAtIso: String? = null,
        allTags: List<WorkoutTag> = emptyList(),
        activeMachineBrand: String? = null,
        matchingExercise: (WorkoutLog) -> CompletedExercise?,
    ): Pair<Double, Int>? {
        val tag = WorkoutTag(
            id = tagId,
            name = tagName,
            ownsUntaggedHistory = ownsUntaggedHistory,
            historyResetAtIso = historyResetAtIso,
        )
        val topSet = LiveSetHistoryResolver.topWorkingSetForTag(
            tag = tag,
            allTags = allTags.ifEmpty { listOf(tag) },
            currentSessionSetsNewestLast = currentSessionSetsNewestLast,
            historicalLogsNewestFirst = historicalLogsNewestFirst,
            matchingExercise = matchingExercise,
            activeMachineBrand = activeMachineBrand,
        ) ?: return null
        return LiveSetHistoryResolver.inputLoadKg(topSet) to topSet.reps
    }

    fun lastMatchingWorkingSet(
        setsNewestFirst: List<CompletedSet>,
        tagId: String,
        tagName: String,
        logExerciseTag: String?,
        logExerciseTagId: String? = null,
        ownsUntaggedHistory: Boolean = false,
        allTags: List<WorkoutTag> = emptyList(),
        activeMachineBrand: String? = null,
    ): CompletedSet? = lastMatchingWorkingSet(
        setsNewestFirst = setsNewestFirst,
        tag = WorkoutTag(
            id = tagId,
            name = tagName,
            ownsUntaggedHistory = ownsUntaggedHistory,
        ),
        logExerciseTag = logExerciseTag,
        logExerciseTagId = logExerciseTagId,
        allTags = allTags,
        activeMachineBrand = activeMachineBrand,
    )

    fun lastMatchingWorkingSet(
        setsNewestFirst: List<CompletedSet>,
        tag: WorkoutTag,
        logExerciseTag: String?,
        logExerciseTagId: String?,
        allTags: List<WorkoutTag> = listOf(tag),
        activeMachineBrand: String? = null,
    ): CompletedSet? {
        return setsNewestFirst.firstOrNull { set ->
            LiveSetHistoryResolver.isWorkingLoadSet(set) &&
                LiveSetHistoryResolver.setMatchesTagStrict(
                    set = set,
                    tag = tag,
                    allTags = allTags.ifEmpty { listOf(tag) },
                    logExerciseTag = logExerciseTag,
                    logExerciseTagId = logExerciseTagId,
                    activeMachineBrand = activeMachineBrand,
                )
        }
    }

    private fun formatWeightKg(weightKg: Double): String {
        val rounded = kotlin.math.round(weightKg * 10.0) / 10.0
        return if (rounded == rounded.toLong().toDouble()) {
            rounded.toLong().toString()
        } else {
            rounded.toString()
        }
    }
}
