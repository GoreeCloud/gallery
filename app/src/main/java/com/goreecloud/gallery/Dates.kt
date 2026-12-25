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
    private var known: HashMap<String, Long>? = null

    private fun key(item: Media) = "${item.id}-${item.changed}-${item.size}"

    private fun remembered(): HashMap<String, Long> = known ?: HashMap<String, Long>().also { map ->
        runCatching { file.forEachLine { line -> val at = line.lastIndexOf(' '); if (at > 0) map[line.take(at)] = line.drop(at + 1).toLong() } }
        known = map
    }

    /** Uses what is remembered, then the name. It opens no photo, so it is fast. */
    @Synchronized
    fun quick(item: Media, zone: ZoneId): Long =
        remembered()[key(item)]?.takeIf { it != 0L } ?: nameDate(item.name, zone) ?: item.taken

    /** Opens the photos that were never looked at. Returns true when a date was found. */
    @Synchronized
    fun look(items: List<Media>, zone: ZoneId, go: () -> Boolean): Boolean {
        val map = remembered()
        var better = false
        val fresh = StringBuilder()
        for (item in items) {
            if (!go()) break
            val key = key(item)
            if (item.video || key in map) continue
            val date = inside(item.uri, zone) ?: 0L
            map[key] = date
            fresh.append(key).append(' ').append(date).append('\n')
            better = better || date != 0L
        }
        if (fresh.isNotEmpty()) runCatching { file.appendText(fresh.toString()) }
        return better
    }

    private fun inside(uri: Uri, zone: ZoneId): Long? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            photoDate(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL), exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL), zone)
                ?: photoDate(exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED), exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_DIGITIZED), zone)
        }
    }.getOrNull()
}
