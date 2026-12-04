package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test

class AnnotationBackupTest {
    private fun photo(id: Int) = MediaEntry("content://media/external/images/media/$id","Photo$id.jpg","Camera","image/jpeg",0,1048576,100,100)
    private fun values(entry: MediaEntry, rating: Int = 5) =
        requireNotNull(changeAnnotation(emptyMap(),entry,rating,"Synthetic private note"))
    @Test fun independentPythonKnownAnswerWithUnicodePassphrase() {
        // Fixed salt and nonce are ONLY for this synthetic known-answer test.
        // Generated independently with Python hashlib.pbkdf2_hmac and cryptography AESGCM.
        val envelope = java.util.Base64.getDecoder().decode(
            "R0NBTk5PMDEAAQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRob75WfT/A6EXKZeBk1U3R6/b6e9M66fKLUUgHQm7QTA2TtMN5TPgCxeIX5DC0WgIke4KIExFDzoEDp6O75dTX2eoV7vE1MW/RiA+Nvvk/q9GeITwQ+VnrqogxvX/svJI/27AftNumD6+SyLXm5ZIzMmjzYyBEW4kMMaZiKO0NV8uxsOoqQmiScwuSpu2w8OnclwEbmYxLQ5UAKXdk/4OoMg+4LBDV2/jIjKSi9y2HQB20Hep4A5MUpjjtVDaGvpA==")
        val uri = "content://media/external/images/media/123"
        val expected = mapOf(uri to MediaAnnotation(uri,"ab".repeat(32),4,"Synthetic recovery fixture — café"))
        val password = "synthetic vector café".toCharArray()
        try {
            assertEquals(expected,decryptAnnotationBackup(envelope,password))
        } finally { password.fill('\u0000') }
    }
    @Test fun encryptedRoundtripAndTamperRejection() {
        val records = values(photo(1))
        val password = "synthetic test password".toCharArray()
        val bytes = encryptAnnotationBackup(records,password)
        val second = encryptAnnotationBackup(records,password)
        assertFalse(bytes.contentEquals(second))
        assertFalse(String(bytes,Charsets.ISO_8859_1).contains("Synthetic private note"))
        assertEquals(records,decryptAnnotationBackup(bytes,password))
        assertNull(decryptAnnotationBackup(bytes,"incorrect password".toCharArray()))
        assertNull(decryptAnnotationBackup(bytes.copyOf().also { it[it.lastIndex]=(it.last().toInt() xor 1).toByte() },password))
        assertNull(decryptAnnotationBackup(bytes.copyOf().also { it[0]=0 },password))
        assertNull(decryptAnnotationBackup(ByteArray(MAX_ANNOTATION_BACKUP_BYTES+1),password))
        password.fill('\u0000')
    }
    @Test fun exportAndRestoreRespectScopeAndConflict() {
        val a = photo(1); val b = photo(2); val c = photo(3)
        val backup = values(a) + values(b) + values(c)
        assertEquals(values(a),visibleAnnotationBackup(backup,listOf(a)))
        val plan = planAnnotationRestore(values(a,2),backup,listOf(a,b,c.copy(bytes=99)))
        assertEquals(values(b),plan.additions)
        assertEquals(1,plan.conflicts); assertEquals(1,plan.unavailable)
        assertFalse(plan.overCapacity)
        assertEquals(1,planAnnotationRestore(values(a),backup,listOf(a)).unchanged)
        assertTrue(planAnnotationRestore(emptyMap(),backup,listOf(a,a)).additions.isEmpty())
    }
    @Test fun boundedReaderRejectsTruncationAndOversize() {
        val minimum = ByteArray(52)
        assertArrayEquals(minimum,readBoundedAnnotationBackup(minimum.inputStream()))
        val max = ByteArray(MAX_ANNOTATION_BACKUP_BYTES)
        assertEquals(max.size,readBoundedAnnotationBackup(max.inputStream()).size)
        assertTrue(runCatching { readBoundedAnnotationBackup(ByteArray(51).inputStream()) }.isFailure)
        assertTrue(runCatching { readBoundedAnnotationBackup(ByteArray(MAX_ANNOTATION_BACKUP_BYTES+1).inputStream()) }.isFailure)
        val broken = object : java.io.InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int = 0
        }
        assertTrue(runCatching { readBoundedAnnotationBackup(broken) }.isFailure)
    }
    @Test fun previewMustStillMatchAtConfirmation() {
        val a = photo(1); val b = photo(2)
        val original = values(a,2)
        val backup = values(a) + values(b)
        val prepared = prepareAnnotationRestore(original,backup,listOf(a,b))
        assertEquals(original + values(b),confirmedAnnotationRestore(prepared,original,listOf(a,b)))
        assertNull(confirmedAnnotationRestore(prepared,original,listOf(a)))
        assertNull(confirmedAnnotationRestore(prepared,original,listOf(a,b.copy(bytes=99))))
        assertNull(confirmedAnnotationRestore(prepared,values(a,3),listOf(a,b)))
        assertNull(confirmedAnnotationRestore(prepared,original,listOf(a,b,b)))
        assertTrue(visibleAnnotationBackup(backup,listOf(a,a)).isEmpty())
        val noChanges = prepareAnnotationRestore(original,original,listOf(a))
        assertNull(confirmedAnnotationRestore(noChanges,original,listOf(a)))
    }
    @Test fun capacityFailsWithoutPartialAdditions() {
        val current = (1..MAX_ANNOTATIONS).flatMap { values(photo(it)).entries }.associate { it.key to it.value }
        val new = photo(MAX_ANNOTATIONS+1)
        val plan = planAnnotationRestore(current,values(new),listOf(new))
        assertTrue(plan.overCapacity)
        assertTrue(plan.additions.isEmpty())
    }
}
