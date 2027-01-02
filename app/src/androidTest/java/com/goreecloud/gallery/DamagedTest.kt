// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

/**
 * Files that are cut off, empty, mislabeled or far too large. This test runs inside the app, so a crash of the app ends it
 * and counts as a failure.
 */
@RunWith(AndroidJUnit4::class)
class DamagedTest : Stage() {
    /** What the viewer has to do: show the picture, say that it can't, or either one. */
    private enum class Then { Shows, Refuses, Either }
    private class Odd(val name: String, val then: Then, val uri: Uri, val sum: ByteArray)
    private val odd = ArrayList<Odd>()

    override fun prepare() {
        allowAll()
        (app.applicationContext as GalleryApp).choices.change { it.copy(setupDone = true, videosInPhotos = true) }
        val photo = ByteArrayOutputStream().also { source("lake")!!.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        val png = ByteArrayOutputStream().also { source("sea")!!.compress(Bitmap.CompressFormat.PNG, 90, it) }.toByteArray()
        val film = tools.context.assets.open("candles.mp4").use { it.readBytes() }
        val noise = ByteArray(40_000).also { java.util.Random(7).nextBytes(it) }
        // The date in the name puts them in this order, the newest one first.
        file("IMG_20260112_120000_good.jpg", Then.Shows, photo)
        file("IMG_20260111_120000_cut off.jpg", Then.Either, photo.copyOf(photo.size * 2 / 5))
        file("IMG_20260110_120000_noise.jpg", Then.Refuses, noise)
        file("IMG_20260109_120000_empty.jpg", Then.Refuses, ByteArray(0))
        file("IMG_20260108_120000_really a png.jpg", Then.Shows, png)
        file("IMG_20260107_120000_really a video.jpg", Then.Refuses, film)
        file("IMG_20260106_120000_only a beginning.png", Then.Refuses, png.copyOf(30))
        file("IMG_20260105_120000_huge.png", Then.Shows, huge(16_000))
        file("IMG_20260104_120000_\u202Egpj.eman \uD83C\uDF82 ${"long ".repeat(20)}.jpg", Then.Shows, photo)
        file("VID_20260103_120000_text.mp4", Then.Refuses, "This is not a video.".repeat(200).toByteArray())
        file("VID_20260102_120000_cut off.mp4", Then.Either, film.copyOf(film.size / 2))
    }

    private fun sum(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun file(name: String, then: Then, bytes: ByteArray) {
        val type = when { name.endsWith(".mp4") -> "video/mp4"; name.endsWith(".png") -> "image/png"; else -> "image/jpeg" }
        put(ContentValues().apply { put("_display_name", name); put("mime_type", type); put("relative_path", "DCIM/Camera/") }, type == "video/mp4") { uri ->
            app.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
            odd += Odd(name, then, uri, sum(bytes))
        }
    }

    /** A black picture with [side] by [side] dots. The file is small, but unpacked at full size it would need a gigabyte. */
    private fun huge(side: Int): ByteArray {
        val out = ByteArrayOutputStream(); val to = DataOutputStream(out)
        to.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        fun part(kind: String, body: ByteArray) {
            val all = kind.toByteArray() + body
            to.writeInt(body.size); to.write(all); to.writeInt(CRC32().apply { update(all) }.value.toInt())
        }
        part("IHDR", ByteArrayOutputStream().also { h -> DataOutputStream(h).run { writeInt(side); writeInt(side); write(byteArrayOf(1, 0, 0, 0, 0)) } }.toByteArray())
        val packed = ByteArrayOutputStream()
        DeflaterOutputStream(packed, Deflater(1)).use { z -> val line = ByteArray(1 + side / 8); repeat(side) { z.write(line) } }
        part("IDAT", packed.toByteArray()); part("IEND", ByteArray(0))
        return out.toByteArray()
    }

    @Test fun oddFiles() {
        open()
        val first = look(100) { device.findObjects(By.descStartsWith("Photo, ")).takeIf { it.size > 3 } }
        assertNotNull("The odd files are not in Photos", first); Thread.sleep(3000); shot("j01-grid"); first!![0].click()
        odd.forEachIndexed { i, file ->
            find(By.desc("Show details")); Thread.sleep(1500)
            val video = file.name.endsWith(".mp4")
            press("Show details"); val name = find(By.textContains(file.name.substring(4, 19))).text
            assertEquals("The photos are in another order", i, odd.indexOfFirst { it.name.substring(4, 19) in name }); press("Hide details"); gone("Name")
            val refusal = if (video) "Gallery can’t play this video" else "Gallery can’t open this photo"
            if (video) press("Play video")
            if (file.then != Then.Shows) Thread.sleep(2500)
            when (file.then) {
                Then.Refuses -> { find(By.text(refusal)); shot("j%02d-refused".format(i + 2)) }
                Then.Shows -> {
                    assertEquals("${file.name} should open", null, look(10) { device.findObject(By.text(refusal)) })
                    // Two taps ask for the sharp version, which is the largest one that Gallery ever makes.
                    val x = device.displayWidth / 2; val y = device.displayHeight / 2
                    device.click(x, y); Thread.sleep(80); device.click(x, y); Thread.sleep(3000); shot("j%02d-larger".format(i + 2))
                    device.click(x, y); Thread.sleep(80); device.click(x, y); Thread.sleep(1500)
                }
                Then.Either -> shot("j%02d-cut".format(i + 2))
            }
            if (video) {
                if (file.then == Then.Refuses) { tap("Save frame"); find(By.text("This frame could not be saved")); press("Play"); find(By.text(refusal)) }
                press("Back")
            }
            if (i < odd.lastIndex) { find(By.desc("Show details")); device.swipe(device.displayWidth * 5 / 6, device.displayHeight / 2, device.displayWidth / 8, device.displayHeight / 2, 12); Thread.sleep(900) }
        }
        press("Back"); find(By.text("Search photos and videos"))
        for (file in odd) assertArrayEquals("${file.name} was changed", file.sum, sum(app.contentResolver.openInputStream(file.uri)!!.use { it.readBytes() }))
        finished("oddFiles")
    }
}
