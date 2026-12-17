package com.example.kpkn.domain.workout

import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.IntensityMode
import com.example.kpkn.data.models.UnilateralTarget

/**
 * Pure intra-session fatigue decay rules shared between live workout adaptation
 * and Session Editor smart-load previews.
 */
object EffectiveSetFatigueModel {
    const val MIN_PLANNED_RETENTION = 0.80

    fun isEffectivePlannedSet(set: ExerciseSet): Boolean =
        !set.isIneffective && !set.isEmptySlot

    fun liveDropFraction(
        actualRpe: Double?,
        actualRir: Double?,
        reachedFailure: Boolean,
        previousPlannedSet: ExerciseSet?,
        completedEffectiveCount: Int,
    ): Double {
        val base = when {
            reachedFailure || (actualRpe != null && actualRpe >= 9.5) || (actualRir != null && actualRir <= 0.0) -> 0.05
            (actualRpe != null && actualRpe >= 8.5) || (actualRir != null && actualRir <= 1.0) -> 0.035
            (actualRpe != null && actualRpe >= 7.5) || (actualRir != null && actualRir <= 2.0) -> 0.025
            actualRpe != null || actualRir != null -> 0.015
            else -> plannedDropFraction(previousPlannedSet)
        }
        val accumulationBonus = if (completedEffectiveCount >= 2) 0.005 else 0.0
        return (base + accumulationBonus).coerceAtMost(0.08)
    }

    fun plannedDropFraction(set: ExerciseSet?, sideTarget: UnilateralTarget? = null): Double {
        val isFailure = sideTarget?.intensityMode == IntensityMode.FAILURE ||
            set?.isFailure == true || set?.intensityMode == IntensityMode.FAILURE
        val rpe = sideTarget?.targetRPE ?: set?.targetRPE
        val rir = sideTarget?.targetRIR ?: set?.targetRIR
        return when {
            isFailure || (rpe != null && rpe >= 9.5) || rir == 0 -> 0.045
            (rpe != null && rpe >= 8.5) || rir == 1 -> 0.035
            (rpe != null && rpe >= 7.5) || rir == 2 -> 0.025
            rpe != null || rir != null -> 0.015
            else -> 0.025
        }
    }

    fun cumulativePlannedRetention(
        exercise: Exercise,
        targetSet: ExerciseSet,
        side: String? = null,
    ): Double {
        if (!isEffectivePlannedSet(targetSet)) return 1.0
        val idx = exercise.sets.indexOfFirst { it.id == targetSet.id }
        if (idx <= 0) return 1.0
        var retention = 1.0
        for (i in 0 until idx) {
            val prev = exercise.sets[i]
            if (!isEffectivePlannedSet(prev)) continue
            val prevSideTarget = when (side) {
                "L", "left" -> prev.leftTarget
                "R", "right" -> prev.rightTarget
                else -> null
            }
            retention *= (1.0 - plannedDropFraction(prev, prevSideTarget))
        }
        return retention.coerceAtLeast(MIN_PLANNED_RETENTION)
    }
}
