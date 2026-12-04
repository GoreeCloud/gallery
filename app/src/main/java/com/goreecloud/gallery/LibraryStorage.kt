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
internal fun summarizeLibraryStorage(items: List<MediaEntry>, checkpoint: () -> Unit = {}): LibraryStorage {
    val seen = HashSet<String>()
    val counts = IntArray(StorageKind.entries.size)
    val unknown = IntArray(StorageKind.entries.size)
    val bytes = Array(StorageKind.entries.size) { BigInteger.ZERO }
    val rank = compareByDescending<MediaEntry> { it.bytes }.thenBy { it.uri }
    val largestHeap = java.util.PriorityQueue(LARGE_REVIEW_LIMIT, rank.reversed())
    items.forEachIndexed { index, entry ->
        if (index % 256 == 0) checkpoint()
        if (!seen.add(entry.uri)) return@forEachIndexed
        val kind = when {
            entry.mime.startsWith("image/") -> StorageKind.Photos
            entry.video -> StorageKind.Videos
            else -> StorageKind.Other
        }.ordinal
        counts[kind]++
        if (entry.bytes <= 0) unknown[kind]++
        else {
            bytes[kind] += BigInteger.valueOf(entry.bytes)
            if (largestHeap.size < LARGE_REVIEW_LIMIT) largestHeap.add(entry)
            else if (rank.compare(entry, largestHeap.peek()) < 0) {
                largestHeap.poll()
                largestHeap.add(entry)
            }
        }
    }
    checkpoint()
    val buckets = StorageKind.entries.map { StorageBucket(it, counts[it.ordinal], bytes[it.ordinal], unknown[it.ordinal]) }
    val largest = largestHeap.sortedWith(rank)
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
