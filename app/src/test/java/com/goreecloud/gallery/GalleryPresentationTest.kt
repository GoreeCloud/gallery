package com.goreecloud.gallery

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class GalleryPresentationTest {
    @Test fun recentDateLabelsAreHonest() {
        val today = LocalDate.of(2026,12,4)
        assertEquals("Today", galleryDayLabel(today,today))
        assertEquals("Yesterday", galleryDayLabel(today.minusDays(1),today))
        assertEquals("Unknown date", galleryDayLabel(null,today))
    }
}
