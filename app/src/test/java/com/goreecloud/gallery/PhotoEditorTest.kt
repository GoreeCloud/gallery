package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class PhotoEditorTest {
    @Test fun rotationCycles() {
        var spec = EditSpec()
        repeat(4) { spec = spec.rotate() }
        assertEquals(EditSpec(), spec)
    }
    @Test fun mirrorAndCropAreReversible() {
        val spec = EditSpec().rotate()
        assertEquals(spec, spec.flip().flip())
        assertEquals(spec, spec.crop().crop())
    }
    @Test fun landscapeCenterCrop() {
        assertEquals(CropBounds(500,0,2000,2000), centeredCrop(3000,2000,true))
    }
    @Test fun portraitCenterCrop() {
        assertEquals(CropBounds(0,500,2000,2000), centeredCrop(2000,3000,true))
    }
    @Test fun noCropPreservesBounds() {
        assertEquals(CropBounds(0,0,19,7), centeredCrop(19,7,false))
    }
    @Test(expected = IllegalArgumentException::class) fun invalidBoundsRejected() { centeredCrop(0,5,true) }
    @Test fun copyResolutionBoundedWithoutUpscaling() {
        assertEquals(2048 to 1024, boundedDimensions(6000,3000))
        assertEquals(1024 to 2048, boundedDimensions(3000,6000))
        assertEquals(100 to 200, boundedDimensions(100,200))
        assertEquals(1 to 2048, boundedDimensions(1,Int.MAX_VALUE))
    }
    @Test fun distinctCopyNames() {
        val first = outputName(UUID.fromString("00000000-0000-0000-0000-000000000001"))
        val second = outputName(UUID.fromString("00000000-0000-0000-0000-000000000002"))
        assertTrue(first.endsWith(".jpg"))
        assertNotEquals(first, second)
    }
}
