package com.example.kpkn.domain.sessionassistant

import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.domain.workout.completionKeysForSet
import com.example.kpkn.domain.workout.expectedSidesForSetIndex
import com.example.kpkn.domain.workout.isSetDone

/** B4 changes the technique within each pending series, preserving the full plan. */
internal fun applyQuickSeriesTechnique(
    exercise: Exercise,
    completedSets: Map<String, CompletedSet>,
    fromIndex: Int,
    technique: SeriesTechnique,
): Exercise {
    if (fromIndex !in exercise.sets.indices) return exercise
    val pendingIndices = exercise.sets.indices.filter { index ->
        index >= fromIndex &&
            !exercise.sets[index].isEmptySlot &&
            !exercise.isSetDone(completedSets, index)
    }
    if (pendingIndices.isEmpty()) return exercise

    val recordedLoad: (Int) -> Double? = { idx ->
        completionKeysForSet(exercise.id, idx, exercise.expectedSidesForSetIndex(idx))
            .firstNotNullOfOrNull { key -> completedSets[key]?.weight?.takeIf { w -> w > 0.0 } }
    }
    val nextSets = when {
        technique == SeriesTechnique.NORMAL -> {
            applyMarkedSeriesTechnique(exercise.sets, pendingIndices.toSet(), SeriesTechnique.NORMAL)
        }
        pendingIndices == listOf(0) -> {
            exercise.sets.mapIndexed { index, set ->
                if (index == 0) set.withTechnique(technique) else set
            }
        }
        else -> {
            val chainedIndices = pendingIndices.filter { it > 0 }.toSet()
            applyMarkedSeriesTechnique(
                sets = exercise.sets,
                selectedIndices = chainedIndices,
                technique = technique,
                recordedLoadForIndex = recordedLoad,
            )
        }
    }
    return exercise.copy(sets = nextSets)
}
