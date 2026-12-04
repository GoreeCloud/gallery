package com.goreecloud.gallery

import java.util.Base64
import java.util.Locale
import java.security.MessageDigest
import java.util.UUID

internal const val MAX_COLLECTIONS = 64
internal const val MAX_COLLECTION_MEMBERS = 500
internal const val MAX_COLLECTION_REFERENCES = 4000
internal data class VirtualCollection(val id: String, val title: String,
    val members: Map<String, String> = emptyMap(), val cover: String? = null)
internal fun validCollectionTitle(title: String): Boolean =
    title == title.trim() && title.length in 1..64 && title.none { it.isISOControl() }
internal fun titleAvailable(title: String, collections: List<VirtualCollection>, except: String? = null): Boolean =
    validCollectionTitle(title) && collections.none { it.id != except && it.title.equals(title, ignoreCase = true) }
internal fun collectionIdentity(entry: MediaEntry): String {
    val digest = MessageDigest.getInstance("SHA-256")
    listOf(entry.uri, entry.name, entry.mime, entry.taken.toString(), entry.bytes.toString(),
        entry.width.toString(), entry.height.toString(), entry.albumKey).forEach {
        val bytes = it.toByteArray(Charsets.UTF_8)
        digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.size).array())
        digest.update(bytes)
    }
    return digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }
}
internal fun visibleCollection(collection: VirtualCollection, visible: List<MediaEntry>): List<MediaEntry> =
    visible.filter { item -> collection.members[item.uri]?.let { it == collectionIdentity(item) } == true }
internal fun collectionCover(collection: VirtualCollection, entries: List<MediaEntry>): MediaEntry? =
    entries.firstOrNull { it.uri == collection.cover } ?: entries.firstOrNull()
internal fun addCollectionMembers(collection: VirtualCollection, entries: List<MediaEntry>): VirtualCollection? {
    if (entries.isEmpty() || entries.size > MAX_COLLECTION_MEMBERS || entries.any { it.uri.length > 1024 }) return null
    val members = collection.members + entries.associate { it.uri to collectionIdentity(it) }
    if (members.size > MAX_COLLECTION_MEMBERS) return null
    return collection.copy(members = members)
}
internal fun removeCollectionMembers(collection: VirtualCollection, uris: Set<String>): VirtualCollection =
    collection.copy(members = collection.members - uris, cover = collection.cover?.takeUnless { it in uris })

internal fun newCollection(title: String, collections: List<VirtualCollection>): VirtualCollection? =
    if (collections.size < MAX_COLLECTIONS && titleAvailable(title, collections)) VirtualCollection(UUID.randomUUID().toString(), title) else null

// Versioned, bounded local preference encoding. Invalid records fail closed; do not overwrite them.
private fun encodeField(value: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
private fun decodeField(value: String) = String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
internal fun validCollections(values: List<VirtualCollection>): Boolean =
    values.size <= MAX_COLLECTIONS && values.sumOf { it.members.size } <= MAX_COLLECTION_REFERENCES &&
        values.map { it.id }.distinct().size == values.size &&
        values.all { value ->
            runCatching { UUID.fromString(value.id).toString() == value.id }.getOrDefault(false) &&
            titleAvailable(value.title, values, value.id) && value.members.size <= MAX_COLLECTION_MEMBERS &&
            value.members.all { (uri, hash) -> uri.startsWith("content://media/") && uri.length <= 1024 && hash.matches(Regex("[a-f0-9]{64}")) } &&
            (value.cover == null || value.cover in value.members)
        }
internal fun encodeCollections(values: List<VirtualCollection>): Set<String> {
    require(validCollections(values))
    return values.map { value ->
        listOf("v1", value.id, encodeField(value.title), value.cover?.let(::encodeField).orEmpty(),
            value.members.toSortedMap().entries.joinToString(",") { (uri, hash) -> encodeField(uri) + ":" + hash }).joinToString("|")
    }.toSet()
}
internal fun decodeCollections(records: Set<String>): List<VirtualCollection>? = runCatching {
    require(records.size <= MAX_COLLECTIONS)
    val values = records.map { record ->
        require(record.length <= 800000)
        val parts = record.split('|')
        require(parts.size == 5 && parts[0] == "v1")
        val pairs = if (parts[4].isEmpty()) emptyList() else parts[4].split(',').map {
            val pair = it.split(':')
            require(pair.size == 2)
            decodeField(pair[0]) to pair[1]
        }
        require(pairs.size <= MAX_COLLECTION_MEMBERS && pairs.map { it.first }.distinct().size == pairs.size)
        VirtualCollection(parts[1], decodeField(parts[2]), pairs.toMap(), parts[3].takeIf { it.isNotEmpty() }?.let(::decodeField))
    }
    require(validCollections(values))
    values.sortedBy { it.title.lowercase(Locale.ROOT) }
}.getOrNull()
