package com.ai7en.emu7en.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.CRC32

/** Сведения об игре из libretro-database (лежат в APK, работают и без сети). */
data class Meta(val year: String?, val genre: String?, val players: Int?)

object GameMeta {
    private class Table(val byCrc: Map<String, Meta>, val byName: Map<String, Meta>)

    private val tables = HashMap<Console, Table>()
    private val noise = Regex("""\([^)]*\)|\[[^]]*]""")

    private fun normalize(title: String): String =
        noise.replace(title, "").lowercase().filter { it.isLetterOrDigit() }

    @Synchronized
    private fun table(context: Context, console: Console): Table = tables.getOrPut(console) {
        val byCrc = HashMap<String, Meta>()
        val byName = HashMap<String, Meta>()
        runCatching {
            context.assets.open("meta/${console.name}.tsv").bufferedReader().useLines { lines ->
                for (line in lines) {
                    val p = line.split('\t')
                    if (p.size < 5) continue
                    val meta = Meta(p[1].ifBlank { null }, p[2].ifBlank { null }, p[3].toIntOrNull())
                    byCrc[p[0]] = meta
                    byName.putIfAbsent(normalize(p[4]), meta)
                }
            }
        }
        Table(byCrc, byName)
    }

    /** CRC32 без заголовка: у NES 16 байт iNES, у SNES и PC Engine возможные 512 байт копировщика. */
    fun crc(file: File, console: Console): String? = runCatching {
        val size = file.length()
        var skip = 0L
        RandomAccessFile(file, "r").use { raf ->
            if (console == Console.NES && size > 16) {
                val head = ByteArray(4).also { raf.readFully(it) }
                if (head[0] == 'N'.code.toByte() && head[1] == 'E'.code.toByte() && head[2] == 'S'.code.toByte() && head[3] == 0x1A.toByte()) skip = 16
            }
            if ((console == Console.SNES || console == Console.PCE) && size % 1024 == 512L) skip = 512
            raf.seek(skip)
            val crc = CRC32()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = raf.read(buffer)
                if (n <= 0) break
                crc.update(buffer, 0, n)
            }
            "%08X".format(crc.value)
        }
    }.getOrNull()

    /** Сначала точное совпадение по CRC, затем по названию без скобок. */
    fun of(context: Context, game: Game): Meta? {
        ScrapedStore.read(context, game.id)?.let { info ->
            if (info.year != null || info.genre != null || info.players != null) {
                return Meta(info.year, info.genre, info.players?.let { p -> Regex("""\d+""").findAll(p).map { it.value.toInt() }.maxOrNull() })
            }
        }
        val table = table(context, game.console)
        val prefs = context.getSharedPreferences("crc", Context.MODE_PRIVATE)
        val byName = table.byName[normalize(RomNames.title(game.fileName))]
        val crc = if (game.path.startsWith("content://")) {
            // Игра по ссылке читается целиком, только если по названию она не нашлась.
            prefs.getString(game.path, null) ?: if (byName != null) {
                null
            } else {
                runCatching {
                    RomStream.open(context, Uri.parse(game.path)) { _, data -> RomStream.crc(data, game.console) }
                }.getOrNull()?.also { prefs.edit().putString(game.path, it).apply() }
            }
        } else {
            val file = File(game.path)
            if (!file.exists()) return null
            val key = "${file.path}|${file.length()}|${file.lastModified()}"
            prefs.getString(key, null) ?: crc(file, game.console)?.also { prefs.edit().putString(key, it).apply() }
        }
        return crc?.let { table.byCrc[it] } ?: byName
    }

    private val genres = mapOf(
        "Action" to "Экшен", "Platform" to "Платформер", "Sports" to "Спорт", "Role-playing (RPG)" to "RPG",
        "Adventure" to "Приключение", "Racing" to "Гонки", "Strategy" to "Стратегия", "Puzzle" to "Головоломка",
        "Shooter" to "Шутер", "Shoot'em Up" to "Скролл-шутер", "Fighting" to "Файтинг", "Board" to "Настольная",
        "Simulation" to "Симулятор", "Beat'em Up" to "Beat'em up", "Beat 'em up" to "Beat'em up",
        "Compilation" to "Сборник", "Educational" to "Обучающая", "Pinball" to "Пинбол", "Card" to "Карточная",
        "Quiz" to "Викторина", "Casual Game" to "Казуальная", "Lightgun Shooter" to "Световой пистолет",
        "Action role-playing" to "Action-RPG", "Gambling" to "Азартная", "Music" to "Музыка", "Music / Dancing" to "Музыка",
        "Hunting and Fishing" to "Охота и рыбалка", "Demo" to "Демо",
    )

    fun genreLabel(genre: String): String = genres[genre] ?: genre

    fun playersLabel(count: Int): String = when {
        count == 1 -> "1 игрок"
        count in 2..4 -> "$count игрока"
        else -> "$count игроков"
    }
}
