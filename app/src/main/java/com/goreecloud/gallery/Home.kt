// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

/** The bar at the top of every main page. It never scrolls away. */
@Composable
fun SearchBar(modifier: Modifier = Modifier, onSearch: () -> Unit, onSettings: (() -> Unit)?) {
    Row(
        modifier.widthIn(max = 720.dp).fillMaxWidth().shadow(10.dp, RoundedCornerShape(28.dp)).background(Paint.bar).heightIn(min = 56.dp).padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).clickable(role = Role.Button, onClickLabel = "Search", onClick = onSearch).heightIn(min = 56.dp).padding(start = 20.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Icon(Glyphs.Glass, null, Modifier.size(22.dp), Paint.soft)
            // A shorter hint for very large letters, so it is never cut off.
            Text(if (LocalDensity.current.fontScale > 1.3f) "Search" else "Search photos and videos", color = Paint.soft, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onSettings != null) RoundButton(Glyphs.Set, "Settings", onSettings)
    }
}

@Composable
fun SearchField(text: String, onText: (String) -> Unit, onLeave: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    val keys = LocalFocusManager.current
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!asked) { asked = true; focus.requestFocus() } }
    Row(
        modifier.widthIn(max = 720.dp).fillMaxWidth().shadow(10.dp, RoundedCornerShape(28.dp)).background(Paint.bar).heightIn(min = 56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(Glyphs.Back, "Leave search", onLeave)
        BasicTextField(
            text, { onText(it.take(100)) }, Modifier.weight(1f).focusRequester(focus).padding(horizontal = 6.dp).semantics { contentDescription = "Search photos and videos" },
            textStyle = TextStyle(Paint.text, 17.sp), singleLine = true, cursorBrush = SolidColor(Paint.brand),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keys.clearFocus() }),
            decorationBox = { field -> Box { if (text.isEmpty()) Text("Name, album or date", color = Paint.soft, fontSize = 17.sp); field() } },
        )
        if (text.isNotEmpty()) RoundButton(Glyphs.Close, "Clear search", { onText("") })
    }
}

@Composable
fun screenSpace(top: androidx.compose.ui.unit.Dp = TopBarSpace, bottom: androidx.compose.ui.unit.Dp = BottomBarSpace): PaddingValues {
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    return PaddingValues(top = safe.calculateTopPadding() + top, bottom = safe.calculateBottomPadding() + bottom)
}

/** Photos, Videos, Albums, Trash, one album and Search, with the bars that stay in place. */
@Composable
fun Home(vm: Model, route: String, go: (String) -> Unit, back: () -> Unit, onTab: (String) -> Unit, askAccess: () -> Unit, openSettings: () -> Unit) {
    val part = route.split('|')
    val page = part[0]
    val choosing = vm.picked.isNotEmpty() || vm.newAlbum != null
    androidx.activity.compose.BackHandler(choosing) { vm.picked = emptyList(); vm.newAlbum = null }
    var dialog by remember { mutableStateOf<String?>(null) }
    val share = rememberShare(vm)
    val padding = screenSpace()
    val none = vm.access == Access.None

    fun deeds(source: String, badge: (@Composable androidx.compose.foundation.layout.BoxScope.(Media) -> Unit)? = null) = GridDeeds(
        open = { m -> if (page == "Trash") vm.pick(m) else if (m.video && page == "Videos") go("play|${m.id}") else go("view|$source|${m.id}|${if (m.video) "v" else "p"}") },
        picked = vm.pickedKeys, onHold = { vm.pick(it) }, onPick = { vm.pick(it) }, choosing = choosing,
        onPickAll = vm::pickAll, badge = badge,
    )

    val spots = remember { Spots() }
    val hold = remember { AlbumHold() }
    var sheet by remember { mutableStateOf<Pair<String, AlbumEntry>?>(null) }
    CompositionLocalProvider(LocalSpots provides spots) { Box(Modifier.fillMaxSize()) {
        // Behind an open menu, a screen reader finds nothing else.
        Box(Modifier.fillMaxSize().then(if (hold.menuOpen) Modifier.clearAndSetSemantics { } else Modifier)) {
        when {
            none -> NoAccess(askAccess, openSettings, padding)
            page == "Photos" -> {
                val some = vm.access == Access.Some
                ReportDrawnWhen { vm.photos.isNotEmpty() || vm.loaded }
                if (vm.photos.isEmpty() && vm.loaded) EmptyNote(Glyphs.Photo, "No photos here yet", if (vm.all.isEmpty()) "New photos show up by themselves." else "Your albums may be turned off. Look in Settings, then Albums in Photos.", padding)
                else MediaGrid(vm.photoShelf, vm.zone, deeds("photos"), padding, heads = if (some) 1 else 0, head = { if (some) item(key = "some") { SomeAccess(vm.all.size, askAccess, openSettings) } })
            }
            page == "Videos" -> {
                if (vm.videos.isEmpty() && vm.loaded) EmptyNote(Glyphs.Video, "No videos yet", "New videos show up by themselves.", padding)
                else MediaGrid(vm.videoShelf, vm.zone, deeds("videos"), padding)
            }
            page == "Albums" -> AlbumsPage(vm, padding, hold, { go("album|$it") }, { dialog = "new" }) { go("archived") }
            page == "archived" -> ArchivedPage(vm, padding, hold, { go("album|$it") }, back)
            page == "album" -> {
                val id = part.getOrElse(1) { "" }
                val shelf = rememberShelf(vm, "album:$id", vm.all, vm.favorites) { itemsOf(vm, "album:$id") }
                val items = shelf?.items.orEmpty()
                val name = if (id == "favorites") "Favorites" else items.firstOrNull()?.album ?: "Album"
                if (shelf != null && items.isEmpty() && vm.loaded) LaunchedEffect(Unit) { back() }
                if (shelf != null) MediaGrid(shelf, vm.zone, deeds("album:$id"), padding, heads = 1, head = {
                    item(key = "title") {
                        Row(Modifier.padding(start = 8.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            RoundButton(Glyphs.Back, "Back to Albums", back); PageTitle(name, Modifier.weight(1f)); Text(countText(items.size, "item"), color = Paint.soft, fontSize = 14.sp)
                        }
                    }
                })
            }
            page == "Trash" -> TrashPage(vm, padding, deeds("trash") { m -> DaysLeft(m) }) { dialog = it }
            page == "search" -> SearchPage(vm, padding, deeds("search"))
        }

        // Keeps the clock readable while photos scroll under it.
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Paint.canvas.copy(alpha = .94f), Paint.canvas.copy(alpha = 0f)))).statusBarsPadding().padding(top = 44.dp))
        val barSpot = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
        if (page == "search") SearchField(vm.query, { vm.query = it }, { vm.query = ""; back() }, barSpot)
        else SearchBar(barSpot.onGloballyPositioned { spots.search = it.boundsInRoot() }, { vm.query = ""; go("search") }, { go("set") })

        val bottom = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp)
        when {
            choosing && page == "Trash" -> PickedBar(vm, bottom) {
                PillItem(Glyphs.Restore, "Restore", { vm.restore(vm.picked) }); PillItem(Glyphs.Trash, "Delete for good", { vm.delete(vm.picked) })
            }
            vm.newAlbum != null -> PickedBar(vm, bottom) {
                Box(Modifier.weight(1f).padding(4.dp)) {
                    BigButton("Add to " + vm.newAlbum, { vm.moveToAlbum(vm.picked, "Pictures/${vm.newAlbum}/", vm.newAlbum!!) }, Modifier.fillMaxWidth(), enabled = vm.picked.isNotEmpty())
                }
            }
            choosing -> PickedBar(vm, bottom) {
                PillItem(Glyphs.Share, "Share", { share(vm.picked) }); PillItem(Glyphs.Plus, "Album", { dialog = "album" }); PillItem(Glyphs.Trash, "Trash", { vm.moveToTrash(vm.picked) })
            }
            hold.dragging -> BottomPill(bottom) {
                Column(Modifier.weight(1f).padding(horizontal = 18.dp, vertical = 6.dp)) {
                    Text("Let go where it should stay", color = Paint.text, fontSize = 16.sp, fontWeight = Strong)
                    if (vm.cards.any { it.pinned }) Text("Pinned albums always come first", color = Paint.soft, fontSize = 14.sp)
                }
            }
            else -> MainBar(if (page == "album" || page == "archived") "Albums" else page, onTab, bottom)
        }

        val tip = vm.choices.tip
        if (page == "Photos" && !none && vm.loaded && !choosing && tip in 1..3) TipCard(
            tip, spots, { vm.store.change { it.copy(tip = if (tip == 3) 0 else tip + 1) } }, { vm.store.change { it.copy(tip = 0) } },
        )
        }
        if (hold.dragging) DraggedAlbum(hold)
        if (hold.menuOpen) AlbumMenu(hold, page == "archived", hold::clear) { what ->
            val entry = hold.entry; hold.clear()
            if (entry != null) when (what) {
                "pin" -> vm.pin(entry)
                "share" -> share(vm.itemsIn(entry))
                "select" -> { vm.picked = vm.itemsIn(entry); go("album|${entry.route}") }
                "cover" -> go("cover|${entry.route}")
                "archive" -> vm.archive(entry)
                "back" -> vm.bringBack(entry)
                else -> sheet = what to entry
            }
        }
    } }

    sheet?.let { (what, entry) ->
        val close = { sheet = null }
        val items = remember(entry, vm.all) { vm.itemsIn(entry) }
        when (what) {
            "rename" -> RenameSheet(entry, { vm.nameTaken(entry, it) }, close) { vm.rename(entry, it); close() }
            "delete" -> DeleteSheet(entry, items, close) { vm.moveToTrash(items); close() }
            "move" -> AlbumSheet(vm, items, close)
            "details" -> DetailsSheet(vm, entry, items, close)
        }
    }

    when (dialog) {
        "album" -> AlbumSheet(vm, vm.picked) { dialog = null }
        "new" -> NameDialog({ dialog = null }) { name -> dialog = null; vm.picked = emptyList(); vm.newAlbum = name; onTab("Photos") }
        "restore" -> { LaunchedEffect(Unit) { vm.restore(vm.trash); dialog = null } }
        "empty" -> AlertDialog(
            { dialog = null }, { WordButton("Empty trash", { dialog = null; vm.delete(vm.trash) }, color = Paint.danger) },
            dismissButton = { WordButton("Keep them", { dialog = null }) }, title = { Text("Empty the Trash?") },
            text = { Text("This deletes " + countText(vm.trash.size, "item") + " for good. This can’t be undone.", fontSize = 16.sp, lineHeight = 24.sp) },
        )
    }
}

/** Works out the dates of a page away from the screen. Until then the old page stays. */
@Composable
fun rememberShelf(vm: Model, name: String, vararg from: Any?, items: () -> List<Media>): Shelf? {
    var shown by remember(name) { mutableStateOf(vm.ready(name)) }
    LaunchedEffect(name, vm.today, vm.zone, *from) { shown = vm.make(name, items) }
    return shown
}

fun itemsOf(vm: Model, source: String): List<Media> = when {
    source == "photos" -> vm.photos
    source == "videos" -> vm.videos
    source == "search" -> vm.found
    source == "album:favorites" -> vm.favorites
    // Both come from the widget On This Day.
    source == "day" -> onThisDay(vm.photos, vm.choices.favorites, vm.today, vm.zone).flatMap { it.photos }
    source == "dayhearts" -> onThisDay(vm.favorites.filter { it.folder !in vm.choices.archived }, vm.choices.favorites, vm.today, vm.zone).flatMap { it.photos }
    source == "hearts" -> heartsFirst(vm.favorites.filter { it.folder !in vm.choices.archived }, vm.choices.favorites)
    source.startsWith("album:") -> source.drop(6).toLongOrNull().let { id -> vm.all.filter { it.albumId == id } }
    else -> emptyList()
}

/** Shares right away when Android can take the place out, and asks first when it can't. */
@Composable
fun rememberShare(vm: Model): (List<Media>) -> Unit {
    val context = LocalContext.current
    var waiting by remember { mutableStateOf<List<Media>?>(null) }
    fun send(items: List<Media>) { if (runCatching { context.startActivity(vm.library.shareIntent(items)) }.isFailure) vm.say("These could not be shared. Try fewer at once") }
    waiting?.let { items ->
        AlertDialog(
            { waiting = null }, { WordButton("Share anyway", { waiting = null; send(items) }) }, dismissButton = { WordButton("Cancel", { waiting = null }) },
            title = { Text("Photos can show where they were taken") },
            text = { Text("Android 11 can’t take the place out of a photo when you share it.", fontSize = 16.sp, lineHeight = 24.sp) },
        )
    }
    return { items ->
        when {
            items.isEmpty() -> Unit
            items.size > Library.ONE_SHARE -> vm.say("Share at most ${Library.ONE_SHARE} at once")
            Library.hidesPlace -> send(items)
            else -> waiting = items
        }
    }
}

@Composable
private fun PickedBar(vm: Model, modifier: Modifier, actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Column(modifier.widthIn(max = 520.dp).shadow(14.dp, RoundedCornerShape(36.dp)).background(Paint.bar).padding(6.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            val selection = if (vm.picked.isEmpty()) "Choose photos" else "%,d selected".format(vm.picked.size) + ", " + sizeText(vm.picked.sumOf { it.size })
            Text(
                selection, Modifier.weight(1f).semantics {
                    // Keep the name on the count node even when an older accessibility service
                    // has not yet refreshed the Text property after a selection change.
                    contentDescription = selection
                    liveRegion = LiveRegionMode.Polite
                }, Paint.text, fontSize = 16.sp, fontWeight = Strong,
            )
            RoundButton(Glyphs.Close, "Stop selecting", { vm.picked = emptyList(); vm.newAlbum = null })
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), content = actions)
    }
}

@Composable
private fun SomeAccess(count: Int, askAccess: () -> Unit, openSettings: () -> Unit) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
        Text("You allowed " + countText(count, "item") + ".", color = Paint.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text("Gallery can’t see the rest, so they may seem to be missing.", color = Paint.text, fontSize = 17.sp, lineHeight = 24.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { WordButton("Choose more", askAccess); WordButton("Allow all", openSettings) }
    }
}

/** The three frames of the icon, still without a picture. */
@Composable
private fun EmptyFrames(modifier: Modifier) {
    val color = Paint.brand
    Canvas(modifier.size(190.dp, 152.dp)) {
        val u = size.width / 190
        val line = Stroke(4 * u)
        listOf(8f to 26f, 70f to 8f, 132f to 26f).forEach { (x, y) -> drawRoundRect(color, Offset(x * u, y * u), Size(50 * u, (152 - 2 * y) * u), CornerRadius(15 * u), line) }
        val dots = Stroke(4 * u, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * u, 10 * u)))
        listOf(8f to 104f to (56f to 58f), 72f to 60f to (118f to 107f), 134f to 84f to (180f to 118f)).forEach { (from, to) ->
            drawPath(Path().apply { moveTo(from.first * u, from.second * u); lineTo(to.first * u, to.second * u) }, color, style = dots)
        }
    }
}

@Composable
private fun NoAccess(askAccess: () -> Unit, openSettings: () -> Unit, padding: PaddingValues) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                EmptyFrames(Modifier.padding(top = 60.dp, bottom = 28.dp))
                Text("Gallery can’t see your photos yet", Modifier.padding(horizontal = 28.dp).semantics { heading() }, Paint.text, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.5).sp, textAlign = TextAlign.Center)
                Text("They’re safe where they are. Android needs your permission before Gallery can show them.", Modifier.widthIn(max = 480.dp).padding(start = 28.dp, end = 28.dp, top = 10.dp, bottom = 26.dp), Paint.soft, fontSize = 17.sp, lineHeight = 25.sp, textAlign = TextAlign.Center)
                BigButton("Allow photos and videos", askAccess, Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 28.dp))
                WordButton("Open phone settings", openSettings, Modifier.padding(top = 4.dp))
            }
        }
    }
}

private val AlbumSpace = 12.dp

@Composable
private fun AlbumsPage(vm: Model, padding: PaddingValues, hold: AlbumHold, open: (String) -> Unit, onNew: () -> Unit, onArchived: () -> Unit) {
    val space = PaddingValues(start = AlbumSpace, end = AlbumSpace, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
    val grid = rememberLazyGridState()
    val places = remember { HashMap<String, Rect>() }
    var paper by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var speed by remember { mutableFloatStateOf(0f) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val feel = LocalHapticFeedback.current
    val shown = if (hold.dragging) hold.list else vm.cards
    val pins = vm.cards.count { it.pinned }

    fun lift(entry: AlbumEntry): Boolean {
        val at = places[entry.key] ?: return false
        hold.clear(); hold.bounds = at; hold.entry = entry
        feel.performHapticFeedback(HapticFeedbackType.LongPress)
        return true
    }
    /** The place below the finger. It goes by the finished layout, so albums that are still moving do not confuse it. */
    fun place() {
        val info = grid.layoutInfo; val wide = paper?.size?.width ?: return
        val y = finger.y - info.beforeContentPadding; val column = (finger.x / wide * info.maxSpan).toInt().coerceIn(0, info.maxSpan - 1)
        val key = info.visibleItemsInfo.firstOrNull { it.column == column && y >= it.offset.y && y < it.offset.y + it.size.height }?.key as? String ?: return
        val from = hold.list.indexOfFirst { it.key == hold.entry?.key }; val to = hold.list.indexOfFirst { "a" + it.key == key }
        if (from >= 0 && to >= 0 && to != from) hold.list = moved(hold.list, from, to, pins)
    }
    LaunchedEffect(hold.dragging) { while (hold.dragging) { if (speed != 0f) { grid.scrollBy(speed); place() }; delay(16) } }

    val now by rememberUpdatedState(vm.cards)
    val gesture = Modifier.pointerInput(Unit) {
        var from = Offset.Zero
        holdAndDrag(
            start = { spot ->
                from = spot; finger = spot; speed = 0f
                val here = grid.layoutInfo.visibleItemsInfo.mapTo(HashSet()) { it.key }
                val root = paper?.localToRoot(spot)
                val entry = now.firstOrNull { "a" + it.key in here && root != null && places[it.key]?.contains(root) == true }
                hold.entry == null && entry != null && lift(entry)
            },
            drag = { spot ->
                finger = spot
                if (!hold.dragging && hold.entry != null && (spot - from).getDistance() > 16.dp.toPx()) { hold.list = now; hold.dragging = true }
                if (hold.dragging) {
                    hold.by = spot - from
                    speed = when { spot.y < 150.dp.toPx() -> -14f; spot.y > size.height - 150.dp.toPx() -> 14f; else -> 0f }
                    place()
                }
            },
            end = { speed = 0f; if (hold.dragging) { vm.arrangeAlbums(hold.list); hold.clear() } },
        )
    }
    LazyVerticalGrid(
        GridCells.Adaptive(160.dp), Modifier.fillMaxSize().onGloballyPositioned { paper = it }.then(gesture), grid, space,
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) { PageTitle("Albums", Modifier.weight(1f)); RoundButton(Glyphs.Plus, "New album", onNew, tint = Paint.brand) }
        }
        items(shown, key = { "a" + it.key }) { entry ->
            val at = shown.indexOf(entry)
            AlbumCard(
                entry, Modifier.animateItem().onGloballyPositioned { places[entry.key] = it.boundsInRoot() }, hole = hold.dragging && entry.key == hold.entry?.key,
                onHold = { lift(entry) },
                // Dragging needs a finger that can see, so a screen reader gets words for it.
                actions = listOfNotNull(
                    if (at != 0 && at != pins) CustomAccessibilityAction("Move earlier") { vm.arrangeAlbums(moved(vm.cards, at, at - 1, pins)); true } else null,
                    if (at != pins - 1 && at != shown.lastIndex) CustomAccessibilityAction("Move later") { vm.arrangeAlbums(moved(vm.cards, at, at + 1, pins)); true } else null,
                ),
            ) { if (hold.entry == null) open(entry.route) }
        }
        if (vm.archived.isNotEmpty()) item(key = "archived", span = { GridItemSpan(maxLineSpan) }) { ArchivedRow(vm.archived, onArchived) }
        if (vm.cards.isEmpty() && vm.archived.isEmpty() && vm.loaded) item(span = { GridItemSpan(maxLineSpan) }) { EmptyNote(Glyphs.Album, "No albums yet", "Albums show up when you take or save photos.", PaddingValues()) }
    }
}

/** The way back to archived albums. It stays in sight, so no album seems to be lost. */
@Composable
private fun ArchivedRow(albums: List<AlbumEntry>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Paint.tint).clickable(role = Role.Button, onClick = onClick).heightIn(min = 76.dp).padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(44.dp, 56.dp, 44.dp).forEachIndexed { i, high ->
                val item = albums.getOrNull(when (i) { 1 -> 0; 0 -> 1; else -> 2 })
                Box(Modifier.size(24.dp, high).clip(RoundedCornerShape(8.dp)).background(Paint.onTint.copy(alpha = .16f))) {
                    if (item != null) AsyncImage(Thumb(item.cover), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text("Archived", color = Paint.onTint, fontSize = 17.sp, fontWeight = Strong)
            Text(countText(albums.size, "album") + ", still on this phone", color = Paint.onTint, fontSize = 15.sp)
        }
        Icon(Glyphs.Next, null, Modifier.size(20.dp), Paint.onTint)
    }
}

@Composable
private fun ArchivedPage(vm: Model, padding: PaddingValues, hold: AlbumHold, open: (String) -> Unit, back: () -> Unit) {
    val space = PaddingValues(start = AlbumSpace, end = AlbumSpace, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
    val places = remember { HashMap<String, Rect>() }
    val feel = LocalHapticFeedback.current
    if (vm.archived.isEmpty() && vm.loaded) LaunchedEffect(Unit) { back() }
    LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), contentPadding = space, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) { RoundButton(Glyphs.Back, "Back to Albums", back); PageTitle("Archived", Modifier.padding(start = 4.dp)) }
                Text("These albums stay out of Photos, Videos, Albums and your widgets. Nothing was moved or deleted, and search still finds them.", Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp), Paint.soft, fontSize = 16.sp, lineHeight = 23.sp)
            }
        }
        items(vm.archived, key = { "a" + it.key }) { entry ->
            AlbumCard(entry, Modifier.animateItem().onGloballyPositioned { places[entry.key] = it.boundsInRoot() }, onHold = {
                val at = places[entry.key]
                if (at != null) { hold.clear(); hold.bounds = at; hold.entry = entry; feel.performHapticFeedback(HapticFeedbackType.LongPress) }
                at != null
            }, press = true) { open(entry.route) }
        }
    }
}

/** With [press], the card itself listens for a long press. On the Albums page the whole grid does, because it also drags. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCard(entry: AlbumEntry, modifier: Modifier, hole: Boolean = false, press: Boolean = false, onHold: () -> Boolean, actions: List<CustomAccessibilityAction> = emptyList(), onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    if (hole) {
        val color = Paint.brand
        Column(modifier) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.22f).background(Paint.tint, shape).drawBehind {
                val line = 2.dp.toPx()
                drawRoundRect(color, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(26.dp.toPx()), Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
            })
            Box(Modifier.height(32.dp))
        }
        return
    }
    Column(
        modifier.clip(shape).onSpace { onHold() }
            .then(if (press) Modifier.combinedClickable(role = Role.Button, onLongClickLabel = "What you can do", onLongClick = { onHold() }, onClick = onClick) else Modifier.clickable(role = Role.Button, onClick = onClick))
            .semantics { if (!press) onLongClick("What you can do") { onHold() }; if (actions.isNotEmpty()) customActions = actions },
    ) {
        Box {
            AsyncImage(Thumb(entry.cover), null, Modifier.fillMaxWidth().aspectRatio(1.22f).clip(shape).background(Paint.tint), contentScale = ContentScale.Crop)
            if (entry.pinned) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(34.dp).clip(RoundedCornerShape(17.dp)).background(Paint.bar), Alignment.Center) { Icon(Glyphs.Pin, "Pinned", Modifier.size(18.dp), Paint.brand) }
        }
        AlbumName(entry.name, entry.count)
    }
}

/** Every photo of one album, to choose the one that stands for it. */
@Composable
fun CoverPage(vm: Model, route: String, back: () -> Unit) {
    val entry = vm.cards.firstOrNull { it.route == route }
    val shelf = rememberShelf(vm, "cover:$route", vm.all, vm.favorites) { itemsOf(vm, "album:$route") }
    if (entry == null) { if (vm.loaded) LaunchedEffect(Unit) { back() }; return }
    val deeds = GridDeeds(open = { vm.cover(entry, it); back() }, picked = emptySet(), choosing = false, onPick = {})
    Box(Modifier.fillMaxSize().background(Paint.canvas)) {
        if (shelf != null) MediaGrid(shelf, vm.zone, deeds, screenSpace(top = 84.dp, bottom = 24.dp))
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Paint.canvas).statusBarsPadding().padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Glyphs.Close, "Cancel", back)
            Column(Modifier.padding(start = 6.dp)) {
                Text("Cover for " + entry.name, Modifier.semantics { heading() }, Paint.text, fontSize = 19.sp, fontWeight = Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Tap the photo that should stand for this album.", color = Paint.soft, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.DaysLeft(item: Media) {
    val days = daysLeft(item.expires, System.currentTimeMillis())
    val soon = days <= 3
    Note(countText(days, "day"), Modifier.align(Alignment.BottomStart), fill = if (soon) androidx.compose.ui.graphics.Color(0xFFB3261E) else androidx.compose.ui.graphics.Color.Black.copy(alpha = .76f))
}

@Composable
private fun TrashPage(vm: Model, padding: PaddingValues, deeds: GridDeeds, ask: (String) -> Unit) {
    if (vm.trash.isEmpty()) { if (vm.loaded) EmptyNote(Glyphs.Trash, "Trash is empty", "Photos and videos you delete wait here first, so you can bring them back.", padding); return }
    val shelf = remember(vm.trash) { Shelf(vm.trash, listOf(Section("trash", "", "", vm.trash))) }
    MediaGrid(shelf, vm.zone, deeds, padding, plain = true, handle = false, heads = 1, head = {
        item(key = "top") {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp)) {
                PageTitle("Trash")
                Text(countText(vm.trash.size, "item") + ", " + sizeText(vm.trash.sumOf { it.size }) + ". Each one is deleted for good when its days run out.", Modifier.padding(top = 6.dp, bottom = 16.dp), Paint.soft, fontSize = 16.sp, lineHeight = 23.sp)
                Row(Modifier.padding(bottom = 18.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                    BigButton("Restore all", { ask("restore") }, Modifier.weight(1f).fillMaxHeight(), Kind.Second); BigButton("Empty trash", { ask("empty") }, Modifier.weight(1f).fillMaxHeight(), Kind.Danger)
                }
            }
        }
    })
}

@Composable
private fun SearchPage(vm: Model, padding: PaddingValues, deeds: GridDeeds) {
    LaunchedEffect(vm.query) { delay(120); vm.find(vm.query) }
    val shelf = rememberShelf(vm, "search", vm.found) { vm.found }
    if (vm.query.isBlank() || vm.found.isEmpty()) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = padding) {
            item {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Icon(Glyphs.Lock, null, Modifier.size(18.dp), Paint.soft); Text("Searched on this phone only", color = Paint.soft, fontSize = 15.sp)
                }
            }
            if (vm.query.isNotBlank()) item { EmptyNote(Glyphs.Glass, "Nothing found", "Gallery looks at names, albums and dates. Try fewer words.", PaddingValues()) }
            else {
                item { Text("Try", Modifier.padding(start = 20.dp, top = 12.dp).semantics { heading() }, Paint.text, fontSize = 18.sp, fontWeight = Strong) }
                val ideas = listOf("today", "favorites", "videos " + vm.today.year) + vm.albums.take(4).map { it.name }
                items(ideas) { idea ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { vm.query = idea }.heightIn(min = 52.dp).padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Icon(Glyphs.Glass, null, Modifier.size(20.dp), Paint.brand); Text(idea, color = Paint.text, fontSize = 17.sp)
                    }
                }
            }
        }
    } else if (shelf != null) MediaGrid(shelf, vm.zone, deeds, padding, heads = 1, head = {
        item(key = "note") {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Icon(Glyphs.Lock, null, Modifier.size(18.dp), Paint.soft); Text(countText(vm.found.size, "item") + ". Searched on this phone only", color = Paint.soft, fontSize = 15.sp)
            }
        }
    })
}

/** Names that Android accepts as a folder. */
fun albumName(text: String): String? = text.trim().trim('.').takeIf { it.isNotEmpty() && it.length <= 60 && it.none { c -> c in "/\\:*?\"<>|" || c.isISOControl() } }

@Composable
fun NameDialog(onClose: () -> Unit, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val good = albumName(name)
    AlertDialog(
        onClose, { WordButton("Choose photos", { good?.let(onDone) }, color = if (good != null) Paint.brand else Paint.soft) }, dismissButton = { WordButton("Cancel", onClose) },
        title = { Text("New album") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("Name") }, singleLine = true, isError = name.isNotBlank() && good == null, supportingText = { if (name.isNotBlank() && good == null) Text("Leave out signs like / : * ?") })
                Text("An album needs at least one photo, so you choose those next.", fontSize = 15.sp, lineHeight = 22.sp)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumSheet(vm: Model, items: List<Media>, onClose: () -> Unit) {
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        var name by rememberSaveable { mutableStateOf("") }
        val good = albumName(name)
        AlertDialog(
            onClose, { WordButton("Move", { good?.let { vm.moveToAlbum(items, "Pictures/$it/", it); onClose() } }, color = if (good != null) Paint.brand else Paint.soft) },
            dismissButton = { WordButton("Cancel", onClose) }, title = { Text("New album") },
            text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text("Name") }, singleLine = true, isError = name.isNotBlank() && good == null) },
        )
        return
    }
    val albums = vm.albums.filter { a -> canHold(a.cover.folder) && items.any { it.albumId != a.id } }
    ModalBottomSheet(onClose, containerColor = Paint.sheet) {
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp)) {
                    PageTitle("Move " + countText(items.size, "item") + " to an album")
                    Text("Android asks you before anything moves.", Modifier.padding(top = 4.dp), Paint.soft, fontSize = 16.sp)
                }
            }
            item { AlbumRow("New album", null, null) { naming = true } }
            items(albums, key = { it.id }) { a -> AlbumRow(a.name, a.cover, a.count) { vm.moveToAlbum(items, a.cover.folder, a.name); onClose() } }
        }
    }
}

@Composable
private fun AlbumRow(name: String, cover: Media?, count: Int?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        val shape = RoundedCornerShape(16.dp)
        if (cover != null) AsyncImage(Thumb(cover), null, Modifier.size(56.dp).clip(shape), contentScale = ContentScale.Crop)
        else Box(Modifier.size(56.dp).clip(shape).background(Paint.tint), Alignment.Center) { Icon(Glyphs.Plus, null, Modifier.size(26.dp), Paint.onTint) }
        Column { Text(name, color = Paint.text, fontSize = 17.sp, fontWeight = Strong); if (count != null) Text(countText(count, "item"), color = Paint.soft, fontSize = 15.sp) }
    }
}

/** Finds the photo again after the app was closed by Android, even when the library is still loading. */
@Composable
fun ViewerFor(vm: Model, part: List<String>, go: (String) -> Unit, back: () -> Unit) {
    val source = part.getOrElse(1) { "photos" }
    val id = part.getOrNull(2)?.toLongOrNull()
    val video = part.getOrNull(3) == "v"
    val items = remember(vm.photos, vm.videos, vm.found, vm.favorites, source) { itemsOf(vm, source) }
    val share = rememberShare(vm)
    var moving by remember { mutableStateOf<Media?>(null) }
    // Items can leave the list while the viewer is open. The first one that was shown only matters at the start.
    var seen by rememberSaveable { mutableStateOf(false) }
    val start = items.firstOrNull { it.id == id && it.video == video }
    if (start == null && !seen) {
        if (vm.loaded) LaunchedEffect(Unit) { back() } else Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (items.isEmpty()) { LaunchedEffect(Unit) { back() }; return }
    LaunchedEffect(Unit) { seen = true }
    ViewerPage(
        items, start ?: items.first(), vm.zone, vm.today, vm.choices.favorites, back, { go("play|${it.id}") }, vm::favorite,
        { share(listOf(it)) }, { moving = it }, { vm.moveToTrash(listOf(it)) },
    )
    moving?.let { item -> AlbumSheet(vm, listOf(item)) { moving = null } }
}

@Composable
fun PlayFor(vm: Model, part: List<String>, back: () -> Unit) {
    val id = part.getOrNull(1)?.toLongOrNull()
    val item = remember(vm.all, id) { vm.all.firstOrNull { it.video && it.id == id } }
    if (item == null) { if (vm.loaded) LaunchedEffect(Unit) { back() }; return }
    val share = rememberShare(vm)
    PlayerPage(
        item.uri, item.name.substringBeforeLast('.'), dayTitle(item, vm.zone, vm.today) + ", " + clock(item, vm.zone), vm.choices, vm.store::change, back,
        { share(listOf(item)) }, { vm.moveToTrash(listOf(item)) },
        { picture, at ->
            val name = item.name.substringBeforeLast('.') + "_" + lengthText(at).replace(':', '-') + ".jpg"
            vm.say(if (picture != null && vm.library.savePicture(picture, name)) "Saved in the Gallery album" else "This frame could not be saved")
        },
    )
}
