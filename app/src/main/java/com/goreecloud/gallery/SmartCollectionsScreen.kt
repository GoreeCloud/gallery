package com.goreecloud.gallery

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SmartCollectionsScreen(visible: List<MediaEntry>, ready: Boolean, today: LocalDate,
    saved: List<SavedSmartRule>?, onOpen: (SmartRule) -> Unit, onOpenSaved: (String) -> Unit,
    onSaveRules: (List<SavedSmartRule>) -> Unit) {
    var editing by remember(ready) { mutableStateOf(false) }
    var editId by remember(ready) { mutableStateOf<String?>(null) }
    var title by remember(ready) { mutableStateOf("") }
    var query by remember(ready) { mutableStateOf("") }
    var deleting by remember(ready) { mutableStateOf<SavedSmartRule?>(null) }
    if (ready && editing && saved != null) {
        val proposed = remember(saved, editId, title, query) { updateSavedRule(saved, editId, title, query) }
        AlertDialog(onDismissRequest = { editing = false },
            title = { Text(if (editId == null) "New smart collection" else "Edit smart collection") },
            text = { Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it.take(64) }, singleLine = true, label = { Text("Name") })
                OutlinedTextField(query, { query = it.take(MAX_SEARCH_LENGTH) }, label = { Text("Search rule") }, minLines = 2, maxLines = 4)
                Text("Combine filters, for example: type:video minmb:100, tag:Family, or after:2026-01-01. All terms must match.", style = MaterialTheme.typography.bodySmall)
                if (query.isNotBlank() && !validSavedQuery(query)) Text("Enter a valid non-empty search rule.", color = MaterialTheme.colorScheme.error)
                if (title.isNotBlank() && validSavedQuery(query) && proposed == null) Text("Use a unique name that is not a built-in collection name.", color = MaterialTheme.colorScheme.error)
                Text("Saved locally. No media is copied or moved.", style = MaterialTheme.typography.bodySmall)
            } }, confirmButton = { TextButton(enabled = proposed != null, onClick = {
                proposed?.let(onSaveRules); editing = false
            }) { Text("Save rule") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } })
    }
    deleting?.let { rule ->
        if (ready && saved != null) AlertDialog(onDismissRequest = { deleting = null },
            title = { Text("Delete smart collection?") },
            text = { Text("Only the saved rule is removed. All original media stays unchanged.") },
            confirmButton = { TextButton(onClick = { onSaveRules(saved.filterNot { it.id == rule.id }); deleting = null }) { Text("Delete rule") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } })
    }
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
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Your smart collections", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(enabled = ready && saved != null && saved.size < MAX_SAVED_RULES, onClick = {
                    editId = null; title = ""; query = ""; editing = true
                }) { Text("New rule") }
            }
            if (saved == null) Text("Saved rules unavailable. Existing records are preserved.", style = MaterialTheme.typography.bodySmall)
            else if (saved.isEmpty()) Text("Save a search rule to automatically organize matching media.", style = MaterialTheme.typography.bodySmall)
        }
        items(saved.orEmpty(), key = { it.id }) { rule ->
            var menu by remember(rule.id, ready) { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    GallerySettingRow(GalleryGlyph.Filters, rule.title, "Saved search", enabled = ready, onClick = { onOpenSaved(rule.id) })
                }
                Box {
                    GalleryIconButton(GalleryGlyph.More, "Rule actions for " + rule.title, enabled = ready, onClick = { menu = true })
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit rule") }, onClick = {
                            menu = false; editId = rule.id; title = rule.title; query = rule.query; editing = true
                        })
                        DropdownMenuItem(text = { Text("Delete rule") }, onClick = { menu = false; deleting = rule })
                    }
                }
            }
            HorizontalDivider()
        }
        item { Text("Built-in collections", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)) }
        items(SmartRule.entries, key = { it.name }) { rule ->
            GallerySettingRow(rule.glyph, rule.title, (counts?.get(rule)?.let { galleryItemCount(it) + " · " } ?: "") + rule.explanation,
                enabled = ready, onClick = { onOpen(rule) })
            HorizontalDivider()
        }
    }
}
