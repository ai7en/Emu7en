package com.ai7en.emu7en.data

enum class Core(
    val id: String,
    val label: String,
    private val remote: String = id,
    /** false — на сервере libretro нет сборки для Android, ядро добавляют только из файла. */
    val onServer: Boolean = true,
) {
    Gambatte("gambatte", "Gambatte"),
    Mgba("mgba", "mGBA"),
    Gpsp("gpsp", "gpSP"),
    Nestopia("nestopia", "Nestopia"),
    Fceumm("fceumm", "FCEUmm"),
    Snes9x("snes9x", "Snes9x"),
    Genesis("genesis", "Genesis Plus GX", "genesis_plus_gx"),
    Pce("mednafen_pce_fast", "Beetle PCE Fast"),
    Fake08("fake08", "FAKE-08", onServer = false);

    val library: String get() = "lib${id}_libretro.so"

    /** Имя архива с этим ядром на сервере сборок libretro. */
    val archive: String get() = "${remote}_libretro_android.so.zip"

    companion object {
        /** Узнаёт ядро по имени файла: и с сервера libretro, и из пакета Emu7en. */
        fun byFileName(name: String): Core? {
            val file = name.substringAfterLast('/').lowercase()
            if (!file.endsWith(".so")) return null
            val stem = file.removeSuffix(".so").removePrefix("lib").removeSuffix("_android")
            if (!stem.endsWith("_libretro")) return null
            val key = stem.removeSuffix("_libretro")
            return entries.firstOrNull { it.id == key || it.remote == key }
        }
    }
}

/** Выбранное ядро, если оно установлено; иначе первое установленное. null — для системы нет ни одного. */
fun pickCore(console: Console, chosen: String?, installed: Set<Core>): Core? {
    val available = console.cores.filter { it in installed }
    return available.firstOrNull { it.id == chosen } ?: available.firstOrNull()
}

/** Первое ядро в списке используется по умолчанию. */
enum class Console(
    val label: String,
    val thumbnailSystem: String,
    val extensions: List<String>,
    val cores: List<Core>,
) {
    GB("GB", "Nintendo - Game Boy", listOf("gb", "dmg"), listOf(Core.Gambatte, Core.Mgba)),
    GBC("GBC", "Nintendo - Game Boy Color", listOf("gbc"), listOf(Core.Gambatte, Core.Mgba)),
    GBA("GBA", "Nintendo - Game Boy Advance", listOf("gba"), listOf(Core.Mgba, Core.Gpsp)),
    NES("NES", "Nintendo - Nintendo Entertainment System", listOf("nes"), listOf(Core.Nestopia, Core.Fceumm)),
    SNES("SNES", "Nintendo - Super Nintendo Entertainment System", listOf("sfc", "smc"), listOf(Core.Snes9x)),
    MD("Mega Drive", "Sega - Mega Drive - Genesis", listOf("md", "gen", "smd"), listOf(Core.Genesis)),
    SMS("Master System", "Sega - Master System - Mark III", listOf("sms"), listOf(Core.Genesis)),
    GG("Game Gear", "Sega - Game Gear", listOf("gg"), listOf(Core.Genesis)),
    PCE("PC Engine", "NEC - PC Engine - TurboGrafx 16", listOf("pce"), listOf(Core.Pce)),
    PICO8("PICO-8", "PICO-8", listOf("p8", "p8.png"), listOf(Core.Fake08));

    /** У картриджей PICO-8 обложка внутри, а на сервере картинок libretro их искать не нужно. */
    val hasThumbnails: Boolean get() = this != PICO8

    /** Где ещё искать картинку: сборники GB и GBC часто смешаны. */
    val thumbnailFallbacks: List<Console>
        get() = when (this) {
            GB -> listOf(GB, GBC)
            GBC -> listOf(GBC, GB)
            else -> listOf(this)
        }
}

private const val CART_PICTURE = ".p8.png"

/** Правила имён файлов без зависимостей от Android. */
object RomNames {
    private val forbidden = Regex("""[&*/:`<>?\\|"]""")
    private val regions = listOf("(USA, Europe)", "(USA)", "(World)", "(Europe)", "(Japan)")

    fun console(fileName: String): Console? {
        // Сравнение по окончанию имени: у картриджей PICO-8 расширение двойное, .p8.png.
        val name = fileName.lowercase()
        return Console.entries.firstOrNull { console -> console.extensions.any { name.endsWith(".$it") } }
    }

    /** Расширение .md общее с Markdown, поэтому такие файлы проверяются по заголовку Sega. */
    fun looksValid(fileName: String, bytes: ByteArray): Boolean {
        if (fileName.endsWith(CART_PICTURE, ignoreCase = true)) return isCartPicture(bytes)
        if (!fileName.endsWith(".md", ignoreCase = true)) return true
        return bytes.size > 0x200 && String(bytes, 0x100, 16, Charsets.US_ASCII).contains("SEGA")
    }

    /** Путь сохранения относительно папки saves, без расширения. GB и GBC остаются в корне. */
    fun saveName(fileName: String): String {
        val base = baseName(fileName)
        return when (val console = console(fileName)) {
            null, Console.GB, Console.GBC -> base
            else -> "${console.name.lowercase()}/$base"
        }
    }

    /** Сейв-стейты и часы несовместимы между ядрами. */
    fun coreSuffix(core: Core): String = if (core == Core.Gambatte) "" else ".${core.id}"

    fun baseName(fileName: String): String =
        if (fileName.endsWith(CART_PICTURE, ignoreCase = true)) {
            fileName.dropLast(CART_PICTURE.length)
        } else {
            fileName.substringBeforeLast('.')
        }

    /** Картридж-картинка — это PNG ровно 160×205: обложки и снимки экрана так не выглядят. */
    private fun isCartPicture(bytes: ByteArray): Boolean {
        if (bytes.size < 24 || bytes[0] != 0x89.toByte() || String(bytes, 1, 3, Charsets.US_ASCII) != "PNG") return false
        val header = java.nio.ByteBuffer.wrap(bytes)
        return header.getInt(16) == 160 && header.getInt(20) == 205
    }

    /** Имя без меток в скобках, в том числе вложенных и непарных. */
    fun title(fileName: String): String = titles.getOrPut(fileName) { cleanTitle(fileName) }

    // Название нужно при каждой сортировке и поиске: считать его заново на сотнях игр дорого.
    private val titles = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun cleanTitle(fileName: String): String {
        var text = baseName(fileName)
        val innermost = Regex("""\s*[(\[][^()\[\]]*[)\]]""")
        while (innermost.containsMatchIn(text)) text = innermost.replace(text, "")
        text = text.replace(Regex("""[()\[\]]"""), "").trim()
        return text.ifEmpty { baseName(fileName) }
    }

    /** Имя без путей и служебных символов, пригодное для файла внутри приложения. */
    fun safeFileName(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\').trimStart('.').ifBlank { "game.gb" }

    /** Варианты имени картинки: точное, затем без служебных меток и с частыми регионами. */
    fun thumbnailCandidates(fileName: String): List<String> {
        val exact = baseName(fileName)
        val noTags = exact.replace(Regex("""\s*\[.*?]"""), "").trim()
        val withRegion = if ('(' in noTags) emptyList() else regions.map { "$noTags $it" }
        return (listOf(exact, noTags) + withRegion)
            .filter { it.isNotBlank() }
            .map { forbidden.replace(it, "_") }
            .distinct()
    }
}
