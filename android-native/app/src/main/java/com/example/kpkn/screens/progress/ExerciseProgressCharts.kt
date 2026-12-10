package com.example.kpkn.screens.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kpkn.data.models.LoadModeV2
import com.example.kpkn.domain.training.ExerciseProgressMetric
import com.example.kpkn.domain.training.ExerciseProgressPoint
import com.example.kpkn.domain.training.ExerciseProgressReport
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.entreno.SymbolPalette
import com.example.kpkn.screens.progress.design.charts.EffortDisplayScale
import com.example.kpkn.screens.progress.design.charts.EffortScaleMiniToggle
import com.example.kpkn.screens.progress.design.charts.KpknInteractiveTrendChart
import com.example.kpkn.ui.components.icons.KpknLineIcons
import com.example.kpkn.ui.design.KpknChip
import com.example.kpkn.ui.design.KpknSurface
import com.example.kpkn.ui.design.KpknType
import kotlin.math.abs

internal fun formatProgressNumber(value: Double): String =
    java.math.BigDecimal.valueOf(value)
        .setScale(1, java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
        .replace('.', ',')

internal fun progressPointUnit(point: ExerciseProgressPoint, metric: ExerciseProgressMetric): String = when {
    metric == ExerciseProgressMetric.BEST_SET && point.mode == LoadModeV2.ASSISTED -> "kg asistencia ↓"
    metric == ExerciseProgressMetric.MAX_WEIGHT && point.mode == LoadModeV2.ASSISTED -> "kg asistencia ↓"
    metric == ExerciseProgressMetric.MAX_WEIGHT && point.mode == LoadModeV2.LASTRE -> "kg lastre"
    else -> metric.unit
}

@Composable
fun ExerciseMiniSparkline(
    values: List<Double>,
    modifier: Modifier = Modifier,
    accent: Color = SymbolPalette.musculo,
) {
    if (values.isEmpty()) return
    Canvas(modifier = modifier) {
        val low = values.minOrNull() ?: 0.0
        val high = values.maxOrNull() ?: 1.0
        val span = (high - low).takeIf { it > 0.0 } ?: 1.0
        val pad = 3.dp.toPx()
        val w = (size.width - pad * 2).coerceAtLeast(1f)
        val h = (size.height - pad * 2).coerceAtLeast(1f)
        fun pt(i: Int): Offset {
            val x = if (values.size == 1) pad + w * 0.5f else pad + (i.toFloat() / (values.size - 1)) * w
            val y = pad + ((1.0 - (values[i] - low) / span).toFloat()) * h
            return Offset(x, y)
        }
        if (values.size == 1) {
            drawCircle(accent, radius = 3.dp.toPx(), center = pt(0))
        } else {
            val pts = values.indices.map(::pt)
            val strokePath = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val curr = pts[i]
                    val midX = (prev.x + curr.x) * 0.5f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }
            val fillPath = Path().apply {
                addPath(strokePath)
                lineTo(pts.last().x, size.height - pad)
                lineTo(pts.first().x, size.height - pad)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.20f), Color.Transparent),
                    startY = pad,
                    endY = size.height - pad,
                ),
            )
            drawPath(
                path = strokePath,
                color = accent,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawCircle(accent, radius = 2.75.dp.toPx(), center = pts.last())
        }
    }
}

@Composable
fun WeeklyActivityPulseBars(
    counts: List<Int>,
    modifier: Modifier = Modifier,
    accent: Color = SymbolPalette.musculo,
) {
    val buckets = if (counts.isEmpty()) List(8) { 0 } else counts.takeLast(8)
    val maxCount = (buckets.maxOrNull() ?: 0).coerceAtLeast(1)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("progress-hub-weekly-pulse"),
        ) {
            val n = buckets.size.coerceAtLeast(1)
            val gap = 8.dp.toPx()
            val totalGap = gap * (n - 1)
            val slotWidth = ((size.width - totalGap) / n).coerceAtLeast(6.dp.toPx())
            val barWidth = slotWidth.coerceAtMost(28.dp.toPx())
            val barOffset = (slotWidth - barWidth) * 0.5f
            val minBarH = 5.dp.toPx()
            val maxBarH = (size.height - 6.dp.toPx()).coerceAtLeast(minBarH)

            buckets.forEachIndexed { idx, count ->
                val left = idx * (slotWidth + gap) + barOffset
                val fraction = count.toFloat() / maxCount.toFloat()
                val barH = if (count == 0) minBarH else (minBarH + fraction * (maxBarH - minBarH))
                val top = size.height - barH
                val isCurrentWeek = idx == buckets.lastIndex
                val barColor = when {
                    count == 0 -> Color.White.copy(alpha = 0.09f)
                    isCurrentWeek -> accent
                    else -> WizardColors.text.copy(alpha = 0.58f)
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Hace ${buckets.size} sem.",
                style = KpknType.caption,
                color = WizardColors.textMuted,
            )
            Text(
                text = "Esta semana · ${buckets.lastOrNull() ?: 0} ses.",
                style = KpknType.caption,
                color = accent,
            )
        }
    }
}

@Composable
fun ExerciseAdherenceRing(
    percentage: Int,
    label: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    accent: Color = SymbolPalette.musculo,
) {
    val pct = percentage.coerceIn(0, 100)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(KpknSurface.inset)
            .border(1.dp, KpknSurface.moduleBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 7.dp.toPx()
                val arcInset = strokeW / 2f
                val arcSize = Size(size.width - strokeW, size.height - strokeW)
                drawArc(
                    color = Color.White.copy(alpha = 0.10f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(arcInset, arcInset),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = 360f * (pct / 100f),
                    useCenter = false,
                    topLeft = Offset(arcInset, arcInset),
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
            }
            Text(
                text = "$pct%",
                style = KpknType.bodyStrong.copy(fontWeight = FontWeight.Bold),
                color = WizardColors.text,
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = label, style = KpknType.bodyStrong, color = WizardColors.text)
            Text(text = subtitle, style = KpknType.caption, color = WizardColors.textMuted)
        }
    }
}

@Composable
fun ExerciseProgressInteractiveChart(
    points: List<ExerciseProgressPoint>,
    metric: ExerciseProgressMetric,
    selectedIndex: Int?,
    onSelectPoint: (Int) -> Unit,
    modifier: Modifier = Modifier,
    report: ExerciseProgressReport? = null,
    selectedTrajectoryFilter: String = ExerciseProgressChartModel.ALL_FILTER_KEY,
    onSelectTrajectoryFilter: (String) -> Unit = {},
    effortScale: EffortDisplayScale = EffortDisplayScale.RIR,
    onEffortScaleChange: (EffortDisplayScale) -> Unit = {},
) {
    val effectiveReport = remember(report, points, metric) {
        report ?: ExerciseProgressReport(
            choice = null,
            metric = metric,
            available = setOf(metric),
            points = points,
            records = emptyList(),
        )
    }
    val projection = remember(effectiveReport, selectedTrajectoryFilter, effortScale) {
        ExerciseProgressChartModel.project(
            report = effectiveReport,
            activeFilterKey = selectedTrajectoryFilter,
            effortScale = effortScale,
        )
    }
    if (projection.points.isEmpty()) return

    val ink = WizardColors.text
    val muted = WizardColors.textMuted
    val prAccent = Color(0xFF7FE3B0)
    val activeIdx = (selectedIndex ?: projection.points.lastIndex).coerceIn(projection.points.indices)
    val activePoint = projection.points[activeIdx]

    val semanticSummary = "${metric.title}: ${projection.points.size} puntos. ${projection.dateRangeLabel.orEmpty()}."

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Cabecera editorial: valor activo tabular + insignia PR + delta del período / toggle RIR-RPE
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = activePoint.formattedValue,
                    style = KpknType.metricL.copy(
                        color = ink,
                        fontFeatureSettings = "'tnum' 1",
                    ),
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 24.sp, stepSize = 0.5.sp),
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (activePoint.isAbsolutePr) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(prAccent.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text("PR", style = KpknType.caption, color = prAccent)
                    }
                } else if (activePoint.repPrBadge != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(KpknSurface.inset)
                            .border(1.dp, KpknSurface.moduleBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(activePoint.repPrBadge, style = KpknType.caption, color = muted)
                    }
                }
            }

            if (metric == ExerciseProgressMetric.EFFORT) {
                EffortScaleMiniToggle(
                    scale = effortScale,
                    onSelect = onEffortScaleChange,
                )
            } else {
                projection.periodDelta?.let { delta ->
                    val improves = if (activePoint.sourcePoint.higherIsBetter) delta > 0.05 else delta < -0.05
                    val deltaColor = when {
                        abs(delta) < 0.05 -> muted
                        improves -> prAccent
                        else -> muted
                    }
                    Text(
                        text = ExerciseProgressChartModel.formatSignedDelta(delta, projection.unitLabel),
                        style = KpknType.bodyStrong.copy(fontFeatureSettings = "'tnum' 1"),
                        color = deltaColor,
                        maxLines = 1,
                    )
                }
            }
        }

        val subReadout = listOfNotNull(
            activePoint.bubbleTitle,
            projection.trueMeanLabel,
        ).joinToString(" · ")
        Text(
            text = subReadout,
            style = KpknType.caption.copy(fontFeatureSettings = "'tnum' 1"),
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        // Filtro contextual de reps/carga cuando coexisten múltiples trayectorias
        if (projection.filterOptions.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                projection.filterOptions.forEach { option ->
                    KpknChip(
                        text = option.label,
                        selected = option.key == projection.activeFilterKey,
                        onClick = { onSelectTrajectoryFilter(option.key) },
                    )
                }
            }
        }

        // Lienzo interactivo compartido con eje temporal real, curva Bezier suave y burbuja flotante táctil
        KpknInteractiveTrendChart(
            points = projection.trendPoints,
            selectedIndex = selectedIndex,
            onSelectPoint = onSelectPoint,
            contentDescription = semanticSummary,
            chartTestTag = "exercise-progress-chart",
            revealKey = "${effectiveReport.choice?.id.orEmpty()}:${metric.name}:${projection.activeFilterKey}",
            height = 200.dp,
            prColor = prAccent,
            showFooterDates = true,
            showBubbleOnActive = false,
        )

        // Pie limpio: detalle de la sesión activa + navegación accesible anterior/siguiente
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = activePoint.bubbleSubtitle ?: activePoint.bubbleTitle,
                style = KpknType.caption.copy(fontFeatureSettings = "'tnum' 1"),
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (projection.points.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val canPrev = activeIdx > 0
                    val canNext = activeIdx < projection.points.lastIndex
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = canPrev,
                                role = Role.Button,
                                onClick = { onSelectPoint((activeIdx - 1).coerceAtLeast(0)) },
                            )
                            .alpha(if (canPrev) 1f else 0.35f)
                            .semantics { contentDescription = "Sesión anterior" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = KpknLineIcons.ChevronLeft,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = ink,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = canNext,
                                role = Role.Button,
                                onClick = { onSelectPoint((activeIdx + 1).coerceAtMost(projection.points.lastIndex)) },
                            )
                            .alpha(if (canNext) 1f else 0.35f)
                            .semantics { contentDescription = "Sesión siguiente" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = KpknLineIcons.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = ink,
                        )
                    }
                }
            }
        }

        if (projection.hasDashedContextTransitions) {
            Text(
                text = "Trazo discontinuo: cambio de reps o contexto",
                style = KpknType.caption,
                color = muted,
            )
        }
    }
}
