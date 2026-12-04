package com.goreecloud.gallery

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SmartCollectionsScreen(visible: List<MediaEntry>, ready: Boolean, today: LocalDate, onOpen: (SmartRule) -> Unit) {
    var counts by remember(visible, ready, today) { mutableStateOf<Map<SmartRule,Int>?>(null) }
    LaunchedEffect(visible, ready, today) {
        if (ready) counts = withContext(Dispatchers.Default) { smartCollectionCounts(visible, today, ZoneId.systemDefault()) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
        item {
            Text("Automatic collections", style = MaterialTheme.typography.titleLarge)
            Text("Only currently accessible, visible media. These rules do not move or copy files.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp))
            HorizontalDivider()
        }
        items(SmartRule.entries, key = { it.name }) { rule ->
            GallerySettingRow(rule.glyph, rule.title, (counts?.get(rule)?.let { galleryItemCount(it) + " · " } ?: "") + rule.explanation,
                enabled = ready, onClick = { onOpen(rule) })
            HorizontalDivider()
        }
    }
}
