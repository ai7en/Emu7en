package com.ai7en.emu7en.library

import android.graphics.BitmapFactory
import android.text.format.DateUtils
import androidx.compose.ui.platform.LocalContext
import com.ai7en.emu7en.data.RomNames
import java.io.File
import com.ai7en.emu7en.data.SkinEntry
import com.ai7en.emu7en.data.ShaderEntry
import com.ai7en.emu7en.design.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.ai7en.emu7en.design.AlertDialog
import com.ai7en.emu7en.design.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import com.ai7en.emu7en.design.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import com.ai7en.emu7en.design.OutlinedTextField
import androidx.compose.material3.Text
import com.ai7en.emu7en.design.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ai7en.emu7en.R
import com.ai7en.emu7en.data.ArtKind
import com.ai7en.emu7en.data.CoverChoice
import com.ai7en.emu7en.data.FrameCheck
import com.ai7en.emu7en.data.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

private enum class Ask { Rename, Cover, Remove, Look }

/** Карточка игры: картинки, время в игре и все действия. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameSheet(
    game: Game,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    onRename: (String) -> Unit,
    onPickArt: (ArtKind) -> Unit,
    coverChoices: suspend (String) -> List<CoverChoice>,
    coverImage: suspend (CoverChoice) -> ByteArray?,
    onUseCover: (CoverChoice) -> Unit,
    onRedownload: () -> Unit,
    onScrape: () -> Unit,
    onRemove: () -> Unit,
    onHidden: () -> Unit,
    look: LookSource,
) {
    var ask by rememberSaveable { mutableStateOf<Ask?>(null) }
    // Жесты листа выключены: вместе с прокруткой содержимого окно дёргалось.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = false,
        dragHandle = null,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).padding(top = 8.dp)) {
                Text(stringResource(R.string.close))
            }
            GameArt(game, stringResource(R.string.game_art, game.title), Modifier.fillMaxWidth().height(220.dp))
            Text(game.title, style = MaterialTheme.typography.titleLarge)
            Text(game.console.label, color = game.console.color, style = MaterialTheme.typography.labelLarge)
            val context = LocalContext.current
            val scraped = remember(game.id, game.artVersion) { com.ai7en.emu7en.data.ScrapedStore.read(context, game.id) }
            scraped?.let { info ->
                val line = listOfNotNull(info.year, info.genre, info.players?.let { stringResource(R.string.ss_players, it) }, info.developer ?: info.publisher)
                    .joinToString(" · ")
                if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium)
                info.synopsis?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            val minutes = game.playSeconds / 60
            Text(stringResource(R.string.play_time, minutes / 60, minutes % 60))
            Text(
                if (game.lastPlayed > 0) {
                    stringResource(R.string.last_played, DateUtils.getRelativeTimeSpanString(game.lastPlayed).toString())
                } else {
                    stringResource(R.string.never_played)
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Screenshot(game)
            val saves = com.ai7en.emu7en.data.AppStorage.dir(LocalContext.current, com.ai7en.emu7en.data.AppStorage.Dir.Saves)
            val autoStates = remember(game.id) {
                val prefix = RomNames.saveName(game.fileName)
                saves.listFiles { file -> file.name.startsWith(prefix) && file.name.endsWith(".auto.state") }.orEmpty()
            }
            Button(onClick = onPlay, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (autoStates.isNotEmpty()) R.string.resume else R.string.play))
            }
            if (autoStates.isNotEmpty()) {
                FilledTonalButton(
                    onClick = {
                        autoStates.forEach(File::delete)
                        onPlay()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.restart)) }
            }
            val actions = listOf(
                (if (game.favorite) R.string.favorite_remove else R.string.favorite_add) to onFavorite,
                R.string.rename to { ask = Ask.Rename },
                R.string.look to { ask = Ask.Look },
                (if (game.hidden) R.string.unhide else R.string.hide) to onHidden,
                R.string.find_cover to { ask = Ask.Cover },
                R.string.choose_cover to { onPickArt(ArtKind.Cover) },
                R.string.choose_screenshot to { onPickArt(ArtKind.Screenshot) },
                R.string.download_art to onRedownload,
                (R.string.ss_fetch to onScrape).takeIf { com.ai7en.emu7en.data.SCRAPER_UI },
                R.string.remove_game to { ask = Ask.Remove },
            ).filterNotNull()
            actions.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (label, action) ->
                        FilledTonalButton(
                            onClick = action,
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            shape = RoundedCornerShape(20.dp),
                        ) { Text(stringResource(label)) }
                    }
                }
            }
        }
    }
    when (ask) {
        Ask.Rename -> RenameDialog(game, onDismiss = { ask = null }) { onRename(it); ask = null }
        Ask.Cover -> CoverPicker(game, coverChoices, coverImage, onDismiss = { ask = null }) { onUseCover(it); ask = null }
        Ask.Remove -> AlertDialog(
            onDismissRequest = { ask = null },
            text = { Text(stringResource(R.string.remove_confirm)) },
            confirmButton = { Button(onClick = { ask = null; onRemove() }) { Text(stringResource(R.string.remove_game)) } },
            dismissButton = { TextButton(onClick = { ask = null }) { Text(stringResource(R.string.cancel)) } },
        )
        Ask.Look -> LookDialog(look, onDismiss = { ask = null })
        null -> Unit
    }
}

@Composable
private fun Screenshot(game: Game) {
    val shot by produceState<ImageBitmap?>(null, game.screenshotPath, game.artVersion) {
        value = withContext(Dispatchers.IO) {
            game.screenshotPath?.let { decodeSampled(it, 768) }?.takeUnless { FrameCheck.isBlank(it) }?.asImageBitmap()
        }
    }
    shot?.let {
        Image(it, stringResource(R.string.game_shot, game.title), Modifier.fillMaxWidth().aspectRatio(it.width.toFloat() / it.height))
    }
}

@Composable
private fun RenameDialog(game: Game, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(game.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename)) },
        text = {
            OutlinedTextField(
                text,
                { text = it },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                supportingText = { Text(stringResource(R.string.rename_hint)) },
            )
        },
        confirmButton = { Button(onClick = { onSave(text) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun CoverPicker(
    game: Game,
    choices: suspend (String) -> List<CoverChoice>,
    image: suspend (CoverChoice) -> ByteArray?,
    onDismiss: () -> Unit,
    onPick: (CoverChoice) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(game.title) }
    // null — ещё ищем.
    val found by produceState<Result<List<CoverChoice>>?>(null, query) {
        value = null
        delay(400)
        value = try {
            Result.success(choices(query))
        } catch (e: IOException) {
            Result.failure(e)
        }
    }
    // Полный экран с неизменной разметкой: размер не зависит ни от результатов, ни от прокрутки.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.find_cover),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                }
                OutlinedTextField(
                    query,
                    { query = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.cover_query)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val result = found
                    val list = result?.getOrNull()
                    when {
                        result == null -> CircularProgressIndicator()
                        list == null -> Text(stringResource(R.string.covers_offline))
                        list.isEmpty() -> Text(stringResource(R.string.cover_nothing))
                        else -> LazyVerticalGrid(
                            columns = GridCells.Adaptive(150.dp),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(list, key = { "${it.system.name}/${it.name}" }) { choice ->
                                CoverTile(choice, image) { onPick(choice) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverTile(choice: CoverChoice, image: suspend (CoverChoice) -> ByteArray?, onClick: () -> Unit) {
    val preview by produceState<ImageBitmap?>(null, choice) {
        value = try {
            image(choice)?.let { bytes ->
                withContext(Dispatchers.Default) {
                    val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
                }
            }
        } catch (_: IOException) {
            null
        }
    }
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            preview?.let { Image(it, null, Modifier.fillMaxSize()) }
        }
        Text(choice.name, style = MaterialTheme.typography.bodySmall, maxLines = 3, minLines = 3, textAlign = TextAlign.Center)
    }
}

/** Шейдер и оформление кнопок, заданные для одной игры. */
class LookSource(
    val shaderEntries: List<ShaderEntry>,
    val ownShader: String?,
    val onShader: (String?) -> Unit,
    val skinEntries: suspend () -> List<SkinEntry>,
    val ownSkin: String?,
    val onSkin: (String?) -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookDialog(look: LookSource, onDismiss: () -> Unit) {
    var shader by remember { mutableStateOf(look.ownShader) }
    var skin by remember { mutableStateOf(look.ownSkin) }
    val skins by produceState(emptyList<SkinEntry>()) { value = look.skinEntries() }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.look)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.shader), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(shader == null, { shader = null; look.onShader(null) }, { Text(stringResource(R.string.as_console)) }, shape = RoundedCornerShape(50))
                    look.shaderEntries.forEach { entry ->
                        FilterChip(shader == entry.ref, { shader = entry.ref; look.onShader(entry.ref) }, { Text(entry.label) }, shape = RoundedCornerShape(50))
                    }
                }
                Text(stringResource(R.string.skins), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(skin == null, { skin = null; look.onSkin(null) }, { Text(stringResource(R.string.as_console)) }, shape = RoundedCornerShape(50))
                    skins.forEach { entry ->
                        FilterChip(skin == entry.ref, { skin = entry.ref; look.onSkin(entry.ref) }, { Text(entry.label) }, shape = RoundedCornerShape(50))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
