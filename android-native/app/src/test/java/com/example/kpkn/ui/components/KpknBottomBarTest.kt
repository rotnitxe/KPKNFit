package com.example.kpkn.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.example.kpkn.ui.components.icons.KpknLineIcons
import com.example.kpkn.ui.tour.TourAnchors
import com.example.kpkn.ui.tour.TourSeenStore
import com.example.kpkn.ui.tour.tourAnchor
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Barra inferior (I11b): cada pestaña es un `Role.Tab` con su etiqueta, la elegida expone `selected`, tocar una llama a
 * `onSelect` con su ruta y sin Nutrición quedan tres.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi", application = android.app.Application::class)
class KpknBottomBarTest {

    @get:Rule
    val rule = createComposeRule()

    private val todas = listOf(
        KpknBottomBarItem(route = "home", label = "Inicio", icon = KpknLineIcons.Home),
        KpknBottomBarItem(route = "training", label = "Entreno", icon = KpknLineIcons.Training),
        KpknBottomBarItem(route = "nutrition", label = "Nutrición", icon = KpknLineIcons.Nutrition),
        KpknBottomBarItem(route = "body", label = "Cuerpo", icon = KpknLineIcons.Body),
    )

    private fun ponBarra(items: List<KpknBottomBarItem>, seleccionada: String?, alPulsar: (String) -> Unit = {}) {
        rule.setContent {
            KpknBottomBar(items = items, selectedRoute = seleccionada, onSelect = alPulsar)
        }
    }

    @Test
    fun cadaPestanaEsTabConSuEtiqueta() {
        ponBarra(todas, seleccionada = "home")
        for (item in todas) {
            val rol = rule.onNodeWithText(item.label).fetchSemanticsNode().config[SemanticsProperties.Role]
            assertEquals(item.label, Role.Tab, rol)
        }
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertCountEquals(4)
    }

    @Test
    fun laPestanaElegidaExponeSelectedYLasDemasNo() {
        ponBarra(todas, seleccionada = "training")
        rule.onNodeWithText("Entreno").assertIsSelected()
        rule.onNodeWithText("Inicio").assertIsNotSelected()
        rule.onNodeWithText("Nutrición").assertIsNotSelected()
        rule.onNodeWithText("Cuerpo").assertIsNotSelected()
    }

    @Test
    fun tocarUnaPestanaLlamaAOnSelectConSuRuta() {
        val pulsadas = mutableListOf<String>()
        ponBarra(todas, seleccionada = "home", alPulsar = { pulsadas.add(it) })
        rule.onNodeWithText("Cuerpo").performClick()
        rule.onNodeWithText("Nutrición").performClick()
        assertEquals(listOf("body", "nutrition"), pulsadas)
    }

    @Test
    fun sinNutricionQuedanTresPestanas() {
        ponBarra(todas.filter { it.route != "nutrition" }, seleccionada = "home")
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertCountEquals(3)
        rule.onNodeWithText("Nutrición").assertDoesNotExist()
    }

    @Test
    fun dockConsumeToquesEnSuMargenYNoTraspasaATarjetaSubyacente() {
        var cardClicked = false
        val selectedRoutes = mutableListOf<String>()
        rule.setContent {
            val hazeState = remember { HazeState() }
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .hazeSource(hazeState),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(100.dp)
                            .testTag("underlying_card")
                            .clickable { cardClicked = true },
                    )
                }
                MeasuredKpknBottomDock(
                    hazeState = hazeState,
                    onMeasuredHeightChanged = {},
                    modifier = Modifier.align(Alignment.BottomCenter).testTag("dock"),
                    safeAreaInsets = WindowInsets(0.dp),
                ) {
                    KpknBottomBar(
                        items = todas,
                        selectedRoute = "body",
                        onSelect = { selectedRoutes.add(it) },
                    )
                }
            }
        }
        // Tocar el margen izquierdo de 12dp alrededor del dock no debe disparar la tarjeta debajo.
        rule.onNodeWithTag("dock").performTouchInput {
            click(Offset(4f, centerY))
        }
        assertFalse("Un toque en el borde del dock traspasó a la tarjeta inferior", cardClicked)
        rule.onNodeWithText("Inicio").performClick()
        assertEquals(listOf("home"), selectedRoutes)
    }

    @Test
    fun tapConMovimientoEnPestanaDentroDelDockDisparaOnSelect() {
        val selectedRoutes = mutableListOf<String>()
        val noOpTourSeen = object : TourSeenStore {
            override fun seenIds(): Set<String> = emptySet()
            override fun markSeen(tourId: String) {}
        }
        rule.setContent {
            val hazeState = remember { HazeState() }
            val overlayHost = rememberKpknOverlayHostController(tourSeen = noOpTourSeen)
            CompositionLocalProvider(LocalKpknOverlayHost provides overlayHost) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().hazeSource(hazeState))
                    MeasuredKpknBottomDock(
                        hazeState = hazeState,
                        onMeasuredHeightChanged = {},
                        modifier = Modifier.align(Alignment.BottomCenter).testTag("dock"),
                        safeAreaInsets = WindowInsets(0.dp),
                    ) {
                        KpknBottomBar(
                            items = todas,
                            selectedRoute = "home",
                            onSelect = { selectedRoutes.add(it) },
                            modifier = Modifier.tourAnchor(TourAnchors.HOME_BARRA),
                        )
                    }
                }
            }
        }
        for (item in todas) {
            rule.onNodeWithText(item.label).performTouchInput {
                down(center)
                moveBy(Offset(1f, 1f))
                moveBy(Offset(0f, 0f))
                moveBy(Offset(-1f, 0.5f))
                up()
            }
        }
        assertEquals(listOf("home", "training", "nutrition", "body"), selectedRoutes)
    }

    @Test
    fun dockBloqueaArrastreEnMargenSinTocarNiDesplazarSubyacente() {
        var cardClicked = false
        val selectedRoutes = mutableListOf<String>()
        lateinit var scrollState: androidx.compose.foundation.ScrollState
        rule.setContent {
            val hazeState = remember { HazeState() }
            scrollState = rememberScrollState()
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(120.dp)
                            .verticalScroll(scrollState),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(400.dp)
                                .testTag("underlying_card")
                                .clickable { cardClicked = true },
                        )
                    }
                }
                MeasuredKpknBottomDock(
                    hazeState = hazeState,
                    onMeasuredHeightChanged = {},
                    modifier = Modifier.align(Alignment.BottomCenter).testTag("dock"),
                    safeAreaInsets = WindowInsets(0.dp),
                ) {
                    KpknBottomBar(
                        items = todas,
                        selectedRoute = "home",
                        onSelect = { selectedRoutes.add(it) },
                    )
                }
            }
        }
        rule.onNodeWithTag("dock").performTouchInput {
            down(Offset(4f, centerY))
            moveBy(Offset(0f, -40f))
            up()
            click(Offset(4f, centerY))
        }
        assertFalse("Un toque o arrastre en el margen del dock disparó la tarjeta inferior", cardClicked)
        assertEquals("Un arrastre en el margen del dock desplazó el scroll inferior", 0, scrollState.value)
        rule.onNodeWithText("Entreno").performTouchInput {
            down(center)
            moveBy(Offset(1f, 1f))
            up()
        }
        assertEquals(listOf("training"), selectedRoutes)
    }

    @Test
    fun palmaEnMargenNoBloqueaToqueSimultaneoEnPestana() {
        var cardClicked = false
        val selectedRoutes = mutableListOf<String>()
        rule.setContent {
            val hazeState = remember { HazeState() }
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(100.dp)
                            .clickable { cardClicked = true },
                    )
                }
                MeasuredKpknBottomDock(
                    hazeState = hazeState,
                    onMeasuredHeightChanged = {},
                    modifier = Modifier.align(Alignment.BottomCenter).testTag("dock"),
                    safeAreaInsets = WindowInsets(0.dp),
                ) {
                    KpknBottomBar(
                        items = todas,
                        selectedRoute = "home",
                        onSelect = { selectedRoutes.add(it) },
                    )
                }
            }
        }
        val dockBounds = rule.onNodeWithTag("dock").fetchSemanticsNode().boundsInRoot
        val tabCenterInDock = rule.onNodeWithText("Nutrición").fetchSemanticsNode().boundsInRoot.center - dockBounds.topLeft
        rule.onNodeWithTag("dock").performTouchInput {
            down(0, Offset(4f, centerY))
            down(1, tabCenterInDock)
            moveBy(1, Offset(1f, 0f))
            up(1)
            up(0)
        }
        assertFalse("La palma en el margen traspasó a la tarjeta inferior", cardClicked)
        assertEquals(listOf("nutrition"), selectedRoutes)
    }
}
