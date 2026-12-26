// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import android.provider.MediaStore.MediaColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

val Media.uri: Uri
    get() = ContentUris.withAppendedId(
        if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id,
    )

enum class Access { All, Some, None }

/** Reads Android's own list of photos and videos. Gallery keeps no copy of it. */
class Library(private val context: Context) {
    private val resolver: ContentResolver = context.contentResolver
    private val dates = DateFinder(context)
    private val looking = Mutex()

    fun access(): Access {
        fun has(name: String) = context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
        if (Build.VERSION.SDK_INT < 33) return if (has(Manifest.permission.READ_EXTERNAL_STORAGE)) Access.All else Access.None
        if (has(Manifest.permission.READ_MEDIA_IMAGES) && has(Manifest.permission.READ_MEDIA_VIDEO)) return Access.All
        if (Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)) return Access.Some
        if (has(Manifest.permission.READ_MEDIA_IMAGES) || has(Manifest.permission.READ_MEDIA_VIDEO)) return Access.Some
        return Access.None
    }

    /** Says when something was added, changed or removed. */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    /** Looks into photos that have no date yet, and calls [found] when the order may have changed. */
    suspend fun findDates(items: List<Media>, found: () -> Unit) = withContext(Dispatchers.IO) {
        val job = coroutineContext
        // The app and its widgets can ask at the same time. The one that waited hears that there may be news.
        val waited = !looking.tryLock()
        if (waited) looking.lock()
        try {
            if (waited) found()
            dates.look(items.filterNot { it.dated }, java.time.ZoneId.systemDefault(), { job.isActive }, found)
        } finally { looking.unlock() }
    }

    /** Newest first. With [limit], only the newest ones, so the first screen does not wait for the rest. */
    suspend fun read(trash: Boolean = false, limit: Int = 0): List<Media> = withContext(Dispatchers.IO) {
        if (access() == Access.None) return@withContext emptyList()
        val order = if (trash) MediaColumns.DATE_EXPIRES + " DESC" else MediaColumns.DATE_TAKEN + " DESC, " + MediaColumns.DATE_MODIFIED + " DESC"
        val what = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, FileColumns.MEDIA_TYPE + " IN (?, ?)")
            putStringArray(
                ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                arrayOf(FileColumns.MEDIA_TYPE_IMAGE.toString(), FileColumns.MEDIA_TYPE_VIDEO.toString()),
            )
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, order)
            if (trash) putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            if (limit > 0) putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
        }
        val found = ArrayList<Media>()
        val zone = java.time.ZoneId.systemDefault()
        resolver.query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), COLUMNS, what, null)?.use { row ->
            val c = COLUMNS.map { row.getColumnIndexOrThrow(it) }
            while (row.moveToNext()) {
                val changed = row.getLong(c[7]) * 1000
                val said = row.getLong(c[6])
                val taken = said.takeIf { it > 0 } ?: changed.takeIf { it > 0 } ?: (row.getLong(c[8]) * 1000)
                found += Media(
                    id = row.getLong(c[0]), video = row.getInt(c[1]) == FileColumns.MEDIA_TYPE_VIDEO,
                    name = row.getString(c[2]) ?: "", folder = row.getString(c[3]) ?: "",
                    albumId = row.getLong(c[4]), album = row.getString(c[5]) ?: "Main folder",
                    taken = taken, changed = changed, size = row.getLong(c[9]),
                    width = row.getInt(c[10]), height = row.getInt(c[11]), length = row.getLong(c[12]),
                    mime = row.getString(c[13]) ?: "", expires = row.getLong(c[14]) * 1000, dated = said > 0,
                ).let { if (it.dated) it else it.copy(taken = dates.quick(it, zone)) }
            }
        }
        if (!trash) found.sortByDescending { it.taken }
        found
    }

    /** Saves one picture of a video as a new photo. Returns false when the video cannot give one. */
    suspend fun savePicture(picture: Bitmap, name: String): Boolean = withContext(Dispatchers.IO) {
        val values = android.content.ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, name)
            put(MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaColumns.RELATIVE_PATH, "Pictures/Gallery")
            put(MediaColumns.IS_PENDING, 1)
        }
        val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
        val written = runCatching {
            resolver.openOutputStream(target)?.use { picture.compress(Bitmap.CompressFormat.JPEG, 95, it) } == true
        }.getOrDefault(false)
        if (written) {
            values.clear(); values.put(MediaColumns.IS_PENDING, 0)
            resolver.update(target, values, null, null)
        } else resolver.delete(target, null, null)
        written
    }

    /** Android asks the person before anything moves to or from Trash. */
    fun askTrash(items: List<Media>, into: Boolean) = MediaStore.createTrashRequest(resolver, items.map { it.uri }, into).intentSender

    fun askWrite(items: List<Media>) = MediaStore.createWriteRequest(resolver, items.map { it.uri }).intentSender

    /**
     * Moves items into an album folder on the same storage. Android renames the file, so nothing is copied.
     * Returns each item that moved with its new mark, because Android may change a name that already exists there.
     */
    suspend fun moveTo(items: List<Media>, folder: String): Map<Media, String> = withContext(Dispatchers.IO) {
        val place = android.content.ContentValues().apply { put(MediaColumns.RELATIVE_PATH, folder) }
        val moved = LinkedHashMap<Media, String>()
        for (item in items) runCatching {
            if (resolver.update(item.uri, place, null, null) == 1) moved[item] = resolver.query(item.uri, arrayOf(MediaColumns.RELATIVE_PATH, MediaColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) + it.getString(1) else null } ?: (folder + item.name)
        }
        moved
    }

    /** Android counts an album by its place, so an album with a new name also has a new number. */
    suspend fun albumIdOf(item: Media): Long? = withContext(Dispatchers.IO) {
        runCatching { resolver.query(item.uri, arrayOf(MediaColumns.BUCKET_ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null } }.getOrNull()
    }

    fun askDelete(items: List<Media>) = MediaStore.createDeleteRequest(resolver, items.map { it.uri }).intentSender

    /**
     * Shares items. From Android 12 on, the other app gets a view of the file without the place in it.
     * Android 11 cannot do that, so [hidesPlace] is false there and the person is told.
     */
    fun shareIntent(items: List<Media>): Intent {
        val plain = items.map { it.uri }
        val uris = ArrayList(if (hidesPlace) MediaStore.getRedactedUri(resolver, plain) else plain)
        val type = when {
            items.all { it.video } -> "video/*"
            items.none { it.video } -> "image/*"
            else -> "*/*"
        }
        val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        send.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uris[0]).apply {
            uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) }
        }
        return Intent.createChooser(send, null)
    }

    companion object {
        /** Android refuses a question about more items than this. */
        const val ONE_QUESTION = 2000
        /** Other apps and Android itself fail when they get many more than this at once. */
        const val ONE_SHARE = 500

        val hidesPlace: Boolean get() = Build.VERSION.SDK_INT >= 31

        /** From Android 14 on, a person can allow single photos. */
        val someAllowed: Boolean get() = Build.VERSION.SDK_INT >= 34

        fun wanted(): Array<String> = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        private val COLUMNS = arrayOf(
            FileColumns._ID, FileColumns.MEDIA_TYPE, MediaColumns.DISPLAY_NAME, MediaColumns.RELATIVE_PATH,
            MediaColumns.BUCKET_ID, MediaColumns.BUCKET_DISPLAY_NAME, MediaColumns.DATE_TAKEN, MediaColumns.DATE_MODIFIED,
            MediaColumns.DATE_ADDED, MediaColumns.SIZE, MediaColumns.WIDTH, MediaColumns.HEIGHT, MediaColumns.DURATION,
            MediaColumns.MIME_TYPE, MediaColumns.DATE_EXPIRES,
        )
    }
}
