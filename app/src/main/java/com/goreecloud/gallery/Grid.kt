// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val Gap = 4.dp

fun dateLine(item: Media, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT).format(Instant.ofEpochMilli(item.taken).atZone(zone))

fun spoken(item: Media, zone: ZoneId): String =
    (if (item.video) "Video, " + lengthText(item.length) + ", " else "Photo, ") + dateLine(item, zone)

/** What a grid of pictures can do. Without [onHold], holding a picture does nothing. */
class GridDeeds(
    val open: (Media) -> Unit,
    val picked: Set<Long> = emptySet(),
    val onHold: ((Media) -> Unit)? = null,
    val onPick: (Media) -> Unit = {},
    val choosing: Boolean = picked.isNotEmpty(),
    /** Gives the number of a picked item, to show 1, 2, 3 instead of a check mark. */
    val number: ((Media) -> Int)? = null,
    val onPickAll: ((List<Media>) -> Unit)? = null,
    val badge: @Composable (BoxScope.(Media) -> Unit)? = null,
)

/** The timeline: dates, pictures of different sizes, and a handle that jumps to any month. */
@Composable
fun MediaGrid(
    shelf: Shelf, zone: ZoneId, deeds: GridDeeds, padding: PaddingValues,
    modifier: Modifier = Modifier, plain: Boolean = false, handle: Boolean = true,
    state: LazyListState = rememberLazyListState(), head: LazyListScope.() -> Unit = {}, heads: Int = 0,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val columns = maxOf(3, (maxWidth / 150.dp).toInt())
        val blocks = remember(shelf, columns, plain) { shelf.blocks(columns, plain) }
        val density = LocalDensity.current
        val scope = rememberCoroutineScope()
        val feel = LocalHapticFeedback.current
        val now by rememberUpdatedState(deeds)
        val listNow by rememberUpdatedState(blocks)
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val width = with(density) { maxWidth.toPx() }
        val edge = with(density) { Gap.toPx() }
        val spots = LocalSpots.current
        var held by remember { mutableStateOf(false) }
        var speed by remember { mutableFloatStateOf(0f) }

        fun under(spot: Offset): Media? {
            val y = spot.y - state.layoutInfo.beforeContentPadding
            val row = state.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size } ?: return null
            val tiles = listNow.getOrNull(row.index - heads) as? Block.Tiles ?: return null
            val cell = (width - edge * (columns + 1)) / columns + edge
            val x = ((if (rtl) width - spot.x else spot.x) / cell).toInt().coerceIn(0, columns - 1)
            val line = ((y - row.offset) / cell).toInt()
            return tiles.tiles.firstOrNull { x in it.column until it.column + it.wide && line in it.row until it.row + it.tall }?.media
        }

        // While a finger that picks is near the top or bottom, the list moves by itself.
        LaunchedEffect(held) { while (held) { if (speed != 0f) state.scrollBy(speed); delay(16) } }

        val pickByHold = if (deeds.onHold == null) Modifier else Modifier.pointerInput(state, columns, width) {
            var touched = emptySet<Long>()
            var add = true
            detectDragGesturesAfterLongPress(
                onDragStart = { spot ->
                    under(spot)?.let { item ->
                        held = true
                        add = item.key !in now.picked
                        touched = setOf(item.id)
                        feel.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (now.choosing) now.onPick(item) else now.onHold?.invoke(item)
                    }
                },
                onDrag = { change, _ ->
                    if (held) {
                        change.consume()
                        val y = change.position.y
                        speed = when { y < 140.dp.toPx() -> -14f; y > size.height - 150.dp.toPx() -> 14f; else -> 0f }
                        under(change.position)?.let { item ->
                            if (item.id !in touched) {
                                touched = touched + item.id
                                if ((item.key !in now.picked) == add) now.onPick(item)
                            }
                        }
                    }
                },
                onDragEnd = { held = false; speed = 0f },
                onDragCancel = { held = false; speed = 0f },
            )
        }

        LazyColumn(Modifier.fillMaxSize().then(pickByHold), state, padding) {
            head()
            items(blocks, key = { it.id() }, contentType = { if (it is Block.Head) 0 else 1 }) { block ->
                when (block) {
                    is Block.Head -> SectionHead(block.section, deeds)
                    is Block.Tiles -> TileRows(block, columns, if (block === blocks.getOrNull(1)) spots else null) { tile ->
                        Picture(tile, block, columns, zone, deeds, onClick = { if (!held) { if (deeds.choosing) deeds.onPick(tile.media) else deeds.open(tile.media) } })
                    }
                }
            }
        }

        // While someone picks, the handle would cover check marks.
        if (handle && blocks.size > 12 && !deeds.choosing) {
            DateHandle(state, blocks.size, padding, if (heads > 0) 112.dp else 60.dp, { listNow.getOrNull(it - heads)?.let { b -> monthOf(b, zone) } ?: "" }) { part ->
                scope.launch { state.scrollToItem((heads + part * (listNow.size - 1)).toInt().coerceAtLeast(0)) }
            }
        }
    }
}

private fun Block.id(): String = when (this) {
    is Block.Head -> "h" + section.key
    is Block.Tiles -> "t" + section.key + tiles[0].media.let { (if (it.video) "v" else "p") + it.id }
}

private val MonthLabel = DateTimeFormatter.ofPattern("LLL yyyy")
private fun monthOf(block: Block, zone: ZoneId): String {
    val item = (block as? Block.Tiles)?.tiles?.first()?.media ?: block.section.items.first()
    return dayOf(item.taken, zone).format(MonthLabel)
}

@Composable
private fun SectionHead(section: Section, deeds: GridDeeds) {
    // With very large letters, the date moves below the heading.
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp),
        Arrangement.SpaceBetween, Arrangement.Center, Alignment.CenterVertically,
    ) {
        Text(section.title, Modifier.padding(end = 12.dp).semantics { heading() }, Paint.text, fontSize = 18.sp, fontWeight = Strong)
        val all = deeds.onPickAll
        if (deeds.choosing && all != null) Text(
            if (deeds.picked.size >= section.items.size && section.items.all { it.key in deeds.picked }) "Select none" else "Select all",
            Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { all(section.items) }.padding(horizontal = 6.dp, vertical = 4.dp),
            Paint.brand, fontSize = 15.sp, fontWeight = Strong,
        ) else Text(section.detail, color = Paint.soft, fontSize = 14.sp)
    }
}

/** Places tiles in equal squares with a small gap. */
@Composable
private fun TileRows(block: Block.Tiles, columns: Int, spots: Spots?, tile: @Composable (Tile) -> Unit) {
    val mark = if (spots == null) Modifier else Modifier.onGloballyPositioned { at ->
        val box = at.boundsInRoot(); val first = block.tiles[0]; val cell = box.width / columns
        spots.photo = Rect(box.left, box.top, box.left + cell * first.wide, box.top + cell * first.tall)
    }
    Layout({ block.tiles.forEach { tile(it) } }, Modifier.fillMaxWidth().then(mark)) { parts, limits ->
        val gap = Gap.roundToPx()
        val cell = (limits.maxWidth - gap * (columns + 1)) / columns
        val placed = parts.mapIndexed { i, part ->
            val t = block.tiles[i]
            part.measure(Constraints.fixed(cell * t.wide + gap * (t.wide - 1), cell * t.tall + gap * (t.tall - 1)))
        }
        layout(limits.maxWidth, block.rows * (cell + gap)) {
            placed.forEachIndexed { i, p -> val t = block.tiles[i]; p.placeRelative(gap + t.column * (cell + gap), t.row * (cell + gap)) }
        }
    }
}

@Composable
private fun Picture(tile: Tile, block: Block.Tiles, columns: Int, zone: ZoneId, deeds: GridDeeds, onClick: () -> Unit) {
    val item = tile.media
    val on = item.key in deeds.picked
    val start = block.first && tile.column == 0 && tile.row == 0
    val end = block.first && tile.column + tile.wide == columns && tile.row == 0
    val shape = RoundedCornerShape(topStart = if (start) 26.dp else 12.dp, topEnd = if (end) 26.dp else 12.dp, bottomEnd = 12.dp, bottomStart = 12.dp)
    val words = spoken(item, zone)
    Box(
        Modifier.clip(shape).background(Paint.tint).onSpace(deeds.onHold?.let { hold -> { if (deeds.choosing) deeds.onPick(item) else hold(item) } }).clickable(onClick = onClick).semantics {
            contentDescription = words
            if (deeds.choosing) selected = on
            deeds.onHold?.let { hold -> onLongClick("Select") { hold(item); true } }
        },
    ) {
        AsyncImage(
            Thumb(item), null, contentScale = ContentScale.Crop,
            modifier = if (on) Modifier.fillMaxSize().padding(9.dp).clip(RoundedCornerShape(14.dp)) else Modifier.fillMaxSize(),
        )
        if (item.video && deeds.badge == null) Note(lengthText(item.length), Modifier.align(Alignment.BottomStart), Glyphs.Play)
        deeds.badge?.invoke(this, item)
        if (deeds.choosing) Mark(on, if (on) deeds.number?.invoke(item)?.toString() else null, Modifier.align(Alignment.TopEnd))
    }
}

/** Small dark label on a picture. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, fill: Color = Color.Black.copy(alpha = .74f), ink: Color = Color.White) {
    Row(
        modifier.padding(8.dp).clip(RoundedCornerShape(12.dp)).background(fill).padding(horizontal = 9.dp, vertical = 3.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(12.dp), ink)
        Text(text, color = ink, fontSize = 13.sp, fontWeight = Strong)
    }
}

@Composable
private fun Mark(on: Boolean, number: String?, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.padding(8.dp).size(28.dp).clip(shape).background(if (on) Paint.brand else Color.Black.copy(alpha = .35f)).border(2.dp, Color.White, shape),
        Alignment.Center,
    ) {
        if (number != null) Text(number, color = Paint.onBrand, fontSize = 14.sp, fontWeight = Strong)
        else if (on) Icon(Glyphs.Check, null, Modifier.size(18.dp), Paint.onBrand)
    }
}

@Composable
private fun BoxScope.DateHandle(state: LazyListState, count: Int, padding: PaddingValues, start: Dp, label: (Int) -> String, jump: (Float) -> Unit) {
    val spots = LocalSpots.current
    // It starts below the first date, so it never covers words.
    BoxWithConstraints(Modifier.align(Alignment.TopEnd).padding(padding).padding(top = start, bottom = 8.dp)) {
        val density = LocalDensity.current
        val travel = with(density) { (maxHeight - 52.dp).toPx() }.coerceAtLeast(1f)
        var dragged by remember { mutableStateOf<Float?>(null) }
        val at by remember(count) { derivedStateOf { dragged ?: (state.firstVisibleItemIndex / (count - 1f)).coerceIn(0f, 1f) } }
        val moving = dragged != null || state.isScrollInProgress
        Row(
            Modifier.offset { androidx.compose.ui.unit.IntOffset(0, (at * travel).toInt()) }.padding(end = 8.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            AnimatedVisibility(moving, enter = fadeIn(), exit = fadeOut()) {
                val month by remember(count) { derivedStateOf { label(state.firstVisibleItemIndex) } }
                Text(
                    month,
                    Modifier.shadow(6.dp, RoundedCornerShape(20.dp)).background(Paint.brand).padding(horizontal = 16.dp, vertical = 9.dp),
                    Paint.onBrand, fontSize = 15.sp, fontWeight = Strong,
                )
            }
            Box(
                Modifier.size(44.dp, 52.dp).onGloballyPositioned { spots?.handle = it.boundsInRoot() }.shadow(6.dp, RoundedCornerShape(22.dp)).background(Paint.bar)
                    .semantics { contentDescription = "Drag to jump to a date" }
                    .pointerInput(count, travel) {
                        detectVerticalDragGestures(
                            onDragStart = { dragged = at }, onDragEnd = { dragged = null }, onDragCancel = { dragged = null },
                        ) { change, by ->
                            change.consume()
                            val next = ((dragged ?: at) + by / travel).coerceIn(0f, 1f)
                            dragged = next
                            jump(next)
                        }
                    },
                Alignment.Center,
            ) { Icon(Glyphs.Drag, null, Modifier.size(22.dp), Paint.text) }
        }
    }
}
