package com.goreecloud.gallery

import org.junit.Test
import org.junit.Assert.*

class VirtualCollectionsTest {
    private fun item(n: Int) = MediaEntry("content://media/external/images/media/$n", "Photo$n", "Camera", "image/jpeg", 10, 100, 20, 20)
    @Test fun createRenameAndDuplicateNames() {
        val a = requireNotNull(newCollection("Trips", emptyList()))
        assertNull(newCollection("trips", listOf(a)))
        assertFalse(validCollectionTitle(" "))
        assertFalse(validCollectionTitle("Bad\nname"))
        assertTrue(titleAvailable("TRIPS", listOf(a), a.id))
    }
    @Test fun membershipRequiresCurrentMetadataAndVisibleScope() {
        val a = item(1); val b = item(2)
        val group = requireNotNull(addCollectionMembers(requireNotNull(newCollection("Trips", emptyList())), listOf(a,b)))
        assertEquals(listOf(a,b), visibleCollection(group, listOf(a,b)))
        assertEquals(emptyList<MediaEntry>(), visibleCollection(group,listOf(a.copy(bytes=999))))
        assertEquals(listOf(b), visibleCollection(group,scopedCollection(listOf(a,b),setOf(a.uri),emptySet(),LibraryScope.Visible)))
        assertEquals(b, collectionCover(group.copy(cover=a.uri),listOf(b)))
        assertNull(removeCollectionMembers(group.copy(cover=a.uri),setOf(a.uri)).cover)
    }
    @Test fun roundTripAndMalformedRecordsFailClosed() {
        val a = item(1)
        val group = requireNotNull(addCollectionMembers(requireNotNull(newCollection("Family | 旅行",emptyList())),listOf(a))).copy(cover=a.uri)
        assertEquals(listOf(group), decodeCollections(encodeCollections(listOf(group))))
        assertNull(decodeCollections(setOf("v2|bad")))
        assertFalse(validCollections(listOf(group,group)))
    }
    @Test fun limitsAndDeduplication() {
        val group = requireNotNull(newCollection("Trips",emptyList()))
        val a = item(1)
        assertEquals(1, requireNotNull(addCollectionMembers(group,listOf(a,a))).members.size)
        assertNull(addCollectionMembers(group,(1..501).map(::item)))
        assertEquals(emptyMap<String,String>(),removeCollectionMembers(group,setOf(a.uri)).members)
    }
}
