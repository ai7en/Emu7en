package com.ai7en.emu7en.settings

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.ScrollState
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.ai7en.emu7en.data.CrashLog
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import kotlinx.coroutines.flow.first
import com.ai7en.emu7en.data.PlayStats
import com.ai7en.emu7en.data.SaveBackup
import com.ai7en.emu7en.design.Button
import com.ai7en.emu7en.design.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import com.ai7en.emu7en.design.FilledTonalButton
import com.ai7en.emu7en.design.FilledTonalIconButton
import com.ai7en.emu7en.design.FilterChip
import com.ai7en.emu7en.design.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.ai7en.emu7en.design.Slider
import com.ai7en.emu7en.design.Switch
import androidx.compose.material3.Text
import com.ai7en.emu7en.design.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ai7en.emu7en.R
import com.ai7en.emu7en.data.AppStorage
import com.ai7en.emu7en.data.Aspect
import com.ai7en.emu7en.data.Console
import com.ai7en.emu7en.data.LibraryRepository
import com.ai7en.emu7en.data.PadKey
import com.ai7en.emu7en.data.SettingsRepository
import com.ai7en.emu7en.data.SkinEntry
import com.ai7en.emu7en.data.SkinRepository
import com.ai7en.emu7en.design.Emu7enTheme
import com.ai7en.emu7en.design.GlassBackground
import com.ai7en.emu7en.design.ThemeMode
import com.ai7en.emu7en.design.glass
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

private enum class SettingsTab(val title: Int) {
    Look(R.string.tab_look),
    Controls(R.string.tab_controls),
    Files(R.string.tab_files),
    Other(R.string.tab_other),
}

@AndroidEntryPoint
class SettingsActivity : ComponentActivity() {
    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var library: LibraryRepository

    @Inject lateinit var cores: com.ai7en.emu7en.data.CoreStore

    @Inject lateinit var scraper: com.ai7en.emu7en.data.ScreenScraper

    @Inject lateinit var skins: SkinRepository

    @Inject lateinit var packs: com.ai7en.emu7en.data.PackImporter

    @Inject lateinit var backup: SaveBackup

    @Inject lateinit var stats: PlayStats

    /** Кнопка, для которой ждём нажатие на геймпаде. */
    private var waiting by mutableStateOf<PadKey?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val current by settings.settings.collectAsStateWithLifecycle()
            Emu7enTheme(current.theme, current.wallpaperColors) { SettingsScreen() }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val target = waiting
        if (target == null || event.keyCode == KeyEvent.KEYCODE_BACK) {
            waiting = null
            return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            settings.update { current ->
                // Одна кнопка геймпада — одно действие: прежнему владельцу достаётся старая.
                val old = current.keys.getValue(target)
                val keys = current.keys.mapValues { (_, code) -> if (code == event.keyCode) old else code }
                current.copy(keys = keys + (target to event.keyCode))
            }
        } else {
            waiting = null
        }
        return true
    }

    @Composable
    private fun StatsBlock() {
        val games by produceState(emptyList<com.ai7en.emu7en.data.Game>()) { value = library.games.first() }
        val week = remember { stats.lastDays(7) }
        val total = games.sumOf { it.playSeconds }
        val top = games.filter { it.playSeconds > 0 }.sortedByDescending { it.playSeconds }.take(5)
        fun format(seconds: Long) = getString(R.string.hours_minutes, seconds / 3600, seconds % 3600 / 60)
        Text(stringResource(R.string.stats_total, format(total)))
        Text(stringResource(R.string.stats_streak, stats.streak()))
        stats.byConsole().firstOrNull()?.let { Text(stringResource(R.string.stats_console, it.first.label, format(it.second))) }
        val peak = (week.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
        Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            week.forEach { (day, seconds) ->
                val label = java.time.LocalDate.ofEpochDay(day).dayOfWeek
                    .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
                Column(
                    Modifier.weight(1f).semantics { contentDescription = "$label: ${format(seconds)}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((64f * seconds / peak).coerceAtLeast(4f).dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = if (seconds > 0) 1f else 0.25f), RoundedCornerShape(8.dp)),
                    )
                    Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
        top.forEach { Text("${it.title} — ${format(it.playSeconds)}", style = MaterialTheme.typography.bodyMedium) }
    }

    private fun toast(message: String?) =
        Toast.makeText(this, message ?: getString(R.string.failed), Toast.LENGTH_SHORT).show()

    @Composable
    private fun SettingsScreen() {
        val current by settings.settings.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        val bios = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    val message = if (library.importGbaBios(uri)) R.string.bios_added else R.string.bios_bad
                    Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
        val coreFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    val done = cores.import(uri)
                    toast(
                        if (done.isEmpty()) getString(R.string.core_error_file)
                        else getString(R.string.core_added, done.joinToString { it.label }),
                    )
                }
            }
        }
        var coreWarning by remember { mutableStateOf(false) }
        if (coreWarning) {
            AlertDialog(
                onDismissRequest = { coreWarning = false },
                text = { Text(stringResource(R.string.core_warning)) },
                confirmButton = {
                    Button(onClick = { coreWarning = false; coreFile.launch(arrayOf("*/*")) }) {
                        Text(stringResource(R.string.core_choose_file))
                    }
                },
                dismissButton = { TextButton(onClick = { coreWarning = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        val exportLog = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { CrashLog.export(this@SettingsActivity, uri) }
                    toast(if (ok) getString(R.string.done) else null)
                }
            }
        }
        var imported by remember { mutableStateOf(0) }
        var tab by rememberSaveable { mutableStateOf(SettingsTab.Look) }
        var restore by remember { mutableStateOf<Uri?>(null) }
        val exportSaves = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) {
                scope.launch { toast(backup.export(uri)?.let { getString(R.string.backup_done, it) }) }
            }
        }
        val importSaves = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restore = it }
        restore?.let { uri ->
            AlertDialog(
                onDismissRequest = { restore = null },
                text = { Text(stringResource(R.string.restore_confirm)) },
                confirmButton = {
                    Button(onClick = {
                        restore = null
                        scope.launch { toast(backup.restore(uri)?.let { getString(R.string.restore_done, it) }) }
                    }) { Text(stringResource(R.string.restore)) }
                },
                dismissButton = { TextButton(onClick = { restore = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        val skinFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    val ok = skins.import(uri)
                    if (ok) imported++
                    val message = if (ok) R.string.done else R.string.skin_bad
                    Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_SHORT).show()
                }
            }
        }
        val packFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    val result = packs.import(uri)
                    if (result.total > 0) imported++
                    val message = if (result.total > 0) {
                        getString(R.string.pack_done, result.shaders, result.skins)
                    } else {
                        getString(R.string.pack_bad)
                    }
                    Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_LONG).show()
                }
            }
        }
        GlassBackground {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = ::finish) {
                        Icon(Icons.Rounded.ArrowBack, stringResource(R.string.back))
                    }
                    Text(
                        stringResource(R.string.settings),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SettingsTab.entries.forEach { entry ->
                        FilterChip(
                            selected = tab == entry,
                            onClick = {
                                tab = entry
                                // Назначение кнопки геймпада не должно ждать на скрытой вкладке.
                                waiting = null
                            },
                            label = { Text(stringResource(entry.title)) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
                // У каждой вкладки своя прокрутка: новая открывается сверху.
                val scroll = rememberSaveable(tab, saver = ScrollState.Saver) { ScrollState(0) }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    when (tab) {
                        SettingsTab.Look -> {
                            Section(R.string.appearance) {
                                val themes = mapOf(
                                    ThemeMode.System to stringResource(R.string.theme_system),
                                    ThemeMode.Light to stringResource(R.string.theme_light),
                                    ThemeMode.Dark to stringResource(R.string.theme_dark),
                                    ThemeMode.Amoled to "AMOLED",
                                    ThemeMode.Relief to stringResource(R.string.theme_relief),
                                    ThemeMode.ReliefNight to stringResource(R.string.theme_relief_night),
                                )
                                Chips(ThemeMode.entries, current.theme, { themes.getValue(it) }) { value ->
                                    settings.update { it.copy(theme = value) }
                                }
                                Toggle(R.string.wallpaper_colors, current.wallpaperColors) { value ->
                                    settings.update { it.copy(wallpaperColors = value) }
                                }
                            }
                            Section(R.string.library) {
                                Toggle(R.string.hide_duplicates, current.hideDuplicates) { value ->
                                    settings.update { it.copy(hideDuplicates = value) }
                                }
                                Text(stringResource(R.string.hide_duplicates_hint), style = MaterialTheme.typography.bodySmall)
                                Percent(R.string.icon_size, current.iconScale, com.ai7en.emu7en.data.IconScales) { value ->
                                    settings.update { it.copy(iconScale = value) }
                                }
                                Text(stringResource(R.string.list_plate))
                                Chips(
                                    com.ai7en.emu7en.data.ListPlate.entries,
                                    current.listPlate,
                                    {
                                        getString(
                                            when (it) {
                                                com.ai7en.emu7en.data.ListPlate.Soft -> R.string.plate_soft
                                                com.ai7en.emu7en.data.ListPlate.Relief -> R.string.plate_relief
                                                com.ai7en.emu7en.data.ListPlate.Console -> R.string.plate_console
                                                com.ai7en.emu7en.data.ListPlate.Glass -> R.string.plate_glass
                                            },
                                        )
                                    },
                                ) { value -> settings.update { it.copy(listPlate = value) } }
                            }
                            Section(R.string.video) {
                                Text(stringResource(R.string.aspect_title), style = MaterialTheme.typography.titleSmall)
                                val aspectNames = Aspect.entries.associateWith { com.ai7en.emu7en.player.aspectLabel(it) }
                                Chips(Aspect.entries, current.aspect, { aspectNames.getValue(it) }) { value ->
                                    settings.update { it.copy(aspect = value) }
                                }
                                Text(stringResource(R.string.zoom_title), style = MaterialTheme.typography.titleSmall)
                                val zoomNames = com.ai7en.emu7en.data.Zoom.entries.associateWith { com.ai7en.emu7en.player.zoomLabel(it) }
                                Chips(com.ai7en.emu7en.data.Zoom.entries, current.zoom, { zoomNames.getValue(it) }) { value ->
                                    settings.update { it.copy(zoom = value) }
                                }
                                Text(stringResource(R.string.zoom_percent, current.zoomPercent))
                                Slider(
                                    current.zoomPercent.toFloat(),
                                    { v -> settings.update { it.copy(zoomPercent = v.roundToInt()) } },
                                    valueRange = 100f..200f,
                                )
                                Toggle(R.string.integer_scale, current.integerScale) { value ->
                                    settings.update { it.copy(integerScale = value) }
                                }
                                Toggle(R.string.smooth, current.smooth) { value -> settings.update { it.copy(smooth = value) } }
                            }
                        }
                        SettingsTab.Controls -> {
                            Section(R.string.game_section) {
                                Toggle(R.string.auto_state, current.autoState) { value ->
                                    settings.update { it.copy(autoState = value) }
                                }
                                Toggle(R.string.clips, current.clips) { value -> settings.update { it.copy(clips = value) } }
                                Text(stringResource(R.string.clips_hint), style = MaterialTheme.typography.bodySmall)
                                Toggle(R.string.rewind, current.rewind) { value -> settings.update { it.copy(rewind = value) } }
                                Text(stringResource(R.string.rewind_hint), style = MaterialTheme.typography.bodySmall)
                                Text(stringResource(R.string.fast_speed))
                                Chips(listOf(2, 3, 4), current.fastSpeed, { "×$it" }) { value ->
                                    settings.update { it.copy(fastSpeed = value) }
                                }
                            }
                            Section(R.string.controls) {
                                Percent(R.string.button_size, current.buttonScale, 0.8f..1.2f) { value ->
                                    settings.update { it.copy(buttonScale = value) }
                                }
                                Percent(R.string.button_opacity, current.buttonOpacity, 0.3f..1f) { value ->
                                    settings.update { it.copy(buttonOpacity = value) }
                                }
                                Toggle(R.string.vibration, current.vibration) { value ->
                                    settings.update { it.copy(vibration = value) }
                                }
                            }
                            Section(R.string.gamepad) {
                                PadKey.entries.forEach { key ->
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { waiting = key },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(key.label, Modifier.weight(1f))
                                        Text(
                                            if (waiting == key) {
                                                stringResource(R.string.press_button)
                                            } else {
                                                KeyEvent.keyCodeToString(current.keys.getValue(key))
                                                    .removePrefix("KEYCODE_").removePrefix("BUTTON_")
                                            },
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                TextButton(onClick = {
                                    settings.update { s -> s.copy(keys = PadKey.entries.associateWith { it.defaultKey }) }
                                }) { Text(stringResource(R.string.reset_defaults)) }
                            }
                            Section(R.string.skins) {
                                Console.entries.forEach { console ->
                                    val entries by produceState(emptyList<SkinEntry>(), imported) { value = skins.entries(console) }
                                    var selected by remember { mutableStateOf(skins.selected(console)) }
                                    Text(console.label, style = MaterialTheme.typography.titleSmall)
                                    Chips(entries.map { it.ref }, selected, { ref -> entries.first { it.ref == ref }.label }) {
                                        skins.select(console, it)
                                        selected = it
                                    }
                                }
                                FilledTonalButton(onClick = { packFile.launch(arrayOf("application/zip", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.add_pack))
                                }
                                FilledTonalButton(onClick = { skinFile.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.skin_import))
                                }
                            }
                        }
                        SettingsTab.Files -> {
                            Section(R.string.cores) {
                                Text(stringResource(R.string.core_hint), style = MaterialTheme.typography.bodySmall)
                                CoreRows(cores, com.ai7en.emu7en.data.Core.entries, removable = true)
                                FilledTonalButton(onClick = { coreWarning = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.core_from_file))
                                }
                                // Выбор есть смысл показывать, только когда для системы установлено несколько ядер.
                                val installed by cores.installed.collectAsStateWithLifecycle()
                                Console.entries.forEach { console ->
                                    val available = console.cores.filter { it in installed }
                                    if (available.size > 1) {
                                        var core by remember(installed) { mutableStateOf(library.core(console)) }
                                        Text(console.label, style = MaterialTheme.typography.titleSmall)
                                        Chips(available, core, { it.label }) {
                                            library.setCore(console, it)
                                            core = it
                                        }
                                    }
                                }
                                FilledTonalButton(onClick = { bios.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.add_bios))
                                }
                            }
                            if (AppStorage.supported) {
                                Section(R.string.folder_section) { FolderBlock(onMoved = { imported++ }) }
                            }
                            Section(R.string.saves) {
                                FilledTonalButton(onClick = { exportSaves.launch("emu7en-saves.zip") }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.backup))
                                }
                                FilledTonalButton(onClick = { importSaves.launch(arrayOf("application/zip")) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.restore))
                                }
                                Text(stringResource(R.string.backup_hint), style = MaterialTheme.typography.bodySmall)
                                var autoFolder by remember { mutableStateOf(backup.autoFolder()) }
                                val chooseFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
                                    if (tree != null) {
                                        contentResolver.takePersistableUriPermission(
                                            tree,
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                                        )
                                        backup.setAutoFolder(tree)
                                        autoFolder = tree
                                        scope.launch { backup.runAutoIfDue() }
                                    }
                                }
                                FilledTonalButton(onClick = { chooseFolder.launch(null) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(if (autoFolder == null) R.string.auto_backup else R.string.auto_backup_change))
                                }
                                if (autoFolder != null) {
                                    TextButton(onClick = { backup.setAutoFolder(null); autoFolder = null }) {
                                        Text(stringResource(R.string.auto_backup_off))
                                    }
                                }
                                Text(stringResource(R.string.auto_backup_hint), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        SettingsTab.Other -> {
                            Section(R.string.network_section) {
                                val offline by com.ai7en.emu7en.core.Network.offline.collectAsStateWithLifecycle()
                                Toggle(R.string.offline_mode, offline) { value -> com.ai7en.emu7en.core.Network.set(value) }
                                Text(stringResource(R.string.offline_hint), style = MaterialTheme.typography.bodySmall)
                            }
                            Section(R.string.ra_section) { AchievementsBlock() }
                            if (com.ai7en.emu7en.data.SCRAPER_UI) {
                                Section(R.string.ss_title) { ScraperBlock() }
                            }
                            Section(R.string.stats) { StatsBlock() }
                            Section(R.string.crash_section) {
                                Text(stringResource(R.string.crash_hint), style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    FilledTonalButton(onClick = {
                                        if (CrashLog.isEmpty(this@SettingsActivity)) {
                                            toast(getString(R.string.crash_none))
                                        } else {
                                            exportLog.launch("emu7en-log.zip")
                                        }
                                    }) { Text(stringResource(R.string.crash_save)) }
                                    TextButton(onClick = {
                                        CrashLog.clear(this@SettingsActivity)
                                        toast(getString(R.string.done))
                                    }) { Text(stringResource(R.string.crash_clear)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun FolderBlock(onMoved: () -> Unit) {
        val scope = rememberCoroutineScope()
        var requested by remember { mutableStateOf(AppStorage.requested(this)) }
        var busy by remember { mutableStateOf(false) }
        fun move(enable: Boolean) {
            busy = true
            scope.launch {
                val done = library.useSharedFolder(enable)
                requested = AppStorage.requested(this@SettingsActivity)
                busy = false
                onMoved()
                Toast.makeText(this@SettingsActivity, if (done) R.string.done else R.string.failed, Toast.LENGTH_SHORT).show()
            }
        }
        val access = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (AppStorage.hasAccess()) move(true)
        }
        fun askAccess() = access.launch(
            Intent(
                android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                android.net.Uri.parse("package:$packageName"),
            ),
        )
        val shared = requested && AppStorage.hasAccess()
        Text(
            stringResource(
                when {
                    shared -> R.string.folder_on
                    requested -> R.string.folder_lost
                    else -> R.string.folder_hint
                },
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        if (!shared) {
            FilledTonalButton(
                onClick = { if (AppStorage.hasAccess()) move(true) else askAccess() },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.folder_use)) }
        }
        if (requested) {
            TextButton(onClick = { move(false) }, enabled = !busy) { Text(stringResource(R.string.folder_back)) }
        }
    }

    @Composable
    private fun ScraperBlock() {
        val saved by scraper.account.collectAsStateWithLifecycle()
        var account by remember { mutableStateOf(saved) }
        fun change(next: com.ai7en.emu7en.data.ScraperAccount) {
            account = next
            scraper.setAccount(next)
        }
        Text(stringResource(R.string.ss_hint), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(account.devId, { change(account.copy(devId = it)) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.ss_dev_id)) }, singleLine = true)
        OutlinedTextField(
            account.devPassword, { change(account.copy(devPassword = it)) }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.ss_dev_password)) }, singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
        )
        OutlinedTextField(account.user, { change(account.copy(user = it)) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.ss_user)) }, singleLine = true)
        OutlinedTextField(
            account.password, { change(account.copy(password = it)) }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.ss_password)) }, singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
        )
    }

    @Composable
    private fun AchievementsBlock() {
        val account by com.ai7en.emu7en.core.Achievements.account.collectAsStateWithLifecycle()
        val offline by com.ai7en.emu7en.core.Network.offline.collectAsStateWithLifecycle()
        var enabled by remember { mutableStateOf(com.ai7en.emu7en.core.Achievements.enabled) }
        var user by remember { mutableStateOf(account.user) }
        var password by remember { mutableStateOf("") }
        Toggle(R.string.ra_enable, enabled) { value ->
            enabled = value
            com.ai7en.emu7en.core.Achievements.enabled = value
        }
        Text(stringResource(R.string.ra_hint), style = MaterialTheme.typography.bodySmall)
        if (account.loggedIn) {
            Text(stringResource(R.string.ra_logged_in, account.name.ifEmpty { account.user }), style = MaterialTheme.typography.titleSmall)
            val pending = com.ai7en.emu7en.core.Achievements.pendingUnlocks()
            if (pending > 0) {
                Text(stringResource(R.string.ra_pending, pending))
                FilledTonalButton(onClick = { com.ai7en.emu7en.core.Achievements.flushNow() }, enabled = !offline) {
                    Text(stringResource(R.string.ra_send_now))
                }
            }
            FilledTonalButton(onClick = { com.ai7en.emu7en.core.Achievements.logout() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ra_logout))
            }
        } else {
            com.ai7en.emu7en.design.OutlinedTextField(
                value = user,
                onValueChange = { user = it },
                label = { Text(stringResource(R.string.ra_user)) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            com.ai7en.emu7en.design.OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.ra_password)) },
                singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            account.error?.let {
                Text(
                    if (it == "offline") stringResource(R.string.ra_need_network) else stringResource(R.string.ra_error, it),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            androidx.compose.material3.Button(
                onClick = {
                    com.ai7en.emu7en.core.Achievements.login(user, password)
                    password = ""
                },
                enabled = user.isNotBlank() && password.isNotEmpty() && !account.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.ra_login)) }
        }
    }

    @Composable
    private fun Section(title: Int, content: @Composable ColumnScope.() -> Unit) {
        Column(Modifier.fillMaxWidth().glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            content()
        }
    }

    @Composable
    private fun <T> Chips(items: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { item ->
                FilterChip(
                    selected = item == selected,
                    onClick = { onSelect(item) },
                    label = { Text(label(item)) },
                    shape = RoundedCornerShape(50),
                )
            }
        }
    }

    @Composable
    private fun Toggle(title: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(title), Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = null)
        }
    }

    @Composable
    private fun Percent(title: Int, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
        val name = stringResource(title)
        Text("$name: ${(value * 100).roundToInt()}%")
        Slider(value, onChange, valueRange = range, modifier = Modifier.semantics { contentDescription = name })
    }
}

