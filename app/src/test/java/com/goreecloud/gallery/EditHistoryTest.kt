package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test

class EditHistoryTest {
    @Test fun undoRedoRestoresSnapshot() {
        val original = EditHistory()
        val a = original.commit(EditSpec(brightness = 20))
        val b = a.commit(a.current.rotate())
        assertEquals(a.current, b.undo().current)
        assertEquals(b.current, b.undo().redo().current)
        assertEquals(original.current, b.undo().undo().current)
    }
    @Test fun newEditClearsRedo() {
        val h = EditHistory().commit(EditSpec(brightness = 20)).undo()
        assertTrue(h.commit(EditSpec(contrast = 10)).future.isEmpty())
    }
    @Test fun gestureCoalescesAndSeparateGestureDoesNot() {
        val h = EditHistory().commit(EditSpec(brightness = 10), "brightness")
            .commit(EditSpec(brightness = 30), "brightness").finishGesture()
        assertEquals(1, h.past.size)
        assertEquals(EditSpec(), h.undo().current)
        assertEquals(2, h.commit(EditSpec(brightness = 40), "brightness").past.size)
    }
    @Test fun historyIsBounded() {
        var h = EditHistory()
        repeat(80) { h = h.commit(h.current.rotate()) }
        assertEquals(EDIT_HISTORY_LIMIT, h.past.size)
    }
    @Test fun resetIsUndoable() {
        val h = EditHistory().commit(EditSpec(mirror = true))
        assertEquals(h.current, h.commit(EditSpec()).undo().current)
    }
    @Test fun filtersPreserveGeometry() {
        val base = EditSpec(quarterTurns = 1, mirror = true, ratio = CropRatio.Freeform, freeform = FreeformCrop(10,20))
        val vivid = PhotoFilter.Vivid.applyTo(base)
        assertEquals(base.freeform, vivid.freeform)
        assertEquals(base.quarterTurns, vivid.quarterTurns)
        assertEquals(base.mirror, vivid.mirror)
        assertTrue(PhotoFilter.Vivid.matches(vivid))
        assertEquals(base, PhotoFilter.Natural.applyTo(vivid))
    }
    @Test fun allFiltersAreBoundedAndDistinct() {
        val states = PhotoFilter.entries.map { it.applyTo(EditSpec()) }
        assertEquals(PhotoFilter.entries.size, states.distinct().size)
        assertEquals(-100, PhotoFilter.Mono.applyTo(EditSpec()).saturation)
        assertTrue(PhotoFilter.Warm.warmth > 0)
        assertTrue(PhotoFilter.Cool.warmth < 0)
    }
    @Test fun returningSliderToStartDoesNotLeaveInvisibleUndo() {
        val base = EditHistory().commit(EditSpec(mirror = true))
        val h = base.commit(base.current.copy(brightness = 30), "brightness")
            .commit(base.current, "brightness").finishGesture()
        assertEquals(base.current, h.current)
        assertEquals(base.past, h.past)
        assertEquals(EditSpec(), h.undo().current)
    }
    @Test fun noOpGestureAtCapacityRestoresOldestStep() {
        var base = EditHistory()
        repeat(EDIT_HISTORY_LIMIT) { base = base.commit(base.current.rotate()) }
        val moved = base.commit(base.current.copy(brightness = 20), "brightness")
        assertEquals(EDIT_HISTORY_LIMIT, moved.past.size)
        assertEquals(base, moved.commit(base.current, "brightness").finishGesture())
    }
    @Test fun noOpGestureAfterUndoRestoresRedo() {
        val base = EditHistory().commit(EditSpec(mirror = true)).undo()
        val moved = base.commit(EditSpec(brightness = 20), "brightness")
        assertTrue(moved.future.isEmpty())
        val restored = moved.commit(base.current, "brightness").finishGesture()
        assertEquals(base, restored)
        assertTrue(restored.redo().current.mirror)
    }
    @Test fun crossingStartAgainStaysOneUndoStep() {
        val base = EditHistory().commit(EditSpec(mirror = true)).undo()
        val h = base.commit(EditSpec(brightness = 30), "brightness")
            .commit(base.current, "brightness")
            .commit(EditSpec(brightness = -20), "brightness").finishGesture()
        assertEquals(1, h.past.size)
        assertEquals(base.current, h.undo().current)
        assertTrue(h.future.isEmpty())
    }
    @Test fun comparisonDoesNotMutateEditsOrHistory() {
        val h = EditHistory().commit(EditSpec(quarterTurns = 1, warmth = 30))
        assertEquals(EditSpec(), editorPreviewSpec(h.current, true))
        assertEquals(h.current, editorPreviewSpec(h.current, false))
        assertEquals(EditSpec(), h.undo().current)
    }
    @Test fun unchangedEditDoesNotAddHistory() {
        assertTrue(EditHistory().commit(EditSpec()).past.isEmpty())
    }
}
