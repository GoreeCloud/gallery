package com.goreecloud.gallery
import org.junit.Assert.assertEquals
import org.junit.Test
class GalleryPolishTest {
    @Test fun itemCountUsesSingularOnlyForOne() {
        assertEquals("0 items", galleryItemCount(0))
        assertEquals("1 item", galleryItemCount(1))
        assertEquals("2 items", galleryItemCount(2))
    }
}
