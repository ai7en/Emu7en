package com.ai7en.emu7en.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

private const val MAX_SKIN_BYTES = 64L * 1024 * 1024
private const val MAX_ENTRY_BYTES = 16 * 1024 * 1024
private const val FILE = "file:"

data class SkinEntry(val ref: String, val label: String)

/** Картинки макета, отрисованные под размер экрана. */
data class SkinImages(val background: Bitmap?, val items: Map<Int, Bitmap>)

@Singleton
class SkinRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val preferences = context.getSharedPreferences("skins", Context.MODE_PRIVATE)
    private val directory get() = AppStorage.dir(context, AppStorage.Dir.Skins)

    /** Пустая строка — стандартные кнопки. */
    fun selected(console: Console): String = preferences.getString(console.name, "").orEmpty()

    /** Оформление игры, если задано своё; иначе общее для консоли. */
    fun selected(console: Console, gameId: Long): String = preferences.getString("g_$gameId", null) ?: selected(console)

    fun ownSkin(gameId: Long): String? = preferences.getString("g_$gameId", null)

    fun selectForGame(gameId: Long, ref: String?) {
        preferences.edit().apply { if (ref == null) remove("g_$gameId") else putString("g_$gameId", ref) }.apply()
    }

    fun forgetGame(gameId: Long) = selectForGame(gameId, null)

    fun select(console: Console, ref: String) {
        preferences.edit().putString(console.name, ref).apply()
    }

    suspend fun entries(console: Console): List<SkinEntry> = withContext(Dispatchers.IO) {
        val imported = directory.listFiles().orEmpty()
            .filterNot { it.name.endsWith(".bak") || it.name.endsWith(".tmp") }
            .map { FILE + it.name }
        listOf(SkinEntry("", "Стандартные")) + imported.sorted().mapNotNull { ref ->
            val skin = read(ref) ?: return@mapNotNull null
            if (console !in skin.consoles) return@mapNotNull null
            SkinEntry(ref, skin.name)
        }
    }

    suspend fun load(ref: String): Skin? = withContext(Dispatchers.IO) { if (ref.isEmpty()) null else read(ref) }

    suspend fun images(ref: String, layout: SkinLayout, scale: Float): SkinImages = withContext(Dispatchers.IO) {
        val file = fileOf(ref) ?: return@withContext SkinImages(null, emptyMap())
        ZipFile(file).use { zip ->
            val cache = mutableMapOf<String, Bitmap?>()
            fun render(name: String, width: Float, height: Float): Bitmap? {
                val w = (width * scale).roundToInt().coerceIn(1, 4096)
                val h = (height * scale).roundToInt().coerceIn(1, 4096)
                return cache.getOrPut("$name@${w}x$h") { runCatching { bitmap(zip, name, w, h) }.getOrNull() }
            }
            SkinImages(
                background = layout.background?.let { render(it, layout.width, layout.height) },
                items = layout.items.mapIndexedNotNull { index, item ->
                    val bitmap = item.asset?.let { render(it, item.frame.width, item.frame.height) }
                    bitmap?.let { index to it }
                }.toMap(),
            )
        }
    }

    /** Копирует скин в память приложения. Возвращает false, если файл не подходит. */
    suspend fun import(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "import.skin")
        runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= MAX_SKIN_BYTES)
                        output.write(buffer, 0, count)
                    }
                }
            }
            val skin = parse(temp)!!
            val name = RomNames.safeFileName(skin.name).ifBlank { "skin" }
            temp.copyTo(File(directory, "$name-${skin.consoles.first().name}.skin"), overwrite = true)
        }.also { temp.delete() }.isSuccess
    }

    private fun read(ref: String): Skin? = fileOf(ref)?.let(::parse)

    private fun parse(file: File): Skin? = runCatching {
        ZipFile(file).use { zip -> Skin.parse(entry(zip, "info.json")!!.decodeToString()) }
    }.getOrNull()

    private fun fileOf(ref: String): File? =
        if (ref.startsWith(FILE)) File(directory, ref.removePrefix(FILE)).takeIf { it.exists() } else null

    private fun entry(zip: ZipFile, name: String): ByteArray? {
        val entry = zip.getEntry(name) ?: return null
        check(entry.size <= MAX_ENTRY_BYTES)
        return zip.getInputStream(entry).use { input ->
            input.readBytes().also { check(it.size <= MAX_ENTRY_BYTES) }
        }
    }

    private fun bitmap(zip: ZipFile, name: String, width: Int, height: Int): Bitmap? {
        val bytes = entry(zip, name) ?: return null
        if (!name.endsWith(".pdf", ignoreCase = true)) {
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            return Bitmap.createScaledBitmap(decoded, width, height, true)
        }
        val temp = File.createTempFile("skin", ".pdf", context.cacheDir)
        try {
            temp.writeBytes(bytes)
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    renderer.openPage(0).use { page ->
                        // Растр внутри PDF рисуется чище в родном размере, уменьшаем уже готовую картинку.
                        val full = Bitmap.createBitmap(
                            maxOf(width, minOf(page.width, 2048)),
                            maxOf(height, minOf(page.height, 2048)),
                            Bitmap.Config.ARGB_8888,
                        )
                        page.render(full, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        return Bitmap.createScaledBitmap(full, width, height, true)
                    }
                }
            }
        } finally {
            temp.delete()
        }
    }
}
