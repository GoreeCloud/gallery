package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test

class GalleryPreferencesAndAlbumTrashTest {
    private fun media(id: Int, key: String = "volume/path", mime: String = "image/jpeg") =
        MediaEntry("content://media/external/images/media/$id", "Item$id", "Same label", mime, 10L, 20L, 1, 1, key)

    @Test fun roundedDefaultAndStoredChoices() {
        assertEquals(PhotoCorners.Soft, photoCornersFromPreference(null))
        assertEquals(PhotoCorners.Soft, photoCornersFromPreference("unknown"))
        assertEquals(8, photoCornersFromPreference("Rounded").radiusDp)
        assertEquals(0, photoCornersFromPreference("Square").radiusDp)
        assertEquals(14, photoCornersFromPreference("Soft").radiusDp)
    }
    @Test fun spacingAndSortingPreferences() {
        assertEquals(PhotoSpacing.Comfortable, photoSpacingFromPreference(null))
        assertEquals(7, photoSpacingFromPreference("bad").gapDp)
        assertEquals(10, photoSpacingFromPreference("Spacious").gapDp)
        assertEquals(TimelineOrder.Newest, timelineOrderFromPreference(null))
        val day1 = MediaDay(java.time.LocalDate.of(2026,12,3), listOf(media(1), media(2)))
        val day2 = MediaDay(java.time.LocalDate.of(2026,12,2), listOf(media(3)))
        val unknown = MediaDay(null, listOf(media(4)))
        val days = listOf(day1, day2, unknown)
        assertEquals(days, orderedMediaDays(days, TimelineOrder.Newest))
        assertEquals(listOf(day2, day1.copy(entries = day1.entries.reversed()), unknown),
            orderedMediaDays(days, TimelineOrder.Oldest))
    }
    @Test fun hiddenScopeAndAlbumTrashProtection() {
        val a = media(1)
        val b = media(2)
        val marks = setOf(b.uri, "absent")
        assertEquals(listOf(a), scopedGalleryMedia(listOf(a,b), marks, false))
        assertEquals(listOf(b), scopedGalleryMedia(listOf(a,b), marks, true))
        assertTrue(albumContainsHidden(requireNotNull(planAlbumTrash(listOf(a,b), a.albumKey)), marks))
        assertFalse(albumContainsHidden(requireNotNull(planAlbumTrash(listOf(a), a.albumKey)), marks))
        assertTrue(scopedGalleryMedia(emptyList(), marks, true).isEmpty())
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
    @Test fun exactSelectionRejectsMissingDuplicateAndOversizedTargets() {
        val a = media(1)
        val b = media(2)
        assertEquals(listOf(a,b), exactMediaSelection(listOf(a,b), setOf(a.uri,b.uri)))
        assertNull(exactMediaSelection(listOf(a), setOf(a.uri,b.uri)))
        assertNull(exactMediaSelection(listOf(a,a), setOf(a.uri,b.uri)))
        assertNull(exactMediaSelection(listOf(a,b), setOf(a.uri,b.uri), 1))
        assertNull(exactMediaSelection(listOf(a), emptySet()))
    }
    @Test fun batchMarksAreIdempotentAndPreserveUnrelatedEntries() {
        val existing = setOf("hidden", "keep")
        val added = updatedMediaMarks(existing, setOf("hidden","new"), true)
        assertEquals(setOf("hidden","keep","new"), added)
        assertEquals(added, updatedMediaMarks(added, setOf("new"), true))
        assertEquals(setOf("keep"), updatedMediaMarks(added, setOf("hidden","new"), false))
    }
    @Test fun archiveAndHiddenScopesAreDisjoint() {
        val a = media(1); val b = media(2); val c = media(3); val d = media(4)
        val items = listOf(a,b,c,d)
        val hidden = setOf(b.uri,d.uri); val archived = setOf(c.uri,d.uri)
        assertEquals(listOf(a), scopedCollection(items,hidden,archived,LibraryScope.Visible))
        assertEquals(listOf(c), scopedCollection(items,hidden,archived,LibraryScope.Archive))
        assertEquals(listOf(b,d), scopedCollection(items,hidden,archived,LibraryScope.Hidden))
    }
    @Test fun selectionCanBecomeEmptyAndRejectsOverflow() {
        assertEquals(emptySet<String>(), toggleSelection(setOf("a"),"a"))
        assertEquals(setOf("a","b"), toggleSelection(setOf("a"),"b"))
        assertEquals(setOf("a"), toggleSelection(setOf("a"),"b",1))
    }
    @Test fun swipeThresholdAndZoomProtection() {
        assertEquals(1, swipeDirection(-100f, 10f, 72f, false, false))
        assertEquals(-1, swipeDirection(100f, 10f, 72f, false, false))
        assertEquals(0, swipeDirection(40f, 0f, 72f, false, false))
        assertEquals(0, swipeDirection(100f, 90f, 72f, false, false))
        assertEquals(0, swipeDirection(100f, 0f, 72f, true, false))
        assertEquals(0, swipeDirection(100f, 0f, 72f, false, true))
    }
    @Test fun emptyDuplicateAndOversizedPlansAreRejected() {
        assertNull(planAlbumTrash(emptyList(), "volume/path"))
        assertNull(planAlbumTrash(listOf(media(1),media(1)), "volume/path"))
        assertNull(planAlbumTrash((1..ALBUM_TRASH_LIMIT+1).map { media(it) }, "volume/path"))
        assertEquals(ALBUM_TRASH_LIMIT, planAlbumTrash((1..ALBUM_TRASH_LIMIT).map { media(it) }, "volume/path")?.entries?.size)
    }
}
