package com.example.kpkn.screens.progress.design.charts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.WizardFonts
import com.example.kpkn.screens.onboarding.design.formatDecimalEs
import com.example.kpkn.ui.design.KpknSurface
import com.example.kpkn.ui.design.KpknType

/** Escala de esfuerzo elegida por el usuario en las vistas de progreso. */
enum class EffortDisplayScale(val label: String) {
    RIR("RIR"),
    RPE("RPE"),
}

internal fun EffortDisplayScale.valueFromRir(rir: Double): Double =
    if (this == EffortDisplayScale.RIR) rir.coerceAtLeast(0.0) else (10.0 - rir).coerceIn(1.0, 10.0)

internal fun EffortDisplayScale.opposite(): EffortDisplayScale =
    if (this == EffortDisplayScale.RIR) EffortDisplayScale.RPE else EffortDisplayScale.RIR

internal fun EffortDisplayScale.formatValue(rir: Double): String =
    formatDecimalEs(valueFromRir(rir), 1)

internal fun EffortDisplayScale.formatPrimary(rir: Double): String =
    "$label ${formatValue(rir)}"

internal fun EffortDisplayScale.formatSecondary(rir: Double): String =
    opposite().formatPrimary(rir)

/** Selector compacto RIR / RPE para alternar la escala de esfuerzo en tiempo real. */
@Composable
fun EffortScaleMiniToggle(
    scale: EffortDisplayScale,
    onSelect: (EffortDisplayScale) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(pillShape)
            .background(KpknSurface.inset)
            .border(1.dp, KpknSurface.moduleBorder, pillShape)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EffortDisplayScale.entries.forEach { option ->
            val on = option == scale
            Box(
                modifier = Modifier
                    .height(28.dp)
                    .clip(pillShape)
                    .background(if (on) WizardColors.text else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(option) },
                    )
                    .semantics { this.selected = on }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option.label,
                    style = KpknType.caption.copy(
                        fontFamily = WizardFonts.body,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                    ),
                    color = if (on) WizardColors.ctaContent else WizardColors.textMuted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
