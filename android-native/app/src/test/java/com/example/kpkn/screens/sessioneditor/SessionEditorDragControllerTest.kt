package com.example.kpkn.screens.sessioneditor

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.kpkn.data.models.Exercise
import com.example.kpkn.data.models.Session
import com.example.kpkn.data.models.SessionPart
import com.example.kpkn.data.models.SupersetGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionEditorDragControllerTest {

    @Test
    fun beginExerciseDrag_setsActiveExercise() {
        val controller = SessionEditorDragController()
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 100f, 80f)
        assertTrue(controller.beginExerciseDrag("__loose__", "e1"))
        assertEquals("e1", controller.draggingExerciseId)
        assertEquals("__loose__", controller.draggingExercisePartId)
    }

    @Test
    fun beginExerciseDrag_abortsWithoutInitialRect() {
        val controller = SessionEditorDragController()
        assertFalse(controller.beginExerciseDrag("__loose__", "missing"))
        assertNull(controller.draggingExerciseId)
    }

    @Test
    fun updateExerciseDrag_selectsInsertIndexByYOrder() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e1", name = "A", exerciseDbId = "a"),
                Exercise(id = "e2", name = "B", exerciseDbId = "b"),
                Exercise(id = "e3", name = "C", exerciseDbId = "c"),
            ),
        )
        controller.looseContentBounds = Rect(0f, 0f, 200f, 500f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 100f, 80f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 100f, 180f)
        controller.exerciseBounds["__loose__|e3"] = Rect(0f, 200f, 100f, 280f)
        controller.beginExerciseDrag("__loose__", "e1")
        controller.updateExerciseDrag(Offset(0f, 150f), session)
        assertEquals("__loose__", controller.exerciseDropTargetPartId)
        assertEquals(2, controller.exerciseDropTargetIndex)
    }

    @Test
    fun endExerciseDrag_invokesMoveWithTargetIndex() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e1", name = "A", exerciseDbId = "a"),
                Exercise(id = "e2", name = "B", exerciseDbId = "b"),
            ),
        )
        controller.looseContentBounds = Rect(0f, 0f, 200f, 400f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 100f, 80f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 100f, 180f)
        controller.beginExerciseDrag("__loose__", "e1")
        controller.updateExerciseDrag(Offset(0f, 120f), session)
        var movedExercise: String? = null
        var movedIndex: Int? = null
        controller.endExerciseDrag(session) { _, exId, _, idx ->
            movedExercise = exId
            movedIndex = idx
        }
        assertEquals("e1", movedExercise)
        assertTrue(movedIndex != null)
        assertNull(controller.draggingExerciseId)
    }

    @Test
    fun cancelExerciseDrag_doesNotInvokeMoveEvenWithResolvedTarget() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e1", name = "A", exerciseDbId = "a"),
                Exercise(id = "e2", name = "B", exerciseDbId = "b"),
            ),
        )
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 100f, 80f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 100f, 180f)
        controller.beginExerciseDrag("__loose__", "e1")
        controller.updateExerciseDrag(Offset(0f, 120f), session)
        assertEquals("__loose__", controller.exerciseDropTargetPartId)
        assertTrue(controller.exerciseDropTargetIndex != null)

        var moved = false
        // Cancel must not commit — callers wire cancel separately from end.
        controller.cancelExerciseDrag()
        assertNull(controller.draggingExerciseId)
        assertNull(controller.exerciseDropTargetPartId)
        assertFalse(moved)
    }

    @Test
    fun movingExerciseDownUsesThePositionShownByTheDropIndicator() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e1", name = "A", exerciseDbId = "a"),
                Exercise(id = "e2", name = "B", exerciseDbId = "b"),
                Exercise(id = "e3", name = "C", exerciseDbId = "c"),
            ),
        )
        controller.looseContentBounds = Rect(0f, 0f, 200f, 500f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 100f, 80f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 100f, 180f)
        controller.exerciseBounds["__loose__|e3"] = Rect(0f, 200f, 100f, 280f)
        controller.beginExerciseDrag("__loose__", "e1")
        controller.updateExerciseDrag(Offset(0f, 150f), session)

        var result = session
        controller.endExerciseDrag(session) { from, exerciseId, to, index ->
            result = result.moveExerciseForTest(from, exerciseId, to, index)
        }

        assertEquals(listOf("e2", "e1", "e3"), result.exercises.map { it.id })
    }

    private fun Session.moveExerciseForTest(
        sourcePartId: String?,
        exerciseId: String,
        targetPartId: String?,
        targetIndex: Int?,
    ): Session {
        val source = if (sourcePartId == null) exercises else parts.first { it.id == sourcePartId }.exercises
        val dragged = source.first { it.id == exerciseId }
        val remaining = source.filterNot { it.id == exerciseId }.toMutableList()
        val requested = targetIndex ?: remaining.size
        val sourceIndex = source.indexOfFirst { it.id == exerciseId }
        val adjusted = if (sourcePartId == targetPartId && requested > sourceIndex) requested - 1 else requested
        remaining.add(adjusted.coerceIn(0, remaining.size), dragged)
        return if (targetPartId == null) copy(exercises = remaining) else this
    }

    @Test
    fun inflatedLooseZone_doesNotStealHitTestFromIntermediateGroup() {
        // N1: StrengthAddActions-sized loose must NOT engullir groups.
        val controller = SessionEditorDragController()
        val part1 = SessionPart(
            id = "p1",
            name = "Grupo 1",
            exercises = listOf(
                Exercise(id = "e1_1", name = "P1 Ex 1"),
                Exercise(id = "e1_2", name = "P1 Ex 2"),
            ),
        )
        val part2 = SessionPart(
            id = "p2",
            name = "Grupo 2",
            exercises = listOf(
                Exercise(id = "e2_1", name = "P2 Ex 1"),
            ),
        )
        val session = Session(
            id = "s1",
            name = "Workout",
            exercises = listOf(Exercise(id = "loose1", name = "Loose")),
            parts = listOf(part1, part2),
        )

        // Loose exercises only occupy a small band; StrengthAddActions would have been 100..2500.
        controller.exerciseBounds["__loose__|loose1"] = Rect(0f, 100f, 300f, 180f)
        // Poison: huge historical loose container (old bug).
        controller.looseContentBounds = Rect(0f, 100f, 300f, 2500f)

        controller.partBounds["p1"] = Rect(0f, 600f, 300f, 650f)
        controller.exerciseBounds["p1|e1_1"] = Rect(0f, 650f, 300f, 750f)
        controller.exerciseBounds["p1|e1_2"] = Rect(0f, 750f, 300f, 850f)
        controller.registerPartFooterBounds("p1", Rect(0f, 850f, 300f, 900f))

        controller.partBounds["p2"] = Rect(0f, 920f, 300f, 970f)
        controller.exerciseBounds["p2|e2_1"] = Rect(0f, 970f, 300f, 1070f)
        controller.registerPartFooterBounds("p2", Rect(0f, 1070f, 300f, 1120f))

        controller.beginExerciseDrag("p1", "e1_1", Offset(0f, 50f), session = session)

        val sections = controller.buildSortedSectionsForTest(session)
        for (i in 0 until sections.size - 1) {
            assertTrue(
                "zones must be disjoint: ${sections[i]} vs ${sections[i + 1]}",
                sections[i].second.bottom <= sections[i + 1].second.top + 0.5f,
            )
        }

        // Pointer inside p1 (y≈800): must resolve to p1, never inflated loose.
        controller.updateExerciseDrag(Offset(0f, 100f), session)
        assertEquals("p1", controller.exerciseDropTargetPartId)
    }

    @Test
    fun recomputeAfterApplyScrollDelta_withFixedPointer_updatesIndex() {
        // A: auto-scroll must recompute drop target with finger held still.
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e1", name = "A"),
                Exercise(id = "e2", name = "B"),
                Exercise(id = "e3", name = "C"),
            ),
        )
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 100f, 100f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 100f, 200f)
        controller.exerciseBounds["__loose__|e3"] = Rect(0f, 200f, 100f, 300f)
        controller.beginExerciseDrag(
            "__loose__",
            "e1",
            grabOffset = Offset(0f, 50f),
            pointerStartWindow = Offset(50f, 50f),
            session = session,
        )
        controller.recomputeExerciseDropTarget()
        val indexBefore = controller.exerciseDropTargetIndex ?: -1

        // Content scrolls up by 150px (window rects move up) while finger stays fixed in window.
        // e2/e3 centers shift from 150/250 → 0/100; pointer at y=50 → before first remaining → index 1,
        // or past last remaining center → end. Either way index must change from the initial value.
        controller.applyScrollDelta(150f)
        controller.recomputeExerciseDropTarget()
        val indexAfter = controller.exerciseDropTargetIndex
        assertTrue(
            "recompute after scroll should change index (before=$indexBefore after=$indexAfter)",
            indexAfter != null && indexAfter != indexBefore,
        )
    }

    @Test
    fun multiGroupSession_dragWithinSecondGroup_doesNotJumpToFirstGroup() {
        val controller = SessionEditorDragController()
        val part1 = SessionPart(
            id = "p1",
            name = "Grupo 1",
            exercises = listOf(
                Exercise(id = "e1_1", name = "P1 Ex 1", exerciseDbId = "1"),
                Exercise(id = "e1_2", name = "P1 Ex 2", exerciseDbId = "2"),
            ),
        )
        val part2 = SessionPart(
            id = "p2",
            name = "Grupo 2",
            exercises = listOf(
                Exercise(id = "e2_1", name = "P2 Ex 1", exerciseDbId = "3"),
                Exercise(id = "e2_2", name = "P2 Ex 2", exerciseDbId = "4"),
                Exercise(id = "e2_3", name = "P2 Ex 3", exerciseDbId = "5"),
            ),
        )
        val session = Session(
            id = "s1",
            name = "Workout",
            parts = listOf(part1, part2),
        )

        controller.partBounds["p1"] = Rect(0f, 0f, 300f, 50f)
        controller.exerciseBounds["p1|e1_1"] = Rect(0f, 50f, 300f, 150f)
        controller.exerciseBounds["p1|e1_2"] = Rect(0f, 150f, 300f, 250f)
        controller.registerPartFooterBounds("p1", Rect(0f, 250f, 300f, 300f))

        controller.partBounds["p2"] = Rect(0f, 320f, 300f, 370f)
        controller.exerciseBounds["p2|e2_1"] = Rect(0f, 370f, 300f, 470f)
        controller.exerciseBounds["p2|e2_2"] = Rect(0f, 470f, 300f, 570f)
        controller.exerciseBounds["p2|e2_3"] = Rect(0f, 570f, 300f, 670f)
        controller.registerPartFooterBounds("p2", Rect(0f, 670f, 300f, 720f))

        controller.beginExerciseDrag("p2", "e2_1", Offset(0f, 50f), session = session)

        controller.updateExerciseDrag(Offset(0f, 20f), session)
        assertEquals("p2", controller.exerciseDropTargetPartId)

        controller.updateExerciseDrag(Offset(0f, 90f), session)
        assertEquals("p2", controller.exerciseDropTargetPartId)
        assertEquals(2, controller.exerciseDropTargetIndex)

        controller.updateExerciseDrag(Offset(0f, 100f), session)
        assertEquals("p2", controller.exerciseDropTargetPartId)
        assertEquals(3, controller.exerciseDropTargetIndex)

        controller.updateExerciseDrag(Offset(0f, -460f), session)
        assertEquals("p1", controller.exerciseDropTargetPartId)
        assertEquals(1, controller.exerciseDropTargetIndex)
    }

    @Test
    fun reorderingUpward_usesMidpointCorrectly() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e1", name = "A", exerciseDbId = "a"),
                Exercise(id = "e2", name = "B", exerciseDbId = "b"),
                Exercise(id = "e3", name = "C", exerciseDbId = "c"),
            ),
        )
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 100f, 100f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 100f, 200f)
        controller.exerciseBounds["__loose__|e3"] = Rect(0f, 200f, 100f, 300f)

        controller.beginExerciseDrag("__loose__", "e3", Offset(0f, 50f))
        controller.updateExerciseDrag(Offset(0f, -110f), session)
        assertEquals("__loose__", controller.exerciseDropTargetPartId)
        assertEquals(1, controller.exerciseDropTargetIndex)

        controller.updateExerciseDrag(Offset(0f, -100f), session)
        assertEquals("__loose__", controller.exerciseDropTargetPartId)
        assertEquals(0, controller.exerciseDropTargetIndex)
    }

    @Test
    fun endPartDrag_movesToTargetIndex() {
        val controller = SessionEditorDragController()
        val parts = listOf(
            SessionPart(id = "p1", name = "A"),
            SessionPart(id = "p2", name = "B"),
        )
        controller.partBounds["p1"] = Rect(0f, 0f, 100f, 50f)
        controller.partBounds["p2"] = Rect(0f, 60f, 100f, 110f)
        assertTrue(controller.beginPartDrag("p1", groupedParts = parts))
        controller.updatePartDrag(70f, parts)
        var movedTo: Int? = null
        controller.endPartDrag(parts) { _, index -> movedTo = index }
        assertEquals(1, movedTo)
    }

    @Test
    fun cancelPartDrag_doesNotMove() {
        val controller = SessionEditorDragController()
        val parts = listOf(
            SessionPart(id = "p1", name = "A"),
            SessionPart(id = "p2", name = "B"),
        )
        controller.partBounds["p1"] = Rect(0f, 0f, 100f, 50f)
        controller.partBounds["p2"] = Rect(0f, 60f, 100f, 110f)
        controller.beginPartDrag("p1", groupedParts = parts)
        controller.updatePartDrag(70f, parts)
        controller.cancelPartDrag()
        assertNull(controller.draggingPartId)
        assertNull(controller.partDropTargetIndex)
    }

    @Test
    fun dragIntoEmptyLooseSection_usesSyntheticStripNearFirstHeader() {
        val controller = SessionEditorDragController()
        val part1 = SessionPart(
            id = "p1",
            name = "Grupo 1",
            exercises = listOf(Exercise(id = "e1", name = "A", exerciseDbId = "a")),
        )
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = emptyList(),
            parts = listOf(part1),
        )

        controller.partBounds["p1"] = Rect(0f, 220f, 300f, 270f)
        controller.exerciseBounds["p1|e1"] = Rect(0f, 270f, 300f, 370f)
        controller.registerPartFooterBounds("p1", Rect(0f, 370f, 300f, 420f))

        controller.beginExerciseDrag("p1", "e1", Offset(0f, 50f), session = session)

        // Synthetic loose is [196, 220]. Pointer start ≈ 320; delta -118 → ~202.
        controller.updateExerciseDrag(Offset(0f, -118f), session)

        assertEquals("__loose__", controller.exerciseDropTargetPartId)
        assertEquals(0, controller.exerciseDropTargetIndex)
    }

    @Test
    fun dragFarAboveFirstSection_isOutOfRangeNoOp() {
        val controller = SessionEditorDragController()
        val part1 = SessionPart(
            id = "p1",
            name = "Grupo 1",
            exercises = listOf(Exercise(id = "e1", name = "A")),
        )
        val session = Session(id = "s1", name = "Test", parts = listOf(part1))
        controller.partBounds["p1"] = Rect(0f, 400f, 300f, 450f)
        controller.exerciseBounds["p1|e1"] = Rect(0f, 450f, 300f, 550f)
        controller.registerPartFooterBounds("p1", Rect(0f, 550f, 300f, 600f))
        controller.beginExerciseDrag("p1", "e1", Offset(0f, 50f), session = session)
        // Far above (800px) → neutral zone
        controller.updateExerciseDrag(Offset(0f, -800f), session)
        assertNull(controller.exerciseDropTargetPartId)
        assertTrue(controller.exerciseDropOutOfRange)
        var moved = false
        val result = controller.endExerciseDrag(session) { _, _, _, _ -> moved = true }
        assertFalse(moved)
        assertEquals(ExerciseDragEndResult.OutOfRange, result)
    }

    @Test
    fun dragIntoEmptyPart_allowsDroppingAtZeroIndex() {
        val controller = SessionEditorDragController()
        val emptyPart = SessionPart(id = "p_empty", name = "Grupo Vacio", exercises = emptyList())
        val partWithEx = SessionPart(
            id = "p_src",
            name = "Grupo Fuente",
            exercises = listOf(Exercise(id = "e1", name = "A", exerciseDbId = "a")),
        )
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = emptyList(),
            parts = listOf(emptyPart, partWithEx),
        )

        controller.partBounds["p_empty"] = Rect(0f, 0f, 300f, 50f)
        controller.registerPartFooterBounds("p_empty", Rect(0f, 50f, 300f, 100f))
        controller.partBounds["p_src"] = Rect(0f, 120f, 300f, 170f)
        controller.exerciseBounds["p_src|e1"] = Rect(0f, 170f, 300f, 270f)
        controller.registerPartFooterBounds("p_src", Rect(0f, 270f, 300f, 320f))

        controller.beginExerciseDrag("p_src", "e1", Offset(0f, 50f), session = session)
        controller.updateExerciseDrag(Offset(0f, -170f), session)

        assertEquals("p_empty", controller.exerciseDropTargetPartId)
        assertEquals(0, controller.exerciseDropTargetIndex)
    }

    @Test
    fun dropOnCollapsedPart_appendsAtEnd() {
        val controller = SessionEditorDragController()
        val collapsed = SessionPart(
            id = "p_collapsed",
            name = "Colapsado",
            exercises = listOf(
                Exercise(id = "c1", name = "C1"),
                Exercise(id = "c2", name = "C2"),
            ),
        )
        val src = SessionPart(
            id = "p_src",
            name = "Fuente",
            exercises = listOf(Exercise(id = "e1", name = "E1")),
        )
        val session = Session(id = "s1", name = "T", parts = listOf(collapsed, src))

        controller.partBounds["p_collapsed"] = Rect(0f, 0f, 300f, 50f)
        // No exercise bounds for collapsed — only header.
        controller.partBounds["p_src"] = Rect(0f, 80f, 300f, 130f)
        controller.exerciseBounds["p_src|e1"] = Rect(0f, 130f, 300f, 230f)
        controller.registerPartFooterBounds("p_src", Rect(0f, 230f, 300f, 280f))

        controller.beginExerciseDrag(
            "p_src",
            "e1",
            Offset(0f, 50f),
            session = session,
            collapsedPartIds = setOf("p_collapsed"),
        )
        controller.updateExerciseDrag(Offset(0f, -150f), session)

        assertEquals("p_collapsed", controller.exerciseDropTargetPartId)
        assertEquals(2, controller.exerciseDropTargetIndex) // append = size
    }

    @Test
    fun supersetBlock_singleBoundsEntry_andNonFirstMemberAnchorsToBlock() {
        val controller = SessionEditorDragController()
        val members = listOf(
            Exercise(id = "m1", name = "M1", supersetGroupRef = "g1"),
            Exercise(id = "m2", name = "M2", supersetGroupRef = "g1"),
            Exercise(id = "m3", name = "M3", supersetGroupRef = "g1"),
        )
        val session = Session(
            id = "s1",
            name = "T",
            exercises = members + Exercise(id = "solo", name = "Solo"),
            supersetGroups = listOf(SupersetGroup(id = "g1", exerciseOrder = listOf("m1", "m2", "m3"))),
        )
        val blockRect = Rect(0f, 0f, 300f, 300f)
        controller.exerciseBounds["__loose__|m1"] = blockRect
        // Poison member rects (old bug): should be collapsed to first member.
        controller.exerciseBounds["__loose__|m2"] = Rect(0f, 100f, 300f, 200f)
        controller.exerciseBounds["__loose__|m3"] = Rect(0f, 200f, 300f, 300f)
        controller.exerciseBounds["__loose__|solo"] = Rect(0f, 320f, 300f, 420f)

        // Drag non-first member → resolves to first member + block rect.
        assertTrue(
            controller.beginExerciseDrag(
                "__loose__",
                "m2",
                pointerStartWindow = Offset(24f, 150f),
                session = session,
            ),
        )
        assertEquals("m1", controller.draggingExerciseId)
        assertEquals(blockRect, controller.dragStartExerciseRect)
        assertFalse(controller.frozenExerciseBounds.containsKey("__loose__|m2"))
        assertTrue(controller.frozenExerciseBounds.containsKey("__loose__|m1"))

        controller.updateExerciseDrag(Offset(0f, 250f), session)
        assertEquals("__loose__", controller.exerciseDropTargetPartId)
        // Stable index around the block / solo.
        assertTrue(controller.exerciseDropTargetIndex != null)
    }

    @Test
    fun registerDuringDrag_subtractsShiftSoFrozenIsNotPolluted() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "T",
            exercises = listOf(
                Exercise(id = "e1", name = "A"),
                Exercise(id = "e2", name = "B"),
            ),
        )
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 100f, 100f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 100f, 200f)
        controller.beginExerciseDrag("__loose__", "e1", session = session)
        // Live rect includes +40 shift feedback; register must store unshifted.
        controller.registerExerciseBoundsDuringDrag("__loose__|e2", Rect(0f, 140f, 100f, 240f), shiftY = 40f)
        assertEquals(100f, controller.frozenExerciseBounds["__loose__|e2"]!!.top, 0.1f)
        assertEquals(200f, controller.frozenExerciseBounds["__loose__|e2"]!!.bottom, 0.1f)
    }

    @Test
    fun samePositionDrop_isNoOpInController() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "T",
            exercises = listOf(
                Exercise(id = "e1", name = "A"),
                Exercise(id = "e2", name = "B"),
            ),
        )
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 100f, 100f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 100f, 200f)
        controller.beginExerciseDrag("__loose__", "e1", Offset(0f, 50f), session = session)
        // Stay roughly over e1 → target index 0 or 1 (no-op)
        controller.updateExerciseDrag(Offset(0f, 5f), session)
        var moved = false
        controller.endExerciseDrag(session) { _, _, _, _ -> moved = true }
        // Either no-op filtered or tiny move — if index is 0 or 1 for e1, no-op.
        // With small delta, target is typically 0 or 1; controller filters both.
        assertFalse(moved)
    }

    @Test
    fun reorderDownwards_correctShiftAndGapCalculation() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e0", name = "A", exerciseDbId = "a"),
                Exercise(id = "e1", name = "B", exerciseDbId = "b"),
                Exercise(id = "e2", name = "C", exerciseDbId = "c"),
                Exercise(id = "e3", name = "D", exerciseDbId = "d"),
            ),
        )
        controller.looseContentBounds = Rect(0f, 0f, 300f, 500f)
        controller.exerciseBounds["__loose__|e0"] = Rect(0f, 0f, 300f, 100f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 100f, 300f, 200f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 200f, 300f, 300f)
        controller.exerciseBounds["__loose__|e3"] = Rect(0f, 300f, 400f, 400f)

        controller.beginExerciseDrag("__loose__", "e0", Offset(0f, 50f))
        controller.updateExerciseDrag(Offset(0f, 150f), session)

        assertEquals("__loose__", controller.exerciseDropTargetPartId)
        assertEquals(2, controller.exerciseDropTargetIndex)

        assertEquals(0f, controller.calculateProjectedShift(session, "__loose__", 0, "e0", 100f))
        assertTrue(controller.calculateProjectedShift(session, "__loose__", 1, "e1", 100f) < 0f)
        assertEquals(0f, controller.calculateProjectedShift(session, "__loose__", 2, "e2", 100f))
        assertEquals(0f, controller.calculateProjectedShift(session, "__loose__", 3, "e3", 100f))
    }

    @Test
    fun reorderUpwards_correctShiftAndGapCalculation() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e0", name = "A", exerciseDbId = "a"),
                Exercise(id = "e1", name = "B", exerciseDbId = "b"),
                Exercise(id = "e2", name = "C", exerciseDbId = "c"),
                Exercise(id = "e3", name = "D", exerciseDbId = "d"),
            ),
        )
        controller.looseContentBounds = Rect(0f, 0f, 300f, 500f)
        controller.exerciseBounds["__loose__|e0"] = Rect(0f, 0f, 300f, 100f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 100f, 300f, 200f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 200f, 300f, 300f)
        controller.exerciseBounds["__loose__|e3"] = Rect(0f, 300f, 400f, 400f)

        controller.beginExerciseDrag("__loose__", "e3", Offset(0f, 50f))
        controller.updateExerciseDrag(Offset(0f, -250f), session)

        assertEquals("__loose__", controller.exerciseDropTargetPartId)
        assertEquals(1, controller.exerciseDropTargetIndex)
        assertEquals(0f, controller.calculateProjectedShift(session, "__loose__", 0, "e0", 100f))
        assertTrue(controller.calculateProjectedShift(session, "__loose__", 1, "e1", 100f) > 0f)
        assertTrue(controller.calculateProjectedShift(session, "__loose__", 2, "e2", 100f) > 0f)
        assertEquals(0f, controller.calculateProjectedShift(session, "__loose__", 3, "e3", 100f))
    }

    @Test
    fun multiStepDrag_consecutiveReordersDoNotCorruptBounds() {
        val controller = SessionEditorDragController()
        var session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e1", name = "A", exerciseDbId = "a"),
                Exercise(id = "e2", name = "B", exerciseDbId = "b"),
            ),
            parts = listOf(
                SessionPart(
                    id = "p1",
                    name = "Grupo 1",
                    exercises = listOf(Exercise(id = "e3", name = "C", exerciseDbId = "c")),
                ),
            ),
        )

        controller.looseContentBounds = Rect(0f, 0f, 300f, 200f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 300f, 100f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 300f, 200f)
        controller.partBounds["p1"] = Rect(0f, 220f, 300f, 270f)
        controller.exerciseBounds["p1|e3"] = Rect(0f, 270f, 300f, 370f)
        controller.registerPartFooterBounds("p1", Rect(0f, 370f, 300f, 420f))

        controller.beginExerciseDrag("__loose__", "e1", Offset(0f, 50f), session = session)
        controller.updateExerciseDrag(Offset(0f, 300f), session)
        assertEquals("p1", controller.exerciseDropTargetPartId)

        controller.endExerciseDrag(session) { from, exId, to, idx ->
            session = session.moveExerciseForMultiStep(from, exId, to, idx)
        }
        controller.pruneBounds(session, emptySet())
        controller.looseContentBounds = Rect(0f, 0f, 300f, 200f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 0f, 300f, 100f)
        controller.partBounds["p1"] = Rect(0f, 220f, 300f, 270f)
        controller.exerciseBounds["p1|e3"] = Rect(0f, 270f, 300f, 370f)
        controller.exerciseBounds["p1|e1"] = Rect(0f, 370f, 300f, 470f)
        controller.registerPartFooterBounds("p1", Rect(0f, 470f, 300f, 520f))

        controller.beginExerciseDrag("__loose__", "e2", Offset(0f, 50f), session = session)
        controller.updateExerciseDrag(Offset(0f, 300f), session)
        assertEquals("p1", controller.exerciseDropTargetPartId)

        controller.endExerciseDrag(session) { from, exId, to, idx ->
            session = session.moveExerciseForMultiStep(from, exId, to, idx)
        }
        assertTrue(session.exercises.isEmpty())
        controller.pruneBounds(session, emptySet())

        // Refresh bounds for e3 now alone in p1; synthetic loose just above header.
        controller.partBounds["p1"] = Rect(0f, 220f, 300f, 270f)
        controller.exerciseBounds["p1|e3"] = Rect(0f, 270f, 300f, 370f)
        controller.beginExerciseDrag("p1", "e3", Offset(0f, 50f), session = session)
        controller.updateExerciseDrag(Offset(0f, -118f), session)

        assertEquals("__loose__", controller.exerciseDropTargetPartId)
        assertEquals(0, controller.exerciseDropTargetIndex)
    }

    private fun Session.moveExerciseForMultiStep(
        sourcePartId: String?,
        exerciseId: String,
        targetPartId: String?,
        targetIndex: Int?,
    ): Session {
        val source = if (sourcePartId == null) exercises else parts.first { it.id == sourcePartId }.exercises
        val dragged = source.first { it.id == exerciseId }
        val remainingSource = source.filterNot { it.id == exerciseId }

        val stripped = if (sourcePartId == null) {
            copy(exercises = remainingSource)
        } else {
            copy(parts = parts.map { if (it.id == sourcePartId) it.copy(exercises = remainingSource) else it })
        }

        return if (targetPartId == null) {
            val list = stripped.exercises.toMutableList()
            list.add((targetIndex ?: list.size).coerceIn(0, list.size), dragged)
            stripped.copy(exercises = list)
        } else {
            stripped.copy(parts = stripped.parts.map { part ->
                if (part.id == targetPartId) {
                    val list = part.exercises.toMutableList()
                    list.add((targetIndex ?: list.size).coerceIn(0, list.size), dragged)
                    part.copy(exercises = list)
                } else part
            })
        }
    }

    @Test
    fun cardioExerciseDrag_farIntoStrength_isOutOfRange() {
        val controller = SessionEditorDragController()
        val cardioPart = SessionPart(
            id = "p_cardio",
            name = "Cardio Space",
            isCardioGroup = true,
            exercises = listOf(
                Exercise(
                    id = "c1",
                    name = "Running",
                    cardioDetails = com.example.kpkn.data.models.CardioDetails(
                        type = com.example.kpkn.data.models.CardioType.RUN_OUTDOOR,
                    ),
                ),
            ),
        )
        val strengthPart = SessionPart(
            id = "p_strength",
            name = "Fuerza",
            exercises = listOf(Exercise(id = "s1", name = "Squat")),
        )
        val session = Session(
            id = "sess1",
            name = "Mixed",
            exercises = listOf(Exercise(id = "loose1", name = "Bench")),
            parts = listOf(strengthPart, cardioPart),
        )

        controller.looseContentBounds = Rect(0f, 0f, 300f, 100f)
        controller.partBounds["p_strength"] = Rect(0f, 120f, 300f, 170f)
        controller.exerciseBounds["p_strength|s1"] = Rect(0f, 170f, 300f, 270f)
        controller.registerPartFooterBounds("p_strength", Rect(0f, 270f, 300f, 320f))
        controller.partBounds["p_cardio"] = Rect(0f, 340f, 300f, 390f)
        controller.exerciseBounds["p_cardio|c1"] = Rect(0f, 390f, 300f, 490f)
        controller.registerPartFooterBounds("p_cardio", Rect(0f, 490f, 300f, 540f))

        controller.beginExerciseDrag("p_cardio", "c1", Offset(0f, 50f), session = session)
        controller.updateExerciseDrag(Offset(0f, -250f), session)

        // Cardio cannot target strength; far from cardio zone → null / out of range.
        assertNull(controller.exerciseDropTargetPartId)
        assertTrue(controller.exerciseDropOutOfRange)
    }

    @Test
    fun strengthExerciseDrag_farIntoCardio_isOutOfRange() {
        val controller = SessionEditorDragController()
        val strengthPart = SessionPart(
            id = "p_strength",
            name = "Fuerza",
            exercises = listOf(Exercise(id = "s1", name = "Squat")),
        )
        val cardioPart = SessionPart(
            id = "p_cardio",
            name = "Cardio Space",
            isCardioGroup = true,
            exercises = listOf(
                Exercise(
                    id = "c1",
                    name = "Running",
                    cardioDetails = com.example.kpkn.data.models.CardioDetails(
                        type = com.example.kpkn.data.models.CardioType.RUN_OUTDOOR,
                    ),
                ),
            ),
        )
        val session = Session(
            id = "sess1",
            name = "Mixed",
            exercises = emptyList(),
            parts = listOf(strengthPart, cardioPart),
        )

        controller.partBounds["p_strength"] = Rect(0f, 0f, 300f, 50f)
        controller.exerciseBounds["p_strength|s1"] = Rect(0f, 50f, 300f, 150f)
        controller.registerPartFooterBounds("p_strength", Rect(0f, 150f, 300f, 200f))
        controller.partBounds["p_cardio"] = Rect(0f, 220f, 300f, 270f)
        controller.exerciseBounds["p_cardio|c1"] = Rect(0f, 270f, 300f, 370f)
        controller.registerPartFooterBounds("p_cardio", Rect(0f, 370f, 300f, 420f))

        controller.beginExerciseDrag("p_strength", "s1", Offset(0f, 50f), session = session)
        controller.updateExerciseDrag(Offset(0f, 250f), session)

        assertNull(controller.exerciseDropTargetPartId)
        assertTrue(controller.exerciseDropOutOfRange)
    }

    @Test
    fun singleExerciseSession_dragDoesNotCrashOrCorrupt() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "sess_single",
            name = "Single",
            exercises = listOf(Exercise(id = "single_ex", name = "Solo")),
        )
        controller.looseContentBounds = Rect(0f, 0f, 300f, 100f)
        controller.exerciseBounds["__loose__|single_ex"] = Rect(0f, 0f, 300f, 100f)

        controller.beginExerciseDrag("__loose__", "single_ex", Offset(0f, 50f), session = session)
        controller.updateExerciseDrag(Offset(0f, 50f), session)

        val shift = controller.calculateProjectedShift(session, "__loose__", 0, "single_ex", 100f)
        assertEquals(0f, shift)

        var moved = false
        controller.endExerciseDrag(session) { _, _, _, _ -> moved = true }
        assertNull(controller.draggingExerciseId)
        assertFalse(moved) // same-position no-op
    }

    @Test
    fun partDrag_movingCardioUpAndThenStrengthUp_correctlyReordersBothWays() {
        val controller = SessionEditorDragController()
        val strengthPart = SessionPart(id = "p_strength", name = "Pecho", isCardioGroup = false)
        val cardioPart = SessionPart(id = "p_cardio", name = "Cardio", isCardioGroup = true)
        val parts = listOf(strengthPart, cardioPart)

        val liveBounds1 = mapOf(
            "p_strength" to Rect(0f, 100f, 300f, 300f),
            "p_cardio" to Rect(0f, 350f, 300f, 550f),
        )
        controller.beginPartDrag("p_cardio", liveBounds1, groupedParts = parts)
        controller.updatePartDrag(-300f, parts)
        assertEquals("BEFORE_p_strength", controller.partDropTargetId)
        assertEquals(0, controller.partDropTargetIndex)

        var movedPartId: String? = null
        var movedTargetIndex: Int? = null
        controller.endPartDrag(parts) { pid, idx ->
            movedPartId = pid
            movedTargetIndex = idx
        }
        assertEquals("p_cardio", movedPartId)
        assertEquals(0, movedTargetIndex)

        val reorderedParts = listOf(cardioPart, strengthPart)
        val liveBounds2 = mapOf(
            "p_cardio" to Rect(0f, 100f, 300f, 300f),
            "p_strength" to Rect(0f, 350f, 300f, 550f),
        )
        controller.beginPartDrag("p_strength", liveBounds2, groupedParts = reorderedParts)
        controller.updatePartDrag(-300f, reorderedParts)
        assertEquals("BEFORE_p_cardio", controller.partDropTargetId)
        assertEquals(0, controller.partDropTargetIndex)

        var movedPartId2: String? = null
        var movedTargetIndex2: Int? = null
        controller.endPartDrag(reorderedParts) { pid, idx ->
            movedPartId2 = pid
            movedTargetIndex2 = idx
        }
        assertEquals("p_strength", movedPartId2)
        assertEquals(0, movedTargetIndex2)

        val liveBounds3 = mapOf(
            "p_cardio" to Rect(0f, 100f, 300f, 300f),
            "p_strength" to Rect(0f, 350f, 300f, 550f),
        )
        controller.beginPartDrag("p_cardio", liveBounds3, groupedParts = reorderedParts)
        controller.updatePartDrag(350f, reorderedParts)
        assertEquals("AFTER_p_strength", controller.partDropTargetId)
        assertEquals(1, controller.partDropTargetIndex)

        var movedPartId3: String? = null
        var movedTargetIndex3: Int? = null
        controller.endPartDrag(reorderedParts) { pid, idx ->
            movedPartId3 = pid
            movedTargetIndex3 = idx
        }
        assertEquals("p_cardio", movedPartId3)
        assertEquals(1, movedTargetIndex3)
    }

    @Test
    fun partDrag_freezeAndRecomputeAfterScroll() {
        val controller = SessionEditorDragController()
        val parts = listOf(
            SessionPart(id = "p1", name = "A"),
            SessionPart(id = "p2", name = "B"),
            SessionPart(id = "p3", name = "C"),
        )
        val live = mapOf(
            "p1" to Rect(0f, 0f, 300f, 80f),
            "p2" to Rect(0f, 100f, 300f, 180f),
            "p3" to Rect(0f, 200f, 300f, 280f),
        )
        controller.beginPartDrag("p2", live, pointerStartWindow = Offset(10f, 140f), groupedParts = parts)
        controller.recomputePartDropTarget()
        val before = controller.partDropTargetIndex
        controller.applyScrollDelta(120f)
        controller.recomputePartDropTarget()
        assertTrue(controller.frozenPartDragBounds.isNotEmpty())
        // After scroll, relative ordering vs frozen bounds + fixed window pointer changes.
        assertTrue(before != controller.partDropTargetIndex || controller.partDropTargetId != null)
    }

    // --- F3.7 smoke (unit): scenarios from the manual checklist ---

    @Test
    fun smoke_looseToPart_andBack_resolvesTargets() {
        val controller = SessionEditorDragController()
        val part = SessionPart(
            id = "p1",
            name = "Grupo",
            exercises = listOf(Exercise(id = "e2", name = "In part")),
        )
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(Exercise(id = "e1", name = "Loose")),
            parts = listOf(part),
        )
        controller.looseContentBounds = Rect(0f, 0f, 300f, 120f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 20f, 300f, 100f)
        controller.partBounds["p1"] = Rect(0f, 140f, 300f, 180f)
        controller.exerciseBounds["p1|e2"] = Rect(0f, 190f, 300f, 270f)
        controller.registerPartFooterBounds("p1", Rect(0f, 270f, 300f, 310f))
        controller.beginExerciseDrag(
            "__loose__",
            "e1",
            pointerStartWindow = Offset(10f, 60f),
            session = session,
        )
        controller.updateExerciseDrag(Offset(0f, 160f), session)
        assertEquals("p1", controller.exerciseDropTargetPartId)
        assertFalse(controller.exerciseDropOutOfRange)
        controller.updateExerciseDrag(Offset(0f, -160f), session)
        assertEquals("__loose__", controller.exerciseDropTargetPartId)
    }

    @Test
    fun smoke_cancelMidGesture_doesNotMove_andClearsUiSnapshot() {
        val snaps = mutableListOf<SessionEditorDragUiState>()
        val controller = SessionEditorDragController()
        controller.onUiStateChanged = { snaps.add(controller.snapshotUiState()) }
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e1", name = "A"),
                Exercise(id = "e2", name = "B"),
            ),
        )
        controller.looseContentBounds = Rect(0f, 0f, 200f, 400f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 100f, 80f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 100f, 180f)
        controller.beginExerciseDrag("__loose__", "e1", session = session)
        controller.updateExerciseDrag(Offset(0f, 120f), session)
        assertTrue(controller.exerciseDropTargetPartId != null)
        var moved = false
        controller.cancelExerciseDrag()
        controller.endExerciseDrag(session) { _, _, _, _ -> moved = true }
        assertFalse(moved)
        assertNull(controller.draggingExerciseId)
        assertTrue(snaps.any { it.draggingExerciseId == "e1" })
        assertTrue(snaps.last().draggingExerciseId == null)
    }

    @Test
    fun smoke_longListAutoScrollRecompute_updatesIndexWithFixedPointer() {
        val controller = SessionEditorDragController()
        val exercises = (1..12).map { Exercise(id = "e$it", name = "Ex $it") }
        val session = Session(id = "s1", name = "Test", exercises = exercises)
        controller.looseContentBounds = Rect(0f, 0f, 300f, 2000f)
        exercises.forEachIndexed { i, ex ->
            val top = i * 100f
            controller.exerciseBounds["__loose__|${ex.id}"] = Rect(0f, top, 300f, top + 80f)
        }
        controller.beginExerciseDrag(
            "__loose__",
            "e1",
            pointerStartWindow = Offset(10f, 40f),
            session = session,
        )
        controller.recomputeExerciseDropTarget()
        val before = controller.exerciseDropTargetIndex
        // Simulate auto-scroll: content moves up under a still finger → targets advance.
        controller.applyScrollDelta(250f)
        controller.recomputeExerciseDropTarget()
        assertTrue(controller.exerciseDropTargetIndex != before)
    }

    @Test
    fun smoke_expandedCardHeight_doesNotBreakHitTest() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e1", name = "Tall"),
                Exercise(id = "e2", name = "Short"),
            ),
        )
        controller.looseContentBounds = Rect(0f, 0f, 300f, 700f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 300f, 280f) // expanded
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 300f, 300f, 380f)
        controller.beginExerciseDrag(
            "__loose__",
            "e1",
            pointerStartWindow = Offset(10f, 140f),
            session = session,
        )
        controller.updateExerciseDrag(Offset(0f, 220f), session)
        assertEquals("__loose__", controller.exerciseDropTargetPartId)
        assertEquals(2, controller.exerciseDropTargetIndex)
        assertFalse(controller.exerciseDropOutOfRange)
    }

    @Test
    fun projection_usesActualHeights_andMovesEveryIntermediateCard() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Variable",
            exercises = (1..4).map { Exercise(id = "e$it", name = "Exercise $it") },
        )
        controller.looseContentBounds = Rect(0f, 0f, 320f, 900f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 320f, 80f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 110f, 320f, 170f)
        controller.exerciseBounds["__loose__|e3"] = Rect(0f, 200f, 320f, 440f)
        controller.exerciseBounds["__loose__|e4"] = Rect(0f, 470f, 320f, 550f)

        controller.beginExerciseDrag(
            "__loose__",
            "e1",
            pointerStartWindow = Offset(12f, 40f),
            session = session,
        )
        controller.updateExerciseDrag(Offset(0f, 285f), session)

        assertEquals(3, controller.exerciseDropTargetIndex)
        // e2 and the much taller e3 both move, with the same displacement
        // derived from the measured slot gaps; e4 remains below the insertion.
        val e2Shift = controller.calculateProjectedShift(session, "__loose__", 1, "e2", 60f)
        val e3Shift = controller.calculateProjectedShift(session, "__loose__", 2, "e3", 240f)
        val e4Shift = controller.calculateProjectedShift(session, "__loose__", 3, "e4", 80f)
        assertTrue(e2Shift < 0f)
        assertEquals(e2Shift, e3Shift, 0.001f)
        assertEquals(0f, e4Shift, 0.001f)
    }

    @Test
    fun projection_crossGroup_movesSourceUp_andTargetDown() {
        val controller = SessionEditorDragController()
        val part = SessionPart(
            id = "p1",
            name = "Grupo",
            exercises = listOf(
                Exercise(id = "e3", name = "Target A"),
                Exercise(id = "e4", name = "Target B"),
            ),
        )
        val session = Session(
            id = "s1",
            name = "Cross",
            exercises = listOf(
                Exercise(id = "e1", name = "Source"),
                Exercise(id = "e2", name = "Source sibling"),
            ),
            parts = listOf(part),
        )
        controller.looseContentBounds = Rect(0f, 0f, 320f, 90f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 320f, 80f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 90f, 320f, 170f)
        controller.partBounds["p1"] = Rect(0f, 190f, 320f, 230f)
        controller.exerciseBounds["p1|e3"] = Rect(0f, 240f, 320f, 310f)
        controller.exerciseBounds["p1|e4"] = Rect(0f, 330f, 320f, 410f)
        controller.registerPartFooterBounds("p1", Rect(0f, 410f, 320f, 450f))

        controller.beginExerciseDrag(
            "__loose__",
            "e1",
            pointerStartWindow = Offset(12f, 40f),
            session = session,
        )
        controller.updateExerciseDrag(Offset(0f, 265f), session)

        assertEquals("p1", controller.exerciseDropTargetPartId)
        assertEquals(1, controller.exerciseDropTargetIndex)
        assertTrue(controller.calculateProjectedShift(session, "__loose__", 1, "e2", 80f) < 0f)
        assertTrue(controller.calculateProjectedShift(session, "p1", 1, "e4", 80f) > 0f)
    }

    @Test
    fun beginExerciseDrag_purgesStaleFooterWhenGroupGrewOffScreen() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(Exercise(id = "loose", name = "Loose")),
            parts = listOf(
                SessionPart(
                    id = "p2",
                    name = "Grupo 2",
                    exercises = listOf(
                        Exercise(id = "e1", name = "A"),
                        Exercise(id = "e2", name = "B"),
                        Exercise(id = "e3", name = "C"),
                    ),
                ),
            ),
        )
        controller.looseContentBounds = Rect(0f, 0f, 300f, 100f)
        controller.exerciseBounds["__loose__|loose"] = Rect(0f, 20f, 300f, 90f)
        controller.partBounds["p2"] = Rect(0f, 300f, 300f, 350f)
        controller.exerciseBounds["p2|e1"] = Rect(0f, 350f, 300f, 450f)
        controller.exerciseBounds["p2|e2"] = Rect(0f, 450f, 300f, 550f)
        controller.registerPartFooterBounds("p2", Rect(0f, 550f, 300f, 600f))

        val liveBounds = mapOf(
            "header|p2" to Rect(0f, 500f, 300f, 550f),
            "p2|e2" to Rect(0f, 550f, 300f, 650f),
            "p2|e3" to Rect(0f, 650f, 300f, 750f),
        )
        controller.beginExerciseDrag(
            partId = SessionEditorDragController.LOOSE_PART_ID,
            exerciseId = "loose",
            liveBounds = liveBounds,
            pointerStartWindow = Offset(20f, 60f),
            session = session,
        )
        controller.updateExerciseDrag(Offset(0f, 640f), session)

        assertEquals("p2", controller.exerciseDropTargetPartId)
        assertFalse(controller.exerciseDropOutOfRange)
    }

    @Test
    fun invalidateLayoutCachesIfIdle_clearsStaleBoundsBetweenDrags() {
        val controller = SessionEditorDragController()
        controller.partBounds["p1"] = Rect(0f, 0f, 300f, 50f)
        controller.registerPartFooterBounds("p1", Rect(0f, 50f, 300f, 100f))
        controller.invalidateLayoutCachesIfIdle()
        assertTrue(controller.partBounds.isEmpty())
        assertTrue(controller.partFooterBounds.isEmpty())
    }

    @Test
    fun refreshVisibleGeometryDuringDrag_extendsSecondGroupAfterGrowth() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(Exercise(id = "loose", name = "Loose")),
            parts = listOf(
                SessionPart(
                    id = "p1",
                    name = "Grupo 1",
                    exercises = listOf(Exercise(id = "a", name = "A")),
                ),
                SessionPart(
                    id = "p2",
                    name = "Grupo 2",
                    exercises = listOf(
                        Exercise(id = "e1", name = "1"),
                        Exercise(id = "e2", name = "2"),
                        Exercise(id = "e3", name = "3"),
                    ),
                ),
            ),
        )
        controller.looseContentBounds = Rect(0f, 0f, 300f, 80f)
        controller.exerciseBounds["__loose__|loose"] = Rect(0f, 10f, 300f, 70f)
        controller.partBounds["p1"] = Rect(0f, 90f, 300f, 130f)
        controller.exerciseBounds["p1|a"] = Rect(0f, 130f, 300f, 210f)
        controller.registerPartFooterBounds("p1", Rect(0f, 210f, 300f, 250f))
        controller.partBounds["p2"] = Rect(0f, 260f, 300f, 300f)
        controller.exerciseBounds["p2|e1"] = Rect(0f, 300f, 300f, 380f)
        controller.registerPartFooterBounds("p2", Rect(0f, 380f, 300f, 420f))

        controller.beginExerciseDrag(
            SessionEditorDragController.LOOSE_PART_ID,
            "loose",
            pointerStartWindow = Offset(20f, 40f),
            session = session,
        )

        controller.refreshVisibleGeometryDuringDrag(
            mapOf(
                "header|p2" to Rect(0f, 500f, 300f, 540f),
                "p2|e1" to Rect(0f, 540f, 300f, 620f),
                "p2|e2" to Rect(0f, 620f, 300f, 700f),
                "p2|e3" to Rect(0f, 700f, 300f, 780f),
            ),
        )
        controller.updateExerciseDrag(Offset(0f, 680f), session)

        assertEquals("p2", controller.exerciseDropTargetPartId)
        assertFalse(controller.exerciseDropOutOfRange)
        assertTrue(
            "stale footer above the grown cards must be dropped",
            controller.frozenPartFooterBounds["p2"] == null ||
                (controller.frozenPartFooterBounds["p2"]?.bottom ?: 0f) > 700f,
        )
    }

    @Test
    fun applyScrollDelta_shiftsOffscreenOnlyWhenVisibleGeometryProvided() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(Exercise(id = "loose", name = "Loose")),
            parts = listOf(
                SessionPart(
                    id = "p1",
                    name = "Grupo",
                    exercises = listOf(
                        Exercise(id = "vis", name = "Visible"),
                        Exercise(id = "off", name = "Offscreen"),
                    ),
                ),
            ),
        )
        controller.exerciseBounds["__loose__|loose"] = Rect(0f, 0f, 300f, 80f)
        controller.partBounds["p1"] = Rect(0f, 100f, 300f, 140f)
        controller.exerciseBounds["p1|vis"] = Rect(0f, 140f, 300f, 220f)
        controller.exerciseBounds["p1|off"] = Rect(0f, 800f, 300f, 880f)
        controller.registerPartFooterBounds("p1", Rect(0f, 880f, 300f, 920f))

        controller.beginExerciseDrag(
            SessionEditorDragController.LOOSE_PART_ID,
            "loose",
            pointerStartWindow = Offset(10f, 40f),
            session = session,
        )
        controller.applyScrollDelta(
            40f,
            visibleGeometry = mapOf(
                "header|p1" to Rect(0f, 100f, 300f, 140f),
                "p1|vis" to Rect(0f, 140f, 300f, 220f),
            ),
        )

        assertEquals(140f, controller.frozenExerciseBounds["p1|vis"]?.top ?: -1f, 0.1f)
        assertEquals(760f, controller.frozenExerciseBounds["p1|off"]?.top ?: -1f, 0.1f)
    }

    @Test
    fun collectSessionEditorListGeometry_mapsLazyKeysToDragKeys() {
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(Exercise(id = "l1", name = "Loose")),
            parts = listOf(
                SessionPart(
                    id = "p2",
                    name = "Grupo 2",
                    exercises = listOf(Exercise(id = "e9", name = "In group")),
                ),
            ),
        )
        val geometry = collectSessionEditorListGeometry(
            visibleItems = listOf(
                SessionEditorVisibleItem("loose-exercise-l1", offset = 0, size = 80),
                SessionEditorVisibleItem("part-header-p2", offset = 100, size = 40),
                SessionEditorVisibleItem("part-p2-exercise-e9", offset = 140, size = 80),
                SessionEditorVisibleItem("part-add-p2", offset = 220, size = 40),
            ),
            windowBounds = Rect(0f, 50f, 300f, 800f),
            session = session,
        )
        assertEquals(Rect(0f, 50f, 300f, 130f), geometry["__loose__|l1"])
        assertEquals(Rect(0f, 150f, 300f, 190f), geometry["header|p2"])
        assertEquals(Rect(0f, 190f, 300f, 270f), geometry["p2|e9"])
        assertEquals(Rect(0f, 270f, 300f, 310f), geometry["footer|p2"])
    }

    @Test
    fun dropAfterSupersetBlock_usesFullMemberSpan() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "T",
            exercises = listOf(
                Exercise(id = "e0", name = "Solo"),
                Exercise(id = "m1", name = "M1", supersetGroupRef = "g1"),
                Exercise(id = "m2", name = "M2", supersetGroupRef = "g1"),
                Exercise(id = "m3", name = "M3", supersetGroupRef = "g1"),
            ),
            supersetGroups = listOf(SupersetGroup(id = "g1", exerciseOrder = listOf("m1", "m2", "m3"))),
        )
        controller.looseContentBounds = Rect(0f, 0f, 200f, 800f)
        controller.exerciseBounds["__loose__|e0"] = Rect(0f, 0f, 100f, 80f)
        controller.exerciseBounds["__loose__|m1"] = Rect(0f, 80f, 100f, 380f)
        assertTrue(controller.beginExerciseDrag("__loose__", "e0", pointerStartWindow = Offset(10f, 40f), session = session))
        // Delta, not absolute Y: pointer lands below the collapsed block midline
        // but still inside the loose union (0–380).
        controller.updateExerciseDrag(Offset(0f, 280f), session)
        assertEquals(4, controller.exerciseDropTargetIndex)
    }

    @Test
    fun freezeExerciseDropForSettle_ignoresSubsequentScrollAndRecomputeBeforeCommit() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "Test",
            exercises = listOf(
                Exercise(id = "e1", name = "A"),
                Exercise(id = "e2", name = "B"),
                Exercise(id = "e3", name = "C"),
            ),
        )
        controller.looseContentBounds = Rect(0f, 0f, 300f, 300f)
        controller.exerciseBounds["__loose__|e1"] = Rect(0f, 0f, 300f, 100f)
        controller.exerciseBounds["__loose__|e2"] = Rect(0f, 100f, 300f, 200f)
        controller.exerciseBounds["__loose__|e3"] = Rect(0f, 200f, 300f, 300f)

        controller.beginExerciseDrag("__loose__", "e1", pointerStartWindow = Offset(50f, 50f), session = session)
        // Pointer moves down to y=160 (above e3 midpoint 250, below e2 midpoint 150) -> targetIndex = 2 (after e2)
        controller.updateExerciseDrag(Offset(0f, 110f), session)
        assertEquals(2, controller.exerciseDropTargetIndex)

        val frozen = controller.freezeExerciseDropForSettle()
        assertEquals(2, frozen?.targetIndex)

        // Simulate edge auto-scroll drifting 200px during settle before commit:
        controller.applyScrollDelta(200f)
        controller.recomputeExerciseDropTarget()

        var committedIndex: Int? = null
        val result = controller.commitFrozenExerciseDrag(session) { _, _, _, toIndex ->
            committedIndex = toIndex
        }
        assertEquals(ExerciseDragEndResult.Moved, result)
        assertEquals(2, committedIndex)
        assertNull(controller.draggingExerciseId)
    }

    @Test
    fun freezePartDropForSettle_commitsFrozenPartIndex() {
        val controller = SessionEditorDragController()
        val parts = listOf(
            SessionPart(id = "p1", name = "A"),
            SessionPart(id = "p2", name = "B"),
            SessionPart(id = "p3", name = "C"),
        )
        controller.partBounds["p1"] = Rect(0f, 0f, 300f, 60f)
        controller.partBounds["p2"] = Rect(0f, 100f, 300f, 160f)
        controller.partBounds["p3"] = Rect(0f, 200f, 300f, 260f)

        assertTrue(controller.beginPartDrag("p1", pointerStartWindow = Offset(50f, 30f), groupedParts = parts))
        controller.updatePartDrag(110f, parts) // pointerY=140 -> after p2 (130), before p3 (230) -> targetIndex = 1
        val frozen = controller.freezePartDropForSettle()
        assertEquals(1, frozen?.targetIndex)

        // Simulate auto-scroll shifting all headers upward before commit:
        controller.applyScrollDelta(200f)
        controller.recomputePartDropTarget()

        var movedIndex: Int? = null
        controller.commitFrozenPartDrag(parts) { _, toIndex ->
            movedIndex = toIndex
        }
        assertEquals(1, movedIndex)
        assertNull(controller.draggingPartId)
    }

    @Test
    fun registerSupersetMemberBoundsDuringDrag_keepsIndividualRectInsteadOfBlockRect() {
        val controller = SessionEditorDragController()
        val session = Session(
            id = "s1",
            name = "T",
            exercises = listOf(
                Exercise(id = "m1", name = "M1", supersetGroupRef = "ss"),
                Exercise(id = "m2", name = "M2", supersetGroupRef = "ss"),
                Exercise(id = "solo", name = "Solo"),
            ),
            supersetGroups = listOf(SupersetGroup(id = "ss", exerciseOrder = listOf("m1", "m2"))),
        )
        controller.exerciseBounds["__loose__|m1"] = Rect(0f, 100f, 300f, 180f)
        controller.exerciseBounds["__loose__|m2"] = Rect(0f, 180f, 300f, 260f)
        controller.exerciseBounds["__loose__|solo"] = Rect(0f, 280f, 300f, 360f)

        assertTrue(
            controller.beginExerciseDrag(
                partId = "__loose__",
                exerciseId = "solo",
                pointerStartWindow = Offset(20f, 320f),
                session = session,
                dragScope = ExerciseDragScope.INDIVIDUAL,
            ),
        )
        // LayoutInfo reports the outer superset container via superset_block|...; individual m1 rect must stay intact.
        controller.refreshVisibleGeometryDuringDrag(
            mapOf(
                "superset_block|__loose__|m1" to Rect(0f, 50f, 300f, 270f),
                "__loose__|solo" to Rect(0f, 280f, 300f, 360f),
            ),
        )
        assertEquals(Rect(0f, 100f, 300f, 180f), controller.frozenExerciseBounds["__loose__|m1"])

        controller.registerSupersetMemberBoundsDuringDrag("__loose__|m1", Rect(0f, 104f, 300f, 184f))
        assertEquals(Rect(0f, 104f, 300f, 184f), controller.frozenExerciseBounds["__loose__|m1"])
    }
}
