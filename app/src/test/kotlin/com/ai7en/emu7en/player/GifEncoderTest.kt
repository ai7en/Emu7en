package com.ai7en.emu7en.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random
import javax.imageio.ImageIO

class GifEncoderTest {
    /** Шум на 4096+ пикселей заставляет таблицу разрастись и сброситься: проверяет ширину кодов. */
    @Test
    fun noiseSurvivesRoundTrip() {
        val random = Random(7)
        // Значения уже лежат на палитре 3-3-2, поэтому должны вернуться без искажений.
        fun colour(): Int {
            val r = random.nextInt(8) * 255 / 7
            val g = random.nextInt(8) * 255 / 7
            val b = random.nextInt(4) * 255 / 3
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val first = IntArray(96 * 80) { colour() }
        val second = IntArray(96 * 80) { colour() }
        val out = ByteArrayOutputStream()
        GifEncoder.encode(listOf(first, second), 96, 80, 8, out)
        val bytes = out.toByteArray()
        assertEquals("GIF89a", String(bytes, 0, 6))
        assertEquals(0x3B, bytes.last().toInt())

        val readers = ImageIO.getImageReadersByFormatName("gif")
        val reader = readers.next()
        reader.input = ImageIO.createImageInputStream(ByteArrayInputStream(bytes))
        assertEquals(2, reader.getNumImages(true))
        val image = reader.read(0)
        assertEquals(96, image.width)
        var same = 0
        for (i in first.indices) if (image.getRGB(i % 96, i / 96) == first[i]) same++
        assertTrue("совпало $same из ${first.size}", same == first.size)
    }

    @Test
    fun flatImageIsSmall() {
        val out = ByteArrayOutputStream()
        GifEncoder.encode(listOf(IntArray(64 * 64) { 0xFF000000.toInt() }), 64, 64, 8, out)
        assertTrue(out.size() < 1500)
    }
}
