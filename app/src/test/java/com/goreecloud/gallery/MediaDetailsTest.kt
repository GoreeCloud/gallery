package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test

class MediaDetailsTest {
    private val entry = MediaEntry("content://private/1", "Photo.jpg", "Camera", "image/jpeg", 0, 0, 0, 0)
    @Test fun missingMetadataIsNotInvented() {
        val rows = mediaDetailRows(entry).toMap()
        assertEquals("Unavailable", rows["Dimensions"])
        assertEquals("Unavailable", rows["Size"])
        assertEquals("Unavailable", rows["Media date"])
    }
    @Test fun knownMetadataAndPrivacy() {
        val rows = mediaDetailRows(entry.copy(width = 1200, height = 800, bytes = 100, taken = 1000)).toMap()
        assertEquals("1200 × 800 px", rows["Dimensions"])
        assertEquals("image/jpeg", rows["Format"])
        assertNotEquals("Unavailable", rows["Size"])
        assertNotEquals("Unavailable", rows["Media date"])
        assertFalse(rows.values.any { it.contains(entry.uri) })
    }
    @Test fun unknownFormatAndPartialDimensions() {
        val rows = mediaDetailRows(entry.copy(mime = "application/octet-stream", width = 1200, height = -1, bytes = -1, taken = -1)).toMap()
        assertEquals("Unavailable", rows["Format"])
        assertEquals("Unavailable", rows["Dimensions"])
        assertEquals("Unavailable", rows["Size"])
        assertEquals("Unavailable", rows["Media date"])
    }
}
