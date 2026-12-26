package com.ai7en.emu7en.data

import com.ai7en.emu7en.design.ThemeMode
import android.content.Context
import android.view.KeyEvent
import com.ai7en.emu7en.core.Pad
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** Порядок совпадает с AspectMode в нативном коде. */
enum class Aspect { Core, FourByThree, Stretch, SixteenByNine, ThreeByTwo, OneByOne }

/** Порядок совпадает с ZoomMode в нативном коде. */
enum class Zoom { Fit, Fill, FitWidth, FitHeight }

/** Кнопка геймпада по умолчанию подбирается по расположению: нижняя — это B в RetroPad. */
enum class PadKey(val mask: Int, val label: String, val defaultKey: Int) {
    Up(Pad.UP, "Вверх", KeyEvent.KEYCODE_DPAD_UP),
    Down(Pad.DOWN, "Вниз", KeyEvent.KEYCODE_DPAD_DOWN),
    Left(Pad.LEFT, "Влево", KeyEvent.KEYCODE_DPAD_LEFT),
    Right(Pad.RIGHT, "Вправо", KeyEvent.KEYCODE_DPAD_RIGHT),
    A(Pad.A, "A", KeyEvent.KEYCODE_BUTTON_B),
    B(Pad.B, "B", KeyEvent.KEYCODE_BUTTON_A),
    X(Pad.X, "X", KeyEvent.KEYCODE_BUTTON_Y),
    Y(Pad.Y, "Y", KeyEvent.KEYCODE_BUTTON_X),
    L(Pad.L, "L", KeyEvent.KEYCODE_BUTTON_L1),
    R(Pad.R, "R", KeyEvent.KEYCODE_BUTTON_R1),
    Start(Pad.START, "START", KeyEvent.KEYCODE_BUTTON_START),
    Select(Pad.SELECT, "SELECT", KeyEvent.KEYCODE_BUTTON_SELECT),
}

/** Вид библиотеки. */
enum class LibraryStyle { Shelves, Grid, Carousel, List }

/** Вид плашки выбранной игры в списке. */
enum class ListPlate { Soft, Relief, Console, Glass }

/** Размер иконок в библиотеке. */
val IconScales = 0.8f..2f

data class Settings(
    val aspect: Aspect = Aspect.Core,
    val integerScale: Boolean = false,
    val zoom: Zoom = Zoom.Fit,
    val zoomPercent: Int = 100,
    val smooth: Boolean = false,
    val buttonScale: Float = 1f,
    val buttonOpacity: Float = 1f,
    val vibration: Boolean = true,
    val autoState: Boolean = true,
    val clips: Boolean = false,
    val rewind: Boolean = false,
    val libraryStyle: LibraryStyle = LibraryStyle.Shelves,
    val listPlate: ListPlate = ListPlate.Soft,
    val iconScale: Float = 1f,
    val theme: ThemeMode = ThemeMode.System,
    val hideDuplicates: Boolean = false,
    val wallpaperColors: Boolean = true,
    val fastSpeed: Int = 3,
    val keys: Map<PadKey, Int> = PadKey.entries.associateWith { it.defaultKey },
)

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("player", Context.MODE_PRIVATE)
    private val coreOptions = context.getSharedPreferences("core_options", Context.MODE_PRIVATE)
    private val layout = context.getSharedPreferences("control_layout", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val settings = state.asStateFlow()

    fun update(change: (Settings) -> Settings) {
        state.update(change)
        save(state.value)
    }

    /** Сдвиги групп экранных кнопок в dp: свои для каждой консоли и ориентации. */
    fun controlOffsets(console: Console, portrait: Boolean): Map<String, Pair<Float, Float>> {
        val prefix = layoutPrefix(console, portrait)
        return layout.all.keys.filter { it.startsWith(prefix) }.associate { key ->
            val parts = layout.getString(key, "").orEmpty().split(';')
            key.removePrefix(prefix) to
                ((parts.getOrNull(0)?.toFloatOrNull() ?: 0f) to (parts.getOrNull(1)?.toFloatOrNull() ?: 0f))
        }
    }

    fun setControlOffset(console: Console, portrait: Boolean, group: String, x: Float, y: Float) {
        layout.edit().putString(layoutPrefix(console, portrait) + group, "$x;$y").apply()
    }

    fun resetControlLayout(console: Console, portrait: Boolean) {
        val prefix = layoutPrefix(console, portrait)
        layout.edit().apply { layout.all.keys.filter { it.startsWith(prefix) }.forEach { remove(it) } }.apply()
    }

    private fun layoutPrefix(console: Console, portrait: Boolean) =
        "${console.name}/${if (portrait) "p" else "l"}/"

    /** Выбранные пользователем значения опций ядра. */
    fun coreOptions(core: Core): Map<String, String> = coreOptions.all
        .filterKeys { it.startsWith("${core.id}/") }
        .map { (key, value) -> key.substringAfter('/') to value.toString() }
        .toMap()

    fun setCoreOption(core: Core, key: String, value: String) {
        coreOptions.edit().putString("${core.id}/$key", value).apply()
    }

    fun resetCoreOptions(core: Core) {
        coreOptions.edit().apply { coreOptions(core).keys.forEach { remove("${core.id}/$it") } }.apply()
    }

    private fun load(): Settings {
        val defaults = Settings()
        return Settings(
            aspect = Aspect.entries.getOrElse(preferences.getInt("aspect", 0)) { Aspect.Core },
            integerScale = preferences.getBoolean("integer", defaults.integerScale),
            zoom = Zoom.entries.getOrElse(preferences.getInt("zoom", 0)) { Zoom.Fit },
            zoomPercent = preferences.getInt("zoom_percent", defaults.zoomPercent).coerceIn(100, 200),
            smooth = preferences.getBoolean("smooth", defaults.smooth),
            buttonScale = preferences.getFloat("scale", defaults.buttonScale),
            buttonOpacity = preferences.getFloat("opacity", defaults.buttonOpacity),
            vibration = preferences.getBoolean("vibration", defaults.vibration),
            autoState = preferences.getBoolean("auto_state", defaults.autoState),
            rewind = preferences.getBoolean("rewind", defaults.rewind),
            clips = preferences.getBoolean("clips", defaults.clips),
            hideDuplicates = preferences.getBoolean("hide_duplicates", defaults.hideDuplicates),
            theme = ThemeMode.entries.firstOrNull { it.name == preferences.getString("theme", null) }
                ?: defaults.theme,
            wallpaperColors = preferences.getBoolean("wallpaper_colors", defaults.wallpaperColors),
            libraryStyle = LibraryStyle.entries.firstOrNull { it.name == preferences.getString("library_style", null) }
                ?: defaults.libraryStyle,
            listPlate = ListPlate.entries.firstOrNull { it.name == preferences.getString("list_plate", null) }
                ?: defaults.listPlate,
            iconScale = preferences.getFloat("icon_scale", defaults.iconScale).coerceIn(IconScales),
            fastSpeed = preferences.getInt("fast_speed", defaults.fastSpeed),
            keys = PadKey.entries.associateWith { preferences.getInt("key_${it.name}", it.defaultKey) },
        )
    }

    private fun save(value: Settings) {
        preferences.edit().apply {
            putInt("aspect", value.aspect.ordinal)
            putBoolean("integer", value.integerScale)
            putInt("zoom", value.zoom.ordinal)
            putInt("zoom_percent", value.zoomPercent)
            putBoolean("smooth", value.smooth)
            putFloat("scale", value.buttonScale)
            putFloat("opacity", value.buttonOpacity)
            putBoolean("vibration", value.vibration)
            putBoolean("auto_state", value.autoState)
            putInt("fast_speed", value.fastSpeed)
            putBoolean("rewind", value.rewind)
            putBoolean("clips", value.clips)
            putString("library_style", value.libraryStyle.name)
            putString("list_plate", value.listPlate.name)
            putFloat("icon_scale", value.iconScale)
            putString("theme", value.theme.name)
            putBoolean("hide_duplicates", value.hideDuplicates)
            putBoolean("wallpaper_colors", value.wallpaperColors)
            value.keys.forEach { (key, code) -> putInt("key_${key.name}", code) }
        }.apply()
    }
}
