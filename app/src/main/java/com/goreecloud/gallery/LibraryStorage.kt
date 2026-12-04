package com.goreecloud.gallery

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

internal enum class StorageKind(val label: String) {
    Photos("Photos"), Videos("Videos"), Other("Other")
}
internal data class StorageBucket(val kind: StorageKind, val count: Int, val knownBytes: BigInteger, val unknownSizes: Int)
internal data class LibraryStorage(val buckets: List<StorageBucket>, val largest: List<MediaEntry>) {
    val count get() = buckets.sumOf { it.count }
    val knownBytes get() = buckets.fold(BigInteger.ZERO) { sum, bucket -> sum + bucket.knownBytes }
    val unknownSizes get() = buckets.sumOf { it.unknownSizes }
}
internal const val LARGE_REVIEW_LIMIT = 20

/** Input is the authorized, non-hidden, non-trash snapshot. No file reads. */
internal fun summarizeLibraryStorage(items: List<MediaEntry>): LibraryStorage {
    val unique = items.distinctBy { it.uri }
    val grouped = unique.groupBy {
        when {
            it.mime.startsWith("image/") -> StorageKind.Photos
            it.video -> StorageKind.Videos
            else -> StorageKind.Other
        }
    }
    val buckets = StorageKind.entries.map { kind ->
        val entries = grouped[kind].orEmpty()
        StorageBucket(kind, entries.size,
            entries.fold(BigInteger.ZERO) { sum, entry ->
                if (entry.bytes > 0) sum + BigInteger.valueOf(entry.bytes) else sum
            },
            entries.count { it.bytes <= 0 })
    }
    val largest = unique.asSequence().filter { it.bytes > 0 }
        .sortedWith(compareByDescending<MediaEntry> { it.bytes }.thenBy { it.uri })
        .take(LARGE_REVIEW_LIMIT).toList()
    return LibraryStorage(buckets, largest)
}
internal fun formatLogicalBytes(bytes: BigInteger, locale: Locale = Locale.getDefault()): String {
    val units = listOf("B", "KiB", "MiB", "GiB", "TiB", "PiB", "EiB")
    val radix = BigInteger.valueOf(1024)
    var divisor = BigInteger.ONE
    var index = 0
    while (index < units.lastIndex && bytes >= divisor * radix) {
        divisor *= radix
        index++
    }
    val value = BigDecimal(bytes).divide(BigDecimal(divisor), if (index == 0) 0 else 1, RoundingMode.HALF_UP)
    val formatted = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(value)
    return "$formatted ${units[index]}"
}
