// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.regex.Pattern

/**
 * Uses the real app on an emulator with made-up pictures, and keeps a picture of every screen.
 * It stops before it does anything on a real phone or where photos already exist, and it removes only what it made.
 */
@RunWith(AndroidJUnit4::class)
class WalkTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val app = tools.targetContext
    private val device = UiDevice.getInstance(tools)
    private val shots = File(app.getExternalFilesDir(null), "shots")
    private val made = ArrayList<Uri>()

    @Before fun start() {
        assumeTrue("Only for an emulator", android.os.Build.HARDWARE.contains("ranchu"))
        shell("pm grant ${app.packageName} android.permission.READ_MEDIA_IMAGES")
        shell("pm grant ${app.packageName} android.permission.READ_MEDIA_VIDEO")
        assumeTrue("Only where there are no photos yet", count() == 0)
        shots.mkdirs()
        val now = LocalDateTime.now()
        val pictures = listOf("cabin", "dog", "cake", "peaks", "lake", "forest", "field", "city", "beach", "sea").filter { source(it) != null }
        val days = listOf(0L, 0, 0, 5, 5, 6, 6, 6, 6, 5, 12, 14, 15, 18, 20, 22, 23, 24, 40, 41, 42, 43, 44, 70, 71, 72, 73, 120, 121, 122, 200, 201, 380, 381, 382)
        days.forEachIndexed { i, back ->
            val name = pictures[i % pictures.size]
            photo(name, "${name}_$i.jpg", listOf("DCIM/Camera/", "DCIM/Camera/", "Pictures/Lakeshore/", "Pictures/Birthdays/")[i % 4], now.minusDays(back).minusMinutes(i * 7L))
        }
        photo("receipt", "Paint receipt.jpg", "Pictures/Screenshots/", now.minusDays(3))
        repeat(3) { film("Candles_$it.mp4") }
    }

    /** Only the pictures this test made. Never a whole library. */
    @After fun clean() { made.forEach { uri -> runCatching { app.contentResolver.delete(uri, null, null) } } }

    private fun count(): Int = app.contentResolver.query(MediaStore.Files.getContentUri("external"), arrayOf("_id"), "media_type IN (1, 3)", null, null)!!.use { it.count }

    /** The photos that Gallery itself saved from a video during this walk. */
    private fun savedFrames(): List<Uri> = app.contentResolver.query(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf("_id"), "relative_path = ? AND owner_package_name = ?", arrayOf("Pictures/Gallery/", app.packageName), null,
    )!!.use { row -> buildList { while (row.moveToNext()) add(android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, row.getLong(0))) } }.also { assertEquals(1, it.size) }

    private fun source(name: String): Bitmap? {
        val id = app.resources.getIdentifier("welcome_$name", "drawable", app.packageName)
        return if (id != 0) BitmapFactory.decodeResource(app.resources, id)
        else runCatching { tools.context.assets.open("$name.webp").use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }

    private fun put(values: ContentValues, video: Boolean, write: (Uri) -> Unit) {
        val home = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        values.put(MediaStore.MediaColumns.IS_PENDING, 1)
        val uri = app.contentResolver.insert(home, values)!!
        made += uri
        write(uri)
        values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0); app.contentResolver.update(uri, values, null, null)
    }

    private fun photo(picture: String, name: String, folder: String, taken: LocalDateTime) {
        val file = File(app.cacheDir, "new.jpg")
        file.outputStream().use { source(picture)!!.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, taken.format(DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")))
            setAttribute(ExifInterface.TAG_MODEL, "Test camera"); setAttribute(ExifInterface.TAG_F_NUMBER, "1.8"); setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "0.004")
            setLatLong(12.5, 34.5); saveAttributes()
        }
        put(ContentValues().apply { put("_display_name", name); put("mime_type", "image/jpeg"); put("relative_path", folder) }, false) { uri ->
            app.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        }
    }

    private fun film(name: String) = put(ContentValues().apply { put("_display_name", name); put("mime_type", "video/mp4"); put("relative_path", "DCIM/Camera/") }, true) { uri ->
        app.contentResolver.openOutputStream(uri)!!.use { out -> tools.context.assets.open("candles.mp4").use { it.copyTo(out) } }
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(tools.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    /** Android keeps a copy of the screen for tests, and that copy can be old. So every look starts fresh. */
    private fun <T> look(what: () -> T?): T? {
        repeat(40) { if (android.os.Build.VERSION.SDK_INT >= 34) tools.uiAutomation.clearCache(); what()?.let { return it }; Thread.sleep(200) }
        return null
    }
    private fun find(what: BySelector): UiObject2 = look { device.findObject(what) } ?: run { shot("missing"); throw AssertionError("Not on the screen: $what") }
    private fun tap(text: String) = find(By.text(text)).click()
    private fun press(label: String) = find(By.desc(label)).click()
    private fun shot(name: String) { device.waitForIdle(1500); Thread.sleep(700); device.takeScreenshot(File(shots, "$name.png")) }
    private fun photos() = look { device.findObjects(By.descStartsWith("Photo, ")).takeIf { it.size > 2 } }!!
    private fun open() = app.startActivity(app.packageManager.getLaunchIntentForPackage(app.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

    /** Answers Android's own question with yes. */
    private fun allow() = find(By.text(Pattern.compile("(?i)allow|move to trash|yes"))).click()

    @Test fun walk() {
        // The finished app really can't go online.
        for (name in listOf("INTERNET", "ACCESS_NETWORK_STATE", "ACCESS_MEDIA_LOCATION"))
            assertEquals(PackageManager.PERMISSION_DENIED, app.packageManager.checkPermission("android.permission.$name", app.packageName))

        open()
        find(By.textStartsWith("Every photo")); shot("01-welcome"); tap("Show my photos")
        find(By.text("Which albums belong in Photos?")); shot("02-albums"); tap("Continue")
        find(By.text("Make it yours")); shot("03-extras"); tap("Open my photos")
        find(By.text("Search starts here")); shot("04-tip-1"); tap("Next")
        find(By.text("Drag to any month")); shot("05-tip-2"); tap("Next")
        find(By.text("Hold to select")); shot("06-tip-3"); tap("Done")
        find(By.text("Today")); shot("07-photos")

        // The handle jumps to older months.
        val handle = find(By.desc("Drag to jump to a date"))
        handle.drag(android.graphics.Point(handle.visibleCenter.x, device.displayHeight * 2 / 3), 900); shot("08-older")
        assertNotNull(look { true.takeIf { !device.hasObject(By.text("Today")) } })
        open(); find(By.text("Today"))

        // One photo.
        find(By.descStartsWith("Photo, ")).click()
        find(By.desc("Show details")); shot("09-photo")
        press("Add to favorites"); find(By.desc("Remove from favorites"))
        press("Show details"); find(By.textContains("Test camera, f/1.8, 1/250 s")); shot("10-details")
        press("Hide details"); tap("Album"); find(By.textStartsWith("Move 1 item")); shot("11-album-sheet"); device.pressBack()
        find(By.desc("Back")).click()

        // Several photos.
        find(By.text("Today")); photos()[0].longClick()
        find(By.textStartsWith("1 selected")); photos()[2].click()
        find(By.textStartsWith("2 selected")); shot("12-selected")
        val before = count()
        tap("Trash"); allow(); find(By.text("Moved 2 items to Trash")); assertEquals(before - 2, count())

        // Trash.
        tap("Trash"); find(By.text("Restore all")); shot("13-trash"); tap("Restore all"); allow()
        find(By.text("Trash is empty")); shot("14-trash-empty"); assertEquals(before, count())

        // Albums.
        tap("Albums"); find(By.text("Lakeshore")); find(By.text("Favorites")); shot("15-albums"); tap("Lakeshore"); find(By.desc("Back to Albums")); shot("16-album"); press("Back to Albums")
        press("New album"); find(By.clazz("android.widget.EditText")).text = "Winter"; shot("17-new-album"); tap("Choose photos")
        find(By.text("Add to Winter")); photos()[0].click(); tap("Add to Winter"); allow(); find(By.text("Moved 1 item to Winter"))
        tap("Albums"); find(By.text("Winter"))

        // Search.
        tap("Search photos and videos"); shot("18-search"); find(By.clazz("android.widget.EditText")).text = "receipt"
        find(By.textStartsWith("1 item")); shot("19-found"); press("Leave search")

        // Videos.
        tap("Videos"); find(By.descStartsWith("Video, ")); shot("20-videos"); find(By.descStartsWith("Video, ")).click()
        find(By.desc("Pause")).click(); find(By.desc("Play")); shot("21-player")
        press("One frame forward"); tap("Save frame"); find(By.text("Saved in the Gallery album")); made += savedFrames()
        press("Turn sound off"); find(By.desc("Turn sound on"))
        device.setOrientationLeft(); Thread.sleep(1500); find(By.desc("Play")); shot("22-player-wide")
        device.setOrientationNatural(); Thread.sleep(1000); press("Back")

        // Settings.
        press("Settings"); find(By.text("Search settings")); shot("23-settings"); tap("Privacy and access"); find(By.text("Internet")); shot("24-privacy"); press("Back")
        tap("Light and dark"); tap("Dark"); shot("25-dark-choice"); press("Back"); shot("26-settings-dark")
        find(By.scrollable(true)).fling(Direction.DOWN); tap("Support"); shot("27-support"); tap("Report a bug"); find(By.text("What went wrong?")); shot("28-report"); press("Back"); press("Back")
        find(By.scrollable(true)).fling(Direction.DOWN); tap("About"); find(By.text("Development")); shot("29-about"); press("Back"); press("Back")
        tap("Photos"); find(By.text("Today")); shot("30-photos-dark")

        // Another app asks for photos.
        app.startActivity(Intent(app, PickActivity::class.java).setAction(Intent.ACTION_GET_CONTENT).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        find(By.textStartsWith("Photos for")); photos()[0].click(); photos()[1].click()
        find(By.text("Add 2 items")); shot("31-picker"); press("Cancel")
        File(shots, "finished").writeText("The walk reached its end")
    }

    /** The view that other apps get has no place in it, while the photo itself keeps it. */
    @Test fun sharedPhotosLoseTheirPlace() {
        val hidden = MediaStore.getRedactedUri(app.contentResolver, made.first())
        assertNotNull(hidden)
        assertNull(app.contentResolver.openInputStream(hidden!!)!!.use { ExifInterface(it).latLong })
        assertNotNull(app.contentResolver.openInputStream(made.first())!!.use { ExifInterface(it).latLong })
        assertTrue(Library.hidesPlace)
    }
}
