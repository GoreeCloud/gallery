package com.goreecloud.gallery

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import org.junit.Assert.*
import org.junit.Test

class PrivatePhotoShareTest {
    private fun fixture(extra: String? = null, tail: Boolean = false): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.write(byteArrayOf(-119,80,78,71,13,10,26,10))
            fun chunk(name: String, length: Int) {
                out.writeInt(length); out.writeBytes(name); out.write(ByteArray(length)); out.writeInt(0)
            }
            chunk("IHDR",13); chunk("sRGB",1)
            if (extra != null) chunk(extra,4)
            chunk("IDAT",8); chunk("IEND",0)
            if (tail) out.writeByte(1)
        }
        return bytes.toByteArray()
    }
    @Test fun metadataPolicyAllowsOnlyKnownPixelAndColorChunks() {
        assertTrue(privatePngAllowed(fixture().inputStream()))
        for (kind in listOf("eXIf","tEXt","iTXt","zTXt","iCCP","acTL","zzZZ"))
            assertFalse(kind, privatePngAllowed(fixture(kind).inputStream()))
        assertFalse(privatePngAllowed(fixture(tail=true).inputStream()))
        assertFalse(privatePngAllowed(fixture().dropLast(2).toByteArray().inputStream()))
    }
    @Test fun supportAndBounds() {
        val item = MediaEntry("content://media/external/images/media/1","Photo.jpg","Camera","image/jpeg",0,100,4000,3000)
        assertTrue(privateShareSupported(item))
        assertFalse(privateShareSupported(item.copy(mime="video/mp4")))
        assertFalse(privateShareSupported(item.copy(mime="image/gif")))
        assertEquals(2048 to 1536,boundedDimensions(4000,3000,PRIVATE_SHARE_EDGE))
    }
}
