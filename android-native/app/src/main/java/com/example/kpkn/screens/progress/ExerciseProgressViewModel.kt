package com.example.kpkn.screens.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.kpkn.data.exercises.catalogExerciseIndex
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.WorkoutLog
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.domain.exercises.normalizeExerciseIdentityToken
import com.example.kpkn.domain.exercises.resolvePrimaryMuscleLabel
import com.example.kpkn.domain.training.*
import com.example.kpkn.screens.progress.design.charts.EffortDisplayScale
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import java.time.ZoneId

data class ExerciseProgressUiState(
    val loading: Boolean = true,
    val choices: List<ExerciseProgressChoice> = emptyList(),
    val report: ExerciseProgressReport? = null,
    val window: ExerciseProgressWindow = ExerciseProgressWindow.QUARTER,
    val selectedPoint: Int? = null,
    val searchQuery: String = "",
    val showDirectory: Boolean = false,
    val programId: String? = null,
    val selectedMuscle: String? = null,
    val sortOrder: ExerciseProgressSort = ExerciseProgressSort.MOST_FREQUENT,
    val weeklySessionCounts: List<Int> = emptyList(),
    val totalSessionsInWindow: Int = 0,
    val recentPrCount: Int = 0,
    val availableMuscles: List<String> = emptyList(),
    val selectedTrajectoryFilter: String = ExerciseProgressChartModel.ALL_FILTER_KEY,
    val effortScale: EffortDisplayScale = EffortDisplayScale.RIR,
) {
    val filteredChoices: List<ExerciseProgressChoice>
        get() {
            val q = searchQuery.trim().lowercase()
            val filtered = choices.filter { choice ->
                val matchesQuery = q.isBlank() ||
                    choice.name.lowercase().contains(q) ||
                    choice.configuration.lowercase().contains(q) ||
                    (choice.primaryMuscle?.lowercase()?.contains(q) == true)
                val matchesMuscle = selectedMuscle == null ||
                    choice.primaryMuscle.equals(selectedMuscle, ignoreCase = true)
                matchesQuery && matchesMuscle
            }
            val comparator: Comparator<ExerciseProgressChoice> = when (sortOrder) {
                ExerciseProgressSort.MOST_FREQUENT ->
                    compareByDescending<ExerciseProgressChoice> { it.sessions }.thenBy { it.name }
                ExerciseProgressSort.RECENT ->
                    compareByDescending<ExerciseProgressChoice> { it.lastDate ?: LocalDate.MIN }
                        .thenByDescending { it.sessions }
                        .thenBy { it.name }
                ExerciseProgressSort.BIGGEST_GAIN ->
                    compareByDescending<ExerciseProgressChoice> { it.deltaE1rm ?: Double.NEGATIVE_INFINITY }
                        .thenByDescending { it.sessions }
                        .thenBy { it.name }
                ExerciseProgressSort.HIGHEST_LOAD ->
                    compareByDescending<ExerciseProgressChoice> { it.latestE1rm ?: Double.NEGATIVE_INFINITY }
                        .thenByDescending { it.sessions }
                        .thenBy { it.name }
                ExerciseProgressSort.ALPHA ->
                    compareBy<ExerciseProgressChoice> { it.sessions == 0 }.thenBy { it.name.lowercase() }
            }
            return filtered.sortedWith(comparator)
        }
}

private fun resolveChoicePrimaryMuscle(
    choice: ExerciseProgressChoice,
    catalog: Map<String, ExerciseMuscleInfo>,
): String? {
    if (catalog.isEmpty()) return null
    val candidates = listOfNotNull(
        choice.catalogConfigurationId,
        choice.exerciseDbId,
        choice.id.removePrefix("configuration:").takeIf { it != choice.id },
        choice.catalogDefinitionId,
        choice.id.removePrefix("definition:").takeIf { it != choice.id },
    )
    val direct = candidates.firstNotNullOfOrNull { key ->
        catalog[key] ?: catalog[key.lowercase()]
    }
    val resolved = direct ?: catalog.values.firstOrNull { info ->
        (choice.catalogDefinitionId != null && info.catalogDefinitionId == choice.catalogDefinitionId) ||
            normalizeExerciseIdentityToken(info.name) == normalizeExerciseIdentityToken(choice.name)
    } ?: return null
    return resolvePrimaryMuscleLabel(resolved).takeIf { it.isNotBlank() && it != "General" }
}

class ExerciseProgressViewModel(
    exerciseId: String? = null,
    history: Flow<List<WorkoutLog>> = runCatching { ProgramRepository.getInstance().history }.getOrElse { flowOf(emptyList()) },
    private val today: () -> LocalDate = { LocalDate.now() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    programs: Flow<List<Program>> = runCatching { ProgramRepository.getInstance().programs }.getOrElse { flowOf(emptyList()) },
    private val programId: String? = null,
) : ViewModel() {
    private data class Request(
        val exercise: String?,
        val metric: ExerciseProgressMetric = ExerciseProgressMetric.E1RM,
        val window: ExerciseProgressWindow = ExerciseProgressWindow.QUARTER,
        val showDirectory: Boolean = false,
        val searchQuery: String = "",
        val selectedMuscle: String? = null,
        val sortOrder: ExerciseProgressSort = ExerciseProgressSort.MOST_FREQUENT,
    )

    private data class ComputedHub(
        val choices: List<ExerciseProgressChoice>,
        val report: ExerciseProgressReport,
        val weeklyCounts: List<Int>,
        val totalSessionsInWindow: Int,
        val recentPrCount: Int,
        val availableMuscles: List<String>,
    )

    private val request = MutableStateFlow(
        Request(
            exercise = exerciseId,
            showDirectory = exerciseId == null,
        ),
    )
    private val _state = MutableStateFlow(
        ExerciseProgressUiState(
            showDirectory = exerciseId == null,
            programId = programId,
        ),
    )
    val state: StateFlow<ExerciseProgressUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(history, programs, request) { logs, progs, req ->
                Triple(logs, progs, req)
            }.collectLatest { (logs, progs, req) ->
                val result = withContext(compute) {
                    val now = today()
                    val tz = zone()
                    val catalog = runCatching { catalogExerciseIndex() }.getOrDefault(emptyMap())
                    val allChoices = ExerciseProgress.choices(
                        logs = logs,
                        today = now,
                        zone = tz,
                        programs = progs,
                        programId = programId,
                    ).map { choice ->
                        val muscle = choice.primaryMuscle ?: resolveChoicePrimaryMuscle(choice, catalog)
                        if (muscle != choice.primaryMuscle) choice.copy(primaryMuscle = muscle) else choice
                    }
                    val builtReport = ExerciseProgress.build(
                        logs = logs,
                        exerciseId = req.exercise,
                        metric = req.metric,
                        window = req.window,
                        today = now,
                        zone = tz,
                        programs = progs,
                        programId = programId,
                    )
                    val weekly = ExerciseProgress.weeklyActivity(logs = logs, weeks = 8, today = now, zone = tz)
                    val availableMuscles = allChoices.mapNotNull { it.primaryMuscle }.distinct().sorted()
                    ComputedHub(
                        choices = allChoices,
                        report = builtReport,
                        weeklyCounts = weekly,
                        totalSessionsInWindow = weekly.sum(),
                        recentPrCount = allChoices.count { it.hasRecentPr },
                        availableMuscles = availableMuscles,
                    )
                }
                _state.update { prev ->
                    val effectiveMuscle = req.selectedMuscle?.takeIf { it in result.availableMuscles }
                    val contextChanged = prev.report?.choice?.id != result.report.choice?.id ||
                        prev.report?.metric != result.report.metric
                    val nextFilter = if (contextChanged) {
                        ExerciseProgressChartModel.ALL_FILTER_KEY
                    } else {
                        prev.selectedTrajectoryFilter
                    }
                    val projectedSize = ExerciseProgressChartModel.project(
                        report = result.report,
                        activeFilterKey = nextFilter,
                        effortScale = prev.effortScale,
                    ).points.size
                    ExerciseProgressUiState(
                        loading = false,
                        choices = result.choices,
                        report = result.report,
                        window = req.window,
                        selectedPoint = if (contextChanged) null else prev.selectedPoint?.takeIf { it in 0 until projectedSize },
                        searchQuery = req.searchQuery,
                        showDirectory = req.showDirectory && result.choices.isNotEmpty(),
                        programId = programId,
                        selectedMuscle = effectiveMuscle,
                        sortOrder = req.sortOrder,
                        weeklySessionCounts = result.weeklyCounts,
                        totalSessionsInWindow = result.totalSessionsInWindow,
                        recentPrCount = result.recentPrCount,
                        availableMuscles = result.availableMuscles,
                        selectedTrajectoryFilter = nextFilter,
                        effortScale = prev.effortScale,
                    )
                }
            }
        }
    }

    fun selectExercise(id: String) {
        _state.update { it.copy(selectedPoint = null, selectedTrajectoryFilter = ExerciseProgressChartModel.ALL_FILTER_KEY) }
        request.update { it.copy(exercise = id, showDirectory = false) }
    }

    fun selectMetric(metric: ExerciseProgressMetric) {
        _state.update { it.copy(selectedPoint = null, selectedTrajectoryFilter = ExerciseProgressChartModel.ALL_FILTER_KEY) }
        request.update { it.copy(metric = metric) }
    }

    fun selectWindow(window: ExerciseProgressWindow) {
        request.update { it.copy(window = window) }
    }

    fun selectPoint(index: Int) {
        _state.update { state ->
            val maxSize = state.report?.let {
                ExerciseProgressChartModel.project(it, state.selectedTrajectoryFilter, state.effortScale).points.size
            } ?: 0
            state.copy(selectedPoint = index.takeIf { it in 0 until maxSize })
        }
    }

    fun selectTrajectoryFilter(filterKey: String) {
        _state.update { state ->
            state.copy(
                selectedTrajectoryFilter = filterKey,
                selectedPoint = null,
            )
        }
    }

    fun selectEffortScale(scale: EffortDisplayScale) {
        _state.update { it.copy(effortScale = scale) }
    }

    fun setSearchQuery(query: String) {
        request.update { it.copy(searchQuery = query) }
    }

    fun toggleDirectory(show: Boolean) {
        request.update { it.copy(showDirectory = show) }
    }

    fun selectMuscleFilter(muscle: String?) {
        request.update { current ->
            val next = if (current.selectedMuscle.equals(muscle, ignoreCase = true)) null else muscle
            current.copy(selectedMuscle = next)
        }
    }

    fun selectSortOrder(sortOrder: ExerciseProgressSort) {
        request.update { it.copy(sortOrder = sortOrder) }
    }
}
