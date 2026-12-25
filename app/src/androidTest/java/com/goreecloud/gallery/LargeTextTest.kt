// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

/** Every page with letters twice as large, the largest size that Android offers. */
@RunWith(AndroidJUnit4::class)
class LargeTextTest : Stage() {
    override fun prepare() { allowAll(); library(); shell("settings put system font_scale 2.0"); Thread.sleep(1500) }

    @After fun normal() { shell("settings put system font_scale 1.0") }

    @Test fun everyPageAtTwiceTheSize() {
        open()
        find(By.textStartsWith("Every photo")); shot("c01-welcome"); tap("Show my photos"); find(By.text("Continue")); shot("c02-albums"); tap("Continue")
        find(By.text("Make it yours")); shot("c03-extras"); tap("Open my photos"); find(By.text("Search starts here")); shot("c04-tip-1"); tap("Next"); find(By.text("Drag to any month")); shot("c05-tip-2"); tap("Next"); find(By.text("Hold to select")); shot("c06-tip-3"); tap("Done")
        find(By.text("Today")); shot("c07-photos"); photos()[0].click(); press("Show details"); shot("c08-details"); tap("Album"); find(By.textStartsWith("Move 1 item")); shot("c09-album-sheet"); device.pressBack(); gone("New album"); press("Back")
        find(By.text("Today")); photos()[0].longClick(); find(By.textStartsWith("1 selected")); shot("c10-selected"); tap("Trash"); allow(); find(By.textStartsWith("Moved 1 item"))
        tap("Trash"); find(By.text("Restore all")); shot("c11-trash"); tap("Empty trash"); find(By.text("Empty the Trash?")); shot("c12-empty"); tap("Keep them")
        tap("Restore all"); allow(); find(By.text("Trash is empty")); shot("c13-trash-empty")
        tap("Albums"); find(By.text("Lakeshore")); shot("c14-albums"); press("New album"); shot("c15-new-album"); tap("Cancel")
        tap("Search"); shot("c16-search"); find(By.clazz("android.widget.EditText")).text = "zzz"; find(By.text("Nothing found")); shot("c17-nothing"); press("Leave search")
        tap("Videos"); find(By.descStartsWith("Video, ")).click(); find(By.desc("Pause")).click(); find(By.desc("Play")); shot("c18-player")
        device.setOrientationLeft(); Thread.sleep(1500); find(By.desc("Play")); shot("c19-player-wide"); device.setOrientationNatural(); Thread.sleep(1000); press("Back")
        press("Settings"); find(By.text("Search settings")); shot("c20-settings"); reach("Privacy and access").click(); shot("c21-privacy"); press("Back")
        finished("everyPageAtTwiceTheSize")
    }
}
