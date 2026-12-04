package com.goreecloud.gallery

import android.content.ContentResolver
import androidx.core.net.toUri
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

const val DUPLICATE_SCAN_LIMIT = 500
const val DUPLICATE_BYTE_LIMIT = 1024L * 1024L * 1024L

data class DuplicateKey(val size: Long, val digest: String)
data class DuplicateResult(val groups: List<List<MediaEntry>>, val checked: Int, val unreadable: Int, val omitted: Int)

fun duplicateCandidates(items: List<MediaEntry>): List<MediaEntry> =
    items.distinctBy { it.uri }.filter { it.bytes > 0 }.groupBy { it.bytes }.values
        .filter { it.size > 1 }.flatten().sortedBy { it.uri }

fun duplicateGroups(entries: List<Pair<MediaEntry, DuplicateKey>>): List<List<MediaEntry>> =
    entries.distinctBy { it.first.uri }.groupBy { it.second }.values
        .filter { it.size > 1 }.map { group -> group.map { it.first }.sortedBy { it.uri } }
        .sortedBy { it.first().uri }

// Only scan explicitly requested, permission-visible media. No file writes or persisted hashes.
suspend fun scanDuplicates(resolver: ContentResolver, items: List<MediaEntry>): DuplicateResult {
    val candidates = duplicateCandidates(items)
    val verified = mutableListOf<Pair<MediaEntry, DuplicateKey>>()
    var used = 0L
    var unreadable = 0
    var omitted = 0
    for ((index, entry) in candidates.withIndex()) {
        currentCoroutineContext().ensureActive()
        if (index >= DUPLICATE_SCAN_LIMIT || entry.bytes > DUPLICATE_BYTE_LIMIT - used) {
            omitted++
            continue
        }
        used += entry.bytes
        try {
            val receipt = resolver.openInputStream(entry.uri.toUri())?.use { input ->
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(64 * 1024)
                var count = 0L
                while (count < entry.bytes) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer, 0, minOf(buffer.size.toLong(), entry.bytes-count).toInt())
                    if (n < 0) break
                    if (n == 0) error("Empty read")
                    digest.update(buffer,0,n)
                    count += n
                }
                if (count != entry.bytes || input.read() != -1) error("Source size changed")
                CopyReceipt(count, digest.digest().joinToString("") { "%02x".format(it) })
            }
                ?: error("Unreadable")
            // Metadata can differ from the accessible stream. Do not claim exact originals.
            if (receipt.count != entry.bytes) unreadable++
            else verified += entry to DuplicateKey(receipt.count, receipt.sha256)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { unreadable++ }
    }
    return DuplicateResult(duplicateGroups(verified), verified.size, unreadable, omitted)
}
