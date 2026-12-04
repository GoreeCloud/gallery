package com.goreecloud.gallery

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

internal const val MAX_SEARCH_LENGTH = 256
internal const val MAX_SEARCH_TERMS = 16

internal data class MediaSearchTerm(val key: String?, val value: String)
internal data class MediaSearch(val terms: List<MediaSearchTerm>, val error: String? = null)

/** Quoted phrases, exact tag names, ISO dates, MIME extensions and minimum MiB. */
internal fun parseMediaSearch(query: String): MediaSearch {
    fun invalid(reason: String) = MediaSearch(emptyList(), reason)
    if (query.length > MAX_SEARCH_LENGTH) return invalid("Search is limited to 256 characters.")
    val terms = mutableListOf<MediaSearchTerm>()
    var offset = 0
    val token = StringBuilder()
    var quoted = false
    var colonPosition = -1
    fun finish(): Boolean {
        if (token.isEmpty()) return true
        val text = token.toString()
        token.clear()
        val colon = colonPosition
        colonPosition = -1
        val key = if (colon >= 0) text.substring(0, colon).lowercase(Locale.ROOT) else null
        val value = if (colon >= 0) text.substring(colon + 1) else text
        if (value.isBlank()) return false
        when (key) {
            null -> Unit
            "tag" -> if (!validCollectionTitle(value)) return false
            "rating" -> if (value.length != 1 || value[0] !in '0'..'5') return false
            "description" -> if (value.length > MAX_SEARCH_LENGTH) return false
            "type" -> if (value.lowercase(Locale.ROOT) !in setOf("photo","video","gif","png","jpeg","jpg","webp","mp4","heic","heif")) return false
            "after", "before" -> if (!value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) || runCatching { LocalDate.parse(value) }.isFailure) return false
            "minmb" -> if (value.toLongOrNull()?.let { it in 0..1000000 } != true) return false
            else -> return false
        }
        terms += MediaSearchTerm(key, value)
        return terms.size <= MAX_SEARCH_TERMS
    }
    while (offset < query.length) {
        val ch = query[offset++]
        when {
            ch == '\\' && offset < query.length && (query[offset] == '"' || query[offset] == '\\') -> token.append(query[offset++])
            ch == '"' -> quoted = !quoted
            ch == ':' && !quoted && colonPosition == -1 -> { colonPosition = token.length; token.append(ch) }
            ch.isWhitespace() && !quoted -> if (!finish()) return invalid("Check the search filters or number of terms.")
            ch.isISOControl() -> return invalid("Unsupported search character.")
            else -> token.append(ch)
        }
    }
    if (quoted) return invalid("Close the quoted phrase.")
    if (!finish()) return invalid("Check the search filters or number of terms.")
    return MediaSearch(terms)
}

/** The caller supplies only the current permission- and visibility-scoped snapshot. */
internal fun searchMedia(items: List<MediaEntry>, search: MediaSearch, tags: List<VirtualCollection>?, zone: ZoneId, annotations: Map<String, MediaAnnotation>? = null): List<MediaEntry> {
    if (search.error != null) return emptyList()
    if (search.terms.isEmpty()) return items
    // Never expose a tag from a stale/reused URI; only resolve tags explicitly requested.
    val requestedTags = search.terms.filter { it.key == "tag" }.map { it.value.lowercase(Locale.ROOT) }.toSet()
    val matchingTags = tags.orEmpty().filter { it.title.lowercase(Locale.ROOT) in requestedTags }
    val matches = matchingTags.associate { tag -> tag.title.lowercase(Locale.ROOT) to visibleCollection(tag, items).map { it.uri }.toSet() }
    return items.filter { entry ->
        search.terms.all { (key, value) ->
            when (key) {
                null -> entry.name.contains(value, true) || entry.album.contains(value, true)
                "tag" -> entry.uri in matches[value.lowercase(Locale.ROOT)].orEmpty()
                "rating" -> annotations != null && (annotationFor(entry, annotations)?.rating ?: 0) == value.toInt()
                "description" -> annotationFor(entry, annotations)?.description?.contains(value, true) == true
                "type" -> when (val type = value.lowercase(Locale.ROOT)) {
                    "photo" -> entry.mime.startsWith("image/")
                    "video" -> entry.video
                    "jpg", "jpeg" -> entry.mime.equals("image/jpeg", true)
                    else -> entry.mime.substringAfter('/').equals(type, true)
                }
                "after", "before" -> entry.taken > 0 && Instant.ofEpochMilli(entry.taken).atZone(zone).toLocalDate().let {
                    val day = LocalDate.parse(value)
                    if (key == "after") !it.isBefore(day) else it.isBefore(day)
                }
                "minmb" -> entry.bytes > 0 && entry.bytes >= value.toLong() * 1024L * 1024L
                else -> false
            }
        }
    }
}

/** Reuse the validated reference codec. Tags are a separate local namespace, never collections. */
internal fun changeTag(tags: List<VirtualCollection>, title: String, entries: List<MediaEntry>, add: Boolean): List<VirtualCollection>? {
    if (!validCollectionTitle(title) || entries.isEmpty() || entries.size > MAX_COLLECTION_MEMBERS) return null
    val existing = tags.firstOrNull { it.title.equals(title, true) }
    val updated = if (add) {
        val target = existing ?: newCollection(title, tags) ?: return null
        addCollectionMembers(target, entries) ?: return null
    } else {
        if (existing == null) return tags
        // Do not remove a stale association from a different metadata identity.
        val matching = visibleCollection(existing, entries).map { it.uri }.toSet()
        removeCollectionMembers(existing, matching)
    }
    val result = (tags.filterNot { it.id == updated.id } + updated).filter { it.members.isNotEmpty() }
    return result.takeIf { validCollections(it) }
}

/** Produce an exact tag query even for quotes, colons, spaces or backslashes in the label. */
internal fun tagSearchQuery(title: String): String = "tag:\"" + title.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

/** Only tags with at least one currently visible reference enter the browser. */
internal fun visibleTagCounts(tags: List<VirtualCollection>, visible: List<MediaEntry>): List<Pair<VirtualCollection, Int>> {
    val entries = visible.associateBy { it.uri }
    val fingerprints = mutableMapOf<String, String>()
    return tags.mapNotNull { tag ->
        val count = tag.members.count { (uri, expected) ->
            entries[uri]?.let { fingerprints.getOrPut(uri) { collectionIdentity(it) } == expected } == true
        }
        if (count > 0) tag to count else null
    }.sortedBy { it.first.title.lowercase(Locale.ROOT) }
}
