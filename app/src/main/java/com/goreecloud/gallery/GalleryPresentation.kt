package com.goreecloud.gallery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal enum class GalleryGlyph { Photos, Favorite, More, Back, Next, Search, Close, Grid, Share, Edit, Shield, Settings, Play, Duplicates, ClearFavorite, Adjust, Crop, Filters, Chevron, Trash, Hide, Show, Info, Select, Copy, Spacing, Sort, Storage, Archive, Collection }

internal fun galleryDayLabel(day: LocalDate?, today: LocalDate = LocalDate.now()): String = when (day) {
    null -> "Unknown date"
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}

/** Canonical GC UI action glyphs; remaining media-only symbols are local and not navigation. */
@Composable
internal fun GalleryIcon(glyph: GalleryGlyph, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    val resource = when (glyph) {
        GalleryGlyph.Favorite -> R.drawable.gallery_nav_favorites
        GalleryGlyph.Duplicates -> R.drawable.gallery_glyph_duplicates
        GalleryGlyph.ClearFavorite -> R.drawable.gallery_glyph_clear_favorite
        GalleryGlyph.Adjust -> R.drawable.gallery_glyph_adjust
        GalleryGlyph.Crop -> R.drawable.gallery_glyph_crop
        GalleryGlyph.Filters -> R.drawable.gallery_glyph_filters
        GalleryGlyph.Chevron -> R.drawable.gc_glyph_chevron_right
        GalleryGlyph.More -> R.drawable.gc_glyph_more
        GalleryGlyph.Back -> R.drawable.gc_glyph_arrow_left
        GalleryGlyph.Next -> R.drawable.gc_glyph_arrow_right
        GalleryGlyph.Search -> R.drawable.gc_glyph_search
        GalleryGlyph.Close -> R.drawable.gc_glyph_close
        GalleryGlyph.Grid -> R.drawable.gc_glyph_grid
        GalleryGlyph.Share -> R.drawable.gc_glyph_share
        GalleryGlyph.Edit -> R.drawable.gc_glyph_edit
        GalleryGlyph.Shield -> R.drawable.gc_glyph_shield
        GalleryGlyph.Settings -> R.drawable.gc_glyph_settings
        GalleryGlyph.Trash -> R.drawable.gallery_glyph_trash
        GalleryGlyph.Hide -> R.drawable.gc_glyph_eye_off
        GalleryGlyph.Show -> R.drawable.gc_glyph_eye
        GalleryGlyph.Info -> R.drawable.gc_glyph_info
        GalleryGlyph.Select -> R.drawable.gc_glyph_check
        GalleryGlyph.Copy -> R.drawable.gallery_glyph_duplicates
        GalleryGlyph.Spacing -> R.drawable.gallery_glyph_spacing
        GalleryGlyph.Sort -> R.drawable.gallery_glyph_sort
        GalleryGlyph.Storage -> R.drawable.gallery_glyph_storage
        GalleryGlyph.Archive -> R.drawable.gallery_glyph_archive
        GalleryGlyph.Collection -> R.drawable.gallery_glyph_collection
        else -> null
    }
    if (resource != null) {
        Icon(painterResource(resource), contentDescription = null, modifier = modifier.size(24.dp), tint = tint)
        return
    }
    Canvas(modifier.size(24.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val stroke = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x: Float, y: Float, xx: Float, yy: Float) = drawLine(tint, Offset(x,y), Offset(xx,yy), 1.7f, StrokeCap.Round)
            fun path(vararg p: Float) {
                val q = Path().apply { moveTo(p[0],p[1]); for (i in 2 until p.size step 2) lineTo(p[i],p[i+1]) }
                drawPath(q, tint, style = stroke)
            }
            fun rect(x: Float,y: Float,w: Float,h: Float,r: Float = 2f) =
                drawRoundRect(tint, Offset(x,y), Size(w,h), CornerRadius(r,r), style = stroke)
            fun circle(x: Float,y: Float,r: Float) = drawCircle(tint,r,Offset(x,y),style = stroke)
            when (glyph) {
                GalleryGlyph.Photos -> { rect(3f,4f,18f,16f); circle(8f,9f,1.5f); path(4f,17f,10f,12f,14f,15f,17f,11f,20f,14f) }
                GalleryGlyph.Play -> path(8f,4f,20f,12f,8f,20f,8f,4f)
                else -> Unit // Canonical drawable branches are handled above.
            }
        }
    }
}
@Composable
internal fun GalleryIconButton(glyph: GalleryGlyph, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = label }) {
        GalleryIcon(glyph)
    }
}
@Composable
internal fun GalleryAction(glyph: GalleryGlyph, label: String, enabled: Boolean = true, selected: Boolean = false, onClick: () -> Unit) {
    val color = if (!enabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        else if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Column(Modifier.widthIn(min = 64.dp).heightIn(min = 56.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { this.selected = selected }.padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (glyph == GalleryGlyph.Favorite && selected) {
            Icon(painterResource(R.drawable.gallery_nav_favorites_selected), null, Modifier.size(24.dp), tint = color)
        } else GalleryIcon(glyph, tint = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}
internal val galleryDestinations = listOf("Photos", "Albums", "Favorites", "Settings")

/** Labeled destination glyphs, with distinct outline and filled states. No floating pill or boxed shortcut. */
@Composable
internal fun GalleryNavigation(tab: String, onNavigate: (String) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup().padding(horizontal = 4.dp)) {
                galleryDestinations.forEach { name ->
                    val active = name == tab
                    val icon = when (name) {
                        "Photos" -> if (active) R.drawable.gallery_nav_photos_selected else R.drawable.gallery_nav_photos
                        "Albums" -> if (active) R.drawable.gallery_nav_albums_selected else R.drawable.gallery_nav_albums
                        "Favorites" -> if (active) R.drawable.gallery_nav_favorites_selected else R.drawable.gallery_nav_favorites
                        else -> if (active) R.drawable.gallery_nav_settings_selected else R.drawable.gc_glyph_settings
                    }
                    val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(Modifier.weight(1f).heightIn(min = 60.dp).selectable(
                        selected = active, role = Role.Tab, onClick = { if (!active) onNavigate(name) })
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp), tint = tint)
                        Text(name, style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = tint, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }
}
@Composable
internal fun GallerySettingRow(glyph: GalleryGlyph, title: String, subtitle: String, enabled: Boolean = true, opensDetail: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        GalleryIcon(glyph, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (opensDetail) GalleryIcon(GalleryGlyph.Chevron, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
internal fun GalleryEmpty(title: String, message: String, modifier: Modifier = Modifier, glyph: GalleryGlyph = GalleryGlyph.Photos) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GalleryIcon(glyph, Modifier.size(36.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** A selected editor mode is a tab, not an ordinary one-shot action. */
@Composable
internal fun GalleryEditorModes(active: String, enabled: Boolean, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        listOf("Adjust" to GalleryGlyph.Adjust, "Crop" to GalleryGlyph.Crop, "Filters" to GalleryGlyph.Filters).forEach { (name, glyph) ->
            val chosen = active == name
            val tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                chosen -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(Modifier.weight(1f).heightIn(min = 56.dp).selectable(
                selected = chosen, enabled = enabled, role = Role.Tab, onClick = { onSelect(name) })
                .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                GalleryIcon(glyph, tint = tint)
                Text(name, color = tint, style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** Flat, contextual native sheet. No permanent toolbar, no generic card collection. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MediaContextSheet(entry: MediaEntry, favorite: Boolean, hidden: Boolean,
    onDismiss: () -> Unit, onFavorite: () -> Unit, onHide: () -> Unit,
    onSelect: () -> Unit, onDetails: () -> Unit, onShare: () -> Unit,
    onEdit: (() -> Unit)?, onCopy: (() -> Unit)?, onTrash: (() -> Unit)?, archiveLabel: String, onArchive: (() -> Unit)?, onCollection: (() -> Unit)?, onTags: (() -> Unit)?) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth()
            .verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Thumbnail(entry, Modifier.size(56.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)))
                Column(Modifier.weight(1f)) {
                    Text(entry.name, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(if (entry.video) "Video" else "Photo", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                GalleryIconButton(GalleryGlyph.Close, "Close media actions", onClick = onDismiss)
            }
            HorizontalDivider()
            MediaContextRow(GalleryGlyph.Favorite, if (favorite) "Remove from favorites" else "Add to favorites", onFavorite)
            MediaContextRow(if (hidden) GalleryGlyph.Show else GalleryGlyph.Hide,
                if (hidden) "Unhide in Gallery" else "Hide in Gallery", onHide,
                subtitle = "Does not encrypt or move the file")
            onArchive?.let { MediaContextRow(GalleryGlyph.Archive, archiveLabel, it) }
            onCollection?.let { MediaContextRow(GalleryGlyph.Collection, "Add to collection", it) }
            onTags?.let { MediaContextRow(GalleryGlyph.Edit, "Manage tags", it) }
            MediaContextRow(GalleryGlyph.Share, "Share original", onShare)
            onEdit?.let { MediaContextRow(GalleryGlyph.Edit, "Edit photo", it) }
            onCopy?.let { MediaContextRow(GalleryGlyph.Copy, "Copy to album", it) }
            MediaContextRow(GalleryGlyph.Info, "Media details", onDetails)
            MediaContextRow(GalleryGlyph.Select, "Select multiple", onSelect)
            onTrash?.let {
                HorizontalDivider()
                MediaContextRow(GalleryGlyph.Trash, "Move to trash", it, destructive = true)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun MediaContextRow(glyph: GalleryGlyph, label: String, onClick: () -> Unit,
    subtitle: String? = null, destructive: Boolean = false) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        GalleryIcon(glyph, tint = color)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

internal fun galleryItemCount(count: Int): String = if (count == 1) "1 item" else "$count items"

@Composable
internal fun GalleryChoiceDialog(title: String, choices: List<String>, selectedIndex: Int, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup()) {
                choices.forEachIndexed { index, label ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                        selected = selectedIndex == index, role = Role.RadioButton, onClick = { onSelect(index) }),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RadioButton(selected = selectedIndex == index, onClick = null)
                        Text(label)
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
