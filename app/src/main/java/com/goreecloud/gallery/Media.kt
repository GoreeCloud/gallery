// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

/** One photo or video that Android lists on this phone. */
data class Media(
    val id: Long,
    val video: Boolean,
    val name: String,
    val folder: String,
    val albumId: Long,
    val album: String,
    /** Milliseconds. The date in the photo when Android knows it, otherwise the date of the file. */
    val taken: Long,
    val changed: Long,
    val size: Long,
    val width: Int = 0,
    val height: Int = 0,
    val length: Long = 0,
    val mime: String = "",
    /** Milliseconds when Android deletes an item in Trash. Zero for everything else. */
    val expires: Long = 0,
    /** False when Android had no date and Gallery had to look for one. */
    val dated: Boolean = true,
) {
    /** Stays the same when Android gives the file a new number, for example after a new phone. */
    val mark: String get() = folder + name

    /** A number for this item alone. Android counts photos and videos in one list, but the sign keeps them apart for sure. */
    val key: Long get() = if (video) id.inv() else id
}

data class Album(val id: Long, val name: String, val cover: Media, val count: Int)

/** Albums with the newest one first. */
fun albumsOf(items: List<Media>): List<Album> =
    items.groupBy { it.albumId }.map { (id, all) -> Album(id, all.first().album, all.first(), all.size) }

fun lengthText(milliseconds: Long): String {
    val seconds = (milliseconds + 500) / 1000
    val h = seconds / 3600
    val m = seconds / 60 % 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun sizeText(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 10_000_000 -> "%.0f MB".format(bytes / 1e6)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    else -> "%d KB".format((bytes + 999) / 1000)
}

fun countText(count: Int, one: String, many: String = one + "s"): String =
    "%,d ".format(count) + if (count == 1) one else many

/** Whole days until Android deletes an item. Never less than zero. */
fun daysLeft(expires: Long, now: Long): Int =
    ((expires - now).coerceAtLeast(0) + 86_399_999).div(86_400_000).toInt()
