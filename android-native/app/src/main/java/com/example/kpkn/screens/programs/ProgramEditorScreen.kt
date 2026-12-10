package com.example.kpkn.screens.programs

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kpkn.data.models.Program
import com.example.kpkn.data.models.ProgramEndMode
import com.example.kpkn.data.models.ProgramMode
import com.example.kpkn.data.repository.ProgramRepository
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.onboarding.design.WizardDarkSystemBars
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.LineCoverArt
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.LineCoverBackground
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.LineCoverSpec
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.LineCoverStyle
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.coverIdentityForProgram
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.lineBackgroundForPalette
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.lineCoverValue
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.lineStyleForStudioStyle
import com.example.kpkn.screens.onboarding.design.entreno.plan.cover.parseProgramStudioCover
import com.example.kpkn.screens.programdetail.components.HeroCoverKind
import com.example.kpkn.screens.programdetail.components.heroCoverKind
import com.example.kpkn.screens.programdetail.design.LienzoEyeIcon
import com.example.kpkn.screens.programdetail.design.LienzoTextAction
import com.example.kpkn.screens.programdetail.design.ProgramCoverPickOutcome
import com.example.kpkn.screens.programdetail.design.ProgramPoster
import com.example.kpkn.screens.programdetail.design.editableLineStyles
import com.example.kpkn.screens.programdetail.design.editableProgramModes
import com.example.kpkn.screens.programdetail.design.programModeLabel
import com.example.kpkn.screens.programdetail.design.resolvePickedProgramCover
import com.example.kpkn.ui.components.icons.KpknLineIcons
import com.example.kpkn.ui.design.KpknChip
import com.example.kpkn.ui.design.KpknIconButton
import com.example.kpkn.ui.design.KpknPrimaryPill
import com.example.kpkn.ui.design.KpknSecondaryPill
import com.example.kpkn.ui.design.KpknShape
import com.example.kpkn.ui.design.KpknSurface
import com.example.kpkn.ui.design.KpknTextField
import com.example.kpkn.ui.design.KpknType
import kotlinx.coroutines.launch

/**
 * Editor de programa DIRECTO (post-alta): nombre, modalidad, fin y portada en un solo
 * formulario con la estética oscura del lienzo v6, sin pasos ni wizard. Un alta nueva
 * no persiste hasta [ProgramEditorViewModel.save]; el guardado abre el detalle del programa.
 */
@Composable
fun ProgramEditorScreen(
    programId: String?,
    onSaved: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: ProgramEditorViewModel = rememberProgramEditorViewModel(),
) {
    WizardDarkSystemBars()
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(programId) { viewModel.initialize(programId) }
    LaunchedEffect(state.savedProgramId) {
        val savedId = state.savedProgramId
        if (savedId != null) onSaved(savedId)
    }

    val saveEnabled = !state.isSaving && !state.isLoading && !state.missingProgram

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WizardColors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        EditorHeader(
            title = if (state.isEditMode) "Editar programa" else "Nuevo programa",
            saveEnabled = saveEnabled,
            onBack = onBack,
            onSave = { viewModel.save() },
        )
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = WizardColors.text)
                }
            }
            state.missingProgram -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "El programa ya no existe.",
                        style = KpknType.body,
                        color = WizardColors.textMuted,
                    )
                    Spacer(Modifier.height(16.dp))
                    KpknSecondaryPill(text = "Volver", onClick = onBack)
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        EditorSectionCard("Nombre y descripción") {
                            BasicInfoSection(state, viewModel)
                        }
                    }
                    item {
                        EditorSectionCard("Modalidad") {
                            ModeSection(state, viewModel)
                        }
                    }
                    item {
                        EditorSectionCard("¿Cómo termina?") {
                            EndModeSection(state, viewModel)
                        }
                    }
                    item {
                        EditorSectionCard("Portada") {
                            CoverSection(state, viewModel)
                        }
                    }
                    state.error?.let { message ->
                        item {
                            Text(
                                text = message,
                                style = KpknType.caption,
                                color = WizardColors.danger,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                    item {
                        Spacer(Modifier.height(4.dp))
                        KpknPrimaryPill(
                            text = if (state.isSaving) "Guardando..." else "Guardar",
                            onClick = { viewModel.save() },
                            enabled = !state.isSaving,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberProgramEditorViewModel(): ProgramEditorViewModel {
    return viewModel {
        ProgramEditorViewModel(repository = ProgramRepository.getInstance())
    }
}

@Composable
private fun EditorHeader(
    title: String,
    saveEnabled: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KpknIconButton(
            icon = KpknLineIcons.ChevronLeft,
            contentDescription = "Volver",
            onClick = onBack,
        )
        Text(
            text = title,
            style = NewProgramTitleStyle,
            color = WizardColors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clip(KpknShape.pill)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = saveEnabled,
                    role = Role.Button,
                    onClick = onSave,
                )
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Guardar",
                style = KpknType.bodyStrong.copy(fontWeight = FontWeight.SemiBold),
                color = WizardColors.text.copy(alpha = if (saveEnabled) 1f else 0.38f),
            )
        }
    }
}

@Composable
private fun EditorSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KpknShape.module)
            .background(KpknSurface.module, KpknShape.module)
            .border(1.dp, KpknSurface.moduleBorder, KpknShape.module)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = KpknType.caption.copy(fontWeight = FontWeight.SemiBold),
            color = WizardColors.textMuted,
        )
        content()
    }
}

@Composable
private fun BasicInfoSection(state: ProgramEditorUiState, viewModel: ProgramEditorViewModel) {
    KpknTextField(
        value = state.name,
        onValueChange = { viewModel.setName(it) },
        label = "Nombre del programa",
        placeholder = "Ej. Fuerza e hipertrofia",
        singleLine = true,
        enabled = !state.isSaving,
    )
    KpknTextField(
        value = state.description,
        onValueChange = { viewModel.setDescription(it) },
        label = "Descripción (opcional)",
        placeholder = "Para qué es este programa",
        singleLine = false,
        minLines = 2,
        maxLines = 4,
        enabled = !state.isSaving,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModeSection(state: ProgramEditorUiState, viewModel: ProgramEditorViewModel) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        editableProgramModes.forEach { mode ->
            KpknChip(
                text = programModeLabel(mode),
                selected = state.mode == mode,
                onClick = { viewModel.setMode(mode) },
                enabled = !state.isSaving,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EndModeSection(state: ProgramEditorUiState, viewModel: ProgramEditorViewModel) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            ProgramEndMode.REPEATING to "Se repite",
            ProgramEndMode.HAS_END to "Tiene un final",
        ).forEach { (mode, label) ->
            KpknChip(
                text = label,
                selected = state.programEndMode == mode,
                onClick = { viewModel.setProgramEndMode(mode) },
                enabled = !state.isSaving,
            )
        }
    }
    Text(
        text = if (state.programEndMode == ProgramEndMode.REPEATING) {
            "Toda la estructura vuelve a empezar y el historial se guarda por ciclo."
        } else {
            "Al completar la estructura el programa se marca como finalizado."
        },
        style = KpknType.caption,
        color = WizardColors.textMuted,
    )
}

@Composable
private fun CoverSection(state: ProgramEditorUiState, viewModel: ProgramEditorViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var coverError by rememberSaveable(state.programId, state.pendingNewProgramId) { mutableStateOf<String?>(null) }
    val previewProgram = remember(state.programId, state.name, state.mode, state.coverImage) {
        Program(
            id = state.programId ?: state.pendingNewProgramId ?: "draft-cover",
            name = state.name.ifBlank { "Nuevo programa" },
            mode = state.mode,
            coverImage = state.coverImage,
        )
    }
    val previewIdentity = remember(previewProgram) { coverIdentityForProgram(previewProgram) }
    val studio = remember(state.coverImage) { parseProgramStudioCover(state.coverImage) }
    val hasPhoto = remember(state.coverImage) {
        heroCoverKind(state.coverImage, hasBundledCover = false) == HeroCoverKind.REMOTE
    }
    val selectedBackground = studio?.palette?.let(::lineBackgroundForPalette)
        ?: previewIdentity.lines?.background
        ?: LineCoverBackground.CARBON
    val selectedStyle = (studio?.style?.let(::lineStyleForStudioStyle)
        ?: previewIdentity.lines?.style?.takeIf { it != LineCoverStyle.SESION }
        ?: LineCoverStyle.PERFIL).takeUnless { hasPhoto }
    val baseSpec = remember(previewIdentity) {
        previewIdentity.lines ?: LineCoverSpec(LineCoverStyle.PERFIL, LineCoverBackground.CARBON, seed = 3)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            coverError = null
            val targetId = state.programId ?: state.pendingNewProgramId ?: "draft-cover"
            scope.launch {
                when (val outcome = resolvePickedProgramCover(context, targetId, uri)) {
                    is ProgramCoverPickOutcome.Success -> {
                        coverError = null
                        viewModel.setCoverImage(outcome.uriString)
                    }
                    is ProgramCoverPickOutcome.Failure -> {
                        coverError = outcome.message
                    }
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProgramPoster(
            identity = previewIdentity,
            photoUrl = state.coverImage.takeIf { hasPhoto },
            animate = false,
            width = 84.dp,
            height = 104.dp,
            radius = 18.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
            ) {
                LineCoverBackground.entries.forEach { bgOption ->
                    EditorBackgroundDot(
                        background = bgOption,
                        selected = !hasPhoto && selectedBackground == bgOption,
                        enabled = !state.isSaving,
                        onClick = {
                            coverError = null
                            val nextStyle = selectedStyle ?: LineCoverStyle.PERFIL
                            viewModel.setCoverImage(lineCoverValue(nextStyle, bgOption))
                        },
                    )
                }
            }
            EditorStyleGrid(
                base = baseSpec,
                background = selectedBackground,
                selected = selectedStyle,
                enabled = !state.isSaving,
                onSelect = { styleOption ->
                    coverError = null
                    viewModel.setCoverImage(lineCoverValue(styleOption, selectedBackground))
                },
            )
        }
    }
    LienzoTextAction(
        text = "Usar una foto",
        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        icon = LienzoEyeIcon,
        enabled = !state.isSaving,
    )
    coverError?.let { errorText ->
        Text(
            text = errorText,
            style = KpknType.caption,
            color = WizardColors.danger,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor_portada_error"),
        )
    }
}

@Composable
private fun EditorBackgroundDot(
    background: LineCoverBackground,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val bg = Color(background.bg)
    val accent = Color(background.accent)
    val ring = WizardColors.text
    Box(
        modifier = Modifier
            .size(26.dp)
            .drawBehind {
                if (selected) {
                    drawCircle(
                        color = ring,
                        radius = size.minDimension / 2f + 3.dp.toPx(),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    0f to bg,
                    0.5f to bg,
                    0.5f to accent,
                    1f to accent,
                    start = Offset.Zero,
                    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
                ),
                CircleShape,
            )
            .semantics {
                contentDescription = background.label
                this.selected = selected
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
    )
}

@Composable
private fun EditorStyleGrid(
    base: LineCoverSpec,
    background: LineCoverBackground,
    selected: LineCoverStyle?,
    enabled: Boolean,
    onSelect: (LineCoverStyle) -> Unit,
) {
    val ring = WizardColors.text
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        editableLineStyles.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { style ->
                    val on = style == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(4f / 5f)
                            .drawBehind {
                                if (on) {
                                    val gap = 2.dp.toPx()
                                    drawRoundRect(
                                        color = ring,
                                        topLeft = Offset(-gap, -gap),
                                        size = Size(size.width + gap * 2, size.height + gap * 2),
                                        cornerRadius = CornerRadius(10.dp.toPx()),
                                        style = Stroke(width = 2.dp.toPx()),
                                    )
                                }
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .semantics {
                                contentDescription = style.label
                                this.selected = on
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = enabled,
                                role = Role.RadioButton,
                            ) {
                                onSelect(style)
                            },
                    ) {
                        LineCoverArt(
                            spec = base.copy(style = style, background = background, weeks = 6),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
