package com.ai7en.emu7en.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.ai7en.emu7en.core.Network
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Разбор файлов ядер без зависимостей от Android. */
object CoreFiles {
    const val SERVER = "https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/"
    private const val MAX_SIZE = 64L * 1024 * 1024
    private const val MAX_ENTRIES = 64

    fun url(core: Core): String = SERVER + core.archive

    /** Заголовок ELF: 64-битная разделяемая библиотека для arm64. */
    fun isArm64Library(header: ByteArray): Boolean =
        header.size >= 20 &&
            header[0] == 0x7F.toByte() && header[1] == 'E'.code.toByte() &&
            header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[4] == 2.toByte() && header[5] == 1.toByte() &&
            header[16] == 3.toByte() && header[17] == 0.toByte() &&
            header[18] == 0xB7.toByte() && header[19] == 0.toByte()

    /** Кладёт в [dir] все знакомые ядра из zip или одиночной .so. Возвращает установленные. */
    fun install(input: InputStream, fileName: String, dir: File): List<Core> {
        val buffered = BufferedInputStream(input)
        buffered.mark(4)
        val zip = buffered.read() == 'P'.code && buffered.read() == 'K'.code
        buffered.reset()
        if (!zip) return listOfNotNull(Core.byFileName(fileName)?.takeIf { save(buffered, it, dir) })
        val installed = mutableListOf<Core>()
        ZipInputStream(buffered).use { archive ->
            var seen = 0
            while (seen++ < MAX_ENTRIES) {
                val entry = archive.nextEntry ?: break
                val core = if (entry.isDirectory) null else Core.byFileName(entry.name)
                if (core != null && save(archive, core, dir)) installed += core
            }
        }
        return installed
    }

    private fun save(input: InputStream, core: Core, dir: File): Boolean {
        dir.mkdirs()
        val part = File(dir, core.library + ".part")
        part.delete()
        try {
            var size = 0L
            part.outputStream().use { out ->
                val chunk = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(chunk)
                    if (read < 0) break
                    size += read
                    if (size > MAX_SIZE) return false
                    out.write(chunk, 0, read)
                }
            }
            val header = ByteArray(20)
            val read = part.inputStream().use { it.read(header) }
            if (read < header.size || !isArm64Library(header)) return false
            // Исполняемый код не должен меняться после установки.
            part.setReadOnly()
            return part.renameTo(File(dir, core.library))
        } finally {
            part.delete()
        }
    }
}

enum class CoreError { Offline, Network, Storage, BadFile }

/** [detail] — техническая причина, чтобы отличить блокировку сервера от нехватки места. */
data class CoreFailure(val error: CoreError, val detail: String? = null)

/** Сбой на стороне сети: в отличие от записи на диск, загрузку стоит повторить. */
private class NetworkException(message: String, cause: Throwable? = null) : IOException(message, cause)

private const val ATTEMPTS = 2
private const val RETRY_DELAY_MS = 1_500L

/**
 * Ядра пользователя. В APK их нет: они скачиваются с libretro или добавляются из файла
 * и лежат только в личной памяти приложения — общая папка для исполняемого кода небезопасна.
 */
@Singleton
class CoreStore @Inject constructor(@ApplicationContext private val context: Context) {
    // Не попадает в облачную копию: ядра крупные и скачиваются заново.
    private val dir = File(context.noBackupFilesDir, "cores")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val installedState = MutableStateFlow(scan())
    val installed: StateFlow<Set<Core>> = installedState.asStateFlow()

    /** Идущие загрузки: доля от 0 до 1, отрицательная — размер неизвестен. */
    private val progressState = MutableStateFlow(emptyMap<Core, Float>())
    val progress: StateFlow<Map<Core, Float>> = progressState.asStateFlow()

    private val errorState = MutableStateFlow(emptyMap<Core, CoreFailure>())
    val errors: StateFlow<Map<Core, CoreFailure>> = errorState.asStateFlow()

    fun path(core: Core): String = File(dir, core.library).path

    fun size(core: Core): Long = File(dir, core.library).length()

    private fun scan(): Set<Core> = Core.entries.filter { File(dir, it.library).isFile }.toSet()

    fun remove(core: Core) {
        File(dir, core.library).delete()
        installedState.value = scan()
    }

    /** Загрузка продолжается, даже если экран закрыли. */
    fun download(core: Core) {
        if (!core.onServer || core in progressState.value) return
        errorState.update { it - core }
        if (Network.isOffline) {
            errorState.update { it + (core to CoreFailure(CoreError.Offline)) }
            return
        }
        progressState.update { it + (core to -1f) }
        scope.launch {
            val archive = File(context.cacheDir, core.archive)
            val failure = try {
                fetchWithRetry(core, archive)
                val done = archive.inputStream().use { CoreFiles.install(it, core.archive, dir) }
                if (core in done) null else CoreFailure(CoreError.BadFile)
            } catch (e: NetworkException) {
                CoreFailure(CoreError.Network, e.message)
            } catch (e: IOException) {
                CoreFailure(CoreError.Storage, describe(e))
            } finally {
                archive.delete()
            }
            installedState.value = scan()
            progressState.update { it - core }
            if (failure != null) errorState.update { it + (core to failure) }
        }
    }

    private suspend fun fetchWithRetry(core: Core, target: File) {
        repeat(ATTEMPTS - 1) {
            try {
                return fetch(core, target)
            } catch (_: NetworkException) {
                progressState.update { it + (core to -1f) }
                delay(RETRY_DELAY_MS)
            }
        }
        fetch(core, target)
    }

    private suspend fun fetch(core: Core, target: File) {
        var done = 0L
        // Всё, что читается из сети, заворачиваем отдельно: ошибки записи — не сетевые.
        fun <T> network(block: () -> T): T = try {
            block()
        } catch (e: IOException) {
            throw NetworkException("${describe(e)} · получено ${done / 1024} КБ", e)
        }
        val connection = network { URL(CoreFiles.url(core)).openConnection() as HttpURLConnection }
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        try {
            val code = network { connection.responseCode }
            if (code != HttpURLConnection.HTTP_OK) throw NetworkException("HTTP $code")
            val total = connection.contentLengthLong
            network { connection.inputStream }.use { input ->
                target.outputStream().use { out ->
                    val chunk = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = network { input.read(chunk) }
                        if (read < 0) break
                        out.write(chunk, 0, read)
                        done += read
                        if (total > 0) progressState.update { it + (core to (done.toFloat() / total).coerceAtMost(1f)) }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun describe(e: IOException): String =
        listOfNotNull(e.javaClass.simpleName, e.message).joinToString(": ")

    /** Файл .so или .zip, выбранный пользователем. */
    suspend fun import(uri: Uri): List<Core> = withContext(Dispatchers.IO) {
        val done = runCatching {
            val name = context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
                ?: uri.lastPathSegment.orEmpty()
            context.contentResolver.openInputStream(uri)!!.use { CoreFiles.install(it, name, dir) }
        }.getOrDefault(emptyList())
        installedState.value = scan()
        errorState.update { it - done.toSet() }
        done
    }
}
