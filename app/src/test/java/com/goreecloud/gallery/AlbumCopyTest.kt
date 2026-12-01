package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking

class AlbumCopyTest {
    @Test fun receiptChecksBytesAndDigest() = runBlocking {
        val source = "abc".toByteArray()
        val output = ByteArrayOutputStream()
        val receipt = streamReceipt(ByteArrayInputStream(source), output)
        assertEquals(3L, receipt.count)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", receipt.sha256)
        assertArrayEquals(source, output.toByteArray())
        assertEquals(receipt, streamReceipt(ByteArrayInputStream(output.toByteArray())))
        assertNotEquals(receipt, streamReceipt(ByteArrayInputStream("abd".toByteArray())))
    }
    @Test fun namesPermitHumanLabels() {
        assertTrue(validAlbumName("Family 2026"))
        assertTrue(validAlbumName("Vacances été"))
        assertTrue(validAlbumName("A".repeat(64)))
    }
    @Test fun traversalAndAmbiguityRejected() {
        listOf("", ".", "..", "../Camera", "a/b", "a\\b", " a", "a ", ".hidden", "a\n", "a".repeat(65)).forEach {
            assertFalse(it, validAlbumName(it))
        }
    }
    @Test fun controlledPath() {
        assertEquals("DCIM/GoreeCloud Gallery/Family 2026/", galleryAlbumPath("Family 2026"))
    }
    @Test(expected = IllegalArgumentException::class) fun invalidPathRejected() { galleryAlbumPath("../Camera") }
    @Test fun explicitSupportedTypes() {
        assertEquals("jpg", copyExtension("image/jpeg"))
        assertEquals("mp4", copyExtension("video/mp4"))
        assertNull(copyExtension("application/octet-stream"))
        assertNull(copyExtension("image/svg+xml"))
    }
    @Test fun copyNamesUseNewIdentityAndSafeExtension() {
        val a = albumCopyName("image/png", UUID.fromString("00000000-0000-0000-0000-000000000001"))
        val b = albumCopyName("image/png", UUID.fromString("00000000-0000-0000-0000-000000000002"))
        assertNotEquals(a, b)
        assertTrue(a.endsWith(".png"))
        assertFalse(a.contains("/"))
    }
}
