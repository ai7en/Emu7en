package com.ai7en.emu7en.data

/** Почему файл не попал в библиотеку. */
enum class SkipReason { ArchiveWithoutGame, NotSega, NotCart, TooBig, Unreadable }

/** Итог добавления игр: что попало в библиотеку и что осталось за бортом. */
data class ScanReport(
    val added: Int = 0,
    val known: Int = 0,
    val consoles: Map<Console, Int> = emptyMap(),
    val skipped: Map<SkipReason, List<String>> = emptyMap(),
    /** Файлы незнакомых типов: расширение (пустое — без расширения) и количество. */
    val other: Map<String, Int> = emptyMap(),
    val badFolders: Int = 0,
) {
    val hasProblems: Boolean get() = skipped.isNotEmpty() || other.isNotEmpty() || badFolders > 0
}

/** Копит итог по ходу сканирования. */
class ScanLog {
    private var added = 0
    private var known = 0
    private var badFolders = 0
    private val consoles = mutableMapOf<Console, Int>()
    private val skipped = mutableMapOf<SkipReason, MutableList<String>>()
    private val other = mutableMapOf<String, Int>()

    val found: Int get() = added + known

    fun game(console: Console, new: Boolean) {
        if (new) added++ else known++
        consoles[console] = (consoles[console] ?: 0) + 1
    }

    fun skip(reason: SkipReason, name: String) {
        skipped.getOrPut(reason) { mutableListOf() } += name
    }

    /** true — файл стоит открывать: игра или архив. Остальные считаются по расширениям. */
    fun accepts(name: String): Boolean {
        if (RomNames.console(name) != null || name.endsWith(".zip", ignoreCase = true)) return true
        // Служебные файлы вроде .nomedia пользователю не интересны.
        if (!name.startsWith(".")) {
            val extension = name.substringAfterLast('.', "").lowercase()
            other[extension] = (other[extension] ?: 0) + 1
        }
        return false
    }

    fun badFolder() {
        badFolders++
    }

    fun report() = ScanReport(
        added = added,
        known = known,
        consoles = consoles.toSortedMap(),
        skipped = skipped.toSortedMap(),
        other = other.entries.sortedByDescending { it.value }.associate { it.key to it.value },
        badFolders = badFolders,
    )
}
