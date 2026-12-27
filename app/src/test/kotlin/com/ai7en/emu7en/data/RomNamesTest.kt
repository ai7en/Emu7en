package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RomNamesTest {
    @Test
    fun consoleByExtension() {
        assertEquals(Console.GB, RomNames.console("Tetris.GB"))
        assertEquals(Console.PCE, RomNames.console("Bonk.pce"))
        assertEquals(Console.PICO8, RomNames.console("Celeste.P8.png"))
        assertEquals(Console.PICO8, RomNames.console("jelpi.p8"))
        assertEquals(null, RomNames.console("cover.png"))
        assertEquals("Celeste", RomNames.baseName("Celeste.p8.png"))
        val header = java.nio.ByteBuffer.allocate(24)
            .put(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()))
        header.putInt(16, 160).putInt(20, 205)
        assertEquals(true, RomNames.looksValid("a.p8.png", header.array()))
        header.putInt(16, 512).putInt(20, 512)
        assertEquals(false, RomNames.looksValid("a.p8.png", header.array()))
        assertEquals(Core.Pce, Core.byFileName("mednafen_pce_fast_libretro_android.so"))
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
