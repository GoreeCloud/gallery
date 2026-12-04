package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test

class PhotoComparisonTest {
    private fun photo(id: Int) = MediaEntry("content://media/external/images/media/$id","Photo$id","Camera","image/jpeg",0,1048576,4000,3000)
    @Test fun pairFollowsVisibleOrderAndRejectsIneligibleSelections() {
        val a = photo(1); val b = photo(2); val c = photo(3)
        assertEquals(listOf(b,a), comparisonPair(listOf(b,a,c),setOf(a.uri,b.uri),emptySet()))
        assertNull(comparisonPair(listOf(a,b),setOf(a.uri),emptySet()))
        assertNull(comparisonPair(listOf(a,b),setOf(a.uri,c.uri),emptySet()))
        assertNull(comparisonPair(listOf(a,b),setOf(a.uri,b.uri),setOf(b.uri)))
        assertNull(comparisonPair(listOf(a,b.copy(mime="video/mp4")),setOf(a.uri,b.uri),emptySet()))
        assertNull(comparisonPair(listOf(a,a),setOf(a.uri,b.uri),emptySet()))
    }
    @Test fun comparisonFactsAreBoundedAndHandleMissingMetadata() {
        assertEquals("4000 × 3000 · 1.00 MiB",comparisonFacts(photo(1)))
        assertEquals("Dimensions unknown · Size unknown",comparisonFacts(photo(1).copy(width=0,bytes=0)))
    }
}
