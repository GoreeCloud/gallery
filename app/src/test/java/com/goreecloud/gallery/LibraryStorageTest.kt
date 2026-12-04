package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test
import java.math.BigInteger
import java.util.Locale

class LibraryStorageTest {
    private fun media(id: Int, size: Long, mime: String = "image/jpeg") =
        MediaEntry("content://media/external/file/$id", "Item$id", "Album", mime, 1L, size, 1, 1)

    @Test fun categoriesAndUnknownSizes() {
        val s = summarizeLibraryStorage(listOf(media(1, 100), media(2, 200, "video/mp4"),
            media(3, -1), media(4, 30, "application/octet-stream"), media(5, 0, "video/mp4")))
        assertEquals(5, s.count)
        assertEquals(BigInteger.valueOf(330), s.knownBytes)
        assertEquals(2, s.unknownSizes)
        assertEquals(listOf(2,2,1), s.buckets.map { it.count })
        assertEquals(listOf(2,1,4).map { media(it,0).uri }, s.largest.map { it.uri })
    }

    @Test fun duplicateUrisAndExactLargeSums() {
        val a = media(1, Long.MAX_VALUE)
        val b = media(2, Long.MAX_VALUE)
        val s = summarizeLibraryStorage(listOf(a,a,b))
        assertEquals(2, s.count)
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.valueOf(2)), s.knownBytes)
    }

    @Test fun topReviewIsBoundedAndDeterministic() {
        val entries = (1..50).map { media(it, it.toLong()) }
        assertEquals((50 downTo 31).map { media(it,0).uri }, summarizeLibraryStorage(entries).largest.map { it.uri })
        assertEquals(summarizeLibraryStorage(entries).largest, summarizeLibraryStorage(entries.reversed()).largest)
        assertTrue(summarizeLibraryStorage(emptyList()).largest.isEmpty())
    }

    @Test fun tiedRankingMatchesFullSortAndCheckpointCanCancel() {
        val entries = (1..1000).map { media(it, (it % 10 + 1).toLong()) }.reversed()
        val expected = entries.sortedWith(compareByDescending<MediaEntry> { it.bytes }.thenBy { it.uri }).take(20)
        assertEquals(expected, summarizeLibraryStorage(entries).largest)
        var calls = 0
        try {
            summarizeLibraryStorage(entries) { if (++calls == 2) throw java.util.concurrent.CancellationException() }
            fail("Expected cancellation")
        } catch (_: java.util.concurrent.CancellationException) { assertEquals(2, calls) }
    }

    @Test fun formattingAndHiddenScope() {
        assertEquals("1 KiB", formatLogicalBytes(BigInteger.valueOf(1024), Locale.US))
        assertEquals("1.5 MiB", formatLogicalBytes(BigInteger.valueOf(1572864), Locale.US))
        val a = media(1, 12)
        val b = media(2, 500)
        val s = summarizeLibraryStorage(scopedGalleryMedia(listOf(a,b), setOf(b.uri), false))
        assertEquals(BigInteger.valueOf(12), s.knownBytes)
        assertEquals(listOf(a), s.largest)
    }
}
