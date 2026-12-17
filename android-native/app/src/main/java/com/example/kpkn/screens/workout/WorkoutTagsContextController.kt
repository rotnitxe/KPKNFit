package com.example.kpkn.screens.workout

import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.ExerciseSetupDetails
import com.example.kpkn.data.models.OngoingWorkoutState
import com.example.kpkn.data.models.SubTagCategory
import com.example.kpkn.data.models.WorkoutContextProfile
import com.example.kpkn.data.models.WorkoutSubTag
import com.example.kpkn.data.models.WorkoutTag
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.domain.workout.WorkoutTagResolver
import java.time.Instant
import java.util.UUID

data class TagSetupInput(
    val machineBrand: String? = null,
    val baseLoadKg: Double? = null,
    val setupNotes: String? = null,
) {
    val hasContent: Boolean
        get() = !machineBrand.isNullOrBlank() || baseLoadKg != null || !setupNotes.isNullOrBlank()
}

sealed class CreateTagResult {
    data class Created(val tag: WorkoutTag, val untaggedSessionCount: Int = 0) : CreateTagResult()
    data class Duplicate(val existingName: String) : CreateTagResult()
    data object InvalidName : CreateTagResult()
}

sealed class RenameTagResult {
    data object Success : RenameTagResult()
    data class Duplicate(val existingName: String) : RenameTagResult()
    data object InvalidName : RenameTagResult()
    data object NotFound : RenameTagResult()
}

/**
 * Tag CRUD, active tags, and context-profile hydrate/upsert/migrate/sync.
 */
class WorkoutTagsContextController(
    private val repository: ProgramRepository,
    private val getState: () -> WorkoutUiState,
    private val updateState: ((WorkoutUiState) -> WorkoutUiState) -> Unit,
    private val persistOngoingState: () -> Unit,
    private val ports: Ports,
) {
    interface Ports {
        fun visibleExercises(state: WorkoutUiState): List<Exercise>
        fun canonicalExerciseKey(exercise: Exercise): String
        fun refreshLoadSuggestions()
        fun refreshLoadSuggestions(onlyExerciseId: String?) {
            refreshLoadSuggestions()
        }
        fun clearDraftsForExercise(exerciseId: String)
        fun switchDraftTagContext(exerciseId: String, fromTagId: String?, toTagId: String?) {
            clearDraftsForExercise(exerciseId)
        }
        fun untaggedSessionCount(exercise: Exercise, tags: List<WorkoutTag>): Int
    }

    fun defaultContextProfileForExercise(exercise: Exercise): WorkoutContextProfile {
        val exerciseKey = ports.canonicalExerciseKey(exercise)
        return WorkoutContextProfile(
            id = "$exerciseKey|default",
            exerciseKey = exerciseKey,
            tagId = exercise.sets.firstNotNullOfOrNull { it.defaultTagIdV3 ?: it.tagId } ?: exercise.variantName,
            setupProfileId = exercise.sets.firstNotNullOfOrNull { it.defaultSetupProfileIdV3 ?: it.setupId },
            setupLabel = exercise.setupDetails?.seatPosition ?: exercise.setupDetails?.pinPosition,
            machineBrand = exercise.sets.firstNotNullOfOrNull { it.machineBrand },
            setupDetails = exercise.setupDetails,
            createdAtIso = Instant.now().toString(),
            lastUsedAtIso = Instant.now().toString(),
            usageCount = 1,
        )
    }

    fun hydrateContextProfiles(
        exercises: List<Exercise>,
        resumedState: OngoingWorkoutState?,
    ): Pair<Map<String, WorkoutContextProfile>, Map<String, String>> {
        val mergedProfiles = repository.contextProfiles.value.toMutableMap()
        val activeProfiles = resumedState?.activeContextProfileByExerciseId?.toMutableMap() ?: mutableMapOf()

        exercises.forEach { exercise ->
            val exerciseKey = ports.canonicalExerciseKey(exercise)
            val candidates = buildList {
                addAll(exercise.contextProfilesV3)
                addAll(repository.getContextProfilesForExercise(exerciseKey))
                resumedState?.contextProfilesV3?.values
                    ?.filter { it.exerciseKey == exerciseKey }
                    ?.let { addAll(it) }
            }
                .distinctBy { it.id }
                .ifEmpty { listOf(defaultContextProfileForExercise(exercise)) }

            candidates.forEach { profile ->
                mergedProfiles[profile.id] = profile
                repository.upsertContextProfile(profile)
            }

            val preferredId = resumedState?.activeContextProfileByExerciseId?.get(exercise.id)
                ?: exercise.defaultContextProfileIdV3
                ?: candidates.firstOrNull()?.id
            val resolvedId = candidates.firstOrNull { it.id == preferredId }?.id ?: candidates.first().id
            activeProfiles[exercise.id] = resolvedId
        }

        return mergedProfiles to activeProfiles
    }

    fun profilesForExercise(exercise: Exercise): List<WorkoutContextProfile> {
        val key = ports.canonicalExerciseKey(exercise)
        return getState().contextProfilesV3.values
            .filter { it.exerciseKey == key }
            .sortedByDescending { it.lastUsedAtIso.orEmpty() }
    }

    fun activeContextProfile(exerciseId: String): WorkoutContextProfile? {
        val profileId = getState().activeContextProfileByExerciseId[exerciseId] ?: return null
        return getState().contextProfilesV3[profileId]
    }

    fun setActiveContextProfile(exerciseId: String, profileId: String) {
        val profile = getState().contextProfilesV3[profileId] ?: return
        updateState {
            val existingTags = tagsForExercise(exerciseId)
            val match = profile.tagId?.let { tagId ->
                WorkoutTagResolver.resolveTag(tagId, existingTags)
            }
            val tagIds = match?.let { listOf(it.id) }.orEmpty()
            val tagName = match?.name ?: profile.legacyTagName()
            it.copy(
                activeContextProfileByExerciseId = it.activeContextProfileByExerciseId + (exerciseId to profileId),
                exerciseTags = if (tagName != null) it.exerciseTags + (exerciseId to tagName) else it.exerciseTags,
                activeTagsByExercise = if (tagIds.isNotEmpty()) it.activeTagsByExercise + (exerciseId to tagIds) else it.activeTagsByExercise,
            )
        }
        persistOngoingState()
    }

    fun upsertContextProfile(
        exercise: Exercise,
        profile: WorkoutContextProfile,
        makeActive: Boolean = true,
    ) {
        val updated = profile.copy(
            exerciseKey = ports.canonicalExerciseKey(exercise),
            lastUsedAtIso = Instant.now().toString(),
            usageCount = profile.usageCount + 1,
        )
        repository.upsertContextProfile(updated)
        updateState {
            val existingTags = tagsForExercise(exercise.id)
            val match = updated.tagId?.let { tagId ->
                WorkoutTagResolver.resolveTag(tagId, existingTags)
            }
            val tagIds = if (makeActive) match?.let { listOf(it.id) }.orEmpty() else emptyList()
            val tagName = match?.name ?: updated.legacyTagName()
            it.copy(
                contextProfilesV3 = it.contextProfilesV3 + (updated.id to updated),
                activeContextProfileByExerciseId = if (makeActive) {
                    it.activeContextProfileByExerciseId + (exercise.id to updated.id)
                } else {
                    it.activeContextProfileByExerciseId
                },
                exerciseTags = if (makeActive && tagName != null) {
                    it.exerciseTags + (exercise.id to tagName)
                } else {
                    it.exerciseTags
                },
                activeTagsByExercise = if (tagIds.isNotEmpty()) {
                    it.activeTagsByExercise + (exercise.id to tagIds)
                } else {
                    it.activeTagsByExercise
                },
            )
        }
        persistOngoingState()
    }

    fun createTag(
        exerciseId: String,
        name: String,
        setup: TagSetupInput? = null,
        isDefault: Boolean = false,
        ownsUntaggedHistory: Boolean = false,
    ): CreateTagResult {
        val state = getState()
        val exercise = ports.visibleExercises(state).firstOrNull { it.id == exerciseId }
            ?: return CreateTagResult.InvalidName
        val exKey = ports.canonicalExerciseKey(exercise)
        val normalizedName = name.trim()
            .ifBlank { setup?.machineBrand?.trim().orEmpty() }
            .replace(Regex("\\s+"), " ")
        if (normalizedName.isBlank()) return CreateTagResult.InvalidName
        val existingForEx = mergedTagsForExercise(exerciseId, exKey)
        val candidateBrand = setup?.machineBrand
        val duplicate = existingForEx.firstOrNull { existing ->
            val existingBrand = brandForTag(existing, exerciseId, exKey)
            WorkoutTagResolver.identityMatches(existing.name, existingBrand, normalizedName, candidateBrand)
        }
        if (duplicate != null) return CreateTagResult.Duplicate(duplicate.name)
        val hadOnlyDefaultOrEmpty = existingForEx.isEmpty() || existingForEx.all { it.isDefault }
        val now = Instant.now().toString()
        val tag = WorkoutTagResolver.withNormalized(
            WorkoutTag(
                id = UUID.randomUUID().toString(),
                name = normalizedName,
                exerciseKey = exKey,
                createdAtIso = now,
                lastUsedAtIso = now,
                usageCount = 0,
                ownsUntaggedHistory = ownsUntaggedHistory,
                isDefault = isDefault || WorkoutTagResolver.isDefaultName(normalizedName),
            ),
        )
        persistTag(tag)
        replaceTags(exKey) { current -> current + tag }
        if (setup != null && (setup.machineBrand != null || setup.baseLoadKg != null || setup.setupNotes != null)) {
            upsertTagSetup(exerciseId, tag.id, setup, makeActive = false)
        }
        selectMainTag(exerciseId, tag.id)
        val untagged = if (hadOnlyDefaultOrEmpty && !ownsUntaggedHistory) {
            ports.untaggedSessionCount(exercise, listOf(tag))
        } else {
            0
        }
        return CreateTagResult.Created(tag, untagged)
    }

    fun profileForTag(exerciseId: String, tagId: String): WorkoutContextProfile? {
        val exercise = ports.visibleExercises(getState()).firstOrNull { it.id == exerciseId } ?: return null
        val exKey = ports.canonicalExerciseKey(exercise)
        val profiles = getState().contextProfilesV3.values.filter { it.exerciseKey == exKey }
        profiles.firstOrNull { it.tagId == tagId }?.let { return it }
        val allTags = tagsForExercise(exerciseId)
        val tag = allTags.firstOrNull { it.id == tagId } ?: return null
        val sameNameCount = allTags.count { WorkoutTagResolver.namesMatch(it.name, tag.name) }
        if (sameNameCount > 1) return null
        return profiles.firstOrNull { it.tagId == tag.name }
    }

    private fun brandForTag(tag: WorkoutTag, exerciseId: String, exKey: String): String? {
        val profiles = getState().contextProfilesV3.values.filter { it.exerciseKey == exKey }
        val exactProfile = profiles.firstOrNull { it.tagId == tag.id }
        if (exactProfile != null) return exactProfile.machineBrand
        val allTags = mergedTagsForExercise(exerciseId, exKey)
        val sameNameCount = allTags.count { WorkoutTagResolver.namesMatch(it.name, tag.name) }
        val fallbackProfile = if (sameNameCount <= 1) profiles.firstOrNull { it.tagId == tag.name } else null
        return fallbackProfile?.machineBrand
            ?: tag.subTags.firstOrNull { it.category == SubTagCategory.MARCA }?.name
    }

    fun upsertTagSetup(
        exerciseId: String,
        tagId: String,
        setup: TagSetupInput,
        makeActive: Boolean = true,
    ) {
        val state = getState()
        val exercise = ports.visibleExercises(state).firstOrNull { it.id == exerciseId } ?: return
        val exKey = ports.canonicalExerciseKey(exercise)
        val tag = tagsForExercise(exerciseId).firstOrNull { it.id == tagId } ?: return
        val existing = profileForTag(exerciseId, tagId)
        val brand = setup.machineBrand?.trim()?.takeIf { it.isNotBlank() }
        val notes = setup.setupNotes?.trim()?.takeIf { it.isNotBlank() }
        val baseLoad = setup.baseLoadKg?.takeIf { it > 0 }
        val profile = (existing ?: WorkoutContextProfile(
            id = "$exKey|tag|$tagId",
            exerciseKey = exKey,
            tagId = tagId,
            createdAtIso = Instant.now().toString(),
        )).copy(
            tagId = tagId,
            setupLabel = tag.name,
            machineBrand = brand,
            baseLoadKg = baseLoad,
            barWeightKg = baseLoad,
            setupDetails = ExerciseSetupDetails(
                seatPosition = existing?.setupDetails?.seatPosition,
                pinPosition = existing?.setupDetails?.pinPosition,
                equipmentNotes = notes,
                barWeightKg = baseLoad,
                baseLoadKg = baseLoad,
            ),
            notes = notes,
        )
        upsertContextProfile(exercise, profile, makeActive = makeActive)
    }

    fun deleteTag(exerciseId: String, tagId: String) {
        val state = getState()
        val exercise = ports.visibleExercises(state).firstOrNull { it.id == exerciseId } ?: return
        val exKey = ports.canonicalExerciseKey(exercise)
        val tagName = state.userCreatedTags[exKey].orEmpty().firstOrNull { it.id == tagId }?.name
            ?: repository.getWorkoutTagsForExercise(exKey).firstOrNull { it.id == tagId }?.name
        val existingForEx = mergedTagsForExercise(exerciseId, exKey).filter { it.id != tagId }
        val profileId = profileForTag(exerciseId, tagId)?.id
        val deletedProfileIds = setOfNotNull(profileId, "$exKey|tag|$tagId")
        repository.deleteContextProfile(profileId ?: "$exKey|tag|$tagId")
        if (profileId != null && profileId != "$exKey|tag|$tagId") {
            repository.deleteContextProfile("$exKey|tag|$tagId")
        }
        repository.deleteWorkoutTag(tagId)
        val deletedTagSuffix = "#tag#$tagId"
        updateState {
            it.copy(
                userCreatedTags = it.userCreatedTags + (exKey to existingForEx),
                contextProfilesV3 = it.contextProfilesV3 - listOfNotNull(profileId, "$exKey|tag|$tagId"),
                activeContextProfileByExerciseId = it.activeContextProfileByExerciseId
                    .filterValues { activeProfileId -> activeProfileId !in deletedProfileIds },
                activeTagsByExercise = it.activeTagsByExercise.mapValues { (exId, tagIds) ->
                    if (exId == exerciseId) tagIds.filter { id -> id != tagId } else tagIds
                },
                exerciseTags = if (tagName != null && it.exerciseTags[exerciseId] == tagName) {
                    it.exerciseTags - exerciseId
                } else {
                    it.exerciseTags
                },
                manualLoadOverrides = it.manualLoadOverrides.filterKeys { key ->
                    !(key.startsWith("${exerciseId}_") && key.endsWith(deletedTagSuffix))
                },
                setDrafts = it.setDrafts.filterKeys { key ->
                    !(key.startsWith("${exerciseId}_") && key.endsWith(deletedTagSuffix))
                },
            )
        }
        persistOngoingState()
        val remaining = existingForEx.maxByOrNull { it.lastUsedAtIso }
        if (remaining != null) {
            selectMainTag(exerciseId, remaining.id)
        } else {
            ports.clearDraftsForExercise(exerciseId)
            ports.refreshLoadSuggestions()
        }
    }

    fun renameTag(
        exerciseId: String,
        tagId: String,
        newName: String,
        machineBrand: String? = null,
    ): RenameTagResult {
        val state = getState()
        val exercise = ports.visibleExercises(state).firstOrNull { it.id == exerciseId }
            ?: return RenameTagResult.NotFound
        val exKey = ports.canonicalExerciseKey(exercise)
        val trimmedName = newName.trim().replace(Regex("\\s+"), " ")
        if (trimmedName.isBlank()) return RenameTagResult.InvalidName
        val oldTag = mergedTagsForExercise(exerciseId, exKey).firstOrNull { it.id == tagId }
            ?: return RenameTagResult.NotFound
        val existingProfile = profileForTag(exerciseId, tagId)
        val targetBrand = machineBrand ?: existingProfile?.machineBrand
            ?: oldTag.subTags.firstOrNull { it.category == SubTagCategory.MARCA }?.name
        val duplicate = mergedTagsForExercise(exerciseId, exKey).firstOrNull { existing ->
            existing.id != tagId && WorkoutTagResolver.identityMatches(
                existing.name,
                brandForTag(existing, exerciseId, exKey),
                trimmedName,
                targetBrand,
            )
        }
        if (duplicate != null) return RenameTagResult.Duplicate(duplicate.name)
        val oldName = oldTag.name
        val updated = WorkoutTagResolver.withNormalized(
            oldTag.copy(
                name = trimmedName,
                isDefault = oldTag.isDefault || WorkoutTagResolver.isDefaultName(trimmedName),
            ),
        )
        persistTag(updated)
        replaceTags(exKey) { current -> current.map { tag -> if (tag.id == tagId) updated else tag } }
        updateState {
            it.copy(
                exerciseTags = if (oldName == it.exerciseTags[exerciseId]) {
                    it.exerciseTags + (exerciseId to trimmedName)
                } else {
                    it.exerciseTags
                },
            )
        }
        upsertTagSetup(
            exerciseId = exerciseId,
            tagId = tagId,
            setup = TagSetupInput(
                machineBrand = targetBrand,
                baseLoadKg = existingProfile?.baseLoadKg ?: existingProfile?.setupDetails?.baseLoadKg,
                setupNotes = existingProfile?.notes ?: existingProfile?.setupDetails?.equipmentNotes,
            ),
            makeActive = false,
        )
        persistOngoingState()
        return RenameTagResult.Success
    }

    fun resetTagHistory(exerciseId: String, tagId: String) {
        val exercise = ports.visibleExercises(getState()).firstOrNull { it.id == exerciseId } ?: return
        val exKey = ports.canonicalExerciseKey(exercise)
        val existing = mergedTagsForExercise(exerciseId, exKey).firstOrNull { it.id == tagId } ?: return
        val updated = existing.copy(historyResetAtIso = Instant.now().toString())
        persistTag(updated)
        replaceTags(exKey) { current -> current.map { tag -> if (tag.id == tagId) updated else tag } }
        persistOngoingState()
        ports.clearDraftsForExercise(exerciseId)
        ports.refreshLoadSuggestions()
    }

    fun adoptUntaggedHistory(exerciseId: String, tagId: String) {
        val exercise = ports.visibleExercises(getState()).firstOrNull { it.id == exerciseId } ?: return
        val exKey = ports.canonicalExerciseKey(exercise)
        replaceTags(exKey) { current ->
            current.map { tag ->
                val next = tag.copy(ownsUntaggedHistory = tag.id == tagId)
                persistTag(next)
                next
            }
        }
        persistOngoingState()
        ports.refreshLoadSuggestions()
    }

    fun rejectUntaggedAdoption(exerciseId: String, newTagId: String) {
        ensureDefaultTag(exerciseId, ownsUntaggedHistory = true)
        val exercise = ports.visibleExercises(getState()).firstOrNull { it.id == exerciseId } ?: return
        val exKey = ports.canonicalExerciseKey(exercise)
        replaceTags(exKey) { current ->
            current.map { tag ->
                val next = when {
                    tag.id == newTagId -> tag.copy(ownsUntaggedHistory = false)
                    tag.isDefault || WorkoutTagResolver.isDefaultName(tag.name) ->
                        tag.copy(ownsUntaggedHistory = true)
                    else -> tag.copy(ownsUntaggedHistory = false)
                }
                persistTag(next)
                next
            }
        }
        persistOngoingState()
        selectMainTag(exerciseId, newTagId)
    }

    fun ensureDefaultTag(exerciseId: String, ownsUntaggedHistory: Boolean): WorkoutTag {
        val existing = tagsForExercise(exerciseId).firstOrNull {
            it.isDefault || WorkoutTagResolver.isDefaultName(it.name)
        }
        if (existing != null) {
            if (ownsUntaggedHistory && !existing.ownsUntaggedHistory) {
                val exercise = ports.visibleExercises(getState()).firstOrNull { it.id == exerciseId }
                    ?: return existing
                val updated = existing.copy(ownsUntaggedHistory = true)
                persistTag(updated)
                replaceTags(ports.canonicalExerciseKey(exercise)) { current ->
                    current.map { tag -> if (tag.id == existing.id) updated else tag }
                }
                persistOngoingState()
                return updated
            }
            return existing
        }
        return when (
            val created = createTag(
                exerciseId = exerciseId,
                name = WorkoutTagResolver.DEFAULT_TAG_NAME,
                isDefault = true,
                ownsUntaggedHistory = ownsUntaggedHistory,
            )
        ) {
            is CreateTagResult.Created -> created.tag
            is CreateTagResult.Duplicate -> tagsForExercise(exerciseId).first { WorkoutTagResolver.isDefaultName(it.name) }
            CreateTagResult.InvalidName -> WorkoutTag()
        }
    }

    fun toggleMainTagActive(exerciseId: String, tagId: String) {
        val currentTags = getState().activeTagsByExercise[exerciseId].orEmpty()
        if (tagId in currentTags && currentTags.size == 1) {
            selectMainTag(exerciseId, tagId)
            return
        }
        if (tagId in currentTags) {
            val remaining = currentTags - tagId
            val remainingTag = tagsForExercise(exerciseId).firstOrNull { it.id in remaining }
            if (remainingTag != null) {
                selectMainTag(exerciseId, remainingTag.id)
            } else {
                selectMainTag(exerciseId, tagId)
            }
        } else {
            selectMainTag(exerciseId, tagId)
        }
    }

    fun selectMainTag(exerciseId: String, tagId: String) {
        val tag = tagsForExercise(exerciseId).firstOrNull { it.id == tagId } ?: return
        val stateBefore = getState()
        val exercise = ports.visibleExercises(stateBefore).firstOrNull { it.id == exerciseId }
        val previousTagId = stateBefore.activeTagsByExercise[exerciseId]?.firstOrNull()
            ?: exercise?.workoutTagId
        val now = Instant.now().toString()
        val bumped = tag.copy(lastUsedAtIso = now, usageCount = tag.usageCount + 1)
        if (exercise != null) {
            persistTag(bumped)
            replaceTags(ports.canonicalExerciseKey(exercise)) { current ->
                current.map { item -> if (item.id == tagId) bumped else item }
            }
        }
        updateState { state ->
            state.copy(
                activeTagsByExercise = state.activeTagsByExercise + (exerciseId to listOf(tagId)),
                exerciseTags = state.exerciseTags + (exerciseId to tag.name),
            )
        }
        if (profileForTag(exerciseId, tagId) != null) {
            setActiveContextProfile(exerciseId, profileForTag(exerciseId, tagId)!!.id)
        } else {
            upsertTagSetup(exerciseId, tagId, TagSetupInput(), makeActive = true)
        }
        if (previousTagId != tagId) {
            ports.switchDraftTagContext(exerciseId, previousTagId, tagId)
        }
        ports.refreshLoadSuggestions(onlyExerciseId = exerciseId)
        persistOngoingState()
    }

    fun addSubTag(exerciseId: String, tagId: String, name: String, category: SubTagCategory) {
        val state = getState()
        val exercise = ports.visibleExercises(state).firstOrNull { it.id == exerciseId } ?: return
        val exKey = ports.canonicalExerciseKey(exercise)
        val subTag = WorkoutSubTag(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            category = category,
        )
        replaceTags(exKey) { existingForEx ->
            existingForEx.map { tag ->
                if (tag.id == tagId) {
                    val updated = tag.copy(subTags = tag.subTags + subTag)
                    persistTag(updated)
                    updated
                } else {
                    tag
                }
            }
        }
        persistOngoingState()
    }

    fun removeSubTag(exerciseId: String, tagId: String, subTagId: String) {
        val state = getState()
        val exercise = ports.visibleExercises(state).firstOrNull { it.id == exerciseId } ?: return
        val exKey = ports.canonicalExerciseKey(exercise)
        replaceTags(exKey) { existingForEx ->
            existingForEx.map { tag ->
                if (tag.id == tagId) {
                    val updated = tag.copy(subTags = tag.subTags.filter { it.id != subTagId })
                    persistTag(updated)
                    updated
                } else {
                    tag
                }
            }
        }
        updateState {
            it.copy(
                activeSubTagsByExercise = it.activeSubTagsByExercise.mapValues { (exId, subIds) ->
                    if (exId == exerciseId) subIds.filter { id -> id != subTagId } else subIds
                },
                activeSubTagsBySetKey = it.activeSubTagsBySetKey.mapValues { (key, subIds) ->
                    if (key.startsWith("${exerciseId}_")) subIds.filter { id -> id != subTagId } else subIds
                },
            )
        }
        persistOngoingState()
    }

    fun toggleSubTagForSet(setKey: String, subTagId: String) {
        updateState { state ->
            val currentSubIds = state.activeSubTagsBySetKey[setKey].orEmpty()
            val updatedSubIds = if (subTagId in currentSubIds) {
                currentSubIds - subTagId
            } else {
                currentSubIds + subTagId
            }
            state.copy(
                activeSubTagsBySetKey = state.activeSubTagsBySetKey + (setKey to updatedSubIds),
            )
        }
        persistOngoingState()
    }

    fun toggleSubTagActive(exerciseId: String, subTagId: String) {
        updateState { state ->
            val currentSubIds = state.activeSubTagsByExercise[exerciseId].orEmpty()
            val updatedSubIds = if (subTagId in currentSubIds) {
                currentSubIds - subTagId
            } else {
                currentSubIds + subTagId
            }
            state.copy(
                activeSubTagsByExercise = state.activeSubTagsByExercise + (exerciseId to updatedSubIds),
            )
        }
        persistOngoingState()
    }

    fun clearAllTags(exerciseId: String) {
        updateState {
            it.copy(
                activeTagsByExercise = it.activeTagsByExercise - exerciseId,
                activeSubTagsByExercise = it.activeSubTagsByExercise - exerciseId,
                activeSubTagsBySetKey = it.activeSubTagsBySetKey.filterKeys { key -> !key.startsWith("${exerciseId}_") },
                exerciseTags = it.exerciseTags - exerciseId,
            )
        }
        persistOngoingState()
        ports.clearDraftsForExercise(exerciseId)
        ports.refreshLoadSuggestions()
    }

    fun tagsForExercise(exerciseId: String): List<WorkoutTag> {
        val state = getState()
        val exercise = ports.visibleExercises(state).firstOrNull { it.id == exerciseId } ?: return emptyList()
        val exKey = ports.canonicalExerciseKey(exercise)
        return mergedTagsForExercise(exerciseId, exKey)
    }

    fun activeMainTags(exerciseId: String): List<WorkoutTag> {
        val tagIds = getState().activeTagsByExercise[exerciseId].orEmpty()
        return tagsForExercise(exerciseId).filter { it.id in tagIds }
    }

    fun activeSubTags(exerciseId: String, setKey: String? = null): List<WorkoutSubTag> {
        val state = getState()
        val subTagIds = setKey?.let { state.activeSubTagsBySetKey[it] }
            ?: state.activeSubTagsBySetKey.entries
                .firstOrNull { (key, value) -> key.startsWith("${exerciseId}_") && value.isNotEmpty() }
                ?.value
            ?: state.activeSubTagsByExercise[exerciseId].orEmpty()
        return tagsForExercise(exerciseId).flatMap { it.subTags }.filter { it.id in subTagIds }
    }

    fun migrateContextProfilesToTags(
        profiles: Map<String, WorkoutContextProfile>,
        exerciseKey: String,
    ): List<WorkoutTag> = WorkoutTagResolver.seedFromProfiles(profiles.values, exerciseKey)

    fun mergeDurableTags(
        exerciseKey: String,
        resumed: List<WorkoutTag>,
        profiles: Map<String, WorkoutContextProfile>,
    ): List<WorkoutTag> {
        val fromRepo = repository.getWorkoutTagsForExercise(exerciseKey)
        val seeded = if (fromRepo.isEmpty()) {
            migrateContextProfilesToTags(profiles, exerciseKey).also { migrated ->
                migrated.forEach(::persistTag)
            }
        } else {
            fromRepo
        }
        fun profileBrand(tag: WorkoutTag): String? =
            profiles.values.firstOrNull { it.exerciseKey == exerciseKey && it.tagId == tag.id }?.machineBrand
                ?: tag.subTags.firstOrNull { it.category == SubTagCategory.MARCA }?.name

        val merged = buildList {
            addAll(resumed)
            (seeded + fromRepo).forEach { candidate ->
                val candidateHasUuid = WorkoutTagResolver.isInternalId(candidate.id)
                val candidateBrand = profileBrand(candidate)
                if (none { existing ->
                        if (existing.id == candidate.id) return@none true
                        val bothDistinctUuids = candidateHasUuid && WorkoutTagResolver.isInternalId(existing.id)
                        if (bothDistinctUuids) return@none false
                        WorkoutTagResolver.identityMatches(
                            existing.name,
                            profileBrand(existing),
                            candidate.name,
                            candidateBrand,
                        )
                    }
                ) {
                    add(candidate)
                }
            }
        }.map(WorkoutTagResolver::withNormalized)
        merged.forEach(::persistTag)
        return merged
    }

    fun resolveTagIdFromToken(exerciseId: String, token: String?): String? {
        if (token.isNullOrBlank()) return null
        return WorkoutTagResolver.resolveTag(token, tagsForExercise(exerciseId))?.id
    }

    private fun persistTag(tag: WorkoutTag) {
        repository.upsertWorkoutTag(WorkoutTagResolver.withNormalized(tag))
    }

    private fun replaceTags(exKey: String, transform: (List<WorkoutTag>) -> List<WorkoutTag>) {
        updateState {
            val next = transform(it.userCreatedTags[exKey].orEmpty()).map(WorkoutTagResolver::withNormalized)
            it.copy(userCreatedTags = it.userCreatedTags + (exKey to next))
        }
    }

    private fun mergedTagsForExercise(exerciseId: String, exKey: String): List<WorkoutTag> {
        val fromState = getState().userCreatedTags[exKey].orEmpty()
        if (fromState.isNotEmpty()) return fromState
        return repository.getWorkoutTagsForExercise(exKey)
    }
}
