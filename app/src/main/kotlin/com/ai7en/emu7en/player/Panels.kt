package com.ai7en.emu7en.player

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import com.ai7en.emu7en.design.isRelief
import com.ai7en.emu7en.design.reliefSurface
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import com.ai7en.emu7en.design.DropdownMenu
import com.ai7en.emu7en.design.DropdownMenuItem
import com.ai7en.emu7en.design.FilledTonalButton
import com.ai7en.emu7en.design.FilterChip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.Icon
import com.ai7en.emu7en.design.IconButton
import androidx.compose.material3.MaterialTheme
import com.ai7en.emu7en.design.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.ai7en.emu7en.design.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ai7en.emu7en.R
import com.ai7en.emu7en.core.NativeBridge
import com.ai7en.emu7en.data.Core
import com.ai7en.emu7en.data.Game
import com.ai7en.emu7en.data.SettingsRepository
import com.ai7en.emu7en.data.ShaderChoice
import com.ai7en.emu7en.data.ShaderRepository
import com.ai7en.emu7en.data.ShaderSource
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Включает выбранный шейдер. Возвращает текст ошибки или null. */
fun applyShader(shaders: ShaderRepository, choice: ShaderChoice): String? {
    val source = shaders.source(choice.ref).orEmpty()
    val prepared = if (source.isEmpty()) "" else ShaderSource.prepare(source)
    val params = ShaderSource.params(source).filterNot { it.isHeader }
    val error = NativeBridge.setShader(
        prepared.orEmpty(),
        params.map { it.name }.toTypedArray(),
        params.map { choice.values[it.name] ?: it.default }.toFloatArray(),
    )
    return if (prepared == null) "GLSL ES 1.00 only" else error
}

/** Плашка строки: вдавленная в теме «Рельеф», иначе мягкая заливка. */
@Composable
private fun Modifier.plate(): Modifier {
    val shape = RoundedCornerShape(20.dp)
    return if (isRelief()) {
        reliefSurface(shape, pressed = true)
    } else {
        clip(shape).background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
    }
}

/** Панель не закрывает игру: кадр перерисовывается с каждым изменением. */
@Composable
internal fun Sheet(title: String, modifier: Modifier, onClose: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        // Для полупрозрачного цвета contentColorFor не находит пару и оставляет чёрный текст.
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 8.dp,
    ) {
        Column(
            Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
            }
            content()
        }
    }
}

@Composable
fun ShaderPanel(shaders: ShaderRepository, game: Game, modifier: Modifier, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(shaders.entries()) }
    var choice by remember { mutableStateOf(shaders.choice(game.console, game.id)) }
    var error by remember { mutableStateOf<String?>(null) }

    fun select(next: ShaderChoice) {
        choice = next
        error = applyShader(shaders, next)
        // Нерабочий шейдер не запоминается.
        if (error == null) shaders.save(game.console, game.id, next)
    }

    fun pick(ref: String) {
        shaders.save(game.console, game.id, choice)
        val stored = shaders.choice(game.console, game.id)
        select(ShaderChoice(ref, choice.perGame, if (stored.ref == ref) stored.values else emptyMap()))
    }

    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ref = shaders.import(uri)
            if (ref == null) {
                Toast.makeText(context, R.string.shader_bad_file, Toast.LENGTH_LONG).show()
            } else {
                entries = shaders.entries()
                select(ShaderChoice(ref, choice.perGame, emptyMap()))
            }
        }
    }

    Sheet(stringResource(R.string.shader), modifier, onClose) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !choice.perGame,
                onClick = { select(choice.copy(perGame = false)) },
                label = { Text(stringResource(R.string.for_console, game.console.label)) },
                shape = RoundedCornerShape(50),
            )
            FilterChip(
                selected = choice.perGame,
                onClick = { select(choice.copy(perGame = true)) },
                label = { Text(stringResource(R.string.for_game)) },
                shape = RoundedCornerShape(50),
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEach { entry ->
                FilterChip(
                    selected = entry.ref == choice.ref,
                    onClick = { pick(entry.ref) },
                    label = { Text(entry.label) },
                    shape = RoundedCornerShape(50),
                )
            }
        }
        error?.let { Text(stringResource(R.string.shader_error, it), color = MaterialTheme.colorScheme.error) }

        val params = remember(choice.ref) { ShaderSource.params(shaders.source(choice.ref).orEmpty()) }
        params.forEach { param ->
            if (param.isHeader) {
                Text(param.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            } else {
                val value = choice.values[param.name] ?: param.default
                Text("${param.label}: ${(value * 100).roundToInt() / 100f}", style = MaterialTheme.typography.bodyMedium)
                val steps = if (param.step > 0f) ((param.max - param.min) / param.step).roundToInt() - 1 else 0
                Slider(
                    value = value.coerceIn(param.min, param.max),
                    onValueChange = {
                        choice = choice.copy(values = choice.values + (param.name to it))
                        NativeBridge.setShaderParam(param.name, it)
                    },
                    onValueChangeFinished = { shaders.save(game.console, game.id, choice) },
                    valueRange = param.min..param.max,
                    steps = steps.coerceIn(0, 100),
                    modifier = Modifier.semantics { contentDescription = param.label },
                )
            }
        }
        if (params.isNotEmpty()) {
            TextButton(onClick = { select(choice.copy(values = emptyMap())) }) {
                Text(stringResource(R.string.reset_defaults))
            }
        }
        FilledTonalButton(onClick = { import.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.shader_import))
        }
        if (entries.any { it.ref == choice.ref && it.imported }) {
            TextButton(onClick = {
                val removed = choice.ref
                pick("")
                shaders.delete(removed)
                entries = shaders.entries()
            }) { Text(stringResource(R.string.shader_delete)) }
        }
    }
}

private data class CoreOptionRow(val key: String, val label: String, val value: String, val values: List<String>)

private fun coreOptionRows() = NativeBridge.coreOptions().mapNotNull { line ->
    val parts = line.split('\u001F')
    if (parts.size == 4) CoreOptionRow(parts[0], parts[1], parts[2], parts[3].split('|')) else null
}

@Composable
fun CoreOptionsPanel(settings: SettingsRepository, core: Core, modifier: Modifier, onClose: () -> Unit) {
    var rows by remember { mutableStateOf(coreOptionRows()) }
    Sheet(core.label, modifier, onClose) {
        Text(stringResource(R.string.core_restart_hint), style = MaterialTheme.typography.bodySmall)
        rows.forEach { row ->
            var open by remember(row.key) { mutableStateOf(false) }
            Box {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .plate()
                        .clickable { open = true }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(row.label, style = MaterialTheme.typography.bodyMedium)
                    Text(row.value, color = MaterialTheme.colorScheme.primary)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(20.dp)) {
                    row.values.forEach { value ->
                        DropdownMenuItem(
                            text = { Text(value) },
                            onClick = {
                                open = false
                                settings.setCoreOption(core, row.key, value)
                                NativeBridge.setCoreOption(row.key, value)
                                rows = coreOptionRows()
                            },
                        )
                    }
                }
            }
        }
        TextButton(onClick = {
            settings.resetCoreOptions(core)
            onClose()
        }) { Text(stringResource(R.string.reset_defaults)) }
    }
}

/** Список достижений текущей игры. */
@Composable
fun AchievementsPanel(modifier: Modifier, onClose: () -> Unit) {
    var items by remember { mutableStateOf<List<com.ai7en.emu7en.core.RaEntry>?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        items = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.ai7en.emu7en.core.Achievements.list() }
    }
    Sheet(stringResource(R.string.ra_achievements), modifier, onClose) {
        val list = items
        if (list != null && list.isEmpty()) Text(stringResource(R.string.ra_empty))
        var onlyLocked by remember { mutableStateOf(false) }
        if (!list.isNullOrEmpty()) {
            val earned = list.filter { it.unlocked }
            Text(
                stringResource(R.string.ra_progress, earned.size, list.size, earned.sumOf { it.points }, list.sumOf { it.points }),
                style = MaterialTheme.typography.titleSmall,
            )
            androidx.compose.material3.LinearProgressIndicator(
                progress = { earned.size.toFloat() / list.size },
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
            )
            FilterChip(
                selected = onlyLocked,
                onClick = { onlyLocked = !onlyLocked },
                label = { Text(stringResource(R.string.ra_only_locked)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            if (onlyLocked && earned.size == list.size) Text(stringResource(R.string.ra_all_done))
        }
        list?.filter { !onlyLocked || !it.unlocked }?.forEach { item ->
            Row(
                Modifier.fillMaxWidth().plate().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BadgeImage(item.image, 56.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        (if (item.unlocked) "✓ " else "") + item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (item.unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(item.description, style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.ra_points, item.points), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** Плашка о достижении или состоянии службы поверх игры. */
@Composable
fun RaToast(event: com.ai7en.emu7en.core.RaEvent, modifier: Modifier) {
    val text = when (event.kind) {
        com.ai7en.emu7en.core.RaEvent.UNLOCKED -> stringResource(R.string.ra_unlocked_toast, event.title) + "\n" + event.text +
            "  +" + stringResource(R.string.ra_points, event.number)
        com.ai7en.emu7en.core.RaEvent.COMPLETED -> stringResource(R.string.ra_completed)
        com.ai7en.emu7en.core.RaEvent.DISCONNECTED -> stringResource(R.string.ra_disconnected)
        com.ai7en.emu7en.core.RaEvent.RECONNECTED -> stringResource(R.string.ra_reconnected)
        com.ai7en.emu7en.core.RaEvent.SERVER_ERROR -> stringResource(R.string.ra_server_error, event.text)
        com.ai7en.emu7en.core.RaEvent.LOAD_FAILED -> stringResource(R.string.ra_load_failed, event.title)
        com.ai7en.emu7en.core.RaEvent.GAME_LOADED -> {
            val parts = event.text.split('/').map { it.toIntOrNull() ?: 0 }
            if (parts.getOrElse(1) { 0 } == 0) {
                stringResource(R.string.ra_no_set)
            } else {
                event.title + "\n" + stringResource(
                    R.string.ra_loaded, parts[0], parts[1], parts.getOrElse(2) { 0 }, parts.getOrElse(3) { 0 },
                )
            }
        }
        else -> return
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (event.image.isNotEmpty()) BadgeImage(event.image, 48.dp)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun aspectLabel(aspect: com.ai7en.emu7en.data.Aspect): String = when (aspect) {
    com.ai7en.emu7en.data.Aspect.Core -> stringResource(R.string.aspect_core)
    com.ai7en.emu7en.data.Aspect.FourByThree -> "4:3"
    com.ai7en.emu7en.data.Aspect.SixteenByNine -> "16:9"
    com.ai7en.emu7en.data.Aspect.ThreeByTwo -> "3:2"
    com.ai7en.emu7en.data.Aspect.OneByOne -> "1:1"
    com.ai7en.emu7en.data.Aspect.Stretch -> stringResource(R.string.aspect_stretch)
}

@Composable
fun zoomLabel(zoom: com.ai7en.emu7en.data.Zoom): String = stringResource(
    when (zoom) {
        com.ai7en.emu7en.data.Zoom.Fit -> R.string.zoom_fit
        com.ai7en.emu7en.data.Zoom.Fill -> R.string.zoom_fill
        com.ai7en.emu7en.data.Zoom.FitWidth -> R.string.zoom_width
        com.ai7en.emu7en.data.Zoom.FitHeight -> R.string.zoom_height
    },
)

/** Экран игры: пропорции, способ вписывания и увеличение; применяется сразу, можно для всех, для консоли или для игры. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DisplayPanel(
    settings: SettingsRepository,
    displays: com.ai7en.emu7en.data.DisplayRepository,
    game: Game,
    modifier: Modifier,
    onClose: () -> Unit,
    apply: (com.ai7en.emu7en.data.Settings) -> Unit,
) {
    val global by settings.settings.collectAsStateWithLifecycle()
    var scope by remember { mutableStateOf(displays.scope(game.console, game.id)) }
    var choice by remember { mutableStateOf(displays.resolve(game.console, game.id, settings.settings.value)) }

    fun change(next: com.ai7en.emu7en.data.DisplayChoice) {
        choice = next
        if (scope == com.ai7en.emu7en.data.DisplayScope.Global) {
            settings.update { it.copy(aspect = next.aspect, zoom = next.zoom, zoomPercent = next.percent) }
        } else {
            displays.save(scope, game.console, game.id, next)
        }
        apply(settings.settings.value)
    }
    fun pick(next: com.ai7en.emu7en.data.DisplayScope) {
        scope = next
        displays.activate(next, game.console, game.id, choice)
        // Для «общих» берём значения из настроек, иначе остаётся то, что было на экране.
        choice = displays.resolve(game.console, game.id, settings.settings.value)
        apply(settings.settings.value)
    }

    Sheet(stringResource(R.string.display), modifier, onClose) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                com.ai7en.emu7en.data.DisplayScope.Global to stringResource(R.string.scope_global),
                com.ai7en.emu7en.data.DisplayScope.Console to stringResource(R.string.scope_console, game.console.label),
                com.ai7en.emu7en.data.DisplayScope.Game to stringResource(R.string.scope_game),
            ).forEach { (value, name) ->
                FilterChip(selected = scope == value, onClick = { pick(value) }, label = { Text(name) }, shape = RoundedCornerShape(50))
            }
        }
        Text(stringResource(R.string.aspect_title), style = MaterialTheme.typography.titleSmall)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            com.ai7en.emu7en.data.Aspect.entries.forEach { value ->
                FilterChip(selected = choice.aspect == value, onClick = { change(choice.copy(aspect = value)) }, label = { Text(aspectLabel(value)) }, shape = RoundedCornerShape(50))
            }
        }
        Text(stringResource(R.string.zoom_title), style = MaterialTheme.typography.titleSmall)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            com.ai7en.emu7en.data.Zoom.entries.forEach { value ->
                FilterChip(selected = choice.zoom == value, onClick = { change(choice.copy(zoom = value)) }, label = { Text(zoomLabel(value)) }, shape = RoundedCornerShape(50))
            }
        }
        val name = stringResource(R.string.zoom_percent, choice.percent)
        Text(name)
        Slider(
            value = choice.percent.toFloat(),
            onValueChange = { v -> change(choice.copy(percent = v.roundToInt())) },
            valueRange = 100f..200f,
            modifier = Modifier.semantics { contentDescription = name },
        )
    }
}
