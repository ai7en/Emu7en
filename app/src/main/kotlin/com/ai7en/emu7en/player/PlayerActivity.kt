package com.ai7en.emu7en.player

import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import kotlinx.coroutines.flow.first
import com.ai7en.emu7en.data.CrashLog
import com.ai7en.emu7en.data.TurboStore
import kotlinx.coroutines.isActive
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EmojiEvents
import android.view.Surface
import android.view.Display
import android.hardware.display.DisplayManager
import android.app.Presentation
import androidx.compose.foundation.layout.padding
import android.content.Context
import com.ai7en.emu7en.data.CheatStore
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material3.Button
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import com.ai7en.emu7en.design.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.ai7en.emu7en.design.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.ai7en.emu7en.R
import com.ai7en.emu7en.data.AppStorage
import com.ai7en.emu7en.core.NativeBridge
import com.ai7en.emu7en.data.ArtKind
import com.ai7en.emu7en.data.Console
import com.ai7en.emu7en.data.Skin
import com.ai7en.emu7en.data.SkinFrame
import com.ai7en.emu7en.data.SkinImages
import com.ai7en.emu7en.data.SkinRepository
import com.ai7en.emu7en.data.Core
import com.ai7en.emu7en.data.Game
import com.ai7en.emu7en.data.LibraryRepository
import com.ai7en.emu7en.data.RomNames
import com.ai7en.emu7en.data.SettingsRepository
import com.ai7en.emu7en.data.ShaderRepository
import com.ai7en.emu7en.design.Emu7enTheme
import com.ai7en.emu7en.design.isRelief
import com.ai7en.emu7en.design.reliefSurface
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

private const val EXTRA_GAME = "game_id"

private class Tile(val label: Int, val icon: ImageVector, val onClick: () -> Unit)

private enum class Panel { None, Shader, CoreOptions, Save, Load, Cheats, Turbo, Achievements, Display }

@AndroidEntryPoint
class PlayerActivity : ComponentActivity() {
    @Inject lateinit var cheats: CheatStore

    @Inject lateinit var turbo: TurboStore

    @Inject lateinit var library: LibraryRepository

    @Inject lateinit var cores: com.ai7en.emu7en.data.CoreStore

    /** Система, для которой пока нет ядра: показывается окно загрузки. */
    private var missingCore by mutableStateOf<com.ai7en.emu7en.data.Console?>(null)

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var shaders: ShaderRepository
    @Inject lateinit var displayPrefs: com.ai7en.emu7en.data.DisplayRepository

    @Inject lateinit var skins: SkinRepository

    private val input = InputState()
    private var game by mutableStateOf<Game?>(null)
    private var menuOpen by mutableStateOf(false)
    private var panel by mutableStateOf(Panel.None)
    private var fast by mutableStateOf(false)
    private var editing by mutableStateOf(false)
    private var offsets by mutableStateOf<Map<String, Pair<Float, Float>>>(emptyMap())
    private var triggerHeld = false
    private val clips = ClipRecorder()
    private var phoneSurface: Surface? = null
    private var presentation: Presentation? = null
    private var externalOn = false
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = updateExternal()

        override fun onDisplayRemoved(displayId: Int) = updateExternal()

        override fun onDisplayChanged(displayId: Int) = Unit
    }
    private var resumedAt = 0L
    private var skinRef by mutableStateOf("")
    private var skin by mutableStateOf<Skin?>(null)
    private var resumed = false
    private lateinit var core: Core

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        input.map(settings.settings.value.keys)
        setContent { Emu7enTheme(settings.settings.value.theme, settings.settings.value.wallpaperColors) { PlayerScreen() } }
        lifecycleScope.launch { launchGame() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    private suspend fun launchGame() {
        val target = runCatching {
            val id = intent.getLongExtra(EXTRA_GAME, 0)
            if (id > 0) library.game(id) else intent.data?.let { library.import(it) }
        }.getOrNull()
        if (target != null && target.console.cores.none { it in cores.installed.value }) {
            // Ждём, пока пользователь скачает или добавит ядро; «Отмена» закрывает плеер.
            missingCore = target.console
            cores.installed.first { installed -> target.console.cores.any { it in installed } }
            missingCore = null
        }
        val error = if (target == null) getString(R.string.error_open) else withContext(Dispatchers.IO) {
            val system = AppStorage.dir(this@PlayerActivity, AppStorage.Dir.Bios)
            val saves = savesDir()
            val rom = library.playablePath(target) ?: return@withContext getString(R.string.error_rom_missing)
            core = library.core(target.console)
            CrashLog.playing(this@PlayerActivity, "${target.console.label} · ${core.label} · ${target.fileName}")
            val base = File(saves, RomNames.saveName(target.fileName))
            base.parentFile?.mkdirs()
            val rtc = base.path + RomNames.coreSuffix(core) + ".rtc"
            val options = settings.coreOptions(core).flatMap { listOf(it.key, it.value) }.toTypedArray()
            com.ai7en.emu7en.core.Achievements.prepare(raConsole(target.console))
            NativeBridge.start(cores.path(core), rom, system.path, saves.path, base.path + ".srm", rtc, options)
                .also { if (it == null) prepare(target) }
        }
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        library.pinCore(target!!.console, core)
        library.markPlayed(target.id)
        showSkin(skins.selected(target.console, target.id))
        game = target
        input.setTurbo(turbo.mask(target.id))
        startLoops()
        if (!resumed || menuOpen) NativeBridge.setPaused(true)
    }

    private fun savesDir() = AppStorage.dir(this, AppStorage.Dir.Saves)

    private fun applyVideo(current: com.ai7en.emu7en.data.Settings) {
        val g = game
        val d = if (g != null) displayPrefs.resolve(g.console, g.id, current) else com.ai7en.emu7en.data.DisplayChoice(current.aspect, current.zoom, current.zoomPercent)
        NativeBridge.setVideo(d.aspect.ordinal, current.integerScale, current.smooth, d.zoom.ordinal, d.percent)
    }

    /** Настройки вывода, шейдер и автосостояние только что запущенной игры. */
    private fun prepare(target: Game) {
        val current = settings.settings.value
        applyVideo(current)
        applyShader(shaders, shaders.choice(target.console, target.id))
        NativeBridge.setRewind(current.rewind)
        NativeBridge.setCheats(cheats.enabled(target.id))
        val auto = File(autoStatePath(target))
        if (!current.autoState) {
            // Старое состояние при повторном включении затёрло бы более новое сохранение.
            auto.delete()
        } else if (auto.exists()) {
            val sram = File(savesDir(), RomNames.saveName(target.fileName) + ".srm")
            if (auto.lastModified() >= sram.lastModified()) NativeBridge.loadState(auto.path) else auto.delete()
        }
    }

    /** Турбо-кнопки, запись клипа и автосохранение, пока открыта игра. */
    private fun startLoops() {
        lifecycleScope.launch { while (isActive) { delay(33); input.tick() } }
        lifecycleScope.launch(Dispatchers.Default) {
            while (isActive) {
                if (settings.settings.value.clips && resumed && !menuOpen && !editing) {
                    NativeBridge.screenshot()?.let { clips.add(it) }
                }
                delay(83)
            }
        }
        // Раз в полминуты: потеря процесса не отнимет больше, чем эти секунды.
        lifecycleScope.launch {
            while (isActive) {
                delay(30_000)
                val current = game
                if (current != null && settings.settings.value.autoState && resumed && !menuOpen && !editing) {
                    NativeBridge.flushSaves()
                    NativeBridge.saveState(autoStatePath(current))
                }
            }
        }
    }

    private fun saveClip(title: String) {
        if (!settings.settings.value.clips) {
            Toast.makeText(this, R.string.clip_off, Toast.LENGTH_LONG).show()
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val place = clips.save(this@PlayerActivity, title)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@PlayerActivity,
                    place?.let { getString(R.string.clip_saved, it) } ?: getString(R.string.clip_failed),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    /** Подключённый экран или ТВ: игра идёт на нём, а телефон остаётся пультом. */
    private fun updateExternal() {
        val screen = displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
        if (screen == null) {
            presentation?.dismiss()
            presentation = null
            externalOn = false
            phoneSurface?.let { NativeBridge.setSurface(it) }
        } else if (presentation?.display?.displayId != screen.displayId) {
            presentation?.dismiss()
            externalOn = true
            presentation = object : Presentation(this, screen) {
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    setContentView(SurfaceView(context).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) = NativeBridge.setSurface(holder.surface)

                            override fun surfaceChanged(h: SurfaceHolder, format: Int, width: Int, height: Int) =
                                NativeBridge.setSurface(h.surface)

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                if (externalOn) NativeBridge.setSurface(null)
                            }
                        })
                    })
                }
            }.also { it.show() }
        }
    }

    override fun onStart() {
        super.onStart()
        displays.registerDisplayListener(displayListener, null)
        updateExternal()
    }

    override fun onStop() {
        displays.unregisterDisplayListener(displayListener)
        presentation?.dismiss()
        presentation = null
        externalOn = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        resumedAt = SystemClock.elapsedRealtime()
        if (game != null && !menuOpen && !editing) NativeBridge.setPaused(false)
    }

    override fun onPause() {
        resumed = false
        val seconds = (SystemClock.elapsedRealtime() - resumedAt) / 1000
        game?.id?.let { id -> if (seconds > 0) MainScope().launch { library.addPlayTime(id, seconds) } }
        input.reset()
        NativeBridge.setRewinding(false)
        if (game != null) {
            NativeBridge.setPaused(true) // заодно записывает SRAM
            game?.let { if (settings.settings.value.autoState) NativeBridge.saveState(autoStatePath(it)) }
            saveFrame(ArtKind.Screenshot, explicit = false)
        }
        super.onPause()
    }

    override fun onDestroy() {
        NativeBridge.stop()
        CrashLog.playing(this, null)
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // L2 держат для перемотки, если эта кнопка не назначена на действие игры.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_L2 && canRewind() &&
            KeyEvent.KEYCODE_BUTTON_L2 !in settings.settings.value.keys.values
        ) {
            NativeBridge.setRewinding(event.action == KeyEvent.ACTION_DOWN)
            return true
        }
        return (!menuOpen && !editing && input.key(event)) || super.dispatchKeyEvent(event)
    }

    private fun canRewind() = settings.settings.value.rewind && !menuOpen && !editing

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK) && !menuOpen && !editing) {
            // Часть геймпадов сообщает L2 только осью.
            val pulled = maxOf(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE)) > 0.5f
            if (pulled != triggerHeld && canRewind()) {
                triggerHeld = pulled
                NativeBridge.setRewinding(pulled)
            }
            input.motion(event)
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun setMenu(open: Boolean) {
        menuOpen = open
        if (!open) panel = Panel.None
        input.reset()
        NativeBridge.setRewinding(false)
        NativeBridge.setPaused(open)
    }

    private fun setEditing(active: Boolean, portrait: Boolean, console: Console) {
        if (active) offsets = settings.controlOffsets(console, portrait)
        menuOpen = false
        editing = active
        input.reset()
        NativeBridge.setRewinding(false)
        NativeBridge.setPaused(active)
    }

    private fun saveFrame(kind: ArtKind, explicit: Boolean): Boolean {
        val id = game?.id ?: return false
        val data = NativeBridge.screenshot() ?: return false
        val bitmap = Bitmap.createBitmap(data, 2, data[0], data[0], data[1], Bitmap.Config.ARGB_8888)
        // Отдельный scope: запись должна завершиться, даже если экран уже закрывается.
        MainScope().launch { library.setFrame(id, kind, bitmap, explicit) }
        return true
    }

    private fun statePath(current: Game) =
        File(savesDir(), RomNames.saveName(current.fileName) + RomNames.coreSuffix(core) + ".state").path

    /** Первый слот — прежний файл состояния, чтобы старые сохранения не пропали. */
    private fun slotPath(current: Game, slot: Int) =
        if (slot == 1) statePath(current) else statePath(current).removeSuffix(".state") + ".slot$slot.state"

    private fun saveSlot(current: Game, slot: Int): Boolean {
        val path = slotPath(current, slot)
        if (!NativeBridge.saveState(path)) return false
        // Миниатюра необязательна: без неё слот всё равно загружается.
        NativeBridge.screenshot()?.let { data ->
            val bitmap = Bitmap.createBitmap(data, 2, data[0], data[0], data[1], Bitmap.Config.ARGB_8888)
            runCatching { File("$path.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        return true
    }

    private fun closePanel() = setMenu(false)

    private fun autoStatePath(current: Game) = statePath(current).removeSuffix(".state") + ".auto.state"

    private fun applyFast(enabled: Boolean) {
        fast = enabled
        NativeBridge.setSpeed(if (enabled) settings.settings.value.fastSpeed else 1)
    }

    private suspend fun showSkin(ref: String) {
        skin = skins.load(ref)
        skinRef = ref
    }

    /** Следующее оформление кнопок для этой консоли по кругу. */
    private fun nextSkin(console: Console) {
        lifecycleScope.launch {
            val entries = skins.entries(console)
            val next = entries[(entries.indexOfFirst { it.ref == skinRef } + 1) % entries.size]
            val id = game?.id
            if (id != null && skins.ownSkin(id) != null) skins.selectForGame(id, next.ref) else skins.select(console, next.ref)
            showSkin(next.ref)
            Toast.makeText(this@PlayerActivity, next.label, Toast.LENGTH_SHORT).show()
        }
    }

    private fun raConsole(console: com.ai7en.emu7en.data.Console) = when (console) {
        com.ai7en.emu7en.data.Console.MD -> 1
        com.ai7en.emu7en.data.Console.SNES -> 3
        com.ai7en.emu7en.data.Console.GB -> 4
        com.ai7en.emu7en.data.Console.GBA -> 5
        com.ai7en.emu7en.data.Console.GBC -> 6
        com.ai7en.emu7en.data.Console.NES -> 7
        com.ai7en.emu7en.data.Console.PCE -> 8
        // У RetroAchievements нет PICO-8: ноль отключает проверку достижений.
        com.ai7en.emu7en.data.Console.PICO8 -> 0
        com.ai7en.emu7en.data.Console.SMS -> 11
        com.ai7en.emu7en.data.Console.GG -> 15
    }

    private var raToast by mutableStateOf<com.ai7en.emu7en.core.RaEvent?>(null)

    private fun report(ok: Boolean) =
        Toast.makeText(this, if (ok) R.string.done else R.string.failed, Toast.LENGTH_SHORT).show()

    @Composable
    private fun MissingCoreDialog(console: com.ai7en.emu7en.data.Console) {
        val scope = rememberCoroutineScope()
        val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    if (cores.import(uri).none { it in console.cores }) {
                        Toast.makeText(this@PlayerActivity, R.string.core_error_file, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        com.ai7en.emu7en.design.AlertDialog(
            onDismissRequest = { finish() },
            title = { Text(stringResource(R.string.core_needed, console.label)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.core_hint), style = MaterialTheme.typography.bodySmall)
                    com.ai7en.emu7en.settings.CoreRows(cores, console.cores, removable = false)
                }
            },
            confirmButton = {
                com.ai7en.emu7en.design.TextButton(onClick = { file.launch(arrayOf("*/*")) }) {
                    Text(stringResource(R.string.core_from_file))
                }
            },
            dismissButton = {
                com.ai7en.emu7en.design.TextButton(onClick = { finish() }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    @Composable
    private fun PlayerScreen() {
        val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
        val current = game
        BackHandler(enabled = current != null) {
            when {
                editing && current != null -> setEditing(false, portrait, current.console)
                panel != Panel.None -> panel = Panel.None
                else -> setMenu(!menuOpen)
            }
        }
        // Раскладка своя для каждой ориентации.
        LaunchedEffect(current?.id, portrait) {
            if (current != null) offsets = settings.controlOffsets(current.console, portrait)
        }
        LaunchedEffect(Unit) { com.ai7en.emu7en.core.Achievements.events.collect { raToast = it } }
        LaunchedEffect(raToast) {
            if (raToast != null) {
                delay(4500)
                raToast = null
            }
        }
        val options = settings.settings.value
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            if (current == null) {
                val missing = missingCore
                if (missing != null) MissingCoreDialog(missing) else CircularProgressIndicator(Modifier.align(Alignment.Center))
                return@Box
            }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val width = constraints.maxWidth.toFloat()
                val height = constraints.maxHeight.toFloat()
                val layout = skin?.layout(portrait, width / height)
                val placement = layout?.let { SkinPlacement.fit(it, width, height) }
                val images by produceState(SkinImages(null, emptyMap()), layout, placement, skinRef) {
                    value = if (layout != null && placement != null) {
                        skins.images(skinRef, layout, placement.scale)
                    } else {
                        SkinImages(null, emptyMap())
                    }
                }
                // Скин без окна для игры (Delta, горизонталь) лежит поверх игры: иначе поверхность закрывает кнопки.
                val overlay = layout != null && layout.screen == null && !portrait
                if (layout != null && placement != null && !overlay) {
                    SkinPicture(images.background, SkinFrame(0f, 0f, layout.width, layout.height), placement)
                }
                // Поверхность одна на все варианты: меняется только её место.
                val screen = layout?.screen
                AndroidView(
                    factory = { context -> gameSurface(context) },
                    modifier = when {
                        screen != null && placement != null -> SkinBox(screen, placement)
                        // Без своего окна игра занимает место над кнопками (или весь экран).
                        layout != null && placement != null && portrait ->
                            Modifier.fillMaxWidth().height(with(LocalDensity.current) { placement.top.toDp() })
                        portrait -> Modifier.fillMaxWidth().fillMaxHeight(0.55f)
                        else -> Modifier.fillMaxSize()
                    },
                )
                if (layout != null && placement != null && overlay) {
                    SkinPicture(images.background, SkinFrame(0f, 0f, layout.width, layout.height), placement)
                }
                if (layout != null && placement != null) {
                    SkinControls(
                        input,
                        current.console,
                        layout,
                        images,
                        placement,
                        options.vibration,
                        onMenu = { setMenu(true) },
                        onFastForward = { applyFast(!fast) },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    TouchControls(
                        input,
                        current.console,
                        ControlStyle(options.buttonScale, options.buttonOpacity, options.vibration),
                        Modifier
                            .fillMaxSize(),
                        topInset = if (portrait) with(LocalDensity.current) { (height * 0.55f).toDp() } else 0.dp,
                        editor = LayoutEditor(editing, offsets) { group, x, y ->
                            offsets = offsets + (group to (x to y))
                            settings.setControlOffset(current.console, portrait, group, x, y)
                        },
                    )
                }
                if (layout?.items?.none { "menu" in it.inputs } != false) {
                    FilledTonalIconButton(onClick = { setMenu(true) }, modifier = Modifier.align(Alignment.TopEnd)) {
                        Icon(Icons.Rounded.Menu, stringResource(R.string.menu))
                    }
                }
            }
            Column(Modifier.align(Alignment.TopStart)) {
                if (options.rewind && !editing) RewindButton()
                if (fast) {
                    FilledTonalButton(onClick = { applyFast(false) }) {
                        Text(stringResource(R.string.fast_on, options.fastSpeed))
                    }
                }
            }
            if (editing) {
                Row(Modifier.align(Alignment.TopCenter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        settings.resetControlLayout(current.console, portrait)
                        offsets = emptyMap()
                    }) { Text(stringResource(R.string.reset_defaults)) }
                    Button(onClick = { setEditing(false, portrait, current.console) }) {
                        Text(stringResource(R.string.layout_done))
                    }
                }
            }
            val sheet = Modifier
                .align(if (portrait) Alignment.BottomCenter else Alignment.CenterEnd)
                .fillMaxWidth(if (portrait) 1f else 0.5f)
                .fillMaxHeight(if (portrait) 0.45f else 1f)
            raToast?.let { RaToast(it, Modifier.align(Alignment.TopCenter).padding(top = 56.dp, start = 16.dp, end = 16.dp)) }
            when (panel) {
                Panel.Achievements -> AchievementsPanel(sheet, onClose = { setMenu(false) })
                Panel.Display -> DisplayPanel(settings, displayPrefs, game!!, sheet, onClose = { setMenu(false) }, ::applyVideo)
                Panel.Shader -> ShaderPanel(shaders, current, sheet, onClose = { setMenu(false) })
                Panel.CoreOptions -> CoreOptionsPanel(settings, core, sheet, onClose = { setMenu(false) })
                Panel.Save -> SlotPanel(true, { slotPath(current, it) }, sheet, ::closePanel) { slot ->
                    report(saveSlot(current, slot))
                    setMenu(false)
                }
                Panel.Load -> SlotPanel(false, { slotPath(current, it) }, sheet, ::closePanel) { slot ->
                    val ok = NativeBridge.loadState(slotPath(current, slot))
                    report(ok)
                    if (ok) setMenu(false)
                }
                Panel.Cheats -> CheatPanel(cheats, current, sheet, onClose = { setMenu(false) })
                Panel.Turbo -> TurboPanel(turbo.mask(current.id), sheet, onClose = { setMenu(false) }) { mask ->
                    turbo.set(current.id, mask)
                    input.setTurbo(mask)
                }
                Panel.None -> Unit
            }
        }
        if (menuOpen && panel == Panel.None && current != null) GameMenu(current, portrait)
    }

    @Composable
    private fun GameMenu(current: Game, portrait: Boolean) {
        AlertDialog(
            onDismissRequest = { setMenu(false) },
            shape = RoundedCornerShape(32.dp),
            title = { Text(current.title) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val actions = listOfNotNull(
                        Tile(R.string.save_state, Icons.Rounded.Save) { panel = Panel.Save },
                        Tile(R.string.load_state, Icons.Rounded.FolderOpen) { panel = Panel.Load },
                        Tile(if (fast) R.string.fast_off else R.string.fast_forward, Icons.Rounded.FastForward) {
                            applyFast(!fast)
                            setMenu(false)
                        },
                        Tile(R.string.shader, Icons.Rounded.AutoAwesome) { panel = Panel.Shader },
                        Tile(R.string.display, Icons.Rounded.AspectRatio) { panel = Panel.Display },
                        Tile(R.string.next_skin, Icons.Rounded.Palette) { nextSkin(current.console) },
                        // Кнопки скина нарисованы на его фоне — двигать можно только стандартные.
                        Tile(R.string.edit_layout, Icons.Rounded.OpenWith) { setEditing(true, portrait, current.console) }
                            .takeIf { skinRef.isEmpty() },
                        Tile(R.string.cheats, Icons.Rounded.Code) { panel = Panel.Cheats },
                        Tile(R.string.turbo, Icons.Rounded.Bolt) { panel = Panel.Turbo },
                        Tile(R.string.ra_achievements, Icons.Rounded.EmojiEvents) { panel = Panel.Achievements },
                        Tile(R.string.clip, Icons.Rounded.Movie) { saveClip(current.title); setMenu(false) },
                        Tile(R.string.core_settings, Icons.Rounded.Tune) { panel = Panel.CoreOptions },
                        Tile(R.string.shot_as_cover, Icons.Rounded.PhotoCamera) {
                            report(saveFrame(ArtKind.Cover, explicit = true))
                        },
                        Tile(R.string.restart, Icons.Rounded.RestartAlt) {
                            NativeBridge.reset()
                            File(autoStatePath(current)).delete()
                            setMenu(false)
                        },
                        Tile(R.string.exit, Icons.Rounded.ExitToApp) { finish() },
                    )
                    actions.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { MenuTile(it, Modifier.weight(1f)) }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { setMenu(false) }) { Text(stringResource(R.string.resume)) } },
        )
    }

    @Composable
    private fun MenuTile(tile: Tile, modifier: Modifier) {
        Column(
            modifier
                .then(
                    if (isRelief()) {
                        Modifier.padding(4.dp).reliefSurface(RoundedCornerShape(20.dp))
                    } else {
                        Modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
                    },
                )
                .clip(RoundedCornerShape(20.dp))
                .clickable(role = Role.Button, onClick = tile.onClick)
                .heightIn(min = 84.dp)
                .padding(6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val color = MaterialTheme.colorScheme.onSecondaryContainer
            Icon(tile.icon, null, tint = color)
            Text(
                stringResource(tile.label),
                color = color,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
            )
        }
    }

    /** Держать — игра идёт назад. */
    @Composable
    private fun RewindButton() {
        val description = stringResource(R.string.rewind)
        val scope = rememberCoroutineScope()
        Box(
            Modifier
                .size(56.dp)
                .background(Color.White.copy(alpha = 0.22f), CircleShape)
                .semantics {
                    contentDescription = description
                    // TalkBack не умеет удерживать: активация отматывает на секунду.
                    onClick {
                        scope.launch {
                            NativeBridge.setRewinding(true)
                            delay(1000)
                            NativeBridge.setRewinding(false)
                        }
                        true
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown()
                        NativeBridge.setRewinding(true)
                        try {
                            waitForUpOrCancellation()
                        } finally {
                            NativeBridge.setRewinding(false)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.FastRewind, null, tint = Color.White)
        }
    }

    private fun gameSurface(context: Context) = SurfaceView(context).apply {
        holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                phoneSurface = holder.surface
                if (!externalOn) NativeBridge.setSurface(holder.surface)
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                phoneSurface = holder.surface
                if (!externalOn) NativeBridge.setSurface(holder.surface)
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                phoneSurface = null
                if (!externalOn) NativeBridge.setSurface(null)
            }
        })
    }

    companion object {
        fun intent(context: Context, gameId: Long): Intent =
            Intent(context, PlayerActivity::class.java).putExtra(EXTRA_GAME, gameId)
    }
}
