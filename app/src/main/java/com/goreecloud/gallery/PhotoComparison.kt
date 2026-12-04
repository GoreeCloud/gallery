package com.goreecloud.gallery

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale

/** Only two currently visible, authorized still images; no broadening of the caller's scope. */
internal fun comparisonPair(visible: List<MediaEntry>, selected: Set<String>, excluded: Set<String>): List<MediaEntry>? {
    if (selected.size != 2 || selected.any { it in excluded }) return null
    val pair = visible.filter { it.uri in selected }
    return pair.takeIf { it.size == 2 && it.map { entry -> entry.uri }.toSet() == selected &&
        it.all { entry -> !entry.video && entry.mime.startsWith("image/") } }
}
internal fun comparisonFacts(entry: MediaEntry): String {
    val dimensions = if (entry.width > 0 && entry.height > 0) "${entry.width} × ${entry.height}" else "Dimensions unknown"
    val size = if (entry.bytes > 0) String.format(Locale.ROOT, "%.2f MiB", entry.bytes / (1024.0 * 1024)) else "Size unknown"
    return "$dimensions · $size"
}
@Composable
internal fun PhotoComparison(pair: List<MediaEntry>, onClose: () -> Unit) {
    var swapped by remember(pair) { mutableStateOf(false) }
    var sideBySide by remember(pair) { mutableStateOf(false) }
    val ordered = if (swapped) pair.reversed() else pair
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GalleryIconButton(GalleryGlyph.Close, "Close comparison", onClick = onClose)
                    Text("Compare photos", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { sideBySide = !sideBySide }) { Text(if (sideBySide) "Stacked" else "Side by side") }
                    TextButton(onClick = { swapped = !swapped }) { Text("Swap photos") }
                }
                HorizontalDivider()
                if (sideBySide) Row(Modifier.weight(1f).fillMaxWidth()) {
                    ordered.forEachIndexed { index, entry ->
                        key(entry.uri) { ComparisonPane(entry, index, Modifier.weight(1f).fillMaxHeight()) }
                    }
                } else Column(Modifier.weight(1f).fillMaxWidth()) {
                    ordered.forEachIndexed { index, entry ->
                        key(entry.uri) { ComparisonPane(entry, index, Modifier.weight(1f).fillMaxWidth()) }
                    }
                }
                Text("Read-only previews · Originals unchanged", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            }
        }
    }
}
@Composable
private fun ComparisonPane(entry: MediaEntry, index: Int, modifier: Modifier) {
    Column(modifier.padding(4.dp)) {
        Text(if (index == 0) "Photo A" else "Photo B", style = MaterialTheme.typography.labelLarge)
        Text(entry.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(comparisonFacts(entry), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Viewer(entry, true, Modifier.weight(1f), previous = null, next = null, maxEdge = 1536)
    }
}
