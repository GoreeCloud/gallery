// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The app with a keyboard alone. Nothing here touches the screen. */
@RunWith(AndroidJUnit4::class)
class KeyboardTest : Stage() {
    private val gallery get() = app.applicationContext as GalleryApp

    override fun prepare() { allowAll(); library(); gallery.choices.change { it.copy(setupDone = true) } }

    private fun type(vararg keys: Int) = keys.forEach { device.pressKeyCode(it); Thread.sleep(350) }
    private fun words(part: UiObject2): String = listOfNotNull(part.text, part.contentDescription).joinToString(" ") + part.children.joinToString("") { " " + words(it) }
    private fun focusWords(part: AccessibilityNodeInfo): String {
        if (!part.refresh() || !part.isVisibleToUser) return ""
        return (listOfNotNull(part.text, part.contentDescription).joinToString(" ") + (0 until part.childCount).joinToString("") { index ->
            " " + (part.getChild(index)?.let(::focusWords).orEmpty())
        }).trim()
    }
    private fun focused(): String = look(5) {
        // UiAutomator can cache an old focused node. Read the actual input focus, not accessibility
        // focus or the mere presence of a button. The next Enter must still open the expected page.
        runCatching {
            val node = tools.uiAutomation.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            val actual = node?.takeIf { it.packageName?.toString() == app.packageName && it.refresh() && it.isFocused }?.let(::focusWords)
            actual?.takeIf { it.isNotBlank() }
                ?: device.findObject(By.focused(true).pkg(app.packageName))?.let(::words)?.trim()?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }.orEmpty()
    /** Presses a key until the part with these words has the focus. */
    private fun toward(text: String, back: Boolean = false, most: Int = 40) {
        val seen = ArrayList<String>()
        repeat(most) { focused().let { if (text in it) return; seen += it }; device.pressKeyCode(KeyEvent.KEYCODE_TAB, if (back) KeyEvent.META_SHIFT_ON else 0); Thread.sleep(350) }
        shot("missing"); throw AssertionError("The keyboard never reached $text. It went to $seen")
    }
    private fun shown(): String = look(40) {
        try { device.findObject(By.descStartsWith("Photo, "))?.contentDescription }
        catch (_: androidx.test.uiautomator.StaleObjectException) { null }
    } ?: throw AssertionError("No current photo description could be read")
    private fun changed(from: String) = assertNotNull("The photo stayed the same: $from", look { true.takeIf { runCatching { shown() != from }.getOrDefault(false) } })

    @Test fun withoutTouching() {
        open(); find(By.text("Today"))
        toward("Photo, "); shot("k01-focus"); type(KeyEvent.KEYCODE_ENTER); find(By.desc("Show details"))

        // In a photo.
        val first = shown()
        type(KeyEvent.KEYCODE_DPAD_RIGHT); changed(first); val second = shown()
        type(KeyEvent.KEYCODE_DPAD_RIGHT); changed(second); type(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT)
        assertNotNull("Going back did not end at the first photo", look { true.takeIf { runCatching { shown() == first }.getOrDefault(false) } })
        // There is nothing before the newest photo, and the arrow does not jump to a button.
        type(KeyEvent.KEYCODE_DPAD_LEFT); assertTrue(shown() == first); assertTrue("The arrow left the photo: ${focused()}", focused().startsWith("Photo, "))
        type(KeyEvent.KEYCODE_I); find(By.textContains("Test camera")); shot("k02-details"); type(KeyEvent.KEYCODE_I); find(By.desc("Show details"))
        type(KeyEvent.KEYCODE_F); find(By.desc("Remove from favorites")); type(KeyEvent.KEYCODE_F); find(By.desc("Add to favorites"))
        device.waitForIdle(1500); Thread.sleep(700); val small = tools.uiAutomation.takeScreenshot()
        type(KeyEvent.KEYCODE_ENTER); device.waitForIdle(1500); Thread.sleep(700); shot("k03-larger")
        assertFalse("Enter did not make the photo larger", small.sameAs(tools.uiAutomation.takeScreenshot()))
        // A larger photo does not get in the way of the next one.
        type(KeyEvent.KEYCODE_DPAD_RIGHT); changed(first)
        val before = count(); type(KeyEvent.KEYCODE_FORWARD_DEL); answer("don.t allow|deny|cancel|no"); find(By.text("Nothing was changed")); assertTrue(count() == before)
        // The buttons are in reach too.
        toward("Share"); type(KeyEvent.KEYCODE_BACK); find(By.text("Search photos and videos"))

        // Picking several photos.
        toward("Photo, "); type(KeyEvent.KEYCODE_SPACE); find(By.textStartsWith("1 selected"))
        type(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_SPACE); selected(2); shot("k04-picked")
        type(KeyEvent.KEYCODE_SPACE); find(By.textStartsWith("1 selected")); type(KeyEvent.KEYCODE_BACK); find(By.text("Albums"))

        // The menu of an album.
        // A tab must expose the label on the focusable control, even on Android 11.
        for (name in listOf("Photos", "Videos", "Albums", "Trash")) find(By.desc(name))
        toward("Albums", most = 80); type(KeyEvent.KEYCODE_ENTER); find(By.text("Lakeshore"))
        toward("Lakeshore"); type(KeyEvent.KEYCODE_SPACE); find(By.text("Share")); shot("k05-menu")
        toward("Delete album", most = 12); repeat(4) { type(KeyEvent.KEYCODE_TAB) }; type(KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue("The keyboard got behind the menu: ${focused()}", "Delete album" in focused())
        toward("Pin", back = true, most = 12); type(KeyEvent.KEYCODE_ENTER); find(By.desc("Pinned")); shot("k06-pinned")
        finished("withoutTouching")
    }
}
