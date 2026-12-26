package com.ai7en.emu7en.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

private const val SAVES = "saves/"
private const val CHEATS = "cheats/"
private const val MAX_ENTRY = 32 * 1024 * 1024

/** Резервная копия сохранений и чит-кодов одним zip-файлом. */
@Singleton
class SaveBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: GameDao,
    private val cheats: CheatStore,
) {
    private val prefs = context.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)

    fun autoFolder(): Uri? = prefs.getString("folder", null)?.let(Uri::parse)

    fun setAutoFolder(folder: Uri?) {
        prefs.edit().apply { if (folder == null) remove("folder") else putString("folder", folder.toString()) }.apply()
    }

    /** Раз в сутки пишет копию в выбранную папку. true — копия сделана. */
    suspend fun runAutoIfDue(): Boolean = withContext(Dispatchers.IO) {
        val folder = autoFolder() ?: return@withContext false
        if (System.currentTimeMillis() - prefs.getLong("last", 0) < 24 * 60 * 60 * 1000L) return@withContext false
        val target = runCatching { documentIn(folder, "emu7en-saves.zip") }.getOrNull() ?: return@withContext false
        val ok = export(target) != null
        if (ok) prefs.edit().putLong("last", System.currentTimeMillis()).apply()
        ok
    }

    private fun documentIn(tree: Uri, name: String): Uri? {
        val resolver = context.contentResolver
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        resolver.query(children, columns, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getString(1) == name) return DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0))
            }
        }
        return DocumentsContract.createDocument(
            resolver,
            DocumentsContract.buildDocumentUriUsingTree(tree, parentId),
            "application/zip",
            name,
        )
    }

    private val saves get() = AppStorage.dir(context, AppStorage.Dir.Saves)

    /** Число записанных файлов или null при ошибке. */
    suspend fun export(uri: Uri): Int? = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            ZipOutputStream(context.contentResolver.openOutputStream(uri, "wt")!!).use { zip ->
                saves.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.forEach { file ->
                    zip.putNextEntry(ZipEntry(SAVES + file.relativeTo(saves).invariantSeparatorsPath))
                    file.inputStream().use { it.copyTo(zip) }
                    count++
                }
                // Номера игр на другом телефоне другие, поэтому коды пишутся по имени файла.
                dao.all().forEach { game ->
                    val list = cheats.list(game.id)
                    if (list.isNotEmpty()) {
                        zip.putNextEntry(ZipEntry(CHEATS + game.fileName))
                        zip.write(Cheat.encode(list).encodeToByteArray())
                        count++
                    }
                }
            }
            count
        }.getOrNull()
    }

    suspend fun restore(uri: Uri): Int? = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            ZipInputStream(context.contentResolver.openInputStream(uri)!!).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    if (entry.name.startsWith(SAVES)) {
                        val target = inside(saves, entry.name.removePrefix(SAVES)) ?: continue
                        target.parentFile?.mkdirs()
                        val bytes = zip.readLimited(MAX_ENTRY) ?: continue
                        val tmp = File(target.path + ".tmp")
                        tmp.writeBytes(bytes)
                        if (tmp.renameTo(target)) count++
                    } else if (entry.name.startsWith(CHEATS)) {
                        val game = dao.byFileName(entry.name.removePrefix(CHEATS)) ?: continue
                        val bytes = zip.readLimited(MAX_ENTRY) ?: continue
                        cheats.save(game.id, Cheat.decode(bytes.decodeToString()))
                        count++
                    }
                }
            }
            // Архив без наших записей — не копия.
            count.takeIf { it > 0 }
        }.getOrNull()
    }

    private fun ZipInputStream.readLimited(limit: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) return out.toByteArray()
            if (out.size() + count > limit) return null
            out.write(buffer, 0, count)
        }
    }

    companion object {
        /** Путь из архива не должен выводить за пределы папки. */
        fun inside(root: File, name: String): File? {
            val target = File(root, name).canonicalFile
            return target.takeIf { it.path.startsWith(root.canonicalPath + File.separator) }
        }
    }
}
