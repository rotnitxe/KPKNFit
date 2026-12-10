package com.example.kpkn.screens.sessioneditor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull

internal const val SESSION_EDITOR_GRIP_HOLD_MILLIS = 180L
internal val SESSION_EDITOR_GRIP_CANCEL_DISTANCE = 14.dp

/** Target owned by a grip in the Session Editor list. */
internal sealed interface SessionEditorDragTarget {
    data class Exercise(
        val partId: String,
        val exerciseId: String,
        val scope: ExerciseDragScope,
    ) : SessionEditorDragTarget

    data class Part(val partId: String) : SessionEditorDragTarget
}

internal data class RegisteredDragGrip(
    val key: String,
    val target: SessionEditorDragTarget,
    val windowRect: Rect,
)

/**
 * Tracks screen-space hit areas for all visible drag grips so a single non-recycled
 * parent container (`sessionEditorDragHost`) owns the active gesture even when the source
 * `LazyColumn` item is scrolled off-screen and disposed during auto-scroll.
 */
@Stable
internal class SessionEditorGripRegistry {
    private val grips = LinkedHashMap<String, RegisteredDragGrip>()

    fun register(key: String, target: SessionEditorDragTarget, windowRect: Rect) {
        if (windowRect.width <= 0f || windowRect.height <= 0f) return
        grips[key] = RegisteredDragGrip(key = key, target = target, windowRect = windowRect)
    }

    fun unregister(key: String) {
        grips.remove(key)
    }

    fun hitTest(windowPoint: Offset): RegisteredDragGrip? {
        var best: RegisteredDragGrip? = null
        var bestArea = Float.MAX_VALUE
        for (entry in grips.values) {
            val rect = entry.windowRect
            if (rect.contains(windowPoint)) {
                val area = rect.width * rect.height
                if (area <= bestArea) {
                    best = entry
                    bestArea = area
                }
            }
        }
        return best
    }

    fun clear() {
        grips.clear()
    }
}

internal val LocalSessionEditorGripRegistry = compositionLocalOf<SessionEditorGripRegistry?> { null }

/**
 * Registers this grip's window bounds with [LocalSessionEditorGripRegistry] and
 * automatically unregisters when the composable leaves composition or is disabled.
 */
@Composable
internal fun Modifier.registerSessionEditorGrip(
    key: String,
    target: SessionEditorDragTarget,
    enabled: Boolean = true,
): Modifier {
    val registry = LocalSessionEditorGripRegistry.current
    DisposableEffect(registry, key, enabled) {
        if (!enabled) registry?.unregister(key)
        onDispose { registry?.unregister(key) }
    }
    if (registry == null || !enabled) return this
    return this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            registry.register(key, target, coords.boundsInWindow())
        }
    }
}

/**
 * Container-level drag recognizer attached outside `LazyColumn` so scrolling or item
 * recycling never cancels an in-flight drag coroutine.
 *
 * Only intercepts touches inside a registered grip after [SESSION_EDITOR_GRIP_HOLD_MILLIS].
 * Touches outside grips, or fast scrolls/swipes leaving the grip within the hold window,
 * are never consumed and flow untouched to `LazyColumn`, swipe-to-delete, and row clicks.
 */
internal fun Modifier.sessionEditorDragHost(
    registry: SessionEditorGripRegistry,
    enabled: Boolean,
    hostWindowOriginProvider: () -> Offset,
    haptics: HapticFeedback,
    onBeginDrag: (target: SessionEditorDragTarget, gripRect: Rect, pointerWindow: Offset) -> Boolean,
    onDragDelta: (target: SessionEditorDragTarget, windowDelta: Offset) -> Unit,
    onDragEnd: (target: SessionEditorDragTarget) -> Unit,
    onDragCancel: (target: SessionEditorDragTarget) -> Unit,
): Modifier = composed {
    val latestOrigin by rememberUpdatedState(hostWindowOriginProvider)
    val latestHaptics by rememberUpdatedState(haptics)
    val latestOnBegin by rememberUpdatedState(onBeginDrag)
    val latestOnDelta by rememberUpdatedState(onDragDelta)
    val latestOnEnd by rememberUpdatedState(onDragEnd)
    val latestOnCancel by rememberUpdatedState(onDragCancel)

    pointerInput(registry, enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val downWindow = latestOrigin() + down.position
            val hit = registry.hitTest(downWindow) ?: return@awaitEachGesture
            val cancelDistancePx = SESSION_EDITOR_GRIP_CANCEL_DISTANCE.toPx()

            var lastLocalPos = down.position
            var holdCancelled = false
            withTimeoutOrNull(SESSION_EDITOR_GRIP_HOLD_MILLIS) {
                while (!holdCancelled) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null ||
                        change.isConsumed ||
                        !change.pressed ||
                        (change.position - down.position).getDistance() > cancelDistancePx
                    ) {
                        holdCancelled = true
                    } else {
                        lastLocalPos = change.position
                    }
                }
            }
            if (holdCancelled) return@awaitEachGesture

            val startWindow = latestOrigin() + lastLocalPos
            if (!latestOnBegin(hit.target, hit.windowRect, startWindow)) {
                return@awaitEachGesture
            }
            latestHaptics.performHapticFeedback(HapticFeedbackType.LongPress)

            var prevWindow = startWindow
            var finished = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        finished = true
                        latestHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnEnd(hit.target)
                        break
                    }
                    change.consume()
                    val currentWindow = latestOrigin() + change.position
                    val delta = currentWindow - prevWindow
                    prevWindow = currentWindow
                    if (delta != Offset.Zero) {
                        latestOnDelta(hit.target, delta)
                    }
                }
            } finally {
                if (!finished) {
                    latestOnCancel(hit.target)
                }
            }
        }
    }
}
