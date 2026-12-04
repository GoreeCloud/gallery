package com.goreecloud.gallery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.math.BigInteger

@Composable
internal fun LibraryStorageScreen(entries: List<MediaEntry>, ready: Boolean, fullAccess: Boolean,
    onOpen: (MediaEntry) -> Unit) {
    if (!ready) {
        GalleryEmpty("Library unavailable", "Refresh after media access has been checked.", Modifier.fillMaxSize())
        return
    }
    var computed by remember(entries) { mutableStateOf<LibraryStorage?>(null) }
    LaunchedEffect(entries) {
        computed = withContext(Dispatchers.Default) {
            val scope = this
            summarizeLibraryStorage(entries) { scope.ensureActive() }
        }
    }
    val summary = computed
    if (summary == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Calculating library sizes…", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        item {
            Text("Known media size", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatLogicalBytes(summary.knownBytes), style = MaterialTheme.typography.displaySmall)
            Text("${summary.count} accessible items · ${summary.unknownSizes} unknown sizes", style = MaterialTheme.typography.bodyMedium)
            Text(if (fullAccess) "Visible library only; hidden and trashed media excluded. Not total device storage."
                else "Selected or limited media only; hidden and trashed media excluded. Not total device storage.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
            HorizontalDivider()
        }
        items(summary.buckets, key = { it.kind.name }) { bucket ->
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(bucket.kind.label, style = MaterialTheme.typography.bodyLarge)
                    Text("${bucket.count} items" + if (bucket.unknownSizes > 0) " · ${bucket.unknownSizes} unknown" else "",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(formatLogicalBytes(bucket.knownBytes), style = MaterialTheme.typography.titleMedium)
            }
            HorizontalDivider()
        }
        item {
            Text("Largest files", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
            Text("Up to $LARGE_REVIEW_LIMIT items with known sizes. Open an item to review it; nothing is removed automatically.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp))
            if (summary.largest.isEmpty()) Text("No known file sizes available.")
        }
        items(summary.largest, key = { it.uri }) { entry ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Open media") { onOpen(entry) }
                .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(entry.album, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(formatLogicalBytes(BigInteger.valueOf(entry.bytes)), style = MaterialTheme.typography.labelLarge)
                GalleryIcon(GalleryGlyph.Chevron)
            }
            HorizontalDivider()
        }
    }
}
