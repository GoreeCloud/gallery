// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.ContentValues
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.regex.Pattern

/** More photos in Trash than Android takes in one question. */
@RunWith(AndroidJUnit4::class)
class LargeJobTest : Stage() {
    private val many = Library.ONE_QUESTION + 100

    override fun prepare() {
        allowAll()
        val tiny = ByteArrayOutputStream().also { Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        repeat(many) { i ->
            put(ContentValues().apply { put("_display_name", "Many_$i.jpg"); put("mime_type", "image/jpeg"); put("relative_path", "Pictures/Many/") }, false) { uri ->
                app.contentResolver.openOutputStream(uri)!!.use { it.write(tiny) }
            }
        }
        val away = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 1) }
        made.forEach { app.contentResolver.update(it, away, null, null) }
        assertEquals(0, count())
    }

    /** Two questions follow each other here and look the same, so each gets exactly one tap. */
    private fun once(words: String) {
        val button = By.text(Pattern.compile("(?i)$words"))
        val refused = By.textStartsWith("Android could not do this")
        look(100) { true.takeIf { device.hasObject(button) || device.hasObject(refused) } }
        if (device.hasObject(refused)) { shot("missing"); throw AssertionError("Android refused to ask: $words") }
        find(button); Thread.sleep(2000)
        val still = look(5) { device.findObject(button) }
        if (still == null) { shot("missing"); throw AssertionError("Android's question closed by itself before the answer: $words") }
        still.click(); Thread.sleep(1000)
    }

    @Test fun restoringMoreThanOneQuestionHolds() {
        open(); tap(if (Library.someAllowed) "Choose only some photos" else "Not now"); tap("Continue"); find(By.text("Show me three short tips")).click(); tap("Open my photos")
        tap("Trash"); find(By.textStartsWith("%,d items".format(many))); tap("Restore all"); once("allow")
        // The first part is back. Android now asks about the rest.
        look(400) { true.takeIf { count() == Library.ONE_QUESTION } }; assertEquals(Library.ONE_QUESTION, count())
        once("allow"); look(400) { true.takeIf { count() == many } }; find(By.text("Restored %,d items".format(many))); assertEquals(many, count())

        // A no in the middle stops there, and Gallery says how far it came.
        made.forEach { app.contentResolver.update(it, ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 1) }, null, null) }
        find(By.textStartsWith("%,d items".format(many))); tap("Restore all"); once("allow")
        look(400) { true.takeIf { count() == Library.ONE_QUESTION } }
        once("deny|don.t allow|cancel")
        find(By.text("Restored %,d of %,d items. The others are where they were".format(Library.ONE_QUESTION, many))); shot("d1-stopped-halfway")
        finished("restoringMoreThanOneQuestionHolds")
    }
}
