package com.goreecloud.gallery

import org.junit.Assert.*
import org.junit.Test

class GalleryDestinationIconsTest {
    @Test fun routesHaveDistinctPurposeMatchedVectors() {
        val expected = mapOf(
            "Photos" to R.drawable.gc_photo, "Albums" to R.drawable.gc_albums,
            "Favorites" to R.drawable.gc_favorite, "Trash" to R.drawable.gc_trash,
            "Privacy" to R.drawable.gc_shield)
        assertEquals(5, expected.values.toSet().size)
        expected.forEach { (label, icon) -> assertEquals(icon, galleryDestinationIcon(label)) }
    }
    @Test fun unknownRouteFailsClosed() {
        assertThrows(IllegalStateException::class.java) { galleryDestinationIcon("Other") }
    }
}
