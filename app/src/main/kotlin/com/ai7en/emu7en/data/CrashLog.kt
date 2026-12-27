package com.ai7en.emu7en.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Журнал вылетов: crash.txt в папке Emu7en, а без неё — в памяти приложения.
 * Падения ядер ловит не Java, а система: они дописываются при следующем запуске (Android 11+).
 */
object CrashLog {
    private const val LOG = "crash.txt"
    private const val DUMP = "crash-native.pb"
    private const val KEPT_CHARS = 128 * 1024
    private const val ANR_BYTES = 16 * 1024
    private const val DUMP_BYTES = 4 * 1024 * 1024
    private const val SUMMARY_BYTES = 128
    private const val MARK = "=== "

    @Volatile private var playing = ""

    fun init(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                append(app, System.currentTimeMillis(), "Вылет (поток ${thread.name})", playing, error.stackTraceToString())
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Что запущено сейчас: попадает в запись о падении. null — игра закрыта. */
    fun playing(context: Context, what: String?) {
        playing = what.orEmpty()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bytes = playing.toByteArray()
            runCatching {
                context.getSystemService(ActivityManager::class.java)
                    .setProcessStateSummary(bytes.copyOf(minOf(bytes.size, SUMMARY_BYTES)))
            }
        }
    }

    /** Дописывает то, что система знает о прошлых аварийных завершениях. */
    fun collectExits(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) runCatching { collect(context) }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun collect(context: Context) {
        val preferences = context.getSharedPreferences("crash", Context.MODE_PRIVATE)
        val seen = preferences.getLong("seen", 0)
        val exits = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 16)
            .filter { it.timestamp > seen }
            .sortedBy { it.timestamp }
        exits.forEach { exit ->
            val title = title(exit) ?: return@forEach
            val body = StringBuilder()
            exit.description?.let { body.appendLine(it) }
            body.appendLine("Код/сигнал: ${exit.status}; память: ${exit.rss / 1024} МБ")
            runCatching {
                exit.traceInputStream?.use { trace ->
                    if (exit.reason == ApplicationExitInfo.REASON_ANR) {
                        body.appendLine(readUpTo(trace, ANR_BYTES).decodeToString())
                    } else {
                        file(context, DUMP).writeBytes(readUpTo(trace, DUMP_BYTES))
                        body.appendLine("Подробный дамп: $DUMP")
                    }
                }
            }
            val summary = exit.processStateSummary?.decodeToString().orEmpty()
            append(context, exit.timestamp, title, summary, body.toString())
        }
        exits.lastOrNull()?.let { preferences.edit().putLong("seen", it.timestamp).apply() }
    }

    /** null — обычное завершение, в журнал не нужно. Вылеты Java уже записаны обработчиком. */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun title(exit: ApplicationExitInfo): String? {
        // Фоновые процессы система закрывает постоянно: это не авария.
        val visible = exit.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
        return when (exit.reason) {
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "Падение нативного кода (ядро или эмулятор)"
            ApplicationExitInfo.REASON_ANR -> "Приложение не отвечало"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "Не хватило памяти".takeIf { visible }
            ApplicationExitInfo.REASON_SIGNALED -> "Процесс убит системой".takeIf { visible }
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Слишком большой расход ресурсов"
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "Не удалось запуститься"
            else -> null
        }
    }

    private fun readUpTo(input: InputStream, limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (out.size() < limit) {
            val read = input.read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun file(context: Context, name: String): File =
        if (AppStorage.shared(context)) {
            File(AppStorage.root().apply { mkdirs() }, name)
        } else {
            File(context.filesDir, name)
        }

    @Synchronized
    private fun append(context: Context, time: Long, title: String, what: String, body: String) {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(time))
        val entry = buildString {
            appendLine("$MARK$date · $title")
            appendLine("Emu7en $version · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
            if (what.isNotEmpty()) appendLine("Игра: $what")
            appendLine(redact(body.trimEnd()))
            appendLine()
        }
        val log = file(context, LOG)
        val old = if (log.isFile) log.readText() else ""
        log.writeText(trim(old + entry, KEPT_CHARS))
    }

    /** В адресах параметры могут содержать пароли и токены. */
    internal fun redact(text: String): String = text.replace(Regex("""(https?://[^\s?#]+)[?#]\S*"""), "\$1?…")

    /** Оставляет хвост журнала, по возможности начиная с целой записи. */
    internal fun trim(text: String, limit: Int): String {
        if (text.length <= limit) return text
        val tail = text.takeLast(limit)
        val start = tail.indexOf("\n$MARK")
        return if (start < 0) tail else tail.substring(start + 1)
    }

    /** Все места, где мог остаться журнал: общую папку могли включить уже после вылета. */
    private fun files(context: Context): List<File> {
        val places = listOfNotNull(context.filesDir, AppStorage.root().takeIf { AppStorage.shared(context) })
        return places.flatMap { listOf(File(it, LOG), File(it, DUMP)) }.filter { it.isFile }
    }

    /** Журнал и дамп одним zip. false — записей нет или сохранить не удалось. */
    fun export(context: Context, uri: Uri): Boolean = runCatching {
        val files = files(context)
        if (files.isEmpty()) return@runCatching false
        ZipOutputStream(context.contentResolver.openOutputStream(uri, "wt")!!).use { zip ->
            files.forEach { file ->
                val name = if (file.parentFile == context.filesDir) file.name else "Emu7en-${file.name}"
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        true
    }.getOrDefault(false)

    fun isEmpty(context: Context): Boolean = files(context).isEmpty()

    fun clear(context: Context) {
        files(context).forEach { it.delete() }
    }
}
