package com.ai7en.emu7en.data

import java.net.URLEncoder
import java.text.Normalizer

/**
 * Обложки из репозиториев libretro-thumbnails на GitHub: адреса, список файлов
 * и поиск, когда имя игры не совпадает с именем картинки буквально.
 */
object CoverIndex {
    private val tags = Regex("""[(\[].*?[)\]]""")
    private val marks = Regex("""\p{M}+""")
    private val junk = Regex("""[^\p{L}\p{N}]+""")
    private val entry = Regex(""""path"\s*:\s*"(Named_\w+)/([^"/]+)\.png"""")
    private val regions = listOf("(USA, Europe", "(USA", "(World", "(Europe", "(Japan")
    private val unwanted = listOf("(Beta", "(Proto", "(Demo", "(Sample", "(Hack", "(Pirate", "(Virtual Console", "Switch Online")

    private fun repository(system: String) = system.replace(' ', '_')

    fun fileUrl(system: String, folder: String, name: String): String =
        "https://raw.githubusercontent.com/libretro-thumbnails/${repository(system)}/master/" +
            "$folder/${URLEncoder.encode("$name.png", "UTF-8").replace("+", "%20")}"

    fun listUrl(system: String): String =
        "https://api.github.com/repos/libretro-thumbnails/${repository(system)}/git/trees/master?recursive=1"

    /** Ответ GitHub → имена картинок (без .png) по папкам. */
    fun parse(tree: String): Map<String, List<String>> =
        entry.findAll(tree).groupBy({ it.groupValues[1] }, { it.groupValues[2] })

    /** Часть картинок — ссылки на другие: вместо PNG приходит имя нужного файла. */
    fun linkTarget(bytes: ByteArray): String? {
        if (bytes.size > 512) return null
        val text = bytes.decodeToString().trim()
        return text.takeIf { it.endsWith(".png") && '/' !in it }?.dropLast(4)
    }

    /** «Legend of Zelda, The - A Link» и «The Legend of Zelda - A Link» дают один ключ. */
    fun key(name: String): String {
        val plain = marks.replace(Normalizer.normalize(name.replace(tags, " "), Normalizer.Form.NFD), "")
        val words = junk.split(plain.lowercase().replace("&", " and ").replace("_", " "))
        return words.filter { it.isNotEmpty() && it != "the" && it != "and" }.joinToString("")
    }

    /** Ручной поиск: в названии есть все слова запроса. Лучшие издания впереди. */
    fun search(names: List<String>, query: String, limit: Int = 60): List<String> {
        val words = query.split(' ').map(::key).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return names.filter { name -> key(name).let { key -> words.all { it in key } } }
            .sortedWith(preference)
            .take(limit)
    }

    fun build(names: List<String>): Map<String, String> =
        names.groupBy(::key).filterKeys { it.isNotEmpty() }.mapValues { (_, same) -> same.minWith(preference) }

    private val preference = compareBy<String>(
        { name -> if (unwanted.any { it in name }) 1 else 0 },
        { name -> regions.indexOfFirst { it in name }.let { if (it < 0) regions.size else it } },
        { it.length },
        { it },
    )
}
