// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.ui.material3.GoreeScreenshotSettings
import com.goreecloud.ui.material3.GoreeScreenshotText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val REPOSITORY = "https://github.com/GoreeCloud/gallery"
/** Security problems of every GoreeCloud app go to Support. Until it runs, this private form takes them. */
const val SECURITY = "https://github.com/GoreeCloud/support/security/advisories/new"

/** Gallery can't go online. This asks another app, usually the browser, to open a page. */
fun openPage(context: Context, address: String): Boolean =
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

fun openAppSettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
}

@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Paint.canvas).safeDrawingPadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            BackHead(title, onBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp), content = content)
        }
    }
}

@Composable
private fun Body(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(horizontal = 20.dp, vertical = 8.dp), Paint.soft, fontSize = 16.sp, lineHeight = 24.sp)

private class Entry(val group: String, val title: String, val detail: String, val icon: ImageVector, val words: String, val go: String, val on: Boolean? = null)

@Composable
fun SettingsPage(name: String, vm: Model, go: (String) -> Unit, onBack: () -> Unit, askAccess: () -> Unit) {
    val context = LocalContext.current
    val c = vm.choices
    when (name) {
        "look" -> Page("Light and dark", onBack) {
            Column(Modifier.selectableGroup()) {
                Group(null) {
                    ChoiceRow("Same as the phone", "Changes when your phone does", c.look == Look.Phone) { vm.store.change { it.copy(look = Look.Phone) } }
                    ChoiceRow("Light", null, c.look == Look.Light) { vm.store.change { it.copy(look = Look.Light) } }
                    ChoiceRow("Dark", null, c.look == Look.Dark) { vm.store.change { it.copy(look = Look.Dark) } }
                }
            }
        }
        "albums" -> Page("Albums in Photos", onBack) {
            Body("Albums that are off stay in Albums. Nothing is moved or deleted." + if (vm.archived.isEmpty()) "" else " Archived albums are not in this list.")
            if (vm.albums.isEmpty()) Body("There are no albums that Gallery can see.")
            Group(null) {
                vm.albums.forEach { album ->
                    val folder = album.cover.folder
                    SwitchRow(album.name, countText(album.count, "item"), folder !in c.hiddenAlbums) { on ->
                        vm.store.change { it.copy(hiddenAlbums = if (on) it.hiddenAlbums - folder else it.hiddenAlbums + folder) }
                    }
                }
            }
        }
        "playing" -> Page("Viewing and playing", onBack) {
            Group("Photos") { SettingRow("Make a photo larger", "Tap twice, or use two fingers") }
            Group("Videos") {
                SwitchRow("Start with sound", if (c.soundOn) "On" else "Off", c.soundOn, Glyphs.Sound) { on -> vm.store.change { it.copy(soundOn = on) } }
                SwitchRow("Play again at the end", if (c.repeatVideos) "On" else "Off", c.repeatVideos, Glyphs.Play) { on -> vm.store.change { it.copy(repeatVideos = on) } }
            }
        }
        "privacy" -> Page("Privacy and access", onBack) {
            Group("What Gallery can reach") {
                SettingRow("Photos and videos", accessText(vm.access), Glyphs.Photo, { openAppSettings(context) })
                SettingRow("Places saved in photos", "Never asked for. " + if (Library.hidesPlace) "Copies you share leave without them" else "This version of Android can’t remove them when you share", Glyphs.Info)
                SettingRow("Internet", "Never. Gallery isn’t able to go online", Glyphs.Lock)
            }
            Spacer(Modifier.height(24.dp))
            GoreeScreenshotSettings(
                vm.screenshots, Modifier.padding(horizontal = 20.dp),
                text = GoreeScreenshotText(
                    heading = "Screenshots of Gallery", detail = "Choose if screenshots, recordings and screen sharing can show your photos.",
                    blockDetail = "Also hides Gallery when you share your screen.", untilLeaving = "Allow until I leave Gallery",
                    untilLeavingDetail = "Goes back to blocked by itself.", alwaysDetail = "Other apps on your screen may record it.",
                    hideFromRecents = "Hide the preview in recent apps",
                ),
            )
        }
        "ai" -> Page("AI", onBack) {
            Text("Your photos stay here", Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp), Paint.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Body("Gallery has no internet access, so there is no AI server to connect and no key to enter. Anything smart happens on this phone.")
            Group("On this phone") { SettingRow("Private Search", "A separate add-on that finds what is in your photos. It is planned, and not ready yet", Glyphs.Spark) }
        }
        "file" -> SaveOrLoad(vm, onBack)
        "support" -> Page("Support", onBack) {
            Body("Gallery can’t send anything by itself. These open your browser, or save a file for you.")
            Group("Find an answer") {
                SettingRow("Help and common questions", "Included in the app", Glyphs.Help, { go("help") })
                SettingRow("Fix a problem", "Missing photos, wrong dates, Trash", Glyphs.Tip, { go("fix") })
            }
            Group("Tell us") {
                SettingRow("Report a bug", "You see everything before it leaves", Glyphs.Bug, { go("report") })
                SettingRow("Suggest a feature or send feedback", "Opens GitHub in your browser", Glyphs.Github, { if (!openPage(context, "$REPOSITORY/issues/new?title=Idea%3A%20")) vm.say("No app can open web pages") })
                SettingRow("Report a security problem", "Private, for GoreeCloud Support. Needs a GitHub account", Glyphs.Lock, { if (!openPage(context, SECURITY)) vm.say("No app can open web pages") })
            }
        }
        "help" -> Questions("Help", HELP, onBack)
        "fix" -> Questions("Fix a problem", FIXES, onBack)
        "report" -> Report(vm, onBack)
        "about" -> About(vm, go, onBack)
        "news" -> Questions("What’s new", NEWS, onBack)
        "known" -> Questions("Known issues", KNOWN, onBack)
        "thanks" -> Questions("Thanks to", THANKS, onBack)
        "license" -> Page("License", onBack) {
            val text = androidx.compose.runtime.remember { context.assets.open("LICENSE.txt").bufferedReader().use { it.readText() } }
            SelectionContainer { Text(text, Modifier.padding(20.dp), Paint.text, fontSize = 14.sp, lineHeight = 21.sp) }
        }
        else -> Overview(vm, go, onBack)
    }
}

fun accessText(access: Access) = when (access) { Access.All -> "All of them"; Access.Some -> "Only the ones you chose"; Access.None -> "Not allowed" }

@Composable
private fun Overview(vm: Model, go: (String) -> Unit, onBack: () -> Unit) {
    val c = vm.choices
    var find by rememberSaveable { mutableStateOf("") }
    val shown = vm.albums.count { it.cover.folder !in c.hiddenAlbums }
    val entries = listOf(
        Entry("Look", "Light and dark", when (c.look) { Look.Phone -> "Same as the phone"; Look.Light -> "Light"; Look.Dark -> "Dark" }, Glyphs.Sun, "theme color night", "look"),
        Entry("Photos and videos", "Show videos in Photos", if (c.videosInPhotos) "On. They also stay in Videos" else "Off. They are in Videos", Glyphs.Video, "mix", "", c.videosInPhotos),
        Entry("Photos and videos", "Albums in Photos", "$shown of ${vm.albums.size} shown", Glyphs.Album, "hide folder screenshots", "albums"),
        Entry("Photos and videos", "Viewing and playing", "Zoom, sound and repeat", Glyphs.Play, "video mute volume", "playing"),
        Entry("Privacy", "Privacy and access", accessText(vm.access) + ", no internet", Glyphs.Lock, "permission screenshot recent place location", "privacy"),
        Entry("Privacy", "AI", "Runs on this phone only", Glyphs.Spark, "smart search server key", "ai"),
        Entry("Your settings", "Save or load", "Favorites and settings in one file", Glyphs.File, "backup export import restore", "file"),
        Entry("Help", "Support", "Help, bug reports and ideas", Glyphs.Help, "question problem contact feedback", "support"),
        Entry("Help", "Setup and tips", "See them again", Glyphs.Tip, "start guide", "again"),
        Entry("Help", "About", "Version " + BuildConfig.VERSION_NAME, Glyphs.Info, "license build changes source github", "about"),
    ).filter { e -> find.isBlank() || find.trim().lowercase().split(' ').all { it in (e.title + " " + e.detail + " " + e.words + " " + e.group).lowercase() } }
    Page("Settings", onBack) {
        OutlinedTextField(
            find, { find = it.take(60) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp), placeholder = { Text("Search settings") },
            leadingIcon = { Icon(Glyphs.Glass, null, Modifier.size(22.dp)) }, singleLine = true, shape = RoundedCornerShape(28.dp),
            trailingIcon = if (find.isEmpty()) null else ({ RoundButton(Glyphs.Close, "Clear", { find = "" }) }),
        )
        if (entries.isEmpty()) Body("No setting has that name.", Modifier.padding(top = 12.dp))
        entries.groupBy { it.group }.forEach { (group, all) ->
            Group(group) {
                all.forEach { e ->
                    if (e.on != null) SwitchRow(e.title, e.detail, e.on, e.icon) { on -> vm.store.change { it.copy(videosInPhotos = on) } }
                    else SettingRow(e.title, e.detail, e.icon, { go(e.go) })
                }
            }
        }
    }
}

@Composable
private fun SaveOrLoad(vm: Model, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { place ->
        if (place != null) scope.launch {
            val text = vm.choices.toFile()
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(place, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess }
            vm.say(if (ok) "Your settings are saved" else "The file could not be saved")
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { place ->
        if (place != null) scope.launch {
            val next = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(place)!!.use { it.readNBytesUpTo(MAX_FILE + 1) }
                    require(bytes.size <= MAX_FILE)
                    vm.choices.withFile(String(bytes))
                }.getOrNull()
            }
            if (next == null) vm.say("This is not a Gallery settings file. Nothing was changed") else { vm.store.change { next }; vm.say("Your settings are back") }
        }
    }
    Page("Save or load", onBack) {
        Body("One file holds your favorites, your settings and the albums you chose for Photos. It lists file names, but it holds no pictures. Keep it somewhere safe.")
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
            BigButton("Save to a file", { save.launch("Gallery settings.json") }, Modifier.fillMaxWidth())
            BigButton("Load from a file", { load.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, Modifier.fillMaxWidth(), Kind.Second)
        }
        Body("Loading adds the favorites in the file to the ones you have, and replaces the other settings.")
    }
}

private const val MAX_FILE = 8 * 1024 * 1024

private fun java.io.InputStream.readNBytesUpTo(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream(); val part = ByteArray(16 * 1024)
    while (out.size() < limit) { val n = read(part, 0, minOf(part.size, limit - out.size())); if (n < 0) break; out.write(part, 0, n) }
    return out.toByteArray()
}

fun reportText(wrong: String, before: String, expected: String, facts: String?): String = buildString {
    append("**What went wrong**\n").append(wrong.trim()).append("\n\n**What happened just before**\n").append(before.trim())
    append("\n\n**What should have happened**\n").append(expected.trim())
    if (facts != null) append("\n\n**App and phone**\n").append(facts)
}

@Composable
private fun Report(vm: Model, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var wrong by rememberSaveable { mutableStateOf("") }
    var before by rememberSaveable { mutableStateOf("") }
    var expected by rememberSaveable { mutableStateOf("") }
    var add by rememberSaveable { mutableStateOf(true) }
    val facts = "Gallery ${BuildConfig.VERSION_NAME}, build ${BuildConfig.VERSION_CODE}, revision ${BuildConfig.REVISION}\nAndroid ${Build.VERSION.RELEASE}, " +
        countText(vm.all.count { !it.video }, "photo") + ", " + countText(vm.videos.size, "video")
    val text = reportText(wrong, before, expected, if (add) facts else null)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { place ->
        if (place != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(place, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess }
            vm.say(if (ok) "The report is saved" else "The file could not be saved")
        }
    }
    Page("Report a bug", onBack) {
        Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp)) {
            val keys = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            OutlinedTextField(wrong, { wrong = it.take(1500) }, Modifier.fillMaxWidth(), label = { Text("What went wrong?") }, minLines = 2, keyboardOptions = keys)
            OutlinedTextField(before, { before = it.take(1500) }, Modifier.fillMaxWidth(), label = { Text("What did you do just before?") }, minLines = 2, keyboardOptions = keys)
            OutlinedTextField(expected, { expected = it.take(1500) }, Modifier.fillMaxWidth(), label = { Text("What did you expect?") }, keyboardOptions = keys)
        }
        Spacer(Modifier.height(8.dp))
        Group(null) { SwitchRow("Add app and phone details", "$facts\nNo names, places or pictures", add) { add = it } }
        Body("Reports on GitHub are public. Leave out anything private.", Modifier.padding(top = 8.dp))
        Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp)) {
            BigButton("Continue on GitHub", {
                val address = Uri.parse("$REPOSITORY/issues/new").buildUpon().appendQueryParameter("title", wrong.trim().lineSequence().first().take(80)).appendQueryParameter("body", text).build()
                if (!openPage(context, address.toString())) vm.say("No app can open web pages")
            }, Modifier.fillMaxWidth(), enabled = wrong.isNotBlank())
            BigButton("Save as a file", { save.launch("Gallery bug report.txt") }, Modifier.fillMaxWidth(), Kind.Second, wrong.isNotBlank())
        }
    }
}

@Composable
private fun About(vm: Model, go: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    Page("About", onBack) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            Image(painterResource(R.drawable.app_icon), null, Modifier.size(88.dp))
            Column {
                Text("GoreeCloud Gallery", color = Paint.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Every photo.\nOnly on your phone.", color = Paint.soft, fontSize = 16.sp, lineHeight = 22.sp)
            }
        }
        SelectionContainer {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
                listOf(
                    "Version" to BuildConfig.VERSION_NAME, "Build" to BuildConfig.VERSION_CODE.toString(), "Channel" to "Development",
                    "Date" to BuildConfig.BUILD_DATE, "Revision" to BuildConfig.REVISION,
                ).forEach { (name, value) ->
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, Arrangement.SpaceBetween) {
                        Text(name, color = Paint.soft, fontSize = 16.sp); Text(value, color = Paint.text, fontSize = 16.sp, fontWeight = FontWeight(600))
                    }
                }
            }
        }
        Group("This version") {
            SettingRow("What’s new", "Changes in every version", Glyphs.Spark, { go("news") })
            SettingRow("Known issues", "What we already know about", Glyphs.Bug, { go("known") })
            SettingRow("Updates", "Gallery can’t check. New versions come through GoreeCloud App Store", Glyphs.Info)
        }
        Group("Open source") {
            SettingRow("Source on GitHub", "GoreeCloud/gallery, opens your browser", Glyphs.Github, { if (!openPage(context, REPOSITORY)) vm.say("No app can open web pages") })
            SettingRow("License", "Apache 2.0", Glyphs.File, { go("license") })
            SettingRow("Thanks to", "The open-source parts inside Gallery", Glyphs.Heart, { go("thanks") })
        }
    }
}

@Composable
private fun Questions(title: String, all: List<Pair<String, String>>, onBack: () -> Unit) = Page(title, onBack) {
    all.forEach { (question, answer) ->
        Text(question, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp), Paint.text, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = Strong)
        Body(answer)
    }
}

private val HELP = listOf(
    "How do I pick several photos?" to "Press and hold one photo, then slide over others. Or tap each one after the first.",
    "Where did my videos go?" to "They are in Videos. To see them between your photos too, turn on Show videos in Photos in Settings.",
    "What does Trash do?" to "Deleted photos and videos wait in Trash. Android removes each one for good when its days run out, usually after 30 days. Until then you can restore it.",
    "Does Gallery change my files?" to "Only when you move them to an album, to Trash or out of Trash, and Android asks you first. Favorites are kept in Gallery, not in your files.",
    "What can I do with an album?" to "Press and hold it in Albums. You can pin, share, rename, archive or delete it, give it another cover, or move its photos. Keep holding and drag to put it in another place.",
    "Where is an archived album?" to "At the end of Albums, under Archived. It stays out of Photos, Videos, Albums and widgets, but nothing was moved or deleted. Press and hold it there to bring it back.",
    "How do I add a widget?" to "Press and hold an empty place on your home screen, choose Widgets, then Gallery. To change one later, press and hold it.",
    "Why is my widget covered?" to "Other people can see your home screen, so a new widget shows no photos until you tap it. After a minute or two it covers itself again. You can choose Always show photos when you add or change it.",
    "Can I use a keyboard?" to "Yes. Arrows and Tab move around, Enter opens, and Space picks a photo or opens the menu of an album. In a photo, left and right show the next one, Enter makes it larger, I shows the details, F gives it a heart and Delete moves it to Trash.",
    "Can Gallery go online?" to "No. It does not have Android’s internet permission. Pages on GitHub open in your browser.",
    "Do photos I share show where I was?" to "On Android 12 and newer, the other app gets a view of your photo without the place in it. Android 11 can’t do that, so Gallery warns you there. The date and the phone model can still be in the file.",
)

private val FIXES = listOf(
    "Photos are missing" to "Open Settings, then Albums in Photos, and turn on the album. Look under Archived at the end of Albums too. If it is not there, open Privacy and access and allow all photos.",
    "A photo has the wrong date" to "Gallery uses the date inside the photo. If there is none, it uses the date in the file name, and then the date of the file, which can change when a file is copied. Fixing dates is planned.",
    "A video or photo does not open" to "The file may be damaged, or your phone may not know this kind of file. Gallery does not change it. Try the same file in another app.",
    "Trash is empty, but I deleted something" to "Some apps delete right away and do not use Trash. Those photos can’t be restored here.",
    "Gallery asks before every move" to "That question comes from Android and protects your files. Pick several photos first, and Android asks once for all of them.",
)

private val NEWS = listOf(
    "0.3.1" to "A keyboard works in photos and albums. Gallery says so when a frame of a video can’t be saved. Tested on Android 11, 13, 14, 16 and 17, and with damaged files.",
    "0.3.0" to "Press and hold an album to pin, share, rename, archive, move or delete it. Keep holding and drag to put it in another place.",
    "0.2.0" to "Three widgets for your home screen: On This Day, Album Frame and Favorites. A new widget stays covered until you tap it.",
    "0.1.1" to "Large libraries stay quick. Moving thousands of photos works in parts. A favorite stays a favorite in a new album. Very large text fits on every page.",
    "0.1.0" to "The first version. Photos by date, Videos, Albums and Trash. Search by name, album and date. A photo viewer, a video player with single steps, favorites, choosing several, and choosing photos for other apps.")

private val KNOWN = listOf(
    "This is a development version" to "Test it before you trust it with something important. It has not been tested on many phones.",
    "Not built yet" to "Editing, moving to an SD card with a check, choosing what details leave with a photo, Private Search and the frosted glass look.",
    "Search looks at names, albums and dates" to "It does not know what is in a photo yet.",
    "English only" to "Other languages come later.",
)

private const val MIT = "MIT License, copyright (c) 2026 GoreeCloud.\n\nPermission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the “Software”), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:\n\nThe above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.\n\nTHE SOFTWARE IS PROVIDED “AS IS”, WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE."

private val THANKS = listOf(
    "GoreeCloud UI" to "Colors, type and the screenshot setting. $MIT",
    "AndroidX, Jetpack Compose and Material 3" to "The Android Open Source Project. Apache 2.0.",
    "Media3 and ExoPlayer" to "Plays videos. The Android Open Source Project. Apache 2.0.",
    "Coil" to "Shows pictures. Coil contributors. Apache 2.0.",
    "Kotlin and kotlinx.coroutines" to "JetBrains and contributors. Apache 2.0.",
    "Okio" to "Reads files, used by Coil. Square. Apache 2.0.",
    "Guava" to "Used by Media3. Google. Apache 2.0.",
    "Compose Multiplatform, Accompanist and JSpecify" to "Small parts used by Coil and Media3. JetBrains, Google and the JSpecify authors. Apache 2.0.",
)
