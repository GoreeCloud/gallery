package com.goreecloud.gallery

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun TagBrowser(tags: List<VirtualCollection>?, visible: List<MediaEntry>, ready: Boolean, onOpen: (String) -> Unit) {
    var rows by remember(tags, visible, ready) { mutableStateOf<List<Pair<VirtualCollection, Int>>?>(null) }
    LaunchedEffect(tags, visible, ready) {
        if (ready && tags != null) rows = withContext(Dispatchers.Default) { visibleTagCounts(tags, visible) }
    }
    when {
        tags == null -> GalleryEmpty("Tags unavailable", "Local records could not be validated. Existing records are preserved.", Modifier.fillMaxSize(), glyph = GalleryGlyph.Edit)
        !ready || rows == null -> Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) { CircularProgressIndicator() }
        rows.isNullOrEmpty() -> GalleryEmpty("No visible tags", "Add tags through a photo's media menu or multi-selection. Only accessible, non-hidden, non-archived items appear.", Modifier.fillMaxSize(), glyph = GalleryGlyph.Edit)
        else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp)) {
            items(rows.orEmpty(), key = { it.first.id }) { (tag, count) ->
                GallerySettingRow(GalleryGlyph.Edit, tag.title, galleryItemCount(count), onClick = { onOpen(tag.id) })
                HorizontalDivider()
            }
        }
    }
}
