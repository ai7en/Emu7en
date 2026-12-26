package com.ai7en.emu7en.library

import android.content.Intent
import android.os.Bundle
import javax.inject.Inject
import com.ai7en.emu7en.data.SaveBackup
import androidx.lifecycle.lifecycleScope
import com.ai7en.emu7en.publishShortcuts
import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ai7en.emu7en.R
import com.ai7en.emu7en.data.ArtKind
import com.ai7en.emu7en.design.Emu7enTheme
import com.ai7en.emu7en.player.PlayerActivity
import com.ai7en.emu7en.settings.SettingsActivity
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: LibraryViewModel by viewModels()

    @Inject lateinit var backup: SaveBackup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch { backup.runAutoIfDue() }
        // Долгое нажатие на значок приложения: три последние игры.
        lifecycleScope.launch {
            viewModel.games.collect { publishShortcuts(this@MainActivity, it) }
        }
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            Emu7enTheme(settings.theme, settings.wallpaperColors) {
                val games by viewModel.games.collectAsStateWithLifecycle()
                val autoCovers by viewModel.autoCovers.collectAsStateWithLifecycle()
                val collections by viewModel.collections.collectAsStateWithLifecycle()
                var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
                val artTarget = rememberSaveable { mutableStateOf<Pair<Long, String>?>(null) }

                val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
                    viewModel.addFiles(it)
                }
                val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
                    it?.let(viewModel::addFolder)
                }
                val image = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    val target = artTarget.value
                    if (uri != null && target != null) {
                        viewModel.setArt(target.first, ArtKind.valueOf(target.second), uri)
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.messages.collect { message ->
                        val text = when (message) {
                            is LibraryMessage.Imported -> if (message.failed == 0) {
                                getString(R.string.imported, message.count)
                            } else {
                                getString(R.string.imported_failed, message.count, message.failed)
                            }
                            is LibraryMessage.Covers -> with(message.result) {
                                getString(
                                    if (offline) R.string.covers_offline_partial else R.string.covers_result,
                                    loaded,
                                    missing,
                                )
                            }
                            LibraryMessage.Searching -> getString(R.string.covers_searching)
                            LibraryMessage.Offline -> getString(R.string.covers_offline)
                            LibraryMessage.NotFound -> getString(R.string.covers_not_found)
                            LibraryMessage.Failed -> getString(R.string.failed)
                            is LibraryMessage.Scraped -> when (val o = message.outcome) {
                                is com.ai7en.emu7en.data.ScrapeOutcome.Done -> getString(R.string.ss_done)
                                com.ai7en.emu7en.data.ScrapeOutcome.NotConfigured -> getString(R.string.ss_not_configured)
                                com.ai7en.emu7en.data.ScrapeOutcome.Offline -> getString(R.string.covers_offline)
                                com.ai7en.emu7en.data.ScrapeOutcome.NotFound -> getString(R.string.ss_not_found)
                                com.ai7en.emu7en.data.ScrapeOutcome.BadKeys -> getString(R.string.ss_bad_keys)
                                com.ai7en.emu7en.data.ScrapeOutcome.Quota -> getString(R.string.ss_quota)
                                is com.ai7en.emu7en.data.ScrapeOutcome.Failed -> getString(R.string.ss_failed, o.code)
                            }
                        }
                        Toast.makeText(this@MainActivity, text, Toast.LENGTH_SHORT).show()
                    }
                }

                val play = remember { { id: Long -> startActivity(PlayerActivity.intent(this, id)) } }

                val importing by viewModel.importProgress.collectAsStateWithLifecycle()

                LibraryScreen(
                    importing = importing,
                    allGames = games,
                    collections = collections,
                    hideDuplicates = settings.hideDuplicates,
                    onBulkFavorite = viewModel::bulkFavorite,
                    onBulkHidden = viewModel::bulkHidden,
                    onBulkRemove = viewModel::bulkRemove,
                    onAddToCollection = viewModel::addToCollection,
                    onDeleteCollection = viewModel::deleteCollection,
                    style = settings.libraryStyle,
                    plate = settings.listPlate,
                    onStyle = viewModel::setStyle,
                    iconScale = settings.iconScale,
                    onIconScale = viewModel::setIconScale,
                    autoCovers = autoCovers,
                    onAutoCovers = viewModel::setAutoCovers,
                    onAddFiles = { files.launch(arrayOf("*/*")) },
                    onAddFolder = { folder.launch(null) },
                    onDownloadMissing = viewModel::downloadMissing,
                    onSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
                    onPlay = play,
                    onDetails = { selectedId = it },
                )

                games.firstOrNull { it.id == selectedId }?.let { game ->
                    GameSheet(
                        game = game,
                        onDismiss = { selectedId = null },
                        onPlay = { selectedId = null; play(game.id) },
                        onFavorite = { viewModel.toggleFavorite(game) },
                        onRename = { viewModel.rename(game, it) },
                        onPickArt = { kind ->
                            artTarget.value = game.id to kind.name
                            image.launch(arrayOf("image/*"))
                        },
                        coverChoices = { viewModel.coverChoices(game.console, it) },
                        coverImage = viewModel::coverImage,
                        onUseCover = { viewModel.useCover(game.id, it) },
                        onRedownload = { viewModel.redownload(game) },
                        onScrape = { viewModel.scrape(game) },
                        onRemove = { selectedId = null; viewModel.remove(game) },
                        onHidden = { viewModel.bulkHidden(listOf(game.id), !game.hidden) },
                        look = LookSource(
                            shaderEntries = remember { viewModel.shaderEntries() },
                            ownShader = viewModel.ownShader(game),
                            onShader = { viewModel.setShader(game, it) },
                            skinEntries = { viewModel.skinEntries(game.console) },
                            ownSkin = viewModel.ownSkin(game),
                            onSkin = { viewModel.setSkin(game, it) },
                        ),
                    )
                }
            }
        }
    }
}
