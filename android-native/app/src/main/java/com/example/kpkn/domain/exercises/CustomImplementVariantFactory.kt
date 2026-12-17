package com.example.kpkn.domain.exercises

import com.example.kpkn.data.models.CustomExerciseReference
import com.example.kpkn.data.models.ExerciseCover
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.domain.exercises.catalogv2.ExerciseConfigurationV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseDefinitionV2
import java.text.Normalizer
import java.util.Locale

/**
 * Pure factory and validation helpers for user-defined custom implement variants
 * anchored to an approved v2 catalog definition.
 */
object CustomImplementVariantFactory {
    const val CUSTOM_IMPLEMENT_ID_PREFIX = "custom:impl:"

    fun normalizeLabel(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ")

    fun comparableToken(raw: String): String {
        val normalized = Normalizer.normalize(normalizeLabel(raw).lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return normalized.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    fun slugify(raw: String): String {
        val token = comparableToken(raw)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        return token.ifBlank { "implemento" }
    }

    fun isDuplicateImplementLabel(
        existingCustomVariants: List<ExerciseMuscleInfo>,
        standardImplementLabels: List<String>,
        candidateLabel: String,
    ): Boolean {
        val candidate = comparableToken(candidateLabel)
        if (candidate.isBlank()) return false
        if (standardImplementLabels.any { comparableToken(it) == candidate }) return true
        return existingCustomVariants.any { variant ->
            val label = variant.customImplementLabel ?: variant.equipment.orEmpty()
            comparableToken(label) == candidate
        }
    }

    fun buildCustomImplementVariant(
        definition: ExerciseDefinitionV2,
        baseConfiguration: ExerciseConfigurationV2,
        baseLegacyInfo: ExerciseMuscleInfo,
        implementLabel: String,
        secondaryAxisLabels: List<String> = emptyList(),
        catalogRevision: String,
        existingIds: Set<String> = emptySet(),
    ): ExerciseMuscleInfo? {
        val cleanLabel = normalizeLabel(implementLabel)
        if (cleanLabel.isBlank()) return null

        val baseSlug = "${CUSTOM_IMPLEMENT_ID_PREFIX}${definition.id}:${slugify(cleanLabel)}"
        val existingLower = existingIds.mapTo(mutableSetOf()) { it.lowercase(Locale.ROOT) }
        var candidateId = baseSlug
        var suffix = 2
        while (candidateId.lowercase(Locale.ROOT) in existingLower) {
            candidateId = "$baseSlug-$suffix"
            suffix++
        }

        val chips = (listOf(cleanLabel) + secondaryAxisLabels.map(::normalizeLabel))
            .filter { it.isNotBlank() }
            .distinctBy(::comparableToken)

        return baseLegacyInfo.copy(
            id = candidateId,
            name = definition.canonicalName.trim(),
            equipment = cleanLabel,
            isCustom = true,
            catalogRevision = null,
            catalogDefinitionId = null,
            catalogConfigurationId = null,
            performanceProfileId = null,
            catalogReviewStatus = null,
            catalogRichMetadataJson = null,
            catalogVariantChips = chips,
            customImplementLabel = cleanLabel,
            creationReference = CustomExerciseReference(
                definitionId = definition.id,
                configurationId = baseConfiguration.id,
                catalogRevision = catalogRevision,
                confirmed = true,
            ),
            cover = ExerciseCover.catalogReference(
                definitionId = definition.id,
                configurationId = baseConfiguration.id,
                catalogRevision = catalogRevision,
            ),
        )
    }

    fun collectReusableCustomImplements(customExercises: List<ExerciseMuscleInfo>): List<String> {
        val standardLower = SmartExerciseCreator.IMPLEMENTO_IDS
            .map { comparableToken(SmartExerciseCreator.implementoLabel(it)) }
            .toSet()
        val seen = mutableSetOf<String>()
        val result = mutableListOf<String>()
        customExercises.forEach { info ->
            val candidate = info.customImplementLabel
                ?: info.equipment?.takeIf { comparableToken(it) !in standardLower }
                ?: return@forEach
            val clean = normalizeLabel(candidate)
            val token = comparableToken(clean)
            if (clean.isNotBlank() && seen.add(token)) {
                result += clean
            }
        }
        return result.sortedBy { it.lowercase(Locale.ROOT) }
    }
}
