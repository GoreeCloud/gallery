package com.goreecloud.gallery

internal enum class PhotoCorners(val label: String, val radiusDp: Int) {
    Square("Square", 0), Rounded("Rounded (default)", 8), Soft("Extra rounded", 14)
}
internal fun photoCornersFromPreference(value: String?): PhotoCorners =
    PhotoCorners.entries.firstOrNull { it.name == value } ?: PhotoCorners.Rounded

internal const val ALBUM_TRASH_LIMIT = 2000
internal data class AlbumTrashPlan(val key: String, val title: String, val entries: List<MediaEntry>)

// Always plan from the complete authorized, unfiltered library, never the visible search/filter results.
internal fun planAlbumTrash(items: List<MediaEntry>, key: String): AlbumTrashPlan? {
    val entries = items.filter { it.albumKey == key }.sortedBy { it.uri }
    if (entries.isEmpty() || entries.size > ALBUM_TRASH_LIMIT ||
        entries.map { it.uri }.distinct().size != entries.size) return null
    return AlbumTrashPlan(key, entries.first().album, entries)
}
internal fun albumTrashStillMatches(plan: AlbumTrashPlan, fresh: List<MediaEntry>): Boolean =
    planAlbumTrash(fresh, plan.key) == plan
