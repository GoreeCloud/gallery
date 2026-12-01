package com.goreecloud.gallery

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

data class MediaEntry(val uri: String, val name: String, val album: String,
    val mime: String, val taken: Long, val bytes: Long, val width: Int, val height: Int) {
    val video get() = mime.startsWith("video/")
}

enum class MediaFilter { All, Photos, Videos, Favorites }

fun filterMedia(items: List<MediaEntry>, query: String, filter: MediaFilter,
    favorites: Set<String>, album: String? = null): List<MediaEntry> {
    val term = query.trim()
    return items.filter {
        (album == null || album == it.album) &&
        (term.isEmpty() || it.name.contains(term, true) || it.album.contains(term, true)) &&
        when (filter) {
            MediaFilter.All -> true
            MediaFilter.Photos -> !it.video
            MediaFilter.Videos -> it.video
            MediaFilter.Favorites -> it.uri in favorites
        }
    }.sortedByDescending { it.taken }
}

fun readMedia(resolver: ContentResolver, images: Boolean, videos: Boolean): List<MediaEntry> {
    val results = mutableListOf<MediaEntry>()
    fun read(collection: Uri) {
        val columns = arrayOf("_id", "_display_name", "bucket_display_name", "mime_type",
            "datetaken", "date_added", "_size", "width", "height")
        resolver.query(collection, columns, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                results += MediaEntry(ContentUris.withAppendedId(collection, c.getLong(0)).toString(),
                    c.getString(1) ?: "Unnamed", c.getString(2) ?: "Other",
                    c.getString(3) ?: "application/octet-stream",
                    c.getLong(4).takeIf { it > 0 } ?: c.getLong(5) * 1000,
                    c.getLong(6), c.getInt(7), c.getInt(8))
            }
        }
    }
    if (images) read(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
    if (videos) read(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
    return results.sortedByDescending { it.taken }
}
