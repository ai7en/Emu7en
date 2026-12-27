package com.ai7en.emu7en.data

import com.ai7en.emu7en.ContinueWidget
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_ROM_BYTES = 64L * 1024 * 1024
private const val MAX_CART_BYTES = 1024 * 1024
private const val ART_WORKERS = 2
private const val GBA_BIOS_SIZE = 16 * 1024
private const val TITLES = "Named_Titles"
private const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
private const val MAX_INDEX_BYTES = 16 * 1024 * 1024
private const val LIST_TTL_MS = 7L * 24 * 60 * 60 * 1000

/** Итог загрузки: сколько найдено, сколько нет и была ли вообще связь. */
data class CoverResult(val loaded: Int, val missing: Int, val offline: Boolean)

/** Что стало с одним файлом при добавлении. */
sealed interface ImportOutcome {
    data class Done(val game: Game, val new: Boolean) : ImportOutcome
    data class Skipped(val reason: SkipReason) : ImportOutcome
}

/** Картинка в репозитории обложек. */
data class CoverChoice(val system: Console, val name: String)

private class Offline : IOException()

enum class ArtKind(val folder: String, val suffix: String) {
    Cover("Named_Boxarts", "cover"),
    Screenshot("Named_Snaps", "shot"),
}

private const val CONTENT = "content://"
private val LOCAL_ART = listOf("png", "jpg", "jpeg")

/**
 * Игры из добавленной папки остаются на месте и читаются по ссылке; в кэш попадает только запущенная.
 * Отдельные файлы копируются: постоянных разрешений на них у приложения быть не может.
 */
@Singleton
class LibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: GameDao,
    private val cores: CoreStore,
    private val shaders: ShaderRepository,
    private val displays: DisplayRepository,
    private val cheats: CheatStore,
    private val collections: CollectionStore,
    private val stats: PlayStats,
    private val skins: SkinRepository,
    private val screenScraper: ScreenScraper,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val importLock = Mutex()
    private val folderLock = Mutex()
    private val listLock = Any()
    private val artQueue = Channel<Long>(Channel.UNLIMITED)
    private val progressState = MutableStateFlow<Int?>(null)

    /** Сколько игр уже добавлено из папки; null — добавление не идёт. */
    val importProgress = progressState.asStateFlow()
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val romDir get() = File(context.filesDir, "roms").apply { mkdirs() }

    private val autoCoversState = MutableStateFlow(preferences.getBoolean("auto_covers", true))
    val autoCovers = autoCoversState.asStateFlow()

    val games: Flow<List<Game>> = dao.observe()

    private val indexes = ConcurrentHashMap<String, Map<String, String>>()
    private val names = ConcurrentHashMap<String, List<String>>()

    init {
        // Обложки качаются по очереди: сотни загрузок разом не помещаются в память.
        repeat(ART_WORKERS) {
            scope.launch {
                for (id in artQueue) {
                    val game = dao.byId(id) ?: continue
                    val result = runCatching { downloadArt(game) }
                    // Нет связи — остальные не пробуем, их доберёт «Скачать недостающие».
                    if (result.exceptionOrNull() is Offline) while (artQueue.tryReceive().isSuccess) Unit
                }
            }
        }
    }

    fun setAutoCovers(enabled: Boolean) {
        preferences.edit().putBoolean("auto_covers", enabled).apply()
        autoCoversState.value = enabled
    }

    /** Ядро для запуска: выбранное или первое установленное. */
    fun core(console: Console): Core =
        pickCore(console, preferences.getString("core_${console.name}", null), cores.installed.value)
            ?: console.cores.first()

    /**
     * Запоминает ядро первого запуска: иначе установка ещё одного молча сменила бы ядро,
     * а сейв-стейты между ядрами не переносятся.
     */
    fun pinCore(console: Console, core: Core) {
        if (!preferences.contains("core_${console.name}")) setCore(console, core)
    }

    fun setCore(console: Console, core: Core) {
        preferences.edit().putString("core_${console.name}", core.id).apply()
    }

    /** Необязательный BIOS для gpSP и mGBA. */
    suspend fun importGbaBios(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { readLimited(it, GBA_BIOS_SIZE) }
        }.getOrNull()
        if (bytes == null || bytes.size != GBA_BIOS_SIZE) return@withContext false
        val system = AppStorage.dir(context, AppStorage.Dir.Bios)
        writeAtomically(File(system, "gba_bios.bin"), bytes)
        true
    }

    /** Заносит игру (или первую игру из zip) в библиотеку: по ссылке [link] или копией. */
    suspend fun import(uri: Uri, link: Boolean = false): Game? =
        (importOne(uri, link) as? ImportOutcome.Done)?.game

    private suspend fun importOne(uri: Uri, link: Boolean): ImportOutcome = withContext(Dispatchers.IO) {
        importLock.withLock {
            val temp = File(romDir, "import.tmp")
            try {
                // Для ссылки хватает заголовка: весь файл не читается.
                // Если игру внутри так и не нашли, это архив без игр.
                var reason = SkipReason.ArchiveWithoutGame
                val name = RomStream.open(context, uri) { name, data ->
                    val head = RomStream.head(data)
                    when {
                        !RomNames.looksValid(name, head) -> null.also {
                            reason = if (name.endsWith(".md", ignoreCase = true)) SkipReason.NotSega else SkipReason.NotCart
                        }
                        !link && !temp.outputStream().use { RomStream.copy(head, data, it, MAX_ROM_BYTES) } ->
                            null.also { reason = SkipReason.TooBig }
                        else -> name
                    }
                } ?: return@withLock ImportOutcome.Skipped(reason)
                val existing = dao.byFileName(name)
                val path = when {
                    link -> uri.toString()
                    // Игру по ссылке, которая ещё открывается, копировать незачем.
                    existing != null && existing.path.startsWith(CONTENT) && readable(existing.path) -> existing.path
                    else -> File(romDir, name).also { if (!temp.renameTo(it)) throw IOException("rename failed: $it") }.absolutePath
                }
                if (existing != null) {
                    if (existing.path != path) {
                        dao.setPath(existing.id, path)
                        // Повторное добавление папки освобождает место, занятое прежней копией.
                        if (link) ownCopy(existing.path)?.delete()
                    }
                    return@withLock ImportOutcome.Done(dao.byId(existing.id) ?: existing, new = false)
                }
                val id = dao.insert(Game(fileName = name, path = path))
                val game = dao.byId(id) ?: throw IOException("game not saved")
                // Этикетка картриджа берётся из самого файла: сеть и настройка обложек не нужны.
                if (game.console == Console.PICO8) adoptArt(game, ArtKind.Cover)
                if (autoCovers.value) artQueue.trySend(game.id)
                ImportOutcome.Done(game, new = true)
            } finally {
                temp.delete()
            }
        }
    }

    private fun ownCopy(path: String): File? = File(path).takeIf { it.parentFile == romDir }

    private fun readable(path: String): Boolean =
        runCatching { context.contentResolver.openInputStream(Uri.parse(path))!!.close() }.isSuccess

    /** Файл игры для ядра. null — оригинал перемещён, удалён или доступ к нему отозван. */
    suspend fun playablePath(game: Game): String? = withContext(Dispatchers.IO) {
        if (!game.path.startsWith(CONTENT)) return@withContext game.path.takeIf { File(it).exists() }
        runCatching {
            val directory = File(context.cacheDir, "play").apply { deleteRecursively(); mkdirs() }
            val target = File(directory, game.fileName)
            val complete = RomStream.open(context, Uri.parse(game.path)) { _, data ->
                target.outputStream().use { RomStream.copy(ByteArray(0), data, it, MAX_ROM_BYTES) }
            }
            target.path.takeIf { complete == true }
        }.getOrNull()
    }

    /** Идёт на своём scope: уход с экрана не обрывает добавление. */
    suspend fun importFolder(tree: Uri): ScanReport = adding { log -> scanFolder(tree, log) }

    /** Отдельные файлы, выбранные пользователем. */
    suspend fun importFiles(uris: List<Uri>): ScanReport = adding { log ->
        uris.forEach { uri ->
            val name = displayName(uri)
            if (log.accepts(name)) addOne(uri, name, link = false, log)
        }
    }

    private suspend fun adding(block: suspend (ScanLog) -> Unit): ScanReport = scope.async {
        folderLock.withLock {
            progressState.value = 0
            try {
                ScanLog().also { block(it) }.report()
            } finally {
                progressState.value = null
            }
        }
    }.await()

    private fun displayName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

    private suspend fun addOne(uri: Uri, name: String, link: Boolean, log: ScanLog) {
        runCatching { importOne(uri, link) }
            .onSuccess { outcome ->
                when (outcome) {
                    is ImportOutcome.Done -> {
                        log.game(outcome.game.console, outcome.new)
                        progressState.value = log.found
                    }
                    is ImportOutcome.Skipped -> log.skip(outcome.reason, name)
                }
            }
            .onFailure { log.skip(SkipReason.Unreadable, name) }
    }

    private suspend fun scanFolder(tree: Uri, log: ScanLog) {
        val link = runCatching {
            context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.isSuccess
        val pending = ArrayDeque(listOf(DocumentsContract.getTreeDocumentId(tree)))
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        while (pending.isNotEmpty()) {
            val files = mutableListOf<Pair<Uri, String>>()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, pending.removeFirst())
            // Сначала весь список папки: курсор не держится открытым, пока читаются игры.
            runCatching {
                context.contentResolver.query(children, columns, null, null, null)!!.use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0)
                        val name = cursor.getString(1).orEmpty()
                        if (cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                            pending.add(id)
                        } else if (log.accepts(name)) {
                            files.add(DocumentsContract.buildDocumentUriUsingTree(tree, id) to name)
                        }
                    }
                }
            }.onFailure { log.badFolder() }
            files.forEach { (uri, name) -> addOne(uri, name, link, log) }
        }
    }

    suspend fun game(id: Long): Game? = dao.byId(id)

    suspend fun markPlayed(id: Long) {
        dao.touch(id, System.currentTimeMillis())
        dao.byId(id)?.let { ContinueWidget.show(context, it) }
    }

    /** Убирает игру из списка. Сохранения остаются. */
    suspend fun remove(game: Game) = withContext(Dispatchers.IO) {
        dao.delete(game.id)
        displays.forgetGame(game.id)
        shaders.forgetGame(game.id) // id удалённой игры SQLite может выдать повторно
        cheats.forget(game.id)
        collections.forget(game.id)
        skins.forgetGame(game.id)
        ContinueWidget.forget(context, game.id)
        ownCopy(game.path)?.delete() // оригиналы из папки пользователя не трогаем
        listOfNotNull(game.coverPath, game.screenshotPath).forEach { File(it).delete() }
        ScrapedStore.forget(context, game.id)
    }

    /** Сведения и картинки из ScreenScraper. Выбранные пользователем картинки не заменяются. */
    suspend fun scrape(game: Game): ScrapeOutcome = screenScraper.scrape(game) { kind, bytes ->
        val current = dao.byId(game.id) ?: return@scrape false
        val custom = if (kind == ArtKind.Cover) current.customCover else current.customScreenshot
        !custom && storeArt(game.id, kind, bytes, custom = false)
    }

    suspend fun downloadMissingArt(): CoverResult = withContext(Dispatchers.IO) {
        val missing = dao.all().filter { it.coverPath == null }
        // Сначала картинки, которые пользователь сам положил в папку: для них сеть не нужна.
        val pending = missing.filterNot { adoptArt(it, ArtKind.Cover) }
        var loaded = missing.size - pending.size
        for (game in pending) {
            try {
                if (downloadArt(game)) loaded++
            } catch (_: IOException) {
                return@withContext CoverResult(loaded, missing.size - loaded, offline = true)
            }
        }
        CoverResult(loaded, missing.size - loaded, offline = false)
    }

    /** true — обложка скачана. Без связи с сервером бросает IOException. */
    suspend fun downloadArt(game: Game, replace: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        var coverLoaded = false
        ArtKind.entries.forEach { kind ->
            val current = dao.byId(game.id) ?: return@forEach
            val (path, custom) = when (kind) {
                ArtKind.Cover -> current.coverPath to current.customCover
                ArtKind.Screenshot -> current.screenshotPath to current.customScreenshot
            }
            if (!replace && (custom || path != null)) return@forEach
            if (!replace && adoptArt(current, kind)) {
                if (kind == ArtKind.Cover) coverLoaded = true
                return@forEach
            }
            val bytes = fetchThumbnail(current, kind) ?: return@forEach
            if (storeArt(current.id, kind, bytes, custom = false) && kind == ArtKind.Cover) coverLoaded = true
        }
        coverLoaded
    }

    suspend fun setCustomArt(id: Long, kind: ArtKind, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { readLimited(it, MAX_IMAGE_BYTES) }
        }.getOrNull() ?: return@withContext false
        storeArt(id, kind, bytes, custom = true)
    }

    /** Кадр из игры. Выбранную пользователем картинку заменяет только явное действие. */
    suspend fun setFrame(id: Long, kind: ArtKind, frame: Bitmap, explicit: Boolean) = withContext(Dispatchers.IO) {
        val game = dao.byId(id) ?: return@withContext
        if (!explicit && (game.customScreenshot || FrameCheck.isBlank(frame))) return@withContext
        val png = ByteArrayOutputStream().also { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
        storeArt(id, kind, png.toByteArray(), custom = explicit)
    }

    private fun artFolder(console: Console, kind: ArtKind): File {
        val dir = if (kind == ArtKind.Cover) AppStorage.Dir.Covers else AppStorage.Dir.Screenshots
        return File(AppStorage.dir(context, dir), console.name).apply { mkdirs() }
    }

    private fun artFile(game: Game, kind: ArtKind) = File(artFolder(game.console, kind), "${game.fileName}.png")

    /** Картинка с именем игры, уже лежащая в папке обложек или скриншотов. */
    private suspend fun adoptArt(game: Game, kind: ArtKind): Boolean {
        val folder = artFolder(game.console, kind)
        val names = listOf(game.fileName, RomNames.baseName(game.fileName))
        val file = names.flatMap { name -> LOCAL_ART.map { File(folder, "$name.$it") } }.firstOrNull { it.isFile }
            ?: return kind == ArtKind.Cover && adoptCartLabel(game)
        setArt(game.id, kind, file.path, custom = true)
        return true
    }

    private suspend fun adoptCartLabel(game: Game): Boolean {
        if (game.console != Console.PICO8 || !game.fileName.endsWith(".p8.png", ignoreCase = true)) return false
        val label = runCatching {
            val bytes = if (game.path.startsWith(CONTENT)) {
                RomStream.open(context, Uri.parse(game.path)) { _, data -> readLimited(data, MAX_CART_BYTES) }
            } else {
                File(game.path).inputStream().use { readLimited(it, MAX_CART_BYTES) }
            }
            bytes?.let(CartLabel::png)
        }.getOrNull() ?: return false
        return storeArt(game.id, ArtKind.Cover, label, custom = false)
    }

    private suspend fun setArt(id: Long, kind: ArtKind, path: String, custom: Boolean) {
        val version = System.currentTimeMillis()
        when (kind) {
            ArtKind.Cover -> dao.setCover(id, path, custom, version)
            ArtKind.Screenshot -> dao.setScreenshot(id, path, custom, version)
        }
    }

    private suspend fun storeArt(id: Long, kind: ArtKind, bytes: ByteArray, custom: Boolean): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return false
        val game = dao.byId(id) ?: return false
        val file = artFile(game, kind)
        writeAtomically(file, bytes)
        setArt(id, kind, file.absolutePath, custom)
        return true
    }

    /**
     * Переносит сохранения, шейдеры, макеты, BIOS и картинки в папку Emu7en или обратно.
     * Обратный перенос оставляет папку на месте.
     */
    suspend fun useSharedFolder(enable: Boolean): Boolean = withContext(Dispatchers.IO) {
        importLock.withLock {
            runCatching {
                check(!enable || AppStorage.hasAccess())
                val files = AppStorage.Dir.entries.filter { it != AppStorage.Dir.Covers && it != AppStorage.Dir.Screenshots }
                if (AppStorage.hasAccess()) {
                    files.forEach {
                        AppStorage.merge(AppStorage.location(context, it, !enable), AppStorage.location(context, it, enable))
                    }
                }
                AppStorage.setRequested(context, enable)
                if (enable) {
                    File(AppStorage.root(), "roms").mkdirs()
                    AppStorage.installExamples(context, force = true)
                }
                relocateArt()
                if (enable) files.forEach { AppStorage.location(context, it, shared = false).deleteRecursively() }
            }.isSuccess
        }
    }

    private suspend fun relocateArt() {
        dao.all().forEach { game ->
            listOf(
                Triple(ArtKind.Cover, game.coverPath, game.customCover),
                Triple(ArtKind.Screenshot, game.screenshotPath, game.customScreenshot),
            ).forEach { (kind, path, custom) ->
                val source = path?.let(::File)?.takeIf { it.isFile } ?: return@forEach
                val target = artFile(game, kind)
                if (source == target) return@forEach
                source.copyTo(target, overwrite = true)
                setArt(game.id, kind, target.absolutePath, custom)
                if (source.path.startsWith(context.filesDir.path)) source.delete()
            }
        }
    }

    /** Сначала точные имена, затем поиск по списку файлов репозитория. */
    private fun fetchThumbnail(game: Game, kind: ArtKind): ByteArray? {
        if (!game.console.hasThumbnails) return null
        for (system in game.console.thumbnailFallbacks) {
            for (name in RomNames.thumbnailCandidates(game.fileName)) {
                image(system, kind, name)?.let { return it }
            }
        }
        val wanted = CoverIndex.key(RomNames.baseName(game.fileName))
        for (system in game.console.thumbnailFallbacks) {
            val name = index(system, kind.folder)[wanted] ?: continue
            image(system, kind, name)?.let { return it }
        }
        // Нет коробки (хоумбрю, редкие игры): подойдёт титульный экран.
        if (kind == ArtKind.Cover) {
            for (system in game.console.thumbnailFallbacks) {
                for (name in RomNames.thumbnailCandidates(game.fileName)) {
                    image(system, TITLES, name)?.let { return it }
                }
                val found = index(system, TITLES)[wanted] ?: continue
                image(system, TITLES, found)?.let { return it }
            }
        }
        return null
    }

    private fun image(console: Console, kind: ArtKind, name: String) = image(console, kind.folder, name)

    private fun image(console: Console, folder: String, name: String): ByteArray? {
        val bytes = download(CoverIndex.fileUrl(console.thumbnailSystem, folder, name)) ?: return null
        val target = CoverIndex.linkTarget(bytes) ?: return bytes
        return download(CoverIndex.fileUrl(console.thumbnailSystem, folder, target))
    }

    private fun index(console: Console, folder: String): Map<String, String> = synchronized(listLock) {
        val cacheKey = "${console.name}/$folder"
        indexes[cacheKey] ?: CoverIndex.build(namesIn(console, folder)).also { if (it.isNotEmpty()) indexes[cacheKey] = it }
    }

    /** Список файлов кэшируется на неделю: GitHub даёт мало запросов без входа. */
    private fun names(console: Console, kind: ArtKind) = namesIn(console, kind.folder)

    private fun namesIn(console: Console, folder: String): List<String> = synchronized(listLock) {
        val cacheKey = "${console.name}/$folder"
        names[cacheKey]?.let { return@synchronized it }
        val cache = File(context.cacheDir, "covers-${console.name}.json")
        val fresh = cache.exists() && System.currentTimeMillis() - cache.lastModified() < LIST_TTL_MS
        val tree = if (fresh) {
            cache.readText()
        } else {
            val bytes = download(CoverIndex.listUrl(console.thumbnailSystem), MAX_INDEX_BYTES)
                ?: return@synchronized emptyList()
            writeAtomically(cache, bytes)
            bytes.decodeToString()
        }
        // Ответ большой: разбирается один раз сразу на все папки.
        val parsed = CoverIndex.parse(tree)
        (ArtKind.entries.map { it.folder } + TITLES).forEach { names["${console.name}/$it"] = parsed[it].orEmpty() }
        parsed[folder].orEmpty()
    }

    /** Варианты обложек для ручного выбора. Без связи бросает IOException. */
    suspend fun coverChoices(console: Console, query: String): List<CoverChoice> = withContext(Dispatchers.IO) {
        console.thumbnailFallbacks.filter { it.hasThumbnails }.flatMap { system ->
            CoverIndex.search(names(system, ArtKind.Cover), query).map { CoverChoice(system, it) }
        }
    }

    suspend fun coverImage(choice: CoverChoice): ByteArray? = withContext(Dispatchers.IO) {
        image(choice.system, ArtKind.Cover, choice.name)
    }

    suspend fun useCover(id: Long, choice: CoverChoice): Boolean = withContext(Dispatchers.IO) {
        val bytes = image(choice.system, ArtKind.Cover, choice.name) ?: return@withContext false
        storeArt(id, ArtKind.Cover, bytes, custom = true)
    }

    suspend fun setFavorites(ids: List<Long>, favorite: Boolean) = dao.setFavorites(ids, favorite)

    suspend fun setHidden(ids: List<Long>, hidden: Boolean) = dao.setHidden(ids, hidden)

    suspend fun removeAll(ids: List<Long>) {
        val all = dao.all().filter { it.id in ids }
        all.forEach { remove(it) }
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)

    suspend fun addPlayTime(id: Long, seconds: Long) {
        dao.addPlayTime(id, seconds)
        dao.byId(id)?.let { stats.add(it.console, seconds) }
    }

    /** Пустое название возвращает имя из файла. */
    suspend fun rename(id: Long, title: String) = dao.rename(id, title.trim().ifEmpty { null })

    /** null — такого файла нет; IOException — нет связи или сервер не отвечает. */
    private fun download(url: String, limit: Int = MAX_IMAGE_BYTES): ByteArray? {
        if (com.ai7en.emu7en.core.Network.isOffline) throw Offline()
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "Emu7en")
        try {
            return when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> connection.inputStream.use { readLimited(it, limit) }
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw Offline().also { android.util.Log.w("Emu7en", "covers: HTTP $code $url") }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return out.toByteArray()
            if (out.size() + count > limit) return null
            out.write(buffer, 0, count)
        }
    }

    private fun writeAtomically(file: File, bytes: ByteArray) {
        val tmp = File(file.path + ".${Thread.currentThread().id}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) throw IOException("rename failed: $file")
    }
}
