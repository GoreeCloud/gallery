package com.goreecloud.gallery

internal enum class PhotoCorners(val label: String, val radiusDp: Int) {
    Square("Square", 0), Rounded("Rounded", 8), Soft("Extra rounded (default)", 14)
}
internal fun photoCornersFromPreference(value: String?): PhotoCorners =
    PhotoCorners.entries.firstOrNull { it.name == value } ?: PhotoCorners.Soft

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

internal enum class PhotoSpacing(val label: String, val gapDp: Int) {
    Compact("Compact", 4), Comfortable("Comfortable (default)", 7), Spacious("Spacious", 10)
}
internal fun photoSpacingFromPreference(value: String?): PhotoSpacing =
    PhotoSpacing.entries.firstOrNull { it.name == value } ?: PhotoSpacing.Comfortable

internal enum class TimelineOrder(val label: String) { Newest("Newest first"), Oldest("Oldest first") }
internal fun timelineOrderFromPreference(value: String?): TimelineOrder =
    TimelineOrder.entries.firstOrNull { it.name == value } ?: TimelineOrder.Newest

internal fun orderedMediaDays(days: List<MediaDay>, order: TimelineOrder): List<MediaDay> =
    if (order == TimelineOrder.Newest) days else
        days.filter { it.day != null }.asReversed().map { it.copy(entries = it.entries.asReversed()) } +
            days.filter { it.day == null }.map { it.copy(entries = it.entries.asReversed()) }

// Local visibility only. A retained URI mark deliberately stays hidden until explicitly removed,
// even across a temporary permission loss or trash/restore. It is not an encrypted vault or
// permanent media identity; a provider may reuse IDs.
internal fun scopedGalleryMedia(items: List<MediaEntry>, hidden: Set<String>, hiddenOnly: Boolean): List<MediaEntry> =
    items.filter { (it.uri in hidden) == hiddenOnly }
internal fun albumContainsHidden(plan: AlbumTrashPlan, hidden: Set<String>): Boolean =
    plan.entries.any { it.uri in hidden }

/** Refuse an incomplete or ambiguous selection, rather than silently acting on a subset. */
internal fun exactMediaSelection(items: List<MediaEntry>, uris: Set<String>, limit: Int = ALBUM_TRASH_LIMIT): List<MediaEntry>? {
    if (uris.isEmpty() || uris.size > limit) return null
    val selected = items.filter { it.uri in uris }
    if (selected.size != uris.size || selected.map { it.uri }.toSet() != uris) return null
    return selected
}
internal fun updatedMediaMarks(existing: Set<String>, targets: Set<String>, marked: Boolean): Set<String> =
    if (marked) existing + targets else existing - targets

internal enum class LibraryScope { Visible, Hidden, Archive }
internal fun scopedCollection(items: List<MediaEntry>, hidden: Set<String>, archived: Set<String>, scope: LibraryScope): List<MediaEntry> =
    items.filter { entry -> when (scope) {
        LibraryScope.Hidden -> entry.uri in hidden
        LibraryScope.Archive -> entry.uri in archived && entry.uri !in hidden
        LibraryScope.Visible -> entry.uri !in hidden && entry.uri !in archived
    } }
internal fun libraryScope(tab: String): LibraryScope = when (tab) {
    "Hidden media" -> LibraryScope.Hidden
    "Archive" -> LibraryScope.Archive
    else -> LibraryScope.Visible
}
internal fun toggleSelection(existing: Set<String>, uri: String, limit: Int = ALBUM_TRASH_LIMIT): Set<String> =
    when { uri in existing -> existing - uri; existing.size >= limit -> existing; else -> existing + uri }

internal fun swipeDirection(dx: Float, dy: Float, threshold: Float, startedZoomed: Boolean, multiplePointers: Boolean): Int =
    if (startedZoomed || multiplePointers || !dx.isFinite() || !dy.isFinite() || threshold <= 0 ||
        kotlin.math.abs(dx) < threshold || kotlin.math.abs(dx) < 1.4f * kotlin.math.abs(dy)) 0
    else if (dx < 0) 1 else -1
