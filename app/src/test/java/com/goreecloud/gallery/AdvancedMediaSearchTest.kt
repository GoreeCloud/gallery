package com.goreecloud.gallery
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class AdvancedMediaSearchTest {
    private val zone = ZoneOffset.UTC
    private fun item(id: Int, name: String = "Family trip.jpg", mime: String = "image/jpeg", bytes: Long = 2L*1024*1024, day: String = "2026-12-04") =
        MediaEntry("content://media/external/images/media/$id", name, "Camera", mime, LocalDate.parse(day).atStartOfDay(zone).toInstant().toEpochMilli(), bytes, 20,20)
    @Test fun combinedFiltersAndQuotedText() {
        val a = item(1); val b = item(2, "Other.mp4", "video/mp4")
        val query = parseMediaSearch("\"Family trip\" type:jpg after:2026-12-04 before:2026-12-05 minmb:2")
        assertNull(query.error)
        assertEquals(listOf(a), searchMedia(listOf(a,b),query,emptyList(),zone))
        assertTrue(searchMedia(listOf(a),parseMediaSearch("before:2026-12-04"),emptyList(),zone).isEmpty())
    }
    @Test fun invalidQueriesFailClosed() {
        for (q in listOf("tag:", "type:unknown", "after:2026-02-30", "minmb:-1", "minmb:9999999999999999999", "\"unclosed", "unknown:a", "a".repeat(257))) {
            val parsed = parseMediaSearch(q)
            assertNotNull(q, parsed.error)
            assertTrue(searchMedia(listOf(item(1)), parsed, emptyList(), zone).isEmpty())
        }
    }
    @Test fun tagsAreCaseInsensitiveAndMetadataBound() {
        val a = item(1); val b = item(2)
        val tags = requireNotNull(changeTag(emptyList(),"Family trip",listOf(a),true))
        val search = parseMediaSearch("tag:\"family trip\"")
        assertEquals(listOf(a),searchMedia(listOf(a,b),search,tags,zone))
        assertTrue(searchMedia(listOf(a.copy(bytes=9)),search,tags,zone).isEmpty())
        assertTrue(searchMedia(listOf(b),search,tags,zone).isEmpty())
        assertEquals(tags,changeTag(tags,"FAMILY TRIP",listOf(a),true))
        assertEquals(emptyList<VirtualCollection>(),changeTag(tags,"Family trip",listOf(a),false))
    }
    @Test fun tagQueriesRoundTripPunctuation() {
        val label = "Family: \"trip\" \\ 2026"
        val entry = item(1)
        val tags = requireNotNull(changeTag(emptyList(), label, listOf(entry), true))
        val query = parseMediaSearch(tagSearchQuery(label))
        assertNull(query.error)
        assertEquals(listOf(entry),searchMedia(listOf(entry),query,tags,zone))
        val literal = item(2,name="Camera: summer.jpg")
        assertEquals(listOf(literal),searchMedia(listOf(literal),parseMediaSearch("\"Camera: summer\""),emptyList(),zone))
    }
    @Test fun browserExcludesStaleAndHiddenOnlyTags() {
        val a = item(1); val b = item(2)
        val tags = requireNotNull(changeTag(requireNotNull(changeTag(emptyList(),"Visible",listOf(a),true)),"Hidden",listOf(b),true))
        assertEquals(listOf("Visible" to 1),visibleTagCounts(tags,listOf(a)).map { it.first.title to it.second })
        assertTrue(visibleTagCounts(tags,listOf(a.copy(bytes=123))).isEmpty())
    }
    @Test fun tagCodecAndScope() {
        val a = item(1); val b = item(2)
        val tags = requireNotNull(changeTag(emptyList(),"Family",listOf(a,b),true))
        assertEquals(tags,decodeCollections(encodeCollections(tags)))
        val visible = scopedCollection(listOf(a,b),setOf(a.uri),emptySet(),LibraryScope.Visible)
        assertEquals(listOf(b),searchMedia(visible,parseMediaSearch("tag:Family"),tags,zone))
        assertNull(changeTag(tags," ",listOf(a),true))
        assertNull(changeTag(tags,"New",emptyList(),true))
    }
}
