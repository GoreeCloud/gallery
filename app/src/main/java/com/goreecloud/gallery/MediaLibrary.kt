package com.goreecloud.gallery

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.MediaStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class MediaEntry(val uri: String, val name: String, val album: String,
    val mime: String, val taken: Long, val bytes: Long, val width: Int, val height: Int,
    val albumKey: String = album) {
    val video get() = mime.startsWith("video/")
}

enum class MediaFilter { All, Photos, Videos, Favorites }
enum class GridDensity(val cellDp: Int) { Large(156), Standard(104), Compact(76) }

fun filterMedia(items: List<MediaEntry>, query: String, filter: MediaFilter,
    favorites: Set<String>, album: String? = null): List<MediaEntry> {
    val term = query.trim()
    return items.filter {
        (album == null || album == it.albumKey) &&
        (term.isEmpty() || it.name.contains(term, true) || it.album.contains(term, true)) &&
        when (filter) {
            MediaFilter.All -> true
            MediaFilter.Photos -> !it.video
            MediaFilter.Videos -> it.video
            MediaFilter.Favorites -> it.uri in favorites
        }
    }.sortedWith(compareByDescending<MediaEntry> { it.taken }.thenBy { it.uri })
}

data class MediaDay(val day: LocalDate?, val entries: List<MediaEntry>)
fun groupByDay(items: List<MediaEntry>, zone: ZoneId): List<MediaDay> =
    items.groupBy { if (it.taken > 0) Instant.ofEpochMilli(it.taken).atZone(zone).toLocalDate() else null }
        .entries.sortedWith(compareByDescending<Map.Entry<LocalDate?, List<MediaEntry>>> { it.key })
        .map { MediaDay(it.key, it.value.sortedWith(compareByDescending<MediaEntry> { it.taken }.thenBy { it.uri })) }

data class MediaAlbum(val key: String, val title: String, val entries: List<MediaEntry>)
fun groupAlbums(items: List<MediaEntry>): List<MediaAlbum> =
    items.groupBy { it.albumKey }.map { (key, entries) ->
        val ordered = entries.sortedWith(compareByDescending<MediaEntry> { it.taken }.thenBy { it.uri })
        MediaAlbum(key, ordered.first().album, ordered)
    }.sortedWith(compareBy<MediaAlbum> { it.title.lowercase(java.util.Locale.ROOT) }.thenBy { it.key })

// Include volume + relative path (or legacy bucket identity) rather than conflating same-name folders.
fun albumIdentity(volume: String?, path: String?, bucket: String?, label: String): String =
    listOf(volume.orEmpty(), path?.takeIf { it.isNotBlank() } ?: bucket?.takeIf { it.isNotBlank() } ?: label)
        .joinToString(separator = "\u0000")

fun sampleSizeFor(width: Int, height: Int, maxEdge: Int): Int {
    if (width <= 0 || height <= 0 || maxEdge <= 0) return 1
    val edge = maxOf(width, height)
    var sample = 1
    while ((edge.toLong() + sample - 1) / sample > maxEdge) sample *= 2
    return sample
}

fun readMedia(resolver: ContentResolver, images: Boolean, videos: Boolean, trashed: Boolean = false,
    signal: CancellationSignal? = null, requireComplete: Boolean = false): List<MediaEntry> {
    if (trashed && Build.VERSION.SDK_INT < 30) return emptyList()
    val results = mutableListOf<MediaEntry>()
    fun read(collection: Uri) {
        signal?.throwIfCanceled()
        val columns = arrayOf("_id", "_display_name", "bucket_display_name", "mime_type",
            "datetaken", "date_added", "_size", "width", "height", "bucket_id") +
            if (Build.VERSION.SDK_INT >= 29) arrayOf("volume_name", "relative_path") else emptyArray()
        val projection = if (trashed) columns + MediaStore.MediaColumns.IS_TRASHED else columns
        val cursor = if (Build.VERSION.SDK_INT >= 30 && trashed) {
            resolver.query(collection, projection, Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            }, signal)
        } else resolver.query(collection, projection, null, null, null, signal)
        if (requireComplete && cursor == null) error("Media provider returned no cursor")
        cursor?.use { c ->
            while (c.moveToNext()) {
                signal?.throwIfCanceled()
                if (trashed && c.getInt(c.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_TRASHED)) != 1) continue
                val label = c.getString(2) ?: "Other"
                val volume = if (Build.VERSION.SDK_INT >= 29) c.getString(10) else null
                val path = if (Build.VERSION.SDK_INT >= 29) c.getString(11) else null
                results += MediaEntry(ContentUris.withAppendedId(collection, c.getLong(0)).toString(),
                    c.getString(1) ?: "Unnamed", label,
                    c.getString(3) ?: "application/octet-stream",
                    c.getLong(4).takeIf { it > 0 } ?: c.getLong(5) * 1000,
                    c.getLong(6), c.getInt(7), c.getInt(8),
                    albumIdentity(volume, path, c.getString(9), label))
            }
        }
    }
    if (images) read(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
    if (videos) read(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
    signal?.throwIfCanceled()
    return results.sortedWith(compareByDescending<MediaEntry> { it.taken }.thenBy { it.uri })
}
