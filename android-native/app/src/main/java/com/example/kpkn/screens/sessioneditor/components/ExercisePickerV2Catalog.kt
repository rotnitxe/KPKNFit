package com.example.kpkn.screens.sessioneditor.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.draw.drawWithContent
import com.example.kpkn.screens.sessioneditor.CatalogSupersetConfig
import com.example.kpkn.data.exercises.catalogv2.toLegacySelection
import com.example.kpkn.data.exercises.approvedExerciseCatalogV2
import com.example.kpkn.data.exercises.exerciseCatalogSnapshot
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.data.models.MuscleRole
import com.example.kpkn.data.models.MobilityExercise
import com.example.kpkn.data.models.MobilityExerciseCatalog
import com.example.kpkn.data.repository.CustomExerciseRepository
import com.example.kpkn.domain.exercises.CustomImplementVariantFactory
import com.example.kpkn.domain.exercises.ExerciseMatchLexicon
import com.example.kpkn.domain.exercises.SmartExerciseCreator
import com.example.kpkn.domain.exercises.catalogv2.ExerciseBodyRegionV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseCatalogAxisPolicy
import com.example.kpkn.domain.exercises.catalogv2.ExerciseCatalogRepositoryV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseCatalogStateV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseCatalogV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseConfigurationV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseDefinitionV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseLateralityV2
import com.example.kpkn.domain.exercises.catalogv2.JointRoleV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseSearchFiltersV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseSearchHitV2
import com.example.kpkn.domain.exercises.catalogv2.ExerciseSelectionV2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import com.example.kpkn.data.exercises.ExerciseTechniqueImageLookup
import com.example.kpkn.data.exercises.ExerciseTechniqueImageVariant
import com.example.kpkn.ui.components.KpknAlertDialog
import com.example.kpkn.ui.components.KpknGlass
import com.example.kpkn.ui.components.LocalHazeState
import com.example.kpkn.ui.components.kpknGlassOrFallback
import dev.chrisbanes.haze.HazeState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.wizardReducedMotion
import com.example.kpkn.screens.onboarding.design.entreno.plan.exercisePatternOf
import com.example.kpkn.screens.sessioneditor.design.CatalogExerciseRow
import com.example.kpkn.screens.sessioneditor.design.CatalogListHeader
import com.example.kpkn.screens.sessioneditor.design.CatalogListSkeleton
import com.example.kpkn.screens.sessioneditor.design.CatalogLoadError
import com.example.kpkn.screens.sessioneditor.design.CatalogNoResults
import com.example.kpkn.screens.sessioneditor.design.CatalogPickerViewport
import com.example.kpkn.screens.sessioneditor.design.CatalogReplaceBar
import com.example.kpkn.screens.sessioneditor.design.CatalogReplacingCardModel
import com.example.kpkn.screens.sessioneditor.design.CatalogSelectionIsland
import com.example.kpkn.screens.sessioneditor.design.CatalogSelectionSlot
import com.example.kpkn.screens.sessioneditor.design.CatalogInlineAxis
import com.example.kpkn.screens.sessioneditor.design.CatalogInlineVariants
import com.example.kpkn.screens.sessioneditor.design.CatalogFilteredNoResults
import com.example.kpkn.screens.sessioneditor.design.CatalogTechniqueChoiceBar
import com.example.kpkn.screens.sessioneditor.design.catalogSelectionSummary
import com.example.kpkn.ui.components.icons.KpknLineIcons
import com.example.kpkn.ui.design.KpknIconButton
import com.example.kpkn.ui.design.KpknSetFormat
import com.example.kpkn.ui.design.KpknSurface
import com.example.kpkn.ui.design.KpknTextAction
import com.example.kpkn.ui.design.KpknType
import com.example.kpkn.screens.onboarding.design.entreno.plan.ExercisePattern
import com.example.kpkn.screens.sessioneditor.design.CatalogSupersetConfiguratorDialog
import com.example.kpkn.screens.sessioneditor.design.SmartExerciseEditorPage
import com.example.kpkn.screens.sessioneditor.design.SmartExerciseCreatePage
import com.example.kpkn.ui.components.KpknPortal

private typealias CatalogExerciseImageVariant = ExerciseTechniqueImageVariant

private data class CatalogSearchResultState(
    val committedQuery: String = "",
    val committedFilters: ExerciseSearchFiltersV2 = ExerciseSearchFiltersV2(),
    val filteredHits: List<ExerciseSearchHitV2> = emptyList(),
    val globalHits: List<ExerciseSearchHitV2> = emptyList(),
    val isSettled: Boolean = false,
)

internal data class CatalogDefinitionProjection(
    val definitionsById: Map<String, ExerciseDefinitionV2>,
    val blankQueryDefinitions: List<ExerciseDefinitionV2>,
)

private data class CatalogDefinitionFilterKey(
    val region: String?,
    val muscle: String?,
)

/** Build the all-catalog projection away from Compose's main-thread pass. */
internal fun prepareCatalogDefinitionProjection(
    catalog: ExerciseCatalogV2,
    filterRegion: String?,
    filterMuscle: String?,
): CatalogDefinitionProjection {
    val definitions = catalog.families.flatMap { it.definitions }
    val definitionsById = definitions.associateBy { it.id }
    val filteredAndSorted = definitions.asSequence()
        .filter { definition ->
            val configurations = definition.configurations
            (filterRegion == null || configurations.any { it.profile.bodyRegion.name == filterRegion }) &&
                (filterMuscle == null || configurations.any { filterMuscle in it.profile.primaryMuscles })
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.canonicalName })
        .toList()
    return CatalogDefinitionProjection(
        definitionsById = definitionsById,
        blankQueryDefinitions = filteredAndSorted,
    )
}

internal fun catalogSearchResultsAreCurrent(
    query: String,
    committedQuery: String,
    isSettled: Boolean,
    filters: ExerciseSearchFiltersV2? = null,
    committedFilters: ExerciseSearchFiltersV2? = filters,
): Boolean = query == committedQuery && isSettled && filters == committedFilters

/**
 * Lista visible del catálogo para una consulta.
 *
 * Mientras la búsqueda no está asentada se conserva la última lista estable:
 * vaciar la lista en cada tecla pintaba la pantalla de negro durante el
 * debounce (fondo opaco + tarjetas transparentes = flash negro).
 */
internal fun visibleDefinitionsForQuery(
    catalog: ExerciseCatalogV2,
    query: String,
    searchSettled: Boolean,
    searchHits: List<ExerciseSearchHitV2>,
    filterRegion: String?,
    filterMuscle: String?,
    definitionsById: Map<String, ExerciseDefinitionV2>,
    previousStable: List<ExerciseDefinitionV2>,
    blankQueryDefinitions: List<ExerciseDefinitionV2>? = null,
): List<ExerciseDefinitionV2> {
    fun definitionMatchesFilter(definition: ExerciseDefinitionV2): Boolean {
        val configs = definition.configurations
        if (filterRegion != null && configs.none { it.profile.bodyRegion.name == filterRegion }) return false
        if (filterMuscle != null && configs.none { config -> config.profile.primaryMuscles.contains(filterMuscle) }) return false
        return true
    }

    return when {
        query.isBlank() -> blankQueryDefinitions ?: catalog.families
            .flatMap { it.definitions }
            .filter(::definitionMatchesFilter)
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.canonicalName })
        searchSettled -> searchHits
            .mapNotNull { hit -> definitionsById[hit.definitionId] }
            .distinctBy { it.id }
        else -> previousStable
    }
}

internal fun toggleCatalogDefinitionExpansion(
    currentDefinitionId: String?,
    tappedDefinitionId: String,
): String? = if (currentDefinitionId == tappedDefinitionId) null else tappedDefinitionId

/** Rótulo de la fila del ejercicio que se reemplaza (LV5). */
internal const val CatalogCurrentExerciseLabel = "Ejercicio actual"

/**
 * El catálogo se abre para reemplazar un ejercicio (LV5, H1). [exerciseName] es el que ve la persona, en la tarjeta «Reemplazando»;
 * puede faltar si el ejercicio no tiene nombre resoluble. [planSummary] es lo que se mantiene del plan, ya dicho («4 × 4–6 · RIR 2»);
 * sin él no hay nota abajo.
 */
internal data class CatalogReplacementContext(
    val exerciseName: String? = null,
    val planSummary: String? = null,
    val exercise: com.example.kpkn.data.models.Exercise? = null,
    val availability: com.example.kpkn.data.models.EquipmentAvailability? = null,
    val avoided: Set<com.example.kpkn.domain.onboarding.AvoidGroup> = emptySet(),
    val preservationNote: String? = null,
    /** DUP-03: configuraciones de los DEMÁS ejercicios de la sesión de origen; no se ofrecen como destino. */
    val excludedConfigurationIds: Set<String> = emptySet(),
)

/**
 * El ejercicio que se reemplaza, ya localizado en el catálogo (LV5, H1): de él salen el orden de la lista, el filtro «Mismo músculo»,
 * la tarjeta «Reemplazando» y la línea de cada candidato (qué cambia respecto a él).
 */
internal data class CatalogReplacementAnchor(
    val definitionId: String,
    val movementPatternId: String?,
    val primaryMuscles: Set<String>,
    val configurationId: String? = null,
    val mainMuscle: String? = null,
    val laterality: ExerciseLateralityV2? = null,
)

/**
 * Localiza en el catálogo el ejercicio que se reemplaza. Prefiere su configuración exacta; si solo se conoce la definición, usa la
 * configuración por defecto. Devuelve nulo para un ejercicio sin identidad de catálogo (el orden alfabético se queda como está).
 */
internal fun catalogReplacementAnchorFor(
    definitionsById: Map<String, ExerciseDefinitionV2>,
    definitionId: String?,
    configurationId: String?,
): CatalogReplacementAnchor? {
    val definition = definitionId?.let(definitionsById::get)
        ?: configurationId?.takeIf { it.isNotBlank() }?.let { id ->
            definitionsById.values.firstOrNull { candidate -> candidate.configurations.any { it.id == id } }
        }
        ?: return null
    val configuration = definition.configurations.firstOrNull { it.id == configurationId }
        ?: definition.configurations.firstOrNull { it.id == definition.defaultConfigurationId }
        ?: definition.configurations.firstOrNull()
        ?: return null
    return CatalogReplacementAnchor(
        definitionId = definition.id,
        movementPatternId = configuration.profile.movementPatternId.takeIf { it.isNotBlank() },
        primaryMuscles = configuration.profile.primaryMuscles.toSet(),
        configurationId = configuration.id,
        mainMuscle = configuration.profile.primaryMuscles.firstOrNull(),
        laterality = configuration.profile.laterality,
    )
}

/**
 * Orden de la lista al reemplazar (LV5): primero el ejercicio actual, luego los de su mismo patrón de movimiento, luego los que
 * comparten un músculo principal y al final el resto. Dentro de cada grupo se conserva el orden que traía la lista (alfabético), así que
 * no se quita ni se esconde ningún ejercicio: solo cambia por dónde se empieza a mirar.
 */
internal fun orderDefinitionsForReplacement(
    definitions: List<ExerciseDefinitionV2>,
    anchor: CatalogReplacementAnchor?,
): List<ExerciseDefinitionV2> {
    if (anchor == null || definitions.size < 2) return definitions
    fun tier(definition: ExerciseDefinitionV2): Int = when {
        definition.id == anchor.definitionId -> 0
        anchor.movementPatternId != null &&
            definition.configurations.any { it.profile.movementPatternId == anchor.movementPatternId } -> 1
        anchor.primaryMuscles.isNotEmpty() &&
            definition.configurations.any { configuration -> configuration.profile.primaryMuscles.any { it in anchor.primaryMuscles } } -> 2
        else -> 3
    }
    return definitions.sortedBy(::tier)
}

/**
 * La tarjeta fija «Reemplazando» (H1): el ejercicio actual con su miniatura y «patrón · músculo · dosis del plan». El patrón y el músculo
 * salen del catálogo y la dosis, de lo que trae el pedido; mientras el catálogo carga, o si el ejercicio no tiene identidad de catálogo,
 * la tarjeta lleva el nombre y la dosis. Nulo si no hay ni un nombre que enseñar.
 */
internal fun catalogReplacingCardModel(
    catalog: ExerciseCatalogV2?,
    context: CatalogReplacementContext,
    definitionId: String?,
    configurationId: String?,
): CatalogReplacingCardModel? {
    val definitionsById = catalog?.families?.flatMap { it.definitions }?.associateBy { it.id }.orEmpty()
    val anchor = catalogReplacementAnchorFor(definitionsById, definitionId, configurationId)
    val definition = anchor?.let { definitionsById[it.definitionId] }
    val name = context.exerciseName?.trim()?.takeIf { it.isNotEmpty() } ?: definition?.canonicalName ?: return null
    val pattern = exercisePatternOf(definition?.canonicalName ?: name)
    val subtitle = listOfNotNull(
        pattern.label.takeIf { pattern != ExercisePattern.GENERIC },
        anchor?.mainMuscle?.let(::exerciseCatalogMuscleLabel),
        context.planSummary?.takeIf { it.isNotBlank() },
    ).joinToString(" · ").takeIf { it.isNotEmpty() }
    val thumbnail = ExerciseTechniqueImageLookup.resolveImageResId(
        catalogDefinitionId = anchor?.definitionId ?: definitionId,
        exerciseDbId = null,
        exerciseId = anchor?.definitionId ?: definitionId ?: name,
        catalogConfigurationId = anchor?.configurationId ?: configurationId,
        selectedImplementation = null,
    )
    return CatalogReplacingCardModel(
        name = name,
        subtitle = subtitle,
        thumbnailResId = thumbnail,
        pattern = pattern,
        mainMuscleId = anchor?.mainMuscle,
    )
}

/**
 * La línea corta de un candidato al reemplazar (H1): su implemento y lo que cambia respecto al ejercicio actual. Solo dice lo que el
 * catálogo sabe de las dos configuraciones: «sin carga axial» (si el actual la tiene), la lateralidad si es otra o el músculo principal si
 * es otro. Si no hay nada que decir, solo el implemento. La fila del propio ejercicio actual no lleva diferencia. Nulo si no hay
 * configuración que mirar (la fila vuelve a su línea de siempre).
 */
internal fun catalogReplacementCandidateLine(
    definition: ExerciseDefinitionV2,
    configuration: ExerciseConfigurationV2?,
    anchor: CatalogReplacementAnchor,
): String? {
    val shown = configuration ?: return null
    val profile = shown.profile
    val material = shown.selectedOptions["implement"]
        ?.takeIf { it.isNotBlank() && it != "default" }
        ?.let { exerciseCatalogOptionLabel(it, definition.id) }
    val mainMuscle = profile.primaryMuscles.firstOrNull()
    // La lateralidad solo se dice si cambia a una que significa algo (unilateral o bilateral); «no aplica» o «alterna» no dicen nada.
    val lateralityNote = when {
        anchor.laterality == null || profile.laterality == anchor.laterality -> null
        profile.laterality == ExerciseLateralityV2.UNILATERAL -> "unilateral"
        profile.laterality == ExerciseLateralityV2.BILATERAL -> "bilateral"
        else -> null
    }
    val difference = when {
        definition.id == anchor.definitionId -> null
        lateralityNote != null -> lateralityNote
        mainMuscle != null && anchor.primaryMuscles.isNotEmpty() && mainMuscle !in anchor.primaryMuscles ->
            exerciseCatalogMuscleLabel(mainMuscle)
        else -> null
    }
    // Sin implemento la línea empieza por la diferencia: con mayúscula inicial, como cuando empieza por el implemento.
    return listOfNotNull(material, difference)
        .joinToString(" · ")
        .replaceFirstChar { it.uppercase() }
        .takeIf { it.isNotEmpty() }
}

internal fun shouldShowCatalogCreateSuggestion(
    query: String,
    searchSettled: Boolean,
    visibleCatalogResultCount: Int,
    globalCatalogResultCount: Int,
    customResultCount: Int,
): Boolean = query.isNotBlank() &&
    searchSettled &&
    visibleCatalogResultCount == 0 &&
    globalCatalogResultCount == 0 &&
    customResultCount == 0

/** Internal (ER1f): la ficha del editor usa el mismo cálculo de imágenes que el catálogo. */
internal fun exerciseCatalogImageVariants(
    definitionId: String,
    catalogConfigurationId: String? = null,
    selectedImplementation: String? = null,
): List<ExerciseTechniqueImageVariant> {
    com.example.kpkn.data.exercises.ReviewedExerciseTechniqueImages
        .strengthImage(catalogConfigurationId)?.let { image ->
            // This image belongs only to the selected full configuration, including
            // grip/station details. It must not become another implement carousel page.
            return listOf(ExerciseTechniqueImageVariant(
                selectedImplementation ?: catalogConfigurationId!!.substringAfter("__"),
                image,
                "Técnica",
            ))
        }
    val variants = ExerciseTechniqueImageLookup.variants(definitionId)
    if (variants.isEmpty() || catalogConfigurationId == null) return variants

    val selectedImage = ExerciseTechniqueImageLookup.resolveImageResId(
        catalogDefinitionId = definitionId,
        exerciseDbId = null,
        exerciseId = definitionId,
        catalogConfigurationId = catalogConfigurationId,
        selectedImplementation = selectedImplementation,
    )
    if (selectedImage == null) return emptyList()
    val displayVariants = variants.map { variant ->
        if (variant.imageResId == selectedImage && variant.implementation == "default" &&
            selectedImplementation != null
        ) {
            // A single approved setup may use the legacy "default" key while the
            // catalog names its implement. Keep that image selectable in the pager.
            variant.copy(implementation = selectedImplementation)
        } else {
            variant
        }
    }
    // Folded cards can resolve a catalog configuration before an implement chip
    // is selected. Their first page must still depict that resolved configuration.
    return if (selectedImplementation == null) {
        displayVariants.sortedBy { it.imageResId != selectedImage }
    } else {
        displayVariants
    }
}

/**
 * An illustration must follow the catalog's current implement, never replace it.
 *
 * Returning null hides the carousel when that implement has no approved image yet.
 * In particular, this prevents the approved machine T-bar illustration from being
 * shown for, or silently switching, the separate landmine/T-bar configuration.
 */
internal fun selectedCatalogImageVariantIndex(
    variants: List<ExerciseTechniqueImageVariant>,
    selectedImplementation: String?,
): Int? {
    if (variants.isEmpty()) return null
    if (selectedImplementation == null) return 0
    return variants.indexOfFirst { it.implementation == selectedImplementation }
        .takeIf { it >= 0 }
}

/**
 * El implemento cuya imagen se enseña en la fila y en la ficha (LV5): el que la persona eligió; si no eligió ninguno, el de la
 * configuración que «Añadir» añadiría ([resolvedConfigurationId], la de por defecto mientras no haya elección). Nunca «la primera foto
 * de la lista»: el orden de las fotos es del archivo de imágenes y no tiene por qué coincidir con el material que dice la fila.
 * Nulo cuando la definición no tiene implemento (la lista de fotos solo trae la suya).
 */
internal fun catalogShownImplementation(
    definition: ExerciseDefinitionV2,
    selectedOptions: Map<String, String>,
    resolvedConfigurationId: String?,
): String? = selectedOptions["implement"]
    ?: definition.configurations.firstOrNull { it.id == resolvedConfigurationId }?.selectedOptions?.get("implement")

/**
 * The only runtime exercise picker. It deliberately has no legacy fallback:
 * while v2 is loading we show a stable loading surface, never the old catalog.
 *
 * SE6a: la cabecera (título, buscador y filtros) va arriba en todos los estados; debajo, la lista, y la isla de selección flota abajo.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ExercisePickerV2Catalog(
    repository: ExerciseCatalogRepositoryV2,
    query: String,
    onSearch: (String) -> Unit,
    editingExisting: Boolean,
    selectedExercisesIds: Set<String>,
    onSelect: (ExerciseMuscleInfo) -> Unit,
    onMultiSelect: (List<ExerciseMuscleInfo>) -> List<String>,
    onSelectionChange: (List<ExerciseMuscleInfo>) -> Unit,
    onOpenExerciseDetail: (String) -> Unit,
    onCreateSuperset: ((List<ExerciseMuscleInfo>) -> Unit)? = null,
    onCreateSupersetConfigured: ((List<ExerciseMuscleInfo>, CatalogSupersetConfig) -> Unit)? = null,
    isSupersetAddMode: Boolean = false,
    onDismiss: () -> Unit,
    initialCatalogDefinitionId: String? = null,
    initialCatalogConfigurationId: String? = null,
    opaqueSurface: Boolean = false,
    dismissAfterMultiSelect: Boolean = true,
    targetGroupName: String? = null,
    singleSelectionLabel: String? = null,
    replacement: CatalogReplacementContext? = null,
) {
    val state by repository.state.collectAsStateWithLifecycle()
    // El contenido listo puede salir de composición mientras se restaura/carga el catálogo.
    // Conserva su selección, el creador abierto y el borrador de rondas a través de esa transición.
    val readyStateHolder = rememberSaveableStateHolder()
    DisposableEffect(Unit) {
        val repairBenchmarkIoWindow =
            com.example.kpkn.screens.workout.RepairBenchmarkTrace.beginUiIoWindow("exercise_picker")
        onDispose {
            com.example.kpkn.screens.workout.RepairBenchmarkTrace.endUiIoWindow(repairBenchmarkIoWindow)
        }
    }
    val repairBenchmarkPickerRequestId = remember {
        com.example.kpkn.screens.workout.RepairBenchmarkTrace.pickerOpenRequested()
    }
    val repairBenchmarkSearchRequestId = remember { mutableStateOf(0L) }
    val repairBenchmarkLatestSearchQuery = remember { mutableStateOf(query) }
    val benchmarkOnSearch: (String) -> Unit = remember(
        onSearch,
        repairBenchmarkSearchRequestId,
        repairBenchmarkLatestSearchQuery,
    ) {
        { nextQuery ->
            repairBenchmarkLatestSearchQuery.value = nextQuery
            repairBenchmarkSearchRequestId.value =
                com.example.kpkn.screens.workout.RepairBenchmarkTrace.pickerSearchRequested()
            onSearch(nextQuery)
        }
    }
    val retryScope = rememberCoroutineScope()
    // The editor/live hosts can still use the shared glass fallback, while the
    // navigation destination is a real page: no sampled backdrop, blur or sheet
    // shape is allowed there.
    val glassHaze = if (opaqueSurface) null else LocalHazeState.current
    // Los filtros viven aquí y no en la lista: la cabecera los pinta también mientras carga o falla.
    var filterRegion by rememberSaveable { mutableStateOf<String?>(null) }
    var filterMuscle by rememberSaveable { mutableStateOf<String?>(null) }
    var muscleFilterExpanded by rememberSaveable { mutableStateOf(false) }

    // Al reemplazar (H1), la tarjeta fija «Reemplazando» y el filtro «Mismo músculo» salen del ejercicio actual.
    val replacingCard = remember(replacement, state, initialCatalogDefinitionId, initialCatalogConfigurationId) {
        if (replacement == null) {
            null
        } else {
            catalogReplacingCardModel(
                catalog = (state as? ExerciseCatalogStateV2.Ready)?.catalog,
                context = replacement,
                definitionId = initialCatalogDefinitionId,
                configurationId = initialCatalogConfigurationId,
            )
        }
    }
    val sameMuscleId = replacingCard?.mainMuscleId

    val catalogShape = RoundedCornerShape(KpknGlass.SheetCornerRadius)
    Box(
        modifier = if (opaqueSurface) {
            Modifier.fillMaxSize().background(Color.Black)
        } else {
            Modifier
                .fillMaxSize()
                .kpknGlassOrFallback(
                    hazeState = glassHaze,
                    shape = catalogShape,
                    additionalScrim = Color.Black.copy(alpha = 0.06f),
                )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (opaqueSurface) Modifier.statusBarsPadding() else Modifier)
                .padding(top = if (opaqueSurface) 4.dp else 12.dp),
        ) {
            CatalogListHeader(
                query = query,
                onQueryChange = benchmarkOnSearch,
                onBack = if (opaqueSurface) onDismiss else null,
                targetGroupName = targetGroupName,
                isReplacement = replacement != null,
                isSingleSelection = singleSelectionLabel != null && replacement == null,
                isSupersetAddMode = isSupersetAddMode,
                replacingCard = replacingCard,
                sameMuscleSelected = sameMuscleId != null && filterMuscle == sameMuscleId,
                onToggleSameMuscle = if (sameMuscleId != null) {
                    {
                        filterRegion = null
                        filterMuscle = if (filterMuscle == sameMuscleId) null else sameMuscleId
                    }
                } else {
                    null
                },
                filterRegion = filterRegion,
                filterMuscle = filterMuscle,
                muscleFilterExpanded = muscleFilterExpanded,
                muscleIds = CATALOG_FILTER_MUSCLE_IDS,
                onClearFilters = {
                    filterRegion = null
                    filterMuscle = null
                    muscleFilterExpanded = false
                },
                onToggleUpper = {
                    filterRegion = if (filterRegion == "UPPER") null else "UPPER"
                    filterMuscle = null
                },
                onToggleLower = {
                    filterRegion = if (filterRegion == "LOWER") null else "LOWER"
                    filterMuscle = null
                },
                onToggleMuscle = { muscleFilterExpanded = !muscleFilterExpanded },
                onToggleMuscleId = { muscleId ->
                    filterMuscle = if (filterMuscle == muscleId) null else muscleId
                },
            )
            Spacer(Modifier.height(12.dp))
            when (val current = state) {
                ExerciseCatalogStateV2.Loading -> CatalogListSkeleton(
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                is ExerciseCatalogStateV2.Error -> CatalogLoadError(
                    onRetry = { retryScope.launch { repository.load() } },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                is ExerciseCatalogStateV2.Ready -> readyStateHolder.SaveableStateProvider("catalog-ready") {
                    CatalogReadyContent(
                    catalog = current.catalog,
                    repository = repository,
                    query = query,
                    onSearch = benchmarkOnSearch,
                    benchmarkSearchRequestId = repairBenchmarkSearchRequestId.value,
                    benchmarkLatestRequestedQuery = repairBenchmarkLatestSearchQuery.value,
                    editingExisting = editingExisting,
                    singleSelectionLabel = singleSelectionLabel,
                    selectedExercisesIds = selectedExercisesIds,
                    onSelect = onSelect,
                    onMultiSelect = onMultiSelect,
                    onSelectionChange = onSelectionChange,
                    onOpenExerciseDetail = onOpenExerciseDetail,
                    onCreateSuperset = onCreateSuperset,
                    onCreateSupersetConfigured = onCreateSupersetConfigured,
                    isSupersetAddMode = isSupersetAddMode,
                    onDismiss = onDismiss,
                    initialCatalogDefinitionId = initialCatalogDefinitionId,
                    initialCatalogConfigurationId = initialCatalogConfigurationId,
                    dismissAfterMultiSelect = dismissAfterMultiSelect,
                    hazeState = glassHaze,
                    filterRegion = filterRegion,
                    filterMuscle = filterMuscle,
                    onClearFilters = {
                        filterRegion = null
                        filterMuscle = null
                        muscleFilterExpanded = false
                    },
                    benchmarkRequestId = repairBenchmarkPickerRequestId,
                    replacement = replacement,
                    )
                }
            }
        }
    }
}

/**
 * Lista del catálogo (SE6a): una fila por ejercicio ([CatalogExerciseRow]). Al tocarla se despliegan sus variantes bajo ella, o se abre
 * la ficha de hoy si no tiene. La isla de selección flota abajo cuando hay algo elegido y no hay teclado. La búsqueda, los filtros, la
 * selección y las llamadas son las de siempre.
 */
@OptIn(ExperimentalLayoutApi::class, FlowPreview::class, ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.CatalogReadyContent(
    catalog: ExerciseCatalogV2,
    repository: ExerciseCatalogRepositoryV2,
    query: String,
    onSearch: (String) -> Unit,
    editingExisting: Boolean,
    selectedExercisesIds: Set<String>,
    onSelect: (ExerciseMuscleInfo) -> Unit,
    onMultiSelect: (List<ExerciseMuscleInfo>) -> List<String>,
    onSelectionChange: (List<ExerciseMuscleInfo>) -> Unit,
    onOpenExerciseDetail: (String) -> Unit,
    onCreateSuperset: ((List<ExerciseMuscleInfo>) -> Unit)?,
    onCreateSupersetConfigured: ((List<ExerciseMuscleInfo>, CatalogSupersetConfig) -> Unit)? = null,
    isSupersetAddMode: Boolean = false,
    onDismiss: () -> Unit,
    initialCatalogDefinitionId: String?,
    initialCatalogConfigurationId: String?,
    dismissAfterMultiSelect: Boolean,
    hazeState: HazeState?,
    filterRegion: String?,
    filterMuscle: String?,
    onClearFilters: () -> Unit,
    benchmarkRequestId: Long,
    benchmarkSearchRequestId: Long,
    benchmarkLatestRequestedQuery: String,
    singleSelectionLabel: String? = null,
    replacement: CatalogReplacementContext? = null,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val reducedMotion = wizardReducedMotion()
    val imeVisible = WindowInsets.isImeVisible
    val customExercises by CustomExerciseRepository.customExercises.collectAsStateWithLifecycle()
    val singleChoice = singleSelectionLabel != null && replacement == null
    val confirmSelection = replacement != null || singleChoice
    var replacementSelectionIds by rememberSaveable { mutableStateOf<List<String>?>(null) }
    val suggestions by produceState<List<com.example.kpkn.domain.training.SwapOption>>(emptyList(), catalog, replacement, initialCatalogConfigurationId) {
        value = if(replacement == null) emptyList() else withContext(Dispatchers.Default) {
            val target = replacement.exercise ?: initialCatalogConfigurationId?.takeIf { it.isNotBlank() }?.let {
                com.example.kpkn.data.models.Exercise(id="replacement-preview",name=replacement.exerciseName.orEmpty(),catalogConfigurationId=it)
            }
            replacementSuggestions(target,replacement.availability,replacement.avoided,catalog,excludedConfigurationIds = replacement.excludedConfigurationIds)
        }
    }
    val projectionCache = remember(catalog) {
        object : LinkedHashMap<CatalogDefinitionFilterKey, CatalogDefinitionProjection>(8, 0.75f, true) {}
    }
    val projectionKey = remember(filterRegion, filterMuscle) {
        CatalogDefinitionFilterKey(region = filterRegion, muscle = filterMuscle)
    }
    val catalogProjection by produceState<CatalogDefinitionProjection?>(
        initialValue = projectionCache[projectionKey],
        catalog,
        projectionKey,
        projectionCache,
    ) {
        value = projectionCache[projectionKey] ?: withContext(Dispatchers.Default) {
            prepareCatalogDefinitionProjection(
                catalog = catalog,
                filterRegion = projectionKey.region,
                filterMuscle = projectionKey.muscle,
            )
        }.also { prepared ->
            projectionCache[projectionKey] = prepared
            while (projectionCache.size > 8) {
                projectionCache.remove(projectionCache.keys.first())
            }
        }
    }
    val definitionsById = catalogProjection?.definitionsById.orEmpty()
    val searchFilters = remember(filterRegion, filterMuscle) {
        ExerciseSearchFiltersV2(
            bodyRegions = filterRegion?.let { setOf(ExerciseBodyRegionV2.valueOf(it)) }.orEmpty(),
            muscleIds = filterMuscle?.let { setOf(it) }.orEmpty(),
        )
    }
    // Debounced search: one fuzzy pass per 75 ms pause on Dispatchers.Default
    // instead of a synchronous stemming pass on the main thread per keystroke.
    // Keep the query that produced the hits alongside them; otherwise a new
    // keystroke can render stale cards and the create prompt before the search
    // for the new text has completed.
    val currentQuery by rememberUpdatedState(query)
    val searchState by produceState<CatalogSearchResultState>(
        initialValue = CatalogSearchResultState(),
        repository,
        searchFilters,
    ) {
        snapshotFlow { currentQuery to searchFilters }
            .debounce(75)
            .collectLatest { (committedQuery, committedFilters) ->
                if (committedQuery.isBlank()) {
                    value = CatalogSearchResultState(
                        committedQuery = committedQuery,
                        committedFilters = committedFilters,
                        isSettled = true,
                    )
                } else {
                    val result = withContext(Dispatchers.Default) {
                        repository.searchResults(committedQuery, committedFilters)
                    }
                    // collectLatest cancels superseded work; this final guard
                    // also prevents a completed calculation from publishing
                    // after the query or filter changed during a non-cancellable section.
                    if (currentQuery == committedQuery && searchFilters == committedFilters) {
                        value = CatalogSearchResultState(
                            committedQuery = committedQuery,
                            committedFilters = committedFilters,
                            filteredHits = result.filteredHits,
                            globalHits = result.globalHits,
                            isSettled = true,
                        )
                    }
                }
            }
    }
    val searchSettled = catalogProjection != null && (
        query.isBlank() || catalogSearchResultsAreCurrent(
            query = query,
            committedQuery = searchState.committedQuery,
            isSettled = searchState.isSettled,
            filters = searchFilters,
            committedFilters = searchState.committedFilters,
        )
    )
    val searchHits = if (searchSettled) searchState.filteredHits else emptyList()
    val globalSearchHits = if (searchSettled) searchState.globalHits else emptyList()
    var lastStableDefinitions by remember { mutableStateOf<List<ExerciseDefinitionV2>>(emptyList()) }
    val visibleDefinitions = visibleDefinitionsForQuery(
        catalog = catalog,
        query = query,
        searchSettled = searchSettled,
        searchHits = searchHits,
        filterRegion = filterRegion,
        filterMuscle = filterMuscle,
        definitionsById = definitionsById,
        previousStable = lastStableDefinitions,
        blankQueryDefinitions = catalogProjection?.blankQueryDefinitions.orEmpty(),
    )
    val customImplementVariantsByDefinition = remember(customExercises) {
        customExercises
            .filter { !it.customImplementLabel.isNullOrBlank() && !it.creationReference?.definitionId.isNullOrBlank() }
            .groupBy { it.creationReference!!.definitionId }
    }
    val customImplementVariantsById = remember(customExercises) {
        customExercises
            .filter { !it.customImplementLabel.isNullOrBlank() && !it.creationReference?.definitionId.isNullOrBlank() }
            .associateBy { it.id.lowercase() }
    }
    val standaloneCustomExercises = remember(customExercises) {
        customExercises.filter { it.customImplementLabel.isNullOrBlank() || it.creationReference?.definitionId.isNullOrBlank() }
    }
    // Al reemplazar, la lista arranca con el ejercicio actual y los de su patrón (LV5). Una búsqueda manda: su orden es el de relevancia.
    val effectiveInitialDefId = remember(initialCatalogDefinitionId, replacement, customImplementVariantsById) {
        initialCatalogDefinitionId ?: replacement?.exercise?.let { ex ->
            listOfNotNull(ex.exerciseDbId, ex.exerciseId, ex.canonicalExerciseId)
                .firstNotNullOfOrNull { id -> customImplementVariantsById[id.lowercase()]?.creationReference?.definitionId }
        }
    }
    val effectiveInitialConfigId = remember(initialCatalogConfigurationId, replacement, customImplementVariantsById) {
        initialCatalogConfigurationId ?: replacement?.exercise?.let { ex ->
            listOfNotNull(ex.exerciseDbId, ex.exerciseId, ex.canonicalExerciseId)
                .firstNotNullOfOrNull { id -> customImplementVariantsById[id.lowercase()]?.creationReference?.configurationId }
        }
    }
    val replacementAnchor = remember(replacement != null, definitionsById, effectiveInitialDefId, effectiveInitialConfigId) {
        if (replacement == null) {
            null
        } else {
            catalogReplacementAnchorFor(definitionsById, effectiveInitialDefId, effectiveInitialConfigId)
        }
    }
    val orderedByReplacement = replacementAnchor != null && query.isBlank()
    val normalizedCustomQuery = remember(query) { ExerciseMatchLexicon.normalize(query) }
    val baseDefinitions = remember(visibleDefinitions, replacementAnchor, orderedByReplacement) {
        if (orderedByReplacement) orderDefinitionsForReplacement(visibleDefinitions, replacementAnchor) else visibleDefinitions
    }
    val definitions = remember(baseDefinitions, normalizedCustomQuery, customImplementVariantsByDefinition, definitionsById) {
        if (normalizedCustomQuery.isBlank()) {
            baseDefinitions
        } else {
            val extra = customImplementVariantsByDefinition.entries
                .filter { (_, variants) ->
                    variants.any { variant ->
                        val label = variant.customImplementLabel ?: variant.equipment.orEmpty()
                        ExerciseMatchLexicon.normalize(label).contains(normalizedCustomQuery)
                    }
                }
                .mapNotNull { (defId, _) -> definitionsById[defId] }
            (baseDefinitions + extra).distinctBy { it.id }
        }
    }
    LaunchedEffect(catalogProjection, visibleDefinitions, searchSettled, query) {
        if (searchSettled || query.isBlank()) lastStableDefinitions = visibleDefinitions
    }
    val initialDraftByDefinition = remember(
        catalog,
        catalogProjection,
        initialCatalogDefinitionId,
        initialCatalogConfigurationId,
        selectedExercisesIds,
        replacementSelectionIds,
    ) {
        val savedConfigurationIds = listOfNotNull(initialCatalogConfigurationId) + selectedExercisesIds + replacementSelectionIds.orEmpty()
        val restoredChoices = savedConfigurationIds.mapNotNull { id ->
            val chosenDefinition = definitionsById.values.firstOrNull { candidate -> candidate.configurations.any { it.id == id } }
                ?: return@mapNotNull null
            chosenDefinition.id to chosenDefinition.configurations.first { it.id == id }.selectedOptions
        }.toMap()
        restoredChoices
    }
    val draftByDefinition = rememberSaveable { mutableStateOf(initialDraftByDefinition) }
    LaunchedEffect(initialDraftByDefinition) {
        draftByDefinition.value = initialDraftByDefinition + draftByDefinition.value
    }
    val initialExplicitConfigurationByDefinition = remember(catalog, initialCatalogConfigurationId, selectedExercisesIds, replacementSelectionIds) {
        val configurationIds = listOfNotNull(initialCatalogConfigurationId) + selectedExercisesIds + replacementSelectionIds.orEmpty()
        buildMap {
            configurationIds.forEach { configurationId ->
                val definition = catalog.families.asSequence().flatMap { it.definitions.asSequence() }
                    .firstOrNull { candidate -> candidate.configurations.any { it.id == configurationId } }
                    ?: return@forEach
                if (definition.optionAxes.isEmpty() && definition.configurations.size > 1) {
                    put(definition.id, configurationId)
                }
            }
        }
    }
    val explicitConfigurationByDefinition = rememberSaveable { mutableStateOf(initialExplicitConfigurationByDefinition) }
    LaunchedEffect(initialExplicitConfigurationByDefinition) {
        explicitConfigurationByDefinition.value = initialExplicitConfigurationByDefinition + explicitConfigurationByDefinition.value
    }
    var addingVariantDefinitionId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeSelectionKeyByDefinition = rememberSaveable { mutableStateOf<Map<String, String>>(emptyMap()) }
    // La búsqueda puede sugerir una configuración y mostrar sus términos de
    // coincidencia, pero nunca convierte esos ejes en una elección. Solo los
    // chips tocados por la persona o una configuración inicial de edición
    // forman parte de `draftByDefinition`; por eso cambiar o limpiar la query
    // conserva las elecciones explícitas sin confirmar sugerencias.
    // Chips del título: las opciones coincidentes de la búsqueda, de-duplicadas
    // y solo las más específicas (ej. "Polea Baja" y no "Polea" + "Polea Baja").
    val searchMatchChips = remember(searchHits, definitionsById) {
        searchHits.mapNotNull { hit ->
            val def = definitionsById[hit.definitionId] ?: return@mapNotNull null
            val cfgId = hit.suggestedConfigurationId ?: return@mapNotNull null
            val cfg = def.configurations.firstOrNull { it.id == cfgId } ?: return@mapNotNull null
            def.id to searchMatchChipLabels(cfg, def)
        }.toMap()
    }
    val selectedRows = remember {
        // neverEqualPolicy: reordenar el LinkedHashMap produce un mapa igual
        // (la igualdad de Maps ignora el orden), y sin esto Compose no
        // recompondría y el reorden no se vería.
        mutableStateOf(
            restoreSelectedCatalogRows(
                catalog = catalog,
                definitionsById = definitionsById,
                selectedIds = if (confirmSelection) replacementSelectionIds ?: selectedExercisesIds else selectedExercisesIds,
                previous = emptyMap(),
                draftByDefinition = initialDraftByDefinition,
                initialCatalogDefinitionId = initialCatalogDefinitionId,
                initialCatalogConfigurationId = initialCatalogConfigurationId,
                customExercises = customExercises,
            ),
            neverEqualPolicy(),
        )
    }
    LaunchedEffect(catalog, catalogProjection, selectedExercisesIds, customExercises, replacementSelectionIds) {
        val next = restoreSelectedCatalogRows(
            catalog = catalog,
            definitionsById = definitionsById,
            selectedIds = if (confirmSelection) replacementSelectionIds ?: selectedExercisesIds else selectedExercisesIds,
            previous = selectedRows.value,
            draftByDefinition = draftByDefinition.value,
            initialCatalogDefinitionId = initialCatalogDefinitionId,
            initialCatalogConfigurationId = initialCatalogConfigurationId,
            customExercises = customExercises,
        )
        val restored = if (confirmSelection) {
            next.values.associateBy { it.catalogDefinitionId ?: it.id }
        } else next
        if (restored != selectedRows.value) {
            selectedRows.value = restored
        }
    }
    var lastConfirmedMultiSelection by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(selectedRows.value) {
        if (lastConfirmedMultiSelection != catalogSelectionFingerprint(selectedRows.value.values.toList())) {
            lastConfirmedMultiSelection = null
        }
    }
    var selectedListExpanded by rememberSaveable { mutableStateOf(false) }
    // Solo se pliega cuando la persona vacía la selección; al recrear la actividad la selección puede estar vacía un instante
    // mientras se restaura y no debe perder la lista desplegada.
    var hadSelection by remember { mutableStateOf(selectedRows.value.isNotEmpty()) }
    LaunchedEffect(selectedRows.value.isEmpty()) {
        if (selectedRows.value.isEmpty()) {
            if (hadSelection) selectedListExpanded = false
        } else {
            hadSelection = true
        }
    }
    // La ficha de hoy (expandedDefinitionId) y las variantes desplegadas bajo la fila (variantsDefinitionId) son estados distintos.
    // La ficha nunca se abre sola (LV5): al reemplazar, el ejercicio actual ya encabeza la lista y su ficha queda a un toque. Antes
    // arrancaba en el ejercicio actual y «Reemplazar» caía en su ficha en vez de en el catálogo.
    var expandedDefinitionId by rememberSaveable { mutableStateOf<String?>(null) }
    var variantsDefinitionId by rememberSaveable { mutableStateOf<String?>(null) }
    var missingPromptDefinitionId by rememberSaveable { mutableStateOf<String?>(null) }
    var showSupersetConfigurator by rememberSaveable { mutableStateOf(false) }
    val editingCustomExercise = remember { mutableStateOf<ExerciseMuscleInfo?>(null) }
    val deletingCustomExercise = remember { mutableStateOf<ExerciseMuscleInfo?>(null) }
    var customImplementTargetDef by remember { mutableStateOf<ExerciseDefinitionV2?>(null) }
    val selectCustomImplementVariant: (ExerciseDefinitionV2, ExerciseMuscleInfo) -> Unit = { definition, variant ->
        val existingSelections = selectedRows.value.entries.filter {
            it.value.catalogDefinitionId == definition.id || it.value.creationReference?.definitionId == definition.id
        }
        val replaceKey = activeSelectionKeyByDefinition.value[definition.id]
            ?.takeIf { it in selectedRows.value }
            ?: existingSelections.lastOrNull()?.key
        if (addingVariantDefinitionId == definition.id) {
            val next = replaceOrAddCatalogSelection(selectedRows.value, null, variant)
            if (next != selectedRows.value) {
                selectedRows.value = next
                activeSelectionKeyByDefinition.value = activeSelectionKeyByDefinition.value + (definition.id to variant.id)
                addingVariantDefinitionId = null
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectionChange(next.values.toList())
            }
        } else if (confirmSelection) {
            selectedRows.value = mapOf(definition.id to variant)
            replacementSelectionIds = listOf(variant.id)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelectionChange(listOf(variant))
        } else if (editingExisting) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelect(variant)
        } else {
            val next = replaceOrAddCatalogSelection(selectedRows.value, replaceKey, variant)
            if (next != selectedRows.value) {
                selectedRows.value = next
                activeSelectionKeyByDefinition.value = activeSelectionKeyByDefinition.value + (definition.id to variant.id)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectionChange(next.values.toList())
            }
        }
    }
    val visibleCustomExercises = remember(standaloneCustomExercises, normalizedCustomQuery) {
        standaloneCustomExercises.filter {
            normalizedCustomQuery.isBlank() || listOf(it.name, it.id, it.alias.orEmpty()).any { value ->
                ExerciseMatchLexicon.normalize(value).contains(normalizedCustomQuery)
            }
        }
    }
    val mobilityPickerEnabled = !editingExisting
    val mobilityResults = remember(query, filterRegion, filterMuscle, mobilityPickerEnabled) {
        if (!mobilityPickerEnabled) emptyList() else MobilityExerciseCatalog.searchMobility(query)
            .filter { movement ->
                val regionMatches = when (filterRegion) {
                    null -> true
                    "UPPER" -> movement.bodyRegion.lowercase() in setOf("neck", "shoulder", "scapula", "upper", "back", "chest", "arm", "elbow", "wrist", "spine", "thoracic", "thoracic_spine")
                    "LOWER" -> movement.bodyRegion.lowercase() in setOf("hip", "pelvis", "leg", "knee", "ankle", "foot", "lower", "glute", "glutes")
                    "CORE" -> movement.bodyRegion.lowercase() in setOf("core", "trunk", "lumbar", "lower_back")
                    else -> true
                }
                regionMatches && (filterMuscle == null || filterMuscle in movement.targetMuscles)
            }
    }

    val creatorFocusManager = LocalFocusManager.current
    val creatingCustomQuery = rememberSaveable { mutableStateOf<String?>(null) }
    fun finishCreatedSelection(info: ExerciseMuscleInfo) {
        if (confirmSelection) {
            selectedRows.value = mapOf(info.id to info)
            replacementSelectionIds = listOf(info.id)
            onSelectionChange(listOf(info))
        } else if (editingExisting) {
            onSelect(info)
        } else {
            selectedRows.value = selectedRows.value + (info.id to info)
            onSelectionChange(selectedRows.value.values.toList())
        }
        creatingCustomQuery.value = null
        onSearch("")
    }
    creatingCustomQuery.value?.let { seedName ->
      KpknPortal {
        SmartExerciseCreatePage(initialName = seedName,
            onSave = ::finishCreatedSelection,
            onUseCandidate = { candidate ->
                val exact = candidate.configurationId?.let { configuration ->
                    catalog.toLegacySelection(ExerciseSelectionV2(candidate.definitionId, configuration, catalog.catalogRevision))
                }
                if (exact != null) finishCreatedSelection(exact) else {
                    // Una semejanza sin configuración exacta se revisa en el catálogo, nunca se materializa por defecto.
                    creatingCustomQuery.value = null
                    onClearFilters()
                    onSearch(candidate.name)
                    expandedDefinitionId = candidate.definitionId
                }
            },
            onClose = { creatingCustomQuery.value = null })
      }
        return
    }
    val editing = editingCustomExercise.value
    if (editing != null) {
      KpknPortal {
        SmartExerciseEditorPage(
            exercise = editing,
            onSave = { saved ->
                val wasSelected = selectedRows.value.containsKey(saved.id)
                val next = if (wasSelected) selectedRows.value + (saved.id to saved) else selectedRows.value
                selectedRows.value = next
                if (wasSelected) onSelectionChange(next.values.toList())
                editingCustomExercise.value = null
            },
            onClose = { editingCustomExercise.value = null },
        )
      }
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(searchHits) {
        if (query.isNotBlank()) listState.scrollToItem(0)
    }

    var bottomPanelHeight by remember { mutableStateOf(120) }
    val density = LocalDensity.current

    LaunchedEffect(expandedDefinitionId, definitions, visibleCustomExercises, bottomPanelHeight) {
        val targetId = expandedDefinitionId ?: return@LaunchedEffect
        val customOffset = if (visibleCustomExercises.isNotEmpty()) visibleCustomExercises.size + 1 else 0
        val indexInDefinitions = definitions.indexOfFirst { it.id == targetId }
        if (indexInDefinitions < 0) return@LaunchedEffect
        val targetIndex = 1 + customOffset + indexInDefinitions
        // Keep the expanded card header below the fixed catalog header. A
        // size-based centering pass can place the title behind that header as
        // soon as the card contains a medium-sized image and long accordions.
        listState.scrollToItem(targetIndex, scrollOffset = -8)
    }

    // La isla solo con algo elegido, fuera de la edición de una sola pieza y sin teclado abierto.
    val showIsland = replacement == null && !editingExisting && !singleChoice && selectedRows.value.isNotEmpty() && !imeVisible
    // Al reemplazar (H1), la barra con la nota y el botón va siempre, salvo con el teclado abierto.
    fun selectReplacement(definitionId: String, info: ExerciseMuscleInfo) {
        if (!isValidPendingCatalogSelection(catalog, info)) return
        selectedRows.value = mapOf(definitionId to info)
        replacementSelectionIds = listOf(info.id)
        onSelectionChange(listOf(info))
    }
    val showReplaceBar = replacement != null && !imeVisible
    val showChoiceBar = singleChoice && !imeVisible
    val validatedSelectionRows = remember(catalog, selectedRows.value) {
        selectedRows.value.filterValues { isValidPendingCatalogSelection(catalog, it) }
    }
    val allPendingSelectionsValid = validatedSelectionRows.size == selectedRows.value.size
    CatalogPickerViewport {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().drawWithContent {
                drawContent()
                com.example.kpkn.screens.workout.RepairBenchmarkTrace.pickerResultsDrawn(
                    requestId = benchmarkRequestId,
                    definitionCount = definitions.size,
                    searchSettled = searchSettled,
                )
                com.example.kpkn.screens.workout.RepairBenchmarkTrace.pickerSearchResultsDrawn(
                    requestId = benchmarkSearchRequestId,
                    query = query,
                    latestRequestedQuery = benchmarkLatestRequestedQuery,
                    committedQuery = searchState.committedQuery,
                    projectionReady = catalogProjection != null,
                    isSettled = searchState.isSettled,
                    resultCount = definitions.size + visibleCustomExercises.size + mobilityResults.size,
                )
            },
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 4.dp,
                end = 16.dp,
                bottom = if (showIsland || showReplaceBar || showChoiceBar) with(density) { bottomPanelHeight.toDp() } + 8.dp else 16.dp,
            ),
        ) {
            item("result-count") {
                Text(
                    when {
                        query.isNotBlank() -> "Resultados para «$query»"
                        orderedByReplacement -> "Primero los más parecidos al ejercicio actual"
                        else -> "Todos los ejercicios"
                    },
                    color = WizardColors.textMuted,
                    style = KpknType.caption,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            if(replacement != null && query.isBlank() && suggestions.isNotEmpty()) {
                item("replacement-suggestions") {
                    ExerciseSwapSuggestions(suggestions,selectedRows.value.values.firstOrNull()?.catalogConfigurationId,{ configId ->
                        val definition = catalog.families.flatMap { it.definitions }.firstOrNull { def -> def.configurations.any { it.id == configId } }
                        if(definition != null) {
                            val config = definition.configurations.first { it.id == configId }
                            val info = exactInfo(catalog,definition,configId)
                            if(info != null) {
                                draftByDefinition.value = draftByDefinition.value + (definition.id to config.selectedOptions)
                                selectReplacement(definition.id,info)
                            }
                        }
                    })
                }
            }
            if (visibleCustomExercises.isNotEmpty()) {
                item("custom-heading") {
                    Text(
                        "Ejercicios personalizados",
                        color = WizardColors.textMuted,
                        style = KpknType.caption,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                }
                items(visibleCustomExercises, key = { "custom:" + it.id }, contentType = { "custom" }) { custom ->
                    CatalogCustomExerciseItem(
                        exercise = custom,
                        selected = custom.id in selectedRows.value,
                        selectionOrder = selectedRows.value.keys.indexOf(custom.id).takeIf { it >= 0 }?.plus(1)
                            ?.takeUnless { confirmSelection },
                        // Al reemplazar (H1) un ejercicio propio se elige como cualquier otro candidato y se confirma abajo.
                        editingExisting = editingExisting && !confirmSelection,
                        onSelect = { onSelect(custom) },
                        onToggle = {
                            val next: Map<String, ExerciseMuscleInfo> = when {
                                confirmSelection ->
                                    if (custom.id in selectedRows.value) emptyMap() else mapOf(custom.id to custom)
                                custom.id in selectedRows.value -> selectedRows.value - custom.id
                                else -> selectedRows.value + (custom.id to custom)
                            }
                            selectedRows.value = next
                            if (confirmSelection) replacementSelectionIds = next.values.map { it.id }
                            onSelectionChange(next.values.toList())
                        },
                        onEdit = { editingCustomExercise.value = custom },
                        onDelete = { deletingCustomExercise.value = custom },
                    )
                }
            }

            if (catalogProjection == null) {
                item("loading-results") {
                    CatalogListSkeleton(rows = 5)
                }
            } else {
                items(definitions, key = { it.id }, contentType = { "catalog-def" }) { definition ->
                    val hasOptions = definition.optionAxes.isNotEmpty()
                    val hasExplicitDraft = draftByDefinition.value.containsKey(definition.id)
                    // Sin seleccion explicita, el draft parte VACIO para que el panel
                    // expandido muestre TODOS los implementos del primer eje. Si se
                    // usara el default (maquina), los demas chips quedarian
                    // incompatibles y el filtro del UI los ocultaria.
                    val selectedOptions = if (hasExplicitDraft) {
                        draftByDefinition.value[definition.id].orEmpty()
                    } else {
                        emptyMap()
                    }
                    // Memoized: typing, selection and expansion recompose every visible
                    // card; without remember this matcher would re-run for all of them.
                    val compatibility = remember(repository, definition.id, selectedOptions) {
                        repository.compatibility(definition.id, selectedOptions)
                    }
                    val explicitConfigurationId = explicitConfigurationByDefinition.value[definition.id]
                    val selectedConfigurationId = exactCatalogConfigurationId(
                        definition,
                        selectedOptions,
                        explicitConfigurationId,
                    )
                    val axesComplete = selectedConfigurationId != null
                    val customVariantsForDef = customImplementVariantsByDefinition[definition.id].orEmpty()
                    val existingSelections = selectedRows.value.entries.filter {
                        it.value.catalogDefinitionId == definition.id || it.value.creationReference?.definitionId == definition.id
                    }
                    val existingSelection = existingSelections.lastOrNull()?.value
                    val selectedCustomVariant = existingSelections
                        .map { it.value }
                        .firstOrNull { !it.customImplementLabel.isNullOrBlank() }
                    val hasCommittedChoice = hasExplicitDraft || explicitConfigurationId != null || existingSelection != null
                    val resolvedConfigurationId = when {
                        selectedCustomVariant != null -> null
                        selectedConfigurationId != null && hasCommittedChoice -> selectedConfigurationId
                        hasExplicitDraft -> null
                        else -> existingSelection?.catalogConfigurationId
                    }
                    val effectiveConfiguration = definition.configurations.firstOrNull { it.id == resolvedConfigurationId }
                    // In a partial draft, only the axes the user tapped are shown as selected.
                    val effectiveSelectedOptions = if (hasOptions && !axesComplete) selectedOptions
                        else effectiveConfiguration?.selectedOptions ?: selectedOptions
                    val effectiveExerciseInfo = remember(catalog, definition.id, resolvedConfigurationId) {
                        exactInfo(catalog, definition, resolvedConfigurationId)
                    }
                    val isSelected = selectedCustomVariant != null ||
                        definition.id in selectedRows.value ||
                        selectedConfigurationId?.let { it in selectedRows.value } == true ||
                        effectiveExerciseInfo?.id?.let { it in selectedRows.value } == true ||
                        selectedRows.value.values.any { info ->
                            info.catalogDefinitionId == definition.id &&
                                (info.catalogConfigurationId == resolvedConfigurationId || info.id == resolvedConfigurationId)
                        }
                    val isExpanded = expandedDefinitionId == definition.id
                    val previewConfiguration = effectiveConfiguration
                        ?: definition.configurations.firstOrNull { it.id == definition.defaultConfigurationId }
                        ?: definition.configurations.firstOrNull()
                    val shownMuscles = effectiveConfiguration?.profile?.primaryMuscles.orEmpty()
                    val selectedImplementation = effectiveSelectedOptions["implement"]
                    val shownImplementation = catalogShownImplementation(definition, effectiveSelectedOptions, resolvedConfigurationId)
                    val imageVariants = remember(definition.id, resolvedConfigurationId, shownImplementation, effectiveSelectedOptions) {
                        val baseVariants = exerciseCatalogImageVariants(
                            definitionId = definition.id,
                            catalogConfigurationId = resolvedConfigurationId,
                            selectedImplementation = shownImplementation,
                        )
                        val representativeResId = ExerciseTechniqueImageLookup.resolveRepresentativeImageResId(
                            definition = definition,
                            selectedOptions = effectiveSelectedOptions,
                            resolvedConfigurationId = resolvedConfigurationId,
                        )
                        val matchingVariants = if (baseVariants.isNotEmpty() &&
                            (shownImplementation == null || selectedCatalogImageVariantIndex(baseVariants, shownImplementation) != null)
                        ) {
                            baseVariants
                        } else {
                            representativeResId?.let { repResId ->
                                listOf(
                                    ExerciseTechniqueImageVariant(
                                        implementation = shownImplementation ?: "default",
                                        imageResId = repResId,
                                        label = "Técnica",
                                    ),
                                )
                            } ?: baseVariants
                        }
                        if (representativeResId != null && matchingVariants.firstOrNull()?.imageResId != representativeResId) {
                            val existingIdx = matchingVariants.indexOfFirst { it.imageResId == representativeResId }
                            if (existingIdx >= 0) {
                                listOf(matchingVariants[existingIdx]) + matchingVariants.filterIndexed { i, _ -> i != existingIdx }
                            } else {
                                listOf(
                                    ExerciseTechniqueImageVariant(
                                        implementation = shownImplementation ?: "default",
                                        imageResId = representativeResId,
                                        label = "Técnica",
                                    ),
                                ) + matchingVariants
                            }
                        } else {
                            matchingVariants
                        }
                    }
                    val firstAxis = definition.optionAxes.firstOrNull()
                    val variantValues = remember(definition, firstAxis) {
                        if (firstAxis == null) emptyList()
                        else definition.configurations
                            .mapNotNull { it.selectedOptions[firstAxis] }
                            .distinct()
                    }
                    val explicitChoices = remember(definition) { explicitConfigurationChoices(definition) }
                    val selectOption: (axis: String, value: String) -> Unit = select@{ axis, value ->
                        if (axis == "configuration") {
                            val choice = explicitChoices.firstOrNull { it.id == value } ?: return@select
                            explicitConfigurationByDefinition.value = explicitConfigurationByDefinition.value + (definition.id to choice.id)
                            val info = exactInfo(catalog, definition, choice.id) ?: return@select
                            val replaceKey = activeSelectionKeyByDefinition.value[definition.id]
                                ?.takeIf { it in selectedRows.value }
                                ?: existingSelections.lastOrNull()?.key
                            if (addingVariantDefinitionId == definition.id) {
                                val next = replaceOrAddCatalogSelection(selectedRows.value, null, info)
                                if (next != selectedRows.value) {
                                    selectedRows.value = next
                                    activeSelectionKeyByDefinition.value = activeSelectionKeyByDefinition.value +
                                        (definition.id to (info.catalogConfigurationId ?: info.id))
                                    addingVariantDefinitionId = null
                                    onSelectionChange(next.values.toList())
                                }
                            } else if (confirmSelection) {
                                selectedRows.value = mapOf(definition.id to info)
                                replacementSelectionIds = listOf(info.id)
                                onSelectionChange(listOf(info))
                            } else if (editingExisting) {
                                onSelect(info)
                            } else if (replaceKey != null) {
                                val next = replaceOrAddCatalogSelection(selectedRows.value, replaceKey, info)
                                selectedRows.value = next
                                activeSelectionKeyByDefinition.value = activeSelectionKeyByDefinition.value +
                                    (definition.id to (info.catalogConfigurationId ?: info.id))
                                onSelectionChange(next.values.toList())
                            }
                            return@select
                        }
                        if (axis == "implement" && value.equals("default", ignoreCase = true)) return@select
                        val newDraft = draftAfterAxisSelection(
                            definition = definition,
                            selectedOptions = selectedOptions,
                            axis = axis,
                            value = value,
                        )
                        draftByDefinition.value = draftByDefinition.value + (definition.id to newDraft)
                        val nextConfigId = exactCatalogConfigurationId(definition, newDraft)
                        if (nextConfigId != null) {
                            missingPromptDefinitionId = null
                            val info = exactInfo(catalog, definition, nextConfigId)
                            if (info != null) {
                                if (addingVariantDefinitionId == definition.id) {
                                    val next = replaceOrAddCatalogSelection(selectedRows.value, null, info)
                                    if (next != selectedRows.value) {
                                        selectedRows.value = next
                                        activeSelectionKeyByDefinition.value = activeSelectionKeyByDefinition.value +
                                            (definition.id to (info.catalogConfigurationId ?: info.id))
                                        addingVariantDefinitionId = null
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectionChange(next.values.toList())
                                    }
                                } else if (confirmSelection) {
                                    selectedRows.value = mapOf(definition.id to info)
                                    replacementSelectionIds = listOf(info.id)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectionChange(listOf(info))
                                } else if (editingExisting) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(info)
                                } else {
                                    val replacementKey = activeSelectionKeyByDefinition.value[definition.id]
                                        ?.takeIf { it in selectedRows.value }
                                        ?: existingSelections.lastOrNull()?.key
                                    val next = replaceOrAddCatalogSelection(selectedRows.value, replacementKey, info)
                                    if (next != selectedRows.value) {
                                        selectedRows.value = next
                                        activeSelectionKeyByDefinition.value = activeSelectionKeyByDefinition.value +
                                            (definition.id to (info.catalogConfigurationId ?: info.id))
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectionChange(next.values.toList())
                                    }
                                }
                            }
                        }
                    }
                    // El círculo y el botón de la ficha hacen lo mismo: quitar si ya está elegido, añadir si no.
                    val toggleSelection: () -> Unit = {
                        if (isSelected) {
                            val next = selectedRows.value.filter { (key, info) ->
                                key != definition.id && key != resolvedConfigurationId &&
                                    key != selectedCustomVariant?.id &&
                                    info.creationReference?.definitionId != definition.id &&
                                    !(info.catalogDefinitionId == definition.id && info.catalogConfigurationId == resolvedConfigurationId)
                            }
                            selectedRows.value = next
                            activeSelectionKeyByDefinition.value = activeSelectionKeyByDefinition.value.filterValues { it in next }
                            if (confirmSelection) replacementSelectionIds = next.values.map { it.id }
                            onSelectionChange(next.values.toList())
                        } else if (!axesComplete) {
                            variantsDefinitionId = definition.id
                            missingPromptDefinitionId = definition.id
                            if (variantValues.isEmpty()) expandedDefinitionId = definition.id
                        } else {
                            val info = exactInfo(catalog, definition, selectedConfigurationId)
                            if (info != null) {
                                if (confirmSelection) {
                                    // Al reemplazar (H1) se elige uno y se confirma abajo: el círculo no reemplaza de golpe.
                                    selectedRows.value = mapOf(definition.id to info)
                                    replacementSelectionIds = listOf(info.id)
                                    onSelectionChange(listOf(info))
                                } else if (editingExisting) {
                                    onSelect(info)
                                } else {
                                    val existingKey = activeSelectionKeyByDefinition.value[definition.id]
                                        ?.takeIf { it in selectedRows.value }
                                        ?: existingSelections.lastOrNull()?.key
                                    val next = if (addingVariantDefinitionId == definition.id) {
                                        replaceOrAddCatalogSelection(selectedRows.value, null, info)
                                    } else if (existingKey != null) {
                                        replaceOrAddCatalogSelection(selectedRows.value, existingKey, info)
                                    } else {
                                        replaceOrAddCatalogSelection(selectedRows.value, null, info)
                                    }
                                    selectedRows.value = next
                                    activeSelectionKeyByDefinition.value = activeSelectionKeyByDefinition.value +
                                        (definition.id to (info.catalogConfigurationId ?: info.id))
                                    addingVariantDefinitionId = null
                                    onSelectionChange(next.values.toList())
                                }
                            }
                        }
                    }
                    val pattern = remember(definition.canonicalName) { exercisePatternOf(definition.canonicalName) }
                    val thumbnailResId = remember(definition.id, resolvedConfigurationId, selectedOptions) {
                        ExerciseTechniqueImageLookup.resolveRepresentativeImageResId(
                            definition = definition,
                            resolvedConfigurationId = resolvedConfigurationId,
                            selectedOptions = selectedOptions,
                        )
                    }
                    val shownPattern = if (thumbnailResId == null) pattern else ExercisePattern.GENERIC
                    val muscleLabel = shownMuscles.firstOrNull()?.let(::exerciseCatalogMuscleLabel)
                    val materialLabel = selectedCustomVariant?.customImplementLabel
                        ?: effectiveConfiguration?.selectedOptions?.get("implement")
                            ?.takeIf { it.isNotBlank() && it != "default" }
                            ?.let { exerciseCatalogOptionLabel(it, definition.id) }
                    // La fila y la ficha nombran el implemento que se está mostrando.
                    val fichaMaterialLabel = catalogFichaMaterialLabel(
                        selectedImplementation = selectedImplementation,
                        defaultImplementation = null,
                        definitionId = definition.id,
                    )
                    // Al reemplazar (H1), la línea de cada candidato dice su implemento y lo que cambia respecto al ejercicio actual.
                    val subtitle = replacementAnchor
                        ?.let { catalogReplacementCandidateLine(definition, effectiveConfiguration ?: previewConfiguration, it) }
                        ?: listOfNotNull(muscleLabel, materialLabel).joinToString(" · ")
                    // La línea de coincidencias no repite lo que la fila ya dice (músculo y material), y sin búsqueda no se pinta (SE6b).
                    val searchMatchLabel = catalogMatchLabel(
                        matchChips = searchMatchChips[definition.id].orEmpty(),
                        shownInSubtitle = listOfNotNull(muscleLabel, materialLabel),
                        query = query,
                    )
                    // El ejercicio que se reemplaza se reconoce en la lista (LV5), con o sin búsqueda.
                    val matchLabel = if (replacementAnchor?.definitionId == definition.id) {
                        listOfNotNull(CatalogCurrentExerciseLabel, searchMatchLabel).joinToString(" · ")
                    } else {
                        searchMatchLabel
                    }
                    val hasVariants = variantValues.isNotEmpty() ||
                        (!hasOptions && definition.configurations.size > 1) ||
                        customVariantsForDef.isNotEmpty()
                    val variantsOpen = variantsDefinitionId == definition.id && (hasVariants || definition.configurations.isNotEmpty())
                    Column(modifier = Modifier.fillMaxWidth()) {
                        CatalogExerciseRow(
                            name = definition.canonicalName,
                            subtitle = subtitle.takeIf { it.isNotBlank() },
                            matchLabel = matchLabel,
                            thumbnailResId = thumbnailResId,
                            pattern = shownPattern,
                            selected = isSelected,
                            selectionOrder = selectedRows.value.values.indexOfFirst {
                                it.id == selectedCustomVariant?.id ||
                                    (it.catalogDefinitionId == definition.id && it.catalogConfigurationId == resolvedConfigurationId)
                            }
                                .takeIf { it >= 0 }?.plus(1)?.takeUnless { confirmSelection },
                            onOpenFicha = { expandedDefinitionId = definition.id },
                            onClick = {
                                val activeKey = activeSelectionKeyByDefinition.value[definition.id]
                                    ?.takeIf { it in selectedRows.value }
                                    ?: existingSelections.lastOrNull()?.key
                                if (activeKey != null) {
                                    activeSelectionKeyByDefinition.value = activeSelectionKeyByDefinition.value + (definition.id to activeKey)
                                }
                                if (hasVariants) {
                                    val nextVariantsDefinitionId = toggleCatalogDefinitionExpansion(
                                        currentDefinitionId = variantsDefinitionId,
                                        tappedDefinitionId = definition.id,
                                    )
                                    missingPromptDefinitionId = null
                                    variantsDefinitionId = nextVariantsDefinitionId
                                } else {
                                    toggleSelection()
                                }
                            },
                            onToggleSelection = toggleSelection,
                            expandable = true,
                            expanded = variantsOpen || isExpanded,
                            onLongClick = if (!hasOptions) {
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    variantsDefinitionId = toggleCatalogDefinitionExpansion(
                                        currentDefinitionId = variantsDefinitionId,
                                        tappedDefinitionId = definition.id,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                        if (isSelected && !hasVariants && !variantsOpen) {
                            TextButton(
                                onClick = { customImplementTargetDef = definition },
                                modifier = Modifier.padding(start = 52.dp),
                            ) {
                                Text("+ Implemento personalizado", style = KpknType.caption, color = WizardColors.textMuted)
                            }
                        }
                        if (variantsOpen) {
                            if (existingSelections.isNotEmpty() && !confirmSelection && !editingExisting) {
                                TextButton(onClick = {
                                    draftByDefinition.value = draftByDefinition.value + (definition.id to emptyMap())
                                    explicitConfigurationByDefinition.value = explicitConfigurationByDefinition.value - definition.id
                                    addingVariantDefinitionId = definition.id
                                }) { Text("Añadir otra variante") }
                            }
                            if (hasOptions) {
                                val missingAxes = catalogMissingApplicableAxes(definition, selectedOptions)
                                val missingAxisLabels = missingAxes.map { exerciseCatalogAxisLabel(it, definition.id) }.distinct()
                                val missingAxesPrompt = if (missingPromptDefinitionId == definition.id && !axesComplete && missingAxisLabels.isNotEmpty()) {
                                    val formattedAxes = when (missingAxisLabels.size) {
                                        1 -> missingAxisLabels.single()
                                        2 -> "${missingAxisLabels[0]} y ${missingAxisLabels[1]}"
                                        else -> missingAxisLabels.dropLast(1).joinToString(", ") + " y " + missingAxisLabels.last()
                                    }
                                    "Elige $formattedAxes para añadir este ejercicio"
                                } else {
                                    null
                                }
                                CatalogInlineVariants(
                                    definitionId = definition.id,
                                    axes = catalogInlineAxes(definition, selectedOptions, hasExplicitDraft),
                                    onSelect = selectOption,
                                    onOpenFicha = {
                                        expandedDefinitionId = toggleCatalogDefinitionExpansion(
                                            currentDefinitionId = expandedDefinitionId,
                                            tappedDefinitionId = definition.id,
                                        )
                                    },
                                    missingAxesPrompt = missingAxesPrompt,
                                    customVariants = customVariantsForDef,
                                    selectedCustomVariantId = selectedCustomVariant?.id,
                                    onSelectCustomVariant = { variant ->
                                        selectCustomImplementVariant(definition, variant)
                                    },
                                    onRequestAddCustomImplement = { customImplementTargetDef = definition },
                                    onDeleteCustomVariant = { variant -> deletingCustomExercise.value = variant },
                                )
                            } else if (explicitChoices.isNotEmpty()) {
                                ExplicitCatalogConfigurationChoices(
                                    definition = definition,
                                    selectedConfigurationId = explicitConfigurationId,
                                    onSelect = { selectOption("configuration", it) },
                                )
                                CatalogInlineVariants(
                                    definitionId = definition.id,
                                    axes = emptyList(),
                                    onSelect = { _, _ -> },
                                    onOpenFicha = {
                                        expandedDefinitionId = toggleCatalogDefinitionExpansion(
                                            currentDefinitionId = expandedDefinitionId,
                                            tappedDefinitionId = definition.id,
                                        )
                                    },
                                    customVariants = customVariantsForDef,
                                    selectedCustomVariantId = selectedCustomVariant?.id,
                                    onSelectCustomVariant = { variant ->
                                        selectCustomImplementVariant(definition, variant)
                                    },
                                    onRequestAddCustomImplement = { customImplementTargetDef = definition },
                                    onDeleteCustomVariant = { variant -> deletingCustomExercise.value = variant },
                                )
                            } else if (definition.configurations.size > 1 && customVariantsForDef.isEmpty()) {
                                Text(
                                    "El catálogo no distingue estas configuraciones; no se puede confirmar una variante con seguridad.",
                                    style = KpknType.caption,
                                    color = WizardColors.danger,
                                    modifier = Modifier.padding(start = 60.dp, end = 12.dp, bottom = 8.dp),
                                )
                            } else {
                                CatalogInlineVariants(
                                    definitionId = definition.id,
                                    axes = emptyList(),
                                    onSelect = { _, _ -> },
                                    onOpenFicha = {
                                        expandedDefinitionId = toggleCatalogDefinitionExpansion(
                                            currentDefinitionId = expandedDefinitionId,
                                            tappedDefinitionId = definition.id,
                                        )
                                    },
                                    customVariants = customVariantsForDef,
                                    selectedCustomVariantId = selectedCustomVariant?.id,
                                    onSelectCustomVariant = { variant ->
                                        selectCustomImplementVariant(definition, variant)
                                    },
                                    onRequestAddCustomImplement = { customImplementTargetDef = definition },
                                    onDeleteCustomVariant = { variant -> deletingCustomExercise.value = variant },
                                )
                            }
                            if (hasOptions && !axesComplete && missingPromptDefinitionId != definition.id) {
                                val missingAxes = catalogMissingApplicableAxes(definition, selectedOptions)
                                if (missingAxes.isNotEmpty()) {
                                    val axisLabels = missingAxes.map { exerciseCatalogAxisLabel(it, definition.id) }
                                    val joinedAxes = when (axisLabels.size) {
                                        1 -> axisLabels.first()
                                        else -> "${axisLabels.dropLast(1).joinToString(", ")} y ${axisLabels.last()}"
                                    }
                                    Text(
                                        "Elige $joinedAxes para confirmar esta configuración.",
                                        style = KpknType.caption,
                                        color = WizardColors.textMuted,
                                        modifier = Modifier.padding(start = 60.dp, end = 12.dp, bottom = 8.dp),
                                    )
                                }
                            } else if (hasOptions && resolvedConfigurationId == null && axesComplete) {
                                Text(
                                    "Esa combinación no existe en el catálogo. Cambia una de las opciones.",
                                    style = KpknType.caption,
                                    color = WizardColors.danger,
                                    modifier = Modifier.padding(start = 60.dp, end = 12.dp, bottom = 8.dp),
                                )
                            }
                        }
                        if (isExpanded) {
                            val selectedOrEffectiveConfiguration = effectiveConfiguration
                                ?: definition.configurations.firstOrNull { it.id == selectedConfigurationId }
                            val previewConfiguration = selectedOrEffectiveConfiguration
                                ?: definition.configurations.firstOrNull { it.id == definition.defaultConfigurationId }
                                ?: definition.configurations.firstOrNull()
                            val previewExerciseInfo = effectiveExerciseInfo
                                ?: previewConfiguration?.let { exactInfo(catalog, definition, it.id) }
                            // La ficha de hoy: una hoja casi a pantalla completa (SE6b). «Añadir» o «Quitar» la cierran, como antes.
                            ExerciseCatalogInfoDialog(
                                model = CatalogDetailModel(
                                    name = definition.canonicalName,
                                    caption = listOfNotNull(
                                        muscleLabel,
                                        fichaMaterialLabel,
                                        pattern.label.takeIf { selectedOrEffectiveConfiguration != null && pattern != ExercisePattern.GENERIC },
                                    ).joinToString(" · ").takeIf { it.isNotBlank() },
                                    description = definition.description.takeIf { it.isNotBlank() },
                                    imageVariants = imageVariants,
                                    selectedImplementation = shownImplementation,
                                    initialImageImplementation = shownImplementation ?: definition.configurations
                                        .firstOrNull { it.id == definition.defaultConfigurationId }
                                        ?.selectedOptions
                                        ?.get("implement"),
                                    axes = if (hasOptions) {
                                        compatibility.axes.map { axis ->
                                            CatalogDetailAxis(
                                                axis = axis.axis,
                                                label = exerciseCatalogAxisLabel(axis.axis, definition.id),
                                                options = axis.options
                                                    .filter { it.enabled || effectiveSelectedOptions[axis.axis] == it.value }
                                                    .map { option ->
                                                        CatalogDetailOption(
                                                            value = option.value,
                                                            label = exerciseCatalogOptionLabel(option.value, definition.id),
                                                            selected = hasExplicitDraft && effectiveSelectedOptions[axis.axis] == option.value,
                                                            enabled = option.enabled,
                                                        )
                                                    },
                                            )
                                        }
                                    } else if (explicitChoices.isNotEmpty()) {
                                        listOf(
                                            CatalogDetailAxis(
                                                axis = "configuration",
                                                label = "Configuración",
                                                options = explicitChoices.map { choice ->
                                                    CatalogDetailOption(
                                                        value = choice.id,
                                                        label = choice.displaySummary,
                                                        selected = explicitConfigurationId == choice.id,
                                                        enabled = true,
                                                    )
                                                },
                                            ),
                                        )
                                    } else {
                                        emptyList()
                                    },
                                    configurationLine = selectedOrEffectiveConfiguration
                                        ?.let { exerciseCatalogConfigurationSummary(it, definition.id) }
                                        ?: "Configuración incompleta: selecciona los chips restantes",
                                    configurationIncomplete = selectedOrEffectiveConfiguration == null,
                                    muscleInfo = previewExerciseInfo?.takeIf { it.involvedMuscles.isNotEmpty() },
                                    joints = previewConfiguration?.profile?.jointInvolvement
                                        ?.takeIf { it.isNotEmpty() }
                                        .orEmpty(),
                                    patternId = selectedOrEffectiveConfiguration?.profile?.movementPatternId,
                                    isSelected = isSelected,
                                    canSelect = selectedConfigurationId != null,
                                    selectionLabel = singleSelectionLabel,
                                    setupCues = selectedOrEffectiveConfiguration?.profile?.setupCues.orEmpty(),
                                    executionCues = selectedOrEffectiveConfiguration?.profile?.executionCues.orEmpty(),
                                    identityKeys = listOfNotNull(definition.id, selectedOrEffectiveConfiguration?.id).toSet(),
                                    context = if (replacement != null) ExerciseFichaContext.REPLACEMENT else ExerciseFichaContext.CATALOG,
                                ),
                                onDismiss = { expandedDefinitionId = null },
                                onToggleSelection = {
                                    toggleSelection()
                                    expandedDefinitionId = null
                                },
                                onSelectOption = { _, _ -> },
                                onImplementationSettled = {},
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(WizardColors.divider),
                        )
                    }
                }
            }

            if (mobilityResults.isNotEmpty()) {
                item("mobility-heading") {
                    Text(
                        "Movilidad · ${mobilityResults.size}",
                        color = WizardColors.textMuted,
                        style = KpknType.caption,
                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                    )
                }
                items(mobilityResults, key = { "mobility:${it.id}" }, contentType = { "mobility" }) { movement ->
                    val info = remember(movement) {
                        ExerciseMuscleInfo(
                            id = movement.id,
                            name = movement.name,
                            description = movement.description,
                            involvedMuscles = movement.targetMuscles.map {
                                com.example.kpkn.data.models.InvolvedMuscle(it, MuscleRole.PRIMARY)
                            },
                            equipment = movement.equipment,
                            category = "Movilidad",
                            type = "Movilidad",
                            bodyPart = movement.bodyRegion,
                        )
                    }
                    val selected = selectedRows.value.containsKey(info.id)
                    val selectionOrder = selectedRows.value.keys.indexOf(info.id).takeIf { it >= 0 }?.plus(1)
                    val toggle: () -> Unit = {
                        val next = if (selected) selectedRows.value - info.id else selectedRows.value + (info.id to info)
                        selectedRows.value = next
                        onSelectionChange(next.values.toList())
                    }
                    CatalogExerciseRow(
                        name = info.name,
                        subtitle = "${movement.durationSeconds} s · ${movement.equipment}",
                        matchLabel = if (query.isNotBlank()) "Catálogo de movilidad" else null,
                        thumbnailResId = com.example.kpkn.data.exercises.ReviewedExerciseTechniqueImages.mobilityImage(movement.id),
                        pattern = ExercisePattern.GENERIC,
                        selected = selected,
                        selectionOrder = selectionOrder,
                        onClick = toggle,
                        onToggleSelection = toggle,
                        modifier = Modifier.testTag("catalog-mobility-${movement.id}"),
                    )
                }
            }

            // Creation is a terminal empty-state action, never a banner for a
            // merely non-exact query. Use the unfiltered catalog result so an
            // active body/muscle filter cannot suggest duplicating an exercise that
            // exists elsewhere in the catalog.
            if (searchSettled && definitions.isEmpty() && visibleCustomExercises.isEmpty() && mobilityResults.isEmpty() &&
                (filterRegion != null || filterMuscle != null) &&
                (query.isBlank() || globalSearchHits.isNotEmpty())
            ) {
                item("filtered-empty") {
                    CatalogFilteredNoResults(
                        query = query,
                        filterLabel = filterMuscle?.let(::exerciseCatalogMuscleLabel)
                            ?: if (filterRegion == "UPPER") "Tren superior" else "Tren inferior",
                        onShowAll = onClearFilters,
                    )
                }
            }
            if (shouldShowCatalogCreateSuggestion(
                    query = query,
                    searchSettled = searchSettled,
                    visibleCatalogResultCount = definitions.size + mobilityResults.size,
                    globalCatalogResultCount = globalSearchHits.size + if (mobilityPickerEnabled) MobilityExerciseCatalog.searchMobility(query).size else 0,
                    customResultCount = visibleCustomExercises.size,
                )
            ) {
                item("smart-create") {
                    SmartCreateSuggestion(query = query, onOpenCreate = {
                        creatorFocusManager.clearFocus()
                        creatingCustomQuery.value = query
                    })
                }
            }
        }

        // Al reemplazar (H1), abajo van la nota de lo que se mantiene del plan y el botón que confirma lo elegido.
        if (showReplaceBar) {
            val chosen = validatedSelectionRows.values.singleOrNull()
            CatalogReplaceBar(
                note = replacement?.preservationNote ?: replacement?.planSummary?.takeIf { it.isNotBlank() }?.let { "Se mantienen las series del plan: $it" },
                buttonText = chosen?.let { "Reemplazar por ${it.name}" } ?: "Reemplazar",
                enabled = chosen != null,
                onConfirm = { chosen?.let(onSelect) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { bottomPanelHeight = it.height },
            )
        }

        if (showChoiceBar) {
            val chosen = validatedSelectionRows.values.singleOrNull()
            CatalogTechniqueChoiceBar(
                name = chosen?.name,
                onConfirm = { chosen?.let(onSelect) },
                modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { bottomPanelHeight = it.height },
            )
        }

        // La isla flota abajo: resumen, «Superserie» si se puede y «Añadir N». Entra con un fundido y 8 dp de subida.
        CatalogSelectionSlot(
            visible = showIsland,
            reducedMotion = reducedMotion,
            modifier = Modifier.onSizeChanged { bottomPanelHeight = it.height },
        ) {
            val supersetAvailable = selectedRows.value.size in 2..4 &&
                !isSupersetAddMode && (onCreateSupersetConfigured != null || onCreateSuperset != null)
            CatalogSelectionIsland(
                count = selectedRows.value.size,
                summary = catalogSelectionSummary(selectedRows.value.values.map { it.name }),
                listExpanded = selectedListExpanded,
                onToggleList = { selectedListExpanded = !selectedListExpanded },
                onAdd = {
                    if (allPendingSelectionsValid) {
                        val pending = validatedSelectionRows.values.toList()
                        val fingerprint = catalogSelectionFingerprint(pending)
                        if (fingerprint != lastConfirmedMultiSelection) {
                            val ids = onMultiSelect(pending)
                            if (ids.isNotEmpty()) {
                                lastConfirmedMultiSelection = fingerprint
                                if (dismissAfterMultiSelect) onDismiss()
                            }
                        }
                    }
                },
                onSuperset = if (supersetAvailable) {
                    {
                        if (isSupersetAddMode) {
                            if (allPendingSelectionsValid) {
                                val pending = validatedSelectionRows.values.toList()
                                val fingerprint = catalogSelectionFingerprint(pending)
                                if (fingerprint != lastConfirmedMultiSelection) {
                                    val ids = onMultiSelect(pending)
                                    if (ids.isNotEmpty()) {
                                        lastConfirmedMultiSelection = fingerprint
                                        if (dismissAfterMultiSelect) onDismiss()
                                    }
                                }
                            }
                        } else {
                            showSupersetConfigurator = true
                        }
                    }
                } else {
                    null
                },
                hazeState = hazeState,
                detail = {
                    SelectedExercisesList(
                        selected = selectedRows.value.entries.toList(),
                        onRemove = { id ->
                            val next = selectedRows.value - id
                            selectedRows.value = next
                            activeSelectionKeyByDefinition.value = activeSelectionKeyByDefinition.value.filterValues { it in next }
                            onSelectionChange(next.values.toList())
                        },
                        onMove = { index, delta ->
                            val ids = selectedRows.value.keys.toMutableList()
                            val toIndex = (index + delta).coerceIn(0, ids.lastIndex)
                            if (toIndex == index) return@SelectedExercisesList
                            val moved = ids.removeAt(index)
                            ids.add(toIndex, moved)
                            selectedRows.value = ids.associateWith { selectedRows.value.getValue(it) }
                            onSelectionChange(selectedRows.value.values.toList())
                        },
                        onTap = { id ->
                            val customOffset = if (visibleCustomExercises.isNotEmpty()) visibleCustomExercises.size + 1 else 0
                            val customIndex = visibleCustomExercises.indexOfFirst { it.id == id }
                            val definitionId = selectedRows.value[id]?.catalogDefinitionId ?: id
                            val definitionIndex = definitions.indexOfFirst { it.id == definitionId }
                            val targetIndex = when {
                                customIndex >= 0 -> 2 + customIndex
                                definitionIndex >= 0 -> 1 + customOffset + definitionIndex
                                else -> null
                            }
                            if (targetIndex != null) {
                                scope.launch {
                                    listState.animateScrollToItem(targetIndex)
                                }
                            }
                        },
                    )
                },
            )
        }
    }

    if (showSupersetConfigurator && selectedRows.value.size in 2..4) {
        CatalogSupersetConfiguratorDialog(
            selectedExercises = selectedRows.value.values.toList(),
            onDismiss = { showSupersetConfigurator = false },
            onConfirm = { config ->
                showSupersetConfigurator = false
                val selectedList = selectedRows.value.values.toList()
                if (onCreateSupersetConfigured != null) {
                    onCreateSupersetConfigured(selectedList, config)
                } else {
                    onCreateSuperset?.invoke(selectedList)
                }
                selectedRows.value = emptyMap()
                onSelectionChange(emptyList())
                if (dismissAfterMultiSelect) onDismiss()
            },
        )
    }
    customImplementTargetDef?.let { targetDef ->
        val existingVariants = customImplementVariantsByDefinition[targetDef.id].orEmpty()
        val standardLabels = remember(targetDef) {
            targetDef.configurations
                .mapNotNull { it.selectedOptions["implement"] }
                .distinct()
                .map { exerciseCatalogVariantTagLabel(it, targetDef.id) }
        }
        val reusableCustomImplements = remember(customExercises) {
            CustomImplementVariantFactory.collectReusableCustomImplements(customExercises)
        }
        var labelInput by remember(targetDef.id) { mutableStateOf("") }
        var savingVariant by remember(targetDef.id) { mutableStateOf(false) }
        var errorMessage by remember(targetDef.id) { mutableStateOf<String?>(null) }
        val isDuplicate = remember(labelInput, existingVariants, standardLabels) {
            CustomImplementVariantFactory.isDuplicateImplementLabel(
                existingCustomVariants = existingVariants,
                standardImplementLabels = standardLabels,
                candidateLabel = labelInput,
            )
        }
        com.example.kpkn.ui.components.KpknSheet(onDismissRequest = { if (!savingVariant) customImplementTargetDef = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Nuevo implemento", style = KpknType.dialogTitle, color = WizardColors.text)
                Text(
                    "Para ${targetDef.canonicalName}. Se guardará con su propio historial de cargas.",
                    style = KpknType.caption,
                    color = WizardColors.textMuted,
                )
                com.example.kpkn.ui.design.KpknTextField(
                    value = labelInput,
                    onValueChange = {
                        labelInput = it
                        errorMessage = null
                    },
                    label = "Nombre del implemento",
                    placeholder = "Ej.: Barra Safety, Landmine, Polea doble",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isDuplicate) {
                    Text(
                        "Ya existe ese implemento en este ejercicio.",
                        style = KpknType.caption,
                        color = WizardColors.danger,
                    )
                }
                errorMessage?.let { msg ->
                    Text(msg, style = KpknType.caption, color = WizardColors.danger)
                }
                if (reusableCustomImplements.isNotEmpty()) {
                    Text("Tus implementos personalizados", style = KpknType.caption, color = WizardColors.textMuted)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        reusableCustomImplements.forEach { suggestion ->
                            com.example.kpkn.ui.design.KpknChip(
                                text = suggestion,
                                selected = CustomImplementVariantFactory.comparableToken(labelInput) ==
                                    CustomImplementVariantFactory.comparableToken(suggestion),
                                onClick = {
                                    labelInput = suggestion
                                    errorMessage = null
                                },
                            )
                        }
                    }
                }
                com.example.kpkn.ui.design.KpknPrimaryPill(
                    text = if (savingVariant) "Guardando..." else "Guardar y usar",
                    enabled = !savingVariant && labelInput.trim().isNotEmpty() && !isDuplicate,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val baseConfig = targetDef.configurations.firstOrNull {
                            it.id == draftByDefinition.value[targetDef.id]?.let { draft -> exactCatalogConfigurationId(targetDef, draft) }
                        } ?: targetDef.configurations.firstOrNull { it.id == targetDef.defaultConfigurationId }
                            ?: targetDef.configurations.firstOrNull()
                        val baseInfo = baseConfig?.let { exactInfo(catalog, targetDef, it.id) }
                        if (baseConfig == null || baseInfo == null) {
                            errorMessage = "No se encontró configuración base."
                            return@KpknPrimaryPill
                        }
                        val secondaryChips = draftByDefinition.value[targetDef.id]
                            ?.filterKeys { it != "implement" }
                            ?.values
                            ?.map { exerciseCatalogVariantTagLabel(it, targetDef.id) }
                            .orEmpty()
                        val built = CustomImplementVariantFactory.buildCustomImplementVariant(
                            definition = targetDef,
                            baseConfiguration = baseConfig,
                            baseLegacyInfo = baseInfo,
                            implementLabel = labelInput,
                            secondaryAxisLabels = secondaryChips,
                            catalogRevision = catalog.catalogRevision,
                            existingIds = customExercises.map { it.id }.toSet(),
                        ) ?: run {
                            errorMessage = "Ingresa un nombre válido."
                            return@KpknPrimaryPill
                        }
                        savingVariant = true
                        scope.launch {
                            val result = CustomExerciseRepository.upsertAndAwait(built)
                            savingVariant = false
                            result.onSuccess { saved ->
                                variantsDefinitionId = targetDef.id
                                selectCustomImplementVariant(targetDef, saved)
                                customImplementTargetDef = null
                            }.onFailure { err ->
                                errorMessage = err.message ?: "No se pudo guardar el implemento."
                            }
                        }
                    },
                )
                com.example.kpkn.ui.design.KpknTextAction(
                    text = "Cancelar",
                    onClick = { if (!savingVariant) customImplementTargetDef = null },
                )
            }
        }
    }
    deletingCustomExercise.value?.let { deleting ->
        KpknAlertDialog(
            onDismissRequest = { deletingCustomExercise.value = null },
            title = { Text("Eliminar ejercicio", color = Color.White) },
            text = {
                val msg = if (!deleting.customImplementLabel.isNullOrBlank()) {
                    "¿Eliminar el implemento «${deleting.customImplementLabel}» de «${deleting.name}»? Esta acción no se puede deshacer."
                } else {
                    "¿Eliminar «${deleting.name}»? Esta acción no se puede deshacer."
                }
                Text(msg, color = Color.White.copy(alpha = 0.8f))
            },
            confirmButton = {
                TextButton(onClick = {
                    val wasSelected = selectedRows.value.containsKey(deleting.id)
                    CustomExerciseRepository.delete(deleting.id)
                    if (wasSelected) {
                        val next = selectedRows.value - deleting.id
                        selectedRows.value = next
                        onSelectionChange(next.values.toList())
                    }
                    deletingCustomExercise.value = null
                }) { Text("Eliminar", color = Color(0xFFEF4444)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingCustomExercise.value = null }) {
                    Text("Cancelar", color = Color.White)
                }
            },
        )
    }
}



/** Músculos principales para el filtro "Por Músculo". */
private val CATALOG_FILTER_MUSCLE_IDS = listOf(
    "pectoralis", "latissimus_dorsi", "deltoid", "biceps", "triceps", "forearm",
    "quadriceps", "hamstrings", "gluteus_maximus", "adductors", "calves",
    "erector_spinae", "core", "trapezius", "neck",
)

internal val JOINT_LABELS = mapOf(
    "glenohumeral" to "Hombro",
    "acromioclavicular" to "Acromioclavicular",
    "esternoclavicular" to "Esternoclavicular",
    "escapulotoracica" to "Escapulotorácica",
    "codo" to "Codo",
    "radiocubital-proximal" to "Radiocubital proximal",
    "muñeca" to "Muñeca",
    "columna-cervical" to "Columna cervical",
    "columna-toracica" to "Columna torácica",
    "columna-lumbar" to "Columna lumbar",
    "sacroiliaca" to "Sacroilíaca",
    "cadera" to "Cadera",
    "rodilla" to "Rodilla",
    "tobillo" to "Tobillo",
    "subtalar" to "Subastragalina",
)

internal fun catalogTitleLabel(value: String): String = value
    .split(" ")
    .joinToString(" ") { word ->
        word.replaceFirstChar { character -> character.uppercaseChar() }
    }

internal fun jointLabel(id: String): String = JOINT_LABELS[id] ?: id.replace('-', ' ').replaceFirstChar { it.uppercaseChar() }

internal fun jointRoleLabel(role: JointRoleV2): String = when (role) {
    JointRoleV2.PRIMARY -> "Principal"
    JointRoleV2.SECONDARY -> "Secundaria"
    JointRoleV2.STABILIZER -> "Estabilizadora"
}

/** Chips del título: opciones coincidentes de la búsqueda, sin duplicados y solo
 *  las más específicas (ej. "Polea Baja", no "Polea" + "Polea Baja"). */
private fun searchMatchChipLabels(
    configuration: ExerciseConfigurationV2,
    definition: ExerciseDefinitionV2,
): List<String> {
    val labels = configuration.selectedOptions.values
        .map { exerciseCatalogOptionLabel(it, definition.id) }
        .filter { it.isNotBlank() }
    val mostSpecific = labels.filter { label ->
        !labels.any { other -> other != label && other.contains(label, ignoreCase = true) }
    }
    val name = definition.canonicalName
    return mostSpecific
        .filter { label -> !name.contains(label, ignoreCase = true) }
        .distinct()
}

/**
 * La línea de coincidencias de una fila (SE6b): sin lo que la fila ya dice en su línea de músculo y material, y nunca sin búsqueda.
 * «Dorsales · Peso corporal» con la coincidencia «Peso corporal · Agarre prono» deja solo «Agarre prono».
 */
internal fun catalogMatchLabel(
    matchChips: List<String>,
    shownInSubtitle: List<String>,
    query: String,
): String? {
    if (query.isBlank()) return null
    val shown = shownInSubtitle.map { it.trim().lowercase() }.toSet()
    val rest = matchChips.filter { it.trim().lowercase() !in shown }
    if (rest.isEmpty()) return null
    return rest.take(3).joinToString(" · ") +
        if (rest.size > 3) " · +${rest.size - 3}" else ""
}

/** Etiqueta de un descanso de la superserie: «45 s» por debajo de un minuto y «1:30» a partir de ahí ([KpknSetFormat.doseTime]). */
internal fun formatCatalogSupersetRestLabel(seconds: Int): String = KpknSetFormat.doseTime(seconds)

@Composable
private fun SelectionOrderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = WizardColors.text,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .width(28.dp)
            .height(36.dp)
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(KpknSurface.inset),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = tint,
            )
        }
    }
}

/**
 * Lo elegido, desplegado desde la isla del catálogo (SE6a): cada fila lleva su número y nombre (un toque lleva a su ejercicio en la
 * lista), los controles compactos para subir y bajar en el orden de selección, y la X para quitarlo. El orden decide el de una superserie.
 */
@Composable
private fun SelectedExercisesList(
    selected: List<Map.Entry<String, ExerciseMuscleInfo>>,
    onRemove: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onTap: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 240.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            "ORDEN DE LA SELECCIÓN",
            style = KpknType.eyebrow,
            color = WizardColors.textMuted,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
        selected.forEachIndexed { index, (id, info) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}.",
                    style = KpknType.caption,
                    color = WizardColors.textMuted,
                    modifier = Modifier.widthIn(min = 18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 36.dp)
                        .clickable(role = Role.Button, onClick = { onTap(id) })
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = info.name,
                        style = KpknType.bodyStrong,
                        color = WizardColors.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(6.dp))
                if (selected.size > 1) {
                    if (index > 0) {
                        SelectionOrderIconButton(
                            icon = KpknLineIcons.ChevronDown,
                            contentDescription = "Subir ${info.name} en el orden",
                            onClick = { onMove(index, -1) },
                            modifier = Modifier.graphicsLayer { rotationZ = 180f },
                        )
                    } else {
                        Spacer(Modifier.width(28.dp))
                    }
                    Spacer(Modifier.width(2.dp))
                    if (index < selected.lastIndex) {
                        SelectionOrderIconButton(
                            icon = KpknLineIcons.ChevronDown,
                            contentDescription = "Bajar ${info.name} en el orden",
                            onClick = { onMove(index, 1) },
                        )
                    } else {
                        Spacer(Modifier.width(28.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                }
                SelectionOrderIconButton(
                    icon = KpknLineIcons.Close,
                    contentDescription = "Quitar ${info.name}",
                    onClick = { onRemove(id) },
                    tint = WizardColors.textMuted,
                )
            }
        }
    }
}

/**
 * Ejercicio personalizado en la lista (SE6a): la misma fila que el catálogo, sin imagen (el glifo de su nombre). Al tocarla despliega su
 * descripción, sus músculos y «Editar» o «Eliminar»; el círculo lo elige, como en el catálogo.
 */
@Composable
private fun CatalogCustomExerciseItem(
    exercise: ExerciseMuscleInfo,
    selected: Boolean,
    editingExisting: Boolean,
    onSelect: () -> Unit,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    selectionOrder: Int? = null,
) {
    var expanded by rememberSaveable(exercise.id) { mutableStateOf(false) }
    var fichaOpen by remember(exercise.id) { mutableStateOf(false) }
    fun toggleCustomSelection() {
        if (selected) onToggle() else if (editingExisting) onSelect() else onToggle()
    }
    if (fichaOpen) ExerciseFicha(model = customExerciseDetailModel(exercise, selected), onDismiss = { fichaOpen = false },
        onToggleSelection = { toggleCustomSelection(); fichaOpen = false })
    val primaryMuscles = remember(exercise) {
        exercise.involvedMuscles
            .filter { it.role == MuscleRole.PRIMARY }
            .map { it.muscle }
            .distinct()
            .take(3)
    }
    val pattern = remember(exercise.name) { exercisePatternOf(exercise.name) }
    // MOT · E4/E5: portada del propio = su foto, la imagen de referencia de una variante próxima o, si no hay, el glifo del patrón.
    val coverContext = androidx.compose.ui.platform.LocalContext.current
    val cover by androidx.compose.runtime.produceState(com.example.kpkn.screens.sessioneditor.design.CustomCoverModel(), exercise) {
        value = com.example.kpkn.screens.sessioneditor.design.customExerciseCoverModel(coverContext, exercise)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        CatalogExerciseRow(
            name = exercise.name,
            onOpenFicha = { fichaOpen = true },
            subtitle = primaryMuscles.takeIf { it.isNotEmpty() }?.joinToString(" · ") { exerciseCatalogMuscleLabel(it) },
            matchLabel = null,
            thumbnailResId = cover.imageResId,
            thumbnailFile = cover.photoFile,
            pattern = pattern,
            selected = selected,
            selectionOrder = selectionOrder,
            onClick = { expanded = !expanded },
            onToggleSelection = {
                if (selected) {
                    onToggle()
                } else if (editingExisting) {
                    onSelect()
                } else {
                    onToggle()
                }
            },
            expandable = true,
            expanded = expanded,
        )
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 60.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                exercise.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Text(
                        desc,
                        color = WizardColors.textMuted,
                        style = KpknType.caption,
                    )
                }
                if (exercise.catalogVariantChips.isNotEmpty()) {
                    Text(
                        exercise.catalogVariantChips.joinToString(" · "),
                        color = WizardColors.textFaint,
                        style = KpknType.caption,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpknTextAction(text = "Editar", onClick = onEdit)
                    KpknTextAction(text = "Eliminar", onClick = onDelete, color = WizardColors.danger)
                }
            }
        }
    }
}

/** Los ejes secundarios se resuelven en la misma fila, usando únicamente configuraciones del catálogo. */
internal fun catalogInlineAxes(
    definition: ExerciseDefinitionV2,
    shownOptions: Map<String, String>,
    hasExplicitDraft: Boolean,
): List<CatalogInlineAxis> = definition.optionAxes.mapNotNull { axis ->
    val selectedImplement = shownOptions["implement"]
    val configurations = if (axis == "implement") {
        definition.configurations
    } else if (selectedImplement != null) {
        definition.configurations.filter { it.selectedOptions["implement"] == selectedImplement }
    } else if ("implement" in definition.optionAxes && !definition.configurations.all { axis in it.selectedOptions }) {
        emptyList()
    } else {
        definition.configurations
    }
    val values = configurations.mapNotNull { it.selectedOptions[axis] }.distinct()
    if (values.isEmpty()) null else CatalogInlineAxis(
        id = axis,
        values = values,
        selectedValue = shownOptions[axis].takeIf { hasExplicitDraft },
    )
}

/** An axis is resolved only when the user chose it; uniqueness of a partial match is not consent to infer the rest. */
internal fun catalogAxisChoicesComplete(
    definition: ExerciseDefinitionV2,
    selectedOptions: Map<String, String>,
    explicitConfigurationId: String? = null,
): Boolean = exactCatalogConfigurationId(definition, selectedOptions, explicitConfigurationId) != null

internal fun catalogMissingApplicableAxes(
    definition: ExerciseDefinitionV2,
    selectedOptions: Map<String, String>,
): List<String> {
    val compatible = definition.configurations.filter { configuration ->
        selectedOptions.all { (axis, value) -> configuration.selectedOptions[axis] == value }
    }
    val hasImplementAxis = "implement" in definition.optionAxes
    val implementChosen = !selectedOptions["implement"].isNullOrBlank()
    return definition.optionAxes.filter { axis ->
        if (!ExerciseCatalogAxisPolicy.isRequiredAxis(axis)) return@filter false
        val relevantConfigs = if (axis == "implement") definition.configurations else compatible
        val distinctValues = relevantConfigs.mapNotNull { it.selectedOptions[axis] }.distinct()
        val applicableToCompatible = if (axis != "implement" && hasImplementAxis && !implementChosen) {
            compatible.all { axis in it.selectedOptions }
        } else {
            compatible.any { axis in it.selectedOptions }
        }
        applicableToCompatible && distinctValues.size > 1 && selectedOptions[axis].isNullOrBlank()
    }
}

/**
 * Returns an identity when all required applicable axes are chosen; any omitted
 * optional axes resolve via [bestMatchingConfigurationId] against the definition's default.
 */
internal fun exactCatalogConfigurationId(
    definition: ExerciseDefinitionV2,
    selectedOptions: Map<String, String>,
    explicitConfigurationId: String? = null,
): String? {
    if (definition.configurations.size == 1) return definition.configurations.single().id
    if (definition.optionAxes.isEmpty()) {
        return explicitConfigurationId?.takeIf { id ->
            definition.configurations.any { it.id == id } && explicitConfigurationIdHasUniqueLabel(definition)
        }
    }
    val compatible = definition.configurations.filter { configuration ->
        selectedOptions.all { (axis, value) -> configuration.selectedOptions[axis] == value }
    }
    if (compatible.isEmpty()) return null
    val requiredApplicableAxes = compatible.flatMap { configuration ->
        definition.optionAxes.filter { axis ->
            ExerciseCatalogAxisPolicy.isRequiredAxis(axis) && axis in configuration.selectedOptions
        }
    }.toSet()
    val missingRequired = requiredApplicableAxes.any { axis ->
        val relevantConfigs = if (axis == "implement") definition.configurations else compatible
        val distinctValues = relevantConfigs.mapNotNull { it.selectedOptions[axis] }.distinct()
        distinctValues.size > 1 && selectedOptions[axis].isNullOrBlank()
    }
    if (missingRequired) return null
    compatible.singleOrNull()?.let { return it.id }
    val defaultConfig = definition.configurations.firstOrNull { it.id == definition.defaultConfigurationId }
        ?: definition.configurations.firstOrNull()
    return bestMatchingConfigurationId(definition, selectedOptions, defaultConfig)
}

internal fun explicitConfigurationChoices(definition: ExerciseDefinitionV2): List<ExerciseConfigurationV2> =
    definition.configurations.takeIf { configurations ->
        definition.optionAxes.isEmpty() && configurations.size > 1 && explicitConfigurationIdHasUniqueLabel(definition)
    }.orEmpty()

private fun explicitConfigurationIdHasUniqueLabel(definition: ExerciseDefinitionV2): Boolean {
    val labels = definition.configurations.map { it.displaySummary.trim() }
    return labels.all(String::isNotBlank) && labels.distinct().size == labels.size
}

internal fun replaceOrAddCatalogSelection(
    selected: Map<String, ExerciseMuscleInfo>,
    replacedKey: String?,
    info: ExerciseMuscleInfo,
): Map<String, ExerciseMuscleInfo> {
    val newKey = info.catalogConfigurationId?.takeIf(String::isNotBlank) ?: info.id
    val duplicate = selected.any { (key, existing) ->
        key != replacedKey && existing.catalogConfigurationId == info.catalogConfigurationId &&
            !info.catalogConfigurationId.isNullOrBlank()
    }
    if (duplicate) return selected
    if (replacedKey == null) {
        if (newKey in selected) return selected
        return LinkedHashMap(selected).apply { put(newKey, info) }
    }
    if (replacedKey !in selected) return selected
    return LinkedHashMap<String, ExerciseMuscleInfo>().apply {
        selected.forEach { (key, value) ->
            if (key == replacedKey) put(newKey, info) else put(key, value)
        }
    }
}

internal fun catalogSelectionFingerprint(infos: List<ExerciseMuscleInfo>): String =
    infos.joinToString("|") { it.catalogConfigurationId?.takeIf(String::isNotBlank) ?: it.id }

@Composable
internal fun ExplicitCatalogConfigurationChoices(
    definition: ExerciseDefinitionV2,
    selectedConfigurationId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(start = 60.dp, bottom = 8.dp)) {
        Text("Configuración", style = KpknType.caption, color = WizardColors.textMuted)
        definition.configurations.forEach { configuration ->
            TextButton(onClick = { onSelect(configuration.id) }) {
                Text(
                    text = configuration.displaySummary,
                    color = if (configuration.id == selectedConfigurationId) WizardColors.text else WizardColors.textMuted,
                )
            }
        }
    }
}

/** E7 abre un borrador revisable; no se publica ni selecciona un ejercicio antes de guardarlo. */
@Composable
private fun SmartCreateSuggestion(query: String, onOpenCreate: () -> Unit) {
    CatalogNoResults(query = query, creating = false, onCreateClick = onOpenCreate, modifier = Modifier.padding(top = 16.dp))
}


/**
 * Fallback resolution for a partial draft that doesn't collapse to exactly one
 * configuration. Returns the first configuration that satisfies every selected
 * option, preferring the catalog default on unspecified axes (i.e. the row with
 * the fewest deviations from the default). This avoids silently falling back to
 * the default configuration when the user explicitly picked a non-default value.
 */
internal fun bestMatchingConfigurationId(
    definition: ExerciseDefinitionV2,
    selectedOptions: Map<String, String>,
    default: ExerciseConfigurationV2?,
): String? {
    val compatible = definition.configurations.filter { configuration ->
        selectedOptions.all { (axis, value) -> configuration.selectedOptions[axis] == value }
    }
    if (compatible.isEmpty()) return null
    compatible.firstOrNull { it.id == default?.id }?.let { return it.id }
    val defaultOptions = default?.selectedOptions.orEmpty()
    return compatible.minByOrNull { configuration ->
        configuration.selectedOptions.count { (axis, value) -> defaultOptions[axis] != value }
    }?.id
}

/**
 * Resolves the configuration to persist for a selected definition.
 * Never falls back to `configurations.first()`: that array order is editorial,
 * not the user's choice (e.g. t_bar_row starts with machine/wide).
 */
internal fun resolveSelectedCatalogConfigurationId(
    definition: ExerciseDefinitionV2,
    draftOptions: Map<String, String>?,
    previousConfigurationId: String?,
    initialConfigurationId: String?,
): String? {
    fun exists(id: String?) = !id.isNullOrBlank() && definition.configurations.any { it.id == id }
    val exactDraft = draftOptions?.let { exactCatalogConfigurationId(definition, it) }
    if (exists(exactDraft)) return exactDraft
    if (exists(previousConfigurationId)) return previousConfigurationId
    if (exists(initialConfigurationId)) return initialConfigurationId
    return null
}

internal fun restoreSelectedCatalogRows(
    catalog: ExerciseCatalogV2,
    definitionsById: Map<String, ExerciseDefinitionV2>,
    selectedIds: Collection<String>,
    previous: Map<String, ExerciseMuscleInfo>,
    draftByDefinition: Map<String, Map<String, String>>,
    initialCatalogDefinitionId: String? = null,
    initialCatalogConfigurationId: String? = null,
    customExercises: List<ExerciseMuscleInfo> = emptyList(),
): Map<String, ExerciseMuscleInfo> {
    val restored = linkedMapOf<String, ExerciseMuscleInfo>()
    selectedIds.forEach { selectedId ->
        val definitionById = definitionsById[selectedId]
        val definitionByConfig = if (definitionById == null) {
            definitionsById.values.firstOrNull { definition ->
                definition.configurations.any { it.id.equals(selectedId, ignoreCase = true) }
            }
        } else {
            null
        }
        val definition = definitionById ?: definitionByConfig
        if (definition == null) {
            val custom = customExercises.firstOrNull { it.id.equals(selectedId, ignoreCase = true) }
            (custom ?: previous[selectedId]?.takeUnless { it.isCustom })?.let { restored[it.id] = it }
            return@forEach
        }
        val previousInfo = previous[definition.id]
        val configurationId = if (definitionByConfig != null) {
            definition.configurations.first { it.id.equals(selectedId, ignoreCase = true) }.id
        } else {
            resolveSelectedCatalogConfigurationId(
                definition = definition,
                draftOptions = draftByDefinition[definition.id],
                previousConfigurationId = previousInfo?.catalogConfigurationId,
                initialConfigurationId = initialCatalogConfigurationId.takeIf {
                    initialCatalogDefinitionId == null || initialCatalogDefinitionId == definition.id
                },
            )
        }
        val info = exactInfo(catalog, definition, configurationId) ?: previousInfo
        if (info != null) {
            val key = info.catalogConfigurationId?.takeIf { it.isNotBlank() } ?: info.id
            restored[key] = info
        }
    }
    return restored
}

private fun exactInfo(
    catalog: ExerciseCatalogV2,
    definition: ExerciseDefinitionV2,
    configurationId: String?,
): ExerciseMuscleInfo? = configurationId?.let {
    catalog.toLegacySelection(
        ExerciseSelectionV2(
            definitionId = definition.id,
            configurationId = it,
            catalogRevision = catalog.catalogRevision,
        ),
    )
}

internal fun isValidPendingCatalogSelection(
    catalog: ExerciseCatalogV2,
    info: ExerciseMuscleInfo,
): Boolean {
    if (info.isCustom) return true
    val definition = catalog.families.asSequence().flatMap { it.definitions.asSequence() }
        .firstOrNull { candidate ->
            candidate.id == info.catalogDefinitionId || candidate.configurations.any { it.id == info.catalogConfigurationId || it.id == info.id }
        } ?: return false
    val configurationId = info.catalogConfigurationId?.takeIf(String::isNotBlank) ?: info.id
    val configuration = definition.configurations.firstOrNull { it.id == configurationId } ?: return false
    return if (definition.optionAxes.isEmpty()) {
        definition.configurations.size == 1 && definition.configurations.single().id == configurationId ||
            explicitConfigurationChoices(definition).any { it.id == configurationId }
    } else {
        exactCatalogConfigurationId(definition, configuration.selectedOptions) == configurationId
    }
}

private fun draftAfterAxisSelection(
    definition: ExerciseDefinitionV2,
    selectedOptions: Map<String, String>,
    axis: String,
    value: String,
): Map<String, String> {
    if (ExerciseCatalogAxisPolicy.isOptionalAxis(axis) && selectedOptions[axis] == value) {
        return selectedOptions - axis
    }
    val candidate = (selectedOptions - axis) + (axis to value)
    if (definition.configurations.any { configuration ->
            candidate.all { (key, selected) -> configuration.selectedOptions[key] == selected }
        }) {
        return candidate
    }

    val configurationsWithChoice = definition.configurations.filter {
        it.selectedOptions[axis] == value
    }
    if (configurationsWithChoice.isEmpty()) return selectedOptions

    val result = candidate.toMutableMap()
    selectedOptions.keys
        .filter { it != axis }
        .filter { key ->
            configurationsWithChoice.none {
                it.selectedOptions[key] == selectedOptions[key]
            }
        }
        .forEach(result::remove)
    while (result.size > 1 && definition.configurations.none { configuration ->
            result.all { (key, selected) -> configuration.selectedOptions[key] == selected }
        }) {
        result.keys.firstOrNull { it != axis }?.let(result::remove) ?: break
    }
    return result
}
