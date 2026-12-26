package com.ai7en.emu7en.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_SHADER_BYTES = 256 * 1024
private const val FILE_PREFIX = "file:"

/** [ref] пустой — без шейдера; иначе «builtin:имя» или «file:имя файла». */
data class ShaderEntry(val ref: String, val label: String) {
    val imported: Boolean get() = ref.startsWith(FILE_PREFIX)
}

data class ShaderChoice(val ref: String, val perGame: Boolean, val values: Map<String, Float>)

/** Выбор шейдера и параметры хранятся для консоли, а для отдельной игры — поверх них. */
@Singleton
class ShaderRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val preferences = context.getSharedPreferences("shaders", Context.MODE_PRIVATE)
    private val directory get() = AppStorage.dir(context, AppStorage.Dir.Shaders)

    fun entries(): List<ShaderEntry> = listOf(
        ShaderEntry("", "Без шейдера"),
        ShaderEntry("builtin:sharp", "Чёткий масштаб"),
        ShaderEntry("builtin:sharp-shimmerless", "Sharp-Shimmerless"),
        ShaderEntry("builtin:shimmerless-crt", "Shimmerless · ЭЛТ"),
        ShaderEntry("builtin:shimmerless-curved", "Shimmerless · выпуклый ЭЛТ"),
        ShaderEntry("builtin:shimmerless-lcd", "Shimmerless · ЖК"),
        ShaderEntry("builtin:scanlines", "Строки ЭЛТ"),
        ShaderEntry("builtin:lcd", "Сетка ЖК"),
    ) + directory.listFiles().orEmpty().filter { it.extension.lowercase() in setOf("frag", "glsl") }.sortedBy { it.name }.map {
        ShaderEntry(FILE_PREFIX + it.name, it.nameWithoutExtension)
    }

    fun source(ref: String): String? = runCatching {
        when {
            ref.startsWith("builtin:") ->
                context.assets.open("shaders/${ref.removePrefix("builtin:")}.frag").bufferedReader().use { it.readText() }
            ref.startsWith(FILE_PREFIX) -> File(directory, ref.removePrefix(FILE_PREFIX)).readText()
            else -> null
        }
    }.getOrNull()

    fun choice(console: Console, gameId: Long): ShaderChoice {
        val own = preferences.getString("ref_g_$gameId", null)
        val saved = own ?: preferences.getString("ref_c_${console.name}", "").orEmpty()
        // Раньше эти шейдеры лежали в APK: прежний выбор находит тот же файл среди добавленных.
        val ref = if (saved.startsWith("builtin:bagel/")) "$FILE_PREFIX${saved.substringAfterLast('/')}.frag" else saved
        val shared = preferences.getString("values_c_${console.name}_$ref", null)
        val values = if (own != null) preferences.getString("values_g_${gameId}_$ref", null) ?: shared else shared
        return ShaderChoice(ref, own != null, ShaderSource.decode(values.orEmpty()))
    }

    fun save(console: Console, gameId: Long, choice: ShaderChoice) {
        val scope = if (choice.perGame) "g_$gameId" else "c_${console.name}"
        preferences.edit().apply {
            if (!choice.perGame) remove("ref_g_$gameId")
            putString("ref_$scope", choice.ref)
            putString("values_${scope}_${choice.ref}", ShaderSource.encode(choice.values))
        }.apply()
    }

    fun forgetGame(gameId: Long) {
        preferences.edit().apply {
            preferences.all.keys
                .filter { it == "ref_g_$gameId" || it.startsWith("values_g_${gameId}_") }
                .forEach { remove(it) }
        }.apply()
    }

    /** Копирует .frag в память приложения. Возвращает ref или null, если файл не подходит. */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: uri.lastPathSegment.orEmpty()
            val name = RomNames.safeFileName(displayName)
            val extension = name.substringAfterLast('.', "").lowercase()
            if (extension != "frag" && extension != "glsl") return@runCatching null
            val bytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(MAX_SHADER_BYTES + 1)
                var size = 0
                while (size < buffer.size) {
                    val count = input.read(buffer, size, buffer.size - size)
                    if (count < 0) break
                    size += count
                }
                buffer.copyOf(size).takeIf { size <= MAX_SHADER_BYTES }
            } ?: return@runCatching null
            if (!bytes.decodeToString().contains("void main")) return@runCatching null
            File(directory, name).writeBytes(bytes)
            FILE_PREFIX + name
        }.getOrNull()
    }

    fun delete(ref: String) {
        if (ref.startsWith(FILE_PREFIX)) File(directory, ref.removePrefix(FILE_PREFIX)).delete()
    }
}
