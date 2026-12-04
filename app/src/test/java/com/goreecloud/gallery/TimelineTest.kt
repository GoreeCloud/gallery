package com.goreecloud.gallery
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
class TimelineTest {
    private fun photo(id: String, date: String, album: String = "Camera", key: String = album) =
        MediaEntry("content://images/" + id, id + ".jpg", album, "image/jpeg",
            Instant.parse(date).toEpochMilli(), 100, 10, 10, key)
    @Test fun groupsLocalDatesAndSortsNewestFirst() {
        val a = photo("1", "2026-12-01T05:59:00Z")
        val b = photo("2", "2026-12-01T06:00:00Z")
        val c = photo("3", "2026-12-01T06:01:00Z")
        val days = groupByDay(listOf(a,b,c), ZoneId.of("America/Chicago"))
        assertEquals(listOf("2026-12-01", "2026-11-30"), days.map { it.day.toString() })
        assertEquals(listOf(c,b), days.first().entries)
    }
    @Test fun unknownDatesSortLast() {
        val known = photo("1", "2026-12-01T05:59:00Z")
        val unknown = known.copy(uri = "content://images/2", taken = 0)
        assertNull(groupByDay(listOf(unknown,known), ZoneId.of("UTC")).last().day)
    }
    @Test fun sameNameAlbumsRemainDistinct() {
        val a = photo("1", "2026-12-01T00:00:00Z", key = albumIdentity("primary","DCIM/Camera/",null,"Camera"))
        val b = photo("2", "2026-12-01T00:00:00Z", key = albumIdentity("sd","DCIM/Camera/",null,"Camera"))
        assertEquals(2, groupAlbums(listOf(a,b)).size)
        assertEquals(listOf(b), filterMedia(listOf(a,b),"",MediaFilter.All,emptySet(), b.albumKey))
    }
    @Test fun legacyBucketIdentity() {
        assertNotEquals(albumIdentity(null,null,"1","Camera"), albumIdentity(null,null,"2","Camera"))
    }
    @Test fun largeDecodeIsBounded() {
        assertEquals(32, sampleSizeFor(10000,8000,320))
        assertEquals(8, sampleSizeFor(10000,8000,2048))
        assertEquals(1, sampleSizeFor(200,100,320))
        assertEquals(1, sampleSizeFor(0,100,320))
    }
    @Test fun albumCoverIsStableAcrossProviderOrder() {
        val a = photo("1", "2026-12-01T00:00:00Z")
        val b = photo("2", "2026-12-01T00:00:00Z")
        assertEquals(a, groupAlbums(listOf(b,a)).single().entries.first())
        assertEquals(groupAlbums(listOf(a,b)), groupAlbums(listOf(b,a)))
    }
    @Test fun stableTieOrdering() {
        val a = photo("1", "2026-12-01T00:00:00Z")
        val b = photo("2", "2026-12-01T00:00:00Z")
        assertEquals(listOf(a,b), filterMedia(listOf(b,a),"",MediaFilter.All,emptySet()))
    }
}
