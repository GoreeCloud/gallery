// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Sections and rows are compared by identity, not by content. The screen compares them often, and comparing the content
 * of a large library takes seconds.
 */
class Section(val key: String, val title: String, val detail: String, val items: List<Media>)

/** Where one picture sits inside a group of rows. */
class Tile(val media: Media, val column: Int, val row: Int, val wide: Int = 1, val tall: Int = 1)

/** Something that takes the full width of the list. */
sealed interface Block {
    val section: Section
    class Head(override val section: Section) : Block
    class Tiles(override val section: Section, val tiles: List<Tile>, val rows: Int, val first: Boolean) : Block
}

/** Items with their dates and rows. Rows are worked out once for each width and then kept. */
class Shelf(val items: List<Media>, val sections: List<Section>) {
    private val made = HashMap<Pair<Int, Boolean>, List<Block>>()

    @Synchronized
    fun blocks(columns: Int, plain: Boolean): List<Block> = made.getOrPut(columns to plain) { blocksOf(sections, columns, plain) }

    companion object { val Empty = Shelf(emptyList(), emptyList()) }
}

fun shelfOf(items: List<Media>, today: LocalDate, zone: ZoneId): Shelf = Shelf(items, sectionsOf(items, today, zone))

fun dayOf(milliseconds: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(milliseconds).atZone(zone).toLocalDate()

/** Groups items, newest first, the way people talk about dates. */
fun sectionsOf(items: List<Media>, today: LocalDate, zone: ZoneId, locale: Locale = Locale.getDefault()): List<Section> {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun key(day: LocalDate): Pair<String, String?> = when {
        day > today -> "future" to "Dated in the future"
        day == today -> "today" to "Today"
        day == today.minusDays(1) -> "yesterday" to "Yesterday"
        day >= monday -> "week" to "Earlier this week"
        day >= monday.minusDays(2) -> "weekend" to "Last weekend"
        YearMonth.from(day) == YearMonth.from(today) -> "month" to "Earlier this month"
        else -> YearMonth.from(day).toString() to null
    }
    val groups = LinkedHashMap<String, Pair<String?, MutableList<Media>>>()
    for (item in items) {
        val (k, title) = key(dayOf(item.taken, zone))
        groups.getOrPut(k) { title to mutableListOf() }.second += item
    }
    val month = DateTimeFormatter.ofPattern("LLLL", locale)
    val monthYear = DateTimeFormatter.ofPattern("LLLL yyyy", locale)
    val full = DateTimeFormatter.ofPattern("EEEE, MMMM d", locale)
    return groups.map { (k, group) ->
        val (title, all) = group
        val last = dayOf(all.first().taken, zone)
        val first = dayOf(all.last().taken, zone)
        val name = title ?: last.format(if (last.year == today.year) month else monthYear)
        val detail = when {
            title == null -> countText(all.size, "item")
            first == last -> last.format(full)
            else -> range(first, last, locale)
        }
        Section(k, name, detail, all)
    }
}

private fun range(first: LocalDate, last: LocalDate, locale: Locale): String {
    val day = DateTimeFormatter.ofPattern("MMMM d", locale)
    val end = if (first.month == last.month && first.year == last.year) last.dayOfMonth.toString() else last.format(day)
    return first.format(day) + " to " + end
}

/**
 * Turns sections into rows. A section without a title gets no heading. A section opens with one large picture, and a wide one follows now and then.
 * [plain] keeps every picture the same size.
 */
fun blocksOf(sections: List<Section>, columns: Int = 3, plain: Boolean = false): List<Block> = buildList {
    require(columns >= 3)
    for (section in sections) {
        if (section.title.isNotEmpty()) add(Block.Head(section))
        val all = section.items
        var at = 0
        var line = 0
        val beside = (columns - 2) * 2
        if (!plain && all.size > beside) {
            val small = (0 until beside).map { Tile(all[it + 1], 2 + it % (columns - 2), it / (columns - 2)) }
            add(Block.Tiles(section, listOf(Tile(all[0], 0, 0, 2, 2)) + small, 2, true))
            at = beside + 1
            line = 1
        }
        while (at < all.size) {
            val left = all.size - at
            val first = at == 0
            val wide = !plain && (left == columns - 1 || (line % 4 == 1 && left > columns))
            if (wide) {
                val tiles = (0 until columns - 1).map { Tile(all[at + it], it, 0, if (it == columns - 2) 2 else 1) }
                add(Block.Tiles(section, tiles, 1, first))
                at += columns - 1
            } else {
                val count = minOf(columns, left)
                add(Block.Tiles(section, (0 until count).map { Tile(all[at + it], it, 0) }, 1, first))
                at += count
            }
            line++
        }
    }
}
