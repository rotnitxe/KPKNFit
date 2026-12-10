package com.example.kpkn.screens.progress

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf

/**
 * Cómo abrir el panel de volumen desde una pantalla que no conoce la navegación (la pestaña Volumen del programa). Recibe el id del
 * programa para contar solo sus registros. La navegación lo provee alrededor de la pantalla; sin proveedor vale null y el enlace no
 * se muestra (vistas previas, hojas de render).
 */
val LocalMuscleVolumePanelOpener: ProvidableCompositionLocal<((programId: String?) -> Unit)?> = compositionLocalOf { null }

/**
 * Abre la pantalla editorial «Tus últimas 4 semanas» ([ProgramFourWeeksScreen]) sin interferir con el mapa anatómico.
 */
val LocalProgramFourWeeksOpener: ProvidableCompositionLocal<((programId: String?) -> Unit)?> = compositionLocalOf { null }

/**
 * Estado transitorio opcional para abrir [MuscleVolumePanelRoute] directamente en la vista anatómica o en modo Intensidad.
 */
object MuscleVolumePanelLaunchOptions {
    @Volatile
    private var pendingView: MuscleVolumeView? = null

    @Volatile
    private var pendingMetricMode: MusclePanelMetricMode? = null

    fun request(view: MuscleVolumeView, metricMode: MusclePanelMetricMode) {
        pendingView = view
        pendingMetricMode = metricMode
    }

    fun consume(): Pair<MuscleVolumeView?, MusclePanelMetricMode?> {
        val result = pendingView to pendingMetricMode
        pendingView = null
        pendingMetricMode = null
        return result
    }
}
