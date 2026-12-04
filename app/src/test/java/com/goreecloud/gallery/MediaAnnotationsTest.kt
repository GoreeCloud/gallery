package com.goreecloud.gallery
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class MediaAnnotationsTest {
    private fun photo(id: Int) = MediaEntry("content://media/external/images/media/$id","Photo$id.jpg","Camera","image/jpeg",0,1048576,4000,3000)
    @Test fun roundTripAndExplicitClear() {
        val a = photo(1)
        val values = requireNotNull(changeAnnotation(emptyMap(),a,5,"Family | \"trip\"\n2026"))
        assertEquals(values,decodeAnnotations(encodeAnnotations(values)))
        assertEquals(5,annotationFor(a,values)?.rating)
        assertEquals(emptyMap<String,MediaAnnotation>(),changeAnnotation(values,a,0,""))
        assertNull(changeAnnotation(values,a,6,""))
        assertNull(changeAnnotation(values,a,3,"x".repeat(513)))
        assertNull(decodeAnnotations(setOf("v2|bad")))
    }
    @Test fun staleIdentityNeverExposesOrOverwritesAnnotation() {
        val a = photo(1)
        val values = requireNotNull(changeAnnotation(emptyMap(),a,4,"Private description"))
        val changed = a.copy(bytes=123)
        assertNull(annotationFor(changed,values))
        assertNull(changeAnnotation(values,changed,5,"Other"))
        assertNull(changeAnnotation(values,changed,0,""))
    }
    @Test fun ratingAndDescriptionSearch() {
        val a = photo(1); val b = photo(2)
        val values = requireNotNull(changeAnnotation(emptyMap(),a,5,"Family trip"))
        val search = parseMediaSearch("rating:5 description:\"Family trip\"")
        assertNull(search.error)
        assertEquals(listOf(a),searchMedia(listOf(a,b),search,emptyList(),ZoneOffset.UTC,values))
        assertTrue(searchMedia(listOf(a),search,emptyList(),ZoneOffset.UTC,null).isEmpty())
        assertTrue(searchMedia(listOf(a.copy(bytes=10)),search,emptyList(),ZoneOffset.UTC,values).isEmpty())
        assertTrue(searchMedia(scopedCollection(listOf(a,b),setOf(a.uri),emptySet(),LibraryScope.Visible),search,emptyList(),ZoneOffset.UTC,values).isEmpty())
        assertEquals(listOf(b),searchMedia(listOf(a,b),parseMediaSearch("rating:0"),emptyList(),ZoneOffset.UTC,values))
        assertNotNull(parseMediaSearch("rating:6").error)
    }
}
