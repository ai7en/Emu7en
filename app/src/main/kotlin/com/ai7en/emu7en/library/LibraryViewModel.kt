package com.ai7en.emu7en.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ai7en.emu7en.data.ArtKind
import com.ai7en.emu7en.data.CollectionStore
import com.ai7en.emu7en.data.Console
import com.ai7en.emu7en.data.ShaderChoice
import com.ai7en.emu7en.data.ShaderRepository
import com.ai7en.emu7en.data.SkinRepository
import com.ai7en.emu7en.data.CoverChoice
import com.ai7en.emu7en.data.Game
import com.ai7en.emu7en.data.SettingsRepository
import com.ai7en.emu7en.data.LibraryStyle
import com.ai7en.emu7en.data.CoverResult
import com.ai7en.emu7en.data.LibraryRepository
import com.ai7en.emu7en.data.ScanReport
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

sealed interface LibraryMessage {
    data class Imported(val count: Int) : LibraryMessage
    data class Covers(val result: CoverResult) : LibraryMessage
    data object Searching : LibraryMessage
    data object Offline : LibraryMessage
    data object NotFound : LibraryMessage
    data object Failed : LibraryMessage
    data class Scraped(val outcome: com.ai7en.emu7en.data.ScrapeOutcome) : LibraryMessage
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val collectionStore: CollectionStore,
    private val shaders: ShaderRepository,
    private val skins: SkinRepository,
) : ViewModel() {
    val settings = settingsRepository.settings

    fun setStyle(style: LibraryStyle) = settingsRepository.update { it.copy(libraryStyle = style) }

    fun setIconScale(scale: Float) =
        settingsRepository.update { it.copy(iconScale = scale.coerceIn(com.ai7en.emu7en.data.IconScales)) }

    val games = repository.games
        // Пока добавляются сотни игр, список перестраивается не чаще трёх раз в секунду.
        .conflate()
        .transform { emit(it); delay(300) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val autoCovers = repository.autoCovers
    val importProgress = repository.importProgress

    private val messageChannel = Channel<LibraryMessage>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    fun setAutoCovers(enabled: Boolean) = repository.setAutoCovers(enabled)

    private val reportState = MutableStateFlow<ScanReport?>(null)
    val report = reportState.asStateFlow()

    fun dismissReport() {
        reportState.value = null
    }

    fun addFiles(uris: List<Uri>) = launch {
        if (uris.isEmpty()) return@launch
        val result = repository.importFiles(uris)
        // Всё добавилось — хватит короткого сообщения, окно только мешало бы.
        if (result.hasProblems) {
            reportState.value = result
        } else {
            messageChannel.send(LibraryMessage.Imported(result.added + result.known))
        }
    }

    fun addFolder(tree: Uri) = launch { reportState.value = repository.importFolder(tree) }

    fun downloadMissing() = launch {
        messageChannel.send(LibraryMessage.Searching)
        messageChannel.send(LibraryMessage.Covers(repository.downloadMissingArt()))
    }

    fun scrape(game: Game) = launch {
        messageChannel.send(LibraryMessage.Searching)
        messageChannel.send(LibraryMessage.Scraped(repository.scrape(game)))
    }

    fun redownload(game: Game) = launch {
        messageChannel.send(LibraryMessage.Searching)
        try {
            if (!repository.downloadArt(game, replace = true)) messageChannel.send(LibraryMessage.NotFound)
        } catch (_: IOException) {
            messageChannel.send(LibraryMessage.Offline)
        }
    }

    val collections = collectionStore.collections

    fun bulkFavorite(ids: List<Long>, value: Boolean) = launch { repository.setFavorites(ids, value) }

    fun bulkHidden(ids: List<Long>, value: Boolean) = launch { repository.setHidden(ids, value) }

    fun bulkRemove(ids: List<Long>) = launch { repository.removeAll(ids) }

    fun addToCollection(name: String, ids: List<Long>) = collectionStore.add(name, ids)

    fun deleteCollection(name: String) = collectionStore.delete(name)

    fun shaderEntries() = shaders.entries()

    /** Свой шейдер игры или null, если действует общий для консоли. */
    fun ownShader(game: Game): String? = shaders.choice(game.console, game.id).takeIf { it.perGame }?.ref

    fun setShader(game: Game, ref: String?) {
        if (ref == null) shaders.forgetGame(game.id) else shaders.save(game.console, game.id, ShaderChoice(ref, true, emptyMap()))
    }

    suspend fun skinEntries(console: Console) = skins.entries(console)

    fun ownSkin(game: Game): String? = skins.ownSkin(game.id)

    fun setSkin(game: Game, ref: String?) = skins.selectForGame(game.id, ref)

    fun toggleFavorite(game: Game) = launch { repository.setFavorite(game.id, !game.favorite) }

    fun rename(game: Game, title: String) = launch { repository.rename(game.id, title) }

    suspend fun coverChoices(console: Console, query: String) = repository.coverChoices(console, query)

    suspend fun coverImage(choice: CoverChoice) = repository.coverImage(choice)

    fun useCover(id: Long, choice: CoverChoice) = launch {
        if (!repository.useCover(id, choice)) messageChannel.send(LibraryMessage.NotFound)
    }

    fun setArt(id: Long, kind: ArtKind, uri: Uri) = launch {
        if (!repository.setCustomArt(id, kind, uri)) messageChannel.send(LibraryMessage.Failed)
    }

    fun remove(game: Game) = launch { repository.remove(game) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }.onFailure { messageChannel.send(LibraryMessage.Failed) }
        }
    }
}
