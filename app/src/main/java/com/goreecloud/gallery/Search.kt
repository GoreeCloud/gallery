// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * Finds items by name, album and date words. Every word that is typed must match.
 * Nothing leaves the phone, and nothing is remembered.
 */
fun search(
    query: String, items: List<Media>, favorites: Set<String>,
    today: LocalDate, zone: ZoneId, locale: Locale = Locale.getDefault(),
): List<Media> {
    val words = query.lowercase(locale).split(' ', ',').filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    val dates = HashMap<LocalDate, Set<String>>()
    return items.filter { item ->
        val name = item.name.lowercase(locale)
        val album = item.album.lowercase(locale)
        val day = dayOf(item.taken, zone)
        val date = dates.getOrPut(day) { dateWords(day, today, locale) }
        words.all { word ->
            when (word) {
                "video", "videos" -> item.video || word in name || word in album
                "photo", "photos" -> !item.video || word in name || word in album
                "favorite", "favorites" -> item.mark in favorites || word in name || word in album
                else -> word in name || word in album || date.any { it == word || (word.length >= 3 && it.startsWith(word)) }
            }
        }
    }
}

private fun dateWords(day: LocalDate, today: LocalDate, locale: Locale): Set<String> = buildSet {
    add(day.year.toString())
    add(day.dayOfMonth.toString())
    add(day.month.getDisplayName(TextStyle.FULL, locale).lowercase(locale))
    add(day.dayOfWeek.getDisplayName(TextStyle.FULL, locale).lowercase(locale))
    if (day == today) add("today")
    if (day == today.minusDays(1)) add("yesterday")
}
