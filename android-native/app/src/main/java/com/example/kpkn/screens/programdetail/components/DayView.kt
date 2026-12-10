package com.example.kpkn.screens.programdetail.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.kpkn.data.exercises.catalogExerciseIndex
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.Session
import com.example.kpkn.domain.exercises.resolveCatalogInfoForDisplay
import com.example.kpkn.domain.text.SpanishPlurals
import com.example.kpkn.domain.training.ProgramCalendarEngine
import com.example.kpkn.domain.training.SessionDurationEstimator
import com.example.kpkn.domain.training.StartDaySessionMode
import com.example.kpkn.domain.training.StartDayTemporalScope
import com.example.kpkn.domain.training.WeekWithMeta
import com.example.kpkn.screens.programdetail.design.AgendaRow
import com.example.kpkn.screens.programdetail.design.ProgramAnchoredMenuItem
import com.example.kpkn.screens.programdetail.design.ProgramDayDateSheet
import com.example.kpkn.screens.programdetail.design.ProgramDayModule
import com.example.kpkn.screens.programdetail.design.ProgramDayUi
import com.example.kpkn.screens.programdetail.design.ProgramItemMenu
import com.example.kpkn.screens.programdetail.design.ProgramOffScheduleDialog
import com.example.kpkn.screens.programdetail.design.ProgramRestRunRow
import com.example.kpkn.screens.programdetail.design.ProgramRestoreSessionDialog
import com.example.kpkn.screens.programdetail.design.ProgramSessionDragCard
import com.example.kpkn.screens.programdetail.design.ProgramSessionUi
import com.example.kpkn.screens.programdetail.design.ProgramSessionMenuSheet
import com.example.kpkn.screens.programdetail.design.ProgramStartDayDialog
import com.example.kpkn.screens.programdetail.design.capitalizedDayName
import com.example.kpkn.screens.programdetail.design.sessionMenuSubtitle
import com.example.kpkn.ui.components.icons.KpknLineIcons
import com.example.kpkn.ui.components.LocalKpknOverlayHost
import com.example.kpkn.ui.tour.TourAnchors
import com.example.kpkn.ui.tour.TourIds
import com.example.kpkn.ui.tour.TourUiState
import androidx.compose.runtime.collectAsState
import com.example.kpkn.screens.programdetail.design.ScheduleCopy
import com.example.kpkn.screens.programdetail.design.agendaRows
import com.example.kpkn.screens.programdetail.design.dayDateSheetTitle
import com.example.kpkn.screens.programdetail.design.scheduleCopy
import com.example.kpkn.screens.programdetail.design.sessionFocus
import com.example.kpkn.screens.programdetail.design.sessionProposalLabel
import com.example.kpkn.screens.drag.DropInsertionStop
import com.example.kpkn.screens.drag.resolveDropInsertion
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.math.abs
import kotlin.math.roundToInt

data class DayInfo(
    val id: Int,
    val name: String,
    val short: String,
)

val DAYS_OF_WEEK = listOf(
    DayInfo(1, "Lunes", "Lun"),
    DayInfo(2, "Martes", "Mar"),
    DayInfo(3, "Miércoles", "Mié"),
    DayInfo(4, "Jueves", "Jue"),
    DayInfo(5, "Viernes", "Vie"),
    DayInfo(6, "Sábado", "Sáb"),
    DayInfo(7, "Domingo", "Dom"),
)

fun getDynamicDays(
    startDay: Int,
    weekDays: Int,
    anchorDate: LocalDate? = null,
    referenceDate: LocalDate = LocalDate.now(),
): List<DayInfo> {
    if (weekDays <= 7) {
        val safeDayIndex = if (startDay in 1..7) startDay - 1 else 0
        val rotated = DAYS_OF_WEEK.drop(safeDayIndex) + DAYS_OF_WEEK.take(safeDayIndex)
        return rotated.take(weekDays.coerceIn(1, 7))
    }
    val cycleLen = weekDays.coerceIn(
        com.example.kpkn.domain.training.CycleScheduleEngine.MIN_CYCLE_DAYS,
        com.example.kpkn.domain.training.CycleScheduleEngine.MAX_CYCLE_DAYS,
    )
    if (anchorDate != null) {
        return com.example.kpkn.domain.training.CycleScheduleEngine.projectedCycleDates(
            anchorDate = anchorDate,
            cycleLengthDays = cycleLen,
            referenceDate = referenceDate,
        ).map { slot ->
            DayInfo(
                id = slot.dayIndex,
                name = com.example.kpkn.domain.training.CycleScheduleEngine.dayFullLabel(slot.dayIndex, slot.date),
                short = com.example.kpkn.domain.training.CycleScheduleEngine.dayShortLabel(slot.dayIndex),
            )
        }
    }
    return (1..cycleLen).map { dayIndex ->
        DayInfo(id = dayIndex, name = "Día $dayIndex", short = "D$dayIndex")
    }
}

private data class DaySessionEntry(
    val session: Session,
    val dayId: Int,
)

private data class DayDragState(
    val draggedSessionId: String? = null,
    val sourceDayId: Int? = null,
    val dragOffset: Offset = Offset.Zero,
    val startCardBounds: Rect? = null,
    val pointerWindowPosition: Offset? = null,
    val targetDayId: Int? = null,
    val targetIndex: Int? = null,
)

/** Las sesiones desplegadas de la agenda se guardan como lista: así sobreviven a una recreación de la pantalla. */
private val ExpandedSessionsSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() },
)

/**
 * La agenda de la semana (lienzo v6, `agendaHtml`): un día por fila, con la fecha a la izquierda y sus sesiones como tarjetas apiladas a
 * la derecha, en el orden de los días desde el día de inicio del programa. Cada tarjeta se despliega en su sitio al tocarla y se reordena
 * manteniéndola pulsada; los descansos seguidos se pliegan en una fila que no se despliega. Los días fuera del programa no salen. Una
 * pulsación larga en la columna de fecha abre el menú del día, y el ⋯ de cada sesión desplegada abre su menú. Los minutos salen de
 * `SessionDurationEstimator`. Los diálogos de cada acción viven aquí.
 *
 * [addSessionOnRest] pone «Sesión» en los descansos (la rutina, s-simple). [completedSessionIds] son las sesiones ya hechas (con su check).
 * [restoreBlockedSessionIds] son las sesiones que ya no se pueden restaurar desde el plan.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun DayView(
    program: Program,
    isSimpleProgram: Boolean,
    isCalendarized: Boolean = false,
    selectedWeek: WeekWithMeta?,
    sessions: List<Session>,
    onEditSession: (String) -> Unit,
    onAddSession: (Int) -> Unit,
    onDeleteSession: (String) -> Unit,
    onStartWorkout: (Session) -> Unit,
    onApplySessionsLayout: (List<Session>) -> Unit,
    onUpdateStartDay: (Int, StartDayTemporalScope, StartDaySessionMode) -> Unit,
    onUpdateTrainingDayDate: (weekId: String, dayOfWeek: Int, isoDate: String?) -> Unit = { _, _, _ -> },
    /** Restaura únicamente la sesión marcada, usando su receta fuente. */
    onRestoreManualSessionFromPlan: (String) -> Unit = {},
    onOpenExerciseFicha: ((Exercise) -> Unit)? = null,
    /**
     * Sesiones ya registradas o en curso: su prescripción histórica no se
     * restaura, así que el botón «Restaurar esta sesión desde el plan» no se
     * ofrece para ellas (el aviso «Sesión personalizada» se conserva).
     */
    restoreBlockedSessionIds: Set<String> = emptySet(),
    /** Sesiones ya hechas: su fila muestra el check. */
    completedSessionIds: Set<String> = emptySet(),
    /** «Sesión» en cada descanso, también en los tramos plegados (la rutina, s-simple). */
    addSessionOnRest: Boolean = false,
    highEnergyDay: Int? = null,
    onReanchorTodayAsDay: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val startDay = program.startDay ?: 1
    val cycleLength = com.example.kpkn.domain.training.CycleScheduleEngine.normalizedCycleLength(program)
    val isRollingCycle = cycleLength > 7
    val anchorDate = remember(program, isRollingCycle) {
        if (isRollingCycle) com.example.kpkn.domain.training.CycleScheduleEngine.effectiveAnchorDate(program) else null
    }
    val days = remember(startDay, cycleLength, anchorDate) {
        getDynamicDays(startDay, cycleLength, anchorDate)
    }
    var dayLayout by remember(sessions) {
        mutableStateOf(
            sessions.map { session ->
                DaySessionEntry(session = session, dayId = session.dayOfWeek ?: 1)
            }
        )
    }
    var dragState by remember { mutableStateOf(DayDragState()) }
    val cardBounds = remember { mutableStateMapOf<String, Rect>() }
    val dayBounds = remember { mutableStateMapOf<Int, Rect>() }
    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    var pendingStartDay by remember { mutableStateOf<Int?>(null) }
    var pendingOffScheduleSession by remember { mutableStateOf<Pair<Session, ScheduleCopy>?>(null) }
    var editingDayDate by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var startDayScope by remember { mutableStateOf(StartDayTemporalScope.ALL_WEEKS) }
    var startDaySessionMode by remember { mutableStateOf(StartDaySessionMode.KEEP_DAYS) }
    var dayMenu by remember { mutableStateOf<Pair<Int, Rect>?>(null) }
    var sessionMenu by remember { mutableStateOf<Pair<String, Rect>?>(null) }
    var moveSessionMenu by remember { mutableStateOf<Pair<String, Rect>?>(null) }
    var pendingRestoreSessionId by remember { mutableStateOf<String?>(null) }
    val outsideProgramDays = selectedWeek?.outsideProgramDays.orEmpty()
    val trainingDayDates = selectedWeek?.trainingDayDates.orEmpty()
    val selectedWeekId = selectedWeek?.id
    // Fallback a la MISMA proyección del motor del calendario: si el meta de la
    // semana no trae la fecha (p. ej. mapa vacío), se resuelve con
    // `ProgramCalendarEngine` — nunca un weekday aislado inventado.
    val calendarProjection = remember(program) { ProgramCalendarEngine.project(program) }
    val projectedWeekDates = remember(calendarProjection, selectedWeekId) {
        selectedWeekId
            ?.let { id -> calendarProjection.weeks.firstOrNull { it.weekId == id }?.trainingDayDates }
            .orEmpty()
    }
    val manuallyCustomizedSessionIds = remember(program.manualSessionOverrides) {
        program.manualSessionOverrides.map { it.sessionId }.toSet()
    }
    // Restaurar desde el plan solo tiene sentido con receta fuente y para
    // sesiones que no se entrenaron ni están en curso.
    val hasSourceRecipe = program.sourceRecipe != null
    // Minutos del estimador común y número de ejercicios, por sesión: nunca series × 3.
    val minutesById = remember(sessions) {
        sessions.associate { it.id to SessionDurationEstimator.estimate(it).totalMinutes }
    }
    val exercisesById = remember(sessions) { sessions.associate { it.id to it.allExercises().size } }
    // El foco de cada sesión (su punto de color en la agenda): el músculo principal de cada ejercicio, con la ficha del catálogo.
    val catalogLookup = remember { catalogExerciseIndex() }
    val focusById = remember(sessions) {
        sessions.associate { session ->
            session.id to sessionFocus(session.allExercises()) { exercise -> resolveCatalogInfoForDisplay(exercise, catalogLookup) }
        }
    }

    val todayIso = remember { LocalDate.now().toString() }
    val todayDayId = remember(trainingDayDates, days, isRollingCycle, anchorDate) {
        when {
            isRollingCycle && anchorDate != null -> {
                com.example.kpkn.domain.training.CycleScheduleEngine.dayIndexForDate(
                    anchorDate = anchorDate,
                    targetDate = LocalDate.now(),
                    cycleLengthDays = cycleLength,
                )
            }
            else -> trainingDayDates.entries.firstOrNull { it.value == todayIso }?.key
                ?: LocalDate.now().dayOfWeek.value.takeIf { dow -> days.any { it.id == dow } }
        }
    }
    // Cada tarjeta de sesión se despliega en su sitio.
    var expandedSessions by rememberSaveable(selectedWeekId, stateSaver = ExpandedSessionsSaver) { mutableStateOf(emptySet<String>()) }
    // La cápsula de propuesta de cada sesión (s-week): la primera propuesta pendiente con carga objetivo de uno de sus ejercicios.
    val proposalsById = remember(sessions, program.nativeProgressionProposals) {
        sessions.associate { session ->
            session.id to sessionProposalLabel(session.allExercises(), program.nativeProgressionProposals)
        }
    }
    // La primera sesión de la semana lleva las anclas del recorrido (`training.sesion` y `training.empezar`).
    val anchorDayId = days.firstOrNull { day -> dayLayout.any { it.dayId == day.id } }?.id
    val anchorSessionId = anchorDayId?.let { id -> dayLayout.firstOrNull { it.dayId == id }?.session?.id }
    val tourHost = LocalKpknOverlayHost.current
    val tourUiState by tourHost?.tour?.state?.collectAsState() ?: remember { mutableStateOf(TourUiState()) }
    LaunchedEffect(tourUiState.tourId, tourUiState.current?.anchorId, anchorSessionId) {
        val currentAnchor = tourUiState.current?.anchorId
        if (
            tourUiState.tourId == TourIds.TRAINING &&
            (currentAnchor == TourAnchors.TRAINING_SESION || currentAnchor == TourAnchors.TRAINING_EMPEZAR) &&
            anchorSessionId != null &&
            anchorSessionId !in expandedSessions
        ) {
            expandedSessions = expandedSessions + anchorSessionId
        }
    }

    LaunchedEffect(sessions) {
        val draggingId = dragState.draggedSessionId
        dayLayout = sessions.map { session ->
            val previous = dayLayout.firstOrNull { it.session.id == session.id }
            val dayId = if (draggingId != null && previous != null) {
                previous.dayId
            } else {
                session.dayOfWeek ?: 1
            }
            DaySessionEntry(session = session, dayId = dayId)
        }
        if (draggingId == null) {
            dragState = DayDragState()
            cardBounds.clear()
            dayBounds.clear()
        }
    }

    fun sessionUiOf(entry: DaySessionEntry): ProgramSessionUi {
        val session = entry.session
        val done = session.id in completedSessionIds
        return ProgramSessionUi(
            session = session,
            exerciseCount = exercisesById[session.id] ?: 0,
            minutes = minutesById[session.id] ?: 0,
            done = done,
            customized = session.id in manuallyCustomizedSessionIds,
            restorable = hasSourceRecipe && session.id !in restoreBlockedSessionIds,
            focus = focusById[session.id].orEmpty(),
            // Una sesión hecha no lleva cápsula.
            proposalLabel = proposalsById[session.id].takeUnless { done },
        )
    }

    fun startSession(session: Session, isOutsideProgram: Boolean, scheduledDate: String?) {
        val copy = scheduleCopy(
            issue = ProgramCalendarEngine.scheduleIssueFor(program = program, weekId = selectedWeekId, session = session),
            isOutsideProgram = isOutsideProgram,
            scheduledDate = scheduledDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            today = LocalDate.now(),
        )
        if (copy != null) pendingOffScheduleSession = session to copy
        else onStartWorkout(session)
    }

    fun dragStart(sessionId: String) {
        val source = dayLayout.firstOrNull { it.session.id == sessionId } ?: return
        val rect = cardBounds[sessionId] ?: return
        dragState = DayDragState(
            draggedSessionId = sessionId,
            sourceDayId = source.dayId,
            dragOffset = Offset.Zero,
            startCardBounds = rect,
            pointerWindowPosition = rect.center,
            targetDayId = source.dayId,
            targetIndex = dayLayout.filter { it.dayId == source.dayId }.indexOfFirst { it.session.id == sessionId }.coerceAtLeast(0),
        )
    }

    fun dragMove(sessionId: String, delta: Offset) {
        if (dragState.draggedSessionId != sessionId) return
        val source = dayLayout.firstOrNull { it.session.id == sessionId } ?: return
        val activeRect = dragState.startCardBounds ?: cardBounds[sessionId] ?: return
        val nextOffset = dragState.dragOffset + delta
        val pointer = Offset(
            x = activeRect.center.x + nextOffset.x,
            y = activeRect.center.y + nextOffset.y,
        )
        val targetDay = resolveTargetDay(pointer, dayBounds, source.dayId) ?: source.dayId
        val targetEntries = dayLayout.filter { it.dayId == targetDay && it.session.id != sessionId }
        val targetIndex = resolveTargetIndex(pointer, targetDay, targetEntries, cardBounds)
        dragState = dragState.copy(
            dragOffset = nextOffset,
            pointerWindowPosition = pointer,
            targetDayId = targetDay,
            targetIndex = targetIndex,
        )
    }

    /** Pone el reparto nuevo en pantalla y, si cambian el orden o los días de las sesiones, lo manda a la pantalla para guardarlo. */
    fun applyLayout(newLayout: List<DaySessionEntry>) {
        dayLayout = newLayout

        val updatedSessions = newLayout.map { entry ->
            entry.session.copy(
                dayOfWeek = entry.dayId,
                assignedDays = listOf(entry.dayId),
            )
        }
        if (updatedSessions.map { it.id } != sessions.map { it.id } ||
            updatedSessions.map { it.dayOfWeek } != sessions.map { it.dayOfWeek }) {
            onApplySessionsLayout(updatedSessions)
        }
    }

    fun dragEnd(sessionId: String) {
        val targetDayId = dragState.targetDayId
        val targetIndex = dragState.targetIndex
        val newLayout = if (targetDayId != null && targetIndex != null) {
            moveSessionToDay(
                layout = dayLayout,
                sessionId = sessionId,
                targetDayId = targetDayId,
                targetIndex = targetIndex,
                dayOrder = days.map { it.id },
            )
        } else {
            dayLayout
        }
        applyLayout(newLayout)
        dragState = DayDragState()
    }

    fun dragCancel() {
        dayLayout = sessions.map { session ->
            DaySessionEntry(session = session, dayId = session.dayOfWeek ?: 1)
        }
        dragState = DayDragState()
    }

    // La fecha de cada día: la de su semana, ciclo rotativo anclado, o calendario proyectado.
    val rollingDates: Map<Int, String> = remember(isRollingCycle, anchorDate, cycleLength) {
        if (isRollingCycle && anchorDate != null) {
            com.example.kpkn.domain.training.CycleScheduleEngine.projectedCycleDates(
                anchorDate = anchorDate,
                cycleLengthDays = cycleLength,
                referenceDate = LocalDate.now(),
            ).associate { it.dayIndex to it.date.toString() }
        } else {
            emptyMap()
        }
    }
    val scheduledDates: Map<Int, String?> = days.associate { day ->
        day.id to (trainingDayDates[day.id] ?: projectedWeekDates[day.id]?.toString() ?: rollingDates[day.id])
    }
    val dayUis = days.map { day ->
        val scheduledDate = scheduledDates[day.id]
        ProgramDayUi(
            id = day.id,
            name = day.name,
            short = day.short,
            dateNumber = scheduledDate?.let(::dayNumberOf),
            sessions = dayLayout.filter { it.dayId == day.id }.map { sessionUiOf(it) },
            isToday = day.id == todayDayId,
            isStartDay = day.id == startDay,
            isHighEnergyDay = day.id == highEnergyDay,
            isOutsideProgram = day.id in outsideProgramDays,
            isDropTarget = dragState.draggedSessionId != null && dragState.targetDayId == day.id,
            dateEditable = isCalendarized && selectedWeekId != null,
            isPast = scheduledDate != null && scheduledDate < todayIso,
        )
    }

    /** Las acciones del menú de un día: «Añadir sesión», «Cambiar la fecha» o «Empezar la semana este día», según el programa y el día. */
    fun dayMenuItems(dayId: Int): List<ProgramAnchoredMenuItem> = buildList {
        if (dayId !in outsideProgramDays) {
            add(ProgramAnchoredMenuItem(label = "Añadir sesión", onClick = { onAddSession(dayId) }, icon = KpknLineIcons.Plus))
        }
        if (isCalendarized && selectedWeekId != null) {
            add(
                ProgramAnchoredMenuItem(
                    label = "Cambiar la fecha",
                    onClick = { editingDayDate = dayId to scheduledDates[dayId].orEmpty() },
                    icon = KpknLineIcons.Calendar,
                ),
            )
        }
        if (isRollingCycle && onReanchorTodayAsDay != null) {
            add(
                ProgramAnchoredMenuItem(
                    label = "Marcar hoy como Día $dayId",
                    onClick = { onReanchorTodayAsDay(dayId) },
                    icon = KpknLineIcons.Flag,
                    dividerBefore = isNotEmpty(),
                ),
            )
        } else if (!isCalendarized && dayId != startDay) {
            add(
                ProgramAnchoredMenuItem(
                    label = "Empezar la semana este día",
                    onClick = {
                        pendingStartDay = dayId
                        startDayScope = StartDayTemporalScope.ALL_WEEKS
                        startDaySessionMode = StartDaySessionMode.KEEP_DAYS
                    },
                    icon = KpknLineIcons.Flag,
                    // El `hr` de m-day: separa el inicio de semana de lo que se hace en el día.
                    dividerBefore = isNotEmpty(),
                ),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .onGloballyPositioned { rootBounds = it.boundsInWindow() },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            agendaRows(dayUis, dragState.draggedSessionId != null).forEach { row ->
                when (row) {
                    is AgendaRow.Day -> {
                        val dayId = row.day.id
                        ProgramDayModule(
                            day = row.day,
                            expandedSessionIds = expandedSessions,
                            onToggleSession = { sessionId ->
                                expandedSessions = if (sessionId in expandedSessions) expandedSessions - sessionId else expandedSessions + sessionId
                            },
                            onLongPressDay = { rect -> if (dayMenuItems(dayId).isNotEmpty()) dayMenu = dayId to rect },
                            onEditDate = { editingDayDate = dayId to scheduledDates[dayId].orEmpty() },
                            onAddSession = if (addSessionOnRest) ({ onAddSession(dayId) }) else null,
                            onStartSession = { session -> startSession(session, row.day.isOutsideProgram, scheduledDates[dayId]) },
                            onEditSession = onEditSession,
                            onMoreSession = { sessionId, anchor -> sessionMenu = sessionId to anchor },
                            onRestoreSession = { sessionId -> pendingRestoreSessionId = sessionId },
                            draggingSessionId = dragState.draggedSessionId,
                            insertIndex = if (row.day.isDropTarget) dragState.targetIndex else null,
                            anchorFirstSession = dayId == anchorDayId,
                            onDayBounds = { rect -> dayBounds[dayId] = rect },
                            onSessionBounds = { sessionId, rect -> cardBounds[sessionId] = rect },
                            onSessionDragStart = { sessionId -> dragStart(sessionId) },
                            onSessionDrag = { sessionId, delta -> dragMove(sessionId, delta) },
                            onSessionDragEnd = { sessionId -> dragEnd(sessionId) },
                            onSessionDragCancel = { dragCancel() },
                            onOpenExerciseFicha = onOpenExerciseFicha,
                        )
                    }
                    is AgendaRow.RestRun -> {
                        // «Sesión» del tramo añade en su primer día; la pulsación larga abre el menú de ese día.
                        val firstDayId = row.days.first().id
                        ProgramRestRunRow(
                            days = row.days,
                            onAddSession = if (addSessionOnRest) ({ onAddSession(firstDayId) }) else null,
                            onLongPress = { rect -> if (dayMenuItems(firstDayId).isNotEmpty()) dayMenu = firstDayId to rect },
                        )
                    }
                }
            }
        }

        DragOverlay(
            dragState = dragState,
            rootBounds = rootBounds,
            entry = dayLayout.firstOrNull { it.session.id == dragState.draggedSessionId },
            minutesById = minutesById,
            exercisesById = exercisesById,
        )
    }

    dayMenu?.let { (dayId, anchor) ->
        val items = dayMenuItems(dayId)
        if (items.isNotEmpty()) {
            ProgramItemMenu(items = items, anchor = anchor, onDismiss = { dayMenu = null })
        }
    }

    sessionMenu?.let { (sessionId, anchor) ->
        // m-session: una hoja con el nombre de la sesión, su día, sus ejercicios y su duración. La restauración también vive en línea, en la
        // sesión desplegada; la hoja la ofrece solo si la sesión está editada y se puede restaurar.
        val entry = dayLayout.firstOrNull { it.session.id == sessionId }
        val currentDay = entry?.dayId
        val restorable = sessionId in manuallyCustomizedSessionIds && hasSourceRecipe && sessionId !in restoreBlockedSessionIds
        val dayName = days.firstOrNull { it.id == currentDay }?.name?.let(::capitalizedDayName)
        val date = currentDay?.let { scheduledDates[it] }?.let { iso -> runCatching { LocalDate.parse(iso.take(10)) }.getOrNull() }
        ProgramSessionMenuSheet(
            title = entry?.session?.name.orEmpty(),
            sub = sessionMenuSubtitle(dayName, date, exercisesById[sessionId] ?: 0, minutesById[sessionId]),
            onEdit = { onEditSession(sessionId) },
            onMove = if (days.any { it.id != currentDay }) ({ moveSessionMenu = sessionId to anchor }) else null,
            onRestore = if (restorable) ({ pendingRestoreSessionId = sessionId }) else null,
            onDelete = { onDeleteSession(sessionId) },
            onDismiss = { sessionMenu = null },
        )
    }

    // «Mover a otro día»: la sesión pasa al final del día elegido, con el mismo guardado que arrastrarla.
    moveSessionMenu?.let { (sessionId, anchor) ->
        val currentDay = dayLayout.firstOrNull { it.session.id == sessionId }?.dayId
        val targets = days.filter { it.id != currentDay }
        if (targets.isNotEmpty()) {
            ProgramItemMenu(
                items = targets.map { target ->
                    ProgramAnchoredMenuItem(
                        label = capitalizedDayName(target.name),
                        icon = KpknLineIcons.Calendar,
                        onClick = {
                            applyLayout(
                                moveSessionToDay(
                                    layout = dayLayout,
                                    sessionId = sessionId,
                                    targetDayId = target.id,
                                    targetIndex = dayLayout.count { it.dayId == target.id },
                                    dayOrder = days.map { it.id },
                                ),
                            )
                        },
                    )
                },
                anchor = anchor,
                onDismiss = { moveSessionMenu = null },
            )
        }
    }

    if (!isCalendarized) {
        pendingStartDay?.let { dayId ->
            ProgramStartDayDialog(
                dayName = days.firstOrNull { it.id == dayId }?.name ?: "Día $dayId",
                scope = startDayScope,
                sessionMode = startDaySessionMode,
                onScopeChange = { startDayScope = it },
                onSessionModeChange = { startDaySessionMode = it },
                onDismiss = { pendingStartDay = null },
                onConfirm = {
                    onUpdateStartDay(dayId, startDayScope, startDaySessionMode)
                    pendingStartDay = null
                },
            )
        }
    }

    pendingOffScheduleSession?.let { (session, copy) ->
        ProgramOffScheduleDialog(
            title = copy.title,
            message = copy.message,
            onConfirm = {
                pendingOffScheduleSession = null
                onStartWorkout(session)
            },
            onDismiss = { pendingOffScheduleSession = null },
        )
    }

    pendingRestoreSessionId?.let { sessionId ->
        ProgramRestoreSessionDialog(
            onConfirm = {
                pendingRestoreSessionId = null
                onRestoreManualSessionFromPlan(sessionId)
            },
            onDismiss = { pendingRestoreSessionId = null },
        )
    }

    editingDayDate?.let { (dayId, currentIso) ->
        ProgramDayDateSheet(
            title = dayDateSheetTitle(days.firstOrNull { it.id == dayId }?.name ?: "día"),
            selected = runCatching { LocalDate.parse(currentIso) }.getOrNull(),
            today = LocalDate.now(),
            onSave = { date ->
                selectedWeekId?.let { weekId -> onUpdateTrainingDayDate(weekId, dayId, date?.toString()) }
                editingDayDate = null
            },
            onDismiss = { editingDayDate = null },
        )
    }
}

/** La fecha ISO como número de día («2026-10-13» → «13»); null si no se puede leer. */
private fun dayNumberOf(raw: String): String? = try {
    LocalDate.parse(raw).dayOfMonth.toString()
} catch (_: DateTimeParseException) {
    null
}

/** La tarjeta que se levanta al arrastrar una sesión: su nombre y su resumen, con sombra suave. */
@Composable
private fun DragOverlay(
    dragState: DayDragState,
    rootBounds: Rect?,
    entry: DaySessionEntry?,
    minutesById: Map<String, Int>,
    exercisesById: Map<String, Int>,
) {
    val startBounds = dragState.startCardBounds ?: return
    val root = rootBounds ?: return
    val session = entry?.session ?: return
    if (dragState.draggedSessionId == null) return
    val density = LocalDensity.current

    val x = startBounds.left - root.left + dragState.dragOffset.x
    val y = startBounds.top - root.top + dragState.dragOffset.y
    val cardWidth = with(density) { startBounds.width.toDp() }

    Box(
        modifier = Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .width(cardWidth)
            .zIndex(100f),
    ) {
        ProgramSessionDragCard(
            title = session.name,
            caption = "${SpanishPlurals.exercises(exercisesById[session.id] ?: 0)} · ≈ ${minutesById[session.id] ?: 0} min",
        )
    }
}

private fun resolveTargetDay(
    pointer: Offset,
    dayBounds: Map<Int, Rect>,
    fallbackDayId: Int?,
): Int? {
    dayBounds.entries.firstOrNull { (_, rect) -> rect.contains(pointer) }?.let { return it.key }
    return dayBounds.entries
        .minByOrNull { (_, rect) ->
            when {
                pointer.y < rect.top -> rect.top - pointer.y
                pointer.y > rect.bottom -> pointer.y - rect.bottom
                else -> abs(pointer.x - rect.center.x)
            }
        }
        ?.key
        ?: fallbackDayId
}

private fun resolveTargetIndex(
    pointer: Offset,
    targetDayId: Int,
    entries: List<DaySessionEntry>,
    cardBounds: Map<String, Rect>,
): Int {
    if (entries.isEmpty()) return 0
    val stops = entries.mapIndexedNotNull { index, entry ->
        val rect = cardBounds[entry.session.id] ?: return@mapIndexedNotNull null
        DropInsertionStop(midpointY = rect.center.y, targetIndex = index)
    }
    if (stops.isEmpty()) return entries.size
    return resolveDropInsertion(
        pointerY = pointer.y,
        stops = stops,
        appendIndex = stops.size.coerceAtMost(entries.count { it.dayId == targetDayId }),
    ).targetIndex
}

private fun moveSessionToDay(
    layout: List<DaySessionEntry>,
    sessionId: String,
    targetDayId: Int,
    targetIndex: Int,
    dayOrder: List<Int>,
): List<DaySessionEntry> {
    val source = layout.firstOrNull { it.session.id == sessionId } ?: return layout
    val withoutSource = layout.filterNot { it.session.id == sessionId }.toMutableList()
    val targetDayEntries = withoutSource.withIndex().filter { it.value.dayId == targetDayId }
    val safeTargetIndex = targetIndex.coerceIn(0, targetDayEntries.size)
    val globalInsertIndex = when {
        targetDayEntries.isEmpty() -> {
            val targetOrder = dayOrder.indexOf(targetDayId).takeIf { it >= 0 } ?: targetDayId
            val dayOrderIndex = withoutSource.indexOfLast { entry ->
                val entryOrder = dayOrder.indexOf(entry.dayId).takeIf { it >= 0 } ?: entry.dayId
                entryOrder < targetOrder
            }
            if (dayOrderIndex >= 0) dayOrderIndex + 1 else withoutSource.size
        }
        safeTargetIndex >= targetDayEntries.size -> targetDayEntries.last().index + 1
        else -> targetDayEntries[safeTargetIndex].index
    }.coerceIn(0, withoutSource.size)

    withoutSource.add(globalInsertIndex, source.copy(dayId = targetDayId))
    return withoutSource
}
