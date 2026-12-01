package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test

class CropComparisonTest {
    private fun media(id: String) = MediaEntry("content://media/$id",id,"Camera","image/jpeg",1L,10,10,10)
    @Test fun independentCropEdges() {
        assertEquals(CropBounds(400,300,2800,2100), freeformBounds(4000,3000,FreeformCrop(10,20,10,20)))
    }
    @Test fun unchangedCrop() {
        assertEquals(CropBounds(0,0,4000,3000),freeformBounds(4000,3000,FreeformCrop()))
    }
    @Test fun tinyImageRemainsNonempty() {
        assertEquals(CropBounds(0,0,1,1),freeformBounds(1,1,FreeformCrop(45,45,45,45)))
    }
    @Test(expected=IllegalArgumentException::class) fun overlappingEdgesRejected() { FreeformCrop(50,41) }
    @Test(expected=IllegalArgumentException::class) fun negativeEdgeRejected() { FreeformCrop(-1) }
    @Test fun rotationResetsCrop() {
        assertEquals(FreeformCrop(),EditSpec(freeform=FreeformCrop(10)).rotate().freeform)
    }
    @Test fun pairUsesReferenceAndChosenMatch() {
        val a=media("a"); val b=media("b"); val c=media("c")
        assertEquals(a to c,comparisonPair(listOf(a,b,c),2))
        assertNull(comparisonPair(listOf(a,b,c),0))
        assertNull(comparisonPair(listOf(a),1))
        assertNull(comparisonPair(listOf(a,b),2))
    }
}
