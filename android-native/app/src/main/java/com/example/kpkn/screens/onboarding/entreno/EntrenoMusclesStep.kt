package com.example.kpkn.screens.onboarding.entreno

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.kpkn.domain.onboarding.MuscleSuggestions
import com.example.kpkn.domain.onboarding.MuscleSymbols
import com.example.kpkn.domain.onboarding.SetupStepId
import com.example.kpkn.screens.onboarding.SetupWizardState
import com.example.kpkn.screens.onboarding.SetupWizardViewModel
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.WizardSpacing
import com.example.kpkn.screens.onboarding.design.WizardTypography
import com.example.kpkn.screens.onboarding.design.entreno.MuscleSymbolGrid

/** Marca de prueba de «Limpiar selección» de músculos. */
internal const val MUSCLES_CLEAR_TAG = "setup-muscles-clear"

/**
 * PRIORITIES · «¿Qué músculos priorizas?»: la cuadrícula de los diez músculos dibujados, hasta 5; omitir es válido
 * avanzando directamente con el botón central de check (sin textos sueltos de avance).
 *
 * Lee la bolsa de orden (`MuscleSymbols.symbolsOf(draft.trainingOptions.orderPriorities)`) y escribe SOLO con
 * `vm.toggleMuscle(symbol)` y `vm.clearMuscles()`. Las sugerencias del perfil (`MuscleSuggestions`) llegan precargadas
 * mientras la persona no toca el paso: la cuadrícula las rotula «Sugerido» hasta que se toca cada una y nunca se confirman
 * solas. Si el paso ya estaba declarado al entrar (se vuelve a editar), no hay nada que sugerir: lo elegido es suyo.
 */
@Composable
internal fun EntrenoMusclesStep(state: SetupWizardState, vm: SetupWizardViewModel) {
    val draft = state.draft
    val selected = MuscleSymbols.symbolsOf(draft.trainingOptions.orderPriorities)
    // Se decide al entrar: tocar un músculo declara el paso y las sugerencias aún sin tocar deben seguir rotuladas.
    val suggested = remember(draft.goalProfile) {
        if (SetupStepId.PRIORITIES in draft.declaredSteps) emptySet() else MuscleSuggestions.forProfile(draft.goalProfile)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (selected.isNotEmpty()) {
            MusclesClearAction(onClear = { vm.clearMuscles() })
        }
        MuscleSymbolGrid(
            selected = selected,
            suggested = suggested,
            maxSelected = MuscleSymbols.MAX_SELECTION,
            onToggle = vm::toggleMuscle,
        )
    }
}

/** Acción secundaria pura para vaciar la selección actual (nunca avanza el paso). */
@Composable
private fun MusclesClearAction(onClear: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.CenterEnd) {
        Row(
            modifier = Modifier
                .testTag(MUSCLES_CLEAR_TAG)
                .clip(RoundedCornerShape(999.dp))
                .background(WizardColors.glassFill, RoundedCornerShape(999.dp))
                .border(1.dp, WizardColors.glassBorder, RoundedCornerShape(999.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClickLabel = "Limpiar músculos seleccionados",
                    onClick = onClear,
                )
                .defaultMinSize(minWidth = WizardSpacing.touchTarget, minHeight = WizardSpacing.touchTarget)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "Limpiar selección", style = WizardTypography.controlLabel, color = WizardColors.textMuted)
        }
    }
}
