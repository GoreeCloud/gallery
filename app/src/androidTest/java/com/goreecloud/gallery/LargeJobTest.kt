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

    @Test fun restoringMoreThanOneQuestionHolds() {
        open(); tap("Choose only some photos"); tap("Continue"); find(By.text("Show me three short tips")).click(); tap("Open my photos")
        tap("Trash"); tap("Restore all"); allow()
        // The first part is back. Android now asks about the rest.
        look { true.takeIf { count() == Library.ONE_QUESTION } }; assertEquals(Library.ONE_QUESTION, count())
        allow(); find(By.text("Restored %,d items".format(many))); assertEquals(many, count())

        // A no in the middle stops there, and Gallery says how far it came.
        made.forEach { app.contentResolver.update(it, ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 1) }, null, null) }
        find(By.text("Restore all")); tap("Restore all"); allow()
        look { true.takeIf { count() == Library.ONE_QUESTION } }
        answer("deny|don.t allow|cancel")
        find(By.text("Restored %,d of %,d items. The others are where they were".format(Library.ONE_QUESTION, many)))
        finished("restoringMoreThanOneQuestionHolds")
    }
}
