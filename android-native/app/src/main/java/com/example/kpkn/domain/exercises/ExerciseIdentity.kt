package com.example.kpkn.domain.exercises

import com.example.kpkn.data.exercises.resolveExerciseId
import com.example.kpkn.data.models.CompletedExercise
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.data.models.ExerciseSet
import com.example.kpkn.data.models.ExerciseRelationshipType
import com.example.kpkn.data.models.ExerciseDiscomfortReport
import com.example.kpkn.data.models.ExerciseSetupDetails
import com.example.kpkn.data.models.TrainingMode
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.data.models.OngoingWorkoutState
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SessionPart
import com.example.kpkn.data.models.SetPurpose
import com.example.kpkn.data.models.UnitModeV2
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.data.protocols.PlanProvenanceClass
import java.text.Normalizer

private val exerciseIdentityStripRegex = Regex("\\p{Mn}+")
private val exerciseIdentitySeparatorRegex = Regex("[^\\p{L}\\p{Nd}]+")

/**
 * Identidad estable de UN elemento de receta (§14.4): `sessionId` /
 * `exerciseId` derivados de (programId, recipeId, contentVersion,
 * weekOccurrence, weekNumber, dayId[, slotId]) — el tuple de §14.4 más
 * `programId` (desviación documentada: evita colisiones de PK/índice de Room
 * entre borradores que comparten receta) y `weekNumber` (dos semanas de la
 * misma receta pueden reutilizar el mismo `dayId`).
 *
 * - `dayId` sin `slotId` → prefijo `rs_` (sesión del día).
 * - con `slotId` → prefijo `re_` (ejercicio del slot).
 *
 * El hash es SHA-256 en hex: la misma tupla siempre devuelve el mismo id
 * (reconstruir la misma ocurrencia no remapea sesiones entrenadas) y dos
 * slots/configuraciones distintas nunca comparten id. Las recetas legacy
 * (`dayId`/`slotId` null) NO usan esta vía: siguen con [IdProvider].
 */
fun stableRecipeElementId(
    programId: String,
    recipeId: String,
    contentVersion: Int,
    weekOccurrence: Int,
    weekNumber: Int,
    dayId: String,
    slotId: String? = null,
): String {
    val tuple = listOf(
        programId,
        recipeId,
        contentVersion.toString(),
        weekOccurrence.toString(),
        weekNumber.toString(),
        dayId,
        slotId.orEmpty(),
    ).joinToString("|")
    val hex = java.security.MessageDigest.getInstance("SHA-256")
        .digest(tuple.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> (byte.toInt() and 0xFF).toString(16).padStart(2, '0') }
    return (if (slotId == null) "rs_" else "re_") + hex.take(32)
}

fun normalizeExerciseIdentityToken(value: String): String {
    if (value.isBlank()) return ""
    val stripped = Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
        .replace(exerciseIdentityStripRegex, "")
    return stripped
        .lowercase()
        .replace(exerciseIdentitySeparatorRegex, " ")
        .trim()
}

private fun normalizeCanonicalId(value: String?): String? =
    value
        ?.trim()
        ?.lowercase()
        ?.takeIf { it.isNotBlank() }

fun resolveCanonicalExerciseId(
    explicitCanonicalId: String?,
    exerciseDbId: String?,
    exerciseId: String?,
    exerciseName: String,
    fallbackId: String? = null,
): String {
    normalizeCanonicalId(explicitCanonicalId)?.let { return it }

    resolveExerciseId(exerciseDbId ?: exerciseId)?.let { return it }

    normalizeCanonicalId(exerciseDbId)?.let { return it }

    val normalizedName = normalizeExerciseIdentityToken(exerciseName)
    if (normalizedName.isNotBlank()) {
        return "custom:$normalizedName"
    }

    normalizeCanonicalId(exerciseId)?.let { return "legacy:$it" }
    normalizeCanonicalId(fallbackId)?.let { return "local:$it" }
    return "unknown"
}

private fun normalizeRelationAnchorId(value: String?): String? =
    value
        ?.trim()
        ?.lowercase()
        ?.takeIf { it.isNotBlank() }

fun Exercise.resolvedCanonicalExerciseId(): String = resolveCanonicalExerciseId(
    explicitCanonicalId = canonicalExerciseId,
    exerciseDbId = exerciseDbId,
    exerciseId = exerciseId,
    exerciseName = name,
    fallbackId = id,
)

fun CompletedExercise.resolvedCanonicalExerciseId(): String = resolveCanonicalExerciseId(
    explicitCanonicalId = canonicalExerciseId,
    exerciseDbId = exerciseDbId,
    exerciseId = exerciseId,
    exerciseName = exerciseName,
    fallbackId = exerciseId,
)

fun Exercise.resolvedExerciseFamilyId(): String =
    normalizeRelationAnchorId(exerciseFamilyId) ?: resolvedCanonicalExerciseId()

fun Exercise.resolvedRelationAnchorId(): String =
    normalizeRelationAnchorId(relativeToCanonicalExerciseId) ?: resolvedCanonicalExerciseId()

fun CompletedExercise.resolvedRelationAnchorId(): String =
    normalizeRelationAnchorId(relativeToCanonicalExerciseId) ?: resolvedCanonicalExerciseId()

fun Exercise.analyticsExerciseKey(): String = "exercise:${resolvedCanonicalExerciseId()}"

fun CompletedExercise.analyticsExerciseKey(): String = "exercise:${resolvedCanonicalExerciseId()}"

fun Exercise.analyticsAnchorKey(): String = "anchor:${resolvedRelationAnchorId()}"

fun CompletedExercise.analyticsAnchorKey(): String = "anchor:${resolvedRelationAnchorId()}"

fun Exercise.normalizedIdentityFields(): Exercise {
    val canonicalId = resolvedCanonicalExerciseId()
    val relationAnchor = normalizeRelationAnchorId(relativeToCanonicalExerciseId)
        ?.takeIf { it != canonicalId }
    return copy(
        canonicalExerciseId = canonicalId,
        exerciseFamilyId = normalizeRelationAnchorId(exerciseFamilyId) ?: canonicalId,
        relativeToCanonicalExerciseId = relationAnchor,
        relationshipNotes = relationshipNotes?.trim()?.takeIf { it.isNotBlank() },
    )
}

fun CompletedExercise.normalizedIdentityFields(): CompletedExercise {
    val canonicalId = resolvedCanonicalExerciseId()
    val relationAnchor = normalizeRelationAnchorId(relativeToCanonicalExerciseId)
        ?.takeIf { it != canonicalId }
    return copy(
        canonicalExerciseId = canonicalId,
        relativeToCanonicalExerciseId = relationAnchor,
    )
}

fun ExerciseDiscomfortReport.normalizedIdentityFields(): ExerciseDiscomfortReport {
    val canonicalId = resolveCanonicalExerciseId(
        explicitCanonicalId = canonicalExerciseId,
        exerciseDbId = exerciseDbId,
        exerciseId = exerciseId,
        exerciseName = exerciseName,
        fallbackId = exerciseId,
    )
    return copy(canonicalExerciseId = canonicalId)
}

fun Session.normalizedIdentityFields(): Session = copy(
    exercises = exercises.map { it.normalizedIdentityFields() },
    // Keep the complete multimodal part payload. Reconstructing SessionPart here
    // used to erase duration, cardio/mobility flags, series and configuration on
    // every repository write.
    parts = parts.map { part -> part.copy(exercises = part.exercises.map { it.normalizedIdentityFields() }) },
    sessionB = sessionB?.normalizedIdentityFields(),
    sessionC = sessionC?.normalizedIdentityFields(),
    sessionD = sessionD?.normalizedIdentityFields(),
    trainingBackup = trainingBackup?.copy(
        exercises = trainingBackup.exercises.map { it.normalizedIdentityFields() },
        parts = trainingBackup.parts.map { backupPart ->
            backupPart.copy(exercises = backupPart.exercises.map { it.normalizedIdentityFields() })
        },
    ),
)

/** D3: colapso por-id suelto↔grupo en lectura (portada/estructura/editor). */
fun Program.normalizedSessionStructures(): Program = copy(
    macrocycles = macrocycles.map { macro ->
        macro.copy(
            blocks = macro.blocks.map { block ->
                block.copy(
                    mesocycles = block.mesocycles.map { meso ->
                        meso.copy(
                            weeks = meso.weeks.map { week ->
                                week.copy(
                                    sessions = week.sessions.map {
                                        com.example.kpkn.domain.exercises.catalogv2.SessionCatalogNameReconciler.normalizeSessionStructure(it)
                                    },
                                )
                            },
                        )
                    },
                )
            },
        )
    },
)

fun Program.normalizedIdentityFields(): Program {
    val importedProgram = planProvenance?.category == PlanProvenanceClass.IMPORTED
    return copy(
        macrocycles = macrocycles.map { macro ->
            macro.copy(
                blocks = macro.blocks.map { block ->
                    block.copy(
                        mesocycles = block.mesocycles.map { meso ->
                            meso.copy(
                                weeks = meso.weeks.map { week ->
                                    week.copy(
                                        sessions = week.sessions.map { session ->
                                            val withRecoveredOccurrences = if (importedProgram) {
                                                session.recoverImportedLegacyCatalogOccurrences()
                                            } else {
                                                session
                                            }
                                            withRecoveredOccurrences.normalizedIdentityFields()
                                        },
                                    )
                                },
                            )
                        },
                    )
                },
            )
        },
    )
}

/**
 * El JSON importado anterior a occurrenceId puede conservar una selección v2 completa.
 * Su id local sólo sirve si identifica un ejercicio único de esta sesión; los nombres
 * y alias de catálogo no participan en la recuperación.
 */
private fun Session.recoverImportedLegacyCatalogOccurrences(): Session {
    val exercisesInSession = allExercises()
    val exerciseIdCounts = exercisesInSession.groupingBy { it.id }.eachCount()
    val existingOccurrences = exercisesInSession.mapNotNull { exercise ->
        exercise.occurrenceId?.takeIf(String::isNotBlank)
    }.toSet()
    val recoverableIds = exercisesInSession.asSequence()
        .filter { exercise ->
            exercise.occurrenceId.isNullOrBlank() &&
                exercise.id.isNotBlank() &&
                exerciseIdCounts[exercise.id] == 1 &&
                exercise.id !in existingOccurrences &&
                !exercise.catalogRevision.isNullOrBlank() &&
                !exercise.catalogDefinitionId.isNullOrBlank() &&
                !exercise.catalogConfigurationId.isNullOrBlank() &&
                !exercise.performanceProfileId.isNullOrBlank()
        }
        .map { it.id }
        .toSet()

    fun Exercise.recoverOccurrence(): Exercise =
        if (id in recoverableIds && occurrenceId.isNullOrBlank()) copy(occurrenceId = id) else this

    return copy(
        exercises = exercises.map { it.recoverOccurrence() },
        parts = parts.map { part -> part.copy(exercises = part.exercises.map { it.recoverOccurrence() }) },
        sessionB = sessionB?.recoverImportedLegacyCatalogOccurrences(),
        sessionC = sessionC?.recoverImportedLegacyCatalogOccurrences(),
        sessionD = sessionD?.recoverImportedLegacyCatalogOccurrences(),
    )
}

fun WorkoutLog.normalizedIdentityFields(): WorkoutLog = copy(
    completedExercises = completedExercises.map { it.normalizedIdentityFields() },
    postExerciseReports = postExerciseReports.map { it.normalizedIdentityFields() },
)

fun OngoingWorkoutState.normalizedIdentityFields(): OngoingWorkoutState = copy(
    session = session.normalizedIdentityFields(),
)

fun Exercise.replacedWithCatalogExercise(
    info: ExerciseMuscleInfo,
    selectedAspects: Map<String, String>? = null,
    variantName: String? = null,
    variantGroupId: String? = null,
    variantGroupName: String? = null,
): Exercise {
    val setup = info.setupDetails?.let {
        ExerciseSetupDetails(
            seatPosition = it.seatPosition,
            pinPosition = it.pinPosition,
            equipmentNotes = it.equipmentNotes,
        )
    }
    val canonicalId = resolveCanonicalExerciseId(
        explicitCanonicalId = info.id,
        exerciseDbId = info.id,
        exerciseId = info.id,
        exerciseName = info.name,
        fallbackId = id,
    )
    val defaultLoadMode = defaultReplacementLoadMode(info)
    val effectiveMuscles = if (selectedAspects != null && !info.catalogOptionAxes.isNullOrEmpty()) {
        val selectedOptions = selectedAspects.mapNotNull { (aspectId, optId) ->
            info.catalogOptionAxes
                ?.firstOrNull { it.id == aspectId }
                ?.options
                ?.firstOrNull { it.id == optId }
        }
        TechnicalAspectEngine.computeEffectiveMuscles(
            baseMuscles = info.involvedMuscles,
            selectedOptions = selectedOptions,
        ).effectiveMuscles
    } else {
        null
    }
    val hadApreBlock = apreBlock != null
    return copy(
        name = info.name,
        exerciseDbId = info.id,
        exerciseId = info.id,
        canonicalExerciseId = canonicalId,
        exerciseFamilyId = canonicalId,
        trainingMode = TrainingMode.REPS,
        apreBlock = null,
        relativeToCanonicalExerciseId = null,
        relationshipType = null,
        relationshipNotes = null,
        sets = sets.map { it.resetForCatalogReplacement(defaultLoadMode, stripApre = hadApreBlock) },
        warmupSets = emptyList(),
        reference1RM = null,
        referenceTrainingMax = null,
        targetSessionGoal = null,
        isStarTarget = false,
        setupDetails = setup,
        variantName = variantName ?: info.variantName,
        variantGroupId = variantGroupId ?: info.variantGroupId,
        variantGroupName = variantGroupName ?: info.variantGroupName,
        selectedAspects = selectedAspects,
        effectiveMuscles = effectiveMuscles,
        prFor1RM = null,
        consolidatedWeight = null,
        brandEquivalencies = emptyList(),
        goal1RM = null,
        calculated1RM = null,
        selectedMovementPattern = info.movementPattern,
        selectedExecutionOption = info.executionOptions?.firstOrNull(),
        setupCues = info.setupCues.orEmpty(),
        executionCues = info.executionCues.orEmpty(),
        catalogRevision = info.catalogRevision,
        catalogDefinitionId = info.catalogDefinitionId,
        catalogConfigurationId = info.catalogConfigurationId,
        performanceProfileId = info.performanceProfileId,
        contextProfilesV3 = emptyList(),
        defaultContextProfileIdV3 = null,
    ).normalizedIdentityFields()
}

private fun defaultReplacementLoadMode(info: ExerciseMuscleInfo): LoadModeV2 {
    val equipment = info.equipment
        ?.let(::normalizeExerciseIdentityToken)
        .orEmpty()
    val name = normalizeExerciseIdentityToken(info.name)
    return when {
        equipment.contains("asist") || name.contains("asist") ||
            equipment.contains("assisted") || name.contains("assisted") -> LoadModeV2.ASSISTED
        equipment.contains("peso corporal") ||
            equipment.contains("bodyweight") ||
            equipment.contains("calistenia") -> LoadModeV2.BODYWEIGHT
        else -> LoadModeV2.LOAD
    }
}

private fun ExerciseSet.resetForCatalogReplacement(
    defaultLoadMode: LoadModeV2,
    stripApre: Boolean = false,
): ExerciseSet {
    val isTimeExercise = targetDuration != null && targetReps == null && !(stripApre && purpose.isAmrap)
    val newUnitMode = if (isTimeExercise) UnitModeV2.TIME else UnitModeV2.REPS
    val resolvedReps = if (stripApre && purpose.isAmrap) {
        targetReps ?: amrapMinimumReps ?: 10
    } else {
        targetReps ?: 10
    }
    return copy(
        weight = null,
        targetPercentageRM = null,
        intensityMode = null,
        purpose = if (stripApre) SetPurpose.NONE else purpose,
        amrapMinimumReps = if (stripApre) null else amrapMinimumReps,
        calibrationScope = if (stripApre) null else calibrationScope,
        completedReps = null,
        completedDuration = null,
        completedRPE = null,
        completedRIR = null,
        machineBrand = null,
        technicalWeight = null,
        consolidatedWeight = null,
        attemptResult = null,
        judgingLights = emptyList(),
        technicalQuality = null,
        discomfortIds = emptyList(),
        refereeNotes = null,
        loadModeV2 = defaultLoadMode,
        unitModeV2 = newUnitMode,
        targetReps = if (newUnitMode == UnitModeV2.REPS) resolvedReps else null,
        targetDuration = if (newUnitMode == UnitModeV2.TIME) targetDuration else null,
        plannedTargetV2 = null,
        tagId = null,
        setupId = null,
        contextKeyV2 = null,
        contextProfileIdV3 = null,
        defaultTagIdV3 = null,
        defaultSetupProfileIdV3 = null,
        leftTarget = leftTarget?.copy(weight = null),
        rightTarget = rightTarget?.copy(weight = null),
        dropSets = emptyList(),
        restPauses = emptyList(),
        plannedIntensityTechniques = emptyList(),
        manualLoadRequiredSides = emptySet(),
    )
}

fun ExerciseRelationshipType.displayLabel(): String = when (this) {
    ExerciseRelationshipType.VARIATION -> "Variacion"
    ExerciseRelationshipType.ASSISTANCE -> "Asistencia"
    ExerciseRelationshipType.OVERLOAD -> "Sobrecarga"
    ExerciseRelationshipType.TECHNIQUE -> "Tecnica"
}
