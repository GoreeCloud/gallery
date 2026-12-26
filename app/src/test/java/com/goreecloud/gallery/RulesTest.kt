// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class RulesTest {
    private val zone = ZoneId.of("America/Chicago")
    private val today = LocalDate.of(2026, 12, 25) // A Friday.
    private var next = 1L

    private fun at(day: String, time: String = "12:00", name: String = "a.jpg", album: String = "Camera", video: Boolean = false): Media {
        val taken = LocalDateTime.parse("${day}T$time").atZone(zone).toInstant().toEpochMilli()
        return Media(next++, video, name, "DCIM/$album/", album.hashCode().toLong(), album, taken, 0, 1000)
    }

    private fun titles(vararg days: String, now: LocalDate = today) =
        sectionsOf(days.map { at(it) }, now, zone, Locale.US).map { it.title + " / " + it.detail }

    @Test fun datesReadLikeSpeech() {
        assertEquals(
            listOf(
                "Today / Friday, December 25", "Yesterday / Thursday, December 24", "Earlier this week / December 21 to 22",
                "Last weekend / December 19 to 20", "Earlier this month / December 1 to 18", "November / 1 item", "December 2025 / 2 items",
            ),
            titles("2026-12-25", "2026-12-24", "2026-12-22", "2026-12-21", "2026-12-20", "2026-12-19", "2026-12-18", "2026-12-01", "2026-11-30", "2025-12-25", "2025-12-02"),
        )
    }

    @Test fun datesAroundMondayAndNewYear() {
        assertEquals(listOf("Today / Monday, December 21", "Yesterday / Sunday, December 20", "Last weekend / Saturday, December 19"), titles("2026-12-21", "2026-12-20", "2026-12-19", now = LocalDate.of(2026, 12, 21)))
        assertEquals(listOf("Last weekend / Saturday, January 1", "December 2027 / 1 item"), titles("2028-01-01", "2027-12-31", now = LocalDate.of(2028, 1, 4)))
        assertEquals("Dated in the future", sectionsOf(listOf(at("2031-01-01")), today, zone, Locale.US).single().title)
    }

    @Test fun aLateEveningStaysOnItsOwnDay() {
        assertEquals(listOf("Today / Friday, December 25", "Yesterday / Thursday, December 24"), sectionsOf(listOf(at("2026-12-25", "00:01"), at("2026-12-24", "23:59")), today, zone, Locale.US).map { it.title + " / " + it.detail })
    }

    /** Every picture shows exactly once, in order, and no two overlap. */
    @Test fun tilesFillTheirRows() {
        for (columns in 3..7) for (plain in listOf(true, false)) for (count in 1..60) {
            val items = (0 until count).map { at("2026-12-25") }
            val blocks = blocksOf(listOf(Section("k", "Title", "", items)), columns, plain).drop(1).map { it as Block.Tiles }
            assertEquals(items, blocks.flatMap { b -> b.tiles.map { it.media } })
            blocks.forEachIndexed { i, block ->
                val used = HashSet<Pair<Int, Int>>()
                block.tiles.forEach { t -> for (x in t.column until t.column + t.wide) for (y in t.row until t.row + t.tall) { assertTrue(x < columns && y < block.rows); assertTrue(used.add(x to y)) } }
                if (i < blocks.lastIndex) assertEquals("columns $columns count $count", columns * block.rows, used.size)
                assertEquals(i == 0, block.first)
            }
        }
    }

    @Test fun aSectionWithoutATitleHasNoHeading() {
        assertTrue(blocksOf(listOf(Section("trash", "", "", listOf(at("2026-12-25")))), plain = true).single() is Block.Tiles)
    }

    @Test fun searchNeedsEveryWord() {
        val birthday = at("2026-12-25", name = "IMG_1.jpg", album = "Birthdays")
        val receipt = at("2026-06-03", name = "Paint receipt.jpg", album = "Receipts")
        val film = at("2025-06-04", name = "VID_2.mp4", video = true)
        val all = listOf(birthday, receipt, film)
        fun hits(text: String) = search(text, all, setOf(receipt.mark), today, zone, Locale.US)
        assertEquals(listOf(birthday), hits("birth"))
        assertEquals(listOf(receipt, film), hits("June"))
        assertEquals(listOf(receipt), hits("june 2026"))
        assertEquals(listOf(receipt), hits("wednesday, 3"))
        assertEquals(listOf(film), hits("videos 2025"))
        assertEquals(listOf(receipt), hits("FAVORITES"))
        assertEquals(listOf(birthday), hits("today"))
        assertEquals(emptyList<Media>(), hits("paint december"))
        assertEquals(emptyList<Media>(), hits("   "))
    }

    @Test fun settingsSurviveAFile() {
        val before = Choices(look = Look.Dark, videosInPhotos = true, hiddenAlbums = setOf("DCIM/Screenshots/"), favorites = setOf("DCIM/Camera/a \"b\".jpg"), soundOn = false)
        val after = Choices(setupDone = true, favorites = setOf("x")).withFile(before.toFile())
        assertEquals(before.copy(setupDone = true, favorites = before.favorites + "x"), after)
        for (bad in listOf("", "{}", "[]", "{\"app\":\"other\",\"format\":1}", "{\"app\":\"${Choices.FILE_KIND}\",\"format\":2}")) assertThrows(Exception::class.java) { Choices().withFile(bad) }
    }

    @Test fun numbersReadWell() {
        assertEquals("0:42", lengthText(42_300)); assertEquals("1:02:05", lengthText(3_725_000))
        assertEquals("5.2 MB", sizeText(5_200_000)); assertEquals("1 KB", sizeText(5)); assertEquals("2.5 GB", sizeText(2_500_000_000))
        assertEquals("1 item", countText(1, "item")); assertEquals("3,412 items", countText(3412, "item"))
        assertEquals(0, daysLeft(5, 10)); assertEquals(1, daysLeft(1000, 0)); assertEquals(30, daysLeft(30L * 86_400_000, 0))
    }

    @Test fun datesComeFromThePhotoAndThenTheName() {
        fun read(at: Long?) = at?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime().toString() }
        assertEquals("2019-07-04T21:15", read(photoDate("2019:07:04 21:15:00", null, zone)))
        assertEquals("2019-07-04T14:15", read(photoDate("2019:07:04 21:15:00", "+02:00", zone)))
        for (bad in listOf(null, "", "0000:00:00 00:00:00", "2019-07-04 21:15:00", "1980:01:01 00:00:00", "2019:13:04 21:15:00")) assertNull(photoDate(bad, null, zone))
        assertEquals("2023-05-12T14:15:03", read(nameDate("IMG_20230512_141503.jpg", zone)))
        assertEquals("2023-05-12T14:15:03", read(nameDate("PXL_20230512_141503123.jpg", zone)))
        assertEquals("2021-02-03T12:00", read(nameDate("IMG-20210203-WA0007.jpg", zone)))
        assertEquals("2020-01-02T09:08:07", read(nameDate("Screenshot_2020-01-02-09-08-07.png", zone)))
        for (bad in listOf("a.jpg", "1234567890123.jpg", "20239999_1.jpg", "file_120230512.jpg")) assertNull(bad, nameDate(bad, zone))
    }

    @Test fun partsOfALargeJobAreReportedHonestly() {
        assertEquals("Moved 1 item to Trash", amount(1, 1, "Moved", "to Trash"))
        assertEquals("Restored 4,000 items", amount(4000, 4000, "Restored", ""))
        assertEquals("Moved 2,000 of 4,500 items to Trash. The others are where they were", amount(2000, 4500, "Moved", "to Trash"))
    }

    @Test fun photosAndVideosNeverShareAKey() {
        val photo = at("2026-12-25"); val film = photo.copy(video = true)
        assertTrue(photo.key != film.key)
        assertEquals(200, (0L until 100).flatMap { listOf(photo.copy(id = it).key, film.copy(id = it).key) }.toSet().size)
    }

    /** Comparing two copies of a large library has to be instant. It once froze the app for four seconds. */
    @Test fun rowsAreNotComparedByContent() {
        val items = (1..50_000).map { at("2026-12-25") }
        val one = shelfOf(items, today, zone).blocks(3, false); val two = shelfOf(items, today, zone).blocks(3, false)
        val began = System.nanoTime()
        repeat(100) { assertTrue(one != two) }
        assertTrue((System.nanoTime() - began) / 1_000_000 < 500)
    }

    @Test fun aShelfKeepsItsRows() {
        val shelf = shelfOf((1..40).map { at("2026-12-25") }, today, zone)
        assertTrue(shelf.blocks(3, false) === shelf.blocks(3, false))
        assertTrue(shelf.blocks(3, false) != shelf.blocks(5, false))
    }

    @Test fun albumNames() {
        assertEquals("Lake 2026", albumName("  Lake 2026 "))
        for (bad in listOf("", " ", "..", "a/b", "../x", "a\u0000", "x".repeat(61))) assertNull(albumName(bad))
        assertTrue(canHold("DCIM/Camera/")); assertFalse(canHold("Download/"))
    }

    @Test fun otherAppsGetTheKindTheyAskFor() {
        assertEquals(Want(true, false, false), wantOf(listOf("image/*"), false))
        assertEquals(Want(false, true, true), wantOf(listOf("video/mp4"), true))
        assertEquals(Want(true, true, false), wantOf(listOf("*/*"), false))
        assertEquals(Want(true, false, false), wantOf(listOf("content://media/external/images/media"), false))
        assertEquals(Want(false, true, false), wantOf(listOf("vnd.android.cursor.dir/video"), false))
    }

    @Test fun aReportHoldsOnlyWhatIsShown() {
        assertFalse(reportText("a", "b", "c", null).contains("App and phone"))
        assertTrue(reportText("a", "b", "c", "Gallery 1").endsWith("Gallery 1"))
    }

    private fun years(vararg days: String, favorites: Set<String> = emptySet(), now: String = "2026-12-26") =
        onThisDay(days.mapIndexed { i, day -> at(day, name = "$i.jpg") }, favorites, LocalDate.parse(now), zone)

    @Test fun onThisDayFindsEarlierYears() {
        val found = years("2026-12-26", "2025-12-26", "2025-12-25", "2023-12-26", "2023-12-26", "2023-12-26", "2023-11-26")
        assertEquals(listOf(1 to 1, 3 to 3), found.map { it.ago to it.photos.size })
        // The year with the most photos comes first. The arrow goes through all of them.
        assertEquals(listOf(3, 1, 3), (0..2).map { yearFor(found, it)!!.ago })
        assertNull(yearFor(years("2026-12-26"), 0))
        assertEquals("Last year", agoText(1)); assertEquals("3 years ago", agoText(3))
        assertTrue(onThisDay(listOf(at("2025-12-26", video = true)), emptySet(), LocalDate.parse("2026-12-26"), zone).isEmpty())
    }

    @Test fun aLeapDayIsNotForgotten() {
        assertEquals(2, years("2024-02-29", "2024-02-28", now = "2026-02-28").single().photos.size)
        assertEquals(1, years("2024-02-29", "2024-02-28", now = "2028-02-28").single().photos.size)
        assertEquals(1, years("2020-02-29", "2020-02-28", now = "2024-02-29").single().photos.size)
    }

    @Test fun aFavoriteStandsForItsYear() {
        val mark = at("2023-12-26", name = "2.jpg").mark
        assertEquals("2.jpg", years("2023-12-26", "2023-12-26", "2023-12-26", "2023-12-26", favorites = setOf(mark)).single().cover.name)
    }

    @Test fun theFrameChangesEveryDayAndWithTheArrow() {
        val photos = (1..3).map { at("2026-12-0$it", name = "$it.jpg") }
        val day = LocalDate.parse("2026-12-26")
        assertEquals(3, (0L..2L).map { photoFor(photos, day.plusDays(it), 0)!!.name }.toSet().size)
        assertEquals(photoFor(photos, day.plusDays(1), 0), photoFor(photos, day, 1))
        assertEquals(photoFor(photos, day, 0), photoFor(photos, day, 3))
        assertNull(photoFor(emptyList(), day, 5))
    }

    @Test fun theLastHeartComesFirst() {
        val photos = listOf("a", "b", "c", "d").map { at("2026-12-01", name = it) }
        val hearts = linkedSetOf(photos[2].mark, photos[0].mark, photos[3].mark)
        assertEquals(listOf("d", "a", "c"), heartsFirst(photos, hearts).map { it.name })
        // The order survives a settings file and a new album.
        assertEquals(hearts.toList(), Choices().withFile(Choices(favorites = hearts).toFile()).favorites.toList())
        assertEquals(listOf(photos[2].mark, "New/a", photos[3].mark), renamed(hearts, mapOf(photos[0].mark to "New/a")).toList())
    }

    @Test fun widgetsFitTheirSpace() {
        assertEquals(listOf(Form.Wide, Form.Small, Form.Tall, Form.Small), listOf(Form.of(265f, 151f), Form.of(125f, 151f), Form.of(265f, 318f), Form.of(130f, 400f)))
        assertEquals(listOf(1, 2, 3, 3, 5, 5), (1..6).map { tileCount(Form.Wide, it) })
        assertEquals(listOf(1, 2, 3, 3, 3, 6), (1..6).map { tileCount(Form.Tall, it) })
    }

    @Test fun albumsKeepTheirOrder() {
        val keys = listOf("favorites", "a/", "b/", "c/", "d/")
        assertEquals(keys, orderOf(keys, emptySet(), emptyList()))
        assertEquals(listOf("c/", "a/", "favorites", "b/", "d/"), orderOf(keys, linkedSetOf("c/", "a/", "gone/"), emptyList()))
        // A new album shows up above the ones that were dragged into an order.
        assertEquals(listOf("favorites", "d/", "b/", "a/", "c/"), orderOf(keys, emptySet(), listOf("d/", "b/", "a/", "c/")))
    }

    @Test fun pinnedAlbumsStayFirst() {
        val list = listOf("p1", "p2", "a", "b", "c")
        assertEquals(listOf("p1", "p2", "b", "c", "a"), moved(list, 2, 4, 2))
        assertEquals(listOf("p1", "p2", "c", "a", "b"), moved(list, 4, 0, 2))
        assertEquals(listOf("p2", "p1", "a", "b", "c"), moved(list, 0, 4, 2))
        assertEquals(listOf("a"), moved(listOf("a"), 0, 3, 0))
        val after = afterDrag(Choices(pinned = linkedSetOf("p1", "p2", "away/"), albumOrder = listOf("card/", "a")), listOf("p2", "p1", "c", "a"))
        assertEquals(listOf("p2", "p1", "away/"), after.pinned.toList()); assertEquals(listOf("c", "a", "card/"), after.albumOrder)
    }

    @Test fun someAlbumsKeepTheirName() {
        assertEquals("The camera app needs it", nameLock("DCIM/Camera/")); assertEquals("Android needs it", nameLock("Pictures/Screenshots/")); assertEquals("Android needs it", nameLock("DCIM/Screenshots/"))
        for (folder in listOf("Download/", "Download/Bills/", "Pictures/", "Android/media/com.example/Images/")) assertEquals("Android doesn’t allow it here", nameLock(folder))
        assertNull(nameLock("Pictures/Lakeshore/")); assertNull(nameLock("DCIM/Trips/Lake/"))
        assertEquals("Pictures/New/", folderFor("Pictures/Lakeshore/", "New")); assertEquals("DCIM/Trips/New/", folderFor("DCIM/Trips/Lake/", "New"))
    }

    @Test fun aNewNameTakesEverythingAlong() {
        val old = "Pictures/Lake/"; val new = "Pictures/Sea/"
        val before = Choices(hiddenAlbums = setOf(old, "x/"), pinned = linkedSetOf("y/", old), albumOrder = listOf("x/", old), covers = mapOf(old to old + "1.jpg", "x/" to "x/2.jpg"), favorites = linkedSetOf("x/2.jpg", old + "1.jpg"))
        val after = carried(before, old, new, mapOf(old + "1.jpg" to new + "1.jpg"))
        assertEquals(setOf(new, "x/"), after.hiddenAlbums); assertEquals(listOf("y/", new), after.pinned.toList()); assertEquals(listOf("x/", new), after.albumOrder)
        assertEquals(mapOf(new to new + "1.jpg", "x/" to "x/2.jpg"), after.covers); assertEquals(listOf("x/2.jpg", new + "1.jpg"), after.favorites.toList())
    }

    @Test fun albumChoicesFitInTheSettingsFile() {
        val mine = Choices(archived = setOf("a/"), pinned = linkedSetOf("c/", "b/"), albumOrder = listOf("d/", "a/"), covers = mapOf("c/" to "c/1.jpg"))
        assertEquals(mine, Choices().withFile(mine.toFile()))
        // An older file says nothing about albums, so nothing is lost.
        val older = """{"app":"${Choices.FILE_KIND}","format":1,"look":"Dark"}"""
        assertEquals(mine.pinned, mine.withFile(older).pinned); assertEquals(mine.covers, mine.withFile(older).covers)
    }
}
