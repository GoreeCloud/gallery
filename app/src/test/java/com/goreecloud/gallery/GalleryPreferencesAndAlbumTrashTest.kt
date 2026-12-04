package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test

class GalleryPreferencesAndAlbumTrashTest {
    private fun media(id: Int, key: String = "volume/path", mime: String = "image/jpeg") =
        MediaEntry("content://media/external/images/media/$id", "Item$id", "Same label", mime, 10L, 20L, 1, 1, key)

    @Test fun roundedDefaultAndStoredChoices() {
        assertEquals(PhotoCorners.Rounded, photoCornersFromPreference(null))
        assertEquals(PhotoCorners.Rounded, photoCornersFromPreference("unknown"))
        assertEquals(8, photoCornersFromPreference("Rounded").radiusDp)
        assertEquals(0, photoCornersFromPreference("Square").radiusDp)
        assertEquals(14, photoCornersFromPreference("Soft").radiusDp)
    }
    @Test fun albumPlanUsesExactIdentityAndAllMediaTypes() {
        val a = media(1)
        val b = media(2, mime = "video/mp4")
        val other = media(3, key = "other/path")
        val plan = requireNotNull(planAlbumTrash(listOf(b, other, a), a.albumKey))
        assertEquals(listOf(a,b), plan.entries)
        assertTrue(albumTrashStillMatches(plan, listOf(other,a,b)))
        assertFalse(albumTrashStillMatches(plan, listOf(a,other)))
        assertFalse(albumTrashStillMatches(plan, listOf(a,b,media(4))))
        assertFalse(albumTrashStillMatches(plan, listOf(a,b.copy(bytes = 99L))))
    }
    @Test fun emptyDuplicateAndOversizedPlansAreRejected() {
        assertNull(planAlbumTrash(emptyList(), "volume/path"))
        assertNull(planAlbumTrash(listOf(media(1),media(1)), "volume/path"))
        assertNull(planAlbumTrash((1..ALBUM_TRASH_LIMIT+1).map { media(it) }, "volume/path"))
        assertEquals(ALBUM_TRASH_LIMIT, planAlbumTrash((1..ALBUM_TRASH_LIMIT).map { media(it) }, "volume/path")?.entries?.size)
    }
}
