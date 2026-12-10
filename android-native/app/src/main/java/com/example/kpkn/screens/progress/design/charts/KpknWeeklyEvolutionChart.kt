package com.example.kpkn.screens.progress.design.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.entreno.SymbolPalette
import com.example.kpkn.screens.onboarding.design.formatDecimalEs
import com.example.kpkn.ui.design.KpknSurface
import com.example.kpkn.ui.design.KpknType
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Modos del lienzo semanal de `ProgramDetail → Progreso`. */
enum class WeeklyChartMode(val label: String) {
    SERIES("Series"),
    TONNAGE("Tonelaje"),
    EFFORT("Esfuerzo"),
}

/** Punto semanal completo para alimentar [KpknWeeklyEvolutionChart]. */
data class WeeklyEvolutionPoint(
    val label: String,
    val setsDone: Int,
    val setsPlanned: Int,
    val tonnageKg: Double,
    val rirMean: Double?,
    val plannedRirMean: Double?,
    val sessionsDone: Int,
    val sessionsPlanned: Int,
    val phaseColor: Color,
    val isCurrent: Boolean,
)

private val Y_COL_WIDTH = 40.dp
private val Y_COL_GAP = 6.dp
private val AXIS_STYLE: TextStyle = KpknType.caption.copy(fontSize = 11.sp, fontFeatureSettings = "'tnum' 1")

/**
 * Lienzo semanal interactivo que unifica Series, Tonelaje y Esfuerzo (RIR ↔ RPE).
 * Limita el ancho máximo de barra a `40.dp` para evitar rectángulos gigantes en bloques de 1–3 semanas
 * y ofrece scrubber táctil con burbuja flotante.
 */
@Composable
fun KpknWeeklyEvolutionChart(
    weeks: List<WeeklyEvolutionPoint>,
    mode: WeeklyChartMode,
    effortScale: EffortDisplayScale,
    selectedIndex: Int?,
    onSelectWeek: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (weeks.isEmpty()) return

    if (mode == WeeklyChartMode.EFFORT) {
        val effortWeeks = weeks.mapIndexedNotNull { idx, wk ->
            val rir = wk.rirMean ?: return@mapIndexedNotNull null
            val closer = wk.plannedRirMean != null && (wk.plannedRirMean - rir) >= 0.5
            idx to TrendChartPoint(
                date = null,
                value = effortScale.valueFromRir(rir),
                dateLabel = wk.label,
                bubbleTitle = "${wk.label}${if (wk.isCurrent) " · Actual" else ""}",
                bubbleValue = effortScale.formatPrimary(rir),
                bubbleSubtitle = buildString {
                    append(effortScale.formatSecondary(rir))
                    wk.plannedRirMean?.let { append(" · plan ${effortScale.formatValue(it)}") }
                },
                dotAccent = if (closer) SymbolPalette.energia else null,
            )
        }
        if (effortWeeks.isEmpty()) {
            Box(
                modifier = modifier.fillMaxWidth().height(140.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Aún no hay registros de RIR/RPE en este periodo.",
                    style = KpknType.caption,
                    color = WizardColors.textMuted,
                )
            }
            return
        }
        val plannedRirs = weeks.mapNotNull { it.plannedRirMean }
        val plannedAvg = plannedRirs.takeIf { it.isNotEmpty() }?.average()?.let { effortScale.valueFromRir(it) }
        val selectedEffortIdx = selectedIndex?.let { sel ->
            effortWeeks.indexOfFirst { it.first == sel }.takeIf { it >= 0 }
        }
        KpknInteractiveTrendChart(
            points = effortWeeks.map { it.second },
            selectedIndex = selectedEffortIdx,
            onSelectPoint = { chartIdx -> onSelectWeek(effortWeeks[chartIdx].first) },
            contentDescription = "Evolución de esfuerzo semanal en ${effortScale.label}",
            chartTestTag = "weekly-effort-chart",
            revealKey = "weekly-effort-${effortScale.name}-${effortWeeks.size}",
            height = 175.dp,
            targetBand = plannedAvg?.let { (it - 0.35).coerceAtLeast(0.0) to (it + 0.35).coerceAtMost(10.0) },
            targetLine = plannedAvg,
            accentColor = SymbolPalette.energia,
            prColor = SymbolPalette.ok,
            modifier = modifier,
        )
        return
    }

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val currentOnSelect by rememberUpdatedState(onSelectWeek)
    var plotSize by remember { mutableStateOf(IntSize.Zero) }
    val activeIdx = (selectedIndex ?: weeks.lastIndex).coerceIn(weeks.indices)
    val isSeries = mode == WeeklyChartMode.SERIES

    val maxScale = remember(weeks, mode) {
        if (isSeries) {
            ceil((weeks.maxOfOrNull { maxOf(it.setsDone, it.setsPlanned) } ?: 1) * 1.1).coerceAtLeast(1.0)
        } else {
            val maxT = weeks.maxOfOrNull { it.tonnageKg / 1000.0 } ?: 1.0
            ceil(maxT * 1.12).coerceAtLeast(1.0)
        }
    }

    fun pickIndex(x: Float) {
        val w = plotSize.width.toFloat().coerceAtLeast(1f)
        val slotW = w / weeks.size.coerceAtLeast(1)
        val idx = (x / slotW).toInt().coerceIn(weeks.indices)
        if (idx != selectedIndex) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        currentOnSelect(idx)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("weekly-bars-chart")
                    .semantics {
                        contentDescription = if (isSeries) "Series duras por semana" else "Tonelaje por semana"
                    }
                    .onSizeChanged { plotSize = it }
                    .pointerInput(weeks) {
                        detectTapGestures { offset -> pickIndex(offset.x) }
                    }
                    .pointerInput(weeks) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            pickIndex(change.position.x)
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val padT = 12.dp.toPx()
                    val padB = 4.dp.toPx()
                    val plotH = (size.height - padT - padB).coerceAtLeast(1f)
                    val slotW = size.width / weeks.size.coerceAtLeast(1)
                    val maxBarW = minOf(40.dp.toPx(), slotW * 0.62f).coerceAtLeast(8.dp.toPx())
                    val corner = CornerRadius(6.dp.toPx())
                    val dashGuide = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), 0f)
                    val dashPlan = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f)

                    // Guías horizontales
                    listOf(0f, 0.5f, 1f).forEach { frac ->
                        val gy = padT + frac * plotH
                        drawLine(
                            color = WizardColors.textMuted.copy(alpha = if (frac == 1f) 0.22f else 0.10f),
                            start = Offset(0f, gy),
                            end = Offset(size.width, gy),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (frac == 1f) null else dashGuide,
                        )
                    }

                    weeks.forEachIndexed { idx, wk ->
                        val cx = slotW * (idx + 0.5f)
                        val left = cx - maxBarW / 2f
                        val isSel = idx == activeIdx
                        val baseY = padT + plotH

                        if (isSeries && wk.setsPlanned > 0) {
                            val planH = ((wk.setsPlanned / maxScale).toFloat().coerceIn(0f, 1f)) * plotH
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.26f),
                                topLeft = Offset(left, baseY - planH),
                                size = Size(maxBarW, planH),
                                cornerRadius = corner,
                                style = Stroke(width = 1.dp.toPx(), pathEffect = dashPlan),
                            )
                        }

                        val rawVal = if (isSeries) wk.setsDone.toDouble() else wk.tonnageKg / 1000.0
                        if (rawVal > 0.0) {
                            val barH = ((rawVal / maxScale).toFloat().coerceIn(0.03f, 1f)) * plotH
                            val fillColor = when {
                                isSeries && wk.isCurrent -> SymbolPalette.musculo
                                isSeries -> wk.phaseColor
                                wk.isCurrent -> WizardColors.text
                                else -> WizardColors.text.copy(alpha = 0.62f)
                            }
                            drawRoundRect(
                                color = fillColor.copy(alpha = if (selectedIndex == null || isSel) 0.92f else 0.55f),
                                topLeft = Offset(left, baseY - barH),
                                size = Size(maxBarW, barH),
                                cornerRadius = corner,
                            )
                            if (selectedIndex != null && isSel) {
                                drawRoundRect(
                                    color = WizardColors.text.copy(alpha = 0.55f),
                                    topLeft = Offset(left, baseY - barH),
                                    size = Size(maxBarW, barH),
                                    cornerRadius = corner,
                                    style = Stroke(width = 1.2.dp.toPx()),
                                )
                            }
                        } else {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.08f),
                                topLeft = Offset(left, baseY - 3.dp.toPx()),
                                size = Size(maxBarW, 3.dp.toPx()),
                                cornerRadius = corner,
                            )
                        }
                    }
                }

                if (selectedIndex != null && plotSize.width > 0) {
                    val slotW = plotSize.width.toFloat() / weeks.size.coerceAtLeast(1)
                    val cx = slotW * (activeIdx + 0.5f)
                    WeeklyChartBubble(
                        week = weeks[activeIdx],
                        effortScale = effortScale,
                        guideX = cx,
                        plotWidthPx = plotSize.width,
                    )
                }
            }

            // Eje Y derecho
            Box(
                modifier = Modifier
                    .width(Y_COL_WIDTH)
                    .fillMaxHeight()
                    .padding(start = Y_COL_GAP),
            ) {
                val topLabel = if (isSeries) maxScale.roundToInt().toString() else "${formatDecimalEs(maxScale, 0)} t"
                val midLabel = if (isSeries) (maxScale / 2.0).roundToInt().toString() else "${formatDecimalEs(maxScale / 2.0, 1).removeSuffix(",0")} t"
                val padT = with(density) { 4.dp.roundToPx() }
                Text(
                    text = topLabel,
                    style = AXIS_STYLE,
                    color = WizardColors.textFaint,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(0, padT) },
                )
                Text(
                    text = midLabel,
                    style = AXIS_STYLE,
                    color = WizardColors.textFaint.copy(alpha = 0.7f),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
                Text(
                    text = "0",
                    style = AXIS_STYLE,
                    color = WizardColors.textFaint,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = Y_COL_WIDTH + Y_COL_GAP),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            weeks.forEachIndexed { idx, wk ->
                val highlight = (selectedIndex != null && idx == activeIdx) || wk.isCurrent
                Text(
                    text = wk.label,
                    style = KpknType.caption.copy(
                        fontSize = 11.sp,
                        fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = if (highlight) WizardColors.text else WizardColors.textFaint,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun WeeklyChartBubble(
    week: WeeklyEvolutionPoint,
    effortScale: EffortDisplayScale,
    guideX: Float,
    plotWidthPx: Int,
) {
    var bubbleWidth by remember { mutableStateOf(0) }
    val left = (guideX - bubbleWidth / 2f).roundToInt().coerceIn(0, (plotWidthPx - bubbleWidth).coerceAtLeast(0))
    val shape = RoundedCornerShape(12.dp)
    val tonnageText = "${formatDecimalEs(week.tonnageKg / 1000.0, 1)} t"
    Column(
        modifier = Modifier
            .offset { IntOffset(x = left, y = 0) }
            .onSizeChanged { bubbleWidth = it.width }
            .background(KpknSurface.inset.copy(alpha = 0.96f), shape)
            .border(1.dp, KpknSurface.moduleBorder, shape)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(
            text = if (week.isCurrent) "${week.label} · Actual" else week.label,
            style = KpknType.caption,
            color = WizardColors.textMuted,
            maxLines = 1,
        )
        Text(
            text = "${week.setsDone}/${week.setsPlanned} ser. · $tonnageText",
            style = KpknType.bodyStrong.copy(fontFeatureSettings = "'tnum' 1"),
            color = WizardColors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val effortNote = week.rirMean?.let { "${effortScale.formatPrimary(it)} (${effortScale.formatSecondary(it)})" }
            ?: "${week.sessionsDone}/${week.sessionsPlanned} sesiones"
        Text(
            text = effortNote,
            style = KpknType.caption,
            color = SymbolPalette.musculo,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
