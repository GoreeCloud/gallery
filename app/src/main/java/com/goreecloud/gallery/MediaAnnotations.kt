package com.goreecloud.gallery

import java.util.Base64

internal const val MAX_ANNOTATIONS = 2000
internal const val MAX_DESCRIPTION = 512
internal data class MediaAnnotation(val uri: String, val identity: String, val rating: Int, val description: String)

internal fun validDescription(value: String): Boolean =
    value.length <= MAX_DESCRIPTION && value == value.trim() && value.none { it.isISOControl() && it != '\n' }

internal fun validAnnotations(values: Map<String, MediaAnnotation>): Boolean =
    values.size <= MAX_ANNOTATIONS && values.all { (uri, value) ->
        uri == value.uri && uri.startsWith("content://media/") && uri.length <= 1024 &&
            value.identity.matches(Regex("[a-f0-9]{64}")) && value.rating in 0..5 &&
            validDescription(value.description) && (value.rating > 0 || value.description.isNotEmpty())
    }

internal fun annotationFor(entry: MediaEntry, values: Map<String, MediaAnnotation>?): MediaAnnotation? =
    values?.get(entry.uri)?.takeIf { it.identity == collectionIdentity(entry) }

internal fun changeAnnotation(values: Map<String, MediaAnnotation>, entry: MediaEntry, rating: Int, description: String): Map<String, MediaAnnotation>? {
    val text = description.trim()
    if (rating !in 0..5 || !validDescription(text) || !entry.uri.startsWith("content://media/") || entry.uri.length > 1024) return null
    val previous = values[entry.uri]
    // Never silently overwrite a retained annotation from a different observed identity.
    if (previous != null && annotationFor(entry, values) == null) return null
    val result = if (rating == 0 && text.isEmpty()) values - entry.uri
        else values + (entry.uri to MediaAnnotation(entry.uri, collectionIdentity(entry), rating, text))
    return result.takeIf(::validAnnotations)
}
private fun encode(value: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
private fun decode(value: String) = String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
internal fun encodeAnnotations(values: Map<String, MediaAnnotation>): Set<String> {
    require(validAnnotations(values))
    return values.values.map { listOf("v1", encode(it.uri), it.identity, it.rating.toString(), encode(it.description)).joinToString("|") }.toSet()
}
internal fun decodeAnnotations(records: Set<String>): Map<String, MediaAnnotation>? = runCatching {
    require(records.size <= MAX_ANNOTATIONS)
    val values = records.map { record ->
        require(record.length <= 8192)
        val parts = record.split('|')
        require(parts.size == 5 && parts[0] == "v1")
        MediaAnnotation(decode(parts[1]), parts[2], parts[3].toInt(), decode(parts[4]))
    }
    require(values.map { it.uri }.distinct().size == values.size)
    values.associateBy { it.uri }.also { require(validAnnotations(it)) }
}.getOrNull()
