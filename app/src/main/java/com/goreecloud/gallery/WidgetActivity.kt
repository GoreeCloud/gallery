// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect

/** The page that opens when someone adds a widget or changes it later. */
class WidgetActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0) ?: 0
        // Until the person says yes, the answer is no, and the home screen adds nothing.
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val piece = if (id == 0) null else Widgets.pieceOf(this, id)
        if (piece == null) { finish(); return }
        val gallery = application as GalleryApp
        val again = getSharedPreferences("widgets", MODE_PRIVATE).contains("$id.covered")
        setContent {
            val dark = isDark(gallery.choices.now.look)
            SideEffect { systemBars(dark) }
            GalleryTheme(dark) {
                Adding(gallery, piece, id, again, { finish() }) { choice ->
                    Widgets.change(this, id) { choice }
                    setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    sendBroadcast(Intent(this, Widgets.provider(piece)).setAction(Widgets.DRAW).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    finish()
                }
            }
        }
    }
}

/** What the page needs to know about the photos on this phone. */
private class Known(val access: Access, val albums: List<Album>, val shownAlbums: Int, val hearts: Int)

@Composable
private fun Adding(gallery: GalleryApp, piece: Piece, id: Int, again: Boolean, onClose: () -> Unit, onDone: (WidgetChoice) -> Unit) {
    val start = remember { Widgets.choice(gallery, id) }
    var covered by rememberSaveable { mutableStateOf(start.covered) }
    var onlyHearts by rememberSaveable { mutableStateOf(start.onlyFavorites) }
    var album by rememberSaveable { mutableStateOf(start.album) }
    var albumName by rememberSaveable { mutableStateOf(start.albumName) }
    var known by remember { mutableStateOf<Known?>(null) }
    var looks by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { looks++ }
    LifecycleResumeEffect(Unit) { looks++; onPauseOrDispose { } }
    LaunchedEffect(looks) {
        val all = gallery.library.read()
        val c = gallery.choices.now
        val photos = all.filter { !it.video && it.folder !in c.archived }
        val albums = albumsOf(photos)
        if (album == null && piece == Piece.Frame) albums.firstOrNull { it.cover.folder !in c.hiddenAlbums }?.let { album = it.id; albumName = it.name }
        known = Known(gallery.library.access(), albums, albums.count { it.cover.folder !in c.hiddenAlbums }, photos.count { it.mark in c.favorites })
        // Copied photos can have their date only inside.
        var news = false
        gallery.library.findDates(all) { news = true }
        if (news) { Widgets.readAgain(); looks++ }
    }
    val choice = WidgetChoice(covered, onlyHearts, album, albumName, start.step)
    val title = when (piece) { Piece.Day -> "On This Day"; Piece.Frame -> "Album Frame"; Piece.Favorites -> "Favorites" }

    Box(Modifier.fillMaxSize().background(Paint.canvas)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 112.dp)) {
            item(key = "top") {
                Box(Modifier.fillMaxWidth().background(Brush.linearGradient(if (isSystemInDarkTheme()) NIGHT else DAY)).statusBarsPadding().padding(top = 62.dp, bottom = 56.dp), Alignment.Center) {
                    Preview(gallery, piece, id, choice, looks)
                }
            }
            item(key = "title") {
                Column(Modifier.fillMaxWidth().offset(y = (-36).dp).clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).background(Paint.canvas).padding(start = 24.dp, end = 24.dp, top = 24.dp)) {
                    Text(title, Modifier.semantics { heading() }, Paint.text, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.5).sp)
                    Text("Anyone who looks at your home screen can see this widget.", Modifier.padding(top = 6.dp), Paint.soft, fontSize = 16.sp, lineHeight = 23.sp)
                }
            }
            item(key = "cover") {
                Column(Modifier.offset(y = (-28).dp)) {
                    Group(null) {
                        ChoiceRow("Cover it until I tap", "Covers itself again after a minute or two", covered) { covered = true }
                        ChoiceRow("Always show photos", "Good for a phone that only you use", !covered) { covered = false }
                    }
                    val facts = known
                    if (facts?.access == Access.None) {
                        Text("Gallery can’t see your photos yet.", Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp), Paint.text, fontSize = 17.sp, fontWeight = FontWeight(600))
                        BigButton("Allow photos", { permission.launch(Library.wanted()) }, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), Kind.Second)
                    } else if (piece == Piece.Day) Group("Photos that may appear") {
                        ChoiceRow("The albums in Photos", if (facts == null) " " else "${facts.shownAlbums} of ${countText(facts.albums.size, "album")}", !onlyHearts) { onlyHearts = false }
                        ChoiceRow("Only my favorites", if (facts == null) " " else countText(facts.hearts, "photo"), onlyHearts) { onlyHearts = true }
                    } else if (piece == Piece.Frame) Group("Album") {
                        if (facts != null && facts.albums.isEmpty()) Text("There are no albums with photos yet.", Modifier.padding(vertical = 14.dp), Paint.soft, fontSize = 16.sp)
                    }
                }
            }
            if (piece == Piece.Frame) items(known?.albums.orEmpty(), key = { it.id }) { one ->
                Box(Modifier.offset(y = (-28).dp).padding(horizontal = 20.dp)) { ChoiceRow(one.name, countText(one.count, "photo"), album == one.id) { album = one.id; albumName = one.name } }
            }
        }
        RoundButton(Glyphs.Close, "Cancel", onClose, Modifier.statusBarsPadding().padding(12.dp), fill = Paint.bar)
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(0f to Paint.canvas.copy(alpha = 0f), .2f to Paint.canvas, 1f to Paint.canvas))
                .navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 20.dp), Alignment.Center,
        ) { BigButton(if (again) "Save" else "Add to home screen", { onDone(choice) }, Modifier.widthIn(max = 520.dp).fillMaxWidth()) }
    }
}

private val DAY = listOf(Color(0xFFC9D3E8), Color(0xFFDCDDEB), Color(0xFFEADDDC))
private val NIGHT = listOf(Color(0xFF10131F), Color(0xFF1D2030), Color(0xFF2B2230))

/** The real widget with real choices, drawn the way the home screen draws it. Taps on it do nothing here. */
@Composable
private fun Preview(gallery: GalleryApp, piece: Piece, id: Int, choice: WidgetChoice, looks: Int) {
    var views by remember { mutableStateOf<RemoteViews?>(null) }
    val dark = isSystemInDarkTheme()
    LaunchedEffect(choice, looks, dark) { runCatching { views = Widgets.views(gallery, piece, choice, id, listOf(Widgets.USUAL), !choice.covered) } }
    Box(Modifier.size(Widgets.USUAL.width.dp, Widgets.USUAL.height.dp).clearAndSetSemantics { contentDescription = "Preview of the widget" }) {
        AndroidView(::FrameLayout, Modifier.fillMaxSize()) { frame ->
            val now = views
            if (now != null && frame.tag !== now) { frame.tag = now; frame.removeAllViews(); frame.addView(now.apply(frame.context.applicationContext, frame)) }
        }
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } })
    }
}
