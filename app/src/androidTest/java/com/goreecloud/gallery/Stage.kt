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
 * Tools for tests that use the real app with made-up pictures and keep a picture of every screen.
 * They stop before they do anything on a real phone or where photos already exist, and they remove only what they made.
 */
abstract class Stage {
    protected val tools = InstrumentationRegistry.getInstrumentation()
    protected val app = tools.targetContext
    protected val device = UiDevice.getInstance(tools)
    // On Android 11 even the debug app identity may not be able to read the
    // emulated external storage from an adb run-as process. Keep test evidence
    // in private app storage on this version and export it through run-as.
    protected val shots = File(if (android.os.Build.VERSION.SDK_INT == 30) app.filesDir else app.getExternalFilesDir(null), "shots")
    protected val made = ArrayList<Uri>()
    private val copied = ArrayList<String>()
    protected var ready = false; private set
    private val unnamed = LinkedHashSet<String>()

    @Before fun start() {
        assumeTrue("Only for an emulator", android.os.Build.HARDWARE.contains("ranchu"))
        assumeTrue("Only where there are no photos yet", shell("content query --uri content://media/external/images/media --projection _id").startsWith("No result"))
        ready = true
        shots.mkdirs()
        prepare()
    }

    /** What the phone looks like before the test. */
    protected abstract fun prepare()

    protected fun allowAll() {
        if (android.os.Build.VERSION.SDK_INT < 33) { shell("pm grant ${app.packageName} android.permission.READ_EXTERNAL_STORAGE"); return }
        shell("pm grant ${app.packageName} android.permission.READ_MEDIA_IMAGES")
        shell("pm grant ${app.packageName} android.permission.READ_MEDIA_VIDEO")
    }

    /** Lets the test app show widgets on its own small home screen. */
    protected fun grant() { shell("appwidget grantbind --package com.goreecloud.gallery.test --user 0") }

    /** Photos from more than a year in four albums, and three videos. */
    protected fun library() {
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

    /** Photos that belong to nobody, as if a camera app that is gone had made them. The app can't see these by itself. */
    protected fun strangers(vararg pictures: String) = pictures.forEachIndexed { i, picture ->
        // Android 11 keeps even the shell outside another app's Android/data.
        // Stage a non-media temporary file in shared Android/media on that version,
        // then let shell copy it so the final photo does not belong to Gallery.
        val stage = if (android.os.Build.VERSION.SDK_INT == 30) app.externalMediaDirs.first() else shots
        check(stage.isDirectory || stage.mkdirs())
        val from = File.createTempFile("gallery-stranger-", ".bin", stage)
        val to = "/storage/emulated/0/DCIM/Camera/Gallery_test_$i.jpg"
        copied += to
        try {
            from.outputStream().use { check(source(picture)!!.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(from.readBytes()).joinToString("") { "%02x".format(it) }
            shell("mkdir -p /storage/emulated/0/DCIM/Camera")
            shell("cp ${from.path} $to")
            assertEquals("Shell did not copy the prepared foreign photo", digest, shell("sha256sum $to").trim().substringBefore(' '))
        } finally { from.delete() }
        shell("content call --uri content://media --method scan_file --arg $to")
    }.also {
        val listed = look(60) { shell("content query --uri content://media/external/images/media --projection _id").lines().count { it.startsWith("Row") }.takeIf { it == pictures.size } }
        assertNotNull("The test phone did not list the prepared photos", listed)
    }

    /** Only the pictures this test made. Never a whole library. */
    @After fun clean() {
        if (!ready) return
        val left = made.filter { uri -> runCatching { app.contentResolver.delete(uri, null, null) }.onFailure { println("$uri: $it") }.isFailure }
        // Android can take back the right to delete. The test phone then removes these same items, one by one.
        left.forEach { shell("content delete --uri $it") }
        copied.forEach { path -> shell("rm $path"); shell("content call --uri content://media --method scan_file --arg $path") }
    }

    protected fun count(): Int = app.contentResolver.query(MediaStore.Files.getContentUri("external"), arrayOf("_id"), "media_type IN (1, 3)", null, null)!!.use { it.count }

    /** The photos that Gallery itself saved from a video during this walk. */
    protected fun savedFrames(): List<Uri> = app.contentResolver.query(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf("_id"), "relative_path = ? AND owner_package_name = ?", arrayOf("Pictures/Gallery/", app.packageName), null,
    )!!.use { row -> buildList { while (row.moveToNext()) add(android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, row.getLong(0))) } }.also { assertEquals(1, it.size) }

    protected fun source(name: String): Bitmap? {
        val id = app.resources.getIdentifier("welcome_$name", "drawable", app.packageName)
        return if (id != 0) BitmapFactory.decodeResource(app.resources, id)
        else runCatching { tools.context.assets.open("$name.webp").use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }

    protected fun put(values: ContentValues, video: Boolean, write: (Uri) -> Unit) {
        val home = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        values.put(MediaStore.MediaColumns.IS_PENDING, 1)
        val uri = app.contentResolver.insert(home, values)!!
        made += uri
        write(uri)
        values.clear(); values.put(MediaStore.MediaColumns.IS_PENDING, 0); app.contentResolver.update(uri, values, null, null)
    }

    protected fun photo(picture: String, name: String, folder: String, taken: LocalDateTime) {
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

    protected fun film(name: String) = put(ContentValues().apply { put("_display_name", name); put("mime_type", "video/mp4"); put("relative_path", "DCIM/Camera/") }, true) { uri ->
        app.contentResolver.openOutputStream(uri)!!.use { out -> tools.context.assets.open("candles.mp4").use { it.copyTo(out) } }
    }

    protected fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(tools.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    /** Android keeps a copy of the screen for tests, and that copy can be old. So every look starts fresh. */
    protected fun <T> look(times: Int = 40, what: () -> T?): T? {
        repeat(times) { if (android.os.Build.VERSION.SDK_INT >= 34) tools.uiAutomation.clearCache(); what()?.let { return it }; Thread.sleep(200) }
        return null
    }
    /** A slow test phone can say that its own system is late. That says nothing about Gallery, and it covers the app. */
    private fun calm() { if (device.hasObject(By.textContains("isn't responding"))) device.findObject(By.text("Wait"))?.click() }
    protected fun find(what: BySelector): UiObject2 = look(100) { calm(); device.findObject(what) } ?: run { shot("missing"); throw AssertionError("Not on the screen: $what") }
    /** Read the count through accessibility. Older UiAutomator may still hold the
     * previous count after the visual selection changes, so refresh the real node. */
    protected fun selected(count: Int) {
        val words = "$count selected"
        fun matches(value: CharSequence?): Boolean = value?.toString()?.let { it == words || it.startsWith("$words,") } == true
        val ready = look(100) {
            val fromDevice = try {
                listOf(By.textStartsWith(words), By.descStartsWith(words)).any { selector ->
                    device.findObject(selector)?.let { matches(it.text) || matches(it.contentDescription) } == true
                }
            } catch (_: androidx.test.uiautomator.StaleObjectException) { false }
            if (fromDevice) true
            else {
                val root = tools.uiAutomation.rootInActiveWindow
                val found = root?.findAccessibilityNodeInfosByText("selected").orEmpty()
                val present = found.any { node ->
                    node.refresh() && node.isVisibleToUser && (matches(node.text) || matches(node.contentDescription))
                }
                true.takeIf { present }
            }
        }
        if (ready == null) { shot("missing"); throw AssertionError("The screen reader could not read $words") }
    }
    protected fun tap(text: String) = find(By.text(text)).click()
    protected fun reach(text: String): UiObject2 {
        repeat(6) { if (look(3) { device.findObject(By.text(text)) } == null) device.findObject(By.scrollable(true))?.apply { setGestureMarginPercentage(.22f) }?.scroll(Direction.DOWN, .6f) }
        return find(By.text(text))
    }
    /** Also waits until the page that held the text has slid away. Until then it catches every tap. */
    protected fun gone(text: String) {
        assertNotNull("$text stayed", look { true.takeIf { !device.hasObject(By.text(text)) } })
        device.waitForIdle(1500); Thread.sleep(700)
    }
    protected fun press(label: String) = find(By.desc(label)).click()
    protected fun shot(name: String) {
        device.waitForIdle(1500); Thread.sleep(700)
        device.takeScreenshot(File(shots, "$name.png"))
        if (name == "missing") runCatching { device.dumpWindowHierarchy(File(shots, "$name.xml")) }
        checkNames(name)
    }

    /** A screen reader reads the words of a button. A button without words would be silent. */
    private fun checkNames(screen: String) {
        look { true }
        val sliver = 24 * app.resources.displayMetrics.density
        fun UiObject2.speaks(): Boolean = !text.isNullOrBlank() || !contentDescription.isNullOrBlank() || children.any { it.speaks() }
        runCatching { device.findObjects(By.clickable(true).pkg(Pattern.compile(Pattern.quote(app.packageName) + "(\\.test)?"))) }.getOrDefault(emptyList()).forEach { part ->
            // The words of a card can be out of sight below the edge, the bar or a message. Less than 24 dp of a part is a rest that the keyboard or an edge left over.
            runCatching { if (!part.speaks() && part.visibleBounds.height() >= sliver && part.visibleBounds.bottom < device.displayHeight * .76) unnamed += "$screen: ${part.className} at ${part.visibleBounds.toShortString()}" }
        }
    }

    /** The last step of a test. Without it, the script that runs the tests reports a failure. */
    protected fun finished(test: String) {
        assertEquals("Buttons that a screen reader can't name", emptyList<String>(), unnamed.toList())
        File(shots, "finished-$test").writeText("The test reached its end")
    }
    protected fun photos() = look { device.findObjects(By.descStartsWith("Photo, ")).takeIf { it.size > 2 } }!!
    protected fun open() = app.startActivity(app.packageManager.getLaunchIntentForPackage(app.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

    /** Answers Android's own question with yes. */
    protected fun allow() = answer("allow|move to trash|yes")

    /** Android ignores a tap that comes too soon after its question appears. So this taps until the question is gone. */
    protected fun answer(words: String, sign: String = words) {
        val button = By.text(Pattern.compile("(?i)$words")); val question = By.text(Pattern.compile("(?i)$sign"))
        find(button)
        // A second tap comes late, because it could land on what opens after the question.
        val done = look(6) {
            Thread.sleep(700); runCatching { device.findObject(button)?.click() }
            look(20) { true.takeIf { !device.hasObject(question) } }
        }
        if (done == null) { shot("missing"); throw AssertionError("Android's question stayed: $words") }
    }

}
