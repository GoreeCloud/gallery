package com.goreecloud.gallery

import androidx.compose.foundation.Canvas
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

internal enum class GalleryGlyph { Photos, Albums, Heart, More, Back, Next, Search, Close, Grid, Share, Edit, Shield, Settings, Play }

internal fun galleryDayLabel(day: LocalDate?, today: LocalDate = LocalDate.now()): String = when (day) {
    null -> "Unknown date"
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}

/** Small original functional line glyphs; palette comes entirely from the pinned GC UI theme. */
@Composable
internal fun GalleryIcon(glyph: GalleryGlyph, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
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
                GalleryGlyph.Albums -> { path(3f,8f,3f,6f,10f,6f,12f,8f,21f,8f,21f,20f,3f,20f,3f,8f); line(5f,3f,18f,3f) }
                GalleryGlyph.Heart -> {
                    val p = Path().apply { moveTo(12f,20f); cubicTo(8f,17f,3f,13f,3f,8.5f); cubicTo(3f,3f,10f,2f,12f,7f); cubicTo(14f,2f,21f,3f,21f,8.5f); cubicTo(21f,13f,16f,17f,12f,20f); close() }
                    drawPath(p,tint,style=stroke)
                }
                GalleryGlyph.More -> for (x in listOf(5f,12f,19f)) drawCircle(tint,1.4f,Offset(x,12f))
                GalleryGlyph.Back -> { path(12f,5f,5f,12f,12f,19f); line(5f,12f,21f,12f) }
                GalleryGlyph.Next -> { path(12f,5f,19f,12f,12f,19f); line(3f,12f,19f,12f) }
                GalleryGlyph.Search -> { circle(10f,10f,6.4f); line(15f,15f,21f,21f) }
                GalleryGlyph.Close -> { line(6f,6f,18f,18f); line(18f,6f,6f,18f) }
                GalleryGlyph.Grid -> for (x in listOf(4f,14f)) for (y in listOf(4f,14f)) rect(x,y,6f,6f,1f)
                GalleryGlyph.Share -> { path(12f,15f,12f,3f,8f,7f); line(12f,3f,16f,7f); path(5f,11f,5f,21f,19f,21f,19f,11f) }
                GalleryGlyph.Edit -> { path(4f,16f,16f,4f,20f,8f,8f,20f,3f,21f,4f,16f); line(13f,7f,17f,11f) }
                GalleryGlyph.Shield -> { path(12f,3f,20f,6f,19f,15f,12f,21f,5f,15f,4f,6f,12f,3f); path(8f,12f,11f,15f,16f,10f) }
                GalleryGlyph.Settings -> { circle(12f,12f,7f); circle(12f,12f,2.5f); line(12f,2f,12f,5f); line(12f,19f,12f,22f); line(2f,12f,5f,12f); line(19f,12f,22f,12f) }
                GalleryGlyph.Play -> path(8f,4f,20f,12f,8f,20f,8f,4f)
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
        GalleryIcon(glyph, tint = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}
@Composable
internal fun GalleryNavigation(tab: String, onNavigate: (String) -> Unit, onMore: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("Photos" to GalleryGlyph.Photos, "Albums" to GalleryGlyph.Albums,
                    "Favorites" to GalleryGlyph.Heart, "More" to GalleryGlyph.More).forEach { (name, glyph) ->
                    val active = name == tab || name == "More" && tab in listOf("Trash", "Privacy")
                    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(Modifier.weight(1f).heightIn(min = 60.dp).clickable(role = Role.Tab) {
                        if (name == "More") onMore() else if (name != tab) onNavigate(name)
                    }.semantics { selected = active }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GalleryIcon(glyph, tint = color)
                        Text(name, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
                    }
                }
            }
        }
    }
}
@Composable
internal fun GallerySettingRow(glyph: GalleryGlyph, title: String, subtitle: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        GalleryIcon(glyph, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        GalleryIcon(GalleryGlyph.Next, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
internal fun GalleryEmpty(title: String, message: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GalleryIcon(GalleryGlyph.Photos, Modifier.size(36.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
