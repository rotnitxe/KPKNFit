package com.example.kpkn.screens.workout.technique.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.kpkn.domain.biomechanics.pose.LandmarkSample
import com.example.kpkn.domain.biomechanics.pose.PoseLandmark
import com.example.kpkn.screens.onboarding.design.WizardColors
import com.example.kpkn.screens.workout.technique.LiveFramingPreviewSnapshot
import com.example.kpkn.ui.design.KpknShape
import com.example.kpkn.ui.design.KpknType
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class TapTargetKind(val wireKey: String, val label: String) {
    PLATE("plate", "Disco"),
    OBJECT("object", "Objeto"),
    ATHLETE("athlete", "Atleta"),
}

data class TapTargetSelection(
    val kind: TapTargetKind,
    val xNorm: Float,
    val yNorm: Float,
    val radiusNorm: Float? = null,
)

private data class FittedPreviewRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

private val SKELETON_EDGES = listOf(
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
    PoseLandmark.LEFT_HIP to PoseLandmark.RIGHT_HIP,
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_HIP,
    PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_HIP,
    PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_ELBOW,
    PoseLandmark.LEFT_ELBOW to PoseLandmark.LEFT_WRIST,
    PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_ELBOW,
    PoseLandmark.RIGHT_ELBOW to PoseLandmark.RIGHT_WRIST,
    PoseLandmark.LEFT_HIP to PoseLandmark.LEFT_KNEE,
    PoseLandmark.LEFT_KNEE to PoseLandmark.LEFT_ANKLE,
    PoseLandmark.RIGHT_HIP to PoseLandmark.RIGHT_KNEE,
    PoseLandmark.RIGHT_KNEE to PoseLandmark.RIGHT_ANKLE,
)

private fun computeFittedRect(
    containerWidth: Float,
    containerHeight: Float,
    frameWidth: Int,
    frameHeight: Int,
): FittedPreviewRect {
    if (containerWidth <= 0f || containerHeight <= 0f) return FittedPreviewRect(0f, 0f, 1f, 1f)
    val aspect = if (frameWidth > 0 && frameHeight > 0) {
        frameWidth.toFloat() / frameHeight.toFloat()
    } else {
        9f / 16f
    }
    val containerAspect = containerWidth / containerHeight
    val fitW: Float
    val fitH: Float
    if (containerAspect > aspect) {
        fitH = containerHeight
        fitW = fitH * aspect
    } else {
        fitW = containerWidth
        fitH = fitW / aspect
    }
    val left = (containerWidth - fitW) * 0.5f
    val top = (containerHeight - fitH) * 0.5f
    return FittedPreviewRect(left, top, fitW, fitH)
}

internal fun classifyTapTarget(
    normX: Float,
    normY: Float,
    snapshot: LiveFramingPreviewSnapshot,
    needsPlate: Boolean,
): TapTargetSelection {
    val cx = normX.coerceIn(0f, 1f)
    val cy = normY.coerceIn(0f, 1f)

    snapshot.plateCandidate?.let { plate ->
        val dist = hypot((cx - plate.cx).toDouble(), (cy - plate.cy).toDouble())
        val gate = maxOf(plate.rx.toDouble(), 0.08) * 1.45
        if (dist <= gate) {
            return TapTargetSelection(
                kind = TapTargetKind.PLATE,
                xNorm = plate.cx.coerceIn(0f, 1f),
                yNorm = plate.cy.coerceIn(0f, 1f),
                radiusNorm = plate.rx.takeIf { it > 0f },
            )
        }
    }

    val torsoLandmarks = listOf(
        PoseLandmark.LEFT_SHOULDER,
        PoseLandmark.RIGHT_SHOULDER,
        PoseLandmark.LEFT_HIP,
        PoseLandmark.RIGHT_HIP,
    ).mapNotNull { lm ->
        snapshot.landmarks[lm]?.takeIf { it.visibility >= 0.30f && it.x.isFinite() && it.y.isFinite() }
    }
    if (torsoLandmarks.size >= 2) {
        val minX = torsoLandmarks.minOf { it.x } - 0.06f
        val maxX = torsoLandmarks.maxOf { it.x } + 0.06f
        val minY = torsoLandmarks.minOf { it.y } - 0.08f
        val maxY = torsoLandmarks.maxOf { it.y } + 0.06f
        if (cx in minX..maxX && cy in minY..maxY) {
            return TapTargetSelection(
                kind = TapTargetKind.ATHLETE,
                xNorm = cx,
                yNorm = cy,
                radiusNorm = null,
            )
        }
    }

    if (needsPlate) {
        val nearWrist = listOf(PoseLandmark.LEFT_WRIST, PoseLandmark.RIGHT_WRIST).any { lm ->
            val sample = snapshot.landmarks[lm]?.takeIf { it.visibility >= 0.30f && it.x.isFinite() && it.y.isFinite() }
                ?: return@any false
            hypot((cx - sample.x).toDouble(), (cy - sample.y).toDouble()) <= 0.12
        }
        if (nearWrist) {
            return TapTargetSelection(
                kind = TapTargetKind.PLATE,
                xNorm = cx,
                yNorm = cy,
                radiusNorm = 0.06f,
            )
        }
    }

    return TapTargetSelection(
        kind = TapTargetKind.OBJECT,
        xNorm = cx,
        yNorm = cy,
        radiusNorm = 0.055f,
    )
}

/**
 * Superposición ligera en la preparación (`!isRecording`): muestra el esqueleto detectado,
 * el anillo de disco automático y permite tocar el objeto, disco o atleta a seguir.
 */
@Composable
fun LiveTrackingPreviewOverlay(
    snapshot: LiveFramingPreviewSnapshot,
    needsPlate: Boolean,
    tapTarget: TapTargetSelection?,
    onSelectTapTarget: (TapTargetSelection) -> Unit,
    onClearTapTarget: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("technique_live_tracking_overlay")
            .pointerInput(snapshot, needsPlate) {
                detectTapGestures { offset ->
                    val rect = computeFittedRect(
                        size.width.toFloat(),
                        size.height.toFloat(),
                        snapshot.frameWidth,
                        snapshot.frameHeight,
                    )
                    if (rect.width <= 1f || rect.height <= 1f) return@detectTapGestures
                    val normX = ((offset.x - rect.left) / rect.width).coerceIn(0f, 1f)
                    val normY = ((offset.y - rect.top) / rect.height).coerceIn(0f, 1f)
                    onSelectTapTarget(classifyTapTarget(normX, normY, snapshot, needsPlate))
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rect = computeFittedRect(size.width, size.height, snapshot.frameWidth, snapshot.frameHeight)
            fun toScreen(s: LandmarkSample): Offset? {
                if (s.visibility < 0.30f || !s.x.isFinite() || !s.y.isFinite()) return null
                return Offset(rect.left + s.x * rect.width, rect.top + s.y * rect.height)
            }

            if (snapshot.landmarks.isNotEmpty()) {
                val edgeStroke = 2.dp.toPx()
                val edgeColor = Color(0x99F2EEE6)
                for ((a, b) in SKELETON_EDGES) {
                    val pa = snapshot.landmarks[a]?.let(::toScreen) ?: continue
                    val pb = snapshot.landmarks[b]?.let(::toScreen) ?: continue
                    drawLine(color = edgeColor, start = pa, end = pb, strokeWidth = edgeStroke)
                }
                val dotRadius = 3.dp.toPx()
                for ((lm, sample) in snapshot.landmarks) {
                    val p = toScreen(sample) ?: continue
                    val dotColor = if (lm == PoseLandmark.LEFT_WRIST || lm == PoseLandmark.RIGHT_WRIST) {
                        Color(0xFFD6FF47)
                    } else {
                        Color(0xCCF2EEE6)
                    }
                    drawCircle(color = dotColor, radius = dotRadius, center = p)
                }
            }

            snapshot.plateCandidate?.let { plate ->
                val center = Offset(rect.left + plate.cx * rect.width, rect.top + plate.cy * rect.height)
                val radiusPx = max(14.dp.toPx(), plate.rx * rect.width)
                drawCircle(
                    color = Color(0xFF4ADE80),
                    radius = radiusPx,
                    center = center,
                    style = Stroke(width = 2.dp.toPx(), pathEffect = dashEffect),
                )
                drawCircle(
                    color = Color(0xFF4ADE80),
                    radius = 3.dp.toPx(),
                    center = center,
                )
            }

            tapTarget?.let { target ->
                val center = Offset(rect.left + target.xNorm * rect.width, rect.top + target.yNorm * rect.height)
                val radiusPx = max(20.dp.toPx(), (target.radiusNorm ?: 0.055f) * min(rect.width, rect.height))
                val targetColor = when (target.kind) {
                    TapTargetKind.PLATE -> Color(0xFFFFD166)
                    TapTargetKind.OBJECT -> Color(0xFF60A5FA)
                    TapTargetKind.ATHLETE -> Color(0xFFD6FF47)
                }
                drawCircle(
                    color = targetColor,
                    radius = radiusPx,
                    center = center,
                    style = Stroke(width = 2.5.dp.toPx()),
                )
                val tick = 7.dp.toPx()
                drawLine(targetColor, Offset(center.x - tick, center.y), Offset(center.x + tick, center.y), 1.5.dp.toPx())
                drawLine(targetColor, Offset(center.x, center.y - tick), Offset(center.x, center.y + tick), 1.5.dp.toPx())
                // Subtle bracket frame around locked region
                drawRect(
                    color = targetColor.copy(alpha = 0.35f),
                    topLeft = Offset(center.x - radiusPx, center.y - radiusPx),
                    size = Size(radiusPx * 2f, radiusPx * 2f),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = dashEffect),
                )
            }
        }

        if (tapTarget != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .clickable(role = Role.Button, onClick = onClearTapTarget)
                    .semantics { contentDescription = "Quitar objetivo fijado: ${tapTarget.kind.label}" }
                    .testTag("technique_tap_target_chip"),
                shape = KpknShape.pill,
                color = Color(0xCC111111),
                border = BorderStroke(1.dp, Color(0x66FFD166)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Fijado: ${tapTarget.kind.label}  ×",
                        style = KpknType.chip,
                        color = WizardColors.text,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
