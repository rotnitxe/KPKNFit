package com.example.kpkn.screens.progress

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.kpkn.domain.training.*
import com.example.kpkn.screens.progress.design.charts.EffortDisplayScale
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class,qualifiers="w360dp-h2600dp-mdpi")
class ExerciseProgressUiTest {
    @get:Rule val rule=createComposeRule()
    @Test fun controlesAccesiblesSolicitanMetricaYRango() {
        var metric: ExerciseProgressMetric?=null;var window: ExerciseProgressWindow?=null
        rule.setContent { ExerciseProgressScreen(ExerciseProgressSamples.state("strength"),{},{metric=it},{window=it},{},{},Modifier.width(360.dp).height(2400.dp)) }
        rule.onNodeWithTag("progress-metric-SETS").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(ExerciseProgressMetric.SETS,metric)
        rule.onNodeWithText("1M").performScrollTo().performClick();assertEquals(ExerciseProgressWindow.MONTH,window)
        rule.onNodeWithContentDescription("e1RM: 5 puntos",substring=true).performScrollTo().assertExists()
    }
    @Test fun modoAsistidoExplicaDireccionSinFalsoE1rm() {
        rule.setContent { ExerciseProgressScreen(ExerciseProgressSamples.state("assisted"),{},{},{},{},{},Modifier.width(360.dp).height(2400.dp)) }
        rule.onNodeWithTag("progress-metric-E1RM").assertDoesNotExist()
        rule.onAllNodesWithText("kg asistencia ↓",substring=true).onFirst().performScrollTo().assertExists()
    }
    @Test fun sinDatosLoDiceSinInventarCifras() {
        rule.setContent { ExerciseProgressScreen(ExerciseProgressSamples.state("empty"),{},{},{},{},{},Modifier.width(360.dp).height(2400.dp)) }
        rule.onNodeWithText("Todavía no hay sesiones de este ejercicio.",substring=true).assertIsDisplayed()
        rule.onNodeWithText("Récords históricos").assertDoesNotExist()
    }
    @Test fun tocarDentroDelCuartoPuntoSeleccionaEsePuntoYNoElAnterior() {
        var selected: Int?=null
        rule.setContent { ExerciseProgressScreen(ExerciseProgressSamples.state("strength"),{},{},{},{selected=it},{},Modifier.width(360.dp).height(2400.dp)) }
        rule.onNodeWithTag("exercise-progress-chart").performScrollTo().performTouchInput {
            // Fixture: cinco sesiones, extremos 96 y 123 kg; cuarta sesión 110 kg. Tocar 2 px a la izquierda aún cae dentro del punto PR.
            click(Offset(12f+.75f*(width-24f)-2f,12f+(123f-110f)/(123f-96f)*(height-24f)))
        }
        rule.runOnIdle { assertEquals(3,selected) }
    }

    @Test fun hubHistoricoMuestraPulsoYFiltrosYTarjetaSeleccionable() {
        var openedId: String? = null
        var chosenSort: ExerciseProgressSort? = null
        val baseHub = ExerciseProgressSamples.state("strength")
        val hubState = baseHub.copy(
            choices = baseHub.choices + baseHub.choices.first().copy(id = "configuration:second", name = "Remo con barra"),
            showDirectory = true,
            weeklySessionCounts = listOf(1, 2, 0, 3, 2, 4, 3, 5),
            totalSessionsInWindow = 20,
            recentPrCount = 2,
            availableMuscles = listOf("Pecho", "Espalda"),
        )
        rule.setContent {
            ExerciseProgressScreen(
                state = hubState,
                onExercise = { openedId = it },
                onMetric = {},
                onWindow = {},
                onPoint = {},
                onBack = {},
                modifier = Modifier.width(360.dp).height(2400.dp),
                onSortOrder = { chosenSort = it },
            )
        }
        rule.onNodeWithText("Progreso por ejercicio").assertIsDisplayed()
        rule.onNodeWithContentDescription("Volver").assertIsDisplayed()
        rule.onNodeWithText("Ver detalle").assertIsDisplayed()
        rule.onNodeWithText("Hub de progreso histórico").assertIsDisplayed()
        rule.onNodeWithTag("progress-hub-weekly-pulse").assertExists()
        rule.onNodeWithText("Mayor mejora").performClick()
        assertEquals(ExerciseProgressSort.BIGGEST_GAIN, chosenSort)
        rule.onNodeWithTag("progress-hub-card-configuration:sample").performClick()
        assertEquals("configuration:sample", openedId)
    }

    @Test fun botonReglasAbreHojaYToggleRpeCambiaEscalaDeEsfuerzo() {
        var selectedScale: EffortDisplayScale? = null
        val logs = ExerciseProgressSamples.logs("strength")
        val effortReport = ExerciseProgress.build(
            logs = logs,
            exerciseId = "configuration:sample",
            metric = ExerciseProgressMetric.EFFORT,
            window = ExerciseProgressWindow.ALL,
            today = java.time.LocalDate.of(2026, 10, 24),
            zone = java.time.ZoneId.of("America/Santiago"),
        )
        val state = ExerciseProgressSamples.state("strength").copy(report = effortReport)
        rule.setContent {
            ExerciseProgressScreen(
                state = state,
                onExercise = {},
                onMetric = {},
                onWindow = {},
                onPoint = {},
                onBack = {},
                modifier = Modifier.width(360.dp).height(2400.dp),
                onEffortScaleChange = { selectedScale = it },
            )
        }
        rule.onAllNodesWithText("RPE").onFirst().performClick()
        rule.runOnIdle { assertEquals(EffortDisplayScale.RPE, selectedScale) }
        rule.onNodeWithTag("exercise-rules-info-button").performClick()
        rule.onNodeWithText("Cómo calculamos tu progreso").assertIsDisplayed()
    }

}
