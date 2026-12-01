package com.goreecloud.gallery
import org.junit.Assert.*
import org.junit.Test
class MediaLibraryTest {
    private val photo = MediaEntry("content://images/1","Birthday.jpg","Camera","image/jpeg",5,100,10,10)
    private val video = MediaEntry("content://videos/1","Birthday.mp4","Movies","video/mp4",8,200,10,10)
    private val all = listOf(photo,video)
    @Test fun newestFirst() = assertEquals(listOf(video,photo),filterMedia(all,"",MediaFilter.All,emptySet()))
    @Test fun searchTrimAndIgnoreCase() = assertEquals(listOf(photo),filterMedia(all," CAMERA ",MediaFilter.All,emptySet()))
    @Test fun videoOnly() = assertEquals(listOf(video),filterMedia(all,"",MediaFilter.Videos,emptySet()))
    @Test fun favoriteDoesNotCollideAcrossCollections() = assertEquals(listOf(photo),filterMedia(all,"",MediaFilter.Favorites,setOf(photo.uri)))
    @Test fun albumAndFilterIntersect() = assertTrue(filterMedia(all,"",MediaFilter.Videos,emptySet(),"Camera").isEmpty())
}
