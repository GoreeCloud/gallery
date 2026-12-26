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

/** Something Gallery says at the bottom of the screen, with a way back when there is one. */
class Message(val text: String, val action: String? = null, val act: () -> Unit = {})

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
    /** Every album that is not archived, in the order of the Albums page. */
    var albums by mutableStateOf<List<Album>>(emptyList(), referentialEqualityPolicy()); private set
    /** The same albums as cards, together with the favorites. */
    var cards by mutableStateOf<List<AlbumEntry>>(emptyList(), referentialEqualityPolicy()); private set
    var archived by mutableStateOf<List<AlbumEntry>>(emptyList(), referentialEqualityPolicy()); private set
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
    private val messageQueue = Channel<Message>(Channel.BUFFERED)
    val messages = messageQueue.receiveAsFlow()

    private val again = Channel<Unit>(Channel.CONFLATED)
    private var dating: Job? = null

    init {
        viewModelScope.launch {
            // Many changes often come at once, for example while photos are copied. One reading covers all of them.
            merge(library.changes(), again.receiveAsFlow()).onStart { emit(Unit) }.conflate().collect { load(); delay(400) }
        }
        viewModelScope.launch {
            snapshotFlow { choices.run { listOf(hiddenAlbums, videosInPhotos, favorites.toList(), archived, pinned.toList(), albumOrder, covers) } }.drop(1).collect { arrange() }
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

    private class Order(val albums: List<Album>, val cards: List<AlbumEntry>, val archived: List<AlbumEntry>, val photos: Shelf, val videos: Shelf, val favorites: List<Media>)

    private suspend fun arrange(next: List<Media>? = null) = order.withLock {
        val items = next ?: all
        val c = choices; val day = today; val place = zone
        val made = withContext(Dispatchers.Default) {
            val hearts = items.filter { it.mark in c.favorites }
            val used = HashSet<String>()
            // The same folder can exist on the phone and on an SD card. Then the second one gets a name of its own here.
            fun entry(a: Album) = a.cover.folder.let { folder -> AlbumEntry(if (used.add(folder)) folder else "$folder|${a.id}", a.id.toString(), a.name, a.cover, a.count, folder in c.pinned) }
            val every = albumsOf(items).map { withCover(it, c.covers[it.cover.folder], items) }
            val (away, here) = every.partition { it.cover.folder in c.archived }
            val entries = LinkedHashMap<String, AlbumEntry>(); val real = HashMap<String, Album>()
            if (hearts.isNotEmpty()) entries[FAVORITES] = AlbumEntry(FAVORITES, FAVORITES, "Favorites", hearts.firstOrNull { it.mark == c.covers[FAVORITES] } ?: hearts.first(), hearts.size, FAVORITES in c.pinned)
            here.forEach { a -> entry(a).let { entries[it.key] = it; real[it.key] = a } }
            val turn = orderOf(entries.keys.toList(), c.pinned, c.albumOrder)
            Order(
                turn.mapNotNull { real[it] }, turn.mapNotNull { entries[it] }, away.map(::entry),
                shelfOf(items.filter { (!it.video || c.videosInPhotos) && it.folder !in c.hiddenAlbums && it.folder !in c.archived }, day, place).also { it.blocks(3, false) },
                shelfOf(items.filter { it.video && it.folder !in c.archived }, day, place), hearts,
            )
        }
        all = items; albums = made.albums; cards = made.cards; archived = made.archived; photoShelf = made.photos; videoShelf = made.videos; favorites = made.favorites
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

    fun say(text: String, action: String? = null, act: () -> Unit = {}) { messageQueue.trySend(Message(text, action, act)) }

    // ---- Albums

    fun itemsIn(entry: AlbumEntry): List<Media> = if (entry.key == FAVORITES) favorites else entry.route.toLongOrNull().let { id -> all.filter { it.albumId == id } }

    fun pin(entry: AlbumEntry) { val key = entry.folder ?: entry.key; store.change { it.copy(pinned = if (key in it.pinned) it.pinned - key else it.pinned + key) } }

    fun arrangeAlbums(shown: List<AlbumEntry>) = store.change { c -> afterDrag(c, shown.map { it.folder ?: it.key }.distinct()) }

    /** Nothing is moved or deleted, so the way back is only a tap. */
    fun archive(entry: AlbumEntry) {
        val folder = entry.folder ?: return
        val before = store.now
        store.change { it.copy(archived = it.archived + folder, pinned = it.pinned - folder) }
        say("${entry.name} is archived", "Undo") { store.change { it.copy(archived = it.archived - folder, pinned = if (folder in before.pinned) before.pinned else it.pinned) } }
    }

    fun bringBack(entry: AlbumEntry) { val folder = entry.folder ?: return; store.change { it.copy(archived = it.archived - folder) }; say("${entry.name} is back in Albums") }

    /** The newest photo stands for an album by itself. Choosing it again gives that back. */
    fun cover(entry: AlbumEntry, item: Media) {
        val key = entry.folder ?: entry.key
        val newest = itemsIn(entry).firstOrNull()?.same(item) == true
        store.change { it.copy(covers = if (newest) it.covers - key else it.covers + (key to item.mark)) }
        say(if (newest) "${entry.name} shows its newest photo" else "${entry.name} has a new cover")
    }

    fun nameTaken(entry: AlbumEntry, name: String): Boolean {
        val target = folderFor(entry.folder ?: return true, name)
        return all.any { it.folder.equals(target, true) } || trash.any { it.folder.equals(target, true) }
    }

    /** The folder gets the new name. Pins, order, cover, hearts and widgets go along once everything has moved. */
    fun rename(entry: AlbumEntry, name: String) {
        val old = entry.folder ?: return
        val items = itemsIn(entry); val target = folderFor(old, name)
        val marks = HashMap<String, String>()
        ask(items, library::askWrite, { part ->
            val moved = library.moveTo(part, target)
            moved.forEach { (item, mark) -> marks[item.mark] = mark }
            if (marks.size >= items.size) {
                store.change { carried(it, old, target, marks) }
                val id = moved.keys.firstOrNull()?.let { library.albumIdOf(it) }
                if (id != null) Widgets.albumRenamed(getApplication(), entry.route.toLong(), id, name)
            } else store.change { it.copy(favorites = renamed(it.favorites, moved.entries.associate { m -> m.key.mark to m.value })) }
            moved.size
        }) { done, count -> if (done == count) "Renamed to $name" else amount(done, count, "Moved", "to $name") }
    }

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
