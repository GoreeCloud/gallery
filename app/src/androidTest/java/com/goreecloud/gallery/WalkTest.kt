// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Goes through the whole app once, as a person would. */
@RunWith(AndroidJUnit4::class)
class WalkTest : Stage() {
    override fun prepare() { allowAll(); library() }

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
        reach("Support").click(); shot("27-support"); tap("Report a bug"); find(By.text("What went wrong?")); shot("28-report"); press("Back"); press("Back")
        reach("About").click(); find(By.text("Development")); shot("29-about"); press("Back"); press("Back")
        tap("Photos"); find(By.text("Today")); shot("30-photos-dark")

        // Another app asks for photos.
        app.startActivity(Intent(app, PickActivity::class.java).setAction(Intent.ACTION_GET_CONTENT).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        find(By.textStartsWith("Photos for")); photos()[0].click(); photos()[1].click()
        find(By.text("Add 2 items")); shot("31-picker"); press("Cancel")
        finished("walk")
    }

    /** The view that other apps get has no place in it, while the photo itself keeps it. */
    @Test fun sharedPhotosLoseTheirPlace() {
        if (android.os.Build.VERSION.SDK_INT < 31) { olderPhonesAskFirst(); return }
        val hidden = MediaStore.getRedactedUri(app.contentResolver, made.first())
        assertNotNull(hidden)
        assertNull(app.contentResolver.openInputStream(hidden!!)!!.use { ExifInterface(it).latLong })
        assertNotNull(app.contentResolver.openInputStream(made.first())!!.use { ExifInterface(it).latLong })
        assertTrue(Library.hidesPlace)
        finished("sharedPhotosLoseTheirPlace")
    }

    /** Android 11 can't take the place out. Nothing may leave before the person has read that. */
    private fun olderPhonesAskFirst() {
        assertFalse(Library.hidesPlace)
        (app.applicationContext as GalleryApp).choices.change { it.copy(setupDone = true) }
        open(); photos()[0].click(); tap("Share")
        find(By.text("Photos can show where they were taken")); shot("32-share-warning")
        assertEquals("Something left before the answer", app.packageName, device.currentPackageName)
        tap("Cancel"); find(By.desc("Show details"))
        finished("sharedPhotosLoseTheirPlace")
    }
}
