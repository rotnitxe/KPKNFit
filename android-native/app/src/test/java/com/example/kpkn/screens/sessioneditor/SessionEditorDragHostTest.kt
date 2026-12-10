package com.example.kpkn.screens.sessioneditor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.kpkn.screens.sessioneditor.design.edEditorDragAutoScrollDelta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionEditorDragHostTest {

    @Test
    fun gripRegistry_hitTestPrefersSmallestSpecificGripOnOverlap() {
        val registry = SessionEditorGripRegistry()
        val blockTarget = SessionEditorDragTarget.Exercise("p1", "m1", ExerciseDragScope.BLOCK)
        val memberTarget = SessionEditorDragTarget.Exercise("p1", "m1", ExerciseDragScope.INDIVIDUAL)

        registry.register("outer", blockTarget, Rect(0f, 0f, 100f, 200f))
        registry.register("inner", memberTarget, Rect(10f, 80f, 54f, 136f))

        val hit = registry.hitTest(Offset(30f, 100f))
        assertEquals("inner", hit?.key)
        assertEquals(memberTarget, hit?.target)
    }

    @Test
    fun gripRegistry_unregisterRemovesDisposedItem() {
        val registry = SessionEditorGripRegistry()
        val target = SessionEditorDragTarget.Part("p1")
        registry.register("part-header|p1", target, Rect(0f, 40f, 48f, 88f))
        assertEquals("part-header|p1", registry.hitTest(Offset(20f, 60f))?.key)

        registry.unregister("part-header|p1")
        assertNull(registry.hitTest(Offset(20f, 60f)))
    }

    @Test
    fun edEditorDragAutoScrollDelta_deadZoneInCenterAndSmoothRampAtEdges() {
        // Viewport top=100, bottom=900, density=1f -> topZone=76, bottomZone=88.
        assertEquals(0f, edEditorDragAutoScrollDelta(450f, 100f, 900f, 1f), 0f)
        assertEquals(0f, edEditorDragAutoScrollDelta(180f, 100f, 900f, 1f), 0f)
        assertEquals(0f, edEditorDragAutoScrollDelta(810f, 100f, 900f, 1f), 0f)

        val nearTop = edEditorDragAutoScrollDelta(138f, 100f, 900f, 1f)
        val atTop = edEditorDragAutoScrollDelta(100f, 100f, 900f, 1f)
        assertTrue(nearTop < 0f)
        assertEquals(-14f, atTop, 0.01f)
        assertTrue(nearTop > atTop)

        val nearBottom = edEditorDragAutoScrollDelta(856f, 100f, 900f, 1f)
        val atBottom = edEditorDragAutoScrollDelta(900f, 100f, 900f, 1f)
        assertTrue(nearBottom > 0f)
        assertEquals(14f, atBottom, 0.01f)
        assertTrue(nearBottom < atBottom)
    }
}
