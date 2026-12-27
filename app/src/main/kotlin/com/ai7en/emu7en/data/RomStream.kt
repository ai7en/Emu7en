package com.ai7en.emu7en.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipInputStream

private const val HEAD_BYTES = 0x210
private const val BUFFER_BYTES = 64 * 1024

/** Чтение игр потоком: в памяти никогда не лежит весь файл. */
object RomStream {
    /** Вызывает [block] с именем игры и потоком её данных. В zip берётся первая игра. null — игры нет. */
    fun <T> open(input: InputStream, displayName: String, block: (name: String, data: InputStream) -> T): T? {
        val name = RomNames.safeFileName(displayName)
        if (!name.endsWith(".zip", ignoreCase = true)) {
            return if (RomNames.console(name) != null) block(name, input) else null
        }
        val zip = ZipInputStream(input)
        val entry = generateSequence { zip.nextEntry }
            .firstOrNull { !it.isDirectory && RomNames.console(it.name) != null } ?: return null
        return block(RomNames.safeFileName(entry.name), zip)
    }

    fun <T> open(context: Context, uri: Uri, block: (name: String, data: InputStream) -> T): T? {
        val resolver = context.contentResolver
        val displayName = if (uri.scheme == "content") {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } else {
            null
        }
        return resolver.openInputStream(uri)?.use { open(it, displayName ?: uri.lastPathSegment.orEmpty(), block) }
    }

    /** Начало файла: по нему проверяется заголовок. */
    fun head(data: InputStream): ByteArray {
        val head = ByteArray(HEAD_BYTES)
        var size = 0
        while (size < head.size) {
            val count = data.read(head, size, head.size - size)
            if (count < 0) break
            size += count
        }
        return head.copyOf(size)
    }

    /** Пишет уже прочитанное начало и остаток. false — файл больше [limit]. */
    fun copy(head: ByteArray, data: InputStream, target: OutputStream, limit: Long): Boolean {
        target.write(head)
        var total = head.size.toLong()
        val buffer = ByteArray(BUFFER_BYTES)
        while (total <= limit) {
            val count = data.read(buffer)
            if (count < 0) return true
            total += count
            if (total <= limit) target.write(buffer, 0, count)
        }
        return false
    }

    /** CRC32 без заголовка за один проход: у NES 16 байт iNES, у SNES и PC Engine возможные 512 байт копировщика. */
    fun crc(data: InputStream, console: Console): String {
        val whole = CRC32()
        val headerless = CRC32()
        val buffer = ByteArray(BUFFER_BYTES)
        var total = 0L
        var skip = 0
        var chunk = head(data)
        var size = chunk.size
        if (console == Console.NES && size > 16 && chunk.decodeToString(0, 4) == "NES\u001A") skip = 16
        while (size > 0) {
            val from = (skip - total).coerceIn(0, size.toLong()).toInt()
            whole.update(chunk, from, size - from)
            val after = (512 - total).coerceIn(0, size.toLong()).toInt()
            headerless.update(chunk, after, size - after)
            total += size
            chunk = buffer
            size = data.read(buffer)
        }
        val crc = if ((console == Console.SNES || console == Console.PCE) && total % 1024 == 512L) headerless else whole
        return "%08X".format(crc.value)
    }
}
