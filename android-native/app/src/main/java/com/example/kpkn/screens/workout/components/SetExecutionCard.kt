package com.example.kpkn.screens.workout.components

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import com.example.kpkn.domain.training.VariantLoadEstimates
import com.example.kpkn.domain.workout.LiveRom
import com.example.kpkn.ui.design.depth.KpknShadow
import com.example.kpkn.ui.design.depth.kpknShadow
import com.example.kpkn.domain.workout.RepsCarouselMath
import com.example.kpkn.domain.workout.isMyoReps
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import com.example.kpkn.screens.onboarding.design.wizardReducedMotion
import com.example.kpkn.domain.performance.StrengthModel
import com.example.kpkn.domain.training.resolveLiveApreBlock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

import com.example.kpkn.data.models.*
import com.example.kpkn.domain.biomechanics.metrics.CountConfidence
import com.example.kpkn.domain.calculations.estimatePercent1RM
import com.example.kpkn.domain.workout.SetTechniqueScope
import com.example.kpkn.domain.workout.scheduledTechniquePlan
import com.example.kpkn.domain.workout.isInlineEditorScheduledTechnique
import com.example.kpkn.domain.workout.techniqueScope
import com.example.kpkn.domain.workout.volumeReplacedLabel
import com.example.kpkn.screens.sessioneditor.components.DropSetPlanDefaults
import com.example.kpkn.screens.sessioneditor.components.RestPausePlanDefaults
import com.example.kpkn.screens.workout.*
import com.example.kpkn.ui.components.KpknSheet
import com.example.kpkn.ui.components.KpknDropdownMenu
import com.example.kpkn.ui.components.icons.KpknLineIcons
import com.example.kpkn.screens.onboarding.design.WizardFonts
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.entreno.SymbolPalette
import com.example.kpkn.ui.design.KpknShape
import com.example.kpkn.ui.design.KpknSurface
import com.example.kpkn.ui.design.KpknType
import com.example.kpkn.screens.workout.design.WorkoutVideoChip
import com.example.kpkn.screens.workout.design.WorkoutVideoMenuPositionProvider
import com.example.kpkn.screens.workout.design.WorkoutVideoMenuTag
import com.example.kpkn.screens.workout.design.WorkoutVideoRepsSuggestion
import java.util.Locale

/** Full range of motion; the slider's starting point only for exercises that track ROM. */
private const val DEFAULT_ROM_PERCENT = 100

private fun resolveTechniqueFollowUpReps(
    currentSet: ExerciseSet,
    resolvedPlannedUnitMode: UnitModeV2,
    activeGuidedPhase: GuidedTechniquePhase?,
    activeRestReps: Int,
    scheduledPlan: com.example.kpkn.domain.workout.ScheduledTechniquePlan?,
    scheduledPhaseIndex: Int,
): Int? {
    if (resolvedPlannedUnitMode != UnitModeV2.REPS) return null
    return when {
        activeGuidedPhase is GuidedTechniquePhase.DropSet -> RestPausePlanDefaults.Reps
        activeGuidedPhase is GuidedTechniquePhase.RestPauseCountdown ||
            activeGuidedPhase is GuidedTechniquePhase.RestPauseReps -> activeRestReps
        scheduledPlan != null && scheduledPhaseIndex > 0 -> scheduledPlan.followUpReps
        currentSet.techniqueScope() == SetTechniqueScope.VOLUME_REPLACED &&
            !currentSet.isInlineEditorScheduledTechnique() ->
            currentSet.targetReps?.takeIf { it in 1..6 }
                ?: com.example.kpkn.domain.workout.ScheduledTechniqueDefaults.FOLLOW_UP_REPS
        else -> null
    }
}

private fun resolveTechniqueCtaLabel(
    currentSet: ExerciseSet,
    sessionCompletedSet: CompletedSet?,
    showAmrapResult: Boolean,
    activeGuidedPhase: GuidedTechniquePhase?,
    scheduledPlan: com.example.kpkn.domain.workout.ScheduledTechniquePlan?,
    scheduledMainCapturePresent: Boolean,
    scheduledPhaseIndex: Int,
): String? {
    if (showAmrapResult) return null
    if (activeGuidedPhase != null) {
        val base = when {
            activeGuidedPhase is GuidedTechniquePhase.DropSet -> "Registrar drop-set"
            currentSet.isMyoReps() -> "Registrar myo-rep"
            else -> "Registrar rest-pause"
        }
        val (step, total) = when (activeGuidedPhase) {
            is GuidedTechniquePhase.DropSet -> (activeGuidedPhase.index + 1) to activeGuidedPhase.total
            is GuidedTechniquePhase.RestPauseCountdown -> (activeGuidedPhase.index + 1) to activeGuidedPhase.total
            is GuidedTechniquePhase.RestPauseReps -> (activeGuidedPhase.index + 1) to activeGuidedPhase.total
        }
        return if (total > 1) "$base $step/$total" else base
    }
    if (scheduledPlan != null && scheduledMainCapturePresent && scheduledPhaseIndex > 0) {
        val base = when {
            scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET -> "Registrar drop-set"
            currentSet.isMyoReps() -> "Registrar myo-rep"
            else -> "Registrar rest-pause"
        }
        val total = (scheduledPlan.phaseCount - 1).coerceAtLeast(1)
        val step = scheduledPhaseIndex.coerceIn(1, total)
        return if (total > 1) "$base $step/$total" else base
    }
    if (currentSet.techniqueScope() == SetTechniqueScope.VOLUME_REPLACED &&
        !currentSet.isInlineEditorScheduledTechnique() &&
        sessionCompletedSet == null
    ) {
        return when {
            currentSet.isDropSet || currentSet.plannedIntensityTechniques.any { it.type == TechniqueType.DROP_SET } -> "Registrar drop-set"
            currentSet.isMyoReps() -> "Registrar myo-rep"
            else -> "Registrar rest-pause"
        }
    }
    return null
}

private data class DropSetEntry(
    val weight: Double,
    val reps: Int,
)

@Composable
private fun VolumeReplacedTechniqueBand(label: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(Color(0x2EF2EEE6)),
        )
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                letterSpacing = 0.8.sp,
            ),
            fontWeight = FontWeight.Bold,
            color = Color(0xD9F2EEE6),
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(Color(0x2EF2EEE6)),
        )
    }
}

private fun activeRepRange(set: ExerciseSet, side: String?): RepRange? =
    set.effectiveRepRangeForSide(side)

// ─── AMRAP Config Sheet ────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmrapConfigSheet(
    plannedMinReps: Int?,
    plannedTargetName: String,
    initialReachFailure: Boolean,
    initialReserveReps: Int?,
    onApply: (minReps: Int?, reachFailure: Boolean, reserveReps: Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var minReps by remember { mutableStateOf(plannedMinReps?.toString() ?: "") }
    var reachFailure by remember { mutableStateOf(initialReachFailure) }
    var reserveReps by remember { mutableStateOf(initialReserveReps?.toString() ?: "") }
    // Refinamiento 02: hoja del prototipo (campos, elección en píldoras y «Aplicar» al pie) en vez de los campos de Material.
    LiveSheet(title = "Configurar AMRAP", onDismiss = onDismiss, tag = "live-amrap-config",
        footer = { LiveSheetPrimary("Aplicar", { onApply(minReps.toIntOrNull()?.takeIf { it > 0 }, reachFailure, reserveReps.toIntOrNull()) }) }) {
        LiveSheetSubtitle(plannedTargetName)
        LiveSheetLabeledField("Repeticiones mínimas", minReps, { minReps = it.filter { c -> c.isDigit() } },
            keyboardType = KeyboardType.Number, placeholder = plannedMinReps?.toString() ?: "Sin mínimo", tag = "live-amrap-min")
        LiveSheetSectionLabel("Objetivo de la serie")
        LiveSheetChoiceRow(listOf(true to "Llegar al fallo", false to "Reservar reps"), { it == reachFailure },
            { reachFailure = it; if (it) reserveReps = "" }, tagPrefix = "live-amrap-goal")
        if (!reachFailure) {
            LiveSheetLabeledField("RIR · repeticiones en reserva", reserveReps, { reserveReps = it.filter { c -> c.isDigit() } },
                keyboardType = KeyboardType.Number, tag = "live-amrap-rir")
        }
    }
}

@Composable
private fun WorkoutStepperField(
    value: String,
    onValueChange: (String) -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
    buttonsEnabled: Boolean = true,
    textInputEnabled: Boolean = true,
    isError: Boolean = false,
    textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    accentColor: Color = MaterialTheme.colorScheme.primary,
    roomier: Boolean = false,
    placeholder: String? = null,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
    }
    val controlHeight = if (roomier) 60.dp else 56.dp
    val buttonWidth = if (roomier) 34.dp else 32.dp
    val buttonShape = RoundedCornerShape(12.dp)
    val disabledColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    val enabledIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.74f)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (isError) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.38f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
            },
        ),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .height(controlHeight)
            .bringIntoViewRequester(bringIntoViewRequester),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (roomier) 4.dp else 3.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (roomier) 4.dp else 3.dp, vertical = 5.dp),
        ) {
            Surface(
                modifier = Modifier
                    .width(buttonWidth)
                    .fillMaxHeight()
                    .clip(buttonShape)
                    .clickable(enabled = buttonsEnabled, onClick = onDecrement),
                shape = buttonShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (buttonsEnabled) 0.68f else 0.34f),
                contentColor = if (buttonsEnabled) enabledIconColor else disabledColor,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "Disminuir",
                        modifier = Modifier.size(if (roomier) 18.dp else 16.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = if (roomier) 72.dp else 64.dp)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.36f)),
                contentAlignment = Alignment.Center,
            ) {
                val resolvedFontSize = remember(value, textStyle.fontSize) {
                    when {
                        value.length >= 9 -> 11.sp
                        value.length >= 7 -> 12.sp
                        value.length >= 5 -> 14.sp
                        value.length == 4 -> 15.sp
                        else -> textStyle.fontSize
                    }
                }
                BasicTextField(
                    value = value,
                    onValueChange = { if (textInputEnabled) onValueChange(it) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp)
                        .onFocusEvent { focusState ->
                            if (focusState.isFocused) {
                                scope.launch { bringIntoViewRequester.bringIntoView() }
                            }
                        },
                    singleLine = true,
                    enabled = textInputEnabled,
                    textStyle = textStyle.copy(
                        fontSize = resolvedFontSize,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Black,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    ),
                    keyboardOptions = keyboardOptions,
                    maxLines = 1,
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (value.isBlank() && !placeholder.isNullOrBlank()) {
                                Text(
                                    text = placeholder,
                                    style = textStyle.copy(
                                        fontSize = resolvedFontSize,
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                                    ),
                                    maxLines = 1,
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            }

            Surface(
                modifier = Modifier
                    .width(buttonWidth)
                    .fillMaxHeight()
                    .clip(buttonShape)
                    .clickable(enabled = buttonsEnabled, onClick = onIncrement),
                shape = buttonShape,
                color = if (buttonsEnabled) {
                    accentColor.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.34f)
                },
                contentColor = if (buttonsEnabled) accentColor else disabledColor,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Aumentar",
                        modifier = Modifier.size(if (roomier) 18.dp else 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedbackExtraStepperRow(
    label: String,
    value: Int,
    maxValue: Int,
    accentColor: Color,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.9f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDecrement,
                enabled = value > 0,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    Icons.Default.Remove,
                    contentDescription = "Reducir $label",
                    modifier = Modifier.size(15.dp),
                    tint = if (value > 0) Color.White.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.3f),
                )
            }
            Text(
                value.toString(),
                modifier = Modifier.widthIn(min = 24.dp),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Black,
                color = if (value > 0) accentColor else Color.White.copy(alpha = 0.55f),
            )
            IconButton(
                onClick = onIncrement,
                enabled = value < maxValue,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Aumentar $label",
                    modifier = Modifier.size(15.dp),
                    tint = if (value < maxValue) accentColor else Color.White.copy(alpha = 0.3f),
                )
            }
        }
    }
}

@Composable
private fun IntegratedLoadInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String?,
    options: List<QuickLoadChipOption>,
    onChipSelected: (QuickLoadChipOption) -> Unit,
    loadModeMenuExpanded: Boolean,
    onLoadModeMenuOpen: () -> Unit,
    onLoadModeMenuDismiss: () -> Unit,
    onLoadModeSelected: (LoadModeV2) -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
    loadMode: LoadModeV2 = LoadModeV2.LOAD,
    inlineChipsInField: Boolean = false,
    loadPopTrigger: Any? = null,
    plateHint: com.example.kpkn.domain.training.PlateLoadLabel? = null,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val popScale = remember { Animatable(1f) }

    LaunchedEffect(loadPopTrigger) {
        if (loadPopTrigger != null && loadPopTrigger != 0L) {
            popScale.snapTo(1f)
            popScale.animateTo(1.18f, tween(180, easing = FastOutSlowInEasing))
            popScale.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
    }

    @Composable
    fun LoadValueField(modifier: Modifier = Modifier, shortenLabelOnOverflow: Boolean = false) {
        // En la fila de los ejercicios con ROM el campo es estrecho: si «CARGA (kg)» no cabe, queda «CARGA» en vez de cortarse (LV8).
        var useShortLabel by remember(label) { mutableStateOf(false) }
        val fullLabel = label.uppercase(Locale("es")).replace("(KG)", "(kg)")
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                // La unidad va en minúscula: «CARGA (kg)», no «CARGA (KG)» (LR1a).
                text = plateHint?.compact ?: if (useShortLabel) fullLabel.substringBefore(" (") else fullLabel,
                modifier = if(plateHint == null) Modifier else Modifier.testTag("load-plate-label").semantics { contentDescription = plateHint.text },
                style = KpknType.eyebrow.copy(fontSize = 10.sp, lineHeight = 14.sp),
                color = WizardColors.textMuted,
                maxLines = if(plateHint == null) 1 else 2,
                overflow = if(plateHint == null) TextOverflow.Ellipsis else TextOverflow.Clip,
                onTextLayout = { layout ->
                    if (plateHint == null && shortenLabelOnOverflow && !useShortLabel && layout.hasVisualOverflow) useShortLabel = true
                },
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = popScale.value
                        scaleY = popScale.value
                    }
                    .onFocusEvent { focusState ->
                        if (focusState.isFocused) {
                            scope.launch { bringIntoViewRequester.bringIntoView() }
                        }
                    },
                readOnly = false,
                enabled = true,
                singleLine = true,
                maxLines = 1,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                // 5.3: La misma tipografía y el mismo tamaño que las cifras de reps e intensidad de la misma tarjeta
                textStyle = KpknType.metricM.copy(
                    fontFamily = WizardFonts.display,
                    fontSize = if (value.length >= 7) 26.sp else 34.sp,
                    lineHeight = 44.sp,
                    fontWeight = FontWeight.Bold,
                    color = WizardColors.text,
                    textAlign = TextAlign.Center,
                    fontFeatureSettings = "'tnum' 1",
                ),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (value.isBlank() && !placeholder.isNullOrBlank()) {
                            // 5.3: Mismo estilo de marcador vacío (no cursiva, peso semi-bold y tono tenue como reps)
                            Text(
                                text = placeholder,
                                style = KpknType.metricM.copy(
                                    fontFamily = WizardFonts.display,
                                    fontSize = 34.sp,
                                    lineHeight = 44.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontStyle = FontStyle.Normal,
                                    color = WizardColors.textFaint,
                                    textAlign = TextAlign.Center,
                                    fontFeatureSettings = "'tnum' 1",
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            innerTextField()
                        }
                    }
                },
            )
        }
    }

    @Composable
    fun LoadChip(option: QuickLoadChipOption, index: Int, modifier: Modifier = Modifier, wrapContent: Boolean = false) {
        val hasKnownLoad = option.weight > 0 || option.targetLoadMode == LoadModeV2.BODYWEIGHT
        val labelText = when {
            option.isAuge || option.label.equals("Sugerido", ignoreCase = true) -> "Sugerida"
            else -> option.label
        }
        val valueText = if (!hasKnownLoad) "—" else when (option.targetLoadMode) {
            LoadModeV2.BODYWEIGHT -> if (option.weight <= 0.0) "0" else option.weight.toLiveNumberString()
            else -> option.weight.toLiveNumberString()
        }
        Surface(
            onClick = { onChipSelected(option) },
            enabled = hasKnownLoad,
            modifier = modifier.height(34.dp).testTag("quick_suggestion_chip_$index"),
            shape = RoundedCornerShape(11.dp),
            color = if (option.isAuge) Color(0xFFF49A6E).copy(alpha = .05f) else Color(0xFF111111),
            border = BorderStroke(1.dp, if (option.isAuge) Color(0xFFF49A6E).copy(alpha = .6f) else WizardColors.text.copy(alpha = .10f)),
        ) {
            Row(
                Modifier.fillMaxHeight().then(if (wrapContent) Modifier else Modifier.fillMaxWidth()).padding(horizontal = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(labelText, style = KpknType.caption.copy(fontSize = 9.sp, lineHeight = 12.sp),
                    color = if (option.isAuge) Color(0xFFF49A6E) else WizardColors.textMuted,
                    maxLines = 1, softWrap = false)
                Text(valueText, style = KpknType.chip.copy(fontSize = 12.sp, lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold, fontFeatureSettings = "'tnum' 1"),
                    color = WizardColors.text, maxLines = 1, softWrap = false)
            }
        }
    }

    @Composable
    fun QuickSuggestionRow(modifier: Modifier = Modifier) {
        // 5.2: Los tres chips en una fila horizontal, con el mismo ancho (weight(1f)), el mismo alto (<= 44 dp) y 8 dp entre ellos
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.take(3).forEachIndexed { index, option ->
                LoadChip(option = option, index = index, modifier = Modifier.weight(1f))
            }
        }
    }

    @Composable
    fun LoadModeButtonWithMenu() {
        Box {
            Row(
                Modifier.height(20.dp).semantics { contentDescription = "Cambiar tipo de carga" }
                    .clickable(role = Role.Button, onClick = onLoadModeMenuOpen),
                horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(when (loadMode) {
                    LoadModeV2.LOAD -> "Externa"
                    LoadModeV2.BODYWEIGHT -> "Corporal"
                    LoadModeV2.LASTRE -> "Lastre"
                    LoadModeV2.ASSISTED -> "Asistida"
                }, style = KpknType.caption.copy(fontSize = 10.sp), color = WizardColors.textMuted)
                Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(12.dp), tint = WizardColors.textMuted)
            }
            if (loadModeMenuExpanded) {
                LiveSheet(title = "Modo de carga", onDismiss = onLoadModeMenuDismiss, tag = "live-load-mode-sheet") {
                    LiveSheetSubtitle("Elige cómo expresar la carga de esta serie.")
                    LiveSheetChoiceRow(listOf(LoadModeV2.LOAD, LoadModeV2.BODYWEIGHT, LoadModeV2.LASTRE, LoadModeV2.ASSISTED).map { it to liveLoadModeLabel(it) },
                        { it == loadMode }, onLoadModeSelected, tagPrefix = "live-load-mode")
                }
            }
        }
    }

    // 5.1: La parte de arriba de la tarjeta ES la zona de la carga:
    // superficie #1A1A1A a todo el ancho, esquinas de arriba con radio 24 dp, sin doble borde ni márgenes laterales
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
        color = Color(0xFF1B1B1B),
        border = null,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth().heightIn(min = if (inlineChipsInField) 96.dp else 132.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            if (inlineChipsInField) {
                // LV8 (A3): en los ejercicios con ROM los chips van junto al valor. La fila de ROM de abajo ocupa justo el sitio de
                // la fila de chips que se libera aquí (6 dp + 38 dp), y la tarjeta mide lo mismo que la de un ejercicio sin ROM.
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LoadValueField(
                            Modifier
                                .weight(1f)
                                .widthIn(min = 64.dp),
                            shortenLabelOnOverflow = true,
                        )
                        inlineRomLoadOptions(options).forEachIndexed { index, option ->
                            LoadChip(
                                option = option,
                                index = index,
                                modifier = Modifier.widthIn(min = 56.dp),
                                wrapContent = true,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.align(Alignment.TopEnd),
                    ) {
                        LoadModeButtonWithMenu()
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxWidth()) {
                    LoadValueField(
                        Modifier
                            .fillMaxWidth(),
                    )
                    Box(
                        modifier = Modifier.align(Alignment.TopEnd),
                    ) {
                        LoadModeButtonWithMenu()
                    }
                }
                QuickSuggestionRow(Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * Relleno final de «Modo visual» (LR1a2, LV3), en una pantalla de 360 dp. El ✓ flotante mide 58 dp y queda a 16 dp del borde derecho
 * (`WorkoutRecordFabPlacement.kt`): su borde izquierdo está a 286 dp. La tarjeta (272 dp, centrada) termina a 316 dp y su contenido
 * deja 10 dp, así que la píldora acaba a 306 dp: el ✓ le pisa 20 dp. El texto debe acabar 8 dp antes del círculo: 20 + 8 = 28 dp.
 */
private val SetRecordFabEndPadding = 10.dp

/**
 * Alto de la carga (la parte de arriba de la tarjeta) que el panel guiado de drops deja a la vista al ponerse encima (LV8, ley 1): el panel
 * ocupa como máximo el resto de la tarjeta y se desplaza dentro si no cabe.
 */
private val GuidedPanelTopReserve = 112.dp

/** Iniciar o parar el temporizador de un ejercicio por tiempo (LV8): disco `inset` de 48 dp junto al valor; el icono va en tinta o, corriendo, en el acento. */
@Composable
private fun TimerToggleButton(running: Boolean, accentColor: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(KpknSurface.inset, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (running) Icons.Default.Stop else Icons.Default.PlayArrow,
            contentDescription = if (running) "Detener" else "Iniciar",
            modifier = Modifier.size(22.dp),
            tint = if (running) accentColor else WizardColors.text,
        )
    }
}

/**
 * Botón secundario de la tarjeta de la serie (LR1a, LR1a2, LV3): píldora con borde de tinta al 24 %, sin relleno, Inter SemiBold 13 / 16
 * (`KpknType.chip`), compacta de 36 dp de alto en una sola línea («Avanzado», «Modo visual») para no alargar la tarjeta ni quedar
 * bajo el ✓ flotante. Al pulsar escala a 0,97 con resorte y sin ripple.
 */
@Composable
private fun SetSecondaryPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // Relleno final de la píldora: el estándar de 10 dp, o el de «Modo visual» para no quedar bajo el ✓ (LR1a2, LV3).
    endPadding: Dp = 10.dp,
    iconOnly: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "setSecondaryPillScale",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(44.dp)
            .semantics { contentDescription = text }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(start = 10.dp, end = endPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(if (iconOnly) 17.dp else 15.dp), tint = WizardColors.textMuted)
            if (!iconOnly) Text(text, style = KpknType.chip.copy(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium),
                color = WizardColors.textMuted, maxLines = 1, softWrap = false)
        }
    }
}

/** Botón −/+ de la carga (prototipo 02): cuadro de 36 dp con esquinas de 12 dp, en una zona táctil de 44 dp. */
@Composable
private fun LoadStepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(WizardColors.text.copy(alpha = 0.05f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = WizardColors.textMuted)
        }
    }
}

/** V3 keeps the same single row and accessible labels when secondary actions need icons. */
@Composable
internal fun LiveSetCardActions(onAdvanced: () -> Unit, onVisual: () -> Unit, onHistory: () -> Unit, modifier: Modifier = Modifier) {
    val shortScreen = com.example.kpkn.screens.workout.LocalLiveSessionCompactLayout.current || LocalConfiguration.current.screenHeightDp < 800
    val fontScale = LocalDensity.current.fontScale
    // Prototipo 02: acciones sin borde, separadas del cuerpo por un filete; el texto solo se quita cuando no cabe.
    BoxWithConstraints(modifier.fillMaxWidth().height(44.dp).testTag("live-card-actions")) {
        val icons = maxWidth < 240.dp || (shortScreen && fontScale > 1.2f)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            SetSecondaryPill("Avanzado", LiveCardReferenceIcons.Advanced, onAdvanced,
                Modifier.weight(1f).testTag("secondary_pill_avanzado"), iconOnly = icons)
            SetSecondaryPill("Modo visual", LiveCardReferenceIcons.Camera, onVisual,
                Modifier.weight(1f).testTag("secondary_pill_modo_visual"), iconOnly = icons)
            SetSecondaryPill("Historial del ejercicio", KpknLineIcons.History, onHistory,
                Modifier.width(52.dp).testTag("secondary_pill_historial"), iconOnly = true)
        }
        HorizontalDivider(Modifier.align(Alignment.TopCenter), color = Color(0x0CFFFFFF))
    }
}

private fun inlineRomLoadOptions(options: List<QuickLoadChipOption>): List<QuickLoadChipOption> {
    if (options.isEmpty()) return emptyList()
    val picked = ArrayList<QuickLoadChipOption>(2)
    options.firstOrNull { it.isAuge }?.let { picked += it }
    options.firstOrNull { option -> option.label.startsWith("+") && option !in picked }?.let { picked += it }
    if (picked.size < 2) {
        options.firstOrNull { it !in picked }?.let { picked += it }
    }
    return picked.take(2)
}

private fun quickLoadIncrementFor(
    exercise: Exercise,
    currentSet: ExerciseSet,
    inventory: com.example.kpkn.data.models.EquipmentInventory? = null,
    customLoadStepKg: Double? = null,
    defaultLoadStepKg: Double? = null,
): Double =
    customLoadStepKg?.takeIf { it.isFinite() && it in 0.1..25.0 }
        ?: com.example.kpkn.screens.workout.calibrationIncrement(
            exercise = exercise,
            set = currentSet,
            inventory = inventory,
            defaultStepKg = defaultLoadStepKg,
        )

@Composable
internal fun WorkoutMiniTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        keyboardOptions = keyboardOptions,
        singleLine = true,
        modifier = modifier
            .heightIn(min = 48.dp)
            .bringIntoViewRequester(bringIntoViewRequester)
            .onFocusEvent { focusState ->
                if (focusState.isFocused) {
                    scope.launch { bringIntoViewRequester.bringIntoView() }
                }
            },
        shape = WorkoutUiTokens.InnerCardShape,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accentColor,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            focusedLabelColor = accentColor,
            unfocusedLabelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            cursorColor = MaterialTheme.colorScheme.onSurface,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedContainerColor = WorkoutUiTokens.setInnerHighestColor(),
            unfocusedContainerColor = WorkoutUiTokens.setInnerHighestColor(),
        )
    )
}

private enum class SetCardFace { Front, Technique, ExerciseMedia }

@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SetInputCardV2(
    exercise: Exercise,
    setIndex: Int,
    currentSet: ExerciseSet,
    ghostSet: CompletedSet?,
    sessionCompletedSet: CompletedSet? = null,
    weightSuggestion: WeightSuggestion? = null,
    previousSessionFirstSetWeight: Double? = null,
    thisSessionPreviousWorkingWeight: Double? = null,
    thisSessionPreviousSet: CompletedSet? = null,
    thisSessionPreviousSetLabel: String? = null,
    sessionAccentColor: Color = MaterialTheme.colorScheme.primary,
    isJustLogged: Boolean = false,
    lastOutcomeV2: SetOutcomeV2? = null,
    lastHomologatedResultV3: HomologatedPerformanceResult? = null,
    showPRsInWorkout: Boolean = true,
    hapticFeedbackEnabled: Boolean = true,
    onShowHistory: () -> Unit,
    onSetBodyWeight: (Double) -> Unit,
    initialBodyWeight: Double?,
    onConfigureSet: (() -> Unit)? = null,
    /** En una superserie, la letra del ejercicio («A1»): el kicker dice «RONDA n · A1». */
    supersetLabel: String? = null,
    recordActionHolder: RecordActionHolder,
    recordActionScopeOwner: Any? = null,
    recordActionPageKey: String? = null,
    recordFabHolder: RecordFabHolder? = null,
    isActivePage: Boolean = true,
    isSettledPage: Boolean = true,
    initialDraft: WorkoutSetDraft? = null,
    onDraftChange: (WorkoutSetDraft, String?) -> Unit = { _, _ -> },
    onExecutionError: ((SetAdvancedFeedback) -> Unit)? = null,
    onRevertExecutionError: (() -> Unit)? = null,
    persistedLoadModeBySet: Map<String, LoadModeV2> = emptyMap(),
    persistedLoadModeByExercise: Map<String, LoadModeV2> = emptyMap(),
    activeTag: String? = null,
    canInheritAuthoredLoad: Boolean = true,
    activeSide: String? = null,
    sideLocked: Boolean = false,
    rmSuggestedWeight: Double? = null,
    onRmWeightConsumed: (() -> Unit)? = null,
    adaptActionHolder: AdaptActionHolder? = null,
    onRecordV2: (
        loadMode: LoadModeV2,
        unitMode: UnitModeV2,
        weight: Double,
        value: Double,
        intensity: Double?,
        advanced: SetAdvancedFeedback,
        amrapOverride: Boolean,
        bodyWeight: Double?,
        side: String?,
        onResult: (RecordSetResult) -> Unit,
    ) -> Unit,
    godModeActionsVisible: Boolean = false,
    isDropSet: Boolean = false,
    isRestPause: Boolean = false,
    canDeleteSet: Boolean = true,
    onDropSet: (() -> Unit)? = null,
    onRestPause: (() -> Unit)? = null,
    onDeleteSet: (() -> Unit)? = null,
    onOmitSet: (() -> Unit)? = null,
    mediaCapture: com.example.kpkn.screens.workout.WorkoutMediaCaptureController? = null,
    onRetryPendingCaptures: () -> Unit = {},
    openMediaFace: Boolean = false,
    onMediaFaceConsumed: () -> Unit = {},
    /** Pedido desde «Opciones de la serie»: «advanced» gira a la cara Avanzado; «details» abre «Detalle del registro». */
    panelRequest: String? = null,
    onPanelRequestConsumed: () -> Unit = {},
    sessionMilestones: List<com.example.kpkn.data.models.SessionMilestone> = emptyList(),
    loadPopTrigger: Any? = null,
    /** Fija el fotograma del fuego del slider de esfuerzo (hojas de render y pruebas); nulo, el fuego corre solo. */
    effortFireSecondsOverride: Float? = null,
    videoAnalysis: com.example.kpkn.screens.workout.SetVideoAnalysisUi? = null,
    onVideoCorrect: (com.example.kpkn.screens.workout.SetVideoAnalysisState.Mismatch) -> Unit = {},
    onVideoMarkFailure: () -> Unit = {},
    onOpenAnalysis: (String) -> Unit = {},
    onRetryAnalysis: ((String) -> Unit)? = null,
    videoThumbBadges: Map<String, com.example.kpkn.screens.workout.design.VideoThumbBadge> = emptyMap(),
    techniqueVideoSettings: com.example.kpkn.data.models.TechniqueVideoSettings = com.example.kpkn.data.models.TechniqueVideoSettings(),
    /** CAL3 may render a result inside the existing frame, without owning the recorder. */
    modeResultContent: (@Composable (LiveSetCardMode) -> Unit)? = null,
    amrapResultPanel: (@Composable (() -> Unit) -> Unit)? = null,
    clockNowMillis: () -> Long = { android.os.SystemClock.elapsedRealtime() },
    equipmentInventory: com.example.kpkn.data.models.EquipmentInventory? = null,
    customLoadStepKg: Double? = null,
    onCustomLoadStepChange: ((Double?) -> Unit)? = null,
    /**
     * «Registrar ROM» de «Detalle del registro»: además de esta serie, lo fija en el ejercicio de la sesión (`Exercise.trackRom`). El
     * segundo valor es «Guardar también en el programa» (sin él, vale solo para esta sesión).
     */
    onTrackRomChange: ((Boolean, Boolean) -> Unit)? = null,
    onPlannedRomChange: ((PlannedRomTarget, Boolean) -> Unit)? = null,
    availableSubTags: List<com.example.kpkn.data.models.WorkoutSubTag> = emptyList(),
    activeSubTagIds: List<String> = emptyList(),
    onToggleSubTag: ((String) -> Unit)? = null,
    defaultLoadStepKg: Double = com.example.kpkn.domain.calculations.LoadRounding.DEFAULT_INCREMENT_KG,
    preferredInputDockMode: com.example.kpkn.domain.workout.LiveInputDockMode =
        com.example.kpkn.domain.workout.LiveInputDockMode.LENS,
    onPreferredInputDockModeChange: (com.example.kpkn.domain.workout.LiveInputDockMode) -> Unit = {},
    preferredIntensityMetric: com.example.kpkn.data.models.IntensityMetric = com.example.kpkn.data.models.IntensityMetric.RPE,
    exerciseEffortOverride: IntensityMode? = null,
    onEffortMetricOverrideChange: ((IntensityMode) -> Unit)? = null,
    unilateralImbalance: com.example.kpkn.domain.workout.UnilateralImbalanceReport? = null,
    onImbalanceSymbolClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val liveBootCount = liveClockBootCount(context)
    var editingAmrapResult by remember(exercise.id, setIndex, activeSide, sessionCompletedSet) { mutableStateOf(false) }
    val showAmrapResult = amrapResultPanel != null && !editingAmrapResult &&
        sessionCompletedSet?.techniqueStatus != com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN
    val myoParams = currentSet.plannedIntensityTechniques.firstOrNull { it.type == TechniqueType.REST_PAUSE }?.params.orEmpty()
    val activeRestReps = if(currentSet.isMyoReps()) (myoParams["reps"]?.toIntOrNull() ?: 4).coerceIn(3,5) else RestPausePlanDefaults.Reps
    val activeRestPauseSeconds = if(currentSet.isMyoReps()) (myoParams["pauseSeconds"]?.toIntOrNull() ?: 15).coerceIn(10,30) else RestPausePlanDefaults.PauseSeconds
    val recordActionInstanceOwner = remember { Any() }
    val isNarrowScreen = LocalLivePagerShouldReflow.current
    val liveApreBlock = remember(exercise.id, exercise.apreBlock, exercise.sets) { resolveLiveApreBlock(exercise) }
    val invalidApreMarker = exercise.apreBlock != null && liveApreBlock == null
    val resolvedLoadStepKg = quickLoadIncrementFor(
        exercise = exercise,
        currentSet = currentSet,
        inventory = equipmentInventory,
        customLoadStepKg = customLoadStepKg,
        defaultLoadStepKg = defaultLoadStepKg,
    )
    val apreSetNumber = liveApreBlock?.setIds?.indexOf(currentSet.id)?.takeIf { it >= 0 }?.plus(1)
    val resolvedWeightSuggestion = weightSuggestion.takeUnless { exercise.trainingMode == TrainingMode.SOLO_RPE }
    val suggestedWeightText: String? = resolvedWeightSuggestion?.suggestedWeight
        ?.takeIf { it.isFinite() && it > 0.0 }
        ?.toLiveNumberString()
    val completedWeightText = sessionCompletedSet
        ?.let { it.originalLoad ?: it.weight }
        ?.takeIf { it > 0.0 }
        ?.toLiveNumberString()
    // Confirmed assignments reach the recorder independently of their display label.
    val calibrationWeight = resolvedWeightSuggestion?.takeIf { it.isCalibrationAssignment }?.suggestedWeight
    val defaultWeight: String = when {
        completedWeightText != null -> completedWeightText
        calibrationWeight != null -> calibrationWeight.toLiveNumberString()
        exercise.trainingMode == TrainingMode.SOLO_RPE -> ""
        suggestedWeightText != null -> suggestedWeightText
        !canInheritAuthoredLoad -> ""
        currentSet.targetPercentageRM != null -> {
            val baseText = liveRmValues(
                exercise = exercise,
                set = currentSet,
                percent = currentSet.targetPercentageRM,
                oneRm = liveRmReference(exercise, ghostSet),
                roundStepKg = resolvedLoadStepKg,
            ).weight?.toLiveNumberString()
                ?: currentSet.weight?.takeIf { it > 0 }?.let {
                    com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, resolvedLoadStepKg).toLiveNumberString()
                }
            baseText.orEmpty()
        }
        else -> {
            val baseText = ghostSet?.weight?.takeIf { it > 0 }?.let {
                com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, resolvedLoadStepKg).toLiveNumberString()
            }
                ?: currentSet.weight?.takeIf { it > 0 }?.let {
                    com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, resolvedLoadStepKg).toLiveNumberString()
                }
                ?: thisSessionPreviousWorkingWeight?.takeIf { it > 0.0 }?.let {
                    com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, resolvedLoadStepKg).toLiveNumberString()
                }
            baseText.orEmpty()
        }
    }
    val resolvedPlannedUnitMode = liveSetUnitMode(exercise, currentSet)
    val liveMode = liveSetCardMode(exercise, currentSet, resolvedPlannedUnitMode)
    // Refinamiento 02: la tarjeta del prototipo es la misma para todos los modos (carga, cantidad, esfuerzo, detalle y acciones).
    val legacyModeLayout = true
    val plannedRepRange = activeRepRange(currentSet, activeSide)
    val plannedAmrap = currentSet.purpose.isAmrap
    // AMRAP is not a failure report by default.  A failure is recorded only
    // after the athlete explicitly chooses "Llegar al fallo" in the sheet;
    // otherwise the result remains AMRAP with an optional RIR reserve.
    val defaultAmrapReachFailure = sessionCompletedSet?.let {
        it.actualIntensityMode == IntensityMode.FAILURE || it.isFailure
    } ?: false
    val defaultValue = when (resolvedPlannedUnitMode) {
        UnitModeV2.TIME -> sessionCompletedSet?.let { completedLiveQuantity(it, resolvedPlannedUnitMode) }?.toLiveNumberString()
        UnitModeV2.DISTANCE,
        UnitModeV2.CUSTOM,
        -> sessionCompletedSet?.let { completedLiveQuantity(it, resolvedPlannedUnitMode) }?.takeIf { it > 0 }?.toLiveNumberString()
        UnitModeV2.REPS -> sessionCompletedSet?.let { completed ->
            completed.reps.takeIf { it > 0 || (it == 0 && (completed.partialReps ?: 0) > 0) }?.toString()
        }
    }.orEmpty()
    val plannedValueGhost = when (resolvedPlannedUnitMode) {
        UnitModeV2.TIME -> (currentSet.targetDuration ?: currentSet.plannedTargetV2?.toInt() ?: ghostSet?.timeSeconds)?.toString()
        UnitModeV2.DISTANCE,
        UnitModeV2.CUSTOM,
        -> currentSet.plannedTargetV2?.toLiveNumberString() ?: plannedRepRange?.max?.toString() ?: ghostSet?.reps?.toString()
        UnitModeV2.REPS -> (
            if (plannedAmrap) currentSet.amrapMinimumReps else plannedRepRange?.max
                ?: currentSet.plannedTargetV2?.toInt()
                ?: ghostSet?.reps
        )?.toString()
    }.orEmpty()
    val isTimeMode = resolvedPlannedUnitMode == UnitModeV2.TIME
    val initialValueGhost = when {
        liveMode == LiveSetCardMode.SOLO_RPE -> sequenceOf(plannedRepRange?.max, currentSet.plannedTargetV2?.toInt(), ghostSet?.reps)
            .firstOrNull { it != null && it > 0 }?.toString() ?: "8"
        resolvedPlannedUnitMode != UnitModeV2.REPS -> "0"
        else -> plannedValueGhost
    }
    val basePlannedTarget = when (resolvedPlannedUnitMode) {
        UnitModeV2.TIME -> currentSet.targetDuration ?: currentSet.plannedTargetV2?.toInt()
        UnitModeV2.DISTANCE,
        UnitModeV2.CUSTOM,
        -> currentSet.plannedTargetV2?.toInt() ?: plannedRepRange?.max
        UnitModeV2.REPS -> if (plannedAmrap) currentSet.amrapMinimumReps else plannedRepRange?.max ?: currentSet.plannedTargetV2?.toInt()
    }
    // Null means the author left the effort target unapplied.  The effort slider
    // still shows on every strength set (LV8): there the scale simply has no plan
    // mark and the athlete must still pick a value before the set is recorded.
    // IntensityMode.LOAD under TrainingMode.RM is a legacy marker, not effort reporting.
    val isRmLoadPrescription = exercise.trainingMode == TrainingMode.RM ||
        (currentSet.intensityMode == IntensityMode.LOAD && currentSet.targetPercentageRM != null)
    fun effortIntensityMode(mode: IntensityMode?): IntensityMode? =
        if (mode == IntensityMode.LOAD && isRmLoadPrescription) null else mode
    val plannedIntensityMode: IntensityMode? = when {
        plannedAmrap -> IntensityMode.AMRAP
        liveMode == LiveSetCardMode.SOLO_RPE -> IntensityMode.RPE
        effortIntensityMode(currentSet.intensityMode) != null -> effortIntensityMode(currentSet.intensityMode)
        currentSet.targetRIR != null -> IntensityMode.RIR
        currentSet.targetRPE != null -> IntensityMode.RPE
        currentSet.isFailure -> IntensityMode.FAILURE
        currentSet.targetPercentageRM != null -> IntensityMode.SOLO_RM
        effortIntensityMode(currentSet.leftTarget?.intensityMode) != null -> effortIntensityMode(currentSet.leftTarget?.intensityMode)
        effortIntensityMode(currentSet.rightTarget?.intensityMode) != null -> effortIntensityMode(currentSet.rightTarget?.intensityMode)
        currentSet.leftTarget?.targetRIR != null || currentSet.rightTarget?.targetRIR != null -> IntensityMode.RIR
        currentSet.leftTarget?.targetRPE != null || currentSet.rightTarget?.targetRPE != null -> IntensityMode.RPE
        else -> null
    }

    val supportsIndependentSides = exercise.isEffectivelyUnilateral()
    val lockedSide = activeSide?.takeIf { supportsIndependentSides && sideLocked }
    // Un parche persistido puede conservar el id. Su snapshot nuevo prevalece sobre el borrador anterior;
    // con el mismo snapshot las recomposiciones no reinicializan lo que la persona está editando.
    val draftBaseline = remember(exercise.id, setIndex, lockedSide, activeTag) { sessionCompletedSet }
    val restoredDraft = initialDraft.takeIf { sessionCompletedSet == draftBaseline }
    val initialSelectedSide = restoredDraft?.selectedSide ?: lockedSide ?: "left"
    val draftWeightText = restoredDraft?.takeIf {
        it.isDirty && (it.weightManuallyFixed == true || calibrationWeight == null) && it.weightText != null
    }?.weightText
    val draftValueText = restoredDraft?.takeIf { it.isDirty && it.valueText != null }?.valueText
    val volumeReplacedTechnique = currentSet.techniqueScope() == SetTechniqueScope.VOLUME_REPLACED
    val initialTechniqueWeight = if (volumeReplacedTechnique) {
        (currentSet.weight?.takeIf { it > 0 } ?: suggestedWeightText?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 })?.toLiveNumberString()
    } else null
    // Marked chains already store one three-rep follow-up per set.  An inline
    // editor plan still needs the original main-set target; its three-rep
    // follow-ups are filled only after the main phase is recorded.
    val initialTechniqueValue = if (
        volumeReplacedTechnique &&
        resolvedPlannedUnitMode == UnitModeV2.REPS &&
        !currentSet.isInlineEditorScheduledTechnique()
    ) "3" else null

    val preferredEffortFallback = com.example.kpkn.screens.workout.resolvePreferredEffortMode(
        set = currentSet,
        exerciseOverride = exerciseEffortOverride,
        settingsMetric = preferredIntensityMetric,
    )
    var weightText by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(draftWeightText ?: completedWeightText ?: initialTechniqueWeight ?: "")
    }
    var lastAutoFilledWeight by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) { mutableStateOf(defaultWeight) }
    var hasManualWeightOverride by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(restoredDraft?.weightManuallyFixed ?: (draftWeightText != null || completedWeightText != null))
    }
    var valueText by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(draftValueText ?: initialTechniqueValue ?: defaultValue.ifBlank { initialValueGhost })
    }
    val targetLeftWeight = currentSet.leftTarget?.weight?.toLiveNumberString().orEmpty()
    val targetRightWeight = currentSet.rightTarget?.weight?.toLiveNumberString().orEmpty()
    val initialLeftWeight = if (initialSelectedSide == "left") (draftWeightText ?: completedWeightText ?: initialTechniqueWeight).orEmpty() else ""
    val initialRightWeight = if (initialSelectedSide == "right") (draftWeightText ?: completedWeightText ?: initialTechniqueWeight).orEmpty() else ""
    fun sideTargetValueText(target: UnilateralTarget?): String = when {
        target == null -> plannedValueGhost
        isTimeMode -> target.targetDuration?.toString() ?: plannedValueGhost
        currentSet.unitModeV2 == UnitModeV2.DISTANCE || currentSet.unitModeV2 == UnitModeV2.CUSTOM ->
            target.targetValue?.toLiveNumberString() ?: target.targetReps?.toString() ?: plannedValueGhost
        else -> target.targetRepsRange?.max?.toString() ?: target.targetReps?.toString() ?: plannedValueGhost
    }
    val initialLeftValue = ""
    val initialRightValue = ""
    val leftValueGhost = sideTargetValueText(currentSet.leftTarget)
    val rightValueGhost = sideTargetValueText(currentSet.rightTarget)
    var leftWeightText by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) { mutableStateOf(initialLeftWeight) }
    var rightWeightText by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) { mutableStateOf(initialRightWeight) }
    var leftValueText by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(
            if (initialSelectedSide == "left") {
                (draftValueText ?: initialTechniqueValue ?: defaultValue).ifBlank { if (initialValueGhost == "0") "0" else leftValueGhost }
            } else {
                initialTechniqueValue ?: if (initialValueGhost == "0") "0" else leftValueGhost
            },
        )
    }
    var rightValueText by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(
            if (initialSelectedSide == "right") {
                (draftValueText ?: initialTechniqueValue ?: defaultValue).ifBlank { if (initialValueGhost == "0") "0" else rightValueGhost }
            } else {
                initialTechniqueValue ?: if (initialValueGhost == "0") "0" else rightValueGhost
            },
        )
    }
    val planSignature = remember(
        currentSet.id,
        currentSet.targetReps,
        currentSet.targetRepsRange,
        currentSet.targetDuration,
        currentSet.plannedTargetV2,
        currentSet.amrapMinimumReps,
        currentSet.weight,
        currentSet.leftTarget,
        currentSet.rightTarget,
        currentSet.intensityMode,
        currentSet.targetRIR,
        currentSet.targetRPE,
        currentSet.isFailure,
    ) {
        listOf(
            currentSet.id,
            currentSet.targetReps,
            currentSet.targetRepsRange,
            currentSet.targetDuration,
            currentSet.plannedTargetV2,
            currentSet.amrapMinimumReps,
            currentSet.weight,
            currentSet.leftTarget,
            currentSet.rightTarget,
            currentSet.intensityMode,
            currentSet.targetRIR,
            currentSet.targetRPE,
            currentSet.isFailure,
        )
    }
    var seenPlanValue by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(initialTechniqueValue ?: defaultValue.ifBlank { initialValueGhost })
    }
    var seenPlanLeftValue by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(initialTechniqueValue ?: if (initialValueGhost == "0") "0" else leftValueGhost)
    }
    var seenPlanRightValue by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(initialTechniqueValue ?: if (initialValueGhost == "0") "0" else rightValueGhost)
    }
    LaunchedEffect(planSignature) {
        if (sessionCompletedSet != null) return@LaunchedEffect
        val newMainValue = initialTechniqueValue ?: defaultValue.ifBlank { initialValueGhost }
        if (newMainValue != seenPlanValue && (valueText == seenPlanValue || valueText.isBlank())) {
            valueText = newMainValue
        }
        seenPlanValue = newMainValue
        val newLeftValue = initialTechniqueValue ?: if (initialValueGhost == "0") "0" else leftValueGhost
        if (newLeftValue != seenPlanLeftValue && (leftValueText == seenPlanLeftValue || leftValueText.isBlank())) {
            leftValueText = newLeftValue
        }
        seenPlanLeftValue = newLeftValue
        val newRightValue = initialTechniqueValue ?: if (initialValueGhost == "0") "0" else rightValueGhost
        if (newRightValue != seenPlanRightValue && (rightValueText == seenPlanRightValue || rightValueText.isBlank())) {
            rightValueText = newRightValue
        }
        seenPlanRightValue = newRightValue
    }
    val activeSideTarget = when (lockedSide) {
        "left" -> currentSet.leftTarget
        "right" -> currentSet.rightTarget
        else -> null
    }
    val plannedTarget = if (isTimeMode) {
        activeSideTarget?.targetDuration ?: basePlannedTarget
    } else {
        basePlannedTarget
    }
    val plannedIntensityGhost = (
        activeSideTarget?.targetRPE?.toLiveNumberString()
            ?: activeSideTarget?.targetRIR?.toString()
            ?: currentSet.targetRPE?.toLiveNumberString()
            ?: currentSet.targetRIR?.toString()
    ).orEmpty()
    var intensityText by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(
            restoredDraft?.intensityText
                ?: sessionCompletedSet?.actualIntensityValue?.toLiveNumberString()
                ?: sessionCompletedSet?.rpe?.toLiveNumberString()
                ?: ""
        )
    }
    // H-VERIF (LV8): el esfuerzo es obligatorio y nunca llega preseleccionado. Una intensidad solo cuenta como «reserva cumplida» para
    // proponer una subida si la persona la marcó: un borrador con un valor o con el fallo, o una serie ya registrada, ya están reportados.
    var intensityTouched by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(
            sessionCompletedSet?.let { it.recordedPayloadV3?.intensityAdjusted ?: true }
                ?: (restoredDraft?.let { !it.intensityText.isNullOrBlank() || it.reachedFailure == true } == true)
        )
    }
    var bodyWeightText by remember(exercise.id) { mutableStateOf(initialBodyWeight?.toLiveNumberString().orEmpty()) }
    var showBodyWeightPrompt by remember(exercise.id) { mutableStateOf(false) }
    // Pulido v1 (15) · ROM de punta a punta. El plan decide el valor de partida: si el ejercicio registra ROM (`Exercise.trackRom`, el
    // interruptor del editor) cada serie nace con el slider al 100 %; si no, nace sin ROM (un 100 oculto se enviaría como una medición falsa).
    // La hoja «Detalle del registro» y el slider de la tarjeta son el MISMO estado (`romValue`): activar «Registrar ROM» en la hoja lo
    // enciende para esta serie (y, vía `onTrackRomChange`, para el resto de series del ejercicio en la sesión); apagarlo deja la serie sin ROM.
    // Un valor ya guardado en una serie registrada o en el borrador se conserva: editar nunca borra un dato registrado.
    val tracksRom = exercise.trackRom
    val effectivePlannedRom = currentSet.plannedRom ?: exercise.plannedRom
    val defaultRomTarget = effectivePlannedRom ?: com.example.kpkn.domain.workout.RomTargetCatalog.defaultForMode(RomScaleMode.PERCENT)
    val defaultPlannedRomPercent = effectivePlannedRom?.let {
        com.example.kpkn.domain.workout.RomTargetCatalog.toApproxPercent(it).coerceIn(LiveRom.MIN, LiveRom.MAX)
    } ?: DEFAULT_ROM_PERCENT
    val pristineRomValue: Int? = sessionCompletedSet?.rom ?: (if (tracksRom) defaultPlannedRomPercent else null)
    // `tracksRom` no entra en las claves: al activarlo desde la hoja el plan cambia a mitad de la serie y no debe reiniciar lo que se está editando.
    var romValue by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf<Int?>(
            restoredDraft?.rom ?: sessionCompletedSet?.rom ?: (if (tracksRom) defaultPlannedRomPercent else null),
        )
    }
    val pristineRecordedRomTarget = sessionCompletedSet?.recordedRomTarget ?: (if (tracksRom) defaultRomTarget else null)
    var recordedRomTarget by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(
            restoredDraft?.recordedRomTarget ?: sessionCompletedSet?.recordedRomTarget ?: (if (tracksRom) defaultRomTarget else null),
        )
    }
    // Si el interruptor del editor (o la hoja de otra serie) cambia `trackRom` con la tarjeta a la vista, esta serie lo sigue: se enciende al
    // 100 % o se apaga, salvo que ya lleve un ROM registrado (editar nunca borra un dato guardado).
    var seenTracksRom by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) { mutableStateOf(tracksRom) }
    LaunchedEffect(tracksRom) {
        if (tracksRom != seenTracksRom) {
            seenTracksRom = tracksRom
            romValue = if (tracksRom) romValue ?: defaultPlannedRomPercent else if (sessionCompletedSet?.rom != null) romValue else null
            recordedRomTarget = if (tracksRom) recordedRomTarget ?: defaultRomTarget else if (sessionCompletedSet?.recordedRomTarget != null) recordedRomTarget else null
        }
    }
    // «Guardar también en el programa» de la hoja: por defecto, el ROM vale solo para esta sesión.
    var saveRomToProgram by remember(exercise.id) { mutableStateOf(false) }
    fun updateRomSliderValue(nextRaw: Int, typed: Boolean = false) {
        val next = if (typed) LiveRom.fromTyped(nextRaw) else nextRaw.coerceIn(LiveRom.MIN, LiveRom.MAX)
        romValue = next
        val activeMode = (recordedRomTarget ?: defaultRomTarget).mode
        if (activeMode == RomScaleMode.PERCENT) {
            recordedRomTarget = PlannedRomTarget(mode = RomScaleMode.PERCENT, numericValue = next)
        }
    }
    fun updateRecordedRomTarget(nextTarget: PlannedRomTarget) {
        val previousMode = (recordedRomTarget ?: effectivePlannedRom)?.mode ?: RomScaleMode.PERCENT
        recordedRomTarget = nextTarget
        romValue = com.example.kpkn.domain.workout.RomTargetCatalog.toApproxPercent(nextTarget)
            .coerceIn(LiveRom.MIN, LiveRom.MAX)
        if (nextTarget.mode != previousMode) {
            onPlannedRomChange?.invoke(nextTarget, saveRomToProgram)
        }
    }
    var selectedSide by remember(exercise.id, setIndex, lockedSide, activeTag) { mutableStateOf(initialSelectedSide) }
    val sideKey = if (supportsIndependentSides) lockedSide ?: selectedSide else "B"
    var quantityError by remember(exercise.id, setIndex, sideKey) { mutableStateOf<String?>(null) }
    val pristineRmReference = liveRmReference(exercise, ghostSet)
    val prescribedRmPercent = currentSet.targetPercentageRM ?: estimatePercent1RM(currentSet.plannedRepAnchor() ?: 1)
    val pristineRmLoadReference = liveRmValues(exercise, currentSet, prescribedRmPercent, pristineRmReference, roundStepKg = resolvedLoadStepKg).loadReference
    val pristineRmPercent = completedWeightText?.replace(',', '.')?.toDoubleOrNull()?.let { weight ->
        pristineRmLoadReference?.let { weight / it * 100 }
    } ?: prescribedRmPercent
    var rmReference by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) { mutableStateOf(restoredDraft?.rmReference1RM ?: pristineRmReference) }
    var rmPercent by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        val reference = liveRmValues(exercise, currentSet, pristineRmPercent, rmReference, roundStepKg = resolvedLoadStepKg).loadReference
        val restoredWeight = draftWeightText?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
        mutableDoubleStateOf(restoredDraft?.rmPercent ?: if (restoredWeight != null && reference != null) restoredWeight / reference * 100 else pristineRmPercent)
    }
    val activeRmWeightText = if (!supportsIndependentSides) weightText else if (selectedSide == "left") leftWeightText else rightWeightText
    val rmValues = liveRmValues(exercise, currentSet, rmPercent, rmReference, activeRmWeightText.replace(',', '.').toDoubleOrNull(), roundStepKg = resolvedLoadStepKg)
    val clearTechniqueStateOnSideChangeRef = remember { arrayOf<(() -> Unit)?>(null) }

    fun valueTextForSide(side: String): String = if (side == "left") leftValueText else rightValueText
    fun weightTextForSide(side: String): String = if (side == "left") leftWeightText else rightWeightText
    fun updateActiveValueText(newValue: String) {
        quantityError = null
        valueText = newValue
        if (supportsIndependentSides) {
            if (selectedSide == "left") {
                leftValueText = newValue
            } else {
                rightValueText = newValue
            }
        }
    }
    fun updateActiveWeightText(newWeight: String, markManual: Boolean = true) {
        quantityError = null
        if (markManual) hasManualWeightOverride = true
        weightText = newWeight
        if (supportsIndependentSides) {
            if (selectedSide == "left") {
                leftWeightText = newWeight
            } else {
                rightWeightText = newWeight
            }
        }
    }
    fun selectSide(side: String) {
        if (selectedSide == side) return
        selectedSide = side
        if (supportsIndependentSides) {
            valueText = valueTextForSide(side)
            weightText = weightTextForSide(side)
        }
        // Limpieza explícita tras cambiar de lado para evitar contaminación L→R (fix #1 ALTO)
        // Nota: los estados técnicos están keyeados por sideKey (Triple) por lo que R nace limpio;
        // esta invocación refuerza limpieza por si quedara retención.
        clearTechniqueStateOnSideChangeRef[0]?.invoke()
    }
    LaunchedEffect(lockedSide) {
        lockedSide?.let { selectSide(it) }
    }

    val persistedLoadMode = resolvePersistedLoadModeForSet(
        exerciseId = exercise.id,
        setIdx = setIndex,
        tagId = activeTag,
        persistedLoadModeBySet = persistedLoadModeBySet,
        persistedLoadModeByExercise = persistedLoadModeByExercise,
    )
    var loadMode by remember(exercise.id, setIndex, persistedLoadMode, currentSet.loadModeV2) {
        mutableStateOf(
            resolveEffectiveLoadMode(
                draftLoadMode = restoredDraft?.loadMode,
                persistedLoadMode = persistedLoadMode,
                plannedLoadMode = currentSet.loadModeV2,
                defaultCatalogMode = inferDefaultLoadModeFromCatalog(exercise),
            ),
        )
    }
    val manualMarkerForSide = currentSet.manualLoadRequiredSides.any { requiredSide ->
        requiredSide == "bilateral" || requiredSide == selectedSide
    }
    val sidePlanWeight = if (supportsIndependentSides) {
        val target = if (selectedSide == "left") currentSet.leftTarget else currentSet.rightTarget
        target?.weight ?: if (target == null) currentSet.weight else null
    } else {
        currentSet.weight
    }
    val manualLoadRequiredNow = liveMode == LiveSetCardMode.SOLO_RPE || manualMarkerForSide ||
        (exercise.nativeProgressionManaged && sidePlanWeight == null && loadMode != LoadModeV2.BODYWEIGHT)
    val suggestionCompatibleForGhost = resolvedWeightSuggestion?.let { suggestion ->
        if (isBodyweightLoadSpectrum(loadMode)) suggestion.suggestedLoadMode == null || isBodyweightLoadSpectrum(suggestion.suggestedLoadMode)
        else suggestion.suggestedLoadMode == null || suggestion.suggestedLoadMode == LoadModeV2.LOAD
    } ?: false
    val suggestedGhostWeight = resolvedWeightSuggestion?.takeIf { suggestionCompatibleForGhost }?.suggestedWeight?.takeIf { it > 0.0 }
    val plannedWeightGhost = if (manualLoadRequiredNow) {
        null
    } else if (calibrationWeight != null) {
        calibrationWeight.toLiveNumberString()
    } else if (suggestedGhostWeight != null) {
        suggestedGhostWeight.toLiveNumberString()
    } else if (!canInheritAuthoredLoad) {
        null
    } else if (liveMode == LiveSetCardMode.RM) {
        rmValues.weight?.toLiveNumberString()
            ?: sidePlanWeight?.takeIf { it > 0 }?.let {
                com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, resolvedLoadStepKg).toLiveNumberString()
            }
            ?: thisSessionPreviousWorkingWeight?.takeIf { it > 0.0 }?.let {
                com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, resolvedLoadStepKg).toLiveNumberString()
            }
    } else {
        sidePlanWeight?.takeIf { it > 0.0 }?.let {
            com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, resolvedLoadStepKg).toLiveNumberString()
        }
            ?: ghostSet?.weight?.takeIf { it > 0.0 }?.let {
                com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, resolvedLoadStepKg).toLiveNumberString()
            }
            ?: thisSessionPreviousWorkingWeight?.takeIf { it > 0.0 }?.let {
                com.example.kpkn.domain.calculations.LoadRounding.roundToStep(it, resolvedLoadStepKg).toLiveNumberString()
            }
    }
    LaunchedEffect(loadMode) {
        if (loadMode != LoadModeV2.ASSISTED) showBodyWeightPrompt = false
    }
    LaunchedEffect(calibrationWeight, sessionCompletedSet, hasManualWeightOverride) {
        if (calibrationWeight != null && sessionCompletedSet == null && !hasManualWeightOverride) {
            updateActiveWeightText(calibrationWeight.toLiveNumberString(), markManual = false)
        }
    }
    // LV8: el fallo del plan es solo una marca sobre la pista del esfuerzo. La serie empieza sin marcar y el fallo se elige como cualquier
    // otro valor; una intensidad que la persona no eligió nunca se registra.
    var reachedFailure by remember(exercise.id, setIndex, sessionCompletedSet) {
        mutableStateOf(restoredDraft?.reachedFailure ?: (sessionCompletedSet?.isFailure == true))
    }
    LaunchedEffect(
        currentSet.isDropSet,
        currentSet.isRestPause,
        currentSet.weight,
        currentSet.targetReps,
        currentSet.isFailure,
        currentSet.techniqueScope(),
        hasManualWeightOverride,
        sessionCompletedSet,
        volumeReplacedTechnique,
    ) {
        if (sessionCompletedSet != null) return@LaunchedEffect
        if (!volumeReplacedTechnique) return@LaunchedEffect
        // A scheduled technique is a volume policy, not an implicit failure
        // report.  The effort stays unmarked until the athlete picks it (LV8):
        // not even a set planned as FAILURE starts in FALLO.
        if (resolvedPlannedUnitMode == UnitModeV2.REPS && !currentSet.isInlineEditorScheduledTechnique()) {
            updateActiveValueText(
                (currentSet.targetReps
                    ?: currentSet.plannedTargetV2?.toInt()
                    ?: com.example.kpkn.domain.workout.ScheduledTechniqueDefaults.FOLLOW_UP_REPS
                ).toString()
            )
        }
        val techniqueWeight = (
            currentSet.weight?.takeIf { it > 0.0 }
                ?: suggestedWeightText?.toDoubleOrNull()?.takeIf { it > 0.0 }
        )?.toLiveNumberString()
        if (techniqueWeight != null && !hasManualWeightOverride) {
            updateActiveWeightText(techniqueWeight, markManual = false)
        }
    }
    var isFailedSet by remember(exercise.id, setIndex, sideKey, sessionCompletedSet) {
        mutableStateOf(sessionCompletedSet?.isFailedSet == true)
    }
    var failedSetReason by remember(exercise.id, setIndex, sideKey, sessionCompletedSet) {
        mutableStateOf(
            sessionCompletedSet?.failureReason?.takeIf { it != "execution_error" && it != "Serie marcada como fallida" } ?: ""
        )
    }
    val initialAmrapActive = resolveAmrapActive(currentSet, requestedOverride = false,
        explicitOverride = restoredDraft?.amrapOverride, recordedSet = sessionCompletedSet)
    val initialAmrapMinimumReps = resolveAmrapMinimumReps(currentSet, restoredDraft, sessionCompletedSet)
    var isAmrap by remember(exercise.id, setIndex, sideKey, restoredDraft?.amrapOverride, sessionCompletedSet?.purpose) {
        mutableStateOf(initialAmrapActive)
    }
    var showAmrapSheet by remember(exercise.id, setIndex, sideKey) { mutableStateOf(false) }
    var amrapReachFailure by remember(
        exercise.id,
        setIndex,
        sideKey,
        sessionCompletedSet,
        restoredDraft?.amrapReachFailure,
    ) {
        mutableStateOf(restoredDraft?.amrapReachFailure ?: defaultAmrapReachFailure)
    }
    var amrapReserveReps by remember(exercise.id, setIndex, sideKey, restoredDraft?.amrapReserveReps) {
        mutableStateOf(restoredDraft?.amrapReserveReps)
    }
    var amrapMinimumReps by remember(exercise.id, setIndex, sideKey, initialAmrapMinimumReps) {
        mutableStateOf(initialAmrapMinimumReps)
    }
    var dropSetEnabled by remember(exercise.id, setIndex, sideKey) { mutableStateOf(false) }
    var restPauseEnabled by remember(exercise.id, setIndex, sideKey) { mutableStateOf(false) }
    val restoredPartialReps = if (!supportsIndependentSides || selectedSide == initialSelectedSide) {
        (restoredDraft?.partialReps ?: sessionCompletedSet?.partialReps ?: 0).coerceAtLeast(0)
    } else 0
    var showPartialsMode by remember(exercise.id, setIndex, sideKey, sessionCompletedSet) { mutableStateOf(restoredPartialReps > 0) }
    var showFeedbackExtrasPopup by remember(exercise.id, setIndex, sideKey) { mutableStateOf(false) }
    var assistedRepsValue by remember(exercise.id, setIndex, sessionCompletedSet) {
        mutableIntStateOf(restoredDraft?.assistedReps ?: sessionCompletedSet?.assistedReps ?: 0)
    }
    var adjustmentsTab by remember(exercise.id, setIndex, sideKey) { mutableIntStateOf(-1) }
    var cardFace by remember(exercise.id, setIndex, sideKey) { mutableStateOf(SetCardFace.Front) }
    LaunchedEffect(openMediaFace) {
        if (openMediaFace) {
            cardFace = SetCardFace.ExerciseMedia
            onMediaFaceConsumed()
        }
    }
    LaunchedEffect(panelRequest) {
        when (panelRequest) {
            "advanced" -> cardFace = SetCardFace.Technique
            "details" -> showFeedbackExtrasPopup = true
        }
        if (panelRequest != null) onPanelRequestConsumed()
    }
    var setNoteText by remember(exercise.id, setIndex, sideKey, activeTag, sessionCompletedSet) {
        mutableStateOf(restoredDraft?.notes ?: sessionCompletedSet?.notes.orEmpty())
    }
    var loadModeMenuExpanded by remember(exercise.id, setIndex, sideKey) { mutableStateOf(false) }
    var dropSets by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(listOf(DropSetEntry(weight = 0.0, reps = 0)))
    }
    var restPauseSets by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(listOf(RestPauseData(restTime = activeRestPauseSeconds, reps = 0, style = if(currentSet.isMyoReps()) "myo" else null)))
    }
    var partialSets by remember(exercise.id, setIndex, sideKey, sessionCompletedSet) {
        mutableStateOf(listOf(restoredPartialReps))
    }
    val savedTechniqueProgress = restoredDraft?.techniqueProgress
    var guidedPhase by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(savedTechniqueProgress?.toGuidedPhaseOrNull())
    }
    var guidedMainCapture by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(savedTechniqueProgress?.mainCapture.toGuidedMainCaptureOrNull())
    }
    var guidedDropDrafts by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf<List<DropSetEntry>>(
            if (savedTechniqueProgress?.kind == WorkoutTechniqueDraftKind.GUIDED_DROP) {
                savedTechniqueProgress.dropRows.orEmpty().map { DropSetEntry(it.weight, it.reps) }
            } else emptyList(),
        )
    }
    var guidedRestPauseDrafts by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf<List<RestPauseData>>(
            if (savedTechniqueProgress?.kind == WorkoutTechniqueDraftKind.GUIDED_REST_PAUSE) {
                savedTechniqueProgress.restPauseRows.orEmpty()
            } else emptyList(),
        )
    }
    var guidedAwaitingCommit by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(
            savedTechniqueProgress?.awaitingCommit == true &&
                savedTechniqueProgress.kind in setOf(
                    WorkoutTechniqueDraftKind.GUIDED_DROP,
                    WorkoutTechniqueDraftKind.GUIDED_REST_PAUSE,
                ),
        )
    }
    var guidedCommitDropOverride by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(savedTechniqueProgress?.commitDropRows?.map { DropSetEntry(it.weight, it.reps) })
    }
    var guidedCommitRestPauseOverride by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(savedTechniqueProgress?.commitRestPauseRows)
    }
    var guidedDropWeightText by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(savedTechniqueProgress?.dropWeightText.orEmpty())
    }
    var guidedDropRepsText by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(savedTechniqueProgress?.dropRepsText ?: RestPausePlanDefaults.Reps.toString())
    }
    var guidedRestPauseRepsText by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(savedTechniqueProgress?.restPauseRepsText ?: activeRestReps.toString())
    }
    // Scheduled editor techniques run in the same card controls.  We keep the
    // phase cursor and captured rows locally until the final phase so the
    // pager never creates phantom sets or mounts the manual guided panel.
    var scheduledPhaseIndex by remember(exercise.id, setIndex, sideKey) {
        mutableIntStateOf(
            savedTechniqueProgress
                ?.takeIf { it.kind == WorkoutTechniqueDraftKind.SCHEDULED_DROP || it.kind == WorkoutTechniqueDraftKind.SCHEDULED_REST_PAUSE }
                ?.phaseIndex ?: 0,
        )
    }
    var scheduledAwaitingCommit by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(savedTechniqueProgress?.awaitingCommit == true)
    }
    var scheduledMainCapture by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(
            savedTechniqueProgress
                ?.takeIf { it.kind == WorkoutTechniqueDraftKind.SCHEDULED_DROP || it.kind == WorkoutTechniqueDraftKind.SCHEDULED_REST_PAUSE }
                ?.mainCapture.toGuidedMainCaptureOrNull(),
        )
    }
    var scheduledDropDrafts by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf<List<DropSetEntry>>(
            if (savedTechniqueProgress?.kind == WorkoutTechniqueDraftKind.SCHEDULED_DROP) {
                savedTechniqueProgress.dropRows.orEmpty().map { DropSetEntry(it.weight, it.reps) }
            } else emptyList(),
        )
    }
    var scheduledRestPauseDrafts by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf<List<RestPauseData>>(
            if (savedTechniqueProgress?.kind == WorkoutTechniqueDraftKind.SCHEDULED_REST_PAUSE) {
                savedTechniqueProgress.restPauseRows.orEmpty()
            } else emptyList(),
        )
    }
    var scheduledRestRemainingSeconds by remember(exercise.id, setIndex, sideKey) {
        mutableIntStateOf(savedTechniqueProgress?.restRemainingSeconds ?: 0)
    }
    var techniqueRestDeadline by remember(exercise.id, setIndex, sideKey) {
        mutableStateOf(savedTechniqueProgress?.restDeadlineElapsedMs?.takeIf {
            liveBootCount != null && savedTechniqueProgress?.restDeadlineBootCount == liveBootCount
        })
    }
    var isRecordSubmissionPending by remember(exercise.id, setIndex, sideKey) { mutableStateOf(false) }
    LaunchedEffect(
        currentSet?.id,
        currentSet?.plannedIntensityTechniques,
        currentSet?.isDropSet,
        currentSet?.isRestPause,
        sideKey,
    ) {
        // Reset explícito al cambiar de lado para evitar contaminación L→R (fix #1 ALTO)
        dropSetEnabled = false
        restPauseEnabled = false
        dropSets = listOf(DropSetEntry(weight = 0.0, reps = 0))
        restPauseSets = listOf(RestPauseData(restTime = activeRestPauseSeconds, reps = activeRestReps, style = if(currentSet.isMyoReps()) "myo" else null))
        partialSets = listOf(restoredPartialReps)
        isAmrap = initialAmrapActive
        showAmrapSheet = false
        amrapReachFailure = restoredDraft?.amrapReachFailure ?: defaultAmrapReachFailure
        amrapReserveReps = restoredDraft?.amrapReserveReps
        amrapMinimumReps = initialAmrapMinimumReps
        showPartialsMode = restoredPartialReps > 0
        showFeedbackExtrasPopup = false
        isFailedSet = false
        val savedProgress = restoredDraft?.techniqueProgress
        guidedPhase = savedProgress?.toGuidedPhaseOrNull()
        guidedMainCapture = savedProgress?.mainCapture.toGuidedMainCaptureOrNull()
        guidedDropDrafts = if (savedProgress?.kind == WorkoutTechniqueDraftKind.GUIDED_DROP) {
            savedProgress.dropRows.orEmpty().map { DropSetEntry(it.weight, it.reps) }
        } else emptyList()
        guidedRestPauseDrafts = if (savedProgress?.kind == WorkoutTechniqueDraftKind.GUIDED_REST_PAUSE) {
            savedProgress.restPauseRows.orEmpty()
        } else emptyList()
        guidedAwaitingCommit = savedProgress?.awaitingCommit == true &&
            savedProgress.kind in setOf(
                WorkoutTechniqueDraftKind.GUIDED_DROP,
                WorkoutTechniqueDraftKind.GUIDED_REST_PAUSE,
            )
        guidedCommitDropOverride = savedProgress?.commitDropRows?.map { DropSetEntry(it.weight, it.reps) }
        guidedCommitRestPauseOverride = savedProgress?.commitRestPauseRows
        guidedDropWeightText = savedProgress?.dropWeightText.orEmpty()
        guidedDropRepsText = savedProgress?.dropRepsText ?: RestPausePlanDefaults.Reps.toString()
        guidedRestPauseRepsText = savedProgress?.restPauseRepsText ?: activeRestReps.toString()
        scheduledPhaseIndex = savedProgress
            ?.takeIf { it.kind == WorkoutTechniqueDraftKind.SCHEDULED_DROP || it.kind == WorkoutTechniqueDraftKind.SCHEDULED_REST_PAUSE }
            ?.phaseIndex ?: 0
        scheduledAwaitingCommit = savedProgress?.awaitingCommit == true
        scheduledMainCapture = savedProgress
            ?.takeIf { it.kind == WorkoutTechniqueDraftKind.SCHEDULED_DROP || it.kind == WorkoutTechniqueDraftKind.SCHEDULED_REST_PAUSE }
            ?.mainCapture.toGuidedMainCaptureOrNull()
        scheduledDropDrafts = if (savedProgress?.kind == WorkoutTechniqueDraftKind.SCHEDULED_DROP) {
            savedProgress.dropRows.orEmpty().map { DropSetEntry(it.weight, it.reps) }
        } else emptyList()
        scheduledRestPauseDrafts = if (savedProgress?.kind == WorkoutTechniqueDraftKind.SCHEDULED_REST_PAUSE) {
            savedProgress.restPauseRows.orEmpty()
        } else emptyList()
        scheduledRestRemainingSeconds = savedProgress?.restRemainingSeconds ?: 0
        adjustmentsTab = -1
        loadModeMenuExpanded = false

        val plannedDrop = currentSet?.plannedIntensityTechniques?.firstOrNull {
            it.type == TechniqueType.DROP_SET
        }
        val plannedRestPause = currentSet?.plannedIntensityTechniques?.firstOrNull {
            it.type == TechniqueType.REST_PAUSE
        }
        val stacked = currentSet?.techniqueScope() == SetTechniqueScope.STACKED_ON_SET
        dropSetEnabled = stacked && (
            plannedDrop != null ||
                currentSet?.isDropSet == true
            )
        restPauseEnabled = stacked && (
            plannedRestPause != null ||
                currentSet?.isRestPause == true
            )
        if (dropSetEnabled) {
            val existing = currentSet?.dropSets?.takeIf { it.isNotEmpty() }?.map {
                DropSetEntry(weight = it.weight, reps = it.reps)
            }
            if (existing != null) {
                dropSets = existing
            } else {
                val count = (plannedDrop?.params?.get("count")?.toIntOrNull() ?: 1).coerceIn(1, 3)
                dropSets = List(count) { DropSetEntry(weight = 0.0, reps = 0) }
            }
        }
        if (restPauseEnabled) {
            val existing = currentSet?.restPauses?.takeIf { it.isNotEmpty() }
            if (existing != null) {
                restPauseSets = existing
            } else {
                val count = (plannedRestPause?.params?.get("count")?.toIntOrNull() ?: 2).coerceIn(1, 5)
                restPauseSets = List(count) {
                    RestPauseData(
                        restTime = activeRestPauseSeconds,
                        reps = activeRestReps,
                        style = if(currentSet.isMyoReps()) "myo" else null,
                    )
                }
            }
        }
    }
    LaunchedEffect(guidedPhase, isSettledPage, techniqueRestDeadline) {
        if (!isSettledPage) return@LaunchedEffect
        val phase = guidedPhase
        if (phase is GuidedTechniquePhase.RestPauseCountdown) {
            var left = techniqueRestDeadline?.let { ((it - clockNowMillis() + 999L) / 1000L).coerceAtLeast(0L).toInt() } ?: 0
            while (left > 0) {
                delay(1_000)
                left = techniqueRestDeadline?.let { ((it - clockNowMillis() + 999L) / 1000L).coerceAtLeast(0L).toInt() } ?: 0
                val still = guidedPhase
                if (still !is GuidedTechniquePhase.RestPauseCountdown || still.index != phase.index) {
                    return@LaunchedEffect
                }
                guidedPhase = still.copy(secondsLeft = left)
            }
            val after = guidedPhase
            if (after is GuidedTechniquePhase.RestPauseCountdown && after.index == phase.index) {
                guidedPhase = GuidedTechniquePhase.RestPauseReps(after.index, after.total)
                techniqueRestDeadline = null
                guidedRestPauseRepsText = activeRestReps.toString()
            }
        }
    }
    LaunchedEffect(scheduledRestRemainingSeconds, isSettledPage, techniqueRestDeadline) {
        if (!isSettledPage) return@LaunchedEffect
        if (scheduledRestRemainingSeconds <= 0) return@LaunchedEffect
        while (scheduledRestRemainingSeconds > 0) {
            val remaining = techniqueRestDeadline?.let { ((it - clockNowMillis() + 999L) / 1000L).coerceAtLeast(0L).toInt() } ?: 0
            scheduledRestRemainingSeconds = remaining
            if (remaining > 0) delay(1_000)
        }
    }
    fun resolveDefaultReportedIntensityMode(): IntensityMode? = when {
        sessionCompletedSet?.actualIntensityMode == IntensityMode.RIR -> IntensityMode.RIR
        sessionCompletedSet?.actualIntensityMode == IntensityMode.RPE -> IntensityMode.RPE
        sessionCompletedSet?.actualIntensityMode == IntensityMode.FAILURE -> IntensityMode.FAILURE
        sessionCompletedSet?.rpe != null -> IntensityMode.RPE
        sessionCompletedSet?.rir != null -> IntensityMode.RIR
        liveMode == LiveSetCardMode.SOLO_RPE -> IntensityMode.RPE
        isRmLoadPrescription -> exerciseEffortOverride?.takeIf { it == IntensityMode.RIR || it == IntensityMode.RPE }
        else -> preferredEffortFallback
    }
    var reportedIntensityMode by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(
            restoredDraft?.effortMode?.takeIf { it == IntensityMode.RIR || it == IntensityMode.RPE }
                ?: resolveDefaultReportedIntensityMode(),
        )
    }
    var timerState by remember(
        exercise.id, setIndex, sideKey, plannedTarget,
        restoredDraft?.timedSetAccumulatedMs, restoredDraft?.timedSetStartedAtElapsedMs,
    ) {
        val now = clockNowMillis()
        val restoredStart = restoredLiveClockStart(restoredDraft?.timedSetStartedAtElapsedMs, restoredDraft?.timedSetBootCount, liveBootCount, now)
        mutableStateOf(
            LiveSetClockState(
                startedAtMs = restoredStart,
                accumulatedMs = restoredDraft?.timedSetAccumulatedMs
                    ?: if (isTimeMode) (parseLiveDurationSeconds(valueText) ?: 0) * 1000L else 0L,
            ),
        )
    }
    var numericKeyboardTarget by remember(exercise.id, setIndex, sideKey) { mutableStateOf<String?>(null) }
    var timeModeClockFullscreen by remember(exercise.id, setIndex, sideKey) { mutableStateOf(timerState.running) }
    var timerNowMs by remember(exercise.id, setIndex, sideKey) { mutableLongStateOf(clockNowMillis()) }
    val timerRunning = timerState.running
    val timerElapsedSeconds = timerState.seconds(timerNowMs, plannedTarget)
    val timerRemainingSeconds = ((plannedTarget ?: 0) - timerElapsedSeconds).coerceAtLeast(0)
    fun toggleSetTimer() {
        val now = clockNowMillis()
        timerNowMs = now
        if (timerState.running) {
            timerState = timerState.stop(now, plannedTarget)
            updateActiveValueText(timerState.seconds(now, plannedTarget).toString())
        } else {
            timerState = timerState.start(now, restart = timerState.complete(now, plannedTarget))
            timeModeClockFullscreen = true
        }
    }
    fun finishSetTimer() {
        val now = clockNowMillis()
        timerNowMs = now
        if (timerState.running) timerState = timerState.stop(now, plannedTarget)
        updateActiveValueText(timerState.seconds(now, plannedTarget).toString())
        timeModeClockFullscreen = false
    }

    // Wiring para limpiar estado técnico al cambiar de lado (fix #1 ALTO: evita contaminación L→R)
    // La limpieza se invoca desde selectSide() antes de cambiar selectedSide.
    clearTechniqueStateOnSideChangeRef[0] = {
        dropSetEnabled = false
        restPauseEnabled = false
        dropSets = listOf(DropSetEntry(weight = 0.0, reps = 0))
        restPauseSets = listOf(RestPauseData(restTime = activeRestPauseSeconds, reps = activeRestReps, style = if(currentSet.isMyoReps()) "myo" else null))
        partialSets = listOf(0)
        isAmrap = currentSet.purpose.isAmrap
        showAmrapSheet = false
        amrapReachFailure = defaultAmrapReachFailure
        amrapReserveReps = null
        showPartialsMode = false
        isFailedSet = false
        guidedPhase = null
        guidedMainCapture = null
        guidedDropDrafts = emptyList()
        guidedRestPauseDrafts = emptyList()
        guidedDropWeightText = ""
        guidedDropRepsText = RestPausePlanDefaults.Reps.toString()
        guidedRestPauseRepsText = activeRestReps.toString()
        scheduledPhaseIndex = 0
        scheduledMainCapture = null
        scheduledDropDrafts = emptyList()
        scheduledRestPauseDrafts = emptyList()
        scheduledRestRemainingSeconds = 0
        adjustmentsTab = -1
        loadModeMenuExpanded = false
        timerState = LiveSetClockState()
        timerNowMs = clockNowMillis()
    }

    val achievedValue = liveQuantityNumber(valueText, resolvedPlannedUnitMode) ?: 0.0
    val repEvaluation = if (!isTimeMode) {
        evaluateRepRange(
            actual = achievedValue,
            range = plannedRepRange ?: plannedTarget?.toInt()?.let { RepRange(it, it) },
            amrapActive = isAmrap,
            amrapMinimum = amrapMinimumReps,
        )
    } else {
        null
    }
    val targetDelta = if (isTimeMode) {
        plannedTarget?.toDouble()?.let { achievedValue - it }
    } else {
        repEvaluation?.delta
    }
    val debt = if (isTimeMode) {
        ((plannedTarget?.toDouble() ?: 0.0) - achievedValue).coerceAtLeast(0.0)
    } else {
        repEvaluation?.debt ?: 0.0
    }

    val activePlannedRpe = activeSideTarget?.targetRPE ?: currentSet.targetRPE
        ?: (activeSideTarget?.targetRIR ?: currentSet.targetRIR)?.takeIf { liveMode == LiveSetCardMode.SOLO_RPE }?.let { 10.0 - it }
    val activePlannedRir = activeSideTarget?.targetRIR ?: currentSet.targetRIR

    // ── Esfuerzo (LV8): la escala de siempre, sin preseleccionar el plan ──────────────────────────────────────────
    // La lista es la que daba el carrusel para el modo con el que EMPIEZA la serie y no cambia mientras la persona elige.
    val effortScale = remember(
        plannedIntensityMode,
        currentSet.targetRIR,
        currentSet.targetRPE,
        isRmLoadPrescription,
        sessionCompletedSet,
        activePlannedRir,
        activePlannedRpe,
        exerciseEffortOverride,
        preferredIntensityMetric,
        reportedIntensityMode,
    ) {
        buildEffortScale(
            plannedIntensityMode = plannedIntensityMode,
            reportedIntensityMode = resolveDefaultReportedIntensityMode(),
            targetRir = activePlannedRir,
            targetRpe = activePlannedRpe,
            preferredFallback = preferredEffortFallback,
        )
    }
    // La marca elegida (nula = sin marcar). Una serie ya registrada, o un borrador con un valor o con el fallo, llegan marcados.
    var effortIndex by remember(exercise.id, setIndex, lockedSide, activeTag, sessionCompletedSet) {
        mutableStateOf(
            restoreEffortIndex(
                items = effortScale.items,
                reachedFailure = reachedFailure,
                intensityText = intensityText,
                mode = reportedIntensityMode,
            ),
        )
    }
    var effortHintVisible by remember(exercise.id, setIndex, lockedSide) { mutableStateOf(false) }
    var effortWobbleKey by remember(exercise.id, setIndex, lockedSide) { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current
    // Hasta que se marca el esfuerzo, el modo de la escala sigue al plan; ni el texto ni el fallo se rellenan solos.
    LaunchedEffect(
        currentSet.intensityMode,
        currentSet.targetRPE,
        currentSet.targetRIR,
        currentSet.isFailure,
        plannedIntensityMode,
        isRmLoadPrescription,
        exerciseEffortOverride,
        preferredIntensityMetric,
    ) {
        if (sessionCompletedSet != null || effortIndex != null) return@LaunchedEffect
        val next = resolveDefaultReportedIntensityMode()
        if (next != reportedIntensityMode) reportedIntensityMode = next
    }
    // Si el plan cambia la escala (otra lista), una marca que ya no existe se descarta.
    LaunchedEffect(effortScale.items.size) {
        if ((effortIndex ?: 0) >= effortScale.items.size) effortIndex = null
    }
    // El aviso de «marca tu esfuerzo» se retira solo a los pocos segundos.
    LaunchedEffect(effortWobbleKey) {
        if (effortWobbleKey > 0) {
            delay(3_000)
            effortHintVisible = false
        }
    }
    val repsWheelCenterIndex = remember(exercise.id, setIndex, sideKey, sessionCompletedSet) { mutableIntStateOf(0) }
    var repsInputGeneration by remember(exercise.id, setIndex, sideKey) { mutableIntStateOf(0) }
    fun onEffortSelected(index: Int) {
        val item = effortScale.items.getOrNull(index) ?: return
        val selection = intensitySelectionFromCarouselItem(item)
        effortIndex = index
        effortHintVisible = false
        intensityTouched = true
        reachedFailure = selection.reachedFailure
        if (selection.reportedIntensityMode != null) {
            reportedIntensityMode = selection.reportedIntensityMode
        }
        intensityText = selection.intensityText
        // En una serie AMRAP la marca se guarda como fallo o como reserva: el AMRAP no registra un RPE suelto.
        if (isAmrap) {
            val amrap = amrapEffortFor(item)
            amrapReachFailure = amrap.reachedFailure
            amrapReserveReps = amrap.reserveReps
        }
    }
    // El ✓ se pulsó sin haber marcado el esfuerzo: vibra suave, el slider se balancea y sale el aviso bajo él.
    fun requireEffort() {
        effortHintVisible = true
        effortWobbleKey += 1
        if (hapticFeedbackEnabled) haptic.performHapticFeedback(HapticFeedbackType.Reject)
    }
    // Tras registrar un lado, el otro empieza sin marcar: una intensidad que la persona no eligió nunca se registra.
    fun resetEffortForNextSide() {
        effortIndex = null
        effortHintVisible = false
        reachedFailure = false
        intensityText = ""
        intensityTouched = false
        if (isAmrap) {
            amrapReachFailure = false
            amrapReserveReps = null
        }
    }
    val chosenEffortItem = effortIndex?.let { effortScale.items.getOrNull(it) }
    val hasChosenReportedEffort = chosenEffortItem?.let { it.isFailure || it.numericValue != null } == true
    // Lo que se registra de la marca elegida: el fallo es 10 y la marca «—» (SOLO_RM) no lleva valor. Sin marcar, nada.
    val chosenEffortValue: Double? = when {
        chosenEffortItem == null -> null
        chosenEffortItem.isFailure -> 10.0
        else -> chosenEffortItem.numericValue
    }
    val effortAnimate = rememberEffortAnimationAllowed(isSettledPage && isActivePage)

    // El teclado y `toTrimmedNumberString` escriben la coma: se lee como punto antes de convertir.
    val registeredIntensity = intensityText.replace(',', '.').toDoubleOrNull()
    val expectedIntensity = when (reportedIntensityMode) {
        null -> null
        IntensityMode.RIR -> when (plannedIntensityMode) {
            IntensityMode.FAILURE -> null
            IntensityMode.RIR -> activePlannedRir?.toDouble()
            else -> activePlannedRpe?.let { (10.0 - it).coerceIn(0.0, 10.0) }
        }
        else -> when (plannedIntensityMode) {
            IntensityMode.FAILURE -> null
            IntensityMode.RIR -> activePlannedRir?.let { (10.0 - it).coerceIn(0.0, 10.0) }
            IntensityMode.RPE -> activePlannedRpe
            else -> null
        }
    }
    val intensityDelta = if (expectedIntensity != null && registeredIntensity != null) {
        if (reportedIntensityMode == IntensityMode.RIR) {
            expectedIntensity - registeredIntensity
        } else {
            registeredIntensity - expectedIntensity
        }
    } else {
        null
    }

    val difficultyLabel = when {
        reachedFailure -> "Fallo alcanzado"
        isFailedSet -> "Serie fallida"
        intensityDelta == null -> null
        intensityDelta <= -0.5 -> "Más fácil"
        intensityDelta >= 0.5 -> "Más difícil"
        else -> "Igual"
    }
    val expectedIntensityLabel = when {
        isAmrap -> "AMRAP"
        plannedIntensityMode == IntensityMode.FAILURE -> "FALLO"
        plannedIntensityMode == IntensityMode.RIR -> "RIR"
        plannedIntensityMode == IntensityMode.RPE -> "RPE"
        isRmLoadPrescription -> "%RM"
        else -> "RPE"
    }
    val expectedIntensityValue = when {
        isAmrap -> "AMRAP"
        plannedIntensityMode == IntensityMode.FAILURE -> "F"
        plannedIntensityMode == IntensityMode.RIR -> activePlannedRir?.toString() ?: "-"
        plannedIntensityMode == IntensityMode.RPE -> activePlannedRpe?.toLiveNumberString() ?: "-"
        isRmLoadPrescription -> currentSet.targetPercentageRM?.toLiveNumberString() ?: "-"
        else -> activePlannedRpe?.toLiveNumberString() ?: "-"
    }
    val plannedIntensityDisplayLabel = if (plannedIntensityMode == IntensityMode.FAILURE && !reachedFailure) {
        when (reportedIntensityMode) {
            IntensityMode.RIR -> "RIR"
            else -> "RPE"
        }
    } else {
        expectedIntensityLabel
    }
    val plannedIntensityDisplayValue = if (plannedIntensityMode == IntensityMode.FAILURE && !reachedFailure) {
        intensityText.ifBlank { "-" }
    } else {
        expectedIntensityValue
    }
    val isExecutionError = isFailedSet
    val intensityFieldLabel = when {
        isExecutionError -> "Error"
        reachedFailure -> "F"
        reportedIntensityMode == IntensityMode.RIR -> "RIR"
        reportedIntensityMode == IntensityMode.RPE -> "RPE"
        else -> ""
    }
    val loadFieldLabel = when (loadMode) {
        LoadModeV2.LOAD -> "Carga (kg)"
        LoadModeV2.BODYWEIGHT -> "Peso corporal"
        LoadModeV2.LASTRE -> "Lastre (kg)"
        LoadModeV2.ASSISTED -> "Asistencia (kg)"
    }
    val timerTargetSeconds = plannedTarget ?: valueText.toIntOrNull() ?: 0
    val isPrGlobal = lastHomologatedResultV3?.isGlobalPr == true
    val isPrContext = lastHomologatedResultV3?.isContextPr == true
    val isPrSeries = LiveSetPrPolicy.isPrSeries(
        lastHomologatedResultV3 = lastHomologatedResultV3,
        sessionCompletedSet = sessionCompletedSet,
        exerciseId = exercise.id,
        milestones = sessionMilestones,
    )

    LaunchedEffect(isJustLogged, isPrGlobal, isPrContext, hapticFeedbackEnabled) {
        if (isJustLogged && showPRsInWorkout && hapticFeedbackEnabled && (isPrGlobal || isPrContext)) {
            triggerPRCelebrationHaptic(context)
        }
    }
    LaunchedEffect(rmSuggestedWeight) {
        if (rmSuggestedWeight != null) {
            updateActiveWeightText(rmSuggestedWeight.toLiveNumberString())
            onRmWeightConsumed?.invoke()
        }
    }
    LaunchedEffect(timerRunning, isSettledPage) {
        if (!isTimeMode || !isSettledPage) return@LaunchedEffect
        while (timerState.running) {
            timerNowMs = clockNowMillis()
            updateActiveValueText(timerState.seconds(timerNowMs, plannedTarget).toString())
            if (timerState.complete(timerNowMs, plannedTarget)) {
                timerState = timerState.stop(timerNowMs, plannedTarget)
                timeModeClockFullscreen = false
            } else delay(1_000)
        }
    }

    val reportWeightText = if (supportsIndependentSides) weightTextForSide(selectedSide) else weightText
    val reportValueText = if (supportsIndependentSides) valueTextForSide(selectedSide) else valueText
    val cardQtyUnitLabel = when (resolvedPlannedUnitMode) {
        UnitModeV2.TIME -> "TIEMPO"
        UnitModeV2.DISTANCE -> "DISTANCIA"
        UnitModeV2.CUSTOM -> exercise.customUnit?.takeIf { it.isNotBlank() }?.uppercase() ?: "CANTIDAD"
        UnitModeV2.REPS -> "REPS"
    }
    val cardQtyTitle = when (resolvedPlannedUnitMode) {
        UnitModeV2.TIME -> "Cantidad registrada · s"
        UnitModeV2.DISTANCE -> "Cantidad registrada · m"
        UnitModeV2.CUSTOM -> "Cantidad registrada · ${exercise.customUnit?.takeIf { it.isNotBlank() } ?: "u"}"
        UnitModeV2.REPS -> "Repeticiones"
    }
    val cardKeyboardStepKg = resolvedLoadStepKg
    val cardQtyKind = when {
        isTimeMode -> com.example.kpkn.domain.workout.LiveInputFieldKind.TIME_MM_SS
        resolvedPlannedUnitMode == UnitModeV2.REPS -> com.example.kpkn.domain.workout.LiveInputFieldKind.REPS
        else -> com.example.kpkn.domain.workout.LiveInputFieldKind.QUANTITY
    }
    val cardKeyboardFields = listOf(
        WorkoutKeyboardField(
            label = "KG",
            title = "Carga · kg",
            initialValue = reportWeightText.ifBlank {
                plannedWeightGhost ?: thisSessionPreviousWorkingWeight?.takeIf { it > 0.0 && canInheritAuthoredLoad }?.toLiveNumberString().orEmpty()
            },
            allowDecimal = true,
            stepDelta = cardKeyboardStepKg,
            kind = com.example.kpkn.domain.workout.LiveInputFieldKind.WEIGHT,
            previousValue = ghostSet?.weight?.takeIf { it > 0 }?.toLiveNumberString()
                ?: thisSessionPreviousWorkingWeight?.takeIf { it > 0.0 && canInheritAuthoredLoad }?.toLiveNumberString(),
        ),
        WorkoutKeyboardField(
            label = cardQtyUnitLabel,
            title = cardQtyTitle,
            initialValue = reportValueText,
            allowDecimal = resolvedPlannedUnitMode != UnitModeV2.REPS,
            allowColon = isTimeMode,
            kind = cardQtyKind,
            previousValue = ghostSet?.reps?.takeIf { it > 0 }?.toString()
                ?: thisSessionPreviousSet?.reps?.takeIf { it > 0 }?.toString(),
        ),
    )
    fun applyCardKeyboardFields(values: List<String>) {
        val typedWeight = values.getOrElse(0) { reportWeightText }
        val typedValue = values.getOrElse(1) { reportValueText }
        loadMode = loadModeAfterEnteredWeight(loadMode, typedWeight)
        updateActiveWeightText(typedWeight)
        updateActiveValueText(typedValue)
        if (resolvedPlannedUnitMode == UnitModeV2.REPS) {
            typedValue.toIntOrNull()?.let { repsWheelCenterIndex.intValue = it }
        } else if (isTimeMode && !timerState.running) {
            parseLiveDurationSeconds(typedValue)?.let { seconds ->
                timerState = LiveSetClockState(accumulatedMs = seconds * 1_000L)
                timerNowMs = clockNowMillis()
            }
        }
    }
    val timeGoalComplete = isTimeMode && !timerRunning && plannedTarget != null && plannedTarget > 0 &&
        (parseLiveDurationSeconds(reportValueText) ?: 0) >= plannedTarget
    val targetPlateLoad = reportWeightText.replace(',','.').toDoubleOrNull() ?: plannedWeightGhost?.replace(',','.')?.toDoubleOrNull()
    val plateHint by produceState<com.example.kpkn.domain.training.PlateLoadLabel?>(null,targetPlateLoad,loadMode,equipmentInventory,exercise.catalogConfigurationId,currentSet.loadQuantityConvention,exercise.loadQuantityConvention) {
        value = null
        if(loadMode == LoadModeV2.LOAD && targetPlateLoad != null && equipmentInventory?.barbellWeightKg != null) {
            value = withContext(Dispatchers.Default) {
                val catalog = try { withContext(Dispatchers.IO) { com.example.kpkn.data.exercises.catalogv2.CatalogV2ProcessCache.getOrLoad(context).catalog } }
                    catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled } catch(_: Exception) { null }
                val configuration = catalog?.families?.flatMap { it.definitions }?.flatMap { it.configurations }?.firstOrNull { it.id == exercise.catalogConfigurationId }
                val equipmentId = configuration?.profile?.equipmentId
                val convention = currentSet.loadQuantityConvention.takeIf { it != com.example.kpkn.data.models.LoadQuantityConvention.UNSPECIFIED }
                    ?: exercise.loadQuantityConvention.takeIf { it != com.example.kpkn.data.models.LoadQuantityConvention.UNSPECIFIED }
                    ?: com.example.kpkn.domain.training.NativeLoadConventions.forEquipment(equipmentId)
                com.example.kpkn.domain.training.PlateLoadLabels.build(targetPlateLoad,convention,
                    com.example.kpkn.domain.training.NativeLoadConventions.stockKindFor(equipmentId,exercise.catalogConfigurationId.orEmpty()),equipmentInventory)
            }
        }
    }
    val guidedSkipAction = remember(exercise.id, setIndex, sideKey) {
        arrayOf<(() -> Unit)?>(null)
    }
    val density = LocalDensity.current
    val workingSetVisualHeightHolder = LocalLivePagerWorkingSetVisualHeightPx.current
    val stableCardHeight = liveSessionCardHeight()
    // Marco de 394 dp (pantallas de 360 de ancho): la misma composición con menos aire, como la clase «compact» del prototipo 02.
    // Mismo umbral (440 dp) que el resto de tarjetas del paginador: el Flip (430 dp) conserva las medidas compactas.
    // Pulido v1 (lienzo `lvDims`): compacta solo por debajo de 404 dp de alto o con menos de 350 dp de ancho; el Flip (430) usa la tarjeta amplia.
    val tightCard = stableCardHeight < 404.dp || androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 350
    // Los dp que la tarjeta compacta gana sobre 394 (hasta 44): se reparten como aire entre los bloques en vez de quedar como hueco abajo.
    val roomExtra = if (tightCard) (stableCardHeight - 394.dp).coerceIn(0.dp, 44.dp) else 0.dp
    val reducedMotion = wizardReducedMotion()
    // `.v2-content`: 13/18 de relleno (9/15 en compacto).
    // El lienzo deja 15 dp a cada lado en todas las alturas (`.lv-kick`, `.lv-load`, `.lv-body`).
    val cardInset = 15.dp
    var rmSheetOpen by remember(exercise.id, setIndex) { mutableStateOf(false) }
    fun selectLiveLoadMode(selectedMode: LoadModeV2) {
        if (loadMode != selectedMode) updateActiveWeightText("")
        loadMode = selectedMode
        showBodyWeightPrompt = selectedMode == LoadModeV2.ASSISTED && bodyWeightText.isBlank()
        loadModeMenuExpanded = showBodyWeightPrompt
    }
    fun applyRmPercent(next: Double) {
        rmPercent = if (rmValues.usesTrainingMax) next.coerceAtLeast(.01) else next.coerceIn(40.0, 100.0)
        liveRmValues(exercise, currentSet, rmPercent, rmReference, roundStepKg = resolvedLoadStepKg).weight?.let { updateActiveWeightText(it.toLiveNumberString()) }
    }
    val quickLoadOptions = quickLoadOptionsFor(
        loadMode = loadMode,
        currentWeightText = reportWeightText,
        suggestedWeight = resolvedWeightSuggestion?.takeIf { suggestion ->
            if (isBodyweightLoadSpectrum(loadMode)) suggestion.suggestedLoadMode == null || isBodyweightLoadSpectrum(suggestion.suggestedLoadMode)
            else suggestion.suggestedLoadMode == null || suggestion.suggestedLoadMode == LoadModeV2.LOAD
        }?.suggestedWeight,
        suggestedLoadMode = resolvedWeightSuggestion?.suggestedLoadMode,
        previousSessionFirstSetWeight = thisSessionPreviousWorkingWeight?.takeIf { it > 0.0 } ?: previousSessionFirstSetWeight,
        loadIncrementKg = resolvedLoadStepKg,
        previousSessionTagLabel = activeTag,
    )
    val quickLoadsForMenu = if (liveMode == LiveSetCardMode.SOLO_RPE) emptyList() else quickLoadOptions
    val renderModeLoadButton: @Composable () -> Unit = {
        ModeLoadButton(
            loadMode = loadMode,
            expanded = loadModeMenuExpanded,
            onOpen = { loadModeMenuExpanded = true },
            onDismiss = { loadModeMenuExpanded = false },
            onSelectLoadMode = { next ->
                selectLiveLoadMode(next)
                // La hoja sigue abierta: la asistida pide el peso corporal en la misma hoja.
                loadModeMenuExpanded = true
            },
            quickLoads = quickLoadsForMenu,
            onQuickLoad = { option ->
                selectLiveLoadMode(loadModeAfterChipSelection(option))
                updateActiveWeightText(if (option.targetLoadMode == LoadModeV2.BODYWEIGHT) "" else option.weight.toLiveNumberString())
                if (liveMode == LiveSetCardMode.RM && option.weight > 0) rmValues.loadReference?.let { rmPercent = option.weight / it * 100 }
            },
            weightText = reportWeightText,
            onWeightChange = { typed -> updateActiveWeightText(typed) },
            bodyWeightText = bodyWeightText,
            onBodyWeightChange = { bodyWeightText = it },
            onSaveBodyWeight = { weight -> onSetBodyWeight(weight); showBodyWeightPrompt = false },
        )
    }
    val renderSetDetailSheetHost: @Composable () -> Unit = {
        SetDetailSheetHost(
            visible = showFeedbackExtrasPopup,
            exercise = exercise,
            setIndex = setIndex,
            reportValueText = reportValueText,
            isFailedSet = isFailedSet,
            onCompleteReps = { if (!isFailedSet) { updateActiveValueText(it); repsInputGeneration++ } },
            partials = partialSets.sum().coerceAtLeast(0),
            onPartials = { next ->
                partialSets = listOf(next)
                showPartialsMode = next > 0
            },
            assistedReps = assistedRepsValue,
            onAssisted = { next -> assistedRepsValue = next.coerceAtMost(reportValueText.toIntOrNull() ?: next) },
            romValue = romValue,
            onRomToggle = { on ->
                romValue = if (on) (romValue ?: defaultPlannedRomPercent) else null
                recordedRomTarget = if (on) (recordedRomTarget ?: defaultRomTarget) else null
                // El ejercicio registra ROM igual que si el editor lo dijera: el resto de sus series nacen con el slider.
                if (on != tracksRom) onTrackRomChange?.invoke(on, saveRomToProgram)
            },
            onRom = { updateRomSliderValue(it, typed = true) },
            saveToProgram = saveRomToProgram,
            onSaveToProgramChange = onTrackRomChange?.let { change ->
                { toProgram: Boolean ->
                    saveRomToProgram = toProgram
                    change(romValue != null, toProgram)
                }
            },
            note = setNoteText,
            onNote = { setNoteText = it },
            onDismiss = { showFeedbackExtrasPopup = false },
            isTimeMode = isTimeMode,
            plannedRom = currentSet.plannedRom ?: exercise.plannedRom,
            recordedRomTarget = recordedRomTarget,
            onRecordedRomTargetChange = { updateRecordedRomTarget(it) },
            availableSubTags = availableSubTags,
            activeSubTagIds = activeSubTagIds,
            onToggleSubTag = onToggleSubTag,
        )
    }

    val flipRotation by animateFloatAsState(
        targetValue = if (cardFace != SetCardFace.Front) 180f else 0f,
        animationSpec = if (isSettledPage) tween(durationMillis = 420) else snap(),
        label = "setCardFlip",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(stableCardHeight)
            .testTag("set_execution_card"),
    ) {
    val activeGuidedPhase = if (!showAmrapResult && !currentSet.isInlineEditorScheduledTechnique()) guidedPhase else null
    val isTechniqueCanvasActive = activeGuidedPhase != null || currentSet.volumeReplacedLabel() != null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxSize()
            .testTag("live-set-input")
            .graphicsLayer {
                rotationY = flipRotation
                cameraDistance = 18f * density.density
            },
    ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxSize()
                    // Sombra de la tarjeta (`aviso`: `0 14px 34px #000c`). pulido:lv-S06
                    .kpknShadow(KpknShadow.Aviso, RoundedCornerShape(25.dp))
                    .onSizeChanged { size ->
                        if (cardFace == SetCardFace.Front && size.height > 0) {
                            publishLivePagerWorkingSetVisualHeight(workingSetVisualHeightHolder, size.height)
                        }
                    }
                    .graphicsLayer { alpha = if (flipRotation <= 90f) 1f else 0f }
                    .blur(
                        when {
                            godModeActionsVisible -> 6.dp
                            else -> 0.dp
                        },
                    ),
                // Módulo KPKN (LR1a): radio 24 dp, relleno `module` y filete blanco al 7 %, con lienzo sutil de técnica si aplica.
                shape = RoundedCornerShape(25.dp),
                color = if (isTechniqueCanvasActive) Color(0xFF151518) else Color(0xFF111111),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                border = BorderStroke(1.dp, if (isTechniqueCanvasActive) Color(0x38F2EEE6) else KpknSurface.moduleBorder),
            ) {
            // La caja deja poner ENCIMA de la tarjeta lo que antes se insertaba y la alargaba (ley 1, LV8): ver los avisos de abajo.
            Box(modifier = Modifier.fillMaxWidth()) {
            if (isTechniqueCanvasActive) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color(0x8CF2EEE6))
                        .align(Alignment.TopCenter),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxSize()
                    .then(if (showAmrapResult) Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {}
                    } else Modifier)
                    .then(if (legacyModeLayout) Modifier.padding(bottom = if (tightCard) 52.dp else 58.dp) else Modifier),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
            if (legacyModeLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = cardInset, end = cardInset - 6.dp, top = (if (tightCard) 9.dp else 13.dp) + roomExtra * .12f)
                        .height(if (tightCard) 27.dp else 29.dp).testTag("live-card-series-kicker"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // `.v2-kicker`: el propósito (AMRAP, Calibrador), la ronda de la superserie («RONDA 2 · A1») o «SERIE 3» (con L/R en
                    // unilateral) y el total atenuado; a la derecha, el lado y la configuración de la serie.
                    val sideSuffix = if (supportsIndependentSides) (if (selectedSide == "left") "L" else "R") else ""
                    val purpose = when {
                        invalidApreMarker -> "APRE · revisar"
                        apreSetNumber != null -> when (apreSetNumber) {
                            1 -> "APRE ${liveApreBlock!!.variant.xrmReps} · S1 BASE"
                            2 -> "APRE ${liveApreBlock!!.variant.xrmReps} · S2 BASE"
                            3 -> "APRE ${liveApreBlock!!.variant.xrmReps} · S3 AMRAP → S4"
                            else -> "APRE ${liveApreBlock!!.variant.xrmReps} · S4 XRM FUTURO"
                        }
                        currentSet.purpose == com.example.kpkn.data.models.SetPurpose.CALIBRATOR -> "Calibrador"
                        isAmrap -> "AMRAP"
                        supersetLabel != null -> "RONDA ${setIndex + 1} · $supersetLabel"
                        else -> "SERIE ${setIndex + 1}$sideSuffix"
                    }
                    Text(
                        buildAnnotatedString {
                            append(purpose)
                            withStyle(SpanStyle(color = Ref02CardFaint)) { append(" / ${exercise.sets.count { !it.isEmptySlot }}") }
                        },
                        modifier = Modifier.weight(1f),
                        style = TextStyle(fontFamily = WizardFonts.body, fontSize = 9.sp, letterSpacing = 0.65.sp),
                        color = Ref02CardMuted,
                    )
                    if (supportsIndependentSides) {
                        val sideImbalance = unilateralImbalance?.takeIf {
                            it.exerciseId == exercise.id && it.laggingSide.sideKey == selectedSide
                        }
                        // `.v2-side`: el lado con borde de 1 px y radio 7 (+ símbolo persistente en el lado desbalanceado).
                        Box(
                            Modifier.clip(RoundedCornerShape(7.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (sideImbalance != null) Color(0x88F49A6E) else Color(0x22FFFFFF),
                                    shape = RoundedCornerShape(7.dp),
                                )
                                .clickable(enabled = !sideLocked, role = Role.Button) {
                                    selectSide(if (selectedSide == "left") "right" else "left")
                                }
                                .padding(horizontal = 7.dp, vertical = 5.dp)
                                .testTag("live-card-side"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    if (selectedSide == "left") "Izquierda" else "Derecha",
                                    style = TextStyle(fontFamily = WizardFonts.body, fontSize = 10.sp),
                                    color = WizardColors.text,
                                )
                                if (sideImbalance != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button, onClick = onImbalanceSymbolClick)
                                            .semantics { contentDescription = sideImbalance.sideSymbolTooltip }
                                            .testTag("unilateral-imbalance-side-badge"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = Color(0xFFF49A6E),
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Box(
                        Modifier.size(width = 32.dp, height = 30.dp)
                            .clickable(role = Role.Button) { onConfigureSet?.invoke() ?: run { cardFace = SetCardFace.Technique } }
                            .semantics { contentDescription = "Configurar esta serie" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Default.Tune, null, tint = Ref02CardMuted, modifier = Modifier.size(16.dp)) }
                }
            }

            if (!legacyModeLayout && supportsIndependentSides && !sideLocked && guidedPhase == null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = WorkoutUiTokens.InnerCardShape,
                    color = KpknSurface.inset,
                ) {
                    Row(
                        modifier = Modifier.padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("left" to "Izquierda (L)", "right" to "Derecha (R)").forEach { (side, label) ->
                            val isSel = selectedSide == side
                            // Selección en tinta (LR1a): el lado elegido, en relleno de tinta con texto negro.
                            val containerColor = if (isSel) WizardColors.text else Color.Transparent
                            val contentColor = if (isSel) WizardColors.ctaContent else WizardColors.textMuted
                            val border = if (isSel) {
                                BorderStroke(1.dp, WizardColors.text)
                            } else {
                                BorderStroke(1.dp, KpknSurface.divider)
                            }
                            
                            Surface(
                                onClick = { selectSide(side) },
                                shape = WorkoutUiTokens.InnerCardShape,
                                color = containerColor,
                                border = border,
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (side == "left") Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = contentColor
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = contentColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Ghost 'Última' removed - base container message eliminated
            if (isAmrap && !legacyModeLayout) {
                Text("${amrapMinimumReps?.let { "Mínimo $it" } ?: "Sin mínimo"} · ${if (currentSet.purpose == com.example.kpkn.data.models.SetPurpose.CALIBRATOR) "Calibrador" else "AMRAP"}",
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).testTag("amrap-purpose-badge"),
                    color = Color(0xFFF49A6E), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(amrapMinimumReps?.let { "Haz al menos $it. Cuenta todas las que completes." } ?: "Cuenta todas las repeticiones que completes.",
                    Modifier.padding(horizontal = 16.dp), color = Color.White.copy(alpha = .65f), fontSize = 11.sp, lineHeight = 15.sp)
            }

            val volumeReplacedLabel = currentSet.volumeReplacedLabel()
            if (volumeReplacedLabel != null) {
                // Ley 1 (LV8): la cuenta atrás de la pausa técnica va DENTRO de la banda; antes era una línea aparte que alargaba la tarjeta al salir.
                VolumeReplacedTechniqueBand(
                    label = if (scheduledRestRemainingSeconds > 0) {
                        "$volumeReplacedLabel · Pausa técnica ${scheduledRestRemainingSeconds}s"
                    } else {
                        volumeReplacedLabel
                    },
                )
            } else if (scheduledRestRemainingSeconds > 0) {
                Text(
                    text = "Pausa técnica · ${scheduledRestRemainingSeconds}s",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.64f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                    textAlign = TextAlign.Center,
                )
            }

            if (manualLoadRequiredNow && liveMode != LiveSetCardMode.SOLO_RPE) {
                val selectedSideTarget = when (selectedSide) {
                    "left" -> currentSet.leftTarget
                    "right" -> currentSet.rightTarget
                    else -> null
                }
                val repsRange = currentSet.effectiveRepRangeForSide(selectedSide)
                val rirTarget = selectedSideTarget?.targetRIR ?: currentSet.targetRIR
                val repsInstruction = repsRange?.let { "${it.format()} reps" }
                    ?: "las reps indicadas"
                val rirInstruction = rirTarget?.let { " dejando $it en reserva" }.orEmpty()
                Text(
                    text = "Elige una carga para $repsInstruction$rirInstruction y registra la serie.",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = sessionAccentColor,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                    textAlign = TextAlign.Center,
                )
            }

            if (activeGuidedPhase != null) {
                val guidedTitle = when (activeGuidedPhase) {
                    is GuidedTechniquePhase.DropSet -> "Drop-set · tramo ${activeGuidedPhase.index + 1} de ${activeGuidedPhase.total}"
                    is GuidedTechniquePhase.RestPauseCountdown ->
                        "${if (currentSet.isMyoReps()) "Myo-reps" else "Rest-pause"} · tramo ${activeGuidedPhase.index + 1} de ${activeGuidedPhase.total}"
                    is GuidedTechniquePhase.RestPauseReps ->
                        "${if (currentSet.isMyoReps()) "Myo-reps" else "Rest-pause"} · tramo ${activeGuidedPhase.index + 1} de ${activeGuidedPhase.total}"
                }
                val principalLine = guidedMainCapture?.let { cap ->
                    val effortNote = cap.intensity?.let { valText -> " · ${if (cap.amrapOverride) "AMRAP" else valText.toLiveNumberString()}" }.orEmpty()
                    "Principal: ${cap.weight.toLiveNumberString()} kg × ${cap.value.roundToInt()}$effortNote"
                } ?: "Principal: ${reportWeightText.ifBlank { plannedWeightGhost ?: "—" }} kg × ${reportValueText.ifBlank { "—" }}"
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = cardInset, vertical = 2.dp)
                        .testTag("guided-technique-inline-banner"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF2EEE6)),
                        )
                        Text(
                            text = guidedTitle,
                            style = TextStyle(
                                fontFamily = WizardFonts.body,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color(0xFFF2EEE6),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Omitir resto",
                            style = TextStyle(fontFamily = WizardFonts.body, fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                            color = WizardColors.textMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button) { guidedSkipAction[0]?.invoke() }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("guided-technique-finish"),
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = principalLine,
                        style = TextStyle(fontFamily = WizardFonts.body, fontSize = 10.sp),
                        color = WizardColors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (activeGuidedPhase is GuidedTechniquePhase.RestPauseCountdown) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Pausa · ${activeGuidedPhase.secondsLeft} s",
                                style = TextStyle(fontFamily = WizardFonts.display, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = Color(0xFFF2EEE6),
                            )
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = {
                                    (activeGuidedPhase.secondsLeft.toFloat() / activeRestPauseSeconds.coerceAtLeast(1).toFloat())
                                        .coerceIn(0f, 1f)
                                },
                                modifier = Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(999.dp)),
                                color = Color(0xFFF2EEE6),
                                trackColor = Color.White.copy(alpha = 0.12f),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.08f)),
                    )
                }
            }

            if (isTimeMode && timeModeClockFullscreen) {
                SetCardTimeModeFace(
                    running = timerRunning,
                    elapsedSeconds = timerElapsedSeconds,
                    remainingSeconds = timerRemainingSeconds,
                    plannedTargetSeconds = plannedTarget,
                    loadSummary = reportWeightText.takeIf { it.isNotBlank() }?.let { "Carga · $it kg" },
                    sessionAccentColor = sessionAccentColor,
                    enabled = !isFailedSet,
                    formatTime = { seconds -> formatTime(seconds) },
                    onTogglePause = { toggleSetTimer() },
                    onFinish = { finishSetTimer() },
                    onBackToSpecs = {
                        if (timerState.running) {
                            val now = clockNowMillis()
                            timerNowMs = now
                            timerState = timerState.stop(now, plannedTarget)
                            updateActiveValueText(timerState.seconds(now, plannedTarget).toString())
                        }
                        timeModeClockFullscreen = false
                    },
                    modifier = Modifier.weight(1f),
                )
            } else {
            val activeHeroWeightText = when (activeGuidedPhase) {
                is GuidedTechniquePhase.DropSet -> guidedDropWeightText
                is GuidedTechniquePhase.RestPauseCountdown,
                is GuidedTechniquePhase.RestPauseReps,
                -> guidedMainCapture?.weight?.takeIf { it > 0.0 }?.toLiveNumberString() ?: reportWeightText
                null -> reportWeightText
            }
            val activeHeroWeightGhost = if (activeGuidedPhase is GuidedTechniquePhase.DropSet) {
                activeGuidedPhase.suggestedWeight.toLiveNumberString()
            } else {
                plannedWeightGhost
            }
            val activeScheduledPlan = currentSet.takeIf { it.isInlineEditorScheduledTechnique() }?.scheduledTechniquePlan()
            val activeTechniqueTargetReps = resolveTechniqueFollowUpReps(
                currentSet = currentSet,
                resolvedPlannedUnitMode = resolvedPlannedUnitMode,
                activeGuidedPhase = activeGuidedPhase,
                activeRestReps = activeRestReps,
                scheduledPlan = activeScheduledPlan,
                scheduledPhaseIndex = scheduledPhaseIndex,
            )
            val activeHeroValueText = when (activeGuidedPhase) {
                is GuidedTechniquePhase.DropSet -> guidedDropRepsText
                is GuidedTechniquePhase.RestPauseCountdown,
                is GuidedTechniquePhase.RestPauseReps,
                -> guidedRestPauseRepsText
                null -> reportValueText
            }
            val activeHeroValueGhost = activeTechniqueTargetReps?.toString() ?: when (activeGuidedPhase) {
                is GuidedTechniquePhase.DropSet -> RestPausePlanDefaults.Reps.toString()
                is GuidedTechniquePhase.RestPauseCountdown,
                is GuidedTechniquePhase.RestPauseReps,
                -> activeRestReps.toString()
                null -> plannedValueGhost
            }
            val onHeroWeightChanged: (String) -> Unit = { next ->
                when (activeGuidedPhase) {
                    is GuidedTechniquePhase.DropSet -> guidedDropWeightText = next
                    is GuidedTechniquePhase.RestPauseCountdown,
                    is GuidedTechniquePhase.RestPauseReps,
                    -> Unit
                    null -> updateActiveWeightText(next)
                }
            }
            val onHeroValueChanged: (String) -> Unit = { next ->
                when (activeGuidedPhase) {
                    is GuidedTechniquePhase.DropSet -> guidedDropRepsText = next
                    is GuidedTechniquePhase.RestPauseCountdown,
                    is GuidedTechniquePhase.RestPauseReps,
                    -> guidedRestPauseRepsText = next
                    null -> updateActiveValueText(next)
                }
            }
            val heroKeyboardFields = when (activeGuidedPhase) {
                is GuidedTechniquePhase.DropSet -> listOf(
                    WorkoutKeyboardField(
                        label = "KG",
                        title = "Carga drop · kg",
                        initialValue = guidedDropWeightText.ifBlank { activeHeroWeightGhost.orEmpty() },
                        allowDecimal = true,
                        stepDelta = cardKeyboardStepKg,
                        kind = com.example.kpkn.domain.workout.LiveInputFieldKind.WEIGHT,
                    ),
                    WorkoutKeyboardField(
                        label = "REPS",
                        title = "Repeticiones drop",
                        initialValue = guidedDropRepsText,
                        allowDecimal = false,
                        kind = com.example.kpkn.domain.workout.LiveInputFieldKind.REPS,
                    ),
                )
                is GuidedTechniquePhase.RestPauseCountdown,
                is GuidedTechniquePhase.RestPauseReps,
                -> listOf(
                    WorkoutKeyboardField(
                        label = "REPS",
                        title = "Repeticiones tramo",
                        initialValue = guidedRestPauseRepsText,
                        allowDecimal = false,
                        kind = com.example.kpkn.domain.workout.LiveInputFieldKind.REPS,
                    ),
                )
                null -> cardKeyboardFields
            }
            val onHeroApplyFields: (List<String>) -> Unit = { values ->
                when (activeGuidedPhase) {
                    is GuidedTechniquePhase.DropSet -> {
                        guidedDropWeightText = values.getOrElse(0) { guidedDropWeightText }
                        guidedDropRepsText = values.getOrElse(1) { guidedDropRepsText }
                    }
                    is GuidedTechniquePhase.RestPauseCountdown,
                    is GuidedTechniquePhase.RestPauseReps,
                    -> {
                        guidedRestPauseRepsText = values.getOrElse(0) { guidedRestPauseRepsText }
                    }
                    null -> applyCardKeyboardFields(values)
                }
            }
            if (legacyModeLayout) {
                LegacyLoadHero(
                    plateHint = plateHint,
                    loadMode = loadMode,
                    cardInset = cardInset,
                    tightCard = tightCard,
                    roomExtra = roomExtra,
                    reportWeightText = activeHeroWeightText,
                    plannedWeightGhost = activeHeroWeightGhost,
                    exercise = exercise,
                    setIndex = setIndex,
                    currentSet = currentSet,
                    numericKeyboardTarget = numericKeyboardTarget,
                    onNumericKeyboardTargetChange = { numericKeyboardTarget = it },
                    cardKeyboardFields = heroKeyboardFields,
                    onApplyCardKeyboardFields = onHeroApplyFields,
                    onWeightKeyboardApplied = { typed ->
                        if (activeGuidedPhase == null) {
                            loadMode = loadModeAfterEnteredWeight(loadMode, typed)
                        }
                        onHeroWeightChanged(typed)
                    },
                    equipmentInventory = equipmentInventory,
                    customLoadStepKg = customLoadStepKg,
                    onCustomLoadStepChange = onCustomLoadStepChange,
                    onUpdateActiveWeightText = onHeroWeightChanged,
                    bodyWeightText = bodyWeightText,
                    liveMode = liveMode,
                    rmValues = rmValues,
                    ghostSet = ghostSet,
                    thisSessionPreviousSet = thisSessionPreviousSet,
                    thisSessionPreviousSetLabel = thisSessionPreviousSetLabel,
                    onOpenLoadModeMenu = { loadModeMenuExpanded = true },
                    onSwitchToLastre = { selectLiveLoadMode(LoadModeV2.LASTRE) },
                    rmSheetOpen = rmSheetOpen,
                    onRmSheetOpenChange = { rmSheetOpen = it },
                    onShowHistory = onShowHistory,
                    onRmWeightEntered = { typed ->
                        loadMode = loadModeAfterEnteredWeight(loadMode, typed)
                        updateActiveWeightText(typed)
                        val weight = typed.replace(',', '.').toDoubleOrNull()
                        val reference = rmValues.loadReference
                        if (weight != null && weight.isFinite() && weight > 0 && reference != null) rmPercent = weight / reference * 100
                    },
                    onApplyRmPercent = { next -> applyRmPercent(next) },
                    onEstimatedReps = { reps ->
                        val percentOfRm = estimatePercent1RM(reps)
                        val next = if (rmValues.usesTrainingMax && rmValues.oneRm != null && rmValues.trainingMax != null) {
                            percentOfRm * rmValues.oneRm / rmValues.trainingMax
                        } else {
                            percentOfRm
                        }
                        applyRmPercent(next)
                    },
                    onRmReferenceChanged = { reference ->
                        rmReference = reference
                        liveRmValues(exercise, currentSet, rmPercent, reference, roundStepKg = resolvedLoadStepKg).weight?.let { updateActiveWeightText(it.toLiveNumberString()) }
                    },
                    prLabel = exercise.prFor1RM?.takeIf { rmReference == pristineRmReference }?.let {
                        "PR: ${it.weight.toLiveNumberString()} kg × ${it.reps}"
                    },
                    modeButton = renderModeLoadButton,
                    resolvedLoadStepKg = resolvedLoadStepKg,
                    previousSessionLoadHint = thisSessionPreviousWorkingWeight,
                    preferredInputDockMode = preferredInputDockMode,
                    onPreferredInputDockModeChange = onPreferredInputDockModeChange,
                    isDownwardAdjustment = resolvedWeightSuggestion?.isDownwardAdjustment == true,
                    hasManualWeightOverride = hasManualWeightOverride,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (legacyModeLayout) Modifier.weight(1f).padding(start = cardInset, end = cardInset, top = roomExtra * .08f, bottom = roomExtra * .2f) else Modifier.weight(1f)),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                    val roomyStepper = supportsIndependentSides || exercise.isInSuperset()

                    // Misma ruta de video por chip/menu que en el diseno nuevo, sin fila duplicada.
                    // Sin aire propio arriba: el cuerpo reparte el sobrante entre los bloques (`.lv-body` space-between).
                    ValueStepperBlock(
                        exercise = exercise,
                        setIndex = setIndex,
                        sideKey = sideKey,
                        supportsIndependentSides = supportsIndependentSides,
                        selectedSide = selectedSide,
                        leftValueGhost = if (activeGuidedPhase != null || activeTechniqueTargetReps != null) activeHeroValueGhost else leftValueGhost,
                        rightValueGhost = if (activeGuidedPhase != null || activeTechniqueTargetReps != null) activeHeroValueGhost else rightValueGhost,
                        plannedValueGhost = activeHeroValueGhost,
                        reportValueText = activeHeroValueText,
                        isFailedSet = isFailedSet,
                        isAmrap = isAmrap && activeGuidedPhase == null,
                        amrapMinimumReps = amrapMinimumReps,
                        plannedRepRange = if (activeTechniqueTargetReps != null) null else plannedRepRange,
                        plannedTarget = activeTechniqueTargetReps ?: plannedTarget,
                        currentSet = currentSet,
                        legacyModeLayout = legacyModeLayout,
                        resolvedPlannedUnitMode = resolvedPlannedUnitMode,
                        isTimeMode = isTimeMode,
                        timerRunning = timerRunning,
                        timerElapsedSeconds = timerElapsedSeconds,
                        timerRemainingSeconds = timerRemainingSeconds,
                        roomyStepper = roomyStepper,
                        sessionAccentColor = sessionAccentColor,
                        videoAnalysis = videoAnalysis,
                        onShowDetails = { showFeedbackExtrasPopup = true },
                        onDismissDetails = { showFeedbackExtrasPopup = false },
                        onApplyVideoResult = { result ->
                            if (sessionCompletedSet == null && resolvedPlannedUnitMode == UnitModeV2.REPS && !isFailedSet) {
                                onHeroValueChanged(result.reps.toString())
                                repsWheelCenterIndex.intValue = result.reps
                                // El centro viejo no puede sobrescribir el borrador tras «Usar».
                                repsInputGeneration++
                                if (result.partialConfidence != CountConfidence.BAJA) {
                                    partialSets = listOf(result.partials.coerceAtLeast(0))
                                    showPartialsMode = result.partials > 0
                                }
                                // El ROM que midió el análisis se escribe en el mismo campo que el slider y la voz.
                                if (tracksRom) result.romPercent?.let { romValue = it.coerceIn(0, DEFAULT_ROM_PERCENT) }
                            }
                        },
                        onVideoCorrect = onVideoCorrect,
                        onVideoMarkFailure = {
                            if (sessionCompletedSet != null) onVideoMarkFailure()
                            else effortScale.items.indexOfFirst { it.isFailure }.takeIf { it >= 0 }?.let { onEffortSelected(it) }
                        },
                        onOpenAnalysis = onOpenAnalysis,
                        onRetryAnalysis = onRetryAnalysis,
                        onToggleTimer = { toggleSetTimer() },
                        cardKeyboardFields = heroKeyboardFields,
                        onApplyCardKeyboardFields = onHeroApplyFields,
                        onUpdateActiveValueText = { value -> onHeroValueChanged(value) },
                        onManualTimeEntered = { seconds ->
                            if (!timerState.running) {
                                timerState = LiveSetClockState(accumulatedMs = seconds * 1_000L)
                                timerNowMs = clockNowMillis()
                            }
                        },
                        onUpdateRepsWheelCenter = { repsWheelCenterIndex.intValue = it },
                        numericKeyboardTarget = numericKeyboardTarget,
                        onNumericKeyboardTargetChange = { numericKeyboardTarget = it },
                        hapticFeedbackEnabled = hapticFeedbackEnabled,
                        reducedMotion = reducedMotion,
                        detailSheetHost = renderSetDetailSheetHost,
                        preferredInputDockMode = preferredInputDockMode,
                        onPreferredInputDockModeChange = onPreferredInputDockModeChange,
                        modifier = Modifier.fillMaxWidth().padding(top = roomExtra * .1f)
                            .voiceFlightTarget(voiceFieldTargetKey(exercise.id, setIndex, VoiceFlightField.QUANTITY)),
                    )
                    if (activeGuidedPhase == null) {
                        EffortBlock(
                            effortScale = effortScale,
                            selectedIndex = effortIndex,
                            onSelect = { index -> onEffortSelected(index) },
                            compact = tightCard,
                            exerciseId = exercise.id,
                            setIndex = setIndex,
                            hapticFeedbackEnabled = hapticFeedbackEnabled,
                            animate = effortAnimate && effortFireSecondsOverride == null,
                            onClear = {
                                effortIndex = null
                                intensityText = ""
                                reachedFailure = false
                            },
                            onSwitchScale = if (sessionCompletedSet == null) {
                                { newScale ->
                                    reportedIntensityMode = newScale
                                    effortIndex = null
                                    intensityText = ""
                                    reachedFailure = false
                                    onEffortMetricOverrideChange?.invoke(newScale)
                                }
                            } else null,
                        )
                    }
                    if (availableSubTags.isNotEmpty() || activeSubTagIds.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val pillItems = if (availableSubTags.isNotEmpty()) {
                                availableSubTags.map { sub -> Triple(sub.id, sub.name, sub.id in activeSubTagIds) }
                            } else {
                                activeSubTagIds.map { subId -> Triple(subId, subId, true) }
                            }
                            pillItems.forEach { (subId, label, isSelected) ->
                                val bg = if (isSelected) com.example.kpkn.screens.onboarding.design.WizardColors.text else com.example.kpkn.ui.design.KpknSurface.inset
                                val ink = if (isSelected) com.example.kpkn.screens.onboarding.design.WizardColors.ctaContent else com.example.kpkn.screens.onboarding.design.WizardColors.text
                                Box(
                                    modifier = Modifier
                                        .height(26.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(bg, RoundedCornerShape(999.dp))
                                        .then(
                                            if (isSelected) Modifier else Modifier.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(999.dp))
                                        )
                                        .semantics { selected = isSelected }
                                        .clickable(
                                            enabled = onToggleSubTag != null,
                                            role = Role.Checkbox,
                                            onClick = { onToggleSubTag?.invoke(subId) },
                                        )
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = TextStyle(
                                            fontFamily = com.example.kpkn.screens.onboarding.design.WizardFonts.body,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    if (activeGuidedPhase == null) {
                        LegacyDetailRow(
                            partials = partialSets.sum().coerceAtLeast(0),
                            romValue = romValue,
                            onRomChange = { updateRomSliderValue(it) },
                            assistedReps = assistedRepsValue,
                            tightCard = tightCard,
                            quantityError = quantityError,
                            effortHintVisible = effortHintVisible,
                            hasChosenReportedEffort = hasChosenReportedEffort,
                            reducedMotion = reducedMotion,
                            hapticFeedbackEnabled = hapticFeedbackEnabled,
                            onOpenDetails = { showFeedbackExtrasPopup = true },
                            detailSheetHost = renderSetDetailSheetHost,
                            plannedRom = currentSet.plannedRom ?: exercise.plannedRom,
                            recordedRomTarget = recordedRomTarget,
                            onRecordedRomTargetChange = { updateRecordedRomTarget(it) },
                        )
                    }
                    modeResultContent?.invoke(liveMode)
                }
            }



            if (showAmrapSheet) {
                AmrapConfigSheet(
                    plannedMinReps = amrapMinimumReps,
                    plannedTargetName = if (isTimeMode) "s" else "reps",
                    initialReachFailure = amrapReachFailure,
                    initialReserveReps = amrapReserveReps,
                    onApply = { minReps, reachFailure, reserveReps ->
                        isAmrap = true
                        amrapMinimumReps = minReps
                        amrapReachFailure = reachFailure
                        amrapReserveReps = reserveReps
                        if (minReps != null) updateActiveValueText(minReps.toString())
                        showAmrapSheet = false
                    },
                    onDismiss = { showAmrapSheet = false },
                )
            }

            val partialRepsTotal = if (showPartialsMode) {
                partialSets.sum().coerceAtLeast(0)
            } else {
                0
            }

            val activeInitialWeight = if (supportsIndependentSides) {
                if (selectedSide == "left") targetLeftWeight else targetRightWeight
            } else {
                defaultWeight
            }
            val activeInitialValue = if (supportsIndependentSides) {
                if (selectedSide == "left") {
                    initialTechniqueValue ?: if (initialValueGhost == "0") "0" else leftValueGhost
                } else {
                    initialTechniqueValue ?: if (initialValueGhost == "0") "0" else rightValueGhost
                }
            } else {
                initialTechniqueValue ?: defaultValue.ifBlank { initialValueGhost }
            }
            // LV8: la serie empieza sin esfuerzo marcado; solo una serie ya registrada trae el suyo.
            val initialIntensityForDraft = sessionCompletedSet?.let {
                it.actualIntensityValue?.toLiveNumberString() ?: it.rpe?.toLiveNumberString()
            }.orEmpty()
            val plannedDropCountForDraft = currentSet.plannedIntensityTechniques
                .firstOrNull { it.type == TechniqueType.DROP_SET }
                ?.params?.get("count")?.toIntOrNull()
                ?: currentSet.dropSets.size
            val liveDropCountForDraft = if (dropSetEnabled) dropSets.size else 0
            val scheduledPlanForDraft = currentSet.takeIf { it.isInlineEditorScheduledTechnique() }
                ?.scheduledTechniquePlan()
            val guidedProgressCoordinates = when (val phase = guidedPhase) {
                is GuidedTechniquePhase.DropSet -> Triple(WorkoutTechniqueDraftKind.GUIDED_DROP, phase.index, phase.total)
                is GuidedTechniquePhase.RestPauseCountdown -> Triple(
                    WorkoutTechniqueDraftKind.GUIDED_REST_PAUSE,
                    phase.index,
                    phase.total,
                )
                is GuidedTechniquePhase.RestPauseReps -> Triple(
                    WorkoutTechniqueDraftKind.GUIDED_REST_PAUSE,
                    phase.index,
                    phase.total,
                )
                null -> null
            }
            val techniqueProgressForDraft = when {
                scheduledPlanForDraft != null && scheduledMainCapture != null -> WorkoutTechniqueProgressDraft(
                    kind = if (scheduledPlanForDraft.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET) {
                        WorkoutTechniqueDraftKind.SCHEDULED_DROP
                    } else {
                        WorkoutTechniqueDraftKind.SCHEDULED_REST_PAUSE
                    },
                    phaseIndex = scheduledPhaseIndex,
                    phaseCount = scheduledPlanForDraft.phaseCount,
                    mainCapture = scheduledMainCapture?.toDurableDraft(),
                    dropRows = scheduledDropDrafts.map { DropSetData(weight = it.weight, reps = it.reps) },
                    restPauseRows = scheduledRestPauseDrafts,
                    dropWeightText = reportWeightText.takeIf { scheduledAwaitingCommit },
                    dropRepsText = reportValueText.takeIf { scheduledAwaitingCommit },
                    restPauseRepsText = reportValueText.takeIf { scheduledAwaitingCommit },
                    restRemainingSeconds = scheduledRestRemainingSeconds.takeIf { it > 0 },
                    restDeadlineElapsedMs = techniqueRestDeadline,
                    restDeadlineBootCount = liveBootCount,
                    awaitingCommit = scheduledAwaitingCommit,
                )
                guidedProgressCoordinates != null && guidedMainCapture != null -> WorkoutTechniqueProgressDraft(
                    kind = guidedProgressCoordinates.first,
                    phaseIndex = guidedProgressCoordinates.second,
                    phaseCount = guidedProgressCoordinates.third,
                    mainCapture = guidedMainCapture?.toDurableDraft(),
                    dropRows = guidedDropDrafts.map { DropSetData(weight = it.weight, reps = it.reps) },
                    restPauseRows = guidedRestPauseDrafts,
                    dropWeightText = guidedDropWeightText,
                    dropRepsText = guidedDropRepsText,
                    restPauseRepsText = guidedRestPauseRepsText,
                    restRemainingSeconds = (guidedPhase as? GuidedTechniquePhase.RestPauseCountdown)?.secondsLeft,
                    restDeadlineElapsedMs = techniqueRestDeadline,
                    restDeadlineBootCount = liveBootCount,
                    awaitingCommit = guidedAwaitingCommit,
                    commitDropRows = guidedCommitDropOverride?.map { DropSetData(weight = it.weight, reps = it.reps) },
                    commitRestPauseRows = guidedCommitRestPauseOverride,
                )
                else -> null
            }

            fun publishTechniqueProgressDraft(progress: WorkoutTechniqueProgressDraft) {
                val base = restoredDraft ?: WorkoutSetDraft()
                onDraftChange(
                    base.copy(
                        weightText = reportWeightText,
                        weightManuallyFixed = hasManualWeightOverride,
                        valueText = reportValueText,
                        intensityText = intensityText,
                        loadMode = loadMode,
                        selectedSide = if (supportsIndependentSides) selectedSide else null,
                        partialReps = partialRepsTotal.takeIf { it > 0 },
                        reachedFailure = reachedFailure,
                        dropSetCount = liveDropCountForDraft.takeIf { it > 0 },
                        amrapOverride = isAmrap.takeIf { it != plannedAmrap },
                        amrapMinimumReps = amrapMinimumReps,
                        amrapMinimumOverridden = true,
                        amrapReachFailure = amrapReachFailure,
                        amrapReserveReps = amrapReserveReps,
                        rom = romValue,
                        assistedReps = assistedRepsValue.takeIf { it > 0 },
                        notes = setNoteText.trim().takeIf { it.isNotEmpty() },
                        rmReference1RM = rmReference.takeIf { liveMode == LiveSetCardMode.RM },
                        rmPercent = rmPercent.takeIf { liveMode == LiveSetCardMode.RM },
                        timedSetAccumulatedMs = timerState.accumulatedMs,
                        timedSetStartedAtElapsedMs = timerState.startedAtMs,
                        timedSetBootCount = liveBootCount,
                        effortMode = reportedIntensityMode,
                        voiceFields = base.voiceFields,
                        techniqueProgress = progress,
                        isDirty = true,
                        updatedAtMs = System.currentTimeMillis(),
                    ),
                    if (supportsIndependentSides) selectedSide else null,
                )
            }

            LaunchedEffect(
                isActivePage,
                sessionCompletedSet,
                rmReference,
                rmPercent,
                reportWeightText,
                hasManualWeightOverride,
                reportValueText,
                intensityText,
                reportedIntensityMode,
                loadMode,
                selectedSide,
                reachedFailure,
                partialRepsTotal,
                romValue,
                recordedRomTarget,
                assistedRepsValue,
                setNoteText,
                dropSetEnabled,
                dropSets.size,
                scheduledPhaseIndex,
                scheduledMainCapture,
                scheduledDropDrafts,
                scheduledRestPauseDrafts,
                scheduledAwaitingCommit,
                guidedMainCapture,
                guidedDropDrafts,
                guidedRestPauseDrafts,
                guidedDropWeightText,
                guidedDropRepsText,
                guidedRestPauseRepsText,
                guidedAwaitingCommit,
                guidedCommitDropOverride,
                guidedCommitRestPauseOverride,
                guidedProgressCoordinates,
                isRecordSubmissionPending,
                timerState,
            ) {
                if (!isActivePage || isRecordSubmissionPending) return@LaunchedEffect
                val initialLoadMode = resolveEffectiveLoadMode(
                    draftLoadMode = restoredDraft?.loadMode,
                    persistedLoadMode = persistedLoadMode,
                    plannedLoadMode = currentSet.loadModeV2,
                    defaultCatalogMode = inferDefaultLoadModeFromCatalog(exercise),
                )
                val initialFailure = sessionCompletedSet?.isFailure == true
                val initialSide = lockedSide ?: "left"
                val isDirty = (liveMode == LiveSetCardMode.RM && (rmReference != pristineRmReference || rmPercent != pristineRmPercent)) ||
                    techniqueProgressForDraft != null ||
                    reportWeightText != activeInitialWeight ||
                    reportValueText != activeInitialValue ||
                    intensityText != initialIntensityForDraft ||
                    loadMode != initialLoadMode ||
                    reachedFailure != initialFailure ||
                    isAmrap != (initialAmrapActive) ||
                    amrapMinimumReps != initialAmrapMinimumReps ||
                    amrapReachFailure != (restoredDraft?.amrapReachFailure ?: defaultAmrapReachFailure) ||
                    amrapReserveReps != restoredDraft?.amrapReserveReps ||
                    partialRepsTotal != (restoredDraft?.partialReps ?: 0) ||
                    (supportsIndependentSides && selectedSide != initialSide) ||
                    romValue != pristineRomValue ||
                    recordedRomTarget != pristineRecordedRomTarget ||
                    assistedRepsValue != (restoredDraft?.assistedReps ?: 0) ||
                    setNoteText.trim() != (restoredDraft?.notes.orEmpty()) ||
                    liveDropCountForDraft != (restoredDraft?.dropSetCount ?: plannedDropCountForDraft)
                // Un parche persistido con el mismo id puede coincidir por completo con el estado
                // restaurado. También publicamos ese borrador limpio para sustituir el anterior.
                if (isDirty || restoredDraft != null || sessionCompletedSet != null || liveMode == LiveSetCardMode.SOLO_RPE) {
                    val draftEffortScale = com.example.kpkn.screens.workout.sanitizeEffortMode(
                        reportedIntensityMode,
                        preferredEffortFallback,
                    )
                    onDraftChange(
                        WorkoutSetDraft(
                            weightText = reportWeightText,
                            weightManuallyFixed = hasManualWeightOverride,
                            valueText = reportValueText,
                            intensityText = intensityText,
                            effortMode = draftEffortScale,
                            loadMode = loadMode,
                            selectedSide = if (supportsIndependentSides) selectedSide else null,
                            partialReps = partialRepsTotal.takeIf { it > 0 },
                            reachedFailure = reachedFailure,
                            dropSetCount = liveDropCountForDraft.takeIf { it > 0 },
                            amrapOverride = isAmrap.takeIf { it != plannedAmrap },
                            amrapMinimumReps = amrapMinimumReps,
                        amrapMinimumOverridden = true,
                            amrapReachFailure = amrapReachFailure,
                            amrapReserveReps = amrapReserveReps,
                            isDirty = isDirty,
                            rom = romValue,
                            recordedRomTarget = recordedRomTarget,
                            assistedReps = assistedRepsValue.takeIf { it > 0 },
                            notes = setNoteText.trim().takeIf { it.isNotEmpty() },
                            techniqueProgress = techniqueProgressForDraft,
                            rmReference1RM = rmReference.takeIf { liveMode == LiveSetCardMode.RM },
                            rmPercent = rmPercent.takeIf { liveMode == LiveSetCardMode.RM },
                            timedSetAccumulatedMs = timerState.accumulatedMs,
                            timedSetStartedAtElapsedMs = timerState.startedAtMs,
                            timedSetBootCount = liveBootCount,
                        ),
                        if (supportsIndependentSides) selectedSide else null,
                    )
                }
            }

            val effectiveEffortScale = com.example.kpkn.screens.workout.sanitizeEffortMode(
                reportedIntensityMode,
                preferredEffortFallback,
            )
            val effectiveFailure = reachedFailure || (isAmrap && amrapReachFailure)
            val effectiveRir = if (!effectiveFailure && effectiveEffortScale == IntensityMode.RIR) {
                chosenEffortValue?.toInt() ?: amrapReserveReps
            } else null
            val effectiveIntensityValue = if (effectiveFailure) {
                10.0
            } else {
                chosenEffortValue ?: amrapReserveReps?.toDouble()
            }
            val advanced = SetAdvancedFeedback(
                // El fallo en una escala RIR no es «RIR 10»: el fallo se guarda como fallo, sin reserva (LV8).
                rir = effectiveRir,
                reachedFailure = effectiveFailure,
                isFailedSet = isFailedSet,
                executionError = isExecutionError,
                failureReason = if (isFailedSet) failedSetReason.ifBlank { "Serie marcada como fallida" } else null,
                isPartial = partialRepsTotal > 0,
                partialReps = partialRepsTotal.takeIf { it > 0 },
                dropSets = if (dropSetEnabled) {
                    dropSets.filter { it.weight > 0 && it.reps > 0 }.map { DropSetData(weight = it.weight, reps = it.reps) }
                } else {
                    emptyList()
                },
                restPauses = if (restPauseEnabled) {
                    restPauseSets.filter { it.reps > 0 }.map { it.copy(restTime = it.restTime.coerceAtLeast(0)) }
                } else {
                    emptyList()
                },
                isWarmup = false,
                actualIntensityMode = if (effectiveFailure) IntensityMode.FAILURE else effectiveEffortScale,
                actualIntensityValue = effectiveIntensityValue,
                amrapOverride = isAmrap.takeIf { it != plannedAmrap },
                amrapMinimumReps = amrapMinimumReps,
                amrapMinimumOverridden = true,
                intensityAdjusted = intensityTouched || reachedFailure || isAmrap,
                timerElapsedSeconds = if (isTimeMode) parseLiveDurationSeconds(reportValueText) else null,
                timerTargetSeconds = if (isTimeMode) plannedTarget else null,
                rom = romValue,
                recordedRomTarget = recordedRomTarget,
                assistedReps = assistedRepsValue.takeIf { it > 0 },
                notes = setNoteText.trim().takeIf { it.isNotEmpty() },
            )

            fun submitRecord(
                recordLoadMode: LoadModeV2,
                recordUnitMode: UnitModeV2,
                recordWeight: Double,
                recordValue: Double,
                recordIntensity: Double?,
                recordAdvanced: SetAdvancedFeedback,
                recordAmrapOverride: Boolean,
                recordBodyWeight: Double?,
                recordSide: String?,
                onCommitted: () -> Unit,
            ) {
                if (isRecordSubmissionPending) return
                isRecordSubmissionPending = true
                onRecordV2(
                    recordLoadMode,
                    recordUnitMode,
                    recordWeight,
                    recordValue,
                    recordIntensity,
                    recordAdvanced,
                    recordAmrapOverride,
                    recordBodyWeight,
                    recordSide,
                ) { result ->
                    isRecordSubmissionPending = false
                    if (result.succeeded) onCommitted()
                }
            }

            fun submitOpenTechnique(
                capture: GuidedMainCapture,
                progress: WorkoutTechniqueProgressDraft,
                onCommitted: () -> Unit,
            ) {
                val durable = progress.copy(mainCapture = capture.toDurableDraft())
                submitRecord(capture.loadMode, capture.unitMode, capture.weight, capture.value,
                    capture.intensity, (capture.mainFeedback ?: advanced).copy(
                        dropSets = durable.dropRows.orEmpty(), restPauses = durable.restPauseRows.orEmpty(),
                        techniqueStatus = com.example.kpkn.data.models.RecordedTechniqueStatus.OPEN,
                        techniqueProgress = durable),
                    capture.amrapOverride, capture.bodyWeight, capture.side, onCommitted)
            }

            fun submitScheduledRecord(
                capture: GuidedMainCapture,
                dropRows: List<DropSetEntry>,
                restRows: List<RestPauseData>,
                completion: com.example.kpkn.data.models.RecordedTechniqueStatus = if (dropRows.isEmpty() && restRows.isEmpty()) com.example.kpkn.data.models.RecordedTechniqueStatus.SKIPPED else com.example.kpkn.data.models.RecordedTechniqueStatus.COMPLETED,
            ) {
                val plan = scheduledPlanForDraft ?: return
                val kind = if (plan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET) {
                    WorkoutTechniqueDraftKind.SCHEDULED_DROP
                } else {
                    WorkoutTechniqueDraftKind.SCHEDULED_REST_PAUSE
                }
                val retryProgress = WorkoutTechniqueProgressDraft(
                    kind = kind,
                    phaseIndex = plan.phaseCount,
                    phaseCount = plan.phaseCount,
                    mainCapture = capture.toDurableDraft(),
                    dropRows = dropRows.map { DropSetData(weight = it.weight, reps = it.reps) },
                    restPauseRows = restRows,
                    dropWeightText = reportWeightText,
                    dropRepsText = reportValueText,
                    restPauseRepsText = reportValueText,
                    awaitingCommit = true,
                )
                // updateSetDraft is synchronous; record() flushes this exact
                // snapshot before it attempts the completed-set transaction.
                publishTechniqueProgressDraft(retryProgress)
                scheduledDropDrafts = dropRows
                scheduledRestPauseDrafts = restRows
                scheduledPhaseIndex = plan.phaseCount
                scheduledAwaitingCommit = true
                scheduledRestRemainingSeconds = 0
                val recordAdvanced = (capture.mainFeedback ?: advanced).copy(
                    dropSets = retryProgress.dropRows.orEmpty(),
                    restPauses = retryProgress.restPauseRows.orEmpty(),
                    techniqueStatus = completion,
                )
                submitRecord(
                    capture.loadMode,
                    capture.unitMode,
                    capture.weight,
                    capture.value,
                    capture.intensity,
                    recordAdvanced,
                    capture.amrapOverride,
                    capture.bodyWeight,
                    capture.side,
                ) {
                    scheduledPhaseIndex = 0
                    scheduledMainCapture = null
                    scheduledDropDrafts = emptyList()
                    scheduledRestPauseDrafts = emptyList()
                    scheduledAwaitingCommit = false
                    scheduledRestRemainingSeconds = 0
                    if (supportsIndependentSides && !sideLocked) {
                        resetEffortForNextSide()
                        selectSide(if (selectedSide == "left") "right" else "left")
                    }
                }
            }

            fun commitCapturedRecord(
                capture: GuidedMainCapture,
                dropOverride: List<DropSetData>,
                restOverride: List<RestPauseData>,
            ) {
                if (isRecordSubmissionPending) return
                val payload = (capture.mainFeedback ?: advanced).copy(
                    techniqueStatus = if (dropOverride.isEmpty() && restOverride.isEmpty()) com.example.kpkn.data.models.RecordedTechniqueStatus.SKIPPED else com.example.kpkn.data.models.RecordedTechniqueStatus.COMPLETED,
                    dropSets = dropOverride,
                    restPauses = restOverride,
                )
                val pendingPhase = guidedPhase
                val retryProgress = when {
                    pendingPhase is GuidedTechniquePhase.DropSet ->
                        WorkoutTechniqueProgressDraft(
                            kind = WorkoutTechniqueDraftKind.GUIDED_DROP,
                            phaseIndex = pendingPhase.index,
                            phaseCount = pendingPhase.total,
                            mainCapture = capture.toDurableDraft(),
                            dropRows = (dropOverride.takeIf { it.isNotEmpty() }
                                ?: guidedDropDrafts.map { DropSetData(weight = it.weight, reps = it.reps) }),
                            restPauseRows = guidedRestPauseDrafts,
                            dropWeightText = guidedDropWeightText,
                            dropRepsText = guidedDropRepsText,
                            awaitingCommit = true,
                            commitDropRows = dropOverride,
                            commitRestPauseRows = restOverride,
                        )
                    pendingPhase is GuidedTechniquePhase.RestPauseCountdown ->
                        WorkoutTechniqueProgressDraft(
                            kind = WorkoutTechniqueDraftKind.GUIDED_REST_PAUSE,
                            phaseIndex = pendingPhase.index,
                            phaseCount = pendingPhase.total,
                            mainCapture = capture.toDurableDraft(),
                            dropRows = guidedDropDrafts.map { DropSetData(weight = it.weight, reps = it.reps) },
                            restPauseRows = guidedRestPauseDrafts,
                            restPauseRepsText = guidedRestPauseRepsText,
                            restRemainingSeconds = pendingPhase.secondsLeft,
                            awaitingCommit = true,
                            commitDropRows = dropOverride,
                            commitRestPauseRows = restOverride,
                        )
                    pendingPhase is GuidedTechniquePhase.RestPauseReps ->
                        WorkoutTechniqueProgressDraft(
                            kind = WorkoutTechniqueDraftKind.GUIDED_REST_PAUSE,
                            phaseIndex = pendingPhase.index,
                            phaseCount = pendingPhase.total,
                            mainCapture = capture.toDurableDraft(),
                            dropRows = guidedDropDrafts.map { DropSetData(weight = it.weight, reps = it.reps) },
                            restPauseRows = restOverride.takeIf { it.isNotEmpty() } ?: guidedRestPauseDrafts,
                            restPauseRepsText = guidedRestPauseRepsText,
                            awaitingCommit = true,
                            commitDropRows = dropOverride,
                            commitRestPauseRows = restOverride,
                        )
                    else -> techniqueProgressForDraft
                }
                if (retryProgress != null) {
                    guidedAwaitingCommit = retryProgress.awaitingCommit == true
                    guidedCommitDropOverride = retryProgress.commitDropRows
                        ?.map { DropSetEntry(weight = it.weight, reps = it.reps) }
                    guidedCommitRestPauseOverride = retryProgress.commitRestPauseRows
                    publishTechniqueProgressDraft(retryProgress)
                }
                submitRecord(
                    capture.loadMode,
                    capture.unitMode,
                    capture.weight,
                    capture.value,
                    capture.intensity,
                    payload,
                    capture.amrapOverride,
                    capture.bodyWeight,
                    capture.side,
                ) {
                    guidedPhase = null
                    guidedMainCapture = null
                    guidedDropDrafts = emptyList()
                    guidedRestPauseDrafts = emptyList()
                    guidedAwaitingCommit = false
                    guidedCommitDropOverride = null
                    guidedCommitRestPauseOverride = null
                    if (dropOverride.isNotEmpty()) {
                        dropSetEnabled = true
                        dropSets = dropOverride.map { DropSetEntry(weight = it.weight, reps = it.reps) }
                    }
                    if (restOverride.isNotEmpty()) {
                        restPauseEnabled = true
                        restPauseSets = restOverride
                    }
                    if (supportsIndependentSides && !sideLocked) {
                        resetEffortForNextSide()
                        selectSide(if (selectedSide == "left") "right" else "left")
                    }
                }
            }

            guidedSkipAction[0] = {
                val scheduled = scheduledMainCapture
                if (scheduled != null) {
                    submitScheduledRecord(scheduled, scheduledDropDrafts, scheduledRestPauseDrafts,
                        if (scheduledDropDrafts.isEmpty() && scheduledRestPauseDrafts.isEmpty())
                            com.example.kpkn.data.models.RecordedTechniqueStatus.SKIPPED
                        else com.example.kpkn.data.models.RecordedTechniqueStatus.COMPLETED)
                } else {
                    guidedMainCapture?.let { capture -> commitCapturedRecord(capture,
                        guidedDropDrafts.map { DropSetData(it.weight, it.reps) }, guidedRestPauseDrafts) }
                }
            }

            fun dropProgress(index: Int, total: Int, capture: GuidedMainCapture, guide: PlannedTechniqueGuide,
                rows: List<DropSetEntry> = emptyList()): WorkoutTechniqueProgressDraft = WorkoutTechniqueProgressDraft(
                kind = WorkoutTechniqueDraftKind.GUIDED_DROP, phaseIndex = index, phaseCount = total,
                dropRows = rows.map { DropSetData(it.weight, it.reps) },
                dropWeightText = suggestDropWeightForThreeReps(capture.weight, capture.value.roundToInt(), index, guide.dropPcts, capture.loadMode, resolvedLoadStepKg).toLiveNumberString(),
                dropRepsText = RestPausePlanDefaults.Reps.toString())

            fun beginDropPhase(index: Int, total: Int, capture: GuidedMainCapture, guide: PlannedTechniqueGuide) {
                val suggested = suggestDropWeightForThreeReps(
                    mainWeight = capture.weight,
                    mainReps = capture.value.roundToInt(),
                    dropIndex = index,
                    dropPcts = guide.dropPcts,
                    loadMode = capture.loadMode,
                    stepKg = resolvedLoadStepKg,
                )
                guidedDropWeightText = suggested.toLiveNumberString()
                guidedDropRepsText = RestPausePlanDefaults.Reps.toString()
                guidedPhase = GuidedTechniquePhase.DropSet(
                    index = index,
                    total = total,
                    suggestedWeight = suggested,
                )
            }

            fun beginRestPauseCountdown(index: Int, total: Int) {
                techniqueRestDeadline = clockNowMillis() + activeRestPauseSeconds * 1_000L
                guidedPhase = GuidedTechniquePhase.RestPauseCountdown(
                    index = index,
                    total = total,
                    secondsLeft = activeRestPauseSeconds,
                )
            }

            val techniqueCtaLabel = resolveTechniqueCtaLabel(
                currentSet = currentSet,
                sessionCompletedSet = sessionCompletedSet,
                showAmrapResult = showAmrapResult,
                activeGuidedPhase = guidedPhase.takeIf { scheduledPlanForDraft == null },
                scheduledPlan = scheduledPlanForDraft,
                scheduledMainCapturePresent = scheduledMainCapture != null,
                scheduledPhaseIndex = scheduledPhaseIndex,
            )
            val inActiveTechniqueFollowUp = (scheduledPlanForDraft != null && scheduledMainCapture != null) ||
                (guidedPhase != null && scheduledPlanForDraft == null)
            SideEffect {
                if (isActivePage) {
                    recordFabHolder?.isUpdateMode = sessionCompletedSet != null && !showAmrapResult && !inActiveTechniqueFollowUp
                    if (techniqueCtaLabel != null) {
                        recordFabHolder?.bindLabel(recordActionInstanceOwner, techniqueCtaLabel)
                    } else {
                        recordFabHolder?.clearLabel(recordActionInstanceOwner)
                    }
                } else {
                    recordFabHolder?.clearLabel(recordActionInstanceOwner)
                }
            }

            SideEffect {
                if (isActivePage) {
                    val pageKey = recordActionPageKey
                        ?: "${exercise.id}:$setIndex:${if (supportsIndependentSides) lockedSide ?: selectedSide else "B"}"
                    recordActionHolder.bind(
                        scopeOwner = recordActionScopeOwner ?: recordActionHolder,
                        instanceOwner = recordActionInstanceOwner,
                        stepKey = WorkoutStepRules.workingStepKey(
                            exercise.id,
                            setIndex,
                            (lockedSide ?: selectedSide).takeIf { supportsIndependentSides },
                        ),
                        pageKey = pageKey,
                        action = label@{
                        if (isRecordSubmissionPending) return@label
                        // A stale manual phase must never win over a scheduled
                        // editor plan (for example after replacing a set
                        // while its old guided sheet was open).  The visual
                        // guard hides that panel; this action guard clears its
                        // route as well.
                        val scheduledPlanForAction = currentSet
                            .takeIf { it.isInlineEditorScheduledTechnique() }
                            ?.scheduledTechniquePlan()
                        val phase = guidedPhase.takeIf { scheduledPlanForAction == null }
                        if (guidedAwaitingCommit && scheduledPlanForAction == null) {
                            val capture = guidedMainCapture ?: return@label
                            val retryDropRows = guidedCommitDropOverride?.map {
                                DropSetData(weight = it.weight, reps = it.reps)
                            } ?: guidedDropDrafts.map {
                                DropSetData(weight = it.weight, reps = it.reps)
                            }
                            val retryRestRows = guidedCommitRestPauseOverride ?: guidedRestPauseDrafts
                            commitCapturedRecord(
                                capture = capture,
                                dropOverride = retryDropRows,
                                restOverride = retryRestRows,
                            )
                            return@label
                        }
                        if (phase != null) {
                            val capture = guidedMainCapture ?: return@label
                            when (phase) {
                                is GuidedTechniquePhase.DropSet -> {
                                    val dropWeight = parseGuidedDropWeightKg(guidedDropWeightText)
                                    val dropReps = guidedDropRepsText.toIntOrNull()
                                    if (dropWeight == null || dropWeight <= 0.0 || dropReps == null || dropReps <= 0) {
                                        android.widget.Toast.makeText(
                                            context,
                                            "Completa peso y reps del drop.",
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                        return@label
                                    }
                                    val nextDrafts = guidedDropDrafts.take(phase.index) + DropSetEntry(weight = dropWeight, reps = dropReps)
                                    guidedDropDrafts = nextDrafts
                                    val nextIndex = phase.index + 1
                                    if (nextIndex < phase.total) {
                                        val guide = currentSet.resolvePlannedTechniqueGuide()
                                            ?: PlannedTechniqueGuide(
                                                kind = TechniqueType.DROP_SET,
                                                count = phase.total,
                                                dropPcts = listOf(-DropSetPlanDefaults.DropKg),
                                            )
                                        submitOpenTechnique(capture, dropProgress(nextIndex, phase.total, capture, guide, nextDrafts)) {
                                            beginDropPhase(nextIndex, phase.total, capture, guide)
                                        }
                                    } else {
                                        commitCapturedRecord(
                                            capture = capture,
                                            dropOverride = nextDrafts.map {
                                                DropSetData(weight = it.weight, reps = it.reps)
                                            },
                                            restOverride = emptyList(),
                                        )
                                    }
                                }
                                is GuidedTechniquePhase.RestPauseCountdown -> {
                                    guidedPhase = GuidedTechniquePhase.RestPauseReps(phase.index, phase.total)
                                    guidedRestPauseRepsText = activeRestReps.toString()
                                }
                                is GuidedTechniquePhase.RestPauseReps -> {
                                    val rpReps = guidedRestPauseRepsText.toIntOrNull()
                                    if (rpReps == null || rpReps <= 0) {
                                        android.widget.Toast.makeText(
                                            context,
                                            "Indica las reps del rest-pause.",
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                        return@label
                                    }
                                    val nextDrafts = guidedRestPauseDrafts.take(phase.index) + RestPauseData(
                                        restTime = activeRestPauseSeconds,
                                        reps = rpReps,
                                        style = if(currentSet.isMyoReps()) "myo" else null,
                                    )
                                    guidedRestPauseDrafts = nextDrafts
                                    val nextIndex = phase.index + 1
                                    if (nextIndex < phase.total) {
                                        submitOpenTechnique(capture, WorkoutTechniqueProgressDraft(
                                            kind = WorkoutTechniqueDraftKind.GUIDED_REST_PAUSE,
                                            phaseIndex = nextIndex, phaseCount = phase.total,
                                            restPauseRows = nextDrafts, restRemainingSeconds = activeRestPauseSeconds,
                                            restPauseRepsText = activeRestReps.toString())) {
                                            beginRestPauseCountdown(nextIndex, phase.total)
                                        }
                                    } else {
                                        commitCapturedRecord(
                                            capture = capture,
                                            dropOverride = emptyList(),
                                            restOverride = nextDrafts,
                                        )
                                    }
                                }
                            }
                            return@label
                        }

                        if (loadMode == LoadModeV2.ASSISTED && bodyWeightText.isBlank()) {
                            android.widget.Toast.makeText(
                                context,
                                "Ingresa tu peso corporal antes de registrar",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                            return@label
                        }
                        // Error conserva carga y reps, pero también exige el esfuerzo elegido.
                        if (!hasChosenReportedEffort && !(isAmrap && currentSet.purpose == com.example.kpkn.data.models.SetPurpose.CALIBRATOR)) {
                            requireEffort()
                            return@label
                        }
                        if (isFailedSet && onExecutionError != null) {
                            onExecutionError.invoke(advanced)
                            return@label
                        }
                        val reportingSide = if (supportsIndependentSides) selectedSide else null
                        val reportedWeightTextRaw = reportingSide?.let { weightTextForSide(it) } ?: weightText
                        val rawReportedValueText = reportingSide?.let { valueTextForSide(it) } ?: valueText
                        val valueGhost = if (supportsIndependentSides) {
                            if (selectedSide == "left") leftValueGhost else rightValueGhost
                        } else {
                            plannedValueGhost
                        }
                        val weightGhost = if (manualLoadRequiredNow) "" else plannedWeightGhost.orEmpty()
                        if (resolvedPlannedUnitMode == UnitModeV2.REPS && !isFailedSet) {
                            val repsMax = buildRepsCarouselMax(
                                currentValue = rawReportedValueText.toIntOrNull() ?: valueGhost.toIntOrNull() ?: 0,
                                ghostValue = valueGhost.toIntOrNull(),
                            )
                            val centeredRepsIndex = effectiveCarouselSelectedIndex(
                                selectedIndex = repsCarouselIndexFromValue(
                                    rawReportedValueText.ifBlank { valueGhost },
                                    repsMax,
                                ),
                                centeredIndex = repsWheelCenterIndex.intValue,
                                itemCount = repsMax + 1,
                            )
                            updateActiveValueText(centeredRepsIndex.toString())
                        }
                        val syncedValueText = reportingSide?.let { valueTextForSide(it) } ?: valueText
                        // Un cero explícito no se sustituye por las reps del plan: solo es válido con parciales en REPS.
                        val reportedValueText = if (syncedValueText.trim() == "0") {
                            "0"
                        } else if (resolvedPlannedUnitMode == UnitModeV2.REPS) {
                            effectiveCarouselRepsText(syncedValueText, valueGhost)
                        } else {
                            syncedValueText.trim()
                        }
                        val reportedWeightText = if (reportedWeightTextRaw.isBlank()) effectiveCarouselWeightText("", weightGhost) else reportedWeightTextRaw.trim()
                        if (!isFailedSet && loadMode != LoadModeV2.BODYWEIGHT) {
                            val parsedWeight = reportedWeightText.replace(',', '.').toDoubleOrNull()
                            if (parsedWeight == null || !parsedWeight.isFinite() || parsedWeight <= 0.0) {
                                quantityError = "Carga inválida. Revisa el peso antes de registrar."
                                android.widget.Toast.makeText(
                                    context,
                                    "Carga inválida. Revisa el peso antes de registrar.",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                                return@label
                            }
                        }
                        if (!isFailedSet) {
                            val parsedValue = liveQuantityNumber(reportedValueText, resolvedPlannedUnitMode)
                            val zeroRepCalibrator = isAmrap && currentSet.purpose == com.example.kpkn.data.models.SetPurpose.CALIBRATOR &&
                                resolvedPlannedUnitMode == UnitModeV2.REPS && hasChosenReportedEffort
                            if (parsedValue == null || parsedValue < 0.0 || (parsedValue == 0.0 && !(resolvedPlannedUnitMode == UnitModeV2.REPS && partialRepsTotal > 0) && !zeroRepCalibrator)) {
                                quantityError = if (isTimeMode) "Introduce un tiempo positivo en min:s (segundos de 0 a 59)." else "Introduce una cantidad positiva."
                                android.widget.Toast.makeText(
                                    context,
                                    "Reps/tiempo inválidos. Revisa el valor antes de registrar.",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                                return@label
                            }
                        }
                        val weight = if (loadMode == LoadModeV2.BODYWEIGHT) 0.0 else (reportedWeightText.replace(',', '.').toDoubleOrNull() ?: 0.0)
                        val typedValue = if (isFailedSet) 0.0 else (liveQuantityNumber(reportedValueText, resolvedPlannedUnitMode) ?: 0.0)
                        val intensity = when {
                            reachedFailure || (isAmrap && amrapReachFailure) -> 10.0
                            chosenEffortValue != null -> chosenEffortValue
                            isAmrap -> amrapReserveReps?.toDouble()
                            // Solo la marca que la persona eligió: sin ella no se llega aquí, y la marca «—» (SOLO_RM) no lleva valor.
                            else -> chosenEffortValue
                        }
                        val resolvedUnitMode = resolvedPlannedUnitMode
                        val resolvedBodyWeight = bodyWeightText.toDoubleOrNull()
                        // AMRAP records the athlete's actual result.  The planned
                        // minimum is surfaced as feedback, never as a silent clamp.
                        val value = typedValue

                        val scheduledPlan = scheduledPlanForAction
                        if (scheduledPlan != null && !isFailedSet) {
                            if (scheduledRestRemainingSeconds > 0) {
                                scheduledRestRemainingSeconds = 0
                                techniqueRestDeadline = null
                            }
                            val phase = scheduledPhaseIndex
                            val capture = scheduledMainCapture
                            if (scheduledAwaitingCommit && capture != null) {
                                val retryDropRows = scheduledDropDrafts.toMutableList()
                                val retryRestRows = scheduledRestPauseDrafts.toMutableList()
                                when (scheduledPlan.kind) {
                                    com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET -> {
                                        if (retryDropRows.isNotEmpty()) {
                                            retryDropRows[retryDropRows.lastIndex] = DropSetEntry(
                                                weight = weight,
                                                reps = value.toInt().coerceAtLeast(0),
                                            )
                                        }
                                    }
                                    com.example.kpkn.domain.workout.ScheduledTechniqueKind.REST_PAUSE -> {
                                        if (retryRestRows.isNotEmpty()) {
                                            retryRestRows[retryRestRows.lastIndex] = RestPauseData(
                                                restTime = scheduledPlan.pauseSeconds,
                                                reps = value.toInt().coerceAtLeast(0),
                                                style = if(currentSet.isMyoReps()) "myo" else null,
                                            )
                                        }
                                    }
                                }
                                submitScheduledRecord(capture, retryDropRows, retryRestRows)
                                return@label
                            }
                            if (phase == 0 || capture == null) {
                                val main = GuidedMainCapture(
                                    loadMode = loadMode,
                                    unitMode = resolvedUnitMode,
                                    weight = weight,
                                    value = value,
                                    intensity = intensity,
                                    amrapOverride = isAmrap,
                                    bodyWeight = resolvedBodyWeight,
                                    side = reportingSide,
                                    mainFeedback = advanced,
                                )
                                val restDeadline = if (scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.REST_PAUSE) clockNowMillis() + scheduledPlan.pauseSeconds * 1_000L else null
                                val progress = WorkoutTechniqueProgressDraft(
                                    kind = if (scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET)
                                        WorkoutTechniqueDraftKind.SCHEDULED_DROP else WorkoutTechniqueDraftKind.SCHEDULED_REST_PAUSE,
                                    phaseIndex = 1, phaseCount = scheduledPlan.phaseCount,
                                    dropWeightText = (if (scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET)
                                        com.example.kpkn.domain.workout.nextDropInputLoad(weight, scheduledPlan.dropKg, loadMode) else weight).toLiveNumberString(),
                                    dropRepsText = scheduledPlan.followUpReps.toString(),
                                    restRemainingSeconds = scheduledPlan.pauseSeconds.takeIf { scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.REST_PAUSE },
                                    restDeadlineElapsedMs = restDeadline, restDeadlineBootCount = liveBootCount)
                                submitOpenTechnique(main, progress) {
                                    scheduledMainCapture = main
                                    scheduledPhaseIndex = 1
                                    val nextLoad = when (scheduledPlan.kind) {
                                        com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET ->
                                            com.example.kpkn.domain.workout.nextDropInputLoad(weight, scheduledPlan.dropKg, loadMode)
                                        com.example.kpkn.domain.workout.ScheduledTechniqueKind.REST_PAUSE -> weight
                                    }
                                    if (loadMode != LoadModeV2.BODYWEIGHT && nextLoad > 0.0) {
                                        updateActiveWeightText(nextLoad.toLiveNumberString(), markManual = false)
                                    }
                                    updateActiveValueText(scheduledPlan.followUpReps.toString())
                                    repsWheelCenterIndex.intValue = scheduledPlan.followUpReps
                                    repsInputGeneration++
                                    scheduledRestRemainingSeconds = if (
                                        scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.REST_PAUSE
                                    ) {
                                        scheduledPlan.pauseSeconds
                                    } else {
                                        0
                                    }
                                    techniqueRestDeadline = restDeadline
                                }
                                return@label
                            }

                            val currentDropRow = DropSetEntry(
                                weight = weight,
                                reps = value.toInt().coerceAtLeast(0),
                            )
                            val currentRestPauseRow = RestPauseData(
                                restTime = scheduledPlan.pauseSeconds,
                                reps = value.toInt().coerceAtLeast(0),
                                style = if(currentSet.isMyoReps()) "myo" else null,
                            )
                            val nextDropRows = if (scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET) {
                                scheduledDropDrafts + currentDropRow
                            } else {
                                scheduledDropDrafts
                            }
                            val nextRestRows = if (scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.REST_PAUSE) {
                                scheduledRestPauseDrafts + currentRestPauseRow
                            } else {
                                scheduledRestPauseDrafts
                            }
                            val nextPhase = phase + 1
                            if (nextPhase < scheduledPlan.phaseCount) {
                                val restDeadline = if (scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.REST_PAUSE) clockNowMillis() + scheduledPlan.pauseSeconds * 1_000L else null
                                val progress = WorkoutTechniqueProgressDraft(
                                    kind = if (scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET)
                                        WorkoutTechniqueDraftKind.SCHEDULED_DROP else WorkoutTechniqueDraftKind.SCHEDULED_REST_PAUSE,
                                    phaseIndex = nextPhase, phaseCount = scheduledPlan.phaseCount,
                                    dropWeightText = (if (scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET)
                                        com.example.kpkn.domain.workout.nextDropInputLoad(weight, scheduledPlan.dropKg, loadMode) else weight).toLiveNumberString(),
                                    dropRepsText = scheduledPlan.followUpReps.toString(),
                                    dropRows = nextDropRows.map { DropSetData(it.weight, it.reps) }, restPauseRows = nextRestRows,
                                    restRemainingSeconds = scheduledPlan.pauseSeconds.takeIf { scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.REST_PAUSE },
                                    restDeadlineElapsedMs = restDeadline, restDeadlineBootCount = liveBootCount)
                                submitOpenTechnique(capture, progress) {
                                    scheduledDropDrafts = nextDropRows
                                    scheduledRestPauseDrafts = nextRestRows
                                    scheduledPhaseIndex = nextPhase
                                    val nextLoad = when (scheduledPlan.kind) {
                                        com.example.kpkn.domain.workout.ScheduledTechniqueKind.DROP_SET ->
                                            com.example.kpkn.domain.workout.nextDropInputLoad(weight, scheduledPlan.dropKg, loadMode)
                                        com.example.kpkn.domain.workout.ScheduledTechniqueKind.REST_PAUSE -> weight
                                    }
                                    if (loadMode != LoadModeV2.BODYWEIGHT && nextLoad > 0.0) {
                                        updateActiveWeightText(nextLoad.toLiveNumberString(), markManual = false)
                                    }
                                    updateActiveValueText(scheduledPlan.followUpReps.toString())
                                    repsWheelCenterIndex.intValue = scheduledPlan.followUpReps
                                    repsInputGeneration++
                                    scheduledRestRemainingSeconds = if (
                                        scheduledPlan.kind == com.example.kpkn.domain.workout.ScheduledTechniqueKind.REST_PAUSE
                                    ) scheduledPlan.pauseSeconds else 0
                                    techniqueRestDeadline = restDeadline
                                }
                                return@label
                            }

                            submitScheduledRecord(capture, nextDropRows, nextRestRows)
                            return@label

                        }

                        if (dropSetEnabled || restPauseEnabled) {
                            val capture = GuidedMainCapture(
                                loadMode = loadMode,
                                unitMode = resolvedUnitMode,
                                weight = weight,
                                value = value,
                                intensity = intensity,
                                amrapOverride = isAmrap,
                                bodyWeight = resolvedBodyWeight,
                                side = reportingSide,
                                mainFeedback = advanced,
                            )
                            val total = if (dropSetEnabled) dropSets.size.coerceIn(1, 5) else restPauseSets.size.coerceIn(1, 5)
                            val guide = currentSet.resolvePlannedTechniqueGuide() ?: PlannedTechniqueGuide(
                                kind = TechniqueType.DROP_SET, count = total, dropPcts = listOf(-DropSetPlanDefaults.DropKg))
                            val progress = if (dropSetEnabled) dropProgress(0, total, capture, guide)
                                else WorkoutTechniqueProgressDraft(kind = WorkoutTechniqueDraftKind.GUIDED_REST_PAUSE,
                                    phaseIndex = 0, phaseCount = total, restRemainingSeconds = activeRestPauseSeconds,
                                    restPauseRepsText = activeRestReps.toString())
                            submitOpenTechnique(capture, progress) {
                                guidedMainCapture = capture
                                if (dropSetEnabled) beginDropPhase(0, total, capture, guide)
                                else beginRestPauseCountdown(0, total)
                            }
                            return@label
                        }

                        submitRecord(
                            loadMode,
                            resolvedUnitMode,
                            weight,
                            value,
                            intensity,
                            advanced,
                            isAmrap,
                            resolvedBodyWeight,
                            reportingSide,
                        ) {
                            if (supportsIndependentSides && !sideLocked) {
                                resetEffortForNextSide()
                                selectSide(if (selectedSide == "left") "right" else "left")
                            }
                        }
                        },
                    )
                } else {
                    recordActionHolder.clearIfOwner(recordActionInstanceOwner)
                }
            }
            DisposableEffect(recordActionHolder, recordFabHolder, recordActionInstanceOwner) {
                onDispose {
                    recordActionHolder.clearIfOwner(recordActionInstanceOwner)
                    recordFabHolder?.clearLabel(recordActionInstanceOwner)
                }
            }
            }
            SetInputCardGuidedOverlays(
                modifier = Modifier.matchParentSize(),
                legacyModeLayout = legacyModeLayout,
                showAmrapResult = showAmrapResult,
                tightCard = tightCard,
                cardInset = cardInset,
                reducedMotion = reducedMotion,
                amrapResultPanel = amrapResultPanel,
                onEditAmrapResult = { editingAmrapResult = true },
                onSkipGuided = { guidedSkipAction[0]?.invoke() },
                guidedPhaseNow = guidedPhase,
                isInlineEditorScheduledTechnique = currentSet.isInlineEditorScheduledTechnique(),
                loadMode = loadMode,
                isMyoReps = currentSet.isMyoReps(),
                activeRestPauseSeconds = activeRestPauseSeconds,
                activeRestReps = activeRestReps,
                sessionAccentColor = sessionAccentColor,
                guidedDropWeightText = guidedDropWeightText,
                guidedDropRepsText = guidedDropRepsText,
                guidedRestPauseRepsText = guidedRestPauseRepsText,
                onDropWeightChange = { guidedDropWeightText = it },
                onDropRepsChange = { guidedDropRepsText = it },
                onRestPauseRepsChange = { guidedRestPauseRepsText = it },
                principalSummary = buildString {
                    append("${reportWeightText.ifBlank { plannedWeightGhost ?: "—" }} kg × ${reportValueText.ifBlank { "—" }}")
                    chosenEffortItem?.let { append(" · ${effortValueLabel(it)}") }
                },
                onOpenAdvanced = { cardFace = SetCardFace.Technique },
                onOpenVisual = { cardFace = SetCardFace.ExerciseMedia },
                onShowHistory = onShowHistory,
            )
            // El peso corporal de la carga asistida se pide en la hoja «Modo de carga» (prototipo 02), no encima de la tarjeta.
            }
            }
            GodModeSetActionsOverlay(
                visible = godModeActionsVisible && flipRotation <= 90f,
                isDropSet = isDropSet,
                isRestPause = isRestPause,
                canDeleteSet = canDeleteSet,
                onDropSet = { onDropSet?.invoke() },
                onRestPause = { onRestPause?.invoke() },
                onDeleteSet = { onDeleteSet?.invoke() },
                onOmitSet = { onOmitSet?.invoke() },
                modifier = Modifier.matchParentSize(),
            )
            if (flipRotation > 90f) {
                SetInputCardBackFace(
                    modifier = Modifier.matchParentSize(),
                    cardFace = cardFace,
                    reducedMotion = reducedMotion,
                    exercise = exercise,
                    setIndex = setIndex,
                    activeSide = activeSide ?: selectedSide,
                    isSettledPage = isSettledPage,
                    reportWeightText = reportWeightText,
                    plannedWeightGhost = plannedWeightGhost,
                    reportValueText = reportValueText,
                    resolvedPlannedUnitMode = resolvedPlannedUnitMode,
                    supportsIndependentSides = supportsIndependentSides,
                    selectedSide = selectedSide,
                    leftValueGhost = leftValueGhost,
                    rightValueGhost = rightValueGhost,
                    plannedValueGhost = plannedValueGhost,
                    sessionCompletedSet = sessionCompletedSet,
                    isPrSeries = isPrSeries,
                    mediaCapture = mediaCapture,
                    onRetryPendingCaptures = onRetryPendingCaptures,
                    effortLabel = chosenEffortItem?.let { effortValueLabel(it) }?.takeIf { it != "—" },
                    onShowHistory = onShowHistory,
                    onOpenAnalysis = onOpenAnalysis,
                    videoThumbBadges = videoThumbBadges,
                    videoAnalysis = videoAnalysis,
                    onRetryAnalysis = onRetryAnalysis,
                    techniqueVideoSettings = techniqueVideoSettings,
                    loadMode = loadMode,
                    currentSet = currentSet,
                    intensityText = intensityText,
                    sessionAccentColor = sessionAccentColor,
                    isFailedSet = isFailedSet,
                    onFailedSetChange = { failed ->
                        isFailedSet = failed
                        if (failed) {
                            triggerFailureHaptic(context)
                            triggerFailureSound(context)
                            reachedFailure = false
                        }
                    },
                    onFlipBack = { cardFace = SetCardFace.Front },
                    noteText = setNoteText,
                    onNoteChange = { setNoteText = it },
                    dropSetEnabled = dropSetEnabled,
                    restPauseEnabled = restPauseEnabled,
                    onDropEnabledChange = { enabled ->
                        dropSetEnabled = enabled
                        if (enabled) restPauseEnabled = false
                    },
                    onRestPauseEnabledChange = { enabled ->
                        restPauseEnabled = enabled
                        if (enabled) dropSetEnabled = false
                    },
                    activeRestPauseSeconds = activeRestPauseSeconds,
                    resolvedLoadStepKg = resolvedLoadStepKg,
                    onOpenPrMedia = { cardFace = SetCardFace.ExerciseMedia },
                    onCompleteTechniques = { drops, pauses ->
                        dropSetEnabled = drops.isNotEmpty() || dropSetEnabled
                        dropSets = drops.map { DropSetEntry(weight = it.weight, reps = it.reps) }.ifEmpty {
                            listOf(DropSetEntry(0.0, 0))
                        }
                        restPauseEnabled = pauses.isNotEmpty() || restPauseEnabled
                        restPauseSets = pauses.ifEmpty {
                            listOf(
                                RestPauseData(
                                    restTime = activeRestPauseSeconds,
                                    reps = activeRestReps,
                                    style = if (currentSet.isMyoReps()) "myo" else null,
                                ),
                            )
                        }
                        cardFace = SetCardFace.Front
                    },
                )
            }
        }
            SetInputCardFailedOverlay(
                modifier = Modifier.matchParentSize(),
                visible = isFailedSet,
                setIndex = setIndex,
                tightCard = tightCard,
                cardInset = cardInset,
                reportWeightText = reportWeightText,
                plannedWeightGhost = plannedWeightGhost,
                reportValueText = reportValueText,
                failedSetReason = failedSetReason,
                onFailedSetReasonChange = { failedSetReason = it },
                onRevert = {
                    isFailedSet = false
                    failedSetReason = ""
                    onRevertExecutionError?.invoke()
                },
                onOpenAdvanced = { cardFace = SetCardFace.Technique },
                onOpenVisual = { cardFace = SetCardFace.ExerciseMedia },
                onShowHistory = onShowHistory,
            )
    }
}

@Composable
private fun BoxScope.SetInputCardGuidedOverlays(
    modifier: Modifier,
    legacyModeLayout: Boolean,
    showAmrapResult: Boolean,
    tightCard: Boolean,
    cardInset: Dp,
    reducedMotion: Boolean,
    amrapResultPanel: (@Composable (onEdit: () -> Unit) -> Unit)?,
    onEditAmrapResult: () -> Unit,
    onSkipGuided: () -> Unit,
    guidedPhaseNow: GuidedTechniquePhase?,
    isInlineEditorScheduledTechnique: Boolean,
    loadMode: LoadModeV2,
    isMyoReps: Boolean,
    activeRestPauseSeconds: Int,
    activeRestReps: Int,
    sessionAccentColor: Color,
    guidedDropWeightText: String,
    guidedDropRepsText: String,
    guidedRestPauseRepsText: String,
    onDropWeightChange: (String) -> Unit,
    onDropRepsChange: (String) -> Unit,
    onRestPauseRepsChange: (String) -> Unit,
    principalSummary: String,
    onOpenAdvanced: () -> Unit,
    onOpenVisual: () -> Unit,
    onShowHistory: () -> Unit,
) {
    AnimatedVisibility(
        visible = legacyModeLayout && !showAmrapResult,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = liveFadeIn(reducedMotion),
        exit = liveFadeOut(reducedMotion),
    ) {
        Box(
            Modifier.fillMaxWidth().height(if (tightCard) 52.dp else 58.dp).background(Color(0xFF111111))
                .padding(start = cardInset, end = cardInset, top = if (tightCard) 2.dp else 4.dp, bottom = if (tightCard) 6.dp else 10.dp),
        ) {
            LiveSetCardActions(onAdvanced = onOpenAdvanced, onVisual = onOpenVisual, onHistory = onShowHistory)
        }
    }
    AnimatedVisibility(
        visible = showAmrapResult,
        modifier = modifier,
        enter = liveFadeIn(reducedMotion),
        exit = liveFadeOut(reducedMotion),
    ) {
        Box(Modifier.matchParentSize()) {
            amrapResultPanel?.invoke(onEditAmrapResult)
        }
    }
}

@Composable
private fun SetInputCardBackFace(
    modifier: Modifier,
    cardFace: SetCardFace,
    reducedMotion: Boolean,
    exercise: Exercise,
    setIndex: Int,
    activeSide: String?,
    isSettledPage: Boolean,
    reportWeightText: String,
    plannedWeightGhost: String?,
    reportValueText: String,
    resolvedPlannedUnitMode: UnitModeV2,
    supportsIndependentSides: Boolean,
    selectedSide: String,
    leftValueGhost: String,
    rightValueGhost: String,
    plannedValueGhost: String,
    sessionCompletedSet: CompletedSet?,
    isPrSeries: Boolean,
    mediaCapture: WorkoutMediaCaptureController?,
    onRetryPendingCaptures: () -> Unit,
    effortLabel: String?,
    onShowHistory: () -> Unit,
    onOpenAnalysis: (String) -> Unit,
    videoThumbBadges: Map<String, com.example.kpkn.screens.workout.design.VideoThumbBadge>,
    videoAnalysis: com.example.kpkn.screens.workout.SetVideoAnalysisUi?,
    onRetryAnalysis: ((String) -> Unit)?,
    techniqueVideoSettings: com.example.kpkn.data.models.TechniqueVideoSettings,
    loadMode: LoadModeV2,
    currentSet: ExerciseSet,
    intensityText: String,
    sessionAccentColor: Color,
    isFailedSet: Boolean,
    onFailedSetChange: (Boolean) -> Unit,
    onFlipBack: () -> Unit,
    noteText: String,
    onNoteChange: (String) -> Unit,
    dropSetEnabled: Boolean,
    restPauseEnabled: Boolean,
    onDropEnabledChange: (Boolean) -> Unit,
    onRestPauseEnabledChange: (Boolean) -> Unit,
    activeRestPauseSeconds: Int,
    resolvedLoadStepKg: Double,
    onOpenPrMedia: () -> Unit,
    onCompleteTechniques: (List<DropSetData>, List<RestPauseData>) -> Unit,
) {
    Box(modifier = modifier.graphicsLayer { rotationY = 180f }) {
        val backFace = if (cardFace == SetCardFace.ExerciseMedia) SetCardFace.ExerciseMedia else SetCardFace.Technique
        AnimatedContent(targetState = backFace, transitionSpec = { liveContentSwap(reducedMotion) }, label = "set-card-back-face") { shownBack ->
            when (shownBack) {
                SetCardFace.ExerciseMedia -> SetCardExerciseMediaBack(
                    exercise = exercise,
                    onFlipBack = onFlipBack,
                    isSettledPage = isSettledPage,
                    setIndex = setIndex,
                    side = activeSide,
                    weightKg = reportWeightText.replace(',', '.').toDoubleOrNull()
                        ?: plannedWeightGhost?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0.0 }
                        ?: sessionCompletedSet?.weight?.takeIf { it > 0.0 },
                    reps = liveQuantityNumber(reportValueText, resolvedPlannedUnitMode)?.roundToInt()
                        ?: (if (supportsIndependentSides) { if (selectedSide == "left") leftValueGhost else rightValueGhost } else plannedValueGhost)
                            .toIntOrNull()?.takeIf { it > 0 }
                        ?: sessionCompletedSet?.reps?.takeIf { it > 0 },
                    isPr = isPrSeries,
                    mediaCapture = mediaCapture,
                    onRetryPendingCaptures = onRetryPendingCaptures,
                    effortLabel = effortLabel,
                    onShowHistory = onShowHistory,
                    onOpenAnalysis = onOpenAnalysis,
                    videoThumbBadges = videoThumbBadges,
                    videoAnalysis = videoAnalysis,
                    onRetryAnalysis = onRetryAnalysis,
                    techniqueVideoSettings = techniqueVideoSettings,
                )
                else -> SetCardTechniqueBack(
                    loadMode = loadMode,
                    currentSet = currentSet,
                    coverWeightLabel = if (reportWeightText.isBlank()) "—" else "$reportWeightText kg",
                    coverValueLabel = if (reportValueText.isBlank()) "—" else when (resolvedPlannedUnitMode) {
                        UnitModeV2.TIME -> parseLiveDurationSeconds(reportValueText)?.let(::formatLiveDuration) ?: reportValueText
                        UnitModeV2.DISTANCE -> "$reportValueText m"
                        UnitModeV2.CUSTOM -> "$reportValueText ${exercise.customUnit.orEmpty()}"
                        UnitModeV2.REPS -> "$reportValueText reps"
                    },
                    coverIntensityLabel = intensityText.takeIf { it.isNotBlank() }?.let { "Int. $it" },
                    mainWeight = reportWeightText.replace(',', '.').toDoubleOrNull() ?: 0.0,
                    mainReps = liveQuantityNumber(reportValueText, resolvedPlannedUnitMode)?.roundToInt() ?: 0,
                    sessionAccentColor = sessionAccentColor,
                    isFailedSet = isFailedSet,
                    onFailedSetChange = onFailedSetChange,
                    onFlipBack = onFlipBack,
                    noteText = noteText,
                    onNoteChange = onNoteChange,
                    initialDropEnabled = dropSetEnabled,
                    initialRestPauseEnabled = restPauseEnabled,
                    onDropEnabledChange = onDropEnabledChange,
                    onRestPauseEnabledChange = onRestPauseEnabledChange,
                    showPrMediaShortcut = LiveSetPrPolicy.shouldShowMediaShortcut(isPrSeries),
                    onOpenPrMedia = onOpenPrMedia,
                    setNumber = setIndex + 1,
                    loadStepKg = resolvedLoadStepKg,
                    onCompleteTechniques = onCompleteTechniques,
                )
            }
        }
    }
}

@Composable
private fun SetInputCardFailedOverlay(
    modifier: Modifier,
    visible: Boolean,
    setIndex: Int,
    tightCard: Boolean,
    cardInset: Dp,
    reportWeightText: String,
    plannedWeightGhost: String?,
    reportValueText: String,
    failedSetReason: String,
    onFailedSetReasonChange: (String) -> Unit,
    onRevert: () -> Unit,
    onOpenAdvanced: () -> Unit,
    onOpenVisual: () -> Unit,
    onShowHistory: () -> Unit,
) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(250)),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
        modifier = modifier,
    ) {
        var reasonSheet by remember { mutableStateOf(false) }
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(25.dp)).background(Color(0xFF111111))
                .border(1.dp, Color(0x0BFFFFFF), RoundedCornerShape(25.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .testTag("live-card-failed"),
        ) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(start = cardInset, end = cardInset, top = if (tightCard) 9.dp else 13.dp)) {
                Row(Modifier.fillMaxWidth().height(if (tightCard) 27.dp else 29.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("SERIE ${setIndex + 1}", style = TextStyle(fontFamily = WizardFonts.body, fontSize = 9.sp, letterSpacing = 0.65.sp),
                        color = Ref02CardMuted)
                }
                Column(
                    Modifier.fillMaxWidth().padding(top = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(49.dp).border(1.dp, Color(0x55FFB5AD), CircleShape), contentAlignment = Alignment.Center) {
                        Text("!", style = TextStyle(fontFamily = WizardFonts.display, fontWeight = FontWeight.Bold, fontSize = 28.sp),
                            color = Color(0xFFFFB5AD))
                    }
                    Text("Error de ejecución", style = TextStyle(fontFamily = WizardFonts.display, fontWeight = FontWeight.Bold, fontSize = 23.sp),
                        color = WizardColors.text)
                    Text(
                        "${reportWeightText.ifBlank { plannedWeightGhost ?: "—" }} kg × ${reportValueText.ifBlank { "—" }}\n" +
                            "El fallo muscular se registra en esfuerzo.",
                        style = TextStyle(fontFamily = WizardFonts.body, fontSize = 12.sp, lineHeight = 19.sp),
                        color = Ref02CardMuted, textAlign = TextAlign.Center,
                    )
                    if (failedSetReason.isNotBlank()) {
                        Text(failedSetReason, style = TextStyle(fontFamily = WizardFonts.body, fontSize = 11.sp), color = Ref02CardFaint)
                    }
                    LiveSheetSecondary("Revisar motivo", { reasonSheet = true }, tag = "live-card-failed-reason")
                    LiveSheetPrimary("Recuperar serie", onRevert, tag = "live-card-failed-revert")
                }
            }
            Box(
                Modifier.fillMaxWidth().height(if (tightCard) 52.dp else 58.dp)
                    .padding(start = cardInset, end = cardInset, top = if (tightCard) 4.dp else 6.dp, bottom = if (tightCard) 9.dp else 12.dp),
            ) {
                LiveSetCardActions(onAdvanced = onOpenAdvanced, onVisual = onOpenVisual, onHistory = onShowHistory)
            }
        }
        if (reasonSheet) {
            LiveSheet(title = "Error de ejecución", onDismiss = { reasonSheet = false }, tag = "live-card-failed-sheet") {
                LiveSheetSubtitle("Señala una incidencia de ejecución. Llegar al fallo muscular se informa en esfuerzo.")
                LiveSheetChoiceRow(
                    options = listOf("Molestia articular", "Fallo técnico", "Carga excesiva").map { it to it },
                    selected = { it == failedSetReason },
                    onSelect = { onFailedSetReasonChange(if (failedSetReason == it) "" else it) },
                )
            }
        }
    }
}

private val Ref02CardMuted = Color(0xFFB9B5AE)
private val Ref02CardFaint = Color(0xFF92908A)

@Composable
private fun ModeLoadButton(
    loadMode: LoadModeV2,
    expanded: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onSelectLoadMode: (LoadModeV2) -> Unit,
    quickLoads: List<QuickLoadChipOption>,
    onQuickLoad: (QuickLoadChipOption) -> Unit,
    weightText: String,
    onWeightChange: (String) -> Unit,
    bodyWeightText: String,
    onBodyWeightChange: (String) -> Unit,
    onSaveBodyWeight: (Double) -> Unit,
) {
    LiveLoadModeButton(
        mode = loadMode,
        expanded = expanded,
        onOpen = onOpen,
        onDismiss = onDismiss,
        onSelect = onSelectLoadMode,
        quickLoads = quickLoads,
        onQuickLoad = onQuickLoad,
        weightText = weightText,
        onWeight = onWeightChange,
        bodyWeightText = bodyWeightText,
        onBodyWeight = onBodyWeightChange,
        onSaveBodyWeight = onSaveBodyWeight,
    )
}

@Composable
private fun LegacyLoadHero(
    plateHint: com.example.kpkn.domain.training.PlateLoadLabel?,
    loadMode: LoadModeV2,
    cardInset: androidx.compose.ui.unit.Dp,
    tightCard: Boolean,
    roomExtra: androidx.compose.ui.unit.Dp,
    reportWeightText: String,
    plannedWeightGhost: String?,
    exercise: Exercise,
    setIndex: Int,
    currentSet: ExerciseSet,
    numericKeyboardTarget: String?,
    onNumericKeyboardTargetChange: (String?) -> Unit,
    cardKeyboardFields: List<WorkoutKeyboardField>,
    onApplyCardKeyboardFields: (List<String>) -> Unit,
    onWeightKeyboardApplied: (String) -> Unit,
    onUpdateActiveWeightText: (String) -> Unit,
    bodyWeightText: String,
    liveMode: LiveSetCardMode,
    rmValues: LiveRmValues,
    ghostSet: CompletedSet?,
    thisSessionPreviousSet: CompletedSet? = null,
    thisSessionPreviousSetLabel: String? = null,
    onOpenLoadModeMenu: () -> Unit,
    onSwitchToLastre: () -> Unit = onOpenLoadModeMenu,
    rmSheetOpen: Boolean,
    onRmSheetOpenChange: (Boolean) -> Unit,
    onShowHistory: () -> Unit,
    onRmWeightEntered: (String) -> Unit,
    onApplyRmPercent: (Double) -> Unit,
    onEstimatedReps: (Int) -> Unit,
    onRmReferenceChanged: (Double) -> Unit,
    prLabel: String?,
    modeButton: @Composable () -> Unit,
    equipmentInventory: com.example.kpkn.data.models.EquipmentInventory? = null,
    customLoadStepKg: Double? = null,
    onCustomLoadStepChange: ((Double?) -> Unit)? = null,
    resolvedLoadStepKg: Double = com.example.kpkn.domain.calculations.LoadRounding.DEFAULT_INCREMENT_KG,
    previousSessionLoadHint: Double? = null,
    preferredInputDockMode: com.example.kpkn.domain.workout.LiveInputDockMode =
        com.example.kpkn.domain.workout.LiveInputDockMode.LENS,
    onPreferredInputDockModeChange: (com.example.kpkn.domain.workout.LiveInputDockMode) -> Unit = {},
    isDownwardAdjustment: Boolean = false,
    hasManualWeightOverride: Boolean = false,
) {
    // `.v2-load` del prototipo 02: «CARGA» (o «LASTRE» / «AYUDA EXTERNA») con el modo a la derecha, la cifra en Syne con «kg» pegado y
    // −/+ en cuadros de 36, y debajo la referencia con el icono de historial. Filete inferior al 6 %.
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = cardInset)
            .drawBehind { drawLine(Color(0x10FFFFFF), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(top = (if (tightCard) 5.dp else 9.dp) + roomExtra * .12f, bottom = (if (tightCard) 5.dp else 7.dp) + roomExtra * .08f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(19.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (loadMode) {
                    LoadModeV2.ASSISTED -> "AYUDA EXTERNA"
                    LoadModeV2.LASTRE -> "LASTRE"
                    LoadModeV2.BODYWEIGHT -> "MODALIDAD"
                    else -> "CARGA"
                },
                // Con inventario de discos, cómo montar la carga va en la descripción accesible de la etiqueta.
                modifier = Modifier.weight(1f)
                    .then(if (plateHint == null) Modifier else Modifier.testTag("load-plate-label").semantics { contentDescription = plateHint.text }),
                style = TextStyle(fontFamily = WizardFonts.body, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
                color = Ref02CardMuted,
            )
            modeButton()
        }
        // Una carga larga («1.250,5») encoge la cifra en vez de montarse sobre «kg» y los botones − / +.
        val heroChars = reportWeightText.ifBlank { plannedWeightGhost.orEmpty() }.length
        val heroScale = when { heroChars <= 4 -> 1f; heroChars == 5 -> .8f; heroChars == 6 -> .68f; else -> .58f }
        val heroSize = (if (tightCard) 40.sp else 47.sp) * heroScale
        val heroStyle = TextStyle(
            fontFamily = WizardFonts.display,
            fontSize = heroSize,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-1.5).sp,
            fontFeatureSettings = "'lnum' 1, 'tnum' 1",
        )
        val increment = resolvedLoadStepKg
        val showingUneditedDownwardSuggestion = isDownwardAdjustment && reportWeightText.isBlank() && !hasManualWeightOverride
        val downwardTint = Color(0xFFE5B469)
        if (loadMode == LoadModeV2.BODYWEIGHT) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (tightCard) 48.dp else 56.dp)
                    .testTag("live-card-load-hero"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "PESO CORPORAL",
                    style = TextStyle(
                        fontFamily = WizardFonts.body,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                    ),
                    color = WizardColors.textMuted,
                    maxLines = 1,
                )
                com.example.kpkn.ui.design.KpknTextAction(
                    text = "+ Lastre",
                    onClick = onSwitchToLastre,
                )
            }
        } else Row(
            modifier = Modifier.fillMaxWidth().height(if (tightCard) 48.dp else 56.dp).testTag("live-card-load-hero")
                // Modo Voz (v-record): destino del vuelo de la carga dictada; brilla al recibirla.
                .voiceFlightTarget(voiceFieldTargetKey(exercise.id, setIndex, VoiceFlightField.LOAD))
                .then(
                    if (showingUneditedDownwardSuggestion) {
                        Modifier.semantics {
                            stateDescription = "Carga ajustada a la baja para cumplir repeticiones e intensidad"
                        }
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Sin carga escrita se ve en tinta la del plan (es la que se registra); sin plan, «—» atenuado.
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                WorkoutNumericTriggerBox(
                    value = reportWeightText,
                    enabled = true,
                    description = "Editar carga en kg",
                    onOpen = { onNumericKeyboardTargetChange("weight") },
                    modifier = Modifier.defaultMinSize(minWidth = 44.dp),
                    onSetText = onWeightKeyboardApplied,
                ) {
                    Text(
                        text = reportWeightText.ifBlank { plannedWeightGhost ?: "—" },
                        maxLines = 1,
                        softWrap = false,
                        style = heroStyle.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        color = when {
                            showingUneditedDownwardSuggestion -> downwardTint
                            reportWeightText.isNotBlank() || plannedWeightGhost != null -> WizardColors.text
                            else -> Ref02CardFaint
                        },
                    )
                }
                Text(
                    text = "kg",
                    modifier = Modifier.padding(start = 5.dp, bottom = if (tightCard) 7.dp else 9.dp),
                    style = TextStyle(
                        fontFamily = WizardFonts.body,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "'lnum' 1, 'tnum' 1",
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    color = if (showingUneditedDownwardSuggestion) downwardTint else Ref02CardFaint,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            fun adjust(direction: Int) {
                val current = reportWeightText.replace(',', '.').toDoubleOrNull()
                    ?: plannedWeightGhost?.replace(',', '.')?.toDoubleOrNull()
                    ?: 0.0
                onUpdateActiveWeightText(ref02Quantity((current + increment * direction).coerceAtLeast(0.0)))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Ref02StepButton(KpknLineIcons.Minus, "Disminuir carga", 36.dp, 36.dp) { adjust(-1) }
                Ref02StepButton(KpknLineIcons.Plus, "Aumentar carga", 36.dp, 36.dp) { adjust(1) }
            }
        }
        if (numericKeyboardTarget == "weight") {
            val initialDockWeight = reportWeightText.ifBlank {
                plannedWeightGhost ?: previousSessionLoadHint?.takeIf { it > 0.0 }?.toLiveNumberString().orEmpty()
            }
            val weightOnlyField = WorkoutKeyboardField(
                label = "KG",
                title = "Carga · kg",
                initialValue = initialDockWeight,
                allowDecimal = true,
                kind = com.example.kpkn.domain.workout.LiveInputFieldKind.WEIGHT,
                previousValue = ghostSet?.weight?.takeIf { it > 0 }?.toLiveNumberString()
                    ?: previousSessionLoadHint?.takeIf { it > 0.0 }?.toLiveNumberString(),
                stepDelta = increment,
            )
            WorkoutNumericKeyboardDialog(
                title = "Carga · kg",
                initialValue = initialDockWeight,
                allowDecimal = true,
                fields = listOf(weightOnlyField),
                initialFieldIndex = 0,
                showFieldTabs = false,
                initialMode = preferredInputDockMode,
                allowCustomLoadStep = true,
                loadStepKg = increment,
                onLoadStepKgChange = { onCustomLoadStepChange?.invoke(it) },
                onModeChange = onPreferredInputDockModeChange,
                onDismiss = { onNumericKeyboardTargetChange(null) },
                onApply = { typed ->
                    onWeightKeyboardApplied(typed)
                    onNumericKeyboardTargetChange(null)
                },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 25.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val bodyLoad = loadMode == LoadModeV2.BODYWEIGHT || loadMode == LoadModeV2.LASTRE || loadMode == LoadModeV2.ASSISTED
            val missingBodyWeight = bodyLoad && bodyWeightText.isBlank()
            val isRm = liveMode == LiveSetCardMode.RM
            val baseReferenceText = when {
                isRm -> "${rmValues.percent.toLiveNumberString()}% · RM ${rmValues.loadReference?.toLiveNumberString() ?: "—"} kg"
                missingBodyWeight -> "${liveLoadModeLabel(loadMode)} · añade tu peso corporal"
                bodyLoad -> "${liveLoadModeLabel(loadMode)} · corporal $bodyWeightText kg"
                else -> ghostSet?.let { previous ->
                    formatPreviousSetReference("Anterior", previous)
                } ?: thisSessionPreviousSet?.let { previous ->
                    formatPreviousSetReference(thisSessionPreviousSetLabel ?: "Esta sesión", previous)
                } ?: "Sin historial anterior"
            } + (if (!bodyLoad && exercise.loadEstimate != null) " · ${VariantLoadEstimates.PRESCRIPTION_LABEL}" else "")
            val referenceAnnotated = buildAnnotatedString {
                append(baseReferenceText)
                if (showingUneditedDownwardSuggestion && !bodyLoad && !isRm && !missingBodyWeight) {
                    withStyle(SpanStyle(color = downwardTint.copy(alpha = 0.85f))) {
                        append(" · ajustada")
                    }
                }
            }
            Text(
                text = referenceAnnotated,
                modifier = Modifier.weight(1f)
                    .then(if (missingBodyWeight) Modifier.clickable(role = Role.Button, onClick = onOpenLoadModeMenu) else Modifier)
                    .then(exercise.loadEstimate?.takeIf { !bodyLoad }?.let { estimate ->
                        Modifier.semantics { contentDescription = VariantLoadEstimates.accessibilityLabel(estimate, null) }
                    } ?: Modifier)
                    .testTag("live-card-load-reference"),
                style = TextStyle(fontFamily = WizardFonts.body, fontSize = 10.sp, lineHeight = 13.sp),
                color = if (missingBodyWeight) WizardColors.text else Ref02CardFaint,
            )
            // `.v2-reference > button`: el icono de historial (o la hoja del RM en una serie por porcentaje). Su zona táctil no crece
            // en vertical: invadiría la del chip de vídeo de la cabecera de la cantidad, justo debajo.
            val baseViewConfiguration = androidx.compose.ui.platform.LocalViewConfiguration.current
            val flatTouch = remember(baseViewConfiguration) {
                object : androidx.compose.ui.platform.ViewConfiguration by baseViewConfiguration {
                    override val minimumTouchTargetSize = androidx.compose.ui.unit.DpSize(48.dp, 0.dp)
                }
            }
            CompositionLocalProvider(androidx.compose.ui.platform.LocalViewConfiguration provides flatTouch) {
                Box(
                    Modifier.size(width = 28.dp, height = 25.dp)
                        .clickable(role = Role.Button) { if (isRm) onRmSheetOpenChange(true) else onShowHistory() }
                        .semantics { contentDescription = "Consultar referencia" }
                        .testTag("live-card-reference-history"),
                    contentAlignment = Alignment.Center,
                ) { Icon(KpknLineIcons.History, null, Modifier.size(14.dp), tint = Ref02CardMuted) }
            }
        }
    }
    if (rmSheetOpen) {
        LiveSheet(title = "Referencia de RM", onDismiss = { onRmSheetOpenChange(false) }, tag = "live-rm-sheet") {
            LiveRmFocus(
                rmValues,
                reportWeightText,
                onWeight = onRmWeightEntered,
                onPercent = onApplyRmPercent,
                onEstimatedReps = onEstimatedReps,
                onReference = onRmReferenceChanged,
                prLabel = prLabel,
                fallbackWeight = plannedWeightGhost,
                modeButton = modeButton,
            )
        }
    }
}

/** «Detalle del registro» (prototipo 02): sustituye a los popups de reps con ayuda, parciales y ROM. */
@Composable
private fun SetDetailSheetHost(
    visible: Boolean,
    exercise: Exercise,
    setIndex: Int,
    reportValueText: String,
    isFailedSet: Boolean,
    onCompleteReps: (String) -> Unit,
    partials: Int,
    onPartials: (Int) -> Unit,
    assistedReps: Int,
    onAssisted: (Int) -> Unit,
    romValue: Int?,
    onRomToggle: (Boolean) -> Unit,
    onRom: (Int) -> Unit,
    saveToProgram: Boolean,
    onSaveToProgramChange: ((Boolean) -> Unit)?,
    note: String,
    onNote: (String) -> Unit,
    onDismiss: () -> Unit,
    isTimeMode: Boolean,
    plannedRom: com.example.kpkn.data.models.PlannedRomTarget? = null,
    recordedRomTarget: com.example.kpkn.data.models.PlannedRomTarget? = null,
    onRecordedRomTargetChange: ((com.example.kpkn.data.models.PlannedRomTarget) -> Unit)? = null,
    availableSubTags: List<com.example.kpkn.data.models.WorkoutSubTag> = emptyList(),
    activeSubTagIds: List<String> = emptyList(),
    onToggleSubTag: ((String) -> Unit)? = null,
    defaultLoadStepKg: Double = com.example.kpkn.domain.calculations.LoadRounding.DEFAULT_INCREMENT_KG,
    preferredInputDockMode: com.example.kpkn.domain.workout.LiveInputDockMode =
        com.example.kpkn.domain.workout.LiveInputDockMode.LENS,
    onPreferredInputDockModeChange: (com.example.kpkn.domain.workout.LiveInputDockMode) -> Unit = {},
) {
    if (!visible) return
    LiveSetDetailSheet(
        exerciseName = displayWorkoutExerciseName(exercise),
        setLabel = (setIndex + 1).toString(),
        completeReps = reportValueText,
        onCompleteReps = onCompleteReps,
        partials = partials,
        onPartials = onPartials,
        assisted = assistedReps,
        onAssisted = onAssisted,
        romOn = romValue != null,
        rom = romValue,
        onRomToggle = onRomToggle,
        onRom = onRom,
        saveToProgram = saveToProgram,
        onSaveToProgramChange = onSaveToProgramChange,
        note = note,
        onNote = onNote,
        onDismiss = onDismiss,
        showCompleteReps = !isTimeMode,
        plannedRom = plannedRom,
        recordedRomTarget = recordedRomTarget,
        onRecordedRomTargetChange = onRecordedRomTargetChange,
        availableSubTags = availableSubTags,
        activeSubTagIds = activeSubTagIds,
        onToggleSubTag = onToggleSubTag,
    )
}

@Composable
private fun LegacyDetailRow(
    partials: Int,
    romValue: Int?,
    onRomChange: (Int) -> Unit,
    assistedReps: Int,
    tightCard: Boolean,
    quantityError: String?,
    effortHintVisible: Boolean,
    hasChosenReportedEffort: Boolean,
    reducedMotion: Boolean,
    hapticFeedbackEnabled: Boolean,
    onOpenDetails: () -> Unit,
    detailSheetHost: @Composable () -> Unit,
    plannedRom: com.example.kpkn.data.models.PlannedRomTarget? = null,
    recordedRomTarget: com.example.kpkn.data.models.PlannedRomTarget? = null,
    onRecordedRomTargetChange: ((com.example.kpkn.data.models.PlannedRomTarget) -> Unit)? = null,
) {
    // `.lv-det` / `.lv-rom` del lienzo. Sin ROM, el resumen de parciales y ayuda (o «Parciales, ayuda y ROM ›»); si hay que avisar, el
    // aviso en línea. Con ROM (el ejercicio lo registra: `Exercise.trackRom`, o se encendió en la hoja) ese mismo hueco lleva la banda
    // de 36 dp: ROM y valor, el deslizador de 10 a 100 % y «Detalle ›», que abre la hoja. La tarjeta no cambia de tamaño.
    val romOn = romValue != null
    val rowMin = if (tightCard) 26.dp else 27.dp
    val summary = buildList {
        if (partials > 0) add("+$partials parciales")
        if (assistedReps > 0) add("$assistedReps con ayuda")
    }.joinToString(" · ").ifBlank { "Parciales, ayuda y ROM" }
    val inlineError = quantityError ?: if (effortHintVisible && !hasChosenReportedEffort) "Marca tu esfuerzo antes de registrar." else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = rowMin)
            // Con la banda la fila no es un botón entera (arrastrar el deslizador no puede abrir la hoja): abre «Detalle ›».
            .then(if (inlineError == null && !romOn) Modifier.clickable(role = Role.Button, onClickLabel = "Abrir detalle del registro", onClick = onOpenDetails) else Modifier)
            .testTag("live-card-detail"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // El aviso en línea y el resumen se funden entre sí (nada aparece de golpe al marcar o al fallar el registro).
        Crossfade(
            targetState = inlineError,
            modifier = Modifier.weight(1f),
            animationSpec = if (reducedMotion) snap() else tween(200, easing = FastOutSlowInEasing),
            label = "live-card-detail-swap",
        ) { shownError ->
            if (shownError != null) {
                Text(shownError, Modifier.fillMaxWidth().testTag("live-card-inline-error").semantics { liveRegion = LiveRegionMode.Polite },
                    style = TextStyle(fontFamily = WizardFonts.body, fontSize = 10.sp, lineHeight = 13.sp), color = Color(0xFFFFB5AD))
            } else if (romOn) {
                // pulido:lv-A11 lv-T08
                RomBand(
                    value = romValue ?: LiveRomFullPercent,
                    onValueChange = onRomChange,
                    hasDetail = partials > 0 || assistedReps > 0,
                    onOpenDetail = onOpenDetails,
                    hapticsEnabled = hapticFeedbackEnabled,
                    plannedRom = plannedRom,
                    recordedRomTarget = recordedRomTarget,
                    onRecordedRomTargetChange = onRecordedRomTargetChange,
                )
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(summary, modifier = Modifier.weight(1f), style = TextStyle(fontFamily = WizardFonts.body, fontSize = 10.sp, lineHeight = 13.sp),
                        color = Ref02CardMuted)
                    Icon(KpknLineIcons.ChevronRight, null, tint = Ref02CardMuted, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
    detailSheetHost()
}

@Composable
private fun ValueStepperBlock(
    exercise: Exercise,
    setIndex: Int,
    sideKey: String,
    supportsIndependentSides: Boolean,
    selectedSide: String,
    leftValueGhost: String,
    rightValueGhost: String,
    plannedValueGhost: String,
    reportValueText: String,
    isFailedSet: Boolean,
    isAmrap: Boolean,
    amrapMinimumReps: Int?,
    plannedRepRange: RepRange?,
    plannedTarget: Int?,
    currentSet: ExerciseSet,
    legacyModeLayout: Boolean,
    resolvedPlannedUnitMode: UnitModeV2,
    isTimeMode: Boolean,
    timerRunning: Boolean,
    timerElapsedSeconds: Int,
    timerRemainingSeconds: Int,
    roomyStepper: Boolean,
    sessionAccentColor: Color,
    videoAnalysis: com.example.kpkn.screens.workout.SetVideoAnalysisUi?,
    onShowDetails: () -> Unit,
    onDismissDetails: () -> Unit,
    onApplyVideoResult: (com.example.kpkn.screens.workout.SetVideoAnalysisState.Suggest) -> Unit,
    onVideoCorrect: (com.example.kpkn.screens.workout.SetVideoAnalysisState.Mismatch) -> Unit,
    onVideoMarkFailure: () -> Unit,
    onOpenAnalysis: (String) -> Unit,
    onRetryAnalysis: ((String) -> Unit)?,
    onToggleTimer: () -> Unit,
    cardKeyboardFields: List<WorkoutKeyboardField>,
    onApplyCardKeyboardFields: (List<String>) -> Unit,
    onUpdateActiveValueText: (String) -> Unit,
    onManualTimeEntered: (Int) -> Unit,
    onUpdateRepsWheelCenter: (Int) -> Unit,
    numericKeyboardTarget: String?,
    onNumericKeyboardTargetChange: (String?) -> Unit,
    hapticFeedbackEnabled: Boolean,
    reducedMotion: Boolean,
    detailSheetHost: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    preferredInputDockMode: com.example.kpkn.domain.workout.LiveInputDockMode =
        com.example.kpkn.domain.workout.LiveInputDockMode.LENS,
    onPreferredInputDockModeChange: (com.example.kpkn.domain.workout.LiveInputDockMode) -> Unit = {},
) {
    val density = LocalDensity.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        var showVideoMenu by remember(exercise.id, setIndex, sideKey, videoAnalysis?.mediaId) { mutableStateOf(false) }
        // El plan frente a lo marcado (cabecera del carrusel de repeticiones). pulido:lv-A03
        val ghostForPlan = if (supportsIndependentSides) { if (selectedSide == "left") leftValueGhost else rightValueGhost } else plannedValueGhost
        val currentReps = if (isFailedSet) 0 else reportValueText.toIntOrNull() ?: ghostForPlan.toIntOrNull() ?: 0
        val planMinReps: Int? = if (isAmrap) amrapMinimumReps else (plannedRepRange?.min ?: plannedTarget?.takeIf { it > 0 })
        val planMaxReps: Int? = if (isAmrap) null else (plannedRepRange?.max ?: planMinReps)
        val repsPlanLabel = RepsCarouselMath.label(
            value = currentReps, min = planMinReps, max = planMaxReps, amrap = isAmrap, failed = isFailedSet,
            noPlan = if (isAmrap) (if (currentSet.purpose == com.example.kpkn.data.models.SetPurpose.CALIBRATOR) "0 reps permitido" else "Sin mínimo") else "",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (legacyModeLayout) 21.dp else 24.dp)
                .testTag("set_reps_header"),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    when (resolvedPlannedUnitMode) {
                        UnitModeV2.TIME -> "TIEMPO"
                        UnitModeV2.DISTANCE -> "DISTANCIA"
                        UnitModeV2.CUSTOM -> (exercise.customUnit?.takeIf { it.isNotBlank() } ?: "Cantidad").uppercase()
                        UnitModeV2.REPS -> if (legacyModeLayout) "REPETICIONES" else "REPS"
                    },
                    style = TextStyle(fontFamily = WizardFonts.body, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp),
                    color = Ref02CardMuted,
                )
                if (isTimeMode && !legacyModeLayout) {
                    // Ley 1 (LV8): lo que decía el temporizador debajo del todo, ya sin sitio en la tarjeta, va aquí en una línea.
                    val timerSupport = when {
                        timerRunning -> "Restan ${formatTime(timerRemainingSeconds)}"
                        timerElapsedSeconds > 0 -> "Registrado ${timerElapsedSeconds}s"
                        plannedTarget != null -> "Objetivo ${plannedTarget}s"
                        else -> null
                    }
                    timerSupport?.let { support ->
                        Text(
                            " · $support",
                            style = KpknType.caption.copy(fontSize = 11.sp, lineHeight = 14.sp),
                            color = if (timerRunning) sessionAccentColor else WizardColors.textFaint,
                            maxLines = 1,
                        )
                    }
                }
                if (!isTimeMode && !legacyModeLayout) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onShowDetails),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            KpknLineIcons.Plus,
                            contentDescription = "Detalle del registro: parciales, ayuda y ROM",
                            modifier = Modifier.size(12.dp),
                            tint = WizardColors.textMuted,
                        )
                        detailSheetHost()
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            // A la derecha de la cabecera: el reloj de la serie por tiempo o, en repeticiones, el plan frente a lo marcado
            // («Plan 4–6 ✓», «Plan 5 · −1», «Mínimo 8», «Serie fallida»). pulido:lv-J04
            if (resolvedPlannedUnitMode == UnitModeV2.REPS) {
                Row(
                    Modifier.semantics(mergeDescendants = true) {}.testTag(if (isAmrap) "amrap-purpose-badge" else "live-card-plan-label"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (repsPlanLabel.inPlan) Icon(KpknLineIcons.Check, null, Modifier.size(12.dp), tint = WizardColors.text)
                    Text(
                        repsPlanLabel.text,
                        style = TextStyle(fontFamily = WizardFonts.body, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "'tnum' 1, 'lnum' 1"),
                        color = if (repsPlanLabel.inPlan) WizardColors.text else Ref02CardFaint,
                        maxLines = 1, softWrap = false,
                    )
                }
            } else if (legacyModeLayout && isAmrap) {
                Text(
                    when {
                        amrapMinimumReps != null -> "Mínimo $amrapMinimumReps"
                        currentSet.purpose == com.example.kpkn.data.models.SetPurpose.CALIBRATOR -> "0 reps permitido"
                        else -> "Sin mínimo"
                    },
                    Modifier.testTag("amrap-purpose-badge"),
                    style = TextStyle(fontFamily = WizardFonts.body, fontSize = 10.sp), color = Ref02CardFaint,
                )
            }
            if (resolvedPlannedUnitMode == UnitModeV2.REPS) videoAnalysis?.let { analysis ->
                Box {
                    WorkoutVideoChip(
                        value = analysis,
                        onClick = {
                            onDismissDetails()
                            showVideoMenu = true
                        },
                        sessionAccentColor = sessionAccentColor,
                    )
                    if (showVideoMenu && analysis.state !is SetVideoAnalysisState.Unsupported) {
                        Popup(
                            popupPositionProvider = remember(density) {
                                WorkoutVideoMenuPositionProvider(with(density) { 14.dp.roundToPx() })
                            },
                            onDismissRequest = { showVideoMenu = false },
                            properties = PopupProperties(focusable = true),
                        ) {
                            WorkoutVideoRepsSuggestion(
                                value = analysis,
                                onUse = { result ->
                                    onApplyVideoResult(result)
                                    showVideoMenu = false
                                },
                                onCorrect = { onVideoCorrect(it); showVideoMenu = false },
                                onMarkFailure = {
                                    onVideoMarkFailure()
                                    showVideoMenu = false
                                },
                                onOpenAnalysis = { onOpenAnalysis(it); showVideoMenu = false },
                                onRetryAnalysis = onRetryAnalysis?.let { retry ->
                                    { id -> retry(id); showVideoMenu = false }
                                },
                                modifier = Modifier.width(264.dp)
                                    .testTag(WorkoutVideoMenuTag)
                                    .background(Color(0xFF151515), RoundedCornerShape(16.dp))
                                    .border(1.dp, WizardColors.text.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(if (legacyModeLayout) 0.dp else if (roomyStepper) 8.dp else 6.dp))

        if (isTimeMode) {
            val progress = plannedTarget?.takeIf { it > 0 }
                ?.let { (timerElapsedSeconds.toFloat() / it.toFloat()).coerceIn(0f, 1f) }
            val completedGoal = !timerRunning && progress == 1f
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF202020))
                        .border(1.dp, sessionAccentColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable(enabled = !isFailedSet, role = Role.Button, onClick = onToggleTimer)
                        .semantics { contentDescription = "Iniciar el cronómetro de la serie" }
                        .testTag("live-card-set-clock")
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        KpknLineIcons.Play,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = sessionAccentColor,
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        when {
                            completedGoal -> "Reiniciar (${formatTime(timerElapsedSeconds)})"
                            timerElapsedSeconds > 0 -> "Reanudar (${formatTime(timerElapsedSeconds)})"
                            plannedTarget != null && plannedTarget > 0 -> "Iniciar timer (${formatTime(plannedTarget)})"
                            else -> "Iniciar timer"
                        },
                        style = KpknType.action.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = WizardColors.text,
                    )
                }
            }
        }

        val quantityGhost = if (supportsIndependentSides) {
            if (selectedSide == "left") leftValueGhost else rightValueGhost
        } else {
            plannedValueGhost
        }
        if (legacyModeLayout && resolvedPlannedUnitMode != UnitModeV2.REPS) {
            // En una serie por tiempo, antes de arrancar el reloj el campo enseña el objetivo del plan (como la carga del plan).
            val timeNotStarted = isTimeMode && !timerRunning && timerElapsedSeconds == 0
            Ref02QuantityInput(
                value = if (isFailedSet) "0" else if (timeNotStarted && reportValueText == "0") "" else reportValueText,
                placeholder = quantityGhost.takeIf { it.isNotBlank() && it != "0" }
                    ?: plannedTarget?.takeIf { isTimeMode && it.toDouble() > 0.0 }?.let { it.toDouble().toLiveNumberString() },
                unit = when (resolvedPlannedUnitMode) {
                    UnitModeV2.TIME -> "s"
                    UnitModeV2.DISTANCE -> "m"
                    else -> exercise.customUnit?.takeIf { it.isNotBlank() } ?: "u"
                },
                decimal = resolvedPlannedUnitMode != UnitModeV2.REPS,
                allowColon = isTimeMode,
                fields = cardKeyboardFields,
                initialFieldIndex = 1,
                onApplyFields = onApplyCardKeyboardFields,
                enabled = !isFailedSet && !timerRunning,
                preferredInputDockMode = preferredInputDockMode,
                onPreferredInputDockModeChange = onPreferredInputDockModeChange,
                onValueChange = {
                    onUpdateActiveValueText(it)
                    if (isTimeMode) {
                        parseLiveDurationSeconds(it)?.let(onManualTimeEntered)
                    }
                },
                onStep = { step ->
                    val current = (if (isTimeMode) parseLiveDurationSeconds(reportValueText)?.toDouble() else null)
                        ?: reportValueText.replace(',', '.').toDoubleOrNull()
                        ?: quantityGhost.replace(',', '.').toDoubleOrNull() ?: 0.0
                    onUpdateActiveValueText(ref02Quantity((current + step).coerceAtLeast(0.0)))
                },
            )
        } else {
            // El ✓ lee las repeticiones del centro del carrusel: se mantiene en la cifra que se ve.
            SideEffect { onUpdateRepsWheelCenter(currentReps) }
            RepsCarousel(
                value = currentReps,
                onValueChange = { next ->
                    onUpdateActiveValueText(next.toString())
                    onUpdateRepsWheelCenter(next)
                },
                planMin = planMinReps,
                planMax = planMaxReps,
                amrap = isAmrap,
                failed = isFailedSet,
                lastValue = RepsCarouselMath.lastValue(currentReps, quantityGhost.toIntOrNull() ?: planMaxReps),
                modifier = Modifier.padding(top = 4.dp),
                enabled = !isFailedSet,
                belowPlanColor = sessionAccentColor,
                hapticsEnabled = hapticFeedbackEnabled,
                reducedMotion = reducedMotion,
                onCenterValueClick = { onNumericKeyboardTargetChange("reps") },
            )
            if (numericKeyboardTarget == "reps") {
                val repsOnlyField = WorkoutKeyboardField(
                    label = "REPS",
                    title = "Repeticiones",
                    initialValue = reportValueText,
                    allowDecimal = false,
                    kind = com.example.kpkn.domain.workout.LiveInputFieldKind.REPS,
                    previousValue = quantityGhost.takeIf { it.isNotBlank() && it != "—" },
                )
                WorkoutNumericKeyboardDialog(
                    title = "Repeticiones",
                    initialValue = reportValueText,
                    allowDecimal = false,
                    fields = listOf(repsOnlyField),
                    initialFieldIndex = 0,
                    showFieldTabs = false,
                    initialMode = preferredInputDockMode,
                    allowCustomLoadStep = false,
                    onModeChange = onPreferredInputDockModeChange,
                    onDismiss = { onNumericKeyboardTargetChange(null) },
                    onApply = { typed ->
                        onUpdateActiveValueText(typed)
                        onUpdateRepsWheelCenter(typed.toIntOrNull() ?: currentReps)
                        onNumericKeyboardTargetChange(null)
                    },
                )
            }
        }
    }
}

@Composable
private fun EffortBlock(
    effortScale: EffortScale,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    compact: Boolean,
    exerciseId: String,
    setIndex: Int,
    hapticFeedbackEnabled: Boolean,
    animate: Boolean,
    onClear: () -> Unit,
    onSwitchScale: ((IntensityMode) -> Unit)? = null,
) {
    // Pulido v1 (13): un solo esfuerzo, el del lienzo (`.lv-effb`); el viejo deslizador de fuego ya no se pinta.
    LiveEffortRange(
        scale = effortScale,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        compact = compact,
        modifier = Modifier.voiceFlightTarget(voiceFieldTargetKey(exerciseId, setIndex, VoiceFlightField.EFFORT)),
        hapticsEnabled = hapticFeedbackEnabled,
        // Un fotograma fijado (hojas de render y pruebas) o la tarjeta fuera de pantalla: el calor no corre.
        animate = animate,
        onClear = onClear,
        onSwitchScale = onSwitchScale,
    )
}

/** `.step-buttons button`: cuadro de esquinas 12 con relleno blanco al 3 % e icono gris de 15. */
@Composable
private fun Ref02StepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    width: Dp,
    height: Dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(width = width, height = height).clip(RoundedCornerShape(12.dp)).background(Color(0x07FFFFFF))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(15.dp), tint = Ref02CardMuted.copy(alpha = if (enabled) 1f else .4f)) }
}

/** `.v2-quantity-input`: la cantidad en Syne de 36 (ancho 130), su unidad y −/+ de 1 a la derecha. */
@Composable
private fun Ref02QuantityInput(
    value: String,
    placeholder: String?,
    unit: String,
    decimal: Boolean,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onStep: (Int) -> Unit,
    allowColon: Boolean = false,
    fields: List<WorkoutKeyboardField> = emptyList(),
    initialFieldIndex: Int = 1,
    onApplyFields: ((List<String>) -> Unit)? = null,
    contextValues: List<Pair<String, String>> = emptyList(),
    activeContextIndex: Int? = null,
    preferredInputDockMode: com.example.kpkn.domain.workout.LiveInputDockMode =
        com.example.kpkn.domain.workout.LiveInputDockMode.LENS,
    onPreferredInputDockModeChange: (com.example.kpkn.domain.workout.LiveInputDockMode) -> Unit = {},
) {
    var keyboardOpen by remember(unit, allowColon) { mutableStateOf(false) }
    val style = TextStyle(
        fontFamily = WizardFonts.display,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "'lnum' 1, 'tnum' 1",
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    Row(Modifier.fillMaxWidth().height(49.dp).testTag("live-card-quantity-input"), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            WorkoutNumericTriggerBox(
                value = value,
                enabled = enabled,
                description = "Cantidad registrada",
                onOpen = { keyboardOpen = true },
                modifier = Modifier.defaultMinSize(minWidth = 44.dp).widthIn(max = 130.dp),
                onSetText = onValueChange,
            ) {
                Text(
                    text = value.ifBlank { placeholder ?: "—" },
                    maxLines = 1,
                    softWrap = false,
                    style = style.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    color = if (value.isNotBlank() || placeholder != null) WizardColors.text else Ref02CardFaint,
                )
            }
            Text(
                text = unit,
                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                style = TextStyle(
                    fontFamily = WizardFonts.body,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "'lnum' 1, 'tnum' 1",
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                color = Ref02CardFaint,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Ref02StepButton(KpknLineIcons.Minus, "Reducir cantidad", 41.dp, 40.dp, enabled) { onStep(-1) }
            Ref02StepButton(KpknLineIcons.Plus, "Aumentar cantidad", 41.dp, 40.dp, enabled) { onStep(1) }
        }
    }
    if (keyboardOpen) {
        val initialDockQty = value.ifBlank { placeholder.orEmpty() }
        val qtyKind = if (allowColon) com.example.kpkn.domain.workout.LiveInputFieldKind.TIME_MM_SS
        else com.example.kpkn.domain.workout.LiveInputFieldKind.QUANTITY
        val selectedFromFields = fields.getOrNull(initialFieldIndex)
        val qtyOnlyField = (selectedFromFields ?: WorkoutKeyboardField(
            label = unit.uppercase(),
            title = "Cantidad registrada · $unit",
            initialValue = initialDockQty,
            allowDecimal = decimal,
            allowColon = allowColon,
            kind = qtyKind,
        )).let { base ->
            if (base.kind != qtyKind || base.allowColon != allowColon) {
                base.copy(
                    kind = qtyKind,
                    allowColon = allowColon,
                    initialValue = initialDockQty,
                    maxValue = com.example.kpkn.domain.workout.LiveInputDockEngine.defaultMaxValue(qtyKind),
                )
            } else {
                base.copy(initialValue = initialDockQty)
            }
        }
        WorkoutNumericKeyboardDialog(
            title = qtyOnlyField.title,
            initialValue = initialDockQty,
            allowDecimal = decimal,
            allowColon = allowColon,
            fields = listOf(qtyOnlyField),
            initialFieldIndex = 0,
            showFieldTabs = false,
            initialMode = preferredInputDockMode,
            allowCustomLoadStep = false,
            contextValues = contextValues,
            activeContextIndex = activeContextIndex,
            onModeChange = onPreferredInputDockModeChange,
            onDismiss = { keyboardOpen = false },
            onApply = onValueChange,
        )
    }
}

/** El reloj de la serie por tiempo en la cabecera de «TIEMPO» (`set-clock`): play/pausa y el tiempo. */
@Composable
private fun Ref02SetClockButton(running: Boolean, seconds: Int, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 26.dp).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (running) "Pausar el cronómetro de la serie" else "Iniciar el cronómetro de la serie" }
            .testTag("live-card-set-clock"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(if (running) KpknLineIcons.Pause else KpknLineIcons.Play, null, Modifier.size(13.dp), tint = Ref02CardMuted)
        Text("%d:%02d".format(seconds / 60, seconds % 60), style = TextStyle(fontFamily = WizardFonts.body, fontSize = 11.sp,
            fontFeatureSettings = "'tnum' 1"), color = Ref02CardMuted)
    }
}

/** Cantidad o carga con hasta tres decimales y coma (12,25 + 1 = 13,25): sin el recorte a un decimal de `toTrimmedNumberString`. */
private fun ref02Quantity(value: Double): String = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("es")).apply {
    isGroupingUsed = false
    maximumFractionDigits = 3
    minimumFractionDigits = 0
}.format(value)
