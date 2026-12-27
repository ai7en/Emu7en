package com.ai7en.emu7en.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class CoverIndexTest {
    @Test
    fun articleAndTagsDoNotMatter() {
        assertEquals(
            CoverIndex.key("Legend of Zelda, The - A Link to the Past (USA)"),
            CoverIndex.key("the legend of zelda - a link to the past [!]"),
        )
    }

    @Test
    fun parsesTreeAndLinks() {
        val tree = """{"tree":[{"path": "Named_Boxarts/A & B (USA).png"},{"path":"Named_Snaps/C.png"},{"path":"README.md"}]}"""
        assertEquals(mapOf("Named_Boxarts" to listOf("A & B (USA)"), "Named_Snaps" to listOf("C")), CoverIndex.parse(tree))
        assertEquals("Sonic (World)", CoverIndex.linkTarget("Sonic (World).png".encodeToByteArray()))
        assertNull(CoverIndex.linkTarget(ByteArray(2000)))
    }

    @Test
    fun prefersReleaseOverBeta() {
        val index = CoverIndex.build(listOf("Sonic (USA) (Beta)", "Sonic (Japan)", "Sonic (USA, Europe)"))
        assertEquals("Sonic (USA, Europe)", index[CoverIndex.key("sonic")])
    }

    @Test
    fun manualSearchNeedsAllWords() {
        val names = listOf("Aladdin (Japan)", "Disney's Aladdin (USA)", "Alien 3 (USA)")
        assertEquals(listOf("Disney's Aladdin (USA)"), CoverIndex.search(names, "disney aladdin"))
        assertEquals(2, CoverIndex.search(names, "aladdin").size)
        assertEquals(emptyList<String>(), CoverIndex.search(names, "  "))
    }

    /** Живая проверка источника обложек для всех консолей, только в CI. */
    @Test
    fun realSourceHasKnownGames() {
        assumeTrue(System.getenv("COVER_SMOKE") == "1")
        mapOf(
            Console.GB to "tetris",
            Console.GBC to "pokemon - crystal version",
            Console.GBA to "metroid fusion",
            Console.NES to "Super Mario Bros. 3 (U) [!]",
            Console.SNES to "Super Mario World (U) [!]",
            Console.MD to "sonic the hedgehog",
            Console.SMS to "alex kidd in miracle world",
            Console.GG to "sonic the hedgehog",
            Console.PCE to "bonk's adventure",
        ).forEach { (console, file) ->
            val tree = get(CoverIndex.listUrl(console.thumbnailSystem)).decodeToString()
            val names = CoverIndex.parse(tree)[ArtKind.Cover.folder].orEmpty()
            val found = CoverIndex.build(names)[CoverIndex.key(file)]
            println("COVER ${console.name}: ${names.size} names, '$file' -> $found")
            assertTrue(found != null)
            var bytes = get(CoverIndex.fileUrl(console.thumbnailSystem, ArtKind.Cover.folder, found!!))
            CoverIndex.linkTarget(bytes)?.let {
                bytes = get(CoverIndex.fileUrl(console.thumbnailSystem, ArtKind.Cover.folder, it))
            }
            assertEquals("PNG", bytes.decodeToString(1, 4))
        }
    }

    private fun get(url: String): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.setRequestProperty("User-Agent", "Emu7en")
        // Токен только для теста: у общих адресов CI быстро кончается лимит без входа.
        System.getenv("GH_TOKEN")?.takeIf { "api.github.com" in url }?.let {
            connection.setRequestProperty("Authorization", "Bearer $it")
        }
        return connection.inputStream.use { it.readBytes() }
    }
}
