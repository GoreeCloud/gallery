// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.app.Application
import android.content.IntentSender
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** A question that only Android may ask, and what to do after a yes. */
class Question(val sender: IntentSender, val yes: suspend () -> Unit, val no: () -> Unit)

class Model(app: Application) : AndroidViewModel(app) {
    private val gallery = app as GalleryApp
    val library = gallery.library
    val store = gallery.choices
    val screenshots = gallery.screenshots
    val choices get() = store.now

    var access by mutableStateOf(library.access()); private set
    var loaded by mutableStateOf(false); private set
    var all by mutableStateOf<List<Media>>(emptyList(), referentialEqualityPolicy()); private set
    var trash by mutableStateOf<List<Media>>(emptyList(), referentialEqualityPolicy()); private set
    var today: LocalDate by mutableStateOf(LocalDate.now()); private set
    var zone: ZoneId by mutableStateOf(ZoneId.systemDefault()); private set

    // Sorting a large library takes a moment, so all of this is worked out away from the screen.
    var albums by mutableStateOf<List<Album>>(emptyList(), referentialEqualityPolicy()); private set
    var photoShelf by mutableStateOf(Shelf.Empty, referentialEqualityPolicy()); private set
    var videoShelf by mutableStateOf(Shelf.Empty, referentialEqualityPolicy()); private set
    var favorites by mutableStateOf<List<Media>>(emptyList(), referentialEqualityPolicy()); private set
    val photos get() = photoShelf.items
    val videos get() = videoShelf.items
    /** The last few pages, so going back finds the same place. */
    private val shelves = object : LinkedHashMap<String, Shelf>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Shelf>?) = size > 8
    }
    private val order = Mutex()

    var query by mutableStateOf("")
    var found by mutableStateOf<List<Media>>(emptyList(), referentialEqualityPolicy()); private set

    /** Items the person picked, in the order they picked them. */
    var picked by mutableStateOf<List<Media>>(emptyList(), referentialEqualityPolicy())
    val pickedKeys: Set<Long> by derivedStateOf(referentialEqualityPolicy()) { picked.mapTo(HashSet()) { it.key } }
    /** A new album that waits for its first photos. */
    var newAlbum by mutableStateOf<String?>(null)

    private val questionQueue = Channel<Question>(Channel.BUFFERED)
    val questions = questionQueue.receiveAsFlow()
    private val messageQueue = Channel<String>(Channel.BUFFERED)
    val messages = messageQueue.receiveAsFlow()

    private val again = Channel<Unit>(Channel.CONFLATED)
    private var dating: Job? = null

    init {
        viewModelScope.launch {
            // Many changes often come at once, for example while photos are copied. One reading covers all of them.
            merge(library.changes(), again.receiveAsFlow()).onStart { emit(Unit) }.conflate().collect { load(); delay(400) }
        }
        viewModelScope.launch {
            snapshotFlow { Triple(choices.hiddenAlbums, choices.videosInPhotos, choices.favorites) }.drop(1).collect { arrange() }
        }
    }

    fun refresh() { again.trySend(Unit) }

    private suspend fun load() {
        val may = library.access()
        today = LocalDate.now(); zone = ZoneId.systemDefault()
        if (may != Access.None && !loaded) arrange(library.read(limit = 120))
        arrange(library.read())
        trash = library.read(trash = true)
        access = may
        loaded = may != Access.None
        if (picked.isNotEmpty()) {
            val here = HashSet<Long>(all.size + trash.size)
            all.mapTo(here) { it.key }; trash.mapTo(here) { it.key }
            picked = picked.filter { it.key in here }
        }
        find(query)
        if (dating?.isActive != true) dating = viewModelScope.launch { library.findDates(all) { again.trySend(Unit) } }
    }

    private class Order(val albums: List<Album>, val photos: Shelf, val videos: Shelf, val favorites: List<Media>)

    private suspend fun arrange(next: List<Media>? = null) = order.withLock {
        val items = next ?: all
        val c = choices; val day = today; val place = zone
        val made = withContext(Dispatchers.Default) {
            Order(
                albumsOf(items),
                shelfOf(items.filter { (!it.video || c.videosInPhotos) && it.folder !in c.hiddenAlbums }, day, place).also { it.blocks(3, false) },
                shelfOf(items.filter { it.video }, day, place), items.filter { it.mark in c.favorites },
            )
        }
        all = items; albums = made.albums; photoShelf = made.photos; videoShelf = made.videos; favorites = made.favorites
    }

    /** A page that was open before comes back at once, so it keeps its place. */
    fun ready(name: String): Shelf? = shelves[name]

    suspend fun make(name: String, items: () -> List<Media>): Shelf {
        val day = today; val place = zone
        return withContext(Dispatchers.Default) { shelfOf(items(), day, place) }.also { shelves[name] = it }
    }

    suspend fun find(text: String) {
        query = text
        val items = all; val marks = choices.favorites; val day = today; val place = zone
        found = withContext(Dispatchers.Default) { search(text, items, marks, day, place) }
    }

    fun pick(item: Media) {
        picked = if (item.key in pickedKeys) picked.filterNot { it.same(item) } else picked + item
    }

    /** Picks all of these, or none of them when all were picked already. */
    fun pickAll(items: List<Media>) {
        val keys = pickedKeys
        val rest = items.filter { it.key !in keys }
        picked = if (rest.isEmpty()) { val drop = items.mapTo(HashSet()) { it.key }; picked.filter { it.key !in drop } } else picked + rest
    }

    fun favorite(item: Media) = store.change {
        it.copy(favorites = if (item.mark in it.favorites) it.favorites - item.mark else it.favorites + item.mark)
    }

    fun say(text: String) { messageQueue.trySend(text) }

    fun moveToTrash(items: List<Media>) = ask(items, { library.askTrash(it, true) }, { it.size }) { done, all -> amount(done, all, "Moved", "to Trash") }

    fun restore(items: List<Media>) = ask(items, { library.askTrash(it, false) }, { it.size }) { done, all -> amount(done, all, "Restored", "") }

    fun delete(items: List<Media>) = ask(items, library::askDelete, { it.size }) { done, all -> amount(done, all, "Deleted", "for good") }

    fun moveToAlbum(items: List<Media>, folder: String, name: String) = ask(items, library::askWrite, { part ->
        val moved = library.moveTo(part, folder)
        // A favorite stays a favorite in its new place.
        val marks = choices.favorites
        val changed = moved.filterKeys { it.mark in marks }
        if (changed.isNotEmpty()) store.change { c -> c.copy(favorites = renamed(c.favorites, changed.entries.associate { it.key.mark to it.value })) }
        moved.size
    }) { done, all -> amount(done, all, "Moved", "to $name") }

    /**
     * Android asks before anything changes, and it takes at most [Library.ONE_QUESTION] items for one question.
     * A larger group is asked about in parts. After a no, the rest stays as it was.
     */
    private fun ask(items: List<Media>, make: (List<Media>) -> IntentSender, act: suspend (List<Media>) -> Int, words: (Int, Int) -> String) {
        if (items.isEmpty()) return
        val parts = ArrayDeque(items.chunked(Library.ONE_QUESTION))
        var done = 0
        fun finish(text: String) { picked = emptyList(); newAlbum = null; say(text); refresh() }
        fun next() {
            viewModelScope.launch {
                val sender = withContext(Dispatchers.IO) { runCatching { make(parts.first()) }.getOrNull() }
                if (sender == null) { finish(if (done == 0) "Android could not do this. Nothing was changed" else words(done, items.size)); return@launch }
                questionQueue.send(Question(sender, yes = {
                    done += act(parts.removeFirst())
                    if (parts.isEmpty()) finish(words(done, items.size)) else next()
                }, no = { if (done == 0) say("Nothing was changed") else finish(words(done, items.size)) }))
            }
        }
        next()
    }

    fun answer(question: Question, ok: Boolean) { if (ok) viewModelScope.launch { question.yes() } else question.no() }
}

/** Such as "Moved 3 items to Trash", or what happened when only a part of it worked. */
fun amount(done: Int, all: Int, did: String, where: String): String =
    (if (done == all) did + " " + countText(done, "item") else "$did %,d of %,d items".format(done, all)) +
        (if (where.isEmpty()) "" else " $where") + if (done == all) "" else ". The others are where they were"

fun Media.same(other: Media) = id == other.id && video == other.video

/** Folders that are usually full of things nobody wants between their photos. */
fun startHidden(albums: List<Album>): Set<String> = albums.map { it.cover.folder }
    .filter { folder -> listOf("screenshot", "download", "receipt", "document").any { it in folder.lowercase() } }.toSet()
