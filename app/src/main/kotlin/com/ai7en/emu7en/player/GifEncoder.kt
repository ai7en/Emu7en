package com.ai7en.emu7en.player

import java.io.ByteArrayOutputStream
import java.io.OutputStream

/** Анимированный GIF с фиксированной палитрой 3-3-2: подходит для пиксельной графики. */
object GifEncoder {
    /** [frames] — ARGB-пиксели одинакового размера; [delayCs] — пауза в сотых долях секунды. */
    fun encode(frames: List<IntArray>, width: Int, height: Int, delayCs: Int, out: OutputStream) {
        require(frames.isNotEmpty() && frames.all { it.size == width * height })
        fun short(value: Int) { out.write(value and 0xFF); out.write(value shr 8 and 0xFF) }
        out.write("GIF89a".toByteArray())
        short(width); short(height)
        out.write(0xF7); out.write(0); out.write(0)
        for (i in 0 until 256) {
            out.write((i shr 5) * 255 / 7)
            out.write((i shr 2 and 7) * 255 / 7)
            out.write((i and 3) * 255 / 3)
        }
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
        out.write("NETSCAPE2.0".toByteArray())
        out.write(byteArrayOf(3, 1, 0, 0, 0))
        for (frame in frames) {
            out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x04))
            short(delayCs)
            out.write(0); out.write(0)
            out.write(0x2C)
            short(0); short(0); short(width); short(height)
            out.write(0)
            out.write(8)
            val indices = ByteArray(frame.size) { i ->
                val c = frame[i]
                val r = c shr 16 and 0xFF
                val g = c shr 8 and 0xFF
                val b = c and 0xFF
                ((r shr 5 shl 5) or (g shr 5 shl 2) or (b shr 6)).toByte()
            }
            lzw(indices, out)
            out.write(0)
        }
        out.write(0x3B)
    }

    private fun lzw(data: ByteArray, out: OutputStream) {
        val blocks = ByteArrayOutputStream()
        var accumulator = 0
        var bits = 0
        fun flushBlocks(final: Boolean) {
            val bytes = blocks.toByteArray()
            var offset = 0
            while (bytes.size - offset >= 255 || (final && offset < bytes.size)) {
                val size = minOf(255, bytes.size - offset)
                out.write(size)
                out.write(bytes, offset, size)
                offset += size
            }
            blocks.reset()
            blocks.write(bytes, offset, bytes.size - offset)
        }
        var codeSize = 9
        fun emit(code: Int) {
            accumulator = accumulator or (code shl bits)
            bits += codeSize
            while (bits >= 8) {
                blocks.write(accumulator and 0xFF)
                accumulator = accumulator ushr 8
                bits -= 8
            }
            if (blocks.size() >= 255) flushBlocks(false)
        }
        val clear = 256
        val end = 257
        var next = 258
        val dictionary = HashMap<Int, Int>()
        emit(clear)
        var prefix = data[0].toInt() and 0xFF
        for (i in 1 until data.size) {
            val c = data[i].toInt() and 0xFF
            val key = (prefix shl 8) or c
            val known = dictionary[key]
            if (known != null) {
                prefix = known
            } else {
                emit(prefix)
                if (next < 4096) {
                    dictionary[key] = next++
                    if (next > (1 shl codeSize)) codeSize++
                } else {
                    emit(clear)
                    dictionary.clear()
                    next = 258
                    codeSize = 9
                }
                prefix = c
            }
        }
        emit(prefix)
        emit(end)
        if (bits > 0) blocks.write(accumulator and 0xFF)
        flushBlocks(true)
    }
}
