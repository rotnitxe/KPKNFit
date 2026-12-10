package com.example.kpkn.screens.progress

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kpkn.data.exercises.ExerciseTechniqueImageLookup
import com.example.kpkn.data.exercises.approvedExerciseCatalogV2
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.domain.training.*
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.entreno.SymbolPalette
import com.example.kpkn.screens.onboarding.design.entreno.plan.PatternGlyph
import com.example.kpkn.screens.onboarding.design.entreno.plan.exercisePatternOf
import com.example.kpkn.screens.progress.design.charts.AdaptiveMetricItem
import com.example.kpkn.screens.progress.design.charts.EffortDisplayScale
import com.example.kpkn.screens.progress.design.charts.EffortScaleMiniToggle
import com.example.kpkn.screens.progress.design.charts.KpknAdaptiveMetricStrip
import com.example.kpkn.screens.progress.design.charts.formatPrimary
import com.example.kpkn.screens.progress.design.charts.formatSecondary
import com.example.kpkn.screens.progress.design.charts.formatValue
import com.example.kpkn.screens.progress.design.charts.opposite
import com.example.kpkn.ui.components.KpknSheet
import com.example.kpkn.ui.components.LocalKpknSheetDismiss
import com.example.kpkn.ui.components.icons.KpknLineIcons
import com.example.kpkn.ui.components.kpknGlass
import com.example.kpkn.ui.design.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlin.math.abs

val LocalExerciseProgressOpener = staticCompositionLocalOf<(String?) -> Unit> { {} }

@Composable
fun ExerciseProgressRoute(
    exerciseId: String?,
    onBack: () -> Unit,
    programId: String? = null,
) {
    val vm: ExerciseProgressViewModel = viewModel(
        key = "exercise-progress:${exerciseId.orEmpty()}:${programId.orEmpty()}",
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ExerciseProgressViewModel(exerciseId = exerciseId, programId = programId) as T
        },
    )
    val state by vm.state.collectAsState()
    ExerciseProgressScreen(
        state = state,
        onExercise = vm::selectExercise,
        onMetric = vm::selectMetric,
        onWindow = vm::selectWindow,
        onPoint = vm::selectPoint,
        onBack = onBack,
        onSearchQueryChange = vm::setSearchQuery,
        onToggleDirectory = vm::toggleDirectory,
        onMuscleFilter = vm::selectMuscleFilter,
        onSortOrder = vm::selectSortOrder,
        onTrajectoryFilter = vm::selectTrajectoryFilter,
        onEffortScaleChange = vm::selectEffortScale,
    )
}

private fun modeTitle(mode: LoadModeV2): String = when (mode) {
    LoadModeV2.LOAD -> "Carga externa"
    LoadModeV2.BODYWEIGHT -> "Peso corporal"
    LoadModeV2.LASTRE -> "Lastre"
    LoadModeV2.ASSISTED -> "Asistencia"
}

@Composable
private fun rememberChoiceThumbnailResId(choice: ExerciseProgressChoice): Int? = remember(
    choice.id,
    choice.catalogDefinitionId,
    choice.catalogConfigurationId,
    choice.exerciseDbId,
    choice.selectedAspects,
) {
    val resolvedConfigId = choice.catalogConfigurationId
        ?: choice.id.removePrefix("configuration:").takeIf { it != choice.id }
    val resolvedDefId = choice.catalogDefinitionId
        ?: choice.id.removePrefix("definition:").takeIf { it != choice.id }
    val selectedImpl = choice.selectedAspects["implement"]
    ExerciseTechniqueImageLookup.resolveImageResId(
        catalogDefinitionId = resolvedDefId,
        exerciseDbId = choice.exerciseDbId,
        exerciseId = resolvedConfigId ?: resolvedDefId ?: choice.id,
        catalogConfigurationId = resolvedConfigId,
        selectedImplementation = selectedImpl,
    ) ?: approvedExerciseCatalogV2()?.let { catalog ->
        val definition = catalog.families.asSequence()
            .flatMap { it.definitions.asSequence() }
            .firstOrNull { def ->
                (resolvedDefId != null && def.id == resolvedDefId) ||
                    (resolvedConfigId != null && def.configurations.any { it.id == resolvedConfigId })
            }
        definition?.let { def ->
            ExerciseTechniqueImageLookup.resolveRepresentativeImageResId(
                definition = def,
                resolvedConfigurationId = resolvedConfigId ?: def.defaultConfigurationId,
                selectedOptions = choice.selectedAspects,
            )
        }
    }
}

@Composable
private fun ExerciseHubThumbnail(
    choice: ExerciseProgressChoice,
    size: Dp = 52.dp,
) {
    val thumbnailResId = rememberChoiceThumbnailResId(choice)
    val pattern = remember(choice.name) { exercisePatternOf(choice.name) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(KpknSurface.inset)
            .border(1.dp, KpknSurface.moduleBorder, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnailResId != null) {
            Image(
                painter = painterResource(thumbnailResId),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                contentScale = ContentScale.Fit,
            )
        } else {
            PatternGlyph(
                pattern = pattern,
                accent = SymbolPalette.musculo,
                modifier = Modifier.size(size * 0.62f),
            )
        }
    }
}

@Composable
fun ExerciseProgressScreen(
    state: ExerciseProgressUiState,
    onExercise: (String) -> Unit,
    onMetric: (ExerciseProgressMetric) -> Unit,
    onWindow: (ExerciseProgressWindow) -> Unit,
    onPoint: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSearchQueryChange: (String) -> Unit = {},
    onToggleDirectory: (Boolean) -> Unit = {},
    onMuscleFilter: (String?) -> Unit = {},
    onSortOrder: (ExerciseProgressSort) -> Unit = {},
    onTrajectoryFilter: (String) -> Unit = {},
    onEffortScaleChange: (EffortDisplayScale) -> Unit = {},
) {
    val hazeState = remember { HazeState() }
    val scrollState = rememberScrollState()
    var showRulesSheet by remember { mutableStateOf(false) }
    var showAllRecordsSheet by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(KpknSurface.canvas),
    ) {
        // Contenido principal bajo hazeSource para la barra superior flotante
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(KpknSurface.canvas)
                .hazeSource(state = hazeState)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(start = 16.dp, end = 16.dp, top = 76.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.loading) {
                Text("Cargando historial…", style = KpknType.body, color = WizardColors.textMuted)
                return@Column
            }

            if (state.showDirectory && state.choices.isNotEmpty()) {
                ExerciseProgressHubSection(
                    state = state,
                    onSearchQueryChange = onSearchQueryChange,
                    onMuscleFilter = onMuscleFilter,
                    onSortOrder = onSortOrder,
                    onSelectExercise = { id ->
                        onExercise(id)
                        onToggleDirectory(false)
                    },
                    effortScale = state.effortScale,
                )
            } else {
                ExerciseProgressDetailSection(
                    state = state,
                    onMetric = onMetric,
                    onWindow = onWindow,
                    onPoint = onPoint,
                    onOpenDirectory = { onToggleDirectory(true) },
                    onTrajectoryFilter = onTrajectoryFilter,
                    onEffortScaleChange = onEffortScaleChange,
                    onOpenRules = { showRulesSheet = true },
                    onOpenAllRecords = { showAllRecordsSheet = true },
                )
            }
        }

        // Barra superior flotante en cápsula de vidrio KPKN (hermana directa del hazeSource)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth()
                .kpknGlass(hazeState, RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = "Volver" }
                    .clickable(role = Role.Button) {
                        if (state.showDirectory && state.report?.choice != null && state.choices.size > 1) {
                            onToggleDirectory(false)
                        } else {
                            onBack()
                        }
                    }
                    .testTag("progress-back-button"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(KpknSurface.inset)
                        .border(1.dp, KpknSurface.moduleBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = KpknLineIcons.ChevronLeft,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = WizardColors.text,
                    )
                }
            }
            Text(
                text = "Progreso por ejercicio",
                style = KpknType.bodyStrong,
                color = WizardColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (state.choices.size > 1) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(KpknSurface.inset)
                        .border(1.dp, KpknSurface.moduleBorder, RoundedCornerShape(999.dp))
                        .clickable(role = Role.Button) { onToggleDirectory(!state.showDirectory) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = if (state.showDirectory) "Ver detalle" else "Hub (${state.choices.size})",
                        style = KpknType.caption,
                        color = WizardColors.text,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (showRulesSheet) {
            KpknSheet(onDismissRequest = { showRulesSheet = false }) {
                val dismiss = LocalKpknSheetDismiss.current ?: { showRulesSheet = false }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Cómo calculamos tu progreso",
                        style = KpknType.title,
                        color = WizardColors.text,
                    )
                    Text(
                        text = "• Se excluyen series saltadas, fallidas, calentamientos y registros inválidos.",
                        style = KpknType.body,
                        color = WizardColors.textMuted,
                    )
                    Text(
                        text = "• No mezclamos modalidades distintas (p. ej. asistido vs. lastre) ni configuraciones diferentes.",
                        style = KpknType.body,
                        color = WizardColors.textMuted,
                    )
                    Text(
                        text = "• En Peso máx. y Mejor serie, la línea discontinua indica un cambio de rango de repeticiones; usa las píldoras superiores para aislar cada rango.",
                        style = KpknType.body,
                        color = WizardColors.textMuted,
                    )
                    Text(
                        text = "• El badge verde en la curva marca exclusivamente el récord absoluto del intervalo; la media mostrada es el promedio aritmético real de tus sesiones.",
                        style = KpknType.body,
                        color = WizardColors.textMuted,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        KpknTextAction(text = "Listo", onClick = dismiss)
                    }
                }
            }
        }

        val currentReport = state.report
        if (showAllRecordsSheet && currentReport != null && currentReport.records.isNotEmpty()) {
            KpknSheet(onDismissRequest = { showAllRecordsSheet = false }) {
                val dismiss = LocalKpknSheetDismiss.current ?: { showAllRecordsSheet = false }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Mejores marcas comparables",
                        style = KpknType.title,
                        color = WizardColors.text,
                    )
                    Text(
                        text = "Por trayectoria y rango; los empates conservan la primera fecha.",
                        style = KpknType.caption,
                        color = WizardColors.textMuted,
                    )
                    currentReport.records.forEachIndexed { idx, record ->
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(Color.White.copy(alpha = 0.08f)),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${record.metric.title}: ${formatProgressNumber(record.point.value)} ${progressPointUnit(record.point, record.metric)}",
                                style = KpknType.bodyStrong.copy(fontFeatureSettings = "'tnum' 1"),
                                color = WizardColors.text,
                            )
                            Text(
                                text = "${ExerciseProgressChartModel.formatFullHumanDate(record.point.date)} · ${record.point.session} · ${modeTitle(record.point.mode)}",
                                style = KpknType.caption,
                                color = WizardColors.textMuted,
                            )
                            if (record.metric == ExerciseProgressMetric.BEST_SET || record.metric == ExerciseProgressMetric.MAX_REPS) {
                                Text(
                                    text = record.point.explanation,
                                    style = KpknType.caption,
                                    color = WizardColors.textMuted,
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        KpknTextAction(text = "Listo", onClick = dismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseProgressHubSection(
    state: ExerciseProgressUiState,
    onSearchQueryChange: (String) -> Unit,
    onMuscleFilter: (String?) -> Unit,
    onSortOrder: (ExerciseProgressSort) -> Unit,
    onSelectExercise: (String) -> Unit,
    effortScale: EffortDisplayScale = EffortDisplayScale.RIR,
) {
    val positiveColor = Color(0xFF7FE3B0)
    val choices = state.filteredChoices
    val selectedId = state.report?.choice?.id
    val loggedCount = state.choices.count { it.sessions > 0 }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("progress-hub-root"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Hub de progreso histórico",
                style = KpknType.title,
                color = WizardColors.text,
            )
            Text(
                text = "Tu evolución por ejercicio, récords comparables y curva visual de fuerza.",
                style = KpknType.caption,
                color = WizardColors.textMuted,
            )
        }

        // Pulso semanal de actividad (8 semanas) con franja métrica adaptativa sin cajas anidadas
        KpknModule(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pulso de actividad · 8 semanas",
                    style = KpknType.eyebrow,
                    color = WizardColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${state.totalSessionsInWindow} sesiones",
                    style = KpknType.caption.copy(fontFeatureSettings = "'tnum' 1"),
                    color = SymbolPalette.musculo,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(10.dp))
            WeeklyActivityPulseBars(
                counts = state.weeklySessionCounts,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Spacer(Modifier.height(10.dp))
            KpknAdaptiveMetricStrip(
                items = listOf(
                    AdaptiveMetricItem(label = "Ejercicios", value = "$loggedCount", footer = "con registro"),
                    AdaptiveMetricItem(label = "Sesiones (8s)", value = "${state.totalSessionsInWindow}", footer = "en ventana"),
                    AdaptiveMetricItem(
                        label = "Mejoras 30d",
                        value = "${state.recentPrCount}",
                        footer = "récords",
                        valueColor = if (state.recentPrCount > 0) positiveColor else WizardColors.text,
                    ),
                ),
            )
        }

        // Buscador nativo KPKN
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(KpknSurface.module)
                .border(1.dp, KpknSurface.moduleBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = KpknLineIcons.Search,
                contentDescription = null,
                tint = WizardColors.textMuted,
                modifier = Modifier.size(18.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                if (state.searchQuery.isEmpty()) {
                    Text(
                        text = "Buscar ejercicio, músculo o variante…",
                        style = KpknType.body,
                        color = WizardColors.textMuted,
                    )
                }
                BasicTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = KpknType.body.copy(color = WizardColors.text),
                    cursorBrush = SolidColor(WizardColors.text),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.searchQuery.isNotEmpty()) {
                Text(
                    text = "Limpiar",
                    style = KpknType.caption,
                    color = WizardColors.textMuted,
                    modifier = Modifier.clickable { onSearchQueryChange("") },
                )
            }
        }

        // Filtro por grupo muscular
        if (state.availableMuscles.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KpknChip(
                    text = "Todos",
                    selected = state.selectedMuscle == null,
                    onClick = { onMuscleFilter(null) },
                )
                state.availableMuscles.forEach { muscle ->
                    KpknChip(
                        text = muscle,
                        selected = state.selectedMuscle.equals(muscle, ignoreCase = true),
                        onClick = { onMuscleFilter(muscle) },
                    )
                }
            }
        }

        // Ordenación del Hub
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExerciseProgressSort.entries.forEach { option ->
                KpknChip(
                    text = option.label,
                    selected = state.sortOrder == option,
                    onClick = { onSortOrder(option) },
                )
            }
        }

        if (choices.isEmpty()) {
            KpknModule(Modifier.fillMaxWidth()) {
                Text(
                    text = if (state.searchQuery.isNotBlank()) {
                        "Ningún ejercicio coincide con «${state.searchQuery}»."
                    } else {
                        "No hay ejercicios con el filtro aplicado."
                    },
                    style = KpknType.body,
                    color = WizardColors.textMuted,
                )
            }
        } else {
            val logged = choices.filter { it.sessions > 0 }
            val plannedOnly = choices.filter { it.sessions == 0 }

            if (logged.isNotEmpty()) {
                Text(
                    text = "REGISTRADOS (${logged.size})",
                    style = KpknType.eyebrow,
                    color = WizardColors.textMuted,
                )
                logged.forEach { choice ->
                    ExerciseHubChoiceCard(
                        choice = choice,
                        isSelected = choice.id == selectedId,
                        positiveColor = positiveColor,
                        effortScale = effortScale,
                        onClick = { onSelectExercise(choice.id) },
                    )
                }
            }

            if (plannedOnly.isNotEmpty()) {
                Text(
                    text = "PLANIFICADOS SIN REGISTROS (${plannedOnly.size})",
                    style = KpknType.eyebrow,
                    color = WizardColors.textMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
                plannedOnly.forEach { choice ->
                    ExerciseHubChoiceCard(
                        choice = choice,
                        isSelected = choice.id == selectedId,
                        positiveColor = positiveColor,
                        effortScale = effortScale,
                        onClick = { onSelectExercise(choice.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExerciseHubChoiceCard(
    choice: ExerciseProgressChoice,
    isSelected: Boolean,
    positiveColor: Color,
    effortScale: EffortDisplayScale,
    onClick: () -> Unit,
) {
    KpknModule(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isSelected) Modifier.border(1.dp, SymbolPalette.musculo.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                else Modifier,
            )
            .testTag("progress-hub-card-${choice.id}")
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExerciseHubThumbnail(choice = choice, size = 54.dp)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = choice.name,
                        style = KpknType.bodyStrong.copy(lineBreak = LineBreak.Heading),
                        color = WizardColors.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (choice.hasRecentPr) {
                        ExerciseSetBadge("PR", positiveColor)
                    }
                }
                val subtitle = listOfNotNull(
                    choice.primaryMuscle,
                    choice.configuration.takeIf(String::isNotBlank),
                ).joinToString(" · ").ifBlank { "Configuración estándar" }
                Text(
                    text = subtitle,
                    style = KpknType.caption,
                    color = WizardColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val metaText = if (choice.sessions > 0) {
                    buildString {
                        append("${choice.sessions} ${if (choice.sessions == 1) "sesión" else "sesiones"}")
                        if (choice.totalSets > 0) append(" · ${choice.totalSets} series")
                        choice.avgRir?.let { append(" · ${effortScale.formatPrimary(it)}") }
                    }
                } else {
                    "En programa · sin registros aún"
                }
                Text(
                    text = metaText,
                    style = KpknType.caption,
                    color = WizardColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (choice.sparkline.isNotEmpty() || choice.latestE1rm != null || choice.sessions > 0) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (choice.sparkline.isNotEmpty()) {
                        ExerciseMiniSparkline(
                            values = choice.sparkline,
                            modifier = Modifier
                                .width(58.dp)
                                .height(26.dp),
                        )
                    }
                    choice.latestE1rm?.let { e1rm ->
                        Text(
                            text = "${formatProgressNumber(e1rm)} kg",
                            style = KpknType.bodyStrong,
                            color = WizardColors.text,
                        )
                    }
                    choice.deltaE1rm?.let { delta ->
                        val sign = if (delta > 0.005) "+" else ""
                        Text(
                            text = "$sign${formatProgressNumber(delta)} kg",
                            style = KpknType.caption,
                            color = if (delta > 0.005) positiveColor else WizardColors.textMuted,
                        )
                    } ?: if (choice.sessions > 0 && choice.latestE1rm == null) {
                        Text(
                            text = "${choice.sessions} ses.",
                            style = KpknType.caption,
                            color = WizardColors.textMuted,
                        )
                    } else null
                }
            }
        }
    }
}

private val PrimaryMetricOrder = listOf(
    ExerciseProgressMetric.E1RM,
    ExerciseProgressMetric.MAX_WEIGHT,
    ExerciseProgressMetric.VOLUME,
    ExerciseProgressMetric.EFFORT,
    ExerciseProgressMetric.BEST_SET,
    ExerciseProgressMetric.MAX_REPS,
    ExerciseProgressMetric.SETS,
    ExerciseProgressMetric.ROM,
    ExerciseProgressMetric.DURATION,
    ExerciseProgressMetric.DISTANCE,
)

private val HighlightRecordOrder = listOf(
    ExerciseProgressMetric.E1RM,
    ExerciseProgressMetric.MAX_WEIGHT,
    ExerciseProgressMetric.VOLUME,
    ExerciseProgressMetric.BEST_SET,
    ExerciseProgressMetric.MAX_REPS,
)

@Composable
private fun ExerciseProgressDetailSection(
    state: ExerciseProgressUiState,
    onMetric: (ExerciseProgressMetric) -> Unit,
    onWindow: (ExerciseProgressWindow) -> Unit,
    onPoint: (Int) -> Unit,
    onOpenDirectory: () -> Unit,
    onTrajectoryFilter: (String) -> Unit,
    onEffortScaleChange: (EffortDisplayScale) -> Unit,
    onOpenRules: () -> Unit,
    onOpenAllRecords: () -> Unit,
) {
    val report = state.report
    val choice = report?.choice
    val meta = report?.timelineMeta
    val adherence = report?.adherence
    val positiveColor = Color(0xFF7FE3B0)
    var showAllSessions by rememberSaveable(choice?.id) { mutableStateOf(false) }

    if (choice == null || (report.points.isEmpty() && choice.sessions == 0)) {
        Text(
            text = "Todavía no hay sesiones de este ejercicio. Su progreso aparecerá al registrarlas.",
            style = KpknType.body,
            color = WizardColors.textMuted,
        )
    }

    // 1. Hero compacto con miniatura, nombre y metadato temporal con fecha humana
    KpknModule(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (choice != null) {
                ExerciseHubThumbnail(choice = choice, size = 52.dp)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = choice?.name ?: "Elige un ejercicio",
                        style = KpknType.title.copy(lineBreak = LineBreak.Heading),
                        color = WizardColors.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.choices.size > 1) {
                        Spacer(Modifier.width(8.dp))
                        KpknTextAction(
                            text = "Cambiar",
                            onClick = onOpenDirectory,
                        )
                    }
                }
                choice?.let {
                    val subtitle = listOfNotNull(
                        it.primaryMuscle,
                        it.configuration.takeIf(String::isNotBlank),
                    ).joinToString(" · ").ifBlank { "Sin detalle de configuración en el registro" }
                    Text(
                        text = subtitle,
                        style = KpknType.caption,
                        color = WizardColors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (meta != null && (meta.firstLoggedDate != null || meta.firstPlannedDate != null)) {
                    val timelineBadge = buildString {
                        meta.firstLoggedDate?.let { d ->
                            append("Desde ${ExerciseProgressChartModel.formatHumanDate(d)} · ${meta.totalSessions} ses. · ${meta.totalEffectiveSets} series")
                        }
                        if (meta.firstPlannedDate != null) {
                            if (isNotEmpty()) append(" · ")
                            append("Plan desde ${ExerciseProgressChartModel.formatHumanDate(meta.firstPlannedDate)}")
                        }
                    }
                    Text(
                        text = timelineBadge,
                        style = KpknType.caption.copy(fontFeatureSettings = "'tnum' 1"),
                        color = SymbolPalette.musculo,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    // 2. Lienzo interactivo principal + selector temporal compacto + chips de métrica
    if (report != null) {
        KpknModule(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = report.metric.title.uppercase(),
                    style = KpknType.eyebrow,
                    color = WizardColors.textMuted,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("exercise-rules-info-button")
                        .semantics { contentDescription = "Cómo se calcula el progreso" }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = onOpenRules,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = KpknLineIcons.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = WizardColors.textMuted,
                    )
                }
            }

            KpknSegmentedControl(
                options = ExerciseProgressWindow.entries.map { it.shortLabel },
                descriptions = ExerciseProgressWindow.entries.map { it.title },
                selectedIndex = state.window.ordinal,
                onSelect = { onWindow(ExerciseProgressWindow.entries[it]) },
                size = KpknSegmentedSize.Compact,
            )

            if (report.points.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                ExerciseProgressInteractiveChart(
                    points = report.points,
                    metric = report.metric,
                    selectedIndex = state.selectedPoint,
                    onSelectPoint = onPoint,
                    report = report,
                    selectedTrajectoryFilter = state.selectedTrajectoryFilter,
                    onSelectTrajectoryFilter = onTrajectoryFilter,
                    effortScale = state.effortScale,
                    onEffortScaleChange = onEffortScaleChange,
                )
            }

            if (report.insufficient) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Sin datos suficientes: hacen falta dos sesiones comparables. Mostramos lo registrado.",
                    style = KpknType.caption,
                    color = WizardColors.textMuted,
                )
            }

            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Spacer(Modifier.height(10.dp))

            val orderedMetrics = remember(report.available) {
                PrimaryMetricOrder.filter { it in report.available }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                orderedMetrics.forEach { metric ->
                    KpknChip(
                        text = metric.title,
                        selected = report.metric == metric,
                        onClick = { onMetric(metric) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("progress-metric-${metric.name}"),
                    )
                }
            }
        }
    }

    // 3. Resumen del período unificado (4 métricas adaptativas + barras de precisión + 3 mejores marcas)
    if (report != null && meta != null && meta.totalSessions > 0) {
        val e1rmRecord = report.records.firstOrNull { it.metric == ExerciseProgressMetric.E1RM }
            ?: report.records.firstOrNull()
        val deltaText = choice?.deltaE1rm?.let { d ->
            val sign = if (d > 0.005) "+" else ""
            "$sign${formatProgressNumber(d)} kg vs. inicio"
        } ?: "${meta.totalSessions} sesiones"

        val tonnageParts = if (meta.totalTonnageKg >= 1000.0) {
            formatProgressNumber(meta.totalTonnageKg / 1000.0) to " t"
        } else {
            formatProgressNumber(meta.totalTonnageKg) to " kg"
        }

        val effortValue = meta.avgRir?.let { state.effortScale.formatValue(it) } ?: "—"
        val effortFooter = meta.avgRir?.let { state.effortScale.formatSecondary(it) } ?: "Sin reserva declarada"

        val complianceValue = adherence?.setsCompliancePct?.let { "$it%" }
            ?: "${meta.totalEffectiveSets} series"
        val complianceSub = if (adherence != null && adherence.setsPlanned > 0) {
            "${adherence.setsDone}/${adherence.setsPlanned} series del plan"
        } else {
            "${formatProgressNumber(meta.avgFrequencyPerWeek)} ses./sem."
        }

        KpknModule(Modifier.fillMaxWidth()) {
            KpknModuleHeader(
                label = "Resumen del periodo",
                action = {
                    EffortScaleMiniToggle(
                        scale = state.effortScale,
                        onSelect = onEffortScaleChange,
                    )
                },
            )
            Spacer(Modifier.height(6.dp))
            KpknAdaptiveMetricStrip(
                items = listOf(
                    AdaptiveMetricItem(
                        label = e1rmRecord?.metric?.title ?: "Mejor marca",
                        value = e1rmRecord?.let { formatProgressNumber(it.point.value) } ?: "—",
                        unit = e1rmRecord?.let { " ${progressPointUnit(it.point, it.metric)}" },
                        footer = deltaText,
                        valueColor = if ((choice?.deltaE1rm ?: 0.0) > 0.05) positiveColor else WizardColors.text,
                    ),
                    AdaptiveMetricItem(
                        label = "Tonelaje total",
                        value = tonnageParts.first,
                        unit = tonnageParts.second,
                        footer = "${meta.totalEffectiveSets} series efectivas",
                    ),
                ),
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Spacer(Modifier.height(10.dp))
            KpknAdaptiveMetricStrip(
                items = listOf(
                    AdaptiveMetricItem(
                        label = "${state.effortScale.label} medio",
                        value = effortValue,
                        footer = effortFooter,
                        interactiveHint = true,
                        onClick = { onEffortScaleChange(state.effortScale.opposite()) },
                    ),
                    AdaptiveMetricItem(
                        label = "Cumplimiento",
                        value = complianceValue,
                        footer = complianceSub,
                    ),
                ),
            )

            if (adherence != null && (adherence.repsInTargetPct != null || adherence.rirHitRatePct != null)) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.08f)),
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    adherence.repsInTargetPct?.let { repsPct ->
                        ExerciseAdherenceBar(
                            label = "Reps en rango objetivo",
                            valueLabel = "$repsPct%",
                            percentage = repsPct,
                        )
                    }
                    adherence.rirHitRatePct?.let { rirPct ->
                        ExerciseAdherenceBar(
                            label = "Precisión de reserva (${state.effortScale.label} ±1)",
                            valueLabel = "$rirPct%",
                            percentage = rirPct,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Frecuencia media", style = KpknType.caption, color = WizardColors.textMuted)
                        Text(
                            text = "${formatProgressNumber(meta.avgFrequencyPerWeek)} ses./sem.",
                            style = KpknType.caption.copy(fontFeatureSettings = "'tnum' 1"),
                            color = WizardColors.text,
                        )
                    }
                }
            }

            if (report.records.isNotEmpty()) {
                val topRecords = remember(report.records) {
                    val seenMetrics = mutableSetOf<ExerciseProgressMetric>()
                    val prioritized = HighlightRecordOrder.mapNotNull { m ->
                        report.records.firstOrNull { it.metric == m }
                    } + report.records
                    prioritized.filter { seenMetrics.add(it.metric) }.take(3)
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.08f)),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "MEJORES MARCAS",
                        style = KpknType.eyebrow,
                        color = WizardColors.textMuted,
                    )
                    KpknTextAction(
                        text = "Ver todas",
                        onClick = onOpenAllRecords,
                    )
                }
                Spacer(Modifier.height(6.dp))
                KpknAdaptiveMetricStrip(
                    items = topRecords.map { rec ->
                        AdaptiveMetricItem(
                            label = rec.metric.title,
                            value = formatProgressNumber(rec.point.value),
                            unit = " ${progressPointUnit(rec.point, rec.metric)}",
                            footer = ExerciseProgressChartModel.formatHumanDate(rec.point.date),
                        )
                    },
                )
            }
        }
    }

    // 4. Sesiones recientes (colapsadas por defecto, separadas con hairline y fechas humanas)
    if (report != null && (report.sessionLogs.isNotEmpty() || report.points.isNotEmpty())) {
        KpknModule(Modifier.fillMaxWidth()) {
            val totalCount = if (report.sessionLogs.isNotEmpty()) report.sessionLogs.size else report.points.size
            KpknModuleHeader(
                label = "Sesiones recientes",
                action = {
                    Text(
                        text = "$totalCount ses.",
                        style = KpknType.caption.copy(fontFeatureSettings = "'tnum' 1"),
                        color = WizardColors.textMuted,
                    )
                },
            )
            val pointByLogId = remember(report.points) {
                report.points.associateBy { it.logId }
            }
            if (report.sessionLogs.isNotEmpty()) {
                val visibleLogs = if (showAllSessions) report.sessionLogs else report.sessionLogs.take(5)
                Column(Modifier.fillMaxWidth()) {
                    visibleLogs.forEachIndexed { idx, entry ->
                        var expanded by remember(entry.logId) { mutableStateOf(false) }
                        val matchedPoint = pointByLogId[entry.logId]
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(Color.White.copy(alpha = 0.08f)),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expanded = !expanded }
                                .padding(vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (matchedPoint?.breaksBefore == true) {
                                Text(
                                    text = "No comparable con lo anterior",
                                    style = KpknType.caption,
                                    color = WizardColors.textMuted,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${ExerciseProgressChartModel.formatHumanDate(entry.date)} · ${entry.sessionName}",
                                        style = KpknType.bodyStrong,
                                        color = WizardColors.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (matchedPoint?.isPr == true || entry.sets.any { it.isPr }) {
                                        ExerciseSetBadge("PR", positiveColor)
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${entry.setsDone}${entry.setsPlanned?.let { "/$it" }.orEmpty()} ser.",
                                        style = KpknType.caption.copy(fontFeatureSettings = "'tnum' 1"),
                                        color = WizardColors.textMuted,
                                    )
                                    Icon(
                                        imageVector = if (expanded) KpknLineIcons.ChevronUp else KpknLineIcons.ChevronDown,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = WizardColors.textMuted,
                                    )
                                }
                            }
                            val sessionMeta = buildList {
                                matchedPoint?.explanation?.takeIf(String::isNotBlank)?.let(::add)
                                if (entry.tonnageKg > 0.0) add("${formatProgressNumber(entry.tonnageKg)} kg")
                                entry.avgRir?.let { add(state.effortScale.formatPrimary(it)) }
                            }.joinToString(" · ")
                            if (sessionMeta.isNotEmpty()) {
                                Text(
                                    text = sessionMeta,
                                    style = KpknType.caption.copy(fontFeatureSettings = "'tnum' 1"),
                                    color = WizardColors.textMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            AnimatedVisibility(visible = expanded && entry.sets.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    entry.sets.forEach { setLog ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "S${setLog.setNumber} · ${setLog.displayLine}",
                                                style = KpknType.caption.copy(fontFeatureSettings = "'tnum' 1"),
                                                color = WizardColors.text,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (setLog.isPr) ExerciseSetBadge("PR", positiveColor)
                                                if (setLog.isFailure) ExerciseSetBadge("Fallo", WizardColors.text)
                                                if (setLog.isDropSet) ExerciseSetBadge("Drop", SymbolPalette.musculo)
                                                if (setLog.isRestPause) ExerciseSetBadge("R-P", SymbolPalette.musculo)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (report.sessionLogs.size > 5) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.08f)),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            KpknTextAction(
                                text = if (showAllSessions) "Mostrar menos" else "Ver todas (${report.sessionLogs.size})",
                                onClick = { showAllSessions = !showAllSessions },
                            )
                        }
                    }
                }
            } else {
                report.points.asReversed().forEachIndexed { idx, point ->
                    if (idx > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.08f)),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (point.breaksBefore) {
                            Text("No comparable con lo anterior", style = KpknType.caption, color = WizardColors.textMuted)
                        }
                        Text(
                            text = "${ExerciseProgressChartModel.formatHumanDate(point.date)} · ${point.session}${if (point.isPr) " · PR" else ""}",
                            style = KpknType.bodyStrong,
                            color = WizardColors.text,
                        )
                        Text(
                            text = point.explanation,
                            style = KpknType.caption,
                            color = WizardColors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseAdherenceBar(
    label: String,
    valueLabel: String,
    percentage: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = KpknType.caption, color = WizardColors.textMuted)
            Text(text = valueLabel, style = KpknType.bodyStrong, color = WizardColors.text)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(KpknSurface.inset),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((percentage / 100f).coerceIn(0.04f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(SymbolPalette.musculo),
            )
        }
    }
}

@Composable
private fun ExerciseSetBadge(
    text: String,
    tint: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = KpknType.caption,
            color = tint,
        )
    }
}
