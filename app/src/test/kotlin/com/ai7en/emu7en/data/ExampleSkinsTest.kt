package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/** Примеры скинов из APK должны читаться приложением и быть удобными для пальцев. */
class ExampleSkinsTest {
    private val files = File("src/main/assets/examples/skins").listFiles().orEmpty()

    @Test
    fun coverEveryConsole() {
        val consoles = files.flatMap { file ->
            ZipFile(file).use { zip ->
                Skin.parse(zip.getInputStream(zip.getEntry("info.json")).readBytes().decodeToString())!!.consoles
            }
        }
        assertEquals(Console.entries.toSet(), consoles.toSet())
    }

    @Test
    fun buttonsAreInsideBigAndApart() {
        files.forEach { file ->
            ZipFile(file).use { zip ->
                val skin = Skin.parse(zip.getInputStream(zip.getEntry("info.json")).readBytes().decodeToString())!!
                listOf(true to 0.46f, false to 2.16f).forEach { (portrait, aspect) ->
                    val layout = skin.layout(portrait, aspect)!!
                    assertNotNull(file.name, layout.screen)
                    assertNotNull(file.name, zip.getEntry(layout.background!!))
                    val frames = layout.items.map { it.frame }
                    frames.forEach { f ->
                        assertTrue("${file.name} $f", f.width >= 48 && f.height >= 48)
                        assertTrue("${file.name} $f", f.x >= 0 && f.y >= 0 && f.x + f.width <= layout.width && f.y + f.height <= layout.height)
                        assertTrue("${file.name} $f закрывает экран", !overlap(f, layout.screen!!))
                    }
                    frames.forEachIndexed { i, a ->
                        frames.drop(i + 1).forEach { b -> assertTrue("${file.name} $a $b", !overlap(a, b)) }
                    }
                }
            }
        }
    }

    /** Окно игры повторяет пропорции картинки консоли: без полос и потерянного места. */
    @Test
    fun screenMatchesConsole() {
        val ratios = mapOf("gb" to 10f / 9, "gbc" to 10f / 9, "gba" to 3f / 2, "pico8" to 1f)
        files.forEach { file ->
            ZipFile(file).use { zip ->
                val skin = Skin.parse(zip.getInputStream(zip.getEntry("info.json")).readBytes().decodeToString())!!
                val expected = ratios[file.nameWithoutExtension.removePrefix("emu7en-")] ?: (4f / 3)
                listOf(true to 0.46f, false to 2.16f).forEach { (portrait, aspect) ->
                    val screen = skin.layout(portrait, aspect)!!.screen!!
                    assertEquals(file.name, expected, screen.width / screen.height, 0.01f)
                }
            }
        }
    }

    private fun overlap(a: SkinFrame, b: SkinFrame) =
        a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height
}
