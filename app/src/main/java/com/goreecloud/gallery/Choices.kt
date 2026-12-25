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
    val favorites: Set<String> = emptySet(),
) {
    fun toFile(): String = JSONObject()
        .put("app", FILE_KIND).put("format", 1)
        .put("look", look.name).put("videosInPhotos", videosInPhotos)
        .put("repeatVideos", repeatVideos).put("soundOn", soundOn)
        .put("hiddenAlbums", JSONArray(hiddenAlbums.sorted()))
        .put("favorites", JSONArray(favorites.sorted()))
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
        )
    }

    companion object { const val FILE_KIND = "goreecloud-gallery-settings" }
}

private fun JSONArray?.strings(): Set<String> =
    if (this == null) emptySet() else (0 until length()).mapTo(HashSet()) { getString(it) }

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
            .putStringSet("favorites", now.favorites)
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
        favorites = saved.getStringSet("favorites", null)?.toSet() ?: emptySet(),
    )
}
