// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.SystemClock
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
import java.time.LocalDateTime
import java.util.regex.Pattern

/** The widgets on a small home screen that belongs to the test app. */
@RunWith(AndroidJUnit4::class)
class WidgetTest : Stage() {
    private val gallery get() = app.applicationContext as GalleryApp
    private val now = LocalDateTime.now()

    override fun prepare() {
        allowAll(); grant()
        library()
        photo("sea", "day_3.jpg", "DCIM/Camera/", now.minusYears(3)); photo("lake", "day_3b.jpg", "DCIM/Camera/", now.minusYears(3).minusMinutes(9)); photo("beach", "day_3c.jpg", "DCIM/Camera/", now.minusYears(3).minusMinutes(20))
        repeat(4) { photo("peaks", "day_6_$it.jpg", "Pictures/Lakeshore/", now.minusYears(6).minusMinutes(it * 5L)) }
        photo("cabin", "day_1.jpg", "DCIM/Camera/", now.minusYears(1))
        gallery.choices.change { it.copy(setupDone = true, favorites = linkedSetOf()) }
    }

    @After fun back() { if (ready) { shell("cmd uimode night no"); shell("settings put system font_scale 1.0") } }

    private fun host(vararg widgets: String, dark: Boolean = false, ask: Boolean = false) {
        app.startActivity(
            Intent().setComponent(ComponentName("com.goreecloud.gallery.test", "com.goreecloud.gallery.test.HostActivity")).putExtra("widgets", widgets).putExtra("dark", dark).putExtra("ask", ask)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        if (!ask) find(By.text("Ready"))
    }

    private fun ids(piece: Piece) = AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, Widgets.provider(piece))).sorted()

    /** Sets what a person would choose, and draws again. */
    private fun set(piece: Piece, edit: (WidgetChoice) -> WidgetChoice) { ids(piece).forEach { Widgets.change(app, it, edit) }; draw() }
    private fun draw() = runBlocking { Widgets.refresh(app, fresh = true) }

    private fun hearts(vararg names: String) {
        val all = runBlocking { gallery.library.read() }
        gallery.choices.change { c -> c.copy(favorites = names.map { name -> all.first { it.name.startsWith(name) }.mark }.toCollection(LinkedHashSet())) }
    }

    private fun album(name: String) = runBlocking { gallery.library.read() }.first { it.album == name }.let { it.albumId to it.album }
    /** Nothing that covers may stay on an open widget. */
    private fun allOpen(vararg words: String) { Thread.sleep(800); for (word in words) assertNull("$word stayed on an open widget", look(1) { device.findObject(By.textStartsWith(word)) }) }
    private fun wait(text: String) = find(By.textStartsWith(text))

    @Test fun everyWidgetInEverySize() {
        // Every layout has to pass the home screen's own strict rules, also the ones that show only for a moment.
        for (layout in listOf(R.layout.widget_wait_day, R.layout.widget_wait_card, R.layout.widget_panes, R.layout.widget_card, R.layout.widget_day_tall, R.layout.widget_hearts_wide_2, R.layout.widget_hearts_wide_3,
            R.layout.widget_hearts_wide_5, R.layout.widget_hearts_tall_1, R.layout.widget_hearts_tall_2, R.layout.widget_hearts_tall_3, R.layout.widget_hearts_tall_6)) {
            tools.runOnMainSync { android.widget.RemoteViews(app.packageName, layout).apply(app, android.widget.FrameLayout(app)) }
        }

        // Covered at first.
        host("DayWidget 265 151", "DayWidget 125 151", "FrameWidget 265 151", "FavoritesWidget 265 151"); draw()
        wait("Tap to show 8 photos"); wait("Choose an album"); wait("Give a photo a heart"); shot("w01-new")

        // On This Day.
        host("DayWidget 265 151", "DayWidget 125 151", "DayWidget 265 318"); set(Piece.Day) { it.copy(covered = false, step = 2) }
        find(By.text(Pattern.compile("(?s)3 years.*"))); allOpen("Tap to"); shot("w02-day")
        val before = find(By.descStartsWith("On This Day, photo from 3 years ago")); assertNotNull(before)
        press("Another year"); find(By.text("6 years ago")); shot("w03-day-6")

        // Album Frame.
        val (id, name) = album("Lakeshore")
        host("FrameWidget 265 151", "FrameWidget 125 151", "FrameWidget 265 318"); set(Piece.Frame) { it.copy(covered = false, album = id, albumName = name) }
        wait("Lakeshore"); allOpen("Tap to", "Choose", "Pick"); shot("w04-frame")
        val first = find(By.descStartsWith("Album Frame, Lakeshore")).contentDescription
        press("Next photo"); assertNotNull("The arrow changed nothing", look { true.takeIf { device.findObjects(By.descStartsWith("Album Frame, Lakeshore")).any { it.contentDescription != first } } })

        // Favorites. The last heart comes first.
        hearts("city_7", "cabin_0", "field_6", "sea_9", "cake_2", "dog_1")
        host("FavoritesWidget 265 151", "FavoritesWidget 125 151", "FavoritesWidget 265 318"); set(Piece.Favorites) { it.copy(covered = false) }
        wait("Favorites"); allOpen("Tap to", "Give"); shot("w05-hearts")
        hearts("dog_1", "cake_2"); draw(); shot("w06-hearts-2")
        hearts("dog_1", "cake_2", "sea_9"); draw(); shot("w07-hearts-3")
        hearts("lake_4"); draw(); shot("w08-hearts-1")

        // An album that is gone.
        host("FrameWidget 265 151", "FrameWidget 125 151", "DayWidget 265 318"); set(Piece.Frame) { it.copy(covered = false, album = 12345) }
        wait("Choose another album"); wait("Pick album"); assertNull("The old album name stayed", device.findObject(By.text("Lakeshore"))); shot("w09-gone")

        // Dark.
        shell("cmd uimode night yes")
        hearts("cabin_0", "sea_9", "peaks_3", "dog_1", "field_6")
        host("FrameWidget 265 151", "FavoritesWidget 265 151", "DayWidget 265 151", dark = true)
        set(Piece.Frame) { it.copy(covered = false, album = id, albumName = name) }; set(Piece.Favorites) { it.copy(covered = false) }
        wait("Tap to show 8 photos"); shot("w10-dark")
        host("DayWidget 265 318", "FavoritesWidget 265 318", dark = true)
        set(Piece.Day) { it.copy(covered = false) }; set(Piece.Favorites) { it.copy(covered = false) }
        wait("6 years ago"); shot("w11-dark-tall")
        shell("cmd uimode night no")

        // The largest letters.
        shell("settings put system font_scale 2.0"); Thread.sleep(1500)
        host("DayWidget 265 151", "FrameWidget 265 151", "FavoritesWidget 265 151"); set(Piece.Frame) { it.copy(covered = false, album = id, albumName = name) }
        wait("Tap to show"); shot("w12-large")
        host("DayWidget 265 151", "DayWidget 265 318", "DayWidget 125 151"); set(Piece.Day) { it.copy(covered = false, step = 2) }
        find(By.text("3 years ago")); shot("w13-large-day")
        finished("everyWidgetInEverySize")
    }

    @Test fun coveringAndTaps() {
        hearts("lake_4", "dog_1")
        host("DayWidget 265 151", "FavoritesWidget 265 151"); draw()
        wait("Tap to show 8 photos").click()
        val shown = SystemClock.elapsedRealtime()
        find(By.descStartsWith("On This Day, photo from 6 years ago")); allOpen("Tap to show 8"); shot("v01-open")
        assertNotNull("The other widget stayed covered", device.findObject(By.text("Tap to show favorites")))
        // It covers itself again. Android may be late with it, but not by more than a minute.
        var after = 0L
        while (after < 150 && device.findObject(By.text("Tap to show 8 photos")) == null) { Thread.sleep(1000); tools.uiAutomation.takeIf { android.os.Build.VERSION.SDK_INT >= 34 }?.clearCache(); after = (SystemClock.elapsedRealtime() - shown) / 1000 }
        println("Covered after $after seconds"); java.io.File(shots, "covered-after.txt").writeText("$after")
        shot("v02-covered")
        assertTrue("Covered after $after seconds", after in 50..125)

        // Each picture opens itself.
        wait("Tap to show favorites").click()
        find(By.descStartsWith("Favorite photo")).click(); find(By.desc("Show details")); shot("v03-opened")
        press("Back"); find(By.text("Search photos and videos"))

        // A photo that another app deletes also leaves the home screen.
        val (id, name) = album("Screenshots")
        host("FrameWidget 265 151"); set(Piece.Frame) { it.copy(covered = false, album = id, albumName = name) }
        wait("Screenshots"); shot("v04-before")
        val receipt = made.last { uri -> app.contentResolver.query(uri, arrayOf("bucket_id"), null, null, null)?.use { it.moveToFirst() && it.getLong(0) == id } == true }
        app.contentResolver.delete(receipt, null, null); made.remove(receipt)
        assertNotNull("A deleted photo stayed on the home screen", look(300) { device.findObject(By.text("Choose another album")) }); shot("v05-after")
        finished("coveringAndTaps")
    }

    @Test fun addingOne() {
        hearts("lake_4", "dog_1")
        host("DayWidget 265 151", ask = true)
        find(By.text("Add to home screen")); find(By.text("Only my favorites")); shot("u01-day")
        tap("Always show photos"); shot("u02-day-shown"); tap("Add to home screen")
        find(By.text("Added")); find(By.descStartsWith("On This Day, photo from 6 years ago")); shot("u03-added")
        host("FrameWidget 265 151", ask = true)
        find(By.text("Album")); reach("Birthdays").click(); tap("Always show photos"); shot("u04-frame"); tap("Add to home screen")
        find(By.text("Added")); wait("Birthdays"); shot("u05-added")
        host("FavoritesWidget 265 151", ask = true)
        find(By.text("Add to home screen")); shot("u06-hearts"); press("Cancel"); find(By.text("Not added"))
        assertEquals("Nothing was chosen, so nothing is kept", true, ids(Piece.Favorites).all { Widgets.choice(app, it).covered })
        shell("cmd uimode night yes"); host("DayWidget 265 151", ask = true, dark = true); find(By.text("Add to home screen")); shot("u07-dark"); press("Cancel"); shell("cmd uimode night no")
        shell("settings put system font_scale 2.0"); Thread.sleep(1500)
        host("DayWidget 265 151", ask = true); find(By.text("Add to home screen")); shot("u08-large"); press("Cancel")
        finished("addingOne")
    }
}

/** The widgets before Gallery may see photos. */
@RunWith(AndroidJUnit4::class)
class WidgetAccessTest : Stage() {
    override fun prepare() { grant(); (app.applicationContext as GalleryApp).choices.change { it.copy(setupDone = true) } }

    @Test fun withoutAccess() {
        app.startActivity(
            Intent().setComponent(ComponentName("com.goreecloud.gallery.test", "com.goreecloud.gallery.test.HostActivity"))
                .putExtra("widgets", arrayOf("DayWidget 265 151", "FrameWidget 265 151", "FavoritesWidget 125 151")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        find(By.text("Ready")); runBlocking { Widgets.refresh(app, fresh = true) }
        find(By.text("Allow photos in Gallery")); find(By.text("Allow photos")); shot("t01-no-access")
        device.findObjects(By.text("Allow photos in Gallery"))[0].click(); find(By.text("Gallery can’t see your photos yet")); shot("t02-gallery")
        finished("withoutAccess")
    }
}
