// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

/** Stands for the album of hearts, which has no folder. Every real folder ends with a slash, so the two never meet. */
const val FAVORITES = "favorites"

/** One album as the Albums page shows it. */
class AlbumEntry(val key: String, val route: String, val name: String, val cover: Media, val count: Int, val pinned: Boolean) {
    val folder: String? get() = if (key == FAVORITES) null else cover.folder
}

/** Pinned albums first, then new ones, then the order that the person made by dragging. Without that order, the newest album comes first. */
fun orderOf(keys: List<String>, pinned: Set<String>, order: List<String>): List<String> {
    val here = keys.toSet()
    val pins = pinned.filter { it in here }
    val rest = keys.filter { it !in pinned }
    val place = HashMap<String, Int>()
    order.forEachIndexed { i, key -> place.putIfAbsent(key, i) }
    val (known, fresh) = rest.partition { it in place }
    return pins + fresh + known.sortedBy { place[it] }
}

/** Moves one album to another place. A pinned album stays among the pinned ones, and the others stay below them. */
fun <T> moved(list: List<T>, from: Int, to: Int, pinned: Int): List<T> {
    if (from !in list.indices || list.size < 2) return list
    val target = if (from < pinned) to.coerceIn(0, pinned - 1) else to.coerceIn(pinned, list.lastIndex)
    return list.toMutableList().apply { add(target, removeAt(from)) }
}

/** What stays after a drag. Albums that are not here right now, for example on an SD card, keep their turn at the end. */
fun afterDrag(choices: Choices, shown: List<String>): Choices {
    val pins = shown.filter { it in choices.pinned }
    val rest = shown.filter { it !in choices.pinned }
    return choices.copy(
        pinned = LinkedHashSet(pins + choices.pinned.filter { it !in pins }),
        albumOrder = rest + choices.albumOrder.filter { it !in shown },
    )
}

/** Android only lets photos and videos live in these places. */
fun canHold(folder: String): Boolean = folder.startsWith("DCIM/") || folder.startsWith("Pictures/")

/** Why an album has to keep its name. Null when it can get a new one. */
fun nameLock(folder: String): String? = when {
    folder.equals("DCIM/Camera/", true) -> "The camera app needs it"
    folder.trimEnd('/').substringAfterLast('/').equals("Screenshots", true) -> "Android needs it"
    !canHold(folder) || folder.count { it == '/' } < 2 -> "Android doesn’t allow it here"
    else -> null
}

/** The folder of an album with another name, next to the old one. */
fun folderFor(folder: String, name: String): String = folder.trimEnd('/').substringBeforeLast('/') + "/" + name + "/"

/** Everything the person chose for an album goes along to its new folder. [marks] holds the old and new marks of its photos. */
fun carried(choices: Choices, old: String, new: String, marks: Map<String, String>): Choices {
    fun Set<String>.swap() = mapTo(LinkedHashSet()) { if (it == old) new else it }
    return choices.copy(
        hiddenAlbums = choices.hiddenAlbums.swap(), archived = choices.archived.swap(), pinned = choices.pinned.swap(),
        albumOrder = choices.albumOrder.map { if (it == old) new else it },
        covers = choices.covers.entries.associate { (key, mark) -> (if (key == old) new else key) to (marks[mark] ?: mark) },
        favorites = renamed(choices.favorites, marks),
    )
}

/** Uses the photo that the person chose for an album, as long as it is still there. */
fun withCover(album: Album, chosen: String?, items: List<Media>): Album =
    if (chosen == null) album else items.firstOrNull { it.mark == chosen }?.let { album.copy(cover = it) } ?: album
