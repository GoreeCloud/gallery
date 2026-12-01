package com.goreecloud.gallery

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

fun comparisonPair(group: List<MediaEntry>, candidate: Int): Pair<MediaEntry, MediaEntry>? {
    if (group.size < 2 || candidate !in 1 until group.size) return null
    return group.first() to group[candidate]
}

@Composable
internal fun DuplicateComparison(groups: List<List<MediaEntry>>, favorites: Set<String>) {
    var groupIndex by remember(groups) { mutableIntStateOf(0) }
    var candidate by remember(groups, groupIndex) { mutableIntStateOf(1) }
    val group = groups.getOrNull(groupIndex) ?: return
    val pair = comparisonPair(group, candidate) ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Group ${groupIndex + 1} of ${groups.size} • ${group.size} matching files",
            style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ComparisonItem(pair.first, favorites, Modifier.weight(1f), "Reference")
            ComparisonItem(pair.second, favorites, Modifier.weight(1f), "Match ${candidate + 1}")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(enabled = candidate > 1, onClick = { candidate-- }) { Text("Prev match") }
            TextButton(enabled = candidate < group.lastIndex, onClick = { candidate++ }) { Text("Next match") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(enabled = groupIndex > 0, onClick = { groupIndex-- }) { Text("Prev group") }
            TextButton(enabled = groupIndex < groups.lastIndex, onClick = { groupIndex++ }) { Text("Next group") }
        }
        Text("Comparison only. No keep/delete recommendation or automatic cleanup.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ComparisonItem(entry: MediaEntry, favorites: Set<String>, modifier: Modifier, label: String) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Thumbnail(entry, Modifier.fillMaxWidth().height(96.dp))
        Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(entry.album, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        Text("${entry.bytes} bytes", style = MaterialTheme.typography.bodySmall)
        if (entry.uri in favorites) Text("Favorite", style = MaterialTheme.typography.labelSmall)
    }
}
