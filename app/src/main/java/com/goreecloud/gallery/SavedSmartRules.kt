package com.goreecloud.gallery

import java.time.ZoneId
import java.util.Base64
import java.util.Locale
import java.util.UUID

internal const val MAX_SAVED_RULES = 32
internal data class SavedSmartRule(val id: String, val title: String, val query: String)

internal fun validSavedQuery(query: String): Boolean =
    query.isNotBlank() && query.length <= MAX_SEARCH_LENGTH && query.none { it.isISOControl() } &&
        parseMediaSearch(query).let { it.error == null && it.terms.isNotEmpty() }

internal fun validSavedRules(rules: List<SavedSmartRule>): Boolean =
    rules.size <= MAX_SAVED_RULES && rules.map { it.id }.distinct().size == rules.size &&
        rules.map { it.title.lowercase(Locale.ROOT) }.distinct().size == rules.size &&
        rules.all { rule -> validCollectionTitle(rule.title) && validSavedQuery(rule.query) &&
            SmartRule.entries.none { it.title.equals(rule.title, true) } &&
            runCatching { UUID.fromString(rule.id).toString() == rule.id }.getOrDefault(false) }

internal fun updateSavedRule(rules: List<SavedSmartRule>, id: String?, title: String, query: String): List<SavedSmartRule>? {
    if (!validSavedRules(rules) || id != null && rules.none { it.id == id }) return null
    val rule = SavedSmartRule(id ?: UUID.randomUUID().toString(), title.trim(), query.trim())
    val next = rules.filterNot { it.id == rule.id } + rule
    return next.takeIf(::validSavedRules)?.sortedBy { it.title.lowercase(Locale.ROOT) }
}

private fun encodeField(value: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
private fun decodeField(value: String) = String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)

internal fun encodeSavedRules(rules: List<SavedSmartRule>): Set<String> {
    require(validSavedRules(rules))
    return rules.map { "v1|${it.id}|${encodeField(it.title)}|${encodeField(it.query)}" }.toSet()
}
internal fun decodeSavedRules(records: Set<String>): List<SavedSmartRule>? = runCatching {
    require(records.size <= MAX_SAVED_RULES)
    val rules = records.map { record ->
        require(record.length <= 2048)
        val parts = record.split('|')
        require(parts.size == 4 && parts[0] == "v1")
        SavedSmartRule(parts[1], decodeField(parts[2]), decodeField(parts[3]))
    }
    require(validSavedRules(rules))
    rules.sortedBy { it.title.lowercase(Locale.ROOT) }
}.getOrNull()

/** Always receive the currently authorized and visible snapshot; never store a result or a media reference. */
internal fun savedRuleMedia(rule: SavedSmartRule?, visible: List<MediaEntry>, tags: List<VirtualCollection>?, zone: ZoneId, annotations: Map<String, MediaAnnotation>? = null): List<MediaEntry> {
    if (rule == null || !validSavedQuery(rule.query)) return emptyList()
    return searchMedia(visible, parseMediaSearch(rule.query), tags, zone, annotations)
}
