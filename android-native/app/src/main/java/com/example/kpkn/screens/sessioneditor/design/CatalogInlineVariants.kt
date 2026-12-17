package com.example.kpkn.screens.sessioneditor.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.kpkn.data.models.ExerciseMuscleInfo
import com.example.kpkn.domain.exercises.catalogv2.ExerciseCatalogAxisPolicy
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.entreno.SymbolPalette
import com.example.kpkn.screens.sessioneditor.components.exerciseCatalogAxisLabel
import com.example.kpkn.screens.sessioneditor.components.exerciseCatalogVariantTagLabel
import com.example.kpkn.ui.components.icons.KpknLineIcons
import com.example.kpkn.ui.design.KpknChip
import com.example.kpkn.ui.design.KpknSurface
import com.example.kpkn.ui.design.KpknTextAction
import com.example.kpkn.ui.design.KpknType

/** Solo valores materializados y compatibles con el implemento que se está mostrando. */
internal data class CatalogInlineAxis(
    val id: String,
    val values: List<String>,
    val selectedValue: String?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatalogInlineVariants(
    definitionId: String,
    axes: List<CatalogInlineAxis>,
    onSelect: (String, String) -> Unit,
    onOpenFicha: () -> Unit,
    modifier: Modifier = Modifier,
    missingAxesPrompt: String? = null,
    customVariants: List<ExerciseMuscleInfo> = emptyList(),
    selectedCustomVariantId: String? = null,
    onSelectCustomVariant: ((ExerciseMuscleInfo) -> Unit)? = null,
    onRequestAddCustomImplement: (() -> Unit)? = null,
    onDeleteCustomVariant: ((ExerciseMuscleInfo) -> Unit)? = null,
) {
    val totalSteps = axes.size
    val hasImplementAxis = axes.any { it.id == "implement" }
    Column(
        modifier = modifier
            .padding(start = 60.dp, end = 12.dp, bottom = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(KpknSurface.module)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "¿Cómo lo vas a hacer?",
            style = KpknType.bodyStrong.copy(fontWeight = FontWeight.SemiBold),
            color = WizardColors.text,
        )
        if (!missingAxesPrompt.isNullOrBlank()) {
            Text(
                text = missingAxesPrompt,
                style = KpknType.caption,
                color = SymbolPalette.energia,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SymbolPalette.energia.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        axes.forEachIndexed { index, axis ->
            Column(
                modifier = Modifier.testTag("catalog_inline_${axis.id}"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val axisLabel = exerciseCatalogAxisLabel(axis.id, definitionId)
                val stepTitle = if (totalSteps > 1) {
                    "Paso ${index + 1} de $totalSteps · $axisLabel"
                } else {
                    axisLabel
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stepTitle,
                        style = KpknType.caption,
                        color = WizardColors.textMuted,
                    )
                    if (ExerciseCatalogAxisPolicy.isOptionalAxis(axis.id)) {
                        Text(
                            text = "· opcional",
                            style = KpknType.caption,
                            color = WizardColors.textFaint,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    axis.values.forEach { value ->
                        val label = exerciseCatalogVariantTagLabel(value, definitionId)
                        if (axis.id == "pulley_height") {
                            PulleyHeightOption(
                                value = value,
                                label = label,
                                selected = selectedCustomVariantId == null && value == axis.selectedValue,
                                onClick = { onSelect(axis.id, value) },
                            )
                        } else {
                            KpknChip(
                                text = label,
                                selected = selectedCustomVariantId == null && value == axis.selectedValue,
                                onClick = { onSelect(axis.id, value) },
                            )
                        }
                    }
                    if (axis.id == "implement") {
                        CustomImplementChipsRow(
                            customVariants = customVariants,
                            selectedCustomVariantId = selectedCustomVariantId,
                            onSelectCustomVariant = onSelectCustomVariant,
                            onRequestAddCustomImplement = onRequestAddCustomImplement,
                            onDeleteCustomVariant = onDeleteCustomVariant,
                        )
                    }
                }
            }
        }
        if (!hasImplementAxis && (customVariants.isNotEmpty() || onRequestAddCustomImplement != null)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Implemento personalizado",
                    style = KpknType.caption,
                    color = WizardColors.textMuted,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CustomImplementChipsRow(
                        customVariants = customVariants,
                        selectedCustomVariantId = selectedCustomVariantId,
                        onSelectCustomVariant = onSelectCustomVariant,
                        onRequestAddCustomImplement = onRequestAddCustomImplement,
                        onDeleteCustomVariant = onDeleteCustomVariant,
                    )
                }
            }
        }
        KpknTextAction(text = "Ver ficha", onClick = onOpenFicha)
    }
}

@Composable
private fun CustomImplementChipsRow(
    customVariants: List<ExerciseMuscleInfo>,
    selectedCustomVariantId: String?,
    onSelectCustomVariant: ((ExerciseMuscleInfo) -> Unit)?,
    onRequestAddCustomImplement: (() -> Unit)?,
    onDeleteCustomVariant: ((ExerciseMuscleInfo) -> Unit)?,
) {
    customVariants.forEach { variant ->
        val chipLabel = variant.customImplementLabel ?: variant.equipment ?: variant.name
        val isChosen = variant.id == selectedCustomVariantId
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            KpknChip(
                text = chipLabel,
                selected = isChosen,
                onClick = { onSelectCustomVariant?.invoke(variant) },
            )
            if (onDeleteCustomVariant != null) {
                Icon(
                    imageVector = KpknLineIcons.Close,
                    contentDescription = "Eliminar variante $chipLabel",
                    tint = WizardColors.textMuted,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { onDeleteCustomVariant(variant) }
                        .padding(3.dp),
                )
            }
        }
    }
    if (onRequestAddCustomImplement != null) {
        KpknChip(
            text = "+ Personalizado",
            selected = false,
            onClick = onRequestAddCustomImplement,
        )
    }
}

/** Raíl y punto a la altura real; cada opción conserva al menos 48 dp de objetivo táctil. */
@Composable
private fun PulleyHeightOption(value: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val ink = if (selected) WizardColors.ctaContent else WizardColors.text
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics { contentDescription = "Polea $label" }
            .toggleable(value = selected, role = Role.RadioButton, onValueChange = { onClick() })
            .padding(vertical = 4.dp)
            .background(if (selected) WizardColors.text else KpknSurface.inset, RoundedCornerShape(12.dp))
            .border(1.dp, WizardColors.divider, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 12.dp, height = 24.dp)) {
            val x = size.width / 2
            drawLine(ink.copy(alpha = 0.4f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            val position = when (value) { "high" -> 0.15f; "low" -> 0.85f; else -> 0.5f }
            drawCircle(ink, radius = 3.dp.toPx(), center = Offset(x, size.height * position))
        }
        Text(label, style = KpknType.chip, color = ink)
    }
}
