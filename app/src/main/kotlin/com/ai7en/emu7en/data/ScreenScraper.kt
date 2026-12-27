package com.ai7en.emu7en.data

import android.content.Context
import com.ai7en.emu7en.core.Network
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.zip.CRC32
import javax.inject.Inject
import javax.inject.Singleton

/** Раздел и кнопка скрыты, пока нет ключа разработчика. */
const val SCRAPER_UI = false

/** Ключи вводятся в настройках и хранятся только в памяти приложения. */
data class ScraperAccount(
    val devId: String = "",
    val devPassword: String = "",
    val user: String = "",
    val password: String = "",
) {
    val ready get() = devId.isNotBlank() && devPassword.isNotBlank()
}

/** Сведения об игре, которые нужны интерфейсу. */
data class ScrapedInfo(
    val name: String?,
    val synopsis: String?,
    val developer: String?,
    val publisher: String?,
    val genre: String?,
    val players: String?,
    val date: String?,
    /** Оценка из 20. */
    val rating: Int?,
) {
    val year: String? get() = date?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
}

sealed interface ScrapeOutcome {
    data class Done(val info: ScrapedInfo, val cover: Boolean, val screenshot: Boolean) : ScrapeOutcome
    data object NotConfigured : ScrapeOutcome
    data object Offline : ScrapeOutcome
    data object NotFound : ScrapeOutcome
    data object BadKeys : ScrapeOutcome
    data object Quota : ScrapeOutcome
    data class Failed(val code: Int) : ScrapeOutcome
}

/** Прочитанные ответы лежат в `scrape/<id>.json`, чтобы работать без сети. */
object ScrapedStore {
    private fun file(context: Context, id: Long) = File(File(context.filesDir, "scrape").apply { mkdirs() }, "$id.json")

    fun read(context: Context, id: Long): ScrapedInfo? = runCatching {
        val f = file(context, id)
        if (!f.exists()) return null
        val o = JSONObject(f.readText())
        ScrapedInfo(
            o.optString("name").ifBlank { null }, o.optString("synopsis").ifBlank { null },
            o.optString("developer").ifBlank { null }, o.optString("publisher").ifBlank { null },
            o.optString("genre").ifBlank { null }, o.optString("players").ifBlank { null },
            o.optString("date").ifBlank { null }, if (o.has("rating")) o.optInt("rating") else null,
        )
    }.getOrNull()

    fun write(context: Context, id: Long, info: ScrapedInfo) {
        val o = JSONObject()
            .put("name", info.name).put("synopsis", info.synopsis).put("developer", info.developer)
            .put("publisher", info.publisher).put("genre", info.genre).put("players", info.players)
            .put("date", info.date)
        info.rating?.let { o.put("rating", it) }
        file(context, id).writeText(o.toString())
    }

    fun forget(context: Context, id: Long) {
        file(context, id).delete()
    }
}

/** Клиент ScreenScraper (api2). Каждый запрос идёт с ключом разработчика, которого приложению выдаёт сам сервис. */
@Singleton
class ScreenScraper @Inject constructor(@ApplicationContext private val context: Context) {
    private val preferences = context.getSharedPreferences("screenscraper", Context.MODE_PRIVATE)
    private val accountState = MutableStateFlow(
        ScraperAccount(
            preferences.getString("dev_id", "").orEmpty(), preferences.getString("dev_password", "").orEmpty(),
            preferences.getString("user", "").orEmpty(), preferences.getString("password", "").orEmpty(),
        ),
    )
    val account: StateFlow<ScraperAccount> = accountState.asStateFlow()

    fun setAccount(value: ScraperAccount) {
        accountState.value = value
        preferences.edit()
            .putString("dev_id", value.devId.trim()).putString("dev_password", value.devPassword.trim())
            .putString("user", value.user.trim()).putString("password", value.password)
            .apply()
    }

    // Бесплатный аккаунт — один поток, поэтому запросы идут по очереди с паузой.
    private val lock = Mutex()
    private var lastRequest = 0L

    private class Http(val code: Int, val body: ByteArray?)

    private suspend fun get(url: String, limit: Int): Http = lock.withLock {
        val wait = 1_500L - (System.currentTimeMillis() - lastRequest)
        if (wait > 0) delay(wait)
        try {
            withContext(Dispatchers.IO) {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 10_000
                c.readTimeout = 30_000
                c.setRequestProperty("User-Agent", "Emu7en")
                try {
                    val code = c.responseCode
                    if (code != HttpURLConnection.HTTP_OK) return@withContext Http(code, null)
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    c.inputStream.use { input ->
                        while (true) {
                            val n = input.read(buffer)
                            if (n <= 0) break
                            out.write(buffer, 0, n)
                            if (out.size() > limit) throw IOException("too large")
                        }
                    }
                    Http(code, out.toByteArray())
                } finally {
                    c.disconnect()
                }
            }
        } finally {
            lastRequest = System.currentTimeMillis()
        }
    }

    private fun q(value: String) = URLEncoder.encode(value, "UTF-8")

    private fun hashes(file: File): Triple<String, String, String> {
        val crc = CRC32()
        val md5 = MessageDigest.getInstance("MD5")
        val sha1 = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n <= 0) break
                crc.update(buffer, 0, n)
                md5.update(buffer, 0, n)
                sha1.update(buffer, 0, n)
            }
        }
        fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
        return Triple("%08X".format(crc.value), hex(md5.digest()), hex(sha1.digest()))
    }

    private fun systemId(console: Console): Int = when (console) {
        Console.MD -> 1
        Console.SMS -> 2
        Console.NES -> 3
        Console.SNES -> 4
        Console.GB -> 9
        Console.GBC -> 10
        Console.GBA -> 12
        Console.GG -> 21
        Console.PCE -> 31
        Console.PICO8 -> 234
    }

    /** Ищет игру по хэшу файла, сохраняет сведения и возвращает картинки через [store]. */
    suspend fun scrape(
        game: Game,
        store: suspend (kind: ArtKind, bytes: ByteArray) -> Boolean,
    ): ScrapeOutcome {
        val a = accountState.value
        if (!a.ready) return ScrapeOutcome.NotConfigured
        if (Network.isOffline) return ScrapeOutcome.Offline
        val file = File(game.path)
        if (!file.exists()) return ScrapeOutcome.NotFound
        val (crc, md5, sha1) = withContext(Dispatchers.IO) { hashes(file) }

        val url = buildString {
            append("https://api.screenscraper.fr/api2/jeuInfos.php?output=json&softname=Emu7en")
            append("&devid=").append(q(a.devId)).append("&devpassword=").append(q(a.devPassword))
            if (a.user.isNotBlank()) append("&ssid=").append(q(a.user)).append("&sspassword=").append(q(a.password))
            append("&crc=").append(crc).append("&md5=").append(md5).append("&sha1=").append(sha1)
            append("&systemeid=").append(systemId(game.console)).append("&romtype=rom")
            append("&romnom=").append(q(game.fileName)).append("&romtaille=").append(file.length())
        }
        val response = try {
            get(url, 4 * 1024 * 1024)
        } catch (_: IOException) {
            return ScrapeOutcome.Offline
        }
        when (response.code) {
            200 -> Unit
            404 -> return ScrapeOutcome.NotFound
            401, 403 -> return ScrapeOutcome.BadKeys
            423, 429, 430, 431 -> return ScrapeOutcome.Quota
            else -> return ScrapeOutcome.Failed(response.code)
        }
        val game0 = runCatching {
            JSONObject(String(response.body!!, Charsets.UTF_8)).getJSONObject("response").getJSONObject("jeu")
        }.getOrNull() ?: return ScrapeOutcome.NotFound

        val info = parse(game0)
        ScrapedStore.write(context, game.id, info)

        val medias = game0.optJSONArray("medias") ?: JSONArray()
        val coverUrl = pick(medias, listOf("box-2D", "box-2D-front"), REGIONS) ?: pick(medias, listOf("mixrbv2", "mixrbv1"), REGIONS)
        val shotUrl = pick(medias, listOf("ss"), REGIONS) ?: pick(medias, listOf("sstitle"), REGIONS)
        val cover = coverUrl?.let { download(it)?.let { bytes -> store(ArtKind.Cover, bytes) } } ?: false
        val shot = shotUrl?.let { download(it)?.let { bytes -> store(ArtKind.Screenshot, bytes) } } ?: false
        return ScrapeOutcome.Done(info, cover, shot)
    }

    private suspend fun download(url: String): ByteArray? = try {
        get(url, 8 * 1024 * 1024).body
    } catch (_: IOException) {
        null
    }

    private fun text(array: JSONArray?, key: String, languages: List<String>): String? {
        if (array == null) return null
        for (language in languages) {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                if (item.optString(key) == language) item.optString("text").takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return array.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() }
    }

    private fun parse(j: JSONObject): ScrapedInfo {
        val genres = j.optJSONArray("genres")
        val genre = if (genres != null && genres.length() > 0) {
            text(genres.optJSONObject(0)?.optJSONArray("noms"), "langue", LANGUAGES)
        } else {
            null
        }
        return ScrapedInfo(
            name = text(j.optJSONArray("noms"), "region", REGIONS),
            synopsis = text(j.optJSONArray("synopsis"), "langue", LANGUAGES),
            developer = j.optJSONObject("developpeur")?.optString("text")?.ifBlank { null },
            publisher = j.optJSONObject("editeur")?.optString("text")?.ifBlank { null },
            genre = genre,
            players = j.optJSONObject("joueurs")?.optString("text")?.ifBlank { null },
            date = text(j.optJSONArray("dates"), "region", REGIONS),
            rating = j.optJSONObject("note")?.optString("text")?.toIntOrNull(),
        )
    }

    private fun pick(medias: JSONArray, types: List<String>, regions: List<String>): String? {
        for (type in types) {
            val matching = (0 until medias.length()).mapNotNull { medias.optJSONObject(it) }
                .filter { it.optString("type") == type && it.optString("url").isNotBlank() }
            if (matching.isEmpty()) continue
            for (region in regions) matching.firstOrNull { it.optString("region") == region }?.let { return it.optString("url") }
            return matching.first().optString("url")
        }
        return null
    }

    private companion object {
        val LANGUAGES = listOf("ru", "en")
        val REGIONS = listOf("wor", "eu", "us", "ss", "jp")
    }
}
