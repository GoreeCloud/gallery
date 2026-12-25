// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.Context
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

private val InPhoto = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")
private val InName = Regex("""(?<!\d)((?:19|20)\d{2})[-_.]?(\d{2})[-_.]?(\d{2})(?:[-_. T]{1,4}(\d{2})[-_.h]?(\d{2})[-_.m]?(\d{2}))?""")

private fun believable(at: LocalDateTime) = at.year in 1990..2100

/** The time that a camera wrote into a photo. Cameras often leave out the time zone, so the zone of the phone fills in. */
fun photoDate(text: String?, offset: String?, zone: ZoneId): Long? {
    val at = runCatching { LocalDateTime.parse(text?.trim().orEmpty().take(19), InPhoto) }.getOrNull()?.takeIf(::believable) ?: return null
    val shift = runCatching { ZoneOffset.of(offset?.trim().orEmpty()) }.getOrNull()
    return if (shift != null) OffsetDateTime.of(at, shift).toInstant().toEpochMilli() else at.atZone(zone).toInstant().toEpochMilli()
}

/** The date in a file name such as IMG_20230512_141503.jpg. Without a time, noon keeps the photo on its day. */
fun nameDate(name: String, zone: ZoneId): Long? {
    val found = InName.find(name) ?: return null
    val n = found.groupValues.drop(1).map { it.toIntOrNull() }
    val at = runCatching { LocalDateTime.of(n[0]!!, n[1]!!, n[2]!!, n[3] ?: 12, n[4] ?: 0, n[5] ?: 0) }.getOrNull()
    return at?.takeIf(::believable)?.atZone(zone)?.toInstant()?.toEpochMilli()
}

/**
 * Android leaves the date empty for many photos that were copied from another phone or computer, because it is unsure
 * about the time zone. Gallery then looks into the photo itself, once, and remembers the answer.
 */
class DateFinder(private val context: Context) {
    private val file = File(context.filesDir, "dates.txt")
    private val known: ConcurrentHashMap<String, Long> by lazy {
        ConcurrentHashMap<String, Long>().also { map ->
            runCatching { file.forEachLine { line -> val at = line.lastIndexOf(' '); if (at > 0) map[line.take(at)] = line.drop(at + 1).toLong() } }
        }
    }

    private fun key(item: Media) = "${item.id}-${item.changed}-${item.size}"

    /** Uses what is remembered, then the name. It opens no photo, so it is fast. */
    fun quick(item: Media, zone: ZoneId): Long = known[key(item)]?.takeIf { it != 0L } ?: nameDate(item.name, zone) ?: item.taken

    /**
     * Opens the photos that were never looked at. It saves after every [STEP] photos and says so with [found] when a
     * date was better than the one shown. Only one of these may run at a time.
     */
    fun look(items: List<Media>, zone: ZoneId, go: () -> Boolean, found: () -> Unit) {
        val fresh = StringBuilder()
        var looked = 0
        var better = false
        fun keep() {
            if (fresh.isEmpty()) return
            runCatching { file.appendText(fresh.toString()) }
            fresh.clear(); looked = 0
            if (better) { better = false; found() }
        }
        for (item in items) {
            if (!go()) break
            val key = key(item)
            if (item.video || known.containsKey(key)) continue
            val date = inside(item.uri, zone) ?: 0L
            known[key] = date
            fresh.append(key).append(' ').append(date).append('\n')
            better = better || (date != 0L && date != item.taken)
            if (++looked >= STEP) keep()
        }
        keep()
    }

    private fun inside(uri: Uri, zone: ZoneId): Long? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            photoDate(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL), exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL), zone)
                ?: photoDate(exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED), exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_DIGITIZED), zone)
        }
    }.getOrNull()

    private companion object { const val STEP = 3000 }
}
