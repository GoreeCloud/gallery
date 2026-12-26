// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

enum class Look { Phone, Light, Dark }

/** What the person chose. It stays on this phone. */
data class Choices(
    val setupDone: Boolean = false,
    val tip: Int = 0,
    val look: Look = Look.Phone,
    val videosInPhotos: Boolean = false,
    val hiddenAlbums: Set<String> = emptySet(),
    val repeatVideos: Boolean = false,
    val soundOn: Boolean = true,
    /** In the order in which the hearts were given. */
    val favorites: Set<String> = emptySet(),
    /** Folders that stay out of Photos, Videos, Albums and widgets. */
    val archived: Set<String> = emptySet(),
    /** Folders at the top of Albums, in their order. */
    val pinned: Set<String> = emptySet(),
    /** The order that the person made by dragging. Empty until the first drag. */
    val albumOrder: List<String> = emptyList(),
    /** Folder and the mark of the photo that stands for it. */
    val covers: Map<String, String> = emptyMap(),
) {
    fun toFile(): String = JSONObject()
        .put("app", FILE_KIND).put("format", 1)
        .put("look", look.name).put("videosInPhotos", videosInPhotos)
        .put("repeatVideos", repeatVideos).put("soundOn", soundOn)
        .put("hiddenAlbums", JSONArray(hiddenAlbums.sorted()))
        .put("favorites", JSONArray(favorites.toList()))
        .put("archived", JSONArray(archived.toList())).put("pinned", JSONArray(pinned.toList()))
        .put("albumOrder", JSONArray(albumOrder)).put("covers", JSONObject(covers))
        .toString(2)

    /** Takes over settings from a file. Throws when the file is not one of ours. */
    fun withFile(text: String): Choices {
        val file = JSONObject(text)
        require(file.optString("app") == FILE_KIND && file.optInt("format") == 1) { "Not a Gallery settings file" }
        return copy(
            look = Look.entries.firstOrNull { it.name == file.optString("look") } ?: look,
            videosInPhotos = file.optBoolean("videosInPhotos", videosInPhotos),
            repeatVideos = file.optBoolean("repeatVideos", repeatVideos),
            soundOn = file.optBoolean("soundOn", soundOn),
            hiddenAlbums = file.optJSONArray("hiddenAlbums").strings(),
            favorites = favorites + file.optJSONArray("favorites").strings(),
            // Files from before 0.3.0 say nothing about these, so nothing changes then.
            archived = file.optJSONArray("archived")?.strings() ?: archived,
            pinned = file.optJSONArray("pinned")?.strings() ?: pinned,
            albumOrder = file.optJSONArray("albumOrder")?.strings()?.toList() ?: albumOrder,
            covers = file.optJSONObject("covers")?.pairs() ?: covers,
        )
    }

    companion object { const val FILE_KIND = "goreecloud-gallery-settings" }
}

/** A favorite that got a new place keeps its turn in the order. */
fun renamed(favorites: Set<String>, moved: Map<String, String>): Set<String> = favorites.mapTo(LinkedHashSet()) { moved[it] ?: it }

private fun JSONArray?.strings(): Set<String> =
    if (this == null) emptySet() else (0 until length()).mapTo(LinkedHashSet()) { getString(it) }

private fun JSONObject.pairs(): Map<String, String> = keys().asSequence().associateWith { getString(it) }

class ChoiceStore(context: Context) {
    private val saved: SharedPreferences = context.getSharedPreferences("choices", Context.MODE_PRIVATE)

    var now by mutableStateOf(load())
        private set

    fun change(edit: (Choices) -> Choices) {
        now = edit(now)
        saved.edit()
            .putBoolean("setupDone", now.setupDone).putInt("tip", now.tip).putString("look", now.look.name)
            .putBoolean("videosInPhotos", now.videosInPhotos).putStringSet("hiddenAlbums", now.hiddenAlbums)
            .putBoolean("repeatVideos", now.repeatVideos).putBoolean("soundOn", now.soundOn)
            .putString("hearts", JSONArray(now.favorites.toList()).toString()).remove("favorites")
            .putString("archived", JSONArray(now.archived.toList()).toString()).putString("pinned", JSONArray(now.pinned.toList()).toString())
            .putString("albumOrder", JSONArray(now.albumOrder).toString()).putString("covers", JSONObject(now.covers).toString())
            .apply()
    }

    private fun load() = Choices(
        setupDone = saved.getBoolean("setupDone", false),
        tip = saved.getInt("tip", 0),
        look = Look.entries.firstOrNull { it.name == saved.getString("look", null) } ?: Look.Phone,
        videosInPhotos = saved.getBoolean("videosInPhotos", false),
        hiddenAlbums = saved.getStringSet("hiddenAlbums", null)?.toSet() ?: emptySet(),
        repeatVideos = saved.getBoolean("repeatVideos", false),
        soundOn = saved.getBoolean("soundOn", true),
        // Before 0.2.0 the hearts were kept without an order.
        favorites = saved.getString("hearts", null)?.let { text -> runCatching { JSONArray(text).strings() }.getOrNull() }
            ?: saved.getStringSet("favorites", null)?.toSet() ?: emptySet(),
        archived = list("archived"), pinned = list("pinned"), albumOrder = list("albumOrder").toList(),
        covers = saved.getString("covers", null)?.let { text -> runCatching { JSONObject(text).pairs() }.getOrNull() } ?: emptyMap(),
    )

    private fun list(name: String): Set<String> = saved.getString(name, null)?.let { text -> runCatching { JSONArray(text).strings() }.getOrNull() } ?: emptySet()
}
