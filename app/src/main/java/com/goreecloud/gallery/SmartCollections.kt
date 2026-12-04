package com.goreecloud.gallery

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

internal const val LARGE_VIDEO_BYTES = 100L * 1024 * 1024
internal enum class SmartRule(val title: String, val explanation: String, val glyph: GalleryGlyph) {
    Recent("Recent", "Last 7 calendar days, based on recorded media date", GalleryGlyph.Photos),
    Screenshots("Screenshots", "Likely screenshots, identified by filename or album", GalleryGlyph.Grid),
    Videos("Videos", "All accessible videos", GalleryGlyph.Play),
    LargeVideos("Large videos", "Videos of 100 MiB or more", GalleryGlyph.Storage),
    Animated("GIF images", "Media with image/gif format", GalleryGlyph.Photos),
    UnknownDate("Unknown date", "Media without a usable recorded date", GalleryGlyph.Info)
}
internal fun matchesSmartRule(entry: MediaEntry, rule: SmartRule, today: LocalDate, zone: ZoneId): Boolean = when (rule) {
    SmartRule.Recent -> entry.taken > 0 && Instant.ofEpochMilli(entry.taken).atZone(zone).toLocalDate().let {
        !it.isBefore(today.minusDays(6)) && !it.isAfter(today)
    }
    SmartRule.Screenshots -> entry.mime.startsWith("image/") &&
        (entry.album.lowercase(Locale.ROOT) in setOf("screenshot", "screenshots", "screen shots", "screen captures") ||
            entry.name.lowercase(Locale.ROOT).let { it.startsWith("screenshot") || it.startsWith("screen_shot") || it.startsWith("screen-shot") })
    SmartRule.Videos -> entry.video
    SmartRule.LargeVideos -> entry.video && entry.bytes >= LARGE_VIDEO_BYTES
    SmartRule.Animated -> entry.mime.equals("image/gif", true)
    SmartRule.UnknownDate -> entry.taken <= 0
}
internal fun smartCollectionCounts(visible: List<MediaEntry>, today: LocalDate, zone: ZoneId): Map<SmartRule, Int> =
    SmartRule.entries.associateWith { rule -> visible.count { matchesSmartRule(it, rule, today, zone) } }
