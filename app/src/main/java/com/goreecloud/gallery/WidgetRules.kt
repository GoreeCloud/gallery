// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import java.time.LocalDate
import java.time.ZoneId

/** The three widgets. */
enum class Piece { Day, Frame, Favorites }

/** How a widget is laid out. The size comes from the home screen, in dp. */
enum class Form {
    Small, Wide, Tall;

    companion object {
        fun of(width: Float, height: Float): Form = when {
            width < 200 -> Small
            height >= 240 -> Tall
            else -> Wide
        }
    }
}

/** What the person chose for one widget. */
data class WidgetChoice(
    /** Shows the picture of the icon until a tap, because other people can see a home screen. */
    val covered: Boolean = true,
    val onlyFavorites: Boolean = false,
    val album: Long? = null,
    val albumName: String = "",
    /** How often the arrow was used. */
    val step: Int = 0,
)

/** Photos from one earlier year. */
class Year(val ago: Int, val photos: List<Media>, val cover: Media)

/**
 * Photos from this day in earlier years, the newest year first. In a year without February 29, its photos appear on
 * February 28. Every year is shown by a favorite when there is one, otherwise by the photo in the middle of the day.
 */
fun onThisDay(photos: List<Media>, favorites: Set<String>, today: LocalDate, zone: ZoneId): List<Year> {
    val leapGuest = today.monthValue == 2 && today.dayOfMonth == 28 && !today.isLeapYear
    return photos.filter { !it.video }.groupBy { dayOf(it.taken, zone) }
        .filterKeys { day -> day.year < today.year && day.monthValue == today.monthValue && (day.dayOfMonth == today.dayOfMonth || (leapGuest && day.dayOfMonth == 29)) }
        .entries.groupBy({ it.key.year }, { it.value }).entries.sortedByDescending { it.key }
        .map { (year, days) -> val all = days.flatten(); Year(today.year - year, all, all.firstOrNull { it.mark in favorites } ?: all[all.size / 2]) }
}

/** Starts with the year that has the most photos. The arrow then goes through the others. */
fun yearFor(years: List<Year>, step: Int): Year? {
    if (years.isEmpty()) return null
    val best = years.indices.maxBy { years[it].photos.size }
    return years[Math.floorMod(best + step, years.size)]
}

/** Another photo each day, and the next one with every tap on the arrow. */
fun photoFor(photos: List<Media>, today: LocalDate, step: Int): Media? =
    if (photos.isEmpty()) null else photos[Math.floorMod(today.toEpochDay() + step, photos.size.toLong()).toInt()]

/** The photos with a heart. The heart that was given last comes first. */
fun heartsFirst(photos: List<Media>, favorites: Set<String>): List<Media> {
    val order = HashMap<String, Int>(favorites.size * 2)
    favorites.forEachIndexed { i, mark -> order[mark] = i }
    return photos.filter { !it.video && it.mark in order }.sortedByDescending { order[it.mark] }
}

fun agoText(years: Int): String = if (years == 1) "Last year" else "$years years ago"

/** The words on a widget. [tight] is for a small widget or very large letters. */
object Say {
    fun cover(piece: Piece, count: Int, album: String, tight: Boolean) = when {
        tight -> "Tap to show"
        piece == Piece.Day -> "Tap to show " + countText(count, "photo")
        piece == Piece.Frame -> "Tap to show $album"
        else -> "Tap to show favorites"
    }
    fun noAccess(tight: Boolean) = if (tight) "Allow photos" else "Allow photos in Gallery"
    fun noDay(tight: Boolean) = if (tight) "Nothing today" else "Nothing from this day"
    fun noAlbum(tight: Boolean, before: Boolean) = when { tight -> "Choose album"; before -> "Choose another album"; else -> "Choose an album" }
    fun noHearts(tight: Boolean) = if (tight) "Add a heart" else "Give a photo a heart"
    fun trouble(tight: Boolean) = if (tight) "Tap to retry" else "Could not show it. Tap to retry"
}

/** How many tiles Favorites shows. The layouts exist for these numbers. */
fun tileCount(form: Form, photos: Int): Int = when (form) {
    Form.Small -> minOf(photos, 1)
    Form.Wide -> when { photos >= 5 -> 5; photos >= 3 -> 3; else -> photos }
    Form.Tall -> when { photos >= 6 -> 6; photos >= 3 -> 3; else -> photos }
}
