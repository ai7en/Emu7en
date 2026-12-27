package com.ai7en.emu7en.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test

class CoreFilesTest {
    /** Начало настоящей библиотеки arm64: ELF64, little-endian, ET_DYN, EM_AARCH64. */
    private val arm64 = ByteArray(64).also {
        byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte(), 2, 1, 1).copyInto(it)
        it[16] = 3
        it[18] = 0xB7.toByte()
    }

    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { out ->
            files.forEach { (name, data) ->
                out.putNextEntry(ZipEntry(name))
                out.write(data)
            }
        }
        return bytes.toByteArray()
    }

    private fun install(bytes: ByteArray, name: String, dir: File) =
        CoreFiles.install(ByteArrayInputStream(bytes), name, dir)

    @Test
    fun recognizesServerAndPackNames() {
        assertEquals(Core.Genesis, Core.byFileName("genesis_plus_gx_libretro_android.so"))
        assertEquals(Core.Genesis, Core.byFileName("libgenesis_libretro.so"))
        assertEquals(Core.Snes9x, Core.byFileName("cores/snes9x_libretro_android.so"))
        assertNull(Core.byFileName("snes9x2010_libretro_android.so"))
        assertNull(Core.byFileName("libemu7en.so"))
        assertNull(Core.byFileName("mgba_libretro.txt"))
    }

    @Test
    fun installsFromZipAndSingleFile() {
        val dir = createTempDirectory("cores").toFile()
        val pack = zip("mgba_libretro_android.so" to arm64, "readme.txt" to arm64, "libfceumm_libretro.so" to arm64)
        assertEquals(listOf(Core.Mgba, Core.Fceumm), install(pack, "cores.zip", dir))
        assertEquals(listOf(Core.Snes9x), install(arm64, "snes9x_libretro_android.so", dir))
        // Повторная установка заменяет файл, хотя он только для чтения.
        assertEquals(listOf(Core.Snes9x), install(arm64, "snes9x_libretro_android.so", dir))
        assertEquals(
            setOf("libmgba_libretro.so", "libfceumm_libretro.so", "libsnes9x_libretro.so"),
            dir.list()!!.toSet(),
        )
    }

    @Test
    fun rejectsForeignFiles() {
        val dir = createTempDirectory("cores").toFile()
        val x86 = arm64.copyOf().also { it[18] = 0x3E }
        assertEquals(emptyList<Core>(), install(x86, "mgba_libretro_android.so", dir))
        assertEquals(emptyList<Core>(), install("не ядро".toByteArray(), "mgba_libretro_android.so", dir))
        assertEquals(emptyList<Core>(), install(arm64, "virus.so", dir))
        assertEquals(emptyList<String>(), dir.list().orEmpty().toList())
    }

    @Test
    fun picksInstalledCore() {
        assertNull(pickCore(Console.GB, null, emptySet()))
        assertEquals(Core.Mgba, pickCore(Console.GB, null, setOf(Core.Mgba)))
        assertEquals(Core.Gambatte, pickCore(Console.GB, null, setOf(Core.Mgba, Core.Gambatte)))
        assertEquals(Core.Mgba, pickCore(Console.GB, "mgba", setOf(Core.Mgba, Core.Gambatte)))
        assertEquals(Core.Gambatte, pickCore(Console.GB, "mgba", setOf(Core.Gambatte)))
    }

    /** Имена архивов на сервере libretro не меняются без нашего ведома (только в CI, нужна сеть). */
    @Test
    fun serverHasEveryCore() {
        assumeTrue(System.getenv("CORE_SMOKE") == "1")
        val out = File("build/cores-check").also { it.mkdirs() }
        Core.entries.filter { it.onServer }.forEach { core ->
            val bytes = try {
                val connection = URL(CoreFiles.url(core)).openConnection() as HttpURLConnection
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                val code = connection.responseCode
                assertEquals("${core.archive}: HTTP $code", HttpURLConnection.HTTP_OK, code)
                connection.inputStream.use { it.readBytes() }
            } catch (e: IOException) {
                assumeTrue("Сервер недоступен: $e", false)
                return
            }
            assertEquals(core.archive, listOf(core), install(bytes, core.archive, out))
        }
    }
}
