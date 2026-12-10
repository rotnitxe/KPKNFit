package com.example.kpkn.screens.workout

import com.example.kpkn.domain.sessionassistant.withTechnique
import com.example.kpkn.domain.sessionassistant.SeriesTechnique
import com.example.kpkn.domain.sessionassistant.applyMarkedSeriesTechnique
import com.example.kpkn.data.models.Session
import com.example.kpkn.domain.workout.WorkoutStructuralEditor

/** One atomic plan change for all selected exercises, including unstarted sets before the cursor. */
internal fun pendingTechniqueMutation(
    state: WorkoutUiState,
    exerciseIds: Set<String>,
    technique: SeriesTechnique,
    requested: Map<String, Set<Int>> = emptyMap(),
): Session? {
    val base = state.session ?: return null
    return WorkoutStructuralEditor.withModeSession(base, state.activeMode) { mode ->
        var next = mode
        mode.allExercises().filter { it.id in exerciseIds && it.id !in state.skippedExerciseIds }.forEach { exercise ->
            val eligible = (requested[exercise.id] ?: exercise.sets.indices.toSet()).filter { index ->
                index in exercise.sets.indices && !exercise.sets[index].isEmptySlot &&
                    !WorkoutStepRules.isSetOmitted(exercise.id, index, state.omittedSetKeys) &&
                    exercise.completionKeysForSet(index).none { it in state.completedSets }
            }.toSet()
            if (eligible.isNotEmpty()) next = WorkoutStructuralEditor.replaceExerciseById(next, exercise.id) { ex ->
                var sets = ex.sets.mapIndexed { index, set ->
                    if (index !in eligible) set else set.copy(loadModeV2 = resolvePersistedLoadModeForSet(
                        ex.id, index, state.exerciseTags[ex.id], state.persistedLoadModeBySet, state.persistedLoadModeByExercise) ?: set.loadModeV2)
                }
                val recordedLoad: (Int) -> Double? = { idx ->
                    ex.completionKeysForSet(idx)
                        .firstNotNullOfOrNull { key -> state.completedSets[key]?.weight?.takeIf { it > 0.0 } }
                }
                sets = when {
                    technique == SeriesTechnique.NORMAL -> {
                        applyMarkedSeriesTechnique(sets, eligible, SeriesTechnique.NORMAL)
                    }
                    eligible == setOf(0) -> {
                        sets.mapIndexed { index, set ->
                            if (index == 0) set.withTechnique(technique) else set
                        }
                    }
                    else -> {
                        val groups = mutableListOf<MutableList<Int>>()
                        for (index in eligible.filter { it > 0 }.sorted()) {
                            val group = groups.lastOrNull()
                            if (group != null && group.last() == index - 1) group.add(index) else groups.add(mutableListOf(index))
                        }
                        var chained = sets
                        for (group in groups) {
                            chained = applyMarkedSeriesTechnique(
                                sets = chained,
                                selectedIndices = group.toSet(),
                                technique = technique,
                                recordedLoadForIndex = recordedLoad,
                            )
                        }
                        chained
                    }
                }
                ex.copy(sets = sets)
            }
        }
        next
    }
}
