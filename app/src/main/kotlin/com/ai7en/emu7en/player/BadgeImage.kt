package com.ai7en.emu7en.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ai7en.emu7en.core.Network
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val MAX_BADGE_BYTES = 1024 * 1024

// Список достижений бывает на сотню строк: картинки берём не больше чем по четыре сразу.
private val loading = Dispatchers.IO.limitedParallelism(4)

/** Картинки достижений: скачиваются один раз и остаются в кэше, поэтому видны и без сети. */
object Badges {
    private val safeName = Regex("[A-Za-z0-9_-]+\\.png")

    /** Имя файла в кэше или null, если адрес не похож на картинку по https. */
    internal fun fileName(url: String): String? =
        url.takeIf { it.startsWith("https://") }?.substringAfterLast('/')?.takeIf(safeName::matches)

    fun load(context: Context, url: String): Bitmap? = runCatching {
        val name = fileName(url) ?: return@runCatching null
        val file = File(File(context.cacheDir, "ra-badges").apply { mkdirs() }, name)
        if (!file.isFile) {
            if (Network.isOffline) return@runCatching null
            download(url, file)
        }
        BitmapFactory.decodeFile(file.path) ?: run { file.delete(); null }
    }.getOrNull()

    private fun download(url: String, target: File) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", "Emu7en/1.0 rcheevos")
        // Свой временный файл у каждой загрузки: одна картинка может понадобиться списку и плашке сразу.
        val part = File.createTempFile("badge", ".part", target.parentFile)
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            if (connection.contentLength > MAX_BADGE_BYTES) throw IOException("too big")
            connection.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
            if (part.length() <= MAX_BADGE_BYTES) part.renameTo(target)
        } finally {
            part.delete()
            connection.disconnect()
        }
    }
}

/** Скруглённый значок достижения; пока картинки нет — кубок. */
@Composable
fun BadgeImage(url: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, url) {
        value = withContext(loading) { Badges.load(context, url)?.asImageBitmap() }
    }
    Box(
        modifier.size(size).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        // Картинка украшает подпись рядом, поэтому TalkBack её пропускает.
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: Icon(Icons.Rounded.EmojiEvents, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
