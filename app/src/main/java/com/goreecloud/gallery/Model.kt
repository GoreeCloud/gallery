// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.app.Application
import android.content.IntentSender
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** A question that only Android may ask, and what to do after a yes. */
class Question(val sender: IntentSender, val yes: suspend () -> String)

class Model(app: Application) : AndroidViewModel(app) {
    private val gallery = app as GalleryApp
    val library = gallery.library
    val store = gallery.choices
    val screenshots = gallery.screenshots
    val choices get() = store.now

    var access by mutableStateOf(library.access()); private set
    var loaded by mutableStateOf(false); private set
    var all by mutableStateOf<List<Media>>(emptyList()); private set
    var trash by mutableStateOf<List<Media>>(emptyList()); private set
    var today: LocalDate by mutableStateOf(LocalDate.now()); private set
    var zone: ZoneId by mutableStateOf(ZoneId.systemDefault()); private set

    val videos by derivedStateOf { all.filter { it.video } }
    val albums by derivedStateOf { albumsOf(all) }
    val photos by derivedStateOf {
        val hidden = choices.hiddenAlbums
        all.filter { (!it.video || choices.videosInPhotos) && it.folder !in hidden }
    }
    val favorites by derivedStateOf { val marks = choices.favorites; all.filter { it.mark in marks } }

    var query by mutableStateOf("")
    var found by mutableStateOf<List<Media>>(emptyList()); private set

    /** Items the person picked, in the order they picked them. */
    var picked by mutableStateOf<List<Media>>(emptyList())
    /** A new album that waits for its first photos. */
    var newAlbum by mutableStateOf<String?>(null)

    private val questionQueue = Channel<Question>(Channel.BUFFERED)
    val questions = questionQueue.receiveAsFlow()
    private val messageQueue = Channel<String>(Channel.BUFFERED)
    val messages = messageQueue.receiveAsFlow()

    init {
        viewModelScope.launch {
            library.changes().onStart { emit(Unit) }.collectLatest {
                // Many changes often come at once, for example while photos are copied.
                if (loaded) delay(400)
                load()
            }
        }
    }

    fun refresh() { viewModelScope.launch { load() } }

    private suspend fun load() {
        access = library.access()
        today = LocalDate.now(); zone = ZoneId.systemDefault()
        if (access != Access.None && !loaded && all.isEmpty()) {
            all = library.read(limit = 120)
        }
        all = library.read()
        trash = library.read(trash = true)
        loaded = access != Access.None
        val here = (all + trash).mapTo(HashSet()) { it.id to it.video }
        picked = picked.filter { (it.id to it.video) in here }
        find(query)
        if (library.findDates(all)) { all = library.read(); find(query) }
    }

    suspend fun find(text: String) {
        query = text
        val items = all; val marks = choices.favorites; val day = today; val place = zone
        found = withContext(Dispatchers.Default) { search(text, items, marks, day, place) }
    }

    fun pick(item: Media) {
        picked = if (picked.any { it.same(item) }) picked.filterNot { it.same(item) } else picked + item
    }

    fun favorite(item: Media) = store.change {
        it.copy(favorites = if (item.mark in it.favorites) it.favorites - item.mark else it.favorites + item.mark)
    }

    fun say(text: String) { messageQueue.trySend(text) }

    fun moveToTrash(items: List<Media>) = ask(library.askTrash(items, true)) { "Moved " + countText(items.size, "item") + " to Trash" }

    fun restore(items: List<Media>) = ask(library.askTrash(items, false)) { "Restored " + countText(items.size, "item") }

    fun delete(items: List<Media>) = ask(library.askDelete(items)) { "Deleted " + countText(items.size, "item") + " for good" }

    fun moveToAlbum(items: List<Media>, folder: String, name: String) = ask(library.askWrite(items)) {
        val moved = library.moveTo(items, folder)
        if (moved == items.size) "Moved " + countText(moved, "item") + " to " + name
        else "Moved $moved of ${items.size} to $name. The others are where they were."
    }

    private fun ask(sender: IntentSender, yes: suspend () -> String) {
        questionQueue.trySend(Question(sender) { picked = emptyList(); newAlbum = null; yes().also { load() } })
    }

    fun answer(question: Question, ok: Boolean) {
        if (ok) viewModelScope.launch { say(question.yes()) } else say("Nothing was changed")
    }
}

fun Media.same(other: Media) = id == other.id && video == other.video

/** Folders that are usually full of things nobody wants between their photos. */
fun startHidden(albums: List<Album>): Set<String> = albums.map { it.cover.folder }
    .filter { folder -> listOf("screenshot", "download", "receipt", "document").any { it in folder.lowercase() } }.toSet()
