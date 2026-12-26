// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
    CompositionLocalProvider(LocalSpots provides spots) { Box(Modifier.fillMaxSize()) {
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
            page == "Albums" -> AlbumsPage(vm, padding, { go("album|$it") }, { dialog = "new" })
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
            else -> MainBar(if (page == "album") "Albums" else page, onTab, bottom)
        }

        val tip = vm.choices.tip
        if (page == "Photos" && !none && vm.loaded && !choosing && tip in 1..3) TipCard(
            tip, spots, { vm.store.change { it.copy(tip = if (tip == 3) 0 else tip + 1) } }, { vm.store.change { it.copy(tip = 0) } },
        )
    } }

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
    source == "dayhearts" -> onThisDay(vm.favorites, vm.choices.favorites, vm.today, vm.zone).flatMap { it.photos }
    source == "hearts" -> heartsFirst(vm.favorites, vm.choices.favorites)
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
            Text(
                if (vm.picked.isEmpty()) "Choose photos" else "%,d selected".format(vm.picked.size) + ", " + sizeText(vm.picked.sumOf { it.size }),
                Modifier.weight(1f), Paint.text, fontSize = 16.sp, fontWeight = Strong,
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

@Composable
private fun AlbumsPage(vm: Model, padding: PaddingValues, open: (String) -> Unit, onNew: () -> Unit) {
    val space = PaddingValues(start = 12.dp, end = 12.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
    LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), contentPadding = space, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) { PageTitle("Albums", Modifier.weight(1f)); RoundButton(Glyphs.Plus, "New album", onNew, tint = Paint.brand) }
        }
        if (vm.favorites.isNotEmpty()) item(key = "favorites") { AlbumCard("Favorites", vm.favorites.first(), vm.favorites.size) { open("favorites") } }
        items(vm.albums, key = { it.id }) { album -> AlbumCard(album.name, album.cover, album.count) { open(album.id.toString()) } }
        if (vm.albums.isEmpty() && vm.loaded) item(span = { GridItemSpan(maxLineSpan) }) { EmptyNote(Glyphs.Album, "No albums yet", "Albums show up when you take or save photos.", PaddingValues()) }
    }
}

@Composable
private fun AlbumCard(name: String, cover: Media, count: Int, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(26.dp)).clickable(role = Role.Button, onClick = onClick)) {
        AsyncImage(Thumb(cover), null, Modifier.fillMaxWidth().aspectRatio(1.22f).clip(RoundedCornerShape(26.dp)).background(Paint.tint), contentScale = ContentScale.Crop)
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), Paint.text, fontSize = 16.sp, fontWeight = Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("%,d".format(count), color = Paint.soft, fontSize = 14.sp)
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

/** Android only lets photos and videos live in these places. */
fun canHold(folder: String): Boolean = folder.startsWith("DCIM/") || folder.startsWith("Pictures/")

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
    val item = vm.videos.firstOrNull { it.id == id }
    if (item == null) { if (vm.loaded) LaunchedEffect(Unit) { back() }; return }
    val share = rememberShare(vm)
    PlayerPage(
        item.uri, item.name.substringBeforeLast('.'), dayTitle(item, vm.zone, vm.today) + ", " + clock(item, vm.zone), vm.choices, vm.store::change, back,
        { share(listOf(item)) }, { vm.moveToTrash(listOf(item)) },
        { picture, at ->
            val name = item.name.substringBeforeLast('.') + "_" + lengthText(at).replace(':', '-') + ".jpg"
            vm.say(if (vm.library.savePicture(picture, name)) "Saved in the Gallery album" else "This frame could not be saved")
        },
    )
}
