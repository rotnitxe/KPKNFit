package com.example.kpkn.screens.programdetail.design.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.kpkn.screens.programdetail.design.structure.StructureBodyStyle
import com.example.kpkn.screens.programdetail.design.structure.StructureCaptionStyle
import com.example.kpkn.screens.programdetail.design.structure.StructureEyebrowStyle
import com.example.kpkn.screens.programdetail.design.structure.StructureFaint
import com.example.kpkn.screens.programdetail.design.structure.StructureInk
import com.example.kpkn.screens.programdetail.design.structure.StructureMuted
import com.example.kpkn.screens.programdetail.design.structure.StructureSecondarySmallPill
import com.example.kpkn.screens.programdetail.design.structure.StructureSheetGroup
import com.example.kpkn.screens.programdetail.design.structure.StructureSheetPadding
import com.example.kpkn.screens.programdetail.design.structure.StructureSheetHeader
import com.example.kpkn.screens.programdetail.design.structure.StructureSheetSubStyle
import com.example.kpkn.screens.programdetail.design.structure.StructureSheetTitleStyle
import com.example.kpkn.screens.programdetail.design.structure.StructureTextField
import com.example.kpkn.screens.progress.design.charts.KpknInteractiveTrendChart
import com.example.kpkn.screens.progress.design.charts.TrendChartPoint
import com.example.kpkn.ui.components.KpknSheet
import java.util.Locale

/*
 * Hojas de la fuerza de la pestaña Progreso: el detalle de un ejercicio (lienzo v6, g-lift) y la lista completa de «Todos», con buscador
 * (nota de g-summary; sin escena propia, con las mismas filas `.lift`).
 */

/**
 * La hoja de un ejercicio: el nombre (`.ey`), el estado (`h3`), la explicación, la línea de e1RM por sesión con la ventana de
 * estancamiento sombreada, «Mejores series», «Lectura» y dos píldoras: «Historial completo» y, si sigue en el plan, «Cambiar ejercicio».
 */
@Composable
internal fun ProgramLiftDetailSheet(
    detail: ProgressLiftDetail,
    onOpenHistory: () -> Unit,
    onSwap: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    KpknSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(StructureSheetPadding)
                .testTag("progreso_hoja_ejercicio"),
        ) {
            Text(text = detail.name.uppercase(Locale.forLanguageTag("es")), style = StructureEyebrowStyle, color = StructureMuted)
            Text(
                text = detail.title,
                style = StructureSheetTitleStyle,
                color = StructureInk,
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
            )
            detail.summary?.let {
                Text(text = it, style = StructureSheetSubStyle, color = StructureMuted, modifier = Modifier.padding(bottom = 12.dp))
            }
            if (detail.points.isNotEmpty()) {
                LiftChart(
                    points = detail.points,
                    shadeFrom = detail.shadeFrom,
                    color = liftStatusColor(detail.status),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (detail.bestSets.isNotEmpty()) {
                StructureSheetGroup(text = "Mejores series")
                detail.bestSets.forEach { best ->
                    ProgressRatioRow {
                        Text(text = best.dateLabel, style = ProgressRatioStyle, color = StructureInk, modifier = Modifier.weight(1f))
                        Text(text = best.detail, style = StructureCaptionStyle, color = StructureFaint)
                        Text(text = kgText(best.e1rmKg), style = ProgressRatioValueStyle, color = StructureInk)
                    }
                }
            }
            detail.reading?.let {
                StructureSheetGroup(text = "Lectura")
                Text(text = it, style = StructureBodyStyle, color = StructureMuted)
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StructureSecondarySmallPill(
                    text = "Historial completo",
                    onClick = onOpenHistory,
                    modifier = Modifier.weight(1f).testTag("ejercicio_historial"),
                )
                if (onSwap != null) {
                    StructureSecondarySmallPill(
                        text = "Cambiar ejercicio",
                        onClick = onSwap,
                        modifier = Modifier.weight(1f).testTag("ejercicio_cambiar"),
                    )
                }
            }
        }
    }
}

/**
 * La línea interactiva de e1RM de g-lift sobre [KpknInteractiveTrendChart]: curva Bezier suave,
 * ventana de estancamiento sombreada desde [shadeFrom] y burbuja táctil por sesión.
 */
@Composable
private fun LiftChart(points: List<LiftDetailPoint>, shadeFrom: Int?, color: Color, modifier: Modifier = Modifier) {
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val chartPoints = remember(points) {
        points.mapIndexed { idx, pt ->
            val label = pt.weekLabel ?: "Sesión ${idx + 1}"
            TrendChartPoint(
                date = null,
                value = pt.e1rmKg,
                dateLabel = label,
                bubbleTitle = label,
                bubbleValue = "${kgText(pt.e1rmKg)} kg",
                bubbleSubtitle = "e1RM estimado",
            )
        }
    }
    KpknInteractiveTrendChart(
        points = chartPoints,
        selectedIndex = selected,
        onSelectPoint = { selected = it },
        contentDescription = "e1RM por sesión",
        chartTestTag = "lift-detail-chart",
        revealKey = "lift-detail-${points.size}",
        height = 156.dp,
        shadeFromIndex = shadeFrom,
        accentColor = color,
        modifier = modifier,
    )
}

/**
 * «Todos»: la lista completa de los ejercicios con sesiones en el alcance, con buscador. Cada fila es la de la lista de fuerza y abre su
 * detalle.
 */
@Composable
internal fun ProgramAllLiftsSheet(
    lifts: List<ProgressLiftRow>,
    onOpenLift: (ProgressLiftRow) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(lifts, query) {
        val needle = query.trim().lowercase(Locale.forLanguageTag("es"))
        if (needle.isEmpty()) lifts else lifts.filter { it.name.lowercase(Locale.forLanguageTag("es")).contains(needle) }
    }
    KpknSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(StructureSheetPadding)
                .testTag("progreso_hoja_todos"),
        ) {
            StructureSheetHeader(title = "Fuerza · e1RM", subtitle = if (lifts.size == 1) "1 ejercicio" else "${lifts.size} ejercicios")
            StructureTextField(label = "Buscar", value = query, onValueChange = { query = it }, placeholder = "Nombre del ejercicio")
            Column(Modifier.padding(top = 8.dp)) {
                shown.forEachIndexed { index, row ->
                    ProgressLiftItem(row = row, onClick = { onOpenLift(row) }, divider = index > 0)
                }
                if (shown.isEmpty()) {
                    Text(
                        text = "Ningún ejercicio con ese nombre.",
                        style = StructureCaptionStyle,
                        color = StructureFaint,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
    }
}
