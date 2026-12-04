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
    @Test fun unchangedEditDoesNotAddHistory() {
        assertTrue(EditHistory().commit(EditSpec()).past.isEmpty())
    }
}
