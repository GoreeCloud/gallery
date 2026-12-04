package com.goreecloud.gallery

import android.content.ContentResolver
import android.content.ContentValues
import androidx.core.net.toUri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

private val albumNamePattern = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N} _-]{0,63}")
fun validAlbumName(value: String): Boolean =
    value == value.trim() && albumNamePattern.matches(value)

fun galleryAlbumPath(name: String): String {
    require(validAlbumName(name))
    return "DCIM/GoreeCloud Gallery/" + name + "/"
}

private val supportedExtensions = mapOf(
    "image/jpeg" to "jpg", "image/png" to "png", "image/webp" to "webp",
    "image/gif" to "gif", "image/heic" to "heic", "image/heif" to "heif",
    "image/avif" to "avif", "video/mp4" to "mp4", "video/webm" to "webm",
    "video/3gpp" to "3gp", "video/quicktime" to "mov", "video/x-matroska" to "mkv"
)
fun copyExtension(mime: String): String? = supportedExtensions[mime]
fun albumCopyName(mime: String, id: UUID): String =
    "Gallery-" + id + "." + requireNotNull(copyExtension(mime))

const val ALBUM_COPY_LIMIT = 20
data class CopyReceipt(val count: Long, val sha256: String)
data class AlbumCopyResult(val completed: Int, val failed: Int)

internal suspend fun streamReceipt(input: InputStream, output: java.io.OutputStream? = null): CopyReceipt {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var count = 0L
    while (true) {
        currentCoroutineContext().ensureActive()
        val n = input.read(buffer)
        if (n < 0) break
        if (n == 0) continue
        output?.write(buffer, 0, n)
        digest.update(buffer, 0, n)
        count += n
    }
    return CopyReceipt(count, digest.digest().joinToString("") { "%02x".format(it) })
}

// Caller supplies only the current, permission-validated MediaStore entries.
// The source is opened read-only; only the new app-owned pending row can be cleaned up.
private suspend fun copyOne(resolver: ContentResolver, entry: MediaEntry, name: String) {
    if (Build.VERSION.SDK_INT < 29) error("Album copying requires Android 10+")
    val mime = entry.mime
    val source = entry.uri.toUri()
    require(source.scheme == "content" && source.authority == "media")
    require(copyExtension(mime) != null)
    val collection = if (entry.video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, albumCopyName(mime, UUID.randomUUID()))
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        put(MediaStore.MediaColumns.RELATIVE_PATH, galleryAlbumPath(name))
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val target = resolver.insert(collection, values) ?: error("New media row unavailable")
    var published = false
    try {
        val original = resolver.openInputStream(source)?.use { input ->
            resolver.openOutputStream(target, "w")?.use { output ->
                streamReceipt(input, output)
            } ?: error("New media output unavailable")
        } ?: error("Source unavailable")
        check(original.count > 0)
        val readback = resolver.openInputStream(target)?.use { streamReceipt(it) }
            ?: error("Could not verify copy")
        check(original == readback)
        currentCoroutineContext().ensureActive()
        check(resolver.update(target, ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }, null, null) == 1)
        published = true
    } finally {
        if (!published) runCatching { resolver.delete(target, null, null) }
    }
}

suspend fun copyToGalleryAlbum(resolver: ContentResolver, entries: List<MediaEntry>, name: String): AlbumCopyResult {
    require(validAlbumName(name))
    require(entries.isNotEmpty() && entries.size <= ALBUM_COPY_LIMIT)
    require(entries.distinctBy { it.uri }.size == entries.size)
    var completed = 0
    var failed = 0
    for (entry in entries) {
        currentCoroutineContext().ensureActive()
        try {
            copyOne(resolver, entry, name)
            completed++
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { failed++ }
    }
    return AlbumCopyResult(completed, failed)
}
