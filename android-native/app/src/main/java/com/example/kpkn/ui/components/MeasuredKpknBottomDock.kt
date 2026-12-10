package com.example.kpkn.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.kpkn.ui.design.KpknShape
import dev.chrisbanes.haze.HazeState

/**
 * Navigation dock with one measured occlusion value and pointer-pass-through guard. The safe-area inset and visual bottom margin stay
 * distinct modifier steps; the reported size includes both plus the bar itself.
 */
@Composable
internal fun MeasuredKpknBottomDock(
    hazeState: HazeState,
    onMeasuredHeightChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
    safeAreaInsets: WindowInsets = WindowInsets.navigationBars,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .zIndex(50f)
            .fillMaxWidth()
            .onSizeChanged { onMeasuredHeightChanged(it.height) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                    down.consume()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        event.changes
                            .filter { it.id == down.id }
                            .forEach { it.consume() }
                    } while (event.changes.any { it.id == down.id && it.pressed })
                }
            }
            .windowInsetsPadding(safeAreaInsets)
            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .kpknGlass(hazeState, KpknShape.island),
        content = content,
    )
}
