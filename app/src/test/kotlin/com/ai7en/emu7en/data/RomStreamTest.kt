package com.ai7en.emu7en.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RomStreamTest {
    private fun bytes(size: Int) = ByteArray(size) { (it * 31 + it / 251).toByte() }

    @Test
    fun crcMatchesFileCrc() {
        val nes = bytes(40_000).also { "NES\u001A".toByteArray().copyInto(it) }
        val cases = listOf(
            Console.GBA to bytes(200_000),
            Console.NES to nes,
            Console.SNES to bytes(128 * 1024 + 512),
            Console.SNES to bytes(128 * 1024),
            Console.GB to bytes(100),
        )
        cases.forEach { (console, data) ->
            val file = File.createTempFile("rom", ".bin").apply { writeBytes(data) }
            assertEquals("$console ${data.size}", GameMeta.crc(file, console), RomStream.crc(ByteArrayInputStream(data), console))
        }
    }

    @Test
    fun opensRomInsideZip() {
        val data = bytes(70_000)
        val zipped = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("readme.txt"))
                zip.write(1)
                zip.putNextEntry(ZipEntry("dir/Game.sfc"))
                zip.write(data)
            }
        }.toByteArray()

        val copy = ByteArrayOutputStream()
        val name = RomStream.open(ByteArrayInputStream(zipped), "Game.zip") { name, stream ->
            assertTrue(RomStream.copy(RomStream.head(stream), stream, copy, data.size.toLong()))
            name
        }

        assertEquals("Game.sfc", name)
        assertArrayEquals(data, copy.toByteArray())
        assertNull(RomStream.open(ByteArrayInputStream(data), "notes.txt") { n, _ -> n })
    }

    @Test
    fun refusesTooLargeFile() {
        val data = bytes(100_000)
        val stream = ByteArrayInputStream(data)
        assertFalse(RomStream.copy(RomStream.head(stream), stream, ByteArrayOutputStream(), 50_000))
    }
}
