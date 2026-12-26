// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What kinds of files the other app wants. */
data class Want(val photos: Boolean, val videos: Boolean, val many: Boolean)

fun wantOf(types: List<String>, many: Boolean): Want {
    val asked = types.filter { it.isNotBlank() }
    val any = asked.isEmpty() || asked.any { it == "*/*" }
    return Want(any || asked.any { it.startsWith("image/") || it.contains("/image") }, any || asked.any { it.startsWith("video/") || it.contains("/video") }, many)
}

/** Lets another app ask for photos. It gets only what the person chooses, and only to look at. */
class PickActivity : ComponentActivity() {
    private val vm: Model by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val asked = listOfNotNull(intent.type) + intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES).orEmpty()
        val want = wantOf(asked.ifEmpty { listOf(intent.data?.toString().orEmpty()) }, intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
        val asker = callingPackage?.let { name ->
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(name, 0)).toString().take(40) }.getOrNull()
        } ?: "the other app"
        setContent {
            val dark = isDark(vm.choices.look)
            SideEffect { systemBars(dark) }
            GalleryTheme(dark) { Picker(want, asker) }
        }
    }

    private fun give(items: List<Media>) {
        val uris = items.map { if (Library.hidesPlace) MediaStore.getRedactedUri(contentResolver, it.uri) ?: it.uri else it.uri }
        val back = Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).setDataAndType(uris.first(), items.first().mime.ifEmpty { null })
        back.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        setResult(RESULT_OK, back)
        finish()
    }

    @Composable
    private fun Picker(want: Want, asker: String) {
        val access = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refresh() }
        LaunchedEffect(Unit) { vm.refresh() }
        val first = if (want.photos) "Photos" else "Videos"
        var tab by rememberSaveable { mutableStateOf(first) }
        var album by rememberSaveable { mutableStateOf<Long?>(null) }
        var searching by rememberSaveable { mutableStateOf(false) }
        val tabs = Tabs.filter { (name, _) -> name == "Albums" || (name == "Photos" && want.photos) || (name == "Videos" && want.videos) }
        fun fits(m: Media) = if (m.video) want.videos else want.photos
        BackHandler(searching || album != null) { if (searching) { searching = false; vm.query = "" } else album = null }
        val page = when { searching -> "search"; album != null -> "album:$album"; else -> tab }
        val shelf = rememberShelf(vm, "pick:$page", vm.all, if (searching) vm.found else null) {
            when {
                searching -> vm.found.filter(::fits)
                album != null -> vm.all.filter { it.albumId == album && fits(it) }
                tab == "Videos" -> vm.all.filter { it.video && it.folder !in vm.choices.archived }
                else -> vm.all.filter { !it.video && it.folder !in vm.choices.archived }
            }
        }
        if (searching) LaunchedEffect(vm.query) { kotlinx.coroutines.delay(120); vm.find(vm.query) }
        val deeds = GridDeeds(
            open = { give(listOf(it)) }, picked = vm.pickedKeys, choosing = want.many, number = { m -> vm.picked.indexOfFirst { it.same(m) } + 1 },
            onPick = { vm.pick(it) }, onHold = if (want.many) ({ m -> vm.pick(m) }) else null,
        )
        Box(Modifier.fillMaxSize().background(Paint.canvas)) {
            val space = screenSpace(top = 152.dp, bottom = if (vm.picked.isEmpty()) BottomBarSpace else 172.dp)
            when {
                vm.access == Access.None -> Column(Modifier.align(Alignment.Center).padding(28.dp)) {
                    Text("Gallery can’t see your photos yet", color = Paint.text, fontSize = 22.sp, fontWeight = Strong)
                    BigButton("Allow photos and videos", { access.launch(Library.wanted()) }, Modifier.padding(top = 16.dp).fillMaxWidth())
                }
                tab == "Albums" && album == null && !searching -> androidx.compose.foundation.lazy.LazyColumn(contentPadding = space) {
                    val albums = albumsOf(vm.all.filter { fits(it) && it.folder !in vm.choices.archived })
                    items(albums.size) { i -> val a = albums[i]; Box(Modifier.padding(horizontal = 20.dp)) { SettingRow(a.name, countText(a.count, "item"), Glyphs.Album) { album = a.id } } }
                }
                shelf != null && shelf.items.isEmpty() && vm.loaded -> EmptyNote(Glyphs.Photo, "Nothing to choose here", "Try another tab or search.", space)
                shelf != null -> MediaGrid(shelf, vm.zone, deeds, space)
            }
            Column(Modifier.align(Alignment.TopCenter).background(Paint.canvas).statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(Glyphs.Close, "Cancel", { finish() })
                    Column(Modifier.padding(start = 6.dp)) {
                        Text((if (want.photos) "Photos" else "Videos") + " for " + asker, color = Paint.text, fontSize = 19.sp, fontWeight = Strong, maxLines = 1)
                        Text(asker.replaceFirstChar { it.uppercase() } + " gets only what you choose.", color = Paint.soft, fontSize = 14.sp)
                    }
                }
                if (searching) SearchField(vm.query, { vm.query = it }, { searching = false; vm.query = "" }) else SearchBar(onSearch = { vm.query = ""; searching = true }, onSettings = null)
            }
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (vm.picked.isNotEmpty()) BigButton("Add " + countText(vm.picked.size, "item"), { give(vm.picked) }, Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(bottom = 10.dp))
                MainBar(tab, { tab = it; album = null; searching = false }, tabs = tabs)
            }
        }
    }
}
