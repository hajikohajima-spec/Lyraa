package com.example

import com.example.data.parser.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parse_handlesOffsetsAndMultiTimestamps() {
        val lrc = """
            [ti:Sample Song]
            [ar:Test Artist]
            [offset:500]
            [00:10.00]First line
            [00:15.50][01:00.25]Repeated chorus
            [00:20.125]Third line
        """.trimIndent()

        val lines = LrcParser.parse(lrc)
        assertEquals(4, lines.size)
        assertEquals(10_500L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(16_000L, lines[1].timeMs)
        assertEquals("Repeated chorus", lines[1].text)
        assertEquals(20_625L, lines[2].timeMs)
        assertEquals("Third line", lines[2].text)
        assertEquals(60_750L, lines[3].timeMs)
        assertEquals("Repeated chorus", lines[3].text)
    }

    @Test
    fun buildCacheKey_doesNotCollideForUnicodeTracks() {
        val jp1 = LrcParser.buildCacheKey("夜に駆ける", "YOASOBI")
        val jp2 = LrcParser.buildCacheKey("アイドル", "YOASOBI")
        val ko = LrcParser.buildCacheKey("사랑했었다", "이홍기")
        assertNotEquals(jp1, jp2)
        assertNotEquals(jp1, ko)
        assertTrue(jp1.contains("夜に駆ける"))
        assertTrue(ko.contains("사랑했었다"))
    }

    @Test
    fun normalizeMetadata_cleansYouTubeAndBrowserTitles() {
        val yt = LrcParser.normalizeMetadata(
            rawTitle = "The Weeknd - Blinding Lights (Official Video) | 4K",
            rawArtist = "TheWeekndVEVO",
        )
        assertEquals("Blinding Lights", yt.title)
        assertEquals("The Weeknd", yt.artist)

        val ytMusic = LrcParser.normalizeMetadata(
            rawTitle = "Starboy (feat. Daft Punk) [Official Audio]",
            rawArtist = "The Weeknd - Topic",
        )
        assertEquals("Starboy (feat. Daft Punk)", ytMusic.title)
        assertEquals("The Weeknd", ytMusic.artist)
        assertEquals("Starboy", LrcParser.stripFeaturedArtists(ytMusic.title))

        val bulletArtist = LrcParser.normalizeMetadata(
            rawTitle = "01. Yellow (Remastered 2020)",
            rawArtist = "Coldplay • Parachutes",
        )
        assertEquals("Yellow", bulletArtist.title)
        assertEquals("Coldplay", bulletArtist.artist)
        assertEquals("Parachutes", bulletArtist.album)
    }

    @Test
    fun findActiveLineIndex_binarySearchBoundaries() {
        val lines = LrcParser.parse(
            """
            [00:05.00]Line A
            [00:10.00]Line B
            [00:20.00]Line C
            """.trimIndent()
        )
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 0L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 9_999L))
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 10_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 99_000L))
        assertEquals(-1, LrcParser.findActiveLineIndex(emptyList(), 5_000L))
    }
}
