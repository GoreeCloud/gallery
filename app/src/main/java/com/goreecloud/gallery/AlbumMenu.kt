// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** The album under the finger: where it is, and where it goes. */
@Stable
class AlbumHold {
    var entry by mutableStateOf<AlbumEntry?>(null)
    /** Where the album was when the finger came down. */
    var bounds by mutableStateOf(Rect.Zero)
    var by by mutableStateOf(Offset.Zero)
    var dragging by mutableStateOf(false)
    /** The order while the finger moves. */
    var list by mutableStateOf<List<AlbumEntry>>(emptyList())
    val menuOpen get() = entry != null && !dragging
    fun clear() { entry = null; dragging = false; by = Offset.Zero; list = emptyList() }
}

/**
 * A long press that can go on as a drag. It listens before the page does, so the list does not scroll and the album does
 * not open when the finger leaves.
 */
suspend fun PointerInputScope.holdAndDrag(start: (Offset) -> Boolean, drag: (Offset) -> Unit, end: () -> Unit) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    var early = false
    var late = false
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (!early && !late) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val finger = event.changes.firstOrNull { it.id == down.id }
            val still = finger != null && event.changes.size == 1 && (finger.position - down.position).getDistance() <= viewConfiguration.touchSlop
            // A busy phone hears about the finger late. Then the time of the touch itself says whether it was a long press.
            if (still && !finger.pressed && finger.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) { finger.consume(); late = true }
            else early = !still || !finger.pressed
        }
    }
    if (early || !start(down.position)) return@awaitEachGesture
    if (late) { end(); return@awaitEachGesture }
    try {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val finger = event.changes.firstOrNull { it.id == down.id }
            event.changes.forEach { it.consume() }
            if (finger == null || !finger.pressed) break
            drag(finger.position)
        }
    } finally { end() }
}

/** A picture with its name below, on its own plate. The name stays easy to read on the dimmed page. */
@Composable
private fun Plate(entry: AlbumEntry, modifier: Modifier) {
    Column(modifier.shadow(24.dp, RoundedCornerShape(32.dp)).background(Paint.bar).padding(6.dp)) {
        AsyncImage(Thumb(entry.cover), null, Modifier.fillMaxWidth().aspectRatio(1.22f).clip(RoundedCornerShape(26.dp)).background(Paint.tint), contentScale = ContentScale.Crop)
        AlbumName(entry.name, entry.count)
    }
}

@Composable
fun AlbumName(name: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), Paint.text, fontSize = 16.sp, fontWeight = Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("%,d".format(count), color = Paint.soft, fontSize = 14.sp)
    }
}

/** The album that follows the finger. */
@Composable
fun DraggedAlbum(hold: AlbumHold) {
    val entry = hold.entry ?: return
    val density = LocalDensity.current
    val edge = with(density) { 6.dp.toPx() }
    Plate(
        entry,
        Modifier.offset { IntOffset((hold.bounds.left + hold.by.x - edge).roundToInt(), (hold.bounds.top + hold.by.y - edge).roundToInt()) }
            .width(with(density) { hold.bounds.width.toDp() } + 12.dp).graphicsLayer { rotationZ = -3f }.clearAndSetSemantics { },
    )
}

/** The menu of an album. The album lifts up, and everything else steps back. */
@Composable
fun AlbumMenu(hold: AlbumHold, archived: Boolean, close: () -> Unit, act: (String) -> Unit) {
    val entry = hold.entry ?: return
    val large = LocalDensity.current.fontScale > 1.3f
    val dark = Paint.canvas.luminance() < .5f
    val grow = remember(entry.key) { Animatable(0f) }
    LaunchedEffect(entry.key) { grow.animateTo(1f, spring(dampingRatio = .82f, stiffness = 500f)) }
    BackHandler(onBack = close)
    val keys = LocalInputModeManager.current
    val focus = remember { FocusRequester() }
    // A keyboard starts in the menu and stays there until it closes. Behind it, nobody could see where they are.
    LaunchedEffect(entry.key, keys.inputMode) { if (keys.inputMode == InputMode.Keyboard) runCatching { focus.requestFocus() } }
    val lock = entry.folder?.let(::nameLock)
    val insets = WindowInsets.safeDrawing
    Box(
        Modifier.fillMaxSize().background((if (dark) Color.Black.copy(alpha = .58f) else Color(0xFF141228).copy(alpha = .36f)).let { it.copy(alpha = it.alpha * grow.value.coerceIn(0f, 1f)) })
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close the menu", onClick = close).semantics { contentDescription = "Close the menu" },
    )
    Layout({
        Plate(entry, Modifier.clearAndSetSemantics { })
        Column(
            Modifier.graphicsLayer { val g = grow.value; alpha = g.coerceIn(0f, 1f); scaleX = .9f + .1f * g; scaleY = scaleX; transformOrigin = TransformOrigin(.5f, 0f) }
                .shadow(24.dp, RoundedCornerShape(28.dp)).background(Paint.bar).semantics { paneTitle = entry.name + ", what you can do" }.focusRequester(focus).focusProperties { onExit = { cancelFocusChange() } }.focusGroup().verticalScroll(rememberScrollState()).padding(8.dp),
        ) {
            if (!archived) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(6.dp)) {
                Quick(Glyphs.Pin, if (entry.pinned) "Unpin" else "Pin") { act("pin") }
                Quick(Glyphs.Share, "Share") { act("share") }
                Quick(Glyphs.Pick, "Select") { act("select") }
            }
            if (archived) { MenuRow(Glyphs.Unbox, "Bring back") { act("back") }; MenuRow(Glyphs.Share, "Share") { act("share") } }
            else {
                if (entry.folder != null) { if (lock == null) MenuRow(Glyphs.Pen, "Rename") { act("rename") } else MenuRow(Glyphs.Pen, "Rename", lock) }
                MenuRow(Glyphs.Photo, "Change cover") { act("cover") }
                if (entry.folder != null) { MenuRow(Glyphs.Move, "Move photos") { act("move") }; MenuRow(Glyphs.Box, "Archive") { act("archive") } }
            }
            MenuRow(Glyphs.Info, "Details") { act("details") }
            if (entry.folder != null) {
                HorizontalDivider(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), color = Paint.line)
                MenuRow(Glyphs.Trash, if (entry.folder.equals("DCIM/Camera/", true)) "Delete all photos" else "Delete album", ink = Paint.danger) { act("delete") }
            }
        }
    }, Modifier.fillMaxSize()) { parts, limits ->
        val edge = 6.dp.roundToPx(); val gap = 9.dp.roundToPx(); val side = 8.dp.roundToPx()
        val top = insets.getTop(this) + side; val bottom = limits.maxHeight - insets.getBottom(this) - side
        val plate = parts[0].measure(Constraints.fixedWidth(hold.bounds.width.roundToInt() + 2 * edge))
        val width = minOf((if (large) 338.dp else if (lock != null) 288.dp else 246.dp).roundToPx(), limits.maxWidth - 2 * side)
        val want = parts[1].maxIntrinsicHeight(width)
        var plateTop = hold.bounds.top.roundToInt() - edge
        val left = hold.bounds.left.roundToInt() - edge
        // On a phone on its side there is more room beside the album than below it.
        val beside = if (left + plate.width + gap + width <= limits.maxWidth - side) left + plate.width + gap else (left - gap - width).takeIf { it >= side }
        val below = plateTop + plate.height + gap
        val menuTop: Int
        when {
            below + want <= bottom -> menuTop = below
            plateTop - gap - want >= top -> menuTop = plateTop - gap - want
            beside != null && bottom - top < plate.height + gap + want -> {
                plateTop = plateTop.coerceIn(top, maxOf(top, bottom - plate.height)); menuTop = (bottom - want).coerceIn(top, maxOf(top, plateTop))
                val menu = parts[1].measure(Constraints(minWidth = width, maxWidth = width, maxHeight = bottom - menuTop))
                return@Layout layout(limits.maxWidth, limits.maxHeight) { plate.place(left, plateTop); menu.place(beside, menuTop) }
            }
            else -> { plateTop = (bottom - want - gap - plate.height).coerceAtLeast(top); menuTop = plateTop + plate.height + gap }
        }
        val menu = parts[1].measure(Constraints(minWidth = width, maxWidth = width, maxHeight = (bottom - menuTop).coerceAtLeast(120.dp.roundToPx())))
        val menuLeft = (if (hold.bounds.center.x < limits.maxWidth / 2f) left + edge else left + plate.width - menu.width).coerceIn(side, limits.maxWidth - side - menu.width)
        layout(limits.maxWidth, limits.maxHeight) { plate.place(left, plateTop); menu.place(menuLeft, menuTop) }
    }
}

@Composable
private fun RowScope.Quick(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(Paint.tint).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 2.dp, vertical = 9.dp),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(22.dp), Paint.onTint)
        Text(label, color = Paint.onTint, fontSize = 13.sp, fontWeight = Strong, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** One line of the menu. Without [onClick] it says why it can't be used. */
@Composable
private fun MenuRow(icon: ImageVector, label: String, why: String? = null, ink: Color = Paint.text, onClick: (() -> Unit)? = null) {
    val able = onClick != null
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) { disabled() })
            .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), if (!able) Paint.soft else if (ink == Paint.text) Paint.brand else ink)
        Column {
            Text(label, color = if (able) ink else Paint.soft, fontSize = 16.sp, fontWeight = FontWeight(600))
            if (why != null) Text(why, color = Paint.soft, fontSize = 13.5.sp)
        }
    }
}

// ---- What the menu opens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(onClose: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Paint.canvas, shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) { content() }
    }
}

@Composable
private fun SheetHead(cover: Media, title: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(Thumb(cover), null, Modifier.size(76.dp).clip(RoundedCornerShape(22.dp)).background(Paint.tint), contentScale = ContentScale.Crop)
        Column {
            Text(title, Modifier.semantics { heading() }, Paint.text, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.3).sp)
            Text(detail, Modifier.padding(top = 4.dp), Paint.soft, fontSize = 15.sp, lineHeight = 21.sp)
        }
    }
}

@Composable
fun RenameSheet(entry: AlbumEntry, taken: (String) -> Boolean, onClose: () -> Unit, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(entry.name) }
    val good = albumName(name)
    val same = good != null && good.equals(entry.name, true)
    val busy = good != null && !same && taken(good)
    val ready = good != null && !same && !busy
    Sheet(onClose) {
        SheetHead(entry.cover, "Rename album", countText(entry.count, "item") + " in " + entry.folder.orEmpty().trimEnd('/').substringBeforeLast('/'))
        Text("Album name", Modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp), Paint.brand, fontSize = 14.sp, fontWeight = Strong)
        OutlinedTextField(
            name, { name = it.take(60) }, Modifier.fillMaxWidth().semantics { contentDescription = "Album name" }, singleLine = true, shape = RoundedCornerShape(29.dp), isError = (name.isNotBlank() && good == null) || busy,
            trailingIcon = if (name.isEmpty()) null else ({ RoundButton(Glyphs.Close, "Clear name", { name = "" }) }),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (ready) onDone(good) }),
        )
        Text(
            when {
                busy -> "There is already an album with this name."
                name.isNotBlank() && good == null -> "Leave out signs like / : * ?"
                else -> "Android asks you once, because the folder gets the new name too. Favorites stay favorites."
            },
            Modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp), if (busy || (name.isNotBlank() && good == null)) Paint.danger else Paint.soft, fontSize = 15.sp, lineHeight = 21.sp,
        )
        Row(Modifier.fillMaxWidth().padding(top = 24.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            BigButton("Cancel", onClose, Modifier.weight(1f).fillMaxHeight(), Kind.Second)
            BigButton("Rename", { good?.let(onDone) }, Modifier.weight(1f).fillMaxHeight(), enabled = ready)
        }
    }
}

@Composable
fun DeleteSheet(entry: AlbumEntry, items: List<Media>, onClose: () -> Unit, onDone: () -> Unit) {
    val camera = entry.folder.equals("DCIM/Camera/", true)
    Sheet(onClose) {
        val fan = (listOf(entry.cover) + items).distinctBy { it.key }.take(3)
        val shown = when (fan.size) { 3 -> listOf(fan[1], fan[0], fan[2]); else -> fan }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            shown.forEach { item ->
                AsyncImage(
                    Thumb(item), null, Modifier.size(60.dp, if (item.key == entry.cover.key) 116.dp else 92.dp).shadow(6.dp, RoundedCornerShape(20.dp)).background(Paint.tint), contentScale = ContentScale.Crop,
                )
            }
        }
        Text(if (camera) "Delete all photos in Camera?" else "Delete ${entry.name}?", Modifier.fillMaxWidth().padding(top = 16.dp).semantics { heading() }, Paint.text, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, letterSpacing = (-.4).sp)
        Text(
            (if (items.size == 1) "The only item in it goes" else "All " + countText(items.size, "item") + " go") + " to Trash (" + sizeText(items.sumOf { it.size }).replace(' ', '\u00A0') + "). You can bring them back for 30\u00A0days" + if (camera) "." else ", and the album comes back with them.",
            Modifier.fillMaxWidth().padding(top = 8.dp), Paint.soft, fontSize = 16.sp, lineHeight = 23.sp, textAlign = TextAlign.Center,
        )
        Row(Modifier.fillMaxWidth().padding(top = 24.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            BigButton("Keep it", onClose, Modifier.weight(1f).fillMaxHeight(), Kind.Second)
            BigButton("Move to Trash", onDone, Modifier.weight(1f).fillMaxHeight(), Kind.Delete)
        }
    }
}

@Composable
fun DetailsSheet(vm: Model, entry: AlbumEntry, items: List<Media>, onClose: () -> Unit) {
    val videos = items.count { it.video }
    val day = DateTimeFormatter.ofPattern("MMMM d, yyyy")
    val last = items.maxOfOrNull { it.taken }?.let { dayOf(it, vm.zone).format(day) }
    val first = items.minOfOrNull { it.taken }?.let { dayOf(it, vm.zone).format(day) }
    Sheet(onClose) {
        SheetHead(entry.cover, entry.name, countText(entry.count, "item"))
        Column(Modifier.padding(top = 12.dp)) {
            SettingRow("What is in it", listOfNotNull((items.size - videos).takeIf { it > 0 }?.let { countText(it, "photo") }, videos.takeIf { it > 0 }?.let { countText(it, "video") }).joinToString(" and "), Glyphs.Photo)
            SettingRow("Size", sizeText(items.sumOf { it.size }), Glyphs.File)
            if (first != null && last != null) SettingRow("From when", if (first == last) first else "$first to $last", Glyphs.Sun)
            SettingRow("Where it is", entry.folder?.trimEnd('/') ?: "Your hearts, from all albums", Glyphs.Phone)
        }
    }
}
