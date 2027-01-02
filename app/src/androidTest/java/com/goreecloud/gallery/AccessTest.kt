// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** The app when a person allows no photos, or only some. */
@RunWith(AndroidJUnit4::class)
class AccessTest : Stage() {
    override fun prepare() = strangers("dog", "cake", "peaks", "lake", "sea")

    /** The first question of Android, answered with [answer]. */
    private fun ask(button: String, answer: String) {
        open(); tap(button)
        answer(answer, sign = "don.t allow|deny")
    }

    private fun setup() { find(By.text("Which albums belong in Photos?")); tap("Continue"); find(By.text("Show me three short tips")).click(); tap("Open my photos") }

    @Test fun withoutAnyPhotos() {
        ask("Show my photos", "don.t allow|deny")
        find(By.text("Not now")).click()
        find(By.textContains("see any albums yet")); shot("a1-no-albums"); setup()
        find(By.text("Gallery can\u2019t see your photos yet")); shot("a2-no-access")
        tap("Albums"); find(By.text("Allow photos and videos"))
        press("Settings"); tap("Privacy and access"); find(By.text("Not allowed")); shot("a3-privacy"); press("Back"); press("Back")
        // A person who changes their mind gets the photos right away.
        tap("Allow photos and videos"); answer("allow all|allow")
        tap("Photos"); photos(); shot("a4-after-yes")
        finished("withoutAnyPhotos")
    }

    @Test fun withOnlySomePhotos() {
        ask("Choose only some photos", "select photos.*|allow limited access|limited access")
        val offered = look { device.findObjects(By.desc(Pattern.compile("(?i)(photo|media).*taken.*"))).takeIf { it.size > 2 } } ?: run { shot("missing"); throw AssertionError("Android offered no photos") }
        offered[0].click(); offered[1].click()
        find(By.text(Pattern.compile("(?i)(allow|add|done).*"))).click()
        find(By.text("Which albums belong in Photos?")); find(By.text("2 items")); setup()
        find(By.text("You allowed 2 items.")); shot("b1-some")
        assertEquals(2, device.findObjects(By.descStartsWith("Photo, ")).size)
        // Android takes over again. It shows its question or its own photo list.
        tap("Choose more"); assertNotNull(look { true.takeIf { !device.hasObject(By.text("You allowed 2 items.")) || device.currentPackageName != app.packageName } })
        finished("withOnlySomePhotos")
    }
}
