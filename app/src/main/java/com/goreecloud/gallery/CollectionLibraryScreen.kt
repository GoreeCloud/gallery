package com.goreecloud.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun CollectionLibraryScreen(collections: List<VirtualCollection>?, visible: List<MediaEntry>, cornerRadiusDp: Int,
    onCreate: () -> Unit, onOpen: (String) -> Unit, onRename: (VirtualCollection) -> Unit, onDelete: (VirtualCollection) -> Unit) {
    if (collections == null) {
        GalleryEmpty("Collections unavailable", "The stored collection records could not be validated. Existing records are preserved.", Modifier.fillMaxSize())
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Organize without copying files", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(enabled = collections.size < MAX_COLLECTIONS, onClick = onCreate) { Text("New collection") }
        }
        HorizontalDivider()
        if (collections.isEmpty()) GalleryEmpty("No collections yet", "Create a collection, then add photos and videos from selection or the media menu.", Modifier.weight(1f), GalleryGlyph.Collection)
        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp)) {
            items(collections, key = { it.id }) { value ->
                val entries = remember(value, visible) { visibleCollection(value, visible) }
                val cover = collectionCover(value, entries)
                var menu by remember(value.id) { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).clickable { onOpen(value.id) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(cornerRadiusDp.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        if (cover == null) GalleryIcon(GalleryGlyph.Collection) else Thumbnail(cover, Modifier.fillMaxSize())
                    }
                    Column(Modifier.weight(1f)) {
                        Text(value.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${entries.size} visible · ${value.members.size} references", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box {
                        GalleryIconButton(GalleryGlyph.More, "Collection actions for " + value.title, onClick = { menu = true })
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename(value) })
                            DropdownMenuItem(text = { Text("Delete collection") }, onClick = { menu = false; onDelete(value) })
                        }
                    }
                }
                HorizontalDivider()
            }
        }
    }
}
