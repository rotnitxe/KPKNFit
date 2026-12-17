package com.example.kpkn.domain.exercises

import com.example.kpkn.data.exercises.catalogv2.catalogV2SelectionIssues
import com.example.kpkn.data.exercises.catalogv2.toLegacyInfo
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.InvolvedMuscle
import com.example.kpkn.data.models.MuscleRole
import com.example.kpkn.data.models.Session
import com.example.kpkn.domain.exercises.catalogv2.CatalogConfidenceV2
import com.example.kpkn.domain.exercises.catalogv2.CatalogEvidenceV2
import com.example.kpkn.domain.exercises.catalogv2.CatalogReviewStatusV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseBodyRegionV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseConfigurationV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseDefinitionKindV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseDefinitionV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseKineticChainV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseLateralityV2
import com.example.kpkn.domain.exercises.catalogv2.ResolvedExerciseProfileV2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomImplementVariantFactoryTest {

    private fun sampleDefinition(): ExerciseDefinitionV2 {
        val evidence = CatalogEvidenceV2(CatalogReviewStatusV2.APPROVED, CatalogConfidenceV2.HIGH, emptyList())
        val cfg = ExerciseConfigurationV2(
            id = "bench_press__barbell",
            selectedOptions = mapOf("implement" to "barbell"),
            displaySummary = "Barra",
            profile = ResolvedExerciseProfileV2(
                movementPatternId = "horizontal_push",
                bodyRegion = ExerciseBodyRegionV2.UPPER,
                kineticChain = ExerciseKineticChainV2.ANTERIOR,
                laterality = ExerciseLateralityV2.BILATERAL,
                equipmentId = "barbell",
                loadMode = "LOAD",
                primaryMuscles = listOf("pectoralis"),
                secondaryMuscles = listOf("triceps"),
                technicalDifficulty = 2.0,
                resistanceProfile = "ascending",
                setupCues = listOf("Retrae escápulas"),
                executionCues = listOf("Empuja estable"),
                performanceProfileId = "perf_bench",
            ),
            evidence = evidence,
        )
        return ExerciseDefinitionV2(
            id = "bench_press",
            familyId = "bench",
            kind = ExerciseDefinitionKindV2.PARENT,
            canonicalName = "Press banca",
            description = "Empuje horizontal",
            optionAxes = listOf("implement"),
            configurations = listOf(cfg),
            defaultConfigurationId = cfg.id,
            evidence = evidence,
        )
    }

    @Test
    fun buildsValidCustomImplementVariantPassingCatalogGateAndDisplayName() {
        val def = sampleDefinition()
        val cfg = def.configurations.single()
        val baseInfo = def.toLegacyInfo(
            familyId = def.familyId,
            catalogRevision = "2026.1",
            configuration = cfg,
        ).copy(involvedMuscles = listOf(InvolvedMuscle("Pectorales", MuscleRole.PRIMARY)))

        val variant = CustomImplementVariantFactory.buildCustomImplementVariant(
            definition = def,
            baseConfiguration = cfg,
            baseLegacyInfo = baseInfo,
            implementLabel = "  Barra   Safety ",
            catalogRevision = "2026.1",
        )
        assertNotNull(variant)
        variant!!
        assertTrue(variant.id.startsWith("custom:impl:bench_press:barra-safety"))
        assertTrue(variant.isCustom)
        assertNull(variant.catalogConfigurationId)
        assertNull(variant.catalogDefinitionId)
        assertEquals("Barra Safety", variant.customImplementLabel)
        assertEquals("Barra Safety", variant.equipment)
        assertEquals("bench_press", variant.creationReference?.definitionId)
        assertEquals(listOf("Barra Safety"), variant.catalogVariantChips)

        val exercise = Exercise(
            id = "ex-1",
            name = variant.name,
            exerciseDbId = variant.id,
            exerciseId = variant.id,
            canonicalExerciseId = variant.id,
        )
        val display = exerciseDisplayParts(exercise, variant)
        assertEquals("Press banca · Barra Safety", display.text)

        val session = Session(id = "s-1", name = "Pecho", exercises = listOf(exercise))
        assertTrue(session.catalogV2SelectionIssues().isEmpty())
    }

    @Test
    fun disambiguatesDuplicateSlugsAndDetectsDuplicateLabels() {
        val def = sampleDefinition()
        val cfg = def.configurations.single()
        val baseInfo = def.toLegacyInfo(
            familyId = def.familyId,
            catalogRevision = "2026.1",
            configuration = cfg,
        )

        val v1 = CustomImplementVariantFactory.buildCustomImplementVariant(
            definition = def,
            baseConfiguration = cfg,
            baseLegacyInfo = baseInfo,
            implementLabel = "Barra Safety",
            catalogRevision = "2026.1",
            existingIds = emptySet(),
        )!!
        val v2 = CustomImplementVariantFactory.buildCustomImplementVariant(
            definition = def,
            baseConfiguration = cfg,
            baseLegacyInfo = baseInfo,
            implementLabel = "Barra Safety!",
            catalogRevision = "2026.1",
            existingIds = setOf(v1.id),
        )!!
        assertEquals("${v1.id}-2", v2.id)

        assertTrue(
            CustomImplementVariantFactory.isDuplicateImplementLabel(
                existingCustomVariants = listOf(v1),
                standardImplementLabels = listOf("Barra", "Mancuernas"),
                candidateLabel = "  barra safety ",
            ),
        )
        assertTrue(
            CustomImplementVariantFactory.isDuplicateImplementLabel(
                existingCustomVariants = listOf(v1),
                standardImplementLabels = listOf("Barra", "Mancuernas"),
                candidateLabel = "Mancuernas",
            ),
        )
        assertFalse(
            CustomImplementVariantFactory.isDuplicateImplementLabel(
                existingCustomVariants = listOf(v1),
                standardImplementLabels = listOf("Barra", "Mancuernas"),
                candidateLabel = "Landmine",
            ),
        )
    }
}
