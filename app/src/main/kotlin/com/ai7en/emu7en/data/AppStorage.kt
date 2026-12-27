package com.ai7en.emu7en.data

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.File
import java.io.IOException

/**
 * Где лежат данные пользователя: в памяти приложения или, по его выбору, в папке Emu7en
 * в общей памяти. Папка переживает удаление приложения, но требует доступа ко всем файлам.
 */
object AppStorage {
    const val FOLDER = "Emu7en"
    private const val KEY = "shared"
    private const val EXAMPLES_KEY = "examples"
    private const val EXAMPLES_VERSION = 5

    enum class Dir(val internal: String, val external: String) {
        Saves("saves", "saves"),
        Shaders("shaders", "shaders"),
        Skins("skins", "skins"),
        Bios("system", "bios"),
        Covers("art", "covers"),
        Screenshots("screenshots", "screenshots"),
    }

    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun hasAccess(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

    fun root(): File = File(Environment.getExternalStorageDirectory(), FOLDER)

    private fun preferences(context: Context) = context.getSharedPreferences("storage", Context.MODE_PRIVATE)

    /** Пользователь выбрал общую папку (доступ мог быть с тех пор отозван). */
    fun requested(context: Context): Boolean = preferences(context).getBoolean(KEY, false)

    fun shared(context: Context): Boolean = requested(context) && hasAccess()

    fun setRequested(context: Context, value: Boolean) {
        preferences(context).edit().putBoolean(KEY, value).commit()
    }

    fun location(context: Context, dir: Dir, shared: Boolean): File =
        if (shared) File(root(), dir.external) else File(context.filesDir, dir.internal)

    fun dir(context: Context, dir: Dir): File = location(context, dir, shared(context)).apply { mkdirs() }

    /** Пока доступа не было, файлы могли появиться в памяти приложения: переносит их в общую папку. */
    fun collectLeftovers(context: Context) {
        if (!shared(context)) return
        Dir.entries.filter { it != Dir.Covers && it != Dir.Screenshots }.forEach { dir ->
            val local = location(context, dir, shared = false)
            if (local.isDirectory && runCatching { merge(local, location(context, dir, shared = true)) }.isSuccess) {
                local.deleteRecursively()
            }
        }
    }

    /**
     * Примеры скинов и шейдера и памятка в папке Emu7en. Существующие файлы не заменяются,
     * а удалённые пользователем возвращаются только при повторном включении папки ([force]).
     */
    fun installExamples(context: Context, force: Boolean = false) {
        if (!shared(context)) return
        val preferences = preferences(context)
        if (!force && preferences.getInt(EXAMPLES_KEY, 0) >= EXAMPLES_VERSION) return
        runCatching {
            listOf(Dir.Skins, Dir.Shaders).forEach { dir ->
                val source = "examples/${dir.external}"
                context.assets.list(source).orEmpty().forEach { name ->
                    val target = File(location(context, dir, shared = true), name)
                    // Примеры скинов обновляются вместе с приложением, изменённый файл остаётся в .bak.
                    if (dir == Dir.Skins) {
                        replace(context.assets.open("$source/$name").use { it.readBytes() }, target)
                    } else {
                        copyAsset(context, "$source/$name", target)
                    }
                }
            }
            copyAsset(context, "examples/README.txt", File(root(), "README.txt"))
        }.onSuccess { preferences.edit().putInt(EXAMPLES_KEY, EXAMPLES_VERSION).apply() }
    }

    private fun copyAsset(context: Context, asset: String, target: File) {
        if (target.exists()) return
        target.parentFile?.mkdirs()
        val temp = File(target.path + ".tmp")
        context.assets.open(asset).use { input -> temp.outputStream().use { input.copyTo(it) } }
        if (!temp.renameTo(target)) throw IOException("rename failed: $target")
    }

    /** Записывает [content] в [target]; отличающийся прежний файл сохраняется рядом с окончанием .bak. */
    fun replace(content: ByteArray, target: File) {
        if (target.exists() && target.readBytes().contentEquals(content)) return
        target.parentFile?.mkdirs()
        val temp = File(target.path + ".tmp")
        temp.writeBytes(content)
        if (target.exists()) target.copyTo(File(target.path + ".bak"), overwrite = true)
        if (!temp.renameTo(target)) throw IOException("rename failed: $target")
    }

    /** Копирует более новые файлы. Заменяемый файл остаётся рядом с окончанием .bak. */
    fun merge(from: File, to: File) {
        if (!from.isDirectory) return
        // От старых к новым: даже если время файла не сохранится, порядок останется прежним.
        from.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.sortedBy { it.lastModified() }.forEach { source ->
            val target = File(to, source.relativeTo(from).path)
            if (target.exists() && target.lastModified() >= source.lastModified()) return@forEach
            target.parentFile?.mkdirs()
            val temp = File(target.path + ".tmp")
            source.copyTo(temp, overwrite = true)
            if (target.exists() && !target.readBytes().contentEquals(temp.readBytes())) {
                target.copyTo(File(target.path + ".bak"), overwrite = true)
            }
            if (!temp.renameTo(target)) throw IOException("rename failed: $target")
            target.setLastModified(source.lastModified())
        }
    }
}
