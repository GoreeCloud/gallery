package com.goreecloud.gallery

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun AnnotationDialog(entry: MediaEntry, existing: MediaAnnotation?, onDismiss: () -> Unit, onSave: (Int,String) -> Boolean) {
    var rating by remember(entry) { mutableIntStateOf(existing?.rating ?: 0) }
    var description by remember(entry) { mutableStateOf(existing?.description.orEmpty()) }
    var failed by remember(entry) { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Rating and description") },
        text = { Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Stored only in Gallery. Original file metadata is unchanged.", style = MaterialTheme.typography.bodySmall)
            Column(Modifier.selectableGroup()) {
                (0..5).forEach { value ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = rating == value, role = Role.RadioButton, onClick = { rating = value }),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RadioButton(selected = rating == value, onClick = null)
                        Text(if (value == 0) "Unrated" else if (value == 1) "1 star" else "$value stars")
                    }
                }
            }
            OutlinedTextField(description, { description = it.take(MAX_DESCRIPTION) }, label = { Text("Description") }, minLines = 2, maxLines = 4,
                supportingText = { Text("${description.length}/$MAX_DESCRIPTION") })
            if (failed) Text("Could not save. Records may be unavailable, stale or at the local limit.", color = MaterialTheme.colorScheme.error)
        } },
        confirmButton = { TextButton(enabled = validDescription(description.trim()), onClick = {
            if (onSave(rating,description)) onDismiss() else failed = true
        }) { Text("Save annotation") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
