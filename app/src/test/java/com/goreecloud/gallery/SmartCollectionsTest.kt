package com.goreecloud.gallery

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class SmartCollectionsTest {
    private val today = LocalDate.of(2026,12,4)
    private val zone = ZoneOffset.UTC
    private fun media(name: String = "Photo.jpg", album: String = "Camera", mime: String = "image/jpeg", bytes: Long = 10, day: LocalDate? = today) =
        MediaEntry("content://media/external/images/media/1",name,album,mime,day?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0,bytes,20,20)
    private fun matches(entry: MediaEntry, rule: SmartRule) = matchesSmartRule(entry,rule,today,zone)
    @Test fun recentBoundaries() {
        assertTrue(matches(media(day=today.minusDays(6)),SmartRule.Recent))
        assertFalse(matches(media(day=today.minusDays(7)),SmartRule.Recent))
        assertFalse(matches(media(day=today.plusDays(1)),SmartRule.Recent))
        assertTrue(matches(media(day=null),SmartRule.UnknownDate))
    }
    @Test fun screenshotHeuristicsAndTypes() {
        assertTrue(matches(media(name="Screenshot_01.png"),SmartRule.Screenshots))
        assertTrue(matches(media(album="Screenshots"),SmartRule.Screenshots))
        assertFalse(matches(media(name="MyScreenshot.jpg"),SmartRule.Screenshots))
        assertFalse(matches(media(album="Screenshots",mime="video/mp4"),SmartRule.Screenshots))
    }
    @Test fun sizeFormatAndScope() {
        assertTrue(matches(media(mime="video/mp4",bytes=LARGE_VIDEO_BYTES),SmartRule.LargeVideos))
        assertFalse(matches(media(mime="video/mp4",bytes=LARGE_VIDEO_BYTES-1),SmartRule.LargeVideos))
        assertFalse(matches(media(bytes=LARGE_VIDEO_BYTES),SmartRule.LargeVideos))
        assertTrue(matches(media(mime="image/gif"),SmartRule.Animated))
        val entry = media()
        val visible = scopedCollection(listOf(entry),setOf(entry.uri),emptySet(),LibraryScope.Visible)
        assertEquals(0,smartCollectionCounts(visible,today,zone)[SmartRule.Recent])
    }
}
