package com.example.kpkn.data.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.KeepGeneratedSerializer
import kotlinx.serialization.ExperimentalSerializationApi

@Serializable
data class SessionPersistedRuleDefaults(
    val setCount: Int = 3,
    val reps: Int = 10,
    val rpe: Double = 8.0,
    val normalRestSeconds: Int = 90,
    val betweenSidesRestSeconds: Int = 0,
    val supersetBetweenRestSeconds: Int = 60,
    val supersetRoundRestSeconds: Int = 120,
    val applyToNewItems: Boolean = false,
)

@Serializable
data class Session(
    val id: String,
    val name: String,
    val description: String? = null,
    val exercises: List<Exercise> = emptyList(),
    val warmup: List<WarmupExercise> = emptyList(),
    val parts: List<SessionPart> = emptyList(),
    val background: SessionBackground? = null,
    val coverStyle: CoverStyle? = null,
    val dayOfWeek: Int? = null,
    val scheduleLabel: String? = null,
    val assignedDays: List<Int> = emptyList(),
    val sessionB: Session? = null,
    val sessionC: Session? = null,
    val sessionD: Session? = null,
    val isMeetDay: Boolean = false,
    val isCompetitionSession: Boolean = false,
    val isMainSession: Boolean = false,
    val focus: String? = null,
    val microProgram: SessionMicroProgram? = null,
    val meetBodyweight: Double? = null,
    val meetResults: MeetResults? = null,
    val competitionDetails: CompetitionDetails? = null,
    val competitionRecordId: String? = null,
    val competitionKeyDateId: String? = null,
    val competitionSportType: CompetitionTemplateType? = null,
    val competitionRecordMode: CompetitionRecordMode? = null,
    val trainingBackup: TrainingBackup? = null,
    val supersetGroups: List<SupersetGroup> = emptyList(),
    val lastModifiedAtMs: Long = 0L,
    val targetDurationMinutes: Int? = null,
    val volumeAdvances: List<VolumeAdvance> = emptyList(),
    /**
     * Completion is explicit for advanced programs.  Legacy sessions default to
     * REQUIRED so upgrading a saved plan cannot silently make a week complete.
     */
    val requirement: SessionRequirement = SessionRequirement.REQUIRED,
    /** Distinguishes generated empty placeholders from an intentional user draft. */
    val origin: SessionOrigin = SessionOrigin.USER_DRAFT,
    /** Whether cardio exercises are positioned before strength exercises. */
    val cardioFirst: Boolean = false,
    /** Editor rule defaults that must survive save/reload and MESOCYCLE clones. */
    val persistedRuleDefaults: SessionPersistedRuleDefaults? = null,
    /**
     * Lugar para el que se armó la sesión (`TrainingPlace.name`: `GYM`, `HOME`, `PUBLIC`), cuando el alta lo sabe: el
     * generador de rutinas arma cada sesión solo con el material de su lugar. null = sin lugar (programas anteriores,
     * planes de autor y sesiones creadas a mano). Viaja en el JSON del programa: no necesita migración.
     */
    val placeId: String? = null,
    /** Specialized authored blocks in this same native session; legacy sessions have none. */
    val sportDocuments: List<com.example.kpkn.domain.multisport.tracking.SportTrackingDocument> = emptyList(),
    /** External classes/field sessions are recorded into the same history, without a fake in-app live timer. */
    val captureMode: SessionCaptureMode = SessionCaptureMode.IN_APP,
    /** Stable logical source shared by recipe-generated occurrences; absent on legacy/unverified sessions. */
    val logicalLineageId: String? = null,
) {
    fun allSupersetGroups(): List<SupersetGroup> {
        val local = supersetGroups.ifEmpty { legacySupersetGroups() }
        if (local.isNotEmpty()) return local
        return legacySupersetGroups()
    }

    private fun legacySupersetGroups(): List<SupersetGroup> {
        val supersetIds = allExercises().mapNotNull { it.supersetId?.takeIf { s -> s.isNotBlank() } }.distinct()
        if (supersetIds.isEmpty()) return emptyList()
        return supersetIds.map { id ->
            val members = allExercises().filter { it.supersetId == id }
            SupersetGroup(
                id = id,
                exerciseOrder = members.map { it.id },
                restBetweenExercises = members.firstOrNull()?.supersetRestBetween ?: 60,
                restAfterSuperset = members.firstOrNull()?.supersetRestAfter ?: 120,
                rounds = null,
                isOptional = false,
            )
        }
    }

    fun allExercises(): List<Exercise> {
        val strengthExercises = exercises + parts.filterNot { it.isCardioPart() }.flatMap { it.exercises }
        val cardioExercises = parts.filter { it.isCardioPart() }.flatMap { it.exercises }
        return if (cardioFirst) cardioExercises + strengthExercises else strengthExercises + cardioExercises
    }
}

@Serializable
enum class SessionOrigin {
    USER_DRAFT,
    GENERATED_PLACEHOLDER,
}

@Serializable
enum class SessionCaptureMode { IN_APP, EXTERNAL }

@Serializable
data class SupersetGroup(
    val id: String,
    val exerciseOrder: List<String>,
    val restBetweenExercises: Int = 60,
    val restAfterSuperset: Int = 120,
    val rounds: Int? = null,
    val visualPlacement: SupersetVisualPlacement? = null,
    val roundRestBetweenExercises: Map<Int, Int> = emptyMap(),
    val roundRestAfterSuperset: Map<Int, Int> = emptyMap(),
    val isOptional: Boolean = false,
)

@Serializable
data class SupersetVisualPlacement(
    val partId: String? = null,
    val anchorExerciseId: String? = null,
)

@Serializable
data class VolumeAdvance(
    val id: String,
    val muscleAdvances: List<MuscleAdvance> = emptyList(),
    val acceptedAtMs: Long? = null,
)

@Serializable
data class MuscleAdvance(
    val muscleId: String,
    val muscleName: String,
    val currentSets: Double,
    val targetSets: Double,
    val deficitSets: Double,
    val targetSessionId: String,
    val targetSessionName: String,
    val discountProposals: List<VolumeDiscountProposal> = emptyList(),
)

@Serializable
data class VolumeDiscountProposal(
    val exerciseId: String,
    val exerciseName: String,
    val currentRole: String,
    val discountSets: Double,
    val reason: String,
)

@Serializable
data class SessionPart(
    val id: String,
    val name: String,
    val exercises: List<Exercise> = emptyList(),
    val color: String? = null,
    val targetDurationMinutes: Int? = null,
    /** True when this part contains mobility movements not tied to a strength exercise. */
    val isMobilityGroup: Boolean = false,
    /** True when this part represents a dedicated cardio space/block. */
    val isCardioGroup: Boolean = false,
    /** Mobility movements owned by this part rather than attached to an exercise. */
    val mobilitySeries: List<MobilitySeries> = emptyList(),
    /** Configuration for the mobility block owned by this part. */
    val mobilityConfig: MobilityConfig? = null,
)

enum class MobilityMode {
    ENFOCADO,
    SURTIDO,
}

enum class MobilityUnit {
    REPS,
    SECONDS,
}

@Serializable
data class MobilityConfig(
    val mode: MobilityMode = MobilityMode.ENFOCADO,
    /** Global timer duration for the mobility block, in minutes. */
    val totalMinutes: Int = 0,
)

@Serializable
data class SessionBackground(
    val type: SessionBackgroundType = SessionBackgroundType.COLOR,
    val value: String,
    val style: SessionBackgroundStyle? = null,
)

@Serializable
data class SessionBackgroundStyle(
    val blur: Float? = null,
    val brightness: Float? = null,
)

@Serializable
data class CoverStyle(
    val filters: CoverFilters? = null,
    val enableMotion: Boolean = false,
    val labelPosition: LabelPosition = LabelPosition.BOTTOM_LEFT,
)

@Serializable
data class CoverFilters(
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val brightness: Float = 1f,
    val grayscale: Float = 0f,
    val sepia: Float = 0f,
    val vignette: Float = 0f,
)

@Serializable
data class WarmupExercise(
    val id: String,
    val name: String,
    val description: String? = null,
    val category: String? = null,
    val duration: Int? = null,
    val sets: Int? = null,
    val reps: String? = null,
)

@Serializable
data class SessionMicroProgram(
    val enabled: Boolean = false,
    val everyXCycles: Int = 1,
    val isMainInCycle: Boolean = true,
    val rules: List<MicroProgramRule> = emptyList(),
)

@Serializable
data class MicroProgramRule(
    val id: String,
    val title: String,
    val description: String? = null,
)

@Serializable
data class MeetResults(
    val placement: String? = null,
    val total: Double? = null,
    val dots: Double? = null,
    val awards: List<String> = emptyList(),
)

@Serializable
data class CompetitionDetails(
    val competitionDate: String? = null,
    val startTime: String? = null,
    val location: String? = null,
    val federation: String? = null,
    val category: String? = null,
    val division: String? = null,
    val equipment: String? = null,
    val targetBodyweightKg: Double? = null,
    val weighInDate: String? = null,
    val weighInTime: String? = null,
    val reminderOneWeekEnabled: Boolean = true,
    val reminder48hEnabled: Boolean = true,
    val reminderStartEnabled: Boolean = false,
    val strategyNotes: String? = null,
)

@Serializable
data class TrainingBackup(
    val exercises: List<Exercise> = emptyList(),
    val parts: List<SessionPart> = emptyList(),
    val warmup: List<WarmupExercise> = emptyList(),
    val savedAtMs: Long = 0L,
    /** 1 means legacy serialized backup; newly created backups explicitly use v2. */
    val catalogSchemaVersion: Int = 1,
)
@OptIn(ExperimentalSerializationApi::class)
@KeepGeneratedSerializer
@Serializable(with = ExerciseSerializer::class)
data class Exercise(
    val id: String,
    val name: String,
    val exerciseDbId: String? = null,
    val exerciseId: String? = null,
    val canonicalExerciseId: String? = null,
    val exerciseFamilyId: String? = null,
    val relativeToCanonicalExerciseId: String? = null,
    val relationshipType: ExerciseRelationshipType? = null,
    val relationshipNotes: String? = null,
    val sets: List<ExerciseSet> = emptyList(),
    val warmupSets: List<WarmupSetDefinition> = emptyList(),
    val restTime: Int? = null,
    val isFavorite: Boolean = false,
    val trainingMode: TrainingMode = TrainingMode.REPS,
    /** Embedded cardio metadata. Null keeps legacy strength/exercise JSON unchanged. */
    val cardioDetails: CardioDetails? = null,
    val customUnit: String? = null,
    val reference1RM: Double? = null,
    /** Training max in kg for PERCENT_TM prescriptions. Never a 1RM. */
    val referenceTrainingMax: Double? = null,
    /** Preferred reference for generated smart loads; null preserves legacy 1RM behavior. */
    val smartLoadBasis: SmartLoadBasis? = null,
    val targetSessionGoal: String? = null,
    val isStarTarget: Boolean = false,
    val trackHeartRate: Boolean = false,
    val trackRom: Boolean = false,
    val plannedRom: PlannedRomTarget? = null,
    val setupDetails: ExerciseSetupDetails? = null,
    val supersetId: String? = null,
    val supersetRestBetween: Int? = null,
    val supersetRestAfter: Int? = null,
    val supersetGroupRef: String? = null,
    val variantName: String? = null,
    val variantGroupId: String? = null,
    val variantGroupName: String? = null,
    val selectedAspects: Map<String, String>? = null,
    val effectiveMuscles: List<InvolvedMuscle>? = null,
    val selectedExecutionOption: String? = null,
    val selectedMovementPattern: String? = null,
    /** Optional stable workout_tags UUID chosen for this planned exercise. */
    val workoutTagId: String? = null,
    val prFor1RM: PrReference? = null,
    val consolidatedWeight: ConsolidatedWeight? = null,
    val brandEquivalencies: List<BrandEquivalency> = emptyList(),
    val isUnilateral: Boolean = false,
    val unilateralMode: UnilateralMode = UnilateralMode.BILATERAL,
    val unilateralSideOrder: UnilateralSideOrder = UnilateralSideOrder.LEFT_RIGHT,
    val unilateralIntensityMode: UnilateralIntensityMode = UnilateralIntensityMode.SHARED,
    val restBetweenSidesSeconds: Int? = null,
    val goal1RM: Double? = null,
    val goalPr: PrReference? = null,
    val calculated1RM: Double? = null,
    val damageProfile: DamageProfile? = null,
    val isCompetitionLift: Boolean = false,
    val setupCues: List<String> = emptyList(),
    val executionCues: List<String> = emptyList(),
    val contextProfilesV3: List<WorkoutContextProfile> = emptyList(),
    val defaultContextProfileIdV3: String? = null,
    val mobilitySeries: List<MobilitySeries> = emptyList(),
    /** Configuration for mobility attached to this exercise. */
    val mobilityConfig: MobilityConfig? = null,
    @Deprecated("Sin consumidor en vivo. Usa TrainingMode.TIME + ExerciseSet.targetDuration.", level = DeprecationLevel.WARNING)
    val timeStrategy: TimeStrategy? = null,
    val targetDurationMinutes: Int? = null,
    /** v2 catalog identity; all values are persisted together when selected. */
    val catalogRevision: String? = null,
    val catalogDefinitionId: String? = null,
    val catalogConfigurationId: String? = null,
    val performanceProfileId: String? = null,
    val occurrenceId: String? = null,
    /** Optional recipe slot; default null keeps pre-F2 JSON valid. */
    val slotRole: com.example.kpkn.data.protocols.SlotRole? = null,
    /** Optional recipe technique; default null keeps pre-F2 JSON valid. */
    val techniqueModifier: com.example.kpkn.data.protocols.TechniqueModifier? = null,
    /**
     * Convención de cantidad de carga (§14.2): TOTAL_EXTERNAL / PER_IMPLEMENT /
     * ADDITIONAL_BODYWEIGHT / ASSISTANCE. UNSPECIFIED en datos viejos hasta que
     * la convención sea inequívoca; no cambia el significado de entradas
     * antiguas en silencio.
     */
    val loadQuantityConvention: LoadQuantityConvention = LoadQuantityConvention.UNSPECIFIED,
    /**
     * Prescripción de carga explícita/pendiente (§14.2). null = resolución
     * legacy sin cambios; `state=PENDING` = peso por elegir en entrenamiento
     * (peso null ≠ 0 kg). Una carga de trabajo 3–5 reps vive en una referencia
     * OBSERVED_WORKING_SET, NUNCA en [reference1RM], que sigue significando 1RM.
     */
    val loadReference: com.example.kpkn.data.protocols.PlanLoadReference? = null,
    /**
     * `DayRecipe.id` / `SlotRecipe.id` de origen: identidad estable
     * (recipeId, contentVersion, weekOccurrence, dayId, slotId) de §14.4 para
     * reconstruir sin depender de nombre o configuración repetida.
     */
    val recipeDayId: String? = null,
    val recipeSlotId: String? = null,
    /** Uses the native recipe's explicit §12.4 load-progression policy, not generic workout increments. */
    val nativeProgressionManaged: Boolean = false,
    /** Bloque APRE del editor: variante y sus cuatro series. Vive en el JSON; no añade columnas ni tablas a Room. */
    val apreBlock: ApreBlockReference? = null,
    /**
     * Rótulo de una aparición que el autor prescribe junto a otra del mismo ejercicio o de una variante enlazada:
     * «Volumen BBB 5×10», «Velocidad», «Segunda tanda». null = ejercicio sin repetición por diseño.
     */
    val occurrenceLabel: String? = null,
    /**
     * Carga estimada de una variante sin marca propia (factor fijo sobre la marca de su básico, [com.example.kpkn.domain.training.VariantLoadEstimates]).
     * La referencia de carga sigue pendiente: la estimación nunca se guarda como marca declarada. null = carga declarada o sin kilos.
     */
    val loadEstimate: com.example.kpkn.domain.training.VariantLoadEstimate? = null,
)

@Serializable
data class ApreBlockReference(
    val xrmReps: Int,
    val setIds: List<String>,
    val incrementKg: Double? = null,
)

@Serializable
data class MobilitySeries(
    val id: String,
    val exerciseDbId: String? = null,
    val name: String,
    val sets: Int = 1,
    val reps: String? = null,
    val durationSeconds: Int? = null,
    /** Legacy field kept for JSON compatibility; mobility no longer schedules per-series rest. */
    val restBetweenSeconds: Int = 0,
    val notes: String? = null,
    val associatedDiscomforts: List<String> = emptyList(),
    val bodyZones: List<String> = emptyList(),
    val movementPatterns: List<String> = emptyList(),
    /** Explicit editor unit. Null means the payload predates the mobility unit contract. */
    val unit: MobilityUnit? = null,
    /** v2 catalog identity used to prevent duplicate configurations in a mobility block. */
    val catalogConfigurationId: String? = null,
)

/**
 * Cardio is deliberately embedded in the session JSON. It does not require a Room
 * migration and remains compatible with sessions created before Beta 10.
 */
@Serializable
data class CardioDetails(
    val type: CardioType,
    val intensity: CardioIntensity = CardioIntensity.MEDIA,
    val targetDurationSeconds: Int? = 20 * 60,
    val targetDistanceKm: Double? = null,
    val requiresGps: Boolean = false,
    val supportsDistance: Boolean = true,
    /** Keep the screen awake for any cardio protocol, not only HIIT. */
    val keepScreenOn: Boolean = true,
    /** 0 delegates to [CardioCalorieEngine] type defaults; explicit values remain supported. */
    val metBase: Double = 0.0,
    val intensityLevel: Int? = null,
    /** Programmed intervals. Empty = legacy single-block cardio (unchanged behaviour). */
    val intervalBlocks: List<CardioIntervalBlock> = emptyList(),
    /** Repetitions of the full block sequence (circuit rounds). */
    val intervalRounds: Int = 1,
    /** Optional authoring configuration for the explicit HIIT/SIT mode. */
    val hiit: CardioHiitConfig? = null,
    /** Steady-state pace target; null keeps old JSON valid. */
    val targetPaceSecondsPerKm: Int? = null,
    /** Steady-state heart-rate target as % of max; null keeps old JSON valid. */
    val targetHrPercent: Int? = null,
    /**
     * Avisos de fase por cardio (Pulido v1 · cardio del editor): sonidos, voz y vibración también en «Intervalos», que no tiene [hiit].
     * null = el valor de [hiit] y, sin él, activo (lo que hacía el cardio en vivo antes).
     */
    val beepsEnabled: Boolean? = null,
    val voiceCuesEnabled: Boolean? = null,
    val vibrationEnabled: Boolean? = null,
) {
    fun resolvedIntensityLevel(): Int = intensityLevel ?: when (intensity) {
        CardioIntensity.BAJA -> 3
        CardioIntensity.MEDIA -> 6
        CardioIntensity.ALTA -> 8
        CardioIntensity.MUY_ALTA -> 10
    }

    fun hasIntervals(): Boolean = intervalBlocks.isNotEmpty()

    /** The mode is derived from content so legacy JSON cannot become inconsistent. */
    fun programMode(): CardioProgramMode = when {
        hiit != null -> CardioProgramMode.HIIT_SIT
        hasIntervals() -> CardioProgramMode.INTERVALS
        else -> CardioProgramMode.STEADY
    }

    fun resolvedRpe(): Double = hiit?.targetRpe?.coerceIn(1.0, 10.0)
        ?: resolvedIntensityLevel().toDouble().coerceIn(1.0, 10.0)

    fun totalIntervalSeconds(): Int {
        if (intervalBlocks.isEmpty()) return 0
        val perRound = intervalBlocks.sumOf { it.durationSeconds.coerceAtLeast(0) }
        return (perRound * intervalRounds.coerceIn(1, 99)).coerceAtLeast(0)
    }

    fun effectiveDurationSeconds(): Int =
        if (hasIntervals()) totalIntervalSeconds() else (targetDurationSeconds ?: 0).coerceAtLeast(0)
}

@Serializable
enum class CardioBlockType { WARMUP, WORK, RECOVER, COOLDOWN }

@Serializable
data class CardioIntervalBlock(
    val id: String = "",
    val type: CardioBlockType = CardioBlockType.WORK,
    val durationSeconds: Int = 60,
    val speedKmh: Double? = null,
    val inclinePercent: Double? = null,
    val rpm: Int? = null,
    val watts: Int? = null,
    val intensityLevel: Int? = null,
    /** Optional live auto-cut target for a work block. */
    val targetKcal: Double? = null,
    /** Optional live auto-cut target for a work block. */
    val targetDistanceMeters: Double? = null,
    val targetPaceSecondsPerKm: Int? = null,
    val targetHrPercent: Int? = null,
) {
    fun displaySpeedOrIntensity(): Double? = speedKmh ?: intensityLevel?.toDouble()
    fun isValid(): Boolean = durationSeconds > 0
}

enum class CardioProgramMode { STEADY, HIIT_SIT, INTERVALS }

@Serializable
enum class HiitWorkTarget { TIME, KCAL, DISTANCE }

@Serializable
enum class HiitProtocol { HIIT, SIT }

@Serializable
enum class HiitRestNature { ACTIVE, PASSIVE }

@Serializable
data class CardioHiitConfig(
    val warmupSeconds: Int = 180,
    val workSeconds: Int = 30,
    val restSeconds: Int = 60,
    val rounds: Int = 8,
    val sets: Int = 1,
    val restBetweenSetsSeconds: Int = 120,
    val cooldownSeconds: Int = 120,
    val workTargetType: HiitWorkTarget = HiitWorkTarget.TIME,
    val workTargetValue: Double? = null,
    val protocol: HiitProtocol = HiitProtocol.HIIT,
    val targetRpe: Double = if (protocol == HiitProtocol.SIT) 10.0 else 9.0,
    val restNature: HiitRestNature = HiitRestNature.ACTIVE,
    val beepsEnabled: Boolean = true,
    val voiceCuesEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val keepScreenOn: Boolean = true,
    val warmupOpen: Boolean = false,
    val cooldownOpen: Boolean = false,
)

enum class CardioType {
    TREADMILL,
    ELLIPTICAL,
    ROW_MACHINE,
    BIKE_STATIONARY,
    RUN_OUTDOOR,
    BIKE_OUTDOOR,
    WALK,
    STAIR_CLIMBER,
    AIR_BIKE,
    SKI_ERG,
    CURVED_TREADMILL,
    SLED,
}

@Serializable
enum class SessionRequirement { REQUIRED, OPTIONAL }

enum class CardioIntensity(val defaultRpe: Double) {
    BAJA(5.0),
    MEDIA(7.0),
    ALTA(8.5),
    MUY_ALTA(9.5);

    companion object {
        fun fromLevel(level: Int): CardioIntensity = when {
            level <= 4 -> BAJA
            level <= 6 -> MEDIA
            level <= 8 -> ALTA
            else -> MUY_ALTA
        }
    }
}

enum class TrainingMode { REPS, TIME, RM, CUSTOM, DISTANCE, SOLO_RPE, AMRAP }

/** Base for inferred loads only. Explicit ExerciseSet.loadBasis prescriptions keep their own semantics. */
@Serializable
enum class SmartLoadBasis { ONE_RM, TRAINING_MAX }
enum class TimeStrategy { COUNTDOWN, CHRONOMETER, FREE }
enum class DamageProfile { STRETCH, SQUEEZE, NORMAL }
enum class ExerciseRelationshipType { VARIATION, ASSISTANCE, OVERLOAD, TECHNIQUE }
enum class UnilateralMode { BILATERAL, UNILATERAL_PAIRED, UNILATERAL_DIFFERENTIAL }
enum class UnilateralSideOrder { LEFT_RIGHT, RIGHT_LEFT }
enum class UnilateralIntensityMode { SHARED, INDEPENDENT }
enum class TechniqueType { DROP_SET, REST_PAUSE, PARTIALS, ISO_HOLD, NEGATIVES, CLUSTER_SET }

@Serializable
data class PlannedTechnique(
    val id: String = "",
    val type: TechniqueType,
    val params: Map<String, String> = emptyMap(),
)

/**
 * Optional repetition interval for a strength set.
 *
 * The persisted range is intentionally separate from [ExerciseSet.targetReps]
 * so old session JSON remains readable.  Writers mirror [max] to
 * targetReps, while readers use the accessors below to support both shapes.
 */
@Serializable
data class RepRange(
    val min: Int,
    val max: Int,
) {
    init {
        require(min > 0) { "RepRange.min must be positive" }
        require(max >= min) { "RepRange.max must be >= min" }
    }

    fun contains(reps: Int): Boolean = reps in min..max
    fun format(): String = if (min == max) min.toString() else "$min–$max"
}

/** Returns the valid planned range, falling back to the legacy fixed target. */
fun ExerciseSet.effectiveRepRange(): RepRange? = targetRepsRange
    ?: targetReps?.takeIf { it > 0 }?.let { RepRange(it, it) }

/** The single repetition anchor used by load/e1RM calculations. */
fun ExerciseSet.plannedRepAnchor(): Int? = if (purpose.isAmrap) amrapMinimumReps?.takeIf { it > 0 } else effectiveRepRange()?.max

@Serializable
data class UnilateralTarget(
    val weight: Double? = null,
    val targetReps: Int? = null,
    val targetRepsRange: RepRange? = null,
    val targetDuration: Int? = null,
    val targetValue: Double? = null,
    val targetRPE: Double? = null,
    val targetRIR: Int? = null,
    val intensityMode: IntensityMode? = null,
    val intensityModeOverride: UnilateralIntensityMode? = null,
)

/** Returns the valid planned range for this unilateral side, falling back to fixed [UnilateralTarget.targetReps]. */
fun UnilateralTarget.effectiveRepRange(): RepRange? = targetRepsRange
    ?: targetReps?.takeIf { it > 0 }?.let { RepRange(it, it) }

/** Returns the effective planned range for [side] (`"left"`/`"L"`, `"right"`/`"R"`, or bilateral root). */
fun ExerciseSet.effectiveRepRangeForSide(side: String?): RepRange? = when (side?.lowercase()) {
    "left", "l" -> leftTarget?.effectiveRepRange() ?: effectiveRepRange()
    "right", "r" -> rightTarget?.effectiveRepRange() ?: effectiveRepRange()
    else -> effectiveRepRange()
}

/** Returns the effective target rep anchor (range max or fixed reps) for [side]. */
fun ExerciseSet.effectiveTargetRepsForSide(side: String?): Int? =
    effectiveRepRangeForSide(side)?.max

@Serializable
enum class SetPurpose {
    NONE, AMRAP, CALIBRATOR;

    val isAmrap: Boolean get() = this != NONE
}

@Serializable
enum class CalibrationScope { SESSION, NEXT_SESSIONS }

@OptIn(ExperimentalSerializationApi::class)
@KeepGeneratedSerializer
@Serializable(with = ExerciseSetSerializer::class)
data class ExerciseSet(
    val id: String,
    /** Preserves a deleted superset round without reindexing later rounds. */
    val isEmptySlot: Boolean = false,
    val targetReps: Int? = null,
    val targetRepsRange: RepRange? = null,
    val targetDuration: Int? = null,
    val targetRPE: Double? = null,
    val targetRIR: Int? = null,
    val intensityMode: IntensityMode? = null,
    val targetPercentageRM: Double? = null,
    val weight: Double? = null,
    val advancedTechnique: String? = null,
    val completedReps: Int? = null,
    val completedDuration: Int? = null,
    val completedRPE: Double? = null,
    val completedRIR: Int? = null,
    val isFailure: Boolean = false,
    val purpose: SetPurpose = SetPurpose.NONE,
    /** The only AMRAP minimum. null explicitly means no minimum. */
    val amrapMinimumReps: Int? = null,
    val calibrationScope: CalibrationScope? = if (purpose == SetPurpose.CALIBRATOR) CalibrationScope.SESSION else null,
    val isIneffective: Boolean = false,
    val isPartial: Boolean = false,
    val partialReps: Int? = null,
    val isDropSet: Boolean = false,
    val isRestPause: Boolean = false,
    val machineBrand: String? = null,
    val isChangeOfPlans: Boolean = false,
    val dropSets: List<DropSetData> = emptyList(),
    val restPauses: List<RestPauseData> = emptyList(),
    val performanceMode: PerformanceMode? = null,
    val technicalWeight: Double? = null,
    val consolidatedWeight: Double? = null,
    val attemptResult: AttemptResult? = null,
    val judgingLights: List<Boolean?> = emptyList(),
    val technicalQuality: Int? = null,
    val discomfortIds: List<String> = emptyList(),
    val refereeNotes: String? = null,
    val loadModeV2: LoadModeV2? = null,
    val unitModeV2: UnitModeV2? = null,
    val plannedTargetV2: Double? = null,
    val tagId: String? = null,
    val setupId: String? = null,
    val contextKeyV2: String? = null,
    val contextProfileIdV3: String? = null,
    val defaultTagIdV3: String? = null,
    val defaultSetupProfileIdV3: String? = null,
    val timeProgressionStrategyV3: TimeProgressionStrategyV3 = TimeProgressionStrategyV3.LOAD_THEN_TIME,
    val leftTarget: UnilateralTarget? = null,
    val rightTarget: UnilateralTarget? = null,
    @Deprecated("Usa Exercise.restBetweenSidesSeconds", level = DeprecationLevel.WARNING)
    val restBetweenSides: Int? = null,
    val plannedIntensityTechniques: List<PlannedTechnique> = emptyList(),
    /** Session JSON override for rest after this set. Null = use exercise/session default. */
    val restAfterSeconds: Int? = null,
    /** Optional recipe flag; default false keeps pre-F2 JSON valid. */
    val isTopSet: Boolean = false,
    /** Optional recipe load basis; default null keeps pre-F2 JSON valid. */
    val loadBasis: com.example.kpkn.data.protocols.LoadBasis? = null,
    /**
     * Convención de cantidad para ESTA serie (§14.2). UNSPECIFIED = hereda la
     * del ejercicio; los payloads antiguos decodifican igual y no cambian su
     * significado.
     */
    val loadQuantityConvention: LoadQuantityConvention = LoadQuantityConvention.UNSPECIFIED,
    /** Sides whose next load must be chosen manually after an accepted stock-unknown proposal. */
    val manualLoadRequiredSides: Set<String> = emptySet(),
    /** Stable prescription slot within a recipe exercise; null for legacy/ad-hoc sets without a verified slot. */
    val plannedSlotId: String? = null,
    /** Sub-tag IDs assigned specifically to this set (#12). */
    val subTagIds: List<String> = emptyList(),
    /** Optional per-set ROM target override (#13). */
    val plannedRom: PlannedRomTarget? = null,
)

enum class IntensityMode { RPE, RIR, FAILURE, AMRAP, LOAD, SOLO_RM }
enum class PerformanceMode { TARGET, FAILURE, FAILED }

@Serializable
data class WarmupSetDefinition(
    val id: String,
    val percentageOfWorkingWeight: Double,
    val targetReps: Int,
    val matchRPE: Double? = null,
    val restBetween: Int? = null,
)

@Serializable
data class ExerciseSetupDetails(
    val seatPosition: String? = null,
    val pinPosition: String? = null,
    val equipmentNotes: String? = null,
    /** Legacy empty-bar weight; prefer [baseLoadKg]. Kept for deserialization compat. */
    val barWeightKg: Double? = null,
    /**
     * Carga base (barra vacía, pin/stack mínimo, etc.).
     * Persistida/aplicada en sugerencias solo cuando el setup va ligado a una etiqueta.
     */
    val baseLoadKg: Double? = null,
)

@Serializable
enum class RomScaleMode { DEGREES, QUALITATIVE, SCALE_1_10, PERCENT }

@Serializable
data class PlannedRomTarget(
    val mode: RomScaleMode = RomScaleMode.QUALITATIVE,
    val numericValue: Int? = null,
    val label: String? = null,
)

@Serializable
data class PrReference(
    val weight: Double,
    val reps: Int,
    /** Null preserves historical PRs whose effort was not recorded. */
    val effortMode: PrEffortMode? = null,
    val effortValue: Double? = null,
    val romTarget: PlannedRomTarget? = null,
)

@Serializable
enum class PrEffortMode { RPE, RIR, FAILURE }

@Serializable
data class ConsolidatedWeight(
    val weightKg: Double,
    val reps: Int,
)

@Serializable
data class BrandEquivalency(
    val brand: String,
    val pr: BrandPr? = null,
)

@Serializable
data class BrandPr(
    val weight: Double,
    val reps: Int,
    val e1rm: Double,
)

@Serializable
data class DropSetData(
    val weight: Double,
    val reps: Int,
)

@Serializable
data class RestPauseData(
    val restTime: Int,
    val reps: Int,
    /** Variante del mismo eslabón; null conserva byte a byte el JSON normal incluso con encodeDefaults. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val style: String? = null,
)

@Serializable
enum class SessionBackgroundType { COLOR, IMAGE }

@Serializable
enum class LabelPosition { BOTTOM_LEFT, CENTER, BOTTOM_CENTER }

@Serializable
enum class AttemptResult { GOOD, NO_LIFT, PENDING }

fun Exercise.isInSuperset(): Boolean =
    supersetGroupRef?.isNotBlank() == true || supersetId?.isNotBlank() == true

fun Exercise.isEffectivelyUnilateral(): Boolean =
    unilateralMode != UnilateralMode.BILATERAL || isUnilateral

fun Session.effectiveSupersetGroupFor(exercise: Exercise): SupersetGroup? {
    val ref = exercise.supersetGroupRef ?: exercise.supersetId ?: return null
    return allSupersetGroups().firstOrNull { it.id == ref }
}

/** Cardio can be recognized without introducing a second boolean source of truth. */
val Exercise.isCardio: Boolean
    get() = cardioDetails != null

fun Exercise.supersetGroupRefOrLegacyId(): String? =
    supersetGroupRef?.takeIf { it.isNotBlank() } ?: supersetId?.takeIf { it.isNotBlank() }

/**
 * Clasificación de alto nivel de una sesión. Se deriva de las flags legacy
 * [Session.isMeetDay]/[Session.isCompetitionSession] en vez de reemplazarlas, para no
 * forzar una migración de datos. Los call sites nuevos deberían preferir [Session.isCompetitionMeet]
 * o [Session.kind] antes que leer las flags booleanas directamente.
 */
enum class SessionKind { TRAINING, COMPETITION }

/**
 * True si la sesión es un día de meet/competición (planificación o resultados), sin importar
 * cuál de las dos flags legacy se usó para marcarla. Centraliza el OR para poder migrar
 * call sites gradualmente sin duplicar la condición en todo el código.
 */
val Session.isCompetitionMeet: Boolean
    get() = isMeetDay || isCompetitionSession

val Session.kind: SessionKind
    get() = if (isCompetitionMeet) SessionKind.COMPETITION else SessionKind.TRAINING

const val DEFAULT_CARDIO_PART_COLOR = "#10B981"

fun SessionPart.isCardioPart(): Boolean =
    isCardioGroup || (exercises.isNotEmpty() && exercises.all { it.isCardio }) || name.trim().lowercase() in setOf("cardio", "espacio de cardio")

fun Session.hasCardioPart(): Boolean = parts.any { it.isCardioPart() }

fun Session.cardioPart(): SessionPart? = parts.firstOrNull { it.isCardioPart() }
