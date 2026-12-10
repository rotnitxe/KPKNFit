package com.example.kpkn.screens.progress.design.charts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.entreno.SymbolPalette
import com.example.kpkn.screens.onboarding.design.formatDecimalEs
import com.example.kpkn.screens.onboarding.design.wizardReducedMotion
import com.example.kpkn.ui.design.KpknEntranceMemory
import com.example.kpkn.ui.design.KpknSurface
import com.example.kpkn.ui.design.KpknType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Punto de entrada para [KpknInteractiveTrendChart]. */
data class TrendChartPoint(
    val date: LocalDate?,
    val value: Double,
    val dateLabel: String,
    val bubbleTitle: String,
    val bubbleValue: String,
    val bubbleSubtitle: String? = null,
    val isHighlightedPr: Boolean = false,
    val dashedFromPrevious: Boolean = false,
    val dotAccent: Color? = null,
)

private val Y_AXIS_WIDTH = 54.dp
private val Y_AXIS_GAP = 6.dp
private val AXIS_TABULAR: TextStyle = KpknType.caption.copy(fontFeatureSettings = "'tnum' 1")
private const val REVEAL_DURATION_MS = 650

private val SpanishLocale = Locale.forLanguageTag("es")
private val ShortDayMonthFormatter = DateTimeFormatter.ofPattern("d MMM", SpanishLocale)
private val ShortMonthYearFormatter = DateTimeFormatter.ofPattern("MMM yy", SpanishLocale)

/** Formatea una fecha humana corta sin punto final («4 dic», «23 nov», o «nov 26» en rangos > 1 año). */
internal fun formatHumanChartDate(date: LocalDate, longSpan: Boolean = false): String =
    date.format(if (longSpan) ShortMonthYearFormatter else ShortDayMonthFormatter).replace(".", "")

private class TrendGeometry(
    val xs: FloatArray,
    val ys: FloatArray,
    val yLo: Double,
    val yHi: Double,
    val hiY: Float,
    val midY: Float,
    val loY: Float,
    val rawLo: Double,
    val rawMid: Double,
    val rawHi: Double,
)

private fun computeTrendGeometry(
    points: List<TrendChartPoint>,
    width: Float,
    height: Float,
    padPx: Float,
    targetBand: Pair<Double, Double>?,
    targetLine: Double?,
): TrendGeometry? {
    if (points.isEmpty() || width <= 0f || height <= 0f) return null
    val dataLo = points.minOf { it.value }
    val dataHi = points.maxOf { it.value }
    val allMin = listOfNotNull(dataLo, targetBand?.first, targetLine).min()
    val allMax = listOfNotNull(dataHi, targetBand?.second, targetLine).max()
    val span = maxOf(allMax - allMin, 0.5)
    val yLo = allMin - span * 0.14
    val yHi = allMax + span * 0.14
    val ySpan = (yHi - yLo).coerceAtLeast(0.5)

    val plotW = (width - 2f * padPx).coerceAtLeast(1f)
    val plotH = (height - 2f * padPx).coerceAtLeast(1f)
    fun yOf(v: Double): Float = (padPx + ((yHi - v) / ySpan) * plotH).toFloat()

    val xs = FloatArray(points.size)
    val ys = FloatArray(points.size)
    val dated = points.mapNotNull { it.date }
    val useRealTime = dated.size == points.size &&
        dated.first() != dated.last() &&
        points.size > 1

    if (useRealTime) {
        val firstDay = dated.first().toEpochDay().toDouble()
        val lastDay = dated.last().toEpochDay().toDouble()
        val totalDays = (lastDay - firstDay).coerceAtLeast(1.0)
        // Si varias sesiones caen en el mismo día, las repartimos suavemente para que no se solapen ni rompan el drag.
        val sameDayCounts = points.groupingBy { it.date }.eachCount()
        val sameDayCursor = HashMap<LocalDate, Int>()
        points.forEachIndexed { i, pt ->
            val d = pt.date!!
            val countOnDay = sameDayCounts[d] ?: 1
            val idxOnDay = sameDayCursor.getOrDefault(d, 0)
            sameDayCursor[d] = idxOnDay + 1
            val dayOffset = if (countOnDay > 1) (idxOnDay.toDouble() / countOnDay) * 0.6 else 0.0
            val norm = ((d.toEpochDay() + dayOffset - firstDay) / totalDays).coerceIn(0.0, 1.0)
            xs[i] = padPx + norm.toFloat() * plotW
            ys[i] = yOf(pt.value)
        }
    } else {
        points.forEachIndexed { i, pt ->
            xs[i] = if (points.size == 1) width / 2f else padPx + (i.toFloat() / (points.size - 1)) * plotW
            ys[i] = yOf(pt.value)
        }
    }

    val rawMid = (dataLo + dataHi) / 2.0
    return TrendGeometry(
        xs = xs,
        ys = ys,
        yLo = yLo,
        yHi = yHi,
        hiY = yOf(dataHi),
        midY = yOf(rawMid),
        loY = yOf(dataLo),
        rawLo = dataLo,
        rawMid = rawMid,
        rawHi = dataHi,
    )
}

private fun nearestPointIndex(xs: FloatArray, x: Float): Int {
    var best = -1
    var bestDist = Float.MAX_VALUE
    for (i in xs.indices) {
        val dist = abs(xs[i] - x)
        if (dist < bestDist) {
            bestDist = dist
            best = i
        }
    }
    return best
}

private fun axisNumber(v: Double): String =
    formatDecimalEs(v, 1).removeSuffix(",0")

/**
 * Lienzo temporal interactivo estilo `BodyTrendChart`:
 * - Eje temporal real (con reparto suave para puntos en la misma fecha) y eje Y derecho tabular.
 * - Curva Bezier cúbica con degradado para tramos comparables y trazo punteado sutil cuando cambia el linaje/contexto.
 * - Toque y arrastre horizontal con guía vertical, halo y burbuja flotante acotada.
 * - Mantiene `padPx = 12.dp` dentro del plot para preservar coordenadas táctiles deterministas.
 */
@Composable
fun KpknInteractiveTrendChart(
    points: List<TrendChartPoint>,
    selectedIndex: Int?,
    onSelectPoint: (Int) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    chartTestTag: String = "kpkn-trend-chart",
    revealKey: String = chartTestTag,
    height: Dp = 200.dp,
    targetBand: Pair<Double, Double>? = null,
    targetLine: Double? = null,
    shadeFromIndex: Int? = null,
    accentColor: Color = SymbolPalette.musculo,
    prColor: Color = SymbolPalette.ok,
    showFooterDates: Boolean = true,
    showBubbleOnActive: Boolean = false,
) {
    if (points.isEmpty()) return

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val reduced = wizardReducedMotion()
    val padPx = with(density) { 12.dp.toPx() }
    val currentOnSelect by rememberUpdatedState(onSelectPoint)

    val reveal = remember(revealKey, points.size, reduced) {
        points.size > 1 && !reduced && KpknEntranceMemory.firstTime("trend-$revealKey", 0)
    }
    val revealProgress = remember(reveal) { Animatable(if (reveal) 0f else 1f) }
    LaunchedEffect(revealProgress) {
        if (reveal) revealProgress.animateTo(1f, tween(durationMillis = REVEAL_DURATION_MS))
    }

    var plotSize by remember { mutableStateOf(IntSize.Zero) }
    val geometry = remember(points, plotSize, padPx, targetBand, targetLine) {
        computeTrendGeometry(points, plotSize.width.toFloat(), plotSize.height.toFloat(), padPx, targetBand, targetLine)
    }

    var isInteracting by remember { mutableStateOf(false) }
    val activeIdx = (selectedIndex ?: points.lastIndex).coerceIn(points.indices)

    fun pickIndex(x: Float) {
        val g = geometry ?: return
        val idx = nearestPointIndex(g.xs, x)
        if (idx >= 0) {
            if (idx != selectedIndex) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            currentOnSelect(idx)
        }
    }

    val footerLabels = remember(points) {
        when {
            points.size == 1 -> listOf(points.first().dateLabel)
            points.size == 2 -> listOf(points.first().dateLabel, points.last().dateLabel).distinct()
            else -> listOf(
                points.first().dateLabel,
                points[points.size / 2].dateLabel,
                points.last().dateLabel,
            ).distinct()
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag(chartTestTag)
                    .semantics { this.contentDescription = contentDescription }
                    .onSizeChanged { plotSize = it }
                    .pointerInput(points, geometry) {
                        detectTapGestures { offset ->
                            isInteracting = true
                            pickIndex(offset.x)
                        }
                    }
                    .pointerInput(points, geometry) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isInteracting = true
                                pickIndex(offset.x)
                            },
                            onDragEnd = { isInteracting = false },
                            onDragCancel = { isInteracting = false },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                pickIndex(change.position.x)
                            },
                        )
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val g = geometry ?: return@Canvas
                    val plotW = (size.width - 2f * padPx).coerceAtLeast(1f)
                    val plotH = (size.height - 2f * padPx).coerceAtLeast(1f)
                    val ySpan = (g.yHi - g.yLo).coerceAtLeast(0.5)
                    fun yOf(v: Double): Float = (padPx + ((g.yHi - v) / ySpan) * plotH).toFloat()

                    val dashGuide = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), 0f)
                    val dashLineage = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)

                    // Guías horizontales discretas
                    listOf(g.hiY to 0.10f, g.midY to 0.10f, g.loY to 0.22f).forEachIndexed { idx, (gy, alpha) ->
                        drawLine(
                            color = WizardColors.textMuted.copy(alpha = alpha),
                            start = Offset(padPx, gy),
                            end = Offset(size.width - padPx, gy),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (idx < 2) dashGuide else null,
                        )
                    }

                    // Banda objetivo opcional (p. ej. zona RIR/RPE)
                    targetBand?.let { (bandLo, bandHi) ->
                        val topY = yOf(maxOf(bandLo, bandHi))
                        val botY = yOf(minOf(bandLo, bandHi))
                        drawRect(
                            color = prColor.copy(alpha = 0.08f),
                            topLeft = Offset(padPx, topY),
                            size = Size(plotW, (botY - topY).coerceAtLeast(4f)),
                        )
                    }
                    targetLine?.let { tl ->
                        val ly = yOf(tl)
                        drawLine(
                            color = prColor.copy(alpha = 0.48f),
                            start = Offset(padPx, ly),
                            end = Offset(size.width - padPx, ly),
                            strokeWidth = 1.3.dp.toPx(),
                            pathEffect = dashGuide,
                        )
                    }

                    // Ventana de estancamiento opcional
                    if (shadeFromIndex != null && shadeFromIndex in points.indices) {
                        val left = (g.xs[shadeFromIndex] - 8.dp.toPx()).coerceAtLeast(0f)
                        val right = (g.xs.last() + 8.dp.toPx()).coerceAtMost(size.width)
                        drawRoundRect(
                            color = SymbolPalette.energia.copy(alpha = 0.08f),
                            topLeft = Offset(left, padPx * 0.5f),
                            size = Size((right - left).coerceAtLeast(8f), size.height - padPx),
                            cornerRadius = CornerRadius(8.dp.toPx()),
                        )
                    }

                    // Trazos (con clip de animación de entrada)
                    val pReveal = revealProgress.value
                    drawContext.canvas.save()
                    if (pReveal < 1f) {
                        drawContext.canvas.clipRect(0f, 0f, size.width * pReveal, size.height)
                    }

                    // Segmentos continuos sólidos con degradado + conectores punteados entre cambios de linaje
                    var i = 1
                    while (i < points.size) {
                        if (points[i].dashedFromPrevious) {
                            drawLine(
                                color = accentColor.copy(alpha = 0.38f),
                                start = Offset(g.xs[i - 1], g.ys[i - 1]),
                                end = Offset(g.xs[i], g.ys[i]),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = dashLineage,
                            )
                            i++
                        } else {
                            val segStart = i - 1
                            var segEnd = i
                            while (segEnd + 1 < points.size && !points[segEnd + 1].dashedFromPrevious) {
                                segEnd++
                            }
                            val strokePath = Path().apply {
                                moveTo(g.xs[segStart], g.ys[segStart])
                                for (k in (segStart + 1)..segEnd) {
                                    val px = g.xs[k - 1]
                                    val py = g.ys[k - 1]
                                    val cx = g.xs[k]
                                    val cy = g.ys[k]
                                    val midX = (px + cx) * 0.5f
                                    cubicTo(midX, py, midX, cy, cx, cy)
                                }
                            }
                            val areaPath = Path().apply {
                                addPath(strokePath)
                                lineTo(g.xs[segEnd], size.height - padPx)
                                lineTo(g.xs[segStart], size.height - padPx)
                                close()
                            }
                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(accentColor.copy(alpha = 0.24f), Color.Transparent),
                                    startY = padPx,
                                    endY = size.height - padPx,
                                ),
                            )
                            drawPath(
                                path = strokePath,
                                color = WizardColors.text.copy(alpha = 0.92f),
                                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                            i = segEnd + 1
                        }
                    }

                    drawContext.canvas.restore()

                    // Crosshair vertical del punto activo
                    val selX = g.xs[activeIdx]
                    drawLine(
                        color = accentColor.copy(alpha = 0.50f),
                        start = Offset(selX, padPx),
                        end = Offset(selX, size.height - padPx),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashGuide,
                    )

                    // Puntos y halo PR exclusivo para PR absoluto
                    points.indices.forEach { idx ->
                        val center = Offset(g.xs[idx], g.ys[idx])
                        val pt = points[idx]
                        val isSelected = idx == activeIdx
                        if (isSelected) {
                            drawCircle(
                                color = (pt.dotAccent ?: accentColor).copy(alpha = 0.28f),
                                radius = 10.dp.toPx(),
                                center = center,
                            )
                        }
                        if (pt.isHighlightedPr) {
                            drawCircle(
                                color = prColor.copy(alpha = 0.26f),
                                radius = 8.dp.toPx(),
                                center = center,
                            )
                            drawCircle(
                                color = prColor,
                                radius = 5.2.dp.toPx(),
                                center = center,
                            )
                        } else {
                            drawCircle(
                                color = pt.dotAccent ?: if (isSelected) accentColor else WizardColors.text,
                                radius = if (isSelected) 5.dp.toPx() else 3.5.dp.toPx(),
                                center = center,
                            )
                        }
                    }
                }

                // Burbuja flotante (aparece al tocar/arrastrar o cuando se solicita mostrar en punto activo)
                val showBubble = geometry != null && (selectedIndex != null || isInteracting || showBubbleOnActive)
                if (showBubble && geometry != null) {
                    TrendChartBubble(
                        point = points[activeIdx],
                        guideX = geometry.xs[activeIdx],
                        plotWidthPx = plotSize.width,
                        prColor = prColor,
                    )
                }
            }

            // Eje Y derecho tabular (máx., medio, mín.)
            Box(
                modifier = Modifier
                    .width(Y_AXIS_WIDTH)
                    .fillMaxHeight()
                    .padding(start = Y_AXIS_GAP),
            ) {
                if (geometry != null) {
                    val halfLabel = with(density) { 9.dp.roundToPx() }
                    val maxY = (geometry.hiY - halfLabel).roundToInt().coerceAtLeast(0)
                    val minY = (geometry.loY - halfLabel).roundToInt().coerceAtLeast(0)
                    Text(
                        text = axisNumber(geometry.rawHi),
                        style = AXIS_TABULAR,
                        color = WizardColors.textFaint,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(0, maxY) },
                    )
                    if (abs(geometry.loY - geometry.hiY) >= with(density) { 22.dp.toPx() }) {
                        Text(
                            text = axisNumber(geometry.rawLo),
                            style = AXIS_TABULAR,
                            color = WizardColors.textFaint,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(0, minY) },
                        )
                    }
                    if (abs(geometry.midY - geometry.hiY) >= with(density) { 20.dp.toPx() } &&
                        abs(geometry.loY - geometry.midY) >= with(density) { 20.dp.toPx() }
                    ) {
                        Text(
                            text = axisNumber(geometry.rawMid),
                            style = AXIS_TABULAR,
                            color = WizardColors.textFaint.copy(alpha = 0.7f),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset { IntOffset(0, (geometry.midY - halfLabel).roundToInt().coerceAtLeast(0)) },
                        )
                    }
                }
            }
        }

        if (showFooterDates && footerLabels.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = Y_AXIS_WIDTH + Y_AXIS_GAP),
                horizontalArrangement = if (footerLabels.size == 1) Arrangement.Center else Arrangement.SpaceBetween,
            ) {
                footerLabels.forEach { label ->
                    Text(
                        text = label,
                        style = KpknType.caption,
                        color = WizardColors.textFaint,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendChartBubble(
    point: TrendChartPoint,
    guideX: Float,
    plotWidthPx: Int,
    prColor: Color,
) {
    var bubbleWidth by remember { mutableStateOf(0) }
    val left = (guideX - bubbleWidth / 2f).roundToInt().coerceIn(0, (plotWidthPx - bubbleWidth).coerceAtLeast(0))
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .offset { IntOffset(x = left, y = 0) }
            .onSizeChanged { bubbleWidth = it.width }
            .background(KpknSurface.inset.copy(alpha = 0.96f), shape)
            .border(1.dp, KpknSurface.moduleBorder, shape)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(
            text = point.bubbleTitle,
            style = KpknType.caption,
            color = if (point.isHighlightedPr) prColor else WizardColors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = point.bubbleValue,
            style = KpknType.bodyStrong.copy(fontFeatureSettings = "'tnum' 1"),
            color = WizardColors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        point.bubbleSubtitle?.takeIf { it.isNotBlank() }?.let { sub ->
            Text(
                text = sub,
                style = KpknType.caption,
                color = WizardColors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
