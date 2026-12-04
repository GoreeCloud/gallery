package com.goreecloud.gallery

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// Versioned, authenticated, bounded envelope. No Android URI I/O in the codec.
private val backupMagic = "GCANNO01".toByteArray(Charsets.US_ASCII)
private const val SALT_BYTES = 16
private const val NONCE_BYTES = 12
private const val HEADER_BYTES = 8 + SALT_BYTES + NONCE_BYTES
private const val MAX_PAYLOAD = 8 * 1024 * 1024
internal const val MAX_ANNOTATION_BACKUP_BYTES = MAX_PAYLOAD + HEADER_BYTES + 16
private const val KDF_ROUNDS = 600000

private fun backupCipher(mode: Int, password: CharArray, header: ByteArray): Cipher {
    require(password.size in 12..256)
    require(header.size == HEADER_BYTES && header.copyOfRange(0,8).contentEquals(backupMagic))
    val spec = PBEKeySpec(password, header.copyOfRange(8,8+SALT_BYTES), KDF_ROUNDS, 256)
    val key = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    try {
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key,"AES"), GCMParameterSpec(128,header.copyOfRange(8+SALT_BYTES,HEADER_BYTES)))
            updateAAD(header)
        }
    } finally { key.fill(0) }
}

/** Caller must supply only currently authorized visible media, never a raw preference dump. */
internal fun visibleAnnotationBackup(values: Map<String, MediaAnnotation>, visible: List<MediaEntry>): Map<String,MediaAnnotation> {
    require(validAnnotations(values))
    return visible.groupBy { it.uri }.values.mapNotNull { matches ->
        val entry = matches.singleOrNull() ?: return@mapNotNull null
        annotationFor(entry,values)?.let { entry.uri to it }
    }.toMap()
}

internal fun encryptAnnotationBackup(values: Map<String,MediaAnnotation>, password: CharArray): ByteArray {
    val payload = encodeAnnotations(values).sorted().joinToString("\n").toByteArray(Charsets.UTF_8)
    return try {
        require(payload.size <= MAX_PAYLOAD)
        val header = ByteArray(HEADER_BYTES).also { SecureRandom().nextBytes(it); backupMagic.copyInto(it) }
        header + backupCipher(Cipher.ENCRYPT_MODE,password,header).doFinal(payload)
    } finally { payload.fill(0) }
}

internal fun decryptAnnotationBackup(bytes: ByteArray,password: CharArray): Map<String,MediaAnnotation>? = runCatching {
    require(bytes.size in (HEADER_BYTES+16)..MAX_ANNOTATION_BACKUP_BYTES)
    val header = bytes.copyOfRange(0,HEADER_BYTES)
    val plain = backupCipher(Cipher.DECRYPT_MODE,password,header).doFinal(bytes,HEADER_BYTES,bytes.size-HEADER_BYTES)
    try {
        require(plain.size <= MAX_PAYLOAD)
        val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(plain)).toString()
        val records = if (text.isEmpty()) emptyList() else text.split('\n',limit=MAX_ANNOTATIONS+1)
        require(records.size <= MAX_ANNOTATIONS && records.distinct().size == records.size)
        val result = requireNotNull(decodeAnnotations(records.toSet()))
        // Canonical roundtrip rejects noncanonical Base64, invalid UTF-8 and alternate encodings.
        require(encodeAnnotations(result).sorted().joinToString("\n") == text)
        result
    } finally { plain.fill(0) }
}.getOrNull()

internal data class AnnotationRestorePlan(val additions: Map<String,MediaAnnotation>, val unchanged: Int,
    val conflicts: Int, val unavailable: Int, val overCapacity: Boolean)

/** No writes. Only exact currently visible URI/metadata identities; never replace existing values. */
internal fun planAnnotationRestore(current: Map<String,MediaAnnotation>, backup: Map<String,MediaAnnotation>,
    visible: List<MediaEntry>): AnnotationRestorePlan {
    require(validAnnotations(current) && validAnnotations(backup))
    val byUri = visible.groupBy { it.uri }
    val additions = mutableMapOf<String,MediaAnnotation>()
    var unchanged = 0
    var conflicts = 0
    var unavailable = 0
    for ((uri, record) in backup) {
        val entry = byUri[uri]?.singleOrNull()
        if (entry == null || annotationFor(entry,backup) == null) { unavailable++; continue }
        val old = current[uri]
        when {
            old == record -> unchanged++
            old != null -> conflicts++
            else -> additions[uri] = record
        }
    }
    val overCapacity = current.size + additions.size > MAX_ANNOTATIONS
    return AnnotationRestorePlan(if (overCapacity) emptyMap() else additions.toMap(),unchanged,conflicts,unavailable,overCapacity)
}

/** Caller owns the stream and closes it. Never trust a provider's reported size or available(). */
internal fun readBoundedAnnotationBackup(input: InputStream): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val count = input.read(buffer,0,minOf(buffer.size,MAX_ANNOTATION_BACKUP_BYTES - total + 1))
        if (count == -1) break
        require(count > 0 && count <= buffer.size && count <= MAX_ANNOTATION_BACKUP_BYTES - total) {
            "Invalid or oversized annotation backup"
        }
        out.write(buffer,0,count)
        total += count
    }
    require(total >= HEADER_BYTES+16) { "Truncated annotation backup" }
    return out.toByteArray()
}

/** In-memory preparation only. No persistent write or permission acquisition. */
internal data class PreparedAnnotationRestore internal constructor(
    internal val original: Map<String,MediaAnnotation>,
    internal val backup: Map<String,MediaAnnotation>,
    val plan: AnnotationRestorePlan
)
internal fun prepareAnnotationRestore(current: Map<String,MediaAnnotation>, backup: Map<String,MediaAnnotation>,
    visible: List<MediaEntry>): PreparedAnnotationRestore =
    PreparedAnnotationRestore(current.toMap(),backup.toMap(),planAnnotationRestore(current,backup,visible))

/**
 * Re-evaluate at confirmation using a freshly authorized visible snapshot.
 * Any changed plan or changed local store invalidates the preview. Caller must
 * serialize all writers and durably persist/read back the returned map.
 */
internal fun confirmedAnnotationRestore(prepared: PreparedAnnotationRestore,
    current: Map<String,MediaAnnotation>, visible: List<MediaEntry>): Map<String,MediaAnnotation>? {
    if (current != prepared.original || !validAnnotations(current)) return null
    val fresh = planAnnotationRestore(current,prepared.backup,visible)
    if (fresh != prepared.plan || fresh.overCapacity || fresh.additions.isEmpty()) return null
    return (current + fresh.additions).takeIf(::validAnnotations)
}
