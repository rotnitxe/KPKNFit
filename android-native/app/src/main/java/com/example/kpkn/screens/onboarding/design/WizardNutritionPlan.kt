package com.example.kpkn.screens.onboarding.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.kpkn.R
import com.example.kpkn.data.models.PlanDirection
import com.example.kpkn.domain.nutrition.PlanMacro
import com.example.kpkn.domain.nutrition.PlanTuning
import com.example.kpkn.domain.nutrition.PlanValues
import com.example.kpkn.domain.nutrition.WizardPacePreset
import com.example.kpkn.domain.nutrition.goalDateSpanText
import com.example.kpkn.ui.theme.MacroColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lo que dibuja el panel del plan de alimentación. Inmutable y sin Android: la parte viva (arrastres en
 * curso, escritura al borrador) la lleva quien lo compone.
 */
@Immutable
data class WizardNutritionPlanModel(
    /** El plan que se ve, con sus límites, ritmo y avisos derivados. */
    val tuning: PlanTuning,
    /** Días del reparto semanal; vacío o un solo día = sin franja. */
    val days: List<WizardNutritionDay> = emptyList(),
    /** Día elegido en la franja (anillos a sus objetivos); null = la media. */
    val selectedDay: Int? = null,
    /** false = solo lectura: deslizadores y ritmo apagados y sin «restablecer». */
    val editable: Boolean = true,
    /** La página está activa: los anillos barren desde 0 la primera vez que lo está. */
    val active: Boolean = true,
    /** Hay un arrastre en curso: la franja de días espera a que se suelte. */
    val dragging: Boolean = false,
    /** Texto de accesibilidad del botón de restablecer. */
    val resetLabel: String = "Restablecer a la recomendación",
    /** Meta de peso: con ella y una dirección que no sea Mantener, el panel añade «Hasta tu objetivo». */
    val goal: WizardNutritionGoal? = null,
    /** true cuando los números provienen de la recomendación automática de KPKN. */
    val isRecommendation: Boolean = true,
    /** false por defecto: muestra primero la propuesta en lectura y despliega deslizadores al tocar «Editar». */
    val editingOpen: Boolean = false,
)

/** Meta de peso del plan: el peso de hoy y el objetivo, en kg; [unit] es la del alta, para mostrarlos. */
@Immutable
data class WizardNutritionGoal(
    val currentKg: Double,
    val targetKg: Double,
    val unit: WizardMassUnit = WizardMassUnit.KG,
)

/** Acciones del panel. Las de arrastre llegan continuas; [onChangeFinished] al soltar. */
@Immutable
class WizardNutritionPlanCallbacks(
    val onProtein: (Int) -> Unit,
    val onCarbs: (Int) -> Unit,
    val onFat: (Int) -> Unit,
    val onPaceRate: (Double) -> Unit,
    val onPacePreset: (WizardPacePreset) -> Unit,
    val onChangeFinished: () -> Unit,
    val onReset: () -> Unit,
    val onSelectDay: (Int?) -> Unit,
    val onToggleEditing: () -> Unit = {},
)

/** Lado máximo de los anillos: 260 dp (en una pantalla más estrecha ocupan todo el ancho). */
private val WizardRingsMaxSize = 260.dp

/** Resumen para lectores de pantalla de los anillos: kcal y gramos (el día elegido, si lo hay). */
fun wizardNutritionRingsDescription(shown: PlanValues, day: WizardNutritionDay?): String {
    val prefix = day?.let { "${weekdayNameEs(it.date.dayOfWeek).replaceFirstChar { c -> c.uppercase() }}: " }.orEmpty()
    return prefix + "plan de ${formatKcalEs(shown.kcal)} kilocalorías al día: " +
        "${shown.proteinG} gramos de proteína, ${shown.carbsG} de hidratos y ${shown.fatG} de grasas"
}

/**
 * Panel «Tu plan de alimentación»: anillos con las kcal en grande, franja de días (solo con reparto
 * variable), avisos en vivo, control de ritmo y un deslizador por macro. Sin tarjetas: secciones separadas
 * por un filete, sobre la superficie negra del wizard.
 *
 * Sin estado propio salvo el de animación: todo lo que cambia entra por [model] y sale por [callbacks]. Se
 * dibuja dentro del `verticalScroll` de la página: no hay listas perezosas ni scroll anidado.
 */
@Composable
fun WizardNutritionPlanPanel(
    model: WizardNutritionPlanModel,
    callbacks: WizardNutritionPlanCallbacks,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = wizardReducedMotion()
    val tuning = model.tuning
    val day = model.selectedDay?.let { model.days.getOrNull(it) }
    val shown = day?.values ?: tuning.values
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(model.active) { if (model.active) appeared = true }
    val loss = (tuning.weeklyChangeKg ?: 0.0) < 0.0

    Column(modifier = modifier.fillMaxWidth()) {
        ProposalCalloutBanner(
            isRecommendation = model.isRecommendation,
            isEdited = tuning.isEdited,
            modifier = Modifier.testTag("setup-nutrition-proposal-banner"),
        )
        Spacer(Modifier.height(18.dp))

        Box(Modifier.fillMaxWidth()) {
            WizardMacroRings(
                kcal = shown.kcal,
                fractions = macroRingFractions(tuning, shown),
                caption = day?.let { "kcal · ${weekdayNameEs(it.date.dayOfWeek)}" } ?: "kcal al día",
                description = wizardNutritionRingsDescription(shown, day),
                appeared = appeared,
                reducedMotion = reducedMotion,
                // El tope va ANTES de fillMaxWidth: al revés, fillMaxWidth fija el ancho de la página y el tope no actúa.
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = WizardRingsMaxSize)
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
        }

        if (model.days.size > 1) {
            Spacer(Modifier.height(8.dp))
            WizardDayStrip(
                days = model.days,
                selectedIndex = model.selectedDay,
                enabled = !model.dragging,
                onSelect = callbacks.onSelectDay,
            )
        }

        Spacer(Modifier.height(8.dp))
        WizardPlanWarnings(warnings = tuning.warnings, loss = loss, reducedMotion = reducedMotion)

        if (!model.editingOpen) {
            Spacer(Modifier.height(12.dp))
            PanelDivider()
            Spacer(Modifier.height(14.dp))
            MacroSummaryGrid(
                tuning = tuning,
                shown = shown,
                hasSelectedDay = day != null,
                modifier = Modifier.testTag("setup-nutrition-macro-summary"),
            )
            val paceWeeklyKg = tuning.weeklyChangeKg
            if (paceWeeklyKg != null) {
                Spacer(Modifier.height(14.dp))
                PanelDivider()
                Spacer(Modifier.height(12.dp))
                PaceSummaryRow(
                    weeklyChangeKg = paceWeeklyKg,
                    modifier = Modifier.testTag("setup-nutrition-pace-summary"),
                )
            }
            if (model.editable) {
                Spacer(Modifier.height(16.dp))
                NutritionEditToggleButton(
                    editingOpen = false,
                    onClick = callbacks.onToggleEditing,
                )
            }
        }

        AnimatedVisibility(
            visible = model.editingOpen,
            enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(200)) + expandVertically(tween(240)),
            exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(150)) + shrinkVertically(tween(200)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                if (tuning.weeklyChangeKg != null) {
                    Spacer(Modifier.height(10.dp))
                    PanelDivider()
                    Spacer(Modifier.height(16.dp))
                    WizardPaceGauge(
                        tuning = tuning,
                        reducedMotion = reducedMotion,
                        editable = model.editable,
                        onRateChange = callbacks.onPaceRate,
                        onRateChangeFinished = callbacks.onChangeFinished,
                        onPreset = callbacks.onPacePreset,
                    )
                }

                Spacer(Modifier.height(12.dp))
                PanelDivider()
                Spacer(Modifier.height(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MacroRow(PlanMacro.PROTEIN, "Proteína", MacroColors.protein, "setup-nutrition-protein", model, callbacks)
                    MacroRow(PlanMacro.CARBS, "Hidratos", MacroColors.carbs, "setup-nutrition-carbs", model, callbacks)
                    MacroRow(PlanMacro.FAT, "Grasas", MacroColors.fat, "setup-nutrition-fat", model, callbacks)
                }

                if (model.editable) {
                    Spacer(Modifier.height(16.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (tuning.isEdited) {
                            NutritionResetProposalButton(
                                onClick = callbacks.onReset,
                                modifier = Modifier.testTag("setup-nutrition-reset"),
                            )
                        }
                        NutritionEditToggleButton(
                            editingOpen = true,
                            onClick = callbacks.onToggleEditing,
                        )
                    }
                }
            }
        }

        // «Hasta tu objetivo»: solo con meta y una dirección que la lleve (Definir o Volumen), con el ritmo en vivo.
        val goal = model.goal
        val direction = tuning.context.direction
        val weeklyKg = tuning.weeklyChangeKg
        if (goal != null && weeklyKg != null && direction != null &&
            direction != PlanDirection.MAINTENANCE && direction != PlanDirection.PROFESSIONAL
        ) {
            Spacer(Modifier.height(16.dp))
            PanelDivider()
            Spacer(Modifier.height(16.dp))
            WizardGoalSection(goal = goal, weeklyKg = weeklyKg)
        }
    }
}

/** Aviso superior explícito: indica que estas calorías son la propuesta editable de KPKN (o ya editadas). */
@Composable
private fun ProposalCalloutBanner(
    isRecommendation: Boolean,
    isEdited: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        isRecommendation && !isEdited -> WizardColors.done
        isRecommendation && isEdited -> WizardColors.cta
        else -> WizardColors.text
    }
    val eyebrow = when {
        isRecommendation && !isEdited -> "PROPUESTA DE KPKN"
        isRecommendation && isEdited -> "PROPUESTA EDITADA POR TI"
        else -> "TUS VALORES"
    }
    val body = when {
        isRecommendation && !isEdited ->
            "Estas calorías y macros son la propuesta recomendada por KPKN según tus datos. Puedes continuar así o editarlos cuando quieras."
        isRecommendation && isEdited ->
            "Ajustaste la propuesta recomendada por KPKN. Puedes restablecerla en cualquier momento."
        else ->
            "Calorías y macros definidos por ti según tu referencia."
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(WizardColors.cardFill, WizardShapes.card)
            .border(1.dp, accent.copy(alpha = 0.38f), WizardShapes.card)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.kpkn_simbolo),
                contentDescription = null,
                colorFilter = ColorFilter.tint(accent),
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = eyebrow,
                style = WizardTypography.eyebrow,
                color = accent,
            )
        }
        Text(
            text = body,
            style = WizardTypography.bodySmall,
            color = WizardColors.textMuted,
        )
    }
}

/** Resumen de macros en solo lectura para mostrar la propuesta sin abrumar con deslizadores. */
@Composable
private fun MacroSummaryGrid(
    tuning: PlanTuning,
    shown: PlanValues,
    hasSelectedDay: Boolean,
    modifier: Modifier = Modifier,
) {
    val totalKcal = shown.kcal.coerceAtLeast(1)
    val proteinPct = if (hasSelectedDay) ((shown.proteinG * 4.0 / totalKcal) * 100.0).roundToInt() else tuning.proteinPercent
    val carbsPct = if (hasSelectedDay) ((shown.carbsG * 4.0 / totalKcal) * 100.0).roundToInt() else tuning.carbsPercent
    val fatPct = if (hasSelectedDay) ((shown.fatG * 9.0 / totalKcal) * 100.0).roundToInt() else tuning.fatPercent

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MacroSummaryTile("Proteína", "${shown.proteinG} g", "$proteinPct %", MacroColors.protein, Modifier.weight(1f))
        MacroSummaryTile("Hidratos", "${shown.carbsG} g", "$carbsPct %", MacroColors.carbs, Modifier.weight(1f))
        MacroSummaryTile("Grasas", "${shown.fatG} g", "$fatPct %", MacroColors.fat, Modifier.weight(1f))
    }
}

@Composable
private fun MacroSummaryTile(
    label: String,
    grams: String,
    percent: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(WizardColors.cardFill, WizardShapes.card)
            .border(1.dp, WizardColors.cardBorder, WizardShapes.card)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(7.dp).background(color, CircleShape))
            Text(text = label, style = WizardTypography.note, color = WizardColors.textMuted)
        }
        Text(text = grams, style = WizardTypography.cardTitle, color = WizardColors.text)
        Text(text = percent, style = WizardTypography.note, color = WizardColors.textFaint)
    }
}

/** Línea breve en solo lectura del ritmo semanal mientras el editor de ritmo y macros está plegado. */
@Composable
private fun PaceSummaryRow(
    weeklyChangeKg: Double,
    modifier: Modifier = Modifier,
) {
    val rateLabel = when {
        abs(weeklyChangeKg) < 0.02 -> "Mantenimiento (~0 kg/sem)"
        weeklyChangeKg < 0.0 -> "-${formatDecimalEs(abs(weeklyChangeKg), 2)} kg/sem"
        else -> "+${formatDecimalEs(weeklyChangeKg, 2)} kg/sem"
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "Ritmo estimado", style = WizardTypography.note, color = WizardColors.textMuted)
        Text(text = rateLabel, style = WizardTypography.controlLabel, color = WizardColors.text)
    }
}

/** Botón dedicado para abrir o cerrar la edición de calorías y macros. */
@Composable
private fun NutritionEditToggleButton(
    editingOpen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(CircleShape)
            .background(if (editingOpen) WizardColors.cta else WizardColors.glassFill, CircleShape)
            .then(
                if (editingOpen) Modifier else Modifier.border(1.dp, WizardColors.glassBorder, CircleShape),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("setup-nutrition-edit-toggle"),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (editingOpen) Icons.Filled.Check else Icons.Filled.Tune,
            contentDescription = null,
            tint = if (editingOpen) WizardColors.ctaContent else WizardColors.text,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = if (editingOpen) "Listo, ocultar edición" else "Editar calorías y macros",
            style = WizardTypography.controlLabel,
            color = if (editingOpen) WizardColors.ctaContent else WizardColors.text,
        )
    }
}

/** Botón claro dentro de la edición para volver a la propuesta recomendada por KPKN. */
@Composable
private fun NutritionResetProposalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = WizardSpacing.touchTarget)
            .clip(CircleShape)
            .background(WizardColors.glassFill, CircleShape)
            .border(1.dp, WizardColors.glassBorder, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.RestartAlt,
            contentDescription = null,
            tint = WizardColors.textMuted,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = "Restablecer propuesta",
            style = WizardTypography.controlLabel,
            color = WizardColors.textMuted,
        )
    }
}

/** Sección «Hasta tu objetivo»: curva a ritmo del plan y fecha estimada con el mismo ±15 %. Sin caja, con su título. */
@Composable
private fun WizardGoalSection(goal: WizardNutritionGoal, weeklyKg: Double) {
    val span = remember(goal.currentKg, goal.targetKg, weeklyKg) {
        goalDateSpanText(goal.currentKg, goal.targetKg, weeklyKg)
    }
    Column(modifier = Modifier.fillMaxWidth().testTag("setup-nutrition-goal")) {
        Text(
            text = "Hasta tu objetivo",
            style = WizardTypography.controlLabel,
            color = WizardColors.text,
        )
        Spacer(Modifier.height(8.dp))
        WizardGoalProjection(
            currentKg = goal.currentKg,
            targetKg = goal.targetKg,
            weeklyChangeKg = weeklyKg,
            unit = goal.unit,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (span != null) "Fecha estimada: $span" else "Con este ritmo no llegas a tu objetivo.",
            style = WizardTypography.note,
            color = WizardColors.textMuted,
        )
    }
}

@Composable
private fun MacroRow(
    macro: PlanMacro,
    label: String,
    color: Color,
    tag: String,
    model: WizardNutritionPlanModel,
    callbacks: WizardNutritionPlanCallbacks,
) {
    val tuning = model.tuning
    val values = tuning.values
    val weight = tuning.context.knownWeightKg
    val grams = values.gramsOf(macro)
    val perKg = if (weight != null && macro != PlanMacro.CARBS) {
        "${formatDecimalEs(grams / weight, 1)} g/kg"
    } else {
        null
    }
    WizardMacroSlider(
        label = label,
        color = color,
        grams = grams,
        range = tuning.limits.of(macro),
        reachableMaxG = tuning.reachableMaxOf(macro),
        baselineG = tuning.baseline.gramsOf(macro),
        kcal = when (macro) {
            PlanMacro.PROTEIN -> tuning.proteinKcal
            PlanMacro.CARBS -> tuning.carbsKcal
            PlanMacro.FAT -> tuning.fatKcal
        },
        percent = when (macro) {
            PlanMacro.PROTEIN -> tuning.proteinPercent
            PlanMacro.CARBS -> tuning.carbsPercent
            PlanMacro.FAT -> tuning.fatPercent
        },
        perKgText = perKg,
        enabled = model.editable,
        onGramsChange = when (macro) {
            PlanMacro.PROTEIN -> callbacks.onProtein
            PlanMacro.CARBS -> callbacks.onCarbs
            PlanMacro.FAT -> callbacks.onFat
        },
        onGramsChangeFinished = callbacks.onChangeFinished,
        testTag = tag,
    )
}

/** Filete entre secciones (el mismo del resto de la página larga). */
@Composable
private fun PanelDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(WizardColors.divider),
    )
}
