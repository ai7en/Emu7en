package com.ai7en.emu7en.data

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_FILES = 100
private val SKIN_EXTENSIONS = setOf("emuskin", "manicskin", "deltaskin")
private const val MAX_FILE_BYTES = 64L * 1024 * 1024

data class PackResult(val shaders: Int, val skins: Int) {
    val total get() = shaders + skins
}

/** Пакет — zip с шейдерами и макетами кнопок в любых папках. */
@Singleton
class PackImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shaders: ShaderRepository,
    private val skins: SkinRepository,
) {
    suspend fun import(uri: Uri): PackResult = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "pack").apply { deleteRecursively(); mkdirs() }
        var shaderCount = 0
        var skinCount = 0
        runCatching {
            ZipInputStream(context.contentResolver.openInputStream(uri)!!.buffered()).use { zip ->
                var files = 0
                while (files < MAX_FILES) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    // Только имя файла: пути из архива не должны выходить за пределы папки.
                    val name = RomNames.safeFileName(entry.name.substringAfterLast('/'))
                    val extension = name.substringAfterLast('.', "").lowercase()
                    val shader = extension == "frag" || extension == "glsl"
                    if (!shader && extension !in SKIN_EXTENSIONS) continue
                    files++
                    val file = File(directory, name)
                    if (!copyLimited(zip, file)) continue
                    if (shader) {
                        if (shaders.import(Uri.fromFile(file)) != null) shaderCount++
                    } else {
                        if (skins.import(Uri.fromFile(file))) skinCount++
                    }
                    file.delete()
                }
            }
        }
        directory.deleteRecursively()
        PackResult(shaderCount, skinCount)
    }

    private fun copyLimited(input: ZipInputStream, target: File): Boolean {
        var total = 0L
        target.outputStream().use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) return true
                total += count
                if (total > MAX_FILE_BYTES) return false
                output.write(buffer, 0, count)
            }
        }
    }
}
