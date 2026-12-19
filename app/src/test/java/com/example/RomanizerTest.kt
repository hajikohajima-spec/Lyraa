package com.example

import com.example.data.parser.LrcParser
import com.example.data.parser.Romanizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RomanizerTest {

    @Test
    fun englishAndLatinLines_returnNull() {
        assertFalse(Romanizer.containsNonLatinScript("I said, ooh, I'm blinded by the lights"))
        assertNull(Romanizer.romanizeOrNull("I said, ooh, I'm blinded by the lights"))
        assertNull(Romanizer.romanizeOrNull("Corazón sin cara"))
        assertNull(Romanizer.romanizeOrNull("♪"))
        assertNull(Romanizer.romanizeOrNull("   "))
    }

    @Test
    fun koreanHangul_romanizesCleanly() {
        assertEquals("saranghaeyo", Romanizer.romanizeOrNull("사랑해요"))
        val line = Romanizer.romanizeOrNull("밤하늘의 별처럼")
        assertNotNull(line)
        assertTrue("Expected liaison romanization, got: $line", line!!.contains("bamhaneurui"))
    }

    @Test
    fun japaneseKana_romanizesHepburn() {
        assertEquals("arigatou", Romanizer.romanizeOrNull("ありがとう"))
        assertEquals("kyou no ii hi", Romanizer.romanizeOrNull("きょう の いい ひ"))
        assertEquals("sutaaboi", Romanizer.romanizeOrNull("スターボイ"))
        assertEquals("matte", Romanizer.romanizeOrNull("まって"))
    }

    @Test
    fun cyrillicGreekArabicDevanagari_romanizeCleanly() {
        assertEquals("Privet mir", Romanizer.romanizeOrNull("Привет мир"))
        assertEquals("Athina", Romanizer.romanizeOrNull("Αθήνα"))
        assertEquals("namaste", Romanizer.romanizeOrNull("नमस्ते"))
        val arabic = Romanizer.romanizeOrNull("مرحبا")
        assertNotNull(arabic)
        assertTrue(arabic!!.contains("mrh"))
    }

    @Test
    fun lrcParser_attachesRomanizationOnlyToForeignLines() {
        val lrc = """
            [00:05.00]Hello world
            [00:10.00]사랑해요 baby
        """.trimIndent()
        val lines = LrcParser.parse(lrc)
        assertEquals(2, lines.size)
        assertNull(lines[0].romanizedText)
        assertEquals("saranghaeyo baby", lines[1].romanizedText)
    }
}
