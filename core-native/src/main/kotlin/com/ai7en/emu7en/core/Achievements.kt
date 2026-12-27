package com.ai7en.emu7en.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Режим без сети: приложение ничего не скачивает и не отправляет. */
object Network {
    private val state = MutableStateFlow(false)
    val offline: StateFlow<Boolean> = state.asStateFlow()

    @Volatile
    var isOffline = false
        private set

    private var preferences: SharedPreferences? = null

    fun init(context: Context) {
        preferences = context.getSharedPreferences("network", Context.MODE_PRIVATE)
        set(preferences?.getBoolean("offline", false) ?: false)
    }

    fun set(value: Boolean) {
        isOffline = value
        state.value = value
        preferences?.edit()?.putBoolean("offline", value)?.apply()
    }
}

/** Событие RetroAchievements для показа на экране игры. */
data class RaEvent(val kind: Int, val title: String, val text: String, val number: Int, val image: String = "") {
    companion object {
        const val UNLOCKED = 1
        const val COMPLETED = 15
        const val SERVER_ERROR = 16
        const val DISCONNECTED = 17
        const val RECONNECTED = 18
        const val GAME_LOADED = 100
        const val LOAD_FAILED = 101
    }
}

data class RaAccount(val user: String = "", val name: String = "", val loggedIn: Boolean = false, val busy: Boolean = false, val error: String? = null)

data class RaEntry(val id: Int, val unlocked: Boolean, val points: Int, val title: String, val description: String, val image: String)

/**
 * RetroAchievements. Логику условий ведёт rcheevos в нативной части, а запросы к серверу,
 * кэш для игры без сети и очередь неотправленных достижений ведёт этот объект.
 */
object Achievements {
    private const val HOST_URL = "https://retroachievements.org/dorequest.php"

    val events = MutableSharedFlow<RaEvent>(extraBufferCapacity = 16)
    private val accountState = MutableStateFlow(RaAccount())
    val account: StateFlow<RaAccount> = accountState.asStateFlow()

    private val network = Executors.newFixedThreadPool(2)
    private var preferences: SharedPreferences? = null
    private lateinit var cache: File
    private lateinit var queue: File
    private val queueLock = Any()

    @Volatile
    private var loginStarted = false

    var enabled: Boolean
        get() = preferences?.getBoolean("enabled", false) ?: false
        set(value) {
            preferences?.edit()?.putBoolean("enabled", value)?.apply()
        }

    fun init(context: Context) {
        preferences = context.getSharedPreferences("achievements", Context.MODE_PRIVATE)
        cache = File(context.filesDir, "ra-cache").apply { mkdirs() }
        queue = File(context.filesDir, "ra-queue.txt")
        NativeBridge.raInit()
        val user = preferences?.getString("user", null).orEmpty()
        accountState.value = RaAccount(
            user = user,
            name = preferences?.getString("name", null).orEmpty(),
            loggedIn = user.isNotEmpty() && !preferences?.getString("token", null).isNullOrEmpty(),
        )
        if (!Network.isOffline) network.execute { flushQueue() }
    }

    /** Перед запуском игры: консоль RetroAchievements или 0, если достижения выключены. */
    fun prepare(consoleId: Int) {
        val prefs = preferences ?: return
        val token = prefs.getString("token", null)
        val user = prefs.getString("user", null)
        if (!enabled || token.isNullOrEmpty() || user.isNullOrEmpty()) {
            NativeBridge.raConfigure(0)
            return
        }
        NativeBridge.raConfigure(consoleId)
        if (!NativeBridge.raLoggedIn() && !loginStarted) {
            loginStarted = true
            NativeBridge.raLogin(user, token, true)
        }
    }

    fun login(user: String, password: String) {
        if (Network.isOffline) {
            accountState.value = accountState.value.copy(error = "offline")
            return
        }
        rememberUser(user)
        accountState.value = accountState.value.copy(busy = true, error = null)
        loginStarted = true
        NativeBridge.raLogin(user.trim(), password, false)
    }

    fun logout() {
        NativeBridge.raLogout()
        loginStarted = false
        preferences?.edit()?.remove("token")?.remove("name")?.remove("user")?.apply()
        accountState.value = RaAccount()
    }

    fun list(): List<RaEntry> = NativeBridge.raList().decodeToString().lineSequence().mapNotNull { line ->
        val parts = line.split('\u001f')
        if (parts.size < 5) null else RaEntry(
            parts[0].toIntOrNull() ?: return@mapNotNull null,
            parts[1] == "1",
            parts[2].toIntOrNull() ?: 0,
            parts[3],
            parts[4],
            parts.getOrElse(5) { "" },
        )
    }.toList()

    fun pendingUnlocks(): Int = synchronized(queueLock) { if (queue.exists()) queue.readLines().count { it.isNotBlank() } else 0 }

    // ---- вызовы из нативной части ----

    @JvmStatic
    fun event(kind: Int, title: ByteArray, text: ByteArray, number: Int, image: ByteArray) {
        events.tryEmit(RaEvent(kind, title.decodeToString(), text.decodeToString(), number, image.decodeToString()))
    }

    @JvmStatic
    fun loginResult(ok: Boolean, error: ByteArray, name: ByteArray, token: ByteArray) {
        loginStarted = false
        val current = accountState.value
        if (ok) {
            val user = if (current.user.isNotEmpty()) current.user else preferences?.getString("user", null).orEmpty()
            preferences?.edit()?.putString("token", token.decodeToString())?.putString("name", name.decodeToString())?.apply()
            accountState.value = current.copy(name = name.decodeToString(), loggedIn = true, busy = false, error = null, user = user)
        } else {
            accountState.value = current.copy(loggedIn = false, busy = false, error = error.decodeToString().ifEmpty { "error" })
        }
    }

    @JvmStatic
    fun request(id: Long, url: ByteArray, post: ByteArray?, contentType: ByteArray) {
        network.execute { handle(id, url.decodeToString(), post?.decodeToString(), contentType.decodeToString()) }
    }

    /** Запоминает логин после ввода: имя нужно и для кэша, и для повторного входа по токену. */
    fun rememberUser(user: String) {
        preferences?.edit()?.putString("user", user.trim())?.apply()
        accountState.value = accountState.value.copy(user = user.trim())
    }

    // ---- обмен с сервером ----

    private fun params(text: String): Map<String, String> = text.split('&').mapNotNull { pair ->
        val index = pair.indexOf('=')
        if (index < 0) null else URLDecoder.decode(pair.substring(0, index), "UTF-8") to URLDecoder.decode(pair.substring(index + 1), "UTF-8")
    }.toMap()

    private fun cacheFile(kind: String, values: Map<String, String>): File {
        val keyText = kind + "|" + listOf("m", "g", "u").joinToString("|") { values[it].orEmpty() }
        val digest = MessageDigest.getInstance("SHA-1").digest(keyText.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(cache, "$kind-$digest.json")
    }

    private fun respond(id: Long, status: Int, body: String) = NativeBridge.raRespond(id, status, body.toByteArray())

    private fun handle(id: Long, url: String, post: String?, contentType: String) {
        val values = params(post ?: url.substringAfter('?', ""))
        val kind = values["r"].orEmpty()
        val cacheable = kind in setOf("login2", "gameid", "achievementsets", "patch", "startsession")
        val file = if (cacheable) cacheFile(kind, values) else null
        if (!Network.isOffline) {
            try {
                val (status, body) = send(url, post, contentType)
                if (file != null && status == 200 && body.contains("\"Success\":true")) runCatching { file.writeText(body) }
                respond(id, status, body)
                if (status == 200) flushQueue()
                return
            } catch (_: java.io.IOException) {
                // Нет сети: ниже поступаем так же, как в режиме без сети.
            }
        }
        when {
            kind == "awardachievement" && post != null -> {
                synchronized(queueLock) { queue.appendText(url.substringBefore('?') + "\t" + post + "\n") }
                val achievement = values["a"].orEmpty().toLongOrNull() ?: 0
                respond(id, 200, """{"Success":true,"AchievementID":$achievement,"Score":0,"SoftcoreScore":0,"AchievementsRemaining":0}""")
            }
            file != null && file.exists() -> respond(id, 200, file.readText())
            kind == "startsession" || kind == "ping" -> respond(id, 200, """{"Success":true}""")
            else -> respond(id, -2, "offline")
        }
    }

    private fun send(url: String, post: String?, contentType: String): Pair<Int, String> {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("User-Agent", "Emu7en/1.0 rcheevos")
        try {
            if (post != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", contentType.ifEmpty { "application/x-www-form-urlencoded" })
                connection.outputStream.use { it.write(post.toByteArray()) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readBytes().decodeToString() }.orEmpty()
            return status to body
        } finally {
            connection.disconnect()
        }
    }

    /** Отправляет достижения, полученные без сети. */
    private fun flushQueue() {
        val lines = synchronized(queueLock) { if (queue.exists()) queue.readLines().filter { it.isNotBlank() } else emptyList() }
        if (lines.isEmpty()) return
        val left = mutableListOf<String>()
        for (line in lines) {
            val (url, post) = line.split('\t', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            val sent = runCatching { send(url.ifEmpty { HOST_URL }, post, "application/x-www-form-urlencoded").first == 200 }.getOrDefault(false)
            if (!sent) left += line
        }
        synchronized(queueLock) { queue.writeText(left.joinToString("\n") + if (left.isEmpty()) "" else "\n") }
    }

    /** Попытка отправить очередь вручную (кнопка в настройках). */
    fun flushNow() {
        if (!Network.isOffline) network.execute { flushQueue() }
    }
}
