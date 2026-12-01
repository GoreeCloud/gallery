package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test

class PlaybackTest {
    private fun media(id: String, video: Boolean = false) = MediaEntry(
        "content://media/" + id, id, "Camera", if (video) "video/mp4" else "image/jpeg",
        1L, 100L, 10, 10
    )
    @Test fun slideshowSkipsVideosAndStopsAtEnd() {
        val a = media("a")
        val b = media("b", true)
        val c = media("c")
        assertEquals(c.uri, nextSlideshowPhoto(listOf(a,b,c), a.uri))
        assertNull(nextSlideshowPhoto(listOf(a,b,c), c.uri))
    }
    @Test fun slideshowDoesNotAdvanceForMissingSource() {
        assertNull(nextSlideshowPhoto(listOf(media("a")), "missing"))
        assertNull(nextSlideshowPhoto(emptyList(), "missing"))
    }
    @Test fun seekClampsToDuration() {
        assertEquals(0, boundedSeek(1000,-10000,5000))
        assertEquals(5000, boundedSeek(1000,10000,5000))
        assertEquals(3000, boundedSeek(1000,2000,5000))
        assertEquals(0, boundedSeek(1000,10000,-1))
    }
    @Test fun seekDoesNotOverflow() {
        assertEquals(Int.MAX_VALUE, boundedSeek(Int.MAX_VALUE,Int.MAX_VALUE,Int.MAX_VALUE))
    }
    @Test fun timeLabels() {
        assertEquals("0:00", playbackTime(-1))
        assertEquals("1:01", playbackTime(61000))
        assertEquals("1:02:03", playbackTime(3723000))
    }
}
