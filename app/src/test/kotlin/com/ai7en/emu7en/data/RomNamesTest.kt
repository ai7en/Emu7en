package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RomNamesTest {
    @Test
    fun consoleByExtension() {
        assertEquals(Console.GB, RomNames.console("Tetris.GB"))
        assertEquals(Console.GBC, RomNames.console("Game v1.2.gbc"))
        assertNull(RomNames.console("archive.zip"))
    }

    @Test
    fun titleDropsTags() {
        assertEquals("Tetris", RomNames.title("Tetris (World) [!].gb"))
    }

    @Test
    fun candidatesReplaceForbiddenAndAddRegions() {
        val names = RomNames.thumbnailCandidates("Tom & Jerry [!].gb")
        assertTrue("Tom _ Jerry (USA)" in names)
        assertTrue("Tom _ Jerry" in names)
    }

    @Test
    fun safeNameHasNoPath() {
        assertEquals("evil.gb", RomNames.safeFileName("../../evil.gb"))
    }

    @Test
    fun markdownIsNotAMegaDriveGame() {
        val rom = ByteArray(0x400).also { "SEGA MEGA DRIVE ".toByteArray().copyInto(it, 0x100) }
        assertTrue(RomNames.looksValid("Sonic.md", rom))
        assertTrue(!RomNames.looksValid("README.md", "# text".toByteArray()))
    }

    @Test
    fun savesAreSeparatedByConsole() {
        assertEquals("Tetris", RomNames.saveName("Tetris.gb"))
        assertEquals("md/Sonic", RomNames.saveName("Sonic.gen"))
        assertEquals("sms/Sonic", RomNames.saveName("Sonic.sms"))
    }
}
