package com.ai7en.emu7en.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.ArrayDeque

/** Хранит последние секунды игры сжатыми кадрами и собирает из них GIF. */
class ClipRecorder(private val maxFrames: Int = 96) {
    private val frames = ArrayDeque<ByteArray>()

    @Synchronized
    fun clear() = frames.clear()

    /** [data]: ширина, высота, затем ARGB — как у NativeBridge.screenshot(). */
    fun add(data: IntArray) {
        val width = data[0]
        val height = data[1]
        if (width <= 0 || height <= 0) return
        val step = (width + 239) / 240
        val source = Bitmap.createBitmap(data, 2, width, width, height, Bitmap.Config.ARGB_8888)
        val small = if (step > 1) Bitmap.createScaledBitmap(source, width / step, height / step, false) else source
        val jpeg = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        synchronized(this) {
            frames.addLast(jpeg)
            while (frames.size > maxFrames) frames.removeFirst()
        }
    }

    @Synchronized
    fun size() = frames.size

    /** Кодирует накопленное в GIF. Пара «байты, число кадров» либо null, если кадров мало. */
    fun encode(): ByteArray? {
        val list = synchronized(this) { frames.toList() }
        if (list.size < 6) return null
        val last = BitmapFactory.decodeByteArray(list.last(), 0, list.last().size) ?: return null
        val pixels = list.mapNotNull { bytes ->
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@mapNotNull null
            val fitted = if (bitmap.width == last.width && bitmap.height == last.height) {
                bitmap
            } else {
                Bitmap.createScaledBitmap(bitmap, last.width, last.height, false)
            }
            IntArray(fitted.width * fitted.height).also { fitted.getPixels(it, 0, fitted.width, 0, 0, fitted.width, fitted.height) }
        }
        val out = ByteArrayOutputStream()
        GifEncoder.encode(pixels, last.width, last.height, 8, out)
        return out.toByteArray()
    }

    /** Сохраняет GIF в галерею (Pictures/Emu7en). Возвращает место сохранения или null. */
    fun save(context: Context, title: String): String? {
        val gif = encode() ?: return null
        val name = "${title.replace(Regex("""[^\p{L}\p{N} ._-]"""), "_")} ${System.currentTimeMillis() / 1000}.gif"
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Emu7en")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
                context.contentResolver.openOutputStream(uri)!!.use { it.write(gif) }
                "Pictures/Emu7en"
            } else {
                val dir = File(context.getExternalFilesDir(null), "clips").apply { mkdirs() }
                File(dir, name).writeBytes(gif)
                dir.path
            }
        }.getOrNull()
    }
}
