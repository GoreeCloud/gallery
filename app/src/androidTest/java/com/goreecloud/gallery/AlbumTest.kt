// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.graphics.Point
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Everything that a long press on an album can do. */
@RunWith(AndroidJUnit4::class)
class AlbumTest : Stage() {
    private val gallery get() = app.applicationContext as GalleryApp

    override fun prepare() { allowAll(); library(); gallery.choices.change { it.copy(setupDone = true) } }

    @After fun back() { if (ready) { shell("cmd uimode night no"); shell("settings put system font_scale 1.0") } }

    private fun toAlbums() { open(); tap("Albums"); find(By.text("Lakeshore")) }
    /** "Share" is at the top of every menu, so it is in sight even when the rest has to scroll. */
    private fun hold(name: String) { find(By.text(name)).longClick(); find(By.text("Share")) }
    private fun close() { device.pressBack(); gone("Share") }
    private fun inAlbum(name: String) = runBlocking { gallery.library.read() }.filter { it.album == name }
    /** The names of the albums from left to right and top to bottom. */
    private fun order(): List<String> = ALBUMS.mapNotNull { name -> runCatching { device.findObject(By.text(name))?.let { name to it.visibleBounds } }.getOrNull() }
        .sortedWith(compareBy<Pair<String, Rect>> { it.second.top / 60 }.thenBy { it.second.left }).map { it.first }
    private fun waitFor(what: String, check: () -> Boolean) = assertNotNull("$what. The order is ${order()}", look(60) { true.takeIf { runCatching(check).getOrDefault(false) } })

    @Test fun menuInEveryLook() {
        toAlbums(); hold("Lakeshore"); shot("g01-menu")
        for (word in listOf("Pin", "Share", "Select", "Rename", "Change cover", "Move photos", "Archive", "Details", "Delete album")) assertNotNull(word, device.findObject(By.text(word)))
        close()
        hold("Camera"); find(By.text("The camera app needs it")); find(By.text("Delete all photos")); shot("g02-camera"); close()
        shell("cmd uimode night yes"); find(By.text("Birthdays")); hold("Birthdays"); shot("g03-dark"); close(); shell("cmd uimode night no")
        shell("settings put system font_scale 2.0"); Thread.sleep(1500); find(By.text("Lakeshore")); hold("Lakeshore"); shot("g04-large"); reach("Delete album"); shot("g05-large-end"); close()
        shell("settings put system font_scale 1.0"); Thread.sleep(1500)
        // On its side there is little room above and below.
        device.setOrientationLeft(); Thread.sleep(1500); hold("Lakeshore"); shot("g06-wide"); reach("Delete album"); shot("g07-wide-end"); close(); device.setOrientationNatural(); Thread.sleep(1000)
        // A tap beside the menu only closes it.
        hold("Lakeshore"); device.click(device.displayWidth / 2, device.displayHeight / 10); gone("Share"); find(By.text("Birthdays"))
        finished("menuInEveryLook")
    }

    @Test fun orderPinsAndCovers() {
        toAlbums()
        val before = order(); val last = before.last()
        hold(last); tap("Pin"); waitFor("The pinned album is first") { order().first() == last }; assertNotNull(find(By.desc("Pinned"))); shot("h01-pinned")
        // Hold, then drag without letting go. The pinned album stays first.
        val list = order(); val moving = list[1]
        fun middle(name: String): Point = find(By.text(name)).visibleCenter.apply { y -= 180 }
        val from = middle(moving); val to = middle(list.last())
        drag(from, to); waitFor("The dragged album is last") { order() == listOf(last) + list.drop(2) + moving }; shot("h03-dragged")
        val target = middle(moving); drag(target, middle(last)); waitFor("Nothing goes above a pinned album") { order().take(2) == listOf(last, moving) }
        val kept = order(); device.pressHome(); toAlbums(); waitFor("The order was forgotten") { order() == kept }
        hold(last); tap("Unpin"); waitFor("The pin stayed") { device.findObject(By.desc("Pinned")) == null }

        hold("Lakeshore"); tap("Change cover"); find(By.text("Cover for Lakeshore")); shot("h04-cover")
        val chosen = inAlbum("Lakeshore")[3]
        photos()[3].click(); find(By.text("Lakeshore has a new cover")); assertEquals(chosen.mark, gallery.choices.now.covers[chosen.folder]); shot("h05-new-cover")
        hold("Lakeshore"); tap("Change cover"); find(By.text("Cover for Lakeshore")); photos()[0].click(); find(By.text("Lakeshore shows its newest photo")); assertTrue(gallery.choices.now.covers.isEmpty())

        hold("Lakeshore"); tap("Select"); find(By.textStartsWith("%,d selected".format(inAlbum("Lakeshore").size))); shot("h06-select")
        finished("orderPinsAndCovers")
    }

    @Test fun archiveRenameAndDelete() {
        toAlbums()
        val lake = inAlbum("Lakeshore"); val all = count()
        gallery.choices.change { it.copy(favorites = linkedSetOf(lake[0].mark, lake[2].mark), pinned = setOf(lake[0].folder), covers = mapOf(lake[0].folder to lake[2].mark)) }
        find(By.text("Favorites"))
        hold("Lakeshore"); tap("Details"); find(By.text("Pictures/Lakeshore")); shot("i01-details"); device.pressBack(); gone("Where it is")

        // Archive, undo, archive again and bring back. No file moves.
        hold("Lakeshore"); tap("Archive"); find(By.text("Lakeshore is archived")); find(By.textStartsWith("1 album, still")); shot("i02-archived"); tap("Undo"); find(By.text("Lakeshore"))
        waitFor("The pin came back too") { gallery.choices.now.pinned == setOf(lake[0].folder) && gallery.choices.now.archived.isEmpty() }
        hold("Lakeshore"); tap("Archive"); find(By.textStartsWith("1 album, still")); reach("Archived").click(); find(By.textStartsWith("These albums stay out")); find(By.text("Lakeshore"))
        find(By.text("Lakeshore")).longClick(); find(By.text("Bring back")); shot("i03-archived-page"); assertNull(device.findObject(By.text("Rename")))
        close(); tap("Photos"); photos(); shot("i04-photos-without")
        assertEquals(all, count()); assertEquals(lake.size, inAlbum("Lakeshore").size)
        tap("Search photos and videos"); find(By.clazz("android.widget.EditText")).text = "lakeshore"; find(By.textStartsWith("%,d items".format(lake.size))); press("Leave search")
        tap("Albums"); reach("Archived").click(); find(By.text("Lakeshore")).longClick(); tap("Bring back"); find(By.text("Lakeshore is back in Albums")); find(By.text("Birthdays"))

        // A new name. Everything chosen for the album goes along.
        assertTrue("Archiving takes the pin away", gallery.choices.now.pinned.isEmpty()); hold("Lakeshore"); tap("Pin"); find(By.desc("Pinned"))
        hold("Lakeshore"); tap("Rename"); find(By.text("Rename album")); find(By.clazz("android.widget.EditText")).text = "Birthdays"; find(By.text("There is already an album with this name.")); shot("i05-taken")
        find(By.clazz("android.widget.EditText")).text = "Summer at the lake"; shot("i06-rename"); device.waitForIdle(); tap("Rename"); allow(); find(By.text("Renamed to Summer at the lake"))
        val renamed = inAlbum("Summer at the lake"); assertEquals(lake.size, renamed.size); assertEquals(0, inAlbum("Lakeshore").size)
        val folder = "Pictures/Summer at the lake/"
        waitFor("Hearts, pin and cover went along") { gallery.choices.now.run { favorites.size == 2 && favorites.all { it.startsWith(folder) } && pinned == setOf(folder) && covers.keys == setOf(folder) && covers.values.all { it.startsWith(folder) } } }
        find(By.text("Summer at the lake")); shot("i07-renamed")

        // Delete. The album comes back with its photos.
        hold("Birthdays"); val cakes = inAlbum("Birthdays").size
        tap("Delete album"); find(By.text("Delete Birthdays?")); shot("i08-delete"); tap("Keep it"); gone("Delete Birthdays?"); assertEquals(cakes, inAlbum("Birthdays").size)
        hold("Birthdays"); tap("Delete album"); tap("Move to Trash"); allow(); find(By.textStartsWith("Moved %,d items to Trash".format(cakes))); assertEquals(0, inAlbum("Birthdays").size)
        tap("Trash"); tap("Restore all"); allow(); find(By.text("Trash is empty")); tap("Albums"); find(By.text("Birthdays")); assertEquals(cakes, inAlbum("Birthdays").size)

        hold("Birthdays"); tap("Move photos"); find(By.textStartsWith("Move %,d items to an album".format(cakes))); shot("i09-move")
        tap("Screenshots"); allow(); find(By.textStartsWith("Moved %,d items to Screenshots".format(cakes))); assertEquals(0, inAlbum("Birthdays").size)
        assertEquals(all, count())
        finished("archiveRenameAndDelete")
    }

    /** Holds, waits for the menu, and then moves in small steps. A picture is taken on the way. */
    private fun drag(from: Point, to: Point) {
        val steps = 24; val began = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, x: Float, y: Float) = android.view.MotionEvent.obtain(began, android.os.SystemClock.uptimeMillis(), action, x, y, 0).also { it.source = android.view.InputDevice.SOURCE_TOUCHSCREEN; assertTrue(tools.uiAutomation.injectInputEvent(it, true)); it.recycle() }
        send(android.view.MotionEvent.ACTION_DOWN, from.x.toFloat(), from.y.toFloat()); Thread.sleep(900)
        for (i in 1..steps) { send(android.view.MotionEvent.ACTION_MOVE, from.x + (to.x - from.x) * i / steps.toFloat(), from.y + (to.y - from.y) * i / steps.toFloat()); Thread.sleep(40) }
        Thread.sleep(500); if (!pictured) { pictured = true; device.takeScreenshot(java.io.File(shots, "h02-dragging.png")) }
        send(android.view.MotionEvent.ACTION_UP, to.x.toFloat(), to.y.toFloat())
    }
    private var pictured = false

    private companion object { val ALBUMS = listOf("Favorites", "Camera", "Lakeshore", "Birthdays", "Screenshots") }
}
